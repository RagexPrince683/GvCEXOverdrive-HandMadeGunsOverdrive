package hmggvcmob.military.client;

import static hmggvcmob.military.NpcAppearance.*;

import com.google.gson.Gson;
import hmggvcmob.military.FieldAppearance;
import hmggvcmob.military.FieldWardrobes;
import hmggvcmob.military.FieldAppearance.Hat;
import hmggvcmob.military.FieldAppearance.Top;
import hmggvcmob.military.FieldAppearance.Kit;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Wardrobe recipes pair compatible garments. The culture, location, weather and role choose a recipe. */
final class Wardrobe {
    static final int QUARTERMASTER = 5, RECRUITMENT = 6, MEDICAL = 7, ELITE = 8, VETERAN = 9, ARMORER = 10;

    private static final String[] WEATHER = {"temperate", "cold", "arid", "tropical", "mountain", "nether"};
    private static final String[] PLACES = {"rural", "urban", "farm", "industrial", "market", "garrison", "waterfront"};
    Map<String, String[]> pools;
    Map<String, Outfit> outfits;
    Map<String, Map<String, String[]>> districts;
    Map<String, Cut> cuts;
    Map<String, Culture> cultures;
    Map<String, Uniform> uniforms;
    Map<String, String[]> palettes;
    Map<String, Integer> tiles;

    static Wardrobe load(IResourceManager resources) throws IOException {
        ResourceLocation path = new ResourceLocation("gvcmob", "appearance/wardrobe.json");
        try (InputStreamReader reader = new InputStreamReader(resources.getResource(path).getInputStream(), StandardCharsets.UTF_8)) {
            Wardrobe definitions = new Gson().fromJson(reader, Wardrobe.class);
            definitions.validate();
            return definitions;
        }
    }

    private void validate() throws IOException {
        if (!cultures.containsKey("crossroads") || !uniforms.containsKey("free_company")) {
            throw new IOException("NPC appearance requires the Crossroads and Free Company fallback profiles");
        }
        for (String weather : WEATHER) {
            if (!pools.containsKey("adults." + weather) || !pools.containsKey("children." + weather)) {
                throw new IOException("Missing NPC wardrobe pool for " + weather);
            }
        }
        for (Map.Entry<String, String[]> pool : pools.entrySet()) {
            if (pool.getValue().length == 0) throw new IOException("Empty wardrobe pool " + pool.getKey());
            for (String look : pool.getValue()) if (!outfits.containsKey(look)) {
                throw new IOException("Unknown outfit " + look + " in " + pool.getKey());
            }
        }
        if (cuts != null) for (Map.Entry<String, Cut> entry : cuts.entrySet()) {
            Cut cut = entry.getValue();
            if (cut == null || cut.hat == null || cut.hem == null || cut.belt == null || cut.sleeve == null) {
                throw new IOException("Incomplete garment cut " + entry.getKey());
            }
            requireTiles("cut_" + entry.getKey());
        }
        if (districts != null) for (Map.Entry<String, Map<String, String[]>> society : districts.entrySet()) {
            for (String[] choices : society.getValue().values()) {
                if (choices.length == 0) throw new IOException("Empty local wardrobe: " + society.getKey());
                for (String choice : choices) if (!outfits.containsKey(choice)) throw new IOException("Missing cut " + choice);
            }
        }
        for (Outfit outfit : outfits.values()) {
            if (outfit.palette != null && !palettes.containsKey(outfit.palette)) {
                throw new IOException("Unknown NPC palette " + outfit.palette);
            }
            requireTiles(outfit.parts);
            if (outfit.accessories != null) requireTiles(outfit.accessories);
            if (outfit.mens != null && !outfits.containsKey(outfit.mens)) {
                throw new IOException("Unknown men's outfit " + outfit.mens);
            }
        }
        for (Culture culture : cultures.values()) {
            if (culture.colors.length == 0) throw new IOException("A faction needs at least one clothing palette");
            for (String pool : culture.tradition.values()) if (!pools.containsKey(pool)) {
                throw new IOException("Unknown cultural wardrobe pool " + pool);
            }
        }
        for (Uniform uniform : uniforms.values()) {
            requireTiles(uniform.field, uniform.kit, uniform.head, uniform.desert, uniform.crew, uniform.service, uniform.winter, uniform.light);
        }
    }

