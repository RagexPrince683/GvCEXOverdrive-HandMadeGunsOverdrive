package hmggvcmob.military;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;

/** Ordered district programs. The first facility is the mandatory settlement core. */
enum SettlementArchetype {
    HAMLET(TOWN_HALL, COTTAGE, HOUSE, MARKET, COTTAGE, COMMUNITY_HALL, CLINIC),
    FARM_TOWN(FARMHOUSE, BARN, FIELD, MARKET, FIELD, GREENHOUSE, SILO, COTTAGE, WORKSHOP),
    FISHING_VILLAGE(TOWN_HALL, PIER, WATERFRONT_MARKET, HOUSE, CAFE, BOATHOUSE, INN, COASTAL_OBSERVATION),
    FRONTIER_TOWN(MARKET, GUARDHOUSE, COTTAGE, INN, WORKSHOP, FARMHOUSE, FIELD, SIGNAL_STATION),
    MARKET_TOWN(TOWN_HALL, MARKET, STORE, TOWNHOUSE, INN, SCHOOL, CAFE, COMMUNITY_HALL, HOUSE, CLINIC),
    COMMERCIAL_CITY(TOWN_HALL, MARKET, MIXED_USE, SQUARE, LIBRARY, OFFICE, TOWER_BLOCK, SCHOOL, HOSPITAL, CAFE,
            OFFICE, APARTMENTS, FIRE_STATION, SECURITY_OFFICE, WORKSHOP, PARK, HOUSE, TOWNHOUSE, TOWER_BLOCK, MARKET, INN),
    INDUSTRIAL_CITY(TOWN_HALL, FACTORY, WAREHOUSE, APARTMENTS, FREIGHT_YARD, WORKSHOP, STORE, CLINIC,
            MOTOR_POOL, FACTORY, FIRE_STATION, TOWNHOUSE, FUEL_POINT, TRANSPORT_DEPOT, PARK, MARKET, SCHOOL, APARTMENTS, SILO),
    COASTAL_CITY(TOWN_HALL, PIER, WATERFRONT_MARKET, COASTAL_HOTEL, MARKET, NAVAL_DOCK, CAFE, BOATHOUSE,
            COASTAL_OBSERVATION, APARTMENTS, OFFICE, TOWER_BLOCK, FREIGHT_YARD, CLINIC, PARK, STORE, SCHOOL, WAREHOUSE, PIER),
    GARRISON_CITY(TOWN_HALL, HEADQUARTERS, BARRACKS, MARKET, APARTMENTS, QUARTERMASTER, OFFICE_OF_RECRUITMENT,
            MOTOR_POOL, SECURITY_OFFICE, HOSPITAL, PARK, GARAGE, TOWNHOUSE, TRAINING_YARD, TOWER_BLOCK, INN, LIBRARY),
    OUTPOST(GUARDHOUSE, GUARD_TOWER, SUPPLY_TENT, CHECKPOINT),
    ENCAMPMENT(COMMAND_TENT, PERSONNEL_TENT, SUPPLY_TENT, MEDICAL_TENT, FIELD_BARRACKS, MAINTENANCE_SHELTER,
            PERSONNEL_TENT, CHECKPOINT, MESS),
    FORWARD_BASE(HEADQUARTERS, PERSONNEL_TENT, FIELD_BARRACKS, MOTOR_POOL, MEDICAL_TENT, CHECKPOINT, COVERED_TRENCH,
            SUPPLY_TENT, MAINTENANCE_SHELTER, SIGNAL_STATION, GUARD_TOWER),
    PERMANENT_BASE(HEADQUARTERS, BARRACKS, QUARTERMASTER, TRAINING_YARD, MOTOR_POOL, GARAGE, MESS, HOSPITAL,
            OFFICE_OF_RECRUITMENT, WAREHOUSE, ARMORY, GUARD_TOWER, CHECKPOINT),
    ARMORED_BASE(HEADQUARTERS, MOTOR_POOL, GARAGE, MAINTENANCE_SHELTER, BARRACKS, FUEL_POINT,
            ARMORY, TRAINING_YARD, CHECKPOINT, TRANSPORT_DEPOT, AMMUNITION_BUNKER),
    LOGISTICS_DEPOT(QUARTERMASTER, TRANSPORT_DEPOT, WAREHOUSE, FUEL_POINT, FREIGHT_YARD, GARAGE,
            ARMORY, CHECKPOINT, FIELD_BARRACKS, MAINTENANCE_SHELTER),
    HELICOPTER_BASE(HEADQUARTERS, HELIPAD, HANGAR, HELIPAD, FUEL_POINT, BARRACKS, CONTROL_TOWER, MAINTENANCE_SHELTER,
            CHECKPOINT, QUARTERMASTER),
    AIRFIELD(HEADQUARTERS, CONTROL_TOWER, HANGAR, HARDENED_SHELTER, TAXIWAY, HELIPAD, FUEL_POINT, BARRACKS,
            MAINTENANCE_SHELTER, WAREHOUSE, QUARTERMASTER),
    NAVAL_BASE(HEADQUARTERS, NAVAL_DOCK, COASTAL_OBSERVATION, BOATHOUSE, WAREHOUSE, NAVAL_DOCK, WORKSHOP,
            QUARTERMASTER, BARRACKS, CHECKPOINT, FUEL_POINT),
    FORTIFIED_COMPLEX(BUNKER, TRENCH, COVERED_TRENCH, GUARD_TOWER, TRENCH, AMMUNITION_BUNKER, SIGNAL_STATION,
            FIELD_BARRACKS, COVERED_TRENCH, SUPPLY_TENT, CHECKPOINT),
    TRENCH_POSITION(TRENCH, COVERED_TRENCH, BUNKER, GUARDHOUSE, TRENCH),
    SALVAGE_YARD(SALVAGE, WAREHOUSE, FREIGHT_YARD);

