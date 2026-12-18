package hmggvcmob.entity.navigation;

import cpw.mods.fml.relauncher.ReflectionHelper;
import hmggvcmob.military.EntityCivilian;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.military.MilitaryVehicles;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** The route planner and path executor used by infantry and settlement pedestrians. */
public final class NpcPathNavigate extends PathNavigate {
    private static final Field NAVIGATOR = ReflectionHelper.findField(EntityLiving.class, "navigator", "field_70699_by");
    private static final Field MOVE_HELPER = ReflectionHelper.findField(EntityLiving.class, "moveHelper", "field_70765_h");
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
    private static final int SEARCH_BUDGET = 520;

    private final EntityLiving npc;
    private final boolean civilian;
    private final NpcMoveHelper movement;
    private PathEntity path;
    private PathEntity followPath;
    private NpcTerrain.Footing yieldTo;
    private double speed;
    private double followPace;
    private float standingHeight;
    private int holdLowUntil, nextValidation, nextProgressCheck, nextYieldCheck, nextNativeSearch, nextWaterRecovery;
    private double progressX, progressY, progressZ;
    private int goalX, goalY, goalZ;
    private int unsafeRoutes;
    private long searches, searchNanos, exploredNodes, jumps, completedRoutes;

    public static void install(EntityLiving npc) {
        NpcPathNavigate navigation = new NpcPathNavigate(npc);
        try {
            // EntityLiving updates these fields directly. Install both before the entity is ticked.
            NAVIGATOR.set(npc, navigation);
            MOVE_HELPER.set(npc, navigation.movement);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Could not install GVCO pedestrian navigation", e);
        }
    }

    private NpcPathNavigate(EntityLiving npc) {
        super(npc, npc.worldObj);
        this.npc = npc;
        movement = new NpcMoveHelper(npc, this);
        civilian = npc instanceof EntityCivilian || npc instanceof EntityMilitaryTrader;
        standingHeight = npc.height;
        int stagger = npc.getRNG().nextInt(7);
        nextValidation = nextYieldCheck = stagger;
    }

    public void dimensions(float width, float height) {
        standingHeight = height;
        float effective = NpcTraversal.low(npc) ? NpcTraversal.height(height) : height;
        if (npc.width == width && npc.height == effective) return;
        // Entity#setSize grows from a bounding-box corner and can move a mob. Keep feet and center fixed.
        double feet = npc.boundingBox.minY;
        double radius = width * .5;
        npc.width = width;
        npc.height = effective;
        npc.boundingBox.setBounds(npc.posX - radius, feet, npc.posZ - radius,
                npc.posX + radius, feet + effective, npc.posZ + radius);
    }

    public void dimensions() {
        if (!NpcTraversal.low(npc) && npc.height > NpcTraversal.height(standingHeight) && npc.height != standingHeight) {
            standingHeight = npc.height;
        }
        dimensions(npc.width, standingHeight);
    }

    private NpcTerrain terrain(boolean doors) {
        return new NpcTerrain(npc, standingHeight, NpcTraversal.enabled() ? NpcTraversal.height(standingHeight) : standingHeight,
                doors && getCanBreakDoors());
    }

    public Vec3 standing(int x, int y, int z) {
        for (NpcTerrain.Footing spot : terrain(false).footings(x + .5, y, z + .5)) {
            if (spot.mode == NpcTerrain.STAND && Math.abs(spot.y - y) <= .51) {
                return Vec3.createVectorHelper(spot.x, spot.y, spot.z);
            }
        }
        return null;
    }

    public boolean hazardous(Vec3 next) {
        if (next == null) return false;
        NpcTerrain environment = terrain(false);
        double dx = next.xCoord - npc.posX, dz = next.zCoord - npc.posZ;
        double dy = next.yCoord - npc.boundingBox.minY;
        int samples = Math.max(1, (int)Math.ceil(Math.hypot(dx, dz) * 3));
        for (int i = 1; i <= samples; i++) {
            double fraction = (double)i / samples;
            if (environment.hazardous(npc.posX + dx * fraction, npc.boundingBox.minY + dy * fraction, npc.posZ + dz * fraction)) return true;
        }
        return false;
    }

