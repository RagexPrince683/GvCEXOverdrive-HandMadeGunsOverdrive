package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import java.util.Locale;
import java.util.Random;

/** Building modules use a local front entrance and an adjoining, independently graded street. */
final class ModularBuildings {
    enum Family {
        SQUARE(8, 8, 1), TOWN_HALL(9, 8, 2), SCHOOL(10, 8, 1), CLINIC(9, 8, 2), PARK(8, 8, 1),
        COTTAGE(6, 7, 1), HOUSE(8, 8, 2), TOWNHOUSE(7, 9, 3), APARTMENTS(10, 10, 4), TOWER_BLOCK(10, 10, 7),
        MARKET(9, 8, 1), STORE(8, 7, 2), CAFE(8, 8, 1), INN(9, 9, 3), OFFICE(9, 10, 5),
        FACTORY(10, 10, 1), FREIGHT_YARD(10, 9, 1), WORKSHOP(9, 7, 1), WAREHOUSE(10, 9, 1),
        FARMHOUSE(8, 7, 1), BARN(8, 9, 1), FIELD(9, 9, 1), GREENHOUSE(8, 9, 1), SILO(7, 7, 1),
        PIER(7, 10, 1), BOATHOUSE(8, 10, 1), WATERFRONT_MARKET(9, 8, 1), COASTAL_HOTEL(10, 10, 4),
        HEADQUARTERS(9, 9, 2), OFFICE_OF_RECRUITMENT(8, 7, 1), QUARTERMASTER(9, 8, 1),
        BARRACKS(9, 9, 2), FIELD_BARRACKS(8, 8, 1), MESS(10, 8, 1), HOSPITAL(10, 9, 2),
        PERSONNEL_TENT(8, 9, 1), COMMAND_TENT(8, 8, 1), MEDICAL_TENT(8, 9, 1), SUPPLY_TENT(7, 8, 1),
        MAINTENANCE_SHELTER(10, 9, 1), MOTOR_POOL(10, 10, 1), GARAGE(10, 10, 1), FUEL_POINT(8, 9, 1),
        TRANSPORT_DEPOT(10, 10, 1), ARMORY(9, 9, 1), AMMUNITION_BUNKER(9, 9, 1),
        HELIPAD(10, 10, 1), HANGAR(10, 11, 1), HARDENED_SHELTER(10, 11, 1), CONTROL_TOWER(8, 8, 3),
        RUNWAY(10, 11, 1), DIRT_STRIP(9, 11, 1), NAVAL_DOCK(9, 10, 1), COASTAL_OBSERVATION(7, 7, 2),
        GUARDHOUSE(6, 7, 1), CHECKPOINT(8, 8, 1), GUARD_TOWER(6, 6, 2), BUNKER(8, 9, 1),
        TRENCH(10, 10, 1), COVERED_TRENCH(10, 10, 1), SIGNAL_STATION(8, 7, 2), TRAINING_YARD(10, 9, 1),
        SALVAGE(8, 8, 1), MIXED_USE(10, 10, 4), LIBRARY(9, 9, 2), COMMUNITY_HALL(9, 9, 1),
        SECURITY_OFFICE(9, 8, 2), FIRE_STATION(10, 10, 2), TAXIWAY(10, 11, 1),
        OFFICE_TOWER(10, 10, 8), TERMINAL(12, 11, 2);

        final int width, depth, floors;
        Family(int width, int depth, int floors) { this.width = width; this.depth = depth; this.floors = floors; }
        int height() { return floors * 4 + 6; }
        boolean water() { return this == PIER || this == BOATHOUSE || this == NAVAL_DOCK; }
        boolean runway() { return this == RUNWAY || this == DIRT_STRIP; }
        boolean aircraft() { return this == HELIPAD || this == HANGAR || this == HARDENED_SHELTER || this == RUNWAY || this == DIRT_STRIP || this == TAXIWAY; }
        boolean parking() { return this == MOTOR_POOL || this == GARAGE || this == MAINTENANCE_SHELTER || this == TRANSPORT_DEPOT; }
        boolean residential() {
            return this == COTTAGE || this == HOUSE || this == TOWNHOUSE || this == APARTMENTS || this == TOWER_BLOCK
                    || this == FARMHOUSE || this == INN || this == COASTAL_HOTEL || this == MIXED_USE;
        }
        boolean guard() {
            return this == HEADQUARTERS || this == BARRACKS || this == FIELD_BARRACKS || this == PERSONNEL_TENT
                    || this == BUNKER || this == CHECKPOINT || this == GUARDHOUSE || this == GUARD_TOWER
                    || this == TRENCH || this == COVERED_TRENCH || this == COMMAND_TENT;
        }
        String service() {
            switch (this) {
                case MARKET: case STORE: case WATERFRONT_MARKET: case MIXED_USE: return "general";
                case TOWN_HALL: case HEADQUARTERS: case QUARTERMASTER: case COMMAND_TENT: return "quartermaster";
                case OFFICE_OF_RECRUITMENT: return "recruitment";
                case ARMORY: return "weapons";
                default: return "";
            }
        }
        String id() { return name().toLowerCase(Locale.ROOT); }
    }

