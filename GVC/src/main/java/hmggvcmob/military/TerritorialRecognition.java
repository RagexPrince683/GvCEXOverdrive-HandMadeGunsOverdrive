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

/** A faction learns of incidents through local control, operational influence or its own soldiers. */
final class TerritorialRecognition {
    private TerritorialRecognition() {}

    static Map<String, Float> forIncident(EntityLivingBase victim, Entity attacker) {
        Map<String, Float> recognition = recognized(victim.worldObj, MathHelper.floor_double(victim.posX),
                MathHelper.floor_double(victim.posZ));
        witness(victim, attacker, recognition);
        return recognition;
    }

    static Map<String, Float> forCapture(World world, Occupation site, EntityLivingBase actor) {
        Map<String, Float> recognition = recognized(world, site.flagPos[0], site.flagPos[2]);
        if (actor != null) witness(actor, null, recognition);
        return recognition;
    }

    private static Map<String, Float> recognized(World world, int x, int z) {
        Map<String, Float> recognized = new LinkedHashMap<>();
        TerritorialInfluence.Area area = TerritorialInfluence.at(world, x, z);
        for (TerritorialInfluence.Power power : area.influence.keySet()) {
            float multiplier = area.contested ? MilitaryConfig.frontierReputation : MilitaryConfig.recognitionNearby;
            add(recognized, power.faction, multiplier);
        }
        TerritorialInfluence.Power controller = area.controller;
        if (controller == null && area.support != null && area.influence.containsKey(area.jurisdiction)) controller = area.jurisdiction;
        if (controller != null) add(recognized, controller.faction, MilitaryConfig.recognitionTerritory);
        return recognized;
    }

    private static void witness(EntityLivingBase subject, Entity attacker, Map<String, Float> recognition) {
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
            String faction = MilitaryRelations.sovereign(MilitaryRelations.faction(witness));
            if (!eligible(faction) || recognition.getOrDefault(faction, 0F) >= MilitaryConfig.recognitionWitness) continue;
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
        String sovereign = MilitaryRelations.sovereign(faction);
        if (eligible(sovereign)) recognition.merge(sovereign, multiplier, Math::max);
    }

    private static boolean eligible(String faction) {
        return MilitaryRelations.available(faction) && !MilitaryRelations.permanentlyHostile(faction)
                && !MilitaryRelations.INDEPENDENT.equals(faction);
    }

}
