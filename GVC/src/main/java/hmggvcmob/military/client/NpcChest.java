package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

import java.awt.image.BufferedImage;

final class NpcChest {
    private static final int U = 64, V = 0;
    private static final int WIDTH = 6, HEIGHT = 4, DEPTH = 2;

    private NpcChest() {}

    static ModelRenderer attach(ModelBiped model) {
        ModelRenderer chest = new ModelRenderer(model, U, V);
        chest.addBox(-WIDTH / 2F, 0, -1.65F, WIDTH, HEIGHT, DEPTH);
        chest.setRotationPoint(0, 2.2F, -1.98F);
        chest.rotateAngleX = .30F;
        model.bipedBody.addChild(chest);
        return chest;
    }

    /** Continue the visible garment, including its climate colors and workwear, across the raised panel. */
    static void texture(BufferedImage sprite) {
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < DEPTH; y++) {
                sprite.setRGB(U + DEPTH + x, V + y, cloth(sprite, 21 + x, 22));
                sprite.setRGB(U + DEPTH + WIDTH + x, V + y, cloth(sprite, 21 + x, 25));
            }
            for (int y = 0; y < HEIGHT; y++) {
                int color = cloth(sprite, 21 + x, 22 + y);
                sprite.setRGB(U + DEPTH + x, V + DEPTH + y, color);
                sprite.setRGB(U + DEPTH * 2 + WIDTH + x, V + DEPTH + y, color);
            }
        }
        for (int x = 0; x < DEPTH; x++) for (int y = 0; y < HEIGHT; y++) {
            sprite.setRGB(U + x, V + DEPTH + y, cloth(sprite, 21, 22 + y));
            sprite.setRGB(U + DEPTH + WIDTH + x, V + DEPTH + y, cloth(sprite, 26, 22 + y));
        }
    }

    private static int cloth(BufferedImage sprite, int x, int y) {
        int outer = sprite.getRGB(x, y + 16);
        return outer >>> 24 != 0 ? outer : sprite.getRGB(x, y);
    }
}
