package hmggvcmob.military.client;

import hmggvcmob.military.AtlasTerrain;
import hmggvcmob.military.PoliticalGeometry;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Retained chart surfaces. Panning and zooming transform the same textures until data changes. */
final class AtlasLayers {
    enum Layer {
        TERRAIN, POLITICS, HISTORY, REGIONS, STATUS, SETTLEMENTS, MILITARY, TRAVEL, LOCAL
    }

    private static final int GRID = TerritoryAtlas.SIDE;
    private static final int TERRAIN_SUB = AtlasTerrain.SUBDIVISIONS, TERRAIN_SIZE = GRID * TERRAIN_SUB;
    private static final int OVERLAY_SUB = 8, OVERLAY_SIZE = GRID * OVERLAY_SUB;
    private static final int[] EMPTY = new int[0];
    static final int FRONTIER = 0xFFC3CAC9, OCCUPATION = 0xFFD4C6A6, CONFLICT = 0xFFE0AB67;
    private static long terrainRebuilds, politicalRebuilds, rebuildNanos, chartSamples, chartNanos;
    private final EnumMap<Layer, DynamicTexture> textures = new EnumMap<>(Layer.class);
    private NBTTagCompound previous;
    private List<PoliticalGeometry.Component> powers = Collections.emptyList(), homelands = Collections.emptyList(),
            regions = Collections.emptyList();
    private List<PoliticalGeometry.Border> controlBorders = Collections.emptyList(), homeBorders = Collections.emptyList(),
            localBorders = Collections.emptyList();
    private int[] historyLabels = EMPTY;

    void accept(NBTTagCompound update) {
        int[] surface = update.hasKey("Terrain") ? update.getIntArray("Terrain")
                : previous == null ? EMPTY : previous.getIntArray("Terrain");
        boolean surveyed = !textures.containsKey(Layer.TERRAIN) || previous == null || !Arrays.equals(previous.getIntArray("Terrain"), surface);
        if (surveyed && surface.length == TERRAIN_SIZE * TERRAIN_SIZE) {
            long started = System.nanoTime();
            int[] pixels = pixels(Layer.TERRAIN);
            for (int i = 0; i < pixels.length; i++) {
                int sample = surface[i];
                int north = i >= TERRAIN_SIZE ? surface[i - TERRAIN_SIZE] : sample;
                int west = i % TERRAIN_SIZE != 0 ? surface[i - 1] : sample;
                pixels[i] = sample == 0 ? 0 : terrainColor(sample, north, west);
            }
            textures.get(Layer.TERRAIN).updateDynamicTexture();
            terrainRebuilds++;
            rebuildNanos += System.nanoTime() - started;
        }
        if (!textures.containsKey(Layer.POLITICS) || previous == null
                || changed(previous, update, "OriginX", "OriginZ", "Scale", "Control", "LocalControl", "Tiles", "Flags",
                "InfluenceFactions", "Regions")) redraw(update);
        if (!update.hasKey("Terrain") && surface.length > 0) update.setIntArray("Terrain", surface);
        previous = update;
    }

    private static boolean changed(NBTTagCompound before, NBTTagCompound after, String... keys) {
        for (String key : keys) if (!java.util.Objects.equals(before.getTag(key), after.getTag(key))) return true;
        return false;
    }

    private void redraw(NBTTagCompound data) {
        int[] tiles = data.getIntArray("Tiles"), control = data.getIntArray("Control"), local = data.getIntArray("LocalControl"),
                flags = data.getIntArray("Flags");
        if (tiles.length != GRID * GRID || control.length != tiles.length || flags.length != tiles.length) return;
        long started = System.nanoTime();
        if (local.length != tiles.length) local = new int[tiles.length];
        NBTTagList powerRows = data.getTagList("InfluenceFactions", 10), regionRows = data.getTagList("Regions", 10);
        int[] colors = colors(powerRows), homeColors = colors(regionRows);
        int[] home = historyTiles(tiles, flags, regionRows);
        int[] outlined = tiles.clone(), known = tiles.clone();
        for (int i = 0; i < outlined.length; i++) {
            if ((flags[i] & TerritoryAtlas.NO_MANS_LAND) != 0) outlined[i] = 0;
            known[i] = (flags[i] & TerritoryAtlas.SURVEYED) == 0 ? 0 : 1;
        }
        powers = PoliticalGeometry.components(control, GRID);
        regions = PoliticalGeometry.components(outlined, GRID);
        homelands = PoliticalGeometry.components(home, GRID);
        controlBorders = PoliticalGeometry.borders(tiles, control, GRID);
        homeBorders = PoliticalGeometry.borders(tiles, home, GRID);
        localBorders = PoliticalGeometry.borders(known, local, GRID);
        int[] politics = pixels(Layer.POLITICS), history = pixels(Layer.HISTORY), status = pixels(Layer.STATUS),
                footprint = pixels(Layer.LOCAL);
        for (int cell = 0; cell < tiles.length; cell++) {
            int owner = control[cell], homeland = home[cell], post = local[cell];
            politics[cell] = owner == 0 ? 0 : tint(colors[owner], 109);
            history[cell] = homeland == 0 ? 0 : tint(homeColors[historyLabels[homeland]], 104);
            footprint[cell] = post == 0 ? 0 : tint(colors[post], 166);
        }
        int scale = Math.max(1, data.getInteger("Scale"));
        int patternX = Math.floorDiv(data.getInteger("OriginX"), scale) * OVERLAY_SUB;
        int patternZ = Math.floorDiv(data.getInteger("OriginZ"), scale) * OVERLAY_SUB;
        for (int z = 0; z < OVERLAY_SIZE; z++) for (int x = 0; x < OVERLAY_SIZE; x++) {
            int i = x + z * OVERLAY_SIZE, cell = x / OVERLAY_SUB + z / OVERLAY_SUB * GRID;
            status[i] = status(flags[cell], patternX + x, patternZ + z);
        }
        for (Layer layer : new Layer[]{Layer.POLITICS, Layer.HISTORY, Layer.STATUS, Layer.LOCAL}) textures.get(layer).updateDynamicTexture();
        politicalRebuilds++;
        rebuildNanos += System.nanoTime() - started;
    }

