package hmggvcmob.military.client;

import hmggvcmob.military.NpcAppearance;
import hmggvcmob.military.FieldAppearance;
import java.awt.image.BufferedImage;

/** Resolves the saved UUID sample without looking up the current faction, dimension or weather. */
final class PopulationLook {
    static final String[] STYLES = {"crop","side_part","fringe","waves","coils","shaved","receding",
            "bob","layers","plait","twin_braids","high_bun","topknot","ponytail","fade","swept","mane","ridge","bristles"};
    static final String[] BEARDS = {"clear","stubble","moustache","chin","full"};
    static final String[] TEXTURES = {"straight","wavy","curly","tight"};
    static final String[] HATS = {"bare","flat_cap","bowler","dock_brim","usher","earflaps","mill_cap","fleece",
            "cone","rice_wrap","steppe","imperial","alpine","beret","knit","ball_cap","hard_hat","contractor",
            "ghutra","turban","agal","bush","straw","furnace","forge_band","forge_hood","salakot","sun_hat",
            "ribbon","keffiyeh","valley_wrap","kufi","service","metal_crest"};
    // Cumulative weights. Stable birth-region numbers belong to NpcAppearance.portrait.
    // Complexion from pale to deep, texture from straight to coiled, eyes from dark to light.
    private static final int[][] ROUTES = {{},{3,6,10,5},{5,1,4},{1,10,6},{10,5,8},
        {2,4,1},{1,2,3,4,5,7,8,10,11},{11,8,10},{4,7,1},{9},{4,1,3,7},{7,3,5},{1,6,8}};
    private static final int[][] TONES = {
        {}, {16,35,52,67,80,90,97,100}, {38,69,83,90,94,97,99,100},
        {4,17,41,68,84,94,99,100}, {11,37,64,82,91,96,99,100},
        {33,61,78,88,93,97,99,100}, {13,28,45,62,77,88,96,100},
        {3,12,27,49,72,88,96,100}, {6,17,37,59,76,89,96,100},
        {12,25,38,50,62,75,88,100}, {3,12,31,55,74,87,96,100},
        {5,17,35,55,75,89,97,100}, {13,29,45,61,76,89,96,100}
    };
    private static final int[][] TEXTURE = {{},{32,64,86,100},{52,84,96,100},{75,91,97,100},
        {72,91,97,100},{49,84,96,100},{31,61,83,100},{21,59,89,100},{31,65,86,100},
        {21,46,79,100},{60,84,95,100},{20,58,88,100},{30,62,85,100}};
    private static final int[] DARK = {0,49,26,89,85,33,56,79,54,70,87,76,53};
    private static final int[] BROWN = {0,52,31,90,86,38,56,80,55,84,88,76,55};
    // The first three entries are favoured. Repeated entries weight common cuts.
    private static final int[][] MEN = {{},{1,15,3,0,6,4,14},{0,1,15,6,2,5,14},{0,2,14,1,13,11,5},
        {12,13,1,9,0,11,15},{1,3,15,0,6,2,5},{14,0,4,1,3,5,13},{3,0,15,4,6,1,5},
        {3,14,0,4,6,15,13},{16,17,18},{2,15,14,1,13,8,3},{0,3,15,4,1,6,14},{0,1,2,3,4,5,6}};
    private static final int[][] WOMEN = {{},{3,7,8,13,11,15,9},{11,7,10,13,1,9,8},{9,11,13,0,10,7,2},
        {11,9,10,12,8,13,7},{10,9,3,11,7,1,8},{4,13,7,14,8,3,11},{8,11,9,4,3,13,7},
        {13,8,3,10,7,4,11},{17,18,16},{7,2,8,13,3,1,11},{9,8,3,11,4,13,7},{7,8,9,10,11,13,4}};
    private static final int[][] MILLINERY = {{},{1,2,3,32},{5,6,7,1},{8,9,6},{10,11,32},{12,13,14,5},
        {15,16,14,17},{18,19,20},{21,22,6},{23,24,25,33},{26,15,27,28},{29,30,31,19},{1,14,15}};
    private static final int[] HIDE = {0xf1cba9,0xe4b290,0xd7a078,0xc78a61,0xaf7350,0x92593f,0x714537,0x52322a};
    private static final int[] PIGMENT = {0x211c20,0x352523,0x4b332a,0x694534,0x955735,0xb38850,0xd2b578,0x88817d};
    private static final int[] IRIS = {0x302322,0x503628,0x62422a,0x776240,0x485635,0x466269,0x425e7f,0x6f7878};
    private static final int[] METAL = {0xb87538,0xcbbaa2,0x6d6670,0xe7b041};
    private static final int[] FORGE = {0x723428,0x54515c,0x9a5739,0x403437};
    private static final int[] CLOTH = {0x494753,0x354259,0x654339,0x83745c,0x344943,0xb18953,0x963d32,0xd8c7aa};

