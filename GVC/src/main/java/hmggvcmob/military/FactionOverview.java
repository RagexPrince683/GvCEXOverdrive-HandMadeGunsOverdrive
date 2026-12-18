package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Player-facing views of the same definitions used by recruitment, commerce and the atlas. */
final class FactionOverview {
    private static final int ATLAS_REACH = 1024;

    private FactionOverview() {}

    static void send(EntityPlayerMP player, String faction) {
        NBTTagCompound packet = new NBTTagCompound();
        if (faction.isEmpty()) {
            MilitaryRelations.writeFactions(packet, player.getUniqueID());
        } else {
            packet.setString("Faction", faction);
            if (!MilitaryRelations.available(faction) || MilitaryRelations.INDEPENDENT.equals(faction)) {
                packet.setBoolean("Unavailable", true);
            } else {
                writeUnits(packet, player, faction);
                MilitaryVehicles.writeFactionCatalog(packet, player, faction);
                writeSettlements(packet, player, faction);
            }
        }
        MilitaryNetwork.send(player, MilitaryNetwork.FACTION_OVERVIEW_WINDOW, packet);
    }

    private static void writeUnits(NBTTagCompound packet, EntityPlayerMP player, String faction) {
        List<UnitPresets.Preset> normallyRecruitable = UnitPresets.pool(faction, false);
        Set<UnitPresets.Preset> recruitment = new HashSet<>(normallyRecruitable);
        Set<UnitPresets.Preset> reinforcement = new HashSet<>(UnitPresets.pool(faction, true));
        NBTTagList units = new NBTTagList();
        for (UnitPresets.Preset preset : UnitPresets.all()) {
            if (!faction.equals(preset.faction) || !recruitment.contains(preset) && !reinforcement.contains(preset)) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Name", preset.name);
            row.setString("Description", preset.description);
            row.setString("Classification", preset.classification);
            row.setString("Role", preset.behavior);
            row.setInteger("Tier", preset.tier);
            row.setInteger("Rank", preset.rank);
            row.setInteger("Skill", preset.skillTier);
            boolean offered = recruitment.contains(preset) && MilitaryConfig.recruitment;
            row.setBoolean("Recruitable", offered);
            if (offered) {
                row.setInteger("Required", MilitaryRelations.requirement(preset));
                row.setBoolean("Allegiance", preset.allegianceRequired);
                row.setInteger("Price", MilitaryRecruitment.price(player.getUniqueID(), preset));
                row.setString("Restriction", MilitaryRecruitment.lock(player, preset));
            }
            NBTTagList equipment = new NBTTagList();
            addItem(equipment, preset.previewWeapon());
            addItem(equipment, preset.secondary(new Random(preset.id.hashCode())));
            if (preset.equipment != null) for (String id : preset.equipment) addItem(equipment, UnitPresets.Preset.item(id));
            row.setTag("Equipment", equipment);
            units.appendTag(row);
        }
        packet.setTag("Units", units);
    }

    private static void addItem(NBTTagList equipment, ItemStack stack) {
        if (stack != null) equipment.appendTag(stack.writeToNBT(new NBTTagCompound()));
    }

    private static void writeSettlements(NBTTagCompound packet, EntityPlayerMP player, String faction) {
        int x = MathHelper.floor_double(player.posX), z = MathHelper.floor_double(player.posZ);
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        List<Occupation> posts = WorldSavedData_Flag.get(player.worldObj).inBounds(x - ATLAS_REACH, z - ATLAS_REACH,
                x + ATLAS_REACH, z + ATLAS_REACH);
        posts.removeIf(post -> !post.occupied() || !faction.equals(post.faction()) || !TerritoryAtlas.visible(player, account, post));
        posts.sort(Comparator.<Occupation>comparingDouble(post -> Math.hypot(post.flagPos[0] - x, post.flagPos[2] - z))
                .thenComparing(post -> post.id));
        packet.setInteger("SiteCount", posts.size());
        NBTTagList sites = new NBTTagList();
        for (int i = 0; i < Math.min(12, posts.size()); i++) {
            Occupation post = posts.get(i);
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Type", post.type);
            row.setString("SiteName", post.displayName());
            row.setString("Category", post.category().name());
            row.setInteger("X", post.flagPos[0]);
            row.setInteger("Z", post.flagPos[2]);
            row.setInteger("Color", MilitaryRelations.color(faction));
            row.setBoolean("Contested", post.attacked);
            if (MilitaryRegions.enabled(player.worldObj)) {
                MilitaryRegions.Sovereignty regional = MilitaryRegions.sovereignty(player.worldObj, post.flagPos[0], post.flagPos[2]);
                TerritoryAtlas.describeRegion(player, account, regional, row);
                row.setBoolean("RegionalHub", regional.hub == post);
            }
            sites.appendTag(row);
        }
        packet.setTag("Sites", sites);
    }
}
