package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import java.awt.image.BufferedImage;

/** The first 64 columns use the expanded skin layout. Extra model pieces occupy the right half. */
final class NpcClothing {
    static final int WIDTH = 256, HEIGHT = 64;

    private final ModelRenderer torso, rightSleeve, leftSleeve, rightCuff, leftCuff;
    private final ModelRenderer skirt, longHem, scarf, hood, hoodDown, cap, helmet, pack, parka, bootRight, bootLeft;
    private final ModelRenderer muzzle, earRight, earLeft, foldedRight, foldedLeft, tusks;
    private final ModelRenderer shortHem, brim, bun;

    NpcClothing(ModelBiped model, boolean child) {
        this(model, child, false);
    }

    NpcClothing(ModelBiped model, boolean child, boolean slim) {
        int limb = child ? 3 : 4, height = child ? 8 : 12, body = child ? 7 : 8;
        int arm = slim ? 3 : limb;
        float front = -limb / 2F;
        if (slim) model.bipedRightArm = joint(model, 40, 16, -2, -2, front, arm, height, limb, -5, 2, 0);
        model.bipedLeftArm = joint(model, 32, 48, -1, child ? 0 : -2, front, arm, height, limb,
                child ? 4.5F : 5, child ? 8.5F : 2, 0);
        model.bipedLeftLeg = joint(model, 16, 48, front, 0, front, limb, height, limb,
                child ? 1.8F : 1.9F, child ? 16 : 12, 0);
        float right = child || slim ? -2 : -3;
        float shoulder = child ? 0 : -2;
        torso = layer(model, model.bipedBody, 16, 32, -body / 2F, 0, -2, body, height, 4, .28F);
        rightSleeve = layer(model, model.bipedRightArm, 40, 32, right, shoulder, front, arm, height, limb, .22F);
        leftSleeve = layer(model, model.bipedLeftArm, 48, 48, -1, shoulder, front, arm, height, limb, .22F);
        rightCuff = layer(model, model.bipedRightLeg, 0, 32, front, 0, front, limb, height, limb, .21F);
        leftCuff = layer(model, model.bipedLeftLeg, 0, 48, front, 0, front, limb, height, limb, .21F);
        skirt = layer(model, model.bipedBody, 64, 32, -body / 2F, child ? 5 : 8, -2, body, child ? 5 : 8, 4, .42F);
        scarf = layer(model, model.bipedBody, 90, 32, -3, -.30F, -2.5F, 6, 2, 5, .19F);
        longHem = layer(model, model.bipedBody, 128, 0, -body / 2F, child ? 6 : 9, -2, body, child ? 5 : 11, 5, .58F);
        shortHem = layer(model, model.bipedBody, 64, 32, -body / 2F, child ? 5 : 8, -2, body, child ? 5 : 8, 4, .68F);
        cap = layer(model, model.bipedHead, 156, 0, -4, -8.5F, -4.5F, 8, 3, 9, .24F);
        helmet = layer(model, model.bipedHead, 192, 0, -4.5F, -8.55F, -4.5F, 9, 5, 9, .12F);
        hood = layer(model, model.bipedHead, 156, 16, -4, -8.45F, -4, 8, 8, 8, .40F);
        hoodDown = layer(model, model.bipedBody, 192, 16, -3, 0, 2, 6, 4, 2, .22F);
        brim = layer(model, model.bipedHead, 212, 48, -5, -6.5F, -5, 10, 1, 10, .04F);
        bun = layer(model, model.bipedHead, 204, 36, -1.5F, -6.75F, 3.8F, 3, 3, 2, 0);
        pack = layer(model, model.bipedBody, 212, 16, -2.5F, child ? 2 : 3, 2.1F, 5, child ? 5 : 7, 3, .22F);
        parka = layer(model, model.bipedBody, 128, 16, -body / 2F, child ? 4 : 7, -2, body, child ? 5 : 7, 5, .53F);
        bootRight = layer(model, model.bipedRightLeg, 128, 32, front, height - 4, front, limb, 4, limb, .32F);
        bootLeft = layer(model, model.bipedLeftLeg, 128, 32, front, height - 4, front, limb, 4, limb, .32F);
        muzzle = layer(model, model.bipedHead, 156, 35, -2.5F, -3.65F, -6F, 5, 3, 2, 0);
        earRight = layer(model, model.bipedHead, 172, 35, -6.4F, -7.75F, -1.75F, 3, 4, 2, 0);
        earLeft = layer(model, model.bipedHead, 184, 35, 3.4F, -7.75F, -1.75F, 3, 4, 2, 0);
        foldedRight = layer(model, model.bipedHead, 172, 35, -6.4F, -6.5F, -1.75F, 3, 4, 2, 0);
        foldedLeft = layer(model, model.bipedHead, 184, 35, 3.4F, -6.5F, -1.75F, 3, 4, 2, 0);
        tusks = layer(model, model.bipedHead, 197, 35, -3.3F, -3.3F, -5.4F, 1, 2, 1, 0);
        ModelRenderer otherTusk = joint(model, 197, 35, 2.3F, -3.3F, -5.4F, 1, 2, 1, 0, 0, 0);
        tusks.addChild(otherTusk);
    }

    static void slimArms(BufferedImage sprite) {
        narrowArm(sprite, 40, 16);
        narrowArm(sprite, 40, 32);
        narrowArm(sprite, 32, 48);
        narrowArm(sprite, 48, 48);
    }

    private static void narrowArm(BufferedImage sprite, int u, int v) {
        int[] pixels = sprite.getRGB(u, v, 16, 16, null, 0, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int from = x < 7 ? x : x + 1;
                int end = y < 4 ? 10 : 14;
                sprite.setRGB(u + x, v + y, x < end ? pixels[y * 16 + from] : 0);
            }
        }
    }

    void outfit(Wardrobe.Look look, boolean sitting, boolean chest, boolean legs, boolean boots,
                boolean realHelmet, boolean pig, int anatomy, int portraitFlair) {
        armor(chest, legs, boots);
        int hem = sitting || legs ? 0 : look.hem;
        skirt.showModel = hem == 1;
        longHem.showModel = hem == 2;
        shortHem.showModel = hem == 3;
        scarf.showModel = look.scarf && !chest;
        hoodDown.showModel = look.hoodDown && !chest;
        parka.showModel = look.parka && !chest && !sitting;
        pack.showModel = look.pack && !chest && !sitting;
        bootRight.showModel = bootLeft.showModel = look.boot && !boots && !legs;
        cap.showModel = (look.head == 1 || look.head == 4) && !realHelmet;
        helmet.showModel = look.head == 2 && !realHelmet;
        hood.showModel = look.head == 3 && !realHelmet;
        brim.showModel = look.head == 4 && !realHelmet;
        bun.showModel = (portraitFlair & 15) == NpcPortrait.BUN && look.head == 0 && !realHelmet;
        muzzle.showModel = pig;
        earRight.showModel = earLeft.showModel = pig && (anatomy & 1) == 0;
        foldedRight.showModel = foldedLeft.showModel = pig && (anatomy & 1) != 0;
        tusks.showModel = pig && (anatomy & 2) != 0;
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

    static int tint(int color, int fabric, int amount) {
        int result = color & 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (color >> shift & 255) * (16 - amount) + (fabric >> shift & 255) * amount;
            result |= channel / 16 << shift;
        }
        return result;
    }
}
