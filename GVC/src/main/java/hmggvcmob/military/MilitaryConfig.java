
package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import net.minecraftforge.common.config.Configuration;

import java.util.Arrays;

public final class MilitaryConfig {
    public enum Respawn { VANILLA, HYBRID, BEACON_ONLY }

    private static final String RECRUITMENT = "Military.Recruitment";
    private static final String OCCUPATION = "Military.Occupation";
    private static final String ECONOMY = "Military.Economy";
    private static final String UPKEEP = "Military.Upkeep";
    private static final int DEFAULT_BORDER_BIOME_ID = 88;

    public static boolean legacyRecipes, legacyHiring, recruitment, invulnerableTraders;
    public static boolean occupation, blockBeaconOnlyBedSleep;
    public static boolean upkeepUnloaded, upkeepOffline, penalizeUnpaid, penalizeHungry, desertion, diagnostics;
    public static int playerLimit, traderReplacement, reinforcementInterval, reinforcementDistance, reputationPerKill;
    public static int garrisonSize, patrolSize, garrisonRate, patrolRate, territoryRadius, patrolRadius, captureStrength;
    public static int cargoRows, infantryDefenseRadius, infantryPatrolRadius, vehiclePatrolRadius;
    public static int upkeepInterval, upkeepProcessing, graceIntervals, desertionIntervals, maxWithdrawal, hostileCoinDrop;
    public static int[] denominations;
    public static float hungerMultiplier, saturationMultiplier, wageMultiplier, rationMultiplier;
    public static String occupiedMessage;
    public static String[] foodOverrides, foodBlacklist;
    public static String[] factionRelations;
    public static Respawn respawn;
    public static int respawnDistance;
    public static boolean legacyDevice, radialMenu, quickCommands, requireOfficer, enforceCapacity;
    public static int groupLimit, groupSize, commandRange, targetingRange, markerTicks, commandTimeout, commandCooldown;
    public static boolean factionCapture;
    public static int occupationInterval;
    public static boolean attributePlayer, attributeHired, attributeSquad, attributeVehicle, attributeIndirect, shareReputation;
    public static boolean rewardOwned, rewardReinforcements, reputationNotices, chatTitles;
    public static int reputationLoss, ownFactionPenalty, reputationWindow, reputationKillLimit, assistTicks, noticeTicks;
    public static int allegianceCooldown, allegiancePenalty, retaliationTicks;
    static int allegianceMinimum;
    static int[] commissionPersonnelLimits;
    private static final int[] DEFAULT_COMMISSION_LIMITS = {8, 12, 24, 40, 64};
    private static final String[] LEGACY_STANDINGS = {
            "-1000000,Hostile,0,0", "-100,Unfriendly,0,0", "0,Friendly,1,0", "100,Trusted,2,5",
            "300,Respected,3,10", "600,Honored,4,15", "1000,Distinguished,10,20"
    };
    private static final String[] DEFAULT_STANDINGS = {
            "-1000000,Hostile,0,0", "-100,Unfriendly,0,0", "0,Friendly,1,0", "100,Trusted,1,5",
            "200,Trusted,2,5", "400,Respected,3,10", "800,Honored,4,15", "1200,Distinguished,5,20",
            "2000,Distinguished,10,20"
    };
    public static String[] militaryStandings, classificationValues;
    public static boolean regionalSites, abandonedSites, traderMarkers;
    public static int regionSize, siteSpacing, siteDensity, influenceStrength, spawnBuffer, reinforcementPercent;
    public static boolean fieldworks, borderWorks, factionRoads;
    public static int minorSiteSpacing, minorSitePercent, townSpacing, townPercent, developmentBonus;
    static int minorSiteClearance;
    static int modularSpacing, modularCityMin, modularCityMax, modularDensity, modularGrade, modularPersonnel,
            modularVehicles, modularSpecialChance, modularCoastalChance;
    static long excludedFinishes;
    static boolean nativeArchitecture;
    static boolean modularVariation, modularRoads, modularDefenses;
    static final int[] modularCategoryWeights = new int[SettlementCategory.values().length];
    static java.util.Set<String> modularDisabledFamilies = java.util.Collections.emptySet();
    static boolean crewNuclearWeapons;
    static int crewReserveDelay;
    public static boolean groundVehicles, autoCrewAtSites, operateGroundVehicles, captureGroundVehicles, infantryTransport;
    public static boolean crewDirectFire, crewIndirectFire, crewGuidedFire, crewReassignment;
    public static int crewDecisionInterval, crewReplacementTicks, crewTargetRange, crewRouteInterval, crewRouteNodes, crewRoutesPerTick;
    public static int crewVehicleAwarenessLimit;
    public static int crewSightInterval, crewSightChecks, contactMemory, infantryAwareness, squadSightRange, crewRelayRange;
    public static float infantryEngagementScale;
    public static float skillReactionScale, skillAimScale, skillDispersionScale, frontierReputation;
    public static int encounterGrace, encounterRange, dangerousEncounterRange;
    static int recognitionWitnessRange, factionFoundingCost;
    static float recognitionTerritory, recognitionNearby, recognitionWitness;
    static int fastTravelCooldown, fastTravelCombat;
    static float familiarityDecay, familiarityMinimum;
    static int smallFortInfluence, largeFortInfluence, townInfluence, cityInfluence;
    static int minorInstallationInfluence, installationInfluence, majorInstallationInfluence;
    static float alliedLoss, hostileGain, captureStartLoss, captureFinishLoss, atrocityLoss;
    static int assaultLoss, selfDefenseTicks, massacreKills, massacreTicks, allianceAlignment;
    static int militaryDiplomacyLoss, protectedDiplomacyLoss, wartimeDiplomacyLoss, observerDiplomacyLoss,
            conquestStartDiplomacyLoss, conquestFinishDiplomacyLoss;
    static boolean fastTravelDiscovery;
    public static int borderPercent, roadLength, roadsPerHub;
    public static int weaponLoot, ammunitionLoot, supplyLoot, reinforcementLootCooldown;
    static int civilianLootRolls, militaryLootRolls, strongholdLootRolls, lootCoins, lootSupplies, lootEquipment,
            lootQuantity, vehicleLootPermille, crewSigningCost, crewCapitalPercent, crewMaintenancePercent;
    public static boolean nightPatrols, atlasDiscovery, borderBiome, customBorderProviders;
    public static int encounterTicks, patrolChance, cinderChance, cinderFormation, regionalPopulation, regionalVehicleChance;
    public static int vehiclePatrolChance, cinderVehiclePatrolChance;
    public static int regionalLocalPopulation, regionalSupplyInterval;
    public static int civilianPopulationPercent, civilianRegionCap, civilianArrivalTicks, civilianReplacementTicks;
    public static int borderBiomeId, borderBiomeWidth, borderBiomePercent, captureHoldTicks;
    public static boolean cinderBiome;
    public static int cinderBiomeId, cinderBiomePercent, frontierVegetation, cinderVegetation;
    public static int[] regionalDimensions;

