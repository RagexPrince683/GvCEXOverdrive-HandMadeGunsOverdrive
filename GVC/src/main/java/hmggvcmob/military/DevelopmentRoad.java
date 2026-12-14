package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import java.util.*;

import static hmggvcmob.military.DistrictPlan.*;

/** Shared local and regional alignment, grading, bridge geometry and chunk-local writes. */
final class DevelopmentRoad {
    enum Class {
        PATH(1, 4, 20), RURAL(3, 6, 28), MILITARY(5, 8, 36), INDUSTRIAL(7, 10, 44), MAIN(7, 9, 48);
        final int width, earthwork, crossing;
        Class(int width, int earthwork, int crossing) {
            this.width = width; this.earthwork = earthwork; this.crossing = crossing;
        }
    }

    interface Survey { int column(int x, int z); }
    private static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1}, DZ = {0, 1, 0, -1, 1, 1, -1, -1};
    private static final int STRIDE = 4, LIMIT = 8192;
    final Class kind;
    // Block stations in travel order. Deck type and support cadence are fixed during grading.
    final int[] stations;
    private final Map<Long, List<Column>> sections = new LinkedHashMap<>();

    DevelopmentRoad(Class kind, int[] stations) {
        if (stations.length < 12 || stations.length > 4 * 4096 || stations.length % 4 != 0)
            throw new IllegalArgumentException("invalid road stations");
        this.kind = kind;
        this.stations = stations;
        Map<Long, Column> columns = new LinkedHashMap<>();
        for (int i = 4; i < stations.length - 4; i += 4) {
            if ((stations[i + 3] & 16) != 0) continue;
            raster(columns, i, stations[i] - stations[i - 4], stations[i + 1] - stations[i - 3]);
            if (stations[i + 4] != stations[i] + stations[i] - stations[i - 4]
                    || stations[i + 5] != stations[i + 1] + stations[i + 1] - stations[i - 3]) {
                raster(columns, i, stations[i + 4] - stations[i], stations[i + 5] - stations[i + 1]);
            }
        }
        for (Column c : columns.values()) sections.computeIfAbsent(key(c.x >> 4, c.z >> 4), k -> new ArrayList<>()).add(c);
    }

    private void raster(Map<Long, Column> columns, int i, int dx, int dz) {
        int half = kind.width / 2;
        for (int side = -half; side <= half; side++) {
            int x = stations[i] + side * dz, z = stations[i + 1] - side * dx;
            long pos = key(x, z);
            Column old = columns.get(pos);
            if (old == null || Math.abs(side) < old.side)
                columns.put(pos, new Column(x, z, stations[i + 2], Math.abs(side), stations[i + 3]));
        }
    }

    static int[] alignment(Survey survey, int x, int z, int tx, int tz, int margin, Class kind) {
        int gx = x + Math.round((tx - x) / (float) STRIDE) * STRIDE;
        int gz = z + Math.round((tz - z) / (float) STRIDE) * STRIDE;
        int minX = Math.min(x, gx) - margin, maxX = Math.max(x, gx) + margin;
        int minZ = Math.min(z, gz) - margin, maxZ = Math.max(z, gz) + margin;
        Map<Long, Node> best = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt((Node node) -> node.score)
                .thenComparingInt(node -> node.distance).thenComparingInt(node -> node.x).thenComparingInt(node -> node.z));
        Node root = new Node(x, z, survey.column(x, z), 0, 0, null, gx, gz);
        open.add(root);
        best.put(key(x, z), root);
        for (int visited = 0; visited < LIMIT && !open.isEmpty(); visited++) {
            Node at = open.poll();
            if (at != best.get(key(at.x, at.z))) continue;
            if (at.x == gx && at.z == gz) {
                List<Node> route = new ArrayList<>();
                for (Node node = at; node != null; node = node.parent) route.add(node);
                Collections.reverse(route);
                List<Integer> points = new ArrayList<>();
                points.add(x); points.add(z);
                for (Node node : route) extend(points, node.x, node.z);
                extend(points, tx, tz);
                return points.stream().mapToInt(Integer::intValue).toArray();
            }
            for (int d = 0; d < DX.length; d++) {
                int nx = at.x + DX[d] * STRIDE, nz = at.z + DZ[d] * STRIDE;
                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) continue;
                int cell = survey.column(nx, nz), middle = survey.column((at.x + nx) / 2, (at.z + nz) / 2);
                int wet = water(cell) == 0 ? 0 : at.wet + STRIDE;
                if (cell == 0 || middle == 0 || wet > kind.crossing || water(cell) > 18) continue;
                int rise = Math.abs(surface(cell) - surface(at.cell));
                int sideA = survey.column(nx + DZ[d] * (kind.width / 2), nz - DX[d] * (kind.width / 2));
                int sideB = survey.column(nx - DZ[d] * (kind.width / 2), nz + DX[d] * (kind.width / 2));
                if ((sideA == 0 || sideB == 0) && (nx != gx || nz != gz)) continue;
                int bend = at.parent == null || at.parent.x == at.x - DX[d] * STRIDE
                        && at.parent.z == at.z - DZ[d] * STRIDE ? 0 : 8;
                int cost = at.cost + (d < 4 ? 12 : 17) + rise * rise * 3 + bend + (water(cell) > 0 ? 9 + water(cell) : 0)
                        + Math.abs(surface(sideA) - surface(sideB)) * 2;
                long index = key(nx, nz);
                Node previous = best.get(index);
                if (previous != null && previous.cost <= cost) continue;
                Node next = new Node(nx, nz, cell, cost, wet, at, gx, gz);
                best.put(index, next);
                open.add(next);
            }
        }
        return null;
    }

    static void extend(List<Integer> points, int x, int z) {
        int px = points.get(points.size() - 2), pz = points.get(points.size() - 1);
        int dx = Math.abs(x - px), dz = Math.abs(z - pz), nextX = 1, nextZ = 1;
        while (px != x || pz != z) {
            if (px != x && (pz == z || nextX * dz <= nextZ * dx)) { px += Integer.signum(x - px); nextX += 2; }
            else { pz += Integer.signum(z - pz); nextZ += 2; }
            points.add(px); points.add(pz);
        }
    }

    static DevelopmentRoad grade(Class kind, int[] points, Survey survey, int start, int end) {
        int count = points.length / 2;
        if (count < 3 || count > 4096) return null;
        int[] heights = new int[count], waters = new int[count], deck = new int[count], grade = new int[count];
        int[] low = new int[count], high = new int[count];
        Arrays.fill(high, 248 * 4);
        for (int i = 0; i < count; i++) {
            int x = points[i * 2], z = points[i * 2 + 1];
            int cell = survey.column(x, z);
            if (cell == 0) return null;
            heights[i] = surface(cell);
            waters[i] = water(cell);
        }
        for (int i = 1; i < count - 1;) {
            if (waters[i] == 0) { i++; continue; }
            int first = i, level = 0;
            while (i < count - 1 && waters[i] > 0) { level = Math.max(level, heights[i]); i++; }
            int span = i - first;
            if (span > kind.crossing) return null;
            int style = span <= 3 && waters[first] <= 2 ? 1 : span <= 12 ? 2 : 3;
            for (int j = first; j < i; j++) {
                heights[j] = level + (style == 1 ? 1 : 2);
                deck[j] = style | ((j - first) % (style == 3 ? 10 : 5) == 0 ? 4 : 0);
            }
        }
        // Work in quarter-blocks so a vehicle route climbs at most one block per four stations.
        int rate = kind == Class.PATH ? 2 : 1;
        low[0] = high[0] = start * 4;
        low[count - 1] = high[count - 1] = end * 4;
        for (int i = 1; i < count - 1; i++) {
            int x = points[i * 2], z = points[i * 2 + 1];
            for (int direction : new int[]{-1, 1}) {
                int dx = points[(i + direction) * 2] - x, dz = points[(i + direction) * 2 + 1] - z;
                for (int side = -kind.width / 2; side <= kind.width / 2; side++) {
                    int cell = survey.column(x + dz * side, z - dx * side);
                    if (cell == 0) return null;
                    if (water(cell) > 0) low[i] = Math.max(low[i], (surface(cell) + 1) * 4);
                    if (deck[i] != 0) low[i] = Math.max(low[i], heights[i] * 4);
                    else {
                        low[i] = Math.max(low[i], (ground(cell) - kind.earthwork) * 4);
                        high[i] = Math.min(high[i], (ground(cell) + kind.earthwork) * 4);
                    }
                }
            }
        }
        for (int i = count - 2; i >= 0; i--) {
            low[i] = Math.max(low[i], low[i + 1] - rate);
            high[i] = Math.min(high[i], high[i + 1] + rate);
        }
        if (low[0] > high[0]) return null;
        grade[0] = low[0];
        for (int i = 1; i < count; i++) {
            int min = Math.max(low[i], grade[i - 1] - rate), max = Math.min(high[i], grade[i - 1] + rate);
            if (min > max) return null;
            int desired = (heights[i - 1] + heights[i] * 2 + heights[Math.min(i + 1, count - 1)]);
            grade[i] = Math.max(min, Math.min(max, desired));
        }
        int[] data = new int[points.length * 2];
        for (int i = 0; i < count; i++) {
            data[i * 4] = points[i * 2]; data[i * 4 + 1] = points[i * 2 + 1];
            data[i * 4 + 2] = (grade[i] + 2) / 4;
            data[i * 4 + 3] = deck[i];
        }
        DevelopmentRoad road = new DevelopmentRoad(kind, data);
        for (List<Column> part : road.sections.values()) for (Column c : part) {
            int cell = survey.column(c.x, c.z);
            if (!road.fits(c, cell, 255)) return null;
        }
        return road;
    }

    int[] alignment() {
        int[] points = new int[stations.length / 2];
        for (int i = 0; i < stations.length; i += 4) { points[i / 2] = stations[i]; points[i / 2 + 1] = stations[i + 1]; }
        return points;
    }

    Set<Long> chunks() { return sections.keySet(); }

    boolean touches(long chunk, Box footprint) {
        List<Column> columns = sections.get(chunk);
        if (columns == null) return false;
        for (Column c : columns) if (footprint.contains(c.x, c.z)) return true;
        return false;
    }

    boolean overlaps(SettlementFootprint footprint) {
        for (Map.Entry<Long, List<Column>> entry : sections.entrySet()) {
            long key = entry.getKey();
            int x = cx(key) << 4, z = cz(key) << 4;
            if (x > footprint.maxX || x + 15 < footprint.minX || z > footprint.maxZ || z + 15 < footprint.minZ) continue;
            for (Column c : entry.getValue()) if (c.x >= footprint.minX && c.x <= footprint.maxX
                    && c.z >= footprint.minZ && c.z <= footprint.maxZ) return true;
        }
        return false;
    }

    void chart(NBTTagList rows, int limit) {
        int first = 0;
        while (first < stations.length - 4) {
            if (rows.tagCount() >= limit) return;
            int i = first + 4;
            while (i < stations.length - 4 && i - first < 96 && approximates(first, i + 4)) i += 4;
            NBTTagCompound row = new NBTTagCompound();
            row.setIntArray("Ends", new int[]{stations[first], stations[first + 1], stations[i], stations[i + 1]});
            rows.appendTag(row);
            first = i;
        }
    }

    private boolean approximates(int first, int last) {
        int dx = stations[last] - stations[first], dz = stations[last + 1] - stations[first + 1];
        int squared = dx * dx + dz * dz;
        if (squared == 0) return false;
        for (int i = first + 4; i < last; i += 4) {
            int cross = dx * (stations[i + 1] - stations[first + 1]) - dz * (stations[i] - stations[first]);
            if (cross * cross > 2 * squared) return false;
        }
        return true;
    }

    int bridges() {
        int bridges = 0;
        for (int i = 3; i < stations.length; i += 4) if ((stations[i] & 3) != 0
                && (i == 3 || (stations[i - 4] & 3) == 0)) bridges++;
        return bridges;
    }

    private boolean fits(Column c, int cell, int height) {
        if (cell == 0 || c.y < 1 || c.y > height - 6) return false;
        if (water(cell) > 0 && (c.y <= surface(cell) || water(cell) > 18 || c.deck == 0 && water(cell) > 3)) return false;
        return c.deck != 0 || Math.abs(ground(cell) - c.y) <= kind.earthwork;
    }

    boolean place(World world, Chunk chunk, Survey survey) {
        List<Column> columns = sections.get(key(chunk.xPosition, chunk.zPosition));
        if (columns == null) return true;
        if (survey == null) {
            int[] sample = ModularSiteLayout.sample(world, chunk, 0);
            survey = (x, z) -> sample[(z & 15) * 16 + (x & 15)];
            for (Column c : columns) {
                int cell = survey.column(c.x, c.z);
                if (!fits(c, cell, world.getActualHeight()) || !clearance(world, chunk, c, cell)) return false;
            }
        }
        for (Column c : columns) {
            int cell = survey.column(c.x, c.z);
            if (cell != 0) build(world, chunk, c, cell);
        }
        return true;
    }

    private static boolean clearance(World world, Chunk chunk, Column c, int cell) {
        for (int y = Math.max(1, Math.min(c.y, ground(cell))); y <= c.y + 4; y++) {
            Block at = chunk.getBlock(c.x & 15, y, c.z & 15);
            if (at.hasTileEntity(chunk.getBlockMetadata(c.x & 15, y, c.z & 15))) return false;
            if (at.getMaterial() == net.minecraft.block.material.Material.lava || at == Blocks.bedrock) return false;
            if (y <= ground(cell) && !natural(at) && !MilitarySiteLayout.vegetation(world, c.x, y, c.z, at)) return false;
        }
        return true;
    }

    private static boolean natural(Block block) {
        return block == Blocks.stone || block == Blocks.dirt || block == Blocks.grass || block == Blocks.sand
                || block == Blocks.gravel || block == Blocks.sandstone || block == Blocks.clay || block == Blocks.air
                || block == Blocks.hardened_clay || block == Blocks.stained_hardened_clay || block == Blocks.mycelium
                || block == Blocks.snow || block == Blocks.ice || block == Blocks.netherrack || block == Blocks.bedrock;
    }

    private void build(World world, Chunk chunk, Column c, int cell) {
        int base = ground(cell), top = Math.min(world.getActualHeight() - 1, c.y + 4);
        for (int y = c.y + 1; y <= top; y++) {
            Block at = chunk.getBlock(c.x & 15, y, c.z & 15);
            if (at != Blocks.air && (y <= base && natural(at) || at.getMaterial().isLiquid()
                    || MilitarySiteLayout.vegetation(world, c.x, y, c.z, at)))
                world.setBlock(c.x, y, c.z, Blocks.air, 0, 2);
        }
        boolean edge = c.side == kind.width / 2 && kind.width > 1;
        boolean bridged = c.deck != 0 || water(cell) > 0;
        if (!bridged || (c.deck & 3) > 1 && (c.deck & 4) != 0 && (edge || c.side == 0)) {
            for (int y = base + 1; y < c.y; y++) world.setBlock(c.x, y, c.z, Blocks.stonebrick, 0, 2);
        }
        Block surface = bridged ? (kind == Class.PATH || kind == Class.RURAL || kind == Class.MILITARY
                ? Blocks.planks : Blocks.stonebrick) : kind == Class.PATH || kind == Class.RURAL ? Blocks.gravel
                : kind == Class.MILITARY ? Blocks.cobblestone : edge ? Blocks.stonebrick : Blocks.stained_hardened_clay;
        world.setBlock(c.x, c.y, c.z, surface, surface == Blocks.stained_hardened_clay ? 15 : 0, 2);
        if (bridged && edge && kind.width >= 5) world.setBlock(c.x, c.y + 1, c.z,
                kind == Class.MILITARY ? Blocks.fence : Blocks.iron_bars, 0, 2);
    }

    private static final class Column {
        final int x, z, y, side, deck;
        Column(int x, int z, int y, int side, int deck) { this.x = x; this.z = z; this.y = y; this.side = side; this.deck = deck; }
    }

    private static final class Node {
        final int x, z, cell, cost, wet, distance, score;
        final Node parent;
        Node(int x, int z, int cell, int cost, int wet, Node parent, int tx, int tz) {
            this.x = x; this.z = z; this.cell = cell; this.cost = cost; this.wet = wet; this.parent = parent;
            int dx = Math.abs(x - tx), dz = Math.abs(z - tz);
            distance = dx + dz;
            score = cost + Math.max(dx, dz) * 3 + Math.min(dx, dz);
        }
    }
}
