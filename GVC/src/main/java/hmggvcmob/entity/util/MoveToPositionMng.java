package hmggvcmob.entity.util;

import hmggvcmob.ai.BattlefieldWithdrawal;
import hmggvcmob.entity.navigation.NpcPathNavigate;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.Entity;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;

import javax.vecmath.Vector3d;

public class MoveToPositionMng {
    private static final int SEARCH_RANGE = 20;

    private final EntityLiving entity;
    private final Vector3d destination = new Vector3d();
    private final Vector3d plannedDestination = new Vector3d();
    private final Vector3d progressPosition = new Vector3d();
    private double speed;
    private double followPace;
    private PathEntity ownedPath;
    private int nextSearch;
    private int nextProgressCheck;
    private int failures;
    private boolean planned;
    private long searches;
    private LadderRoute ladder;
    private int nextLadderSearch;
    private int ignoredTargetId;
    private int ignoreTargetUntil;
    private final BattlefieldWithdrawal withdrawal = new BattlefieldWithdrawal();


    public MoveToPositionMng(EntityLiving entity) {
        this.entity = entity;
        nextSearch = entity.getRNG().nextInt(12);
    }

    public Vector3d getMoveToPos() {
        return destination;
    }

    public BattlefieldWithdrawal withdrawal() { return withdrawal; }

    public void setMovingSpeed(double speed) {
        followPace = 0;
        if (speed == 0) stop();
        else this.speed = speed;
    }

    public double getMovingSpeed() {
        return speed;
    }

    public void moveTo(double x, double y, double z, double speed) {
        destination.set(x, y, z);
        this.speed = speed;
        followPace = 0;
    }

    public void moveToFollow(double x, double y, double z, double pace) {
        moveTo(x, y, z, .85);
        followPace = pace;
    }

    public void stop() {
        clearOwnedPath();
        speed = 0;
        followPace = 0;
        clearLadder();
        planned = false;
        failures = 0;
    }

    private void clearLadder() {
        if (ladder != null && ladder.approach != null && entity.getNavigator().getPath() == ladder.approach) {
            entity.getNavigator().clearPathEntity();
        }
        ladder = null;
    }

    public void disengage(EntityLivingBase target) {
        ignoredTargetId = target.getEntityId();
        ignoreTargetUntil = entity.ticksExisted + 140;
    }

    public boolean isDisengagedFrom(EntityLivingBase target) {
        return entity.ticksExisted < ignoreTargetUntil && target.getEntityId() == ignoredTargetId;
    }

    public boolean isClimbing() { return ladder != null && ladder.entered; }

    public boolean isBlocked() {
        return failures >= 3;
    }

    public long getPathSearchCount() {
        return searches;
    }

    public boolean hasArrived() {
        double dx = destination.x - entity.posX;
        double dz = destination.z - entity.posZ;
        return dx * dx + dz * dz < 0.81 && Math.abs(destination.y - entity.boundingBox.minY) < 1.1;
    }

    public int getFailures() {
        return failures;
    }

    public String getPathStatus() {
        if (speed == 0) return "idle";
        if (hasArrived()) return "arrived";
        if (ownedPath != null && entity.getNavigator().getPath() == ownedPath && !entity.getNavigator().noPath()) return "following";
        return failures > 0 ? "retry" : "pending";
    }

    private void clearOwnedPath() {
        if (ownedPath != null && entity.getNavigator().getPath() == ownedPath) {
            entity.getNavigator().clearPathEntity();
        }
        ownedPath = null;
    }

