package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import java.util.ArrayList;
import java.util.List;

import static hmggvcmob.military.DistrictPlan.Box;
import static hmggvcmob.military.DistrictPlan.Piece;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementDevelopment.Grammar;

/** Parcel-local spatial programs. This class has no world or settlement placement dependency. */
final class BuildingProgram implements ParcelDesign {
    private enum Form { BAR, L, T, U, H, COURT, STEP, CHAMFER }
    private enum Roof { FLAT, GABLE, HIP, SHED, CROSS, MONITOR, BARREL, TIERS }
    private enum RoomUse { LIVING, KITCHEN, BEDROOM, BATH, FLAT, RECEIPT, OFFICE, ARCHIVE, READING,
        CLASSROOM, TREATMENT, WARD, RETAIL, STORAGE, DINING, LODGING, DORM, WORK, ANIMALS, PLANTS, BRIEFING }

    interface Fabric {
        default void architectureFoundation(int x, int y, int z, Block block, int meta, String mode) {
            put(x, y, z, block, meta);
        }
        void put(int x, int y, int z, Block block, int metadata);
        void foundation(int x, int z, int clearance, Block block, int meta);
        void stock(int x, int y, int z, MilitaryLoot.Role role);
    }

    static int[] dimensions(Family f, int size) {
        int[][] sizes;
        switch (f) {
            case COTTAGE: sizes = new int[][]{{8, 10}, {10, 12}, {11, 14}}; break;
            case HOUSE: case FARMHOUSE: sizes = new int[][]{{10, 12}, {14, 17}, {18, 20}}; break;
            case TOWNHOUSE: sizes = new int[][]{{7, 11}, {9, 15}, {11, 19}}; break;
            case APARTMENTS: case TOWER_BLOCK: sizes = new int[][]{{13, 15}, {19, 23}, {27, 29}}; break;
            case MIXED_USE: case INN: case COASTAL_HOTEL: sizes = new int[][]{{10, 13}, {16, 19}, {22, 25}}; break;
            case SCHOOL: case HOSPITAL: sizes = new int[][]{{14, 15}, {20, 21}, {28, 29}}; break;
            case CLINIC: sizes = new int[][]{{11, 12}, {15, 17}, {20, 23}}; break;
            case TOWN_HALL: case HEADQUARTERS: sizes = new int[][]{{13, 13}, {19, 20}, {27, 28}}; break;
            case OFFICE: case OFFICE_TOWER: case TERMINAL: case LIBRARY: case COMMUNITY_HALL: case MESS: case BARRACKS:
                sizes = new int[][]{{12, 13}, {17, 19}, {23, 26}}; break;
            case FACTORY: case WAREHOUSE: sizes = new int[][]{{15, 17}, {22, 23}, {32, 35}}; break;
            case TRANSPORT_DEPOT: case GARAGE: case MAINTENANCE_SHELTER: case FIRE_STATION:
                sizes = new int[][]{{12, 13}, {18, 19}, {24, 26}}; break;
            case HANGAR: case HARDENED_SHELTER: sizes = new int[][]{{16, 18}, {24, 25}, {27, 29}}; break;
            case MARKET: case WATERFRONT_MARKET: sizes = new int[][]{{10, 12}, {16, 17}, {24, 22}}; break;
            case STORE: case CAFE: case COASTAL_OBSERVATION: case OFFICE_OF_RECRUITMENT: case SECURITY_OFFICE:
            case QUARTERMASTER: sizes = new int[][]{{8, 10}, {12, 15}, {18, 19}}; break;
            case WORKSHOP: case BARN: case GREENHOUSE: case BOATHOUSE:
                sizes = new int[][]{{10, 11}, {15, 16}, {20, 22}}; break;
            case BUNKER: case AMMUNITION_BUNKER: case ARMORY:
                sizes = new int[][]{{10, 10}, {14, 15}, {21, 19}}; break;
            default: sizes = new int[][]{{Math.max(8, f.width), Math.max(9, f.depth)},
                    {Math.max(9, f.width + 2), Math.max(10, f.depth + 2)}, {f.width + 4, f.depth + 5}}; break;
        }
        return sizes[size];
    }

    private final Family family;
    private final Grammar culture;
    private final int w, d, mid, variant, turn, detail, furnishing;
    private final boolean attached, wet, cold, military, civic, commerce, bay, dwelling;
    private final Form form;
    private final Roof roof;
    private final int floors, stride;
    private final int frontLeft, frontRight;
    private final Fabric sink;
    private final Block shell, trim, shade, stair;
    private final int shellMeta, trimMeta;
    private final List<Level> levels = new ArrayList<>();

