package hmggvcmob.military.client;

import hmggvcmob.military.NpcAppearance;
import java.awt.image.BufferedImage;

/** Selects independent, server-synchronized portrait details from a pair of pixel-art masks. */
final class NpcPortrait {
    private static final int[] SKIN = {0xeac09e, 0xd7a27d, 0xc08966, 0xab7557, 0x8e5b47, 0x704738, 0xe3ae99, 0xb97e69};
    private static final int[] HAIR = {0x352527, 0x29262b, 0x563c31, 0x835836, 0xa36b46, 0x59403c, 0x9b8676, 0x68554b};
    private static final int[] EYES = {0x332928, 0x554032, 0x594e36, 0x414e35, 0x36474d, 0x41596a, 0x42362d, 0x50615d};
    private static final int HEAD_WIDTH = 96, HAIR_ON_TORSO_WIDTH = 24, TORSO_HEIGHT = 12;
    private static final int[] CURLS = {6, 5, 4, 3, 4, 3, 5, 6};
    private static final int[] SWEEP = {5, 4, 4, 3, 2, 3, 4, 5};
    private static final int[] RECEDING = {3, 2, 1, 0, 0, 1, 2, 3};
    private static final int[] CENTER = {7, 4, 3, 1, 2, 3, 4, 7};
    private static final int[] GATHERED = {6, 5, 4, 4, 4, 4, 5, 6};
    private static final int[] UNDERCUT = {2, 4, 4, 3, 2, 2, 2, 1};
    private static final int[] SHORT_CURLS = {4, 3, 3, 2, 2, 3, 3, 4};
    // Keep the original identity bits and resolve retired adult cuts to approved profiles.
    private static final int[] ADULT_FEMALE = {0, 0, 2, 3, 4, 2, 3, 4};
    static final String ASSET = "portraits";
    static final int BUN = 8, PONYTAIL = 9, PLAIT = 10, CENTER_PART = 11, TWIN_TAILS = 12,
            SHOULDER_WAVES = 13, SHAVED_SIDES = 14, CROPPED_CURLS = 15;

    final int skin;
    private final int hair, accent;
    private final int eye, eyeWhite, eyeContrast, beard;
    private final int faceRow, hairRow, variation;
    private final boolean female, child;
    private final boolean civilianHair;
    private final PopulationLook person;

    NpcPortrait(int category, int face, int details, boolean service, int flair) {
        this(category, face, details, service, flair, null);
    }

    NpcPortrait(int category, int face, int details, boolean service, int flair, PopulationLook population) {
        person = population;
        variation = population == null ? flair & 15 : 0;
        female = (category & 1) != 0;
        child = category >= 2;
        skin = person != null ? person.complexion : SKIN[details >>> 3 & 7];
        int hairShade = details >>> 6 & 7;
        int natural = HAIR[child && hairShade == 6 ? 4 : hairShade];
        int dye = flair >>> 4;
        hair = person != null ? person.hair : dye == 0 ? natural : NpcClothing.tint(natural, dye == 1 ? 0x905772 : 0x526f8c, 9);
        eye = person != null ? person.eyes : EYES[details >>> 9 & 7];
        eyeWhite = NpcClothing.tint(skin, 0xdacdc1, brightness(skin) < 125 ? 10 : 8);
        eyeContrast = Math.max(0, brightness(eye) - brightness(skin) + 30);
        beard = person != null ? 0 : category == 0 ? details >>> 12 & 3 : 0;
        int outfit = details >>> 14 & 3;
        accent = 0xff000000 | new int[]{0xb18b69, 0x798d86, 0xa87369, 0x84829a}[outfit];
        faceRow = (category * 8 + (category == 1 ? ADULT_FEMALE[face] : face)) * 16;
        int cut = haircut(category, details, service);
        hairRow = (category * 8 + cut) * 16;
        civilianHair = person == null && category == 1 && !service;
    }

