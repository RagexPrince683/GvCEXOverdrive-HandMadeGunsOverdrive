package hmggvcmob.military;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import javax.vecmath.Vector3d;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;

/** Plans chassis poses and translates each maneuver into one native driver input per tick. */
final class MilitaryGroundNavigation {
    static final double STATION_RADIUS = 13;
    private static final double STATION_HEIGHT = 8;
    private static final int BRAKE = 2, PIVOT = 0, FORWARD = 1, REVERSE = -1;
    private static final int HORIZON = 42, SLICE = 7;
    private static final Map<World, SearchQueue> QUEUES = new WeakHashMap<>();

    private final ArrayDeque<Maneuver> route = new ArrayDeque<>();
    private final Map<Long, Long> avoid = new HashMap<>();
    private Vector3d destination;
    private Search search;
    private Mobility mobility;
    private long nextPlan, nextProbe, lastProgress, retryAt;
    private long nextAlign, alignProbe;
    private long trafficSince = -1, nextTrafficPlan;
    private long trafficBrakeTicks, trafficReplans, plannedSearches, expandedNodes, incidentalImpacts;
    private double progressRemaining;
    private int failures;
    private boolean recovering;
    private String reason = "no destination";
    private float requestedHeading;
    private double leashRadius = STATION_RADIUS;
    private double requestedSpeed;
    private int requestedDirection = BRAKE;

