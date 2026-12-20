package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import java.util.*;

final class MilitaryProgression {
    private MilitaryProgression() {}

    static List<Progression.Node> nodes(QuestAPI.Player owner) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner.id());
        List<Progression.Node> nodes = new ArrayList<>();
        for (CampaignAchievements.Definition definition : CampaignAchievements.all()) {
            boolean completed = account != null && account.campaign.complete(definition.id);
            if (definition.hidden && !completed) continue;
            Progression.Node node = new Progression.Node();
            node.id = "gvco:" + definition.id;
            String key = "gvc.campaign.achievement." + definition.id;
            node.title = key + ".name";
            node.category = "gvc.campaign.category." + category(definition);
            node.description = key + ".description";
            if (definition.prerequisite != null)
                node.prerequisites.add("gvco:" + definition.prerequisite);
            node.progress = account == null ? 0 : account.campaign.progress(definition);
            node.goal = definition.goal;
            boolean available = definition.prerequisite == null || account != null && account.campaign.complete(definition.prerequisite);
            node.state = completed ? QuestView.State.COMPLETED : !available ? null
                    : node.progress > 0 ? QuestView.State.ACTIVE : QuestView.State.AVAILABLE;
            node.presentation.icon = icon(definition.icon);
            if (definition.title) node.rewards.add(key + ".title");
            nodes.add(node);
        }
        return nodes;
    }

    private static String category(CampaignAchievements.Definition definition) {
        switch (definition.id) {
            case "first_squad": case "first_officer": case "several_squads": case "standing_force":
            case "large_force": case "first_crew": return "command";
            default: return definition.category;
        }
    }

    private static Presentation.Icon icon(String kind) {
        int index;
        switch (kind) {
            case "exploration": index = 1; break;
            case "recruitment": index = 2; break;
            case "politics": index = 3; break;
            case "commerce": index = 4; break;
            case "combat": index = 5; break;
            case "conquest": index = 6; break;
            case "rank": index = 7; break;
            case "armor": index = 8; break;
            case "banner": index = 9; break;
            default: index = 0; break;
        }
        Presentation.Icon icon = new Presentation.Icon(Presentation.Icon.Type.TEXTURE, "gvcmob:textures/gui/campaign_icons.png");
        icon.u = index % 8 / 8F;
        icon.v = index / 8 / 2F;
        icon.uvWidth = 24 / 256F;
        icon.uvHeight = 24 / 64F;
        return icon;
    }
}
