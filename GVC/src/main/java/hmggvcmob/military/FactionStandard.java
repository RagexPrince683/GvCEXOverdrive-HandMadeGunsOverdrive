package hmggvcmob.military;

import cpw.mods.fml.common.registry.GameRegistry;
import hmggvcmob.GVCMobPlus;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import hmggvcmob.world.WorldSavedData_Flag;
import java.util.UUID;
import net.minecraft.world.IBlockAccess;

import java.util.ArrayList;
import java.util.List;

public final class FactionStandard extends BlockContainer {
    public static final int FLAG = 0, BANNER = 1, EMBLEM = 2, WALL_FLAG = 3;
    private static final String[] STYLE = {"flag", "banner", "emblem", "wall_flag"};
    private static final FactionStandard BLOCK = new FactionStandard();

    private FactionStandard() {
        super(Material.cloth);
        setBlockName("gvc_faction_standard");
        setBlockTextureName("minecraft:wool_colored_white");
        setCreativeTab(GVCMobPlus.tabgvcm);
        setHardness(.5F);
        setStepSound(soundTypeCloth);
        setBlockBounds(.08F, 0, .4F, .92F, 1, .6F);
    }

    static void register() {
        GameRegistry.registerBlock(BLOCK, StandardItem.class, "faction_standard");
        GameRegistry.registerTileEntity(StandardTile.class, "GVCOFactionStandard");
    }

    static void recipes() {
        String[] factions = {"maritime", "boreal", "insurgency", "orkhon", "northline", "free_company",
                "crossroads", "dunewatch", "cinder_raiders", "independent", "maharlika", "qadir"};
        int[] dyes = {4, 2, 3, 1, 12, 14, 6, 11, 0, 5};
        for (int i = 0; i < factions.length; i++) {
            for (int style = 0; style < STYLE.length; style++) {
                ItemStack pigment = new ItemStack(Items.dye, 1, dyes[i]);
                Object support = style == FLAG ? Items.stick : style == BANNER ? Items.string : style == WALL_FLAG ? Items.leather : Items.iron_ingot;
                GameRegistry.addShapelessRecipe(stack(factions[i], style),
                        new ItemStack(Blocks.wool, 1, net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE), pigment, support);
            }
        }
    }

    private static ItemStack stack(String faction, int style) {
        ItemStack item = new ItemStack(BLOCK, 1, style);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Faction", faction);
        item.setTagCompound(tag);
        return item;
    }

