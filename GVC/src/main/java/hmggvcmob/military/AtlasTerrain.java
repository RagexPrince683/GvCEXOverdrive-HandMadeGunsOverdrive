package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.chunk.Chunk;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small surface samples from loaded chunks, available to the chart after they unload. */
public final class AtlasTerrain extends WorldSavedData {
    private static final String ID = "gvcoAtlasTerrain";
    private static final int LIMIT = 65536;
    public static final int SUBDIVISIONS = 6;
    private final Map<Long, int[]> samples = new LinkedHashMap<Long, int[]>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, int[]> eldest) { return size() > LIMIT; }
    };

    public AtlasTerrain(String name) { super(name); }

    static AtlasTerrain get(World world) {
        AtlasTerrain terrain = (AtlasTerrain)world.perWorldStorage.loadData(AtlasTerrain.class, ID);
        if (terrain == null) {
            terrain = new AtlasTerrain(ID);
            world.perWorldStorage.setData(ID, terrain);
        }
        return terrain;
    }

    void visit(World world, int x, int z) {
        boolean changed = false;
        for (int cx = (x >> 4) - 4; cx <= (x >> 4) + 4; cx++) for (int cz = (z >> 4) - 4; cz <= (z >> 4) + 4; cz++) {
            long key = ChunkCoordIntPair.chunkXZ2Int(cx, cz);
            if (samples.containsKey(key)) continue;
            Chunk chunk = MilitarySites.loadedChunk(world, cx, cz);
            if (chunk == null) continue;
            int[] surface = new int[4];
            for (int i = 0; i < surface.length; i++) {
                int lx = 4 + 8 * (i & 1), lz = 4 + 8 * (i >> 1);
                int y = Math.max(0, chunk.getHeightValue(lx, lz) - 1);
                Block block = chunk.getBlock(lx, y, lz);
                surface[i] = Math.min(255, y + 1) << 24 | block.getMapColor(chunk.getBlockMetadata(lx, y, lz)).colorValue;
            }
            samples.put(key, surface);
            changed = true;
        }
        if (changed) markDirty();
    }

    int sample(int x, int z) {
        int[] surface = samples.get(ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4));
        return surface == null ? 0 : surface[(x & 15) / 8 + 2 * ((z & 15) / 8)];
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        samples.clear();
        NBTTagList rows = tag.getTagList("Chunks", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int[] colors = row.getIntArray("Surface");
            if (colors.length == 4) samples.put(row.getLong("Chunk"), colors);
        }
    }

    @Override public void writeToNBT(NBTTagCompound tag) {
        NBTTagList rows = new NBTTagList();
        for (Map.Entry<Long, int[]> entry : samples.entrySet()) {
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("Chunk", entry.getKey());
            row.setIntArray("Surface", entry.getValue());
            rows.appendTag(row);
        }
        tag.setTag("Chunks", rows);
    }
}
