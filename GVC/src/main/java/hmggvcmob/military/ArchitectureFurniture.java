package hmggvcmob.military;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

/** Four furniture forms share a block ID. Their oriented parts are also the physical collision geometry. */
public final class ArchitectureFurniture extends Block implements ArchitecturalMesh {
    private static int renderId = -1;
    private final Form[] forms;
    private final IIcon[][] icons = new IIcon[4][2];

    ArchitectureFurniture(String id, Material material, SoundType sound, Form... forms) {
        super(material);
        this.forms = forms;
        setBlockName("gvc." + id);
        setCreativeTab(ArchitectureMaterials.TAB);
        setHardness(material == Material.iron ? 1.5F : .7F);
        setStepSound(sound);
    }

    public static void setRenderId(int id) { renderId = id; }
    @Override public int getRenderType() { return renderId; }
    @Override public boolean isOpaqueCube() { return false; }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public int damageDropped(int metadata) { return metadata & 12; }

    @Override public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack item) {
        int turn = (MathHelper.floor_double(placer.rotationYaw / 90F + .5F) + 2) & 3;
        world.setBlockMetadataWithNotify(x, y, z, damageDropped(item.getItemDamage()) | turn, 2);
    }

    @Override @SuppressWarnings("unchecked")
    public void getSubBlocks(Item item, CreativeTabs tab, List output) {
        for (int form = 0; form < forms.length; form++) output.add(new ItemStack(item, 1, form << 2));
    }

    @Override public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float[] bounds = form(world.getBlockMetadata(x, y, z)).bounds[world.getBlockMetadata(x, y, z) & 3];
        setBlockBounds(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
    }

    @Override @SuppressWarnings("rawtypes")
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List output, Entity entity) {
        for (float[] box : boxes(world.getBlockMetadata(x, y, z))) {
            if (box[7] == 0) continue;
            setBlockBounds(box[0], box[1], box[2], box[3], box[4], box[5]);
            super.addCollisionBoxesToList(world, x, y, z, mask, output, entity);
        }
        setBlockBoundsBasedOnState(world, x, y, z);
    }

    @Override public float[][] boxes(IBlockAccess world, int x, int y, int z, int meta) {
        return boxes(meta);
    }

    public float[][] boxes(int meta) { return form(meta).parts[meta & 3]; }
    private Form form(int meta) { return forms[(meta >> 2) & 3]; }

    @Override @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister registry) {
        for (int i = 0; i < forms.length; i++) {
            icons[i][0] = registry.registerIcon("gvcmob:architecture/" + forms[i].id);
            icons[i][1] = registry.registerIcon("gvcmob:architecture/" + forms[i].trim);
        }
    }

    @Override @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) { return icon(metadata, 0); }

    @SideOnly(Side.CLIENT)
    public IIcon icon(int metadata, int trim) { return icons[(metadata >> 2) & 3][trim]; }

    static final class Form {
        final String id, trim;
        final float[][][] parts = new float[4][][];
        final float[][] bounds = new float[4][6];

        Form(String id, String trim, int[]... cuboids) {
            this.id = id;
            this.trim = trim;
            for (int turn = 0; turn < 4; turn++) {
                parts[turn] = new float[cuboids.length][];
                float[] limit = bounds[turn];
                for (int i = 0; i < 3; i++) limit[i] = 1;
                for (int i = 0; i < cuboids.length; i++) {
                    int[] p = cuboids[i];
                    int minX = turn == 0 ? p[0] : turn == 1 ? 16 - p[5] : turn == 2 ? 16 - p[3] : p[2];
                    int maxX = turn == 0 ? p[3] : turn == 1 ? 16 - p[2] : turn == 2 ? 16 - p[0] : p[5];
                    int minZ = turn == 0 ? p[2] : turn == 1 ? p[0] : turn == 2 ? 16 - p[5] : 16 - p[3];
                    int maxZ = turn == 0 ? p[5] : turn == 1 ? p[3] : turn == 2 ? 16 - p[2] : 16 - p[0];
                    float[] box = {minX / 16F, p[1] / 16F, minZ / 16F, maxX / 16F, p[4] / 16F, maxZ / 16F, p[6], p[7]};
                    parts[turn][i] = box;
                    for (int edge = 0; edge < 3; edge++) {
                        limit[edge] = Math.min(limit[edge], box[edge]);
                        limit[edge + 3] = Math.max(limit[edge + 3], box[edge + 3]);
                    }
                }
            }
        }
    }

    public static final class FurnitureItem extends ItemBlock {
        public FurnitureItem(Block block) {
            super(block);
            setHasSubtypes(true);
        }
        @Override public int getMetadata(int damage) { return damage & 12; }
        @Override public String getUnlocalizedName(ItemStack item) {
            return "tile.gvc.architecture." + ((ArchitectureFurniture) field_150939_a).form(item.getItemDamage()).id;
        }
    }
}