    enum Style {
        MARITIME(Blocks.brick_block, 0, Blocks.stonebrick, 0, Blocks.stone_brick_stairs, 0, false),
        BOREAL(Blocks.planks, 1, Blocks.cobblestone, 0, Blocks.spruce_stairs, 1, true),
        DUNE(Blocks.sandstone, 2, Blocks.sandstone, 0, Blocks.sandstone_stairs, 0, false),
        IMPERIAL(Blocks.stained_hardened_clay, 0, Blocks.stonebrick, 0, Blocks.nether_brick_stairs, 3, true),
        FRONTIER(Blocks.planks, 0, Blocks.cobblestone, 0, Blocks.oak_stairs, 0, true),
        WORKS(Blocks.stonebrick, 0, Blocks.stained_hardened_clay, 9, Blocks.stone_brick_stairs, 0, false),
        CINDER(Blocks.nether_brick, 0, Blocks.cobblestone, 0, Blocks.nether_brick_stairs, 3, false),
        COMMONS(Blocks.cobblestone, 0, Blocks.log, 0, Blocks.oak_stairs, 0, true),
        COMPANY(Blocks.stonebrick, 0, MilitaryMaterials.CONCRETE, 0, Blocks.stone_brick_stairs, 1, false),
        RIVERLAND(Blocks.planks, 3, Blocks.brick_block, 0, Blocks.jungle_stairs, 3, true),
        ALPINE(Blocks.planks, 1, Blocks.stonebrick, 0, Blocks.spruce_stairs, 1, true);

        final Block wall, frame, stairs;
        final int wallMeta, frameMeta, wood;
        final boolean pitched;
        Style(Block wall, int wallMeta, Block frame, int frameMeta, Block stairs, int wood, boolean pitched) {
            this.wall = wall; this.wallMeta = wallMeta; this.frame = frame; this.frameMeta = frameMeta;
            this.stairs = stairs; this.wood = wood; this.pitched = pitched;
        }
        static Style design(String homeland, String climate) {
            switch (homeland) {
                case "insurgency": return COMMONS;
                case "free_company": return COMPANY;
                case "crossroads": return RIVERLAND;
                case "northline": return ALPINE;
                default: return choose(homeland, climate);
            }
        }
        static Style choose(String homeland, String climate) {
            switch (homeland) {
                case "maritime": return MARITIME;
                case "boreal": return BOREAL;
                case "dunewatch": return DUNE;
                case "orkhon": return IMPERIAL;
                case "cinder_raiders": return CINDER;
                case "union": return WORKS;
                default:
                    switch (climate) {
                        case "desert": case "mesa": case "savanna": return DUNE;
                        case "taiga": case "snow": return BOREAL;
                        default: return FRONTIER;
                    }
            }
        }
    }

    static final class Placement {
        final int x, y, z, rotation, width, depth, variant;
        final Family family;

        Placement(int x, int y, int z, int rotation, int width, int depth, Family family, int variant) {
            this.x = x; this.y = y; this.z = z; this.rotation = rotation;
            this.width = width; this.depth = depth; this.family = family; this.variant = variant;
        }

        int[] point(int u, int dy, int v) {
            return new int[]{x + MilitarySiteLayout.rotateX(u, v, rotation), y + dy,
                    z + MilitarySiteLayout.rotateZ(u, v, rotation)};
        }

        int[] entrance() { return family.runway() ? point(0, 1, ModularSiteLayout.HUB) : point(width / 2, 1, 0); }
        int[] station() { return point(width / 2, 1, 2); }

