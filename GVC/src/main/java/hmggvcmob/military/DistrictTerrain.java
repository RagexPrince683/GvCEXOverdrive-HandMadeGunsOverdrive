package hmggvcmob.military;

import net.minecraft.world.World;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static hmggvcmob.military.DistrictPlan.*;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementArchetype.*;

/** Resolves a district from saved surface samples. No neighbor chunks are loaded here. */
final class DistrictTerrain {
    private DistrictTerrain() {}

    static void resolve(World world, DistrictPlan plan, Area area, int index) {
        if (plan.version >= 5) area.climate = MilitarySites.biome(world, plan.wx(area.box.midX(), area.box.midZ()),
                plan.wz(area.box.midX(), area.box.midZ()));
        for (long key : area.chunks) {
            int x = (cx(key) << 4) + 8, z = (cz(key) << 4) + 8;
            if (!MilitarySites.proceduralAt(world, x, z) && !plan.preview) {
                omit(area, "authored terrain");
                return;
            }
        }
        int land = index == plan.special && plan.coast() ? plan.datum : median(plan, area.box, index == 0 ? 4 : 6);
        if (land == 0 || land > world.getActualHeight() - 42) {
            omit(area, land == 0 ? "no usable ground in completed survey" : "insufficient vertical building clearance");
            return;
        }
        if (index == 0) {
            int center = plan.terrain(0, 0);
            plan.datum = center != 0 && water(center) == 0
                    ? Math.max(land - 4, Math.min(land + 4, ground(center))) : land;
        }
        area.level = index == 0 ? plan.datum : area.access != null ? land : Math.max(plan.datum - 4, Math.min(plan.datum + 4, land));
        if (index == plan.special) {
            if (plan.coast()) {
                area.level = plan.datum;
                if (!waterfront(plan, area)) {
                    omit(area, "no connected shore and berth at surveyed depth");
                    return;
                }
            } else {
                area.level = plan.datum;
                if (!airside(plan, area)) {
                    omit(area, "no buildable connected aviation pavement");
                    return;
                }
            }
        }

        int height = area.level;
        boolean fit = false;
        int[] offsets = index == plan.special ? new int[]{0} : plan.version >= 5
                ? new int[]{0, 1, -1, 2, -2, 3, -3, 4, -4} : new int[]{0, -1, 1, -2, 2, -3, 3};
        if (index == plan.special && area.district == SettlementDevelopment.District.AIR && plan.earthworkWidth > 0) {
            int grade = airfieldGrade(plan, area);
            if (grade == 0) {
                omit(area, "runway cut, fill, or approach exceeds the surveyed earthwork envelope");
                return;
            }
            height = grade;
            if (height != plan.datum) area.reason = "graded aviation apron and sloped taxi approach";
        }
        for (int offset : offsets) {
            area.level = height + offset;
            if (area.level < 1 || (index != plan.special && area.access == null && Math.abs(area.level - plan.datum) > 5)
                    || !fitsRequired(plan, area)) continue;
            fit = true;
            break;
        }
        if (fit && plan.version >= 3 && index != plan.special && plan.earthworkWidth > 0) {
            int before = streetEarthwork(plan, area);
            area.contours = contours(plan, area);
            if (!fitsRequired(plan, area) || streetEarthwork(plan, area) >= before) area.contours = new int[0];
        }
        if (!fit && index != plan.special && (index != 0 || plan.special < 0 || plan.earthworkWidth > 0)) {
            area.level = height;
            area.contours = contours(plan, area);
            fit = fitsRequired(plan, area);
            if (!fit && plan.version >= 3) fit = adaptAccess(plan, area);
            if (!fit && area.district == SettlementDevelopment.District.CIVIC && (index != 0 || plan.special < 0))
                fit = adaptCivicCore(plan, area);
            if (!fit) area.contours = new int[0];
        }
        if (!fit) {
            omit(area, plan.version >= 5 && obstructiveWater(plan, area)
                    ? "required parcels intersect connected or deep water" : "required roads or facilities exceed the local grade");
            return;
        }

        List<Piece> approaches = new ArrayList<>();
        for (Piece piece : area.pieces) {
            if (piece.omitted || piece.use == Use.PIER || piece.use == Use.QUAY || piece.use == Use.BERTH) continue;
            if (piece.use == Use.BED) {
                piece.elevation = bedGrade(plan,piece,world.getActualHeight());
                piece.omitted = piece.elevation == 0;
                continue;
            }
            if (piece.request.length > 0) {
                if (!SiteCatalog.fit(plan, area, piece, world.getActualHeight())) {
                    area.reason = "No architecture for " + String.join("+", piece.request) + " on " + piece.site.w + "x" + piece.site.d;
                    if (piece.required) { omit(area, area.reason); return; }
                    piece.omitted = true;
                    continue;
                }
                piece.bind(piece.selected, piece.fitted);
                piece.elevation = DistrictPlanner.streetLevel(plan, area,
                        piece.u(piece.selected.entry[0], 0), piece.v(piece.selected.entry[0], 0));
                SiteCatalog.connect(plan, area, piece, approaches);
                continue;
            }
            piece.elevation = level(plan, area, piece, piece.box.midX(), piece.box.midZ());
            if (!piece.required && !fits(plan, area, piece)) piece.omitted = true;
        }
        area.pieces.addAll(approaches);
        if (area.core() == null && area.pieces.stream().noneMatch(p -> !p.omitted
                && (plan.version < 5 ? p.use == Use.STREET : index == plan.special))) {
            omit(area, "no usable parcels or streets");
            return;
        }
        area.status = READY;
        if (plan.version >= 5) area.reclaimed = reclaimed(plan, area);
    }

