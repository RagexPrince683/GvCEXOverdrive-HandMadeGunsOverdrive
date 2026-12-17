package hmggvcmob.ai;

import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.MathHelper;

/** Low-priority look control for unengaged infantry, independent of their movement order. */
public final class AIInfantryObservation extends EntityAIBase {
    private final EntityLiving soldier;
    private int nextGlance, glances;
    private float offset, pitch, targetPitch;

    public AIInfantryObservation(EntityLiving soldier) {
        this.soldier = soldier;
        setMutexBits(2);
    }

    @Override public boolean shouldExecute() {
        return soldier.isEntityAlive() && soldier.ridingEntity == null && soldier.getAttackTarget() == null;
    }

    @Override public void startExecuting() {
        int variation = soldier.getUniqueID().hashCode();
        nextGlance = soldier.ticksExisted + 8 + (variation & 31);
        offset = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(
                soldier.rotationYawHead - soldier.renderYawOffset), -40, 40);
        pitch = targetPitch = 0;
    }

    @Override public void updateTask() {
        int tick = soldier.ticksExisted;
        if (tick >= nextGlance) {
            // Use an independent sequence so glances do not consume the combat RNG.
            int variation = soldier.getUniqueID().hashCode() * 1664525 + (++glances) * 1013904223;
            boolean centered = (variation >>> 24 & 3) == 0;
            offset = centered ? (variation >>> 16 & 15) - 7
                    : sector(variation) * (23 + (variation >>> 19 & 15));
            targetPitch = (variation >>> 12 & 7) - 3;
            nextGlance = tick + 28 + (variation >>> 7 & 31);
        }
        pitch += (targetPitch - pitch) * .16F;
        double yaw = Math.toRadians(soldier.renderYawOffset + offset);
        soldier.getLookHelper().setLookPosition(soldier.posX - Math.sin(yaw) * 8,
                soldier.posY + soldier.getEyeHeight() - Math.tan(Math.toRadians(pitch)) * 8,
                soldier.posZ + Math.cos(yaw) * 8, 2.5F, 8F);
    }

    private int sector(int variation) {
        PlatoonOBJ squad = ((IPlatoonable)soldier).getPlatoon();
        EntityLiving leader = squad == null || squad.leader == null ? null : squad.leader.entity;
        if (leader != null && leader != soldier && leader.worldObj == soldier.worldObj) {
            double heading = Math.toRadians(leader.renderYawOffset);
            double lateral = (leader.posX - soldier.posX) * Math.cos(heading)
                    + (leader.posZ - soldier.posZ) * Math.sin(heading);
            if (Math.abs(lateral) > 1 && (variation >>> 17 & 3) != 0) return lateral > 0 ? 1 : -1;
        }
        return (variation >>> 30 & 1) == 0 ? 1 : -1;
    }
}
