package hmggvcmob.render;

import handmadeguns.client.render.HMGBipedGunRender;
import hmggvcmob.render.model.GVCModelGuerrilla;
import hmggvcmob.military.MilitaryRelations;
import hmggvcmob.military.client.FactionInsignia;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;

public abstract class RenderInfantry extends RenderBiped {
    private static final boolean HAS_HMG_HAND_FRAME = hasHmgHandFrame();
    private final GVCModelGuerrilla infantryModel;

    private static boolean hasHmgHandFrame() {
        try {
            Class.forName("handmadeguns.client.render.HMGBipedGunRender", false, RenderInfantry.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    protected RenderInfantry() {
        this(new GVCModelGuerrilla());
    }

    protected RenderInfantry(GVCModelGuerrilla model) {
        super(model, 0.5F);
        infantryModel = model;
    }

    @Override protected void func_82421_b() {
        field_82423_g = new SwimmingArmor(1F);
        field_82425_h = new SwimmingArmor(.5F);
    }

    @Override protected void rotateCorpse(EntityLivingBase entity, float age, float yaw, float partialTick) {
        super.rotateCorpse(entity, age, yaw, partialTick);
        NpcPoseRender.rotate(entity);
    }

    @Override
    protected void renderEquippedItems(EntityLiving entity, float partialTick) {
        if (HAS_HMG_HAND_FRAME) {
            HmgHandFrame.render(entity, () -> super.renderEquippedItems(entity, partialTick));
        } else {
            super.renderEquippedItems(entity, partialTick);
        }
        if (!entity.isInvisible() && !entity.isChild() && showEquipmentInsignia(entity)) {
            FactionInsignia badge = FactionInsignia.of(MilitaryRelations.faction(entity));
            if (badge != null) badge.drawBand(infantryModel.bipedLeftArm, entity.getEquipmentInSlot(3) != null);
        }
    }

    protected boolean showEquipmentInsignia(EntityLiving entity) { return true; }

    private static final class SwimmingArmor extends ModelBiped {
        SwimmingArmor(float size) { super(size); }

        @Override public void setRotationAngles(float phase, float amount, float age, float yaw,
                                                float pitch, float scale, Entity npc) {
            super.setRotationAngles(phase, amount, age, yaw, pitch, scale, npc);
            NpcPoseRender.swim(this, npc, age, amount);
        }
    }

    private static class HmgHandFrame {
        static void render(EntityLiving entity, Runnable equipment) {
            HMGBipedGunRender.withBipedHand(entity, equipment);
        }
    }
}
