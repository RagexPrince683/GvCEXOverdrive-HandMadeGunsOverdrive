
package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class MilitaryCommand extends CommandBase {
    private final boolean admin;

    MilitaryCommand(boolean admin) {
        this.admin = admin;
    }

    @Override public String getCommandName() { return admin ? "militaryadmin" : "military"; }
    @Override public int getRequiredPermissionLevel() { return admin ? 2 : 0; }
    @Override public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return !admin && sender instanceof EntityPlayerMP || super.canCommandSenderUseCommand(sender);
    }
    @Override public String getCommandUsage(ICommandSender sender) { return "gvc.military.command." + (admin ? "admin" : "player"); }

    @Override
    public void processCommand(ICommandSender sender, String[] arguments) {
        if (arguments.length == 0 && !admin) {
            MilitaryNetwork.open(getCommandSenderAsPlayer(sender));
            return;
        }
        if (arguments.length == 0) throw new WrongUsageException(getCommandUsage(sender));
        if (admin) {
            administer(sender, arguments);
            return;
        }
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        switch (arguments[0]) {
            case "charter":
                if (arguments.length >= 4) {
                    String first = arguments[1], second = arguments[2];
                    String name = String.join(" ", java.util.Arrays.copyOfRange(arguments, 3, arguments.length));
                    if (!first.matches("[0-9a-fA-F]{6}") || !second.matches("[0-9a-fA-F]{6}")
                            || name.length() > 32 || name.indexOf(167) >= 0) {
                        throw new WrongUsageException("gvc.military.command.charter");
                    }
                    MilitaryEconomy economy = MilitaryEconomy.get();
                    MilitaryEconomy.Account account = economy.account(player.getUniqueID());
                    account.charterName = name;
                    account.charterColor = Integer.parseInt(first, 16);
                    account.charterAccent = Integer.parseInt(second, 16);
                    economy.changed(account);
                    reply(player, "charter_updated");
                    return;
                }
                throw new WrongUsageException("gvc.military.command.charter");
            case "manual":
                if (arguments.length == 1) {
                    MilitaryNetwork.send(player, MilitaryNetwork.MANUAL_WINDOW, new net.minecraft.nbt.NBTTagCompound());
                    return;
                }
                break;
            case "hire":
                if (arguments.length == 3) {
                    reply(player, MilitaryRecruitment.hire(player, parseInt(sender, arguments[1]), arguments[2]));
                    return;
                }
                break;
            case "crew":
                if (arguments.length == 3 && ("board".equals(arguments[1]) || "assign".equals(arguments[1]))) {
                    Entity vehicle = MilitaryVehicles.lookedAt(player);
                    if (vehicle == null) reply(player, "crew_target");
                    else if ("assign".equals(arguments[1])) reply(player,
                            MilitaryVehicles.assign(vehicle, player, uuid(arguments[2])) ? "crew_assigned_ok" : "crew_unavailable");
                    else reply(player, MilitaryVehicles.board(player, vehicle, uuid(arguments[2])) > 0 ? "crew_boarded" : "crew_unavailable");
                    return;
                }
                if (arguments.length == 2) {
                    if ("dismount".equals(arguments[1]) || "unload".equals(arguments[1])) {
                        Entity vehicle = MilitaryVehicles.lookedAt(player);
                        boolean passengers = "unload".equals(arguments[1]);
                        reply(player, vehicle == null ? "crew_target" : MilitaryVehicles.dismount(vehicle,
                                player.getUniqueID(), false, passengers) > 0
                                ? (passengers ? "crew_unloaded" : "crew_dismounted") : "crew_unavailable");
                    } else if ("capture".equals(arguments[1]) || "release".equals(arguments[1])) {
                        Entity vehicle = MilitaryVehicles.lookedAt(player);
                        reply(player, vehicle == null ? "crew_target" : MilitaryVehicles.capture(vehicle, player, "release".equals(arguments[1])));
                    } else reply(player, MilitaryVehicles.hire(player, arguments[1]));
                    return;
                }
                if (arguments.length == 1) {
                    Entity vehicle = MilitaryVehicles.lookedAt(player);
                    if (vehicle == null) reply(player, "crew_target");
                    else player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.crew.category", MilitaryVehicles.inspect(vehicle)));
                    return;
                }
                break;
            case "assign":
                if (arguments.length == 3) {
                    reply(player, MilitaryRecruitment.assign(player, uuid(arguments[1]), uuid(arguments[2])) ? "assigned" : "assign_failed");
                    return;
                }
                break;
            case "roster":
                roster(player, arguments.length > 1 ? parseIntBounded(sender, arguments[1], 1, 100) - 1 : 0);
                return;
            case "order":
                if (arguments.length >= 2 && arguments.length <= 3) {
                    order(player, arguments[1], arguments.length == 3 ? arguments[2] : "");
                    return;
                }
                break;
            case "relation":
                for (String faction : MilitaryRelations.factions()) sender.addChatMessage(new ChatComponentTranslation(
                        "gvc.military.command.relation", MilitaryRelations.displayName(faction), MilitaryRelations.reputation(player.getUniqueID(), faction)));
                return;
            default:
                break;
        }
        throw new WrongUsageException(getCommandUsage(sender));
    }

    private void administer(ICommandSender sender, String[] arguments) {
        if (arguments[0].equals("crew")) {
            administerCrew(getCommandSenderAsPlayer(sender), arguments);
            return;
        }
        if (arguments[0].equals("structure")) {
            structure(sender, arguments);
            return;
        }
        if (arguments[0].equals("balance") && (arguments.length == 2 || arguments.length == 3)) {
            UUID target = playerId(sender, arguments[1]);
            if (arguments.length == 3) {
                long delta;
                try { delta = Long.parseLong(arguments[2]); }
                catch (NumberFormatException invalid) { throw new WrongUsageException(getCommandUsage(sender)); }
                if (!MilitaryEconomy.adjustBalance(target, delta)) {
                    reply(sender, "overflow");
                    return;
                }
            }
            sender.addChatMessage(new ChatComponentTranslation("gvc.military.command.balance", arguments[1], MilitaryEconomy.balance(target)));
            return;
        }
        if (arguments[0].equals("relation") && arguments.length == 4 && MilitaryRelations.isFaction(arguments[2])) {
            int score = parseIntBounded(sender, arguments[3], MilitaryRelations.MIN_REPUTATION, MilitaryRelations.MAX_REPUTATION);
            MilitaryRelations.setReputation(playerId(sender, arguments[1]), arguments[2], score);
            sender.addChatMessage(new ChatComponentTranslation("gvc.military.command.relation", arguments[2], MilitaryRelations.reputation(playerId(sender, arguments[1]), arguments[2])));
            return;
        }
        if (arguments[0].equals("occupy") && arguments.length >= 2 && arguments.length <= 3 && MilitaryRelations.isFaction(arguments[1])) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            TileEntityFlag flag = TileEntityFlag.findNearest(player.worldObj, player.posX, player.posY, player.posZ, 32, false,
                    tile -> tile.occupation() != null && !tile.campObj.isRaidType);
            if (flag == null) reply(sender, "no_post");
            else {
                TerritoryCapture.transfer(player.worldObj, flag.occupation(), arguments[1],
                        arguments.length == 3 ? playerId(sender, arguments[2]) : null);
                reply(sender, "occupied");
            }
            return;
        }
        throw new WrongUsageException(getCommandUsage(sender));
    }

    private void administerCrew(EntityPlayerMP player, String[] args) {
        if (args.length < 2) throw new WrongUsageException("gvc.military.crew.admin");
        String action = args[1];
        int length;
        switch (action) {
            case "spawn": length = 4; break;
            case "faction": length = 3; break;
            case "hired": length = args.length == 3 ? 3 : 2; break;
            case "friendly": case "hostile": case "station": case "dismount": case "debug": length = 2; break;
            default: throw new WrongUsageException("gvc.military.crew.admin");
        }
        if (args.length != length) throw new WrongUsageException("gvc.military.crew.admin");
        if (!"debug".equals(action) && !"dismount".equals(action) && !MilitaryVehicles.canDeployAdminCrew()) {
            reply(player, "crew_admin_needs_mcho");
            return;
        }
        if ("spawn".equals(action)) {
            String faction = args[2].toLowerCase(Locale.ROOT);
            UnitPresets.Preset preset = requireCrewPreset(faction);
            String category = args[3].toLowerCase(Locale.ROOT);
            String vehicleId = MilitaryVehicles.adminVehicleId(faction, category, player.worldObj.rand);
            if (vehicleId.isEmpty() || "civilian".equals(category)) {
                throw new CommandException("gvc.military.crew.no_roster_vehicle", MilitaryRelations.displayName(faction), category);
            }
            replyStaffed(player, preset, MilitaryVehicles.spawnAdminCrew(player, vehicleId, preset), "crew_spawn_blocked");
            return;
        }

        Entity vehicle = MilitaryVehicles.lookedAt(player);
        if (vehicle == null) {
            reply(player, "crew_target");
            return;
        }
        String faction;
        UUID owner = null;
        switch (action) {
            case "debug":
                player.addChatMessage(MilitaryVehicles.debug(vehicle));
                return;
            case "dismount":
                reply(player, MilitaryVehicles.dismount(vehicle, player.getUniqueID(), true, false) > 0
                        ? "crew_dismounted" : "crew_unavailable");
                return;
            case "station":
                boolean stationed = MilitaryVehicles.stationAdminCrew(vehicle);
                reply(player, stationed ? "crew_stationed" : "crew_unavailable");
                if (stationed) reportCrewControls(player);
                return;
            case "hostile": faction = MilitaryRelations.CINDER; break;
            case "friendly": faction = "maritime"; break;
            case "hired":
                faction = "free_company";
                owner = args.length == 3 ? playerId(player, args[2]) : player.getUniqueID();
                break;
            default: faction = args[2].toLowerCase(Locale.ROOT);
        }
        UnitPresets.Preset preset = requireCrewPreset(faction);
        replyStaffed(player, preset, MilitaryVehicles.staffAdmin(vehicle, preset, owner), "crew_unavailable");
    }

    private static UnitPresets.Preset requireCrewPreset(String faction) {
        UnitPresets.Preset preset = MilitaryVehicles.adminCrewPreset(faction);
        if (preset == null) throw new CommandException("gvc.military.crew.no_faction_preset", MilitaryRelations.displayName(faction));
        return preset;
    }

    private static void replyStaffed(EntityPlayerMP player, UnitPresets.Preset preset, int count, String failure) {
        if (count == 0) {
            reply(player, failure);
            return;
        }
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.crew.staffed", count,
                MilitaryRelations.displayName(preset.faction)));
        reportCrewControls(player);
    }

    private static void reportCrewControls(EntityPlayerMP player) {
        if (!MilitaryConfig.operateGroundVehicles) reply(player, "crew_controls_disabled");
    }

    private void structure(ICommandSender sender, String[] args) {
        if (args.length == 2 && "showcase".equals(args[1])
                && sender.getEntityWorld().getWorldInfo().getTerrainType() == net.minecraft.world.WorldType.FLAT) {
            sender.getEntityWorld().getGameRules().setOrCreateGameRule(MilitarySites.SHOWCASE_RULE, "true");
            sender.addChatMessage(new ChatComponentTranslation("gvc.military.structure.showcase"));
            return;
        }
        if (args.length < 5 || args.length > 6 || !("preview".equals(args[1]) || "live".equals(args[1]))) {
            throw new WrongUsageException("gvc.military.structure.command");
        }
        int x = parseIntBounded(sender, args[3], -29999871, 29999871);
        int z = parseIntBounded(sender, args[4], -29999871, 29999871);
        int rotation = args.length == 6 ? parseIntBounded(sender, args[5], 0, 3) : 0;
        boolean placed = MilitarySites.testPlacement(sender.getEntityWorld(), args[2], x, z, rotation, "preview".equals(args[1]));
        sender.addChatMessage(new ChatComponentTranslation("gvc.military.structure." + (placed ? "placed" : "rejected"), args[2], x, z));
    }

    private static void roster(EntityPlayerMP player, int page) {
        int index = 0;
        for (MilitaryEconomy.Personnel person : MilitaryEconomy.get().account(player.getUniqueID()).roster.values()) {
            if (!person.active()) continue;
            if (index >= page * 8 && index < (page + 1) * 8) {
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.unit", person.name, person.id.toString()));
            }
            index++;
        }
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.roster", page + 1, Math.max(1, (index + 7) / 8)));
    }

    private void order(EntityPlayerMP player, String name, String target) {
        ArmyOrders.Order order;
        try {
            order = ArmyOrders.Order.valueOf(name.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException invalid) {
            throw new WrongUsageException(getCommandUsage(player));
        }
        ArmyOrders.issue(player, order, target, false);
    }

    private static UUID uuid(String value) {
        UUID id = MilitaryEconomy.parseUuid(value);
        if (id == null) throw new WrongUsageException("gvc.military.command.invalid_id");
        return id;
    }

    private static UUID playerId(ICommandSender sender, String value) {
        UUID id = MilitaryEconomy.parseUuid(value);
        return id == null ? getPlayer(sender, value).getUniqueID() : id;
    }

    private static void reply(ICommandSender sender, String result) {
        if (result.equals("denied") && sender instanceof EntityPlayerMP) MilitaryRecruitment.refused((EntityPlayerMP)sender);
        else sender.addChatMessage(new ChatComponentTranslation("gvc.military.result." + result));
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, admin
                ? new String[]{"balance", "relation", "occupy", "structure", "crew"} : new String[]{"hire", "assign", "roster", "order", "relation", "manual", "crew"});
        if (args.length == 2 && "crew".equals(args[0])) {
            if (admin) return getListOfStringsMatchingLastWord(args, "faction", "spawn", "station", "hostile", "friendly", "hired", "dismount", "debug");
            List<String> options = new java.util.ArrayList<>(java.util.Arrays.asList(MilitaryVehicles.CREW_TYPES));
            java.util.Collections.addAll(options, "assign", "board", "unload", "dismount", "capture", "release");
            return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
        }
        if (admin && "crew".equals(args[0])) {
            if (args.length == 3 && ("faction".equals(args[1]) || "spawn".equals(args[1]))) {
                return getListOfStringsMatchingLastWord(args, MilitaryRelations.factions().stream()
                        .filter(MilitaryRelations::available).toArray(String[]::new));
            }
            if (args.length == 4 && "spawn".equals(args[1])) {
                return getListOfStringsMatchingLastWord(args, java.util.Arrays.stream(MilitaryVehicles.VEHICLE_TYPES)
                        .filter(type -> !GroundVehicleRoster.nonCombat(type) && !MilitaryVehicles.vehicleId(args[2], type).isEmpty())
                        .toArray(String[]::new));
            }
        }
        if (admin && args[0].equals("structure")) {
            if (args.length == 2) return getListOfStringsMatchingLastWord(args, "preview", "live", "showcase");
            if (args.length == 3) return getListOfStringsMatchingLastWord(args, MilitarySites.ids().toArray(new String[0]));
        }
        if (args.length == 2 && args[0].equals("order")) return getListOfStringsMatchingLastWord(args,
                "follow", "hold", "wait", "move", "regroup", "patrol", "defend", "attack", "garrison",
                "cease-fire", "fire-at-will", "line", "column", "loose", "double-column");
        if (args.length == 2 && args[0].equals("occupy") || args.length == 3 && admin && args[0].equals("relation")) {
            return getListOfStringsMatchingLastWord(args, MilitaryRelations.factions().toArray(new String[0]));
        }
        return null;
    }
}