    static int flair(int category, boolean service, int context) {
        if (category >= 2 || service) return 0;
        int variation = NpcAppearance.draw(context, 71, 8);
        if (category == 1 && variation >= 5) variation = 5 + NpcAppearance.draw(context, 72, 9);
        if (category == 0 && variation == 6) variation = new int[]{6, SHAVED_SIDES, CROPPED_CURLS}
                [NpcAppearance.draw(context, 72, 3)];
        int dyed = NpcAppearance.draw(context, 78, 96);
        return variation | (dyed < 2 ? (dyed + 1) << 4 : 0);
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

    void paint(BufferedImage sprite, BufferedImage atlas, boolean headwear, boolean loweredHood) {
        int maleEyes = adultMaleEyeRow(atlas);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 64; x++) {
            if ((sprite.getRGB(x, y) >>> 24) != 0) continue;
            int pixel = x < 32 ? atlas.getRGB(x, faceRow + y) : 0;
            boolean front = y >= 8 && x >= 8 && x < 16;
            if (front && maleEyes != 0) {
                // Keep at least one skin row between the eyes and any mouth or beard marks.
                sprite.setRGB(x, y, maleFace(atlas, x, y, maleEyes));
                continue;
            }
            if (maleEyes != 0 && x > 40 && x < 47 && y >= maleEyes - 1) continue;
            if (x < 32 || !headwear) {
                int strand = adultHair(atlas, x, y);
                if (strand >>> 24 != 0) pixel = strand;
            }
            if (pixel >>> 24 != 0) sprite.setRGB(x, y, shade(pixel));
        }
        if (child) {
            NpcHair.texture(sprite, 0xff000000 | hair, accent);
            if (female && loweredHood && !headwear) {
                int cut = hairRow / 16 & 7;
                if (cut == 4 || cut == 3 || cut == 6) {
                    int first = cut == 6 ? 27 : 25;
                    int end = cut == 6 ? 29 : 31;
                    for (int x = first; x < end; x++) sprite.setRGB(x, 15, tone(hair, x % 3 == 0 ? 5 : -6));
                }
            }
        }
        if (civilianHair && !headwear && variation < 6 && atlas.getWidth() > HEAD_WIDTH) {
            paintHairOnTorso(sprite, atlas, loweredHood);
        }
        if (civilianHair && !headwear && variation >= BUN) tiedHair(sprite, loweredHood);
        if (variation == 5 && !headwear) {
            // One quiet feature on an otherwise unchanged portrait.
            for (int x : new int[]{9, 14}) sprite.setRGB(x, 13, tone(skin, -19));
        }
    }

    private int adultHair(BufferedImage atlas, int x, int y) {
        if (person != null) return 0;
        if (variation < 6) {
            // A raised men's front edge at the corners read as horns in the front view.
            // Keep the full cap on the base UV, with raised strands confined to the interior.
            if (!female && !child && x >= 32 && (y < 8 || x == 40 || x == 47)) return 0;
            return atlas.getRGB(x + 32, hairRow + y);
        }
        if (!female && variation == 7) return 0; // Bald, with the underlying face and ears intact.
        boolean overlay = x >= 32;
        x &= 31;
        boolean top = y < 8 && x >= 8 && x < 16;
        if (y < 8 && !top) return 0;
        int face = x / 8, offset = x & 7, row = y - 8;
        boolean curled = variation == 6 && female || variation == CROPPED_CURLS || variation == SHOULDER_WAVES;
        int[] fringe = !female ? variation == SHAVED_SIDES ? UNDERCUT : curled ? SHORT_CURLS : RECEDING
                : variation == CENTER_PART ? CENTER : variation == TWIN_TAILS ? GATHERED : curled ? CURLS : SWEEP;
        int end;
        if (face == 1) end = fringe[offset];
        else if (face == 3) end = female ? (variation == BUN ? 6 : 8) : curled ? 5 : 3;
        else if (female) {
            int temple = face == 0 ? 7 - offset : offset;
            end = temple < 2 ? 7 : temple < 5 ? (curled ? 6 : 5) : 8;
        } else end = variation == SHAVED_SIDES ? 2 : offset < 3 ? 3 : 5;
        if (!top && row >= end) return 0;
        boolean detail = curled ? (offset * 2 + y + offset / 2 + face) % 7 < 3 : (offset + y / 2) % 5 == 1;
        // Keep the raised fringe inside the front face. The sweep and temples meet on the base cube.
        if (overlay && curled && (top || offset == 0 || offset == 7 || row < 1 || row >= end - 2)) return 0;
        if (overlay && female && !curled && (face != 1 || row < 1 || offset == 0 || offset == 7)) return 0;
        if (overlay && (!detail || top && offset > 5 || !top && row >= end - 1)) return 0;
        return 0xfffd0180 + (detail ? (curled ? 9 : 13) : offset % 3 == 0 ? -7 : 2);
    }

    private int adultMaleEyeRow(BufferedImage atlas) {
        if (female || child) return 0;
        return marker(atlas.getRGB(10, faceRow + 11), 2) ? 11 : 12;
    }

