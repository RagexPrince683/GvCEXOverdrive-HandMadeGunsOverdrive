package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import static hmggvcmob.military.DistrictPlan.Box;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementDevelopment.Grammar;

/** Reconstructs a version-six parcel from the surveyed envelope and saved design seed. */
final class ParcelArchitecture implements ParcelDesign {
    private enum Roof { TERRACE, GABLE, HIP, MANSARD, VERANDA, TILE_HALL, MONITOR, SAWTOOTH, BARREL, BASTION }
    private enum Use { HOUSE, SHOP, OFFICE, PUBLIC, CARE, BUNK, WORK, STORES }

    private final Family family;
    private final Grammar grammar;
    private final BuildingProgram.Fabric fabric;
    private final int w, d, mid, turn, variant, floors, stride, detail, furniture, raised, porch;
    private final int frontLeft, frontRight, roofSeed, stairX;
    private final boolean joined, bay, aircraft, tent, abandoned;
    private final Use use;
    private final UrbanForm urban;
    private final Roof roof;
    private final Block masonry, frame, glass, floor, stairs;
    private final int masonryMeta, frameMeta, floorMeta;

    ParcelArchitecture(Family family, int width, int depth, int turn, int variant, boolean joined, Grammar grammar,
                       int detail, int furniture, boolean uab, boolean abandoned, UrbanForm urban, BuildingProgram.Fabric fabric) {
        this.family = family;
        this.grammar = grammar;
        this.fabric = fabric;
        w = width;
        d = depth;
        mid = w / 2;
        this.turn = turn;
        this.variant = variant;
        this.joined = joined;
        this.detail = detail;
        this.furniture = furniture;
        this.abandoned = abandoned;
        this.urban = urban;
        roofSeed = Math.floorMod(variant, 3);
        aircraft = family == HANGAR || family == HARDENED_SHELTER;
        bay = aircraft || family.parking() || family == FACTORY || family == WAREHOUSE || family == WORKSHOP
                || family == BARN || family == BOATHOUSE || family == FIRE_STATION;
        tent = family.name().endsWith("_TENT");
        use = use(family);
        stride = aircraft ? 10 : bay ? 7 : urban != null && d >= 11 && (urban.program == UrbanForm.Program.CIVIC
                || urban.program == UrbanForm.Program.OFFICE || urban.program == UrbanForm.Program.TERMINAL
                || urban.program == UrbanForm.Program.HOTEL) ? 5 : 4;
        floors = floorCount();
        raised = !joined && use == Use.HOUSE && (grammar == Grammar.GALLERY || grammar == Grammar.SHADE
                || grammar == Grammar.MAHARLIKA) && w >= 9 && d >= 10 ? 1 : 0;
        porch = bay || tent || w < 8 || d < 10 ? 0 : urban != null && urban.canopy > 0 ? urban.canopy
                : raised > 0 || grammar == Grammar.BASTION || grammar == Grammar.AZHAR
                || grammar == Grammar.GALLERY || grammar == Grammar.LIANSHENG ? 2 : grammar == Grammar.FRAME
                || grammar == Grammar.QADIR || grammar == Grammar.SHADE ? 1 : 0;
        int opening = aircraft ? Math.min(22, w - 4) : bay ? Math.max(4, w / 2)
                : urban != null && urban.program != UrbanForm.Program.SERVICE ? Math.min(w - 2, urban.vestibule) : w >= 9 ? 3 : 2;
        frontLeft = (w - opening + 1) / 2;
        frontRight = frontLeft + opening - 1;
        stairX = mid - 2;
        roof = roof();

        Block concrete = uab ? ArchitectureMaterials.uabConcrete() : null;
        switch (grammar) {
            case BRICK:
                masonry = Blocks.brick_block; masonryMeta = 0; frame = Blocks.sandstone; frameMeta = 0; stairs = Blocks.stone_brick_stairs;
                break;
            case BOARD:
                masonry = concrete == null ? ArchitectureMaterials.PLASTER : concrete; masonryMeta = concrete == null ? 3 : 8;
                frame = Blocks.brick_block; frameMeta = 0; stairs = Blocks.stone_brick_stairs;
                break;
            case TIMBER:
                masonry = use == Use.HOUSE ? Blocks.planks : ArchitectureMaterials.PLASTER; masonryMeta = use == Use.HOUSE ? 1 : 0;
                frame = Blocks.log; frameMeta = 1; stairs = Blocks.spruce_stairs;
                break;
            case IMPERIAL: case LIANSHENG:
                masonry = grammar == Grammar.LIANSHENG && use == Use.PUBLIC && roofSeed != 0 ? Blocks.stonebrick
                        : ArchitectureMaterials.PLASTER;
                masonryMeta = 0;
                frame = masonry == Blocks.stonebrick ? Blocks.quartz_block : Blocks.stained_hardened_clay;
                frameMeta = masonry == Blocks.stonebrick ? 0 : 14; stairs = Blocks.stone_brick_stairs;
                break;
            case AZHAR: case QADIR:
                masonry = grammar == Grammar.AZHAR ? Blocks.sandstone : Blocks.stained_hardened_clay;
                masonryMeta = grammar == Grammar.AZHAR ? 2 : 1;
                frame = grammar == Grammar.AZHAR ? ArchitectureMaterials.PLASTER : Blocks.sandstone;
                frameMeta = grammar == Grammar.AZHAR ? 2 : 0; stairs = Blocks.sandstone_stairs;
                break;
            case GALLERY: case MAHARLIKA: case SHADE:
                masonry = raised != 0 ? Blocks.planks : ArchitectureMaterials.PLASTER;
                masonryMeta = raised == 0 ? 0 : grammar == Grammar.SHADE ? 0 : 3;
                frame = raised == 0 ? Blocks.brick_block : Blocks.log;
                frameMeta = raised == 0 ? 0 : grammar == Grammar.SHADE ? 0 : 3; stairs = Blocks.oak_stairs;
                break;
            case FRAME:
                masonry = concrete != null ? concrete : MilitaryMaterials.CONCRETE; masonryMeta = 0;
                frame = MilitaryMaterials.STEEL_PLATE; frameMeta = 0; stairs = Blocks.stone_brick_stairs;
                break;
            case BASTION:
                masonry = Blocks.nether_brick; masonryMeta = 0; frame = Blocks.obsidian; frameMeta = 0; stairs = Blocks.nether_brick_stairs;
                break;
            default:
                masonry = Blocks.stonebrick; masonryMeta = 0; frame = Blocks.log; frameMeta = 0; stairs = Blocks.oak_stairs;
                break;
        }
        floor = raised > 0 || use == Use.HOUSE && grammar != Grammar.AZHAR && grammar != Grammar.QADIR
                ? Blocks.planks : ArchitectureMaterials.TILE;
        floorMeta = floor == Blocks.planks ? (grammar == Grammar.TIMBER ? 1 : 0) : (grammar == Grammar.BASTION ? 1 : 0);
        glass = grammar == Grammar.BASTION ? Blocks.iron_bars : bay || grammar == Grammar.FRAME ? Blocks.glass : Blocks.glass_pane;
    }

