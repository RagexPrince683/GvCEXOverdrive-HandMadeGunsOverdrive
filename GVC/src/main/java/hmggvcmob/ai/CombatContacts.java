package hmggvcmob.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

import javax.vecmath.Vector3d;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** A bounded knowledge record owned by one server-side observer. */
public final class CombatContacts {
    private static final int LIMIT = 96;
    private final Map<Integer, Contact> known = new LinkedHashMap<>();
    private String lastRemoval = "none";
    private int lastRemovedId = -1;

    public Contact see(Entity observer, Entity target, Entity body, long now) {
        Contact contact = entry(target);
        if (!contact.local) contact.visibleSince = now;
        contact.local = true;
        contact.lastSeen = now;
        contact.update(body.posX, body.boundingBox.minY, body.posZ,
                observer.getEntityId(), now, false);
        contact.aimY = (body.boundingBox.minY + body.boundingBox.maxY) * .5;
        return contact;
    }

    public void report(Entity target, int source, double x, double y, double z, long observedAt) {
        Contact contact = entry(target);
        if (!contact.local && observedAt > contact.observedAt) {
            contact.update(x, y, z, source, observedAt, true);
            contact.aimY = y + .85;
        }
    }

    public void loseSight(int id) {
        Contact contact = known.get(id);
        if (contact != null) contact.local = false;
    }

    public Contact get(Entity entity) {
        Contact contact = entity == null ? null : known.get(entity.getEntityId());
        return contact != null && contact.identity.equals(entity.getUniqueID()) ? contact : null;
    }

    public Collection<Contact> entries() { return known.values(); }
    public String lastRemoval() { return lastRemovedId + "/" + lastRemoval; }

    public void prune(World world, long now, int memory, Predicate<EntityLivingBase> eligible) {
        pruneEntities(world, now, memory, target -> target instanceof EntityLivingBase && eligible.test((EntityLivingBase)target));
    }

    public void pruneEntities(World world, long now, int memory, Predicate<Entity> eligible) {
        Iterator<Contact> entries = known.values().iterator();
        while (entries.hasNext()) {
            Contact contact = entries.next();
            Entity target = contact.resolveEntity(world);
            boolean allowed = target != null && eligible.test(target);
            if (!allowed || now - contact.observedAt >= memory) {
                lastRemovedId = contact.id;
                lastRemoval = target == null ? "dead or unloaded" : !allowed ? "ineligible" : "expired";
                entries.remove();
            } else if (now - contact.lastSeen > 15) {
                contact.local = false;
            }
        }
    }

    private Contact entry(Entity target) {
        Contact contact = get(target);
        if (contact != null) return contact;
        if (known.size() >= LIMIT && !known.containsKey(target.getEntityId())) {
            Contact oldest = null;
            for (Contact candidate : known.values()) {
                if (oldest == null || candidate.observedAt < oldest.observedAt) oldest = candidate;
            }
            if (oldest != null) {
                known.remove(oldest.id);
                lastRemovedId = oldest.id;
                lastRemoval = "contact capacity";
            }
        }
        contact = new Contact(target);
        known.put(contact.id, contact);
        return contact;
    }

    public static final class Contact {
        public final int id;
        private final UUID identity;
        public final Vector3d position = new Vector3d();
        public int source;
        public double aimY;
        public long observedAt = Long.MIN_VALUE / 2, lastSeen = Long.MIN_VALUE / 2, visibleSince;
        public boolean local, reported;

        private Contact(Entity entity) {
            id = entity.getEntityId();
            identity = entity.getUniqueID();
        }

        private void update(double x, double y, double z, int source, long tick, boolean reported) {
            position.set(x, y, z);
            this.source = source;
            this.observedAt = tick;
            this.reported = reported;
        }

        public EntityLivingBase resolve(World world) {
            Entity entry = resolveEntity(world);
            return entry instanceof EntityLivingBase ? (EntityLivingBase)entry : null;
        }

        public Entity resolveEntity(World world) {
            Entity entry = world.getEntityByID(id);
            return entry != null && entry.isEntityAlive() && identity.equals(entry.getUniqueID()) ? entry : null;
        }
    }
}
