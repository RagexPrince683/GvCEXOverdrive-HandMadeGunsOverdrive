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
    public static final int SUBDIVISIONS = 4;
    private static final int RADIUS = 8, VISIT_BUDGET = 32;
    private long revision;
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
        int remaining = VISIT_BUDGET;
        int centerX = x >> 4, centerZ = z >> 4;
        for (int ring = 0; ring <= RADIUS && remaining > 0; ring++) {
            for (int dx = -ring; dx <= ring && remaining > 0; dx++) {
                for (int dz = -ring; dz <= ring && remaining > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == ring && sampleChunk(world, centerX + dx, centerZ + dz)) remaining--;
                }
            }
        }
        if (remaining != VISIT_BUDGET) {
            revision++;
            markDirty();
        }
    }

    private boolean sampleChunk(World world, int cx, int cz) {
        long key = ChunkCoordIntPair.chunkXZ2Int(cx, cz);
        int[] previous = samples.get(key);
        if (previous != null && previous.length == 5) return false;
        Chunk chunk = MilitarySites.loadedChunk(world, cx, cz);
        if (chunk == null || !chunk.isTerrainPopulated) return false;
        int[] surface = new int[5];
        for (int i = 0; i < 4; i++) {
            int lx = 4 + 8 * (i & 1), lz = 4 + 8 * (i >> 1);
            int y = Math.max(0, chunk.getHeightValue(lx, lz) - 1);
            Block block = chunk.getBlock(lx, y, lz);
            surface[i] = Math.min(255, y + 1) << 24 | block.getMapColor(chunk.getBlockMetadata(lx, y, lz)).colorValue;
            if (NoMansLand.contestedAt(world, cx * 16 + lx, cz * 16 + lz)) surface[4] |= 1 << i;
        }
        samples.put(key, surface);
        return true;
    }

    long revision() { return revision; }

    int sample(int x, int z) {
        int[] surface = samples.get(ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4));
        return surface == null ? 0 : surface[index(x, z)];
    }

    boolean noMansLand(int x, int z) {
        int[] surface = samples.get(ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4));
        return surface != null && surface.length == 5 && (surface[4] & (1 << index(x, z))) != 0;
    }

    private static int index(int x, int z) { return (x & 15) / 8 + 2 * ((z & 15) / 8); }

    @Override public void readFromNBT(NBTTagCompound tag) {
        samples.clear();
        NBTTagList rows = tag.getTagList("Chunks", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int[] colors = row.getIntArray("Surface");
            if (colors.length == 4 || colors.length == 5) samples.put(row.getLong("Chunk"), colors);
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
