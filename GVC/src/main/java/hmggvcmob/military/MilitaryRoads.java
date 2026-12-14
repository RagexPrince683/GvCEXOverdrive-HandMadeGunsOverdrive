package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;

import java.util.*;

import static hmggvcmob.military.DistrictPlan.*;

/** Regional links own their alignment and completed slices, independently of settlement capture. */
public final class MilitaryRoads extends WorldSavedData {
    private static final String NAME = "gvco_faction_roads";
    private static final byte PENDING = 0, BUILT = 1, REJECTED = 2;
    private final List<Link> links = new ArrayList<>();
    private final Map<UUID, List<Link>> bySite = new HashMap<>();
    private final Map<Long, Set<Link>> claims = new HashMap<>();
    private final Set<Link> ready = new LinkedHashSet<>();
    // New population provenance is stored in 32 x 32 chunk pages. Legacy terrain is ineligible.
    private final Map<Long, BitSet> fresh = new HashMap<>(), edited = new HashMap<>();

    public MilitaryRoads(String name) { super(name); }

    private static MilitaryRoads data(World world) {
        MilitaryRoads roads = (MilitaryRoads) world.perWorldStorage.loadData(MilitaryRoads.class, NAME);
        if (roads == null) {
            roads = new MilitaryRoads(NAME);
            world.perWorldStorage.setData(NAME, roads);
        }
        return roads;
    }

    private static boolean supported(World world) {
        return !world.isRemote && world.provider.dimensionId == 0 && world.perWorldStorage != null;
    }

    private static boolean enabled(World world) { return MilitaryConfig.factionRoads && supported(world); }

    static boolean claimed(World world, long chunk) { return supported(world) && data(world).claims.containsKey(chunk); }

    static boolean protectsLake(World world, int cx, int cz) {
        if (!supported(world)) return false;
        MilitaryRoads roads = data(world);
        Box feature = new Box(cx << 4, cz << 4, 31, 31);
        for (int x = cx; x <= cx + 1; x++) for (int z = cz; z <= cz + 1; z++) {
            long key = key(x, z);
            for (Link link : roads.claims.getOrDefault(key, Collections.emptySet()))
                if (link.done.contains(key) && link.road.touches(key, feature)) return true;
        }
        return false;
    }

    static void population(World world, int x, int z) {
        if (!enabled(world)) return;
        MilitaryRoads roads = data(world);
        if (bit(roads.fresh, key(x, z), true)) roads.markDirty();
        chunkReady(world, x, z);
    }

    static void protectEdit(World world, long chunk) {
        if (!supported(world)) return;
        MilitaryRoads roads = data(world);
        if (bit(roads.fresh, chunk, false) && bit(roads.edited, chunk, true)) roads.markDirty();
    }

    private static boolean bit(Map<Long, BitSet> pages, long chunk, boolean write) {
        int x = cx(chunk), z = cz(chunk);
        long page = key(x >> 5, z >> 5);
        BitSet bits = write ? pages.computeIfAbsent(page, unused -> new BitSet(1024)) : pages.get(page);
        int offset = (x & 31) | (z & 31) << 5;
        boolean present = bits != null && bits.get(offset);
        if (write) bits.set(offset);
        return write != present;
    }

    static void siteRegistered(World world, Occupation post) {
        if (!enabled(world) || !usable(post)) return;
        MilitaryRoads roads = data(world);
        List<Occupation> nearby = WorldSavedData_Flag.get(world).near(post.flagPos[0], post.flagPos[2], MilitaryConfig.roadLength + 48);
        nearby.removeIf(other -> other == post || !usable(other) || !other.faction().equals(post.faction()));
        nearby.sort(Comparator.comparingInt((Occupation other) -> separation(post.entrance, other.entrance)
                        - (major(other) ? 36 : 0))
                .thenComparing(other -> other.id));
        int offered = 0;
        for (Occupation other : nearby) if (roads.offer(post, other) && ++offered >= limit(post)) break;
    }