    private static boolean obstructiveWater(DistrictPlan plan, Area area) {
        if (plan.parcelWater == null) return false;
        for (Piece p : area.pieces) if (p.required) {
            for (int z = p.box.z; z < p.box.endZ(); z++) for (int x = p.box.x; x < p.box.endX(); x++) {
                if (water(plan.terrain(x, z)) > 0 && plan.parcelWater.at(x, z) != ParcelWater.Kind.POOL) return true;
            }
        }
        return false;
    }

    private static int reclaimed(DistrictPlan plan, Area area) {
        Set<Long> columns = new HashSet<>();
        for (Piece p : area.pieces) if (!p.omitted && p.use != Use.GREEN && p.use != Use.BERTH && p.use != Use.PIER && p.use != Use.QUAY) {
            for (int z = p.box.z; z < p.box.endZ(); z++) for (int x = p.box.x; x < p.box.endX(); x++) {
                if (water(plan.terrain(x, z)) > 0) columns.add(key(x, z));
            }
        }
        return columns.size();
    }

    private static boolean adaptAccess(DistrictPlan plan, Area area) {
        List<Piece> original = new ArrayList<>(area.pieces);
        List<Piece> adapted = new ArrayList<>();
        for (Piece piece : original) {
            if (!piece.required || fits(plan, area, piece)) {
                adapted.add(piece);
                continue;
            }
            List<Piece> detour = road(piece.use) ? detour(plan, area, piece, original) : null;
            if (detour == null && piece.use == Use.BUILDING) {
                Piece smaller = compactBuilding(plan, area, piece);
                if (smaller != null) detour = java.util.Collections.singletonList(smaller);
            }
            if (detour == null) return false;
            adapted.addAll(detour);
        }
        for (Piece piece : adapted) {
            if (piece.required || piece.use != Use.BUILDING) continue;
            for (Piece addition : adapted) if (!original.contains(addition) && addition.box.intersects(piece.box)) {
                piece.omitted = true;
                break;
            }
        }
        area.pieces.clear();
        area.pieces.addAll(adapted);
        area.reason = "required access and parcels fitted to local terrain";
        return true;
    }

    private static Piece compactBuilding(DistrictPlan plan, Area area, Piece original) {
        Box b = original.box;
        if (original.request.length != 0) return null;
        if (original.family.guard() || original.width() < 10 || original.depth() < 10) return null;
        // Keep the facade on its surveyed frontage. Shorten the building from the back.
        for (int inset = 2; inset <= 6; inset += 2) {
            int width = original.width() - inset, depth = original.depth() - inset;
            if (width < 9 || depth < 9) break;
            Box reduced;
            switch (original.face) {
                case 1: reduced = new Box(b.endX() - depth, b.z + inset / 2, depth, width); break;
                case 2: reduced = new Box(b.x + inset / 2, b.endZ() - depth, width, depth); break;
                case 3: reduced = new Box(b.x, b.z + inset / 2, depth, width); break;
                default: reduced = new Box(b.x + inset / 2, b.z, width, depth); break;
            }
            Piece alternative = new Piece(Use.BUILDING, reduced, original.family, original.face, original.variant,
                    Math.min(original.size, 1), true, false);
            if (fits(plan, area, alternative)) return alternative;
        }
        return null;
    }

