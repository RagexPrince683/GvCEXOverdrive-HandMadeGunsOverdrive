package hmggvcmob.military;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;

/** CPU-only regression checks for retained Atlas terrain coverage. */
public final class AtlasTerrainRegressionTests {
    private AtlasTerrainRegressionTests() {}

    public static void main(String[] args) {
        sampleColumnsUseNegativeWorldCoordinates();
        mappedChunksSurviveSerializationBeyondFormerLimit();
    }

    private static void sampleColumnsUseNegativeWorldCoordinates() {
        check(AtlasTerrain.isSampleColumn(-12, -28), "negative sample column was not recognized");
        check(AtlasTerrain.isSampleColumn(-4, 12), "negative chunk-local sample column was not recognized");
        check(!AtlasTerrain.isSampleColumn(-11, -28), "non-sample block column was treated as a terrain sample");

        NBTTagCompound input = new NBTTagCompound(), row = new NBTTagCompound();
        NBTTagList chunks = new NBTTagList();
        int[] surface = {0x11000001, 0x22000002, 0x33000003, 0x44000004, 0};
        row.setLong("Chunk", ChunkCoordIntPair.chunkXZ2Int(-1, -2));
        row.setIntArray("Surface", surface);
        chunks.appendTag(row);
        input.setTag("Chunks", chunks);
        AtlasTerrain terrain = new AtlasTerrain("test");
        terrain.readFromNBT(input);
        check(terrain.sample(-12, -28) == surface[0], "negative world origin sampled the wrong quadrant");
        check(terrain.sample(-4, -28) == surface[1], "negative chunk edge sampled the wrong quadrant");
        check(terrain.sample(-12, -20) == surface[2], "negative Z edge sampled the wrong quadrant");
        check(terrain.sample(-4, -20) == surface[3], "negative chunk corner sampled the wrong quadrant");
    }

    private static void mappedChunksSurviveSerializationBeyondFormerLimit() {
        final int count = 65537;
        NBTTagCompound input = new NBTTagCompound(), output = new NBTTagCompound();
        NBTTagList chunks = new NBTTagList();
        for (int i = 0; i < count; i++) {
            int cx = i - count / 2, cz = (i * 37) % 2001 - 1000;
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("Chunk", ChunkCoordIntPair.chunkXZ2Int(cx, cz));
            row.setIntArray("Surface", new int[]{0xFF000000 | i, 0, 0, 0, 0});
            chunks.appendTag(row);
        }
        input.setTag("Chunks", chunks);
        long pendingKey = ChunkCoordIntPair.chunkXZ2Int(-42, 91);
        NBTTagCompound pending = new NBTTagCompound();
        pending.setLong("Chunk", pendingKey);
        NBTTagList pendingRows = new NBTTagList();
        pendingRows.appendTag(pending);
        input.setTag("Pending", pendingRows);
        AtlasTerrain terrain = new AtlasTerrain("test");
        terrain.readFromNBT(input);
        terrain.writeToNBT(output);
        NBTTagList retained = output.getTagList("Chunks", 10);
        check(retained.tagCount() == count, "mapped chunks were evicted during persistence");
        NBTTagCompound first = retained.getCompoundTagAt(0), last = retained.getCompoundTagAt(count - 1);
        check(first.getIntArray("Surface")[0] == 0xFF000000, "first mapped terrain sample changed");
        check(last.getIntArray("Surface")[0] == (0xFF000000 | count - 1), "last mapped terrain sample changed");
        NBTTagList retainedPending = output.getTagList("Pending", 10);
        check(retainedPending.tagCount() == 1 && retainedPending.getCompoundTagAt(0).getLong("Chunk") == pendingKey,
                "queued terrain updates were not persisted");
        check(terrain.sample((-count / 2) * 16 + 4, -1000 * 16 + 4) == 0xFF000000,
                "first retained negative chunk is not queryable");
        int lastX = count - 1 - count / 2;
        int lastZ = ((count - 1) * 37) % 2001 - 1000;
        check(terrain.sample(lastX * 16 + 4, lastZ * 16 + 4) == (0xFF000000 | count - 1),
                "last retained chunk is not queryable");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
