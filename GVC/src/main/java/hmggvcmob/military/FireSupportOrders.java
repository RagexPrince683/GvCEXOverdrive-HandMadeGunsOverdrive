package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A manual position order belongs to one staffed vehicle and survives chunk unloads. */
final class FireSupportOrders {
    private static final String TAG = "GvcoFireSupport";
    private static final int PAGE_SIZE = 3;

    private FireSupportOrders() {}

    private static Map<UUID, Entity> select(EntityPlayerMP player, MilitaryEconomy.Account account, String selection) {
        Map<UUID, Entity> result = new LinkedHashMap<>();
        UUID id = MilitaryEconomy.parseUuid(selection);
        boolean all = MilitaryGroups.ALL.equals(selection), ungrouped = MilitaryGroups.UNGROUPED.equals(selection);
        MilitaryGroups.Group group = account.groups.get(id);
        if (!all && !ungrouped && id == null) return result;
        Map<UUID, Boolean> allowed = new LinkedHashMap<>();
        MilitaryEconomy economy = MilitaryEconomy.get();
        for (MilitaryEconomy.Personnel member : account.roster.values()) {
            if (!member.active()) continue;
            MilitaryGroups.Group assigned = account.groups.get(member.group);
            if (group != null && assigned != group || ungrouped && assigned != null) continue;
            EntityMilitaryUnit unit = economy.loaded(member.id);
            if (!ArmyOrders.eligible(player, unit)
                    || !allowed.computeIfAbsent(member.group, key -> ArmyOrders.permitsGroup(player, account, assigned))) continue;
            Entity vehicle = MilitaryVehicles.supportVehicle(unit, player.getUniqueID());
            if (vehicle == null || !all && !ungrouped && group == null && !vehicle.getUniqueID().equals(id)) continue;
            result.putIfAbsent(vehicle.getUniqueID(), vehicle);
        }
        return result;
    }

