package hmggvcmob.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import hmggvcmob.entity.navigation.NpcTraversal;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;

/** The model-space adapter for the NPC's synchronized Combatives low pose. */
@SideOnly(Side.CLIENT)
public final class NpcPoseRender {
    private NpcPoseRender() { }

    public static void rotate(EntityLivingBase npc) {
        int mode = NpcTraversal.mode(npc);
        if (mode == NpcTraversal.STAND || npc.ridingEntity != null || npc.deathTime > 0) return;
        GL11.glRotatef(mode == NpcTraversal.SWIM ? -87F : -90F, 1F, 0F, 0F);
        GL11.glTranslatef(0, npc.isChild() ? -.64F : -.81F, .27F);
    }

    public static void animate(ModelBiped model, Entity npc, float phase, float amount, boolean armed) {
        int mode = NpcTraversal.mode(npc);
        if (mode == NpcTraversal.STAND || npc.ridingEntity != null || !npc.isEntityAlive()) return;
        if (mode == NpcTraversal.SWIM) {
            swim(model, npc.ticksExisted, amount);
            return;
        }
        if (!armed && mode == NpcTraversal.CRAWL && Crawl.apply(model, phase, amount)) return;
        model.bipedHead.rotateAngleX -= 1.38F;
        model.bipedHeadwear.rotateAngleX = model.bipedHead.rotateAngleX;
        float stroke = MathHelper.sin(phase * .68F) * amount;
        model.bipedRightLeg.rotateAngleX = stroke * .25F;
        model.bipedLeftLeg.rotateAngleX = -model.bipedRightLeg.rotateAngleX;
        if (armed) {
            model.bipedRightArm.rotateAngleX -= 1.1F;
            model.bipedLeftArm.rotateAngleX -= 1.1F;
        } else {
            model.bipedRightArm.rotateAngleX = -2.05F + stroke * .7F;
            model.bipedLeftArm.rotateAngleX = -2.05F - stroke * .7F;
        }
    }

    static void swim(ModelBiped model, float age, float stride) {
        float phase = age * .24F;
        float effort = MathHelper.clamp_float(stride * 2.4F, 0F, 1F);
        float kick = MathHelper.sin(phase * 2F) * (.16F + .25F * effort);
        model.bipedHead.rotateAngleX = MathHelper.clamp_float(model.bipedHead.rotateAngleX * .25F - 1.18F, -1.48F, -.86F);
        model.bipedHeadwear.rotateAngleX = model.bipedHead.rotateAngleX;
        model.bipedRightLeg.rotateAngleX = kick;
        model.bipedLeftLeg.rotateAngleX = -kick;
        model.bipedRightLeg.rotateAngleY = model.bipedLeftLeg.rotateAngleY = 0F;
        model.bipedRightLeg.rotateAngleZ = model.bipedLeftLeg.rotateAngleZ = 0F;
        float reach = MathHelper.sin(phase) * (1.02F + .46F * effort);
        float sweep = MathHelper.cos(phase) * (.14F + .15F * effort);
        model.bipedRightArm.rotateAngleX = -1.70F + reach;
        model.bipedLeftArm.rotateAngleX = -1.70F - reach;
        model.bipedRightArm.rotateAngleY = -.14F - sweep;
        model.bipedLeftArm.rotateAngleY = .14F - sweep;
        model.bipedRightArm.rotateAngleZ = .12F;
        model.bipedLeftArm.rotateAngleZ = -.12F;
    }

    public static boolean swim(ModelBiped model, Entity npc, float age, float stride) {
        if (!NpcTraversal.swimming(npc) || !npc.isEntityAlive()) return false;
        swim(model, age, stride);
        return true;
    }

    private static final class Crawl {
        private static Method animator = find();

        private static Method find() {
            try {
                return Class.forName("com.glowingfederal.combatives.client.render.CrawlPoseAnimator")
                        .getMethod("apply", ModelBiped.class, float.class, float.class, float.class);
            } catch (ReflectiveOperationException | LinkageError absent) {
                return null;
            }
        }

        static boolean apply(ModelBiped model, float phase, float amount) {
            if (animator == null) return false;
            try {
                animator.invoke(null, model, phase, amount, 1F);
                return true;
            } catch (ReflectiveOperationException | LinkageError failed) {
                animator = null;
                return false;
            }
        }
    }
}
