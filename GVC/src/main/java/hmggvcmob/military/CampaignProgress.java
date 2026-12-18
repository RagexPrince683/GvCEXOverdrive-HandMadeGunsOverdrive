package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** The account owns historical evidence, independent of the live force and siege records. */
final class CampaignProgress {
    static final String ADMIN_ENTITY = "GvcoCampaignAdmin";
    private static final Map<Entity, Map<UUID, Long>> VEHICLE_HITS = new WeakHashMap<>();
    private static long evaluations, evaluationNanos, completions, notifications;

    private CampaignProgress() {}

    static boolean eligible(EntityPlayer player) {
        return player instanceof EntityPlayerMP && !player.worldObj.isRemote
                && SiegeBattle.campaignPlayer(player) && !MilitarySites.isShowcase(player.worldObj);
    }

    static int history(UUID player) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player);
        return account == null ? 0 : account.campaign.stage();
    }

    static boolean has(MilitaryEconomy.Account account, String achievementId) {
        return account.campaign.complete(achievementId);
    }

    static void clear() {
        VEHICLE_HITS.clear();
        evaluations = evaluationNanos = completions = notifications = 0;
    }

    static NBTTagCompound metrics() {
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("Evaluations", evaluations);
        data.setLong("EvaluationNanos", evaluationNanos);
        data.setLong("Completions", completions);
        data.setLong("Notifications", notifications);
        return data;
    }

    static NBTTagCompound diagnostics(UUID player) {
        NBTTagCompound data = new NBTTagCompound();
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player);
        if (account == null) return data;
        data.setInteger("Stage", account.campaign.stage());
        data.setInteger("RecruitmentTier", account.highestRecruitmentTier);
        data.setInteger("Version", account.campaignLegacy ? 0 : 1);
        data.setInteger("Completed", account.campaign.completed().size());
        NBTTagCompound evidence = new NBTTagCompound();
        account.campaign.evidence().forEach(evidence::setInteger);
        data.setTag("Evidence", evidence);
        return data;
    }

    static void read(MilitaryEconomy.Account account, NBTTagCompound parent) {
        if (!parent.hasKey("Campaign", 10)) {
            account.campaignLegacy = true;
            return;
        }
        NBTTagCompound tag = parent.getCompoundTag("Campaign");
        account.campaignLegacy = tag.getInteger("Version") == 0;
        account.highestRecruitmentTier = Math.min(10, Math.max(0, tag.getInteger("HighestTier")));
        NBTTagCompound evidence = tag.getCompoundTag("Evidence");
        for (Object key : evidence.func_150296_c()) account.campaign.restore((String)key, evidence.getInteger((String)key));
        NBTTagCompound keys = tag.getCompoundTag("Unique");
        for (Object key : keys.func_150296_c()) {
            NBTTagList list = keys.getTagList((String)key, 8);
            for (int i = 0; i < list.tagCount(); ++i) account.campaign.restoreIdentity((String)key, list.getStringTagAt(i));
        }
        NBTTagList completed = tag.getTagList("Completed", 8);
        for (int i = 0; i < completed.tagCount(); ++i) account.campaign.restoreCompletion(completed.getStringTagAt(i));
    }

    static void write(MilitaryEconomy.Account account, NBTTagCompound parent) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Version", account.campaignLegacy ? 0 : 1);
        tag.setInteger("HighestTier", account.highestRecruitmentTier);
        NBTTagCompound evidence = new NBTTagCompound();
        account.campaign.evidence().forEach(evidence::setInteger);
        tag.setTag("Evidence", evidence);
        NBTTagCompound keys = new NBTTagCompound();
        for (String metric : account.campaign.identityMetrics()) {
            NBTTagList ids = new NBTTagList();
            for (String id : account.campaign.identities(metric)) ids.appendTag(new NBTTagString(id));
            keys.setTag(metric, ids);
        }
        tag.setTag("Unique", keys);
        NBTTagList completed = new NBTTagList();
        for (String id : account.campaign.completed()) completed.appendTag(new NBTTagString(id));
        tag.setTag("Completed", completed);
        parent.setTag("Campaign", tag);
    }

    static void login(EntityPlayerMP player) {
        if (!eligible(player)) return;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        if (account.campaignLegacy) migrate(player, account);
    }

    private static void migrate(EntityPlayerMP player, MilitaryEconomy.Account account) {
        long started = System.nanoTime();
        Evidence evidence = new Evidence(account, null);
        for (java.util.Map.Entry<UUID, String> discovered : account.discovered.entrySet()) {
            WorldServer world = null;
            Occupation site = null;
            for (WorldServer candidate : DimensionManager.getWorlds()) {
                site = WorldSavedData_Flag.get(candidate).byId(discovered.getKey());
                if (site != null) {
                    world = candidate;
                    break;
                }
            }
            evidence.mark("settlements", discovered.getKey().toString());
            if (!MilitaryRelations.INDEPENDENT.equals(discovered.getValue())) evidence.mark("charted_factions", discovered.getValue());
            if (site != null) explore(evidence, world, site, discovered.getValue());
        }
        account.atlas.forEach((dimension, tiles) -> {
            WorldServer world = DimensionManager.getWorld(dimension);
            if (world == null || !MilitaryRegions.enabled(world)) return;
            MilitaryRegions regions = MilitaryRegions.get(world);
            int step = Math.max(24, regions.width() / 8);
            for (long tile : tiles) {
                int x = (int)tile * step + step / 2;
                int z = (int)(tile >>> 32) * step + step / 2;
                if (evidence.account.campaign.metric("charted_regions") >= 12) break;
                evidence.mark("charted_regions", regionId(world, regions.key(world, x, z)));
            }
        });
        for (MilitaryEconomy.Personnel member : account.roster.values()) {
            UnitPresets.Preset preset = UnitPresets.get(member.preset);
            if (preset == null || member.campaignAdmin || !account.owner.equals(member.owner)
                    || !member.active() && !"casualty".equals(member.state)) continue;
            evidence.mark("hired", member.id.toString());
            evidence.mark("roles", preset.classification);
            tier(evidence, member.tier);
        }
        for (AlignmentTitles.EarnedFaction title : account.earnedTitles.values()) evidence.value("title", title.highestTier - 4);
        for (int score : account.relations.values()) evidence.value("standing", score);
        String service = MilitaryRelations.serviceFaction(account.owner);
        String founded = FactionOffice.founded(account.owner);
        if (!service.isEmpty() && !service.equals(founded)) evidence.value("pledge", 1);
        if (!founded.isEmpty()) evidence.value("founder", 1);
        Territory holdings = territory(account, evidence);
        evidence.value("income_sites", holdings.incomeSites);
        NBTTagCompound accounting = new NBTTagCompound();
        MilitaryEconomy.get().revenue.describe(account.owner, accounting);
        if (accounting.getCompoundTag("Revenue").getLong("LastPayment") > 0) evidence.value("revenue", 1);
        force(evidence, CampaignCapability.get(account.owner));
        account.campaignLegacy = false;
        MilitaryEconomy.get().markDirty();
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO campaign] Migrated %s to stage %d from verified save records in %d µs",
                player.getCommandSenderName(), account.campaign.stage(), (System.nanoTime() - started) / 1000);
    }

    static void tick(EntityPlayerMP player, long now) {
        if ((now + player.getEntityId()) % 200 != 0 || !eligible(player)) return;
        login(player);
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        force(new Evidence(account, player), CampaignCapability.get(account.owner));
    }

    static void discovery(EntityPlayer player, Occupation site) {
        if (!eligible(player)) return;
        explore(evidence(player), player.worldObj, site, site.faction());
    }

    static void region(EntityPlayer player, long key) {
        if (eligible(player)) evidence(player).mark("charted_regions", regionId(player.worldObj, key));
    }

    private static void explore(Evidence evidence, World world, Occupation site, String discoveredFaction) {
        evidence.mark("settlements", site.id.toString());
        if (!MilitaryRelations.INDEPENDENT.equals(discoveredFaction)) evidence.mark("charted_factions", discoveredFaction);
        SiteSignificance significance = SiteSignificance.of(site);
        if (significance == SiteSignificance.VILLAGE) evidence.value("village", 1);
        else if (significance == SiteSignificance.PORT) evidence.value("port", 1);
        else if (significance == SiteSignificance.INDUSTRY) evidence.value("industry", 1);
        if (site.category() == SettlementCategory.TOWN && significance != SiteSignificance.VILLAGE) evidence.value("town", 1);
        else if (site.category() == SettlementCategory.CITY) evidence.value("city", 1);
        else if (site.isRegionalSite() && site.category() != SettlementCategory.TOWN) {
            evidence.value("installation", 1);
        }
        if (SettlementArchetype.AIRFIELD.name().equals(site.archetype()) || "airfield".equals(site.type)) evidence.value("airfield", 1);
        if (!evidence.account.campaign.complete("regional_hub") && hub(world, site)) evidence.value("hub", 1);
    }

    private static boolean hub(World world, Occupation site) {
        if (!site.isRegionalSite() || !MilitaryRegions.enabled(world)) return false;
        Occupation hub = MilitaryRegions.sovereignty(world, site.flagPos[0], site.flagPos[2]).hub;
        return hub != null && hub.id.equals(site.id);
    }

    static void recruited(EntityPlayer player, EntityMilitaryUnit unit, UnitPresets.Preset preset) {
        if (!eligible(player)) return;
        Evidence evidence = evidence(player);
        evidence.mark("hired", unit.getUniqueID().toString());
        evidence.mark("roles", preset.classification);
        tier(evidence, MilitaryRelations.offerTier(preset));
        recruitmentAccess(evidence, preset.faction);
    }

    static void reputation(MilitaryEconomy.Account account, String faction, int score) {
        EntityPlayerMP player = FactionOffice.online(account.owner);
        if (!eligible(player)) return;
        Evidence evidence = new Evidence(account, player);
        evidence.value("standing", score);
        AlignmentTitles.EarnedFaction title = account.earnedTitles.get(faction);
        if (title != null) evidence.value("title", title.highestTier - 4);
        recruitmentAccess(evidence, faction);
    }

    private static void recruitmentAccess(Evidence evidence, String faction) {
        UUID owner = evidence.account.owner;
        if (!MilitaryConfig.recruitment || !MilitaryRelations.permitsTrade(evidence.player, faction)) return;
        int unlocked = MilitaryRelations.recruitmentTier(faction, MilitaryRelations.personalReputation(owner, faction));
        if (unlocked <= evidence.account.highestRecruitmentTier) return;
        int highestOffer = evidence.account.highestRecruitmentTier;
        for (UnitPresets.Preset preset : UnitPresets.pool(faction, false)) {
            int candidate = Math.min(unlocked, MilitaryRelations.offerTier(preset));
            if (candidate > highestOffer && MilitaryRecruitment.lock(evidence.player, preset).isEmpty()) highestOffer = candidate;
        }
        tier(evidence, highestOffer);
    }

    private static void tier(Evidence evidence, int tier) {
        if (tier <= evidence.account.highestRecruitmentTier) return;
        evidence.account.highestRecruitmentTier = tier;
        evidence.value("tier", tier);
        MilitaryEconomy.get().markDirty();
    }

    static void allegiance(EntityPlayerMP player, String faction, boolean founder) {
        if (!eligible(player)) return;
        Evidence evidence = evidence(player);
        evidence.value(founder ? "founder" : "pledge", 1);
        if (!founder) {
            recruitmentAccess(evidence, faction);
            territory(evidence.account, evidence);
        }
    }

    static void trade(EntityPlayer player, long purchased, long sold, boolean equipment, long balance) {
        if (!eligible(player)) return;
        Evidence evidence = evidence(player);
        evidence.value("trade", 1);
        evidence.value("sale", sold > 0 ? 1 : 0);
        evidence.value("equipment", equipment ? 1 : 0);
        evidence.value("transaction", (int)Math.min(500, Math.max(purchased, sold)));
        evidence.value("treasury", (int)Math.min(2500, balance));
    }

    static void transferred(EntityPlayerMP from, EntityPlayerMP to) {
        if (!eligible(from) && !eligible(to)) return;
        if (eligible(from)) evidence(from).value("allied_transfer", 1);
        if (eligible(to)) evidence(to).value("allied_transfer", 1);
    }

    static void revenue(MilitaryEconomy.Account account, boolean donated) {
        EntityPlayerMP player = FactionOffice.online(account.owner);
        if (player != null && !eligible(player)) return;
        Evidence evidence = new Evidence(account, player);
        evidence.value("revenue", 1);
        if (donated) {
            evidence.value("donation", 1);
            evidence.value("donated_revenue", 1);
        }
        evidence.value("treasury", (int)Math.min(2500, account.currency));
        CampaignCapability.Summary force = CampaignCapability.get(account.owner);
        if (force.fullSquads == 0 || account.campaign.complete("sustainable_force")) return;
        NBTTagCompound data = new NBTTagCompound();
        MilitaryEconomy.get().revenue.describe(account.owner, data);
        NBTTagCompound income = data.getCompoundTag("Revenue");
        if (income.getLong("Wages") > 0 && income.getLong("Net") >= 0) evidence.value("sustainable", 1);
    }

    static void defeat(EntityPlayerMP player, Entity victim, boolean vehicle) {
        if (!eligible(player) || victim.getEntityData().getBoolean(ADMIN_ENTITY)) return;
        evidence(player).mark(vehicle ? "hostile_vehicle" : "defeated", victim.getUniqueID().toString());
    }

    static void vehicleHit(Entity vehicle, Entity attacker, String faction) {
        if (faction.isEmpty() || vehicle.getEntityData().getBoolean(ADMIN_ENTITY)
                || attacker.getEntityData().getBoolean(ADMIN_ENTITY)) return;
        UUID owner = attacker instanceof EntityPlayer ? attacker.getUniqueID()
                : attacker instanceof EntityMilitaryUnit ? SiegeBattle.commander((EntityMilitaryUnit)attacker) : null;
        if (owner == null || !(MilitaryRelations.hostileToPlayer(owner, faction)
                || MilitaryRelations.atWar(MilitaryRelations.serviceFaction(owner), faction))) return;
        EntityPlayerMP player = attacker instanceof EntityPlayerMP ? (EntityPlayerMP)attacker : FactionOffice.online(owner);
        if (!eligible(player) || has(MilitaryEconomy.get().account(owner), "hostile_vehicle")) return;
        Map<UUID, Long> hits = VEHICLE_HITS.computeIfAbsent(vehicle, ignored -> new LinkedHashMap<>());
        hits.put(owner, MilitaryEconomy.now());
        if (hits.size() > 8) hits.remove(hits.keySet().iterator().next());
    }

    static void finishVehicleHits(long now) {
        if (VEHICLE_HITS.isEmpty()) return;
        Iterator<Map.Entry<Entity, Map<UUID, Long>>> iterator = VEHICLE_HITS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Entity, Map<UUID, Long>> hit = iterator.next();
            Entity vehicle = hit.getKey();
            Collection<Long> times = hit.getValue().values();
            times.removeIf(time -> now - time > MilitaryConfig.assistTicks);
            if (MilitaryVehicles.destroyedForCampaign(vehicle)) {
                for (UUID owner : hit.getValue().keySet()) defeat(FactionOffice.online(owner), vehicle, true);
                iterator.remove();
            } else if (vehicle.isDead || times.isEmpty()) iterator.remove();
        }
    }

    static void victory(World world, Occupation site, UUID actor, Collection<UUID> participants,
                        boolean defense, boolean liberated) {
        Set<UUID> contributors = new HashSet<>(participants);
        if (actor != null) contributors.add(actor);
        for (UUID id : contributors) {
            EntityPlayerMP player = FactionOffice.online(id);
            if (!eligible(player) || player.worldObj != world) continue;
            Evidence evidence = evidence(player);
            if (defense) {
                evidence.mark("defended", site.id.toString());
                continue;
            }
            evidence.mark("captures", site.id.toString());
            SiteSignificance significance = SiteSignificance.of(site);
            if (significance == SiteSignificance.BASE) evidence.value("captured_base", 1);
            if (site.category() == SettlementCategory.CITY) evidence.value("captured_city", 1);
            if (site.category() == SettlementCategory.TOWN && significance != SiteSignificance.VILLAGE) evidence.value("captured_town", 1);
            if (hub(world, site)) evidence.value("captured_hub", 1);
            if (liberated) evidence.value("liberated", 1);
            String service = MilitaryRelations.serviceFaction(id);
            if (!service.isEmpty() && !MilitaryRelations.INDEPENDENT.equals(service)) {
                evidence.value("faction_operation", 1);
                if (service.equals(MilitaryRelations.sovereign(site.faction()))) evidence.value("patron_capture", 1);
            }
            Territory holdings = territory(evidence.account, evidence);
            evidence.value("income_sites", holdings.incomeSites);
        }
    }

    private static void force(Evidence evidence, CampaignCapability.Summary force) {
        evidence.value("soldiers", force.soldiers);
        evidence.value("squads", force.fullSquads);
        evidence.value("officers", force.officers);
        evidence.value("veterans", force.veterans);
        evidence.value("elites", force.elites);
        evidence.value("vehicles", force.vehicles);
        evidence.value("crewed_vehicles", force.crewedVehicles);
        if (force.fullSquads > 0 && force.combatVehicles > 0) evidence.value("combined_arms", 1);
    }

    private static Territory territory(MilitaryEconomy.Account account, Evidence evidence) {
        Territory result = new Territory();
        String faction = FactionOffice.founded(account.owner);
        String service = MilitaryRelations.serviceFaction(account.owner);
        Set<String> counted = new HashSet<>();
        Set<String> historic = new HashSet<>();
        for (WorldServer world : DimensionManager.getWorlds()) {
            if (MilitarySites.isShowcase(world)) continue;
            MilitaryRegions regions = MilitaryRegions.enabled(world) ? MilitaryRegions.get(world) : null;
            Map<Long, MilitaryRegions.Sovereignty> sovereignty = new HashMap<>();
            for (Occupation site : WorldSavedData_Flag.get(world).settlements()) {
                boolean donated = MilitaryEconomy.get().revenue.donated(account.owner, site);
                if (evidence != null && donated) evidence.value("donation", 1);
                boolean personal = account.owner.equals(site.owner);
                boolean owned = personal || !faction.isEmpty() && faction.equals(site.faction());
                boolean patron = donated && !service.isEmpty() && service.equals(site.faction());
                if (!site.occupied() || !owned && !patron) continue;
                if (owned) {
                    result.holdings++;
                    NBTTagCompound row = new NBTTagCompound();
                    MilitaryEconomy.get().revenue.describe(account.owner, site, row);
                    if (row.getLong("Income") > 0) result.incomeSites++;
                    if (evidence != null) {
                        if (personal && MilitaryRelations.INDEPENDENT.equals(site.faction())) evidence.value("independent", 1);
                        if (site.category() == SettlementCategory.CITY) evidence.value("city_owner", 1);
                    }
                }
                if (!site.isRegionalSite() || regions == null) continue;
                long regionKey = regions.key(world, site.flagPos[0], site.flagPos[2]);
                MilitaryRegions.Sovereignty region = sovereignty.computeIfAbsent(regionKey, id -> regions.sovereignty(world, id));
                if (region.hub == null || !region.hub.id.equals(site.id) || region.authority == null || region.contested || region.logistics <= 0) continue;
                String key = regionId(world, region.key);
                counted.add(key);
                // Ownership alone can come from administration. Require the existing conquest provenance for history.
                if (patron || account.owner.equals(site.revenueConqueror)
                        || !faction.isEmpty() && faction.equals(site.revenueConquestFaction)) historic.add(key);
            }
        }
        result.regions = counted.size();
        if (evidence != null) evidence.value("controlled_regions", historic.size());
        return result;
    }

    static NBTTagCompound snapshot(EntityPlayerMP player) {
        login(player);
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        CampaignCapability.Summary force = CampaignCapability.get(account.owner);
        Territory holdings = territory(account, null);
        NBTTagCompound data = new NBTTagCompound();
        MilitaryEconomy.get().revenue.describe(account.owner, data);
        NBTTagCompound income = data.getCompoundTag("Revenue");
        data.removeTag("Revenue");
        data.setInteger("Dimension", player.dimension);
        data.setInteger("Stage", account.campaign.stage());
        data.setInteger("RecruitmentTier", account.highestRecruitmentTier);
        data.setInteger("Soldiers", force.soldiers);
        data.setInteger("Vehicles", force.operationalVehicles);
        data.setInteger("Squads", force.squads);
        data.setInteger("Officers", force.officers);
        data.setInteger("CrewedVehicles", force.crewedVehicles);
        data.setDouble("Strength", force.strength);
        data.setInteger("Holdings", holdings.holdings);
        data.setInteger("Regions", holdings.regions);
        data.setLong("Income", income.getLong("Recurring"));
        data.setLong("Upkeep", income.getLong("Wages"));
        NBTTagList rows = new NBTTagList();
        for (CampaignAchievements.Definition entry : CampaignAchievements.all()) {
            boolean complete = account.campaign.complete(entry.id);
            if (entry.hidden && !complete) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", entry.id);
            row.setInteger("Progress", account.campaign.progress(entry));
            row.setBoolean("Complete", complete);
            rows.appendTag(row);
        }
        data.setTag("Achievements", rows);
        return data;
    }

    private static String regionId(World world, long key) { return world.provider.dimensionId + "/" + key; }

    private static Evidence evidence(EntityPlayer player) {
        EntityPlayerMP operator = (EntityPlayerMP)player;
        login(operator);
        return new Evidence(MilitaryEconomy.get().account(player.getUniqueID()), operator);
    }

    private static final class Territory {
        int holdings, regions, incomeSites;
    }

    private static final class Evidence {
        final MilitaryEconomy.Account account;
        final EntityPlayerMP player;

        Evidence(MilitaryEconomy.Account account, EntityPlayerMP player) {
            this.account = account;
            this.player = player;
        }

        void value(String metric, int value) {
            long started = System.nanoTime();
            if (account.campaign.observe(metric, value, this::award)) MilitaryEconomy.get().markDirty();
            evaluations++;
            evaluationNanos += System.nanoTime() - started;
        }

        void mark(String metric, String identity) {
            long started = System.nanoTime();
            if (account.campaign.unique(metric, identity, this::award)) MilitaryEconomy.get().markDirty();
            evaluations++;
            evaluationNanos += System.nanoTime() - started;
        }

        private void award(CampaignAchievements.Definition entry) {
            completions++;
            if (player != null) {
                MilitaryNetwork.campaignAchievement(player, entry.id);
                notifications++;
            }
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO campaign] %s completed %s", account.owner, entry.id);
        }
    }
}
