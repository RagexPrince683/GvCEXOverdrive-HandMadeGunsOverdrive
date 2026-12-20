package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import com.glowingfederal.uqe.api.QuestDefinition.Assignment;
import com.glowingfederal.uqe.api.QuestDefinition.Objective;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;

import java.util.*;

final class QuestTraining {
    private static final String PATH = "gvco:training/campaign/";
    private static final int STARTED = 2, SKIPPED = 3, PRESENTED = 4;

    private enum Chapter {
        ORIENTATION("atlas", "training_visit"),
        CONTACT("friendly_npc", "standing"),
        ASSIGNMENT("contract_accepted", "contract_completed"),
        ECONOMY("trader", "trade", "supplies"),
        RECRUITMENT("recruiter", "hire"),
        COMMAND("manage", "squad", "order"),
        ALLEGIANCE("office", "atlas"),
        WARFARE("siege", "capture_training"),
        EXPANSION("supplies", "expand"),
        CONQUEST("inspect_hub", "capture_hub");

        final String[] events;
        Chapter(String... events) { this.events = events; }
        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private QuestTraining() {}

    static void offer(QuestAPI api, QuestAPI.Player owner) {
        EntityPlayerMP player = owner.nativePlayer(EntityPlayerMP.class).orElse(null);
        if (!enabled() || player == null) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(owner.id());
        if (account.trainingIntro != STARTED) return;
        infer(player, account);
        List<QuestView> journal = api.journal(owner);
        for (Chapter chapter : Chapter.values()) {
            String definition = PATH + chapter.key();
            QuestView current = journal.stream().filter(quest -> definition.equals(quest.definition)
                    && quest.state == QuestView.State.ACTIVE).findFirst().orElse(null);
            if (current != null) {
                update(api, owner, player, account, chapter, current);
                return;
            }
            if (api.statistics(owner, definition).assignments != 0) continue;
            if (chapter == Chapter.WARFARE && !MilitaryConfig.factionCapture || chapter == Chapter.CONQUEST
                    && (!MilitaryConfig.factionCapture || !MilitaryRegions.enabled(player.worldObj))
                    || chapter == Chapter.RECRUITMENT && !MilitaryConfig.recruitment) continue;
            QuestDefinition quest = training(player, account, chapter);
            api.assign(owner, quest, Collections.emptyMap(), Assignment.ACTIVE);
            return;
        }
    }

    private static void infer(EntityPlayerMP player, MilitaryEconomy.Account account) {
        CampaignAchievements.Ledger journal = account.campaign;
        if (journal.complete("first_trade")) remember(account, "trade");
        if (journal.complete("first_soldier")) remember(account, "hire");
        if (journal.complete("first_squad")) remember(account, "squad");
        if (journal.complete("captured_base")) remember(account, "capture_training");
        if (journal.complete("captured_hub")) remember(account, "capture_hub");
        if (journal.complete("regional_hub")) remember(account, "inspect_hub");
        if (!account.finishedQuests.isEmpty()) {
            remember(account, "contract_accepted");
            remember(account, "contract_completed");
        }
        CampaignCapability.Summary force = CampaignCapability.get(player.getUniqueID());
        if (force.soldiers > 1 || force.operationalVehicles > 0) remember(account, "expand");
    }

    private static void update(QuestAPI api, QuestAPI.Player owner, EntityPlayerMP player, MilitaryEconomy.Account account,
            Chapter chapter, QuestView quest) {
        for (QuestView.Step step : quest.objectives) {
            if (!"ACTIVE".equals(step.state)) continue;
            int index = Integer.parseInt(step.id);
            String event = chapter.events[index];
            if (!quest.replay && account.trainingFacts.contains(event)) {
                api.objectives().complete(owner, quest.id, step.id);
            } else if (step.marker == null && "training_visit".equals(event)) {
                Objective updated = objective(player, account, chapter, index);
                if (updated.marker != null) api.objectives().update(owner, quest.id, step.id, updated);
            }
        }
    }

    static void introduction(EntityPlayerMP player) {
        introduction(player, false, null);
    }

    /** Returns true while the first interaction is deferred behind the introduction. */
    static boolean prompt(EntityPlayerMP player, Runnable resume) {
        return introduction(player, true, resume);
    }

    private static boolean introduction(EntityPlayerMP player, boolean automatic, Runnable resume) {
        if (!enabled() || !player.isEntityAlive() || QuestOperations.api(player) == null) return false;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        if (QuestDialogueAPI.isOpen(player, account.trainingScene)) return true;
        // State 1 was the old HUD hint. Those players can still receive the first interaction prompt.
        if (account.trainingIntro < STARTED) {
            account.trainingIntro = PRESENTED;
            economy.changed(account);
        } else if (automatic) return false;
        QuestDialogueAPI.Scene scene = new QuestDialogueAPI.Scene();
        scene.restoreScreen = true;
        if (automatic) scene.dismissOption = 1;
        scene.title = "gvc.training.introduction";
        scene.subtitle = "gvc.training.campaign";
        scene.text = "gvc.training.welcome";
        scene.details.add("gvc.training.welcome_field");
        scene.details.add("gvc.training.welcome_force");
        scene.options.add("gvc.training.begin");
        scene.options.add("gvc.training.skip_intro");
        QuestDialogueAPI.open(player, scene, index -> {
            account.trainingScene = null;
            if (index == 0 || account.trainingIntro != STARTED) account.trainingIntro = index == 0 ? STARTED : SKIPPED;
            economy.changed(account);
            QuestDialogueAPI.dismiss(player);
            if (index == 0) QuestDialogueAPI.notice(player, "gvc.training.started");
            if (resume != null) resume.run();
        });
        account.trainingScene = scene.token;
        return true;
    }