        SettlementFootprint bounds(int down) {
            int[] end = point(width - 1, 0, depth - 1);
            return new SettlementFootprint(Math.min(x, end[0]), Math.max(0, y - down), Math.min(z, end[2]),
                    Math.max(x, end[0]), Math.min(255, y + family.height()), Math.max(z, end[2]));
        }
    }

    private final World world;
    private final Placement plot;
    private final Style style;
    private final Family family;
    private final int w, d;

    private ModularBuildings(World world, Placement plot, Style style) {
        this.world = world; this.plot = plot; this.style = style; family = plot.family;
        w = plot.width - 1; d = plot.depth - 1;
    }

    static void build(World world, Placement plot, Style style, MilitaryLoot.SiteStock stock, boolean objective, String homeland) {
        if (homeland == null) new ModularBuildings(world, plot, style).build();
        else SettlementArchitecture.build(world, plot, style, homeland);
        if (!stock.enabled() || plot.family.runway() || !objective && !familySupplies(plot.family)) return;
        int[] position = homeland == null ? plot.point(plot.width - 2, 1, plot.depth - 2) : supplyPosition(world, plot);
        if (position == null) return;
        MilitaryLoot.Role role = plot.family == Family.ARMORY || plot.family == Family.AMMUNITION_BUNKER
                ? MilitaryLoot.Role.ARMORY : MilitaryLoot.Role.SUPPLY;
        world.setBlock(position[0], position[1], position[2], role.kind.block, 0, 2);
        TileEntity chest = world.getTileEntity(position[0], position[1], position[2]);
        if (chest instanceof IInventory) {
            Random random = MilitarySites.random(world, plot.x, plot.z, 0x35F53934ACAA132FL);
            stock.fill((IInventory) chest, role, objective, random);
        }
    }

    private static int[] supplyPosition(World world, Placement plot) {
        int level = plot.family == Family.COVERED_TRENCH ? -1 : 1;
        for (int depth = plot.depth - 2; depth >= 3; depth--) {
            for (int x : new int[]{plot.width - 2, 1}) {
                int[] pos = plot.point(x, level, depth);
                if (world.isAirBlock(pos[0], pos[1], pos[2])
                        && world.getBlock(pos[0], pos[1] - 1, pos[2]).getMaterial().isSolid()) return pos;
            }
        }
        if (familySupplies(plot.family)) return null;
        int[] pos = plot.point(1, 1, 1);
        return world.isAirBlock(pos[0], pos[1], pos[2]) ? pos : null;
    }

    private static boolean familySupplies(Family family) {
        switch (family) {
            case SUPPLY_TENT: case QUARTERMASTER: case ARMORY: case WAREHOUSE: case AMMUNITION_BUNKER:
            case TRANSPORT_DEPOT: case BUNKER: case COVERED_TRENCH: case SALVAGE: return true;
            default: return false;
        }
    }

    private void build() {
        switch (family) {
            case SQUARE: case PARK: case MARKET: case WATERFRONT_MARKET: plaza(); break;
            case PERSONNEL_TENT: case COMMAND_TENT: case MEDICAL_TENT: case SUPPLY_TENT: tent(); break;
            case HELIPAD: case RUNWAY: case DIRT_STRIP: airside(); break;
            case HANGAR: case HARDENED_SHELTER: case GARAGE: case MAINTENANCE_SHELTER: case MOTOR_POOL:
            case TRANSPORT_DEPOT: case FREIGHT_YARD: case FUEL_POINT: vehicleFacility(); break;
            case TRENCH: case COVERED_TRENCH: trench(); break;
            case BUNKER: case AMMUNITION_BUNKER: bunker(); break;
            case TRAINING_YARD: case CHECKPOINT: fieldPosition(); break;
            case FIELD: case GREENHOUSE: case SILO: agriculture(); break;
            case PIER: case NAVAL_DOCK: case BOATHOUSE: deck(); break;
            case FACTORY: case WAREHOUSE: case WORKSHOP: industrial(); break;
            default: house(); break;
        }
    }