    public static PathEntity safePath(EntityLiving entity, int x, int y, int z, int range) {
        if (entity.getNavigator() instanceof NpcPathNavigate) {
            return ((NpcPathNavigate)entity.getNavigator()).plan(x, y, z, range);
        }
        World world = entity.worldObj;
        int margin = range + 8;
        int sx = MathHelper.floor_double(entity.posX), sy = MathHelper.floor_double(entity.boundingBox.minY);
        int sz = MathHelper.floor_double(entity.posZ);
        if (!world.checkChunksExist(sx - margin, sy, sz - margin, sx + margin, sy, sz + margin)) return null;
        ChunkCache cache = new ChunkCache(world, sx - margin, sy - margin, sz - margin,
                sx + margin, sy + margin, sz + margin, 0);
        PathNavigate navigator = entity.getNavigator();
        PathFinder finder = new PathFinder(cache, true, navigator.getCanBreakDoors(), navigator.getAvoidsWater(), entity.isInWater()) {
            @Override public int getVerticalOffset(Entity mover, int px, int py, int pz, PathPoint size) {
                if (unitOutsidePatrol(entity, px, pz)) return -2;
                for (int dx = 0; dx < size.xCoord; dx++) for (int dz = 0; dz < size.zCoord; dz++) {
                    for (int dy = 0; dy < size.yCoord; dy++) {
                        if (hazard(cache.getBlock(px + dx, py + dy, pz + dz))) return -2;
                    }
                    if (hazard(cache.getBlock(px + dx, py - 1, pz + dz))) return -2;
                }
                return super.getVerticalOffset(mover, px, py, pz, size);
            }
        };
        return finder.createEntityPathTo(entity, x, y, z, range);
    }

    public static boolean unsafeSegment(EntityLiving entity, Vec3 next) {
        if (entity.getNavigator() instanceof NpcPathNavigate) return ((NpcPathNavigate)entity.getNavigator()).hazardous(next);
        World world = entity.worldObj;
        if (next == null) return false;
        double dx = next.xCoord - entity.posX, dz = next.zCoord - entity.posZ;
        int steps = Math.max(1, (int)Math.ceil(Math.hypot(dx, dz) * 2));
        double radius = entity.width * .5;
        for (int i = 1; i <= steps; i++) {
            double part = (double)i / steps;
            double x = entity.posX + dx * part, z = entity.posZ + dz * part;
            double feet = entity.boundingBox.minY + (next.yCoord - entity.boundingBox.minY) * part;
            for (int px = MathHelper.floor_double(x - radius); px <= MathHelper.floor_double(x + radius); px++) {
                for (int pz = MathHelper.floor_double(z - radius); pz <= MathHelper.floor_double(z + radius); pz++) {
                    if (!world.getChunkProvider().chunkExists(px >> 4, pz >> 4)) return true;
                    for (int y = MathHelper.floor_double(feet) - 1; y <= MathHelper.floor_double(feet + entity.height); y++) {
                        if (hazard(world.getBlock(px, y, pz))) return true;
                    }
                }
            }
        }
        return false;
    }

    public static Vector3d walkPoint(EntityLiving unit, Vector3d anchor, int inner, int outer, int vertical) {
        World world = unit.worldObj;
        for (int attempt = 0; attempt < 14; attempt++) {
            double angle = unit.getRNG().nextDouble() * 2 * Math.PI;
            double distance = inner + unit.getRNG().nextDouble() * (outer - inner);
            int x = MathHelper.floor_double(anchor.x + Math.cos(angle) * distance);
            int z = MathHelper.floor_double(anchor.z + Math.sin(angle) * distance);
            if (!world.getChunkProvider().chunkExists(x >> 4, z >> 4) || unitOutsidePatrol(unit, x, z)
                    || Math.hypot(x + .5 - anchor.x, z + .5 - anchor.z) > outer) continue;
            for (int step = 0; step <= vertical * 2; step++) {
                int y = MathHelper.floor_double(anchor.y) + (step + 1) / 2 * (step % 2 == 0 ? -1 : 1);
                Vec3 footing = unit.getNavigator() instanceof NpcPathNavigate
                        ? ((NpcPathNavigate)unit.getNavigator()).standing(x, y, z)
                        : standing(unit, x, y, z) ? Vec3.createVectorHelper(x + .5, y, z + .5) : null;
                if (footing == null || unit.getDistanceSq(footing.xCoord, footing.yCoord, footing.zCoord) < 1.6) continue;
                if (vertical == 0 && !supportedWalk(unit, x + .5, y, z + .5)) continue;
                return new Vector3d(footing.xCoord, footing.yCoord, footing.zCoord);
            }
        }
        return null;
    }

