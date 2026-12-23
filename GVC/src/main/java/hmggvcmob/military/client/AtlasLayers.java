package hmggvcmob.military.client;

import hmggvcmob.military.AtlasTerrain;
import hmggvcmob.military.PoliticalGeometry;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.NBTTagCompound;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;

/** Retained terrain and secondary chart layers; regional ownership is rendered from world-space records. */
final class AtlasLayers {
    enum Layer {
        TERRAIN, POLITICS, HISTORY, REGIONS, STATUS, SETTLEMENTS, MILITARY, TRAVEL, LOCAL
    }

    private static final int GRID = TerritoryAtlas.SIDE;
    private static final int TERRAIN_SUB = AtlasTerrain.SUBDIVISIONS, TERRAIN_SIZE = GRID * TERRAIN_SUB;
    private static final int OVERLAY_SUB = 8, OVERLAY_SIZE = GRID * OVERLAY_SUB;
    private static final int[] EMPTY = new int[0];
    static final int FRONTIER = 0xFFC3CAC9, OCCUPATION = 0xFFD4C6A6, CONFLICT = 0xFFE0AB67;
    private static long terrainRebuilds, rebuildNanos, chartSamples, chartNanos;
    private final EnumMap<Layer, DynamicTexture> textures = new EnumMap<>(Layer.class);
    private NBTTagCompound previous;
    private List<PoliticalGeometry.Border> localBorders = Collections.emptyList();

    void accept(NBTTagCompound update) {
        int[] surface = update.hasKey("Terrain") ? update.getIntArray("Terrain")
                : previous == null ? EMPTY : previous.getIntArray("Terrain");
        boolean surveyed = !textures.containsKey(Layer.TERRAIN) || previous == null
                || !Arrays.equals(previous.getIntArray("Terrain"), surface);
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
        if (previous == null || changed(previous, update, "LocalControl", "Flags")) redraw(update);
        if (!update.hasKey("Terrain") && surface.length > 0) update.setIntArray("Terrain", surface);
        previous = update;
    }

    private static boolean changed(NBTTagCompound before, NBTTagCompound after, String... keys) {
        for (String key : keys) if (!java.util.Objects.equals(before.getTag(key), after.getTag(key))) return true;
        return false;
    }

    private void redraw(NBTTagCompound data) {
        int[] flags = data.getIntArray("Flags"), local = data.getIntArray("LocalControl");
        if (flags.length != GRID * GRID) return;
        long started = System.nanoTime();
        if (local.length != flags.length) local = new int[flags.length];
        int[] known = new int[flags.length];
        for (int i = 0; i < known.length; i++) {
            known[i] = (flags[i] & TerritoryAtlas.SURVEYED) == 0 ? 0 : 1;
        }
        localBorders = PoliticalGeometry.borders(known, local, GRID);
        int[] status = pixels(Layer.STATUS), footprint = pixels(Layer.LOCAL);
        for (int cell = 0; cell < flags.length; cell++) footprint[cell] = 0;
        int patternX = Math.floorDiv(data.getInteger("OriginX"), Math.max(1, data.getInteger("Scale"))) * OVERLAY_SUB;
        int patternZ = Math.floorDiv(data.getInteger("OriginZ"), Math.max(1, data.getInteger("Scale"))) * OVERLAY_SUB;
        for (int z = 0; z < OVERLAY_SIZE; z++) for (int x = 0; x < OVERLAY_SIZE; x++) {
            int i = x + z * OVERLAY_SIZE, cell = x / OVERLAY_SUB + z / OVERLAY_SUB * GRID;
            status[i] = status(flags[cell], patternX + x, patternZ + z);
        }
        textures.get(Layer.STATUS).updateDynamicTexture();
        textures.get(Layer.LOCAL).updateDynamicTexture();
        rebuildNanos += System.nanoTime() - started;
    }

    private static int status(int flags, int x, int z) {
        if ((flags & TerritoryAtlas.NO_MANS_LAND) != 0) return (x & 3) == 1 && (z & 3) == 1 ? 0xA0C3CAC9 : 0x26202A2B;
        if ((flags & (TerritoryAtlas.CONTESTED | TerritoryAtlas.REGIONAL_CONTESTED)) != 0
                && Math.floorMod(x - z, 6) == 0) return 0xA0E0AB67;
        if ((flags & TerritoryAtlas.REGIONAL_OCCUPIED) != 0 && (x + z) % 7 == 0) return 0x74D4C6A6;
        return 0;
    }

    List<PoliticalGeometry.Border> borders(Layer layer) {
        return layer == Layer.LOCAL ? localBorders : Collections.emptyList();
    }

    static void recordChart(long started) {
        chartSamples++;
        chartNanos += System.nanoTime() - started;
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
