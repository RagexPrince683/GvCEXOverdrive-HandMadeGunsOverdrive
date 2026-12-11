package hmggvcmob.military;

/** Player-facing categories. Generation, staffing and influence retain their existing archetypes. */
public enum SettlementCategory {
    CITY, TOWN, MILITARY_INSTALLATION, LARGE_FORTIFIED_POSITION, SMALL_FORTIFIED_POSITION;

    static SettlementCategory of(String type, String layout, int width, Occupation.Classification legacy) {
        if ("boreal_frontier_fort".equals(type)) return LARGE_FORTIFIED_POSITION;
        if ("crossroads_coastal_exchange".equals(type) || "orkhon_frontier_camp".equals(type)) return TOWN;
        switch (layout) {
            case "URBAN_DISTRICT": case "DISTRICT":
                return CITY;
            case "REGIONAL_TOWN": case "SUPPLY_TOWN": case "FARM": case "MARKET": case "LODGE":
                return TOWN;
            case "BARRACKS": case "HEADQUARTERS": case "DEPOT": case "CONTRACT_YARD":
            case "RIG": case "DERELICT_RIG": case "WAREHOUSE_RUIN": case "FORWARD_BASE": case "VILLAGE_OFFICE":
                return MILITARY_INSTALLATION;
            case "FORTRESS": case "CINDER_CITADEL": case "TRENCH_NETWORK": case "TUNNEL_COMPOUND":
                return LARGE_FORTIFIED_POSITION;
            case "BREACH":
                return width >= 31 ? LARGE_FORTIFIED_POSITION : MILITARY_INSTALLATION;
            case "CHECKPOINT": case "TOWER": case "TRENCH": case "RELAY": case "WAYSTATION":
            case "FIGHTING_PITS": case "COVERED_NEST": case "TRENCH_LINE": case "BUNKER":
            case "RIDGE_POST": case "BARRIER": case "TUNNEL_HIDEOUT":
                return SMALL_FORTIFIED_POSITION;
            default:
                if ("base".equals(type) || "raid".equals(type) || "airfield".equals(type)) return MILITARY_INSTALLATION;
                if (legacy == Occupation.Classification.SETTLEMENT) return TOWN;
                return width >= 25 ? LARGE_FORTIFIED_POSITION : SMALL_FORTIFIED_POSITION;
        }
    }
}