    BuildingProgram(Family family, int width, int depth, int turn, int variant, boolean attached,
                    Grammar culture, String climate, int detail, int furnishing, Fabric sink) {
        this.family = family; this.culture = culture; this.w = width; this.d = depth; this.mid = width / 2;
        this.turn = turn; this.variant = variant; this.attached = attached; this.detail = detail; this.furnishing = furnishing; this.sink = sink;
        cold = "snow".equals(climate) || "taiga".equals(climate);
        wet = "swamp".equals(climate) || "jungle".equals(climate) || "coast".equals(climate);
        military = family.guard() || family == ARMORY || family == AMMUNITION_BUNKER;
        civic = family == TOWN_HALL || family == HEADQUARTERS || family == HOSPITAL || family == SCHOOL || family == LIBRARY
                || family == COMMUNITY_HALL || family == OFFICE_OF_RECRUITMENT;
        commerce = family == STORE || family == MARKET || family == WATERFRONT_MARKET || family == MIXED_USE || family == CAFE;
        bay = family.parking() || family == HANGAR || family == HARDENED_SHELTER || family == FACTORY
                || family == WAREHOUSE || family == BARN || family == WORKSHOP || family == BOATHOUSE || family == FIRE_STATION;
        dwelling = family == COTTAGE || family == HOUSE || family == FARMHOUSE || family == TOWNHOUSE;

        form = form();
        roof = roof();
        floors = floors();
        stride = family == HANGAR || family == HARDENED_SHELTER ? 10 : family == FACTORY || family == WAREHOUSE
                || family == GARAGE || family == BARN ? 7 : bay ? 6 : 4;
        frontLeft = bay ? Math.max(2, family.aircraft() ? (w - 21) / 2 : w / 4) : mid - 1;
        frontRight = bay ? w - 1 - frontLeft : mid + 1;
        switch (culture) {
            case BRICK:
                shell = Blocks.brick_block; shellMeta = 0; trim = Blocks.stonebrick; trimMeta = 0; shade = Blocks.dark_oak_stairs; break;
            case BOARD:
                shell = dwelling ? Blocks.planks : ArchitectureMaterials.PLASTER; shellMeta = dwelling ? 1 : 3;
                trim = Blocks.stonebrick; trimMeta = 0; shade = Blocks.spruce_stairs; break;
            case TIMBER:
                shell = dwelling || family == BARRACKS ? Blocks.planks : Blocks.stained_hardened_clay;
                shellMeta = shell == Blocks.planks ? 1 : 0; trim = Blocks.stonebrick; trimMeta = 0; shade = Blocks.spruce_stairs; break;
            case IMPERIAL:
                shell = civic ? Blocks.stained_hardened_clay : Blocks.brick_block; shellMeta = 0;
                trim = civic ? Blocks.quartz_block : Blocks.stonebrick; trimMeta = 0; shade = Blocks.nether_brick_stairs; break;
            case SHADE:
                shell = Blocks.sandstone; shellMeta = 2; trim = Blocks.stained_hardened_clay; trimMeta = (variant & 2) == 0 ? 0 : 12;
                shade = Blocks.sandstone_stairs; break;
            case GALLERY:
                shell = dwelling ? Blocks.planks : Blocks.stained_hardened_clay; shellMeta = dwelling ? 0 : (variant & 1) == 0 ? 4 : 9;
                trim = Blocks.brick_block; trimMeta = 0; shade = Blocks.jungle_stairs; break;
            case FRAME:
                shell = MilitaryMaterials.CONCRETE; shellMeta = 0; trim = MilitaryMaterials.STEEL_PLATE; trimMeta = 0; shade = Blocks.stone_brick_stairs; break;
            case BASTION:
                shell = Blocks.nether_brick; shellMeta = 0; trim = Blocks.obsidian; trimMeta = 0; shade = Blocks.nether_brick_stairs; break;
            default:
                shell = dwelling ? Blocks.planks : Blocks.stonebrick; shellMeta = 0;
                trim = Blocks.cobblestone; trimMeta = 0; shade = Blocks.oak_stairs; break;
        }
        stair = culture == Grammar.BASTION ? Blocks.nether_brick_stairs : dwelling ? shade : Blocks.stone_brick_stairs;
    }

    private Form form() {
        if (culture == Grammar.BASTION && w >= 12 && d >= 11) {
            if (family == HEADQUARTERS) return w > 17 ? Form.H : Form.T;
            if (family == BUNKER || family == AMMUNITION_BUNKER) return Form.CHAMFER;
            if (family == BARRACKS || family == ARMORY) return Form.STEP;
        }
        if (attached || w < 11 || d < 10 || family == HANGAR || family == HARDENED_SHELTER) return Form.BAR;
        if (family == HOSPITAL || family == SCHOOL || family == HEADQUARTERS || family == TOWN_HALL) {
            if (w >= 19 && d >= 17) return culture == Grammar.IMPERIAL || family == SCHOOL ? Form.U
                    : family == HOSPITAL ? Form.H : Form.T;
            return family == SCHOOL || family == HEADQUARTERS ? Form.L : Form.T;
        }
        if (family == APARTMENTS && w >= 18 && d >= 19) {
            if (culture == Grammar.SHADE || culture == Grammar.IMPERIAL || culture == Grammar.BOARD) return Form.COURT;
            return (variant & 1) == 0 ? Form.U : Form.STEP;
        }
        if (family == TOWER_BLOCK || family == OFFICE || family == COASTAL_HOTEL) return Form.STEP;
        if (bay) return family == FACTORY && w >= 19 ? (culture == Grammar.FRAME ? Form.T : Form.L) : Form.BAR;
        if (dwelling) {
            if (culture == Grammar.SHADE || culture == Grammar.IMPERIAL) return w >= 14 && d >= 14 ? Form.U : Form.CHAMFER;
            return culture == Grammar.TIMBER || culture == Grammar.REGIONAL || (variant & 1) == 0 ? Form.L : Form.BAR;
        }
        if (family == MARKET || family == WATERFRONT_MARKET || family == INN) return Form.L;
        return (variant & 3) == 0 ? Form.CHAMFER : Form.BAR;
    }