    private static Use use(Family family) {
        switch (family) {
            case HOUSE: case COTTAGE: case TOWNHOUSE: case FARMHOUSE: case APARTMENTS: case TOWER_BLOCK:
            case MIXED_USE: case INN: case COASTAL_HOTEL: return Use.HOUSE;
            case CAFE: case MARKET: case STORE: case WATERFRONT_MARKET: case MESS: return Use.SHOP;
            case OFFICE: case OFFICE_TOWER: case TERMINAL: case HEADQUARTERS: case QUARTERMASTER: case CONTROL_TOWER: case COMMAND_TENT:
            case SIGNAL_STATION: case OFFICE_OF_RECRUITMENT: case SECURITY_OFFICE: return Use.OFFICE;
            case TOWN_HALL: case SCHOOL: case LIBRARY: case COMMUNITY_HALL: return Use.PUBLIC;
            case CLINIC: case HOSPITAL: case MEDICAL_TENT: return Use.CARE;
            case BARRACKS: case FIELD_BARRACKS: case PERSONNEL_TENT: return Use.BUNK;
            case ARMORY: case AMMUNITION_BUNKER: case BUNKER: case WAREHOUSE: case SUPPLY_TENT: return Use.STORES;
            default: return Use.WORK;
        }
    }

    private int floorCount() {
        if (w >= 7 && d >= 8 && (family == CONTROL_TOWER || family == SIGNAL_STATION || family == GUARD_TOWER)) return 3;
        if (bay || tent || family == FARMHOUSE || family == COTTAGE || w < 8 || d < 10) return 1;
        if (urban != null && urban.floors > 0) return urban.floors;
        if (family == TOWER_BLOCK || family == APARTMENTS || family == OFFICE || family == COASTAL_HOTEL || family == MIXED_USE)
            return Math.min(family == TOWER_BLOCK ? 6 : 4, 2 + w / 12 + (variant & 1));
        return family.floors > 1 || grammar == Grammar.BASTION && family == HEADQUARTERS ? 2 : 1;
    }