    String tick(Entity vehicle, Vector3d goal, double arrival, Vector3d station, double radius) {
        leashRadius = radius;
        long now = vehicle.worldObj.getTotalWorldTime();
        String status = MilitaryVehicles.movementStatus(vehicle);
        if (!"ready".equals(status) || goal == null) {
            reset();
            reason = goal == null ? "no movement request" : status;
            return brake(vehicle, goal == null && "ready".equals(status) ? "holding" : status);
        }
        if (mobility == null) mobility = Mobility.read(vehicle);
        if (mobility == null) return brake(vehicle, "navigation API unavailable");
        Pose actual = Pose.actual(vehicle);
        if (destination == null || Math.hypot(destination.x - goal.x, destination.z - goal.z) > 4
                || Math.abs(destination.y - goal.y) > 2) {
            reset();
            destination = new Vector3d(goal);
            reason = "new destination";
        }
        double distance = actual.distance(goal.x, goal.z);
        if (distance <= arrival && Math.abs(actual.y - goal.y) <= 2.15) {
            route.clear();
            search = null;
            failures = 0;
            retryAt = 0;
            trafficSince = -1;
            return brake(vehicle, "arrived");
        }
        double closing = distance == 0 ? 0 : ((goal.x - actual.x) * vehicle.motionX + (goal.z - actual.z) * vehicle.motionZ) / distance;
        if (Math.abs(actual.y - goal.y) <= 2.15 && closing > .075 && distance < arrival + closing * 7) {
            return brake(vehicle, "braking at destination");
        }
        if (now < retryAt) return brake(vehicle, "destination inaccessible (retry in " + (retryAt - now) + " ticks)");

        Maneuver next = route.peekFirst();
        while (next != null && next.reached(actual)) {
            route.removeFirst();
            next = route.peekFirst();
            progressRemaining = Double.POSITIVE_INFINITY;
            lastProgress = now;
        }
        if (next == null && recovering) {
            recovering = false;
            nextPlan = now;
            reason = "reverse recovery complete";
        }
        if (next != null) {
            double remaining = next.remaining(actual);
            float heading = next.controlHeading(actual, mobility);
            if (next.direction != PIVOT && (next.deviation(actual) > 1.55
                    || !mobility.pivot && Math.abs(angle(heading - actual.yaw)) > 82)) {
                fail(vehicle, actual, next, station, now, "chassis departed the planned maneuver");
                return brake(vehicle, "off route");
            }
            if (trafficAhead(vehicle, actual, next.direction, heading)) {
                trafficBrakeTicks++;
                lastProgress = now;
                if (trafficSince < 0) trafficSince = now;
                reason = "yielding to traffic";
                if (now - trafficSince >= 16 && now >= nextTrafficPlan) {
                    route.clear();
                    search = null;
                    recovering = false;
                    nextPlan = now + (vehicle.getEntityId() & 7);
                    nextTrafficPlan = now + 32;
                    trafficReplans++;
                }
                return brake(vehicle, "yielding to traffic");
            }
            trafficSince = -1;
            if (progressRemaining - remaining > (next.direction == PIVOT ? 3 : .45)) {
                lastProgress = now;
                progressRemaining = remaining;
            }
            if (now - lastProgress >= (next.direction == PIVOT ? 48 : 42)) {
                fail(vehicle, actual, next, station, now, "no measured waypoint progress");
                return brake(vehicle, "stuck");
            }
            if (now >= nextProbe) {
                nextProbe = now + 4;
                Pose ahead = next.probe(actual, vehicle, heading, mobility);
                double floor = MilitaryVehicles.sampleTerrain(vehicle, ahead.x, actual.y, ahead.z, ahead.yaw);
                if (!Double.isFinite(floor) || !inside(vehicle, station, actual, ahead.x, floor, ahead.z)) {
                    fail(vehicle, actual, next, station, now, "terrain, clearance or station boundary ahead");
                    return brake(vehicle, "blocked by terrain or boundary");
                }
            }
            double speed = Math.min(next.direction == REVERSE ? mobility.speed * .65 : mobility.speed,
                    GroundVehicleTraffic.safeSpeed(mobility.deceleration));
            if (next.direction == FORWARD && Math.abs(next.turn) > 8) speed = Math.min(speed, .24);
            if (next.direction != PIVOT && remaining < 3 && !continuesThroughWaypoint(next)) {
                speed = Math.min(speed, .085 + remaining * .06);
            }
            apply(vehicle, heading, next.direction, speed);
            return recovering ? "recovering in reverse" : next.direction == PIVOT ? "aligning hull"
                    : next.direction == REVERSE ? "routing in reverse" : "routing forward";
        }

        if (now >= nextPlan && search == null && Math.hypot(vehicle.motionX, vehicle.motionZ) <= .09) {
            avoid.values().removeIf(expiry -> expiry <= now);
            search = new Search(vehicle, actual, new Vector3d(goal), arrival, station, mobility);
            plannedSearches++;
            nextPlan = now + MilitaryConfig.crewRouteInterval + (vehicle.getEntityId() & 3);
        }
        if (search != null && reserve(vehicle, now) && search.advance(vehicle)) {
            search.finish(route);
            boolean trafficRejected = search.trafficRejected;
            search = null;
            if (route.isEmpty()) {
                if (trafficRejected) {
                    reason = "waiting for traffic to clear";
                    nextPlan = Math.max(nextPlan, now + 16);
                } else {
                    delay(now, "search exhausted without a traversable segment");
                    if (failures == 1) tryReverse(vehicle, actual, station, now);
                }
            } else {
                lastProgress = nextProbe = now;
                progressRemaining = Double.POSITIVE_INFINITY;
            }
        }
        return brake(vehicle, "waiting for clear route");
    }

    String alignHull(Entity vehicle, float heading, long now) {
        if (!Float.isFinite(heading) || now < nextAlign || !"ready".equals(MilitaryVehicles.movementStatus(vehicle))) return null;
        if (mobility == null) mobility = Mobility.read(vehicle);
        if (mobility == null || !mobility.pivot) return null;
        Pose actual = Pose.actual(vehicle);
        if (trafficAhead(vehicle, actual, PIVOT, heading)) {
            trafficBrakeTicks++;
            reason = "weapon-requested hull turn is blocked by traffic";
            return brake(vehicle, "yielding to traffic");
        }
        if (now >= alignProbe) {
            alignProbe = now + 4;
            float turn = MathHelper.clamp_float(angle(heading - actual.yaw), -12, 12);
            if (sweep(vehicle, actual, PIVOT, turn, mobility.pivotTravel(turn), null, null) == null) {
                nextAlign = now + 80;
                reason = "weapon-requested hull turn is obstructed";
                return null;
            }
        }
        if (destination != null) reset();
        reason = "weapon station requests hull angle";
        apply(vehicle, heading, PIVOT, 0);
        return "aligning hull for weapon";
    }

