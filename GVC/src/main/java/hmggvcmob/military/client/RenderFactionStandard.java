package hmggvcmob.military.client;

import hmggvcmob.military.FactionStandard;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import org.lwjgl.opengl.GL11;

public final class RenderFactionStandard extends TileEntitySpecialRenderer {
    @Override public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        FactionStandard.StandardTile standard = (FactionStandard.StandardTile)tile;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT);
        try {
            GL11.glTranslated(x + .5, y, z + .5);
            GL11.glRotatef(standard.rotation * 90, 0, 1, 0);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            Tessellator mesh = Tessellator.instance;
            mesh.startDrawingQuads();
            if (standard.style == 0) flag(mesh, standard);
            else hanging(mesh, standard, standard.style == 2);
            mesh.draw();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void flag(Tessellator mesh, FactionStandard.StandardTile standard) {
        box(mesh, -.46, .04, -.03, -.39, 1.45, .03, 0x68513B);
        cloth(mesh, -.39, .67, .45, 1.37, standard);
        FactionInsignia.of(standard.faction).stamp(mesh, -.24, 1.27, .014, .043, standard.color, standard.accent);
        FactionInsignia.of(standard.faction).stamp(mesh, -.24, 1.27, -.014, .043, standard.color, standard.accent);
    }

    private void hanging(Tessellator mesh, FactionStandard.StandardTile standard, boolean emblem) {
        double base = emblem ? .19 : .08;
        double top = emblem ? .79 : 1.09;
        box(mesh, -.41, top - .02, -.035, .41, top + .035, .035, 0x68513B);
        cloth(mesh, -.36, base, .36, top, standard);
        double scale = emblem ? .036 : .045;
        double crest = top - .15;
        FactionInsignia.of(standard.faction).stamp(mesh, -5.5 * scale, crest, .014, scale, standard.color, standard.accent);
        FactionInsignia.of(standard.faction).stamp(mesh, -5.5 * scale, crest, -.014, scale, standard.color, standard.accent);
    }

    private void cloth(Tessellator mesh, double l, double b, double r, double t, FactionStandard.StandardTile standard) {
        box(mesh, l, b, -.01, r, t, .01, standard.accent);
        box(mesh, l + .027, b + .037, -.012, r - .027, t - .037, .012, standard.color);
    }

    private void box(Tessellator mesh, double l, double b, double n, double r, double t, double f, int color) {
        mesh.setColorOpaque_I(color);
        face(mesh, l, b, f, r, t, f);
        face(mesh, r, b, n, l, t, n);
        face(mesh, l, b, n, l, t, f);
        face(mesh, r, b, f, r, t, n);
    }

    private void face(Tessellator mesh, double x, double bottom, double z, double r, double top, double f) {
        mesh.addVertex(x, bottom, z);
        mesh.addVertex(r, bottom, f);
        mesh.addVertex(r, top, f);
        mesh.addVertex(x, top, z);
    }
}
