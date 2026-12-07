package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.UUID;

final class SettlementTravel {
    private SettlementTravel() {}

    static void combat(UUID player) {
        if (player == null || MilitaryConfig.fastTravelCombat == 0) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        account.combatUntil = MilitaryEconomy.now() + MilitaryConfig.fastTravelCombat;
        economy.markDirty();
    }

    static String eligibility(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post, long now) {
        if (post == null || !post.occupied() || post.classification() != Occupation.Classification.SETTLEMENT
                || MilitarySites.isShowcase(player.worldObj) || !MilitaryRelations.available(post.faction())) return "travel_closed";
        if (MilitaryRelations.permanentlyHostile(post.faction())) return "travel_cinder";
        int reputation = MilitaryRelations.reputation(account.owner, post.faction());
        if (reputation <= 0 || MilitaryRelations.hostileToPlayer(account.owner, post.faction())) {
            return reputation < 0 ? "travel_hostile" : "travel_standing";
        }
        if (MilitaryConfig.fastTravelDiscovery && !account.discovered.containsKey(post.id)) return "travel_discover";
        if (account.travelAfter > now) return "travel_cooldown";
        if (MilitaryConfig.fastTravelCombat > 0 && account.combatUntil > now) return "travel_combat";
        if (player.ridingEntity != null || player.riddenByEntity != null || player.isPlayerSleeping()) return "travel_dismount";
        return "travel_ready";
    }

    static String travel(EntityPlayerMP player, String destination) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        long now = MilitaryEconomy.now();
        if (now < account.nextTravelAttempt) return "travel_wait";
        account.nextTravelAttempt = now + 20;
        World world = player.worldObj;
        UUID id = MilitaryEconomy.parseUuid(destination);
        Occupation post = id == null ? null : WorldSavedData_Flag.get(world).byId(id);
        String result = eligibility(player, account, post, now);
        if (!"travel_ready".equals(result)) return result;
        if (MilitaryConfig.fastTravelCombat > 0) {
            for (Object entry : world.getEntitiesWithinAABB(EntityLiving.class, player.boundingBox.expand(28, 12, 28))) {
                if (((EntityLiving)entry).getAttackTarget() == player) return "travel_combat";
            }
        }
        int[] beacon = post.flagPos;
        if (!(world.getTileEntity(beacon[0], beacon[1], beacon[2]) instanceof TileEntityFlag)) return "travel_closed";
        ChunkCoordinates arrival = safeArrival(player, post);
        if (arrival == null) return "travel_unsafe";
        player.playerNetServerHandler.setPlayerLocation(arrival.posX + .5, arrival.posY, arrival.posZ + .5,
                player.rotationYaw, player.rotationPitch);
        player.fallDistance = 0;
        account.travelAfter = now + MilitaryConfig.fastTravelCooldown;
        economy.markDirty();
        return "travel_arrived";
    }

    private static ChunkCoordinates safeArrival(EntityPlayerMP player, Occupation post) {
        int[] entry = post.entrance;
        if (entry.length == 3) {
            ChunkCoordinates atGate = standingNear(player, post, entry[0], entry[1], entry[2], 2);
            if (atGate != null) return atGate;
        }
        return standingNear(player, post, post.flagPos[0], post.flagPos[1], post.flagPos[2], Math.min(post.radius, 21));
    }

    private static ChunkCoordinates standingNear(EntityPlayerMP player, Occupation post, int centerX, int centerY, int centerZ, int reach) {
        World world = player.worldObj;
        int firstRing = reach <= 2 ? 1 : 3;
        int[] levels = post.isUnderground() ? new int[]{0, 1, -1} : new int[]{0, 1, -1, 2, -2};
        for (int ring = firstRing; ring <= reach; ring += 2) {
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8;
                int x = centerX + (int)Math.round(ring * Math.cos(angle));
                int z = centerZ + (int)Math.round(ring * Math.sin(angle));
                for (int dy : levels) {
                    int feet = centerY + dy;
                    if (safe(world, player, x, feet, z, post)) return new ChunkCoordinates(x, feet, z);
                }
            }
        }
        return null;
    }

    private static boolean safe(World world, EntityPlayerMP player, int x, int y, int z, Occupation post) {
        if (!post.contains(x + .5, z + .5) || y < 1 || y >= world.getActualHeight() - 2
                || Math.abs(y - post.flagPos[1]) > (post.isUnderground() ? 3 : 6)
                || !world.isSideSolid(x, y - 1, z, ForgeDirection.UP)) return false;
        for (int bx = x - 1; bx <= x + 1; bx++) for (int bz = z - 1; bz <= z + 1; bz++) {
            for (int by = y - 1; by <= y + 1; by++) {
                Block block = world.getBlock(bx, by, bz);
                if (block == Blocks.cactus || block == Blocks.fire || block == Blocks.portal
                        || block.getMaterial() == net.minecraft.block.material.Material.lava) return false;
            }
        }
        AxisAlignedBB standing = AxisAlignedBB.getBoundingBox(x + .1, y, z + .1, x + .9, y + 1.9, z + .9);
        if (world.isAnyLiquid(standing) || !world.getCollidingBoundingBoxes(player, standing).isEmpty()) return false;
        for (Object entry : world.getEntitiesWithinAABBExcludingEntity(player, standing.expand(.35, 0, .35))) {
            Entity entity = (Entity)entry;
            if (!entity.isDead && (entity.canBeCollidedWith() || MilitaryVehicles.vehicleOf(entity) != null)) return false;
        }
        return true;
    }
}