    private Roof roof() {
        if (aircraft) return Roof.BARREL;
        if (tent || family == GREENHOUSE) return Roof.GABLE;
        if (grammar == Grammar.BASTION) return bay ? Roof.MONITOR : Roof.BASTION;
        if (bay) return grammar == Grammar.FRAME ? Roof.SAWTOOTH
                : grammar == Grammar.TIMBER || grammar == Grammar.SHADE ? Roof.VERANDA : Roof.MONITOR;
        if (urban != null && (urban.style == UrbanForm.Style.MODERN || family == TERMINAL)) return Roof.TERRACE;
        switch (grammar) {
            case AZHAR: return Roof.TERRACE;
            case QADIR: return use == Use.PUBLIC || roofSeed == 2 ? Roof.TILE_HALL : Roof.TERRACE;
            case SHADE: return roofSeed == 2 && raised == 0 ? Roof.TERRACE : Roof.VERANDA;
            case TIMBER: return roofSeed == 0 && !joined ? Roof.HIP : Roof.GABLE;
            case BRICK: return floors >= 3 ? Roof.MANSARD : Roof.GABLE;
            case LIANSHENG: return use == Use.PUBLIC && roofSeed != 0 ? Roof.TERRACE : Roof.TILE_HALL;
            case IMPERIAL: return Roof.TILE_HALL;
            case GALLERY: case MAHARLIKA: return raised > 0 || floors < 3 ? Roof.HIP : Roof.TERRACE;
            case BOARD: return raised == 0 && (use != Use.HOUSE || floors > 2) ? Roof.TERRACE : Roof.GABLE;
            case FRAME: return Roof.TERRACE;
            default: return roofSeed == 0 ? Roof.VERANDA : Roof.GABLE;
        }
    }

    private boolean mass(int x, int z, int level) {
        if (x < 0 || x >= w || z < porch || z >= d) return false;
        if (tent || aircraft || joined || w < 11 || d < 13) return true;
        int wing = Math.max(3, w / 4);
        int rear = Math.max(9, d * 2 / 3);
        if (urban != null && urban.program != UrbanForm.Program.SERVICE) {
            int core = Math.max(porch + stride + 3, rear);
            switch (urban.mass) {
                case SLAB: return z < d - 2 || x > 0 && x < w - 1;
                case COURTYARD: return z < core || x < wing || x >= w - wing;
                case REAR_WING: return z < core || x >= wing - (urban.seed & 1) && x <= w - wing;
                case SIDE_WING:
                    return z < core || ((urban.seed & 1) == 0 ? x < w - wing : x >= wing)
                            && (level == 0 || urban.program == UrbanForm.Program.HOME);
                case PODIUM:
                    return level == 0 || x >= (level >= 6 ? 2 : 1) && x < w - (level >= 6 ? 2 : 1)
                            && (level < 6 || z > porch) && z < d - 2;
                case PAVILIONS: return z < core || Math.abs(x - mid) <= wing || (level == 0 && x > 0 && x < w - 1);
                default: return true;
            }
        }
        switch (grammar) {
            case AZHAR: case IMPERIAL: case LIANSHENG:
                // Unequal wings around a rear court. Only the street hall stacks above it.
                if (z >= rear) return x < wing + roofSeed % 2 || x >= w - wing + 1 && use != Use.WORK;
                return level == 0 || z < rear - 1 || x >= 1 && x < w - 1;
            case QADIR:
                if (level > 0 && (z == porch || x == 0 || x == w - 1)) return false;
                return z < rear || Math.abs(x - mid) <= wing || x < wing && level == 0 && roofSeed == 1;
            case BASTION:
                if (level > 0 && (x == 0 || x == w - 1 || z == d - 1)) return false;
                return z < rear || x < wing || x >= w - wing || z < d - 2;
            case BOARD:
                return z < rear || x >= 2 + roofSeed && x < w - 2;
            case TIMBER: case GALLERY: case MAHARLIKA: case REGIONAL: case SHADE:
                return z < rear || (variant & 1) == 0 && x < w - wing || (variant & 1) != 0 && x >= wing;
            case BRICK:
                return z < rear || x >= wing && x < w - 1;
            case FRAME:
                return z < rear || x >= wing && (bay || level == 0);
            default: return true;
        }
    }

