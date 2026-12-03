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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class MilitarySites implements IWorldGenerator {
    private static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, List<Definition>> POOLS = new LinkedHashMap<>();
    private static final Map<Integer, Map<Long, List<FixedSite>>> FIXED = new LinkedHashMap<>();
    private static Overrides overrides = new Overrides();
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
            for (int cx = (fixed.x - half - DECORATION_MARGIN) >> 4; cx <= (fixed.x + half) >> 4; cx++) {
                for (int cz = (fixed.z - half - DECORATION_MARGIN) >> 4; cz <= (fixed.z + half) >> 4; cz++) {
                    chunks.computeIfAbsent(ChunkCoordIntPair.chunkXZ2Int(cx, cz), chunk -> new ArrayList<>()).add(fixed);
                }
            }
        }
        FMLLog.info("[GVC military] Loaded %d regional site definitions, %d authored regions and %d fixed sites",
                DEFINITIONS.size(), overrides.regions.length, overrides.sites.length);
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
        if (world.isRemote || isShowcase(world)) return;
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
                place(world, fixed.x, fixed.z, fixed.rotation, site, fixed.faction == null ? site.faction : fixed.faction);
            }
        }
        if (!regional || !MilitaryConfig.regionalSites) return;
        MilitaryRoads.chunkReady(world, chunkX, chunkZ);
        generateRegional(world, chunkX, chunkZ);
    }

    private static void generateRegional(World world, int chunkX, int chunkZ) {
        int grid = MilitaryConfig.siteSpacing;
        int retryRange = (MilitarySiteLayout.MAX_WIDTH / 2 + DECORATION_MARGIN + 8) >> 4;
        int x1 = Math.floorDiv(chunkX - retryRange + 1, grid), x2 = Math.floorDiv(chunkX + retryRange - 1, grid);
        int z1 = Math.floorDiv(chunkZ - retryRange + 1, grid), z2 = Math.floorDiv(chunkZ + retryRange - 1, grid);
        for (int cellX = x1; cellX <= x2; cellX++) for (int cellZ = z1; cellZ <= z2; cellZ++) {
            generateCell(world, chunkX, chunkZ, grid, cellX, cellZ, retryRange);
        }
    }

    private static void generateCell(World world, int chunkX, int chunkZ, int grid, int cellX, int cellZ, int retryRange) {
        Random random = random(world, cellX, cellZ, SITE_SALT);
        if (random.nextInt(100) >= MilitaryConfig.siteDensity) return;
        int centerChunkX = cellX * grid + 1 + random.nextInt(grid - 2);
        int centerChunkZ = cellZ * grid + 1 + random.nextInt(grid - 2);
        if (Math.abs(centerChunkX - chunkX) > retryRange || Math.abs(centerChunkZ - chunkZ) > retryRange) return;
        int x = centerChunkX * 16 + 8, z = centerChunkZ * 16 + 8;
        MilitaryRegions regions = MilitaryRegions.get(world);
        if (regions.siteSurveyed(x, z)) return;
        Candidate candidate = selectCandidate(world, regions, x, z, random);
        if (candidate == null) return;
        int half = candidate.site.width / 2;
        if (!withinFootprint(chunkX, chunkZ, x, z, half) || !footprintReady(world, x, z, half)
                || !regions.beginSite(x, z) || losesSpacing(world, regions, cellX, cellZ, candidate)) return;
        place(world, x, z, candidate.rotation, candidate.site, candidate.faction,
                candidate.site.layout.startsWith("TUNNEL_") || candidate.site.width > 47);
    }

    private static Candidate selectCandidate(World world, MilitaryRegions regions, int x, int z, Random random) {
        RegionOverride authored = regionOverride(world, x, z);
        if (authored != null && !authored.procedural) return null;
        String biome = biome(world, x, z);
        long key = regions.key(world, x, z);
        MilitaryRegions.Region region = regions.original(world, key);
        String faction = authored != null && authored.faction != null ? authored.faction : region.civilization;
        if (MilitaryConfig.abandonedSites && random.nextInt(100) < 11 && authored == null
                && !MilitaryRelations.permanentlyHostile(faction)) faction = "";
        if (faction.isEmpty() && !MilitaryConfig.abandonedSites) return null;
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (authored == null && profile != null && MilitaryRelations.permanentlyHostile(faction)
                && protectedStartingArea(x, z)) return null;
        int depth = regions.width() / 4;
        if (NoMansLand.hostileEdge(world, regions, x, z, Math.min(72, regions.width() / 8))) depth = 0;
        Definition site = chooseSite(faction, biome, random, depth * 100 / regions.width());
        if (site == null && !region.neighbour.equals(faction) && authored == null && !faction.isEmpty()
                && !MilitaryRelations.permanentlyHostile(faction) && !MilitaryRelations.permanentlyHostile(region.neighbour)) {
            faction = region.neighbour;
            site = chooseSite(faction, biome, random, depth * 100 / regions.width());
        }
        return site == null ? null : new Candidate(x, z, random.nextInt(4), site, faction);
    }

    private static boolean losesSpacing(World world, MilitaryRegions regions, int cellX, int cellZ, Candidate site) {
        int maxSpacing = site.site.width / 2 + MilitarySiteLayout.MAX_WIDTH / 2 + SITE_GAP;
        for (FixedSite fixed : overrides.sites) {
            if (fixed.dimension == world.provider.dimensionId && withinSpacing(site, fixed.x, fixed.z, DEFINITIONS.get(fixed.site))) return true;
        }
        int grid = MilitaryConfig.siteSpacing;
        // A candidate can only touch an adjacent cell at the minimum configured spacing.
        // Give the earlier cell first claim even when its terrain has not yet been explored.
        for (int dx = -1; dx <= 0; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz >= 0) continue;
            int cx = cellX + dx, cz = cellZ + dz;
            Random random = random(world, cx, cz, SITE_SALT);
            if (random.nextInt(100) >= MilitaryConfig.siteDensity) continue;
            int x = (cx * grid + 1 + random.nextInt(grid - 2)) * 16 + 8;
            int z = (cz * grid + 1 + random.nextInt(grid - 2)) * 16 + 8;
            if (Math.abs(x - site.x) > maxSpacing || Math.abs(z - site.z) > maxSpacing) continue;
            Candidate other = selectCandidate(world, regions, x, z, random);
            if (other != null && withinSpacing(site, x, z, other.site)) return true;
        }
        return false;
    }

    private static boolean withinSpacing(Candidate site, int x, int z, Definition other) {
        int spacing = site.site.width / 2 + Math.max(7, other.width / 2) + SITE_GAP;
        return Math.abs(x - site.x) <= spacing && Math.abs(z - site.z) <= spacing;
    }

    private static final class Candidate {
        final int x, z, rotation;
        final Definition site;
        final String faction;

        Candidate(int x, int z, int rotation, Definition site, String faction) {
            this.x = x;
            this.z = z;
            this.rotation = rotation;
            this.site = site;
            this.faction = faction;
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
        if (!preview) return place(world, x, z, turn, site, site.faction, false, true) != null;
        if (!populated(world, x - half, z - half, x + half, z + half)
                || overlaps(world, x, z, half, 1)) return false;
        MilitarySiteLayout plan = MilitarySiteLayout.survey(world, site, x, z, turn, biome(world, x, z), true);
        if (plan == null) return false;
        plan.build(null, random(world, x, z, SITE_SALT ^ REGION_SALT));
        return true;
    }

    private static boolean withinFootprint(int chunkX, int chunkZ, int x, int z, int half) {
        return chunkX >= ((x - half - DECORATION_MARGIN) >> 4) && chunkX <= ((x + half) >> 4)
                && chunkZ >= ((z - half - DECORATION_MARGIN) >> 4) && chunkZ <= ((z + half) >> 4);
    }

    private static boolean footprintReady(World world, int x, int z, int half) {
        return populated(world, x - half - DECORATION_MARGIN, z - half - DECORATION_MARGIN, x + half, z + half);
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

    static boolean eligible(String faction, String biome) {
        if (!MilitaryRelations.available(faction)) return false;
        List<Definition> candidates = POOLS.get(faction);
        if (candidates == null) return false;
        for (Definition site : candidates) if (matches(site, biome, faction)) return true;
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

    private static int siteWeight(Definition site, String biome, String faction, int depth) {
        if (!matches(site, biome, faction)) return 0;
        if ("command".equals(site.hierarchy)) return depth < 12 ? 0 : site.weight * (depth >= 24 ? 6 : 2);
        if (site.classification == Occupation.Classification.SETTLEMENT) return site.weight * (depth >= 22 ? 3 : 1);
        return site.weight * (depth < 12 && site.fieldwork ? 3 : 2);
    }

    private static Definition chooseSite(String faction, String biome, Random random, int depth) {
        List<Definition> options = POOLS.get(faction);
        if (options == null) return null;
        int weight = 0;
        for (Definition site : options) weight += siteWeight(site, biome, faction, depth);
        if (weight == 0) return null;
        int draw = random.nextInt(weight);
        for (Definition site : options) if ((draw -= siteWeight(site, biome, faction, depth)) < 0) return site;
        return null;
    }

    static String biome(World world, int x, int z) {
        return classify(world.getWorldChunkManager().getBiomeGenAt(x, z));
    }

    static String classify(BiomeGenBase at) {
        if (at == null) return "plains";
        if (!registeredBiome(at)) return climateFallback(at);
        if (BiomeDictionary.isBiomeOfType(at, Type.OCEAN)) return "ocean";
        if (BiomeDictionary.isBiomeOfType(at, Type.BEACH)) return "coast";
        if (BiomeDictionary.isBiomeOfType(at, Type.SNOWY)) return "snow";
        if (BiomeDictionary.isBiomeOfType(at, Type.JUNGLE)) return "jungle";
        if (BiomeDictionary.isBiomeOfType(at, Type.SAVANNA)) return "savanna";
        if (BiomeDictionary.isBiomeOfType(at, Type.MESA)) return "mesa";
        if (BiomeDictionary.isBiomeOfType(at, Type.CONIFEROUS)) return "taiga";
        if (BiomeDictionary.isBiomeOfType(at, Type.SANDY) && BiomeDictionary.isBiomeOfType(at, Type.DRY)) return "desert";
        if (BiomeDictionary.isBiomeOfType(at, Type.SWAMP)) return "swamp";
        if (BiomeDictionary.isBiomeOfType(at, Type.MOUNTAIN) || BiomeDictionary.isBiomeOfType(at, Type.HILLS)) return "hills";
        if (BiomeDictionary.isBiomeOfType(at, Type.FOREST)) return "forest";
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
        return place(world, x, z, rotation, definition, faction == null ? definition.faction : faction);
    }

    private static Occupation place(World world, int x, int z, int rotation, Definition site, String faction) {
        return place(world, x, z, rotation, site, faction, false);
    }

    private static Occupation place(World world, int x, int z, int rotation, Definition site, String faction, boolean tryOtherEntrances) {
        return place(world, x, z, rotation, site, faction, tryOtherEntrances, false);
    }

    private static Occupation place(World world, int x, int z, int rotation, Definition site, String faction,
                                    boolean tryOtherEntrances, boolean test) {
        if (site == null || !faction.isEmpty() && !MilitaryRelations.available(faction)) return null;
        if (MilitaryRelations.permanentlyHostile(faction) && site.classification == Occupation.Classification.SETTLEMENT) return null;
        int half = site.width / 2;
        if (!populated(world, x - half, z - half, x + half, z + half)) return null;
        if (overlaps(world, x, z, half, test ? 1 : SITE_GAP)) return null;
        MilitarySiteLayout layout = survey(world, x, z, rotation, site);
        for (int retry = 1; tryOtherEntrances && layout == null && retry < 4; retry++) {
            layout = survey(world, x, z, (rotation + retry) & 3, site);
        }
        return layout == null ? null : complete(layout, faction);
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
        IChunkProvider provider = world.getChunkProvider();
        if (!provider.chunkExists(cx, cz)) return null;
        Chunk chunk = provider.provideChunk(cx, cz);
        return chunk != null && chunk.isChunkLoaded && chunk.xPosition == cx && chunk.zPosition == cz ? chunk : null;
    }

    static MilitarySiteLayout survey(World world, int x, int z, int rotation, Definition site) {
        int half = site.width / 2;
        MilitarySiteLayout layout = MilitarySiteLayout.survey(world, site, x, z, rotation, biome(world, x, z));
        if (layout == null || world.villageCollectionObj != null
                && world.villageCollectionObj.findNearestVillage(x, layout.floor, z, half + 8) != null) return null;
        return layout;
    }

    static Occupation complete(MilitarySiteLayout layout, String faction) {
        World world = layout.world;
        int x = layout.x, z = layout.z;
        Definition site = layout.site;
        Occupation post = Occupation.generated(x, layout.anchorY(), z, faction, site, world.getTotalWorldTime());
        RegionOverride region = regionOverride(world, x, z);
        if (region != null) post.configureRegion(region.pricePercent, region.garrisonPercent, region.equipment, region.quests);
        layout.build(post, random(world, x, z, SITE_SALT ^ REGION_SALT));
        WorldSavedData_Flag.get(world).register(post);
        MilitaryVehicles.place(layout, post);
        MilitaryRoads.siteRegistered(world, post);
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] Generated %s (%s) at %s %s %s dim=%s rotation=%s",
                site.id, faction, x, layout.anchorY(), z, world.provider.dimensionId, layout.turn);
        return post;
    }

    static final class Definition {
        String id, faction = "", layout, palette = "adaptive";
        String hierarchy = "local";
        String guardPreset = "";
        Occupation.Classification classification;
        String[] biomes = {}, loot = {}, equipment = {}, quests = {};
        Trader[] traders = {};
        int width = 13, weight = 10, slope = 5, radius = 24, patrolRadius = 12, garrison = 2, patrol = 0, scavengers;
        int pricePercent = 100;
        boolean capture = true, beacon = false;
        boolean fieldwork, borderOnly;

        boolean valid() {
            if (!MilitaryRelations.validId(id) || faction == null || !faction.isEmpty() && !MilitaryRelations.isFaction(faction)
                    || classification == null || !MilitarySiteLayout.supports(layout, palette, width) || biomes == null || loot == null
                    || !MilitaryRelations.validId(hierarchy) || !validPool(equipment) || !validPool(quests)
                    || guardPreset == null || !guardPreset.isEmpty() && !MilitaryRelations.validId(guardPreset)
                    || pricePercent < 25 || pricePercent > 400 || traders == null || traders.length > 8
                    || weight < 0 || weight > 1000 || slope < 0 || slope > 12 || radius < 8 || radius > 128
                    || patrolRadius < 4 || patrolRadius > radius || garrison < 0 || garrison > 16 || patrol < 0 || patrol > 16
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
