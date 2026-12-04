package hmggvcmob.military.client;

import java.awt.image.BufferedImage;

/** Selects independent, server-synchronized portrait details from a pair of pixel-art masks. */
final class NpcPortrait {
    private static final int[] SKIN = {0xeac09e, 0xd7a27d, 0xc08966, 0xab7557, 0x8e5b47, 0x704738, 0xe3ae99, 0xb97e69};
    private static final int[] HAIR = {0x352527, 0x29262b, 0x563c31, 0x835836, 0xa36b46, 0x59403c, 0x9b8676, 0x68554b};
    private static final int[] EYES = {0x332928, 0x554032, 0x594e36, 0x414e35, 0x36474d, 0x41596a, 0x42362d, 0x50615d};
    private static final int HEAD_WIDTH = 96, HAIR_ON_TORSO_WIDTH = 24, TORSO_HEIGHT = 12;
    // Keep the original identity bits and resolve retired adult cuts to approved profiles.
    private static final int[] ADULT_FEMALE = {0, 0, 2, 3, 4, 2, 3, 4};
    static final String ASSET = "portraits";

    final int skin, hair, accent, outfit;
    private final int eye, beard;
    private final int faceRow, hairRow;
    private final boolean female;
    private final boolean civilianHair;

    NpcPortrait(int category, int face, int details, boolean service) {
        female = (category & 1) != 0;
        skin = SKIN[details >>> 3 & 7];
        int hairShade = details >>> 6 & 7;
        hair = HAIR[category >= 2 && hairShade == 6 ? 4 : hairShade];
        eye = EYES[details >>> 9 & 7];
        beard = category == 0 ? details >>> 12 & 3 : 0;
        outfit = details >>> 14 & 3;
        accent = 0xff000000 | new int[]{0xb18b69, 0x798d86, 0xa87369, 0x84829a}[outfit];
        faceRow = (category * 8 + (category == 1 ? ADULT_FEMALE[face] : face)) * 16;
        int cut = haircut(category, details, service);
        hairRow = (category * 8 + cut) * 16;
        civilianHair = category == 1 && !service;
    }

    static int haircut(int category, int details, boolean service) {
        int style = details & 7;
        if (category != 1) return style;
        int approved = ADULT_FEMALE[style];
        if (service && approved == 3) return 0;
        if (service && approved == 4) return 2;
        return approved;
    }

    static boolean valid(BufferedImage atlas) {
        return atlas != null && atlas.getHeight() == 512
                && (atlas.getWidth() == HEAD_WIDTH || atlas.getWidth() == HEAD_WIDTH + 2 * HAIR_ON_TORSO_WIDTH);
    }

    void paint(BufferedImage sprite, BufferedImage atlas, boolean headwear) {
        for (int y = 0; y < 16; y++) for (int x = 0; x < 64; x++) {
            if ((sprite.getRGB(x, y) >>> 24) != 0) continue;
            int pixel = x < 32 ? atlas.getRGB(x, faceRow + y) : 0;
            if (x < 32 || !headwear) {
                int strand = atlas.getRGB(x + 32, hairRow + y);
                if (strand >>> 24 != 0) pixel = strand;
            }
            if (pixel >>> 24 != 0) sprite.setRGB(x, y, shade(pixel));
        }
        NpcHair.texture(sprite, 0xff000000 | hair, accent);
        if (civilianHair && atlas.getWidth() > HEAD_WIDTH) paintHairOnTorso(sprite, atlas);
    }

    private void paintHairOnTorso(BufferedImage sprite, BufferedImage atlas) {
        // Like a layered skin, the shirt carries the lengths and the jacket layer adds a few raised locks.
        for (int y = 0; y < TORSO_HEIGHT; y++) {
            for (int x = 0; x < HAIR_ON_TORSO_WIDTH; x++) {
                int base = atlas.getRGB(HEAD_WIDTH + x, hairRow + y);
                int outer = atlas.getRGB(HEAD_WIDTH + HAIR_ON_TORSO_WIDTH + x, hairRow + y);
                if (base >>> 24 != 0) {
                    sprite.setRGB(16 + x, 20 + y, shade(base));
                    sprite.setRGB(16 + x, 36 + y, 0);
                }
                if (outer >>> 24 != 0) sprite.setRGB(16 + x, 36 + y, shade(outer));
            }
        }
    }

    private int shade(int pixel) {
        if ((pixel >> 16 & 255) != 253) return pixel;
        int base;
        int delta = (pixel & 255) - 128;
        switch (pixel >> 8 & 255) {
            case 1: base = hair; break;
            case 2: base = eye; break;
            case 3: base = female ? NpcClothing.tint(skin, 0x9a645c, 4) : NpcClothing.tint(skin, 0x7a4944, 6); break;
            case 4: base = NpcClothing.tint(skin, 0xa96150, female ? 3 : 4); break;
            case 5: base = NpcClothing.tint(hair, skin, female ? 8 : 4); break;
            case 6: base = beard >= 2 ? NpcClothing.tint(hair, skin, 4) : skin; break;
            case 7: base = beard == 3 ? NpcClothing.tint(hair, skin, 5)
                    : beard == 1 ? NpcClothing.tint(skin, hair, 3) : skin; break;
            case 8: return accent;
            case 9: base = NpcClothing.tint(eye, 0xe4d9cc, 6); break;
            case 10: base = NpcClothing.tint(skin, 0xf5eadf, 10); break;
            case 11: base = NpcClothing.tint(0x27242a, skin, 2); break;
            default: base = skin;
        }
        return tone(base, delta);
    }

    static int tone(int rgb, int delta) {
        int result = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            result |= Math.max(0, Math.min(255, (rgb >> shift & 255) + delta)) << shift;
        }
        return result;
    }
}
