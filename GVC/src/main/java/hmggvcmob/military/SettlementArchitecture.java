package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import java.util.Arrays;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Placement;

/** Buildings use the reserved plot. Connected streets and settlement authority remain in the planner. */
final class SettlementArchitecture {
    private enum Use { HOME, INN, SHOP, OFFICE, SCHOOL, WARD, COMMAND, BARRACKS, MESS, STORES, LIBRARY, HALL }
    private enum Culture {
        MARITIME, INSURGENCY, FREE_COMPANY, CROSSROADS, DUNEWATCH, NORTHLINE, BOREAL, ORKHON, CINDER_RAIDERS, LOCAL;

        static Culture of(String id) {
            for (Culture value : values()) if (value.name().equalsIgnoreCase(id)) return value;
            return LOCAL;
        }
    }

    private final World world;
    private final Placement plot;
    private final Culture culture;
    private final ModularBuildings.Style style;
    private final int width, depth, center;
    private final boolean mirror;
    private final Block wall, trim;

    private SettlementArchitecture(World world, Placement plot, ModularBuildings.Style style, String homeland) {
        this.world = world;
        this.plot = plot;
        this.style = style;
        culture = Culture.of(homeland);
        width = plot.width - 1;
        depth = plot.depth - 1;
        center = plot.width / 2;
        mirror = (plot.variant & 1) != 0;
        wall = culture == Culture.FREE_COMPANY ? MilitaryMaterials.CONCRETE
                : culture == Culture.CROSSROADS || culture == Culture.NORTHLINE ? Blocks.planks
                : culture == Culture.ORKHON ? ArchitectureMaterials.PLASTER : style.wall;
        trim = culture == Culture.CINDER_RAIDERS ? Blocks.obsidian
                : culture == Culture.FREE_COMPANY ? MilitaryMaterials.CORRUGATED : style.frame;
    }

    static void build(World world, Placement plot, ModularBuildings.Style style, String homeland) {
        new SettlementArchitecture(world, plot, style, homeland).build();
    }

    private void build() {
        switch (plot.family) {
            case COTTAGE: case HOUSE: case TOWNHOUSE: case APARTMENTS: case TOWER_BLOCK: case FARMHOUSE: shell(Use.HOME); break;
            case MIXED_USE: shell(Use.HOME); break;
            case INN: case COASTAL_HOTEL: shell(Use.INN); break;
            case STORE: case CAFE: shell(Use.SHOP); break;
            case TOWN_HALL: case OFFICE: case OFFICE_OF_RECRUITMENT: shell(Use.OFFICE); break;
            case SCHOOL: shell(Use.SCHOOL); break;
            case LIBRARY: shell(Use.LIBRARY); break;
            case COMMUNITY_HALL: shell(Use.HALL); break;
            case SECURITY_OFFICE: shell(Use.COMMAND); break;
            case FIRE_STATION: fireStation(); break;
            case CLINIC: case HOSPITAL: shell(Use.WARD); break;
            case HEADQUARTERS: case GUARDHOUSE: shell(Use.COMMAND); break;
            case BARRACKS: case FIELD_BARRACKS: shell(Use.BARRACKS); break;
            case MESS: shell(Use.MESS); break;
            case QUARTERMASTER: case ARMORY: shell(Use.STORES); break;
            case GUARD_TOWER: case CONTROL_TOWER: case COASTAL_OBSERVATION: case SIGNAL_STATION: observation(); break;
            case SQUARE: case PARK: case MARKET: case WATERFRONT_MARKET: plaza(); break;
            case PERSONNEL_TENT: case COMMAND_TENT: case MEDICAL_TENT: case SUPPLY_TENT: camp(); break;
            case TAXIWAY: case HELIPAD: case RUNWAY: case DIRT_STRIP: airside(); break;
            case HANGAR: case HARDENED_SHELTER: case GARAGE: case MAINTENANCE_SHELTER: case MOTOR_POOL:
            case TRANSPORT_DEPOT: case FREIGHT_YARD: case WORKSHOP: case WAREHOUSE: case FACTORY:
            case FUEL_POINT: case SALVAGE: works(); break;
            case TRENCH: case COVERED_TRENCH: trench(); break;
            case BUNKER: case AMMUNITION_BUNKER: bunker(); break;
            case CHECKPOINT: case TRAINING_YARD: position(); break;
            case BARN: case FIELD: case GREENHOUSE: case SILO: agriculture(); break;
            case PIER: case NAVAL_DOCK: case BOATHOUSE: dock(); break;
        }
    }

    private void shell(Use use) {
        int levels = plot.family.floors - (plot.family.floors >= 4 && (plot.variant & 2) != 0 ? 1 : 0);
        boolean[][][] plan = new boolean[levels][][];
        for (int floor = 0; floor < levels; floor++) plan[floor] = outline(use, floor, levels);
        forecourt(use, plan[0]);
        for (int floor = 0; floor < levels; floor++) {
            int base = floor * 4;
            boolean[][] area = plan[floor];
            Use levelUse = plot.family == Family.MIXED_USE && floor == 0 ? Use.SHOP : use;
            for (int x = 0; x <= width; x++) for (int z = 0; z <= depth; z++) {
                if (!inside(area, x, z)) continue;
                boolean well = floor > 0 && stairWell(x, z);
                if (!well) put(x, base, z, levelUse == Use.WARD || levelUse == Use.SHOP && floor == 0
                        ? ArchitectureMaterials.TILE : Blocks.planks, levelUse == Use.WARD || levelUse == Use.SHOP && floor == 0 ? 0 : style.wood);
                if (edge(area, x, z)) facade(levelUse, area, x, z, base);
            }
            if (floor < levels - 1) for (int step = 0; step < 4; step++) {
                put(center - 1, base + step + 1, 2 + step, Blocks.oak_stairs, stair(2));
            }
            rooms(levelUse, area, base, floor);
        }
        for (int floor = 0; floor < levels; floor++) {
            boolean[][] area = plan[floor];
            boolean[][] above = floor + 1 < levels ? plan[floor + 1] : null;
            roof(use, area, above, floor * 4 + 4, levels);
            facadeDepth(use, area, floor * 4, levels);
        }
        approach(plot.family == Family.MIXED_USE ? Use.SHOP : use, plan[0]);
    }

