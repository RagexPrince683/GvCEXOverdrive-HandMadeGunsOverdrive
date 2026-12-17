package hmggvcmob.military.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import java.util.Locale;
import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

@SideOnly(Side.CLIENT)
public enum FactionInsignia {
    DEFENSE(0x74996D, 0xECDCB5, new String[]{
            "..#######..",
            ".#aaaaaaa#.",
            "#aaabbbaaa#",
            "#aaabbbaaa#",
            "#aabbbbbaa#",
            "#aaabbbaaa#",
            "#aaabbbaaa#",
            ".#aaaaaaa#.",
            "..#aaaaa#..",
            "...#aaa#...",
            "....###...."
    }),
    INSURGENTS(0xB85C4E, 0xF2D39C, new String[]{
            ".....#.....",
            "....#a#....",
            "....#a#....",
            "...#aba#...",
            "...#bba#...",
            "..#abbaa#..",
            "..#aabba#..",
            ".#aaabaaa#.",
            ".#abbbbaa#.",
            "#aaaaaaaaa#",
            "###########"
    }),
    COMPANY(0xD3AB63, 0xF6E0AC, new String[]{
            ".....#.....",
            "....#a#....",
            "...#aba#...",
            "..#abbaa#..",
            ".#abbabba#.",
            "#aabbabbaa#",
            ".#abbabba#.",
            "..#ababa#..",
            "...#aba#...",
            "....#a#....",
            ".....#....."
    }),
    RAIDERS(0xA24735, 0xF28A44, new String[]{
            "##.......##", "#a#.....#a#", ".#a#...#a#.", "..#a#.#a#..", "...#aba#...",
            "....#b#....", "...#aba#...", "..#a#.#a#..", ".#a#...#a#.", "#a#.....#a#", "##.......##"
    }),
    COOPERATIVE(0x7CAA9E, 0xFFEEBB, new String[]{
            "...#####...", "..#aaaaa#..", ".#aabbbaa#.", "#aabaaabaa#", "#abaaaaaba#",
            "#ababbaba#", "#abaaaaaba#", "#aabaaabaa#", ".#aabbbaa#.", "..#aaaaa#..", "...#####..."
    }),
    DUNE(0xD3A066, 0xFFF1C7, new String[]{
            ".....#.....", "...##a##...", "..#aabaa#..", ".#aabbbaa#.", "#aabbbbbaa#",
            "#aaaaaaaaa#", "#abbaaaaaa#", "#aaabbaaaa#", ".#aaaabba#.", "..#aaaaa#..", "...#####..."
    }),
    NORTHLINE(0x91AFD9, 0xF3F2EA, new String[]{
            ".....#.....", "....#b#....", "...#bbb#...", "...#aba#...", "..#aabaa#..",
            "..#abbba#..", ".#aabaaab#.", ".#aaaaaab#.", "#aaaaaaaab#", "#aaaaaaaaa#", "###########"
    }),
    BOREAL(0x758750, 0xE1D6AA, new String[]{
            "....###....", "...#aba#...", "..#abbba#..", "...#aba#...", "..#abbba#..",
            ".#abbaabba#", "..#abbba#..", ".#abbaabba#", "#aaabBbaa##", "....#a#....", "....###...."
    }),
    ORKHON(0x9F433D, 0xC4A45C, new String[]{
            ".....#.....", "....#b#....", "..###b###..", ".#bbbbbbb#.", "##aaaaaaa##",
            "..###a###..", ".#bbbbbbb#.", "##aaaaaaa##", "...#aaa#...", "...#bbb#...", "...#####..."
    }),
    INDEPENDENT(0x899CA8, 0xEEEBDD, new String[]{
            "..#######..",
            ".#aaaaaaa#.",
            "#aabaaabaa#",
            "#aabaaabaa#",
            "#aabbbbbaa#",
            "#aabaaabaa#",
            "#aabaaabaa#",
            ".#aaaaaaa#.",
            "..#######.."
    });

