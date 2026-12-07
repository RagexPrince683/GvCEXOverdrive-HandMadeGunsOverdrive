package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One capture state machine for independent charters, pledged players and NPC assaults. */
public final class TerritoryCapture {
    private static final int HOLD_RADIUS = 12;
    private static final int ABANDON_TICKS = 200;
    private static final int MAX_PRESSURE = 4;

    private TerritoryCapture() {}

    public static boolean open(EntityPlayer player, TileEntityFlag flag) {
        if (!MilitaryConfig.occupation || flag.vehicleBaseType
                || flag.campObj == null || flag.campObj.isOneTime || flag.campObj.isRaidType) return false;
        if (player instanceof EntityPlayerMP) {
            TerritoryAtlas.send((EntityPlayerMP)player, TerritoryAtlas.OUTPOST_PAGE, "");
        }
        return true;
    }

    static void update(World world, Occupation site, int elapsed) {
        if (!MilitaryConfig.factionCapture || !site.capturable()) return;
        int[] p = site.flagPos;
        int radius = Math.min(site.radius, 24);
        if (world.getClosestPlayer(p[0] + .5, p[1] + .5, p[2] + .5, radius + 64) == null) {
            expire(world, site);
            return;
        }
        expire(world, site);
        AxisAlignedBB area = box(site, radius);
        long now = world.getTotalWorldTime();
        UUID actor = site.claimant;
        String attacker = site.attackingFaction;
        MilitaryRegions.Power defender = new MilitaryRegions.Power(site.faction(), site.owner);
        int defended = 0, support = 0;
        boolean actorPresent = false, crossfire = false;
        Map<String, Integer> attackers = new HashMap<>();
        Set<UUID> contributing = new HashSet<>();
        for (Object entry : world.getEntitiesWithinAABB(EntityMilitaryUnit.class, area)) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entry;
            if (!unit.isEntityAlive()) continue;
            UUID owner = unit.territorialOwner();
            if (owner == null) owner = unit.owner();
            boolean inHold = distance(site, unit.posX, unit.posY, unit.posZ) <= HOLD_RADIUS * HOLD_RADIUS;
            if (actor != null && actor.equals(owner)) {
                if (inHold) support++;
                continue;
            }
            if (site.occupied() && defends(defender, unit.faction(), owner)) {
                defended++;
                continue;
            }
            if (!inHold) continue;
            if (actor != null && supports(actor, attacker, owner, unit.faction())) {
                support++;
                if (owner != null) contributing.add(owner);
            } else if (owner == null && (MilitaryRelations.atWar(site.faction(), unit.faction())
                    || actor == null && attacker.equals(unit.faction()))) attackers.merge(unit.faction(), 1, Integer::sum);
        }
        for (Object entry : world.getEntitiesWithinAABB(EntityPlayer.class, box(site, HOLD_RADIUS))) {
            EntityPlayer player = (EntityPlayer)entry;
            if (!player.isEntityAlive() || player.capabilities.disableDamage && !player.capabilities.isCreativeMode
                    || distance(site, player.posX, player.posY, player.posZ) > HOLD_RADIUS * HOLD_RADIUS) continue;
            UUID id = player.getUniqueID();
            if (id.equals(actor)) actorPresent = attacker.equals(claimFaction(id));
            else if (site.occupied() && defends(defender, MilitaryRelations.allegiance(id), id)) defended++;
            else if (actor != null && attacker.equals(MilitaryRelations.allegiance(id))) {
                support++;
                contributing.add(id);
            }
            else if (site.occupied() && MilitaryRelations.hostileToPlayer(id, site.faction())) crossfire = true;
        }
        if (attacker.isEmpty()) {
            if (attackers.isEmpty() || !site.occupied()) return;
            attacker = attackers.entrySet().stream().filter(entry -> entry.getValue() >= 2)
                    .sorted(java.util.Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                            .thenComparing(Map.Entry::getKey))
                    .map(Map.Entry::getKey).findFirst().orElse("");
            if (attacker.isEmpty()) return;
            begin(world, site, attacker, null);
        }
        int presence = actor == null ? attackers.getOrDefault(attacker, 0) : 1 + support;
        if (actor == null) actorPresent = presence >= 2;
        final String lead = attacker;
        boolean competing = crossfire || attackers.keySet().stream()
                .anyMatch(faction -> !lead.equals(faction));
        if (!actorPresent) {
            site.holdBlocked = true;
            site.capturePressure = 0;
            return;
        }
        site.lastCapturePresence = now;
        site.capturePressure = competing ? 0 : Math.min(MAX_PRESSURE, Math.max(0, presence - defended));
        site.holdBlocked = site.capturePressure == 0;
        if (site.holdBlocked) return;
        int phaseTicks = MilitaryConfig.captureHoldTicks;
        site.captureTicks = Math.min(phaseTicks * 2, site.captureTicks + elapsed * site.capturePressure);
        for (UUID id : contributing) {
            if (site.captureParticipation.containsKey(id) || site.captureParticipation.size() < 32) {
                site.captureParticipation.merge(id, elapsed, (a, b) -> Math.min(phaseTicks * 2, a + b));
            }
        }
        int height = Math.abs(phaseTicks - site.captureTicks);
        site.control = (int)((long)MilitaryConfig.captureStrength * height / phaseTicks);
        if (site.captureTicks < phaseTicks * 2) {
            WorldSavedData_Flag.get(world).markDirty();
            return;
        }
        String former = site.faction();
        if (actor != null) {
            EntityPlayer leader = world.func_152378_a(actor);
            if (leader != null) MilitaryReputation.capture(leader, site, true);
            for (UUID id : contributing) {
                EntityPlayer participant = world.func_152378_a(id);
                if (participant != null && site.captureParticipation.getOrDefault(id, 0) >= phaseTicks / (2 * MAX_PRESSURE)) {
                    MilitaryReputation.capture(participant, site, true);
                }
            }
            site.captureRewardSpent = true;
        }
        changeControl(world, site, attacker, MilitaryRelations.INDEPENDENT.equals(attacker) ? actor : null);
        if (actor != null) {
            MilitaryQuests.control(world, site, actor, former);
            EntityPlayer player = world.func_152378_a(actor);
            if (player != null) player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.result.occupied"));
        }
    }

    private static boolean supports(UUID actor, String faction, UUID owner, String soldierFaction) {
        return actor.equals(owner) || faction.equals(soldierFaction) && !MilitaryRelations.INDEPENDENT.equals(faction)
                && (owner == null || faction.equals(MilitaryRelations.allegiance(owner)));
    }

    private static boolean defends(MilitaryRegions.Power defender, String faction, UUID owner) {
        if (defender.owner != null) return defender.owner.equals(owner);
        return !defender.faction.isEmpty() && defender.faction.equals(faction);
    }

    private static AxisAlignedBB box(Occupation site, int radius) {
        int[] p = site.flagPos;
        int vertical = site.underground ? 5 : 10;
        return AxisAlignedBB.getBoundingBox(p[0] - radius, p[1] - vertical, p[2] - radius,
                p[0] + radius + 1, p[1] + vertical + 1, p[2] + radius + 1);
    }

    private static double distance(Occupation site, double x, double y, double z) {
        int[] p = site.flagPos;
        double dx = x - p[0] - .5, dy = y - p[1] - .5, dz = z - p[2] - .5;
        return dx * dx + dy * dy + dz * dz;
    }

    private static void begin(World world, Occupation site, String faction, UUID owner) {
        site.claimant = owner;
        site.attackingFaction = faction;
        site.lastCapturePresence = world.getTotalWorldTime();
        site.captureTicks = site.occupied() ? 0 : MilitaryConfig.captureHoldTicks;
        site.capturePressure = 0;
        site.attacked = true;
        dirty(world, site);
    }

    private static void clear(Occupation site) {
        site.claimant = null;
        site.captureParticipation.clear();
        site.attackingFaction = "";
        site.lastCapturePresence = 0;
        site.captureTicks = 0;
        site.capturePressure = 0;
        site.attacked = false;
        site.holdBlocked = false;
        site.control = site.occupied() ? MilitaryConfig.captureStrength : 0;
    }

    static void transfer(World world, Occupation site, String faction, UUID owner) {
        site.captureRewardSpent = true;
        changeControl(world, site, faction, owner);
    }

    private static void changeControl(World world, Occupation site, String faction, UUID owner) {
        site.setFaction(faction);
        site.owner = owner;
        site.state = Occupation.State.FACTION_CONTROLLED;
        site.occupiedSince = world.getTotalWorldTime();
        site.nextReinforcement = site.occupiedSince + Math.max(600, MilitaryConfig.reinforcementInterval);
        site.tenure++;
        site.garrison = null;
        site.patrol = null;
        clear(site);
        FactionStandard.update(world, site);
        dirty(world, site);
    }

    private static void expire(World world, Occupation site) {
        if (!site.attackingFaction.isEmpty() && world.getTotalWorldTime() - site.lastCapturePresence >= ABANDON_TICKS) {
            clear(site);
            dirty(world, site);
        }
    }

    private static void dirty(World world, Occupation site) {
        WorldSavedData_Flag.get(world).territoryChanged();
        int[] p = site.flagPos;
        world.markBlockForUpdate(p[0], p[1], p[2]);
    }

    static boolean targetingClaimant(EntityMilitaryUnit unit, EntityPlayer player) {
        if (unit.worldObj.isRemote || unit.homeSite() == null) return false;
        Occupation site = WorldSavedData_Flag.get(unit.worldObj).byId(unit.homeSite());
        return site != null && player.getUniqueID().equals(site.claimant) && site.faction().equals(unit.faction());
    }

    private static String claimFaction(UUID player) {
        String pledge = MilitaryRelations.allegiance(player);
        return pledge.isEmpty() ? MilitaryRelations.INDEPENDENT : pledge;
    }

    private static String startRestriction(EntityPlayer player, Occupation site, boolean local) {
        if (!MilitaryConfig.occupation || !MilitaryConfig.factionCapture || !site.capturable()) return "capture_disabled";
        if (!local) return "capture_distance";
        if (!site.attackingFaction.isEmpty()) return "capture_in_progress";
        if (!player.isEntityAlive() || player.isPlayerSleeping()) return "capture_player";
        UUID id = player.getUniqueID();
        String faction = claimFaction(id);
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
        if (definition == null || !definition.enabled || !definition.settlementCapture
                || MilitaryRelations.hostileToPlayer(id, faction)) return "capture_permission";
        if (site.occupied() && defends(new MilitaryRegions.Power(site.faction(), site.owner), faction, id)) return "capture_friendly";
        return "capture_ready";
    }

    private static boolean local(EntityPlayer player, Occupation site) {
        int[] p = site.flagPos;
        return distance(site, player.posX, player.posY, player.posZ) <= HOLD_RADIUS * HOLD_RADIUS
                && MilitarySites.loadedChunk(player.worldObj, p[0] >> 4, p[2] >> 4) != null
                && player.worldObj.getTileEntity(p[0], p[1], p[2]) instanceof TileEntityFlag;
    }

    static void describe(EntityPlayer player, Occupation site, NBTTagCompound result) {
        boolean local = local(player, site);
        String reason = startRestriction(player, site, local);
        result.setString("CaptureReason", reason);
        result.setBoolean("Local", local);
        result.setBoolean("Claim", "capture_ready".equals(reason));
        result.setBoolean("Neutralize", local && player.getUniqueID().equals(site.claimant));
        result.setInteger("CaptureTicks", site.captureTicks);
        result.setInteger("HoldTicks", MilitaryConfig.captureHoldTicks * 2);
        result.setInteger("PhaseTicks", MilitaryConfig.captureHoldTicks);
        result.setInteger("CapturePressure", site.capturePressure);
        result.setBoolean("HoldBlocked", site.holdBlocked);
        result.setString("State", site.attacked ? Occupation.State.CONTESTED.name() : site.state.name());
        result.setInteger("GarrisonLimit", site.personnelLimit(false));
        result.setBoolean("Garrison", site.garrison != null);
        NBTTagList services = new NBTTagList();
        Set<String> roles = new java.util.LinkedHashSet<>();
        for (Occupation.TraderLocation location : site.traders()) roles.add(location.role);
        for (String role : roles) services.appendTag(new net.minecraft.nbt.NBTTagString(role));
        result.setTag("ServiceRoles", services);
        if (result.getBoolean("Claim") || result.getBoolean("Neutralize")) {
            result.setTag("CaptureStart", MilitaryReputation.capturePreview(player, site, false));
            result.setTag("CaptureFinish", MilitaryReputation.capturePreview(player, site, true));
        }
    }

    static String resolve(EntityPlayer player, String id, boolean claim) {
        UUID target = MilitaryEconomy.parseUuid(id);
        Occupation site = target == null ? null : WorldSavedData_Flag.get(player.worldObj).byId(target);
        if (site == null || !local(player, site)) return "capture_distance";
        expire(player.worldObj, site);
        UUID owner = player.getUniqueID();
        if (claim) {
            String reason = startRestriction(player, site, true);
            if (!"capture_ready".equals(reason)) return reason;
            MilitaryReputation.capture(player, site, false);
            begin(player.worldObj, site, claimFaction(owner), owner);
            return "capture_started";
        }
        if (owner.equals(site.claimant)) {
            clear(site);
            dirty(player.worldObj, site);
            return "capture_cancelled";
        }
        return "capture_denied";
    }

    static NBTTagCompound nearby(EntityPlayer player) {
        NBTTagCompound result = new NBTTagCompound();
        Occupation post = nearbyPost(player);
        if (post != null) {
            result.setString("Id", post.id.toString());
            result.setString("Type", post.type);
            result.setString("SiteName", SiteNames.fallback(post.type));
            result.setString("Faction", TerritoryAtlas.powerName(post.faction(), post.owner));
            result.setString("Civilization", MilitaryRelations.displayName(post.civilization()));
            describe(player, post, result);
        }
        return result;
    }

    static Occupation nearbyPost(EntityPlayer player) {
        if (!MilitaryConfig.occupation) return null;
        TileEntityFlag flag = TileEntityFlag.findNearest(player.worldObj, player.posX, player.posY, player.posZ, HOLD_RADIUS, false,
                tile -> !tile.vehicleBaseType && tile.campObj != null && !tile.campObj.isOneTime && !tile.campObj.isRaidType);
        return flag == null ? null : flag.occupation();
    }
}