    final int seed, region, tone, texture, dye, iris, beard, style, hat, complexion, hair, eyes, clan;
    final boolean pig;

    private int draw(int salt, int bound) {
        int value = seed + 0x9e3779b9 * salt;
        value = (value ^ value >>> 16) * 0x7feb352d;
        value = (value ^ value >>> 15) * 0x846ca68b;
        return Math.floorMod(value ^ value >>> 16, bound);
    }

    private int pick(int[] pool, int salt) {
        return pool[draw(salt, pool.length)];
    }

    private int weighted(int[] limits, int salt) {
        int value = draw(salt, 100);
        int i = 0;
        while (i < limits.length - 1 && value >= limits[i]) i++;
        return i;
    }

    PopulationLook(int details, int category, int role, String job, Wardrobe.Look look) {
        region = NpcAppearance.birthRegion(details);
        seed = details & 0x3fffff;
        pig = region == 9;
        clan = draw(45, 4);
        // Minority of households have a second connection: port routes, old relay provinces
        // and adjacent water councils. Each trait still has its own independent draw.
        int family = !pig && draw(52,100) < 18 ? pick(ROUTES[region],53) : region;
        tone = pig ? details >>> 3 & 7 : weighted(TONES[family], 1);
        texture = weighted(TEXTURE[family], 2);
        int percent = draw(3,100);
        dye = percent < DARK[family] ? draw(4,2) : percent < 92 ? 2 + draw(5,4) : category < 2 ? 6 + draw(6,2) : 3;
        iris = pig ? details >>> 10 & 1 : draw(7,100) < BROWN[family] ? draw(8,3) : 3 + draw(9,5);
        beard = category == 0 && draw(10,100) < (region == 7 || region == 11 ? 59 : 34) ? 1 + draw(11,4) : 0;
        int sun = (details & 1 << 22) != 0 ? -5 : 0;
        complexion = pig ? CinderPortrait.hide(details) : NpcPortrait.tone(HIDE[tone], sun + draw(12,9) - 4);
        hair = NpcPortrait.tone(PIGMENT[dye], draw(13,11) - 5);
        eyes = pig ? ((details & 0x400) == 0 ? 0x483028 : 0x69532f) : IRIS[iris];
        int[] preferred = (category & 1) != 0 ? WOMEN[region] : MEN[region];
        int choice = draw(14,100);
        int cut = choice < 51 ? preferred[draw(15,3)] : choice < 85 || pig ? pick(preferred,16) : draw(17,16);
        if (!pig && texture == 3 && draw(18,3) == 0) cut = 4;
        if (category >= 2 && (cut == 6 || cut == 5)) cut = 2;
        style = cut;
        hat = millinery(role,job,look);
    }

    private int millinery(int role, String job, Wardrobe.Look look) {
        // Issued pieces, masks and garment-specific wraps own this slot.
        if (look.head != 0 || !look.headStyle.isEmpty() || look.hoodDown || look.scarf
                || look.field != 0 && ((!pig && role != 1) || (FieldAppearance.extras(look.field) & (FieldAppearance.HEADSET | FieldAppearance.GOGGLES)) != 0
                || FieldAppearance.face(look.field) != FieldAppearance.Face.NONE)) return 0;
        if (pig) return draw(32,100) < 55 ? MILLINERY[region][clan] : 0;
        if (role >= 0) {
            if (role == 1 || role == 6) return 32;
            if (role == 10 && (region == 6 || region == 8)) return 16;
            return 0;
        }
        boolean field = "farmer".equals(job);
        boolean yard = "worker".equals(job) || "mechanic".equals(job) || "dockworker".equals(job);
        if (draw(33,100) >= (field ? 74 : yard ? 59 : 32)) return 0;
        if (yard && draw(34,3) == 0) return region == 6 || region == 8 ? 16 : 6;
        if (field && (region == 10 || region == 3 || region == 8)) return region == 10 ? 26 : region == 3 ? 8 : 22;
        int item = pick(MILLINERY[region],35);
        if (item == 11 && !"professional".equals(job)) return 10;
        if (item == 2 && yard) return 1;
        return item;
    }

