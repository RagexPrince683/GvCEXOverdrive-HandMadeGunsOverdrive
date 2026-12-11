package hmggvcmob.military;

import net.minecraftforge.common.config.Configuration;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class SiegeRules {
    private static final String SECTION = "military.siege";
    private static final Map<String, Reserve> PROFILES = new HashMap<>();
    private static final Set<String> NPC_FACTIONS = new HashSet<>();

    static boolean combatStart, reserves, npc, allied, exhaust;
    static int hold, abandonedHold, grace, decay, dispatch, retries, occupation, separation, aggressionHits;
    static int formations, strength, infantry, durationMultiplier, muster, concurrent, consolidation;
    static float superiority;

    private SiegeRules() {}

    static void load(Configuration config) {
        combatStart = config.getBoolean("combatInitiation", SECTION, true, "Allow deliberate hostile combat to start a player siege.");
        aggressionHits = value(config, "combatHits", 2, 1, 10, "Separate hostile attacks required for a player siege. A lethal melee attack counts as deliberate.");
        hold = value(config, "occupationTicks", MilitaryConfig.captureHoldTicks * 2, 20, 72000, "Player objective security time.");
        abandonedHold = value(config, "abandonedOccupationTicks", 200, 20, 72000, "Player occupation time at an abandoned site.");
        grace = value(config, "withdrawalGraceTicks", 600, 20, 72000, "Time without participating attackers before withdrawal.");
        decay = value(config, "progressDecayPercent", 100, 0, 500, "Progress lost per blocked tick as a percentage of normal speed. Zero pauses.");
        dispatch = value(config, "dispatchIntervalTicks", 480, 20, 72000, "Time between defensive deployment attempts.");
        retries = value(config, "failedDeploymentAttempts", 3, 1, 20, "Consecutive failed deployments before dispatch stands down for this siege.");
        separation = value(config, "deploymentSeparationBlocks", 14, 8, 32, "Minimum separation from attacking forces at a deployment point.");
        occupation = value(config, "occupationRecoveryTicks", 12000, 0, 1440000, "Minimum time before routine replacement after a siege or occupation.");
        reserves = config.getBoolean("reservesEnabled", SECTION, true, "Enable defensive reserve waves.");
        PROFILES.clear();
        profile(config, "small", 1, 30, 2);
        profile(config, "large", 2, 45, 4);
        profile(config, "town", 3, 60, 4);
        profile(config, "encampment", 3, 60, 5);
        profile(config, "base", 5, 90, 7);
        profile(config, "city", 6, 120, 8);
        for (String line : config.getStringList("archetypeOverrides", SECTION, new String[0],
                "One entry per settlement ID or layout: key=waves,minutes,infantry")) {
            String[] entry = line.split("=", 2);
            if (entry.length != 2) continue;
            String[] definition = entry[1].split(",");
            if (definition.length != 3) continue;
            try {
                int waves = Integer.parseInt(definition[0].trim());
                int minutes = Integer.parseInt(definition[1].trim());
                int count = Integer.parseInt(definition[2].trim());
                if (waves >= 0 && waves <= 32 && minutes >= 1 && minutes <= 1440 && count >= 0 && count <= 24) {
                    PROFILES.put(entry[0].trim().toLowerCase(java.util.Locale.ROOT), new Reserve(waves, minutes, count));
                }
            } catch (NumberFormatException ignored) {
                cpw.mods.fml.common.FMLLog.warning("[GVC military] Invalid siege reserve override: %s", line);
            }
        }

        npc = config.getBoolean("autonomousCapture", SECTION, true, "Allow actual NPC formations to besiege hostile settlements.");
        NPC_FACTIONS.clear();
        NPC_FACTIONS.addAll(Arrays.asList(config.getStringList("npcAttackingFactions", SECTION, new String[]{"*"},
                "Use * for all capture-capable NPC factions except Cinder Raiders, or supply explicit faction IDs.")));
        allied = config.getBoolean("npcAlliedSupport", SECTION, true, "Allied formations engaged in the same battle may assist.");
        exhaust = config.getBoolean("npcExhaustReserves", SECTION, true, "Require exhaustion of deployable reserves before NPC occupation.");
        formations = value(config, "npcMinimumFormations", 2, 2, 12, "Minimum distinct formations engaged in the battle.");
        strength = value(config, "npcMinimumStrength", 8, 1, 150, "Minimum effective attacking strength.");
        infantry = value(config, "npcMinimumInfantry", 2, 1, 24, "Minimum armed ground infantry at the objective.");
        superiority = config.getFloat("npcSuperiorityRatio", SECTION, 3.0F, 1, 20, "Required effective attacking strength relative to defenders and rival objective forces.");
        durationMultiplier = value(config, "npcDurationMultiplier", 3, 1, 10, "NPC multiplier for player occupation time.");
        muster = value(config, "npcInitiationTicks", 200, 20, 2400, "Minimum sustained local offensive presence before an NPC siege starts.");
        concurrent = value(config, "npcConcurrentPerFaction", 1, 0, 16, "Concurrent autonomous sieges per faction in a dimension.");
        consolidation = value(config, "npcConsolidationTicks", 24000, 0, 1440000, "Delay before another autonomous siege against a newly occupied position.");
    }

    private static void profile(Configuration config, String key, int waves, int minutes, int units) {
        PROFILES.put(key, new Reserve(value(config, key + "ReserveWaves", waves, 0, 32, "Maximum reserve waves for this profile."),
                value(config, key + "RecoveryMinutes", minutes, 1, 1440, "Uninterrupted recovery minutes per reserve wave."),
                value(config, key + "WaveInfantry", units, 0, 24, "Upper limit for infantry per deployed wave.")));
    }

    private static int value(Configuration config, String key, int fallback, int min, int max, String description) {
        return config.getInt(key, SECTION, fallback, min, max, description);
    }

    static String autonomousRestriction(String faction) {
        if (!npc || concurrent == 0) return "capture_npc_disabled";
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
        if (definition == null || !definition.enabled) return "capture_attacker";
        if (!definition.settlementCapture || MilitaryRelations.INDEPENDENT.equals(faction)
                || !(NPC_FACTIONS.contains(faction) || NPC_FACTIONS.contains("*") && !MilitaryRelations.CINDER.equals(faction)))
            return "capture_npc_faction";
        return "";
    }

    static boolean canAttack(String faction) { return autonomousRestriction(faction).isEmpty(); }

    static Reserve reserve(Occupation site) {
        Reserve override = PROFILES.get(site.type);
        if (override == null) override = PROFILES.get(site.archetype().toLowerCase(java.util.Locale.ROOT));
        if (override != null) return override;
        switch (site.category()) {
            case CITY: return PROFILES.get("city");
            case TOWN: return PROFILES.get("town");
            case LARGE_FORTIFIED_POSITION: return PROFILES.get("large");
            case SMALL_FORTIFIED_POSITION: return PROFILES.get("small");
            default:
                return "BARRACKS".equals(site.archetype()) || site.personnelLimit(false) >= 0 && site.personnelLimit(false) < 8
                        ? PROFILES.get("encampment") : PROFILES.get("base");
        }
    }

    static final class Reserve {
        final int waves, recovery, infantry;

        Reserve(int waves, int minutes, int infantry) {
            this.waves = waves;
            this.recovery = minutes * 1200;
            this.infantry = infantry;
        }
    }
}
