package hmggvcmob.military;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Oriented storage, counters and canvas screens for furnished GVCO buildings. */
final class BlockInteriorFixture extends Block {
    private static final int[] FRONT = {2, 5, 3, 4};
    private final float thickness, height;
    private IIcon front, top;

    BlockInteriorFixture(String id, Material material, float thickness, float height, SoundType sound) {
        super(material);
        this.thickness = thickness;
        this.height = height;
        setBlockName("gvc." + id).setBlockTextureName("gvcmob:" + id).setCreativeTab(CreativeTabs.tabDecorations);
        setHardness(material == Material.iron ? 1.8F : .75F).setStepSound(sound);
        bounds(0);
    }

    @Override public boolean isOpaqueCube() { return false; }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public int getRenderType() { return 0; }

    @Override public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack item) {
        world.setBlockMetadataWithNotify(x, y, z, MathHelper.floor_double(placer.rotationYaw * 4F / 360F + .5F) & 3, 2);
    }

    @Override public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z));
    }

    @Override public void setBlockBoundsForItemRender() { bounds(0); }

    @Override public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    private void bounds(int turn) {
        float border = (1F - thickness) / 2F;
        if ((turn & 1) == 0) setBlockBounds(0, 0, border, 1, height, 1 - border);
        else setBlockBounds(border, 0, 0, 1 - border, height, 1);
    }

    @Override @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister registry) {
        blockIcon = registry.registerIcon(getTextureName() + "_side");
        front = registry.registerIcon(getTextureName() + "_front");
        top = registry.registerIcon(getTextureName() + "_top");
    }

    @Override @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side <= 1 ? top : side == FRONT[meta & 3] ? front : blockIcon;
    }
}
