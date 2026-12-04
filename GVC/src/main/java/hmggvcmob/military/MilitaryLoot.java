package hmggvcmob.military;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import java.util.Random;
import java.util.UUID;

final class MilitaryLoot {
    private MilitaryLoot() {}

    enum Role {
        HOUSEHOLD(LootStorage.Kind.BARREL), TRADE(LootStorage.Kind.BARREL),
        VALUABLES(LootStorage.Kind.SAFE), SUPPLY(LootStorage.Kind.BARREL),
        INDUSTRIAL(LootStorage.Kind.BARREL), BARRACKS(LootStorage.Kind.AMMO),
        ARMORY(LootStorage.Kind.AMMO);

        final LootStorage.Kind kind;
        Role(LootStorage.Kind kind) { this.kind = kind; }
    }

    static final class SiteStock {
        private final String faction;
        private final boolean civilian, ruin, developed, major;
        private final int rolls;
        private final List<ItemStack> local = new ArrayList<>(), equipment = new ArrayList<>();
        private final List<ItemStack> magazines = new ArrayList<>(), vehicleAmmo;

        SiteStock(MilitarySites.Definition site, String faction) {
            this.faction = faction;
            boolean stronghold = "CINDER_CITADEL".equals(site.layout) || "HEADQUARTERS".equals(site.layout)
                    || "FORTRESS".equals(site.layout);
            civilian = site.classification == Occupation.Classification.SETTLEMENT && !stronghold;
            ruin = site.classification == Occupation.Classification.ABANDONED;
            developed = site.urban() || site.width >= 31;
            major = !civilian && !ruin && (site.width >= 37 || stronghold);
            int base = civilian || ruin ? MilitaryConfig.civilianLootRolls
                    : major ? MilitaryConfig.strongholdLootRolls : MilitaryConfig.militaryLootRolls;
            rolls = base > 0 && civilian && developed ? base + 3 : base;
            collect(local, site.loot);
            MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
            if (definition != null) collect(local, definition.loot);
            if (civilian || ruin) {
                addItems(equipment, Items.iron_pickaxe, Items.compass, Items.bucket, Items.shears, Items.map);
            } else {
                for (UnitPresets.Preset preset : UnitPresets.pool(faction, true)) {
                    if (!major && preset.tier > (developed ? 4 : 2)) continue;
                    collect(equipment, preset.equipment);
                    collectMagazines(preset.primary, preset.primaryPools);
                    collectMagazines(preset.secondary, preset.secondaryPools);
                }
            }
            vehicleAmmo = major ? MilitaryVehicles.lootAmmunition(faction) : java.util.Collections.emptyList();
        }

        private void collectMagazines(String weapon, String[] pools) {
            for (ItemStack stack : WeaponCatalog.compatibleMagazines(weapon, pools)) {
                if (magazines.stream().noneMatch(stack::isItemEqual)) magazines.add(stack);
            }
        }

        boolean enabled() { return rolls > 0; }

        void rareReward(IInventory location, Random random) {
            if (location != null && major && rolls > 0
                    && MilitaryConfig.lootCoins + MilitaryConfig.lootSupplies + MilitaryConfig.lootEquipment > 0
                    && random.nextInt(1000) < MilitaryConfig.vehicleLootPermille) {
                insert(location, MilitaryVehicles.lootVehicle(faction, random), random);
            }
        }

