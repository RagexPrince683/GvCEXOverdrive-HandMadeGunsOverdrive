package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

import java.awt.image.BufferedImage;

/** Hair beyond the head cube. The colors come from unused texels in the selected face cell. */
final class NpcHair {
    private final ModelRenderer left, right, braid, bun;

    NpcHair(ModelBiped model) {
        left = add(model, 32, -4.45F, -2.35F, -.6F, 2, 5, 2);
        right = add(model, 40, 2.45F, -2.35F, -.5F, 2, 5, 2);
        braid = add(model, 48, 2.85F, -1F, -2.85F, 1, 6, 1);
        bun = add(model, 52, -1.75F, -5.75F, 3.75F, 4, 3, 2);
    }

    private static ModelRenderer add(ModelBiped model, int u, float x, float y, float z, int width, int height, int depth) {
        ModelRenderer part = new ModelRenderer(model, u, 48);
        part.addBox(x, y, z, width, height, depth);
        model.bipedHead.addChild(part);
        return part;
    }

    void style(int face, boolean child) {
        left.showModel = face == 0 || face == 3 || face == 5;
        right.showModel = face == 0 || face == 5 || face == 7;
        braid.showModel = !child && (face == 2 || face == 7);
        bun.showModel = face == 4 || face == 6 || child && face == 2;
    }

    static void texture(BufferedImage sprite, BufferedImage faces, int row) {
        int base = faces.getRGB(1, row), light = faces.getRGB(2, row), shadow = faces.getRGB(3, row);
        int tie = faces.getRGB(4, row);
        if ((base >>> 24) == 0) {
            // Legacy resource packs have no hair palette or geometry in this region.
            for (int y = 48; y < 56; y++) for (int x = 32; x < 64; x++) sprite.setRGB(x, y, 0);
            return;
        }
        fabric(sprite, 32, 2, 5, 2, base, light, shadow, 0);
        fabric(sprite, 40, 2, 5, 2, base, light, shadow, 0);
        fabric(sprite, 48, 1, 6, 1, base, light, shadow, tie);
        fabric(sprite, 52, 4, 3, 2, base, light, shadow, 0);
    }

    private static void fabric(BufferedImage sprite, int u, int width, int height, int depth,
                               int base, int light, int shadow, int tie) {
        int v = 48;
        for (int y = 0; y < depth; y++) for (int x = 0; x < width; x++) {
            sprite.setRGB(u + depth + x, v + y, light);
            sprite.setRGB(u + depth + width + x, v + y, shadow);
        }
        for (int y = 0; y < height; y++) for (int x = 0; x < 2 * (width + depth); x++) {
            int color = x % 3 == 1 ? light : x % 3 == 0 ? shadow : base;
            if (y == height - 1 || (y + x) % 5 == 0) color = base;
            if (tie != 0 && y == height - 2) color = tie;
            sprite.setRGB(u + x, v + depth + y, color);
        }
    }
}