    private void requireTiles(String... parts) throws IOException {
        for (String part : parts) if (!tiles.containsKey(part)) throw new IOException("Missing NPC sprite " + part);
    }

    private String district(String faction, int context, String job, boolean female, String fallback) {
        Map<String, String[]> local = districts == null ? null : districts.get(faction);
        if (local == null) return fallback;
        int climate = climate(context);
        // Keep cold-weather insulation and off-world protective clothing.
        if (climate == NETHER) return fallback;
        if (climate == COLD || climate == MOUNTAIN && "orkhon".equals(faction) && draw(context, 66, 3) == 0) {
            String[] winter = local.get("winter");
            return winter != null && draw(context, 67, 100) < 48
                    ? choose(winter, context, 68, region(context)) : fallback;
        }
        boolean rich = affluent(context);
        int area = place(context);
        boolean urban = area == URBAN || area == WATERFRONT || area == MARKET;
        String gender = female ? "women." : "men.";
        String activity = job;
        if ("resident".equals(job)) {
            activity = urban ? "city" : "village";
        } else if ("mechanic".equals(job) || "dockworker".equals(job)) {
            activity = "worker";
        }
        if ("resident".equals(job) || "professional".equals(job) || "shopkeeper".equals(job)) {
            int formal = (rich ? 10 : 2) + ("professional".equals(job) ? 7 : 0);
            if (draw(context, 61, 100) < formal && local.containsKey(gender + "ceremony")) activity = "ceremony";
        }
        String[] choices = local.getOrDefault(gender + activity, local.get(activity));
        if (choices == null) return fallback;
        int chance = "ceremony".equals(activity) ? 100 : "resident".equals(job) ? 75 : 78;
        if (climate == MOUNTAIN) chance -= 12;
        if (draw(context, 62, 100) >= chance) return fallback;
        return choose(choices, context, rich ? 64 : 63, region(context));
    }

    Look resident(String faction, String occupation, int category, int context, boolean allowSlim) {
        String weather = weather(context);
        String place = PLACES[Math.min(place(context), PLACES.length - 1)];
        Culture profile = cultures.getOrDefault(faction, cultures.get("crossroads"));
        int local = region(context);
        boolean adult = category < 2;
        boolean female = (category & 1) != 0;
        String group = adult ? (female ? "women" : "adults") : (female ? "girls" : "children");
        String job = occupation.isEmpty() ? "resident" : occupation;
        String pool = group + "." + weather;
        String fallback = (adult ? "adults" : "children") + "." + weather;
        String recipe = choose(pools.getOrDefault(pool, pools.get(fallback)), context, 12, local);
        String cultural = profile.tradition.get(weather);
        if (adult && cultural != null && draw(context, 20, 100) < profile.traditionWeight) {
            String[] traditions = pools.get(cultural + (female ? ".women" : ""));
            recipe = choose(traditions == null ? pools.get(cultural) : traditions, context, 21, local);
        }
        String[] localPool = pools.get(place + "." + weather);
        if (adult && localPool != null && draw(context, 17, 100) < profile.localWeight) {
            recipe = choose(localPool, context, 18, local);
        }
        String[] work = pools.getOrDefault(job + (female ? ".women." : ".") + weather, pools.get(job + "." + weather));
        if (adult && work != null && draw(context, 29, 100) < profile.workWeight) {
            recipe = choose(work, context, 31, profile.workWeight >= 90 ? 0 : local);
        }
        String culturalKey = "culture." + faction + ".";
        String activity = job.equals("resident") ? place : job;
        String[] cut = pools.get(culturalKey + activity + "." + group + "." + weather);
        if (cut == null && adult) cut = pools.get(culturalKey + activity + ".adults." + weather);
        if (cut == null && work == null) cut = pools.get(culturalKey + group + "." + weather);
        if (cut == null && adult && work == null) cut = pools.get(culturalKey + "adults." + weather);
        if (cut != null) recipe = choose(cut, context, 51, local);
        if (adult && "resident".equals(job) && coast(context) && ("temperate".equals(weather) || "tropical".equals(weather))
                && draw(context, 16, 100) < profile.beachWeight) {
            recipe = choose(pools.get(female ? "beach.women" : "beach"), context, 25, local);
        }
        // The generic role, weather and local beach pools provide the alternate modern cuts.
        if (adult) recipe = district(faction, context, job, female, recipe);
        Outfit outfit = outfits.get(recipe);
        if (adult && !female && outfit.mens != null) {
            recipe = outfit.mens;
            outfit = outfits.get(recipe);
        }
        boolean issued = work != null && profile.workWeight >= 90 && Arrays.asList(work).contains(recipe);
        String[] colors = outfit.palette == null ? profile.colors : palettes.get(outfit.palette);
        int pigment = draw(context, 33, colors.length);
        int paletteIndex = issued ? 0 : draw(context, 34, 4) == 0 ? local % colors.length : pigment;
        boolean accessory = outfit.accessories != null && draw(context, 35, 100) < profile.accessoryWeight;
        List<String> pieces = new ArrayList<>(Arrays.asList(outfit.parts));
        String extra = accessory ? choose(outfit.accessories, context, 37, local) : "";
        if (!extra.isEmpty()) pieces.add(extra);
        int head = outfit.head;
        if (extra.equals("cap") || extra.equals("beanie")) head = 1;
        else if (extra.equals("straw_hat")) head = 4;
        boolean slim = allowSlim && adult && draw(context, 40, 100) < (female ? 60 : 20);
        // The gathered sleeves use the classic four-pixel shoulder seam.
        if (cuts != null && recipe.startsWith("local_")) {
            Cut design = cuts.get(recipe.substring(6));
            if (design != null && ("puff".equals(design.sleeve) || "wing".equals(design.sleeve)
                    || "wide".equals(design.sleeve) || "box".equals(design.sleeve))) slim = false;
        }
        String flags = extra.equals("daypack") ? outfit.flags + " pack" : outfit.flags;
        String footwear = outfit.footwear == null ? "" : outfit.footwear;
        return tailor(new Look(pieces, colors[paletteIndex], outfit.hem, head, flags, footwear, slim, 0, recipe));
    }

