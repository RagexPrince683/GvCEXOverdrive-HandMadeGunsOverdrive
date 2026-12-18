
package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.EntityLiving;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.List;
import java.util.stream.Collectors;

public final class MilitaryOccupation {
    private MilitaryOccupation() {}

    public static void update(TileEntityFlag flag, Occupation post, World world) {
        long now = world.getTotalWorldTime();
        long phase = now + flag.xCoord * 11L + flag.zCoord * 7L;
        if (Math.floorMod(phase, MilitaryConfig.occupationInterval) != 0) return;
        WorldSavedData_Flag data = WorldSavedData_Flag.get(world);
        CivilianPopulation.update(world, post, now, data);
        if (post.owner != null && Math.floorMod(phase, MilitaryConfig.occupationInterval * 5L) == 0) FactionStandard.update(world, post);
        if (MilitaryConfig.recruitment) MilitaryTraders.update(world, post, now);
        if (!MilitaryConfig.occupation) return;
        boolean simulated = world.difficultySetting != EnumDifficulty.PEACEFUL;
        TerritoryCapture.refreshRecovery(world, post);
        int previous = flag.flagHeight;
        int previousCountdown = flag.respawncycle;
        flag.flagHeight = post.occupied() ? post.control * post.campObj.maxFlagHeight / MilitaryConfig.captureStrength : 0;
        flag.campObj = post.campObj;
        if (post.occupied() && MilitaryRelations.available(post.faction()) && simulated
                && RegionalForces.garrisonReady(world, post)
                && (post.personnelLimit(false) != 0 || post.personnelLimit(true) != 0)
                && !post.attacked && now >= post.siege.quietUntil && post.nextReinforcement <= now
                && world.getClosestPlayer(flag.xCoord + .5, flag.yCoord + .5, flag.zCoord + .5, MilitaryConfig.reinforcementDistance) != null) {
            int interval = post.capturable() ? Math.max(MilitaryConfig.reinforcementInterval, SiegeRules.occupation)
                    : MilitaryConfig.reinforcementInterval;
            post.nextReinforcement = now + interval;
            reinforce(world, post, false, false, false, Integer.MAX_VALUE);
            reinforce(world, post, true, false, false, Integer.MAX_VALUE);
            MilitaryVehicles.replenish(world, post, false);
            data.markDirty();
        }
        flag.respawncycle = post.occupied() && post.hasBeaconService() && post.attacked && post.siege.available(post) > 0
                ? (int)MathHelper.clamp_double(post.siege.dispatchAt - now, 0, SiegeRules.dispatch) : 0;
        if (previous != flag.flagHeight || previousCountdown / 100 != flag.respawncycle / 100) {
            flag.markDirty();
            world.markBlockForUpdate(flag.xCoord, flag.yCoord, flag.zCoord);
        }
    }

    // Called only when a new site is registered. Ordinary save loads retain the original squads.
    static void populate(World world, Occupation post) {
        if (!MilitaryConfig.occupation || !post.occupied() || !MilitaryRelations.available(post.faction())) return;
        reinforce(world, post, false, true, false, Integer.MAX_VALUE);
        reinforce(world, post, true, true, false, Integer.MAX_VALUE);
    }

    static int deployWave(World world, Occupation post, CampaignResponse.Decision decision) {
        int limit = decision == null ? SiegeRules.reserve(post).infantry : decision.permitted;
        NBTTagCompound deployedPresets = new NBTTagCompound();
        int specialists = decision == null ? 0 : decision.specialists;
        int crew = decision != null && decision.vehicle ? MilitaryVehicles.replenish(world, post, true) : 0;
        int infantry = reinforce(world, post, false, false, true, limit, specialists, deployedPresets);
        infantry += reinforce(world, post, true, false, true, limit - infantry, infantry == 0 ? specialists : 0, deployedPresets);
        if (decision == null) crew = MilitaryVehicles.replenish(world, post, true);
        NBTTagCompound result = new NBTTagCompound();
        result.setInteger("Infantry", infantry);
        result.setInteger("VehicleCrew", crew);
        result.setInteger("ManpowerSpent", infantry + crew);
        result.setTag("Presets", deployedPresets);
        if (infantry + crew == 0) result.setString("Rejection", "no_valid_formation_or_arrival");
        post.siege.operation.lastDeployment = result;
        return infantry + crew;
    }

    private static int reinforce(World world, Occupation post, boolean patrol, boolean initial, boolean wave, int waveLimit) {
        return reinforce(world, post, patrol, initial, wave, waveLimit, 0, null);
    }

