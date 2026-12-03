package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

import java.awt.image.BufferedImage;

final class NpcChest {
    private static final int U = 16, V = 36;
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
                sprite.setRGB(U + DEPTH + x, V + y, sprite.getRGB(21 + x, 22));
                sprite.setRGB(U + DEPTH + WIDTH + x, V + y, sprite.getRGB(21 + x, 25));
            }
            for (int y = 0; y < HEIGHT; y++) {
                int color = sprite.getRGB(21 + x, 22 + y);
                sprite.setRGB(U + DEPTH + x, V + DEPTH + y, color);
                sprite.setRGB(U + DEPTH * 2 + WIDTH + x, V + DEPTH + y, color);
            }
        }
        for (int x = 0; x < DEPTH; x++) for (int y = 0; y < HEIGHT; y++) {
            sprite.setRGB(U + x, V + DEPTH + y, sprite.getRGB(21, 22 + y));
            sprite.setRGB(U + DEPTH + WIDTH + x, V + DEPTH + y, sprite.getRGB(26, 22 + y));
        }
    }
}