    private boolean outside(int x, int z, int level) {
        return !mass(x, z, level) || !mass(x - 1, z, level) || !mass(x + 1, z, level)
                || !mass(x, z - 1, level) || !mass(x, z + 1, level);
    }

    private boolean shaft(int x, int z) {
        return floors > 1 && x == stairX && z >= porch + 2 && z < porch + 2 + (urban == null ? 4 : stride);
    }

    @Override public int height() { return raised + floors * stride + 9; }
    @Override public int housing() {
        return grammar == Grammar.BASTION || grammar == Grammar.FRAME || !family.residential()
                ? 0 : floors * (family == APARTMENTS || family == TOWER_BLOCK ? 3 : 1);
    }

    @Override public void build(Box clip, boolean objective) {
        if (family == TRENCH || family == COVERED_TRENCH) {
            trench(clip, objective);
            return;
        }
        for (int z = Math.max(0, clip.z); z < Math.min(d, clip.endZ()); z++) {
            for (int x = Math.max(0, clip.x); x < Math.min(w, clip.endX()); x++) {
                if (z < porch) forecourt(x, z);
                else if (mass(x, z, 0)) column(x, z);
            }
        }
        for (int level = 0; level < floors; level++) {
            int y = raised + level * stride;
            if (level < floors - 1) {
                for (int step = 0; step < (urban == null ? 4 : stride); step++) {
                    int z = porch + 2 + step;
                    if (clip.contains(stairX, z)) put(stairX, y + step + 1, z, stairs, stairMeta(2));
                }
            }
            if (furniture > 0) rooms(level, y + 1, clip);
        }
        MilitaryLoot.Role loot = loot(objective);
        if (loot != null && clip.contains(w - 2, porch + 1) && !outside(w - 2, porch + 1, 0) && !aircraft)
            fabric.stock(w - 2, raised + 1, porch + 1, loot);
    }

    private void forecourt(int x, int z) {
        boolean entry = x >= frontLeft && x <= frontRight;
        fabric.foundation(x, z, height(), frame, frameMeta);
        if (raised > 0) {
            if (entry && z == 0) put(x, 1, z, stairs, stairMeta(2));
            if (z > 0) put(x, raised, z, floor, floorMeta);
        }
        if (!entry && z == 0 && (x < 2 || x > w - 3 || x % 4 == 0))
            for (int y = 1; y < raised + stride; y++) put(x, y, z, frame, frameMeta);
        if (urban != null) {
            boolean cover = urban.program == UrbanForm.Program.HOME || urban.program == UrbanForm.Program.HOTEL
                    || urban.program == UrbanForm.Program.CIVIC || urban.program == UrbanForm.Program.TERMINAL
                    || x >= frontLeft - 2 && x <= frontRight + 2;
            if (cover && urban.canopy > 0) put(x, raised + stride - 1, z, frame, frameMeta);
        } else if (porch > 1 || grammar == Grammar.FRAME) put(x, raised + stride, z,
                    grammar == Grammar.BASTION ? masonry : ArchitectureMaterials.ROOF, 0);
    }

    private void column(int x, int z) {
        fabric.foundation(x, z, height(), grammar == Grammar.BASTION ? masonry : Blocks.stonebrick, 0);
        if (raised > 0 && (outside(x, z, 0) && (x % 4 == 0 || z % 4 == 0)))
            put(x, 0, z, frame, frameMeta);
        for (int n = 0; n < floors && mass(x, z, n); n++) {
            int y = raised + n * stride;
            if (n == 0 || !shaft(x, z)) put(x, y, z, floor, floorMeta);
            boolean edge = outside(x, z, n);
            if (urban != null && balcony(x, z, n)) {
                put(x, y + 1, z, Blocks.iron_bars, 0);
            } else if (edge || urban != null && balcony(x, z - 1, n)) {
                if (urban != null && urban.program != UrbanForm.Program.SERVICE) urbanWall(x, z, n, y);
                else wall(x, z, n, y);
            }
            else if (partition(x, z, n)) {
                for (int rise = 1; rise < stride; rise++) put(x, y + rise, z, interiorWall(), 0);
            }
            if (n + 1 == floors || !mass(x, z, n + 1)) cap(x, z, y + stride, edge, n);
            if (!edge && x == mid && z > porch && z % 5 == 2 && furnishingEnabled())
                put(x, y + stride - 1, z, Blocks.glowstone, 0);
        }
    }

