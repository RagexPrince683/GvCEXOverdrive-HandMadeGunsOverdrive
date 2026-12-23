package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.PoliticalGeometry;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import java.util.Locale;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.lang.ref.WeakReference;

public final class TerritoryAtlasScreen extends GvcoDestinationScreen {
    private static final int ATLAS = TerritoryAtlas.TERRITORY_PAGE, DIRECTORY = TerritoryAtlas.DIRECTORY_PAGE;
    private static final int SITES = TerritoryAtlas.OUTPOST_PAGE, ALIGNMENT = TerritoryAtlas.ALIGNMENT_PAGE;
    private static final int REGIONS = TerritoryAtlas.REGIONS_PAGE, SETTLEMENTS = TerritoryAtlas.SETTLEMENTS_PAGE;
    private static final int[] PAGES = {ALIGNMENT, DIRECTORY, REGIONS, SETTLEMENTS, ATLAS};
    private static final String[] TABS = {"alignment", "factions", "regions", "settlements", "map"};
    private static final int FINANCE = 27, TRANSFERS = 28, PORTFOLIO = 30;
    private static final int[] CATALOG_PAGES = {SETTLEMENTS, FINANCE, ATLAS};
    private static final String[] CATALOG_TABS = {"settlements", "finance", "map"};
    private static final int CHART = 0xFF262E32, UNCHARTED = 0xFF22292D, GRAPHITE = 0xFF161C1F;
    private static final int LOWER = 0xFFC77D58, RAISE = 0xFF95AE79;
    private static final int START = 10, CANCEL = 11, ZOOM_IN = 12, ZOOM_OUT = 13, RENOUNCE = 14;
    private static final int CENTER = 15, TRAVEL = 16, MAP_ASSAULT = 24, FACTION_OFFICE = 29;
    private static final int LAYERS = 18, MAP_LEGEND = 19, LOCATE = 20, FACTION_FILTER = 21, KIND_FILTER = 22,
            SORT = 25, SITE_TRAVEL = 26;
    private static WeakReference<WorldClient> cachedWorld = new WeakReference<>(null);
    private static TerritoryAtlasScreen atlasView, settlementView;
    private final boolean settlementEntry;
    private NBTTagCompound data;
    private GuiTextField search;
    private String query = "", confirmCapture = "";
    private int factionFilter, kindFilter, sort, portfolioFilter, chartOffset;
    private final List<String> ownerFilters = new ArrayList<>(), kindFilters = new ArrayList<>();
    private boolean showLegend, showLayers;
    private static final int[] MAP_SPANS = {1408, 1024, 704, 448, 256, 128};
    private static final AtlasLayers.Layer[] CHOICES = {AtlasLayers.Layer.TERRAIN, AtlasLayers.Layer.POLITICS,
            AtlasLayers.Layer.HISTORY, AtlasLayers.Layer.REGIONS, AtlasLayers.Layer.STATUS,
            AtlasLayers.Layer.SETTLEMENTS, AtlasLayers.Layer.MILITARY, AtlasLayers.Layer.TRAVEL};
    private static final EnumSet<AtlasLayers.Layer> VISIBLE = EnumSet.of(AtlasLayers.Layer.TERRAIN,
            AtlasLayers.Layer.POLITICS, AtlasLayers.Layer.REGIONS, AtlasLayers.Layer.STATUS,
            AtlasLayers.Layer.SETTLEMENTS, AtlasLayers.Layer.MILITARY, AtlasLayers.Layer.TRAVEL);
    private static final String[] POLITICAL_LEGEND = {"legend.authority", "legend.homeland", "legend.district",
            "legend.local_control", "legend.occupied", "legend.contested", "legend_nomansland", "legend.hub",
            "legend_sieges", "legend_travel", "legend_terrain"};
    private static final int[] POLITICAL_KEYS = {0xFF9FB697, 0xFFC7B58E, 0xFF747667, 0xFFE9CE89,
            AtlasLayers.OCCUPATION, AtlasLayers.CONFLICT, AtlasLayers.FRONTIER, FieldMenuStyle.GOLD,
            0xFFF5A257, 0xFF87C38F, 0xFF697D7D};
    private final AtlasLayers mapLayers = new AtlasLayers();
    private final AtlasLabels labels = new AtlasLabels();
    private final List<NBTTagCompound> markers = new ArrayList<>(), orderedLandmarks = new ArrayList<>();
    private int[] tiles, flags, control, localControl;
    private NBTTagList regions, territories, landmarks, factions, influenceFactions;
    private final List<NBTTagCompound> locations = new ArrayList<>();
    private int locationOffset, locationSelection;
    private int tick, page, selection, legendOffset, detailOffset, zoom = 2, snapshotTick;
    private int left, top, frameWidth, frameHeight, bodyX, bodyY, bodyW, bodyH, mapSize, mapHeight, mapX, mapY;
    private int dragStartX, dragStartY, requestedX, requestedZ;
    private double viewX, viewZ, dragViewX, dragViewZ;
    private boolean draggingMap, movedMap;
    private String destination = "", selectedRegion = "";
    private int feedbackUntil;
    private String feedback = "";

    private TerritoryAtlasScreen(NBTTagCompound initial, int page) {
        settlementEntry = page == SETTLEMENTS || page == SITES;
        this.page = page == SITES ? SETTLEMENTS : page;
        accept(initial);
    }

    public static void register() { JourneyMapIntegration.register(); }

