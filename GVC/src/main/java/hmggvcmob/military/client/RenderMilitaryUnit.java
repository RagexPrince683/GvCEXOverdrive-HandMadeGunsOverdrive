
package hmggvcmob.military.client;

import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.military.MilitaryRelations;
import hmggvcmob.render.RenderInfantry;
import hmggvcmob.render.model.GVCModelGuerrilla;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

public final class RenderMilitaryUnit extends RenderInfantry implements IResourceManagerReloadListener {
    private static final String[] ROLES = {"infantry", "officer", "specialist", "guard", "crew", "trader"};
    private static final ResourceLocation FALLBACK = resource("pmc");
    private final Map<String, BufferedImage> bases = new LinkedHashMap<>();
    private final Map<String, ResourceLocation> uniforms = new LinkedHashMap<String, ResourceLocation>(48, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() <= 384) return false;
            if (!FALLBACK.equals(eldest.getValue())) Minecraft.getMinecraft().getTextureManager().deleteTexture(eldest.getValue());
            return true;
        }
    };

    public RenderMilitaryUnit() {
        super(new UniformModel());
        ((IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager()).registerReloadListener(this);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityLiving entity) {
        boolean civilian = entity instanceof EntityMilitaryTrader;
        EntityMilitaryUnit unit = civilian ? null : (EntityMilitaryUnit)entity;
        String faction = civilian ? ((EntityMilitaryTrader)entity).displayFaction() : unit.faction();
        if (!MilitaryRelations.factions().contains(faction)) return FALLBACK;
        int variant = civilian ? ((EntityMilitaryTrader)entity).clothing() : unit.uniform();
        int face = civilian ? ((EntityMilitaryTrader)entity).appearance() : unit.appearance();
        boolean female = femaleAppearance(entity);
        int role = civilian ? 5 : Math.min(4, unit.uniformRole());
        int color = unit != null && "independent".equals(faction) ? unit.uniformColor() : 0;
        return uniforms.computeIfAbsent(faction + "/" + variant + "/" + face + "/" + female + "/" + role + "/" + color,
                key -> texture(faction, variant, face, female, role, color));
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation location : uniforms.values()) if (!FALLBACK.equals(location)) {
            Minecraft.getMinecraft().getTextureManager().deleteTexture(location);
        }
        uniforms.clear();
        bases.clear();
    }

    private ResourceLocation texture(String faction, int variant, int face, boolean female, int role, int color) {
        String style = "independent".equals(faction) ? "free_company" : faction;
        BufferedImage uniform = load("uniforms/" + style + "/" + ROLES[role]);
        if (uniform == null) uniform = load("uniforms/free_company/" + ROLES[role]);
        BufferedImage faces = load("uniforms/faces");
        if (uniform == null || faces == null || uniform.getWidth() != 64 || uniform.getHeight() != 64
                || faces.getWidth() < 64 || faces.getHeight() < 128) return FALLBACK;
        BufferedImage sprite = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        boolean cinder = "cinder_raiders".equals(faction);
        int terrain = variant / 2;
        int faceRow = (face + (female && faces.getHeight() >= 256 ? 8 : 0)) * 16;
        int skin = faces.getRGB(0, faceRow);
        if ((skin >>> 24) == 0) skin = faces.getRGB(10, faceRow + 12);
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int pixel = uniform.getRGB(x, y);
            if (!cinder && pixel == 0xFFFF00FF) pixel = skin;
            else if (!cinder && y < 16 && (pixel >>> 24) == 0 && (x < 32 || role == 5)) {
                if (x != 0 || y != 0) pixel = faces.getRGB(x, faceRow + y);
            }
            else if (!cinder && y >= 16 && (pixel >>> 24) != 0) pixel = layer(pixel, terrain, color, x, y);
            sprite.setRGB(x, y, pixel);
        }
        if (female) {
            NpcHair.texture(sprite, faces, faceRow);
            NpcChest.texture(sprite);
        }
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("gvco_uniform", new DynamicTexture(sprite));
    }

    private BufferedImage load(String profile) {
        return bases.computeIfAbsent(profile, name -> {
            try (InputStream stream = Minecraft.getMinecraft().getResourceManager().getResource(resource(name)).getInputStream()) {
                return ImageIO.read(stream);
            } catch (IOException unavailable) {
                return null;
            }
        });
    }

    private static int layer(int pixel, int terrain, int charter, int x, int y) {
        int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
        if (charter != 0 && y == 22 && x >= 46 && x <= 47) return (pixel & 0xFF000000) | charter;
        // Keep leather, equipment and insignia legible across terrain variants.
        if (r + g + b < 145 || Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 95) return pixel;
        if (terrain == 1) return tint(pixel, 0xB0B0A7, 4);
        if (terrain == 2) return tint(pixel, 0x9C896D, 6);
        if (terrain == 3 || terrain == 4) return tint(pixel, 0x526252, 9);
        return pixel;
    }

    private static int tint(int pixel, int material, int amount) {
        int rgb = pixel & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (pixel >> shift & 255) * (16 - amount) + (material >> shift & 255) * amount;
            rgb |= (channel / 16) << shift;
        }
        return rgb;
    }

    private static ResourceLocation resource(String name) { return new ResourceLocation("gvcmob:textures/mob/" + name + ".png"); }

    private static boolean femaleAppearance(Entity entity) {
        if (entity instanceof EntityMilitaryUnit) return ((EntityMilitaryUnit)entity).femaleAppearance();
        return entity instanceof EntityMilitaryTrader && ((EntityMilitaryTrader)entity).femaleAppearance();
    }

    private static final class UniformModel extends GVCModelGuerrilla {
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcHair hair = new NpcHair(this);

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            boolean female = femaleAppearance(entity);
            chest.showModel = female && ((EntityLiving)entity).getEquipmentInSlot(3) == null;
            int face = -1;
            if (female && ((EntityLiving)entity).getEquipmentInSlot(4) == null) {
                if (entity instanceof EntityMilitaryTrader) face = ((EntityMilitaryTrader)entity).appearance();
                else if (((EntityMilitaryUnit)entity).uniformRole() != 4) face = ((EntityMilitaryUnit)entity).appearance();
            }
            hair.style(face, false);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }
}