    private boolean furnishingEnabled() { return furniture > 0 && !aircraft; }

    private Block interiorWall() {
        return use == Use.HOUSE && floor == Blocks.planks ? Blocks.planks : masonry == Blocks.nether_brick ? masonry : ArchitectureMaterials.PLASTER;
    }

    private boolean partition(int x, int z, int level) {
        if (d < 10 || w < 10 || bay || tent || grammar == Grammar.AZHAR && level == 0) return false;
        if (urban != null && urban.program != UrbanForm.Program.SERVICE) {
            if (z < porch + stride + 3 || outside(x, z, level)) return false;
            int lateral = Math.abs(x - mid);
            int span = urban.program == UrbanForm.Program.HOTEL || urban.program == UrbanForm.Program.FLATS ? 5
                    : urban.program == UrbanForm.Program.OFFICE ? 7 : 6;
            int room = (z - porch - stride - 3) % span;
            if (urban.program == UrbanForm.Program.SHOP && level == 0) return z == d - 4 && lateral >= 2;
            if (lateral < 3 || urban.program == UrbanForm.Program.TERMINAL) return false;
            return room == 0 || lateral == 3 && w >= 13 && room > 2
                    && (urban.program == UrbanForm.Program.HOTEL || urban.program == UrbanForm.Program.FLATS);
        }
        if (z < porch + 3 || Math.abs(x - mid) <= 2 || outside(x, z, level)) return false;
        int span = grammar == Grammar.BOARD || use == Use.PUBLIC ? 6 : 5;
        // Side rooms open onto a continuous spine. The inside end of every crosswall
        // stays open and can be reached from the stair landing or front hall.
        return (z - porch - 2 + (roofSeed == 1 ? 1 : 0)) % span == 0;
    }

    private boolean balcony(int x, int z, int n) {
        return urban.balcony > 0 && n > 0 && z == porch && x >= 2 && x < w - 2
                && Math.abs(x - mid) > 1 && mass(x, z, n) && (n % 2 == 1 || urban.standard)
                && Math.floorMod(x + urban.seed % 3, urban.bay) < urban.balcony;
    }

    private void urbanWall(int x, int z, int n, int base) {
        boolean frontage = z == porch || balcony(x, z - 1, n);
        boolean party = joined && (x == 0 || x == w - 1) && !frontage;
        int axis = frontage || !mass(x, z + 1, n) ? x : z;
        int local = Math.floorMod(axis + (urban.standard ? 0 : urban.seed % 3), urban.bay);
        boolean pier = local == 0 || x == 0 && frontage || x == w - 1 && frontage;
        boolean entrance = n == 0 && frontage && x >= frontLeft && x <= frontRight;
        boolean loading = n == 0 && frontage && bay && (entrance || urban.program == UrbanForm.Program.WORKS
                && w >= 18 && (x == 2 || x == 3 || x == w - 4 || x == w - 3));
        boolean rearDoor = n == 0 && !mass(x, z + 1, n) && mass(x, z - 1, n) && Math.abs(x - mid) <= 1
                && (urban.program == UrbanForm.Program.SHOP || urban.program == UrbanForm.Program.CIVIC || bay);
        int head = loading ? stride - 1 : entrance || rearDoor ? Math.min(stride - 1, urban.vestibule >= 3 ? 3 : 2) : 0;
        boolean display = frontage && n == 0 && urban.program == UrbanForm.Program.SHOP;
        int sill = n > 0 && urban.program == UrbanForm.Program.SHOP ? 2 : urban.sill;
        int windowCells = display || urban.program == UrbanForm.Program.OFFICE || urban.program == UrbanForm.Program.TERMINAL
                ? urban.bay - 1 : urban.program == UrbanForm.Program.STORAGE ? 1 : urban.bay - 2;
        for (int y = head + 1; y < stride; y++) {
            boolean window = !party && !pier && local <= windowCells && y >= sill && y < sill + urban.windowHeight;
            if (abandoned && window && Math.floorMod(x * 31 + z * 13 + variant, 5) < 2) continue;
            boolean band = detail > 0 && (pier || y == stride - 1 && (display || urban.style == UrbanForm.Style.INSTITUTIONAL)
                    || y == 1 && urban.style == UrbanForm.Style.HISTORIC);
            if (window) put(x, base + y, z, urban.style == UrbanForm.Style.MODERN ? Blocks.glass : glass, 0);
            else if (band) put(x, base + y, z, frame, frameMeta);
            else put(x, base + y, z, masonry, masonryMeta);
        }
        if (detail > 0 && display && (x == mid - 2 || x == mid + 2) && stride >= 4)
            put(x, base + stride - 1, z, ArchitectureMaterials.CANVAS, grammar == Grammar.LIANSHENG ? 1 : 0);
    }

