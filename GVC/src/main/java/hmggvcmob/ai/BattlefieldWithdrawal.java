package hmggvcmob.ai;

import handmadeguns.entity.IFF;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import javax.vecmath.Vector3d;

/** Transient server-side movement decisions for infantry and occupied ground vehicles. */
public final class BattlefieldWithdrawal {
    public interface Ground {
        double surface(double x, double y, double z, float yaw);
    }

    private static final int[] ANGLES = {0, -45, 45, -90, 90, -135, 135, 180};
    private static final int[] FOOT_LEVELS = {0, 1, -1, 2, -2, -3};
    private int attackerId = -1;
    private long underFireUntil, fleeUntil, nextChoice, goalSince;
    private Vector3d goal, rejected;
    private boolean active, regrouping;

    public void hit(EntityLivingBase source, long now) {
        if (attackerId != source.getEntityId() || now >= underFireUntil) {
            goal = rejected = null;
            nextChoice = now;
            regrouping = false;
        }
        attackerId = source.getEntityId();
        underFireUntil = now + 140;
    }

    public EntityLivingBase recentAttacker(World world) {
        return world.getTotalWorldTime() < underFireUntil ? resolveAttacker(world) : null;
    }

    private EntityLivingBase resolveAttacker(World world) {
        Entity entity = attackerId < 0 ? null : world.getEntityByID(attackerId);
        return entity instanceof EntityLivingBase && entity.isEntityAlive() ? (EntityLivingBase)entity : null;
    }

    public boolean movingOffOrder() { return active; }
    public boolean fleeing(long now) { return now < fleeUntil; }
    public String state(long now) { return fleeing(now) ? "routing" : regrouping ? "regrouping" : "seeking cover"; }

    public void update(Entity mover, EntityLiving officer, EntityLivingBase sharedThreat, boolean routed,
                       Vector3d defense, double defenseRadius, double arrival, boolean blocked, Ground ground) {
        World world = mover.worldObj;
        long now = world.getTotalWorldTime();
        EntityLivingBase threat = recentAttacker(world);
        if (threat == null && routed) threat = sharedThreat;
        if (routed && loaded(world, threat)) {
            attackerId = threat.getEntityId();
            if (now >= fleeUntil) {
                goal = rejected = null;
                nextChoice = now;
                regrouping = false;
            }
            fleeUntil = Math.max(fleeUntil, now + 60);
        }
        boolean flee = fleeing(now);
        if (!loaded(world, threat) && flee) threat = resolveAttacker(world);
        if (!loaded(world, threat) || threat.getDistanceSqToEntity(mover) > 96 * 96) {
            active = flee;
            goal = null;
            regrouping = false;
            if (!flee) attackerId = -1;
            return;
        }
        if (flee) defense = null;
        boolean sheltered = sheltered(mover, threat, mover.posX, mover.boundingBox.minY, mover.posZ);
        if (goal != null && (blocked && now - goalSince >= 45 || regrouping && !sheltered)) {
            rejected = goal;
            goal = null;
        }
        if (goal != null && mover.getDistanceSq(goal.x, goal.y + mover.posY - mover.boundingBox.minY, goal.z)
                <= arrival * arrival) {
            if (!sheltered) rejected = goal;
            goal = null;
        }
        if (goal == null && now >= nextChoice) {
            nextChoice = now + 24 + (mover.getEntityId() & 7);
            regrouping = sheltered && defense == null;
            if (regrouping) goal = regroup(mover, officer, threat, arrival, ground, now);
            else if (!sheltered) goal = cover(mover, threat, defense, defenseRadius, arrival, flee, ground);
            goalSince = now;
        }
        active = goal != null || flee || sheltered;
    }

    public Vector3d goal() { return goal; }

    private Vector3d cover(Entity mover, EntityLivingBase threat, Vector3d defense, double defenseRadius,
                           double arrival, boolean flee, Ground ground) {
        double away = Math.atan2(mover.posZ - threat.posZ, mover.posX - threat.posX);
        double floor = mover.boundingBox.minY;
        boolean underRoof = defense != null && mover instanceof EntityLiving
                && roofAbove(mover.worldObj, defense.x, defense.y, defense.z);
        Vector3d fallback = null;
        double fallbackDistance = -1;
        for (int ring = 1; ring <= 2; ring++) {
            double radius = (defense == null || arrival > 1 ? Math.max(4, arrival + 2) : 2) * ring;
            for (int angle : ANGLES) {
                if (flee && Math.abs(angle) > 100) continue;
                double direction = away + Math.toRadians(angle);
                double x = mover.posX + Math.cos(direction) * radius;
                double z = mover.posZ + Math.sin(direction) * radius;
                if ((defense != null && Math.hypot(x - defense.x, z - defense.z) > defenseRadius) || rejected(x, z, arrival)) continue;
                double y = ground.surface(x, floor, z, (float)Math.toDegrees(direction - Math.PI / 2));
                if (!Double.isFinite(y) || (defense != null && Math.abs(y - defense.y) > 1.1)) continue;
                if (underRoof && (!roofAbove(mover.worldObj, x, y, z)
                        || !roofAbove(mover.worldObj, (x + defense.x) * .5, (y + defense.y) * .5, (z + defense.z) * .5))) continue;
                if (sheltered(mover, threat, x, y, z)) return new Vector3d(x, y, z);
                double distance = threat.getDistanceSq(x, y, z);
                if (defense == null && distance > fallbackDistance && distance > threat.getDistanceSqToEntity(mover) + 4) {
                    fallback = new Vector3d(x, y, z);
                    fallbackDistance = distance;
                }
            }
        }
        return fallback;
    }

