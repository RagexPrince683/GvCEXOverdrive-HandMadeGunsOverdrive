package hmggvcmob.military;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Runs the production catalogue, evidence ledger and adaptive policy without Minecraft. */
public final class CampaignReplay {
    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "simulate".equals(args[0])) simulate();
        else if ("verify".equals(args[0])) verify();
        else if ("catalogue".equals(args[0]) && args.length == 2) catalogue(Paths.get(args[1]));
        else throw new IllegalArgumentException("Usage: CampaignReplay simulate | verify | catalogue <lang directory>");
    }

    private static void simulate() {
        double recruit = CampaignStrength.infantry(1, 1, true, false, 0, true);
        double veteran = CampaignStrength.infantry(3, 4, true, true, 8, true);
        double tank = CampaignStrength.vehicle("main_battle_tank", 2, 2, true);
        double transport = CampaignStrength.vehicle("military_transport", 1, 1, true);
        require(tank > transport && transport > 0 && veteran > recruit, "Asset weights");
        require(CampaignStrength.vehicle("main_battle_tank", 0, 2, true) == 0, "Abandoned hull");
        require(CampaignStrength.vehicle("main_battle_tank", 1, 2, false) < tank / 2, "Damaged understaffed hull");
        require(CampaignStrength.infantry(1, 1, true, false, 0, false) < recruit, "Unsupplied infantry");
        System.out.println("scenario,players,committed_strength,owned_strength,stage,significance,threat,progress,committed_waves,"
                + "reserve_waves,available_stock,population_room,requested,permitted,waves,specialist_slots,"
                + "vehicle_eligible,reason,stock_after_permitted_infantry");
        CampaignResponse.Decision newcomer = scenario("new_commander", 1, 0, 0, 0, 1, 8, 0, 0, 4, 28, 25);
        CampaignResponse.Decision small = scenario("small_squad", 1, 4 * recruit, 4 * recruit, 1, 1, 8, 0, 0, 4, 28, 25);
        CampaignResponse.Decision established = scenario("established", 1, 14 * recruit, 14 * recruit, 2, 1, 8, 0, 0, 4, 28, 25);
        CampaignResponse.Decision combined = scenario("combined_arms_hub", 2, 14 * veteran + tank * 2, 60, 3, 2, 12, 0, 0, 5, 45, 30);
        CampaignResponse.Decision depleted = scenario("exhausted_hub", 2, 30 * recruit + tank, 50, 4, 2, 12, 65, 2, 4, 0, 30);
        CampaignResponse.Decision lost = scenario("veteran_after_losses", 1, 0, 0, 4, 1, 8, 0, 0, 4, 28, 25);
        CampaignResponse.Decision remote = scenario("distant_army_checkpoint", 1, 4 * recruit, 100, 4, 0, 4, 0, 0, 2, 8, 12);
        CampaignResponse.Decision weak = scenario("weak_small_stock", 2, 14 * veteran + tank * 2, 60, 4, 0, 4, 0, 0, 2, 2, 3);
        CampaignResponse.Decision noSource = scenario("displaced_unavailable_supply", 1, 14 * recruit, 30, 2, 1, 8, 0, 0, 4, 0, 30);
        scenario("late_arrivals", 3, 20 * veteran + tank, 85, 2, 2, 12, 55, 1, 4, 13, 14);
        scenario("population_limit", 3, 20 * veteran + tank, 85, 2, 2, 12, 55, 1, 4, 13, 0);
        scenario("waves_already_committed", 1, 8 * recruit, 30, 0, 1, 8, 50, 8, 2, 14, 15);
        require(newcomer.permitted < small.permitted && small.permitted <= established.permitted, "Army growth");
        require(combined.permitted > established.permitted && combined.vehicle, "Major combined-arms assault");
        require(lost.permitted == newcomer.permitted, "Losses reduce immediate threat");
        require(remote.permitted <= 4 && weak.permitted == 2 && !weak.vehicle, "Site and weak-stock limits");
        require(depleted.permitted == 0 && noSource.permitted == 0, "No invented stock");
        require(CampaignResponse.counterattack(60, 2, 6, 15, 20).permitted
                > CampaignResponse.counterattack(0, 2, 6, 15, 20).permitted, "Supported counterattack escalation");
        require(CampaignResponse.counterattack(60, 2, 6, 0, 20).permitted == 0, "Counterattack stock");
    }

    private static CampaignResponse.Decision scenario(String name, int players, double deployed, double owned, int stage,
                                                      int significance, int baseline, int progress, int committed,
                                                      int reserves, int stock, int room) {
        double local = 3 * players + 2 * deployed;
        int threat = CampaignResponse.threat(local, players, owned, 100, 15);
        CampaignResponse.Decision response = CampaignResponse.assault(baseline, 6, significance, threat, stage,
                progress, committed, reserves, stock, room);
        System.out.printf(Locale.ROOT, "%s,%d,%.2f,%.2f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%b,%s,%d%n",
                name, players, deployed, owned, stage, significance, threat, progress, committed, reserves, stock, room,
                response.requested, response.permitted, response.waves, response.specialists, response.vehicle, response.reason,
                stock - response.permitted);
        return response;
    }

    private static void verify() {
        CampaignAchievements.Ledger ledger = new CampaignAchievements.Ledger();
        List<String> awards = new ArrayList<>();
        require(ledger.stage() == 0 && ledger.completed().isEmpty(), "New account");
        require(ledger.unique("settlements", "fixture-site-01", entry -> awards.add(entry.id)), "Unique discovery");
        require(!ledger.unique("settlements", "fixture-site-01", entry -> awards.add(entry.id)), "Duplicate discovery");
        require(ledger.complete("first_settlement") && ledger.stage() == 0, "Discovery stays peaceful");
        require(ledger.observe("transaction", 500, entry -> awards.add(entry.id)), "Transaction evidence");
        require(!ledger.complete("big_trade"), "Prerequisite remains locked");
        ledger.observe("trade", 1, entry -> awards.add(entry.id));
        require(ledger.complete("big_trade") && ledger.stage() == 0, "Prerequisite unlock and peaceful commerce");
        ledger.observe("tier", 5, entry -> awards.add(entry.id));
        require(ledger.stage() == 4 && !ledger.observe("tier", 1, ignored -> {}), "Historical tier persists after loss");
        CampaignAchievements.Ledger restored = new CampaignAchievements.Ledger();
        ledger.evidence().forEach(restored::restore);
        require(restored.restoreIdentity("settlements", "fixture-site-01"), "Restore existing evidence identity");
        ledger.completed().forEach(restored::restoreCompletion);
        require(restored.stage() == 4 && !restored.unique("settlements", "fixture-site-01", ignored -> {}), "Restart duplicate guard");

        List<CampaignAchievements.Definition> entries = new ArrayList<>(CampaignAchievements.all());
        Collections.reverse(entries);
        Set<String> completed = new HashSet<>();
        CampaignAchievements.Ledger complete = new CampaignAchievements.Ledger();
        for (CampaignAchievements.Definition entry : entries) {
            complete.observe(entry.metric, entry.goal, earned -> require(completed.add(earned.id), earned.id + " awarded twice"));
        }
        require(completed.size() == entries.size(), "Every catalogue entry has a reachable condition");
        System.out.printf("{\"definitions\":%d,\"complete\":%d,\"replayed\":true}%n", entries.size(), completed.size());
    }

    private static void catalogue(Path directory) throws Exception {
        Map<String, String> english = translations(directory.resolve("en_US.lang"));
        for (String locale : new String[]{"en_US", "ja_JP", "zh_CN", "zh_TW"}) {
            Map<String, String> values = translations(directory.resolve(locale + ".lang"));
            for (CampaignAchievements.Definition entry : CampaignAchievements.all()) {
                String key = "gvc.campaign.achievement." + entry.id;
                for (String suffix : entry.title ? new String[]{".name", ".description", ".title"} : new String[]{".name", ".description"})
                    require(values.containsKey(key + suffix), locale + " missing " + key + suffix);
            }
        }
        System.out.println("| Category | ID | Achievement | Condition | Evidence | Prerequisite | Stage | Title | Hidden |");
        System.out.println("| --- | --- | --- | --- | --- | --- | ---: | --- | --- |");
        for (CampaignAchievements.Definition entry : CampaignAchievements.all()) {
            String key = "gvc.campaign.achievement." + entry.id;
            System.out.printf("| %s | `%s` | %s | %s | `%s` ≥ %d | %s | %d | %s | %s |%n",
                    entry.category, entry.id, english.get(key + ".name"), english.get(key + ".description"),
                    entry.metric, entry.goal, entry.prerequisite == null ? "—" : "`" + entry.prerequisite + "`",
                    entry.campaignStage, entry.title ? "Yes" : "—", entry.hidden ? "Yes" : "—");
        }
    }

    private static Map<String, String> translations(Path path) throws Exception {
        Map<String, String> values = new HashMap<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            int equal = line.indexOf('=');
            if (equal <= 0 || !line.startsWith("gvc.campaign.achievement.")) continue;
            String key = line.substring(0, equal);
            String value = line.substring(equal + 1).trim();
            require(!value.isEmpty() && values.putIfAbsent(key, value) == null, path + " invalid key " + key);
        }
        return values;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