    Look service(String faction, int role, int context) {
        Uniform uniform = uniforms.getOrDefault(faction, uniforms.get("free_company"));
        String weather = weather(context);
        boolean pig = "cinder_raiders".equals(faction);
        boolean winter = "cold".equals(weather);
        boolean service = serviceDress(role);
        boolean crew = role == 4;
        boolean hot = "arid".equals(weather) || "tropical".equals(weather) || "nether".equals(weather);
        List<String> pieces = new ArrayList<>();
        pieces.add(uniform.field);
        pieces.add(service ? "service_trousers" : hot ? "field_light_trousers" : "field_trousers");
        pieces.add("field_boots");
        String flags = "boot";
        int head;
        if (service) {
            if (role == MEDICAL) {
                String coat = "clinic_" + faction;
                pieces.add(tiles.containsKey(coat) ? coat : "medical");
            } else if (role == QUARTERMASTER) {
                pieces.add("logistics");
            } else {
                pieces.add(role == ARMORER ? "armory_apron" : uniform.service);
            }
            if ("maritime".equals(faction) && place(context) == WATERFRONT && role != MEDICAL && role != ARMORER) {
                pieces.add("maritime_service");
            }
            pieces.add(pig ? "cinder_cap" : "service_cap");
            head = 1;
        } else if (crew) {
            pieces.add(uniform.crew);
            pieces.add(pig ? "cinder_crew" : "crew_helmet");
            head = pig ? 1 : 2;
        } else {
            if (hot) pieces.add(uniform.light);
            pieces.add(uniform.kit);
            if (role == 2 || role == ELITE) pieces.add("specialist_kit");
            if (role == ELITE) pieces.add("reinforced_kit");
            if (role == VETERAN) pieces.add("service_stripe");
            if (role == 3) pieces.add("garrison_band");
            String headwear = "arid".equals(weather) ? uniform.desert : uniform.head;
            pieces.add(headwear);
            head = Arrays.asList("field_cap", "patrol_hat", "cinder_cap", "desert_wrap", "watch_cap").contains(headwear) ? 1 : 2;
            if (!hot && draw(context, 44, 4) == 0) {
                pieces.add("field_pack");
                flags += " pack";
            }
        }
        if (winter) {
            pieces.add(uniform.winter);
            pieces.add("field_scarf");
            if (!pig && !crew) {
                pieces.add("winter_hood");
                head = 3;
            }
            flags += " parka scarf";
        } else if ("mountain".equals(weather)) {
            pieces.add("field_scarf");
            flags += " scarf";
        }
        if ((role == 1 || role == RECRUITMENT) && uniform.command != null
                && tiles.containsKey(uniform.command)) {
            pieces.add(uniform.command);
            head = headdress(pieces, head, "crossroads".equals(faction) ? "thobe"
                    : "qadir".equals(faction) ? "check_vest" : "");
        }
        String palette = uniform.colors.getOrDefault(weather, uniform.colors.get("temperate"));
        return tailor(new Look(pieces, palette, 0, head, flags, "", false));
    }

