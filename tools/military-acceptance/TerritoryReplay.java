package hmggvcmob.military;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/** Uses GVCO's production geometry for offline inspection and repeatable layout tests. */
public final class TerritoryReplay {
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "verify".equals(args[0])) {
            verify();
            return;
        }
        if (args.length != 0) throw new IllegalArgumentException("TerritoryReplay [verify]");
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        int width = Integer.parseInt(input.readLine());
        int[] regions = cells(input), control = cells(input), local = cells(input), frontier = cells(input), patrol = cells(input);
        describe("political", control, width);
        describe("regions", regions, width);
        describe("local", local, width);
        describe("frontier", frontier, width);
        describe("patrol", patrol, width);
        for (PoliticalGeometry.Border line : PoliticalGeometry.borders(regions, control, width)) {
            System.out.printf("border,%d,%d,%d,%d,%b%n", line.x1, line.z1, line.x2, line.z2, line.external);
        }
    }

    private static int[] cells(BufferedReader input) throws Exception {
        return Arrays.stream(input.readLine().split(",")).mapToInt(Integer::parseInt).toArray();
    }

    private static void describe(String layer, int[] cells, int width) {
        List<PoliticalGeometry.Component> polygons = PoliticalGeometry.components(cells, width);
        System.out.printf("layer,%s,%d,%d%n", layer, polygons.size(), PoliticalGeometry.rectangles(cells, width).size());
        for (PoliticalGeometry.Component polygon : polygons) {
            System.out.printf("component,%s,%d,%d,%d,%d", layer, polygon.value, polygon.anchorX, polygon.anchorZ, polygon.size);
            for (int[] ring : polygon.rings) {
                System.out.print(",");
                for (int at = 0; at < ring.length; at += 2) {
                    if (at > 0) System.out.print(" ");
                    System.out.print(ring[at] + ":" + ring[at + 1]);
                }
            }
            System.out.println();
        }
    }

    private static void verify() {
        for (int bitmask = 0; bitmask < 512; bitmask++) {
            int[] cells = new int[9];
            for (int bit = 0; bit < cells.length; bit++) cells[bit] = (bitmask >>> bit) & 1;
            int area = 0;
            for (PoliticalGeometry.Component component : PoliticalGeometry.components(cells, 3)) {
                int expected = component.size * 2;
                int actual = component.rings.stream().mapToInt(PoliticalGeometry::signedDoubleArea).sum();
                require(cells[component.anchorX + component.anchorZ * 3] == component.value, "Anchor falls outside its region");
                require(expected == actual, "Lost or extra cells in contour at " + bitmask);
                area += component.size;
            }
            require(area == Integer.bitCount(bitmask), "Incorrect component count at " + bitmask);
        }
        int[] hole = {1, 1, 1, 1, 0, 1, 1, 1, 1};
        require(PoliticalGeometry.components(hole, 3).get(0).rings.size() == 2, "Enclave lost its hole");
        int[] regions = {1, 2, 2, 1, 2, 2}, samePower = {1, 1, 1, 1, 1, 1}, twoPowers = {1, 1, 2, 1, 1, 2};
        require(PoliticalGeometry.components(samePower, 3).size() == 1, "Friendly regions split the country");
        List<PoliticalGeometry.Border> borders = PoliticalGeometry.borders(regions, twoPowers, 3);
        require(borders.size() == 2 && borders.stream().filter(line -> line.external).count() == 1, "Border classification");
        System.out.println("{\"raster_masks\":512,\"hole_preserved\":true,\"internal_and_external_borders\":true}");
    }

    private static void require(boolean result, String message) {
        if (!result) throw new IllegalStateException(message);
    }
}