    private void house() {
        int floors = family.floors;
        if (family == Family.TOWER_BLOCK || family == Family.OFFICE) floors -= plot.variant & 1;
        frame(w, d, floors, family == Family.BARN ? 5 : 4);
        if (family == Family.TOWER_BLOCK || family == Family.OFFICE) {
            for (int x = 0; x <= w; x += 2) line(x, 1, 0, x, floors * 4 + 1, 0, style.frame, style.frameMeta);
            door(0);
            line(2, floors * 4 + 1, 2, w - 2, floors * 4 + 2, d - 2, style.frame, style.frameMeta);
        }
        if (family == Family.GUARD_TOWER || family == Family.CONTROL_TOWER || family == Family.SIGNAL_STATION
                || family == Family.COASTAL_OBSERVATION) {
            for (int i = 1; i <= 4; i++) put(w / 2, floors * 4 + i, d / 2, Blocks.iron_bars, 0);
            put(w / 2, floors * 4 + 5, d / 2, Blocks.redstone_block, 0);
        }
        furnish(0);
        for (int i = 1; i < floors; i++) furnish(i * 4);
        if (family == Family.GUARD_TOWER || family == Family.CONTROL_TOWER || family == Family.COASTAL_OBSERVATION) {
            for (int x = 1; x < w; x++) put(x, (floors - 1) * 4 + 2, 0, Blocks.glass_pane, 0);
        }
    }

    private void frame(int right, int back, int floors, int stride) {
        for (int storey = 0; storey < floors; storey++) {
            int base = storey * stride;
            line(0, base, 0, right, base, back, Blocks.planks, style.wood);
            for (int y = base + 1; y < base + stride; y++) {
                for (int x = 0; x <= right; x++) {
                    windowWall(x, y, 0, x, right, base);
                    windowWall(x, y, back, x, right, base);
                }
                for (int z = 1; z < back; z++) {
                    windowWall(0, y, z, z, back, base);
                    windowWall(right, y, z, z, back, base);
                }
            }
            put(right / 2, base + stride - 1, back / 2, Blocks.glowstone, 0);
        }
        for (int storey = 0; storey + 1 < floors; storey++) for (int stair = 0; stair < stride; stair++) {
            int z = back - stride + stair;
            int nextFloor = (storey + 1) * stride;
            put(1, nextFloor, z, Blocks.air, 0);
            put(1, storey * stride + 1 + stair, z, Blocks.oak_stairs, stairMeta(2));
        }
        door(0);
        int roof = floors * stride;
        if (family.floors < 4 && (style.pitched && family != Family.HEADQUARTERS || family == Family.BARN)) {
            for (int x = 0; x <= right; x++) {
                int height = Math.min(x, right - x);
                line(x, roof + height, 0, x, roof + height, back, style.stairs, stairMeta(x <= right / 2 ? 0 : 1));
                line(x, roof, 0, x, roof + height - 1, 0, style.wall, style.wallMeta);
                line(x, roof, back, x, roof + height - 1, back, style.wall, style.wallMeta);
            }
        } else {
            line(0, roof, 0, right, roof, back, style.frame, style.frameMeta);
            line(0, roof + 1, 0, right, roof + 1, 0, style.frame, style.frameMeta);
            line(0, roof + 1, back, right, roof + 1, back, style.frame, style.frameMeta);
        }
    }

    private void windowWall(int x, int y, int z, int n, int edge, int base) {
        boolean corner = n == 0 || n == edge;
        boolean window = y == base + 2 && !corner && n % (family.floors > 3 ? 3 : 4) != 0;
        put(x, y, z, window ? Blocks.glass_pane : corner ? style.frame : style.wall,
                window ? 0 : corner ? style.frameMeta : style.wallMeta);
    }

