package hmggvcmob.military.client;

import com.glowingfederal.uqe.api.QuestPresentationAPI;
import com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds;
import com.glowingfederal.uqe.api.QuestPresentationAPI.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;

public final class OperationJournal {
    private OperationJournal() {}

    public static void open() { open("operations"); }
    public static void training() { open("training"); }
    public static void open(String subtab) { QuestPresentationAPI.openJournal("gvco:operations", "journal", subtab); }

    public static java.util.List<QuestPresentationAPI.Destination> destinations() {
        return QuestPresentationAPI.destinations("gvco:operations");
    }

    public static void register() {
        QuestPresentationAPI.registerProviderOpen("gvco:operations", OperationJournal::promptIntroduction);
        QuestPresentationAPI.registerPageAction("gvco:introduction", () -> hmggvcmob.military.MilitaryNetwork.request(
                hmggvcmob.military.MilitaryNetwork.TRAINING_INTRO_WINDOW, hmggvcmob.military.MilitaryNetwork.TRAINING_INTRO, 0));
        QuestPresentationAPI.reserveHud("gvco:standing", MilitaryReputationHud::questReservations);
        QuestPresentationAPI.reserveHud("gvco:resources", ResourceHud::questReservations);
        QuestPresentationAPI.reserveHud("gvco:achievement_toast", CampaignToast::questReservations);
        QuestPresentationAPI.reserveHud("gvco:weapon", OperationJournal::weaponHud);
        QuestPresentationAPI.registerMarker("gvco:giver", frame -> marker(frame, "!"));
        QuestPresentationAPI.registerMarker("gvco:recon", frame -> marker(frame, "+"));
        QuestPresentationAPI.registerMarker("gvco:supply", frame -> marker(frame, "="));
        QuestPresentationAPI.registerMarker("gvco:operations", frame -> marker(frame, "X"));
        QuestPresentationAPI.registerText("gvco:training_key", MilitaryClientEvents::trainingKey);
        QuestPresentationAPI.registerText("gvco:atlas_key", () -> MilitaryClientEvents.control("atlas"));
        QuestPresentationAPI.registerText("gvco:military_key", () -> MilitaryClientEvents.control("military"));
        QuestPresentationAPI.registerText("gvco:office_key", () -> MilitaryClientEvents.control("office"));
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
                FactionInsignia.drawIdentity(identity, bounds.x + 7, bounds.y + 6, 13);
                canvas.fill(new Bounds(bounds.x + 2, bounds.y + 6, 1, 15), 0x85000000 | color);
            } else if (quest.icon != null) {
                canvas.icon(quest.icon, new Bounds(bounds.x + 6, bounds.y + 5, 14, 14), color);
            }
            int width = Math.max(15, bounds.width - 39);
            net.minecraft.client.gui.FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            java.util.List<?> lines = font.listFormattedStringToWidth(quest.title, width);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                String line = (String)lines.get(i);
                if (i == 1 && lines.size() > 2) line = trim(line + "...", width);
                canvas.text(line, bounds.x + 24, bounds.y + 4 + i * 10, frame.style().text);
            }
            if (lines.size() == 1 && faction != null)
                canvas.text(trim(faction, bounds.width - 29), bounds.x + 24, bounds.y + 15, frame.style().muted);
            if (quest.tracked || "COMPLETED".equals(quest.status)) {
                String mark = quest.tracked ? "track" : "check";
                canvas.mask("uqe:textures/gui/chrome/" + mark + ".png",
                        new Bounds(bounds.x + bounds.width - 11, bounds.y + 5, 8, 8),
                        0xFF000000 | (quest.tracked ? frame.style().accent : frame.style().success));
            }
        });
    }

    static void promptIntroduction() {
        hmggvcmob.military.MilitaryNetwork.request(hmggvcmob.military.MilitaryNetwork.TRAINING_INTRO_WINDOW,
                hmggvcmob.military.MilitaryNetwork.TRAINING_INTRO, 1);
    }

    static java.util.Collection<Bounds> weaponHud(int width, int height) {
        net.minecraft.client.entity.EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        net.minecraft.item.ItemStack held = player == null ? null : player.getHeldItem();
        if (held == null || !(held.getItem() instanceof handmadeguns.items.guns.HMGItem_Unified_Guns))
            return java.util.Collections.emptyList();
        handmadeguns.items.guns.HMGItem_Unified_Guns gun = (handmadeguns.items.guns.HMGItem_Unified_Guns)held.getItem();
        java.util.List<Bounds> reserved = new java.util.ArrayList<>();
        reserved.add(new Bounds(Math.max(0, width - 181), height - 72, 142, 55));
        if (gun.getcurrentMagazine(held) != null) reserved.add(new Bounds(width - 105, height - 150, 65, 40));
        if (gun.get_selectingMagazine(held) != null && gun.getcurrentMagazine(held) != gun.get_selectingMagazine(held))
            reserved.add(new Bounds(width - 105, height - 195, 65, 40));
        return reserved;
    }

    private static boolean marker(QuestPresentationAPI.MarkerFrame frame, String symbol) {
        if (frame.directional) return false;
        int color = 0xFF000000 | frame.color;
        frame.canvas.fill(new Bounds(-8, -8, 16, 16), 0xED131C20);
        frame.canvas.line(-8, -8, 7, -8, color);
        frame.canvas.line(-8, 7, 7, 7, color);
        frame.canvas.line(-8, -8, -8, 7, color);
        frame.canvas.line(7, -8, 7, 7, color);
        String glyph = frame.destination.lastKnown ? "?" : symbol;
        frame.canvas.text(glyph, -frame.canvas.textWidth(glyph) / 2, -4, frame.color);
        return true;
    }

    private static String trim(String text, int width) {
        net.minecraft.client.gui.FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        return font.getStringWidth(text) <= width ? text : font.trimStringToWidth(text, Math.max(1, width - 6)) + "…";
    }
}