    @Override public PathEntity getPathToXYZ(double x, double y, double z) {
        int px = MathHelper.floor_double(x), py = MathHelper.floor_double(y), pz = MathHelper.floor_double(z);
        if (npc.ticksExisted < nextNativeSearch) {
            return path != null && !path.isFinished() && Math.abs(goalX - px) <= 2 && Math.abs(goalY - py) <= 1
                    && Math.abs(goalZ - pz) <= 2 ? path : null;
        }
        nextNativeSearch = npc.ticksExisted + 8 + npc.getRNG().nextInt(7);
        return plan(px, py, pz, Math.min(22, (int)getPathSearchRange()));
    }

    @Override public PathEntity getPathToEntityLiving(Entity target) {
        return getPathToXYZ(target.posX, target.boundingBox.minY, target.posZ);
    }

    @Override public boolean tryMoveToXYZ(double x, double y, double z, double speed) {
        PathEntity planned = getPathToXYZ(x, y, z);
        return planned != null && setPath(planned, speed);
    }

    public PathEntity plan(int x, int y, int z, int range) {
        if (npc.worldObj.isRemote || npc.ridingEntity != null || range < 1) return null;
        long begun = System.nanoTime();
        searches++;
        goalX = x;
        goalY = y;
        goalZ = z;
        try {
            return search(x + .5, y, z + .5, range);
        } finally {
            searchNanos += System.nanoTime() - begun;
        }
    }

    private PathEntity search(double x, double y, double z, int range) {
        NpcTerrain environment = terrain(true);
        NpcTerrain.Footing start = currentFooting();
        Node origin = new Node(start, null, 0, 0, x, y, z);
        Map<Long, Node> best = new HashMap<>();
        Map<Long, List<NpcTerrain.Footing>> footings = new HashMap<>();
        PriorityQueue<Node> frontier = new PriorityQueue<>();
        frontier.add(origin);
        best.put(origin.key(), origin);
        Node nearest = null;
        int maxWet = civilian ? 10 : 16;
        for (int processed = 0; !frontier.isEmpty() && processed < SEARCH_BUDGET; processed++) {
            Node node = frontier.poll();
            if (best.get(node.key()) != node) continue;
            exploredNodes++;
            NpcTerrain.Footing step = node.footing;
            if (step.mode != NpcTerrain.SWIM && node != origin) {
                if (node.distance < .74) return toPath(node);
                if ((npc.isInWater() || node.distance < origin.distance)
                        && (nearest == null || node.distance < nearest.distance)) nearest = node;
            }
            for (int[] side : SIDES) {
                int px = MathHelper.floor_double(step.x) + side[0], pz = MathHelper.floor_double(step.z) + side[1];
                if (Math.abs(px + .5 - start.x) > range || Math.abs(pz + .5 - start.z) > range) continue;
                long column = NpcTerrain.key(px, MathHelper.floor_double(step.y * 4), pz);
                List<NpcTerrain.Footing> choices = footings.get(column);
                if (choices == null) {
                    choices = environment.footings(px + .5, step.y, pz + .5);
                    footings.put(column, choices);
                }
                for (NpcTerrain.Footing next : choices) {
                    int wet = next.mode == NpcTerrain.SWIM || next.mode == NpcTerrain.WADING ? node.wetRun + 1 : 0;
                    if (wet > maxWet) continue;
                    boolean diagonal = side[0] != 0 && side[1] != 0;
                    double cost = node.cost + (diagonal ? 1.414 : 1) + Math.abs(next.y - step.y) * .55;
                    if (next.mode == NpcTerrain.WADING) cost += civilian ? 2.0 : 1.0;
                    else if (next.mode == NpcTerrain.SWIM) cost += civilian ? 3.0 : 1.6;
                    else if (next.mode == NpcTerrain.CRAWL) cost += 1.25;
                    long key = Node.key(next);
                    Node already = best.get(key);
                    if (already != null && already.cost <= cost || !environment.connect(step, next, false)) continue;
                    Node candidate = new Node(next, node, cost, wet, x, y, z);
                    best.put(key, candidate);
                    frontier.add(candidate);
                }
            }
        }
        // A partial path always ends on support. Never direct a land-based NPC into water for an unknown exit.
        return nearest == null ? null : toPath(nearest);
    }

    private static final class Node implements Comparable<Node> {
        final NpcTerrain.Footing footing;
        final Node previous;
        final double cost, distance, score;
        final int wetRun;

        Node(NpcTerrain.Footing footing, Node previous, double cost, int wetRun, double x, double y, double z) {
            this.footing = footing;
            this.previous = previous;
            this.cost = cost;
            this.wetRun = wetRun;
            distance = Math.hypot(footing.x - x, footing.z - z) + Math.abs(footing.y - y) * .7;
            score = cost + distance * 1.18;
        }

