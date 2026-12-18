package hmggvcmob.ai;

import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.MoveToPositionMng;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.military.EntityMilitaryUnit;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;

import javax.vecmath.Vector3d;

public class AIPlatoonMovement extends EntityAIBase {
    private final EntityLiving member;
    private final IPlatoonable unit;
    private final MoveToPositionMng movement;
    private boolean movingToFollow, catchingUp;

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
        if (position == null || movement.withdrawal().movingOffOrder()) {
            movement.stop();
            return;
        }
        PlatoonOBJ platoon = unit.getPlatoon();
        if (member instanceof EntityMilitaryUnit && platoon != null && platoon.getOrder() == PlatoonOrder.Follow
                && platoon.followingOnFoot()) {
            followPlayer(position, platoon.followingSprintingPlayer());
        } else {
            movingToFollow = catchingUp = false;
            movement.moveTo(position.x, position.y, position.z, .85);
        }
    }

    private void followPlayer(Vector3d position, boolean leaderSprinting) {
        double lag = Math.hypot(position.x - member.posX, position.z - member.posZ);
        boolean vertical = Math.abs(position.y - member.boundingBox.minY) >= 1.1 || movement.isClimbing();
        movingToFollow = vertical || lag > (movingToFollow ? .85 : 1.45);
        if (!movingToFollow) {
            catchingUp = false;
            movement.stop();
            return;
        }
        catchingUp = lag > (catchingUp ? 3.4 : 6.5);
        double pace = leaderSprinting || catchingUp ? .354 + .008 * Math.min(lag, 4.5)
                : .289 + .013 * Math.min(lag, 4.5);
        movement.moveToFollow(position.x, position.y, position.z, pace);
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
        movingToFollow = catchingUp = false;
        movement.stop();
    }
}
