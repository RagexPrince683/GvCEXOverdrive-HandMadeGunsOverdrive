package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import com.google.gson.JsonElement;
import hmggvcmob.military.GroundVehicleRoster.Entry;
import cpw.mods.fml.common.Loader;
import hmggvcmob.ai.CombatContacts.Contact;
import hmggvcmob.ai.BattlefieldWithdrawal;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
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
    private static final String PATROL_EXPIRY = "GvcoVehiclePatrolExpiry";
    private static final String[] PATROL_COMBAT = {"technical", "armored_car", "apc", "ifv", "light_tank"};
    private static final String[] CINDER_COMBAT = {"armored_car", "ifv", "light_tank", "legacy_tank", "main_battle_tank", "tank_destroyer"};
    private static final String CREW_OWNER = "GvcoGroundCrewOwner";
    private static final String CREW_FACTION = "GvcoGroundCrewFaction";
    private static final int DIRECT_FIRE = 1, INDIRECT_FIRE = 2, GUIDED_FIRE = 4;
    private static final String CREW_OFFER = "crew:";
    private static final int[] PARKING_RADII = {6, 10, 14, 18, 22};
    static final String[] CREW_TYPES = {"apc", "ifv", "tank", "light", "transport", "artillery", "emplacement", "anti_air"};
    static final String[] VEHICLE_TYPES = {"civilian", "agricultural", "industrial", "legacy_tank", "military_transport", "truck", "technical", "armored_car",
            "apc", "ifv", "light_tank", "main_battle_tank", "tank_destroyer", "self_propelled_artillery",
            "static_artillery", "emplacement", "anti_air"};
    private static final Map<String, GroundVehicleRoster> vehicles = new LinkedHashMap<>();
    private static final Map<FactionDoctrine, List<Entry>> supportStock = new java.util.EnumMap<>(FactionDoctrine.class);
    private static final Map<Item, String> vehicleItems = new LinkedHashMap<>();
    private static final Map<String, Bay> bays = new LinkedHashMap<>();
    private static final Map<String, Map<String, String>> camouflage = new LinkedHashMap<>();
    private static final Map<Entity, Control> controls = new WeakHashMap<>();
    private static final Map<World, Map<UUID, Entity>> loadedHulls = new java.util.IdentityHashMap<>();
    private static final java.util.function.Predicate<Entity> OPERATOR_PRESENTATION = entity ->
            entity instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)entity).showsGroundOperator();
    private static final java.util.function.ToIntFunction<Entity> AIM_READER = entity ->
            entity instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit)entity).groundAim() : EntityMilitaryUnit.NO_GROUND_AIM;
    private static final java.util.function.ObjIntConsumer<Entity> AIM_WRITER = (entity, aim) -> {
        if (entity instanceof EntityMilitaryUnit) ((EntityMilitaryUnit)entity).setGroundAim(aim);
    };
    private static final java.util.function.ToIntFunction<Entity> AIM_ERROR = entity ->
            entity instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit)entity).stationAimError : 0;
    private static final java.util.function.Predicate<Entity> BLOCK_NUCLEAR = entity ->
            entity instanceof EntityMilitaryUnit && !MilitaryConfig.crewNuclearWeapons;
    private static final java.util.function.ToIntFunction<Entity> RESERVE_DELAY = entity ->
            entity instanceof EntityMilitaryUnit ? MilitaryConfig.crewReserveDelay : 0;
    private static final java.util.function.Consumer<Entity> CONTROLLER = MilitaryVehicles::tick;
    private static final java.util.function.BiConsumer<Entity, Entity> ATTACK_LISTENER = MilitaryVehicles::onNativeAttack;
    private static final java.util.function.BiPredicate<Entity, Entity> INCIDENTAL_COLLISION = MilitaryVehicles::incidentalCollision;
    private static final Set<Method> loggedFailures = new HashSet<>();
    private static Bridge bridge;

    private MilitaryVehicles() {}

    static void stop() {
        controls.clear();
        loadedHulls.clear();
        loggedFailures.clear();
    }

    static boolean joined(World world, Entity entity) {
        if (bridge == null || entity.isDead) return true;
        if (bridge.combatVehicleClass == null ? vehicleOf(entity) != entity : !bridge.combatVehicleClass.isInstance(entity)) return true;
        Map<UUID, Entity> hulls = loadedHulls.computeIfAbsent(world, ignored -> new java.util.HashMap<>());
        Entity existing = hulls.get(entity.getUniqueID());
        if (existing != null && existing != entity && !existing.isDead) {
            entity.isDead = true;
            return false;
        }
        hulls.put(entity.getUniqueID(), entity);
        syncOwnedHull(world, entity);
        return true;
    }

    static void unloadChunk(World world, Chunk chunk) {
        if (bridge == null) return;
        Map<UUID, Entity> hulls = loadedHulls.get(world);
        for (List section : chunk.entityLists) for (Object entry : section) {
            Entity entity = (Entity)entry;
            if (entity instanceof EntityMilitaryUnit) {
                detachForUnload(entity);
            } else if (hulls != null && hulls.remove(entity.getUniqueID(), entity)) {
                syncOwnedHull(world, entity);
                for (Entity occupant : call(bridge.occupants, new Entity[0], entity)) detachForUnload(occupant);
                controls.remove(entity);
            }
            // A secondary native seat can unload while its hull and rider remain present.
            detachForUnload(entity.riddenByEntity);
        }
    }

    static void unloadWorld(World world) {
        Map<UUID, Entity> hulls = loadedHulls.get(world);
        if (hulls != null) for (Entity hull : hulls.values()) syncOwnedHull(world, hull);
        loadedHulls.remove(world);
    }

    static void pruneHulls(World world) {
        if (world.getTotalWorldTime() % 200 != 0) return;
        Map<UUID, Entity> hulls = loadedHulls.get(world);
        if (hulls != null) hulls.values().removeIf(hull -> {
            syncOwnedHull(world, hull);
            return !isLoaded(hull);
        });
    }

    private static void syncOwnedHull(World world, Entity hull) {
        if (bridge == null || net.minecraftforge.common.DimensionManager.getWorld(0) == null) return;
        boolean destroyed = call(bridge.destroyed, false, hull);
        UUID owner = invoke(hull, bridge.nativeOwner, null);
        if (bridge.nativeOwner == null && !destroyed) owner = call(bridge.owner, null, hull);
        if (hull.isDead && !destroyed) owner = null;
        MilitaryEconomy.get().updateOwnedHull(world, hull, owner,
                MilitaryEconomy.parseUuid(hull.getEntityData().getString(CREW_SQUAD)), destroyed, ownedHullName(hull, owner),
                owner == null ? "" : campaignCategory(hull), owner == null ? 1 : campaignStations(hull),
                owner != null && campaignMobileReady(hull), owner != null && campaignNeedsDriver(hull));
    }

    private static String ownedHullName(Entity hull, UUID owner) {
        if (owner == null) return "";
        String type = invoke(hull, bridge.vehicleType, "");
        Item item = type.isEmpty() ? null : call(bridge.item, null, type);
        return item == null ? SiteNames.fallback(type) : new ItemStack(item).getDisplayName();
    }

    static Entity findLoadedHull(int dimension, UUID id) {
        World world = net.minecraftforge.common.DimensionManager.getWorld(dimension);
        Map<UUID, Entity> hulls = loadedHulls.get(world);
        Entity hull = hulls == null ? null : hulls.get(id);
        return isLoaded(hull) ? hull : null;
    }

    static boolean loadedHull(int dimension, UUID id) { return findLoadedHull(dimension, id) != null; }

    static Entity campaignHull(Entity mount) {
        if (bridge == null || mount == null) return null;
        return bridge.combatVehicleClass != null && bridge.combatVehicleClass.isInstance(mount) ? mount : vehicleOf(mount);
    }

    static String campaignCategory(Entity hull) {
        if (bridge == null || hull == null) return "";
        String category = call(bridge.vehicleCategory, "", hull);
        if (!category.isEmpty()) return category;
        switch (invoke(hull, bridge.vehicleKind, "")) {
            case "planes": return "aircraft";
            case "helicopters": return "helicopter";
            case "ships": return "naval";
            default: return vehicleOf(hull) == hull ? "unclassified_ground" : "";
        }
    }

    static int campaignStations(Entity hull) {
        if (bridge == null || hull == null) return 1;
        String id = invoke(hull, bridge.vehicleType, "");
        return Math.max(1, call(bridge.stationCount, 0, id));
    }

    static boolean campaignMobileReady(Entity hull) {
        if (bridge == null || hull == null || call(bridge.destroyed, false, hull)) return false;
        String status = call(bridge.movementStatus, "", hull);
        return !"track destroyed".equals(status) && !"engine damaged".equals(status);
    }

    private static boolean campaignNeedsDriver(Entity hull) {
        String role = bridge == null ? "" : call(bridge.stationRole, "", hull, 0);
        String category = campaignCategory(hull);
        return "driver".equals(role) || CampaignStrength.air(category) || "naval".equals(category);
    }

    static boolean campaignDriverReady(Entity hull, UUID owner) {
        return !campaignNeedsDriver(hull) || CampaignCapability.isOperator(hull.riddenByEntity, owner);
    }

    static int campaignCrew(Entity hull, UUID owner) {
        if (bridge == null || hull == null || call(bridge.destroyed, false, hull)) return 0;
        Entity[] occupants = call(bridge.occupants, new Entity[0], hull);
        if (occupants.length == 0) return CampaignCapability.isOperator(combatOperator(hull), owner) ? 1 : 0;
        int crew = 0;
        for (int seat = 0; seat < occupants.length; seat++) {
            String role = call(bridge.stationRole, "", hull, seat);
            if (("driver".equals(role) || "gunner".equals(role) || role.isEmpty() && seat == 0)
                    && CampaignCapability.isOperator(occupants[seat], owner)) crew++;
        }
        return crew;
    }

    private static boolean isLoaded(Entity entity) {
        return entity != null && !entity.isDead && entity.worldObj.getEntityByID(entity.getEntityId()) == entity;
    }

    private static void detachForUnload(Entity rider) {
        if (!(rider instanceof EntityMilitaryUnit)) return;
        EntityMilitaryUnit unit = (EntityMilitaryUnit)rider;
        if (unit.groundVehicle() == null) return;
        Entity mount = unit.ridingEntity;
        if (mount != null && mount.riddenByEntity == unit) mount.riddenByEntity = null;
        // Vanilla dismounting moves the rider and can change the chunk it is about to be saved in.
        unit.ridingEntity = null;
        unit.rememberGroundVehicle(null);
    }

    static void load(Path directory) {
        bridge = null;
        vehicles.clear();
        supportStock.clear();
        vehicleItems.clear();
        bays.clear();
        camouflage.clear();
        if (!MilitaryConfig.groundVehicles || !Loader.isModLoaded("mcheli")) return;
        try {
            bridge = new Bridge();
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            FMLLog.warning("[GVC military] Ground vehicles require an MCHeli Overdrive build with its ground vehicle API: %s", unavailable);
            return;
        }
        call(bridge.registerOperatorPresentation, null, OPERATOR_PRESENTATION);
        call(bridge.registerOperatorAim, null, AIM_READER, AIM_WRITER);
        call(bridge.registerOperatorAimError, null, AIM_ERROR);
        call(bridge.registerOperatorSupply, null, BLOCK_NUCLEAR, RESERVE_DELAY);
        if (bridge.registerController != null && bridge.drivePose != null && bridge.mobility != null) {
            call(bridge.registerController, null, CONTROLLER);
        }
        else FMLLog.warning("[GVC military] Native ground crew AI needs the matching MCHeli Overdrive build");
        call(bridge.registerAttackListener, null, ATTACK_LISTENER);
        call(bridge.registerIncidentalCollision, null, INCIDENTAL_COLLISION);
        Settings settings = MilitarySites.read(directory, "ground-vehicles.json", Settings.class, new Settings(), true);
        if (settings.factions != null) {
            Settings expansion = MilitarySites.read(directory, "national-vehicles.json", Settings.class, new Settings(), true);
            if (expansion.factions != null) expansion.factions.forEach(settings.factions::putIfAbsent);
        }
        if (settings.camouflage != null) settings.camouflage.forEach((vehicle, skins) -> {
            if (vehicle != null && skins != null) camouflage.put(vehicle, skins);
        });
        int loaded = 0;
        if (settings.factions != null) for (Map.Entry<String, Map<String, JsonElement>> faction : settings.factions.entrySet()) {
            if (!MilitaryRelations.isFaction(faction.getKey()) || faction.getValue() == null) continue;
            GroundVehicleRoster roster = new GroundVehicleRoster();
            for (String category : VEHICLE_TYPES) {
                roster.load(faction.getKey(), category, faction.getValue().get(category),
                        id -> call(bridge.category, "", id), id -> call(bridge.item, null, id));
                for (Entry entry : roster.entries(category)) {
                    vehicleItems.put(entry.item, category);
                    loaded++;
                }
            }
            for (String category : faction.getValue().keySet()) {
                if (!java.util.Arrays.asList(VEHICLE_TYPES).contains(category)) {
                    FMLLog.warning("[GVC military] Unknown ground vehicle category %s/%s", faction.getKey(), category);
                }
            }
            if (!roster.categories.isEmpty()) vehicles.put(faction.getKey(), roster);
        }
        loadSupportStock();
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

    private static void loadSupportStock() {
        for (FactionDoctrine doctrine : FactionDoctrine.values()) supportStock.put(doctrine, new ArrayList<>());
        loadSupportFamily("helicopter", "mcheli.helicopter.MCH_HeliInfoManager", doctrine -> doctrine.helicopter);
        loadSupportFamily("aircraft", "mcheli.plane.MCP_PlaneInfoManager", doctrine -> doctrine.aircraft);
        loadSupportFamily("naval", "mcheli.ship.MCH_ShipInfoManager", doctrine -> doctrine.ship);
    }

    private static void loadSupportFamily(String category, String manager, java.util.function.Function<FactionDoctrine, String> content) {
        try {
            Method get = Class.forName(manager).getMethod("get", String.class);
            Method item = Class.forName("mcheli.aircraft.MCH_BaseVehicleInfo").getMethod("getItem");
            for (FactionDoctrine doctrine : FactionDoctrine.values()) {
                String id = content.apply(doctrine);
                if (id.isEmpty()) continue;
                Object definition = get.invoke(null, id);
                Item vehicle = definition == null ? null : (Item)item.invoke(definition);
                if (vehicle == null || Item.itemRegistry.getNameForObject(vehicle) == null) continue;
                supportStock.get(doctrine).add(new Entry(id, category, GroundVehicleRoster.Tier.ADVANCED, 1, vehicle));
                vehicleItems.put(vehicle, category);
            }
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            FMLLog.info("[GVC military] Optional MCHeli %s catalog unavailable: %s", category, unavailable);
        }
    }

    private static List<Entry> support(String faction) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        FactionDoctrine doctrine = profile == null ? null : FactionDoctrine.byId(profile.doctrineId);
        return supportStock.getOrDefault(doctrine, java.util.Collections.emptyList());
    }

    private static boolean validWeights(Map<String, Integer> weights) {
        if (weights.isEmpty() || weights.size() > VEHICLE_TYPES.length) return false;
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            if (!java.util.Arrays.asList(VEHICLE_TYPES).contains(entry.getKey()) || entry.getValue() == null
                    || entry.getValue() < 1 || entry.getValue() > 1000) return false;
        }
        return true;
    }

    /** The first configured MCHeli ID, retained for add-ons that query availability. */
    public static String vehicleId(String faction, String category) {
        List<Entry> entries = rosterEntries(faction, category);
        return entries.isEmpty() ? "" : entries.get(0).id;
    }

    private static GroundVehicleRoster roster(String faction) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        FactionDoctrine doctrine = profile == null ? null : FactionDoctrine.byId(profile.doctrineId);
        return vehicles.get(doctrine == null ? faction : doctrine.source);
    }

    private static List<Entry> rosterEntries(String faction, String category) {
        GroundVehicleRoster roster = roster(faction);
        return roster == null ? java.util.Collections.emptyList() : roster.entries(category);
    }

    static void equipmentSummary(FactionDoctrine doctrine, NBTTagCompound row) {
        equipmentSummary(roster(doctrine.source), supportStock.getOrDefault(doctrine, java.util.Collections.emptyList()), row);
    }

    static void equipmentSummary(String faction, NBTTagCompound row) {
        equipmentSummary(roster(faction), support(faction), row);
    }

    static void writeFactionCatalog(NBTTagCompound packet, EntityPlayer player, String faction) {
        net.minecraft.nbt.NBTTagList catalog = new net.minecraft.nbt.NBTTagList();
        GroundVehicleRoster ground = roster(faction);
        if (ground != null) for (List<Entry> entries : ground.categories.values()) {
            for (Entry entry : entries) appendFactionVehicle(catalog, player, faction, entry, !entry.tier.regional());
        }
        for (Entry entry : support(faction)) appendFactionVehicle(catalog, player, faction, entry, true);
        packet.setTag("Vehicles", catalog);
    }

    private static void appendFactionVehicle(net.minecraft.nbt.NBTTagList catalog, EntityPlayer player, String faction,
                                             Entry entry, boolean command) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Category", entry.category);
        row.setTag("Item", new ItemStack(entry.item).writeToNBT(new NBTTagCompound()));
        row.setInteger("Required", MilitaryCommerce.vehicleCrewRequirement(entry));
        row.setBoolean("Command", command);
        row.setBoolean("Allegiance", entry.tier == GroundVehicleRoster.Tier.EXCEPTIONAL);
        if (!MilitaryRelations.permitsTrade(player, faction)) row.setString("Restriction", "denied");
        else if (MilitaryRelations.personalReputation(player.getUniqueID(), faction) < row.getInteger("Required")) {
            row.setString("Restriction", "reputation_locked");
        } else if (!MilitaryCommerce.vehicleAllegiance(player, faction, entry)) row.setString("Restriction", "allegiance_locked");
        catalog.appendTag(row);
    }

    private static void equipmentSummary(GroundVehicleRoster roster, List<Entry> support, NBTTagCompound row) {
        net.minecraft.nbt.NBTTagList categories = new net.minecraft.nbt.NBTTagList();
        if (roster != null) for (List<Entry> entries : roster.categories.values()) appendVehicle(categories, entries.get(0), entries.size());
        for (Entry entry : support) appendVehicle(categories, entry, 1);
        row.setTag("VehicleCategories", categories);
    }

    private static void appendVehicle(net.minecraft.nbt.NBTTagList categories, Entry entry, int variants) {
        NBTTagCompound line = new NBTTagCompound();
        line.setString("Category", entry.category);
        line.setInteger("Variants", variants);
        line.setTag("Item", new ItemStack(entry.item).writeToNBT(new NBTTagCompound()));
        categories.appendTag(line);
    }

    static String adminVehicleId(String faction, String category, Random random) {
        if (GroundVehicleRoster.nonCombat(category)) return "";
        Entry entry = GroundVehicleRoster.choose(rosterEntries(faction, category), random);
        return entry == null ? "" : entry.id;
    }

    static String saleCategory(Item item) { return vehicleItems.get(item); }
    static boolean isVehicleItem(Item item) { return vehicleItems.containsKey(item); }

    static Entry marketEntry(String faction, Item item) {
        GroundVehicleRoster roster = roster(faction);
        Entry ground = roster == null ? null : roster.find(item);
        if (ground != null) return ground;
        for (Entry entry : support(faction)) if (entry.item == item) return entry;
        return null;
    }

    static List<Entry> marketStock(EntityMilitaryTrader trader, long epoch) {
        GroundVehicleRoster roster = roster(trader.faction());
        List<Entry> support = support(trader.faction());
        if (roster == null && support.isEmpty()) return java.util.Collections.emptyList();
        Occupation post = trader.post();
        boolean command = "command".equals(post.hierarchy);
        long seed = post.id.getMostSignificantBits() ^ post.id.getLeastSignificantBits() ^ (epoch * 0x9E3779B97F4A7C15L);
        Random random = new Random(seed ^ trader.location().key.hashCode());
        List<Entry> result = new ArrayList<>();
        Set<String> facilities = "modular".equals(post.registrationSource())
                ? ModularSettlements.vehicleCapabilities(trader.worldObj, post) : null;
        if (command) for (Entry entry : support) if (facilities == null || facilities.contains(entry.category)) result.add(entry);
        if (roster != null && (facilities == null || facilities.contains("ground"))) for (List<Entry> entries : roster.categories.values()) {
            List<Entry> available = new ArrayList<>(entries);
            available.removeIf(entry -> !entry.tier.available(command));
            for (int i = 0; i < (command ? 3 : 2) && !available.isEmpty(); i++) {
                Entry entry = GroundVehicleRoster.choose(available, random);
                result.add(entry);
                available.remove(entry);
            }
        }
        return result;
    }

    static List<ItemStack> lootAmmunition(String faction) {
        List<ItemStack> eligible = new ArrayList<>();
        GroundVehicleRoster roster = roster(faction);
        if (roster == null || bridge == null || bridge.groundAmmunition == null) return eligible;
        for (List<Entry> entries : roster.categories.values()) for (Entry entry : entries) {
            if (GroundVehicleRoster.nonCombat(entry.category)) continue;
            for (ItemStack stack : call(bridge.groundAmmunition, new ItemStack[0], entry.id)) {
                if (eligible.stream().noneMatch(stack::isItemEqual)) eligible.add(stack);
            }
        }
        return eligible;
    }

    static ItemStack lootVehicle(String faction, Random random) {
        GroundVehicleRoster roster = roster(faction);
        if (roster == null) return null;
        List<String> categories = new ArrayList<>(roster.categories.keySet());
        categories.removeIf(GroundVehicleRoster::nonCombat);
        if (categories.isEmpty()) return null;
        String category = categories.get(random.nextInt(categories.size()));
        Entry entry = GroundVehicleRoster.choose(roster.entries(category), random, true);
        return entry == null ? null : new ItemStack(entry.item);
    }

    static boolean isCrewOffer(String id) {
        if (!id.startsWith(CREW_OFFER) || id.length() > 128) return false;
        String[] parts = id.substring(CREW_OFFER.length()).split(":", -1);
        return parts.length <= 2 && java.util.Arrays.asList(VEHICLE_TYPES).contains(parts[0])
                && (parts.length == 1 || GroundVehicleRoster.validId(parts[1]));
    }

    static List<CrewOffer> crewOffers(EntityPlayer player, EntityMilitaryTrader trader) {
        List<CrewOffer> offers = new ArrayList<>();
        if (!canDeployAdminCrew() || bridge.stationCount == null || trader.post().isUnderground()) return offers;
        for (Entry entry : marketStock(trader, MilitaryCommerce.epoch(player))) {
            if (!java.util.Arrays.asList(VEHICLE_TYPES).contains(entry.category)) continue;
            CrewOffer offer = crewOffer(player, trader, entry);
            if (offer != null) offers.add(offer);
        }
        return offers;
    }

    private static CrewOffer crewOffer(EntityPlayer player, EntityMilitaryTrader trader, Entry entry) {
        if (GroundVehicleRoster.nonCombat(entry.category)) return null;
        String faction = trader.faction(), id = entry.id;
        int count = call(bridge.stationCount, 0, id);
        if (count == 0) return null;
        UnitPresets.Preset preset = preset(faction, true);
        if (preset == null) return null;
        ItemStack stack = new ItemStack(entry.item);
        MilitaryCommerce.VehiclePrice vehicle = MilitaryCommerce.recruitmentVehiclePrice(player, trader, stack);
        if (vehicle == null) return null;
        int required = Math.max(vehicle.reputation, MilitaryRelations.requirement(preset));
        String lock = MilitaryRecruitment.lock(player, preset);
        if (lock.isEmpty() && MilitaryRelations.personalReputation(player.getUniqueID(), faction) < required) lock = "reputation_locked";
        if (lock.isEmpty() && !MilitaryCommerce.vehicleAllegiance(player, faction, entry)) lock = "allegiance_locked";
        int capability = call(bridge.capabilityById, 0, id);
        long cost = vehicle.coins + crewPrice(player.getUniqueID(), preset, count, capability);
        return new CrewOffer(CREW_OFFER + entry.category + ":" + id, id, stack, preset, count, cost, required, lock, capability);
    }

    private static long crewPrice(UUID owner, UnitPresets.Preset preset, int count, int capability) {
        return count * ((long)MilitaryRecruitment.price(owner, preset) + MilitaryConfig.crewSigningCost)
                + (long)capability * MilitaryConfig.crewCapitalPercent / 100;
    }

    static int crewWageSupplement(int capability) {
        return 2 + (int)Math.ceil(capability * MilitaryConfig.crewMaintenancePercent / 1800.0);
    }

    static int capability(Entity vehicle) {
        return bridge == null ? 0 : call(bridge.capability, 0, vehicle);
    }

    static String hireCrewOffer(EntityPlayer player, EntityMilitaryTrader trader, String key) {
        if (!canDeployAdminCrew() || bridge.stationCount == null) return "unavailable";
        if (!isCrewOffer(key)) return "unavailable";
        String[] parts = key.substring(CREW_OFFER.length()).split(":", -1);
        List<Entry> stock = marketStock(trader, MilitaryCommerce.epoch(player));
        Entry selected = null;
        for (Entry entry : stock) if (entry.category.equals(parts[0]) && (parts.length == 2 ? entry.id.equals(parts[1])
                : rosterEntries(trader.faction(), parts[0]).size() == 1)) {
            selected = entry;
            break;
        }
        CrewOffer offer = selected == null ? null : crewOffer(player, trader, selected);
        if (offer == null) return "unavailable";
        if (!offer.lock.isEmpty()) return offer.lock;
        UUID owner = player.getUniqueID();
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner);
        if (offer.count > MilitaryRecruitment.limit(owner) - account.activeCount()) return "limit";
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
        final int count, required, capability;
        final long cost;

        CrewOffer(String key, String vehicle, ItemStack stack, UnitPresets.Preset preset, int count,
                  long cost, int required, String lock, int capability) {
            this.key = key;
            this.vehicle = vehicle;
            this.stack = stack;
            this.preset = preset;
            this.count = count;
            this.cost = cost;
            this.capability = capability;
            this.required = required;
            this.lock = lock;
        }
    }

    static void place(MilitarySiteLayout layout, Occupation post) {
        if (bridge == null) return;
        String faction = post.faction();
        Bay bay = bays.get(layout.site.id);
        if (bay == null) return;
        place(layout, post, bay, false);
        if (MilitaryRelations.CINDER.equals(faction) && "CINDER_CITADEL".equals(layout.site.layout)) {
            place(layout, post, bay, true);
        }
    }

    static void placeModular(World world, Occupation post, ModularBuildings.Placement pad) {
        if (bridge == null || !MilitaryRelations.available(post.faction())) return;
        GroundVehicleRoster roster = roster(post.faction());
        if (roster == null) return;
        int[] spot = pad.point(pad.width / 2, 0, pad.depth / 2);
        SettlementFootprint area = pad.bounds(0);
        int height = pad.family == ModularBuildings.Family.MOTOR_POOL || pad.family == ModularBuildings.Family.TRANSPORT_DEPOT ? 6 : 4;
        AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(area.minX + 1, pad.y, area.minZ + 1, area.maxX, pad.y + height, area.maxZ);
        List<Entry> eligible = new ArrayList<>();
        for (String category : PATROL_COMBAT) eligible.addAll(roster.entries(category));
        boolean command = "command".equals(post.hierarchy);
        eligible.removeIf(entry -> !entry.tier.available(command));
        Random selection = MilitarySites.random(world, pad.x, pad.z, 0xCAF31C5563BC0679L);
        for (int attempt = 0; attempt < 6 && !eligible.isEmpty(); attempt++) {
            Entry entry = GroundVehicleRoster.choose(eligible, selection);
            if (entry == null) break;
            eligible.remove(entry);
            Entity parked = call(bridge.place, null, world, entry.id, spot[0], spot[1], spot[2], pad.rotation * 90F + 180F, bounds);
            if (parked == null) continue;
            parked.getEntityData().setString(SITE_FACTION, post.faction());
            parked.getEntityData().setString(SITE_POST, post.id.toString());
            applyCamouflage(parked, entry.id, MilitarySites.biome(world, spot[0], spot[2]));
            if (MilitaryConfig.autoCrewAtSites) staffRegional(parked, post, true);
            return;
        }
    }

    private static void place(MilitarySiteLayout layout, Occupation post, Bay bay, boolean reserveColumn) {
        String faction = post.faction();
        GroundVehicleRoster roster = roster(faction);
        if (roster == null) return;
        boolean command = "command".equals(post.hierarchy);
        Map<String, Integer> choices = new LinkedHashMap<>(bay.categories);
        choices.keySet().removeIf(category -> roster.entries(category).stream().noneMatch(entry -> entry.tier.available(command)));
        if (reserveColumn) choices.keySet().retainAll(java.util.Arrays.asList(CINDER_COMBAT));
        if (choices.isEmpty()) return;
        Random selection = MilitarySites.random(layout.world, layout.x, layout.z, reserveColumn ? 0x5E54DA5708F1A327L : 0x63C172DA28BA5B79L);
        int draw = selection.nextInt(choices.values().stream().mapToInt(Integer::intValue).sum());
        String category = "";
        for (Map.Entry<String, Integer> entry : choices.entrySet()) {
            if ((draw -= entry.getValue()) < 0) {
                category = entry.getKey();
                break;
            }
        }
        List<Entry> eligible = new ArrayList<>(roster.entries(category));
        eligible.removeIf(entry -> !entry.tier.available(command));
        Entry selected = GroundVehicleRoster.choose(eligible, selection);
        if (selected == null) return;
        String id = selected.id;
        boolean indirect = "static_artillery".equals(category) || "self_propelled_artillery".equals(category);
        if (indirect && (!layout.hasArtilleryPad() || bridge.placeIndirect == null)) {
            artilleryPlacementDiagnostic(layout, id, !layout.hasArtilleryPad() ? "template has no artillery pad" : "native emplacement API unavailable");
            return;
        }
        int[] spot = indirect ? layout.artilleryPad() : layout.point(bay.x, 0, bay.z);
        AxisAlignedBB bounds = indirect ? layout.artilleryBounds()
                : AxisAlignedBB.getBoundingBox(layout.x - layout.r + 1, 0, layout.z - layout.r + 1,
                    layout.x + layout.r, layout.world.getActualHeight(), layout.z + layout.r);
        float yaw = ((layout.turn + bay.turn + 2) & 3) * 90F;
        java.util.function.Consumer<String> rejection = reason -> artilleryPlacementDiagnostic(layout, id, reason);
        Entity vehicle = reserveColumn ? exteriorParking(layout.world, post, id, yaw)
                : indirect ? call(bridge.placeIndirect, null, layout.world, id, spot[0], spot[1], spot[2], yaw, bounds, rejection)
                : call(bridge.place, null, layout.world, id, spot[0], spot[1], spot[2], yaw, bounds);
        if (vehicle == null && !reserveColumn && !indirect && !post.isUnderground()) {
            vehicle = exteriorParking(layout.world, post, id, yaw);
        }
        if (vehicle != null) {
            applyCamouflage(vehicle, id, MilitarySites.biome(layout.world,
                    MathHelper.floor_double(vehicle.posX), MathHelper.floor_double(vehicle.posZ)));
            vehicle.getEntityData().setString(SITE_FACTION, faction);
            vehicle.getEntityData().setString(SITE_POST, post.id.toString());
            int crew = MilitaryConfig.autoCrewAtSites && !GroundVehicleRoster.nonCombat(category) ? staffRegional(vehicle, post, true) : 0;
            if (indirect && MilitaryConfig.autoCrewAtSites && crew == 0) {
                artilleryPlacementDiagnostic(layout, id, "equipment placed but crew initialization failed");
            } else if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] Parked %s for %s at %s (%d crew)",
                    id, faction, layout.site.id, crew);
        } else if (!indirect && MilitaryConfig.diagnostics) {
            FMLLog.info("[GVC military] Parking blocked for %s at %s (%d, %d, %d)", id, layout.site.id, spot[0], spot[1], spot[2]);
        }
    }

    private static Entity exteriorParking(World world, Occupation post, String id, float yaw) {
        int edge = post.footprint;
        for (int offset : new int[]{5, 11}) for (int bearing = 0; bearing < 8; bearing++) {
            double angle = (bearing + post.approach * 2) * Math.PI / 4;
            double directionX = -Math.sin(angle), directionZ = Math.cos(angle);
            double distance = (edge + offset) / Math.max(Math.abs(directionX), Math.abs(directionZ));
            int x = post.flagPos[0] + (int)Math.round(directionX * distance);
            int z = post.flagPos[2] + (int)Math.round(directionZ * distance);
            if (MilitarySites.loadedChunk(world, x >> 4, z >> 4) == null) continue;
            Occupation other = WorldSavedData_Flag.get(world).atOccupiedTerritory(x + .5, z + .5);
            if (other != null && other != post) continue;
            int floor = MilitarySiteLayout.surfaceTop(world, x, z);
            if (Math.abs(floor - post.flagPos[1]) > 8) continue;
            Entity parked = call(bridge.place, null, world, id, x, floor, z, yaw, vehicleBounds(world, x, z));
            if (parked != null) return parked;
        }
        return null;
    }

    private static AxisAlignedBB vehicleBounds(World world, int x, int z) {
        return AxisAlignedBB.getBoundingBox(x - 16, 0, z - 16, x + 17, world.getActualHeight(), z + 17);
    }

    static boolean regionalPatrol(World world, long region, int x, int y, int z, String faction, long expiry) {
        if (!canDeployAdminCrew() || !MilitaryConfig.operateGroundVehicles || bridge.stationCount == null) return false;
        UnitPresets.Preset crew = preset(faction, false);
        if (crew == null) return false;
        String[] categories = MilitaryRelations.CINDER.equals(faction) ? CINDER_COMBAT : PATROL_COMBAT;
        MilitaryRegions regions = MilitaryRegions.get(world);
        TerritorialInfluence.Power power = new TerritorialInfluence.Power(faction, null);
        MilitaryRegions.Supply lane = regions.supply(world, region, power, false);
        int roll = world.rand.nextInt(categories.length);
        for (int i = 0; i < categories.length; i++) {
            List<Entry> eligible = new ArrayList<>(rosterEntries(faction, categories[(i + roll) % categories.length]));
            eligible.removeIf(entry -> !entry.tier.regional());
            Entry selected = GroundVehicleRoster.choose(eligible, world.rand);
            if (selected == null) continue;
            String id = selected.id;
            int seats = call(bridge.stationCount, 0, id);
            if (seats <= 0 || RegionalForces.room(world, region) < seats) continue;
            float yaw = world.rand.nextInt(4) * 90F;
            Entity vehicle = call(bridge.place, null, world, id, x, y, z, yaw, vehicleBounds(world, x, z));
            if (vehicle == null) continue;
            if (!TerritorialInfluence.permitsPatrol(world, region, power, null,
                    MathHelper.floor_double(vehicle.posX), MathHelper.floor_double(vehicle.posZ))) {
                vehicle.setDead();
                continue;
            }
            if (RegionalForces.reserve(world, region, lane, seats, false) == 0) {
                vehicle.setDead();
                return false;
            }
            if (staff(vehicle, crew, null, 0, true, null, region, expiry) == 0) {
                regions.restoreManpower(world, region, lane, seats);
                vehicle.setDead();
                return false;
            }
            vehicle.getEntityData().setLong(PATROL_EXPIRY, expiry);
            applyCamouflage(vehicle, id, MilitarySites.biome(world, x, z));
            vehicle.getEntityData().setLong("MilitaryPatrolRegion", region);
            return true;
        }
        return false;
    }

    static boolean inPatrolRegion(Entity vehicle, double x, double z) {
        NBTTagCompound data = vehicle.getEntityData();
        if (!data.hasKey("MilitaryPatrolRegion")) return true;
        int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z);
        long region = data.getLong("MilitaryPatrolRegion");
        String faction = data.getString(CREW_FACTION);
        return faction.isEmpty() ? region == MilitaryRegions.get(vehicle.worldObj).key(vehicle.worldObj, bx, bz)
                : TerritorialInfluence.permitsPatrol(vehicle.worldObj, region, new TerritorialInfluence.Power(faction, null), null, bx, bz);
    }

    private static void applyCamouflage(Entity vehicle, String id, String climate) {
        Map<String, String> skins = camouflage.get(id);
        String expected = skins == null ? null : skins.get(climate);
        if (expected == null || expected.length() > 96) return;
        try {
            Class<?> type = vehicle.getClass();
            String current = (String)type.getMethod("getTextureName").invoke(vehicle);
            Object definition = type.getMethod("getAcInfo").invoke(vehicle);
            if (current == null || current.isEmpty() || definition == null) return;
            Method next = definition.getClass().getMethod("getNextTextureName", String.class);
            String candidate = current;
            for (int i = 0; i < 24; i++) {
                if (expected.equalsIgnoreCase(candidate)) {
                    type.getMethod("setTextureName", String.class).invoke(vehicle, candidate);
                    return;
                }
                candidate = (String)next.invoke(definition, candidate);
                if (candidate == null || candidate.equals(current)) return;
            }
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            // Some content integrations expose only the placement and staffing API.
        }
    }

    private static void artilleryPlacementDiagnostic(MilitarySiteLayout layout, String vehicle, String reason) {
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] Artillery %s at %s centered at (%d, %d): %s",
                vehicle, layout.site.id, layout.x, layout.z, reason);
    }

    /** Returns the recruitment category, or an empty string for vehicles without GVCO crew stations. */
    public static String crewType(Entity vehicle) {
        return bridge == null || vehicle == null ? "" : call(bridge.crewType, "", vehicle);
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
        int count = staff(vehicle, preset, owner, 0, true, null, 0, 0, false, true);
        if (count > 0) vehicle.getEntityData().setBoolean(CampaignProgress.ADMIN_ENTITY, true);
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
            PlatoonOrder stationOrder = "static".equals(movementStatus(vehicle)) ? PlatoonOrder.Hold : PlatoonOrder.Defend;
            squad.order(stationOrder, vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ);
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
        return staff(vehicle, preset, owner, cost, patrol, null);
    }

    private static int staffRegional(Entity vehicle, Occupation site, boolean initial) {
        if (!initial && MilitaryConfig.regionalVehicleChance == 0) return 0;
        UnitPresets.Preset preset = preset(site.faction(), false);
        if (preset == null) return 0;
        if (!initial) return staff(vehicle, preset, null, 0, true, site);
        World world = vehicle.worldObj;
        long key = MilitaryRegions.get(world).key(world, site.flagPos[0], site.flagPos[2]);
        return staff(vehicle, preset, null, 0, true, site, key, world.getTotalWorldTime() + 54000);
    }

    static boolean hasSiegeCrew(Occupation site) {
        return bridge != null && siteParking(site) && MilitaryConfig.regionalVehicleChance > 0
                && (site.category() == SettlementCategory.MILITARY_INSTALLATION || site.category() == SettlementCategory.CITY
                || site.category() == SettlementCategory.LARGE_FORTIFIED_POSITION);
    }

    private static boolean siteParking(Occupation site) {
        return "modular".equals(site.registrationSource()) ? site.modularParking : bays.containsKey(site.type);
    }

    static int replenish(World world, Occupation site, boolean wave) {
        if (bridge == null || !siteParking(site) || wave && !hasSiegeCrew(site)) return 0;
        int chance = MilitaryConfig.regionalVehicleChance * (MilitaryRelations.permanentlyHostile(site.faction()) ? 3 : 1);
        if (chance == 0 || !wave && world.rand.nextInt(100) >= chance) return 0;
        int[] p = site.flagPos;
        int radius = Math.max(site.radius, site.footprint + 16);
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(p[0] - radius, p[1] - 12, p[2] - radius,
                p[0] + radius, p[1] + 12, p[2] + radius);
        for (Object entry : world.getEntitiesWithinAABB(Entity.class, area)) {
            Entity vehicle = (Entity)entry;
            if (vehicle.isDead || !site.id.toString().equals(vehicle.getEntityData().getString(SITE_POST))
                    || !vehicle.getEntityData().hasKey(SITE_FACTION) || call(bridge.owner, null, vehicle) != null) continue;
            PlatoonOBJ squad = assignedSquad(vehicle);
            if (wave && (!site.faction().equals(vehicle.getEntityData().getString(SITE_FACTION))
                    || !MilitaryOccupation.separated(world, site, vehicle.posX, vehicle.posY, vehicle.posZ))) continue;
            if (!site.faction().equals(vehicle.getEntityData().getString(CREW_FACTION))) {
                if (squad != null && squad.size() > 0) continue;
                vehicle.getEntityData().removeTag(CREW_SQUAD);
                vehicle.getEntityData().removeTag(CREW_FACTION);
                vehicle.getEntityData().removeTag(CREW_OWNER);
            }
            UnitPresets.Preset crew = preset(site.faction(), false);
            int filled = crew == null ? 0 : staff(vehicle, crew, null, 0, true, site, 0, 0, wave);
            if (filled > 0) {
                vehicle.getEntityData().setString(SITE_FACTION, site.faction());
                return filled;
            }
        }
        return 0;
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost, boolean patrol, Occupation site) {
        return staff(vehicle, preset, owner, cost, patrol, site, 0, 0);
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost, boolean patrol,
                             Occupation site, long key, long expiry) {
        return staff(vehicle, preset, owner, cost, patrol, site, key, expiry, false);
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost, boolean patrol,
                             Occupation site, long key, long expiry, boolean wave) {
        return staff(vehicle, preset, owner, cost, patrol, site, key, expiry, wave, false);
    }

    private static int staff(Entity vehicle, UnitPresets.Preset preset, UUID owner, long cost, boolean patrol,
                             Occupation site, long key, long expiry, boolean wave, boolean admin) {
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
        boolean reserve = site != null && expiry == 0;
        MilitaryRegions.Supply lane = null;
        if (reserve) {
            MilitaryRegions regions = MilitaryRegions.get(vehicle.worldObj);
            key = regions.key(vehicle.worldObj, site.flagPos[0], site.flagPos[2]);
            lane = regions.supply(vehicle.worldObj, key, TerritorialInfluence.power(site), false);
            if (RegionalForces.reserve(vehicle.worldObj, key, lane, seats.length, false) == 0) return 0;
            expiry = vehicle.worldObj.getTotalWorldTime() + 54000;
        }
        List<EntityMilitaryUnit> crew = new ArrayList<>();
        EntityPlayerMP commander = owner == null ? null : FactionOffice.online(owner);
        boolean campaignAdmin = admin || commander != null && !CampaignProgress.eligible(commander);
        String qualification = crewType(vehicle);
        for (int seat : seats) {
            EntityMilitaryUnit unit = new EntityMilitaryUnit(vehicle.worldObj);
            unit.setLocationAndAngles(vehicle.posX, vehicle.posY, vehicle.posZ, vehicle.rotationYaw, 0);
            unit.configure(preset, owner, site);
            if (campaignAdmin) unit.getEntityData().setBoolean(CampaignProgress.ADMIN_ENTITY, true);
            unit.reinforcing = wave || reserve;
            unit.siegeWave = wave;
            if (expiry > 0) unit.regional(key, expiry, site == null ? null : site.owner);
            boolean spawned = vehicle.worldObj.spawnEntityInWorld(unit);
            if (spawned) {
                crew.add(unit);
                if (expiry > 0) RegionalForces.track(unit);
            }
            if (!spawned || !mount(vehicle, unit, seat)) {
                for (EntityMilitaryUnit member : crew) {
                    if (member.ridingEntity != null) member.mountEntity(null);
                    member.setDead();
                }
                if (reserve) MilitaryRegions.get(vehicle.worldObj).restoreManpower(vehicle.worldObj, key, lane, seats.length);
                return 0;
            }
            unit.assignGroundVehicle(vehicle.getUniqueID(), seat);
            unit.qualifyForVehicle(qualification);
        }
        if (squad == null) {
            squad = PlatoonOBJ.create(crew.get(0));
            station(vehicle, squad, patrol, site);
        }
        bindSquad(vehicle, squad, preset.faction, owner);
        if (account != null) account.currency -= cost;
        for (EntityMilitaryUnit unit : crew) {
            unit.setPlatoon(squad);
            if (site != null) TerritoryCapture.trackDefender(unit, site);
            if (account != null) {
                economy.recruit(unit, preset, capability(vehicle));
                if (!campaignAdmin) CampaignProgress.recruited(commander, unit, preset);
            }
        }
        return crew.size();
    }

    private static void station(Entity vehicle, PlatoonOBJ squad, boolean patrol, Occupation site) {
        if (patrol && !"static".equals(movementStatus(vehicle))) {
            int radius = site == null ? MilitaryConfig.vehiclePatrolRadius : Math.min(site.radius, MilitaryConfig.vehiclePatrolRadius);
            double x = site == null ? vehicle.posX : site.flagPos[0] + .5;
            double z = site == null ? vehicle.posZ : site.flagPos[2] + .5;
            squad.areaPatrol(x, vehicle.boundingBox.minY, z, radius);
        } else {
            squad.order(PlatoonOrder.Hold, vehicle.posX, vehicle.boundingBox.minY, vehicle.posZ);
        }
    }

    static List<String> availableCrewSources(EntityPlayer player) {
        List<String> sources = new ArrayList<>();
        boolean station = false;
        Entity vehicle = lookedAt(player);
        if (crewType(vehicle).isEmpty()) return sources;
        for (Object nearby : player.worldObj.getEntitiesWithinAABB(EntityMilitaryTrader.class, player.boundingBox.expand(8, 8, 8))) {
            EntityMilitaryTrader trader = (EntityMilitaryTrader)nearby;
            if (!crewRecruiter(player, trader)) continue;
            station = true;
            String faction = trader.faction();
            if (!sources.contains(faction) && eligibleCrewSource(player, faction, vehicle)) sources.add(faction);
        }
        if (!station) return sources;
        String own = MilitaryRelations.serviceFaction(player.getUniqueID());
        if (!own.isEmpty() && !sources.contains(own) && eligibleCrewSource(player, own, vehicle)) sources.add(own);
        if (!sources.contains("free_company") && eligibleCrewSource(player, "free_company", vehicle)) sources.add("free_company");
        return sources;
    }

    private static boolean crewRecruiter(EntityPlayer player, EntityMilitaryTrader trader) {
        return player.getDistanceSqToEntity(trader) <= 64 && MilitaryRecruitment.permitted(player, trader, trader.post())
                && MilitaryTraders.canRecruit(trader.location().role);
    }

    private static boolean eligibleCrewSource(EntityPlayer player, String faction, Entity vehicle) {
        UnitPresets.Preset preset = preset(faction, true);
        return preset != null && MilitaryRelations.permitsTrade(player, faction)
                && MilitaryRecruitment.lock(player, preset).isEmpty() && crewVehicleLock(player, faction, vehicle).isEmpty();
    }

    private static String crewVehicleLock(EntityPlayer player, String faction, Entity vehicle) {
        if (bridge.vehicleType == null || !bridge.vehicleType.getDeclaringClass().isInstance(vehicle)) return "";
        String type = call(bridge.vehicleType, "", vehicle);
        Item item = type.isEmpty() ? null : call(bridge.item, null, type);
        if (item == null) return "";
        Entry known = marketEntry(faction, item);
        if (known == null) {
            for (String source : MilitaryRelations.factions()) {
                Entry candidate = marketEntry(source, item);
                if (candidate != null && (known == null || candidate.tier.reputation > known.tier.reputation)) known = candidate;
            }
        }
        if (known == null) return "";
        int score = MilitaryRelations.personalReputation(player.getUniqueID(), faction);
        if (score < MilitaryCommerce.vehicleCrewRequirement(known)) return "reputation_locked";
        return MilitaryCommerce.vehicleAllegiance(player, faction, known) ? "" : "allegiance_locked";
    }

    static String hire(EntityPlayer player, String requested) { return hire(player, requested, ""); }

    static String hire(EntityPlayer player, String requested, String source) {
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
            if (next <= distance && crewRecruiter(player, candidate)
                    && (source.isEmpty() || source.equals(candidate.faction()) || MilitaryRelations.member(owner, source)
                        || source.equals(MilitaryRelations.serviceFaction(owner))
                        || "free_company".equals(source))) {
                trader = candidate;
                distance = next;
            }
        }
        if (trader == null) return source.isEmpty() ? "trader" : "crew_source";
        String faction = source.isEmpty() ? trader.faction() : source;
        if (!MilitaryRelations.permitsTrade(player, faction)) return "crew_source";
        UnitPresets.Preset preset = preset(faction, true);
        if (preset == null) return "unavailable";
        String lock = MilitaryRecruitment.lock(player, preset);
        if (lock.isEmpty()) lock = crewVehicleLock(player, faction, vehicle);
        if (!lock.isEmpty()) return lock;
        int count = call(bridge.vacant, new int[0], vehicle).length;
        if (count == 0) return "crew_full";
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner);
        if (count > MilitaryRecruitment.limit(owner) - account.activeCount()) return "limit";
        long price = crewPrice(owner, preset, count, capability(vehicle));
        if (account.currency < price) return "funds";
        return staff(vehicle, preset, owner, price, false) > 0 ? "crew_hired" : "crew_full";
    }

    private static UnitPresets.Preset preset(String faction, boolean hire) {
        List<UnitPresets.Preset> options = UnitPresets.pool(faction, !hire);
        for (UnitPresets.Preset option : options) if ("crew".equals(option.classification)) return option;
        return bestPreset(faction, options);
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
        Map<UUID, Entity> hulls = loadedHulls.get(unit.worldObj);
        Entity vehicle = hulls == null ? null : hulls.get(id);
        Entity last = unit.lastGroundVehicle();
        Entity known = vehicle == null ? last : vehicle;
        if (known != null && id.equals(known.getUniqueID()) && (known.isDead || call(bridge.destroyed, false, known))) {
            Entity riding = unit.ridingEntity;
            unit.assignGroundVehicle(null, -1);
            if (riding != null && vehicleOf(riding) == known) unit.mountEntity(null);
            return;
        }
        if (!isLoaded(vehicle)) return;
        Entity riding = unit.ridingEntity;
        if (riding != null) {
            if (isLoaded(riding) && riding.riddenByEntity == unit) {
                if (vehicleOf(riding) == vehicle) unit.rememberGroundVehicle(vehicle);
                return;
            }
            detachForUnload(unit);
        }
        // The hull can leave the area while a rider's adjacent chunk is unloaded.
        // Do not use the saved UUID to mount a distant hull.
        double radius = Math.max(6, call(bridge.clearanceRadius, 0D, vehicle) + 3);
        if (unit.getDistanceSqToEntity(vehicle) > radius * radius) return;
        if (restoreSeat(vehicle, unit, seat) || unit.isGroundPassenger()) return;
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        // A surviving occupant can hold the original station. Wait for a loaded seat before trying alternatives.
        if (seat >= 0 && seat < occupants.length && isLoaded(occupants[seat])) {
            for (int vacant : call(bridge.vacant, new int[0], vehicle)) {
                if (restoreSeat(vehicle, unit, vacant)) {
                    unit.assignGroundVehicle(id, vacant);
                    return;
                }
            }
        }
    }

    private static boolean restoreSeat(Entity vehicle, EntityMilitaryUnit unit, int seat) {
        if (!mount(vehicle, unit, seat)) return false;
        if (isLoaded(unit.ridingEntity)) return true;
        detachForUnload(unit);
        return false;
    }

    static PlatoonOBJ assignedSquad(Entity vehicle) {
        return PlatoonOBJ.find(vehicle.worldObj, MilitaryEconomy.parseUuid(vehicle.getEntityData().getString(CREW_SQUAD)));
    }

    private static void bindSquad(Entity vehicle, PlatoonOBJ squad, String faction, UUID owner) {
        NBTTagCompound fireSupport = FireSupportOrders.order(vehicle);
        if (FireSupportOrders.active(fireSupport) && !FireSupportOrders.belongs(fireSupport, owner, squad)) {
            FireSupportOrders.cancel(vehicle, null);
        }
        vehicle.getEntityData().setString(CREW_SQUAD, squad.id().toString());
        vehicle.getEntityData().setString(CREW_FACTION, faction);
        vehicle.getEntityData().setString(CREW_OWNER, owner == null ? "" : owner.toString());
        syncOwnedHull(vehicle.worldObj, vehicle);
    }

    static ChatComponentText debug(Entity vehicle) {
        Control control = controls.get(vehicle);
        PlatoonOBJ squad = assignedSquad(vehicle);
        StringBuilder seats = new StringBuilder();
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        for (int i = 0; i < occupants.length; i++) {
            Entity rider = occupants[i];
            if (i > 0) seats.append(", ");
            seats.append(i).append('/').append(call(bridge.stationRole, "seat", vehicle, i)).append('=')
                    .append(rider == null ? "vacant" : rider.getCommandSenderName());
        }
        String recent = control == null ? "controller has no update" : "target=" + control.targetId + " navigation=" + control.navigation
                + " intent=" + control.intent + " " + control.route.debug(vehicle) + " perception=" + control.perception.status()
                + " weapons=" + control.weapons + " lastUpdate=" + control.tick + " lastShot=" + control.lastShot;
        NBTTagCompound fireSupport = FireSupportOrders.order(vehicle);
        return new ChatComponentText("Vehicle " + vehicle.getUniqueID() + " squad=" + (squad == null ? "unassigned" : squad.id())
                + " order=" + (squad == null ? "-" : squad.getOrder()) + " seats [" + seats + "] " + recent
                + (fireSupport == null ? "" : " fireSupport=" + fireSupport.getString("State")
                    + " at (" + fireSupport.getDouble("X") + ", " + fireSupport.getDouble("Y")
                    + ", " + fireSupport.getDouble("Z") + ")"));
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
        if (bridge == null) return;
        EntityLivingBase attacker = MilitarySystem.combatAttacker(source);
        if (attacker == null || !attacker.isEntityAlive() || vehicleOf(attacker.ridingEntity) == vehicle) return;
        NBTTagCompound data = vehicle.getEntityData();
        String faction = data.hasKey(CREW_FACTION) ? data.getString(CREW_FACTION) : data.getString(SITE_FACTION);
        CampaignProgress.vehicleHit(vehicle, attacker, faction);
        if (!MilitaryConfig.operateGroundVehicles) return;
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

    static boolean destroyedForCampaign(Entity vehicle) {
        return bridge != null && call(bridge.destroyed, false, vehicle);
    }

    private static boolean expirePatrol(Entity vehicle) {
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        for (Entity occupant : occupants) {
            if (occupant != null && (!(occupant instanceof EntityMilitaryUnit)
                    || ((EntityMilitaryUnit)occupant).owner() != null)) return false;
        }
        for (Entity occupant : occupants) {
            if (occupant != null) {
                occupant.mountEntity(null);
                occupant.setDead();
            }
        }
        vehicle.setDead();
        return true;
    }

    static void refreshFormerFaction(Entity vehicle) {
        if (bridge == null || !bridge.combatVehicleClass.isInstance(vehicle)) return;
        NBTTagCompound data = vehicle.getEntityData();
        String siteFaction = data.getString(SITE_FACTION), crewFaction = data.getString(CREW_FACTION);
        boolean formerSite = FactionDissolution.orphan(siteFaction);
        boolean formerCrew = FactionDissolution.orphan(crewFaction);
        if (siteFaction.isEmpty() && !formerCrew) return;
        UUID post = MilitaryEconomy.parseUuid(data.getString(SITE_POST));
        Occupation home = post == null ? null : hmggvcmob.world.WorldSavedData_Flag.get(vehicle.worldObj).byId(post);
        String successor = home == null || !MilitaryRelations.available(home.faction()) ? MilitaryRelations.INDEPENDENT : home.faction();
        boolean succession = home != null && home.politicalTransferTenure == home.tenure;
        UUID owner = MilitaryEconomy.parseUuid(data.getString(CREW_OWNER));
        if (formerSite || succession && !siteFaction.isEmpty() && !siteFaction.equals(successor)) data.setString(SITE_FACTION, successor);
        if (formerCrew || succession && owner == null && !crewFaction.isEmpty() && !crewFaction.equals(successor)) {
            data.setString(CREW_FACTION, owner == null ? successor : TerritoryCapture.claimFaction(owner));
            controls.remove(vehicle);
        }
    }

    private static void tick(Entity vehicle) {
        if (bridge == null) return;
        refreshFormerFaction(vehicle);
        long expiry = vehicle.getEntityData().getLong(PATROL_EXPIRY);
        if (expiry > 0) {
            if (call(bridge.owner, null, vehicle) != null) vehicle.getEntityData().removeTag(PATROL_EXPIRY);
            else if (expiry <= vehicle.worldObj.getTotalWorldTime() && expirePatrol(vehicle)) return;
        }
        if (!MilitaryConfig.operateGroundVehicles) return;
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
        NBTTagCompound support = FireSupportOrders.order(vehicle);
        if (member == null) {
            if (FireSupportOrders.active(support)) support.setString("State", "no_operator");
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
        if (control.tick == Long.MIN_VALUE) control.nextSeatChange = now + 40;
        control.tick = now;
        if (control.category.isEmpty()) control.category = call(bridge.vehicleCategory, "", vehicle);
        PlatoonOrder order = squad.getOrder();
        if (control.lastOrder != order) {
            control.route.reset();
            control.reposition = null;
            control.repositionLimit = 0;
            control.recentPositions.clear();
            control.stationGoal = null;
            control.nextStation = now;
            control.lastOrder = order;
        }
        int patrolRadius = squad.areaPatrolRadius();
        boolean stationed = order == PlatoonOrder.Defend || patrolRadius > 0;
        double leashRadius = patrolRadius > 0 ? patrolRadius : MilitaryGroundNavigation.STATION_RADIUS;
        int modes = fireModes();
        double range = MilitaryConfig.crewTargetRange;
        EntityMilitaryUnit[] stations = new EntityMilitaryUnit[occupants.length];
        for (int seat = 0; seat < occupants.length; seat++) {
            EntityMilitaryUnit unit = assignedOperator(vehicle, occupants[seat]);
            if (unit != null && unit.getPlatoon() == squad) stations[seat] = unit;
            else if (occupants[seat] instanceof EntityMilitaryUnit && occupants[seat].isEntityAlive()) {
                EntityMilitaryUnit passenger = (EntityMilitaryUnit)occupants[seat];
                if (passenger.isGroundPassenger() && vehicle.getUniqueID().equals(passenger.groundVehicle())
                        && faction.equals(passenger.faction()) && Objects.equals(owner, passenger.owner())) stations[seat] = passenger;
            }
        }
        Contact contact = control.perception.update(vehicle, squad, stations, range, modes, now);
        Entity target = contact == null ? null : contact.resolveEntity(vehicle.worldObj);
        int id = target == null ? -1 : target.getEntityId();
        if (id != control.targetId && (!"artillery".equals(crewType(vehicle))
                || control.targetId < 0 || id < 0)) {
            control.reposition = null;
            control.nextReposition = now;
            control.repositionAttempt = 0;
            control.repositionLimit = 0;
            control.recentPositions.clear();
        }
        control.targetId = id;

        Vector3d anchor = squad.groundOrderPosition(vehicle.worldObj);
        boolean takingCover = withdraw(vehicle, squad, member, occupants, control, anchor, order, stationed, now);
        if (takingCover != control.takingCover) {
            control.route.reset();
            control.takingCover = takingCover;
        }
        boolean fleeing = takingCover && control.withdrawal.fleeing(now);
        boolean manual = FireSupportOrders.active(support);
        if (manual) {
            if (FireSupportOrders.update(vehicle, support, supportOperators(vehicle, owner, stations), owner, squad, takingCover)) {
                control.lastShot = now;
            }
            control.weapons = "fire support " + support.getString("State");
        } else {
            control.engagement.update(vehicle, stations, control.perception, contact, modes, INDIRECT_FIRE, squad.ceasesFire(), fleeing, now);
            control.weapons = control.engagement.status();
            control.lastShot = Math.max(control.lastShot, control.engagement.lastShot());
        }

        Vector3d goal;
        if (takingCover) {
            goal = control.withdrawal.goal();
            control.intent = control.withdrawal.state(now);
        } else if (manual) {
            goal = null;
            control.intent = "fire support";
        } else if (contact != null && (stationed || order == PlatoonOrder.Attack || order == PlatoonOrder.Patrol)
                && !squad.ceasesFire() && modes != 0 && "ready".equals(movementStatus(vehicle))
                && (control.engagement.primary() != VehicleEngagement.Result.NO_WEAPON || order == PlatoonOrder.Attack)) {
            goal = destination(vehicle, control, order, contact, stationed ? anchor : null, leashRadius);
            control.intent = goal == null ? "engaging contact" : "engagement positioning";
            if (goal == null && control.repositionLimit >= 4 && stationed) {
                goal = stationPatrol(vehicle, control, anchor, leashRadius, now);
            }
        } else if (stationed) {
            goal = stationPatrol(vehicle, control, anchor, leashRadius, now);
            control.intent = goal == null ? "defending station" : "area patrol";
        } else {
            goal = order.holdsPosition() ? null : anchor;
            control.intent = "squad " + order;
        }
        if (!manual && !takingCover && MilitaryConfig.infantryTransport) {
            Vector3d transport = transport(vehicle, control, member, occupants, goal, order, target, now);
            if (transport != goal) control.intent = "infantry transport";
            goal = transport;
        }
        if (!manual && MilitaryConfig.crewReassignment && now >= control.nextSeatChange) {
            Entity fireTarget = VehicleEngagement.permitted(member, target, range + 6, now) ? target : null;
            control.nextSeatChange = now + (replaceSeat(vehicle, occupants, goal != null, fireTarget, modes)
                    ? MilitaryConfig.crewReplacementTicks : 10);
        }
        double arrival = order == PlatoonOrder.Follow ? Math.max(6, call(bridge.clearanceRadius, 1.0, vehicle) + 3)
                : goal != null && goal == control.reposition ? 1.2 : 2.6;
        Vector3d leash = stationed && !fleeing ? anchor : null;
        float heading = control.engagement.hullHeading();
        String alignment = !manual && !takingCover && goal == null && (stationed || order == PlatoonOrder.Attack)
                && control.engagement.needsPosition(now) && control.repositionLimit < 4 && Float.isFinite(heading)
                ? control.route.alignHull(vehicle, heading, now) : null;
        control.navigation = alignment == null ? control.route.tick(vehicle, goal, arrival, leash, leashRadius) : alignment;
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
                control.route.blocked(now), (x, y, z, yaw) -> sampleGround(vehicle, x, y, z, yaw));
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

    private static Vector3d stationPatrol(Entity vehicle, Control control, Vector3d anchor, double leash, long now) {
        if (anchor == null || "static".equals(movementStatus(vehicle))) return null;
        if (Math.hypot(control.stationAnchor.x - anchor.x, control.stationAnchor.z - anchor.z) > 1
                || Math.abs(control.stationAnchor.y - anchor.y) > 1) {
            control.stationAnchor.set(anchor);
            control.stationGoal = null;
            control.nextStation = now;
        }
        if (Math.hypot(anchor.x - vehicle.posX, anchor.z - vehicle.posZ) > leash) return anchor;
        if (control.stationGoal != null) {
            if (now < control.stationDeadline && !"arrived".equals(control.navigation)
                    && !control.route.blocked(now)) return control.stationGoal;
            control.stationGoal = null;
            control.nextStation = now + 32;
        }
        if (now < control.nextStation) return null;
        control.nextStation = now + 48;
        double radius = leash > MilitaryGroundNavigation.STATION_RADIUS ? leash * .76
                : Math.min(10, Math.max(6, call(bridge.clearanceRadius, 1.0, vehicle) + 2.5));
        for (int attempt = 0; attempt < 8; attempt++) {
            int heading = control.stationBearing++ & 7;
            double angle = heading * Math.PI / 4;
            double x = anchor.x + radius * Math.cos(angle), z = anchor.z + radius * Math.sin(angle);
            if (Math.hypot(x - vehicle.posX, z - vehicle.posZ) <= 3.4 || !inPatrolRegion(vehicle, x, z)) continue;
            float yaw = (float)Math.toDegrees(Math.atan2(vehicle.posX - x, z - vehicle.posZ));
            double y = sampleGround(vehicle, x, anchor.y, z, yaw);
            if (!Double.isFinite(y)) continue;
            control.stationGoal = new Vector3d(x, y, z);
            control.stationDeadline = now + 150 + (long)(radius * 12);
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

    private static int fireModes() {
        return (MilitaryConfig.crewDirectFire ? DIRECT_FIRE : 0)
                | (MilitaryConfig.crewIndirectFire ? INDIRECT_FIRE : 0) | (MilitaryConfig.crewGuidedFire ? GUIDED_FIRE : 0);
    }

    static Class<? extends Entity> combatVehicleClass() {
        return bridge.combatVehicleClass;
    }

    static double vehicleAwareness(Entity vehicle, double base) {
        return Math.max(base, call(bridge.awareness, base, vehicle, (double)MilitaryConfig.crewVehicleAwarenessLimit));
    }

    static boolean recognizes(Entity vehicle, EntityMilitaryUnit observer, Entity contact) {
        if (bridge.recognizeHull != null) return call(bridge.recognizeHull, false, vehicle, observer, contact);
        if (!(contact instanceof EntityLivingBase)) return false;
        if (bridge.recognizeFromSeat != null) return call(bridge.recognizeFromSeat, false, vehicle, observer, contact);
        if (bridge.recognize != null) return call(bridge.recognize, false, vehicle, contact);
        return observer.getEntitySenses().canSee(contact);
    }

    static Entity combatTarget(Entity contact) {
        return bridge.combatHull == null || contact == null ? contact : call(bridge.combatHull, contact, contact);
    }

    static Entity combatBody(Entity contact) {
        return bridge.combatHull != null || !(contact instanceof EntityLivingBase) ? contact
                : call(bridge.legacyCombatTarget, contact, contact);
    }

    static boolean isCombatVehicle(Entity target) {
        return bridge.combatVehicleClass != null && bridge.combatVehicleClass.isInstance(target);
    }

    static boolean blockLegacyNuclearProjectile(Entity entity) {
        if (MilitaryConfig.crewNuclearWeapons || bridge == null || bridge.registerOperatorSupply != null
                || !bridge.nativeProjectile.isInstance(entity) || bridge.projectileShooter == null
                || bridge.projectileInfo == null || bridge.nuclearYield == null) return false;
        try {
            return bridge.projectileShooter.get(entity) instanceof EntityMilitaryUnit
                    && bridge.nuclearYield.getInt(bridge.projectileInfo.invoke(entity)) > 0;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    static boolean isNativeProjectile(Entity source) {
        return bridge != null && bridge.nativeProjectile != null && bridge.nativeProjectile.isInstance(source);
    }

    static Entity combatOperator(Entity vehicle) {
        return bridge == null ? null : call(bridge.combatRider, null, vehicle);
    }

    static boolean liveCombatVehicle(Entity target) {
        return bridge != null && call(bridge.liveCombatHull, false, target);
    }

    static boolean hostileVehicle(EntityMilitaryUnit source, Entity target) {
        Entity representative = call(bridge.combatRider, null, target);
        if (representative instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer)representative;
            return !player.capabilities.disableDamage && !source.isOnSameTeam(player) && MilitaryRelations.hostile(source, player);
        }
        if (representative instanceof EntityLivingBase && MilitaryRelations.faction(representative) != null) {
            return !source.isOnSameTeam((EntityLivingBase)representative) && MilitaryRelations.hostile(source, representative);
        }
        UUID owner = call(bridge.owner, null, target);
        return owner != null && MilitaryRelations.hostileOwnedVehicle(source, owner);
    }

    static boolean stationCanEngage(Entity vehicle, EntityMilitaryUnit operator, Entity target, int modes) {
        if (bridge.stationCanEngageHull != null) return call(bridge.stationCanEngageHull, false, vehicle, operator, target, modes);
        return target instanceof EntityLivingBase && call(bridge.stationCanEngage, false, vehicle, operator, target, modes);
    }

    static String operateStation(Entity vehicle, EntityMilitaryUnit operator, Entity target, int modes, int aimError) {
        operator.stationAimError = aimError;
        try {
            if (bridge.operateHull != null) return call(bridge.operateHull, "unavailable", vehicle, operator, target, modes);
            return target instanceof EntityLivingBase ? call(bridge.operate, "unavailable", vehicle, operator, target, modes) : "unavailable";
        } finally {
            operator.stationAimError = 0;
        }
    }

    static boolean fireSupportEnabled() {
        return bridge != null && bridge.describeIndirect != null && bridge.operateIndirect != null
                && bridge.registerController != null && bridge.drivePose != null && bridge.mobility != null
                && MilitaryConfig.operateGroundVehicles && MilitaryConfig.crewIndirectFire;
    }

    static boolean supportOwner(Entity vehicle, UUID owner) {
        if (owner == null || !owner.toString().equals(vehicle.getEntityData().getString(CREW_OWNER))) return false;
        UUID registered = call(bridge.owner, null, vehicle);
        return registered == null || owner.equals(registered);
    }

    static Entity supportVehicle(EntityMilitaryUnit unit, UUID owner) {
        Entity vehicle = vehicleOf(unit.ridingEntity);
        if (vehicle == null || vehicle.isDead || assignedOperator(vehicle, unit) == null
                || !supportOwner(vehicle, owner) || !"artillery".equals(crewType(vehicle))) return null;
        return vehicle;
    }

    static String[] supportEquipment(Entity vehicle, UUID owner) {
        Entity[] occupants = call(bridge.occupants, new Entity[0], vehicle);
        String[] detail = call(bridge.describeIndirect, new String[0], vehicle, supportOperators(vehicle, owner, occupants));
        return detail.length == 5 ? detail : new String[]{"unavailable", vehicle.getCommandSenderName(), "", "0", "0"};
    }

    private static Entity[] supportOperators(Entity vehicle, UUID owner, Entity[] candidates) {
        Entity[] allowed = new Entity[candidates.length];
        if (owner == null) return allowed;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner);
        PlatoonOBJ squad = assignedSquad(vehicle);
        if (squad == null) return allowed;
        for (int i = 0; i < candidates.length; i++) {
            EntityMilitaryUnit unit = assignedOperator(vehicle, candidates[i]);
            if (unit == null || !owner.equals(unit.owner()) || unit.getPlatoon() != squad) continue;
            MilitaryEconomy.Personnel record = account.roster.get(unit.getUniqueID());
            if (record != null && record.active()) allowed[i] = unit;
        }
        return allowed;
    }

    static boolean indirectGroupApi(Entity vehicle) {
        return bridge != null && bridge.operateIndirectGroup != null && "artillery".equals(crewType(vehicle));
    }

    static String operateIndirectGroup(Entity vehicle, EntityMilitaryUnit operator,
                                       java.util.function.BiFunction<Double, Double, net.minecraft.util.Vec3> chooseImpact) {
        return call(bridge.operateIndirectGroup, "unavailable", vehicle, operator, chooseImpact);
    }

    static boolean indirectPositionApi() { return bridge != null && bridge.operateIndirect != null; }

    static String operateIndirectAt(Entity vehicle, Entity[] operators, double x, double y, double z) {
        return call(bridge.operateIndirect, "unavailable", vehicle, operators, x, y, z);
    }

    static void scanStation(Entity vehicle, EntityMilitaryUnit operator) {
        call(bridge.scan, null, vehicle, operator);
    }

    static void trackStation(Entity vehicle, EntityMilitaryUnit operator, Contact contact) {
        call(bridge.track, null, vehicle, operator, contact.position.x, contact.aimY, contact.position.z);
    }

    private static Vector3d destination(Entity vehicle, Control control, PlatoonOrder order,
                                        Contact contact, Vector3d anchor, double leashRadius) {
        Vector3d position = contact.position;
        double dx = position.x - vehicle.posX, dz = position.z - vehicle.posZ;
        double range = Math.hypot(dx, dz);
        VehicleEngagement.Result weapon = control.engagement.primary();
        if (range < .1) return null;
        if (weapon == VehicleEngagement.Result.NO_WEAPON) return order == PlatoonOrder.Attack
                && !contact.local && control.tick - contact.lastSeen < 100 ? position : null;
        double standoff = Math.max(8.0, combatStandoff(control.category, range, weapon));
        if (weapon.priority >= VehicleEngagement.Result.AIMING.priority) {
            control.reposition = null;
            if (weapon == VehicleEngagement.Result.FIRED) {
                control.repositionLimit = 0;
                control.recentPositions.clear();
            }
            return null;
        }
        if (control.reposition != null) {
            boolean arrived = Math.hypot(control.reposition.x - vehicle.posX, control.reposition.z - vehicle.posZ) <= 1.3
                    && Math.abs(control.reposition.y - vehicle.boundingBox.minY) <= 2.15;
            if (!arrived && control.tick < control.repositionUntil) return control.reposition;
            control.reposition = null;
            control.nextReposition = control.tick + (arrived ? 24 : 8);
            return null;
        }
        if (control.engagement.needsPosition(control.tick)) {
            if (control.tick < control.nextReposition || control.repositionLimit >= 4) return null;
            if (weapon == VehicleEngagement.Result.YAW && Float.isFinite(control.engagement.hullHeading())
                    && control.repositionLimit == 0 && control.tick < control.nextReposition + 35) return null;
            control.nextReposition = control.tick + 110;
            control.repositionLimit++;
            control.reposition = order == PlatoonOrder.Defend && anchor != null && weapon == VehicleEngagement.Result.LINE
                    ? defensiveFiringPosition(vehicle, position, contact.aimY, control, anchor, leashRadius)
                    : combatPosition(vehicle, position, contact.aimY, standoff, control, weapon, anchor, leashRadius);
            if (control.reposition != null) {
                control.recentPositions.add(control.reposition);
                control.repositionUntil = control.tick + 280;
            }
            return control.reposition;
        }
        if (order != PlatoonOrder.Attack || range <= standoff + 3) return null;
        double fraction = (range - standoff) / range;
        double goalY = vehicle.boundingBox.minY + fraction * (position.y - vehicle.boundingBox.minY);
        return new Vector3d(vehicle.posX + dx * fraction, goalY, vehicle.posZ + dz * fraction);
    }

    private static double combatStandoff(String category, double distance, VehicleEngagement.Result weapon) {
        if (weapon == VehicleEngagement.Result.RANGE) return distance * .5;
        switch (category) {
            case "tank_destroyer": case "main_battle_tank": case "legacy_tank": return 21;
            case "self_propelled_artillery": case "anti_air": return 30;
            case "light_tank": case "ifv": return 16;
            case "truck": case "military_transport": case "apc": return 19;
            default: return 12;
        }
    }

    private static Vector3d combatPosition(Entity vehicle, Vector3d position, double aimY, double standoff, Control control,
                                            VehicleEngagement.Result weapon, Vector3d anchor, double leashRadius) {
        double dx = position.x - vehicle.posX, dz = position.z - vehicle.posZ;
        double bearing = Math.atan2(dz, dx);
        double distance = Math.hypot(dx, dz);
        boolean turn = weapon == VehicleEngagement.Result.YAW;
        boolean close = weapon == VehicleEngagement.Result.RANGE;
        boolean widen = weapon == VehicleEngagement.Result.PITCH && distance < standoff + 3;
        boolean lookingForLane = weapon == VehicleEngagement.Result.LINE;
        double radius = lookingForLane ? 12 : turn ? 7 : close ? Math.min(13, Math.max(6, distance - standoff)) : 9;
        Vec3 target = Vec3.createVectorHelper(position.x, aimY, position.z);
        Vector3d fallback = null;
        int fallbackAttempt = 1;
        for (int offset = 0; offset < 6; offset++) {
            int step = (control.repositionAttempt + offset) % 6;
            double angle = bearing;
            if (widen) angle += Math.PI;
            if (!turn && !close || step > 0) {
                int side = (step & 1) == 0 ? 1 : -1;
                angle += side * (step / 2 + 1) * Math.PI / 6;
            }
            double x = vehicle.posX + Math.cos(angle) * radius, z = vehicle.posZ + Math.sin(angle) * radius;
            if (anchor != null && Math.hypot(x - anchor.x, z - anchor.z) > leashRadius || !inPatrolRegion(vehicle, x, z)) continue;
            boolean repeat = control.recentPositions.stream().anyMatch(old -> Math.hypot(old.x - x, old.z - z) < 4);
            if (repeat) continue;
            float yaw = (float)Math.toDegrees(Math.atan2(vehicle.posX - x, z - vehicle.posZ));
            double y = sampleGround(vehicle, x, vehicle.boundingBox.minY, z, yaw);
            if (!Double.isFinite(y)) continue;
            Vector3d candidate = new Vector3d(x, y, z);
            if (lookingForLane && !call(bridge.clearGroundShot, true, vehicle.worldObj,
                    Vec3.createVectorHelper(x, y + Math.max(1.4, vehicle.height * .8), z), target)) {
                if (fallback == null) {
                    fallback = candidate;
                    fallbackAttempt = offset + 1;
                }
                continue;
            }
            control.repositionAttempt += offset + 1;
            return candidate;
        }
        control.repositionAttempt += fallbackAttempt;
        return fallback;
    }

    private static Vector3d defensiveFiringPosition(Entity vehicle, Vector3d target, double aimY, Control control,
                                                     Vector3d anchor, double leash) {
        Vec3 end = Vec3.createVectorHelper(target.x, aimY, target.z);
        double bearing = Math.atan2(target.z - anchor.z, target.x - anchor.x);
        double muzzleHeight = Math.max(1.4, vehicle.height * .8);
        double outer = Math.max(1, leash - 2);
        double bestScore = Double.POSITIVE_INFINITY;
        Vector3d best = null;
        for (double distance : new double[]{outer, outer * .63, outer * .35}) {
            for (int step = 0; step < 12; step++) {
                double angle = bearing + step * Math.PI / 6;
                double x = anchor.x + Math.cos(angle) * distance;
                double z = anchor.z + Math.sin(angle) * distance;
                double move = Math.hypot(x - vehicle.posX, z - vehicle.posZ);
                if (move < 3 || move >= bestScore || !inPatrolRegion(vehicle, x, z)
                        || control.recentPositions.stream().anyMatch(old -> Math.hypot(old.x - x, old.z - z) < 4)) continue;
                float yaw = (float)Math.toDegrees(Math.atan2(vehicle.posX - x, z - vehicle.posZ));
                double y = sampleGround(vehicle, x, anchor.y, z, yaw);
                if (!Double.isFinite(y) || !call(bridge.clearGroundShot, true, vehicle.worldObj,
                        Vec3.createVectorHelper(x, y + muzzleHeight, z), end)) continue;
                best = new Vector3d(x, y, z);
                bestScore = move;
            }
        }
        return best;
    }

    static String movementStatus(Entity vehicle) {
        return call(bridge.movementStatus, "unavailable", vehicle);
    }

    static void drivePose(Entity vehicle, float yaw, int direction, double speed) {
        call(bridge.drivePose, null, vehicle, yaw, direction, speed);
    }

    static double[] mobility(Entity vehicle) {
        return call(bridge.mobility, new double[0], vehicle);
    }

    static double sampleGround(Entity vehicle, double x, double y, double z, float yaw) {
        return call(bridge.sampleGround, Double.NaN, vehicle, x, y, z, yaw);
    }

    static double sampleTerrain(Entity vehicle, double x, double y, double z, float yaw) {
        return call(bridge.sampleTerrain, Double.NaN, vehicle, x, y, z, yaw);
    }

    static double clearanceRadius(Entity vehicle) {
        return call(bridge.clearanceRadius, Math.max(vehicle.width, 1.0) * .75, vehicle);
    }

    static double brakingDeceleration(Entity vehicle) {
        return Math.max(.001, call(bridge.groundServiceBrake, .025, vehicle)) * .65;
    }

    static double pivotRadius(Entity vehicle) {
        return call(bridge.groundPivotRadius, 0.0, vehicle);
    }

    static AxisAlignedBB[] impactVolumes(Entity vehicle) {
        AxisAlignedBB[] nativeVolumes = call(bridge.groundImpactVolumes, null, vehicle);
        if (nativeVolumes != null && nativeVolumes.length > 0) return nativeVolumes;
        double radius = clearanceRadius(vehicle);
        return new AxisAlignedBB[]{AxisAlignedBB.getBoundingBox(vehicle.posX - radius, vehicle.boundingBox.minY,
                vehicle.posZ - radius, vehicle.posX + radius, vehicle.boundingBox.maxY, vehicle.posZ + radius)};
    }

    static EntityMilitaryUnit trafficDriver(Entity vehicle) {
        return assignedOperator(vehicle, vehicle.riddenByEntity);
    }

    private static boolean personnel(Entity entity) {
        return entity instanceof EntityPlayer || entity instanceof EntityLivingBase && MilitaryRelations.faction(entity) != null;
    }

    static boolean trafficObstacle(Entity vehicle, EntityMilitaryUnit driver, Entity other) {
        if (other.isDead || other.boundingBox == null) return false;
        if (isCombatVehicle(other)) return true;
        return personnel(other) && other.isEntityAlive() && other.ridingEntity == null
                && (driver == null || !MilitaryRelations.hostile(driver, other));
    }

    private static boolean incidentalCollision(Entity vehicle, Entity struck) {
        EntityMilitaryUnit driver = trafficDriver(vehicle);
        boolean incidental = driver != null && (personnel(struck) && !MilitaryRelations.hostile(driver, struck)
                || isCombatVehicle(struck) && !hostileVehicle(driver, struck));
        if (incidental) {
            Control control = controls.get(vehicle);
            if (control != null) control.route.incidentalImpact();
        }
        return incidental;
    }

    static boolean incidentalCollision(DamageSource source) {
        return "mcheli.incidentalGroundCollision".equals(source.getDamageType());
    }

    /** Supplies a nearby point beside a friendly vehicle's approach. The NPC navigator decides if it is safe to use. */
    public static Vec3 infantryYield(EntityLiving unit) {
        if (bridge == null || bridge.combatVehicleClass == null || unit.worldObj.isRemote || unit.ridingEntity != null) return null;
        Map<UUID, Entity> hulls = loadedHulls.get(unit.worldObj);
        if (hulls == null || hulls.isEmpty()) return null;
        Vec3 candidate = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (Object entry : unit.worldObj.getEntitiesWithinAABB(bridge.combatVehicleClass, unit.boundingBox.expand(13, 2, 13))) {
            Entity vehicle = (Entity)entry;
            Entity rider = vehicle.riddenByEntity;
            double speed = Math.hypot(vehicle.motionX, vehicle.motionZ);
            if (speed < .085 || rider == null || !rider.isEntityAlive() || vehicle.isDead) continue;
            if (!call(bridge.isGroundVehicle, false, vehicle)) continue;
            if (rider instanceof EntityMilitaryUnit && MilitaryRelations.hostile(rider, unit)
                    || rider instanceof EntityPlayer && MilitaryRelations.hostile(unit, rider)
                    || !(rider instanceof EntityMilitaryUnit || rider instanceof EntityPlayer)) continue;
            double proximity = unit.getDistanceSqToEntity(vehicle);
            if (proximity >= nearest) continue;
            double dx = vehicle.motionX / speed, dz = vehicle.motionZ / speed;
            double ahead = (unit.posX - vehicle.posX) * dx + (unit.posZ - vehicle.posZ) * dz;
            double lateral = (unit.posX - vehicle.posX) * -dz + (unit.posZ - vehicle.posZ) * dx;
            double edge = unit.width * .5 + .45;
            boolean inLane = false;
            for (AxisAlignedBB volume : impactVolumes(vehicle)) {
                double cx = (volume.minX + volume.maxX) * .5 - vehicle.posX;
                double cz = (volume.minZ + volume.maxZ) * .5 - vehicle.posZ;
                double halfX = (volume.maxX - volume.minX) * .5, halfZ = (volume.maxZ - volume.minZ) * .5;
                double along = cx * dx + cz * dz;
                double width = Math.abs(dz) * halfX + Math.abs(dx) * halfZ;
                double length = Math.abs(dx) * halfX + Math.abs(dz) * halfZ;
                double side = cx * -dz + cz * dx;
                if (ahead < along - length || ahead > along + length + Math.max(2, speed * 13)
                        || Math.abs(lateral - side) > width + unit.width * .5 + .3
                        || unit.boundingBox.maxY < volume.minY - .4 || unit.boundingBox.minY > volume.maxY + .4) continue;
                edge = Math.max(edge, width + Math.abs(side) + unit.width * .5 + .45);
                inLane = true;
            }
            if (!inLane) continue;
            double side = lateral < -.1 || Math.abs(lateral) <= .1 && (unit.getEntityId() & 1) == 0 ? -1 : 1;
            double step = side * edge - lateral;
            if (Math.abs(step) > 4.5) continue;
            nearest = proximity;
            candidate = Vec3.createVectorHelper(unit.posX - dz * step, unit.boundingBox.minY, unit.posZ + dx * step);
        }
        return candidate;
    }

    private static boolean replaceSeat(Entity vehicle, Entity[] occupants, boolean moving, Entity target, int modes) {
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
        if (crewCanEngage(vehicle, occupants, target, modes)) return false;
        for (int seat : vacancies) {
            if (seat == 0) continue;
            EntityMilitaryUnit loneDriver = assignedOperator(vehicle, occupants[0]);
            if (!moving && count == 1 && loneDriver != null) {
                Entity[] reassigned = occupants.clone();
                reassigned[0] = null;
                reassigned[seat] = loneDriver;
                if (crewCanEngage(vehicle, reassigned, target, modes)
                        && moveStation(vehicle, loneDriver, seat)) return true;
            }
        }
        return false;
    }

    private static boolean crewCanEngage(Entity vehicle, Entity[] operators, Entity target, int modes) {
        if (bridge.crewCanEngageHull != null) return call(bridge.crewCanEngageHull, false, vehicle, operators, target, modes);
        return target instanceof EntityLivingBase && call(bridge.canEngage, false, vehicle, operators, target, modes);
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
        syncOwnedHull(vehicle.worldObj, vehicle);
        return release ? "crew_released" : "crew_captured";
    }

    private static Vector3d transport(Entity vehicle, Control control, EntityMilitaryUnit member, Entity[] occupants,
                                      Vector3d goal, PlatoonOrder order, Entity target, long now) {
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
        boolean stationed = owner == null && (order == PlatoonOrder.Defend || order == PlatoonOrder.Hold
                || order == PlatoonOrder.Patrol && vehicle.getEntityData().hasKey(SITE_POST));
        if (passenger == null || !stationed) control.transportGoal = null;
        if (now >= control.nextTransport) {
            control.nextTransport = now + 20 + (vehicle.getEntityId() & 7);
            if (passenger != null) {
                if (stationed && control.transportGoal == null && passenger.getPlatoon() != null) {
                    control.transportGoal = passenger.getPlatoon().patrolWaypoint(vehicle.worldObj);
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
                    Vector3d waypoint = patrol.patrolWaypoint(vehicle.worldObj);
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
        Occupation post = id == null ? posts.atTerritory(vehicle.posX, vehicle.posZ) : posts.byId(id);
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
                FireSupportOrders.cancel(vehicle, null);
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

    private static <T> T call(Method method, T fallback, Object... args) {
        return invoke(null, method, fallback, args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T invoke(Object receiver, Method method, T fallback, Object... args) {
        if (method == null) return fallback;
        try {
            return (T)method.invoke(receiver, args);
        } catch (ReflectiveOperationException | LinkageError failure) {
            if (loggedFailures.add(method)) {
                FMLLog.severe("[GVC military] MCHeli Overdrive %s failed: %s", method.getName(),
                        failure.getCause() == null ? failure : failure.getCause());
            }
            return fallback;
        }
    }

    private static final class Settings {
        Map<String, Map<String, JsonElement>> factions;
        Map<String, Map<String, String>> camouflage;
        Map<String, Bay> sites;
    }

    private static final class Control {
        final MilitaryGroundNavigation route = new MilitaryGroundNavigation();
        final VehiclePerception perception = new VehiclePerception();
        final VehicleEngagement engagement = new VehicleEngagement();
        final BattlefieldWithdrawal withdrawal = new BattlefieldWithdrawal();
        final Vector3d stationAnchor = new Vector3d(Double.POSITIVE_INFINITY, 0, 0);
        long tick = Long.MIN_VALUE, nextSeatChange, nextTransport;
        long lastShot = -1, unstaffedSince = -1, nextReposition, repositionUntil;
        int targetId = -1, repositionAttempt, repositionLimit;
        final List<Vector3d> recentPositions = new ArrayList<>();
        PlatoonOrder lastOrder;
        boolean takingCover;
        String category = "", navigation = "-", weapons = "-", intent = "-";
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

    private static java.lang.reflect.Field publicField(Class<?> type, String name) {
        try {
            return type.getField(name);
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    private static final class Bridge {
        final Method category, item, place, crewType, isGroundVehicle, vacant, occupants, mount, vehicleOf, owner, setOwner,
                passengers, clearRiderPersistence, destroyed, registerOperatorPresentation;
        final Method capability, capabilityById, clearGroundShot, groundAmmunition, vehicleType, vehicleKind, nativeOwner;
        final Method registerController, vehicleCategory, movementStatus, drivePose, mobility, sampleGround, sampleTerrain, clearanceRadius,
                canEngage, operate, registerAttackListener, healthFraction, stockDeployment, stationCount,
                registerOperatorAim, registerOperatorAimError, registerOperatorSupply, projectileInfo, recognize, recognizeFromSeat, scan, track, stationCanEngage, stationRole,
                describeIndirect, operateIndirect, operateIndirectGroup, placeIndirect, awareness, combatHull, liveCombatHull,
                combatRider, legacyCombatTarget, recognizeHull, stationCanEngageHull, crewCanEngageHull, operateHull;
        final Method groundImpactVolumes, groundServiceBrake, groundPivotRadius, registerIncidentalCollision;
        final Class<? extends Entity> combatVehicleClass;
        final Class<?> nativeProjectile;
        final java.lang.reflect.Field projectileShooter, nuclearYield;

        Bridge() throws ReflectiveOperationException {
            Class<?> api = Class.forName("mcheli.compat.MCH_GroundVehicleApi");
            nativeProjectile = Class.forName("mcheli.weapon.MCH_EntityBaseBullet", false, api.getClassLoader());
            projectileInfo = optional(nativeProjectile, "getInfo");
            projectileShooter = publicField(nativeProjectile, "shootingEntity");
            nuclearYield = projectileInfo == null ? null : publicField(projectileInfo.getReturnType(), "nukeYield");
            category = api.getMethod("category", String.class);
            item = api.getMethod("item", String.class);
            place = api.getMethod("place", World.class, String.class, int.class, int.class, int.class, float.class, AxisAlignedBB.class);
            placeIndirect = optional(api, "placeIndirect", World.class, String.class, int.class, int.class, int.class,
                    float.class, AxisAlignedBB.class, java.util.function.Consumer.class);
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
            registerOperatorAimError = optional(api, "registerOperatorAimError", java.util.function.ToIntFunction.class);
            registerOperatorSupply = optional(api, "registerOperatorSupply",
                    java.util.function.Predicate.class, java.util.function.ToIntFunction.class);
            recognize = optional(api, "recognize", Entity.class, EntityLivingBase.class);
            recognizeFromSeat = optional(api, "recognizeFromSeat", Entity.class, EntityLivingBase.class, EntityLivingBase.class);
            scan = optional(api, "scan", Entity.class, EntityLivingBase.class);
            track = optional(api, "trackGroundContact", Entity.class, EntityLivingBase.class, double.class, double.class, double.class);
            registerController = optional(api, "registerCrewController", java.util.function.Consumer.class);
            registerAttackListener = optional(api, "registerGroundAttackListener", java.util.function.BiConsumer.class);
            healthFraction = optional(api, "groundHealthFraction", Entity.class);
            stockDeployment = optional(api, "stockGroundDeployment", Entity.class);
            stationCount = optional(api, "stationCount", String.class);
            capability = optional(api, "crewCapability", Entity.class);
            capabilityById = optional(api, "crewCapability", String.class);
            groundAmmunition = optional(api, "groundAmmunition", String.class);
            Method trace;
            try {
                trace = optional(Class.forName("mcheli.weapon.MCH_SightTrace"), "clearGroundShot", World.class, Vec3.class, Vec3.class);
            } catch (ClassNotFoundException missingSightApi) {
                trace = null;
            }
            clearGroundShot = trace;
            vehicleCategory = optional(api, "vehicleCategory", Entity.class);
            movementStatus = optional(api, "movementStatus", Entity.class);
            drivePose = optional(api, "driveGroundPose", Entity.class, float.class, int.class, double.class);
            mobility = optional(api, "groundMobility", Entity.class);
            sampleGround = optional(api, "sampleGround", Entity.class, double.class, double.class, double.class, float.class);
            sampleTerrain = optional(api, "sampleGroundTerrain", Entity.class, double.class, double.class, double.class, float.class);
            clearanceRadius = optional(api, "clearanceRadius", Entity.class);
            groundImpactVolumes = optional(api, "groundImpactVolumes", Entity.class);
            groundServiceBrake = optional(api, "groundServiceBrake", Entity.class);
            groundPivotRadius = optional(api, "groundPivotRadius", Entity.class);
            registerIncidentalCollision = optional(api, "registerIncidentalGroundCollision", java.util.function.BiPredicate.class);
            combatHull = optional(api, "combatTarget", Entity.class);
            legacyCombatTarget = optional(api, "combatTarget", EntityLivingBase.class);
            liveCombatHull = optional(api, "liveCombatVehicle", Entity.class);
            combatRider = optional(api, "combatRider", Entity.class);
            combatVehicleClass = combatHull == null ? null
                    : Class.forName("mcheli.aircraft.MCH_EntityBaseVehicle").asSubclass(Entity.class);
            vehicleType = combatVehicleClass == null ? null : optional(combatVehicleClass, "getTypeName");
            vehicleKind = combatVehicleClass == null ? null : optional(combatVehicleClass, "getKindName");
            nativeOwner = combatVehicleClass == null ? null : optional(combatVehicleClass, "getVehicleOwnerUUID");
            awareness = optional(api, "awarenessRange", Entity.class, double.class);
            recognizeHull = optional(api, "recognizeFromSeat", Entity.class, EntityLivingBase.class, Entity.class);
            stationCanEngageHull = optional(api, "stationCanEngage", Entity.class, EntityLivingBase.class, Entity.class, int.class);
            operateHull = optional(api, "operate", Entity.class, EntityLivingBase.class, Entity.class, int.class);
            crewCanEngageHull = optional(api, "canEngage", Entity.class, Entity[].class, Entity.class, int.class);
            canEngage = optional(api, "canEngage", Entity.class, Entity[].class, EntityLivingBase.class, int.class);
            stationCanEngage = optional(api, "stationCanEngage", Entity.class, EntityLivingBase.class, EntityLivingBase.class, int.class);
            stationRole = optional(api, "stationRole", Entity.class, int.class);
            operate = optional(api, "operate", Entity.class, EntityLivingBase.class, EntityLivingBase.class, int.class);
            describeIndirect = optional(api, "describeIndirect", Entity.class, Entity[].class);
            operateIndirect = optional(api, "operateIndirectAt", Entity.class, Entity[].class, double.class, double.class, double.class);
            operateIndirectGroup = optional(api, "operateIndirectGroup", Entity.class, EntityLivingBase.class, java.util.function.BiFunction.class);
            passengers = api.getMethod("vacantPassengerSeats", Entity.class);
            clearRiderPersistence = api.getMethod("clearRiderPersistence", Entity.class);
            destroyed = api.getMethod("isDestroyed", Entity.class);
            registerOperatorPresentation = api.getMethod("registerOperatorPresentation", java.util.function.Predicate.class);
        }
    }
}
