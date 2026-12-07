package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.registry.GameRegistry;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.block.Block;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderGenerate;
import net.minecraftforge.common.BiomeDictionary;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Random;

final class NoMansLand {
    private static final long SALT = 0xA65736D0C08B7345L;
    private static final int LEGACY_UNSET = 0xff, EXTENDED_UNSET = 0xffff;
    private static BiomeGenBase biome, cinder;
    private static Block blackstone, basalt, magma;
    private static final Map<World, Map<Long, Long>> RECENT = new WeakHashMap<>();
    private static Method readExtended, writeExtended;

    private NoMansLand() {}

    static void register() {
        if (MilitaryConfig.borderBiome && biome == null) biome = biome(MilitaryConfig.borderBiomeId, "No Man's Land", 0x7E7566);
        if (MilitaryConfig.cinderBiome && cinder == null) cinder = biome(MilitaryConfig.cinderBiomeId, "Cinder Marches", 0x41383A);
        if (BiomeGenBase.getBiomeGenArray().length <= LEGACY_UNSET + 1) return;
        // EndlessIDs replaces Chunk's byte biome storage with a short array.
        try {
            Method reader = Chunk.class.getMethod("getBiomeShortArray");
            Method writer = Chunk.class.getMethod("setBiomeShortArray", short[].class);
            if (reader.getReturnType() == short[].class && writer.getReturnType() == void.class) {
                readExtended = reader;
                writeExtended = writer;
            }
        } catch (NoSuchMethodException ignored) {
            // Other registry extensions may use a different storage format.
        }
        if (readExtended == null) FMLLog.warning("[GVC military] Extended biome storage is unsupported. Physical regional biomes are disabled.");
    }

    private static BiomeGenBase biome(int id, String name, int color) {
        BiomeGenBase[] registry = BiomeGenBase.getBiomeGenArray();
        boolean extended = registry.length > LEGACY_UNSET + 1;
        int limit = Math.min(registry.length, extended ? EXTENDED_UNSET : LEGACY_UNSET);
        if (id < 0 || id >= limit || registry[id] != null) {
            FMLLog.warning("[GVC military] Cannot register %s in occupied or unavailable biome slot %d.", name, id);
            return null;
        }
        BiomeGenBase result = new FrontierBiome(id, name, color);
        BiomeDictionary.registerBiomeType(result, BiomeDictionary.Type.WASTELAND);
        return result;
    }

    private static void resolveMaterials() {
        if (blackstone != null) return;
        blackstone = optionalStone("blackstone", Blocks.obsidian);
        basalt = optionalStone("basalt", Blocks.stone);
        magma = optionalStone("magma", Blocks.netherrack);
    }

    static boolean regionalStone(Block block) {
        return block == blackstone || block == basalt || block == magma;
    }

    private static Block optionalStone(String name, Block fallback) {
        Block found = GameRegistry.findBlock("etfuturum", name);
        return found == null ? fallback : found;
    }

    static boolean hostileEdge(World world, MilitaryRegions regions, int x, int z, int width) {
        long here = regions.key(world, x, z);
        String first = regions.original(world, here).civilization;
        return enemyAcross(world, regions, first, here, x + width, z) || enemyAcross(world, regions, first, here, x - width, z)
                || enemyAcross(world, regions, first, here, x, z + width) || enemyAcross(world, regions, first, here, x, z - width);
    }

    private static boolean enemyAcross(World world, MilitaryRegions regions, String first, long here, int x, int z) {
        long there = regions.key(world, x, z);
        return there != here && MilitaryRelations.atWar(first, regions.original(world, there).civilization);
    }

    static boolean contestedAt(World world, int x, int z) {
        return biome != null && MilitarySites.loadedChunk(world, x >> 4, z >> 4) != null
                && world.getBiomeGenForCoords(x, z) == biome;
    }

    static String opposingSide(World world, MilitaryRegions regions, int x, int z, String first) {
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        for (int offset : new int[]{width, -width}) {
            String alongX = regions.original(world, regions.key(world, x + offset, z)).civilization;
            if (MilitaryRelations.atWar(first, alongX)) return alongX;
            String alongZ = regions.original(world, regions.key(world, x, z + offset)).civilization;
            if (MilitaryRelations.atWar(first, alongZ)) return alongZ;
        }
        return "";
    }

