package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RegionalForces {
    static final int LEASE = 15000;
    private static final Map<World, Map<Long, Set<UUID>>> ACTIVE = new WeakHashMap<>();

    private RegionalForces() {}

    static void clear() { ACTIVE.clear(); }

    static void track(EntityMilitaryUnit unit) {
        if (unit.regionalExpiry <= 0) return;
        ACTIVE.computeIfAbsent(unit.worldObj, world -> new HashMap<>())
                .computeIfAbsent(unit.regionalKey, region -> new HashSet<>()).add(unit.getUniqueID());
    }

    static void untrack(EntityMilitaryUnit unit) {
        if (unit.regionalExpiry <= 0) return;
        Map<Long, Set<UUID>> byRegion = ACTIVE.get(unit.worldObj);
        if (byRegion == null) return;
        Set<UUID> regional = byRegion.get(unit.regionalKey);
        if (regional == null) return;
        regional.remove(unit.getUniqueID());
        if (regional.isEmpty()) byRegion.remove(unit.regionalKey);
    }

    static int room(World world, long key) {
        Map<Long, Set<UUID>> tracked = ACTIVE.get(world);
        Set<UUID> units = tracked == null ? null : tracked.get(key);
        return MilitaryRegions.get(world).populationLimit(world, key) - (units == null ? 0 : units.size());
    }

    static boolean reserve(World world, long key, int count) {
        return count > 0 && room(world, key) >= count && MilitaryRegions.get(world).spend(world, key, count);
    }

    static void tick(World world) {
        if (world.isRemote || MilitarySites.isShowcase(world)
                || !MilitaryRegions.enabled(world) && !(world.provider instanceof net.minecraft.world.WorldProviderHell)
                || !world.getGameRules().getGameRuleBooleanValue("doMobSpawning") || world.difficultySetting == EnumDifficulty.PEACEFUL) return;
        long now = world.getTotalWorldTime();
        long sun = Math.floorMod(world.getWorldTime(), 24000L);
        boolean nether = world.provider instanceof net.minecraft.world.WorldProviderHell;
        boolean night = nether || sun >= 13000 && sun < 23000;
        for (Object entry : world.playerEntities) {
            EntityPlayer player = (EntityPlayer)entry;
            if (!player.isEntityAlive() || Math.floorMod(now + player.getEntityId() * 47L, MilitaryConfig.encounterTicks) != 0) continue;
            attempt(world, player, now, night, nether);
        }
    }

    private static void attempt(World world, EntityPlayer player, long now, boolean night, boolean nether) {
        int px = MathHelper.floor_double(player.posX), pz = MathHelper.floor_double(player.posZ);
        double bearing = world.rand.nextDouble() * Math.PI * 2;
        int distance = 32 + world.rand.nextInt(36);
        int dx = (int)Math.round(distance * Math.cos(bearing)), dz = (int)Math.round(distance * Math.sin(bearing));
        int x = px + dx, z = pz + dz;
        if (MilitarySites.loadedChunk(world, x >> 4, z >> 4) == null) return;
        String climate = MilitarySites.biome(world, x, z);
        if ("ocean".equals(climate)) return;
        int y = nether ? MathHelper.floor_double(player.posY) : MilitarySiteLayout.surfaceTop(world, x, z) + 1;
        if (y < 4 || y > 251 || !nether && !world.getBlock(x, y - 1, z).getMaterial().isSolid()) return;
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, x, z);
        if (room(world, key) <= 0) return;
        AxisAlignedBB local = AxisAlignedBB.getBoundingBox(x - 48, y - 16, z - 48, x + 49, y + 17, z + 49);
        if (world.getEntitiesWithinAABB(EntityMilitaryUnit.class, local).size() >= MilitaryConfig.regionalLocalPopulation) return;
        MilitaryRegions.Region state = regions.establish(world, key);
        if (nether) {
            if (MilitaryRelations.available(MilitaryRelations.CINDER) && now >= state.nextRaid
                    && world.rand.nextInt(100) < MilitaryConfig.cinderChance
                    && deploy(world, key, x, y, z, new MilitaryRegions.Power(MilitaryRelations.CINDER, null), 3, null)) {
                state.nextRaid = now + MilitaryConfig.encounterTicks * 2L;
                regions.markDirty();
            }
            return;
        }
        MilitaryRegions.Control control = regions.control(world, key);
        Occupation site = WorldSavedData_Flag.get(world).atOccupiedTerritory(x, z);
        MilitaryRegions.Power power = site == null ? control.controller : new MilitaryRegions.Power(site.faction(), site.owner);
        int threat = control.influence.getOrDefault(new MilitaryRegions.Power(MilitaryRelations.CINDER, null), 0);
        boolean raiding = power.faction.equals(MilitaryRelations.CINDER);
        if (night && world.provider.dimensionId == 0 && MilitaryConfig.cinderChance > 0
                && MilitaryRelations.available(MilitaryRelations.CINDER) && now >= state.nextRaid
                && world.rand.nextInt(100) < Math.min(100, MilitaryConfig.cinderChance + threat * 3)) {
            boolean safeArea = MilitarySites.protectedStartingArea(world, x, z);
            if (site == null || raiding || threat >= 6 && !safeArea && control.contested) {
                int size = threat >= 8 ? MilitaryConfig.cinderFormation : safeArea ? 1 : 2;
                if (deploy(world, key, x, y, z, new MilitaryRegions.Power(MilitaryRelations.CINDER, null), size, null)) {
                    state.nextRaid = now + MilitaryConfig.encounterTicks * 2L;
                    regions.markDirty();
                    return;
                }
            }
        }
        if (site == null && NoMansLand.contestedAt(world, x, z)) {
            String first = state.civilization;
            String opponent = NoMansLand.opposingSide(world, regions, x, z, first);
            if (now >= state.nextPatrol && !opponent.isEmpty()) {
                String side = world.rand.nextBoolean() ? first : opponent;
                if (deploy(world, key, x, y, z, new MilitaryRegions.Power(side, null), 4, null)) {
                    state.nextPatrol = now + MilitaryConfig.encounterTicks;
                    regions.markDirty();
                }
            }
            return;
        }
        int vehicleChance = raiding ? MilitaryConfig.cinderVehiclePatrolChance : MilitaryConfig.vehiclePatrolChance;
        if (site == null && power.owner == null && MilitaryRelations.available(power.faction)
                && now >= state.nextVehicle && world.rand.nextInt(100) < vehicleChance
                && (!night || raiding || MilitaryConfig.nightPatrols)
                && MilitaryVehicles.regionalPatrol(world, key, x, y - 1, z, power.faction, now + LEASE)) {
            state.nextVehicle = now + (raiding ? LEASE / 2 : LEASE);
            regions.markDirty();
            return;
        }
        if (now < state.nextPatrol || !MilitaryRelations.available(power.faction)) return;
        if (night && !raiding && !MilitaryConfig.nightPatrols) return;
        int activity = Math.min(24, control.logistics * 3 + (control.contested ? 10 : 0));
        if (world.rand.nextInt(100) >= Math.min(100, MilitaryConfig.patrolChance + activity)) return;
        if (site != null && (!garrisonReady(world, site) || site.attacked)) return;
        if (site == null && power.owner == null && !MilitarySites.eligible(power.faction, climate)) return;
        if (power.owner != null && control.influence.getOrDefault(power, 0) < 2) return;
        int count = raiding ? MilitaryConfig.cinderFormation
                : site == null ? (control.contested ? 4 : 3) : Math.min(6, 3 + site.regionalValue() / 3);
        if (deploy(world, key, x, y, z, power, count, site)) {
            state.nextPatrol = now + MilitaryConfig.encounterTicks * 2L;
            regions.markDirty();
        }
    }

    static boolean garrisonReady(World world, Occupation site) {
        return site.occupiedSince == 0 || world.getTotalWorldTime() - site.occupiedSince >= 600;
    }

    private static boolean deploy(World world, long key, int x, int y, int z, MilitaryRegions.Power power, int count, Occupation site) {
        return deploy(world, key, x, y, z, power, count, site, null);
    }

    public static boolean supplyRaid(World world, int x, int y, int z, int count, int targetX, int targetY, int targetZ) {
        if (!MilitaryRelations.available(MilitaryRelations.CINDER)) return false;
        MilitaryRegions regions = MilitaryRegions.get(world);
        return deploy(world, regions.key(world, x, z), x, y, z, new MilitaryRegions.Power(MilitaryRelations.CINDER, null),
                count, null, new ChunkCoordinates(targetX, targetY, targetZ));
    }

    private static boolean deploy(World world, long key, int x, int y, int z, MilitaryRegions.Power power, int count,
                                  Occupation site, ChunkCoordinates target) {
        List<UnitPresets.Preset> presets = UnitPresets.pool(power.faction, true);
        if (presets.isEmpty()) return false;
        int available = Math.min(room(world, key), count);
        if (!reserve(world, key, available)) return false;
        PlatoonOBJ squad = null;
        int spawned = 0;
        long until = world.getTotalWorldTime() + LEASE;
        boolean assault = MilitaryRelations.permanentlyHostile(power.faction);
        if (assault && target == null) {
            for (Occupation other : WorldSavedData_Flag.get(world).near(x, z, 96)) {
                if (!other.occupied() || !MilitaryRelations.atWar(other.faction(), power.faction)) continue;
                target = new ChunkCoordinates(other.flagPos[0], other.flagPos[1] + 1, other.flagPos[2]);
                break;
            }
        }
        if (assault && target == null) target = MilitaryOccupation.findSpace(world, x, y, z, 9, 20, false, new EntityMilitaryUnit(world));
        for (int i = 0; i < available; i++) {
            EntityMilitaryUnit unit = new EntityMilitaryUnit(world);
            ChunkCoordinates place = MilitaryOccupation.findSpace(world, x, y, z, 0, 8, false, unit);
            if (place == null || world.getClosestPlayer(place.posX + .5, place.posY, place.posZ + .5, 22) != null) continue;
            UnitPresets.Preset preset = presets.get(world.rand.nextInt(presets.size()));
            unit.configure(preset, null, site);
            unit.regional(key, until, power.owner);
            unit.setLocationAndAngles(place.posX + .5, place.posY, place.posZ + .5, world.rand.nextFloat() * 360F, 0);
            if (!world.spawnEntityInWorld(unit)) continue;
            spawned++;
            track(unit);
            if (squad == null) {
                squad = PlatoonOBJ.create(unit);
                squad.setPatrolCapacity(available);
                if (!assault) {
                    if (site == null) squad.areaPatrol(x + .5, y, z + .5, MilitaryConfig.infantryPatrolRadius);
                    else squad.areaPatrol(site.flagPos[0] + .5, site.flagPos[1], site.flagPos[2] + .5,
                            Math.min(site.radius, Math.max(site.patrolRadius, MilitaryConfig.infantryPatrolRadius)));
                } else if (target == null) squad.order(PlatoonOrder.Defend, x, y, z);
                else squad.order(PlatoonOrder.Attack, target.posX + .5, target.posY, target.posZ + .5);
            }
            unit.setPlatoon(squad);
        }
        MilitaryRegions.get(world).restoreManpower(key, available - spawned);
        return squad != null;
    }
}
