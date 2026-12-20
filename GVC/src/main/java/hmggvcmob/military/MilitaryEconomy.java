
package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import net.minecraftforge.common.DimensionManager;

public final class MilitaryEconomy extends WorldSavedData {
    public static final long MAX_BALANCE = 9_000_000_000_000_000L;
    static final String NAME = "GVC_MilitaryAccounts";
    private static final int HISTORY_LIMIT = 32;
    boolean revisedDiplomacy = true;
    final NBTTagCompound diplomaticOverrides = new NBTTagCompound();
    final TerritorialRestitution restitution = new TerritorialRestitution(this);
    final SettlementRevenue revenue = new SettlementRevenue(this);
    final AlliedTransfers transfers = new AlliedTransfers();
    private final Map<UUID, Account> accounts = new HashMap<>();
    private final Map<UUID, EntityMilitaryUnit> loaded = new HashMap<>();
    private final Map<UUID, UUID> pendingDismissals = new HashMap<>();
    private final Map<Integer, Map<Long, Set<Personnel>>> personnelByChunk = new HashMap<>();
    private final Map<UUID, OwnedHull> ownedHulls = new LinkedHashMap<>();
    private final Map<UUID, Set<OwnedHull>> hullsByOwner = new HashMap<>();
    private int restoredRecruits, duplicateRecruits, reconciledDismissals;
    private final PriorityQueue<Personnel> due = new PriorityQueue<>(Comparator
            .comparingLong((Personnel member) -> member.nextDue)
            .thenComparing(Comparator.comparingInt((Personnel member) -> member.rank).reversed())
            .thenComparing(member -> member.id));

    public MilitaryEconomy(String name) {
        super(name);
    }

