package hmggvcmob.military;

import net.minecraft.util.ChatComponentTranslation;

final class AlignmentTitles {
    static final int[] DEFAULT_THRESHOLDS = {-1000, -350, -100, -1, 0, 1, 25, 75, 175, 350, 700, 1500};
    private static int[] thresholds = DEFAULT_THRESHOLDS;
    static final String[] LEVELS = {"nemesis", "outlaw", "hostile", "distrusted", "outsider", "recognized",
            "trusted", "friend", "ally", "defender", "hero", "legend"};

    private AlignmentTitles() {}

    static void configure(int[] values) {
        thresholds = DEFAULT_THRESHOLDS;
        if (values.length != LEVELS.length || values[4] != 0 || values[5] != 1) return;
        for (int i = 1; i < values.length; i++) if (values[i] <= values[i - 1]) return;
        thresholds = values;
    }

    static String key(String faction, int score) {
        if (MilitaryRelations.permanentlyHostile(faction)) return "gvc.alignment.cinder_raiders.nemesis";
        int tier = thresholds.length - 1;
        while (tier > 0 && score < thresholds[tier]) tier--;
        return prefix(faction) + LEVELS[tier];
    }

    static int next(int score) {
        for (int threshold : thresholds) if (threshold > score) return threshold;
        return score;
    }

    private static String prefix(String faction) {
        switch (faction) {
            case "maritime": case "insurgency": case "free_company": case "crossroads": case "dunewatch":
            case "northline": case "boreal": case "orkhon": case "independent": return "gvc.alignment." + faction + ".";
            default: return "gvc.alignment.generic.";
        }
    }

    static ChatComponentTranslation chat(String faction, int score) { return new ChatComponentTranslation(key(faction, score)); }
}
