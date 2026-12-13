package hmggvcmob.military.client;

import hmggvcmob.GVCMobPlus;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrilla;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.render.RenderInfantry;
import hmggvcmob.render.model.GVCModelGuerrilla;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

public final class RenderMilitaryUnit extends RenderInfantry {
    private final String legacyFaction;
    private final int legacyRole;

    public RenderMilitaryUnit() { this("", 0); }

    public RenderMilitaryUnit(String legacyFaction, int legacyRole) {
        this(new UniformModel(), legacyFaction, legacyRole);
    }

    private RenderMilitaryUnit(UniformModel model, String legacyFaction, int legacyRole) {
        super(model);
        this.legacyFaction = legacyFaction;
        this.legacyRole = legacyRole;
        model.renderer = this;
    }

    @Override protected ResourceLocation getEntityTexture(EntityLiving entity) {
        return NpcTextures.INSTANCE.texture(person(entity));
    }

    @Override protected boolean showEquipmentInsignia(EntityLiving entity) {
        // Draw over real armor, which hides the patch painted on the cloth sleeve.
        return entity.getEquipmentInSlot(3) != null;
    }

    private NpcTextures.Person person(EntityLiving entity) {
        NpcTextures textures = NpcTextures.INSTANCE;
        if (entity instanceof EntityMilitaryTrader) return textures.trader((EntityMilitaryTrader)entity);
        if (!(entity instanceof EntityMilitaryUnit)) {
            String faction = entity.getClass() == GVCEntityGuerrilla.class && !GVCMobPlus.cfg_modeGorC
                    ? "maritime" : legacyFaction;
            return textures.service(entity, faction, faction, legacyRole, 0);
        }
        EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
        String faction = unit.faction();
        String style = faction;
        int tint = 0;
        if (unit.usesPreviewPalette() || "independent".equals(faction) || faction.startsWith("player_")) {
            tint = unit.uniformColor();
        }
        if (faction.startsWith("player_")) {
            NBTTagCompound profile = MilitaryReputationHud.profile(faction);
            String uniform = profile.getString("Uniform");
            if (!uniform.isEmpty() && !"cinder_raiders".equals(uniform)) style = uniform;
            if (tint == 0) tint = profile.getInteger("Secondary");
        }
        int role = unit.uniformRole();
        if (role == 5) role = Wardrobe.ELITE;
        else if (role == 6) role = Wardrobe.VETERAN;
        return textures.service(entity, faction, style, role, tint);
    }

    private static final class UniformModel extends GVCModelGuerrilla {
        private RenderMilitaryUnit renderer;
        private final ModelRenderer chest = NpcChest.attach(this);
        private final NpcClothing clothes = new NpcClothing(this, false);

        UniformModel() { super(0, 0, NpcClothing.WIDTH, NpcClothing.HEIGHT); }

        @Override public void render(Entity entity, float time, float stride, float age, float yaw, float pitch, float scale) {
            EntityLiving living = (EntityLiving)entity;
            NpcTextures.Person person = renderer.person(living);
            boolean armor = living.getEquipmentInSlot(3) != null;
            chest.showModel = person.category == 1 && !armor && !person.pig && !NpcClothing.hasChestPanel(person.look);
            clothes.outfit(person.look, isRiding, armor, living.getEquipmentInSlot(2) != null,
                    living.getEquipmentInSlot(1) != null, living.getEquipmentInSlot(4) != null,
                    person.pig, person.anatomy, person.flair, person.category == 1);
            super.render(entity, time, stride, age, yaw, pitch, scale);
        }
    }
}
