package hmggvcmob.military;

import java.util.ArrayList;
import java.util.List;

import static hmggvcmob.military.DistrictPlan.*;

/** Transitions reserved development elevations back into the surveyed surroundings. */
final class DistrictEarthworks {
    private DistrictEarthworks() {}

    static boolean touchesWork(DistrictPlan plan, Area area, Box worldChunk) {
        if (!plan.world(area.box).intersects(worldChunk)) return false;
        for (Piece piece : area.pieces) if (!piece.omitted) {
            if (plan.world(envelope(piece.box, radius(plan, piece))).intersects(worldChunk)) return true;
        }
        return false;
    }

    private static Box envelope(Box b, int r) {
        return r == 0 ? b : new Box(b.x - r, b.z - r, b.w + 2 * r, b.d + 2 * r);
    }

    private static int radius(DistrictPlan plan, Piece p) {
        int width = plan.earthworkWidth;
        switch (p.use) {
            case RUNWAY: case AIR_ACCESS: case TAXIWAY: case HELIPAD: case QUAY: case SQUARE: case YARD:
                return width;
            case STREET: case LOCAL: case SERVICE: case WALK:
                return Math.min(width, 4);
            case BUILDING:
                return Math.min(width, p.family.aircraft() ? width : 5);
            case FIELD: case GREEN:
                return Math.min(width, 3);
            default:
                return 0;
        }
    }

    static void build(DistrictPlan plan, Area area, Box clip, DistrictBlocks blocks) {
        if (plan.earthworkWidth == 0) return;
        List<Piece> nearby = new ArrayList<>();
        for (Piece p : area.pieces) if (!p.omitted && envelope(p.box, radius(plan, p)).intersects(clip)) nearby.add(p);
        int minX = Math.max(area.box.x, clip.x), maxX = Math.min(area.box.endX(), clip.endX());
        int minZ = Math.max(area.box.z, clip.z), maxZ = Math.min(area.box.endZ(), clip.endZ());
        for (int v = minZ; v < maxZ; v++) for (int u = minX; u < maxX; u++) {
            int sample = plan.terrain(u, v);
            if (sample == 0 || water(sample) > 0) continue;
            blend(plan, area, nearby, blocks, u, v, ground(sample));
        }
    }

    private static void blend(DistrictPlan plan, Area area, List<Piece> nearby, DistrictBlocks blocks, int u, int v, int original) {
        Piece reference = null;
        int nearest = Integer.MAX_VALUE, edgeX = 0, edgeZ = 0, extent = 0;
        for (Piece p : nearby) {
            if (p.box.contains(u, v)) return;
            int radius = radius(plan, p);
            if (radius == 0) continue;
            int x = Math.max(p.box.x, Math.min(p.box.endX() - 1, u));
            int z = Math.max(p.box.z, Math.min(p.box.endZ() - 1, v));
            int dx = x - u, dz = z - v, distance = dx * dx + dz * dz;
            if (distance > radius * radius || distance >= nearest) continue;
            reference = p;
            nearest = distance; edgeX = x; edgeZ = z; extent = radius;
        }
        if (reference == null) return;
        int edge = DistrictTerrain.surfaceLevel(plan, area, reference, edgeX, edgeZ);
        int difference = original - edge;
        if (Math.abs(difference) > plan.earthworkLimit + 4) return;
        float t = (float) Math.sqrt(nearest) / extent;
        float blend = t * t * (3 - 2 * t);
        int level = edge + Math.round(difference * blend);
        int change = Math.max(-plan.earthworkLimit, Math.min(plan.earthworkLimit, level - original));
        boolean clear = nearest <= 9 && (reference.use == Use.RUNWAY || reference.use == Use.HELIPAD
                || reference.use == Use.AIR_ACCESS || reference.use == Use.TAXIWAY);
        if (plan.version >= DistrictPlan.REFINED_ARCHITECTURE && nearest == 1 && reference.use == Use.BUILDING
                && reference.family.aircraft()) clear = true;
        if (change == 0 && !clear) return;
        boolean retaining = nearest <= 2 && Math.abs(difference) > extent + 2 && !clear;
        blocks.earthworkColumn(u, v, original + change, retaining, clear);
    }
}
