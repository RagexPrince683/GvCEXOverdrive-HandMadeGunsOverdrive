package hmggvcmob.military;

import com.glowingfederal.uqe.api.*;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.*;

import static hmggvcmob.military.QuestOperations.*;

final class QuestGivers {
    private QuestGivers() {}

    static void identify(Entity entity, MilitaryQuests.Contract draft) {
        draft.giverLocated = true;
        draft.giverDimension = entity.dimension;
        draft.gx = MathHelper.floor_double(entity.posX);
        draft.gy = MathHelper.floor_double(entity.posY);
        draft.gz = MathHelper.floor_double(entity.posZ);
        draft.giverRole = MilitaryQuests.role(entity);
        draft.entity = entity.getUniqueID();
        Occupation site = entity instanceof EntityMilitaryTrader ? ((EntityMilitaryTrader)entity).post()
                : entity instanceof EntityCivilian ? ((EntityCivilian)entity).home()
                : WorldSavedData_Flag.get(entity.worldObj).atTerritory(entity.posX, entity.posZ);
        if (site != null) draft.giverSite = site.id;
        if (entity instanceof EntityMilitaryTrader) {
            Occupation.TraderLocation station = ((EntityMilitaryTrader)entity).location();
            if (station != null) draft.station = station.key;
        }
    }

    static Map<String, String> fields(MilitaryQuests.Contract draft) {
        Map<String, String> data = new LinkedHashMap<>();
        World world = DimensionManager.getWorld(draft.giverDimension);
        Occupation site = world == null || draft.giverSite == null ? null : WorldSavedData_Flag.get(world).byId(draft.giverSite);
        put(data, "issuer", id(draft.issuer), "entity", id(draft.entity), "station", draft.station,
                "giverSite", id(draft.giverSite), "giverSettlement", site == null ? "" : site.displayName(),
                "giver", draft.provider.isEmpty() ? "Faction representative" : draft.provider, "giverRole", draft.giverRole,
                "known", Boolean.toString(draft.giverLocated), "giverDimension", Integer.toString(draft.giverDimension),
                "gx", Integer.toString(draft.gx), "gy", Integer.toString(draft.gy), "gz", Integer.toString(draft.gz));
        data.put("giverRoleName", draft.giverRole.replace('_', ' '));
        data.put("giverPost", site == null ? "" : " \u00b7 " + site.displayName());
        return data;
    }

    static void findLegacy(EntityPlayerMP player, MilitaryQuests.Contract old) {
        if (old.issuer == null) return;
        for (WorldServer world : MinecraftServer.getServer().worldServers) {
            if (world == null) continue;
            Entity entity = loaded(world, old.issuer);
            if (entity != null && MilitaryQuests.faction(entity).equals(old.faction)) {
                identify(entity, old);
                return;
            }
            for (Occupation site : WorldSavedData_Flag.get(world).settlements()) {
                for (Occupation.TraderLocation station : site.traders()) {
                    if (old.issuer.equals(stationId(site, station))) {
                        stationFields(old, world, site, station);
                        return;
                    }
                }
            }
        }
        old.entity = old.issuer;
        old.giverDimension = player.dimension;
    }