    Look field(String faction, int role, int context, int selection) {
        if (FieldAppearance.current(selection)) {
            FieldWardrobes.Outfit outfit = FieldWardrobes.outfit(FieldAppearance.outfitId(selection));
            boolean temporaryCrew = role == 4 && !"crew".equals(outfit.assignment);
            int bits = temporaryCrew ? FieldAppearance.select(faction, context, 4, 0, 0) : selection;
            if (temporaryCrew) outfit = FieldWardrobes.outfit(FieldAppearance.outfitId(bits));
            if (tiles.keySet().containsAll(outfit.pieces)) return culturalUniform(faction, role, context, bits, outfit);
            return service(faction, role, context);
        }
        // An older resource pack can still supply its previous service wardrobe.
        if (!FieldAppearance.selected(selection) || FieldAppearance.dress(selection) || role == 4
                || "cinder_raiders".equals(faction) || !tiles.containsKey("field_carrier")) {
            return service(faction, role, context);
        }
        Uniform uniform = uniforms.getOrDefault(faction, uniforms.get("free_company"));
        String weather = weather(context);
        Top top = FieldAppearance.top(selection);
        Hat hat = FieldAppearance.hat(selection);
        Kit kit = FieldAppearance.kit(selection);
        int extras = FieldAppearance.extras(selection);
        boolean cold = climate(context) == COLD;
        List<String> pieces = new ArrayList<>();
        String[] tops = {uniform.field, uniform.light, "field_civil_jacket", "hoodie", "knit", "field_surplus_jacket",
                "field_tactical_shirt", "field_softshell", "field_regional_shirt", uniform.winter};
        String[] pants = {"field_trousers", "field_light_trousers", "cargo", "jeans", "chinos",
                "field_surplus_pants", "field_combat_pants"};
        pieces.add(tops[top.ordinal()]);
        pieces.add(pants[FieldAppearance.pants(selection).ordinal()]);
        pieces.add(cold ? "field_insulated_boots" : "field_boots");
        String flags = top == Top.PARKA ? "boot parka" : "boot";
        if (hat != Hat.HOOD && (top == Top.HOODIE || top == Top.PARKA || top == Top.SOFTSHELL)) {
            pieces.add("field_lowered_hood");
            flags += " hood";
        }
        if (kit != Kit.NONE) pieces.add(kit == Kit.ISSUED ? uniform.kit : "field_" + name(kit));
        if (role == 3) pieces.add("garrison_band");
        if (role == VETERAN) pieces.add("service_stripe");
        if ((extras & FieldAppearance.GLOVES) != 0) pieces.add("field_gloves");
        if ((extras & FieldAppearance.PACK) != 0) {
            pieces.add("field_pack");
            flags += " pack";
        }
        if ((extras & FieldAppearance.RADIO) != 0) pieces.add("field_radio");

        String issued = climate(context) == ARID ? uniform.desert : uniform.head;
        String[] hats = {"", issued, "field_patrol_cap", "field_beret", "helmet", "field_high_cut",
                "field_boonie", "field_baseball_cap", "field_head_wrap", "winter_hood", "watch_cap", "field_winter_helmet"};
        int[] heads = {0, issued.equals("desert_wrap") || issued.endsWith("_cap") || issued.endsWith("_hat") ? 1 : 2,
                5, 6, 2, 7, 4, 5, 8, 3, 1, 2};
        if (hat != Hat.NONE) pieces.add(hats[hat.ordinal()]);
        int head = heads[hat.ordinal()];
        if ((extras & FieldAppearance.HEADSET) != 0) pieces.add("field_headset");
        if ((extras & FieldAppearance.GOGGLES) != 0) pieces.add("field_goggles");
        switch (FieldAppearance.face(selection)) {
            case NONE: break;
            case SCARF:
                if (top == Top.PARKA) pieces.add("field_neck_wrap");
                else {
                    pieces.add("field_scarf");
                    flags += " scarf";
                }
                break;
            default:
                FieldAppearance.Face covering = FieldAppearance.face(selection);
                pieces.add("field_" + name(covering));
                if (hasNeckDrape(covering)) flags += " scarf";
        }
        String palette = fieldPalette(faction, uniform.colors.getOrDefault(weather, uniform.colors.get("temperate")),
                selection, climate(context));
        return tailor(new Look(pieces, palette, 0, head, flags, "", false, selection));
    }