    private Roof roof() {
        if (family == PERSONNEL_TENT || family == MEDICAL_TENT || family == COMMAND_TENT || family == SUPPLY_TENT) return Roof.GABLE;
        if (family == HANGAR || family == HARDENED_SHELTER) return Roof.BARREL;
        if (family == FACTORY) return culture == Grammar.FRAME ? Roof.SHED : Roof.MONITOR;
        if (family == GREENHOUSE || family == BARN) return Roof.GABLE;
        if (bay) return culture == Grammar.TIMBER || wet ? Roof.SHED : Roof.MONITOR;
        if (culture == Grammar.BASTION || culture == Grammar.SHADE || family == TOWER_BLOCK || family == OFFICE) return Roof.FLAT;
        if (culture == Grammar.IMPERIAL && (civic || dwelling || military)) return Roof.TIERS;
        if (civic && !cold && culture != Grammar.TIMBER) return family == TOWN_HALL ? Roof.HIP : Roof.FLAT;
        if (form == Form.L && (cold || culture == Grammar.TIMBER || culture == Grammar.REGIONAL)) return Roof.CROSS;
        if (attached || dwelling || cold) return variant % 5 == 2 && !attached ? Roof.HIP : Roof.GABLE;
        return culture == Grammar.GALLERY ? Roof.HIP : Roof.FLAT;
    }

    private int floors() {
        if (bay || family.name().endsWith("_TENT") || family == GREENHOUSE || family == COTTAGE || family == FARMHOUSE
                || family == BUNKER || family == AMMUNITION_BUNKER || family == MESS || family == MARKET
                || family == WATERFRONT_MARKET || family == STORE || family == CAFE || family == CLINIC || w < 8 || d < 10) return 1;
        if (family == APARTMENTS || family == TOWER_BLOCK || family == OFFICE || family == COASTAL_HOTEL || family == MIXED_USE)
            return Math.min(family == TOWER_BLOCK ? 6 : 4, 2 + w / 11 + (variant & 1));
        if (family == GUARD_TOWER || family == CONTROL_TOWER || family == SIGNAL_STATION || family == COASTAL_OBSERVATION) return 3;
        if (culture == Grammar.BASTION && w >= 14 && military) return 3;
        return family.floors >= 2 || family == SCHOOL && w >= 18 ? 2 : 1;
    }

    private boolean mass(int x, int z, int level) {
        if (x < 0 || x >= w || z < 0 || z >= d) return false;
        int side = Math.max(3, w / 4), wing = wingWidth();
        switch (form) {
            case L: return x < w - side || z < d * 2 / 3;
            case T: return z >= d / 2 || x >= side && x < w - side;
            case U: return z < d / 2 || x < wing || x >= w - wing;
            case H: return z >= d / 3 && z < d * 2 / 3 || x < wing || x >= w - wing
                    || z < d / 3 && Math.abs(x - mid) <= 4;
            case COURT: return x < wing || x >= w - wing || z < 6 || z >= d - 6;
            case STEP:
                int inset = level >= 2 ? Math.min(3, level - 1) : 0;
                return x >= inset && x < w - inset && z >= inset && z < d - inset;
            case CHAMFER: return !(x == 0 || x == w - 1) || z > 1 && z < d - 2;
            default: return true;
        }
    }

    private int wingWidth() {
        if (form == Form.COURT) return Math.min(11, Math.max(7, (w - 5) / 2));
        return Math.max(4, w / 3);
    }

    private boolean outer(int x, int z, int level) {
        return !mass(x - 1, z, level) || !mass(x + 1, z, level)
                || !mass(x, z - 1, level) || !mass(x, z + 1, level);
    }

    private boolean core(int x, int z) {
        return floors > 1 && x >= mid - 3 && x <= mid - 2 && z >= 2 && z <= 5;
    }

    private boolean opening(int x, int z, int level) {
        if (level > 0 || outer(x, z, 0) && !mass(x, z, 0)) return false;
        if (z == 0 && x >= frontLeft && x <= frontRight) return true;
        if (form == Form.COURT && (z == 5 || z == d - 6) && Math.abs(x - mid) <= 1) return true;
        if (form == Form.U && z == d / 2 - 1 && Math.abs(x - mid) <= 1) return true;
        return z == d - 1 && (bay || civic || commerce || family == MESS) && Math.abs(x - mid) <= 1;
    }

    private Level planLevel(int n) {
        Level result = new Level(w, d);
        if (bay || family == GREENHOUSE || family.name().endsWith("_TENT")) {
            RoomUse function = family == BARN ? RoomUse.ANIMALS : family == GREENHOUSE ? RoomUse.PLANTS
                    : family == PERSONNEL_TENT ? RoomUse.DORM : family == MEDICAL_TENT ? RoomUse.TREATMENT
                    : family == SUPPLY_TENT || family == WAREHOUSE ? RoomUse.STORAGE : family == COMMAND_TENT ? RoomUse.BRIEFING : RoomUse.WORK;
            result.rooms.add(new Room(1, 2, w - 2, d - 4, function, false));
            return result;
        }
        // Two tracks of rooms open onto the central hall. Wings with a broad cross-hall
        // use larger rooms and additional side access to keep the courtyard links clear.
        int length = family == SCHOOL || family == TOWN_HALL || family == COMMUNITY_HALL || family == LIBRARY ? 8
                : family == HOSPITAL || family == APARTMENTS || family == BARRACKS ? 6 : 5;
        circulation(result, n);
        if (w < 8 || d < 8) return result;
        int margin = form == Form.STEP && n >= 2 ? Math.min(3, n - 1) + 1 : 1;
        wingRooms(result, n, margin, mid - 2, d - margin, length, false);
        wingRooms(result, n, mid + 2, w - margin - 1, d - margin, length, true);
        return result;
    }

