package hmggvcmob.military;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;


final class ArchitectureMaterials {
    static Block uabConcrete() {
        return cpw.mods.fml.common.registry.GameRegistry.findBlock("etfuturum", "concrete");
    }
    static final CreativeTabs TAB = new CreativeTabs("gvcArchitecture") {
        @Override @SideOnly(Side.CLIENT) public Item getTabIconItem() { return Item.getItemFromBlock(HOME); }
    };

    static final Block ASPHALT = new Pavement();
    static final Block PLASTER = new Finish(Material.rock, "plaster", Block.soundTypeStone);
    static final Block TILE = new Finish(Material.rock, "ceramic_floor", Block.soundTypeStone);
    static final Block ROOF = new Finish(Material.rock, "roof_tile", Block.soundTypeStone);
    static final Block ROOF_STAIRS = new BlockStairs(ROOF, 0) {}
            .setBlockName("gvc.architecture.roof_stairs").setCreativeTab(TAB);
    static final Block CANVAS = new Finish(Material.cloth, "tent_canvas", Block.soundTypeCloth);
    static final Block CANVAS_STAIRS = new BlockStairs(CANVAS, 0) {}
            .setBlockName("gvc.architecture.canvas_slope").setCreativeTab(TAB);

    static final ArchitectureFurniture HOME = furniture("domestic_furniture", Material.wood, Block.soundTypeWood,
            form("chair", "upholstery", part(3,0,3,5,8,5), part(11,0,3,13,8,5), part(3,0,11,5,8,13), part(11,0,11,13,8,13),
                    trim(2,7,2,14,9,14), part(2,9,12,14,16,14)),
            form("dining_table", "timber", trim(0,12,1,16,14,15), part(1,0,2,3,12,4), part(13,0,2,15,12,4),
                    part(1,0,12,3,12,14), part(13,0,12,15,12,14)),
            form("sofa", "upholstery", part(0,0,3,16,4,14), trim(1,4,2,15,9,14),
                    trim(1,8,12,15,15,16), trim(0,8,3,2,12,14), trim(14,8,3,16,12,14)),
            form("dresser", "timber", part(1,0,4,15,13,15), trim(0,13,3,16,15,16)));
    static final ArchitectureFurniture HOUSEHOLD = furniture("household_fixtures", Material.rock, Block.soundTypeStone,
            form("sink", "fixture_metal", part(1,0,4,15,11,15), trim(0,11,2,16,13,16), part(7,13,13,9,16,15),
                    trim(2,12,4,14,13,6), trim(2,12,10,14,13,12)),
            form("cooker", "fixture_metal", part(1,0,2,15,12,15), trim(1,12,2,15,14,15),
                    part(3,14,4,7,15,8), part(9,14,9,13,15,13)),
            form("refrigerator", "fixture_metal", part(1,0,3,15,16,16), trim(3,2,1,13,15,3), part(11,7,0,13,12,1)),
            form("toilet", "ceramic_floor", part(5,0,6,11,8,12), trim(3,6,2,13,9,12), part(3,0,12,13,15,16)));
    static final ArchitectureFurniture CIVIC = furniture("civic_furniture", Material.wood, Block.soundTypeWood,
            form("reception_desk", "timber", part(0,0,5,16,13,15), trim(0,13,2,16,15,16), part(2,0,3,14,2,5)),
            form("display_shelves", "timber", part(0,0,11,16,16,15), trim(0,2,2,16,4,14), trim(0,8,2,16,10,14),
                    part(1,4,4,5,8,10), part(9,10,5,14,15,11)),
            form("blackboard", "timber", decor(0,5,13,16,15,15,0), decor(0,4,11,16,6,15,1)),
            form("writing_desk", "timber", trim(1,11,2,15,13,14), part(1,0,3,4,11,13), part(12,0,3,15,11,13)));
    static final ArchitectureFurniture SERVICE = furniture("service_furniture", Material.iron, Block.soundTypeMetal,
            form("field_cot", "canvas_bedding", part(2,0,2,3,6,4), part(13,0,2,14,6,4), part(2,0,12,3,6,14),
                    part(13,0,12,14,6,14), part(2,5,0,14,6,16), trim(2,6,0,14,8,16)),
            form("treatment_cot", "linen", part(1,0,2,3,8,4), part(13,0,12,15,8,14),
                    part(2,6,0,14,8,16), trim(1,8,0,15,10,16), part(1,10,14,15,13,16)),
            form("medical_cabinet", "linen", part(2,0,5,14,16,15), trim(3,5,3,13,13,5)),
            form("radio_console", "control_panel", part(0,0,4,16,11,15), trim(1,11,3,15,14,14),
                    part(1,14,10,5,16,15), part(12,14,11,13,16,12)));
    static final ArchitectureFurniture WORKS = furniture("works_furniture", Material.iron, Block.soundTypeMetal,
            form("tool_bench", "timber", part(0,0,5,5,13,14), part(13,0,4,16,13,14),
                    trim(0,12,2,16,14,16), part(0,14,13,16,16,16)),
            form("pallet", "timber", part(0,0,0,16,2,3), part(0,0,7,16,2,9), part(0,0,13,16,2,16),
                    trim(0,2,0,3,4,16), trim(4,2,0,7,4,16), trim(9,2,0,12,4,16), trim(13,2,0,16,4,16)),
            form("storage_drum", "fixture_metal", part(4,0,3,12,15,13), part(3,2,4,13,13,12),
                    trim(3,3,3,13,5,13), trim(3,10,3,13,12,13)),
            form("freight_rack", "timber", part(0,0,2,2,16,14), part(14,0,2,16,16,14), trim(1,5,2,15,7,14),
                    trim(1,12,2,15,14,14)));
    static final ArchitectureFurniture STREET = furniture("street_furniture", Material.wood, Block.soundTypeWood,
            form("park_bench", "timber", part(1,0,4,3,8,13), part(13,0,4,15,8,13),
                    trim(0,7,2,16,9,13), trim(0,10,12,16,14,14)),
            form("planter", "planter_leaves", part(0,0,0,16,6,16), trim(2,6,2,14,11,14)),
            form("notice_board", "timber", part(1,0,11,3,14,13), part(13,0,11,15,14,13),
                    trim(0,8,9,16,15,12)),
            form("bollard", "fixture_metal", part(4,0,4,12,2,12), part(6,2,6,10,14,10), trim(5,11,5,11,14,11)));

