package hmggvcmob.military.client;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hmggvcmob.military.CampaignAchievements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.ArrayDeque;
import java.util.Queue;

public final class CampaignToast {
    private static final CampaignToast INSTANCE = new CampaignToast();
    private static final int QUEUE_LIMIT = 5, DISPLAY_TICKS = 54;
    private static final ResourceLocation SOUND = new ResourceLocation("random.levelup");

    private final Queue<CampaignAchievements.Definition> queue = new ArrayDeque<>();
    private Configuration settings;
    private boolean visible, sound;
    private World world;
    private CampaignAchievements.Definition current;
    private int ticks, overflow, summarized;

    private CampaignToast() {}

    static void register() {
        CampaignToast toast = INSTANCE;
        toast.settings = new Configuration(new File(Minecraft.getMinecraft().mcDataDir, "config/gvc-campaign-client.cfg"));
        toast.settings.load();
        toast.visible = toast.settings.get("notifications", "visible", true, "Display GVCO achievement notifications above the HUD.").getBoolean();
        toast.sound = toast.settings.get("notifications", "sound", true, "Play a sound when a GVCO achievement notification begins.").getBoolean();
        if (toast.settings.hasChanged()) toast.settings.save();
        MinecraftForge.EVENT_BUS.register(toast);
        FMLCommonHandler.instance().bus().register(toast);
    }

    static boolean visible() { return INSTANCE.visible; }
    static boolean sound() { return INSTANCE.sound; }

    static void toggleVisible() {
        CampaignToast toast = INSTANCE;
        toast.visible = !toast.visible;
        toast.settings.get("notifications", "visible", true).set(toast.visible);
        toast.settings.save();
        if (!toast.visible) toast.clear();
    }

    static void toggleSound() {
        CampaignToast toast = INSTANCE;
        toast.sound = !toast.sound;
        toast.settings.get("notifications", "sound", true).set(toast.sound);
        toast.settings.save();
    }

    public static void receive(Minecraft client, NBTTagCompound data) {
        if (client.thePlayer == null || client.thePlayer.dimension != data.getInteger("Dimension")) return;
        CampaignAchievements.Definition definition = CampaignAchievements.get(data.getString("Id"));
        if (definition == null) return;
        AchievementsScreen.earned(client);
        CampaignToast toast = INSTANCE;
        toast.switchWorld(client.theWorld);
        if (!toast.visible || definition == toast.current || toast.queue.contains(definition)) return;
        if (toast.queue.size() >= QUEUE_LIMIT || toast.overflow > 0) toast.overflow = Math.min(999, toast.overflow + 1);
        else toast.queue.add(definition);
    }

    private void switchWorld(World next) {
        if (world == next) return;
        world = next;
        clear();
    }

    private void clear() {
        queue.clear();
        current = null;
        overflow = summarized = ticks = 0;
    }

    private boolean canDisplay(Minecraft client) {
        return visible && world != null && world == client.theWorld && client.thePlayer != null && client.currentScreen == null
                && !client.gameSettings.hideGUI && !ResourceHud.playerListVisible(client);
    }

    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getMinecraft();
        switchWorld(client.theWorld);
        if (!canDisplay(client) || ticks > 0 && --ticks > 0) return;
        current = queue.poll();
        summarized = 0;
        if (current == null) {
            summarized = overflow;
            overflow = 0;
            if (summarized == 0) return;
        }
        ticks = DISPLAY_TICKS;
        if (sound && current != null) client.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(SOUND, 1F));
    }

    @SubscribeEvent public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT || ticks <= 0) return;
        Minecraft client = Minecraft.getMinecraft();
        if (!canDisplay(client)) return;
        String heading = I18n.format("gvc.campaign.toast.earned");
        String label = current == null ? I18n.format("gvc.campaign.toast.more", summarized)
                : I18n.format("gvc.campaign.achievement." + current.id + ".name");
        int width = Math.min(216, event.resolution.getScaledWidth() - 16);
        int x = (event.resolution.getScaledWidth() - width) / 2, y = 7;
        Gui.drawRect(x + 1, y + 2, x + width + 1, y + 33, 0xA0101210);
        FieldMenuStyle.recess(x, y, width, 31);
        Gui.drawRect(x + 1, y + 1, x + width - 1, y + 2, FieldMenuStyle.GOLD);
        CampaignIcons.draw(client, current == null ? "trophy" : current.icon, x + 4, y + 4, 23);
        client.fontRenderer.drawString(client.fontRenderer.trimStringToWidth(heading, width - 36), x + 32, y + 5, FieldMenuStyle.GOLD);
        client.fontRenderer.drawString(client.fontRenderer.trimStringToWidth(label, width - 36), x + 32, y + 17, FieldMenuStyle.INK);
    }
}
