package hmggvcmob.military;

import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.ai.CombatContacts.Contact;
import hmggvcmob.entity.util.SquadSightings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import java.util.HashMap;
import java.util.Map;

/** Each occupied weapon station runs independently from the driver and reports its native result. */
final class VehicleEngagement {
    private String status = "scanning";
    private Result primary = Result.NO_WEAPON;
    private float hullHeading = Float.NaN;
    private long blockedSince, lastShot = -1;
    private final Map<Integer, StationAim> aim = new HashMap<>();
    private final Map<Integer, ArtilleryTargeting> artillery = new HashMap<>();

    void update(Entity vehicle, EntityMilitaryUnit[] stations, VehiclePerception perception,
                Contact contact, int modes, int indirect, boolean ceaseFire, boolean fleeing, long now) {
        StringBuilder detail = null;
        Result best = Result.NO_WEAPON;
        float heading = Float.NaN;
        boolean suppressed = modes == 0 || ceaseFire || fleeing;
        boolean groupFire = (modes & indirect) != 0 && MilitaryVehicles.indirectGroupApi(vehicle);
        if (suppressed || !groupFire) artillery.clear();
        for (int seat = 0; seat < stations.length; seat++) {
            EntityMilitaryUnit unit = stations[seat];
            if (unit == null || unit.isGroundPassenger()) {
                aim.remove(seat);
                artillery.remove(seat);
                continue;
            }
            if (groupFire && !suppressed) {
                ArtilleryTargeting fire = artillery.computeIfAbsent(seat, ignored -> new ArtilleryTargeting());
                java.util.Collection<Contact> known = perception.contacts(seat);
                String nativeStatus = MilitaryVehicles.operateIndirectGroup(vehicle, unit,
                        (radius, range) -> fire.choose(vehicle, unit, known, radius, range, now));
                Result result = fire.acquiring(now) ? Result.WAITING : Result.read(nativeStatus);
                if (result != Result.NO_WEAPON) {
                    if (detail == null) detail = new StringBuilder();
                    else detail.append(", ");
                    detail.append(seat).append(' ').append(fire.acquiring(now) ? "acquiring group" : nativeStatus);
                    if (result == Result.FIRED) lastShot = now;
                    if (result.priority > best.priority) {
                        best = result;
                        heading = result == Result.YAW ? readHeading(nativeStatus) : Float.NaN;
                    }
                    continue;
                }
            }
            Contact observed = perception.stationContact(seat);
            Entity target = observed == null ? null : observed.resolveEntity(vehicle.worldObj);
            boolean hull = MilitaryVehicles.isCombatVehicle(target);
            if (hull && !MilitaryVehicles.liveCombatVehicle(target)) target = null;
            if (target == null) {
                aim.remove(seat);
                MilitaryVehicles.scanStation(vehicle, unit);
                continue;
            }
            if (detail == null) detail = new StringBuilder();
            else detail.append(", ");
            detail.append(seat).append(" target=").append(observed.id).append(' ');
            if (suppressed || !permitted(unit, target, Double.POSITIVE_INFINITY, now)) {
                aim.remove(seat);
                MilitaryVehicles.trackStation(vehicle, unit, observed);
                detail.append("tracking, fire withheld");
                continue;
            }
            int available = groupFire ? modes & ~indirect : modes;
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
                StationAim previous = aim.get(seat);
                if (previous != null) previous.lostSight = true;
                MilitaryVehicles.trackStation(vehicle, unit, observed);
                if (contact != null && observed.id == contact.id && Result.LINE.priority > best.priority) best = Result.LINE;
                detail.append("tracking last observation");
                continue;
            }
            StationAim station = aim.get(seat);
            if (station == null || station.operator != unit || station.target != target || station.local != local
                    || station.lostSight || local && station.visibleSince != observed.visibleSince) {
                TroopSkill skill = unit.troopSkill();
                boolean reacquiring = station != null && station.operator == unit && station.target == target && local;
                station = new StationAim(unit, target, local, observed.visibleSince, now + (reacquiring ? skill.reacquisitionTicks()
                        : skill.acquisitionTicks() + skill.settlingTicks()));
                aim.put(seat, station);
            }
            if (now < station.readyAt) {
                MilitaryVehicles.trackStation(vehicle, unit, observed);
                detail.append("acquiring contact");
                continue;
            }
            String nativeStatus = !local && positionApi
                    ? MilitaryVehicles.operateIndirectAt(vehicle, new Entity[]{unit}, observed.position.x, observed.aimY, observed.position.z)
                    : MilitaryVehicles.operateStation(vehicle, unit, target, available, station.error(vehicle, now));
            Result result = Result.read(nativeStatus);
            perception.outcome(seat, observed, result, now);
            if (result == Result.FIRED) {
                lastShot = now;
                station.recoil = Math.min(2, station.recoil + unit.troopSkill().sway * .18);
            }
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

    private static final class StationAim {
        final EntityMilitaryUnit operator;
        final Entity target;
        final boolean local;
        final long visibleSince, readyAt;
        boolean lostSight;
        private long nextSample;
        private double yaw, pitch, sampleYaw, samplePitch, recoil;

        StationAim(EntityMilitaryUnit operator, Entity target, boolean local, long visibleSince, long readyAt) {
            this.operator = operator;
            this.target = target;
            this.local = local;
            this.visibleSince = visibleSince;
            this.readyAt = readyAt;
        }

        int error(Entity vehicle, long now) {
            TroopSkill skill = operator.troopSkill();
            if (now >= nextSample) {
                nextSample = now + 14 + operator.getRNG().nextInt(12);
                sampleYaw = operator.getRNG().nextDouble() * 2 - 1;
                samplePitch = operator.getRNG().nextDouble() - .5;
            }
            yaw += (sampleYaw - yaw) * .13;
            pitch += (samplePitch - pitch) * .13;
            recoil *= skill.recoilRetention;
            double speed = Math.hypot(vehicle.posX - vehicle.prevPosX, vehicle.posZ - vehicle.prevPosZ)
                    + Math.hypot(target.posX - target.prevPosX, target.posZ - target.prevPosZ);
            double distance = Math.sqrt(vehicle.getDistanceSqToEntity(target));
            double error = skill.sway * .48 * Math.min(1.55, .55 + distance / 150)
                    * (1 + Math.min(1, speed * 3) * skill.movementError);
            int yawError = MathHelper.floor_double(yaw * error * MilitaryConfig.skillAimScale * 16 + .5);
            int pitchError = MathHelper.floor_double((pitch * error - recoil) * MilitaryConfig.skillAimScale * 16 + .5);
            return (yawError << 16) | (pitchError & 0xFFFF);
        }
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
