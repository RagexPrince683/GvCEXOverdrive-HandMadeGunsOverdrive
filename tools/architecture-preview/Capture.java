package hmggvcmob.military;

import java.util.*;
import java.io.*;
import net.minecraft.block.Block;
import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.SettlementDevelopment.Grammar;

final class Capture implements BuildingProgram.Fabric {
    final int w, d;
    final int[] cells;
    final List<String> palette = new ArrayList<>();
    final Map<String,Integer> indices = new HashMap<>();

    Capture(int width, int depth) {
        w = width;
        d = depth;
        cells = new int[w * d * 64];
    }

    public void put(int x, int y, int z, Block block, int meta) {
        if (x < 0 || z < 0 || x >= w || z >= d || y < -1 || y >= 63)
            throw new IllegalArgumentException(x + "," + y + "," + z);
        String key = block.name + ":" + meta;
        Integer state = indices.get(key);
        if (state == null) {
            palette.add(key);
            state = palette.size();
            indices.put(key, state);
        }
        cells[((y + 1) * d + z) * w + x] = state;
    }

    public void foundation(int x, int z, int clearance, Block block, int meta) {
        put(x, -1, z, block, meta);
    }

    public void stock(int x, int y, int z, MilitaryLoot.Role role) {}

    public static void main(String[] args) throws Exception {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out))) {
            String line;
            while ((line = in.readLine()) != null) {
                String[] fields = line.split(" ");
                Family family = Family.valueOf(fields[0]);
                int[] size = BuildingProgram.dimensions(family, Integer.parseInt(fields[1]));
                Capture data = new Capture(size[0], size[1]);
                BuildingProgram program = new BuildingProgram(family, data.w, data.d, 0,
                        Integer.parseInt(fields[2]), Boolean.parseBoolean(fields[3]), Grammar.valueOf(fields[4]),
                        fields[5], 2, 2, data, fields[6].equals("-") ? null : fields[6], 0, 0L);
                program.build(new DistrictPlan.Box(0, 0, data.w, data.d), false);
                out.writeInt(data.w);
                out.writeInt(data.d);
                out.writeUTF(String.join(",", data.palette));
                for (int value : data.cells) out.writeShort(value);
            }
        }
    }
}
