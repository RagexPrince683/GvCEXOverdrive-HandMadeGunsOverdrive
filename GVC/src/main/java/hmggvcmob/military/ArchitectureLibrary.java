package hmggvcmob.military;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpw.mods.fml.common.Loader;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static hmggvcmob.military.DistrictPlan.Box;
import static hmggvcmob.military.DistrictPlan.Piece;

/** Native material and placement cache for immutable Architecture v1 revisions. */
final class ArchitectureLibrary {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int NO_FOOTING = -128;
    private static final Logger LOG = LogManager.getLogger("GVCO architecture");
    private static Map<String, Asset> assets;

    private ArchitectureLibrary() {}

    static Asset get(Piece piece) {
        if (piece.architecture.isEmpty()) return null;
        Asset asset = assets().get(piece.architecture + "@" + piece.revision);
        return asset != null && asset.digest.equals(piece.architectureDigest) && asset.fits(piece) ? asset : null;
    }

    static Asset revision(String id, int revision) {
        return assets().get(id + "@" + revision);
    }

    static void select(DistrictPlan plan, Piece piece) {
        if (plan.version < DistrictPlan.LIBRARY_ARCHITECTURE || piece.family.parking()
                || plan.requested == SettlementArchetype.SALVAGE_YARD) return;
        Asset best = null;
        int score = Integer.MIN_VALUE;
        for (Asset asset : assets().values()) {
            if (!asset.latest || !asset.selectable || !asset.fits(piece)
                    || !asset.faction.equals("*") && !asset.faction.equals(plan.homeland)) continue;
            int priority = (asset.faction.equals("*") ? 0 : 1 << 24)
                    + (asset.joined == piece.joined ? 1 << 20 : 0)
                    + asset.width * asset.depth * 256
                    + ((asset.id.hashCode() ^ piece.variant * 0x9e3779b9) >>> 24);
            if (priority > score || priority == score && asset.revision > best.revision) {
                best = asset;
                score = priority;
            }
        }
        if (best != null) best.pin(piece);
    }

    private static Map<String, Asset> assets() {
        if (assets == null) {
            String override = System.getProperty("gvco.architecture.path");
            java.io.File config = Loader.instance().getConfigDir();
            Path root = override != null ? Paths.get(override) : config == null
                    ? Paths.get("config", "gvco-architecture") : config.toPath().resolve("gvco-architecture");
            assets = readDirectory(root);
        }
        return assets;
    }

    private static Map<String, Asset> readDirectory(Path root) {
        Map<String, Asset> loaded = new LinkedHashMap<>();
        if (!Files.isDirectory(root)) return loaded;
        try (DirectoryStream<Path> paths = Files.newDirectoryStream(root, "*.gvca.json.gz")) {
            java.util.List<Path> files = new java.util.ArrayList<>();
            for (Path file : paths) {
                if (files.size() == 512) throw new IOException("more than 512 revisions in " + root);
                files.add(file);
            }
            files.sort(Comparator.comparing(Path::getFileName));
            for (Path file : files) {
                try {
                    Asset asset = read(file);
                    require(file.getFileName().toString().equals(asset.id + "@" + asset.revision + ".gvca.json.gz"),
                            "filename must match asset id and revision");
                    loaded.put(asset.id + "@" + asset.revision, asset);
                } catch (IOException | RuntimeException invalid) {
                    LOG.warn("Rejected {}: {}", file, invalid.getMessage());
                }
            }
        } catch (IOException invalid) {
            LOG.warn(invalid.getMessage());
        }
        Map<String, Asset> latest = new HashMap<>();
        for (Asset asset : loaded.values()) {
            Asset previous = latest.get(asset.id);
            if (previous != null && previous.revision > asset.revision) continue;
            if (previous != null) previous.latest = false;
            latest.put(asset.id, asset);
            asset.latest = true;
        }
        LOG.info("Loaded {} architecture revisions from {}", loaded.size(), root);
        return loaded;
    }

