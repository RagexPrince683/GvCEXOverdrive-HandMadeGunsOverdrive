package hmggvcmob.military;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Shared geometry for a chart raster. Zero cells carry no territory. */
public final class PoliticalGeometry {
    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};

    private PoliticalGeometry() {}

    public static List<Component> components(int[] cells, int width) {
        int height = height(cells, width);
        List<Component> result = new ArrayList<>();
        boolean[] visited = new boolean[cells.length];
        int[] queue = new int[cells.length], boundary = new int[cells.length], distance = new int[cells.length];
        int[] edgeMasks = new int[(width + 1) * (height + 1)];
        Arrays.fill(distance, -1);
        for (int seed = 0; seed < cells.length; seed++) {
            int value = cells[seed];
            if (value == 0 || visited[seed]) continue;
            List<Integer> corners = new ArrayList<>();
            int size = 1, edges = 0, sumX = 0, sumZ = 0;
            int minX = width, minZ = height, maxX = 0, maxZ = 0;
            queue[0] = seed;
            visited[seed] = true;
            for (int read = 0; read < size; read++) {
                int cell = queue[read], x = cell % width, z = cell / width;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
                sumX += x;
                sumZ += z;
                boolean exterior = false;
                for (int side = 0; side < 4; side++) {
                    // Walk the top, right, bottom and left boundary with the interior on the right.
                    int facing = (side + 3) & 3;
                    int next = neighbor(x, z, facing, width, height);
                    if (next < 0 || cells[next] != value) {
                        exterior = true;
                        int cornerX = x + (side == 1 || side == 2 ? 1 : 0);
                        int cornerZ = z + (side >= 2 ? 1 : 0);
                        int corner = cornerZ * (width + 1) + cornerX;
                        if (edgeMasks[corner] == 0) corners.add(corner);
                        edgeMasks[corner] |= 1 << side;
                    } else if (!visited[next]) {
                        visited[next] = true;
                        queue[size++] = next;
                    }
                }
                if (exterior) {
                    distance[cell] = 0;
                    boundary[edges++] = cell;
                }
            }
            int anchor = anchor(cells, width, height, value, distance, boundary, edges, sumX / (double)size, sumZ / (double)size);
            List<int[]> rings = trace(edgeMasks, corners, width + 1);
            result.add(new Component(value, size, anchor % width, anchor / width, minX, minZ, maxX, maxZ, rings));
        }
        result.sort(Comparator.comparingInt((Component area) -> area.size).reversed());
        return result;
    }

    private static int anchor(int[] cells, int width, int height, int value, int[] distance, int[] queue,
                              int size, double centerX, double centerZ) {
        int best = queue[0];
        double bestOffset = Double.POSITIVE_INFINITY;
        for (int read = 0; read < size; read++) {
            int cell = queue[read], x = cell % width, z = cell / width;
            double offset = (x - centerX) * (x - centerX) + (z - centerZ) * (z - centerZ);
            if (distance[cell] > distance[best] || distance[cell] == distance[best] && offset < bestOffset) {
                best = cell;
                bestOffset = offset;
            }
            for (int direction = 0; direction < 4; direction++) {
                int next = neighbor(x, z, direction, width, height);
                if (next >= 0 && cells[next] == value && distance[next] < 0) {
                    distance[next] = distance[cell] + 1;
                    queue[size++] = next;
                }
            }
        }
        return best;
    }

    private static List<int[]> trace(int[] masks, List<Integer> corners, int stride) {
        List<int[]> rings = new ArrayList<>();
        for (int start : corners) while (masks[start] != 0) {
            int corner = start, direction = Integer.numberOfTrailingZeros(masks[start]);
            int firstDirection = direction, lastDirection = direction;
            List<Integer> points = new ArrayList<>();
            do {
                if (points.isEmpty() || direction != lastDirection) points.add(corner);
                masks[corner] &= ~(1 << direction);
                lastDirection = direction;
                corner += DX[direction] + DZ[direction] * stride;
                if (corner != start) {
                    int right = (direction + 1) & 3, left = (direction + 3) & 3;
                    if ((masks[corner] & 1 << right) != 0) direction = right;
                    else if ((masks[corner] & 1 << direction) == 0) direction = left;
                    if ((masks[corner] & 1 << direction) == 0) throw new IllegalStateException("Open territorial boundary");
                }
            } while (corner != start);
            int from = firstDirection == lastDirection ? 1 : 0;
            int[] ring = new int[(points.size() - from) * 2];
            for (int index = from; index < points.size(); index++) {
                int point = points.get(index), slot = (index - from) * 2;
                ring[slot] = point % stride;
                ring[slot + 1] = point / stride;
            }
            rings.add(ring);
        }
        rings.sort(Comparator.comparingInt((int[] ring) -> Math.abs(signedDoubleArea(ring))).reversed());
        return rings;
    }

    public static int signedDoubleArea(int[] ring) {
        int sum = 0;
        for (int at = 0; at < ring.length; at += 2) {
            int next = (at + 2) % ring.length;
            sum += ring[at] * ring[next + 1] - ring[next] * ring[at + 1];
        }
        return sum;
    }

    public static List<Rectangle> rectangles(int[] cells, int width) {
        int height = height(cells, width);
        int[] remaining = cells.clone();
        List<Rectangle> result = new ArrayList<>();
        for (int z = 0; z < height; z++) for (int x = 0; x < width; x++) {
            int start = z * width + x, value = remaining[start];
            if (value == 0) continue;
            int across = 1, down = 1;
            while (x + across < width && remaining[start + across] == value) across++;
            outer: while (z + down < height) {
                for (int offset = 0; offset < across; offset++) {
                    if (remaining[start + down * width + offset] != value) break outer;
                }
                down++;
            }
            for (int row = 0; row < down; row++) Arrays.fill(remaining, start + row * width, start + row * width + across, 0);
            result.add(new Rectangle(value, x, z, across, down));
        }
        return result;
    }

    public static List<Border> borders(int[] regions, int[] sovereignty, int width) {
        int height = height(regions, width);
        if (sovereignty.length != regions.length) throw new IllegalArgumentException("Chart sizes differ");
        List<Border> result = new ArrayList<>();
        for (int z = 1; z < height; z++) {
            int x = 0;
            while (x < width) {
                int kind = seam(regions, sovereignty, z * width + x, (z - 1) * width + x), end = x + 1;
                if (kind != 0) {
                    while (end < width && kind == seam(regions, sovereignty, z * width + end, (z - 1) * width + end)) end++;
                    result.add(new Border(x, z, end, z, kind == 2));
                }
                x = end;
            }
        }
        for (int x = 1; x < width; x++) {
            int z = 0;
            while (z < height) {
                int kind = seam(regions, sovereignty, z * width + x, z * width + x - 1), end = z + 1;
                if (kind != 0) {
                    while (end < height && kind == seam(regions, sovereignty, end * width + x, end * width + x - 1)) end++;
                    result.add(new Border(x, z, x, end, kind == 2));
                }
                z = end;
            }
        }
        return result;
    }

    private static int seam(int[] regions, int[] sovereignty, int first, int second) {
        if (regions[first] == 0 || regions[second] == 0) return 0;
        if (sovereignty[first] != sovereignty[second]) return 2;
        return regions[first] == regions[second] ? 0 : 1;
    }

    private static int neighbor(int x, int z, int direction, int width, int height) {
        int nx = x + DX[direction], nz = z + DZ[direction];
        return nx >= 0 && nx < width && nz >= 0 && nz < height ? nz * width + nx : -1;
    }

    private static int height(int[] cells, int width) {
        if (width <= 0 || cells.length % width != 0) throw new IllegalArgumentException("Invalid chart width");
        return cells.length / width;
    }

    public static final class Component {
        public final int value, size, anchorX, anchorZ, minX, minZ, maxX, maxZ;
        public final List<int[]> rings;

        private Component(int value, int size, int anchorX, int anchorZ, int minX, int minZ, int maxX, int maxZ, List<int[]> rings) {
            this.value = value;
            this.size = size;
            this.anchorX = anchorX;
            this.anchorZ = anchorZ;
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
            this.rings = rings;
        }
    }

    public static final class Rectangle {
        public final int value, x, z, width, height;

        private Rectangle(int value, int x, int z, int width, int height) {
            this.value = value;
            this.x = x;
            this.z = z;
            this.width = width;
            this.height = height;
        }
    }

    public static final class Border {
        public final int x1, z1, x2, z2;
        public final boolean external;

        private Border(int x1, int z1, int x2, int z2, boolean external) {
            this.x1 = x1;
            this.z1 = z1;
            this.x2 = x2;
            this.z2 = z2;
            this.external = external;
        }
    }
}