    private void circulation(Level level, int n) {
        int lane = wingWidth() - 2;
        for (int z = 1; z < d - 1; z++) for (int x = 1; x < w - 1; x++) {
            if (!openFloor(x, z, n)) continue;
            boolean spine = Math.abs(x - mid) <= 1;
            boolean lobby = z == 1 || z == 6 && floors > 1;
            boolean wings = form == Form.U || form == Form.H || form == Form.COURT;
            boolean sideHall = wings && (x == lane || x == lane - 1 || x == w - lane - 1 || x == w - lane);
            boolean crossHall = wings && (z == 2 || z == 3
                    || form == Form.H && (z == d / 2 || z == d / 2 + 1)
                    || form == Form.COURT && (z == d - 4 || z == d - 5));
            level.circulation[x][z] = spine || lobby || sideHall || crossHall;
        }
    }

    private void wingRooms(Level level, int n, int left, int right, int end, int length, boolean rightSide) {
        int start = 2, index = 0;
        if (right - left < 1) return;
        while (start + 2 < end) {
            Room room = null;
            for (int run = Math.min(length, end - start); run >= 3 && room == null; run--) {
                int a = left;
                while (a <= right) {
                    while (a <= right && !roomColumn(level, a, start, run, n)) a++;
                    int b = a;
                    while (b <= right && roomColumn(level, b, start, run, n)) b++;
                    if (b - a >= 2) {
                        Room candidate = new Room(a, start, b - a, run, function(index * 2 + (rightSide ? 1 : 0), n), rightSide);
                        if (room(level, candidate)) { room = candidate; break; }
                    }
                    a = b + 1;
                }
            }
            if (room != null) index++;
            start += room == null ? 1 : room.d;
        }
    }

    private boolean openFloor(int x, int z, int n) {
        return mass(x, z, n) && !outer(x, z, n) && !core(x, z);
    }

    private boolean roomColumn(Level level, int x, int z, int run, int n) {
        for (int v = z; v < z + run; v++) if (!openFloor(x, v, n) || level.circulation[x][v]) return false;
        return true;
    }

    private boolean room(Level level, Room r) {
        int inner = r.rightSide ? r.x : r.right();
        int landing = inner + (r.rightSide ? -1 : 1);
        int door = -1;
        for (int z = r.z + 1; z < r.back(); z++) if (level.circulation[landing][z]) { door = z; break; }
        boolean frontDoor = door < 0 && level.circulation[inner][r.z - 1];
        if (door < 0 && !frontDoor) return false;
        level.rooms.add(r);
        for (int z = r.z; z <= r.back(); z++) {
            if (z != door && r.w >= 3) level.partition[inner][z] = true;
        }
        if (frontDoor) level.partition[inner][r.z] = false;
        for (int x = r.x; x <= r.right(); x++) {
            level.partition[x][r.back()] = true;
            if (r.use == RoomUse.FLAT && r.d >= 6 && r.w >= 4 && Math.abs(x - inner) != 1)
                level.partition[x][r.back() - 2] = true;
        }
        r.doorX = inner;
        r.doorZ = frontDoor ? r.z : door;
        return true;
    }