    static final ArchitectureFurniture MACHINE = furniture("industrial_fixtures", Material.iron, Block.soundTypeMetal,
            form("shop_compressor", "fixture_metal", part(1,0,4,15,3,13), trim(3,3,4,13,8,13),
                    trim(2,4,6,14,7,11), part(5,8,5,11,13,12), part(8,11,3,14,13,6), part(12,8,3,14,12,5)),
            form("roller_table", "timber", part(1,0,1,3,9,15), part(13,0,1,15,9,15),
                    trim(2,8,2,14,10,4), trim(2,8,5,14,10,7), trim(2,8,8,14,10,10), trim(2,8,11,14,10,13)),
            form("vent_hood", "fixture_metal", decor(1,6,8,15,11,16,0), decor(3,10,9,13,13,16,1),
                    decor(6,13,11,10,16,16,0)),
            form("electrical_cabinet", "control_panel", part(1,0,6,15,3,15), part(2,3,6,14,16,15),
                    trim(3,8,4,13,14,6), part(10,4,4,12,7,6)));

    private ArchitectureMaterials() {}

    private static ArchitectureFurniture furniture(String id, Material material, Block.SoundType sound,
                                                    ArchitectureFurniture.Form... forms) {
        return new ArchitectureFurniture(id, material, sound, forms);
    }
    private static ArchitectureFurniture.Form form(String name, String trim, int[]... parts) {
        return new ArchitectureFurniture.Form(name, trim, parts);
    }
    private static int[] part(int a, int b, int c, int d, int e, int f) { return new int[]{a,b,c,d,e,f,0,1}; }
    private static int[] trim(int a, int b, int c, int d, int e, int f) { return new int[]{a,b,c,d,e,f,1,1}; }
    private static int[] decor(int a, int b, int c, int d, int e, int f, int trim) {
        return new int[]{a,b,c,d,e,f,trim,0};
    }

