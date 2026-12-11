package hmggvcmob.military;

import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.entity.IGVCmob;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.LinkedHashMap;
import java.util.Map;

/** A faction recognizes a kill through local control, operational influence or its own soldiers. */
final class TerritorialRecognition {
    private TerritorialRecognition() {}

    static Map<String, Float> forKill(EntityLivingBase victim, Entity attacker, String defeated) {
        Map<String, Float> recognition = recognized(victim.worldObj, MathHelper.floor_double(victim.posX),
                MathHelper.floor_double(victim.posZ), defeated);
        witness(victim, attacker, defeated, recognition);
        return recognition;
    }

    static Map<String, Float> forCapture(World world, Occupation site, EntityLivingBase actor) {
        Map<String, Float> recognition = recognized(world, site.flagPos[0], site.flagPos[2], site.faction());
        if (actor != null) witness(actor, null, site.faction(), recognition);
        return recognition;
    }

    private static Map<String, Float> recognized(World world, int x, int z, String defeated) {
        Map<String, Float> recognized = new LinkedHashMap<>();
        TerritorialInfluence.Area area = TerritorialInfluence.at(world, x, z);
        for (TerritorialInfluence.Power power : area.influence.keySet()) {
            if (eligible(defeated, power.faction)) {
                float multiplier = area.contested ? MilitaryConfig.frontierReputation : MilitaryConfig.recognitionNearby;
                add(recognized, power.faction, multiplier);
            }
        }
        if (area.controller != null && eligible(defeated, area.controller.faction)) {
            add(recognized, area.controller.faction, MilitaryConfig.recognitionTerritory);
        }
        return recognized;
    }

    private static void witness(EntityLivingBase subject, Entity attacker, String defeated, Map<String, Float> recognition) {
        int range = MilitaryConfig.recognitionWitnessRange;
        if (range == 0) return;
        AxisAlignedBB nearby = subject.boundingBox.expand(range, range, range);
        for (Object entry : subject.worldObj.getEntitiesWithinAABB(EntityLiving.class, nearby)) {
            EntityLiving witness = (EntityLiving)entry;
            if (!(witness instanceof IGVCmob) || witness == subject || witness instanceof EntityCivilian
                    || witness instanceof EntityMilitaryTrader || !witness.isEntityAlive()
                    || witness.isPotionActive(Potion.blindness) || MilitaryRelations.owner(witness) != null
                    || witness.getDistanceSqToEntity(subject) > range * range) continue;
            if (witness instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)witness).wasPlayerControlled()) continue;
            String faction = MilitaryRelations.faction(witness);
            if (!eligible(defeated, faction) || recognition.getOrDefault(faction, 0F) >= MilitaryConfig.recognitionWitness) continue;
            boolean aware = attacker instanceof EntityLivingBase && witness.getAttackTarget() == attacker
                    && witness.getDistanceSqToEntity(attacker) <= range * range
                    && witness.getDistanceSqToEntity(subject) <= range * range / 4.0
                    && AIInfantryTarget.hasSight(witness, (EntityLivingBase)attacker);
            if (aware || AIInfantryTarget.hasSight(witness, subject)) {
                add(recognition, faction, MilitaryConfig.recognitionWitness);
            }
        }
    }

    private static void add(Map<String, Float> recognition, String faction, float multiplier) {
        if (MilitaryRelations.available(faction) && !MilitaryRelations.permanentlyHostile(faction)
                && !MilitaryRelations.INDEPENDENT.equals(faction)) recognition.merge(faction, multiplier, Math::max);
    }

    private static boolean eligible(String defeated, String faction) {
        if (defeated.equals(faction) || !MilitaryRelations.available(faction)
                || MilitaryRelations.permanentlyHostile(faction) || MilitaryRelations.INDEPENDENT.equals(faction)) return false;
        int relation = MilitaryRelations.factionRelation(faction, defeated);
        return relation > 0 || relation <= MilitaryRelations.HOSTILE;
    }

}