        void fill(IInventory inventory, Role role, boolean primary, Random random) {
            boolean ammo = role == Role.BARRACKS || role == Role.ARMORY;
            boolean safe = role == Role.VALUABLES;
            boolean trade = role == Role.TRADE;
            List<ItemStack> supplies = new ArrayList<>();
            switch (role) {
                case HOUSEHOLD: addItems(supplies, Items.bread, Items.cooked_beef, Items.leather, Items.coal); break;
                case TRADE: addItems(supplies, Items.paper, Items.leather, Items.wheat, Items.iron_ingot); break;
                case VALUABLES: addItems(supplies, Items.gold_ingot, Items.emerald, Items.redstone); break;
                case INDUSTRIAL: addItems(supplies, Items.iron_ingot, Items.coal, Items.redstone, Items.clay_ball); break;
                case BARRACKS: addItems(supplies, Items.bread, Items.leather, Items.paper); break;
                case ARMORY: addItems(supplies, Items.gunpowder, Items.iron_ingot, Items.redstone); break;
                default: addItems(supplies, Items.bread, Items.coal, Items.iron_ingot, Items.paper); break;
            }
            if (!safe) for (ItemStack item : local) {
                if (!(item.getItem() instanceof HMGItem_Unified_Guns) && !MilitaryVehicles.isVehicleItem(item.getItem())) {
                    supplies.add(item);
                }
            }
            int coinWeight = MilitaryConfig.lootCoins * (safe ? 3 : trade ? 2 : 1);
            int gearWeight = MilitaryConfig.lootEquipment * (ammo ? 3 : safe ? 0 : 1);
            int supplyWeight = MilitaryConfig.lootSupplies;
            int weight = coinWeight + supplyWeight + gearWeight;
            if (weight == 0) return;
            boolean rich = safe || trade && developed || primary && (major || developed);
            int count = primary ? rolls : Math.max(1, (rolls + (ammo || safe ? 1 : 0)) / 2);
            int quantity = MilitaryConfig.lootQuantity * (major && (primary || ammo) ? 2 : 1);
            if (coinWeight > 0 && (primary || safe)) insert(inventory, coins(random, rich), random);
            if (ammo && !magazines.isEmpty() && gearWeight > 0) {
                insert(inventory, quantity(magazines.get(random.nextInt(magazines.size())), 2 + random.nextInt(quantity)), random);
            }
            if (role == Role.ARMORY && !vehicleAmmo.isEmpty() && gearWeight > 0 && random.nextInt(3) == 0) {
                insert(inventory, vehicleAmmo.get(random.nextInt(vehicleAmmo.size())).copy(), random);
            }
            if (primary && !civilian && !ruin && MilitaryConfig.lootEquipment > 0 && !safe) {
                weaponKit(inventory, faction, major, developed, random);
            }
            for (int i = 0; i < count; i++) {
                int draw = random.nextInt(weight);
                if (draw < coinWeight) {
                    insert(inventory, coins(random, rich), random);
                } else if (draw < coinWeight + supplyWeight) {
                    insert(inventory, quantity(supplies.get(random.nextInt(supplies.size())),
                            1 + random.nextInt(safe ? Math.min(2, quantity) : quantity)), random);
                } else if (ammo && !magazines.isEmpty()) {
                    insert(inventory, quantity(magazines.get(random.nextInt(magazines.size())), 1 + random.nextInt(quantity)), random);
                } else if (!equipment.isEmpty()) {
                    insert(inventory, equipment.get(random.nextInt(equipment.size())).copy(), random);
                }
            }
        }
    }

    private static void addItems(List<ItemStack> pool, Item... items) {
        for (Item item : items) pool.add(new ItemStack(item));
    }

    private static ItemStack quantity(ItemStack item, int count) {
        ItemStack stack = item.copy();
        stack.stackSize = Math.min(stack.getMaxStackSize(), count);
        return stack;
    }

    private static boolean weaponKit(IInventory chest, String faction, boolean major, boolean large, Random random) {
        List<UnitPresets.Preset> presets = new ArrayList<>(UnitPresets.pool(faction, true));
        presets.removeIf(preset -> !major && preset.tier > (large ? 4 : 2));
        while (!presets.isEmpty()) {
            UnitPresets.Preset preset = presets.remove(random.nextInt(presets.size()));
            ItemStack weapon = (major && random.nextInt(4) == 0) ? preset.secondary(random) : null;
            if (weapon == null) weapon = preset.primary(random);
            if (!(weapon != null && weapon.getItem() instanceof HMGItem_Unified_Guns)) continue;
            insert(chest, weapon, random);
            insert(chest, ammunition(weapon, 2 + random.nextInt(MilitaryConfig.lootQuantity * (major ? 2 : 1))), random);
            return true;
        }
        return false;
    }