    private boolean offer(Occupation a, Occupation b) {
        if (!major(a) && !major(b) && a.roadEntrance.length == 0 && b.roadEntrance.length == 0) return false;
        UUID first = a.id.compareTo(b.id) < 0 ? a.id : b.id;
        UUID second = first.equals(a.id) ? b.id : a.id;
        List<Link> previous = bySite.getOrDefault(first, Collections.emptyList());
        if (previous.stream().anyMatch(link -> link.has(second)) || capacity(a) || capacity(b)
                || previous.size() > 24 || bySite.getOrDefault(second, Collections.emptyList()).size() > 24) return false;
        int length = separation(entrance(a, false), entrance(b, false));
        if (length < 16 || length > MilitaryConfig.roadLength) return false;
        Link link = new Link(first, second);
        link.gates = first.equals(a.id) ? gates(a, b) : gates(b, a);
        add(link);
        markDirty();
        return true;
    }

    private void add(Link link) {
        links.add(link);
        bySite.computeIfAbsent(link.a, unused -> new ArrayList<>()).add(link);
        bySite.computeIfAbsent(link.b, unused -> new ArrayList<>()).add(link);
        if (link.road != null) index(link);
        if (link.state == PENDING) ready.add(link);
    }

    private void index(Link link) {
        for (long chunk : link.road.chunks()) if (link.state != REJECTED || link.done.contains(chunk))
            claims.computeIfAbsent(chunk, unused -> new LinkedHashSet<>()).add(link);
    }

    private static boolean usable(Occupation site) {
        return site != null && site.entrance.length == 3 && site.occupied() && !site.faction().isEmpty()
                && site.classification() != Occupation.Classification.ABANDONED
                && (!"landmark".equals(site.hierarchy) || site.roadEntrance.length == 4);
    }

    private static boolean major(Occupation site) {
        return "command".equals(site.hierarchy) || site.classification() == Occupation.Classification.SETTLEMENT;
    }

    private static int limit(Occupation site) { return major(site) ? MilitaryConfig.roadsPerHub : "landmark".equals(site.hierarchy) ? 1 : 2; }

    private boolean capacity(Occupation site) {
        return bySite.getOrDefault(site.id, Collections.emptyList()).stream()
                .filter(link -> link.state != REJECTED).count() >= limit(site);
    }

    static int[] entrance(Occupation site, boolean rear) {
        if (rear && site.roadExit.length == 4) return site.roadExit;
        if (!rear && site.roadEntrance.length == 4) return site.roadEntrance;
        return rear && site.rearEntrance.length == 3 ? site.rearEntrance : site.entrance;
    }

    static boolean rough(String faction) { return "insurgency".equals(faction) || "cinder_raiders".equals(faction); }

    private static boolean hasRear(Occupation site) { return site.roadExit.length == 4 || site.rearEntrance.length == 3; }

    private static int gates(Occupation a, Occupation b) {
        int choice = 0, best = Integer.MAX_VALUE;
        for (int i = 0; i <= (hasRear(a) ? 1 : 0); i++) for (int j = 0; j <= (hasRear(b) ? 1 : 0); j++) {
            int[] start = entrance(a, i != 0), end = entrance(b, j != 0);
            int score = separation(start, end) + away(start, end) + away(end, start);
            if (score < best) { best = score; choice = i | j << 1; }
        }
        return choice;
    }

    private static int away(int[] start, int[] end) {
        if (start.length != 4) return 0;
        int d = start[3] & 3;
        int forward = ModularSiteLayout.DX[d] * (end[0] - start[0]) + ModularSiteLayout.DZ[d] * (end[2] - start[2]);
        return forward >= 0 ? 0 : 32;
    }

    private static int separation(int[] a, int[] b) { return (int) Math.hypot(a[0] - b[0], a[2] - b[2]); }

    static void chunkReady(World world, int x, int z) {
        if (!enabled(world)) return;
        MilitaryRoads roads = data(world);
        long chunk = key(x, z);
        for (Link link : roads.claims.getOrDefault(chunk, Collections.emptySet()))
            if (link.state == PENDING && !link.done.contains(chunk)) roads.ready.add(link);
    }

