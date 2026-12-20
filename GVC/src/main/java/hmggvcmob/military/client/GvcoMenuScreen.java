package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryContainer;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.Collections;

/** Local navigation only. Destinations request their own data when opened. */
public final class GvcoMenuScreen extends GuiScreen {
    private static final int SIZE = 36, GAP = 8;
    private static final ResourceLocation ICONS = new ResourceLocation("gvcmob:textures/gui/gvco_menu.png");
    private static final Destination[] DESTINATIONS = Destination.values();
    private int titleY;

    private enum Destination {
        ATLAS("atlas", 0, GvcoMenuScreen::openAtlas),
        FACTIONS("factions", 1, FactionOverviewScreen::open),
        MILITARY("military", 2, GvcoMenuScreen::openMilitary),
        SETTLEMENTS("settlements", 3, () -> TerritoryAtlasScreen.open(TerritoryAtlas.SETTLEMENTS_PAGE)),
        OFFICE("office", 4, GvcoMenuScreen::openOffice),
        TITLES("titles", 5, TitlesScreen::open),
        ACHIEVEMENTS("achievements", -1, () -> OperationJournal.open("achievements")),
        OPERATIONS("operations", 0, OperationJournal::open),
        SETTINGS("settings", 6, HudSettingsScreen::open),
        MANUAL("manual", 7, () -> MilitaryFieldManual.open(Minecraft.getMinecraft()));

        final String key;
        final int icon;
        final Runnable open;

        Destination(String key, int icon, Runnable open) {
            this.key = key;
            this.icon = icon;
            this.open = open;
        }
    }

    public static void open() {
        Minecraft client = Minecraft.getMinecraft();
        if (client.thePlayer != null) client.displayGuiScreen(new GvcoMenuScreen());
    }

    public static void openAtlas() { TerritoryAtlasScreen.open(TerritoryAtlas.TERRITORY_PAGE); }

    public static void openMilitary() { MilitaryScreen.open(-1); }

    public static void openTreasury() { MilitaryScreen.open(MilitaryContainer.TREASURY); }

    public static void openOffice() { FactionOfficeScreen.open(); }

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override public void initGui() {
        int columns = Math.max(1, Math.min(3, (width - 12 + GAP) / (SIZE + GAP)));
        int rows = (DESTINATIONS.length + columns - 1) / columns;
        int gridHeight = rows * SIZE + (rows - 1) * GAP;
        int top = Math.max(25, (height - gridHeight + 12) / 2);
        titleY = Math.max(6, top - 30);
        for (int i = 0; i < DESTINATIONS.length; i++) {
            int row = i / columns;
            int count = Math.min(columns, DESTINATIONS.length - row * columns);
            int left = (width - count * SIZE - (count - 1) * GAP) / 2;
            buttonList.add(new IconButton(i, left + (i % columns) * (SIZE + GAP),
                    top + row * (SIZE + GAP), DESTINATIONS[i]));
        }
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, I18n.format("gvc.menu.title"), width / 2, titleY, FieldMenuStyle.INK);
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (Object entry : buttonList) {
            IconButton button = (IconButton) entry;
            if (button.contains(mouseX, mouseY)) {
                drawHoveringText(Collections.singletonList(button.displayString), mouseX, mouseY, fontRendererObj);
                break;
            }
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button instanceof IconButton) ((IconButton) button).destination.open.run();
    }

    private static final class IconButton extends GuiButton {
        final Destination destination;

        IconButton(int id, int x, int y, Destination destination) {
            super(id, x, y, SIZE, SIZE, I18n.format("gvc.menu." + destination.key));
            this.destination = destination;
        }

        boolean contains(int x, int y) {
            return x >= xPosition && x < xPosition + SIZE && y >= yPosition && y < yPosition + SIZE;
        }

        @Override public void drawButton(Minecraft client, int mouseX, int mouseY) {
            int x = xPosition, y = yPosition;
            boolean hover = contains(mouseX, mouseY);
            drawRect(x + 1, y + 2, x + SIZE + 2, y + SIZE + 3, 0xB00A0C0B);
            drawRect(x, y, x + SIZE, y + SIZE, hover ? FieldMenuStyle.GOLD : 0xFF777B63);
            drawGradientRect(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1,
                    hover ? 0xFF65664D : 0xFF484D40, hover ? 0xFF3C4135 : 0xFF282D28);
            drawRect(x + 3, y + 3, x + SIZE - 3, y + 4, hover ? 0xFF9C8A5A : 0xFF5B6052);
            GL11.glColor4f(1F, 1F, 1F, 1F);
            if (destination == Destination.ACHIEVEMENTS) {
                CampaignIcons.draw(client, "trophy", x + 6, y + 6, 24);
            } else {
                client.getTextureManager().bindTexture(ICONS);
                Gui.func_146110_a(x + 6, y + 6, destination.icon * 32, 0, 24, 24, 256, 32);
            }
        }
    }
}
