package hmggvcmob.military;

import com.google.gson.Gson;
import cpw.mods.fml.common.Loader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static hmggvcmob.military.DistrictPlan.Box;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementDevelopment.Grammar;

/** Standalone block capture using the same parcel entry point as district chunk writes. */
public final class ArchitecturePreview {
    private static final class Frame implements BuildingProgram.Fabric {
        final int width, depth, height = 44;
        final Block[] blocks;
        final byte[] metadata;
        final boolean[] foundation;

        Frame(int width, int depth) {
            this.width = width;
            this.depth = depth;
            blocks = new Block[width * depth * height];
            metadata = new byte[blocks.length];
            foundation = new boolean[width * depth];
        }

        private int index(int x, int y, int z) {
            if (x < 0 || x >= width || z < 0 || z >= depth || y < -1 || y + 1 >= height)
                throw new AssertionError("block outside parcel " + x + " " + y + " " + z);
            return ((y + 1) * depth + z) * width + x;
        }

        @Override public void put(int x, int y, int z, Block block, int meta) {
            if (block == null || meta < 0 || meta > 15) throw new AssertionError("invalid block state");
            int index = index(x, y, z);
            blocks[index] = block == Blocks.air ? null : block;
            metadata[index] = (byte)meta;
        }

        @Override public void foundation(int x, int z, int clearance, Block block, int meta) {
            foundation[z * width + x] = true;
            put(x, 0, z, block, meta);
        }

        @Override public void stock(int x, int y, int z, MilitaryLoot.Role role) {}
        Block block(int x, int y, int z) { return blocks[index(x, y, z)]; }
        int meta(int x, int y, int z) { return metadata[index(x, y, z)]; }
        boolean clear(int x, int y, int z) { return block(x, y, z) == null && block(x, y + 1, z) == null; }
    }

    public static void main(String[] args) throws IOException {
        Loader.injectData("7", "10", "99", "99", "1.7.10", "preview", Paths.get(args[0]).toFile(), Collections.emptyList());
        Bootstrap.func_151354_b();
        Path output = Paths.get(args[0]);
        Files.createDirectories(output);
        List<String> failures = new ArrayList<>();
        List<Object> index = new ArrayList<>();
        long start = System.nanoTime();
        for (Grammar grammar : Grammar.values()) {
            Family[] standard = {HOUSE, APARTMENTS, STORE, TOWN_HALL, FACTORY, BARRACKS, HEADQUARTERS};
            if (grammar == Grammar.BASTION) standard = new Family[]{HEADQUARTERS, AMMUNITION_BUNKER, BARRACKS, FACTORY, BUNKER};
            else if (grammar == Grammar.FRAME) standard = new Family[]{OFFICE, QUARTERMASTER, HEADQUARTERS, FACTORY,
                    WAREHOUSE, BARRACKS, GARAGE};
            for (Family family : standard) {
                for (int variant : new int[]{0, 5}) fixture(output, index, failures, grammar, family, variant, false);
            }
        }
        for (Family family : new Family[]{COTTAGE, TOWNHOUSE, SCHOOL, CLINIC, MARKET, WORKSHOP, FARMHOUSE, BARN, GREENHOUSE,
                COASTAL_HOTEL, WATERFRONT_MARKET, BOATHOUSE, HANGAR, HARDENED_SHELTER, CONTROL_TOWER, GUARD_TOWER,
                COMMAND_TENT, MEDICAL_TENT, COVERED_TRENCH, TRENCH, CHECKPOINT, SALVAGE})
            fixture(output, index, failures, Grammar.BRICK, family, 2, family == SALVAGE);
        write(output.resolve("index.json"), index);
        write(output.resolve("failures.json"), failures);
        System.out.printf("%d parcel previews, %d failures, %.2f seconds including export%n",
                index.size(), failures.size(), (System.nanoTime() - start) / 1.0e9);
        if (!failures.isEmpty()) throw new AssertionError(failures);
    }

