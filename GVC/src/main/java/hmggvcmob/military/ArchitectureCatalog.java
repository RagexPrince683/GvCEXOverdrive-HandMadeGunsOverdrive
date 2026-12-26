package hmggvcmob.military;

import com.google.gson.Gson;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** Shared model contract. No registry, client, world or Forge initialization. */
final class ArchitectureCatalog {
    static final String RESOURCE = "/assets/gvcmob/architecture/catalog.json";
    static final ArchitectureCatalog INSTANCE = load();

    static final class Finish {
        String texture, substance;
        boolean cutout;
    }

    static final class Mesh {
        final float[][] parts;
        final float[] limits = {1, 1, 1, 0, 0, 0};
        Mesh(List<int[]> boxes) {
            parts = new float[boxes.size()][8];
            for (int i = 0; i < boxes.size(); i++) {
                int[] data = boxes.get(i);
                for (int j = 0; j < 8; j++) parts[i][j] = j < 6 ? data[j] / 16F : data[j];
                for (int j = 0; j < 3; j++) {
                    limits[j] = Math.min(limits[j], parts[i][j]);
                    limits[j + 3] = Math.max(limits[j + 3], parts[i][j + 3]);
                }
            }
        }
    }

    static final class Family {
        String id, shape, category, connection, trim, placement, render;
        String[] materials;
        int opacity;
        boolean functional;
        int[][][] models, arms;
        boolean stock() { return shape.equals("stock"); }
        int material(int meta) {
            int index = stock() ? meta : meta >> 2;
            return index >= 0 && index < materials.length ? index : 0;
        }
        int pose(int meta) { return stock() ? 0 : meta & 3; }
        int item(int index) { return stock() ? index : index << 2; }
        Mesh[][] bake() {
            Mesh[][] meshes = new Mesh[4][arms == null ? 1 : 16];
            for (int turn = 0; turn < 4; turn++) for (int mask = 0; mask < meshes[turn].length; mask++) {
                List<int[]> boxes = new ArrayList<>();
                for (int[] box : models[turn]) boxes.add(box);
                for (int side = 0; side < 4; side++) {
                    if ((mask & 1 << side) != 0) for (int[] box : arms[side]) boxes.add(box);
                }
                meshes[turn][mask] = new Mesh(boxes);
            }
            return meshes;
        }

        int rotate(int meta, int turn) {
            if (stock()) return meta;
            if (functional) return meta ^ (turn & 1);
            return meta & 12 | (meta + turn) & 3;
        }
    }

    int schema;
    Family[] families;
    Map<String, Finish> material;
    Map<String, Map<String, String>> palettes;
    private transient Map<String, Family> shapes;
    private transient Map<String, Integer> indices;