    private boolean[][] outline(Use use, int floor, int levels) {
        boolean[][] area = new boolean[width + 1][depth + 1];
        if (plot.family.floors >= 4) {
            boolean crown = floor == levels - 1 && floor >= 2;
            int left = crown ? 2 : floor == 0 ? 0 : 1;
            int right = crown ? width - 2 : floor == 0 ? width : width - 1;
            if (plot.family == Family.TOWER_BLOCK && floor >= 3) {
                if (mirror) right--; else left++;
            }
            int front = floor == 0 ? 1 : crown ? 3 : 2;
            mark(area, left, front, right, depth - (crown ? 1 : 0), true);
            // Full-height end bays flank the recessed balcony stack.
            if (floor > 0 && !crown) {
                mark(area, left, 1, left + 1, depth - 2, true);
                mark(area, right - 1, 1, right, depth - (mirror ? 1 : 0), true);
            }
        } else if (use == Use.WARD || use == Use.SCHOOL) {
            mark(area, 0, 3, width, depth, true);
            // The lobby sits behind two wings. On a hospital the short wing ends below the ward tower.
            int shortWing = mirror ? 0 : width - 2;
            int longWing = mirror ? width - 2 : 0;
            mark(area, longWing, 0, longWing + 2, depth - 1, true);
            if (floor == 0 || plot.family == Family.CLINIC) {
                mark(area, shortWing, 1, shortWing + 2, depth - 1, true);
            } else {
                mark(area, shortWing, 3, shortWing + 2, depth, false);
            }
        } else if ((use == Use.COMMAND && width >= 8) || plot.family == Family.TOWN_HALL) {
            mark(area, 1, 2, width - 1, depth - 1, true);
            int wing = mirror ? width - 3 : 0;
            mark(area, wing, 1, wing + 3, depth, true);
            if (floor == 0) {
                int annex = mirror ? 0 : width - 2;
                mark(area, annex, 3, annex + 2, depth, true);
            }
        } else if (use == Use.BARRACKS || use == Use.MESS) {
            mark(area, 1, 2, width - 1, depth, true);
            mark(area, 2, 1, width - 2, depth, true);
            if (floor == 0) {
                int vestibule = mirror ? width - 2 : 0;
                mark(area, vestibule, 3, vestibule + 2, depth - 1, true);
            }
        } else if (use == Use.SHOP) {
            mark(area, 0, floor == 0 ? 2 : 1, width, depth - 1, true);
            if (floor == 0) mark(area, 2, depth, width - 2, depth, true);
        } else if (use == Use.HALL || use == Use.LIBRARY) {
            mark(area, 1, 2, width - 1, depth - 1, true);
            mark(area, floor == 0 ? 0 : 2, 3, floor == 0 ? width : width - 2, depth, true);
        } else if (culture == Culture.DUNEWATCH || culture == Culture.ORKHON) {
            boolean terrace = culture == Culture.DUNEWATCH && floor > 0;
            int inset = terrace && width >= 6 ? (floor == levels - 1 ? 1 : 0) : 0;
            mark(area, inset, terrace ? 3 : 2, width - inset, depth - inset, true);
            if (width >= 7) {
                int wing = mirror ? width - 2 : 0;
                if (floor == 0 || culture == Culture.ORKHON) mark(area, wing, 0, wing + 2, 3, true);
            }
        } else if (culture == Culture.CINDER_RAIDERS) {
            mark(area, 1, 2, width - 1, depth, true);
            for (int x : new int[]{0, width - 1}) mark(area, x, 1, x + 1, 3, true);
        } else {
            int wing = wingEdge();
            boolean garageSide = (use == Use.HOME || use == Use.INN) && width >= 7;
            mark(area, garageSide && wing == 0 ? 2 : 1, culture == Culture.CROSSROADS ? 2 : 1,
                    garageSide && wing != 0 ? width - 2 : width - 1, depth - 1, true);
            if ((garageSide || plot.family == Family.FARMHOUSE) && floor == 0) {
                mark(area, wing, 1, wing + 3, depth - 2, true);
            } else if (width >= 7 && floor == 0) {
                mark(area, wing, 3, wing + 2, depth, true);
            }
        }
        return area;
    }

    private int wingEdge() {
        return mirror ? width - 3 : 0;
    }

    private void forecourt(Use use, boolean[][] area) {
        boolean planted = use == Use.HOME || use == Use.INN || use == Use.SCHOOL || use == Use.WARD
                || use == Use.HALL || use == Use.LIBRARY || use == Use.BARRACKS;
        for (int x = 0; x <= width; x++) for (int z = 0; z <= depth; z++) if (!inside(area, x, z)) {
            boolean bed = planted && Math.abs(x - center) >= 2 && (z <= 2 || x == 0 || x == width);
            put(x, 0, z, bed ? Blocks.grass : ArchitectureMaterials.TILE, 0);
        }
        if (planted) {
            for (int x : new int[]{1, width - 1}) {
                if (!inside(area, x, 1) && Math.abs(x - center) >= 2) furnishing(x, 1, 1, ArchitectureMaterials.STREET, 1, 0);
            }
        }
    }

    private void facade(Use use, boolean[][] area, int x, int z, int base) {
        boolean corner = (!inside(area,x-1,z) || !inside(area,x+1,z))
                && (!inside(area,x,z-1) || !inside(area,x,z+1));
        boolean front = !inside(area,x,z-1);
        boolean door = base == 0 && front && x == center && z <= 3;
        boolean glazed = use == Use.SHOP && base == 0 || use == Use.SCHOOL || use == Use.WARD
                || plot.family == Family.OFFICE && base > 0;
        int bay = front ? x : z;
        boolean loggia = base > 0 && front && plot.family.floors >= 4 && x >= 3 && x <= width - 3 && z >= 2;
        boolean tallWindow = glazed || loggia;
        boolean opening = !corner && (glazed && (bay % 3 != 0 || use == Use.SHOP)
                || loggia || !glazed && bay % (culture == Culture.ORKHON || culture == Culture.DUNEWATCH ? 2 : 3) == 1);
        for (int dy = 1; dy <= 3; dy++) {
            Block material = dy <= 2 && door ? Blocks.air : opening && (dy == 2 || tallWindow && dy == 1)
                    ? Blocks.glass_pane : corner || dy == 3 && (culture == Culture.MARITIME || culture == Culture.BOREAL) ? trim : wall;
            if (material == wall && use == Use.WARD) material = ArchitectureMaterials.PLASTER;
            if (material == wall && use == Use.SCHOOL && dy == 1) material = Blocks.brick_block;
            if (material == wall && use == Use.BARRACKS && dy == 1) material = Blocks.stonebrick;
            put(x, base + dy, z, material, material == trim ? trimMeta() : material == wall ? wallMeta() : 0);
        }
    }