    private RoomUse function(int i, int n) {
        switch (family) {
            case COTTAGE: case HOUSE: case FARMHOUSE: case TOWNHOUSE:
                return n > 0 ? pick(i, RoomUse.BEDROOM, RoomUse.BEDROOM, RoomUse.BATH, RoomUse.ARCHIVE)
                        : pick(i, RoomUse.LIVING, RoomUse.KITCHEN, RoomUse.BEDROOM, RoomUse.BATH);
            case APARTMENTS: case TOWER_BLOCK: return RoomUse.FLAT;
            case MIXED_USE: return n == 0 ? pick(i, RoomUse.RETAIL, RoomUse.RETAIL, RoomUse.STORAGE, RoomUse.RECEIPT) : RoomUse.FLAT;
            case COASTAL_HOTEL: case INN:
                return n > 0 ? RoomUse.LODGING : pick(i, RoomUse.RECEIPT, RoomUse.DINING, RoomUse.KITCHEN, RoomUse.STORAGE);
            case SCHOOL: return pick(i + n, RoomUse.CLASSROOM, RoomUse.CLASSROOM, RoomUse.OFFICE, RoomUse.CLASSROOM, RoomUse.READING);
            case HOSPITAL: case CLINIC:
                return n > 0 ? pick(i, RoomUse.WARD, RoomUse.TREATMENT, RoomUse.WARD, RoomUse.BATH)
                        : pick(i, RoomUse.RECEIPT, RoomUse.TREATMENT, RoomUse.WARD, RoomUse.STORAGE);
            case LIBRARY: return pick(i, RoomUse.RECEIPT, RoomUse.READING, RoomUse.ARCHIVE, RoomUse.READING);
            case TOWN_HALL: case HEADQUARTERS: case COMMUNITY_HALL:
                return pick(i + n, RoomUse.RECEIPT, RoomUse.BRIEFING, RoomUse.OFFICE, RoomUse.ARCHIVE);
            case OFFICE: case OFFICE_OF_RECRUITMENT: case SECURITY_OFFICE: case CONTROL_TOWER: case SIGNAL_STATION:
                return pick(i + n, RoomUse.OFFICE, RoomUse.RECEIPT, RoomUse.OFFICE, RoomUse.ARCHIVE);
            case CAFE: case MESS: return pick(i, RoomUse.DINING, RoomUse.DINING, RoomUse.KITCHEN, RoomUse.STORAGE);
            case STORE: case MARKET: case WATERFRONT_MARKET: case QUARTERMASTER:
                return pick(i, RoomUse.RETAIL, RoomUse.RECEIPT, RoomUse.STORAGE, RoomUse.STORAGE);
            case BARRACKS: case FIELD_BARRACKS: return pick(i, RoomUse.DORM, RoomUse.DORM, RoomUse.BATH, RoomUse.STORAGE);
            case ARMORY: case BUNKER: case AMMUNITION_BUNKER: case SILO: return RoomUse.STORAGE;
            default: return pick(i, RoomUse.BRIEFING, RoomUse.STORAGE);
        }
    }

    private static RoomUse pick(int i, RoomUse... choices) { return choices[i % choices.length]; }

    private static final class Level {
        final boolean[][] partition, circulation;
        final List<Room> rooms = new ArrayList<>();
        Level(int w, int d) { partition = new boolean[w][d]; circulation = new boolean[w][d]; }
    }

    private static final class Room {
        final int x, z, w, d;
        final RoomUse use;
        final boolean rightSide;
        int doorX = -1, doorZ = -1;
        Room(int x, int z, int w, int d, RoomUse use, boolean rightSide) {
            this.x = x; this.z = z; this.w = w; this.d = d; this.use = use; this.rightSide = rightSide;
        }
        int right() { return x + w - 1; }
        int back() { return z + d - 1; }
    }

    @Override public int height() { return floors * stride + 8; }
    @Override public int housing() { return family.residential() ? Math.max(1, floors * (family == APARTMENTS || family == TOWER_BLOCK ? 3 : 1)) : 0; }

    @Override public void build(Box clip, boolean objective) {
        if (family == TRENCH || family == COVERED_TRENCH) {
            trench(clip);
            return;
        }
        for (int n = 0; n < floors; n++) levels.add(planLevel(n));
        for (int x = Math.max(0, clip.x); x < Math.min(w, clip.endX()); x++) {
            for (int z = Math.max(0, clip.z); z < Math.min(d, clip.endZ()); z++) column(x, z);
        }
        for (int floor = 0; floor < floors; floor++) {
            if (floor < floors - 1) stairs(floor * stride);
            for (Room room : levels.get(floor).rooms) furnish(room, floor);
            if (furnishing > 0) {
                for (int z = 3; z < d - 2; z += 6) if (mass(mid, z, floor) && !outer(mid, z, floor))
                    put(mid, floor * stride + stride - 1, z, Blocks.glowstone, 0);
            }
        }
        MilitaryLoot.Role loot = loot(objective);
        if (loot != null) {
            int x = Math.min(w - 2, frontRight + 1), z = 2;
            if (!mass(x, z, 0) || outer(x, z, 0) || core(x, z) || levels.get(0).partition[x][z]) x = Math.max(1, mid + 1);
            sink.stock(x, 1, z, loot);
        }
    }

    private void column(int x, int z) {
        if (!mass(x, z, 0)) return;
        sink.foundation(x, z, height(), trim, trimMeta);
        for (int n = 0; n < floors; n++) {
            if (!mass(x, z, n)) return;
            int base = n * stride;
            if (n == 0 || !core(x, z)) put(x, base, z, dwelling ? Blocks.planks : ArchitectureMaterials.TILE, dwelling ? 0 : 1);
            if (outer(x, z, n)) facade(x, z, n, base);
            else if (z == 1 && balcony(x, n)) {
                if ((x + variant) % 4 != 2) {
                    put(x, base + 1, z, shell, shellMeta);
                    put(x, base + 2, z, Blocks.glass_pane, 0);
                }
            }
            else if (levels.get(n).partition[x][z]) {
                for (int y = 1; y < stride; y++) put(x, base + y, z, dwelling ? Blocks.planks : ArchitectureMaterials.PLASTER, 0);
            }
            if (n + 1 == floors || !mass(x, z, n + 1)) roofColumn(x, z, base + stride, n);
        }
    }

