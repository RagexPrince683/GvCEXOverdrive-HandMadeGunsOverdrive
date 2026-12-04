package hmggvcmob.military;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Items;
import net.minecraft.tileentity.TileEntityChest;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import java.util.Random;
import java.util.UUID;

final class MilitaryLoot {
    private MilitaryLoot() {}

    static void stock(TileEntityChest chest, MilitarySites.Definition site, String faction, Random random) {
        boolean civilian = site.classification == Occupation.Classification.SETTLEMENT;
        boolean ruin = site.classification == Occupation.Classification.ABANDONED;
        boolean large = site.urban() || site.width >= 31;
        boolean major = !civilian && !ruin && (site.width >= 37 || "CINDER_CITADEL".equals(site.layout)
                || "HEADQUARTERS".equals(site.layout) || "FORTRESS".equals(site.layout));
        int rolls = civilian || ruin ? MilitaryConfig.civilianLootRolls : major ? MilitaryConfig.strongholdLootRolls : MilitaryConfig.militaryLootRolls;
        if (rolls == 0) return;
        if (civilian && large) rolls += 3;
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
        List<ItemStack> supplies = new ArrayList<>(), equipment = new ArrayList<>();
        collect(supplies, site.loot);
        if (definition != null) collect(supplies, definition.loot);
        if (civilian || ruin) {
            for (Item item : new Item[]{Items.bread, Items.cooked_beef, Items.coal, Items.iron_ingot, Items.paper, Items.leather}) {
                supplies.add(new ItemStack(item));
            }
            for (Item item : new Item[]{Items.iron_pickaxe, Items.compass, Items.bucket, Items.shears, Items.map}) {
                equipment.add(new ItemStack(item));
            }
        } else {
            for (Item item : new Item[]{Items.bread, Items.iron_ingot, Items.gunpowder, Items.redstone}) supplies.add(new ItemStack(item));
            for (UnitPresets.Preset preset : UnitPresets.pool(faction, true)) {
                if (!major && preset.tier > (large ? 4 : 2)) continue;
                collect(equipment, preset.equipment);
            }
        }
        int coinWeight = MilitaryConfig.lootCoins * (civilian && large ? 2 : 1);
        int supplyWeight = supplies.isEmpty() ? 0 : MilitaryConfig.lootSupplies;
        int gearWeight = MilitaryConfig.lootEquipment * (major ? 2 : 1);
        int weight = coinWeight + supplyWeight + gearWeight;
        if (weight == 0) return;
        if (major && random.nextInt(1000) < MilitaryConfig.vehicleLootPermille) {
            insert(chest, MilitaryVehicles.lootVehicle(faction, random), random);
        }
        if (coinWeight > 0) insert(chest, coins(random, large || major), random);
        boolean armed = false;
        for (int i = 0; i < rolls; i++) {
            int draw = random.nextInt(weight);
            if (draw < coinWeight) {
                insert(chest, coins(random, large || major), random);
            } else if (draw < coinWeight + supplyWeight) {
                ItemStack supply = supplies.get(random.nextInt(supplies.size())).copy();
                supply.stackSize = Math.min(supply.getMaxStackSize(), 1 + random.nextInt(MilitaryConfig.lootQuantity * (major ? 2 : 1)));
                insert(chest, supply, random);
            } else if (!civilian && !ruin && (!armed || random.nextInt(3) == 0)) {
                armed |= weaponKit(chest, faction, major, large, random);
            } else if (!equipment.isEmpty()) {
                insert(chest, equipment.get(random.nextInt(equipment.size())).copy(), random);
            }
        }
        if (!civilian && !ruin && gearWeight > 0 && !armed) weaponKit(chest, faction, major, large, random);
    }

    private static boolean weaponKit(TileEntityChest chest, String faction, boolean major, boolean large, Random random) {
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
        for (String id : ids) {
            ItemStack stack = UnitPresets.Preset.item(id);
            if (stack != null) items.add(stack);
        }
    }

    private static void insert(TileEntityChest chest, ItemStack stack, Random random) {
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