    private static int reinforce(World world, Occupation post, boolean patrol, boolean initial, boolean wave, int waveLimit,
                                 int specialists, NBTTagCompound deployedPresets) {
        int limit = patrol ? MilitaryConfig.patrolSize : MilitaryConfig.garrisonSize;
        int siteLimit = post.personnelLimit(patrol);
        if (siteLimit >= 0) limit = Math.min(patrol ? 16 : 24, siteLimit * MilitaryConfig.reinforcementPercent / 100);
        int rate = patrol ? MilitaryConfig.patrolRate : MilitaryConfig.garrisonRate;
        if (limit == 0 || !initial && rate == 0 || waveLimit <= 0) return 0;
        PlatoonOBJ team = PlatoonOBJ.find(world, patrol ? post.patrol : post.garrison);
        int patrolRadius = Math.min(post.radius, Math.max(post.patrolRadius, MilitaryConfig.infantryPatrolRadius));
        if (patrol && team != null && team.getOrder() == PlatoonOrder.Patrol && team.areaPatrolRadius() == 0) {
            team.areaPatrol(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5, patrolRadius);
        }
        int count = Math.min(waveLimit, Math.min(initial ? limit : rate, limit - (team == null ? 0 : team.size())));
        if (count <= 0) return 0;
        String faction = post.faction();
        List<UnitPresets.Preset> presets = UnitPresets.pool(faction, true);
        boolean small = wave && post.category() == SettlementCategory.SMALL_FORTIFIED_POSITION;
        if (small) presets.removeIf(preset -> preset.tier > 3 || preset.rank > 0);
        int weight = presets.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        if (weight <= 0) return 0;
        List<UnitPresets.Preset> support = specialists == 0 ? java.util.Collections.emptyList()
                : presets.stream().filter(CampaignResistance::specialist).collect(Collectors.toList());
        int supportWeight = support.stream().mapToInt(preset -> preset.reinforcementWeight).sum();
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, post.flagPos[0], post.flagPos[2]);
        MilitaryRegions.Supply lane = null;
        if (!initial) {
            lane = regions.supply(world, key, TerritorialInfluence.power(post), false);
            count = RegionalForces.reserve(world, key, lane, count, true);
            if (count == 0) return 0;
        }

