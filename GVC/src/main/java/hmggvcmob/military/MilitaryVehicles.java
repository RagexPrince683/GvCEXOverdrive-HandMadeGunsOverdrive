package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.Loader;
import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.ai.BattlefieldWithdrawal;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.vecmath.Vector3d;

/** GVCO personnel generation for MCHeli Overdrive ground vehicles. */
public final class MilitaryVehicles {
    private static final String NEXT_TRANSPORT = "GvcoNextTransport";
    private static final String SITE_POST = "GvcoGroundVehiclePost";
    private static final String SITE_FACTION = "GvcoSiteVehicleFaction";
    private static final String CREW_SQUAD = "GvcoGroundCrewSquad";
    private static final String CREW_OWNER = "GvcoGroundCrewOwner";
    private static final String CREW_FACTION = "GvcoGroundCrewFaction";
    private static final int DIRECT_FIRE = 1, INDIRECT_FIRE = 2, GUIDED_FIRE = 4;
    private static final String CREW_OFFER = "crew:";
    private static final int[] PARKING_RADII = {6, 10, 14, 18, 22};
    static final String[] CREW_TYPES = {"apc", "ifv", "tank", "light", "transport", "artillery", "emplacement", "anti_air"};
    static final String[] VEHICLE_TYPES = {"civilian", "military_transport", "truck", "technical", "armored_car",
            "apc", "ifv", "light_tank", "main_battle_tank", "tank_destroyer", "self_propelled_artillery",
            "static_artillery", "emplacement", "anti_air"};
    private static final Map<String, Map<String, String>> vehicles = new LinkedHashMap<>();
    private static final Map<Item, String> vehicleItems = new LinkedHashMap<>();
    private static final Map<String, Item> itemsById = new LinkedHashMap<>();
    private static final Map<String, Bay> bays = new LinkedHashMap<>();
    private static final Map<Entity, Control> controls = new WeakHashMap<>();
    private static final java.util.function.Predicate<Entity> OPERATOR_PRESENTATION = entity ->
            entity instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)entity).showsGroundOperator();
    private static final java.util.function.ToIntFunction<Entity> AIM_READER = entity ->
            entity instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit)entity).groundAim() : EntityMilitaryUnit.NO_GROUND_AIM;
    private static final java.util.function.ObjIntConsumer<Entity> AIM_WRITER = (entity, aim) -> {
        if (entity instanceof EntityMilitaryUnit) ((EntityMilitaryUnit)entity).setGroundAim(aim);
    };
    private static final java.util.function.Consumer<Entity> CONTROLLER = MilitaryVehicles::tick;
    private static final java.util.function.BiConsumer<Entity, Entity> ATTACK_LISTENER = MilitaryVehicles::onNativeAttack;
    private static final Set<Method> loggedFailures = new HashSet<>();
    private static Bridge bridge;

    private MilitaryVehicles() {}

    static void stop() {
        controls.clear();
        loggedFailures.clear();
    }

    static void load(Path directory) {
        bridge = null;
        vehicles.clear();
        vehicleItems.clear();
        itemsById.clear();
        bays.clear();
        if (!MilitaryConfig.groundVehicles || !Loader.isModLoaded("mcheli")) return;
        try {
            bridge = new Bridge();
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            FMLLog.warning("[GVC military] Ground vehicles require an MCHeli Overdrive build with its ground vehicle API: %s", unavailable);
            return;
        }
        call(bridge.registerOperatorPresentation, null, OPERATOR_PRESENTATION);
        call(bridge.registerOperatorAim, null, AIM_READER, AIM_WRITER);
        if (bridge.registerController != null) call(bridge.registerController, null, CONTROLLER);
        else FMLLog.warning("[GVC military] Native ground crew AI needs the matching MCHeli Overdrive build");
        call(bridge.registerAttackListener, null, ATTACK_LISTENER);
        Settings settings = MilitarySites.read(directory, "ground-vehicles.json", Settings.class, new Settings(), true);
        int loaded = 0;
        if (settings.factions != null) for (Map.Entry<String, Map<String, String>> entry : settings.factions.entrySet()) {
            if (!MilitaryRelations.isFaction(entry.getKey()) || entry.getValue() == null) continue;
            Map<String, String> roster = new LinkedHashMap<>();
            for (String category : VEHICLE_TYPES) {
                String id = entry.getValue().get(category);
                if (id == null || id.isEmpty()) continue;
                String actual = id.length() <= 96 ? call(bridge.category, "", id) : "";
                Item item = category.equals(actual) ? call(bridge.item, null, id) : null;
                if (item == null) {
                    FMLLog.warning("[GVC military] Ignored ground vehicle '%s' for %s/%s (content category: %s)",
                            id, entry.getKey(), category, actual.isEmpty() ? "missing or unsupported" : actual);
                    continue;
                }
                roster.put(category, id);
                vehicleItems.put(item, category);
                itemsById.put(id, item);
                loaded++;
            }
            vehicles.put(entry.getKey(), roster);
        }
        if (settings.sites != null) for (Map.Entry<String, Bay> entry : settings.sites.entrySet()) {
            MilitarySites.Definition site = MilitarySites.definition(entry.getKey());
            Bay bay = entry.getValue();
            if (site == null || bay == null || Math.abs((long)bay.x) >= site.width / 2 || Math.abs((long)bay.z) >= site.width / 2
                    || bay.turn < 0 || bay.turn > 3 || bay.categories == null || !validWeights(bay.categories)
                    || site.fieldwork || "RIG".equals(site.layout) || "DERELICT_RIG".equals(site.layout)) {
                FMLLog.warning("[GVC military] Ignored invalid ground vehicle bay for '%s' in ground-vehicles.json", entry.getKey());
            } else bays.put(entry.getKey(), bay);
        }
        FMLLog.info("[GVC military] MCHeli Overdrive ground vehicles ready (%d vehicles across %d faction rosters, %d sites)",
                loaded, vehicles.size(), bays.size());
    }

    private static boolean validWeights(Map<String, Integer> weights) {
        if (weights.isEmpty() || weights.size() > VEHICLE_TYPES.length) return false;
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            if (!java.util.Arrays.asList(VEHICLE_TYPES).contains(entry.getKey()) || entry.getValue() == null
                    || entry.getValue() < 1 || entry.getValue() > 1000) return false;
        }
        return true;
    }

    /** The configured MCHeli ID for the faction's category, or the empty string if unavailable. */
    public static String vehicleId(String faction, String category) {
        Map<String, String> roster = vehicles.get(faction);
        return roster == null ? "" : roster.getOrDefault(category, "");
    }

    static String saleCategory(Item item) { return vehicleItems.get(item); }

    static boolean offersVehicle(String faction, Item item, String category) {
        String id = vehicleId(faction, category);
        return item == itemsById.get(id);
    }

    static boolean isCrewOffer(String id) {
        return id.startsWith(CREW_OFFER) && java.util.Arrays.asList(VEHICLE_TYPES).contains(id.substring(CREW_OFFER.length()));
    }

    static List<CrewOffer> crewOffers(EntityPlayer player, EntityMilitaryTrader trader) {
        List<CrewOffer> offers = new ArrayList<>();
        if (!canDeployAdminCrew() || bridge.stationCount == null || trader.post().isUnderground()) return offers;
        for (String category : VEHICLE_TYPES) {
            CrewOffer offer = crewOffer(player, trader, category);
            if (offer != null) offers.add(offer);
        }
        return offers;
    }

    private static CrewOffer crewOffer(EntityPlayer player, EntityMilitaryTrader trader, String category) {
        String faction = trader.faction();
        String id = vehicleId(faction, category);
        Item item = itemsById.get(id);
        if (item == null) return null;
        int count = call(bridge.stationCount, 0, id);
        if (count == 0) return null;
        UnitPresets.Preset preset = preset(faction, true);
        if (preset == null) return null;
        ItemStack stack = new ItemStack(item);
        MilitaryCommerce.VehiclePrice vehicle = MilitaryCommerce.recruitmentVehiclePrice(player, trader, stack);
        if (vehicle == null) return null;
        int required = Math.max(vehicle.reputation, MilitaryRelations.requirement(preset));
        String lock = MilitaryRecruitment.lock(player, preset);
        if (lock.isEmpty() && MilitaryRelations.playerRelation(player, faction) < required) lock = "reputation_locked";
        long cost = vehicle.coins + (long)count * MilitaryRecruitment.price(player.getUniqueID(), preset);
        return new CrewOffer(CREW_OFFER + category, id, stack, preset, count, cost, required, lock);
    }

    static String hireCrewOffer(EntityPlayer player, EntityMilitaryTrader trader, String key) {
        if (!canDeployAdminCrew() || bridge.stationCount == null) return "unavailable";
        CrewOffer offer = crewOffer(player, trader, key.substring(CREW_OFFER.length()));
        if (offer == null) return "unavailable";
        if (!offer.lock.isEmpty()) return offer.lock;
        UUID owner = player.getUniqueID();
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner);
        if (offer.count > MilitaryConfig.playerLimit - account.activeCount()) return "limit";
        if (offer.cost > account.currency) return "funds";
        Entity vehicle = parkCrewOffer(trader, offer.vehicle);
        if (vehicle == null) return "crew_no_parking";
        if (call(bridge.vacant, new int[0], vehicle).length == offer.count
                && call(bridge.setOwner, false, vehicle, owner)
                && staff(vehicle, offer.preset, owner, offer.cost, false) == offer.count) return "crew_vehicle_hired";
        vehicle.setDead();
        return "crew_unavailable";
    }

    private static Entity parkCrewOffer(EntityMilitaryTrader trader, String id) {
        Occupation post = trader.post();
        if (post.isUnderground() || post.state == Occupation.State.CONTESTED || post.attacked) return null;
        Occupation.TraderLocation source = trader.location();
        if (post.entrance.length == 3 && Math.hypot(post.entrance[0] - source.x, post.entrance[2] - source.z) <= 28) {
            Entity vehicle = parkAt(trader.worldObj, post, id, post.entrance[0], post.entrance[2],
                    post.entrance[1] - 1, post.approach * 90F);
            if (vehicle != null) return vehicle;
        }
        for (int radius : PARKING_RADII) {
            for (int bearing = 0; bearing < 8; bearing++) {
                double angle = bearing * Math.PI / 4;
                int x = source.x - (int)Math.round(Math.sin(angle) * radius);
                int z = source.z + (int)Math.round(Math.cos(angle) * radius);
                Entity vehicle = parkAt(trader.worldObj, post, id, x, z, source.y - 1, bearing * 45F);
                if (vehicle != null) return vehicle;
            }
        }
        return null;
    }

    private static Entity parkAt(World world, Occupation post, String id, int x, int z, int ground, float yaw) {
        if (!post.contains(x + .5, z + .5) || !world.blockExists(x, ground, z)) return null;
        int y = MilitarySiteLayout.surfaceTop(world, x, z);
        if (Math.abs(y - ground) > 2) return null;
        AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(x - 16, 0, z - 16, x + 17, world.getActualHeight(), z + 17);
        return call(bridge.place, null, world, id, x, y, z, yaw, bounds);
    }

    static final class CrewOffer {
        final String key, vehicle, lock;
        final ItemStack stack;
        final UnitPresets.Preset preset;
        final int count, required;
        final long cost;

        CrewOffer(String key, String vehicle, ItemStack stack, UnitPresets.Preset preset, int count,
                  long cost, int required, String lock) {
            this.key = key;
            this.vehicle = vehicle;
            this.stack = stack;
            this.preset = preset;
            this.count = count;
            this.cost = cost;
            this.required = required;
            this.lock = lock;
        }
    }

    static void place(MilitarySiteLayout layout, Occupation post) {
        if (bridge == null) return;
        String faction = post.faction();
        Bay bay = bays.get(layout.site.id);
        if (bay == null) return;
        Map<String, String> roster = vehicles.get(faction);
        if (roster == null) return;
        Map<String, Integer> choices = new LinkedHashMap<>(bay.categories);
        choices.keySet().retainAll(roster.keySet());
        if (choices.isEmpty()) return;
        Random selection = MilitarySites.random(layout.world, layout.x, layout.z, 0x63C172DA28BA5B79L);
        int draw = selection.nextInt(choices.values().stream().mapToInt(Integer::intValue).sum());
        String id = "";
        for (Map.Entry<String, Integer> entry : choices.entrySet()) {
            if ((draw -= entry.getValue()) < 0) {
                id = roster.get(entry.getKey());
                break;
            }
        }
        int[] spot = layout.point(bay.x, 0, bay.z);
        AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(layout.x - layout.r + 1, 0, layout.z - layout.r + 1,
                layout.x + layout.r, layout.world.getActualHeight(), layout.z + layout.r);
        float yaw = ((layout.turn + bay.turn + 2) & 3) * 90F;
        Entity vehicle = call(bridge.place, null, layout.world, id, spot[0], spot[1], spot[2], yaw, bounds);
        if (vehicle != null) {
            vehicle.getEntityData().setString(SITE_FACTION, faction);
            vehicle.getEntityData().setString(SITE_POST, post.id.toString());
            int crew = MilitaryConfig.autoCrewAtSites ? staff(vehicle, faction, null) : 0;
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] Parked %s for %s at %s (%d crew)",
                    id, faction, layout.site.id, crew);
        } else if (MilitaryConfig.diagnostics) {
            FMLLog.info("[GVC military] Parking blocked for %s at %s (%d, %d, %d)", id, layout.site.id, spot[0], spot[1], spot[2]);
        }
    }

    /** Returns the recruitment category, or an empty string for vehicles without GVCO crew stations. */
    public static String crewType(Entity vehicle) {
        return bridge == null ? "" : call(bridge.crewType, "", vehicle);
    }

    /** Generates one GVCO squad in vacant native operating stations. Call on the logical server thread. */
    public static int staff(Entity vehicle, String faction, UUID owner) {
        MilitarySystem.requireServerThread();
        if (bridge == null || vehicle == null || vehicle.worldObj.isRemote || crewType(vehicle).isEmpty()) return 0;
        UnitPresets.Preset preset = preset(faction, false);
        return preset == null ? 0 : staff(vehicle, preset, owner, 0, owner == null);
    }

    static boolean canDeployAdminCrew() {
        return bridge != null && bridge.registerController != null && bridge.stockDeployment != null;
    }

    static UnitPresets.Preset adminCrewPreset(String faction) {
        if (!MilitaryRelations.available(faction)) return null;
        UnitPresets.Preset preferred = preset(faction, false);
        // Factions can define personnel without using them as automatic reinforcements.
        return preferred != null ? preferred : bestPreset(faction, UnitPresets.all());
    }

    static int staffAdmin(Entity vehicle, UnitPresets.Preset preset, UUID owner) {
        MilitarySystem.requireServerThread();
        if (!canDeployAdminCrew() || crewType(vehicle).isEmpty()) return 0;
        int count = staff(vehicle, preset, owner, 0, true);
        if (count > 0) call(bridge.stockDeployment, null, vehicle);
        return count;
    }

    static boolean stationAdminCrew(Entity vehicle) {
        MilitarySystem.requireServerThread();
        if (!canDeployAdminCrew()) return false;
        PlatoonOBJ squad = assignedSquad(vehicle);
        if (squad == null) return false;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            EntityMilitaryUnit operator = assignedOperator(vehicle, occupant);
            if (operator == null || operator.getPlatoon() != squad) continue;
            station(vehicle, squad, true);
            call(bridge.stockDeployment, null, vehicle);
            controls.remove(vehicle);
            return true;
        }
        return false;
    }

    static int spawnAdminCrew(EntityPlayer player, String vehicleId, UnitPresets.Preset preset) {
        MilitarySystem.requireServerThread();
        if (!canDeployAdminCrew()) return 0;
        Vec3 eye = lookOrigin(player);
        Vec3 look = player.getLook(1);
        MovingObjectPosition surface = player.worldObj.rayTraceBlocks(eye, eye.addVector(look.xCoord * 8, look.yCoord * 8, look.zCoord * 8));
        if (surface == null || surface.sideHit != 1) return 0;
        int x = surface.blockX, y = surface.blockY, z = surface.blockZ;
        AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(x - 16, 0, z - 16,
                x + 17, player.worldObj.getActualHeight(), z + 17);
        float yaw = ((MathHelper.floor_double(player.rotationYaw / 90.0 + .5) & 3) - 1) * 90F;
        Entity vehicle = call(bridge.place, null, player.worldObj, vehicleId, x, y, z, yaw, bounds);
        if (vehicle == null) return 0;
        int count = staffAdmin(vehicle, preset, null);
        if (count == 0) vehicle.setDead();
        return count;
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost, boolean patrol) {
        int[] seats = call(bridge.vacant, new int[0], vehicle);
        if (seats.length == 0) return 0;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = owner == null ? null : economy.account(owner);
        if (account != null && (seats.length > MilitaryConfig.playerLimit - account.activeCount() || account.currency < cost)) return 0;

        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        PlatoonOBJ squad = assignedSquad(vehicle);
        if (squad != null && (!preset.faction.equals(vehicle.getEntityData().getString(CREW_FACTION))
                || !Objects.equals(owner, MilitaryEconomy.parseUuid(vehicle.getEntityData().getString(CREW_OWNER))))) return 0;
        int assignedOccupants = 0;
        for (Entity occupant : occupants) {
            if (!(occupant instanceof EntityMilitaryUnit)) continue;
            EntityMilitaryUnit member = (EntityMilitaryUnit)occupant;
            if (member.isGroundPassenger()) continue;
            if (!vehicle.getUniqueID().equals(member.groundVehicle()) || !preset.faction.equals(member.faction())
                    || !Objects.equals(owner, member.owner())) return 0;
            if (member.getPlatoon() != null) squad = member.getPlatoon();
            assignedOccupants++;
        }
        if (squad != null && squad.size() > assignedOccupants) return 0;
        List<EntityMilitaryUnit> crew = new ArrayList<>();
        String qualification = crewType(vehicle);
        for (int seat : seats) {
            EntityMilitaryUnit unit = new EntityMilitaryUnit(vehicle.worldObj);
            unit.setLocationAndAngles(vehicle.posX, vehicle.posY, vehicle.posZ, vehicle.rotationYaw, 0);
            unit.configure(preset, owner, null);
            boolean spawned = vehicle.worldObj.spawnEntityInWorld(unit);
            if (spawned) crew.add(unit);
            if (!spawned || !mount(vehicle, unit, seat)) {
                for (EntityMilitaryUnit member : crew) {
                    if (member.ridingEntity != null) member.mountEntity(null);
                    member.setDead();
                }
                return 0;
            }
            unit.assignGroundVehicle(vehicle.getUniqueID(), seat);
            unit.qualifyForVehicle(qualification);
        }
        if (squad == null) {
            squad = PlatoonOBJ.create(crew.get(0));
            station(vehicle, squad, patrol);
        }
        bindSquad(vehicle, squad, preset.faction, owner);
        if (account != null) account.currency -= cost;
        for (EntityMilitaryUnit unit : crew) {
            unit.setPlatoon(squad);
            if (account != null) economy.recruit(unit, preset);
        }
        return crew.size();
    }

    private static void station(Entity vehicle, PlatoonOBJ squad, boolean patrol) {
        PlatoonOrder order = patrol && !"static".equals(movementStatus(vehicle)) ? PlatoonOrder.Defend : PlatoonOrder.Hold;
        squad.order(order, vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ);
    }

    static String hire(EntityPlayer player, String requested) {
        Entity vehicle = lookedAt(player);
        if (vehicle == null) return "crew_target";
        String type = crewType(vehicle);
        if (type.isEmpty() || !type.equals(requested)) return "crew_type";
        UUID owner = player.getUniqueID();
        UUID registered = call(bridge.owner, null, vehicle);
        String siteFaction = vehicle.getEntityData().getString(SITE_FACTION);
        if (registered != null && !registered.equals(owner)
                || registered == null && !siteFaction.isEmpty() && MilitaryRelations.hostileToPlayer(owner, siteFaction)) return "denied";
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (registered == null && occupant instanceof EntityPlayer && occupant != player) return "denied";
        }
        EntityMilitaryTrader trader = null;
        double distance = 64;
        for (Object nearby : player.worldObj.getEntitiesWithinAABB(EntityMilitaryTrader.class, player.boundingBox.expand(8, 8, 8))) {
            EntityMilitaryTrader candidate = (EntityMilitaryTrader)nearby;
            double next = player.getDistanceSqToEntity(candidate);
            if (next <= distance && MilitaryRecruitment.permitted(player, candidate, candidate.post())
                    && MilitaryTraders.canRecruit(candidate.location().role)) {
                trader = candidate;
                distance = next;
            }
        }
        if (trader == null) return "trader";
        UnitPresets.Preset preset = preset(trader.faction(), true);
        if (preset == null) return "unavailable";
        String lock = MilitaryRecruitment.lock(player, preset);
        if (!lock.isEmpty()) return lock;
        int count = call(bridge.vacant, new int[0], vehicle).length;
        if (count == 0) return "crew_full";
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner);
        if (count > MilitaryConfig.playerLimit - account.activeCount()) return "limit";
        long price = (long)count * MilitaryRecruitment.price(owner, preset);
        if (account.currency < price) return "funds";
        return staff(vehicle, preset, owner, price, false) > 0 ? "crew_hired" : "crew_full";
    }

    private static UnitPresets.Preset preset(String faction, boolean hire) {
        return bestPreset(faction, UnitPresets.pool(faction, !hire));
    }

    private static UnitPresets.Preset bestPreset(String faction, Iterable<UnitPresets.Preset> options) {
        UnitPresets.Preset best = null;
        for (UnitPresets.Preset option : options) {
            if (!faction.equals(option.faction)) continue;
            if (best == null || option.tier < best.tier || option.tier == best.tier && option.recruitmentCost < best.recruitmentCost) best = option;
        }
        return best;
    }

    private static Vec3 lookOrigin(EntityPlayer player) {
        return Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
    }

    static Entity lookedAt(EntityPlayer player) {
        if (bridge == null) return null;
        Vec3 eye = lookOrigin(player);
        Vec3 direction = player.getLook(1);
        Vec3 end = eye.addVector(direction.xCoord * 8, direction.yCoord * 8, direction.zCoord * 8);
        MovingObjectPosition obstruction = player.worldObj.rayTraceBlocks(Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord), end);
        double distance = obstruction == null ? 8 : obstruction.hitVec.distanceTo(eye);
        Entity result = null;
        AxisAlignedBB query = player.boundingBox.addCoord(direction.xCoord * 8, direction.yCoord * 8, direction.zCoord * 8).expand(1, 1, 1);
        for (Object entry : player.worldObj.getEntitiesWithinAABBExcludingEntity(player, query)) {
            Entity entity = (Entity)entry;
            if (!call(bridge.isGroundVehicle, false, entity)) continue;
            MovingObjectPosition hit = entity.boundingBox.expand(.15, .15, .15).calculateIntercept(eye, end);
            if (hit != null && hit.hitVec.distanceTo(eye) < distance) {
                distance = hit.hitVec.distanceTo(eye);
                result = entity;
            }
        }
        return result;
    }

    static boolean mount(Entity vehicle, EntityMilitaryUnit unit, int seat) {
        if (bridge == null || !call(bridge.mount, false, vehicle, unit, seat, true, unit.isGroundPassenger())) return false;
        unit.rememberGroundVehicle(vehicle);
        return true;
    }

    static void clearRiderPersistence(EntityMilitaryUnit unit) {
        if (bridge != null) call(bridge.clearRiderPersistence, null, unit);
    }

    static Entity vehicleOf(Entity mount) {
        return bridge == null || mount == null ? null : call(bridge.vehicleOf, null, mount);
    }

    static void restoreMount(EntityMilitaryUnit unit, UUID id, int seat) {
        if (bridge == null) return;
        Entity riding = unit.ridingEntity;
        Entity last = unit.lastGroundVehicle();
        if (last != null && id.equals(last.getUniqueID()) && (last.isDead || call(bridge.destroyed, false, last))) {
            unit.assignGroundVehicle(null, -1);
            if (riding != null && vehicleOf(riding) == last) unit.mountEntity(null);
            return;
        }
        if (riding != null) {
            Entity vehicle = vehicleOf(riding);
            if (vehicle != null && id.equals(vehicle.getUniqueID())) unit.rememberGroundVehicle(vehicle);
            return;
        }
        for (Object nearby : unit.worldObj.getEntitiesWithinAABBExcludingEntity(unit, unit.boundingBox.expand(6, 4, 6))) {
            Entity vehicle = (Entity)nearby;
            if (id.equals(vehicle.getUniqueID())) {
                if (mount(vehicle, unit, seat) || unit.isGroundPassenger()) return;
                Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
                // An earlier crew recovery or a player can occupy the saved station.
                // Wait for native seats to initialize before trying a spare station.
                if (seat >= 0 && seat < occupants.length && occupants[seat] != null) {
                    for (int vacant : call(bridge.vacant, new int[0], vehicle)) {
                        if (mount(vehicle, unit, vacant)) {
                            unit.assignGroundVehicle(id, vacant);
                            break;
                        }
                    }
                }
                return;
            }
        }
    }

    private static PlatoonOBJ assignedSquad(Entity vehicle) {
        return PlatoonOBJ.find(vehicle.worldObj, MilitaryEconomy.parseUuid(vehicle.getEntityData().getString(CREW_SQUAD)));
    }

    private static void bindSquad(Entity vehicle, PlatoonOBJ squad, String faction, UUID owner) {
        vehicle.getEntityData().setString(CREW_SQUAD, squad.id().toString());
        vehicle.getEntityData().setString(CREW_FACTION, faction);
        vehicle.getEntityData().setString(CREW_OWNER, owner == null ? "" : owner.toString());
    }

    static ChatComponentText debug(Entity vehicle) {
        Control control = controls.get(vehicle);
        PlatoonOBJ squad = assignedSquad(vehicle);
        StringBuilder seats = new StringBuilder();
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        for (int i = 0; i < occupants.length; i++) {
            Entity rider = occupants[i];
            if (i > 0) seats.append(", ");
            seats.append(i).append('=').append(rider == null ? "vacant" : rider.getCommandSenderName());
        }
        String recent = control == null ? "controller has no update" : "target=" + control.targetId + " navigation=" + control.navigation
                + " weapons=" + control.weapons + " lastUpdate=" + control.tick + " lastShot=" + control.lastShot;
        return new ChatComponentText("Vehicle " + vehicle.getUniqueID() + " squad=" + (squad == null ? "unassigned" : squad.id())
                + " order=" + (squad == null ? "-" : squad.getOrder()) + " seats [" + seats + "] " + recent);
    }

    static Object[] inspect(Entity vehicle) {
        PlatoonOBJ squad = assignedSquad(vehicle);
        int occupied = 0;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (occupant instanceof EntityMilitaryUnit && !((EntityMilitaryUnit)occupant).isGroundPassenger()) occupied++;
        }
        UUID owner = call(bridge.owner, null, vehicle);
        String type = crewType(vehicle);
        return new Object[]{new net.minecraft.util.ChatComponentTranslation("gvc.military.crew.type." + (type.isEmpty() ? "none" : type)),
                occupied, call(bridge.vacant, new int[0], vehicle).length,
                squad == null ? "—" : squad.id().toString(), owner == null ? "—" : owner.toString()};
    }

    static boolean assign(Entity vehicle, EntityPlayer player, UUID squadId) {
        if (!player.getUniqueID().equals(call(bridge.owner, null, vehicle)) || assignedSquad(vehicle) != null) return false;
        PlatoonOBJ squad = PlatoonOBJ.find(vehicle.worldObj, squadId);
        int[] seats = call(bridge.vacant, new int[0], vehicle);
        if (squad == null || squad.size() == 0 || squad.size() > seats.length) return false;
        String type = crewType(vehicle);
        List<EntityMilitaryUnit> units = new ArrayList<>();
        if (!squad.allLoadedMembersMatch(entity -> {
            if (!(entity instanceof EntityMilitaryUnit)) return false;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
            if (!unit.canBeCommandedBy(player) || !type.equals(unit.vehicleQualification()) || unit.groundVehicle() != null
                    || unit.ridingEntity != null || !unit.isEntityAlive() || unit.getDistanceSqToEntity(vehicle) > 64
                    || !unit.canEntityBeSeen(vehicle)) return false;
            units.add(unit);
            return true;
        })) return false;
        for (int i = 0; i < units.size(); i++) {
            EntityMilitaryUnit unit = units.get(i);
            if (!mount(vehicle, unit, seats[i])) {
                for (int j = 0; j < i; j++) {
                    EntityMilitaryUnit mounted = units.get(j);
                    mounted.assignGroundVehicle(null, -1);
                    mounted.mountEntity(null);
                }
                return false;
            }
            unit.assignGroundVehicle(vehicle.getUniqueID(), seats[i]);
        }
        bindSquad(vehicle, squad, units.get(0).faction(), player.getUniqueID());
        return true;
    }

    private static void onNativeAttack(Entity vehicle, Entity source) {
        if (bridge == null || !MilitaryConfig.operateGroundVehicles) return;
        EntityLivingBase attacker = MilitarySystem.combatAttacker(source);
        if (attacker == null || !attacker.isEntityAlive() || vehicleOf(attacker.ridingEntity) == vehicle) return;
        PlatoonOBJ squad = assignedSquad(vehicle);
        if (squad == null) return;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            EntityMilitaryUnit crew = assignedOperator(vehicle, occupant);
            if (crew == null) continue;
            if (crew.isOnSameTeam(attacker) || (attacker instanceof EntityPlayer
                    ? attacker.getUniqueID().equals(crew.owner()) : crew.is_this_entity_friend(attacker))) return;
            long now = vehicle.worldObj.getTotalWorldTime();
            squad.reportThreat(attacker, now);
            controls.computeIfAbsent(vehicle, ignored -> new Control()).withdrawal.hit(attacker, now);
            return;
        }
    }

    private static void tick(Entity vehicle) {
        if (bridge == null || !MilitaryConfig.operateGroundVehicles) return;
        String faction = vehicle.getEntityData().getString(CREW_FACTION);
        if (faction.isEmpty()) return;
        UUID owner = MilitaryEconomy.parseUuid(vehicle.getEntityData().getString(CREW_OWNER));
        PlatoonOBJ squad = assignedSquad(vehicle);
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        EntityMilitaryUnit member = null;
        for (Entity occupant : occupants) {
            EntityMilitaryUnit crew = assignedOperator(vehicle, occupant);
            if (crew == null || !faction.equals(crew.faction()) || !Objects.equals(owner, crew.owner())) continue;
            if (member == null) member = crew;
            if (squad == null) {
                PlatoonOBJ existing = crew.getPlatoon();
                if (existing != null && existing.allLoadedMembersMatch(unit -> assignedOperator(vehicle, unit) != null)) {
                    squad = existing;
                } else {
                    squad = PlatoonOBJ.create(crew);
                    if (existing != null) {
                        Vector3d last = existing.groundOrderPosition(vehicle.worldObj);
                        if (last != null && existing.getOrder() != PlatoonOrder.Follow) {
                            squad.order(existing.getOrder(), last.x, last.y, last.z);
                        }
                        squad.setCeaseFire(existing.ceasesFire());
                    }
                }
                bindSquad(vehicle, squad, faction, owner);
            }
            if (crew.getPlatoon() != squad) crew.setPlatoon(squad);
        }
        Control control = controls.computeIfAbsent(vehicle, ignored -> new Control());
        long now = vehicle.worldObj.getTotalWorldTime();
        if (member == null) {
            // Independent riders may restore before their crew on world load.
            if (control.unstaffedSince < 0) control.unstaffedSince = now;
            if (MilitaryConfig.infantryTransport && !(occupants.length > 0 && occupants[0] instanceof EntityPlayer
                    && occupants[0].isEntityAlive()) && now - control.unstaffedSince >= 40 && now >= control.nextTransport) {
                control.nextTransport = now + 20;
                dismount(vehicle, owner, false, true);
            }
            control.navigation = "no crew";
            control.weapons = "no NPC operator";
            return;
        }
        control.unstaffedSince = -1;
        if (control.tick == now) return;
        if (control.tick == Long.MIN_VALUE) {
            control.nextDecision = now + (vehicle.getEntityId() & 7);
            control.nextSeatChange = now + 40;
        }
        control.tick = now;
        if (control.category.isEmpty()) control.category = call(bridge.vehicleCategory, "", vehicle);
        PlatoonOrder order = squad.getOrder();
        boolean stationed = order == PlatoonOrder.Defend;
        int modes = fireModes();
        double range = call(bridge.awarenessRange, (double)MilitaryConfig.crewTargetRange,
                vehicle, (double)MilitaryConfig.crewTargetRange);
        EntityLivingBase target = living(vehicle.worldObj, control.targetId);
        EntityLivingBase previous = target;
        if (!validContact(vehicle, member, target, range)) target = null;
        if (now >= control.nextDecision || control.lastOrder != null && order != control.lastOrder) {
            control.nextDecision = now + MilitaryConfig.crewDecisionInterval + (vehicle.getEntityId() & 7);
            control.lastOrder = order;
            Entity[] available = occupants;
            if (MilitaryConfig.crewReassignment && occupants.length > 0 && assignedOperator(vehicle, occupants[0]) != null) {
                for (int seat : call(bridge.vacant, new int[0], vehicle)) {
                    if (seat == 0) continue;
                    if (available == occupants) available = occupants.clone();
                    available[seat] = occupants[0];
                }
            }
            target = acquire(vehicle, squad, member, available, modes, target, range,
                    control.tick - control.blockedSince >= 100 && !control.obstruction.isEmpty());
        }
        control.targetId = target == null ? -1 : target.getEntityId();
        if (target != previous) {
            control.obstruction = "";
            control.reposition = null;
            control.nextReposition = now;
            control.weaponAvailable = false;
            control.tracking = false;
        }

        Vector3d anchor = squad.groundOrderPosition(vehicle.worldObj);
        boolean takingCover = withdraw(vehicle, squad, member, occupants, control, anchor, order, stationed, now);
        if (takingCover != control.takingCover) {
            control.route.reset();
            control.takingCover = takingCover;
        }
        if (takingCover && control.withdrawal.fleeing(now)) target = null;
        EntityLivingBase fireTarget = AIInfantryTarget.canEngage(member, target, range + 6) ? target : null;
        if (takingCover || fireTarget == null || modes == 0) control.obstruction = "";
        Vector3d goal = takingCover ? control.withdrawal.goal() : stationed
                ? target != null && control.tracking ? null : stationPatrol(vehicle, control, anchor, now)
                : destination(vehicle, squad, control, order, target, anchor);
        if (!takingCover && MilitaryConfig.infantryTransport) goal = transport(vehicle, control, member, occupants, goal, order, target, now);
        if (MilitaryConfig.crewReassignment && now >= control.nextSeatChange) {
            if (replaceSeat(vehicle, occupants, goal != null, fireTarget, modes)) {
                control.nextSeatChange = now + MilitaryConfig.crewReplacementTicks;
                occupants = call(bridge.occupants, new Entity[0], vehicle);
            } else control.nextSeatChange = now + 10;
        }

        double arrival = order == PlatoonOrder.Follow ? Math.max(6, call(bridge.clearanceRadius, 1.0, vehicle) + 3) : 2.6;
        Vector3d leash = stationed && !control.withdrawal.fleeing(now) ? anchor : null;
        control.navigation = control.route.tick(vehicle, goal, arrival, leash);
        if (takingCover) control.navigation = control.withdrawal.state(now) + " (" + control.navigation + ")";
        control.weapons = squad.ceasesFire() ? "cease fire" : target == null ? "scanning" : "observing contact";
        String obstacle = "";
        boolean usingWeapon = false, aiming = false;
        StringBuilder status = fireTarget != null && modes != 0 ? new StringBuilder() : null;
        for (int seat = 0; seat < occupants.length; seat++) {
            EntityMilitaryUnit crew = assignedOperator(vehicle, occupants[seat]);
            if (crew == null || crew.getPlatoon() != squad) continue;
            if (status == null) {
                call(bridge.scan, null, vehicle, crew);
                continue;
            }
            String state = call(bridge.operate, "unavailable", vehicle, crew, fireTarget, modes);
            if (state.startsWith("fired ")) control.lastShot = now;
            if (state.startsWith("outside ") || state.startsWith("blocked ") || state.startsWith("no arc ")
                    || state.startsWith("out of range ")) obstacle = state;
            usingWeapon |= state.startsWith("fired ") || state.startsWith("cooldown ")
                    || state.startsWith("acquiring ") || state.startsWith("reloading ");
            aiming |= state.startsWith("aiming ");
            if (state.startsWith("no compatible ") || state.startsWith("no effective ")) call(bridge.scan, null, vehicle, crew);
            if (status.length() > 0) status.append(", ");
            status.append(seat).append('=').append(state);
        }
        if (status != null && status.length() > 0) control.weapons = status.toString();
        control.tracking = usingWeapon;
        control.weaponAvailable = usingWeapon || aiming || !obstacle.isEmpty();
        if (usingWeapon) {
            control.obstruction = "";
            control.reposition = null;
        } else if (!obstacle.isEmpty()) {
            if (control.obstruction.isEmpty()) control.blockedSince = now;
            control.obstruction = obstacle;
        } else if (!aiming) control.obstruction = "";
    }

    private static boolean withdraw(Entity vehicle, PlatoonOBJ squad, EntityMilitaryUnit member, Entity[] occupants,
                                    Control control, Vector3d anchor, PlatoonOrder order, boolean stationed, long now) {
        EntityLivingBase shared = squad.recentThreat(vehicle.worldObj);
        BattlefieldWithdrawal withdrawal = control.withdrawal;
        if (shared == null && withdrawal.recentAttacker(vehicle.worldObj) == null && !withdrawal.movingOffOrder()) return false;
        if (shared != null && withdrawal.recentAttacker(vehicle.worldObj) == null && !withdrawal.fleeing(now)) {
            withdrawal.hit(shared, now);
        }
        boolean routed = squad.isRouting(now) || member.getHealth() <= member.getMaxHealth() * .22F
                || call(bridge.healthFraction, 1F, vehicle) <= .18F;
        String movement = movementStatus(vehicle);
        if ("static".equals(movement) && !routed) return false;
        withdrawal.update(vehicle, member, shared, routed, order.holdsPosition() ? anchor : null,
                stationed ? MilitaryGroundNavigation.STATION_RADIUS : 4.5, 2.6,
                control.navigation.contains("waiting for clear route"), (x, y, z, yaw) -> sampleGround(vehicle, x, y, z, yaw));
        if (withdrawal.fleeing(now) && !"ready".equals(movement) && !"no NPC driver".equals(movement)) {
            for (Entity occupant : occupants) {
                if (!(occupant instanceof EntityMilitaryUnit) || shared == null) continue;
                ((EntityMilitaryUnit)occupant).getMoveToPositionMng().withdrawal().hit(shared, now);
            }
            dismount(vehicle, member.owner(), false, true);
            dismount(vehicle, member.owner(), false, false);
        }
        return withdrawal.movingOffOrder();
    }

    private static Vector3d stationPatrol(Entity vehicle, Control control, Vector3d anchor, long now) {
        if (anchor == null || "static".equals(movementStatus(vehicle))) return null;
        if (Math.hypot(control.stationAnchor.x - anchor.x, control.stationAnchor.z - anchor.z) > 1
                || Math.abs(control.stationAnchor.y - anchor.y) > 1) {
            control.stationAnchor.set(anchor);
            control.stationGoal = null;
            control.nextStation = now;
        }
        if (Math.hypot(anchor.x - vehicle.posX, anchor.z - vehicle.posZ) > MilitaryGroundNavigation.STATION_RADIUS) return anchor;
        if (control.stationGoal != null) {
            if (now < control.stationDeadline && !"arrived".equals(control.navigation)
                    && !"station boundary".equals(control.navigation)) return control.stationGoal;
            control.stationGoal = null;
            control.nextStation = now + 32;
        }
        if (now < control.nextStation) return null;
        control.nextStation = now + 48;
        double radius = Math.min(10, Math.max(6, call(bridge.clearanceRadius, 1.0, vehicle) + 2.5));
        for (int attempt = 0; attempt < 8; attempt++) {
            int heading = control.stationBearing++ & 7;
            double angle = heading * Math.PI / 4;
            double x = anchor.x + radius * Math.cos(angle), z = anchor.z + radius * Math.sin(angle);
            if (Math.hypot(x - vehicle.posX, z - vehicle.posZ) <= 3.4) continue;
            float yaw = (float)Math.toDegrees(Math.atan2(vehicle.posX - x, z - vehicle.posZ));
            double y = sampleGround(vehicle, x, anchor.y, z, yaw);
            if (!Double.isFinite(y)) continue;
            control.stationGoal = new Vector3d(x, y, z);
            control.stationDeadline = now + 125;
            return control.stationGoal;
        }
        return null;
    }

    private static EntityMilitaryUnit assignedOperator(Entity vehicle, Entity occupant) {
        if (!(occupant instanceof EntityMilitaryUnit) || !occupant.isEntityAlive()) return null;
        EntityMilitaryUnit member = (EntityMilitaryUnit)occupant;
        return !member.isGroundPassenger() && vehicle.getUniqueID().equals(member.groundVehicle())
                && vehicleOf(member.ridingEntity) == vehicle ? member : null;
    }

    private static EntityLivingBase living(World world, int id) {
        Entity entity = id < 0 ? null : world.getEntityByID(id);
        return entity instanceof EntityLivingBase ? (EntityLivingBase)entity : null;
    }

    private static boolean validContact(Entity vehicle, EntityMilitaryUnit member, EntityLivingBase target, double range) {
        return target != null && target != member && target.worldObj == vehicle.worldObj && target.isEntityAlive()
                && vehicle.getDistanceSqToEntity(target) <= range * range
                && !member.isOnSameTeam(target) && !member.is_this_entity_friend(target)
                && (!(target instanceof EntityPlayer) || !((EntityPlayer)target).capabilities.disableDamage)
                && vehicleOf(target.ridingEntity) != vehicle;
    }

    private static int fireModes() {
        return (MilitaryConfig.crewDirectFire ? DIRECT_FIRE : 0)
                | (MilitaryConfig.crewIndirectFire ? INDIRECT_FIRE : 0) | (MilitaryConfig.crewGuidedFire ? GUIDED_FIRE : 0);
    }

    private static EntityLivingBase acquire(Entity vehicle, PlatoonOBJ squad, EntityMilitaryUnit member, Entity[] occupants,
                                            int modes, EntityLivingBase current, double range, boolean stalled) {
        EntityLivingBase marked = squad.designatedContact(vehicle.worldObj);
        if (validContact(vehicle, member, marked, range)) return marked;
        boolean currentVisible = validContact(vehicle, member, current, range)
                && visibleFromVehicle(vehicle, current);
        if (currentVisible && !stalled && hasEngagement(vehicle, occupants, member, current, modes, range)) return current;
        EntityLivingBase revenge = member.getAITarget();
        if (validContact(vehicle, member, revenge, range) && visibleFromVehicle(vehicle, revenge)
                && hasEngagement(vehicle, occupants, member, revenge, modes, range)) return revenge;

        List<EntityLivingBase> visibleCandidates = new ArrayList<>();
        Set<EntityLivingBase> reports = new HashSet<>();
        for (Object entry : vehicle.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, vehicle.boundingBox.expand(range, range, range))) {
            EntityLivingBase candidate = (EntityLivingBase)entry;
            if (AIInfantryTarget.isOrdinaryTarget(member, candidate) && validContact(vehicle, member, candidate, range)) {
                if (candidate != current) visibleCandidates.add(candidate);
            } else if (candidate instanceof EntityMilitaryUnit && candidate.ridingEntity == null
                    && candidate.getDistanceSqToEntity(vehicle) < 30 * 30) {
                EntityMilitaryUnit spotter = (EntityMilitaryUnit)candidate;
                EntityLivingBase reported = spotter.getAttackTarget();
                if (spotter.isEntityAlive() && member.faction().equals(spotter.faction())
                        && Objects.equals(member.owner(), spotter.owner()) && validContact(vehicle, member, reported, range)
                        && spotter.getEntitySenses().canSee(reported)) reports.add(reported);
            }
        }
        // Reports preserve the existing indirect fire and squad spotting path.
        for (EntityLivingBase report : reports) if (!visibleCandidates.contains(report)) visibleCandidates.add(report);
        visibleCandidates.sort(Comparator.comparingDouble(vehicle::getDistanceSqToEntity));
        EntityLivingBase observed = currentVisible ? current : null;
        int sightChecks = 0;
        for (EntityLivingBase candidate : visibleCandidates) {
            if (!reports.contains(candidate) && (++sightChecks > 12 || !visibleFromVehicle(vehicle, candidate))) continue;
            if (hasEngagement(vehicle, occupants, member, candidate, modes, range)) return candidate;
            if (observed == null) observed = candidate;
        }
        return observed;
    }

    private static boolean hasEngagement(Entity vehicle, Entity[] occupants, EntityMilitaryUnit member,
                                         EntityLivingBase contact, int modes, double range) {
        return modes != 0 && AIInfantryTarget.canEngage(member, contact, range + 6)
                && call(bridge.canEngage, false, vehicle, occupants, contact, modes);
    }

    private static boolean visibleFromVehicle(Entity vehicle, EntityLivingBase contact) {
        if (bridge.recognize != null) return call(bridge.recognize, false, vehicle, contact);
        Entity target = call(bridge.combatTarget, contact, contact);
        Vec3 from = Vec3.createVectorHelper(vehicle.posX, vehicle.boundingBox.maxY + .6, vehicle.posZ);
        Vec3 to = Vec3.createVectorHelper(target.posX, (target.boundingBox.minY + target.boundingBox.maxY) * .5, target.posZ);
        return vehicle.worldObj.func_147447_a(from, to, false, true, false) == null;
    }

    private static Vector3d destination(Entity vehicle, PlatoonOBJ squad, Control control, PlatoonOrder order,
                                        EntityLivingBase target, Vector3d anchor) {
        if (order.holdsPosition()) return null;
        if (order != PlatoonOrder.Attack) return anchor;
        if (target == null) return squad.hasDesignatedContact() ? null : anchor;
        if ("static_artillery".equals(control.category) || "emplacement".equals(control.category)) return null;
        Entity contact = call(bridge.combatTarget, target, target);
        double dx = contact.posX - vehicle.posX, dz = contact.posZ - vehicle.posZ;
        double range = Math.hypot(dx, dz);
        double standoff;
        switch (control.category) {
            case "tank_destroyer": case "main_battle_tank": case "legacy_tank": standoff = 21; break;
            case "self_propelled_artillery": case "anti_air": standoff = 30; break;
            case "light_tank": case "ifv": standoff = 16; break;
            case "truck": case "military_transport": case "apc": standoff = 19; break;
            default: standoff = 12;
        }
        if (!control.weaponAvailable || !"ready".equals(movementStatus(vehicle)) || range < .1 || squad.ceasesFire()) return null;
        if (control.tracking && range <= standoff + 3) return null;
        if (control.reposition != null && control.tick < control.nextReposition
                && !"arrived".equals(control.navigation)) return control.reposition;
        if (!control.obstruction.isEmpty() && control.tick - control.blockedSince >= 8) {
            if (control.tick < control.nextReposition) return null;
            control.nextReposition = control.tick + 48;
            control.reposition = combatPosition(vehicle, contact, standoff, control);
            return control.reposition;
        }
        if (range <= standoff + 3) return null;
        double fraction = (range - standoff) / range;
        double goalY = vehicle.boundingBox.minY + fraction * (contact.boundingBox.minY - vehicle.boundingBox.minY);
        return new Vector3d(vehicle.posX + dx * fraction, goalY, vehicle.posZ + dz * fraction);
    }

    private static Vector3d combatPosition(Entity vehicle, Entity target, double standoff, Control control) {
        double dx = target.posX - vehicle.posX, dz = target.posZ - vehicle.posZ;
        double bearing = Math.atan2(dz, dx);
        double distance = Math.hypot(dx, dz);
        boolean turn = control.obstruction.startsWith("outside yaw ");
        boolean close = control.obstruction.startsWith("out of range ");
        boolean widen = control.obstruction.startsWith("outside pitch ") && distance < standoff + 3;
        double radius = turn ? 6 : close ? Math.min(12, Math.max(5, distance - standoff)) : 8;
        for (int offset = 0; offset < 5; offset++) {
            int step = (control.repositionAttempt + offset) % 5;
            double angle = bearing;
            if (widen) angle += Math.PI;
            if (!turn && !close || step > 0) {
                int side = (step & 1) == 0 ? 1 : -1;
                angle += side * (step / 2 + 1) * Math.PI / 5;
            }
            double x = vehicle.posX + Math.cos(angle) * radius, z = vehicle.posZ + Math.sin(angle) * radius;
            float yaw = (float)Math.toDegrees(Math.atan2(vehicle.posX - x, z - vehicle.posZ));
            double y = sampleGround(vehicle, x, vehicle.boundingBox.minY, z, yaw);
            if (Double.isFinite(y)) {
                control.repositionAttempt += offset + 1;
                return new Vector3d(x, y, z);
            }
        }
        control.repositionAttempt++;
        return null;
    }

    static String movementStatus(Entity vehicle) {
        return call(bridge.movementStatus, "unavailable", vehicle);
    }

    static void steer(Entity vehicle, double x, double z, boolean stop, boolean reverse) {
        call(bridge.steer, null, vehicle, x, z, stop, reverse);
    }

    static double sampleGround(Entity vehicle, double x, double y, double z, float yaw) {
        return call(bridge.sampleGround, Double.NaN, vehicle, x, y, z, yaw);
    }

    private static boolean replaceSeat(Entity vehicle, Entity[] occupants, boolean moving, EntityLivingBase target, int modes) {
        if (occupants.length < 2) return false;
        int[] vacancies = call(bridge.vacant, new int[0], vehicle);
        if (moving && occupants[0] == null) {
            for (int seat : vacancies) {
                if (seat != 0) continue;
                for (Entity occupant : occupants) {
                    EntityMilitaryUnit member = assignedOperator(vehicle, occupant);
                    if (member != null && moveStation(vehicle, member, 0)) return true;
                }
            }
        }
        if (target == null) return false;
        int count = 0;
        for (Entity occupant : occupants) if (assignedOperator(vehicle, occupant) != null) count++;
        if (call(bridge.canEngage, false, vehicle, occupants, target, modes)) return false;
        for (int seat : vacancies) {
            if (seat == 0) continue;
            EntityMilitaryUnit loneDriver = assignedOperator(vehicle, occupants[0]);
            if (!moving && count == 1 && loneDriver != null) {
                Entity[] reassigned = occupants.clone();
                reassigned[0] = null;
                reassigned[seat] = loneDriver;
                if (call(bridge.canEngage, false, vehicle, reassigned, target, modes)
                        && moveStation(vehicle, loneDriver, seat)) return true;
            }
        }
        return false;
    }

    private static boolean moveStation(Entity vehicle, EntityMilitaryUnit member, int seat) {
        if (member.isGroundPassenger() || !member.isEntityAlive() || !vehicle.getUniqueID().equals(member.groundVehicle())) return false;
        int previous = member.groundSeat();
        member.mountEntity(null);
        if (!mount(vehicle, member, seat)) {
            mount(vehicle, member, previous);
            return false;
        }
        member.assignGroundVehicle(vehicle.getUniqueID(), seat);
        return true;
    }

    static String capture(Entity vehicle, EntityPlayer player, boolean release) {
        if (!MilitaryConfig.captureGroundVehicles) return "crew_unavailable";
        UUID owner = call(bridge.owner, null, vehicle);
        if (release && !player.getUniqueID().equals(owner) || !release && owner != null) return "denied";
        PlatoonOBJ squad = assignedSquad(vehicle);
        if (squad != null && squad.size() != 0) return "crew_assigned";
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (occupant != null && !occupant.isDead) return "crew_assigned";
        }
        if (!call(bridge.setOwner, false, vehicle, release ? null : player.getUniqueID())) return "crew_unavailable";
        vehicle.getEntityData().removeTag(SITE_FACTION);
        vehicle.getEntityData().removeTag(SITE_POST);
        return release ? "crew_released" : "crew_captured";
    }

    private static Vector3d transport(Entity vehicle, Control control, EntityMilitaryUnit member, Entity[] occupants,
                                      Vector3d goal, PlatoonOrder order, EntityLivingBase target, long now) {
        if (!"apc".equals(control.category) && !"ifv".equals(control.category)
                && !"truck".equals(control.category) && !"military_transport".equals(control.category)) return goal;
        UUID owner = member.owner();
        EntityMilitaryUnit passenger = null;
        for (Entity occupant : occupants) {
            if (!(occupant instanceof EntityMilitaryUnit)) continue;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)occupant;
            if (unit.isGroundPassenger() && unit.isEntityAlive() && vehicle.getUniqueID().equals(unit.groundVehicle())) {
                passenger = unit;
                break;
            }
        }
        boolean stationed = owner == null && (order == PlatoonOrder.Defend || order == PlatoonOrder.Hold);
        if (passenger == null || !stationed) control.transportGoal = null;
        if (now >= control.nextTransport) {
            control.nextTransport = now + 20 + (vehicle.getEntityId() & 7);
            if (passenger != null) {
                if (stationed && control.transportGoal == null && passenger.getPlatoon() != null) {
                    control.transportGoal = passenger.getPlatoon().groundOrderPosition(vehicle.worldObj);
                }
                Vector3d drop = stationed ? control.transportGoal : goal;
                boolean stoppedAtOrder = drop != null && Math.hypot(drop.x - vehicle.posX, drop.z - vehicle.posZ) <= 3.2
                        && Math.abs(drop.y - vehicle.boundingBox.minY) < 3;
                String movement = movementStatus(vehicle);
                boolean damaged = "track destroyed".equals(movement) || "engine damaged".equals(movement);
                boolean deploy = target != null && vehicle.getDistanceSqToEntity(target) < 24 * 24
                        && (stationed || order == PlatoonOrder.Attack);
                if (damaged || deploy || stoppedAtOrder && (stationed || order == PlatoonOrder.Go || order == PlatoonOrder.Rally)) {
                    for (Entity occupant : occupants) {
                        if (occupant instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)occupant).isGroundPassenger()) {
                            occupant.getEntityData().setLong(NEXT_TRANSPORT, now + 300);
                        }
                    }
                    if (dismount(vehicle, owner, false, true) > 0) control.transportGoal = null;
                }
            } else if (stationed && target == null && "ready".equals(movementStatus(vehicle))) {
                Occupation post = transportPost(vehicle, member.faction());
                PlatoonOBJ patrol = post == null ? null : PlatoonOBJ.find(vehicle.worldObj, post.patrol);
                if (patrol != null && patrol.getOrder() == PlatoonOrder.Patrol) {
                    Vector3d waypoint = patrol.groundOrderPosition(vehicle.worldObj);
                    if (waypoint != null && Math.hypot(vehicle.posX - waypoint.x, vehicle.posZ - waypoint.z) > 7
                            && boardPatrol(vehicle, patrol, now) > 0) control.transportGoal = waypoint;
                }
            }
        }
        return stationed && control.transportGoal != null ? control.transportGoal : goal;
    }

    private static Occupation transportPost(Entity vehicle, String faction) {
        if (!faction.equals(vehicle.getEntityData().getString(SITE_FACTION))) return null;
        hmggvcmob.world.WorldSavedData_Flag posts = hmggvcmob.world.WorldSavedData_Flag.get(vehicle.worldObj);
        UUID id = MilitaryEconomy.parseUuid(vehicle.getEntityData().getString(SITE_POST));
        Occupation post = id == null ? posts.atTerritory(vehicle.posX, vehicle.posZ, false) : posts.byId(id);
        if (post == null || !faction.equals(post.faction())) return null;
        if (id == null) vehicle.getEntityData().setString(SITE_POST, post.id.toString());
        return post;
    }

    private static int boardPatrol(Entity vehicle, PlatoonOBJ patrol, long now) {
        int[] seats = call(bridge.passengers, new int[0], vehicle);
        if (seats.length == 0) return 0;
        int boarded = 0;
        for (Object entity : vehicle.worldObj.getEntitiesWithinAABB(EntityMilitaryUnit.class, vehicle.boundingBox.expand(8, 4, 8))) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
            if (unit.getPlatoon() != patrol || !unit.isEntityAlive() || unit.groundVehicle() != null || unit.ridingEntity != null
                    || unit.getAttackTarget() != null || unit.getEntityData().getLong(NEXT_TRANSPORT) > now
                    || !unit.canEntityBeSeen(vehicle)) continue;
            if (boardPassenger(vehicle, unit, seats[boarded]) && ++boarded == seats.length) break;
        }
        return boarded;
    }

    private static boolean boardPassenger(Entity vehicle, EntityMilitaryUnit unit, int seat) {
        unit.assignGroundVehicle(vehicle.getUniqueID(), seat, true);
        if (mount(vehicle, unit, seat)) return true;
        unit.assignGroundVehicle(null, -1);
        return false;
    }

    static int board(EntityPlayer player, Entity vehicle, UUID group) {
        if (!MilitaryConfig.infantryTransport || !player.getUniqueID().equals(call(bridge.owner, null, vehicle))) return 0;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.findAccount(player.getUniqueID());
        if (account == null || !account.groups.containsKey(group)) return 0;
        int[] seats = call(bridge.passengers, new int[0], vehicle);
        int boarded = 0;
        for (MilitaryEconomy.Personnel person : account.roster.values()) {
            if (boarded == seats.length) break;
            if (!group.equals(person.group)) continue;
            EntityMilitaryUnit unit = economy.loaded(person.id);
            if (unit == null || unit.worldObj != player.worldObj || unit.ridingEntity != null || unit.groundVehicle() != null
                    || unit.getDistanceSqToEntity(vehicle) > 64 || !unit.canEntityBeSeen(vehicle)) continue;
            if (boardPassenger(vehicle, unit, seats[boarded])) boarded++;
        }
        return boarded;
    }

    static int dismount(Entity vehicle, UUID owner, boolean operator, boolean passengers) {
        int count = 0;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (!(occupant instanceof EntityMilitaryUnit)) continue;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)occupant;
            if (unit.isGroundPassenger() != passengers || !vehicle.getUniqueID().equals(unit.groundVehicle())
                    || !operator && !Objects.equals(owner, unit.owner())) continue;
            double x = unit.posX, y = unit.posY, z = unit.posZ;
            float yaw = unit.rotationYaw, pitch = unit.rotationPitch;
            ChunkCoordinates spot = MilitaryOccupation.findSpace(vehicle.worldObj, (int)Math.floor(vehicle.posX),
                    (int)Math.floor(vehicle.posY), (int)Math.floor(vehicle.posZ), 3, 8, false, unit);
            unit.setLocationAndAngles(x, y, z, yaw, pitch);
            if (spot == null) continue;
            unit.assignGroundVehicle(null, -1);
            unit.mountEntity(null);
            unit.setPosition(spot.posX + .5, spot.posY, spot.posZ + .5);
            count++;
        }
        if (count > 0 && !passengers && java.util.Arrays.stream(call(bridge.occupants, new Entity[0], vehicle))
                .noneMatch(occupant -> occupant instanceof EntityMilitaryUnit && !((EntityMilitaryUnit)occupant).isGroundPassenger()
                        && vehicle.getUniqueID().equals(((EntityMilitaryUnit)occupant).groundVehicle()))) {
            PlatoonOBJ squad = assignedSquad(vehicle);
            if (squad == null || squad.allLoadedMembersMatch(entity -> !(entity instanceof EntityMilitaryUnit)
                    || !vehicle.getUniqueID().equals(((EntityMilitaryUnit)entity).groundVehicle()))) {
                vehicle.getEntityData().removeTag(CREW_SQUAD);
                vehicle.getEntityData().removeTag(CREW_OWNER);
                vehicle.getEntityData().removeTag(CREW_FACTION);
            }
        }
        return count;
    }

    private static Method optional(Class<?> api, String name, Class<?>... types) {
        try {
            return api.getMethod(name, types);
        } catch (NoSuchMethodException unavailable) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T call(Method method, T fallback, Object... args) {
        if (method == null) return fallback;
        try {
            return (T)method.invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError failure) {
            if (loggedFailures.add(method)) {
                FMLLog.severe("[GVC military] MCHeli Overdrive %s failed: %s", method.getName(),
                        failure.getCause() == null ? failure : failure.getCause());
            }
            return fallback;
        }
    }

    private static final class Settings {
        Map<String, Map<String, String>> factions;
        Map<String, Bay> sites;
    }

    private static final class Control {
        final MilitaryGroundNavigation route = new MilitaryGroundNavigation();
        final BattlefieldWithdrawal withdrawal = new BattlefieldWithdrawal();
        final Vector3d stationAnchor = new Vector3d(Double.POSITIVE_INFINITY, 0, 0);
        long tick = Long.MIN_VALUE, nextDecision, nextSeatChange, nextTransport;
        long lastShot = -1, unstaffedSince = -1, blockedSince, nextReposition;
        int targetId = -1, repositionAttempt;
        PlatoonOrder lastOrder;
        boolean tracking, takingCover, weaponAvailable;
        String category = "", navigation = "-", weapons = "-", obstruction = "";
        Vector3d reposition;
        Vector3d transportGoal;
        Vector3d stationGoal;
        long nextStation, stationDeadline;
        int stationBearing;
    }

    private static final class Bay {
        int x, z, turn;
        Map<String, Integer> categories;
    }

    private static final class Bridge {
        final Method category, item, place, crewType, isGroundVehicle, vacant, occupants, mount, vehicleOf, owner, setOwner,
                passengers, clearRiderPersistence, destroyed, registerOperatorPresentation;
        final Method registerController, vehicleCategory, movementStatus, steer, sampleGround, clearanceRadius,
                combatTarget, canEngage, operate, registerAttackListener, healthFraction, stockDeployment, stationCount,
                registerOperatorAim, awarenessRange, recognize, scan;

        Bridge() throws ReflectiveOperationException {
            Class<?> api = Class.forName("mcheli.compat.MCH_GroundVehicleApi");
            category = api.getMethod("category", String.class);
            item = api.getMethod("item", String.class);
            place = api.getMethod("place", World.class, String.class, int.class, int.class, int.class, float.class, AxisAlignedBB.class);
            crewType = api.getMethod("crewType", Entity.class);
            isGroundVehicle = api.getMethod("isGroundVehicle", Entity.class);
            vacant = api.getMethod("vacantStations", Entity.class);
            occupants = api.getMethod("occupants", Entity.class);
            mount = api.getMethod("mount", Entity.class, EntityLivingBase.class, int.class, boolean.class, boolean.class);
            vehicleOf = api.getMethod("vehicleOf", Entity.class);
            owner = api.getMethod("owner", Entity.class);
            setOwner = api.getMethod("setOwner", Entity.class, UUID.class);
            registerOperatorAim = optional(api, "registerOperatorAim",
                    java.util.function.ToIntFunction.class, java.util.function.ObjIntConsumer.class);
            awarenessRange = optional(api, "awarenessRange", Entity.class, double.class);
            recognize = optional(api, "recognize", Entity.class, EntityLivingBase.class);
            scan = optional(api, "scan", Entity.class, EntityLivingBase.class);
            registerController = optional(api, "registerCrewController", java.util.function.Consumer.class);
            registerAttackListener = optional(api, "registerGroundAttackListener", java.util.function.BiConsumer.class);
            healthFraction = optional(api, "groundHealthFraction", Entity.class);
            stockDeployment = optional(api, "stockGroundDeployment", Entity.class);
            stationCount = optional(api, "stationCount", String.class);
            vehicleCategory = optional(api, "vehicleCategory", Entity.class);
            movementStatus = optional(api, "movementStatus", Entity.class);
            steer = optional(api, "steer", Entity.class, double.class, double.class, boolean.class, boolean.class);
            sampleGround = optional(api, "sampleGround", Entity.class, double.class, double.class, double.class, float.class);
            clearanceRadius = optional(api, "clearanceRadius", Entity.class);
            combatTarget = optional(api, "combatTarget", EntityLivingBase.class);
            canEngage = optional(api, "canEngage", Entity.class, Entity[].class, EntityLivingBase.class, int.class);
            operate = optional(api, "operate", Entity.class, EntityLivingBase.class, EntityLivingBase.class, int.class);
            passengers = api.getMethod("vacantPassengerSeats", Entity.class);
            clearRiderPersistence = api.getMethod("clearRiderPersistence", Entity.class);
            destroyed = api.getMethod("isDestroyed", Entity.class);
            registerOperatorPresentation = api.getMethod("registerOperatorPresentation", java.util.function.Predicate.class);
        }
    }
}