    private static ArchitectureCatalog load() {
        try (InputStream input = ArchitectureCatalog.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IllegalStateException("Missing " + RESOURCE);
            ArchitectureCatalog table = new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8),
                    ArchitectureCatalog.class);
            if (table.schema != 1 || table.material.size() > 64) throw new IllegalStateException("Unsupported architecture catalog");
            table.shapes = new LinkedHashMap<>();
            table.indices = new LinkedHashMap<>();
            for (String id : table.material.keySet()) table.indices.put(id, table.indices.size());
            for (Family family : table.families) {
                if (!family.stock() && table.shapes.put(family.shape, family) != null)
                    throw new IllegalStateException("Duplicate shape " + family.shape);
            }
            return table;
        } catch (java.io.IOException error) {
            throw new IllegalStateException(RESOURCE, error);
        }
    }

    long excluding(String[] ids) {
        long mask = 0;
        for (String id : ids) {
            Integer bit = indices.get(id.trim());
            if (bit != null) mask |= 1L << bit;
        }
        return mask;
    }

    boolean available(String key, long excluded) {
        return (excluded & 1L << indices.get(key)) == 0;
    }

    static final class State {
        final Family family;
        final int meta;
        State(Family family, int meta) { this.family = family; this.meta = meta; }
    }

    /** Resolve material intent once per design; columns share these immutable states. */
    static final class Kit {
        final State wall, footing, frame, display, curtain, sill, cornice, post, beam, bracket, shutter, rail;
        final State[] slope, hip, valley, ridge, eave, sweep, low, monitor, barrel;
        final State deck, lintel, louver, screen, awning, lining, paving, parapet, roller, door;

        Kit(String name, long omitted) {
            Map<String, String> roles = INSTANCE.palettes.get(name);
            if (roles == null) throw new IllegalArgumentException("Missing architecture palette " + name);
            String stone = roles.get("foundation"), wood = roles.get("wood"), metal = roles.get("metal");
            String window = roles.get("frame"), roof = roles.get("roof");
            roller = open("roller", metal, omitted);
            door = open("door", window, omitted);
            wall = INSTANCE.resolve("stock", roles.get("structural_wall"), 0, omitted);
            footing = INSTANCE.resolve("stock", stone, 0, omitted);
            frame = INSTANCE.resolve("window", window, 0, omitted);
            display = INSTANCE.resolve("display", window, 0, omitted);
            curtain = INSTANCE.resolve("curtain", window, 0, omitted);
            sill = INSTANCE.resolve("sill", stone, 0, omitted);
            cornice = INSTANCE.resolve("cornice", stone, 0, omitted);
            post = INSTANCE.resolve("edge_post", wood, 0, omitted);
            beam = INSTANCE.resolve("beam", wood, 0, omitted);
            bracket = INSTANCE.resolve("bracket", wood, 0, omitted);
            shutter = INSTANCE.resolve("shutter", wood, 0, omitted);
            rail = INSTANCE.resolve("rail", metal, 0, omitted);
            deck = INSTANCE.resolve("roof_plate", roof, 0, omitted);
            lintel = INSTANCE.resolve("lintel", stone, 0, omitted);
            louver = INSTANCE.resolve("louver", metal, 0, omitted);
            screen = INSTANCE.resolve("screen", wood, 0, omitted);
            awning = INSTANCE.resolve("canopy", wood, 0, omitted);
            lining = INSTANCE.resolve("lining", roles.get("interior"), 0, omitted);
            paving = INSTANCE.resolve("paver", roles.get("street"), 0, omitted);
            parapet = INSTANCE.resolve("parapet", stone, 0, omitted);
            slope = turns("slope", roof, omitted);
            hip = turns("hip", roof, omitted);
            valley = turns("inside_corner", roof, omitted);
            ridge = turns("ridge", roof, omitted);
            eave = turns("eave", roof, omitted);
            sweep = turns("swept", roof, omitted);
            low = turns("low_pitch", roof, omitted);
            monitor = turns("seam", metal, omitted);
            barrel = turns("barrel_rib", roof, omitted);
        }

        private static State open(String shape, String finish, long omitted) {
            State state = INSTANCE.resolve(shape, finish, 0, omitted);
            return state == null ? null : new State(state.family, state.meta | 2);
        }

        private static State[] turns(String shape, String material, long excluded) {
            State[] result = new State[4];
            for (int i = 0; i < 4; i++) result[i] = INSTANCE.resolve(shape, material, i, excluded);
            return result;
        }
    }

    State resolve(String shape, String finish, int turn, long excluded) {
        Family family = shapes.get(shape);
        if (shape.equals("stock")) {
            for (Family group : families) {
                if (!group.stock()) continue;
                for (int i = 0; i < group.materials.length; i++) {
                    if (group.materials[i].equals(finish) && available(finish, excluded)) return new State(group, i);
                }
            }
            return null;
        }
        if (family == null) throw new IllegalArgumentException("Unknown shape " + shape);
        int fallback = -1;
        for (int i = 0; i < family.materials.length; i++) {
            String candidate = family.materials[i];
            if (!available(candidate, excluded)) continue;
            if (fallback < 0) fallback = i;
            if (candidate.equals(finish)) {
                fallback = i;
                break;
            }
        }
        return fallback < 0 ? null : new State(family, family.rotate(family.item(fallback), turn));
    }
}
