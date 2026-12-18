package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Server-world-time accounting. Settlement ownership and donation instruments live in the flag registry. */
final class SettlementRevenue {
    static final int DAY = 24000;
    private static final long UNITS_PER_COIN = DAY * 100L;
    private static final String CONFIG = "Military.SettlementRevenue";
    static int interval = DAY, incomePercent = 100, donationPercent = 30, pendingLimit = 10000;

    private final MilitaryEconomy economy;
    private final Map<UUID, Entry> sites = new HashMap<>();
    private final Map<UUID, Credit> players = new HashMap<>();
    private final Map<String, Credit> factions = new HashMap<>();
    private Map<UUID, long[]> estimates;
    private long nextPayment, lastPayment;

    SettlementRevenue(MilitaryEconomy economy) { this.economy = economy; }

    static void configure(Configuration config) {
        interval = config.getInt("depositIntervalTicks", CONFIG, DAY, 20, 1728000,
                "Elapsed Overworld ticks between settlement revenue deposits.");
        incomePercent = config.getInt("incomePercent", CONFIG, 100, 0, 1000,
                "Percent of base settlement revenue. Zero disables new revenue.");
        donationPercent = config.getInt("donationSharePercent", CONFIG, 30, 0, 100,
                "Percent of the receiving faction's revenue paid to an eligible donor.");
        pendingLimit = config.getInt("unpaidCoinLimit", CONFIG, 10000, 1, 100000000,
                "Maximum uncredited settlement income per treasury. Excess income is lost.");
    }

    static void beforeChange(Occupation site) {
        long now = MilitaryEconomy.now();
        SettlementRevenue revenue = MilitaryEconomy.get().revenue;
        revenue.observe(site, now);
        Entry entry = revenue.sites.get(site.id);
        if (entry != null && entry.dimension == site.dimension()) revenue.accrue(entry, now);
    }

    static void changed(Occupation site) {
        MilitaryEconomy.get().revenue.observe(site, MilitaryEconomy.now());
    }

    static void infrastructureChanged(Occupation site) {
        long now = MilitaryEconomy.now();
        SettlementRevenue revenue = MilitaryEconomy.get().revenue;
        Entry entry = revenue.sites.get(site.id);
        if (entry != null && entry.dimension == site.dimension()) revenue.accrue(entry, now);
        revenue.observe(site, now);
    }

    void start(long now) {
        reconcileLoaded(now);
        refreshEligibility(now);
        if (nextPayment == 0) {
            nextPayment = now + interval;
            economy.markDirty();
        }
    }

    void tick(long now) {
        if (now < nextPayment) return;
        if (nextPayment == 0) {
            start(now);
            return;
        }
        reconcileLoaded(now);
        refreshEligibility(now);
        sites.values().forEach(entry -> accrue(entry, now));
        Iterator<Map.Entry<UUID, Credit>> balances = players.entrySet().iterator();
        while (balances.hasNext()) {
            Map.Entry<UUID, Credit> balance = balances.next();
            Credit credit = balance.getValue();
            long coins = credit.pending / UNITS_PER_COIN;
            if (coins > 0) {
                MilitaryEconomy.Account account = economy.account(balance.getKey());
                long paid = Math.min(coins, MilitaryEconomy.MAX_BALANCE - account.currency);
                if (paid > 0) {
                    long paidUnits = paid * UNITS_PER_COIN;
                    long donated = Math.max(0, paidUnits - (credit.pending - credit.pendingDonated));
                    account.currency += paid;
                    credit.pending -= paidUnits;
                    credit.pendingDonated -= donated;
                    economy.changed(account);
                    CampaignProgress.revenue(account, donated > 0);
                }
                credit.lastDeposit = paid;
            } else credit.lastDeposit = 0;
            if (credit.pending == 0 && credit.lastDeposit == 0) balances.remove();
        }
        for (Credit credit : factions.values()) {
            long paid = Math.min(credit.pending / UNITS_PER_COIN, MilitaryEconomy.MAX_BALANCE - credit.balance);
            credit.balance += paid;
            credit.pending -= paid * UNITS_PER_COIN;
            credit.lastDeposit = paid;
        }
        lastPayment = now;
        nextPayment = now + interval;
        economy.markDirty();
    }