    static MilitaryEconomy get() {
        MilitarySystem.requireServerThread();
        WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);
        MilitaryEconomy data = (MilitaryEconomy) overworld.mapStorage.loadData(MilitaryEconomy.class, NAME);
        if (data == null) {
            data = new MilitaryEconomy(NAME);
            overworld.mapStorage.setData(NAME, data);
            data.markDirty();
        }
        return data;
    }

    public static long balance(UUID player) {
        Account account = get().accounts.get(player);
        return account == null ? 0 : account.currency;
    }

    /** Applies an exact signed delta. Server-thread callers receive false when it would underflow or overflow. */
    public static boolean adjustBalance(UUID player, long delta) {
        if (player == null || delta < -MAX_BALANCE || delta > MAX_BALANCE) return false;
        MilitaryEconomy data = get();
        Account account = data.account(player);
        if (delta < -account.currency || delta > MAX_BALANCE - account.currency) return false;
        if (delta != 0) {
            account.currency += delta;
            data.changed(account);
        }
        return true;
    }

    static long now() {
        return MinecraftServer.getServer().worldServerForDimension(0).getTotalWorldTime();
    }

    Account account(UUID owner) {
        return accounts.computeIfAbsent(owner, Account::new);
    }

    Iterable<Account> accounts() { return accounts.values(); }

    Account findAccount(UUID owner) { return accounts.get(owner); }

    void changed(Account account) {
        account.revision++;
        markDirty();
    }

    void recruit(EntityMilitaryUnit unit, UnitPresets.Preset preset) {
        recruit(unit, preset, -1);
    }

    void recruit(EntityMilitaryUnit unit, UnitPresets.Preset preset, int capability) {
        Account account = account(unit.owner());
        Personnel member = new Personnel(unit.getUniqueID(), account.owner);
        member.preset = preset.id;
        member.name = preset.name;
        member.tier = preset.tier;
        member.rank = preset.rank;
        member.wage = preset.currencyUpkeep;
        member.crewCapability = capability;
        member.campaignAdmin = unit.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY);
        member.ration = preset.foodConsumption;
        if (unit.getHeldItem() != null) member.weapon = net.minecraft.item.Item.itemRegistry.getNameForObject(unit.getHeldItem().getItem());
        member.nextDue = now() + MilitaryConfig.upkeepInterval;
        account.roster.put(member.id, member);
        due.add(member);
        loaded.put(member.id, unit);
        updateAssignment(unit);
        CampaignCapability.invalidate(account.owner);
        changed(account);
    }

    boolean attach(EntityMilitaryUnit unit) {
        Account account = accounts.get(unit.owner());
        Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (member == null || !member.active()) return false;
        EntityMilitaryUnit existing = loaded.get(member.id);
        if (existing != null && existing != unit && !existing.isDead) return false;
        if (existing != unit) {
            loaded.put(member.id, unit);
            account.revision++;
            restoredRecruits++;
        }
        unit.setSupplyPenalty(penalized(member), member.missedFood > MilitaryConfig.graceIntervals && MilitaryConfig.penalizeHungry);
        MilitaryGroups.sync(unit, account, member);
        updateAssignment(unit);
        return true;
    }

    boolean reconcileRecruit(EntityMilitaryUnit unit) {
        UUID id = unit.getUniqueID();
        EntityMilitaryUnit existing = loaded(id);
        if (existing == unit) return true;
        if (existing != null) {
            duplicateRecruits++;
            return false;
        }
        UUID pendingOwner = pendingDismissals.get(id);
        if (unit.owner() != null && unit.owner().equals(pendingOwner)) {
            unit.releaseRecruit();
            loaded.put(id, unit);
            reconciledDismissals++;
            return true;
        }
        if (unit.owner() == null && unit.releasedOwner() != null) {
            // A loaded entity with the release marker in its saved NBT acknowledges the change.
            if (unit.readReleasedOwner() && pendingDismissals.remove(id, unit.releasedOwner())) markDirty();
            loaded.put(id, unit);
            return true;
        }
        return unit.owner() == null || attach(unit);
    }

    EntityMilitaryUnit loaded(UUID id) {
        EntityMilitaryUnit unit = loaded.get(id);
        return unit != null && unit.isEntityAlive() ? unit : null;
    }

    EntityMilitaryUnit deployed(Personnel member) {
        EntityMilitaryUnit unit = member.active() ? loaded(member.id) : null;
        return unit != null && member.owner.equals(unit.owner()) ? unit : null;
    }

    void unload(EntityMilitaryUnit unit) {
        if (loaded.remove(unit.getUniqueID(), unit)) {
            Account account = accounts.get(unit.owner());
            if (account != null) account.revision++;
        }
    }

    void unloadWorld(World world) {
        // Some whole-dimension unloads do not post a ChunkEvent.Unload for every chunk.
        Iterator<EntityMilitaryUnit> entities = loaded.values().iterator();
        while (entities.hasNext()) {
            EntityMilitaryUnit unit = entities.next();
            if (unit.worldObj != world) continue;
            updateAssignment(unit);
            entities.remove();
            Account account = accounts.get(unit.owner());
            if (account != null) account.revision++;
        }
    }

    void lost(EntityMilitaryUnit unit) {
        if (loaded.get(unit.getUniqueID()) != unit) return;
        loaded.remove(unit.getUniqueID());
        Account account = accounts.get(unit.owner());
        Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (member != null && member.active()) {
            recoverCargo(account, member, unit);
            retire(account, member, "casualty");
        }
    }

    void removed(EntityMilitaryUnit unit) {
        if (loaded(unit.getUniqueID()) != unit) return;
        Account account = accounts.get(unit.owner());
        Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (member != null && member.active()) {
            updateAssignment(unit);
            member.missing = true;
            changed(account);
        }
        unload(unit);
    }

    void visitChunk(World world, Chunk chunk) {
        Map<Long, Set<Personnel>> dimension = personnelByChunk.get(world.provider.dimensionId);
        Set<Personnel> expected = dimension == null ? null
                : dimension.get(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition));
        if (expected == null) return;
        // The Forge chunk load event follows all entity join events for this chunk.
        for (Personnel member : expected) {
            if (!member.missing && deployed(member) == null) {
                member.missing = true;
                changed(accounts.get(member.owner));
            }
        }
    }

    void openCargo(EntityMilitaryUnit unit, EntityPlayerMP player) {
        Account account = accounts.get(player.getUniqueID());
        Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (member == null || !member.active() || loaded(member.id) != unit || player.getDistanceSqToEntity(unit) > 36) return;
        int size = MilitaryConfig.cargoRows * 9;
        for (int slot = member.cargo.length - 1; slot >= size; slot--) {
            if (member.cargo[slot] != null) {
                size = (slot / 9 + 1) * 9;
                break;
            }
        }
        InventoryBasic inventory = new InventoryBasic("gvc.military.cargo", false, size) {
            @Override public ItemStack getStackInSlot(int slot) { return member.cargo[slot]; }

            @Override public ItemStack decrStackSize(int slot, int count) {
                ItemStack stack = getStackInSlot(slot);
                if (stack == null) return null;
                if (stack.stackSize <= count) {
                    setInventorySlotContents(slot, null);
                    return stack;
                }
                ItemStack removed = stack.splitStack(count);
                markDirty();
                return removed;
            }

            @Override public ItemStack getStackInSlotOnClosing(int slot) {
                ItemStack stack = getStackInSlot(slot);
                setInventorySlotContents(slot, null);
                return stack;
            }

            @Override public void setInventorySlotContents(int slot, ItemStack stack) {
                member.cargo[slot] = stack;
                markDirty();
            }

            @Override public void markDirty() { MilitaryEconomy.this.markDirty(); }

            @Override public boolean isUseableByPlayer(EntityPlayer viewer) {
                return viewer == player && member.active() && loaded(member.id) == unit
                        && viewer.worldObj == unit.worldObj && viewer.getDistanceSqToEntity(unit) <= 36;
            }
        };
        player.displayGUIChest(inventory);
    }

    private void recoverCargo(Account account, Personnel member, EntityMilitaryUnit unit) {
        for (int slot = 0; slot < member.cargo.length; slot++) {
            ItemStack stack = member.cargo[slot];
            if (stack == null) continue;
            member.cargo[slot] = null;
            if (unit != null && unit.worldObj.getGameRules().getGameRuleBooleanValue("doMobLoot")) {
                EntityItem drop = new EntityItem(unit.worldObj, unit.posX, unit.posY + .3, unit.posZ, stack);
                drop.delayBeforeCanPickup = 10;
                if (unit.worldObj.spawnEntityInWorld(drop)) continue;
            }
            account.cargoRecovery.add(stack);
        }
    }

    void deliverCargo(EntityPlayerMP player) {
        Account account = accounts.get(player.getUniqueID());
        if (account == null || account.cargoRecovery.isEmpty() || !player.isEntityAlive()) return;
        Iterator<ItemStack> items = account.cargoRecovery.iterator();
        while (items.hasNext()) {
            ItemStack stack = items.next();
            int count = stack.stackSize;
            player.inventory.addItemStackToInventory(stack);
            if (stack.stackSize == 0) items.remove();
            if (stack.stackSize != count) {
                markDirty();
                player.inventory.markDirty();
            }
        }
    }

    String manageCasualties(Account account, int action, UUID id) {
        if (action == 0) {
            Personnel member = account.roster.get(id);
            if (member == null || !"casualty".equals(member.state)) return "invalid";
            account.roster.remove(id);
        } else if (action == 1 || action == 2) {
            if (action == 2) account.autoClearCasualties = !account.autoClearCasualties;
            if (action == 1 || account.autoClearCasualties) {
                account.roster.values().removeIf(member -> "casualty".equals(member.state));
            }
        } else return "invalid";
        changed(account);
        return "";
    }

    String dismissOutOfArea(EntityPlayerMP player, int mode, String payload) {
        MilitarySystem.requireServerThread();
        Account account = findAccount(player.getUniqueID());
        if (account == null || mode < 0 || mode > 2) return "dismiss_unavailable";
        Set<UUID> selected = new LinkedHashSet<>();
        if (mode == 2 && payload.isEmpty()) selected.addAll(account.roster.keySet());
        else if (mode != 2) {
            String[] ids = payload.split(",", -1);
            if (mode == 0 && ids.length != 1) return "dismiss_unavailable";
            for (String value : ids) {
                UUID id = parseUuid(value);
                if (id == null) return "dismiss_unavailable";
                selected.add(id);
            }
        }
        selected.removeIf(id -> {
            Personnel member = account.roster.get(id);
            return member == null || !member.dismissible() || !isOutOfArea(player, deployed(member));
        });
        if (selected.isEmpty()) return "dismiss_unavailable";
        for (UUID id : selected) {
            Personnel member = account.roster.remove(id);
            EntityMilitaryUnit unit = deployed(member);
            due.remove(member);
            unindex(member);
            recoverCargo(account, member, null);
            MilitaryGroups.retired(account, member);
            if (member.active()) {
                pendingDismissals.put(id, account.owner);
                if (unit != null) unit.releaseRecruit();
                else {
                    WorldServer world = DimensionManager.getWorld(member.dimension);
                    if (world != null) {
                        PlatoonOBJ squad = PlatoonOBJ.find(world, member.squad);
                        if (squad != null) squad.removeUnloadedMember(id);
                    }
                }
            }
        }
        for (Personnel member : account.roster.values()) {
            if (selected.contains(member.leader)) member.leader = null;
        }
        CampaignCapability.invalidate(account.owner);
        changed(account);
        return "dismissed";
    }

    static boolean isOutOfArea(EntityPlayer player, EntityMilitaryUnit unit) {
        return unit == null || unit.worldObj != player.worldObj || player instanceof EntityPlayerMP
                && !((WorldServer)player.worldObj).getPlayerManager().isPlayerWatchingChunk(
                        (EntityPlayerMP)player, unit.chunkCoordX, unit.chunkCoordZ);
    }

    void updateAssignment(EntityMilitaryUnit unit) {
        Account account = accounts.get(unit.owner());
        Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (member == null || !member.active()) return;
        ItemStack equipment = unit.getEquipmentInSlot(0);
        String weapon = equipment == null ? "" : net.minecraft.item.Item.itemRegistry.getNameForObject(equipment.getItem());
        int skill = unit.troopSkill().ordinal() + 1;
        int armor = unit.getTotalArmorValue();
        if (skill != member.skill || armor != member.armor || !member.weapon.equals(weapon)) {
            member.skill = skill;
            member.weapon = weapon;
            member.armor = armor;
            CampaignCapability.invalidate(account.owner);
            changed(account);
        }
        if (member.crewCapability < 0 && !unit.isGroundPassenger() && unit.groundVehicle() != null) {
            net.minecraft.entity.Entity vehicle = MilitaryVehicles.combatBody(unit);
            if (MilitaryVehicles.isCombatVehicle(vehicle)) {
                member.crewCapability = MilitaryVehicles.capability(vehicle);
                changed(account);
            }
        }
        PlatoonOBJ squad = unit.getPlatoon();
        String status = squad == null ? "unassigned" : squad.getOrder().name();
        UUID group = squad == null ? null : squad.id();
        UUID leader = squad == null ? null : squad.leaderId();
        if (recordLocation(member, unit)) markDirty();
        UUID vehicle = unit.groundVehicle();
        int seat = unit.groundSeat();
        boolean passenger = unit.isGroundPassenger();
        if (!member.missing && status.equals(member.assignment) && java.util.Objects.equals(group, member.squad)
                && java.util.Objects.equals(leader, member.leader) && java.util.Objects.equals(vehicle, member.vehicle)
                && member.seat == seat && member.passenger == passenger) return;
        member.missing = false;
        member.assignment = status;
        member.squad = group;
        member.leader = leader;
        member.vehicle = vehicle;
        member.seat = seat;
        member.passenger = passenger;
        CampaignCapability.invalidate(account.owner);
        changed(account);
    }

    private boolean recordLocation(Personnel member, Entity unit) {
        int dimension = unit.worldObj.provider.dimensionId;
        int x = MathHelper.floor_double(unit.posX), y = MathHelper.floor_double(unit.posY), z = MathHelper.floor_double(unit.posZ);
        if (member.located && member.dimension == dimension && member.x == x && member.y == y && member.z == z) return false;
        boolean movedChunk = !member.located || member.dimension != dimension || (member.x >> 4) != (x >> 4) || (member.z >> 4) != (z >> 4);
        if (movedChunk) unindex(member);
        member.located = true;
        member.dimension = dimension;
        member.x = x;
        member.y = y;
        member.z = z;
        if (movedChunk) index(member);
        return true;
    }

    private void index(Personnel member) {
        if (!member.located || !member.active()) return;
        personnelByChunk.computeIfAbsent(member.dimension, ignored -> new HashMap<>())
                .computeIfAbsent(member.chunk(), ignored -> new LinkedHashSet<>()).add(member);
    }

    private void unindex(Personnel member) {
        Map<Long, Set<Personnel>> dimension = personnelByChunk.get(member.dimension);
        if (!member.located || dimension == null) return;
        long key = member.chunk();
        Set<Personnel> occupants = dimension.get(key);
        if (occupants != null && occupants.remove(member) && occupants.isEmpty()) dimension.remove(key);
        if (dimension.isEmpty()) personnelByChunk.remove(member.dimension);
    }

    void updateOwnedHull(World world, Entity hull, UUID owner, UUID squad, boolean destroyed, String name,
                         String category, int crewRequired, boolean mobileReady, boolean driverRequired) {
        UUID id = hull.getUniqueID();
        if (owner == null) {
            OwnedHull removed = ownedHulls.remove(id);
            if (removed != null) {
                unindexHull(removed);
                CampaignCapability.invalidate(removed.owner);
                markDirty();
            }
            return;
        }
        OwnedHull asset = ownedHulls.computeIfAbsent(id, OwnedHull::new);
        int dimension = world.provider.dimensionId;
        int x = MathHelper.floor_double(hull.posX), y = MathHelper.floor_double(hull.posY), z = MathHelper.floor_double(hull.posZ);
        boolean ownerChanged = !owner.equals(asset.owner);
        boolean campaignAdmin = hull.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY);
        boolean capabilityChanged = ownerChanged || asset.destroyed != destroyed || !category.equals(asset.category)
                || asset.campaignAdmin != campaignAdmin
                || asset.crewRequired != crewRequired || asset.mobileReady != mobileReady || asset.driverRequired != driverRequired;
        if (!capabilityChanged && java.util.Objects.equals(squad, asset.squad)
                && asset.name.equals(name)
                && asset.dimension == dimension && asset.x == x && asset.y == y && asset.z == z) return;
        if (ownerChanged && asset.owner != null) {
            unindexHull(asset);
            CampaignCapability.invalidate(asset.owner);
        }
        asset.owner = owner;
        if (ownerChanged) indexHull(asset);
        asset.squad = squad;
        asset.dimension = dimension;
        asset.x = x;
        asset.y = y;
        asset.z = z;
        asset.destroyed = destroyed;
        asset.name = name;
        asset.category = category;
        asset.crewRequired = crewRequired;
        asset.mobileReady = mobileReady;
        asset.driverRequired = driverRequired;
        asset.campaignAdmin = campaignAdmin;
        if (capabilityChanged) CampaignCapability.invalidate(owner);
        markDirty();
    }

    private void indexHull(OwnedHull asset) {
        hullsByOwner.computeIfAbsent(asset.owner, ignored -> new LinkedHashSet<>()).add(asset);
    }

    private void unindexHull(OwnedHull asset) {
        Set<OwnedHull> entries = hullsByOwner.get(asset.owner);
        if (entries != null && entries.remove(asset) && entries.isEmpty()) hullsByOwner.remove(asset.owner);
    }

    List<OwnedHull> ownedHulls(UUID owner) {
        Set<OwnedHull> entries = hullsByOwner.get(owner);
        return entries == null ? new ArrayList<>() : new ArrayList<>(entries);
    }

    String persistenceSummary(UUID owner) {
        int active = 0, unloaded = 0, missing = 0, dead = 0, invalid = 0, pending = 0;
        Account account = accounts.get(owner);
        if (account != null) for (Personnel member : account.roster.values()) {
            if (deployed(member) != null) active++;
            else if (member.missing) missing++;
            else if (member.active()) unloaded++;
            else if ("casualty".equals(member.state)) dead++;
            else if ("invalid".equals(member.state)) invalid++;
        }
        for (UUID pendingOwner : pendingDismissals.values()) if (owner.equals(pendingOwner)) pending++;
        return "active=" + active + " unloaded=" + unloaded + " missing=" + missing + " dead=" + dead + " invalid=" + invalid
                + " pendingDismissals=" + pending + " ownedHulls=" + ownedHulls(owner).size()
                + " | Since startup: restored=" + restoredRecruits + " duplicateRecruitsRejected=" + duplicateRecruits
                + " appliedDismissals=" + reconciledDismissals;
    }

    void processUpkeep(long now) {
        if (due.isEmpty() || due.peek().nextDue > now) return;
        Map<UUID, EntityPlayerMP> online = new HashMap<>();
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP) entry;
            online.put(player.getUniqueID(), player);
        }
        while (!due.isEmpty() && due.peek().nextDue <= now) {
            Personnel member = due.remove();
            if (!member.active()) continue;
            Account account = accounts.get(member.owner);
            EntityMilitaryUnit entity = loaded(member.id);
            EntityPlayerMP player = online.get(member.owner);
            member.nextDue = now + MilitaryConfig.upkeepInterval;
            markDirty();
            if (!member.missing && (player != null || MilitaryConfig.upkeepOffline)
                    && (entity != null || MilitaryConfig.upkeepUnloaded)) {
                long wage = member.wage();
                long ration = member.ration();
                boolean paid = account.currency >= wage;
                boolean fed = account.food >= ration;
                if (paid) account.currency -= wage;
                if (fed) account.food -= ration;
                member.missedWage = paid ? 0 : Math.min(member.missedWage + 1, 1000);
                member.missedFood = fed ? 0 : Math.min(member.missedFood + 1, 1000);
                int missed = Math.max(member.missedWage, member.missedFood);
                if (player != null && (missed == 1 || missed == MilitaryConfig.graceIntervals + 1)) {
                    player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.upkeep.warning",
                            member.name, paid ? "" : new ChatComponentTranslation("gvc.military.upkeep.pay"),
                            fed ? "" : new ChatComponentTranslation("gvc.military.upkeep.food")));
                }
                if (MilitaryConfig.desertion && missed >= MilitaryConfig.graceIntervals + MilitaryConfig.desertionIntervals) {
                    recoverCargo(account, member, entity);
                    retire(account, member, "deserted");
                    loaded.remove(member.id);
                    if (entity != null) entity.setDead();
                    if (player != null) player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.upkeep.deserted", member.name));
                    continue;
                }
                if (entity != null) entity.setSupplyPenalty(penalized(member),
                        member.missedFood > MilitaryConfig.graceIntervals && MilitaryConfig.penalizeHungry);
                changed(account);
            }
            due.add(member);
        }
    }

    private static boolean penalized(Personnel member) {
        return member.missedWage > MilitaryConfig.graceIntervals && MilitaryConfig.penalizeUnpaid
                || member.missedFood > MilitaryConfig.graceIntervals && MilitaryConfig.penalizeHungry;
    }

    private void retire(Account account, Personnel member, String state) {
        CampaignCapability.invalidate(account.owner);
        unindex(member);
        member.state = state;
        member.missing = false;
        MilitaryGroups.retired(account, member);
        due.remove(member);
        if (account.autoClearCasualties && "casualty".equals(state)) account.roster.remove(member.id);
        int remaining = 0;
        for (Personnel entry : account.roster.values()) if (!entry.active()) remaining++;
        Iterator<Personnel> entries = account.roster.values().iterator();
        while (remaining > HISTORY_LIMIT && entries.hasNext()) {
            if (!entries.next().active()) {
                entries.remove();
                remaining--;
            }
        }
        changed(account);
    }

    @Override
    public void readFromNBT(NBTTagCompound root) {
        accounts.clear();
        FactionOffice.read(this, root);
        due.clear();
        loaded.clear();
        personnelByChunk.clear();
        pendingDismissals.clear();
        ownedHulls.clear();
        hullsByOwner.clear();
        NBTTagList hulls = root.getTagList("OwnedGroundHulls", 10);
        for (int index = 0; index < hulls.tagCount(); index++) {
            OwnedHull asset = OwnedHull.read(hulls.getCompoundTagAt(index));
            if (asset != null && ownedHulls.putIfAbsent(asset.id, asset) == null) indexHull(asset);
        }
        NBTTagList dismissals = root.getTagList("PendingDismissals", 10);
        for (int index = 0; index < dismissals.tagCount(); index++) {
            NBTTagCompound tag = dismissals.getCompoundTagAt(index);
            UUID id = parseUuid(tag.getString("Id"));
            UUID owner = parseUuid(tag.getString("Owner"));
            if (id != null && owner != null) pendingDismissals.put(id, owner);
        }
        Set<UUID> recruits = new LinkedHashSet<>();
        NBTTagList list = root.getTagList("Accounts", 10);
        for (int index = 0; index < list.tagCount(); index++) {
            NBTTagCompound tag = list.getCompoundTagAt(index);
            UUID owner = parseUuid(tag.getString("Owner"));
            if (owner == null) continue;
            Account account = account(owner);
            account.currency = bound(tag.getLong("Currency"));
            account.food = bound(tag.getLong("Food"));
            account.autoClearCasualties = tag.getBoolean("AutoClearCasualties");
            NBTTagList recovery = tag.getTagList("CargoRecovery", 10);
            for (int i = 0; i < recovery.tagCount(); i++) {
                ItemStack stack = ItemStack.loadItemStackFromNBT(recovery.getCompoundTagAt(i));
                if (stack != null) account.cargoRecovery.add(stack);
            }
            NBTTagCompound relations = tag.getCompoundTag("Relations");
            for (Object id : relations.func_150296_c()) {
                String faction = (String) id;
                if (MilitaryRelations.validId(faction)) account.relations.put(faction, MilitaryRelations.clamp(relations.getInteger(faction)));
            }
            AlignmentTitles.read(account, tag);
            CampaignProgress.read(account, tag);
            account.trainingIntro = tag.getInteger("TrainingIntro");
            NBTTagList facts = tag.getTagList("TrainingFacts", 8);
            for (int j = 0; j < facts.tagCount(); j++) account.trainingFacts.add(facts.getStringTagAt(j));
            account.allegiance = tag.getString("Allegiance");
            account.knownName = tag.getString("KnownName");
            account.pledgeRequest = tag.getString("PledgeRequest");
            account.pledgeConsent = tag.getBoolean("PledgeConsent");
            account.pledgeSovereign = tag.getString("PledgeSovereign");
            account.factionNotice = tag.getString("FactionNotice");
            MilitaryReputation.readAllianceNotices(account, tag);
            account.charterName = tag.getString("CharterName");
            account.charterColor = tag.hasKey("CharterColor") ? tag.getInteger("CharterColor") : MilitaryRelations.color(MilitaryRelations.INDEPENDENT);
            account.charterAccent = tag.hasKey("CharterAccent") ? tag.getInteger("CharterAccent") : 0xE6D09B;
            TerritoryAtlas.readDiscovery(account, tag);
            account.allegianceAfter = tag.getLong("AllegianceAfter");
            SettlementTravel.read(account, tag);
            account.combatUntil = tag.getLong("CombatUntil");
            account.reputationWindow = tag.getLong("ReputationWindow");
            account.creditedKills = tag.getInteger("CreditedKills");
            MilitaryQuests.load(account, tag);
            MilitaryGroups.Group.readAll(account, tag.getTagList("Groups", 10));
            NBTTagList roster = tag.getTagList("Roster", 10);
            for (int i = 0; i < roster.tagCount(); i++) {
                Personnel member = Personnel.read(owner, roster.getCompoundTagAt(i));
                if (member == null || account.roster.containsKey(member.id)) continue;
                NBTTagList cargo = roster.getCompoundTagAt(i).getTagList("Cargo", 10);
                for (int slot = 0; slot < cargo.tagCount(); slot++) {
                    NBTTagCompound item = cargo.getCompoundTagAt(slot);
                    int cargoSlot = item.getByte("Slot");
                    if (cargoSlot >= 0 && cargoSlot < member.cargo.length) member.cargo[cargoSlot] = ItemStack.loadItemStackFromNBT(item);
                }
                if (member.active() && !recruits.add(member.id)) member.state = "invalid";
                account.roster.put(member.id, member);
                if (member.active()) {
                    due.add(member);
                    index(member);
                }
            }
        }
        restitution.read(root);
        revenue.read(root.getCompoundTag("SettlementRevenue"));
        transfers.read(root.getCompoundTag("AlliedTransfers"));
    }

    @Override
    public void writeToNBT(NBTTagCompound root) {
        FactionOffice.write(this, root);
        restitution.write(root);
        root.setTag("SettlementRevenue", revenue.write());
        root.setTag("AlliedTransfers", transfers.write());
        NBTTagList dismissals = new NBTTagList();
        pendingDismissals.forEach((id, owner) -> {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", id.toString());
            tag.setString("Owner", owner.toString());
            dismissals.appendTag(tag);
        });
        root.setTag("PendingDismissals", dismissals);
        NBTTagList hulls = new NBTTagList();
        for (OwnedHull asset : ownedHulls.values()) hulls.appendTag(asset.write());
        root.setTag("OwnedGroundHulls", hulls);
        NBTTagList list = new NBTTagList();
        for (Account account : accounts.values()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Owner", account.owner.toString());
            tag.setLong("Currency", account.currency);
            tag.setLong("Food", account.food);
            tag.setBoolean("AutoClearCasualties", account.autoClearCasualties);
            NBTTagList recovery = new NBTTagList();
            for (ItemStack item : account.cargoRecovery) recovery.appendTag(item.writeToNBT(new NBTTagCompound()));
            tag.setTag("CargoRecovery", recovery);
            NBTTagCompound relations = new NBTTagCompound();
            for (Map.Entry<String, Integer> value : account.relations.entrySet()) {
                relations.setInteger(value.getKey(), value.getValue());
            }
            tag.setTag("Relations", relations);
            AlignmentTitles.write(account, tag);
            CampaignProgress.write(account, tag);
            tag.setInteger("TrainingIntro", account.trainingIntro);
            NBTTagList facts = new NBTTagList();
            for (String fact : account.trainingFacts) facts.appendTag(new net.minecraft.nbt.NBTTagString(fact));
            tag.setTag("TrainingFacts", facts);
            tag.setString("Allegiance", account.allegiance);
            tag.setString("KnownName", account.knownName);
            tag.setString("PledgeRequest", account.pledgeRequest);
            if (account.pledgeConsent) {
                tag.setBoolean("PledgeConsent", true);
                tag.setString("PledgeSovereign", account.pledgeSovereign);
            }
            tag.setString("FactionNotice", account.factionNotice);
            MilitaryReputation.writeAllianceNotices(account, tag);
            tag.setString("CharterName", account.charterName);
            tag.setInteger("CharterColor", account.charterColor);
            tag.setInteger("CharterAccent", account.charterAccent);
            TerritoryAtlas.writeDiscovery(account, tag);
            tag.setLong("AllegianceAfter", account.allegianceAfter);
            SettlementTravel.write(account, tag);
            tag.setLong("CombatUntil", account.combatUntil);
            tag.setLong("ReputationWindow", account.reputationWindow);
            tag.setInteger("CreditedKills", account.creditedKills);
            MilitaryQuests.save(account, tag);
            NBTTagList groups = new NBTTagList();
            for (MilitaryGroups.Group group : account.groups.values()) groups.appendTag(group.write());
            tag.setTag("Groups", groups);
            NBTTagList roster = new NBTTagList();
            for (Personnel member : account.roster.values()) {
                NBTTagCompound person = member.write();
                NBTTagList cargo = new NBTTagList();
                for (int slot = 0; slot < member.cargo.length; slot++) {
                    if (member.cargo[slot] == null) continue;
                    NBTTagCompound item = member.cargo[slot].writeToNBT(new NBTTagCompound());
                    item.setByte("Slot", (byte)slot);
                    cargo.appendTag(item);
                }
                person.setTag("Cargo", cargo);
                roster.appendTag(person);
            }
            tag.setTag("Roster", roster);
            list.appendTag(tag);
        }
        root.setTag("Accounts", list);
    }

    private static long bound(long value) {
        return Math.max(0, Math.min(MAX_BALANCE, value));
    }

    public static UUID parseUuid(String value) {
        try {
            return value.isEmpty() ? null : UUID.fromString(value);
        } catch (IllegalArgumentException badId) {
            return null;
        }
    }

    static final class Account {
        final UUID owner;
        boolean autoClearCasualties;
        final List<ItemStack> cargoRecovery = new ArrayList<>();
        long currency, food, revision;
        long allegianceAfter, legacyTravelAfter, lastTravel = -1, combatUntil, nextTravelAttempt, reputationWindow, lastOrder = -1000, lastMenu = -1000;
        final Map<UUID, Integer> travelVisits = new HashMap<>();
        int creditedKills;
        boolean pledgeConsent;
        String pledgeSovereign = "";
        String allegiance = "", knownName = "", pledgeRequest = "", factionNotice = "";
        String charterName = "";
        int charterColor = MilitaryRelations.color(MilitaryRelations.INDEPENDENT), charterAccent = 0xE6D09B;
        final Map<Integer, java.util.Set<Long>> atlas = new HashMap<>();
        Integer chartX, chartZ;
        int chartDimension;
        long nextJourneyMapRefresh, nextTravelSurvey;
        long nextAtlasRefresh, nextFactionRequest, nextFactionOverview;
        NBTTagCompound lastAtlas;
        AtlasTerrain atlasTerrain;
        long atlasTerrainRevision;
        int atlasSurfaceDimension, atlasSurfaceX, atlasSurfaceZ, atlasDiscoveryCount;
        int[] atlasSurface;
        final Map<String, Integer> notices = new LinkedHashMap<>();
        final java.util.Set<String> allianceNotices = new java.util.LinkedHashSet<>();
        final Map<String, Map<String, Integer>> noticeDetails = new LinkedHashMap<>();
        long nextNotice;
        final Map<UUID, Personnel> roster = new LinkedHashMap<>();
        final Map<String, Integer> relations = new HashMap<>();
        final Map<String, AlignmentTitles.EarnedFaction> earnedTitles = new LinkedHashMap<>();
        int trainingIntro;
        UUID trainingScene;
        final java.util.Set<String> trainingFacts = new java.util.LinkedHashSet<>();
        final CampaignAchievements.Ledger campaign = new CampaignAchievements.Ledger();
        int highestRecruitmentTier;
        boolean campaignLegacy;
        String equippedTitle = "";
        final Map<UUID, MilitaryGroups.Group> groups = new LinkedHashMap<>();
        NBTTagList legacyContracts = new NBTTagList();
        final java.util.Set<UUID> questPayments = new java.util.LinkedHashSet<>();
        final Map<String, Long> questCooldowns = new LinkedHashMap<>();
        final Map<UUID, Long> giverOfferCooldowns = new LinkedHashMap<>();
        final Map<UUID, String> discovered = new LinkedHashMap<>();
        final Map<String, Integer> finishedQuests = new LinkedHashMap<>(), defeated = new LinkedHashMap<>(),
                captured = new LinkedHashMap<>(), neutralized = new LinkedHashMap<>();
        UUID lastVisited;

        Account(UUID owner) {
            this.owner = owner;
        }

        int activeCount() {
            int count = 0;
            for (Personnel member : roster.values()) if (member.active()) count++;
            return count;
        }
    }

    static final class OwnedHull {
        final UUID id;
        UUID owner, squad;
        String name = "", category = "";
        int dimension, x, y, z, crewRequired = 1;
        boolean destroyed, mobileReady, driverRequired, campaignAdmin;

        OwnedHull(UUID id) { this.id = id; }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", id.toString());
            tag.setString("Owner", owner.toString());
            if (squad != null) tag.setString("Squad", squad.toString());
            tag.setInteger("Dimension", dimension);
            tag.setIntArray("LastLocation", new int[]{x, y, z});
            tag.setBoolean("Destroyed", destroyed);
            if (!name.isEmpty()) tag.setString("Name", name);
            if (campaignAdmin) tag.setBoolean("CampaignAdmin", true);
            if (!category.isEmpty()) {
                tag.setString("CampaignCategory", category);
                tag.setInteger("CampaignCrewRequired", crewRequired);
                tag.setBoolean("CampaignMobileReady", mobileReady);
                tag.setBoolean("CampaignDriverRequired", driverRequired);
            }
            return tag;
        }

        static OwnedHull read(NBTTagCompound tag) {
            UUID id = parseUuid(tag.getString("Id"));
            UUID owner = parseUuid(tag.getString("Owner"));
            int[] position = tag.getIntArray("LastLocation");
            if (id == null || owner == null || position.length != 3) return null;
            OwnedHull asset = new OwnedHull(id);
            asset.owner = owner;
            asset.squad = parseUuid(tag.getString("Squad"));
            asset.dimension = tag.getInteger("Dimension");
            asset.x = position[0];
            asset.y = position[1];
            asset.z = position[2];
            asset.destroyed = tag.getBoolean("Destroyed");
            asset.name = tag.getString("Name");
            asset.category = tag.getString("CampaignCategory");
            asset.crewRequired = Math.max(1, tag.getInteger("CampaignCrewRequired"));
            asset.mobileReady = tag.getBoolean("CampaignMobileReady");
            asset.driverRequired = tag.getBoolean("CampaignDriverRequired");
            asset.campaignAdmin = tag.getBoolean("CampaignAdmin");
            return asset;
        }
    }

    static final class Personnel {
        final UUID id, owner;
        final ItemStack[] cargo = new ItemStack[54];
        String preset, name, weapon = "", state = "active", assignment = "unassigned";
        UUID squad, leader, group, vehicle;
        long nextDue;
        int tier, rank, skill, wage, ration, missedWage, missedFood, dimension, crewCapability = -1, armor = -1;
        int x, y, z, seat = -1;
        boolean located, missing, passenger, campaignAdmin;

        Personnel(UUID id, UUID owner) {
            this.id = id;
            this.owner = owner;
        }

        boolean active() {
            return state.equals("active");
        }

        boolean dismissible() { return active() || "invalid".equals(state); }

        long chunk() { return ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4); }

        long wage() {
            int supplement = crewCapability < 0 ? 0 : MilitaryVehicles.crewWageSupplement(crewCapability);
            return Math.max(0L, Math.round((wage + (long)supplement) * MilitaryConfig.wageMultiplier));
        }

        long ration() {
            return Math.max(0L, Math.round(ration * (double) MilitaryConfig.rationMultiplier));
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", id.toString());
            tag.setString("Preset", preset);
            tag.setString("Name", name);
            tag.setString("WeaponId", weapon);
            tag.setString("State", state);
            tag.setString("Assignment", assignment);
            if (squad != null) tag.setString("Squad", squad.toString());
            if (leader != null) tag.setString("Leader", leader.toString());
            if (group != null) tag.setString("Group", group.toString());
            tag.setLong("Due", nextDue);
            tag.setInteger("Tier", tier);
            tag.setInteger("Rank", rank);
            if (skill > 0) tag.setInteger("Skill", skill);
            if (armor >= 0) tag.setInteger("CampaignArmor", armor);
            tag.setInteger("Wage", wage);
            if (crewCapability >= 0) tag.setInteger("CrewCapability", crewCapability);
            tag.setInteger("Ration", ration);
            tag.setInteger("MissedWage", missedWage);
            tag.setInteger("MissedFood", missedFood);
            tag.setInteger("Dimension", dimension);
            if (located) tag.setIntArray("LastLocation", new int[]{x, y, z});
            if (missing) tag.setBoolean("Missing", true);
            if (campaignAdmin) tag.setBoolean("CampaignAdmin", true);
            if (vehicle != null) {
                tag.setString("Vehicle", vehicle.toString());
                tag.setInteger("Seat", seat);
                tag.setBoolean("Passenger", passenger);
            }
            return tag;
        }

        static Personnel read(UUID owner, NBTTagCompound tag) {
            UUID id = parseUuid(tag.getString("Id"));
            if (id == null) return null;
            Personnel member = new Personnel(id, owner);
            member.preset = tag.getString("Preset");
            member.name = tag.getString("Name");
            member.weapon = tag.getString("WeaponId");
            member.state = tag.getString("State");
            if (!member.active() && !"casualty".equals(member.state) && !"deserted".equals(member.state)) member.state = "invalid";
            member.assignment = tag.getString("Assignment");
            member.squad = parseUuid(tag.getString("Squad"));
            member.leader = parseUuid(tag.getString("Leader"));
            member.group = parseUuid(tag.getString("Group"));
            member.nextDue = tag.getLong("Due");
            member.tier = tag.getInteger("Tier");
            member.rank = tag.getInteger("Rank");
            member.skill = tag.getInteger("Skill");
            if (tag.hasKey("CampaignArmor")) member.armor = tag.getInteger("CampaignArmor");
            member.wage = tag.getInteger("Wage");
            if (tag.hasKey("CrewCapability")) member.crewCapability = tag.getInteger("CrewCapability");
            member.ration = tag.getInteger("Ration");
            member.missedWage = tag.getInteger("MissedWage");
            member.missedFood = tag.getInteger("MissedFood");
            member.dimension = tag.getInteger("Dimension");
            int[] position = tag.getIntArray("LastLocation");
            if (position.length == 3) {
                member.located = true;
                member.x = position[0];
                member.y = position[1];
                member.z = position[2];
            }
            member.missing = member.active() && tag.getBoolean("Missing");
            member.campaignAdmin = tag.getBoolean("CampaignAdmin");
            member.vehicle = parseUuid(tag.getString("Vehicle"));
            if (member.vehicle != null) {
                member.seat = tag.getInteger("Seat");
                member.passenger = tag.getBoolean("Passenger");
            }
            return member;
        }
    }
}
