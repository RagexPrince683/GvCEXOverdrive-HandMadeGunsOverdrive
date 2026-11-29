package hmggvcmob.ai;

import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.MoveToPositionMng;
import hmggvcmob.entity.util.PlatoonOrder;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;

import javax.vecmath.Vector3d;

public class AIPlatoonMovement extends EntityAIBase {
    private final EntityLiving member;
    private final IPlatoonable unit;
    private final MoveToPositionMng movement;

    public AIPlatoonMovement(EntityLiving member) {
        this.member = member;
        unit = (IPlatoonable)member;
        movement = ((IGVCmob)member).getMoveToPositionMng();
        setMutexBits(1);
    }

    @Override
    public boolean shouldExecute() {
        return unit.getPlatoon() != null && member.ridingEntity == null && member.getAttackTarget() == null;
    }

    @Override
    public void startExecuting() {
        member.getNavigator().clearPathEntity();
    }

    @Override
    public void updateTask() {
        Vector3d position = unit.getMoveToPos();
        if (movement.withdrawal().movingOffOrder()) movement.stop();
        else movement.moveTo(position.x, position.y, position.z, 0.85);
    }

    /** Returns true if the current order already owns movement during combat. */
    public static boolean followOrderInCombat(EntityLiving member, MoveToPositionMng movement) {
        if (movement.withdrawal().movingOffOrder()) {
            movement.stop();
            return true;
        }
        IPlatoonable unit = (IPlatoonable)member;
        if (unit.getPlatoon() == null || unit.getPlatoon().getOrder() == PlatoonOrder.Attack) return false;
        PlatoonOrder order = unit.getPlatoon().getOrder();
        if (order == PlatoonOrder.Defend || !order.holdsPosition()) {
            Vector3d position = unit.getMoveToPos();
            movement.moveTo(position.x, position.y, position.z, .85);
        } else movement.stop();
        return true;
    }

    @Override
    public void resetTask() {
        movement.stop();
    }
}