    private void reconcileLoaded(long now) {
        Map<Integer, WorldSavedData_Flag> loaded = new HashMap<>();
        for (WorldServer world : DimensionManager.getWorlds()) {
            WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
            loaded.put(world.provider.dimensionId, registry);
            for (Occupation site : registry.settlements()) observe(site, now);
        }
        if (sites.entrySet().removeIf(pair -> {
            WorldSavedData_Flag registry = loaded.get(pair.getValue().dimension);
            return registry != null && registry.byId(pair.getKey()) == null;
        })) {
            estimates = null;
            economy.markDirty();
        }
    }

    boolean tracked(UUID site) { return sites.containsKey(site); }

    /** A political transaction already read this registry from disk. Reconcile entries known from a loaded world. */
    void offlineChanged(Occupation site, long now) {
        Entry entry = sites.get(site.id);
        if (entry == null) return;
        site.attachDimension(entry.dimension);
        observe(site, now);
    }

    void beforePolitics(long now) {
        sites.values().forEach(entry -> accrue(entry, now));
    }

    void refreshEligibility(long now) {
        for (Entry entry : sites.values()) refreshEligibility(entry, now);
    }

    void allegianceChanged(UUID player, String faction) {
        long now = MilitaryEconomy.now();
        for (Entry entry : sites.values()) {
            Donation donation = entry.donation;
            if (donation != null && (faction == null || faction.equals(donation.receiver)) && player.equals(donation.beneficiary())) {
                refreshEligibility(entry, now);
            }
        }
    }

    private void refreshEligibility(Entry entry, long now) {
        UUID donor = donor(entry.faction, entry.donation);
        long rate = (long)entry.base * incomePercent;
        long share = donor == null ? 0 : rate * donationPercent / 100;
        if (rate == entry.rate && share == entry.share && Objects.equals(donor, entry.donor)) return;
        accrue(entry, now);
        entry.rate = rate;
        entry.donor = donor;
        entry.share = share;
        estimates = null;
        economy.markDirty();
    }

    private void observe(Occupation site, long now) {
        Entry entry = sites.get(site.id);
        if (entry != null && entry.dimension != site.dimension()) return;
        if (!eligible(site)) {
            if (entry != null) {
                sites.remove(site.id);
                estimates = null;
                economy.markDirty();
            }
            return;
        }
        int base = site.attacked || !site.occupied() ? 0 : baseDailyIncome(site);
        long rate = (long)base * incomePercent;
        String faction = site.faction();
        UUID beneficiary = directBeneficiary(faction, site.owner);
        Donation donation = site.revenueDonation;
        UUID donor = donor(faction, donation);
        long share = donor == null ? 0 : rate * donationPercent / 100;
        if (entry == null && base == 0 && donation == null) return;
        if (entry != null && entry.base == base && entry.rate == rate && entry.share == share && entry.faction.equals(faction)
                && Objects.equals(entry.beneficiary, beneficiary) && Objects.equals(entry.donor, donor)
                && Objects.equals(entry.donation, donation)) return;
        // A change without a live before-change hook can be a newer flag save or a config change at startup.
        // Start at observation time when the exact boundary cannot be proved.
        sites.put(site.id, new Entry(site.dimension(), Math.max(now, entry == null ? 0 : entry.at), faction,
                beneficiary, base, rate, donation, donor, share));
        estimates = null;
        economy.markDirty();
    }

    private void accrue(Entry entry, long now) {
        if (now <= entry.at) return;
        long elapsed = now - entry.at;
        long direct = entry.rate - entry.share;
        if (direct > 0 && entry.beneficiary != null) credit(players, entry.beneficiary, direct, elapsed, false);
        else if (direct > 0 && npc(entry.faction)) credit(factions, entry.faction, direct, elapsed, false);
        if (entry.share > 0 && entry.donor != null) credit(players, entry.donor, entry.share, elapsed, true);
        entry.at = now;
        economy.markDirty();
    }