    private void furnish(int base) {
        int y = base + 1;
        switch (family) {
            case CLINIC: case HOSPITAL: case MEDICAL_TENT:
                for (int z = 2; z < d - 1; z += 3) {
                    cot(w - 3, y, z, 0);
                    fixture(w - 2, y, z + 1, MilitaryMaterials.SCREEN, 0);
                    fixture(w - 2, y + 1, z + 1, MilitaryMaterials.SCREEN, 0);
                }
                counter(2, y, 2, 0);
                counter(3, y, 2, 0);
                put(w - 1, y, d - 1, Blocks.brewing_stand, 0);
                break;
            case BARRACKS: case FIELD_BARRACKS: case PERSONNEL_TENT:
                for (int z = 2; z < d - 1; z += 3) {
                    cot(w - 2, y, z, 12);
                    fixture(w - 1, y, z + 1, MilitaryMaterials.LOCKER, 3);
                    if (family != Family.PERSONNEL_TENT) fixture(w - 1, y + 1, z + 1, MilitaryMaterials.LOCKER, 3);
                }
                if (base == 0) put(2, y, d - 1, Blocks.crafting_table, 0);
                break;
            case HOUSE: case COTTAGE: case TOWNHOUSE: case FARMHOUSE: case APARTMENTS: case TOWER_BLOCK: case INN: case COASTAL_HOTEL:
                cot(w - 2, y, d - 2, style == Style.DUNE ? 14 : 11);
                fixture(w - 1, y, d - 1, MilitaryMaterials.LOCKER, 3);
                counter(w - 1, y, 2, 3);
                put(w - 2, y, 2, Blocks.furnace, furnaceMeta(3));
                put(2, y, 2, Blocks.oak_stairs, stairMeta(0));
                put(3, y, 2, Blocks.wooden_slab, style.wood | 8);
                if (family.floors > 2) put(w - 1, y, d / 2, Blocks.bookshelf, 0);
                break;
            case MESS: case CAFE:
                for (int z = 2; z < d - 2; z += 3) {
                    line(2, y, z, 3, y, z, Blocks.wooden_slab, style.wood | 8);
                    put(2, y, z + 1, Blocks.oak_stairs, stairMeta(3));
                    if (w > 6) {
                        put(w - 2, y, z, Blocks.wooden_slab, style.wood | 8);
                        put(w - 2, y, z + 1, Blocks.oak_stairs, stairMeta(3));
                    }
                }
                line(w - 3, y, d - 1, w - 1, y, d - 1, Blocks.furnace, furnaceMeta(0));
                counter(w - 2, y, d - 2, 0);
                break;
            case SCHOOL:
                for (int z = 2; z < d - 2; z += 2) for (int x : new int[]{2, w - 2}) {
                    counter(x, y, z, 0);
                    put(x, y, z - 1, Blocks.oak_stairs, stairMeta(2));
                }
                line(2, y + 1, d, w - 2, y + 2, d, Blocks.wool, 15);
                counter(w / 2, y, d - 1, 0);
                break;
            case TOWN_HALL: case HEADQUARTERS: case OFFICE_OF_RECRUITMENT: case COMMAND_TENT: case OFFICE:
                if (family == Family.HEADQUARTERS || family == Family.COMMAND_TENT) {
                    for (int x = 3; x < w - 1; x++) counter(x, y, d / 2, 0);
                    put(w - 1, y, 3, Blocks.crafting_table, 0);
                } else for (int z = 3; z < d - 1; z += 3) {
                    counter(w - 2, y, z, 3);
                    put(w - 1, y, z, Blocks.oak_stairs, stairMeta(1));
                }
                line(2, y, d - 1, w - 1, y, d - 1, Blocks.bookshelf, 0);
                break;
            case STORE: case QUARTERMASTER: case ARMORY: case SUPPLY_TENT: case SALVAGE:
                for (int z = 2; z < d - 1; z++) {
                    fixture(w - 1, y, z, MilitaryMaterials.LOCKER, 3);
                    if (family != Family.SUPPLY_TENT && z % 2 == 0) fixture(w - 1, y + 1, z, MilitaryMaterials.LOCKER, 3);
                }
                counter(2, y, 2, 0);
                counter(3, y, 2, 0);
                break;
            case BARN:
                for (int z = 2; z < d; z += 3) {
                    put(1, y, z, Blocks.hay_block, 0);
                    line(w - 2, y, z, w - 1, y, z, Blocks.fence, 0);
                }
                break;
            default: put(w - 1, y, d - 1, Blocks.crafting_table, 0);
        }
    }

    private void cot(int x, int y, int z, int color) {
        int direction = (plot.rotation + 3) & 3;
        put(x, y, z, Blocks.bed, direction);
        put(x + 1, y, z, Blocks.bed, direction | 8);
        if (x > 2) put(x - 1, y, z, Blocks.carpet, color);
    }

    private void counter(int x, int y, int z, int facing) {
        fixture(x, y, z, MilitaryMaterials.COUNTER, facing);
    }

    private void fixture(int x, int y, int z, Block block, int facing) {
        put(x, y, z, block, (plot.rotation + facing) & 3);
    }

    private int furnaceMeta(int facing) {
        switch ((plot.rotation + facing) & 3) {
            case 1: return 5;
            case 2: return 3;
            case 3: return 4;
            default: return 2;
        }
    }

