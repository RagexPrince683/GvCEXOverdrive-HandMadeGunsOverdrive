package hmggvcmob.military.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

final class FieldMenuStyle extends Gui {
    static final int INK = 0xFFF1EAD5, MUTED = 0xFFC0BAA3, GOLD = 0xFFE2C77E, RED = 0xFFF39C7F;
    static final int STEEL = 0xFF232625, PANEL = 0xFF292D2A, LINE = 0xFF575B4E;
    private static final ResourceLocation PLATE = new ResourceLocation("gvcmob:textures/blocks/steel_plate.png");
    private static final ResourceLocation CANVAS = new ResourceLocation("gvcmob:textures/blocks/camouflage_canvas.png");

    private FieldMenuStyle() {}

    static void frame(Minecraft client, int x, int y, int width, int height, int titleHeight) {
        drawRect(x + 2, y + 3, x + width + 3, y + height + 4, 0x91080706);
        drawRect(x, y, x + width, y + height, 0xFF101211);
        drawRect(x + 1, y + 1, x + width - 1, y + height - 1, STEEL);
        texture(client, CANVAS, x + 2, y + 2, width - 4, height - 4, .12F);
        drawRect(x + 2, y + 2, x + width - 2, y + titleHeight, 0xFF363934);
        texture(client, PLATE, x + 2, y + 2, width - 4, titleHeight - 2, .40F);
        drawRect(x + 5, y + titleHeight - 1, x + width - 5, y + titleHeight, 0xFF87846C);
        for (int cx : new int[]{x + 3, x + width - 7}) {
            rivet(cx, y + 4);
            rivet(cx, y + height - 7);
        }
    }

    static void recess(int x, int y, int width, int height) {
        drawRect(x, y, x + width, y + height, 0xFF101210);
        drawRect(x + 1, y + 1, x + width - 1, y + height - 1, PANEL);
        drawRect(x + 1, y + height - 2, x + width - 1, y + height - 1, LINE);
    }

    private static void rivet(int x, int y) {
        drawRect(x, y, x + 4, y + 4, 0xFF21231E);
        drawRect(x + 1, y + 1, x + 3, y + 3, 0xFF7F7E6A);
        drawRect(x + 1, y + 1, x + 2, y + 2, 0xFFC2B59A);
    }

    private static void texture(Minecraft client, ResourceLocation asset, int x, int y, int width, int height, float alpha) {
        if (width <= 0 || height <= 0) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        client.getTextureManager().bindTexture(asset);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(.63F, .62F, .54F, alpha);
        Tessellator mesh = Tessellator.instance;
        mesh.startDrawingQuads();
        mesh.addVertexWithUV(x, y + height, 0, 0, height / 24.0);
        mesh.addVertexWithUV(x + width, y + height, 0, width / 24.0, height / 24.0);
        mesh.addVertexWithUV(x + width, y, 0, width / 24.0, 0);
        mesh.addVertexWithUV(x, y, 0, 0, 0);
        mesh.draw();
        GL11.glPopAttrib();
    }

    static final class Button extends GuiButton {
        boolean selected;

        Button(int id, int x, int y, int width, int height, String text) {
            super(id, x, y, width, height, text);
        }

        boolean contains(int x, int y) {
            return x >= xPosition && x < xPosition + width && y >= yPosition && y < yPosition + height;
        }

        boolean trims(Minecraft client) { return client.fontRenderer.getStringWidth(displayString) > width - 6; }

        @Override public void drawButton(Minecraft client, int mouseX, int mouseY) {
            if (!visible) return;
            boolean hover = enabled && contains(mouseX, mouseY);
            drawRect(xPosition, yPosition + 1, xPosition + width, yPosition + height, 0xFF111311);
            drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + height - 1,
                    selected ? 0xFF535343 : hover ? 0xFF484D41 : 0xFF333731);
            drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + 2, LINE);
            if (selected || hover) drawRect(xPosition + 2, yPosition + height - 2, xPosition + width - 2, yPosition + height - 1, GOLD);
            drawCenteredString(client.fontRenderer, client.fontRenderer.trimStringToWidth(displayString, width - 6),
                    xPosition + width / 2, yPosition + (height - 8) / 2, selected || hover ? GOLD : enabled ? INK : MUTED);
        }
    }
}
