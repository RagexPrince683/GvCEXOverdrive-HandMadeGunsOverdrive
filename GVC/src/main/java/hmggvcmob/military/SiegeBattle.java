package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A local, loaded battlefield sample. Entity references never enter settlement saves. */
final class SiegeBattle {
    static final int OBJECTIVE_RADIUS = 14;
    static final int CONTACT_TICKS = 1200;
    final List<EntityMilitaryUnit> units = new ArrayList<>();
    final List<EntityPlayer> players = new ArrayList<>();
    final Force defense = new Force();
    boolean unloaded;
    int standing, reinforcement;

    SiegeBattle(World world, Occupation site, long now) {
        Set<UUID> observed = new HashSet<>();
        for (Object entry : world.getEntitiesWithinAABB(EntityMilitaryUnit.class, battleArea(site))) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entry;
            if (!unit.isEntityAlive() || !local(site, unit)) continue;
            if (assigned(site, unit) && unit.belongsTo(site)) {
                observed.add(unit.getUniqueID());
                TerritoryCapture.trackDefender(unit, site);
                defense.add(unit, objective(site, unit));
                if (unit.isSiegeWave()) reinforcement++;
                else standing++;
            } else if (unit.homeSite() == null || unit.belongsToCurrentOccupation()) {
                units.add(unit);
            }
        }
        Iterator<Map.Entry<UUID, SiegeState.Defender>> roster = site.siege.defenders.entrySet().iterator();
        while (roster.hasNext()) {
            Map.Entry<UUID, SiegeState.Defender> entry = roster.next();
            if (observed.contains(entry.getKey())) continue;
            SiegeState.Defender defender = entry.getValue();
            if (MilitarySites.loadedChunk(world, defender.x, defender.z) == null) {
                unloaded = true;
                defender.missingSince = -1;
            } else if (defender.missingSince < 0) defender.missingSince = now;
            else if (now - defender.missingSince >= 100) {
                roster.remove();
                hmggvcmob.world.WorldSavedData_Flag.get(world).markDirty();
            }
        }
        for (Object entry : world.getEntitiesWithinAABB(EntityPlayer.class, battleArea(site))) {
            EntityPlayer player = (EntityPlayer)entry;
            if (!eligible(player) || !local(site, player)) continue;
            if (!player.capabilities.isCreativeMode
                    && defends(site, MilitaryRelations.serviceFaction(player.getUniqueID()), player.getUniqueID())
                    && objective(site, player)) {
                defense.strength += 2;
                defense.objectiveStrength += 2;
            }
            players.add(player);
        }
    }

    static boolean eligible(EntityPlayer player) {
        return player.isEntityAlive() && !player.isPlayerSleeping()
                && (!player.capabilities.disableDamage || player.capabilities.isCreativeMode);
    }

    static boolean campaignPlayer(EntityPlayer player) {
        return eligible(player) && !player.capabilities.isCreativeMode
                && !(player instanceof net.minecraftforge.common.util.FakePlayer);
    }

    static UUID commander(EntityMilitaryUnit unit) {
        if (unit.owner() != null) return unit.owner();
        PlatoonOBJ formation = unit.getPlatoon();
        return formation == null ? null : formation.managedOwner();
    }

    static boolean assigned(Occupation site, EntityMilitaryUnit unit) {
        return site.id.equals(unit.homeSite()) && commander(unit) == null
                && defends(site, unit.faction(), unit.territorialOwner());
    }

    static boolean defends(Occupation site, String faction, UUID owner) {
        return site.occupied() && (site.owner != null ? site.owner.equals(owner)
                : !site.faction().isEmpty() && site.faction().equals(faction));
    }

    static int radius(Occupation site) {
        return Math.min(96, Math.max(24, Math.max(site.radius, site.footprint + 10)));
    }

    private static AxisAlignedBB battleArea(Occupation site) {
        int[] p = site.flagPos;
        int radius = radius(site);
        int low = site.underground ? 5 : 24;
        int high = site.underground ? 7 : 56;
        AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(p[0] - radius, p[1] - low, p[2] - radius,
                p[0] + radius + 1, p[1] + high + 1, p[2] + radius + 1);
        if (site.distributed()) for (SettlementFootprint part : site.bounds()) {
            bounds.minX = Math.min(bounds.minX, part.minX); bounds.maxX = Math.max(bounds.maxX, part.maxX + 1);
            bounds.minZ = Math.min(bounds.minZ, part.minZ); bounds.maxZ = Math.max(bounds.maxZ, part.maxZ + 1);
            bounds.minY = Math.min(bounds.minY, part.minY); bounds.maxY = Math.max(bounds.maxY, part.maxY + 1);
        }
        return bounds;
    }

    static boolean objective(Occupation site, Entity entity) {
        return horizontal(site, entity) <= OBJECTIVE_RADIUS * OBJECTIVE_RADIUS
                && Math.abs(entity.boundingBox.minY - site.flagPos[1] - 1) <= (site.underground ? 3 : 6);
    }

    static boolean local(Occupation site, Entity entity) {
        double y = entity.boundingBox.minY;
        int height = site.flagPos[1];
        if (objective(site, entity)) return true;
        boolean nearCore = horizontal(site, entity) <= radius(site) * radius(site);
        if (!nearCore && !site.distributed()) return false;
        for (SettlementFootprint component : site.bounds())
            if (component.contains(entity.posX, y, entity.posZ)) return true;
        if (!nearCore || site.underground) return false;
        return y >= height - 12 && y <= height + 14;
    }

    static double horizontal(Occupation site, Entity entity) {
        double dx = entity.posX - site.flagPos[0] - .5;
        double dz = entity.posZ - site.flagPos[2] - .5;
        return dx * dx + dz * dz;
    }

    Force npc(Occupation site, String faction, Set<UUID> alliedFormations) {
        Force force = new Force();
        for (EntityMilitaryUnit unit : units) {
            if (commander(unit) != null || unit.territorialOwner() != null) continue;
            PlatoonOBJ squad = unit.getPlatoon();
            if (!faction.equals(unit.faction()) && !(SiegeRules.allied && squad != null
                    && alliedFormations.contains(squad.id()) && MilitaryRelations.factionRelation(faction, unit.faction()) > 0)) continue;
            force.add(unit, objective(site, unit));
        }
        return force;
    }

    Force player(Occupation site, String faction, UUID actor) {
        Force force = new Force();
        for (EntityPlayer player : players) {
            UUID id = player.getUniqueID();
            if (actor.equals(id)) {
                force.leader = true;
                if (objective(site, player)) force.objectiveStrength += 2;
            } else if (!MilitaryRelations.INDEPENDENT.equals(faction) && faction.equals(MilitaryRelations.serviceFaction(id))
                    && objective(site, player)) {
                force.objectiveStrength += 2;
                force.participants.add(id);
            } else if (campaignPlayer(player) && objective(site, player)
                    && CampaignResistance.supporting(site, id, player.worldObj.getTotalWorldTime())) {
                force.objectiveStrength += 2;
                force.participants.add(id);
            }
        }
        for (EntityMilitaryUnit unit : units) {
            UUID owner = commander(unit);
            String unitSide = owner == null ? MilitaryRelations.sovereign(unit.faction()) : MilitaryRelations.serviceFaction(owner);
            if (!actor.equals(owner) && (MilitaryRelations.INDEPENDENT.equals(faction) || !faction.equals(unitSide))
                    && (owner == null || !CampaignResistance.supporting(site, owner, unit.worldObj.getTotalWorldTime()))) continue;
            boolean onObjective = objective(site, unit);
            force.add(unit, onObjective);
            if (onObjective && owner != null && !owner.equals(actor)) force.participants.add(owner);
        }
        return force;
    }

    static final class Force {
        final Set<UUID> formations = new HashSet<>();
        final Set<UUID> participants = new HashSet<>();
        final Set<UUID> hulls = new HashSet<>();
        final List<EntityMilitaryUnit> ground = new ArrayList<>();
        int strength, infantry, objectiveStrength;
        boolean leader;

        void add(EntityMilitaryUnit unit, boolean objective) {
            PlatoonOBJ squad = unit.getPlatoon();
            if (squad != null && (squad.ceasesFire() || squad.isRouting(unit.worldObj.getTotalWorldTime()))) return;
            Entity hull = MilitaryVehicles.vehicleOf(unit.ridingEntity);
            int value;
            if (hull != null) {
                if (unit.isGroundPassenger() || !MilitaryVehicles.liveCombatVehicle(hull) || !hulls.add(hull.getUniqueID())) return;
                String capability = MilitaryVehicles.crewType(hull);
                if (capability.isEmpty()) return;
                value = "artillery".equals(capability) || "armor".equals(capability) || "tank".equals(capability) ? 10 : 5;
            } else {
                if (unit.ridingEntity != null || unit.getHeldItem() == null) return;
                value = unit.troopSkill().ordinal() >= TroopSkill.VETERAN.ordinal() ? 3 : 2;
                ground.add(unit);
                if (objective) infantry++;
            }
            value = Math.max(1, MathHelper.ceiling_float_int(value * unit.getHealth() / unit.getMaxHealth()));
            strength += value;
            if (objective && hull == null) objectiveStrength += value;
            if (squad != null) formations.add(squad.id());
        }
    }
}
