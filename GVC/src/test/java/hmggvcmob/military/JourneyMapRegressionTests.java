package hmggvcmob.military;

import java.util.Arrays;

/** CPU-only regression checks for JourneyMap viewport sizing and chart coverage. */
public final class JourneyMapRegressionTests {
    private JourneyMapRegressionTests() {}

    public static void main(String[] args) {
        zoomRangeUsesViewportScale();
        viewportChangesRemainStable();
        largeNegativeTerritoryCoordinatesStayInRange();
        scalePresetsAreValidated();
    }

    private static void zoomRangeUsesViewportScale() {
        int width = 1920;
        int prior = 0;
        for (int zoom = 2; zoom <= 16384; zoom++) {
            double span = width * 512.0D / zoom;
            int step = JourneyMapViewport.stepForSpan(span);
            check((TerritoryAtlas.SIDE - 8L) * step >= span, "viewport is under-covered at zoom " + zoom);
            if (prior != 0 && step > prior) check(step == prior * 2, "zoom scale skipped a level");
            if (step > TerritoryAtlas.STEP) {
                check((TerritoryAtlas.SIDE - 8L) * (step / 2) < span, "viewport scale is not minimal");
            }
            prior = step;
        }
    }

    private static void viewportChangesRemainStable() {
        int[] zooms = {2, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384};
        int[] steps = new int[zooms.length];
        for (int i = 0; i < zooms.length; i++) steps[i] = JourneyMapViewport.stepForSpan(1920 * 512.0D / zooms[i]);
        for (int i = zooms.length - 1; i >= 0; i--) {
            check(steps[i] == JourneyMapViewport.stepForSpan(1920 * 512.0D / zooms[i]),
                    "repeated zoom transition changed the selected scale");
        }
        check(JourneyMapViewport.snap(-65, 32) == -128, "negative viewport center did not floor-snap");
        check(JourneyMapViewport.snap(65, 32) == 128, "positive viewport center did not nearest-snap");
        check(JourneyMapViewport.snap(-128, 32) != JourneyMapViewport.snap(128, 32),
                "panning across negative coordinates did not move the viewport");
        check(JourneyMapViewport.labelMinZoom(100, 100000) == 2, "large-region label was hidden at distant zoom");
        check(JourneyMapViewport.labelMinZoom(100, 512) == 100, "label zoom did not match its geographic width");
    }

    private static void largeNegativeTerritoryCoordinatesStayInRange() {
        int[] cells = new int[TerritoryAtlas.SIDE * TerritoryAtlas.SIDE];
        Arrays.fill(cells, 1);
        PoliticalGeometry.Component wholeChart = PoliticalGeometry.components(cells, TerritoryAtlas.SIDE).get(0);
        check(wholeChart.rings.size() == 1, "large territory did not produce one polygon ring");
        int min = JourneyMapViewport.worldCoordinate(-30000000, 0, JourneyMapViewport.MAX_STEP);
        int max = JourneyMapViewport.worldCoordinate(-30000000, TerritoryAtlas.SIDE, JourneyMapViewport.MAX_STEP);
        check(min == -30000000 && max > 0, "large negative polygon coordinates overflowed");
        for (int coordinate : wholeChart.rings.get(0)) {
            int world = JourneyMapViewport.worldCoordinate(-30000000, coordinate, JourneyMapViewport.MAX_STEP);
            check(world >= min && world <= max, "polygon vertex escaped its scaled bounds");
        }
    }

    private static void scalePresetsAreValidated() {
        check(JourneyMapViewport.scaleForPreset("viewport") == TerritoryAtlas.STEP, "default scale changed");
        check(JourneyMapViewport.scaleForPreset("viewport:16384") == 16384, "large scale was rejected");
        check(JourneyMapViewport.scaleForPreset("viewport:48") == 0, "non-power-of-two scale was accepted");
        check(JourneyMapViewport.scaleForPreset("viewport:33554432") == 0, "out-of-range scale was accepted");
        check(JourneyMapViewport.scaleForPreset("viewport:invalid") == 0, "invalid scale text was accepted");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