    static void tick(World world) {
        if (!enabled(world) || world.getTotalWorldTime() % 4 != 0) return;
        MilitaryRoads roads = data(world);
        if (roads.ready.isEmpty()) return;
        Link link = roads.ready.iterator().next();
        roads.ready.remove(link);
        roads.advance(world, link);
    }

    private void advance(World world, Link link) {
        if (link.road == null) {
            WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
            Occupation a = registry.byId(link.a), b = registry.byId(link.b);
            if (usable(a) && usable(b) && a.faction().equals(b.faction())) link.road = plan(world, link, a, b, registry);
            if (link.road == null) { finish(link, REJECTED); return; }
            index(link);
            markDirty();
        }
        if (!(world.getChunkProvider() instanceof ChunkProviderServer)) return;
        ChunkProviderServer provider = (ChunkProviderServer) world.getChunkProvider();
        int budget = 2;
        for (long key : link.road.chunks()) {
            if (link.done.contains(key)) continue;
            if (bit(edited, key, false)) { finish(link, REJECTED); return; }
            Chunk chunk = MilitarySites.residentChunk(world, cx(key), cz(key));
            if (!bit(fresh, key, false)) {
                if (chunk != null && chunk.isTerrainPopulated) { finish(link, REJECTED); return; }
                continue;
            }
            if (!ModularSettlements.get(world).populationSafe(world, key)) continue;
            boolean reopen = chunk == null;
            if (reopen && provider.currentChunkLoader instanceof AnvilChunkLoader
                    && ((AnvilChunkLoader) provider.currentChunkLoader).chunkExists(world, cx(key), cz(key)))
                chunk = provider.loadChunk(cx(key), cz(key));
            if (chunk == null) continue;
            try {
                if (!chunk.isTerrainPopulated) { finish(link, REJECTED); return; }
                if (!link.road.place(world, chunk, null)) { finish(link, REJECTED); return; }
                link.done.add(key);
                chunk.setChunkModified();
                markDirty();
                if (--budget == 0) { ready.add(link); break; }
            } finally {
                if (reopen) provider.unloadChunksIfNotNearSpawn(cx(key), cz(key));
            }
        }
        if (link.done.containsAll(link.road.chunks())) finish(link, BUILT);
    }

    private DevelopmentRoad plan(World world, Link link, Occupation a, Occupation b, WorldSavedData_Flag registry) {
        int[] start = entrance(a, (link.gates & 1) != 0), end = entrance(b, (link.gates & 2) != 0);
        DevelopmentRoad.Class kind = roadClass(a, b);
        RegionalGeography terrain = RegionalGeography.of(world);
        ModularSettlements sites = ModularSettlements.get(world);
        int minX = Math.min(start[0], end[0]) - 48, maxX = Math.max(start[0], end[0]) + 48;
        int minZ = Math.min(start[2], end[2]) - 48, maxZ = Math.max(start[2], end[2]) + 48;
        List<Occupation> nearby = registry.inBounds(minX - 384, minZ - 384, maxX + 384, maxZ + 384);
        int[] joined = junction(link, b, start, end, kind);
        if (joined != null) {
            DevelopmentRoad route = route(world, terrain, sites, nearby, start, joined, kind);
            if (route != null) return route;
        }
        return route(world, terrain, sites, nearby, start, end, kind);
    }

    private DevelopmentRoad route(World world, RegionalGeography terrain, ModularSettlements sites, List<Occupation> nearby,
                                  int[] start, int[] end, DevelopmentRoad.Class kind) {
        DevelopmentRoad.Survey survey = (x, z) -> {
            if (apron(start, x, z) || apron(end, x, z)) return terrain.column(world, x, z);
            long chunk = key(x >> 4, z >> 4);
            if (bit(edited, chunk, false) || sites.reserves(chunk) || claims.containsKey(chunk)
                    || !MilitarySites.proceduralAt(world, x, z) || MilitarySites.fixedOverlap(world, x, z, x, z)) return 0;
            for (Occupation site : nearby) for (SettlementFootprint part : site.bounds()) {
                if (x >= part.minX && x <= part.maxX && z >= part.minZ && z <= part.maxZ) return 0;
            }
            return terrain.column(world, x, z);
        };
        int[] head = lead(start), tail = lead(end);
        int[] inner = DevelopmentRoad.alignment(survey, head[0], head[1], tail[0], tail[1], 40, kind);
        if (inner == null) return null;
        List<Integer> chain = new ArrayList<>();
        chain.add(start[0]); chain.add(start[2]);
        for (int i = 0; i < inner.length; i += 2) DevelopmentRoad.extend(chain, inner[i], inner[i + 1]);
        DevelopmentRoad.extend(chain, end[0], end[2]);
        int[] points = chain.stream().mapToInt(Integer::intValue).toArray();
        if (points == null) return null;
        return DevelopmentRoad.grade(kind, points, survey, start[1] - 1, end[1] - 1);
    }

