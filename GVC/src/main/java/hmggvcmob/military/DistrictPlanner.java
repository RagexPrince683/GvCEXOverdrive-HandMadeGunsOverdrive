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
            case CITY: return networkReach();
            case TOWN: return Math.min(144, networkReach());
            case SMALL_FORTIFIED_POSITION: maximum = 24; break;
            case LARGE_FORTIFIED_POSITION: maximum = 81; break;
            default: maximum = 112; break;
        }
        return Math.min(maximum, SettlementDevelopment.extent / 2) + 7;
    }

    static int networkReach() { return SettlementDevelopment.networkExtent / 2 + 24; }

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
        SettlementArchetype archetype = requested == null ? select(definition, profile, homeland, climate, zone, shore >= 0, random) : requested;
        if (coastal(archetype) && shore >= 0) rotation = shore;
        if (requested == null && (archetype == AIRFIELD || archetype == HELICOPTER_BASE)) {
            RegionalGeography terrain = RegionalGeography.of(world);
            int best = Integer.MAX_VALUE;
            for (int d = 0; d < 4; d++) {
                int cx = x + DX[d] * 54, cz = z + DZ[d] * 54;
                int score = terrain.siteCost(world, cx, cz, 23, false)
                        + terrain.siteCost(world, cx + DZ[d] * 41, cz + DX[d] * 41, 8, false)
                        + terrain.siteCost(world, cx - DZ[d] * 41, cz - DX[d] * 41, 8, false);
                if (score < best) { best = score; rotation = d + 2 & 3; }
            }
        }
        if (requested == null && (archetype == ROAD_CHECKPOINT || archetype == BORDER_CHECKPOINT)) {
            RegionalGeography terrain = RegionalGeography.of(world);
            int east = terrain.siteCost(world, x + 9, z, 3, false) + terrain.siteCost(world, x - 9, z, 3, false);
            int north = terrain.siteCost(world, x, z + 9, 3, false) + terrain.siteCost(world, x, z - 9, 3, false);
            rotation = (east < north ? 1 : 0) + (rotation & 2);
        }
        DistrictPlan plan = new DistrictPlan(x, z, rotation, definition, homeland, climate, zone, requested != null,
                archetype, profile.grammar);
        new DistrictPlanner(plan, profile, random).layout(world, definition);
        plan.index();
        return plan;
    }

    private static boolean coastal(SettlementArchetype a) {
        return a == COASTAL_CITY || a == FISHING_VILLAGE || a == NAVAL_BASE || a == TRADING_PORT
                || a == INDUSTRIAL_PORT || a == COASTAL_TOWN;
    }

    private static SettlementArchetype select(MilitarySites.Definition site, Profile profile, String homeland, String climate, Zone zone,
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
                if (site.borderOnly && random.nextInt(3) == 0) return BORDER_CHECKPOINT;
                if (site.fieldwork || site.layout.contains("TRENCH")) return TRENCH_POSITION;
                if (site.borderOnly) return BORDER_CHECKPOINT;
                if (profile.grammar == Grammar.BASTION) return chooseOutpost(random, BUNKER_POST, OBSERVATION_POST, SUPPLY_POSITION);
                if ("WAYSTATION".equals(site.layout)) return chooseOutpost(random, ROAD_CHECKPOINT, OBSERVATION_POST,
                        "insurgency".equals(homeland) ? PATROL_SHELTER : SIGNAL_POST);
                return chooseOutpost(random, profile.grammar == Grammar.IMPERIAL ? SIGNAL_POST : PATROL_SHELTER,
                        BUNKER_POST, SUPPLY_POSITION);
            default:
                if (profile.grammar == Grammar.BASTION) return FORWARD_BASE;
                SettlementArchetype base = "FORWARD_BASE".equals(site.layout) ? FORWARD_BASE
                        : site.width < 25 ? ENCAMPMENT : PERMANENT_BASE;
                if ("insurgency".equals(homeland)) base = ENCAMPMENT;
                if (zone != Zone.FRONTIER && ("maritime".equals(homeland) || "boreal".equals(homeland)) && site.width >= 30)
                    base = PERMANENT_BASE;
                boolean depot = "DEPOT".equals(site.layout) || "CONTRACT_YARD".equals(site.layout);
                int navy = "maritime".equals(homeland) ? 4 : "boreal".equals(homeland) ? 2 : 1;
                int aviation = "maritime".equals(homeland) || "boreal".equals(homeland) ? 3
                        : "insurgency".equals(homeland) ? 0 : 1;
                return profile.select(random, base, base, 52, LOGISTICS_DEPOT, depot || "boreal".equals(homeland) ? 40 : 7,
                        ARMORED_BASE, depot ? 22 : 6, NAVAL_BASE, water ? navy * special * profile.coastal / 100 : 0,
                        AIRFIELD, severe ? 0 : aviation * special, HELICOPTER_BASE, "free_company".equals(homeland) ? 2 * special : special,
                        ENCAMPMENT, zone == Zone.FRONTIER || "free_company".equals(homeland) ? 24 : 10);
        }
    }

    private static SettlementArchetype chooseOutpost(Random random, SettlementArchetype a, SettlementArchetype b, SettlementArchetype c) {
        int roll = random.nextInt(5);
        return roll < 2 ? a : roll < 4 ? b : c;
    }

    private void layout(World world, MilitarySites.Definition definition) {
        SettlementCategory category = definition.category();
        boolean city = category == SettlementCategory.CITY && plan.requested != AIRFIELD && plan.requested != HELICOPTER_BASE
                && plan.requested != NAVAL_BASE;
        boolean small = category == SettlementCategory.SMALL_FORTIFIED_POSITION;
        boolean large = category == SettlementCategory.LARGE_FORTIFIED_POSITION;
        boolean air = plan.requested == AIRFIELD;
        boolean helicopter = plan.requested == HELICOPTER_BASE;
        boolean coast = coastal(plan.requested);
        boolean military = category == SettlementCategory.MILITARY_INSTALLATION || air || helicopter || plan.requested == NAVAL_BASE;
        if (small || large || plan.grammar == Grammar.BASTION || military && !air && !coast && !helicopter) {
            militaryLayout(definition, small, large);
            return;
        }
        if (!military && !coast && !plan.preview && plan.streets && plan.requested != SALVAGE_YARD) {
            distributed(world, category);
            return;
        }
        int nominal = city ? 34 : small ? 16 : large ? 23 : military ? 28 : 26;
        int half = Math.max(small ? 12 : 20, nominal * SettlementDevelopment.scale * profile.scale / 10000);
        int extent = SettlementDevelopment.extent;
        half = Math.min(half, city ? Math.min(38, extent / 6) : small ? 20 : Math.min(31, extent / 4));
        if (air || coast) half = Math.min(half, Math.max(18, extent / 6));
        if (large) half = Math.min(half, plan.grammar == Grammar.BASTION ? 26 : 23);
        if (city && !coast) half = Math.max(half, Math.min(SiteCatalog.hubRadius(plan), extent / 6));
        if (!small) half = Math.max(half,Math.min(extent/4,SiteCatalog.minimumRadius(plan,large || military)));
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
        if (city && coast && plan.streets && !plan.preview) {
            int limit = Math.min(SettlementDevelopment.networkExtent, plan.zone == Zone.HEARTLAND ? 1024 : 512);
            int direction = random.nextInt(4);
            for (District extra : new District[]{District.ROWS, District.GARDENS, District.WORKS, District.COMMON, District.COURTS})
                if (!annex(world, extra, 23, limit, direction, true, 4)) break;
        }
        for (int i = 0; i < plan.districts.size(); i++) if (i != plan.special) neighborhood(plan.districts.get(i), city, large);
    }

    private void distributed(World world, SettlementCategory category) {
        boolean city = category == SettlementCategory.CITY;
        boolean hamlet = plan.requested == HAMLET || plan.requested == FRONTIER_TOWN;
        int half = Math.max(13, Math.min(city ? 25 : 20, (city ? 24 : hamlet ? 15 : 19)
                * SettlementDevelopment.scale * profile.scale / 10000));
        int extent = Math.min(SettlementDevelopment.networkExtent, city ? (plan.zone == Zone.HEARTLAND ? 1024 : 512)
                : hamlet ? 96 : 256);
        District main = plan.requested == FARM_TOWN ? District.FARMS : District.CIVIC;
        // Only the principal city address takes the full assembly. Annexes retain
        // their normal budget, connection gate, and independent terrain survey.
        int annexHalf=half;
        half=Math.max(half,Math.min(SiteCatalog.minimumRadius(plan,false),extent/4));
        if (city) half = Math.max(half, Math.min(SiteCatalog.hubRadius(plan), extent / 4));
        Area root = new Area(new Box(-half, -half, half * 2, half * 2), main, -1, 0);
        plan.districts.add(root);
        District homes = plan.grammar == Grammar.BOARD || plan.grammar == Grammar.SHADE || plan.grammar == Grammar.IMPERIAL
                ? District.COURTS : District.ROWS;
        if (plan.version >= 6) {
            switch (plan.grammar) {
                case BOARD: case BRICK: homes = District.ROWS; break;
                case GALLERY: case FRAME: homes = District.COURTS; break;
                case TIMBER: homes = city ? District.ROWS : District.GARDENS; break;
                default: break;
            }
        }
        District[] program = city ? new District[]{District.MARKET, homes, District.GARDENS,
                plan.requested == INDUSTRIAL_CITY ? District.WORKS : District.CAMPUS, homes, District.COMMON,
                District.FARMS, District.WORKS, homes, District.MARKET, District.GARDENS}
                : hamlet ? new District[]{District.GARDENS} : new District[]{District.GARDENS, District.MARKET,
                plan.requested == FARM_TOWN ? District.FARMS : District.COMMON, District.ROWS};
        District[] authored = SiteCatalog.expansion(plan,city,hamlet);
        if (authored != null) {
            program = authored;
            // An industrial request must reserve its works in the first four addresses.
            if (plan.requested == INDUSTRIAL_CITY) {
                for (int i = 4; i < program.length; i++) if (program[i] == District.WORKS) {
                    program[i] = program[3];
                    program[3] = District.WORKS;
                    break;
                }
            }
            if (plan.requested == FARM_TOWN && !hamlet) program[2] = District.FARMS;
        }
        int target = city ? Math.min(program.length, 4 + (MilitaryConfig.modularCityMax + MilitaryConfig.modularCityMin) / 5)
                : program.length;
        int firstDirection = random.nextInt(4);
        for (int n = 0; n < target; n++) {
            if (program[n] == District.OUTLYING) {
                SiteCatalog.Layout order = SiteCatalog.independentOrder(plan, District.OUTLYING);
                if (order != null) annex(world, program[n], order.radius, extent, firstDirection, city, n);
            } else if (!annex(world, program[n], annexHalf, extent, firstDirection, city, n)) break;
        }
        for (Area area : plan.districts) neighborhood(area, city, false);
    }

    private boolean annex(World world, District program, int half, int extent, int firstDirection, boolean city, int stage) {
        RegionalGeography terrain = RegionalGeography.of(world);
        Area best = null;
        int bestDirection = 0, bestCost = Integer.MAX_VALUE;
        DevelopmentRoad.Class road = city ? DevelopmentRoad.Class.MAIN : DevelopmentRoad.Class.RURAL;
        for (int parent = 0; parent < plan.districts.size(); parent++) {
            Area source = plan.districts.get(parent);
            if (parent == plan.special || source.district == District.OUTLYING) continue;
            for (int j = 0; j < 4; j++) {
                int direction = firstDirection + j & 3;
                if ((source.links & 1 << direction) != 0) continue;
                int[] entry = gate(plan, source.box, direction);
                for (int gap : new int[]{16, 32, 56}) for (int offset : new int[]{0, -12, 12}) {
                    int length = source.box.w / 2 + half + gap;
                    int u = source.box.midX() + DX[direction] * length + DZ[direction] * offset;
                    int v = source.box.midZ() + DZ[direction] * length + DX[direction] * offset;
                    if (Math.max(Math.abs(u), Math.abs(v)) + half > extent / 2 + 12) continue;
                    Box bounds = new Box(u - half, v - half, 2 * half, 2 * half);
                    Box buffer = new Box(bounds.x - 10, bounds.z - 10, bounds.w + 20, bounds.d + 20);
                    if (plan.districts.stream().anyMatch(a -> a.box.intersects(buffer))) continue;
                    int x = plan.wx(u, v), z = plan.wz(u, v);
                    if (!MilitarySites.proceduralAt(world, x, z) || MilitarySites.fixedOverlap(world, x - half, z - half, x + half, z + half)) continue;
                    int coast = terrain.siteCost(world, x, z, half - 4, false);
                    int cost = coast + gap / 3 + Math.abs(offset) / 2 + (stage < 3 ? parent * 10 : (parent == 0 ? 12 : 0));
                    if (cost >= bestCost || coast > 170) continue;
                    int side = direction + 2 & 3;
                    int[] exit = gate(plan, bounds, side);
                    DevelopmentRoad.Survey survey = (wx, wz) -> {
                        int lx = plan.u(wx, wz), lz = plan.v(wx, wz);
                        if (!MilitarySites.proceduralAt(world, wx, wz) || MilitarySites.fixedOverlap(world, wx, wz, wx, wz)) return 0;
                        if (isGate(entry, wx, wz) || isGate(exit, wx, wz)) return terrain.column(world, wx, wz);
                        if (bounds.contains(lx, lz)) return 0;
                        for (Area prior : plan.districts) if (prior.box.contains(lx, lz)) return 0;
                        return terrain.column(world, wx, wz);
                    };
                    int[] path = DevelopmentRoad.alignment(survey, entry[0], entry[1], exit[0], exit[1], 15, road);
                    if (path == null || path.length > 2 * (gap + Math.abs(offset) + 32)) continue;
                    DevelopmentRoad access = DevelopmentRoad.grade(road, path, survey,
                            surface(survey.column(entry[0], entry[1])), surface(survey.column(exit[0], exit[1])));
                    if (access == null) continue;
                    best = new Area(bounds, program, parent, 1 << side);
                    best.access = access;
                    best.accessSide = side;
                    bestDirection = direction;
                    bestCost = cost;
                }
            }
        }
        if (best == null) return false;
        plan.districts.get(best.parent).links |= 1 << bestDirection;
        plan.districts.add(best);
        return true;
    }

    private static boolean isGate(int[] gate, int x, int z) {
        return Math.abs(gate[0] - x) <= 3 && Math.abs(gate[1] - z) <= 3;
    }

    private static int[] gate(DistrictPlan plan, Box b, int side) {
        int u = side == 3 ? b.x : side == 1 ? b.endX() - 1 : b.midX();
        int v = side == 0 ? b.z : side == 2 ? b.endZ() - 1 : b.midZ();
        return new int[]{plan.wx(u, v), plan.wz(u, v)};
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

    private void militaryLayout(MilitarySites.Definition definition, boolean small, boolean large) {
        boolean trench = plan.requested == TRENCH_POSITION || large && plan.grammar != Grammar.BASTION;
        if (small) {
            boolean checkpoint = plan.requested == ROAD_CHECKPOINT || plan.requested == BORDER_CHECKPOINT;
            // Patrol quarters need the full depth of the smallest occupied wing.
            int half = SiteCatalog.founded(plan) && plan.requested == PATROL_SHELTER ? 20
                    : checkpoint || trench || SiteCatalog.founded(plan) ? 13 : 10;
            Area area = new Area(new Box(-half, -half, 2 * half, 2 * half), District.FORT, -1, checkpoint ? 5 : 0);
            plan.districts.add(area);
            if (plan.requested == TRENCH_POSITION && SiteCatalog.founded(plan)) {
                SiteCatalog.Layout works=SiteCatalog.independentOrder(plan, District.FORT);
                if (works!=null) {
                    SiteCatalog.independent(area,works);
                    return;
                }
            }
            addSurface(area, checkpoint ? Use.LOCAL : Use.WALK, -2, checkpoint || SiteCatalog.founded(plan) ? -half : -4, 5,
                    checkpoint || SiteCatalog.founded(plan) ? 2 * half : half + 4, checkpoint || SiteCatalog.founded(plan));
            Family duty;
            switch (plan.requested) {
                case ROAD_CHECKPOINT: case BORDER_CHECKPOINT: duty = CHECKPOINT; break;
                case OBSERVATION_POST: duty = GUARD_TOWER; break;
                case PATROL_SHELTER: duty = FIELD_BARRACKS; break;
                case SIGNAL_POST: duty = SIGNAL_STATION; break;
                case SUPPLY_POSITION: duty = SUPPLY_TENT; break;
                case BUNKER_POST: duty = BUNKER; break;
                case TRENCH_POSITION: duty = TRENCH; break;
                default: duty = GUARDHOUSE;
            }
            if (SiteCatalog.founded(plan)) {
                assign(area,new Box(3,-half+1,half-3,2*half-2),3,duty,true);
                if (checkpoint || trench) assign(area,new Box(-half+1,-half+1,half-3,2*half-2),1,GUARD_TOWER,false);
                return;
            }
            Box position = checkpoint ? new Box(3, -7, 9, 13) : new Box(-9, -half + 1, 18, half - 1);
            assign(area, position, checkpoint ? 3 : 2, duty, true);
            if (plan.requested == BORDER_CHECKPOINT) assign(area, new Box(-12, -8, 9, 9), 1, GUARD_TOWER, true);
            if (trench) assign(area, new Box(3, 1, 9, 11), 3, COVERED_TRENCH, false);
            return;
        }
        if (plan.requested == SALVAGE_YARD) {
            Area yard = new Area(new Box(-23, -23, 46, 46), District.FREIGHT, -1, 0);
            plan.districts.add(yard);
            neighborhood(yard, false, false);
            return;
        }
        boolean camp = plan.requested == ENCAMPMENT || "insurgency".equals(plan.homeland);
        int half = camp ? 22 : large || plan.grammar == Grammar.BASTION ? 30 : Math.min(32, Math.max(24, definition.width / 2 + 10));
        half=Math.max(half,SiteCatalog.minimumRadius(plan,true));
        Area area = new Area(new Box(-half, -half, 2 * half, 2 * half), trench ? District.FORT : District.ADMIN, -1, 5);
        plan.districts.add(area);
        if (SiteCatalog.founded(plan)) {
            neighborhood(area, false, true);
            return;
        }
        selectMilitaryFacilities(area, half, trench, camp);
    }

    private void selectMilitaryFacilities(Area area, int half, boolean trench, boolean camp) {
        int road = camp || trench ? 2 : 3;
        addSurface(area, camp || trench ? Use.WALK : Use.SERVICE, -road, -half, 2 * road + 1, 2 * half, !camp && !trench);
        int span = half - road - 3;
        Box nw = new Box(-half + 2, -half + 2, span, span);
        Box ne = new Box(road + 1, -half + 2, span, span);
        Box sw = new Box(-half + 2, road + 1, span, span);
        Box se = new Box(road + 1, road + 1, span, span);
        if (trench) {
            assign(area, nw, 2, COVERED_TRENCH, true);
            assign(area, ne, 2, TRENCH, true);
            assign(area, sw, 0, BUNKER, false);
            assign(area, se, 0, GUARD_TOWER, false);
        } else if (camp) {
            assign(area, nw, 2, COMMAND_TENT, true);
            assign(area, ne, 2, PERSONNEL_TENT, true);
            assign(area, sw, 0, MEDICAL_TENT, false);
            assign(area, se, 0, SUPPLY_TENT, true);
            assign(area, new Box(-half + 1, -2, span - 1, 6), 1, MAINTENANCE_SHELTER, false);
            if (plan.defenses) addSurface(area, Use.TERRACE, -half + 2, -half, span - 1, 1, false);
        } else if (plan.requested == LOGISTICS_DEPOT) {
            assign(area, nw, 2, QUARTERMASTER, true);
            assign(area, ne, 2, WAREHOUSE, true);
            assign(area, sw, 0, TRANSPORT_DEPOT, true);
            space(area, Use.YARD, se, false, FREIGHT_YARD);
        } else {
            assign(area, nw, 2, HEADQUARTERS, true);
            assign(area, ne, 2, BARRACKS, true);
            assign(area, sw, 0, plan.grammar == Grammar.BASTION ? AMMUNITION_BUNKER : GARAGE, true);
            assign(area, se, 0, plan.requested == ARMORED_BASE ? MAINTENANCE_SHELTER : MEDICAL_TENT, false);
            if (plan.defenses && (plan.grammar == Grammar.BASTION || plan.grammar == Grammar.IMPERIAL))
                defensiveFront(area, 0, 0, half);
        }
    }

    private void neighborhood(Area a, boolean city, boolean fortified) {
        if (a.district == District.OUTLYING) {
            SiteCatalog.independent(a, SiteCatalog.independentOrder(plan, a.district));
            return;
        }
        int x = a.box.midX(), z = a.box.midZ(), half = a.box.w / 2;
        boolean urban = city || a.district == District.MARKET || a.district == District.COURTS;
        boolean work = a.district == District.WORKS || a.district == District.MOTOR || a.district == District.FREIGHT;
        int halfRoad = work ? 5 : city ? 4 : 3;
        int radius = SiteCatalog.streetRadius(plan,a,city);
        if (radius > 0) halfRoad = Math.min(radius, half - 10);
        int end = radius > 0 ? half - 1 : urban ? half - 4 : half - 2;
        int setback = halfRoad + 1;
        int span = half - (radius > 0 ? (fortified ? 5 : 1) : urban ? 7 : 3) - setback;
        span = Math.max(span,8);
        int arms = radius > 0 ? SiteCatalog.armMask(plan,a,span) : 0;
        for (int d = 0; d < 4; d++) {
            boolean linked = (a.links & 1 << d) != 0;
            boolean exteriorAccess = a.parent == -1 && (d == 0 || d == 2);
            if (linked || exteriorAccess || (radius>0 ? (arms & 1 << d)!=0 : urban)) {
                int length = linked || exteriorAccess ? half : end;
                int min = d == 0 || d == 3 ? -length : 0;
                addSurface(a, d % 2 == 0 || work ? Use.STREET : Use.LOCAL, x + (d % 2 == 0 ? -halfRoad : min),
                        z + (d % 2 == 0 ? min : -halfRoad), d % 2 == 0 ? 2 * halfRoad + 1 : length + (d == 3 ? 1 : 0),
                        d % 2 == 0 ? length + (d == 0 ? 1 : 0) : 2 * halfRoad + 1,
                        a.access != null ? d == a.accessSide : exteriorAccess && (d == 2 || plan.preview) || linked && (a.parent >= 0 || plan.preview || plan.coast()));
            }
        }
        if (radius == 0 && !urban && (a.links & 10) == 0) {
            addSurface(a, Use.LOCAL, x - end, z - halfRoad, 2 * end + 1, 2 * halfRoad + 1, true);
        }

        if (urban && radius == 0) {
            int edge = half - 4;
            addSurface(a, Use.LOCAL, x - edge, z - edge - 1, edge * 2 + 1, 3, false);
            addSurface(a, Use.SERVICE, x - edge, z + edge - 1, edge * 2 + 1, 3, false);
            addSurface(a, Use.LOCAL, x - edge - 1, z - edge, 3, edge * 2 + 1, false);
            addSurface(a, Use.SERVICE, x + edge - 1, z - edge, 3, edge * 2 + 1, false);
        }
        Box nw = new Box(x - setback - span, z - setback - span, span, span);
        Box ne = new Box(x + setback, z - setback - span, span, span);
        Box sw = new Box(x - setback - span, z + setback, span, span);
        Box se = new Box(x + setback, z + setback, span, span);
        boolean root = a.parent == -1;
        if (SiteCatalog.planLots(plan, a, x, z, setback, span)) {
            if (fortified && plan.defenses && (plan.grammar==Grammar.BASTION || plan.grammar==Grammar.IMPERIAL))
                defensiveFront(a,x,z,half);
            return;
        }
        if (SiteCatalog.founded(plan)) {
            // A failed founding order must stay visible to terrain resolution.
            Piece missing=new Piece(Use.BUILDING,nw,null,2,0,0,true,false);
            missing.request=new String[]{"unavailable."+a.district.name().toLowerCase(java.util.Locale.ROOT)};
            missing.site=nw;
            a.pieces.add(missing);
            return;
        }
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
                assign(a, se, 0, MARKET, city);
                break;
            case ROWS:
                if (city) assign(a, nw, 2, TOWNHOUSE, true);
                else rows(a, nw, 2, TOWNHOUSE);
                rows(a, ne, 2, TOWNHOUSE);
                rows(a, se, 0, choose(TOWNHOUSE, MIXED_USE, STORE));
                publicSpace(a, sw, true);
                break;
            case COURTS:
                assign(a, nw, 2, APARTMENTS, city);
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
                space(a, Use.YARD, se, false, TRAINING_YARD);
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
        if (plan.version >= 6) {
            // Keep more of the actual row-house frontage inside the existing block.
            // A 24-cell infill site supports a pair of shops with an inhabited upper floor.
            number = Math.max(2, Math.min(4, b.w / 11));
        }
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
        String[] request = plan.version >= DistrictPlan.VERSION ? SiteCatalog.capabilities(plan,f) : null;
        if (request != null) {
            // Keep the surveyed frontage available until a compatible address is pinned.
            building(a, f, b, face, 1, required, false);
            return;
        }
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
        Piece piece = new Piece(Use.BUILDING, b, f, face, MilitaryConfig.modularVariation ? random.nextInt(256) : 0,
                size, required, joined);
        if (plan.version >= DistrictPlan.VERSION) {
            String[] needs = SiteCatalog.capabilities(plan,f);
            if (needs != null) {
                piece.request = needs.clone();
                piece.site = b;
            }
        }
        a.pieces.add(piece);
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
        if (runOut == 0 || a.level == plan.datum || a.access != null) return a.level;
        return a.level + Math.round((plan.datum - a.level) * Math.min(10, runOut + 1) / 10F);
    }
}
