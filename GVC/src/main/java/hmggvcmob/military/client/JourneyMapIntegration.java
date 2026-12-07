package hmggvcmob.military.client;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.MilitaryRelations;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.config.Configuration;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Optional client integration with the API shipped in JourneyMap 6 for Forge 1.7.10. */
public final class JourneyMapIntegration {
    private static final String OWNER = GVCMobPlus.modid;
    private static final String API = "journeymap.api.v2.";
    private static JourneyMapIntegration instance;
    private final Map<String, ResourceLocation> icons = new HashMap<>();
    private Bridge bridge;
    private LegacyMarkers legacy;
    private WorldClient world;
    private int ticks, fingerprint;
    private boolean attempted, territories, influence, settlements, radar, published;
    private float opacity;

    static void register() {
        if (!Loader.isModLoaded("journeymap")) return;
        instance = new JourneyMapIntegration();
        Configuration settings = new Configuration(new File(Minecraft.getMinecraft().mcDataDir, "config/gvc-journeymap.cfg"));
        settings.load();
        instance.territories = settings.getBoolean("territories", "overlays", true, "Show regional boundaries on the JourneyMap fullscreen map.");
        instance.influence = settings.getBoolean("militaryInfluence", "overlays", false, "Show military recognition on JourneyMap fullscreen (version 6).");
        instance.settlements = settings.getBoolean("settlements", "overlays", true, "Show settlement markers on JourneyMap.");
        instance.radar = settings.getBoolean("factionRadarIcons", "overlays", true, "Use faction insignia for GVCO soldiers on the JourneyMap radar.");
        instance.opacity = settings.getFloat("territoryOpacity", "overlays", .26F, .04F, .7F, "Opacity of the faction fill layer.");
        if (settings.hasChanged()) settings.save();
        FMLCommonHandler.instance().bus().register(instance);
    }

    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getMinecraft();
        if (world != client.theWorld) {
            clear();
            world = client.theWorld;
            ticks = 0;
        }
        if (world == null || client.thePlayer == null) return;
        if (!attempted) {
            attempted = true;
            try {
                bridge = new Bridge();
                if (radar) bridge.subscribe(this::radar);
            } catch (ReflectiveOperationException | LinkageError unsupported) {
                bridge = null;
                try {
                    legacy = new LegacyMarkers();
                    FMLLog.info("[GVC map] JourneyMap 5 supports settlement waypoints, with native overlays and faction radar icons available on JourneyMap 6.");
                } catch (ReflectiveOperationException | LinkageError absent) {
                    FMLLog.info("[GVC map] JourneyMap overlay API unavailable: %s", unsupported.toString());
                }
            }
        }
        if ((bridge != null && (territories || influence || settlements) || legacy != null && settlements) && ++ticks % 60 == 1
                && !(client.currentScreen instanceof TerritoryAtlasScreen)) {
            int[] center = bridge == null ? null : bridge.viewport(world.provider.dimensionId);
            if (center == null) MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC, 0);
            else MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC, center[0], center[1], "viewport");
        }
    }

    static void accept(NBTTagCompound update) {
        if (instance != null && (instance.bridge != null || instance.legacy != null)) instance.update(update);
    }

    private void radar(Object event) {
        if (!radar || bridge == null) return;
        try {
            Object wrapped = bridge.wrappedEntity.invoke(event);
            Entity entity = (Entity)((WeakReference<?>)bridge.entityRef.invoke(wrapped)).get();
            if (!(entity instanceof EntityMilitaryUnit)) return;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
            String faction = unit.faction();
            if (faction.isEmpty()) return;
            ResourceLocation image = icons.computeIfAbsent(faction, id -> new ResourceLocation("gvcmob",
                    "textures/gui/map/radar/" + FactionInsignia.fromKey(MilitaryRelations.insignia(id)).name().toLowerCase(java.util.Locale.ROOT) + ".png"));
            bridge.entityIcon.invoke(wrapped, image);
            bridge.entityColor.invoke(wrapped, MilitaryRelations.color(faction));
        } catch (ReflectiveOperationException failure) {
            if (radar) FMLLog.warning("[GVC map] JourneyMap radar callback failed: %s", failure.toString());
            radar = false;
        }
    }

    private void update(NBTTagCompound update) {
        if (world == null || update.getInteger("Dimension") != world.provider.dimensionId || !territories && !influence && !settlements) return;
        int[] tiles = update.getIntArray("Tiles"), flags = update.getIntArray("Flags");
        NBTTagList regions = update.getTagList("Regions", 10), sites = update.getTagList("Landmarks", 10);
        int x0 = update.getInteger("OriginX"), z0 = update.getInteger("OriginZ"), step = update.getInteger("Scale");
        int[] recognition = update.getIntArray("MilitaryInfluence");
        NBTTagList powers = update.getTagList("InfluenceFactions", 10);
        int hash = 31 * Arrays.hashCode(tiles) + Arrays.hashCode(flags);
        if (influence) hash = 31 * hash + Arrays.hashCode(recognition) + powers.hashCode();
        hash = 31 * (31 * (31 * hash + x0) + z0) + step;
        for (int i = 0; i < regions.tagCount(); i++) {
            NBTTagCompound row = regions.getCompoundTagAt(i);
            hash = 31 * hash + row.getInteger("Color") + (row.getBoolean("Contested") ? 1 : 0) + row.getString("Controller").hashCode();
        }
        for (int i = 0; i < sites.tagCount(); i++) {
            NBTTagCompound row = sites.getCompoundTagAt(i);
            hash = 31 * hash + row.getString("Id").hashCode() + row.getString("Controller").hashCode()
                    + row.getInteger("Color") + (row.getBoolean("Contested") ? 1 : 0);
        }
        if (published && hash == fingerprint) return;
        if (legacy != null && !legacy.loaded()) return;
        clear();
        if (step <= 0 || tiles.length != TerritoryAtlas.SIDE * TerritoryAtlas.SIDE) return;
        try {
            int dimension = world.provider.dimensionId;
            int side = TerritoryAtlas.SIDE;
            if (territories && bridge != null) {
                boolean[] covered = new boolean[tiles.length];
                for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                    int index = z * side + x, region = tiles[index], frontier = flags[index];
                    if (region == 0 || covered[index]) continue;
                    int width = 1, height = 1;
                    while (x + width < side && matches(tiles, flags, covered, index + width, region, frontier)) width++;
                    outer: while (z + height < side) {
                        for (int col = 0; col < width; col++) {
                            if (!matches(tiles, flags, covered, index + height * side + col, region, frontier)) break outer;
                        }
                        height++;
                    }
                    for (int row = 0; row < height; row++) Arrays.fill(covered, index + row * side, index + row * side + width, true);
                    NBTTagCompound label = regions.getCompoundTagAt(region - 1);
                    boolean contested = frontier != 0 || label.getBoolean("Contested");
                    bridge.polygon(dimension, x0 + x * step, z0 + z * step, width * step, height * step, label.getInteger("Color"),
                            contested, opacity, label.getString("Controller"), false);
                }
            }
            if (influence && bridge != null && recognition.length == tiles.length) {
                for (int p = 0; p < powers.tagCount(); p++) {
                    NBTTagCompound power = powers.getCompoundTagAt(p);
                    int bit = 1 << p;
                    boolean[] covered = new boolean[tiles.length];
                    for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                        int index = z * side + x;
                        if ((recognition[index] & bit) == 0 || covered[index]) continue;
                        int width = 1, height = 1;
                        while (x + width < side && contains(recognition, covered, index + width, bit)) width++;
                        outer: while (z + height < side) {
                            for (int col = 0; col < width; col++) {
                                if (!contains(recognition, covered, index + height * side + col, bit)) break outer;
                            }
                            height++;
                        }
                        for (int row = 0; row < height; row++) Arrays.fill(covered, index + row * side, index + row * side + width, true);
                        bridge.polygon(dimension, x0 + x * step, z0 + z * step, width * step, height * step,
                                power.getInteger("Color"), false, .13F, textInfluence(power), true);
                    }
                }
            }
            if (settlements) for (int i = 0; i < sites.tagCount(); i++) {
                NBTTagCompound site = sites.getCompoundTagAt(i);
                int x = x0 + site.getInteger("X"), y = site.getInteger("Y"), z = z0 + site.getInteger("Z");
                if (bridge != null) bridge.marker(dimension, x, y, z, site);
                else legacy.marker(dimension, x, y, z, site);
            }
            fingerprint = hash;
            published = true;
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] JourneyMap overlay update failed: %s", failure.toString());
            clear();
            territories = influence = settlements = false;
        }
    }

    private static boolean contains(int[] masks, boolean[] covered, int index, int bit) {
        return !covered[index] && (masks[index] & bit) != 0;
    }

    private static String textInfluence(NBTTagCompound power) {
        return I18n.format("gvc.atlas.jm_influence_name", power.getString("Name"));
    }

    private static boolean matches(int[] tiles, int[] flags, boolean[] covered, int index, int region, int frontier) {
        return !covered[index] && tiles[index] == region && flags[index] == frontier;
    }

    private void clear() {
        try {
            if (bridge != null) bridge.removeAll.invoke(bridge.api, OWNER);
            if (legacy != null) legacy.clear();
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove JourneyMap overlays: %s", failure.toString());
        }
        published = false;
    }

    /** JourneyMap 5 has only a waypoint store. These markers remain in memory. */
    private static final class LegacyMarkers {
        private final Object store, normal;
        private final Constructor<?> waypoint;
        private final Method add, remove, dirty, readOnly, hasLoaded, getAll;
        private final List<Object> markers = new ArrayList<>();

        LegacyMarkers() throws ReflectiveOperationException {
            Class<?> manager = Class.forName("journeymap.client.waypoint.WaypointStore");
            Class<?> type = Class.forName("journeymap.client.model.Waypoint");
            Class<?> kind = Class.forName("journeymap.client.model.Waypoint$Type");
            normal = kind.getField("Normal").get(null);
            store = manager.getMethod("instance").invoke(null);
            waypoint = type.getConstructor(String.class, int.class, int.class, int.class, java.awt.Color.class, kind, Integer.class);
            add = manager.getMethod("add", type);
            remove = manager.getMethod("remove", type);
            getAll = manager.getMethod("getAll");
            hasLoaded = manager.getMethod("hasLoaded");
            dirty = type.getMethod("setDirty", boolean.class);
            readOnly = type.getMethod("setReadOnly", boolean.class);
        }

        boolean loaded() {
            try { return Boolean.TRUE.equals(hasLoaded.invoke(store)); }
            catch (ReflectiveOperationException unavailable) { return false; }
        }

        void marker(int dim, int x, int y, int z, NBTTagCompound site) throws ReflectiveOperationException {
            String name = "GVCO · " + SettlementNames.name(site) + " · " + site.getString("Controller");
            Object marker = waypoint.newInstance(name, x, y, z, new java.awt.Color(site.getInteger("Color")), normal, dim);
            readOnly.invoke(marker, true);
            dirty.invoke(marker, false);
            add.invoke(store, marker);
            markers.add(marker);
        }

        void clear() throws ReflectiveOperationException {
            java.util.Collection<?> current = (java.util.Collection<?>)getAll.invoke(store);
            for (Object marker : markers) {
                if (current.stream().anyMatch(candidate -> marker == candidate)) remove.invoke(store, marker);
            }
            markers.clear();
        }
    }

    private static final class Bridge {
        final Object api;
        final Constructor<?> point, polygon, shape, regionOverlay, markerOverlay, mapImage;
        final Method show, removeAll, dimension, title, group, activeUis;
        final Method fill, stroke, fillOpacity, strokeOpacity, imageWidth, imageHeight, centerAnchors;
        final Method wrappedEntity, entityRef, entityIcon, entityColor;
        final Method uiState, pointX, pointZ;
        final java.lang.reflect.Field mapActive, mapCenter, mapDimension;
        final Class<?> eventRegistry, eventClass;
        final Object fullscreen, iconsOn;

        Bridge() throws ReflectiveOperationException {
            Class<?> client = Class.forName("journeymap.api.client.impl.ClientAPI");
            Class<?> location = type("common.util.BlockPos"), poly = type("client.model.MapPolygon");
            Class<?> style = type("client.model.ShapeProperties"), image = type("client.model.MapImage");
            Class<?> overlay = type("client.display.Overlay"), ui = type("common.Context$UI");
            api = client.getField("INSTANCE").get(null);
            point = location.getConstructor(int.class, int.class, int.class);
            polygon = poly.getConstructor(List.class);
            shape = style.getConstructor();
            regionOverlay = type("client.display.PolygonOverlay").getConstructor(String.class, int.class, style, poly);
            markerOverlay = type("client.display.MarkerOverlay").getConstructor(String.class, location, image);
            mapImage = image.getConstructor(BufferedImage.class);
            show = client.getMethod("show", type("client.display.Displayable"));
            removeAll = client.getMethod("removeAll", String.class);
            dimension = overlay.getMethod("setDimension", int.class);
            title = overlay.getMethod("setTitle", String.class);
            group = overlay.getMethod("setOverlayGroupName", String.class);
            fullscreen = Array.newInstance(ui, 1);
            Array.set(fullscreen, 0, ui.getField("Fullscreen").get(null));
            iconsOn = Array.newInstance(ui, 2);
            Array.set(iconsOn, 0, ui.getField("Fullscreen").get(null));
            Array.set(iconsOn, 1, ui.getField("Minimap").get(null));
            activeUis = overlay.getMethod("setActiveUIs", fullscreen.getClass());
            uiState = client.getMethod("getUIState", ui);
            Class<?> state = type("client.util.UIState");
            mapActive = state.getField("active");
            mapCenter = state.getField("mapCenter");
            mapDimension = state.getField("dimension");
            pointX = location.getMethod("getX");
            pointZ = location.getMethod("getZ");
            fill = style.getMethod("setFillColor", int.class);
            stroke = style.getMethod("setStrokeColor", int.class);
            fillOpacity = style.getMethod("setFillOpacity", float.class);
            strokeOpacity = style.getMethod("setStrokeOpacity", float.class);
            imageWidth = image.getMethod("setDisplayWidth", double.class);
            imageHeight = image.getMethod("setDisplayHeight", double.class);
            centerAnchors = image.getMethod("centerAnchors");
            Class<?> entity = type("client.entity.WrappedEntity");
            wrappedEntity = type("client.event.EntityRadarUpdateEvent").getMethod("getWrappedEntity");
            entityRef = entity.getMethod("getEntityRef");
            entityIcon = entity.getMethod("setEntityIconLocation", ResourceLocation.class);
            entityColor = entity.getMethod("setColor", int.class);
            eventRegistry = type("common.event.ClientEventRegistry");
            eventClass = type("common.event.impl.Event");
        }

        private static Class<?> type(String name) throws ClassNotFoundException { return Class.forName(API + name); }

        void subscribe(Consumer<Object> handler) throws ReflectiveOperationException {
            Object radarEvent = eventRegistry.getField("ENTITY_RADAR_UPDATE_EVENT").get(null);
            eventClass.getMethod("subscribe", String.class, Consumer.class).invoke(radarEvent, OWNER, handler);
        }

        int[] viewport(int dimension) {
            try {
                Object state = uiState.invoke(api, Array.get(fullscreen, 0));
                if (state == null || !mapActive.getBoolean(state) || mapDimension.getInt(state) != dimension) return null;
                Object center = mapCenter.get(state);
                return center == null ? null : new int[]{(Integer)pointX.invoke(center), (Integer)pointZ.invoke(center)};
            } catch (ReflectiveOperationException unavailable) {
                return null;
            }
        }

        void polygon(int dim, int x, int z, int w, int h, int color, boolean contested, float alpha, String name, boolean influence)
                throws ReflectiveOperationException {
            List<Object> points = new ArrayList<>(4);
            points.add(point.newInstance(x, 64, z));
            points.add(point.newInstance(x + w, 64, z));
            points.add(point.newInstance(x + w, 64, z + h));
            points.add(point.newInstance(x, 64, z + h));
            Object style = shape.newInstance();
            fill.invoke(style, color);
            stroke.invoke(style, contested ? 0xEBC787 : color);
            fillOpacity.invoke(style, contested ? alpha * .65F : alpha);
            strokeOpacity.invoke(style, influence ? .15F : contested ? .82F : .42F);
            Object region = regionOverlay.newInstance(OWNER, dim, style, polygon.newInstance(points));
            title.invoke(region, contested ? name + " · " + I18n.format("gvc.atlas.contested") : name);
            group.invoke(region, I18n.format(influence ? "gvc.atlas.jm_influence" : "gvc.atlas.jm_territories"));
            activeUis.invoke(region, fullscreen);
            show.invoke(api, region);
        }

        void marker(int dim, int x, int y, int z, NBTTagCompound site) throws ReflectiveOperationException {
            Object image = mapImage.newInstance(AtlasSymbol.of(site).image(site.getInteger("Color")));
            imageWidth.invoke(image, 13D);
            imageHeight.invoke(image, 13D);
            centerAnchors.invoke(image);
            Object marker = markerOverlay.newInstance(OWNER, point.newInstance(x, y, z), image);
            dimension.invoke(marker, dim);
            title.invoke(marker, SettlementNames.name(site) + " · " + site.getString("Controller"));
            group.invoke(marker, I18n.format("gvc.atlas.jm_settlements"));
            activeUis.invoke(marker, iconsOn);
            show.invoke(api, marker);
        }
    }
}
