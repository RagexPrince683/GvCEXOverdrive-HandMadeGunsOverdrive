package hmggvcmob.military;

import com.google.gson.Gson;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The outfit index is part of the saved field appearance. Append entries without changing old indices. */
public final class FieldWardrobes {
    private static final String CLIMATES = "TCAWMN";
    private static final Map<String, List<Outfit>> FACTIONS = new LinkedHashMap<>();
    private static final Outfit[] OUTFITS = load();

    private FieldWardrobes() {}

    public static Outfit outfit(int index) { return OUTFITS[index]; }
    static int count() { return OUTFITS.length; }

    static Outfit choose(String faction, int context, int role, int rank, int personal) {
        List<Outfit> wardrobe = FACTIONS.getOrDefault(faction, FACTIONS.get("independent"));
        String assignment = assignment(role, rank);
        char climate = CLIMATES.charAt(Math.min(NpcAppearance.climate(context), CLIMATES.length() - 1));
        boolean issued = NpcAppearance.draw(context, 201, 100) >= personal;
        int weight = 0;
        for (Outfit look : wardrobe) weight += look.weight(context, assignment, climate, issued);
        if (weight == 0) throw new IllegalStateException("No field wardrobe for " + faction + "/" + assignment + "/" + climate);
        int choice = NpcAppearance.draw(context, 202, weight);
        for (Outfit look : wardrobe) {
            choice -= look.weight(context, assignment, climate, issued);
            if (choice < 0) return look;
        }
        throw new IllegalStateException("Invalid field wardrobe weights for " + faction);
    }

    static boolean matches(int index, String faction, int role, int rank) {
        Outfit look = outfit(index);
        String culture = FACTIONS.containsKey(faction) ? faction : "independent";
        return look.factions.contains(culture) && look.assignment.equals(assignment(role, rank));
    }

    private static String assignment(int role, int rank) {
        if (role == 4) return "crew";
        return rank > 0 || role == 1 ? "officer" : "field";
    }

    private static Outfit[] load() {
        InputStream stream = FieldWardrobes.class.getResourceAsStream("/assets/gvcmob/appearance/field-outfits.json");
        if (stream == null) throw new IllegalStateException("Missing GVCO field wardrobe");
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Outfit[] outfits = new Gson().fromJson(reader, Outfit[].class);
            if (outfits.length > 128) throw new IllegalStateException("Field wardrobe exceeds its save format");
            for (int i = 0; i < outfits.length; i++) {
                Outfit look = outfits[i];
                look.id = i;
                for (String faction : look.factions) FACTIONS.computeIfAbsent(faction, key -> new ArrayList<>()).add(look);
            }
            return outfits;
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Could not close the GVCO field wardrobe", failure);
        }
    }

    public static final class Outfit {
        public String name, assignment, climates, kind, flags, footwear;
        public List<String> pieces, factions;
        public List<FieldAppearance.Hat> hats;
        public FieldAppearance.Kit issuedKit;
        public int hem;
        private int place = -1;
        private int id;

        public int id() { return id; }

        private int weight(int context, String role, char climate, boolean issued) {
            if (!assignment.equals(role) || climates.indexOf(climate) < 0
                    || place >= 0 && NpcAppearance.place(context) != place) return 0;
            int preference = issued && ("issued".equals(kind) || "ceremonial".equals(kind)) ? 3 : 1;
            return place < 0 ? preference : preference * 4;
        }
    }
}