    /** Find the least disruptive route between existing road connections inside a narrow corridor. */
    private static List<Piece> detour(DistrictPlan plan, Area area, Piece lane, List<Piece> pieces) {
        Box b = lane.box;
        boolean across = b.w >= b.d;
        int length = across ? b.w : b.d, half = Math.min(2, (Math.min(b.w, b.d) - 1) / 2);
        if (length < 12 || half < 1) return null;
        int side = 5, choices = 2 * side + 1;
        int[][] cost = new int[length][choices], from = new int[length][choices];
        for (int station = 0; station < length; station++) {
            Arrays.fill(cost[station], Integer.MAX_VALUE);
            for (int col = 0; col < choices; col++) {
                if ((station == 0 || station == length - 1) && col != side) continue;
                Box strip = roadStrip(b, across, station, col - side, half);
                if (!area.box.contains(strip.x, strip.z) || !area.box.contains(strip.endX() - 1, strip.endZ() - 1)) continue;
                Piece p = new Piece(lane.use, strip, null, across ? 1 : 0, 0, 0, true, false);
                p.gradeAxis = across ? 1 : 0;
                if (!fits(plan, area, p) || pieces.stream().anyMatch(other -> other.use == Use.BUILDING && other.required
                        && other.box.intersects(strip))) continue;
                int y = level(plan, area, p, strip.midX(), strip.midZ());
                int work = Math.abs(y - surface(plan.terrain(strip.midX(), strip.midZ()))) + Math.abs(col - side);
                if (station == 0) {
                    cost[0][col] = work;
                    continue;
                }
                for (int prev = Math.max(0, col - 1); prev <= Math.min(choices - 1, col + 1); prev++) {
                    int previousCost = cost[station - 1][prev];
                    if (previousCost == Integer.MAX_VALUE) continue;
                    Box step = roadStrip(b, across, station - 1, prev - side, half);
                    if (Math.abs(y - DistrictPlanner.streetLevel(plan, area, step.midX(), step.midZ())) > 1) continue;
                    int score = previousCost + work + 2 * Math.abs(prev - col);
                    if (score < cost[station][col]) {
                        cost[station][col] = score;
                        from[station][col] = prev;
                    }
                }
            }
        }
        if (cost[length - 1][side] == Integer.MAX_VALUE) return null;
        int[] offsets = new int[length];
        int col = side;
        for (int station = length - 1; station >= 0; station--) {
            offsets[station] = col - side;
            col = from[station][col];
        }
        List<Piece> route = new ArrayList<>();
        for (int first = 0, end; first < length; first = end) {
            end = first + 1;
            while (end < length && offsets[first] == offsets[end]) end++;
            Box strip = roadStrip(b, across, first, offsets[first], half);
            Box segment = new Box(strip.x, strip.z, across ? end - first : strip.w, across ? strip.d : end - first);
            Piece paved = new Piece(lane.use, segment, null, across ? 1 : 0, 0, 0, true, false);
            paved.gradeAxis = across ? 1 : 0;
            route.add(paved);
        }
        return route;
    }

    private static Box roadStrip(Box road, boolean across, int station, int offset, int half) {
        return across ? new Box(road.x + station, road.midZ() + offset - half, 1, 2 * half + 1)
                : new Box(road.midX() + offset - half, road.z + station, 2 * half + 1, 1);
    }

    private static int streetEarthwork(DistrictPlan plan, Area area) {
        int cost = 0;
        for (Piece piece : area.pieces) if (piece.required && road(piece.use)) {
            for (int v = piece.box.z; v < piece.box.endZ(); v += 2) for (int u = piece.box.x; u < piece.box.endX(); u += 2) {
                int cell = plan.terrain(u, v);
                if (cell != 0) {
                    int delta = level(plan, area, piece, u, v) - surface(cell);
                    cost += Math.abs(delta) + Math.max(0, delta - 2);
                }
            }
        }
        return cost;
    }

