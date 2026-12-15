package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

final class SettlementTravel {
    private SettlementTravel() {}

    static void combat(UUID player) {
        if (player == null || MilitaryConfig.fastTravelCombat == 0) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        account.combatUntil = MilitaryEconomy.now() + MilitaryConfig.fastTravelCombat;
        economy.markDirty();
    }

    private static final Map<World, Map<UUID, Arrival>> ARRIVALS = new WeakHashMap<>();

    static void read(MilitaryEconomy.Account account, NBTTagCompound tag) {
        account.lastTravel = tag.hasKey("LastTravel") ? tag.getLong("LastTravel") : -1;
        account.legacyTravelAfter = tag.getLong("TravelAfter");
        NBTTagCompound visits = tag.getCompoundTag("TravelVisits");
        for (Object key : visits.func_150296_c()) {
            UUID destination = MilitaryEconomy.parseUuid((String)key);
            int count = visits.getInteger((String)key);
            if (destination != null && count > 0) account.travelVisits.put(destination, count);
        }
    }

    static void write(MilitaryEconomy.Account account, NBTTagCompound tag) {
        tag.setLong("LastTravel", account.lastTravel);
        if (account.legacyTravelAfter > 0) tag.setLong("TravelAfter", account.legacyTravelAfter);
        NBTTagCompound visits = new NBTTagCompound();
        account.travelVisits.forEach((id, count) -> visits.setInteger(id.toString(), count));
        tag.setTag("TravelVisits", visits);
    }

    private static int cooldown(int visits, int standing) {
        int base = MilitaryConfig.fastTravelCooldown;
        double minimum = base * (double)MilitaryConfig.familiarityMinimum;
        // LOTR Legacy reduces only the portion above the minimum and rounds to seconds.
        double diplomatic = standing > 0 ? 1 - MilitaryRelations.standing(standing).discount / 100D : 1;
        int ticks = 20 * (int)Math.round((minimum + (base - minimum)
                * Math.pow(MilitaryConfig.familiarityDecay, visits) * diplomatic) / 20);
        return Math.min(base, Math.max((int)Math.round(minimum), ticks));
    }

    static boolean combatLocked(EntityPlayerMP player, MilitaryEconomy.Account account, long now) {
        if (MilitaryConfig.fastTravelCombat == 0) return false;
        if (account.combatUntil > now) return true;
        for (Object entry : player.worldObj.getEntitiesWithinAABB(EntityLiving.class, player.boundingBox.expand(28, 12, 28))) {
            if (((EntityLiving)entry).getAttackTarget() == player) return true;
        }
        return false;
    }

    private static String restriction(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post,
                                      boolean owned, int reputation) {
        if (post == null || post.dimension() != player.dimension || MilitarySites.isShowcase(player.worldObj)) return "travel_invalid";
        if (!post.travelDestination()) return "travel_closed";
        if (!post.occupied() || !MilitaryRelations.available(post.faction())) return "travel_uncontrolled";
        if (MilitaryRelations.permanentlyHostile(post.faction())) return "travel_cinder";
        if (post.attacked) return "travel_siege";
        if (MilitaryRelations.hostileToPlayer(account.owner, post.faction())) return "travel_hostile";
        if (!owned) {
            if (MilitaryRelations.atWar(MilitaryRelations.allegiance(account.owner), post.faction())) return "travel_hostile";
            if (reputation < 0) return "travel_negative";
            if (reputation == 0 || MilitaryRelations.INDEPENDENT.equals(post.faction())) return "travel_standing";
        }
        if (MilitaryConfig.fastTravelDiscovery && !account.discovered.containsKey(post.id)) return "travel_discover";
        return "";
    }

    private static int remaining(MilitaryEconomy.Account account, int cooldown, long now) {
        long elapsed = account.lastTravel < 0 ? Long.MAX_VALUE : Math.max(0, now - account.lastTravel);
        return (int)Math.min(Integer.MAX_VALUE, Math.max(Math.max(0, cooldown - elapsed), account.legacyTravelAfter - now));
    }

