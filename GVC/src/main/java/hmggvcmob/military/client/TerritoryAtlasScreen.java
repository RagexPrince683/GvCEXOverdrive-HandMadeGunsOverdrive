package hmggvcmob.military.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import hmggvcmob.military.MilitaryNetwork;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import java.util.Locale;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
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
    private static final int CHART = 0xFF262E32, UNCHARTED = 0xFF22292D, GRAPHITE = 0xFF161C1F;
    private static final int LOWER = 0xFFC77D58, RAISE = 0xFF95AE79;
    private static final int START = 10, CANCEL = 11, ZOOM_IN = 12, ZOOM_OUT = 13, RENOUNCE = 14;
    private static final int CENTER = 15, TRAVEL = 16, FILTER = 17;
    private static final int INFLUENCE = 18, MAP_LEGEND = 19, LOCATE = 20, FACTION_FILTER = 21, KIND_FILTER = 22,
            TRAVEL_FILTER = 23, CAPTURE_FILTER = 24, SORT = 25;
    private NBTTagCompound data, outpost;
    private GuiTextField search;
    private String query = "", confirmCapture = "";
    private int factionFilter, kindFilter, travelFilter, captureFilter, sort, chartOffset;
    private final List<String> ownerFilters = new ArrayList<>(), kindFilters = new ArrayList<>();
    private boolean showLegend;
    private static boolean showInfluence;
    private int[] tiles, flags, terrain, influence;
    private NBTTagList regions, landmarks, factions, influenceFactions;
    private final List<NBTTagCompound> locations = new ArrayList<>();
    private int locationOffset, locationSelection;
    private boolean confirmRenounce;
    private int tick, page, selection, legendOffset, detailOffset, zoom = 2, snapshotTick;
    private int left, top, frameWidth, frameHeight, bodyX, bodyY, bodyW, bodyH, mapSize, mapHeight, mapX, mapY;
    private int dragStartX, dragStartY, dragX, dragY;
    private boolean draggingMap, eligibleOnly;
    private String destination = "";
    private int feedbackUntil;
    private String feedback = "";

    private TerritoryAtlasScreen(NBTTagCompound initial, int page) {
        this.page = page;
        accept(initial);
    }

    public static void register() {
        JourneyMapIntegration.register();
        OpenKey key = new OpenKey();
        ClientRegistry.registerKeyBinding(key.binding);
        FMLCommonHandler.instance().bus().register(key);
    }

    public static final class OpenKey {
        private final KeyBinding binding = new KeyBinding("gvc.atlas.key", Keyboard.KEY_M, "gvc.army.key.category");

        @SubscribeEvent public void open(InputEvent.KeyInputEvent event) {
            if (binding.isPressed() && Minecraft.getMinecraft().currentScreen == null) {
                MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_OPEN, ATLAS);
            }
        }
    }

    public static void receive(Minecraft client, NBTTagCompound update) {
        if (update == null) return;
        JourneyMapIntegration.accept(update);
        int page = update.getInteger("OpenPage");
        if (page == -2) return;
        if (page >= 0 && page <= SETTLEMENTS) client.displayGuiScreen(new TerritoryAtlasScreen(update, page));
        else if (client.currentScreen instanceof TerritoryAtlasScreen) ((TerritoryAtlasScreen)client.currentScreen).accept(update);
    }

    private void accept(NBTTagCompound update) {
        if (data != null && (data.getInteger("OriginX") != update.getInteger("OriginX")
                || data.getInteger("OriginZ") != update.getInteger("OriginZ"))) dragX = dragY = 0;
        data = update;
        snapshotTick = tick;
        tiles = update.getIntArray("Tiles");
        flags = update.getIntArray("Flags");
        influence = update.getIntArray("MilitaryInfluence");
        influenceFactions = update.getTagList("InfluenceFactions", 10);
        terrain = update.getIntArray("Terrain");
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
        frameWidth = width - Math.max(10, width / 35);
        frameHeight = height - Math.max(10, height / 30);
        left = (width - frameWidth) / 2;
        top = (height - frameHeight) / 2;
        bodyX = left + 10;
        bodyY = top + 52;
        bodyW = frameWidth - 20;
        bodyH = frameHeight - 66;
        int sidebar = Math.min(198, Math.max(103, bodyW / 4));
        mapSize = Math.max(56, bodyW - sidebar - 15);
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
        int actionX = bodyX + catalogWidth() + 8, actionW = (bodyX + bodyW - 8 - actionX - 3) / 2;
        search = new GuiTextField(fontRendererObj, bodyX + 8, bodyY + 6, bodyW - 16, 15);
        search.setMaxStringLength(64);
        search.setText(query);
        int filters = (bodyW - 12) / 5;
        for (int i = 0; i < 5; i++) buttonList.add(new FieldMenuStyle.Button(FACTION_FILTER + i, bodyX + 6 + i * filters,
                bodyY + 25, filters - 2, 15, ""));
        buttonList.add(new FieldMenuStyle.Button(LOCATE, bodyX + 7, bodyY + bodyH - 23, catalogWidth() - 10, 17, text("locate")));
        int mapTools = mapX + mapSize + 9, toolsWidth = sidebar - 7;
        int legendWidth = Math.min(53, toolsWidth / 2 - 4);
        buttonList.add(new FieldMenuStyle.Button(INFLUENCE, mapTools, bodyY + 6, toolsWidth - legendWidth - 3, 15,
                text("influence_toggle")));
        buttonList.add(new FieldMenuStyle.Button(MAP_LEGEND, mapTools + toolsWidth - legendWidth, bodyY + 6,
                legendWidth, 15, text("legend_short")));
        buttonList.add(new FieldMenuStyle.Button(START, actionX, bodyY + bodyH - 23, actionW, 17, text("start")));
        buttonList.add(new FieldMenuStyle.Button(CANCEL, actionX + actionW + 3, bodyY + bodyH - 23, actionW, 17, text("cancel")));
        mapHeight = Math.max(40, bodyH - 31);
        int bar = mapY + mapHeight + 4;
        buttonList.add(new FieldMenuStyle.Button(ZOOM_OUT, mapX, bar, 17, 15, "-"));
        buttonList.add(new FieldMenuStyle.Button(ZOOM_IN, mapX + 19, bar, 17, 15, "+"));
        buttonList.add(new FieldMenuStyle.Button(CENTER, mapX + 38, bar, 47, 15, text("center")));
        buttonList.add(new FieldMenuStyle.Button(FILTER, mapX + 87, bar, 76, 15, text(eligibleOnly ? "major_sites" : "all_sites")));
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
            } else if (button.id == INFLUENCE || button.id == MAP_LEGEND) {
                button.visible = page == ATLAS && tiles.length > 0;
                ((FieldMenuStyle.Button)button).selected = button.id == INFLUENCE ? showInfluence : showLegend;
            } else if (button.id >= FACTION_FILTER && button.id <= SORT) {
                button.visible = catalog();
                if (fontRendererObj != null) button.displayString = trim(filterLabel(button.id), button.width - 7);
            } else if (button.id == ZOOM_IN || button.id == ZOOM_OUT) {
                button.visible = page == ATLAS && tiles.length > 0;
                button.enabled = button.id == ZOOM_IN ? zoom < 3 : zoom > 0;
            } else if (button.id == CENTER || button.id == FILTER) {
                button.visible = page == ATLAS && tiles.length > 0;
            } else if (button.id == TRAVEL) {
                NBTTagCompound selected = selectedDestination();
                button.visible = page == ATLAS && selected != null;
                String reason = selected == null ? "" : selected.getString("Travel");
                button.enabled = "travel_ready".equals(reason) || "travel_check".equals(reason);
                button.displayString = text("travel_check".equals(reason) ? "check_arrival" : "travel_action");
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
            confirmCapture = "";
            updateLocations();
            initGui();
        } else if (button.id == RENOUNCE) {
            if (confirmRenounce) MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_RENOUNCE, 0);
            confirmRenounce = !confirmRenounce;
            initGui();
        } else if (button.id == START || button.id == CANCEL) {
            NBTTagCompound site = selectedLocation();
            if (site == null) return;
            if (button.id == START && !site.getString("Id").equals(confirmCapture)) {
                confirmCapture = site.getString("Id");
                updateButtons();
                return;
            }
            confirmCapture = "";
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SITE, button.id == START ? 1 : 0,
                    0, site.getString("Id"));
            button.enabled = false;
        } else if (button.id == LOCATE) {
            NBTTagCompound site = selectedLocation();
            if (site == null) return;
            destination = site.getString("Id");
            page = ATLAS;
            chartOffset = 0;
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_PAN, blockX(site), blockZ(site), "");
            initGui();
        } else if (button.id == INFLUENCE) {
            showInfluence = !showInfluence;
            updateButtons();
        } else if (button.id == MAP_LEGEND) {
            showLegend = !showLegend;
            chartOffset = 0;
            updateButtons();
        } else if (button.id >= FACTION_FILTER && button.id <= SORT) {
            changeFilter(button.id);
        } else if (button.id == CENTER) {
            dragX = dragY = 0;
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_PAN, 0, 0, "center");
        } else if (button.id == FILTER) {
            eligibleOnly = !eligibleOnly;
            initGui();
        } else if (button.id == TRAVEL) {
            NBTTagCompound site = selectedDestination();
            if (site != null && "travel_check".equals(site.getString("Travel"))) checkArrival();
            else MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_TRAVEL, 0, 0, destination);
            button.enabled = false;
        } else zoom(button.id == ZOOM_IN ? 1 : -1);
    }

    private void zoom(int direction) {
        zoom = Math.max(0, Math.min(3, zoom + direction));
        dragX = dragY = 0;
        updateButtons();
    }

    @Override public void updateScreen() {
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
        fontRendererObj.drawStringWithShadow(text("title"), bodyX + 18, top + 9, FieldMenuStyle.INK);
        FieldMenuStyle.recess(bodyX, bodyY, bodyW, bodyH);
        if (page == ATLAS) drawChart(mouseX, mouseY);
        else if (page == DIRECTORY || page == ALIGNMENT) drawDirectory();
        else if (catalog()) drawCatalog();
        else drawRegions();
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (catalog()) catalogTooltip(mouseX, mouseY);
    }


    private int columns() { return TerritoryAtlas.SIDE - zoom * 4; }
    private int rows() { return Math.max(3, Math.min(columns(), Math.round((float)columns() * mapHeight / mapSize))); }
    private int edgeX() { return (TerritoryAtlas.SIDE - columns()) / 2; }
    private int edgeZ() { return (TerritoryAtlas.SIDE - rows()) / 2; }
    private int chartX(double blocks) {
        return mapX + dragX + (int)Math.round((blocks - edgeX()) * mapSize / columns());
    }
    private int chartY(double blocks) {
        return mapY + dragY + (int)Math.round((blocks - edgeZ()) * mapHeight / rows());
    }

    private boolean insideChart(int x, int y) {
        return x >= mapX && x < mapX + mapSize && y >= mapY && y < mapY + mapHeight;
    }

    private void drawChart(int mouseX, int mouseY) {
        int scale = data.getInteger("Scale");
        if (tiles.length == 0 || scale <= 0) {
            lines(text("unavailable"), bodyX + 10, bodyY + 13, bodyW - 20, bodyY + bodyH - 4, FieldMenuStyle.INK);
            return;
        }
        drawRect(mapX - 1, mapY - 1, mapX + mapSize + 1, mapY + mapHeight + 1, GRAPHITE);
        drawRect(mapX, mapY, mapX + mapSize, mapY + mapHeight, CHART);
        net.minecraft.client.gui.ScaledResolution resolution = new net.minecraft.client.gui.ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int guiScale = resolution.getScaleFactor();
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        org.lwjgl.opengl.GL11.glScissor(mapX * guiScale, mc.displayHeight - (mapY + mapHeight) * guiScale,
                mapSize * guiScale, mapHeight * guiScale);
        try {
            drawTerrain();
            drawPolitics();
            if (showInfluence) drawInfluence();
            drawRoads();
            for (int i = 0; i < landmarks.tagCount(); i++) {
                NBTTagCompound site = landmarks.getCompoundTagAt(i);
                if (eligibleOnly && !site.getBoolean("TravelSite")) continue;
                int x = chartX(site.getInteger("X") / (double)scale);
                int y = chartY(site.getInteger("Z") / (double)scale);
                if (!insideChart(x, y)) continue;
                AtlasSymbol.of(site).draw(x, y, 0xFF000000 | site.getInteger("Color"));
                TravelMark.forReason(site.getString("Travel")).draw(x + 6, y + 5);
                if (destination.equals(site.getString("Id"))) {
                    drawHorizontalLine(x - 6, x + 6, y - 6, FieldMenuStyle.GOLD);
                    drawHorizontalLine(x - 6, x + 6, y + 6, FieldMenuStyle.GOLD);
                    drawVerticalLine(x - 6, y - 6, y + 6, FieldMenuStyle.GOLD);
                    drawVerticalLine(x + 6, y - 6, y + 6, FieldMenuStyle.GOLD);
                }
            }
            drawPlayer();
        } finally {
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        }
        fontRendererObj.drawStringWithShadow(text("north"), mapX + 6, mapY + 5, FieldMenuStyle.INK);
        int cursorX = MathHelper.floor_double(edgeX() * scale + (mouseX - mapX - dragX) * columns() * (double)scale / mapSize);
        int cursorZ = MathHelper.floor_double(edgeZ() * scale + (mouseY - mapY - dragY) * rows() * (double)scale / mapHeight);
        if (!insideChart(mouseX, mouseY)) {
            cursorX = data.getInteger("PlayerX");
            cursorZ = data.getInteger("PlayerZ");
        }
        String position = text("coordinates", cursorX + data.getInteger("OriginX"), cursorZ + data.getInteger("OriginZ"));
        fontRendererObj.drawStringWithShadow(position, Math.max(mapX + 18, mapX + mapSize - fontRendererObj.getStringWidth(position) - 5),
                mapY + mapHeight - 12, FieldMenuStyle.INK);
        NBTTagCompound marker = markerAt(mouseX, mouseY);
        if (marker == null) marker = selectedDestination();
        if (marker != null) {
            cursorX = marker.getInteger("X");
            cursorZ = marker.getInteger("Z");
        }
        int col = Math.floorDiv(cursorX, scale), row = Math.floorDiv(cursorZ, scale);
        int hoveredRegion = col >= 0 && row >= 0 && col < TerritoryAtlas.SIDE && row < TerritoryAtlas.SIDE
                ? tiles[row * TerritoryAtlas.SIDE + col] : 0;
        int mask = marker != null ? marker.getInteger("Recognition") : !insideChart(mouseX, mouseY)
                ? data.getInteger("PlayerInfluence")
                : hoveredRegion > 0 && influence.length == tiles.length ? influence[row * TerritoryAtlas.SIDE + col] : 0;
        chartDetails(marker, hoveredRegion, mask);
    }

    private void drawInfluence() {
        if (influence.length != tiles.length) return;
        int side = TerritoryAtlas.SIDE;
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int index = x + z * side;
            int mask = influence[index];
            if (mask == 0) continue;
            int left = chartX(x), right = chartX(x + 1), top = chartY(z), bottom = chartY(z + 1);
            if (right <= mapX || left >= mapX + mapSize || bottom <= mapY || top >= mapY + mapHeight) continue;
            for (int i = 0; i < influenceFactions.tagCount(); i++) {
                int bit = 1 << i;
                if ((mask & bit) == 0) continue;
                int color = influenceFactions.getCompoundTagAt(i).getInteger("Color");
                int dash = 0xBF000000 | color;
                boolean west = x == 0 || (influence[index - 1] & bit) == 0;
                boolean east = x == side - 1 || (influence[index + 1] & bit) == 0;
                boolean north = z == 0 || (influence[index - side] & bit) == 0;
                boolean south = z == side - 1 || (influence[index + side] & bit) == 0;
                drawRect(left, top, right, bottom, 0x0B000000 | color);
                for (int d = i % 5; (west || east) && top + d < bottom; d += 5) {
                    if (west) drawRect(left + 2, top + d, left + 3, top + d + 1, dash);
                    if (east) drawRect(right - 3, top + d, right - 2, top + d + 1, dash);
                }
                for (int d = i % 5; (north || south) && left + d < right; d += 5) {
                    if (north) drawRect(left + d, top + 2, left + d + 1, top + 3, dash);
                    if (south) drawRect(left + d, bottom - 3, left + d + 1, bottom - 2, dash);
                }
            }
        }
    }

    private void drawTerrain() {
        int sub = hmggvcmob.military.AtlasTerrain.SUBDIVISIONS;
        int side = TerritoryAtlas.SIDE * sub;
        if (terrain.length != side * side) return;
        net.minecraft.client.renderer.Tessellator mesh = net.minecraft.client.renderer.Tessellator.instance;
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        mesh.startDrawingQuads();
        for (int z = 0; z < side; z++) {
            int top = chartY(z / (double)sub), bottom = chartY((z + 1) / (double)sub);
            if (bottom < mapY || top >= mapY + mapHeight || bottom <= top) continue;
            for (int x = 0; x < side; x++) {
                int left = chartX(x / (double)sub), right = chartX((x + 1) / (double)sub);
                if (right < mapX || left >= mapX + mapSize || right <= left) continue;
                int sample = terrain[z * side + x];
                if (sample == 0) continue;
                int north = z > 0 ? terrain[(z - 1) * side + x] : sample;
                int slope = north == 0 ? 0 : (sample >>> 24) - (north >>> 24);
                int shade = MathHelper.clamp_int(slope * 3, -33, 33);
                int r = MathHelper.clamp_int((sample >> 16 & 255) + shade, 0, 255);
                int g = MathHelper.clamp_int((sample >> 8 & 255) + shade, 0, 255);
                int b = MathHelper.clamp_int((sample & 255) + shade, 0, 255);
                mesh.setColorOpaque(r, g, b);
                mesh.addVertex(left, bottom, 0);
                mesh.addVertex(right, bottom, 0);
                mesh.addVertex(right, top, 0);
                mesh.addVertex(left, top, 0);
            }
        }
        mesh.draw();
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        org.lwjgl.opengl.GL11.glColor4f(1, 1, 1, 1);
    }

    private void drawPolitics() {
        int grid = TerritoryAtlas.SIDE;
        int[] sumX = new int[regions.tagCount() + 1], sumY = new int[sumX.length], count = new int[sumX.length];
        for (int z = 0; z < grid; z++) for (int x = 0; x < grid; x++) {
            int index = z * grid + x, region = tiles[index];
            int left = chartX(x), top = chartY(z), right = chartX(x + 1), bottom = chartY(z + 1);
            if (right < mapX || left >= mapX + mapSize || bottom < mapY || top >= mapY + mapHeight) continue;
            if (region == 0) {
                drawRect(left + 1, top + 1, left + 2, top + 2, 0xFF69737B);
                continue;
            }
            NBTTagCompound label = regions.getCompoundTagAt(region - 1);
            int color = label.getInteger("Color");
            drawRect(left, top, right, bottom, 0x57000000 | color);
            if (x == 0 || tiles[index - 1] != region) drawRect(left, top, left + 1, bottom, 0xD9000000 | color);
            if (z == 0 || tiles[index - grid] != region) drawRect(left, top, right, top + 1, 0xD9000000 | color);
            if (flags[index] != 0 || label.getBoolean("Contested")) {
                for (int dy = 0; dy < bottom - top; dy += 3) {
                    for (int dx = (dy + x + z) % 5; dx < right - left; dx += 5) {
                        drawRect(left + dx, top + dy, left + dx + 1, top + dy + 1, 0xBDEBC787);
                    }
                }
            }
            sumX[region] += (left + right) / 2;
            sumY[region] += (top + bottom) / 2;
            count[region]++;
        }
        for (int i = 1; i < count.length; i++) {
            if (count[i] < (zoom == 0 ? 10 : 5)) continue;
            String name = regions.getCompoundTagAt(i - 1).getString("Controller");
            int x = sumX[i] / count[i], y = sumY[i] / count[i] - 10;
            if (insideChart(x, y)) drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(name, mapSize / 3),
                    x, y, 0xFFF0EAD8);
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
        NBTTagCompound nearest = null;
        int distance = 56;
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound site = landmarks.getCompoundTagAt(i);
            if (eligibleOnly && !site.getBoolean("TravelSite")) continue;
            int dx = chartX(site.getInteger("X") / (double)scale) - x;
            int dy = chartY(site.getInteger("Z") / (double)scale) - y;
            int squared = Math.min(dx * dx + dy * dy, (dx + 6) * (dx + 6) + (dy + 5) * (dy + 5));
            if (squared < distance) {
                distance = squared;
                nearest = site;
            }
        }
        return nearest;
    }

    private void chartDetails(NBTTagCompound marker, int region, int mask) {
        int x = mapX + mapSize + 9, y = bodyY + 27, w = bodyX + bodyW - x - 4;
        int end = bodyY + bodyH - 23;
        if (showLegend) {
            int row = 0;
            for (TravelMark mark : TravelMark.values()) {
                if (row++ < chartOffset || y + 11 > end) continue;
                mark.draw(x + 5, y + 4);
                y = lines(text(mark.label), x + 13, y, w - 13, end, FieldMenuStyle.INK) + 2;
            }
            for (AtlasSymbol symbol : AtlasSymbol.values()) {
                if (row++ < chartOffset || y + 11 > end) continue;
                symbol.draw(x + 5, y + 4, FieldMenuStyle.INK);
                y = lines(text("symbol." + symbol.name().toLowerCase(Locale.ROOT)), x + 13, y, w - 13, end, FieldMenuStyle.INK) + 2;
            }
            y = lines(text("political_boundary"), x, y, w, end, FieldMenuStyle.MUTED);
            y = lines(text("military_boundary"), x, y, w, end, FieldMenuStyle.MUTED);
            lines(text("legend_frontier"), x, y, w, end, FieldMenuStyle.MUTED);
            return;
        }
        List<String> detail = new ArrayList<>();
        if (marker != null) {
            detail.add("\u00a76" + SettlementNames.name(marker));
            detail.add(kind(marker) + "  |  " + marker.getString("Controller"));
            detail.add(text("coordinates", blockX(marker), blockZ(marker)));
            detail.addAll(travelDetails(marker));
        } else if (region > 0) {
            NBTTagCompound label = regions.getCompoundTagAt(region - 1);
            detail.add("\u00a76" + label.getString("Controller"));
            detail.add(text("climate." + label.getString("Climate")));
            if (label.getBoolean("Contested")) detail.add(text("contested"));
        }
        if (feedbackUntil > tick && feedback.startsWith("travel_")) detail.add("\u00a76" + text(feedback));
        detail.add("");
        detail.add("\u00a76" + text("recognition"));
        for (int i = 0; i < influenceFactions.tagCount(); i++) {
            if ((mask & (1 << i)) != 0) detail.add(influenceFactions.getCompoundTagAt(i).getString("Name"));
        }
        if (mask == 0) detail.add(text("recognition_none"));
        chartOffset = drawDetail(detail, x, y, w, end, chartOffset);
    }

    private List<String> travelDetails(NBTTagCompound row) {
        List<String> detail = new ArrayList<>();
        String reason = row.getString("Travel");
        detail.add(text("travel_reputation", signed(row.getInteger("Reputation"))));
        detail.add((TravelMark.forReason(reason) == TravelMark.READY ? "\u00a7a" : "\u00a7e") + text(reason));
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

    private void checkArrival() {
        MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_REFRESH, 0, 0, destination);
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
        GL11.glPushMatrix();
        GL11.glTranslatef(x + 6, y + 7, 0);
        GL11.glScalef(2, 2, 1);
        FactionInsignia.fromKey(faction.getString("Insignia")).draw(0, 0, primary);
        GL11.glPopMatrix();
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

    private boolean catalog() { return page == SETTLEMENTS || page == SITES; }
    private int catalogWidth() { return Math.min(300, bodyW * 46 / 100); }
    private int catalogRows() { return Math.max(1, (bodyH - 70) / 24); }
    private int blockX(NBTTagCompound row) { return data.getInteger("OriginX") + row.getInteger("X"); }
    private int blockZ(NBTTagCompound row) { return data.getInteger("OriginZ") + row.getInteger("Z"); }
    private String kind(NBTTagCompound row) { return text("kind." + row.getString("Kind")); }

    private void updateLocations() {
        String selected = locationSelection < locations.size() ? locations.get(locationSelection).getString("Id") : "";
        locations.clear();
        if (!catalog()) return;
        boolean civilian = page == SETTLEMENTS;
        List<NBTTagCompound> matching = new ArrayList<>();
        if (!outpost.getString("Id").isEmpty() && outpost.getBoolean("Civilian") == civilian) matching.add(outpost);
        for (int i = 0; i < landmarks.tagCount(); i++) {
            NBTTagCompound row = landmarks.getCompoundTagAt(i);
            if (row.getBoolean("Civilian") == civilian && !outpost.getString("Id").equals(row.getString("Id"))) matching.add(row);
        }
        String owner = filterValue(ownerFilters, factionFilter), type = filterValue(kindFilters, kindFilter);
        ownerFilters.clear();
        kindFilters.clear();
        for (NBTTagCompound site : matching) {
            String controller = site.getString("Controller"), kind = kind(site);
            if (!ownerFilters.contains(controller)) ownerFilters.add(controller);
            if (!kindFilters.contains(kind)) kindFilters.add(kind);
        }
        ownerFilters.sort(String.CASE_INSENSITIVE_ORDER);
        kindFilters.sort(String.CASE_INSENSITIVE_ORDER);
        factionFilter = ownerFilters.indexOf(owner) + 1;
        kindFilter = kindFilters.indexOf(type) + 1;
        String searchTerm = query.toLowerCase(Locale.ROOT).trim();
        for (NBTTagCompound site : matching) {
            if (factionFilter > 0 && !owner.equals(site.getString("Controller"))
                    || kindFilter > 0 && !type.equals(kind(site))
                    || !SettlementNames.name(site).toLowerCase(Locale.ROOT).contains(searchTerm)
                    || travelFilter == 1 && !site.getBoolean("TravelSite")
                    || travelFilter == 2 && !"travel_ready".equals(site.getString("Travel"))
                    || captureFilter == 1 && !site.getBoolean("Contested")
                    || captureFilter == 2 && !site.getBoolean("Claim")) continue;
            locations.add(site);
        }
        java.util.Comparator<NBTTagCompound> distance = java.util.Comparator.comparingInt(site -> site.getInteger("Distance"));
        java.util.Comparator<NBTTagCompound> order;
        switch (sort) {
            case 1: order = java.util.Comparator.comparingInt(site -> -site.getInteger("Size")); break;
            case 2: order = java.util.Comparator.comparing(site -> site.getString("Controller"), String.CASE_INSENSITIVE_ORDER); break;
            case 3: order = java.util.Comparator.comparingInt(site -> -site.getInteger("Strategic")); break;
            default: order = distance;
        }
        locations.sort(order.thenComparing(distance).thenComparing(site -> site.getString("Id")));
        locationSelection = 0;
        for (int i = 0; i < locations.size(); i++) if (selected.equals(locations.get(i).getString("Id"))) locationSelection = i;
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
            case TRAVEL_FILTER: return text("filter_travel." + travelFilter);
            case CAPTURE_FILTER: return text("filter_capture." + captureFilter);
            default: return text("sort." + sort);
        }
    }

    private void changeFilter(int button) {
        switch (button) {
            case FACTION_FILTER: factionFilter = (factionFilter + 1) % (ownerFilters.size() + 1); break;
            case KIND_FILTER: kindFilter = (kindFilter + 1) % (kindFilters.size() + 1); break;
            case TRAVEL_FILTER: travelFilter = (travelFilter + 1) % 3; break;
            case CAPTURE_FILTER: captureFilter = (captureFilter + 1) % 3; break;
            default: sort = (sort + 1) % 4;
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
            drawRect(listX, rowY, listX + 2, rowY + 22, color);
            AtlasSymbol.of(site).draw(listX + 11, rowY + 11, color);
            String location = blockX(site) + ", " + blockZ(site) + "  |  " + text("distance_short", site.getInteger("Distance"));
            fontRendererObj.drawString(trim(SettlementNames.name(site), width - 31), listX + 20, rowY + 2, FieldMenuStyle.INK);
            fontRendererObj.drawString(trim(location, width - 31), listX + 20, rowY + 12, FieldMenuStyle.MUTED);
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
        detail.add(text("controller", site.getString("Controller")));
        if (!site.getString("Civilization").isEmpty()) detail.add(text("origin", factionName(site.getString("Civilization"))));
        detail.add(text("coordinates", blockX(site), blockZ(site)) + "  |  " + text("distance_short", site.getInteger("Distance")));
        int[] region = site.getIntArray("Region");
        if (region.length == 2) detail.add(text("region", text("climate." + site.getString("Climate")), region[0], region[1]));
        detail.add(text("occupation." + site.getString("State").toLowerCase(Locale.ROOT)));
        detail.add((TravelMark.forReason(site.getString("Travel")) == TravelMark.READY ? "\u00a7a" : "\u00a77")
                + text(site.getString("Travel")));
        if (site.getBoolean("Garrison")) detail.add(text("garrison_present"));
        NBTTagList services = site.getTagList("ServiceRoles", 8);
        if (services.tagCount() == 0) detail.add(text("stations", site.getInteger("Services")));
        else {
            List<String> roles = new ArrayList<>();
            for (int i = 0; i < services.tagCount(); i++) {
                String role = services.getStringTagAt(i);
                String key = "gvc.military.gui.role." + role;
                String localized = I18n.format(key);
                roles.add(localized.equals(key) ? hmggvcmob.military.SiteNames.fallback(role) : localized);
            }
            detail.add(text("station_roles", String.join(", ", roles)));
        }
        detail.add("");
        detail.add("\u00a76" + text("capture_section"));
        detail.add(text(site.getString("CaptureReason")));
        if (site.getBoolean("Contested")) {
            int step = Math.max(1, site.getInteger("PhaseTicks")), progress = site.getInteger("CaptureTicks");
            detail.add(text(progress >= step ? "raising" : "lowering", (progress % step) * 100 / step));
            int pressure = site.getInteger("CapturePressure");
            detail.add(pressure == 0 ? text("blocked") : text("pressure", pressure));
        }
        if (site.getBoolean("Claim") || site.getBoolean("Neutralize")) {
            appendConsequences(detail, site, "CaptureStart", "capture_start_forecast");
            appendConsequences(detail, site, "CaptureFinish", "capture_finish_forecast");
        }
        detail.add("");
        detail.add("\u00a76" + text("travel_action"));
        detail.addAll(travelDetails(site));
        int detailX = bodyX + width + 8, detailW = bodyW - width - 14;
        if (site.getString("Id").equals(confirmCapture) || feedbackUntil > tick && feedback.startsWith("capture_")) {
            String message = site.getString("Id").equals(confirmCapture) ? text("confirm_warning")
                    : ("capture_started".equals(feedback) || "capture_cancelled".equals(feedback)
                    ? I18n.format("gvc.military.result." + feedback) : text(feedback));
            bottom -= 22;
            lines(message, detailX, bottom + 1, detailW, bottom + 22, FieldMenuStyle.GOLD);
        }
        drawDetail(detail, detailX, y, detailW, bottom);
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
            if (button.id >= FACTION_FILTER && button.id <= SORT) {
                drawHoveringText(java.util.Collections.singletonList(filterLabel(button.id)), x, y, fontRendererObj);
                return;
            }
            if (button.id == START && !button.enabled && selectedLocation() != null) {
                drawHoveringText(fontRendererObj.listFormattedStringToWidth(text(selectedLocation().getString("CaptureReason")), 195), x, y, fontRendererObj);
                return;
            }
        }
        if (x < bodyX || x >= bodyX + catalogWidth() || y < bodyY + 44) return;
        int line = (y - bodyY - 44) / 24;
        if (line >= catalogRows() || locationOffset + line >= locations.size()) return;
        NBTTagCompound site = locations.get(locationOffset + line);
        drawHoveringText(java.util.Arrays.asList(SettlementNames.name(site), kind(site), site.getString("Controller")), x, y, fontRendererObj);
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
            drawRect(bodyX + 8, rowY + 4, bodyX + 13, rowY + 10, row.getInteger("Color") | 0xFF000000);
            fontRendererObj.drawString(trim(regionName(row), listWidth - 21), bodyX + 17, rowY + 3, FieldMenuStyle.INK);
        }
        NBTTagCompound row = regions.getCompoundTagAt(Math.min(locationSelection, regions.tagCount() - 1));
        List<String> detail = new ArrayList<>();
        detail.add(regionName(row));
        detail.add(text("controller", row.getString("Controller")));
        if (row.getBoolean("Contested")) detail.add(text("contested"));
        String founding = factionName(row.getString("Civilization"));
        if (!founding.isEmpty()) detail.add(text("origin", founding));
        NBTTagList influence = row.getTagList("Influence", 10);
        for (int i = 0; i < influence.tagCount(); i++) {
            NBTTagCompound power = influence.getCompoundTagAt(i);
            detail.add(text("influence", power.getString("Name"), power.getInteger("Score")));
        }
        drawDetail(detail, bodyX + listWidth + 8, y + 2, bodyW - listWidth - 14, bottom);
    }

    private String regionName(NBTTagCompound row) {
        int[] coords = row.getIntArray("Coordinates");
        return text("region", text("climate." + row.getString("Climate")), coords[0], coords[1]);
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
            }
        } else if (page == ATLAS && insideChart(x, y)) {
            NBTTagCompound marker = markerAt(x, y);
            if (marker != null) {
                destination = marker.getString("Id");
                chartOffset = 0;
                if ("travel_check".equals(marker.getString("Travel"))) checkArrival();
                updateButtons();
            } else {
                dragStartX = x - dragX;
                dragStartY = y - dragY;
                draggingMap = true;
            }
        }
    }

    @Override protected void mouseClickMove(int x, int y, int button, long duration) {
        if (draggingMap && button == 0) {
            dragX = MathHelper.clamp_int(x - dragStartX, -mapSize, mapSize);
            dragY = MathHelper.clamp_int(y - dragStartY, -mapHeight, mapHeight);
        }
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        super.mouseMovedOrUp(x, y, button);
        if (!draggingMap || button != 0) return;
        draggingMap = false;
        int scale = data.getInteger("Scale");
        int dx = Math.round(dragX * columns() / (float)mapSize);
        int dz = Math.round(dragY * rows() / (float)mapHeight);
        if (dx == 0 && dz == 0) { dragX = dragY = 0; return; }
        int bx = data.getInteger("OriginX") + (TerritoryAtlas.SIDE / 2 - dx) * scale;
        int bz = data.getInteger("OriginZ") + (TerritoryAtlas.SIDE / 2 - dz) * scale;
        MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_PAN, bx, bz, "");
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int delta = wheel > 0 ? -1 : 1;
        if (page == ATLAS && insideChart(x, y)) zoom(-delta);
        else if (page == ATLAS && x > mapX + mapSize) {
            chartOffset = Math.max(0, Math.min(chartOffset + delta, showLegend ? TravelMark.values().length + AtlasSymbol.values().length - 1 : 28));
        } else if (catalog() && x < bodyX + catalogWidth()) {
            locationOffset = Math.max(0, Math.min(locations.size() - catalogRows(), locationOffset + delta));
        } else if (!catalog() && page != ATLAS && x < bodyX + rosterWidth()) {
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
