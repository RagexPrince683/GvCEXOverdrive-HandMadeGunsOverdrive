package hmggvcmob.military;

import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.ai.CombatContacts;
import hmggvcmob.ai.CombatContacts.Contact;
import hmggvcmob.ai.ContactSweep;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.SquadSightings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Station knowledge survives changes in sight, weapon readiness and action target. */
final class VehiclePerception {
    private int[] candidates = new int[0], hulls = new int[0];
    private final List<Relay> relays = new ArrayList<>();
    private Observer[] observers = new Observer[0];
    private long nextQuery = Long.MIN_VALUE;
    private Contact primary;
    private long tick;

    Contact update(Entity vehicle, PlatoonOBJ squad, EntityMilitaryUnit[] stations, double range, int modes, long now) {
        tick = now;
        if (observers.length != stations.length) observers = new Observer[stations.length];
        EntityMilitaryUnit representative = null;
        for (int i = 0; i < stations.length; i++) {
            EntityMilitaryUnit unit = stations[i];
            if (unit == null) observers[i] = null;
            else {
                if (representative == null && !unit.isGroundPassenger()) representative = unit;
                if (observers[i] == null || !observers[i].identity.equals(unit.getUniqueID())) {
                    observers[i] = new Observer(unit.getUniqueID(), now + (unit.getEntityId() & 3));
                }
            }
        }
        if (representative == null) return primary = null;
        Class<? extends Entity> hullType = MilitaryVehicles.combatVehicleClass();
        double vehicleRange = hullType == null ? range : MilitaryVehicles.vehicleAwareness(vehicle, range);
        if (now >= nextQuery) {
            nextQuery = now + MilitaryConfig.crewDecisionInterval + (vehicle.getEntityId() & 3);
            candidates = ContactSweep.snapshot(vehicle, range, (int)Math.min(range, 128));
            if (hullType != null) hulls = ContactSweep.snapshot(vehicle, vehicleRange, 128, hullType);
            collectRelays(vehicle, representative, range);
        }
        Entity marked = MilitaryVehicles.combatTarget(squad.designatedContact(vehicle.worldObj));
        Entity threat = MilitaryVehicles.combatTarget(squad.recentThreat(vehicle.worldObj));
        Contact best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < observers.length; i++) {
            Observer observer = observers[i];
            if (observer == null) continue;
            EntityMilitaryUnit unit = stations[i];
            PlatoonOBJ formation = unit.getPlatoon();
            if (formation == null) continue;
            boolean passenger = unit.isGroundPassenger();
            Entity designated = passenger ? MilitaryVehicles.combatTarget(formation.designatedContact(vehicle.worldObj)) : marked;
            Entity attacker = passenger ? MilitaryVehicles.combatTarget(formation.recentThreat(vehicle.worldObj)) : threat;
            if (now >= observer.nextScan) {
                observer.nextScan = now + MilitaryConfig.crewSightInterval;
                observer.scan(vehicle, unit, formation, designated, attacker, range, vehicleRange, hullType, passenger ? 0 : modes, now);
            }
            Contact contact = observer.action;
            if (passenger || contact == null || contact.resolveEntity(vehicle.worldObj) == null) continue;
            double score = rank(vehicle, contact, marked, threat, now) + (observer.effective ? 42 : 0)
                    + (primary != null && primary.id == contact.id ? 8 : 0);
            if (score > bestScore) {
                best = contact;
                bestScore = score;
            }
        }
        return primary = best;
    }

    Contact stationContact(int seat) {
        Observer observer = observers[seat];
        return observer == null ? null : observer.action;
    }

    java.util.Collection<Contact> contacts(int seat) {
        Observer observer = observers[seat];
        return observer == null ? java.util.Collections.emptyList() : observer.contacts.entries();
    }

    void outcome(int seat, Contact contact, VehicleEngagement.Result result, long now) {
        Observer observer = observers[seat];
        if (observer == null || observer.action != contact) return;
        if (result == VehicleEngagement.Result.FIRED) {
            observer.failedTarget = -1;
        } else if (result == VehicleEngagement.Result.NO_WEAPON || result.positional()) {
            if (observer.failedTarget != contact.id) {
                observer.failedTarget = contact.id;
                observer.failedSince = now;
            }
        } else {
            observer.failedTarget = -1;
        }
    }

    String status() {
        StringBuilder out = new StringBuilder("discovered=").append(candidates.length).append(" hulls=").append(hulls.length)
                .append(" discovery<=").append(MilitaryConfig.crewDecisionInterval + 3)
                .append(" sweep=").append(MilitaryConfig.crewSightInterval).append("t");
        if (primary != null) out.append(" primary=").append(describe(primary));
        for (int i = 0; i < observers.length; i++) {
            Observer observer = observers[i];
            if (observer == null) continue;
            out.append(" seat").append(i).append(" known=").append(observer.contacts.entries().size())
                    .append(" lastRemoval=").append(observer.contacts.lastRemoval())
                    .append(" ").append(observer.sweep.status()).append(" hullSweep=").append(observer.hullSweep.status())
                    .append(" priorityChecks=").append(observer.priorityChecks)
                    .append(" lastRejection=").append(observer.rejectedId).append('/').append(observer.rejection)
                    .append(" lastOpticalRejection=").append(observer.opticalRejection);
            if (observer.action != null) out.append(" action=").append(describe(observer.action));
        }
        return out.toString();
    }

    private String describe(Contact contact) {
        return contact.id + "/" + (contact.local ? "visible" : contact.reported ? "reported" : "last seen")
                + "/source=" + contact.source + "/age=" + (tick - contact.observedAt) + "/position=" + contact.position;
    }

    static boolean valid(Entity vehicle, EntityMilitaryUnit observer, Entity target, double infantryRange, double vehicleRange) {
        if (MilitaryVehicles.isCombatVehicle(target)) {
            return target != vehicle && target.worldObj == vehicle.worldObj
                    && vehicle.getDistanceSqToEntity(target) <= vehicleRange * vehicleRange
                    && MilitaryVehicles.liveCombatVehicle(target) && MilitaryVehicles.hostileVehicle(observer, target);
        }
        return target instanceof EntityLivingBase && AIInfantryTarget.valid(observer, (EntityLivingBase)target, infantryRange)
                && MilitaryVehicles.vehicleOf(target.ridingEntity) != vehicle;
    }

    private static boolean ordinary(EntityMilitaryUnit unit, Entity target) {
        return MilitaryVehicles.isCombatVehicle(target)
                || target instanceof EntityLivingBase && AIInfantryTarget.isOrdinaryTarget(unit, (EntityLivingBase)target);
    }

    private static double rank(Entity vehicle, Contact contact, Entity marked, Entity threat, long now) {
        return (marked != null && contact.id == marked.getEntityId() ? 240 : 0)
                + (threat != null && contact.id == threat.getEntityId() ? 45 : 0)
                + (contact.local ? 100 : contact.reported ? 20 : 0)
                - Math.sqrt(vehicle.getDistanceSq(contact.position.x, contact.position.y, contact.position.z)) * .18
                - (now - contact.observedAt) * .16;
    }

    private void collectRelays(Entity vehicle, EntityMilitaryUnit representative, double range) {
        relays.clear();
        int relayRange = MilitaryConfig.crewRelayRange;
        if (relayRange == 0) return;
        for (int id : ContactSweep.snapshot(vehicle, relayRange, 24)) {
            Entity entity = vehicle.worldObj.getEntityByID(id);
            if (!(entity instanceof EntityMilitaryUnit) || entity.ridingEntity != null
                    || entity.getDistanceSqToEntity(vehicle) > relayRange * relayRange) continue;
            EntityMilitaryUnit scout = (EntityMilitaryUnit)entity;
            EntityLivingBase target = scout.getAttackTarget();
            if (scout.isEntityAlive() && representative.faction().equals(scout.faction())
                    && Objects.equals(representative.owner(), scout.owner()) && valid(vehicle, representative, target, range, range)
                    && AIInfantryTarget.hasSight(scout, target)) {
                relays.add(new Relay(target, scout, MilitaryVehicles.combatBody(target), tick));
                if (relays.size() == 4) break;
            }
        }
    }

    private final class Observer {
        final UUID identity;
        final CombatContacts contacts = new CombatContacts();
        final ContactSweep sweep = new ContactSweep(), hullSweep = new ContactSweep();
        Contact action;
        boolean effective, singleCheckOnHull;
        long nextScan, nextSelect, failedSince;
        int failedTarget = -1, rejectedId = -1, opticalRejection = -1, priorityChecks;
        String rejection = "none";

        Observer(UUID identity, long nextScan) {
            this.identity = identity;
            this.nextScan = nextScan;
        }

        void scan(Entity vehicle, EntityMilitaryUnit unit, PlatoonOBJ formation, Entity marked, Entity threat,
                  double range, double vehicleRange, Class<? extends Entity> hullType, int modes, long now) {
            Entity current = action == null ? null : action.resolveEntity(vehicle.worldObj);
            double retention = vehicleRange + Math.min(32, vehicleRange * .1);
            priorityChecks = check(vehicle, unit, formation, current, range, retention, now) ? 1 : 0;
            if (marked != current && check(vehicle, unit, formation, marked, range, vehicleRange, now)) priorityChecks++;
            if (threat != current && threat != marked && check(vehicle, unit, formation, threat, range, vehicleRange, now)) priorityChecks++;
            if (!unit.isPotionActive(Potion.blindness)) {
                int checks = MilitaryConfig.crewSightChecks;
                int hullChecks = hulls.length <= 1 ? 0 : candidates.length <= 1 ? checks : (checks + 1) / 2;
                if (checks == 1 && hullChecks == 1 && candidates.length > 1 && singleCheckOnHull) hullChecks = 0;
                singleCheckOnHull = hullChecks > 0;
                if (hullChecks > 0) {
                    hullSweep.advance(vehicle, hulls, hullChecks, hullType, target -> target != current
                            && target != marked && target != threat && check(vehicle, unit, formation, target, range, vehicleRange, now));
                }
                sweep.advance(vehicle, candidates, checks - hullChecks, target -> {
                    if (target == current || target == marked || target == threat || MilitaryVehicles.combatTarget(target) != target) return false;
                    if (!ordinary(unit, target)) return reject(target, "not an ordinary hostile");
                    return check(vehicle, unit, formation, target, range, vehicleRange, now);
                });
            }
            if (now >= nextSelect || !valid(vehicle, unit, current, range, retention)) {
                nextSelect = now + 8;
                for (SquadSightings.Report report : formation.nearbySightings(unit)) {
                    Entity target = MilitaryVehicles.combatTarget(report.resolve(vehicle.worldObj));
                    if (valid(vehicle, unit, target, range, vehicleRange)
                            && (target == marked || target == threat || ordinary(unit, target))) {
                        contacts.report(target, report.source, report.x, report.y, report.z, report.tick);
                    }
                }
                for (Relay relay : relays) {
                    Entity target = MilitaryVehicles.combatTarget(relay.resolve(vehicle));
                    if (valid(vehicle, unit, target, range, vehicleRange)) {
                        contacts.report(target, relay.source, relay.x, relay.y, relay.z, relay.tick);
                    }
                }
                contacts.pruneEntities(vehicle.worldObj, now, MilitaryConfig.contactMemory,
                        target -> valid(vehicle, unit, target, range, retention)
                                && (target == marked || target == threat || ordinary(unit, target)));
                choose(vehicle, unit, marked, threat, modes, now);
            }
        }

        private boolean check(Entity vehicle, EntityMilitaryUnit unit, PlatoonOBJ squad, Entity target,
                              double range, double vehicleRange, long now) {
            if (target == null) return false;
            if (!valid(vehicle, unit, target, range, vehicleRange)) return reject(target, "invalid, friendly, mounted here, or out of range");
            if (unit.isPotionActive(Potion.blindness) || !MilitaryVehicles.recognizes(vehicle, unit, target)) {
                opticalRejection = target.getEntityId();
                reject(target, "optical contact unavailable");
                contacts.loseSight(target.getEntityId());
            } else {
                CombatContacts.Contact previous = contacts.get(target);
                Entity body = MilitaryVehicles.combatBody(target);
                if (target instanceof EntityLivingBase && (previous == null || now - previous.lastSeen >= 4)) {
                    squad.observe(unit, (EntityLivingBase)target, body);
                }
                contacts.see(unit, target, body, now);
            }
            return true;
        }

        private boolean reject(Entity target, String reason) {
            rejectedId = target.getEntityId();
            rejection = reason;
            return false;
        }

        private void choose(Entity vehicle, EntityMilitaryUnit unit, Entity marked, Entity threat, int modes, long now) {
            Contact best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            // The ledger remains equipment-independent. Only a short action shortlist calls native weapon selection.
            Contact[] shortlist = new Contact[4];
            double[] scores = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
            for (Contact contact : contacts.entries()) {
                double score = rank(vehicle, contact, marked, threat, now) + (action == contact ? 12 : 0);
                if (contact.id == failedTarget && now - failedSince > 25 && contact.local) score -= 45;
                for (int i = 0; i < shortlist.length; i++) {
                    if (score <= scores[i]) continue;
                    for (int j = shortlist.length - 1; j > i; j--) {
                        shortlist[j] = shortlist[j - 1];
                        scores[j] = scores[j - 1];
                    }
                    shortlist[i] = contact;
                    scores[i] = score;
                    break;
                }
            }
            effective = false;
            for (int i = 0; i < shortlist.length && shortlist[i] != null; i++) {
                Contact contact = shortlist[i];
                Entity candidate = contact.resolveEntity(vehicle.worldObj);
                boolean usable = modes != 0 && contact.local && candidate != null
                        && VehicleEngagement.permitted(unit, candidate, Double.POSITIVE_INFINITY, now)
                        && MilitaryVehicles.stationCanEngage(vehicle, unit, candidate, modes);
                double score = scores[i] + (usable ? 160 : 0);
                if (score > bestScore) {
                    best = contact;
                    bestScore = score;
                    effective = usable;
                }
            }
            action = best;
        }
    }

    private static final class Relay {
        final int target, source;
        final UUID targetIdentity, sourceIdentity;
        final double x, y, z;
        final long tick;

        Relay(EntityLivingBase target, Entity reporter, Entity body, long tick) {
            this.target = target.getEntityId();
            source = reporter.getEntityId();
            targetIdentity = target.getUniqueID();
            sourceIdentity = reporter.getUniqueID();
            x = body.posX;
            y = body.boundingBox.minY;
            z = body.posZ;
            this.tick = tick;
        }

        EntityLivingBase resolve(Entity vehicle) {
            Entity observer = vehicle.worldObj.getEntityByID(source);
            Entity entity = vehicle.worldObj.getEntityByID(target);
            return observer != null && observer.isEntityAlive() && sourceIdentity.equals(observer.getUniqueID())
                    && entity instanceof EntityLivingBase && targetIdentity.equals(entity.getUniqueID()) ? (EntityLivingBase)entity : null;
        }
    }
}