    static void npc(EntityPlayerMP player, Entity npc) {
        if (!enabled()) return;
        event(player, "friendly_npc");
        if (!(npc instanceof EntityMilitaryTrader)) return;
        String role = MilitaryQuests.role(npc);
        if (MilitaryTraders.canRecruit(role)) event(player, "recruiter");
        if (MilitaryCommerce.enabled(role, false)) event(player, "trader");
    }

    static void control(EntityPlayerMP player, Occupation site) {
        if (SiteSignificance.of(site) == SiteSignificance.BASE) event(player, "capture_training");
        if (CampaignProgress.hub(player.worldObj, site)) event(player, "capture_hub");
    }

    static void visit(EntityPlayerMP player, Occupation site) {
        if (!enabled()) return;
        if (site.occupied() && MilitaryRelations.permitsTrade(player, site.faction())) event(player, "training_visit");
        if (CampaignProgress.hub(player.worldObj, site)) event(player, "inspect_hub");
    }

    static void event(EntityPlayerMP player, String event) {
        if (!enabled()) return;
        remember(MilitaryEconomy.get().account(player.getUniqueID()), event);
        QuestOperations.signal(player, event);
        if ("hire".equals(event) && CampaignCapability.get(player.getUniqueID()).soldiers > 1)
            QuestOperations.signal(player, "expand");
    }

    private static void remember(MilitaryEconomy.Account account, String event) {
        if (account.trainingFacts.add(event)) MilitaryEconomy.get().changed(account);
    }

    private static boolean enabled() { return MilitaryQuests.providersEnabled() && MilitaryQuests.training(); }

    private static QuestDefinition training(EntityPlayerMP player, MilitaryEconomy.Account account, Chapter chapter) {
        String key = "gvc.training." + chapter.key();
        QuestDefinition quest = new QuestDefinition(PATH + chapter.key(), key + ".title");
        quest.provider = QuestOperations.PROVIDER;
        quest.category = QuestOperations.category("training");
        quest.titleKey = key + ".title";
        quest.descriptionKey = key + ".brief";
        quest.chain = "gvc.training.campaign";
        quest.tutorial = true;
        quest.replayable = true;
        quest.repeatable = true;
        quest.hideMarkersByDefault = !MilitaryQuests.markers();
        for (int i = 0; i < chapter.events.length; i++) quest.objectives.add(objective(player, account, chapter, i));
        return quest;
    }

    private static Objective objective(EntityPlayerMP player, MilitaryEconomy.Account account, Chapter chapter, int index) {
        String event = chapter.events[index];
        Objective objective = QuestOperations.objective(Integer.toString(index), event, event,
                index == 0 ? null : Integer.toString(index - 1));
        objective.descriptionKey = "gvc.training.step." + event;
        if ("atlas".equals(event) || "manage".equals(event) || "office".equals(event))
            objective.descriptionKey += "#gvco:" + ("atlas".equals(event) ? "atlas" : "office".equals(event) ? "office" : "military") + "_key";
        objective.recordEarly = true;
        Occupation site = null;
        if ("training_visit".equals(event) || "friendly_npc".equals(event) || "trader".equals(event) || "recruiter".equals(event))
            site = nearby(player, chapter);
        if ("siege".equals(event) || "inspect_hub".equals(event))
            site = hostile(player, account, chapter == Chapter.CONQUEST);
        if (site != null) {
            objective.marker = new Marker("gvco:training/" + event, site.displayName(), player.dimension,
                    site.flagPos[0], site.flagPos[1], site.flagPos[2]);
            objective.marker.renderer = chapter == Chapter.CONQUEST || chapter == Chapter.WARFARE ? "gvco:operations" : "gvco:recon";
        }
        return objective;
    }

    private static List<Occupation> nearby(EntityPlayerMP player) {
        return WorldSavedData_Flag.get(player.worldObj).near(MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posZ), 768);
    }

    private static Occupation nearby(EntityPlayerMP player, Chapter chapter) {
        return nearby(player).stream().filter(site -> site.occupied() && MilitaryRelations.permitsTrade(player, site.faction()))
                .filter(site -> chapter != Chapter.ECONOMY && chapter != Chapter.RECRUITMENT || site.traders().stream().anyMatch(
                        station -> chapter == Chapter.ECONOMY ? MilitaryCommerce.enabled(station.role, false) : MilitaryTraders.canRecruit(station.role)))
                .min(Comparator.comparingDouble(site -> player.getDistanceSq(site.flagPos[0], site.flagPos[1], site.flagPos[2])))
                .orElse(null);
    }

    private static Occupation hostile(EntityPlayerMP player, MilitaryEconomy.Account account, boolean hub) {
        return nearby(player).stream().filter(site -> account.discovered.containsKey(site.id) && site.occupied()
                && MilitaryRelations.hostileToPlayer(account.owner, site.faction()))
                .filter(site -> hub ? CampaignProgress.hub(player.worldObj, site) : SiteSignificance.of(site) == SiteSignificance.BASE)
                .min(Comparator.comparingDouble(site -> player.getDistanceSq(site.flagPos[0], site.flagPos[1], site.flagPos[2])))
                .orElse(null);
    }
}
