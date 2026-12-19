package hmggvcmob.military.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hmggvcmob.event.EventRenderPlatoonInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MilitaryReputationHud {
    private static final MilitaryReputationHud INSTANCE = new MilitaryReputationHud();
    private static final ResourceLocation TEXTURE = new ResourceLocation("gvcmob", "textures/gui/reputation_hud.png");
    // The atlas uses a 4x raster for these logical GUI coordinates.
    private static final int ATLAS_WIDTH = 256, ATLAS_HEIGHT = 128;
    private static final int WIDTH = 208, HEIGHT = 46, INSET = 10;
    private static final int MARKER_WIDTH = 9, MARKER_HEIGHT = 13, MARKER_V = 50;
    private static final int CHANGE_TICKS = 100, CHANGE_HEIGHT = 19, CHANGE_ROW_HEIGHT = 21, CHANGE_V = 66;
    private static final int ANIMATION_TICKS = 15;
    private static final double METER_LOG_LIMIT = Math.log1p(1500);
    private static final int NEGATIVE = 0xFFAA9C, NEUTRAL = 0xEEF2F5, POSITIVE = 0xA4E3EE;
    private final KeyBinding previous = new KeyBinding("gvc.reputation.key.previous", Keyboard.KEY_LEFT, "gvc.army.key.category");
    private final KeyBinding next = new KeyBinding("gvc.reputation.key.next", Keyboard.KEY_RIGHT, "gvc.army.key.category");
    private final KeyBinding pledged = new KeyBinding("gvc.reputation.key.pledged", Keyboard.KEY_UP, "gvc.army.key.category");
    private final KeyBinding visibility = new KeyBinding("gvc.reputation.key.toggle", Keyboard.KEY_DOWN, "gvc.army.key.category");
    private final Map<String, Movement> movements = new HashMap<>();
    private World world, siegeWorld;
    private NBTTagCompound siege = new NBTTagCompound();
    private NBTTagList factions = new NBTTagList();
    private NBTTagList changes = new NBTTagList();
    private String allegiance = "", settlement = "", settlementName = "", settlementFaction = "";
    private float anchorX, anchorY, interfaceScale;
    private int index;
    private int changeTicks;
    private final java.util.List<com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds> questBounds = new java.util.ArrayList<>();

    static java.util.Collection<com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds> questReservations(int width, int height) {
        return INSTANCE.questBounds;
    }
    private long clock;
    private boolean visible = true;
    private boolean showcase;

    private MilitaryReputationHud() {}

    public static void register() {
        net.minecraftforge.common.config.Configuration settings = new net.minecraftforge.common.config.Configuration(
                new java.io.File(Minecraft.getMinecraft().mcDataDir, "config/gvc-alignment-hud.cfg"));
        settings.load();
        INSTANCE.visible = settings.getBoolean("visible", "hud", true, "Show the alignment HUD on startup.");
        INSTANCE.anchorX = settings.getFloat("horizontalPosition", "hud", .5F, 0, 1, "Horizontal position between the left and right edges.");
        INSTANCE.anchorY = settings.getFloat("verticalPosition", "hud", 0, 0, 1, "Vertical position between the top and bottom safe margins.");
        INSTANCE.interfaceScale = settings.getFloat("scale", "hud", 1, .65F, 2, "Scale relative to Minecraft's GUI scale.");
        if (settings.hasChanged()) settings.save();
        for (KeyBinding key : new KeyBinding[]{INSTANCE.previous, INSTANCE.next, INSTANCE.pledged, INSTANCE.visibility}) {
            ClientRegistry.registerKeyBinding(key);
        }
        FMLCommonHandler.instance().bus().register(INSTANCE);
        MinecraftForge.EVENT_BUS.register(INSTANCE);
        ResourceHud.register();
    }

    static NBTTagCompound profile(String id) {
        if (Minecraft.getMinecraft().theWorld != INSTANCE.world) return new NBTTagCompound();
        for (int i = 0; i < INSTANCE.factions.tagCount(); i++) {
            NBTTagCompound row = INSTANCE.factions.getCompoundTagAt(i);
            if (id.equals(row.getString("Id"))) return row;
        }
        return new NBTTagCompound();
    }

    public static void accept(World world, NBTTagCompound snapshot) {
        if (world != null && snapshot.getInteger("Dimension") == world.provider.dimensionId) INSTANCE.update(world, snapshot);
    }

    public static void acceptSiege(World world, NBTTagCompound snapshot) {
        if (snapshot.getInteger("Dimension") != world.provider.dimensionId) return;
        INSTANCE.siegeWorld = world;
        INSTANCE.siege = snapshot;
    }

    static NBTTagCompound recentChange(String id) {
        if (INSTANCE.world == Minecraft.getMinecraft().theWorld && INSTANCE.changeTicks > 0) {
            for (int i = 0; i < INSTANCE.changes.tagCount(); i++) {
                NBTTagCompound change = INSTANCE.changes.getCompoundTagAt(i);
                if (id.equals(change.getString("Id"))) return change;
            }
        }
        return new NBTTagCompound();
    }

    private boolean draws(Minecraft client) {
        return visible && !client.gameSettings.hideGUI && client.currentScreen == null && client.thePlayer != null
                && client.theWorld == world && factions.tagCount() != 0 && !showcase && !ResourceHud.playerListVisible(client);
    }

    private void update(World current, NBTTagCompound snapshot) {
        String selected = world == current && factions.tagCount() > 0 ? factions.getCompoundTagAt(index).getString("Id") : "";
        if (world != current) {
            changes = new NBTTagList();
            changeTicks = 0;
            movements.clear();
        }
        if (snapshot.hasKey("Changes", 9)) {
            mergeChanges(snapshot.getTagList("Changes", 10));
            changeTicks = CHANGE_TICKS;
        }
        NBTTagList incoming = snapshot.getTagList("Factions", 10);
        if (world == current) {
            for (int row = 0; row < incoming.tagCount(); row++) {
                NBTTagCompound faction = incoming.getCompoundTagAt(row);
                String id = faction.getString("Id");
                int previousIndex = find(id);
                if (previousIndex < 0) continue;
                int previous = factions.getCompoundTagAt(previousIndex).getInteger("Reputation");
                int score = faction.getInteger("Reputation");
                if (previous != score) {
                    double start = marker(id, previous, 0);
                    movements.put(id, new Movement(start, marker(score), clock));
                }
            }
        }
        world = current;
        factions = incoming;
        allegiance = snapshot.getString("Allegiance");
        settlement = snapshot.getString("SettlementType");
        settlementName = snapshot.getString("SettlementName");
        settlementFaction = snapshot.getString("SettlementFaction");
        showcase = snapshot.getBoolean("Showcase");
        EventRenderPlatoonInfo.updateAllegiance(current, allegiance);
        int saved = find(selected.isEmpty() ? allegiance : selected);
        index = Math.max(0, saved);
    }

    private void mergeChanges(NBTTagList incoming) {
        Map<String, NBTTagCompound> combined = new LinkedHashMap<>();
        accumulate(combined, incoming);
        if (changeTicks > 0) accumulate(combined, changes);
        changes = new NBTTagList();
        for (NBTTagCompound entry : combined.values()) {
            if (entry.getInteger("Delta") != 0) changes.appendTag(entry);
        }
    }

    private static void accumulate(Map<String, NBTTagCompound> combined, NBTTagList batch) {
        for (int i = 0; i < batch.tagCount(); i++) {
            NBTTagCompound entry = batch.getCompoundTagAt(i);
            String id = entry.getString("Id");
            NBTTagCompound existing = combined.get(id);
            if (existing == null) {
                combined.put(id, (NBTTagCompound)entry.copy());
                continue;
            }
            existing.setInteger("Delta", existing.getInteger("Delta") + entry.getInteger("Delta"));
            if (!existing.getString("Reason").equals(entry.getString("Reason"))) {
                existing.setString("Reason", "gvc.hud.alignment.recent_activity");
            }
        }
    }

    private int find(String id) {
        for (int i = 0; i < factions.tagCount(); i++) {
            if (factions.getCompoundTagAt(i).getString("Id").equals(id)) return i;
        }
        return -1;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        clock++;
        if (!movements.isEmpty()) movements.values().removeIf(movement -> clock - movement.started >= ANIMATION_TICKS);
        if (changeTicks > 0) changeTicks--;
        Minecraft client = Minecraft.getMinecraft();
        int step = 0;
        while (previous.isPressed()) step--;
        while (next.isPressed()) step++;
        boolean selectPledged = false, toggle = false;
        while (pledged.isPressed()) selectPledged = true;
        while (visibility.isPressed()) toggle = !toggle;
        if (client.currentScreen != null || client.theWorld != world || factions.tagCount() == 0) return;
        if (toggle) visible = !visible;
        if (step != 0) {
            index = Math.floorMod(index + step, factions.tagCount());
            visible = true;
        }
        if (selectPledged && find(allegiance) >= 0) {
            index = find(allegiance);
            visible = true;
        }
    }

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        Minecraft client = Minecraft.getMinecraft();
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT) return;
        questBounds.clear();
        if (client.theWorld != world) return;
        int screenW = event.resolution.getScaledWidth(), screenH = event.resolution.getScaledHeight();
        FontRenderer font = client.fontRenderer;
        boolean draw = draws(client);
        boolean showSiege = siegeWorld == world && siege.getBoolean("Attacked") && !client.gameSettings.hideGUI
                && client.currentScreen == null;
        float scale = Math.min(interfaceScale, (screenW - 18) / (float)WIDTH);
        int top = BossStatus.statusBarTime > 0 ? 27 : 7;
        int layoutWidth = screenW;
        com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds map = com.glowingfederal.uqe.api.QuestPresentationAPI.minimapRegion(screenW, screenH);
        if (map != null && top + Math.round((screenH - top - 62 - HEIGHT * scale) * anchorY) < map.y + map.height) {
            layoutWidth = map.x - 3;
            scale = Math.min(scale, (layoutWidth - 16) / (float)WIDTH);
        }
        int x = 8 + Math.round((layoutWidth - 16 - WIDTH * scale) * anchorX);
        if (client.gameSettings.showInventoryAchievementHint && x + WIDTH * scale > screenW - 160) top = Math.max(top, 35);
        int noticeRoom = Math.max(1, (int)((screenH / 2F - top - 5) / scale - HEIGHT) / CHANGE_ROW_HEIGHT);
        if (showSiege && x < 221 && anchorY < .2F) {
            int roomAboveChat = screenH * 58 / 100 - top - 58 - Math.round(HEIGHT * scale);
            noticeRoom = Math.min(noticeRoom, Math.max(0, (int)(roomAboveChat / (CHANGE_ROW_HEIGHT * scale))));
        }
        int rows = changeTicks == 0 ? 0 : Math.min(changes.tagCount(), Math.min(3, noticeRoom));
        int usedHeight = Math.round((HEIGHT + rows * CHANGE_ROW_HEIGHT) * scale);
        int y = top + Math.round(Math.max(0, screenH - top - 62 - usedHeight) * anchorY);
        if (showSiege) {
            int siegeY = draw && y < top + 50 && x < 221 ? y + usedHeight + 5 : top;
            int siegeWidth = Math.min(216, screenW - 12);
            questBounds.add(new com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds(6, siegeY, siegeWidth, 53));
            drawSiege(font, 6, siegeY, siegeWidth);
        }
        if (!showSiege && !settlement.isEmpty() && !client.gameSettings.hideGUI && client.currentScreen == null) {
            String name = SettlementNames.name(settlement, settlementName);
            String label = I18n.format("gvc.atlas.settlement_hud", name, settlementFaction);
            int labelY = draw && y < 22 && x < font.getStringWidth(label) + 8 ? y + usedHeight + 5 : 5;
            questBounds.add(new com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds(5, labelY,
                    Math.min(font.getStringWidth(label), screenW - 10), font.FONT_HEIGHT));
            font.drawStringWithShadow(font.trimStringToWidth(label, screenW - 10), 5, labelY, 0xEEEBDD);
        }
        if (!draw) return;
        questBounds.add(new com.glowingfederal.uqe.api.QuestPresentationAPI.Bounds(x, y, Math.round(WIDTH * scale), usedHeight));
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glScalef(scale, scale, 1);
        try {
            drawPlate(client, factions.getCompoundTagAt(index), rows, event.partialTicks);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void drawSiege(FontRenderer font, int x, int y, int width) {
        if (width < 100) return;
        net.minecraft.client.gui.Gui.drawRect(x, y, x + width, y + 53, 0xE51C211E);
        net.minecraft.client.gui.Gui.drawRect(x, y, x + 2, y + 53, 0xFFC2A466);
        String title = SettlementNames.name(siege.getString("Type"), "");
        font.drawStringWithShadow(font.trimStringToWidth(title, width - 13), x + 7, y + 4, 0xEFE8CF);
        font.drawStringWithShadow(font.trimStringToWidth(siege.getString("Controller"), width - 13), x + 7, y + 14, 0xC9D1C9);
        String state = I18n.format(siege.getString("SiegePhase"));
        int progress = siege.getInteger("Progress");
        String percent = progress + "%";
        int amount = font.getStringWidth(percent);
        font.drawStringWithShadow(font.trimStringToWidth(state, width - amount - 18), x + 7, y + 24, 0xE8E0CB);
        font.drawStringWithShadow(percent, x + width - 6 - amount, y + 24, 0xE8E0CB);
        String reason = I18n.format(siege.getString("SiegeBlock"));
        String line = I18n.format("gvc.military.siege.hud.detail", reason, I18n.format(siege.getBoolean("Reserves")
                ? "gvc.military.siege.hud.reserves" : "gvc.military.siege.hud.no_reserves"));
        font.drawStringWithShadow(font.trimStringToWidth(line, width - 13), x + 7, y + 34, 0xC9D1C9);
        net.minecraft.client.gui.Gui.drawRect(x + 7, y + 46, x + width - 6, y + 49, 0xFF4C544B);
        if (progress > 0) net.minecraft.client.gui.Gui.drawRect(x + 7, y + 46,
                x + 7 + Math.max(1, (width - 13) * progress / 100), y + 49, 0xFFD7B36F);
    }

    private void drawPlate(Minecraft client, NBTTagCompound faction, int rows, float partialTicks) {
        FontRenderer font = client.fontRenderer;
        int score = faction.getInteger("Reputation");
        String value = (score > 0 ? "+" : "") + score;
        double marker = marker(faction.getString("Id"), score, partialTicks);
        int alpha = Math.min(255, changeTicks * 15);
        int noticeY = HEIGHT + 2 - Math.max(0, 2 - (CHANGE_TICKS - changeTicks));
        drawTextures(client, marker, noticeY, rows, alpha);

        FactionInsignia.drawIdentity(faction, 11, 9, 11);
        int right = WIDTH - INSET;
        int scoreX = right - font.getStringWidth(value);
        int nameX = 29;
        font.drawStringWithShadow(font.trimStringToWidth(faction.getString("Name"), scoreX - nameX - 6), nameX, 6, NEUTRAL);
        font.drawStringWithShadow(value, scoreX, 6, standingColor(score));
        String title = I18n.format(faction.getString("AlignmentTitle"));
        font.drawString(font.trimStringToWidth(title, right - nameX), nameX, 16, 0xC0CCD3);

        int captionWidth = WIDTH / 3 - INSET - 2;
        String hostile = font.trimStringToWidth(I18n.format("gvc.atlas.hostile"), captionWidth);
        String neutral = font.trimStringToWidth(I18n.format("gvc.atlas.neutral"), captionWidth);
        String allied = font.trimStringToWidth(I18n.format("gvc.atlas.allied"), captionWidth);
        font.drawString(hostile, INSET, 36, 0xEAB5AC);
        font.drawString(neutral, (WIDTH - font.getStringWidth(neutral)) / 2, 36, 0xC5CFD7);
        font.drawString(allied, right - font.getStringWidth(allied), 36, 0xADDCE5);

        for (int i = 0; i < rows; i++) {
            NBTTagCompound change = changes.getCompoundTagAt(i);
            int delta = change.getInteger("Delta");
            String amount = (delta > 0 ? "+" : "") + delta;
            int rowY = noticeY + i * CHANGE_ROW_HEIGHT + 1;
            int amountX = WIDTH - 14 - font.getStringWidth(amount);
            int opacity = alpha << 24;
            font.drawString(font.trimStringToWidth(change.getString("Name"), amountX - 20), 14, rowY, opacity | NEUTRAL);
            font.drawString(font.trimStringToWidth(I18n.format(change.getString("Reason")), WIDTH - 28),
                    14, rowY + 9, opacity | 0xC0CCD3);
            font.drawString(amount, amountX, rowY, opacity | standingColor(delta));
        }
    }

    private static int standingColor(int score) {
        return score < 0 ? NEGATIVE : score > 0 ? POSITIVE : NEUTRAL;
    }

    private double marker(String id, int score, float partialTicks) {
        Movement movement = movements.get(id);
        if (movement == null) return marker(score);
        double time = Math.min(1, (clock - movement.started + partialTicks) / ANIMATION_TICKS);
        double eased = time * time * (3 - 2 * time);
        return movement.from + (movement.to - movement.from) * eased;
    }

    private static double marker(int score) {
        double travel = Math.min(1, Math.log1p(Math.abs((double)score)) / METER_LOG_LIMIT);
        return WIDTH / 2.0 + Integer.signum(score) * travel * (WIDTH / 2 - INSET - 2);
    }

    private static final class Movement {
        final double from, to;
        final long started;

        Movement(double from, double to, long started) {
            this.from = from;
            this.to = to;
            this.started = started;
        }
    }

    private static void drawTextures(Minecraft client, double marker, int noticeY, int rows, int alpha) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1, 1, 1, 1);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            client.getTextureManager().bindTexture(TEXTURE);
            Tessellator mesh = Tessellator.instance;
            mesh.startDrawingQuads();
            mesh.setColorRGBA(255, 255, 255, 255);
            drawSprite(mesh, 0, 0, WIDTH, HEIGHT, 0);
            drawSprite(mesh, marker - MARKER_WIDTH / 2.0, 22, MARKER_WIDTH, MARKER_HEIGHT, MARKER_V);
            mesh.setColorRGBA(255, 255, 255, alpha);
            for (int i = 0; i < rows; i++) {
                drawSprite(mesh, INSET, noticeY + i * CHANGE_ROW_HEIGHT, WIDTH - 2 * INSET, CHANGE_HEIGHT, CHANGE_V);
            }
            mesh.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void drawSprite(Tessellator mesh, double x, int y, int width, int height, int textureY) {
        double u = width / (double)ATLAS_WIDTH;
        double vTop = textureY / (double)ATLAS_HEIGHT, vBottom = (textureY + height) / (double)ATLAS_HEIGHT;
        mesh.addVertexWithUV(x, y + height, 0, 0, vBottom);
        mesh.addVertexWithUV(x + width, y + height, 0, u, vBottom);
        mesh.addVertexWithUV(x + width, y, 0, u, vTop);
        mesh.addVertexWithUV(x, y, 0, 0, vTop);
    }
}
