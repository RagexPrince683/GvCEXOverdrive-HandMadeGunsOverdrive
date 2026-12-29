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
final class BuildingProgram {
    private enum Form { BAR, L, T, U, H, COURT, STEP, CHAMFER }
    private enum Roof { FLAT, GABLE, HIP, SHED, CROSS, MONITOR, BARREL, TIERS }
    private enum RoomUse { LIVING, KITCHEN, BEDROOM, BATH, FLAT, RECEIPT, OFFICE, ARCHIVE, READING,
        CLASSROOM, TREATMENT, WARD, RETAIL, STORAGE, DINING, LODGING, DORM, WORK, ANIMALS, PLANTS, BRIEFING }

    interface Fabric {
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
            case OFFICE: case LIBRARY: case COMMUNITY_HALL: case MESS: case BARRACKS:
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
    private final Tradition tradition;
    private final StreetHouse street;
    private final ArchitectureCatalog.Kit kit;
    private final int scheme;

    // The stored homeland owns the design even after capture. A null selector
    // reproduces the old envelope for unfinished slices of version 1-5 plans.
    enum Tradition {
        LEGACY, MERIDIAN, BOREAL, NORTHLINE, ORKHON, AZHAR, LIANSHENG, QADIR, FREE_COMPANY, CINDER,
        DUNEWATCH, MAHARLIKA;

        static Tradition select(Grammar grammar, String origin, boolean wet, int districtKey) {
            if (origin == null) return LEGACY;
            for (Tradition style : values()) {
                if (style != LEGACY && style.name().equalsIgnoreCase(origin)) return style;
            }
            switch (grammar) {
                case BOARD: return BOREAL;
                case TIMBER: return NORTHLINE;
                case IMPERIAL: return ORKHON;
                case SHADE: return wet || (districtKey & 8) != 0 ? DUNEWATCH : AZHAR;
                case GALLERY: return wet || (districtKey & 8) != 0 ? MAHARLIKA : LIANSHENG;
                case REGIONAL: return QADIR;
                case FRAME: return FREE_COMPANY;
                case BASTION: return CINDER;
                default: return MERIDIAN;
            }
        }
    }
    private final int w, d, mid, variant, turn, detail, furnishing;
    private final boolean attached, wet, cold, military, civic, commerce, bay, dwelling;
    private Form form;
    private final Roof roof;
    private final int floors, stride;
    private final int frontLeft, frontRight;
    private final Fabric sink;
    private final Block shell, trim, shade, stair;
    private final int shellMeta, trimMeta;
    private final List<Level> levels = new ArrayList<>();

