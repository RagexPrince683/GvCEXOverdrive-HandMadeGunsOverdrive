package hmggvcmob.military;

import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/** World is null for inventory poses. */
public interface ArchitecturalMesh {
    float[][] boxes(IBlockAccess world, int x, int y, int z, int metadata);
    IIcon icon(int metadata, int layer);
}
