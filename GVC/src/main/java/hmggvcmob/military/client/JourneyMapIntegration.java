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
import hmggvcmob.military.PoliticalGeometry;
import hmggvcmob.military.TerritoryAtlas;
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
    private NBTTagCompound lastGeography;
    private String language = "";
    private final Map<String, Marker> activeMarkers = new HashMap<>();
    private final Map<String, Area> areas = new LinkedHashMap<>();
    private final Map<String, RegionLabel> labels = new LinkedHashMap<>();
    private boolean attempted, territories, settlements, radar;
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
                    FMLLog.info("[GVC map] JourneyMap 5 supports settlement waypoints, with native overlays and faction radar icons available on JourneyMap 6.");
                } catch (ReflectiveOperationException | LinkageError absent) {
                    FMLLog.info("[GVC map] JourneyMap overlay API unavailable: %s", unsupported.toString());
                }
            }
        }
        if (bridge != null && (territories || settlements) || legacy != null && settlements) requestMap();
    }

    private void requestMap() {
        if (++ticks % 10 != 1 || ticks - requestedAt < 40) return;
        Viewport viewport = bridge == null ? null : bridge.viewport(world.provider.dimensionId);
        if (viewport == null && !settlements) return;
        if (ticks - requestedAt < 60 && Objects.equals(viewport, requestedViewport)) return;
        if (viewport == null) MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC, 0);
        else MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_SYNC, viewport.x, viewport.z,
                viewport.step == TerritoryAtlas.STEP ? "viewport" : "viewport:" + viewport.step);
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
        if (bridge != null && territories && (languageChanged || geographyChanged(update))) {
            long started = System.nanoTime();
            try {
                publishAreas(update, dim, x0, z0, step);
                lastGeography = update;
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

    private boolean geographyChanged(NBTTagCompound update) {
        if (lastGeography == null) return true;
        for (String field : new String[]{"Scale", "OriginX", "OriginZ", "Control", "Tiles", "Flags", "LocalControl",
                "InfluenceFactions", "Regions"}) {
            if (!Objects.equals(lastGeography.getTag(field), update.getTag(field))) return true;
        }
        return false;
    }

    private void publishAreas(NBTTagCompound update, int dim, int west, int north, int step) throws ReflectiveOperationException {
        int[] control = update.getIntArray("Control"), flags = update.getIntArray("Flags");
        int[] regions = update.getIntArray("Tiles"), local = update.getIntArray("LocalControl");
        if (control.length != TerritoryAtlas.SIDE * TerritoryAtlas.SIDE || flags.length != control.length
                || regions.length != control.length) return;
        NBTTagList powers = update.getTagList("InfluenceFactions", 10);
        Map<String, Area> desired = new LinkedHashMap<>();
        Map<String, RegionLabel> desiredLabels = new LinkedHashMap<>();
        areas(desired, control, west, north, step, powers, Layer.POLITICAL, opacity);
        status(desired, flags, TerritoryAtlas.NO_MANS_LAND, Layer.FRONTIER, west, north, step);
        status(desired, flags, TerritoryAtlas.REGIONAL_OCCUPIED, Layer.OCCUPATION, west, north, step);
        status(desired, flags, TerritoryAtlas.REGIONAL_CONTESTED, Layer.CONTESTED, west, north, step);
        if (local.length == control.length && step == TerritoryAtlas.STEP) {
            areas(desired, local, west, north, step, powers, Layer.LOCAL, .31F);
            status(desired, flags, TerritoryAtlas.CONTESTED, Layer.LOCAL_FRONT, west, north, step);
        }
        borders(desired, regions, control, west, north, step);
        regionLabels(desiredLabels, regions, update.getTagList("Regions", 10), west, north, step);
        for (String id : new HashSet<>(areas.keySet())) {
            Area previous = areas.get(id), next = desired.get(id);
            if (next != null && next.same(previous)) desired.remove(id);
            else {
                bridge.remove.invoke(bridge.api, previous.handle);
                areas.remove(id);
                geographyRemoved++;
            }
        }
        for (Map.Entry<String, Area> entry : desired.entrySet()) {
            Area next = entry.getValue();
            next.handle = bridge.polygon(dim, next);
            areas.put(entry.getKey(), next);
            geographyAdded++;
        }
        for (String id : new HashSet<>(labels.keySet())) {
            RegionLabel previous = labels.get(id), next = desiredLabels.get(id);
            if (next != null && next.same(previous)) desiredLabels.remove(id);
            else {
                bridge.remove.invoke(bridge.api, previous.handle);
                labels.remove(id);
                geographyRemoved++;
            }
        }
        for (Map.Entry<String, RegionLabel> entry : desiredLabels.entrySet()) {
            RegionLabel next = entry.getValue();
            next.handle = bridge.label(dim, next);
            labels.put(entry.getKey(), next);
            geographyAdded++;
        }
    }

    private static void areas(Map<String, Area> desired, int[] data, int west, int north, int step,
                              NBTTagList powers, Layer layer, float opacity) {
        for (PoliticalGeometry.Component component : PoliticalGeometry.components(data, TerritoryAtlas.SIDE)) {
            NBTTagCompound row = powers.getCompoundTagAt(component.value - 1);
            String name = row.getString("Name");
            String id = row.getString("Key");
            if (id.isEmpty()) id = name + "/" + row.getString("Insignia") + "/" + row.getInteger("Color");
            addArea(desired, component, west, north, step, id, name, AtlasLayers.color(powers, component.value), layer, opacity);
        }
    }

    private static void status(Map<String, Area> desired, int[] flags, int flag, Layer layer, int west, int north, int step) {
        int[] mask = new int[flags.length];
        for (int i = 0; i < mask.length; i++) if ((flags[i] & flag) != 0) mask[i] = 1;
        String text = I18n.format("gvc.atlas." + layer.title);
        for (PoliticalGeometry.Component component : PoliticalGeometry.components(mask, TerritoryAtlas.SIDE)) {
            addArea(desired, component, west, north, step, "", text, layer.tint, layer, layer.opacity);
        }
    }

    private static void addArea(Map<String, Area> desired, PoliticalGeometry.Component component, int west, int north,
                                int step, String group, String name, int tint, Layer layer, float opacity) {
        int[][] rings = new int[component.rings.size()][];
        if (rings.length == 0) return;
        for (int i = 0; i < rings.length; i++) {
            rings[i] = component.rings.get(i).clone();
            for (int k = 0; k < rings[i].length; k += 2) {
                rings[i][k] = west + rings[i][k] * step;
                rings[i][k + 1] = north + rings[i][k + 1] * step;
            }
        }
        int[] edge = rings[0];
        desired.put(layer + "/" + group + "/" + edge[0] + "/" + edge[1] + "/" + (edge[2] == edge[0]),
                new Area(rings, name, tint, layer, opacity));
    }

    private static void borders(Map<String, Area> desired, int[] regions, int[] control, int west, int north, int step) {
        for (PoliticalGeometry.Border segment : PoliticalGeometry.borders(regions, control, TerritoryAtlas.SIDE)) {
            int x1 = west + segment.x1 * step, z1 = north + segment.z1 * step;
            int x2 = west + segment.x2 * step, z2 = north + segment.z2 * step;
            if (x1 == x2) { x1--; x2++; }
            if (z1 == z2) { z1--; z2++; }
            int[] edge = {x1, z1, x2, z1, x2, z2, x1, z2};
            Layer layer = segment.external ? Layer.BORDER : Layer.DISTRICT;
            desired.put(layer + "/" + x1 + "/" + z1 + "/" + x2 + "/" + z2,
                    new Area(new int[][]{edge}, "", layer.tint, layer, layer.opacity));
        }
    }

    private static void regionLabels(Map<String, RegionLabel> desired, int[] cells, NBTTagList regions,
                                     int west, int north, int step) {
        Map<Integer, PoliticalGeometry.Component> largest = new LinkedHashMap<>();
        for (PoliticalGeometry.Component component : PoliticalGeometry.components(cells, TerritoryAtlas.SIDE)) {
            PoliticalGeometry.Component previous = largest.get(component.value);
            if (previous == null || previous.size < component.size) largest.put(component.value, component);
        }
        for (PoliticalGeometry.Component patch : largest.values()) {
            if (patch.value > regions.tagCount()) continue;
            NBTTagCompound row = regions.getCompoundTagAt(patch.value - 1);
            String name = row.getString("Name"), key = row.getString("Key");
            if (name.isEmpty() || key.isEmpty()) continue;
            String authority = row.getString("Authority"), founding = row.getString("FoundingName");
            String tooltip = name;
            if (!authority.isEmpty()) tooltip += "\n" + I18n.format("gvc.atlas.regional_authority", authority);
            if (!founding.isEmpty() && !founding.equals(authority)) tooltip += "\n" + I18n.format("gvc.atlas.origin", founding);
            if (row.getBoolean("OccupiedRegion")) tooltip += "\n" + I18n.format("gvc.atlas.region_occupied");
            if (row.getBoolean("ContestedRegion")) tooltip += "\n" + I18n.format("gvc.atlas.region_contested");
            int x = west + patch.anchorX * step + step / 2, z = north + patch.anchorZ * step + step / 2;
            int width = TerritoryAtlas.SIDE, rowStart = patch.anchorZ * width;
            int left = patch.anchorX, right = patch.anchorX;
            while (left > 0 && cells[rowStart + left - 1] == patch.value) left--;
            while (right < width - 1 && cells[rowStart + right + 1] == patch.value) right++;
            int available = (2 * Math.min(patch.anchorX - left, right - patch.anchorX) + 1) * step;
            int pixels = Math.max(34, Minecraft.getMinecraft().fontRenderer.getStringWidth(name) + 8);
            int zoom = Math.max(48, (pixels * 512 + available - 1) / available);
            if (zoom <= 1024) desired.put(key, new RegionLabel(name, tooltip, x, z, zoom));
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
        try {
            if (bridge != null) {
                bridge.removeAll.invoke(bridge.api, OWNER);
                geographyRemoved += areas.size() + labels.size();
            }
            else if (legacy != null) for (String id : new ArrayList<>(activeMarkers.keySet())) removeMarker(id);
        } catch (ReflectiveOperationException failure) {
            FMLLog.warning("[GVC map] Could not remove JourneyMap overlays: %s", failure.toString());
        }
        activeMarkers.clear();
        areas.clear();
        labels.clear();
        lastGeography = null;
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

    private enum Layer {
        POLITICAL("jm_territories", "", 0, 0, 0F, 0F, 10, 2),
        DISTRICT("jm_territories", "", 0xD5D4BD, .10F, .27F, .8F, 14, 48),
        BORDER("jm_territories", "", 0xF7EAD3, .27F, .58F, 1.3F, 15, 2),
        OCCUPATION("jm_frontier", "region_occupied", 0xF1D09B, .07F, .29F, 1.2F, 16, 2),
        CONTESTED("jm_frontier", "region_contested", 0xE8A75B, .10F, .52F, 1.3F, 17, 2),
        FRONTIER("jm_frontier", "no_mans_land", 0xDED2B7, .11F, .26F, .9F, 18, 2),
        LOCAL("jm_territories", "", 0, 0, .55F, 1.2F, 22, 256),
        LOCAL_FRONT("jm_frontier", "contested", 0xE9A66B, .14F, .58F, 1.3F, 23, 256);

        final String group, title;
        final int tint, order, minZoom;
        final float opacity, stroke, width;

        Layer(String group, String title, int tint, float opacity, float stroke, float width, int order, int minZoom) {
            this.group = group;
            this.title = title;
            this.tint = tint;
            this.opacity = opacity;
            this.stroke = stroke;
            this.width = width;
            this.order = order;
            this.minZoom = minZoom;
        }
    }

    private static final class Area {
        final int[][] rings;
        final String name;
        final int color;
        final Layer layer;
        final float opacity;
        Object handle;

        Area(int[][] rings, String name, int color, Layer layer, float opacity) {
            this.rings = rings;
            this.name = name;
            this.color = color;
            this.layer = layer;
            this.opacity = opacity;
        }

        boolean same(Area other) {
            return color == other.color && layer == other.layer && opacity == other.opacity
                    && name.equals(other.name) && Arrays.deepEquals(rings, other.rings);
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
        final int x, z, step;

        Viewport(int x, int z, int step) {
            this.x = x;
            this.z = z;
            this.step = step;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Viewport)) return false;
            Viewport view = (Viewport)other;
            return x == view.x && z == view.z && step == view.step;
        }

        @Override public int hashCode() { return Objects.hash(x, z, step); }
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
        final Method show, remove, removeAll, dimension, title, group, activeUis, label, textProperties;
        final Method minZoom, maxZoom, order;
        final Method fill, stroke, fillOpacity, strokeOpacity, strokeWidth, imageWidth, imageHeight, centerAnchors, anchorX;
        final Method textColor, textBackground, textScale, textShadow, textMinZoom, textOffsetY;
        final Method wrappedEntity, entityRef, entityIcon, entityColor;
        final Method uiState, pointX, pointZ;
        final java.lang.reflect.Field mapActive, mapCenter, mapDimension, mapBounds;
        final Class<?> eventRegistry, eventClass;
        final Object fullscreen, minimap, blankImage;

        Bridge() throws ReflectiveOperationException {
            Class<?> client = Class.forName("journeymap.api.client.impl.ClientAPI");
            Class<?> location = type("common.util.BlockPos"), poly = type("client.model.MapPolygon");
            Class<?> style = type("client.model.ShapeProperties"), image = type("client.model.MapImage");
            Class<?> overlay = type("client.display.Overlay"), ui = type("common.Context$UI");
            Class<?> textStyle = type("client.model.TextProperties");
            api = client.getField("INSTANCE").get(null);
            point = location.getConstructor(int.class, int.class, int.class);
            polygon = poly.getConstructor(List.class);
            shape = style.getConstructor();
            regionOverlay = type("client.display.PolygonOverlay").getConstructor(String.class, int.class, style, poly, List.class);
            markerOverlay = type("client.display.MarkerOverlay").getConstructor(String.class, location, image);
            mapImage = image.getConstructor(BufferedImage.class);
            text = textStyle.getConstructor();
            show = client.getMethod("show", type("client.display.Displayable"));
            remove = client.getMethod("remove", type("client.display.Displayable"));
            removeAll = client.getMethod("removeAll", String.class);
            dimension = overlay.getMethod("setDimension", int.class);
            title = overlay.getMethod("setTitle", String.class);
            group = overlay.getMethod("setOverlayGroupName", String.class);
            label = overlay.getMethod("setLabel", String.class);
            textProperties = overlay.getMethod("setTextProperties", textStyle);
            minZoom = overlay.getMethod("setMinZoom", int.class);
            maxZoom = overlay.getMethod("setMaxZoom", int.class);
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
                int step = TerritoryAtlas.STEP;
                while (step < 256 && span > (TerritoryAtlas.SIDE - 8) * step) step *= 2;
                int granularity = step * 4;
                int x = snap((Integer)pointX.invoke(center), granularity);
                int z = snap((Integer)pointZ.invoke(center), granularity);
                return new Viewport(x, z, step);
            } catch (ReflectiveOperationException unavailable) {
                return null;
            }
        }

        private static int snap(int coordinate, int interval) {
            long snapped = Math.floorDiv((long)coordinate + interval / 2, interval) * interval;
            return (int)Math.max(-29998000, Math.min(29998000, snapped));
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
            stroke.invoke(style, area.color);
            fillOpacity.invoke(style, area.opacity);
            strokeOpacity.invoke(style, area.layer.stroke);
            strokeWidth.invoke(style, area.layer.width);
            Object region = regionOverlay.newInstance(OWNER, dim, style, ring(area.rings[0]), holes);
            if (!area.name.isEmpty()) title.invoke(region, area.name);
            group.invoke(region, I18n.format("gvc.atlas." + area.layer.group));
            activeUis.invoke(region, fullscreen);
            minZoom.invoke(region, area.layer.minZoom);
            order.invoke(region, area.layer.order);
            show.invoke(api, region);
            return region;
        }

        Object label(int dim, RegionLabel region) throws ReflectiveOperationException {
            Object marker = markerOverlay.newInstance(OWNER, point.newInstance(region.x, 64, region.z), blankImage);
            dimension.invoke(marker, dim);
            label.invoke(marker, region.name);
            title.invoke(marker, region.tooltip);
            group.invoke(marker, I18n.format("gvc.atlas.jm_territories"));
            activeUis.invoke(marker, fullscreen);
            minZoom.invoke(marker, region.zoom);
            maxZoom.invoke(marker, 1024);
            order.invoke(marker, 40);
            textProperties.invoke(marker, textStyle(region.zoom, 0, .91F, .52F));
            show.invoke(api, marker);
            return marker;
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