    static Asset read(Path file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream input = new GZIPInputStream(Files.newInputStream(file))) {
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) {
                require(out.size() + count <= MAX_BYTES, "architecture payload exceeds 4 MiB");
                out.write(buffer, 0, count);
            }
        }
        byte[] bytes = out.toByteArray();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder digest = new StringBuilder(64);
            for (byte value : hash) {
                digest.append(Character.forDigit((value & 255) >>> 4, 16));
                digest.append(Character.forDigit(value & 15, 16));
            }
            return new Asset(new JsonParser().parse(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject(), digest.toString());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    private static int number(JsonElement value, int min, int max) {
        require(value.getAsJsonPrimitive().isNumber() && value.getAsString().matches("-?[0-9]+"), "expected an integer");
        int number = Integer.parseInt(value.getAsString());
        require(number >= min && number <= max, "integer out of range: " + number);
        return number;
    }

    static final class Asset {
        final String id, digest, faction;
        final ModularBuildings.Family family;
        final int revision, width, depth, height, housing, low, cut, fill, footprint;
        final boolean selectable, joined;
        private boolean latest;
        final String foundationMode;
        final Column[] columns;
        final State[] palette;
        final Map<String, int[]> sockets = new HashMap<>();
        final Map<Integer, MilitaryLoot.Role> loot = new HashMap<>();

        Asset(JsonObject document, String digest) {
            require(number(document.get("schema"), 1, 1) == 1 && "forge-1.7.10".equals(document.get("target").getAsString()),
                    "unsupported architecture schema or target");
            this.digest = digest;
            id = document.get("id").getAsString();
            require(id.matches("[a-z0-9][a-z0-9_.-]{1,95}"), "invalid asset id");
            revision = number(document.get("revision"), 1, Integer.MAX_VALUE);
            JsonObject profile = document.getAsJsonObject("profile");
            family = ModularBuildings.Family.valueOf(profile.get("family").getAsString());
            faction = profile.get("faction").getAsString();
            selectable = profile.get("selectable").getAsBoolean();
            joined = profile.get("joined").getAsBoolean();
            housing = number(profile.get("housing"), 0, 72);
            JsonArray size = document.getAsJsonArray("size");
            width = number(size.get(0), 5, 64);
            height = number(size.get(1), 3, 160);
            depth = number(size.get(2), 5, 64);
            low = number(document.get("min_y"), -16, 0);
            require(width * depth * (height - low) <= 262144, "architecture envelope too large");
            JsonObject footing = document.getAsJsonObject("foundation");
            foundationMode = footing.get("mode").getAsString();
            require(Arrays.asList("cut_fill", "retained", "stepped").contains(foundationMode), "unknown foundation mode");
            cut = number(footing.get("cut"), 0, 24);
            fill = number(footing.get("fill"), 0, 24);

            JsonArray states = document.getAsJsonArray("palette");
            require(states.size() >= 2 && states.size() <= 4096, "invalid native palette");
            palette = new State[states.size()];
            for (int i = 0; i < states.size(); i++) palette[i] = new State(states.get(i).getAsJsonObject());
            require(palette[0].block == Blocks.air, "palette index zero must be air");
            for (int i = 1; i < palette.length; i++) require(palette[i].block != Blocks.air, "air must use palette index zero");

            columns = new Column[width * depth];
            int count = 0;
            for (JsonElement item : document.getAsJsonArray("columns")) {
                JsonArray row = item.getAsJsonArray();
                int i = index(row);
                require(columns[i] == null, "duplicate work column");
                int y = row.get(2).isJsonNull() ? NO_FOOTING : number(row.get(2), low, height - 1);
                JsonArray entries = row.get(3).getAsJsonArray();
                require(entries.size() > 0, "work column without any writes");
                int[] runs = new int[entries.size()];
                int last = low;
                for (int n = 0; n < entries.size(); n++) {
                    JsonArray run = entries.get(n).getAsJsonArray();
                    int start = number(run.get(0), last, height - 1);
                    int end = start + number(run.get(1), 1, height - start);
                    int state = number(run.get(2), 0, palette.length - 1);
                    runs[n] = ((start - low) << 20) | ((end - start) << 12) | state;
                    last = end;
                }
                Column column = new Column(y, runs);
                require(y == NO_FOOTING || column.state(y, low) > 0, "foundation must have a solid cap");
                columns[i] = column;
                count++;
            }
            require(count > 0, "empty work mask");
            footprint = count;

            for (JsonElement item : document.getAsJsonArray("sockets")) {
                JsonObject socket = item.getAsJsonObject();
                JsonArray at = socket.getAsJsonArray("at");
                int[] point = {number(at.get(0), 0, width - 1), number(at.get(1), low + 1, height - 2),
                        number(at.get(2), 0, depth - 1)};
                String kind = socket.get("kind").getAsString();
                if ("loot".equals(kind)) {
                    require(clear(point) && loot.put(packed(point), MilitaryLoot.Role.valueOf(socket.get("role").getAsString())) == null,
                            "invalid or duplicate loot socket");
                } else if (Arrays.asList("entry", "npc", "trader").contains(kind)) {
                    require(clear(point) && sockets.put(kind, point) == null, "invalid or duplicate " + kind + " socket");
                }
            }
            require(Arrays.equals(sockets.get("entry"), new int[]{width / 2, 1, 0}), "front connection must meet the centered GVCO threshold");
            require(!family.residential() && !family.guard() || sockets.containsKey("npc"), "missing NPC socket");
            require(family.service().isEmpty() || sockets.containsKey("trader"), "missing trader socket");
        }

        private int index(JsonArray point) {
            return number(point.get(0), 0, width - 1) + width * number(point.get(1), 0, depth - 1);
        }

        private int packed(int[] p) { return (p[2] * width + p[0]) * (height - low) + p[1] - low; }

        private boolean clear(int[] point) {
            Column c = columns[point[2] * width + point[0]];
            return c != null && c.state(point[1] - 1, low) > 0 && c.state(point[1], low) == 0 && c.state(point[1] + 1, low) == 0;
        }

        boolean fits(Piece p) { return p.family == family && p.width() >= width && p.depth() >= depth; }
        int paletteSize() { return palette.length; }
        int offset(Piece p) { return p.width() / 2 - width / 2; }

        void pin(Piece p) {
            p.architecture = id;
            p.revision = revision;
            p.architectureDigest = digest;
        }

        Column column(Piece p, int u, int v) {
            int dx = u - p.u(0, 0), dz = v - p.v(0, 0);
            int x = MilitarySiteLayout.rotateX(dx, dz, -p.face & 3) - offset(p);
            int z = MilitarySiteLayout.rotateZ(dx, dz, -p.face & 3);
            return x < 0 || z < 0 || x >= width || z >= depth ? null : columns[z * width + x];
        }

        int[] station(DistrictPlan plan, Piece piece, String kind) {
            int[] p = sockets.get(kind);
            return p == null ? piece.point(plan, piece.width() / 2, piece.elevation + 1, 2)
                    : piece.point(plan, p[0] + offset(piece), piece.elevation + p[1], p[2]);
        }

        ParcelDesign design(Piece piece, int turn, BuildingProgram.Fabric sink) {
            return new ParcelDesign() {
                @Override public int height() { return height - 1; }
                @Override public int housing() { return housing; }

                @Override public void build(Box clip, boolean objective) {
                    int offset = offset(piece);
                    for (int z = Math.max(0, clip.z); z < Math.min(depth, clip.endZ()); z++) {
                        for (int x = Math.max(0, clip.x - offset); x < Math.min(width, clip.endX() - offset); x++) {
                            Column c = columns[z * width + x];
                            if (c == null || !c.footing()) continue;
                            State cap = palette[c.state(c.foundation, low)];
                            sink.architectureFoundation(x + offset, c.foundation, z, cap.block, cap.metadata[turn], foundationMode);
                        }
                    }
                    for (int z = Math.max(0, clip.z); z < Math.min(depth, clip.endZ()); z++) {
                        for (int x = Math.max(0, clip.x - offset); x < Math.min(width, clip.endX() - offset); x++) {
                            Column c = columns[z * width + x];
                            if (c == null) continue;
                            for (int run : c.runs) {
                                State state = palette[run & 4095];
                                int y = (run >>> 20) + low, end = y + ((run >>> 12) & 255);
                                for (; y < end; y++) sink.put(x + offset, y, z, state.block, state.metadata[turn]);
                            }
                        }
                    }
                    for (Map.Entry<Integer, MilitaryLoot.Role> entry : loot.entrySet()) {
                        int index = entry.getKey(), span = height - low;
                        int x = (index / span) % width + offset, y = index % span + low, z = index / span / width;
                        if (clip.contains(x, z)) sink.stock(x, y, z, entry.getValue());
                    }
                }
            };
        }
    }

    static final class Column {
        final int foundation;
        final int[] runs;

        Column(int foundation, int[] runs) { this.foundation = foundation; this.runs = runs; }
        boolean footing() { return foundation != NO_FOOTING; }
        int bottom(int low) { return (runs[0] >>> 20) + low; }

        int state(int y, int low) {
            for (int run : runs) {
                int start = (run >>> 20) + low;
                if (y < start) return -1;
                if (y < start + ((run >>> 12) & 255)) return run & 4095;
            }
            return -1;
        }
    }

    private static final class State {
        final Block block;
        final int[] metadata = new int[4];

        State(JsonObject row) {
            String name = row.get("block").getAsString();
            block = (Block) Block.blockRegistry.getObject(name);
            require(block != null && name.equals(Block.blockRegistry.getNameForObject(block)), "unknown native block " + name);
            JsonArray values = row.getAsJsonArray("meta");
            require(values.size() == 4, "expected four metadata rotations");
            for (int turn = 0; turn < 4; turn++) {
                metadata[turn] = number(values.get(turn), 0, 15);
                require(!block.hasTileEntity(metadata[turn]), "tile blocks require native sockets: " + name);
            }
        }
    }
}
