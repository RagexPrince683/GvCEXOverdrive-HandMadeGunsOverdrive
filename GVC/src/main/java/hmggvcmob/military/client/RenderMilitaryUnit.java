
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
    private static final ResourceLocation FALLBACK = NpcClothing.FALLBACK;
    private final Map<String, BufferedImage> bases = new LinkedHashMap<>();
    private final Map<String, ResourceLocation> uniforms = new LinkedHashMap<String, ResourceLocation>(48, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() <= 384) return false;
            if (!FALLBACK.equals(eldest.getValue())) Minecraft.getMinecraft().getTextureManager().deleteTexture(eldest.getValue());
            return true;
        }
    };

    public RenderMilitaryUnit() {
        this(new UniformModel());
    }

    private RenderMilitaryUnit(UniformModel model) {
        super(model);
        model.renderer = this;
        ((IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager()).registerReloadListener(this);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityLiving entity) {
        boolean civilian = entity instanceof EntityMilitaryTrader;
        EntityMilitaryUnit unit = civilian ? null : (EntityMilitaryUnit)entity;
        String faction = civilian ? ((EntityMilitaryTrader)entity).displayFaction() : unit.faction();
        if (!MilitaryRelations.factions().contains(faction) && !faction.startsWith("player_")) return FALLBACK;
        net.minecraft.nbt.NBTTagCompound profile = MilitaryReputationHud.profile(faction);
        String uniform = profile.getString("Uniform");
        String style = uniform.isEmpty() ? faction : uniform;
        int tint = faction.startsWith("player_") ? profile.getInteger("Secondary") : 0;
        int variant = civilian ? ((EntityMilitaryTrader)entity).clothing() : unit.uniform();
        int face = civilian ? ((EntityMilitaryTrader)entity).appearance() : unit.appearance();
        int details = civilian ? ((EntityMilitaryTrader)entity).appearanceDetails() : unit.appearanceDetails();
        boolean female = femaleAppearance(entity);
        if (civilian) {
            EntityMilitaryTrader trader = (EntityMilitaryTrader)entity;
            BufferedImage clothing = merchantWardrobe(trader);
            if (clothing != null) {
                String shop = trader.displayRole();
                return uniforms.computeIfAbsent("merchant/" + faction + "/" + shop + "/" + variant + "/" + face + "/" + female + "/" + details,
                        key -> merchantTexture(clothing, faction, shop, variant, face, female ? 1 : 0, details));
            }
        }
        int role = civilian ? 5 : Math.min(4, unit.uniformRole());
        int color = unit != null && (unit.usesPreviewPalette() || "independent".equals(faction) || faction.startsWith("player_")) ? unit.uniformColor() : tint;
        return uniforms.computeIfAbsent(faction + "/" + style + "/" + variant + "/" + face + "/" + female + "/" + role + "/" + color + "/" + details,
                key -> texture(style, variant, face, female, role, color, details));
    }

    private BufferedImage merchantWardrobe(EntityMilitaryTrader trader) {
        String role = trader.displayRole();
        if (!"general".equals(role) && !"resources".equals(role)) return null;
        BufferedImage clothing = load("civilians/" + trader.displayFaction());
        return CivilianWardrobe.valid(clothing) ? clothing : null;
    }

    private ResourceLocation merchantTexture(BufferedImage clothing, String culture, String shop, int variant,
                                             int face, int category, int details) {
        BufferedImage faces = load("civilians/" + NpcPortrait.ASSET);
        if (!NpcPortrait.valid(faces)) return FALLBACK;
        BufferedImage sprite = new BufferedImage(NpcClothing.WIDTH, NpcClothing.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        NpcPortrait portrait = new NpcPortrait(category, face, details, false);
        CivilianWardrobe.merchant(culture, shop, variant, portrait.outfit).paint(sprite, clothing, category, portrait.skin);
        portrait.paint(sprite, faces, false);
        if (category == 1) NpcChest.texture(sprite);
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("gvco_merchant", new DynamicTexture(sprite));
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation location : uniforms.values()) if (!FALLBACK.equals(location)) {
            Minecraft.getMinecraft().getTextureManager().deleteTexture(location);
        }
        uniforms.clear();
        bases.clear();
    }

    private ResourceLocation texture(String faction, int variant, int face, boolean female, int role, int color, int details) {
        String style = "independent".equals(faction) ? "free_company" : faction;
        BufferedImage uniform = load("uniforms/" + style + "/" + ROLES[role]);
        if (uniform == null) uniform = load("uniforms/free_company/" + ROLES[role]);
        BufferedImage faces = load("civilians/" + NpcPortrait.ASSET);
        if (uniform == null || uniform.getWidth() != 64
                || uniform.getHeight() != 32 && uniform.getHeight() != 64 || !NpcPortrait.valid(faces)) return FALLBACK;
        BufferedImage sprite = new BufferedImage(NpcClothing.WIDTH, NpcClothing.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        boolean cinder = "cinder_raiders".equals(faction);
        int terrain = variant / 2;
        NpcPortrait portrait = new NpcPortrait(female ? 1 : 0, face, details, role != 5);
        for (int y = 0; y < uniform.getHeight(); y++) for (int x = 0; x < 64; x++) {
            int pixel = uniform.getRGB(x, y);
            if (!cinder && pixel == NpcClothing.SKIN_KEY) pixel = 0xff000000 | portrait.skin;
            else if (y >= 16 && (pixel >>> 24) != 0) pixel = layer(pixel, cinder ? 0 : terrain, color, x, y, variant);
            sprite.setRGB(x, y, pixel);
        }
        NpcClothing.expandLegacyLimbs(sprite, false);
        if (!cinder) portrait.paint(sprite, faces, role != 5);
        if (female) NpcChest.texture(sprite);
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

    private static int layer(int pixel, int terrain, int charter, int x, int y, int variant) {
        int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
        if (charter != 0 && (y == 22 || y == 38) && x >= 46 && x <= 47) return (pixel & 0xFF000000) | charter;
        if ((variant & 1) != 0 && y >= 34 && r + g + b < 225) pixel = NpcClothing.tint(pixel, 0xa0947b, 3);
        // Keep leather, equipment and insignia legible across terrain variants.
        if (r + g + b < 145 || Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 95) return pixel;
        if (terrain == 1) return NpcClothing.tint(pixel, 0xB0B0A7, 4);
        if (terrain == 2) return NpcClothing.tint(pixel, 0x9C896D, 6);
        if (terrain == 3 || terrain == 4) return NpcClothing.tint(pixel, 0x526252, 6);
        if (terrain == 5 || terrain == 7) return NpcClothing.tint(pixel, 0x607279, 3);
        if (terrain == 6) return NpcClothing.tint(pixel, 0x9a8a65, 3);
        return pixel;
    }

    private static ResourceLocation resource(String name) { return new ResourceLocation("gvcmob:textures/mob/" + name + ".png"); }

    private static boolean femaleAppearance(Entity entity) {
        if (entity instanceof EntityMilitaryUnit) return ((EntityMilitaryUnit)entity).femaleAppearance();
        return entity instanceof EntityMilitaryTrader && ((EntityMilitaryTrader)entity).femaleAppearance();
    }

    private static final class UniformModel extends GVCModelGuerrilla {
        private RenderMilitaryUnit renderer;
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcHair hair = new NpcHair(this);
        private final NpcClothing clothes = new NpcClothing(this, false);

        UniformModel() { super(0, 0, NpcClothing.WIDTH, NpcClothing.HEIGHT); }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            EntityLiving living = (EntityLiving)entity;
            boolean female = femaleAppearance(entity);
            boolean armor = living.getEquipmentInSlot(3) != null;
            chest.showModel = female && !armor;
            clothes.armor(armor, living.getEquipmentInSlot(2) != null, living.getEquipmentInSlot(1) != null);
            EntityMilitaryUnit unit = entity instanceof EntityMilitaryUnit ? (EntityMilitaryUnit)entity : null;
            int details = unit == null ? ((EntityMilitaryTrader)entity).appearanceDetails() : unit.appearanceDetails();
            clothes.civilianLayers(false, false);
            if (unit == null) {
                EntityMilitaryTrader trader = (EntityMilitaryTrader)entity;
                if (renderer.merchantWardrobe(trader) != null) {
                    int variant = trader.clothing();
                    CivilianWardrobe.merchant(trader.displayFaction(), trader.displayRole(), variant, details >>> 14 & 3)
                            .layers(clothes, variant >>> 1, armor || living.getEquipmentInSlot(2) != null);
                }
            }
            boolean covered = living.getEquipmentInSlot(4) != null || unit != null
                    && (unit.uniformRole() == 4 || "cinder_raiders".equals(unit.faction()));
            hair.style(NpcPortrait.haircut(female ? 1 : 0, details, unit != null), female, false, covered, unit != null, !armor);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }
}
