package hmggvcmob.military;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import javax.vecmath.Vector3d;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;

/** Bounded local routing. MCHO supplies ground/clearance queries and executes steering. */
final class MilitaryGroundNavigation {
    private static final int[] DX = {0, -1, -1, -1, 0, 1, 1, 1};
    private static final int[] DZ = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int GRID = 2, HORIZON = 28, EXPANSIONS_PER_TICK = 12;
    static final double STATION_RADIUS = 13;
    private static final double STATION_HEIGHT = 8;
    private static final Map<World, Budget> BUDGETS = new WeakHashMap<>();

    private final ArrayDeque<Node> route = new ArrayDeque<>();
    private final Vector3d lastGoal = new Vector3d(Double.NaN, 0, 0);
    private long nextPlan, nextProbe, lastProgress, lastRecovery, reverseUntil;
    private double progressX, progressZ, reverseX, reverseZ, blockedX, blockedZ;
    private long avoidUntil;
    private boolean initialized, reverse;
    private Search search;

    String tick(Entity vehicle, Vector3d goal, double arrival, Vector3d station) {
        long now = vehicle.worldObj.getTotalWorldTime();
        String status = MilitaryVehicles.movementStatus(vehicle);
        if (!"ready".equals(status)) return stop(vehicle, status);
        if (goal == null) return stop(vehicle, "holding");
        double dx = goal.x - vehicle.posX, dz = goal.z - vehicle.posZ;
        double distanceToGoal = Math.hypot(dx, dz);
        if (Math.abs(goal.y - vehicle.boundingBox.minY) < 3) {
            if (distanceToGoal <= arrival) return stop(vehicle, "arrived");
            double closingSpeed = (dx * vehicle.motionX + dz * vehicle.motionZ) / distanceToGoal;
            // Begin using the native brakes before a rolling vehicle crosses the arrival area.
            if (closingSpeed > .025 && distanceToGoal < arrival + closingSpeed * 15) {
                MilitaryVehicles.steer(vehicle, vehicle.posX, vehicle.posZ, true, false);
                return "braking for destination";
            }
        }

        if (!initialized) {
            initialized = true;
            lastGoal.set(goal);
            nextPlan = now;
            markProgress(vehicle, now);
        }
        boolean goalChanged = Math.hypot(lastGoal.x - goal.x, lastGoal.z - goal.z) > 4
                || Math.abs(lastGoal.y - goal.y) > 2;
        if (Math.hypot(vehicle.posX - progressX, vehicle.posZ - progressZ) > 1.2) markProgress(vehicle, now);

        if (reverse) {
            if (now < reverseUntil && horizontalSquared(vehicle, reverseX, reverseZ) > .5) {
                MilitaryVehicles.steer(vehicle, reverseX, reverseZ, false, true);
                return "reversing";
            }
            reverse = false;
            route.clear();
            search = null;
            nextPlan = now;
            markProgress(vehicle, now);
        }
        if (now - lastProgress > 55 && now - lastRecovery > 85) {
            lastRecovery = now;
            Node blocked = route.peekFirst();
            if (blocked != null) {
                blockedX = blocked.x();
                blockedZ = blocked.z();
                avoidUntil = now + 120;
            }
            double radians = Math.toRadians(vehicle.rotationYaw);
            reverseX = vehicle.posX + Math.sin(radians) * 2.5;
            reverseZ = vehicle.posZ - Math.cos(radians) * 2.5;
            double reverseFloor = segment(vehicle, vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ,
                    reverseX, reverseZ, vehicle.rotationYaw);
            if (Double.isFinite(reverseFloor) && insideStation(station, vehicle.posX, vehicle.boundingBox.minY,
                    vehicle.posZ, reverseX, reverseFloor, reverseZ)) {
                reverse = true;
                reverseUntil = now + 22;
                MilitaryVehicles.steer(vehicle, reverseX, reverseZ, false, true);
                return "reversing";
            }
            route.clear();
            search = null;
            nextPlan = now;
            markProgress(vehicle, now);
        }

        Node point = route.peekFirst();
        while (point != null && horizontalSquared(vehicle, point.x(), point.z()) < .85
                && Math.abs(vehicle.boundingBox.minY - point.y) <= 1.4) {
            route.removeFirst();
            point = route.peekFirst();
        }
        if (point != null && now >= nextProbe) {
            nextProbe = now + 7;
            double distance = Math.sqrt(horizontalSquared(vehicle, point.x(), point.z()));
            double fraction = Math.min(1, 1.75 / distance);
            double x = vehicle.posX + (point.x() - vehicle.posX) * fraction;
            double z = vehicle.posZ + (point.z() - vehicle.posZ) * fraction;
            float yaw = bearing(vehicle.posX, vehicle.posZ, x, z);
            if (!Double.isFinite(MilitaryVehicles.sampleGround(vehicle, x, vehicle.boundingBox.minY, z, yaw))) {
                blockedX = point.x();
                blockedZ = point.z();
                avoidUntil = now + 100;
                route.clear();
                point = null;
            }
        }
        if (goalChanged && search != null) search = null;
        if (search == null && (point == null || goalChanged) && now >= nextPlan) {
            lastGoal.set(goal);
            route.clear();
            point = null;
            search = new Search(vehicle, goal, arrival, station);
            nextPlan = now + MilitaryConfig.crewRouteInterval + (vehicle.getEntityId() & 7);
        }
        if (search != null && reservePlan(vehicle.worldObj, now) && search.advance(vehicle, now)) {
            search.buildRoute(route);
            point = route.peekFirst();
            search = null;
            nextProbe = now;
        }
        if (point == null) {
            MilitaryVehicles.steer(vehicle, vehicle.posX, vehicle.posZ, true, false);
            return "waiting for clear route";
        }
        float heading = vehicle.rotationYaw;
        float error = MathHelper.wrapAngleTo180_float(bearing(vehicle.posX, vehicle.posZ, point.x(), point.z()) - heading);
        boolean back = Math.abs(error) > 105 && (station != null || distanceToGoal <= arrival + 8);
        if (station != null) {
            double shadow = (back ? -1 : 1) * 2.5;
            double radians = Math.toRadians(heading);
            double x = vehicle.posX - Math.sin(radians) * shadow;
            double z = vehicle.posZ + Math.cos(radians) * shadow;
            if (Math.hypot(vehicle.posX - station.x, vehicle.posZ - station.z) > STATION_RADIUS - 3) {
                double floor = MilitaryVehicles.sampleGround(vehicle, x, vehicle.boundingBox.minY, z, heading);
                if (!Double.isFinite(floor) || !insideStation(station, vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ,
                        x, floor, z)) {
                    return stop(vehicle, "station boundary");
                }
            }
        }
        MilitaryVehicles.steer(vehicle, point.x(), point.z(), false, back);
        return "routing";
    }

