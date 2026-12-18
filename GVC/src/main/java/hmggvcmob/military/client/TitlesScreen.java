package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import org.lwjgl.input.Mouse;

import java.lang.ref.WeakReference;
import java.util.Arrays;

public final class TitlesScreen extends GvcoDestinationScreen {
    private static final int ROW_HEIGHT = 16;
    private static WeakReference<World> previousWorld = new WeakReference<>(null);
    private static String previousSelection = "";
    private static int previousPage, previousOffset;
    private NBTTagCompound snapshot;
    private NBTTagList rows = new NBTTagList();
    private String selected = "";
    private int x, y, panelWidth, panelHeight, tableY, bodyRows, offset, page;
    private FieldMenuStyle.Button equip, remove, previous, next;
    private boolean waiting;

    public static void open() {
        Minecraft client = Minecraft.getMinecraft();
        TitlesScreen screen = new TitlesScreen();
        if (previousWorld.get() == client.theWorld) {
            screen.selected = previousSelection;
            screen.page = previousPage;
            screen.offset = previousOffset;
        }
        client.displayGuiScreen(screen);
    }

    public static void receive(Minecraft client, NBTTagCompound data) {
        if (client.currentScreen instanceof TitlesScreen && client.thePlayer != null
                && data.getInteger("Dimension") == client.thePlayer.dimension) {
            TitlesScreen screen = (TitlesScreen)client.currentScreen;
            screen.snapshot = data;
            screen.rows = data.getTagList("Titles", 10);
            screen.waiting = false;
            int newPage = data.getInteger("Page");
            if (screen.page != newPage) screen.offset = 0;
            screen.page = newPage;
            screen.scroll(0);
            screen.updateButtons();
        }
    }

    @Override public void initGui() {
        panelWidth = Math.min(374, width - 14);
        panelHeight = Math.min(304, height - 14);
        x = (width - panelWidth) / 2;
        y = (height - panelHeight) / 2;
        tableY = y + 66;
        bodyRows = Math.max(1, (panelHeight - 126) / ROW_HEIGHT);
        addMenuButton(x + 6, y + 6, 49);
        equip = button(1, x + 7, y + panelHeight - 26, 82, "gvc.titles.equip");
        remove = button(2, x + 92, y + panelHeight - 26, 82, "gvc.titles.remove");
        previous = button(3, x + panelWidth - 72, y + panelHeight - 26, 20, "<");
        next = button(4, x + panelWidth - 27, y + panelHeight - 26, 20, ">");
        if (snapshot == null && !waiting) request(page, false, "");
        if (snapshot != null) scroll(0);
    }

