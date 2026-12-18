package hmggvcmob.military.client;

import hmggvcmob.military.CampaignAchievements;
import hmggvcmob.military.MilitaryNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AchievementsScreen extends GvcoDestinationScreen {
    private static final String PREFIX = "gvc.campaign.";
    private static final String[] CATEGORIES = {"all", "exploration", "recruitment", "politics", "commerce", "combat", "conquest"};
    private static final int REFRESH = 20, VISIBILITY = 21, SOUND = 22, UP = 23, DOWN = 24;
    private static final int ROW_HEIGHT = 29;
    private static int sequence;

    private final int dimension;
    private final List<Entry> entries = new ArrayList<>(), filtered = new ArrayList<>();
    private final FieldMenuStyle.Button[] tabs = new FieldMenuStyle.Button[CATEGORIES.length];
    private FieldMenuStyle.Button refresh, visibility, sound, up, down;
    private NBTTagCompound snapshot;
    private GuiTextField search;
    private int x, y, panelWidth, panelHeight, bodyX, bodyY, bodyWidth, bodyRows, menuWidth, count, category, offset;
    private int request, ticks, requestedAt, retries, refreshAt = -1;
    private boolean waiting;

    private AchievementsScreen(int dimension) { this.dimension = dimension; }

    public static void open() {
        Minecraft client = Minecraft.getMinecraft();
        if (client.thePlayer != null) client.displayGuiScreen(new AchievementsScreen(client.thePlayer.dimension));
    }

    public static void receive(Minecraft client, NBTTagCompound data) {
        if (!(client.currentScreen instanceof AchievementsScreen) || client.thePlayer == null) return;
        AchievementsScreen screen = (AchievementsScreen) client.currentScreen;
        if (data.getInteger("Dimension") != client.thePlayer.dimension || screen.dimension != client.thePlayer.dimension
                || data.getInteger("Request") != screen.request) return;
        screen.snapshot = data;
        screen.waiting = false;
        screen.entries.clear();
        screen.count = 0;
        NBTTagList rows = data.getTagList("Achievements", 10);
        for (int index = 0; index < rows.tagCount(); index++) {
            NBTTagCompound row = rows.getCompoundTagAt(index);
            CampaignAchievements.Definition definition = CampaignAchievements.get(row.getString("Id"));
            if (definition == null || definition.hidden && !row.getBoolean("Complete")) continue;
            Entry entry = new Entry(definition, row);
            screen.entries.add(entry);
            if (entry.complete) screen.count++;
        }
        screen.filter();
    }

    static void earned(Minecraft client) {
        if (client.currentScreen instanceof AchievementsScreen) {
            AchievementsScreen screen = (AchievementsScreen) client.currentScreen;
            if (screen.refreshAt == -1) screen.refreshAt = screen.ticks + 24;
        }
    }

    @Override public void initGui() {
        panelWidth = Math.min(484, width - 12);
        panelHeight = Math.min(326, height - 12);
        x = (width - panelWidth) / 2;
        y = (height - panelHeight) / 2;
        int footer = y + panelHeight - 23;
        int sidebar = Math.min(116, (panelWidth + 24) / 3);
        bodyX = x + sidebar + 9;
        bodyY = y + 73;
        bodyWidth = x + panelWidth - 7 - bodyX;
        bodyRows = Math.max(1, (footer - bodyY - 4) / ROW_HEIGHT);
        menuWidth = fontRendererObj.getStringWidth(I18n.format("gvc.menu.return")) + 12;
        addMenuButton(x + 7, y + 6, menuWidth);
        int tabHeight = Math.min(22, Math.max(11, (footer - bodyY - 3) / tabs.length));
        for (int index = 0; index < tabs.length; index++) {
            tabs[index] = button(index, x + 7, bodyY + index * tabHeight, sidebar - 1, tabHeight - 1, "");
        }
        refresh = button(REFRESH, x + panelWidth - 63, y + 51, 56, 16, text("refresh"));
        String query = search == null ? "" : search.getText();
        search = new GuiTextField(fontRendererObj, bodyX, y + 52, bodyWidth - 61, 14);
        search.setMaxStringLength(64);
        search.setText(query);
        visibility = button(VISIBILITY, x + 7, footer, 84, 16, "");
        sound = button(SOUND, x + 93, footer, 74, 16, "");
        up = button(UP, x + panelWidth - 47, footer, 18, 16, "^");
        down = button(DOWN, x + panelWidth - 27, footer, 18, 16, "v");
        filter();
        if (snapshot == null && !waiting && retries == 0) request();
        Keyboard.enableRepeatEvents(true);
    }

    private FieldMenuStyle.Button button(int id, int left, int top, int width, int height, String label) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, left, top, width, height, label);
        buttonList.add(button);
        return button;
    }

    private void request() {
        request = ++sequence;
        waiting = true;
        requestedAt = ticks;
        MilitaryNetwork.request(MilitaryNetwork.CAMPAIGN_WINDOW, MilitaryNetwork.CAMPAIGN, request);
        updateButtons();
    }

    @Override public void updateScreen() {
        ticks++;
        if (mc.thePlayer == null || mc.thePlayer.dimension != dimension) {
            mc.displayGuiScreen(null);
            return;
        }
        search.updateCursorCounter();
        if (!waiting && ticks - requestedAt == 20) updateButtons();
        if (waiting && ticks - requestedAt >= 50) {
            waiting = false;
            if (++retries < 3) request();
            else updateButtons();
        } else if (!waiting && refreshAt >= 0 && ticks >= refreshAt && ticks - requestedAt >= 24) {
            retries = 0;
            refreshAt = -1;
            request();
        }
    }

    private void filter() {
        filtered.clear();
        String query = search == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        int[] totals = new int[tabs.length], complete = new int[tabs.length];
        for (Entry entry : entries) {
            int tab = entry.category;
            totals[0]++;
            if (tab > 0) totals[tab]++;
            if (entry.complete) {
                complete[0]++;
                if (tab > 0) complete[tab]++;
            }
            if ((category == 0 || category == tab) && (query.isEmpty() || entry.matches(query))) filtered.add(entry);
        }
        for (int index = 0; index < tabs.length; index++) {
            if (tabs[index] == null) continue;
            String label = text("category." + CATEGORIES[index]);
            tabs[index].displayString = snapshot == null ? label : text("category_total", label, complete[index], totals[index]);
            tabs[index].selected = category == index;
        }
        scroll(0);
    }

    private void scroll(int delta) {
        offset = Math.max(0, Math.min(offset + delta, filtered.size() - bodyRows));
        updateButtons();
    }

    private void updateButtons() {
        if (refresh == null) return;
        refresh.enabled = !waiting && (ticks - requestedAt >= 20 || snapshot == null);
        visibility.displayString = text(CampaignToast.visible() ? "toasts_on" : "toasts_off");
        sound.displayString = text(CampaignToast.sound() ? "sound_on" : "sound_off");
        sound.enabled = CampaignToast.visible();
        up.enabled = offset > 0;
        down.enabled = offset + bodyRows < filtered.size();
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id < tabs.length) {
            category = button.id;
            offset = 0;
            filter();
            return;
        }
        switch (button.id) {
            case REFRESH: retries = 0; request(); break;
            case VISIBILITY: CampaignToast.toggleVisible(); updateButtons(); break;
            case SOUND: CampaignToast.toggleSound(); updateButtons(); break;
            case UP: scroll(-1); break;
            case DOWN: scroll(1); break;
            default: super.actionPerformed(button);
        }
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, x, y, panelWidth, panelHeight, 28);
        CampaignIcons.draw(mc, "trophy", x + menuWidth + 11, y + 4, 19);
        String total = snapshot == null ? "" : text("total", count, entries.size());
        int totalWidth = fontRendererObj.getStringWidth(total);
        int heading = menuWidth + 33;
        line(text("heading"), x + heading, y + 10, panelWidth - heading - totalWidth - 14, FieldMenuStyle.INK);
        line(total, x + panelWidth - 8 - totalWidth, y + 10, totalWidth, FieldMenuStyle.GOLD);

        if (snapshot != null) {
            line(text("stage_line", text("stage." + snapshot.getInteger("Stage")), snapshot.getInteger("RecruitmentTier")),
                    x + 8, y + 34, panelWidth - 16, FieldMenuStyle.GOLD);
            line(text("force_line", snapshot.getInteger("Soldiers"), snapshot.getInteger("CrewedVehicles")),
                    x + 8, y + 55, bodyX - x - 12, FieldMenuStyle.MUTED);
        }
        search.drawTextBox();
        if (!search.isFocused() && search.getText().isEmpty()) {
            line(text("search"), bodyX + 4, y + 55, bodyWidth - 67, FieldMenuStyle.MUTED);
        }
        int listHeight = bodyRows * ROW_HEIGHT;
        FieldMenuStyle.recess(bodyX, bodyY, bodyWidth, listHeight + 4);
        int rowLeft = bodyX + 2, rowRight = bodyX + bodyWidth - 6;
        Entry hovered = null;
        for (int row = 0; row < bodyRows && row + offset < filtered.size(); row++) {
            Entry entry = filtered.get(row + offset);
            int top = bodyY + 2 + row * ROW_HEIGHT;
            boolean hover = mouseX >= rowLeft && mouseX < rowRight && mouseY >= top && mouseY < top + ROW_HEIGHT;
            if (hover) hovered = entry;
            drawEntry(entry, rowLeft, rowRight, top, hover);
        }
        if (filtered.isEmpty()) {
            String state = snapshot != null ? "no_matches" : waiting ? "loading" : "unavailable";
            line(text(state), rowLeft + 5, bodyY + 8, bodyWidth - 15, FieldMenuStyle.MUTED);
        } else if (filtered.size() > bodyRows) {
            int thumb = Math.max(6, bodyRows * listHeight / filtered.size());
            int top = bodyY + 2 + (listHeight - thumb) * offset / (filtered.size() - bodyRows);
            drawRect(rowRight + 2, top, rowRight + 4, top + thumb, FieldMenuStyle.GOLD);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (hovered != null) drawDetails(hovered, mouseX, mouseY);
        else if (snapshot != null && mouseX >= x + 7 && mouseX < x + panelWidth - 7
                && (mouseY >= y + 31 && mouseY < y + 47 || mouseX < bodyX && mouseY >= y + 52 && mouseY < bodyY)) {
            List<String> tooltip = new ArrayList<>();
            tooltip.add(text("force_counts", snapshot.getInteger("Soldiers"), snapshot.getInteger("Squads"), snapshot.getInteger("Officers")));
            tooltip.add(text("vehicle_counts", snapshot.getInteger("Vehicles"), snapshot.getInteger("CrewedVehicles")));
            tooltip.add(text("territory_counts", snapshot.getInteger("Holdings"), snapshot.getInteger("Regions")));
            tooltip.add(text("finance", snapshot.getLong("Income"), snapshot.getLong("Upkeep")));
            drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
        } else drawButtonHint(mouseX, mouseY);
    }

    private void drawEntry(Entry entry, int left, int right, int top, boolean hover) {
        drawRect(left, top, right, top + ROW_HEIGHT - 1, hover ? 0xFF494F42 : entry.complete ? 0xFF3B4436 : 0xFF303530);
        drawRect(left, top, left + 2, top + ROW_HEIGHT - 1, entry.complete ? FieldMenuStyle.GOLD : FieldMenuStyle.LINE);
        CampaignIcons.draw(mc, entry.definition.icon, left + 4, top + 3, 22);
        String status = entry.complete ? text("complete") : entry.definition.goal > 1 ? text("progress", entry.progress, entry.definition.goal) : text("incomplete");
        int statusWidth = Math.min(66, fontRendererObj.getStringWidth(status));
        line(status, right - statusWidth - 4, top + 5, statusWidth, entry.complete ? FieldMenuStyle.GOLD : FieldMenuStyle.MUTED);
        line(entry.name, left + 29, top + 5, right - left - statusWidth - 38, FieldMenuStyle.INK);
        int barWidth = !entry.complete && entry.definition.goal > 1 ? 34 : 0;
        String description = entry.definition.hidden ? text("hidden_prefix", entry.description) : entry.description;
        line(description, left + 29, top + 16, right - left - 34 - barWidth, FieldMenuStyle.MUTED);
        if (barWidth > 0) {
            int filled = (int) ((long) entry.progress * barWidth / entry.definition.goal);
            drawRect(right - 4 - barWidth, top + 20, right - 4, top + 23, 0xFF1C211E);
            drawRect(right - 4 - barWidth, top + 20, right - 4 - barWidth + filled, top + 23, 0xFFC59F51);
        }
    }

    private void drawDetails(Entry entry, int mouseX, int mouseY) {
        List<String> tooltip = new ArrayList<>();
        tooltip.add(entry.name);
        tooltip.addAll(fontRendererObj.listFormattedStringToWidth(entry.description, Math.min(width - 40, 215)));
        if (!entry.complete && entry.definition.prerequisite != null) {
            CampaignAchievements.Definition required = CampaignAchievements.get(entry.definition.prerequisite);
            if (required != null) tooltip.add(text("prerequisite", I18n.format(PREFIX + "achievement." + required.id + ".name")));
        }
        if (entry.definition.hidden) tooltip.add(text("hidden"));
        if (entry.definition.title) tooltip.add(text("reward_title", I18n.format(entry.key + ".title")));
        drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
    }

    private void line(String label, int left, int top, int width, int color) {
        if (width > 0) fontRendererObj.drawString(fontRendererObj.trimStringToWidth(label, width), left, top, color);
    }

    @Override protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE) super.keyTyped(character, key);
        else if (search.textboxKeyTyped(character, key)) {
            offset = 0;
            filter();
        } else if (key == Keyboard.KEY_UP) scroll(-1);
        else if (key == Keyboard.KEY_DOWN) scroll(1);
        else if (key == Keyboard.KEY_PRIOR) scroll(-bodyRows);
        else if (key == Keyboard.KEY_NEXT) scroll(bodyRows);
        else super.keyTyped(character, key);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        search.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) scroll(wheel > 0 ? -1 : 1);
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
    @Override public boolean doesGuiPauseGame() { return false; }

    private static String text(String key, Object... arguments) { return I18n.format(PREFIX + key, arguments); }

    private static final class Entry {
        final CampaignAchievements.Definition definition;
        final String key, name, description;
        final int progress, category;
        final boolean complete;

        Entry(CampaignAchievements.Definition definition, NBTTagCompound state) {
            this.definition = definition;
            key = PREFIX + "achievement." + definition.id;
            name = I18n.format(key + ".name");
            description = I18n.format(key + ".description");
            progress = Math.max(0, Math.min(state.getInteger("Progress"), definition.goal));
            complete = state.getBoolean("Complete");
            int tab = 0;
            for (int index = 1; index < CATEGORIES.length; index++) {
                if (CATEGORIES[index].equals(definition.category)) tab = index;
            }
            category = tab;
        }

        boolean matches(String query) {
            return name.toLowerCase(Locale.ROOT).contains(query) || description.toLowerCase(Locale.ROOT).contains(query);
        }
    }
}