        static long key(NpcTerrain.Footing step) {
            return NpcTerrain.key(MathHelper.floor_double(step.x), (int)Math.round(step.y * 16), MathHelper.floor_double(step.z));
        }

        long key() { return key(footing); }

        @Override public int compareTo(Node other) {
            int rank = Double.compare(score, other.score);
            return rank == 0 ? Double.compare(distance, other.distance) : rank;
        }
    }

    private static PathEntity toPath(Node end) {
        List<NpcTerrain.Footing> steps = new ArrayList<>();
        for (Node node = end; node.previous != null; node = node.previous) steps.add(node.footing);
        Collections.reverse(steps);
        return new TerrainPath(steps);
    }

    private static final class TerrainPath extends PathEntity {
        final List<NpcTerrain.Footing> steps;

        TerrainPath(List<NpcTerrain.Footing> steps) {
            super(pathPoints(steps));
            this.steps = steps;
        }

        private static PathPoint[] pathPoints(List<NpcTerrain.Footing> steps) {
            PathPoint[] result = new PathPoint[steps.size()];
            for (int i = 0; i < result.length; i++) {
                NpcTerrain.Footing position = steps.get(i);
                result[i] = new PathPoint(MathHelper.floor_double(position.x), MathHelper.floor_double(position.y),
                        MathHelper.floor_double(position.z));
            }
            return result;
        }

        @Override public Vec3 getVectorFromIndex(Entity entity, int index) {
            NpcTerrain.Footing point = steps.get(index);
            return Vec3.createVectorHelper(point.x, point.y, point.z);
        }
    }

    @Override public PathEntity getPath() { return path; }
    @Override public boolean noPath() { return path == null || path.isFinished(); }
    @Override public void setSpeed(double speed) { this.speed = speed; }
    @Override public void clearPathEntity() {
        path = null;
        followPath = null;
    }

    @Override public boolean setPath(PathEntity incoming, double speed) {
        if (incoming != path) {
            path = incoming;
            followPath = null;
            nextProgressCheck = npc.ticksExisted + 36;
            markProgress();
        }
        this.speed = speed;
        return !noPath();
    }

    public void setFollowPace(PathEntity planned, double pace) {
        followPath = pace > 0 ? planned : null;
        followPace = pace;
    }

    private double feet() { return npc.boundingBox.minY; }

    private NpcTerrain.Footing currentFooting() {
        int traversal = NpcTraversal.mode(npc);
        int mode = traversal == NpcTraversal.CRAWL ? NpcTerrain.CRAWL : npc.isInWater() ? NpcTerrain.SWIM : NpcTerrain.STAND;
        return new NpcTerrain.Footing(npc.posX, feet(), npc.posZ, mode);
    }

    private NpcTerrain.Footing waypoint() {
        if (path instanceof TerrainPath) return ((TerrainPath)path).steps.get(path.getCurrentPathIndex());
        Vec3 nativePoint = path.getPosition(npc);
        return new NpcTerrain.Footing(nativePoint.xCoord, nativePoint.yCoord, nativePoint.zCoord, NpcTerrain.STAND);
    }

    private void markProgress() {
        progressX = npc.posX;
        progressY = feet();
        progressZ = npc.posZ;
    }

    @Override public void onUpdateNavigation() {
        if (npc.ridingEntity != null) {
            setPose(NpcTraversal.STAND);
            return;
        }
        NpcTerrain.Footing next = noPath() ? null : waypoint();
        if (next != null && reached(next)) {
            path.incrementPathIndex();
            if (path.isFinished()) completedRoutes++;
            next = noPath() ? null : waypoint();
        }
        int tick = npc.ticksExisted;
        if (next != null && tick >= nextProgressCheck) {
            if (npc.getDistanceSq(progressX, progressY, progressZ) < .16) {
                clearPathEntity();
                next = null;
            }
            markProgress();
            nextProgressCheck = tick + 36;
        }
        if (next != null && tick >= nextValidation) {
            nextValidation = tick + 3;
            NpcTerrain environment = terrain(true);
            if (!environment.connect(currentFooting(), next, true) || !stillSupported(environment, next)) {
                unsafeRoutes++;
                clearPathEntity();
                next = null;
            }
        }
        if (tick >= nextYieldCheck && npc.onGround && !NpcTraversal.low(npc) && !npc.isInWater()) {
            nextYieldCheck = tick + 5 + npc.getRNG().nextInt(3);
            yieldTo = safeYield(MilitaryVehicles.infantryYield(npc));
        }
        if (yieldTo != null && npc.onGround && !reached(yieldTo)) {
            movement.setMoveTo(yieldTo.x, yieldTo.y, yieldTo.z, 1);
            return;
        }
        yieldTo = null;
        updatePose(next);
        if (next == null) {
            if (npc.isInWater()) recoverFromWater(tick);
            return;
        }
        if (path == followPath && next.mode == NpcTerrain.STAND && npc.onGround && !npc.isInWater()
                && !npc.isOnLadder() && !NpcTraversal.low(npc) && Math.abs(feet() - next.y) <= npc.stepHeight) {
            movement.followAt(next.x, next.y, next.z, followPace);
        } else {
            movement.setMoveTo(next.x, next.y, next.z, speed * (NpcTraversal.mode(npc) == NpcTraversal.CRAWL ? .48 : 1));
        }
    }

