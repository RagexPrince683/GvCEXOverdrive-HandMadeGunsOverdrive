package hmggvcmob.military.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import java.util.Collections;

public abstract class GvcoDestinationScreen extends GuiScreen {
    static final int MENU_BUTTON = 710;

    static GuiButton menuButton(int x, int y, int width) {
        return new FieldMenuStyle.Button(MENU_BUTTON, x, y, width, 16, I18n.format("gvc.menu.return"));
    }

    protected final void addMenuButton(int x, int y, int width) {
        buttonList.add(menuButton(x, y, width));
    }

    protected final void drawButtonHint(int mouseX, int mouseY) {
        for (Object entry : buttonList) {
            if (!(entry instanceof FieldMenuStyle.Button)) continue;
            FieldMenuStyle.Button button = (FieldMenuStyle.Button) entry;
            if (!button.visible || !button.contains(mouseX, mouseY)) continue;
            if (button.trims(mc)) {
                drawHoveringText(Collections.singletonList(button.displayString), mouseX, mouseY, fontRendererObj);
            }
            return;
        }
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == MENU_BUTTON) GvcoMenuScreen.open();
        else super.actionPerformed(button);
    }
}
