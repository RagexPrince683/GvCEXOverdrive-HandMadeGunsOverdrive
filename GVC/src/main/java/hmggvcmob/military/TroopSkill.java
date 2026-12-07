package hmggvcmob.military;

import net.minecraft.entity.EntityLiving;

import java.util.Random;

/** Shared competence for infantry and vehicle operators, independent of equipment. */
public enum TroopSkill {
    RECRUIT(18, 26, 16, .13, 4, 3.4, 2.1, .89, 1.8F),
    REGULAR(12, 19, 12, .22, 6, 2.25, 1.6, .83, 1.45F),
    EXPERIENCED(8, 13, 8, .32, 8, 1.45, 1.2, .75, 1.22F),
    VETERAN(5, 9, 5, .46, 10, .85, .8, .65, 1.08F),
    ELITE(3, 5, 3, .62, 13, .40, .5, .53, 1F);

    private final int acquisition, settling, reacquisition;
    public final double tracking, sway, movementError, recoilRetention;
    public final float turnRate, dispersion;

    TroopSkill(int acquisition, int settling, int reacquisition, double tracking, float turnRate,
               double sway, double movementError, double recoilRetention, float dispersion) {
        this.acquisition = acquisition;
        this.settling = settling;
        this.reacquisition = reacquisition;
        this.tracking = tracking;
        this.turnRate = turnRate;
        this.sway = sway;
        this.movementError = movementError;
        this.recoilRetention = recoilRetention;
        this.dispersion = dispersion;
    }

    public int acquisitionTicks() { return Math.round(acquisition * MilitaryConfig.skillReactionScale); }
    public int settlingTicks() { return Math.round(settling * MilitaryConfig.skillReactionScale); }
    public int reacquisitionTicks() { return Math.round(reacquisition * MilitaryConfig.skillReactionScale); }

    public static TroopSkill of(EntityLiving unit) {
        return unit instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit)unit).troopSkill() : REGULAR;
    }

    static TroopSkill tier(int tier) { return values()[Math.max(1, Math.min(5, tier)) - 1]; }

    static TroopSkill assign(UnitPresets.Preset preset, int danger, Random random) {
        MilitaryRelations.Faction faction = MilitaryRelations.definition(preset.faction);
        int[] weights = faction.troopSkillWeights;
        if (danger >= 0) {
            // At most one experienced specialist is allowed by the encounter roster.
            if (danger == 2 && "support".equals(preset.behavior)) return EXPERIENCED;
            return random.nextInt(100) < (danger == 0 ? 65 : 35) ? RECRUIT : REGULAR;
        }
        if (preset.skillTier > 0) return tier(preset.skillTier);
        int anchor = preset.tier == 1 && !"militia".equals(preset.classification)
                && !"conscript".equals(preset.classification) ? 2 : Math.min(5, preset.tier);
        int low = Math.max(1, anchor - 1), high = Math.min(5, anchor + 1);
        int total = 0;
        for (int i = low; i <= high; i++) total += weights[i - 1] * (i == anchor ? 5 : 1);
        if (total == 0) return tier(anchor);
        int draw = random.nextInt(total);
        for (int i = low; i <= high; i++) {
            draw -= weights[i - 1] * (i == anchor ? 5 : 1);
            if (draw < 0) return tier(i);
        }
        return tier(anchor);
    }
}