    // Low eight bits retain the approved legacy hair flags. The model gets the same decision as the painter.
    static final int CLEAR = 1 << 24;
    static int styleIndex(int flags) { return (flags >>> 8 & 255) - 1; }
    static int headpiece(int flags) { return flags >>> 16 & 255; }

    int flags(Wardrobe.Look look) {
        boolean free = look.head == 0 && hat == 0 && !look.pack && !look.hoodDown && !look.scarf
                && (look.field == 0 || pig && FieldAppearance.extras(look.field) == 0
                && FieldAppearance.face(look.field) == FieldAppearance.Face.NONE) && !look.pieces.contains("daypack");
        return (style + 1) << 8 | hat << 16 | (free ? CLEAR : 0);
    }

    void paint(BufferedImage image, Wardrobe.Look look, int category) {
        if (pig) {
            int metal = METAL[clan];
            for (int x=0; x<8; x++) {
                if (style==18 || x%2==0) image.setRGB(8+x,8,NpcPortrait.tone(hair,6));
                if (x%4==clan) image.setRGB(8+x,9,NpcPortrait.tone(metal,7));
            }
            for (int i=0; i<=clan; i++) {
                image.setRGB(16+i, 11+i%2, NpcPortrait.tone(metal,0));
                image.setRGB(14+i, 9, NpcPortrait.tone(metal,0));
            }
            for (int i=0;i<8;i++) {
                image.setRGB(8+i, 3+clan, NpcPortrait.tone(hair, i%2*15));
                if (i%3==clan%3) image.setRGB(24+i,9,NpcPortrait.tone(hair,9));
            }
        } else {
            // Only the base scalp is painted under a cap. The outer head layer belongs to equipment.
            boolean bare = (flags(look) & CLEAR) != 0;
            int depth = style == 5 ? 0 : style == 6 ? 1 : style == 0 || style == 14 ? 3 : style == 7 ? 7 : 6;
            for (int x=0; x<8; x++) {
                int front;
                switch (style) {
                    case 1: front = x==2 ? 1 : x<2 ? 2 : 3; break;
                    case 2: front = 3 + (x%3==0 ? 1 : 0); break;
                    case 3: front = x==1 || x==6 ? 3 : 2; break;
                    case 5: front = 0; break;
                    case 6: front = x==0 || x==7 ? 2 : 0; break;
                    case 7: front = x==0 || x==7 ? 7 : 3; break;
                    case 8: front = x==0 || x==7 ? 6 : x==3 || x==4 ? 1 : 3; break;
                    case 15: front = 1 + x/3; break;
                    default: front = x==0 || x==7 ? Math.min(depth,4) : Math.min(depth,2);
                }
                for (int y=0; y<8; y++) {
                    if (style!=5 && (style!=6 || y>=4)) strand(image,8+x,y);
                    else image.setRGB(8+x,y,NpcPortrait.tone(complexion,4));
                    if (y<depth) strand(image,24+x,8+y);
                    int side = style==14 ? 1 : Math.min(depth, 2 + x/2);
                    if (style==7 || style==8) side = x==0 ? 5 : 7;
                    if (y<side) {
                        strand(image,x,8+y);
                        strand(image,23-x,8+y);
                    }
                    if (y<front && (x==0 || x==7 || y<3)) strand(image,8+x,8+y);
                    if (bare && style!=5 && style!=6 && (style==4 || style==3 || style==2 || texture>=2)
                            && y<Math.min(3,front) && x>0 && x<7) strand(image,40+x,8+y);
                }
            }
            // Clear scalp pixels only where the head atlas left a gap.
            for (int y=0;y<16;y++) for (int x=0;x<32;x++) {
                if ((y>=8 || x>=8 && x<24) && image.getRGB(x,y)>>>24==0) {
                    image.setRGB(x,y,NpcPortrait.tone(complexion,y<8 ? 3 : -6));
                }
            }
            if (beard!=0 && look.field==0 && !look.scarf) {
                for (int x=0;x<8;x++) {
                    if ((beard==2 || beard==4) && x>1 && x<6) strand(image,8+x,14);
                    if ((beard==3 && x>=2 && x<=5 || beard==4 || beard==1) && x>0 && x<7)
                        image.setRGB(8+x,15,NpcClothing.tint(complexion,hair,beard==1 ? 5 : 13));
                    if (beard==4 && (x==0 || x==7)) for (int y=13;y<16;y++) strand(image,8+x,y);
                }
            }
        }
        // Model UVs in unused space to the right of the equipment layers.
        for (int y=0; y<28; y++) for (int x=228; x<256; x++) {
            if (y>=10 && y<16) continue;
            strand(image,x,y);
        }
        int cloth = pig ? FORGE[clan] : pick(CLOTH,48);
        if (hat == 0) return;
        if (hat==8 || hat==22 || hat==26) cloth = 0xc9964f;
        if (hat==18 || hat==20) cloth = 0xe2d7be;
        if (hat==16) cloth = 0xebb039;
        if (hat==29) cloth = 0xd5c2a0;
        if (hat==31) cloth = 0xd9cbb1;
        if (hat==28) cloth = 0xce4653;
        if (hat==23 || hat==24 || hat==33) cloth = 0x614a45;
        if (hat==32 || hat==11) cloth = 0x243043;
        int band = hat==29 ? 0x362634 : hat==20 || hat==18 ? 0x271f21 : pig || hat==11 || hat==32 ? 0xe7b34c : pick(CLOTH,49);
        fabric(image,156,0,36,13,cloth,band);
        fabric(image,64,16,48,13,cloth,band);
        fabric(image,212,48,40,12,cloth,band);
        fabric(image,228,0,20,10,cloth,band);
        fabric(image,248,0,8,7,cloth,band);
        if (hat==23) fabric(image,228,16,14,5,cloth,band);
        if (hat==23) {
            for (int y=11;y<16;y++) for (int x=8;x<16;x++) {
                if (x==8 || x==15 || y>=13) image.setRGB(x,y,NpcPortrait.tone(0x534340,x%2*13));
            }
            for (int x=158;x<168;x++) image.setRGB(x,39,NpcPortrait.tone(0xf68532,0));
        }
    }

