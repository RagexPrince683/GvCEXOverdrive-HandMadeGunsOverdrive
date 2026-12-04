package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;

/** The first 64 columns use the expanded skin layout. Extra model pieces occupy the right half. */
final class NpcClothing {
    static final ResourceLocation FALLBACK = new ResourceLocation("gvcmob:textures/mob/person_fallback.png");
    static final int WIDTH = 128, HEIGHT = 64;
    static final int SKIN_KEY = 0xffff00ff;
    private static final int[] OPPOSITE = {0, 1, 4, 3, 2, 5};

    private final ModelRenderer torso, rightSleeve, leftSleeve, rightCuff, leftCuff;
    private final ModelRenderer skirt, scarf;

    NpcClothing(ModelBiped model, boolean child) {
        int limb = child ? 3 : 4, height = child ? 8 : 12, body = child ? 7 : 8;
        float front = -limb / 2F;
        model.bipedLeftArm = joint(model, 32, 48, -1, child ? 0 : -2, front, limb, height, limb,
                child ? 4.5F : 5, child ? 8.5F : 2, 0);
        model.bipedLeftLeg = joint(model, 16, 48, front, 0, front, limb, height, limb,
                child ? 1.8F : 1.9F, child ? 16 : 12, 0);
        float right = child ? -2 : -3;
        float shoulder = child ? 0 : -2;
        torso = layer(model, model.bipedBody, 16, 32, -body / 2F, 0, -2, body, height, 4, .28F);
        rightSleeve = layer(model, model.bipedRightArm, 40, 32, right, shoulder, front, limb, height, limb, .22F);
        leftSleeve = layer(model, model.bipedLeftArm, 48, 48, -1, shoulder, front, limb, height, limb, .22F);
        rightCuff = layer(model, model.bipedRightLeg, 0, 32, front, 0, front, limb, height, limb, .21F);
        leftCuff = layer(model, model.bipedLeftLeg, 0, 48, front, 0, front, limb, height, limb, .21F);
        skirt = layer(model, model.bipedBody, 64, 32, -body / 2F, child ? 5 : 8, -2, body, child ? 3 : 5, 4, .42F);
        scarf = layer(model, model.bipedBody, 90, 32, -3, -.30F, -2.5F, 6, 2, 5, .19F);
        civilianLayers(false, false);
    }

    private static ModelRenderer joint(ModelBiped model, int u, int v, float x, float y, float z,
                                       int width, int height, int depth, float px, float py, float pz) {
        ModelRenderer part = new ModelRenderer(model, u, v);
        part.addBox(x, y, z, width, height, depth);
        part.setRotationPoint(px, py, pz);
        return part;
    }

    private static ModelRenderer layer(ModelBiped model, ModelRenderer parent, int u, int v,
                                       float x, float y, float z, int width, int height, int depth, float scale) {
        ModelRenderer part = new ModelRenderer(model, u, v);
        part.addBox(x, y, z, width, height, depth, scale);
        parent.addChild(part);
        return part;
    }

    void armor(boolean chest, boolean legs, boolean boots) {
        torso.showModel = rightSleeve.showModel = leftSleeve.showModel = !chest;
        rightCuff.showModel = leftCuff.showModel = !legs && !boots;
    }

    void civilianLayers(boolean dress, boolean climate) {
        skirt.showModel = dress;
        scarf.showModel = climate;
    }

    static void civilianTexture(BufferedImage image, boolean child, int accent, boolean cold) {
        int skirtWidth = child ? 7 : 8;
        int cloth = image.getRGB(23, child ? 25 : 29);
        clothPatch(image, 64, skirtWidth, child ? 3 : 5, 4, cloth, NpcPortrait.tone(cloth, -20));
        int wrap = tint(image.getRGB(21, 21), accent, cold ? 9 : 12);
        clothPatch(image, 90, 6, 2, 5, wrap, NpcPortrait.tone(wrap, -19));
    }

    private static void clothPatch(BufferedImage image, int u, int width, int height, int depth, int cloth, int trim) {
        for (int y = 0; y < depth; y++) for (int x = 0; x < 2 * width; x++) {
            image.setRGB(u + depth + x, 32 + y, NpcPortrait.tone(cloth, x < width ? 8 : -10));
        }
        for (int y = 0; y < height; y++) for (int x = 0; x < 2 * (width + depth); x++) {
            int shade = x % 5 == 1 ? 9 : x % 5 == 0 ? -8 : 0;
            image.setRGB(u + x, 32 + depth + y, y == height - 1 ? trim : NpcPortrait.tone(cloth, shade));
        }
    }

    static void expandLegacyLimbs(BufferedImage sprite, boolean child) {
        int size = child ? 3 : 4, height = child ? 8 : 12;
        mirrorIfMissing(sprite, 40, 32, size, height);
        mirrorIfMissing(sprite, 0, 16, size, height);
    }

    private static void mirrorIfMissing(BufferedImage image, int sourceU, int targetU, int size, int height) {
        // A populated top face identifies a supplied independent limb. The old custom sheets have empty lower halves.
        if (image.getRGB(targetU + size, 48) >>> 24 != 0) return;
        int[][] source = faces(sourceU, 16, size, height), target = faces(targetU, 48, size, height);
        for (int side = 0; side < source.length; side++) {
            int[] from = source[OPPOSITE[side]], to = target[side];
            for (int y = 0; y < to[3]; y++) for (int x = 0; x < to[2]; x++) {
                image.setRGB(to[0] + x, to[1] + y, image.getRGB(from[0] + to[2] - 1 - x, from[1] + y));
            }
        }
    }

    private static int[][] faces(int u, int v, int size, int height) {
        return new int[][]{{u + size, v, size, size}, {u + size * 2, v, size, size},
                {u, v + size, size, height}, {u + size, v + size, size, height},
                {u + size * 2, v + size, size, height}, {u + size * 3, v + size, size, height}};
    }

    static int tint(int color, int fabric, int amount) {
        int result = color & 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (color >> shift & 255) * (16 - amount) + (fabric >> shift & 255) * amount;
            result |= channel / 16 << shift;
        }
        return result;
    }
}
