package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.Loader;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.WeakHashMap;

/** GVCO personnel generation for MCHeli Overdrive ground vehicles. */
public final class MilitaryVehicles {
    private static final String SITE_FACTION = "GvcoSiteVehicleFaction";
    private static final String CREW_SQUAD = "GvcoGroundCrewSquad";
    private static final String CREW_OWNER = "GvcoGroundCrewOwner";
    private static final String CREW_FACTION = "GvcoGroundCrewFaction";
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
    private static Bridge bridge;

    private MilitaryVehicles() {}

    static void stop() { controls.clear(); }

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

    static void place(MilitarySiteLayout layout, String faction) {
        if (bridge == null) return;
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
        return preset == null ? 0 : staff(vehicle, preset, owner, 0);
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost) {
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
            squad.order(PlatoonOrder.Hold, vehicle.posX, vehicle.posY, vehicle.posZ, null);
        }
        bindSquad(vehicle, squad, preset.faction, owner);
        if (account != null) account.currency -= cost;
        for (EntityMilitaryUnit unit : crew) {
            unit.setPlatoon(squad);
            if (account != null) economy.recruit(unit, preset);
        }
        return crew.size();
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
        return staff(vehicle, preset, owner, price) > 0 ? "crew_hired" : "crew_full";
    }

    private static UnitPresets.Preset preset(String faction, boolean hire) {
        UnitPresets.Preset best = null;
        for (UnitPresets.Preset option : UnitPresets.pool(faction, !hire)) {
            if (best == null || option.tier < best.tier || option.tier == best.tier && option.recruitmentCost < best.recruitmentCost) best = option;
        }
        return best;
    }

    static Entity lookedAt(EntityPlayer player) {
        if (bridge == null) return null;
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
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
                mount(vehicle, unit, seat);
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

    static void tick(EntityMilitaryUnit member) {
        if (bridge == null || member.isGroundPassenger() || !MilitaryConfig.operateGroundVehicles) return;
        Entity vehicle = vehicleOf(member.ridingEntity);
        if (vehicle == null || !vehicle.getUniqueID().equals(member.groundVehicle()) || member.getPlatoon() == null) return;
        Control control = controls.computeIfAbsent(vehicle, ignore -> new Control());
        long now = vehicle.worldObj.getTotalWorldTime();
        if (control.tick == now) return;
        control.tick = now;
        PlatoonOBJ squad = member.getPlatoon();
        PlatoonOrder order = squad.getOrder();
        if (now >= control.nextDecision) {
            control.nextDecision = now + MilitaryConfig.crewDecisionInterval + (vehicle.getEntityId() & 7);
            control.target = squad.ceasesFire() ? null : target(vehicle, member);
            if (now >= control.nextSeatChange && replaceSeat(vehicle, order, control.target)) {
                control.nextSeatChange = now + MilitaryConfig.crewReplacementTicks;
            }
        }
        if (control.target != null && (!control.target.isEntityAlive() || !squad.allowsEngagement(control.target))) control.target = null;
        if (order == PlatoonOrder.Follow || order == PlatoonOrder.Go || order == PlatoonOrder.Patrol
                || order == PlatoonOrder.Rally || order == PlatoonOrder.Defend || order == PlatoonOrder.Attack) {
            javax.vecmath.Vector3d destination = squad.leader == null ? squad.PlatoonTargetPos : squad.leader.getPos();
            call(bridge.drive, null, vehicle, destination.x, destination.z);
        } else call(bridge.drive, null, vehicle, vehicle.posX, vehicle.posZ);
        if (control.target == null) return;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (occupant instanceof EntityMilitaryUnit && !((EntityMilitaryUnit)occupant).isGroundPassenger()
                    && vehicle.getUniqueID().equals(((EntityMilitaryUnit)occupant).groundVehicle())) {
                call(bridge.engage, false, vehicle, occupant, control.target);
            }
        }
    }

    private static EntityLivingBase target(Entity vehicle, EntityMilitaryUnit member) {
        EntityLivingBase marked = member.getAttackTarget();
        if (hmggvcmob.ai.AIInfantryTarget.canEngage(member, marked, 48) && vehicleOf(marked.ridingEntity) != vehicle
                && visibleFromVehicle(vehicle, marked)) return marked;
        double closest = 48 * 48;
        EntityLivingBase target = null;
        for (Object entry : vehicle.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, vehicle.boundingBox.expand(48, 20, 48))) {
            EntityLivingBase candidate = (EntityLivingBase)entry;
            double distance = vehicle.getDistanceSqToEntity(candidate);
            if (distance >= closest || !MilitaryRelations.hostile(member, candidate)
                    || !hmggvcmob.ai.AIInfantryTarget.canEngage(member, candidate, 48)
                    || vehicleOf(candidate.ridingEntity) == vehicle || !visibleFromVehicle(vehicle, candidate)) continue;
            closest = distance;
            target = candidate;
        }
        return target;
    }

    private static boolean visibleFromVehicle(Entity vehicle, EntityLivingBase target) {
        // A native seat position can place the soldier's eyes below the vehicle's sightline.
        Vec3 from = Vec3.createVectorHelper(vehicle.posX, vehicle.boundingBox.maxY + .1, vehicle.posZ);
        Vec3 to = Vec3.createVectorHelper(target.posX, target.posY + target.getEyeHeight(), target.posZ);
        return vehicle.worldObj.rayTraceBlocks(from, to) == null;
    }

    private static boolean replaceSeat(Entity vehicle, PlatoonOrder order, EntityLivingBase target) {
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        if (occupants.length < 2) return false;
        for (int seat : call(bridge.vacant, new int[0], vehicle)) {
            boolean hold = order == PlatoonOrder.Hold || order == PlatoonOrder.Wait || order == PlatoonOrder.Pause;
            if (seat == 0 && !hold) {
                for (Entity occupant : occupants) {
                    if (occupant instanceof EntityMilitaryUnit && moveStation(vehicle, (EntityMilitaryUnit)occupant, seat)) return true;
                }
            } else if (seat != 0 && hold && target != null && occupants[0] instanceof EntityMilitaryUnit) {
                boolean staffed = false;
                for (int i = 1; i < occupants.length; i++) {
                    if (occupants[i] instanceof EntityMilitaryUnit && !((EntityMilitaryUnit)occupants[i]).isGroundPassenger()) staffed = true;
                }
                if (!staffed && moveStation(vehicle, (EntityMilitaryUnit)occupants[0], seat)) return true;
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
        return release ? "crew_released" : "crew_captured";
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
            int seat = seats[boarded];
            unit.assignGroundVehicle(vehicle.getUniqueID(), seat, true);
            if (mount(vehicle, unit, seat)) boarded++;
            else unit.assignGroundVehicle(null, -1);
        }
        return boarded;
    }

    static int dismount(Entity vehicle, UUID owner, boolean operator, boolean passengers) {
        int count = 0;
        for (Entity occupant : call(bridge.occupants, new Entity[0], vehicle)) {
            if (!(occupant instanceof EntityMilitaryUnit)) continue;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)occupant;
            if (unit.isGroundPassenger() != passengers || !vehicle.getUniqueID().equals(unit.groundVehicle())
                    || !operator && !owner.equals(unit.owner())) continue;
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

    @SuppressWarnings("unchecked")
    private static <T> T call(Method method, T fallback, Object... args) {
        try {
            return (T)method.invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError failure) {
            FMLLog.severe("[GVC military] MCHeli Overdrive %s failed: %s", method.getName(),
                    failure.getCause() == null ? failure : failure.getCause());
            return fallback;
        }
    }

    private static final class Settings {
        Map<String, Map<String, String>> factions;
        Map<String, Bay> sites;
    }

    private static final class Control {
        long tick = Long.MIN_VALUE, nextDecision, nextSeatChange;
        EntityLivingBase target;
    }

    private static final class Bay {
        int x, z, turn;
        Map<String, Integer> categories;
    }

    private static final class Bridge {
        final Method category, item, place, crewType, isGroundVehicle, vacant, occupants, mount, vehicleOf, owner, setOwner, drive,
                engage, passengers, clearRiderPersistence, destroyed, registerOperatorPresentation;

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
            drive = api.getMethod("drive", Entity.class, double.class, double.class);
            engage = api.getMethod("engage", Entity.class, EntityLivingBase.class, EntityLivingBase.class);
            passengers = api.getMethod("vacantPassengerSeats", Entity.class);
            clearRiderPersistence = api.getMethod("clearRiderPersistence", Entity.class);
            destroyed = api.getMethod("isDestroyed", Entity.class);
            registerOperatorPresentation = api.getMethod("registerOperatorPresentation", java.util.function.Predicate.class);
        }
    }
}