    private FieldMenuStyle.Button button(int id, int left, int top, int width, String key) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, left, top, width, 18, I18n.format(key));
        buttonList.add(button);
        return button;
    }

    private void request(int page, boolean equip, String key) {
        waiting = true;
        MilitaryNetwork.request(MilitaryNetwork.TITLES_WINDOW, MilitaryNetwork.TITLES, page, equip ? 1 : 0, key);
        updateButtons();
    }

    private void updateButtons() {
        if (equip == null) return;
        NBTTagCompound title = selection();
        equip.enabled = !waiting && title.getBoolean("Eligible") && !title.getBoolean("Equipped");
        remove.enabled = !waiting && snapshot != null && snapshot.hasKey("Equipped");
        previous.enabled = !waiting && page > 0;
        next.enabled = !waiting && snapshot != null && page + 1 < snapshot.getInteger("Pages");
    }

    @Override protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 1: request(page, true, selected); break;
            case 2: request(page, true, ""); break;
            case 3: request(page - 1, false, ""); break;
            case 4: request(page + 1, false, ""); break;
            default: super.actionPerformed(button);
        }
    }

    private NBTTagCompound selection() {
        for (int row = 0; row < rows.tagCount(); row++) {
            NBTTagCompound entry = rows.getCompoundTagAt(row);
            if (selected.equals(entry.getString("Id"))) return entry;
        }
        return new NBTTagCompound();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, x, y, panelWidth, panelHeight, 28);
        text(I18n.format("gvc.titles.heading"), x + 62, y + 10, panelWidth - 70, FieldMenuStyle.INK);
        String equipped = snapshot != null && snapshot.hasKey("Equipped") ? I18n.format(snapshot.getString("Equipped"))
                : I18n.format("gvc.titles.none");
        text(I18n.format("gvc.titles.current", equipped), x + 9, y + 35, panelWidth - 18, FieldMenuStyle.GOLD);
        if (snapshot != null && !snapshot.getBoolean("Chat")) {
            text(I18n.format("gvc.titles.chat_disabled"), x + 9, y + 47, panelWidth - 18, FieldMenuStyle.MUTED);
        }
        text(I18n.format("gvc.titles.history"), x + 9, y + 55, panelWidth - 18, FieldMenuStyle.INK);
        FieldMenuStyle.recess(x + 7, tableY, panelWidth - 14, bodyRows * ROW_HEIGHT + 4);
        NBTTagCompound hover = null;
        for (int row = 0; row < bodyRows && row + offset < rows.tagCount(); row++) {
            NBTTagCompound title = rows.getCompoundTagAt(row + offset);
            int rowY = tableY + 2 + row * ROW_HEIGHT;
            boolean active = selected.equals(title.getString("Id"));
            if (isRow(mouseX, mouseY, rowY)) hover = title;
            drawRect(x + 9, rowY, x + panelWidth - 10, rowY + ROW_HEIGHT - 1,
                    active ? 0xFF535343 : hover == title ? 0xFF40473D : 0xFF303631);
            int color = title.getInteger("Color") | 0xFF000000;
            drawRect(x + 10, rowY + 3, x + 14, rowY + ROW_HEIGHT - 4, color);
            String name = I18n.format(title.getString("Title"));
            text(name, x + 18, rowY + 4, panelWidth * 62 / 100 - 20,
                    title.getBoolean("Equipped") ? FieldMenuStyle.GOLD : FieldMenuStyle.INK);
            int column = panelWidth * 62 / 100;
            text(source(title), x + column, rowY + 4, panelWidth - column - 19, FieldMenuStyle.MUTED);
        }
        if (rows.tagCount() == 0) {
            text(I18n.format(snapshot == null ? "gvc.titles.loading" : "gvc.titles.empty"), x + 14, tableY + 7,
                    panelWidth - 28, FieldMenuStyle.MUTED);
        } else if (rows.tagCount() > bodyRows) {
            int listHeight = bodyRows * ROW_HEIGHT, thumb = Math.max(6, bodyRows * listHeight / rows.tagCount());
            int thumbY = tableY + 2 + (listHeight - thumb) * offset / (rows.tagCount() - bodyRows);
            drawRect(x + panelWidth - 11, thumbY, x + panelWidth - 9, thumbY + thumb, FieldMenuStyle.GOLD);
        }
        int detail = tableY + bodyRows * ROW_HEIGHT + 7;
        NBTTagCompound title = selection();
        if (title.hasKey("Alignment")) {
            text(I18n.format("gvc.titles.alignment", I18n.format(title.getString("Alignment"))),
                    x + 9, detail, panelWidth - 18, FieldMenuStyle.MUTED);
        }
        if (snapshot != null && !snapshot.getString("Result").isEmpty()) {
            text(I18n.format("gvc.titles." + snapshot.getString("Result")), x + 9, detail + 10, panelWidth - 18, FieldMenuStyle.GOLD);
        } else if (title.hasKey("Id") && !title.getBoolean("Eligible")) {
            text(I18n.format("gvc.titles.eligibility"), x + 9, detail + 10, panelWidth - 18, FieldMenuStyle.MUTED);
        }
        if (snapshot != null) {
            String pages = (page + 1) + "/" + snapshot.getInteger("Pages");
            text(pages, x + panelWidth - 50, y + panelHeight - 20, 21, FieldMenuStyle.MUTED);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (hover != null) drawHoveringText(Arrays.asList(I18n.format(hover.getString("Title")), source(hover)),
                mouseX, mouseY, fontRendererObj);
        else drawButtonHint(mouseX, mouseY);
    }

    private void text(String text, int left, int top, int maxWidth, int color) {
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(text, maxWidth), left, top, color);
    }

    private static String source(NBTTagCompound row) {
        return row.hasKey("FactionKey") ? I18n.format(row.getString("FactionKey")) : row.getString("Faction");
    }

    private boolean isRow(int mouseX, int mouseY, int rowY) {
        return mouseX >= x + 9 && mouseX < x + panelWidth - 9 && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            for (int row = 0; row < bodyRows && row + offset < rows.tagCount(); row++) {
                if (!isRow(mouseX, mouseY, tableY + 2 + row * ROW_HEIGHT)) continue;
                selected = rows.getCompoundTagAt(row + offset).getString("Id");
                if (snapshot != null) snapshot.removeTag("Result");
                updateButtons();
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (snapshot != null && wheel != 0) scroll(wheel > 0 ? -2 : 2);
    }

    private void scroll(int delta) {
        offset = Math.max(0, Math.min(offset + delta, rows.tagCount() - bodyRows));
        updateButtons();
    }

    @Override public void onGuiClosed() {
        previousWorld = new WeakReference<>(mc.theWorld);
        previousSelection = selected;
        previousPage = page;
        previousOffset = offset;
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
