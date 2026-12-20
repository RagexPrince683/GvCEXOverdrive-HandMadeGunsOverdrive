package hmggvcmob.military.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.MathHelper;

public final class HudSettingsScreen extends GvcoDestinationScreen {
    private static final int TOP = 118, BOTTOM = 7;
    private final ResourceHud hud = ResourceHud.INSTANCE;
    private FieldMenuStyle.Button treasury, rations, visibility;
    private FieldMenuStyle.Button toasts, toastSound;
    private int edit = ResourceHud.TREASURY;
    private int left, panelWidth;
    private int grabX, grabY;
    private boolean dragging;

    public static void open() {
        Minecraft.getMinecraft().displayGuiScreen(new HudSettingsScreen());
    }

    @Override public void initGui() {
        panelWidth = Math.min(332, width - 12);
        left = (width - panelWidth) / 2;
        addMenuButton(left + 6, 8, 49);
        button(1, left + panelWidth - 94, 8, 88, "gvc.military.gui.treasury");
        int columns = (panelWidth - 20) / 4;
        treasury = button(2, left + 6, 31, columns, "gvc.hud.treasury");
        rations = button(3, left + 8 + columns, 31, columns, "gvc.hud.rations");
        visibility = button(4, left + 10 + columns * 2, 31, columns, "gvc.hud.visible");
        button(5, left + 12 + columns * 3, 31, columns, "gvc.hud.reset");
        int middle = width / 2;
        button(6, left + 6, 53, 20, "-");
        button(7, middle - 26, 53, 20, "+");
        button(8, middle + 6, 53, 20, "-");
        button(9, left + panelWidth - 26, 53, 20, "+");
        toasts = button(10, left + 6, 92, (panelWidth - 16) / 2, "gvc.campaign.toasts_on");
        toastSound = button(11, middle + 2, 92, (panelWidth - 16) / 2, "gvc.campaign.sound_on");
        updateButtons();
    }

    private FieldMenuStyle.Button button(int id, int x, int y, int width, String key) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, x, y, width, 17, I18n.format(key));
        buttonList.add(button);
        return button;
    }

    private void updateButtons() {
        treasury.selected = edit == ResourceHud.TREASURY;
        rations.selected = edit == ResourceHud.RATIONS;
        visibility.displayString = I18n.format(hud.elements[edit].visible ? "gvc.hud.visible" : "gvc.hud.hidden");
        toasts.displayString = I18n.format(CampaignToast.visible() ? "gvc.campaign.toasts_on" : "gvc.campaign.toasts_off");
        toastSound.displayString = I18n.format(CampaignToast.sound() ? "gvc.campaign.sound_on" : "gvc.campaign.sound_off");
        toastSound.enabled = CampaignToast.visible();
    }

    @Override protected void actionPerformed(GuiButton button) {
        ResourceHud.Element element = hud.elements[edit];
        switch (button.id) {
            case 1: GvcoMenuScreen.openTreasury(); return;
            case 2: edit = ResourceHud.TREASURY; break;
            case 3: edit = ResourceHud.RATIONS; break;
            case 4: element.visible = !element.visible; break;
            case 5: element.reset(); break;
            case 6: element.scale = MathHelper.clamp_float(element.scale - .1F, .65F, 2F); break;
            case 7: element.scale = MathHelper.clamp_float(element.scale + .1F, .65F, 2F); break;
            case 8: element.opacity = MathHelper.clamp_float(element.opacity - .1F, .2F, 1F); break;
            case 9: element.opacity = MathHelper.clamp_float(element.opacity + .1F, .2F, 1F); break;
            case 10: CampaignToast.toggleVisible(); updateButtons(); return;
            case 11: CampaignToast.toggleSound(); updateButtons(); return;
            default: super.actionPerformed(button); return;
        }
        updateButtons();
        ResourceHud.save();
    }

    @Override public void drawScreen(int x, int y, float partialTicks) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, left, 5, panelWidth, 107, 23);
        int headingX = left + 59;
        String heading = I18n.format("gvc.hud.settings");
        fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(heading, panelWidth - 158),
                headingX, 13, FieldMenuStyle.INK);
        ResourceHud.Element element = hud.elements[edit];
        drawCenteredString(fontRendererObj, I18n.format("gvc.hud.scale", Math.round(element.scale * 100)),
                (left + width / 2) / 2, 57, FieldMenuStyle.INK);
        drawCenteredString(fontRendererObj, I18n.format("gvc.hud.opacity", Math.round(element.opacity * 100)),
                (left + panelWidth + width / 2) / 2, 57, FieldMenuStyle.INK);
        String help = I18n.format("gvc.hud.drag");
        drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(help, panelWidth - 12), width / 2, 76, FieldMenuStyle.MUTED);
        drawRect(5, TOP, width - 5, height - BOTTOM, 0x2821241F);
        hud.draw(mc, 1 - edit, width, TOP, height - BOTTOM, true, false);
        hud.draw(mc, edit, width, TOP, height - BOTTOM, true, true);
        super.drawScreen(x, y, partialTicks);
        drawButtonHint(x, y);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (button == 0) {
            ResourceHud.Bounds area = hud.elements[edit].bounds(width, TOP, height - BOTTOM);
            if (!area.contains(x, y)) {
                int other = 1 - edit;
                area = hud.elements[other].bounds(width, TOP, height - BOTTOM);
                if (area.contains(x, y)) edit = other;
            }
            if (area.contains(x, y)) {
                grabX = x - area.x;
                grabY = y - area.y;
                dragging = true;
                updateButtons();
                return;
            }
        }
        super.mouseClicked(x, y, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (dragging) hud.elements[edit].drag(width, TOP, height - BOTTOM, x - grabX, y - grabY);
        else super.mouseClickMove(x, y, button, elapsed);
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0 && dragging) {
            dragging = false;
            ResourceHud.save();
        }
        super.mouseMovedOrUp(x, y, button);
    }

    @Override public void onGuiClosed() { ResourceHud.save(); }

    @Override public boolean doesGuiPauseGame() { return false; }
}
