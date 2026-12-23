package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import com.glowingfederal.uqe.api.QuestDialogueAPI.Scene;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.IChatComponent;

import java.util.ArrayList;
import java.util.List;

final class ContractDialogue {
    private ContractDialogue() {}

    static void open(EntityPlayerMP player, Entity npc, String acknowledgement) {
        Scene scene = speaker(npc);
        scene.text = acknowledgement;
        if (acknowledgement == null) {
            IChatComponent greeting = NpcDialogue.greeting(player, npc, false);
            if (greeting == null) scene.text = "gvc.operations.dialogue.greeting";
            else scene.chat = IChatComponent.Serializer.func_150696_a(greeting);
        }
        List<Runnable> options = new ArrayList<>();
        if (npc instanceof EntityMilitaryTrader) {
            EntityMilitaryTrader trader = (EntityMilitaryTrader)npc;
            if (MilitaryRecruitment.permitted(player, trader, trader.post()))
                add(scene, options, "gvc.operations.dialogue.services", () -> MilitaryRecruitment.open(player, trader));
        }
        for (QuestView quest : QuestOperations.dialogue(player, npc))
            add(scene, options, quest.title, () -> briefing(player, npc, quest, false));
        add(scene, options, "gvc.operations.dialogue.standing", () -> {
            QuestTraining.event(player, "standing");
            open(player, npc, "gvc.operations.dialogue.standing_explanation");
        });
        show(player, npc, scene, options);
    }

    private static Scene speaker(Entity npc) {
        Scene scene = new Scene();
        String faction = MilitaryQuests.faction(npc);
        scene.speaker = npc.getEntityId();
        scene.emblem = new Presentation.Icon(Presentation.Icon.Type.ITEM, "minecraft:paper");
        scene.speakerId = npc.getUniqueID();
        scene.accent = MilitaryRelations.definition(faction).accentColor;
        scene.title = MilitaryQuests.providerName(npc);
        scene.subtitle = MilitaryRelations.displayName(faction) + " / " + MilitaryQuests.role(npc).replace('_', ' ');
        return scene;
    }

    private static void briefing(EntityPlayerMP player, Entity npc, QuestView old, boolean details) {
        QuestView quest = QuestOperations.dialogue(player, npc).stream().filter(view -> old.id.equals(view.id)).findFirst().orElse(null);
        if (quest == null) { open(player, npc, "gvc.operations.dialogue.unavailable"); return; }
        Scene scene = speaker(npc);
        scene.text = quest.title;
        List<Runnable> options = new ArrayList<>();
        if (quest.introduction != null) scene.details.add(quest.introduction);
        if (quest.description != null && details) scene.details.add(quest.description);
        for (QuestView.Step objective : quest.objectives) {
            if ("COMPLETE".equals(objective.state)) continue;
            if (objective.description != null) {
                if (objective.presentation != null && objective.presentation.icon != null)
                    scene.items.add(new QuestDialogueAPI.ItemLine(objective.description, objective.presentation.icon));
                else scene.details.add(objective.description);
            }
            if (details && objective.marker != null && objective.marker.target.label != null)
                scene.details.add(objective.marker.target.label);
        }
        if (details && quest.state == QuestView.State.AVAILABLE) scene.details.add("gvc.operations.dialogue.route");
        for (int index = 0; index < quest.rewards.size(); index++) {
            Presentation.Icon icon = index < quest.rewardIcons.size() ? quest.rewardIcons.get(index) : null;
            scene.items.add(new QuestDialogueAPI.ItemLine(quest.rewards.get(index), icon));
        }
        if (quest.state == QuestView.State.AVAILABLE) {
            add(scene, options, "gvc.operations.dialogue.accept", () -> {
                QuestAPI api = QuestOperations.api(player);
                boolean accepted = api != null && QuestDialogueAPI.accept(api, player, quest.id);
                open(player, npc, accepted ? "gvc.operations.dialogue.accepted" : "gvc.operations.dialogue.unavailable");
            });
            if (!details) add(scene, options, "gvc.operations.dialogue.details", () -> briefing(player, npc, quest, true));
            add(scene, options, "gvc.operations.dialogue.decline", () -> open(player, npc, "gvc.operations.dialogue.declined"));
        } else if (quest.canClaim || QuestOperations.reportActive(quest)) {
            add(scene, options, "gvc.operations.dialogue.turn_in", () -> open(player, npc, QuestOperations.turnIn(player, npc, quest.id)));
        } else if (!details) add(scene, options, "gvc.operations.dialogue.reminder", () -> briefing(player, npc, quest, true));
        add(scene, options, "gvc.operations.dialogue.back", () -> open(player, npc, null));
        show(player, npc, scene, options);
    }

    private static void add(Scene scene, List<Runnable> options, String label, Runnable action) {
        scene.options.add(label);
        options.add(action);
    }

    private static void show(EntityPlayerMP player, Entity npc, Scene scene, List<Runnable> options) {
        if (!(npc instanceof EntityLiving) || !NpcDialogueAttention.acquire(player, (EntityLiving)npc)) {
            QuestDialogueAPI.notice(player, "gvc.operations.dialogue.busy");
            return;
        }
        QuestDialogueAPI.open(player, scene, choice -> {
            if (player.openContainer != player.inventoryContainer || !MilitaryQuests.permits(player, npc))
                QuestDialogueAPI.dismiss(player);
            else options.get(choice).run();
        });
        NpcDialogueAttention.bind(player, (EntityLiving)npc, scene.token);
    }
}
