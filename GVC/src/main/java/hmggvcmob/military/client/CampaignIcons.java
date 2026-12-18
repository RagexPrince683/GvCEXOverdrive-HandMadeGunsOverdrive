package hmggvcmob.military.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

final class CampaignIcons {
    private static final ResourceLocation ATLAS = new ResourceLocation("gvcmob:textures/gui/campaign_icons.png");

    private CampaignIcons() {}

    static void draw(Minecraft client, String icon, int x, int y, int size) {
        int index = index(icon);
        client.getTextureManager().bindTexture(ATLAS);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        Gui.func_152125_a(x, y, index % 8 * 32, index / 8 * 32, 24, 24, size, size, 256, 64);
        GL11.glPopAttrib();
    }

    private static int index(String icon) {
        switch (icon) {
            case "exploration": return 1;
            case "recruitment": case "military": return 2;
            case "politics": case "political": return 3;
            case "commerce": case "economy": return 4;
            case "combat": return 5;
            case "conquest": return 6;
            case "rank": return 7;
            case "armor": return 8;
            case "banner": return 9;
            case "hidden": return 10;
            default: return 0;
        }
    }
}
