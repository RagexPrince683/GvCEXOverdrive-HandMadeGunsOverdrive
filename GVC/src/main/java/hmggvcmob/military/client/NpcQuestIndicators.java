package hmggvcmob.military.client;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderLivingEvent;
import org.lwjgl.opengl.GL11;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** Viewer-specific quest offers and turn-ins from the authoritative server. */
public final class NpcQuestIndicators {
    private static final ResourceLocation TEXTURE = new ResourceLocation("gvcmob:textures/gui/quest_markers.png");
    private static WeakReference<World> world = new WeakReference<>(null);
    private static final Map<Integer, Integer> MARKERS = new HashMap<>();

    public static void accept(World clientWorld, NBTTagCompound data) {
        if (clientWorld.provider.dimensionId != data.getInteger("Dimension")) return;
        world = new WeakReference<>(clientWorld);
        MARKERS.clear();
        NBTTagList entries = data.getTagList("Markers", 10);
        for (int i = 0; i < Math.min(48, entries.tagCount()); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            int state = entry.getByte("State");
            if (state == 1 || state == 2) MARKERS.put(entry.getInteger("Entity"), state);
        }
    }

    @SubscribeEvent
    public void draw(RenderLivingEvent.Specials.Post event) {
        if (event.entity.worldObj != world.get() || !event.entity.isEntityAlive()) return;
        Integer state = MARKERS.get(event.entity.getEntityId());
        if (state == null) return;
        Minecraft client = Minecraft.getMinecraft();
        if (client.gameSettings.hideGUI || client.thePlayer == null || event.entity.getDistanceSqToEntity(client.thePlayer) > 26 * 26) return;

        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glTranslated(event.x, event.y + event.entity.height + .68, event.z);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0, 1, 0);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1, 0, 0);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1, 1, 1, 1);
            client.getTextureManager().bindTexture(TEXTURE);
            double u = state == 2 ? .5 : 0;
            Tessellator draw = Tessellator.instance;
            draw.startDrawingQuads();
            draw.addVertexWithUV(-.18, -.18, 0, u, 1);
            draw.addVertexWithUV(.18, -.18, 0, u + .5, 1);
            draw.addVertexWithUV(.18, .18, 0, u + .5, 0);
            draw.addVertexWithUV(-.18, .18, 0, u, 0);
            draw.draw();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }
}
