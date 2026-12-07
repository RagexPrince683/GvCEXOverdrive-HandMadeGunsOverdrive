package hmggvcmob.military;

import hmggvcmob.GVCMobPlus;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TerritoryAtlas extends Item {
    public static final int SIDE = 19;
    public static final int TERRITORY_PAGE = 0, DIRECTORY_PAGE = 1, OUTPOST_PAGE = 2,
            ALIGNMENT_PAGE = 3, REGIONS_PAGE = 4, SETTLEMENTS_PAGE = 5;
    private static Item item;

    private TerritoryAtlas() {
        setUnlocalizedName("gvc_regional_atlas");
        setTextureName("minecraft:map_filled");
        setCreativeTab(GVCMobPlus.tabgvcm);
        setMaxStackSize(1);
    }

    static void register() {
        item = new TerritoryAtlas();
        cpw.mods.fml.common.registry.GameRegistry.registerItem(item, "regional_atlas");
        cpw.mods.fml.common.registry.GameRegistry.addShapelessRecipe(new ItemStack(item), Items.filled_map, Items.compass, Items.book);
    }

    @Override public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player instanceof EntityPlayerMP) send((EntityPlayerMP)player, TERRITORY_PAGE, "");
        return stack;
    }

    private static int step(MilitaryRegions regions) { return Math.max(24, regions.width() / 8); }
    private static long tile(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x, z); }

    static void visit(EntityPlayer player) {
        World world = player.worldObj;
        if (!MilitaryRegions.enabled(world) || MilitarySites.isShowcase(world)) return;
        MilitaryRegions regions = MilitaryRegions.get(world);
        int scale = step(regions);
        int x = Math.floorDiv(MathHelper.floor_double(player.posX), scale);
        int z = Math.floorDiv(MathHelper.floor_double(player.posZ), scale);
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        int dim = world.provider.dimensionId;
        Set<Long> discovered = account.atlas.computeIfAbsent(dim, dimension -> new HashSet<>());
        boolean changed = false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int sx = (x + dx) * scale + scale / 2, sz = (z + dz) * scale + scale / 2;
            if (dx == 0 && dz == 0 || world.getChunkProvider().chunkExists(sx >> 4, sz >> 4)) {
                changed |= discovered.add(tile(x + dx, z + dz));
            }
        }
        if (MilitaryConfig.fastTravelDiscovery) {
            for (Occupation post : WorldSavedData_Flag.get(world).near(MathHelper.floor_double(player.posX),
                    MathHelper.floor_double(player.posZ), 36)) {
                if (SiteSignificance.travel(post) && account.discovered.size() < 2048
                        && player.getDistanceSq(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5) <= 36 * 36) {
                    changed |= account.discovered.putIfAbsent(post.id, post.faction()) == null;
                }
            }
        }
        if (changed) economy.markDirty();
        AtlasTerrain.get(world).visit(world, MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posZ));
        regions.establish(world, regions.key(world, MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posZ)));
    }

    static boolean visible(EntityPlayer player, MilitaryEconomy.Account account, Occupation post) {
        World world = player.worldObj;
        if (!MilitaryConfig.atlasDiscovery || account.discovered.containsKey(post.id)) return true;
        int size = step(MilitaryRegions.get(world));
        return account.atlas.getOrDefault(world.provider.dimensionId, java.util.Collections.emptySet())
                .contains(tile(Math.floorDiv(post.flagPos[0], size), Math.floorDiv(post.flagPos[2], size)));
    }

    static void checkTravel(EntityPlayerMP player, String destination) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextTravelSurvey) return;
        account.nextTravelSurvey = now + 20;
        UUID id = MilitaryEconomy.parseUuid(destination);
        Occupation post = id == null ? null : WorldSavedData_Flag.get(player.worldObj).byId(id);
        if (post != null && visible(player, account, post)) SettlementTravel.check(player, account, post);
    }

    static void center(EntityPlayerMP player, Integer x, Integer z) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        account.chartX = x;
        account.chartZ = z;
        account.chartDimension = player.worldObj.provider.dimensionId;
    }

    public static String powerName(String faction, UUID owner) {
        if (owner == null || !MilitaryRelations.INDEPENDENT.equals(faction)) return MilitaryRelations.displayName(faction);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        if (account != null && !account.charterName.isEmpty()) return account.charterName;
        com.mojang.authlib.GameProfile profile = net.minecraft.server.MinecraftServer.getServer().func_152358_ax().func_152652_a(owner);
        return profile == null || profile.getName() == null ? MilitaryRelations.displayName(faction) : profile.getName();
    }

    public static int powerColor(String faction, UUID owner) {
        if (owner == null || !MilitaryRelations.INDEPENDENT.equals(faction)) return MilitaryRelations.color(faction);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        return account == null ? MilitaryRelations.color(faction) : account.charterColor;
    }

    static int powerAccent(String faction, UUID owner) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (profile == null) return 0xE6D09B;
        MilitaryEconomy.Account account = owner == null ? null : MilitaryEconomy.get().findAccount(owner);
        return account == null || !MilitaryRelations.INDEPENDENT.equals(faction) ? profile.accentColor : account.charterAccent;
    }

    static void send(EntityPlayerMP player, int openPage, String result) {
        Occupation local = TerritoryCapture.nearbyPost(player);
        if (openPage == OUTPOST_PAGE && local != null && local.classification() == Occupation.Classification.SETTLEMENT) openPage = SETTLEMENTS_PAGE;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account existing = economy.findAccount(player.getUniqueID());
        if (openPage == -1 && result.isEmpty() && local == null
                && (existing == null || existing.lastAtlas == null)) return;
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        boolean refresh = openPage == -1 && result.isEmpty();
        if (refresh && now < account.nextAtlasRefresh) return;
        account.nextAtlasRefresh = now + 18;
        if (openPage >= 0) center(player, null, null);
        NBTTagCompound packet = snapshot(player, account, true, account.chartX, account.chartZ);
        if (local != null) {
            packet.setTag("Outpost", landmark(player, account, local, true, now,
                    SettlementTravel.combatLocked(player, account, now), packet.getInteger("OriginX"), packet.getInteger("OriginZ")));
        }
        packet.setBoolean("HasAtlas", true);
        if (refresh && packet.equals(account.lastAtlas)) return;
        account.lastAtlas = (NBTTagCompound)packet.copy();
        packet.setInteger("OpenPage", openPage);
        if (!result.isEmpty()) packet.setString("Result", result);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, packet);
    }

    static void sendJourneyMap(EntityPlayerMP player, Integer x, Integer z) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextJourneyMapRefresh) return;
        account.nextJourneyMapRefresh = now + 40;
        NBTTagCompound snapshot = snapshot(player, account, false, x, z);
        snapshot.setInteger("OpenPage", -2);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, snapshot);
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ) {
        World world = player.worldObj;
        NBTTagCompound packet = new NBTTagCompound();
        packet.setInteger("Dimension", world.provider.dimensionId);
        if (chart) MilitaryRelations.writeFactions(packet, account.owner);
        if (!MilitaryRegions.enabled(world)) return packet;
        MilitaryRegions regions = MilitaryRegions.get(world);
        int px = MathHelper.floor_double(player.posX), pz = MathHelper.floor_double(player.posZ);
        int step = step(regions);
        boolean pinned = chartX != null && (!chart || account.chartDimension == world.provider.dimensionId);
        int centerX = pinned ? chartX : px, centerZ = pinned ? chartZ : pz;
        int minX = Math.floorDiv(centerX, step) - SIDE / 2, minZ = Math.floorDiv(centerZ, step) - SIDE / 2;
        Set<Long> known = account.atlas.getOrDefault(world.provider.dimensionId, java.util.Collections.emptySet());
        Map<Long, Integer> regionIndex = new HashMap<>();
        NBTTagList labels = new NBTTagList();
        int[] cells = new int[SIDE * SIDE], flags = new int[cells.length], recognition = new int[cells.length];
        NBTTagList powers = new NBTTagList();
        Map<String, Integer> influenceBits = new HashMap<>();
        for (String faction : MilitaryRelations.factions()) {
            if (!MilitaryRelations.available(faction) || MilitaryRelations.permanentlyHostile(faction)
                    || MilitaryRelations.INDEPENDENT.equals(faction)) continue;
            influenceBits.put(faction, 1 << powers.tagCount());
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Name", MilitaryRelations.displayName(faction));
            row.setInteger("Color", MilitaryRelations.color(faction));
            powers.appendTag(row);
        }
        for (int z = 0; z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            int sx = minX + x, sz = minZ + z;
            if (MilitaryConfig.atlasDiscovery && !known.contains(tile(sx, sz))) continue;
            int bx = sx * step + step / 2, bz = sz * step + step / 2;
            long key = regions.key(world, bx, bz);
            int label = regionIndex.computeIfAbsent(key, cell -> {
                MilitaryRegions.Control control = regions.control(world, cell);
                NBTTagCompound row = new NBTTagCompound();
                row.setIntArray("Coordinates", new int[]{MilitaryRegions.x(cell), MilitaryRegions.z(cell)});
                row.setString("Climate", control.original.biome);
                row.setString("Civilization", control.original.civilization);
                row.setString("Controller", powerName(control.controller.faction, control.controller.owner));
                row.setString("Faction", control.controller.faction);
                row.setInteger("Color", powerColor(control.controller.faction, control.controller.owner));
                row.setBoolean("Contested", control.contested);
                NBTTagList influence = new NBTTagList();
                control.influence.entrySet().stream().sorted((a, b) -> Integer.compare(b.getValue(), a.getValue())).limit(6).forEach(entry -> {
                    NBTTagCompound power = new NBTTagCompound();
                    power.setString("Name", powerName(entry.getKey().faction, entry.getKey().owner));
                    power.setInteger("Score", entry.getValue());
                    influence.appendTag(power);
                });
                row.setTag("Influence", influence);
                labels.appendTag(row);
                return labels.tagCount();
            });
            int index = x + z * SIDE;
            cells[index] = label;
            recognition[index] = influenceMask(world, bx, bz, influenceBits);
            if (NoMansLand.hostileEdge(world, regions, bx, bz, Math.min(step / 2, MilitaryConfig.borderBiomeWidth + 10))) flags[index] = 1;
        }
        if (chart) packet.setIntArray("Terrain", surface(world, known, minX, minZ, step));
        NBTTagList landmarks = new NBTTagList();
        long now = MilitaryEconomy.now();
        java.util.List<Occupation> posts = WorldSavedData_Flag.get(world).inBounds(minX * step, minZ * step,
                (minX + SIDE) * step - 1, (minZ + SIDE) * step - 1);
        posts.removeIf(post -> !visible(player, account, post));
        posts.sort(java.util.Comparator.<Occupation>comparingDouble(post -> Math.hypot(post.flagPos[0] - centerX, post.flagPos[2] - centerZ))
                .thenComparing(post -> post.id));
        boolean combat = chart && SettlementTravel.combatLocked(player, account, now);
        for (Occupation post : posts.subList(0, Math.min(128, posts.size()))) {
            NBTTagCompound row = landmark(player, account, post, chart, now, combat, minX * step, minZ * step);
            if (chart) row.setInteger("Recognition", influenceMask(world, post.flagPos[0], post.flagPos[2], influenceBits));
            landmarks.appendTag(row);
        }
        packet.setIntArray("Tiles", cells);
        packet.setIntArray("Flags", flags);
        packet.setIntArray("MilitaryInfluence", recognition);
        packet.setTag("InfluenceFactions", powers);
        if (chart) packet.setInteger("PlayerInfluence", influenceMask(world, px, pz, influenceBits));
        packet.setInteger("Scale", step);
        packet.setInteger("PlayerX", px - minX * step);
        packet.setInteger("PlayerZ", pz - minZ * step);
        packet.setInteger("OriginX", minX * step);
        packet.setInteger("OriginZ", minZ * step);
        packet.setTag("Regions", labels);
        packet.setTag("Landmarks", landmarks);
        if (chart) packet.setTag("Roads", MilitaryRoads.chart(world, posts.subList(0, Math.min(128, posts.size()))));
        return packet;
    }

    private static int influenceMask(World world, int x, int z, Map<String, Integer> bits) {
        int mask = 0;
        for (String faction : TerritorialRecognition.influence(world, x, z).keySet()) mask |= bits.getOrDefault(faction, 0);
        return mask;
    }

    private static NBTTagCompound landmark(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post, boolean chart,
                                           long now, boolean combat, int originX, int originZ) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Id", post.id.toString());
        row.setString("Type", post.type);
        row.setString("SiteName", SiteNames.fallback(post.type));
        row.setInteger("X", post.flagPos[0] - originX);
        row.setInteger("Z", post.flagPos[2] - originZ);
        row.setInteger("Y", post.flagPos[1]);
        row.setString("Controller", powerName(post.faction(), post.owner));
        row.setString("Faction", post.faction());
        row.setInteger("Color", powerColor(post.faction(), post.owner));
        row.setBoolean("Contested", post.attacked);
        row.setBoolean("Civilian", post.classification() == Occupation.Classification.SETTLEMENT);
        MilitarySites.Definition definition = MilitarySites.definition(post.type);
        if (definition != null) row.setString("Layout", definition.layout);
        SiteSignificance kind = SiteSignificance.of(post);
        row.setString("Kind", kind.id);
        if (!chart) return row;
        row.setInteger("Strategic", kind.captureReward);
        row.setInteger("Size", post.footprint > 0 ? post.footprint * 2 + 1 : definition == null ? 0 : definition.width);
        row.setInteger("Distance", (int)Math.round(Math.hypot(player.posX - post.flagPos[0], player.posZ - post.flagPos[2])));
        row.setString("Civilization", post.civilization());
        row.setString("Classification", post.classification().name());
        row.setInteger("Services", post.traders().size());
        if (MilitaryRegions.enabled(player.worldObj)) {
            MilitaryRegions regions = MilitaryRegions.get(player.worldObj);
            long key = regions.key(player.worldObj, post.flagPos[0], post.flagPos[2]);
            row.setIntArray("Region", new int[]{MilitaryRegions.x(key), MilitaryRegions.z(key)});
            row.setString("Climate", regions.original(player.worldObj, key).biome);
        }
        SettlementTravel.describe(row, player, account, post, now, combat);
        TerritoryCapture.describe(player, post, row);
        return row;
    }

    private static int[] surface(World world, Set<Long> known, int minX, int minZ, int step) {
        AtlasTerrain terrain = AtlasTerrain.get(world);
        int samples = AtlasTerrain.SUBDIVISIONS, side = SIDE * samples;
        int[] surface = new int[side * side];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            if (!known.contains(tile(minX + x / samples, minZ + z / samples))) continue;
            int bx = minX * step + (2 * x + 1) * step / (2 * samples);
            int bz = minZ * step + (2 * z + 1) * step / (2 * samples);
            surface[z * side + x] = terrain.sample(bx, bz);
        }
        return surface;
    }

    static void writeSettlementLocation(EntityPlayerMP player, NBTTagCompound hud) {
        World world = player.worldObj;
        if (MilitarySites.isShowcase(world)) return;
        int x = MathHelper.floor_double(player.posX), z = MathHelper.floor_double(player.posZ);
        for (Occupation post : WorldSavedData_Flag.get(world).near(x, z, 128)) {
            if (post.classification() != Occupation.Classification.SETTLEMENT || !post.contains(player.posX, player.posZ)
                    || Math.abs(player.posY - post.flagPos[1]) > (post.isUnderground() ? 4 : 32)
                    || MilitarySites.loadedChunk(world, post.flagPos[0] >> 4, post.flagPos[2] >> 4) == null) continue;
            hud.setString("SettlementType", post.type);
            hud.setString("SettlementName", SiteNames.fallback(post.type));
            hud.setString("SettlementFaction", powerName(post.faction(), post.owner));
            break;
        }
    }

    static void readDiscovery(MilitaryEconomy.Account account, NBTTagCompound tag) {
        NBTTagList rows = tag.getTagList("Atlas", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            Set<Long> visited = new HashSet<>();
            int[] cells = row.getIntArray("Visited");
            for (int p = 0; p + 1 < cells.length; p += 2) visited.add(tile(cells[p], cells[p + 1]));
            account.atlas.put(row.getInteger("Dimension"), visited);
        }
    }

    static void writeDiscovery(MilitaryEconomy.Account account, NBTTagCompound tag) {
        NBTTagList rows = new NBTTagList();
        for (Map.Entry<Integer, Set<Long>> dimension : account.atlas.entrySet()) {
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Dimension", dimension.getKey());
            int[] cells = new int[dimension.getValue().size() * 2];
            int position = 0;
            for (long key : dimension.getValue()) {
                cells[position++] = MilitaryRegions.x(key);
                cells[position++] = MilitaryRegions.z(key);
            }
            row.setIntArray("Visited", cells);
            rows.appendTag(row);
        }
        tag.setTag("Atlas", rows);
    }
}
