package hmggvcmob.military;

/** Capability units used by the campaign. These weights never modify entity attributes. */
public final class CampaignStrength {
    private CampaignStrength() {}

    public static double infantry(int tier, int skill, boolean armed, boolean specialist, int armor, boolean supplied) {
        double base = .75 + .12 * (Math.max(1, Math.min(5, tier)) - 1)
                + .22 * (Math.max(1, Math.min(5, skill)) - 1);
        if (armed) base += specialist ? .55 : .25;
        else base *= .55;
        base += Math.max(0, Math.min(20, armor)) * .025;
        return supplied ? base : base * .7;
    }

    public static double vehicle(String category, int mountedCrew, int requiredCrew, boolean mobileReady) {
        if (mountedCrew <= 0 || category.isEmpty()) return 0;
        double base;
        switch (category) {
            case "civilian": case "agricultural": case "industrial": return 0;
            case "military_transport": case "truck": base = 1.5; break;
            case "technical": case "armored_car": case "emplacement": base = 3; break;
            case "apc": case "static_artillery": case "static_anti_air": base = 4; break;
            case "anti_air": base = 5; break;
            case "ifv": case "light_tank": case "legacy_tank": base = 6; break;
            case "tank_destroyer": case "self_propelled_artillery": case "self_propelled_anti_air": base = 7; break;
            case "main_battle_tank": case "helicopter": case "aircraft": case "naval": base = 9; break;
            default: base = 2; break;
        }
        return base * Math.min(1.0, (double) mountedCrew / Math.max(1, requiredCrew)) * (mobileReady ? 1 : .4);
    }

    public static boolean air(String category) {
        return "helicopter".equals(category) || "aircraft".equals(category);
    }

    static boolean combatVehicle(String category) {
        return !"military_transport".equals(category) && !"truck".equals(category)
                && !"unclassified_ground".equals(category) && vehicle(category, 1, 1, true) > 0;
    }
}
