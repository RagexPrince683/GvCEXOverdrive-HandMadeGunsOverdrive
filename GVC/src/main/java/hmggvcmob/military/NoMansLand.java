package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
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

import java.util.Random;

final class NoMansLand {
    private static final long SALT = 0xA65736D0C08B7345L;
    private static BiomeGenBase biome;

    private NoMansLand() {}

    static void register() {
        if (!MilitaryConfig.borderBiome) return;
        int id = MilitaryConfig.borderBiomeId;
        if (id >= BiomeGenBase.getBiomeGenArray().length || BiomeGenBase.getBiomeGenArray()[id] != null) {
            FMLLog.warning("[GVC military] No Man's Land biome slot %d occupied or unavailable. Territorial borders remain active.", id);
            return;
        }
        biome = new FrontierBiome(id);
        BiomeDictionary.registerBiomeType(biome, BiomeDictionary.Type.WASTELAND);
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

    static boolean mapped(World world, MilitaryRegions regions, int x, int z) {
        if (!validBiome() || world.provider.dimensionId != 0 || MilitarySites.protectedStartingArea(world, x, z)
                || !MilitarySites.proceduralAt(world, x, z)) return false;
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        if (MilitarySites.random(world, x >> 7, z >> 7, SALT).nextInt(100) >= MilitaryConfig.borderBiomePercent) return false;
        return hostileEdge(world, regions, x, z, width);
    }

    private static boolean validBiome() {
        return biome != null && BiomeGenBase.getBiomeGenArray()[biome.biomeID] == biome;
    }

    static void generate(World world, IChunkProvider generator, int cx, int cz, MilitaryRegions regions) {
        if (!validBiome() || world.provider.dimensionId != 0 || MilitaryConfig.borderBiomePercent == 0) return;
        if (!MilitaryConfig.customBorderProviders && (generator.getClass() != ChunkProviderGenerate.class
                || world.provider.getClass() != WorldProviderSurface.class)) return;
        int startX = cx * 16, startZ = cz * 16;
        int width = Math.min(regions.width() / 6, MilitaryConfig.borderBiomeWidth);
        if (!hostileEdge(world, regions, startX + 8, startZ + 8, width + 16)) return;
        if (!world.getChunkProvider().chunkExists(cx, cz)) return;
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        byte[] ids = chunk.getBiomeArray();
        if (ids == null || ids.length != 256) return;
        Random wear = MilitarySites.random(world, cx, cz, ~SALT);
        boolean changed = false;
        boolean ruins = MilitaryConfig.borderWorks && wear.nextInt(100) < MilitaryConfig.borderPercent
                && WorldSavedData_Flag.get(world).near(startX + 8, startZ + 8, 48).isEmpty();
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int x = startX + dx, z = startZ + dz;
            if (!mapped(world, regions, x, z)) continue;
            BiomeGenBase underlying = world.getWorldChunkManager().getBiomeGenAt(x, z);
            if (BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.WATER)
                    || BiomeDictionary.isBiomeOfType(underlying, BiomeDictionary.Type.RIVER)) continue;
            int index = dz * 16 + dx;
            // Refuse to touch an array whose encoding differs from the base provider for this column.
            if ((ids[index] & 255) != underlying.biomeID) continue;
            ids[index] = (byte)biome.biomeID;
            changed = true;
            weather(world, x, z, underlying, wear, ruins && dx > 1 && dx < 14 && dz > 1 && dz < 14);
        }
        if (changed) chunk.setChunkModified();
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
            for (EnumCreatureType type : EnumCreatureType.values()) {
                getSpawnableList(type).clear();
                getSpawnableList(type).addAll(plains.getSpawnableList(type));
            }
        }
    }
}