    public static float npcVoiceVolume;
    public static int npcIdleVoiceTicks;

    private MilitaryConfig() {}

    public static void load(Configuration config, int legacyInterval, int legacyStrength) {
        npcVoiceVolume = config.getFloat("volume", "Military.NpcSound", .8F, 0F, 1F, "Volume multiplier for NPC vocals. Zero mutes them.");
        npcIdleVoiceTicks = config.getInt("ambientIntervalTicks", "Military.NpcSound", 1400, 0, 24000,
                "Approximate interval between nearby NPC idle sounds per NPC, before local crowd throttling. Zero disables idle vocals.");
        legacyRecipes = config.getBoolean("legacyRecipes", RECRUITMENT, false, "Restore recipes for legacy soldier eggs and deployment devices.");
        legacyHiring = config.getBoolean("legacyHiring", RECRUITMENT, legacyRecipes, "Restore survival use of old recruitment items. Creative use remains available.");
        String command = "Military.Command";
        legacyDevice = config.getBoolean("legacyDevice", command, false, "Enable squad control device use and crafting.");
        radialMenu = config.getBoolean("radialMenu", command, true, "Enable the radial command screen on this client.");
        quickCommands = config.getBoolean("quickCommands", command, true, "Enable the contextual keyboard command screen on this client.");
        commandTimeout = config.getInt("quickTimeoutTicks", command, 160, 20, 1200, "Idle time before quick command mode closes.");
        markerTicks = config.getInt("markerTicks", command, 100, 0, 600, "Lifetime of the most recent accepted order marker on this client.");
        groupLimit = config.getInt("groupLimit", command, 24, 1, 48, "Maximum custom groups per player.");
        groupSize = config.getInt("groupSize", command, 32, 1, 64, "Maximum personnel assigned to one group.");
        requireOfficer = config.getBoolean("requireOfficerForGroupOrders", command, false, "Require a deployed ranked group leader to relay orders.");
        enforceCapacity = config.getBoolean("enforceLeaderCapacity", command, false, "Reject group assignments and orders exceeding an assigned leader's capacity.");
        commandRange = config.getInt("commandRange", command, 96, 16, 256, "Maximum command distance to personnel in blocks.");
        targetingRange = config.getInt("targetRange", command, 80, 8, 128, "Maximum server crosshair targeting distance in blocks.");
        commandCooldown = config.getInt("orderCooldownTicks", command, 4, 1, 40, "Minimum time between accepted battlefield order requests.");
        recruitment = config.getBoolean("enabled", RECRUITMENT, true, "Enable military traders and currency-based hiring.");
        invulnerableTraders = config.getBoolean("invulnerableTraders", RECRUITMENT, false, "Reject all incoming damage to military traders.");
        traderMarkers = config.getBoolean("traderReplacementMarkers", RECRUITMENT, true, "Show a floating coin at a vacant trader station.");
        traderReplacement = config.getInt("traderReplacementTicks", RECRUITMENT, 12000, 0, 1200000, "Ticks after a trader dies before replacement. Zero disables replacement.");
        playerLimit = config.getInt("playerPersonnelLimit", RECRUITMENT, 64, 1, 512, "Maximum active hired personnel per player.");
        commissionPersonnelLimits = config.get(RECRUITMENT, "commissionPersonnelLimits", DEFAULT_COMMISSION_LIMITS,
                "Active personnel limits for commissioned officers at recruitment tiers 1 to 5. Tier 0 uses the first limit. The global limit still applies.")
                .getIntList();
        if (commissionPersonnelLimits.length != DEFAULT_COMMISSION_LIMITS.length
                || Arrays.stream(commissionPersonnelLimits).anyMatch(limit -> limit < 1 || limit > 512)) {
            commissionPersonnelLimits = DEFAULT_COMMISSION_LIMITS;
        }
        reputationPerKill = config.getInt("reputationPerHostileKill", RECRUITMENT, 1, 0, 20,
                "Base reputation earned with factions that oppose the defeated unit's faction.");
        String reputation = "Military.Reputation";
        AlignmentTitles.configure(config.get(reputation, "alignmentTitleThresholds", AlignmentTitles.DEFAULT_THRESHOLDS,
                "Twelve ascending title thresholds. Keep the fifth at 0 and sixth at 1.").getIntList());
        frontierReputation = config.getFloat("territorialKillMultiplier", reputation, 2F, 1F, 5F,
                "Multiply kill gains for war opponents involved in the local territorial conflict.");
        String territory = "Military.Territory";
        String reach = "Operational influence radius measured in blocks from the settlement marker. Zero disables projection.";
        smallFortInfluence = config.getInt("smallFortRadius", territory, 128, 0, 4096, reach);
        largeFortInfluence = config.getInt("largeFortRadius", territory, 256, 0, 4096, reach);
        townInfluence = config.getInt("townRadius", territory, 384, 0, 4096, reach);
        minorInstallationInfluence = config.getInt("minorInstallationRadius", territory, 384, 0, 4096, reach);
        installationInfluence = config.getInt("installationRadius", territory, 512, 0, 4096, reach);
        majorInstallationInfluence = config.getInt("majorInstallationRadius", territory, 640, 0, 4096, reach);
        cityInfluence = config.getInt("cityRadius", territory, 768, 0, 4096, reach);
        alliedLoss = config.getFloat("alliedAggressionMultiplier", reputation, .5F, 0, 1, "Third-party penalties for attacking a close ally (diplomacy +60 or higher).");
        hostileGain = config.getFloat("hostileRewardMultiplier", reputation, 1, 0, 5,
                "Alignment reward from a formal ally at war with the victim when that ally recognizes legitimate combat.");
        atrocityLoss = config.getFloat("atrocityCondemnationMultiplier", reputation, 1, 0, 5,
                "Alignment penalty for recognized atrocities applied by factions that disallow civilian targeting.");
        assaultLoss = config.getInt("firstStrikePenalty", reputation, 2, 0, 100,
                "Base alignment lost for initiating a recognized attack on a non-hostile unit. The penalty counts toward any casualty penalty.");
        selfDefenseTicks = config.getInt("selfDefenseWindowTicks", reputation, 200, 1, 1200,
                "Ticks after a military unit attacks first in which responding damage is treated as self-defense.");
        massacreKills = config.getInt("massacreKillThreshold", reputation, 10, 0, 1000,
                "More than this many recognized non-hostile NPC kills against one faction trigger immediate hostility. Zero disables detection.");
        massacreTicks = config.getInt("massacreWindowTicks", reputation, 600, 1, 72000,
                "Rolling server ticks for the massacre threshold. A minute at normal speed is 1,200 ticks.");
        String diplomacy = "Military.Diplomacy";
        allianceAlignment = config.getInt("founderAllianceAlignment", diplomacy, 500, 1, MilitaryRelations.MAX_REPUTATION,
                "Founder personal alignment required to establish a formal NPC faction alliance.");
        militaryDiplomacyLoss = config.getInt("militaryAggressionPenalty", diplomacy, 4, 0, 100,
                "Faction diplomacy points lost for recognized attacks on non-hostile military personnel.");
        protectedDiplomacyLoss = config.getInt("civilianAggressionPenalty", diplomacy, 8, 0, 100,
                "Faction diplomacy points lost for deliberate, recognized killing of protected civilians or traders.");
        wartimeDiplomacyLoss = config.getInt("wartimeCombatPenalty", diplomacy, 1, 0, 100,
                "Direct faction diplomacy points lost in recognized combat against a wartime opponent.");
        observerDiplomacyLoss = config.getInt("observerAggressionPenalty", diplomacy, 1, 0, 100,
                "Faction diplomacy points lost with a recognizing ally of the victim or a condemning observer.");
        conquestStartDiplomacyLoss = config.getInt("conquestStartPenalty", diplomacy, 10, 0, 100,
                "Direct faction diplomacy points lost for declaring a settlement capture.");
        conquestFinishDiplomacyLoss = config.getInt("conquestCompletionPenalty", diplomacy, 15, 0, 100,
                "Direct faction diplomacy points lost for completing a settlement capture.");
        captureStartLoss = config.getFloat("captureStartPenaltyMultiplier", reputation, .3F, 0, 5, "Direct capture initiation penalty as a fraction of site value.");
        captureFinishLoss = config.getFloat("captureCompletionPenaltyMultiplier", reputation, .2F, 0, 5, "Direct capture completion penalty as a fraction of site value.");
        for (SiteSignificance kind : SiteSignificance.values()) {
            kind.captureReward = config.getInt(kind.id + "CaptureValue", "Military.CaptureReputation",
                    kind.defaultReward, 0, 10000, "Base capture reward and value used to scale aggression penalties.");
        }
        recognitionWitnessRange = config.getInt("witnessRange", reputation, 24, 0, 96,
                "Maximum distance for military witnesses. Zero disables witnesses.");
        recognitionTerritory = config.getFloat("controlledTerritoryMultiplier", reputation, 1.25F, .1F, 5F,
                "Kill reward multiplier in territory controlled by the benefiting faction.");
        recognitionNearby = config.getFloat("nearbyInfluenceMultiplier", reputation, 1F, .1F, 5F,
                "Kill reward multiplier near the benefiting faction's territory.");
        recognitionWitness = config.getFloat("witnessMultiplier", reputation, 1F, .1F, 5F,
                "Kill reward multiplier when soldiers see the action.");
        reputationLoss = config.getInt("lossPerKill", reputation, 4, 0, 100, "Base reputation lost with the victim's faction.");
        ownFactionPenalty = config.getInt("allegianceFriendlyFirePenalty", reputation, 6, 0, 100, "Additional reputation lost for killing a member of your pledged faction.");
        attributePlayer = config.getBoolean("attributePlayerKills", reputation, true, "Attribute direct player damage and projectiles.");
        attributeHired = config.getBoolean("attributeHiredKills", reputation, true, "Attribute player-owned soldier kills.");
        attributeSquad = config.getBoolean("attributeSubordinateKills", reputation, true, "Attribute kills by soldiers assigned to a custom group or subordinate squad.");
        attributeVehicle = config.getBoolean("attributeVehicleKills", reputation, true, "Attribute vehicle and mounted gun damage to an available driver or gunner.");
        attributeIndirect = config.getBoolean("attributeIndirectKills", reputation, false, "Attribute environmental deaths to the most recent recorded player damage.");
        shareReputation = config.getBoolean("shareParticipation", reputation, false, "Share credit with players who damaged a victim within the attribution window.");
        rewardOwned = config.getBoolean("rewardPlayerOwnedVictims", reputation, false, "Allow gains from killing hired units. Losses still apply.");
        rewardReinforcements = config.getBoolean("rewardReinforcements", reputation, false, "Allow gains from repeated garrison and patrol replacements.");
        reputationWindow = config.getInt("rewardWindowTicks", reputation, 1200, 20, 72000, "Duration of the per-player gain budget.");
        reputationKillLimit = config.getInt("rewardedKillsPerWindow", reputation, 16, 0, 1024, "Number of eligible deaths that can grant positive reputation per window. Zero removes the limit.");
        assistTicks = config.getInt("attributionWindowTicks", reputation, 200, 20, 1200, "How far back to consider actual damage participation.");
        retaliationTicks = config.getInt("retaliationTicks", reputation, 160, 0, 1200, "How long a directly attacked soldier remembers a local attacker.");
        reputationNotices = config.getBoolean("notifications", reputation, true, "Show aggregated reputation changes on the HUD and unlock notifications in chat.");
        chatTitles = config.getBoolean("chatTitles", reputation, true, "Display each player's equipped and eligible title in ordinary multiplayer chat.");
        noticeTicks = config.getInt("notificationInterval", reputation, 80, 20, 1200, "Ticks between reputation notice batches.");
        allegianceCooldown = config.getInt("allegianceCooldownTicks", reputation, 1200, 0, 72000, "Cooldown on pledge, switch or renunciation.");
        allegiancePenalty = config.getInt("allegianceLeavingPenalty", reputation, 25, 0, 10000, "Reputation lost with the departing faction when renouncing or switching.");
        allegianceMinimum = config.getInt("allegianceMinimumAlignment", reputation, 100, 0, MilitaryRelations.MAX_REPUTATION,
                "Personal alignment required to accept an NPC commission. A faction can set its own pledgeAlignment in factions.json.");
        militaryStandings = config.getStringList("standings", reputation, DEFAULT_STANDINGS,
                "Each entry is minimum personal alignment, standing label, maximum recruitment tier, discount percent.");
        if (Arrays.equals(militaryStandings, LEGACY_STANDINGS)) {
            militaryStandings = DEFAULT_STANDINGS;
            config.get(reputation, "standings", DEFAULT_STANDINGS).set(DEFAULT_STANDINGS);
        }
        classificationValues = config.getStringList("classificationModifiers", reputation, new String[]{
                "heavy=1.25", "marksman=1.25", "anti_armor=1.5"
        }, "Positive point multiplier per preset classification, in classification=multiplier form.");

        occupation = config.getBoolean("enabled", OCCUPATION, true, "Enable faction occupation and preset-based garrisons and patrols.");
        String regions = "Military.Regions";
        regionalSites = config.getBoolean("proceduralSites", regions, true, "Generate regional sites in newly populated Overworld chunks.");
        String generation = "Military.SettlementGeneration";
        modularSpacing = config.getInt("minimumClearanceBlocks", generation, 8, 0, 128,
                "Minimum additional separation between settlement planning areas.");
        modularCityMin = config.getInt("cityMinPlots", generation, 12, 5, 21, "Minimum planned plots in a city before density and terrain checks.");
        modularCityMax = config.getInt("cityMaxPlots", generation, 21, modularCityMin, 21, "Maximum planned plots in a city before density and terrain checks.");
        modularDensity = config.getInt("buildingDensityPercent", generation, 100, 0, 100, "Percentage of eligible district plots. Zero keeps only the core.");
        modularGrade = config.getInt("localGradeLimitBlocks", generation, 5, 1, 8, "Maximum cut or fill around an ordinary building or street.");
        modularPersonnel = config.getInt("personnelPerFormation", generation, 24, 0, 24, "Maximum generated standing personnel per garrison or patrol, before regional modifiers.");
        modularVehicles = config.getInt("groundDeploymentSlots", generation, 1, 0, 4, "Maximum ground vehicles deployed in constructed motor facilities at a settlement.");
        modularSpecialChance = config.getInt("specialInstallationPercent", generation, 12, 0, 100, "Chance of a specialized air or naval program at an eligible installation.");
        modularCoastalChance = config.getInt("waterfrontPercent", generation, 65, 0, 100, "Chance of a waterfront program near verified coast or river geography.");
        nativeArchitecture = config.getBoolean("nativeArchitecture", generation, true,
                "Use the component catalog for new plans. Registered IDs and existing plans remain available.");
        excludedFinishes = ArchitectureCatalog.INSTANCE.excluding(config.getStringList("excludedArchitectureFinishes",
                generation, new String[0], "Catalog material IDs hidden from new construction, recipes and the creative tab."));
        modularVariation = config.getBoolean("architecturalVariation", generation, true, "Allow alternate layouts, orientations, building families and heights within a district program.");
        modularRoads = config.getBoolean("streets", generation, true, "Build surfaced streets with shoulders. Turning this off keeps narrow access paths.");
        modularDefenses = config.getBoolean("defensiveBarriers", generation, true, "Generate barriers along defensible plots and fences in applicable civilian facilities.");
        for (SettlementCategory category : SettlementCategory.values()) {
            String key = category.name().toLowerCase(java.util.Locale.ROOT);
            modularCategoryWeights[category.ordinal()] = config.getInt(key + "Weight", generation, 100, 0, 300, "Relative selection weight. Zero disables this category for new plans.");
        }
        modularDisabledFamilies = new java.util.LinkedHashSet<>(Arrays.asList(config.getStringList("disabledOptionalFamilies", generation,
                new String[0], "Optional building IDs to skip in new settlement plans.")));
        SettlementDevelopment.load(config);
        groundVehicles = config.getBoolean("enabled", "Military.GroundVehicles", true, "Enable the optional MCHeli Overdrive ground vehicle integration.");
        autoCrewAtSites = config.getBoolean("siteCrews", "Military.GroundVehicles", true, "Staff eligible new faction site vehicles with real faction personnel.");
        operateGroundVehicles = config.getBoolean("crewControls", "Military.GroundVehicles", true, "Allow autonomous operation of native MCHeli ground vehicles.");
        crewNuclearWeapons = config.getBoolean("allowNpcNuclearWeapons", "Military.GroundVehicles", false,
                "Allow GVCO crews to select nuclear weapons on compatible vehicles.");
        crewReserveDelay = config.getInt("npcReserveRefillTicks", "Military.GroundVehicles", 240, 0, 72000,
                "Extra wait to refill a GVCO crew's fully depleted weapon reserves, before its normal reload. Zero disables replenishment.");
        captureGroundVehicles = config.getBoolean("capture", "Military.GroundVehicles", true, "Allow players to claim intact unassigned vehicles.");
        infantryTransport = config.getBoolean("infantryTransport", "Military.GroundVehicles", true, "Allow player groups and site patrols to use available passenger seats.");
        crewDirectFire = config.getBoolean("directFire", "Military.GroundVehicles", true, "Allow occupied native gun and unguided rocket stations to engage in direct fire.");
        crewIndirectFire = config.getBoolean("indirectFire", "Military.GroundVehicles", true, "Permit native artillery fire using a clear ballistic arc.");
        crewGuidedFire = config.getBoolean("guidedFire", "Military.GroundVehicles", true, "Permit native AA/AT seekers after a server-validated lock.");
        crewReassignment = config.getBoolean("seatReplacement", "Military.GroundVehicles", true, "Allow surviving crew to change operating positions.");
        crewTargetRange = config.getInt("targetRange", "Military.GroundVehicles", 192, 16, 512, "Base optical awareness in blocks. Awareness of vehicle targets also uses mounted weapon reach.");
        crewSightInterval = config.getInt("sightInterval", "Military.GroundVehicles", 4, 2, 12, "Ticks between a crew station's candidate sight checks.");
        crewVehicleAwarenessLimit = config.getInt("vehicleAwarenessLimit", "Military.GroundVehicles", 640, 32, 1024,
                "Maximum weapon-derived vehicle awareness in blocks. The base target range still applies. Unloaded chunks are never searched.");
        crewSightChecks = config.getInt("sightChecks", "Military.GroundVehicles", 6, 1, 24, "Maximum candidate sight checks per station update.");
        contactMemory = config.getInt("memoryTicks", "Military.Perception", 240, 40, 1200, "Duration of a previously observed contact, in ticks.");
        squadSightRange = config.getInt("squadSightRange", "Military.Perception", 48, 0, 128, "Maximum distance for squad sighting reports. Zero disables sharing within the squad.");
        crewRelayRange = config.getInt("crewRelayRange", "Military.Perception", 30, 0, 128, "Maximum distance for reports from nearby friendly infantry outside the crew squad. Zero disables these relays.");
        infantryAwareness = config.getInt("infantryAwareness", "Military.Perception", 72, 16, 128, "Minimum optical awareness in blocks for GVCO infantry. Larger configured acquisition ranges still apply.");
        infantryEngagementScale = config.getFloat("infantryEngagementScale", "Military.Perception", 1.5F, .5F, 3F, "Multiplier for infantry gun engagement ranges. Short-range weapon roles retain their close-range limit.");
        String skill = "Military.TroopSkill";
        skillReactionScale = config.getFloat("reactionMultiplier", skill, 1F, .25F, 3F, "Scale skill-based acquisition, aim settling and reacquisition times.");
        skillAimScale = config.getFloat("aimErrorMultiplier", skill, 1F, 0F, 3F, "Scale skill-based infantry and ground crew aim error.");
        skillDispersionScale = config.getFloat("dispersionMultiplier", skill, 1F, 0F, 3F, "Scale the extra infantry dispersion from skill before HMG applies weapon and ammunition spread.");
        encounterGrace = config.getInt("randomEncounterGraceTicks", regions, 64, 20, 240, "Minimum time before newly spawned encounter infantry acquire targets.");
        encounterRange = config.getInt("randomEncounterRange", regions, 28, 12, 64, "Maximum targeting and firing distance for ordinary random infantry.");
        dangerousEncounterRange = config.getInt("dangerousEncounterRange", regions, 38, 16, 80, "Maximum targeting and firing distance for random infantry in dangerous regions.");
        crewRouteInterval = config.getInt("routeInterval", "Military.GroundVehicles", 28, 10, 200, "Minimum ticks between route searches per vehicle.");
        crewRouteNodes = config.getInt("routeNodes", "Military.GroundVehicles", 192, 16, 768, "Maximum chassis poses expanded per route search.");
        crewRoutesPerTick = config.getInt("routesPerTick", "Military.GroundVehicles", 2, 1, 8, "Maximum route search updates per dimension per tick.");
        crewDecisionInterval = config.getInt("decisionInterval", "Military.GroundVehicles", 24, 10, 100, "Ticks between local vehicle crew decisions.");
        crewReplacementTicks = config.getInt("seatReplacementTicks", "Military.GroundVehicles", 60, 20, 600, "Minimum ticks between automatic seat changes.");
        abandonedSites = config.getBoolean("abandonedSites", regions, true, "Include unoccupied ruins and abandoned industrial sites.");
        int legacyWidth = config.hasKey(regions, "regionSizeChunks") ? config.getInt("regionSizeChunks", regions, 48, 12, 512,
                "Legacy homeland size setting. homelandSizeChunks controls new assignments.") : 48;
        regionSize = config.getInt("homelandSizeChunks", regions, config.hasKey(regions, "regionSizeChunks") ? legacyWidth : 64,
                12, 512, "Founding region width in chunks for new worlds. Existing worlds retain their saved grid.");
        siteSpacing = config.getInt("siteGridChunks", regions, 8, 5, 48, "Grid spacing in chunks for functional installations.");
        siteDensity = config.getInt("candidatePercent", regions, 92, 0, 100, "Percentage of installation cells considered before terrain checks.");
        minorSiteSpacing = config.getInt("minorSiteGridChunks", regions, 4, 3, 16, "Grid spacing in chunks for small regional features.");
        minorSitePercent = config.getInt("minorSitePercent", regions, 76, 0, 100, "Base candidate percentage for small regional features.");
        minorSiteClearance = config.getInt("minorSiteAdditionalClearanceBlocks", regions, 32, 0, 128,
                "Additional clearance between pairs of minor features, beyond minimum settlement clearance.");
        townSpacing = config.getInt("townGridChunks", regions, 30, 14, 96, "Grid spacing in chunks for major towns and Cinder strongholds.");
        townPercent = config.getInt("townPercent", regions, 67, 0, 100, "Percentage of town cells considered before terrain checks.");
        developmentBonus = config.getInt("townDevelopmentBonus", regions, 20, 0, 50,
                "Extra percentage points for minor infrastructure near a planned regional town.");
        influenceStrength = config.getInt("influencePercent", regions, 74, 0, 100, "Strength of neighbouring climate and faction influence on regional assignment.");
        regionalDimensions = config.get(regions, "dimensions", new int[]{0}, "Dimensions eligible for procedural faction civilization and ordinary patrols.").getIntList();
        encounterTicks = config.getInt("encounterInterval", regions, 240, 100, 7200, "Ticks between encounter attempts for a nearby player.");
        patrolChance = config.getInt("patrolPercent", regions, 68, 0, 100, "Percentage chance per ordinary encounter attempt.");
        nightPatrols = config.getBoolean("ordinaryNightPatrols", regions, true, "Allow ordinary regional forces to patrol at night.");
        cinderChance = config.getInt("cinderNightPercent", regions, 45, 0, 100, "Chance per Overworld night encounter attempt outside Cinder territory.");
        cinderFormation = config.getInt("cinderRegionalFormationSize", regions, 6, 2, 16, "Maximum size of a Cinder-controlled regional formation.");
        regionalPopulation = config.getInt("regionalPopulationCap", regions, 72, 4, 192, "Maximum loaded regional personnel per region.");
        regionalLocalPopulation = config.getInt("encounterLocalCap", regions, 26, 4, 64, "Local personnel cap for new regional patrols near a candidate position.");
        regionalSupplyInterval = config.getInt("manpowerRecoveryTicks", regions, 110, 40, 1200, "Base ticks per recovered regional manpower point. Developed supply networks recover faster.");
        civilianPopulationPercent = config.getInt("civilianPopulationPercent", regions, 100, 0, 150, "Percentage of civilian residents at eligible settlements. Zero stops civilian arrivals.");
        civilianRegionCap = config.getInt("civilianRegionCap", regions, 64, 0, 192, "Civilian resident slots per region, independent of military manpower.");
        civilianArrivalTicks = config.getInt("civilianArrivalTicks", regions, 300, 100, 7200, "Ticks between civilian arrivals at a settlement near a player.");
        civilianReplacementTicks = config.getInt("civilianReplacementTicks", regions, 3600, 400, 72000, "Minimum ticks before a killed civilian can be replaced.");
        regionalVehicleChance = config.getInt("regionalVehiclePercent", regions, 12, 0, 100, "Chance to restaff an eligible installation's vehicle.");
        vehiclePatrolChance = config.getInt("vehiclePatrolPercent", regions, 4, 0, 100, "Chance per regional encounter attempt to dispatch a ground vehicle. Requires MCHeli Overdrive.");
        cinderVehiclePatrolChance = config.getInt("cinderVehiclePatrolPercent", regions, 16, 0, 100, "Vehicle patrol chance in Cinder territory.");
        atlasDiscovery = config.getBoolean("atlasDiscoveryRequired", regions, true, "Require visiting a chart sector before it is visible on the atlas.");
        String travel = "Military.Travel";
        int legacyTravelCooldown = config.hasKey(travel, "cooldownTicks") ? config.getInt("cooldownTicks", travel, 1200, 0, 1728000,
                "Legacy travel cooldown. Use baseCooldownTicks to change the current default.") : 1200;
        fastTravelCooldown = config.getInt("baseCooldownTicks", travel, legacyTravelCooldown == 1200 ? 36000 : legacyTravelCooldown,
                0, 1728000, "Base delay between settlement trips in ticks.");
        familiarityDecay = config.getFloat("familiarityDecayPerVisit", travel, .9F, 0, 1, "Fraction of the cooldown above the minimum retained after each successful visit.");
        familiarityMinimum = config.getFloat("minimumCooldownMultiplier", travel, .1F, 0, 1, "Minimum cooldown as a fraction of the base.");
        fastTravelCombat = config.getInt("combatLockTicks", travel, 240, 0, 7200,
                "Time after dealing or taking combat damage before travel. Zero allows travel in combat.");
        fastTravelDiscovery = config.getBoolean("requireDiscovery", travel, false, "Require the settlement to have been visited before travelling there.");
        borderBiome = config.getBoolean("noMansLand", regions, true, "Generate the physical No Man's Land biome on eligible Overworld frontiers.");
        borderBiomeId = config.get(regions, "noMansLandBiomeId", DEFAULT_BORDER_BIOME_ID,
                "Biome slot checked against the active registry. Occupied or unavailable slots disable physical No Man's Land.")
                .getInt(DEFAULT_BORDER_BIOME_ID);
        borderBiomeWidth = config.getInt("noMansLandHalfWidth", regions, 27, 4, 48, "Approximate half-width of the border in blocks.");
        borderBiomePercent = config.getInt("noMansLandPercent", regions, 86, 0, 100, "Percentage of eligible hostile frontier segments that change biome.");
        frontierVegetation = config.getInt("frontierVegetationRemoval", regions, 96, 0, 100,
                "Percentage of ordinary tree and surface vegetation removed in newly generated No Man's Land.");
        cinderBiome = config.getBoolean("cinderOverworldBiome", regions, true, "Weather new Overworld terrain inside founding Cinder territory.");
        cinderBiomeId = config.get(regions, "cinderBiomeId", 89,
                "Cinder biome slot. Occupied or unavailable slots disable the Cinder biome.").getInt(89);
        cinderBiomePercent = config.getInt("cinderBiomePercent", regions, 96, 0, 100, "Coverage in founding Cinder territory before frontier blending.");
        cinderVegetation = config.getInt("cinderVegetationRemoval", regions, 92, 0, 100,
                "Percentage of ordinary tree and surface vegetation removed in newly weathered Cinder territory.");
        customBorderProviders = config.getBoolean("customNoMansLandProviders", regions, false,
                "Allow No Man's Land biome IDs on third-party terrain with supported biome storage. Surface blocks are kept intact.");
        spawnBuffer = config.getInt("hostileSpawnBufferBlocks", regions, 256, 0, 2048,
                "Keep hostile procedural sites this far from world spawn and the origin.");
        reinforcementPercent = config.getInt("reinforcementPercent", regions, 100, 0, 200, "Population capacity of newly generated sites relative to their definitions.");
        fieldworks = config.getBoolean("fieldworks", regions, true, "Add terrain-blended fortifications and tunnel sites to the regional pools.");
        borderWorks = config.getBoolean("frontlines", regions, true, "Generate opposing field positions where hostile regions meet.");
        borderPercent = config.getInt("frontlineCandidatePercent", regions, 42, 0, 100, "Chance per eligible border sector before the terrain survey.");
        factionRoads = config.getBoolean("factionRoads", regions, true, "Link nearby faction sites with saved regional roads and trails.");
        roadLength = config.getInt("maximumRoadLength", regions, 512, 48, 1024, "Maximum distance between regional road gates.");
        roadsPerHub = config.getInt("roadsPerHub", regions, 4, 1, 6, "Maximum direct roads from a regional seat or settlement.");
        factionCapture = config.getBoolean("factionCapture", OCCUPATION, true, "Enable settlement conquest for players and eligible NPC factions.");
        occupationInterval = config.getInt("updateInterval", OCCUPATION, 20, 5, 100, "Ticks between staggered occupation updates.");
        reinforcementInterval = config.getInt("reinforcementInterval", OCCUPATION, cap(Math.min(legacyInterval, 480), 20, 72000), 20, 72000, "Ticks between replacement waves for active settlements.");
        reinforcementDistance = config.getInt("reinforcementDistance", OCCUPATION, 96, 16, 256, "A player must be within this distance to activate reinforcements.");
        garrisonSize = config.getInt("garrisonSize", OCCUPATION, cap(legacyStrength, 0, 24), 0, 24, "Maximum personnel in a base garrison.");
        patrolSize = config.getInt("patrolSize", OCCUPATION, cap(legacyStrength / 2, 0, 16), 0, 16, "Maximum personnel in a base patrol.");
        garrisonRate = config.getInt("garrisonReplacementRate", OCCUPATION, 4, 0, 16, "Maximum new garrison troops per wave.");
        patrolRate = config.getInt("patrolReplacementRate", OCCUPATION, 2, 0, 16, "Maximum new patrol troops per wave.");
        territoryRadius = config.getInt("territoryRadius", OCCUPATION, 48, 16, 128, "Horizontal radius of military territory in blocks.");
        patrolRadius = config.getInt("patrolRadius", OCCUPATION, 24, 8, 64, "Legacy site patrol radius used by settlements without an authored template.");
        infantryDefenseRadius = config.getInt("infantryDefenseRadius", OCCUPATION, 14, 4, 32, "Radius in blocks for a general infantry defense order.");
        infantryPatrolRadius = config.getInt("infantryPatrolRadius", OCCUPATION, 34, 12, 80, "Target infantry patrol radius for natural garrisons, bounded by the site territory.");
        vehiclePatrolRadius = config.getInt("vehiclePatrolRadius", OCCUPATION, 56, 16, 112, "Ground vehicle area patrol radius in blocks, bounded by territory for generated crews.");
        captureStrength = config.getInt("captureStrength", OCCUPATION, 1000, 20, 100000, "Control points per settlement. Players contribute faster than individual troops.");
        captureHoldTicks = config.getInt("territoryHoldTicks", OCCUPATION, 600, 60, 3600,
                "Legacy duration used to seed the military.siege occupationTicks default.");
        SiegeRules.load(config);
        CampaignResistance.load(config);
        factionRelations = config.getStringList("factionRelations", OCCUPATION,
                new String[0], "Symmetric alliance scores: faction,faction=-100..100.");
        String mode = config.getString("playerRespawnMode", OCCUPATION, "VANILLA", "VANILLA, HYBRID, or BEACON_ONLY.");
        try {
            respawn = Respawn.valueOf(mode.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            FMLLog.warning("[GVC military] Unknown respawn mode %s. Using VANILLA.", mode);
            respawn = Respawn.VANILLA;
        }
        respawnDistance = config.getInt("respawnSearchRadius", OCCUPATION, 192, 16, 512, "Beacon Only search radius around the death or vanilla respawn position.");
        blockBeaconOnlyBedSleep = config.getBoolean("blockBeaconOnlyBedSleep", OCCUPATION, false, "Also prevent sleeping when Beacon Only is active.");


        denominations = config.get("denominations", ECONOMY, new int[]{1, 10, 100, 1000},
                "Values of coin items in ascending order. Require four distinct values with the smallest equal to 1.").getIntList();
        if (!validDenominations(denominations)) {
            FMLLog.warning("[GVC military] Invalid coin denominations %s. Using 1, 10, 100, 1000.", Arrays.toString(denominations));
            denominations = new int[]{1, 10, 100, 1000};
        }
        maxWithdrawal = config.getInt("maxWithdrawal", ECONOMY, 100000, 1, 1000000, "Maximum amount per withdrawal. Larger balances can be withdrawn in multiple transactions.");
        String loot = "Military.Loot";
        civilianLootRolls = config.getInt("civilianRolls", loot, 4, 0, 12, "Weighted draws in a small civilian cache. Larger settlements add draws.");
        militaryLootRolls = config.getInt("militaryRolls", loot, 5, 0, 12, "Weighted draws in a military cache.");
        strongholdLootRolls = config.getInt("strongholdRolls", loot, 8, 0, 16, "Weighted draws in a major installation.");
        lootCoins = config.getInt("coinWeight", loot, 4, 0, 100, "Weight of currency draws.");
        lootSupplies = config.getInt("supplyWeight", loot, 7, 0, 100, "Weight of food, materials and logistical supplies.");
        lootEquipment = config.getInt("equipmentWeight", loot, 3, 0, 100, "Weight of equipment and compatible ammunition draws.");
        lootQuantity = config.getInt("maximumSupplyQuantity", loot, 6, 1, 32, "Upper quantity per ordinary supply draw. Large installations can double this amount.");
        vehicleLootPermille = config.getInt("majorSiteVehicleChancePerThousand", loot, 12, 0, 1000, "One chance per major military cache to find a vehicle from its faction roster.");
        crewSigningCost = config.getInt("vehicleCrewSigningCost", RECRUITMENT, 35, 0, 10000, "Base hiring surcharge per vehicle crew member in coin units.");
        crewCapitalPercent = config.getInt("vehicleCrewCapabilityPricePercent", RECRUITMENT, 100, 0, 1000, "Scales the recruitment surcharge calculated from the actual vehicle's capabilities.");
        crewMaintenancePercent = config.getInt("vehicleCrewCapabilityUpkeepPercent", UPKEEP, 100, 0, 1000, "Scales the vehicle capability surcharge in crew wages.");
        hostileCoinDrop = config.getInt("hostileCoinDrop", ECONOMY, 4, 0, 64, "Maximum base-denomination coins dropped by hostile infantry killed by a player. Zero disables drops.");
        weaponLoot = config.getInt("weaponLootPercent", ECONOMY, 22, 0, 100, "Chance to salvage a hostile military unit's weapon.");
        ammunitionLoot = config.getInt("ammunitionLootPercent", ECONOMY, 45, 0, 100, "Chance to recover compatible ammunition from a hostile military unit.");
        supplyLoot = config.getInt("supplyLootPercent", ECONOMY, 30, 0, 100, "Chance to salvage a faction supply from a hostile military unit.");
        reinforcementLootCooldown = config.getInt("reinforcementLootCooldownTicks", ECONOMY, 600, 0, 72000,
                "Minimum time between supply-bearing casualties from the same reinforcing site.");
        hungerMultiplier = config.getFloat("hungerMultiplier", ECONOMY, 2, 0, 1000, "Supply points per hunger point.");
        saturationMultiplier = config.getFloat("saturationMultiplier", ECONOMY, 1, 0, 1000, "Supply points per restored saturation point.");
        foodOverrides = config.getStringList("foodOverrides", ECONOMY, new String[0], "Item-specific values: mod:item[@metadata]=points.");
        foodBlacklist = config.getStringList("foodBlacklist", ECONOMY, new String[]{"minecraft:rotten_flesh", "minecraft:poisonous_potato"},
                "Disallowed items: mod:item or mod:item@metadata.");

        cargoRows = config.getInt("soldierCargoRows", RECRUITMENT, 2, 1, 6, "Rows of nine cargo slots per hired soldier. Existing items remain accessible if the capacity is reduced.");
        upkeepInterval = config.getInt("interval", UPKEEP, 24000, 20, 1728000, "Elapsed world ticks between charges.");
        upkeepProcessing = config.getInt("processingInterval", UPKEEP, 100, 1, 1200, "Ticks between due-upkeep processing passes.");
        wageMultiplier = config.getFloat("currencyMultiplier", UPKEEP, 1, 0, 100, "Multiplier for preset wages.");
        rationMultiplier = config.getFloat("foodMultiplier", UPKEEP, 1, 0, 100, "Multiplier for preset supply consumption.");
        upkeepUnloaded = config.getBoolean("chargeUnloaded", UPKEEP, true, "Apply upkeep even when the unit is unloaded.");
        upkeepOffline = config.getBoolean("chargeOffline", UPKEEP, false, "Apply upkeep while the owner is offline.");
        graceIntervals = config.getInt("graceIntervals", UPKEEP, 2, 0, 365, "Consecutive failed charges before performance penalties begin.");
        penalizeUnpaid = config.getBoolean("penalizeUnpaid", UPKEEP, true, "Unpaid troops react and aim less effectively after the grace period.");
        penalizeHungry = config.getBoolean("penalizeHungry", UPKEEP, true, "Hungry troops move more slowly and react less effectively after the grace period.");
        desertion = config.getBoolean("desertion", UPKEEP, false, "Allow prolonged shortages to cause desertion.");
        desertionIntervals = config.getInt("desertionIntervals", UPKEEP, 7, 1, 365, "Consecutive failed charges needed for desertion, after the grace period.");
        TerritorialRestitution.configure(config);
        SettlementRevenue.configure(config);
        factionFoundingCost = config.getInt("foundingCost", "Military.PlayerFactions", 0, 0, 1000000,
                "Coins required to found a faction. Zero permits founding without a fee.");
        diagnostics = config.getBoolean("debugLogging", "Military.Diagnostics", false,
                "Log occupation changes, recruitment, and regional generation decisions.");
        FieldAppearance.load(config);
    }

    private static boolean validDenominations(int[] values) {
        return values.length == 4 && values[0] == 1 && values[1] > 1 && values[2] > values[1]
                && values[3] > values[2] && values[3] <= 1000000;
    }

    private static int cap(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
