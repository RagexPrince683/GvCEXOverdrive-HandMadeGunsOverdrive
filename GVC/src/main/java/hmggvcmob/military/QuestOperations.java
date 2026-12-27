package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import com.glowingfederal.uqe.api.QuestDefinition.*;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import java.util.*;
import java.util.stream.Collectors;

final class QuestOperations {
    static final String PROVIDER = "gvco:operations";
    private static final String EVENT = "gvco:objective", ACCEPT = "gvco:accept_contract", PAYMENT = "gvco:contract_payment";
    private static final String RETURN = "report";

    private QuestOperations() {}

    static void register() {
        Uqe.register(api -> {
            JournalAPI.Provider provider = new JournalAPI.Provider(PROVIDER, "Military Operations");
            provider.nameKey = provider.theme.header = "gvc.operations.title";
            provider.dialogueOffers = true;
            provider.icon = new Presentation.Icon(Presentation.Icon.Type.ITEM, "minecraft:filled_map");
            provider.theme.background = 0xD0121918;
            provider.theme.panel = 0xC3232B29;
            provider.theme.text = 0xF4F1E3;
            provider.theme.muted = 0xBBC3AE;
            provider.theme.accent = 0xC6D2AF;
            JournalAPI.Skin operationsSkin = new JournalAPI.Skin();
            operationsSkin.border = 0x856C8074;
            operationsSkin.spacing = 5;
            provider.themes.put("operations", operationsSkin);
            provider.presentation.theme = "operations";
            provider.theme.success = 0x9DD2AA;
            provider.presentation.layout = "uqe:rpg";
            JournalAPI.Page page = new JournalAPI.Page("gvc.operations.title");
            provider.pages.put("journal", page);
            JournalAPI.Subpage operations = new JournalAPI.Subpage("gvc.operations.tab.operations", "uqe:rpg");
            operations.tutorials = false;
            page.subtabs.put("operations", operations);
            JournalAPI.Subpage training = new JournalAPI.Subpage("gvc.operations.tab.training", "uqe:rpg");
            training.tutorials = true;
            training.action = "gvco:introduction";
            training.actionLabel = "gvc.training.introduction";
            page.subtabs.put("training", training);
            JournalAPI.Subpage achievements = new JournalAPI.Subpage("gvc.operations.tab.achievements", "uqe:graph");
            achievements.presentation.theme = "field_board";
            achievements.progression = "gvco:achievements";
            page.subtabs.put("achievements", achievements);
            provider.presentation.questRenderer = "gvco:mission_row";
            provider.presentation.navigationRenderer = "gvco:navigation";
            String[] categories = {"campaign", "contracts", "recon", "logistics", "combat", "diplomacy", "training"};
            String[] items = {"filled_map", "writable_book", "compass", "chest", "iron_sword", "paper", "book"};
            for (int i = 0; i < categories.length; i++) {
                String key = category(categories[i]);
                provider.categories.put(key, key);
                Presentation presentation = new Presentation();
                presentation.icon = new Presentation.Icon(Presentation.Icon.Type.ITEM, "minecraft:" + items[i]);
                provider.categoryPresentation.put(key, presentation);
            }
            JournalAPI.Skin graph = new JournalAPI.Skin();
            graph.background = 0xE2132027;
            graph.panel = 0xF1223031;
            graph.accent = 0xBCCD95;
            graph.border = 0x90636E5B;
            provider.themes.put("field_board", graph);
            api.journal().register(provider);
            api.journal().registerProgression("gvco:achievements", MilitaryProgression::nodes);
            api.registerCondition(ACCEPT, MilitaryQuests::acceptance);
            api.registerTrigger(EVENT, QuestOperations::match);
            api.registerReward(PAYMENT, new QuestPayments());
            api.listen(event -> lifecycle(api, event));
        });
    }

    static String category(String id) { return "gvc.operations.category." + id; }

