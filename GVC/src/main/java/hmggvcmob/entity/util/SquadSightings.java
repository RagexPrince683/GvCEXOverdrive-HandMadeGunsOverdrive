package hmggvcmob.entity.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.military.MilitaryConfig;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Recent, local observations. Reports are transient and never write another member's target. */
public final class SquadSightings {
    private static final int CAPACITY = 64;
    public static final int FRESH_TICKS = 45;
    private final List<Report> reports = new ArrayList<>();

    void observe(EntityLiving source, EntityLivingBase target, Entity position) {
        long now = source.worldObj.getTotalWorldTime();
        int slot = -1;
        for (int i = 0; i < reports.size(); i++) {
            Report report = reports.get(i);
            if (report.source == source.getEntityId() && report.target == target.getEntityId()) {
                slot = i;
                break;
            }
        }
        if (slot >= 0) reports.remove(slot);
        else if (reports.size() == CAPACITY) reports.remove(0);
        reports.add(new Report(source, target, position, now));
    }

    List<Report> nearby(EntityLiving receiver, PlatoonOBJ squad) {
        World world = receiver.worldObj;
        long now = world.getTotalWorldTime();
        int range = MilitaryConfig.squadSightRange;
        List<Report> nearby = new ArrayList<>();
        Iterator<Report> iterator = reports.iterator();
        while (iterator.hasNext()) {
            Report report = iterator.next();
            Entity observer = world.getEntityByID(report.source);
            if (now - report.tick >= FRESH_TICKS || report.resolve(world) == null || !(observer instanceof IPlatoonable)
                    || !observer.isEntityAlive() || !report.sourceUuid.equals(observer.getUniqueID())
                    || ((IPlatoonable)observer).getPlatoon() != squad) {
                iterator.remove();
            } else if (range > 0 && report.source != receiver.getEntityId()
                    && receiver.getDistanceSq(report.sourceX, report.sourceY, report.sourceZ) <= range * range) {
                nearby.add(report);
            }
        }
        return nearby;
    }

    public static final class Report {
        public final int source, target;
        public final long tick;
        public final double x, y, z;
        private final UUID sourceUuid, targetUuid;
        private final double sourceX, sourceY, sourceZ;

        Report(EntityLiving observer, EntityLivingBase contact, Entity position, long tick) {
            source = observer.getEntityId();
            sourceUuid = observer.getUniqueID();
            target = contact.getEntityId();
            targetUuid = contact.getUniqueID();
            sourceX = observer.posX;
            sourceY = observer.posY;
            sourceZ = observer.posZ;
            x = position.posX;
            y = position.boundingBox.minY;
            z = position.posZ;
            this.tick = tick;
        }

        public EntityLivingBase resolve(World world) {
            Entity entity = world.getEntityByID(target);
            return entity instanceof EntityLivingBase && entity.isEntityAlive() && targetUuid.equals(entity.getUniqueID())
                    ? (EntityLivingBase)entity : null;
        }
    }
}
