package hmggvcmob.military;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.MilitarySiteLayout.rotateX;
import static hmggvcmob.military.MilitarySiteLayout.rotateZ;
import static hmggvcmob.military.SettlementDevelopment.District;
import static hmggvcmob.military.SettlementDevelopment.Grammar;
import static hmggvcmob.military.SettlementDevelopment.Zone;

/** The architecture plan records local topology and build decisions. Block geometry is reconstructed on demand. */
final class DistrictPlan {
    static final int VERSION = 9; // Versions 7 and 8 were used by the reference and package pilots.
    static final int WAITING = 0, READY = 1, OMITTED = 2;
    enum Use { STREET, LOCAL, WALK, SERVICE, SQUARE, GREEN, FIELD, YARD, RUNWAY, TAXIWAY, AIR_ACCESS,
        HELIPAD, BERTH, QUAY, PIER, WALL, TERRACE, BUILDING, BED }

    final int x, z, turn, gradeLimit, exterior, furnishing, landscaping, personnel, vehicles;
    final long excludedFinishes;
    final int version, earthworkWidth, earthworkLimit;
    final String type, homeland, climate;
    final Grammar grammar;
    final Zone zone;
    final boolean preview, streets, defenses;
    final SettlementArchetype requested;
    SettlementArchetype archetype;
    final List<Area> districts = new ArrayList<>();
    final Map<Long, int[]> survey = new LinkedHashMap<>();
    final Set<Long> reserved = new LinkedHashSet<>();
    final Set<Long> protectedChunks = new LinkedHashSet<>();
    UUID settlement;
    MilitaryLoot.SiteStock stock;
    int datum, special = -1;
    boolean staffed, downgradedCity;
    String reservationRejection = "";
    int change;
    ParcelWater parcelWater;

    DistrictPlan(int x, int z, int turn, MilitarySites.Definition site, String homeland, String climate, Zone zone,
                 boolean preview, SettlementArchetype archetype, Grammar grammar) {
        this.x = x; this.z = z; this.turn = turn; this.type = site.id; this.homeland = homeland; this.climate = climate;
        this.zone = zone; this.preview = preview; this.archetype = this.requested = archetype; this.grammar = grammar;
        streets = MilitaryConfig.modularRoads; defenses = MilitaryConfig.modularDefenses;
        gradeLimit = MilitaryConfig.modularGrade; exterior = SettlementDevelopment.detail;
        furnishing = SettlementDevelopment.furnishing; landscaping = SettlementDevelopment.landscape;
        personnel = MilitaryConfig.modularPersonnel; vehicles = MilitaryConfig.modularVehicles;
        version = VERSION;
        excludedFinishes = MilitaryConfig.nativeArchitecture ? MilitaryConfig.excludedFinishes : -1L;
        earthworkWidth = SettlementDevelopment.earthworkWidth;
        earthworkLimit = SettlementDevelopment.earthworkLimit;
    }

    boolean coast() {
        return requested == SettlementArchetype.COASTAL_CITY || requested == SettlementArchetype.FISHING_VILLAGE
                || requested == SettlementArchetype.NAVAL_BASE || requested == SettlementArchetype.TRADING_PORT
                || requested == SettlementArchetype.INDUSTRIAL_PORT || requested == SettlementArchetype.COASTAL_TOWN;
    }

    int wx(int u, int v) { return x + rotateX(u, v, turn); }
    int wz(int u, int v) { return z + rotateZ(u, v, turn); }
    int u(int wx, int wz) { return rotateX(wx - x, wz - z, -turn & 3); }
    int v(int wx, int wz) { return rotateZ(wx - x, wz - z, -turn & 3); }

    Box world(Box local) {
        return new Box(Math.min(wx(local.x, local.z), wx(local.endX() - 1, local.endZ() - 1)),
                Math.min(wz(local.x, local.z), wz(local.endX() - 1, local.endZ() - 1)),
                turn % 2 == 0 ? local.w : local.d, turn % 2 == 0 ? local.d : local.w);
    }

    int[] point(int u, int y, int v) { return new int[]{wx(u, v), y, wz(u, v)}; }

    static long key(int cx, int cz) { return net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(cx, cz); }
    static int cx(long key) { return (int) key; }
    static int cz(long key) { return (int) (key >>> 32); }

    void index() {
        reserved.clear();
        for (Area area : districts) {
            area.chunks.clear();
            Box bounds = world(area.box);
            for (int cz = bounds.z >> 4; cz <= (bounds.endZ() - 1) >> 4; cz++) {
                for (int cx = bounds.x >> 4; cx <= (bounds.endX() - 1) >> 4; cx++) area.chunks.add(key(cx, cz));
            }
            if (area.access != null) area.chunks.addAll(area.access.chunks());
            reserved.addAll(area.chunks);
        }
    }

