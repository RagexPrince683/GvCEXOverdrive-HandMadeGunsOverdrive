package hmggvcmob.military;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.ai.InfantryEncounter;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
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
import java.util.stream.Collectors;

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
                    && deployEncounter(world, key, x, y, z, new TerritorialInfluence.Power(MilitaryRelations.CINDER, null), 3, 2)) {
                state.nextRaid = now + MilitaryConfig.encounterTicks * 2L;
                regions.markDirty();
            }
            return;
        }
        TerritorialInfluence.Area area = TerritorialInfluence.at(world, x, z);
        Occupation site = WorldSavedData_Flag.get(world).atOccupiedTerritory(x, z);
        TerritorialInfluence.Power nativePower = new TerritorialInfluence.Power(state.civilization, null);
        TerritorialInfluence.Power cinder = new TerritorialInfluence.Power(MilitaryRelations.CINDER, null);
        TerritorialInfluence.Power power = site != null ? TerritorialInfluence.power(site)
                : area.controller != null ? area.controller : nativePower;
        int threat = area.influence.getOrDefault(cinder, nativePower.equals(cinder) ? 8 : 0);
        boolean raiding = power.faction.equals(MilitaryRelations.CINDER);
        boolean safeArea = MilitarySites.protectedStartingArea(world, x, z);
        boolean frontier = site == null && NoMansLand.contestedAt(world, x, z);
        int danger = safeArea || world.difficultySetting == EnumDifficulty.EASY ? 0
                : raiding || frontier || area.contested || threat >= 8 ? 2 : 1;
        int raidChance = danger == 0 ? MilitaryConfig.cinderChance / 3
                : danger == 1 ? MilitaryConfig.cinderChance / 2 : MilitaryConfig.cinderChance + Math.min(25, threat * 2);
        if (night && world.provider.dimensionId == 0 && MilitaryConfig.cinderChance > 0
                && MilitaryRelations.available(MilitaryRelations.CINDER) && now >= state.nextRaid
                && world.rand.nextInt(100) < Math.min(100, raidChance)) {
            if (site == null || raiding || threat >= 6 && !safeArea && area.contested) {
                int size = danger == 2 ? Math.min(4, MilitaryConfig.cinderFormation) : danger == 1 ? 2 : 1;
                if (deployEncounter(world, key, x, y, z, new TerritorialInfluence.Power(MilitaryRelations.CINDER, null), size, danger)) {
                    state.nextRaid = now + MilitaryConfig.encounterTicks * (danger == 2 ? 3L : 5L);
                    regions.markDirty();
                    return;
                }
            }
        }
        if (frontier) {
            String first = state.civilization;
            String opponent = NoMansLand.opposingSide(world, regions, x, z, first);
            if (now >= state.nextPatrol && !opponent.isEmpty()) {
                String side = world.rand.nextBoolean() ? first : opponent;
                if (deployEncounter(world, key, x, y, z, new TerritorialInfluence.Power(side, null), danger == 2 ? 3 : 2, danger)) {
                    state.nextPatrol = now + MilitaryConfig.encounterTicks;
                    regions.markDirty();
                }
            }
            return;
        }
        int vehicleChance = raiding ? MilitaryConfig.cinderVehiclePatrolChance : MilitaryConfig.vehiclePatrolChance;
        if (!safeArea && site == null && power.owner == null && MilitaryRelations.available(power.faction)
                && now >= state.nextVehicle && world.rand.nextInt(100) < vehicleChance
                && (!night || raiding || MilitaryConfig.nightPatrols)
                && MilitaryVehicles.regionalPatrol(world, key, x, y - 1, z, power.faction, now + LEASE)) {
            state.nextVehicle = now + (raiding ? LEASE / 2 : LEASE);
            regions.markDirty();
            return;
        }
        if (now < state.nextPatrol || !MilitaryRelations.available(power.faction)) return;
        if (night && raiding && site == null) return;
        if (night && !raiding && !MilitaryConfig.nightPatrols) return;
        int activity = Math.min(24, regions.logistics(world, key, power) * 3 + (area.contested ? 10 : 0));
        if (world.rand.nextInt(100) >= Math.min(100, MilitaryConfig.patrolChance + activity)) return;
        if (site != null && (!garrisonReady(world, site) || site.attacked)) return;
        if (site == null && power.owner == null && !MilitarySites.hasSiteInBiome(power.faction, climate)) return;
        if (power.owner != null && site == null && area.influence.getOrDefault(power, 0) < 2) return;
        int count = site == null ? danger + 1 : raiding ? MilitaryConfig.cinderFormation : Math.min(6, 3 + site.regionalValue() / 3);
        boolean deployed = site == null ? deployEncounter(world, key, x, y, z, power, count, danger)
                : deploy(world, key, x, y, z, power, count, null, null, -1);
        if (deployed) {
            state.nextPatrol = now + MilitaryConfig.encounterTicks * 2L;
            regions.markDirty();
        }
    }

    static boolean garrisonReady(World world, Occupation site) {
        long now = world.getTotalWorldTime();
        return now >= site.siege.quietUntil && (site.occupiedSince == 0 || now - site.occupiedSince >= 600);
    }

    private static boolean deployEncounter(World world, long key, int x, int y, int z, TerritorialInfluence.Power power, int count, int danger) {
        return deploy(world, key, x, y, z, power, count, null, null, danger);
    }

    public static boolean supplyRaid(World world, int x, int y, int z, int count, int targetX, int targetY, int targetZ) {
        if (!MilitaryRelations.available(MilitaryRelations.CINDER)) return false;
        MilitaryRegions regions = MilitaryRegions.get(world);
        return deploy(world, regions.key(world, x, z), x, y, z, new TerritorialInfluence.Power(MilitaryRelations.CINDER, null),
                count, null, new ChunkCoordinates(targetX, targetY, targetZ), -1);
    }

    private static boolean deploy(World world, long key, int x, int y, int z, TerritorialInfluence.Power power, int count,
                                  Occupation site, ChunkCoordinates target, int danger) {
        List<UnitPresets.Preset> presets = UnitPresets.pool(power.faction, true);
        if (presets.isEmpty()) return false;
        List<UnitPresets.Preset> light = danger < 0 ? presets : presets.stream().filter(preset -> preset.tier <= 2
                && preset.rank == 0 && ("rifle".equals(preset.behavior) || "close".equals(preset.behavior)))
                .collect(Collectors.toList());
        if (light.isEmpty()) return false;
        List<UnitPresets.Preset> support = danger == 2 && count >= 3 ? presets.stream()
                .filter(preset -> preset.tier <= 3 && preset.rank == 0 && "support".equals(preset.behavior))
                .collect(Collectors.toList()) : java.util.Collections.emptyList();
        int lightWeight = light.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        int supportWeight = support.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        int available = Math.min(room(world, key), count);
        if (!reserve(world, key, available)) return false;
        PlatoonOBJ squad = null;
        int spawned = 0;
        long until = world.getTotalWorldTime() + LEASE;
        boolean assault = danger < 0 && MilitaryRelations.permanentlyHostile(power.faction);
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
            boolean specialist = i == available - 1 && available >= 3 && !support.isEmpty() && world.rand.nextInt(4) == 0;
            UnitPresets.Preset preset = danger < 0 ? presets.get(world.rand.nextInt(presets.size()))
                    : MilitaryOccupation.choosePreset(specialist ? support : light,
                            world.rand.nextInt(specialist ? supportWeight : lightWeight));
            unit.configure(preset, null, site, danger);
            unit.regional(key, until, power.owner);
            if (danger >= 0) InfantryEncounter.start(unit, danger);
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

    static boolean lightEncounterWeapon(ItemStack stack, boolean support) {
        if (stack == null || !(stack.getItem() instanceof HMGItem_Unified_Guns)) return false;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)stack.getItem();
        String kind = WeaponCatalog.classification(gun);
        return "ASSAULT_RIFLE".equals(kind) || "SHOTGUN".equals(kind) || "SUBMACHINE_GUN".equals(kind)
                || "HANDGUN".equals(kind) || support && "MACHINE_GUN".equals(kind);
    }
}
