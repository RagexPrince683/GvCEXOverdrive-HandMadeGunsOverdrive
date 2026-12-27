package hmggvcmob.military;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpw.mods.fml.common.FMLLog;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.camp.CampObj;
import hmggvcmob.entity.IflagBattler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

public final class MilitaryRelations {
    public static final int MIN_REPUTATION = -1000000, MAX_REPUTATION = 1000000;
    private static final int MAX_FACTIONS = 32;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]{1,48}");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Faction> FACTIONS = new LinkedHashMap<>();
    private static final Map<String, Map<String, Integer>> RELATIONS = new HashMap<>();
    private static final Map<String, Map<String, Integer>> CONFIGURED_RELATIONS = new HashMap<>();
    private static final Map<String, Map<String, Integer>> LEGACY_RELATIONS = new HashMap<>();
    private static final Map<String, Map<String, Integer>> PRE_BLOC_RELATIONS = new HashMap<>();
    private static Map<String, Map<String, Integer>> founding = CONFIGURED_RELATIONS;
    private static final Map<String, List<String>> OPPOSITION = new HashMap<>();
    private static final NavigableMap<Integer, Standing> STANDINGS = new TreeMap<>();
    private static volatile List<String> ids = Collections.emptyList();
    static final String CINDER = "cinder_raiders", INDEPENDENT = "independent";
    static final int HOSTILE = -40, ALLIED = 60;

    private MilitaryRelations() {}

    static void load(Path directory, String[] entries) {
        FACTIONS.clear();
        RELATIONS.clear();
        OPPOSITION.clear();
        loadStandings();
        CivilizationRoster.install();
        definition("maritime").loot = new String[]{"minecraft:bread", "minecraft:torch"};
        definition("insurgency").loot = new String[]{"minecraft:bread", "minecraft:coal"};
        definition("free_company").loot = new String[]{"minecraft:iron_ingot", "GVCGuns:HealthPack"};
        definition("cinder_raiders").loot = new String[]{"minecraft:gold_nugget", "minecraft:coal", "minecraft:leather"};
        definition("northline").loot = new String[]{"minecraft:coal", "minecraft:cooked_beef"};
        definition("maritime").firearmClasses = new String[]{"ASSAULT_RIFLE", "MACHINE_GUN", "SHOTGUN", "SPECIAL"};
        definition("insurgency").firearmClasses = new String[]{"ASSAULT_RIFLE", "SHOTGUN", "SPECIAL"};
        definition("dunewatch").firearmClasses = new String[]{"ASSAULT_RIFLE", "SHOTGUN", "SPECIAL"};
        definition("northline").firearmClasses = new String[]{"ASSAULT_RIFLE", "SNIPER_RIFLE", "SHOTGUN"};
        Path file = directory.resolve("factions.json");
        try {
            if (Files.notExists(file)) {
                try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    JSON.toJson(FACTIONS.values().toArray(new Faction[0]), writer);
                }
            }
            JsonObject legacyProfiles = legacyProfiles("phase5-faction-defaults.json");
            JsonObject previous = legacyProfiles("pre-bloc-defaults.json");
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement definitions = new JsonParser().parse(reader);
                if (!definitions.isJsonArray()) throw new IllegalArgumentException("Expected a faction array");
                for (JsonElement entry : definitions.getAsJsonArray()) {
                    if (!entry.isJsonObject()) continue;
                    JsonObject fields = entry.getAsJsonObject();
                    JsonElement key = fields.get("id");
                    Faction builtin = key != null && key.isJsonPrimitive() ? FACTIONS.get(key.getAsString()) : null;
                    JsonObject merged = builtin == null ? new JsonObject() : JSON.toJsonTree(builtin).getAsJsonObject();
                    JsonObject oldDefaults = builtin == null || fields.has("secondaryBiomes") || !legacyProfiles.has(builtin.id)
                            ? new JsonObject() : legacyProfiles.getAsJsonObject(builtin.id);
                    JsonElement diplomacy = fields.get("diplomacyDefaults");
                    boolean oldRoster = diplomacy == null || "1".equals(diplomacy.toString()) || "2".equals(diplomacy.toString());
                    JsonObject preBloc = builtin != null && previous.has(builtin.id) && oldRoster
                            ? previous.getAsJsonObject(builtin.id) : new JsonObject();
                    for (Map.Entry<String, JsonElement> field : fields.entrySet()) {
                        if (builtin != null && "diplomacyDefaults".equals(field.getKey())) continue;
                        if (!field.getValue().equals(oldDefaults.get(field.getKey()))
                                && !field.getValue().equals(preBloc.get(field.getKey()))) merged.add(field.getKey(), field.getValue());
                    }
                    Faction definition;
                    try {
                        definition = JSON.fromJson(merged, Faction.class);
                    } catch (RuntimeException invalid) {
                        FMLLog.warning("[GVC military] Ignored invalid faction entry in %s: %s", file, invalid.getMessage());
                        continue;
                    }
                    if (builtin != null && !fields.has("diplomacyDefaults")) {
                        if (definition.hostileBelow == -100) definition.hostileBelow = builtin.hostileBelow;
                        if (definition.initialReputation == 10 && ("maritime".equals(definition.id)
                                || "free_company".equals(definition.id) || "northline".equals(definition.id))) {
                            definition.initialReputation = builtin.initialReputation;
                        }
                    }
                    if (INDEPENDENT.equals(definition.id)) definition.pledging = false;
                    if (definition.valid() && !dynamicId(definition.id)
                            && (FACTIONS.size() < MAX_FACTIONS || FACTIONS.containsKey(definition.id))) {

                        if ("free_company".equals(definition.id) && Integer.valueOf(2).equals(definition.entryTier)
                                && builtin != null && !fields.has("secondaryBiomes")) definition.entryTier = builtin.entryTier;
                        FACTIONS.put(definition.id, definition);
                    } else {
                        FMLLog.warning("[GVC military] Ignored invalid or excess faction entry in %s", file);
                    }
                }
            }
        } catch (IOException | RuntimeException failure) {
            FMLLog.warning("[GVC military] Cannot load factions from %s: %s", file, failure.getMessage());
        }
        ids = Collections.unmodifiableList(new ArrayList<>(FACTIONS.keySet()));
        loadRelations(entries, 1, LEGACY_RELATIONS);
        loadRelations(entries, 2, PRE_BLOC_RELATIONS);
        loadRelations(entries, 3, CONFIGURED_RELATIONS);
        for (String id : ids) updateOpponents(id);
    }

    private static JsonObject legacyProfiles(String file) throws IOException {
        try (InputStream stream = MilitaryRelations.class.getResourceAsStream("/assets/gvcmob/military/" + file)) {
            if (stream == null) return new JsonObject();
            return new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void loadRelations(String[] entries, int version, Map<String, Map<String, Integer>> defaults) {
        RELATIONS.clear();
        for (String id : ids) RELATIONS.put(id, new HashMap<>());
        CivilizationRoster.relations(version);
        for (Faction faction : FACTIONS.values()) {
            if (faction.relations == null) continue;
            for (Map.Entry<String, Integer> relation : faction.relations.entrySet()) {
                if (relation.getValue() != null) setRelation(faction.id, relation.getKey(), relation.getValue());
            }
        }
        for (String entry : entries) {
            String[] fields = entry.trim().split("[=,]", -1);
            if (fields.length != 3) continue;
            try {
                setRelation(fields[0].trim(), fields[1].trim(), Integer.parseInt(fields[2].trim()));
            } catch (NumberFormatException invalid) {
                FMLLog.warning("[GVC military] Invalid faction relation: %s", entry);
            }
        }
        defaults.clear();
        RELATIONS.forEach((id, relations) -> defaults.put(id, new HashMap<>(relations)));
    }

    private static void updateOpponents(String faction) {
        List<String> enemies = new ArrayList<>();
        for (String candidate : ids) if (available(candidate) && !permanentlyHostile(candidate)
                && !INDEPENDENT.equals(candidate) && atWar(faction, candidate)) enemies.add(candidate);
        OPPOSITION.put(faction, Collections.unmodifiableList(enemies));
    }

    static boolean addPlayerFaction(Faction faction) {
        if (!faction.valid() || !faction.id.startsWith("player_") || FACTIONS.size() >= MAX_FACTIONS + 32
                || FACTIONS.containsKey(faction.id)) return false;
        FACTIONS.put(faction.id, faction);
        RELATIONS.put(faction.id, new HashMap<>());
        ids = Collections.unmodifiableList(new ArrayList<>(FACTIONS.keySet()));
        UnitPresets.addFaction(faction.id, FactionDoctrine.byId(faction.doctrineId));
        updateOpponents(faction.id);
        return true;
    }

    static void clearPlayerFactions() {
        useWorldRelations(3);
    }

    static void removePlayerFaction(String id) {
        if (!dynamic(id)) return;
        FACTIONS.remove(id);
        RELATIONS.remove(id);
        for (Map<String, Integer> relations : RELATIONS.values()) relations.remove(id);
        OPPOSITION.remove(id);
        UnitPresets.removeFaction(id);
        ids = Collections.unmodifiableList(new ArrayList<>(FACTIONS.keySet()));
        for (String faction : ids) updateOpponents(faction);
    }

    static void discardSovereignDiplomacy(String id) {
        RELATIONS.get(id).clear();
        for (Map<String, Integer> relations : RELATIONS.values()) relations.remove(id);
        for (String faction : ids) updateOpponents(faction);
    }

    static boolean setSuzerain(String id, String target) {
        if (!dynamic(id)) return false;
        if (!target.isEmpty() && (!available(target) || permanentlyHostile(target) || INDEPENDENT.equals(target))) return false;
        String next = target;
        while (!next.isEmpty()) {
            if (id.equals(next)) return false;
            Faction parent = definition(next);
            next = parent == null ? "" : parent.suzerain;
        }
        definition(id).suzerain = target;
        for (String faction : ids) updateOpponents(faction);
        return true;
    }

    /** Internal player affiliation and external political authority are saved separately. */
    public static String sovereign(String faction) {
        if (faction == null) return "";
        Faction profile = definition(faction);
        while (profile != null && available(profile.suzerain)) {
            faction = profile.suzerain;
            profile = definition(faction);
        }
        return faction;
    }

    public static String serviceFaction(UUID player) {
        return sovereign(allegiance(player));
    }

    static void useWorldRelations(int version) {
        founding = version >= 3 ? CONFIGURED_RELATIONS : version == 2 ? PRE_BLOC_RELATIONS : LEGACY_RELATIONS;
        FACTIONS.keySet().removeIf(MilitaryRelations::dynamicId);
        RELATIONS.clear();
        founding.forEach((id, relations) -> RELATIONS.put(id, new HashMap<>(relations)));
        OPPOSITION.clear();
        UnitPresets.clearPlayerFactions();
        ids = Collections.unmodifiableList(new ArrayList<>(FACTIONS.keySet()));
        for (String id : ids) updateOpponents(id);
    }

    private static boolean dynamicId(String id) { return id.startsWith("player_"); }
    static boolean dynamic(String id) { return id != null && dynamicId(id) && FACTIONS.containsKey(id); }

    static boolean member(UUID player, String faction) {
        return player != null && dynamic(faction) && member(MilitaryEconomy.get().findAccount(player), faction);
    }

    static boolean member(MilitaryEconomy.Account account, String faction) {
        return account != null && dynamic(faction) && faction.equals(account.allegiance) && available(faction);
    }

    static Map<String, Integer> diplomacy(String faction) {
        return Collections.unmodifiableMap(RELATIONS.get(faction));
    }

    private static void loadStandings() {
        STANDINGS.clear();
        STANDINGS.put(MIN_REPUTATION, new Standing("Hostile", 0, 0));
        for (String entry : MilitaryConfig.militaryStandings) {
            String[] fields = entry.split(",", -1);
            if (fields.length != 4) continue;
            try {
                int minimum = clamp(Integer.parseInt(fields[0].trim()));
                String label = fields[1].trim();
                int tier = Integer.parseInt(fields[2].trim());
                int discount = Integer.parseInt(fields[3].trim());
                if (!label.isEmpty() && label.length() <= 32 && tier >= 0 && tier <= 10 && discount >= 0 && discount <= 90) {
                    STANDINGS.put(minimum, new Standing(label, tier, discount));
                }
            } catch (NumberFormatException invalid) {
                FMLLog.warning("[GVC military] Invalid standing: %s", entry);
            }
        }
    }

    static void addBuiltin(String id, String name, String camp, int color) {
        Faction faction = new Faction();
        faction.id = id;
        faction.name = name;
        faction.initialReputation = 0;
        faction.camp = camp;
        faction.color = color;
        FACTIONS.put(id, faction);
    }

    private static boolean validCampProfile(String id) {
        return "regular".equals(id) || "irregular".equals(id) || "contract".equals(id);
    }

    static void identity(String id, String insignia, String architecture, String doctrine,
                                 int regionalWeight, int price, String... biomes) {
        Faction faction = definition(id);
        faction.insignia = insignia;
        faction.architecture = architecture;
        faction.doctrine = doctrine;
        faction.regionalWeight = regionalWeight;
        faction.price = price;
        faction.biomes = biomes;
    }

    static void setRelation(String first, String second, int score) {
        if (!isFaction(first) || !isFaction(second) || first.equals(second)) return;
        int relation = Math.max(-100, Math.min(100, score));
        RELATIONS.get(first).put(second, relation);
        RELATIONS.get(second).put(first, relation);
        if (OPPOSITION.containsKey(first)) updateOpponents(first);
        if (OPPOSITION.containsKey(second)) updateOpponents(second);
    }

    public static List<String> factions() { return ids; }
    static List<String> opponents(String faction) { return OPPOSITION.getOrDefault(faction, Collections.emptyList()); }
    static Faction definition(String id) { return FACTIONS.get(id); }
    public static String displayName(String id) {
        Faction faction = definition(id);
        return faction == null ? id : faction.name;
    }
    public static String insignia(String id) {
        Faction faction = definition(id);
        return faction == null ? "independent" : faction.insignia;
    }

    public static int color(String id) {
        Faction faction = definition(id);
        return faction == null ? 0x899CA8 : faction.color;
    }

    public static int secondaryColor(String id) {
        Faction faction = definition(id);
        return faction == null ? 0x333A40 : faction.secondaryColor;
    }

    public static String textureProfile(String id) {
        Faction faction = definition(id);
        return faction == null ? "contract" : faction.camp;
    }
    static boolean isFaction(String id) { return FACTIONS.containsKey(id); }
    static boolean available(String id) {
        Faction faction = definition(id);
        return faction != null && faction.enabled;
    }
    static boolean validId(String id) { return id != null && ID.matcher(id).matches(); }

    public static String faction(CampObj camp) {
        if (camp != null && (camp == GVCMobPlus.guerrillas || camp == GVCMobPlus.guerrillas_AirBase)) return "insurgency";
        if (camp != null && (camp == GVCMobPlus.soldiers || camp == GVCMobPlus.soldiers_AirBase)) return "maritime";
        return INDEPENDENT;
    }

    public static CampObj camp(String id) {
        Faction faction = definition(id);
        String profile = faction == null ? id : faction.camp;
        if ("irregular".equals(profile)) return GVCMobPlus.guerrillas;
        if ("regular".equals(profile)) return GVCMobPlus.soldiers;
        return GVCMobPlus.forPlayer;
    }

    public static String faction(Entity entity) {
        if (entity instanceof EntityCivilian) return ((EntityCivilian)entity).faction();
        if (entity instanceof EntityMilitaryUnit) return ((EntityMilitaryUnit) entity).faction();
        if (entity instanceof EntityMilitaryTrader) return ((EntityMilitaryTrader) entity).faction();
        if (entity instanceof IflagBattler) return faction(((IflagBattler) entity).getCampObj());
        return null;
    }

    public static int factionRelation(String first, String second) {
        first = sovereign(first);
        second = sovereign(second);
        if (first == null || !isFaction(first) || !isFaction(second)) return 0;
        if (!first.equals(second) && (permanentlyHostile(first) || permanentlyHostile(second))) return -100;
        return first.equals(second) ? 100 : RELATIONS.get(first).getOrDefault(second, 0);
    }

    static boolean permanentlyHostile(String faction) { return CINDER.equals(faction); }
    public static boolean atWar(String first, String second) { return factionRelation(first, second) <= HOSTILE; }

    static boolean foundingWar(String first, String second) {
        if (first.equals(second) || first.isEmpty() || second.isEmpty()) return false;
        return permanentlyHostile(first) || permanentlyHostile(second)
                || founding.getOrDefault(first, Collections.emptyMap()).getOrDefault(second, 0) <= HOSTILE;
    }

    static boolean allied(String first, String second) {
        return !sovereign(first).equals(sovereign(second)) && factionRelation(first, second) >= ALLIED;
    }

    static String disposition(String first, String second) {
        int score = factionRelation(first, second);
        if (permanentlyHostile(first) || permanentlyHostile(second)) return "permanent";
        if (score >= ALLIED) return "allied";
        if (score > 0) return "friendly";
        if (score == 0) return "neutral";
        if (score > -10) return "distrusted";
        return score <= HOSTILE ? "war" : "hostile";
    }

    public static int reputation(UUID player, String id) {
        Faction faction = definition(id);
        if (player == null || faction == null) throw new IllegalArgumentException("Player and known faction required");
        if (permanentlyHostile(id)) return MIN_REPUTATION;
        int personal = personalReputation(player, id);
        return personal > faction.hostileBelow && member(player, id) ? MAX_REPUTATION : personal;
    }

    static int personalReputation(UUID player, String id) {
        if (permanentlyHostile(id)) return MIN_REPUTATION;
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player);
        int initial = definition(id).initialReputation;
        return account == null ? initial : account.relations.getOrDefault(id, initial);
    }

    public static void setReputation(UUID player, String faction, int score) {
        if (player == null || !isFaction(faction)) throw new IllegalArgumentException("Player and known faction required");
        if (permanentlyHostile(faction)) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        int value = clamp(score);
        Integer previous = account.relations.get(faction);
        boolean earned = previous != null && AlignmentTitles.record(account, faction, previous);
        earned |= AlignmentTitles.record(account, faction, value);
        if (earned) economy.markDirty();
        if (!Integer.valueOf(value).equals(account.relations.get(faction))) {
            int hostileBelow = definition(faction).hostileBelow;
            boolean wasHostile = account.relations.getOrDefault(faction, definition(faction).initialReputation) <= hostileBelow;
            account.relations.put(faction, value);
            economy.changed(account);
            if (wasHostile != (value <= hostileBelow)) economy.revenue.allegianceChanged(player, faction);
            if (value >= MilitaryConfig.allianceAlignment) MilitaryReputation.evaluateAlliance(economy, player, faction);
        }
    }

    public static String allegiance(UUID player) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player);
        return account != null && available(account.allegiance) && !INDEPENDENT.equals(account.allegiance) && !permanentlyHostile(account.allegiance) ? account.allegiance : "";
    }

    static int pledgeRequired(String faction) {
        Faction profile = definition(faction);
        if (profile.pledgeAlignment != null) return profile.pledgeAlignment;
        return profile.allegianceRequired == 1000 ? MilitaryConfig.allegianceMinimum : profile.allegianceRequired;
    }

    static String pledgeRestriction(UUID player, String faction) {
        Faction target = definition(faction);
        if (target == null || !target.enabled || dynamic(faction) || INDEPENDENT.equals(faction)
                || permanentlyHostile(faction) || !target.pledging) return "pledge_closed";
        String current = allegiance(player), service = serviceFaction(player);
        if (faction.equals(service)) return "pledge_already";
        if (!current.isEmpty() && (!dynamic(current) || !current.equals(FactionOffice.founded(player)) || !current.equals(service))) {
            return "faction_leave_first";
        }
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player);
        if (account != null && MilitaryEconomy.now() < account.allegianceAfter) return "pledge_cooldown";
        if (hostileToPlayer(player, faction)) return "pledge_hostile";
        return personalReputation(player, faction) < pledgeRequired(faction) ? "pledge_alignment" : "";
    }

    static void renunciationPenalty(MilitaryEconomy.Account account, String former) {
        if (available(former)) MilitaryReputation.adjust(account, former, -MilitaryConfig.allegiancePenalty);
    }

    public static int playerRelation(EntityPlayer player, String faction) {
        Faction definition = definition(faction);
        return definition == null ? 0 : permanentlyHostile(faction) ? MIN_REPUTATION
                : player.worldObj.isRemote ? definition.initialReputation : effectiveStanding(player.getUniqueID(), faction);
    }

    public static boolean hostileToPlayer(UUID player, String faction) {
        Faction definition = definition(faction);
        return definition != null && (permanentlyHostile(faction) || effectiveStanding(player, faction) <= definition.hostileBelow);
    }

    static int effectiveStanding(UUID player, String faction) {
        int personal = reputation(player, faction);
        String pledge = allegiance(player);
        if (pledge.isEmpty() || pledge.equals(faction)) return personal;
        // An enlistment makes the player a combatant. It never grants personal trade or rank credit.
        if (!dynamic(pledge) && !atWar(pledge, faction)) return personal;
        int relation = factionRelation(pledge, faction);
        Faction other = definition(faction);
        if (relation <= -10 && other != null) return Math.min(personal, Math.min(relation, other.hostileBelow));
        if (personal < 0 || other != null && personal <= other.hostileBelow) return personal;
        return Math.max(personal, relation);
    }

    static boolean permitsTrade(EntityPlayer player, String faction) {
        Faction definition = definition(faction);
        return definition != null && definition.enabled && !hostileToPlayer(player.getUniqueID(), faction)
                && (member(player.getUniqueID(), faction) || playerRelation(player, faction) >= definition.tradeRequired);
    }

    static UUID owner(Entity entity) {
        return entity instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit) entity).owner() : null;
    }

    public static boolean hostile(Entity source, Entity other) {
        String faction = faction(source);
        if (!isFaction(faction) || other == null) return false;
        UUID owner = combatOwner(source);
        if (other instanceof EntityPlayer) {
            UUID player = other.getUniqueID();
            if (player.equals(owner)) return false;
            if (source instanceof EntityMilitaryUnit && TerritoryCapture.targetingClaimant((EntityMilitaryUnit)source, (EntityPlayer)other)) return true;
            if (source.worldObj.isRemote) return false;
            if (member(player, faction)) return hostileToPlayer(player, faction);
            if (MilitaryReputation.retaliating(source, other)) return true;
            return hostileToPlayer(player, faction);
        }
        String opposing = faction(other);
        if (source instanceof EntityMilitaryUnit && other instanceof EntityMilitaryUnit
                && TerritoryCapture.oppose((EntityMilitaryUnit)source, (EntityMilitaryUnit)other)) return true;
        if (dynamic(faction) && other instanceof EntityMilitaryTrader) return false;
        if (other instanceof EntityCivilian) {
            if (definition(faction).civilianPolicy != CivilianPolicy.ENCOURAGED || !atWar(faction, opposing)) return false;
        }
        if (MilitaryReputation.retaliating(source, other)) return true;
        if (!isFaction(opposing)) return false;
        UUID otherOwner = combatOwner(other);
        if (owner != null && owner.equals(otherOwner)) return false;
        if (atWar(faction, opposing) && (dynamic(faction) || dynamic(opposing)
                || permanentlyHostile(faction) || permanentlyHostile(opposing))) return true;
        if (faction.equals(opposing) && dynamic(faction)) return false;
        if (!source.worldObj.isRemote && (owner != null || otherOwner != null)) {
            return owner != null && hostileToPlayer(owner, opposing) || otherOwner != null && hostileToPlayer(otherOwner, faction);
        }
        return atWar(faction, opposing);
    }

    static boolean hostileOwnedVehicle(EntityMilitaryUnit crew, UUID owner) {
        return !owner.equals(combatOwner(crew)) && hostileToPlayer(owner, crew.faction());
    }

    private static UUID combatOwner(Entity unit) {
        if (!(unit instanceof EntityMilitaryUnit)) return null;
        EntityMilitaryUnit soldier = (EntityMilitaryUnit)unit;
        return soldier.territorialOwner() == null ? soldier.owner() : soldier.territorialOwner();
    }

    static int clamp(int score) { return Math.max(MIN_REPUTATION, Math.min(MAX_REPUTATION, score)); }

    static Standing standing(int score) { return STANDINGS.floorEntry(clamp(score)).getValue(); }

    static int recruitmentTier(String id, int score) {
        Faction faction = definition(id);
        int tier = standing(score).tier;
        if (!faction.enabled || permanentlyHostile(id) || score < faction.recruitRequired || score <= faction.hostileBelow || tier == 0) return 0;
        return Math.max(tier, faction.entryTier == null ? 1 : faction.entryTier);
    }

    static int requirement(UnitPresets.Preset preset) {
        int minimum = preset.minimumReputation == null ? preset.requiredRelation : Math.max(preset.requiredRelation, preset.minimumReputation);
        return recruitmentRequirement(preset.faction, offerTier(preset), minimum);
    }

    static int offerTier(UnitPresets.Preset preset) {
        return Math.max(preset.tier, preset.rank > 1 ? 5 : preset.rank > 0 ? 4 : 1);
    }

    static int nextRecruitmentAlignment(String faction, int score) {
        return recruitmentRequirement(faction, recruitmentTier(faction, score) + 1, score);
    }

    private static int recruitmentRequirement(String faction, int tier, int minimum) {
        Faction profile = definition(faction);
        int min = Math.max(Math.max(profile.recruitRequired, profile.tradeRequired), Math.max(profile.hostileBelow + 1, minimum));
        for (Map.Entry<Integer, Standing> entry : STANDINGS.entrySet()) {
            Integer next = STANDINGS.higherKey(entry.getKey());
            int candidate = Math.max(min, entry.getKey());
            if (candidate <= MAX_REPUTATION && (next == null || candidate < next)
                    && recruitmentTier(faction, candidate) >= tier) return candidate;
        }
        return MAX_REPUTATION + 1;
    }

    static int discount(UUID player, String id) {
        int discount = standing(personalReputation(player, id)).discount;
        if (id.equals(serviceFaction(player))) discount += definition(id).allegianceDiscount;
        return Math.min(90, discount);
    }

    static void writeFactions(NBTTagCompound snapshot, UUID player) {
        NBTTagList rows = new NBTTagList();
        String pledged = allegiance(player);
        snapshot.setString("Allegiance", pledged);
        snapshot.setLong("AllegianceWait", Math.max(0, MilitaryEconomy.get().account(player).allegianceAfter - MilitaryEconomy.now()));
        snapshot.setInteger("AllegiancePenalty", MilitaryConfig.allegiancePenalty);
        for (String id : ids) {
            Faction faction = definition(id);
            if (INDEPENDENT.equals(id) || !faction.enabled && !id.equals(pledged)) continue;
            int score = personalReputation(player, id);
            int standing = effectiveStanding(player, id);
            Standing rank = standing(score);
            Integer next = STANDINGS.higherKey(score);
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", id);
            row.setString("Name", faction.name);
            row.setString("Description", faction.description);
            row.setString("Lore", faction.lore);
            row.setTag("PreferredBiomes", biomeList(faction.biomes));
            row.setTag("SecondaryBiomes", biomeList(faction.secondaryBiomes));
            describeIdentity(row, id);
            row.setString("Doctrine", faction.doctrine);
            row.setInteger("ReservePercent", faction.reservePercent);
            MilitaryVehicles.equipmentSummary(id, row);
            row.setString("Architecture", faction.architecture);
            row.setInteger("Color", faction.color);
            row.setInteger("Secondary", faction.secondaryColor);
            row.setInteger("Accent", faction.accentColor);
            row.setString("CivilianPolicy", faction.civilianPolicy.name());
            row.setInteger("HostileBelow", faction.hostileBelow);
            row.setInteger("TradeRequired", Math.max(faction.hostileBelow, faction.tradeRequired));
            row.setInteger("RecruitRequired", recruitmentRequirement(id, 1, MIN_REPUTATION));
            row.setInteger("MinimumRecruit", recruitmentRequirement(id, 1, MIN_REPUTATION));
            row.setInteger("NextRecruit", nextRecruitmentAlignment(id, score));
            row.setBoolean("Permanent", permanentlyHostile(id));
            row.setInteger("Score", score);
            row.setInteger("PersonalScore", score);
            row.setString("Standing", rank.label);
            row.setString("AlignmentTitle", AlignmentTitles.key(id, score));
            row.setInteger("NextTitle", AlignmentTitles.next(score));
            row.setInteger("Tier", standing <= faction.hostileBelow ? 0 : recruitmentTier(id, score));
            row.setInteger("Discount", discount(player, id));
            row.setInteger("Next", next == null ? score : next);
            row.setInteger("Previous", STANDINGS.floorKey(score));
            boolean permanent = permanentlyHostile(id);
            row.setBoolean("Hostile", permanent || standing <= faction.hostileBelow);
            row.setBoolean("Trade", !permanent && standing > faction.hostileBelow && standing >= faction.tradeRequired);
            row.setBoolean("Pledging", !permanent && faction.pledging);
            row.setInteger("PledgeRequired", pledgeRequired(id));
            row.setBoolean("CanPledge", pledgeRestriction(player, id).isEmpty());
            row.setBoolean("Commissioned", id.equals(serviceFaction(player)));
            row.setInteger("PledgeDiscount", faction.allegianceDiscount);
            row.setBoolean("Capture", !permanent && faction.settlementCapture && MilitaryConfig.factionCapture);
            row.setBoolean("Infrastructure", !permanent && faction.memberInfrastructure);
            row.setString("Allies", relatedNames(id, 1));
            row.setString("Enemies", relatedNames(id, -1));
            row.setString("Neutral", relatedNames(id, 0));
            NBTTagList diplomacy = new NBTTagList();
            for (String other : ids) {
                if (id.equals(other) || !available(other)) continue;
                NBTTagCompound relation = new NBTTagCompound();
                relation.setString("Name", displayName(other));
                relation.setString("State", disposition(id, other));
                diplomacy.appendTag(relation);
            }
            row.setTag("Diplomacy", diplomacy);
            MilitaryQuests.stats(row, MilitaryEconomy.get().account(player), id);
            rows.appendTag(row);
        }
        snapshot.setTag("Factions", rows);
    }

    private static String relatedNames(String faction, int disposition) {
        List<String> names = new ArrayList<>();
        for (String id : ids) {
            if (id.equals(faction) || !available(id)) continue;
            int relation = factionRelation(faction, id);
            if ((relation <= HOSTILE ? -1 : relation < ALLIED ? 0 : 1) == disposition) names.add(definition(id).name);
        }
        return String.join(", ", names);
    }

    static final class Standing {
        final String label;
        final int tier, discount;

        Standing(String label, int tier, int discount) {
            this.label = label;
            this.tier = tier;
            this.discount = discount;
        }
    }

    enum CivilianPolicy { ENCOURAGED, ALLOWED, DISALLOWED }

    static void describeIdentity(NBTTagCompound row, String id) {
        row.setString("Insignia", insignia(id));
        row.setBoolean("PlayerFaction", dynamic(id));
    }

    private static NBTTagList biomeList(String[] biomes) {
        NBTTagList result = new NBTTagList();
        for (String biome : biomes) result.appendTag(new net.minecraft.nbt.NBTTagString(biome));
        return result;
    }

    static final class Faction {
        String id, name, description = "", camp = "contract";
        UUID founder;
        transient String suzerain = "";
        final transient Set<String> automaticAlliances = new LinkedHashSet<>();
        String doctrineId = "";
        long policyAfter;
        String insignia = "independent", architecture = "", doctrine = "", lore = "", uniform = "";
        int secondaryColor = 0x333A40, accentColor = 0xE4D6AA;
        String[] biomes = {}, secondaryBiomes = {}, structures = {}, equipment = {}, firearmClasses = {}, recruitment = {}, quests = {}, loot = {};
        int[] troopSkillWeights = {22, 56, 16, 5, 1};
        Map<String, Integer> relations = new LinkedHashMap<>();
        int regionalWeight = 8, price = 100, frontierReachPercent = 100;
        String[] men = {}, women = {}, families = {}, places = {}, districts = {};
        int reservePercent = 100;
        int diplomacyDefaults = 3;
        int initialReputation = 0, hostileBelow = -10, tradeRequired = -9, recruitRequired = 0;
        int allegianceRequired = 1000, allegianceDiscount = 10, color = 0xD8BA72;
        Integer pledgeAlignment;
        Integer entryTier;
        CivilianPolicy civilianPolicy = CivilianPolicy.DISALLOWED;
        double gainMultiplier = 1, lossMultiplier = 1;
        boolean enabled = true, pledging = true, settlementCapture = true, memberInfrastructure = true;

        private static boolean validNames(String[] pool) {
            return pool != null && pool.length <= 128 && java.util.Arrays.stream(pool).allMatch(value ->
                    value != null && !value.trim().isEmpty() && value.length() <= 32);
        }

        boolean valid() {
            return reservePercent >= 50 && reservePercent <= 150
                    && validNames(men) && validNames(women) && validNames(families) && validNames(places) && validNames(districts)
                    && validId(id) && name != null && !name.trim().isEmpty() && name.length() <= 48
                    && description != null && description.length() <= 256 && validCampProfile(camp)
                    && validId(insignia) && architecture != null && architecture.length() <= 64
                    && doctrine != null && doctrine.length() <= 64 && lore != null && lore.length() <= 900
                    && biomes != null && secondaryBiomes != null && structures != null && equipment != null && firearmClasses != null
                    && recruitment != null && quests != null && loot != null && civilianPolicy != null
                    && troopSkillWeights != null && troopSkillWeights.length == 5
                    && java.util.Arrays.stream(troopSkillWeights).allMatch(weight -> weight >= 0 && weight <= 1000)
                    && regionalWeight >= 0 && regionalWeight <= 1000 && price >= 25 && price <= 400
                    && frontierReachPercent >= 0 && frontierReachPercent <= 200
                    && initialReputation == clamp(initialReputation) && hostileBelow == clamp(hostileBelow)
                    && tradeRequired == clamp(tradeRequired) && recruitRequired == clamp(recruitRequired)
                    && allegianceRequired == clamp(allegianceRequired) && allegianceDiscount >= 0 && allegianceDiscount <= 90
                    && (pledgeAlignment == null || pledgeAlignment >= 0 && pledgeAlignment <= MAX_REPUTATION)
                    && (entryTier == null || entryTier >= 1 && entryTier <= 10)
                    && gainMultiplier >= 0 && gainMultiplier <= 100 && lossMultiplier >= 0 && lossMultiplier <= 100;
        }
    }
}
