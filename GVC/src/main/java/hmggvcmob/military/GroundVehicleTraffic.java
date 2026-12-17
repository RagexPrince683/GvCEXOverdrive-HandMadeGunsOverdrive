package hmggvcmob.military;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import java.util.ArrayList;
import java.util.List;

/** Local traffic used by the route planner and the driver, independently of terrain geometry. */
final class GroundVehicleTraffic {
    private static final double MARGIN = .4;
    private static final double MAX_BRAKING_LOOKAHEAD = 16;

    private GroundVehicleTraffic() {}

    static double stopDistance(double speed, double deceleration) {
        return Math.min(MAX_BRAKING_LOOKAHEAD, .65 + speed * 2 + speed * speed / (2 * deceleration));
    }

    static double safeSpeed(double deceleration) {
        return Math.sqrt(2 * deceleration * 9);
    }

    static Snapshot nearby(Entity vehicle, double reach, boolean predictMotion) {
        double range = MilitaryVehicles.clearanceRadius(vehicle) + reach + 5;
        AxisAlignedBB search = vehicle.boundingBox.expand(range, 3, range);
        EntityMilitaryUnit driver = MilitaryVehicles.trafficDriver(vehicle);
        List entities = vehicle.worldObj.getEntitiesWithinAABBExcludingEntity(vehicle, search,
                entity -> MilitaryVehicles.trafficObstacle(vehicle, driver, entity));
        List<AxisAlignedBB> obstacles = new ArrayList<>(entities.size());
        for (Object entry : entities) {
            Entity entity = (Entity)entry;
            double ticks = predictMotion ? 5 : 0;
            double dx = MathHelper.clamp_double(entity.motionX * ticks, -2.5, 2.5);
            double dz = MathHelper.clamp_double(entity.motionZ * ticks, -2.5, 2.5);
            if (MilitaryVehicles.isCombatVehicle(entity)) {
                for (AxisAlignedBB part : MilitaryVehicles.impactVolumes(entity)) obstacles.add(part.addCoord(dx, 0, dz));
            } else {
                obstacles.add(entity.boundingBox.addCoord(dx, 0, dz));
            }
        }
        return new Snapshot(vehicle, obstacles);
    }

    static final class Snapshot {
        private final double originX, originY, originZ;
        private final float originYaw;
        private final List<AxisAlignedBB> obstacles;
        private final AxisAlignedBB[] volumes;
        private final double radius;

        Snapshot(Entity vehicle, List<AxisAlignedBB> obstacles) {
            this.obstacles = obstacles;
            originX = vehicle.posX;
            originY = vehicle.boundingBox.minY;
            originZ = vehicle.posZ;
            originYaw = vehicle.rotationYaw;
            volumes = obstacles.isEmpty() ? new AxisAlignedBB[0] : MilitaryVehicles.impactVolumes(vehicle);
            double maximum = 0;
            for (int i = 0; i < volumes.length; i++) {
                AxisAlignedBB part = volumes[i];
                // Some native boxes retain their vehicle. A search snapshot can outlive the entity.
                if (part.getClass() != AxisAlignedBB.class) {
                    volumes[i] = AxisAlignedBB.getBoundingBox(part.minX, part.minY, part.minZ, part.maxX, part.maxY, part.maxZ);
                }
                maximum = Math.max(maximum, Math.hypot(Math.max(Math.abs(part.minX - originX), Math.abs(part.maxX - originX)),
                        Math.max(Math.abs(part.minZ - originZ), Math.abs(part.maxZ - originZ))));
            }
            radius = maximum;
        }

        boolean empty() { return obstacles.isEmpty(); }

        double radius() { return radius; }

        boolean blocked(double x, double y, double z, float yaw, boolean backingAway) {
            if (empty()) return false;
            double extent = radius() + MARGIN;
            double delta = Math.toRadians(MathHelper.wrapAngleTo180_float(yaw - originYaw));
            double sin = Math.sin(delta), cos = Math.cos(delta);
            for (AxisAlignedBB obstacle : obstacles) {
                if (obstacle.minX > x + extent || obstacle.maxX < x - extent
                        || obstacle.minZ > z + extent || obstacle.maxZ < z - extent) continue;
                for (int i = 0; i < volumes.length; i++) {
                    AxisAlignedBB part = volumes[i];
                    if (obstacle.maxY < y + part.minY - originY - .45 || obstacle.minY > y + part.maxY - originY + .45) continue;
                    double halfX = (obstacle.maxX - obstacle.minX) * .5, halfZ = (obstacle.maxZ - obstacle.minZ) * .5;
                    double cx = obstacle.minX + halfX, cz = obstacle.minZ + halfZ;
                    double width = (part.maxX - part.minX) * .5, length = (part.maxZ - part.minZ) * .5;
                    double ox = part.minX + width - originX, oz = part.minZ + length - originZ;
                    double dx = cx - x - (i == 0 ? ox : ox * cos - oz * sin);
                    double dz = cz - z - (i == 0 ? oz : ox * sin + oz * cos);
                    if (!overlaps(dx, dz, halfX, halfZ, width + MARGIN, length + MARGIN,
                            i == 0 ? 0 : sin, i == 0 ? 1 : cos)) continue;
                    // Permit reversing out of an existing overlap only while every overlapping part moves away.
                    double beforeX = cx - originX - ox, beforeZ = cz - originZ - oz;
                    if (backingAway && overlaps(beforeX, beforeZ, halfX, halfZ, width + MARGIN, length + MARGIN, 0, 1)
                            && dx * dx + dz * dz > beforeX * beforeX + beforeZ * beforeZ) continue;
                    return true;
                }
            }
            return false;
        }
    }

    private static boolean overlaps(double x, double z, double halfX, double halfZ, double width, double length,
                                    double sin, double cos) {
        double absSin = Math.abs(sin), absCos = Math.abs(cos);
        return Math.abs(x) < halfX + width * absCos + length * absSin
                && Math.abs(z) < halfZ + width * absSin + length * absCos
                && Math.abs(x * cos + z * sin) < width + halfX * absCos + halfZ * absSin
                && Math.abs(z * cos - x * sin) < length + halfX * absSin + halfZ * absCos;
    }
}
