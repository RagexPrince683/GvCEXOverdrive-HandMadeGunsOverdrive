package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A street plan owns the plots, their entrances and the destinations used by the settlement. */
final class UrbanDistrict {
    static final int MAX_RISE = 48;
    private static final int STREET = 4, WALK = 7;
    private static final int WHITE = 0, YELLOW = 4;
    private final MilitarySiteLayout site;
    private final Plan plan;
    private final List<Integer> activities = new ArrayList<>(), shelters = new ArrayList<>();
    private final int radius;

    private enum Use {
        APARTMENTS, TERRACE, MIXED, OFFICE, HOTEL, MARKET, FACTORY, WAREHOUSE, GARAGE, UTILITIES, ADMIN, SECURITY, BARRACKS
    }

    private enum Plan {
        HARBOR(11, Use.MIXED, Use.OFFICE, Use.HOTEL, Use.APARTMENTS, Use.MARKET, Use.UTILITIES, Use.WAREHOUSE, Use.SECURITY),
        RAIL(9, Use.FACTORY, Use.APARTMENTS, Use.WAREHOUSE, Use.ADMIN, Use.GARAGE, Use.UTILITIES, Use.TERRACE, Use.BARRACKS),
        CAPITAL(1, Use.ADMIN, Use.APARTMENTS, Use.BARRACKS, Use.SECURITY, Use.OFFICE, Use.TERRACE, Use.MARKET, Use.GARAGE),
        TRADE(12, Use.OFFICE, Use.MIXED, Use.GARAGE, Use.HOTEL, Use.WAREHOUSE, Use.MARKET, Use.SECURITY, Use.TERRACE),
        MARKET(13, Use.MARKET, Use.MIXED, Use.TERRACE, Use.WAREHOUSE),
        WORKS(8, Use.FACTORY, Use.ADMIN, Use.GARAGE, Use.APARTMENTS),
        OASIS(12, Use.MARKET, Use.HOTEL, Use.UTILITIES, Use.TERRACE),
        TERRACES(5, Use.TERRACE, Use.MIXED, Use.SECURITY, Use.GARAGE),
        SALVAGE(15, Use.WAREHOUSE, Use.GARAGE, Use.ADMIN, Use.UTILITIES);

        final int accent;
        final Use[] uses;

        Plan(int accent, Use... uses) {
            this.accent = accent;
            this.uses = uses;
        }
    }

    UrbanDistrict(MilitarySiteLayout site) {
        this.site = site;
        this.plan = Plan.valueOf(site.site.urbanPlan);
        radius = site.r;
    }

    static boolean supports(String plan, int width) {
        try {
            return width >= (Plan.valueOf(plan).uses.length == 8 ? 73 : 49);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return false;
        }
    }

    static boolean accessible(MilitarySiteLayout site) {
        for (int end : new int[]{-site.r, site.r}) {
            int lip = gateGrade(site, end);
            for (int x = -STREET; x <= STREET; x++) {
                if (Math.abs(site.surface(x, end) - lip) > 4) return false;
            }
        }
        return true;
    }

    static int gateGrade(MilitarySiteLayout site, int end) {
        return Math.max(-5, Math.min(5, site.surface(0, end)));
    }