    private void strand(BufferedImage image, int x, int y) {
        int pattern = texture==0 ? x : texture==1 ? x+y/2 : texture==2 ? x/2+y/2 : x+y;
        int step = pattern % (texture==3 ? 2 : 3);
        int shade = (step - 1) * (texture == 0 ? 5 : 8) + (y % 8 == 2 ? 6 : 0);
        if (texture == 3) shade = ((x / 2 + y / 2) % 3 - 1) * 8 + (x+y)%2*5;
        if (style == 14 && y > 9 && x < 32) shade += 12;
        if ((style==9 || style==10) && x>=228) shade = (x+y/2)%2==0 ? 14 : -13;
        image.setRGB(x,y,NpcPortrait.tone(hair,shade));
    }

    private void fabric(BufferedImage sprite,int u,int v,int width,int height,int cloth,int band) {
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
            int shade = y<8 ? 10 : -5;
            if (hat==29 || hat==30) shade += (x/2+y/2)%2==0 ? 12 : -18;
            if (hat==14 || hat==7 || hat==5) shade += x%2==0 ? 6 : -7;
            boolean trim = y==10 || y==11 && (hat==20 || hat==11)
                    || hat==29 && (x+y)%5==0 || hat==31 && y==9 && x%2==0;
            if (hat==23 && v==16 && y>=1) {
                trim = x%2==0;
                band = 0xf3a043;
            }
            sprite.setRGB(u+x,v+y,NpcPortrait.tone(trim ? band : cloth,shade));
        }
    }
}
