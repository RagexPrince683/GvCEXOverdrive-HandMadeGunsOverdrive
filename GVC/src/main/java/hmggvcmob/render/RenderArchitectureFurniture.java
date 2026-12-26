package hmggvcmob.render;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;
import hmggvcmob.military.ArchitectureFurniture;
import hmggvcmob.military.ArchitecturePart;
import hmggvcmob.military.ArchitecturalMesh;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/** Bakes furniture parts into ordinary chunk geometry. */
public final class RenderArchitectureFurniture implements ISimpleBlockRenderingHandler {
    private final int id = RenderingRegistry.getNextAvailableRenderId();

    public static void register() {
        RenderArchitectureFurniture renderer = new RenderArchitectureFurniture();
        ArchitectureFurniture.setRenderId(renderer.id);
        ArchitecturePart.setRenderId(renderer.id);
        RenderingRegistry.registerBlockHandler(renderer);
    }

    @Override public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int model, RenderBlocks renderer) {
        ArchitecturalMesh furniture = (ArchitecturalMesh) block;
        int metadata = world.getBlockMetadata(x, y, z);
        boolean heldOverride = renderer.hasOverrideBlockTexture();
        boolean all = renderer.renderAllFaces;
        renderer.renderAllFaces = true;
        try {
            for (float[] part : furniture.boxes(world, x, y, z, metadata)) {
                bounds(renderer, part);
                if (!heldOverride) renderer.setOverrideBlockTexture(furniture.icon(metadata, (int) part[6]));
                renderer.renderStandardBlock(block, x, y, z);
            }
        } finally {
            if (!heldOverride) renderer.clearOverrideBlockTexture();
            renderer.renderAllFaces = all;
            renderer.setRenderBounds(0, 0, 0, 1, 1, 1);
        }
        return true;
    }

    @Override public void renderInventoryBlock(Block block, int metadata, int model, RenderBlocks renderer) {
        ArchitecturalMesh furniture = (ArchitecturalMesh) block;
        Tessellator mesh = Tessellator.instance;
        mesh.startDrawingQuads();
        for (float[] part : furniture.boxes(null, 0, 0, 0, metadata)) {
            bounds(renderer, part);
            IIcon icon = furniture.icon(metadata, (int) part[6]);
            mesh.setNormal(0, -1, 0);
            renderer.renderFaceYNeg(block, -.5, -.5, -.5, icon);
            mesh.setNormal(0, 1, 0);
            renderer.renderFaceYPos(block, -.5, -.5, -.5, icon);
            mesh.setNormal(0, 0, -1);
            renderer.renderFaceZNeg(block, -.5, -.5, -.5, icon);
            mesh.setNormal(0, 0, 1);
            renderer.renderFaceZPos(block, -.5, -.5, -.5, icon);
            mesh.setNormal(-1, 0, 0);
            renderer.renderFaceXNeg(block, -.5, -.5, -.5, icon);
            mesh.setNormal(1, 0, 0);
            renderer.renderFaceXPos(block, -.5, -.5, -.5, icon);
        }
        mesh.draw();
        renderer.setRenderBounds(0, 0, 0, 1, 1, 1);
    }

    private static void bounds(RenderBlocks renderer, float[] p) {
        renderer.setRenderBounds(p[0], p[1], p[2], p[3], p[4], p[5]);
    }

    @Override public boolean shouldRender3DInInventory(int model) { return true; }
    @Override public int getRenderId() { return id; }
}
