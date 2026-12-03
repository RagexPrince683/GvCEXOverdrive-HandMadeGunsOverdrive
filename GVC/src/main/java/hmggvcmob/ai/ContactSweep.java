package hmggvcmob.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Shared, short-lived discovery snapshots. Each observer resumes in stable entity-ID order. */
public final class ContactSweep {
    private static final Map<World, Regions> WORLDS = new WeakHashMap<>();
    private static final int QUERY_SHARE_TICKS = 5;
    private int lastId = Integer.MIN_VALUE, sectors, examined, rejected;
    private int completedSectors, completedChecks, completedFiltered;
    private int candidates;

    public static int[] snapshot(Entity observer, double range, int vertical) {
        return snapshot(observer, range, vertical, EntityLivingBase.class);
    }

    public static <T extends Entity> int[] snapshot(Entity observer, double range, int vertical, Class<T> type) {
        World world = observer.worldObj;
        long tick = world.getTotalWorldTime();
        int x = MathHelper.floor_double(observer.posX / 16), z = MathHelper.floor_double(observer.posZ / 16);
        int y = MathHelper.floor_double(observer.posY / 16);
        int r = (int)Math.ceil(range / 16), h = (vertical + 15) / 16;
        Regions region = WORLDS.computeIfAbsent(world, ignored -> new Regions());
        if (tick >= region.cleanupAt) {
            region.snapshots.values().forEach(entries -> entries.values().removeIf(snapshot -> tick - snapshot.tick > 8));
            region.cleanupAt = tick + 16;
        }
        long key = (x & 0x3fffffL) << 42 | (z & 0x3fffffL) << 20 | (y & 127L) << 13 | (long)r << 5 | h;
        Map<Long, Snapshot> entries = region.snapshots.computeIfAbsent(type, ignored -> new HashMap<>());
        Snapshot cached = entries.get(key);
        if (cached != null && tick - cached.tick <= QUERY_SHARE_TICKS) return cached.ids;
        // Vanilla's AABB query checks chunkExists before asking an existing chunk for entities.
        List<?> entities = world.getEntitiesWithinAABB(type, AxisAlignedBB.getBoundingBox(
                (x - r) * 16, (y - h) * 16, (z - r) * 16, (x + r + 1) * 16, (y + h + 1) * 16, (z + r + 1) * 16));
        int[] ids = new int[entities.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = ((Entity)entities.get(i)).getEntityId();
        Arrays.sort(ids);
        entries.put(key, new Snapshot(tick, ids));
        return ids;
    }

    /** The callback returns true when it spends a visibility check. */
    public void advance(Entity observer, int[] ids, int rays, Predicate<EntityLivingBase> check) {
        advance(observer, ids, rays, EntityLivingBase.class, check);
    }

    public <T extends Entity> void advance(Entity observer, int[] ids, int rays, Class<T> type, Predicate<T> check) {
        candidates = ids.length;
        int start = Arrays.binarySearch(ids, lastId);
        start = start < 0 ? -start - 1 : start + 1;
        for (int i = 0, attempted = 0; i < Math.min(ids.length, 128) && attempted < rays; i++) {
            int index = (start + i) % ids.length;
            if (index == 0) {
                completedSectors = sectors;
                completedChecks = examined;
                completedFiltered = rejected;
                sectors = examined = rejected = 0;
            }
            lastId = ids[index];
            Entity target = observer.worldObj.getEntityByID(lastId);
            if (target == observer || !type.isInstance(target) || !check.test(type.cast(target))) {
                rejected++;
                continue;
            }
            examined++;
            attempted++;
            int quadrant = (target.posX >= observer.posX ? 1 : 0) | (target.posZ >= observer.posZ ? 2 : 0);
            sectors |= 1 << quadrant;
        }
    }

    public String status() {
        return "candidates=" + candidates + " sweepChecks=" + examined + "/" + completedChecks
                + " sweepFiltered=" + rejected + "/" + completedFiltered
                + " sectors=" + Integer.toBinaryString(sectors) + "/" + Integer.toBinaryString(completedSectors);
    }

    public static boolean loadedLine(World world, double fromX, double fromZ, double toX, double toZ) {
        int x = MathHelper.floor_double(fromX / 16), z = MathHelper.floor_double(fromZ / 16);
        int targetX = MathHelper.floor_double(toX / 16), targetZ = MathHelper.floor_double(toZ / 16);
        int sx = Integer.compare(targetX, x), sz = Integer.compare(targetZ, z);
        double tx = sx == 0 ? Double.POSITIVE_INFINITY : ((x + (sx > 0 ? 1 : 0)) * 16 - fromX) / (toX - fromX);
        double tz = sz == 0 ? Double.POSITIVE_INFINITY : ((z + (sz > 0 ? 1 : 0)) * 16 - fromZ) / (toZ - fromZ);
        double dx = sx == 0 ? 0 : 16 / Math.abs(toX - fromX);
        double dz = sz == 0 ? 0 : 16 / Math.abs(toZ - fromZ);
        while (world.getChunkProvider().chunkExists(x, z)) {
            if (x == targetX && z == targetZ) return true;
            if (x != targetX && (z == targetZ || tx <= tz)) {
                x += sx;
                tx += dx;
            } else {
                z += sz;
                tz += dz;
            }
        }
        return false;
    }

    private static final class Regions {
        final Map<Class<?>, Map<Long, Snapshot>> snapshots = new HashMap<>();
        long cleanupAt;
    }

    private static final class Snapshot {
        final long tick;
        final int[] ids;
        Snapshot(long tick, int[] ids) { this.tick = tick; this.ids = ids; }
    }
}
