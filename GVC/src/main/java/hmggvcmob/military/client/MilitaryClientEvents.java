
package hmggvcmob.military.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;

import java.lang.reflect.Field;

public final class MilitaryClientEvents {
    private static final MilitaryClientEvents INSTANCE = new MilitaryClientEvents();
    private static final Field LEFT = ReflectionHelper.findField(GuiContainer.class, "guiLeft", "field_147003_i");
    private static final Field TOP = ReflectionHelper.findField(GuiContainer.class, "guiTop", "field_147009_r");
    private static final Field WIDTH = ReflectionHelper.findField(GuiContainer.class, "xSize", "field_146999_f");
    private final KeyBinding menu = binding("gvc.menu.key", Keyboard.KEY_HOME);
    private final KeyBinding atlas = binding("gvc.atlas.key", Keyboard.KEY_NONE);
    private final KeyBinding factions = binding("gvc.menu.key.factions", Keyboard.KEY_NONE);
    private final KeyBinding military = binding("gvc.menu.key.military", Keyboard.KEY_NONE);
    private final KeyBinding training = binding("gvc.training.key", Keyboard.KEY_NONE);
    private final KeyBinding office = binding("gvc.menu.key.office", Keyboard.KEY_NONE);

    private static KeyBinding binding(String name, int key) {
        return new KeyBinding(name, key, "gvc.army.key.category");
    }

    public static void register() {
        MilitaryClientEvents events = INSTANCE;
        for (KeyBinding key : new KeyBinding[]{events.menu, events.atlas, events.factions, events.military, events.office, events.training}) {
            ClientRegistry.registerKeyBinding(key);
        }
        FMLCommonHandler.instance().bus().register(events);
        MinecraftForge.EVENT_BUS.register(events);
        CampaignToast.register();
    }

    @SubscribeEvent public void keys(InputEvent.KeyInputEvent event) {
        Minecraft client = Minecraft.getMinecraft();
        if (client.thePlayer == null || client.currentScreen != null) return;
        if (menu.isPressed()) GvcoMenuScreen.open();
        else if (atlas.isPressed()) GvcoMenuScreen.openAtlas();
        else if (factions.isPressed()) FactionOverviewScreen.open();
        else if (military.isPressed()) GvcoMenuScreen.openMilitary();
        else if (office.isPressed()) GvcoMenuScreen.openOffice();
        else if (training.isPressed()) OperationJournal.training();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void gameplayMenu(GuiOpenEvent event) {
        if (Minecraft.getMinecraft().thePlayer == null || event.gui == null) return;
        if (event.gui instanceof GvcoMenuScreen || event.gui instanceof GvcoDestinationScreen
                || event.gui instanceof ArmyCommandScreen || MilitaryFieldManual.isOpen(event.gui)) {
            OperationJournal.promptIntroduction();
        }
    }

    static String trainingKey() { return path(INSTANCE.training, "gvc.training.path"); }

    static String control(String control) {
        KeyBinding key = control.equals("atlas") ? INSTANCE.atlas : control.equals("military") ? INSTANCE.military : INSTANCE.office;
        return path(key, "gvc.training.path." + control);
    }

    private static String path(KeyBinding key, String fallback) {
        if (key.getKeyCode() != 0) return net.minecraft.client.settings.GameSettings.getKeyDisplayString(key.getKeyCode());
        int menuKey = INSTANCE.menu.getKeyCode();
        String menu = menuKey == 0 ? I18n.format("gvc.training.inventory_menu")
                : net.minecraft.client.settings.GameSettings.getKeyDisplayString(menuKey);
        return I18n.format(fallback, menu);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void addButton(GuiScreenEvent.InitGuiEvent.Post event) {
        if (MilitaryFieldManual.isOpen(event.gui)) {
            event.buttonList.add(GvcoDestinationScreen.menuButton(event.gui.width / 2 + 42,
                    (event.gui.height - Math.min(220, event.gui.height - 10)) / 2 + 7, 62));
            return;
        }
        if (!(event.gui instanceof GuiInventory) && !(event.gui instanceof GuiContainerCreative)) return;
        int left, top, panelWidth;
        try {
            left = LEFT.getInt(event.gui);
            top = TOP.getInt(event.gui);
            panelWidth = WIDTH.getInt(event.gui);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
        int x = left + panelWidth + 2;
        int buttonWidth = Math.min(55, event.gui.width - 2 - x);
        if (buttonWidth < 20) {
            x = left + panelWidth - 20;
            buttonWidth = 18;
        }
        event.buttonList.add(new MilitaryButton(x, top + 5, buttonWidth));
    }

    @SubscribeEvent
    public void open(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.button instanceof MilitaryButton || MilitaryFieldManual.isOpen(event.gui)
                && event.button.id == GvcoDestinationScreen.MENU_BUTTON) {
            event.setCanceled(true);
            GvcoMenuScreen.open();
        }
    }

    private static final class MilitaryButton extends GuiButton {
        MilitaryButton(int x, int y, int width) {
            super(714, x, y, width, 20, width < 46 ? "GVC" : I18n.format("gvc.menu.title"));
        }
    }
}