    private static String currentRestriction(EntityPlayerMP player, boolean combat, int remaining) {
        if (player.ridingEntity != null || player.riddenByEntity != null || player.isPlayerSleeping()) return "travel_dismount";
        if (combat) return "travel_combat";
        return remaining > 0 ? "travel_cooldown" : "";
    }

    static void describe(NBTTagCompound row, EntityPlayerMP player, MilitaryEconomy.Account account,
                         Occupation post, long now, boolean combat) {
        Eligibility eligibility = eligibility(player, account, post, now, combat);
        row.setInteger("TravelVisits", eligibility.visits);
        row.setInteger("TravelDuration", eligibility.cooldown);
        row.setInteger("TravelRemaining", eligibility.remaining);
        row.setInteger("TravelDiscount", MilitaryConfig.fastTravelCooldown == 0 ? 0
                : Math.round(100F * (MilitaryConfig.fastTravelCooldown - eligibility.cooldown) / MilitaryConfig.fastTravelCooldown));
        row.setInteger("Reputation", eligibility.standing);
        row.setBoolean("TravelOwnership", eligibility.owned);
        String reason = eligibility.reason;
        if (reason.isEmpty()) {
            Arrival arrival = arrival(player, post, false);
            reason = arrival == null ? "travel_check" : arrival.point == null ? "travel_unsafe" : "travel_ready";
        }
        row.setString("Travel", reason);
    }

    static void check(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post) {
        long now = MilitaryEconomy.now();
        if (eligibility(player, account, post, now, combatLocked(player, account, now)).reason.isEmpty()) arrival(player, post, true);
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
        Eligibility eligibility = eligibility(player, account, post, now, combatLocked(player, account, now));
        if (!eligibility.reason.isEmpty()) return eligibility.reason;
        ChunkCoordinates point = arrival(player, post, true).point;
        if (point == null) return "travel_unsafe";
        player.playerNetServerHandler.setPlayerLocation(point.posX + .5, point.posY, point.posZ + .5,
                player.rotationYaw, player.rotationPitch);
        player.fallDistance = 0;
        account.lastTravel = now;
        account.legacyTravelAfter = 0;
        account.travelVisits.put(id, eligibility.visits == Integer.MAX_VALUE ? eligibility.visits : eligibility.visits + 1);
        economy.markDirty();
        return "travel_arrived";
    }

    static boolean adminArrival(EntityPlayerMP player, Occupation post) {
        ChunkCoordinates point = arrival(player, post, true).point;
        if (point == null) return false;
        player.playerNetServerHandler.setPlayerLocation(point.posX + .5, point.posY, point.posZ + .5,
                player.rotationYaw, player.rotationPitch);
        player.fallDistance = 0;
        return true;
    }

    private static Eligibility eligibility(EntityPlayerMP player, MilitaryEconomy.Account account, Occupation post,
                                           long now, boolean combat) {
        if (post == null) return new Eligibility("travel_invalid", false, 0, 0, 0, 0);
        boolean owned = FactionOffice.controls(account.owner, post);
        int standing = MilitaryRelations.isFaction(post.faction()) ? MilitaryRelations.effectiveStanding(account.owner, post.faction()) : 0;
        int visits = account.travelVisits.getOrDefault(post.id, 0);
        int cooldown = cooldown(visits, owned ? 0 : standing);
        int remaining = remaining(account, cooldown, now);
        String reason = restriction(player, account, post, owned, standing);
        if (reason.isEmpty()) reason = currentRestriction(player, combat, remaining);
        return new Eligibility(reason, owned, standing, visits, cooldown, remaining);
    }

    private static final class Eligibility {
        final String reason;
        final boolean owned;
        final int standing, visits, cooldown, remaining;