    private String stop(Entity vehicle, String status) {
        reset();
        MilitaryVehicles.steer(vehicle, vehicle.posX, vehicle.posZ, true, false);
        return status;
    }

    void reset() {
        initialized = false;
        reverse = false;
        route.clear();
        search = null;
    }

    private void markProgress(Entity vehicle, long now) {
        progressX = vehicle.posX;
        progressZ = vehicle.posZ;
        lastProgress = now;
    }

    private final class Search {
        final Node start;
        final Vector3d goal, station;
        final double arrival;
        final PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(node -> node.cost + node.remaining * 1.25));
        final Map<Long, Node> visited = new HashMap<>();
        final Map<Long, Double> poses = new HashMap<>();
        Node best;
        int expanded;

        Search(Entity vehicle, Vector3d goal, double arrival, Vector3d station) {
            int x = MathHelper.floor_double(vehicle.posX), z = MathHelper.floor_double(vehicle.posZ);
            int heading = MathHelper.floor_double(vehicle.rotationYaw / 45.0 + .5) & 7;
            this.goal = new Vector3d(goal);
            this.station = station == null ? null : new Vector3d(station);
            this.arrival = Math.max(1.25, arrival);
            start = new Node(x, vehicle.boundingBox.minY, z, heading, 0, goal, null);
            best = start;
            open.add(start);
            visited.put(start.key(), start);
        }