    private void wall(int x, int z, int level, int base) {
        int axis = z == porch || !mass(x, z - 1, level) || !mass(x, z + 1, level) ? x : z;
        int rhythm = grammar == Grammar.BASTION || grammar == Grammar.FRAME || grammar == Grammar.BOARD ? 5
                : grammar == Grammar.QADIR || grammar == Grammar.LIANSHENG ? 3 : 4;
        boolean pier = axis % rhythm == 0 || x == 0 && z == porch || x == w - 1 && z == d - 1;
        boolean front = z == porch && x >= frontLeft && x <= frontRight;
        boolean rear = (bay || grammar == Grammar.AZHAR || grammar == Grammar.LIANSHENG) && z > porch + 6
                && !mass(x, z + 1, level) && Math.abs(x - mid) <= 1;
        int opening = level == 0 && (front || rear) ? aircraft && front ? 9 : bay && front ? stride - 1 : 2 : 0;
        boolean party = joined && (x == 0 || x == w - 1) && z > porch && z < d - 1;
        boolean retail = (use == Use.SHOP || family == MIXED_USE) && level == 0 && z == porch;
        boolean slit = grammar == Grammar.BASTION || grammar == Grammar.AZHAR && z == porch;
        for (int y = opening + 1; y < stride; y++) {
            boolean window = family == GREENHOUSE || !party && !pier && !partition(Math.max(1, Math.min(w - 2, x)),
                    Math.max(porch + 1, Math.min(d - 2, z)), level)
                    && (slit ? y == 2 && axis % rhythm == 2 : y == 2 || retail && y == 1 || bay && y == 4);
            if (abandoned && window && Math.floorMod(x * 31 + z * 13 + variant, 5) < 2) continue;
            boolean band = y == stride - 1 && detail > 0 && (pier || grammar != Grammar.REGIONAL);
            boolean buttress = pier && grammar == Grammar.BASTION && y <= 2;
            if (tent) put(x, base + y, z, ArchitectureMaterials.CANVAS, family == MEDICAL_TENT ? 0 : 1);
            else if (window) put(x, base + y, z, glass, 0);
            else if (band || buttress || pier && detail > 0 && grammar != Grammar.BRICK) put(x, base + y, z, frame, frameMeta);
            else put(x, base + y, z, masonry, masonryMeta);
        }
    }