        Eligibility(String reason, boolean owned, int standing, int visits, int cooldown, int remaining) {
            this.reason = reason;
            this.owned = owned;
            this.standing = standing;
            this.visits = visits;
            this.cooldown = cooldown;
            this.remaining = remaining;
        }
    }

    private static Arrival arrival(EntityPlayerMP player, Occupation post, boolean load) {
        World world = player.worldObj;
        Map<UUID, Arrival> cache = ARRIVALS.computeIfAbsent(world, w -> new LinkedHashMap<UUID, Arrival>(32, .75F, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<UUID, Arrival> first) { return size() > 512; }
        });
        long now = world.getTotalWorldTime();
        Arrival previous = cache.get(post.id);
        if (!load && previous != null && now - previous.checked < 20) return previous;
        int[] beacon = post.flagPos;
        if (!chunk(world, beacon[0] >> 4, beacon[2] >> 4, load)) return load ? new Arrival(null, now) : previous;
        ChunkCoordinates point = null;
        if (world.getTileEntity(beacon[0], beacon[1], beacon[2]) instanceof TileEntityFlag) {
            int[] entry = post.entrance;
            if (entry.length == 3) point = standingNear(player, post, entry[0], entry[1], entry[2], 3, load);
            if (point == null) point = standingNear(player, post, beacon[0], beacon[1], beacon[2], Math.min(post.radius, 21), load);
        }
        // Nearby chunks can be absent during an ordinary map refresh. An explicit check can read saved chunks.
        if (!load && point == null) {
            int reach = Math.min(post.radius, 21) + 1;
            for (int cx = (beacon[0] - reach) >> 4; cx <= (beacon[0] + reach) >> 4; cx++) {
                for (int cz = (beacon[2] - reach) >> 4; cz <= (beacon[2] + reach) >> 4; cz++) {
                    if (!chunk(world, cx, cz, false)) return previous;
                }
            }
        }
        Arrival checked = new Arrival(point, now);
        cache.put(post.id, checked);
        return checked;
    }

    private static boolean chunk(World world, int cx, int cz, boolean load) {
        if (MilitarySites.loadedChunk(world, cx, cz) != null) return true;
        if (!load || !(world.getChunkProvider() instanceof ChunkProviderServer)) return false;
        ChunkProviderServer provider = (ChunkProviderServer)world.getChunkProvider();
        if (!(provider.currentChunkLoader instanceof AnvilChunkLoader)
                || !((AnvilChunkLoader)provider.currentChunkLoader).chunkExists(world, cx, cz)) return false;
        provider.loadChunk(cx, cz);
        provider.unloadChunksIfNotNearSpawn(cx, cz);
        return MilitarySites.loadedChunk(world, cx, cz) != null;
    }

    private static ChunkCoordinates standingNear(EntityPlayerMP player, Occupation post, int centerX, int centerY, int centerZ,
                                                 int reach, boolean load) {
        World world = player.worldObj;
        int[] levels = post.isUnderground() ? new int[]{0, 1, -1} : new int[]{0, 1, -1, 2, -2};
        for (int ring = 0; ring <= reach; ring += ring < 3 ? 1 : 2) {
            for (int i = 0; i < (ring == 0 ? 1 : 16); i++) {
                double angle = i * Math.PI / 8;
                int x = centerX + (int)Math.round(ring * Math.cos(angle));
                int z = centerZ + (int)Math.round(ring * Math.sin(angle));
                boolean loaded = true;
                for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++) {
                    for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++) loaded &= chunk(world, cx, cz, load);
                }
                if (!loaded) continue;
                for (int dy : levels) {
                    int feet = centerY + dy;
                    if (safe(world, player, x, feet, z, post)) return new ChunkCoordinates(x, feet, z);
                }
            }
        }
        return null;
    }

    private static final class Arrival {
        final ChunkCoordinates point;
        final long checked;

        Arrival(ChunkCoordinates point, long checked) {
            this.point = point;
            this.checked = checked;
        }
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
