package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import net.minecraft.block.Block;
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
import java.util.Random;

final class NoMansLand {
    private static final long SALT = 0xA65736D0C08B7345L;
    private static final int LEGACY_UNSET = 0xff, EXTENDED_UNSET = 0xffff;
    private static BiomeGenBase biome;
    private static Method readExtended, writeExtended;

    private NoMansLand() {}

    static void register() {
        if (!MilitaryConfig.borderBiome || biome != null) return;
        int id = MilitaryConfig.borderBiomeId;
        BiomeGenBase[] registry = BiomeGenBase.getBiomeGenArray();
        boolean extended = registry.length > LEGACY_UNSET + 1;
        int limit = Math.min(registry.length, extended ? EXTENDED_UNSET : LEGACY_UNSET);
        if (id < 0 || id >= limit || registry[id] != null) {
            FMLLog.warning("[GVC military] No Man's Land biome slot %d occupied or unavailable (valid IDs 0–%d). Territorial borders remain active.", id, limit - 1);
            return;
        }
        biome = new FrontierBiome(id);
        BiomeDictionary.registerBiomeType(biome, BiomeDictionary.Type.WASTELAND);
        if (extended) {
            // EndlessIDs exposes the extended storage on Chunk and rejects its byte accessors.
            // If an extension has a different format, leave its chunks untouched.
            try {
                Method reader = Chunk.class.getMethod("getBiomeShortArray");
                Method writer = Chunk.class.getMethod("setBiomeShortArray", short[].class);
                if (reader.getReturnType() == short[].class && writer.getReturnType() == void.class) {
                    readExtended = reader;
                    writeExtended = writer;
                }
            } catch (NoSuchMethodException ignored) {
                // No supported extended storage API.
            }
            if (readExtended == null) FMLLog.warning("[GVC military] Unrecognized extended biome storage. Physical No Man's Land is disabled.");
        }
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

    static void generate(World world, IChunkProvider generator, Chunk chunk, MilitaryRegions regions) {
        if (!MilitarySites.registeredBiome(biome) || !MilitaryConfig.borderBiome
                || world.provider.dimensionId != 0 || MilitaryConfig.borderBiomePercent == 0) return;
        boolean ordinaryTerrain = generator != null && generator.getClass() == ChunkProviderGenerate.class
                && world.provider.getClass() == WorldProviderSurface.class;
        if (!ordinaryTerrain && !MilitaryConfig.customBorderProviders) return;
        int cx = chunk.xPosition, cz = chunk.zPosition;
        int startX = cx * 16, startZ = cz * 16;
        if (MilitarySites.random(world, cx >> 3, cz >> 3, SALT).nextInt(100) >= MilitaryConfig.borderBiomePercent) return;
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        if (!hostileEdge(world, regions, startX + 8, startZ + 8, width + 16)) return;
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
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = startX + dx, z = startZ + dz;
            if (MilitarySites.protectedStartingArea(x, z) || !MilitarySites.proceduralAt(world, x, z)
                    || !hostileEdge(world, regions, x, z, width)) continue;
            BiomeGenBase underlying = world.getWorldChunkManager().getBiomeGenAt(x, z);
            if (!MilitarySites.registeredBiome(underlying)) continue;
            if (BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.WATER)
                    || BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.RIVER)) continue;
            int index = dz * 16 + dx;
            int stored = extended ? shorts[index] & EXTENDED_UNSET : legacy[index] & LEGACY_UNSET;
            // Preserve a column whose stored biome disagrees with the generator's climate source.
            if (stored != underlying.biomeID) continue;
            if (extended) shorts[index] = (short)biome.biomeID;
            else legacy[index] = (byte)biome.biomeID;
            changed = true;
            if (ordinaryTerrain) weather(world, x, z, underlying, wear, ruins && dx > 1 && dx < 14 && dz > 1 && dz < 14);
        }
        if (!changed) return;
        if (extended) extendedAccess(writeExtended, chunk, shorts);
        else chunk.setBiomeArray(legacy);
        chunk.setChunkModified();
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

    private static void weather(World world, int x, int z, BiomeGenBase underlying, Random random, boolean ruins) {
        int top = MilitarySiteLayout.surfaceTop(world, x, z);
        if (top < 2 || top > 252) return;
        Block surface = world.getBlock(x, top, z);
        if (surface == Blocks.snow_layer || surface == Blocks.tallgrass || surface == Blocks.deadbush) {
            if (random.nextBoolean()) world.setBlock(x, top, z, Blocks.air, 0, 2);
            return;
        }
        if (!MilitarySiteLayout.natural(surface, underlying)) return;
        boolean dry = surface == Blocks.sand || surface == Blocks.hardened_clay || surface == Blocks.stained_hardened_clay;
        if (!dry && surface == Blocks.grass && random.nextInt(3) == 0) world.setBlock(x, top, z, Blocks.dirt, 1, 2);
        if (ruins && z % 5 == 0 && random.nextInt(3) == 0 && world.isAirBlock(x, top + 1, z)) {
            world.setBlock(x, top + 1, z, dry ? Blocks.sandstone : MilitaryMaterials.BATTLE_RUBBLE, 0, 2);
        }
    }

    private static final class FrontierBiome extends BiomeGenBase {
        FrontierBiome(int id) {
            super(id);
            setBiomeName("No Man's Land");
            color = 0x7E7566;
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