    private void cap(int x, int z, int y, boolean edge, int level) {
        int across = Math.min(x, w - 1 - x);
        int length = Math.min(z - porch, d - 1 - z);
        int rise = 0;
        boolean pitch = false, northSouth = false;
        if (level + 1 == floors) {
            switch (roof) {
                case GABLE: rise = Math.min(6, across); pitch = across < 6; break;
                case HIP:
                    rise = Math.min(5, Math.min(across, length)); northSouth = length < across; pitch = rise < 5; break;
                case MANSARD: rise = Math.min(5, across * 2); break;
                case VERANDA: rise = Math.min(4, Math.max(0, z - porch) / 3); northSouth = true; break;
                case TILE_HALL:
                    rise = Math.min(5, Math.min(across, length + 2));
                    if (rise >= 3 && use == Use.PUBLIC) rise += 1;
                    northSouth = length + 2 < across; pitch = rise < 5; break;
                case SAWTOOTH: rise = x % (5 + roofSeed) / 2; break;
                case MONITOR: rise = across >= w / 3 ? 3 : across > 1 ? 1 : 0; break;
                case BARREL: rise = Math.min(5, across / 2 + Math.min(2, across)); break;
                default: break;
            }
        }
        Block cover = family == GREENHOUSE ? Blocks.glass : tent ? ArchitectureMaterials.CANVAS
                : grammar == Grammar.BASTION ? Blocks.nether_brick
                : grammar == Grammar.FRAME ? frame : ArchitectureMaterials.ROOF;
        int meta = cover == ArchitectureMaterials.ROOF && grammar == Grammar.BRICK ? 1 : 0;
        if (!abandoned || edge || Math.floorMod(variant + x * 3 + z * 5, 29) > 1) {
            for (int lift = 0; lift < rise; lift++) {
                if (lift == 0 || edge || roof == Roof.MANSARD) put(x, y + lift, z, edge ? masonry : cover, edge ? masonryMeta : meta);
            }
            int facing = northSouth ? (z < (d + porch) / 2 ? 2 : 0) : x < mid ? 1 : 3;
            if (pitch && family != GREENHOUSE && !tent)
                put(x, y + rise, z, ArchitectureMaterials.ROOF_STAIRS, stairMeta(facing));
            else put(x, y + rise, z, cover, meta);
        }
        if (edge && detail > 0 && (roof == Roof.TERRACE || roof == Roof.BASTION)) {
            put(x, y + 1, z, frame, frameMeta);
            if (roof == Roof.BASTION && (x + z) % 4 < 2) put(x, y + 2, z, masonry, masonryMeta);
        }
        if (roof == Roof.BASTION && level + 1 == floors && (x < 2 || x > w - 3) && z < porch + 3)
            put(x, y + 2, z, frame, frameMeta);
        if (urban != null && detail > 0 && level + 1 == floors && roof == Roof.TERRACE
                && urban.style == UrbanForm.Style.MODERN && x >= mid - 1 && x <= mid + 1 && z >= d / 2 - 1 && z <= d / 2 + 1) {
            put(x, y + 1, z, MilitaryMaterials.STEEL_PLATE, 0);
            if (x == mid && z == d / 2) put(x, y + 2, z, Blocks.iron_bars, 0);
        }
    }

    private void rooms(int level, int y, Box clip) {
        for (int z = porch + 2; z < d - 2; z++) {
            for (int x = 1; x < w - 1; x++) {
                if (!clip.contains(x, z) || outside(x, z, level) || partition(x, z, level)
                        || Math.abs(x - mid) <= 2 || aircraft && x >= frontLeft - 1 && x <= frontRight + 1) continue;
                int inward = x < mid ? 1 : -1;
                // Furniture follows the wall and has a clear interaction cell facing the spine.
                if (!outside(x - inward, z, level) || outside(x + inward, z, level)
                        || partition(x + inward, z, level) || shaft(x + inward, z)) continue;
                int slot = Math.floorMod(z - porch - 2, 5);
                if (slot >= furniture + 1) continue;
                int facing = inward > 0 ? 1 : 3;
                boolean bedroom = use == Use.HOUSE && (level > 0 || x > mid) && family != MIXED_USE;
                if (bedroom && slot < 2 && canSetBed(x, z - slot, inward, level)) {
                    int bedMeta = turn & 3;
                    put(x, y, z, Blocks.bed, slot == 0 ? bedMeta : bedMeta | 8);
                    continue;
                }
                if (urban != null && urban.program == UrbanForm.Program.HOTEL && level == 0)
                    fixture(x, y, z, ArchitectureMaterials.CIVIC, z < d / 2 ? 0 : 1, facing);
                else if (urban != null && urban.program == UrbanForm.Program.OFFICE && level > 0 && slot > 0)
                    fixture(x, y, z, ArchitectureMaterials.HOME, 0, facing);
                else if (urban != null && urban.program == UrbanForm.Program.STORAGE)
                    fixture(x, y, z, ArchitectureMaterials.WORKS, slot == 0 ? 1 : 3, facing);
                else if (urban != null && urban.program == UrbanForm.Program.WORKS)
                    fixture(x, y, z, ArchitectureMaterials.MACHINE, slot, facing);
                else if (family == MIXED_USE && level == 0) fixture(x, y, z, ArchitectureMaterials.CIVIC, slot == 0 ? 0 : 1, facing);
                else furnish(x, y, z, level, slot, facing);
            }
        }
    }

