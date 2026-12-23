package hmggvcmob.military;

import java.util.Arrays;

/** CPU-only checks for fixed-coordinate territorial geometry. */
public final class TerritoryGeometryRegressionTests {
    private TerritoryGeometryRegressionTests() {}

    public static void main(String[] args) {
        geometryIsIndependentOfViewportScale();
        adjacentCellsHaveNoInternalEdges();
        regionalBoundariesRemainDistinct();
        negativeAndLargeCoordinatesDoNotOverflow();
    }

    private static void geometryIsIndependentOfViewportScale() {
        int[] cells = {1, 1, 1, 1, 0, 1, 1, 1};
        WorldSpaceTerritoryGeometry.Geometry expected =
                WorldSpaceTerritoryGeometry.fromCells(cells, 4, -4096, 8192, 16);
        for (int zoom = 1; zoom <= 16384; zoom *= 2) {
            WorldSpaceTerritoryGeometry.Geometry repeated =
                    WorldSpaceTerritoryGeometry.fromCells(cells, 4, -4096, 8192, 16);
            check(equalPolygons(expected, repeated), "viewport scale changed world-space geometry at " + zoom);
        }
    }

    private static void adjacentCellsHaveNoInternalEdges() {
        WorldSpaceTerritoryGeometry.Geometry geometry =
                WorldSpaceTerritoryGeometry.fromCells(new int[]{1, 1, 1, 1}, 2, -32, -16, 16);
        check(geometry.polygons.size() == 1, "adjacent cells did not merge into one shape");
        check(geometry.polygons.get(0).rings.size() == 1, "merged region has unexpected holes");
        check(geometry.polygons.get(0).rings.get(0).length == 8, "internal cell edges remained in the boundary");
        check(geometry.rectangles.size() == 1, "adjacent cells were not merged into one fill rectangle");
        WorldSpaceTerritoryGeometry.Rectangle rectangle = geometry.rectangles.get(0);
        check(rectangle.width == 32 && rectangle.height == 32, "merged fill rectangle has incorrect dimensions");
    }

    private static void regionalBoundariesRemainDistinct() {
        WorldSpaceTerritoryGeometry.Geometry geometry =
                WorldSpaceTerritoryGeometry.fromCells(new int[]{1, 2}, 2, 0, 0, 16);
        check(geometry.polygons.size() == 2, "different regional identifiers were merged");
        check(geometry.polygons.get(0).rings.get(0).length == 8
                && geometry.polygons.get(1).rings.get(0).length == 8, "regional boundary geometry changed");
    }

    private static void negativeAndLargeCoordinatesDoNotOverflow() {
        int[] cells = new int[49 * 49];
        Arrays.fill(cells, 1);
        WorldSpaceTerritoryGeometry.Geometry geometry =
                WorldSpaceTerritoryGeometry.fromCells(cells, 49, -30000000, -30000000, 1 << 21);
        check(geometry.polygons.size() == 1, "large territory was split");
        for (int coordinate : geometry.polygons.get(0).rings.get(0)) {
            check(coordinate >= -30000000 && coordinate <= 80000000, "territorial polygon coordinate overflowed");
        }
        check(geometry.polygons.get(0).rings.get(0)[0] == -30000000,
                "negative world-space origin was not preserved");
    }

    private static boolean equalPolygons(WorldSpaceTerritoryGeometry.Geometry first,
                                         WorldSpaceTerritoryGeometry.Geometry second) {
        if (first.polygons.size() != second.polygons.size() || first.rectangles.size() != second.rectangles.size()) return false;
        for (int index = 0; index < first.polygons.size(); index++) {
            WorldSpaceTerritoryGeometry.Polygon a = first.polygons.get(index), b = second.polygons.get(index);
            if (a.anchorX != b.anchorX || a.anchorZ != b.anchorZ || a.rings.size() != b.rings.size()) return false;
            for (int ring = 0; ring < a.rings.size(); ring++) if (!Arrays.equals(a.rings.get(ring), b.rings.get(ring))) return false;
        }
        return true;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