    private static int[] contours(DistrictPlan plan, Area area) {
        Box b = area.box;
        int relief = Math.min(8, (Math.min(b.w, b.d) - 1) / 8);
        int[] levels = new int[25];
        for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) {
            boolean boundary = x == 0 || z == 0 || x == 4 || z == 4;
            boolean connection = (x == 0 && (area.links & 8) != 0) || (x == 4 && (area.links & 2) != 0)
                    || (z == 0 && (area.links & 1) != 0) || (z == 4 && (area.links & 4) != 0);
            if (boundary && (plan.version < 3 || connection)) {
                levels[z * 5 + x] = plan.datum;
                continue;
            }
            int u = b.x + (b.w - 1) * x / 4, v = b.z + (b.d - 1) * z / 4;
            int natural = median(plan, new Box(u - 3, v - 3, 7, 7), 2);
            levels[z * 5 + x] = natural == 0 ? area.level
                    : Math.max(plan.datum - relief, Math.min(plan.datum + relief, natural));
        }
        return levels;
    }

    private static boolean adaptCivicCore(DistrictPlan plan, Area area) {
        Piece hall = area.core();
        if (hall == null || hall.request.length != 0 || hall.family != TOWN_HALL || hall.face % 2 != 0) return false;
        // Keep the public address when fitting a smaller program onto its surveyed terrace.
        for (int width : new int[]{15, 13, 11}) {
            int w = Math.min(width, hall.box.w), d = Math.min(width, hall.box.d);
            for (int x = hall.box.x; x <= hall.box.endX() - w; x++) {
                int z = hall.face == 2 ? hall.box.endZ() - d : hall.box.z;
                Piece candidate = new Piece(Use.BUILDING, new Box(x, z, w, d), TOWN_HALL,
                        hall.face, hall.variant, 0, true, false);
                if (!fits(plan, area, candidate)) continue;
                int distance = roadApproach(plan, area, candidate);
                Piece local = null;
                if (distance == 0) {
                    int roadX = Math.min(candidate.box.midX(), area.box.midX()) - 2;
                    int roadZ = area.box.midZ() - 2;
                    Box frontage = new Box(roadX, roadZ, Math.abs(candidate.box.midX() - area.box.midX()) + 5, 5);
                    local = new Piece(Use.LOCAL, frontage, null, 0, 0, 0, true, false);
                    if (!fits(plan, area, local)) continue;
                    distance = Math.abs(candidate.v(w / 2, 0) - area.box.midZ()) - 2;
                }
                if (distance < 1) continue;
                int entry = candidate.v(w / 2, 0);
                Piece approach = distance > 1 ? new Piece(Use.WALK, new Box(candidate.box.midX() - 1,
                        Math.min(entry, candidate.v(w / 2, -distance + 1)), 3, distance),
                        null, 0, 0, 0, true, false) : null;
                if (approach != null && !fits(plan, area, approach)) continue;
                area.pieces.set(area.pieces.indexOf(hall), candidate);
                for (Piece p : area.pieces) if (road(p.use) && p.required && !fits(plan, area, p)) p.omitted = true;
                if (local != null) area.pieces.add(local);
                if (approach != null) area.pieces.add(approach);
                area.reason = "civic terrace fitted to surveyed contours";
                return true;
            }
        }
        return false;
    }

    private static int roadApproach(DistrictPlan plan, Area area, Piece hall) {
        int across = hall.width() / 2;
        int u = hall.u(across, 0);
        for (int distance = 1; distance <= 6; distance++) for (Piece road : area.pieces) {
            if ((road.use == Use.STREET || road.use == Use.LOCAL) && road.box.contains(u, hall.v(across, -distance))
                    && fits(plan, area, road)) return distance;
        }
        return 0;
    }

    static void omit(Area a, String reason) {
        a.status = OMITTED;
        a.reason = reason;
    }

    private static boolean fitsRequired(DistrictPlan plan, Area a) {
        for (Piece piece : a.pieces) if (piece.required && !fits(plan, a, piece)) return false;
        return true;
    }

    private static int median(DistrictPlan plan, Box b, int step) {
        int[] values = new int[(b.w / step + 1) * (b.d / step + 1)];
        int count = 0;
        for (int v = b.z + step / 2; v < b.endZ(); v += step) for (int u = b.x + step / 2; u < b.endX(); u += step) {
            int value = plan.terrain(u, v);
            if (value != 0 && water(value) <= 1) values[count++] = surface(value);
        }
        if (count == 0) return 0;
        Arrays.sort(values, 0, count);
        return values[count / 2];
    }


    /**
     * Layouts reserve an agricultural margin. Subdivide in plan coordinates before any
     * chunk is written. The last band absorbs a short remainder; all plots retain a dry rim.
     * The crop code lives in Piece.variant so a schedule change cannot replant a saved farm.
     */
    static void beds(Area area, Box parcel, int across, int along, int crop) {
        for (int v = parcel.z; v < parcel.endZ();) {
            int depth = module(parcel.endZ()-v, along);
            for (int u = parcel.x; u < parcel.endX();) {
                int width = module(parcel.endX()-u, across);
                Box b = new Box(u, v, width, depth);
                area.pieces.add(new Piece(Use.BED, b, null, 0, crop, 0, false, false));
                u += width;
            }
            v += depth;
        }
    }

    private static int module(int available, int target) {
        if (available <= target) return available;
        // Spread a small tail over the final two plots. Never exceed nine across;
        // a single center source hydrates the interior within four in each axis.
        if (available-target < 5) return available <= 9 ? available : available/2;
        return target;
    }

    static int bedGrade(DistrictPlan plan, Piece bed, int top) {
        Box plot = bed.box;
        int low=255, high=0, total=0;
        for (int z=plot.z; z<plot.endZ(); z++) {
            for (int x=plot.x; x<plot.endX(); x++) {
                int sample=plan.terrain(x,z);
                if (sample==0 || water(sample)>0) return 0;
                int y=ground(sample);
                low=Math.min(low,y);
                high=Math.max(high,y);
                total+=y;
            }
        }
        int budget=Math.min(3,Math.max(0,plan.gradeLimit));
        int base=Math.max(2,high-budget);
        int cap=Math.min(top-4,low+budget);
        if (base>cap) return 0;
        return Math.max(base,Math.min(cap,Math.round((float)total/(plot.w*plot.d))));
    }

    private static boolean fits(DistrictPlan plan, Area a, Piece p) {
        if (p.request.length > 0) return SiteCatalog.fit(plan, a, p, 256);
        if (p.use == Use.PIER || p.use == Use.QUAY || p.use == Use.BERTH) return true;
        int budget = plan.gradeLimit;
        boolean lane = road(p.use);
        boolean air = a.district == SettlementDevelopment.District.AIR;
        boolean pavement = p.use == Use.RUNWAY || p.use == Use.TAXIWAY || p.use == Use.HELIPAD;
        boolean soil = p.use == Use.FIELD || p.use == Use.GREEN;
        int maxWater = lane ? 2 : pavement || soil ? 0 : 1;
        if (lane) budget += 3;
        if (p.use == Use.WALL || p.use == Use.TERRACE || p.use == Use.BUILDING && p.family != null && p.family.guard()) budget += 3;
        if (plan.earthworkWidth > 0) {
            if (air) {
                budget = Math.max(budget, plan.earthworkLimit);
                maxWater = 1;
            } else if (p.required && (lane || p.family == TOWN_HALL || p.family == HEADQUARTERS)
                    || a.district == SettlementDevelopment.District.WATER) {
                budget = Math.max(budget, Math.min(plan.earthworkLimit, budget + plan.earthworkWidth / 2));
            }
        }
        int elevation = level(plan, a, p, p.box.midX(), p.box.midZ());
        int work = 0;
        boolean countWork = plan.version >= 5 && plan.earthworkWidth > 0 && !air;
        if (countWork && !soil) {
            int extra = a.box.w <= 28 ? 2 : a.access != null || a.box.w >= 46 ? 5 : 3;
            budget = Math.max(budget, Math.min(plan.earthworkLimit, budget + extra));
        }
        if (plan.version >= 3 && p.use == Use.BUILDING && (p.family == TRENCH || p.family == COVERED_TRENCH)
                && elevation < 3) return false;
        for (int v = p.box.z; v < p.box.endZ(); v++) for (int u = p.box.x; u < p.box.endX(); u++) {
            int cell = plan.terrain(u, v);
            int y = lane || p.use == Use.AIR_ACCESS ? level(plan, a, p, u, v) : elevation;
            if (cell == 0 || y < 1) return false;
            int water = water(cell);
            if (water > 0 && countWork && plan.parcelWater != null) {
                ParcelWater.Kind kind = plan.parcelWater.at(u, v);
                if (p.use == Use.GREEN) continue;
                if (kind == ParcelWater.Kind.WATERWAY || kind == ParcelWater.Kind.POND && (!lane || water > 2)) return false;
                if (y < surface(cell) || y - ground(cell) > budget) return false;
            } else if (water > maxWater || water > 0 && y <= surface(cell)) return false;
            if (Math.abs(surface(cell) - y) > budget) return false;
            if (countWork) work += Math.abs(ground(cell) - y);
        }
        return !countWork || work <= p.box.w * p.box.d * (a.box.w <= 28 ? 4 : 7);
    }

    static boolean road(Use use) {
        return use == Use.STREET || use == Use.LOCAL || use == Use.WALK || use == Use.SERVICE;
    }

    static int level(DistrictPlan plan, Area a, Piece p, int x, int z) {
        if (p.use == Use.AIR_ACCESS) {
            int lead = Math.min(16, p.box.d - 1);
            return plan.datum + Math.round((a.level - plan.datum) * Math.min(1F, (z - p.box.z) / (float) lead));
        }
        if (a.district == SettlementDevelopment.District.AIR) return a.level;
        if (road(p.use)) {
            if (plan.version < 4) return DistrictPlanner.streetLevel(plan, a, x, z);
            Piece grade = p;
            for (Piece earlier : a.pieces) {
                if (earlier == p) break;
                if (!earlier.omitted && road(earlier.use) && earlier.box.contains(x, z)) {
                    grade = earlier;
                    break;
                }
            }
            if (grade.roadAlongX()) return DistrictPlanner.streetLevel(plan, a, x, grade.box.midZ());
            return DistrictPlanner.streetLevel(plan, a, grade.box.midX(), z);
        }
        if (p.use == Use.BUILDING) {
            if (!p.assetId.isEmpty()) return p.elevation;
            int v = p.family == TRENCH || p.family == COVERED_TRENCH ? 1 : 0;
            return DistrictPlanner.streetLevel(plan, a, p.u(p.width() / 2, v), p.v(p.width() / 2, v));
        }
        return a.level;
    }

    static int surfaceLevel(DistrictPlan plan, Area a, Piece p, int x, int z) {
        if (p.use == Use.QUAY) return quayLevel(plan, p, z);
        if (road(p.use) || p.use == Use.AIR_ACCESS) return level(plan, a, p, x, z);
        return p.elevation;
    }

    private static int airfieldGrade(DistrictPlan plan, Area area) {
        int best = 0, bestWork = Integer.MAX_VALUE;
        for (int delta = -7; delta <= 7; delta++) {
            area.level = plan.datum + delta;
            if (area.level < 1) continue;
            if (!fitsRequired(plan, area)) continue;
            int work = Math.abs(delta) * 16;
            for (Piece p : area.pieces) if (p.required) {
                for (int z = p.box.z + 1; z < p.box.endZ(); z += 3) for (int x = p.box.x + 1; x < p.box.endX(); x += 3) {
                    work += Math.abs(surface(plan.terrain(x, z)) - level(plan, area, p, x, z));
                }
            }
            if (work < bestWork) { bestWork = work; best = area.level; }
        }
        return best;
    }

    private static boolean airside(DistrictPlan plan, Area a) {
        int z = a.box.z, w = a.box.w;
        boolean runway = plan.requested == AIRFIELD;
        if (runway && (w < DistrictPlanner.RUNWAY_LENGTH || a.box.d < (plan.version >= 6 ? 65 : 63))) return false;
        if (!runway && (w < 32 || a.box.d < 30)) return false;
        DistrictPlanner.addSurface(a, plan.earthworkWidth > 0 ? Use.AIR_ACCESS : Use.TAXIWAY, -7, z, 15, 32, true);
        int hangarWidth = runway ? 26 : 16;
        int hangarDepth = runway ? 24 : 17;
        int hangarX = runway ? -38 : -a.box.w / 2 + 2;
        a.pieces.add(new Piece(Use.BUILDING, new Box(hangarX, z + 2, hangarWidth, hangarDepth), HANGAR, 2, 0,
                runway ? 2 : 0, true, false));
        int apronZ = z + 2 + hangarDepth;
        DistrictPlanner.addSurface(a, Use.TAXIWAY, hangarX, apronZ, (runway ? 45 : 20), 12, true);
        if (runway) {
            DistrictPlanner.addSurface(a, Use.TAXIWAY, -7, z + 32, 15, 9, true);
            DistrictPlanner.addSurface(a, Use.RUNWAY, -DistrictPlanner.RUNWAY_LENGTH / 2, z + 38,
                    DistrictPlanner.RUNWAY_LENGTH, DistrictPlanner.RUNWAY_WIDTH, true);
        } else {
            a.pieces.add(new Piece(Use.HELIPAD, new Box(Math.min(3, a.box.endX() - 18), z + 12, 18, 18),
                    HELIPAD, 0, 0, 0, true, false));
        }
        if (runway && plan.version >= 6) {
            // The passenger hall faces the access spine. Its apron stops before the runway.
            a.pieces.add(new Piece(Use.BUILDING, new Box(12, z + 14, 20, 12), COMMUNITY_HALL, 3, 1, 1, false, false));
            DistrictPlanner.addSurface(a, Use.TAXIWAY, 7, apronZ, 26, 12, true);
            DistrictPlanner.addSurface(a, Use.TAXIWAY, 8, z + 14, 4, 12, true);
        }
        int towerX = runway ? 13 : 10;
        if (w >= 43) a.pieces.add(new Piece(Use.BUILDING, new Box(towerX, z + 2, 9, 9), CONTROL_TOWER, 0, 0, 0, false, false));
        return true;
    }

    private static boolean waterfront(DistrictPlan plan, Area a) {
        if (plan.earthworkWidth > 0) return engineeredWaterfront(plan, a);
        int start = a.box.z, end = a.box.endZ();
        int chosen = -1, level = 0, distance = 0;
        boolean naval = plan.requested == NAVAL_BASE || plan.requested == INDUSTRIAL_PORT;
        int pierLength = naval ? 16 : 10;
        int minDepth = naval ? 3 : 2;
        for (int v = start + 4; v <= end - pierLength; v++) {
            int first = plan.terrain(0, v);
            if (water(first) < minDepth) continue;
            int surface = surface(first);
            if (Math.abs(plan.datum - surface - 1) > Math.min(6, (v - start) / 2)) continue;
            boolean connected = true;
            for (int z = v; z < v + pierLength && connected; z++) for (int x = -4; x <= 8; x++) {
                int cell = plan.terrain(x, z);
                if (water(cell) < minDepth || surface(cell) != surface) { connected = false; break; }
            }
            if (!connected) continue;
            int dry = 0;
            for (int z = start; z < v; z++) {
                int cell = plan.terrain(0, z);
                if (cell == 0) { dry = -100; break; }
                if (water(cell) == 0) dry++;
            }
            if (dry < 3) continue;
            chosen = v; level = surface + 1; distance = v - start;
            break;
        }
        if (chosen < 0) return false;
        int shoreWidth = Math.min(a.box.w / 2 - 3, naval ? 19 : 13);
        Piece walk = new Piece(Use.QUAY, new Box(-2, start, 5, distance), null, 0, 0, 0, true, false);
        walk.elevation = level;
        for (int z = start; z < chosen; z++) for (int x = -2; x <= 2; x++) {
            int sample = plan.terrain(x, z);
            int y = quayLevel(plan, walk, z);
            if (sample == 0 || Math.abs(surface(sample) - y) > plan.gradeLimit + 4 || water(sample) > 0 && y <= surface(sample))
                return false;
        }
        a.pieces.add(walk);
        int quayStart = 0, quayEnd = 0;
        while (quayStart > -shoreWidth && quayside(plan, quayStart - 1, chosen, level)) quayStart--;
        while (quayEnd < shoreWidth && quayside(plan, quayEnd + 1, chosen, level)) quayEnd++;
        if (quayEnd - quayStart < 7) return false;
        Piece quay = new Piece(Use.QUAY, new Box(quayStart, chosen - 1, quayEnd - quayStart + 1, 3),
                null, 1, 0, 0, true, false);
        quay.elevation = level;
        a.pieces.add(quay);
        Piece pier = new Piece(Use.PIER, new Box(-2, chosen + 2, 5, pierLength - 2), naval ? NAVAL_DOCK : PIER,
                0, 0, 0, true, false);
        pier.elevation = level;
        a.pieces.add(pier);
        if (chosen - start > 15 && quayStart < -8) {
            Family facility = plan.requested == INDUSTRIAL_PORT || plan.requested == NAVAL_BASE ? WAREHOUSE
                    : plan.requested == COASTAL_TOWN ? CAFE : WATERFRONT_MARKET;
            a.pieces.add(new Piece(Use.BUILDING, new Box(-shoreWidth - 2, chosen - 13, shoreWidth - 2, 10),
                    facility, 1, 0, 0, false, false));
        }
        if (chosen - start > 22 && quayEnd > 8) {
            Family facility = plan.requested == COASTAL_CITY || plan.requested == COASTAL_TOWN ? COASTAL_HOTEL : BOATHOUSE;
            a.pieces.add(new Piece(Use.BUILDING, new Box(3, chosen - 17, shoreWidth - 1, 13),
                    facility, 3, 1, 1, false, false));
        }
        return true;
    }

    private static boolean engineeredWaterfront(DistrictPlan plan, Area area) {
        boolean industrial = plan.requested == NAVAL_BASE || plan.requested == INDUSTRIAL_PORT;
        int depth = industrial ? 3 : 2, length = industrial ? 16 : 11;
        int start = area.box.z;
        int bestCost = Integer.MAX_VALUE;
        Piece bestApproach = null, bestConnector = null, bestQuay = null, bestBerth = null;
        for (int v = start + 5; v + length + 3 < area.box.endZ(); v++) {
            for (int u : new int[]{0, -4, 4, -8, 8}) {
                if (u - 6 < area.box.x || u + 8 >= area.box.endX()) continue;
                int first = plan.terrain(u, v);
                if (water(first) == 0) continue;
                int waterline = surface(first), deck = waterline + 1;
                if (Math.abs(plan.datum - deck) > Math.min(7, (v - start) / 2)) continue;
                Box channel = new Box(u - 5, v, 13, length + 3);
                int dredge = dredgeCost(plan, channel, waterline, depth);
                if (dredge < 0) continue;
                Piece approach = new Piece(Use.QUAY, new Box(u - 2, start, 5, v - start), null, 0, 0, 0, true, false);
                approach.elevation = deck;
                int cut = quayApproachCost(plan, approach);
                if (cut < 0) continue;
                Piece connector = u == 0 ? null : new Piece(Use.WALK, new Box(Math.min(u, 0) - 2, start, Math.abs(u) + 5, 3),
                        null, 0, 0, 0, true, false);
                if (connector != null && !fits(plan, area, connector)) continue;

                int left = u, right = u;
                while (left > Math.max(area.box.x, u - 19) && engineeredQuayEdge(plan, left - 1, v, deck)) left--;
                while (right < Math.min(area.box.endX() - 1, u + 19) && engineeredQuayEdge(plan, right + 1, v, deck)) right++;
                if (right - left < 7) continue;
                int score = 2 * cut + 3 * dredge + Math.abs(u) * 3 + v - start;
                if (score >= bestCost) continue;
                bestCost = score;
                bestApproach = approach; bestConnector = connector;
                bestQuay = new Piece(Use.QUAY, new Box(left, v - 1, right - left + 1, 3), null, 1, 0, 0, true, false);
                bestQuay.elevation = deck;
                bestBerth = new Piece(Use.BERTH, channel, null, 0, 0, depth, true, false);
                bestBerth.elevation = waterline;
            }
        }
        if (bestBerth == null) return false;
        int u = bestApproach.box.midX(), v = bestBerth.box.z;
        area.pieces.add(bestBerth);
        if (bestConnector != null) area.pieces.add(bestConnector);
        area.pieces.add(bestApproach);
        area.pieces.add(bestQuay);
        Piece pier = new Piece(Use.PIER, new Box(u - 2, v + 1, 5, length), industrial ? NAVAL_DOCK : PIER, 0, 0, 0, true, false);
        pier.elevation = bestQuay.elevation;
        area.pieces.add(pier);
        if (plan.version >= 6 && v - start >= 19 && bestQuay.box.endX() - u >= 12) {
            // Continue the cross-quay paving along the freight frontage.
            DistrictPlanner.addSurface(area, Use.YARD, u + 3, v - 3, bestQuay.box.endX() - u - 3, 2, false);
        }
        if (dredgeCost(plan, bestBerth.box, bestBerth.elevation, depth) > 0) area.reason = "carved berth and retained shore approach";
        else area.reason = "surveyed berth and retained shore approach";
        if (v - start >= 15 && bestQuay.box.x + 9 <= u - 2) {
            Family facility = industrial ? WAREHOUSE : plan.requested == COASTAL_TOWN ? CAFE : WATERFRONT_MARKET;
            area.pieces.add(new Piece(Use.BUILDING, new Box(bestQuay.box.x, v - 13, u - 2 - bestQuay.box.x, 11),
                    facility, 1, 0, 0, false, false));
        }
        if (v - start >= 19 && bestQuay.box.endX() - u >= 12) {
            Family facility = plan.requested == COASTAL_CITY || plan.requested == COASTAL_TOWN ? COASTAL_HOTEL : BOATHOUSE;
            area.pieces.add(new Piece(Use.BUILDING, new Box(u + 3, v - 16, bestQuay.box.endX() - u - 3, 13),
                    facility, 3, 1, 1, false, false));
        }
        return true;
    }

    private static int quayApproachCost(DistrictPlan plan, Piece approach) {
        int work = 0, dry = 0, wetLead = 0;
        for (int v = approach.box.z; v < approach.box.endZ(); v++) for (int u = approach.box.x; u < approach.box.endX(); u++) {
            int cell = plan.terrain(u, v), y = quayLevel(plan, approach, v);
            int difference = Math.abs(surface(cell) - y);
            if (cell == 0 || difference > plan.earthworkLimit || water(cell) > 0 && surface(cell) >= y) return -1;
            if (u == approach.box.midX()) {
                if (water(cell) == 0) { dry++; wetLead = 0; }
                else if (++wetLead > 4) return -1;
            }
            work += difference;
        }
        return dry >= 4 ? work : -1;
    }

    private static int dredgeCost(DistrictPlan plan, Box channel, int waterline, int depth) {
        int work = 0, naturalExit = 0;
        for (int v = channel.z; v < channel.endZ(); v++) for (int u = channel.x; u < channel.endX(); u++) {
            int cell = plan.terrain(u, v), localDepth = water(cell);
            if (cell == 0) return -1;
            if (localDepth == 0) {
                if (v >= channel.z + 3 || ground(cell) > waterline + 1) return -1;
                work += depth + Math.max(0, ground(cell) - waterline) + 1;
                continue;
            }
            if (surface(cell) != waterline || localDepth < depth - 2) return -1;
            if (v >= channel.endZ() - 2 && localDepth >= depth) naturalExit++;
            work += Math.max(0, depth - localDepth);
        }
        return naturalExit >= 10 ? work : -1;
    }

    private static boolean engineeredQuayEdge(DistrictPlan plan, int u, int v, int deck) {
        for (int z = v - 1; z <= v + 1; z++) {
            int cell = plan.terrain(u, z);
            if (cell == 0 || Math.abs(surface(cell) - deck) > Math.min(8, plan.earthworkLimit)
                    || water(cell) > 0 && surface(cell) >= deck) return false;
        }
        return true;
    }

    static int quayLevel(DistrictPlan plan, Piece p, int v) {
        return p.face == 1 ? p.elevation : plan.datum + Math.round((p.elevation - plan.datum)
                * Math.min(1F, (v - p.box.z + 1) / (float) Math.max(1, p.box.d - 2)));
    }

    private static boolean quayside(DistrictPlan plan, int x, int at, int level) {
        for (int v = at - 1; v <= at + 1; v++) {
            int cell = plan.terrain(x, v);
            if (cell == 0 || Math.abs(surface(cell) - level) > 3 || water(cell) > 0 && surface(cell) >= level) return false;
        }
        return true;
    }
}
