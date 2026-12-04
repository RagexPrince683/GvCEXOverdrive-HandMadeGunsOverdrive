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
        int details = civilian.appearanceDetails();
        String work = civilian.occupation();
        String key = faction + "/" + category + "/" + face + "/" + wardrobe + "/" + climate + "/" + work + "/" + details;
        return textures.computeIfAbsent(key, ignored -> makeTexture(faction, category, face, wardrobe, climate, work, details));
    }

    private ResourceLocation makeTexture(String faction, int category, int face, int wardrobe, int climate, String work, int details) {
        BufferedImage clothing = clothing(faction);
        BufferedImage faces = load(NpcPortrait.ASSET);
        if (clothing == null || !NpcPortrait.valid(faces)) return NpcClothing.FALLBACK;
        NpcPortrait portrait = new NpcPortrait(category, face, details, false);
        BufferedImage image = new BufferedImage(NpcClothing.WIDTH, NpcClothing.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        if (CivilianWardrobe.valid(clothing)) {
            CivilianWardrobe.resident(faction, category, wardrobe, climate, work, portrait.outfit)
                    .paint(image, clothing, category, portrait.skin);
        } else {
            paintLegacyWardrobe(image, clothing, category, wardrobe, climate, work, portrait);
            NpcClothing.civilianTexture(image, category >= 2, portrait.accent, climate == 1);
        }
        NpcClothing.expandLegacyLimbs(image, category >= 2);
        portrait.paint(image, faces, false);
        if (category == 1) NpcChest.texture(image);
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("gvco_civilian", new DynamicTexture(image));
    }

    private void paintLegacyWardrobe(BufferedImage image, BufferedImage clothing, int category,
                                     int wardrobe, int climate, String work, NpcPortrait portrait) {
        int garment = garment(wardrobe, climate, work, portrait.outfit);
        int garmentRow = (clothing.getHeight() == 256 ? garment : clothing.getHeight() == 128 ? wardrobe : 0) * 64;
        int accessoryColumn = accessoryColumn(work);
        BufferedImage accessories = category < 2 && accessoryColumn >= 0 ? load("workwear") : null;
        if (accessories != null && (accessories.getWidth() != 192 || accessories.getHeight() != 64)) accessories = null;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int pixel = clothing.getRGB(category * 64 + x, garmentRow + y);
            if (pixel == NpcClothing.SKIN_KEY) pixel = 0xff000000 | portrait.skin;
            else if ((pixel >>> 24) != 0 && y >= 16) {
                if (climate > 0) pixel = NpcClothing.tint(pixel, FABRICS[climate], climate == 1 || climate == 2 ? 3 : 2);
                if (portrait.outfit > 0) pixel = NpcClothing.tint(pixel, portrait.accent, 2);
            }
            if (accessories != null) {
                int accessory = accessories.getRGB(accessoryColumn * 64 + x, y);
                if ((accessory >>> 24) != 0) pixel = accessory;
            }
            image.setRGB(x, y, pixel);
        }
    }

    private static int garment(int wardrobe, int climate, String work, int variation) {
        switch (work) {
            case "mechanic": case "worker": case "farmer": return 2;
            case "professional": return 3;
            case "shopkeeper": return wardrobe == 0 ? 3 : 1;
            default:
                if (climate == 1) return wardrobe == 0 ? 1 : 3;
                if (climate == 2 || climate == 6) return wardrobe == 0 ? 0 : 2;
                return (wardrobe + variation) & 3;
        }
    }

    private void wardrobeLayers(EntityCivilian civilian, NpcClothing clothes) {
        int climate = civilian.climate(), outfit = civilian.appearanceDetails() >>> 14 & 3;
        if (CivilianWardrobe.valid(clothing(civilian.faction()))) {
            CivilianWardrobe.resident(civilian.faction(), civilian.category(), civilian.wardrobe(),
                    climate, civilian.occupation(), outfit)
                    .layers(clothes, climate, false);
            return;
        }
        int garment = garment(civilian.wardrobe(), climate, civilian.occupation(), outfit);
        boolean dress = (civilian.category() & 1) != 0 && garment == 3
                && !"professional".equals(civilian.occupation());
        clothes.civilianLayers(dress, climate == 1 || climate == 2 && garment != 0);
    }

    private BufferedImage clothing(String faction) {
        BufferedImage sheet = load(faction);
        if (CivilianWardrobe.valid(sheet) || sheet != null && sheet.getWidth() == 256
                && (sheet.getHeight() == 64 || sheet.getHeight() == 128 || sheet.getHeight() == 256)) return sheet;
        return "crossroads".equals(faction) ? null : clothing("crossroads");
    }

    private static int accessoryColumn(String work) {
        switch (work) {
            case "farmer": return 0;
            case "worker": case "mechanic": return 1;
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

    private static void release(ResourceLocation texture) {
        if (!NpcClothing.FALLBACK.equals(texture)) Minecraft.getMinecraft().getTextureManager().deleteTexture(texture);
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation texture : textures.values()) release(texture);
        textures.clear();
        sheets.clear();
    }

    private final class AdultModel extends ModelBiped {
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcHair hair = new NpcHair(this);
        private final NpcClothing clothes = new NpcClothing(this, false);

        AdultModel() { super(0, 0, NpcClothing.WIDTH, NpcClothing.HEIGHT); }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            EntityCivilian civilian = (EntityCivilian)entity;
            chest.showModel = civilian.category() == 1;
            wardrobeLayers(civilian, clothes);
            hair.style(civilian.appearanceDetails() & 7, chest.showModel, false, false, false, true);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }

    private final class ChildModel extends ModelBiped {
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
            bipedRightArm = limb(40, -4.5F, 8.5F, -2, 8);
            bipedRightLeg = limb(0, -1.8F, 16, -1.5F, 8);
            clothes = new NpcClothing(this, true);
            hair = new NpcHair(this, true);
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
            wardrobeLayers(civilian, clothes);
            hair.style(civilian.appearanceDetails() & 7, civilian.category() == 3, true, false, false, true);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }

        @Override public void setRotationAngles(float time, float stride, float age, float yaw, float pitch, float scale, Entity entity) {
            super.setRotationAngles(time, stride, age, yaw, pitch, scale, entity);
            // The biped animation writes adult joints in some poses. Keep the shorter limb origins.
            bipedHead.rotationPointY = bipedHeadwear.rotationPointY = 8;
            bipedRightLeg.rotationPointY = bipedLeftLeg.rotationPointY = 16;
            bipedRightArm.rotationPointX = -4.5F;
            bipedLeftArm.rotationPointX = 4.5F;
        }
    }
}