    private NpcTerrain.Footing safeYield(Vec3 yield) {
        if (yield == null) return null;
        NpcTerrain environment = terrain(false);
        NpcTerrain.Footing previous = currentFooting();
        double dx = yield.xCoord - previous.x, dz = yield.zCoord - previous.z;
        int steps = Math.max(1, (int)Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= steps; i++) {
            double portion = (double)i / steps;
            NpcTerrain.Footing stand = null;
            for (NpcTerrain.Footing refuge : environment.footings(npc.posX + dx * portion, feet(), npc.posZ + dz * portion)) {
                if (refuge.mode == NpcTerrain.STAND && Math.abs(refuge.y - feet()) <= npc.stepHeight + .003
                        && environment.connect(previous, refuge, true)) {
                    stand = refuge;
                    break;
                }
            }
            if (stand == null) return null;
            previous = stand;
        }
        return previous;
    }

    private void recoverFromWater(int tick) {
        if (tick >= nextWaterRecovery && !npc.onGround) {
            nextWaterRecovery = tick + 55 + npc.getRNG().nextInt(25);
            PathEntity shore = plan(MathHelper.floor_double(npc.posX), MathHelper.floor_double(feet()), MathHelper.floor_double(npc.posZ), 12);
            if (shore != null) {
                setPath(shore, speed > 0 ? speed : .8);
                return;
            }
        }
        movement.floatAtSurface();
    }

    private boolean stillSupported(NpcTerrain terrain, NpcTerrain.Footing next) {
        for (NpcTerrain.Footing footing : terrain.footings(next.x, next.y, next.z)) {
            if (footing.mode == next.mode && Math.abs(footing.y - next.y) < .16) return true;
        }
        return false;
    }

    private boolean reached(NpcTerrain.Footing next) {
        double dx = npc.posX - next.x, dz = npc.posZ - next.z;
        return dx * dx + dz * dz < .16 && Math.abs(feet() - next.y) < (next.mode == NpcTerrain.SWIM ? .42 : .48);
    }

    private void updatePose(NpcTerrain.Footing next) {
        if (!NpcTraversal.enabled()) return;
        if (next != null && next.mode == NpcTerrain.CRAWL && Math.hypot(npc.posX - next.x, npc.posZ - next.z) < 1.4) {
            setPose(NpcTraversal.CRAWL);
        } else if (npc.isInWater() && (next != null ? next.mode == NpcTerrain.SWIM
                : NpcTraversal.mode(npc) == NpcTraversal.SWIM || !npc.onGround && npc.motionY < -.06)) {
            setPose(NpcTraversal.SWIM);
        } else if (NpcTraversal.low(npc) && npc.ticksExisted >= holdLowUntil
                && terrain(false).clear(npc.posX, feet(), npc.posZ, standingHeight, false)) {
            setPose(NpcTraversal.STAND);
        }
    }

    private void setPose(int pose) {
        if (NpcTraversal.mode(npc) == pose) return;
        NpcTraversal.set(npc, pose);
        holdLowUntil = npc.ticksExisted + 10;
        dimensions(npc.width, standingHeight);
    }

    void restorePose(int pose) { setPose(pose); }

    void jumped() { jumps++; }

    public String diagnostics() {
        return "path=" + (noPath() ? "idle" : path.getCurrentPathIndex() + "/" + path.getCurrentPathLength())
                + " pose=" + NpcTraversal.name(npc) + " searches=" + searches + " nodes=" + exploredNodes
                + " searchNanos=" + searchNanos + " completedRoutes=" + completedRoutes + " jumps=" + jumps
                + " unsafeRoutes=" + unsafeRoutes;
    }
}