    private int[] historyTiles(int[] tiles, int[] flags, NBTTagList regionRows) {
        Map<String, Integer> labels = new LinkedHashMap<>();
        int[] historyIds = new int[regionRows.tagCount() + 1];
        historyLabels = new int[historyIds.length];
        for (int i = 1; i < historyIds.length; i++) {
            NBTTagCompound row = regionRows.getCompoundTagAt(i - 1);
            String civilization = row.getString("Civilization");
            if (civilization.isEmpty()) continue;
            int label = labels.computeIfAbsent(civilization, key -> labels.size() + 1);
            historyIds[i] = label;
            historyLabels[label] = i;
        }
        int[] result = new int[tiles.length];
        for (int i = 0; i < tiles.length; i++) if ((flags[i] & TerritoryAtlas.NO_MANS_LAND) == 0) result[i] = historyIds[tiles[i]];
        return result;
    }

    private static int tint(int original, int opacity) {
        return opacity << 24 | (3 * (original >> 16 & 255) + 101) / 4 << 16
                | (3 * (original >> 8 & 255) + 110) / 4 << 8 | (3 * (original & 255) + 105) / 4;
    }

    private static int status(int flags, int x, int z) {
        if ((flags & TerritoryAtlas.NO_MANS_LAND) != 0) return (x & 3) == 1 && (z & 3) == 1 ? 0xA0C3CAC9 : 0x26202A2B;
        if ((flags & (TerritoryAtlas.CONTESTED | TerritoryAtlas.REGIONAL_CONTESTED)) != 0
                && Math.floorMod(x - z, 6) == 0) return 0xA0E0AB67;
        if ((flags & TerritoryAtlas.REGIONAL_OCCUPIED) != 0 && (x + z) % 7 == 0) return 0x74D4C6A6;
        return 0;
    }

    List<PoliticalGeometry.Border> borders(Layer layer) {
        if (layer == Layer.HISTORY) return homeBorders;
        if (layer == Layer.LOCAL) return localBorders;
        return controlBorders;
    }

    List<PoliticalGeometry.Component> areas(Layer layer) {
        if (layer == Layer.HISTORY) return homelands;
        if (layer == Layer.REGIONS) return regions;
        return powers;
    }

    int historyLabel(int id) { return historyLabels[id]; }

    static void recordChart(long started) {
        chartSamples++;
        chartNanos += System.nanoTime() - started;
    }

    private static int[] colors(NBTTagList labels) {
        int[] rgb = new int[labels.tagCount() + 1];
        for (int i = 1; i < rgb.length; i++) rgb[i] = color(labels, i);
        return rgb;
    }

    static int color(NBTTagList labels, int index) {
        return index == 0 ? 0 : labels.getCompoundTagAt(index - 1).getInteger("Color") & 0xFFFFFF;
    }

    private static int terrainColor(int sample, int north, int west) {
        int elevation = sample >>> 24;
        int slope = (north == 0 ? 0 : elevation - (north >>> 24)) + (west == 0 ? 0 : elevation - (west >>> 24));
        int relief = Math.max(-29, Math.min(29, 3 * slope));
        int r = sample >> 16 & 255, g = sample >> 8 & 255, b = sample & 255;
        if (b > r + 24 && b > g + 24) return rgb(52, 79 + relief / 4, 92 + relief / 4);
        if (g > r + 9 && g > b + 9) return rgb((3 * r + 136) / 5 + relief, (3 * g + 164) / 5 + relief, (3 * b + 137) / 5 + relief);
        return rgb((3 * r + 160) / 5 + relief, (3 * g + 148) / 5 + relief, (3 * b + 120) / 5 + relief);
    }

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(int value) { return Math.max(0, Math.min(255, value)); }

    private int[] pixels(Layer layer) {
        int size = textureSize(layer);
        return textures.computeIfAbsent(layer, key -> new DynamicTexture(size, size)).getTextureData();
    }

    private static int textureSize(Layer layer) {
        return layer == Layer.TERRAIN ? TERRAIN_SIZE : layer == Layer.STATUS ? OVERLAY_SIZE : GRID;
    }

    void draw(Layer layer, int x, int y, int width, int height) {
        DynamicTexture texture = textures.get(layer);
        if (texture == null || width <= 0 || height <= 0) return;
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.getGlTextureId());
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);
        int size = textureSize(layer);
        Gui.func_152125_a(x, y, 0, 0, size, size, width, height, size, size);
        GL11.glDisable(GL11.GL_BLEND);
    }

    void close() {
        for (DynamicTexture texture : textures.values()) texture.deleteGlTexture();
        textures.clear();
    }
}
