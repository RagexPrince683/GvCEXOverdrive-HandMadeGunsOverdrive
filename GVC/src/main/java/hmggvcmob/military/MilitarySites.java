package hmggvcmob.military;

import com.google.gson.Gson;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.IWorldGenerator;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.world.World;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.init.Blocks;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class MilitarySites implements IWorldGenerator {
    private static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, List<Definition>> POOLS = new LinkedHashMap<>();
    private static final Map<Integer, Map<Long, List<FixedSite>>> FIXED = new LinkedHashMap<>();
    private static Overrides overrides = new Overrides();
    private static final ConcurrentLinkedQueue<Population> DEFERRED = new ConcurrentLinkedQueue<>();
    private static final Map<World, EnumMap<Tier, Map<Long, Candidate>>> CANDIDATES = new WeakHashMap<>();
    private static final long SITE_SALT = 0x456D67B883C30A41L;
    private static final long REGION_SALT = 0xD8933B2EF804615DL;
    private static final int SITE_GAP = 12;
    // Population in 1.7.10 can decorate the next chunk to the south or east.
    private static final int DECORATION_MARGIN = 16;
    static final String SHOWCASE_RULE = "gvcoShowcase";

    static void load(Path directory) {
        DEFINITIONS.clear();
        POOLS.clear();
        FIXED.clear();
        Definition[] entries = read(directory, "sites.json", Definition[].class, new Definition[0], true);
        Definition[] fieldworks = read(directory, "fieldworks.json", Definition[].class, new Definition[0], true);
        addDefinitions(entries);
        addDefinitions(fieldworks);
        addDefinitions(read(directory, "supply-sites.json", Definition[].class, new Definition[0], true));
        addDefinitions(read(directory, "civilization-sites.json", Definition[].class, new Definition[0], true));
        Definition[] development = read(directory, "regional-development.json", Definition[].class, new Definition[0], true);
        upgradeRegionalDefaults(development);
        addDefinitions(development);
        addDefinitions(read(directory, "urban-sites.json", Definition[].class, new Definition[0], true));
        addDefinitions(read(directory, "national-sites.json", Definition[].class, new Definition[0], true));
        overrides = read(directory, "regions.json", Overrides.class, new Overrides(), true);
        if (overrides.regions == null) overrides.regions = new RegionOverride[0];
        if (overrides.sites == null) overrides.sites = new FixedSite[0];
        overrides.regions = Arrays.stream(overrides.regions).limit(512).filter(value -> value != null && value.valid())
                .toArray(RegionOverride[]::new);
        overrides.sites = Arrays.stream(overrides.sites).limit(2048).filter(value -> value != null && value.valid())
                .toArray(FixedSite[]::new);
        for (FixedSite fixed : overrides.sites) {
            int half = DEFINITIONS.get(fixed.site).width / 2;
            Map<Long, List<FixedSite>> chunks = FIXED.computeIfAbsent(fixed.dimension, dimension -> new LinkedHashMap<>());
            for (int cx = (fixed.x - half - DECORATION_MARGIN) >> 4; cx <= (fixed.x + half + DECORATION_MARGIN) >> 4; cx++) {
                for (int cz = (fixed.z - half - DECORATION_MARGIN) >> 4; cz <= (fixed.z + half + DECORATION_MARGIN) >> 4; cz++) {
                    chunks.computeIfAbsent(ChunkCoordIntPair.chunkXZ2Int(cx, cz), chunk -> new ArrayList<>()).add(fixed);
                }
            }
        }
        FMLLog.info("[GVC military] Loaded %d regional site definitions, %d authored regions and %d fixed sites",
                DEFINITIONS.size(), overrides.regions.length, overrides.sites.length);
    }

    private static void upgradeRegionalDefaults(Definition[] configured) {
        // Old copied defaults disabled siege objectives on standing road watches and local works.
        // The versioned bundled entries identify the templates whose saved capture flags need updating.
        try (InputStream defaults = MilitarySites.class.getResourceAsStream("/assets/gvcmob/military/regional-development.json")) {
            if (defaults == null) return;
            Definition[] rules = new Gson().fromJson(new InputStreamReader(defaults, StandardCharsets.UTF_8), Definition[].class);
            for (Definition site : configured) {
                if (site == null) continue;
                for (Definition rule : rules) {
                    if (!rule.id.equals(site.id) || !rule.layout.equals(site.layout)
                            || !rule.faction.equals(site.faction) || rule.classification != site.classification) continue;
                    if (site.captureVersion == 0 && rule.captureVersion != 0) {
                        site.capture = rule.capture;
                        site.captureVersion = rule.captureVersion;
                    }
                    // Migrate only exact copies of the former lowland market climate list.
                    if ("crossroads".equals(site.faction)
                            && Arrays.equals(site.biomes, new String[]{"plains", "forest", "coast", "swamp", "jungle", "hills"})) {
                        site.biomes = rule.biomes;
                    }
                    break;
                }
            }
        } catch (IOException | RuntimeException failure) {
            FMLLog.warning("[GVC military] Cannot upgrade legacy regional siege defaults: %s", failure.getMessage());
        }
    }

    private static void addDefinitions(Definition[] entries) {
        for (Definition site : entries) {
            if (site == null || !site.valid() || DEFINITIONS.containsKey(site.id)) {
                FMLLog.warning("[GVC military] Ignored invalid or duplicate site: %s", site == null ? "null" : site.id);
                continue;
            }
            DEFINITIONS.put(site.id, site);
            POOLS.computeIfAbsent(site.faction, key -> new ArrayList<>()).add(site);
        }
    }

    static <T> T read(Path directory, String file, Class<T> type, T fallback, boolean bundled) {
        Path path = directory.resolve(file);
        String resource = "/assets/gvcmob/military/" + file;
        try {
            if (Files.notExists(path)) {
                if (!bundled) return fallback;
                try (InputStream input = MilitarySites.class.getResourceAsStream(resource)) {
                    if (input == null) throw new IOException("Missing default " + file);
                    Files.copy(input, path);
                }
            }
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                T parsed = new Gson().fromJson(reader, type);
                if (parsed == null) throw new IllegalArgumentException("Empty definition");
                return parsed;
            }
        } catch (IOException | RuntimeException failure) {
            FMLLog.warning("[GVC military] Cannot load %s: %s", path, failure.getMessage());
            if (bundled) {
                try (InputStream input = MilitarySites.class.getResourceAsStream(resource)) {
                    if (input != null) {
                        T parsed = new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), type);
                        if (parsed != null) return parsed;
                    }
                } catch (IOException | RuntimeException invalidDefault) {
                    FMLLog.severe("[GVC military] Cannot read bundled %s: %s", file, invalidDefault.getMessage());
                }
            }
            return fallback;
        }
    }

    @Override
    public void generate(Random ignored, int chunkX, int chunkZ, World world, IChunkProvider generator, IChunkProvider loaded) {
        if (world.isRemote) return;
        if (!MilitarySystem.onServerThread()) {
            DEFERRED.add(new Population(world, generator, chunkX, chunkZ));
            return;
        }
        generate(world, generator, chunkX, chunkZ);
    }

    private static final class Population {
        final World world;
        final IChunkProvider generator;
        final int x, z;

        Population(World world, IChunkProvider generator, int x, int z) {
            this.world = world;
            this.generator = generator;
            this.x = x;
            this.z = z;
        }
    }

    static void drainGeneration() {
        for (int i = 0; i < 32; i++) {
            Population work = DEFERRED.poll();
            if (work == null) return;
            if (net.minecraftforge.common.DimensionManager.getWorld(work.world.provider.dimensionId) == work.world
                    && residentChunk(work.world, work.x, work.z) != null) generate(work.world, work.generator, work.x, work.z);
        }
    }

    static void clearGeneration() {
        DEFERRED.clear();
        CANDIDATES.clear();
        RegionalGeography.clear();
    }

    private static void generate(World world, IChunkProvider generator, int chunkX, int chunkZ) {
        if (isShowcase(world)) return;
        boolean regional = MilitaryRegions.enabled(world);
        if (regional) {
            MilitaryRegions regions = MilitaryRegions.get(world);
            regions.establish(world, regions.key(world, chunkX * 16 + 8, chunkZ * 16 + 8));
            Chunk chunk = loadedChunk(world, chunkX, chunkZ);
            if (chunk != null) NoMansLand.generate(world, generator, chunk, regions);
        }
        int dimension = world.provider.dimensionId;
        Map<Long, List<FixedSite>> fixedChunks = FIXED.get(dimension);
        List<FixedSite> fixedSites = fixedChunks == null ? null : fixedChunks.get(ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ));
        if (fixedSites != null) for (FixedSite fixed : fixedSites) {
            Definition site = DEFINITIONS.get(fixed.site);
            if (footprintReady(world, fixed.x, fixed.z, site.width / 2)) {
                place(world, fixed.x, fixed.z, fixed.rotation, site, fixed.faction == null ? site.faction : fixed.faction,
                        false, "fixed");
            }
        }
        if (!regional || !MilitaryConfig.regionalSites) return;
        MilitaryRoads.chunkReady(world, chunkX, chunkZ);
        generateRegional(world, chunkX, chunkZ);
    }

    private static void generateRegional(World world, int chunkX, int chunkZ) {
        MilitaryRegions regions = MilitaryRegions.get(world);
        Chunk chunk = residentChunk(world, chunkX, chunkZ);
        if (chunk == null) return;
        ModularSettlements settlements = ModularSettlements.get(world);
        settlements.populationComplete(chunk);
        MilitaryRoads.population(world, chunkX, chunkZ);
        if (settlements.surveyExisting(world, chunk)) return;
        for (Tier tier : Tier.values()) {
            int reach = (tier == Tier.TOWN ? DistrictPlanner.networkReach() + 64 : tier == Tier.INSTALLATION ? 176 : 80) / 16 + 1;
            if (tier == Tier.FRONTIER && (!MilitaryConfig.borderWorks || !MilitaryConfig.fieldworks)) continue;
            int grid = tier.grid();
            for (int cellX = Math.floorDiv(chunkX - reach, grid); cellX <= Math.floorDiv(chunkX + reach, grid); cellX++) {
                for (int cellZ = Math.floorDiv(chunkZ - reach, grid); cellZ <= Math.floorDiv(chunkZ + reach, grid); cellZ++) {
                    Plan plan = plan(world, tier, cellX, cellZ);
                    if (Math.abs((plan.x >> 4) - chunkX) > reach || Math.abs((plan.z >> 4) - chunkZ) > reach
                            || regions.siteSurveyed(plan.x, plan.z)) continue;
                    Candidate candidate = candidate(world, regions, plan);
                    if (candidate == null) continue;
                    if (regions.siteSurveyed(candidate.x, candidate.z)) continue;

                    if (legacyWater(candidate.site)) {
                        int half = candidate.site.width / 2;
                        if (withinFootprint(chunkX, chunkZ, plan.x, plan.z, half) && footprintReady(world, plan.x, plan.z, half)
                                && !fixedOverlap(world, plan.x - half, plan.z - half, plan.x + half, plan.z + half)
                                && regions.beginSite(plan.x, plan.z)) {
                            place(world, plan.x, plan.z, candidate.rotation, candidate.site, candidate.faction, true, "regional");
                        }
                        continue;
                    }
                    int extent = (DistrictPlanner.reach(candidate.site) + 15) / 16;
                    if (Math.abs((candidate.x >> 4) - chunkX) > extent || Math.abs((candidate.z >> 4) - chunkZ) > extent) continue;
                    if (settlements.start(world, chunk, candidate.x, candidate.z, candidate.rotation, candidate.site, candidate.faction,
                            candidate.zone, tier != Tier.TOWN)) return;
                }
            }
        }
    }

    private static boolean legacyWater(Definition site) { return "RIG".equals(site.layout) || "DERELICT_RIG".equals(site.layout); }

    /** A major site can reserve its actual footprint before an adjacent lower-tier site claims its first slice. */
    static void reserveTownPriority(World world, DistrictPlan lower, DistrictConstruction construction) {
        if (MilitaryConfig.townPercent == 0) return;
        Definition definition = definition(lower.type);
        int distance = DistrictPlanner.reach(definition) + DistrictPlanner.networkReach() + 48 + MilitaryConfig.modularSpacing;
        int grid = Tier.TOWN.grid() * 16;
        MilitaryRegions regions = MilitaryRegions.get(world);
        for (int cz = Math.floorDiv(lower.z - distance, grid); cz <= Math.floorDiv(lower.z + distance, grid); cz++) {
            for (int cx = Math.floorDiv(lower.x - distance, grid); cx <= Math.floorDiv(lower.x + distance, grid); cx++) {
                Plan plan = plan(world, Tier.TOWN, cx, cz);
                if ((plan.x == lower.x && plan.z == lower.z) || Math.abs(plan.x - lower.x) > distance
                        || Math.abs(plan.z - lower.z) > distance || regions.siteSurveyed(plan.x, plan.z)) continue;
                Candidate town = candidate(world, regions, plan);
                if (town != null && !legacyWater(town.site)
                        && construction.reservePriority(world, lower, town.x, town.z, town.rotation, town.site, town.faction, town.zone))
                    return;
            }
        }
    }

    private static Plan plan(World world, Tier tier, int cellX, int cellZ) {
        Random random = random(world, cellX, cellZ, SITE_SALT ^ tier.salt);
        int grid = tier.grid();
        int margin = tier == Tier.TOWN ? Math.max(4, grid / 4) : 1;
        int roll = random.nextInt(100);
        int x = (cellX * grid + margin + random.nextInt(grid - 2 * margin)) * 16 + 8;
        int z = (cellZ * grid + margin + random.nextInt(grid - 2 * margin)) * 16 + 8;
        return new Plan(tier, cellX, cellZ, x, z, roll, random);
    }

    private static boolean townDistrict(World world, int x, int z) {
        if (MilitaryConfig.townPercent == 0 || MilitaryConfig.developmentBonus == 0) return false;
        int grid = Tier.TOWN.grid() * 16;
        Plan town = plan(world, Tier.TOWN, Math.floorDiv(x, grid), Math.floorDiv(z, grid));
        return town.roll < MilitaryConfig.townPercent && Math.max(Math.abs(town.x - x), Math.abs(town.z - z)) <= 148;
    }

    private static Candidate candidate(World world, MilitaryRegions regions, Plan plan) {
        Map<Long, Candidate> cache = CANDIDATES.computeIfAbsent(world, ignored -> new EnumMap<>(Tier.class))
                .computeIfAbsent(plan.tier, ignored -> new LinkedHashMap<Long, Candidate>(128, .75F, true) {
                    @Override protected boolean removeEldestEntry(Map.Entry<Long, Candidate> eldest) { return size() > 1024; }
                });
        long key = ChunkCoordIntPair.chunkXZ2Int(plan.cellX, plan.cellZ);
        if (cache.containsKey(key)) return cache.get(key);
        Candidate selected = selectCandidate(world, regions, plan);
        if (selected != null && !legacyWater(selected.site)) selected = locate(world, regions, selected);
        cache.put(key, selected);
        if (selected != null && MilitaryConfig.diagnostics) FMLLog.info(
                "[GVCO generation] candidate %s %d,%d selected %s %s %s",
                plan.tier, selected.x, selected.z, selected.site.id, selected.faction, selected.zone);
        return selected;
    }

    private static Candidate locate(World world, MilitaryRegions regions, Candidate original) {
        RegionalGeography terrain = RegionalGeography.of(world);
        SettlementCategory category = original.site.category();
        boolean minor = category == SettlementCategory.SMALL_FORTIFIED_POSITION;
        boolean elevated = minor && !original.site.fieldwork && !original.site.layout.contains("TRENCH");
        int half = minor ? 6 : category == SettlementCategory.CITY ? 25 : 18;
        int radius = category == SettlementCategory.CITY || category == SettlementCategory.TOWN ? 48 : minor ? 0 : 16;
        int bestX = original.x, bestZ = original.z, best = Integer.MAX_VALUE;
        long founding = regions.key(world, original.x, original.z);
        int coast = minor ? -1 : DistrictPlanner.shore(world, original.x, original.z);
        String authored = authoredFaction(world, original.x, original.z);
        for (int dz = -radius; dz <= radius; dz += 16) for (int dx = -radius; dx <= radius; dx += 16) {
            int x = original.x + dx, z = original.z + dz;
            if (regions.key(world, x, z) != founding || !proceduralAt(world, x, z)
                    || !java.util.Objects.equals(authoredFaction(world, x, z), authored)) continue;
            int cost = terrain.siteCost(world, x, z, half, elevated) + (Math.abs(dx) + Math.abs(dz)) / 4;
            // A coastal candidate stays on its waterfront instead of moving to the middle of the dry plain.
            if (coast >= 0 && (dx != 0 || dz != 0)) cost += (Math.abs(dx) + Math.abs(dz)) / 2;
            if (cost < best) { best = cost; bestX = x; bestZ = z; }
        }
        return new Candidate(bestX, bestZ, original.rotation, original.site, original.faction, original.zone);
    }

    private static Candidate decline(Plan plan, String reason) {
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] candidate %s %d,%d rejected %s",
                plan.tier, plan.x, plan.z, reason);
        return null;
    }

    private static Candidate selectCandidate(World world, MilitaryRegions regions, Plan plan) {
        boolean developed = plan.tier != Tier.TOWN && plan.tier != Tier.FRONTIER && townDistrict(world, plan.x, plan.z);
        int wanted = plan.tier.chance() + (developed && plan.tier.chance() > 0 ? MilitaryConfig.developmentBonus : 0);
        if (plan.roll >= wanted) return decline(plan, "frequency roll");
        int x = plan.x, z = plan.z;
        RegionOverride authored = regionOverride(world, x, z);
        if (authored != null && !authored.procedural) return decline(plan, "authored exclusion");
        String biome = biome(world, x, z);
        long regionKey = regions.key(world, x, z);
        MilitaryRegions.Region region = regions.original(world, regionKey);
        boolean assigned = authored != null && authored.faction != null;
        String faction = assigned ? authored.faction : region.civilization;
        if (!assigned && "ocean".equals(biome) && plan.tier == Tier.INSTALLATION && nearCoast(world, x, z)) {
            // Legacy offshore rigs are installations, separate from coastal land homelands.
            faction = MilitaryRelations.available("free_company") ? "free_company" : "";
            Definition rig = chooseSite(faction, biome, plan.random, plan.tier, SettlementDevelopment.Zone.INTERIOR, false);
            return rig == null ? decline(plan, "no eligible offshore definition")
                    : new Candidate(x, z, plan.random.nextInt(4), rig, faction, SettlementDevelopment.Zone.INTERIOR);
        }
        if (!assigned && excludedHomeland(biome)) return decline(plan, "excluded biome " + biome);
        boolean local = assigned || faction.isEmpty() || homelandAffinity(MilitaryRelations.definition(faction), biome) > 0;
        Random random = plan.random;
        SettlementDevelopment.Zone zone = SettlementDevelopment.zone(world, regions, regionKey, faction, x, z);
        if (faction.isEmpty()) {
            if (!MilitaryConfig.abandonedSites || random.nextInt(100) >= SettlementDevelopment.ruins(zone, true))
                return decline(plan, "unclaimed development policy");
        } else if (plan.tier == Tier.INSTALLATION && MilitaryConfig.abandonedSites && authored == null
                && !MilitaryRelations.permanentlyHostile(faction) && random.nextInt(100) < SettlementDevelopment.ruins(zone, false)) {
            faction = "";
        }
        if (MilitaryRelations.permanentlyHostile(faction) && protectedStartingArea(world, x, z))
            return decline(plan, "protected starting area");
        if (plan.tier == Tier.FRONTIER) {
            if (!local || zone != SettlementDevelopment.Zone.FRONTIER || !MilitaryRelations.available(faction)
                    || protectedStartingArea(world, x, z)) return decline(plan, "frontier eligibility " + faction + " " + zone);
            Definition works = frontierSite(faction);
            if (works == null || MilitaryConfig.modularCategoryWeights[works.category().ordinal()] == 0)
                return decline(plan, "no enabled frontier definition");
            return new Candidate(x, z, random.nextInt(4), works, faction, zone);
        }
        Definition site = local || faction.isEmpty() ? chooseSite(faction, biome, random, plan.tier, zone, developed) : null;
        if (site == null && (plan.tier == Tier.INSTALLATION || !local) && !region.neighbour.equals(faction) && authored == null
                && !faction.isEmpty() && !MilitaryRelations.permanentlyHostile(faction) && !MilitaryRelations.permanentlyHostile(region.neighbour)
                && homelandAffinity(MilitaryRelations.definition(region.neighbour), biome) > 0) {
            faction = region.neighbour;
            site = chooseSite(faction, biome, random, plan.tier, zone, developed);
        }
        return site == null ? decline(plan, "no eligible definition " + biome + " " + faction + " " + zone)
                : new Candidate(x, z, random.nextInt(4), site, faction, zone);
    }

    private static Definition frontierSite(String faction) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        List<Definition> options = POOLS.get(faction);
        if (options != null) for (Definition site : options) {
            if (site.borderOnly && (profile.structures.length == 0 || Arrays.asList(profile.structures).contains(site.id))) return site;
        }
        Definition fallback = definition("frontier_entrenchment");
        return fallback != null && (profile.structures.length == 0 || Arrays.asList(profile.structures).contains(fallback.id)) ? fallback : null;
    }

    static boolean fixedOverlap(World world, int minX, int minZ, int maxX, int maxZ) {
        for (FixedSite fixed : overrides.sites) {
            if (fixed.dimension != world.provider.dimensionId) continue;
            int half = DEFINITIONS.get(fixed.site).width / 2;
            if (maxX >= fixed.x - half && minX <= fixed.x + half && maxZ >= fixed.z - half && minZ <= fixed.z + half) return true;
        }
        return false;
    }

    private enum Tier {
        TOWN(0x4C62D89BL), INSTALLATION(0L), MINOR(0x5F47CA09L), FRONTIER(0x1918AA4DL);

        final long salt;
        Tier(long salt) { this.salt = salt; }

        int grid() {
            if (this == FRONTIER) return 6;
            return this == TOWN ? MilitaryConfig.townSpacing : this == INSTALLATION ? MilitaryConfig.siteSpacing : MilitaryConfig.minorSiteSpacing;
        }

        int chance() {
            if (this == FRONTIER) return MilitaryConfig.borderPercent;
            return this == TOWN ? MilitaryConfig.townPercent : this == INSTALLATION ? MilitaryConfig.siteDensity : MilitaryConfig.minorSitePercent;
        }
    }

    private static final class Plan {
        final Tier tier;
        final int cellX, cellZ, x, z, roll;
        final Random random;

        Plan(Tier tier, int cellX, int cellZ, int x, int z, int roll, Random random) {
            this.tier = tier;
            this.cellX = cellX;
            this.cellZ = cellZ;
            this.x = x;
            this.z = z;
            this.roll = roll;
            this.random = random;
        }
    }

    private static final class Candidate {
        final int x, z, rotation;
        final Definition site;
        final String faction;
        final SettlementDevelopment.Zone zone;

        Candidate(int x, int z, int rotation, Definition site, String faction, SettlementDevelopment.Zone zone) {
            this.x = x;
            this.z = z;
            this.rotation = rotation;
            this.site = site;
            this.faction = faction;
            this.zone = zone;
        }
    }

    public static boolean isShowcase(World world) {
        return world.getGameRules().getGameRuleBooleanValue(SHOWCASE_RULE);
    }

    static List<String> ids() { return new ArrayList<>(DEFINITIONS.keySet()); }

    static Definition definition(String id) { return DEFINITIONS.get(id); }

    static boolean testPlacement(World world, String id, int x, int z, int turn, boolean preview) {
        MilitarySystem.requireServerThread();
        Definition site = DEFINITIONS.get(id);
        if (site == null || world.isRemote || turn < 0 || turn > 3 || Math.abs((long)x) >= 29999872
                || Math.abs((long)z) >= 29999872 || !preview && isShowcase(world)) return false;
        int half = site.width / 2;
        IChunkProvider chunks = world.getChunkProvider();
        for (int cx = ((x - half) >> 4) - 1; cx <= ((x + half) >> 4) + 1; cx++) {
            for (int cz = ((z - half) >> 4) - 1; cz <= ((z + half) >> 4) + 1; cz++) chunks.loadChunk(cx, cz);
        }
        if (!preview) return place(world, x, z, turn, site, site.faction, false, "structure_plan") != null;
        if (!populated(world, x - half, z - half, x + half, z + half)
                || overlaps(world, x, z, half, 1)) return false;
        MilitarySiteLayout plan = MilitarySiteLayout.survey(world, site, x, z, turn, biome(world, x, z), true);
        if (plan == null) return false;
        plan.build(null, random(world, x, z, SITE_SALT ^ REGION_SALT));
        return true;
    }

    private static boolean withinFootprint(int chunkX, int chunkZ, int x, int z, int half) {
        int buffered = half + DECORATION_MARGIN;
        return chunkX >= ((x - buffered) >> 4) && chunkX <= ((x + buffered) >> 4)
                && chunkZ >= ((z - buffered) >> 4) && chunkZ <= ((z + buffered) >> 4);
    }

    private static boolean footprintReady(World world, int x, int z, int half) {
        int buffered = half + DECORATION_MARGIN;
        return populated(world, x - buffered, z - buffered, x + buffered, z + buffered);
    }

    static Random random(World world, int x, int z, long salt) {
        long mixed = world.getSeed() ^ salt ^ (x * 0x62A9D9ED799705F5L) ^ (z * 0xCB24D0A5C88C35B3L);
        mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return new Random(mixed ^ mixed >>> 31);
    }

    public static List<String> regionalFactions(World world, int x, int z) {
        MilitaryRegions regions = MilitaryRegions.get(world);
        MilitaryRegions.Region original = regions.original(world, regions.key(world, x, z));
        String authored = authoredFaction(world, x, z);
        return Arrays.asList(authored == null ? original.civilization : authored, original.neighbour);
    }

    static boolean proceduralAt(World world, int x, int z) {
        RegionOverride region = regionOverride(world, x, z);
        return region == null || region.procedural;
    }

    private static RegionOverride regionOverride(World world, int x, int z) {
        for (RegionOverride region : overrides.regions) {
            if (world.provider.dimensionId == region.dimension && x >= region.minX && x <= region.maxX
                    && z >= region.minZ && z <= region.maxZ) return region;
        }
        return null;
    }

    static String authoredFaction(World world, int x, int z) {
        RegionOverride authored = regionOverride(world, x, z);
        return authored == null ? null : authored.faction;
    }

    static boolean protectedStartingArea(int x, int z) {
        long limit = MilitaryConfig.spawnBuffer;
        return (long)x * x + (long)z * z < limit * limit;
    }

    static boolean protectedStartingArea(World world, int x, int z) {
        return protectedStartingArea(x, z) || protectedStartingArea(x - world.getWorldInfo().getSpawnX(),
                z - world.getWorldInfo().getSpawnZ());
    }

    static int homelandAffinity(MilitaryRelations.Faction profile, String biome) {
        if (profile == null || !profile.enabled || excludedHomeland(biome)) return 0;
        if (Arrays.asList(profile.biomes).contains(biome)) return 12;
        if (Arrays.asList(profile.secondaryBiomes).contains(biome)) return 5;
        // Config-added Phase 5 factions may still rely on their configured site pool.
        if (profile.biomes.length != 0 || profile.secondaryBiomes.length != 0) return 0;
        return hasSiteInBiome(profile.id, biome) ? 5 : 0;
    }

    static boolean hasSiteInBiome(String faction, String biome) {
        if (!MilitaryRelations.available(faction)) return false;
        List<Definition> candidates = POOLS.get(faction);
        if (candidates != null) for (Definition site : candidates) if (matches(site, biome, faction)) return true;
        return false;
    }

    private static boolean excludedHomeland(String biome) {
        return "ocean".equals(biome) || "river".equals(biome) || "wilderness".equals(biome) || "other_dimension".equals(biome);
    }

    private static boolean nearCoast(World world, int x, int z) {
        for (int direction = 0; direction < 4; direction++) {
            int dx = direction % 2 == 0 ? 0 : direction == 1 ? 96 : -96;
            int dz = direction % 2 != 0 ? 0 : direction == 0 ? -96 : 96;
            if (!excludedHomeland(biome(world, x + dx, z + dz))) return true;
        }
        return false;
    }

    private static boolean matches(Definition site, String biome, String faction) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (MilitaryRelations.permanentlyHostile(faction) && site.classification == Occupation.Classification.SETTLEMENT) return false;
        return site.weight > 0 && !site.borderOnly && (!site.fieldwork || MilitaryConfig.fieldworks)
                && (profile == null || profile.structures.length == 0 || Arrays.asList(profile.structures).contains(site.id))
                && (Arrays.asList(site.biomes).contains(biome) || climateFallback(biome, site.biomes));
    }

    private static boolean climateFallback(String biome, String[] climates) {
        List<String> types = Arrays.asList(climates);
        if ("taiga".equals(biome)) return types.contains("snow") || types.contains("forest");
        if ("jungle".equals(biome)) return types.contains("forest") || types.contains("swamp");
        if ("savanna".equals(biome) || "mesa".equals(biome)) return types.contains("desert") || types.contains("plains");
        return false;
    }

    private static int siteWeight(Definition site, String biome, String faction, Tier tier, SettlementDevelopment.Zone zone,
                                  boolean developed) {
        if (site.tier() != tier || !matches(site, biome, faction)) return 0;
        SettlementCategory category = site.category();
        int weight = site.weight * MilitaryConfig.modularCategoryWeights[category.ordinal()];
        SettlementDevelopment.Profile profile = SettlementDevelopment.profile(faction);
        switch (category) {
            case CITY:
                if (zone == SettlementDevelopment.Zone.FRONTIER || zone == SettlementDevelopment.Zone.TRANSITION) return 0;
                int land = "hills".equals(biome) || "swamp".equals(biome) ? 1 : 2;
                return weight * profile.urban / 100 * land * (zone == SettlementDevelopment.Zone.HEARTLAND ? 3 : 1);
            case TOWN:
                if (zone == SettlementDevelopment.Zone.FRONTIER && (site.width > 29 || "REGIONAL_TOWN".equals(site.layout))) return 0;
                return weight * profile.rural / 100 * (zone == SettlementDevelopment.Zone.FRONTIER ? 1 : 3);
            default:
                if (zone == SettlementDevelopment.Zone.FRONTIER) return weight * profile.military / 40;
                if (zone == SettlementDevelopment.Zone.TRANSITION || developed && "DEPOT".equals(site.layout)) return weight * profile.military / 75;
                return weight * profile.military / 125;
        }
    }

    private static Definition chooseSite(String faction, String biome, Random random, Tier tier, SettlementDevelopment.Zone zone,
                                         boolean developed) {
        List<Definition> options = POOLS.get(faction);
        if (options == null) return null;
        int weight = 0;
        for (Definition site : options) weight += siteWeight(site, biome, faction, tier, zone, developed);
        if (weight == 0) return null;
        int draw = random.nextInt(weight);
        for (Definition site : options) if ((draw -= siteWeight(site, biome, faction, tier, zone, developed)) < 0) return site;
        return null;
    }

    static String biome(World world, int x, int z) {
        return classify(world.getWorldChunkManager().getBiomeGenAt(x, z));
    }

    static String classify(BiomeGenBase at) {
        if (at == null) return "plains";
        if (!registeredBiome(at)) return climateFallback(at);
        if (BiomeDictionary.isBiomeOfType(at, Type.NETHER) || BiomeDictionary.isBiomeOfType(at, Type.END)) return "other_dimension";
        if (BiomeDictionary.isBiomeOfType(at, Type.OCEAN)) return "ocean";
        if (BiomeDictionary.isBiomeOfType(at, Type.RIVER)) return "river";
        if (BiomeDictionary.isBiomeOfType(at, Type.MUSHROOM)) return "wilderness";
        if (BiomeDictionary.isBiomeOfType(at, Type.BEACH)) return "coast";
        if (BiomeDictionary.isBiomeOfType(at, Type.SNOWY)) return "snow";
        if (BiomeDictionary.isBiomeOfType(at, Type.JUNGLE)) return "jungle";
        if (BiomeDictionary.isBiomeOfType(at, Type.SAVANNA)) return "savanna";
        if (BiomeDictionary.isBiomeOfType(at, Type.MESA)) return "mesa";
        if (BiomeDictionary.isBiomeOfType(at, Type.CONIFEROUS)) return "taiga";
        if (BiomeDictionary.isBiomeOfType(at, Type.DESERT)
                || BiomeDictionary.isBiomeOfType(at, Type.SANDY) && BiomeDictionary.isBiomeOfType(at, Type.DRY)) return "desert";
        if (BiomeDictionary.isBiomeOfType(at, Type.SWAMP)) return "swamp";
        if (BiomeDictionary.isBiomeOfType(at, Type.MOUNTAIN) || BiomeDictionary.isBiomeOfType(at, Type.HILLS)) return "hills";
        if (BiomeDictionary.isBiomeOfType(at, Type.FOREST)) return "forest";
        if (BiomeDictionary.isBiomeOfType(at, Type.WATER)) return "river";
        if (BiomeDictionary.isBiomeOfType(at, Type.WASTELAND)) return "wilderness";
        return BiomeDictionary.isBiomeOfType(at, Type.PLAINS) ? "plains" : climateFallback(at);
    }

    static boolean registeredBiome(BiomeGenBase biome) {
        BiomeGenBase[] registry = BiomeGenBase.getBiomeGenArray();
        return biome != null && biome.biomeID >= 0 && biome.biomeID < registry.length && registry[biome.biomeID] == biome;
    }

    private static String climateFallback(BiomeGenBase biome) {
        if (biome.getEnableSnow() || biome.temperature < .15F) return "snow";
        if (biome.rainfall < .2F && (biome.topBlock == Blocks.sand || biome.temperature > 1F)) return "desert";
        return "plains";
    }

    /** Places an authored site on already loaded, populated and suitable terrain from the server thread. */
    public static Occupation placeAuthored(World world, String site, String faction, int x, int z, int rotation) {
        MilitarySystem.requireServerThread();
        Definition definition = DEFINITIONS.get(site);
        if (definition == null || world.isRemote || isShowcase(world) || rotation < 0 || rotation > 3) return null;
        return place(world, x, z, rotation, definition, faction == null ? definition.faction : faction, false, "authored");
    }

    private static Occupation place(World world, int x, int z, int rotation, Definition site, String faction,
                                    boolean tryOtherEntrances, String source) {
        if (site == null || !faction.isEmpty() && !MilitaryRelations.available(faction)) return null;
        if (MilitaryRelations.permanentlyHostile(faction) && site.classification == Occupation.Classification.SETTLEMENT) return null;
        int half = site.width / 2;
        if (!populated(world, x - half, z - half, x + half, z + half)) return null;
        if (overlaps(world, x, z, half, "structure_plan".equals(source) ? 1 : SITE_GAP)) return null;
        MilitarySiteLayout layout = survey(world, x, z, rotation, site, tryOtherEntrances);
        for (int retry = 1; tryOtherEntrances && !site.urban() && layout == null && retry < 4; retry++) {
            layout = survey(world, x, z, (rotation + retry) & 3, site);
        }
        if (layout == null) return null;
        return complete(layout, faction, source);
    }

    private static boolean overlaps(World world, int x, int z, int half, int gap) {
        for (Occupation other : WorldSavedData_Flag.get(world).near(x, z, (half + 42 + gap) * 2)) {
            int spacing = half + Math.max(7, other.footprint) + gap;
            if (Math.abs(other.flagPos[0] - x) <= spacing && Math.abs(other.flagPos[2] - z) <= spacing) return true;
        }
        return false;
    }

    static boolean populated(World world, int x1, int z1, int x2, int z2) {
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) {
            Chunk chunk = loadedChunk(world, cx, cz);
            if (chunk == null || !chunk.isTerrainPopulated) return false;
        }
        return true;
    }

    static Chunk loadedChunk(World world, int cx, int cz) {
        Chunk chunk = residentChunk(world, cx, cz);
        return chunk != null && chunk.isChunkLoaded ? chunk : null;
    }

    /** Pregenerators can put a real chunk in the server map without activating its entities. */
    static Chunk residentChunk(World world, int cx, int cz) {
        IChunkProvider provider = world.getChunkProvider();
        if (provider instanceof ChunkProviderServer) {
            return (Chunk) ((ChunkProviderServer) provider).loadedChunkHashMap.getValueByKey(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
        }
        if (!provider.chunkExists(cx, cz)) return null;
        Chunk chunk = provider.provideChunk(cx, cz);
        return chunk != null && chunk.xPosition == cx && chunk.zPosition == cz ? chunk : null;
    }

    static MilitarySiteLayout survey(World world, int x, int z, int rotation, Definition site) {
        return survey(world, x, z, rotation, site, false);
    }

    private static MilitarySiteLayout survey(World world, int x, int z, int rotation, Definition site, boolean tryOtherEntrances) {
        int half = site.width / 2;
        MilitarySiteLayout layout = MilitarySiteLayout.survey(world, site, x, z, rotation, biome(world, x, z), false, tryOtherEntrances);
        if (layout == null || world.villageCollectionObj != null
                && world.villageCollectionObj.findNearestVillage(x, layout.floor, z, half + 8) != null) return null;
        return layout;
    }

    private static Occupation complete(MilitarySiteLayout layout, String faction, String source) {
        World world = layout.world;
        int x = layout.x, z = layout.z;
        Definition site = layout.site;
        int y = layout.anchorY();
        WorldSavedData_Flag records = WorldSavedData_Flag.get(world);
        java.util.UUID id = WorldSavedData_Flag.anchorId(world, x, y, z);
        if (records.atBeacon(x, y, z) != null || records.byId(id) != null) return null;
        Occupation post = Occupation.generated(id, x, y, z, faction, site, world.getTotalWorldTime());
        post.captureRewardSpent = "authored".equals(source) || "structure_plan".equals(source);
        configureRegion(world, post);
        layout.build(post, random(world, x, z, SITE_SALT ^ REGION_SALT));
        post.setGeography(source, layout.geography());
        if (!records.register(post)) {
            throw new IllegalStateException("Settlement anchor was registered during placement: " + x + "," + y + "," + z);
        }
        layout.placeAnchor(post);
        MilitaryOccupation.populate(world, post);
        MilitaryVehicles.place(layout, post);
        MilitaryRoads.siteRegistered(world, post);
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] Generated %s (%s) at %s %s %s dim=%s rotation=%s",
                site.id, faction, x, layout.anchorY(), z, world.provider.dimensionId, layout.turn);
        return post;
    }

    static void configureRegion(World world, Occupation post) {
        RegionOverride region = regionOverride(world, post.flagPos[0], post.flagPos[2]);
        if (region != null) post.configureRegion(region.pricePercent, region.garrisonPercent, region.equipment, region.quests);
    }

    static final class Definition {
        String id, faction = "", layout, palette = "adaptive";
        String displayName;
        SiteSignificance strategicClass;
        SettlementCategory category;
        Boolean fastTravel;
        String hierarchy = "local";
        String generationTier = "";
        String guardPreset = "";
        String urbanPlan = "";
        Occupation.Classification classification;
        String[] biomes = {}, loot = {}, equipment = {}, quests = {};
        Trader[] traders = {};
        int width = 13, weight = 10, slope = 5, radius = 24, patrolRadius = 12, garrison = 2, patrol = 0, scavengers;
        int pricePercent = 100;
        boolean capture = true, beacon = false;
        int captureVersion;
        boolean fieldwork, borderOnly;

        boolean urban() { return "URBAN_DISTRICT".equals(layout); }

        SettlementCategory category() {
            return category == null ? SettlementCategory.of(id, layout, width, classification) : category;
        }

        private Tier tier() {
            if ("town".equals(generationTier)) return Tier.TOWN;
            if ("minor".equals(generationTier)) return Tier.MINOR;
            return Tier.INSTALLATION;
        }

        boolean valid() {
            if (!MilitaryRelations.validId(id) || faction == null || !faction.isEmpty() && !MilitaryRelations.isFaction(faction)
                    || classification == null || !MilitarySiteLayout.supports(layout, palette, width) || biomes == null || loot == null
                    || "URBAN_DISTRICT".equals(layout) && !UrbanDistrict.supports(urbanPlan, width)
                    || generationTier == null || !Arrays.asList("", "town", "installation", "minor").contains(generationTier)
                    || !MilitaryRelations.validId(hierarchy) || !validPool(equipment) || !validPool(quests)
                    || guardPreset == null || !guardPreset.isEmpty() && !MilitaryRelations.validId(guardPreset)
                    || pricePercent < 25 || pricePercent > 400 || traders == null || traders.length > 8
                    || weight < 0 || weight > 1000 || slope < 0 || slope > 12 || radius < 8 || radius > 128
                    || patrolRadius < 4 || patrolRadius > radius || garrison < 0 || garrison > 24 || patrol < 0 || patrol > 16
                    || scavengers < 0 || scavengers > 4 || scavengers > 0 && classification != Occupation.Classification.ABANDONED
                    || classification == Occupation.Classification.ABANDONED && !faction.isEmpty()) return false;
            java.util.Set<String> keys = new java.util.HashSet<>();
            for (Trader trader : traders) {
                if (trader == null || !MilitaryRelations.validId(trader.key) || !keys.add(trader.key)
                        || !MilitaryRelations.validId(trader.role) || trader.x < -width / 2 || trader.x > width / 2
                        || trader.z < -width / 2 || trader.z > width / 2 || trader.x == 0 && trader.z == 0) return false;
            }
            return true;
        }
    }

    private static boolean validPool(String[] entries) {
        if (entries == null || entries.length > 128) return false;
        for (String entry : entries) if (entry == null || entry.isEmpty() || entry.length() > 160) return false;
        return true;
    }

    static final class Trader {
        String key, role = "quartermaster";
        int x, z;
        boolean neutral;
    }

    private static final class Overrides {
        RegionOverride[] regions = {};
        FixedSite[] sites = {};
    }

    private static final class RegionOverride {
        int dimension, minX, minZ, maxX, maxZ;
        boolean procedural = true;
        String faction;
        int pricePercent = 100, garrisonPercent = 100;
        String[] equipment = {}, quests = {};
        boolean valid() {
            return minX <= maxX && minZ <= maxZ && (faction == null || faction.isEmpty() || MilitaryRelations.isFaction(faction))
                    && pricePercent >= 25 && pricePercent <= 400 && garrisonPercent >= 0 && garrisonPercent <= 200
                    && validPool(equipment) && validPool(quests);
        }
    }

    private static final class FixedSite {
        int dimension, x, z, rotation;
        String site, faction;
        boolean valid() {
            return Math.abs((long)x) < 29999968 && Math.abs((long)z) < 29999968 && rotation >= 0 && rotation <= 3
                    && DEFINITIONS.containsKey(site) && (faction == null || faction.isEmpty() || MilitaryRelations.isFaction(faction));
        }
    }
}