    private void facade(int x, int z, int storey, int base) {
        if (z == 0 && balcony(x, storey)) {
            put(x, base + 1, z, Blocks.iron_bars, 0);
            put(x, base + stride - 1, z, trim, trimMeta);
            return;
        }
        boolean door = opening(x, z, storey);
        int clear = bay && z == 0 ? stride - 1 : civic && z == 0 ? 3 : 2;
        boolean party = attached && (x == 0 || x == w - 1);
        int rhythm = culture == Grammar.BOARD || culture == Grammar.FRAME ? 5 : culture == Grammar.BASTION ? 6 : 4;
        int axis = z == 0 || z == d - 1 ? x : x == 0 || x == w - 1 ? z : x + z;
        boolean pier = axis % rhythm == 0 || x == 0 && z == 0 || x == w - 1 && z == d - 1;
        boolean retail = commerce && storey == 0 && z == 0;
        boolean glazed = family == GREENHOUSE || !party && !pier && culture != Grammar.BASTION && lit(x, z, storey);
        for (int y = 1; y < stride; y++) {
            if (door && y <= clear) continue;
            boolean window = glazed && (retail && y <= 3 || y == 2 || civic && y == 3 || bay && y == stride - 2);
            Block block = window ? (bay || party ? Blocks.glass : Blocks.glass_pane) : shell;
            int meta = block == shell ? shellMeta : 0;
            if (!window && (pier && detail > 0 || y == stride - 1 && !dwelling && !bay)) { block = trim; meta = trimMeta; }
            if (culture == Grammar.BASTION && z == 0 && y == 2 && !door) {
                block = x % 6 == 3 ? Blocks.redstone_block : shell; meta = 0;
            }
            if (family.name().endsWith("_TENT")) { block = ArchitectureMaterials.CANVAS; meta = family == MEDICAL_TENT ? 0 : 1; }
            put(x, base + y, z, block, meta);
        }
        if (detail > 0 && storey == 0 && z == 0 && (retail || civic || dwelling) && (retail || Math.abs(x - mid) <= 3)) {
            put(x, clear + 1, z, retail ? ArchitectureMaterials.CANVAS : trim, retail ? ((variant & 1) == 0 ? 14 : 1) : trimMeta);
        }
        if (detail > 1 && culture == Grammar.BASTION && pier && !door && z == 0) {
            put(x, base + 1, z, Blocks.obsidian, 0);
            if (storey == 0 && x % 3 == 0) put(x, base + 3, z, Blocks.glowstone, 0);
        }
        if (culture == Grammar.IMPERIAL && civic && z == 0 && Math.abs(x - mid) <= 5 && storey == 0) {
            put(x, base + stride - 1, z, Blocks.stained_hardened_clay, 14);
            if (Math.abs(x - mid) == 4) for (int rise = 1; rise <= 2; rise++) put(x, rise, z, Blocks.quartz_block, 2);
        }
    }

    private boolean balcony(int x, int level) {
        return detail > 0 && level > 0 && x > 1 && x < w - 2 && mass(x, 0, level) && mass(x, 1, level)
                && (family == APARTMENTS || family == COASTAL_HOTEL || family == MIXED_USE || family == TOWER_BLOCK)
                && (x + variant) % (culture == Grammar.BOARD ? 5 : 6) >= 2
                && (culture == Grammar.BOARD || level % 2 == 0 || level == 1);
    }

    private boolean lit(int x, int z, int storey) {
        Level level = levels.get(storey);
        if (x == 0 && level.partition[1][z] || x == w - 1 && level.partition[w - 2][z]) return false;
        return !(z == 0 && level.partition[x][1] || z == d - 1 && level.partition[x][d - 2]);
    }

    private void roofColumn(int x, int z, int y, int n) {
        int across = Math.min(x, w - x - 1), length = Math.min(z, d - z - 1);
        int lift = 0;
        boolean pitched = true;
        switch (roof) {
            case GABLE: lift = Math.min(6, across); break;
            case HIP: lift = Math.min(5, Math.min(across, length)); break;
            case CROSS: lift = Math.min(6, Math.max(Math.min(across, 3), Math.min(length, 5) - (x < w / 2 ? 2 : 0))); break;
            case SHED: lift = Math.min(4, x / 4); break;
            case MONITOR: lift = x % 6 / 2; break;
            case BARREL: lift = Math.min(5, across / 2 + Math.min(2, across)); break;
            case TIERS:
                lift = across >= 2 && length >= 2 ? 2 : across == 0 && length == 0 ? 1 : 0;
                if (across >= 5 && length >= 3) lift += 2;
                if (civic && Math.abs(x - mid) <= 3 && z >= 2 && z <= 6) lift = Math.max(lift, 4 + (3 - Math.abs(x - mid)) / 2);
                break;
            default: pitched = false; break;
        }
        if (n + 1 < floors) lift = 0;
        if (form == Form.COURT) lift = 0;
        Block tile = family == GREENHOUSE ? Blocks.glass : family.name().endsWith("_TENT") ? ArchitectureMaterials.CANVAS
                : culture == Grammar.BASTION ? Blocks.nether_brick : pitched ? ArchitectureMaterials.ROOF : trim;
        int meta = tile == ArchitectureMaterials.ROOF ? culture == Grammar.IMPERIAL ? 2 : culture == Grammar.BRICK ? 1 : 0 : 0;
        put(x, y, z, tile, meta);
        if (lift > 0) {
            // Gable ends are infilled. The roof remains open above the last occupied floor.
            if (outer(x, z, n)) for (int up = 1; up < lift; up++) put(x, y + up, z, shell, shellMeta);
            if (roof == Roof.TIERS) for (int up = 1; up < lift; up++) put(x, y + up, z, trim, trimMeta);
            boolean stairEdge = (roof == Roof.GABLE || roof == Roof.HIP || roof == Roof.CROSS) && lift < 6
                    && family != GREENHOUSE && !family.name().endsWith("_TENT");
            int facing = roof == Roof.HIP && length < across ? z < d / 2 ? 2 : 0 : x < mid ? 1 : 3;
            put(x, y + lift, z, stairEdge ? ArchitectureMaterials.ROOF_STAIRS : tile, stairEdge ? stairMeta(facing) : meta);
        }
        if ((!pitched || lift == 0 && form == Form.COURT) && outer(x, z, n) && detail > 0) {
            put(x, y + 1, z, trim, trimMeta);
            if (culture == Grammar.BASTION && military && (x + z) % 5 < 2) put(x, y + 2, z, shell, shellMeta);
        }
        if (detail > 0 && n == floors - 1) {
            if (family == FACTORY && x == w - 5 && z >= 3 && z <= 4) {
                for (int up = 1; up <= 7; up++) put(x, y + up, z, Blocks.brick_block, 0);
            } else if ((family == HOSPITAL || family == CLINIC) && x >= mid - 2 && x <= mid + 2 && z >= 2 && z <= 6
                    && (x == mid || z == 4)) {
                put(x, y + lift + 1, z, Blocks.wool, 14);
            } else if (!pitched && (x == mid - 3 || x == mid - 2) && z >= 2 && z <= 5) {
                put(x, y + 1, z, MilitaryMaterials.STEEL_PLATE, 0);
            }
        }
    }

