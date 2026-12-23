package hmggvcmob.military;

/** Zoom and coordinate helpers for JourneyMap's fullscreen viewport. */
public final class JourneyMapViewport {
    /** A 49-cell chart at this scale covers the full Minecraft world border. */
    public static final int MAX_STEP = 1 << 21;

    private JourneyMapViewport() {}

    public static int stepForSpan(double span) {
        int step = TerritoryAtlas.STEP;
        while (step < MAX_STEP && span > (TerritoryAtlas.SIDE - 8) * (double)step) step <<= 1;
        return step;
    }

    public static int snap(int coordinate, int step) {
        long interval = (long)step * 4;
        long snapped = Math.floorDiv((long)coordinate + interval / 2, interval) * interval;
        return (int)Math.max(-29998000L, Math.min(29998000L, snapped));
    }

    public static int worldCoordinate(int origin, int cell, int step) {
        return Math.toIntExact((long)origin + (long)cell * step);
    }

    public static int labelMinZoom(int pixels, int availableBlocks) {
        if (pixels < 0 || availableBlocks <= 0) throw new IllegalArgumentException("Invalid JourneyMap label bounds");
        long zoom = ((long)pixels * 512 + availableBlocks - 1) / availableBlocks;
        return (int)Math.max(2, zoom);
    }

    public static boolean isSupportedScale(int scale) {
        return scale >= TerritoryAtlas.STEP && scale <= MAX_STEP && (scale & (scale - 1)) == 0;
    }

    public static int scaleForPreset(String preset) {
        if (preset == null) return 0;
        if (preset.isEmpty() || "viewport".equals(preset)) return TerritoryAtlas.STEP;
        if (!preset.startsWith("viewport:")) return 0;
        try {
            int scale = Integer.parseInt(preset.substring("viewport:".length()));
            return isSupportedScale(scale) ? scale : 0;
        } catch (NumberFormatException invalidScale) {
            return 0;
        }
    }
}
