package hmggvcmob.entity.navigation;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityMoveHelper;
import net.minecraft.util.MathHelper;

/** Follows real waypoint heights while vanilla retains responsibility for collision and gravity. */
final class NpcMoveHelper extends EntityMoveHelper {
    private final EntityLiving npc;
    private final NpcPathNavigate navigation;
    private boolean pending, floating;
    private double x, y, z, speed;

    NpcMoveHelper(EntityLiving npc, NpcPathNavigate navigation) {
        super(npc);
        this.npc = npc;
        this.navigation = navigation;
    }

    @Override public void setMoveTo(double x, double y, double z, double speed) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.speed = speed;
        pending = true;
    }

    @Override public boolean isUpdating() { return pending; }
    @Override public double getSpeed() { return speed; }

    void floatAtSurface() { floating = true; }

    @Override public void onUpdateMoveHelper() {
        npc.setMoveForward(0);
        boolean floatWithoutPath = floating;
        floating = false;
        if (!pending) {
            if (floatWithoutPath && !npc.onGround) npc.getJumpHelper().setJumping();
            return;
        }
        pending = false;
        if (speed <= 0) return;
        double dx = x - npc.posX, dy = y - npc.boundingBox.minY, dz = z - npc.posZ;
        double horizontal = dx * dx + dz * dz;
        if (horizontal > .0025) {
            float yaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - 90F;
            npc.rotationYaw += MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(yaw - npc.rotationYaw), -40F, 40F);
            npc.setAIMoveSpeed((float)(speed * npc.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue()));
        }
        if (npc.isInWater()) {
            // Vanilla applies water drag and gravity after this steering update.
            npc.motionY = MathHelper.clamp_double(dy * .32 + .026, -.12, .30);
        } else if (npc.onGround && dy > npc.stepHeight + .035 && horizontal < 1.04) {
            npc.getJumpHelper().setJumping();
            navigation.jumped();
        }
    }
}