    void reset() {
        route.clear();
        avoid.clear();
        search = null;
        destination = null;
        nextPlan = nextProbe = retryAt = 0;
        failures = 0;
        recovering = false;
        trafficSince = -1;
        nextTrafficPlan = 0;
    }

    boolean blocked(long now) { return now < retryAt || failures > 0 && route.isEmpty(); }

    private boolean continuesThroughWaypoint(Maneuver current) {
        if (current.direction != FORWARD || route.size() < 2) return false;
        java.util.Iterator<Maneuver> points = route.iterator();
        points.next();
        Maneuver next = points.next();
        return next.direction == FORWARD && Math.abs(angle(next.end.yaw - current.end.yaw)) <= 18;
    }

    String debug(Entity vehicle) {
        return String.format(Locale.ROOT, "destination=%s route=%s remaining=%d heading=%.1f/%.1f input=%d speed=%.3f/%.3f blocks/tick reason=%s searches=%d nodes=%d trafficBrakeTicks=%d trafficReplans=%d incidentalImpacts=%d",
                destination, route, route.size(), requestedHeading, vehicle.rotationYaw, requestedDirection,
                requestedSpeed, Math.hypot(vehicle.motionX, vehicle.motionZ), reason,
                plannedSearches, expandedNodes, trafficBrakeTicks, trafficReplans, incidentalImpacts);
    }

    void incidentalImpact() { incidentalImpacts++; }

    private void fail(Entity vehicle, Pose actual, Maneuver failed, Vector3d station, long now, String cause) {
        avoid.put(cell(failed.end.x, failed.end.z), now + 180);
        route.clear();
        search = null;
        boolean tryReverse = !recovering && mobility.reverse && failed.direction != REVERSE;
        recovering = false;
        delay(now, cause);
        if (tryReverse && retryAt == 0) tryReverse(vehicle, actual, station, now);
    }

    private void tryReverse(Entity vehicle, Pose actual, Vector3d station, long now) {
        if (!mobility.reverse) return;
        Pose end = sweep(vehicle, actual, REVERSE, 0, 2.75, station, null);
        GroundVehicleTraffic.Snapshot traffic = GroundVehicleTraffic.nearby(vehicle, 3, true);
        if (end != null && !sweepsTraffic(traffic, actual, REVERSE, 0, 2.75, end.y)) {
            route.add(new Maneuver(actual, end, REVERSE, 0, 2.75));
            recovering = true;
            lastProgress = nextProbe = now;
            progressRemaining = Double.POSITIVE_INFINITY;
        }
    }

    private void delay(long now, String cause) {
        failures++;
        reason = cause;
        if (failures >= 3) {
            retryAt = now + Math.min(600, 60L * failures);
            nextPlan = retryAt;
        } else {
            retryAt = 0;
            nextPlan = Math.max(nextPlan, now + 8);
        }
    }

    private String brake(Entity vehicle, String status) {
        apply(vehicle, vehicle.rotationYaw, BRAKE, 0);
        return status;
    }

    private void apply(Entity vehicle, float heading, int direction, double speed) {
        requestedHeading = heading;
        requestedDirection = direction;
        requestedSpeed = direction == PIVOT ? 0 : speed;
        MilitaryVehicles.drivePose(vehicle, heading, direction, speed);
    }

