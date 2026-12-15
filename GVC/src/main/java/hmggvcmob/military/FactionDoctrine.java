package hmggvcmob.military;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

enum FactionDoctrine {
    WESTERN("Western combined arms", "maritime", "ah-64d", "f16c", "rhib", "M4A1", "M4A1", "M249", "M110"),
    EASTERN("Eastern combined arms", "boreal", "mi-24", "su25", "project1204", "AK74M", "AKS74U", "PKM", "SVD"),
    PACIFIC("Pacific combined arms", "orkhon", "wz10", "j11b", "", "qbz95", "qbz97", "", ""),
    COMMONWEALTH("Commonwealth combined arms", "maritime", "nh90", "tornado-gr4", "mark5", "l85a1", "l85a1", "M249", "M110"),
    REGIONAL("Regional mixed equipment", "dunewatch", "mi-24_mk4", "mirage3e", "", "", "AKS74U", "PKM", "SVD"),
    NORTHERN("Nordic and Central European", "northline", "ec665", "jas39", "cb90", "G36", "G36K", "MG36", ""),
    SURPLUS("Irregular and surplus", "insurgency", "mi8t", "an2", "zodiac", "AK74", "AKS74U", "PKM", "SVD");

    static final String[] ROLES = {"rifleman", "light_infantry", "machine_gunner", "marksman", "anti_armor", "officer", "crew"};
    private static final String[] FALLBACK = {"rifleman", "conscript", "machine_gunner", "marksman",
            "anti_armor", "squad_leader", "independent_watch"};
    final String label, source;
    final String helicopter, aircraft, ship;
    private final String[] weapons;

    FactionDoctrine(String label, String source, String helicopter, String aircraft, String ship, String... weapons) {
        this.label = label;
        this.source = source;
        this.helicopter = helicopter;
        this.aircraft = aircraft;
        this.ship = ship;
        this.weapons = weapons;
    }

    static FactionDoctrine byId(String id) {
        for (FactionDoctrine doctrine : values()) if (doctrine.name().equalsIgnoreCase(id)) return doctrine;
        return null;
    }

    static String personalPreset(String role) {
        if (role.length() != 1) return "independent_watch";
        int index = role.charAt(0) - '0';
        return index >= 0 && index < FALLBACK.length ? FALLBACK[index] : "independent_watch";
    }

    List<UnitPresets.Preset> roster(String faction) {
        List<UnitPresets.Preset> result = new ArrayList<>();
        List<UnitPresets.Preset> sourceUnits = UnitPresets.pool(source, true);
        for (int i = 0; i < ROLES.length; i++) {
            UnitPresets.Preset fallback = UnitPresets.get(FALLBACK[i]);
            if (fallback == null) continue;
            UnitPresets.Preset template = fallback;
            for (UnitPresets.Preset candidate : sourceUnits) {
                if (i == 0 && "rifleman".equals(candidate.classification) && candidate.tier <= 2
                        || (i == 2 && "support".equals(candidate.behavior) || i == 3 && "marksman".equals(candidate.behavior))
                            && candidate.rank == 0
                        || i == 5 && candidate.rank > 0) {
                    template = candidate;
                    break;
                }
            }
            UnitPresets.Preset preset = UnitPresets.copy(template);
            preset.id = faction + "." + i;
            preset.faction = faction;
            preset.name = SiteNames.fallback(ROLES[i]);
            preset.minimumReputation = null;
            preset.requiredRelation = 0;
            preset.allegianceRequired = false;
            preset.recruitable = true;
            if (i == 6) preset.classification = "crew";
            if (i == 1 || i == 6) preset.tier = 1;
            if (i < weapons.length && !weapons[i].isEmpty()) {
                String weapon = "HandmadeGuns:" + weapons[i];
                if (UnitPresets.Preset.item(weapon) != null) preset.primary = weapon;
            }
            if (preset.previewWeapon() != null) result.add(preset);
        }
        return result;
    }

    String[] equipment(String faction) {
        Set<String> result = new LinkedHashSet<>();
        for (UnitPresets.Preset preset : UnitPresets.pool(faction, false)) {
            ItemStack weapon = preset.previewWeapon();
            if (weapon == null) continue;
            result.add(String.valueOf(Item.itemRegistry.getNameForObject(weapon.getItem())));
            for (ItemStack magazine : WeaponCatalog.compatibleMagazines(String.valueOf(Item.itemRegistry.getNameForObject(weapon.getItem())), preset.primaryPools)) {
                result.add(String.valueOf(Item.itemRegistry.getNameForObject(magazine.getItem())));
            }
        }
        return result.toArray(new String[0]);
    }

    NBTTagCompound preview() {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Id", name());
        row.setString("Name", label);
        NBTTagList roles = new NBTTagList();
        for (UnitPresets.Preset preset : roster("preview")) {
            ItemStack item = preset.previewWeapon();
            NBTTagCompound role = new NBTTagCompound();
            role.setString("Role", preset.name);
            role.setTag("Item", item.writeToNBT(new NBTTagCompound()));
            roles.appendTag(role);
        }
        row.setTag("Roles", roles);
        MilitaryVehicles.equipmentSummary(this, row);
        return row;
    }
}