    private static boolean standing(EntityLiving unit, int x, int y, int z) {
        if (unit.getNavigator() instanceof NpcPathNavigate) return ((NpcPathNavigate)unit.getNavigator()).standing(x, y, z) != null;
        World world = unit.worldObj;
        if (y < 1 || y + 2 >= world.getActualHeight() || !world.getChunkProvider().chunkExists(x >> 4, z >> 4)) return false;
        if (!world.isSideSolid(x, y - 1, z, net.minecraftforge.common.util.ForgeDirection.UP)
                || hazard(world.getBlock(x, y - 1, z))) return false;
        for (int dy = 0; dy <= 1; dy++) {
            Block block = world.getBlock(x, y + dy, z);
            if (hazard(block) || block.getMaterial().isLiquid() || block.getCollisionBoundingBoxFromPool(world, x, y + dy, z) != null) return false;
        }
        return true;
    }

    private static boolean supportedWalk(EntityLiving unit, double x, int y, double z) {
        int samples = Math.max(1, (int)Math.ceil(unit.getDistance(x, y, z) * 4));
        for (int i = 1; i <= samples; i++) {
            double fraction = (double)i / samples;
            int px = MathHelper.floor_double(unit.posX + (x - unit.posX) * fraction);
            int pz = MathHelper.floor_double(unit.posZ + (z - unit.posZ) * fraction);
            if (!standing(unit, px, y, pz)) return false;
        }
        return true;
    }

    private static boolean unitOutsidePatrol(EntityLiving unit, int x, int z) {
        return unit instanceof hmggvcmob.military.EntityMilitaryUnit
                && !((hmggvcmob.military.EntityMilitaryUnit)unit).insidePatrolRegion(x, z);
    }

    private static boolean hazard(Block block) {
        return block.getMaterial() == Material.lava || block == Blocks.cactus || block == Blocks.fire
                || block instanceof hmggvcmob.military.BlockMilitaryWire;
    }

    public void update() {
        if (speed == 0 || entity.worldObj.isRemote || entity.ridingEntity != null || !entity.isEntityAlive()) return;
        PathNavigate navigator = entity.getNavigator();
        int tick = entity.ticksExisted;
        double dx = destination.x - entity.posX;
        double dy = destination.y - entity.boundingBox.minY;
        double dz = destination.z - entity.posZ;
        if (ladder == null && hasArrived()) {
            clearOwnedPath();
            clearLadder();
            failures = 0;
            return;
        }

        double goalX = destination.x - plannedDestination.x;
        double goalY = destination.y - plannedDestination.y;
        double goalZ = destination.z - plannedDestination.z;
        boolean changed = !planned || goalX * goalX + goalY * goalY + goalZ * goalZ >= 9;
        if (changed) clearLadder();
        if (ladder != null && ladder.tick(entity, speed)) return;
        if (ladder != null) {
            clearLadder();
            clearOwnedPath();
            nextSearch = tick;
        }
        boolean following = ownedPath != null && navigator.getPath() == ownedPath && !navigator.noPath();
        if (following && !(navigator instanceof NpcPathNavigate) && unsafeSegment(entity, ownedPath.getPosition(entity))) {
            // Vanilla can skip waypoints after a block changes or take a shortcut across a non-solid hazard.
            clearOwnedPath();
            entity.getMoveHelper().setMoveTo(entity.posX, entity.boundingBox.minY, entity.posZ, 0);
            following = false;
            nextSearch = tick;
            failures++;
        }
        if (following && tick >= nextProgressCheck) {
            double moved = entity.getDistanceSq(progressPosition.x, progressPosition.y, progressPosition.z);
            if (moved < 0.36) {
                clearOwnedPath();
                following = false;
                failures++;
            } else {
                progressPosition.set(entity.posX, entity.posY, entity.posZ);
                nextProgressCheck = tick + 32;
                failures = 0;
            }
        }
        if (following) {
            navigator.setSpeed(speed);
            applyFollowPace(navigator);
            if (!changed) return;
        }
        if (tick < nextSearch || (!entity.onGround && !entity.isInWater())) return;

        if (changed && (followPace == 0 || following)) failures = 0;
        planned = true;
        plannedDestination.set(destination);
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double scale = Math.min(1, 15 / distance);
        double targetX = entity.posX + dx * scale;
        double targetZ = entity.posZ + dz * scale;
        // After a partial or blocked route, try each side on separate ticks.
        if (failures > 0 && failures % 3 != 0) {
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            if (horizontal > 0.1) {
                double offset = (failures % 3 == 1 ? 3 : -3);
                targetX -= dz * offset / horizontal;
                targetZ += dx * offset / horizontal;
            }
        }
        int targetY = MathHelper.floor_double(entity.boundingBox.minY + dy * scale);
        searches++;
        PathEntity path = safePath(entity, MathHelper.floor_double(targetX), targetY, MathHelper.floor_double(targetZ), SEARCH_RANGE);
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        if (following && followPace > 0 && end != null) {
            PathPoint previousEnd = ownedPath.getFinalPathPoint();
            if (previousEnd != null && destinationDistance(previousEnd) <= destinationDistance(end)) {
                nextSearch = tick + 8;
                return;
            }
        }
        if (Math.abs(dy) >= 1.4 && tick >= nextLadderSearch && (end == null || Math.abs(end.yCoord - targetY) >= 2)) {
            nextLadderSearch = tick + 65;
            ladder = LadderRoute.find(entity, destination, dy > 0);
            if (ladder != null) {
                clearOwnedPath();
                ladder.tick(entity, speed);
                return;
            }
        }
        if (end != null && entity.getDistanceSq(end.xCoord + 0.5, end.yCoord, end.zCoord + 0.5) > 1.44
                && navigator.setPath(path, speed)) {
            ownedPath = navigator.getPath();
            applyFollowPace(navigator);
            progressPosition.set(entity.posX, entity.posY, entity.posZ);
            nextProgressCheck = tick + 32;
            nextSearch = tick + 12 + entity.getRNG().nextInt(10);
        } else {
            failures++;
            nextSearch = tick + Math.min(85, 9 + failures * 9) + entity.getRNG().nextInt(10);
        }
    }