        int spawned = 0, sentries = 0, posted = 0;
        boolean modular = "modular".equals(post.registrationSource());
        int sentryLimit = modular ? (count + 1) / 2 : (count + 2) / 3;
        for (int i = 0; i < count; i++) {
            EntityMilitaryUnit unit = new EntityMilitaryUnit(world);
            ChunkCoordinates spot = null;
            while (!patrol && (initial || modular && !wave) && posted < sentryLimit && sentries < post.initialDefensivePosts.size() && spot == null) {
                spot = standingSpace(world, post.initialDefensivePosts.get(sentries++), unit);
            }
            boolean sentry = spot != null;
            if (wave) spot = arrival(world, post, unit);
            else if (spot == null) spot = findSpace(world, post.flagPos[0], post.flagPos[1], post.flagPos[2],
                    2, 8, false, post.underground ? 1 : 4, unit);
            if (spot == null && initial && !post.underground && post.footprint > 8) {
                spot = findSpace(world, post.flagPos[0], post.flagPos[1], post.flagPos[2],
                        4, Math.min(24, post.footprint), false, 5, unit);
            }
            if (spot == null) continue;
            UnitPresets.Preset preset = !small && team == null && !patrol ? UnitPresets.get(post.guardPreset) : null;
            boolean specialist = supportWeight > 0 && count >= 3 && i >= count - specialists;
            if (specialist) preset = choosePreset(support, world.rand.nextInt(supportWeight));
            else if (preset == null || !faction.equals(preset.faction)) preset = choosePreset(presets, world.rand.nextInt(weight));
            unit.configure(preset, null, post);
            unit.reinforcing = !initial;
            unit.siegeWave = wave;
            if (sentry) unit.assignDefensivePost(spot);
            unit.setLocationAndAngles(spot.posX + .5, spot.posY, spot.posZ + .5, unit.rotationYaw, 0);
            unit.regional(key, world.getTotalWorldTime() + 54000, post.owner);
            if (!world.spawnEntityInWorld(unit)) continue;
            spawned++;
            if (deployedPresets != null) deployedPresets.setInteger(preset.id, deployedPresets.getInteger(preset.id) + 1);
            if (sentry) posted++;
            RegionalForces.track(unit);
            TerritoryCapture.trackDefender(unit, post);
            if (team == null) {
                team = PlatoonOBJ.create(unit);
                team.setPatrolCapacity(limit);
                if (patrol) post.patrol = team.id();
                else post.garrison = team.id();
                unit.setPlatoon(team);
                if (patrol) team.areaPatrol(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5, patrolRadius);
                else team.order(PlatoonOrder.Defend, post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5);
            } else {
                unit.setPlatoon(team);
            }
        }
        if (!initial) regions.restoreManpower(world, key, lane, count - spawned);
        return spawned;
    }

    private static ChunkCoordinates arrival(World world, Occupation site, EntityLiving entity) {
        for (int[] point : new int[][]{site.rearEntrance, site.entrance, site.guardPoint}) {
            if (point.length != 3) continue;
            ChunkCoordinates spot = standingSpace(world, point, entity);
            if (spot != null && separated(world, site, spot.posX + .5, spot.posY, spot.posZ + .5)) return spot;
        }
        int[] p = site.flagPos;
        int outer = site.underground ? 18 : Math.min(38, Math.max(22, site.footprint));
        for (int i = 0; i < 6; i++) {
            ChunkCoordinates spot = findSpace(world, p[0], p[1], p[2], 10, outer, false, site.underground ? 2 : 5, entity);
            if (spot != null && SiegeBattle.local(site, entity)
                    && separated(world, site, spot.posX + .5, spot.posY, spot.posZ + .5)) return spot;
        }
        return null;
    }

    static boolean separated(World world, Occupation site, double x, double y, double z) {
        int radius = SiegeRules.separation;
        double squared = radius * radius;
        for (Object entry : world.playerEntities) {
            net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer)entry;
            if (player.isEntityAlive() && player.getDistanceSq(x, y, z) < squared
                    && !SiegeBattle.defends(site, MilitaryRelations.allegiance(player.getUniqueID()), player.getUniqueID())) return false;
        }
        net.minecraft.util.AxisAlignedBB area = net.minecraft.util.AxisAlignedBB.getBoundingBox(x - radius, y - radius, z - radius,
                x + radius, y + radius, z + radius);
        for (Object entry : world.getEntitiesWithinAABB(EntityMilitaryUnit.class, area)) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entry;
            if (unit.isEntityAlive() && !SiegeBattle.defends(site, unit.faction(), unit.owner() == null ? unit.territorialOwner() : unit.owner())
                    && unit.getDistanceSq(x, y, z) < squared) return false;
        }
        return true;
    }

    private static ChunkCoordinates standingSpace(World world, int[] spot, EntityLiving entity) {
        if (spot.length != 3 || MilitarySites.loadedChunk(world, spot[0] >> 4, spot[2] >> 4) == null
                || !world.isSideSolid(spot[0], spot[1] - 1, spot[2], ForgeDirection.UP)) return null;
        entity.setPosition(spot[0] + .5, spot[1], spot[2] + .5);
        return world.checkNoEntityCollision(entity.boundingBox) && world.getCollidingBoundingBoxes(entity, entity.boundingBox).isEmpty()
                && !world.isAnyLiquid(entity.boundingBox) ? new ChunkCoordinates(spot[0], spot[1], spot[2]) : null;
    }

    static UnitPresets.Preset choosePreset(List<UnitPresets.Preset> presets, int draw) {
        for (UnitPresets.Preset preset : presets) {
            draw -= preset.reinforcementWeight;
            if (draw < 0) return preset;
        }
        throw new IllegalArgumentException("Invalid reinforcement selection");
    }

    static ChunkCoordinates findSpace(World world, int x, int y, int z, int inner, int outer,
                                      boolean sameChunk, EntityLiving entity) {
        return findSpace(world, x, y, z, inner, outer, sameChunk, 4, entity);
    }

    private static ChunkCoordinates findSpace(World world, int x, int y, int z, int inner, int outer,
                                              boolean sameChunk, int vertical, EntityLiving entity) {
        for (int i = 0; i < 36; i++) {
            int dx = world.rand.nextInt(outer * 2 + 1) - outer;
            int dz = world.rand.nextInt(outer * 2 + 1) - outer;
            int distance = dx * dx + dz * dz;
            if (distance < inner * inner || distance > outer * outer) continue;
            int sx = x + dx;
            int sz = z + dz;
            if ((sameChunk && ((sx >> 4) != (x >> 4) || (sz >> 4) != (z >> 4)))
                    || MilitarySites.loadedChunk(world, sx >> 4, sz >> 4) == null) continue;
            for (int level = 0; level <= vertical * 2; level++) {
                int dy = (level + 1) / 2 * (level % 2 == 0 ? -1 : 1);
                int sy = y + dy;
                if (sy < 1 || sy > 253 || !world.isSideSolid(sx, sy - 1, sz, ForgeDirection.UP)) continue;
                entity.setLocationAndAngles(sx + .5, sy, sz + .5, entity.rotationYaw, 0);
                if (!world.checkNoEntityCollision(entity.boundingBox, entity) || !world.getCollidingBoundingBoxes(entity, entity.boundingBox).isEmpty()
                        || world.isAnyLiquid(entity.boundingBox)) continue;
                return new ChunkCoordinates(sx, sy, sz);
            }
        }
        return null;
    }

}