    @Override public boolean isOpaqueCube() { return false; }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public int getRenderType() { return -1; }
    @Override public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof StandardTile && ((((StandardTile)tile).rotation & 1) != 0)) {
            setBlockBounds(.4F, 0, .06F, .6F, 1F, .94F);
        } else setBlockBounds(.06F, 0, .4F, .94F, 1F, .6F);
    }
    @Override public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) { return null; }
    @Override public TileEntity createNewTileEntity(World world, int metadata) { return new StandardTile(); }

    @Override public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int metadata) {
        if ((metadata == WALL_FLAG || metadata == BANNER) && side >= 2 && side <= 5) {
            return metadata | (side - 2) << 2;
        }
        return metadata;
    }

    @Override public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack item) {
        if (world.isRemote) return;
        String faction = faction(item);
        int style = MathHelper.clamp_int(item.getItemDamage(), FLAG, WALL_FLAG);
        StandardTile tile = at(world, x, y, z);
        if (tile == null) return;
        int rotation = MathHelper.floor_double(placer.rotationYaw * 4 / 360 + .5) & 3;
        if (style == WALL_FLAG || style == BANNER) {
            int[] facing = {2, 0, 3, 1};
            rotation = facing[world.getBlockMetadata(x, y, z) >> 2];
        }
        tile.paint(faction, placer instanceof EntityPlayer ? placer.getUniqueID() : null, style, rotation);
    }

    @Override public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> result = new ArrayList<>();
        StandardTile tile = at(world, x, y, z);
        if (tile != null) result.add(stack(tile.faction, tile.style));
        return result;
    }

    @Override public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        return willHarvest || super.removedByPlayer(world, player, x, y, z, false);
    }

    @Override public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        super.harvestBlock(world, player, x, y, z, metadata);
        world.setBlockToAir(x, y, z);
    }

    @Override @SuppressWarnings("unchecked") public void getSubBlocks(Item item, CreativeTabs tab, List inventory) {
        for (String faction : MilitaryRelations.factions()) for (int style = 0; style < STYLE.length; style++) inventory.add(stack(faction, style));
    }

    private static String faction(ItemStack item) {
        return item.hasTagCompound() ? item.getTagCompound().getString("Faction") : MilitaryRelations.INDEPENDENT;
    }

    static void place(MilitarySiteLayout layout, Occupation post) {
        place(layout.world, post, layout.turn, layout.point(2, 1, 1), layout.point(-2, 1, -1));
    }

    static void place(World world, Occupation post, int rotation, int[]... candidates) {
        post.standard = place(world, post, rotation, FLAG, candidates);
    }

    static void placeBanner(World world, Occupation post, int rotation, int[]... candidates) {
        post.standardBanner = place(world, post, rotation, BANNER, candidates);
    }

    private static int[] place(World world, Occupation post, int rotation, int style, int[][] candidates) {
        if (post.faction().isEmpty()) return new int[0];
        for (int[] candidate : candidates) {
            int x = candidate[0], y = candidate[1], z = candidate[2];
            if (!world.isAirBlock(x, y, z) || !world.getBlock(x, y - 1, z).getMaterial().isSolid()) continue;
            if (y >= world.getActualHeight() - 2 || !world.isAirBlock(x, y + 1, z)
                    || !world.setBlock(x, y, z, BLOCK, style, 2)) continue;
            StandardTile tile = at(world, x, y, z);
            if (tile == null) continue;
            tile.settlement = post.id;
            tile.paint(post.faction(), post.owner, style, rotation);
            tile.markDirty();
            return candidate;
        }
        return new int[0];
    }

    static void update(World world, Occupation post) {
        updateAt(world, post, post.standard);
        updateAt(world, post, post.standardBanner);
    }

    private static void updateAt(World world, Occupation post, int[] point) {
        if (point.length != 3 || !world.getChunkProvider().chunkExists(point[0] >> 4, point[2] >> 4)) return;
        StandardTile tile = at(world, point[0], point[1], point[2]);
        if (tile == null || tile.settlement != null && !post.id.equals(tile.settlement)) return;
        if (tile.settlement == null) {
            tile.settlement = post.id;
            tile.markDirty();
        }
        tile.paint(post.faction(), post.owner, tile.style, tile.rotation);
    }

    static void loaded(World world, StandardTile tile) {
        if (tile.settlement == null) return;
        Occupation post = WorldSavedData_Flag.get(world).byId(tile.settlement);
        if (post != null && (post.faction().isEmpty() || MilitaryRelations.isFaction(post.faction()))
                && (isTile(post.standard, tile) || isTile(post.standardBanner, tile))) {
            tile.paint(post.faction(), post.owner, tile.style, tile.rotation);
        }
    }

    private static boolean isTile(int[] point, StandardTile tile) {
        return point.length == 3 && point[0] == tile.xCoord && point[1] == tile.yCoord && point[2] == tile.zCoord;
    }

    private static StandardTile at(World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof StandardTile ? (StandardTile)tile : null;
    }

    public static final class StandardItem extends ItemBlock {
        public StandardItem(Block block) {
            super(block);
            setHasSubtypes(true);
        }
        @Override public int getMetadata(int metadata) { return metadata; }
        @Override public String getItemStackDisplayName(ItemStack item) {
            return StatCollector.translateToLocalFormatted("gvc.standard." + STYLE[MathHelper.clamp_int(item.getItemDamage(), FLAG, WALL_FLAG)],
                    MilitaryRelations.displayName(faction(item)));
        }
        @Override public int getColorFromItemStack(ItemStack stack, int pass) { return MilitaryRelations.color(faction(stack)); }
    }

    public static final class StandardTile extends TileEntity {
        public String faction = MilitaryRelations.INDEPENDENT, insignia = "independent";
        public boolean custom;
        private UUID settlement;
        public int style, rotation, color = 0x899CA8, accent = 0xE4D6AA;

        void paint(String faction, UUID owner, int style, int rotation) {
            String identity = MilitaryRelations.isFaction(faction) ? faction : MilitaryRelations.INDEPENDENT;
            int primary = TerritoryAtlas.powerColor(identity, owner), trim = TerritoryAtlas.powerAccent(identity, owner);
            String design = MilitaryRelations.insignia(identity);
            boolean player = MilitaryRelations.dynamic(identity) || MilitaryRelations.INDEPENDENT.equals(identity) && owner != null;
            if (identity.equals(this.faction) && design.equals(insignia) && player == custom && style == this.style
                    && rotation == this.rotation && primary == color && trim == accent) return;
            this.faction = identity;
            insignia = design;
            custom = player;
            this.style = style;
            this.rotation = rotation;
            color = primary;
            accent = trim;
            markDirty();
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            faction = tag.getString("Faction");
            if (faction.isEmpty()) faction = MilitaryRelations.INDEPENDENT;
            insignia = tag.hasKey("Insignia") ? tag.getString("Insignia") : MilitaryRelations.insignia(faction);
            custom = tag.hasKey("Custom") ? tag.getBoolean("Custom") : faction.startsWith("player_");
            settlement = MilitaryEconomy.parseUuid(tag.getString("Settlement"));
            style = MathHelper.clamp_int(tag.getInteger("Style"), FLAG, WALL_FLAG);
            rotation = tag.getInteger("Rotation") & 3;
            color = tag.getInteger("Color");
            accent = tag.getInteger("Accent");
        }

        @Override public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setString("Faction", faction);
            tag.setString("Insignia", insignia);
            tag.setBoolean("Custom", custom);
            if (settlement != null) tag.setString("Settlement", settlement.toString());
            tag.setInteger("Style", style);
            tag.setInteger("Rotation", rotation);
            tag.setInteger("Color", color);
            tag.setInteger("Accent", accent);
        }

        @Override public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
        }

        @Override public void onDataPacket(NetworkManager network, S35PacketUpdateTileEntity packet) {
            readFromNBT(packet.func_148857_g());
        }

        @Override public AxisAlignedBB getRenderBoundingBox() {
            return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1.85, zCoord + 1);
        }
    }
}