    private static void fixture(Path output, List<Object> index, List<String> failures, Grammar grammar, Family family,
                                int variant, boolean abandoned) throws IOException {
        int[] dims = BuildingProgram.dimensions(family, family.aircraft() ? 2 : variant == 0 ? 1 : 2);
        if (family == GUARD_TOWER || family == CONTROL_TOWER) dims = new int[]{9, 9};
        int w = dims[0], d = dims[1];
        Frame full = new Frame(w, d);
        DistrictPlan plan = plan(grammar, abandoned, DistrictPlan.VERSION);
        DistrictPlan.Area area = new DistrictPlan.Area(new Box(0, 0, w, d), SettlementDevelopment.District.CIVIC, -1, 0);
        DistrictPlan.Piece piece = new DistrictPlan.Piece(DistrictPlan.Use.BUILDING, area.box, family, 0, variant, 1, true,
                family == TOWNHOUSE);
        ParcelDesign design = DistrictBlocks.design(plan, area, piece, full);
        design.build(area.box, true);
        String id = grammar.name().toLowerCase(java.util.Locale.ROOT) + "-" + family.id() + "-" + variant;
        validate(id, full, family, failures);

        Frame sliced = new Frame(w, d);
        for (int z = d - 1; z >= 0; z -= 8) for (int x = w - 1; x >= 0; x -= 8) {
            DistrictBlocks.design(plan, area, piece, sliced).build(new Box(x - 7, z - 7, 8, 8), true);
        }
        if (!(Arrays.equals(full.blocks, sliced.blocks) && Arrays.equals(full.metadata, sliced.metadata)
                && Arrays.equals(full.foundation, sliced.foundation))) failures.add(id + " differs when generated as slices");
        int[] stairTurn = {2, 3, 1, 0};
        for (int turn = 1; turn < 4; turn++) {
            Frame rotated = new Frame(w, d);
            DistrictPlan rotatedPlan = plan(grammar, abandoned, DistrictPlan.VERSION, turn);
            DistrictBlocks.design(rotatedPlan, area, piece, rotated).build(area.box, true);
            if (!Arrays.equals(full.blocks, rotated.blocks)) failures.add(id + " rotation changes block types");
            for (int cell = 0; cell < full.blocks.length; cell++) {
                Block block = full.blocks[cell];
                int meta = full.metadata[cell];
                int expected = meta;
                if (block instanceof BlockStairs) {
                    for (int repeat = 0; repeat < turn; repeat++) expected = stairTurn[expected & 3] | expected & 12;
                } else if (block instanceof ArchitectureFurniture || block == MilitaryMaterials.LOCKER || block == Blocks.bed) {
                    expected = (meta + turn & 3) | meta & 12;
                }
                if (rotated.metadata[cell] != expected) {
                    failures.add(id + " metadata rotation at block index " + cell);
                    break;
                }
            }
        }
        DistrictPlan restored = new DistrictPlan(plan.save());
        if (restored.version != DistrictPlan.VERSION || restored.grammar != grammar) failures.add(id + " lost the saved grammar");
        if (grammar == Grammar.BRICK && !(DistrictBlocks.design(plan(grammar, abandoned, 5), area, piece, null) instanceof BuildingProgram))
            failures.add(id + " older plan selected a new renderer");

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("grammar", grammar.name());
        row.put("family", family.name());
        row.put("variant", variant);
        row.put("size", new int[]{w, full.height, d});
        Map<String, Object> manifest = new LinkedHashMap<>(row);
        index.add(manifest);
        Map<String, Integer> palette = new LinkedHashMap<>();
        List<Object> states = new ArrayList<>();
        int[] voxels = new int[full.blocks.length];
        for (int cell = 0; cell < full.blocks.length; cell++) {
            Block block = full.blocks[cell];
            if (block == null) continue;
            String name = Block.blockRegistry.getNameForObject(block);
            if (name == null || "minecraft:air".equals(name)) name = block.getUnlocalizedName();
            int meta = full.metadata[cell];
            String key = name + "#" + meta;
            Integer code = palette.get(key);
            if (code == null) {
                Map<String, Object> state = new LinkedHashMap<>();
                state.put("block", name);
                state.put("meta", meta);
                state.put("legacyId", Block.getIdFromBlock(block));
                if (block instanceof ArchitectureFurniture) state.put("boxes", ((ArchitectureFurniture)block).boxes(meta));
                if (block instanceof BlockStairs) state.put("stairs", true);
                states.add(state);
                code = states.size();
                palette.put(key, code);
            }
            voxels[cell] = code;
        }
        row.put("states", states);
        row.put("blocks", voxels);
        write(output.resolve(id + ".json"), row);
    }