    private static ItemStack coins(Random random, boolean developed) {
        return new ItemStack(MilitarySupplies.coinItem(developed ? 1 : 0), 1 + random.nextInt(developed ? 5 : 12));
    }

    private static void collect(List<ItemStack> items, String[] ids) {
        if (ids == null) return;
        for (String id : ids) {
            ItemStack stack = UnitPresets.Preset.item(id);
            if (stack != null) items.add(stack);
        }
    }

    private static void insert(IInventory chest, ItemStack stack, Random random) {
        if (stack == null) return;
        int size = chest.getSizeInventory(), start = random.nextInt(size);
        for (int i = 0; i < size; i++) {
            int slot = (start + i) % size;
            if (chest.getStackInSlot(slot) == null) {
                chest.setInventorySlotContents(slot, stack);
                return;
            }
        }
    }

    private static ItemStack ammunition(ItemStack weapon, int quantity) {
        if (weapon == null || !(weapon.getItem() instanceof HMGItem_Unified_Guns)) return null;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        ItemStack actual = weapon.copy();
        gun.checkTags(actual);
        Item magazine = gun.getcurrentMagazine(actual);
        if (magazine == null) return null;
        ItemStack stack = new ItemStack(magazine);
        stack.stackSize = Math.min(stack.getMaxStackSize(), quantity);
        return stack;
    }

    static void drop(LivingDropsEvent event, EntityMilitaryUnit unit) {
        event.drops.clear();
        UUID player = MilitaryReputation.responsible(event.source);
        if (player == null || unit.owner() != null || !MilitaryRelations.hostileToPlayer(player, unit.faction())) return;
        WorldSavedData_Flag data = WorldSavedData_Flag.get(unit.worldObj);
        Occupation post = unit.homeSite() == null ? null : data.byId(unit.homeSite());
        long now = unit.worldObj.getTotalWorldTime();
        if (unit.reinforcing && post != null && now < post.nextSpoils) return;
        UnitPresets.Preset preset = unit.preset();
        int tier = preset == null ? 1 : preset.tier;
        Random random = unit.getRNG();
        ItemStack held = unit.getHeldItem();
        if (held != null && held.getItem() instanceof HMGItem_Unified_Guns) {
            if (random.nextInt(100) < MilitaryConfig.weaponLoot) add(event, unit, held.copy());
            if (random.nextInt(100) < MilitaryConfig.ammunitionLoot) {
                add(event, unit, ammunition(held, 1 + random.nextInt(2 + tier)));
            }
        }
        MilitaryRelations.Faction faction = MilitaryRelations.definition(unit.faction());
        if (random.nextInt(100) < MilitaryConfig.supplyLoot) {
            List<ItemStack> supplies = new ArrayList<>();
            if (faction != null) collect(supplies, faction.loot);
            if (preset != null && preset.equipment != null) collect(supplies, preset.equipment);
            if (!supplies.isEmpty()) add(event, unit, supplies.get(random.nextInt(supplies.size())));
        }
        if (MilitaryConfig.hostileCoinDrop > 0 && random.nextInt(100) < Math.min(85, 45 + tier * 10)) {
            int count = Math.min(64, 1 + random.nextInt(MilitaryConfig.hostileCoinDrop) + tier - 1);
            add(event, unit, new ItemStack(MilitarySupplies.coinItem(0), count));
        }
        if (unit.reinforcing && post != null && !event.drops.isEmpty()) {
            post.nextSpoils = now + MilitaryConfig.reinforcementLootCooldown;
            data.markDirty();
        }
    }

    private static void add(LivingDropsEvent event, EntityMilitaryUnit unit, ItemStack stack) {
        if (stack == null) return;
        EntityItem drop = new EntityItem(unit.worldObj, unit.posX, unit.posY + .25, unit.posZ, stack);
        drop.delayBeforeCanPickup = 10;
        event.drops.add(drop);
    }
}