    private void roof(Use use, boolean[][] area, boolean[][] above, int y, int levels) {
        boolean gable = above == null && levels <= 3 && (use == Use.HALL || use == Use.BARRACKS
                || (use == Use.HOME || use == Use.INN) && (culture == Culture.MARITIME || culture == Culture.LOCAL
                || culture == Culture.NORTHLINE || culture == Culture.CROSSROADS || culture == Culture.INSURGENCY));
        boolean stepped = above == null && levels <= 3 && culture == Culture.ORKHON && use != Use.WARD;
        boolean fortress = culture == Culture.CINDER_RAIDERS;
        for (int x = 0; x <= width; x++) for (int z = 0; z <= depth; z++) {
            if (!inside(area, x, z) || above != null && inside(above, x, z)) continue;
            boolean perimeter = edge(area, x, z);
            if (gable) {
                gable(area, x, y, z, perimeter, use);
            } else if (stepped) {
                int rise = Math.min(3, Math.min(Math.min(x, width - x), Math.min(z, depth - z)));
                pillar(x, y, z, y + rise, perimeter ? trim : ArchitectureMaterials.ROOF, perimeter ? trimMeta() : 0);
                if (perimeter) put(x, y + rise + 1, z, Blocks.wooden_slab, style.wood);
            } else {
                put(x, y, z, fortress ? Blocks.nether_brick : trim, fortress ? 0 : trimMeta());
                if (perimeter) {
                    if (fortress) {
                        if ((x + z) % 2 == 0) put(x, y + 1, z, Blocks.nether_brick, 0);
                    } else {
                        put(x, y + 1, z, above != null ? Blocks.iron_bars : Blocks.stone_slab, above != null ? 0 : 5);
                    }
                }
            }
        }
        if (above == null && plot.family.floors >= 4) {
            int serviceX = mirror ? center - 1 : center + 1;
            fill(serviceX - 1, y + 1, depth - 4, serviceX, y + 2, depth - 2, ArchitectureMaterials.PLASTER, 0);
            fill(serviceX - 2, y + 3, depth - 4, serviceX + 1, y + 3, depth - 2, Blocks.stone_slab, 5);
            put(serviceX, y + 3, depth - 3, Blocks.stonebrick, 0);
            put(serviceX, y + 4, depth - 3, Blocks.iron_bars, 0);
        } else if (above == null && plot.family == Family.TOWN_HALL) {
            int cupola = mirror ? width - 2 : 2;
            fill(cupola-1,y+1,2,cupola+1,y+1,4,trim,trimMeta());
            for (int x : new int[]{cupola-1,cupola+1}) for (int z : new int[]{2,4}) {
                pillar(x,y+2,z,y+3,Blocks.fence,0);
            }
            fill(cupola-1,y+4,2,cupola+1,y+4,4,Blocks.stone_slab,5);
            put(cupola,y+5,3,Blocks.stone_brick_stairs,stair(0));
        }
        if (above != null && use == Use.WARD && plot.family == Family.HOSPITAL) {
            int x = mirror ? 1 : width - 1;
            fill(x - 1, y, 3, x + 1, y, 5, Blocks.wool, 0);
            fill(x - 1, y, 4, x + 1, y, 4, Blocks.wool, 14);
            fill(x, y, 3, x, y, 5, Blocks.wool, 14);
        }
    }

    private void gable(boolean[][] area, int x, int y, int z, boolean perimeter, Use use) {
        int rise = gableRise(x,z,use);
        int support = perimeter ? 0 : rise;
        int facing = -1;
        for (int direction = 0; direction < 4; direction++) {
            int nx = x + (direction == 0 ? 1 : direction == 1 ? -1 : 0);
            int nz = z + (direction == 2 ? 1 : direction == 3 ? -1 : 0);
            if (!inside(area,nx,nz)) {
                if ((nx != x && rise <= 1) || (nz != z && use != Use.BARRACKS)) {
                    put(nx,y+rise,nz,Blocks.stone_slab,13);
                }
                continue;
            }
            int next = gableRise(nx,nz,use);
            support = Math.min(support, next);
            if (next == rise+1) facing = direction;
        }
        pillar(x,y+support,z,y+rise-1,wall,wallMeta());
        boolean masonry = use == Use.BARRACKS || culture == Culture.NORTHLINE;
        if (facing >= 0) {
            put(x,y+rise,z,masonry ? Blocks.stone_brick_stairs : ArchitectureMaterials.ROOF_STAIRS,stair(facing));
        } else {
            put(x,y+rise,z,masonry ? Blocks.stonebrick : ArchitectureMaterials.ROOF,0);
        }
    }

    private int gableRise(int x, int z, Use use) {
        if (use == Use.BARRACKS) return Math.max(0, 2 - Math.abs(z - depth/2));
        int main = Math.max(0, Math.min(4, center-1-Math.abs(x-center) + (culture == Culture.NORTHLINE ? 1 : 0)));
        if (width >= 6 && (use == Use.HOME || use == Use.INN)) {
            int wing = wingEdge();
            if (x >= wing && x <= wing+3) {
                int wingLength = Math.min(x-wing, wing+3-x);
                int cross = Math.min(wingLength+1, 3-Math.abs(z-depth/2));
                return Math.max(main,cross);
            }
        }
        return main;
    }

    private void facadeDepth(Use use, boolean[][] area, int base, int levels) {
        if (plot.family.floors >= 4 && base > 0 && base < 4 * (levels - 1)) {
            Block frame = culture == Culture.BOREAL ? MilitaryMaterials.CONCRETE
                    : culture == Culture.MARITIME ? Blocks.stonebrick : ArchitectureMaterials.PLASTER;
            for (int x = 2; x <= width - 2; x++) {
                put(x, base, 1, frame, 0);
                put(x, base + 3, 1, frame, 0);
                if (inside(area, x, 1) && (x == 2 || x == width - 2)) pillar(x, base + 1, 0, base + 3, frame, 0);
                else put(x, base + 1, 1, Blocks.iron_bars, 0);
            }
            return;
        }
        if (use == Use.BARRACKS || use == Use.COMMAND || use == Use.WARD || use == Use.SCHOOL) {
            for (int x = 0; x <= width; x++) for (int z = 1; z <= depth; z++) {
                if (!inside(area, x, z) || inside(area, x, z - 1)) continue;
                if (z >= 2 && (Math.abs(x - center) >= 3 || use == Use.BARRACKS)) {
                    put(x, base + 3, z - 1, Blocks.stone_slab, 5);
                    if (x % 3 == 1) put(x, base + 1, z - 1, Blocks.stone_slab, 13);
                }
            }
        }
    }

    private void approach(Use use, boolean[][] area) {
        int recess = 0;
        while (recess < depth && !inside(area, center, recess)) recess++;
        fill(center-1,0,0,center+1,0,recess,ArchitectureMaterials.TILE,0);
        if (use == Use.WARD || use == Use.SHOP || use == Use.SCHOOL || use == Use.COMMAND || use == Use.OFFICE) {
            int left = use == Use.SHOP ? 0 : center - 2;
            int right = use == Use.SHOP ? width : center + 2;
            int canopy = use == Use.WARD ? 4 : 3;
            fill(left, canopy, 0, right, canopy, Math.max(0, recess - 1), Blocks.stone_slab, 7);
            for (int x : new int[]{left, right}) {
                if (!inside(area, x, 0)) pillar(x, 1, 0, canopy-1,
                        use == Use.COMMAND ? Blocks.stonebrick : Blocks.quartz_block, use == Use.COMMAND ? 0 : 2);
            }
            if (use == Use.SHOP) {
                fill(left, 3, 0, right, 3, 0, Blocks.stained_hardened_clay, plot.family == Family.CAFE ? 11 : 13);
                if (plot.family == Family.CAFE) furnishing(1, 1, 1, ArchitectureMaterials.HOME, 1, 0);
            }
        } else if (recess >= 1) {
            int left = Math.max(0, center - 2), right = Math.min(width, center + 1);
            fill(left, 3, 0, right, 3, recess - 1, Blocks.wooden_slab, style.wood | 8);
            for (int x : new int[]{left, right}) pillar(x, 1, 0, 2, Blocks.fence, 0);
        }
        if (use == Use.WARD) {
            fill(center-2,4,0,center+2,4,0,Blocks.quartz_block,0);
            fill(center-1,5,0,center+1,7,0,Blocks.wool,0);
            put(center,5,0,Blocks.wool,14);
            fill(center-1,6,0,center+1,6,0,Blocks.wool,14);
            put(center,7,0,Blocks.wool,14);
        }
    }

