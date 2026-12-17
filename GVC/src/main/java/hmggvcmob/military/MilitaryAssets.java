package hmggvcmob.military;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Read-only view of the account's persisted vehicles and crew assignments. */
final class MilitaryAssets {
    private MilitaryAssets() {}

    static NBTTagCompound vehicles(MilitaryEconomy economy, MilitaryEconomy.Account account, int offset, int count) {
        List<MilitaryEconomy.OwnedHull> hulls = economy.ownedHulls(account.owner);
        int start = Math.max(0, Math.min(offset, hulls.size() - count));
        int end = Math.min(hulls.size(), start + count);
        Map<UUID, List<MilitaryEconomy.Personnel>> crews = new LinkedHashMap<>();
        for (int i = start; i < end; i++) crews.put(hulls.get(i).id, new ArrayList<>());
        for (MilitaryEconomy.Personnel person : account.roster.values()) {
            if (!person.active() || person.vehicle == null) continue;
            List<MilitaryEconomy.Personnel> crew = crews.get(person.vehicle);
            if (crew != null) crew.add(person);
        }
        NBTTagList rows = new NBTTagList();
        for (int i = start; i < end; i++) {
            MilitaryEconomy.OwnedHull hull = hulls.get(i);
            NBTTagCompound row = hull.write();
            row.removeTag("Owner");
            row.setBoolean("Loaded", !hull.destroyed && MilitaryVehicles.loadedHull(hull.dimension, hull.id));
            List<MilitaryEconomy.Personnel> crew = crews.get(hull.id);
            crew.sort(Comparator.comparingInt(person -> person.seat));
            NBTTagList assignments = new NBTTagList();
            for (MilitaryEconomy.Personnel person : crew) {
                NBTTagCompound assignment = new NBTTagCompound();
                assignment.setString("Name", person.name);
                assignment.setString("Assignment", person.assignment);
                assignment.setInteger("Seat", person.seat);
                assignment.setBoolean("Passenger", person.passenger);
                assignment.setBoolean("Loaded", economy.deployed(person) != null);
                assignments.appendTag(assignment);
            }
            row.setTag("CrewMembers", assignments);
            rows.appendTag(row);
        }
        NBTTagCompound page = new NBTTagCompound();
        page.setInteger("Total", hulls.size());
        page.setTag("Rows", rows);
        return page;
    }
}