    private boolean trafficAhead(Entity vehicle, Pose actual, int direction, float heading) {
        double speed = Math.hypot(vehicle.motionX, vehicle.motionZ);
        double stopping = GroundVehicleTraffic.stopDistance(speed, mobility.deceleration);
        GroundVehicleTraffic.Snapshot traffic = GroundVehicleTraffic.nearby(vehicle,
                Math.max(stopping, mobility.pivotTravel(180)), true);
        if (traffic.empty()) return false;
        if (speed > .045) {
            double drift = stopping - .45;
            double dx = vehicle.motionX / speed * drift, dz = vehicle.motionZ / speed * drift;
            double yaw = Math.toRadians(actual.yaw);
            boolean backing = direction == REVERSE && vehicle.motionX * -Math.sin(yaw) + vehicle.motionZ * Math.cos(yaw) < 0;
            int samples = Math.max(1, (int)Math.ceil(drift / .45));
            for (int i = 1; i <= samples; i++) {
                double fraction = (double)i / samples;
                if (traffic.blocked(actual.x + dx * fraction, actual.y, actual.z + dz * fraction, actual.yaw, backing)) return true;
            }
        }
        float turn = angle(heading - actual.yaw);
        if (direction == PIVOT || mobility.pivot && Math.abs(turn) > 22) {
            return sweepsTraffic(traffic, actual, PIVOT, turn, mobility.pivotTravel(turn), actual.y);
        }
        return sweepsTraffic(traffic, actual, direction, MathHelper.clamp_float(turn, -22, 22), stopping, actual.y);
    }

    private static boolean sweepsTraffic(GroundVehicleTraffic.Snapshot traffic, Pose source, int direction, float turn,
                                         double length, double targetY) {
        if (traffic.empty()) return false;
        int steps = Math.max(1, (int)Math.ceil((length + Math.abs(Math.toRadians(turn)) * traffic.radius()) / .45));
        boolean reversing = direction == REVERSE && Math.abs(turn) < 1;
        for (int i = 1; i <= steps; i++) {
            double fraction = (double)i / steps;
            Pose point = projected(source, direction, turn, length, fraction);
            if (traffic.blocked(point.x, source.y + (targetY - source.y) * fraction, point.z, point.yaw, reversing)) return true;
        }
        return false;
    }

    private final class Search {
        final Pose start;
        final Vector3d goal, station;
        final double arrival;
        final Mobility chassis;
        final double reverseLimit;
        final GroundVehicleTraffic.Snapshot traffic;
        final Map<Long, Double> terrain = new HashMap<>();
        final Map<Long, Node> visited = new HashMap<>();
        final PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(node -> node.cost + 1.3 * node.distance));
        final Node origin;
        Node best, solution;
        int expanded;
        boolean trafficRejected;

        Search(Entity vehicle, Pose start, Vector3d goal, double arrival, Vector3d station, Mobility chassis) {
            this.start = start;
            this.goal = goal;
            this.station = station == null ? null : new Vector3d(station);
            this.arrival = arrival;
            this.chassis = chassis;
            traffic = GroundVehicleTraffic.nearby(vehicle, 15, false);
            reverseLimit = failures == 0 ? 6 : 12;
            origin = new Node(start, null, null, 0, remaining(start), 0);
            best = origin;
            open.add(origin);
            visited.put(start.key(), origin);
        }

