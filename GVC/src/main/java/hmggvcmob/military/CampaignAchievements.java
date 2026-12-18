package hmggvcmob.military;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The catalogue and its evaluation rules are shared by the game and offline replay. */
public final class CampaignAchievements {
    private static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, Integer> LIMITS = new LinkedHashMap<>();

    static {
        add("exploration", "first_settlement", "settlements", 1, null, 0);
        add("exploration", "village", "village", 1, null, 0);
        add("exploration", "town", "town", 1, null, 0);
        add("exploration", "city", "city", 1, null, 0);
        add("exploration", "installation", "installation", 1, null, 0);
        add("exploration", "port", "port", 1, null, 0);
        add("exploration", "airfield", "airfield", 1, null, 0);
        add("exploration", "industry", "industry", 1, null, 0);
        add("exploration", "regional_hub", "hub", 1, null, 0);
        add("exploration", "first_region", "charted_regions", 1, null, 0);
        add("exploration", "cartographer", "charted_regions", 12, "first_region", 0, true, false);
        add("exploration", "many_settlements", "settlements", 25, "first_settlement", 0);
        add("exploration", "many_factions", "charted_factions", 4, "first_settlement", 0);

        add("recruitment", "first_soldier", "hired", 1, null, 1);
        add("recruitment", "first_squad", "squads", 1, "first_soldier", 1);
        add("recruitment", "first_officer", "officers", 1, "first_soldier", 1);
        add("recruitment", "roles", "roles", 4, "first_soldier", 1);
        add("recruitment", "trained_recruitment", "tier", 2, null, 1);
        add("recruitment", "veteran_recruitment", "tier", 3, "trained_recruitment", 2);
        add("recruitment", "elite_recruitment", "tier", 4, "veteran_recruitment", 3);
        add("recruitment", "highest_recruitment", "tier", 5, "elite_recruitment", 4, true, false);
        add("recruitment", "veteran", "veterans", 1, "first_soldier", 1);
        add("recruitment", "elite", "elites", 1, "first_soldier", 2);
        add("recruitment", "standing_force", "soldiers", 16, "first_squad", 2);
        add("recruitment", "several_squads", "squads", 3, "first_squad", 2);
        add("recruitment", "large_force", "soldiers", 48, "standing_force", 3);
        add("recruitment", "first_vehicle", "vehicles", 1, null, 1);
        add("recruitment", "first_crew", "crewed_vehicles", 1, "first_vehicle", 1);
        add("recruitment", "combined_arms", "combined_arms", 1, "first_crew", 2, true, false);

        add("politics", "positive_standing", "standing", 1, null, 0);
        add("politics", "first_title", "title", 1, null, 0);
        add("politics", "high_title", "title", 4, "first_title", 0);
        add("politics", "high_alignment", "standing", 600, "positive_standing", 0);
        add("politics", "pledge", "pledge", 1, null, 0);
        add("politics", "independent_holding", "independent", 1, null, 0);
        add("politics", "faction_founder", "founder", 1, null, 0);
        add("politics", "faction_operation", "faction_operation", 1, null, 1);
        add("politics", "patron_capture", "patron_capture", 1, "pledge", 2);
        add("politics", "donation", "donation", 1, "pledge", 0);

        add("commerce", "first_trade", "trade", 1, null, 0);
        add("commerce", "equipment", "equipment", 1, "first_trade", 0);
        add("commerce", "merchant_sale", "sale", 1, "first_trade", 0);
        add("commerce", "big_trade", "transaction", 500, "first_trade", 0);
        add("commerce", "treasury", "treasury", 2500, null, 0);
        add("commerce", "first_income_holding", "income_sites", 1, null, 0);
        add("commerce", "income_holdings", "income_sites", 3, "first_income_holding", 0);
        add("commerce", "revenue", "revenue", 1, null, 0);
        add("commerce", "donated_revenue", "donated_revenue", 1, "revenue", 0);
        add("commerce", "sustainable_force", "sustainable", 1, "revenue", 0);
        add("commerce", "allied_transfer", "allied_transfer", 1, null, 0);

        add("combat", "first_defeat", "defeated", 1, null, 0);
        add("combat", "fifty_defeats", "defeated", 50, "first_defeat", 0);
        add("combat", "hostile_vehicle", "hostile_vehicle", 1, null, 1);
        add("combat", "defended_settlement", "defended", 1, null, 1);

        add("conquest", "first_capture", "captures", 1, null, 1);
        add("conquest", "captured_base", "captured_base", 1, "first_capture", 2);
        add("conquest", "captured_town", "captured_town", 1, "first_capture", 2);
        add("conquest", "captured_city", "captured_city", 1, "first_capture", 3);
        add("conquest", "captured_hub", "captured_hub", 1, "first_capture", 3, true, false);
        add("conquest", "liberation", "liberated", 1, "first_capture", 2, true, true);
        add("conquest", "many_captures", "captures", 10, "first_capture", 3);
        add("conquest", "city_owner", "city_owner", 1, null, 0);
        add("conquest", "regional_control", "controlled_regions", 1, null, 2);
        add("conquest", "regional_power", "controlled_regions", 3, "regional_control", 3, true, false);
        add("conquest", "territorial_power", "controlled_regions", 6, "regional_power", 4);
    }