    private Look culturalUniform(String faction, int role, int context, int bits, FieldWardrobes.Outfit outfit) {
        Uniform uniform = uniforms.getOrDefault(faction, uniforms.get("free_company"));
        Hat hat = FieldAppearance.hat(bits);
        Kit kit = FieldAppearance.kit(bits);
        int extras = FieldAppearance.extras(bits);
        List<String> pieces = new ArrayList<>(outfit.pieces);
        String flags = outfit.flags;
        if (flags.contains("hood") && hat != Hat.HOOD) pieces.add("field_lowered_hood");
        // Retain the saved selection and overlay equipment last.
        if (role != 4 && uniform.detail != null && climate(context) != COLD && climate(context) != MOUNTAIN
                && !flags.contains("hood") && !flags.contains("parka") && tiles.containsKey(uniform.detail)) {
            String cut = "officer".equals(outfit.assignment) ? uniform.command : uniform.detail;
            if (cut != null && tiles.containsKey(cut)) pieces.add(cut);
        }
        if (kit != Kit.NONE) pieces.add(kit == Kit.ISSUED ? uniform.kit : "field_" + name(kit));
        if (role == VETERAN) pieces.add("service_stripe");
        if ((extras & FieldAppearance.GLOVES) != 0) pieces.add("field_gloves");
        if ((extras & FieldAppearance.PACK) != 0) {
            pieces.add("field_pack");
            flags += " pack";
        }
        if ((extras & FieldAppearance.RADIO) != 0) pieces.add("field_radio");
        if ((extras & FieldAppearance.HEADSET) != 0) pieces.add("field_headset");
        if ((extras & FieldAppearance.GOGGLES) != 0) pieces.add("field_goggles");
        boolean pig = "cinder_raiders".equals(faction);
        String issued = climate(context) == ARID ? uniform.desert : uniform.head;
        if ("desert_wrap".equals(issued)) issued = "field_head_wrap";
        int head;
        switch (hat) {
            case NONE:
                head = 0;
                if ("qadir".equals(faction) && draw(context, 219, 5) == 0) pieces.add("field_headband");
                break;
            case ISSUED:
                head = issued.equals("field_head_wrap") ? 8
                        : issued.endsWith("_cap") ? 1 : issued.endsWith("_hat") ? 5 : 2;
                pieces.add(issued);
                if (head == 5) pieces.add("field_bill");
                break;
            case PATROL: head = 5; pieces.add("field_patrol_cap"); break;
            case BERET: head = 6; pieces.add("field_beret"); break;
            case HELMET: head = 2; pieces.add("helmet"); break;
            case HIGH_CUT: head = 7; pieces.add("field_high_cut"); break;
            case BOONIE: head = 4; pieces.add("field_boonie"); break;
            case BASEBALL: head = 5; pieces.add("field_baseball_cap"); break;
            case WRAP: head = 8; pieces.add("field_head_wrap"); break;
            case HOOD: head = 3; pieces.add("winter_hood"); break;
            case KNIT: head = 1; pieces.add("watch_cap"); break;
            case WINTER_HELMET: head = 2; pieces.add("field_winter_helmet"); break;
            case NAVAL: head = 9; pieces.add("field_naval_cap"); break;
            case FUR: head = 1; pieces.add("field_fur_cap"); break;
            case CREW: head = pig ? 1 : 2; pieces.add(pig ? "cinder_crew" : "crew_helmet"); break;
            case VISOR: head = 10; pieces.add("field_visor_helmet"); break;
            default: throw new IllegalStateException(hat.name());
        }
        FieldAppearance.Face covering = FieldAppearance.face(bits);
        if (covering == FieldAppearance.Face.SCARF) {
            pieces.add("field_scarf");
            flags += " scarf";
        } else if (covering != FieldAppearance.Face.NONE) {
            pieces.add("field_" + name(covering));
            if (hasNeckDrape(covering)) flags += " scarf";
        }
        if (covering == FieldAppearance.Face.NONE && (hat == Hat.NONE || hat == Hat.WRAP || hat == Hat.ISSUED)
                && (extras & (FieldAppearance.HEADSET | FieldAppearance.GOGGLES)) == 0
                && !"cold".equals(weather(context)) && !flags.contains("hood")) {
            if ("qadir".equals(faction) && hat == Hat.WRAP) head = headdress(pieces, head, "check_vest");
            if ("crossroads".equals(faction) && "officer".equals(outfit.assignment)) {
                head = headdress(pieces, head, "thobe");
            }
        }
        String weather = weather(context);
        String palette = uniform.colors.getOrDefault(weather, uniform.colors.get("temperate"));
        return tailor(new Look(pieces, tailoredPalette(faction, palette, bits, outfit), outfit.hem, head, flags,
                outfit.footwear, false, bits, outfit.name));
    }

