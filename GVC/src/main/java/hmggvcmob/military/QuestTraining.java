package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import com.glowingfederal.uqe.api.QuestDefinition.*;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;
import java.util.Collections;

final class QuestTraining {
    private QuestTraining() {}

    static void offer(QuestAPI api, QuestAPI.Player owner) {
        if (!enabled() || api.statistics(owner, "gvco:training/field").assignments != 0) return;
        EntityPlayerMP player = owner.nativePlayer(EntityPlayerMP.class).orElse(null);
        if (player == null) return;
        QuestDefinition quest = training("field", "Field orientation",
                "Use the Field Atlas to identify nearby factions and their settlements. Friendly locals may offer a first contract.");
        Objective atlas = step(quest, "atlas", "Open the Field Atlas.", "atlas", null);
        Objective visit = step(quest, "visit", "Locate a settlement.", "training_visit", atlas.id);
        Occupation target = WorldSavedData_Flag.get(player.worldObj).near(MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posZ), 384).stream()
                .filter(site -> site.occupied() && MilitaryRelations.permitsTrade(player, site.faction())).findFirst().orElse(null);
        if (target != null) {
            visit.marker = new Marker("gvco:orientation", target.displayName(), player.dimension,
                    target.flagPos[0], target.flagPos[1], target.flagPos[2]);
            visit.parameters.put("site", target.id.toString());
            visit.parameters.put("dimension", Integer.toString(player.dimension));
        }
        step(quest, "talk", "Speak with a friendly resident or soldier.", "friendly_npc", visit.id);
        step(quest, "contract", "Accept and complete a local contract.", "contract_completed", "talk");
        api.assign(owner, quest, Collections.emptyMap(), Assignment.OFFER);
    }

    static void npc(EntityPlayerMP player, Entity npc) {
        if (!enabled()) return;
        QuestOperations.signal(player, "friendly_npc");
        if (!(npc instanceof EntityMilitaryTrader)) return;
        String role = MilitaryQuests.role(npc);
        if (MilitaryTraders.canRecruit(role)) unlock(player, "command");
        if (MilitaryCommerce.enabled(role, false)) {
            unlock(player, "logistics");
            QuestOperations.signal(player, "trader");
        }
    }

    static void unlock(EntityPlayerMP player, String id) {
        if (!enabled()) return;
        QuestAPI api = QuestOperations.api(player);
        if (api == null) return;
        QuestAPI.Player owner = Uqe.player(player);
        if (api.statistics(owner, "gvco:training/" + id).assignments != 0) return;
        QuestDefinition quest;
        switch (id) {
            case "command":
                quest = training(id, "Recruitment and command", "Recruitment officers show costs and standing requirements.");
                step(quest, "hire", "Recruit a soldier through a recruitment officer.", "hire", null);
                step(quest, "manage", "Open military management.", "manage", "hire");
                step(quest, "squad", "Create or modify a squad.", "squad", "manage");
                step(quest, "order", "Issue an order to a squad with a soldier assigned.", "order", "squad");
                break;
            case "faction":
                quest = training(id, "Allegiance and territory",
                        "Personal reputation affects services. Allegiance is a separate commitment. The faction office lists charter requirements and the Field Atlas shows settlement control.");
                step(quest, "office", "Inspect standing and charter requirements in the faction office.", "office", null);
                step(quest, "territory", "Inspect nearby faction territory in the Field Atlas.", "atlas", "office");
                break;
            case "charter":
                quest = training(id, "Establish a faction",
                        "The faction office lists the necessary currency and standing. Take this assignment if you want to establish your own faction.");
                step(quest, "found", "Establish your faction through the faction office.", "found", null);
                break;
            case "warfare":
                quest = training(id, "Settlement warfare",
                        "The capture panel shows the current controller, defenders and progress. Defenders and relief forces can contest the operation. Occupation begins after control changes.");
                step(quest, "inspect", "Inspect a contested settlement's capture panel.", "siege", null);
                step(quest, "capture", "Participate in a change of territorial control.", "capture_training", "inspect");
                break;
            default:
                quest = training(id, "Supply and upkeep",
                        "Equipment costs currency. Recruited personnel also draw currency and food for upkeep. The Treasury and Supplies panels show available reserves.");
                step(quest, "trader", "Speak with a trader who sells equipment.", "trader", null);
                step(quest, "trade", "Buy an item from a trader.", "trade", "trader");
                step(quest, "supplies", "Review currency or food reserves in military management.", "supplies", "trade");
        }
        api.assign(owner, quest, Collections.emptyMap(), Assignment.OFFER);
    }

    static void event(EntityPlayerMP player, String event) {
        if (enabled()) QuestOperations.signal(player, event);
    }

    private static boolean enabled() { return MilitaryQuests.providersEnabled() && MilitaryQuests.training(); }

    private static QuestDefinition training(String id, String title, String description) {
        QuestDefinition quest = new QuestDefinition("gvco:training/" + id, title);
        quest.provider = QuestOperations.PROVIDER;
        quest.category = QuestOperations.category("training");
        quest.description = description;
        quest.tutorial = true;
        quest.replayable = true;
        quest.hideMarkersByDefault = !MilitaryQuests.markers();
        return quest;
    }

    private static Objective step(QuestDefinition quest, String id, String title, String event, String after) {
        Objective step = QuestOperations.objective(id, title, event, after);
        quest.objectives.add(step);
        return step;
    }
}