    private CampaignAchievements() {}

    private static void add(String category, String id, String metric, int goal, String prerequisite, int stage) {
        add(category, id, metric, goal, prerequisite, stage, false, false);
    }

    private static void add(String category, String id, String metric, int goal, String prerequisite, int stage,
                            boolean title, boolean hidden) {
        if (DEFINITIONS.containsKey(id) || prerequisite != null && !DEFINITIONS.containsKey(prerequisite)) {
            throw new IllegalArgumentException(id);
        }
        DEFINITIONS.put(id, new Definition(id, category, metric, goal, prerequisite, stage, title, hidden));
        LIMITS.merge(metric, goal, Math::max);
    }

    public static Collection<Definition> all() { return Collections.unmodifiableCollection(DEFINITIONS.values()); }
    public static Definition get(String id) { return DEFINITIONS.get(id); }

    public static final class Definition {
        public final String id, category, icon, metric, prerequisite;
        public final int goal, campaignStage;
        public final boolean title, hidden;

        private Definition(String id, String category, String metric, int goal, String prerequisite, int stage,
                           boolean title, boolean hidden) {
            this.id = id;
            this.category = category;
            switch (metric) {
                case "tier": case "title": case "officers": this.icon = "rank"; break;
                case "vehicles": case "crewed_vehicles": case "hostile_vehicle": case "combined_arms": this.icon = "armor"; break;
                case "pledge": case "hub": case "captured_hub": this.icon = "banner"; break;
                default: this.icon = title ? "trophy" : category;
            }
            this.metric = metric;
            this.goal = goal;
            this.prerequisite = prerequisite;
            this.campaignStage = stage;
            this.title = title;
            this.hidden = hidden;
        }
    }

    public static final class Ledger {
        private final Map<String, Integer> evidence = new LinkedHashMap<>();
        private final Map<String, Set<String>> uniqueEvidence = new LinkedHashMap<>();
        private final Set<String> completed = new LinkedHashSet<>();

        public boolean complete(String id) { return completed.contains(id); }
        public int progress(Definition entry) { return Math.min(entry.goal, evidence.getOrDefault(entry.metric, 0)); }
        public int metric(String metric) { return evidence.getOrDefault(metric, 0); }
        public Set<String> completed() { return Collections.unmodifiableSet(completed); }
        public Map<String, Integer> evidence() { return Collections.unmodifiableMap(evidence); }
        Set<String> identities(String metric) { return uniqueEvidence.getOrDefault(metric, Collections.emptySet()); }
        Set<String> identityMetrics() { return uniqueEvidence.keySet(); }

        public boolean observe(String metric, int value, Consumer<Definition> awarded) {
            if (!restore(metric, value)) return false;
            for (Definition entry : all()) {
                if (progress(entry) == entry.goal && (entry.prerequisite == null || complete(entry.prerequisite))
                        && completed.add(entry.id)) awarded.accept(entry);
            }
            return true;
        }

        public boolean unique(String metric, String identity, Consumer<Definition> awarded) {
            int before = metric(metric);
            return before < LIMITS.getOrDefault(metric, 0) && restoreIdentity(metric, identity)
                    && observe(metric, before + 1, awarded);
        }

        public boolean restore(String metric, int value) {
            int bounded = Math.min(value, LIMITS.getOrDefault(metric, 0));
            if (bounded <= metric(metric)) return false;
            evidence.put(metric, bounded);
            return true;
        }

        public boolean restoreIdentity(String metric, String identity) {
            int limit = LIMITS.getOrDefault(metric, 0);
            if (limit == 0 || identity.isEmpty() || identity.length() > 80) return false;
            Set<String> identities = uniqueEvidence.computeIfAbsent(metric, key -> new LinkedHashSet<>());
            return identities.size() < limit && identities.add(identity);
        }

        public void restoreCompletion(String id) { if (DEFINITIONS.containsKey(id)) completed.add(id); }

        public int stage() {
            int stage = 0;
            for (String id : completed) stage = Math.max(stage, DEFINITIONS.get(id).campaignStage);
            return stage;
        }
    }
}
