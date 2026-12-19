package hmggvcmob.military.client;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import hmggvcmob.military.MilitaryConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import org.lwjgl.opengl.GL11;

import java.io.File;

public final class ResourceHud {
    private static final int WIDTH = 126, HEIGHT = 24, MARGIN = 6, BOTTOM_INSET = 38;
    static final ResourceHud INSTANCE = new ResourceHud();
    static final int TREASURY = 0, RATIONS = 1;
    final Element[] elements = {new Element("treasury", .32F), new Element("rations", .47F)};
    private Configuration settings;
    private World world;
    private long treasury, rations;
    private int[] denominations;

    private ResourceHud() {}

    static void register() {
        INSTANCE.settings = new Configuration(new File(Minecraft.getMinecraft().mcDataDir, "config/gvc-resource-hud.cfg"));
        INSTANCE.settings.load();
        for (Element element : INSTANCE.elements) element.load(INSTANCE.settings);
        if (INSTANCE.settings.hasChanged()) INSTANCE.settings.save();
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    static java.util.Collection<com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds> questReservations(int width, int height) {
        ResourceHud hud = INSTANCE;
        if (hud.world == null || hud.world != Minecraft.getMinecraft().theWorld) return java.util.Collections.emptyList();
        java.util.List<com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds> reservations = new java.util.ArrayList<>();
        for (Element element : hud.elements) {
            if (!element.visible) continue;
            Bounds area = hud.avoidHud(element.bounds(width, MARGIN, height - BOTTOM_INSET), width, height);
            reservations.add(new com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds(area.x, area.y, area.width, area.height));
        }
        return reservations;
    }

    static void save() {
        for (Element element : INSTANCE.elements) element.save(INSTANCE.settings);
        if (INSTANCE.settings.hasChanged()) INSTANCE.settings.save();
    }

    public static void receive(World world, NBTTagCompound snapshot) {
        if (world.provider.dimensionId != snapshot.getInteger("Dimension")) return;
        INSTANCE.world = world;
        INSTANCE.treasury = snapshot.getLong("Treasury");
        INSTANCE.rations = snapshot.getLong("Rations");
        INSTANCE.denominations = snapshot.getIntArray("Denominations");
    }

    public static int denomination(int index) {
        if (INSTANCE.world == Minecraft.getMinecraft().theWorld && INSTANCE.denominations != null
                && INSTANCE.denominations.length == 4) return INSTANCE.denominations[index];
        return MilitaryConfig.denominations[index];
    }

    static boolean playerListVisible(Minecraft client) {
        return client.gameSettings.keyBindPlayerList.getKeyCode() != 0 && client.gameSettings.keyBindPlayerList.getIsKeyPressed()
                && client.getNetHandler() != null && (!client.isIntegratedServerRunning()
                || client.getNetHandler().playerInfoList.size() > 1 || client.theWorld.getScoreboard().func_96539_a(0) != null);
    }

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT) return;
        Minecraft client = Minecraft.getMinecraft();
        if (client.theWorld != world || world == null || client.thePlayer == null || client.currentScreen != null
                || client.gameSettings.hideGUI || playerListVisible(client)) return;
        int width = event.resolution.getScaledWidth(), height = event.resolution.getScaledHeight();
        draw(client, TREASURY, width, MARGIN, height - BOTTOM_INSET, false, false);
        draw(client, RATIONS, width, MARGIN, height - BOTTOM_INSET, false, false);
    }

    private Bounds avoidHud(Bounds area, int width, int height) {
        java.util.List<com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds> reserved =
                new java.util.ArrayList<>(OperationJournal.weaponHud(width, height));
        com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds map =
                com.glowingfederal.uqe.api.QuestPresentationAPI.minimapRegion(width, height);
        if (map != null) reserved.add(map);
        int x = area.x;
        for (com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds bounds : reserved) {
            if (x < bounds.x + bounds.width && x + area.width > bounds.x - 3
                    && area.y < bounds.y + bounds.height && area.y + area.height > bounds.y)
                x = Math.max(MARGIN, bounds.x - area.width - 5);
        }
        return x == area.x ? area : new Bounds(x, area.y, area.width, area.height, area.scale);
    }

    void draw(Minecraft client, int id, int width, int top, int bottom, boolean editing, boolean selected) {
        Element element = elements[id];
        if (!editing && !element.visible) return;
        Bounds area = element.bounds(width, top, bottom);
        if (!editing) area = avoidHud(area, width, bottom + BOTTOM_INSET);
        int color = id == TREASURY ? 0xF4D486 : 0xC7D49A;
        int opacity = Math.round((editing && !element.visible ? .32F : element.opacity) * 255);
        int back = opacity * 7 / 8 << 24;
        int ink = opacity << 24;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(area.x, area.y, 0);
            GL11.glScalef(area.scale, area.scale, 1);
            Gui.drawRect(0, 0, WIDTH, HEIGHT, back | 0x161A18);
            Gui.drawRect(0, 0, 2, HEIGHT, ink | color);
            if (selected) {
                Gui.drawRect(2, 0, WIDTH, 1, ink | color);
                Gui.drawRect(2, HEIGHT - 1, WIDTH, HEIGHT, ink | color);
                Gui.drawRect(WIDTH - 1, 1, WIDTH, HEIGHT - 1, ink | color);
            }
            drawSymbol(id, ink | color);
            FontRenderer font = client.fontRenderer;
            String label = I18n.format("gvc.hud." + element.name);
            long amount = id == TREASURY ? treasury : rations;
            if (client.theWorld != world) amount = 0L;
            font.drawString(font.trimStringToWidth(label, WIDTH - 24), 23, 3, ink | 0xE7E7DA);
            font.drawString(Long.toString(amount), 23, 13, ink | color);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void drawSymbol(int id, int color) {
        if (id == TREASURY) {
            Gui.drawRect(9, 6, 17, 18, color);
            Gui.drawRect(7, 8, 19, 16, color);
            Gui.drawRect(12, 8, 14, 16, (color & 0xFF000000) | 0x73613C);
        } else {
            Gui.drawRect(7, 8, 19, 17, color);
            Gui.drawRect(10, 6, 16, 8, color);
            Gui.drawRect(9, 10, 17, 15, (color & 0xFF000000) | 0x666E4F);
            Gui.drawRect(11, 12, 15, 13, color);
        }
    }

    static final class Element {
        final String name;
        final float defaultY;
        float x, y, scale, opacity;
        boolean visible;

        Element(String name, float defaultY) {
            this.name = name;
            this.defaultY = defaultY;
            reset();
        }

        void reset() {
            x = 1;
            y = defaultY;
            scale = 1;
            opacity = 1;
            visible = true;
        }

        void load(Configuration settings) {
            x = settings.getFloat("horizontalPosition", name, 1, 0, 1, "Horizontal position in the available space between screen edges.");
            y = settings.getFloat("verticalPosition", name, defaultY, 0, 1, "Vertical position above the hotbar.");
            scale = settings.getFloat("scale", name, 1, .65F, 2, "Scale relative to Minecraft's GUI scale.");
            opacity = settings.getFloat("opacity", name, 1, .2F, 1, "Element opacity.");
            visible = settings.getBoolean("visible", name, true, "Show this element during gameplay.");
        }

        void save(Configuration settings) {
            settings.get(name, "horizontalPosition", 1D).set(x);
            settings.get(name, "verticalPosition", (double)defaultY).set(y);
            settings.get(name, "scale", 1D).set(scale);
            settings.get(name, "opacity", 1D).set(opacity);
            settings.get(name, "visible", true).set(visible);
        }

        Bounds bounds(int screenWidth, int top, int bottom) {
            float size = Math.min(scale, (screenWidth - MARGIN * 2) / (float)WIDTH);
            int width = Math.round(WIDTH * size), height = Math.round(HEIGHT * size);
            int travelX = Math.max(0, screenWidth - MARGIN * 2 - width);
            int travelY = Math.max(0, bottom - top - height);
            return new Bounds(MARGIN + Math.round(travelX * x), top + Math.round(travelY * y), width, height, size);
        }

        void drag(int screenWidth, int top, int bottom, int left, int upper) {
            Bounds area = bounds(screenWidth, top, bottom);
            x = position(left - MARGIN, screenWidth - MARGIN * 2 - area.width);
            y = position(upper - top, bottom - top - area.height);
        }

        private static float position(int offset, int travel) {
            if (travel <= 0 || offset <= 5) return 0;
            if (offset >= travel - 5) return 1;
            return MathHelper.clamp_float(offset / (float)travel, 0, 1);
        }
    }

    static final class Bounds {
        final int x, y, width, height;
        final float scale;

        Bounds(int x, int y, int width, int height, float scale) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
        }

        boolean contains(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }
}