    static QuestAPI api(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) return null;
        QuestAPI api = Uqe.server().orElse(null);
        return api != null && api.isConnected(Uqe.player((EntityPlayerMP)player)) ? api : null;
    }

    private static List<QuestView> contracts(QuestAPI api, QuestAPI.Player player) {
        return api.journal(player).stream().filter(view -> view.definition.startsWith("gvco:contract/")).collect(Collectors.toList());
    }

    private static boolean active(QuestView quest) {
        return quest.state == QuestView.State.ACTIVE || quest.state == QuestView.State.SUSPENDED;
    }

    private static Map<String, String> data(QuestAPI api, QuestAPI.Player player, QuestView view) {
        return api.contextFor(player, view.id).map(QuestAPI.Context::data).orElse(Collections.emptyMap());
    }

    static int activeCount(EntityPlayer player) {
        QuestAPI api = api(player);
        return api == null ? Integer.MAX_VALUE : (int)contracts(api, Uqe.player((EntityPlayerMP)player))
                .stream().filter(QuestOperations::active).count();
    }

    static boolean hasIssuer(EntityPlayer player, UUID id) {
        return hasField(player, "issuer", id.toString(), null);
    }

    static boolean hasContract(EntityPlayer player, String key, UUID excluded) {
        return hasField(player, "contract", key, excluded);
    }

    static boolean hasTarget(EntityPlayer player, UUID site, MilitaryQuests.Type type) {
        return hasField(player, "targetKey", type.name() + "/" + site, null);
    }

    private static boolean hasField(EntityPlayer player, String key, String value, UUID excluded) {
        QuestAPI api = api(player);
        if (api == null) return false;
        QuestAPI.Player owner = Uqe.player((EntityPlayerMP)player);
        return contracts(api, owner).stream().anyMatch(view -> active(view) && !view.id.equals(excluded)
                && value.equals(data(api, owner, view).get(key)));
    }

    static void identify(Entity entity, MilitaryQuests.Contract draft) { QuestGivers.identify(entity, draft); }

    static void offer(EntityPlayerMP player, MilitaryQuests.Contract draft) {
        QuestAPI api = api(player);
        if (api == null) return;
        QuestAPI.Player owner = Uqe.player(player);
        Map<String, String> context = context(draft, false);
        for (QuestView view : contracts(api, owner)) {
            if (view.state != QuestView.State.AVAILABLE) continue;
            Map<String, String> old = data(api, owner, view);
            if (context.get("contract").equals(old.get("contract")) && context.get("issuer").equals(old.get("issuer"))
                    && context.get("site").equals(old.get("site")) && failure(player, old, false) == null) return;
            if (context.get("issuer").equals(old.get("issuer")) || failure(player, old, false) != null)
                api.fail(owner, view.id, null);
        }
        api.assign(owner, template(draft, context, false), context, Assignment.OFFER);
    }

    private static Map<String, String> context(MilitaryQuests.Contract draft, boolean legacy) {
        Map<String, String> data = new LinkedHashMap<>();
        put(data, "definition", draft.definition, "contract", draft.key(), "type", draft.type.name(),
                "faction", draft.faction, "factionName", MilitaryRelations.displayName(draft.faction),
                "factionColor", Integer.toString(MilitaryRelations.color(draft.faction)),
                "insignia", MilitaryRelations.insignia(draft.faction), "legacy", Boolean.toString(legacy),
                "site", id(draft.site), "targetKey", draft.type.name() + "/" + id(draft.site),
                "dimension", Integer.toString(draft.dimension), "x", Integer.toString(draft.x),
                "y", Integer.toString(draft.y), "z", Integer.toString(draft.z),
                "targetFaction", draft.targetFaction, "classification", draft.classification, "item", draft.item,
                "amount", Integer.toString(draft.amount), "duration", Integer.toString(draft.duration),
                "expires", Long.toString(draft.expires), "replaceAfter", Long.toString(draft.reassignAt),
                "cooldown", Integer.toString(draft.cooldown), "currency", Long.toString(draft.reward),
                "reputation", Integer.toString(draft.reputation), "items", String.join(",", draft.rewardItems),
                "originalIssuer", id(draft.issuer), "originalGiver", draft.provider, "offerIssuer", id(draft.offerIssuer));
        data.putAll(QuestGivers.fields(draft));
        Occupation target = site(data);
        data.put("destination", target != null ? target.displayName() : draft.targetType);
        ItemStack requested = draft.item.isEmpty() ? null : UnitPresets.Preset.item(draft.item);
        data.put("itemName", requested == null ? draft.item : requested.getDisplayName());
        return data;
    }

    private static QuestDefinition template(MilitaryQuests.Contract draft, Map<String, String> data, boolean legacy) {
        String group, title;
        switch (draft.type) {
            case DELIVER: group = "logistics"; title = "Supply delivery"; break;
            case RECOVER: group = "logistics"; title = "Equipment recovery"; break;
            case DISCOVER: group = "recon"; title = "Reconnaissance"; break;
            case VISIT: group = "diplomacy"; title = "Liaison visit"; break;
            case CLEAR: group = "combat"; title = "Clear the installation"; break;
            case CAPTURE: group = "campaign"; title = "Capture the settlement"; break;
            case LIBERATE: group = "combat"; title = "Liberation operation"; break;
            case FACTION: group = "combat"; title = "Engage hostile forces"; break;
            case UNIT: group = "combat"; title = "Intercept specialists"; break;
            default: group = "contracts"; title = "Patrol assignment"; break;
        }
        QuestDefinition quest = new QuestDefinition("gvco:contract/" + draft.definition,
                title + (draft.site == null ? "" : " — ${destination}"));
        quest.repeatable = true;
        quest.provider = PROVIDER;
        quest.category = category(group);
        quest.giver = "${giver}";
        quest.description = "${factionName}" + (draft.site == null ? "" : " · ${destination}");
        if (!draft.giverRole.isEmpty()) quest.description += "\n${giverRoleName}${giverPost}";
        MilitaryRelations.Faction sponsor = MilitaryRelations.definition(draft.faction);
        if (!legacy && sponsor != null && !sponsor.description.isEmpty()) quest.description += "\n" + sponsor.description;
        quest.introduction = "gvc.operations.brief." + draft.type.name().toLowerCase(Locale.ROOT);
        quest.acceptanceCondition = legacy ? null : ACCEPT;
        quest.dialogueOnly = !legacy;
        quest.giverEntity = "${entity}";
        quest.giverIcon = new Presentation.Icon(Presentation.Icon.Type.ITEM, "minecraft:name_tag");
        quest.hideMarkersByDefault = !MilitaryQuests.markers();
        quest.publicContext.addAll(Arrays.asList("factionName", "factionColor", "insignia", "giverRole", "giverSettlement", "originalGiver"));
        quest.retention = retention(draft);
        Objective work;
        if (draft.delivery()) {
            work = objective("work", "Acquire ${amount} × ${itemName}.", "inventory", null);
            work.quantity = draft.amount;
            work.parameters.put("item", "${item}");
            work.presentation.icon = itemIcon(UnitPresets.Preset.item(data.get("item")));
        } else if (draft.type.needsSite()) {
            if (!legacy) quest.objectives.add(atTarget("arrival", "Reach ${destination}.", "visit", null, data));
            String after = legacy ? null : "arrival";
            if (draft.type == MilitaryQuests.Type.DISCOVER) {
                work = atTarget("work", legacy ? "Locate ${destination}." : "Survey the area around ${destination}.",
                        legacy ? "visit" : "survey", after, data);
            } else if (draft.type == MilitaryQuests.Type.VISIT) {
                work = atTarget("work", legacy ? "Visit ${destination}." : "Speak with a local representative at ${destination}.",
                        legacy ? "visit" : "liaison", after, data);
            } else {
                work = atTarget("work", title + " at ${destination}.", "control", after, data);
                work.recordEarly = true;
            }
        } else {
            String target = draft.type == MilitaryQuests.Type.HOSTILES ? "hostile personnel"
                    : MilitaryRelations.displayName(draft.targetFaction)
                    + (draft.type == MilitaryQuests.Type.UNIT ? " · " + draft.classification : " personnel");
            work = objective("work", "Defeat ${amount} " + target + ".", "combat", null);
            work.quantity = draft.amount;
        }
        quest.objectives.add(work);
        if (confirm(data)) quest.objectives.add(atTarget("confirm", "Confirm territorial control at ${destination}.", "confirm", "work", data));
        quest.objectives.add(returnObjective(data));
        Reward reward = new Reward(PAYMENT, "${currency} currency · +${reputation} reputation");
        quest.rewards.add(reward);
        reward.icon = itemIcon(new ItemStack(MilitarySupplies.coinItem(0)));
        for (String entry : draft.rewardItems) {
            ItemStack stack = MilitaryQuests.rewardStack(entry);
            if (stack != null) reward.items.add(new RewardPreview(stack.stackSize + " × "
                    + stack.getDisplayName(), itemIcon(stack)));
        }
        return quest;
    }

    private static Presentation.Icon itemIcon(ItemStack stack) {
        if (stack == null) return null;
        Presentation.Icon icon = new Presentation.Icon(Presentation.Icon.Type.ITEM,
                String.valueOf(net.minecraft.item.Item.itemRegistry.getNameForObject(stack.getItem())));
        icon.metadata = stack.getItemDamage();
        return icon;
    }

    private static Retention retention(MilitaryQuests.Contract draft) {
        if (draft.retention != null && !draft.retention.isEmpty()) {
            try { return Retention.valueOf(draft.retention.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException ignored) { }
        }
        switch (draft.type) {
            case CAPTURE: case CLEAR: case LIBERATE: return Retention.FULL;
            case DISCOVER: case VISIT: return Retention.TEMPORARY;
            default: return Retention.STATISTICS;
        }
    }


    static Objective objective(String id, String label, String event, String after) {
        Objective result = new Objective(id, label, EVENT);
        result.parameters.put("event", event);
        if (after != null) {
            result.after.add(after);
            result.hidden = true;
        }
        return result;
    }

    private static boolean confirm(Map<String, String> data) {
        return "LIBERATE".equals(data.get("type")) && !Boolean.parseBoolean(data.get("legacy"));
    }

    private static Objective returnObjective(Map<String, String> data) {
        String text = "true".equals(data.get("known")) ? "Report to ${giver}." : "Report to a representative of ${factionName}.";
        if (!data.getOrDefault("item", "").isEmpty()) text = "Deliver ${amount} × ${itemName} to ${giver}.";
        Objective step = objective(RETURN, text, "report", confirm(data) ? "confirm" : "work");
        Marker marker = new Marker("gvco:return", data.get("giver"), number(data, "giverDimension"),
                number(data, "gx"), number(data, "gy"), number(data, "gz"));
        marker.kind = Marker.Kind.QUEST_GIVER;
        marker.color = number(data, "factionColor");
        marker.entity = uuid(data, "entity");
        marker.renderer = data.getOrDefault("item", "").isEmpty() ? "gvco:giver" : "gvco:supply";
        marker.hasPosition = Boolean.parseBoolean(data.get("known"));
        marker.description = data.getOrDefault("giverSettlement", "");
        if (marker.hasPosition || marker.entity != null) step.marker = marker;
        return step;
    }

    private static Objective atTarget(String id, String text, String event, String after, Map<String, String> data) {
        Objective objective = objective(id, text, event, after);
        objective.parameters.put("site", "${site}");
        objective.parameters.put("dimension", "${dimension}");
        Marker marker = new Marker("gvco:destination", data.get("destination"), number(data, "dimension"),
                number(data, "x"), number(data, "y"), number(data, "z"));
        boolean search = "DISCOVER".equals(data.get("type"));
        marker.kind = search ? Marker.Kind.AREA : Marker.Kind.OBJECTIVE;
        marker.renderer = search ? "gvco:recon" : "gvco:operations";
        marker.radius = search ? MilitaryQuests.discoveryRadius() : 0;
        marker.color = number(data, "factionColor");
        objective.marker = marker;
        return objective;
    }

    private static int match(QuestAPI.Context quest, Map<String, String> expected, QuestAPI.Signal signal) {
        String event = expected.get("event");
        String supplied = signal.data.get("event");
        boolean legacyCapture = "capture_training".equals(event) && "capture_training_legacy".equals(supplied)
                && "gvco:training/warfare".equals(quest.definition());
        boolean legacyVisit = "training_visit".equals(event) && "training_visit_legacy".equals(supplied)
                && "gvco:training/field".equals(quest.definition());
        if ("training_visit".equals(supplied) && "gvco:training/field".equals(quest.definition())) return 0;
        if (!Objects.equals(event, supplied) && !legacyCapture && !legacyVisit) return 0;
        for (String key : Arrays.asList("site", "dimension")) {
            if (expected.containsKey(key) && !Objects.equals(expected.get(key), signal.data.get(key))) return 0;
        }
        if (signal.data.containsKey("assignment") && !quest.instance().toString().equals(signal.data.get("assignment"))) return 0;
        Map<String, String> data = quest.data();
        if (quest.definition().startsWith("gvco:contract/")) {
            if (!MilitaryQuests.providersEnabled() || !Boolean.parseBoolean(data.get("accepted"))) return 0;
            long expires = longNumber(data, "expires");
            if (expires > 0 && MilitaryEconomy.now() >= expires) return 0;
        }
        if ("inventory".equals(event)) {
            EntityPlayerMP player = quest.player().nativePlayer(EntityPlayerMP.class).orElse(null);
            ItemStack item = UnitPresets.Preset.item(expected.get("item"));
            return player != null && item != null && new MilitaryInventory(player.inventory).take(item, number(data, "amount"))
                    ? number(data, "amount") : 0;
        }
        if ("combat".equals(event)) {
            String defeated = signal.data.get("faction"), target = data.get("targetFaction");
            if (!MilitaryRelations.atWar(data.get("faction"), defeated)
                    || !MilitaryRelations.hostileToPlayer(quest.player().id(), defeated)
                    || !target.isEmpty() && !target.equals(defeated)
                    || !data.get("classification").isEmpty() && !data.get("classification").equals(signal.data.get("class"))) return 0;
        }
        if ("control".equals(event) && (!Objects.equals(data.get("targetFaction"), signal.data.get("former"))
                || "CAPTURE".equals(data.get("type")) && !Objects.equals(data.get("faction"), signal.data.get("faction"))
                || "LIBERATE".equals(data.get("type")) && (!Objects.equals(data.get("faction"), signal.data.get("civilization"))
                || !Boolean.parseBoolean(data.get("legacy")) && !Objects.equals(data.get("faction"), signal.data.get("faction"))))) return 0;
        return signal.amount;
    }

    static void signal(EntityPlayerMP player, String event) {
        signal(player, event, Collections.emptyMap());
    }

    private static void signal(EntityPlayerMP player, String event, Map<String, String> fields) {
        QuestAPI api = api(player);
        if (api == null) return;
        Map<String, String> data = new LinkedHashMap<>(fields);
        data.put("event", event);
        api.postEvent(Uqe.player(player), EVENT, new QuestAPI.Signal(data, 1, null));
    }

    static void combat(EntityPlayerMP player, EntityLivingBase victim, String faction) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("faction", faction);
        if (victim instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)victim).preset() != null)
            data.put("class", ((EntityMilitaryUnit)victim).preset().classification);
        signal(player, "combat", data);
    }

    static void control(EntityPlayerMP player, Occupation site, String former) {
        Map<String, String> data = at(player, site);
        put(data, "former", former, "faction", site.faction(), "civilization", site.civilization());
        signal(player, "control", data);
        QuestTraining.control(player, site);
        if (SiteSignificance.of(site) != SiteSignificance.BASE) signal(player, "capture_training_legacy", data);
    }

    private static Map<String, String> at(EntityPlayerMP player, Occupation site) {
        Map<String, String> data = new LinkedHashMap<>();
        put(data, "site", site.id.toString(), "dimension", Integer.toString(player.dimension));
        return data;
    }

    static void visit(EntityPlayerMP player, Occupation site) {
        Map<String, String> data = at(player, site);
        signal(player, "survey", data);
        signal(player, "visit", data);
        QuestTraining.visit(player, site);
        signal(player, "training_visit_legacy", data);
    }

    static Entity nearProvider(EntityPlayer player, String issuer) {
        for (Object candidate : player.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, player.boundingBox.expand(8, 8, 8))) {
            Entity entity = (Entity)candidate;
            if (id(MilitaryQuests.issuer(entity)).equals(issuer) && MilitaryQuests.permits(player, entity)) return entity;
        }
        return null;
    }

    static boolean reportActive(QuestView view) {
        return view.state == QuestView.State.ACTIVE && view.objectives.stream()
                .anyMatch(step -> RETURN.equals(step.id) && "ACTIVE".equals(step.state));
    }

    static boolean ready(EntityPlayerMP player, Entity npc) {
        QuestAPI api = api(player);
        if (api == null) return false;
        QuestAPI.Player owner = Uqe.player(player);
        return contracts(api, owner).stream().anyMatch(view -> reportActive(view)
                && id(MilitaryQuests.issuer(npc)).equals(data(api, owner, view).get("issuer")));
    }

    static void contact(EntityPlayerMP player, Entity npc) {
        QuestTraining.npc(player, npc);
        Occupation site = WorldSavedData_Flag.get(player.worldObj).atTerritory(npc.posX, npc.posZ);
        if (site != null && MilitaryQuests.faction(npc).equals(site.faction())) signal(player, "liaison", at(player, site));
    }

    static List<QuestView> dialogue(EntityPlayerMP player, Entity npc) {
        QuestAPI api = api(player);
        if (api == null || !MilitaryQuests.permits(player, npc)) return Collections.emptyList();
        QuestAPI.Player owner = Uqe.player(player);
        String issuer = id(MilitaryQuests.issuer(npc));
        boolean offers = MilitaryQuests.offersAvailable(MilitaryEconomy.get().account(owner.id()), npc, MilitaryEconomy.now());
        return contracts(api, owner).stream()
                .filter(view -> offers && view.state == QuestView.State.AVAILABLE || active(view) || view.canClaim)
                .filter(view -> issuer.equals(data(api, owner, view).get("issuer")))
                .collect(Collectors.toList());
    }

    static String turnIn(EntityPlayerMP player, Entity npc, UUID quest) {
        QuestAPI api = api(player);
        if (api == null || !MilitaryQuests.permits(player, npc)) return "gvc.operations.dialogue.unavailable";
        QuestAPI.Player owner = Uqe.player(player);
        for (QuestView view : dialogue(player, npc)) {
            if (!view.id.equals(quest)) continue;
            Map<String, String> data = data(api, owner, view);
            if (view.canClaim) return api.claim(owner, quest, -1)
                    ? "gvc.operations.dialogue.paid" : "gvc.operations.handover_unavailable";
            if (!reportActive(view) || failure(player, data, true) != null) break;
            if (!QuestPayments.canSettle(player, data, view.id)) return "gvc.operations.handover_unavailable";
            signal(player, "report", Collections.singletonMap("assignment", view.id.toString()));
            return api.claim(owner, view.id, -1) ? "gvc.operations.dialogue.paid" : "gvc.operations.handover_unavailable";
        }
        return "gvc.operations.dialogue.unavailable";
    }

    static void tick(EntityPlayerMP player) {
        QuestAPI api = api(player);
        if (api == null) return;
        QuestAPI.Player owner = Uqe.player(player);
        migrate(api, owner, player);
        QuestTraining.offer(api, owner);
        if (!MilitaryQuests.providersEnabled()) return;
        for (QuestView view : contracts(api, owner)) {
            if (!active(view)) continue;
            Map<String, String> data = data(api, owner, view);
            boolean finished = view.objectives.stream().anyMatch(step -> "work".equals(step.id) && "COMPLETE".equals(step.state));
            String failure = failure(player, data, finished);
            if (failure != null) {
                api.fail(owner, view.id, failure);
                if (MilitaryQuests.notifications()) player.addChatComponentMessage(new ChatComponentTranslation(failure));
                continue;
            }
            if (finished && confirm(data)) {
                Occupation target = site(data);
                if (target != null && !MilitaryRelations.atWar(data.get("faction"), target.faction())) {
                    Map<String, String> confirmation = at(player, target);
                    put(confirmation, "dimension", data.get("dimension"), "assignment", view.id.toString());
                    signal(player, "confirm", confirmation);
                }
            }
            QuestGivers.refresh(api, owner, player, view, data);
        }
        signal(player, "inventory");
    }

    private static void migrate(QuestAPI api, QuestAPI.Player owner, EntityPlayerMP player) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.findAccount(owner.id());
        if (account == null || account.legacyContracts.tagCount() == 0) return;
        for (int i = account.legacyContracts.tagCount() - 1; i >= 0; i--) {
            MilitaryQuests.Contract old = MilitaryQuests.Contract.read(account.legacyContracts.getCompoundTagAt(i));
            if (old == null) continue;
            QuestGivers.findLegacy(player, old);
            Map<String, Integer> progress = new LinkedHashMap<>();
            if (!old.delivery() && old.progress > 0) progress.put("work", old.progress);
            Map<String, String> context = context(old, true);
            if (api.importActive(owner, old.id, template(old, context, true), context, progress)) {
                account.legacyContracts.removeTag(i);
                economy.changed(account);
            }
        }
    }

    private static void lifecycle(QuestAPI api, QuestAPI.Event event) {
        if (event.quest == null) return;
        EntityPlayerMP player = null;
        for (Object candidate : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP online = (EntityPlayerMP)candidate;
            if (event.player.equals(online.getUniqueID())) { player = online; break; }
        }
        if (player == null) return;
        QuestAPI.Player owner = Uqe.player(player);
        Optional<QuestAPI.Context> context = api.contextFor(owner, event.quest);
        if (!context.isPresent() || !context.get().definition().startsWith("gvco:contract/")) return;
        Map<String, String> data = context.get().data();
        long now = MilitaryEconomy.now();
        if (event.change == QuestAPI.Change.ACCEPTED) {
            Map<String, String> updates = new LinkedHashMap<>();
            updates.put("accepted", "true");
            long duration = number(data, "duration");
            if (duration > 0) updates.put("expires", Long.toString(now + duration));
            if (longNumber(data, "replaceAfter") == 0) updates.put("replaceAfter", Long.toString(now + MilitaryQuests.recoveryTicks()));
            if (!updates.isEmpty()) api.updateContext(owner, event.quest, updates);
            signal(player, "inventory");
            QuestTraining.event(player, "contract_accepted");
        } else if (event.change == QuestAPI.Change.REWARD) {
            QuestTraining.event(player, "contract_completed");
        } else if (event.change == QuestAPI.Change.ABANDONED || event.change == QuestAPI.Change.FAILED) {
            boolean accepted = api.journal(owner).stream().anyMatch(view -> view.id.equals(event.quest) && view.acceptedAt > 0);
            if (accepted) QuestPayments.cooldown(MilitaryEconomy.get().account(owner.id()), data);
        } else if (event.change == QuestAPI.Change.OBJECTIVE_ACTIVE && RETURN.equals(event.subject) && MilitaryQuests.notifications()) {
            player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.quest.ready"));
        }
    }

    static String failure(EntityPlayerMP player, Map<String, String> data, boolean finished) {
        String faction = data.get("faction"), target = data.get("targetFaction");
        long expires = longNumber(data, "expires");
        if (expires > 0 && MilitaryEconomy.now() >= expires) return "gvc.operations.expired";
        if (!MilitaryRelations.available(faction) || !MilitaryRelations.permitsTrade(player, faction)) return "gvc.operations.allegiance";
        if (finished) return null;
        MilitaryQuests.Type type = MilitaryQuests.Type.valueOf(data.get("type"));
        switch (type) {
            case DELIVER: case RECOVER:
                return UnitPresets.Preset.item(data.get("item")) == null ? "gvc.operations.item_unavailable" : null;
            case HOSTILES:
                return MilitaryQuests.questEnemies(player.getUniqueID(), faction).isEmpty()
                        ? "gvc.operations.peace" : null;
            case FACTION: case UNIT:
                return MilitaryRelations.atWar(faction, target) && MilitaryRelations.hostileToPlayer(player.getUniqueID(), target)
                        ? null : "gvc.operations.peace";
            default:
                World world = DimensionManager.getWorld(number(data, "dimension"));
                if (world == null) return null;
                Occupation site = site(data);
                if (site == null) return "gvc.operations.site_unavailable";
                boolean valid;
                switch (type) {
                    case DISCOVER: valid = true; break;
                    case VISIT: valid = site.occupied() && !MilitaryRelations.atWar(faction, site.faction()); break;
                    default: valid = MilitaryConfig.factionCapture && target.equals(site.faction()) && MilitaryQuests.hostileSite(faction, site)
                            && MilitaryRelations.hostileToPlayer(player.getUniqueID(), target)
                            && (type != MilitaryQuests.Type.CAPTURE || MilitaryConfig.factionCapture
                            && faction.equals(MilitaryRelations.serviceFaction(player.getUniqueID())));
                }
                return valid ? null : "gvc.operations.control_changed";
        }
    }

    private static Occupation site(Map<String, String> data) {
        UUID site = uuid(data, "site");
        World world = DimensionManager.getWorld(number(data, "dimension"));
        return site == null || world == null ? null : WorldSavedData_Flag.get(world).byId(site);
    }

    static void updateGiver(QuestAPI api, QuestAPI.Player owner, QuestView view, Map<String, String> updates) {
        if (api.updateContext(owner, view.id, updates)) {
            api.objectives().update(owner, view.id, RETURN, returnObjective(data(api, owner, view)));
        }
    }

    static void put(Map<String, String> data, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) data.put(pairs[i], pairs[i + 1]);
    }

    static UUID uuid(Map<String, String> data, String field) { return MilitaryEconomy.parseUuid(data.getOrDefault(field, "")); }
    static String id(UUID value) { return value == null ? "" : value.toString(); }
    static int number(Map<String, String> data, String field) { return (int)longNumber(data, field); }
    static long longNumber(Map<String, String> data, String field) { return Long.parseLong(data.getOrDefault(field, "0")); }
}
