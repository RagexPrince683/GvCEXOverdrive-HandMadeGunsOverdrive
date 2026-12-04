package hmggvcmob.military.client;

import java.awt.image.BufferedImage;

/** Coordinate the authored garment tiles and model layers using the persisted appearance choices. */
enum CivilianWardrobe {
    SHIRT, CARDIGAN, STREET_JACKET, WINTER_COAT(true), FARM_OVERALLS, FIELD_SHIRT,
    FACTORY_COVERALL, MECHANIC_JACKET, MARKET_APRON, MARKET_VEST, CITY_BLAZER,
    CITY_DRESS(true), KNIT_SKIRT(true), RAIN_COAT(true), LINEN_WRAP(true), STRIPED_TEE,
    HARBOR_KNIT, TAIGA_FLEECE, STEPPE_COAT(true), DESERT_TUNIC(true), HIGHLAND_VEST;

    private static final int GARMENT_WIDTH = NpcClothing.WIDTH * 4;
    private static final int GARMENT_HEIGHT = NpcClothing.HEIGHT * values().length;
    private final boolean hem;

    CivilianWardrobe() { this(false); }

    CivilianWardrobe(boolean hem) { this.hem = hem; }

    static CivilianWardrobe resident(String culture, int category, int wardrobe, int climate, String work, int outfit) {
        boolean alternate = ((wardrobe + outfit) & 1) != 0;
        boolean skirt = (category & 1) != 0;
        boolean warm = climate == 2 || climate == 3 || climate == 6;
        if (category >= 2) {
            if (climate == 1) return alternate ? WINTER_COAT : warmLayers(culture);
            if (climate == 7 && alternate) return RAIN_COAT;
            if (!alternate) return STRIPED_TEE;
            if (warm) return skirt ? CITY_DRESS : lightLayers(culture, climate);
            return skirt ? KNIT_SKIRT : STREET_JACKET;
        }
        switch (work) {
            case "farmer":
                if (warm && alternate) return lightLayers(culture, climate);
                return climate == 1 || !alternate ? FARM_OVERALLS : FIELD_SHIRT;
            case "worker":
                return FACTORY_COVERALL;
            case "mechanic":
                return MECHANIC_JACKET;
            case "shopkeeper":
                if (alternate && climate == 1) return warmLayers(culture);
                if (alternate && warm) return lightLayers(culture, climate);
                return alternate ? MARKET_VEST : MARKET_APRON;
            case "professional":
                if (alternate && climate == 1) return WINTER_COAT;
                if (alternate && climate == 2) return lightLayers(culture, climate);
                return skirt && alternate ? CITY_DRESS : CITY_BLAZER;
            default:
                if (climate == 1) return alternate ? WINTER_COAT : warmLayers(culture);
                if (warm) return alternate ? lightLayers(culture, climate) : SHIRT;
                if (climate == 7) return alternate ? RAIN_COAT : HARBOR_KNIT;
                if (climate == 4 || climate == 5) return alternate ? warmLayers(culture) : FIELD_SHIRT;
                switch ((wardrobe + outfit) & 3) {
                    case 0: return SHIRT;
                    case 1: return regionalLayers(culture);
                    case 2: return STREET_JACKET;
                    default: return skirt ? KNIT_SKIRT : STRIPED_TEE;
                }
        }
    }

    private static CivilianWardrobe regionalLayers(String culture) {
        switch (culture) {
            case "maritime": return HARBOR_KNIT;
            case "boreal": return TAIGA_FLEECE;
            case "orkhon": return STEPPE_COAT;
            case "dunewatch": return DESERT_TUNIC;
            case "northline": return HIGHLAND_VEST;
            case "insurgency": return FIELD_SHIRT;
            case "crossroads": return MARKET_VEST;
            case "free_company": case "independent": return CARDIGAN;
            default: return CARDIGAN;
        }
    }

    private static CivilianWardrobe warmLayers(String culture) {
        switch (culture) {
            case "boreal": return TAIGA_FLEECE;
            case "orkhon": return STEPPE_COAT;
            case "maritime": return HARBOR_KNIT;
            case "northline": return HIGHLAND_VEST;
            default: return CARDIGAN;
        }
    }

    private static CivilianWardrobe lightLayers(String culture, int climate) {
        if (climate == 3) return FIELD_SHIRT;
        return "dunewatch".equals(culture) || climate == 2 ? DESERT_TUNIC : LINEN_WRAP;
    }

    static CivilianWardrobe merchant(String culture, String role, int variant, int outfit) {
        int climate = variant >>> 1;
        if (climate == 1) return WINTER_COAT;
        if (climate == 2 || climate == 6 && "dunewatch".equals(culture)) return lightLayers(culture, climate);
        if (((variant + outfit) & 1) != 0) return CITY_BLAZER;
        return "resources".equals(role) ? MARKET_VEST : MARKET_APRON;
    }

    static boolean valid(BufferedImage sheet) {
        return sheet != null && sheet.getWidth() == GARMENT_WIDTH && sheet.getHeight() == GARMENT_HEIGHT;
    }

    void paint(BufferedImage image, BufferedImage sheet, int category, int skin) {
        int u = category * NpcClothing.WIDTH, v = ordinal() * NpcClothing.HEIGHT;
        for (int y = 0; y < NpcClothing.HEIGHT; y++) {
            for (int x = 0; x < NpcClothing.WIDTH; x++) {
                int color = sheet.getRGB(u + x, v + y);
                image.setRGB(x, y, color == NpcClothing.SKIN_KEY ? 0xff000000 | skin : color);
            }
        }
    }

    void layers(NpcClothing model, int climate, boolean armor) {
        model.civilianLayers(hem && !armor, climate == 1 && !armor);
    }
}
