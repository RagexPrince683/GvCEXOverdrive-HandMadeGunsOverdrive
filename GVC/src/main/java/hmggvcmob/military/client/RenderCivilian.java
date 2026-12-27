package hmggvcmob.military.client;

import hmggvcmob.military.EntityCivilian;
import hmggvcmob.render.NpcPoseRender;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public final class RenderCivilian extends RenderLiving {
    private final ModelBiped adult = new AdultModel(false);
    private final ModelBiped slim = new AdultModel(true);
    private final ModelBiped child = new ChildModel();

    public RenderCivilian() {
        super(new ModelBiped(), .38F);
    }

    @Override public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partialTick) {
        NpcTextures.Person person = NpcTextures.INSTANCE.resident((EntityCivilian)entity);
        mainModel = entity.isChild() ? child : person.look.slim ? slim : adult;
        shadowSize = entity.isChild() ? .26F : .38F;
        super.doRender(entity, x, y, z, yaw, partialTick);
    }

    @Override protected void preRenderCallback(EntityLivingBase entity, float partialTick) {
        float scale = entity.isChild() ? .83F : .93F;
        GL11.glScalef(scale, scale, scale);
    }

    @Override protected void rotateCorpse(EntityLivingBase entity, float age, float yaw, float partialTick) {
        super.rotateCorpse(entity, age, yaw, partialTick);
        NpcPoseRender.rotate(entity);
    }

    @Override protected ResourceLocation getEntityTexture(Entity entity) {
        NpcTextures textures = NpcTextures.INSTANCE;
        return textures.texture(textures.resident((EntityCivilian)entity));
    }

    private static final class AdultModel extends ModelBiped {
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcClothing clothes;

        AdultModel(boolean slim) {
            super(0, 0, NpcClothing.WIDTH, NpcClothing.HEIGHT);
            clothes = new NpcClothing(this, false, slim);
        }

        @Override public void setRotationAngles(float time, float stride, float age, float yaw, float pitch, float scale, Entity entity) {
            super.setRotationAngles(time, stride, age, yaw, pitch, scale, entity);
            NpcPoseRender.animate(this, entity, time, stride, false);
        }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            NpcTextures.Person person = NpcTextures.INSTANCE.resident((EntityCivilian)entity);
            chest.showModel = person.category == 1 && !person.pig
                    && !person.look.pieces.contains("one_piece") && !person.look.pieces.contains("two_piece");
            clothes.outfit(person.look, isRiding, false, false, false, false, person.pig,
                    person.anatomy, person.flair, person.category == 1);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }

    private static final class ChildModel extends ModelBiped {
        private final NpcHair hair;
        private final NpcClothing clothes;

        ChildModel() {
            super(0, 0, NpcClothing.WIDTH, NpcClothing.HEIGHT);
            bipedHead = new ModelRenderer(this, 0, 0);
            bipedHead.addBox(-4, -8, -4, 8, 8, 8);
            bipedHead.setRotationPoint(0, 8, 0);
            bipedHeadwear = new ModelRenderer(this, 32, 0);
            bipedHeadwear.addBox(-4, -8, -4, 8, 8, 8, .24F);
            bipedHeadwear.setRotationPoint(0, 8, 0);
            bipedBody = new ModelRenderer(this, 16, 16);
            bipedBody.addBox(-3.5F, 0, -2, 7, 8, 4);
            bipedBody.setRotationPoint(0, 8, 0);
            bipedRightArm = limb(40, -4.5F, 8.5F, -2);
            bipedRightLeg = limb(0, -1.8F, 16, -1.5F);
            clothes = new NpcClothing(this, true);
            hair = new NpcHair(this, true);
        }

        private ModelRenderer limb(int texture, float x, float y, float offset) {
            ModelRenderer part = new ModelRenderer(this, texture, 16);
            part.addBox(offset, 0, -1.5F, 3, 8, 3);
            part.setRotationPoint(x, y, 0);
            return part;
        }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            isChild = false;
            NpcTextures.Person person = NpcTextures.INSTANCE.resident((EntityCivilian)entity);
            clothes.outfit(person.look, isRiding, false, false, false, false, person.pig,
                    person.anatomy, person.flair, person.category == 3);
            hair.style(person.population == null ? person.hairCut : -1, person.category == 3, true, person.look.head != 0 || person.pig, false, true,
                    person.look.hoodDown);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }

        @Override public void setRotationAngles(float time, float stride, float age, float yaw, float pitch, float scale, Entity entity) {
            super.setRotationAngles(time, stride, age, yaw, pitch, scale, entity);
            bipedHead.rotationPointY = bipedHeadwear.rotationPointY = 8;
            bipedRightLeg.rotationPointY = bipedLeftLeg.rotationPointY = 16;
            bipedRightArm.rotationPointX = -4.5F;
            bipedLeftArm.rotationPointX = 4.5F;
            NpcPoseRender.animate(this, entity, time, stride, false);
        }
    }
}