    private int maleFace(BufferedImage atlas, int x, int y, int eyeRow) {
        int column = x - 8;
        boolean central = column == 3 || column == 4;
        boolean pupil = column == 2 || column == 5;
        boolean exposedEye = pupil || column == 1 || column == 6;
        int profile = faceRow >>> 4 & 7;
        if (y == eyeRow && pupil) return tone(eye, -eyeContrast);
        if (y == eyeRow && exposedEye) return tone(eyeWhite, 0);
        int strand = adultHair(atlas, x, y);
        if (strand >>> 24 != 0 && !(exposedEye && y >= eyeRow - 1) && y <= eyeRow + 1) return shade(strand);
        if (y == eyeRow - 1 && pupil) return tone(NpcClothing.tint(skin, hair, 10), profile < 4 ? -12 : -20);
        if (y == eyeRow + 1 && central) return tone(skin, column == 3 || profile < 4 ? 9 : 2);
        int whiskers = NpcClothing.tint(skin, hair, beard == 1 ? 4 : 9);
        if (y == 14 && beard == 2 && column >= 2 && column <= 5) return tone(whiskers, -5);
        if (y == 14 && beard == 3 && (column == 1 || column == 6)) return tone(whiskers, 0);
        if (y == 15 && beard != 0 && column > 0 && column < 7) return tone(whiskers, central ? -10 : -1);
        if (y == 14 && central) return tone(NpcClothing.tint(skin, 0x8e544d, 5), -11);
        return tone(skin, column == 0 || column == 7 ? -9 : y == 15 ? -4 : 0);
    }

    private void tiedHair(BufferedImage sprite, boolean loweredHood) {
        if (variation == BUN) {
            for (int y = 0; y < 6; y++) for (int x = 0; x < 10; x++) {
                sprite.setRGB(204 + x, 36 + y, tone(hair, (x + y) % 4 == 2 ? 13 : -3));
            }
            return;
        }
        if (variation == TWIN_TAILS) {
            for (int y = 0; y < 6; y++) for (int x = 0; x < 8; x++) {
                sprite.setRGB(232 + x, y, y == 3 ? accent : tone(hair, x % 2 == 0 ? 10 : -6));
            }
            return;
        }
        if (variation == CENTER_PART || variation == SHOULDER_WAVES) {
            int length = variation == CENTER_PART ? 5 : 8;
            for (int y = 0; y < length; y++) {
                int offset = y < 4 ? 0 : 1;
                for (int x = 33+offset; x <= 38-offset; x++) {
                    if (y == length-1 && (x & 1) == 0) continue;
                    int ink = tone(hair, (x + y / 2) % 3 == 0 ? 18 : -8);
                    sprite.setRGB(x, 20+y, ink);
                    sprite.setRGB(x, 36+y, ink);
                    if (loweredHood) hairOverHood(sprite, x, y, ink);
                }
                if (variation == SHOULDER_WAVES && y < 5) {
                    sprite.setRGB(20 + y / 3, 36+y, tone(hair, 8));
                    sprite.setRGB(27 - y / 3, 36+y, tone(hair, -8));
                }
            }
            return;
        }
        boolean plait = variation == PLAIT;
        int headX = plait ? 29 : 27;
        int bodyX = plait ? 33 : 35;
        for (int y = 13; y < 16; y++) {
            sprite.setRGB(headX, y, tone(hair, y == 14 ? 12 : 0));
            sprite.setRGB(headX + 1, y, tone(hair, 4));
        }
        int length = plait ? 9 : 6;
        for (int y = 0; y < length; y++) {
            int x = bodyX + (plait && y > 4 ? -1 : 0);
            int strand = tone(hair, plait && (y & 1) == 0 ? 11 : -3);
            sprite.setRGB(x, 20 + y, strand);
            if (y < length - 1) sprite.setRGB(x + 1, 20 + y, tone(hair, 4));
            sprite.setRGB(x, 36 + y, y == length - 3 ? accent : strand);
            if (loweredHood) {
                hairOverHood(sprite, x, y, strand);
                if (y < length - 1) hairOverHood(sprite, x + 1, y, tone(hair, 4));
            }
        }
    }

    private void paintHairOnTorso(BufferedImage sprite, BufferedImage atlas, boolean loweredHood) {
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
                int strand = outer >>> 24 != 0 ? outer : base;
                if (loweredHood && strand >>> 24 != 0) hairOverHood(sprite, 16 + x, y, shade(strand));
            }
        }
    }

    private static void hairOverHood(BufferedImage sprite, int torsoX, int y, int ink) {
        if (torsoX < 33 || torsoX > 38 || y >= 4) return;
        int x = torsoX - 33;
        sprite.setRGB(202 + x, 18 + y, ink);
        if (y == 0) {
            sprite.setRGB(199 - x, 16, ink);
            sprite.setRGB(199 - x, 17, ink);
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

    private static boolean marker(int pixel, int channel) {
        return pixel >>> 8 == (0xfffd00 | channel);
    }

    private static int brightness(int rgb) {
        return ((rgb >>> 16 & 255) * 54 + (rgb >>> 8 & 255) * 183 + (rgb & 255) * 19) >> 8;
    }

    static int tone(int rgb, int delta) {
        int result = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            result |= Math.max(0, Math.min(255, (rgb >> shift & 255) + delta)) << shift;
        }
        return result;
    }
}
