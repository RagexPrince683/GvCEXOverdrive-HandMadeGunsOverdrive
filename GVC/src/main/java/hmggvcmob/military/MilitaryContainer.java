
package hmggvcmob.military;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class MilitaryContainer extends Container {
    public static final int MAX_TRADE_LINES = MilitaryCommerce.MAX_BATCH_LINES;
    public static final int VISIBLE_ROWS = 6;
    public static final int MAX_ROSTER_ROWS = 24;
    public static final int TREASURY = 2, SUPPLIES = 3, FACTIONS = 4;
    public static final int VEHICLES = 6;
    public static final int JOURNAL = 5, RECRUIT = 10, BUY = 11, ALLEGIANCE = 13;
    private final EntityPlayer owner;
    private final int traderId;
    final InventoryBasic deposit = new InventoryBasic("Military deposits", false, 2);
    private int offset, filter, view, sentRoster = -1, lastTransaction, acknowledgement;
    private boolean grouping;
    private long sentRevision = -1, sentCarried = -1;
    private String sentFaction = "", sentFactionLabel = "";
    private String groupFilter = MilitaryGroups.ALL;
    private NBTTagCompound settlement = new NBTTagCompound();
    private long settlementCheck = -1;
    private NBTTagCompound vehiclePage = new NBTTagCompound();
    private long vehicleCheck = -1;
    private boolean sentCooldown;
    private ItemStack lastCurrency, lastFood;
    private String result = "";
    private int tradeRevision, rosterRows = VISIBLE_ROWS;
    private long tradeCheck = -1;
    private int tradeState;
    private MilitaryCommerce.Quote tradeQuote;

    public MilitaryContainer(EntityPlayer owner, int traderId) {
        this.owner = owner;
        this.traderId = traderId;
        if (isRecruitment()) {
            view = RECRUIT;
            if (!owner.worldObj.isRemote) {
                Entity provider = owner.worldObj.getEntityByID(traderId);
                if (provider instanceof EntityMilitaryTrader) {
                    Occupation.TraderLocation station = ((EntityMilitaryTrader)provider).location();
                    if (station != null && (MilitaryCommerce.enabled(station.role, false)
                            || MilitaryCommerce.enabled(station.role, true))) view = BUY;
                }
            }
            // Vanilla carries the real inventory and its NBT over the open window. The
            // merchant screen stages sales by slot, and slotClick blocks inventory moves.
            for (int slot = 0; slot < owner.inventory.mainInventory.length; slot++) {
                addSlotToContainer(new Slot(owner.inventory, slot, -1024, 0));
            }
            return;
        }
        addSlotToContainer(new Slot(deposit, 0, 17, 84) {
            @Override public boolean isItemValid(ItemStack stack) { return MilitarySupplies.coinIndex(stack) >= 0; }
        });
        addSlotToContainer(new Slot(deposit, 1, 17, 84) {
            @Override public boolean isItemValid(ItemStack stack) {
                return owner.worldObj.isRemote || MilitarySupplies.foodValue(stack) > 0;
            }
        });
        for (int row = 0; row < 3; row++) for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(owner.inventory, x + row * 9 + 9, 61 + x * 18, 145 + row * 18));
        }
        for (int x = 0; x < 9; x++) addSlotToContainer(new Slot(owner.inventory, x, 61 + x * 18, 203));
    }

    public boolean isRecruitment() { return traderId >= 0; }
    boolean isProvider(Entity provider) { return provider.worldObj == owner.worldObj && traderId == provider.getEntityId(); }

    public void positionInventory(int tab) {
        positionInventory(tab, 0, 0);
    }

    public void positionInventory(int tab, int xOffset, int yOffset) {
        if (isRecruitment()) return;
        view = tab;
        boolean visible = tab == TREASURY || tab == SUPPLIES;
        for (int i = 0; i < inventorySlots.size(); i++) {
            Slot slot = getSlot(i);
            if (!visible || i == 0 && tab != TREASURY || i == 1 && tab != SUPPLIES) slot.xDisplayPosition = -1024;
            else slot.xDisplayPosition = i < 2 ? 17 : 61 + xOffset + (i - 2) % 9 * 18;
            if (i >= 2) slot.yDisplayPosition = (i < 29 ? 145 + (i - 2) / 9 * 18 : 203) + yOffset;
        }
    }

    @Override
    public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        if (isRecruitment() || slot >= inventorySlots.size()
                || slot >= 0 && (view != TREASURY && view != SUPPLIES || slot < 2 && view - TREASURY != slot)) return null;
        return super.slotClick(slot, button, mode, player);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player != owner || !player.isEntityAlive()) return false;
        if (!isRecruitment() || player.worldObj.isRemote) return true;
        Entity entity = player.worldObj.getEntityByID(traderId);
        if (entity instanceof EntityMilitaryTrader) {
            return MilitaryRecruitment.permitted(player, (EntityMilitaryTrader)entity, ((EntityMilitaryTrader)entity).post());
        }
        return MilitaryQuests.permits(player, entity);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (isRecruitment() || !canInteractWith(player)) return null;
        Slot slot = getSlot(index);
        if (slot == null || !slot.getHasStack()) return null;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        if (index < 2) {
            if (!mergeItemStack(stack, 2, inventorySlots.size(), true)) return null;
        } else if (view == TREASURY && MilitarySupplies.coinIndex(stack) >= 0) {
            if (!mergeItemStack(stack, 0, 1, false)) return null;
        } else if (view == SUPPLIES && MilitarySupplies.foodValue(stack) > 0) {
            if (!mergeItemStack(stack, 1, 2, false)) return null;
        } else return null;
        if (stack.stackSize == 0) slot.putStack(null);
        else slot.onSlotChanged();
        return original;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (player.worldObj.isRemote || isRecruitment()) return;
        for (int i = 0; i < deposit.getSizeInventory(); i++) {
            ItemStack stack = deposit.getStackInSlotOnClosing(i);
            if (stack != null && !player.inventory.addItemStackToInventory(stack)) player.dropPlayerItemWithRandomChoice(stack, false);
        }
    }

    void action(int type, int value, int transaction, String preset) {
        if (!canInteractWith(owner)) return;
        if (type == MilitaryNetwork.ROSTER) {
            offset = value & 1023;
            filter = value >> 10 & 3;
            grouping = (value & 4096) != 0;
            int requested = value >> 13 & 31;
            int rows = requested == 0 ? VISIBLE_ROWS : Math.min(MAX_ROSTER_ROWS, requested);
            if (rows != rosterRows) sentRevision = -1;
            rosterRows = rows;
        } else if (type == MilitaryNetwork.TAB) {
            int tab = isRecruitment() ? Math.max(RECRUIT, Math.min(ALLEGIANCE, value)) : Math.max(0, Math.min(VEHICLES, value));
            if (tab != view) {
                tradeQuote = null;
                view = tab;
                if (owner instanceof EntityPlayerMP && (tab == TREASURY || tab == SUPPLIES))
                    QuestTraining.event((EntityPlayerMP)owner, "supplies");
            }
            sentRevision = -1;
        } else if (type == MilitaryNetwork.GROUP_FILTER && !isRecruitment()) {
            MilitaryEconomy.Account account = MilitaryEconomy.get().account(owner.getUniqueID());
            if (MilitaryGroups.ALL.equals(preset) || MilitaryGroups.UNGROUPED.equals(preset)
                    || account.groups.containsKey(MilitaryEconomy.parseUuid(preset))) {
                groupFilter = preset;
                offset = 0;
                grouping = false;
                sentRevision = -1;
            }
        } else if (transaction > lastTransaction) {
            lastTransaction = acknowledgement = transaction;
            result = "invalid";
            if (type == MilitaryNetwork.HIRE && isRecruitment()) {
                result = MilitaryRecruitment.hire(owner, traderId, preset);
                if ("hired".equals(result) && owner instanceof EntityPlayerMP)
                    QuestTraining.event((EntityPlayerMP)owner, "hire");
            } else if (type == MilitaryNetwork.TRADE && isRecruitment() && view == BUY) {
                Entity trader = owner.worldObj.getEntityByID(traderId);
                result = trader instanceof EntityMilitaryTrader
                        ? MilitaryCommerce.transact(owner, (EntityMilitaryTrader)trader, tradeQuote, value, preset) : "trade_changed";
            } else if (type == MilitaryNetwork.PLEDGE && owner instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP)owner;
                if (preset.isEmpty()) result = FactionOffice.requestRenounce(player);
                else if (isRecruitment()) result = MilitaryRecruitment.pledge(player, traderId, preset);
            } else if (!isRecruitment()) {
                if (type == MilitaryNetwork.WITHDRAW) result = MilitarySupplies.withdraw(owner, value);
                else if (type == MilitaryNetwork.CASUALTIES && view == 1) {
                    MilitaryEconomy economy = MilitaryEconomy.get();
                    result = economy.manageCasualties(economy.account(owner.getUniqueID()), value, MilitaryEconomy.parseUuid(preset));
                }
                else if (type == MilitaryNetwork.DISMISS_PERSONNEL && view == 1 && owner instanceof EntityPlayerMP) {
                    result = MilitaryEconomy.get().dismissOutOfArea((EntityPlayerMP)owner, value, preset);
                }
                else if (type == MilitaryNetwork.GROUP_EDIT && view == 1) {
                    result = MilitaryGroups.edit(owner, value, preset);
                    if ("group_saved".equals(result) && owner instanceof EntityPlayerMP)
                        QuestTraining.event((EntityPlayerMP)owner, "squad");
                }
                else if (type == MilitaryNetwork.CAPTURE && view == FACTIONS) {
                    result = TerritoryCapture.resolve(owner, preset, value == 1);
                    settlementCheck = -1;
                }
                else if (type == MilitaryNetwork.ALL_COINS) result = MilitarySupplies.depositAllCoins(owner, this);
                else if (type == MilitaryNetwork.DEPOSIT_COINS || type == MilitaryNetwork.DEPOSIT_FOOD) {
                    boolean food = type == MilitaryNetwork.DEPOSIT_FOOD;
                    ItemStack stack = deposit.getStackInSlot(food ? 1 : 0);
                    int count = value == -1 && stack != null ? stack.stackSize : value;
                    result = MilitarySupplies.deposit(owner, this, food, count);
                }
            }
        }
        if (owner.openContainer == this) detectAndSendChanges();
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!(owner instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP)owner;
        if (isRecruitment() && !canInteractWith(player)) {
            if (player.openContainer == this) {
                player.closeScreen();
                MilitaryRecruitment.refused(player);
            }
            return;
        }
        Entity entity = isRecruitment() ? player.worldObj.getEntityByID(traderId) : null;
        EntityMilitaryTrader trader = entity instanceof EntityMilitaryTrader ? (EntityMilitaryTrader)entity : null;
        String faction = MilitaryQuests.faction(entity);
        String factionLabel = trader == null ? TerritoryAtlas.powerName(faction, null) : trader.affiliationName();
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(owner.getUniqueID());
        long now = MilitaryEconomy.now();
        boolean cooldown = account.allegianceAfter > now;
        boolean settlementChanged = false;
        boolean tradeChanged = false;
        boolean tradeView = trader != null && view == BUY;
        if (tradeView && (tradeCheck < 0 || now >= tradeCheck)) {
            Occupation.TraderLocation location = trader.location();
            int current = Objects.hash(location.commerceEpoch, location.stockUsed, location.liquidityUsed, MilitaryCommerce.epoch(owner),
                    MilitaryRelations.personalReputation(owner.getUniqueID(), faction), MilitaryRelations.serviceFaction(owner.getUniqueID()));
            for (ItemStack stack : owner.inventory.mainInventory) {
                current = 31 * current + (stack == null ? 0 : Objects.hash(stack.getItem(), stack.getItemDamage(),
                        stack.stackSize, stack.getTagCompound()));
            }
            tradeChanged = tradeState != current;
            tradeState = current;
            tradeCheck = now + 10;
        }
        if (view == FACTIONS && (settlementCheck < 0 || now >= settlementCheck || sentRevision != account.revision)) {
            NBTTagCompound local = TerritoryCapture.nearby(owner);
            settlementChanged = !settlement.equals(local);
            settlement = local;
            settlementCheck = now + MilitaryConfig.occupationInterval;
        }
        ItemStack currency = deposit.getStackInSlot(0);
        ItemStack food = deposit.getStackInSlot(1);
        long carried = view == TREASURY ? carriedCoins() : 0;
        int selection = offset | filter << 10 | (grouping ? 4096 : 0);
        boolean vehicleChanged = false;
        if (view == VEHICLES && (now >= vehicleCheck || sentRevision != account.revision || sentRoster != selection)) {
            NBTTagCompound page = MilitaryAssets.vehicles(economy, account, offset, rosterRows);
            vehicleChanged = !vehiclePage.equals(page);
            vehiclePage = page;
            vehicleCheck = now + 20;
        }
        if (sentRevision == account.revision && sentRoster == selection && result.isEmpty() && !settlementChanged && !tradeChanged && !vehicleChanged
                && sentCooldown == cooldown
                && sentCarried == carried && sentFaction.equals(faction) && sentFactionLabel.equals(factionLabel)
                && ItemStack.areItemStacksEqual(lastCurrency, currency) && ItemStack.areItemStacksEqual(lastFood, food)) return;

        long wage = 0, ration = 0;
        int active = 0, warnings = 0, deployed = 0, dismissible = 0;
        for (MilitaryEconomy.Personnel person : account.roster.values()) {
            EntityMilitaryUnit unit = economy.deployed(person);
            if (person.dismissible() && MilitaryEconomy.isOutOfArea(owner, unit)) dismissible++;
            if (!person.active()) continue;
            active++;
            if (unit != null) deployed++;
            wage += person.wage();
            ration += person.ration();
            if (person.missedWage > 0 || person.missedFood > 0) warnings++;
        }

        NBTTagCompound snapshot = new NBTTagCompound();
        snapshot.setLong("Currency", account.currency);
        snapshot.setLong("Food", account.food);
        snapshot.setLong("Wage", wage);
        snapshot.setLong("Ration", ration);
        snapshot.setInteger("Interval", MilitaryConfig.upkeepInterval);
        snapshot.setInteger("Active", active);
        snapshot.setInteger("Deployed", deployed);
        snapshot.setInteger("Dismissible", dismissible);
        snapshot.setInteger("Limit", MilitaryConfig.playerLimit);
        snapshot.setInteger("Warnings", warnings);
        snapshot.setInteger("View", view);
        snapshot.setInteger("MaxWithdrawal", MilitaryConfig.maxWithdrawal);
        snapshot.setIntArray("Denominations", MilitaryConfig.denominations);
        int coin = MilitarySupplies.coinIndex(currency);
        snapshot.setInteger("CoinDeposit", coin < 0 ? 0 : MilitaryConfig.denominations[coin]);
        snapshot.setLong("CarriedCoins", carried);
        snapshot.setInteger("FoodDeposit", MilitarySupplies.foodValue(food));
        snapshot.setInteger("Ack", acknowledgement);
        snapshot.setString("Result", result);
        if (entity != null && MilitaryRelations.available(faction)) {
            String role = MilitaryQuests.role(entity);
            snapshot.setString("FactionId", faction);
            snapshot.setString("FactionLabel", factionLabel);
            snapshot.setInteger("Reputation", MilitaryRelations.playerRelation(owner, faction));
            snapshot.setString("AlignmentTitle", AlignmentTitles.key(faction, snapshot.getInteger("Reputation")));
            snapshot.setString("Role", role);
            snapshot.setBoolean("CanRecruit", trader != null && MilitaryTraders.canRecruit(role));
            snapshot.setBoolean("CanBuy", trader != null && MilitaryCommerce.enabled(role, false));
            snapshot.setBoolean("CanSell", trader != null && MilitaryCommerce.enabled(role, true));
            snapshot.setBoolean("QuestsEnabled", MilitaryQuests.providersEnabled());
            if (trader != null && view == RECRUIT) writeOffers(snapshot, trader);
            if (tradeView) tradeQuote = MilitaryCommerce.snapshot(snapshot, owner, trader, ++tradeRevision);
            if (!tradeView) MilitaryRelations.writeFactions(snapshot, account.owner);
        } else if (view == FACTIONS) {
            MilitaryRelations.writeFactions(snapshot, account.owner);
            snapshot.setTag("Settlement", settlement);
        } else if (view == 1) {
            writeGroups(snapshot, economy, account);
            snapshot.setBoolean("AutoClearCasualties", account.autoClearCasualties);
            writeRoster(snapshot, economy, account);
        } else if (view == VEHICLES) {
            boundOffset(snapshot, vehiclePage.getInteger("Total"));
            snapshot.setTag("Rows", vehiclePage.getTagList("Rows", 10));
        }

        MilitaryNetwork.send(player, windowId, snapshot);
        sentRevision = account.revision;
        sentRoster = offset | filter << 10 | (grouping ? 4096 : 0);
        sentCarried = carried;
        sentFaction = faction;
        sentFactionLabel = factionLabel;
        sentCooldown = cooldown;
        lastCurrency = currency == null ? null : currency.copy();
        lastFood = food == null ? null : food.copy();
        result = "";
    }

    private long carriedCoins() {
        long total = 0;
        for (ItemStack stack : owner.inventory.mainInventory) {
            int coin = MilitarySupplies.coinIndex(stack);
            if (coin >= 0) total += (long) stack.stackSize * MilitaryConfig.denominations[coin];
        }
        return total;
    }

    private void writeOffers(NBTTagCompound snapshot, EntityMilitaryTrader trader) {
        String faction = trader.faction();
        boolean recruits = MilitaryTraders.canRecruit(trader.location().role);
        List<UnitPresets.Preset> offers = recruits ? UnitPresets.pool(faction, false) : java.util.Collections.emptyList();
        List<MilitaryVehicles.CrewOffer> vehicles = recruits ? MilitaryVehicles.crewOffers(owner, trader) : java.util.Collections.emptyList();
        offers.sort(Comparator.comparingInt((UnitPresets.Preset p) -> p.tier).thenComparing(p -> p.name));
        int total = offers.size() + vehicles.size();
        boundOffset(snapshot, total);
        NBTTagList rows = new NBTTagList();
        for (int index = offset; index < Math.min(total, offset + rosterRows); index++) {
            MilitaryVehicles.CrewOffer vehicle = index < offers.size() ? null : vehicles.get(index - offers.size());
            UnitPresets.Preset preset = vehicle == null ? offers.get(index) : vehicle.preset;
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Tier", preset.tier);
            int count = vehicle == null ? 1 : vehicle.count;
            int wage = preset.currencyUpkeep + (vehicle == null ? 0 : MilitaryVehicles.crewWageSupplement(vehicle.capability));
            row.setLong("Wage", count * Math.round(wage * (double)MilitaryConfig.wageMultiplier));
            row.setLong("Ration", count * Math.round(preset.foodConsumption * (double) MilitaryConfig.rationMultiplier));
            if (vehicle == null) {
                row.setString("Id", preset.id);
                row.setString("Name", preset.name);
                row.setInteger("Required", MilitaryRelations.requirement(preset));
                row.setLong("Price", MilitaryRecruitment.price(owner.getUniqueID(), preset));
                row.setString("Lock", MilitaryRecruitment.lock(owner, preset));
                writePreset(row, preset, preset.previewWeapon());
                writeRecruitmentPreview(row, preset);
            } else {
                row.setString("Id", vehicle.key);
                row.setString("CrewPreset", preset.name);
                row.setInteger("Crew", count);
                row.setInteger("Required", vehicle.required);
                row.setLong("Price", vehicle.cost);
                row.setString("Lock", vehicle.lock);
                row.setTag("Stack", vehicle.stack.writeToNBT(new NBTTagCompound()));
            }
            rows.appendTag(row);
        }
        snapshot.setTag("Rows", rows);
    }

    private void writeRoster(NBTTagCompound snapshot, MilitaryEconomy economy, MilitaryEconomy.Account account) {
        UUID group = MilitaryEconomy.parseUuid(groupFilter);
        if (group != null && !account.groups.containsKey(group)) {
            groupFilter = MilitaryGroups.ALL;
            offset = 0;
        }
        snapshot.setString("GroupFilter", groupFilter);
        List<MilitaryEconomy.Personnel> personnel = new ArrayList<>(account.roster.values());
        personnel.sort(Comparator.comparing((MilitaryEconomy.Personnel p) -> !p.active())
                .thenComparing(p -> Objects.toString(p.squad, "")).thenComparing(p -> -p.rank).thenComparing(p -> p.name));
        Map<String, RosterEntry> entries = new LinkedHashMap<>();
        for (MilitaryEconomy.Personnel person : personnel) {
            UUID assigned = account.groups.containsKey(person.group) ? person.group : null;
            if (!MilitaryGroups.ALL.equals(groupFilter) && !Objects.equals(group, assigned)) continue;
            EntityMilitaryUnit unit = economy.deployed(person);
            boolean deployed = unit != null;
            if (filter == 1 && (!person.active() || !deployed)
                    || filter == 2 && (!person.dismissible() || !MilitaryEconomy.isOutOfArea(owner, unit))
                    || filter == 3 && person.active()) continue;
            String key = grouping ? person.preset + "|" + person.state + "|" + person.missing + "|" + deployed + "|" + person.assignment
                    : person.id.toString();
            RosterEntry row = entries.computeIfAbsent(key, ignored -> new RosterEntry(person, deployed));
            row.count++;
            row.wage += person.active() ? person.wage() : 0;
            row.ration += person.active() ? person.ration() : 0;
        }

        boundOffset(snapshot, entries.size());
        NBTTagList rows = new NBTTagList();
        int index = -1;
        for (RosterEntry entry : entries.values()) {
            if (++index < offset) continue;
            if (index >= offset + rosterRows) break;
            MilitaryEconomy.Personnel person = entry.person;
            NBTTagCompound row = person.write();
            row.setLong("Wage", entry.wage);
            row.setLong("Ration", entry.ration);
            row.setInteger("Count", entry.count);
            row.setBoolean("Loaded", entry.deployed);
            MilitaryEconomy.Personnel leader = account.roster.get(person.leader);
            if (entry.count == 1 && leader != null && leader != person) row.setString("LeaderName", leader.name);
            UnitPresets.Preset preset = UnitPresets.get(person.preset);
            EntityMilitaryUnit unit = economy.deployed(person);
            if (preset != null) {
                ItemStack weapon = unit != null && entry.count == 1 ? unit.getEquipmentInSlot(0)
                        : person.skill == 0 && person.weapon.isEmpty() ? preset.previewWeapon() : UnitPresets.Preset.item(person.weapon);
                writePreset(row, preset, weapon);
            }
            if (entry.count == 1) {
                row.setBoolean("Dismissible", person.dismissible() && MilitaryEconomy.isOutOfArea(owner, unit));
                if (unit != null) row.setFloat("CurrentHealth", unit.getHealth());
            }
            rows.appendTag(row);
        }
        snapshot.setTag("Rows", rows);
    }

    private void writeGroups(NBTTagCompound snapshot, MilitaryEconomy economy, MilitaryEconomy.Account account) {
        NBTTagList rows = new NBTTagList();
        Map<UUID, GroupSummary> summaries = new LinkedHashMap<>();
        for (MilitaryEconomy.Personnel person : account.roster.values()) {
            if (!person.active()) continue;
            UUID group = account.groups.containsKey(person.group) ? person.group : null;
            GroupSummary summary = summaries.computeIfAbsent(group, ignored -> new GroupSummary());
            summary.count++;
            if (economy.loaded(person.id) != null) summary.deployed++;
            summary.wage += person.wage();
            summary.ration += person.ration();
            String order = person.assignment;
            if (!order.isEmpty()) summary.orders.add(order);
            UnitPresets.Preset preset = UnitPresets.get(person.preset);
            summary.composition.merge(preset == null ? "infantry" : preset.classification, 1, Integer::sum);
        }
        NBTTagCompound ungrouped = summaries.getOrDefault(null, new GroupSummary()).tag();
        ungrouped.setString("Id", MilitaryGroups.UNGROUPED);
        rows.appendTag(ungrouped);
        for (MilitaryGroups.Group group : account.groups.values()) {
            NBTTagCompound row = summaries.getOrDefault(group.id, new GroupSummary()).tag();
            row.setString("Id", group.id.toString());
            row.setString("Name", group.name);
            row.setInteger("Slot", group.slot);
            MilitaryEconomy.Personnel leader = account.roster.get(group.leader);
            if (leader != null && leader.active()) {
                row.setString("Leader", leader.name);
                row.setInteger("Capacity", MilitaryGroups.capacity(leader));
                row.setBoolean("OfficerDeployed", economy.loaded(leader.id) != null);
            }
            rows.appendTag(row);
        }
        snapshot.setTag("Groups", rows);
        snapshot.setBoolean("RequireOfficer", MilitaryConfig.requireOfficer);
        snapshot.setInteger("GroupLimit", MilitaryConfig.groupLimit);
    }

    private static final class GroupSummary {
        final Map<String, Integer> composition = new LinkedHashMap<>();
        final java.util.Set<String> orders = new java.util.LinkedHashSet<>();
        int count, deployed;
        long wage, ration;

        NBTTagCompound tag() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Count", count);
            tag.setInteger("Deployed", deployed);
            tag.setLong("Wage", wage);
            tag.setLong("Ration", ration);
            NBTTagList roles = new NBTTagList();
            for (Map.Entry<String, Integer> role : composition.entrySet()) {
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Classification", role.getKey());
                row.setInteger("Count", role.getValue());
                roles.appendTag(row);
            }
            tag.setTag("Composition", roles);
            tag.setString("Orders", String.join(",", orders));
            return tag;
        }
    }

    private void boundOffset(NBTTagCompound snapshot, int size) {
        offset = Math.max(0, Math.min(offset, size - rosterRows));
        snapshot.setInteger("Offset", offset);
        snapshot.setInteger("Total", size);
        snapshot.setInteger("Filter", filter);
        snapshot.setBoolean("Grouping", grouping);
    }

    private static void writePreset(NBTTagCompound row, UnitPresets.Preset preset, ItemStack weapon) {
        row.setString("Faction", preset.faction);
        row.setString("Classification", preset.classification);
        row.setString("Description", preset.description);
        row.setFloat("Health", preset.health);
        row.setInteger("Armor", preset.armor);
        row.setFloat("Resistance", preset.resistance);
        row.setInteger("Range", preset.range);
        row.setInteger("Capacity", preset.capacity);
        if (weapon != null) row.setTag("Weapon", weapon.writeToNBT(new NBTTagCompound()));
    }

    private static void writeRecruitmentPreview(NBTTagCompound row, UnitPresets.Preset preset) {
        row.setInteger("PreviewRank", preset.rank);
        NBTTagList armor = new NBTTagList();
        boolean[] occupied = new boolean[5];
        if (preset.equipment != null) for (String id : preset.equipment) {
            ItemStack stack = UnitPresets.Preset.item(id);
            if (stack == null || !(stack.getItem() instanceof net.minecraft.item.ItemArmor)) continue;
            int slot = 4 - ((net.minecraft.item.ItemArmor)stack.getItem()).armorType;
            if (slot < 1 || slot > 4 || occupied[slot]) continue;
            occupied[slot] = true;
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("Slot", slot);
            item.setTag("Stack", stack.writeToNBT(new NBTTagCompound()));
            armor.appendTag(item);
        }
        row.setTag("PreviewEquipment", armor);
    }

    private static final class RosterEntry {
        final MilitaryEconomy.Personnel person;
        final boolean deployed;
        int count;
        long wage, ration;

        RosterEntry(MilitaryEconomy.Personnel person, boolean deployed) {
            this.person = person;
            this.deployed = deployed;
        }
    }
}
