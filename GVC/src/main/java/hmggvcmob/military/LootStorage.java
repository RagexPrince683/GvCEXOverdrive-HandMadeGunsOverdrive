package hmggvcmob.military;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public final class LootStorage extends BlockContainer {
    enum Kind {
        BARREL("supply_barrel", Material.iron, 1, 15, 14),
        SAFE("safe", Material.iron, 1, 15, 15),
        AMMO("ammo_crate", Material.wood, 1, 15, 10);

        final String id;
        final LootStorage block;

        Kind(String id, Material material, int low, int high, int height) {
            this.id = id;
            block = new LootStorage(id, material, low / 16F, high / 16F, height / 16F);
        }
    }

    private IIcon front, lid;

    private LootStorage(String id, Material material, float low, float high, float height) {
        super(material);
        setBlockName("gvc." + id);
        setBlockTextureName("gvcmob:" + id);
        setCreativeTab(CreativeTabs.tabDecorations);
        setHardness(id.equals("safe") ? 4F : 2F);
        setResistance(id.equals("safe") ? 14F : 5F);
        setStepSound(material == Material.wood ? soundTypeWood : soundTypeMetal);
        setBlockBounds(low, 0F, low, high, height, high);
    }

    static void register() {
        for (Kind kind : Kind.values()) GameRegistry.registerBlock(kind.block, kind.id);
        GameRegistry.registerTileEntity(Storage.class, "GVCORegionalStorage");
        GameRegistry.addRecipe(new ItemStack(Kind.BARREL.block), "ICI", " I ",
                'I', Items.iron_ingot, 'C', Blocks.chest);
        GameRegistry.addRecipe(new ItemStack(Kind.SAFE.block), "III", "ICI", "IRI",
                'I', Items.iron_ingot, 'C', Blocks.chest, 'R', Items.redstone);
        GameRegistry.addRecipe(new ItemStack(Kind.AMMO.block), "ICI", "PPP",
                'I', Items.iron_ingot, 'C', Blocks.chest, 'P', Blocks.planks);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new Storage(); }
    @Override public boolean isOpaqueCube() { return false; }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public int getRenderType() { return 0; }

    @Override @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister registry) {
        blockIcon = registry.registerIcon(getTextureName() + "_side");
        front = registry.registerIcon(getTextureName() + "_front");
        lid = registry.registerIcon(getTextureName() + "_top");
    }

    @Override @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side <= 1 ? lid : side == (meta >= 2 && meta <= 5 ? meta : 3) ? front : blockIcon;
    }

    @Override public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int direction = MathHelper.floor_double(placer.rotationYaw * 4F / 360F + .5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, new int[]{2, 5, 3, 4}[direction], 2);
    }

    @Override public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                               int side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof Storage) ((EntityPlayerMP)player).displayGUIChest((Storage)tile);
        }
        return true;
    }

    @Override public void breakBlock(World world, int x, int y, int z, Block old, int meta) {
        if (!world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof Storage) {
                Storage storage = (Storage)tile;
                for (int slot = 0; slot < storage.getSizeInventory(); slot++) {
                    ItemStack stack = storage.getStackInSlotOnClosing(slot);
                    if (stack == null) continue;
                    EntityItem drop = new EntityItem(world, x + .2 + world.rand.nextFloat() * .6,
                            y + .25, z + .2 + world.rand.nextFloat() * .6, stack);
                    drop.delayBeforeCanPickup = 10;
                    world.spawnEntityInWorld(drop);
                }
            }
        }
        super.breakBlock(world, x, y, z, old, meta);
    }

    public static final class Storage extends TileEntity implements IInventory {
        private final ItemStack[] contents = new ItemStack[27];

        public int getSizeInventory() { return contents.length; }
        public ItemStack getStackInSlot(int slot) { return contents[slot]; }

        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = contents[slot];
            if (stack == null) return null;
            if (stack.stackSize <= count) return getStackInSlotOnClosing(slot);
            ItemStack taken = stack.splitStack(count);
            markDirty();
            return taken;
        }

        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = contents[slot];
            if (stack != null) setInventorySlotContents(slot, null);
            return stack;
        }

        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (stack != null) stack.stackSize = Math.min(stack.stackSize, getInventoryStackLimit());
            contents[slot] = stack;
            markDirty();
        }

        public String getInventoryName() { return getBlockType().getUnlocalizedName() + ".name"; }
        public boolean hasCustomInventoryName() { return false; }
        public int getInventoryStackLimit() { return 64; }
        public boolean isUseableByPlayer(EntityPlayer player) {
            return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                    && player.getDistanceSq(xCoord + .5, yCoord + .5, zCoord + .5) <= 64;
        }
        public void openInventory() {}
        public void closeInventory() {}
        public boolean isItemValidForSlot(int slot, ItemStack stack) { return true; }

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            java.util.Arrays.fill(contents, null);
            NBTTagList items = tag.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                NBTTagCompound entry = items.getCompoundTagAt(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot < contents.length) contents[slot] = ItemStack.loadItemStackFromNBT(entry);
            }
        }

        @Override public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            NBTTagList items = new NBTTagList();
            for (int slot = 0; slot < contents.length; slot++) {
                if (contents[slot] == null) continue;
                NBTTagCompound entry = new NBTTagCompound();
                entry.setByte("Slot", (byte)slot);
                contents[slot].writeToNBT(entry);
                items.appendTag(entry);
            }
            tag.setTag("Items", items);
        }
    }
}
