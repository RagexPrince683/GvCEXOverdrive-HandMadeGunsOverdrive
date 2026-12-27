package hmggvcmob.military.client;

import hmggvcmob.military.FieldAppearance;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import java.awt.image.BufferedImage;

/** The first 64 columns use the expanded skin layout. Extra model pieces occupy the right half. */
final class NpcClothing {
    static final int WIDTH = 256, HEIGHT = 64;

    // Fixed child nodes. Leg panels inherit stride and seat rotations independently.
    private final ModelRenderer drapeLeft, drapeRight, flareLeft, flareRight;
    private final ModelRenderer butterflyRight, butterflyLeft, looseRight, looseLeft;
    private final ModelRenderer belt, bow, foldedCap, mantle, knot;
    private final ModelRenderer reedBrim, reedSlope, reedTop, reedPoint;

    private final ModelRenderer torso, rightSleeve, leftSleeve, rightCuff, leftCuff;
    private final ModelRenderer skirt, longHem, scarf, hood, hoodDown, cap, helmet, pack, parka, bootRight, bootLeft;
    private final ModelRenderer muzzle, earRight, earLeft, foldedRight, foldedLeft, tusks;
    private final ModelRenderer shortHem, brim, bun;
    private final ModelRenderer bill, beret, goggles, loweredGoggles, headsetRight, headsetLeft, radio;
    private final ModelRenderer rig, plate, heavy, pouches;
    private final ModelRenderer splitRight, splitLeft, softBootRight, softBootLeft, stoutBootRight, stoutBootLeft;
    private final ModelRenderer navalCap, visor, respirator, lowRespirator, tieRight, tieLeft;

    private final ModelRenderer smelterGrille, fleeceBand, chinLeft, chinRight, wovenSides;
    private final ModelRenderer topTie;
    private final ModelRenderer lowBun;
    private final ModelRenderer queue;
    private final ModelRenderer twinLeft;
    private final ModelRenderer twinRight;
    private final ModelRenderer layerFall;
    private final ModelRenderer chinBob;
    private final ModelRenderer coilTop;
    private final ModelRenderer forelock;
    private final ModelRenderer curlLeft;
    private final ModelRenderer curlRight;
    private final ModelRenderer maneTuft;
    private final ModelRenderer clanSpike;
    private final ModelRenderer crownBase;
    private final ModelRenderer wideShade;
    private final ModelRenderer feltRim;
    private final ModelRenderer wrappedCord;
    private final ModelRenderer peakedBill;
    private final ModelRenderer crownHigh;
    private final ModelRenderer finial;
    private final ModelRenderer tilted;
    private final ModelRenderer earFlapLeft;
    private final ModelRenderer earFlapRight;
    private final ModelRenderer kerchief;
    private final ModelRenderer pin;
    private final ModelRenderer forgeBrow;

    NpcClothing(ModelBiped model, boolean child) {
        this(model, child, false);
    }

