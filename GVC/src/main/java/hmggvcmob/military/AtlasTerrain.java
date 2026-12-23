package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.chunk.Chunk;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Small surface samples from loaded chunks, available to the chart after they unload. */
public final class AtlasTerrain extends WorldSavedData {
    private static final String ID = "gvcoAtlasTerrain";
    public static final int SUBDIVISIONS = 4;
    private long revision;
    private final Map<Long, int[]> samples = new LinkedHashMap<>();
    private final Set<Long> pending = new LinkedHashSet<>();

    public AtlasTerrain(String name) { super(name); }

    static AtlasTerrain get(World world) {
        AtlasTerrain terrain = (AtlasTerrain)world.perWorldStorage.loadData(AtlasTerrain.class, ID);
        if (terrain == null) {
            terrain = new AtlasTerrain(ID);
            world.perWorldStorage.setData(ID, terrain);
        }
        return terrain;
    }

    static void chunkLoaded(World world, Chunk chunk) {
        if (world.isRemote || world.perWorldStorage == null || chunk == null) return;
        AtlasTerrain terrain = get(world);
        int[] previous = terrain.samples.get(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition));
        if (!chunk.isTerrainPopulated || previous == null || previous.length != 5)
            terrain.enqueue(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition));
    }

    static void chunkPopulated(World world, int cx, int cz) {
        if (world.isRemote || world.perWorldStorage == null) return;
        get(world).enqueue(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
    }

    static void blockChanged(World world, int x, int z) {
        if (world.isRemote || world.perWorldStorage == null || !isSampleColumn(x, z)) return;
        get(world).enqueue(ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4));
    }

    static boolean isSampleColumn(int x, int z) {
        return (x & 7) == 4 && (z & 7) == 4;
    }

    static void chunkUnloading(World world, Chunk chunk) {
        if (world.isRemote || world.perWorldStorage == null || chunk == null) return;
        AtlasTerrain terrain = get(world);
        long key = ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition);
        if (terrain.pending.remove(key)) terrain.markDirty();
        if (chunk.isTerrainPopulated) terrain.sampleChunk(world, chunk);
    }

    void processPending(World world, int budget) {
        if (budget <= 0 || pending.isEmpty()) return;
        Iterator<Long> chunks = pending.iterator();
        int attempted = 0;
        java.util.List<Long> retry = new java.util.ArrayList<>();
        while (chunks.hasNext() && attempted < budget) {
            long key = chunks.next();
            int cx = (int)key, cz = (int)(key >> 32);
            Chunk chunk = MilitarySites.loadedChunk(world, cx, cz);
            if (chunk == null || !chunk.isTerrainPopulated) {
                chunks.remove();
                retry.add(key);
            } else {
                chunks.remove();
                markDirty();
                sampleChunk(world, chunk);
            }
            attempted++;
        }
        pending.addAll(retry);
    }

    private void enqueue(long key) {
        if (pending.add(key)) markDirty();
    }

    private void sampleChunk(World world, Chunk chunk) {
        long key = ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition);
        int cx = chunk.xPosition, cz = chunk.zPosition;
        int[] surface = new int[5];
        for (int i = 0; i < 4; i++) {
            int lx = 4 + 8 * (i & 1), lz = 4 + 8 * (i >> 1);
            int y = Math.max(0, chunk.getHeightValue(lx, lz) - 1);
            Block block = chunk.getBlock(lx, y, lz);
            surface[i] = Math.min(255, y + 1) << 24 | block.getMapColor(chunk.getBlockMetadata(lx, y, lz)).colorValue;
            if (NoMansLand.contestedAt(world, cx * 16 + lx, cz * 16 + lz)) surface[4] |= 1 << i;
        }
        if (Arrays.equals(samples.get(key), surface)) return;
        samples.put(key, surface);
        revision++;
        markDirty();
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
        pending.clear();
        NBTTagList rows = tag.getTagList("Chunks", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int[] colors = row.getIntArray("Surface");
            if (colors.length == 4 || colors.length == 5) samples.put(row.getLong("Chunk"), colors);
        }
        rows = tag.getTagList("Pending", 10);
        for (int i = 0; i < rows.tagCount(); i++) pending.add(rows.getCompoundTagAt(i).getLong("Chunk"));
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
        NBTTagList queued = new NBTTagList();
        for (long key : pending) {
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("Chunk", key);
            queued.appendTag(row);
        }
        tag.setTag("Pending", queued);
    }
}