    private static <T> void credit(Map<T, Credit> ledger, T recipient, long rate, long elapsed, boolean donated) {
        Credit credit = ledger.computeIfAbsent(recipient, ignored -> new Credit());
        long limit = pendingLimit * UNITS_PER_COIN;
        long room = limit - credit.pending;
        if (room > 0) {
            long amount = elapsed > room / rate ? room : elapsed * rate;
            credit.pending += amount;
            if (donated) credit.pendingDonated += amount;
        }
    }

    private static boolean eligible(Occupation site) {
        return site.isRegionalSite() && site.established && site.capturable()
                && site.classification() != Occupation.Classification.ABANDONED;
    }

    private static int baseDailyIncome(Occupation site) {
        int base;
        switch (SiteSignificance.of(site)) {
            case OUTPOST: return 0;
            case FORTIFIED: base = 2; break;
            case FOB: base = 4; break;
            case BASE: base = 6; break;
            case VILLAGE: base = 12; break;
            case TOWN: base = 28; break;
            case CITY: base = 64; break;
            case PORT: base = 72; break;
            case INDUSTRY: base = site.category() == SettlementCategory.MILITARY_INSTALLATION ? 12 : 36; break;
            default: return 0;
        }
        int infrastructure = 0;
        if (site.classification() == Occupation.Classification.SETTLEMENT) {
            infrastructure += Math.min(16, site.modularHousing);
            infrastructure += Math.min(12, site.serviceRoles().size() * 2);
            infrastructure += Math.min(6, site.logisticalValue());
            MilitarySites.Definition definition = MilitarySites.definition(site.type);
            if (definition != null) {
                switch (definition.urbanPlan) {
                    case "TRADE": case "HARBOR": infrastructure += 18; break;
                    case "MARKET": infrastructure += 12; break;
                    case "WORKS": case "RAIL": infrastructure += 10; break;
                    default: break;
                }
            }
        }
        return base + infrastructure;
    }

    private static UUID directBeneficiary(String faction, UUID owner) {
        if (MilitaryRelations.INDEPENDENT.equals(faction)) return owner;
        return MilitaryRelations.dynamic(faction) ? MilitaryRelations.definition(faction).founder : null;
    }

    private static UUID donor(String owner, Donation donation) {
        if (donation == null || !owner.equals(donation.receiver) || !npc(owner)) return null;
        UUID recipient = donation.beneficiary();
        if (recipient == null || !owner.equals(MilitaryRelations.serviceFaction(recipient))
                || MilitaryRelations.hostileToPlayer(recipient, owner)) return null;
        return recipient;
    }

    static boolean npc(String faction) {
        return MilitaryRelations.available(faction) && !MilitaryRelations.dynamic(faction)
                && !MilitaryRelations.INDEPENDENT.equals(faction);
    }

    static void recordDonation(Occupation site, UUID actor, String contributorFaction, String receiver) {
        if (!eligible(site) || !npc(receiver) || actor == null || MilitaryRelations.permanentlyHostile(receiver)) return;
        // Retaking and donating to the same patron cannot replace or multiply that patron's agreement.
        if (site.revenueDonation == null || !receiver.equals(site.revenueDonation.receiver)) {
            site.revenueDonation = new Donation(actor, contributorFaction, receiver);
        }
    }

    boolean donated(UUID viewer, Occupation site) {
        return site.revenueDonation != null && viewer.equals(site.revenueDonation.beneficiary());
    }

    void describe(UUID viewer, Occupation site, NBTTagCompound row) {
        boolean donated = donated(viewer, site);
        long gross = eligible(site) && site.occupied() && !site.attacked ? (long)baseDailyIncome(site) * incomePercent : 0;
        long income = viewer.equals(directBeneficiary(site.faction(), site.owner)) ? gross : 0;
        long share = donated && viewer.equals(donor(site.faction(), site.revenueDonation))
                ? gross * donationPercent / 100 : 0;
        row.setLong("GrossIncome", gross / 100);
        row.setLong("Income", income / 100);
        row.setLong("DonationIncome", share / 100);
        row.setBoolean("FactionIncome", MilitaryRelations.dynamic(site.faction()));
        row.setBoolean("Donated", donated);
        if (donated) row.setString("DonationPatron", site.revenueDonation.receiver);
        row.setString("RevenueStatus", !site.occupied() ? "inactive" : site.attacked ? "contested"
                : donated && share == 0 && income == 0 ? "suspended" : gross == 0 ? "inactive" : "operational");
    }

