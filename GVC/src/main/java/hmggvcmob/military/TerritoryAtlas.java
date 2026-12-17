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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TerritoryAtlas extends Item {
    public static final int SIDE = 49, STEP = 32;
    public static final int NO_MANS_LAND = 1, CONTESTED = 2, FRIENDLY_OVERLAP = 4, ISOLATED = 8, SURVEYED = 16;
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
                    changed |= account.discovered.putIfAbsent(post.id, post.faction()) == null;
                }
            }
        }
        if (changed) economy.markDirty();
        AtlasTerrain.get(world).visit(world, MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posZ));
        if (regions != null) regions.establish(world, regions.key(world, MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posZ)));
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
        if (owner == null || !MilitaryRelations.INDEPENDENT.equals(faction)) return MilitaryRelations.displayName(faction);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        if (account != null && !account.charterName.isEmpty()) return account.charterName;
        com.mojang.authlib.GameProfile profile = net.minecraft.server.MinecraftServer.getServer().func_152358_ax().func_152652_a(owner);
        return profile == null || profile.getName() == null ? "Personal holding" : profile.getName();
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
        if (openPage >= 0) center(player, null, null);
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

    static void sendJourneyMap(EntityPlayerMP player, Integer x, Integer z) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextJourneyMapRefresh) return;
        account.nextJourneyMapRefresh = now + 40;
        NBTTagCompound snapshot = snapshot(player, account, false, x, z);
        snapshot.setInteger("OpenPage", -2);
        MilitaryNetwork.send(player, MilitaryNetwork.ATLAS_WINDOW, snapshot);
    }

    static void ownershipChanged(World world) {
        for (Object entry : world.playerEntities) {
            if (!(entry instanceof EntityPlayerMP)) continue;
            MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(((EntityPlayerMP)entry).getUniqueID());
            if (account != null) account.nextAtlasRefresh = account.nextJourneyMapRefresh = 0;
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
        NBTTagList rows = new NBTTagList();
        boolean combat = !nearby.isEmpty() && SettlementTravel.combatLocked(player, account, now);
        for (Occupation post : nearby.values()) {
            String id = post.id.toString();
            if (!mapped.containsKey(id)) rows.appendTag(landmark(player, account, post, true, now, combat, originX, originZ));
        }
        // Chart entries already in Landmarks only need a reference. Player-local rows can be outside the viewport.
        packet.setTag("NearbySettlements", rows);
        packet.setLong("SettlementRevision", registry.territorialRevision());
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account,
                                          boolean chart, Integer chartX, Integer chartZ) {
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
        int originX = (Math.floorDiv(centerX, STEP) - SIDE / 2) * STEP;
        int originZ = (Math.floorDiv(centerZ, STEP) - SIDE / 2) * STEP;
        Set<Long> known = account.atlas.getOrDefault(dimension, java.util.Collections.emptySet());
        boolean showcase = MilitarySites.isShowcase(world);
        AtlasTerrain terrain = AtlasTerrain.get(world);
        Map<Long, Integer> regionIndex = new HashMap<>();
        NBTTagList labels = new NBTTagList();
        int[] cells = new int[SIDE * SIDE], control = new int[cells.length], flags = new int[cells.length],
                influence = new int[cells.length];
        ChartPowers powers = new ChartPowers();
        for (int z = 0; !showcase && z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            int bx = originX + x * STEP + STEP / 2, bz = originZ + z * STEP + STEP / 2;
            if (!charted(known, discoveryStep, bx, bz)) continue;
            int index = x + z * SIDE;
            flags[index] = SURVEYED;
            MilitaryRegions.Region original = null;
            if (regions != null) {
                long key = regions.key(world, bx, bz);
                original = regions.original(world, key);
                MilitaryRegions.Region identity = original;
                cells[index] = regionIndex.computeIfAbsent(key, id -> {
                    NBTTagCompound label = new NBTTagCompound();
                    label.setIntArray("Coordinates", new int[]{MilitaryRegions.x(id), MilitaryRegions.z(id)});
                    label.setString("Climate", identity.biome);
                    label.setString("Civilization", identity.civilization);
                    label.setInteger("Color", MilitaryRelations.color(identity.civilization));
                    labels.appendTag(label);
                    return labels.tagCount();
                });
            }
            TerritorialInfluence.Area area = TerritorialInfluence.at(world, bx, bz, original == null ? "" : original.civilization);
            control[index] = powers.index(area.controller);
            influence[index] = powers.set(area);
            if (area.contested) flags[index] |= CONTESTED;
            if (area.friendlyOverlap) flags[index] |= FRIENDLY_OVERLAP;
            if (area.isolated) flags[index] |= ISOLATED;
            if (terrain.noMansLand(bx, bz) || terrain.noMansLand(bx - 8, bz - 8)
                    || terrain.noMansLand(bx + 8, bz - 8) || terrain.noMansLand(bx - 8, bz + 8)
                    || terrain.noMansLand(bx + 8, bz + 8)) flags[index] |= NO_MANS_LAND;
        }
        if (chart) packet.setIntArray("Terrain", surface(account, terrain, known, originX, originZ, discoveryStep, dimension));
        NBTTagList landmarks = new NBTTagList();
        long now = MilitaryEconomy.now();
        List<Occupation> posts = WorldSavedData_Flag.get(world).inBounds(originX, originZ,
                originX + SIDE * STEP - 1, originZ + SIDE * STEP - 1);
        posts.removeIf(post -> !visible(player, account, post));
        posts.sort(java.util.Comparator.<Occupation>comparingInt(post -> post.attacked ? -1 : post.category().ordinal())
                .thenComparingDouble(post -> Math.hypot(post.flagPos[0] - centerX, post.flagPos[2] - centerZ))
                .thenComparing(post -> post.id));
        posts = posts.subList(0, Math.min(128, posts.size()));
        boolean combat = !posts.isEmpty() && SettlementTravel.combatLocked(player, account, now);
        for (Occupation post : posts) {
            NBTTagCompound row = landmark(player, account, post, chart, now, combat, originX, originZ);
            if (chart) row.setInteger("Recognition", powers.set(TerritorialInfluence.at(world, post.flagPos[0], post.flagPos[2])));
            landmarks.appendTag(row);
        }
        packet.setIntArray("Tiles", cells);
        packet.setIntArray("Control", control);
        packet.setIntArray("Flags", flags);
        packet.setIntArray("MilitaryInfluence", influence);
        if (chart) {
            packet.setInteger("PlayerInfluence", powers.set(TerritorialInfluence.at(world, px, pz)));
            packet.setInteger("PlayerX", px - originX);
            packet.setInteger("PlayerZ", pz - originZ);
        }
        packet.setTag("InfluenceFactions", powers.labels);
        packet.setTag("InfluenceSets", powers.sets);
        packet.setInteger("Scale", STEP);
        packet.setInteger("OriginX", originX);
        packet.setInteger("OriginZ", originZ);
        packet.setTag("Regions", labels);
        packet.setTag("Landmarks", landmarks);
        if (chart && regions != null) packet.setTag("Roads", MilitaryRoads.chart(world, posts));
        return packet;
    }

    private static boolean charted(Set<Long> known, int discoveryStep, int x, int z) {
        return !MilitaryConfig.atlasDiscovery
                || known.contains(tile(Math.floorDiv(x, discoveryStep), Math.floorDiv(z, discoveryStep)));
    }

    private static final class ChartPowers {
        final Map<TerritorialInfluence.Power, Integer> ids = new LinkedHashMap<>();
        final Map<List<Integer>, Integer> combinations = new HashMap<>();
        final NBTTagList labels = new NBTTagList(), sets = new NBTTagList();

        int index(TerritorialInfluence.Power power) {
            if (power == null) return 0;
            return ids.computeIfAbsent(power, key -> {
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Name", powerName(key.faction, key.owner));
                row.setInteger("Color", powerColor(key.faction, key.owner));
                MilitaryRelations.describeIdentity(row, key.faction);
                labels.appendTag(row);
                return labels.tagCount();
            });
        }

        int set(TerritorialInfluence.Area area) {
            if (area.influence.isEmpty()) return 0;
            List<TerritorialInfluence.Power> sources = new java.util.ArrayList<>(area.influence.keySet());
            sources.sort(java.util.Comparator.comparing((TerritorialInfluence.Power key) -> key.faction)
                    .thenComparing(key -> key.owner == null ? "" : key.owner.toString()));
            List<Integer> members = new java.util.ArrayList<>();
            for (TerritorialInfluence.Power source : sources) members.add(index(source));
            return combinations.computeIfAbsent(members, keys -> {
                NBTTagCompound row = new NBTTagCompound();
                row.setIntArray("Powers", keys.stream().mapToInt(Integer::intValue).toArray());
                sets.appendTag(row);
                return sets.tagCount();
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