    private static final int OUTLINE = 0x272B22;
    private final int color, accent;
    private final String[] pixels;
    private final ResourceLocation icon, map, insignia, military, flag, banner;
    private BufferedImage mapPixels;

    FactionInsignia(int color, int accent, String[] pixels) {
        this.color = color;
        this.accent = accent;
        this.pixels = pixels;
        String name = name().toLowerCase(Locale.ROOT);
        String base = "textures/factions/" + name;
        icon = new ResourceLocation("gvcmob", base + "_icon.png");
        map = new ResourceLocation("gvcmob", "textures/gui/map/radar/" + name + ".png");
        insignia = new ResourceLocation("gvcmob", base + "_insignia.png");
        military = new ResourceLocation("gvcmob", base + "_military.png");
        flag = new ResourceLocation("gvcmob", base + "_flag.png");
        banner = new ResourceLocation("gvcmob", base + "_banner.png");
    }

    public static FactionInsignia of(String faction) {
        if (faction == null) return null;
        return fromKey(hmggvcmob.military.MilitaryRelations.insignia(faction));
    }

    static FactionInsignia fromKey(String key) {
        switch (key) {
            case "defense": return DEFENSE;
            case "insurgents": return INSURGENTS;
            case "company": return COMPANY;
            case "raiders": return RAIDERS;
            case "cooperative": return COOPERATIVE;
            case "dunewatch": return DUNE;
            case "northline": return NORTHLINE;
            case "boreal": return BOREAL;
            case "orkhon": return ORKHON;
            default: return INDEPENDENT;
        }
    }

    static void drawIdentity(NBTTagCompound row, int x, int y, int size) {
        drawIdentity(row, x, y, size, false);
    }

    static void drawIdentity(NBTTagCompound row, int x, int y, int size, boolean map) {
        FactionInsignia design = fromKey(row.getString("Insignia"));
        if (row.getBoolean("PlayerFaction")) {
            GL11.glPushMatrix();
            try {
                GL11.glTranslatef(x, y, 0);
                GL11.glScalef(size / 11F, size / 11F, 1);
                design.draw(0, 0, row.getInteger("Color"), row.hasKey("Accent") ? row.getInteger("Accent") : design.accent);
            } finally {
                GL11.glPopMatrix();
            }
        } else drawImage(map ? design.map : size >= 20 ? design.insignia : design.icon, x, y, size, size);
    }

    static void drawMilitaryBadge(NBTTagCompound row, int x, int y, int size) {
        if (row.getBoolean("PlayerFaction")) drawIdentity(row, x, y, size);
        else drawImage(fromKey(row.getString("Insignia")).military, x, y, size, size);
    }

    static void drawFlag(NBTTagCompound row, int x, int y, int width, int height) {
        if (!row.getBoolean("PlayerFaction")) drawImage(fromKey(row.getString("Insignia")).flag, x, y, width, height);
    }

    static ResourceLocation map(String key) { return fromKey(key).map; }

    static BufferedImage mapImage(NBTTagCompound row) {
        FactionInsignia design = fromKey(row.getString("Insignia"));
        return design.mapImage(row.getInteger("Color"), row.hasKey("Accent") ? row.getInteger("Accent") : design.accent,
                row.getBoolean("PlayerFaction"));
    }

    private BufferedImage mapImage(int primary, int trim, boolean custom) {
        if (!custom && mapPixels != null) return mapPixels;
        if (!custom) {
            try (InputStream input = Minecraft.getMinecraft().getResourceManager().getResource(map).getInputStream()) {
                BufferedImage image = ImageIO.read(input);
                if (image != null) return mapPixels = image;
            } catch (IOException unavailable) {
                // The pixel insignia also serves as a fallback for incomplete resource packs.
            }
        }
        BufferedImage image = new BufferedImage(11, 11, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < pixels.length; y++) for (int x = 0; x < pixels[y].length(); x++) {
            char pixel = pixels[y].charAt(x);
            if (pixel != '.') image.setRGB(x, y, 0xFF000000 | (pixel == 'a' ? primary : pixel == 'b' ? trim : OUTLINE));
        }
        if (!custom) mapPixels = image;
        return image;
    }
    ResourceLocation standard(int style) {
        switch (style) {
            case hmggvcmob.military.FactionStandard.BANNER: return banner;
            case hmggvcmob.military.FactionStandard.EMBLEM: return insignia;
            default: return flag;
        }
    }

