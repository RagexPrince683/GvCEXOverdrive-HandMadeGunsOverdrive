package hmggvcmob.event;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import hmggvcmob.GVCMobPlus;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import hmggvcmob.entity.IflagBattler;
import hmggvcmob.military.Occupation;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.monster.IMob;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

public class GVCMSpawnEvent {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void checkSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (event.world.isRemote || event.getResult() != Event.Result.DEFAULT) return;
        if (GVCMobPlus.cfg_noVanillaMob && event.world.provider.dimensionId == 0 && event.entityLiving instanceof IMob
                && event.entityLiving.getClass().getName().startsWith("net.minecraft.entity.monster.")) {
            event.setResult(Event.Result.DENY);
            return;
        }
        if (!(event.entityLiving instanceof IflagBattler)) return;
        Occupation claimed = WorldSavedData_Flag.get(event.world).atOccupiedTerritory(event.x, event.z);
        if (claimed != null && ((IflagBattler) event.entityLiving).isThisIgnoreSpawnCamp(claimed.campObj)) {
            event.setResult(Event.Result.DENY);
        }
    }
}
