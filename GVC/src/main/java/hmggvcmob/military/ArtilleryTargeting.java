package hmggvcmob.military;

import hmggvcmob.ai.CombatContacts.Contact;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.util.SquadSightings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Chooses a point from the station's recent Minecraft contacts and retains spatial aim across casualties. */
final class ArtilleryTargeting {
    private static final int MAX_CONTACTS = 24;
    private static final double MIN_SWITCH_GAIN = 1.2;
    private final Map<Double, Aim> patterns = new HashMap<>();
    private UUID operator;

    Vec3 choose(Entity vehicle, EntityMilitaryUnit rider, Collection<Contact> contacts,
                double radius, double range, long now) {
        if (!rider.getUniqueID().equals(operator)) {
            operator = rider.getUniqueID();
            patterns.clear();
        }
        Aim aim = patterns.computeIfAbsent(radius, ignored -> new Aim());
        if (now >= aim.refreshAt) {
            aim.refreshAt = now + 6;
            List<Contact> candidates = new ArrayList<>();
            for (Contact contact : contacts) {
                if (now - contact.observedAt >= SquadSightings.FRESH_TICKS) continue;
                Entity hostile = contact.resolveEntity(vehicle.worldObj);
                if (hostile != null && VehicleEngagement.permitted(rider, hostile, Double.POSITIVE_INFINITY, now)
                        && vehicle.getDistanceSq(contact.position.x, contact.position.y, contact.position.z) <= range * range) {
                    candidates.add(contact);
                }
            }
            candidates.sort(Comparator.comparingDouble(contact -> vehicle.getDistanceSq(contact.position.x, contact.position.y, contact.position.z)));
            if (candidates.size() > MAX_CONTACTS) candidates = candidates.subList(0, MAX_CONTACTS);
            choosePoint(vehicle, rider, candidates, aim, radius, now);
        }
        if (aim.point == null || now < aim.readyAt || !safe(vehicle, rider, aim.point, radius, now)) return null;
        return aim.point;
    }

    boolean acquiring(long now) {
        return patterns.values().stream().anyMatch(aim -> aim.point != null && now < aim.readyAt);
    }

    private void choosePoint(Entity vehicle, EntityMilitaryUnit rider, List<Contact> contacts, Aim aim, double radius, long now) {
        Vec3 former = aim.point;
        Scored best = new Scored();
        double radiusSq = radius * radius;
        for (int i = 0; i < contacts.size(); i++) {
            Contact first = contacts.get(i);
            consider(vehicle, rider, contacts, first.position.x, first.position.z, first.aimY, radius, now, best);
            for (int j = i + 1; j < contacts.size(); j++) {
                Contact second = contacts.get(j);
                double dx = first.position.x - second.position.x, dz = first.position.z - second.position.z;
                if (dx * dx + dz * dz > radiusSq * 4 || Math.abs(first.aimY - second.aimY) > radius) continue;
                consider(vehicle, rider, contacts, (first.position.x + second.position.x) * .5,
                        (first.position.z + second.position.z) * .5, (first.aimY + second.aimY) * .5, radius, now, best);
            }
        }
        if (former != null) {
            double previous = score(contacts, former.xCoord, former.yCoord, former.zCoord, radius);
            if (previous > 0 && !contacts.isEmpty() && previous + MIN_SWITCH_GAIN >= best.score
                    && safe(vehicle, rider, former, radius, now)) return;
        }
        aim.point = best.point;
        if (best.point != null && (former == null || former.squareDistanceTo(best.point) > radiusSq)) {
            TroopSkill skill = rider.troopSkill();
            aim.readyAt = now + skill.acquisitionTicks() + skill.settlingTicks();
        }
    }

    private static void consider(Entity vehicle, EntityMilitaryUnit rider, List<Contact> contacts, double x, double z,
                                 double y, double radius, long now, Scored best) {
        double score = score(contacts, x, y, z, radius);
        if (score <= best.score) return;
        int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z);
        if (MilitarySites.loadedChunk(vehicle.worldObj, bx >> 4, bz >> 4) == null) return;
        if (vehicle.worldObj.getBlock(bx, MathHelper.floor_double(y), bz).getMaterial().blocksMovement()) return;
        Vec3 point = Vec3.createVectorHelper(x, y, z);
        if (safe(vehicle, rider, point, radius, now)) {
            best.score = score;
            best.point = point;
        }
    }

    private static double score(List<Contact> contacts, double x, double y, double z, double radius) {
        double score = 0;
        for (Contact contact : contacts) {
            double dx = x - contact.position.x, dy = y - contact.aimY, dz = z - contact.position.z;
            double distance = (dx * dx + dy * dy + dz * dz) / (radius * radius);
            if (distance <= 1) score += 1 + .75 * (1 - distance);
        }
        return score;
    }

    private static boolean safe(Entity vehicle, EntityMilitaryUnit rider, Vec3 point, double radius, long now) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(point.xCoord - radius, point.yCoord - radius, point.zCoord - radius,
                point.xCoord + radius, point.yCoord + radius, point.zCoord + radius);
        for (Object entry : vehicle.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, area)) {
            EntityLivingBase nearby = (EntityLivingBase)entry;
            if (!nearby.isEntityAlive() || !(nearby instanceof EntityPlayer || nearby instanceof IGVCmob)
                    || nearby.getDistanceSq(point.xCoord, point.yCoord, point.zCoord) > radius * radius) continue;
            Entity target = MilitaryVehicles.combatTarget(nearby);
            if (target == vehicle || !VehicleEngagement.permitted(rider, target, Double.POSITIVE_INFINITY, now)) return false;
        }
        return true;
    }

    private static final class Aim {
        Vec3 point;
        long refreshAt, readyAt;
    }

    private static final class Scored {
        Vec3 point;
        double score;
    }
}