    BuildingProgram(Family family, int width, int depth, int turn, int variant, boolean attached,
                    Grammar culture, String climate, int detail, int furnishing, Fabric sink, String origin, int districtKey, long excluded) {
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

        tradition = Tradition.select(culture, origin, wet, districtKey);
        scheme = Math.floorMod(variant, 3);
        kit = designed() && excluded != -1L ? new ArchitectureCatalog.Kit(
                tradition.name().toLowerCase(java.util.Locale.ROOT), excluded) : null;
        boolean localStreet = tradition == Tradition.NORTHLINE || tradition == Tradition.MERIDIAN;
        boolean infill = family == TOWNHOUSE || family == MIXED_USE || family == STORE || family == CAFE
                || localStreet && (family == HOUSE || family == INN);
        StreetSections.Section section = designed() && w >= 7 && w <= 18 && d >= 10 && infill
                && (attached || localStreet) ? StreetSections.INSTANCE.select(w, d, variant, commerce) : null;
        form = form();
        roof = roof();
        floors = section == null ? floors() : family == STORE || family == CAFE ? 1
                : family == TOWNHOUSE || family == MIXED_USE || family == INN ? 3 : 2;
        stride = section != null ? Math.max(4, Math.min(section.storey, d - 7)) : family == HANGAR || family == HARDENED_SHELTER ? 10 : family == FACTORY || family == WAREHOUSE
                || family == GARAGE || family == BARN ? 7 : bay ? 6 : 4;
        street = section == null ? null : new StreetHouse(section);
        frontLeft = bay ? Math.max(2, family.aircraft() ? (w - 21) / 2 : w / 4) : mid - 1;
        frontRight = bay ? w - 1 - frontLeft : mid + 1;
        if (tradition == Tradition.DUNEWATCH || tradition == Tradition.MAHARLIKA) {
            shell = dwelling ? Blocks.planks : ArchitectureMaterials.PLASTER;
            shellMeta = dwelling ? 0 : 1;
            trim = dwelling ? Blocks.log : Blocks.stonebrick;
            trimMeta = dwelling ? 1 : 0;
            shade = Blocks.jungle_stairs;
        } else switch (culture) {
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

    // Only new plans may change geometry. Earlier saves must finish their original slices.
    void reserveProgram() {
        if (street != null || !designed() || bay) return;
        if (!dwelling && family != BARRACKS && family != FIELD_BARRACKS) return;
        for (int floor = 0; floor < floors; floor++) {
            if (!planLevel(floor).rooms.isEmpty()) continue;
            // A five-cell wing cannot carry both a two-cell hall and a dormitory.
            // First free the side lanes, then try a simpler connected mass.
            reducedHall = true;
            if (planLevel(floor).rooms.isEmpty()) form = Form.BAR;
        }
        for (int floor = 0; floor < floors; floor++) {
            if (planLevel(floor).rooms.isEmpty())
                throw new IllegalArgumentException("empty occupied floor " + family + " " + w + "x" + d);
        }
    }

    private boolean reducedHall;

    private boolean designed() {
        return tradition != Tradition.LEGACY && !family.name().endsWith("_TENT") && family != GREENHOUSE
                && (w >= 8 || attached && w >= 7) && d >= 9;
    }

    private Form form() {
        if (designed() && !attached && w >= 11 && d >= 11) {
            if (family == HANGAR || family == HARDENED_SHELTER) return Form.BAR;
            // A street shop, a shop with a rear service wing and a corner shop
            // have different sales floors. Hotels reserve a continuous stair core.
            if (family == STORE) return scheme == 0 ? Form.BAR : scheme == 1 ? Form.L : Form.T;
            if (family == TOWN_HALL) return scheme == 0 ? Form.T : scheme == 1 ? Form.U : Form.CHAMFER;
            if (family == COASTAL_HOTEL) return scheme == 0 ? Form.L : scheme == 1 ? Form.STEP : Form.U;
            if (family == HOUSE && scheme == 2
                    && (tradition == Tradition.AZHAR || tradition == Tradition.LIANSHENG)) return Form.T;
            if (family == HOUSE && scheme == 2
                    && (tradition == Tradition.DUNEWATCH || tradition == Tradition.MAHARLIKA)) return Form.BAR;
            if (family == HOSPITAL && w >= 20 && d >= 18) return scheme == 0 ? Form.H : scheme == 1 ? Form.U : Form.L;
            if (family == SCHOOL) return scheme == 0 ? Form.U : scheme == 1 ? Form.T : Form.BAR;
            if (family == APARTMENTS && w >= 19 && d >= 19) {
                switch (tradition) {
                    case BOREAL: return scheme == 0 ? Form.BAR : scheme == 1 ? Form.L : Form.U;
                    case AZHAR: case LIANSHENG: return scheme == 0 ? Form.COURT : scheme == 1 ? Form.U : Form.L;
                    case MERIDIAN: case NORTHLINE: return scheme == 0 ? Form.L : scheme == 1 ? Form.BAR : Form.T;
                    case QADIR: case MAHARLIKA: return scheme == 0 ? Form.STEP : scheme == 1 ? Form.CHAMFER : Form.L;
                    default: return scheme == 0 ? Form.U : scheme == 1 ? Form.STEP : Form.H;
                }
            }
            if (bay) {
                if (family == FACTORY) return scheme == 0 ? Form.BAR : scheme == 1 ? Form.L : Form.CHAMFER;
                return scheme == 0 ? Form.CHAMFER : scheme == 1 ? Form.BAR : Form.L;
            }
            if (family == TOWER_BLOCK || family == OFFICE)
                return scheme == 0 ? Form.BAR : scheme == 1 ? Form.STEP : Form.CHAMFER;
            if (family == HOSPITAL) return scheme == 0 ? Form.U : Form.L;
            if (military) {
                if (scheme == 0) return Form.CHAMFER;
                if (scheme == 1) return w >= 17 ? Form.H : Form.T;
                return family == BARRACKS ? Form.L : Form.U;
            }
            switch (tradition) {
                case BOREAL: return dwelling ? (scheme == 0 ? Form.L : Form.BAR) : scheme == 1 ? Form.U : Form.BAR;
                case DUNEWATCH: return scheme == 0 ? Form.L : Form.CHAMFER;
                case LIANSHENG: return w >= 19 && d >= 19 && scheme != 1 ? Form.COURT : scheme == 1 ? Form.L : Form.U;
                case ORKHON: return scheme == 0 ? Form.T : scheme == 1 ? Form.U : Form.CHAMFER;
                case NORTHLINE: return scheme == 0 ? Form.L : scheme == 1 ? Form.T : Form.BAR;
                case AZHAR: return w >= 19 && d >= 19 && scheme != 2 ? Form.COURT : scheme == 1 ? Form.L : Form.U;
                case MERIDIAN: return scheme == 0 ? Form.BAR : scheme == 1 ? Form.L : Form.T;
                case FREE_COMPANY: return scheme == 0 ? Form.T : scheme == 1 ? Form.STEP : Form.U;
                case QADIR: return scheme == 0 ? Form.L : scheme == 1 ? Form.CHAMFER : Form.U;
                case MAHARLIKA: return scheme == 0 ? Form.CHAMFER : scheme == 1 ? Form.STEP : Form.L;
                case CINDER: return scheme == 0 ? Form.H : scheme == 1 ? Form.T : Form.U;
                default: break;
            }
        }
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
        if (designed()) {
            if (family == HANGAR) return scheme == 0 ? Roof.BARREL : scheme == 1 ? Roof.MONITOR : Roof.GABLE;
            if (family == HARDENED_SHELTER) return Roof.BARREL;
            if (family == FACTORY || family == WORKSHOP) {
                if (tradition == Tradition.CINDER || tradition == Tradition.ORKHON) return Roof.TIERS;
                if (tradition == Tradition.FREE_COMPANY || scheme == 2) return Roof.SHED;
                return Roof.MONITOR;
            }
            if (family == WAREHOUSE) return scheme == 0 ? Roof.GABLE : scheme == 1 ? Roof.BARREL : Roof.MONITOR;
            if (bay) return Roof.SHED;
            if (family == TOWER_BLOCK || family == OFFICE || form == Form.STEP) return Roof.FLAT;
            switch (tradition) {
                case BOREAL: return dwelling ? Roof.GABLE : Roof.FLAT;
                case DUNEWATCH: return scheme == 1 ? Roof.SHED : Roof.HIP;
                case LIANSHENG: return civic ? Roof.FLAT : Roof.TIERS;
                case ORKHON: return scheme == 2 && dwelling ? Roof.HIP : Roof.TIERS;
                case NORTHLINE: return form == Form.L ? Roof.CROSS : Roof.GABLE;
                case MERIDIAN: return scheme == 0 ? Roof.HIP : Roof.GABLE;
                case MAHARLIKA: return dwelling ? Roof.HIP : Roof.FLAT;
                default: return Roof.FLAT;
            }
        }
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
        if (designed() && family == TOWER_BLOCK && w >= 19
                && (tradition == Tradition.AZHAR || tradition == Tradition.MAHARLIKA || tradition == Tradition.FREE_COMPANY)) return 6;
        if (family == APARTMENTS || family == TOWER_BLOCK || family == OFFICE || family == COASTAL_HOTEL || family == MIXED_USE)
            return Math.min(family == TOWER_BLOCK ? 6 : 4, 2 + w / 11 + (variant & 1));
        if (family == GUARD_TOWER || family == CONTROL_TOWER || family == SIGNAL_STATION || family == COASTAL_OBSERVATION) return 3;
        if (culture == Grammar.BASTION && w >= 14 && military) return 3;
        return family.floors >= 2 || family == SCHOOL && w >= 18 ? 2 : 1;
    }

    private boolean mass(int x, int z, int level) {
        if (x < 0 || x >= w || z < 0 || z >= d) return false;
        if (designed() && form == Form.STEP && level >= 2) {
            return x >= 1 && x < w - 1 && z >= 1 && z < d - 1;
        }
        int side = Math.max(3, w / 4), wing = wingWidth();
        // The front stem must carry the two-wide stair and its exterior cheek.
        if (designed() && form == Form.T) side = Math.min(side, mid - 4);
        if (designed() && !attached && !bay && z == 0 && w >= 12 && d >= 12 && form == Form.BAR) {
            // Keep the front landing and portico in a single continuous volume.
            int edge = Math.min(x, w - x - 1);
            if (tradition == Tradition.CINDER && !military && edge > 2 && Math.abs(x - mid) > 2)
                return false;
            if (tradition == Tradition.MERIDIAN && dwelling && scheme == 0
                    && Math.abs(x - mid) > 2 && edge > 0 && edge < 3) return false;
        }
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
        if (designed()) {
            if (commerce && n == 0) length = Math.max(4, d / 2);
            else if (tradition == Tradition.BOREAL && !dwelling || military) length = 6;
            else if (tradition == Tradition.QADIR || tradition == Tradition.LIANSHENG) length = 4;
            else if (tradition == Tradition.FREE_COMPANY || tradition == Tradition.AZHAR) length = 8;
        }
        circulation(result, n);
        if (w < 8 || d < 8) return result;
        int margin = 1;
        if (form == Form.STEP && n >= 2) margin = designed() ? 2 : Math.min(3, n - 1) + 1;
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
            boolean wings = !reducedHall && (form == Form.U || form == Form.H || form == Form.COURT);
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
                if (designed() && n == 0 && scheme == 1)
                    return pick(i, RoomUse.KITCHEN, RoomUse.LIVING, RoomUse.BATH, RoomUse.BEDROOM);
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

    int height() { return floors * stride + 8; }
    int housing() { return family.residential() ? Math.max(1, floors * (family == APARTMENTS || family == TOWER_BLOCK ? 3 : 1)) : 0; }

    void build(Box clip, boolean objective) {
        if (family == TRENCH || family == COVERED_TRENCH) {
            trench(clip);
            return;
        }
        if (street != null) {
            street.build(clip, objective);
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

    /**
     * A narrow party-wall section. The front room, passage, stair run and rear
     * room are allocated together before any pilaster or sill is permitted.
     */
    private final class StreetHouse {
        final StreetSections.Section source;
        final int line, door, flight, start, rear, partition, pitch;
        final boolean shop, mirror, gable, terrace, gallery, timbered, sideWing;
        final boolean[] lights = new boolean[w];

        StreetHouse(StreetSections.Section source) {
            this.source = source;
            shop = commerce;
            line = Math.max(1, Math.min(source.threshold[2] - 1, d - stride - 5));
            rear = d - 2;
            pitch = StreetSections.INSTANCE.pitch(tradition.name().toLowerCase(java.util.Locale.ROOT), w);
            mirror = (variant & 4) != 0 || scheme == 1;
            int leaf = 1 + (source.threshold[0] - source.wall[0]) * (w - 2) / source.wall[1];
            door = shop ? (mirror ? w - 3 : 2) : Math.max(2, Math.min(w - 3, mirror ? w - 1 - leaf : leaf));
            flight = (shop ? mirror : door > mid) ? 1 : w - 3;
            start = line + 2;
            partition = Math.min(rear - 3, Math.max(line + 3, (line + rear) / 2));
            terrace = tradition == Tradition.AZHAR || tradition == Tradition.QADIR || tradition == Tradition.FREE_COMPANY
                    || tradition == Tradition.CINDER || tradition == Tradition.BOREAL && !dwelling;
            gable = !terrace && (tradition == Tradition.NORTHLINE && scheme != 1
                    || scheme == 0 && tradition != Tradition.MERIDIAN && tradition != Tradition.MAHARLIKA
                    && tradition != Tradition.DUNEWATCH && tradition != Tradition.BOREAL);
            gallery = tradition == Tradition.DUNEWATCH || tradition == Tradition.MAHARLIKA;
            timbered = tradition == Tradition.ORKHON || tradition == Tradition.LIANSHENG;
            sideWing = !attached && w >= 12 && d >= 15 && scheme == 1 && flight == 1 && floors > 1;
            // Scale intervals as assemblies. Keep a masonry return on both ends.
            int last = 0;
            for (int[] pair : source.windows) {
                int axis = (pair[0] + pair[1] - 2 * source.wall[0]) * (w - 2) / (2 * source.wall[1]) + 1;
                int width = pair[1] - pair[0] >= 2 && w >= 10 ? 2 : 1;
                int left = Math.max(last + 1, Math.max(1, axis - width / 2));
                if (left + width >= w) continue;
                for (int i = left; i < left + width; i++) lights[mirror ? w - 1 - i : i] = true;
                last = left + width;
            }
        }

        void build(Box clip, boolean objective) {
            for (int x = Math.max(0, clip.x); x < Math.min(w, clip.endX()); x++) {
                for (int z = Math.max(0, clip.z); z < Math.min(d, clip.endZ()); z++) {
                    sink.foundation(x, z, height(), Blocks.stonebrick, 0);
                    put(x, 0, z, Blocks.stonebrick, 0);
                    for (int n = 0; n < floors; n++) storey(x, z, n);
                    roof(x, z);
                }
            }
            if (detail > 0) front();
            for (int n = 0; n < floors; n++) {
                if (n + 1 < floors) {
                    for (int i = 0; i < stride; i++) for (int dx = 0; dx < 2; dx++)
                        put(flight + dx, n * stride + i + 1, start + i, Blocks.oak_stairs, stairMeta(2));
                }
                if (furnishing != 0) rooms(n);
            }
            MilitaryLoot.Role role = loot(objective);
            if (role != null) sink.stock(flight == 1 ? w - 2 : 1, 1, rear - 1, role);
        }

        private void storey(int x, int z, int n) {
            int floor = n * stride;
            boolean party = x == 0 || x == w - 1;
            boolean pier = x <= 1 || x >= w - 2;
            if (sideWing && n > 0 && x > w - 4 && z > partition) return;
            boolean passage = x == door || x == mid;
            boolean landing = x == flight || x == flight + 1;
            int recess = shop && n == 0 && !pier && x != door && Math.abs(x - door) > 1 ? source.shopRecess : 0;
            int plane = line + recess;
            if (z < plane) {
                if (n > 0 && z == line - 1 && (scheme == 2 || gallery) && !pier) {
                    put(x, floor, z, Blocks.stonebrick, 0);
                    put(x, floor + 1, z, Blocks.iron_bars, 0);
                }
                return;
            }
            if (z > rear) return;
            boolean cut = n > 0 && landing && z > start && z < start + stride;
            if (n > 0 && !cut) put(x, floor, z, Blocks.planks, 1);
            boolean returnWall = sideWing && n > 0 && (x == w - 4 && z > partition || z == partition && x >= w - 4);
            if (shop && scheme == 2 && n == 0 && !landing && !passage && !party
                    && z == rear - 2 && w >= 9 && d >= 13) {
                for (int y = 1; y < stride; y++) put(x, y, z, Blocks.planks, 0);
                return;
            }
            if (z == plane || z == rear || party || returnWall) {
                boolean entry = n == 0 && (z == line && x == door || z == rear && x == mid);
                boolean display = shop && n == 0 && z == plane && !pier && x != door && Math.abs(x - door) > 1;
                boolean window = !entry && (!party && (z == plane ? lights[x] : z == rear && x % pitch != 0)
                        || party && !attached && (z == line + 2 || z == rear - 2)
                        || returnWall && x == w - 4 && z == rear - 2);
                int bottom = Math.max(2, Math.min(stride - 3, source.firstSill % source.storey));
                if (source.shopRecess > 0 && n > 0) bottom = 2 + (n == 1 && stride == 6 ? 1 : 0);
                if (n == 0) bottom = 2;
                for (int rise = 1; rise < stride; rise++) {
                    int y = floor + rise;
                    if (entry && rise <= 2) {
                        put(x, y, z, Blocks.wooden_door, rise == 1 ? (turn + 1) & 3 : 8);
                    } else if (display && rise <= stride - 2) {
                        put(x, y, z, Blocks.glass_pane, 0);
                    } else if (window && rise >= bottom && rise < Math.min(stride - 1, bottom + 2)) {
                        put(x, y, z, Blocks.glass_pane, 0);
                    } else if (timbered && z == line && !entry && (x == 0 || x == w - 1 || x % pitch == 0)) {
                        put(x, y, z, Blocks.log, 1);
                    } else if (rise == stride - 1 || pier && z == line || entry || n == 0 && rise == 1) {
                        put(x, y, z, trim, trimMeta);
                    } else if (tradition == Tradition.NORTHLINE && scheme == 0 || tradition == Tradition.MERIDIAN) {
                        put(x, y, z, Blocks.brick_block, 0);
                    } else put(x, y, z, shell, shellMeta);
                }
                return;
            }
            // The passage continues through the rear service room. A stair gets
            // its own wall lane and a two-cell landing on either end.
            if (z == partition && !landing && !passage && x != mid - 1) {
                for (int y = 1; y < stride; y++) put(x, floor + y, z, Blocks.planks, 1);
            }
            int flank = flight == 1 ? 3 : w - 4;
            if (x == flank && z >= start && z < start + stride && !passage && !cut && w >= 10) {
                for (int y = 1; y < stride; y++) put(x, floor + y, z, Blocks.planks, 0);
            }
            if (detail > 0 && x == mid && z == line + 1) put(x, floor + stride - 1, z, Blocks.glowstone, 0);
        }

        private void front() {
            int apron = line - 1;
            for (int x = 0; x < w; x++) {
                int top = floors * stride;
                boolean pilaster = x == 0 || x == w - 1;
                boolean threshold = x == door;
                boolean support = x == door - 1 || x == door + 1;
                if (support || pilaster) {
                    for (int y = 1; y < stride; y++) put(x, y, apron, trim, trimMeta);
                }
                if (shop && !threshold && !support && !pilaster && (scheme != 2 || x > 1 && x < w - 2)) {
                    put(x, 1, apron, Blocks.stone_slab, 0);
                    put(x, stride - 1, apron, Blocks.wool, (variant & 1) == 0 ? 13 : 14);
                }
                if (scheme == 2 && !threshold && !support && !pilaster && (x == 1 || x == w - 2)) {
                    for (int up = 1; up < stride; up++) {
                        if (timbered || gallery) put(x, up, apron, Blocks.log, 1);
                        else put(x, up, apron, trim, trimMeta);
                    }
                }
                if (threshold) put(x, 3, apron, Blocks.stone_slab, 8);
                if (threshold || support) put(x, 4, apron, trim, trimMeta);
                for (int n = 1; n < floors; n++) {
                    int base = n * stride;
                    if (gallery) {
                        if (pilaster || support && !lights[x]) {
                            for (int rise = 0; rise < stride; rise++) put(x, base + rise, apron, Blocks.log, 0);
                        }
                        continue;
                    }
                    if (timbered) put(x, base, apron, Blocks.planks, 1);
                    else if (scheme != 2 || x <= 1 || x >= w - 2) put(x, base, apron, Blocks.stone_slab, 8);
                    if (tradition == Tradition.NORTHLINE && scheme == 0 && pilaster) {
                        for (int rise = 1; rise < stride; rise++)
                            put(x, base + rise, apron, Blocks.sandstone, 2);
                    }
                    if (!lights[x] || scheme == 2) continue;
                    int sill = base + (source.shopRecess > 0 && n == 1 && stride == 6 ? 2 : 1);
                    put(x, sill, apron, Blocks.stone_slab, 8);
                    if (scheme == 0 && x > 1 && !lights[x - 1])
                        put(x - 1, sill + 1, apron, Blocks.cobblestone_wall, 0);
                    if (scheme == 0 && x + 2 < w && !lights[x + 1])
                        put(x + 1, sill + 1, apron, Blocks.cobblestone_wall, 0);
                }
                if (scheme == 1 && !terrace && !gallery && x > 0 && x < w - 1) {
                    int ridge = Math.min(3, Math.min(x - 1, w - 2 - x));
                    for (int y = 1; y <= ridge; y++)
                        put(x, top + y, apron, x == mid && y == 1 ? Blocks.glass : trim, x == mid && y == 1 ? 0 : trimMeta);
                    put(x, top + ridge + 1, apron, Blocks.stone_brick_stairs, stairMeta(x < mid ? 1 : 3));
                }
                if (terrace && x == 0 && tradition == Tradition.CINDER) {
                    for (int up = 1; up <= 3; up++) put(x, top + up, apron, shell, shellMeta);
                }
                put(x, top - 1, apron, Blocks.stone_slab, 8);
                put(x, top, apron, trim, trimMeta);
                if (line > 1 && StreetSections.INSTANCE.eaves(tradition.name().toLowerCase(java.util.Locale.ROOT)) >= 2)
                    put(x, top, apron - 1, Blocks.stone_slab, 8);
            }
        }

        private void roof(int x, int z) {
            if (z < line || z > rear) return;
            int base = floors * stride;
            if (sideWing && x > w - 4 && z > partition) {
                int wingBase = stride;
                put(x, wingBase, z, Blocks.stonebrick, 0);
                put(x, wingBase + 1, z, Blocks.stone_slab, 0);
                return;
            }
            int across = Math.min(x, w - x - 1);
            int length = Math.min(z - line, rear - z);
            int lift = terrace ? 0 : Math.min(6, gable ? across : length);
            put(x, base, z, Blocks.planks, 1);
            int face = gable ? x < mid ? 1 : 3 : z < (line + rear + 1) / 2 ? 2 : 0;
            boolean cheek = gable ? z == line || z == rear : x == 0 || x == w - 1;
            if (cheek) for (int y = 1; y <= lift; y++) {
                boolean dormer = gable && x == mid && y <= 2 && lift >= 4;
                put(x, base + y, z, dormer ? Blocks.glass : shell, dormer ? 0 : shellMeta);
            }
            if (terrace) {
                if (length == 0 || across == 0) put(x, base + 1, z, trim, trimMeta);
            } else if (lift == 6 || (gable ? w : rear - line + 1) == 2 * lift + 1)
                put(x, base + lift + 1, z, Blocks.stonebrick, 0);
            else put(x, base + lift + 1, z, Blocks.stone_brick_stairs, stairMeta(face));
            if (x == 1 && z == rear - 2 && !terrace) {
                for (int up = 1; up <= Math.min(7, lift + 3); up++) put(x, base + up, z, Blocks.brick_block, 0);
            }
        }

        private void rooms(int n) {
            int base = n * stride, side = flight == 1 ? w - 2 : 1;
            int inward = side == 1 ? 1 : -1;
            if (shop && n == 0) {
                put(side, 1, line + 2, ArchitectureMaterials.CIVIC, 4 | turn);
                if (w >= 10) put(side + inward, 1, partition - 1, ArchitectureMaterials.CIVIC, turn);
                put(side, 1, rear - (scheme == 2 ? 1 : 2), ArchitectureMaterials.WORKS, 4 | turn);
                return;
            }
            if (n == 0) {
                put(side, 1, line + 2, ArchitectureMaterials.HOME, 8 | turn);
                if (w >= 10) put(side + inward, 1, line + 2, ArchitectureMaterials.HOME, 4 | turn);
                put(side, 1, rear - 2, ArchitectureMaterials.HOUSEHOLD, 4 | turn);
            } else {
                bed(side, base + 1, line + 1, 0);
                if (sideWing) return;
                put(side, base + 1, rear - 1, ArchitectureMaterials.HOME, 12 | turn);
                if (w >= 10) put(side + inward, base + 1, rear - 1, ArchitectureMaterials.CIVIC, 12 | turn);
            }
        }
    }

    private void column(int x, int z) {
        if (!mass(x, z, 0)) return;
        if (kit != null && kit.footing != null)
            sink.foundation(x, z, height(), ArchitecturePart.lookup(kit.footing.family.id), kit.footing.meta);
        else sink.foundation(x, z, height(), trim, trimMeta);
        for (int n = 0; n < floors; n++) {
            if (!mass(x, z, n)) return;
            int base = n * stride;
            if (n == 0 || !core(x, z)) put(x, base, z, dwelling ? Blocks.planks : ArchitectureMaterials.TILE, dwelling ? 0 : 1);
            if (outer(x, z, n)) facade(x, z, n, base);
            else if (z == 1 && arcade(x, n)) {
                boolean portal = opening(x, 0, n) || n > 0 && x == mid;
                boolean jamb = x == frontLeft - 1 || x == frontRight + 1 || x == 1 || x == w - 2;
                boolean tall = n == 0 && (civic || commerce);
                for (int y = 1; y < stride; y++) {
                    if (portal && y <= (civic && n == 0 ? 3 : 2)) continue;
                    if (jamb) put(x, base + y, z, trim, trimMeta);
                    else if (!portal && (y == 2 || tall && y == 1))
                        part(x, base + y, z, kit == null ? null : tall ? kit.display : kit.frame, 0, Blocks.glass_pane, 0);
                    else put(x, base + y, z, shell, shellMeta);
                }
            }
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
        if (designed()) {
            elevation(x, z, storey, base);
            return;
        }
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

    private boolean arcade(int x, int level) {
        if (!designed() || bay || w < 10 || !mass(x, 0, level) || x == 0 || x == w - 1) return false;
        if (level > 0) return x > 1 && x < w - 2 && mass(x, 1, level) && !outer(x, 1, level)
                && (tradition == Tradition.DUNEWATCH || tradition == Tradition.MAHARLIKA
                || tradition == Tradition.BOREAL && !dwelling || family == COASTAL_HOTEL);
        return civic || commerce || tradition == Tradition.DUNEWATCH || tradition == Tradition.AZHAR
                || tradition == Tradition.MAHARLIKA || tradition == Tradition.LIANSHENG
                || tradition == Tradition.ORKHON || scheme == 2 && dwelling;
    }

    private int pitch() {
        switch (tradition) {
            case BOREAL: return dwelling ? 3 : 5;
            case ORKHON: case CINDER: return 6;
            case FREE_COMPANY: case DUNEWATCH: return 5;
            case QADIR: case NORTHLINE: return 3;
            default: return 4;
        }
    }

    // The front circulation strip belongs to the arcade. No furniture or
    // partitions may project through the inner leaf. Keep the stair landing free.
    private void elevation(int x, int z, int n, int base) {
        boolean entry = opening(x, z, n);
        int normal = !mass(x, z - 1, n) ? 0 : !mass(x + 1, z, n) ? 1 : !mass(x, z + 1, n) ? 2 : 3;
        boolean alongX = !mass(x, z - 1, n) || !mass(x, z + 1, n);
        int axis = alongX ? x : z;
        int span = alongX ? w : d;
        int offset = Math.min(axis, span - 1 - axis);
        boolean end = alongX && (!mass(x - 1, z, n) || !mass(x + 1, z, n));
        boolean jamb = z == 0 && (x == frontLeft - 1 || x == frontRight + 1);
        boolean post = end || jamb || offset % pitch() == 0;
        boolean display = commerce && n == 0 && z == 0;
        boolean curtain = !military && (family == OFFICE || family == TOWER_BLOCK || tradition == Tradition.FREE_COMPANY);
        boolean loading = bay && z == 0 && entry;
        boolean slit = military || tradition == Tradition.CINDER;
        boolean glass = !post && !(attached && (x == 0 || x == w - 1)) && lit(x, z, n)
                && (!slit || offset % pitch() == 2);
        boolean porch = z == 0 && arcade(x, n);
        boolean portal = z == 0 && n == 0 && !bay && x >= frontLeft && x <= frontRight;
        boolean shoulder = portal && (x == frontLeft || x == frontRight);
        for (int y = 1; y < stride; y++) {
            boolean head = y == stride - 1;
            if (kit != null && detail > 0 && !entry && !porch && head && !end && !post && !military
                    && (dwelling || civic || family == COASTAL_HOTEL)) {
                // The solid backing is included in the head; keep the lintel out of the room.
                part(x, base + y, z, kit.cornice, normal, trim, trimMeta);
                continue;
            }
            if (portal && head && detail > 0 && !civic && kit != null) {
                part(x, base + y, z, kit.lintel, normal, trim, trimMeta);
                continue;
            }
            if (portal && head && detail > 0 && !civic) {
                if (shoulder) put(x, base + y, z, shade, stairMeta(x == frontLeft ? 3 : 1) | 4);
                else put(x, base + y, z, trim, trimMeta);
                continue;
            }
            if (loading && head && kit != null && kit.roller != null && stride > 5) {
                // Stowed shutter leaves leave the full-height loading route below the header.
                part(x, base + y, z, kit.roller, 0, trim, trimMeta);
                continue;
            }
            if (portal && kit != null && kit.door != null && shoulder && y <= 2 && !porch && !commerce && !civic) {
                // Recess the open leaf along the left jamb. Keep a two-cell public route beside it.
                if (x == frontLeft) part(x, base + y, z, kit.door, 0, shell, shellMeta);
                continue;
            }
            if (loading && head && family != HANGAR && family != HARDENED_SHELTER) {
                put(x, base + y, z, MilitaryMaterials.STEEL_PLATE, 0);
                continue;
            }
            if (entry && (loading || y <= (civic && z == 0 ? 3 : 2))) continue;
            if (porch && post && kit != null && detail > 0) {
                ArchitectureCatalog.State member = head ? kit.beam : y == stride - 2 ? kit.bracket : kit.post;
                part(x, base + y, z, member, 0, trim, trimMeta);
                continue;
            }
            if (porch && !head && !post) {
                if (n == 0 && (tradition == Tradition.AZHAR || civic) && y == stride - 2
                        && (offset % pitch() == 1 || offset % pitch() == pitch() - 1)) {
                    put(x, base + y, z, shade, stairMeta(x < mid ? 3 : 1) | 4);
                    continue;
                }
                if (n > 0 && y == 1)
                    part(x, base + y, z, kit == null ? null : kit.rail, 0, Blocks.iron_bars, 0);
                continue;
            }
            boolean light = glass && !porch && !entry && !head && (bay ? y == stride - 2 :
                    display || curtain || y == 2 || civic && y == 3);
            boolean frame = head || post || glass && y == 1;
            if (family == FACTORY && !entry && !post && y == stride - 3 && glass)
                light = true;
            if (family == HOSPITAL && z == 0 && n == 1 && (x == mid && y <= 3 || Math.abs(x - mid) == 1 && y == 2)) {
                put(x, base + y, z, Blocks.wool, 14);
                continue;
            }
            if (kit != null && light && military && !bay) {
                part(x, base + y, z, kit.louver, normal, Blocks.iron_bars, 0);
                continue;
            }
            if (light) {
                ArchitectureCatalog.State lightUnit = kit == null ? null : display ? kit.display
                        : curtain || bay ? kit.curtain : kit.frame;
                part(x, base + y, z, lightUnit, normal, bay ? Blocks.glass : Blocks.glass_pane, 0);
            }
            else if (head && porch && detail > 0 && !post && kit != null)
                part(x, base + y, z, display ? kit.awning : kit.beam, normal, trim, trimMeta);
            else if (head && porch && detail > 0 && !post)
                put(x, base + y, z, shade, stairMeta(2) | 4);
            else if (post && !head && tradition == Tradition.NORTHLINE)
                put(x, base + y, z, Blocks.log, 1);
            else if (head && tradition == Tradition.ORKHON)
                put(x, base + y, z, Blocks.stained_hardened_clay, 14);
            else if (head && tradition == Tradition.BOREAL && !dwelling)
                put(x, base + y, z, ArchitectureMaterials.PLASTER, 0);
            else if (kit != null && frame && !head && !post && y == 1 && glass && !light && !entry && !military && !bay)
                part(x, base + y, z, kit.footing, normal, trim, trimMeta);
            else if (frame) put(x, base + y, z, trim, trimMeta);
            else part(x, base + y, z, kit == null ? null : kit.wall, normal, shell, shellMeta);
        }
    }

    private boolean balcony(int x, int level) {
        return !designed() && detail > 0 && level > 0 && x > 1 && x < w - 2 && mass(x, 0, level) && mass(x, 1, level)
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
        if (designed() && roof == Roof.TIERS && civic) lift = Math.min(6, lift);
        if (designed() && roof == Roof.MONITOR && tradition == Tradition.BOREAL)
            lift = Math.min(3, Math.min(across, Math.abs(x - mid) <= 2 ? 3 : 1));
        if (designed() && roof == Roof.GABLE && form == Form.L && z >= d * 2 / 3)
            lift = Math.max(0, Math.min(5, Math.min(x, w - Math.max(3, w / 4) - x - 1)));
        if (designed() && (roof == Roof.HIP || roof == Roof.CROSS) && form != Form.BAR) {
            // Follow the actual wing returns, including the internal cheeks.
            int distance = 0;
            while (distance < 5 && mass(x - distance - 1, z, n) && mass(x + distance + 1, z, n)
                    && mass(x, z - distance - 1, n) && mass(x, z + distance + 1, n)) distance++;
            lift = distance;
        }
        if (n + 1 < floors) lift = 0;
        if (form == Form.COURT) lift = 0;
        if (designed() && n == floors - 1 && !civic && roof == Roof.GABLE && scheme == 1 && w >= 12
                && form == Form.BAR && !attached && !bay && z >= 2 && z <= 4 && Math.abs(x - mid) <= 1) {
            // Close both cheeks, the glazed front and the saddle into the main pitch.
            int ridge = Math.min(6, mid - 1);
            int cap = ridge + 1 - Math.abs(x - mid);
            put(x, y, z, shell, shellMeta);
            for (int up = 1; up < cap; up++) {
                boolean light = x == mid && z == 2 && up >= ridge - 1 && up <= ridge;
                put(x, y + up, z, light ? Blocks.glass : shell, light ? 0 : shellMeta);
            }
            put(x, y + cap, z, ArchitectureMaterials.ROOF, 0);
            return;
        }
        Block tile = family == GREENHOUSE ? Blocks.glass : family.name().endsWith("_TENT") ? ArchitectureMaterials.CANVAS
                : culture == Grammar.BASTION ? Blocks.nether_brick : pitched ? ArchitectureMaterials.ROOF : trim;
        int meta = tile == ArchitectureMaterials.ROOF ? culture == Grammar.IMPERIAL ? 2 : culture == Grammar.BRICK ? 1 : 0 : 0;
        if (kit != null && pitched && tile == ArchitectureMaterials.ROOF)
            part(x, y, z, kit.deck, 0, tile, meta);
        else put(x, y, z, tile, meta);
        if (kit != null && pitched && lift == 0 && outer(x, z, n) && n == floors - 1
                && form != Form.COURT && detail > 0 && roof != Roof.MONITOR) {
            int edge = !mass(x, z - 1, n) ? 0 : !mass(x + 1, z, n) ? 1 : !mass(x, z + 1, n) ? 2 : 3;
            ArchitectureCatalog.State verge = roof == Roof.TIERS ? kit.sweep[edge] : kit.eave[edge];
            part(x, y + 1, z, verge, 0, tile, meta);
        }
        if (lift > 0) {
            // Gable ends are infilled. The roof remains open above the last occupied floor.
            if (outer(x, z, n)) for (int up = 1; up < lift; up++) put(x, y + up, z, shell, shellMeta);
            if (roof == Roof.TIERS || designed() && (roof == Roof.MONITOR || roof == Roof.SHED)) {
                for (int up = 1; up < lift; up++) put(x, y + up, z, trim, trimMeta);
            }
            boolean stairEdge = (roof == Roof.GABLE || roof == Roof.HIP || roof == Roof.CROSS) && lift < 6
                    && family != GREENHOUSE && !family.name().endsWith("_TENT");
            int facing = roof == Roof.HIP && length < across ? z < d / 2 ? 2 : 0 : x < mid ? 1 : 3;
            if (kit == null) {
                put(x, y + lift, z, stairEdge ? ArchitectureMaterials.ROOF_STAIRS : tile, stairEdge ? stairMeta(facing) : meta);
            } else {
                int fall = x < mid ? 3 : 1;
                if (roof == Roof.HIP && length < across) fall = z < d / 2 ? 0 : 2;
                ArchitectureCatalog.State cap = kit.deck;
                if (roof == Roof.TIERS) cap = kit.sweep[z < d / 2 ? 0 : 2];
                else if (roof == Roof.SHED) cap = kit.low[3];
                else if (roof == Roof.MONITOR) cap = kit.monitor[0];
                else if (roof == Roof.BARREL) cap = kit.barrel[fall];
                else if (roof == Roof.HIP && length == across && lift < 5)
                    cap = kit.hip[z < d / 2 ? x < mid ? 0 : 1 : x < mid ? 3 : 2];
                else if (roof == Roof.CROSS && across == length && lift < 5)
                    cap = kit.valley[z < d / 2 ? x < mid ? 0 : 1 : x < mid ? 3 : 2];
                else if (stairEdge) cap = kit.slope[fall];
                else if (roof == Roof.GABLE && Math.abs(x - mid) <= 1) cap = kit.ridge[0];
                part(x, y + lift, z, cap, 0, tile, meta);
            }
        }
        if ((!pitched || lift == 0 && form == Form.COURT) && outer(x, z, n) && detail > 0) {
            int edge = z == 0 ? 0 : x == w - 1 ? 1 : z == d - 1 ? 2 : 3;
            if (kit != null && !military) part(x, y + 1, z, kit.parapet, edge, trim, trimMeta);
            else put(x, y + 1, z, trim, trimMeta);
            if (culture == Grammar.BASTION && military && (x + z) % 5 < 2) put(x, y + 2, z, shell, shellMeta);
        }
        if (designed() && detail > 0 && n == floors - 1 && crown(x, z, y, lift)) return;
        if (detail > 0 && n == floors - 1) {
            if (!designed() && family == FACTORY && x == w - 5 && z >= 3 && z <= 4) {
                for (int up = 1; up <= 7; up++) put(x, y + up, z, Blocks.brick_block, 0);
            } else if ((family == HOSPITAL || family == CLINIC) && x >= mid - 2 && x <= mid + 2 && z >= 2 && z <= 6
                    && (x == mid || z == 4)) {
                put(x, y + lift + 1, z, Blocks.wool, 14);
            } else if (!pitched && (x == mid - 3 || x == mid - 2) && z >= 2 && z <= 5) {
                put(x, y + 1, z, MilitaryMaterials.STEEL_PLATE, 0);
            }
        }
    }

    // Each roof feature owns a complete vertical interval above a solid deck.
    // The height budget includes seven free layers; no writes leave the parcel.
    private boolean crown(int x, int z, int y, int lift) {
        int side = Math.abs(x - mid);
        boolean keep = military && tradition == Tradition.CINDER;
        boolean lantern = family == TOWN_HALL || family == HEADQUARTERS || family == SCHOOL;
        if ((lantern || keep) && w >= 12 && side <= 2 && z >= 1 && z <= 5 && !attached) {
            boolean rim = side == 2 || z == 1 || z == 5;
            boolean corner = side == 2 && (z == 1 || z == 5);
            for (int up = 1; up <= 5; up++) {
                Block part = trim;
                int meta = trimMeta;
                if (rim && !corner && up >= 2 && up <= 4) {
                    part = keep ? Blocks.iron_bars : Blocks.glass;
                    meta = 0;
                } else if (!rim && up == 3) {
                    part = Blocks.glowstone;
                    meta = 0;
                } else if (!rim && up < 5) continue;
                put(x, y + up, z, part, meta);
            }
            if (keep ? corner : !rim) put(x, y + 6, z, shell, shellMeta);
            if (!keep && side == 0 && z == 3) put(x, y + 7, z, trim, trimMeta);
            return true;
        }
        if (family == FACTORY && (x == w - 5 || x == w - 4) && z >= 3 && z <= 4) {
            for (int up = 1; up <= 7; up++) {
                if (up == 4 || up == 7) put(x, y + up, z, trim, trimMeta);
                else put(x, y + up, z, Blocks.brick_block, 0);
            }
            return true;
        }
        if (family == WAREHOUSE && z >= 2 && z <= d - 3 && side <= 1 && roof == Roof.GABLE) {
            put(x, y + lift, z, side == 0 ? ArchitectureMaterials.ROOF : Blocks.glass, 0);
            return true;
        }
        if (roof != Roof.FLAT || w < 12 || d < 12) return false;
        int edge = Math.min(x, w - 1 - x);
        if (tradition == Tradition.CINDER && edge <= 2 && (z <= 2 || z >= d - 3)) {
            for (int up = 1; up <= 3; up++) put(x, y + up, z, shell, shellMeta);
            if (edge == 0 || z == 0 || z == d - 1) put(x, y + 4, z, trim, trimMeta);
            return true;
        }
        if (tradition == Tradition.AZHAR && edge <= 1 && z >= 3 && z <= 4) {
            for (int up = 1; up <= 4; up++) put(x, y + up, z, up == 3 ? Blocks.iron_bars : shell, up == 3 ? 0 : shellMeta);
            return true;
        }
        if (tradition == Tradition.QADIR && x >= 2 && x <= 4 && z >= d - 6 && z <= d - 4) {
            for (int up = 1; up <= 3; up++) {
                boolean vent = up == 2 && z == d - 6 && x == 3;
                put(x, y + up, z, vent ? Blocks.iron_bars : shell, vent ? 0 : shellMeta);
            }
            return true;
        }
        return false;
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

    private void part(int x, int y, int z, ArchitectureCatalog.State state, int face, Block fallback, int damage) {
        if (state == null) {
            put(x, y, z, fallback, damage);
            return;
        }
        int pose = state.family.rotate(state.meta, face + turn);
        put(x, y, z, ArchitecturePart.lookup(state.family.id), pose);
    }

    private void put(int x, int y, int z, Block block, int meta) { sink.put(x, y, z, block, meta); }
}
