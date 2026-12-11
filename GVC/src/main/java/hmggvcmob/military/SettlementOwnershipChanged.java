package hmggvcmob.military;

import cpw.mods.fml.common.eventhandler.Event;
import net.minecraft.world.World;

import java.util.UUID;

/** Posted on the server thread after the registered settlement changes hands. */
public final class SettlementOwnershipChanged extends Event {
    public final World world;
    public final Occupation settlement;
    public final String previousFaction;
    public final UUID previousOwner;

    SettlementOwnershipChanged(World world, Occupation settlement, String previousFaction, UUID previousOwner) {
        this.world = world;
        this.settlement = settlement;
        this.previousFaction = previousFaction;
        this.previousOwner = previousOwner;
    }
}
