package hmggvcmob.military.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

import java.awt.image.BufferedImage;

/** Strands and gathered hair move with the animated head. Headgear uses the regular head shell. */
final class NpcHair {
    private static final int V = 16;
    private final ModelRenderer lock, bun, pony, sweep;
    private final ModelRenderer waves, shoulder, frontLock, secondLock, plait, ponyLength, hoodWaves, hoodShoulder, hoodPony;

    NpcHair(ModelBiped model) {
        this(model, false);
    }

    NpcHair(ModelBiped model, boolean child) {
        lock = add(model, 64, -4.25F, -2.6F, -2.9F, 2, 4, 2);
        bun = add(model, 84, -1.9F, -6F, 3.6F, 4, 3, 3);
        pony = add(model, 98, -.9F, -3.8F, 3.75F, 2, 7, 2);
        sweep = add(model, 106, -3.5F, -8.36F, -3.5F, 5, 2, 4);
        waves = drape(model, 64, -3.5F, -.5F, 1.55F, 7, child ? 7 : 10, 2);
        frontLock = drape(model, 82, 2.1F, -.4F, -3.3F, 2, child ? 5 : 8, 1);
        secondLock = drape(model, 88, -3.8F, -.4F, -3.3F, 2, child ? 4 : 6, 1);
        shoulder = drape(model, 94, -3, -.55F, 1.6F, 6, child ? 4 : 6, 2);
        plait = drape(model, 110, 2.95F, -.4F, -3.65F, 1, child ? 5 : 9, 1);
        ponyLength = drape(model, 114, -.9F, -.6F, 2.85F, 2, child ? 5 : 8, 1);
        hoodWaves = overHood(model, 64, -3.5F, 7, 7, 2);
        hoodShoulder = overHood(model, 94, -3F, 6, 5, 2);
        hoodPony = overHood(model, 114, -.9F, 2, 6, 1);
    }

    private static ModelRenderer add(ModelBiped model, int u, float x, float y, float z, int width, int height, int depth) {
        ModelRenderer part = new ModelRenderer(model, u, V);
        part.addBox(x, y, z, width, height, depth);
        model.bipedHead.addChild(part);
        return part;
    }

    private static ModelRenderer drape(ModelBiped model, int u, float x, float y, float z, int width, int height, int depth) {
        ModelRenderer part = new ModelRenderer(model, u, 44);
        part.addBox(x, y, z, width, height, depth);
        model.bipedBody.addChild(part);
        return part;
    }

    private static ModelRenderer overHood(ModelBiped model, int u, float x, int width, int height, int depth) {
        ModelRenderer part = drape(model, u, x, 0, 0, width, height, depth);
        part.setRotationPoint(0, -.55F, 5.35F - depth);
        part.rotateAngleX = -.22F;
        return part;
    }

    void style(int cut, boolean female, boolean child, boolean covered, boolean service, boolean bodyHair, boolean loweredHood) {
        // Adult female cuts use the skin layers. Service cuts use their compact versions.
        if (female && !child) cut = -1;
        lock.showModel = !covered && female && (cut == 0 || cut == 3 || cut == 4);
        bun.showModel = !covered && female && (cut == 5 || child && cut == 7);
        pony.showModel = !covered && !service && female && cut == 6;
        sweep.showModel = !covered && !service && !female && (cut == 2 || cut == 3 || cut == 4);
        boolean drape = !covered && !service && female && bodyHair;
        waves.showModel = drape && cut == 4 && !loweredHood;
        shoulder.showModel = drape && cut == 3 && !loweredHood;
        frontLock.showModel = drape && cut == 4;
        secondLock.showModel = drape && (cut == 3 || cut == 4);
        plait.showModel = drape && cut == 7;
        ponyLength.showModel = drape && cut == 6 && !loweredHood;
        hoodWaves.showModel = drape && cut == 4 && loweredHood;
        hoodShoulder.showModel = drape && cut == 3 && loweredHood;
        hoodPony.showModel = drape && cut == 6 && loweredHood;
    }

    static void texture(BufferedImage sprite, int hair, int tie) {
        strands(sprite, 64, 2, 4, 2, hair, 0);
        strands(sprite, 84, 4, 3, 3, hair, 0);
        strands(sprite, 98, 2, 7, 2, hair, tie);
        strands(sprite, 106, 5, 2, 4, hair, 0);
        flow(sprite, 64, 7, 10, 2, hair, 0);
        flow(sprite, 82, 2, 8, 1, hair, 0);
        flow(sprite, 88, 2, 6, 1, hair, 0);
        flow(sprite, 94, 6, 6, 2, hair, 0);
        flow(sprite, 110, 1, 9, 1, hair, tie);
        flow(sprite, 114, 2, 8, 1, hair, 0);
    }

    private static void flow(BufferedImage sprite, int u, int width, int height, int depth, int hair, int tie) {
        int v = 44, stride = width + depth;
        for (int y = 0; y < depth; y++) for (int x = 0; x < width * 2; x++) {
            sprite.setRGB(u + depth + x, v + y, NpcPortrait.tone(hair, x < width ? 8 : -7));
        }
        for (int y = 0; y < height; y++) for (int x = 0; x < stride * 2; x++) {
            int face = x % stride;
            int sweep = width > 2 ? (face + (y > 3 ? 1 : 0) + (y > 7 ? 1 : 0)) % 5 : (x + y / 3) % 5;
            int shade = sweep == 1 ? 19 : sweep == 0 ? -12 : sweep == 2 ? 11 : 2;
            if (y == height - 1) shade -= 8;
            if (tie != 0) shade = (x + y) % 2 == 0 ? 15 : -5;
            sprite.setRGB(u + x, v + depth + y, tie != 0 && y == height - 2 ? tie : NpcPortrait.tone(hair, shade));
        }
    }

    private static void strands(BufferedImage sprite, int u, int width, int height, int depth, int base, int tie) {
        for (int y = 0; y < depth; y++) for (int x = 0; x < width; x++) {
            sprite.setRGB(u + depth + x, V + y, NpcPortrait.tone(base, 19 - x * 4));
            sprite.setRGB(u + depth + width + x, V + y, NpcPortrait.tone(base, -9));
        }
        for (int y = 0; y < height; y++) for (int x = 0; x < 2 * (width + depth); x++) {
            int shade = (x + y / 3) % 3 == 1 ? 18 : x % 3 == 0 ? -9 : 5;
            if (y == height - 1) shade -= 9;
            int pixel = tie != 0 && y == 0 ? tie : NpcPortrait.tone(base, shade);
            sprite.setRGB(u + x, V + depth + y, pixel);
        }
    }
}
