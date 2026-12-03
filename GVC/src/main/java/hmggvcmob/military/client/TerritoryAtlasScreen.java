package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

public final class TerritoryAtlasScreen extends GuiScreen {
    private static final int ATLAS = TerritoryAtlas.TERRITORY_PAGE, DIRECTORY = TerritoryAtlas.DIRECTORY_PAGE;
    private static final int OUTPOSTS = TerritoryAtlas.OUTPOST_PAGE;
    private static final int CHART = 0xFFCEC3A4, UNCHARTED = 0xFFAEA487, GRAPHITE = 0xFF37372D;
    private static final int LOWER = 0xFFC77D58, RAISE = 0xFF95AE79;
    private static final int START = 10, CANCEL = 11, ZOOM_IN = 12, ZOOM_OUT = 13;
    private NBTTagCompound data, outpost;
    private int[] tiles, flags;
    private NBTTagList regions, landmarks, factions;
    private int tick, page, selection, legendOffset, detailOffset, zoom, selectionX = -1, selectionZ = -1;
    private int left, top, frameWidth, frameHeight, bodyX, bodyY, bodyW, bodyH, mapSize, mapX, mapY;
    private int feedbackUntil;
    private String feedback = "";

    private TerritoryAtlasScreen(NBTTagCompound initial, int page) {
        this.page = page;
        accept(initial);
    }

    public static void receive(Minecraft client, NBTTagCompound update) {
        if (update == null) return;
        int page = update.getInteger("OpenPage");
        if (page >= 0 && page <= OUTPOSTS) client.displayGuiScreen(new TerritoryAtlasScreen(update, page));
        else if (client.currentScreen instanceof TerritoryAtlasScreen) ((TerritoryAtlasScreen)client.currentScreen).accept(update);
    }

    private void accept(NBTTagCompound update) {
        if (data != null && (data.getInteger("OriginX") != update.getInteger("OriginX")
                || data.getInteger("OriginZ") != update.getInteger("OriginZ"))) selectionX = selectionZ = -1;
        data = update;
        tiles = update.getIntArray("Tiles");
        flags = update.getIntArray("Flags");
        regions = update.getTagList("Regions", 10);
        landmarks = update.getTagList("Landmarks", 10);
        factions = update.getTagList("Factions", 10);
        outpost = update.getCompoundTag("Outpost");
        if (update.hasKey("Result")) {
            feedback = update.getString("Result");
            feedbackUntil = tick + 120;
        }
        updateButtons();
    }

