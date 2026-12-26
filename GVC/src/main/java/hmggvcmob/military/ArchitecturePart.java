package hmggvcmob.military;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static hmggvcmob.military.ArchitectureCatalog.*;

/** The same cached part arrays drive chunk rendering, collision, picking and inventory geometry. */
public final class ArchitecturePart extends Block implements ArchitecturalMesh {
    private static final Map<String, ArchitecturePart> blocks = new HashMap<>();
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};
    private static int renderId = -1;
    private final Family family;
    private final Mesh[][] meshes;
    private final IIcon[] icons;
    private IIcon insert;

    private ArchitecturePart(Family family) {
        super(family.category.equals("timber") ? Material.wood : family.category.equals("metal") ? Material.iron
                : family.category.equals("glazing") ? Material.glass : Material.rock);
        this.family = family;
        icons = new IIcon[family.materials.length];
        setBlockName("gvc." + family.id);
        setCreativeTab(ArchitectureMaterials.TAB);
        setLightOpacity(family.opacity);
        setHardness(getMaterial() == Material.wood ? 1.5F : 2F);
        setStepSound(getMaterial() == Material.wood ? soundTypeWood : getMaterial() == Material.iron ? soundTypeMetal
                : getMaterial() == Material.glass ? soundTypeGlass : soundTypeStone);
        meshes = family.bake();
    }

    static ArchitecturePart lookup(String id) {
        ArchitecturePart block = blocks.get(id);
        if (block == null) throw new IllegalStateException("Missing architectural state " + id);
        return block;
    }

    static void register() {
        Map<String, ItemStack> stock = new HashMap<>();
        int index = 0;
        for (Family family : INSTANCE.families) {
            ArchitecturePart block = new ArchitecturePart(family);
            GameRegistry.registerBlock(block, PartItem.class, family.id);
            blocks.put(family.id, block);
            for (int i = 0; i < family.materials.length; i++) {
                String name = family.materials[i];
                ItemStack result = new ItemStack(block, 1, family.item(i));
                if (family.stock()) stock.put(name, result);
                if (!INSTANCE.available(name, MilitaryConfig.excludedFinishes)) continue;
                if (family.stock()) {
                    // Separate the three pigment banks by the aggregate. Accept equivalent ore entries.
                    String aggregate = index == 0 ? "stone" : index == 1 ? "cobblestone" : "sandstone";
                    Object input = OreDictionary.getOres(aggregate).isEmpty()
                            ? (index == 0 ? Blocks.stone : index == 1 ? Blocks.cobblestone : Blocks.sandstone) : aggregate;
                    if (name.equals("basalt") || name.equals("blackstone")) {
                        Block supplied = GameRegistry.findBlock("etfuturum", name);
                        if (supplied != null && supplied != Blocks.air)
                            GameRegistry.addShapelessRecipe(result.copy(), supplied, Items.flint);
                    }
                    GameRegistry.addRecipe(new ShapelessOreRecipe(new ItemStack(block, 4, i),
                            input, Items.clay_ball, new ItemStack(Items.dye, 1, i), Items.flint));
                } else {
                    // One stock block and a pattern of six positions in the crafting grid.
                    ItemStack base = stock.get(name);
                    if (base == null) throw new IllegalStateException("Unregistered stock " + name);
                    String cells = "012345";
                    for (int bit = 0; bit < 6; bit++)
                        cells = cells.replace((char) ('0' + bit), (index & 1 << bit) != 0 ? 's' : ' ');
                    GameRegistry.addRecipe(result, "BP ", cells.substring(0, 3), cells.substring(3),
                            'B', base, 'P', Items.paper, 's', Items.stick);
                    GameRegistry.addShapelessRecipe(base.copy(), result);
                }
            }
            index++;
        }
    }

    public static void setRenderId(int id) { renderId = id; }
    @Override public int getRenderType() { return renderId; }
    @Override public boolean isOpaqueCube() { return family != null && family.stock() && family.opacity == 15; }
    @Override public boolean getBlocksMovement(IBlockAccess access, int x, int y, int z) {
        return family.functional && (access.getBlockMetadata(x, y, z) & 2) != 0;
    }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public boolean isNormalCube() { return family != null && family.stock() && family.opacity == 15; }
    @Override public int damageDropped(int meta) { return family.item(family.material(meta)); }

    @Override @SideOnly(Side.CLIENT)
    public int getRenderBlockPass() { return family.render.equals("cutout") ? 1 : 0; }

    @Override @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister registry) {
        for (int i = 0; i < icons.length; i++)
            icons[i] = registry.registerIcon(INSTANCE.material.get(family.materials[i]).texture);
        if (!family.trim.isEmpty()) insert = registry.registerIcon(INSTANCE.material.get(family.trim).texture);
    }

    @Override @SideOnly(Side.CLIENT) public IIcon getIcon(int side, int meta) { return icon(meta, 0); }
    @Override @SideOnly(Side.CLIENT) public IIcon icon(int meta, int layer) {
        return layer == 1 ? insert : icons[family.material(meta)];
    }

    @Override @SideOnly(Side.CLIENT) @SuppressWarnings("unchecked")
    public void getSubBlocks(Item item, CreativeTabs tab, List output) {
        for (int i = 0; i < family.materials.length; i++) {
            if (INSTANCE.available(family.materials[i], MilitaryConfig.excludedFinishes))
                output.add(new ItemStack(item, 1, family.item(i)));
        }
    }

    @Override public int onBlockPlaced(World world, int x, int y, int z, int side,
                                       float hitX, float hitY, float hitZ, int damage) {
        int face = side == 2 ? 0 : side == 5 ? 1 : side == 3 ? 2 : side == 4 ? 3 : 0;
        return family.rotate(damageDropped(damage), face);
    }

    // Sneaking preserves the clicked wall normal; otherwise use the placing player's yaw.
    @Override public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase owner, ItemStack stack) {
        if (family.stock()) return;
        int turn = MathHelper.floor_double(owner.rotationYaw / 90F + .5F) + 2;
        if (!owner.isSneaking() || family.functional)
            world.setBlockMetadataWithNotify(x, y, z, family.rotate(damageDropped(stack.getItemDamage()), turn), 3);
    }

    @Override public boolean rotateBlock(World world, int x, int y, int z, ForgeDirection axis) {
        if (family.stock() || axis != ForgeDirection.UP && axis != ForgeDirection.DOWN) return false;
        return world.setBlockMetadataWithNotify(x, y, z, family.rotate(world.getBlockMetadata(x, y, z),
                axis == ForgeDirection.UP ? 1 : 3), 3);
    }

    @Override public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                               int side, float hitX, float hitY, float hitZ) {
        if (!family.functional || player.isSneaking()) return false;
        if (world.isRemote) return true;
        int meta = world.getBlockMetadata(x, y, z);
        int low = y, high = y;
        if (family.shape.equals("door") || family.shape.equals("roller")) {
            while (low > 0 && world.getBlock(x, low - 1, z) == this && world.getBlockMetadata(x, low - 1, z) == meta) low--;
            while (high < 255 && world.getBlock(x, high + 1, z) == this && world.getBlockMetadata(x, high + 1, z) == meta) high++;
        }
        for (int row = low; row <= high; row++) {
            if (!player.canPlayerEdit(x, row, z, side, player.getHeldItem())) return false;
            for (float[] part : meshes[family.pose(meta ^ 2)][0].parts) {
                if (part[7] == 0) continue;
                AxisAlignedBB target = AxisAlignedBB.getBoundingBox(x + part[0], row + part[1], z + part[2],
                        x + part[3], row + part[4], z + part[5]);
                if (!world.checkNoEntityCollision(target)) return false;
            }
        }
        for (int row = low; row <= high; row++) world.setBlockMetadataWithNotify(x, row, z, meta ^ 2, 3);
        return true;
    }

    private Mesh mesh(IBlockAccess world, int x, int y, int z, int meta) {
        int mask = 0;
        if (family.arms != null && world != null) {
            for (int i = 0; i < 4; i++) {
                Block adjacent = world.getBlock(x + DX[i], y, z + DZ[i]);
                if (adjacent.isOpaqueCube() || adjacent instanceof ArchitecturePart
                        && family.connection.equals(((ArchitecturePart) adjacent).family.connection)) mask |= 1 << i;
            }
        }
        return meshes[family.pose(meta)][mask];
    }

    @Override public float[][] boxes(IBlockAccess world, int x, int y, int z, int meta) {
        return mesh(world, x, y, z, meta).parts;
    }

    @Override public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float[] b = mesh(world, x, y, z, world.getBlockMetadata(x, y, z)).limits;
        setBlockBounds(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    @Override @SuppressWarnings("rawtypes")
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List output, Entity entity) {
        for (float[] b : boxes(world, x, y, z, world.getBlockMetadata(x, y, z))) {
            if (b[7] == 0) continue;
            AxisAlignedBB hit = AxisAlignedBB.getBoundingBox(x+b[0], y+b[1], z+b[2], x+b[3], y+b[4], z+b[5]);
            if (hit.intersectsWith(mask)) output.add(hit);
        }
    }

    @Override public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        MovingObjectPosition nearest = null;
        double distance = Double.MAX_VALUE;
        for (float[] b : boxes(world, x, y, z, world.getBlockMetadata(x, y, z))) {
            AxisAlignedBB shape = AxisAlignedBB.getBoundingBox(x+b[0], y+b[1], z+b[2], x+b[3], y+b[4], z+b[5]);
            MovingObjectPosition hit = shape.calculateIntercept(start, end);
            if (hit != null && start.squareDistanceTo(hit.hitVec) < distance) {
                distance = start.squareDistanceTo(hit.hitVec);
                nearest = new MovingObjectPosition(x, y, z, hit.sideHit, hit.hitVec);
            }
        }
        return nearest;
    }

    public static final class PartItem extends ItemBlock {
        public PartItem(Block block) { super(block); setHasSubtypes(true); }
        @Override public int getMetadata(int damage) { return damage; }
        @Override public String getUnlocalizedName(ItemStack stack) {
            Family group = ((ArchitecturePart) field_150939_a).family;
            return "tile.gvc." + group.id + "." + group.materials[group.material(stack.getItemDamage())];
        }
    }
}
