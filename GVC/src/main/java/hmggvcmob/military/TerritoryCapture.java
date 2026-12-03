package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One capture state machine for independent charters, pledged players and NPC assaults. */
public final class TerritoryCapture {
    private static final int HOLD_RADIUS = 12;
    private static final int ABANDON_TICKS = 200;
    private static final int MAX_PRESSURE = 4;

    private TerritoryCapture() {}

    public static boolean open(EntityPlayer player, TileEntityFlag flag) {
        if (!MilitaryConfig.occupation || !MilitaryConfig.factionCapture || flag.vehicleBaseType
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
        if (world.getClosestPlayer(p[0] + .5, p[1] + .5, p[2] + .5, radius + 64) == null) return;
        AxisAlignedBB area = box(site, radius);
        long now = world.getTotalWorldTime();
        UUID actor = site.claimant;
        String attacker = site.attackingFaction;
        MilitaryRegions.Power defender = new MilitaryRegions.Power(site.faction(), site.owner);
        int defended = 0, support = 0;
        boolean actorPresent = false, crossfire = false;
        Map<String, Integer> attackers = new HashMap<>();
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
            if (actor != null && supports(actor, attacker, owner, unit.faction())) support++;
            else if (owner == null && (MilitaryRelations.atWar(site.faction(), unit.faction())
                    || actor == null && attacker.equals(unit.faction()))) attackers.merge(unit.faction(), 1, Integer::sum);
        }
        for (Object entry : world.getEntitiesWithinAABB(EntityPlayer.class, box(site, HOLD_RADIUS))) {
            EntityPlayer player = (EntityPlayer)entry;
            if (!player.isEntityAlive() || player.capabilities.disableDamage && !player.capabilities.isCreativeMode
                    || distance(site, player.posX, player.posY, player.posZ) > HOLD_RADIUS * HOLD_RADIUS) continue;
            UUID id = player.getUniqueID();
            if (id.equals(actor)) actorPresent = attacker.equals(claimFaction(id));
            else if (site.occupied() && defends(defender, MilitaryRelations.allegiance(id), id)) defended++;
            else if (actor != null && attacker.equals(MilitaryRelations.allegiance(id))) support++;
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
            if (now - site.lastCapturePresence >= ABANDON_TICKS) {
                clear(site);
                dirty(world, site);
            }
            return;
        }
        site.lastCapturePresence = now;
        site.capturePressure = competing ? 0 : Math.min(MAX_PRESSURE, Math.max(0, presence - defended));
        site.holdBlocked = site.capturePressure == 0;
        if (site.holdBlocked) return;
        int phaseTicks = MilitaryConfig.captureHoldTicks;
        site.captureTicks = Math.min(phaseTicks * 2, site.captureTicks + elapsed * site.capturePressure);
        int height = Math.abs(phaseTicks - site.captureTicks);
        site.control = (int)((long)MilitaryConfig.captureStrength * height / phaseTicks);
        if (site.captureTicks < phaseTicks * 2) {
            WorldSavedData_Flag.get(world).markDirty();
            return;
        }
        String former = site.faction();
        transfer(world, site, attacker, MilitaryRelations.INDEPENDENT.equals(attacker) ? actor : null);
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
        site.attackingFaction = "";
        site.lastCapturePresence = 0;
        site.captureTicks = 0;
        site.capturePressure = 0;
        site.attacked = false;
        site.holdBlocked = false;
        site.control = site.occupied() ? MilitaryConfig.captureStrength : 0;
    }

    static void transfer(World world, Occupation site, String faction, UUID owner) {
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

    private static void dirty(World world, Occupation site) {
        WorldSavedData_Flag.get(world).markDirty();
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

    private static boolean eligible(EntityPlayer player, Occupation site) {
        String faction = claimFaction(player.getUniqueID());
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
        return site.capturable() && MilitaryConfig.factionCapture && definition != null && definition.enabled
                && definition.settlementCapture && !MilitaryRelations.permanentlyHostile(faction)
                && !MilitaryRelations.hostileToPlayer(player.getUniqueID(), faction)
                && (!site.occupied() || !defends(new MilitaryRegions.Power(site.faction(), site.owner), faction, player.getUniqueID()));
    }

    static NBTTagCompound nearby(EntityPlayer player) {
        NBTTagCompound result = new NBTTagCompound();
        Occupation site = nearbyPost(player);
        if (site == null) return result;
        UUID id = player.getUniqueID();
        result.setString("Id", site.id.toString());
        result.setString("Faction", TerritoryAtlas.powerName(site.faction(), site.owner));
        result.setInteger("Color", TerritoryAtlas.powerColor(site.faction(), site.owner));
        result.setString("Civilization", MilitaryRelations.displayName(site.civilization()));
        result.setString("Type", site.type);
        result.setString("State", site.attacked ? Occupation.State.CONTESTED.name() : site.state.name());
        result.setString("Classification", site.classification().name());
        result.setBoolean("Beacon", site.hasBeaconService());
        result.setString("Hierarchy", site.hierarchy);
        result.setInteger("TraderStations", site.traders().size());
        result.setBoolean("Claim", site.attackingFaction.isEmpty() && eligible(player, site));
        result.setBoolean("Neutralize", id.equals(site.claimant));
        result.setInteger("CaptureTicks", site.captureTicks);
        result.setInteger("HoldTicks", MilitaryConfig.captureHoldTicks * 2);
        result.setInteger("PhaseTicks", MilitaryConfig.captureHoldTicks);
        result.setInteger("CapturePressure", site.capturePressure);
        result.setBoolean("HoldBlocked", site.holdBlocked);
        return result;
    }

    static String resolve(EntityPlayer player, String id, boolean claim) {
        Occupation site = nearbyPost(player);
        if (site == null || !site.id.toString().equals(id)) return "capture_denied";
        UUID owner = player.getUniqueID();
        if (claim && site.attackingFaction.isEmpty() && eligible(player, site)) {
            begin(player.worldObj, site, claimFaction(owner), owner);
            return "capture_started";
        }
        if (!claim && owner.equals(site.claimant)) {
            clear(site);
            dirty(player.worldObj, site);
            return "capture_cancelled";
        }
        return "capture_denied";
    }

    private static Occupation nearbyPost(EntityPlayer player) {
        if (!MilitaryConfig.occupation) return null;
        TileEntityFlag flag = TileEntityFlag.findNearest(player.worldObj, player.posX, player.posY, player.posZ, HOLD_RADIUS, false,
                tile -> !tile.vehicleBaseType && !tile.campObj.isOneTime && !tile.campObj.isRaidType);
        return flag == null ? null : flag.occupation();
    }
}
