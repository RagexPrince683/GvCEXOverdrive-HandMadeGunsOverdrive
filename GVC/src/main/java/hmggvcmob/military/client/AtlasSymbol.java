package hmggvcmob.military.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

enum AtlasSymbol {
    CITY, TOWN, MILITARY_INSTALLATION, LARGE_FORTIFIED_POSITION, SMALL_FORTIFIED_POSITION;

    private final ResourceLocation texture = new ResourceLocation("gvcmob",
            "textures/gui/map/settlements/" + name().toLowerCase(Locale.ROOT) + ".png");
    private BufferedImage pixels;

    static AtlasSymbol of(NBTTagCompound site) {
        String category = site.getString("Category");
        for (AtlasSymbol symbol : values()) if (symbol.name().equals(category)) return symbol;
        return SMALL_FORTIFIED_POSITION;
    }

    boolean military() {
        return this != CITY && this != TOWN;
    }

    void draw(int x, int y, int color) {
        draw(x, y, color, 12);
    }

    void draw(int x, int y, int color, int size) {
        int left = x - size / 2, top = y - size / 2;
        Gui.drawRect(left, top, left + size, top + size, 0xEB20282A);
        Gui.drawRect(left, top + size - 1, left + size, top + size, color | 0xFF000000);
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);
        Gui.func_152125_a(left, top - 1, 0, 0, 16, 16, size, size, 16, 16);
        GL11.glDisable(GL11.GL_BLEND);
    }

    static int relationship(NBTTagCompound site) {
        switch (site.getString("Relationship")) {
            case "owned": return 0xFFEECB70;
            case "friendly": case "allied": return 0xFFB8D990;
            case "hostile": return 0xFFF38B75;
            case "uncontrolled": return 0xFF9A9EA1;
            default: return 0xFFD5D0C3;
        }
    }

    static boolean canTravel(NBTTagCompound site) {
        String status = site.getString("Travel");
        return "travel_ready".equals(status) || "travel_check".equals(status);
    }

    BufferedImage image(NBTTagCompound site) throws IOException {
        if (pixels == null) {
            try (InputStream input = Minecraft.getMinecraft().getResourceManager().getResource(texture).getInputStream()) {
                pixels = javax.imageio.ImageIO.read(input);
            }
            if (pixels == null) throw new IOException("Invalid atlas icon " + texture);
        }
        boolean controlled = !"uncontrolled".equals(site.getString("Relationship")) && !site.getString("Faction").isEmpty();
        BufferedImage image = new BufferedImage(controlled ? 33 : 20, 20, BufferedImage.TYPE_INT_ARGB);
        for (int y = 1; y < 19; y++) for (int x = 1; x < 19; x++) image.setRGB(x, y, 0xEB20282A);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int pixel = pixels.getRGB(x * pixels.getWidth() / 16, y * pixels.getHeight() / 16);
            if ((pixel >>> 24) != 0) image.setRGB(x + 2, y + 1, pixel);
        }
        for (int x = 1; x < 19; x++) image.setRGB(x, 18, 0xFF000000 | site.getInteger("Color"));
        badge(image, 0, 0, relationship(site));
        if (site.getBoolean("Contested")) badge(image, 16, 0, 0xFFF5A257);
        if (canTravel(site)) badge(image, 16, 16, 0xFFBEE7A6);
        if (controlled) {
            for (int y = 4; y < 16; y++) for (int x = 21; x < 33; x++) image.setRGB(x, y, 0xEB20282A);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                graphics.drawImage(FactionInsignia.mapImage(site), 22, 5, 10, 10, null);
            } finally {
                graphics.dispose();
            }
        }
        return image;
    }

    private static void badge(BufferedImage image, int x, int y, int color) {
        for (int dx = 0; dx < 4; dx++) for (int dy = 0; dy < 4; dy++) {
            image.setRGB(x + dx, y + dy, dx == 0 || dx == 3 || dy == 0 || dy == 3 ? 0xFF20282A : color);
        }
    }
}
