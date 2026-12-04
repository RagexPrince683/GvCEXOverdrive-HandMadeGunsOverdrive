package hmggvcmob.military.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hmggvcmob.event.EventRenderPlatoonInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;

public final class MilitaryReputationHud {
    private static final MilitaryReputationHud INSTANCE = new MilitaryReputationHud();
    private static final int CHANGE_TICKS = 80, CHANGE_ROW_HEIGHT = 10;
    private final KeyBinding previous = new KeyBinding("gvc.reputation.key.previous", Keyboard.KEY_LEFT, "gvc.army.key.category");
    private final KeyBinding next = new KeyBinding("gvc.reputation.key.next", Keyboard.KEY_RIGHT, "gvc.army.key.category");
    private final KeyBinding pledged = new KeyBinding("gvc.reputation.key.pledged", Keyboard.KEY_UP, "gvc.army.key.category");
    private final KeyBinding visibility = new KeyBinding("gvc.reputation.key.toggle", Keyboard.KEY_DOWN, "gvc.army.key.category");
    private World world;
    private NBTTagList factions = new NBTTagList();
    private NBTTagList changes = new NBTTagList();
    private String allegiance = "", settlement = "", settlementFaction = "";
    private int index;
    private int changeTicks;
    private boolean visible = true;
    private boolean showcase;

    private MilitaryReputationHud() {}

    public static void register() {
        for (KeyBinding key : new KeyBinding[]{INSTANCE.previous, INSTANCE.next, INSTANCE.pledged, INSTANCE.visibility}) {
            ClientRegistry.registerKeyBinding(key);
        }
        FMLCommonHandler.instance().bus().register(INSTANCE);
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    public static void accept(World world, NBTTagCompound snapshot) {
        INSTANCE.update(world, snapshot);
    }

    static NBTTagCompound recentChange(String id) {
        if (INSTANCE.world == Minecraft.getMinecraft().theWorld) {
            for (int i = 0; i < INSTANCE.changes.tagCount(); i++) {
                NBTTagCompound change = INSTANCE.changes.getCompoundTagAt(i);
                if (id.equals(change.getString("Id"))) return change;
            }
        }
        return new NBTTagCompound();
    }

    private static int cardWidth(int screenWidth) { return Math.min(190, screenWidth - 32); }

    private int changeRows(ScaledResolution resolution, int y) {
        if (changeTicks == 0) return 0;
        int room = resolution.getScaledHeight() - y - 27 - 44;
        return Math.min(changes.tagCount(), Math.max(0, room / CHANGE_ROW_HEIGHT));
    }

    private boolean draws(Minecraft client) {
        return visible && !client.gameSettings.hideGUI && client.currentScreen == null && client.thePlayer != null
                && client.theWorld == world && factions.tagCount() != 0 && !showcase;
    }

    private void update(World current, NBTTagCompound snapshot) {
        String selected = world == current && factions.tagCount() > 0 ? factions.getCompoundTagAt(index).getString("Id") : "";
        if (world != current) {
            changes = new NBTTagList();
            changeTicks = 0;
        }
        if (snapshot.hasKey("Changes", 9)) {
            changes = snapshot.getTagList("Changes", 10);
            changeTicks = CHANGE_TICKS;
        }
        world = current;
        factions = snapshot.getTagList("Factions", 10);
        allegiance = snapshot.getString("Allegiance");
        settlement = snapshot.getString("SettlementType");
        settlementFaction = snapshot.getString("SettlementFaction");
        showcase = snapshot.getBoolean("Showcase");
        EventRenderPlatoonInfo.updateAllegiance(current, allegiance);
        int saved = find(selected.isEmpty() ? allegiance : selected);
        index = Math.max(0, saved);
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
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT || client.theWorld != world) return;
        if (!settlement.isEmpty() && !client.gameSettings.hideGUI && client.currentScreen == null) {
            FontRenderer font = client.fontRenderer;
            String name = I18n.format("gvc.military.gui.site." + settlement);
            String label = I18n.format("gvc.atlas.settlement_hud", name, settlementFaction);
            int available = draws(client) && BossStatus.statusBarTime <= 0
                    ? (event.resolution.getScaledWidth() - cardWidth(event.resolution.getScaledWidth())) / 2 - 10
                    : event.resolution.getScaledWidth() - 10;
            int y = font.getStringWidth(label) > available && draws(client) && BossStatus.statusBarTime <= 0
                    ? 36 + changeRows(event.resolution, 6) * CHANGE_ROW_HEIGHT : 5;
            font.drawStringWithShadow(font.trimStringToWidth(label, event.resolution.getScaledWidth() - 10), 5, y, 0xEEEBDD);
        }
        if (!draws(client)) return;
        NBTTagCompound faction = factions.getCompoundTagAt(index);
        FontRenderer font = client.fontRenderer;
        int width = cardWidth(event.resolution.getScaledWidth());
        int x = (event.resolution.getScaledWidth() - width) / 2;
        int y = BossStatus.statusBarTime > 0 ? 27 : 6;
        int color = 0xFF000000 | faction.getInteger("Color");
        int score = faction.getInteger("Reputation");
        String value = (score > 0 ? "+" : "") + score;
        int right = x + width - 12 - font.getStringWidth(value);
        int rows = changeRows(event.resolution, y);
        Gui.drawRect(x, y, x + width, y + 27 + rows * CHANGE_ROW_HEIGHT, 0xFF000000 | faction.getInteger("Secondary"));
        Gui.drawRect(x, y, x + width, y + 1, 0xFF000000 | faction.getInteger("Accent"));
        FactionInsignia.fromKey(faction.getString("Insignia")).draw(x + 12, y + 4, color);
        font.drawStringWithShadow("<", x + 4, y + 4, 0xAAB9B1);
        font.drawStringWithShadow(">", x + width - 9, y + 4, 0xAAB9B1);
        font.drawStringWithShadow(font.trimStringToWidth(faction.getString("Name"), Math.max(0, right - x - 30)), x + 26, y + 4, color);
        font.drawStringWithShadow(value, right, y + 4, score < 0 ? 0xE5A08E : 0xF0F4EA);
        font.drawString(font.trimStringToWidth(faction.getString("Standing"), width - 70), x + 13, y + 15, 0xD9E1D8);
        int meterRight = x + width - 12, meterLeft = meterRight - 48, middle = meterLeft + 24;
        int fill = (int)Math.round(24 * Math.min(1, Math.log1p(Math.abs((double)score)) / Math.log1p(10000)));
        Gui.drawRect(meterLeft, y + 18, meterRight, y + 21, 0xFF41504A);
        if (score < 0) Gui.drawRect(middle - fill, y + 18, middle, y + 21, 0xFFE5A08E);
        else if (score > 0) Gui.drawRect(middle, y + 18, middle + fill, y + 21, color);
        Gui.drawRect(middle, y + 17, middle + 1, y + 22, 0xFFCBD9CE);
        for (int i = 0; i < rows; i++) {
            NBTTagCompound change = changes.getCompoundTagAt(i);
            int delta = change.getInteger("Delta");
            String amount = (delta > 0 ? "+" : "") + delta;
            int amountX = meterRight - font.getStringWidth(amount);
            int rowY = y + 26 + i * CHANGE_ROW_HEIGHT;
            font.drawString(font.trimStringToWidth(change.getString("Name"), amountX - x - 19), x + 13, rowY, 0xD9E1D8);
            font.drawString(amount, amountX, rowY, delta > 0 ? 0xA1DAA9 : 0xE5A08E);
        }
    }
}
