package hmggvcmob.military.client;

import java.awt.image.BufferedImage;

/** Living Nether pigmen use the biped's animated head joint and their own facial atlas. */
final class CinderPortrait {
    private static final int[] HIDE = {0xb97a70, 0xa46660, 0xc48c79, 0x93615e, 0x875457, 0xcd9b86, 0xb27069, 0x9c695f};

    static int hide(int details) { return HIDE[details >>> 3 & 7]; }

    static void paint(BufferedImage image, boolean female, int face, int details) {
        int hide = hide(details);
        int coarse = NpcPortrait.tone(hide, -33);
        int muzzle = NpcClothing.tint(hide, 0xe2a6a0, 7);
        int bristles = NpcClothing.tint(hide, 0x412c30, 11);
        box(image, 0, 0, 8, 8, 8, hide);
        box(image, 156, 35, 5, 3, 2, muzzle);
        box(image, 172, 35, 3, 4, 2, hide);
        box(image, 184, 35, 3, 4, 2, hide);
        box(image, 197, 35, 1, 2, 1, 0xf1d2a2);
        for (int x : new int[]{159, 161}) {
            image.setRGB(x, 38, NpcPortrait.tone(hide, -42));
        }
        for (int y = 38; y <= 40; y++) {
            image.setRGB(176, y, NpcPortrait.tone(hide, -24));
            image.setRGB(187, y, NpcPortrait.tone(hide, -24));
        }
        int y = 10 + (face & 1);
        int iris = (details & 0x400) == 0 ? 0x483028 : 0x69532f;
        for (int x : new int[]{9, 13}) {
            image.setRGB(x, y, coarse);
            image.setRGB(x + 1, y, NpcPortrait.tone(hide, -27));
            image.setRGB(x, y + 1, NpcPortrait.tone(iris, 0));
            image.setRGB(x + 1, y + 1, NpcPortrait.tone(female ? 0xe5bcb0 : hide, -5));
        }
        image.setRGB(11, 15, coarse);
        image.setRGB(12, 15, coarse);
        int mane = female ? face % 3 : (face + 1) % 4;
        for (int x = 0; x < 8; x++) {
            for (int j = 0; j < 8; j++) {
                if (mane == 1 && x >= 2 && x <= 4 || mane >= 2 && (x + j / 2) % 7 >= 4) {
                    image.setRGB(8 + x, j, NpcPortrait.tone(bristles, (x + j) % 3 * 5));
                    if (j < 2) image.setRGB(24 + x, 8 + j, NpcPortrait.tone(bristles, j * 7));
                }
            }
        }
        if (female && (face & 2) != 0) {
            image.setRGB(188, 40, 0xffe6b85d);
            image.setRGB(188, 41, 0xffbc8c42);
        } else if ((face & 2) != 0) {
            image.setRGB(9, 14, NpcPortrait.tone(hide, -23));
            image.setRGB(10, 14, NpcPortrait.tone(hide, -19));
        }
    }

    private static void box(BufferedImage image, int u, int v, int w, int h, int d, int color) {
        for (int y = 0; y < d; y++) for (int x = d; x < d + 2 * w; x++) {
            image.setRGB(u + x, v + y, NpcPortrait.tone(color, x < d + w ? 11 : -13));
        }
        for (int y = 0; y < h; y++) for (int x = 0; x < 2 * (w + d); x++) {
            int shade = x < d || (x >= d + w && x < 2 * d + w) ? -8 : 0;
            image.setRGB(u + x, v + d + y, NpcPortrait.tone(color, shade + (y == h - 1 ? -7 : 0)));
        }
    }
}
