package hmggvcmob.military.client;

import com.glowingfederal.uqe.api.QuestPresentationAPI;
import com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds;
import com.glowingfederal.uqe.api.QuestPresentationAPI.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;

public final class OperationJournal {
    private OperationJournal() {}

    public static void open() { QuestPresentationAPI.openJournal("gvco:operations"); }

    public static java.util.List<QuestPresentationAPI.Destination> destinations() {
        return QuestPresentationAPI.destinations("gvco:operations");
    }

    public static void register() {
        QuestPresentationAPI.registerHudVisibility("gvco:operations", () -> {
            net.minecraft.client.entity.EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
            if (player == null || player.ridingEntity != null) return false;
            net.minecraft.item.ItemStack held = player.getHeldItem();
            return held == null || !(held.getItem() instanceof handmadeguns.items.guns.HMGItem_Unified_Guns)
                    || !handmadeguns.HandmadeGunsCore.Key_ADS(player);
        });
        QuestPresentationAPI.registerComponent("gvco:navigation", (frame, quest, related, objective, bounds) -> {
            QuestPresentationAPI.Destination point = objective.destination;
            net.minecraft.client.entity.EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
            if (point == null || player == null) return;
            String distance;
            if (point.dimension != player.dimension) {
                distance = I18n.format("gvc.operations.dimension", point.dimension);
            } else {
                double dx = point.x - player.posX, dz = point.z - player.posZ;
                String[] directions = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};
                int bearing = Math.floorMod((int)Math.round(Math.atan2(-dx, dz) * 4 / Math.PI), 8);
                distance = I18n.format("gvc.operations.distance", Math.round(Math.hypot(dx, dz)),
                        I18n.format("gvc.operations.direction." + directions[bearing]));
            }
            if (point.lastKnown) distance += " \u00b7 " + I18n.format("uqe.last_known");
            frame.canvas().text(trim(point.label, bounds.width), bounds.x, bounds.y + 1, frame.style().text);
            frame.canvas().text(trim(distance, bounds.width), bounds.x, bounds.y + 11, frame.style().muted);
        });
        QuestPresentationAPI.registerComponent("gvco:mission_row", (frame, quest, related, objective, bounds) -> {
            Canvas canvas = frame.canvas();
            int color = frame.style().accent;
            String faction = quest.context.get("factionName");
            if (faction != null) {
                color = Integer.parseInt(quest.context.get("factionColor"));
                NBTTagCompound identity = new NBTTagCompound();
                identity.setString("Insignia", quest.context.get("insignia"));
                FactionInsignia.drawIdentity(identity, bounds.x + 7, bounds.y + 8, 14);
                canvas.fill(new Bounds(bounds.x + 1, bounds.y + 5, 2, 20), 0xFF000000 | color);
            } else if (quest.icon != null) {
                canvas.icon(quest.icon, new Bounds(bounds.x + 6, bounds.y + 7, 16, 16), color);
            }
            int width = bounds.width - 31;
            canvas.text(trim(quest.title, width), bounds.x + 26, bounds.y + 5, frame.style().text);
            String category = "COMPLETED".equals(quest.status) ? I18n.format("gvc.operations.category.completed") : I18n.format(quest.category);
            String caption = faction == null ? category : faction + " · " + category;
            canvas.text(trim(caption, width), bounds.x + 26, bounds.y + 17, quest.tracked ? frame.style().accent : frame.style().muted);
        });
    }

    private static String trim(String text, int width) {
        net.minecraft.client.gui.FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        return font.getStringWidth(text) <= width ? text : font.trimStringToWidth(text, Math.max(1, width - 6)) + "…";
    }
}
