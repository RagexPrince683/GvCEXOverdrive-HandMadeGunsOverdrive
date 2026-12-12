package hmggvcmob.military.client;

import static hmggvcmob.military.NpcAppearance.*;

import com.google.gson.Gson;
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
        for (Outfit outfit : outfits.values()) {
            if (outfit.palette != null && !palettes.containsKey(outfit.palette)) {
                throw new IOException("Unknown NPC palette " + outfit.palette);
            }
            requireTiles(outfit.parts);
            if (outfit.accessories != null) requireTiles(outfit.accessories);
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
        if (adult && "resident".equals(job) && coast(context) && ("temperate".equals(weather) || "tropical".equals(weather))
                && draw(context, 16, 100) < profile.beachWeight) {
            recipe = choose(pools.get(female ? "beach.women" : "beach"), context, 25, local);
        }
        Outfit outfit = outfits.get(recipe);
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
        return new Look(pieces, colors[paletteIndex], outfit.hem, head, outfit.flags, extra, slim);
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
            pieces.add(role == QUARTERMASTER ? "logistics" : role == MEDICAL ? "medical"
                    : role == ARMORER ? "armory_apron" : uniform.service);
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
        String palette = uniform.colors.getOrDefault(weather, uniform.colors.get("temperate"));
        return new Look(pieces, palette, 0, head, flags, "", false);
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

    private static final class Outfit {
        String[] parts, accessories;
        String palette, flags = "";
        int hem, head;
    }

    private static final class Culture {
        String[] colors;
        Map<String, String> tradition;
        int traditionWeight, localWeight, workWeight, beachWeight, accessoryWeight;
    }

    private static final class Uniform {
        String field, light, kit, head, desert, service, crew, winter;
        Map<String, String> colors;
    }

    static final class Look {
        final List<String> pieces;
        final int[] colors;
        final int hem, head;
        final boolean scarf, hoodDown, parka, pack, boot, slim;
        final String key;

        Look(List<String> pieces, String colors, int hem, int head, String flags, String accessory, boolean slim) {
            this.pieces = pieces;
            String[] channels = colors.split(" ");
            this.colors = new int[channels.length];
            for (int i = 0; i < channels.length; i++) this.colors[i] = Integer.parseInt(channels[i], 16);
            this.hem = hem;
            this.head = head;
            this.slim = slim;
            List<String> tokens = Arrays.asList(flags.split(" "));
            scarf = tokens.contains("scarf");
            hoodDown = tokens.contains("hood");
            parka = tokens.contains("parka");
            pack = tokens.contains("pack") || accessory.equals("daypack");
            boot = tokens.contains("boot");
            key = String.join(",", pieces) + "/" + colors + "/" + slim;
        }
    }
}