    static void menu(EntityPlayerMP player, MilitaryEconomy.Account account, String selection, int requestedPage) {
        List<Entity> vehicles = new ArrayList<>(select(player, account, selection).values());
        NBTTagCompound snapshot = new NBTTagCompound();
        snapshot.setString("Selection", selection);
        snapshot.setBoolean("Enabled", MilitaryVehicles.fireSupportEnabled());
        Vec3 point = ArmyOrders.supportPoint(player);
        snapshot.setBoolean("Position", point != null);
        if (point != null) writePoint(snapshot, point);
        int pages = Math.max(1, (vehicles.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(requestedPage, pages - 1);
        snapshot.setInteger("Page", page);
        snapshot.setInteger("RequestedPage", requestedPage);
        snapshot.setInteger("Pages", pages);
        snapshot.setInteger("Count", vehicles.size());
        NBTTagList rows = new NBTTagList();
        boolean ready = false, pending = false;
        UUID owner = player.getUniqueID();
        String ownerId = owner.toString();
        for (int i = 0; i < vehicles.size(); i++) {
            Entity vehicle = vehicles.get(i);
            NBTTagCompound order = order(vehicle);
            boolean hasOrder = order != null && order.getString("Owner").equals(ownerId);
            pending |= hasOrder && active(order);
            boolean visible = i >= page * PAGE_SIZE && i < (page + 1) * PAGE_SIZE;
            if (!visible && ready) continue;
            String[] equipment = MilitaryVehicles.supportEquipment(vehicle, owner);
            ready |= "ready".equals(equipment[0]);
            if (!visible) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", vehicle.getUniqueID().toString());
            row.setString("Name", equipment[1]);
            row.setInteger("CrewX", MathHelper.floor_double(vehicle.posX));
            row.setInteger("CrewZ", MathHelper.floor_double(vehicle.posZ));
            row.setString("Equipment", equipment[0]);
            row.setString("Weapon", equipment[2]);
            row.setString("Magazine", equipment[3]);
            row.setString("Reserve", equipment[4]);
            if (hasOrder) {
                row.setString("State", order.getString("State"));
                row.setBoolean("Active", order.getBoolean("Active"));
                row.setBoolean("Ordered", true);
                writePoint(row, Vec3.createVectorHelper(order.getDouble("X"), order.getDouble("Y"), order.getDouble("Z")));
            }
            rows.appendTag(row);
        }
        snapshot.setBoolean("Ready", ready);
        snapshot.setBoolean("Pending", pending);
        snapshot.setTag("Crews", rows);
        MilitaryNetwork.send(player, MilitaryNetwork.COMMAND_SUPPORT_WINDOW, snapshot);
    }

    static void issue(EntityPlayerMP player, MilitaryEconomy.Account account, ArmyOrders.Order command, String selection) {
        boolean cancel = command == ArmyOrders.Order.CANCEL_SUPPORT;
        if (!cancel && !MilitaryVehicles.fireSupportEnabled()) {
            chat(player, "disabled");
            return;
        }
        Map<UUID, Entity> vehicles = select(player, account, selection);
        if (vehicles.isEmpty()) {
            chat(player, "no_crew");
            return;
        }
        Vec3 point = cancel ? null : ArmyOrders.supportPoint(player);
        if (!cancel && point == null) {
            chat(player, "no_position");
            return;
        }
        int accepted = 0;
        String rejected = cancel ? "no_order" : "no_operator";
        for (Entity vehicle : vehicles.values()) {
            if (cancel) {
                if (cancel(vehicle, player.getUniqueID())) accepted++;
                continue;
            }
            String[] equipment = MilitaryVehicles.supportEquipment(vehicle, player.getUniqueID());
            PlatoonOBJ squad = MilitaryVehicles.assignedSquad(vehicle);
            if (squad == null || !"ready".equals(equipment[0])) {
                rejected = squad == null ? "no_operator" : equipment[0];
                continue;
            }
            NBTTagCompound order = new NBTTagCompound();
            order.setString("Owner", player.getUniqueID().toString());
            order.setString("Squad", squad.id().toString());
            order.setString("Name", equipment[1]);
            order.setBoolean("Active", true);
            order.setString("State", squad.ceasesFire() ? "cease_fire" : "queued");
            writePoint(order, point);
            vehicle.getEntityData().setTag(TAG, order);
            accepted++;
        }
        if (accepted == 0) chat(player, rejected);
        else {
            player.addChatComponentMessage(new ChatComponentTranslation("gvc.army.support." + (cancel ? "cancelled_count" : "queued_count"),
                    accepted, vehicles.size()));
            if (point != null) ArmyOrders.marker(player, command, point);
        }
    }

    static NBTTagCompound order(Entity vehicle) {
        NBTTagCompound data = vehicle.getEntityData();
        return data.hasKey(TAG, 10) ? data.getCompoundTag(TAG) : null;
    }

    static boolean cancel(Entity vehicle, UUID owner) {
        NBTTagCompound order = order(vehicle);
        if (order == null || !order.getBoolean("Active")
                || owner != null && !order.getString("Owner").equals(owner.toString())) return false;
        order.setString("State", "cancelled");
        order.setBoolean("Active", false);
        return true;
    }

    static boolean active(NBTTagCompound order) {
        return order != null && order.getBoolean("Active");
    }

    static boolean belongs(NBTTagCompound order, UUID owner, PlatoonOBJ squad) {
        return owner != null && squad != null && order.getString("Owner").equals(owner.toString())
                && order.getString("Squad").equals(squad.id().toString());
    }

    static boolean update(Entity vehicle, NBTTagCompound order, Entity[] stations, UUID owner, PlatoonOBJ squad,
                          boolean withdrawing) {
        if (!belongs(order, owner, squad) || !MilitaryVehicles.supportOwner(vehicle, owner)) {
            cancel(vehicle, null);
            return false;
        }
        if (!MilitaryVehicles.fireSupportEnabled()) {
            order.setString("State", "disabled");
            return false;
        }
        if (withdrawing || squad.ceasesFire()) {
            order.setString("State", withdrawing ? "withdrawing" : "cease_fire");
            return false;
        }
        if (Math.hypot(vehicle.motionX, vehicle.motionZ) > .045) {
            order.setString("State", "stopping");
            return false;
        }
        String result = MilitaryVehicles.operateIndirectAt(vehicle, stations, order.getDouble("X"),
                order.getDouble("Y") + .05, order.getDouble("Z"));
        String state;
        boolean terminal = false;
        if (result.startsWith("fired ")) { state = "completed"; terminal = true; }
        else if (result.startsWith("aiming ")) state = "aiming";
        else if (result.startsWith("reloading ")) state = "reloading";
        else if (result.startsWith("cooldown ")) state = "cooldown";
        else if (result.equals("target unavailable")) state = "target_unloaded";
        else if (result.equals("no NPC operator")) state = "no_operator";
        else {
            terminal = true;
            if (result.startsWith("outside yaw ")) state = "yaw";
            else if (result.startsWith("outside pitch ")) state = "pitch";
            else if (result.startsWith("out of range ")) state = "range";
            else if (result.startsWith("no arc ")) state = "no_arc";
            else if (result.startsWith("empty ")) state = "empty";
            else if (result.startsWith("native trigger rejected ")) state = "trigger";
            else if (result.equals("no compatible loaded weapon")) state = "unsupported";
            else state = "unavailable";
        }
        order.setString("State", state);
        if (terminal) {
            order.setBoolean("Active", false);
            EntityPlayer player = vehicle.worldObj.func_152378_a(owner);
            if (player != null) player.addChatComponentMessage(new ChatComponentTranslation("gvc.army.support.notice",
                    order.getString("Name"), new ChatComponentTranslation("gvc.army.support.state." + state)));
        }
        return "completed".equals(state);
    }

    private static void writePoint(NBTTagCompound tag, Vec3 point) {
        tag.setDouble("X", point.xCoord);
        tag.setDouble("Y", point.yCoord);
        tag.setDouble("Z", point.zCoord);
    }

    private static void chat(EntityPlayerMP player, String state) {
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.army.support.state." + state));
    }
}