    private static UUID stationId(Occupation site, Occupation.TraderLocation station) {
        return UUID.nameUUIDFromBytes((site.id + "/" + station.key).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static Entity loaded(World world, UUID id) {
        if (world == null || id == null) return null;
        for (Object candidate : world.loadedEntityList) {
            Entity entity = (Entity)candidate;
            if (id.equals(entity.getUniqueID())) return entity;
        }
        return null;
    }

    private static void stationFields(MilitaryQuests.Contract draft, World world, Occupation site, Occupation.TraderLocation station) {
        draft.issuer = stationId(site, station);
        draft.entity = station.entity;
        draft.giverSite = site.id;
        draft.station = station.key;
        draft.giverRole = station.role;
        draft.giverLocated = station.y > 0;
        draft.giverDimension = world.provider.dimensionId;
        draft.gx = station.x;
        draft.gy = station.y;
        draft.gz = station.z;
    }

    static void refresh(QuestAPI api, QuestAPI.Player owner, EntityPlayerMP player, QuestView quest, Map<String, String> data) {
        if (quest.objectives.stream().noneMatch(step -> "report".equals(step.id) && "ACTIVE".equals(step.state))) return;
        String faction = data.get("faction"), stationKey = data.get("station");
        World world = DimensionManager.getWorld(number(data, "giverDimension"));
        if (world == null) return;
        UUID siteId = uuid(data, "giverSite");
        Occupation site = siteId == null ? null : WorldSavedData_Flag.get(world).byId(siteId);
        if (!stationKey.isEmpty()) {
            Occupation.TraderLocation station = site == null ? null : site.trader(stationKey);
            if (station != null && site.occupied() && faction.equals(site.traderFaction(station))) {
                if (number(data, "gx") != station.x || number(data, "gy") != station.y || number(data, "gz") != station.z
                        || !Objects.equals(uuid(data, "entity"), station.entity)) {
                    MilitaryQuests.Contract draft = giver(data);
                    stationFields(draft, world, site, station);
                    updateGiver(api, owner, quest, fields(draft));
                }
                return;
            }
        } else {
            UUID entityId = uuid(data, "entity");
            Entity entity = loaded(world, entityId);
            if (entity != null && entity.isEntityAlive() && faction.equals(MilitaryQuests.faction(entity))) {
                if (!(entity instanceof EntityMilitaryUnit) || ((EntityMilitaryUnit)entity).owner() == null) {
                    int dx = MathHelper.floor_double(entity.posX) - number(data, "gx");
                    int dz = MathHelper.floor_double(entity.posZ) - number(data, "gz");
                    if (!Boolean.parseBoolean(data.get("known")) || dx * dx + dz * dz >= 16) {
                        MilitaryQuests.Contract draft = giver(data);
                        draft.issuer = MilitaryQuests.issuer(entity);
                        draft.provider = MilitaryQuests.providerName(entity);
                        identify(entity, draft);
                        updateGiver(api, owner, quest, fields(draft));
                    }
                    return;
                }
            }
            if (entity == null && Boolean.parseBoolean(data.get("known")) && !Boolean.parseBoolean(data.get("giverDead"))) {
                int x = number(data, "gx"), z = number(data, "gz");
                // An unloaded issuer stays valid. Check absence only while a player is close enough to have loaded the area.
                if (player.worldObj != world || player.getDistanceSq(x, number(data, "gy"), z) > 24 * 24
                        || !world.getChunkProvider().chunkExists(x >> 4, z >> 4)) return;
            }
        }
        if (MilitaryEconomy.now() < longNumber(data, "replaceAfter")) return;
        List<Occupation> nearby = new ArrayList<>(WorldSavedData_Flag.get(world).near(
                number(data, "gx"), number(data, "gz"), 512));
        if (site != null) {
            nearby.remove(site);
            nearby.add(0, site);
        }
        for (Occupation candidate : nearby) {
            if (!candidate.occupied() || candidate.owner != null && !candidate.owner.equals(owner.id())) continue;
            Occupation.TraderLocation replacement = candidate.traders().stream()
                    .filter(station -> station.y > 0 && MilitaryCommerce.offersQuests(station.role)
                            && faction.equals(candidate.traderFaction(station)))
                    .min(Comparator.comparingInt(station -> priority(station.role))).orElse(null);
            if (replacement == null || id(stationId(candidate, replacement)).equals(data.get("issuer"))) continue;
            MilitaryQuests.Contract draft = giver(data);
            Entity current = loaded(world, replacement.entity);
            draft.provider = current == null ? MilitaryRelations.displayName(faction) + " representative" : MilitaryQuests.providerName(current);
            stationFields(draft, world, candidate, replacement);
            Map<String, String> update = fields(draft);
            update.put("giverDead", "false");
            updateGiver(api, owner, quest, update);
            if (MilitaryQuests.notifications()) player.addChatComponentMessage(new ChatComponentTranslation(
                    "gvc.operations.reassigned", draft.provider, candidate.displayName()));
            return;
        }
    }

    private static MilitaryQuests.Contract giver(Map<String, String> data) {
        MilitaryQuests.Contract draft = new MilitaryQuests.Contract(null, data.get("definition"),
                MilitaryQuests.Type.valueOf(data.get("type")), data.get("faction"));
        draft.provider = data.get("giver");
        return draft;
    }

    private static int priority(String role) {
        return "contract".equals(role) ? 0 : "quartermaster".equals(role) ? 1 : 2;
    }
}
