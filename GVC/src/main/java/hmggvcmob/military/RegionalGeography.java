package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.ChunkProviderGenerate;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.FlatGeneratorInfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import static hmggvcmob.military.DistrictPlan.*;

/** Read-only density survey. Neither this pass nor routing requests a chunk from the world. */
final class RegionalGeography {
    private static final Map<World, RegionalGeography> WORLDS = new WeakHashMap<>();
    private final Map<Long, int[]> tiles = new LinkedHashMap<Long, int[]>(256, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, int[]> eldest) { return size() > 4096; }
    };
    private final Block[] density = new Block[65536];

    static RegionalGeography of(World world) { return WORLDS.computeIfAbsent(world, ignored -> new RegionalGeography()); }
    static void clear() { WORLDS.clear(); }

    int column(World world, int x, int z) {
        long tile = key(x >> 4, z >> 4);
        int[] surface = tiles.computeIfAbsent(tile, id -> sample(world, cx(id), cz(id)));
        return surface[(z & 15) / 4 * 4 + (x & 15) / 4];
    }

    private int[] sample(World world, int cx, int cz) {
        int[] surface = new int[16];
        Object provider = world.getChunkProvider();
        if (provider instanceof ChunkProviderServer) provider = ((ChunkProviderServer) provider).currentChunkProvider;
        if (provider != null && provider.getClass() == ChunkProviderGenerate.class) {
            ((ChunkProviderGenerate) provider).func_147424_a(cx, cz, density);
            for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                int index = ((4 * x + 2) * 16 + 4 * z + 2) * 256;
                int y = 255;
                while (y > 1 && density[index + y] == null) y--;
                int top = y;
                while (y > 1 && density[index + y] == Blocks.water) y--;
                surface[z * 4 + x] = y | (top - y) << 8;
            }
        } else if (provider instanceof net.minecraft.world.gen.ChunkProviderFlat) {
            FlatGeneratorInfo flat = FlatGeneratorInfo.createFlatGeneratorFromString(world.getWorldInfo().getGeneratorOptions());
            int ground = 0, top = 0;
            for (Object entry : flat.getFlatLayers()) {
                net.minecraft.world.gen.FlatLayerInfo layer = (net.minecraft.world.gen.FlatLayerInfo) entry;
                top += layer.getLayerCount();
                if (layer.func_151536_b().getMaterial().isSolid()) ground = top;
            }
            java.util.Arrays.fill(surface, Math.max(1, ground - 1) | (top - ground) << 8);
        } else {
            for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                int wx = cx * 16 + x * 4 + 2, wz = cz * 16 + z * 4 + 2;
                net.minecraft.world.biome.BiomeGenBase biome = world.getWorldChunkManager().getBiomeGenAt(wx, wz);
                int ground = Math.max(42, 64 + Math.round(biome.rootHeight * 12));
                int water = Math.max(0, 62 - ground);
                surface[z * 4 + x] = ground | water << 8;
            }
        }
        return surface;
    }

    int siteCost(World world, int x, int z, int half, boolean elevated) {
        int center = column(world, x, z), low = 256, high = 0, wet = 0, variation = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int cell = column(world, x + dx * half, z + dz * half);
            low = Math.min(low, surface(cell));
            high = Math.max(high, surface(cell));
            wet += water(cell) == 0 ? 0 : 14 + 2 * water(cell);
            variation += Math.abs(surface(cell) - surface(center));
        }
        return wet + variation + 3 * (high - low) - (elevated ? Math.min(40, ground(center) - 56) : 0);
    }
}
