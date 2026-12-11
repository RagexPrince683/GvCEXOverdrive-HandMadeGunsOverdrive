package hmggvcmob.military.client;

import hmggvcmob.military.AtlasTerrain;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;
import java.util.EnumMap;

/** Retained chart surfaces. Panning and zooming transform the same textures until data changes. */
final class AtlasLayers {
    enum Layer {
        TERRAIN, POLITICS, INFLUENCE, CONTESTED, SETTLEMENTS, MILITARY, SIEGES, TRAVEL
    }

    private static final int GRID = TerritoryAtlas.SIDE;
    private static final int TERRAIN_SUB = AtlasTerrain.SUBDIVISIONS, TERRAIN_SIZE = GRID * TERRAIN_SUB;
    private static final int OVERLAY_SUB = 8, OVERLAY_SIZE = GRID * OVERLAY_SUB;
    private static final int[] EMPTY = new int[0];
    private final EnumMap<Layer, DynamicTexture> textures = new EnumMap<>(Layer.class);
    private NBTTagCompound previous;

    void accept(NBTTagCompound update) {
        int[] surface = update.hasKey("Terrain") ? update.getIntArray("Terrain")
                : previous == null ? EMPTY : previous.getIntArray("Terrain");
        boolean surveyed = previous == null || !Arrays.equals(previous.getIntArray("Terrain"), surface);
        if (surveyed && surface.length == TERRAIN_SIZE * TERRAIN_SIZE) {
            int[] pixels = pixels(Layer.TERRAIN);
            for (int i = 0; i < pixels.length; i++) {
                int sample = surface[i];
                int north = i >= TERRAIN_SIZE ? surface[i - TERRAIN_SIZE] : sample;
                int west = i % TERRAIN_SIZE != 0 ? surface[i - 1] : sample;
                pixels[i] = sample == 0 ? 0 : terrainColor(sample, north, west);
            }
            textures.get(Layer.TERRAIN).updateDynamicTexture();
        }
        if (surveyed || changed(previous, update, "Control", "Tiles", "MilitaryInfluence", "Flags",
                "InfluenceSets", "InfluenceFactions", "Regions")) redraw(update, surface);
        if (!update.hasKey("Terrain") && surface.length > 0) update.setIntArray("Terrain", surface);
        previous = update;
    }

    private static boolean changed(NBTTagCompound before, NBTTagCompound after, String... keys) {
        for (String key : keys) if (!java.util.Objects.equals(before.getTag(key), after.getTag(key))) return true;
        return false;
    }

    private void redraw(NBTTagCompound data, int[] surface) {
        int[] regions = data.getIntArray("Tiles"), control = data.getIntArray("Control");
        int[] masks = data.getIntArray("MilitaryInfluence"), flags = data.getIntArray("Flags");
        if (regions.length != GRID * GRID || control.length != regions.length
                || masks.length != regions.length || flags.length != regions.length) return;
        NBTTagList powers = data.getTagList("InfluenceFactions", 10), sets = data.getTagList("InfluenceSets", 10);
        NBTTagList homelands = data.getTagList("Regions", 10);
        int[] colors = colors(powers), homeColors = colors(homelands), blend = new int[sets.tagCount() + 1];
        for (int i = 1; i < blend.length; i++) {
            int[] ids = sets.getCompoundTagAt(i - 1).getIntArray("Powers");
            int red = 0, green = 0, blue = 0;
            for (int id : ids) {
                int shade = colors[id];
                red += shade >> 16;
                green += shade >> 8 & 255;
                blue += shade & 255;
            }
            if (ids.length > 0) blend[i] = red / ids.length << 16 | green / ids.length << 8 | blue / ids.length;
        }
        int[] politics = pixels(Layer.POLITICS), influence = pixels(Layer.INFLUENCE), contested = pixels(Layer.CONTESTED);
        int ratio = OVERLAY_SUB / TERRAIN_SUB;
        boolean hasSurface = surface.length == TERRAIN_SIZE * TERRAIN_SIZE;
        for (int z = 0; z < OVERLAY_SIZE; z++) for (int x = 0; x < OVERLAY_SIZE; x++) {
            int i = x + z * OVERLAY_SIZE, cellX = x / OVERLAY_SUB, cellZ = z / OVERLAY_SUB;
            int cell = cellX + cellZ * GRID, offX = x % OVERLAY_SUB, offZ = z % OVERLAY_SUB;
            int owner = control[cell], region = regions[cell], flag = flags[cell], mask = masks[cell];
            int acrossX = offX == 0 && cellX > 0 ? cell - 1 : offX == OVERLAY_SUB - 1 && cellX + 1 < GRID ? cell + 1 : cell;
            int acrossZ = offZ == 0 && cellZ > 0 ? cell - GRID : offZ == OVERLAY_SUB - 1 && cellZ + 1 < GRID ? cell + GRID : cell;
            boolean homelandEdge = (regions[acrossX] != region && regions[acrossX] > 0)
                    || (regions[acrossZ] != region && regions[acrossZ] > 0);
            boolean hasGround = hasSurface && surface[x / ratio + z / ratio * TERRAIN_SIZE] != 0;
            boolean controlEdge = control[acrossX] != owner || control[acrossZ] != owner;
            if (owner != 0 && controlEdge) politics[i] = 0xD9000000 | colors[owner];
            else if (homelandEdge && region > 0) politics[i] = 0x8F000000 | homeColors[region];
            else politics[i] = owner == 0 ? 0 : (hasGround ? 0x46000000 : 0x2A000000) | colors[owner];
            boolean overlap = (flag & TerritoryAtlas.FRIENDLY_OVERLAP) != 0;
            boolean reachEdge = masks[acrossX] != mask || masks[acrossZ] != mask;
            influence[i] = mask == 0 ? 0 : (reachEdge && (x + z) % 5 < 3 ? 0xAD000000
                    : overlap && hasGround ? 0x30000000 : 0x1D000000) | blend[mask];
            boolean frontier = (flag & TerritoryAtlas.NO_MANS_LAND) != 0;
            if (frontier && x % 4 == 1 && z % 4 == 1) contested[i] = 0xBBEDE0C5;
            else if ((flag & TerritoryAtlas.CONTESTED) != 0) {
                contested[i] = !hasGround ? 0x34D4AA73 : (x + z) % 11 == 0 ? 0x83E7B567 : 0x199C714A;
            } else contested[i] = 0;
        }
        textures.get(Layer.POLITICS).updateDynamicTexture();
        textures.get(Layer.INFLUENCE).updateDynamicTexture();
        textures.get(Layer.CONTESTED).updateDynamicTexture();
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
        int size = layer == Layer.TERRAIN ? TERRAIN_SIZE : OVERLAY_SIZE;
        return textures.computeIfAbsent(layer, key -> new DynamicTexture(size, size)).getTextureData();
    }

    void draw(Layer layer, int x, int y, int width, int height) {
        DynamicTexture texture = textures.get(layer);
        if (texture == null || width <= 0 || height <= 0) return;
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.getGlTextureId());
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);
        int size = layer == Layer.TERRAIN ? TERRAIN_SIZE : OVERLAY_SIZE;
        Gui.func_152125_a(x, y, 0, 0, size, size, width, height, size, size);
        GL11.glDisable(GL11.GL_BLEND);
    }

    void close() {
        for (DynamicTexture texture : textures.values()) texture.deleteGlTexture();
        textures.clear();
    }
}