    private void rooms(Use use, boolean[][] area, int base, int floor) {
        int y = base + 1, front = 3, back = depth - 2;
        fixture(area,center+1,y+2,depth/2,Blocks.glowstone,0,0);
        if (use == Use.WARD || use == Use.COMMAND || use == Use.SCHOOL) {
            fixture(area,2,y+2,Math.min(depth-2,4),Blocks.glowstone,0,0);
            fixture(area,width-2,y+2,depth-2,Blocks.glowstone,0,0);
        }
        if (width >= 7 && depth >= 7 && (use == Use.HOME || use == Use.INN || use == Use.WARD || use == Use.COMMAND)) {
            for (int x = 1; x < width; x++) {
                if (x == 2 || x >= center-2 && x <= center+1 || x == width-2 || edge(area,x,depth-3)) continue;
                pillar(x,y,depth-3,y+1,use == Use.WARD ? Blocks.glass_pane : ArchitectureMaterials.PLASTER,0);
            }
        }
        switch (use) {
            case HOME: case INN:
                fixture(area,1,y,front,floor == 0 ? ArchitectureMaterials.HOUSEHOLD : ArchitectureMaterials.HOME,floor == 0 ? 0 : 2,1);
                fixture(area,1,y,front+1,floor == 0 ? ArchitectureMaterials.HOUSEHOLD : ArchitectureMaterials.HOME,floor == 0 ? 1 : 3,1);
                fixture(area,width-1,y,front,ArchitectureMaterials.HOME,2,3);
                int bedX = width - 3;
                if (inside(area,bedX,back) && !edge(area,bedX,back) && !edge(area,bedX+1,back)
                        && !stairWell(bedX, back) && !stairWell(bedX + 1, back)) {
                    int heading = (plot.rotation + 3) & 3;
                    put(bedX,y,back,Blocks.bed,heading);
                    put(bedX+1,y,back,Blocks.bed,heading|8);
                } else fixture(area,width-1,y,back,ArchitectureMaterials.SERVICE,0,2);
                if (plot.family.floors >= 3 && floor > 0) {
                    for (int z=2;z<depth-1;z++) if (z!=3 && z!=6 && !edge(area,center+1,z)) {
                        pillar(center+1,y,z,y+2,ArchitectureMaterials.PLASTER,0);
                    }
                }
                if (depth >= 7) fixture(area,1,y,back,floor == 0 ? ArchitectureMaterials.HOUSEHOLD : ArchitectureMaterials.SERVICE,floor == 0 ? 3 : 0,0);
                break;
            case SHOP:
                for (int z = front; z < depth; z += 2) {
                    fixture(area,1,y,z,plot.family == Family.CAFE ? ArchitectureMaterials.HOME : ArchitectureMaterials.CIVIC,1,1);
                    fixture(area,width-1,y,z,ArchitectureMaterials.CIVIC,plot.family == Family.CAFE ? 3 : 1,3);
                }
                fixture(area,width-2,y,back,ArchitectureMaterials.CIVIC,0,0);
                break;
            case WARD:
                for (int z = 4; z < depth-1; z += 2) {
                    fixture(area,1,y,z,ArchitectureMaterials.SERVICE,1,1);
                    fixture(area,width-1,y,z,ArchitectureMaterials.SERVICE,1,3);
                    fixture(area,width-2,y,z,MilitaryMaterials.SCREEN,0,1);
                }
                fixture(area,width-1,y,back,ArchitectureMaterials.SERVICE,2,3);
                fixture(area,center+1,y,back,ArchitectureMaterials.CIVIC,0,0);
                fixture(area,width-2,y+1,back,ArchitectureMaterials.MACHINE,2,0);
                break;
            case SCHOOL:
                for (int z = front; z < depth-1; z += 2) {
                    fixture(area,1,y,z,ArchitectureMaterials.CIVIC,3,2);
                    fixture(area,width-1,y,z,ArchitectureMaterials.CIVIC,3,2);
                }
                fixture(area,center+1,y+1,back,ArchitectureMaterials.CIVIC,2,0);
                break;
            case LIBRARY: case HALL:
                for (int z = 2; z < depth - 2; z += 2) {
                    fixture(area,1,y,z,use == Use.LIBRARY ? Blocks.bookshelf : ArchitectureMaterials.HOME,0,1);
                    fixture(area,width-1,y,z,use == Use.LIBRARY ? Blocks.bookshelf : ArchitectureMaterials.HOME,0,3);
                }
                fixture(area,center+1,y,back,ArchitectureMaterials.CIVIC,0,0);
                break;
            case OFFICE: case COMMAND:
                fixture(area,1,y,front,ArchitectureMaterials.HOME,0,1);
                fixture(area,width-1,y,front,ArchitectureMaterials.CIVIC,0,3);
                fixture(area,width-1,y,back,use == Use.COMMAND ? ArchitectureMaterials.SERVICE : ArchitectureMaterials.CIVIC,3,3);
                fixture(area,1,y,back,ArchitectureMaterials.CIVIC,1,1);
                break;
            case BARRACKS: case MESS: case STORES:
                Block block = use == Use.BARRACKS ? ArchitectureMaterials.SERVICE
                        : use == Use.MESS ? ArchitectureMaterials.HOME : ArchitectureMaterials.WORKS;
                int form = use == Use.BARRACKS ? 0 : use == Use.MESS ? 1 : 3;
                for (int z = front; z < depth-1; z += 2) {
                    fixture(area,1,y,z,block,form,1);
                    fixture(area,width-1,y,z,block,form,3);
                }
                fixture(area,width-1,y,back,use == Use.MESS ? ArchitectureMaterials.HOUSEHOLD : MilitaryMaterials.LOCKER,
                        use == Use.MESS ? 1 : 0,0);
                break;
        }
    }

    private boolean stairWell(int x,int z) { return x == center - 1 && z >= 3 && z <= 5; }
    private void fixture(boolean[][] area,int x,int y,int z,Block block,int form,int turn) {
        int fromEdge = x < center ? 1 : -1;
        for (int inset = 0; inset <= 1; inset++, x += fromEdge) {
            if (!inside(area,x,z) || edge(area,x,z) || stairWell(x,z) || x == center && z <= 3) continue;
            int[] p = plot.point(x,y,z);
            if (!world.isAirBlock(p[0],p[1],p[2])) continue;
            furnishing(x,y,z,block,form,turn);
            break;
        }
    }

