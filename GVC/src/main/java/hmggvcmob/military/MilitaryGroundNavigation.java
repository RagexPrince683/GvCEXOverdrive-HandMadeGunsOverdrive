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
    private static final Map<World, Budget> BUDGETS = new WeakHashMap<>();

    private final ArrayDeque<Node> route = new ArrayDeque<>();
    private final Vector3d lastGoal = new Vector3d(Double.NaN, 0, 0);
    private long nextPlan, nextProbe, lastProgress, lastRecovery, reverseUntil;
    private double progressX, progressZ, reverseX, reverseZ;
    private boolean initialized, reverse;

    String tick(Entity vehicle, Vector3d goal, double arrival) {
        long now = vehicle.worldObj.getTotalWorldTime();
        String status = MilitaryVehicles.movementStatus(vehicle);
        if (!"ready".equals(status)) return stop(vehicle, status);
        if (goal == null) return stop(vehicle, "holding");
        if (Math.hypot(goal.x - vehicle.posX, goal.z - vehicle.posZ) <= arrival
                && Math.abs(goal.y - vehicle.boundingBox.minY) < 3) return stop(vehicle, "arrived");

        if (!initialized || Math.hypot(lastGoal.x - goal.x, lastGoal.z - goal.z) > 4 || Math.abs(lastGoal.y - goal.y) > 2) {
            initialized = true;
            lastGoal.set(goal);
            route.clear();
            nextPlan = now;
            markProgress(vehicle, now);
        }
        if (Math.hypot(vehicle.posX - progressX, vehicle.posZ - progressZ) > 1.2) markProgress(vehicle, now);

        if (reverse) {
            if (now < reverseUntil) {
                MilitaryVehicles.steer(vehicle, reverseX, reverseZ, false, true);
                return "reversing";
            }
            reverse = false;
            route.clear();
            nextPlan = now;
            markProgress(vehicle, now);
        }
        if (now - lastProgress > 55 && now - lastRecovery > 85) {
            lastRecovery = now;
            double radians = Math.toRadians(vehicle.rotationYaw);
            reverseX = vehicle.posX + Math.sin(radians) * 2.5;
            reverseZ = vehicle.posZ - Math.cos(radians) * 2.5;
            if (Double.isFinite(MilitaryVehicles.sampleGround(vehicle, reverseX, vehicle.boundingBox.minY, reverseZ, vehicle.rotationYaw))) {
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
        while (point != null && horizontalSquared(vehicle, point.x(), point.z()) < 1.6) {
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
        if (point == null && now >= nextPlan && reservePlan(vehicle.worldObj, now)) {
            plan(vehicle, goal, arrival);
            point = route.peekFirst();
            nextPlan = now + MilitaryConfig.crewRouteInterval + (vehicle.getEntityId() & 7);
        }
        if (point == null) {
            MilitaryVehicles.steer(vehicle, vehicle.posX, vehicle.posZ, true, false);
            return "waiting for clear route";
        }
        MilitaryVehicles.steer(vehicle, point.x(), point.z(), false, false);
        return "routing (" + route.size() + " waypoints)";
    }

    private String stop(Entity vehicle, String status) {
        initialized = false;
        reverse = false;
        route.clear();
        MilitaryVehicles.steer(vehicle, vehicle.posX, vehicle.posZ, true, false);
        return status;
    }

    private void markProgress(Entity vehicle, long now) {
        progressX = vehicle.posX;
        progressZ = vehicle.posZ;
        lastProgress = now;
    }

    private void plan(Entity vehicle, Vector3d goal, double arrival) {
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
            if (current.remaining < best.remaining) best = current;
            if (current.remaining <= Math.max(1.25, arrival) && Math.abs(current.y - goal.y) < 3) break;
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
                // Probe both the sweep and the destination; reject diagonal corner cutting.
                double middle = MilitaryVehicles.sampleGround(vehicle, (cx + nx + .5) * .5, current.y,
                        (cz + nz + .5) * .5, yaw);
                if (!Double.isFinite(middle)) continue;
                double floor = MilitaryVehicles.sampleGround(vehicle, nx + .5, middle, nz + .5, yaw);
                if (!Double.isFinite(floor)) continue;
                Node next = new Node(nx, floor, nz, d, cost, goal, current);
                visited.put(key, next);
                open.add(next);
            }
        }
        if (best == start || best.remaining + .75 >= start.remaining) return;
        for (Node node = best; node.from != null; node = node.from) route.addFirst(node);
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
