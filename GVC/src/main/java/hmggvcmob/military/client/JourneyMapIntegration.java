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
    private Bridge bridge;
    private LegacyMarkers legacy;
    private WorldClient world;
    private int ticks;
    private NBTTagCompound lastGeography;
    private final Map<String, Marker> activeMarkers = new HashMap<>();
    private final List<Object> areas = new ArrayList<>();
    private boolean attempted, territories, influence, settlements, radar;
    private float opacity;

    static void register() {
        if (!Loader.isModLoaded("journeymap")) return;
        instance = new JourneyMapIntegration();
        Configuration settings = new Configuration(new File(Minecraft.getMinecraft().mcDataDir, "config/gvc-journeymap.cfg"));
        settings.load();
        instance.territories = settings.getBoolean("territories", "overlays", true, "Show current territorial control and contested areas on JourneyMap fullscreen.");
        instance.influence = settings.getBoolean("militaryInfluence", "overlays", false, "Show operational influence on JourneyMap fullscreen (version 6).");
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
        if ((bridge != null && (territories || influence || settlements) || legacy != null && settlements) && ++ticks % 60 == 1) {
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
            NBTTagCompound profile = MilitaryReputationHud.profile(faction);
            ResourceLocation image = FactionInsignia.map(profile.hasKey("Insignia") ? profile.getString("Insignia") : MilitaryRelations.insignia(faction));
            bridge.entityIcon.invoke(wrapped, image);
            bridge.entityColor.invoke(wrapped, profile.hasKey("Color") ? profile.getInteger("Color") : MilitaryRelations.color(faction));
        } catch (ReflectiveOperationException failure) {
            if (radar) FMLLog.warning("[GVC map] JourneyMap radar callback failed: %s", failure.toString());
            radar = false;
        }
    }

    private void update(NBTTagCompound update) {
        if (world == null || update.getInteger("Dimension") != world.provider.dimensionId) return;
        if (legacy != null && !legacy.loaded()) return;
        int x0 = update.getInteger("OriginX"), z0 = update.getInteger("OriginZ"), step = update.getInteger("Scale");
        if (step <= 0) return;
        int dim = world.provider.dimensionId;
        try {
            if (bridge != null && (territories || influence)) {
                NBTTagCompound geography = (NBTTagCompound)update.copy();
                geography.removeTag("Landmarks");
                geography.removeTag("Regions");
                geography.removeTag("Tiles");
                if (!geography.equals(lastGeography)) {
                    for (Object overlay : areas) bridge.remove.invoke(bridge.api, overlay);
                    areas.clear();
                    publishAreas(update, dim, x0, z0, step);
                    lastGeography = geography;
                }
            }
            if (settlements) {
                NBTTagList sites = update.getTagList("Landmarks", 10);
                java.util.Set<String> stale = new java.util.HashSet<>(activeMarkers.keySet());
                for (int i = 0; i < sites.tagCount(); i++) {
                    NBTTagCompound site = sites.getCompoundTagAt(i);
                    String id = site.getString("Id");
                    stale.remove(id);
                    NBTTagCompound marker = (NBTTagCompound)site.copy();
                    marker.setInteger("X", x0 + site.getInteger("X"));
                    marker.setInteger("Z", z0 + site.getInteger("Z"));
                    marker.removeTag("Reputation");
                    Marker previous = activeMarkers.get(id);
                    if (previous != null && marker.equals(previous.row)) continue;
                    removeMarker(id);
                    int x = marker.getInteger("X"), y = marker.getInteger("Y"), z = marker.getInteger("Z");
                    Object overlay = bridge == null ? legacy.marker(dim, x, y, z, marker) : bridge.marker(dim, x, y, z, marker);
                    activeMarkers.put(id, new Marker(marker, overlay));
                }
                for (String id : stale) removeMarker(id);
            }
        } catch (ReflectiveOperationException | java.io.IOException failure) {
            FMLLog.warning("[GVC map] JourneyMap overlay update failed: %s", failure.toString());
            clear();
            territories = influence = settlements = false;
        }
    }

    private void publishAreas(NBTTagCompound update, int dim, int west, int north, int step) throws ReflectiveOperationException {
        int[] control = update.getIntArray("Control"), flags = update.getIntArray("Flags");
        int[] operations = update.getIntArray("MilitaryInfluence");
        if (control.length != TerritoryAtlas.SIDE * TerritoryAtlas.SIDE || flags.length != control.length
                || operations.length != control.length) return;
        NBTTagList powers = update.getTagList("InfluenceFactions", 10);
        if (territories) {
            areas(control, dim, west, north, step, key -> powers.getCompoundTagAt(key - 1).getString("Name"),
                    key -> AtlasLayers.color(powers, key), opacity, "jm_territories");
            int[] front = new int[flags.length];
            for (int i = 0; i < flags.length; i++) front[i] = (flags[i] & TerritoryAtlas.CONTESTED) != 0 ? 2
                    : (flags[i] & TerritoryAtlas.NO_MANS_LAND) != 0 ? 1 : 0;
            areas(front, dim, west, north, step, key -> I18n.format("gvc.atlas." + (key == 2 ? "contested" : "no_mans_land")),
                    key -> key == 2 ? 0xF5BB71 : 0xBCB09C, .28F, "jm_frontier");
        }
        if (influence) {
            NBTTagList sets = update.getTagList("InfluenceSets", 10);
            int[][] membership = new int[sets.tagCount() + 1][];
            membership[0] = new int[0];
            for (int set = 1; set < membership.length; set++) membership[set] = sets.getCompoundTagAt(set - 1).getIntArray("Powers");
            for (int power = 1; power <= powers.tagCount(); power++) {
                int[] layer = new int[operations.length];
                for (int i = 0; i < operations.length; i++) for (int member : membership[operations[i]]) {
                    if (member == power) layer[i] = power;
                }
                areas(layer, dim, west, north, step,
                        key -> I18n.format("gvc.atlas.jm_influence_name", powers.getCompoundTagAt(key - 1).getString("Name")),
                        key -> AtlasLayers.color(powers, key), .13F, "jm_influence");
            }
        }
    }

    private void areas(int[] data, int dim, int west, int north, int step, java.util.function.IntFunction<String> name,
                       java.util.function.IntUnaryOperator color, float alpha, String layer) throws ReflectiveOperationException {
        int side = TerritoryAtlas.SIDE;
        boolean[] covered = new boolean[data.length];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int start = z * side + x, value = data[start];
            if (value == 0 || covered[start]) continue;
            int width = 1, height = 1;
            while (x + width < side && !covered[start + width] && data[start + width] == value) width++;
            outer: while (z + height < side) {
                for (int col = 0; col < width; col++) {
                    int cell = start + height * side + col;
                    if (covered[cell] || data[cell] != value) break outer;
                }
                height++;
            }
            for (int row = 0; row < height; row++) Arrays.fill(covered, start + row * side, start + row * side + width, true);
            areas.add(bridge.polygon(dim, west + x * step, north + z * step, width * step, height * step,
                    color.applyAsInt(value), alpha, name.apply(value), layer));
        }
    }

    private void removeMarker(String id) throws ReflectiveOperationException {
        Marker marker = activeMarkers.remove(id);
        if (marker == null) return;
        if (bridge != null) bridge.remove.invoke(bridge.api, marker.handle);
        else legacy.remove(marker.handle);
    }

    private static String markerTitle(NBTTagCompound site) {
        String result = SettlementNames.name(site) + " / " + SettlementNames.controller(site);
        if (site.getBoolean("Contested")) result += " / " + I18n.format("gvc.atlas.jm_siege");
        if (AtlasSymbol.canTravel(site)) result += " / " + I18n.format("gvc.atlas.jm_travel");
        return result;
    }

    private void clear() {
        try {
            if (bridge != null) bridge.removeAll.invoke(bridge.api, OWNER);
            else if (legacy != null) for (String id : new ArrayList<>(activeMarkers.keySet())) removeMarker(id);
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove JourneyMap overlays: %s", failure.toString());
        }
        activeMarkers.clear();
        areas.clear();
        lastGeography = null;
    }

    private static final class Marker {
        final NBTTagCompound row;
        final Object handle;
        Marker(NBTTagCompound row, Object handle) {
            this.row = row;
            this.handle = handle;
        }
    }

    /** JourneyMap 5 has only a waypoint store. These markers remain in memory. */
    private static final class LegacyMarkers {
        private final Object store, normal;
        private final Constructor<?> waypoint;
        private final Method add, remove, dirty, readOnly, hasLoaded, getAll;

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

        Object marker(int dim, int x, int y, int z, NBTTagCompound site) throws ReflectiveOperationException {
            Object marker = waypoint.newInstance("GVCO / " + markerTitle(site), x, y, z,
                    new java.awt.Color(site.getInteger("Color")), normal, dim);
            readOnly.invoke(marker, true);
            dirty.invoke(marker, false);
            add.invoke(store, marker);
            return marker;
        }

        void remove(Object marker) throws ReflectiveOperationException {
            java.util.Collection<?> current = (java.util.Collection<?>)getAll.invoke(store);
            if (current.stream().anyMatch(candidate -> marker == candidate)) remove.invoke(store, marker);
        }
    }

    private static final class Bridge {
        final Object api;
        final Constructor<?> point, polygon, shape, regionOverlay, markerOverlay, mapImage;
        final Method show, remove, removeAll, dimension, title, group, activeUis;
        final Method fill, stroke, fillOpacity, strokeOpacity, imageWidth, imageHeight, centerAnchors, anchorX;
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
            remove = client.getMethod("remove", type("client.display.Displayable"));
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
            anchorX = image.getMethod("setAnchorX", double.class);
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

        Object polygon(int dim, int x, int z, int w, int h, int color, float alpha, String name, String layer)
                throws ReflectiveOperationException {
            List<Object> points = new ArrayList<>(4);
            points.add(point.newInstance(x, 64, z));
            points.add(point.newInstance(x + w, 64, z));
            points.add(point.newInstance(x + w, 64, z + h));
            points.add(point.newInstance(x, 64, z + h));
            Object style = shape.newInstance();
            fill.invoke(style, color);
            stroke.invoke(style, color);
            fillOpacity.invoke(style, alpha);
            strokeOpacity.invoke(style, "jm_influence".equals(layer) ? .15F : .5F);
            Object region = regionOverlay.newInstance(OWNER, dim, style, polygon.newInstance(points));
            title.invoke(region, name);
            group.invoke(region, I18n.format("gvc.atlas." + layer));
            activeUis.invoke(region, fullscreen);
            show.invoke(api, region);
            return region;
        }

        Object marker(int dim, int x, int y, int z, NBTTagCompound site) throws ReflectiveOperationException, java.io.IOException {
            BufferedImage pixels = AtlasSymbol.of(site).image(site);
            Object image = mapImage.newInstance(pixels);
            imageWidth.invoke(image, pixels.getWidth() * .85D);
            imageHeight.invoke(image, 17D);
            centerAnchors.invoke(image);
            anchorX.invoke(image, 8.5D);
            Object marker = markerOverlay.newInstance(OWNER, point.newInstance(x, y, z), image);
            dimension.invoke(marker, dim);
            title.invoke(marker, markerTitle(site));
            group.invoke(marker, I18n.format("gvc.atlas.jm_settlements"));
            activeUis.invoke(marker, iconsOn);
            show.invoke(api, marker);
            return marker;
        }
    }
}