    private static DistrictPlan plan(Grammar grammar, boolean abandoned, int version) {
        return plan(grammar, abandoned, version, 0);
    }

    private static DistrictPlan plan(Grammar grammar, boolean abandoned, int version, int turn) {
        NBTTagCompound tags = new NBTTagCompound();
        String archetype = abandoned ? "SALVAGE_YARD" : "MARKET_TOWN";
        tags.setInteger("Version", version);
        tags.setString("Grammar", grammar.name());
        tags.setString("Zone", "INTERIOR");
        tags.setString("Archetype", archetype);
        tags.setString("Requested", archetype);
        tags.setIntArray("Settings", new int[]{0, 0, turn, 8, 2, 2, 2, 100, 100, 64});
        tags.setInteger("Special", -1);
        NBTTagList areas = new NBTTagList();
        areas.appendTag(new DistrictPlan.Area(new Box(0, 0, 32, 32), SettlementDevelopment.District.CIVIC, -1, 0).save());
        tags.setTag("Districts", areas);
        return new DistrictPlan(tags);
    }

    private static void validate(String id, Frame f, Family family, List<String> failures) {
        if (family == TRENCH || family == COVERED_TRENCH) {
            for (int z = 1; z < f.depth; z++) {
                int lane = f.width / 2 + (z < f.depth / 3 ? 0 : z < f.depth * 2 / 3 ? 1 : -1);
                if (!f.clear(lane, 0, z) || f.block(lane, -1, z) == null) failures.add(id + " obstructed trench");
            }
            return;
        }
        int mid = f.width / 2;
        int y = f.block(mid, 1, 0) instanceof BlockStairs ? 2 : 1;
        for (int z = 0; z < Math.min(4, f.depth); z++) {
            if (!f.clear(mid, y, z) || f.block(mid, y - 1, z) == null) failures.add(id + " obstructed entrance");
        }
        if (family == HANGAR || family == HARDENED_SHELTER) {
            int opening = Math.min(22, f.width - 4);
            int left = (f.width - opening + 1) / 2;
            for (int x = left; x < left + opening; x++) for (int z = 0; z <= f.depth - 3; z++) {
                for (int rise = 1; rise <= 9; rise++) if (f.block(x, rise, z) != null) {
                    failures.add(id + " blocked aircraft clearance at " + x + "," + rise + "," + z);
                    return;
                }
            }
        }
        for (int z = 0; z < f.depth; z++) for (int x = 0; x < f.width; x++) for (int level = 1; level < 30; level++) {
            Block block = f.block(x, level, z);
            if (block instanceof ArchitectureFurniture || block == Blocks.bed) {
                int approach = x + (x < mid ? 1 : -1);
                if (!f.clear(approach, level, z) || f.block(approach, level - 1, z) == null)
                    failures.add(id + " inaccessible furnishing");
            }
            if (block == Blocks.bed) {
                boolean head = (f.meta(x, level, z) & 8) != 0;
                int paired = z + (head ? -1 : 1);
                if (f.block(x, level, paired) != Blocks.bed || (f.meta(x, level, z) ^ f.meta(x, level, paired)) != 8)
                    failures.add(id + " bed halves do not align");
            }
            if (x != mid - 2 || !(block instanceof BlockStairs) || block == ArchitectureMaterials.ROOF_STAIRS
                    || z < 2 || z + 1 >= f.depth) continue;
            if (!f.clear(x, level + 1, z) || f.meta(x, level, z) != 2) failures.add(id + " stair headroom or orientation");
            if (!(f.block(x, level + 1, z + 1) instanceof BlockStairs)
                    && (!f.clear(x, level + 1, z + 1) || f.block(x, level, z + 1) == null))
                failures.add(id + " blocked stair landing");
        }
    }

    private static void write(Path path, Object value) throws IOException {
        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            new Gson().toJson(value, writer);
        }
    }
}