    void describe(UUID viewer, NBTTagCompound data) {
        MilitaryEconomy.Account account = economy.account(viewer);
        if (estimates == null) {
            estimates = new HashMap<>();
            for (Entry entry : sites.values()) {
                if (entry.beneficiary != null) estimates.computeIfAbsent(entry.beneficiary, id -> new long[2])[0] += entry.rate - entry.share;
                if (entry.donor != null) estimates.computeIfAbsent(entry.donor, id -> new long[2])[1] += entry.share;
            }
        }
        long[] estimate = estimates.get(viewer);
        long direct = estimate == null ? 0 : estimate[0], donated = estimate == null ? 0 : estimate[1], wages = 0, rations = 0;
        for (MilitaryEconomy.Personnel member : account.roster.values()) {
            if (!member.active() || member.missing || !MilitaryConfig.upkeepUnloaded && economy.loaded(member.id) == null) continue;
            wages += member.wage();
            rations += member.ration();
        }
        wages = wages * DAY / MilitaryConfig.upkeepInterval;
        rations = rations * DAY / MilitaryConfig.upkeepInterval;
        Credit credit = players.get(viewer);
        long recurring = (direct + donated) / 100;
        NBTTagCompound summary = new NBTTagCompound();
        summary.setLong("Balance", account.currency);
        summary.setLong("Direct", direct / 100);
        summary.setLong("Donated", donated / 100);
        summary.setLong("Recurring", recurring);
        summary.setLong("Wages", wages);
        summary.setLong("Rations", rations);
        summary.setLong("Net", recurring - wages);
        summary.setLong("NextPayment", Math.max(0, nextPayment - MilitaryEconomy.now()));
        summary.setLong("LastPayment", credit == null ? 0 : credit.lastDeposit);
        summary.setLong("LastPaymentAt", lastPayment);
        summary.setLong("Pending", credit == null ? 0 : credit.pending / UNITS_PER_COIN);
        data.setTag("Revenue", summary);
    }

    NBTTagCompound write() {
        NBTTagCompound root = new NBTTagCompound();
        root.setLong("NextPayment", nextPayment);
        root.setLong("LastPayment", lastPayment);
        NBTTagList entries = new NBTTagList();
        sites.forEach((id, entry) -> {
            NBTTagCompound row = entry.write();
            row.setString("Id", id.toString());
            entries.appendTag(row);
        });
        root.setTag("Sites", entries);
        root.setTag("PlayerCredits", writeCredits(players));
        root.setTag("FactionCredits", writeCredits(factions));
        return root;
    }

    private static <T> NBTTagCompound writeCredits(Map<T, Credit> ledger) {
        NBTTagCompound tag = new NBTTagCompound();
        ledger.forEach((recipient, credit) -> tag.setTag(recipient.toString(), credit.write()));
        return tag;
    }

    void read(NBTTagCompound root) {
        nextPayment = Math.max(0, root.getLong("NextPayment"));
        lastPayment = Math.max(0, root.getLong("LastPayment"));
        sites.clear();
        estimates = null;
        players.clear();
        factions.clear();
        NBTTagList rows = root.getTagList("Sites", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            UUID id = MilitaryEconomy.parseUuid(row.getString("Id"));
            if (id != null) sites.putIfAbsent(id, Entry.read(row));
        }
        NBTTagCompound playerCredits = root.getCompoundTag("PlayerCredits");
        for (Object key : playerCredits.func_150296_c()) {
            UUID id = MilitaryEconomy.parseUuid((String) key);
            if (id != null) players.put(id, Credit.read(playerCredits.getCompoundTag((String) key)));
        }
        NBTTagCompound factionCredits = root.getCompoundTag("FactionCredits");
        for (Object key : factionCredits.func_150296_c()) {
            String faction = (String) key;
            if (npc(faction)) factions.put(faction, Credit.read(factionCredits.getCompoundTag(faction)));
        }
    }

