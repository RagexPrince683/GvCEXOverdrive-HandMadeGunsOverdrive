package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class MilitaryQuests {
    private static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();
    private static Settings settings = new Settings();
    private static final int LIMIT = 8;
    private static final String[] GIVEN = {"Ada", "Avery", "Cem", "Eleni", "Farah", "Hana", "Ilya", "Imani",
            "Jules", "Lea", "Marek", "Mina", "Nadia", "Noor", "Oren", "Ren", "Rhea", "Sana", "Tariq", "Vera",
            "Wei", "Yara", "Yusuf", "Zofia"};
    private static final String[] FAMILY = {"Alder", "Arden", "Bay", "Bracken", "Cross", "Fern", "Hale", "Harbor",
            "Kestrel", "Lake", "Moss", "Reed", "Rowan", "Sable", "Vale", "Wren"};
    private static final String[] MEN = {"Amir", "Anton", "Cem", "Eli", "Ilya", "Jules", "Marek", "Oren",
            "Ren", "Samir", "Tariq", "Wei", "Yusuf"};
    private static final String[] WOMEN = {"Ada", "Eleni", "Farah", "Hana", "Imani", "Lea", "Mina", "Nadia",
            "Noor", "Rhea", "Sana", "Vera", "Yara", "Zofia"};

    private MilitaryQuests() {}

    enum Type {
        HOSTILES, FACTION, UNIT, DELIVER, RECOVER, CLEAR, CAPTURE, LIBERATE, DISCOVER, VISIT;

        boolean needsSite() {
            return this == CLEAR || this == CAPTURE || this == LIBERATE || this == DISCOVER || this == VISIT;
        }
    }

    static void load(Path directory) {
        DEFINITIONS.clear();
        settings = MilitarySites.read(directory, "quests.json", Settings.class, new Settings(), true);
        settings.maxActive = Math.max(1, Math.min(LIMIT, settings.maxActive));
        settings.discoveryRadius = Math.max(8, Math.min(48, settings.discoveryRadius));
        settings.searchRadius = Math.max(32, Math.min(512, settings.searchRadius));
        settings.offerRefreshDays = MathHelper.clamp_int(settings.offerRefreshDays, 1, 30);
        settings.providerRecoveryTicks = MathHelper.clamp_int(settings.providerRecoveryTicks, 200, 72000);
        if (settings.definitions == null) return;
        for (Definition definition : settings.definitions) {
            if (definition != null && definition.valid() && DEFINITIONS.size() < 128) {
                DEFINITIONS.putIfAbsent(definition.id, definition);
            }
        }
    }

    static String faction(Entity provider) {
        if (provider instanceof EntityCivilian) return ((EntityCivilian)provider).faction();
        String faction = MilitaryRelations.faction(provider);
        return faction == null ? "" : faction;
    }

    static String role(Entity provider) {
        if (provider instanceof EntityCivilian) return ((EntityCivilian)provider).occupation();
        if (provider instanceof EntityMilitaryTrader) {
            Occupation.TraderLocation location = ((EntityMilitaryTrader)provider).location();
            return location == null ? "" : location.role;
        }
        if (provider instanceof EntityMilitaryUnit) return ((EntityMilitaryUnit)provider).commandRank() > 0 ? "officer" : "soldier";
        return "";
    }

    static boolean permits(EntityPlayer player, Entity provider) {
        return eligibleProvider(player, provider) && player.getDistanceSqToEntity(provider) <= 64
                && player.canEntityBeSeen(provider);
    }

    private static boolean eligibleProvider(EntityPlayer player, Entity provider) {
        if (!settings.enabled || provider == null || provider.worldObj != player.worldObj || !player.isEntityAlive()
                || !provider.isEntityAlive() || !MilitaryRelations.available(faction(provider))
                || MilitaryRelations.permanentlyHostile(faction(provider))) return false;
        if (provider instanceof EntityCivilian) {
            EntityCivilian civilian = (EntityCivilian)provider;
            Occupation home = civilian.home();
            return !civilian.isChild() && !civilian.inDanger() && home != null && home.occupied() && !home.attacked
                    && !MilitaryRelations.atWar(civilian.faction(), home.faction())
                    && MilitaryRelations.permitsTrade(player, civilian.faction());
        }
        if (provider instanceof EntityMilitaryTrader) {
            EntityMilitaryTrader trader = (EntityMilitaryTrader)provider;
            Occupation post = trader.post();
            Occupation.TraderLocation station = trader.location();
            return MilitaryConfig.recruitment && post != null && station != null
                    && trader.getUniqueID().equals(station.entity) && MilitaryCommerce.offersQuests(station.role)
                    && (post.owner == null || post.owner.equals(player.getUniqueID()))
                    && MilitaryRelations.permitsTrade(player, faction(provider));
        }
        return provider instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)provider).owner() == null
                && ((EntityMilitaryUnit)provider).getAttackTarget() == null && !MilitaryRelations.hostile(provider, player)
                && MilitaryRelations.permitsTrade(player, faction(provider));
    }

    static UUID issuer(Entity provider) {
        if (provider instanceof EntityMilitaryTrader) {
            EntityMilitaryTrader trader = (EntityMilitaryTrader)provider;
            Occupation post = trader.post();
            Occupation.TraderLocation station = trader.location();
            if (post != null && station != null) {
                return UUID.nameUUIDFromBytes((post.id + "/" + station.key).getBytes(StandardCharsets.UTF_8));
            }
        }
        return provider.getUniqueID();
    }

    static boolean providersEnabled() { return settings.enabled; }

    private static UUID offerIssuer(Entity provider) {
        if (provider instanceof EntityCivilian) {
            EntityCivilian civilian = (EntityCivilian)provider;
            if (civilian.settlement() != null && civilian.slot() >= 0) {
                return UUID.nameUUIDFromBytes((civilian.settlement() + "/civilian/" + civilian.slot())
                        .getBytes(StandardCharsets.UTF_8));
            }
        }
        return issuer(provider);
    }

    static boolean offersAvailable(MilitaryEconomy.Account account, Entity provider, long now) {
        return settings.giverOfferCooldownTicks <= 0 || account.giverOfferCooldowns.getOrDefault(offerIssuer(provider), 0L) <= now;
    }

    static void completed(EntityPlayerMP player, MilitaryEconomy.Account account, Map<String, String> data) {
        long now = MilitaryEconomy.now();
        account.giverOfferCooldowns.values().removeIf(until -> until <= now);
        if (settings.giverOfferCooldownTicks <= 0) return;
        UUID giver = QuestOperations.uuid(data, "offerIssuer");
        if (giver == null) {
            giver = QuestOperations.uuid(data, "originalIssuer");
            if (giver == null) giver = QuestOperations.uuid(data, "issuer");
            Entity nearby = giver == null ? null : QuestOperations.nearProvider(player, giver.toString());
            if (nearby != null) giver = offerIssuer(nearby);
        }
        if (giver != null) account.giverOfferCooldowns.put(giver, now + settings.giverOfferCooldownTicks);
    }

    static boolean open(Entity provider, EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || !permits(player, provider)) return false;
        EntityPlayerMP owner = (EntityPlayerMP)player;
        if (QuestOperations.api(owner) == null) return false;
        QuestOperations.contact(owner, provider);
        Contract offer = selectOffer(owner, provider, MilitaryEconomy.get().account(owner.getUniqueID()), MilitaryEconomy.now());
        if (offer != null) QuestOperations.offer(owner, offer);
        if (QuestOperations.dialogue(owner, provider).isEmpty()) {
            if (provider instanceof EntityMilitaryTrader) {
                MilitaryRecruitment.open(owner, (EntityMilitaryTrader)provider);
                return true;
            }
            return false;
        }
        ContractDialogue.open(owner, provider, null);
        return true;
    }

    static boolean acceptance(QuestAPI.Context quest) {
        EntityPlayerMP player = quest.player().nativePlayer(EntityPlayerMP.class).orElse(null);
        if (player == null || !settings.enabled) return false;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        Map<String, String> data = quest.data();
        Definition definition = DEFINITIONS.get(data.get("definition"));
        Entity provider = QuestOperations.nearProvider(player, data.get("issuer"));
        long now = MilitaryEconomy.now();
        return definition != null && permits(player, provider) && offersAvailable(account, provider, now)
                && faction(provider).equals(data.get("faction"))
                && QuestOperations.activeCount(player) < settings.maxActive
                && eligible(account, provider, definition, now, quest.instance())
                && QuestOperations.failure(player, data, false) == null;
    }

    private static Contract selectOffer(EntityPlayer player, Entity provider, MilitaryEconomy.Account account, long now) {
        if (DEFINITIONS.isEmpty() || !offersAvailable(account, provider, now)
                || QuestOperations.activeCount(player) >= settings.maxActive) return null;
        UUID key = issuer(provider);
        if (QuestOperations.hasIssuer(player, key)) return null;
        int cycle = (int)(now / (24000L * settings.offerRefreshDays));
        int draw = key.hashCode() ^ Integer.rotateLeft(account.owner.hashCode(), 9) ^ cycle * 0x61C88647;
        draw ^= draw >>> 16;
        draw *= 0x7FEB352D;
        draw ^= draw >>> 15;
        if (Math.floorMod(draw, 100) >= providerChance(role(provider))) return null;
        List<Definition> candidates = new ArrayList<>();
        for (Definition definition : DEFINITIONS.values()) {
            if (eligible(account, provider, definition, now, null)) candidates.add(definition);
        }
        if (candidates.isEmpty()) return null;
        int roll = Math.floorMod(draw >>> 8, candidates.stream().mapToInt(candidate -> candidate.weight).sum());
        int start = 0;
        while (roll >= candidates.get(start).weight) roll -= candidates.get(start++).weight;
        List<Occupation> nearby = null;
        for (int attempt = 0; attempt < candidates.size(); attempt++) {
            Definition definition = candidates.get((start + attempt) % candidates.size());
            if (definition.type.needsSite() && nearby == null) {
                nearby = WorldSavedData_Flag.get(player.worldObj).near(MathHelper.floor_double(provider.posX),
                        MathHelper.floor_double(provider.posZ), settings.searchRadius);
            }
            Contract contract = offer(player, provider, definition, nearby);
            if (contract != null) return contract;
        }
        return null;
    }

    static NBTTagCompound indicatorSnapshot(EntityPlayerMP player) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Dimension", player.dimension);
        NBTTagList markers = new NBTTagList();
        tag.setTag("Markers", markers);
        if (!settings.enabled || !player.isEntityAlive()) return tag;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        AxisAlignedBB area = player.boundingBox.expand(26, 12, 26);
        addMarkers(player, player.worldObj.getEntitiesWithinAABB(EntityMilitaryUnit.class, area), account, now, markers);
        addMarkers(player, player.worldObj.getEntitiesWithinAABB(EntityMilitaryTrader.class, area), account, now, markers);
        addMarkers(player, player.worldObj.getEntitiesWithinAABB(EntityCivilian.class, area), account, now, markers);
        return tag;
    }

    private static void addMarkers(EntityPlayerMP player, List<?> entities, MilitaryEconomy.Account account, long now, NBTTagList markers) {
        for (Object value : entities) {
            if (markers.tagCount() >= 48) return;
            Entity provider = (Entity)value;
            if (player.getDistanceSqToEntity(provider) > 26 * 26 || !eligibleProvider(player, provider)) continue;
            int marker = markerState(player, provider, account, now);
            if (marker == 0) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Entity", provider.getEntityId());
            row.setByte("State", (byte)marker);
            markers.appendTag(row);
        }
    }

    static int markerState(EntityPlayer player, Entity provider) {
        return eligibleProvider(player, provider) ? markerState(player, provider,
                MilitaryEconomy.get().account(player.getUniqueID()), MilitaryEconomy.now()) : 0;
    }

    private static int markerState(EntityPlayer player, Entity provider, MilitaryEconomy.Account account, long now) {
        if (player instanceof EntityPlayerMP && QuestOperations.ready((EntityPlayerMP)player, provider)) return 2;
        return selectOffer(player, provider, account, now) == null ? 0 : 1;
    }

    private static int providerChance(String role) {
        Integer chance = settings.roleProviderPercent == null ? null : settings.roleProviderPercent.get(role);
        if (chance == null) chance = settings.providerPercent;
        if (chance != null) return MathHelper.clamp_int(chance, 0, 100);
        switch (role) {
            case "soldier": return 12;
            case "officer": case "quartermaster": return 20;
            case "contract": return 30;
            case "farmer": case "worker": case "resident": case "shopkeeper": case "mechanic": case "professional": return 8;
            case "child": return 0;
            default: return 14;
        }
    }

    private static boolean eligible(MilitaryEconomy.Account account, Entity provider, Definition definition, long now, UUID excluded) {
        String faction = faction(provider);
        String role = role(provider);
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        Occupation site = provider instanceof EntityMilitaryTrader ? ((EntityMilitaryTrader)provider).post()
                : provider instanceof EntityCivilian ? ((EntityCivilian)provider).home() : null;
        boolean civilian = provider instanceof EntityCivilian;
        List<String> roles = Arrays.asList(definition.roles);
        if (civilian && definition.type != Type.DELIVER && definition.type != Type.VISIT) return false;
        boolean localErrand = civilian && (roles.contains("general") || roles.contains("resources"));
        if (profile == null || profile.quests.length > 0 && !Arrays.asList(profile.quests).contains(definition.id)
                || site != null && site.quests.length > 0 && !Arrays.asList(site.quests).contains(definition.id)
                || definition.factions.length > 0 && !Arrays.asList(definition.factions).contains(faction)
                || !roles.isEmpty() && !roles.contains(role) && !localErrand
                || MilitaryRelations.reputation(account.owner, faction) < definition.reputation
                || definition.allegiance && !faction.equals(MilitaryRelations.serviceFaction(account.owner))) return false;
        String key = faction + ":" + definition.id;
        if (account.questCooldowns.getOrDefault(key, 0L) > now || !definition.repeatable && account.finishedQuests.containsKey(key)) return false;
        if (QuestOperations.hasContract((EntityPlayerMP)provider.worldObj.func_152378_a(account.owner), key, excluded)) return false;
        return true;
    }

    private static Contract offer(EntityPlayer player, Entity provider, Definition definition, List<Occupation> nearby) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        String faction = faction(provider);
        Contract quest = new Contract(UUID.randomUUID(), definition.id, definition.type, faction);

        quest.provider = providerName(provider);
        quest.issuer = issuer(provider);
        quest.offerIssuer = offerIssuer(provider);
        QuestOperations.identify(provider, quest);
        quest.retention = definition.retention;
        quest.amount = definition.amount;
        quest.reward = definition.currency;
        quest.reputation = definition.rewardReputation;
        quest.rewardItems = definition.rewards;
        quest.cooldown = definition.cooldown;
        quest.duration = definition.duration;
        quest.dimension = player.dimension;
        if (definition.type == Type.DELIVER || definition.type == Type.RECOVER) {
            quest.item = definition.item;
            return UnitPresets.Preset.item(quest.item) != null ? quest : null;
        }
        List<String> enemies = questEnemies(account.owner, faction);
        if (definition.type == Type.HOSTILES) return enemies.isEmpty() ? null : quest;
        if (definition.type == Type.FACTION || definition.type == Type.UNIT) {
            for (String enemy : enemies) {
                if (!definition.target.isEmpty() && !definition.target.equals(enemy)) continue;
                for (UnitPresets.Preset preset : UnitPresets.pool(enemy, true)) {
                    if (definition.type == Type.UNIT && !definition.classification.equals(preset.classification)) continue;
                    quest.targetFaction = enemy;
                    quest.classification = definition.type == Type.UNIT ? definition.classification : "";
                    return quest;
                }
            }
            return null;
        }
        for (Occupation post : nearby) {
            if (post.id.equals(account.lastVisited) || post.contains(provider.posX, provider.posZ)) continue;
            if (!definition.site.isEmpty() && !definition.site.equals(post.type)) continue;
            boolean canContest = MilitaryRelations.hostileToPlayer(account.owner, post.faction());
            boolean fit;
            switch (definition.type) {
                case CLEAR: fit = MilitaryConfig.factionCapture && canContest && post.classification() != Occupation.Classification.SETTLEMENT && hostileSite(faction, post); break;
                case CAPTURE: fit = post.classification() == Occupation.Classification.SETTLEMENT && hostileSite(faction, post)
                        && canContest && faction.equals(MilitaryRelations.serviceFaction(account.owner)) && MilitaryConfig.factionCapture
                        && MilitaryRelations.definition(faction).settlementCapture; break;
                case LIBERATE: fit = MilitaryConfig.factionCapture && canContest
                        && post.classification() == Occupation.Classification.SETTLEMENT
                        && faction.equals(TerritoryCapture.claimFaction(account.owner))
                        && faction.equals(post.civilization()) && hostileSite(faction, post); break;
                case DISCOVER: fit = !account.discovered.containsKey(post.id); break;
                case VISIT: fit = post.occupied() && post.classification() == Occupation.Classification.SETTLEMENT
                        && MilitaryRelations.available(post.faction()) && !MilitaryRelations.atWar(faction, post.faction()); break;
                default: fit = false;
            }
            if (fit && !QuestOperations.hasTarget(player, post.id, definition.type)) {
                quest.site = post.id;
                quest.targetType = post.type;
                quest.targetFaction = post.faction();
                quest.x = post.flagPos[0]; quest.y = post.flagPos[1]; quest.z = post.flagPos[2];
                quest.amount = 1;
                return quest;
            }
        }
        return null;
    }

    static String providerName(Entity provider) {
        if (provider instanceof net.minecraft.entity.EntityLiving) {
            net.minecraft.entity.EntityLiving person = (net.minecraft.entity.EntityLiving)provider;
            if (person.hasCustomNameTag()) return person.getCustomNameTag();
        }
        int voice = provider.getUniqueID().hashCode();
        String[] given = provider instanceof EntityCivilian ? ((((EntityCivilian)provider).category() & 1) == 0 ? MEN : WOMEN) : GIVEN;
        if (provider instanceof EntityMilitaryUnit && !MilitaryRelations.CINDER.equals(faction(provider))) {
            given = ((EntityMilitaryUnit)provider).femaleAppearance() ? WOMEN : MEN;
        }
        String id = faction(provider);
        MilitaryRelations.Faction culture = MilitaryRelations.definition(id);
        String[] family = FAMILY;
        if (culture != null) {
            if (given == MEN && culture.men.length > 0) given = culture.men;
            if (given == WOMEN && culture.women.length > 0) given = culture.women;
            if (culture.families.length > 0) family = culture.families;
        }
        String first = given[Math.floorMod(voice, given.length)];
        String last = family[Math.floorMod(voice >>> 8, family.length)];
        return "insurgency".equals(id) || "orkhon".equals(id) ? last + " " + first : first + " " + last;
    }

    static List<String> questEnemies(UUID player, String faction) {
        List<String> enemies = new ArrayList<>();
        for (String other : MilitaryRelations.factions()) {
            if (MilitaryRelations.available(other) && MilitaryRelations.atWar(faction, other)
                    && MilitaryRelations.hostileToPlayer(player, other)) enemies.add(other);
        }
        return enemies;
    }

    static boolean hostileSite(String faction, Occupation site) {
        return MilitaryConfig.occupation && site.occupied() && site.capturable() && MilitaryRelations.available(site.faction())
                && MilitaryRelations.atWar(faction, site.faction());
    }

    static ItemStack rewardStack(String entry) {
        if (entry == null) return null;
        int split = entry.lastIndexOf('*');
        ItemStack stack = UnitPresets.Preset.item(split < 0 ? entry : entry.substring(0, split));
        if (stack == null) return null;
        try {
            stack.stackSize = split < 0 ? 1 : Integer.parseInt(entry.substring(split + 1));
            return stack.stackSize >= 1 && stack.stackSize <= 256 ? stack : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    static void combat(UUID player, EntityLivingBase victim, String defeated) {
        if (victim instanceof EntityMilitaryTrader || MilitaryRelations.owner(victim) != null
                || !MilitaryRelations.available(defeated)) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        if (MilitaryRelations.hostileToPlayer(player, defeated)) {
            increment(account.defeated, defeated);
            economy.changed(account);
        }
        EntityPlayer participant = victim.worldObj.func_152378_a(player);
        if (participant instanceof EntityPlayerMP) QuestOperations.combat((EntityPlayerMP)participant, victim, defeated);
    }

    static void control(World world, Occupation post, UUID player, String former) {
        if (player == null) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        if (!former.isEmpty()) {
            increment(account.captured, former);
            if (post.classification() != Occupation.Classification.SETTLEMENT) increment(account.neutralized, former);
            economy.changed(account);
        }
        EntityPlayer participant = world.func_152378_a(player);
        if (participant instanceof EntityPlayerMP) QuestOperations.control((EntityPlayerMP)participant, post, former);
    }

    static void visit(EntityPlayerMP player) {
        if ((player.ticksExisted + player.getEntityId()) % 20 != 0) return;
        QuestOperations.tick(player);
        MilitaryEconomy economy = MilitaryEconomy.get();
        Occupation post = WorldSavedData_Flag.get(player.worldObj).atTerritory(player.posX, player.posZ);
        if (post == null || player.getDistanceSq(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5)
                > settings.discoveryRadius * settings.discoveryRadius) {
            MilitaryEconomy.Account existing = economy.findAccount(player.getUniqueID());
            if (existing != null) existing.lastVisited = null;
            return;
        }
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        QuestOperations.visit(player, post);
        if (post.id.equals(account.lastVisited)) return;
        account.lastVisited = post.id;
        if (account.discovered.size() < 2048 && !account.discovered.containsKey(post.id)) {
            account.discovered.put(post.id, post.faction());
            CampaignProgress.discovery(player, post);
            economy.changed(account);
        }
    }

    static boolean notifications() { return settings.notifications; }
    static boolean training() { return settings.tutorials; }
    static boolean markers() { return settings.markers; }
    static int recoveryTicks() { return settings.providerRecoveryTicks; }
    static int discoveryRadius() { return settings.discoveryRadius; }

    static void stats(NBTTagCompound row, MilitaryEconomy.Account account, String faction) {
        int completed = 0, discovered = 0;
        for (Map.Entry<String, Integer> entry : account.finishedQuests.entrySet()) {
            if (entry.getKey().startsWith(faction + ":")) completed = (int)Math.min(Integer.MAX_VALUE, (long)completed + entry.getValue());
        }
        for (String owner : account.discovered.values()) if (faction.equals(owner)) discovered++;
        row.setInteger("CompletedQuests", completed);
        row.setInteger("Defeated", account.defeated.getOrDefault(faction, 0));
        row.setInteger("Captured", account.captured.getOrDefault(faction, 0));
        row.setInteger("Neutralized", account.neutralized.getOrDefault(faction, 0));
        row.setInteger("Discovered", discovered);
    }

    static void increment(Map<String, Integer> counts, String key) {
        if (counts.containsKey(key) || counts.size() < 512) {
            counts.merge(key, 1, (old, one) -> old == Integer.MAX_VALUE ? old : old + one);
        }
    }

    static void save(MilitaryEconomy.Account account, NBTTagCompound tag) {
        if (account.legacyContracts.tagCount() > 0) tag.setTag("Contracts", account.legacyContracts);
        NBTTagList payments = new NBTTagList();
        for (UUID id : account.questPayments) payments.appendTag(new net.minecraft.nbt.NBTTagString(id.toString()));
        tag.setTag("QuestPayments", payments);
        NBTTagCompound cooldowns = new NBTTagCompound(), sites = new NBTTagCompound();
        for (Map.Entry<String, Long> value : account.questCooldowns.entrySet()) cooldowns.setLong(value.getKey(), value.getValue());
        for (Map.Entry<UUID, String> value : account.discovered.entrySet()) sites.setString(value.getKey().toString(), value.getValue());
        tag.setTag("QuestCooldowns", cooldowns);
        NBTTagCompound givers = new NBTTagCompound();
        for (Map.Entry<UUID, Long> value : account.giverOfferCooldowns.entrySet())
            givers.setLong(value.getKey().toString(), value.getValue());
        tag.setTag("GiverOfferCooldowns", givers);
        tag.setTag("DiscoveredSites", sites);
        writeCounts(tag, "FinishedContracts", account.finishedQuests);
        writeCounts(tag, "DefeatedPersonnel", account.defeated);
        writeCounts(tag, "CapturedSites", account.captured);
        writeCounts(tag, "NeutralizedSites", account.neutralized);
    }

    static void load(MilitaryEconomy.Account account, NBTTagCompound tag) {
        account.legacyContracts = tag.getTagList("Contracts", 10);
        NBTTagList payments = tag.getTagList("QuestPayments", 8);
        for (int i = 0; i < payments.tagCount(); i++) {
            UUID id = MilitaryEconomy.parseUuid(payments.getStringTagAt(i));
            if (id != null) account.questPayments.add(id);
        }
        NBTTagCompound cooldowns = tag.getCompoundTag("QuestCooldowns"), sites = tag.getCompoundTag("DiscoveredSites");
        for (Object key : cooldowns.func_150296_c()) {
            String id = (String)key;
            if (id.length() <= 97 && account.questCooldowns.size() < 512) account.questCooldowns.put(id, cooldowns.getLong(id));
        }
        NBTTagCompound givers = tag.getCompoundTag("GiverOfferCooldowns");
        for (Object key : givers.func_150296_c()) {
            UUID giver = MilitaryEconomy.parseUuid((String)key);
            if (giver != null) account.giverOfferCooldowns.put(giver, givers.getLong((String)key));
        }
        for (Object key : sites.func_150296_c()) {
            String id = (String)key;
            UUID site = MilitaryEconomy.parseUuid(id);
            String faction = sites.getString(id);
            if (site != null && account.discovered.size() < 2048 && (faction.isEmpty() || MilitaryRelations.validId(faction))) {
                account.discovered.put(site, faction);
            }
        }
        readCounts(tag, "FinishedContracts", account.finishedQuests);
        readCounts(tag, "DefeatedPersonnel", account.defeated);
        readCounts(tag, "CapturedSites", account.captured);
        readCounts(tag, "NeutralizedSites", account.neutralized);
    }

    private static void writeCounts(NBTTagCompound tag, String name, Map<String, Integer> counts) {
        NBTTagCompound section = new NBTTagCompound();
        for (Map.Entry<String, Integer> value : counts.entrySet()) section.setInteger(value.getKey(), value.getValue());
        tag.setTag(name, section);
    }

    private static void readCounts(NBTTagCompound tag, String name, Map<String, Integer> counts) {
        NBTTagCompound section = tag.getCompoundTag(name);
        for (Object key : section.func_150296_c()) {
            String id = (String)key;
            int count = section.getInteger(id);
            if (id.length() <= 97 && count > 0 && counts.size() < 512) counts.put(id, count);
        }
    }

    static final class Contract {
        final UUID id;
        final Type type;
        final String definition, faction;
        UUID site, issuer, offerIssuer;
        String provider = "", targetFaction = "", classification = "", targetType = "", item = "";
        String[] rewardItems = {};
        boolean providerRole;
        int amount, progress, reputation, cooldown, duration, dimension, x, y, z;
        long expires, reward, reassignAt;

        Contract(UUID id, String definition, Type type, String faction) {
            this.id = id;
            this.definition = definition;
            this.type = type;
            this.faction = faction;
        }

        UUID giverSite, entity;
        String giverRole = "", station = "", retention = "";
        int giverDimension, gx, gy, gz;
        boolean giverLocated;

        String key() { return faction + ":" + definition; }
        boolean delivery() { return type == Type.DELIVER || type == Type.RECOVER; }

        static Contract read(NBTTagCompound tag) {
            UUID id = MilitaryEconomy.parseUuid(tag.getString("Id"));
            String definition = tag.getString("Definition"), faction = tag.getString("Faction");
            if (id == null || !MilitaryRelations.validId(definition) || !MilitaryRelations.validId(faction)) return null;
            Type type;
            try { type = Type.valueOf(tag.getString("Type")); }
            catch (IllegalArgumentException invalid) { return null; }
            Contract quest = new Contract(id, definition, type, faction);
            quest.provider = tag.getString("Provider");
            quest.providerRole = tag.getBoolean("ProviderRole");
            quest.issuer = MilitaryEconomy.parseUuid(tag.getString("Issuer"));
            quest.reassignAt = Math.max(0, tag.getLong("ReassignAt"));
            quest.targetFaction = tag.getString("TargetFaction");
            quest.targetType = tag.getString("TargetType");
            quest.classification = tag.getString("Classification");
            quest.item = tag.getString("Item");
            String rewards = tag.getString("RewardDefinitions");
            quest.rewardItems = rewards.isEmpty() ? new String[0] : rewards.split(",", 9);
            if (quest.rewardItems.length > 8) return null;
            quest.amount = MathHelper.clamp_int(tag.getInteger("Amount"), 1, 256);
            quest.progress = MathHelper.clamp_int(tag.getInteger("Progress"), 0, quest.amount);
            quest.reputation = MathHelper.clamp_int(tag.getInteger("ReputationReward"), 0, 10000);
            quest.cooldown = MathHelper.clamp_int(tag.getInteger("Cooldown"), 0, 720000);
            quest.expires = Math.max(0, tag.getLong("Expires"));
            quest.reward = Math.max(0, Math.min(1000000, tag.getLong("Reward")));
            quest.site = MilitaryEconomy.parseUuid(tag.getString("Site"));
            if (quest.site != null) {
                int[] pos = tag.getIntArray("Location");
                if (pos.length != 3) return null;
                quest.x = pos[0]; quest.y = pos[1]; quest.z = pos[2];
                quest.dimension = tag.getInteger("Dimension");
            }
            return quest;
        }
    }

    private static final class Settings {
        boolean enabled = true, notifications = true, tutorials = true, markers = true;

        int maxActive = 4, discoveryRadius = 28, searchRadius = 384, offerRefreshDays = 3, providerRecoveryTicks = 1200;
        int giverOfferCooldownTicks = 24000;
        Integer providerPercent;
        Map<String, Integer> roleProviderPercent = new LinkedHashMap<>();
        Definition[] definitions = {};
    }

    private static final class Definition {
        String id, item = "", classification = "", target = "", site = "";
        String[] factions = {}, roles = {}, rewards = {};
        Type type;
        String retention = "";
        int weight = 1, amount = 1, reputation, rewardReputation = 5, cooldown = 6000, duration;
        long currency = 15;
        boolean allegiance, repeatable = true;

        boolean valid() {
            if (!MilitaryRelations.validId(id) || type == null || item == null || classification == null
                    || target == null || site == null || factions == null || roles == null || rewards == null || rewards.length > 8
                    || weight < 1 || weight > 1000 || amount < 1 || amount > 256 || reputation != MilitaryRelations.clamp(reputation)
                    || rewardReputation < 0 || rewardReputation > 10000 || currency < 0 || currency > 1000000
                    || cooldown < 0 || cooldown > 720000 || duration < 0 || duration > 720000) return false;
            if ((type == Type.DELIVER || type == Type.RECOVER) && UnitPresets.Preset.item(item) == null) return false;
            if (type == Type.UNIT && classification.isEmpty()) return false;
            for (String entry : rewards) if (rewardStack(entry) == null) return false;
            return true;
        }
    }
}
