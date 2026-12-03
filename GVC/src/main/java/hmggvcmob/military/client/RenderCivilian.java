package hmggvcmob.military.client;

import hmggvcmob.military.EntityCivilian;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class RenderCivilian extends RenderLiving implements IResourceManagerReloadListener {
    private static final ResourceLocation FALLBACK = new ResourceLocation("textures/entity/steve.png");
    private static final int[] FABRICS = {0, 0xC8C4AC, 0xC6A677, 0x658471, 0x8D906C, 0xA6A9A3, 0xD6B386, 0x7D97A2};
    private final ModelBiped adult = new AdultModel();
    private final ModelBiped child = new ChildModel();
    private final Map<String, BufferedImage> sheets = new HashMap<>();
    private final Map<String, ResourceLocation> textures = new LinkedHashMap<String, ResourceLocation>(32, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() <= 160) return false;
            release(eldest.getValue());
            return true;
        }
    };

    public RenderCivilian() {
        super(new ModelBiped(), .38F);
        ((IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager()).registerReloadListener(this);
    }

    @Override public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partialTick) {
        mainModel = entity.isChild() ? child : adult;
        shadowSize = entity.isChild() ? .26F : .38F;
        super.doRender(entity, x, y, z, yaw, partialTick);
    }

    @Override protected void preRenderCallback(EntityLivingBase entity, float partialTick) {
        float scale = entity.isChild() ? .83F : .93F;
        GL11.glScalef(scale, scale, scale);
    }

    @Override protected ResourceLocation getEntityTexture(Entity entity) {
        EntityCivilian civilian = (EntityCivilian)entity;
        String faction = civilian.faction();
        int category = civilian.category(), face = civilian.face(), wardrobe = civilian.wardrobe(), climate = civilian.climate();
        String work = civilian.occupation();
        String key = faction + "/" + category + "/" + face + "/" + wardrobe + "/" + climate + "/" + work;
        return textures.computeIfAbsent(key, ignored -> makeTexture(faction, category, face, wardrobe, climate, work));
    }

    private ResourceLocation makeTexture(String faction, int category, int face, int wardrobe, int climate, String work) {
        BufferedImage clothing = load(faction);
        if (clothing == null) clothing = load("crossroads");
        BufferedImage faces = load("faces");
        if (clothing == null || faces == null || clothing.getWidth() != 256
                || (clothing.getHeight() != 64 && clothing.getHeight() != 128)
                || faces.getWidth() != 64 || faces.getHeight() != 512) return FALLBACK;
        int garmentRow = clothing.getHeight() == 128 ? wardrobe * 64 : 0;
        int accessoryColumn = accessoryColumn(work);
        BufferedImage accessories = category < 2 && accessoryColumn >= 0 ? load("workwear") : null;
        if (accessories != null && (accessories.getWidth() != 192 || accessories.getHeight() != 64)) accessories = null;
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int row = (category * 8 + face) * 16;
        int skin = faces.getRGB(0, row);
        if ((skin >>> 24) == 0) skin = faces.getRGB(10, row + 12);
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int pixel = clothing.getRGB(category * 64 + x, garmentRow + y);
            if (y < 16 && (pixel >>> 24) == 0 && (x != 0 || y != 0)) pixel = faces.getRGB(x, row + y);
            else if (pixel == 0xFFFF00FF) pixel = skin;
            else if ((pixel >>> 24) != 0 && y >= 16 && y < 27 && (x >= 16 || y < 20)) {
                if (climate > 0) pixel = blend(pixel, FABRICS[climate], climate == 1 || climate == 2 ? 5 : 3);
                if (garmentRow == 0 && clothing.getHeight() == 64 && wardrobe != 0) pixel = blend(pixel, 0xDFCEAC, 2);
            }
            if (accessories != null) {
                int accessory = accessories.getRGB(accessoryColumn * 64 + x, y);
                if ((accessory >>> 24) != 0) pixel = accessory;
            }
            image.setRGB(x, y, pixel);
        }
        if ((category & 1) != 0) NpcHair.texture(image, faces, row);
        if (category == 1) NpcChest.texture(image);
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("gvco_civilian", new DynamicTexture(image));
    }

    private static int accessoryColumn(String work) {
        switch (work) {
            case "farmer": return 0;
            case "worker": return 1;
            case "shopkeeper": return 2;
            default: return -1;
        }
    }

    private BufferedImage load(String name) {
        if (sheets.containsKey(name)) return sheets.get(name);
        ResourceLocation path = new ResourceLocation("gvcmob:textures/mob/civilians/" + name + ".png");
        BufferedImage sheet = null;
        try (InputStream stream = Minecraft.getMinecraft().getResourceManager().getResource(path).getInputStream()) {
            sheet = ImageIO.read(stream);
        } catch (IOException unavailable) {
            // Missing optional faction art falls back to the civilian wardrobe.
        }
        sheets.put(name, sheet);
        return sheet;
    }

    private static int blend(int color, int fabric, int amount) {
        int result = color & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int first = color >> shift & 255, second = fabric >> shift & 255;
            result |= (first * (16 - amount) + second * amount) / 16 << shift;
        }
        return result;
    }

    private static void release(ResourceLocation texture) {
        if (!FALLBACK.equals(texture)) Minecraft.getMinecraft().getTextureManager().deleteTexture(texture);
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation texture : textures.values()) release(texture);
        textures.clear();
        sheets.clear();
    }

    private static final class AdultModel extends ModelBiped {
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcHair hair = new NpcHair(this);

        AdultModel() { super(0, 0, 64, 64); }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            EntityCivilian civilian = (EntityCivilian)entity;
            chest.showModel = civilian.category() == 1;
            hair.style(chest.showModel ? civilian.face() : -1, false);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }

    private static final class ChildModel extends ModelBiped {
        private final NpcHair hair;

        ChildModel() {
            super(0, 0, 64, 64);
            bipedHead = new ModelRenderer(this, 0, 0);
            bipedHead.addBox(-4, -8, -4, 8, 8, 8);
            bipedHead.setRotationPoint(0, 8, 0);
            bipedHeadwear = new ModelRenderer(this, 32, 0);
            bipedHeadwear.addBox(-4, -8, -4, 8, 8, 8, .24F);
            bipedHeadwear.setRotationPoint(0, 8, 0);
            bipedBody = new ModelRenderer(this, 16, 16);
            bipedBody.addBox(-3.5F, 0, -2, 7, 8, 4);
            bipedBody.setRotationPoint(0, 8, 0);
            bipedRightArm = limb(40, -4.5F, 8.5F, -2, 8);
            bipedLeftArm = limb(40, 4.5F, 8.5F, -1, 8);
            bipedLeftArm.mirror = true;
            bipedRightLeg = limb(0, -1.8F, 16, -1.5F, 8);
            bipedLeftLeg = limb(0, 1.8F, 16, -1.5F, 8);
            bipedLeftLeg.mirror = true;
            hair = new NpcHair(this);
        }

        private ModelRenderer limb(int texture, float x, float y, float offset, int height) {
            ModelRenderer part = new ModelRenderer(this, texture, 16);
            part.addBox(offset, 0, -1.5F, 3, height, 3);
            part.setRotationPoint(x, y, 0);
            return part;
        }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            isChild = false;
            EntityCivilian civilian = (EntityCivilian)entity;
            hair.style(civilian.category() == 3 ? civilian.face() : -1, true);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }

        @Override public void setRotationAngles(float time, float stride, float age, float yaw, float pitch, float scale, Entity entity) {
            super.setRotationAngles(time, stride, age, yaw, pitch, scale, entity);
            // The biped animation writes adult joints in some poses. Keep the shorter limb origins.
            bipedHead.rotationPointY = bipedHeadwear.rotationPointY = 8;
            bipedRightArm.rotationPointX = -4.5F;
            bipedLeftArm.rotationPointX = 4.5F;
        }
    }
}
