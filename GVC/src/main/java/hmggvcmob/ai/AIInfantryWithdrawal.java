package hmggvcmob.ai;

import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.MoveToPositionMng;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

import javax.vecmath.Vector3d;

public final class AIInfantryWithdrawal extends EntityAIBase {
    private final EntityLiving soldier;
    private final MoveToPositionMng movement;
    private final BattlefieldWithdrawal withdrawal;
    private final BattlefieldWithdrawal.Ground ground;

    public AIInfantryWithdrawal(EntityLiving soldier) {
        this.soldier = soldier;
        movement = ((IGVCmob)soldier).getMoveToPositionMng();
        withdrawal = movement.withdrawal();
        ground = (x, y, z, yaw) -> BattlefieldWithdrawal.infantrySurface(soldier, x, y, z);
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!soldier.isEntityAlive() || soldier.ridingEntity != null) return false;
        long now = soldier.worldObj.getTotalWorldTime();
        IPlatoonable unit = (IPlatoonable)soldier;
        PlatoonOBJ squad = unit.getPlatoon();
        EntityLivingBase shared = squad == null ? null : squad.recentThreat(soldier.worldObj);
        boolean routed = squad != null && squad.isRouting(now) || soldier.getHealth() <= soldier.getMaxHealth() * .22F;
        if (routed && shared == null) shared = soldier.getAttackTarget();
        Vector3d defense = squad != null && squad.getOrder().holdsPosition() ? unit.getMoveToPos() : null;
        withdrawal.update(soldier, soldier, shared, routed, defense, 4.5, 1, movement.isBlocked(), ground);
        return withdrawal.goal() != null || withdrawal.fleeing(now);
    }

    @Override
    public void startExecuting() {
        movement.stop();
        soldier.getNavigator().clearPathEntity();
    }

    @Override
    public void updateTask() {
        long now = soldier.worldObj.getTotalWorldTime();
        if (withdrawal.fleeing(now)) soldier.setAttackTarget(null);
        Vector3d goal = withdrawal.goal();
        if (goal == null) movement.stop();
        else movement.moveTo(goal.x, goal.y, goal.z, withdrawal.fleeing(now) ? 1.15 : 1.05);
    }

    @Override
    public void resetTask() { movement.stop(); }
}