    private void plaza() {
        line(0, 0, 0, w, 0, d, Blocks.stonebrick, 0);
        if (family == Family.PARK || family == Family.SQUARE) {
            line(1, 0, 2, 2, 0, d - 2, Blocks.grass, 0);
            line(w - 2, 0, 2, w - 1, 0, d - 2, Blocks.grass, 0);
            for (int z = 3; z < d - 1; z += 2) put(2, 1, z, Blocks.red_flower, plot.variant % 9);
            put(w - 1, 1, d - 2, Blocks.oak_stairs, stairMeta(1));
            line(w / 2 - 1, 1, d - 3, w / 2 + 1, 1, d - 1, style.frame, style.frameMeta);
            put(w / 2, 1, d - 2, Blocks.water, 0);
            return;
        }
        for (int x : new int[]{1, w - 3}) {
            line(x, 1, 3, x, 3, 3, Blocks.fence, 0);
            line(x + 2, 1, d - 1, x + 2, 3, d - 1, Blocks.fence, 0);
            line(x, 3, 3, x + 2, 3, d - 1, Blocks.wool, x == 1 ? 14 : 11);
            line(x, 1, 4, x + 2, 1, 4, Blocks.wooden_slab, style.wood | 8);
        }
    }

    private void tent() {
        int cloth = family == Family.MEDICAL_TENT ? 0 : style == Style.DUNE ? 4 : 13;
        line(0, 0, 0, w, 0, d, Blocks.planks, style.wood);
        for (int x = 0; x <= w; x++) {
            int y = 2 + Math.min(x, w - x);
            line(x, y, 0, x, y, d, Blocks.wool, cloth);
            line(x, 1, d, x, y, d, Blocks.wool, cloth);
        }
        for (int x : new int[]{0, w}) {
            line(x, 1, 0, x, 2, 0, Blocks.fence, 0);
            line(x, 1, d, x, 2, d, Blocks.fence, 0);
        }
        if (family == Family.MEDICAL_TENT) {
            put(w / 2, 4, 0, Blocks.wool, 14);
            line(w / 2 - 1, 3, 0, w / 2 + 1, 3, 0, Blocks.wool, 14);
        }
        put(w / 2, 3, d / 2, Blocks.glowstone, 0);
        furnish(0);
    }

    private void vehicleFacility() {
        line(0, 0, 0, w, 0, d, Blocks.stone, 0);
        int middle = w / 2;
        if (family == Family.MOTOR_POOL || family == Family.FREIGHT_YARD || family == Family.FUEL_POINT) {
            for (int x : new int[]{0, w}) for (int z = 2; z <= d; z++) put(x, 0, z, Blocks.wool, 4);
            if (family == Family.FUEL_POINT) {
                for (int x : new int[]{1, w - 2}) {
                    line(x, 1, 4, x + 1, 2, d - 1, Blocks.iron_block, 0);
                    put(x, 1, 3, Blocks.tripwire_hook, (plot.rotation + 2) & 3);
                }
            }
            if (family == Family.FREIGHT_YARD) for (int z = 3; z < d - 1; z += 3) {
                line(1, 1, z, 2, 2, z + 1, Blocks.hardened_clay, 0);
            }
            put(middle, 0, d - 1, Blocks.wool, 0);
            return;
        }
        int clearance = family == Family.HANGAR || family == Family.HARDENED_SHELTER ? 6 : 4;
        for (int x = 0; x <= w; x++) {
            int curve = family == Family.HARDENED_SHELTER || family == Family.HANGAR ? Math.min(2, Math.min(x, w - x)) : 0;
            line(x, clearance + curve, 0, x, clearance + curve, d, style.frame, style.frameMeta);
            if (family != Family.MAINTENANCE_SHELTER) line(x, 1, d, x, clearance + curve, d, style.wall, style.wallMeta);
            if (curve > 0) line(x, clearance, 0, x, clearance + curve - 1, 0, style.frame, style.frameMeta);
        }
        for (int x : new int[]{0, w}) {
            if (family == Family.MAINTENANCE_SHELTER) for (int z : new int[]{1, d - 1}) line(x, 1, z, x, 3, z, Blocks.log, 0);
            else line(x, 1, 0, x, clearance - 1, d, style.wall, style.wallMeta);
        }
        if (family == Family.HARDENED_SHELTER) {
            line(1, 1, 0, 1, 4, 0, style.frame, style.frameMeta);
            line(w - 1, 1, 0, w - 1, 4, 0, style.frame, style.frameMeta);
        }
        put(1, 1, d - 1, Blocks.anvil, 0);
        put(w - 1, 1, d - 1, Blocks.crafting_table, 0);
        put(middle, clearance - 1, d / 2, Blocks.glowstone, 0);
    }