        boolean advance(Entity vehicle) {
            int limit = Math.min(MilitaryConfig.crewRouteNodes, expanded + SLICE);
            while (!open.isEmpty() && expanded < limit) {
                Node parent = open.poll();
                if (visited.get(parent.pose.key()) != parent) continue;
                expanded++;
                expandedNodes++;
                Pose pose = parent.pose;
                if (pose.distance(goal.x, goal.z) <= arrival && Math.abs(pose.y - goal.y) <= 2) {
                    solution = parent;
                    return true;
                }
                if (partialCost(parent) < partialCost(best)) best = parent;
                if (chassis.pivot) {
                    float angle = angle(bearing(pose.x, pose.z, goal.x, goal.z) - pose.yaw);
                    if (Math.abs(angle) > 7) add(vehicle, parent, PIVOT, angle, 0);
                    add(vehicle, parent, PIVOT, 45, 0);
                    add(vehicle, parent, PIVOT, -45, 0);
                }
                double step = chassis.pivot ? 3 : Math.max(3, Math.min(7, chassis.radius * .37));
                for (int direction = FORWARD; direction >= REVERSE; direction -= 2) {
                    if (direction == REVERSE && !chassis.reverse) break;
                    double straight = Math.min(8, pose.distance(goal.x, goal.z));
                    boolean longStep = straight > step + 1 && add(vehicle, parent, direction, 0, straight);
                    if (!longStep || chassis.pivot) add(vehicle, parent, direction, 0, step);
                    if (parent == origin) add(vehicle, parent, direction, 0, 1.55);
                    if (!chassis.pivot) {
                        float turn = (float)Math.toDegrees(step / chassis.radius);
                        add(vehicle, parent, direction, turn, step);
                        add(vehicle, parent, direction, -turn, step);
                        if (parent == origin) {
                            add(vehicle, parent, direction, turn * .5F, step * .5);
                            add(vehicle, parent, direction, -turn * .5F, step * .5);
                        }
                    }
                }
            }
            return expanded >= MilitaryConfig.crewRouteNodes || open.isEmpty();
        }

        private boolean add(Entity vehicle, Node parent, int direction, float turn, double length) {
            Pose source = parent.pose;
            if (direction == PIVOT) length = chassis.pivotTravel(turn);
            Pose horizontal = projected(source, direction, turn, length, 1);
            if (horizontal.distance(start.x, start.z) > HORIZON) return false;
            boolean parking = source.distance(goal.x, goal.z) <= 7;
            double backing = direction == REVERSE ? parent.backing + length : 0;
            if (direction == REVERSE && !parking && backing > reverseLimit) return false;
            Pose end = sweep(vehicle, source, direction, turn, length, station, terrain);
            if (end == null) return false;
            if (sweepsTraffic(traffic, source, direction, turn, length, end.y)) {
                trafficRejected = true;
                return false;
            }
            double cost = parent.cost + length + Math.abs(end.y - source.y) * .6 + Math.abs(turn) * .033;
            if (direction == REVERSE) {
                cost += length * (parking ? .65 : 1.5);
                if (!parking && (parent.maneuver == null || parent.maneuver.direction != REVERSE)) cost += 5;
            }
            if (parent.maneuver != null && parent.maneuver.direction * direction == -1) cost += 2.2;
            if (avoid.containsKey(cell(end.x, end.z))) cost += 18;
            Node seen = visited.get(end.key());
            if (seen != null && seen.cost <= cost) return true;
            Node child = new Node(end, parent, new Maneuver(source, end, direction, turn, length), cost, remaining(end), backing);
            visited.put(end.key(), child);
            open.add(child);
            return true;
        }

        private double remaining(Pose pose) {
            return pose.distance(goal.x, goal.z) + .85 * Math.abs(pose.y - goal.y);
        }

        private double partialCost(Node node) {
            if (chassis.pivot) return node.distance;
            float yaw = bearing(node.pose.x, node.pose.z, goal.x, goal.z);
            double turn = Math.toRadians(Math.abs(angle(yaw - node.pose.yaw))) * chassis.radius;
            return node.distance + Math.min(node.distance, turn);
        }

