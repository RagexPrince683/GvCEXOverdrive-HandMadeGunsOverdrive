package hmggvcmob.ai;

import hmggvcmob.entity.IGVCmob;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.MathHelper;

import javax.vecmath.Vector3d;

/** The sight direction and the direction HMG reads at the trigger share this point. */
public final class InfantryAim {
    private InfantryAim() {}

    public static void apply(EntityLiving shooter) {
        Vector3d aim = ((IGVCmob)shooter).getAimPos();
        if (aim == null) return;
        double x = aim.x - shooter.posX, z = aim.z - shooter.posZ;
        double y = aim.y - (shooter.posY + shooter.getEyeHeight());
        float yaw = (float)Math.toDegrees(Math.atan2(-x, z));
        shooter.rotationYawHead += MathHelper.wrapAngleTo180_float(yaw - shooter.rotationYawHead);
        shooter.rotationPitch = (float)-Math.toDegrees(Math.atan2(y, Math.hypot(x, z)));
    }
}
