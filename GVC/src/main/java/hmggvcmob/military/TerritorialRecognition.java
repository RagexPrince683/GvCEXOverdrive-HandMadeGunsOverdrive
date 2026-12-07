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
import net.minecraft.world.ChunkCoordIntPair;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.WeakHashMap;
import java.util.Map;
import java.util.Set;

/** A faction recognizes a kill through local control, frontier influence or its own soldiers. */
final class TerritorialRecognition {
    private TerritorialRecognition() {}

    private static final Map<World, Cache> CACHES = new WeakHashMap<>();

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
        influence(world, x, z).forEach((faction, value) -> {
            if (eligible(defeated, faction)) recognized.put(faction, value);
        });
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

    static Map<String, Float> influence(World world, int x, int z) {
        WorldSavedData_Flag sites = WorldSavedData_Flag.get(world);
        Cache cache = CACHES.computeIfAbsent(world, ignored -> new Cache());
        long period = world.getTotalWorldTime() / 80;
        if (cache.revision != sites.territorialRevision() || cache.period != period) {
            cache.revision = sites.territorialRevision();
            cache.period = period;
            cache.controls.clear();
            cache.sources.clear();
            cache.points.clear();
        }
        return cache.points.computeIfAbsent(ChunkCoordIntPair.chunkXZ2Int(x, z),
                ignored -> measure(world, x, z, sites, cache));
    }

    private static Map<String, Float> measure(World world, int x, int z, WorldSavedData_Flag sites, Cache cache) {
        Map<String, Float> result = new LinkedHashMap<>();
        Occupation localSite = sites.atOccupiedTerritory(x + .5, z + .5);
        if (localSite != null) add(result, localSite.faction(), MilitaryConfig.recognitionTerritory);
        if (MilitaryRegions.enabled(world)) {
            MilitaryRegions regions = MilitaryRegions.get(world);
            long key = regions.key(world, x, z);
            MilitaryRegions.Control local = control(world, regions, key, cache);
            add(result, local.controller.faction, localSite == null ? MilitaryConfig.recognitionTerritory : MilitaryConfig.recognitionNearby);
            if (local.contested) for (MilitaryRegions.Power power : local.influence.keySet()) {
                add(result, power.faction, MilitaryConfig.frontierReputation);
            }
            if (NoMansLand.contestedAt(world, x, z)) {
                Set<String> sides = new HashSet<>();
                String first = local.original.civilization;
                NoMansLand.addFrontierOpponents(world, regions, x, z, first, first, sides);
                if (!sides.isEmpty()) add(result, first, MilitaryConfig.frontierReputation);
                for (String faction : sides) add(result, faction, MilitaryConfig.frontierReputation);
            }
            if (MilitaryConfig.recognitionInfluence > 0) {
                for (long adjacent : regions.within(world, x, z, MilitaryConfig.recognitionInfluence)) {
                    if (adjacent != key) add(result, control(world, regions, adjacent, cache).controller.faction,
                            MilitaryConfig.recognitionNearby);
                }
            }
        }
        int sx = x >> 8, sz = z >> 8;
        int reach = Math.max(MilitaryConfig.cityInfluence, Math.max(MilitaryConfig.outpostInfluence, MilitaryConfig.installationInfluence)) + 128;
        List<Occupation> candidates = cache.sources.computeIfAbsent(ChunkCoordIntPair.chunkXZ2Int(sx, sz),
                ignored -> sites.inBounds((sx << 8) - reach, (sz << 8) - reach,
                        (sx << 8) + 255 + reach, (sz << 8) + 255 + reach));
        for (Occupation post : candidates) {
            if (!post.occupied() || post == localSite) continue;
            int extension;
            switch (SiteSignificance.of(post)) {
                case CITY: extension = MilitaryConfig.cityInfluence; break;
                case BASE: case FOB: case PORT: case TOWN: case INDUSTRY: extension = MilitaryConfig.installationInfluence; break;
                default: extension = MilitaryConfig.outpostInfluence;
            }
            int radius = post.radius + extension;
            long dx = (long)x - post.flagPos[0], dz = (long)z - post.flagPos[2];
            if (dx * dx + dz * dz <= (long)radius * radius) add(result, post.faction(), MilitaryConfig.recognitionNearby);
        }
        return result;
    }

    private static MilitaryRegions.Control control(World world, MilitaryRegions regions, long key, Cache cache) {
        return cache.controls.computeIfAbsent(key, id -> regions.control(world, id));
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

    private static final class Cache {
        long revision = -1, period = -1;
        final Map<Long, MilitaryRegions.Control> controls = bounded(512);
        final Map<Long, List<Occupation>> sources = bounded(128);
        final Map<Long, Map<String, Float>> points = bounded(8192);

        private static <V> Map<Long, V> bounded(int capacity) {
            return new LinkedHashMap<Long, V>(64, .75F, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Long, V> first) { return size() > capacity; }
            };
        }
    }
}