        void finish(ArrayDeque<Maneuver> path) {
            Node end = solution == null ? best : solution;
            if (end == origin || solution == null && partialCost(origin) - partialCost(end) < 1.2) return;
            for (Node current = end; current.parent != null; current = current.parent) path.addFirst(current.maneuver);
        }
    }

    private Pose sweep(Entity vehicle, Pose source, int direction, float turn, double length, Vector3d station,
                              Map<Long, Double> terrain) {
        int points = Math.max(1, (int)Math.ceil(Math.max(length / 1.25, Math.abs(turn) / 8)));
        double floor = source.y;
        Pose prior = source;
        for (int i = 1; i <= points; i++) {
            Pose pose = projected(source, direction, turn, length, (double)i / points);
            long key = pose.withHeight(floor).sampleKey();
            Double sampled = terrain == null ? null : terrain.get(key);
            if (sampled == null) {
                sampled = MilitaryVehicles.sampleTerrain(vehicle, pose.x, floor, pose.z, pose.yaw);
                if (terrain != null) terrain.put(key, sampled);
            }
            if (!Double.isFinite(sampled) || !inside(vehicle, station, prior, pose.x, sampled, pose.z)) return null;
            floor = sampled;
            prior = pose.withHeight(floor);
        }
        return prior;
    }

    private static Pose projected(Pose source, int direction, float turn, double length, double fraction) {
        double a = Math.toRadians(source.yaw), b = a + Math.toRadians(turn * fraction);
        double scale = (direction == REVERSE ? -1 : 1) * length * fraction;
        if (Math.abs(b - a) < .0001) return new Pose(source.x - Math.sin(a) * scale, source.y,
                source.z + Math.cos(a) * scale, source.yaw);
        return new Pose(source.x + scale * (Math.cos(b) - Math.cos(a)) / (b - a), source.y,
                source.z + scale * (Math.sin(b) - Math.sin(a)) / (b - a), angle(source.yaw + turn * (float)fraction));
    }

    private boolean inside(Entity vehicle, Vector3d station, Pose current, double x, double y, double z) {
        if (station != null && !MilitaryVehicles.inPatrolRegion(vehicle, x, z)) return false;
        return station == null || (Math.hypot(x - station.x, z - station.z) <= Math.max(leashRadius, current.distance(station.x, station.z)) + .05
                && Math.abs(y - station.y) <= Math.max(STATION_HEIGHT, Math.abs(current.y - station.y)) + .05);
    }

    private static float bearing(double fromX, double fromZ, double x, double z) {
        return (float)Math.toDegrees(Math.atan2(fromX - x, z - fromZ));
    }

    private static float angle(float yaw) { return MathHelper.wrapAngleTo180_float(yaw); }

    private static long cell(double x, double z) {
        return (MathHelper.floor_double(x / 2) & 0xffffffffL) << 32 | (MathHelper.floor_double(z / 2) & 0xffffffffL);
    }

    private static boolean reserve(Entity vehicle, long now) {
        SearchQueue queue = QUEUES.computeIfAbsent(vehicle.worldObj, ignored -> new SearchQueue());
        if (queue.tick != now) {
            queue.waiting.values().removeIf(tick -> now - tick > 1);
            queue.tick = now;
            queue.used = 0;
        }
        int id = vehicle.getEntityId();
        queue.waiting.put(id, now);
        if (queue.used >= MilitaryConfig.crewRoutesPerTick || queue.waiting.keySet().iterator().next() != id) return false;
        queue.waiting.remove(id);
        queue.used++;
        return true;
    }

    private static final class SearchQueue {
        final Map<Integer, Long> waiting = new LinkedHashMap<>();
        long tick = Long.MIN_VALUE;
        int used;
    }

    private static final class Mobility {
        final double radius, speed, deceleration, pivotRadius;
        final boolean pivot, reverse;

        Mobility(double[] profile, double deceleration, double pivotRadius) {
            radius = profile[0];
            pivot = profile[1] != 0;
            reverse = profile[2] != 0;
            speed = profile[3];
            this.deceleration = deceleration;
            this.pivotRadius = pivotRadius;
        }

        double pivotTravel(float turn) { return pivotRadius * Math.abs(Math.toRadians(turn)); }

        static Mobility read(Entity vehicle) {
            double[] profile = MilitaryVehicles.mobility(vehicle);
            return profile.length == 4 ? new Mobility(profile, MilitaryVehicles.brakingDeceleration(vehicle),
                    MilitaryVehicles.pivotRadius(vehicle)) : null;
        }
    }

    private static final class Node {
        final Pose pose;
        final Node parent;
        final Maneuver maneuver;
        final double cost, distance, backing;

        Node(Pose pose, Node parent, Maneuver maneuver, double cost, double distance, double backing) {
            this.pose = pose;
            this.parent = parent;
            this.maneuver = maneuver;
            this.cost = cost;
            this.distance = distance;
            this.backing = backing;
        }
    }

    private static final class Pose {
        final double x, y, z;
        final float yaw;

        Pose(double x, double y, double z, float yaw) { this.x = x; this.y = y; this.z = z; this.yaw = yaw; }
        static Pose actual(Entity vehicle) { return new Pose(vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ, vehicle.rotationYaw); }
        Pose withHeight(double y) { return new Pose(x, y, z, yaw); }
        double distance(double x, double z) { return Math.hypot(this.x - x, this.z - z); }
        long key() { return key(.75, .5, 15); }
        long sampleKey() { return key(4, 4, 6); }

        private long key(double horizontalScale, double verticalScale, double headingBin) {
            return (Math.round(x * horizontalScale) & 1023L) << 28 | (Math.round(z * horizontalScale) & 1023L) << 18
                    | (Math.round(y * verticalScale) & 4095L) << 6 | (Math.round(angle(yaw) / headingBin) & 63L);
        }
    }

    private static final class Maneuver {
        final Pose start, end;
        final int direction;
        final float turn;
        final double length;

        Maneuver(Pose start, Pose end, int direction, float turn, double length) {
            this.start = start;
            this.end = end;
            this.direction = direction;
            this.turn = turn;
            this.length = length;
        }

        double remaining(Pose actual) {
            return direction == PIVOT ? Math.abs(angle(end.yaw - actual.yaw)) : actual.distance(end.x, end.z);
        }

        boolean reached(Pose actual) {
            if (direction == PIVOT) return remaining(actual) < 4;
            double yaw = Math.toRadians(end.yaw);
            double beyond = direction * ((actual.x - end.x) * -Math.sin(yaw) + (actual.z - end.z) * Math.cos(yaw));
            return Math.abs(actual.y - end.y) < 1.8 && (remaining(actual) < .55 || beyond >= 0 && remaining(actual) < 1.1);
        }

        double deviation(Pose actual) {
            double dx = end.x - start.x, dz = end.z - start.z;
            double t = ((actual.x - start.x) * dx + (actual.z - start.z) * dz) / (dx * dx + dz * dz);
            t = Math.max(0, Math.min(1, t));
            return actual.distance(start.x + t * dx, start.z + t * dz);
        }

        float controlHeading(Pose actual, Mobility mobility) {
            if (direction == PIVOT) return end.yaw;
            double remaining = actual.distance(end.x, end.z);
            if (mobility.pivot || Math.abs(turn) < 1 || remaining < .85) {
                return angle(bearing(actual.x, actual.z, end.x, end.z) + (direction == REVERSE ? 180 : 0));
            }
            double fraction = Math.min(1, Math.max(.2, 1 - (remaining - Math.max(2.2, length * .48)) / length));
            Pose look = projected(start, direction, turn, length, fraction);
            return angle(bearing(actual.x, actual.z, look.x, look.z) + (direction == REVERSE ? 180 : 0));
        }

        Pose probe(Pose actual, Entity vehicle, float heading, Mobility mobility) {
            float error = angle(heading - actual.yaw);
            if (direction == PIVOT || mobility.pivot && Math.abs(error) > 22) {
                float turn = MathHelper.clamp_float(error, -12, 12);
                return projected(actual, PIVOT, turn, mobility.pivotTravel(turn), 1);
            }
            double speed = Math.hypot(vehicle.motionX, vehicle.motionZ);
            float turnAhead = MathHelper.clamp_float(error, -10, 10);
            if (speed > .09) {
                return new Pose(actual.x + vehicle.motionX * 7, actual.y, actual.z + vehicle.motionZ * 7,
                        angle(actual.yaw + turnAhead));
            }
            return projected(actual, direction, turnAhead, Math.min(.95, actual.distance(end.x, end.z)), 1);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%d:(%.1f,%.1f,%.1f/%.0f)", direction, end.x, end.y, end.z, end.yaw);
        }
    }
}