    private void airside() {
        line(0, 0, 0, w, 0, d, family == Family.DIRT_STRIP ? Blocks.gravel : Blocks.stone, 0);
        if (family == Family.HELIPAD) {
            int x = w / 2, z = d / 2;
            line(x - 1, 0, z - 2, x - 1, 0, z + 2, Blocks.wool, 0);
            line(x + 1, 0, z - 2, x + 1, 0, z + 2, Blocks.wool, 0);
            put(x, 0, z, Blocks.wool, 0);
            for (int px : new int[]{0, w}) for (int pz : new int[]{0, d}) put(px, 0, pz, Blocks.glowstone, 0);
        } else {
            for (int z = 1; z <= d; z += 4) put(w / 2, 0, z, Blocks.wool, 0);
            for (int x : new int[]{0, w}) for (int z = 0; z <= d; z += 3) put(x, 0, z, Blocks.glowstone, 0);
        }
    }

    private void trench() {
        // The traversable zigzag descends at the public entrance and opens into a firing bay and dugout.
        int centre = w / 2;
        for (int z = 0; z <= d; z++) {
            int x = z < d / 2 ? centre : centre - 1;
            int base = z == 0 ? 0 : z == 1 ? -1 : -2;
            int left = z == d / 2 ? x - 1 : x, right = x + 2;
            line(left, base, z, right, base, z, Blocks.planks, style.wood);
            line(left, base + 1, z, right, 1, z, Blocks.air, 0);
            line(left - 1, base + 1, z, left - 1, 0, z, MilitaryMaterials.REVETMENT, 0);
            line(right + 1, base + 1, z, right + 1, 0, z, Blocks.cobblestone, 0);
            if (z > 2 && z < d && z % 3 != 0) put(right + 1, 1, z, MilitaryMaterials.SANDBAGS, 0);
        }
        if (family == Family.COVERED_TRENCH) {
            line(1, -2, d - 2, centre - 2, -2, d, Blocks.planks, style.wood);
            line(1, -1, d - 2, centre - 2, 0, d, Blocks.air, 0);
            line(1, 1, d - 3, centre + 1, 1, d, Blocks.log, 0);
            put(1, -2, d - 1, Blocks.glowstone, 0);
        }
    }

    private void bunker() {
        line(0, 0, 0, w, 0, d, Blocks.stonebrick, 0);
        line(0, 1, 2, 0, 3, d, Blocks.stonebrick, 0);
        line(w, 1, 2, w, 3, d, Blocks.stonebrick, 0);
        line(0, 1, d, w, 3, d, Blocks.stonebrick, 0);
        line(0, 1, 2, w, 3, 2, Blocks.stonebrick, 0);
        line(w / 2, 1, 2, w / 2 + 1, 2, 2, Blocks.air, 0);
        for (int x : new int[]{1, w - 2}) line(x, 2, 2, x + 1, 2, 2, Blocks.air, 0);
        line(0, 4, 2, w, 4, d, Blocks.stonebrick, 0);
        line(1, 5, 3, w - 1, 5, d - 1, Blocks.grass, 0);
        put(w / 2, 3, d / 2, Blocks.glowstone, 0);
    }

    private void fieldPosition() {
        line(0, 0, 0, w, 0, d, Blocks.gravel, 0);
        for (int x : new int[]{0, w}) {
            line(x, 1, 2, x, 1, d, Blocks.cobblestone_wall, 0);
            if (family == Family.CHECKPOINT) line(x, 1, 1, x, 3, 1, Blocks.stonebrick, 0);
        }
        if (family == Family.CHECKPOINT) {
            line(0, 4, 1, w, 4, 1, style.frame, style.frameMeta);
            put(w / 2, 4, 1, Blocks.glowstone, 0);
        } else for (int x = 2; x < w; x += 2) {
            put(x, 1, d - 2, Blocks.fence, 0);
            put(x, 2, d - 2, Blocks.hay_block, 0);
        }
    }

