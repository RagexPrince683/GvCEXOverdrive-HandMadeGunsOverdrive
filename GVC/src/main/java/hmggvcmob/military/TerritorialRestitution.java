package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Offers a settlement's founding faction a peaceful return after a player recaptures it. */
final class TerritorialRestitution {
    private static final String KEY = "TerritorialRestitution";
    private static int expirationTicks = 24000;
    private static int returnReward = 25, refusalPenalty = 10, expiryPenalty = 5;
    private final MilitaryEconomy economy;
    private final Map<UUID, Request> requests = new LinkedHashMap<>();

    TerritorialRestitution(MilitaryEconomy economy) {
        this.economy = economy;
    }

    static void configure(Configuration config) {
        String section = "Military.Restitution";
        expirationTicks = config.getInt("expirationTicks", section, 24000, 20, 12096000,
                "Server world ticks before an unanswered territorial restitution request expires.");
        returnReward = config.getInt("returnAlignment", section, 25, 0, 100,
                "Personal alignment gained with the historical faction for a settlement's first peaceful return.");
        refusalPenalty = config.getInt("refusalPenalty", section, 10, 0, 100,
                "Personal alignment lost with the requesting faction on explicit refusal.");
        expiryPenalty = config.getInt("expirationPenalty", section, 5, 0, 100,
                "Personal alignment lost with the requesting faction when a request expires.");
    }

    void captured(World world, Occupation site, String former, UUID formerOwner, UUID claimant) {
        String homeland = site.civilization(), controller = site.faction();
        if (!site.established || !historicFaction(homeland) || homeland.equals(former) || homeland.equals(controller)
                || !MilitaryRelations.available(former)
                || MilitaryRelations.INDEPENDENT.equals(former) && formerOwner == null
                || site.restitutionOfferedTenure == site.tenure) return;
        UUID recipient = MilitaryRelations.INDEPENDENT.equals(controller) ? site.owner
                : MilitaryRelations.dynamic(controller) ? MilitaryRelations.definition(controller).founder : null;
        if (claimant == null || recipient == null) return;

        Request request = new Request(site, recipient, MilitaryEconomy.now() + expirationTicks);
        if (!validController(request)) return;
        site.restitutionOfferedTenure = site.tenure;
        WorldSavedData_Flag.get(world).markDirty();
        requests.put(site.id, request);
        economy.markDirty();
        EntityPlayerMP player = FactionOffice.online(recipient);
        if (player != null) {
            notify(player, request);
            FactionOffice.send(player, "", false);
        }
    }

    void cancel(UUID settlement) {
        if (requests.remove(settlement) != null) economy.markDirty();
    }

    void cancelFaction(String faction) {
        if (requests.values().removeIf(request -> faction.equals(request.controller) || faction.equals(request.homeland))) {
            economy.markDirty();
        }
    }

    void login(EntityPlayerMP player) {
        long now = MilitaryEconomy.now();
        for (Request request : requests.values()) {
            if (!request.notified && request.expiresAt > now && request.recipient.equals(player.getUniqueID())
                    && validController(request)) notify(player, request);
        }
    }

    private void notify(EntityPlayerMP player, Request request) {
        player.addChatMessage(new ChatComponentTranslation("gvc.faction.office.restitution_notice",
                MilitaryRelations.displayName(request.homeland), SiteNames.chat(request.siteType)));
        request.notified = true;
        economy.markDirty();
    }

    NBTTagList snapshot(UUID viewer) {
        NBTTagList rows = new NBTTagList();
        long now = MilitaryEconomy.now();
        for (Request request : requests.values()) {
            if (!request.recipient.equals(viewer) || request.expiresAt <= now || !validController(request)) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", request.token.toString());
            row.setString("Name", SiteNames.fallback(request.siteType));
            row.setString("SiteType", request.siteType);
            row.setString("Homeland", MilitaryRelations.displayName(request.homeland));
            row.setInteger("Dimension", request.dimension);
            row.setInteger("X", request.x);
            row.setInteger("Z", request.z);
            row.setInteger("Seconds", (int)((request.expiresAt - now + 19) / 20));
            row.setInteger("Reward", request.eligibleForReward ? returnReward : 0);
            row.setInteger("Penalty", refusalPenalty);
            rows.appendTag(row);
        }
        return rows;
    }

    String respond(UUID actor, String action, UUID token) {
        if (token == null) return "restitution_unavailable";
        Request request = requests.values().stream().filter(row -> token.equals(row.token)).findFirst().orElse(null);
        if (request == null || !request.recipient.equals(actor) || !validController(request)) return "restitution_unavailable";
        long now = MilitaryEconomy.now();
        if (now >= request.expiresAt) return "restitution_unavailable";
        World world = DimensionManager.getWorld(request.dimension);
        Occupation site = world == null ? null : WorldSavedData_Flag.get(world).byId(request.settlement);
        if (requests.get(request.settlement) != request || world != null && !request.matches(site)) {
            cancel(request.settlement);
            return "restitution_unavailable";
        }
        if ("defer".equals(action)) return "restitution_deferred";
        if ("decline".equals(action)) {
            cancel(request.settlement);
            MilitaryReputation.restitution(actor, request.homeland, -refusalPenalty);
            return "restitution_declined";
        }
        if (!"accept".equals(action)) return "restitution_unavailable";
        if (world == null) return "restitution_dimension";
        if (site.attacked) return "restitution_siege";
        TerritoryCapture.transfer(world, site, request.homeland, null);
        cancel(site.id);
        if (!site.restitutionRewardSpent) {
            site.restitutionRewardSpent = true;
            WorldSavedData_Flag.get(world).markDirty();
            MilitaryReputation.restitution(actor, request.homeland, returnReward);
        }
        return "restitution_returned";
    }