    private void fireStation() {
        fill(0,0,0,width,0,depth,ArchitectureMaterials.ASPHALT,0);
        fill(0,5,1,width,5,depth,Blocks.stone_slab,5);
        fill(0,1,depth,width,4,depth,Blocks.brick_block,0);
        for (int x : new int[]{0,4,width}) {
            pillar(x,1,1,4,Blocks.brick_block,0);
            fill(x,1,2,x,4,depth,Blocks.brick_block,0);
        }
        fill(4,1,depth-2,4,2,depth-2,Blocks.air,0);
        // Keep the high clerestory over one bay and the hose-drying tower over the other.
        fill(1,6,3,4,7,3,Blocks.glass_pane,0);
        fill(0,8,2,5,8,depth,ArchitectureMaterials.ROOF,0);
        for (int x : new int[]{0,5}) fill(x,6,3,x,7,depth,Blocks.brick_block,0);
        fill(0,6,depth,5,7,depth,Blocks.brick_block,0);
        int tower = width - 2;
        for (int z = depth - 3; z <= depth; z++) {
            for (int x = tower - 1; x <= width; x++) {
                if (x == tower - 1 || x == width || z == depth || z == depth - 3) {
                    pillar(x,6,z,10,Blocks.brick_block,0);
                }
                put(x,11,z,Blocks.stone_slab,5);
            }
        }
        put(tower,9,depth-3,Blocks.glass_pane,0);
        put(tower,10,depth-3,Blocks.glass_pane,0);
        put(tower,5,depth-1,Blocks.air,0);
        pillar(tower,1,depth-1,10,Blocks.ladder,ladder(0));
        fill(0,4,1,width,4,1,Blocks.stained_hardened_clay,14);
        furnishing(width-1,1,depth-2,ArchitectureMaterials.WORKS,0,0);
        put(2,4,depth-3,Blocks.glowstone,0);
    }

    private void observation() {
        boolean control = plot.family == Family.CONTROL_TOWER;
        boolean guard = plot.family == Family.GUARD_TOWER;
        int deck = 4 * (plot.family.floors - 1);
        int shaftStart = control ? 3 : 2;
        int cabFront = control ? 2 : 1;
        int cabBack = control ? depth : depth - 1;
        int cabLeft = guard ? 0 : 1;
        int cabRight = width - 1;
        int stem = depth - 1;
        Block shaft = culture == Culture.CINDER_RAIDERS ? Blocks.nether_brick
                : control ? ArchitectureMaterials.PLASTER : trim;
        int shaftMeta = shaft == trim ? trimMeta() : 0;
        fill(center - 1, 0, 0, center + 1, 0, depth, ArchitectureMaterials.TILE, 0);
        for (int x = center - 1; x <= center + 1; x++) for (int z = shaftStart; z <= stem; z++) {
            if (x == center - 1 || x == center + 1 || z == shaftStart || z == stem) pillar(x,1,z,deck,shaft,shaftMeta);
        }
        for (int z = shaftStart; z < stem; z++) {
            if (z != shaftStart) put(center - 1, deck - 2, z, Blocks.glass_pane, 0);
        }
        pillar(center,1,shaftStart,2,Blocks.air,0);
        for (int x : new int[]{center - 2, center + 2}) {
            fill(x,deck - 1,shaftStart,x,deck - 1,stem,Blocks.stone_brick_stairs,8 + stair(x < center ? 0 : 1));
        }
        fill(cabLeft,deck,cabFront,cabRight,deck,cabBack,MilitaryMaterials.CONCRETE,0);
        pillar(center,1,stem - 1,deck,Blocks.ladder,ladder(0));
        fill(cabLeft-1,deck+4,cabFront-1,cabRight+1,deck+4,cabBack,Blocks.stone_slab,5);
        for (int x = cabLeft; x <= cabRight; x++) for (int z = cabFront; z <= cabBack; z++) {
            if (x == cabLeft || x == cabRight || z == cabFront || z == cabBack) {
                boolean upright = (x == cabLeft || x == cabRight) && (z == cabFront || z == cabBack);
                put(x,deck+1,z,upright ? trim : guard ? Blocks.fence : MilitaryMaterials.STEEL_PLATE,upright ? trimMeta() : 0);
                if (!guard || upright) pillar(x,deck+2,z,deck+3,upright ? trim : Blocks.stained_glass_pane,upright ? trimMeta() : 3);
            }
        }
        if (control) {
            int wing = mirror ? width : 0;
            int inner = mirror ? center + 1 : center - 1;
            int left = Math.min(wing,inner), right = Math.max(wing,inner);
            fill(left,4,1,right,4,depth-1,MilitaryMaterials.CORRUGATED,0);
            fill(left,0,1,right,0,depth-1,ArchitectureMaterials.TILE,0);
            for (int x : new int[]{left,right}) fill(x,1,2,x,3,depth-1,wall,wallMeta());
            for (int z=3; z<=depth-2; z+=2) pillar(wing,2,z,3,Blocks.glass_pane,0);
            fill(left,1,depth-1,right,3,depth-1,wall,wallMeta());
            fill(left,3,1,right,3,1,MilitaryMaterials.STEEL_PLATE,0);
            furnishing(mirror ? wing-1 : wing+1,1,depth-2,ArchitectureMaterials.SERVICE,3,0);
        }
        furnishing(cabRight-1,deck+1,cabFront+1,ArchitectureMaterials.SERVICE,3,0);
        put(center,deck+4,depth/2,MilitaryMaterials.CONCRETE,0);
        pillar(center,deck+5,depth/2,deck+6,Blocks.iron_bars,0);
        put(center,deck+7,depth/2,Blocks.redstone_lamp,0);
        put(center,deck+8,depth/2,Blocks.redstone_block,0);
    }

    private void plaza() {
        boolean market = plot.family == Family.MARKET || plot.family == Family.WATERFRONT_MARKET;
        boolean garden = plot.family == Family.PARK;
        fill(0,0,0,width,0,depth,garden ? Blocks.grass : ArchitectureMaterials.TILE,0);
        fill(center-1,0,0,center+1,0,depth,garden ? Blocks.gravel : trim,garden ? 0 : trimMeta());
        fill(0,0,depth/2,width,0,depth/2,garden ? Blocks.gravel : trim,garden ? 0 : trimMeta());
        for (int x : new int[]{1,width-1}) {
            if (market) {
                for (int z : new int[]{2,depth-1}) {
                    pillar(x,1,z,3,Blocks.fence,0);
                    int inset = x == 1 ? 2 : width-2;
                    fill(Math.min(x,inset),3,z-1,Math.max(x,inset),3,z+1,Blocks.wool,
                            culture == Culture.DUNEWATCH ? 1 : x == 1 ? 11 : 13);
                    furnishing(inset,1,z,ArchitectureMaterials.CIVIC,0,x == 1 ? 1 : 3);
                }
            } else {
                furnishing(x,1,2,ArchitectureMaterials.STREET,0,x == 1 ? 1 : 3);
                furnishing(x,1,depth-1,ArchitectureMaterials.STREET,1,0);
                light(x,depth/2-1,1);
            }
        }
        if (!market && !garden) {
            fill(center-1,0,depth-2,center+1,0,depth,Blocks.stonebrick,0);
            fill(center-1,1,depth-2,center+1,1,depth,Blocks.stone_slab,5);
            pillar(center,1,depth-1,3,trim,trimMeta());
            put(center,4,depth-1,Blocks.glowstone,0);
        }
    }

