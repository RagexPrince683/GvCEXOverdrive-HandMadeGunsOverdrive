package hmggvcmob.military;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** A cached account assessment. Loaded deployments are assessed separately at the objective. */
final class CampaignCapability {
    private static final int CACHE_TICKS = 200;
    private static final Map<MilitaryEconomy, Map<UUID, Summary>> CACHE = new WeakHashMap<>();
    private static long hits, misses, nanos;

    private CampaignCapability() {}

    static void clear() {
        CACHE.clear();
        hits = misses = nanos = 0;
    }

    static void invalidate(UUID owner) {
        if (owner == null) return;
        Map<UUID, Summary> world = CACHE.get(MilitaryEconomy.get());
        if (world != null) world.remove(owner);
    }

    static Summary get(UUID owner) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        Map<UUID, Summary> cache = CACHE.computeIfAbsent(economy, ignored -> new HashMap<>());
        long now = MilitaryEconomy.now();
        Summary current = cache.get(owner);
        if (current != null && now >= current.at && now - current.at < CACHE_TICKS) {
            hits++;
            return current;
        }
        if (cache.size() >= 1024) cache.values().removeIf(value -> now - value.at >= CACHE_TICKS);
        long start = System.nanoTime();
        Summary summary = calculate(economy, owner, now);
        misses++;
        nanos += System.nanoTime() - start;
        if (economy.findAccount(owner) != null) cache.put(owner, summary);
        return summary;
    }

    private static Summary calculate(MilitaryEconomy economy, UUID owner, long now) {
        Summary result = new Summary(now);
        MilitaryEconomy.Account account = economy.findAccount(owner);
        if (account == null) return result;
        Map<UUID, Integer> squadSizes = new HashMap<>();
        Map<UUID, Set<Integer>> crew = new HashMap<>();
        for (MilitaryEconomy.Personnel member : account.roster.values()) {
            UnitPresets.Preset preset = UnitPresets.get(member.preset);
            if (!member.active() || member.missing || member.campaignAdmin || preset == null) continue;
            TroopSkill skill = TroopSkill.tier(member.skill > 0 ? member.skill : member.tier);
            result.soldiers++;
            if (skill == TroopSkill.VETERAN) result.veterans++;
            if (skill == TroopSkill.ELITE) result.elites++;
            result.infantry += personnelWeight(member, preset);
            if (member.group != null && account.groups.containsKey(member.group)) {
                squadSizes.merge(member.group, 1, Integer::sum);
                if (member.id.equals(account.groups.get(member.group).leader) && preset.capacity > 0) result.officers++;
            }
            if (member.vehicle != null && member.seat >= 0 && !member.passenger && member.crewCapability >= 0) {
                crew.computeIfAbsent(member.vehicle, ignored -> new HashSet<>()).add(member.seat);
            }
        }
        for (int size : squadSizes.values()) {
            if (size >= 2) result.squads++;
            if (size >= 4) result.fullSquads++;
        }
        for (MilitaryEconomy.OwnedHull hull : economy.ownedHulls(owner)) {
            if (hull.destroyed || hull.campaignAdmin) continue;
            Entity loaded = MilitaryVehicles.findLoadedHull(hull.dimension, hull.id);
            if (loaded != null && MilitaryVehicles.destroyedForCampaign(loaded)) continue;
            result.vehicles++;
            Set<Integer> seats = crew.get(hull.id);
            boolean operated = loaded != null && isOperator(MilitaryVehicles.combatOperator(loaded), owner);
            int assigned = operated ? MilitaryVehicles.campaignCrew(loaded, owner)
                    : loaded == null && seats != null ? seats.size() : 0;
            String category = loaded == null ? hull.category : MilitaryVehicles.campaignCategory(loaded);
            int required = loaded == null ? hull.crewRequired : MilitaryVehicles.campaignStations(loaded);
            boolean ready = loaded == null ? hull.mobileReady && (!hull.driverRequired || seats != null && seats.contains(0))
                    : MilitaryVehicles.campaignMobileReady(loaded) && MilitaryVehicles.campaignDriverReady(loaded, owner);
            double weight = CampaignStrength.vehicle(category, assigned, required, ready);
            if (weight <= 0) continue;
            result.operationalVehicles++;
            if (ready && assigned >= required) {
                result.crewedVehicles++;
                if (CampaignStrength.combatVehicle(category)) result.combatVehicles++;
            }
            if (CampaignStrength.air(category)) result.air += weight;
            else result.armor += weight;
        }
        result.organization = Math.min(result.infantry * .2, result.squads * .6 + result.officers * .5);
        result.strength = result.infantry + result.armor + result.air + result.organization;
        return result;
    }

    static double personnelWeight(MilitaryEconomy.Personnel member, UnitPresets.Preset preset) {
        Item weapon = member.weapon.isEmpty() ? null : (Item)Item.itemRegistry.getObject(member.weapon);
        return infantry(preset, member.skill > 0 ? member.skill : member.tier, weapon,
                member.armor < 0 ? preset.armor : member.armor, supported(member));
    }

    static double infantryWeight(EntityMilitaryUnit unit) {
        UnitPresets.Preset preset = unit.preset();
        if (preset == null) return 0;
        MilitaryEconomy.Account account = unit.owner() == null ? null : MilitaryEconomy.get().findAccount(unit.owner());
        MilitaryEconomy.Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        if (unit.owner() != null && (member == null || !member.active() || member.missing || member.campaignAdmin)) return 0;
        ItemStack weapon = unit.getEquipmentInSlot(0);
        return infantry(preset, unit.troopSkill().ordinal() + 1, weapon == null ? null : weapon.getItem(),
                unit.getTotalArmorValue(), member == null || supported(member));
    }

    private static boolean supported(MilitaryEconomy.Personnel member) {
        return member.missedWage <= MilitaryConfig.graceIntervals && member.missedFood <= MilitaryConfig.graceIntervals;
    }

    private static double infantry(UnitPresets.Preset preset, int skill, Item weapon, int armor, boolean supplied) {
        boolean armed = weapon instanceof HMGItem_Unified_Guns || weapon instanceof net.minecraft.item.ItemSword
                || weapon instanceof net.minecraft.item.ItemBow;
        boolean specialist = false;
        if (weapon instanceof HMGItem_Unified_Guns) {
            String kind = WeaponCatalog.classification((HMGItem_Unified_Guns)weapon);
            specialist = "LAUNCHER".equals(kind) || "MACHINE_GUN".equals(kind) || "SNIPER_RIFLE".equals(kind)
                    || "support".equals(preset.behavior) || "anti_armor".equals(preset.behavior);
        }
        return CampaignStrength.infantry(preset.tier, skill, armed, specialist, armor, supplied);
    }

    static boolean isOperator(Entity occupant, UUID owner) {
        if (occupant == null || !occupant.isEntityAlive()) return false;
        if (occupant instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer)occupant;
            return !player.capabilities.isCreativeMode && !player.capabilities.disableDamage && owner.equals(player.getUniqueID());
        }
        if (!(occupant instanceof EntityMilitaryUnit)) return false;
        EntityMilitaryUnit unit = (EntityMilitaryUnit)occupant;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.findAccount(owner);
        MilitaryEconomy.Personnel member = account == null ? null : account.roster.get(unit.getUniqueID());
        return member != null && member.active() && !member.missing && !member.campaignAdmin
                && owner.equals(unit.owner()) && !unit.isGroundPassenger() && economy.loaded(member.id) == unit;
    }

    static double vehicleWeight(Entity hull) {
        Entity operator = MilitaryVehicles.combatOperator(hull);
        if (operator == null || !operator.isEntityAlive() || !MilitaryVehicles.liveCombatVehicle(hull)
                || hull.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY)) return 0;
        UUID owner = operator instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit)operator).owner() : operator.getUniqueID();
        if (owner == null || !isOperator(operator, owner)) return 0;
        return CampaignStrength.vehicle(MilitaryVehicles.campaignCategory(hull), MilitaryVehicles.campaignCrew(hull, owner),
                MilitaryVehicles.campaignStations(hull),
                MilitaryVehicles.campaignMobileReady(hull) && MilitaryVehicles.campaignDriverReady(hull, owner));
    }

    static NBTTagCompound metrics() {
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("CapabilityHits", hits);
        data.setLong("CapabilityMisses", misses);
        data.setLong("CapabilityNanos", nanos);
        return data;
    }

    static final class Summary {
        final long at;
        int soldiers, veterans, elites, squads, fullSquads, officers, vehicles, operationalVehicles, crewedVehicles, combatVehicles;
        double infantry, armor, air, organization, strength;

        Summary(long at) { this.at = at; }
    }
}