    void expire(long now) {
        List<Request> expired = new ArrayList<>();
        for (Request request : requests.values()) {
            if (request.expiresAt <= now) expired.add(request);
        }
        for (Request request : expired) {
            if (requests.get(request.settlement) != request) continue;
            World world = DimensionManager.getWorld(request.dimension);
            Occupation site = world == null ? null : WorldSavedData_Flag.get(world).byId(request.settlement);
            if (requests.get(request.settlement) != request) continue;
            cancel(request.settlement);
            if (!validController(request) || world != null && !request.matches(site)) continue;
            MilitaryReputation.restitution(request.recipient, request.homeland, -expiryPenalty);
            EntityPlayerMP player = FactionOffice.online(request.recipient);
            if (player != null) {
                player.addChatMessage(new ChatComponentTranslation("gvc.faction.office.restitution_expired_notice",
                        MilitaryRelations.displayName(request.homeland), SiteNames.chat(request.siteType)));
            } else {
                MilitaryEconomy.Account account = economy.account(request.recipient);
                if (account.factionNotice.isEmpty()) {
                    account.factionNotice = "restitution_expired";
                    economy.changed(account);
                }
            }
        }
    }

    private static boolean historicFaction(String faction) {
        return MilitaryRelations.available(faction) && !MilitaryRelations.dynamic(faction)
                && !MilitaryRelations.INDEPENDENT.equals(faction) && !MilitaryRelations.permanentlyHostile(faction);
    }

    private boolean validController(Request request) {
        if (!historicFaction(request.homeland)) return false;
        if (MilitaryRelations.INDEPENDENT.equals(request.controller)) return true;
        MilitaryRelations.Faction profile = MilitaryRelations.definition(request.controller);
        return MilitaryRelations.dynamic(request.controller) && MilitaryRelations.available(request.controller)
                && request.controller.equals(MilitaryRelations.sovereign(request.controller))
                && request.recipient.equals(profile.founder)
                && MilitaryRelations.member(economy.findAccount(request.recipient), request.controller);
    }

    void read(NBTTagCompound root) {
        NBTTagList rows = root.getTagList(KEY, 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            Request request = Request.read(rows.getCompoundTagAt(i));
            if (request != null && validController(request)) requests.put(request.settlement, request);
            else economy.markDirty();
        }
    }

    void write(NBTTagCompound root) {
        NBTTagList rows = new NBTTagList();
        for (Request request : requests.values()) rows.appendTag(request.write());
        root.setTag(KEY, rows);
    }

    private static final class Request {
        final UUID settlement, token, recipient;
        final String siteType, homeland, controller;
        final int tenure, dimension, x, z;
        final long expiresAt;
        final boolean eligibleForReward;
        boolean notified;

        Request(Occupation site, UUID recipient, long expiresAt) {
            settlement = site.id;
            token = UUID.randomUUID();
            this.recipient = recipient;
            siteType = site.type;
            homeland = site.civilization();
            controller = site.faction();
            tenure = site.tenure;
            dimension = site.dimension();
            x = site.flagPos[0];
            z = site.flagPos[2];
            this.expiresAt = expiresAt;
            eligibleForReward = !site.restitutionRewardSpent;
        }

        private Request(NBTTagCompound row, UUID settlement, UUID token, UUID recipient) {
            this.settlement = settlement;
            this.token = token;
            this.recipient = recipient;
            siteType = row.getString("SiteType");
            homeland = row.getString("Homeland");
            controller = row.getString("Controller");
            tenure = row.getInteger("Tenure");
            dimension = row.getInteger("Dimension");
            x = row.getInteger("X");
            z = row.getInteger("Z");
            expiresAt = row.getLong("ExpiresAt");
            eligibleForReward = row.getBoolean("EligibleForReward");
            notified = row.getBoolean("Notified");
        }

        boolean matches(Occupation site) {
            return site != null && site.occupied() && site.tenure == tenure && controller.equals(site.faction())
                    && homeland.equals(site.civilization())
                    && (MilitaryRelations.INDEPENDENT.equals(controller) ? recipient.equals(site.owner) : site.owner == null);
        }

        static Request read(NBTTagCompound row) {
            UUID settlement = MilitaryEconomy.parseUuid(row.getString("Settlement"));
            UUID token = MilitaryEconomy.parseUuid(row.getString("Token"));
            UUID recipient = MilitaryEconomy.parseUuid(row.getString("Recipient"));
            return settlement == null || token == null || recipient == null || row.getLong("ExpiresAt") <= 0
                    ? null : new Request(row, settlement, token, recipient);
        }

        NBTTagCompound write() {
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Settlement", settlement.toString());
            row.setString("Token", token.toString());
            row.setString("Recipient", recipient.toString());
            row.setString("SiteType", siteType);
            row.setString("Homeland", homeland);
            row.setString("Controller", controller);
            row.setInteger("Tenure", tenure);
            row.setInteger("Dimension", dimension);
            row.setInteger("X", x);
            row.setInteger("Z", z);
            row.setLong("ExpiresAt", expiresAt);
            row.setBoolean("EligibleForReward", eligibleForReward);
            row.setBoolean("Notified", notified);
            return row;
        }

    }
}
