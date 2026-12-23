package hmggvcmob.military;

import java.util.ArrayList;
import java.util.List;

/** Fixed-coordinate geometry shared by the Field Atlas and optional map integrations. */
public final class WorldSpaceTerritoryGeometry {
    private WorldSpaceTerritoryGeometry() {}

    public static Geometry fromCells(int[] cells, int width, int originX, int originZ, int cellSize) {
        if (cellSize <= 0) throw new IllegalArgumentException("Invalid territorial cell size");
        List<Polygon> polygons = new ArrayList<>();
        for (PoliticalGeometry.Component component : PoliticalGeometry.components(cells, width)) {
            List<int[]> rings = new ArrayList<>();
            for (int[] source : component.rings) {
                int[] ring = source.clone();
                for (int i = 0; i < ring.length; i += 2) {
                    ring[i] = coordinate(originX, ring[i], cellSize);
                    ring[i + 1] = coordinate(originZ, ring[i + 1], cellSize);
                }
                rings.add(ring);
            }
            if (!rings.isEmpty()) {
                polygons.add(new Polygon(component.value, coordinate(originX, component.anchorX, cellSize) + cellSize / 2,
                        coordinate(originZ, component.anchorZ, cellSize) + cellSize / 2, rings));
            }
        }
        List<Rectangle> rectangles = new ArrayList<>();
        for (PoliticalGeometry.Rectangle rectangle : PoliticalGeometry.rectangles(cells, width)) {
            rectangles.add(new Rectangle(rectangle.value, coordinate(originX, rectangle.x, cellSize),
                    coordinate(originZ, rectangle.z, cellSize),
                    Math.multiplyExact(rectangle.width, cellSize), Math.multiplyExact(rectangle.height, cellSize)));
        }
        return new Geometry(polygons, rectangles);
    }

    private static int coordinate(int origin, int cell, int cellSize) {
        return Math.toIntExact((long)origin + (long)cell * cellSize);
    }

    public static final class Geometry {
        public final List<Polygon> polygons;
        public final List<Rectangle> rectangles;

        private Geometry(List<Polygon> polygons, List<Rectangle> rectangles) {
            this.polygons = polygons;
            this.rectangles = rectangles;
        }
    }

    public static final class Polygon {
        public final int value, anchorX, anchorZ;
        public final List<int[]> rings;

        private Polygon(int value, int anchorX, int anchorZ, List<int[]> rings) {
            this.value = value;
            this.anchorX = anchorX;
            this.anchorZ = anchorZ;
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
}
