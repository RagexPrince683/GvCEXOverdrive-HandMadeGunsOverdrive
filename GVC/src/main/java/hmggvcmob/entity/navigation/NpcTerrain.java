package hmggvcmob.entity.navigation;

import hmggvcmob.military.BlockMilitaryWire;
import hmggvcmob.military.EntityMilitaryUnit;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Blocks;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only, short-lived collision snapshot. All queries run on the world thread. */
final class NpcTerrain {
    static final double EPSILON = .002;
    static final double MAX_JUMP = 1.05;
    static final double MAX_DROP = 2.25;
    static final int STAND = 0, WADING = 1, SWIM = 2, CRAWL = 3;

    private final EntityLiving npc;
    private final World world;
    private final Map<Long, BlockSample> blocks = new HashMap<>();
    private final double radius;
    private final float height, lowHeight;
    private final boolean allowDoors, resistFire;

    NpcTerrain(EntityLiving npc, float height, float lowHeight, boolean allowDoors) {
        this.npc = npc;
        this.world = npc.worldObj;
        this.height = height;
        this.lowHeight = lowHeight;
        radius = npc.width * .5;
        this.allowDoors = allowDoors;
        resistFire = npc.isImmuneToFire() || npc.isPotionActive(Potion.fireResistance);
    }

    static final class Footing {
        final double x, y, z;
        final int mode;

