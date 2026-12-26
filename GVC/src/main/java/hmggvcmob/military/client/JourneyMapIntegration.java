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
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** Optional client integration with the API shipped in JourneyMap 6 for Forge 1.7.10. */
public final class JourneyMapIntegration {
    private static final String OWNER = GVCMobPlus.modid;
    private static final String API = "journeymap.api.v2.";
    private static JourneyMapIntegration instance;
    private Bridge bridge;
    private LegacyMarkers legacy;
    private WorldClient world;
    private int ticks, requestedAt = -60;
    private Viewport requestedViewport;
    private int requestedPage;
    private String language = "";
    private final Map<String, Marker> activeMarkers = new HashMap<>();
    private final Map<String, Area> areas = new LinkedHashMap<>();
    private final Map<String, RegionLabel> labels = new LinkedHashMap<>();
    private boolean attempted, territories, settlements, radar;
    private boolean loggedFullscreenViewport, loggedTerritoryPage;
    private float opacity;
    private long geographyRefreshes, geographyNanos, geographyAdded, geographyRemoved;

    static void register() {
        if (!Loader.isModLoaded("journeymap")) return;
        instance = new JourneyMapIntegration();
        Configuration settings = new Configuration(new File(Minecraft.getMinecraft().mcDataDir, "config/gvc-journeymap.cfg"));
        settings.load();
        instance.territories = settings.getBoolean("territories", "overlays", true, "Show current territorial control and contested areas on JourneyMap fullscreen.");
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
            requestedAt = -60;
            requestedViewport = null;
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
                    FMLLog.info("[GVC map] JourneyMap native overlays unavailable; using waypoint-only fallback: %s",
                            unsupported.toString());
                } catch (ReflectiveOperationException | LinkageError absent) {
                    FMLLog.warning("[GVC map] JourneyMap overlay and waypoint APIs unavailable: %s; %s",
                            unsupported.toString(), absent.toString());
                }
            }
        }
        if (bridge != null && (territories || settlements) || legacy != null && settlements) requestMap();
    }

    private void requestMap() {
        if (++ticks % 10 != 1) return;
        Viewport viewport = bridge == null ? null : bridge.viewport(world.provider.dimensionId);
        if (viewport != null && !loggedFullscreenViewport) {
            FMLLog.info("[GVC map] Fullscreen viewport detected in dimension %d, span %d",
                    world.provider.dimensionId, viewport.span);
            loggedFullscreenViewport = true;
        }
        if (viewport == null && !settlements) return;
        boolean moved = !Objects.equals(viewport, requestedViewport);
        if (moved) {
            requestedPage = 0;
            requestedAt = ticks - 200;
        }
        int delay = requestedPage > 0 ? 4 : 200;
        if (ticks - requestedAt < delay) return;
        if (viewport == null) {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC, 0);
        } else {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC,
                    viewport.x, viewport.z, "map:" + viewport.span + ":" + requestedPage);
        }
        requestedViewport = viewport;
        requestedAt = ticks;
    }

    static void accept(NBTTagCompound update) {
        if (instance != null && (instance.bridge != null || instance.legacy != null)) instance.update(update);
    }

    static NBTTagCompound metrics() {
        NBTTagCompound metrics = new NBTTagCompound();
        if (instance == null) return metrics;
        int vertices = 0;
        for (Area area : instance.areas.values()) {
            for (int[] ring : area.rings) vertices += ring.length / 2;
        }
        metrics.setInteger("Polygons", instance.areas.size());
        metrics.setInteger("Vertices", vertices);
        metrics.setInteger("RegionLabels", instance.labels.size());
        metrics.setInteger("SettlementMarkers", instance.activeMarkers.size());
        metrics.setLong("GeographyRefreshes", instance.geographyRefreshes);
        metrics.setLong("GeographyNanos", instance.geographyNanos);
        metrics.setLong("GeographyAdded", instance.geographyAdded);
        metrics.setLong("GeographyRemoved", instance.geographyRemoved);
        return metrics;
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
        String currentLanguage = Minecraft.getMinecraft().gameSettings.language;
        boolean languageChanged = !currentLanguage.equals(language);
        language = currentLanguage;
        if (bridge != null && territories && update.hasKey("Territories")) {
            long started = System.nanoTime();
            try {
                publishTerritories(update, dim);
                if (!loggedTerritoryPage) {
                    FMLLog.info("[GVC map] Received territory page %d with %d regional records",
                            update.getInteger("TerritoriesPage"), update.getTagList("Territories", 10).tagCount());
                    loggedTerritoryPage = true;
                }
                if (requestedViewport != null && requestedViewport.x == update.getInteger("MapCenterX")
                        && requestedViewport.z == update.getInteger("MapCenterZ")
                        && requestedViewport.span == update.getInteger("MapSpan")) {
                    boolean more = update.getBoolean("TerritoriesMore");
                    requestedPage = more ? update.getInteger("TerritoriesPage") + 1 : 0;
                    requestedAt = more ? ticks - 6 : ticks;
                }
            } catch (ReflectiveOperationException failure) {
                FMLLog.warning("[GVC map] JourneyMap political overlays unavailable: %s", failure.toString());
                discardAreas();
                territories = false;
            } finally {
                geographyRefreshes++;
                geographyNanos += System.nanoTime() - started;
            }
        }
        if (!settlements) return;
        try {
            NBTTagList sites = update.getTagList("Landmarks", 10);
            Set<String> stale = new HashSet<>(activeMarkers.keySet());
            for (int i = 0; i < sites.tagCount(); i++) {
                NBTTagCompound site = sites.getCompoundTagAt(i);
                String id = site.getString("Id");
                stale.remove(id);
                NBTTagCompound marker = (NBTTagCompound)site.copy();
                marker.setInteger("X", x0 + site.getInteger("X"));
                marker.setInteger("Z", z0 + site.getInteger("Z"));
                marker.removeTag("Reputation");
                Marker previous = activeMarkers.get(id);
                if (!languageChanged && previous != null && marker.equals(previous.row)) continue;
                removeMarker(id);
                int x = marker.getInteger("X"), y = marker.getInteger("Y"), z = marker.getInteger("Z");
                Object[] overlays = bridge == null ? new Object[]{legacy.marker(dim, x, y, z, marker)}
                        : bridge.markers(dim, x, y, z, marker);
                activeMarkers.put(id, new Marker(marker, overlays));
            }
            for (String id : stale) removeMarker(id);
        } catch (ReflectiveOperationException | java.io.IOException failure) {
            FMLLog.warning("[GVC map] JourneyMap settlement markers unavailable: %s", failure.toString());
            discardMarkers();
            settlements = false;
        }
    }

    private void publishTerritories(NBTTagCompound update, int dim) throws ReflectiveOperationException {
        NBTTagList entries = update.getTagList("Territories", 10);
        for (int index = 0; index < entries.tagCount(); index++) {
            NBTTagCompound row = entries.getCompoundTagAt(index);
            String regionId = dim + "/" + row.getString("Key");
            int color = row.getInteger("Color") & 0xFFFFFF;
            float fillOpacity = row.getString("Faction").isEmpty() ? .05F : opacity;
            boolean external = row.getBoolean("ExternalBoundary");
            NBTTagList polygons = row.getTagList("Polygons", 10);
            for (int polygon = 0; polygon < polygons.tagCount(); polygon++) {
                NBTTagList source = polygons.getCompoundTagAt(polygon).getTagList("Rings", 11);
                int[][] rings = new int[source.tagCount()][];
                for (int ring = 0; ring < rings.length; ring++) rings[ring] = source.func_150306_c(ring).clone();
                String id = regionId + "/" + polygon;
                Area next = new Area(rings, color, external, fillOpacity);
                Area previous = areas.get(id);
                if (previous == null) {
                    next.handle = bridge.polygon(dim, next);
                    areas.put(id, next);
                    geographyAdded++;
                } else if (!next.same(previous)) {
                    next.handle = previous.handle;
                    bridge.updatePolygon(next.handle, next);
                    areas.put(id, next);
                    geographyRefreshes++;
                }
            }
            String name = row.getString("Name");
            if (!name.isEmpty()) {
                String tooltip = name;
                String controller = row.getString("Controller");
                if (!controller.isEmpty()) tooltip += "\n" + controller;
                if (row.getBoolean("Occupied")) tooltip += "\n" + I18n.format("gvc.atlas.region_occupied");
                if (row.getBoolean("Contested")) tooltip += "\n" + I18n.format("gvc.atlas.region_contested");
                if (!row.getString("HubName").isEmpty()) {
                    tooltip += "\n" + I18n.format("gvc.atlas.regional_hub") + ": " + row.getString("HubName");
                }
                RegionLabel next = new RegionLabel(name, tooltip, row.getInteger("LabelX"), row.getInteger("LabelZ"), 2);
                RegionLabel previous = labels.get(regionId);
                if (previous == null) {
                    next.handle = bridge.label(dim, next);
                    labels.put(regionId, next);
                    geographyAdded++;
                } else if (!next.same(previous)) {
                    next.handle = previous.handle;
                    bridge.updateLabel(next.handle, next);
                    labels.put(regionId, next);
                    geographyRefreshes++;
                }
            }
        }
    }

    private void removeMarker(String id) throws ReflectiveOperationException {
        Marker marker = activeMarkers.remove(id);
        if (marker == null) return;
        for (Object handle : marker.handles) {
            if (bridge != null) bridge.remove.invoke(bridge.api, handle);
            else legacy.remove(handle);
        }
    }

    private static String markerTitle(NBTTagCompound site) {
        String result = SettlementNames.name(site) + " / " + SettlementNames.controller(site);
        if (!site.getString("RegionName").isEmpty()) result += "\n" + site.getString("RegionName");
        if (site.getBoolean("RegionalHub")) result += " / " + I18n.format("gvc.atlas.regional_hub");
        if (!site.getString("FoundingName").isEmpty() && !site.getString("FoundingName").equals(SettlementNames.controller(site)))
            result += " / " + I18n.format("gvc.atlas.origin", site.getString("FoundingName"));
        if (site.getBoolean("OpposingInstallation")) result += " / " + I18n.format("gvc.atlas.local_resistance");
        if (site.getBoolean("Contested")) result += " / " + I18n.format("gvc.atlas.jm_siege");
        if (AtlasSymbol.canTravel(site)) result += " / " + I18n.format("gvc.atlas.jm_travel");
        return result;
    }

    private void clear() {
        if (bridge != null) {
            for (Area area : areas.values()) removeOwnedOverlay(area.handle);
            for (RegionLabel label : labels.values()) removeOwnedOverlay(label.handle);
            for (Marker marker : activeMarkers.values()) {
                for (Object handle : marker.handles) removeOwnedOverlay(handle);
            }
            geographyRemoved += areas.size() + labels.size();
        } else if (legacy != null) {
            for (String id : new ArrayList<>(activeMarkers.keySet())) {
                try {
                    removeMarker(id);
                } catch (ReflectiveOperationException failure) {
                    FMLLog.warning("[GVC map] Could not remove JourneyMap settlement marker: %s", failure.toString());
                }
            }
        }
        activeMarkers.clear();
        areas.clear();
        labels.clear();
        requestedPage = 0;
    }

    private void removeOwnedOverlay(Object handle) {
        try {
            bridge.remove.invoke(bridge.api, handle);
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove tracked JourneyMap overlay: %s", failure.toString());
        }
    }

    private void discardAreas() {
        try {
            for (Area area : areas.values()) {
                bridge.remove.invoke(bridge.api, area.handle);
                geographyRemoved++;
            }
            for (RegionLabel label : labels.values()) {
                bridge.remove.invoke(bridge.api, label.handle);
                geographyRemoved++;
            }
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove JourneyMap political overlays: %s", failure.toString());
        }
        areas.clear();
        labels.clear();
    }

    private void discardMarkers() {
        try {
            for (String id : new ArrayList<>(activeMarkers.keySet())) removeMarker(id);
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove JourneyMap settlement markers: %s", failure.toString());
        }
    }

    private static final class Marker {
        final NBTTagCompound row;
        final Object[] handles;
        Marker(NBTTagCompound row, Object[] handles) {
            this.row = row;
            this.handles = handles;
        }
    }

    private static final class Area {
        final int[][] rings;
        final int color;
        final boolean external;
        final float opacity;
        Object handle;

        Area(int[][] rings, int color, boolean external, float opacity) {
            this.rings = rings;
            this.color = color;
            this.external = external;
            this.opacity = opacity;
        }

        boolean same(Area other) {
            return color == other.color && external == other.external && opacity == other.opacity
                    && Arrays.deepEquals(rings, other.rings);
        }
    }

    private static final class RegionLabel {
        final String name, tooltip;
        final int x, z, zoom;
        Object handle;

        RegionLabel(String name, String tooltip, int x, int z, int zoom) {
            this.name = name;
            this.tooltip = tooltip;
            this.x = x;
            this.z = z;
            this.zoom = zoom;
        }

        boolean same(RegionLabel other) {
            return x == other.x && z == other.z && zoom == other.zoom && name.equals(other.name) && tooltip.equals(other.tooltip);
        }
    }

    private static final class Viewport {
        final int x, z, span;

        Viewport(int x, int z, int span) {
            this.x = x;
            this.z = z;
            this.span = span;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Viewport)) return false;
            Viewport view = (Viewport)other;
            return x == view.x && z == view.z && span == view.span;
        }

        @Override public int hashCode() { return Objects.hash(x, z, span); }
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
            Object marker = waypoint.newInstance("GVCO / " + markerTitle(site).replace('\n', ' '), x, y, z,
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
        final Constructor<?> point, polygon, shape, regionOverlay, markerOverlay, mapImage, text;
        final Method show, remove, dimension, title, group, activeUis, label, textProperties;
        final Method getShapeProperties, setShapeProperties;
        final Method minZoom, order;
        final Method fill, stroke, fillOpacity, strokeOpacity, strokeWidth, imageWidth, imageHeight, centerAnchors, anchorX;
        final Method textColor, textBackground, textScale, textShadow, textMinZoom, textOffsetY;
        final Method wrappedEntity, entityRef, entityIcon, entityColor;
        final Method uiState, pointX, pointZ;
        final java.lang.reflect.Field mapActive, mapCenter, mapDimension, mapBounds;
        final Class<?> eventRegistry, eventClass;
        final Object fullscreen, minimap, blankImage;
        private boolean viewportWarningLogged;

        Bridge() throws ReflectiveOperationException {
            Class<?> client = Class.forName("journeymap.api.client.impl.ClientAPI");
            Class<?> location = type("common.util.BlockPos"), poly = type("client.model.MapPolygon");
            Class<?> style = type("client.model.ShapeProperties"), image = type("client.model.MapImage");
            Class<?> overlay = type("client.display.Overlay"), ui = type("common.Context$UI");
            Class<?> textStyle = type("client.model.TextProperties");
            Class<?> polygonType = type("client.display.PolygonOverlay");
            api = client.getField("INSTANCE").get(null);
            point = location.getConstructor(int.class, int.class, int.class);
            polygon = poly.getConstructor(List.class);
            shape = style.getConstructor();
            regionOverlay = polygonType.getConstructor(String.class, int.class, style, poly, List.class);
            markerOverlay = type("client.display.MarkerOverlay").getConstructor(String.class, location, image);
            mapImage = image.getConstructor(BufferedImage.class);
            text = textStyle.getConstructor();
            show = client.getMethod("show", type("client.display.Displayable"));
            remove = client.getMethod("remove", type("client.display.Displayable"));
            dimension = overlay.getMethod("setDimension", int.class);
            title = overlay.getMethod("setTitle", String.class);
            group = overlay.getMethod("setOverlayGroupName", String.class);
            label = overlay.getMethod("setLabel", String.class);
            textProperties = overlay.getMethod("setTextProperties", textStyle);
            getShapeProperties = polygonType.getMethod("getShapeProperties");
            setShapeProperties = polygonType.getMethod("setShapeProperties", style);
            minZoom = overlay.getMethod("setMinZoom", int.class);
            order = overlay.getMethod("setDisplayOrder", int.class);
            fullscreen = Array.newInstance(ui, 1);
            Array.set(fullscreen, 0, ui.getField("Fullscreen").get(null));
            minimap = Array.newInstance(ui, 1);
            Array.set(minimap, 0, ui.getField("Minimap").get(null));
            activeUis = overlay.getMethod("setActiveUIs", fullscreen.getClass());
            uiState = client.getMethod("getUIState", ui);
            Class<?> state = type("client.util.UIState");
            mapActive = state.getField("active");
            mapCenter = state.getField("mapCenter");
            mapDimension = state.getField("dimension");
            mapBounds = state.getField("blockBounds");
            pointX = location.getMethod("getX");
            pointZ = location.getMethod("getZ");
            fill = style.getMethod("setFillColor", int.class);
            stroke = style.getMethod("setStrokeColor", int.class);
            fillOpacity = style.getMethod("setFillOpacity", float.class);
            strokeOpacity = style.getMethod("setStrokeOpacity", float.class);
            strokeWidth = style.getMethod("setStrokeWidth", float.class);
            imageWidth = image.getMethod("setDisplayWidth", double.class);
            imageHeight = image.getMethod("setDisplayHeight", double.class);
            centerAnchors = image.getMethod("centerAnchors");
            anchorX = image.getMethod("setAnchorX", double.class);
            blankImage = mapImage.newInstance(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
            textColor = textStyle.getMethod("setColor", int.class);
            textBackground = textStyle.getMethod("setBackgroundOpacity", float.class);
            textScale = textStyle.getMethod("setScale", float.class);
            textShadow = textStyle.getMethod("setFontShadow", boolean.class);
            textMinZoom = textStyle.getMethod("setMinZoom", int.class);
            textOffsetY = textStyle.getMethod("setOffsetY", int.class);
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

        Viewport viewport(int dimension) {
            try {
                Object state = uiState.invoke(api, Array.get(fullscreen, 0));
                if (state == null || !mapActive.getBoolean(state) || mapDimension.getInt(state) != dimension) return null;
                Object center = mapCenter.get(state);
                if (center == null) return null;
                AxisAlignedBB bounds = (AxisAlignedBB)mapBounds.get(state);
                double span = bounds == null ? 0 : Math.max(bounds.maxX - bounds.minX, bounds.maxZ - bounds.minZ);
                int range = (int)Math.max(512, Math.min(60000000, Math.ceil(span)));
                int x = (Integer)pointX.invoke(center);
                int z = (Integer)pointZ.invoke(center);
                return new Viewport(x, z, range);
            } catch (ReflectiveOperationException unavailable) {
                if (!viewportWarningLogged) {
                    FMLLog.warning("[GVC map] Could not read JourneyMap fullscreen viewport: %s", unavailable.toString());
                    viewportWarningLogged = true;
                }
                return null;
            }
        }

        private Object ring(int[] coordinates) throws ReflectiveOperationException {
            List<Object> points = new ArrayList<>(coordinates.length / 2);
            for (int i = 0; i < coordinates.length; i += 2) {
                points.add(point.newInstance(coordinates[i], 64, coordinates[i + 1]));
            }
            return polygon.newInstance(points);
        }

        Object polygon(int dim, Area area) throws ReflectiveOperationException {
            List<Object> holes = new ArrayList<>(area.rings.length - 1);
            for (int i = 1; i < area.rings.length; i++) holes.add(ring(area.rings[i]));
            Object style = shape.newInstance();
            fill.invoke(style, area.color);
            stroke.invoke(style, area.external ? 0xF0E7D2 : 0x77766D);
            fillOpacity.invoke(style, area.opacity);
            strokeOpacity.invoke(style, area.external ? .78F : .22F);
            strokeWidth.invoke(style, area.external ? 1.35F : .65F);
            Object region = regionOverlay.newInstance(OWNER, dim, style, ring(area.rings[0]), holes);
            group.invoke(region, I18n.format("gvc.atlas.jm_territories"));
            activeUis.invoke(region, fullscreen);
            order.invoke(region, 10);
            show.invoke(api, region);
            return region;
        }

        void updatePolygon(Object region, Area area) throws ReflectiveOperationException {
            Object style = getShapeProperties.invoke(region);
            fill.invoke(style, area.color);
            stroke.invoke(style, area.external ? 0xF0E7D2 : 0x77766D);
            fillOpacity.invoke(style, area.opacity);
            strokeOpacity.invoke(style, area.external ? .78F : .22F);
            strokeWidth.invoke(style, area.external ? 1.35F : .65F);
            setShapeProperties.invoke(region, style);
            show.invoke(api, region);
        }

        Object label(int dim, RegionLabel region) throws ReflectiveOperationException {
            Object marker = markerOverlay.newInstance(OWNER, point.newInstance(region.x, 64, region.z), blankImage);
            dimension.invoke(marker, dim);
            label.invoke(marker, region.name);
            title.invoke(marker, region.tooltip);
            group.invoke(marker, I18n.format("gvc.atlas.jm_territories"));
            activeUis.invoke(marker, fullscreen);
            order.invoke(marker, 40);
            textProperties.invoke(marker, textStyle(region.zoom, 0, .91F, .52F));
            show.invoke(api, marker);
            return marker;
        }

        void updateLabel(Object marker, RegionLabel region) throws ReflectiveOperationException {
            label.invoke(marker, region.name);
            title.invoke(marker, region.tooltip);
            textProperties.invoke(marker, textStyle(region.zoom, 0, .91F, .52F));
            show.invoke(api, marker);
        }
        Object[] markers(int dim, int x, int y, int z, NBTTagCompound site) throws ReflectiveOperationException, java.io.IOException {
            AtlasSymbol symbol = AtlasSymbol.of(site);
            BufferedImage pixels = symbol.image(site);
            Object image = mapImage.newInstance(pixels);
            imageWidth.invoke(image, pixels.getWidth() * .85D);
            imageHeight.invoke(image, 17D);
            centerAnchors.invoke(image);
            anchorX.invoke(image, 8.5D);
            Object location = point.newInstance(x, y, z);
            String title = markerTitle(site);
            int zoom = markerZoom(symbol, site);
            Object map = settlementMarker(dim, location, image, title, fullscreen);
            minZoom.invoke(map, zoom);
            label.invoke(map, SettlementNames.name(site));
            textProperties.invoke(map, textStyle(Math.max(256, zoom * 2), -13, .80F, .48F));
            Object mini = settlementMarker(dim, location, image, title, minimap);
            show.invoke(api, map);
            try {
                show.invoke(api, mini);
            } catch (ReflectiveOperationException failure) {
                remove.invoke(api, map);
                throw failure;
            }
            return new Object[]{map, mini};
        }

        private Object settlementMarker(int dim, Object location, Object image, String name, Object uis)
                throws ReflectiveOperationException {
            Object marker = markerOverlay.newInstance(OWNER, location, image);
            dimension.invoke(marker, dim);
            title.invoke(marker, name);
            group.invoke(marker, I18n.format("gvc.atlas.jm_settlements"));
            activeUis.invoke(marker, uis);
            order.invoke(marker, 50);
            return marker;
        }

        private Object textStyle(int zoom, int offsetY, float scale, float background) throws ReflectiveOperationException {
            Object style = text.newInstance();
            textColor.invoke(style, 0xF5EBD9);
            textMinZoom.invoke(style, zoom);
            textOffsetY.invoke(style, offsetY);
            textScale.invoke(style, scale);
            textShadow.invoke(style, true);
            textBackground.invoke(style, background);
            return style;
        }

        private static int markerZoom(AtlasSymbol symbol, NBTTagCompound site) {
            if (site.getBoolean("RegionalHub") || symbol == AtlasSymbol.CITY) return 64;
            if (site.getBoolean("Contested")) return 96;
            switch (symbol) {
                case TOWN: return 128;
                case MILITARY_INSTALLATION: return 192;
                case LARGE_FORTIFIED_POSITION: return 256;
                default: return 512;
            }
        }
    }
}