    private static String tailoredPalette(String faction, String palette, int bits, FieldWardrobes.Outfit outfit) {
        int pigment = FieldAppearance.pigment(bits);
        if (pigment == 0 && !"jeans".equals(outfit.pieces.get(1))) return palette;
        String[] channels = palette.split(" ");
        String[] assembly = {"80754d", "58696c", "756445", "524557", "875748", "6d7158", "5d6f85"};
        String[] commercial = {"576469", "465861", "967b65", "62756b", "61666c", "687078", "777056"};
        String[] fabric = faction.equals("insurgency") ? assembly : commercial;
        if (pigment != 0) {
            channels[0] = blend(channels[0], fabric[pigment - 1], 12);
            channels[1] = blend(channels[1], fabric[(pigment + 2) % fabric.length], 6);
        }
        if ("jeans".equals(outfit.pieces.get(1))) channels[1] = blend(channels[1], "43556d", 14);
        return String.join(" ", channels);
    }

    private static String name(Enum<?> value) { return value.name().toLowerCase(java.util.Locale.ROOT); }

    private static boolean hasNeckDrape(FieldAppearance.Face covering) {
        return covering == FieldAppearance.Face.FACE_SCARF || covering == FieldAppearance.Face.DUST_WRAP
                || covering == FieldAppearance.Face.GAITER;
    }

    private static String fieldPalette(String faction, String issued, int selection, int climate) {
        int pigment = FieldAppearance.pigment(selection);
        if (pigment == 0) return issued;
        String[] paint = issued.split(" ");
        String[] assembly = {"785342", "686c54", "576161", "776854", "6b4e49", "7d765b", "665f70"};
        String[] contractor = {"49575b", "70776b", "87745c", "4f6974", "5e6268", "526052", "726455"};
        String[] local = {"6d7360", "7e7055", "5f6255", "888067", "615a51", "576d6a", "756761"};
        String[] fabric = "qadir".equals(faction) ? assembly : "free_company".equals(faction) ? contractor : local;
        Top top = FieldAppearance.top(selection);
        if (top != Top.PARKA && top != Top.ISSUED && top != Top.LIGHT) {
            paint[0] = blend(paint[0], fabric[pigment - 1], climate == ARID || climate == COLD ? 8 : 12);
        }
        switch (FieldAppearance.pants(selection)) {
            case JEANS: paint[1] = blend("384a60", paint[1], 3); break;
            case CHINOS: paint[1] = blend("82745c", paint[1], 4); break;
            case CARGO: case SURPLUS: case COMBAT:
                paint[1] = blend(paint[1], fabric[(pigment + 3) % fabric.length], 8);
                break;
            default: break;
        }
        return String.join(" ", paint);
    }

