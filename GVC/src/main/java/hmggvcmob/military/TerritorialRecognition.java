package hmggvcmob.military;

import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** A faction recognizes a kill through local control, frontier influence or its own soldiers. */
final class TerritorialRecognition {
    private TerritorialRecognition() {}

    static Map<String, Float> forKill(EntityLivingBase victim, Entity attacker, String defeated) {
        Map<String, Float> recognition = new HashMap<>();
        World world = victim.worldObj;
        int x = MathHelper.floor_double(victim.posX), z = MathHelper.floor_double(victim.posZ);
        if (MilitaryRegions.enabled(world)) territorial(world, x, z, defeated, recognition);
        int range = MilitaryConfig.recognitionWitnessRange;
        if (range == 0) return recognition;
        AxisAlignedBB nearby = victim.boundingBox.expand(range, range, range);
        for (Object entry : world.getEntitiesWithinAABB(EntityLiving.class, nearby)) {
            EntityLiving witness = (EntityLiving)entry;
            if (!(witness instanceof IGVCmob) || witness == victim || witness instanceof EntityCivilian
                    || witness instanceof EntityMilitaryTrader || !witness.isEntityAlive()
                    || witness.isPotionActive(Potion.blindness) || MilitaryRelations.owner(witness) != null
                    || witness.getDistanceSqToEntity(victim) > range * range) continue;
            if (witness instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)witness).wasPlayerControlled()) continue;
            String faction = MilitaryRelations.faction(witness);
            if (!eligible(defeated, faction) || recognition.getOrDefault(faction, 0F) >= MilitaryConfig.recognitionWitness) continue;
            boolean aware = attacker instanceof EntityLivingBase && witness.getAttackTarget() == attacker
                    && witness.getDistanceSqToEntity(attacker) <= range * range
                    && witness.getDistanceSqToEntity(victim) <= range * range / 4.0
                    && AIInfantryTarget.hasSight(witness, (EntityLivingBase)attacker);
            if (aware || AIInfantryTarget.hasSight(witness, victim)) {
                recognition.merge(faction, MilitaryConfig.recognitionWitness, Math::max);
            }
        }
        return recognition;
    }

    private static void territorial(World world, int x, int z, String defeated, Map<String, Float> recognition) {
        MilitaryRegions regions = MilitaryRegions.get(world);
        WorldSavedData_Flag sites = WorldSavedData_Flag.get(world);
        long key = regions.key(world, x, z);
        MilitaryRegions.Control local = regions.control(world, key);
        Occupation site = sites.atOccupiedTerritory(x + .5, z + .5);
        add(recognition, defeated, site == null ? local.controller.faction : site.faction(), MilitaryConfig.recognitionTerritory);
        if (local.contested) {
            boolean involved = local.influence.keySet().stream().anyMatch(power -> defeated.equals(power.faction));
            if (involved) for (MilitaryRegions.Power power : local.influence.keySet()) {
                add(recognition, defeated, power.faction, MilitaryConfig.frontierReputation);
            }
        }
        if (NoMansLand.contestedAt(world, x, z)) {
            Set<String> sides = new HashSet<>();
            NoMansLand.addFrontierOpponents(world, regions, x, z, local.original.civilization, defeated, sides);
            for (String faction : sides) add(recognition, defeated, faction, MilitaryConfig.frontierReputation);
        }
        int reach = MilitaryConfig.recognitionInfluence;
        if (reach == 0) return;
        for (Occupation nearby : sites.inBounds(x - reach - 256, z - reach - 256, x + reach + 256, z + reach + 256)) {
            if (!nearby.occupied() || nearby == site) continue;
            double distance = Math.hypot(x - nearby.flagPos[0], z - nearby.flagPos[2]) - nearby.radius;
            if (distance <= reach) add(recognition, defeated, nearby.faction(), MilitaryConfig.recognitionNearby);
        }
        Set<Long> checked = new HashSet<>();
        checked.add(key);
        int diagonal = MathHelper.floor_double(reach / Math.sqrt(2));
        int[][] offsets = {{reach, 0}, {-reach, 0}, {0, reach}, {0, -reach},
                {diagonal, diagonal}, {diagonal, -diagonal}, {-diagonal, diagonal}, {-diagonal, -diagonal}};
        for (int[] offset : offsets) {
            long adjacent = regions.key(world, x + offset[0], z + offset[1]);
            if (checked.add(adjacent)) {
                add(recognition, defeated, regions.control(world, adjacent).controller.faction, MilitaryConfig.recognitionNearby);
            }
        }
    }

    private static void add(Map<String, Float> recognition, String defeated, String faction, float multiplier) {
        if (eligible(defeated, faction)) recognition.merge(faction, multiplier, Math::max);
    }

    private static boolean eligible(String defeated, String faction) {
        return MilitaryRelations.opponents(defeated).contains(faction);
    }
}