    @Override public void initGui() {
        frameWidth = Math.min(width - 12, 412);
        frameHeight = Math.min(height - 12, 251);
        left = (width - frameWidth) / 2;
        top = (height - frameHeight) / 2;
        bodyX = left + 10;
        bodyY = top + 52;
        bodyW = frameWidth - 20;
        bodyH = frameHeight - 66;
        mapSize = Math.max(56, Math.min(bodyH - 11, bodyW - Math.min(142, Math.max(90, bodyW / 3)) - 13));
        mapX = bodyX + 6;
        mapY = bodyY + 5;
        buttonList.clear();
        int tabWidth = (bodyW - 6) / 3;
        tab(ATLAS, bodyX, tabWidth, "map");
        tab(DIRECTORY, bodyX + tabWidth + 3, tabWidth, "directory");
        tab(OUTPOSTS, bodyX + (tabWidth + 3) * 2, tabWidth, "outposts");
        buttonList.add(new FieldMenuStyle.Button(START, bodyX + 9, bodyY + bodyH - 23, (bodyW - 26) / 2, 17, text("start")));
        buttonList.add(new FieldMenuStyle.Button(CANCEL, bodyX + (bodyW + 6) / 2, bodyY + bodyH - 23, (bodyW - 26) / 2, 17, text("cancel")));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_OUT, mapX + mapSize - 38, mapY + mapSize - 16, 17, 14, "-"));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_IN, mapX + mapSize - 19, mapY + mapSize - 16, 17, 14, "+"));
        updateButtons();
    }

    private void tab(int id, int x, int size, String name) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, x, top + 31, size, 16, text(name));
        button.selected = id == page;
        button.enabled = !button.selected;
        buttonList.add(button);
    }

    private void updateButtons() {
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton)entry;
            if (button.id == START || button.id == CANCEL) {
                button.visible = page == OUTPOSTS && !outpost.getString("Id").isEmpty();
                button.enabled = outpost.getBoolean(button.id == START ? "Claim" : "Neutralize");
            } else if (button.id == ZOOM_IN || button.id == ZOOM_OUT) {
                button.visible = page == ATLAS && tiles.length > 0;
                button.enabled = button.id == ZOOM_IN ? zoom < 2 : zoom > 0;
            }
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id <= OUTPOSTS) {
            page = button.id;
            detailOffset = 0;
            initGui();
        } else if (button.id == START || button.id == CANCEL) {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SITE, button.id == START ? 1 : 0,
                    0, outpost.getString("Id"));
            button.enabled = false;
        } else zoom(button.id == ZOOM_IN ? 1 : -1);
    }

    private void zoom(int direction) {
        zoom = Math.max(0, Math.min(2, zoom + direction));
        selectionX = selectionZ = -1;
        updateButtons();
    }

    @Override public void updateScreen() {
        tick++;
        if (tick % (page == OUTPOSTS ? 20 : 100) == 0) {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_REFRESH, 0);
        }
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, left, top, frameWidth, frameHeight, 27);
        FactionInsignia.fromKey("independent").draw(bodyX + 1, top + 8, FieldMenuStyle.GOLD);
        fontRendererObj.drawStringWithShadow(text("title"), bodyX + 18, top + 9, FieldMenuStyle.INK);
        FieldMenuStyle.recess(bodyX, bodyY, bodyW, bodyH);
        if (page == ATLAS) drawChart(mouseX, mouseY);
        else if (page == DIRECTORY) drawDirectory();
        else drawOutpost();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int side() { return TerritoryAtlas.SIDE - zoom * 4; }
    private int edge() { return zoom * 2; }
    private int cell(int axis) { return axis * mapSize / side(); }

    private void drawChart(int mouseX, int mouseY) {
        if (tiles.length == 0 || data.getInteger("Scale") <= 0) {
            lines(text(data.getBoolean("HasAtlas") ? "unavailable" : "needs_atlas"),
                    bodyX + 10, bodyY + 13, bodyW - 20, bodyY + bodyH - 4, FieldMenuStyle.INK);
            return;
        }
        int scale = data.getInteger("Scale"), grid = TerritoryAtlas.SIDE;
        int step = side(), clip = edge();
        drawRect(mapX - 1, mapY - 1, mapX + mapSize + 1, mapY + mapSize + 1, 0xFF0D0E0C);
        drawRect(mapX, mapY, mapX + mapSize, mapY + mapSize, CHART);
        for (int row = 0; row < step; row++) for (int col = 0; col < step; col++) {
            int index = (row + clip) * grid + col + clip;
            int x = mapX + cell(col), y = mapY + cell(row), r = mapX + cell(col + 1), b = mapY + cell(row + 1);
            int region = tiles[index];
            NBTTagCompound label = regions.getCompoundTagAt(region - 1);
            int content = region == 0 ? UNCHARTED : pigment(label.getInteger("Color"));
            drawRect(x, y, r, b, content);
            if (region == 0) {
                if (b - y > 4 && r - x > 4) drawRect(x + 2, y + 2, x + 3, y + 3, 0xFF95896D);
                continue;
            }
            if (col > 0 && tiles[index - 1] != region) drawRect(x, y, x + 1, b, GRAPHITE);
            if (row > 0 && tiles[index - grid] != region) drawRect(x, y, r, y + 1, GRAPHITE);
            if (flags[index] != 0) for (int d = 1; d < Math.min(r - x, b - y); d += 3) {
                drawRect(x + d, y + d, x + d + 1, y + d + 1, GRAPHITE);
            }
            if (label.getBoolean("Contested")) drawRect(x + 2, y + 2, x + 4, y + 4, 0xFFFFCB70);
        }
        int mx = selectionX < 0 ? mouseX : mapX + cell(selectionX - clip) + (cell(1) / 2);
        int mz = selectionZ < 0 ? mouseY : mapY + cell(selectionZ - clip) + (cell(1) / 2);
        int highlight = indexAt(mx, mz);
        NBTTagCompound marker = null;
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound site = landmarks.getCompoundTagAt(i);
            int x = mapX + (site.getInteger("X") - clip * scale) * mapSize / (step * scale);
            int y = mapY + (site.getInteger("Z") - clip * scale) * mapSize / (step * scale);
            if (x < mapX + 3 || y < mapY + 3 || x > mapX + mapSize - 4 || y > mapY + mapSize - 4) continue;
            icon(x, y, site.getBoolean("Civilian"), site.getBoolean("Contested") ? LOWER : 0xFFF9E8B5);
            if (Math.abs(mx - x) <= 4 && Math.abs(mz - y) <= 4) marker = site;
        }
        int x = mapX + (data.getInteger("PlayerX") - clip * scale) * mapSize / (step * scale);
        int y = mapY + (data.getInteger("PlayerZ") - clip * scale) * mapSize / (step * scale);
        drawRect(x - 3, y - 2, x + 4, y + 3, GRAPHITE);
        drawRect(x - 2, y - 1, x + 3, y + 2, 0xFFFFFFFF);
        drawRect(x, y - 4, x + 1, y + 4, 0xFFFFFFFF);
        drawRect(mapX + 2, mapY + 2, mapX + 13, mapY + 13, CHART);
        fontRendererObj.drawString(text("north"), mapX + 5, mapY + 4, GRAPHITE);
        int defaultTile = grid / 2 * grid + grid / 2;
        chartDetails(marker, tiles[highlight >= 0 && tiles[highlight] != 0 ? highlight : defaultTile]);
    }

    private int indexAt(int x, int y) {
        if (x < mapX || x >= mapX + mapSize || y < mapY || y >= mapY + mapSize) return -1;
        int row = edge() + (y - mapY) * side() / mapSize;
        int col = edge() + (x - mapX) * side() / mapSize;
        return row * TerritoryAtlas.SIDE + col;
    }

    private void chartDetails(NBTTagCompound marker, int region) {
        int x = mapX + mapSize + 9, y = bodyY + 6;
        int width = bodyX + bodyW - 7 - x, key = bodyY + bodyH - 49;
        if (marker != null) {
            y = lines(site(marker.getString("Type")), x, y, width, key, FieldMenuStyle.GOLD);
            y = lines(text("controller", marker.getString("Controller")), x, y + 2, width, key, FieldMenuStyle.INK);
            if (marker.getBoolean("Contested")) lines(text("contested"), x, y, width, key, FieldMenuStyle.RED);
        } else if (region == 0) lines(text("unknown"), x, y, width, key, FieldMenuStyle.MUTED);
        else {
            NBTTagCompound label = regions.getCompoundTagAt(region - 1);
            int[] p = label.getIntArray("Coordinates");
            String climate = text("climate." + label.getString("Climate"));
            y = lines(text("region", climate, p[0], p[1]), x, y, width, key, FieldMenuStyle.GOLD);
            y = lines(text("controller", label.getString("Controller")), x, y + 2, width, key, FieldMenuStyle.INK);
            String origin = factionName(label.getString("Civilization"));
            if (!origin.isEmpty()) y = lines(text("origin", origin), x, y, width, key, FieldMenuStyle.MUTED);
            if (label.getBoolean("Contested")) y = lines(text("contested"), x, y, width, key, FieldMenuStyle.RED);
            NBTTagList influence = label.getTagList("Influence", 10);
            for (int i = 0; i < Math.min(3, influence.tagCount()) && y + 10 < key; i++) {
                NBTTagCompound power = influence.getCompoundTagAt(i);
                y = lines(text("influence", power.getString("Name"), power.getInteger("Score")), x, y, width, key, FieldMenuStyle.MUTED);
            }
        }
        drawRect(x, key - 4, x + width, key - 3, FieldMenuStyle.LINE);
        icon(x + 3, key + 3, true, 0xFFE6D5A2);
        legend("settlement", x, key);
        icon(x + 3, key + 14, false, 0xFFE6D5A2);
        legend("installation", x, key + 11);
        drawRect(x + 1, key + 24, x + 5, key + 28, UNCHARTED);
        legend("frontier", x, key + 22);
        drawRect(x + 1, key + 35, x + 5, key + 39, 0xFFFFCB70);
        legend("contested", x, key + 33);
    }

    private void legend(String key, int x, int y) {
        fontRendererObj.drawString(text(key), x + 11, y, FieldMenuStyle.MUTED);
    }

    private static int pigment(int color) {
        int rgb = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            rgb |= (((color >> shift & 255) * 3 + (CHART >> shift & 255)) / 4) << shift;
        }
        return rgb | 0xFF000000;
    }

    private void icon(int x, int y, boolean settlement, int color) {
        drawRect(x - 3, y - 3, x + 4, y + 4, GRAPHITE);
        if (settlement) drawRect(x - 2, y - 2, x + 3, y + 3, color);
        else {
            drawRect(x - 2, y, x + 3, y + 1, color);
            drawRect(x, y - 2, x + 1, y + 3, color);
        }
    }

    private int rosterWidth() { return Math.min(150, bodyW * 2 / 5); }
    private int rosterRows() { return Math.max(1, (bodyH - 8) / 15); }

    private void drawDirectory() {
        if (factions.tagCount() == 0) return;
        int y = bodyY + 4, w = rosterWidth();
        for (int i = legendOffset; i < Math.min(factions.tagCount(), legendOffset + rosterRows()); i++) {
            NBTTagCompound faction = factions.getCompoundTagAt(i);
            int rowY = y + (i - legendOffset) * 15;
            drawRect(bodyX + 5, rowY, bodyX + w, rowY + 14, i == selection ? 0xFF514D3B : 0xFF333732);
            FactionInsignia.fromKey(faction.getString("Insignia")).draw(bodyX + 7, rowY + 2, faction.getInteger("Color"));
            String name = faction.getString("Name");
            if (fontRendererObj.getStringWidth(name) > w - 22) {
                name = fontRendererObj.trimStringToWidth(name, w - 22 - fontRendererObj.getStringWidth("...")) + "...";
            }
            fontRendererObj.drawString(name, bodyX + 21, rowY + 4, i == selection ? FieldMenuStyle.GOLD : FieldMenuStyle.INK);
        }
        int detailX = bodyX + w + 8, detailW = bodyW - w - 15;
        NBTTagCompound faction = factions.getCompoundTagAt(Math.min(selection, factions.tagCount() - 1));
        int at = lines(faction.getString("Name"), detailX, y + 2, detailW, bodyY + bodyH, FieldMenuStyle.GOLD);
        at = lines(text("standing", faction.getString("Standing"), faction.getInteger("Score")),
                detailX, at, detailW, bodyY + bodyH, FieldMenuStyle.INK);
        List<String> details = dossier(faction, detailW);
        int visible = Math.max(1, (bodyY + bodyH - at - 8) / 10);
        detailOffset = Math.min(detailOffset, Math.max(0, details.size() - visible));
        for (int i = detailOffset; i < Math.min(details.size(), detailOffset + visible); i++) {
            fontRendererObj.drawString(details.get(i), detailX, at + 4 + (i - detailOffset) * 10, FieldMenuStyle.INK);
        }
        if (detailOffset + visible < details.size()) fontRendererObj.drawString("v", bodyX + bodyW - 11, bodyY + bodyH - 12, FieldMenuStyle.GOLD);
    }

    @SuppressWarnings("unchecked")
    private List<String> dossier(NBTTagCompound row, int width) {
        List<String> details = new ArrayList<>();
        for (String line : new String[]{text(row.getBoolean("Trade") ? "trade" : "trade_closed"),
                text(row.getInteger("Tier") > 0 ? "recruitment" : "recruitment_closed", row.getInteger("Tier")),
                "", row.getString("Lore"), "", row.getString("Doctrine"), row.getString("Architecture")}) {
            if (line.isEmpty()) details.add("");
            else details.addAll(fontRendererObj.listFormattedStringToWidth(line, width));
        }
        NBTTagList diplomacy = row.getTagList("Diplomacy", 10);
        details.add("");
        for (int i = 0; i < diplomacy.tagCount(); i++) {
            NBTTagCompound treaty = diplomacy.getCompoundTagAt(i);
            details.addAll(fontRendererObj.listFormattedStringToWidth(text("relation", treaty.getString("Name"),
                    text(treaty.getString("State"))), width));
        }
        return details;
    }

    private void drawOutpost() {
        int x = bodyX + 11, y = bodyY + 8, w = bodyW - 22, bottom = bodyY + bodyH - 30;
        if (outpost.getString("Id").isEmpty()) {
            lines(text("no_outpost"), x, y, w, bottom, FieldMenuStyle.INK);
            return;
        }
        boolean contested = outpost.getString("State").equals("CONTESTED");
        y = lines(site(outpost.getString("Type")), x, y, w, bottom, FieldMenuStyle.GOLD);
        drawRect(x, y + 2, x + 6, y + 8, outpost.getInteger("Color") | 0xFF000000);
        y = lines(text("controller", outpost.getString("Faction")), x + 11, y + 1, w - 11, bottom, FieldMenuStyle.INK);
        String original = outpost.getString("Civilization");
        if (!original.isEmpty()) y = lines(text("origin", original), x, y, w, bottom, FieldMenuStyle.MUTED);
        y = lines(text("stations", outpost.getInteger("TraderStations")), x, y, w, bottom, FieldMenuStyle.MUTED) + 6;
        if (contested) {
            int step = Math.max(1, outpost.getInteger("PhaseTicks"));
            int progress = outpost.getInteger("CaptureTicks");
            boolean raising = progress >= step;
            int stageProgress = Math.min(100, (raising ? progress - step : progress) * 100 / step);
            y = lines(text(raising ? "raising" : "lowering", stageProgress), x, y, w, bottom, FieldMenuStyle.GOLD);
            int mid = x + w / 2;
            drawRect(x, y + 1, x + w, y + 8, 0xFF121411);
            int lowered = Math.min(step, progress) * (w / 2 - 1) / step;
            int raised = Math.max(0, progress - step) * (w / 2 - 1) / step;
            drawRect(x, y + 2, x + lowered, y + 7, LOWER);
            drawRect(mid + 1, y + 2, mid + 1 + raised, y + 7, RAISE);
            drawRect(mid, y + 1, mid + 1, y + 8, FieldMenuStyle.GOLD);
            int speed = outpost.getInteger("CapturePressure");
            y = lines(speed <= 0 ? text("blocked") : text("pressure", speed), x, y + 11, w, bottom,
                    speed <= 0 ? FieldMenuStyle.RED : RAISE);
        } else {
            y = lines(text(outpost.getBoolean("Claim") ? "capture_ready" : "station_secured"), x, y, w, bottom, FieldMenuStyle.INK);
        }
        if (!feedback.isEmpty() && tick < feedbackUntil && y < bottom) {
            lines(I18n.format("gvc.military.result." + feedback), x, y + 3, w, bottom, FieldMenuStyle.GOLD);
        }
    }

    private String factionName(String id) {
        for (int i = 0; i < factions.tagCount(); i++) {
            NBTTagCompound row = factions.getCompoundTagAt(i);
            if (id.equals(row.getString("Id"))) return row.getString("Name");
        }
        return id;
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        if (button != 0) return;
        if (page == DIRECTORY && x >= bodyX && x < bodyX + rosterWidth() && y >= bodyY + 4 && y < bodyY + bodyH - 3) {
            int clicked = legendOffset + (y - bodyY - 4) / 15;
            if (clicked < factions.tagCount() && clicked < legendOffset + rosterRows()) {
                selection = clicked;
                detailOffset = 0;
            }
        } else if (page == ATLAS && !(x >= mapX + mapSize - 38 && y >= mapY + mapSize - 16)) {
            int index = indexAt(x, y);
            if (index >= 0) {
                selectionX = index % TerritoryAtlas.SIDE;
                selectionZ = index / TerritoryAtlas.SIDE;
            }
        }
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int delta = wheel > 0 ? -1 : 1;
        if (page == ATLAS) zoom(-delta);
        else if (page == DIRECTORY && x < bodyX + rosterWidth()) {
            legendOffset = Math.max(0, Math.min(factions.tagCount() - rosterRows(), legendOffset + delta));
        } else if (page == DIRECTORY) detailOffset = Math.max(0, detailOffset + delta * 3);
    }

    private int lines(String content, int x, int y, int width, int limit, int color) {
        for (Object line : fontRendererObj.listFormattedStringToWidth(content, Math.max(1, width))) {
            if (y + 8 > limit) break;
            fontRendererObj.drawString((String)line, x, y, color);
            y += 10;
        }
        return y;
    }

    private static String site(String id) { return I18n.format("gvc.military.gui.site." + id); }
    private static String text(String key, Object... values) { return I18n.format("gvc.atlas." + key, values); }
}