    private void stairs(int base) {
        for (int step = 0; step < 4; step++) for (int x = mid - 3; x <= mid - 2; x++) {
            if (mass(x, step + 2, Math.min(floors - 1, base / stride + 1)))
                put(x, base + step + 1, step + 2, stair, stairMeta(2));
        }
    }

    private int stairMeta(int direction) {
        return new int[]{3, 0, 2, 1}[(direction + turn) & 3];
    }

    private void furnish(Room r, int floor) {
        if (furnishing == 0) return;
        int y = floor * stride + 1;
        int wall = r.rightSide ? r.right() : r.x;
        int row = r.z + (bay ? 1 : 0);
        int along = r.rightSide ? -1 : 1;
        int depth = Math.min(r.back() - 1, row + 2);
        switch (r.use) {
            case LIVING:
                fixture(wall, y, row, ArchitectureMaterials.HOME, 2);
                if (r.w >= 4) fixture(wall + along, y, depth, ArchitectureMaterials.HOME, 1);
                break;
            case KITCHEN:
                fixture(wall, y, row, ArchitectureMaterials.HOUSEHOLD, 0);
                fixture(wall, y, row + 1, ArchitectureMaterials.HOUSEHOLD, 1);
                fixture(wall, y, row + 2, ArchitectureMaterials.HOUSEHOLD, 2);
                break;
            case FLAT: case BEDROOM: case LODGING:
                if (r.use == RoomUse.FLAT) {
                    fixture(wall, y, row, ArchitectureMaterials.HOUSEHOLD, 1);
                    if (r.d >= 5) fixture(wall, y, row + 1, ArchitectureMaterials.HOME, 2);
                }
                if (r.d >= 5 && levels.get(floor).partition[wall][depth]) depth = r.back() - 1;
                if (r.w >= 4 && r.use == RoomUse.FLAT && furnitureCell(r, floor, wall, r.back() - 1)
                        && furnitureCell(r, floor, wall + along, r.back() - 1)) {
                    bed(wall, y, r.back() - 1, along > 0 ? 3 : 1);
                } else if (depth > row && furnitureCell(r, floor, wall, depth - 1)
                        && furnitureCell(r, floor, wall, depth)) {
                    bed(wall, y, depth - 1, 0);
                } else if (furnitureCell(r, floor, wall, depth)) {
                    fixture(wall, y, depth, ArchitectureMaterials.SERVICE, 0);
                }
                if (r.use != RoomUse.FLAT && r.w >= 4) fixture(wall + along, y, row, ArchitectureMaterials.HOME, 3);
                break;
            case BATH:
                fixture(wall, y, row, ArchitectureMaterials.HOUSEHOLD, 0);
                fixture(wall, y, depth, ArchitectureMaterials.HOUSEHOLD, 3);
                break;
            case RECEIPT:
                fixture(wall, y, row, ArchitectureMaterials.CIVIC, 0);
                if (r.d >= 4) fixture(wall, y, depth, ArchitectureMaterials.STREET, 0);
                break;
            case OFFICE: case BRIEFING: case READING: case CLASSROOM:
                if (r.use == RoomUse.CLASSROOM) fixture(wall, y + 1, row, ArchitectureMaterials.CIVIC, 2);
                for (int z = row + 1; z < r.back(); z += 2) {
                    fixture(wall, y, z, ArchitectureMaterials.CIVIC, 3);
                    if (r.w >= 4) fixture(wall + along, y, z, ArchitectureMaterials.HOME, 0);
                }
                if (r.use == RoomUse.READING) put(wall, y, row, Blocks.bookshelf, 0);
                if (r.use == RoomUse.BRIEFING && military) fixture(wall, y, row, ArchitectureMaterials.SERVICE, 3);
                break;
            case TREATMENT: case WARD: case DORM:
                for (int z = row; z < r.back(); z += 2) {
                    fixture(wall, y, z, ArchitectureMaterials.SERVICE, r.use == RoomUse.DORM ? 0 : 1);
                    if (bay && r.w > 8) fixture(r.right(), y, z, ArchitectureMaterials.SERVICE, r.use == RoomUse.DORM ? 0 : 1);
                }
                break;
            case RETAIL: case ARCHIVE: case STORAGE:
                for (int z = row; z < r.back(); z += 2) {
                    if (r.use == RoomUse.ARCHIVE) put(wall, y, z, Blocks.bookshelf, 0);
                    else fixture(wall, y, z, r.use == RoomUse.RETAIL ? ArchitectureMaterials.CIVIC : ArchitectureMaterials.WORKS,
                            r.use == RoomUse.RETAIL ? 1 : 3);
                    if (bay && r.w > 8) fixture(r.right(), y, z, ArchitectureMaterials.WORKS, 3);
                }
                break;
            case DINING:
                for (int z = row; z < r.back() - 1; z += 3) {
                    fixture(wall, y, z, ArchitectureMaterials.HOME, 1);
                    if (r.w >= 4) fixture(wall + along, y, z, ArchitectureMaterials.HOME, 0);
                }
                break;
            case WORK:
                if (family == HANGAR || family == HARDENED_SHELTER || family.parking()) break;
                for (int z = row; z < r.back(); z += 3) {
                    fixture(wall, y, z, ArchitectureMaterials.WORKS, 0);
                    if (r.w >= 8) fixture(r.right(), y, z, ArchitectureMaterials.MACHINE, furnishing == 2 ? z % 4 : 0);
                }
                break;
            case ANIMALS:
                for (int z = row; z < r.back(); z += 3) put(wall, y, z, Blocks.hay_block, 0);
                break;
            case PLANTS:
                for (int z = row; z < r.back(); z++) {
                    put(wall, y - 1, z, Blocks.farmland, 7);
                    put(wall, y, z, Blocks.wheat, z % 5 + 2);
                    put(r.right(), y - 1, z, Blocks.farmland, 7);
                    put(r.right(), y, z, Blocks.carrots, z % 5 + 2);
                }
                break;
            default: break;
        }
    }

