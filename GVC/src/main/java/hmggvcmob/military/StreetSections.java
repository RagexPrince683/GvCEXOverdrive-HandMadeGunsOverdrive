package hmggvcmob.military;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Compact measured sections, compiled offline from the two district releases. */
final class StreetSections {
    private static final String RESOURCE = "/assets/gvcmob/architecture/street_sections.json";
    static final StreetSections INSTANCE = read();

    private static final class Profile {
        Form form;
        Roof roof;
    }

    private static final class Form {
        int[] frontage_bay_width;
    }

    private static final class Roof {
        int[] eave_projection;
    }

    static final class Section {
        String id, town;
        int[] size, threshold, wall;
        int[][] windows;
        int storey, firstSill, shopRecess;
    }

    private Section[] sections;
    private Map<String, Profile> profiles;

    private static StreetSections read() {
        try (java.io.InputStream in = StreetSections.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IllegalStateException("Missing street sections " + RESOURCE);
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), StreetSections.class);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(RESOURCE, e);
        }
    }

    int pitch(String name, int parcelWidth) {
        int[] bounds = profiles.get(name).form.frontage_bay_width;
        return Math.min(bounds[1], Math.max(bounds[0], (parcelWidth - 2) / 3));
    }

    int eaves(String name) {
        return profiles.get(name).roof.eave_projection[1];
    }

    Section select(int width, int depth, int variant, boolean retail) {
        // Use a stable tie-break among equally close parcels. A narrow household
        // structure can use a Rhine section without importing its commercial fittings.
        Section selected = null;
        int best = Integer.MAX_VALUE;
        for (int offset = 0; offset < sections.length; offset++) {
            Section source = sections[(offset + Math.floorMod(variant, sections.length)) % sections.length];
            int distance = Math.abs(width - source.size[0]) * 3 + Math.abs(depth - source.size[2]);
            if (retail != (source.shopRecess != 0)) distance += 18;
            if (distance < best) {
                best = distance;
                selected = source;
            }
        }
        return selected;
    }
}