    int terrain(int u, int v) {
        int x = wx(u, v), z = wz(u, v);
        int[] samples = survey.get(key(x >> 4, z >> 4));
        return samples == null || samples.length == 0 ? 0 : samples[(z & 15) * 16 + (x & 15)];
    }

    static int water(int cell) { return cell >>> 8 & 255; }
    static int ground(int cell) { return cell & 255; }
    static int surface(int cell) { return ground(cell) + water(cell); }

    static final class Box {
        final int x, z, w, d;
        Box(int x, int z, int w, int d) {
            if (w <= 0 || d <= 0 || w > 384 || d > 384) throw new IllegalArgumentException("invalid parcel extent");
            this.x = x; this.z = z; this.w = w; this.d = d;
        }
        int endX() { return x + w; }
        int endZ() { return z + d; }
        int midX() { return x + w / 2; }
        int midZ() { return z + d / 2; }
        boolean contains(int x, int z) { return x >= this.x && x < endX() && z >= this.z && z < endZ(); }
        boolean intersects(Box b) { return x < b.endX() && b.x < endX() && z < b.endZ() && b.z < endZ(); }
        int[] save() { return new int[]{x, z, w, d}; }
        static Box load(int[] a) {
            if (a.length != 4) throw new IllegalArgumentException("parcel dimensions");
            return new Box(a[0], a[1], a[2], a[3]);
        }
    }

    static final class Piece {
        Box box;
        final Use use;
        final Family family;
        final int face, variant, size;
        final boolean required, joined;
        boolean omitted;
        int elevation;
        int gradeAxis = -1;
        Box site, fitted;
        String[] request = new String[0];
        String assetId = "", pinned = "";
        int revision;
        transient SiteDesign selected;

        SiteDesign asset() {
            if (assetId.isEmpty()) return null;
            if (selected == null) {
                SiteDesign saved = SiteCatalog.instance().revisions.get(assetId + "@" + revision);
                if (saved != null && saved.digest.equals(pinned)) selected = saved;
            }
            return selected;
        }

        void bind(SiteDesign design, Box actual) {
            selected = design;
            assetId = design.id;
            revision = design.revision;
            pinned = design.digest;
            box = actual;
        }

        boolean supplies(String key) {
            if (!assetId.isEmpty()) return asset() != null && asset().has(key);
            return family != null && (key.equals(family.id()) || key.equals("housing") && family.residential()
                    || key.equals("ground") && family.parking() || key.equals("naval") && family == Family.NAVAL_DOCK
                    || key.equals("commerce") && family == Family.MARKET);
        }

        int[] location(DistrictPlan plan, SiteDesign.Socket socket) {
            return point(plan, socket.at[0], elevation + socket.at[1], socket.at[2]);
        }

        Piece(Use use, Box box, Family family, int face, int variant, int size, boolean required, boolean joined) {
            this.use = use; this.box = box; this.family = family; this.face = face; this.variant = variant;
            this.size = size; this.required = required; this.joined = joined;
        }

        int u(int a, int b) {
            switch (face) {
                case 1: return box.endX() - 1 - b;
                case 2: return box.endX() - 1 - a;
                case 3: return box.x + b;
                default: return box.x + a;
            }
        }
        int v(int a, int b) {
            switch (face) {
                case 1: return box.z + a;
                case 2: return box.endZ() - 1 - b;
                case 3: return box.endZ() - 1 - a;
                default: return box.z + b;
            }
        }
        int width() { return face % 2 == 0 ? box.w : box.d; }
        int depth() { return face % 2 == 0 ? box.d : box.w; }
        boolean roadAlongX() { return gradeAxis < 0 ? box.w > box.d : gradeAxis == 1; }
        int[] point(DistrictPlan plan, int a, int y, int b) { return plan.point(u(a, b), y, v(a, b)); }