    private boolean furnitureCell(Room r, int floor, int x, int z) {
        return openFloor(x, z, floor) && !levels.get(floor).partition[x][z] && !levels.get(floor).circulation[x][z]
                && (x != r.doorX || z != r.doorZ);
    }

    private void bed(int x, int y, int z, int facing) {
        int meta = (facing + turn) & 3;
        put(x, y, z, Blocks.bed, meta);
        put(x + (facing == 1 ? -1 : facing == 3 ? 1 : 0), y, z + (facing == 0 ? 1 : 0), Blocks.bed, meta | 8);
    }

    private void fixture(int x, int y, int z, Block block, int form) {
        int floor = (y - 1) / stride;
        if (mass(x, z, floor) && !outer(x, z, floor) && !core(x, z)
                && !levels.get(floor).partition[x][z] && !levels.get(floor).circulation[x][z] && (x < mid - 1 || x > mid + 1)) {
            put(x, y, z, block, turn | (form << 2));
        }
    }

    private void trench(Box clip) {
        for (int x = Math.max(0, clip.x); x < Math.min(w, clip.endX()); x++) {
            for (int z = Math.max(0, clip.z); z < Math.min(d, clip.endZ()); z++) {
                int lane = z >= d / 2 ? mid + 1 : mid;
                if (Math.abs(x - lane) > 2 || z == d - 1) continue;
                sink.foundation(x, z, 3, trim, trimMeta);
                if (Math.abs(x - lane) < 2 && z >= 2) {
                    put(x, 0, z, Blocks.air, 0);
                    put(x, -1, z, Blocks.planks, 0);
                    if (family == COVERED_TRENCH && z > 3 && z < d - 2) put(x, 2, z, shell, shellMeta);
                } else if (Math.abs(x - lane) == 2) put(x, 1, z, trim, trimMeta);
            }
        }
        sink.stock(mid - 1, 0, d - 3, MilitaryLoot.Role.SUPPLY);
    }

    private MilitaryLoot.Role loot(boolean objective) {
        switch (family) {
            case ARMORY: case AMMUNITION_BUNKER: return MilitaryLoot.Role.ARMORY;
            case BARRACKS: case FIELD_BARRACKS: return MilitaryLoot.Role.BARRACKS;
            case SUPPLY_TENT: case QUARTERMASTER: case BUNKER: return MilitaryLoot.Role.SUPPLY;
            case FACTORY: case WAREHOUSE: case WORKSHOP: case SALVAGE: return MilitaryLoot.Role.INDUSTRIAL;
            case TOWN_HALL: case HEADQUARTERS: return MilitaryLoot.Role.VALUABLES;
            case HOUSE: case FARMHOUSE: case INN: return MilitaryLoot.Role.HOUSEHOLD;
            default: return objective ? MilitaryLoot.Role.SUPPLY : null;
        }
    }

    private void put(int x, int y, int z, Block block, int meta) { sink.put(x, y, z, block, meta); }
}
