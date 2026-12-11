package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

final class CivilianPopulation {
    static final int MAX_RESIDENTS = 24;

    private CivilianPopulation() {}

    static String layout(Occupation post) {
        MilitarySites.Definition definition = MilitarySites.definition(post.type);
        return definition == null ? "" : definition.layout;
    }

    private static int capacity(World world, Occupation post) {
        if (!post.established || post.classification() == Occupation.Classification.ABANDONED
                || post.classification() == Occupation.Classification.HOSTILE
                || !MilitaryRelations.available(post.civilization())
                || MilitaryRelations.permanentlyHostile(post.civilization())) return 0;
        int count;
        if ("modular".equals(post.registrationSource())) count = post.modularHousing;
        else switch (layout(post)) {
            case "URBAN_DISTRICT": count = post.footprint >= 36 ? MAX_RESIDENTS : 12; break;
            case "REGIONAL_TOWN": count = 16; break;
            case "MARKET": case "SUPPLY_TOWN": count = 6; break;
            case "FARM": count = 3; break;
            case "LODGE": count = 4; break;
            case "FORWARD_BASE": case "DEPOT": count = 1; break;
            default: count = post.classification() == Occupation.Classification.SETTLEMENT ? 4 : 0;
        }
        if (NoMansLand.frontierAt(world, post.flagPos[0], post.flagPos[2])) count = Math.min(1, count);
        if (count == 0 || MilitaryConfig.civilianPopulationPercent == 0) return 0;
        return Math.min(MAX_RESIDENTS, Math.max(1, count * MilitaryConfig.civilianPopulationPercent / 100));
    }

    static void update(World world, Occupation post, long now, WorldSavedData_Flag data) {
        if (now < post.nextCivilianArrival || !post.occupied() || post.attacked
                || MilitaryRelations.atWar(post.civilization(), post.faction())) return;
        post.nextCivilianArrival = now + MilitaryConfig.civilianArrivalTicks;
        int limit = capacity(world, post);
        if (limit == 0 || world.getClosestPlayer(post.flagPos[0] + .5, post.flagPos[1], post.flagPos[2] + .5, 72) == null) return;
        int vacancies = 0;
        for (int slot = 0; slot < limit; slot++) {
            Occupation.CivilianSlot record = post.civilians.get(slot);
            if (record == null || record.entity == null && record.replacement <= now) vacancies++;
        }
        if (vacancies == 0) return;
        int room = Math.min(post.civilians.isEmpty() ? 4 : 2, regionalRoom(world, post, data));
        for (int slot = 0; slot < limit && room > 0; slot++) {
            Occupation.CivilianSlot record = post.civilians.get(slot);
            if (record != null && (record.entity != null || record.replacement > now)) continue;
            EntityCivilian civilian = new EntityCivilian(world);
            civilian.assign(post, slot, category(post, slot, limit));
            if (!place(world, post, civilian, slot) || !world.spawnEntityInWorld(civilian)) continue;
            post.civilians.computeIfAbsent(slot, index -> new Occupation.CivilianSlot()).entity = civilian.getUniqueID();
            data.markDirty();
            room--;
        }
    }

    private static int category(Occupation post, int slot, int limit) {
        String type = layout(post);
        if (limit < 3 || "FORWARD_BASE".equals(type) || "DEPOT".equals(type)) return slot & 1;
        if ("FARM".equals(type) && slot == 2) return 2 + (post.id.hashCode() & 1);
        // The first arrivals include all four categories in towns, with adults the majority thereafter.
        int cycle = slot % 6;
        return cycle < 4 ? cycle : cycle - 4;
    }

    private static int regionalRoom(World world, Occupation post, WorldSavedData_Flag data) {
        if (MilitaryConfig.civilianRegionCap == 0) return 0;
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, post.flagPos[0], post.flagPos[2]);
        int width = regions.width(), radius = width * 5 / 8 + 1;
        int x = MilitaryRegions.x(key) * width + width / 2, z = MilitaryRegions.z(key) * width + width / 2;
        int room = MilitaryConfig.civilianRegionCap;
        for (Occupation neighbor : data.inBounds(x - radius, z - radius, x + radius, z + radius)) {
            if (regions.key(world, neighbor.flagPos[0], neighbor.flagPos[2]) != key) continue;
            for (Occupation.CivilianSlot resident : neighbor.civilians.values()) if (resident.entity != null) room--;
            if (room <= 0) return 0;
        }
        return room;
    }

    private static boolean place(World world, Occupation post, EntityCivilian civilian, int slot) {
        int[] points = post.civilianActivities;
        for (int i = 0; i < points.length / 3; i++) {
            int index = (slot + i) % (points.length / 3) * 3;
            if (standing(world, points[index], points[index + 1], points[index + 2])
                    && position(world, civilian, points[index], points[index + 1], points[index + 2])) return true;
        }
        ChunkCoordinates space = MilitaryOccupation.findSpace(world, post.flagPos[0], post.flagPos[1], post.flagPos[2],
                2, Math.max(4, Math.min(post.footprint, 12)), true, civilian);
        return space != null && standing(world, space.posX, space.posY, space.posZ)
                && position(world, civilian, space.posX, space.posY, space.posZ);
    }

    private static boolean position(World world, EntityLiving civilian, int x, int y, int z) {
        civilian.setLocationAndAngles(x + .5, y, z + .5, world.rand.nextFloat() * 360, 0);
        return world.checkNoEntityCollision(civilian.boundingBox)
                && world.getCollidingBoundingBoxes(civilian, civilian.boundingBox).isEmpty();
    }

    static boolean standing(World world, int x, int y, int z) {
        return y > 1 && y < world.getActualHeight() - 2 && MilitarySites.loadedChunk(world, x >> 4, z >> 4) != null
                && world.isSideSolid(x, y - 1, z, ForgeDirection.UP)
                && world.isAirBlock(x, y, z) && world.isAirBlock(x, y + 1, z)
                && world.getBlock(x, y - 1, z) != net.minecraft.init.Blocks.cactus;
    }

    static void died(EntityCivilian civilian) {
        WorldSavedData_Flag data = WorldSavedData_Flag.get(civilian.worldObj);
        Occupation post = data.byId(civilian.settlement());
        if (post == null) return;
        Occupation.CivilianSlot slot = post.civilians.get(civilian.slot());
        if (slot == null || !civilian.getUniqueID().equals(slot.entity)) return;
        slot.entity = null;
        slot.replacement = civilian.worldObj.getTotalWorldTime() + MilitaryConfig.civilianReplacementTicks;
        data.markDirty();
    }
}
