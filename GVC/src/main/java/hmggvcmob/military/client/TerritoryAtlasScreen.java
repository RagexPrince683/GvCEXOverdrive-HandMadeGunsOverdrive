package hmggvcmob.military.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import hmggvcmob.military.MilitaryNetwork;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import java.util.Locale;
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
    private static final int SITES = TerritoryAtlas.OUTPOST_PAGE, ALIGNMENT = TerritoryAtlas.ALIGNMENT_PAGE;
    private static final int REGIONS = TerritoryAtlas.REGIONS_PAGE, SETTLEMENTS = TerritoryAtlas.SETTLEMENTS_PAGE;
    private static final int[] PAGES = {ALIGNMENT, DIRECTORY, REGIONS, SETTLEMENTS, SITES, ATLAS};
    private static final String[] TABS = {"alignment", "factions", "regions", "settlements", "sites", "map"};
    private static final int CHART = 0xFFCEC3A4, UNCHARTED = 0xFFAEA487, GRAPHITE = 0xFF37372D;
    private static final int LOWER = 0xFFC77D58, RAISE = 0xFF95AE79;
    private static final int START = 10, CANCEL = 11, ZOOM_IN = 12, ZOOM_OUT = 13, RENOUNCE = 14;
    private NBTTagCompound data, outpost;
    private int[] tiles, flags;
    private NBTTagList regions, landmarks, factions;
    private final List<NBTTagCompound> locations = new ArrayList<>();
    private int locationOffset, locationSelection;
    private boolean confirmRenounce;
    private int tick, page, selection, legendOffset, detailOffset, zoom, selectionX = -1, selectionZ = -1;
    private int left, top, frameWidth, frameHeight, bodyX, bodyY, bodyW, bodyH, mapSize, mapX, mapY;
    private int feedbackUntil;
    private String feedback = "";

    private TerritoryAtlasScreen(NBTTagCompound initial, int page) {
        this.page = page;
        accept(initial);
    }

    public static void register() {
        OpenKey key = new OpenKey();
        ClientRegistry.registerKeyBinding(key.binding);
        FMLCommonHandler.instance().bus().register(key);
    }

    public static final class OpenKey {
        private final KeyBinding binding = new KeyBinding("gvc.atlas.key", Keyboard.KEY_M, "gvc.army.key.category");

        @SubscribeEvent public void open(InputEvent.KeyInputEvent event) {
            if (binding.isPressed() && Minecraft.getMinecraft().currentScreen == null) {
                MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_OPEN, ALIGNMENT);
            }
        }
    }

    public static void receive(Minecraft client, NBTTagCompound update) {
        if (update == null) return;
        int page = update.getInteger("OpenPage");
        if (page >= 0 && page <= SETTLEMENTS) client.displayGuiScreen(new TerritoryAtlasScreen(update, page));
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
        updateLocations();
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
        int tabTextWidth = 0;
        for (String tab : TABS) tabTextWidth += fontRendererObj.getStringWidth(text(tab)) + 12;
        int tabsPerRow = bodyW >= tabTextWidth + 15 ? 6 : 3;
        if (tabsPerRow == 3) {
            bodyY += 18;
            bodyH -= 18;
            mapY += 18;
            mapSize = Math.min(mapSize, bodyH - 11);
        }
        int tabWidth = (bodyW - (tabsPerRow - 1) * 3) / tabsPerRow;
        int nextX = bodyX;
        for (int i = 0; i < PAGES.length; i++) {
            if (i % tabsPerRow == 0) nextX = bodyX;
            int size = tabsPerRow == 3 ? tabWidth : fontRendererObj.getStringWidth(text(TABS[i])) + 12 + (bodyW - tabTextWidth - 15) / 6;
            tab(PAGES[i], nextX, top + 31 + i / tabsPerRow * 18, size, TABS[i]);
            nextX += size + 3;
        }
        buttonList.add(new FieldMenuStyle.Button(RENOUNCE, bodyX + bodyW - 92, bodyY + bodyH - 20, 86, 15,
                text(confirmRenounce ? "confirm_renounce" : "renounce")));
        int actionX = bodyX + rosterWidth() + 8, actionW = (bodyX + bodyW - 8 - actionX - 3) / 2;
        buttonList.add(new FieldMenuStyle.Button(START, actionX, bodyY + bodyH - 23, actionW, 17, text("start")));
        buttonList.add(new FieldMenuStyle.Button(CANCEL, actionX + actionW + 3, bodyY + bodyH - 23, actionW, 17, text("cancel")));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_OUT, mapX + mapSize - 38, mapY + mapSize - 16, 17, 14, "-"));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_IN, mapX + mapSize - 19, mapY + mapSize - 16, 17, 14, "+"));
        updateButtons();
    }

    private void tab(int id, int x, int y, int size, String name) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, x, y, size, 16, text(name));
        button.selected = id == page;
        button.enabled = !button.selected;
        buttonList.add(button);
    }

    private void updateButtons() {
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton)entry;
            if (button.id == START || button.id == CANCEL) {
                button.visible = localSelected();
                button.enabled = outpost.getBoolean(button.id == START ? "Claim" : "Neutralize");
            } else if (button.id == ZOOM_IN || button.id == ZOOM_OUT) {
                button.visible = page == ATLAS && data.getBoolean("HasAtlas") && tiles.length > 0;
                button.enabled = button.id == ZOOM_IN ? zoom < 2 : zoom > 0;
            } else if (button.id == RENOUNCE) {
                button.visible = page == ALIGNMENT && !data.getString("Allegiance").isEmpty();
                button.enabled = data.getLong("AllegianceWait") == 0;
            }
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id <= SETTLEMENTS) {
            page = button.id;
            detailOffset = locationOffset = locationSelection = 0;
            confirmRenounce = false;
            updateLocations();
            initGui();
        } else if (button.id == RENOUNCE) {
            if (confirmRenounce) MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_RENOUNCE, 0);
            confirmRenounce = !confirmRenounce;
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
        if (tick % (page == SITES || page == SETTLEMENTS || page == ALIGNMENT ? 20 : 100) == 0) {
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
        else if (page == DIRECTORY || page == ALIGNMENT) drawDirectory();
        else drawLocations();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int side() { return TerritoryAtlas.SIDE - zoom * 4; }
    private int edge() { return zoom * 2; }
    private int cell(int axis) { return axis * mapSize / side(); }

    private void drawChart(int mouseX, int mouseY) {
        if (!data.getBoolean("HasAtlas") || tiles.length == 0 || data.getInteger("Scale") <= 0) {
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
        if (page == ALIGNMENT) {
            drawAlignment(faction, detailX, y, detailW);
            return;
        }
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
                text("civilian_policy", text("policy." + row.getString("CivilianPolicy").toLowerCase(Locale.ROOT))),
                text("civilian_policy." + row.getString("CivilianPolicy").toLowerCase(Locale.ROOT)),
                "", row.getString("Description"), row.getString("Lore"), "", row.getString("Doctrine"), row.getString("Architecture")}) {
            if (line.isEmpty()) details.add("");
            else details.addAll(fontRendererObj.listFormattedStringToWidth(line, width));
        }
        NBTTagList equipment = row.getTagList("VehicleCategories", 10);
        if (equipment.tagCount() > 0) details.add("");
        for (int i = 0; i < equipment.tagCount(); i++) {
            NBTTagCompound group = equipment.getCompoundTagAt(i);
            String category = net.minecraft.client.resources.I18n.format("gvc.vehicle.category." + group.getString("Category"));
            details.addAll(fontRendererObj.listFormattedStringToWidth(text("vehicle_variants", category, group.getInteger("Variants")), width));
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

    private void drawOutpost(int x, int y, int w, int bottom) {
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

    private void drawAlignment(NBTTagCompound faction, int x, int y, int w) {
        int score = faction.getInteger("Score");
        int primary = faction.getInteger("Color") | 0xFF000000;
        int trim = faction.getInteger("Accent") | 0xFF000000;
        int secondary = faction.getInteger("Secondary") | 0xFF000000;
        int nameX = x + 33;
        drawRect(x, y, x + w, y + 65, trim);
        drawRect(x + 1, y + 1, x + w - 1, y + 64, secondary);
        drawRect(x + 4, y + 4, x + 29, y + 32, primary);
        drawRect(x + 5, y + 5, x + 28, y + 31, 0xFF222624);
        GL11.glPushMatrix();
        GL11.glTranslatef(x + 6, y + 7, 0);
        GL11.glScalef(2, 2, 1);
        FactionInsignia.fromKey(faction.getString("Insignia")).draw(0, 0, primary);
        GL11.glPopMatrix();
        fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(faction.getString("Name"), w - 38),
                nameX, y + 6, FieldMenuStyle.INK);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(faction.getString("Standing"), w - 39),
                nameX, y + 20, trim);
        String state = text(score < 0 ? "negative" : score > 0 ? "positive" : "neutral");
        fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(state + "  " + signed(score), w - 14),
                x + 7, y + 35, score < 0 ? FieldMenuStyle.RED : FieldMenuStyle.INK);
        int left = x + 8, right = x + w - 8, center = (left + right) / 2, trackY = y + 49;
        drawRect(left, trackY, right, trackY + 7, GRAPHITE);
        int mark = meterPosition(center, right - center - 1, score);
        if (score < 0) drawRect(mark, trackY + 1, center, trackY + 6, LOWER);
        if (score > 0) drawRect(center, trackY + 1, mark, trackY + 6, primary);
        drawRect(center, trackY - 1, center + 1, trackY + 8, FieldMenuStyle.INK);
        drawRect(mark, trackY - 1, mark + 2, trackY + 8, trim);
        int next = faction.getInteger("Next");
        if (next > score) {
            int threshold = meterPosition(center, right - center - 1, next);
            drawRect(threshold, trackY + 8, threshold + 1, trackY + 12, trim);
        }
        NBTTagCompound change = MilitaryReputationHud.recentChange(faction.getString("Id"));
        boolean permanent = faction.getBoolean("Permanent");
        boolean pledged = faction.getString("Id").equals(data.getString("Allegiance"));
        List<String> info = new ArrayList<>();
        if (pledged) info.add(text("pledged_here"));
        if (change.hasKey("Delta")) info.add(text("recent", signed(change.getInteger("Delta"))));
        if (permanent) info.add(text("permanent"));
        else {
            if (next > score) info.add(text("next_standing", signed(next)));
            info.add(text("trade_threshold", signed(faction.getInteger("TradeRequired"))));
            info.add(text("recruit_threshold", faction.getInteger("Tier"), signed(faction.getInteger("RecruitRequired"))));
            if (faction.getBoolean("Pledging")) info.add(text("pledge_threshold", signed(faction.getInteger("PledgeRequired"))));
            if (faction.getInteger("Discount") > 0) info.add(text("discount", faction.getInteger("Discount")));
        }
        int bottom = bodyY + bodyH - (data.getString("Allegiance").isEmpty() ? 5 : 24);
        if (!feedback.isEmpty() && tick < feedbackUntil) info.add(I18n.format("gvc.military.result." + feedback));
        drawDetail(info, x + 2, y + 71, w - 4, bottom);
    }

    private static int meterPosition(int center, int halfWidth, int score) {
        return center + Integer.signum(score) * (int)Math.round(halfWidth * Math.min(1,
                Math.log1p(Math.abs((double)score)) / Math.log1p(10000)));
    }

    private static String signed(int score) { return score > 0 ? "+" + score : Integer.toString(score); }

    private void updateLocations() {
        String selected = locationSelection < locations.size() ? locations.get(locationSelection).getString("Id") : "";
        locations.clear();
        if (page != SITES && page != SETTLEMENTS) return;
        boolean settlement = page == SETTLEMENTS;
        if (!outpost.getString("Id").isEmpty() && settlement == "SETTLEMENT".equals(outpost.getString("Classification"))) {
            locations.add(outpost);
        }
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound row = landmarks.getCompoundTagAt(i);
            if (row.getBoolean("Civilian") == settlement && !outpost.getString("Id").equals(row.getString("Id"))) locations.add(row);
        }
        locationSelection = Math.max(0, Math.min(locationSelection, locations.size() - 1));
        if (!selected.isEmpty()) for (int i = 0; i < locations.size(); i++) {
            if (selected.equals(locations.get(i).getString("Id"))) {
                locationSelection = i;
                break;
            }
        }
    }

    private boolean localSelected() {
        return (page == SITES || page == SETTLEMENTS) && locationSelection < locations.size()
                && locations.get(locationSelection) == outpost;
    }

    private int locationCount() { return page == REGIONS ? regions.tagCount() : locations.size(); }

    private void drawLocations() {
        int listWidth = rosterWidth(), detailX = bodyX + listWidth + 8, detailW = bodyW - listWidth - 14;
        int y = bodyY + 5, bottom = bodyY + bodyH - 5;
        if (locationCount() == 0) {
            lines(text(page == REGIONS ? "no_regions" : page == SETTLEMENTS ? "no_settlements" : "no_sites"),
                    bodyX + 10, y + 5, bodyW - 20, bottom, FieldMenuStyle.INK);
            return;
        }
        locationOffset = Math.max(0, Math.min(locationOffset, locationCount() - rosterRows()));
        for (int i = locationOffset; i < Math.min(locationCount(), locationOffset + rosterRows()); i++) {
            NBTTagCompound row = page == REGIONS ? regions.getCompoundTagAt(i) : locations.get(i);
            int rowY = y + (i - locationOffset) * 15;
            drawRect(bodyX + 5, rowY, bodyX + listWidth, rowY + 14, i == locationSelection ? 0xFF514D3B : 0xFF333732);
            drawRect(bodyX + 8, rowY + 4, bodyX + 13, rowY + 10, row.getInteger("Color") | 0xFF000000);
            String title = page == REGIONS ? regionName(row) : site(row.getString("Type"));
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(title, listWidth - 21), bodyX + 17, rowY + 3,
                    i == locationSelection ? FieldMenuStyle.GOLD : FieldMenuStyle.INK);
        }
        if (localSelected()) {
            drawOutpost(detailX, y + 2, detailW, bottom - 23);
            return;
        }
        NBTTagCompound row = page == REGIONS ? regions.getCompoundTagAt(Math.min(locationSelection, regions.tagCount() - 1))
                : locations.get(locationSelection);
        List<String> detail = new ArrayList<>();
        detail.add(page == REGIONS ? regionName(row) : site(row.getString("Type")));
        detail.add(text("controller", row.getString("Controller")));
        if (row.getBoolean("Contested")) detail.add(text("contested"));
        String founding = factionName(row.getString("Civilization"));
        if (!founding.isEmpty()) detail.add(text("origin", founding));
        if (page == REGIONS) {
            NBTTagList influence = row.getTagList("Influence", 10);
            for (int i = 0; i < influence.tagCount(); i++) {
                NBTTagCompound power = influence.getCompoundTagAt(i);
                detail.add(text("influence", power.getString("Name"), power.getInteger("Score")));
            }
        } else {
            detail.add(text("coordinates", row.getInteger("X") + data.getInteger("OriginX"), row.getInteger("Z") + data.getInteger("OriginZ")));
            detail.add(text("stations", row.getInteger("Services")));
        }
        drawDetail(detail, detailX, y + 2, detailW, bottom);
    }

    private String regionName(NBTTagCompound row) {
        int[] coords = row.getIntArray("Coordinates");
        return text("region", text("climate." + row.getString("Climate")), coords[0], coords[1]);
    }

    @SuppressWarnings("unchecked")
    private void drawDetail(List<String> paragraphs, int x, int y, int width, int bottom) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : paragraphs) lines.addAll(fontRendererObj.listFormattedStringToWidth(paragraph, width));
        int visible = Math.max(0, (bottom - y) / 10);
        detailOffset = Math.min(detailOffset, Math.max(0, lines.size() - visible));
        for (int i = detailOffset; i < Math.min(lines.size(), detailOffset + visible); i++) {
            fontRendererObj.drawString(lines.get(i), x, y + (i - detailOffset) * 10, FieldMenuStyle.INK);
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
        if ((page == DIRECTORY || page == ALIGNMENT) && x >= bodyX && x < bodyX + rosterWidth()
                && y >= bodyY + 4 && y < bodyY + bodyH - 3) {
            int clicked = legendOffset + (y - bodyY - 4) / 15;
            if (clicked < factions.tagCount() && clicked < legendOffset + rosterRows()) {
                selection = clicked;
                detailOffset = 0;
            }
        } else if (page != ATLAS && page != DIRECTORY && page != ALIGNMENT && x >= bodyX && x < bodyX + rosterWidth()
                && y >= bodyY + 5 && y < bodyY + bodyH - 3) {
            int clicked = locationOffset + (y - bodyY - 5) / 15;
            if (clicked < locationCount() && clicked < locationOffset + rosterRows()) {
                detailOffset = 0;
                locationSelection = clicked;
                updateButtons();
            }
        } else if (page == ATLAS && data.getBoolean("HasAtlas") && !(x >= mapX + mapSize - 38 && y >= mapY + mapSize - 16)) {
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
        if (page == ATLAS && data.getBoolean("HasAtlas")) zoom(-delta);
        else if (page != ATLAS && x < bodyX + rosterWidth()) {
            if (page == DIRECTORY || page == ALIGNMENT) {
                legendOffset = Math.max(0, Math.min(factions.tagCount() - rosterRows(), legendOffset + delta));
            } else locationOffset = Math.max(0, Math.min(locationCount() - rosterRows(), locationOffset + delta));
        } else if (page != ATLAS) detailOffset = Math.max(0, detailOffset + delta * 3);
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
