package hmggvcmob.military.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.nbt.NBTTagCompound;

import java.awt.image.BufferedImage;

enum AtlasSymbol {
    VILLAGE(0x08, 0x1C, 0x3E, 0x14, 0x14, 0x14, 0x3E),
    TOWN(0x12, 0x37, 0x37, 0x22, 0x2A, 0x2A, 0x7F),
    OUTPOST(0x38, 0x3C, 0x3C, 0x20, 0x20, 0x20, 0x70),
    FORT(0x55, 0x7F, 0x7F, 0x63, 0x63, 0x63, 0x7F),
    BASE(0x08, 0x1C, 0x3E, 0x77, 0x3E, 0x1C, 0x08),
    PORT(0x08, 0x1C, 0x08, 0x49, 0x49, 0x6B, 0x3E),
    TRADER(0x3E, 0x7F, 0x55, 0x7F, 0x22, 0x22, 0x3E);

    private final int[] pixels;
    AtlasSymbol(int... pixels) { this.pixels = pixels; }

    static AtlasSymbol of(NBTTagCompound site) {
        String layout = site.getString("Layout");
        String type = site.getString("Type");
        if (type.contains("_port") || type.startsWith("port_") || type.contains("harbor") || type.contains("harbour")) return PORT;
        if (layout.contains("FORTRESS") || layout.contains("CITADEL")) return FORT;
        if (layout.contains("HEADQUARTERS") || layout.contains("FORWARD_BASE") || layout.contains("AIR")
                || layout.contains("BARRACKS") || layout.contains("DEPOT")) return BASE;
        if (layout.contains("TOWN") || layout.contains("URBAN") || layout.contains("DISTRICT")) return TOWN;
        if (site.getBoolean("Civilian")) return VILLAGE;
        return site.getInteger("Services") > 0 ? TRADER : OUTPOST;
    }

    void draw(int x, int y, int color) {
        Gui.drawRect(x - 5, y - 5, x + 6, y + 6, 0xEB171E22);
        for (int dy = 0; dy < 7; dy++) for (int dx = 0; dx < 7; dx++) {
            if ((pixels[dy] & (1 << (6 - dx))) != 0) Gui.drawRect(x + dx - 3, y + dy - 3, x + dx - 2, y + dy - 2, color);
        }
    }

    BufferedImage image(int color) {
        BufferedImage image = new BufferedImage(11, 11, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 11; y++) for (int x = 0; x < 11; x++) {
            boolean ink = y >= 2 && y < 9 && x >= 2 && x < 9 && (pixels[y - 2] & (1 << (8 - x))) != 0;
            image.setRGB(x, y, ink ? color | 0xFF000000 : 0xEB171E22);
        }
        return image;
    }
}
