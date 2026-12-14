package hmggvcmob.military;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;

/** Archetypes are saved independently of the five authoritative settlement categories. */
enum SettlementArchetype {
    HAMLET, FARM_TOWN, FISHING_VILLAGE, FRONTIER_TOWN, MARKET_TOWN, COMMERCIAL_CITY,
    INDUSTRIAL_CITY, COASTAL_CITY, GARRISON_CITY, OUTPOST, ENCAMPMENT, FORWARD_BASE,
    PERMANENT_BASE, ARMORED_BASE, LOGISTICS_DEPOT, HELICOPTER_BASE, AIRFIELD, NAVAL_BASE,
    FORTIFIED_COMPLEX, TRENCH_POSITION, SALVAGE_YARD, COASTAL_TOWN, TRADING_PORT, INDUSTRIAL_PORT,
    ROAD_CHECKPOINT, BORDER_CHECKPOINT, OBSERVATION_POST, PATROL_SHELTER, SIGNAL_POST, SUPPLY_POSITION, BUNKER_POST;

    String id() { return name().toLowerCase(Locale.ROOT); }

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