    static void open(int page) {
        MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_OPEN, page);
    }

    public static void receive(Minecraft client, NBTTagCompound update) {
        if (update == null || client.theWorld == null || update.getInteger("Dimension") != client.theWorld.provider.dimensionId) return;
        int page = update.getInteger("OpenPage");
        if (page == -2) {
            JourneyMapIntegration.accept(update);
            return;
        }
        if (page >= 0 && page <= SETTLEMENTS) {
            if (cachedWorld.get() != client.theWorld) {
                cachedWorld = new WeakReference<>(client.theWorld);
                atlasView = settlementView = null;
            }
            TerritoryAtlasScreen view = page == ATLAS ? atlasView : page == SETTLEMENTS ? settlementView : null;
            if (view == null || !update.getString("FocusSite").isEmpty()) view = new TerritoryAtlasScreen(update, page);
            else view.accept(update);
            if (page == ATLAS) atlasView = view;
            if (page == SETTLEMENTS) settlementView = view;
            if (client.currentScreen != view) client.displayGuiScreen(view);
            if (view.page == ATLAS) view.requestCenter();
        }
        else if (client.currentScreen instanceof TerritoryAtlasScreen) ((TerritoryAtlasScreen)client.currentScreen).accept(update);
    }

    private void accept(NBTTagCompound update) {
        if (data == null || "travel_arrived".equals(update.getString("Result"))) {
            viewX = update.getInteger("OriginX") + update.getInteger("PlayerX");
            viewZ = update.getInteger("OriginZ") + update.getInteger("PlayerZ");
            requestedX = (int)viewX;
            requestedZ = (int)viewZ;
        }
        mapLayers.accept(update);
        String current = update.getString("CurrentSettlement");
        boolean entered = !current.isEmpty() && (data == null || !current.equals(data.getString("CurrentSettlement")));
        data = update;
        snapshotTick = tick;
        tiles = update.getIntArray("Tiles");
        flags = update.getIntArray("Flags");
        influenceFactions = update.getTagList("InfluenceFactions", 10);
        control = update.getIntArray("Control");
        localControl = update.getIntArray("LocalControl");
        regions = update.getTagList("Regions", 10);
        territories = update.getTagList("Territories", 10);
        landmarks = update.getTagList("Landmarks", 10);
        orderedLandmarks.clear();
        for (int index = 0; index < landmarks.tagCount(); index++) orderedLandmarks.add(landmarks.getCompoundTagAt(index));
        orderedLandmarks.sort(java.util.Comparator.comparingInt(TerritoryAtlasScreen::markerPriority));
        if (page == REGIONS && !selectedRegion.isEmpty()) {
            for (int index = 0; index < regions.tagCount(); index++) {
                if (selectedRegion.equals(regions.getCompoundTagAt(index).getString("Key"))) {
                    locationSelection = index;
                    break;
                }
            }
        }
        factions = update.getTagList("Factions", 10);
        updateLocations();
        if (catalog() && entered && update.getString("FocusSite").isEmpty()) locationSelection = locationOffset = detailOffset = 0;
        if (update.hasKey("Result")) {
            feedback = update.getString("Result");
            feedbackUntil = tick + 120;
        }
        updateButtons();
    }

    @Override public void initGui() {
        frameWidth = width - Math.max(10, width / 35);
        frameHeight = height - Math.max(10, height / 30);
        left = (width - frameWidth) / 2;
        top = (height - frameHeight) / 2;
        bodyX = left + 10;
        bodyY = top + 47;
        bodyW = frameWidth - 20;
        bodyH = frameHeight - 58;
        int sidebar = Math.min(198, Math.max(103, bodyW / 4));
        mapSize = Math.max(56, bodyW - sidebar - 15);
        mapX = bodyX + 6;
        mapY = bodyY + 5;
        buttonList.clear();
        addMenuButton(left + frameWidth - 59, top + 5, 51);
        if (!settlementEntry) buttonList.add(new FieldMenuStyle.Button(FACTION_OFFICE, left + frameWidth - 135,
                top + 5, 73, 16, I18n.format("gvc.faction.office.title")));
        String[] tabs = settlementEntry ? CATALOG_TABS : TABS;
        int[] pages = settlementEntry ? CATALOG_PAGES : PAGES;
        int tabTextWidth = 0;
        for (String tab : tabs) tabTextWidth += fontRendererObj.getStringWidth(text(tab)) + 12;
        boolean wraps = tabs.length > 3 && bodyW < tabTextWidth + 12;
        int tabsPerRow = wraps ? 3 : tabs.length;
        if (wraps) {
            bodyY += 18;
            bodyH -= 18;
            mapY += 18;
        }
        int tabWidth = (bodyW - (tabsPerRow - 1) * 3) / tabsPerRow;
        int nextX = bodyX;
        for (int i = 0; i < pages.length; i++) {
            if (i % tabsPerRow == 0) nextX = bodyX;
            int size = wraps ? tabWidth : fontRendererObj.getStringWidth(text(tabs[i])) + 12 + (bodyW - tabTextWidth - 12) / tabs.length;
            tab(pages[i], nextX, top + 28 + i / tabsPerRow * 18, size, tabs[i]);
            nextX += size + 3;
        }
        buttonList.add(new FieldMenuStyle.Button(RENOUNCE, bodyX + bodyW - 92, bodyY + bodyH - 20, 86, 15,
                I18n.format("gvc.faction.office.service")));
        int actionX = bodyX + catalogWidth() + 8, actionW = (bodyX + bodyW - 8 - actionX - 3) / 2;
        search = new GuiTextField(fontRendererObj, bodyX + 8, bodyY + 6, bodyW - 16, 15);
        search.setMaxStringLength(64);
        search.setText(query);
        int[] filterButtons = {PORTFOLIO, FACTION_FILTER, KIND_FILTER, SORT};
        int filters = (bodyW - 12) / filterButtons.length;
        for (int i = 0; i < filterButtons.length; i++) buttonList.add(new FieldMenuStyle.Button(filterButtons[i], bodyX + 6 + i * filters,
                bodyY + 25, filters - 2, 15, ""));
        int catalogAction = (catalogWidth() - 13) / 2;
        buttonList.add(new FieldMenuStyle.Button(LOCATE, bodyX + 7, bodyY + bodyH - 23, catalogAction, 17, text("map")));
        buttonList.add(new FieldMenuStyle.Button(SITE_TRAVEL, bodyX + 10 + catalogAction, bodyY + bodyH - 23,
                catalogAction, 17, text("travel_action")));
        int mapTools = mapX + mapSize + 9, toolsWidth = sidebar - 7;
        int layerWidth = (toolsWidth - 3) / 2;
        buttonList.add(new FieldMenuStyle.Button(LAYERS, mapTools, bodyY + 6, layerWidth, 15, trim(text("layers"), layerWidth - 6)));
        buttonList.add(new FieldMenuStyle.Button(MAP_LEGEND, mapTools + layerWidth + 3, bodyY + 6,
                toolsWidth - layerWidth - 3, 15, trim(text("legend_short"), toolsWidth - layerWidth - 9)));
        buttonList.add(new FieldMenuStyle.Button(START, actionX, bodyY + bodyH - 23, actionW, 17, text("start")));
        buttonList.add(new FieldMenuStyle.Button(CANCEL, actionX + actionW + 3, bodyY + bodyH - 23, actionW, 17, text("cancel")));
        buttonList.add(new FieldMenuStyle.Button(TRANSFERS, bodyX + 7, bodyY + bodyH - 23,
                Math.min(bodyW - 14, 96), 17, text("transfers")));
        mapHeight = Math.max(40, bodyH - 31);
        int bar = mapY + mapHeight + 4;
        buttonList.add(new FieldMenuStyle.Button(ZOOM_OUT, mapX, bar, 17, 15, "-"));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_IN, mapX + 19, bar, 17, 15, "+"));
        buttonList.add(new FieldMenuStyle.Button(CENTER, mapX + 38, bar, 47, 15, text("center")));
        buttonList.add(new FieldMenuStyle.Button(MAP_ASSAULT, mapTools, bodyY + bodyH - 37, toolsWidth, 15, text("start")));
        buttonList.add(new FieldMenuStyle.Button(TRAVEL, mapX + mapSize + 9, bodyY + bodyH - 20, sidebar - 7, 15, text("travel_action")));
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
                NBTTagCompound site = selectedLocation();
                button.visible = site != null;
                button.enabled = site != null && site.getBoolean(button.id == START ? "Claim" : "Neutralize");
                if (button.id == START) button.displayString = text(site != null && site.getString("Id").equals(confirmCapture)
                        ? "confirm_attack" : "start");
            } else if (button.id == LOCATE) {
                button.visible = catalog() && selectedLocation() != null && tiles.length > 0;
            } else if (button.id == TRANSFERS) {
                button.visible = page == FINANCE;
            } else if (button.id == LAYERS || button.id == MAP_LEGEND) {
                button.visible = page == ATLAS && tiles.length > 0;
                ((FieldMenuStyle.Button)button).selected = button.id == LAYERS ? showLayers : showLegend;
            } else if (isCatalogFilter(button.id)) {
                button.visible = catalog();
                if (fontRendererObj != null) button.displayString = trim(filterLabel(button.id), button.width - 7);
            } else if (button.id == SITE_TRAVEL) {
                NBTTagCompound site = selectedLocation();
                button.visible = site != null;
                button.enabled = site != null && AtlasSymbol.canTravel(site);
            } else if (button.id == ZOOM_IN || button.id == ZOOM_OUT) {
                button.visible = page == ATLAS && tiles.length > 0;
                button.enabled = button.id == ZOOM_IN ? zoom < MAP_SPANS.length - 1 : zoom > 0;
            } else if (button.id == CENTER) {
                button.visible = page == ATLAS && tiles.length > 0;
            } else if (button.id == TRAVEL || button.id == MAP_ASSAULT) {
                NBTTagCompound selected = selectedDestination();
                boolean cancel = selected != null && selected.getBoolean("Neutralize");
                button.visible = page == ATLAS && !showLegend && !showLayers && selected != null
                        && (button.id == TRAVEL ? selected.getBoolean("TravelSite") : cancel || selected.getBoolean("Claim"));
                button.enabled = selected != null && (button.id == MAP_ASSAULT || AtlasSymbol.canTravel(selected));
                if (button.id == MAP_ASSAULT && fontRendererObj != null) {
                    button.displayString = trim(text(cancel ? "cancel" : selected != null && selected.getString("Id").equals(confirmCapture)
                            ? "confirm_attack" : "start"), button.width - 7);
                }
            } else if (button.id == RENOUNCE) {
                button.visible = page == ALIGNMENT;
            }
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == MENU_BUTTON) {
            super.actionPerformed(button);
        } else if (button.id == FACTION_OFFICE) {
            FactionOfficeScreen.open();
        } else if (button.id == DIRECTORY) {
            FactionOverviewScreen.open();
        } else if (button.id <= SETTLEMENTS || button.id == FINANCE) {
            page = button.id;
            detailOffset = locationOffset = locationSelection = 0;
            confirmCapture = "";
            updateLocations();
            initGui();
        } else if (button.id == TRANSFERS) {
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiChat("/military transfer "));
        } else if (button.id == RENOUNCE) {
            MilitaryNetwork.request(MilitaryNetwork.FACTION_WINDOW, MilitaryNetwork.FACTION_EDIT, 0, 0, "service");
        } else if (button.id == START || button.id == CANCEL || button.id == MAP_ASSAULT) {
            NBTTagCompound site = button.id == MAP_ASSAULT ? selectedDestination() : selectedLocation();
            if (site == null) return;
            boolean start = button.id == START || button.id == MAP_ASSAULT && !site.getBoolean("Neutralize");
            if (start && !site.getString("Id").equals(confirmCapture)) {
                confirmCapture = site.getString("Id");
                updateButtons();
                return;
            }
            confirmCapture = "";
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SITE, start ? 1 : 0,
                    0, site.getString("Id"));
            button.enabled = false;
        } else if (button.id == LOCATE) {
            NBTTagCompound site = selectedLocation();
            if (site == null) return;
            destination = site.getString("Id");
            page = ATLAS;
            chartOffset = 0;
            viewX = blockX(site);
            viewZ = blockZ(site);
            requestCenter();
            initGui();
        } else if (button.id == LAYERS || button.id == MAP_LEGEND) {
            showLayers = button.id == LAYERS && !showLayers;
            showLegend = button.id == MAP_LEGEND && !showLegend;
            chartOffset = 0;
            updateButtons();
        } else if (isCatalogFilter(button.id)) {
            changeFilter(button.id);
        } else if (button.id == CENTER && mc.thePlayer != null) {
            viewX = mc.thePlayer.posX;
            viewZ = mc.thePlayer.posZ;
            requestCenter();
        } else if (button.id == TRAVEL || button.id == SITE_TRAVEL) {
            NBTTagCompound site = button.id == TRAVEL ? selectedDestination() : selectedLocation();
            if (site == null) return;
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_TRAVEL, 0, 0, site.getString("Id"));
            button.enabled = false;
        } else zoom(button.id == ZOOM_IN ? 1 : -1, mapX + mapSize / 2, mapY + mapHeight / 2);
    }

    private void zoom(int direction, int x, int y) {
        double before = blocksPerPixel();
        zoom = Math.max(0, Math.min(MAP_SPANS.length - 1, zoom + direction));
        double change = before - blocksPerPixel();
        viewX += (x - mapX - mapSize / 2.0) * change;
        viewZ += (y - mapY - mapHeight / 2.0) * change;
        requestCenter();
        updateButtons();
    }

    private void requestCenter() {
        requestedX = MathHelper.floor_double(viewX);
        requestedZ = MathHelper.floor_double(viewZ);
        MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_PAN, requestedX, requestedZ, "");
    }

    @Override public void onGuiClosed() {
        mapLayers.close();
    }

    @Override public void updateScreen() {
        if (mc.theWorld == null || data.getInteger("Dimension") != mc.theWorld.provider.dimensionId) {
            mc.displayGuiScreen(null);
            return;
        }
        tick++;
        if (search != null && catalog()) search.updateCursorCounter();
        if (tick % (page == DIRECTORY || page == REGIONS ? 60 : 20) == 0) {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_REFRESH, 0);
        }
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, left, top, frameWidth, frameHeight, 27);
        FactionInsignia.fromKey("independent").draw(bodyX + 1, top + 8, FieldMenuStyle.GOLD);
        String heading = settlementEntry ? I18n.format("gvc.menu.settlements") : text("title");
        fontRendererObj.drawStringWithShadow(trim(heading, frameWidth - (settlementEntry ? 95 : 171)),
                bodyX + 18, top + 9, FieldMenuStyle.INK);
        FieldMenuStyle.recess(bodyX, bodyY, bodyW, bodyH);
        if (page == ATLAS) drawChart(mouseX, mouseY);
        else if (page == DIRECTORY || page == ALIGNMENT) drawDirectory();
        else if (catalog()) drawCatalog();
        else if (page == FINANCE) drawFinance();
        else drawRegions();
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawButtonHint(mouseX, mouseY);
        if (catalog()) catalogTooltip(mouseX, mouseY);
    }


    private double blocksPerPixel() { return MAP_SPANS[zoom] / (double)Math.max(mapSize, mapHeight); }

    private enum ChartScale { OVERVIEW, REGION, LOCATION }

    private ChartScale chartScale() {
        double resolution = blocksPerPixel();
        if (resolution > 3.75) return ChartScale.OVERVIEW;
        if (resolution > 1.4) return ChartScale.REGION;
        return ChartScale.LOCATION;
    }

    private int chartX(double cell) {
        double world = data.getInteger("OriginX") + cell * data.getInteger("Scale");
        return mapX + (int)Math.round(mapSize / 2.0 + (world - viewX) / blocksPerPixel());
    }

    private int chartY(double cell) {
        double world = data.getInteger("OriginZ") + cell * data.getInteger("Scale");
        return mapY + (int)Math.round(mapHeight / 2.0 + (world - viewZ) / blocksPerPixel());
    }

    private boolean insideChart(int x, int y) {
        return x >= mapX && x < mapX + mapSize && y >= mapY && y < mapY + mapHeight;
    }

    private void drawChart(int mouseX, int mouseY) {
        int scale = data.getInteger("Scale");
        if (tiles.length == 0 || scale <= 0) return;
        long started = System.nanoTime();
        drawRect(mapX - 1, mapY - 1, mapX + mapSize + 1, mapY + mapHeight + 1, GRAPHITE);
        drawRect(mapX, mapY, mapX + mapSize, mapY + mapHeight, CHART);
        net.minecraft.client.gui.ScaledResolution resolution = new net.minecraft.client.gui.ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int guiScale = resolution.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(mapX * guiScale, mc.displayHeight - (mapY + mapHeight) * guiScale,
                mapSize * guiScale, mapHeight * guiScale);
        try {
            ChartScale level = chartScale();
            boolean history = VISIBLE.contains(AtlasLayers.Layer.HISTORY);
            boolean political = VISIBLE.contains(AtlasLayers.Layer.POLITICS);
            if (VISIBLE.contains(AtlasLayers.Layer.TERRAIN)) drawSurface(AtlasLayers.Layer.TERRAIN);
            if (history || political) drawPoliticalFills(history);
            boolean footprints = political && level == ChartScale.LOCATION;
            if (footprints) drawSurface(AtlasLayers.Layer.LOCAL);
            if (VISIBLE.contains(AtlasLayers.Layer.STATUS)) drawSurface(AtlasLayers.Layer.STATUS);
            if (VISIBLE.contains(AtlasLayers.Layer.TERRAIN)) drawRoads();
            if (history || political) drawPoliticalBorders();
            if (footprints) drawBorders(AtlasLayers.Layer.LOCAL, true, false, 0xD7E9CE89);
            drawAnnotations(scale, level, history || political, history);
            drawQuestDestinations();
            drawPlayer();
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        if (VISIBLE.contains(AtlasLayers.Layer.HISTORY)) {
            fontRendererObj.drawString(trim(text("layer.history"), mapSize - 90), mapX + 90, mapY + mapHeight + 8, FieldMenuStyle.GOLD);
        }
        drawRect(mapX + 4, mapY + 4, mapX + 19, mapY + 22, 0xD9232928);
        fontRendererObj.drawStringWithShadow(text("north_short"), mapX + 9, mapY + 6, FieldMenuStyle.INK);
        drawRect(mapX + 10, mapY + 16, mapX + 13, mapY + 17, FieldMenuStyle.INK);
        drawRect(mapX + 11, mapY + 15, mapX + 12, mapY + 20, FieldMenuStyle.INK);
        int cursorX = MathHelper.floor_double(viewX + (mouseX - mapX - mapSize / 2.0) * blocksPerPixel());
        int cursorZ = MathHelper.floor_double(viewZ + (mouseY - mapY - mapHeight / 2.0) * blocksPerPixel());
        if (!insideChart(mouseX, mouseY) && mc.thePlayer != null) {
            cursorX = MathHelper.floor_double(mc.thePlayer.posX);
            cursorZ = MathHelper.floor_double(mc.thePlayer.posZ);
        }
        drawScale(cursorX, cursorZ);
        NBTTagCompound marker = selectedDestination();
        if (marker == null) marker = markerAt(mouseX, mouseY);
        int col = Math.floorDiv(cursorX - data.getInteger("OriginX"), scale);
        int row = Math.floorDiv(cursorZ - data.getInteger("OriginZ"), scale);
        int cell = col >= 0 && row >= 0 && col < TerritoryAtlas.SIDE && row < TerritoryAtlas.SIDE
                ? row * TerritoryAtlas.SIDE + col : -1;
        chartDetails(marker, cell, cursorX, cursorZ);
        AtlasLayers.recordChart(started);
    }

    private void drawSurface(AtlasLayers.Layer layer) {
        int left = chartX(0), top = chartY(0);
        mapLayers.draw(layer, left, top, chartX(TerritoryAtlas.SIDE) - left, chartY(TerritoryAtlas.SIDE) - top);
    }

    private void drawBorders(AtlasLayers.Layer layer, boolean external, boolean internal, int accent) {
        if (!external && !internal) return;
        for (PoliticalGeometry.Border border : mapLayers.borders(layer)) {
            if (border.external ? !external && !internal : !internal) continue;
            int x = chartX(border.x1), y = chartY(border.z1);
            int endX = chartX(border.x2), endY = chartY(border.z2);
            if (endX < mapX || x >= mapX + mapSize || endY < mapY || y >= mapY + mapHeight) continue;
            boolean vertical = border.x1 == border.x2;
            if (border.external && external) {
                if (vertical) drawRect(x - 1, y, x + 2, endY + 1, 0xC9222825);
                else drawRect(x, y - 1, endX + 1, y + 2, 0xC9222825);
            }
            int color = border.external && external ? accent : 0x93535446;
            if (vertical) drawRect(x, y, x + 1, endY + 1, color);
            else drawRect(x, y, endX + 1, y + 1, color);
        }
    }

    private void drawPoliticalFills(boolean history) {
        for (int index = 0; index < territories.tagCount(); index++) {
            NBTTagCompound region = territories.getCompoundTagAt(index);
            int[] rectangles = region.getIntArray("FillRectangles");
            int color = region.getInteger(history ? "FoundingColor" : "Color");
            if (history && region.getString("Civilization").isEmpty()) continue;
            int alpha = history ? 52 : region.getString("Faction").isEmpty() ? 20 : 62;
            color = alpha << 24 | color & 0xFFFFFF;
            for (int i = 0; i + 3 < rectangles.length; i += 4) {
                int x1 = worldScreenX(rectangles[i]), y1 = worldScreenY(rectangles[i + 1]);
                int x2 = worldScreenX(rectangles[i] + rectangles[i + 2]);
                int y2 = worldScreenY(rectangles[i + 1] + rectangles[i + 3]);
                drawRect(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2) + 1, Math.max(y1, y2) + 1, color);
            }
        }
    }

    private void drawPoliticalBorders() {
        for (int index = 0; index < territories.tagCount(); index++) {
            NBTTagCompound region = territories.getCompoundTagAt(index);
            NBTTagList polygons = region.getTagList("Polygons", 10);
            int color = region.getBoolean("ExternalBoundary") ? 0xD9F0E7D2 : 0x66535446;
            int thickness = region.getBoolean("ExternalBoundary") ? 2 : 1;
            for (int p = 0; p < polygons.tagCount(); p++) {
                NBTTagList rings = polygons.getCompoundTagAt(p).getTagList("Rings", 11);
                for (int r = 0; r < rings.tagCount(); r++) {
                    int[] points = rings.func_150306_c(r);
                    for (int i = 0; i + 3 < points.length; i += 2) {
                        int next = (i + 2) % points.length;
                        int x1 = worldScreenX(points[i]), y1 = worldScreenY(points[i + 1]);
                        int x2 = worldScreenX(points[next]), y2 = worldScreenY(points[next + 1]);
                        if (x1 == x2) drawRect(x1 - thickness / 2, Math.min(y1, y2), x1 + (thickness + 1) / 2, Math.max(y1, y2) + 1, color);
                        else if (y1 == y2) drawRect(Math.min(x1, x2), y1 - thickness / 2, Math.max(x1, x2) + 1, y1 + (thickness + 1) / 2, color);
                    }
                }
            }
        }
    }

    private int worldScreenX(int x) {
        return mapX + (int)Math.round(mapSize / 2.0 + (x - viewX) / blocksPerPixel());
    }

    private int worldScreenY(int z) {
        return mapY + (int)Math.round(mapHeight / 2.0 + (z - viewZ) / blocksPerPixel());
    }

    private void drawScale(int x, int z) {
        int blocks = 32;
        double ratio = blocksPerPixel();
        while (blocks / ratio < 25) blocks *= 2;
        while (blocks / ratio > 65) blocks /= 2;
        int length = Math.max(1, (int)Math.round(blocks / ratio));
        int right = mapX + mapSize - 4, bottom = mapY + mapHeight - 3;
        String position = x + ", " + z;
        int labelW = fontRendererObj.getStringWidth(position);
        drawRect(mapX + 3, bottom - 14, mapX + length + 11, bottom, 0xDB232928);
        drawRect(mapX + 7, bottom - 4, mapX + length + 7, bottom - 3, FieldMenuStyle.INK);
        drawRect(mapX + 7, bottom - 6, mapX + 8, bottom - 2, FieldMenuStyle.INK);
        drawRect(mapX + length + 6, bottom - 6, mapX + length + 7, bottom - 2, FieldMenuStyle.INK);
        fontRendererObj.drawString(text("scale_blocks", blocks), mapX + 7, bottom - 13, FieldMenuStyle.INK);
        if (right - labelW - 4 > mapX + length + 11) {
            drawRect(right - labelW - 4, bottom - 12, right, bottom, 0xDB232928);
            fontRendererObj.drawString(position, right - labelW - 2, bottom - 10, FieldMenuStyle.INK);
        }
    }

    private void drawAnnotations(int scale, ChartScale level, boolean showPower, boolean history) {
        markers.clear();
        NBTTagCompound selected = selectedDestination();
        labels.begin(fontRendererObj, mapX, mapY, mapX + mapSize, mapY + mapHeight);
        if (mc.thePlayer != null) {
            int x = chartX((mc.thePlayer.posX - data.getInteger("OriginX")) / scale);
            int y = chartY((mc.thePlayer.posZ - data.getInteger("OriginZ")) / scale);
            labels.reserve(x - 5, y - 5, x + 6, y + 6);
        }
        if (selected != null) placeMarker(selected, scale, level, true);
        for (NBTTagCompound site : orderedLandmarks) if (site != selected) placeMarker(site, scale, level, false);
        for (NBTTagCompound site : markers) {
            int x = chartX(site.getInteger("X") / (double)scale), y = chartY(site.getInteger("Z") / (double)scale);
            int radius = markerSize(level) / 2 + 2;
            labels.reserve(x - radius, y - radius, x + radius + 1, y + radius + 1);
            if (site == selected && !site.getString("Faction").isEmpty()) labels.reserve(x + radius, y - 10, x + radius + 13, y + 3);
            if (travelMark(site, level, selected)) labels.reserve(x + 4, y + 3, x + 12, y + 11);
        }
        if (selected != null && markers.contains(selected)) drawSiteLabel(selected, scale, level, true);
        if (showPower) drawTerritoryLabels(history);
        for (NBTTagCompound site : markers) {
            if (site != selected && site.getBoolean("RegionalHub")) drawSiteLabel(site, scale, level, false);
        }
        if (level == ChartScale.LOCATION) for (NBTTagCompound site : markers) {
            if (site != selected && !site.getBoolean("RegionalHub")) drawSiteLabel(site, scale, level, false);
        }
        for (int i = markers.size() - 1; i >= 0; i--) {
            NBTTagCompound site = markers.get(i);
            int x = chartX(site.getInteger("X") / (double)scale), y = chartY(site.getInteger("Z") / (double)scale);
            boolean siege = site.getBoolean("Attacked") && VISIBLE.contains(AtlasLayers.Layer.STATUS);
            int size = markerSize(level);
            if (siege || selected == site) {
                int radius = size / 2 + 2, border = siege ? 0xFFF5A257 : FieldMenuStyle.GOLD;
                drawHorizontalLine(x - radius, x + radius, y - radius, border);
                drawHorizontalLine(x - radius, x + radius, y + radius, border);
                drawVerticalLine(x - radius, y - radius, y + radius, border);
                drawVerticalLine(x + radius, y - radius, y + radius, border);
            }
            AtlasSymbol.of(site).draw(x, y, site.getInteger("Color"), size);
            if (selected == site && !site.getString("Faction").isEmpty()) {
                FactionInsignia.drawIdentity(site, x + size / 2 + 2, y - 9, 11, true);
            }
            int corner = x - size / 2, top = y - size / 2;
            if (site.getBoolean("RegionalHub")) drawRect(corner, top, corner + 3, top + 3, FieldMenuStyle.GOLD);
            else if (level == ChartScale.LOCATION || selected == site) {
                drawRect(corner - 1, top - 1, corner + 3, top + 3, GRAPHITE);
                drawRect(corner, top, corner + 2, top + 2, AtlasSymbol.relationship(site));
            }
            if (travelMark(site, level, selected)) TravelMark.forReason(site.getString("Travel")).draw(x + 7, y + 6);
        }
    }

    private void drawSiteLabel(NBTTagCompound site, int scale, ChartScale level, boolean selected) {
        int x = chartX(site.getInteger("X") / (double)scale), y = chartY(site.getInteger("Z") / (double)scale);
        int radius = markerSize(level) / 2 + (selected ? 11 : 2);
        labels.site(site, SettlementNames.name(site), x, y, radius, site.getBoolean("RegionalHub") ? FieldMenuStyle.GOLD : FieldMenuStyle.INK);
    }

    private void drawTerritoryLabels(boolean history) {
        for (int index = 0; index < territories.tagCount(); index++) {
            NBTTagCompound region = territories.getCompoundTagAt(index);
            int x = worldScreenX(region.getInteger("LabelX"));
            int y = worldScreenY(region.getInteger("LabelZ"));
            if (!insideChart(x, y)) continue;
            String name = history ? region.getString("FoundingName") : region.getString("Name");
            if (name.isEmpty()) continue;
            int[] rectangles = region.getIntArray("FillRectangles");
            if (rectangles.length < 4) continue;
            int minX = rectangles[0], minZ = rectangles[1], maxX = minX + rectangles[2], maxZ = minZ + rectangles[3];
            for (int i = 4; i + 3 < rectangles.length; i += 4) {
                minX = Math.min(minX, rectangles[i]);
                minZ = Math.min(minZ, rectangles[i + 1]);
                maxX = Math.max(maxX, rectangles[i] + rectangles[i + 2]);
                maxZ = Math.max(maxZ, rectangles[i + 1] + rectangles[i + 3]);
            }
            labels.area(name, x, y, worldScreenX(minX), worldScreenY(minZ),
                    worldScreenX(maxX), worldScreenY(maxZ), 0xFFD2D0BD, region);
        }
    }

    private static int markerPriority(NBTTagCompound site) {
        if (site.getBoolean("Attacked")) return 0;
        if (site.getBoolean("RegionalHub")) return 1;
        return 2 + AtlasSymbol.of(site).ordinal();
    }

    private static int markerSize(ChartScale level) { return level == ChartScale.LOCATION ? 15 : level == ChartScale.REGION ? 13 : 11; }

    private static boolean travelMark(NBTTagCompound site, ChartScale level, NBTTagCompound selected) {
        return site.getBoolean("TravelSite") && VISIBLE.contains(AtlasLayers.Layer.TRAVEL)
                && (level == ChartScale.LOCATION || site == selected);
    }

    private void placeMarker(NBTTagCompound site, int scale, ChartScale level, boolean selected) {
        if (!selected) {
            AtlasSymbol symbol = AtlasSymbol.of(site);
            boolean hub = site.getBoolean("RegionalHub") && VISIBLE.contains(AtlasLayers.Layer.REGIONS);
            boolean fighting = site.getBoolean("Attacked") && VISIBLE.contains(AtlasLayers.Layer.STATUS);
            boolean travel = level == ChartScale.LOCATION && VISIBLE.contains(AtlasLayers.Layer.TRAVEL) && site.getBoolean("TravelSite");
            if (!hub && !fighting && !travel) {
                if (!VISIBLE.contains(symbol.military() ? AtlasLayers.Layer.MILITARY : AtlasLayers.Layer.SETTLEMENTS)) return;
                if (level == ChartScale.OVERVIEW && symbol != AtlasSymbol.CITY
                        || level == ChartScale.REGION && symbol == AtlasSymbol.SMALL_FORTIFIED_POSITION) return;
            }
        }
        int x = chartX(site.getInteger("X") / (double)scale), y = chartY(site.getInteger("Z") / (double)scale);
        if (!insideChart(x, y)) return;
        int clearance = markerSize(level) + 2;
        for (NBTTagCompound other : markers) {
            if (Math.abs(chartX(other.getInteger("X") / (double)scale) - x) < clearance
                    && Math.abs(chartY(other.getInteger("Z") / (double)scale) - y) < clearance) return;
        }
        markers.add(site);
    }

    private void drawQuestDestinations() {
        if (mc.thePlayer == null) return;
        for (com.glowingfederal.uqe.api.QuestPresentationAPI.Destination destination : OperationJournal.destinations()) {
            if (destination.dimension != mc.thePlayer.dimension) continue;
            int x = mapX + (int)Math.round(mapSize / 2.0 + (destination.x - viewX) / blocksPerPixel());
            int y = mapY + (int)Math.round(mapHeight / 2.0 + (destination.z - viewZ) / blocksPerPixel());
            if (!insideChart(x, y)) continue;
            drawRect(x - 5, y - 5, x + 6, y + 6, 0xEE1D241C);
            drawRect(x - 3, y - 3, x + 4, y + 4, 0xFF000000 | destination.color);
            drawRect(x - 1, y - 1, x + 2, y + 2, 0xFFF4F1E3);
        }
    }

    private void drawPlayer() {
        if (mc.thePlayer == null) return;
        int scale = data.getInteger("Scale");
        int x = chartX((mc.thePlayer.posX - data.getInteger("OriginX")) / scale);
        int y = chartY((mc.thePlayer.posZ - data.getInteger("OriginZ")) / scale);
        if (!insideChart(x, y)) return;
        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0);
            org.lwjgl.opengl.GL11.glRotatef(mc.thePlayer.rotationYaw + 180, 0, 0, 1);
            drawRect(-3, -1, 4, 4, GRAPHITE);
            drawRect(-2, -2, 3, 2, 0xFFFFFFFF);
            drawRect(-1, -4, 2, 3, 0xFFFFFFFF);
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private void drawRoads() {
        NBTTagList roads = data.getTagList("Roads", 10);
        int ox = data.getInteger("OriginX"), oz = data.getInteger("OriginZ"), scale = data.getInteger("Scale");
        for (int i = 0; i < roads.tagCount(); i++) {
            int[] ends = roads.getCompoundTagAt(i).getIntArray("Ends");
            if (ends.length != 4) continue;
            int x = chartX((ends[0] - ox) / (double)scale), y = chartY((ends[1] - oz) / (double)scale);
            int dx = chartX((ends[2] - ox) / (double)scale) - x, dy = chartY((ends[3] - oz) / (double)scale) - y;
            int steps = Math.max(1, (int)Math.hypot(dx, dy));
            for (int k = 0; k <= steps; k += 4) {
                int px = x + k * dx / steps, py = y + k * dy / steps;
                drawRect(px, py, px + 2, py + 1, 0xFFE1C890);
            }
        }
    }

    private NBTTagCompound selectedDestination() {
        if (destination.isEmpty()) return null;
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound site = landmarks.getCompoundTagAt(i);
            if (destination.equals(site.getString("Id"))) return site;
        }
        return null;
    }

    private NBTTagCompound markerAt(int x, int y) {
        if (!insideChart(x, y)) return null;
        int scale = data.getInteger("Scale");
        ChartScale level = chartScale();
        int radius = markerSize(level) / 2 + 1;
        NBTTagCompound selected = selectedDestination();
        for (NBTTagCompound site : markers) {
            int dx = chartX(site.getInteger("X") / (double)scale) - x;
            int dy = chartY(site.getInteger("Z") / (double)scale) - y;
            if (Math.abs(dx) <= radius && Math.abs(dy) <= radius
                    || travelMark(site, level, selected) && Math.abs(dx + 7) <= 4 && Math.abs(dy + 6) <= 4) return site;
        }
        return labels.siteAt(x, y);
    }

    private int railX() { return mapX + mapSize + 9; }
    private int railEnd() { return bodyY + bodyH - 5; }
    private int railTop() { return bodyY + 27; }

    private void chartDetails(NBTTagCompound marker, int cell, int cursorX, int cursorZ) {
        int x = railX(), y = railTop(), w = bodyX + bodyW - x - 4, end = railEnd();
        if (showLayers) {
            for (int i = chartOffset; i < CHOICES.length && y + 12 <= end; i++, y += 13) {
                AtlasLayers.Layer layer = CHOICES[i];
                drawRect(x, y + 1, x + 8, y + 9, 0xFF768078);
                drawRect(x + 1, y + 2, x + 7, y + 8, VISIBLE.contains(layer) ? 0xFFABC394 : GRAPHITE);
                fontRendererObj.drawString(trim(text("layer." + layer.name().toLowerCase(Locale.ROOT)), w - 13),
                        x + 12, y + 1, FieldMenuStyle.INK);
            }
            return;
        }
        List<String> detail = new ArrayList<>();
        if (showLegend) {
            AtlasSymbol[] symbols = AtlasSymbol.values();
            for (int index = chartOffset; index < POLITICAL_LEGEND.length + symbols.length && y + 13 <= end; index++) {
                String key;
                if (index < POLITICAL_LEGEND.length) {
                    key = POLITICAL_LEGEND[index];
                    drawRect(x + 2, y + 4, x + 11, y + 9, POLITICAL_KEYS[index]);
                } else {
                    AtlasSymbol symbol = symbols[index - POLITICAL_LEGEND.length];
                    key = "category." + symbol.name().toLowerCase(Locale.ROOT);
                    symbol.draw(x + 6, y + 6, FieldMenuStyle.GOLD);
                }
                y = lines(text(key), x + 16, y + 2, w - 16, end, FieldMenuStyle.INK) + 3;
            }
            return;
        }
        if (marker != null) {
            detail.add("\u00a76" + SettlementNames.name(marker));
            detail.add(kind(marker));
            detail.add(SettlementNames.controller(marker) + " / " + text("site_relation." + marker.getString("Relationship")));
            if (!marker.getString("RegionName").isEmpty()) detail.add(marker.getString("RegionName"));
            String founding = foundingName(marker);
            if (!founding.isEmpty()) detail.add(text("origin", founding));
            appendRegionalDetails(detail, marker, false);
            if (!marker.getString("CaptureCommander").isEmpty()) detail.add(text("capture_commander", marker.getString("CaptureCommander")));
            detail.add(text("occupation." + marker.getString("State").toLowerCase(Locale.ROOT)));
            if (marker.getBoolean("Attacked")) {
                detail.add(I18n.format("gvc.military.siege.atlas.progress", I18n.format(marker.getString("SiegePhase")),
                        marker.getInteger("Progress"), marker.getString("Attacker")));
            }
            detail.addAll(travelDetails(marker));
            if (marker.getInteger("Services") > 0) detail.add(serviceDetails(marker));
            detail.add(text("coordinates", blockX(marker), blockZ(marker)));
            if (marker == selectedDestination()) {
                if (marker.getBoolean("Claim") || marker.getBoolean("Neutralize")) end -= 33;
                else if (marker.getBoolean("TravelSite")) end -= 16;
            }
        } else if (cell >= 0) {
            describeTile(detail, cursorX, cursorZ);
        }
        String notice = "";
        if (!confirmCapture.isEmpty() && marker != null && confirmCapture.equals(marker.getString("Id"))) notice = claimWarning(marker);
        else if (feedbackUntil > tick && feedback.startsWith("travel_")) notice = text(feedback);
        else if (feedbackUntil > tick && feedback.startsWith("capture_")) {
            notice = I18n.format("gvc.military.result." + feedback);
            if (notice.startsWith("gvc.")) notice = text(feedback);
        }
        if (!notice.isEmpty()) {
            end -= 22;
            lines(notice, x, end, w, end + 22, FieldMenuStyle.GOLD);
        }
        chartOffset = drawDetail(detail, x, y, w, end, chartOffset);
    }

    private void describeTile(List<String> detail, int x, int z) {
        NBTTagCompound region = territoryAt(x, z);
        if (region == null) {
            detail.add(text("neutral_ground"));
            return;
        }
        detail.add("\u00a76" + region.getString("Name"));
        if (region.getString("Controller").isEmpty()) detail.add(text("neutral_ground"));
        else detail.add(text("regional_authority", region.getString("Controller")));
        if (region.getBoolean("Occupied")) detail.add(text("region_occupied"));
        if (region.getBoolean("Contested")) detail.add(text("region_contested"));
        if (!region.getString("FoundingName").isEmpty()) detail.add(text("origin", region.getString("FoundingName")));
        if (!region.getString("HubName").isEmpty()) {
            detail.add(text("regional_hub") + ": " + region.getString("HubName"));
        }
    }

    private NBTTagCompound territoryAt(int x, int z) {
        for (int index = 0; index < territories.tagCount(); index++) {
            NBTTagCompound region = territories.getCompoundTagAt(index);
            int[] rectangles = region.getIntArray("FillRectangles");
            for (int i = 0; i + 3 < rectangles.length; i += 4) {
                if (x >= rectangles[i] && (long)x < (long)rectangles[i] + rectangles[i + 2]
                        && z >= rectangles[i + 1] && (long)z < (long)rectangles[i + 1] + rectangles[i + 3]) return region;
            }
        }
        return null;
    }

    private List<String> travelDetails(NBTTagCompound row) {
        List<String> detail = new ArrayList<>();
        String reason = row.getString("Travel");
        detail.add((AtlasSymbol.canTravel(row) ? "\u00a7a" : "\u00a7e") + text(reason));
        if (row.getBoolean("TravelOwnership") && row.getBoolean("TravelSite")) detail.add(text("travel_owned"));
        if (row.getBoolean("TravelSite")) {
            detail.add(text("travel_remaining", duration(Math.max(0, row.getInteger("TravelRemaining") - (tick - snapshotTick)))));
            detail.add(text("travel_duration", duration(row.getInteger("TravelDuration"))));
            detail.add(text("travel_familiarity", row.getInteger("TravelVisits"), row.getInteger("TravelDiscount")));
        }
        return detail;
    }

    private static String duration(int ticks) {
        int seconds = (int)((ticks + 19L) / 20);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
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
            FactionInsignia.drawIdentity(faction, bodyX + 7, rowY + 1, 12);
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
        boolean flag = !faction.getBoolean("PlayerFaction") && detailW >= 96;
        if (flag) FactionInsignia.drawFlag(faction, detailX + detailW - 28, y + 2, 28, 16);
        int at = lines(faction.getString("Name"), detailX, y + 2, detailW - (flag ? 32 : 0), bodyY + bodyH, FieldMenuStyle.GOLD);
        if (flag) at = Math.max(at, y + 19);
        at = lines(text("standing", I18n.format(faction.getString("AlignmentTitle")), faction.getInteger("Score")),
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
        for (String tag : new String[]{"PreferredBiomes", "SecondaryBiomes"}) {
            NBTTagList climates = row.getTagList(tag, 8);
            if (climates.tagCount() == 0) continue;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < climates.tagCount(); i++) names.add(text("climate." + climates.getStringTagAt(i)));
            details.addAll(fontRendererObj.listFormattedStringToWidth(text(
                    "PreferredBiomes".equals(tag) ? "preferred_biomes" : "secondary_biomes", String.join(", ", names)), width));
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
        FactionInsignia.drawIdentity(faction, x + 6, y + 7, 22);
        fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(faction.getString("Name"), w - 38),
                nameX, y + 6, FieldMenuStyle.INK);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(I18n.format(faction.getString("AlignmentTitle")), w - 39),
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

    private static boolean isCatalogFilter(int id) {
        return id == FACTION_FILTER || id == KIND_FILTER || id == SORT || id == PORTFOLIO;
    }

    private boolean catalog() { return page == SETTLEMENTS; }
    private int catalogWidth() { return Math.min(300, bodyW * 46 / 100); }
    private int catalogRows() { return Math.max(1, (bodyH - 70) / 24); }
    private int blockX(NBTTagCompound row) { return data.getInteger("OriginX") + row.getInteger("X"); }
    private int blockZ(NBTTagCompound row) { return data.getInteger("OriginZ") + row.getInteger("Z"); }
    private String kind(NBTTagCompound row) { return text("category." + row.getString("Category").toLowerCase(Locale.ROOT)); }

    private void updateLocations() {
        String selected = locationSelection < locations.size() ? locations.get(locationSelection).getString("Id") : "";
        locations.clear();
        if (!catalog()) return;
        String current = data.getString("CurrentSettlement");
        String focus = data.getString("FocusSite");
        if (!focus.isEmpty()) selected = focus;
        java.util.Map<String, NBTTagCompound> matching = new java.util.LinkedHashMap<>();
        NBTTagList local = data.getTagList("NearbySettlements", 10);
        for (int i = 0; i < local.tagCount(); i++) {
            NBTTagCompound row = local.getCompoundTagAt(i);
            matching.put(row.getString("Id"), row);
        }
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound row = landmarks.getCompoundTagAt(i);
            matching.putIfAbsent(row.getString("Id"), row);
        }
        String owner = filterValue(ownerFilters, factionFilter), type = filterValue(kindFilters, kindFilter);
        ownerFilters.clear();
        kindFilters.clear();
        for (NBTTagCompound site : matching.values()) {
            String controller = SettlementNames.controller(site), kind = kind(site);
            if (!ownerFilters.contains(controller)) ownerFilters.add(controller);
            if (!kindFilters.contains(kind)) kindFilters.add(kind);
        }
        ownerFilters.sort(String.CASE_INSENSITIVE_ORDER);
        kindFilters.sort(String.CASE_INSENSITIVE_ORDER);
        factionFilter = owner.isEmpty() ? 0 : ownerFilters.indexOf(owner) + 1;
        kindFilter = type.isEmpty() ? 0 : kindFilters.indexOf(type) + 1;
        String searchTerm = query.toLowerCase(Locale.ROOT).trim();
        for (NBTTagCompound site : matching.values()) {
            if (portfolioFilter == 1 && !site.getBoolean("Controlled") || portfolioFilter == 2 && !site.getBoolean("Donated")) continue;
            if (!site.getString("Id").equals(current) && (factionFilter > 0 && !owner.equals(SettlementNames.controller(site))
                    || kindFilter > 0 && !type.equals(kind(site))
                    || !SettlementNames.name(site).toLowerCase(Locale.ROOT).contains(searchTerm))) continue;
            locations.add(site);
        }
        java.util.Comparator<NBTTagCompound> distance = java.util.Comparator.comparingInt(site -> site.getInteger("Distance"));
        java.util.Comparator<NBTTagCompound> order;
        switch (sort) {
            case 1: order = java.util.Comparator.comparingInt(site -> -site.getInteger("Size")); break;
            case 2: order = java.util.Comparator.comparing(SettlementNames::controller, String.CASE_INSENSITIVE_ORDER); break;
            case 3: order = java.util.Comparator.comparingInt(site -> -site.getInteger("Significance")); break;
            case 4: order = java.util.Comparator.comparingLong(site -> -dailyContribution(site)); break;
            default: order = distance;
        }
        locations.sort(java.util.Comparator.<NBTTagCompound, Boolean>comparing(site -> !current.equals(site.getString("Id")))
                .thenComparing(order).thenComparing(distance).thenComparing(site -> site.getString("Id")));
        locationSelection = 0;
        for (int i = 0; i < locations.size(); i++) if (selected.equals(locations.get(i).getString("Id"))) locationSelection = i;
        if (!focus.isEmpty()) locationOffset = Math.max(0, locationSelection - catalogRows() + 1);
        locationOffset = Math.max(0, Math.min(locationOffset, locations.size() - catalogRows()));
    }

    private NBTTagCompound selectedLocation() {
        return catalog() && locationSelection < locations.size() ? locations.get(locationSelection) : null;
    }

    private static String filterValue(List<String> source, int index) {
        return index > 0 && index <= source.size() ? source.get(index - 1) : "";
    }

    private String filterLabel(int button) {
        switch (button) {
            case FACTION_FILTER: return factionFilter == 0 ? text("all_factions") : filterValue(ownerFilters, factionFilter);
            case KIND_FILTER: return kindFilter == 0 ? text("all_kinds") : filterValue(kindFilters, kindFilter);
            case PORTFOLIO: return text("portfolio." + portfolioFilter);
            default: return text("sort." + sort);
        }
    }

    private void changeFilter(int button) {
        switch (button) {
            case FACTION_FILTER: factionFilter = (factionFilter + 1) % (ownerFilters.size() + 1); break;
            case KIND_FILTER: kindFilter = (kindFilter + 1) % (kindFilters.size() + 1); break;
            case PORTFOLIO: portfolioFilter = (portfolioFilter + 1) % 3; break;
            default: sort = (sort + 1) % 5;
        }
        confirmCapture = "";
        locationOffset = detailOffset = 0;
        updateLocations();
        updateButtons();
    }

    @Override protected void keyTyped(char character, int key) {
        if (catalog() && key != Keyboard.KEY_ESCAPE && search.textboxKeyTyped(character, key)) {
            query = search.getText();
            locationOffset = detailOffset = 0;
            confirmCapture = "";
            updateLocations();
            updateButtons();
        } else super.keyTyped(character, key);
    }

    private void drawCatalog() {
        search.drawTextBox();
        if (query.isEmpty() && !search.isFocused()) fontRendererObj.drawString(text("search_sites"), bodyX + 12, bodyY + 10, FieldMenuStyle.MUTED);
        int width = catalogWidth(), listX = bodyX + 6, y = bodyY + 44, bottom = bodyY + bodyH - 26;
        if (locations.isEmpty()) {
            lines(text("no_matches"), listX + 2, y, bodyW - 15, bottom, FieldMenuStyle.INK);
            return;
        }
        for (int i = locationOffset; i < Math.min(locations.size(), locationOffset + catalogRows()); i++) {
            NBTTagCompound site = locations.get(i);
            int rowY = y + (i - locationOffset) * 24;
            drawRect(listX, rowY, bodyX + width, rowY + 22, i == locationSelection ? 0xFF4C4A36 : 0xFF353A33);
            int color = 0xFF000000 | site.getInteger("Color");
            boolean badge = !site.getString("Faction").isEmpty() && width >= 90;
            if (badge) FactionInsignia.drawIdentity(site, bodyX + width - 15, rowY + 5, 12);
            drawRect(listX, rowY, listX + 2, rowY + 22, color);
            AtlasSymbol.of(site).draw(listX + 11, rowY + 11, color);
            boolean here = data.getString("CurrentSettlement").equals(site.getString("Id"));
            String name = here ? text("current_position", SettlementNames.name(site)) : SettlementNames.name(site);
            if (site.getBoolean("RegionalHub")) name = text("hub_short", name);
            String location = kind(site) + "  |  " + SettlementNames.controller(site);
            fontRendererObj.drawString(trim(name, width - (badge ? 42 : 31)), listX + 20, rowY + 2, here ? FieldMenuStyle.GOLD : FieldMenuStyle.INK);
            fontRendererObj.drawString(trim(location, width - (badge ? 42 : 31)), listX + 20, rowY + 12, FieldMenuStyle.MUTED);
        }
        if (locations.size() > catalogRows()) {
            int h = catalogRows() * 24;
            int thumb = Math.max(5, h * catalogRows() / locations.size());
            int pos = (h - thumb) * locationOffset / (locations.size() - catalogRows());
            drawRect(bodyX + width + 1, y + pos, bodyX + width + 3, y + pos + thumb, FieldMenuStyle.GOLD);
        }
        NBTTagCompound site = selectedLocation();
        if (site == null) return;
        List<String> detail = new ArrayList<>();
        detail.add("\u00a76" + SettlementNames.name(site));
        detail.add(site.getInteger("Size") > 0 ? text("site_size", kind(site), site.getInteger("Size")) : kind(site));
        detail.add(SettlementNames.controller(site) + "  |  " + text("site_relation." + site.getString("Relationship")));
        detail.add(text("significance", site.getInteger("Significance")));
        appendRegionalDetails(detail, site, false);
        if (site.getBoolean("Controlled") || site.getBoolean("Donated")) {
            if (site.getBoolean("FactionIncome") && site.getLong("Income") == 0 && site.getLong("GrossIncome") > 0)
                detail.add(text("faction_rate", site.getLong("GrossIncome")));
            else detail.add(text(site.getBoolean("Donated") ? "donation_rate" : "direct_rate", dailyContribution(site)));
            String status = site.getString("RevenueStatus");
            if (!status.isEmpty()) detail.add(text("revenue_status." + status));
        }
        if (!site.getString("CaptureCommander").isEmpty()) detail.add(text("capture_commander", site.getString("CaptureCommander")));
        detail.add(text("occupation." + site.getString("State").toLowerCase(Locale.ROOT)));
        if (site.getBoolean("Capturable") && !site.getString("CaptureReason").equals("capture_ready")) detail.add(text("capture_site"));
        detail.add(text(site.getString("CaptureReason")));
        detail.add((TravelMark.forReason(site.getString("Travel")) == TravelMark.READY ? "\u00a7a" : "\u00a77")
                + text(site.getString("Travel")));
        if (!site.getString("Civilization").isEmpty()) detail.add(text("origin", factionName(site.getString("Civilization"))));
        detail.add(text("coordinates", blockX(site), blockZ(site)) + "  |  " + text("distance_short", site.getInteger("Distance")));
        int[] region = site.getIntArray("Region");
        if (region.length == 2) detail.add(text("region", text("climate." + site.getString("Climate")), region[0], region[1]));
        if (site.getBoolean("Garrison")) detail.add(text("garrison_present"));
        detail.add(serviceDetails(site));
        if (!site.getString("StationRestriction").isEmpty()) detail.add(text(site.getString("StationRestriction")));
        if (site.getBoolean("Attacked")) {
            detail.add(I18n.format("gvc.military.siege.atlas.progress", I18n.format(site.getString("SiegePhase")),
                    site.getInteger("Progress"), site.getString("Attacker")));
            detail.add(I18n.format(site.getString("SiegeBlock")));
            detail.add(I18n.format("gvc.military.siege.atlas.defenders", site.getInteger("Standing"), site.getInteger("Reinforcement")));
        }
        if (site.getInteger("ReserveCapacity") > 0) {
            detail.add(I18n.format("gvc.military.siege.atlas.reserves", site.getInteger("ReserveWaves"), site.getInteger("ReserveCapacity")));
            if (site.getInteger("RecoveryTicks") > 0) detail.add(I18n.format("gvc.military.siege.atlas.recovery",
                    (site.getInteger("RecoveryTicks") + 19) / 20));
        }
        if (site.getBoolean("Claim") || site.getBoolean("Neutralize")) {
            appendConsequences(detail, site, "CaptureStart", "capture_start_forecast");
            appendConsequences(detail, site, "CaptureFinish", "capture_finish_forecast");
        }
        int detailX = bodyX + width + 8, detailW = bodyW - width - 14;
        if (site.getString("Id").equals(confirmCapture) || feedbackUntil > tick
                && (feedback.startsWith("capture_") || feedback.startsWith("travel_"))) {
            String message = site.getString("Id").equals(confirmCapture) ? claimWarning(site)
                    : ("capture_started".equals(feedback) || "capture_cancelled".equals(feedback) || "capture_challenged".equals(feedback)
                    ? I18n.format("gvc.military.result." + feedback) : text(feedback));
            bottom -= 22;
            lines(message, detailX, bottom + 1, detailW, bottom + 22, FieldMenuStyle.GOLD);
        }
        drawDetail(detail, detailX, y, detailW, bottom);
    }

    private String serviceDetails(NBTTagCompound site) {
        NBTTagList services = site.getTagList("ServiceRoles", 8);
        if (services.tagCount() == 0) return text("stations", site.getInteger("Services"));
        List<String> roles = new ArrayList<>();
        for (int i = 0; i < services.tagCount(); i++) {
            String role = services.getStringTagAt(i);
            String key = "gvc.military.gui.role." + role;
            String localized = I18n.format(key);
            roles.add(localized.equals(key) ? hmggvcmob.military.SiteNames.fallback(role) : localized);
        }
        return text("station_roles", String.join(", ", roles));
    }

    private static String claimWarning(NBTTagCompound site) {
        String faction = site.getString("ClaimFaction");
        return faction.isEmpty() ? text("claim_personal") : text("claim_faction", faction);
    }

    private void appendConsequences(List<String> detail, NBTTagCompound site, String tag, String caption) {
        NBTTagList rows = site.getTagList(tag, 10);
        if (rows.tagCount() == 0) return;
        detail.add("\u00a7e" + text(caption));
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            detail.add(row.getString("Name") + " " + signed(row.getInteger("Delta")) + "  |  " + I18n.format(row.getString("Reason")));
        }
    }

    private String trim(String text, int width) {
        if (fontRendererObj.getStringWidth(text) <= width) return text;
        return fontRendererObj.trimStringToWidth(text, Math.max(0, width - fontRendererObj.getStringWidth("..."))) + "...";
    }

    private void catalogTooltip(int x, int y) {
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton)entry;
            if (!button.visible || x < button.xPosition || y < button.yPosition
                    || x >= button.xPosition + button.width || y >= button.yPosition + button.height) continue;
            if (isCatalogFilter(button.id)) {
                drawHoveringText(java.util.Collections.singletonList(filterLabel(button.id)), x, y, fontRendererObj);
                return;
            }
            if (button.id == START && !button.enabled && selectedLocation() != null) {
                drawHoveringText(fontRendererObj.listFormattedStringToWidth(text(selectedLocation().getString("CaptureReason")), 195), x, y, fontRendererObj);
                return;
            }
            if (button.id == SITE_TRAVEL && selectedLocation() != null) {
                drawHoveringText(travelDetails(selectedLocation()), x, y, fontRendererObj);
                return;
            }
        }
        if (x < bodyX || x >= bodyX + catalogWidth() || y < bodyY + 44) return;
        int line = (y - bodyY - 44) / 24;
        if (line >= catalogRows() || locationOffset + line >= locations.size()) return;
        NBTTagCompound site = locations.get(locationOffset + line);
        drawHoveringText(java.util.Arrays.asList(SettlementNames.name(site), kind(site), SettlementNames.controller(site)), x, y, fontRendererObj);
    }

    private void drawRegions() {
        int listWidth = rosterWidth(), y = bodyY + 5, bottom = bodyY + bodyH - 5;
        if (regions.tagCount() == 0) {
            lines(text("no_regions"), bodyX + 10, y + 5, bodyW - 20, bottom, FieldMenuStyle.INK);
            return;
        }
        locationOffset = Math.max(0, Math.min(locationOffset, regions.tagCount() - rosterRows()));
        for (int i = locationOffset; i < Math.min(regions.tagCount(), locationOffset + rosterRows()); i++) {
            NBTTagCompound row = regions.getCompoundTagAt(i);
            int rowY = y + (i - locationOffset) * 15;
            drawRect(bodyX + 5, rowY, bodyX + listWidth, rowY + 14, i == locationSelection ? 0xFF514D3B : 0xFF333732);
            int color = row.hasKey("AuthorityColor") ? row.getInteger("AuthorityColor") : row.getInteger("Color");
            drawRect(bodyX + 8, rowY + 4, bodyX + 13, rowY + 10, color | 0xFF000000);
            fontRendererObj.drawString(trim(regionName(row), listWidth - 21), bodyX + 17, rowY + 3, FieldMenuStyle.INK);
        }
        NBTTagCompound row = regions.getCompoundTagAt(Math.min(locationSelection, regions.tagCount() - 1));
        List<String> detail = new ArrayList<>();
        detail.add(regionName(row));
        String founding = foundingName(row);
        if (!founding.isEmpty()) detail.add(text("origin", founding));
        if (!row.getString("Climate").isEmpty()) detail.add(text("climate." + row.getString("Climate")));
        appendRegionalDetails(detail, row, true);
        String key = row.getString("Key");
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound site = landmarks.getCompoundTagAt(i);
            if (!key.isEmpty() && site.getBoolean("OpposingInstallation") && key.equals(site.getString("RegionKey"))) {
                detail.add(text("opposing_installation", SettlementNames.name(site), SettlementNames.controller(site)));
            }
        }
        drawDetail(detail, bodyX + listWidth + 8, y + 2, bodyW - listWidth - 14, bottom);
    }

    private static void appendRegionalDetails(List<String> detail, NBTTagCompound row, boolean hubDetails) {
        if (row.getString("Authority").isEmpty()) {
            if (hubDetails) detail.add(text("no_authority"));
            return;
        }
        detail.add(text("regional_authority", row.getString("Authority")));
        if (row.getBoolean("ContestedRegion")) detail.add(text("region_contested"));
        if (row.getBoolean("OccupiedRegion")) detail.add(text("region_occupied"));
        if (row.getBoolean("RegionalHub")) detail.add(text("regional_hub"));
        else if (hubDetails) {
            if (row.getString("HubType").isEmpty()) detail.add(text("hub_unlocated"));
            else detail.add(text("hub_name", SettlementNames.name(row.getString("HubType"), row.getString("HubName"))));
            detail.add(text("regional_logistics", row.getInteger("Logistics")));
        }
    }

    private static long dailyContribution(NBTTagCompound site) {
        return site.getLong("Income") + site.getLong("DonationIncome");
    }

    private void drawFinance() {
        NBTTagCompound revenue = data.getCompoundTag("Revenue");
        List<String> detail = new ArrayList<>();
        detail.add("\u00a76" + text("treasury_balance", revenue.getLong("Balance")));
        detail.add(text("estimate_period"));
        detail.add(text("direct_rate", revenue.getLong("Direct")));
        detail.add(text("donation_rate", revenue.getLong("Donated")));
        detail.add(text("total_rate", revenue.getLong("Recurring")));
        detail.add(text("wage_rate", revenue.getLong("Wages")));
        detail.add(text("ration_rate", revenue.getLong("Rations")));
        long net = revenue.getLong("Net");
        detail.add((net < 0 ? "\u00a7c" : "\u00a7a") + text("net_rate", net));
        detail.add(text("unpaid_revenue", revenue.getLong("Pending")));
        if (revenue.getLong("LastPaymentAt") > 0) detail.add(text("last_payment", revenue.getLong("LastPayment")));
        if (revenue.getLong("NextPayment") > 0) detail.add(text("next_payment", (revenue.getLong("NextPayment") + 19) / 20));
        detail.add(text("transfer_hint"));
        drawDetail(detail, bodyX + 9, bodyY + 7, bodyW - 18, bodyY + bodyH - 28);
    }

    private static String regionName(NBTTagCompound row) {
        String name = row.getString("Name");
        return name.isEmpty() ? row.getString("RegionName") : name;
    }

    @SuppressWarnings("unchecked")
    private void drawDetail(List<String> paragraphs, int x, int y, int width, int bottom) {
        detailOffset = drawDetail(paragraphs, x, y, width, bottom, detailOffset);
    }

    private int drawDetail(List<String> paragraphs, int x, int y, int width, int bottom, int offset) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : paragraphs) {
            if (paragraph.isEmpty()) lines.add("");
            else lines.addAll(fontRendererObj.listFormattedStringToWidth(paragraph, Math.max(1, width)));
        }
        int visible = Math.max(0, (bottom - y) / 10);
        offset = Math.min(offset, Math.max(0, lines.size() - visible));
        for (int i = offset; i < Math.min(lines.size(), offset + visible); i++) {
            fontRendererObj.drawString(lines.get(i), x, y + (i - offset) * 10, FieldMenuStyle.INK);
        }
        if (offset + visible < lines.size()) fontRendererObj.drawString("v", x + width - 6, bottom - 8, FieldMenuStyle.GOLD);
        return offset;
    }

    private String factionName(String id) {
        for (int i = 0; i < factions.tagCount(); i++) {
            NBTTagCompound row = factions.getCompoundTagAt(i);
            if (id.equals(row.getString("Id"))) return row.getString("Name");
        }
        return id;
    }

    private String foundingName(NBTTagCompound row) {
        String name = row.getString("FoundingName");
        return name.isEmpty() ? factionName(row.getString("Civilization")) : name;
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (catalog() && search != null) search.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
        if (button != 0) return;
        if ((page == DIRECTORY || page == ALIGNMENT) && x >= bodyX && x < bodyX + rosterWidth()
                && y >= bodyY + 4 && y < bodyY + bodyH - 3) {
            int clicked = legendOffset + (y - bodyY - 4) / 15;
            if (clicked < factions.tagCount() && clicked < legendOffset + rosterRows()) {
                selection = clicked;
                detailOffset = 0;
            }
        } else if (catalog() && x >= bodyX && x < bodyX + catalogWidth() && y >= bodyY + 44
                && y < bodyY + 44 + catalogRows() * 24) {
            int clicked = locationOffset + (y - bodyY - 44) / 24;
            if (clicked < locations.size()) {
                detailOffset = 0;
                confirmCapture = "";
                locationSelection = clicked;
                updateButtons();
            }
        } else if (page == REGIONS && x >= bodyX && x < bodyX + rosterWidth()
                && y >= bodyY + 5 && y < bodyY + bodyH - 3) {
            int clicked = locationOffset + (y - bodyY - 5) / 15;
            if (clicked < regions.tagCount() && clicked < locationOffset + rosterRows()) {
                detailOffset = 0;
                locationSelection = clicked;
                selectedRegion = regions.getCompoundTagAt(clicked).getString("Key");
            }
        } else if (page == ATLAS && insideChart(x, y)) {
            dragStartX = x;
            dragStartY = y;
            dragViewX = viewX;
            dragViewZ = viewZ;
            draggingMap = true;
            movedMap = false;
        } else if (page == ATLAS && showLayers && x >= railX() && x < bodyX + bodyW - 4
                && y >= railTop() && y < railEnd()) {
            int layer = chartOffset + (y - railTop()) / 13;
            if (layer < CHOICES.length && !VISIBLE.remove(CHOICES[layer])) {
                AtlasLayers.Layer selected = CHOICES[layer];
                if (selected == AtlasLayers.Layer.POLITICS) VISIBLE.remove(AtlasLayers.Layer.HISTORY);
                else if (selected == AtlasLayers.Layer.HISTORY) VISIBLE.remove(AtlasLayers.Layer.POLITICS);
                VISIBLE.add(selected);
            }
        }
    }

    @Override protected void mouseClickMove(int x, int y, int button, long duration) {
        if (!draggingMap || button != 0) return;
        if (!movedMap && Math.abs(x - dragStartX) + Math.abs(y - dragStartY) < 3) return;
        movedMap = true;
        viewX = dragViewX - (x - dragStartX) * blocksPerPixel();
        viewZ = dragViewZ - (y - dragStartY) * blocksPerPixel();
        if (Math.max(Math.abs(viewX - requestedX), Math.abs(viewZ - requestedZ)) > 192) requestCenter();
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        super.mouseMovedOrUp(x, y, button);
        if (!draggingMap || button != 0) return;
        draggingMap = false;
        if (movedMap) {
            requestCenter();
            return;
        }
        NBTTagCompound marker = markerAt(x, y);
        destination = marker == null ? "" : marker.getString("Id");
        chartOffset = 0;
        showLayers = showLegend = false;
        confirmCapture = "";
        updateButtons();
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int delta = wheel > 0 ? -1 : 1;
        if (page == ATLAS && insideChart(x, y) && !draggingMap) zoom(-delta, x, y);
        else if (page == ATLAS && x > mapX + mapSize) {
            int maximum = showLayers ? Math.max(0, CHOICES.length - (railEnd() - railTop()) / 13)
                    : showLegend ? AtlasSymbol.values().length + POLITICAL_LEGEND.length - 1 : 28;
            chartOffset = Math.max(0, Math.min(chartOffset + delta, maximum));
        } else if (catalog() && x < bodyX + catalogWidth()) {
            locationOffset = Math.max(0, Math.min(locations.size() - catalogRows(), locationOffset + delta));
        } else if (!catalog() && page != ATLAS && page != FINANCE && x < bodyX + rosterWidth()) {
            if (page == DIRECTORY || page == ALIGNMENT) {
                legendOffset = Math.max(0, Math.min(factions.tagCount() - rosterRows(), legendOffset + delta));
            } else locationOffset = Math.max(0, Math.min(regions.tagCount() - rosterRows(), locationOffset + delta));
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

    private static String text(String key, Object... values) { return I18n.format("gvc.atlas." + key, values); }
}
