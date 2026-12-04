package hmggvcmob.military;

import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.ai.CombatContacts.Contact;
import hmggvcmob.entity.util.SquadSightings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/** Each occupied weapon station runs independently from the driver and reports its native result. */
final class VehicleEngagement {
    private String status = "scanning";
    private Result primary = Result.NO_WEAPON;
    private float hullHeading = Float.NaN;
    private long blockedSince, lastShot = -1;

    void update(Entity vehicle, EntityMilitaryUnit[] stations, VehiclePerception perception,
                Contact contact, int modes, int indirect, boolean ceaseFire, boolean fleeing, long now) {
        StringBuilder detail = null;
        Result best = Result.NO_WEAPON;
        float heading = Float.NaN;
        boolean suppressed = modes == 0 || ceaseFire || fleeing;
        for (int seat = 0; seat < stations.length; seat++) {
            EntityMilitaryUnit unit = stations[seat];
            if (unit == null || unit.isGroundPassenger()) continue;
            Contact observed = perception.stationContact(seat);
            Entity target = observed == null ? null : observed.resolveEntity(vehicle.worldObj);
            boolean hull = MilitaryVehicles.isCombatVehicle(target);
            if (hull && !MilitaryVehicles.liveCombatVehicle(target)) target = null;
            if (target == null) {
                MilitaryVehicles.scanStation(vehicle, unit);
                continue;
            }
            if (detail == null) detail = new StringBuilder();
            else detail.append(", ");
            detail.append(seat).append(" target=").append(observed.id).append(' ');
            if (suppressed || !permitted(unit, target, Double.POSITIVE_INFINITY, now)) {
                MilitaryVehicles.trackStation(vehicle, unit, observed);
                detail.append("tracking, fire withheld");
                continue;
            }
            int available = modes;
            boolean local = observed.local && observed.source == unit.getEntityId();
            boolean positionApi = MilitaryVehicles.indirectPositionApi();
            if (!local) {
                boolean fresh = now - observed.observedAt < SquadSightings.FRESH_TICKS;
                if (fresh && !positionApi) {
                    Entity body = MilitaryVehicles.combatBody(target);
                    fresh = Math.abs(body.boundingBox.minY - observed.position.y) <= 1.5
                            && body.getDistanceSq(observed.position.x, body.posY, observed.position.z) <= 2.25;
                }
                available &= fresh ? indirect : 0;
            }
            if (available == 0) {
                MilitaryVehicles.trackStation(vehicle, unit, observed);
                if (contact != null && observed.id == contact.id && Result.LINE.priority > best.priority) best = Result.LINE;
                detail.append("tracking last observation");
                continue;
            }
            String nativeStatus = !local && positionApi
                    ? MilitaryVehicles.operateIndirectAt(vehicle, new Entity[]{unit}, observed.position.x, observed.aimY, observed.position.z)
                    : MilitaryVehicles.operateStation(vehicle, unit, target, available);
            Result result = Result.read(nativeStatus);
            perception.outcome(seat, observed, result, now);
            if (result == Result.FIRED) lastShot = now;
            if (contact != null && observed.id == contact.id && result.priority > best.priority) {
                best = result;
                heading = result == Result.YAW ? readHeading(nativeStatus) : Float.NaN;
            }
            if (result == Result.NO_WEAPON) MilitaryVehicles.trackStation(vehicle, unit, observed);
            detail.append(nativeStatus);
        }
        if (best.positional() != primary.positional()) blockedSince = now;
        primary = best;
        hullHeading = heading;
        status = ceaseFire ? "cease fire" : fleeing ? "crew retreating" : modes == 0 ? "weapons disabled"
                : detail == null ? (contact == null ? "scanning" : "observing, no valid firing contact") : detail.toString();
    }

    static boolean permitted(EntityMilitaryUnit unit, Entity target, double infantryRange, long now) {
        if (unit.getPlatoon().ceasesFire() || unit.getPlatoon().isRouting(now)
                || target instanceof EntityLivingBase && unit.getMoveToPositionMng().isDisengagedFrom((EntityLivingBase)target)) return false;
        if (MilitaryVehicles.isCombatVehicle(target)) {
            return MilitaryVehicles.liveCombatVehicle(target) && MilitaryVehicles.hostileVehicle(unit, target);
        }
        // Infantry formation and site movement radii don't limit the reach of a mounted weapon.
        return target instanceof EntityLivingBase && AIInfantryTarget.valid(unit, (EntityLivingBase)target, infantryRange);
    }

    String status() { return status; }
    long lastShot() { return lastShot; }
    Result primary() { return primary; }
    float hullHeading() { return hullHeading; }
    boolean needsPosition(long now) { return primary.positional() && now - blockedSince >= 8; }

    private static float readHeading(String status) {
        int value = status.lastIndexOf(" hull=");
        if (value < 0) return Float.NaN;
        try {
            return Float.parseFloat(status.substring(value + 6));
        } catch (NumberFormatException malformed) {
            return Float.NaN;
        }
    }

    enum Result {
        NO_WEAPON(0), RANGE(1), LINE(2), ARC(2), PITCH(3), YAW(3), AIMING(4),
        WAITING(5), FIRED(6);

        final int priority;

        Result(int priority) { this.priority = priority; }

        boolean positional() { return priority >= RANGE.priority && priority <= YAW.priority; }

        static Result read(String value) {
            if (value.startsWith("fired ")) return FIRED;
            if (value.startsWith("aiming ")) return AIMING;
            if (value.startsWith("out of range ")) return RANGE;
            if (value.startsWith("blocked ")) return LINE;
            if (value.startsWith("no arc ")) return ARC;
            if (value.startsWith("outside pitch ")) return PITCH;
            if (value.startsWith("outside yaw ")) return YAW;
            if (value.startsWith("cooldown ") || value.startsWith("acquiring ") || value.startsWith("reloading ")
                    || value.startsWith("switching ") || value.startsWith("guiding ")
                    || value.startsWith("native trigger rejected ")) return WAITING;
            return NO_WEAPON;
        }
    }
}
