package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.Collections;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Persistent homeland identity, regional hub and military supply. The hub's occupation owns current authority. */
public final class MilitaryRegions extends WorldSavedData {
    private static final String NAME = "gvcoRegions";
    private static final long SALT = 0x6CC2EDE31B3FD79EL;
    // Real region X coordinates use fewer than 30 bits across the Minecraft world.
    private static final int NEW_GRID = 1 << 30;
    private static final int MAX_SURVEY_CACHE = 256;
    private static final int TERRITORY_PARTITION_SIZE = 8192;
    private static final long MAX_PARTITION_LOOKUPS = 4096;
    private static final long SPARSE_HUB_DELAY = 6000;
    private static final String[] NAME_STEMS = {"Alder", "Ash", "Birch", "Briar", "Cairn", "Cedar", "Crag", "Dove",
            "Elm", "Fern", "Fox", "Gold", "Hawthorn", "Iron", "Juniper", "Lark", "Oak", "Pine", "Reed", "Rowan",
            "Silver", "Stone", "Thorn", "Willow"};
    private static final String[] NAME_ENDS = {"bank", "cross", "dale", "field", "ford", "gate", "haven", "hurst",
            "mere", "mont", "pass", "reach", "ridge", "run", "shire", "stead", "vale", "ward", "watch", "wick"};
    private static final String[] NAME_DISTRICTS = {"District", "March", "Province", "Territory", "Country"};
    private final Map<Long, Region> regions = new LinkedHashMap<>();
    private final Map<Long, Set<Long>> territoryPartitions = new LinkedHashMap<>();
    private final Map<Long, Region> surveys = new LinkedHashMap<Long, Region>(64, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Region> eldest) { return size() > MAX_SURVEY_CACHE; }
    };
    private int width, expansionWidth;
    private final Set<Long> surveyedSites = new HashSet<>();
    private final Set<UUID> missingMarkers = new HashSet<>();
    private final Map<Long, List<Occupation>> regionalSites = new LinkedHashMap<Long, List<Occupation>>(64, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, List<Occupation>> eldest) {
            return size() > MAX_SURVEY_CACHE;
        }
    };
    private long siteRevision = -1;
    private final Map<Long, TerritorialInfluence.Power> patrolAuthority = new LinkedHashMap<>();
    private long patrolAuthorityTick = -1, patrolAuthorityRevision = -1;

    public MilitaryRegions(String name) { super(name); }

    static MilitaryRegions get(World world) {
        MilitaryRegions data = (MilitaryRegions) world.perWorldStorage.loadData(MilitaryRegions.class, NAME);
        if (data == null) {
            data = new MilitaryRegions(NAME);
            world.perWorldStorage.setData(NAME, data);
        }
        if (data.width == 0) {
            data.width = MilitaryConfig.regionSize * 16;
            data.markDirty();
        }
        if (data.expansionWidth == 0) {
            data.expansionWidth = MilitaryConfig.regionSize * 16;
            data.markDirty();
        }
        return data;
    }

    static boolean enabled(World world) {
        for (int dimension : MilitaryConfig.regionalDimensions) if (world.provider.dimensionId == dimension) return true;
        return false;
    }

    int width() { return width; }
    int width(long key) { return newGrid(key) ? expansionWidth : width; }
    int centerX(long key) { return x(key) * width(key) + width(key) / 2; }
    int centerZ(long key) { return z(key) * width(key) + width(key) / 2; }

    boolean siteSurveyed(int x, int z) { return surveyedSites.contains(key(x, z)); }

    boolean beginSite(int x, int z) {
        if (!surveyedSites.add(key(x, z))) return false;
        markDirty();
        return true;
    }

    long key(World world, int x, int z) {
        long original = gridKey(world, x, z, width, 0);
        if (width == expansionWidth || regions.containsKey(original)) return original;
        return gridKey(world, x, z, expansionWidth, NEW_GRID);
    }

    private static long gridKey(World world, int x, int z, int width, int namespace) {
        double phase = (world.getSeed() & 65535L) / 4096.0;
        double dx = warp(z, phase, width), dz = warp(x, phase + 7, width);
        return key((int)Math.floor((x + dx) / width) ^ namespace, (int)Math.floor((z + dz) / width));
    }

    private static double warp(int value, double phase, int width) {
        return width * (.09 * Math.sin(value / (width * .29) + phase) + .035 * Math.sin(value / (width * .10) + phase));
    }

    boolean mayCrossBoundary(World world, int x, int z, int distance) {
        if (width != expansionWidth) return true;
        double phase = (world.getSeed() & 65535L) / 4096.0;
        return closeToEdge(x + warp(z, phase, width), width, distance)
                || closeToEdge(z + warp(x, phase + 7, width), width, distance);
    }

    private static boolean closeToEdge(double coordinate, int width, int distance) {
        double position = coordinate - Math.floor(coordinate / width) * width;
        // The cross-axis warp changes by at most .09/.29 + .035/.10 blocks per block.
        return position <= distance || width - position <= distance;
    }

    private static long key(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x, z); }
    private static boolean newGrid(long key) {
        int rawX = (int)key;
        return ((rawX ^ (rawX >> 1)) & NEW_GRID) != 0;
    }

    static int x(long key) { return newGrid(key) ? (int)key ^ NEW_GRID : (int)key; }
    static int z(long key) { return (int)(key >>> 32); }

    Region original(World world, long key) {
        Region existing = regions.get(key);
        if (existing == null) return surveys.computeIfAbsent(key, id -> survey(world, id));
        if (existing.name.isEmpty()) {
            existing.name = name(world, key, existing.civilization);
            markDirty();
        }
        return existing;
    }

    Region establish(World world, long key) {
        Region existing = regions.get(key);
        if (existing != null) return existing;
        Region region = original(world, key);
        regions.put(key, region);
        indexTerritory(key);
        surveys.remove(key);
        markDirty();
        return region;
    }

    public static Sovereignty sovereignty(World world, int x, int z) {
        MilitaryRegions regions = get(world);
        return regions.sovereignty(world, regions.key(world, x, z));
    }

    public static void markerChanged(World world, Occupation site, boolean present) {
        if (world.isRemote || !site.isRegionalSite() || !enabled(world)) return;
        MilitaryRegions regions = get(world);
        if (present ? regions.missingMarkers.remove(site.id) : regions.missingMarkers.add(site.id)) {
            regions.markDirty();
            WorldSavedData_Flag.get(world).territoryChanged();
        }
    }

    private List<Occupation> sites(World world, long key) {
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        long revision = registry.territorialRevision();
        if (siteRevision != revision) {
            regionalSites.clear();
            siteRevision = revision;
        }
        return regionalSites.computeIfAbsent(key, id -> {
            int cx = centerX(id), cz = centerZ(id), reach = width(id) * 5 / 8 + 1;
            List<Occupation> candidates = registry.inBounds(cx - reach, cz - reach, cx + reach, cz + reach);
            candidates.removeIf(site -> !site.isRegionalSite() || missingMarkers.contains(site.id)
                    || key(world, site.flagPos[0], site.flagPos[2]) != id);
            return candidates;
        });
    }

    private Occupation hub(World world, long key, List<Occupation> candidates) {
        Region region = regions.get(key);
        Occupation previous = region == null || region.hub == null ? null : WorldSavedData_Flag.get(world).byId(region.hub);
        if (previous != null && !missingMarkers.contains(previous.id) && previous.capturable()
                && key(world, previous.flagPos[0], previous.flagPos[2]) == key) return previous;
        Occupation best = null;
        long bestScore = 0;
        boolean captured = false;
        for (Occupation site : candidates) {
            if (!site.established || !site.capturable() || "landmark".equals(site.hierarchy)) continue;
            int tier = hubTier(site);
            long distance = site.developmentDistance(centerX(key), centerZ(key));
            long proximity = Math.min(999, distance * 1000 / ((long)width(key) * width(key)));
            long score = tier * 10000L + Math.min(30, site.logisticalValue() + site.regionalValue()) * 100L + 999 - proximity;
            if (score > bestScore || score == bestScore && site.id.compareTo(best.id) < 0) {
                best = site;
                bestScore = score;
            }
            captured |= site.tenure > 0;
        }
        if (best == null) {
            if (region != null && region.hub != null) {
                region.hub = null;
                markDirty();
            }
            return null;
        }
        region = establish(world, key);
        long now = world.getTotalWorldTime();
        if (region.firstHubCandidate < 0) {
            region.firstHubCandidate = now;
            markDirty();
        }
        if (region.hub == null && hubTier(best) < 4 && !captured && now - region.firstHubCandidate < SPARSE_HUB_DELAY) return null;
        region.hub = best.id;
        markDirty();
        return best;
    }

    private static int hubTier(Occupation site) {
        if (site.category() == SettlementCategory.CITY) return 6;
        if (site.category() == SettlementCategory.TOWN) return 5;
        switch (SiteSignificance.of(site)) {
            case CITY: case TOWN: case BASE: case PORT: return 4;
            case INDUSTRY: case FOB: return 3;
            case VILLAGE: case FORTIFIED: return 2;
            default: return "command".equals(site.hierarchy) ? 4 : 1;
        }
    }

    Sovereignty sovereignty(World world, long key) {
        Region original = original(world, key);
        List<Occupation> candidates = enabled(world) ? sites(world, key) : Collections.emptyList();
        Occupation hub = enabled(world) ? hub(world, key, candidates) : null;
        TerritorialInfluence.Power authority = authority(original, hub);
        Map<TerritorialInfluence.Power, Integer> support = new LinkedHashMap<>();
        boolean contested = hub != null && hub.attacked;
        for (Occupation site : candidates) {
            if (!supportedSite(site)) continue;
            TerritorialInfluence.Power power = TerritorialInfluence.power(site);
            if (authority == null && !contested) {
                contested = support.keySet().stream().anyMatch(power::opposes);
            }
            support.merge(power, supportValue(site), Integer::sum);
            if (authority != null && authority.opposes(power)) contested = true;
        }
        return new Sovereignty(key, original.name, original.civilization, hub, authority, contested, support);
    }

    List<MapRegion> mapRegions(World world, int minX, int minZ, int maxX, int maxZ, int offset, int limit) {
        if (offset < 0 || limit <= 0) throw new IllegalArgumentException("Invalid territorial map page");
        List<Long> matches = new ArrayList<>();
        for (long key : territoryCandidates(minX, minZ, maxX, maxZ)) {
            int regionWidth = width(key);
            int margin = regionWidth * 5 / 8 + 16;
            int cx = centerX(key), cz = centerZ(key);
            if ((long)cx + margin < minX || (long)cx - margin > maxX
                    || (long)cz + margin < minZ || (long)cz - margin > maxZ) continue;
            matches.add(key);
        }
        Collections.sort(matches);
        List<MapRegion> result = new ArrayList<>();
        int end = Math.min(matches.size(), offset + limit);
        for (int index = offset; index < end; index++) {
            long key = matches.get(index);
            Region identity = original(world, key);
            Sovereignty control = sovereignty(world, key);
            if (identity.territoryGeometry == null) identity.territoryGeometry = territoryGeometry(world, key);
            WorldSpaceTerritoryGeometry.Geometry geometry = identity.territoryGeometry;
            if (geometry.polygons.isEmpty()) continue;
            result.add(new MapRegion(key, identity, control, geometry, externalBoundary(world, key, control)));
        }
        return result;
    }

    private Set<Long> territoryCandidates(int minX, int minZ, int maxX, int maxZ) {
        int firstX = Math.floorDiv(minX, TERRITORY_PARTITION_SIZE);
        int lastX = Math.floorDiv(maxX, TERRITORY_PARTITION_SIZE);
        int firstZ = Math.floorDiv(minZ, TERRITORY_PARTITION_SIZE);
        int lastZ = Math.floorDiv(maxZ, TERRITORY_PARTITION_SIZE);
        long lookups = ((long)lastX - firstX + 1) * ((long)lastZ - firstZ + 1);
        if (lookups <= 0 || lookups > MAX_PARTITION_LOOKUPS) return new HashSet<>(regions.keySet());
        Set<Long> result = new HashSet<>();
        for (int x = firstX; x <= lastX; x++) for (int z = firstZ; z <= lastZ; z++) {
            Set<Long> partition = territoryPartitions.get(key(x, z));
            if (partition != null) result.addAll(partition);
        }
        return result;
    }

    private void indexTerritory(long regionKey) {
        int regionWidth = width(regionKey);
        int margin = regionWidth * 5 / 8 + 16;
        int centerX = centerX(regionKey), centerZ = centerZ(regionKey);
        int firstX = Math.floorDiv(centerX - margin, TERRITORY_PARTITION_SIZE);
        int lastX = Math.floorDiv(centerX + margin, TERRITORY_PARTITION_SIZE);
        int firstZ = Math.floorDiv(centerZ - margin, TERRITORY_PARTITION_SIZE);
        int lastZ = Math.floorDiv(centerZ + margin, TERRITORY_PARTITION_SIZE);
        for (int x = firstX; x <= lastX; x++) for (int z = firstZ; z <= lastZ; z++) {
            territoryPartitions.computeIfAbsent(key(x, z), ignored -> new HashSet<>()).add(regionKey);
        }
    }

    private WorldSpaceTerritoryGeometry.Geometry territoryGeometry(World world, long key) {
        final int cellSize = 16;
        int regionWidth = width(key), cx = centerX(key), cz = centerZ(key);
        int margin = regionWidth * 5 / 8 + cellSize;
        int west = Math.floorDiv(cx - margin, cellSize) * cellSize;
        int north = Math.floorDiv(cz - margin, cellSize) * cellSize;
        int east = Math.floorDiv(cx + margin, cellSize) * cellSize + cellSize;
        int south = Math.floorDiv(cz + margin, cellSize) * cellSize + cellSize;
        int columns = (east - west) / cellSize, rows = (south - north) / cellSize;
        int[] cells = new int[Math.multiplyExact(columns, rows)];
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            int sampleX = west + x * cellSize + cellSize / 2;
            int sampleZ = north + z * cellSize + cellSize / 2;
            if (key(world, sampleX, sampleZ) == key) cells[z * columns + x] = 1;
        }
        return WorldSpaceTerritoryGeometry.fromCells(cells, columns, west, north, cellSize);
    }

    private boolean externalBoundary(World world, long key, Sovereignty control) {
        int regionWidth = width(key), cx = centerX(key), cz = centerZ(key);
        int[][] neighbors = {{cx - regionWidth, cz}, {cx + regionWidth, cz},
                {cx, cz - regionWidth}, {cx, cz + regionWidth}};
        for (int[] point : neighbors) {
            long neighborKey = key(world, point[0], point[1]);
            if (neighborKey == key) continue;
            TerritorialInfluence.Power other = sovereignty(world, neighborKey).authority;
            if (!java.util.Objects.equals(control.authority, other)) return true;
        }
        return false;
    }

    static final class MapRegion {
        final long key;
        final Region identity;
        final Sovereignty control;
        final WorldSpaceTerritoryGeometry.Geometry geometry;
        final boolean externalBoundary;

        MapRegion(long key, Region identity, Sovereignty control,
                  WorldSpaceTerritoryGeometry.Geometry geometry, boolean externalBoundary) {
            this.key = key;
            this.identity = identity;
            this.control = control;
            this.geometry = geometry;
            this.externalBoundary = externalBoundary;
        }
    }

    TerritorialInfluence.Power authority(World world, long key, Region original) {
        long tick = world.getTotalWorldTime(), revision = WorldSavedData_Flag.get(world).territorialRevision();
        if (tick != patrolAuthorityTick || revision != patrolAuthorityRevision) {
            patrolAuthority.clear();
            patrolAuthorityTick = tick;
            patrolAuthorityRevision = revision;
        }
        if (!patrolAuthority.containsKey(key)) patrolAuthority.put(key, authority(original, hub(world, key, sites(world, key))));
        return patrolAuthority.get(key);
    }

    private static TerritorialInfluence.Power authority(Region original, Occupation hub) {
        if (hub == null) return MilitaryRelations.available(original.civilization)
                ? new TerritorialInfluence.Power(original.civilization, null) : null;
        return hub.occupied() && MilitaryRelations.available(hub.faction()) ? TerritorialInfluence.power(hub) : null;
    }

    private static boolean supportedSite(Occupation site) {
        return site.occupied() && !site.campObj.isRaidType && !site.campObj.isOneTime && site.regionalValue() > 0
                && (site.owner != null || !MilitaryRelations.INDEPENDENT.equals(site.faction())) && MilitaryRelations.available(site.faction());
    }

    private static int supportValue(Occupation site) {
        return Math.max(1, site.logisticalValue() + site.regionalValue() / 5);
    }

    boolean stationSupportsPatrol(World world, Occupation site) {
        return supportedSite(site) && !site.attacked && RegionalForces.garrisonReady(world, site)
                && !missingMarkers.contains(site.id)
                && (site.personnelLimit(true) > 0 || site.personnelLimit(true) < 0 && MilitaryConfig.patrolSize > 0
                    || site.personnelLimit(false) > 0 || site.personnelLimit(false) < 0 && MilitaryConfig.garrisonSize > 0);
    }

    Occupation patrolSource(World world, long key, int x, int z, TerritorialInfluence.Power power, boolean authority) {
        Occupation best = null;
        long closest = Long.MAX_VALUE;
        for (Occupation site : sites(world, key)) {
            if (!stationSupportsPatrol(world, site) || !power.equals(TerritorialInfluence.power(site))) continue;
            boolean military = site.category() == SettlementCategory.MILITARY_INSTALLATION
                    || site.category() == SettlementCategory.LARGE_FORTIFIED_POSITION
                    || site.category() == SettlementCategory.SMALL_FORTIFIED_POSITION
                    || site.personnelLimit(true) > 0 && site.logisticalValue() >= 3;
            if (!authority && !military) continue;
            int reach = Math.min(width(key), 72 + site.regionalValue() * 14 + site.logisticalValue() * 16);
            long distance = site.developmentDistance(x, z);
            if (distance >= (long)reach * reach) continue;
            if (distance < closest || distance == closest && site.id.compareTo(best.id) < 0) {
                closest = distance;
                best = site;
            }
        }
        return best;
    }

    public static final class Sovereignty {
        public final long key;
        public final String name;
        public final String civilization;
        public final Occupation hub;
        public final TerritorialInfluence.Power authority;
        public final boolean contested;
        public final int logistics;
        public final Map<TerritorialInfluence.Power, Integer> infrastructure;

        private Sovereignty(long key, String name, String civilization, Occupation hub, TerritorialInfluence.Power authority,
                            boolean contested, Map<TerritorialInfluence.Power, Integer> infrastructure) {
            this.key = key;
            this.name = name;
            this.civilization = civilization;
            this.hub = hub;
            this.authority = authority;
            this.contested = contested;
            this.infrastructure = Collections.unmodifiableMap(infrastructure);
            logistics = authority == null ? 0 : infrastructure.getOrDefault(authority, 0);
        }
    }

    private Region survey(World world, long key) {
        int width = width(key), cx = centerX(key), cz = centerZ(key);
        String[] core = new String[9];
        int index = 0;
        for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) {
            core[index++] = MilitarySites.biome(world, cx + ox * width / 3, cz + oz * width / 3);
        }
        String[] neighbours = {
                MilitarySites.biome(world, cx - width, cz), MilitarySites.biome(world, cx + width, cz),
                MilitarySites.biome(world, cx, cz - width), MilitarySites.biome(world, cx, cz + width)
        };
        String first = "", second = "";
        int best = 0, runnerUp = 0;
        for (String id : MilitaryRelations.factions()) {
            MilitaryRelations.Faction faction = MilitaryRelations.definition(id);
            if (!faction.enabled || faction.regionalWeight == 0 || MilitaryRelations.INDEPENDENT.equals(id)
                    || MilitaryRelations.permanentlyHostile(id) && MilitarySites.protectedStartingArea(cx, cz)) continue;
            int center = MilitarySites.homelandAffinity(faction, core[4]);
            if (center == 0) continue;
            int affinity = center * 2;
            for (String biome : core) affinity += MilitarySites.homelandAffinity(faction, biome);
            for (String biome : neighbours) {
                affinity += MilitarySites.homelandAffinity(faction, biome) * MilitaryConfig.influenceStrength / 200;
            }
            int roll = 65 + MilitarySites.random(world, x(key), z(key), SALT ^ id.hashCode()).nextInt(81);
            if (MilitaryRelations.permanentlyHostile(id)
                    && MilitarySites.random(world, x(key), z(key), ~SALT).nextInt(13) == 0) roll *= 7;
            int score = affinity * faction.regionalWeight * roll;
            if (score > best) {
                second = first;
                runnerUp = best;
                first = id;
                best = score;
            } else if (score > runnerUp) {
                second = id;
                runnerUp = score;
            }
        }
        String authored = MilitarySites.authoredFaction(world, cx, cz);
        if (authored != null) first = authored;
        Region result = new Region(first, second, core[4]);
        result.name = name(world, key, first);
        return result;
    }

    private static String name(World world, long key, String civilization) {
        java.util.Random random = MilitarySites.random(world, x(key), z(key), SALT ^ key ^ 0x72BE318FC1EBEDFDL);
        MilitaryRelations.Faction culture = MilitaryRelations.definition(civilization);
        if (culture != null && culture.places.length > 0 && culture.districts.length > 0) {
            return culture.places[random.nextInt(culture.places.length)] + " "
                    + culture.districts[random.nextInt(culture.districts.length)];
        }
        return NAME_STEMS[random.nextInt(NAME_STEMS.length)] + NAME_ENDS[random.nextInt(NAME_ENDS.length)] + " "
                + NAME_DISTRICTS[random.nextInt(NAME_DISTRICTS.length)];
    }

    // These partitions share the existing regional population budget. Control changes never refill them.
    enum Supply { COMMAND, LOCAL, IRREGULAR }

    Supply supply(World world, long key, TerritorialInfluence.Power power, boolean irregular) {
        if (!enabled(world)) return Supply.COMMAND;
        if (irregular) return Supply.IRREGULAR;
        return power.equals(sovereignty(world, key).authority) ? Supply.COMMAND : Supply.LOCAL;
    }

    int spend(World world, long key, Supply lane, int requested, boolean partial) {
        if (requested <= 0) return 0;
        Region region = establish(world, key);
        refreshSupply(world, key, region);
        int amount = Math.min(requested, region.supply[lane.ordinal()]);
        if (amount == 0 || !partial && amount < requested) return 0;
        region.supply[lane.ordinal()] -= amount;
        markDirty();
        return amount;
    }

    int availableSupply(World world, long key, Supply lane) {
        Region region = establish(world, key);
        refreshSupply(world, key, region);
        return region.supply[lane.ordinal()];
    }

    private void refreshSupply(World world, long key, Region region) {
        int budget = supplyBudget(region);
        int[] capacity = capacity(world, budget);
        long now = world.getTotalWorldTime();
        if (!region.partitioned) {
            if (region.lastSupply < 0) {
                region.lastSupply = now;
                region.supply[0] = capacity[0];
                region.supply[2] = capacity[2];
            } else {
                // Migrate the existing unspent balance without generating a second reserve.
                int remaining = region.supply[0];
                for (int i = 0; i < capacity.length; i++) {
                    region.supply[i] = Math.min(remaining, capacity[i]);
                    remaining -= region.supply[i];
                }
            }
            region.partitioned = true;
            markDirty();
        }
        if (now <= region.lastSupply) return;
        Sovereignty control = sovereignty(world, key);
        int support = Math.min(8, control.logistics);
        int spacing = Math.max(40, MilitaryConfig.regionalSupplyInterval * 8 / (8 + support));
        long credits = (now - region.lastSupply) / spacing;
        if (credits <= 0) return;
        region.lastSupply += credits * spacing;
        if (!enabled(world)) {
            region.supply[0] = (int)Math.min(capacity[0], region.supply[0] + credits);
        } else {
            long end = credits + region.supplySequence;
            long local = (end + 1) / 5 - (region.supplySequence + 1) / 5;
            long irregular = end / 5;
            boolean localSupport = control.infrastructure.keySet().stream().anyMatch(power -> !power.equals(control.authority));
            if (localSupport) region.supply[1] = (int)Math.min(capacity[1], region.supply[1] + local);
            region.supply[2] = (int)Math.min(capacity[2], region.supply[2] + irregular);
            region.supply[0] = (int)Math.min(capacity[0], region.supply[0] + credits - local - irregular);
            region.supplySequence = (int)(end % 5);
        }
        markDirty();
    }

    private static int[] capacity(World world, int budget) {
        if (!enabled(world)) return new int[]{budget, 0, 0};
        int local = Math.max(1, budget / 4), irregular = Math.max(1, budget / 8);
        return new int[]{budget - local - irregular, local, irregular};
    }

    int[] supplyLimits(World world, long key) {
        return capacity(world, supplyBudget(original(world, key)));
    }

    // Change only the bank of replacements, preserving the live population ceiling.
    private static int supplyBudget(Region region) {
        int limit = populationLimit(region);
        MilitaryRelations.Faction profile = MilitaryRelations.definition(region.civilization);
        return profile == null || limit < 4 ? limit : Math.max(4, limit * profile.reservePercent / 100);
    }

    int populationLimit(World world, long key) {
        return populationLimit(original(world, key));
    }

    private static int populationLimit(Region region) {
        int limit = MilitaryConfig.regionalPopulation;
        return MilitaryRelations.CINDER.equals(region.civilization) ? Math.min(192, limit + limit / 2) : limit;
    }

    void restoreManpower(World world, long key, Supply lane, int amount) {
        if (amount <= 0) return;
        Region region = regions.get(key);
        int i = lane.ordinal();
        region.supply[i] = Math.min(capacity(world, populationLimit(region))[i], region.supply[i] + amount);
        markDirty();
    }

    static final class Region {
        final String civilization, neighbour, biome;
        String name = "";
        final int[] supply = new int[Supply.values().length];
        transient WorldSpaceTerritoryGeometry.Geometry territoryGeometry;
        long lastSupply = -1, nextPatrol, nextRaid, nextVehicle, nextCounterattack, firstHubCandidate = -1;
        UUID hub;
        NBTTagCompound lastSpawn;
        boolean partitioned;
        int supplySequence;
        Region(String civilization, String neighbour, String biome) {
            this.civilization = civilization;
            this.neighbour = neighbour;
            this.biome = biome;
        }
    }

    @Override public void readFromNBT(NBTTagCompound root) {
        width = Math.max(192, Math.min(8192, root.getInteger("Width")));
        expansionWidth = root.hasKey("ExpansionWidth") ? Math.max(192, Math.min(8192, root.getInteger("ExpansionWidth"))) : 0;
        regions.clear();
        territoryPartitions.clear();
        surveys.clear();
        regionalSites.clear();
        surveyedSites.clear();
        missingMarkers.clear();
        NBTTagList missing = root.getTagList("MissingMarkers", 8);
        for (int i = 0; i < missing.tagCount(); i++) {
            UUID id = MilitaryEconomy.parseUuid(missing.getStringTagAt(i));
            if (id != null) missingMarkers.add(id);
        }
        int[] sites = root.getIntArray("Sites");
        for (int i = 0; i + 1 < sites.length; i += 2) surveyedSites.add(key(sites[i], sites[i + 1]));
        NBTTagList entries = root.getTagList("Regions", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound tag = entries.getCompoundTagAt(i);
            Region region = new Region(tag.getString("Civilization"), tag.getString("Neighbour"), tag.getString("Biome"));
            region.name = tag.getString("Name");
            region.lastSupply = tag.hasKey("LastSupply") ? tag.getLong("LastSupply") : -1;
            region.supply[0] = Math.max(0, tag.getInteger("Manpower"));
            region.supply[1] = Math.max(0, tag.getInteger("LocalSupply"));
            region.supply[2] = Math.max(0, tag.getInteger("IrregularSupply"));
            region.partitioned = tag.getBoolean("PartitionedSupply");
            region.supplySequence = Math.floorMod(tag.getInteger("SupplySequence"), 5);
            region.hub = MilitaryEconomy.parseUuid(tag.getString("Hub"));
            region.firstHubCandidate = tag.hasKey("FirstHubCandidate") ? tag.getLong("FirstHubCandidate") : -1;
            region.nextPatrol = tag.getLong("NextPatrol");
            region.nextRaid = tag.getLong("NextRaid");
            region.nextVehicle = tag.getLong("NextVehicle");
            region.nextCounterattack = tag.getLong("NextCounterattack");
            regions.put(tag.getLong("Key"), region);
        }
        for (long key : regions.keySet()) indexTerritory(key);
    }

    @Override public void writeToNBT(NBTTagCompound root) {
        root.setInteger("Width", width);
        root.setInteger("ExpansionWidth", expansionWidth);
        int[] sites = new int[surveyedSites.size() * 2];
        int i = 0;
        for (long key : surveyedSites) {
            sites[i++] = x(key);
            sites[i++] = z(key);
        }
        root.setIntArray("Sites", sites);
        NBTTagList missing = new NBTTagList();
        for (UUID id : missingMarkers) missing.appendTag(new net.minecraft.nbt.NBTTagString(id.toString()));
        root.setTag("MissingMarkers", missing);
        NBTTagList entries = new NBTTagList();
        for (Map.Entry<Long, Region> entry : regions.entrySet()) {
            Region region = entry.getValue();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("Key", entry.getKey());
            tag.setString("Civilization", region.civilization);
            tag.setString("Neighbour", region.neighbour);
            tag.setString("Biome", region.biome);
            if (!region.name.isEmpty()) tag.setString("Name", region.name);
            tag.setLong("LastSupply", region.lastSupply);
            tag.setInteger("Manpower", region.supply[0]);
            tag.setInteger("LocalSupply", region.supply[1]);
            tag.setInteger("IrregularSupply", region.supply[2]);
            tag.setBoolean("PartitionedSupply", region.partitioned);
            tag.setInteger("SupplySequence", region.supplySequence);
            tag.setLong("FirstHubCandidate", region.firstHubCandidate);
            if (region.hub != null) tag.setString("Hub", region.hub.toString());
            tag.setLong("NextPatrol", region.nextPatrol);
            tag.setLong("NextRaid", region.nextRaid);
            tag.setLong("NextVehicle", region.nextVehicle);
            tag.setLong("NextCounterattack", region.nextCounterattack);
            entries.appendTag(tag);
        }
        root.setTag("Regions", entries);
    }
}
