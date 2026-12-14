package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Placement;

/** Terrain survey, building sites and streets use chunk-local coordinates. */
final class ModularSiteLayout {
    static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};
    static final int HUB = 3;
    private static final int SIDE = 16;
    private static final int MISSING = 0;

    private ModularSiteLayout() {}

    static int[] sample(World world, Chunk chunk, int rotation) {
        int[] cells = new int[256];
        for (int z = 0; z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            int bx = x(x, z, rotation), bz = z(x, z, rotation);
            int top = Math.min(world.getActualHeight() - 1, chunk.getHeightValue(bx, bz));
            int y = top;
            Block block = chunk.getBlock(bx, y, bz);
            while (y > 0 && MilitarySiteLayout.vegetation(world, (chunk.xPosition << 4) + bx, y,
                    (chunk.zPosition << 4) + bz, block)) block = chunk.getBlock(bx, --y, bz);
            int water = 0;
            while (y > 0 && block.getMaterial() == Material.water) { water++; block = chunk.getBlock(bx, --y, bz); }
            BiomeGenBase biome = world.getWorldChunkManager().getBiomeGenAt((chunk.xPosition << 4) + bx, (chunk.zPosition << 4) + bz);
            if (y < 1 || !MilitarySiteLayout.natural(block, biome) || water > 24) continue;
            cells[index(x, z)] = y | water << 8 | top << 16;
        }
        return cells;
    }

    static int[] rotateSurvey(int[] raw, int rotation) {
        if (rotation == 0) return raw;
        int[] result = new int[raw.length];
        for (int z = 0; z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            result[index(x, z)] = raw[index(x(x, z, rotation), z(x, z, rotation))];
        }
        return result;
    }

    static boolean compatible(int[] survey, Placement building, int cx, int cz, int rotation, int[] routes,
                              int[] lengths, int adaptation, boolean broad, boolean objective) {
        int inverse = -rotation & 3;
        for (int v = 0; v < building.depth; v++) for (int u = 0; u < building.width; u++) {
            int[] pt = building.point(u, 0, v);
            if ((pt[0] >> 4) != cx || (pt[2] >> 4) != cz) return false;
            int localX = pt[0] & 15, localZ = pt[2] & 15;
            int cell = survey[index(x(localX, localZ, inverse), z(localX, localZ, inverse))];
            int tolerance = building.family.runway() ? Math.min(2, adaptation) : adaptation;
            if (cell == MISSING || !building.family.water() && water(cell) > 0
                    || Math.abs(surface(cell) - building.y) > tolerance) return false;
        }
        int halfWidth = broad ? 1 : 0;
        for (int dir = 0; dir < 4; dir++) for (int step = 0; step <= lengths[dir]; step++) {
            int y = routes[dir * 16 + step];
            for (int off = -halfWidth; off <= halfWidth; off++) {
                int cell = survey[index(HUB + step * DX[dir] + off * DZ[dir], HUB + step * DZ[dir] + off * DX[dir])];
                if (cell == MISSING || water(cell) > 3 || (water(cell) > 0 && y <= surface(cell))
                        || Math.abs(surface(cell) - y) > adaptation) return false;
            }
        }
        if (objective) for (int z = 1; z <= HUB; z++) for (int x = 1; x <= HUB; x++) {
            int cell = survey[index(x, z)];
            if (cell == MISSING || water(cell) != 0 || Math.abs(surface(cell) - routes[0]) > adaptation) return false;
        }
        return true;
    }

    static Placement placement(int cx, int cz, int rotation, int floor, Family family, int variant, boolean west, boolean revised) {
        if (family.runway()) {
            int shoulder = revised ? 1 : 5;
            return new Placement((cx << 4) + x(shoulder, 0, rotation), floor, (cz << 4) + z(shoulder, 0, rotation),
                    rotation, revised ? SIDE - shoulder : family.width, SIDE, family, variant);
        }
        int u = 5 + (10 - family.width) / 2;
        int v = 5 + (10 - family.width) / 2;
        if (west) v += family.width - 1;
        else v = 5;
        if (west) u = 5;
        return new Placement((cx << 4) + x(u, v, rotation), floor, (cz << 4) + z(u, v, rotation),
                (rotation + (west ? 3 : 0)) & 3, family.width, family.depth, family, variant);
    }

    static int grade(int[] survey, Family family, boolean west, int adaptation, int worldHeight) {
        int[] heights = new int[family.width * family.depth];
        int count = 0, wet = 0, shore = -1;
        int origin = 5 + (10 - family.width) / 2;
        for (int z = 0; z < family.depth; z++) for (int x = 0; x < family.width; x++) {
            int cell = survey[index(west ? 5 + z : origin + x, west ? origin + family.width - 1 - x : 5 + z)];
            if (cell == MISSING) return -1;
            int water = water(cell);
            if (water != 0) {
                if (!family.water() || z <= 1 && water > 1) return -1;
                wet++;
                if (shore < 0) shore = surface(cell);
                if (shore != surface(cell)) return -1;
            }
            heights[count++] = surface(cell);
        }
        if (family.water() && wet < (family == Family.NAVAL_DOCK ? count / 2 : count / 4)) return -1;
        Arrays.sort(heights);
        int floor = family.water() ? shore + 1 : heights[count / 2];
        int tolerance = family.aircraft() || family.parking() ? Math.min(2, adaptation) : adaptation;
        if (floor - heights[0] > tolerance || heights[count - 1] - floor > tolerance || floor + family.height() >= worldHeight) return -1;
        if ((family == Family.TRENCH || family == Family.COVERED_TRENCH) && floor < 4) return -1;
        return floor;
    }

    static int[] runwayRange(int[] survey, Family family, boolean revised) {
        int low = 1, high = 245;
        int shoulder = revised ? 1 : 5;
        int edge = revised ? SIDE : 5 + family.width;
        for (int z = 0; z < SIDE; z++) for (int x = shoulder; x < edge; x++) {
            int cell = survey[index(x, z)];
            if (cell == MISSING || water(cell) != 0) return new int[]{1, 0};
            low = Math.max(low, surface(cell) - 2);
            high = Math.min(high, surface(cell) + 2);
        }
        return new int[]{low, high};
    }

    /** A route is recorded as four lanes beginning at the shared intersection. */
    static int[] routes(int[] survey, Placement building, boolean west, int[] fixedEnd, int[] lengths, int adaptation, boolean broad) {
        int[] result = new int[64];
        int hub = surface(survey[index(HUB, HUB)]);
        if (hub == 0) return null;
        for (int attempt = 0; attempt <= adaptation * 2; attempt++) {
            int grade = hub + (attempt + 1) / 2 * (attempt % 2 == 0 ? -1 : 1);
            if (grade < 1) continue;
            boolean fits = true;
            for (int direction = 0; direction < 4 && fits; direction++) {
                int door = 5 + (10 - building.width) / 2 + building.width / 2 - HUB;
                if (west) door = 5 + (10 - building.width) / 2 + building.width - 1 - building.width / 2 - HUB;
                int connection = building.family.runway() ? (direction == 1 ? 1 : -1)
                        : direction == (west ? 2 : 1) ? door : -1;
                fits = lane(survey, result, direction, lengths[direction], grade, fixedEnd[direction], connection,
                        building.y, adaptation, broad ? 1 : 0);
            }
            if (fits) return result;
        }
        return null;
    }

    private static boolean lane(int[] survey, int[] routes, int direction, int length, int start, int end,
                                int connection, int floor, int adaptation, int halfWidth) {
        // Dynamic programming minimizes earthwork and forces adjacent steps to differ by at most one block.
        int limit = length + 1, range = 2 * length + 1;
        int[][] costs = new int[limit][range];
        int[][] previous = new int[limit][range];
        for (int i = 0; i < limit; i++) Arrays.fill(costs[i], Integer.MAX_VALUE);
        for (int step = 0; step <= length; step++) {
            int x = HUB + step * DX[direction], z = HUB + step * DZ[direction];
            for (int dy = -step; dy <= step; dy++) {
                int y = start + dy, slot = dy + length;
                if (y <= 0 || y >= 247 || connection == step && Math.abs(y - floor) > 1 || step == length && end >= 0 && y != end) continue;
                int cost = 0;
                for (int off = -halfWidth; off <= halfWidth; off++) {
                    int cell = survey[index(x + off * DZ[direction], z + off * DX[direction])];
                    int delta = Math.abs(y - surface(cell));
                    if (cell == MISSING || water(cell) > 3 || delta > adaptation || water(cell) > 0 && y <= surface(cell)) {
                        cost = -1;
                        break;
                    }
                    cost += delta;
                }
                if (cost < 0) continue;
                if (step == 0) { costs[step][slot] = cost; continue; }
                for (int prior = Math.max(0, slot - 1); prior <= Math.min(range - 1, slot + 1); prior++) {
                    if (costs[step - 1][prior] == Integer.MAX_VALUE) continue;
                    int path = costs[step - 1][prior] + cost + Math.abs(slot - prior);
                    if (path < costs[step][slot]) { costs[step][slot] = path; previous[step][slot] = prior; }
                }
            }
        }
        int best = 0;
        for (int i = 1; i < range; i++) if (costs[length][i] < costs[length][best]) best = i;
        if (costs[length][best] == Integer.MAX_VALUE) return false;
        for (int i = length; i >= 0; i--) {
            routes[direction * 16 + i] = start + best - length;
            best = previous[i][best];
        }
        return true;
    }

    static int[] point(int cx, int cz, int rotation, int x, int y, int z) {
        return new int[]{(cx << 4) + x(x, z, rotation), y, (cz << 4) + z(x, z, rotation)};
    }

    static void prepare(World world, Chunk chunk, int rotation, int[] survey, Placement building, ModularBuildings.Style style) {
        for (int v = 0; v < building.depth; v++) for (int u = 0; u < building.width; u++) {
            int[] pt = building.point(u, 0, v);
            int localX = pt[0] & 15, localZ = pt[2] & 15;
            int cell = survey[index(x(localX, localZ, -rotation & 3), z(localX, localZ, -rotation & 3))];
            if (water(cell) > 0 && building.family.water()) {
                boolean pier = (u == 1 || u == building.width - 2) && v % 3 == 1;
                if (pier) for (int y = ground(cell) + 1; y < pt[1]; y++) set(world, pt, y, Blocks.log, style.wood);
                set(world, pt, pt[1], Blocks.planks, style.wood);
            } else gradeColumn(world, chunk, cell, pt, style.frame, style.frameMeta, style.frame, style.frameMeta,
                    building.family.runway() ? 9 : building.family.height());
        }
    }

    static void road(World world, Chunk chunk, int rotation, int[] survey, int[] routes, int[] lengths,
                     Placement building, boolean broad, Block paving, boolean military, boolean walls, boolean root, boolean revised) {
        if (revised && building.family.runway()) return;
        int halfWidth = broad ? 1 : 0;
        int cx = chunk.xPosition, cz = chunk.zPosition;
        for (int dir = 0; dir < 4; dir++) for (int step = 0; step <= lengths[dir]; step++) {
            int level = routes[dir * 16 + step];
            for (int off = -halfWidth; off <= halfWidth; off++) {
                int px = HUB + step * DX[dir] + off * DZ[dir], pz = HUB + step * DZ[dir] + off * DX[dir];
                int cell = survey[index(px, pz)];
                int[] pt = point(cx, cz, rotation, px, level, pz);
                Block road = water(cell) > 0 ? Blocks.planks : paving;
                int stripe = revised && road == ArchitectureMaterials.ASPHALT && broad && !military && step == 2
                        ? 3 + ((dir + rotation) & 1) : 0;
                gradeColumn(world, chunk, cell, pt, Blocks.stonebrick, 0, road, stripe, broad ? 4 : 3);
                if (revised && broad && off != 0 && step >= 3) {
                    finishVerge(world, chunk, rotation, survey, building, road, military,
                            px + off * DZ[dir], pz + off * DX[dir], level, step);
                }
            }
        }
        int[] entry = building.entrance();
        int dx = MilitarySiteLayout.rotateX(building.family.runway() ? -1 : 0, building.family.runway() ? 0 : -1, building.rotation);
        int dz = MilitarySiteLayout.rotateZ(building.family.runway() ? -1 : 0, building.family.runway() ? 0 : -1, building.rotation);
        int[] landing = {entry[0] + dx, entry[1] - 1, entry[2] + dz};
        int x = landing[0] & 15, z = landing[2] & 15;
        int cell = survey[index(x(x, z, -rotation & 3), z(x, z, -rotation & 3))];
        if (!broad) gradeColumn(world, chunk, cell, landing, Blocks.stonebrick, 0, paving, 0, 3);
        if (walls) {
            int depth = building.depth;
            for (int i = 1; i < building.width - 1; i++) {
                int[] pt = building.point(i, 1, depth - 1);
                if (building.family.parking() || building.family.aircraft() || building.family.water()) break;
                // Place breastworks along open yards and leave the street and every building entrance clear.
                if (!world.isAirBlock(pt[0], pt[1], pt[2])) continue;
                if (military) set(world, pt, pt[1], i % 3 == 0 ? MilitaryMaterials.SANDBAGS : Blocks.iron_bars, 0);
                else if (building.family == Family.FIELD || building.family == Family.PARK) set(world, pt, pt[1], Blocks.fence, 0);
            }
            if (military && !building.family.aircraft() && !building.family.water()) {
                if (lengths[1] < edge(1)) boundary(world, chunk, rotation, survey, building, 1);
                if (lengths[2] < edge(2)) boundary(world, chunk, rotation, survey, building, 2);
            }
        }
        if (root) {
            int y = routes[0];
            for (int pz = 1; pz <= 3; pz++) for (int px = 1; px <= 3; px++) {
                int data = survey[index(px, pz)];
                gradeColumn(world, chunk, data, point(cx, cz, rotation, px, y, pz), Blocks.stonebrick, 0, Blocks.stonebrick, 0, 3);
            }
        }
    }

    private static void finishVerge(World world, Chunk chunk, int rotation, int[] survey, Placement building,
                                    Block road, boolean military, int x, int z, int level, int step) {
        if (x < 0 || x >= SIDE || z < 0 || z >= SIDE) return;
        int sample = survey[index(x,z)];
        if (sample == MISSING || water(sample) != 0 || Math.abs(surface(sample) - level) > 1) return;
        int[] point = point(chunk.xPosition, chunk.zPosition, rotation, x, level, z);
        if (building.bounds(0).contains(point[0], Math.max(level,building.y), point[2])) return;
        if (!military && road == ArchitectureMaterials.ASPHALT) {
            gradeColumn(world, chunk, sample, point, Blocks.stonebrick, 0, ArchitectureMaterials.TILE, 0, 3);
            if (step == 7 && (x == 1 || z == 1)) {
                set(world, point, level + 1, Blocks.fence, 0);
                set(world, point, level + 2, Blocks.fence, 0);
                set(world, point, level + 3, Blocks.glowstone, 0);
            }
        } else {
            int ground = surface(sample);
            for (int y = ground + 1; y <= ground + 3 && y < world.getActualHeight(); y++) {
                Block current = chunk.getBlock(point[0] & 15,y,point[2] & 15);
                if (MilitarySiteLayout.vegetation(current)) set(world,point,y,Blocks.air,0);
            }
        }
    }

    private static void boundary(World world, Chunk chunk, int rotation, int[] survey, Placement building, int direction) {
        SettlementFootprint bounds = building.bounds(0);
        for (int step = 7; step <= 14; step++) {
            int x = direction == 1 ? 15 : step, z = direction == 1 ? step : 15;
            int cell = survey[index(x, z)], y = surface(cell) + 1;
            if (ground(cell) == 0 || water(cell) != 0 || y > 246) continue;
            int[] pt = point(chunk.xPosition, chunk.zPosition, rotation, x, y, z);
            if (bounds.contains(pt[0], y, pt[2]) || !world.isAirBlock(pt[0], y, pt[2])) continue;
            boolean fieldworks = building.family == Family.TRENCH || building.family == Family.COVERED_TRENCH
                    || building.family == Family.BUNKER || building.family == Family.AMMUNITION_BUNKER;
            set(world, pt, y, fieldworks ? MilitaryMaterials.SANDBAGS : Blocks.iron_bars, 0);
            if (step % 4 == 0 && world.isAirBlock(pt[0], y + 1, pt[2])) {
                set(world, pt, y + 1, fieldworks ? MilitaryMaterials.BARBED_WIRE : Blocks.iron_bars, 0);
            }
        }
    }

    private static void gradeColumn(World world, Chunk chunk, int cell, int[] pos, Block foundation, int foundationMeta,
                                    Block cover, int meta, int clearance) {
        int floor = pos[1];
        for (int y = ground(cell) + 1; y < floor; y++) set(world, pos, y, foundation, foundationMeta);
        int top = Math.min(world.getActualHeight() - 1, Math.max(floor + clearance, (cell >>> 16) & 255));
        for (int y = floor + 1; y <= top; y++) {
            Block block = chunk.getBlock(pos[0] & 15, y, pos[2] & 15);
            if (block == Blocks.air) continue;
            if (y <= surface(cell) || MilitarySiteLayout.vegetation(block) || block.getMaterial() == Material.water) {
                set(world, pos, y, Blocks.air, 0);
            }
        }
        set(world, pos, floor, cover, meta);
    }

    static List<SettlementFootprint> roadBounds(int cx, int cz, int rotation, int[] routes, int[] lengths, boolean broad) {
        List<SettlementFootprint> result = new ArrayList<>();
        int width = broad ? 1 : 0;
        for (int d = 0; d < 4; d++) for (int i = 0; i <= lengths[d]; i++) {
            int x = HUB + i * DX[d], z = HUB + i * DZ[d], y = routes[d * 16 + i];
            if (i == 0 && d > 0) continue;
            int[] a = point(cx, cz, rotation, x - width * DZ[d], y, z - width * DX[d]);
            int[] b = point(cx, cz, rotation, x + width * DZ[d], y, z + width * DX[d]);
            result.add(new SettlementFootprint(Math.min(a[0], b[0]), y, Math.min(a[2], b[2]),
                    Math.max(a[0], b[0]), y + 3, Math.max(a[2], b[2])));
        }
        return result;
    }

    static int edge(int dir) { return dir == 0 || dir == 3 ? HUB : 15 - HUB; }
    static int opposite(int dir) { return (dir + 2) & 3; }
    static int index(int x, int z) { return z * 16 + x; }
    static int surface(int cell) { return ground(cell) + water(cell); }
    private static int ground(int cell) { return cell & 255; }
    private static int water(int cell) { return (cell >>> 8) & 255; }
    private static int x(int x, int z, int t) { return t == 1 ? 15 - z : t == 2 ? 15 - x : t == 3 ? z : x; }
    private static int z(int x, int z, int t) { return t == 1 ? x : t == 2 ? 15 - z : t == 3 ? 15 - x : z; }
    private static void set(World world, int[] pos, int y, Block block, int meta) { world.setBlock(pos[0], y, pos[2], block, meta, 2); }
}
