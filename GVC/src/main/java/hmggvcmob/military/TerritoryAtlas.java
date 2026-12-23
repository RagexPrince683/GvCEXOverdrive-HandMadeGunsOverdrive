package hmggvcmob.military;

import hmggvcmob.GVCMobPlus;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public final class TerritoryAtlas extends Item {
    public static final int SIDE = 49, STEP = 32;
    private static final int TERRITORY_MAP_PAGE = 16;
    public static final int NO_MANS_LAND = 1, CONTESTED = 2, FRIENDLY_OVERLAP = 4, ISOLATED = 8, SURVEYED = 16;
    public static final int REGIONAL_CONTESTED = 32, REGIONAL_OCCUPIED = 64;
    public static final int TERRITORY_PAGE = 0, DIRECTORY_PAGE = 1, OUTPOST_PAGE = 2,
            ALIGNMENT_PAGE = 3, REGIONS_PAGE = 4, SETTLEMENTS_PAGE = 5;
    private static Item item;
    private static final Map<MilitaryEconomy.Account, NBTTagCompound> journeyCharts = new WeakHashMap<>();
    private static long snapshots, snapshotNanos;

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
        if (MilitarySites.isShowcase(world)) return;
        MilitaryRegions regions = MilitaryRegions.enabled(world) ? MilitaryRegions.get(world) : null;
        int scale = regions == null ? 24 : step(regions);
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
                if (post.travelDestination() && account.discovered.size() < 2048
                        && player.getDistanceSq(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5) <= 36 * 36) {
                    if (account.discovered.putIfAbsent(post.id, post.faction()) == null) {
                        CampaignProgress.discovery(player, post);
                        changed = true;
                    }
                }
            }
        }
        if (changed) economy.markDirty();
        if (regions != null) {
            long key = regions.key(world, MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posZ));
            regions.establish(world, key);
            CampaignProgress.region(player, key);
        }
    }

    static boolean visible(EntityPlayer player, MilitaryEconomy.Account account, Occupation post) {
        return post.dimension() == player.dimension && (FactionOffice.controls(account.owner, post)
                || locallyVisible(player, post) || charted(player, account, post));
    }

    static boolean charted(EntityPlayer player, MilitaryEconomy.Account account, Occupation post) {
        World world = player.worldObj;
        if (!MilitaryConfig.atlasDiscovery || account.discovered.containsKey(post.id)) return true;
        int size = MilitaryRegions.enabled(world) ? step(MilitaryRegions.get(world)) : 24;
        return account.atlas.getOrDefault(world.provider.dimensionId, java.util.Collections.emptySet())
                .contains(tile(Math.floorDiv(post.flagPos[0], size), Math.floorDiv(post.flagPos[2], size)));
    }

    private static boolean locallyVisible(EntityPlayer player, Occupation post) {
        if (post.dimension() != player.dimension) return false;
        int x = MathHelper.floor_double(player.posX), z = MathHelper.floor_double(player.posZ);
        if (WorldSavedData_Flag.catalogVisible(x, z, post)) return true;
        for (SettlementFootprint part : post.bounds()) {
            if (part.contains(player.posX, player.posY, player.posZ)) return true;
        }
        return false;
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
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (!MilitaryRelations.INDEPENDENT.equals(faction)) {
            if (profile != null) return profile.name;
            if (faction != null && faction.startsWith("player_")) {
                return StatCollector.translateToLocal("gvc.military.owner.player_faction");
            }
            return faction == null ? "" : faction;
        }
        if (owner == null || MinecraftServer.getServer() == null) return MilitaryRelations.displayName(faction);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        if (account != null && !account.charterName.isEmpty()) return account.charterName;
        String name = account == null ? "" : account.knownName;
        if (name.isEmpty()) {
            com.mojang.authlib.GameProfile cached = MinecraftServer.getServer().func_152358_ax().func_152652_a(owner);
            if (cached != null && cached.getName() != null) name = cached.getName();
        }
        return name.isEmpty() ? StatCollector.translateToLocal("gvc.military.owner.personal_holding")
                : StatCollector.translateToLocalFormatted("gvc.military.owner.named_holding", name);
    }

    public static int powerColor(String faction, UUID owner) {
        if (owner == null || !MilitaryRelations.INDEPENDENT.equals(faction)) return MilitaryRelations.color(faction);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        return account == null ? MilitaryRelations.color(faction) : account.charterColor;
    }

    static String captureCommanderName(Occupation site) {
        if (site.captureCommander == null) return "";
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(site.captureCommander);
        if (account != null && !account.knownName.isEmpty()) return account.knownName;
        com.mojang.authlib.GameProfile profile = net.minecraft.server.MinecraftServer.getServer().func_152358_ax()
                .func_152652_a(site.captureCommander);
        return profile == null || profile.getName() == null ? "" : profile.getName();
    }

    static int powerAccent(String faction, UUID owner) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (profile == null) return 0xE6D09B;
        MilitaryEconomy.Account account = owner == null ? null : MilitaryEconomy.get().findAccount(owner);
        return account == null || !MilitaryRelations.INDEPENDENT.equals(faction) ? profile.accentColor : account.charterAccent;
    }

    static void send(EntityPlayerMP player, int openPage, String result) {
        send(player, openPage, result, null);
    }

    static void send(EntityPlayerMP player, int openPage, String result, Occupation focus) {
        if (openPage == OUTPOST_PAGE) openPage = SETTLEMENTS_PAGE;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        boolean refresh = openPage == -1 && result.isEmpty();
        if (refresh && now < account.nextAtlasRefresh) return;
        account.nextAtlasRefresh = now + 18;
        if (openPage >= 0) {
            QuestTraining.event(player, "atlas");
            center(player, null, null);
        }
        NBTTagCompound packet = snapshot(player, account, true, account.chartX, account.chartZ);
        writeCatalogue(player, account, packet, focus, now);
        if (refresh && packet.equals(account.lastAtlas)) return;
        NBTTagCompound previous = account.lastAtlas;
        account.lastAtlas = (NBTTagCompound)packet.copy();
        if (openPage < 0 && previous != null && previous.getInteger("Dimension") == packet.getInteger("Dimension")
                && previous.getInteger("OriginX") == packet.getInteger("OriginX")
                && previous.getInteger("OriginZ") == packet.getInteger("OriginZ")
                && java.util.Arrays.equals(previous.getIntArray("Terrain"), packet.getIntArray("Terrain"))) {
            packet.removeTag("Terrain");
        }
        packet.setInteger("OpenPage", openPage);
        if (focus != null) packet.setString("FocusSite", focus.id.toString());
        if (!result.isEmpty()) packet.setString("Result", result);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, packet);
    }

    static void sendJourneyMap(EntityPlayerMP player, Integer x, Integer z, int scale) {
        int span = Math.max(512, Math.min(60000000, scale));
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextJourneyMapRefresh) return;
        account.nextJourneyMapRefresh = now + 40;
        int centerX = x == null ? MathHelper.floor_double(player.posX) : x;
        int centerZ = z == null ? MathHelper.floor_double(player.posZ) : z;
        boolean mapOpen = x != null && z != null;
        NBTTagCompound snapshot = mapSnapshot(player, account, centerX, centerZ, span, mapOpen, 0);
        snapshot.setInteger("OpenPage", -2);
        if (snapshot.equals(journeyCharts.get(account))) return;
        journeyCharts.put(account, snapshot);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, snapshot);
    }

    static void sendJourneyMap(EntityPlayerMP player, int x, int z, int span, int page) {
        if (page < 0) throw new IllegalArgumentException("Invalid territorial map page");
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextJourneyMapRefresh) return;
        account.nextJourneyMapRefresh = now + 4;
        NBTTagCompound snapshot = mapSnapshot(player, account, x, z, Math.max(512, Math.min(60000000, span)), true, page);
        snapshot.setInteger("OpenPage", -2);
        if (snapshot.equals(journeyCharts.get(account))) return;
        journeyCharts.put(account, snapshot);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, snapshot);
    }

    private static NBTTagCompound mapSnapshot(EntityPlayerMP player, MilitaryEconomy.Account account, int centerX, int centerZ,
                                               int span, boolean includeTerritories, int page) {
        int half = span / 2;
        int west = Math.max(-29998000, centerX - half), north = Math.max(-29998000, centerZ - half);
        int east = Math.min(29998000, centerX + half), south = Math.min(29998000, centerZ + half);
        NBTTagCompound packet = new NBTTagCompound();
        packet.setInteger("Dimension", player.dimension);
        packet.setInteger("OriginX", west);
        packet.setInteger("OriginZ", north);
        packet.setInteger("Scale", 1);
        packet.setLong("PoliticalRevision", WorldSavedData_Flag.get(player.worldObj).territorialRevision());
        if (includeTerritories && !MilitarySites.isShowcase(player.worldObj)) {
            MilitaryRegions regions = MilitaryRegions.enabled(player.worldObj) ? MilitaryRegions.get(player.worldObj) : null;
            List<MilitaryRegions.MapRegion> mapRegions = regions == null ? java.util.Collections.emptyList()
                    : regions.mapRegions(player.worldObj, west, north, east, south, page * TERRITORY_MAP_PAGE, TERRITORY_MAP_PAGE);
            NBTTagList territories = new NBTTagList();
            for (MilitaryRegions.MapRegion region : mapRegions) territories.appendTag(mapRegion(player, account, region));
            packet.setTag("Territories", territories);
            packet.setInteger("TerritoriesPage", page);
            packet.setBoolean("TerritoriesMore", mapRegions.size() == TERRITORY_MAP_PAGE);
        }
        packet.setInteger("MapCenterX", centerX);
        packet.setInteger("MapCenterZ", centerZ);
        packet.setInteger("MapSpan", span);
        appendMapLandmarks(player, account, packet, west, north, east, south, centerX, centerZ);
        return packet;
    }

    private static NBTTagCompound mapRegion(EntityPlayerMP player, MilitaryEconomy.Account account,
                                             MilitaryRegions.MapRegion region) {
        NBTTagCompound row = new NBTTagCompound();
        row.setLong("Id", region.key);
        row.setString("Key", Long.toString(region.key));
        row.setString("Name", region.control.name);
        row.setString("Civilization", region.identity.civilization);
        row.setString("Biome", region.identity.biome);
        row.setString("Climate", region.identity.biome);
        row.setInteger("FoundingColor", MilitaryRelations.color(region.identity.civilization));
        TerritorialInfluence.Power authority = region.control.authority;
        row.setString("Faction", authority == null ? "" : authority.faction);
        row.setString("Owner", authority == null || authority.owner == null ? "" : authority.owner.toString());
        row.setString("Controller", authority == null ? "" : powerName(authority.faction, authority.owner));
        row.setInteger("Color", authority == null ? 0x687166 : powerColor(authority.faction, authority.owner));
        row.setBoolean("Contested", region.control.contested);
        row.setBoolean("Occupied", authority != null && !region.control.civilization.equals(authority.faction));
        row.setBoolean("ContestedRegion", region.control.contested);
        row.setBoolean("OccupiedRegion", authority != null && !region.control.civilization.equals(authority.faction));
        row.setInteger("Logistics", region.control.logistics);
        row.setBoolean("ExternalBoundary", region.externalBoundary);
        if (!region.geometry.polygons.isEmpty()) {
            row.setInteger("LabelX", region.geometry.polygons.get(0).anchorX);
            row.setInteger("LabelZ", region.geometry.polygons.get(0).anchorZ);
        }
        if (region.control.hub != null) {
            row.setString("HubId", region.control.hub.id.toString());
            row.setString("HubType", region.control.hub.type);
            row.setString("HubName", region.control.hub.displayName());
            row.setInteger("HubX", region.control.hub.flagPos[0]);
            row.setInteger("HubY", region.control.hub.flagPos[1]);
            row.setInteger("HubZ", region.control.hub.flagPos[2]);
        }
        if (!region.identity.civilization.isEmpty()) {
            row.setString("FoundingName", powerName(region.identity.civilization, null));
        }
        NBTTagList polygons = new NBTTagList();
        int[] rectangles = new int[region.geometry.rectangles.size() * 4];
        int position = 0;
        for (WorldSpaceTerritoryGeometry.Rectangle rectangle : region.geometry.rectangles) {
            rectangles[position++] = rectangle.x;
            rectangles[position++] = rectangle.z;
            rectangles[position++] = rectangle.width;
            rectangles[position++] = rectangle.height;
        }
        row.setIntArray("FillRectangles", rectangles);
        for (WorldSpaceTerritoryGeometry.Polygon polygon : region.geometry.polygons) {
            NBTTagCompound shape = new NBTTagCompound();
            shape.setInteger("AnchorX", polygon.anchorX);
            shape.setInteger("AnchorZ", polygon.anchorZ);
            NBTTagList rings = new NBTTagList();
            for (int[] ring : polygon.rings) rings.appendTag(new NBTTagIntArray(ring));
            shape.setTag("Rings", rings);
            polygons.appendTag(shape);
        }
        row.setTag("Polygons", polygons);
        return row;
    }

    private static NBTTagCompound regionSummary(NBTTagCompound region) {
        NBTTagCompound summary = new NBTTagCompound();
        for (String key : new String[]{"Key", "Name", "Civilization", "Climate", "FoundingName", "HubName", "HubType"}) {
            if (region.hasKey(key)) summary.setTag(key, region.getTag(key).copy());
        }
        summary.setString("RegionName", region.getString("Name"));
        summary.setString("RegionKey", region.getString("Key"));
        summary.setString("Authority", region.getString("Controller"));
        summary.setInteger("Color", region.getInteger("FoundingColor"));
        summary.setInteger("AuthorityColor", region.getInteger("Color"));
        summary.setInteger("Logistics", region.getInteger("Logistics"));
        summary.setBoolean("OccupiedRegion", region.getBoolean("OccupiedRegion"));
        summary.setBoolean("ContestedRegion", region.getBoolean("ContestedRegion"));
        return summary;
    }

    private static void appendMapLandmarks(EntityPlayerMP player, MilitaryEconomy.Account account, NBTTagCompound packet,
                                           int west, int north, int east, int south, int centerX, int centerZ) {
        NBTTagList landmarks = new NBTTagList();
        if (!MilitarySites.isShowcase(player.worldObj)) {
            List<Occupation> posts = WorldSavedData_Flag.get(player.worldObj).inBounds(west, north, east, south);
            posts.removeIf(post -> !visible(player, account, post));
            posts.sort(java.util.Comparator.<Occupation>comparingInt(post -> post.attacked ? -1 : post.category().ordinal())
                    .thenComparingDouble(post -> Math.hypot(post.flagPos[0] - centerX, post.flagPos[2] - centerZ))
                    .thenComparing(post -> post.id));
            long now = MilitaryEconomy.now();
            boolean combat = !posts.isEmpty() && SettlementTravel.combatLocked(player, account, now);
            for (Occupation post : posts.subList(0, Math.min(128, posts.size()))) {
                landmarks.appendTag(landmark(player, account, post, false, now, combat, west, north));
            }
        }
        packet.setTag("Landmarks", landmarks);
    }

    static void clear(MilitaryEconomy.Account account) {
        journeyCharts.remove(account);
    }

    static NBTTagCompound metrics() {
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("Snapshots", snapshots);
        data.setLong("SnapshotNanos", snapshotNanos);
        data.setTag("Network", MilitaryNetwork.atlasMetrics());
        return data;
    }

    /** Debugger export uses the same snapshot as the clients and adds jurisdiction detail. */
    static String exportPolitical(EntityPlayerMP player, int x, int z, int scale) throws java.io.IOException {
        MilitarySystem.requireServerThread();
        if (scale != 32 && scale != 64 && scale != 128 && scale != 256) throw new IllegalArgumentException("Invalid political scale");
        World world = player.worldObj;
        NBTTagCompound packet = snapshot(player, MilitaryEconomy.get().account(player.getUniqueID()), false, x, z, scale);
        int originX = packet.getInteger("OriginX"), originZ = packet.getInteger("OriginZ");
        int[] flags = packet.getIntArray("Flags"), jurisdiction = new int[flags.length], ready = new int[flags.length];
        MilitaryRegions regions = MilitaryRegions.enabled(world) ? MilitaryRegions.get(world) : null;
        Map<Long, MilitaryRegions.Sovereignty> sovereignties = new HashMap<>();
        ChartPowers patrolPowers = new ChartPowers();
        for (int index = 0; index < flags.length; index++) {
            if ((flags[index] & SURVEYED) == 0) continue;
            int bx = originX + index % SIDE * scale + scale / 2, bz = originZ + index / SIDE * scale + scale / 2;
            MilitaryRegions.Sovereignty regional = regions == null ? null
                    : sovereignties.computeIfAbsent(regions.key(world, bx, bz), key -> regions.sovereignty(world, key));
            TerritorialInfluence.Area area = TerritorialInfluence.at(world, bx, bz, regional);
            jurisdiction[index] = patrolPowers.index(area.jurisdiction);
            ready[index] = area.support == null ? 0 : 1;
        }
        packet.setIntArray("PatrolJurisdiction", jurisdiction);
        packet.setIntArray("PatrolSupport", ready);
        packet.setTag("PatrolPowers", patrolPowers.labels);
        return java.util.Base64.getEncoder().encodeToString(net.minecraft.nbt.CompressedStreamTools.compress(packet));
    }

    static void ownershipChanged(World world) {
        for (Object entry : world.playerEntities) {
            if (!(entry instanceof EntityPlayerMP)) continue;
            MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(((EntityPlayerMP)entry).getUniqueID());
            if (account != null) {
                account.nextAtlasRefresh = account.nextJourneyMapRefresh = 0;
                portfolios.remove(account);
            }
        }
    }

    private static void writeCatalogue(EntityPlayerMP player, MilitaryEconomy.Account account, NBTTagCompound packet,
                                       Occupation focus, long now) {
        World world = player.worldObj;
        if (MilitarySites.isShowcase(world)) return;
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        int px = MathHelper.floor_double(player.posX), pz = MathHelper.floor_double(player.posZ);
        int originX = packet.getInteger("OriginX"), originZ = packet.getInteger("OriginZ");
        List<Occupation> local = registry.settlementsAt(player.posX, player.posY, player.posZ);
        String current = local.isEmpty() ? "" : local.get(0).id.toString();
        packet.setString("CurrentSettlement", current);
        Map<String, NBTTagCompound> mapped = new HashMap<>();
        NBTTagList landmarks = packet.getTagList("Landmarks", 10);
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound row = landmarks.getCompoundTagAt(i);
            mapped.put(row.getString("Id"), row);
        }
        Map<UUID, Occupation> nearby = new LinkedHashMap<>();
        for (Occupation post : local) nearby.put(post.id, post);
        if (focus != null) nearby.put(focus.id, focus);
        for (Occupation post : registry.catalogNearby(px, pz)) {
            if (nearby.size() >= 128) break;
            nearby.putIfAbsent(post.id, post);
        }
        Portfolio portfolio = portfolios.get(account);
        if (portfolio == null || portfolio.registry != registry || now >= portfolio.refreshAt) {
            portfolio = new Portfolio(registry, now, account.owner);
            portfolios.put(account, portfolio);
        }
        for (Occupation post : portfolio.sites) {
            if (nearby.size() >= 256) break;
            if (registry.byId(post.id) == post && (FactionOffice.controls(account.owner, post)
                    || MilitaryEconomy.get().revenue.donated(account.owner, post))) nearby.putIfAbsent(post.id, post);
        }
        NBTTagList rows = new NBTTagList();
        boolean combat = !nearby.isEmpty() && SettlementTravel.combatLocked(player, account, now);
        for (Occupation post : nearby.values()) {
            String id = post.id.toString();
            if (!mapped.containsKey(id)) rows.appendTag(landmark(player, account, post, true, now, combat, originX, originZ));
        }
        // Chart entries already in Landmarks only need a reference. Player-local rows can be outside the viewport.
        packet.setTag("NearbySettlements", rows);
        packet.setLong("SettlementRevision", registry.territorialRevision());
        MilitaryEconomy.get().revenue.describe(account.owner, packet);
    }

    private static final Map<MilitaryEconomy.Account, Portfolio> portfolios = new java.util.WeakHashMap<>();

    private static final class Portfolio {
        final WorldSavedData_Flag registry;
        final long refreshAt;
        final List<Occupation> sites;

        Portfolio(WorldSavedData_Flag registry, long now, UUID viewer) {
            this.registry = registry;
            refreshAt = now + 200;
            sites = registry.settlements();
            sites.removeIf(site -> !FactionOffice.controls(viewer, site)
                    && !MilitaryEconomy.get().revenue.donated(viewer, site));
        }
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ) {
        return snapshot(player, account, chart, chartX, chartZ, STEP);
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ, int scale) {
        return snapshot(player, account, chart, chartX, chartZ, scale, scale);
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ, int scale, int landmarkScale) {
        return snapshot(player, account, chart, chartX, chartZ, scale, landmarkScale, true);
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ, int scale, int landmarkScale,
                                          boolean respectDiscovery) {
        long started = System.nanoTime();
        World world = player.worldObj;
        int dimension = world.provider.dimensionId;
        NBTTagCompound packet = new NBTTagCompound();
        packet.setInteger("Dimension", dimension);
        if (chart) MilitaryRelations.writeFactions(packet, account.owner);
        MilitaryRegions regions = MilitaryRegions.enabled(world) ? MilitaryRegions.get(world) : null;
        int discoveryStep = regions == null ? 24 : step(regions);
        int px = MathHelper.floor_double(player.posX), pz = MathHelper.floor_double(player.posZ);
        boolean pinned = chartX != null && (!chart || account.chartDimension == dimension);
        int centerX = pinned ? chartX : px, centerZ = pinned ? chartZ : pz;
        int originX = (Math.floorDiv(centerX, scale) - SIDE / 2) * scale;
        int originZ = (Math.floorDiv(centerZ, scale) - SIDE / 2) * scale;
        Set<Long> known = account.atlas.getOrDefault(dimension, java.util.Collections.emptySet());
        boolean showcase = MilitarySites.isShowcase(world);
        AtlasTerrain terrain = AtlasTerrain.get(world);
        WorldSavedData_Flag sites = WorldSavedData_Flag.get(world);
        NBTTagList labels = new NBTTagList();
        int[] cells = new int[SIDE * SIDE], control = new int[cells.length], flags = new int[cells.length],
                localControl = new int[cells.length];
        for (int z = 0; !showcase && z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            int bx = originX + x * scale, bz = originZ + z * scale;
            int index = x + z * SIDE;
            if ((chart || respectDiscovery) && !charted(known, discoveryStep, bx, bz, scale)) continue;
            flags[index] = SURVEYED;
        }
        if (chart) packet.setIntArray("Terrain", surface(account, terrain, known, originX, originZ, discoveryStep, dimension));
        NBTTagList landmarks = new NBTTagList();
        long now = MilitaryEconomy.now();
        int landmarkWest = (Math.floorDiv(centerX, landmarkScale) - SIDE / 2) * landmarkScale;
        int landmarkNorth = (Math.floorDiv(centerZ, landmarkScale) - SIDE / 2) * landmarkScale;
        List<Occupation> posts = sites.inBounds(landmarkWest, landmarkNorth,
                landmarkWest + SIDE * landmarkScale - 1, landmarkNorth + SIDE * landmarkScale - 1);
        posts.removeIf(post -> !visible(player, account, post));
        posts.sort(java.util.Comparator.<Occupation>comparingInt(post -> post.attacked ? -1 : post.category().ordinal())
                .thenComparingDouble(post -> Math.hypot(post.flagPos[0] - centerX, post.flagPos[2] - centerZ))
                .thenComparing(post -> post.id));
        posts = posts.subList(0, Math.min(128, posts.size()));
        boolean combat = !posts.isEmpty() && SettlementTravel.combatLocked(player, account, now);
        for (Occupation post : posts) {
            landmarks.appendTag(landmark(player, account, post, chart, now, combat, originX, originZ));
        }
        packet.setIntArray("Tiles", cells);
        packet.setIntArray("Control", control);
        packet.setIntArray("Flags", flags);
        packet.setIntArray("LocalControl", localControl);
        if (chart) {
            packet.setInteger("PlayerX", px - originX);
            packet.setInteger("PlayerZ", pz - originZ);
        }
        packet.setTag("InfluenceFactions", new NBTTagList());
        packet.setInteger("Scale", scale);
        packet.setInteger("OriginX", originX);
        packet.setInteger("OriginZ", originZ);
        packet.setTag("Landmarks", landmarks);
        if (chart && regions != null && !showcase) {
            List<MilitaryRegions.MapRegion> mapRegions = regions.mapRegions(world, originX, originZ,
                    originX + SIDE * scale, originZ + SIDE * scale, 0, 4096);
            NBTTagList territories = new NBTTagList();
            for (MilitaryRegions.MapRegion region : mapRegions) {
                NBTTagCompound record = mapRegion(player, account, region);
                territories.appendTag(record);
                labels.appendTag(regionSummary(record));
            }
            packet.setTag("Territories", territories);
        }
        packet.setTag("Regions", labels);
        if (chart && regions != null) packet.setTag("Roads", MilitaryRoads.chart(world, posts));
        snapshots++;
        snapshotNanos += System.nanoTime() - started;
        return packet;
    }

    static void describeRegion(EntityPlayerMP player, MilitaryEconomy.Account account,
                                       MilitaryRegions.Sovereignty regional, NBTTagCompound row) {
        row.setString("RegionName", regional.name);
        row.setString("RegionKey", Long.toString(regional.key));
        if (row.hasKey("Key")) row.setString("Name", regional.name);
        if (regional.authority != null) {
            row.setString("Authority", powerName(regional.authority.faction, regional.authority.owner));
            row.setInteger("AuthorityColor", powerColor(regional.authority.faction, regional.authority.owner));
            row.setBoolean("OccupiedRegion", !regional.civilization.equals(regional.authority.faction));
        }
        row.setBoolean("ContestedRegion", regional.contested);
        row.setInteger("Logistics", regional.logistics);
        if (regional.hub != null && visible(player, account, regional.hub)) {
            row.setString("HubType", regional.hub.type);
            row.setString("HubName", regional.hub.displayName());
        }
    }

    private static boolean charted(Set<Long> known, int discoveryStep, int x, int z, int scale) {
        if (!MilitaryConfig.atlasDiscovery) return true;
        if (scale == STEP) return charted(known, discoveryStep, x + scale / 2, z + scale / 2);
        for (int tx = Math.floorDiv(x, discoveryStep); tx <= Math.floorDiv(x + scale - 1, discoveryStep); tx++) {
            for (int tz = Math.floorDiv(z, discoveryStep); tz <= Math.floorDiv(z + scale - 1, discoveryStep); tz++) {
                if (!known.contains(tile(tx, tz))) return false;
            }
        }
        return true;
    }

    private static boolean charted(Set<Long> known, int discoveryStep, int x, int z) {
        return !MilitaryConfig.atlasDiscovery || known.contains(tile(Math.floorDiv(x, discoveryStep), Math.floorDiv(z, discoveryStep)));
    }

    private static final class ChartPowers {
        final Map<TerritorialInfluence.Power, Integer> ids = new LinkedHashMap<>();
        final NBTTagList labels = new NBTTagList();

        int index(TerritorialInfluence.Power power) {
            if (power == null) return 0;
            return ids.computeIfAbsent(power, key -> {
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Key", key.faction + "/" + (key.owner == null ? "" : key.owner));
                row.setString("Name", powerName(key.faction, key.owner));
                row.setInteger("Color", powerColor(key.faction, key.owner));
                MilitaryRelations.describeIdentity(row, key.faction);
                labels.appendTag(row);
                return labels.tagCount();
            });
        }

    }

    private static NBTTagCompound landmark(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post, boolean chart,
                                           long now, boolean combat, int originX, int originZ) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Id", post.id.toString());
        row.setString("Type", post.type);
        row.setString("SiteName", post.displayName());
        row.setString("Category", post.category().name());
        row.setInteger("X", post.flagPos[0] - originX);
        row.setInteger("Z", post.flagPos[2] - originZ);
        row.setInteger("Y", post.flagPos[1]);
        row.setString("Controller", powerName(post.faction(), post.owner));
        row.setString("Faction", post.faction());
        MilitaryRelations.describeIdentity(row, post.faction());
        row.setInteger("Color", powerColor(post.faction(), post.owner));
        row.setInteger("Accent", powerAccent(post.faction(), post.owner));
        row.setBoolean("Contested", post.attacked);
        row.setBoolean("TravelSite", post.travelDestination());
        row.setBoolean("Capturable", post.capturable());
        row.setString("Relationship", relationship(player, account, post));
        if (MilitaryRegions.enabled(player.worldObj)) {
            MilitaryRegions regions = MilitaryRegions.get(player.worldObj);
            long key = regions.key(player.worldObj, post.flagPos[0], post.flagPos[2]);
            MilitaryRegions.Sovereignty regional = regions.sovereignty(player.worldObj, key);
            describeRegion(player, account, regional, row);
            row.setBoolean("RegionalHub", regional.hub == post);
            row.setBoolean("OpposingInstallation", regional.authority != null && post.occupied()
                    && post.category() != SettlementCategory.CITY && post.category() != SettlementCategory.TOWN
                    && regional.authority.opposes(TerritorialInfluence.power(post)));
            row.setIntArray("Region", new int[]{MilitaryRegions.x(key), MilitaryRegions.z(key)});
            row.setString("Climate", regions.original(player.worldObj, key).biome);
            row.setString("FoundingFaction", regional.civilization);
            if (!regional.civilization.isEmpty()) row.setString("FoundingName", powerName(regional.civilization, null));
        }
        if (!chart) {
            SettlementTravel.describe(row, player, account, post, now, combat);
            row.removeTag("TravelRemaining");
            row.removeTag("TravelDuration");
            row.removeTag("TravelDiscount");
            row.removeTag("TravelVisits");
            return row;
        }
        MilitarySites.Definition definition = MilitarySites.definition(post.type);
        row.setInteger("Size", post.footprint > 0 ? post.footprint * 2 + 1 : definition == null ? 0 : definition.width);
        row.setInteger("Distance", (int)Math.round(Math.hypot(player.posX - post.flagPos[0], player.posZ - post.flagPos[2])));
        row.setString("Civilization", post.civilization());
        row.setInteger("Significance", post.regionalValue());
        row.setBoolean("Controlled", FactionOffice.controls(account.owner, post));
        MilitaryEconomy.get().revenue.describe(account.owner, post, row);
        row.setString("CaptureCommander", captureCommanderName(post));
        row.setInteger("Services", post.traders().size());
        String stationStatus = "";
        for (Occupation.TraderLocation station : post.traders()) {
            String restriction = MilitaryRecruitment.stationRestriction(player, post, post.traderFaction(station));
            if (restriction.isEmpty()) {
                stationStatus = "";
                break;
            }
            if (stationStatus.isEmpty() || "stations_unstaffed".equals(stationStatus)) stationStatus = restriction;
        }
        row.setString("StationRestriction", stationStatus);
        SettlementTravel.describe(row, player, account, post, now, combat);
        TerritoryCapture.describe(player, post, row);
        return row;
    }

    private static String relationship(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post) {
        if (!post.occupied()) return "uncontrolled";
        if (MilitaryRelations.INDEPENDENT.equals(post.faction())) return FactionOffice.controls(account.owner, post) ? "owned" : "neutral";
        String pledge = MilitaryRelations.serviceFaction(account.owner);
        if (MilitaryRelations.hostileToPlayer(account.owner, post.faction()) || MilitaryRelations.atWar(pledge, post.faction())) return "hostile";
        if (FactionOffice.controls(account.owner, post)) return "owned";
        if (MilitaryRelations.allied(pledge, post.faction())) return "allied";
        return MilitaryRelations.playerRelation(player, post.faction()) > 0 ? "friendly" : "neutral";
    }

    private static int[] surface(MilitaryEconomy.Account account, AtlasTerrain terrain, Set<Long> known,
                                 int west, int north, int discoveryStep, int dimension) {
        if (account.atlasSurface != null && account.atlasTerrain == terrain && account.atlasSurfaceDimension == dimension
                && account.atlasSurfaceX == west && account.atlasSurfaceZ == north
                && account.atlasTerrainRevision == terrain.revision() && account.atlasDiscoveryCount == known.size()) {
            return account.atlasSurface;
        }
        int samples = AtlasTerrain.SUBDIVISIONS, side = SIDE * samples, stride = STEP / samples;
        int[] surface = new int[side * side];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int bx = west + x * stride + stride / 2, bz = north + z * stride + stride / 2;
            if (charted(known, discoveryStep, bx, bz)) surface[z * side + x] = terrain.sample(bx, bz);
        }
        account.atlasTerrain = terrain;
        account.atlasTerrainRevision = terrain.revision();
        account.atlasDiscoveryCount = known.size();
        account.atlasSurfaceDimension = dimension;
        account.atlasSurfaceX = west;
        account.atlasSurfaceZ = north;
        return account.atlasSurface = surface;
    }

    static void writeSettlementLocation(EntityPlayerMP player, NBTTagCompound hud) {
        World world = player.worldObj;
        if (MilitarySites.isShowcase(world)) return;
        Occupation post = WorldSavedData_Flag.get(world).atSettlement(player.posX, player.posY, player.posZ);
        if (post != null) {
            hud.setString("SettlementId", post.id.toString());
            hud.setString("SettlementType", post.type);
            hud.setString("SettlementName", post.displayName());
            hud.setString("SettlementFaction", powerName(post.faction(), post.owner));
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
