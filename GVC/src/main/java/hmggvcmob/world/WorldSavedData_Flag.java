
package hmggvcmob.world;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.camp.CampObj;
import hmggvcmob.military.Occupation;
import hmggvcmob.military.SettlementFootprint;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

public class WorldSavedData_Flag extends WorldSavedData {
    public static final String NAME = GVCMobPlus.modid + "_FlagData";
    private static final int VERSION = 2;
    private final Map<ChunkCoordinates, Occupation> positions = new HashMap<>();
    private final Map<UUID, Occupation> settlements = new HashMap<>();
    private final Set<Occupation> activeSieges = new java.util.LinkedHashSet<>();
    private final Map<ChunkCoordIntPair, List<Occupation>> territory = new HashMap<>();
    private final Map<Long, List<Occupation>> sectors = new HashMap<>();
    private final Map<Long, List<Occupation>> influenceCandidates = new java.util.LinkedHashMap<Long, List<Occupation>>(32, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, List<Occupation>> entry) { return size() > 256; }
    };
    private int influenceReach;
    private final Map<Long, List<Coverage>> footprints = new HashMap<>();
    private NBTTagCompound pendingLoad;
    private NBTTagList unresolved = new NBTTagList();
    private int dimension;
    private long territorialRevision;

    public long territorialRevision() { return territorialRevision; }
    public int size() { return settlements.size(); }
    public int unresolvedCount() { return unresolved.tagCount(); }

    public List<Occupation> activeSieges() {
        return new ArrayList<>(activeSieges);
    }

    public void siegeChanged(Occupation site) {
        if (site.attacked) activeSieges.add(site);
        else activeSieges.remove(site);
        territoryChanged();
    }

    public void territoryChanged() {
        territorialRevision++;
        markDirty();
    }

    public WorldSavedData_Flag(String name) {
        super(name);
    }

    public WorldSavedData_Flag() {
        this(NAME);
    }

    public static WorldSavedData_Flag get(World world) {
        WorldSavedData_Flag data = (WorldSavedData_Flag) world.perWorldStorage.loadData(WorldSavedData_Flag.class, NAME);
        if (data == null) {
            data = new WorldSavedData_Flag(NAME);
            world.perWorldStorage.setData(NAME, data);
        }
        data.dimension = world.provider.dimensionId;
        if (data.pendingLoad != null) data.load(world);
        return data;
    }

    public Occupation atBeacon(int x, int y, int z) {
        return positions.get(new ChunkCoordinates(x, y, z));
    }

    public List<Occupation> settlements() {
        return new ArrayList<>(settlements.values());
    }

    public void migratePersonalHoldings(World world, UUID owner) {
        // Called on initial load and on founding. Live queries continue using the same records.
        for (Occupation post : new ArrayList<>(settlements.values())) post.migratePersonalHolding(world, owner);
    }

    public Occupation byId(UUID id) {
        return settlements.get(id);
    }

    public Occupation getOrCreate(int x, int y, int z, CampObj profile, String type) {
        Occupation existing = atBeacon(x, y, z);
        if (existing != null) return existing;
        Occupation created = new Occupation(x, y, z, profile, type);
        register(created);
        return created;
    }

    public static UUID anchorId(World world, int x, int y, int z) {
        String key = NAME + "/" + world.getSeed() + "/" + world.provider.dimensionId + "/" + x + "/" + y + "/" + z;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    public void remove(int x, int y, int z) {
        ChunkCoordinates key = new ChunkCoordinates(x, y, z);
        Occupation post = positions.get(key);
        if (post == null || post.isRegionalSite()) return;
        positions.remove(key);
        settlements.remove(post.id);
        activeSieges.remove(post);
        updateCoverage(post, false);
        updateFootprints(post, false);
        long sector = sector(x, z);
        List<Occupation> posts = sectors.get(sector);
        posts.remove(post);
        if (posts.isEmpty()) sectors.remove(sector);
        invalidateInfluence(x, z);
        territoryChanged();
    }

    public boolean register(Occupation post) {
        int[] pos = post.flagPos;
        if (positions.containsKey(new ChunkCoordinates(pos[0], pos[1], pos[2])) || settlements.containsKey(post.id)) return false;
        add(post);
        post.revenueInfrastructureChanged();
        markDirty();
        return true;
    }

    public void updateGeography(Occupation post, String source, List<SettlementFootprint> bounds) {
        if (settlements.get(post.id) != post) return;
        updateFootprints(post, false);
        post.setGeography(source, bounds);
        post.revenueInfrastructureChanged();
        updateFootprints(post, true);
        territorialRevision++;
        markDirty();
    }

    public Occupation atSettlement(double x, double y, double z) {
        List<Coverage> local = footprints.get(ChunkCoordIntPair.chunkXZ2Int(
                MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4));
        if (local == null) return null;
        Coverage best = null;
        for (Coverage entry : local) {
            if (entry.bounds.contains(x, y, z) && (best == null || compare(entry, best, y) < 0)) best = entry;
        }
        return best == null ? null : best.post;
    }

    /** Most specific containing component wins, then closest anchor elevation, then UUID. */
    public List<Occupation> settlementsAt(double x, double y, double z) {
        List<Coverage> local = footprints.get(ChunkCoordIntPair.chunkXZ2Int(
                MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4));
        if (local == null) return Collections.emptyList();
        List<Coverage> matches = new ArrayList<>();
        for (Coverage entry : local) if (entry.bounds.contains(x, y, z)) matches.add(entry);
        matches.sort((a, b) -> compare(a, b, y));
        List<Occupation> posts = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (Coverage entry : matches) if (seen.add(entry.post.id)) posts.add(entry.post);
        return posts;
    }

    private static int compare(Coverage a, Coverage b, double y) {
        int result = Long.compare(a.volume, b.volume);
        if (result == 0) result = Double.compare(Math.abs(y - a.post.flagPos[1]), Math.abs(y - b.post.flagPos[1]));
        return result == 0 ? a.post.id.compareTo(b.post.id) : result;
    }

    private static final class Coverage {
        final Occupation post;
        final SettlementFootprint bounds;
        final long volume;

        Coverage(Occupation post, SettlementFootprint bounds) {
            this.post = post;
            this.bounds = bounds;
            this.volume = bounds.volume();
        }
    }

    public List<Occupation> near(int x, int z, int radius) {
        java.util.Set<Occupation> found = new java.util.LinkedHashSet<>();
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                List<Occupation> posts = territory.get(new ChunkCoordIntPair(cx, cz));
                if (posts != null) found.addAll(posts);
            }
        }
        ArrayList<Occupation> results = new ArrayList<>(found);
        long limit = (long)radius * radius;
        results.removeIf(post -> distance(post, x, z) > limit);
        results.sort(java.util.Comparator.comparingLong((Occupation post) -> distance(post, x, z))
                .thenComparingInt(post -> post.flagPos[0]).thenComparingInt(post -> post.flagPos[2]));
        return results;
    }

    public List<Occupation> inBounds(int minX, int minZ, int maxX, int maxZ) {
        List<Occupation> results = new ArrayList<>();
        for (int x = minX >> 8; x <= maxX >> 8; x++) for (int z = minZ >> 8; z <= maxZ >> 8; z++) {
            for (Occupation post : sectors.getOrDefault(ChunkCoordIntPair.chunkXZ2Int(x, z), Collections.emptyList())) {
                int[] p = post.flagPos;
                if (p[0] >= minX && p[0] <= maxX && p[2] >= minZ && p[2] <= maxZ) results.add(post);
            }
        }
        return results;
    }

    private static long sector(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x >> 8, z >> 8); }

    /** Returns live registry records for all potential sources in a 256-block query sector. */
    public List<Occupation> influenceCandidates(int x, int z, int reach) {
        if (influenceReach != reach) {
            influenceCandidates.clear();
            influenceReach = reach;
        }
        int west = x & ~255, north = z & ~255;
        return influenceCandidates.computeIfAbsent(sector(west, north), ignored ->
                Collections.unmodifiableList(inBounds(west - reach, north - reach, west + 255 + reach, north + 255 + reach)));
    }

    private void invalidateInfluence(int x, int z) {
        int west = (x - influenceReach) >> 8, east = (x + influenceReach) >> 8;
        int north = (z - influenceReach) >> 8, south = (z + influenceReach) >> 8;
        influenceCandidates.keySet().removeIf(key -> {
            int sx = (int)(long)key, sz = (int)(key >>> 32);
            return sx >= west && sx <= east && sz >= north && sz <= south;
        });
    }

    private static long distance(Occupation post, int x, int z) {
        long dx = (long)post.flagPos[0] - x, dz = (long)post.flagPos[2] - z;
        return dx * dx + dz * dz;
    }

    public Occupation atTerritory(double x, double z) {
        return atTerritory(x, z, false);
    }

    public Occupation atOccupiedTerritory(double x, double z) {
        return atTerritory(x, z, true);
    }

    /** Political occupation follows the registered footprint rather than the settlement's service radius. */
    public Occupation atOccupiedFootprint(double x, double z, java.util.function.Predicate<Occupation> eligible) {
        List<Coverage> local = footprints.get(ChunkCoordIntPair.chunkXZ2Int(
                MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4));
        if (local == null) return null;
        Coverage best = null;
        for (Coverage entry : local) {
            SettlementFootprint part = entry.bounds;
            if (!entry.post.occupied() || x < part.minX || x >= part.maxX + 1.0 || z < part.minZ || z >= part.maxZ + 1.0
                    || !eligible.test(entry.post)) continue;
            if (best == null || entry.volume < best.volume || entry.volume == best.volume && entry.post.id.compareTo(best.post.id) < 0) best = entry;
        }
        return best == null ? null : best.post;
    }

    private Occupation atTerritory(double x, double z, boolean occupiedOnly) {
        ChunkCoordIntPair chunk = new ChunkCoordIntPair(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
        List<Coverage> local = footprints.get(ChunkCoordIntPair.chunkXZ2Int(chunk.chunkXPos, chunk.chunkZPos));
        Coverage best = null;
        if (local != null) for (Coverage entry : local) {
            SettlementFootprint part = entry.bounds;
            if (!entry.post.distributed() || occupiedOnly && !entry.post.occupied()
                    || x < part.minX || x >= part.maxX + 1.0 || z < part.minZ || z >= part.maxZ + 1.0) continue;
            if (best == null || compare(entry, best, entry.post.flagPos[1]) < 0) best = entry;
        }
        if (best != null) return best.post;
        return nearest(territory.get(chunk), x, z, occupiedOnly);
    }

    private static Occupation nearest(List<Occupation> posts, double x, double z, boolean occupiedOnly) {
        if (posts == null) return null;
        Occupation best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Occupation post : posts) {
            if (occupiedOnly && !post.occupied() || !post.contains(x, z)) continue;
            double dx = x - post.flagPos[0] - .5;
            double dz = z - post.flagPos[2] - .5;
            double score = dx * dx + dz * dz;
            if (score < distance || score == distance && post.id.compareTo(best.id) < 0) {
                best = post;
                distance = score;
            }
        }
        return best;
    }

    private void add(Occupation post) {
        territorialRevision++;
        positions.put(new ChunkCoordinates(post.flagPos[0], post.flagPos[1], post.flagPos[2]), post);
        settlements.put(post.id, post);
        if (post.attacked && post.capturable()) activeSieges.add(post);
        post.attachDimension(dimension);
        updateCoverage(post, true);
        updateFootprints(post, true);
        sectors.computeIfAbsent(sector(post.flagPos[0], post.flagPos[2]), ignored -> new ArrayList<>()).add(post);
        invalidateInfluence(post.flagPos[0], post.flagPos[2]);
    }

    private void updateFootprints(Occupation post, boolean add) {
        for (SettlementFootprint part : post.bounds()) {
            Coverage coverage = new Coverage(post, part);
            for (int cx = part.minX >> 4; cx <= part.maxX >> 4; cx++) for (int cz = part.minZ >> 4; cz <= part.maxZ >> 4; cz++) {
                long key = ChunkCoordIntPair.chunkXZ2Int(cx, cz);
                if (add) footprints.computeIfAbsent(key, ignored -> new ArrayList<>()).add(coverage);
                else {
                    List<Coverage> entries = footprints.get(key);
                    entries.removeIf(entry -> entry.post == post && entry.bounds == part);
                    if (entries.isEmpty()) footprints.remove(key);
                }
            }
        }
    }

    private void updateCoverage(Occupation post, boolean add) {
        int x = post.flagPos[0];
        int z = post.flagPos[2];
        for (int cx = (x - post.radius) >> 4; cx <= (x + post.radius) >> 4; cx++) {
            for (int cz = (z - post.radius) >> 4; cz <= (z + post.radius) >> 4; cz++) {
                ChunkCoordIntPair chunk = new ChunkCoordIntPair(cx, cz);
                List<Occupation> covered = territory.computeIfAbsent(chunk, ignored -> new ArrayList<>());
                if (add) covered.add(post);
                else covered.remove(post);
                if (covered.isEmpty()) territory.remove(chunk);
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        pendingLoad = tag;
    }

    private void load(World world) {
        NBTTagCompound tag = pendingLoad;
        pendingLoad = null;
        positions.clear();
        settlements.clear();
        activeSieges.clear();
        territory.clear();
        sectors.clear();
        influenceCandidates.clear();
        footprints.clear();
        unresolved = tag.getTagList("UnresolvedSettlements", 10);
        int previousUnresolved = unresolved.tagCount();
        NBTTagList list = tag.getTagList("Settlements", 10);
        if (tag.hasKey("Settlements") && (list.tagCount() == 0 && !list.equals(tag.getTag("Settlements")))) {
            preserve(tag.getTag("Settlements"), "invalid settlement list");
        }
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound original = list.getCompoundTagAt(i);
            NBTTagCompound row = original;
            int[] p = row.getIntArray("Position");
            if (Occupation.validAnchor(p) && !validId(row.getString("Id"))) {
                row = (NBTTagCompound)original.copy();
                row.setString("Id", anchorId(world, p[0], p[1], p[2]).toString());
                markDirty();
            }
            Occupation post = Occupation.read(row);
            if (post == null) preserve(original, "invalid anchor or missing camp and faction");
            else if (byId(post.id) != null || atBeacon(p[0], p[1], p[2]) != null) {
                preserve(original, "duplicate settlement ID or anchor");
            } else add(post);
        }
        if (!tag.hasKey("Settlements") && tag.hasKey("CampObjNum")) {
            for (int i = 0; i < tag.getInteger("CampObjNum"); i++) {
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Camp", tag.getString("CampObj" + i));
                int[] p = {tag.getInteger("CampObjBlockX" + i), tag.getInteger("CampObjBlockY" + i),
                        tag.getInteger("CampObjBlockZ" + i)};
                row.setIntArray("Position", p);
                CampObj camp = Occupation.savedCamp(row.getString("Camp"));
                if (camp == null || !Occupation.validAnchor(p) || !tag.hasKey("CampObjBlockY" + i)) {
                    preserve(row, "unrecognized historical camp or anchor");
                } else if (atBeacon(p[0], p[1], p[2]) == null) {
                    Occupation post = Occupation.recover(anchorId(world, p[0], p[1], p[2]), p[0], p[1], p[2],
                            camp, camp.isRaidType ? "raid" : "base", false, world.getTotalWorldTime());
                    add(post);
                }
            }
        }
        migratePersonalHoldings(world, null);
        if (tag.getInteger("SettlementVersion") < VERSION || unresolved.tagCount() != previousUnresolved) markDirty();
        if (unresolved.tagCount() > 0) FMLLog.warning("[GVC military] Dimension %d has %d unresolved settlement rows in %s",
                dimension, unresolved.tagCount(), NAME);
    }

    private static boolean validId(String id) {
        try { return UUID.fromString(id).toString().equalsIgnoreCase(id); }
        catch (IllegalArgumentException invalid) { return false; }
    }

    private void preserve(NBTBase original, String reason) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Reason", reason);
        row.setTag("Record", original.copy());
        unresolved.appendTag(row);
    }

    public static boolean catalogVisible(int x, int z, Occupation post) {
        return distance(post, x, z) <= 192L * 192L;
    }

    public List<Occupation> catalogNearby(int x, int z) {
        List<Occupation> nearby = inBounds(x - 192, z - 192, x + 192, z + 192);
        nearby.removeIf(post -> !catalogVisible(x, z, post));
        nearby.sort(Comparator.comparingLong((Occupation post) -> distance(post, x, z)).thenComparing(post -> post.id));
        return nearby;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        if (pendingLoad != null) {
            for (Object key : pendingLoad.func_150296_c()) {
                String name = (String)key;
                tag.setTag(name, pendingLoad.getTag(name).copy());
            }
            return;
        }
        NBTTagList list = new NBTTagList();
        settlements.values().stream().sorted(Comparator.comparing(post -> post.id)).forEach(post -> list.appendTag(post.write()));
        tag.setInteger("SettlementVersion", VERSION);
        tag.setTag("Settlements", list);
        if (unresolved.tagCount() > 0) tag.setTag("UnresolvedSettlements", unresolved);
    }
}
