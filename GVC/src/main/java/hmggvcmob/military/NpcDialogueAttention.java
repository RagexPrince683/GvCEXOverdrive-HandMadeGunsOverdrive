package hmggvcmob.military;

import com.glowingfederal.uqe.api.QuestDialogueAPI;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.Map;
import java.util.WeakHashMap;

final class NpcDialogueAttention {
    private static final Map<EntityLiving, Session> SESSIONS = new WeakHashMap<>();

    private NpcDialogueAttention() {}

    static void addTask(EntityLiving npc, int priority) {
        if (npc.worldObj.isRemote) return;
        npc.tasks.addTask(priority, new AttentionTask(npc));
    }

    static void clear() {
        SESSIONS.clear();
    }

    static boolean acquire(EntityPlayerMP player, EntityLiving npc) {
        Session session = SESSIONS.get(npc);
        if (session != null && isActive(npc, session)) return session.player == player;
        SESSIONS.remove(npc);
        if (!eligible(player, npc)) return false;
        SESSIONS.put(npc, new Session(player));
        return true;
    }

    static void bind(EntityPlayerMP player, EntityLiving npc, java.util.UUID token) {
        Session session = SESSIONS.get(npc);
        if (session != null && session.player == player) session.token = token;
    }

    static boolean engaged(EntityLiving npc) {
        Session session = SESSIONS.get(npc);
        return session != null && isActive(npc, session) && !threatened(npc);
    }

    private static EntityPlayerMP player(EntityLiving npc) {
        Session session = SESSIONS.get(npc);
        if (session == null) return null;
        if (!isActive(npc, session) || threatened(npc)) {
            SESSIONS.remove(npc);
            return null;
        }
        return session.player;
    }

    private static boolean eligible(EntityPlayerMP player, EntityLiving npc) {
        return player.isEntityAlive() && npc.isEntityAlive() && player.worldObj == npc.worldObj
                && player.worldObj.playerEntities.contains(player) && player.getDistanceSqToEntity(npc) <= 64
                && player.canEntityBeSeen(npc);
    }

    private static boolean isActive(EntityLiving npc, Session session) {
        return session.token != null && eligible(session.player, npc)
                && QuestDialogueAPI.isOpen(session.player, session.token);
    }

    private static boolean threatened(EntityLiving npc) {
        return npc.getAttackTarget() != null || npc.isBurning()
                || npc instanceof EntityCivilian && ((EntityCivilian)npc).inDanger();
    }

    private static final class Session {
        final EntityPlayerMP player;
        java.util.UUID token;

        Session(EntityPlayerMP player) { this.player = player; }
    }

    private static final class AttentionTask extends EntityAIBase {
        private final EntityLiving npc;
        private EntityPlayerMP player;

        AttentionTask(EntityLiving npc) {
            this.npc = npc;
            setMutexBits(3);
        }

        @Override public boolean shouldExecute() {
            player = player(npc);
            return player != null;
        }

        @Override public boolean continueExecuting() {
            player = player(npc);
            return player != null;
        }

        @Override public void startExecuting() {
            npc.getNavigator().clearPathEntity();
        }

        @Override public void updateTask() {
            player = player(npc);
            if (player == null) return;
            float yaw = (float)(Math.atan2(player.posZ - npc.posZ, player.posX - npc.posX) * 180.0D / Math.PI) - 90.0F;
            npc.rotationYaw = npc.renderYawOffset = npc.rotationYawHead = yaw;
            npc.getLookHelper().setLookPositionWithEntity(player, 30.0F, 30.0F);
        }

        @Override public void resetTask() {
            player = null;
        }
    }
}