    private boolean canSetBed(int x, int z, int inward, int level) {
        return furniture > 1 && z + 1 < d - 2 && !outside(x, z, level) && !outside(x, z + 1, level)
                && outside(x - inward, z, level) && outside(x - inward, z + 1, level)
                && !outside(x + inward, z, level) && !outside(x + inward, z + 1, level)
                && !partition(x, z, level) && !partition(x, z + 1, level)
                && !partition(x + inward, z, level) && !partition(x + inward, z + 1, level);
    }

    private void furnish(int x, int y, int z, int level, int slot, int facing) {
        switch (use) {
            case HOUSE:
                if (level > 0 || x > mid) {
                    fixture(x, y, z, slot == 0 ? ArchitectureMaterials.SERVICE : ArchitectureMaterials.HOME,
                            slot == 0 ? 0 : 2, facing);
                } else if (grammar == Grammar.GALLERY || grammar == Grammar.AZHAR || grammar == Grammar.MAHARLIKA) {
                    fixture(x, y, z, ArchitectureMaterials.HOME, slot == 0 ? 1 : 0, facing);
                } else fixture(x, y, z, ArchitectureMaterials.HOUSEHOLD, slot % 3, facing);
                break;
            case SHOP: fixture(x, y, z, slot == 0 ? ArchitectureMaterials.CIVIC : ArchitectureMaterials.HOME,
                    slot == 0 ? 1 : 0, facing); break;
            case CARE: fixture(x, y, z, ArchitectureMaterials.SERVICE, slot == 0 ? 1 : 2, facing); break;
            case BUNK: fixture(x, y, z, slot == 1 ? MilitaryMaterials.LOCKER : ArchitectureMaterials.SERVICE, 0, facing); break;
            case OFFICE: case PUBLIC:
                fixture(x, y, z, ArchitectureMaterials.CIVIC, slot == 0 ? 3 : slot == 1 ? 0 : 2, facing); break;
            default: fixture(x, y, z, ArchitectureMaterials.WORKS, slot == 0 ? 0 : slot + 1, facing); break;
        }
    }

    private MilitaryLoot.Role loot(boolean objective) {
        if (family == ARMORY || family == AMMUNITION_BUNKER) return MilitaryLoot.Role.ARMORY;
        if (family == SALVAGE || family == FACTORY || family == WAREHOUSE) return MilitaryLoot.Role.INDUSTRIAL;
        if (use == Use.BUNK) return MilitaryLoot.Role.BARRACKS;
        if (use == Use.HOUSE) return MilitaryLoot.Role.HOUSEHOLD;
        return objective || use == Use.STORES || family == QUARTERMASTER ? MilitaryLoot.Role.SUPPLY : null;
    }

    private void trench(Box clip, boolean objective) {
        for (int z = Math.max(0, clip.z); z < Math.min(d, clip.endZ()); z++) {
            int lane = mid + (z < d / 3 ? 0 : z < d * 2 / 3 ? 1 : -1);
            for (int x = Math.max(0, clip.x); x < Math.min(w, clip.endX()); x++) {
                int offset = Math.abs(x - lane);
                if (offset > 2) continue;
                fabric.foundation(x, z, 5, Blocks.dirt, 0);
                if (offset < 2) {
                    put(x, 0, z, z == 0 ? stairs : Blocks.air, z == 0 ? stairMeta(0) : 0);
                    put(x, -1, z, Blocks.planks, 0);
                    if (family == COVERED_TRENCH && z > 2 && z < d - 1) put(x, 2, z, masonry, masonryMeta);
                } else {
                    put(x, 0, z, frame, frameMeta);
                    if (Math.floorMod(x * 7 + z + variant, 6) != 0) put(x, 1, z, Blocks.cobblestone_wall, 0);
                }
            }
        }
        if (objective && clip.contains(mid - 2, d - 2)) fabric.stock(mid - 2, 0, d - 2, MilitaryLoot.Role.SUPPLY);
    }

    private void fixture(int x, int y, int z, Block block, int form, int facing) {
        put(x, y, z, block, ((facing + turn) & 3) | form << 2);
    }

    private int stairMeta(int direction) { return new int[]{3, 0, 2, 1}[(direction + turn) & 3]; }

    private void put(int x, int y, int z, Block block, int meta) { fabric.put(x, y, z, block, meta); }
}