    private static void drawImage(ResourceLocation texture, int x, int y, int width, int height) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1, 1, 1, 1);
            Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
            Tessellator mesh = Tessellator.instance;
            mesh.startDrawingQuads();
            mesh.addVertexWithUV(x, y + height, 0, 0, 1);
            mesh.addVertexWithUV(x + width, y + height, 0, 1, 1);
            mesh.addVertexWithUV(x + width, y, 0, 1, 0);
            mesh.addVertexWithUV(x, y, 0, 0, 0);
            mesh.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    void stamp(Tessellator mesh, double left, double top, double z, double scale, int primary, int trim) {
        for (int row = 0; row < pixels.length; row++) for (int col = 0; col < pixels[row].length(); col++) {
            char pixel = pixels[row].charAt(col);
            if (pixel == '.') continue;
            mesh.setColorOpaque_I(pixel == 'a' ? primary : pixel == 'b' ? trim : OUTLINE);
            double x = left + col * scale, y = top - row * scale;
            mesh.addVertex(x, y - scale, z);
            mesh.addVertex(x + scale, y - scale, z);
            mesh.addVertex(x + scale, y, z);
            mesh.addVertex(x, y, z);
        }
    }

    public void draw(int x, int y) {
        draw(x, y, color);
    }

    public void draw(int x, int y, int primary) {
        draw(x, y, primary, accent);
    }

    private void draw(int x, int y, int primary, int trim) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        Tessellator mesh = Tessellator.instance;
        mesh.startDrawingQuads();
        for (int row = 0; row < pixels.length; row++) for (int col = 0; col < pixels[row].length(); col++) {
            char pixel = pixels[row].charAt(col);
            if (pixel == '.') continue;
            mesh.setColorOpaque_I(pixel == 'a' ? primary : pixel == 'b' ? trim : OUTLINE);
            int left = x + col, top = y + row;
            mesh.addVertex(left, top + 1, 0);
            mesh.addVertex(left + 1, top + 1, 0);
            mesh.addVertex(left + 1, top, 0);
            mesh.addVertex(left, top, 0);
        }
        mesh.draw();
        GL11.glPopAttrib();
    }

    public void drawBand(ModelRenderer arm, boolean armored) {
        float pixel = 1F / 16F, padding = armored ? .62F : .08F;
        float left = (-1 - padding) * pixel, right = (3 + padding) * pixel, depth = (2 + padding) * pixel;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            arm.postRender(pixel);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            Tessellator mesh = Tessellator.instance;
            mesh.startDrawingQuads();
            strip(mesh, left, right, depth, -.4F * pixel, .5F * pixel, accent);
            strip(mesh, left, right, depth, .5F * pixel, 3.6F * pixel, color);
            strip(mesh, left, right, depth, 3.6F * pixel, 4.15F * pixel, OUTLINE);
            mesh.draw();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private static void strip(Tessellator mesh, float left, float right, float z, float top, float bottom, int color) {
        mesh.setColorOpaque_I(color);
        face(mesh, left, -z, right, -z, top, bottom, 0, -1);
        face(mesh, right, -z, right, z, top, bottom, 1, 0);
        face(mesh, right, z, left, z, top, bottom, 0, 1);
        face(mesh, left, z, left, -z, top, bottom, -1, 0);
    }

    private static void face(Tessellator mesh, float x1, float z1, float x2, float z2, float top, float bottom, float nx, float nz) {
        mesh.setNormal(nx, 0, nz);
        mesh.addVertex(x1, top, z1);
        mesh.addVertex(x1, bottom, z1);
        mesh.addVertex(x2, bottom, z2);
        mesh.addVertex(x2, top, z2);
    }
}
