
package hmggvcmob.military;

import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatComponentText;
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
        if (admin) {
            if (!canCommandSenderUseCommand(sender)) throw new CommandException("commands.generic.permission");
            if (!MilitaryAdministration.execute(sender, arguments)) administer(sender, arguments);
            return;
        }
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        switch (arguments[0]) {
            case "transfer":
                MilitaryEconomy.get().transfers.command(player, arguments);
                return;
            case "charter":
            case "factions":
                FactionOffice.send(player, "", true);
                return;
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
                if ((arguments.length == 2 || arguments.length == 3) && "assets".equals(arguments[1])) {
                    int page = arguments.length == 3 ? parseIntBounded(sender, arguments[2], 1, 100) - 1 : 0;
                    rosterHulls(player, page);
                    return;
                }
                if (arguments.length == 4 && "hire".equals(arguments[1])) {
                    reply(player, MilitaryVehicles.hire(player, arguments[2], arguments[3]));
                    return;
                }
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
                if (arguments.length == 3) {
                    setFactionReputation(player, arguments[1], arguments[2]);
                    return;
                }
                if (arguments.length != 1) throw new WrongUsageException("gvc.military.command.relation_usage");
                for (String faction : MilitaryRelations.factions()) sender.addChatMessage(new ChatComponentTranslation(
                        "gvc.military.command.relation", MilitaryRelations.displayName(faction), MilitaryRelations.personalReputation(player.getUniqueID(), faction)));
                return;
            default:
                break;
        }
        throw new WrongUsageException(getCommandUsage(sender));
    }

    private static void setFactionReputation(EntityPlayerMP founder, String targetName, String value) {
        String faction = FactionOffice.founded(founder.getUniqueID());
        if (faction.isEmpty()) throw new CommandException("gvc.military.command.relation_founder");
        int score = parseIntBounded(founder, value, MilitaryRelations.MIN_REPUTATION, MilitaryRelations.MAX_REPUTATION);
        UUID target = MilitaryAdministration.player(founder, targetName);
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(target);
        if (account == null) throw new CommandException("commands.generic.player.notFound");
        if (MilitaryRelations.member(account, faction)) throw new CommandException("gvc.military.command.relation_member");
        MilitaryRelations.setReputation(target, faction, score);
        account.notices.remove(faction);
        account.noticeDetails.remove(faction);
        founder.addChatMessage(new ChatComponentTranslation("gvc.military.command.relation_set",
                account.knownName.isEmpty() ? targetName : account.knownName, score, MilitaryRelations.displayName(faction)));
    }

    private void administer(ICommandSender sender, String[] arguments) {
        if ("campaign".equals(arguments[0])) {
            CampaignDiagnostics.run(sender, arguments);
            return;
        }
        if ("region".equals(arguments[0]) && (arguments.length == 1 || arguments.length == 3)) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            int x = arguments.length == 1 ? net.minecraft.util.MathHelper.floor_double(player.posX) : parseInt(sender, arguments[1]);
            int z = arguments.length == 1 ? net.minecraft.util.MathHelper.floor_double(player.posZ) : parseInt(sender, arguments[2]);
            sender.addChatMessage(new ChatComponentText(RegionalForces.diagnostics(player.worldObj, x, z).toString()));
            return;
        }
        if ("economy".equals(arguments[0]) && (arguments.length == 2 || arguments.length == 3)) {
            UUID owner = MilitaryAdministration.player(sender, arguments[1]);
            if (MilitaryEconomy.get().findAccount(owner) == null) throw new CommandException("commands.generic.player.notFound");
            net.minecraft.nbt.NBTTagCompound report = new net.minecraft.nbt.NBTTagCompound();
            MilitaryEconomy.get().revenue.describe(owner, report);
            if (arguments.length == 3) {
                EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                Occupation site = "nearest".equals(arguments[2]) ? TerritoryCapture.nearbyPost(player)
                        : WorldSavedData_Flag.get(player.worldObj).byId(MilitaryEconomy.parseUuid(arguments[2]));
                if (site == null) throw new CommandException("gvc.military.result.no_post");
                report.setString("Site", site.id.toString());
                report.setString("Controller", TerritoryAtlas.powerName(site.faction(), site.owner));
                MilitaryEconomy.get().revenue.describe(owner, site, report);
            }
            sender.addChatMessage(new ChatComponentText(report.toString()));
            return;
        }
        if (arguments[0].equals("persistence") && arguments.length == 2) {
            UUID owner = playerId(sender, arguments[1]);
            sender.addChatMessage(new ChatComponentText(MilitaryEconomy.get().persistenceSummary(owner)));
            return;
        }
        if (arguments[0].equals("crew")) {
            administerCrew(getCommandSenderAsPlayer(sender), arguments);
            return;
        }
        if (arguments[0].equals("siege")) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            if (arguments.length < 2 || arguments.length > 3) throw new WrongUsageException("gvc.military.siege.command");
            WorldSavedData_Flag data = WorldSavedData_Flag.get(player.worldObj);
            Occupation post = arguments.length == 3 ? data.byId(uuid(arguments[2])) : TerritoryCapture.nearbyPost(player);
            if (post == null) {
                reply(player, "no_post");
                return;
            }
            if ("dispatch".equals(arguments[1]) && MilitaryConfig.diagnostics && post.attacked) {
                post.siege.dispatchAt = player.worldObj.getTotalWorldTime();
                data.markDirty();
            } else if (!"inspect".equals(arguments[1])) throw new WrongUsageException("gvc.military.siege.command");
            net.minecraft.nbt.NBTTagCompound row = new net.minecraft.nbt.NBTTagCompound();
            TerritoryCapture.describe(player, post, row);
            player.addChatMessage(new ChatComponentText(post.id + " | " + post.faction() + " <- " + post.attackingFaction
                    + " | " + post.siege.phase + " " + row.getInteger("Progress") + "% | " + post.siege.block));
            player.addChatMessage(new ChatComponentText("Standing " + post.siege.standing + " | Reinforcing " + post.siege.reinforcement
                    + " | Tracked " + post.siege.defenders.size() + " | Reserves " + row.getInteger("ReserveWaves")
                    + "/" + post.siege.capacity(post) + " | Deployed " + post.siege.deployed + " | Failed dispatches " + post.siege.failures));
            player.addChatMessage(new ChatComponentText("Recovery ticks " + row.getInteger("RecoveryTicks")
                    + " | Occupation pending " + (post.siege.phase == SiegeState.Phase.SECURING)
                    + " | Routine replacements suppressed " + (post.attacked || player.worldObj.getTotalWorldTime() < post.siege.quietUntil)));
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
            sender.addChatMessage(new ChatComponentTranslation("gvc.military.command.relation", arguments[2], MilitaryRelations.personalReputation(playerId(sender, arguments[1]), arguments[2])));
            return;
        }
        if (arguments[0].equals("occupy") && arguments.length >= 2 && arguments.length <= 3 && MilitaryRelations.isFaction(arguments[1])) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            TileEntityFlag flag = TileEntityFlag.findNearest(player.worldObj, player.posX, player.posY, player.posZ, 32, false,
                    tile -> tile.occupation() != null && !tile.campObj.isRaidType);
            if (flag == null) reply(sender, "no_post");
            else {
                UUID owner = arguments.length == 3 ? playerId(sender, arguments[2]) : null;
                if (MilitaryRelations.INDEPENDENT.equals(arguments[1]) && owner == null)
                    throw new WrongUsageException("Use /militaryadmin occupy independent <player> for a personal holding.");
                MilitaryAdministration.changeOwner(sender, player.worldObj, flag.occupation(), arguments[1], owner);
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
        if (args.length >= 2 && "debug".equals(args[1])) {
            if (args.length > 4) throw new WrongUsageException("gvc.military.structure.debug");
            debugSettlement(getCommandSenderAsPlayer(sender), args);
            return;
        }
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

    private void debugSettlement(EntityPlayerMP player, String[] args) {
        WorldSavedData_Flag data = WorldSavedData_Flag.get(player.worldObj);
        List<Occupation> local = data.settlementsAt(player.posX, player.posY, player.posZ);
        Occupation current = local.isEmpty() ? null : local.get(0);
        Occupation post = args.length >= 3 ? MilitaryAdministration.settlement(player, args[2]) : current;
        player.addChatMessage(new ChatComponentText("Dimension " + player.dimension + " | Registered " + data.size()
                + " | Unresolved " + data.unresolvedCount() + " | Revision " + data.territorialRevision()));
        player.addChatMessage(new ChatComponentText("Here: " + (current == null ? "outside registered footprints" : current.id)
                + " | Containing records: " + local.size()));
        if (post == null) {
            if (args.length >= 3) player.addChatMessage(new ChatComponentText("That ID is absent from this dimension."));
            return;
        }
        player.addChatMessage(new ChatComponentText(post.id + " | " + post.category() + " | " + post.type + "/" + post.archetype()
                + " | source=" + post.registrationSource()));
        player.addChatMessage(new ChatComponentText("Origin=" + post.civilization() + " | controller=" + post.faction()
                + " | owner=" + post.owner + " | state=" + (post.attacked ? Occupation.State.CONTESTED : post.state)));
        int[] p = post.flagPos;
        int components = post.bounds().size();
        if (args.length == 4 && components == 0) throw new CommandException("The settlement has no registered bounds.");
        String bounds = "none";
        if (components > 0) {
            int component = args.length == 4 ? parseIntBounded(player, args[3], 1, components) - 1 : 0;
            bounds = (component + 1) + "/" + components + " " + post.bounds().get(component);
        }
        player.addChatMessage(new ChatComponentText("Anchor=" + p[0] + "," + p[1] + "," + p[2] + " | Bounds " + bounds));
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        net.minecraft.nbt.NBTTagCompound row = new net.minecraft.nbt.NBTTagCompound();
        TerritoryCapture.describe(player, post, row);
        SettlementTravel.describe(row, player, account, post, MilitaryEconomy.now(), false);
        player.addChatMessage(new ChatComponentText("Capture=" + post.capturable() + " (" + row.getString("CaptureReason")
                + ") | Travel=" + post.travelDestination() + " (" + row.getString("Travel") + ")"));
        net.minecraft.nbt.NBTTagCompound last = account.lastAtlas;
        player.addChatMessage(new ChatComponentText("Last atlas: " + (last == null ? "not sent" : "dimension "
                + last.getInteger("Dimension") + " | revision " + last.getLong("SettlementRevision")
                + " | current " + last.getString("CurrentSettlement") + " | row "
                + (sent(last.getTagList("NearbySettlements", 10), post.id) ? "nearby"
                : sent(last.getTagList("Landmarks", 10), post.id) ? "charted" : "absent"))));
    }

    private static boolean sent(net.minecraft.nbt.NBTTagList rows, UUID id) {
        String key = id.toString();
        for (int i = 0; i < rows.tagCount(); i++) if (key.equals(rows.getCompoundTagAt(i).getString("Id"))) return true;
        return false;
    }

    private static void roster(EntityPlayerMP player, int page) {
        int index = 0;
        MilitaryEconomy economy = MilitaryEconomy.get();
        for (MilitaryEconomy.Personnel person : economy.account(player.getUniqueID()).roster.values()) {
            if (index >= page * 8 && index < (page + 1) * 8) {
                String status = person.active() ? economy.deployed(person) != null ? "deployed"
                        : person.missing ? "missing_personnel" : "unloaded_personnel"
                        : "casualty".equals(person.state) ? "fallen" : "deserted".equals(person.state) ? "deserted" : "invalid_record";
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.asset", person.name, person.id.toString(),
                        new ChatComponentTranslation("gvc.military.gui." + status),
                        person.located ? assetLocation(person.x, person.y, person.z, person.dimension)
                                : new ChatComponentTranslation("gvc.military.gui.unknown_location")));
            }
            index++;
        }
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.roster", page + 1, Math.max(1, (index + 7) / 8)));
    }

    private static void rosterHulls(EntityPlayerMP player, int page) {
        List<MilitaryEconomy.OwnedHull> hulls = MilitaryEconomy.get().ownedHulls(player.getUniqueID());
        for (int i = page * 8; i < Math.min(hulls.size(), (page + 1) * 8); i++) {
            MilitaryEconomy.OwnedHull hull = hulls.get(i);
            String status = hull.destroyed ? "fallen"
                    : MilitaryVehicles.loadedHull(hull.dimension, hull.id) ? "deployed" : "unloaded_personnel";
            player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.asset",
                    new ChatComponentTranslation("gvc.military.command.ground_hull"), hull.id.toString(),
                    new ChatComponentTranslation("gvc.military.gui." + status), assetLocation(hull.x, hull.y, hull.z, hull.dimension)));
        }
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.command.roster", page + 1, Math.max(1, (hulls.size() + 7) / 8)));
    }

    private static ChatComponentTranslation assetLocation(int x, int y, int z, int dimension) {
        return new ChatComponentTranslation("gvc.military.gui.last_location", x, y, z, dimension);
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
        if (admin) {
            List options = MilitaryAdministration.complete(sender, args);
            if (options != null) return options;
        }
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, admin
                ? new String[]{"balance", "relation", "occupy", "structure", "crew", "siege", "persistence", "region", "economy", "campaign"} : new String[]{"hire", "assign", "roster", "order", "relation", "manual", "crew", "factions", "transfer"});
        if (admin && "campaign".equals(args[0])) {
            if (args.length == 2) return getListOfStringsMatchingLastWord(args, "player", "assets", "operation", "metrics");
            if (args.length == 3 && "operation".equals(args[1])) return getListOfStringsMatchingLastWord(args, "nearest");
            if (args.length == 3 && ("player".equals(args[1]) || "assets".equals(args[1])))
                return getListOfStringsMatchingLastWord(args, MinecraftServer.getServer().getAllUsernames());
        }
        if (!admin && "transfer".equals(args[0])) {
            if (args.length == 2) return getListOfStringsMatchingLastWord(args, "coins", "rations", "settlement", "accept", "confirm", "cancel");
            if (args.length == 3 && ("coins".equals(args[1]) || "rations".equals(args[1]) || "settlement".equals(args[1])))
                return getListOfStringsMatchingLastWord(args, MinecraftServer.getServer().getAllUsernames());
            if (args.length == 4 && "settlement".equals(args[1])) return getListOfStringsMatchingLastWord(args, "nearest");
        }
        if (!admin && args.length == 2 && "relation".equals(args[0]) && sender instanceof EntityPlayerMP
                && !FactionOffice.founded(((EntityPlayerMP)sender).getUniqueID()).isEmpty()) {
            return getListOfStringsMatchingLastWord(args, MinecraftServer.getServer().getAllUsernames());
        }
        if (admin && args.length == 2 && "siege".equals(args[0])) {
            return MilitaryConfig.diagnostics ? getListOfStringsMatchingLastWord(args, "inspect", "dispatch")
                    : getListOfStringsMatchingLastWord(args, "inspect");
        }
        if (args.length == 2 && "crew".equals(args[0])) {
            if (admin) return getListOfStringsMatchingLastWord(args, "faction", "spawn", "station", "hostile", "friendly", "hired", "dismount", "debug");
            List<String> options = new java.util.ArrayList<>(java.util.Arrays.asList(MilitaryVehicles.CREW_TYPES));
            java.util.Collections.addAll(options, "assign", "board", "unload", "dismount", "capture", "release", "hire", "assets");
            return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
        }
        if (!admin && args.length >= 3 && args[0].equals("crew") && "hire".equals(args[1])) {
            if (args.length == 3) return getListOfStringsMatchingLastWord(args, MilitaryVehicles.CREW_TYPES);
            if (args.length == 4 && sender instanceof EntityPlayerMP) return getListOfStringsMatchingLastWord(args,
                    MilitaryVehicles.availableCrewSources((EntityPlayerMP)sender).toArray(new String[0]));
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
            if (args.length == 2) return getListOfStringsMatchingLastWord(args, "preview", "live", "showcase", "debug");
            if (args.length == 3 && !"debug".equals(args[1])) return getListOfStringsMatchingLastWord(args, MilitarySites.ids().toArray(new String[0]));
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