        Footing(double x, double y, double z, int mode) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.mode = mode;
        }
    }

    private static final class BlockSample {
        final List<AxisAlignedBB> collision;
        final Block block;
        final boolean hazard, water, loaded;

        BlockSample(Block block, List<AxisAlignedBB> collision, boolean loaded, boolean water, boolean hazard) {
            this.block = block;
            this.collision = collision;
            this.loaded = loaded;
            this.water = water;
            this.hazard = hazard;
        }
    }

    private static final BlockSample UNLOADED = new BlockSample(Blocks.air, null, false, false, false);

    private BlockSample sample(int x, int y, int z) {
        if (y < 0 || y >= world.getActualHeight()) return UNLOADED;
        long key = key(x, y, z);
        BlockSample result = blocks.get(key);
        if (result != null) return result;
        if (!world.getChunkProvider().chunkExists(x >> 4, z >> 4)) return UNLOADED;
        // Some connected models query their neighbors while constructing collision boxes.
        if (((x & 15) == 0 || (x & 15) == 15 || (z & 15) == 0 || (z & 15) == 15)
                && !world.checkChunksExist(x - 1, y, z - 1, x + 1, y, z + 1)) return UNLOADED;
        Block block = world.getBlock(x, y, z);
        Material material = block.getMaterial();
        boolean hotFluid = block instanceof IFluidBlock && ((IFluidBlock)block).getFluid() != null
                && ((IFluidBlock)block).getFluid().getTemperature() >= 450;
        boolean hazard = block == Blocks.cactus || block instanceof BlockMilitaryWire || !resistFire
                && (material == Material.lava || material == Material.fire || hotFluid || block.isBurning(world, x, y, z));
        List<AxisAlignedBB> collision = null;
        if (material != Material.air && !material.isLiquid()
                && !(allowDoors && block instanceof BlockDoor && material == Material.wood)) {
            collision = new ArrayList<>(2);
            block.addCollisionBoxesToList(world, x, y, z,
                    AxisAlignedBB.getBoundingBox(x - 1, y - 1, z - 1, x + 2, y + 3, z + 2), collision, npc);
        }
        result = new BlockSample(block, collision, true, material == Material.water, hazard);
        blocks.put(key, result);
        return result;
    }

    static long key(int x, int y, int z) {
        return (x & 0x3ffffffL) << 38 | (z & 0x3ffffffL) << 12 | y & 0xfffL;
    }

    boolean insidePatrol(int x, int z) {
        return !(npc instanceof EntityMilitaryUnit) || ((EntityMilitaryUnit)npc).insidePatrolRegion(x, z);
    }

    /** Keep feet at real surface heights, including stair halves, carpet, snow and lily pads. */
    List<Footing> footings(double x, double reference, double z) {
        List<Footing> result = new ArrayList<>(2);
        int cellX = MathHelper.floor_double(x), cellZ = MathHelper.floor_double(z);
        if (!insidePatrol(cellX, cellZ)) return result;
        double surface = waterSurface(cellX, reference, cellZ);
        int bottom = Math.max(0, MathHelper.floor_double(reference - MAX_DROP) - 1);
        int top = Math.min(world.getActualHeight() - 1, MathHelper.floor_double(reference + MAX_JUMP));
        for (int y = top; y >= bottom; y--) {
            BlockSample block = sample(cellX, y, cellZ);
            if (!block.loaded || block.hazard || block.collision == null) continue;
            for (AxisAlignedBB support : block.collision) {
                double floor = support.maxY;
                if (!overlaps(support, x, z) || floor > reference + MAX_JUMP || floor < reference - MAX_DROP) continue;
                if (surface - floor > .96 || containsHeight(result, floor)) continue;
                if (clear(x, floor, z, height, true)) {
                    result.add(new Footing(x, floor, z, surface > floor + .10 ? WADING : STAND));
                } else if (lowHeight < height && surface <= floor + .10 && clear(x, floor, z, lowHeight, true)) {
                    result.add(new Footing(x, floor, z, CRAWL));
                }
            }
        }
        double swimFloor = surface - .48;
        if (surface != Double.NEGATIVE_INFINITY && swimFloor >= reference - MAX_DROP && swimFloor <= reference + MAX_JUMP
                && !hasWading(result)
                && clear(x, swimFloor, z, lowHeight, true)) result.add(new Footing(x, swimFloor, z, SWIM));
        return result;
    }

    private static boolean hasWading(List<Footing> footings) {
        for (Footing footing : footings) if (footing.mode == WADING) return true;
        return false;
    }

    private static boolean containsHeight(List<Footing> results, double y) {
        for (Footing result : results) if (Math.abs(result.y - y) < EPSILON) return true;
        return false;
    }

    private double waterSurface(int x, double reference, int z) {
        int start = MathHelper.floor_double(reference + MAX_JUMP);
        for (int y = start; y >= MathHelper.floor_double(reference - MAX_DROP); y--) {
            BlockSample cell = sample(x, y, z);
            if (!cell.water) continue;
            int top = y;
            while (top - y < 8 && sample(x, top + 1, z).water) top++;
            if (sample(x, top + 1, z).water) return Double.NEGATIVE_INFINITY;
            Block block = sample(x, top, z).block;
            double height = .875;
            if (block instanceof BlockLiquid) {
                height = 1 - BlockLiquid.getLiquidHeightPercent(world.getBlockMetadata(x, top, z));
            } else if (block instanceof IFluidBlock) {
                float filled = ((IFluidBlock)block).getFilledPercentage(world, x, top, z);
                if (filled > 0 && filled <= 1) height = filled;
            }
            return top + height;
        }
        return Double.NEGATIVE_INFINITY;
    }

    private boolean overlaps(AxisAlignedBB box, double x, double z) {
        return box.maxX > x - radius + EPSILON && box.minX < x + radius - EPSILON
                && box.maxZ > z - radius + EPSILON && box.minZ < z + radius - EPSILON;
    }

    boolean clear(double x, double y, double z, float bodyHeight, boolean rejectHazards) {
        return scan(x, y, z, bodyHeight, rejectHazards, true);
    }

    boolean hazardous(double x, double y, double z) {
        return !scan(x, y, z, lowHeight, true, false);
    }

    private boolean scan(double x, double y, double z, float bodyHeight, boolean rejectHazards, boolean solid) {
        double margin = rejectHazards ? .12 : 0;
        for (int px = MathHelper.floor_double(x - radius - margin); px <= MathHelper.floor_double(x + radius + margin); px++) {
            for (int pz = MathHelper.floor_double(z - radius - margin); pz <= MathHelper.floor_double(z + radius + margin); pz++) {
                for (int py = MathHelper.floor_double(y - .51); py <= MathHelper.floor_double(y + bodyHeight - EPSILON); py++) {
                    BlockSample block = sample(px, py, pz);
                    if (!block.loaded || rejectHazards && block.hazard) return false;
                    if (!solid || block.collision == null) continue;
                    for (AxisAlignedBB box : block.collision) {
                        if (box.maxY > y + EPSILON && box.minY < y + bodyHeight - EPSILON && overlaps(box, x, z)) return false;
                    }
                }
            }
        }
        return true;
    }

    boolean connect(Footing from, Footing to, boolean live) {
        double rise = to.y - from.y;
        if (rise > MAX_JUMP || rise < -MAX_DROP) return false;
        float body = to.mode == SWIM || to.mode == CRAWL || from.mode == CRAWL || from.mode == SWIM ? lowHeight : height;
        if (rise > npc.stepHeight + EPSILON && to.mode == CRAWL && from.mode != SWIM) return false;
        double top = Math.max(from.y, to.y);
        double dx = to.x - from.x, dz = to.z - from.z;
        int samples = live ? Math.max(1, (int)Math.ceil(Math.hypot(dx, dz) * 4)) : 4;
        for (int i = 0; i <= samples; i++) {
            double portion = (double)i / samples;
            // Clear the horizontal part at the upper surface. Native collision owns stepping,
            // jumping and falling, including the vertical part of the transition.
            if (!clear(from.x + dx * portion, top, from.z + dz * portion, body, i > 0)) return false;
        }
        return true;
    }
}