    private double destinationDistance(PathPoint point) {
        double dx = destination.x - (point.xCoord + .5);
        double dy = destination.y - point.yCoord;
        double dz = destination.z - (point.zCoord + .5);
        return dx * dx + dy * dy + dz * dz;
    }

    private void applyFollowPace(PathNavigate navigator) {
        if (navigator instanceof NpcPathNavigate) ((NpcPathNavigate)navigator).setFollowPace(ownedPath, followPace);
    }

    private static final class LadderRoute {
        private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        final int x, z, entryY, exitY;
        final int[] entry, exit;
        final boolean ascending;
        final int deadline;
        PathEntity approach;
        boolean entered;

        LadderRoute(EntityLiving unit, int x, int z, int entryY, int exitY, int[] entry, int[] exit,
                    boolean ascending, PathEntity approach) {
            this.x = x;
            this.z = z;
            this.entryY = entryY;
            this.exitY = exitY;
            this.entry = entry;
            this.exit = exit;
            this.ascending = ascending;
            this.approach = approach;
            deadline = unit.ticksExisted + 130 + 12 * Math.abs(exitY - entryY);
        }

        static LadderRoute find(EntityLiving unit, Vector3d goal, boolean up) {
            int sy = MathHelper.floor_double(unit.boundingBox.minY);
            int sx = MathHelper.floor_double(unit.posX), sz = MathHelper.floor_double(unit.posZ);
            int goalY = MathHelper.floor_double(goal.y);
            int minY = Math.max(1, sy - 3), maxY = Math.min(unit.worldObj.getActualHeight() - 2, sy + 3);
            int checked = 0;
            for (int ring = 0; ring <= 12; ring++) {
                for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = sx + dx, z = sz + dz;
                    if (!unit.worldObj.getChunkProvider().chunkExists(x >> 4, z >> 4)) continue;
                    for (int y = minY; y <= maxY; y++) {
                        if (!rung(unit, x, y, z)) continue;
                        int bottom = y, top = y;
                        while (bottom > Math.max(1, sy - 24) && rung(unit, x, bottom - 1, z)) bottom--;
                        while (top < Math.min(unit.worldObj.getActualHeight() - 2, sy + 24) && rung(unit, x, top + 1, z)) top++;
                        int entryY = up ? Math.max(bottom, sy) : top + 1;
                        int exitY = up ? top + 1 : bottom;
                        y = top;
                        if (Math.abs(entryY - sy) > 2 || Math.abs(exitY - goalY) >= Math.abs(sy - goalY)
                                || Math.abs(exitY - entryY) < 2) continue;
                        if (++checked > 5) return null;
                        int[] exit = adjacent(unit, x, exitY, z, goal.x, goal.z);
                        if (exit == null) continue;
                        for (int[] side : SIDES) {
                            int ex = x + side[0], ez = z + side[1];
                            if (!standing(unit, ex, entryY, ez)) continue;
                            PathEntity path = null;
                            if (unit.getDistanceSq(ex + .5, entryY, ez + .5) > .9) {
                                path = safePath(unit, ex, entryY, ez, SEARCH_RANGE);
                                PathPoint end = path == null ? null : path.getFinalPathPoint();
                                if (end == null || end.xCoord != ex || end.yCoord != entryY || end.zCoord != ez) continue;
                            }
                            return new LadderRoute(unit, x, z, entryY, exitY, new int[]{ex, ez}, exit, up, path);
                        }
                    }
                }
            }
            return null;
        }