    static void register() {
        GameRegistry.registerBlock(ASPHALT, "settlement_asphalt");
        GameRegistry.registerBlock(PLASTER, "building_plaster");
        GameRegistry.registerBlock(TILE, "ceramic_floor");
        GameRegistry.registerBlock(ROOF, "roof_tile");
        GameRegistry.registerBlock(ROOF_STAIRS, "roof_tile_stairs");
        GameRegistry.registerBlock(CANVAS, "tent_canvas");
        GameRegistry.registerBlock(CANVAS_STAIRS, "tent_canvas_slope");
        register(HOME, "domestic_furniture");
        register(HOUSEHOLD, "household_fixtures");
        register(CIVIC, "civic_furniture");
        register(SERVICE, "service_furniture");
        register(WORKS, "works_furniture");
        register(STREET, "street_furniture");
        register(MACHINE, "industrial_fixtures");
        GameRegistry.addShapelessRecipe(new ItemStack(ASPHALT, 6), Blocks.gravel, Blocks.gravel, Blocks.stone, Items.coal);
        GameRegistry.addShapelessRecipe(new ItemStack(PLASTER, 4), Items.clay_ball, Blocks.sand, Blocks.cobblestone);
        GameRegistry.addShapelessRecipe(new ItemStack(TILE, 4), Items.brick, Items.brick, Blocks.quartz_block);
        GameRegistry.addShapelessRecipe(new ItemStack(ROOF, 4), Items.brick, Items.brick, Blocks.hardened_clay);
        GameRegistry.addRecipe(new ItemStack(ROOF_STAIRS, 4), "R  ", "RR ", "RRR", 'R', ROOF);
        GameRegistry.addShapelessRecipe(new ItemStack(CANVAS, 4), Blocks.wool, Items.string, Items.stick);
        GameRegistry.addRecipe(new ItemStack(CANVAS_STAIRS, 4), "C  ", "CC ", "CCC", 'C', CANVAS);
        recipe(HOME, 0, Blocks.wooden_slab, Items.stick);
        recipe(HOME, 1, Blocks.wooden_slab, Items.stick, Items.stick);
        recipe(HOME, 2, Blocks.wool, Blocks.planks, Blocks.fence);
        recipe(HOME, 3, Blocks.planks, Blocks.trapdoor, Items.iron_ingot);
        recipe(HOUSEHOLD, 0, Blocks.stone_slab, Items.bucket, Items.iron_ingot);
        recipe(HOUSEHOLD, 1, Blocks.furnace, Items.iron_ingot, Blocks.stone_slab);
        recipe(HOUSEHOLD, 2, Blocks.iron_block, Blocks.ice, Items.iron_ingot);
        recipe(HOUSEHOLD, 3, Blocks.quartz_block, Items.bucket, Items.clay_ball);
        recipe(CIVIC, 0, Blocks.wooden_slab, Blocks.planks, Blocks.trapdoor);
        recipe(CIVIC, 1, Blocks.bookshelf, Items.stick, Blocks.glass_pane);
        recipe(CIVIC, 2, Blocks.wool, Items.coal, Items.stick);
        recipe(CIVIC, 3, Blocks.planks, Blocks.wooden_slab, Items.paper);
        recipe(SERVICE, 0, Blocks.wool, Items.stick, Items.iron_ingot);
        recipe(SERVICE, 1, Blocks.wool, Items.iron_ingot, Blocks.quartz_block);
        recipe(SERVICE, 2, Blocks.quartz_block, Blocks.glass_pane, Items.iron_ingot);
        recipe(SERVICE, 3, Items.redstone, Items.iron_ingot, Blocks.lever);
        recipe(WORKS, 0, Blocks.crafting_table, Items.iron_ingot, Blocks.wooden_slab);
        recipe(WORKS, 1, Blocks.planks, Items.stick, Blocks.wooden_slab);
        recipe(WORKS, 2, Items.iron_ingot, Items.iron_ingot, Items.bowl);
        recipe(WORKS, 3, Blocks.iron_bars, Blocks.wooden_slab, Items.iron_ingot);
        recipe(STREET, 0, Blocks.fence, Blocks.wooden_slab, Items.stick);
        recipe(STREET, 1, Blocks.stonebrick, Blocks.dirt, Blocks.leaves);
        recipe(STREET, 2, Items.sign, Blocks.fence, Items.paper);
        recipe(STREET, 3, Items.iron_ingot, Blocks.stone_slab, Blocks.torch);
        recipe(MACHINE, 0, Items.cauldron, Items.iron_ingot, Items.redstone);
        recipe(MACHINE, 1, Blocks.wooden_slab, Items.iron_ingot, Items.stick);
        recipe(MACHINE, 2, MilitaryMaterials.CORRUGATED, Blocks.iron_bars, Items.iron_ingot);
        recipe(MACHINE, 3, MilitaryMaterials.STEEL_PLATE, Items.redstone, Blocks.lever);
    }

    private static void register(ArchitectureFurniture block, String id) {
        GameRegistry.registerBlock(block, ArchitectureFurniture.FurnitureItem.class, id);
    }
    private static void recipe(Block block, int shape, Object... materials) {
        GameRegistry.addShapelessRecipe(new ItemStack(block, 1, shape << 2), materials);
    }

    private static class Finish extends Block {
        Finish(Material material, String name, SoundType sound) {
            super(material);
            setBlockName("gvc.architecture." + name);
            setBlockTextureName("gvcmob:architecture/" + name);
            setCreativeTab(TAB);
            setHardness(material == Material.cloth ? .6F : 1.4F);
            setStepSound(sound);
        }
    }

    private static final class Pavement extends Finish {
        private IIcon[] marks;
        Pavement() { super(Material.rock, "asphalt", Block.soundTypeStone); }
        @Override @SideOnly(Side.CLIENT) public void registerBlockIcons(IIconRegister registry) {
            super.registerBlockIcons(registry);
            String[] names = {"cross_ns", "cross_ew", "threshold", "pad"};
            marks = new IIcon[names.length];
            for (int i = 0; i < names.length; i++) marks[i] = registry.registerIcon("gvcmob:architecture/" + names[i]);
        }
        @Override @SideOnly(Side.CLIENT) public IIcon getIcon(int side, int metadata) {
            // The retired centerline values still occur in saved asphalt blocks.
            int marking = metadata - 3;
            return side == 1 && marking >= 0 && marking < marks.length ? marks[marking] : blockIcon;
        }
    }
}