    private void camp() {
        int left = 1, right = width-1;
        fill(left,0,1,right,0,depth-1,Blocks.wooden_slab,style.wood|8);
        for (int x=left;x<=right;x++) {
            int rise = Math.min(x-left,right-x);
            fill(x,2+rise,1,x,2+rise,depth,ArchitectureMaterials.CANVAS_STAIRS,stair(x < center ? 0 : 1));
            fill(x,1,depth,x,1+rise,depth,ArchitectureMaterials.CANVAS,0);
            if (Math.abs(x-center)>1) fill(x,1,1,x,Math.max(1,rise),1,ArchitectureMaterials.CANVAS,0);
        }
        for (int z:new int[]{1,depth-1}) {
            pillar(left,1,z,2,Blocks.fence,0);
            pillar(right,1,z,2,Blocks.fence,0);
        }
        for (int z=3;z<depth;z+=2) {
            switch (plot.family) {
                case MEDICAL_TENT:
                    furnishing(left+1,1,z,ArchitectureMaterials.SERVICE,1,1);
                    furnishing(right-1,1,z,MilitaryMaterials.SCREEN,0,1);
                    break;
                case COMMAND_TENT:
                    furnishing(right-1,1,z,ArchitectureMaterials.SERVICE,3,3);
                    break;
                case SUPPLY_TENT:
                    furnishing(left+1,1,z,ArchitectureMaterials.WORKS,1,0);
                    furnishing(right-1,1,z,ArchitectureMaterials.WORKS,2,0);
                    break;
                default:
                    furnishing(left+1,1,z,ArchitectureMaterials.SERVICE,0,1);
                    furnishing(right-1,1,z,ArchitectureMaterials.SERVICE,0,3);
            }
        }
        if (plot.family == Family.MEDICAL_TENT) {
            put(center,3,1,Blocks.wool,0);
            put(center,4,1,Blocks.wool,14);
            furnishing(right-1,1,depth-1,ArchitectureMaterials.SERVICE,2,3);
        }
        put(center,2,depth-1,Blocks.glowstone,0);
    }

    private void works() {
        Family type = plot.family;
        fill(0,0,0,width,0,depth,type == Family.SALVAGE ? Blocks.gravel : ArchitectureMaterials.ASPHALT,0);
        if (type == Family.HANGAR || type == Family.HARDENED_SHELTER) {
            hangar(type == Family.HARDENED_SHELTER);
        } else if (type == Family.FACTORY || type == Family.WORKSHOP || type == Family.WAREHOUSE) {
            industrial(type);
        } else if (type == Family.GARAGE || type == Family.TRANSPORT_DEPOT || type == Family.MAINTENANCE_SHELTER) {
            garage(type);
        } else if (type == Family.FUEL_POINT) {
            fill(1,4,2,width-1,4,5,MilitaryMaterials.CORRUGATED,0);
            for (int x:new int[]{1,width-1}) {
                pillar(x,1,2,3,Blocks.iron_bars,0);
                pillar(x,1,5,3,Blocks.iron_bars,0);
                furnishing(x,1,3,ArchitectureMaterials.WORKS,2,0);
            }
        } else if (type != Family.MOTOR_POOL) {
            for (int z=3;z<depth;z+=2) {
                furnishing(1,1,z,ArchitectureMaterials.WORKS,1,0);
                furnishing(width-1,1,z,ArchitectureMaterials.WORKS,2,0);
                if (culture == Culture.CINDER_RAIDERS || type == Family.FREIGHT_YARD) pillar(0,1,z,4,MilitaryMaterials.STEEL_PLATE,0);
            }
        }
    }

    private void hangar(boolean hardened) {
        // Each cross-section keeps a broad opening under the curve. The front rib stands clear of its infill.
        fill(0,0,0,width,0,depth,hardened ? MilitaryMaterials.CONCRETE : ArchitectureMaterials.TILE,0);
        int front = hardened ? 2 : 1;
        Block ribStairs = hardened ? Blocks.stone_brick_stairs : Blocks.quartz_stairs;
        Block skinStairs = hardened ? Blocks.stone_stairs : Blocks.stone_brick_stairs;
        Block skin = hardened ? Blocks.stonebrick : MilitaryMaterials.CORRUGATED;
        Block ridgeRib = hardened ? Blocks.stonebrick : Blocks.quartz_block;
        for (int x = 0; x <= width; x++) {
            int shoulder = Math.min(x, width - x);
            int facing = x < center ? 0 : 1;
            int roofY = hardened ? 3 + Math.min(3, shoulder) : 4 + Math.min(3, shoulder);
            for (int z = front; z <= depth; z++) {
                boolean rib = z == front || z == depth || !hardened && (z-front)%3 == 0;
                if (shoulder < 3) {
                    put(x, roofY, z, rib ? ribStairs : skinStairs, stair(facing));
                } else {
                    put(x, roofY, z, rib ? ridgeRib : skin, 0);
                }
                if (rib && shoulder < 3) put(x, roofY-1, z, Blocks.stonebrick, 0);
            }
            if (hardened && shoulder <= 1 || shoulder == 0) {
                for (int z = front; z <= depth; z++) pillar(x,1,z,roofY-1,
                        hardened ? MilitaryMaterials.BLAST_WALL : MilitaryMaterials.CORRUGATED,0);
            }
            pillar(x,1,depth,roofY-1,hardened ? MilitaryMaterials.BLAST_WALL : MilitaryMaterials.CORRUGATED,0);
            if (shoulder >= 2) {
                int infill = front + (hardened ? 2 : 1);
                put(x, roofY - 1, infill, hardened ? MilitaryMaterials.BLAST_WALL : Blocks.stained_glass, hardened ? 0 : 7);
            }
            if (hardened && shoulder < 2) {
                for (int z = 0; z < front; z++) pillar(x,1,z,Math.min(z+1,roofY-1),MilitaryMaterials.BLAST_WALL,0);
            }
        }
        for (int z = front + 3; z < depth; z += 3) {
            put(center, hardened ? 5 : 6, z, Blocks.glowstone, 0);
        }
        for (int x : new int[]{1,width-1}) put(x,1,front,Blocks.stone_slab,5);
    }

    private void garage(Family type) {
        boolean shelter = type == Family.MAINTENANCE_SHELTER;
        boolean depot = type == Family.TRANSPORT_DEPOT;
        int front = depot ? 3 : 2;
        fill(1,0,0,width-1,0,front,ArchitectureMaterials.TILE,0);
        fill(0,4,0,width,4,front,Blocks.stone_slab,13);
        fill(0,5,front,width,5,depth,MilitaryMaterials.CORRUGATED,0);
        fill(1,6,front+1,width-1,6,depth-1,Blocks.stone_slab,5);
        fill(0,1,depth,width,4,depth,MilitaryMaterials.CORRUGATED,0);
        for (int x : new int[]{0,width}) {
            for (int z = front; z <= depth; z++) {
                boolean pier = z == front || (z-front)%3 == 0;
                if (pier || !shelter) pillar(x,1,z,4,pier ? MilitaryMaterials.CONCRETE : wall,pier ? 0 : wallMeta());
                if (!pier && !shelter) put(x,3,z,Blocks.glass_pane,0);
            }
            put(x,4,1,MilitaryMaterials.STEEL_PLATE,0);
            pillar(x,1,1,3,MilitaryMaterials.STEEL_PLATE,0);
        }
        if (depot) {
            fill(1,6,depth-4,4,7,depth-1,wall,wallMeta());
            fill(0,8,depth-5,5,8,depth,Blocks.stone_slab,5);
            fill(2,7,depth-4,3,7,depth-4,Blocks.glass_pane,0);
        }
        fill(1,4,front,width-1,4,front,MilitaryMaterials.STEEL_PLATE,0);
        for (int x : new int[]{2,width-2}) put(x,3,front+1,Blocks.glowstone,0);
        furnishing(1,1,depth-1,ArchitectureMaterials.WORKS,0,1);
    }

