package hmggvcmob.military;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.ai.InfantryEncounter;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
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

    static int reserve(World world, long key, MilitaryRegions.Supply lane, int count, boolean partial) {
        int available = Math.min(room(world, key), count);
        if (available <= 0 || !partial && available < count) return 0;
        return MilitaryRegions.get(world).spend(world, key, lane, available, partial);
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
                    && deployEncounter(world, key, x, y, z, new TerritorialInfluence.Power(MilitaryRelations.CINDER, null), 3, 2, true)) {
                state.nextRaid = now + MilitaryConfig.encounterTicks * 2L;
                regions.markDirty();
            }
            return;
        }
        MilitaryRegions.Sovereignty sovereignty = regions.sovereignty(world, key);
        TerritorialInfluence.Area area = TerritorialInfluence.at(world, x, z, sovereignty);
        Occupation site = area.site;
        TerritorialInfluence.Power cinder = new TerritorialInfluence.Power(MilitaryRelations.CINDER, null);
        TerritorialInfluence.Power power = area.support == null ? null : area.jurisdiction;
        int threat = area.influence.getOrDefault(cinder, cinder.equals(sovereignty.authority) ? 8 : 0);
        boolean raiding = cinder.equals(power);
        boolean safeArea = MilitarySites.protectedStartingArea(world, x, z);
        boolean frontier = site == null && area.noMansLand;
        int danger = safeArea || world.difficultySetting == EnumDifficulty.EASY ? 0
                : raiding || frontier || area.contested || threat >= 8 ? 2 : 1;
        int raidChance = danger == 0 ? MilitaryConfig.cinderChance / 3
                : danger == 1 ? MilitaryConfig.cinderChance / 2 : MilitaryConfig.cinderChance + Math.min(25, threat * 2);
        if (night && world.provider.dimensionId == 0 && MilitaryConfig.cinderChance > 0
                && MilitaryRelations.available(MilitaryRelations.CINDER) && now >= state.nextRaid
                && world.rand.nextInt(100) < Math.min(100, raidChance)) {
            if (site == null || raiding || threat >= 6 && !safeArea && area.contested) {
                int size = danger == 2 ? Math.min(4, MilitaryConfig.cinderFormation) : danger == 1 ? 2 : 1;
                if (deployEncounter(world, key, x, y, z, cinder, size, danger, true)) {
                    state.nextRaid = now + MilitaryConfig.encounterTicks * (danger == 2 ? 3L : 5L);
                    regions.markDirty();
                    return;
                }
            }
        }
        if (!safeArea && site == null && counterattack(world, regions, sovereignty, state, x, y, z, now)) return;
        if (power == null) return;
        int vehicleChance = raiding ? MilitaryConfig.cinderVehiclePatrolChance : MilitaryConfig.vehiclePatrolChance;
        if (!safeArea && site == null && power.owner == null && MilitaryRelations.available(power.faction)
                && now >= state.nextVehicle && world.rand.nextInt(100) < vehicleChance
                && (!night || raiding || MilitaryConfig.nightPatrols)
                && MilitaryVehicles.regionalPatrol(world, key, x, y - 1, z, power.faction, now + LEASE)) {
            recordSpawn(state, now, x, z, power, "vehicle", -1);
            state.lastSpawn.setString("Source", area.support.id.toString());
            state.nextVehicle = now + (raiding ? LEASE / 2 : LEASE);
            regions.markDirty();
            return;
        }
        long supplyKey = regions.key(world, area.support.flagPos[0], area.support.flagPos[2]);
        MilitaryRegions.Region supplier = supplyKey == key ? state : regions.establish(world, supplyKey);
        if (now < supplier.nextPatrol || !MilitaryRelations.available(power.faction)) return;
        if (night && raiding && site == null) return;
        if (night && !raiding && !MilitaryConfig.nightPatrols) return;
        int activity = Math.min(24, sovereignty.infrastructure.getOrDefault(power, 0) * 3 + (area.contested ? 10 : 0));
        if (world.rand.nextInt(100) >= Math.min(100, MilitaryConfig.patrolChance + activity)) return;
        if (site != null && (!garrisonReady(world, site) || site.attacked)) return;
        int count = site == null ? danger + 1 : raiding ? MilitaryConfig.cinderFormation : Math.min(6, 3 + site.regionalValue() / 3);
        UUID pocket = site != null && (!power.equals(area.sovereignty) || supplyKey != key) ? site.id : null;
        boolean deployed = deploy(world, supplyKey, x, y, z, power, count, null, site == null ? danger : -1,
                false, false, null, pocket) > 0;
        if (deployed) {
            supplier.nextPatrol = now + MilitaryConfig.encounterTicks * 2L;
            supplier.lastSpawn.setString("Source", area.support.id.toString());
            if (pocket != null) supplier.lastSpawn.setString("Pocket", pocket.toString());
            regions.markDirty();
        }
    }

    /** A finite march on an occupied hub launched close to an existing hostile position. */
    private static boolean counterattack(World world, MilitaryRegions regions, MilitaryRegions.Sovereignty target,
            MilitaryRegions.Region destination, int x, int y, int z, long now) {
        Occupation hub = target.hub;
        if (hub == null || target.authority == null || target.civilization.equals(target.authority.faction)
                || hub.attacked || now < destination.nextCounterattack || !garrisonReady(world, hub)
                || hub.developmentDistance(x, z) > 192L * 192
                || MilitarySites.loadedChunk(world, hub.flagPos[0] >> 4, hub.flagPos[2] >> 4) == null
                || world.rand.nextInt(100) >= MilitaryConfig.patrolChance / 3) return false;
        for (Occupation source : WorldSavedData_Flag.get(world).near(x, z, 128)) {
            if (!source.isRegionalSite() || !source.occupied() || source.attacked || !garrisonReady(world, source)
                    || !SiegeRules.canAttack(source.faction())) continue;
            TerritorialInfluence.Power power = TerritorialInfluence.power(source);
            if (!power.opposes(target.authority)) continue;
            long origin = regions.key(world, source.flagPos[0], source.flagPos[2]);
            MilitaryRegions.Region originState = regions.establish(world, origin);
            Occupation militarySource = regions.patrolSource(world, origin, x, z, power, false);
            if (now < originState.nextCounterattack || militarySource == null) continue;
            ChunkCoordinates objective = new ChunkCoordinates(hub.flagPos[0], hub.flagPos[1] + 1, hub.flagPos[2]);
            int launched = 0;
            CampaignResponse.Decision response = CampaignResistance.enabled
                    ? CampaignResistance.counterattack(world, hub, militarySource, origin, power, now) : null;
            int requested = response == null ? 8 : response.permitted;
            // Keep the existing two formations viable. A reserve too small for both remains available to the region.
            if (response != null && requested < 4) continue;
            NBTTagCompound presets = new NBTTagCompound();
            // A default two-formation siege still needs to meet the ordinary strength and contact gates.
            for (int formation = 0; formation < 2; formation++) {
                launched += deploy(world, origin, x, y, z, power, (requested + 1 - formation) / 2,
                        objective, -1, false, response != null && response.specialists > formation, presets, null);
            }
            if (response != null) CampaignResistance.deployed(null, launched);
            if (launched > 0) {
                originState.nextCounterattack = destination.nextCounterattack = now + LEASE;
                recordSpawn(originState, now, x, z, power, "counterattack", launched);
                originState.lastSpawn.setTag("Presets", presets);
                originState.lastSpawn.setString("Source", militarySource.id.toString());
                originState.lastSpawn.setString("Objective", hub.id.toString());
                if (response != null) {
                    originState.lastSpawn.setInteger("Requested", response.requested);
                    originState.lastSpawn.setInteger("Permitted", response.permitted);
                    TerritoryCapture.announce(world, hub, "campaign_counterattack");
                }
                regions.markDirty();
                return true;
            }
        }
        return false;
    }

    static boolean garrisonReady(World world, Occupation site) {
        long now = world.getTotalWorldTime();
        return now >= site.siege.quietUntil && (site.occupiedSince == 0 || now - site.occupiedSince >= 600);
    }

    public static NBTTagCompound diagnostics(World world, int x, int z) {
        NBTTagCompound result = new NBTTagCompound();
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, x, z);
        MilitaryRegions.Sovereignty control = regions.sovereignty(world, key);
        MilitaryRegions.Region saved = regions.original(world, key);
        TerritorialInfluence.Area area = TerritorialInfluence.at(world, x, z, control);
        TerritorialInfluence.Power routine = area.support == null ? null : area.jurisdiction;
        result.setLong("Region", key);
        result.setString("Civilization", control.civilization);
        result.setString("Name", control.name);
        result.setBoolean("NoMansLand", area.noMansLand);
        result.setBoolean("Contested", control.contested);
        result.setInteger("Logistics", control.logistics);
        result.setIntArray("Stock", saved.supply.clone());
        result.setIntArray("StockLimits", regions.supplyLimits(world, key));
        result.setLong("StockAt", saved.lastSupply);
        result.setBoolean("Partitioned", saved.partitioned);
        result.setInteger("PopulationRoom", room(world, key));
        result.setInteger("PopulationLimit", regions.populationLimit(world, key));
        result.setLong("NextCounterattack", saved.nextCounterattack);
        if (control.hub != null) {
            result.setString("Hub", control.hub.id.toString());
            result.setIntArray("HubPosition", control.hub.flagPos.clone());
        }
        if (control.authority != null) describePower(result, "Authority", control.authority);
        if (area.sovereignty != null) describePower(result, "PoliticalSovereignty", area.sovereignty);
        if (area.controller != null) describePower(result, "Occupation", area.controller);
        if (area.jurisdiction != null) describePower(result, "PatrolJurisdiction", area.jurisdiction);
        if (area.support != null) result.setString("PatrolSource", area.support.id.toString());
        if (routine != null) describePower(result, "Routine", routine);
        NBTTagList infrastructure = new NBTTagList();
        for (Map.Entry<TerritorialInfluence.Power, Integer> entry : control.infrastructure.entrySet()) {
            NBTTagCompound row = new NBTTagCompound();
            describePower(row, "Faction", entry.getKey());
            row.setInteger("Support", entry.getValue());
            infrastructure.appendTag(row);
        }
        result.setTag("Infrastructure", infrastructure);
        if (saved.lastSpawn != null) result.setTag("LastSpawn", saved.lastSpawn.copy());
        return result;
    }

    private static void describePower(NBTTagCompound row, String key, TerritorialInfluence.Power power) {
        row.setString(key, power.faction);
        if (power.owner != null) row.setString(key + "Owner", power.owner.toString());
    }

    private static void recordSpawn(MilitaryRegions.Region state, long now, int x, int z,
                                    TerritorialInfluence.Power power, String kind, int count) {
        NBTTagCompound row = new NBTTagCompound();
        describePower(row, "Faction", power);
        row.setString("Kind", kind);
        row.setLong("Tick", now);
        row.setIntArray("Position", new int[]{x, z});
        if (count >= 0) row.setInteger("Count", count);
        state.lastSpawn = row;
    }

    private static boolean deployEncounter(World world, long key, int x, int y, int z, TerritorialInfluence.Power power,
                                           int count, int danger, boolean irregular) {
        return deploy(world, key, x, y, z, power, count, null, danger, irregular);
    }

    public static boolean supplyRaid(World world, int x, int y, int z, int count, int targetX, int targetY, int targetZ) {
        if (!MilitaryRelations.available(MilitaryRelations.CINDER)) return false;
        MilitaryRegions regions = MilitaryRegions.get(world);
        return deploy(world, regions.key(world, x, z), x, y, z, new TerritorialInfluence.Power(MilitaryRelations.CINDER, null),
                count, new ChunkCoordinates(targetX, targetY, targetZ), -1, true);
    }

    private static boolean deploy(World world, long key, int x, int y, int z, TerritorialInfluence.Power power, int count,
                                  ChunkCoordinates target, int danger, boolean irregular) {
        return deploy(world, key, x, y, z, power, count, target, danger, irregular, false, null, null) > 0;
    }

    private static int deploy(World world, long key, int x, int y, int z, TerritorialInfluence.Power power, int count,
                              ChunkCoordinates target, int danger, boolean irregular,
                              boolean organized, NBTTagCompound deployedPresets, UUID pocket) {
        List<UnitPresets.Preset> presets = UnitPresets.pool(power.faction, true);
        if (presets.isEmpty()) return 0;
        List<UnitPresets.Preset> light = danger < 0 ? presets : presets.stream().filter(preset -> preset.tier <= 2
                && preset.rank == 0 && ("rifle".equals(preset.behavior) || "close".equals(preset.behavior)))
                .collect(Collectors.toList());
        if (light.isEmpty()) return 0;
        List<UnitPresets.Preset> support = organized ? presets.stream().filter(CampaignResistance::specialist).collect(Collectors.toList())
                : danger == 2 && count >= 3 ? presets.stream()
                .filter(preset -> preset.tier <= 3 && preset.rank == 0 && "support".equals(preset.behavior))
                .collect(Collectors.toList()) : java.util.Collections.emptyList();
        int lightWeight = light.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        int supportWeight = support.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        MilitaryRegions regions = MilitaryRegions.get(world);
        MilitaryRegions.Supply lane = regions.supply(world, key, power, irregular);
        int available = reserve(world, key, lane, count, true);
        if (available <= 0) return 0;
        PlatoonOBJ squad = null;
        int spawned = 0;
        long until = world.getTotalWorldTime() + LEASE;
        boolean routine = target == null && !irregular;
        for (int i = 0; i < available; i++) {
            EntityMilitaryUnit unit = new EntityMilitaryUnit(world);
            ChunkCoordinates place = MilitaryOccupation.findSpace(world, x, y, z, 0, 8, false, unit);
            if (place == null || world.getClosestPlayer(place.posX + .5, place.posY, place.posZ + .5, 22) != null) continue;
            if (routine && !TerritorialInfluence.permitsPatrol(world, key, power, pocket, place.posX, place.posZ)) continue;
            boolean specialist = i == available - 1 && available >= 3 && !support.isEmpty() && (organized || world.rand.nextInt(4) == 0);
            UnitPresets.Preset preset = danger < 0 && !specialist ? presets.get(world.rand.nextInt(presets.size()))
                    : MilitaryOccupation.choosePreset(specialist ? support : light,
                            world.rand.nextInt(specialist ? supportWeight : lightWeight));
            unit.configure(preset, null, null, danger);
            unit.regional(key, until, power.owner);
            unit.patrolPocket = pocket;
            unit.regionalIrregular = irregular;
            if (danger >= 0) InfantryEncounter.start(unit, danger);
            unit.setLocationAndAngles(place.posX + .5, place.posY, place.posZ + .5, world.rand.nextFloat() * 360F, 0);
            if (!world.spawnEntityInWorld(unit)) continue;
            spawned++;
            if (deployedPresets != null) deployedPresets.setInteger(preset.id, deployedPresets.getInteger(preset.id) + 1);
            track(unit);
            if (squad == null) {
                squad = PlatoonOBJ.create(unit);
                squad.setPatrolCapacity(available);
                if (target == null) squad.areaPatrol(x + .5, y, z + .5, MilitaryConfig.infantryPatrolRadius);
                else squad.order(PlatoonOrder.Attack, target.posX + .5, target.posY, target.posZ + .5);
            }
            unit.setPlatoon(squad);
        }
        regions.restoreManpower(world, key, lane, available - spawned);
        if (spawned > 0) recordSpawn(regions.original(world, key), until - LEASE, x, z, power,
                irregular ? "irregular" : target != null ? "counterattack" : "routine", spawned);
        return spawned;
    }

    static boolean lightEncounterWeapon(ItemStack stack, boolean support) {
        if (stack == null || !(stack.getItem() instanceof HMGItem_Unified_Guns)) return false;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)stack.getItem();
        String kind = WeaponCatalog.classification(gun);
        return "ASSAULT_RIFLE".equals(kind) || "SHOTGUN".equals(kind) || "SUBMACHINE_GUN".equals(kind)
                || "HANDGUN".equals(kind) || support && "MACHINE_GUN".equals(kind);
    }
}
