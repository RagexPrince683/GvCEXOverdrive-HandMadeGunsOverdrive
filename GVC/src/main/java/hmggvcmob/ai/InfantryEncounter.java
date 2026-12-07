package hmggvcmob.ai;

import hmggvcmob.military.MilitaryConfig;
import net.minecraft.entity.EntityLiving;

/** Persist the spawn deadline in world ticks so chunk reloads do not restart it. */
public final class InfantryEncounter {
    private static final String DANGER = "GvcoEncounterDanger", READY = "GvcoEncounterReady";

    private InfantryEncounter() {}

    public static void start(EntityLiving unit, int danger) {
        unit.getEntityData().setInteger(DANGER, danger + 1);
        unit.getEntityData().setLong(READY, unit.worldObj.getTotalWorldTime() + MilitaryConfig.encounterGrace + (2 - danger) * 10L);
    }

    public static int danger(EntityLiving unit) { return unit.getEntityData().getInteger(DANGER) - 1; }

    public static boolean ready(EntityLiving unit) {
        return unit.worldObj.getTotalWorldTime() >= unit.getEntityData().getLong(READY);
    }

    public static double range(EntityLiving unit, double base) {
        int danger = danger(unit);
        if (danger < 0) return base;
        int limit = danger == 2 ? MilitaryConfig.dangerousEncounterRange : MilitaryConfig.encounterRange;
        return Math.min(base, limit);
    }
}