    private void industrial(Family type) {
        boolean factory = type == Family.FACTORY;
        boolean warehouse = type == Family.WAREHOUSE;
        int front = factory ? 2 : 3;
        for (int x = 0; x <= width; x++) {
            int offset = factory ? (x%4)/2 : warehouse ? Math.min(2,Math.min(x,width-x)) : x >= center ? 1 : 0;
            int roofY = 4 + offset;
            for (int z = front; z <= depth; z++) {
                put(x,roofY,z,factory && x%4==2 ? Blocks.stained_glass
                        : warehouse && (z-front)%3==0 ? Blocks.stone_slab : MilitaryMaterials.CORRUGATED,
                        factory && x%4==2 ? 8 : warehouse && (z-front)%3==0 ? 13 : 0);
                if (factory && x%4==3) put(x,roofY-1,z,MilitaryMaterials.STEEL_PLATE,0);
            }
            pillar(x,1,depth,roofY-1,wall,wallMeta());
            if (x <= 1 || x >= width-1 || factory && x == center) pillar(x,1,front,roofY-1,trim,trimMeta());
        }
        for (int x : new int[]{0,width}) for (int z = front + 1; z < depth; z++) {
            pillar(x,1,z,3,wall,wallMeta());
            if (z%3!=0) put(x,3,z,Blocks.glass_pane,0);
        }
        fill(1,3,front-1,width-1,3,front-1,Blocks.stone_slab,13);
        if (factory) {
            int annex = mirror ? 0 : width-2;
            fill(annex,4,depth-5,annex+2,6,depth-1,Blocks.brick_block,0);
            fill(annex-1,7,depth-6,annex+3,7,depth,Blocks.stone_slab,5);
            int stack = annex+1;
            put(stack,7,depth-2,Blocks.brick_block,0);
            pillar(stack,8,depth-2,9,Blocks.brick_block,0);
            put(stack,10,depth-2,Blocks.stone_slab,5);
        }
        furnishing(1,1,depth-1,ArchitectureMaterials.WORKS,warehouse ? 3 : 0,1);
        furnishing(width-1,1,depth-1,ArchitectureMaterials.WORKS,1,3);
        for (int z = 4; factory && z < depth-2; z++) furnishing(2,1,z,ArchitectureMaterials.MACHINE,1,1);
        if (!warehouse) {
            furnishing(1,1,front+1,ArchitectureMaterials.MACHINE,0,1);
            furnishing(width-1,1,front+1,ArchitectureMaterials.MACHINE,3,3);
            furnishing(width-1,2,depth-1,ArchitectureMaterials.MACHINE,2,3);
        }
        put(center,3,depth-1,Blocks.glowstone,0);
    }

    private void airside() {
        Block paving = plot.family == Family.DIRT_STRIP ? Blocks.gravel : ArchitectureMaterials.ASPHALT;
        fill(0,0,0,width,0,depth,paving,0);
        if (plot.family == Family.HELIPAD) {
            for (int z=2;z<=depth-2;z++) {
                put(center-1,0,z,ArchitectureMaterials.ASPHALT,6);
                put(center+1,0,z,ArchitectureMaterials.ASPHALT,6);
            }
            put(center,0,depth/2,ArchitectureMaterials.ASPHALT,6);
        } else {
            for (int z=0;z<=depth;z++) {
                if (z%6==2) {
                    put(0,0,z,Blocks.glowstone,0);
                    put(width,0,z,Blocks.glowstone,0);
                }
            }
        }
    }

    private void trench() {
        boolean covered = plot.family == Family.COVERED_TRENCH;
        for (int z=0;z<=depth;z++) {
            int x = z>=depth-3 || z<2 ? center : center+(mirror ? -1 : 1);
            int level = z == 0 ? 0 : z == 1 ? -1 : -2;
            fill(x-1,level+1,z,x+1,0,z,Blocks.air,0);
            fill(x-1,level,z,x+1,level,z,Blocks.planks,style.wood);
            for (int edge:new int[]{x-2,x+2}) {
                pillar(edge,level+1,z,0,MilitaryMaterials.REVETMENT,0);
                if (z>1 && z%3!=1) put(edge,1,z,MilitaryMaterials.SANDBAGS,0);
            }
            if (covered && z>=depth/2 && z<=depth-2) {
                fill(x-2,1,z,x+2,1,z,ArchitectureMaterials.CANVAS,0);
                if ((z&1)==0) for (int edge:new int[]{x-2,x+2}) put(edge,0,z,Blocks.fence,0);
            }
        }
        put(center,0,0,Blocks.oak_stairs,stair(3));
        put(center,-1,1,Blocks.oak_stairs,stair(3));
        if (covered) furnishing(center-1,-1,depth-3,ArchitectureMaterials.WORKS,1,0);
    }

    private void bunker() {
        fill(0,0,0,width,0,depth,MilitaryMaterials.CONCRETE,0);
        boolean magazine = plot.family == Family.AMMUNITION_BUNKER;
        int portal = magazine ? 3 : 2;
        Block masonry = culture == Culture.CINDER_RAIDERS ? Blocks.nether_brick : MilitaryMaterials.BLAST_WALL;
        for (int z = 2; z <= depth; z++) for (int x = 0; x <= width; x++) {
            int shoulder = Math.min(x,width-x);
            int rise = Math.min(4, 1 + shoulder);
            boolean lintel = z == portal || z == depth;
            if (shoulder <= 1) {
                put(x,rise,z,Blocks.stone_brick_stairs,stair(x < center ? 0 : 1));
            } else {
                put(x,rise,z,z == depth ? Blocks.stonebrick : lintel ? Blocks.stone_slab : masonry,
                        z == portal ? 13 : 0);
            }
            if (shoulder <= 1 || z == depth || z == portal && Math.abs(x-center)>1) {
                pillar(x,1,z,rise-1,masonry,0);
            }
            if (!lintel && shoulder >= 3 && z >= portal+1) put(x,rise,z,Blocks.grass,0);
        }
        for (int x : new int[]{center-2,center+2}) {
            pillar(x,1,portal-1,2,masonry,0);
            put(x,3,portal-1,Blocks.stone_brick_stairs,8+stair(x<center ? 0 : 1));
        }
        fill(center-1,3,portal-1,center+1,3,portal,Blocks.stone_slab,13);
        fill(center-1,0,0,center+1,0,portal,MilitaryMaterials.TREADWAY,0);
        furnishing(center-2,1,depth-1,ArchitectureMaterials.WORKS,3,0);
        put(center,2,depth-1,Blocks.glowstone,0);
    }

    private void position() {
        fill(0,0,0,width,0,depth,MilitaryMaterials.TREADWAY,0);
        if (plot.family == Family.CHECKPOINT) {
            for (int x:new int[]{1,width-1}) {
                pillar(x,1,3,4,trim,trimMeta());
                pillar(x,1,5,4,trim,trimMeta());
                furnishing(x,1,1,ArchitectureMaterials.STREET,3,0);
            }
            fill(0,4,2,width,4,6,MilitaryMaterials.CORRUGATED,0);
            put(center,3,4,Blocks.glowstone,0);
        } else for (int x=1;x<width;x+=2) {
            put(x,1,depth,Blocks.fence,0);
            put(x,2,depth,Blocks.hay_block,0);
        }
    }