    private void agriculture() {
        if (family == Family.SILO) {
            for (int x = 0; x <= w; x++) for (int z = 0; z <= d; z++) {
                double dist = Math.hypot(x - w / 2.0, z - d / 2.0);
                if (dist > w / 2.0 + .25) continue;
                if (dist > w / 2.0 - .85) line(x, 1, z, x, 7, z, Blocks.hardened_clay, 0);
                put(x, 8, z, style.frame, style.frameMeta);
            }
            put(w / 2, 1, 0, Blocks.air, 0);
            put(w / 2, 2, 0, Blocks.air, 0);
            return;
        }
        for (int z = 2; z < d; z++) for (int x = 1; x < w; x++) {
            if (x == w / 2) put(x, 0, z, Blocks.water, 0);
            else {
                put(x, 0, z, Blocks.farmland, 7);
                put(x, 1, z, plot.variant % 2 == 0 ? Blocks.wheat : Blocks.carrots, 4 + (x + z) % 4);
            }
        }
        if (family == Family.GREENHOUSE) {
            for (int x = 0; x <= w; x++) {
                int y = 3 + Math.min(2, Math.min(x, w - x));
                line(x, y, 0, x, y, d, Blocks.glass, 0);
                line(x, 1, d, x, y, d, Blocks.glass, 0);
            }
            for (int x : new int[]{0, w}) line(x, 1, 0, x, 2, d, Blocks.glass, 0);
        }
    }

    private void deck() {
        line(0, 0, 0, w, 0, d, Blocks.planks, style.wood);
        for (int x : new int[]{0, w}) for (int z = 1; z < d; z += 3) put(x, 1, z, Blocks.log, 0);
        if (family == Family.BOATHOUSE) {
            for (int x : new int[]{0, w}) line(x, 1, 3, x, 3, d, style.wall, style.wallMeta);
            line(0, 4, 3, w, 4, d, style.frame, style.frameMeta);
        }
        for (int z = 4; z < d; z++) {
            put(1, 0, z, Blocks.wooden_slab, style.wood | 8);
            if (family == Family.NAVAL_DOCK) put(w - 1, 0, z, Blocks.wooden_slab, style.wood | 8);
        }
    }

    private void industrial() {
        line(0, 0, 0, w, 0, d, Blocks.stone, 0);
        for (int x : new int[]{0, w}) {
            line(x, 1, 0, x, 4, d, style.wall, style.wallMeta);
            for (int z = 2; z < d; z += 2) put(x, 3, z, Blocks.glass_pane, 0);
        }
        for (int z = 0; z <= d; z++) line(0, 5 + (family == Family.FACTORY ? z % 3 : 0), z,
                w, 5 + (family == Family.FACTORY ? z % 3 : 0), z, z % 3 == 1 ? Blocks.glass : style.frame, 0);
        line(0, 1, d, w, 4, d, style.wall, style.wallMeta);
        line(0, 3, 0, w, 4, 0, style.frame, style.frameMeta);
        for (int z = 3; z < d; z += 2) line(w - 2, 1, z, w - 1, 1 + (z & 1), z, style.frame, style.frameMeta);
        if (family == Family.FACTORY) line(w - 2, 4, d - 2, w - 1, 9, d - 1, Blocks.brick_block, 0);
        put(1, 1, d - 1, Blocks.furnace, 0);
        if (family == Family.WORKSHOP) {
            counter(1, 1, d - 2, 1);
            put(1, 1, d - 3, Blocks.anvil, 0);
            put(1, 1, d - 4, Blocks.crafting_table, 0);
        }
        put(w / 2, 4, d / 2, Blocks.glowstone, 0);
    }

    private void door(int base) {
        for (int y = base + 1; y <= base + 2; y++) for (int x = w / 2; x <= w / 2 + 1; x++) put(x, y, 0, Blocks.air, 0);
    }

    private void line(int x1, int y1, int z1, int x2, int y2, int z2, Block block, int meta) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) for (int y = y1; y <= y2; y++) put(x, y, z, block, meta);
    }

    private int stairMeta(int direction) {
        int x = direction == 0 ? 1 : direction == 1 ? -1 : 0;
        int z = direction == 2 ? 1 : direction == 3 ? -1 : 0;
        int rx = MilitarySiteLayout.rotateX(x, z, plot.rotation), rz = MilitarySiteLayout.rotateZ(x, z, plot.rotation);
        return rx > 0 ? 0 : rx < 0 ? 1 : rz > 0 ? 2 : 3;
    }

    private void put(int x, int y, int z, Block block, int meta) {
        int[] pos = plot.point(x, y, z);
        world.setBlock(pos[0], pos[1], pos[2], block, meta, 2);
    }
}
