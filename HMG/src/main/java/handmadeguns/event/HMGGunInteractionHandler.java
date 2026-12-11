package handmadeguns.event;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import handmadeguns.items.guns.HMGXItemGun_Sword;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

public final class HMGGunInteractionHandler {
    public static boolean isHoldingGun(EntityPlayer player) {
        ItemStack stack = player.getHeldItem();
        Item item = stack == null ? null : stack.getItem();
        return item instanceof HMGItem_Unified_Guns || item instanceof HMGXItemGun_Sword;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBlockInteract(PlayerInteractEvent event) {
        // Forge 1.7.10 still dispatches item use when the targeted interaction is canceled.
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK && isHoldingGun(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityInteract(EntityInteractEvent event) {
        if (isHoldingGun(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }
}
