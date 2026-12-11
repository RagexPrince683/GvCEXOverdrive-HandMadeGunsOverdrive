package hmggvcmob.military.client;

import hmggvcmob.military.FactionStandard;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import org.lwjgl.opengl.GL11;

public final class RenderFactionStandard extends TileEntitySpecialRenderer {
    @Override public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        FactionStandard.StandardTile standard = (FactionStandard.StandardTile)tile;
        FactionInsignia design = FactionInsignia.fromKey(standard.insignia);
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glTranslated(x + .5, y, z + .5);
            GL11.glRotatef(standard.rotation * 90, 0, 1, 0);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            Tessellator mesh = Tessellator.instance;
            mesh.startDrawingQuads();

            double left, bottom, right, top;
            if (standard.style == FactionStandard.FLAG) {
                box(mesh, -.46, 0, -.10, -.26, .12, .10, 0x706C65);
                box(mesh, -.39, .10, -.027, -.33, 1.73, .027, 0x625A4A);
                box(mesh, -.41, 1.70, -.045, -.31, 1.78, .045, 0xC3A36B);
                left = -.33; bottom = 1.07; right = .49; top = 1.55;
            } else if (standard.style == FactionStandard.WALL_FLAG) {
                box(mesh, -.30, .80, -.49, .30, .86, .04, 0x554D41);
                left = -.44; bottom = .34; right = .44; top = .85;
            } else if (standard.style == FactionStandard.BANNER) {
                box(mesh, -.39, 1.15, -.035, .39, 1.20, .035, 0x66533E);
                box(mesh, -.28, .02, -.035, -.24, 1.18, .035, 0x66533E);
                box(mesh, .24, .02, -.035, .28, 1.18, .035, 0x66533E);
                left = -.33; bottom = .08; right = .33; top = 1.18;
            } else {
                box(mesh, -.33, .23, -.035, .33, .91, .035, 0x625A4A);
                left = -.32; bottom = .24; right = .32; top = .90;
            }
            if (standard.custom) {
                box(mesh, left, bottom, -.045, right, top, .045, standard.accent);
                box(mesh, left + .026, bottom + .03, -.047, right - .026, top - .03, .047, standard.color);
                double pixel = Math.min((right - left) / 14, (top - bottom) / 14);
                double markX = (left + right - 11 * pixel) / 2, markY = (top + bottom + 11 * pixel) / 2;
                design.stamp(mesh, markX, markY, .049, pixel, standard.color, standard.accent);
                design.stamp(mesh, markX, markY, -.049, pixel, standard.color, standard.accent);
            }
            mesh.draw();
            if (!standard.custom) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, .1F);
                GL11.glColor4f(1, 1, 1, 1);
                bindTexture(design.standard(standard.style));
                mesh.startDrawingQuads();
                mesh.addVertexWithUV(left, bottom, .041, 0, 1);
                mesh.addVertexWithUV(right, bottom, .041, 1, 1);
                mesh.addVertexWithUV(right, top, .041, 1, 0);
                mesh.addVertexWithUV(left, top, .041, 0, 0);
                mesh.draw();
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void box(Tessellator mesh, double l, double b, double n, double r, double t, double f, int color) {
        mesh.setColorOpaque_I(color);
        face(mesh, l, b, f, r, t, f);
        face(mesh, r, b, n, l, t, n);
        mesh.setColorOpaque_I((color & 0xFCFCFC) * 3 / 4 & 0xFFFFFF);
        face(mesh, l, b, n, l, t, f);
        face(mesh, r, b, f, r, t, n);
        mesh.addVertex(l, t, n);
        mesh.addVertex(l, t, f);
        mesh.addVertex(r, t, f);
        mesh.addVertex(r, t, n);
    }

    private void face(Tessellator mesh, double x, double bottom, double z, double r, double top, double f) {
        mesh.addVertex(x, bottom, z);
        mesh.addVertex(r, bottom, f);
        mesh.addVertex(r, top, f);
        mesh.addVertex(x, top, z);
    }
}