    static final class Donation {
        final UUID actor;
        final String faction, receiver;

        Donation(UUID actor, String faction, String receiver) {
            this.actor = actor;
            this.faction = faction;
            this.receiver = receiver;
        }

        UUID beneficiary() {
            return faction.isEmpty() ? actor : directBeneficiary(faction, null);
        }

        NBTTagCompound write() {
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Actor", actor.toString());
            row.setString("Faction", faction);
            row.setString("Receiver", receiver);
            return row;
        }

        static Donation read(NBTTagCompound row) {
            UUID actor = MilitaryEconomy.parseUuid(row.getString("Actor"));
            String faction = row.getString("Faction"), receiver = row.getString("Receiver");
            return actor == null || !MilitaryRelations.validId(receiver) || !faction.isEmpty() && !MilitaryRelations.validId(faction)
                    ? null : new Donation(actor, faction, receiver);
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Donation)) return false;
            Donation donation = (Donation) other;
            return actor.equals(donation.actor) && faction.equals(donation.faction) && receiver.equals(donation.receiver);
        }

        @Override public int hashCode() { return Objects.hash(actor, faction, receiver); }
    }

    private static final class Entry {
        final int dimension;
        long at;
        final String faction;
        final UUID beneficiary;
        final int base;
        long rate;
        final Donation donation;
        UUID donor;
        long share;

        Entry(int dimension, long at, String faction, UUID beneficiary, int base, long rate, Donation donation, UUID donor, long share) {
            this.dimension = dimension;
            this.at = at;
            this.faction = faction;
            this.beneficiary = beneficiary;
            this.base = base;
            this.rate = rate;
            this.donation = donation;
            this.donor = donor;
            this.share = share;
        }

        NBTTagCompound write() {
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Dimension", dimension);
            row.setLong("AccruedThrough", at);
            row.setString("Faction", faction);
            if (beneficiary != null) row.setString("Beneficiary", beneficiary.toString());
            if (donation != null) row.setTag("Donation", donation.write());
            if (donor != null) row.setString("Donor", donor.toString());
            row.setInteger("BaseCoinsPerDay", base);
            row.setLong("DailyRateHundredths", rate);
            row.setLong("DailyShareHundredths", share);
            return row;
        }

        static Entry read(NBTTagCompound row) {
            long rate = Math.min(200000, Math.max(0, row.getLong("DailyRateHundredths")));
            UUID beneficiary = MilitaryEconomy.parseUuid(row.getString("Beneficiary"));
            UUID donor = MilitaryEconomy.parseUuid(row.getString("Donor"));
            Donation donation = Donation.read(row.getCompoundTag("Donation"));
            return new Entry(row.getInteger("Dimension"), Math.max(0, row.getLong("AccruedThrough")), row.getString("Faction"),
                    beneficiary, Math.min(200, Math.max(0, row.getInteger("BaseCoinsPerDay"))), rate, donation, donor,
                    Math.min(rate, Math.max(0, row.getLong("DailyShareHundredths"))));
        }
    }

    private static final class Credit {
        long pending, pendingDonated, lastDeposit, balance;

        NBTTagCompound write() {
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("PendingUnits", pending);
            row.setLong("PendingDonatedUnits", pendingDonated);
            row.setLong("LastDeposit", lastDeposit);
            row.setLong("Balance", balance);
            return row;
        }

        static Credit read(NBTTagCompound row) {
            Credit credit = new Credit();
            credit.pending = Math.max(0, Math.min(pendingLimit * UNITS_PER_COIN, row.getLong("PendingUnits")));
            credit.pendingDonated = Math.max(0, Math.min(credit.pending, row.getLong("PendingDonatedUnits")));
            credit.lastDeposit = Math.max(0, Math.min(pendingLimit, row.getLong("LastDeposit")));
            credit.balance = Math.max(0, Math.min(MilitaryEconomy.MAX_BALANCE, row.getLong("Balance")));
            return credit;
        }
    }
}
