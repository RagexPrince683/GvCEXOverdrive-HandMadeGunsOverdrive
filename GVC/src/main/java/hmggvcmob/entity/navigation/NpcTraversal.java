package hmggvcmob.entity.navigation;

import cpw.mods.fml.common.Loader;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.nbt.NBTTagCompound;

/** Optional Combatives low pose for mobs; vanilla entity metadata owns NPC synchronization. */
public final class NpcTraversal {
    private static final int WATCHER = 19;
    private static final String SAVE_KEY = "GvcTraversalPose";
    public static final int STAND = 0, SWIM = 1, CRAWL = 2;

    private NpcTraversal() { }

    public static void register(EntityLiving npc) {
        npc.getDataWatcher().addObject(WATCHER, (byte)STAND);
    }

    public static boolean enabled() { return Combatives.AVAILABLE; }

    public static int mode(Entity npc) {
        return npc instanceof EntityLiving && ((EntityLiving)npc).getNavigator() instanceof NpcPathNavigate
                ? npc.getDataWatcher().getWatchableObjectByte(WATCHER) : STAND;
    }

    static void set(EntityLiving npc, int pose) {
        npc.getDataWatcher().updateObject(WATCHER, (byte)pose);
    }

    public static boolean low(Entity npc) { return mode(npc) != STAND; }

    public static boolean swimming(Entity npc) { return mode(npc) == SWIM && npc.ridingEntity == null; }

    public static float eye(Entity npc, float standing) {
        return low(npc) ? Combatives.GEOMETRY[1] : standing;
    }

    static float height(float standing) { return Math.min(standing, Combatives.GEOMETRY[0]); }

    public static void updateDimensions(EntityLiving npc) {
        if (npc.getNavigator() instanceof NpcPathNavigate) ((NpcPathNavigate)npc.getNavigator()).dimensions();
    }

    public static boolean probeLowWater(EntityLiving npc) {
        // The stock .4-inward probe is taller than a lowered .6 body, so it may miss water entirely.
        boolean wet = npc.worldObj.handleMaterialAcceleration(npc.boundingBox.contract(.001, .20, .001), Material.water, npc);
        if (wet) {
            npc.fallDistance = 0;
            npc.extinguish();
        }
        return wet;
    }

    public static void write(EntityLiving npc, NBTTagCompound data) {
        if (low(npc)) data.setByte(SAVE_KEY, (byte)mode(npc));
    }

    public static void read(EntityLiving npc, NBTTagCompound data) {
        int mode = data.getByte(SAVE_KEY);
        if (enabled() && (mode == CRAWL || mode == SWIM) && npc.getNavigator() instanceof NpcPathNavigate) {
            // Entity NBT retains the physical position. Restore the matching clearance before the first tick.
            ((NpcPathNavigate)npc.getNavigator()).restorePose(mode);
        }
    }

    static String name(EntityLiving npc) {
        switch (mode(npc)) {
            case SWIM: return "swimming";
            case CRAWL: return "crawling";
            default: return "standing";
        }
    }

    private static final class Combatives {
        static final boolean AVAILABLE = Loader.isModLoaded("combatives");
        static final float[] GEOMETRY = geometry();

        @SuppressWarnings({"rawtypes", "unchecked"})
        private static float[] geometry() {
            if (AVAILABLE) {
                try {
                    Class<?> pose = Class.forName("com.glowingfederal.combatives.entity.Pose");
                    Class<?> resolver = Class.forName("com.glowingfederal.combatives.entity.player.PlayerGeometryResolver");
                    Object low = resolver.getMethod("resolve", pose).invoke(null, Enum.valueOf((Class)pose, "SWIMMING"));
                    return new float[]{low.getClass().getField("height").getFloat(low),
                            low.getClass().getField("eyeAboveMinY").getFloat(low)};
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    // Earlier Combatives releases use the same dimensions without publishing a geometry resolver.
                }
            }
            return new float[]{.60F, .28F};
        }
    }
}