    private static int[] lead(int[] gate) {
        if (gate.length != 4 || gate[3] < 0) return new int[]{gate[0], gate[2]};
        int d = gate[3] & 3;
        return new int[]{gate[0] + ModularSiteLayout.DX[d] * 6, gate[2] + ModularSiteLayout.DZ[d] * 6};
    }

    private static boolean apron(int[] gate, int x, int z) {
        int dx = x - gate[0], dz = z - gate[2];
        if (Math.abs(dx) > 15 || Math.abs(dz) > 15) return false;
        if (gate.length != 4 || gate[3] < 0) return Math.abs(dx) <= 6 && Math.abs(dz) <= 6;
        int d = gate[3] & 3;
        return dx * ModularSiteLayout.DX[d] + dz * ModularSiteLayout.DZ[d] >= 0;
    }

    private int[] junction(Link owner, Occupation destination, int[] start, int[] end, DevelopmentRoad.Class kind) {
        int best = separation(start, end) - 26;
        int[] junction = null;
        for (Link trunk : bySite.getOrDefault(destination.id, Collections.emptyList())) {
            if (trunk == owner || trunk.state != BUILT || trunk.road == null || trunk.road.kind.width < kind.width) continue;
            int[] path = trunk.road.stations;
            for (int i = 48; i < path.length - 48; i += 32) {
                if ((path[i + 3] & 3) != 0 || path[i + 2] != path[i + 6] || path[i + 2] != path[i - 2]) continue;
                int x = path[i], z = path[i + 1];
                int[] point = {x, path[i + 2] + 1, z};
                int distance = separation(start, point);
                if (distance >= 16 && distance < best) { best = distance; junction = point; }
            }
        }
        return junction;
    }

    private static DevelopmentRoad.Class roadClass(Occupation a, Occupation b) {
        if (rough(a.faction())) return DevelopmentRoad.Class.PATH;
        if (a.archetype().contains("port") || b.archetype().contains("port") || a.modularParking || b.modularParking)
            return DevelopmentRoad.Class.INDUSTRIAL;
        if (major(a) && major(b)) return DevelopmentRoad.Class.MAIN;
        if (a.classification() == Occupation.Classification.SETTLEMENT || b.classification() == Occupation.Classification.SETTLEMENT)
            return DevelopmentRoad.Class.RURAL;
        return DevelopmentRoad.Class.MILITARY;
    }