    static void addFrontierOpponents(World world, MilitaryRegions regions, int x, int z,
                                     String first, String defeated, java.util.Set<String> opponents) {
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        for (int offset : new int[]{width, -width}) {
            addFrontierOpponent(first, defeated, regions.original(world, regions.key(world, x + offset, z)).civilization, opponents);
            addFrontierOpponent(first, defeated, regions.original(world, regions.key(world, x, z + offset)).civilization, opponents);
        }
    }

    private static void addFrontierOpponent(String first, String defeated, String other, java.util.Set<String> opponents) {
        if (!MilitaryRelations.atWar(first, other)) return;
        if (defeated.equals(first)) opponents.add(other);
        if (defeated.equals(other)) opponents.add(first);
    }

    static boolean frontierAt(World world, int x, int z) {
        if ((biome == null && cinder == null) || MilitarySites.loadedChunk(world, x >> 4, z >> 4) == null) return false;
        BiomeGenBase actual = world.getBiomeGenForCoords(x, z);
        return actual == biome || actual == cinder;
    }

    static void generate(World world, IChunkProvider generator, Chunk chunk, MilitaryRegions regions) {
        if (world.provider.dimensionId != 0) return;
        boolean frontierEnabled = MilitaryConfig.borderBiome && MilitarySites.registeredBiome(biome);
        boolean cinderEnabled = MilitaryConfig.cinderBiome && MilitarySites.registeredBiome(cinder);
        if (!frontierEnabled && !cinderEnabled) return;
        boolean ordinaryTerrain = generator != null && generator.getClass() == ChunkProviderGenerate.class
                && world.provider.getClass() == WorldProviderSurface.class;
        if (!ordinaryTerrain && !MilitaryConfig.customBorderProviders) return;
        int cx = chunk.xPosition, cz = chunk.zPosition;
        if (ordinaryTerrain) finishNeighbors(world, cx, cz);
        int startX = cx * 16, startZ = cz * 16;
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        boolean frontierPatch = frontierEnabled && hostileEdge(world, regions, startX + 8, startZ + 8, width + 16)
                && MilitarySites.random(world, cx >> 3, cz >> 3, SALT).nextInt(100) < MilitaryConfig.borderBiomePercent;
        boolean cinderPatch = cinderEnabled && cinderNearChunk(world, regions, startX, startZ);
        if (!frontierPatch && !cinderPatch) return;
        boolean extended = BiomeGenBase.getBiomeGenArray().length > LEGACY_UNSET + 1;
        if (extended && readExtended == null) return;
        byte[] legacy = extended ? null : chunk.getBiomeArray();
        short[] shorts = extended ? (short[])extendedAccess(readExtended, chunk) : null;
        if (extended ? shorts == null || shorts.length != 256 : legacy == null || legacy.length != 256) return;
        if (extended) shorts = shorts.clone();
        else legacy = legacy.clone();
        Random wear = MilitarySites.random(world, cx, cz, ~SALT);
        boolean changed = false;
        boolean ruins = MilitaryConfig.borderWorks && wear.nextInt(100) < MilitaryConfig.borderPercent;
        int craterX = 4 + wear.nextInt(8), craterZ = 4 + wear.nextInt(8), craterRadius = 2 + wear.nextInt(4);
        resolveMaterials();
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = startX + dx, z = startZ + dz;
            if (MilitarySites.protectedStartingArea(x, z) || !MilitarySites.proceduralAt(world, x, z)) continue;
            boolean frontier = frontierPatch && hostileEdge(world, regions, x, z, width);
            boolean corrupted = !frontier && cinderPatch && cinderColumn(world, regions, x, z);
            BiomeGenBase target = frontier ? biome : corrupted ? cinder : null;
            if (target == null) continue;
            BiomeGenBase underlying = world.getWorldChunkManager().getBiomeGenAt(x, z);
            if (!MilitarySites.registeredBiome(underlying)
                    || BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.WATER)
                    || BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.RIVER)) continue;
            int index = dz * 16 + dx;
            int stored = extended ? shorts[index] & EXTENDED_UNSET : legacy[index] & LEGACY_UNSET;
            if (stored != underlying.biomeID) continue;
            if (extended) shorts[index] = (short)target.biomeID;
            else legacy[index] = (byte)target.biomeID;
            changed = true;
            if (ordinaryTerrain) {
                int radius = (dx - craterX) * (dx - craterX) + (dz - craterZ) * (dz - craterZ);
                int depth = radius >= craterRadius * craterRadius ? 0 : radius < craterRadius ? 2 : 1;
                weather(world, x, z, underlying, wear, corrupted, depth,
                        ruins && dx > 1 && dx < 14 && dz > 1 && dz < 14);
            }
        }
        if (!changed) return;
        if (extended) {
            Method writer = writeExtended;
            if (writer == null) return;
            extendedAccess(writer, chunk, shorts);
        } else chunk.setBiomeArray(legacy);
        chunk.setChunkModified();
        if (ordinaryTerrain) RECENT.computeIfAbsent(world, key -> new HashMap<>())
                .put(ChunkCoordIntPair.chunkXZ2Int(cx, cz), world.getTotalWorldTime());
    }

    private static boolean cinderNearChunk(World world, MilitaryRegions regions, int x, int z) {
        return cinderRegion(world, regions, x, z) || cinderRegion(world, regions, x + 15, z)
                || cinderRegion(world, regions, x, z + 15) || cinderRegion(world, regions, x + 15, z + 15);
    }

    private static boolean cinderRegion(World world, MilitaryRegions regions, int x, int z) {
        return MilitaryRelations.CINDER.equals(regions.original(world, regions.key(world, x, z)).civilization);
    }

    private static boolean cinderColumn(World world, MilitaryRegions regions, int x, int z) {
        if (!cinderRegion(world, regions, x, z)) return false;
        int cover = MilitaryConfig.cinderBiomePercent;
        if (hostileEdge(world, regions, x, z, 24)) cover = cover * 2 / 3;
        return MilitarySites.random(world, x >> 2, z >> 2, SALT ^ 0x42F89L).nextInt(100) < cover;
    }

    private static void finishNeighbors(World world, int cx, int cz) {
        Map<Long, Long> recent = RECENT.get(world);
        if (recent == null) return;
        long now = world.getTotalWorldTime();
        recent.values().removeIf(tick -> now - tick > 1200);
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            long key = ChunkCoordIntPair.chunkXZ2Int(x, z);
            if (!recent.containsKey(key) || !MilitarySites.populated(world, (x - 1) * 16, (z - 1) * 16,
                    (x + 1) * 16 + 15, (z + 1) * 16 + 15)) continue;
            recent.remove(key);
            finishVegetation(world, x, z);
        }
    }

    private static void finishVegetation(World world, int cx, int cz) {
        int x0 = cx * 16, z0 = cz * 16;
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        int ceiling = Math.min(world.getActualHeight() - 1, chunk.getTopFilledSegment() + 15);
        List<Occupation> sites = WorldSavedData_Flag.get(world).near(x0 + 8, z0 + 8, 64);
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            BiomeGenBase actual = world.getBiomeGenForCoords(x, z);
            if (actual != biome && actual != cinder) continue;
            boolean developed = false;
            for (Occupation site : sites) {
                if (Math.abs(x - site.flagPos[0]) <= site.footprint + 7 && Math.abs(z - site.flagPos[2]) <= site.footprint + 7) {
                    developed = true;
                    break;
                }
            }
            if (!developed) {
                int ground = MilitarySiteLayout.surfaceTop(world, x, z);
                int top = Math.min(ceiling, ground + 64);
                // The height map skips vines and other transparent plants above cleared canopies.
                while (top > ground && chunk.getBlock(x & 15, top, z & 15) == Blocks.air) top--;
                thinVegetation(world, x, z, actual == cinder, top);
            }
        }
    }

    private static Object extendedAccess(Method method, Chunk chunk, Object... arguments) {
        try {
            return method.invoke(chunk, arguments);
        } catch (ReflectiveOperationException failure) {
            readExtended = null;
            writeExtended = null;
            FMLLog.warning("[GVC military] Extended biome access failed. Disabling physical No Man's Land: %s", failure);
            return null;
        }
    }

    private static void weather(World world, int x, int z, BiomeGenBase underlying, Random random, boolean corrupted,
                                int depth, boolean ruins) {
        int top = thinVegetation(world, x, z, corrupted);
        if (top < 4 || top >= world.getActualHeight() - 4) return;
        Block surface = world.getBlock(x, top, z);
        if (!MilitarySiteLayout.natural(surface, underlying)) return;
        boolean dry = MilitarySites.classify(underlying).equals("desert") || surface == Blocks.sand || surface == Blocks.hardened_clay;
        boolean cold = underlying.getFloatTemperature(x, top, z) < .2F;
        if (depth > 0) {
            int lowest = top - depth;
            for (int dy = top; dy > lowest; dy--) {
                if (!MilitarySiteLayout.natural(world.getBlock(x, dy, z), underlying)
                        || world.getBlock(x, dy - 1, z).getMaterial().isLiquid()
                        || world.isAirBlock(x, dy - 1, z)) break;
                world.setBlock(x, dy, z, Blocks.air, 0, 2);
                top--;
            }
        }
        int roll = random.nextInt(4) == 0 ? random.nextInt(100)
                : MilitarySites.random(world, x >> 2, z >> 2, SALT ^ 0xC45A0L).nextInt(100);
        Block replacement = corrupted
                ? roll < 6 ? blackstone : roll < 21 ? basalt : roll < 40 ? Blocks.netherrack
                : roll < 65 ? MilitaryMaterials.BATTLE_RUBBLE : roll < 88 ? Blocks.dirt
                : roll < 90 && !cold ? magma : surface
                : dry ? roll < 28 ? Blocks.gravel : roll < 46 ? Blocks.sandstone : surface
                : roll < 38 ? Blocks.dirt : roll < 63 ? Blocks.gravel
                : roll < 82 ? MilitaryMaterials.BATTLE_RUBBLE : cold ? Blocks.snow : surface;
        if (replacement != surface || replacement == Blocks.dirt && roll < 45) {
            world.setBlock(x, top, z, replacement, replacement == Blocks.dirt && roll < 45 ? 1 : 0, 2);
        }
        if (!world.isAirBlock(x, top + 1, z)) return;
        if (ruins && (x & 15) > 2 && z % 7 == 0 && roll < 35) {
            world.setBlock(x, top + 1, z, corrupted ? blackstone : dry ? Blocks.sandstone : MilitaryMaterials.BATTLE_RUBBLE, 0, 2);
        } else if (corrupted && roll == 91) {
            world.setBlock(x, top + 1, z, Blocks.brown_mushroom, 0, 2);
        }
    }

    private static int thinVegetation(World world, int x, int z, boolean corrupted) {
        return thinVegetation(world, x, z, corrupted, MilitarySiteLayout.surfaceTop(world, x, z));
    }

    private static int thinVegetation(World world, int x, int z, boolean corrupted, int top) {
        int remove = corrupted ? MilitaryConfig.cinderVegetation : MilitaryConfig.frontierVegetation;
        Random choice = MilitarySites.random(world, x, z, SALT ^ 0x7906D2L);
        if (choice.nextInt(100) >= remove) return top;
        int ground = top;
        while (ground > 2 && MilitarySiteLayout.vegetation(world, x, ground, z)) ground--;
        if (top - ground > 64) return top;
        boolean stump = top > ground && world.getBlock(x, ground + 1, z).isWood(world, x, ground + 1, z)
                && choice.nextInt(4) == 0;
        for (int y = top; y > ground; y--) {
            if (stump && y == ground + 1) continue;
            if (!world.isAirBlock(x, y, z)) world.setBlock(x, y, z, Blocks.air, 0, 2);
        }
        return stump ? ground + 1 : ground;
    }

    private static final class FrontierBiome extends BiomeGenBase {
        FrontierBiome(int id, String name, int color) {
            super(id);
            setBiomeName(name);
            this.color = color;
            spawnableMonsterList = copyPlainsSpawns(EnumCreatureType.monster);
            spawnableCreatureList = copyPlainsSpawns(EnumCreatureType.creature);
            spawnableWaterCreatureList = copyPlainsSpawns(EnumCreatureType.waterCreature);
            spawnableCaveCreatureList = copyPlainsSpawns(EnumCreatureType.ambient);
        }

        private static List<SpawnListEntry> copyPlainsSpawns(EnumCreatureType type) {
            List<SpawnListEntry> spawns = new ArrayList<>();
            List<?> source = plains.getSpawnableList(type);
            if (source != null) for (Object entry : source) {
                if (entry instanceof SpawnListEntry) {
                    SpawnListEntry spawn = (SpawnListEntry)entry;
                    spawns.add(new SpawnListEntry(spawn.entityClass, spawn.itemWeight, spawn.minGroupCount, spawn.maxGroupCount));
                }
            }
            return spawns;
        }
    }
}
