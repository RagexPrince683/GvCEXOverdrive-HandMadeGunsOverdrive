package hmggvcmob.military;

import java.util.Locale;

enum SiteSignificance {
    OUTPOST(15), FORTIFIED(25), VILLAGE(30), FOB(50), TOWN(60), BASE(100), CITY(150), PORT(100), INDUSTRY(60);

    final String id = name().toLowerCase(Locale.ROOT);
    final int defaultReward;
    int captureReward;

    SiteSignificance(int reward) { defaultReward = reward; }

    static SiteSignificance of(Occupation site) {
        MilitarySites.Definition def = MilitarySites.definition(site.type);
        if (def == null) {
            if (!site.isRegionalSite() || site.classification() == Occupation.Classification.SETTLEMENT) return VILLAGE;
            return site.radius >= 56 ? BASE : site.radius >= 36 ? FORTIFIED : OUTPOST;
        }
        return of(def);
    }

    static SiteSignificance of(MilitarySites.Definition def) {
        if (def.strategicClass != null) return def.strategicClass;
        if (def.id.contains("_port_") || def.id.contains("_harbour_") || def.id.contains("_harbor_")) return PORT;
        switch (def.layout) {
            case "CINDER_CITADEL": case "FORTRESS": case "HEADQUARTERS": return BASE;
            case "FORWARD_BASE": return FOB;
            case "URBAN_DISTRICT": return def.width >= 65 ? CITY : TOWN;
            case "REGIONAL_TOWN": case "SUPPLY_TOWN": case "DISTRICT": return TOWN;
            case "RIG": case "DEPOT": return INDUSTRY;
            case "BARRACKS": case "TUNNEL_COMPOUND": case "TRENCH_NETWORK": case "BUNKER": case "BREACH": return FORTIFIED;
            default: return def.classification == Occupation.Classification.SETTLEMENT ? VILLAGE : OUTPOST;
        }
    }

    static boolean travel(Occupation site) {
        MilitarySites.Definition def = MilitarySites.definition(site.type);
        if (def != null && def.fastTravel != null) return def.fastTravel;
        switch (of(site)) {
            case OUTPOST: return false;
            case FORTIFIED: return def == null || def.width >= 19;
            case VILLAGE: return def == null || def.width >= 21;
            default: return true;
        }
    }
}