    NpcClothing(ModelBiped model, boolean child, boolean slim) {
        int limb = child ? 3 : 4, height = child ? 8 : 12, body = child ? 7 : 8;
        smelterGrille = layer(model, model.bipedHead, 228, 16, -3, -3.9F, -6.4F, 6, 4, 1, .1F);
        fleeceBand = layer(model, model.bipedHead, 212, 48, -5, -7.2F, -5, 10, 2, 10, .02F);
        chinLeft = layer(model, model.bipedHead, 228, 16, -4.4F, -5.7F, -3, 1, 7, 3, .08F);
        chinRight = layer(model, model.bipedHead, 228, 16, 3.4F, -5.7F, -3, 1, 7, 3, .08F);
        wovenSides = layer(model, model.bipedHead, 212, 48, -5, -8.3F, -5, 10, 2, 10, .13F);
        topTie = layer(model, model.bipedHead, 228, 0, -1.5F, -11, 0, 3, 3, 3, 0.08F);
        lowBun = layer(model, model.bipedHead, 228, 0, -2, -6, 3.7F, 4, 4, 3, 0.13F);
        queue = layer(model, model.bipedHead, 228, 16, -1, -5, 3.65F, 2, 6, 2, 0.08F);
        twinLeft = layer(model, model.bipedHead, 228, 16, 2.15F, -5, 3.65F, 2, 6, 2, 0.05F);
        twinRight = layer(model, model.bipedHead, 228, 16, -4.15F, -5, 3.65F, 2, 6, 2, 0.05F);
        layerFall = layer(model, model.bipedHead, 228, 16, -4, -6, 3.17F, 8, 7, 2, 0.16F);
        chinBob = layer(model, model.bipedHead, 228, 16, -4, -6, 3.32F, 8, 6, 2, 0.08F);
        coilTop = layer(model, model.bipedHead, 228, 0, -2.5F, -9, -2.5F, 5, 2, 5, 0.1F);
        forelock = layer(model, model.bipedHead, 228, 16, -3, -8, -4.22F, 6, 2, 1, 0.07F);
        curlLeft = layer(model, model.bipedHead, 248, 0, -4.4F, -8.51F, -2, 2, 2, 2, 0.26F);
        curlRight = layer(model, model.bipedHead, 248, 0, 2.4F, -8.51F, -2, 2, 2, 2, 0.26F);
        maneTuft = layer(model, model.bipedHead, 228, 0, -1.5F, -9, -2, 3, 2, 5, 0.13F);
        clanSpike = layer(model, model.bipedHead, 248, 0, -1, -10, 0, 2, 2, 2, 0.04F);
        crownBase = layer(model, model.bipedHead, 156, 0, -4, -8.76F, -4, 8, 3, 8, 0.35F);
        wideShade = layer(model, model.bipedHead, 64, 16, -6, -6.1F, -6, 12, 1, 12, 0.12F);
        feltRim = layer(model, model.bipedHead, 212, 48, -5, -6.4F, -5, 10, 1, 10, 0.04F);
        wrappedCord = layer(model, model.bipedHead, 212, 48, -5, -7.4F, -5, 10, 1, 10, 0.04F);
        peakedBill = layer(model, model.bipedHead, 228, 16, -3.5F, -6.1F, -6, 7, 1, 2, 0.06F);
        crownHigh = layer(model, model.bipedHead, 228, 0, -2.5F, -10, -2.5F, 5, 2, 5, 0.06F);
        finial = layer(model, model.bipedHead, 248, 0, -1, -11.5F, -1, 2, 2, 2, 0.02F);
        tilted = layer(model, model.bipedHead, 228, 0, -3.6F, -9, -2.5F, 5, 1, 5, 0.08F);
        earFlapLeft = layer(model, model.bipedHead, 228, 16, -5.25F, -6, -1.5F, 1, 4, 4, 0.12F);
        earFlapRight = layer(model, model.bipedHead, 228, 16, 4.25F, -6, -1.5F, 1, 4, 4, 0.12F);
        kerchief = layer(model, model.bipedHead, 228, 16, -4, -6, 3.65F, 8, 7, 2, 0.17F);
        pin = layer(model, model.bipedHead, 248, 0, 3, -7.2F, -4.8F, 2, 2, 1, 0.03F);
        forgeBrow = layer(model, model.bipedHead, 228, 16, -4, -6, -4.9F, 8, 2, 1, 0.15F);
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
        // Dedicated adult UV islands. These coordinates are shared with national_cuts.py.
        drapeLeft = layer(model, model.bipedLeftLeg, 64, 48, -1.93F, 0, -2.5F, 4, 9, 5, .31F);
        drapeRight = layer(model, model.bipedRightLeg, 64, 48, -2.07F, 0, -2.5F, 4, 9, 5, .29F);
        flareLeft = layer(model, model.bipedLeftLeg, 86, 48, -1.87F, 5.6F, -3, 5, 4, 6, .19F);
        flareRight = layer(model, model.bipedRightLeg, 86, 48, -3.13F, 5.6F, -3, 5, 4, 6, .17F);
        butterflyRight = layer(model, model.bipedRightArm, 108, 44, right, -2.25F, -2, 4, 6, 4, .69F);
        butterflyLeft = layer(model, model.bipedLeftArm, 108, 44, -1, -2.25F, -2, 4, 6, 4, .69F);
        looseRight = layer(model, model.bipedRightArm, 108, 44, right, 3.4F, -2, 4, 6, 4, .53F);
        looseLeft = layer(model, model.bipedLeftArm, 108, 44, -1, 3.4F, -2, 4, 6, 4, .53F);
        belt = layer(model, model.bipedBody, 175, 32, -4, 9.25F, -2, 8, 2, 4, .40F);
        bow = layer(model, model.bipedBody, 204, 32, -2.5F, 8.6F, 2.42F, 5, 3, 2, 0);
        foldedCap = layer(model, model.bipedHead, 64, 16, -4.5F, -8.6F, -4.5F, 9, 3, 9, .09F);
        mantle = layer(model, model.bipedHead, 144, 32, -4, -8, -4, 8, 8, 8, .39F);
        knot = layer(model, model.bipedHead, 201, 32, -3, -10.15F, -3, 6, 3, 6, .16F);
        reedBrim = layer(model, model.bipedHead, 64, 16, -7, -7.1F, -7, 14, 1, 14, 0);
        reedSlope = layer(model, model.bipedHead, 212, 48, -5, -8.1F, -5, 10, 1, 10, .03F);
        reedTop = layer(model, model.bipedHead, 144, 32, -3.5F, -10.1F, -3.5F, 7, 2, 7, .01F);
        reedPoint = layer(model, model.bipedHead, 203, 32, -2.5F, -11.6F, -2.5F, 5, 2, 5, .02F);
        skirt = layer(model, model.bipedBody, 64, 32, -body / 2F, child ? 5 : 8, -2, body, child ? 5 : 8, 4, .42F);
        scarf = layer(model, model.bipedBody, 90, 32, -3, -.30F, -2.5F, 6, 2, 5, .19F);
        longHem = layer(model, model.bipedBody, 128, 0, -body / 2F, child ? 6 : 9, -2, body, child ? 5 : 11, 5, .58F);
        shortHem = layer(model, model.bipedBody, 64, 32, -body / 2F, child ? 5 : 8, -2, body, child ? 5 : 8, 4, .68F);
        cap = layer(model, model.bipedHead, 156, 0, -4, -8.5F, -4.5F, 8, 3, 9, .24F);
        navalCap = layer(model, model.bipedHead, 156, 0, -4, -8.65F, -4.5F, 8, 3, 9, .48F);
        helmet = layer(model, model.bipedHead, 192, 0, -4.5F, -8.55F, -4.5F, 9, 5, 9, .12F);
        hood = layer(model, model.bipedHead, 156, 16, -4, -8.45F, -4, 8, 8, 8, .40F);
        hoodDown = layer(model, model.bipedBody, 192, 16, -3, 0, 2, 6, 4, 2, .22F);
        brim = layer(model, model.bipedHead, 212, 48, -5, -6.5F, -5, 10, 1, 10, .04F);
        bun = layer(model, model.bipedHead, 204, 36, -1.5F, -6.75F, 3.8F, 3, 3, 2, 0);
        tieRight = layer(model, model.bipedHead, 232, 0, -4.3F, -3.1F, 2.7F, 2, 4, 2, 0);
        tieLeft = layer(model, model.bipedHead, 232, 0, 2.3F, -3.1F, 2.7F, 2, 4, 2, 0);
        bill = layer(model, model.bipedHead, 156, 51, -3.5F, -6.1F, -7, 7, 1, 4, 0);
        beret = layer(model, model.bipedHead, 178, 48, -4.18F, -8.45F, -4, 9, 3, 8, .16F);
        goggles = layer(model, model.bipedHead, 156, 57, -3.5F, -4.65F, -4.75F, 7, 2, 1, 0);
        loweredGoggles = layer(model, model.bipedHead, 156, 57, -3.5F, -2.95F, -4.75F, 7, 2, 1, 0);
        headsetRight = layer(model, model.bipedHead, 232, 32, -4.85F, -5.2F, -.4F, 1, 3, 3, .09F);
        headsetLeft = layer(model, model.bipedHead, 232, 32, 3.85F, -5.2F, -.4F, 1, 3, 3, .09F);
        visor = layer(model, model.bipedHead, 232, 52, -4, -4.8F, -5F, 8, 3, 2, 0);
        respirator = layer(model, model.bipedHead, 232, 42, -3, -2.95F, -5.35F, 6, 2, 2, 0);
        lowRespirator = layer(model, model.bipedHead, 232, 42, -3, -1.70F, -5.15F, 6, 2, 2, -.08F);
        radio = layer(model, model.bipedBody, 241, 32, 2.04F, 2.6F, -3.8F, 2, 4, 2, 0);
        rig = layer(model, model.bipedBody, 88, 0, -3.5F, 3.3F, -3.55F, 7, 6, 2, -.12F);
        plate = layer(model, model.bipedBody, 88, 0, -3.5F, 2.2F, -3.55F, 7, 6, 2, .13F);
        heavy = layer(model, model.bipedBody, 88, 0, -3.5F, 2.3F, -3.5F, 7, 6, 2, .41F);
        pouches = layer(model, model.bipedBody, 106, 7, -3, 5.8F, -4.04F, 6, 3, 2, -.06F);
        pack = layer(model, model.bipedBody, 212, 16, -2.5F, child ? 2 : 3, 2.1F, 5, child ? 5 : 7, 3, .22F);
        parka = layer(model, model.bipedBody, 128, 16, -body / 2F, child ? 4 : 7, -2, body, child ? 5 : 7, 5, .53F);
        bootRight = layer(model, model.bipedRightLeg, 128, 32, front, height - 4, front, limb, 4, limb, .32F);
        bootLeft = layer(model, model.bipedLeftLeg, 128, 32, front, height - 4, front, limb, 4, limb, .32F);
        softBootRight = layer(model, model.bipedRightLeg, 128, 32, front, height - 4, front, limb, 4, limb, .13F);
        softBootLeft = layer(model, model.bipedLeftLeg, 128, 32, front, height - 4, front, limb, 4, limb, .13F);
        stoutBootRight = layer(model, model.bipedRightLeg, 128, 32, front, height - 4, front - .21F, limb, 4, limb, .49F);
        stoutBootLeft = layer(model, model.bipedLeftLeg, 128, 32, front, height - 4, front - .21F, limb, 4, limb, .49F);
        splitRight = layer(model, model.bipedRightLeg, 128, 48, front, 0, -2.5F, limb, child ? 3 : 5, 5, .35F);
        splitLeft = layer(model, model.bipedLeftLeg, 128, 48, front, 0, -2.5F, limb, child ? 3 : 5, 5, .35F);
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
                boolean realHelmet, boolean pig, int anatomy, int portraitFlair, boolean female) {
        armor(chest, legs, boots);
        int cutIndex = PopulationLook.styleIndex(portraitFlair);
        int hat = realHelmet ? 0 : PopulationLook.headpiece(portraitFlair);
        boolean hairFree = !realHelmet && (portraitFlair & PopulationLook.CLEAR) != 0;
        if ((sitting || chest) && (cutIndex == 8 || cutIndex == 9 || cutIndex == 10 || cutIndex == 13)) hairFree = false;
        smelterGrille.showModel = hat == 23;
        fleeceBand.showModel = hat == 5 || hat == 14 || hat == 10 || hat == 7;
        wovenSides.showModel = hat == 19 || hat == 16 || hat == 9;
        chinLeft.showModel = chinRight.showModel = hairFree && (cutIndex == 7 || cutIndex == 8);
        topTie.showModel = hairFree && (cutIndex == 12);
        lowBun.showModel = hairFree && (cutIndex == 11);
        queue.showModel = hairFree && (cutIndex == 9 || cutIndex == 13);
        twinLeft.showModel = hairFree && (cutIndex == 10);
        twinRight.showModel = hairFree && (cutIndex == 10);
        layerFall.showModel = hairFree && (cutIndex == 8);
        chinBob.showModel = hairFree && (cutIndex == 7);
        coilTop.showModel = hairFree && (cutIndex == 4);
        forelock.showModel = hairFree && (cutIndex == 2 || cutIndex == 15);
        curlLeft.showModel = hairFree && (cutIndex == 4 || cutIndex == 3);
        curlRight.showModel = hairFree && (cutIndex == 4 || cutIndex == 3);
        maneTuft.showModel = hairFree && (cutIndex == 16 || cutIndex == 17);
        clanSpike.showModel = hairFree && (cutIndex == 17);
        crownBase.showModel = hat != 0 && hat != 28;
        wideShade.showModel = hat == 3 || hat == 8 || hat == 12 || hat == 21 || hat == 22 || hat == 26 || hat == 27;
        feltRim.showModel = hat == 2 || hat == 11 || hat == 32 || hat == 33;
        wrappedCord.showModel = hat == 18 || hat == 20 || hat == 29 || hat == 30 || hat == 24;
        peakedBill.showModel = hat == 1 || hat == 6 || hat == 15 || hat == 16 || hat == 17 || hat == 32;
        crownHigh.showModel = hat == 5 || hat == 10 || hat == 11 || hat == 19 || hat == 26 || hat == 33 || hat == 8;
        finial.showModel = hat == 11 || hat == 10 || hat == 8 || hat == 26;
        tilted.showModel = hat == 13 || hat == 12 || hat == 1;
        earFlapLeft.showModel = hat == 5 || hat == 7;
        earFlapRight.showModel = hat == 5 || hat == 7;
        kerchief.showModel = !sitting && !chest && (hat == 18 || hat == 20 || hat == 29 || hat == 30 || hat == 25 || hat == 9);
        pin.showModel = hat == 28 || hat == 12 || hat == 32;
        forgeBrow.showModel = hat == 23 || hat == 33;

        int hem = sitting || legs ? 0 : look.hem;
        skirt.showModel = hem == 1;
        longHem.showModel = hem == 2;
        shortHem.showModel = hem == 3;
        splitRight.showModel = splitLeft.showModel = hem == 4;
        Wardrobe.Cut cut = look.cut;
        String drape = cut == null || legs || chest || sitting ? "" : cut.hem;
        boolean bell = "flare".equals(drape) || "train".equals(drape) || "wrap".equals(drape);
        flareLeft.showModel = flareRight.showModel = bell && !boots;
        drapeLeft.showModel = drapeRight.showModel = !drape.isEmpty() && !"short".equals(drape);
        // Short over-tunics use the pre-existing articulated hem even with no skirt.
        if ("short".equals(drape)) splitRight.showModel = splitLeft.showModel = true;
        if (bell || "straight".equals(drape) || "overlap".equals(drape) || "pleat".equals(drape)) {
            skirt.showModel = true;
        }
        boolean wide = cut != null && !chest && !sitting && !pig && !hasChestPanel(look);
        butterflyLeft.showModel = butterflyRight.showModel = wide && ("wing".equals(cut.sleeve) || "puff".equals(cut.sleeve));
        looseLeft.showModel = looseRight.showModel = wide && ("wide".equals(cut.sleeve) || "box".equals(cut.sleeve));
        belt.showModel = cut != null && !cut.belt.isEmpty() && !chest && !legs && !hasChestPanel(look) && !pig;
        bow.showModel = belt.showModel && "obi".equals(cut.belt) && !sitting && !look.pack;
        String style = realHelmet || pig ? "" : look.headStyle;
        boolean sun = "cone".equals(style) || "straw".equals(style) || "stock".equals(style);
        reedBrim.showModel = reedSlope.showModel = reedTop.showModel = sun && !sitting;
        reedPoint.showModel = reedTop.showModel && "cone".equals(style);
        foldedCap.showModel = !style.isEmpty() && !sun;
        knot.showModel = "turban".equals(style) || "fur".equals(style) || "crown".equals(style) || "cadre".equals(style);
        mantle.showModel = foldedCap.showModel && !knot.showModel;
        scarf.showModel = (look.scarf || mantle.showModel) && !chest;
        hoodDown.showModel = look.hoodDown && !chest && (look.field == 0 || !sitting);
        parka.showModel = look.parka && !chest && !sitting;
        pack.showModel = look.pack && !chest && !sitting;
        boolean footwear = look.boot && !boots && !legs;
        String shoe = look.footwear;
        boolean light = shoe.equals("light_boots") || shoe.equals("desert_boots") || shoe.equals("levee_boots");
        boolean heavyBoot = shoe.equals("winter_patrol_boots") || shoe.equals("mountain_boots") || shoe.equals("forge_boots");
        bootRight.showModel = bootLeft.showModel = footwear && !light && !heavyBoot;
        softBootRight.showModel = softBootLeft.showModel = footwear && light;
        stoutBootRight.showModel = stoutBootLeft.showModel = footwear && heavyBoot;
        cap.showModel = (look.head == 1 || look.head == 4 || look.head == 5) && !realHelmet;
        navalCap.showModel = look.head == 9 && !realHelmet;
        helmet.showModel = (look.head == 2 || look.head == 7 || look.head == 10) && !realHelmet;
        visor.showModel = look.head == 10 && !realHelmet;
        hood.showModel = (look.head == 3 || look.head == 8) && !realHelmet;
        brim.showModel = look.head == 4 && !realHelmet;
        bill.showModel = (look.head == 5 || look.head == 9) && !realHelmet;
        beret.showModel = look.head == 6 && !realHelmet;
        int extras = FieldAppearance.extras(look.field);
        boolean eyewear = !realHelmet && (extras & FieldAppearance.GOGGLES) != 0;
        goggles.showModel = eyewear && !female;
        loweredGoggles.showModel = eyewear && female;
        headsetLeft.showModel = headsetRight.showModel = !realHelmet && (extras & FieldAppearance.HEADSET) != 0;
        FieldAppearance.Kit kit = FieldAppearance.kit(look.field);
        boolean mask = !pig && FieldAppearance.face(look.field) == FieldAppearance.Face.RESPIRATOR;
        respirator.showModel = mask && !female;
        lowRespirator.showModel = mask && female;
        rig.showModel = !chest && kit == FieldAppearance.Kit.RIG;
        plate.showModel = !chest && (kit == FieldAppearance.Kit.CARRIER || sitting && kit == FieldAppearance.Kit.HEAVY);
        heavy.showModel = !chest && !sitting && kit == FieldAppearance.Kit.HEAVY;
        pouches.showModel = !chest && !sitting && (kit == FieldAppearance.Kit.HEAVY || kit == FieldAppearance.Kit.RIG);
        radio.showModel = !chest && !sitting && (extras & FieldAppearance.RADIO) != 0;
        bun.showModel = (portraitFlair & 15) == NpcPortrait.BUN && look.head == 0 && !realHelmet;
        tieLeft.showModel = tieRight.showModel = (portraitFlair & 15) == NpcPortrait.TWIN_TAILS
                && look.head == 0 && !realHelmet && !look.hoodDown && !look.pack;
        muzzle.showModel = pig;
        earRight.showModel = earLeft.showModel = pig && (anatomy & 1) == 0;
        foldedRight.showModel = foldedLeft.showModel = pig && (anatomy & 1) != 0;
        tusks.showModel = pig && (anatomy & 2) != 0;
    }

    static boolean hasChestPanel(Wardrobe.Look look) {
        FieldAppearance.Kit kit = FieldAppearance.kit(look.field);
        return kit == FieldAppearance.Kit.RIG || kit == FieldAppearance.Kit.CARRIER || kit == FieldAppearance.Kit.HEAVY;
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