    private Vector3d regroup(Entity mover, EntityLiving officer, EntityLivingBase threat, double arrival, Ground ground, long now) {
        double nearest = 26 * 26;
        Vector3d choice = null;
        double spacing = Math.max(2.3, arrival + 1.5);
        for (Object entry : mover.worldObj.getEntitiesWithinAABB(EntityLiving.class, mover.boundingBox.expand(26, 7, 26))) {
            EntityLiving ally = (EntityLiving)entry;
            if (ally == officer || !(ally instanceof IPlatoonable) || !ally.isEntityAlive() || ally.ridingEntity != null
                    || !((IFF)officer).is_this_entity_friend(ally) || ally.getHealth() <= ally.getMaxHealth() * .25F) continue;
            PlatoonOBJ platoon = ((IPlatoonable)ally).getPlatoon();
            if (platoon != null && platoon.isRouting(now)) continue;
            double dx = mover.posX - ally.posX, dz = mover.posZ - ally.posZ;
            double distance = dx * dx + dz * dz;
            if (distance <= spacing * spacing) {
                if (sheltered(mover, threat, ally.posX, ally.boundingBox.minY, ally.posZ)) return null;
                continue;
            }
            if (distance >= nearest) continue;
            double step = spacing / Math.sqrt(distance);
            double x = ally.posX + dx * step, z = ally.posZ + dz * step;
            if (rejected(x, z, arrival)) continue;
            double y = ground.surface(x, ally.boundingBox.minY, z, (float)Math.toDegrees(Math.atan2(dx, -dz)));
            if (!Double.isFinite(y) || !sheltered(mover, threat, x, y, z)) continue;
            if (!sheltered(mover, threat, (x + mover.posX) * .5, (y + mover.boundingBox.minY) * .5,
                    (z + mover.posZ) * .5)) continue;
            nearest = distance;
            choice = new Vector3d(x, y, z);
        }
        return choice;
    }

    private boolean rejected(double x, double z, double arrival) {
        return rejected != null && Math.hypot(x - rejected.x, z - rejected.z) <= Math.max(1.5, arrival);
    }

    private static boolean loaded(World world, Entity entity) {
        return entity != null && entity.isEntityAlive() && entity.worldObj == world && world.getEntityByID(entity.getEntityId()) == entity;
    }

    private static boolean sheltered(Entity mover, EntityLivingBase threat, double x, double y, double z) {
        double top = mover.boundingBox.maxY - mover.boundingBox.minY;
        return blocked(mover.worldObj, threat, x, y + Math.max(.7, top * .90), z)
                && blocked(mover.worldObj, threat, x, y + Math.max(.35, top * .45), z);
    }

    private static boolean blocked(World world, EntityLivingBase threat, double x, double y, double z) {
        int x1 = MathHelper.floor_double(threat.posX), z1 = MathHelper.floor_double(threat.posZ);
        int x2 = MathHelper.floor_double(x), z2 = MathHelper.floor_double(z);
        if (!world.checkChunksExist(Math.min(x1, x2), 0, Math.min(z1, z2), Math.max(x1, x2), 0, Math.max(z1, z2))) return false;
        return world.func_147447_a(Vec3.createVectorHelper(threat.posX, threat.posY + threat.getEyeHeight(), threat.posZ),
                Vec3.createVectorHelper(x, y, z), false, true, false) != null;
    }

    private static boolean roofAbove(World world, double x, double y, double z) {
        int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z), foot = MathHelper.floor_double(y);
        if (!world.blockExists(bx, foot, bz)) return false;
        for (int height = 2; height <= 6 && foot + height < world.getActualHeight(); height++) {
            if (world.getBlock(bx, foot + height, bz).isNormalCube()) return true;
        }
        return false;
    }

    public static double infantrySurface(EntityLiving unit, double x, double y, double z) {
        World world = unit.worldObj;
        int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z), baseline = MathHelper.floor_double(y);
        if (!world.checkChunksExist(bx - 1, baseline, bz - 1, bx + 1, baseline, bz + 1)) return Double.NaN;
        for (int offset : FOOT_LEVELS) {
            int foot = baseline + offset;
            if (foot < 1 || foot + unit.height >= world.getActualHeight()
                    || !World.doesBlockHaveSolidTopSurface(world, bx, foot - 1, bz)) continue;
            AxisAlignedBB box = unit.boundingBox.getOffsetBoundingBox(x - unit.posX, foot - unit.boundingBox.minY, z - unit.posZ);
            if (!world.isAnyLiquid(box) && world.func_147461_a(box).isEmpty()) return foot;
        }
        return Double.NaN;
    }
}