    private void agriculture() {
        Family type = plot.family;
        if (type == Family.SILO) {
            int middle = depth/2;
            for (int x=0;x<=width;x++) for (int z=1;z<=depth;z++) {
                int ring = Math.abs(x-center)+Math.abs(z-middle);
                if (ring==3 || ring==4) {
                    pillar(x,1,z,6,MilitaryMaterials.CORRUGATED,0);
                    put(x,2,z,MilitaryMaterials.STEEL_PLATE,0);
                    put(x,6,z,Blocks.stone_slab,13);
                }
                if (ring<=3) put(x,7,z,ring<=1 ? ArchitectureMaterials.ROOF : Blocks.stone_slab,ring<=1 ? 0 : 5);
            }
            pillar(center,1,1,6,Blocks.ladder,ladder(0));
            fill(center-1,1,0,center+1,1,0,Blocks.stone_slab,5);
            return;
        }
        if (type == Family.BARN) {
            fill(0,0,0,width,0,depth,Blocks.planks,style.wood);
            for (int x=0;x<=width;x++) {
                int rise = Math.min(4,Math.min(x,width-x)+(x>0 && x<width ? 1 : 0));
                fill(x,4+rise,1,x,4+rise,depth,ArchitectureMaterials.ROOF_STAIRS,stair(x<center ? 0 : 1));
                if (Math.abs(x-center)>1) pillar(x,1,1,3+rise,Blocks.planks,style.wood);
                pillar(x,1,depth,3+rise,Blocks.planks,style.wood);
            }
            for (int z=2;z<depth;z++) for (int x:new int[]{0,width}) pillar(x,1,z,3,Blocks.log,Math.min(style.wood,3));
            for (int z=3;z<depth;z+=2) {
                put(1,1,z,Blocks.hay_block,0);
                put(width-1,1,z,Blocks.fence,0);
            }
            return;
        }
        fill(0,0,0,width,0,depth,Blocks.grass,0);
        fill(center,0,0,center,0,depth,Blocks.gravel,0);
        for (int x=1;x<width;x++) for (int z=2;z<depth;z++) {
            if (x==center) continue;
            if (x==2 || x==width-2) put(x,0,z,Blocks.water,0);
            else {
                put(x,0,z,Blocks.farmland,7);
                put(x,1,z,(plot.variant&2)==0 ? Blocks.wheat : Blocks.carrots,2+(x+z)%6);
            }
        }
        if (type == Family.GREENHOUSE) {
            for (int x=0;x<=width;x++) {
                int height = 3+Math.min(2,Math.min(x,width-x));
                for (int z = 1; z <= depth; z++) {
                    put(x,height,z,z == 1 || z == depth || z%3==0 ? Blocks.stone_slab : Blocks.glass,
                            z == 1 || z == depth || z%3==0 ? 13 : 0);
                }
                if (Math.abs(x-center)>1) pillar(x,1,1,height,Blocks.glass,0);
                pillar(x,1,depth,height,Blocks.glass,0);
            }
            for (int z=1;z<=depth;z++) for (int x:new int[]{0,width}) pillar(x,1,z,2,Blocks.glass,0);
        }
    }

    private void dock() {
        fill(0,0,0,width,0,depth,Blocks.planks,style.wood);
        for (int z=3;z<depth;z+=3) {
            furnishing(0,1,z,ArchitectureMaterials.STREET,3,0);
            furnishing(width,1,z,ArchitectureMaterials.STREET,3,0);
        }
        if (plot.family == Family.BOATHOUSE) {
            for (int x=0;x<=width;x++) {
                int rise = Math.min(2,Math.min(x,width-x));
                fill(x,4+rise,1,x,4+rise,depth,ArchitectureMaterials.ROOF_STAIRS,stair(x<center?0:1));
            }
            for (int x:new int[]{1,width-1}) {
                for (int z=2;z<=depth;z+=3) pillar(x,1,z,4,Blocks.log,Math.min(style.wood,3));
                fill(x,2,2,x,2,depth-1,Blocks.fence,0);
            }
        } else if (plot.family == Family.NAVAL_DOCK) {
            // Form a slip opening toward the navigable side without filling the surveyed water below.
            for (int z=depth-4;z<=depth;z++) for (int x=center-2;x<=center+1;x++) {
                int[] below = plot.point(x,-1,z);
                if (world.getBlock(below[0],below[1],below[2]).getMaterial() == net.minecraft.block.material.Material.water) {
                    put(x,0,z,Blocks.air,0);
                }
            }
            for (int z:new int[]{3,depth-2}) {
                int pedestal = width-1;
                pillar(pedestal,1,z,4,MilitaryMaterials.STEEL_PLATE,0);
                pillar(pedestal,5,z,6,Blocks.stained_hardened_clay,1);
                put(pedestal-1,4,z,Blocks.iron_bars,0);
                fill(center,6,z,pedestal,6,z,Blocks.stained_hardened_clay,1);
                put(center+1,5,z,Blocks.iron_bars,0);
            }
        }
    }

    private void light(int x,int z,int y) {
        pillar(x,y,z,y+2,Blocks.fence,0);
        put(x,y+3,z,Blocks.glowstone,0);
        put(x,y+4,z,Blocks.stone_slab,0);
    }
    private int wallMeta() { return wall == style.wall ? style.wallMeta : wall == Blocks.planks ? style.wood : 0; }
    private int trimMeta() { return trim == style.frame ? style.frameMeta : 0; }
    private int stair(int facing) { return SiteRoof.stairMetadata(new int[]{1,3,2,0}[facing],plot.rotation); }
    private int ladder(int facing) {
        int[] metadata = {2,5,3,4};
        return metadata[(plot.rotation+facing)&3];
    }
    private void furnishing(int x,int y,int z,Block block,int form,int turn) {
        put(x,y,z,block,(form<<2)|((turn+plot.rotation)&3));
    }
    private void pillar(int x,int y1,int z,int y2,Block block,int data) {
        fill(x,y1,z,x,y2,z,block,data);
    }
    private void fill(int x1,int y1,int z1,int x2,int y2,int z2,Block block,int data) {
        for (int y=y1;y<=y2;y++) for (int z=z1;z<=z2;z++) for (int x=x1;x<=x2;x++) put(x,y,z,block,data);
    }
    private void put(int x,int y,int z,Block block,int data) {
        if (x<0 || z<0 || x>width || z>depth || plot.y+y<0 || plot.y+y>=world.getActualHeight()) return;
        int[] p = plot.point(x,y,z);
        world.setBlock(p[0],p[1],p[2],block,data,2);
    }
    private static void mark(boolean[][] area,int left,int front,int right,int back,boolean filled) {
        for (int x=left;x<=right;x++) Arrays.fill(area[x],front,back+1,filled);
    }
    private static boolean inside(boolean[][] area,int x,int z) {
        return x>=0 && z>=0 && x<area.length && z<area[x].length && area[x][z];
    }
    private static boolean edge(boolean[][] area,int x,int z) {
        return !inside(area,x-1,z) || !inside(area,x+1,z) || !inside(area,x,z-1) || !inside(area,x,z+1);
    }
}
