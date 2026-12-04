package hmggvcmob.ai;

import handmadeguns.Util.GunsUtils;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class InfantrySight {
    private static final Material[] HMG_FOLIAGE = {Material.leaves};

    private InfantrySight() {}

    public static boolean clearShot(World world, Vec3 from, Vec3 to) {
        return ContactSweep.loadedLine(world, from.xCoord, from.zCoord, to.xCoord, to.zCoord)
                && GunsUtils.getmovingobjectPosition_forBlock(world, Vec3.createVectorHelper(from.xCoord, from.yCoord, from.zCoord),
                        to, 3, null, HMG_FOLIAGE) == null;
    }

    static boolean optical(World world, Vec3 from, Vec3 to) {
        double dx = to.xCoord - from.xCoord, dy = to.yCoord - from.yCoord, dz = to.zCoord - from.zCoord;
        int x = MathHelper.floor_double(from.xCoord), y = MathHelper.floor_double(from.yCoord), z = MathHelper.floor_double(from.zCoord);
        int stepX = step(dx), stepY = step(dy), stepZ = step(dz);
        double nextX = boundary(from.xCoord, x, dx, stepX), nextY = boundary(from.yCoord, y, dy, stepY);
        double nextZ = boundary(from.zCoord, z, dz, stepZ);
        double length = from.distanceTo(to), entered = 0, foliage = 0;
        while (entered <= 1) {
            double next = Math.min(nextX, Math.min(nextY, nextZ));
            if (!world.getChunkProvider().chunkExists(x >> 4, z >> 4)) return false;
            Block block = world.getBlock(x, y, z);
            Material material = block.getMaterial();
            if (material == Material.leaves) {
                foliage += (Math.min(next, 1) - entered) * length;
                if (foliage > 1.1) return false;
            } else if (material != Material.glass && material.blocksMovement()
                    && block.canCollideCheck(world.getBlockMetadata(x, y, z), false)) {
                MovingObjectPosition hit = block.collisionRayTrace(world, x, y, z, from, to);
                if (hit != null) return false;
            }
            if (next >= 1) return true;
            if (nextX <= next) { x += stepX; nextX += Math.abs(1 / dx); }
            if (nextY <= next) { y += stepY; nextY += Math.abs(1 / dy); }
            if (nextZ <= next) { z += stepZ; nextZ += Math.abs(1 / dz); }
            entered = next;
        }
        return true;
    }

    private static int step(double delta) { return delta > 0 ? 1 : delta < 0 ? -1 : 0; }

    private static double boundary(double origin, int cell, double delta, int step) {
        return step == 0 ? Double.POSITIVE_INFINITY : ((step > 0 ? cell + 1 : cell) - origin) / delta;
    }
}