    private void finish(Link link, byte state) {
        link.state = state;
        ready.remove(link);
        if (link.road != null && state == REJECTED) for (long key : link.road.chunks()) {
            if (link.done.contains(key)) continue;
            Set<Link> linked = claims.get(key);
            if (linked != null && linked.remove(link) && linked.isEmpty()) claims.remove(key);
        }
        markDirty();
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] regional road %s %s to %s, %d slices, %d crossings",
                state == BUILT ? "complete" : "rejected", link.a, link.b, link.done.size(), link.road == null ? 0 : link.road.bridges());
    }

    static NBTTagList chart(World world, List<Occupation> visible) {
        NBTTagList roads = new NBTTagList();
        if (enabled(world)) {
            MilitaryRoads network = data(world);
            Set<Link> included = new HashSet<>();
            for (Occupation post : visible) for (Link link : network.bySite.getOrDefault(post.id, Collections.emptyList())) {
                if (link.state != BUILT || !included.add(link)) continue;
                if (link.road != null) link.road.chart(roads, 52);
                else if (roads.tagCount() < 52) {
                    Occupation a = WorldSavedData_Flag.get(world).byId(link.a), b = WorldSavedData_Flag.get(world).byId(link.b);
                    if (a == null || b == null) continue;
                    int[] start = entrance(a, (link.gates & 1) != 0), end = entrance(b, (link.gates & 2) != 0);
                    if (start.length < 3 || end.length < 3) continue;
                    NBTTagCompound row = new NBTTagCompound();
                    row.setIntArray("Ends", new int[]{start[0], start[2], end[0], end[2]});
                    roads.appendTag(row);
                }
            }
        }
        ModularSettlements.chart(world, visible, roads);
        return roads;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        links.clear(); bySite.clear(); claims.clear(); ready.clear(); fresh.clear(); edited.clear();
        readPages(tag.getTagList("Terrain", 10), fresh);
        readPages(tag.getTagList("Edited", 10), edited);
        NBTTagList rows = tag.getTagList("Links", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            UUID a = new UUID(row.getLong("AHigh"), row.getLong("ALow")), b = new UUID(row.getLong("BHigh"), row.getLong("BLow"));
            byte state = row.getByte("State");
            if (a.equals(b) || state < PENDING || state > REJECTED) continue;
            Link link = new Link(a, b);
            link.state = state;
            link.gates = row.getByte("Gates") & 3;
            try {
                if (row.hasKey("Stations")) link.road = new DevelopmentRoad(DevelopmentRoad.Class.valueOf(row.getString("Class")),
                        row.getIntArray("Stations"));
                int[] done = row.getIntArray("Built");
                for (int n = 0; n + 1 < done.length; n += 2) link.done.add(key(done[n], done[n + 1]));
                add(link);
            } catch (IllegalArgumentException invalid) {
                FMLLog.warning("[GVCO generation] invalid regional road %s to %s: %s", a, b, invalid.getMessage());
            }
        }
    }

    @Override public void writeToNBT(NBTTagCompound tag) {
        NBTTagList rows = new NBTTagList();
        for (Link link : links) {
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("AHigh", link.a.getMostSignificantBits()); row.setLong("ALow", link.a.getLeastSignificantBits());
            row.setLong("BHigh", link.b.getMostSignificantBits()); row.setLong("BLow", link.b.getLeastSignificantBits());
            row.setByte("State", link.state); row.setByte("Gates", (byte) link.gates);
            if (link.road != null) {
                row.setIntArray("Stations", link.road.stations);
                row.setString("Class", link.road.kind.name());
                int[] done = new int[2 * link.done.size()];
                int i = 0;
                for (long key : link.done) { done[i++] = cx(key); done[i++] = cz(key); }
                row.setIntArray("Built", done);
            }
            rows.appendTag(row);
        }
        tag.setTag("Links", rows); tag.setTag("Terrain", writePages(fresh)); tag.setTag("Edited", writePages(edited));
    }

    private static void readPages(NBTTagList rows, Map<Long, BitSet> pages) {
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            byte[] mask = row.getByteArray("Chunks");
            if (mask.length <= 128) pages.put(row.getLong("Page"), BitSet.valueOf(mask));
        }
    }

    private static NBTTagList writePages(Map<Long, BitSet> pages) {
        NBTTagList rows = new NBTTagList();
        for (Map.Entry<Long, BitSet> entry : pages.entrySet()) {
            NBTTagCompound row = new NBTTagCompound();
            row.setLong("Page", entry.getKey()); row.setByteArray("Chunks", entry.getValue().toByteArray());
            rows.appendTag(row);
        }
        return rows;
    }

    private static final class Link {
        final UUID a, b;
        final Set<Long> done = new LinkedHashSet<>();
        int gates;
        byte state;
        DevelopmentRoad road;
        Link(UUID a, UUID b) { this.a = a; this.b = b; }
        boolean has(UUID site) { return a.equals(site) || b.equals(site); }
    }
}
