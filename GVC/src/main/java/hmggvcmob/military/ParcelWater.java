package hmggvcmob.military;

import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static hmggvcmob.military.DistrictPlan.*;

/** Classifies connected surface water once per active parcel survey. */
final class ParcelWater {
    enum Kind { POOL, POND, WATERWAY }
    private static final int MAX_RECLAIMABLE_AREA = 192;
    private final World world;
    private final DistrictPlan plan;
    private final Map<Long, Kind> byColumn = new HashMap<>();

    ParcelWater(World world, DistrictPlan plan) { this.world = world; this.plan = plan; }

    Kind at(int x, int z) {
        long origin = key(x, z);
        Kind known = byColumn.get(origin);
        if (known != null) return known;
        List<Long> queue = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        queue.add(origin);
        seen.add(origin);
        int deep = 0;
        boolean open = false;
        for (int i = 0; i < queue.size() && queue.size() <= MAX_RECLAIMABLE_AREA; i++) {
            long column = queue.get(i);
            int u = cx(column), v = cz(column);
            deep = Math.max(deep, water(plan.terrain(u, v)));
            String climate = MilitarySites.biome(world, plan.wx(u, v), plan.wz(u, v));
            if ("river".equals(climate) || "ocean".equals(climate)) { open = true; break; }
            for (int d = 0; d < 4; d++) {
                int nx = u + ModularSiteLayout.DX[d], nz = v + ModularSiteLayout.DZ[d];
                int value = plan.terrain(nx, nz);
                if (value == 0) { open = true; continue; }
                long adjacent = key(nx, nz);
                Kind cached = byColumn.get(adjacent);
                if (cached == Kind.WATERWAY) open = true;
                if (water(value) > 0 && seen.add(adjacent)) queue.add(adjacent);
            }
        }
        Kind kind = open || queue.size() > MAX_RECLAIMABLE_AREA || deep > 6 ? Kind.WATERWAY
                : queue.size() <= 128 && deep <= 5 ? Kind.POOL : Kind.POND;
        for (long column : queue) byColumn.put(column, kind);
        return kind;
    }
}
