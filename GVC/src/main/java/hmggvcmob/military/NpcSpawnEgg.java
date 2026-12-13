package hmggvcmob.military;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.util.GVCUtil;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.List;

/** Creative eggs use textual faction and preset IDs so config additions cannot renumber saved stacks. */
final class NpcSpawnEgg extends Item {
    private enum Kind { UNIT, CIVILIAN, TRADER }
    private static final String[] ROLES = {"general", "resources", "weapons", "ammunition", "quartermaster",
            "recruitment", "contract", "medical", "logistics"};
    private static final String[] PEOPLE = {"man", "woman", "boy", "girl"};
    private final Kind kind;
    private IIcon spots;

    private NpcSpawnEgg(Kind kind, String id) {
        this.kind = kind;
        setUnlocalizedName(id);
        setCreativeTab(GVCMobPlus.tabgvcm);
    }

    static void register() {
        register(Kind.UNIT, "military_unit_egg");
        register(Kind.CIVILIAN, "civilian_egg");
        register(Kind.TRADER, "military_trader_egg");
    }

    private static void register(Kind kind, String id) { GameRegistry.registerItem(new NpcSpawnEgg(kind, id), id); }

    private ItemStack variant(String id, String role, int category) {
        ItemStack stack = new ItemStack(this);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("Npc", id);
        if (kind == Kind.TRADER) data.setString("Role", role);
        if (kind == Kind.CIVILIAN) data.setByte("Category", (byte)category);
        stack.setTagCompound(data);
        return stack;
    }

    private String id(ItemStack stack) {
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey("Npc", 8)) {
            return stack.getTagCompound().getString("Npc");
        }
        return kind == Kind.UNIT ? "maritime_rifleman" : "crossroads";
    }

    private static String role(ItemStack stack) {
        return stack.hasTagCompound() && stack.getTagCompound().hasKey("Role", 8)
                ? stack.getTagCompound().getString("Role") : "general";
    }

    private static int category(ItemStack stack) {
        return stack.hasTagCompound() ? stack.getTagCompound().getByte("Category") & 3 : 0;
    }

    @Override @SideOnly(Side.CLIENT)
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        if (kind == Kind.UNIT) {
            for (UnitPresets.Preset preset : UnitPresets.all()) list.add(variant(preset.id, "", 0));
            return;
        }
        for (String faction : MilitaryRelations.factions()) {
            if (kind == Kind.CIVILIAN) {
                for (int category = 0; category < PEOPLE.length; category++) list.add(variant(faction, "", category));
            } else if (!MilitaryRelations.permanentlyHostile(faction)) {
                for (String role : ROLES) list.add(variant(faction, role, 0));
            }
        }
    }

    @Override public String getItemStackDisplayName(ItemStack stack) {
        String id = id(stack);
        UnitPresets.Preset preset = kind == Kind.UNIT ? UnitPresets.get(id) : null;
        if (kind == Kind.UNIT && preset == null) return super.getItemStackDisplayName(stack);
        String person = kind == Kind.UNIT ? preset.name : kind == Kind.TRADER
                ? StatCollector.translateToLocal("gvc.military.gui.role." + role(stack))
                : StatCollector.translateToLocal("gvc.spawn_egg." + PEOPLE[category(stack)]);
        return StatCollector.translateToLocalFormatted("gvc.spawn_egg.name",
                MilitaryRelations.displayName(preset == null ? id : preset.faction), person);
    }

    @Override public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
                                       int side, float hitX, float hitY, float hitZ) {
        double top = side == 1 && world.getBlock(x, y, z).getRenderType() == 11 ? .5 : 0;
        x += Facing.offsetsXForSide[side];
        y += Facing.offsetsYForSide[side];
        z += Facing.offsetsZForSide[side];
        if (!world.canMineBlock(player, x, y, z) || !player.canPlayerEdit(x, y, z, side, stack)) return false;
        if (world.isRemote) return true;
        String id = id(stack);
        UnitPresets.Preset preset = kind == Kind.UNIT ? UnitPresets.get(id) : null;
        if (kind == Kind.UNIT ? preset == null : !MilitaryRelations.isFaction(id)) return false;
        String role = role(stack);
        if (kind == Kind.TRADER && (MilitaryRelations.permanentlyHostile(id) || !Arrays.asList(ROLES).contains(role))) return false;
        EntityLiving npc = kind == Kind.UNIT ? new EntityMilitaryUnit(world)
                : kind == Kind.CIVILIAN ? new EntityCivilian(world) : new EntityMilitaryTrader(world);
        npc.setLocationAndAngles(x + .5, y + top, z + .5, player.rotationYaw, 0);
        if (kind == Kind.UNIT) {
            ((EntityMilitaryUnit)npc).configure(preset, null, null);
            ((EntityMilitaryUnit)npc).updateUniform();
        } else if (kind == Kind.CIVILIAN) {
            ((EntityCivilian)npc).placeFromEgg(id, category(stack));
        } else {
            ((EntityMilitaryTrader)npc).placeFromEgg(id, role);
        }
        if (stack.hasDisplayName()) npc.setCustomNameTag(stack.getDisplayName());
        npc.func_110163_bv(); // Persistence, matching a named spawn egg.
        return GVCUtil.spawnFromItem(world, npc, player, stack);
    }

    @Override @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister icons) {
        itemIcon = icons.registerIcon("spawn_egg");
        spots = icons.registerIcon("spawn_egg_overlay");
    }

    @Override @SideOnly(Side.CLIENT) public boolean requiresMultipleRenderPasses() { return true; }
    @Override @SideOnly(Side.CLIENT) public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        return pass == 0 ? itemIcon : spots;
    }

    @Override @SideOnly(Side.CLIENT) public int getColorFromItemStack(ItemStack stack, int pass) {
        if (pass == 0) return kind == Kind.CIVILIAN ? 0xd3bb89 : kind == Kind.TRADER ? 0xa38d79 : 0x525b55;
        UnitPresets.Preset preset = kind == Kind.UNIT ? UnitPresets.get(id(stack)) : null;
        return MilitaryRelations.secondaryColor(preset == null ? id(stack) : preset.faction);
    }
}