    private static String blend(String base, String alternate, int amount) {
        int color = NpcClothing.tint(0xff000000 | Integer.parseInt(base, 16),
                Integer.parseInt(alternate, 16), amount);
        return Integer.toHexString(color).substring(2);
    }

    static boolean serviceDress(int role) {
        return role == 1 || role == QUARTERMASTER || role == RECRUITMENT || role == MEDICAL || role == ARMORER;
    }

    private static String weather(int context) {
        return WEATHER[Math.min(climate(context), WEATHER.length - 1)];
    }

    private static String choose(String[] choices, int context, int salt, int local) {
        int index = local != 0 && draw(context, salt + 100, 5) == 0
                ? local % choices.length : draw(context, salt, choices.length);
        return choices[index];
    }

    // A wrap replaces the issued cap. Its breast, face and hat use disjoint UV islands.
    private int headdress(List<String> pieces, int head, String style) {
        String piece = "crown_" + style;
        if (style.isEmpty() || !tiles.containsKey(piece) || head == 2 || head == 3 || head == 7 || head == 10) return head;
        pieces.remove("field_scarf");
        pieces.remove("service_cap");
        pieces.remove("field_head_wrap");
        pieces.remove("field_patrol_cap");
        pieces.remove("field_bill");
        pieces.remove("crew_helmet");
        pieces.remove("field_visor_helmet");
        pieces.remove("helmet");
        pieces.add(piece);
        return 11;
    }

    private Look tailor(Look look) {
        if (cuts != null) for (String piece : look.pieces) {
            if (piece.startsWith("crown_")) {
                Cut style = cuts.get(piece.substring(6));
                if (style != null) look.headStyle = style.hat;
            } else if (piece.startsWith("cut_")) {
                look.cut = cuts.get(piece.substring(4));
                // A field tunic never replaces the saved equipment selection.
                if (look.cut != null && look.field == 0 && look.head == 11 && look.headStyle.isEmpty()) {
                    look.headStyle = look.cut.hat;
                }
            }
        }
        return look;
    }

    private static final class Outfit {
        String[] parts, accessories;
        String palette, footwear, mens, flags = "";
        int hem, head;
    }

    private static final class Culture {
        String[] colors;
        Map<String, String> tradition;
        int traditionWeight, localWeight, workWeight, beachWeight, accessoryWeight;
    }

    private static final class Uniform {
        String field, light, kit, head, desert, service, crew, winter, detail, command;
        Map<String, String> colors;
    }

    /** Look geometry follows the same native recipe used for texture assembly. */
    static final class Cut {
        String sleeve = "", hem = "", hat = "", belt = "";
    }

    static final class Look {
        final List<String> pieces;
        Cut cut;
        String headStyle = "";
        final int[] colors;
        final int hem, head, field;
        final boolean scarf, hoodDown, parka, pack, boot, slim;
        final String key, direction, footwear;

        Look(List<String> pieces, String colors, int hem, int head, String flags, String accessory, boolean slim) {
            this(pieces, colors, hem, head, flags, accessory, slim, 0);
        }

        Look(List<String> pieces, String colors, int hem, int head, String flags, String accessory, boolean slim, int field) {
            this(pieces, colors, hem, head, flags, accessory, slim, field, "");
        }

        Look(List<String> pieces, String colors, int hem, int head, String flags, String accessory, boolean slim,
             int field, String direction) {
            this.pieces = pieces;
            String[] channels = colors.split(" ");
            this.colors = new int[channels.length];
            for (int i = 0; i < channels.length; i++) this.colors[i] = Integer.parseInt(channels[i], 16);
            this.hem = hem;
            this.head = head;
            this.field = field;
            this.slim = slim;
            this.direction = direction;
            this.footwear = accessory;
            List<String> tokens = Arrays.asList(flags.split(" "));
            scarf = tokens.contains("scarf");
            parka = tokens.contains("parka");
            pack = tokens.contains("pack") || accessory.equals("daypack");
            hoodDown = tokens.contains("hood") && head != 3 && !pack;
            boot = tokens.contains("boot");
            key = String.join(",", pieces) + "/" + colors + "/" + slim + "/" + head;
        }
    }
}
