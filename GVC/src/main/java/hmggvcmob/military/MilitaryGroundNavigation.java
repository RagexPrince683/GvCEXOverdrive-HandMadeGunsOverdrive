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
    private static final int GRID = 2, HORIZON = 28;
    static final double STATION_RADIUS = 13;
    private static final double STATION_HEIGHT = 3;
    private static final Map<World, Budget> BUDGETS = new WeakHashMap<>();

    private final ArrayDeque<Node> route = new ArrayDeque<>();
    private final Vector3d lastGoal = new Vector3d(Double.NaN, 0, 0);
    private long nextPlan, nextProbe, lastProgress, lastRecovery, reverseUntil;
    private double progressX, progressZ, reverseX, reverseZ;
    private boolean initialized, reverse;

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
            nextPlan = now;
            markProgress(vehicle, now);
        }
        if (!route.isEmpty() && now - lastProgress > 55 && now - lastRecovery > 85) {
            lastRecovery = now;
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
            nextPlan = now;
            markProgress(vehicle, now);
        }

        Node point = route.peekFirst();
        while (point != null && horizontalSquared(vehicle, point.x(), point.z()) < .85) {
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
                route.clear();
                point = null;
            }
        }
        if ((point == null || goalChanged) && now >= nextPlan && reservePlan(vehicle.worldObj, now)) {
            lastGoal.set(goal);
            route.clear();
            plan(vehicle, goal, arrival, station);
            point = route.peekFirst();
            nextPlan = now + MilitaryConfig.crewRouteInterval + (vehicle.getEntityId() & 7);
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
    }

    private void markProgress(Entity vehicle, long now) {
        progressX = vehicle.posX;
        progressZ = vehicle.posZ;
        lastProgress = now;
    }

    private void plan(Entity vehicle, Vector3d goal, double arrival, Vector3d station) {
        int x = MathHelper.floor_double(vehicle.posX);
        int z = MathHelper.floor_double(vehicle.posZ);
        int heading = (MathHelper.floor_double(vehicle.rotationYaw / 45.0 + .5) & 7);
        Node start = new Node(x, vehicle.boundingBox.minY, z, heading, 0, goal, null);
        Node best = start;
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(node -> node.cost + node.remaining * 1.25));
        Map<Long, Node> visited = new HashMap<>();
        open.add(start);
        visited.put(start.key(), start);
        for (int expanded = 0; expanded < MilitaryConfig.crewRouteNodes && !open.isEmpty();) {
            Node current = open.poll();
            if (visited.get(current.key()) != current) continue;
            expanded++;
            if (current.remaining <= Math.max(1.25, arrival) && Math.abs(current.y - goal.y) < 3) {
                best = current;
                break;
            }
            if (current.remaining < best.remaining) best = current;
            for (int d = 0; d < 8; d++) {
                int nx = current.x + DX[d] * GRID;
                int nz = current.z + DZ[d] * GRID;
                if (Math.abs(nx - x) > HORIZON || Math.abs(nz - z) > HORIZON) continue;
                int turn = Math.min((d - current.heading) & 7, (current.heading - d) & 7);
                double cost = current.cost + (d % 2 == 0 ? GRID : GRID * Math.sqrt(2)) + turn * .7;
                long key = Node.key(nx, nz, d);
                Node seen = visited.get(key);
                if (seen != null && seen.cost <= cost) continue;
                double cx = current.from == null ? vehicle.posX : current.x();
                double cz = current.from == null ? vehicle.posZ : current.z();
                float yaw = d * 45;
                double floor = segment(vehicle, cx, current.y, cz, nx + .5, nz + .5, yaw);
                if (!Double.isFinite(floor) || !insideStation(station, cx, current.y, cz, nx + .5, floor, nz + .5)) continue;
                Node next = new Node(nx, floor, nz, d, cost, goal, current);
                visited.put(key, next);
                open.add(next);
            }
        }
        if (best == start || best.remaining + .75 >= start.remaining) return;
        for (Node node = best; node.from != null; node = node.from) route.addFirst(node);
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
            this.remaining = Math.hypot(x() - goal.x, z() - goal.z);
            this.cost = cost;
            this.from = from;
        }

        double x() { return x + .5; }
        double z() { return z + .5; }
        long key() { return key(x, z, heading); }

        static long key(int x, int z, int heading) {
            return ((long)x & 0x7fffffffL) << 33 | ((long)z & 0x3fffffffL) << 3 | heading;
        }
    }
}