    void build(Occupation post, Random random) {
        streets();
        for (int block = 0; block < 4; block++) {
            int side = (block & 1) == 0 ? -1 : 1;
            int depth = block < 2 ? -1 : 1;
            Use use = plan.uses[block];
            boolean city = plan.uses.length > 4;
            int edge = city ? 25 : radius - 4;
            plot(side, depth, 9, edge, use, city, random);
            if (city) plot(side, depth, 28, radius - 2, plan.uses[block + 4], false, random);
            addPoint(activities, side * 7, depth * (10 + block));
        }
        if (post != null) {
            post.entrance = site.point(0, gateGrade(site, -radius) + 1, -radius);
            post.rearEntrance = site.point(0, gateGrade(site, radius) + 1, radius);
            post.approach = site.turn;
            post.civilianActivities = activities.stream().mapToInt(Integer::intValue).toArray();
            post.civilianShelters = shelters.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    private void streets() {
        for (int i = -radius; i <= radius; i++) {
            int lip = Math.abs(i) > radius - 7 ? gateGrade(site, Integer.signum(i) * radius) : 0;
            int y = Integer.signum(lip) * Math.max(0, Math.abs(lip) - (radius - Math.abs(i)));
            for (int j = -WALK; j <= WALK; j++) {
                if (y != 0 && Math.abs(j) > STREET) {
                    site.put(j, 0, i, Blocks.stonebrick);
                    continue;
                }
                for (int cut = y + 1; cut <= 1; cut++) site.put(j, cut, i, Blocks.air);
                for (int fill = 0; fill < y; fill++) site.put(j, fill, i, Blocks.stonebrick);
                if (Math.abs(i) <= STREET && Math.abs(j) > STREET) pave(j, y, i, i, j);
                else pave(j, y, i, j, i);
                // The cross street ends at the parking and loading lanes inside the site.
                if (Math.abs(i) <= radius - 2 && Math.abs(i) > WALK) pave(i, 0, j, j, i);
            }
        }
        // Leave both traffic lanes clear around the small civic median.
        site.fill(-2, 0, -2, 2, 0, 2, Blocks.stonebrick);
        for (int x : new int[]{-6, 6}) {
            for (int z : new int[]{-radius + 6, -10, 10, radius - 6}) lamp(x, z);
            for (int z : new int[]{-6, 6}) lamp(x * 3, z);
        }
    }

    private void pave(int x, int y, int z, int across, int along) {
        int outer = Math.abs(across), distance = Math.abs(along);
        if (outer > STREET) {
            site.put(x, y, z, Blocks.stonebrick, outer == STREET + 1 ? 0 : 3);
        } else {
            int color = -1;
            if (distance > WALK + 2 && outer == STREET) color = WHITE;
            if (distance > WALK + 1 && across == 0 && Math.floorMod(along, 7) < 3) color = YELLOW;
            if ((distance == WALK + 1 || distance == WALK + 2) && across % 2 == 0) color = WHITE;
            site.put(x, y, z, color < 0 ? MilitaryMaterials.TREADWAY : Blocks.stained_hardened_clay, Math.max(0, color));
        }
    }

    private void lamp(int x, int z) {
        site.put(x, 1, z, Blocks.stonebrick);
        site.fill(x, 2, z, x, 5, z, Blocks.iron_bars);
        site.put(x, 6, z, Blocks.glowstone);
        site.put(x, 7, z, Blocks.stone_slab);
    }

    private void plot(int side, int depth, int inner, int outer, Use use, boolean primary, Random random) {
        int minX = side < 0 ? -outer : inner;
        int width = outer - inner + 1;
        int length = Math.min(radius - 11, primary ? 21 : 15);
        int stories = stories(use, primary, random);
        Lot lot = new Lot(minX, depth, width, length, use, stories);
        lot.build();
        addPoint(activities, lot.x + lot.center, depth * 7);
        if (use != Use.GARAGE) addPoint(shelters, lot.x + lot.center, depth * 10);
        int rear = 8 + length;
        if (rear + 3 < radius) {
            yard(lot, rear);
            int serviceX = side * (inner - 1);
            for (int z = WALK + 1; z < radius - 1; z++) {
                site.put(serviceX, 0, depth * z, MilitaryMaterials.TREADWAY);
                if (inner > 9) site.put(serviceX - side, 0, depth * z, MilitaryMaterials.TREADWAY);
            }
        }
    }

    private void yard(Lot lot, int rear) {
        for (int z = rear; z < radius - 1; z++) for (int rel = 0; rel < lot.width; rel++) {
            int x = lot.x + rel, pz = lot.direction * z;
            boolean parking = lot.industrial || lot.use == Use.OFFICE;
            boolean line = z % 4 == 0 && rel > lot.center;
            boolean planter = !parking && z >= rear + 2 && z < radius - 3 && (rel == 2 || rel == lot.width - 3);
            site.put(x, 0, pz, parking ? line ? Blocks.stained_hardened_clay : MilitaryMaterials.TREADWAY
                    : planter ? Blocks.grass : Blocks.stonebrick);
            if (planter && z % 3 != 0) site.put(x, 1, pz, Blocks.leaves, 4);
            if (!parking && z == rear + 2 && rel >= 3 && rel <= 4) site.put(x, 1, pz, Blocks.wooden_slab);
            if ((lot.use == Use.BARRACKS || lot.use == Use.SECURITY) && z == radius - 3 && Math.abs(rel - lot.center) > 2) {
                site.put(x, 1, pz, MilitaryMaterials.CONCRETE);
                site.put(x, 2, pz, Blocks.iron_bars);
            }
        }
    }

    private static int stories(Use use, boolean primary, Random random) {
        switch (use) {
            case OFFICE: return primary ? 7 + random.nextInt(2) : 3;
            case APARTMENTS: return primary ? 5 + random.nextInt(2) : 3;
            case HOTEL: return primary ? 5 : 3;
            case ADMIN: return primary ? 4 : 2;
            case MIXED: return primary ? 4 + random.nextInt(2) : 3;
            case SECURITY: case BARRACKS: case TERRACE: return 2;
            default: return 1;
        }
    }

    private void addPoint(List<Integer> points, int x, int z) {
        if (!site.get(x, 0, z).getMaterial().isSolid()
                || site.get(x, 1, z) != Blocks.air || site.get(x, 2, z) != Blocks.air) return;
        for (int coordinate : site.point(x, 1, z)) points.add(coordinate);
    }

    private final class Lot {
        final int x, direction, width, length, center, stories;
        final Use use;
        final Block wall, frame;
        final boolean industrial, tower;

        Lot(int x, int direction, int width, int length, Use use, int stories) {
            this.x = x;
            this.direction = direction;
            this.width = width;
            this.length = length;
            this.use = use;
            this.stories = stories;
            center = width / 2;
            industrial = use == Use.FACTORY || use == Use.WAREHOUSE || use == Use.GARAGE || use == Use.UTILITIES;
            tower = use == Use.OFFICE;
            wall = industrial ? Blocks.brick_block : plan == Plan.OASIS || use == Use.HOTEL ? Blocks.sandstone
                    : use == Use.TERRACE || use == Use.MARKET ? Blocks.brick_block : MilitaryMaterials.CONCRETE;
            frame = industrial ? MilitaryMaterials.CORRUGATED : tower || use == Use.ADMIN || use == Use.SECURITY
                    ? Blocks.stonebrick : MilitaryMaterials.CONCRETE;
        }

        void build() {
            for (int level = 0; level < stories; level++) {
                int y = level * 5;
                floor(y, level);
                envelope(y, level);
                furnish(y, level);
                stock(y + 1, level);
                if (stories > 1) stairs(y);
                if (inset(level) && !inset(level - 1)) ledge(y, width - 1, length - 1);
            }
            int roof = stories * 5;
            int endX = right(stories - 1), endZ = back(stories - 1);
            floor(roof, stories);
            ledge(roof, endX, endZ);
            if (stories > 1) {
                rect(1, roof + 1, 1, 1, roof + 3, 7, wall);
                rect(4, roof + 1, 1, 4, roof + 3, 7, wall);
                rect(1, roof + 1, 1, 4, roof + 3, 1, wall);
                rect(1, roof + 4, 1, 4, roof + 4, 7, frame);
            }
            if (stories > 1 && (use == Use.SECURITY || use == Use.ADMIN || use == Use.OFFICE)) {
                site.defensivePost(x + 5, roof + 1, direction * 15);
            }
            if (use == Use.FACTORY || use == Use.UTILITIES) {
                for (int bay = 1; bay + 3 < width - 5; bay += 5) {
                    rect(bay, roof + 1, 2, bay + 2, roof + 1, length - 3, frame);
                    rect(bay + 1, roof + 2, 2, bay + 1, roof + 2, length - 3, Blocks.stained_glass);
                    rect(bay + 2, roof + 2, 2, bay + 2, roof + 2, length - 3, frame);
                    rect(bay + 2, roof + 3, 2, bay + 3, roof + 3, length - 3, frame);
                }
                rect(width - 5, roof, length - 5, width - 4, roof + 6, length - 4, Blocks.brick_block);
                rect(width - 6, roof + 7, length - 6, width - 3, roof + 7, length - 3, frame);
            } else if (use == Use.GARAGE || use == Use.WAREHOUSE) {
                for (int band = 0; band < 3; band++) {
                    rect(1 + band * 2, roof + 1 + band, 0, endX - 1 - band * 2, roof + 1 + band, endZ, frame);
                }
            } else {
                rect(endX - 3, roof + 1, endZ - 3, endX - 1, roof + 2, endZ - 1, MilitaryMaterials.STEEL_PLATE);
            }
        }

        private boolean inset(int level) {
            return (tower || use == Use.HOTEL) && stories >= 5 && level >= 2
                    || use == Use.APARTMENTS && stories >= 5 && level >= stories - 1;
        }

        private int right(int level) { return inset(level) ? width - 4 : width - 1; }

        private int back(int level) { return inset(level) ? length - 5 : length - 1; }

        private void ledge(int y, int endX, int endZ) {
            rect(0, y + 1, 0, endX, y + 1, 0, frame);
            rect(0, y + 1, endZ, endX, y + 1, endZ, frame);
            rect(0, y + 1, 0, 0, y + 1, endZ, frame);
            rect(endX, y + 1, 0, endX, y + 1, endZ, frame);
        }

        private void floor(int y, int level) {
            Block tile = level == stories || industrial ? MilitaryMaterials.CONCRETE
                    : residential() && level > 0 ? Blocks.planks : Blocks.stone_slab;
            for (int a = 0; a <= right(level - 1); a++) for (int b = 0; b <= back(level - 1); b++) {
                // A moving entity still overlaps the previous tread while stepping up to the next one.
                if (level > 0 && a >= 2 && a <= 3 && b >= 3 && b <= 6) continue;
                if (tile == Blocks.stone_slab) put(a, y, b, Blocks.double_stone_slab, a == center ? 0 : 7);
                else put(a, y, b, tile);
            }
            if (level > 0) rect(1, y + 1, 3, 1, y + 1, 6, Blocks.iron_bars);
        }

        private void envelope(int y, int level) {
            int endX = right(level), endZ = back(level);
            for (int a = 0; a <= endX; a++) {
                facade(a, 0, a, endX, y, level);
                facade(a, endZ, a, endX, y, level);
            }
            for (int b = 1; b < endZ; b++) {
                facade(0, b, b, endZ, y, level);
                facade(endX, b, b, endZ, y, level);
            }
            if (level == 0 && !industrial) {
                boolean civic = use == Use.ADMIN || use == Use.SECURITY;
                int span = civic ? 4 : 2;
                rect(Math.max(1, center - span), y + 4, -2, Math.min(endX - 1, center + span), y + 4, 0, frame);
                if (civic) for (int a : new int[]{center - 3, center + 3}) rect(a, y + 1, -2, a, y + 3, -2, wall);
            }
            if (level == 0 && industrial) {
                int start = wideLoadingFront() ? 1 : center - 3;
                int end = wideLoadingFront() ? endX - 1 : center + 3;
                rect(start, y + 4, -2, end, y + 4, -1, MilitaryMaterials.STEEL_PLATE);
                for (int a = start; a <= end; a++) {
                    put(a, y, -1, Blocks.stained_hardened_clay, a % 3 == 0 ? YELLOW : WHITE);
                }
            }
            if (tower && inset(level)) {
                for (int a = 0; a <= endX; a += 5) {
                    rect(a, y + 1, -1, a, y + 5, -1, MilitaryMaterials.CONCRETE);
                }
            }
            if (residential() && level > 0 && level % 2 == 1) {
                rect(center - 2, y, -1, center + 2, y, -1, frame);
                rect(center - 2, y + 1, -1, center + 2, y + 1, -1, Blocks.iron_bars);
                rect(center, y + 1, 0, center, y + 2, 0, Blocks.air);
            }
        }

        private void facade(int a, int b, int bay, int end, int y, int level) {
            boolean front = b == 0;
            int column = industrial ? 6 : tower ? 5 : 4;
            boolean pier = bay == 0 || bay == end || bay % column == 0;
            for (int dy = 1; dy <= 4; dy++) {
                boolean doubleDoor = Math.abs(a - 3) <= 1 || Math.abs(a - (width - 4)) <= 1;
                boolean entry = level == 0 && ((front && (wideLoadingFront() ? doubleDoor : Math.abs(a - center) <= (industrial ? 2 : 1)
                        || use == Use.TERRACE && (a == 2 || a == width - 3)))
                        || b == length - 1 && Math.abs(a - center) <= 1);
                boolean terrace = inset(level) && !inset(level - 1) && a == right(level) && b == 8;
                if ((entry || terrace) && dy <= (industrial && front ? 4 : 3)) continue;
                Block block = pier ? frame : wall;
                if (!pier && (dy == 2 || dy == 3 && !industrial || dy == 4 && industrial)) {
                    block = plan == Plan.SALVAGE && (a + b) % 4 == 0 ? Blocks.air : Blocks.stained_glass;
                }
                if (tower && inset(level) && !pier && dy < 4) block = Blocks.stained_glass;
                if (block == Blocks.stained_glass) put(a, y + dy, b, block, tower ? 3 : industrial ? 8 : 0);
                else if (!pier && dy == 4 && (level == 0 || level % 3 == 0) && !industrial) {
                    put(a, y + dy, b, Blocks.stained_hardened_clay, plan.accent);
                } else if (block != Blocks.air) put(a, y + dy, b, block);
            }
        }

        private boolean wideLoadingFront() {
            return width >= 14 && (use == Use.FACTORY || use == Use.WAREHOUSE || use == Use.GARAGE);
        }

        private void stairs(int y) {
            int facing = site.stairFacing(direction < 0 ? 0 : 2);
            for (int step = 0; step < 5; step++) {
                for (int a = 2; a <= 3; a++) {
                    put(a, y + 1 + step, 2 + step, Blocks.stone_brick_stairs, facing);
                }
            }
        }

        private void furnish(int y, int level) {
            int far = right(level) - 1, rear = back(level) - 1;
            for (int b = 3; b <= rear; b += 5) {
                put(far, y + 4, b, Blocks.glowstone);
                if (b > 7) put(2, y + 4, b, Blocks.glowstone);
            }
            if (industrial) {
                for (int b = 4; b < rear; b += 4) {
                    put(2, y + 1, b, use == Use.WAREHOUSE ? Blocks.hay_block : Blocks.furnace);
                    put(3, y + 1, b, use == Use.UTILITIES ? Blocks.cauldron : Blocks.crafting_table);
                    put(far - 1, y + 1, b, MilitaryMaterials.STEEL_PLATE);
                    if (use == Use.FACTORY) put(far - 1, y + 2, b, Blocks.hopper);
                }
            } else if (use == Use.MARKET || use == Use.MIXED && level == 0) {
                for (int b = 4; b < rear - 1; b += 5) {
                    rect(far - 2, y + 1, b, far, y + 1, b, Blocks.wooden_slab);
                    put(far, y + 1, b + 1, Blocks.bookshelf);
                    if (b >= 8) rect(1, y + 1, b, 3, y + 1, b, Blocks.wooden_slab);
                }
            } else if (residential() || use == Use.BARRACKS) {
                int partition = Math.max(center + 1, 5);
                for (int b = 5; b < rear - 2; b += 5) {
                    rect(partition + 1, y + 1, b, far, y + 3, b, Blocks.planks);
                    int bed = ((direction < 0 ? 2 : 0) + site.turn) & 3;
                    put(far - 1, y + 1, b + 2, Blocks.bed, bed | 8);
                    put(far - 1, y + 1, b + 1, Blocks.bed, bed);
                    put(far, y + 1, b + 2, Blocks.bookshelf);
                    if (far - partition >= 3) put(partition, y + 1, b + 2, Blocks.wooden_slab);
                }
                if (use == Use.HOTEL && level == 0) rect(5, y + 1, 3, 7, y + 1, 3, Blocks.wooden_slab);
            } else {
                int desk = Math.max(5, far - 2);
                rect(desk, y + 1, 3, far, y + 1, 3, Blocks.wooden_slab);
                for (int b = 6; b < rear; b += 4) {
                    put(far, y + 1, b, level == 0 || level == stories - 1 ? Blocks.bookshelf : Blocks.planks);
                    put(far, y + 2, b, level == stories - 1 ? Blocks.bookshelf : Blocks.flower_pot);
                    if (desk < far) put(desk, y + 1, b + 1, Blocks.wooden_slab);
                }
                if (level > 0 && far >= 8) {
                    int middle = Math.max(7, rear / 2);
                    if (middle + 3 < rear) {
                        if (level == stories - 1 || use == Use.ADMIN && level == 1) {
                            rect(5, y + 1, middle, far - 1, y + 1, middle + 2, Blocks.wooden_slab);
                            for (int a = 5; a < far; a += 2) put(a, y + 1, middle - 1, Blocks.stone_brick_stairs, site.stairFacing(direction < 0 ? 0 : 2));
                        } else {
                            rect(5, y + 1, middle, far - 1, y + 2, middle, Blocks.stained_glass_pane);
                            rect(5, y + 1, middle + 2, 7, y + 1, middle + 2, Blocks.wooden_slab);
                        }
                    }
                }
            }
        }

        private void stock(int y, int level) {
            int top = stories - 1;
            if (level != 0 && level != top && !(stories >= 5 && level == 2)) return;
            MilitaryLoot.Role role;
            switch (use) {
                case ADMIN: role = level == top ? MilitaryLoot.Role.VALUABLES : MilitaryLoot.Role.TRADE; break;
                case OFFICE: role = level == top ? MilitaryLoot.Role.VALUABLES : MilitaryLoot.Role.TRADE; break;
                case MARKET: role = MilitaryLoot.Role.TRADE; break;
                case MIXED: role = level == 0 ? MilitaryLoot.Role.TRADE : MilitaryLoot.Role.HOUSEHOLD; break;
                case WAREHOUSE: case FACTORY: case UTILITIES: case GARAGE: role = MilitaryLoot.Role.INDUSTRIAL; break;
                case SECURITY: case BARRACKS:
                    role = site.site.classification == Occupation.Classification.SETTLEMENT ? MilitaryLoot.Role.SUPPLY
                            : use == Use.SECURITY ? MilitaryLoot.Role.ARMORY : MilitaryLoot.Role.BARRACKS;
                    break;
                default: role = MilitaryLoot.Role.HOUSEHOLD; break;
            }
            int wall = x + right(level) - 1;
            int rear = back(level) - 1;
            site.stockAlong(wall, y, direction * (8 + rear), wall, direction * (8 + Math.max(3, rear - 6)), 3, role);
            if (level == 0 && industrial && rear >= 11) {
                site.stockAlong(x + 1, y, direction * (8 + rear - 1), x + 1, direction * (8 + rear - 5),
                        1, MilitaryLoot.Role.SUPPLY);
            }
        }

        private boolean residential() {
            return use == Use.APARTMENTS || use == Use.TERRACE || use == Use.HOTEL || use == Use.MIXED;
        }

        private void rect(int a, int y, int b, int a2, int y2, int b2, Block block) {
            for (int u = a; u <= a2; u++) for (int v = b; v <= b2; v++) {
                for (int h = y; h <= y2; h++) put(u, h, v, block);
            }
        }

        private void put(int a, int y, int b, Block block) { put(a, y, b, block, 0); }

        private void put(int a, int y, int b, Block block, int meta) {
            site.put(x + a, y, direction * (8 + b), block, meta);
        }
    }
}