        private static int[] adjacent(EntityLiving unit, int x, int y, int z, double tx, double tz) {
            int[] best = null;
            double distance = Double.POSITIVE_INFINITY;
            for (int[] side : SIDES) {
                int px = x + side[0], pz = z + side[1];
                double score = Math.hypot(px + .5 - tx, pz + .5 - tz);
                if (score < distance && standing(unit, px, y, pz)) {
                    best = new int[]{px, pz};
                    distance = score;
                }
            }
            return best;
        }

        private static boolean rung(EntityLiving unit, int x, int y, int z) {
            return unit.worldObj.getBlock(x, y, z).isLadder(unit.worldObj, x, y, z, unit);
        }

        boolean tick(EntityLiving unit, double speed) {
            if (unit.ticksExisted > deadline || !standing(unit, exit[0], exitY, exit[1])) return false;
            PathNavigate navigation = unit.getNavigator();
            if (approach != null) {
                if (unit.getDistanceSq(entry[0] + .5, entryY, entry[1] + .5) > .85) {
                    if (unsafeSegment(unit, approach.getPosition(unit))) return false;
                    if (navigation.getPath() != approach && !navigation.setPath(approach, speed)) return false;
                    return !navigation.noPath();
                }
                approach = null;
                navigation.clearPathEntity();
            }
            double feet = unit.boundingBox.minY;
            boolean onColumn = MathHelper.floor_double(unit.posX) == x && MathHelper.floor_double(unit.posZ) == z;
            boolean atExit = ascending ? feet >= exitY - .08 : feet <= exitY + .08;
            if (entered && atExit) {
                unit.getMoveHelper().setMoveTo(exit[0] + .5, exitY, exit[1] + .5, speed * .75);
                if (ascending && onColumn && feet < exitY + .16) unit.motionY = .12;
                if (!onColumn && unit.onGround) return false;
                return true;
            }
            unit.getMoveHelper().setMoveTo(x + .5, feet, z + .5, speed * .65);
            if (!onColumn) return !entered;
            int y = MathHelper.floor_double(feet);
            if (rung(unit, x, y, z) || !ascending && !entered && rung(unit, x, y - 1, z)) {
                if (unsafeSegment(unit, Vec3.createVectorHelper(x + .5, feet + (ascending ? .25 : -.25), z + .5))) return false;
                entered = true;
                // Keep the mob inside the ladder column while normal collision handles climbing and exit.
                unit.motionX = (x + .5 - unit.posX) * .24;
                unit.motionZ = (z + .5 - unit.posZ) * .24;
                unit.getMoveHelper().setMoveTo(unit.posX, feet, unit.posZ, 0);
                unit.motionY = ascending ? .22 : -.13;
                unit.fallDistance = 0;
                return true;
            }
            return !entered;
        }
    }
}