        boolean advance(Entity vehicle, long now) {
            int limit = Math.min(MilitaryConfig.crewRouteNodes, expanded + EXPANSIONS_PER_TICK);
            while (expanded < limit && !open.isEmpty()) {
                Node current = open.poll();
                if (visited.get(current.key()) != current) continue;
                expanded++;
                if (Math.hypot(current.x() - goal.x, current.z() - goal.z) <= arrival && Math.abs(current.y - goal.y) < 2) {
                    best = current;
                    return true;
                }
                if (current.remaining < best.remaining) best = current;
                double cx = current.from == null ? vehicle.posX : current.x();
                double cz = current.from == null ? vehicle.posZ : current.z();
                for (int d = 0; d < 8; d++) {
                    int nx = current.x + DX[d] * GRID, nz = current.z + DZ[d] * GRID;
                    if (Math.abs(nx - start.x) > HORIZON || Math.abs(nz - start.z) > HORIZON) continue;
                    int turn = Math.min((d - current.heading) & 7, (current.heading - d) & 7);
                    double cost = current.cost + (d % 2 == 0 ? GRID : GRID * Math.sqrt(2)) + turn * .7;
                    if (now < avoidUntil && Math.hypot(nx + .5 - blockedX, nz + .5 - blockedZ) < 2) cost += 7;
                    float yaw = d * 45;
                    double middle = sample(vehicle, poses, (cx + nx + .5) * .5, current.y, (cz + nz + .5) * .5, yaw);
                    if (!Double.isFinite(middle)) continue;
                    double floor = sample(vehicle, poses, nx + .5, middle, nz + .5, yaw);
                    if (!Double.isFinite(floor) || !insideStation(station, cx, current.y, cz, nx + .5, floor, nz + .5)) continue;
                    Node next = new Node(nx, floor, nz, d, cost + Math.abs(floor - current.y) * .35, goal, current);
                    Node seen = visited.get(next.key());
                    if (seen != null && seen.cost <= next.cost) continue;
                    visited.put(next.key(), next);
                    open.add(next);
                }
            }
            return expanded >= MilitaryConfig.crewRouteNodes || open.isEmpty();
        }

        void buildRoute(ArrayDeque<Node> route) {
            if (best == start || best.remaining + .75 >= start.remaining) return;
            for (Node node = best; node.from != null; node = node.from) route.addFirst(node);
        }
    }

    private static double sample(Entity vehicle, Map<Long, Double> poses, double x, double y, double z, float yaw) {
        // Search coordinates are local to a 28-block window. Lookup includes approach heading and elevation.
        long key = (MathHelper.floor_double(x * 4) & 255L) << 21
                | (MathHelper.floor_double(z * 4) & 255L) << 13
                | (MathHelper.floor_double(y * 8) & 2047L) << 3
                | ((int)(yaw / 45) & 7);
        return poses.computeIfAbsent(key, ignored -> MilitaryVehicles.sampleGround(vehicle, x, y, z, yaw));
    }

    private static boolean insideStation(Vector3d station, double x, double y, double z, double nextX, double nextY, double nextZ) {
        if (station == null) return true;
        double distance = Math.hypot(x - station.x, z - station.z);
        double nextDistance = Math.hypot(nextX - station.x, nextZ - station.z);
        double height = Math.abs(y - station.y);
        double nextHeight = Math.abs(nextY - station.y);
        return nextDistance <= Math.max(STATION_RADIUS, distance)
                && nextHeight <= Math.max(STATION_HEIGHT, height);
    }

    private static double segment(Entity vehicle, double x, double y, double z, double endX, double endZ, float yaw) {
        // Test the sweep and the arrival pose so diagonals do not cut across corners.
        double middle = MilitaryVehicles.sampleGround(vehicle, (x + endX) * .5, y, (z + endZ) * .5, yaw);
        return Double.isFinite(middle) ? MilitaryVehicles.sampleGround(vehicle, endX, middle, endZ, yaw) : Double.NaN;
    }

    private static boolean reservePlan(World world, long tick) {
        Budget budget = BUDGETS.computeIfAbsent(world, ignored -> new Budget());
        if (budget.tick != tick) {
            budget.tick = tick;
            budget.plans = 0;
        }
        if (budget.plans >= MilitaryConfig.crewRoutesPerTick) return false;
        budget.plans++;
        return true;
    }

    private static float bearing(double fromX, double fromZ, double x, double z) {
        return (float)Math.toDegrees(Math.atan2(fromX - x, z - fromZ));
    }

    private static double horizontalSquared(Entity entity, double x, double z) {
        double dx = entity.posX - x, dz = entity.posZ - z;
        return dx * dx + dz * dz;
    }

    private static final class Budget {
        long tick;
        int plans;
    }

    private static final class Node {
        final int x, z, heading;
        final double y, remaining, cost;
        final Node from;

        Node(int x, double y, int z, int heading, double cost, Vector3d goal, Node from) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.heading = heading;
            this.remaining = Math.hypot(x() - goal.x, z() - goal.z) + .7 * Math.abs(y - goal.y);
            this.cost = cost;
            this.from = from;
        }

        double x() { return x + .5; }
        double z() { return z + .5; }
        long key() {
            return (x & 63L) << 19 | (z & 63L) << 13 | (MathHelper.floor_double(y * 4) & 1023L) << 3 | heading;
        }
    }
}