    private final Family[] program;
    SettlementArchetype(Family... program) { this.program = program; }
    String id() { return name().toLowerCase(Locale.ROOT); }

    static SettlementArchetype select(MilitarySites.Definition site, String climate, boolean coast, boolean water, Random random) {
        if (site.classification == Occupation.Classification.ABANDONED) return SALVAGE_YARD;
        boolean severe = "hills".equals(climate) || "swamp".equals(climate) || "jungle".equals(climate);
        switch (site.category()) {
            case CITY:
                if (coast && random.nextInt(100) < MilitaryConfig.modularCoastalChance) return COASTAL_CITY;
                if ("industrial".equals(site.palette) || "boreal".equals(site.faction) && random.nextBoolean()) return INDUSTRIAL_CITY;
                return "command".equals(site.hierarchy) && random.nextBoolean() ? GARRISON_CITY : COMMERCIAL_CITY;
            case TOWN:
                if (water && random.nextInt(100) < MilitaryConfig.modularCoastalChance) return FISHING_VILLAGE;
                if ("FARM".equals(site.layout) || !severe && random.nextInt(5) == 0) return FARM_TOWN;
                if ("hills".equals(climate) || "WAYSTATION".equals(site.layout)) return FRONTIER_TOWN;
                return site.width < 25 ? HAMLET : MARKET_TOWN;
            case LARGE_FORTIFIED_POSITION: return FORTIFIED_COMPLEX;
            case SMALL_FORTIFIED_POSITION: return site.fieldwork || site.layout.contains("TRENCH") ? TRENCH_POSITION : OUTPOST;
            default:
                if (coast && random.nextInt(100) < MilitaryConfig.modularSpecialChance) return NAVAL_BASE;
                if (!severe && random.nextInt(100) < MilitaryConfig.modularSpecialChance) {
                    return site.width >= 29 && random.nextBoolean() ? AIRFIELD : HELICOPTER_BASE;
                }
                switch (site.layout) {
                    case "DEPOT": case "CONTRACT_YARD": return random.nextBoolean() ? LOGISTICS_DEPOT : ARMORED_BASE;
                    case "HEADQUARTERS": return PERMANENT_BASE;
                    case "FORWARD_BASE": return FORWARD_BASE;
                    default: return site.width >= 29 ? PERMANENT_BASE : ENCAMPMENT;
                }
        }
    }

    List<Family> buildings(int limit, boolean variation, Random random) {
        List<Family> result = new ArrayList<>();
        for (Family family : program) {
            if (result.size() == limit) break;
            if (!result.isEmpty() && MilitaryConfig.modularDisabledFamilies.contains(family.id())) continue;
            if (!result.isEmpty() && variation && random.nextInt(4) == 0) {
                switch (family) {
                    case COTTAGE: family = HOUSE; break;
                    case HOUSE: family = COTTAGE; break;
                    case TOWNHOUSE: family = random.nextBoolean() ? HOUSE : APARTMENTS; break;
                    case MARKET: family = STORE; break;
                    case STORE: family = CAFE; break;
                    case WAREHOUSE: family = WORKSHOP; break;
                    case BARRACKS: family = FIELD_BARRACKS; break;
                    case GARAGE: family = MAINTENANCE_SHELTER; break;
                    default: break;
                }
            }
            if (result.isEmpty() || !MilitaryConfig.modularDisabledFamilies.contains(family.id())) result.add(family);
        }
        return result;
    }

    static List<Family> substitutes(Family family, SettlementCategory category, boolean root) {
        if (family.water()) return Arrays.asList(WATERFRONT_MARKET, BOATHOUSE, CAFE);
        if (family.parking() || family.aircraft()) return Arrays.asList(WORKSHOP, MAINTENANCE_SHELTER, FUEL_POINT);
        if (root) {
            if (category == SettlementCategory.TOWN || category == SettlementCategory.CITY) return Arrays.asList(MARKET, COTTAGE, SQUARE);
            if (category == SettlementCategory.SMALL_FORTIFIED_POSITION) return Arrays.asList(GUARDHOUSE, CHECKPOINT);
            return Arrays.asList(COMMAND_TENT, GUARDHOUSE, CHECKPOINT);
        }
        if (family.guard()) return Arrays.asList(GUARDHOUSE, SUPPLY_TENT);
        return Arrays.asList(COTTAGE, PARK);
    }
}
