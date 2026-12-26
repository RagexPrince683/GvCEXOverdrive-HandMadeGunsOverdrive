package hmggvcmob.military;

import net.minecraft.util.AxisAlignedBB;

/** Plain JVM geometry audit against production collision parts. No client, server, or world. */
public final class Clearance {
    private static int states, crossings;
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        for (ArchitectureCatalog.Family family : ArchitectureCatalog.INSTANCE.families) {
            ArchitectureCatalog.Mesh[][] meshes = family.bake();
            for (int material = 0; material < family.materials.length; material++) {
                for (int pose = 0; pose < (family.stock() ? 1 : 4); pose++) {
                    int meta = family.item(material) | (family.stock() ? 0 : pose);
                    for (int rotation = 0; rotation < 4; rotation++) {
                        int rotated = family.rotate(meta, rotation);
                        require(family.material(rotated) == material && family.rotate(rotated, 4 - rotation) == meta,
                                family.id + " unstable rotation");
                    }
                    for (ArchitectureCatalog.Mesh mesh : meshes[pose]) {
                        states++;
                        for (float[] part : mesh.parts) {
                            for (int k = 0; k < 3; k++) require(part[k] >= 0 && part[k] < part[k+3]
                                    && part[k+3] <= 1, family.id + " invalid volume");
                        }
                        if (!family.functional || family.shape.equals("trapdoor")) continue;
                        check(mesh, pose, .58F, 1.78F, family.id);
                        check(mesh, pose, .60F, 1.80F, family.id);
                    }
                }
            }
        }
        System.out.println(states + " states, " + crossings + " civilian/soldier swept-box cases");
    }

    private static void check(ArchitectureCatalog.Mesh mesh, int pose, float width, float height, String id) {
        double a = .5 - width / 2, b = .5 + width / 2;
        AxisAlignedBB path = (pose & 1) == 0 ? AxisAlignedBB.getBoundingBox(a, 0, -1, b, height, 2)
                : AxisAlignedBB.getBoundingBox(-1, 0, a, 2, height, b);
        boolean blocked = false;
        for (int y = 0; y < 2; y++) for (float[] p : mesh.parts) {
            if (p[7] == 0) continue;
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(p[0], p[1]+y, p[2], p[3], p[4]+y, p[5]);
            if (box.intersectsWith(path)) blocked = true;
        }
        require(blocked == (pose < 2), id + " obstructed open passage or passable closed leaf");
        crossings++;
    }
}
