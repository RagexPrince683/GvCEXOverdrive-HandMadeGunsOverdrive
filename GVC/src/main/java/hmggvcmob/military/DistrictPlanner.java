package hmggvcmob.military;

import net.minecraft.world.World;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static hmggvcmob.military.DistrictPlan.*;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementArchetype.*;
import static hmggvcmob.military.SettlementDevelopment.District;
import static hmggvcmob.military.SettlementDevelopment.Grammar;
import static hmggvcmob.military.SettlementDevelopment.Profile;
import static hmggvcmob.military.SettlementDevelopment.Zone;

/** Reserves shared streets first, then assigns block fronts, yards and building programs. */
final class DistrictPlanner {
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};
    static final int RUNWAY_WIDTH = 27, RUNWAY_LENGTH = 104;
    private final DistrictPlan plan;
    private final Profile profile;
    private final Random random;

    private DistrictPlanner(DistrictPlan plan, Profile profile, Random random) {
        this.plan = plan; this.profile = profile; this.random = random;
    }

    static int reach(MilitarySites.Definition definition) {
        int maximum;
        switch (definition.category()) {
            case CITY: maximum = 120; break;
            case TOWN: maximum = 96; break;
            case SMALL_FORTIFIED_POSITION: maximum = 24; break;
            case LARGE_FORTIFIED_POSITION: maximum = 81; break;
            default: maximum = 112; break;
        }
        return Math.min(maximum, SettlementDevelopment.extent / 2) + 7;
    }

    static int shore(World world, int x, int z) {
        int best = 0, face = -1;
        for (int d = 0; d < 4; d++) {
            int ocean = 0, river = 0;
            for (int radius = 16; radius <= 80; radius += 16) for (int cross = -16; cross <= 16; cross += 16) {
                String biome = MilitarySites.biome(world, x + DX[d] * radius + DZ[d] * cross,
                        z + DZ[d] * radius + DX[d] * cross);
                if ("ocean".equals(biome)) ocean++;
                if ("river".equals(biome)) river++;
            }
            int score = ocean >= 5 ? 12 + ocean : river >= 3 ? river : 0;
            if (score > best) { best = score; face = (d + 2) & 3; }
        }
        return face;
    }

    static DistrictPlan create(World world, int x, int z, int rotation, MilitarySites.Definition definition, String homeland,
                               Zone zone, SettlementArchetype requested) {
        Random random = MilitarySites.random(world, x, z, 0x21A308D2D45B3CFAL);
        String climate = MilitarySites.biome(world, x, z);
        Profile profile = SettlementDevelopment.profile(homeland);
        int shore = requested == null || coastal(requested) ? shore(world, x, z) : -1;
        SettlementArchetype archetype = requested == null ? select(definition, profile, climate, zone, shore >= 0, random) : requested;
        if (coastal(archetype) && shore >= 0) rotation = shore;
        DistrictPlan plan = new DistrictPlan(x, z, rotation, definition, homeland, climate, zone, requested != null,
                archetype, profile.grammar);
        new DistrictPlanner(plan, profile, random).layout(definition);
        plan.index();
        return plan;
    }

    private static boolean coastal(SettlementArchetype a) {
        return a == COASTAL_CITY || a == FISHING_VILLAGE || a == NAVAL_BASE || a == TRADING_PORT
                || a == INDUSTRIAL_PORT || a == COASTAL_TOWN;
    }

    private static SettlementArchetype select(MilitarySites.Definition site, Profile profile, String climate, Zone zone,
                                              boolean water, Random random) {
        if (site.classification == Occupation.Classification.ABANDONED) return SALVAGE_YARD;
        boolean severe = "hills".equals(climate) || "swamp".equals(climate) || "jungle".equals(climate);
        int coastal = water ? MilitaryConfig.modularCoastalChance * profile.coastal / 100 : 0;
        int special = MilitaryConfig.modularSpecialChance;
        switch (site.category()) {
            case CITY:
                return profile.select(random, COMMERCIAL_CITY, COMMERCIAL_CITY, 48,
                        INDUSTRIAL_CITY, "industrial".equals(site.palette) ? 62 : 22, GARRISON_CITY, 16, COASTAL_CITY, coastal,
                        INDUSTRIAL_PORT, coastal / 3);
            case TOWN:
                if (zone == Zone.FRONTIER) return profile.select(random, FRONTIER_TOWN, FRONTIER_TOWN, 50,
                        FISHING_VILLAGE, coastal / 4, HAMLET, 40);
                return profile.select(random, MARKET_TOWN, MARKET_TOWN, site.width > 24 ? 46 : 23, HAMLET, 22,
                        FARM_TOWN, "FARM".equals(site.layout) ? 75 : severe ? 0 : profile.rural / 5,
                        FISHING_VILLAGE, coastal / 3, COASTAL_TOWN, coastal / 3, TRADING_PORT, coastal / 3);
            case LARGE_FORTIFIED_POSITION: return FORTIFIED_COMPLEX;
            case SMALL_FORTIFIED_POSITION:
                return site.fieldwork || site.layout.contains("TRENCH") ? TRENCH_POSITION : OUTPOST;
            default:
                if (profile.grammar == Grammar.BASTION) return FORWARD_BASE;
                SettlementArchetype base = "FORWARD_BASE".equals(site.layout) ? FORWARD_BASE
                        : site.width < 25 ? ENCAMPMENT : PERMANENT_BASE;
                boolean depot = "DEPOT".equals(site.layout) || "CONTRACT_YARD".equals(site.layout);
                return profile.select(random, base, base, 65, LOGISTICS_DEPOT, depot ? 45 : 5, ARMORED_BASE, depot ? 22 : 5,
                        NAVAL_BASE, water ? special * profile.coastal / 100 : 0, AIRFIELD, severe ? 0 : special,
                        HELICOPTER_BASE, special);
        }
    }

    private void layout(MilitarySites.Definition definition) {
        SettlementCategory category = definition.category();
        boolean city = category == SettlementCategory.CITY && plan.requested != AIRFIELD && plan.requested != HELICOPTER_BASE
                && plan.requested != NAVAL_BASE;
        boolean small = category == SettlementCategory.SMALL_FORTIFIED_POSITION;
        boolean large = category == SettlementCategory.LARGE_FORTIFIED_POSITION;
        boolean air = plan.requested == AIRFIELD;
        boolean helicopter = plan.requested == HELICOPTER_BASE;
        boolean coast = coastal(plan.requested);
        boolean military = category == SettlementCategory.MILITARY_INSTALLATION || air || helicopter || plan.requested == NAVAL_BASE;
        int nominal = city ? 34 : small ? 16 : large ? 23 : military ? 28 : 26;
        int half = Math.max(small ? 12 : 20, nominal * SettlementDevelopment.scale * profile.scale / 10000);
        int extent = SettlementDevelopment.extent;
        half = Math.min(half, city ? Math.min(38, extent / 6) : small ? 20 : Math.min(31, extent / 4));
        if (air || coast) half = Math.min(half, Math.max(18, extent / 6));
        if (large) half = Math.min(half, plan.grammar == Grammar.BASTION ? 26 : 23);
        int step = 2 * half;
        District core = city || !military && !small && !large ? District.CIVIC : small || large ? District.FORT : District.ADMIN;
        if (plan.requested == SALVAGE_YARD || plan.requested == LOGISTICS_DEPOT) core = District.FREIGHT;
        if (plan.requested == FARM_TOWN) core = District.FARMS;
        if (plan.grammar == Grammar.BASTION) core = District.FORT;

        Map<Integer, Spec> blocks = new LinkedHashMap<>();
        blocks.put(0, new Spec(0, 0, core, -1));
        Set<District> districts = EnumSet.of(core);
        if (city) {
            add(blocks, districts, -1, 0, District.MARKET, 0);
            add(blocks, districts, 1, 0, plan.grammar == Grammar.BOARD || plan.grammar == Grammar.SHADE
                    || plan.grammar == Grammar.IMPERIAL ? District.COURTS : District.ROWS, 0);
            add(blocks, districts, 0, -1, plan.requested == INDUSTRIAL_CITY || plan.requested == INDUSTRIAL_PORT
                    ? District.WORKS : plan.requested == GARRISON_CITY ? District.ADMIN : District.CAMPUS, 0);
            if (!coast) add(blocks, districts, 0, 1, District.GARDENS, 0);
            int citySize = MilitaryConfig.modularCityMin + random.nextInt(1 + MilitaryConfig.modularCityMax - MilitaryConfig.modularCityMin);
            if (MilitaryConfig.modularDensity >= 60 && extent >= 156 && citySize >= 10) {
                add(blocks, districts, -1, -1, optional(districts), 1);
                if (citySize >= 14) add(blocks, districts, 1, -1, optional(districts), 2);
                if (!coast && citySize >= 17 && plan.grammar != Grammar.TIMBER) {
                    add(blocks, districts, 1, 1, optional(districts), 2);
                }
            }
        } else if (!small) {
            District east = large && plan.grammar != Grammar.BASTION ? District.FORT
                    : large || military ? District.BARRACKS : District.GARDENS;
            if (plan.requested != HAMLET && plan.requested != FRONTIER_TOWN || plan.zone != Zone.FRONTIER) {
                add(blocks, districts, 1, 0, east, 0);
            }
            if (military || large && plan.grammar == Grammar.BASTION || plan.requested == FARM_TOWN || !coast && plan.requested == MARKET_TOWN) {
                add(blocks, districts, -1, 0, large ? District.WORKS : military ? District.MOTOR
                        : plan.requested == FARM_TOWN ? District.FARMS : District.MARKET, 0);
            }
            if (military && !air && !helicopter && !coast && !large && extent >= step * 3
                    && plan.requested != ENCAMPMENT && plan.requested != SALVAGE_YARD) {
                add(blocks, districts, 0, -1, plan.grammar == Grammar.BASTION ? District.WORKS : District.FREIGHT, 0);
            }
        }

        for (Spec spec : blocks.values()) {
            int links = 0;
            for (int d = 0; d < 4; d++) if (blocks.containsKey(code(spec.x + DX[d], spec.z + DZ[d]))) links |= 1 << d;
            if (spec.parent == -1 && (coast || helicopter || air)) links |= 1 << 2;
            Area area = new Area(new Box(spec.x * step - half, spec.z * step - half, step, step), spec.district, spec.parent, links);
            plan.districts.add(area);
            if (small) outpost(area);
            else neighborhood(area, city, large);
        }

        if (coast || air || helicopter) {
            plan.special = plan.districts.size();
            Area area;
            if (coast) {
                int waterReach = Math.min(76, extent / 2 - half);
                area = new Area(new Box(-half, half, step, waterReach), District.WATER, 0, 1);
            } else if (air) {
                int airportLength = Math.min(RUNWAY_LENGTH + Math.max(10, plan.earthworkWidth * 2), extent);
                area = new Area(new Box(-airportLength / 2, half, airportLength,
                        Math.min(65 + plan.earthworkWidth, extent / 2 - half)), District.AIR, 0, 1);
            } else {
                area = new Area(new Box(-half, half, step, step), District.AIR, 0, 1);
            }
            plan.districts.add(area);
        }
    }

    private District optional(Set<District> placed) {
        District candidate = profile.district(random, placed);
        switch (candidate) {
            case AIR: case WATER: case FORT: case MOTOR: case BARRACKS: return District.COMMON;
            default: return candidate;
        }
    }

    private static int code(int x, int z) { return x * 16 + z; }

    private static void add(Map<Integer, Spec> blocks, Set<District> districts, int x, int z, District district, int parent) {
        blocks.put(code(x, z), new Spec(x, z, district, parent));
        districts.add(district);
    }

    private static final class Spec {
        final int x, z, parent;
        final District district;
        Spec(int x, int z, District district, int parent) { this.x = x; this.z = z; this.district = district; this.parent = parent; }
    }

    private void outpost(Area area) {
        int mid = area.box.midZ();
        addSurface(area, Use.LOCAL, -2, mid - 1, 5, area.box.d / 2 + 1, true);
        assign(area, new Box(-8, mid - 11, 17, 10), 2, plan.requested == TRENCH_POSITION ? TRENCH : GUARDHOUSE, true);
        if (area.box.w >= 29) {
            assign(area, new Box(-14, mid + 2, 10, 11), 1, plan.grammar == Grammar.BASTION ? BUNKER : GUARD_TOWER, false);
            assign(area, new Box(4, mid + 2, 10, 11), 3, SUPPLY_TENT, false);
        }
    }

    private void neighborhood(Area a, boolean city, boolean fortified) {
        int x = a.box.midX(), z = a.box.midZ(), half = a.box.w / 2;
        boolean urban = city || a.district == District.MARKET || a.district == District.COURTS;
        boolean work = a.district == District.WORKS || a.district == District.MOTOR || a.district == District.FREIGHT;
        int halfRoad = work ? 5 : city ? 4 : 3;
        int end = urban ? half - 4 : half - 2;
        for (int d = 0; d < 4; d++) {
            boolean linked = (a.links & 1 << d) != 0;
            boolean exteriorAccess = a.parent == -1 && (d == 0 || d == 2);
            if (linked || exteriorAccess || urban) {
                int length = linked || exteriorAccess ? half : end;
                int min = d == 0 || d == 3 ? -length : 0;
                addSurface(a, d % 2 == 0 || work ? Use.STREET : Use.LOCAL, x + (d % 2 == 0 ? -halfRoad : min),
                        z + (d % 2 == 0 ? min : -halfRoad), d % 2 == 0 ? 2 * halfRoad + 1 : length + (d == 3 ? 1 : 0),
                        d % 2 == 0 ? length + (d == 0 ? 1 : 0) : 2 * halfRoad + 1, true);
            }
        }
        if (!urban && (a.links & 10) == 0) {
            addSurface(a, Use.LOCAL, x - end, z - halfRoad, 2 * end + 1, 2 * halfRoad + 1, true);
        }

        if (urban) {
            int edge = half - 4;
            addSurface(a, Use.LOCAL, x - edge, z - edge - 1, edge * 2 + 1, 3, false);
            addSurface(a, Use.SERVICE, x - edge, z + edge - 1, edge * 2 + 1, 3, false);
            addSurface(a, Use.LOCAL, x - edge - 1, z - edge, 3, edge * 2 + 1, false);
            addSurface(a, Use.SERVICE, x + edge - 1, z - edge, 3, edge * 2 + 1, false);
        }
        int setback = halfRoad + 1;
        int span = half - (urban ? 7 : 3) - setback;
        if (span < 8) span = 8;
        Box nw = new Box(x - setback - span, z - setback - span, span, span);
        Box ne = new Box(x + setback, z - setback - span, span, span);
        Box sw = new Box(x - setback - span, z + setback, span, span);
        Box se = new Box(x + setback, z + setback, span, span);
        boolean root = a.parent == -1;
        switch (a.district) {
            case CIVIC:
                assign(a, nw, 2, TOWN_HALL, root);
                if (plan.grammar == Grammar.IMPERIAL) {
                    publicSpace(a, sw, false);
                    assign(a, ne, 2, choose(MARKET, COMMUNITY_HALL, OFFICE), false);
                } else {
                    publicSpace(a, ne, false);
                    assign(a, sw, 0, choose(STORE, MARKET, CAFE), false);
                }
                assign(a, se, 0, city ? choose(LIBRARY, COMMUNITY_HALL, FIRE_STATION) : choose(CLINIC, HOUSE, COMMUNITY_HALL), false);
                break;
            case MARKET:
                rows(a, nw, 2, choose(MIXED_USE, STORE, TOWNHOUSE));
                rows(a, sw, 0, choose(CAFE, STORE, TOWNHOUSE));
                assign(a, ne, 2, choose(INN, OFFICE, MARKET), false);
                assign(a, se, 0, MARKET, false);
                break;
            case ROWS:
                rows(a, nw, 2, TOWNHOUSE);
                rows(a, ne, 2, TOWNHOUSE);
                rows(a, se, 0, choose(TOWNHOUSE, MIXED_USE, STORE));
                publicSpace(a, sw, true);
                break;
            case COURTS:
                assign(a, nw, 2, APARTMENTS, false);
                assign(a, ne, 2, city ? choose(APARTMENTS, TOWER_BLOCK) : APARTMENTS, false);
                assign(a, sw, 0, choose(APARTMENTS, TOWNHOUSE), false);
                publicSpace(a, se, true);
                break;
            case GARDENS: case COMMON:
                assign(a, nw, 2, choose(HOUSE, COTTAGE, FARMHOUSE), false);
                assign(a, ne, 2, choose(HOUSE, COTTAGE, TOWNHOUSE), false);
                assign(a, sw, 0, choose(HOUSE, COTTAGE, INN), false);
                publicSpace(a, se, true);
                break;
            case CAMPUS:
                assign(a, nw, 2, SCHOOL, false);
                assign(a, ne, 2, city ? HOSPITAL : CLINIC, false);
                assign(a, sw, 0, choose(LIBRARY, COMMUNITY_HALL, OFFICE), false);
                publicSpace(a, se, true);
                break;
            case WORKS:
                assign(a, nw, 2, FACTORY, plan.requested == INDUSTRIAL_CITY || plan.requested == INDUSTRIAL_PORT);
                assign(a, ne, 2, WAREHOUSE, false);
                assign(a, sw, 0, choose(WORKSHOP, GARAGE, FIRE_STATION), false);
                space(a, Use.YARD, se, false, FREIGHT_YARD);
                break;
            case FREIGHT:
                assign(a, nw, 2, root ? (plan.requested == SALVAGE_YARD ? SALVAGE : QUARTERMASTER) : WAREHOUSE, root);
                assign(a, ne, 2, WAREHOUSE, false);
                assign(a, sw, 0, choose(WORKSHOP, TRANSPORT_DEPOT, FUEL_POINT), false);
                space(a, Use.YARD, se, false, FREIGHT_YARD);
                break;
            case FARMS:
                assign(a, nw, 2, FARMHOUSE, root);
                assign(a, ne, 2, BARN, root);
                space(a, Use.FIELD, sw, root, FIELD);
                if (random.nextBoolean()) assign(a, se, 0, GREENHOUSE, false);
                else space(a, Use.FIELD, se, false, FIELD);
                break;
            case ADMIN:
                assign(a, nw, 2, plan.requested == ENCAMPMENT ? COMMAND_TENT : HEADQUARTERS, root);
                assign(a, ne, 2, QUARTERMASTER, false);
                assign(a, sw, 0, choose(OFFICE_OF_RECRUITMENT, CLINIC, SECURITY_OFFICE), false);
                publicSpace(a, se, false);
                break;
            case BARRACKS:
                assign(a, nw, 2, plan.requested == ENCAMPMENT ? PERSONNEL_TENT : BARRACKS, false);
                assign(a, ne, 2, choose(FIELD_BARRACKS, BARRACKS, MEDICAL_TENT), false);
                assign(a, sw, 0, MESS, false);
                space(a, Use.YARD, se, false, TRAINING_YARD);
                break;
            case MOTOR:
                assign(a, nw, 2, GARAGE, false);
                assign(a, ne, 2, choose(MAINTENANCE_SHELTER, TRANSPORT_DEPOT), false);
                assign(a, sw, 0, choose(ARMORY, AMMUNITION_BUNKER), false);
                space(a, Use.YARD, se, false, MOTOR_POOL);
                break;
            case FORT:
                assign(a, nw, 2, plan.grammar == Grammar.BASTION ? HEADQUARTERS : BUNKER, root);
                assign(a, ne, 2, choose(GUARD_TOWER, AMMUNITION_BUNKER, SIGNAL_STATION), false);
                assign(a, sw, 0, plan.grammar == Grammar.BASTION ? BARRACKS : COVERED_TRENCH, false);
                assign(a, se, 0, choose(CHECKPOINT, FIELD_BARRACKS, ARMORY), false);
                if (plan.defenses && (fortified || plan.grammar == Grammar.BASTION)) defensiveFront(a, x, z, half);
                break;
            default: break;
        }
    }

    private void defensiveFront(Area a, int x, int z, int half) {
        int span = half - 6;
        for (int side : new int[]{-1, 1}) {
            addSurface(a, Use.WALL, x - half + 2, z + side * (half - 3), span, 2, false);
            addSurface(a, Use.WALL, x + 5, z + side * (half - 3), span, 2, false);
        }
    }

    private Family choose(Family first, Family... others) {
        if (!MilitaryConfig.modularVariation) return first;
        int total = profile.family(first);
        for (Family f : others) total += profile.family(f);
        if (total == 0) return first;
        int result = random.nextInt(total) - profile.family(first);
        if (result < 0) return first;
        for (Family f : others) if ((result -= profile.family(f)) < 0) return f;
        return first;
    }

    private void rows(Area a, Box b, int face, Family family) {
        if (b.w < 14 || profile.family(family) == 0 || MilitaryConfig.modularDensity < 45) {
            assign(a, b, face, family, false);
            return;
        }
        int number = Math.min(4, b.w / 7);
        int start = b.x, maxDepth = Math.min(b.d - 3, 13 + random.nextInt(4));
        for (int i = 0; i < number; i++) {
            int width = (b.endX() - start) / (number - i);
            int depth = Math.max(8, maxDepth - (i % 2 == 0 ? 0 : 2));
            int z = face == 2 ? b.endZ() - depth : b.z;
            building(a, family, new Box(start, z, width, depth), face, 1, false, true);
            start += width;
        }
        int back = face == 2 ? b.z : b.endZ() - 2;
        addSurface(a, Use.WALK, b.x, back, b.w, 2, false);
    }

    private void publicSpace(Area a, Box b, boolean green) {
        space(a, green ? Use.GREEN : Use.SQUARE, b, false, green ? PARK : SQUARE);
    }

    private static void space(Area a, Use use, Box b, boolean required, Family family) {
        a.pieces.add(new Piece(use, b, family, 0, 0, 0, required, false));
    }

    private void assign(Area a, Box b, int face, Family f, boolean required) {
        if (!required && (profile.family(f) == 0 || random.nextInt(100) >= MilitaryConfig.modularDensity)) return;
        int size = b.w >= 20 && b.d >= 20 && random.nextInt(100) < SettlementDevelopment.exceptions ? 2
                : b.w >= 14 && b.d >= 14 ? 1 : 0;
        int[] dims = BuildingProgram.dimensions(f, size);
        int maxWidth = face % 2 == 0 ? b.w : b.d;
        int maxDepth = face % 2 == 0 ? b.d : b.w;
        int setback = f.parking() || f == FACTORY || f == WAREHOUSE ? Math.min(8, Math.max(4, maxDepth / 3)) : f == HOSPITAL || f == SCHOOL ? 3
                : f == TOWN_HALL || f == HEADQUARTERS ? (plan.grammar == Grammar.IMPERIAL ? 4 : 2)
                : f == HOUSE || f == FARMHOUSE ? 2 : 0;
        int w = Math.min(dims[0], maxWidth), d = Math.min(dims[1], maxDepth - setback);
        if (d < 8) { setback = 0; d = Math.min(dims[1], maxDepth); }
        Box plot;
        switch (face) {
            case 1: plot = new Box(b.endX() - d - setback, b.midZ() - w / 2, d, w); break;
            case 2: plot = new Box(b.midX() - w / 2, b.endZ() - d - setback, w, d); break;
            case 3: plot = new Box(b.x + setback, b.midZ() - w / 2, d, w); break;
            default: plot = new Box(b.midX() - w / 2, b.z + setback, w, d); break;
        }
        if (setback > 0) {
            boolean vehicle = f.parking() || f == FACTORY || f == WAREHOUSE;
            int access = vehicle ? Math.min(w, 14) : Math.min(w, f == TOWN_HALL || f == HOSPITAL ? 8 : 4);
            Use surface = vehicle ? Use.YARD : Use.WALK;
            if (face == 0 || face == 2) addSurface(a, surface, plot.midX() - access / 2,
                    face == 0 ? b.z : plot.endZ(), access, setback, required);
            else addSurface(a, surface, face == 3 ? b.x : plot.endX(), plot.midZ() - access / 2, setback, access, required);
        }
        building(a, f, plot, face, size, required, false);
        if (f == HOUSE || f == SCHOOL || f == FARMHOUSE || f == HOSPITAL || f == APARTMENTS) {
            if (face == 0 && plot.endZ() < b.endZ()) addSurface(a, Use.TERRACE, plot.x, plot.endZ(), plot.w, 1, false);
            else if (face == 2 && plot.z > b.z) addSurface(a, Use.TERRACE, plot.x, plot.z - 1, plot.w, 1, false);
        }
        if (f == SCHOOL && plot.d + setback + 3 < b.d) {
            addSurface(a, Use.GREEN, b.x, face == 0 ? plot.endZ() + 1 : b.z, b.w, 3, false);
        }
    }

    private void building(Area a, Family f, Box b, int face, int size, boolean required, boolean joined) {
        a.pieces.add(new Piece(Use.BUILDING, b, f, face, MilitaryConfig.modularVariation ? random.nextInt(256) : 0,
                size, required, joined));
    }

    static void addSurface(Area a, Use use, int x, int z, int w, int d, boolean required) {
        if (w > 0 && d > 0) space(a, use, new Box(x, z, w, d), required, null);
    }

    static int streetLevel(DistrictPlan plan, Area a, int u, int v) {
        if (a.contours.length == 25) {
            float x = Math.max(0, Math.min(3.9999F, 4F * (u - a.box.x) / (a.box.w - 1)));
            float z = Math.max(0, Math.min(3.9999F, 4F * (v - a.box.z) / (a.box.d - 1)));
            int ix = (int) x, iz = (int) z, corner = ix + 5 * iz;
            float top = a.contours[corner] + (x - ix) * (a.contours[corner + 1] - a.contours[corner]);
            float bottom = a.contours[corner + 5] + (x - ix) * (a.contours[corner + 6] - a.contours[corner + 5]);
            return Math.round(top + (z - iz) * (bottom - top));
        }
        int distance = Math.max(Math.abs(u - a.box.midX()), Math.abs(v - a.box.midZ()));
        // The middle of a block stays on one terrace. Approaches meet at a shared datum.
        int runOut = Math.max(0, distance - a.box.w / 2 + 10);
        if (runOut == 0 || a.level == plan.datum) return a.level;
        return a.level + Math.round((plan.datum - a.level) * Math.min(10, runOut + 1) / 10F);
    }
}