        NBTTagCompound save() {
            NBTTagCompound row = new NBTTagCompound();
            row.setIntArray("Box", box.save());
            row.setString("Use", use.name());
            if (request.length != 0) {
                row.setString("Demand", String.join(",", request));
                row.setIntArray("Envelope", site.save());
            }
            if (!assetId.isEmpty()) {
                row.setString("Architecture", assetId);
                row.setInteger("ArchitectureRevision", revision);
                row.setString("ArchitectureDigest", pinned);
            }
            if (family != null) row.setString("Family", family.name());
            row.setIntArray("Design", new int[]{face, variant, size, elevation});
            row.setBoolean("Required", required); row.setBoolean("Joined", joined); row.setBoolean("Omitted", omitted);
            if (gradeAxis >= 0) row.setInteger("GradeAxis", gradeAxis);
            return row;
        }
        static Piece load(NBTTagCompound row) {
            int[] a = row.getIntArray("Design");
            if (a.length != 4 || a[0] < 0 || a[0] > 3) throw new IllegalArgumentException("parcel design");
            Piece p = new Piece(Use.valueOf(row.getString("Use")), Box.load(row.getIntArray("Box")),
                    row.hasKey("Family") ? Family.valueOf(row.getString("Family")) : null,
                    a[0], a[1], a[2], row.getBoolean("Required"), row.getBoolean("Joined"));
            p.elevation = a[3]; p.omitted = row.getBoolean("Omitted");
            if (row.hasKey("Demand")) {
                p.request = row.getString("Demand").split(",");
                p.site = Box.load(row.getIntArray("Envelope"));
            }
            if (row.hasKey("Architecture")) {
                p.assetId = row.getString("Architecture");
                p.revision = row.getInteger("ArchitectureRevision");
                p.pinned = row.getString("ArchitectureDigest");
                if (p.assetId.isEmpty() || p.revision < 1 || !p.pinned.matches("[0-9a-f]{64}"))
                    throw new IllegalArgumentException("incomplete architecture pin");
            }
            if (row.hasKey("GradeAxis")) p.gradeAxis = Math.max(0, Math.min(1, row.getInteger("GradeAxis")));
            return p;
        }
    }

    static final class Area {
        final Box box;
        final District district;
        final int parent;
        int links;
        DevelopmentRoad access;
        int accessSide = -1;
        final List<Piece> pieces = new ArrayList<>();
        final Set<Long> chunks = new LinkedHashSet<>(), done = new LinkedHashSet<>();
        int[] contours = {};
        int status, level;
        boolean vehicle;
        String reason = "", climate = "";
        int reclaimed;

        Area(Box box, District district, int parent, int links) {
            this.box = box; this.district = district; this.parent = parent; this.links = links;
        }
        Piece core() {
            for (Piece p : pieces) if (!p.omitted && (p.family != null || p.use == Use.BUILDING)) return p;
            return null;
        }
        boolean complete() { return status == READY && done.size() == chunks.size(); }

        NBTTagCompound save() {
            NBTTagCompound row = new NBTTagCompound();
            row.setIntArray("Box", box.save());
            row.setString("District", district.name());
            row.setIntArray("Plan", new int[]{parent, links, status, level});
            row.setString("Reason", reason);
            if (!climate.isEmpty()) row.setString("Climate", climate);
            if (reclaimed > 0) row.setInteger("ReclaimedColumns", reclaimed);
            row.setBoolean("Vehicle", vehicle);
            if (contours.length != 0) row.setIntArray("Contours", contours);
            if (access != null) {
                row.setString("AccessClass", access.kind.name());
                row.setIntArray("Access", access.stations);
                row.setInteger("AccessSide", accessSide);
            }
            NBTTagList entries = new NBTTagList();
            for (Piece p : pieces) entries.appendTag(p.save());
            row.setTag("Parcels", entries);
            int[] coordinates = new int[done.size() * 2];
            int i = 0;
            for (long k : done) { coordinates[i++] = cx(k); coordinates[i++] = cz(k); }
            row.setIntArray("Built", coordinates);
            return row;
        }

        static Area load(NBTTagCompound row) {
            int[] a = row.getIntArray("Plan");
            if (a.length != 4 || a[2] < WAITING || a[2] > OMITTED) throw new IllegalArgumentException("district state");
            Area area = new Area(Box.load(row.getIntArray("Box")), District.valueOf(row.getString("District")), a[0], a[1]);
            area.status = a[2]; area.level = a[3]; area.reason = row.getString("Reason"); area.vehicle = row.getBoolean("Vehicle");
            area.climate = row.getString("Climate");
            area.reclaimed = row.getInteger("ReclaimedColumns");
            area.contours = row.getIntArray("Contours");
            if (row.hasKey("Access")) {
                area.access = new DevelopmentRoad(DevelopmentRoad.Class.valueOf(row.getString("AccessClass")), row.getIntArray("Access"));
                area.accessSide = row.getInteger("AccessSide");
            }
            if (area.contours.length != 0 && area.contours.length != 25) throw new IllegalArgumentException("district contours");
            int[] coordinates = row.getIntArray("Built");
            for (int i = 0; i + 1 < coordinates.length; i += 2) area.done.add(key(coordinates[i], coordinates[i + 1]));
            NBTTagList entries = row.getTagList("Parcels", 10);
            for (int i = 0; i < entries.tagCount(); i++) area.pieces.add(Piece.load(entries.getCompoundTagAt(i)));
            return area;
        }
    }

