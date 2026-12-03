
package hmggvcmob.military.client;

import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.military.MilitaryRelations;
import hmggvcmob.render.RenderInfantry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

public final class RenderMilitaryUnit extends RenderInfantry implements IResourceManagerReloadListener {
    private static final int[] TERRAIN = {0x746D52, 0xD8DCDC, 0xB29B6B, 0x3A5435, 0x555C40, 0x646C69, 0x97884E, 0x52616A};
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
        ((IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager()).registerReloadListener(this);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityLiving entity) {
        boolean civilian = entity instanceof EntityMilitaryTrader;
        EntityMilitaryUnit unit = civilian ? null : (EntityMilitaryUnit)entity;
        String faction = civilian ? ((EntityMilitaryTrader)entity).displayFaction() : unit.faction();
        if (!MilitaryRelations.factions().contains(faction)) return FALLBACK;
        int variant = Math.min(TERRAIN.length * 2 - 1, civilian ? ((EntityMilitaryTrader)entity).clothing() : unit.uniform());
        int color = civilian ? MilitaryRelations.color(faction) : unit.uniformColor();
        if (color == 0) color = MilitaryRelations.secondaryColor(faction);
        final int dye = color;
        return uniforms.computeIfAbsent(faction + "/" + variant + "/" + dye + "/" + civilian, key -> texture(faction, variant, dye, civilian));
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation location : uniforms.values()) if (!FALLBACK.equals(location)) {
            Minecraft.getMinecraft().getTextureManager().deleteTexture(location);
        }
        uniforms.clear();
        bases.clear();
    }

    private ResourceLocation texture(String faction, int variant, int color, boolean civilian) {
        Minecraft client = Minecraft.getMinecraft();
        String profile;
        switch (faction) {
            case "cinder_raiders": profile = "guerrilla_hell"; break;
            case "insurgency": profile = (variant & 1) == 0 ? "guerrilla" : "guerrillasp"; break;
            case "boreal": case "northline": profile = "solidersp"; break;
            case "dunewatch": profile = "guerrilla_d"; break;
            case "orkhon": profile = "guerrilla_t"; break;
            default: profile = "regular".equals(MilitaryRelations.textureProfile(faction)) ? "solider" : "pmc";
        }
        if (civilian) profile = "miner";
        BufferedImage base = bases.computeIfAbsent(profile, name -> {
            try (InputStream stream = client.getResourceManager().getResource(resource(name)).getInputStream()) {
                return ImageIO.read(stream);
            } catch (IOException ignored) {
                return null;
            }
        });
        if (base == null || base.getWidth() < 64 || base.getHeight() < 32) return FALLBACK;
        BufferedImage output = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int season = TERRAIN[variant / 2];
        boolean ash = "cinder_raiders".equals(faction);
        for (int y = 0; y < base.getHeight(); y++) for (int x = 0; x < base.getWidth(); x++) {
            int pixel = base.getRGB(x, y);
            int u = x * 64 / base.getWidth(), v = y * 32 / base.getHeight();
            if ((pixel >>> 24) == 0 || u >= 8 && u < 16 && v >= 10 && v < 16 && !ash) {
                output.setRGB(x, y, pixel);
                continue;
            }
            boolean helmet = v < 10 && u < 32;
            int noise = ((u * 17 + v * 11 + (variant & 1) * 7) ^ (u / 3 + v / 2) * 31) & 15;
            float mix = ash ? .06F : helmet ? .35F : .52F + noise / 65F;
            int rgb = blend(color, season, mix);
            float light = .42F + (((pixel >> 16 & 255) * 3 + (pixel >> 8 & 255) * 5 + (pixel & 255) * 2) / 2550F) * 1.15F;
            boolean ember = ash && (v == 11 && u >= 9 && u <= 14 || v >= 21 && v < 24 && u == 21);
            output.setRGB(x, y, (pixel & 0xFF000000) | (ember ? 0xE59757 : shade(rgb, light)));
        }
        return client.getTextureManager().getDynamicTextureLocation("gvco_uniform", new DynamicTexture(output));
    }

    private static int blend(int a, int b, float mix) {
        int rgb = 0;
        for (int s = 0; s < 24; s += 8) rgb |= ((int)((a >> s & 255) * (1 - mix) + (b >> s & 255) * mix)) << s;
        return rgb;
    }

    private static int shade(int a, float light) {
        int rgb = 0;
        for (int s = 0; s < 24; s += 8) rgb |= Math.min(255, (int)((a >> s & 255) * light)) << s;
        return rgb;
    }

    private static ResourceLocation resource(String name) { return new ResourceLocation("gvcmob:textures/mob/" + name + ".png"); }
}