    DistrictPlan(NBTTagCompound row) {
        version = row.getInteger("Version");
        excludedFinishes = version >= 6 ? row.getLong("ExcludedFinishes") : -1L;
        if (version < 1 || version > VERSION) throw new IllegalArgumentException("unknown architectural generation version");
        earthworkWidth = version == 1 ? 0 : Math.max(0, Math.min(12, row.getInteger("EarthworkWidth")));
        earthworkLimit = version == 1 ? 0 : Math.max(4, Math.min(20, row.getInteger("EarthworkLimit")));
        int[] a = row.getIntArray("Settings");
        if (a.length != 10 || a[2] < 0 || a[2] > 3) throw new IllegalArgumentException("settlement settings");
        x = a[0]; z = a[1]; turn = a[2]; gradeLimit = a[3]; exterior = a[4]; furnishing = a[5]; landscaping = a[6];
        personnel = a[7]; vehicles = a[8]; datum = a[9];
        type = row.getString("Type"); homeland = row.getString("Homeland"); climate = row.getString("Climate");
        grammar = Grammar.valueOf(row.getString("Grammar")); zone = Zone.valueOf(row.getString("Zone"));
        requested = SettlementArchetype.valueOf(row.getString("Requested"));
        archetype = SettlementArchetype.valueOf(row.getString("Archetype"));
        streets = row.getBoolean("Streets"); defenses = row.getBoolean("Defenses"); preview = row.getBoolean("Preview");
        staffed = row.getBoolean("Staffed"); downgradedCity = row.getBoolean("DowngradedCity");
        special = row.getInteger("Special"); change = 1;
        settlement = MilitaryEconomy.parseUuid(row.getString("Settlement"));
        NBTTagList areas = row.getTagList("Districts", 10);
        for (int i = 0; i < areas.tagCount(); i++) {
            Area area = Area.load(areas.getCompoundTagAt(i));
            for (Piece p : area.pieces) {
                if (version >= VERSION && p.use == Use.BUILDING && p.family == null && p.request.length == 0)
                    throw new IllegalArgumentException("unidentified district request");
                if (version >= VERSION && area.status == READY && !p.omitted && p.request.length > 0 && p.assetId.isEmpty())
                    throw new IllegalArgumentException("missing saved design identity");
            }
            if (area.parent < -1 || area.parent >= i) throw new IllegalArgumentException("district connection");
            districts.add(area);
        }
        if (districts.isEmpty() || special >= districts.size()) throw new IllegalArgumentException("missing district");
        index();
        int[] edits = row.getIntArray("ProtectedChunks");
        for (int i = 0; i + 1 < edits.length; i += 2) protectedChunks.add(key(edits[i], edits[i + 1]));
        NBTTagList samples = row.getTagList("Survey", 10);
        for (int i = 0; i < samples.tagCount(); i++) {
            NBTTagCompound cell = samples.getCompoundTagAt(i);
            long key = cell.getLong("Chunk");
            int[] data = cell.getIntArray("Columns");
            if (reserved.contains(key) && (data.length == 256 || data.length == 0)) survey.put(key, data);
        }
    }

    NBTTagCompound save() {
        NBTTagCompound row = new NBTTagCompound();
        row.setInteger("Version", version);
        if (version >= 6) row.setLong("ExcludedFinishes", excludedFinishes);
        row.setInteger("EarthworkWidth", earthworkWidth);
        row.setInteger("EarthworkLimit", earthworkLimit);
        row.setIntArray("Settings", new int[]{x, z, turn, gradeLimit, exterior, furnishing, landscaping, personnel, vehicles, datum});
        row.setString("Type", type); row.setString("Homeland", homeland); row.setString("Climate", climate);
        row.setString("Grammar", grammar.name()); row.setString("Zone", zone.name());
        row.setString("Requested", requested.name()); row.setString("Archetype", archetype.name());
        row.setBoolean("Streets", streets); row.setBoolean("Defenses", defenses); row.setBoolean("Preview", preview);
        row.setBoolean("Staffed", staffed); row.setInteger("Special", special);
        if (downgradedCity) row.setBoolean("DowngradedCity", true);
        if (!protectedChunks.isEmpty()) {
            int[] edits = new int[2 * protectedChunks.size()];
            int offset = 0;
            for (long key : protectedChunks) { edits[offset++] = cx(key); edits[offset++] = cz(key); }
            row.setIntArray("ProtectedChunks", edits);
        }
        if (settlement != null) row.setString("Settlement", settlement.toString());
        NBTTagList areas = new NBTTagList();
        for (Area a : districts) areas.appendTag(a.save());
        row.setTag("Districts", areas);
        NBTTagList samples = new NBTTagList();
        for (Map.Entry<Long, int[]> entry : survey.entrySet()) {
            NBTTagCompound cell = new NBTTagCompound();
            cell.setLong("Chunk", entry.getKey()); cell.setIntArray("Columns", entry.getValue()); samples.appendTag(cell);
        }
        row.setTag("Survey", samples);
        return row;
    }
}
