package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.world.WorldSavedData_Flag;
import static net.minecraft.command.CommandBase.*;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

final class MilitaryAdministration {
    private static final String[] GROUPS = {"help", "faction", "player", "structure", "siege", "personnel", "squad",
            "crew", "balance", "relation", "occupy", "region", "economy", "campaign"};
    private static final String[][] ACTIONS = {
            {}, {"list", "info", "create", "rename", "delete", "relation", "policy", "member"},
            {"info", "alignment", "pledge", "unpledge"},
            {"list", "locate", "info", "debug", "owner", "teleport", "showcase", "preview", "live", "plan", "modularpreview", "architecturepreview"},
            {"info", "inspect", "start", "cancel", "reserves", "recover", "dispatch"},
            {"list", "spawn"}, {"list", "info"}
    };
    private static final String[] USAGE = {
            "/militaryadmin help [group]",
            "faction list | info <faction> | create <founder> <name_with_underscores> [doctrine] | rename <faction> <name> | delete <faction> [transfer <faction>] [confirm] | relation <faction> <faction> <-100..100> confirm | policy <faction> <disallowed|allowed|encouraged> | member <add|remove> <faction> <player>",
            "player info <player> | alignment <player> <faction> <value> | pledge <player> <faction> | unpledge <player>",
            "structure list [filter] [page] | locate <id|category|faction|archetype|building> | info <id|nearest> | plan [x z] | owner <id|nearest> <faction> confirm | teleport <id|nearest>",
            "siege info [id|nearest] [player <online player>|npc <faction>] | start <id|nearest> <player <online player>|npc <faction>> confirm | cancel <id|nearest> confirm | reserves <id|nearest> <amount> confirm | recover <id|nearest> confirm",
            "personnel list [faction|player] [page] | spawn <faction> <role> [amount confirm]",
            "squad list [faction|player] [page] | info <id>",
            "crew faction <faction> | spawn <faction> <vehicle category> | station | dismount | debug | hired [player]",
            "balance <player> [signed delta]", "relation <player> <faction> <score>", "occupy <faction> [owner]",
            "region [x z]", "economy <player> [nearest|site ID]",
            "campaign player <player> | assets <player> [page] | operation [nearest|site ID] | metrics"
    };

    private MilitaryAdministration() {}

    static boolean execute(ICommandSender sender, String[] args) {
        if (args.length == 0 || "help".equals(args[0])) {
            if (args.length == 0 || args.length == 1) say(sender, "Military administration: " + String.join(", ", GROUPS));
            else if (args.length == 2) say(sender, usage(args[1]));
            else throw new WrongUsageException(USAGE[0]);
            return true;
        }
        int group = Arrays.asList(GROUPS).indexOf(args[0]);
        if (group < 1 || group > 6) return false;
        if (args.length < 2 || !Arrays.asList(ACTIONS[group]).contains(args[1])) throw new WrongUsageException(USAGE[group]);
        if (group == 3 && Arrays.asList("debug", "showcase", "preview", "live").contains(args[1])) return false;
        if (group == 4 && "dispatch".equals(args[1])) return false;
        switch (group) {
            case 1: factions(sender, args); break;
            case 2: players(sender, args); break;
            case 3: settlements(sender, args); break;
            case 4: sieges(sender, args); break;
            case 5: personnel(sender, args); break;
            case 6: squads(sender, args); break;
            default: return false;
        }
        return true;
    }

    private static String usage(String group) {
        int index = Arrays.asList(GROUPS).indexOf(group);
        return index < 0 ? USAGE[0] : "/militaryadmin " + USAGE[index];
    }

    private static void need(boolean condition, String[] args) {
        if (!condition) throw new WrongUsageException(usage(args[0]));
    }

    private static String faction(String id) {
        if (!MilitaryRelations.available(id)) throw new CommandException("Unknown or disabled faction: " + id);
        return id;
    }

    static UUID player(ICommandSender sender, String id) {
        UUID parsed = MilitaryEconomy.parseUuid(id);
        if (parsed != null) return parsed;
        for (MilitaryEconomy.Account account : MilitaryEconomy.get().accounts()) {
            if (id.equalsIgnoreCase(account.knownName)) return account.owner;
        }
        return getPlayer(sender, id).getUniqueID();
    }

    private static UUID actor(ICommandSender sender) {
        return sender instanceof EntityPlayerMP ? ((EntityPlayerMP)sender).getUniqueID() : null;
    }

    private static void factions(ICommandSender sender, String[] args) {
        String outcome = "faction_saved";
        UUID actor = actor(sender);
        switch (args[1]) {
            case "list":
                need(args.length == 2, args);
                say(sender, String.join(", ", MilitaryRelations.factions()));
                return;
            case "info":
                need(args.length == 3, args);
                MilitaryRelations.Faction profile = MilitaryRelations.definition(faction(args[2]));
                say(sender, profile.name + " [" + profile.id + "] | Doctrine " + profile.doctrine
                        + " | Founder " + (profile.founder == null ? "predefined" : profile.founder));
                say(sender, "Diplomacy " + MilitaryRelations.diplomacy(profile.id) + " | Civilian policy " + profile.civilianPolicy);
                return;
            case "create":
                need(args.length == 4 || args.length == 5, args);
                outcome = FactionOffice.found(player(sender, args[2]), args[3].replace('_', ' '), 0x849861, 0xD5C198,
                        "independent", "free_company", args.length == 5 ? args[4] : "WESTERN", MilitaryRelations.CivilianPolicy.DISALLOWED, true);
                break;
            case "rename":
                need(args.length >= 4, args);
                outcome = FactionOffice.rename(actor, faction(args[2]),
                        String.join(" ", Arrays.copyOfRange(args, 3, args.length)), true);
                break;
            case "delete":
                deleteFaction(sender, args);
                return;
            case "relation":
                need(args.length == 6 && "confirm".equals(args[5]), args);
                outcome = FactionOffice.diplomacy(actor, faction(args[2]), faction(args[3]), parseIntBounded(sender, args[4], -100, 100), true);
                break;
            case "policy":
                need(args.length == 4, args);
                outcome = FactionOffice.policy(actor, faction(args[2]), args[3], true);
                break;
            case "member":
                need(args.length == 5 && ("add".equals(args[2]) || "remove".equals(args[2])), args);
                outcome = FactionOffice.decide(actor, faction(args[3]), player(sender, args[4]),
                        "add".equals(args[2]) ? "accept" : "remove", true);
                break;
            default: throw new WrongUsageException(usage(args[0]));
        }
        result(sender, outcome);
    }

    private static void deleteFaction(ICommandSender sender, String[] args) {
        need(args.length >= 3, args);
        boolean confirmed = args.length > 3 && "confirm".equalsIgnoreCase(args[args.length - 1]);
        int end = args.length - (confirmed ? 1 : 0);
        int transfer = transferIndex(args, end);
        need(transfer < 0 || transfer + 1 < end, args);
        int lastSelector = transfer < 0 ? 2 : transfer + 1;
        String lastFaction = deleteSelector(args, lastSelector, end);
        if (confirmed && !args[lastSelector].startsWith("\"")
                && !matchingFactions(String.join(" ", Arrays.copyOfRange(args, lastSelector, args.length))).isEmpty()) {
            throw new CommandException("gvc.faction.office.faction_delete_ambiguous");
        }
        String faction = resolveDeleteFaction(transfer < 0 ? lastFaction : deleteSelector(args, 2, transfer));
        String target = transfer < 0 ? "" : resolveDeleteFaction(lastFaction);
        try {
            if (!confirmed) {
                FactionDissolution.Preview preview = FactionDissolution.preview(faction, target);
                sender.addChatMessage(new ChatComponentTranslation("gvc.faction.office.faction_delete_preview",
                        MilitaryRelations.displayName(faction), preview.members, preview.settlements, preview.groups, preview.conflicts));
                String destination = !target.isEmpty() ? "dissolve_transfer" : preview.personal ? "dissolve_personal" : "dissolve_independent";
                sender.addChatMessage(new ChatComponentTranslation("gvc.faction.office." + destination, preview.destination));
                sender.addChatMessage(new ChatComponentTranslation("gvc.faction.office.faction_delete_confirm_help"));
                return;
            }
            String name = MilitaryRelations.displayName(faction);
            String status = FactionDissolution.dissolve(faction, target);
            if (!"faction_dissolved".equals(status)) throw new CommandException("gvc.faction.office." + status);
            FMLLog.info("[GVCO factions] %s dissolved %s (%s), transfer target %s", sender.getCommandSenderName(), name, faction, target);
            sender.addChatMessage(new ChatComponentTranslation("gvc.faction.office.faction_dissolved_admin", name));
        } catch (IllegalArgumentException invalid) {
            throw new CommandException("gvc.faction.office." + invalid.getMessage());
        }
    }

    private static int transferIndex(String[] args, int end) {
        boolean quoted = false;
        for (int i = 2; i < end; i++) {
            if (!quoted && i > 2 && "transfer".equalsIgnoreCase(args[i])) return i;
            if (args[i].startsWith("\"")) quoted = true;
            if (args[i].endsWith("\"")) quoted = false;
        }
        return -1;
    }

    private static String deleteSelector(String[] args, int start, int end) {
        String name = String.join(" ", Arrays.copyOfRange(args, start, end));
        if (name.length() > 2 && name.startsWith("\"") && name.endsWith("\"")) name = name.substring(1, name.length() - 1);
        need(!name.isEmpty() && name.indexOf('"') < 0, args);
        return name;
    }

    private static String resolveDeleteFaction(String selector) {
        List<String> matches = matchingFactions(selector);
        if (matches.isEmpty()) throw new CommandException("gvc.faction.office.faction_delete_unknown", selector);
        if (matches.size() != 1) throw new CommandException("gvc.faction.office.faction_delete_ambiguous");
        return matches.get(0);
    }

    private static List<String> matchingFactions(String selector) {
        List<String> exact = new ArrayList<>(), aliases = new ArrayList<>();
        for (String id : MilitaryRelations.factions()) {
            if (id.equalsIgnoreCase(selector)) return java.util.Collections.singletonList(id);
            String name = MilitaryRelations.displayName(id);
            if (name.equalsIgnoreCase(selector)) exact.add(id);
            if (name.replace(' ', '_').equalsIgnoreCase(selector)) aliases.add(id);
        }
        return exact.isEmpty() ? aliases : exact;
    }

    private static List completeDelete(String[] args) {
        int last = args.length - 1;
        int transfer = transferIndex(args, last);
        if (last == 2 || transfer >= 0 && last == transfer + 1) {
            LinkedHashSet<String> choices = new LinkedHashSet<>();
            List<String> source = transfer < 0 ? java.util.Collections.emptyList() : matchingFactions(deleteSelector(args, 2, transfer));
            for (String faction : MilitaryRelations.factions()) {
                if (transfer < 0 ? !FactionDissolution.canDelete(faction)
                        : !FactionDissolution.canTransferTo(faction) || source.contains(faction)) continue;
                choices.add(faction);
                String name = MilitaryRelations.displayName(faction).replace(' ', '_');
                List<String> matches = matchingFactions(name);
                if (matches.size() == 1 && matches.contains(faction)) choices.add(name);
            }
            return getListOfStringsMatchingLastWord(args, choices.toArray(new String[0]));
        }
        return transfer < 0 ? getListOfStringsMatchingLastWord(args, "transfer", "confirm")
                : getListOfStringsMatchingLastWord(args, "confirm");
    }

    private static void players(ICommandSender sender, String[] args) {
        need(args.length == ("alignment".equals(args[1]) ? 5 : "pledge".equals(args[1]) ? 4 : 3), args);
        MilitaryEconomy data = MilitaryEconomy.get();
        UUID id = player(sender, args[2]);
        MilitaryEconomy.Account account = data.account(id);
        if ("info".equals(args[1])) {
            String allegiance = MilitaryRelations.allegiance(id);
            Map<String, Integer> standing = new TreeMap<>(account.relations);
            if (MilitaryRelations.member(account, allegiance)) standing.put(allegiance, MilitaryRelations.personalReputation(id, allegiance));
            say(sender, args[2] + " [" + id + "] | Allegiance " + allegiance
                    + " | Balance " + account.currency + " | Personnel " + account.activeCount() + " | Standing " + standing);
            return;
        }
        if ("alignment".equals(args[1])) {
            String faction = faction(args[3]);
            if (MilitaryRelations.permanentlyHostile(faction)) throw new CommandException("This faction has fixed hostile standing.");
            MilitaryRelations.setReputation(id, faction, parseIntBounded(sender, args[4],
                    MilitaryRelations.MIN_REPUTATION, MilitaryRelations.MAX_REPUTATION));
            say(sender, args[2] + " standing with " + faction + " is " + MilitaryRelations.personalReputation(id, faction));
            return;
        }
        String next = "pledge".equals(args[1]) ? faction(args[3]) : "";
        if (next.isEmpty() || MilitaryRelations.dynamic(next)) {
            result(sender, FactionOffice.adminPledge(id, next));
        } else {
            EntityPlayerMP recipient = FactionOffice.online(id);
            if (recipient == null) throw new CommandException("gvc.faction.office.faction_pledge_offline");
            String status = FactionOffice.requestPledge(recipient, next);
            if (!"faction_confirmation_open".equals(status)) throw new CommandException("gvc.faction.office." + status);
            sender.addChatMessage(new ChatComponentTranslation("gvc.faction.office.faction_pledge_prompted", recipient.getCommandSenderName()));
        }
    }

    static Occupation settlement(ICommandSender sender, String selector) {
        World world = sender.getEntityWorld();
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        if (!"nearest".equals(selector)) {
            UUID id = MilitaryEconomy.parseUuid(selector);
            Occupation found = id == null ? null : registry.byId(id);
            if (found != null) return found;
            throw new CommandException("No settlement with that ID in this dimension: " + selector);
        }
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        Occupation found = registry.atSettlement(player.posX, player.posY, player.posZ);
        if (found != null) return found;
        ChunkCoordinates point = sender.getPlayerCoordinates();
        return registry.settlements().stream().min(Comparator.comparingDouble((Occupation post) -> distance(point, post))
                .thenComparing(post -> post.id)).orElseThrow(() -> new CommandException("No registered settlements in this dimension."));
    }

    private static double distance(ChunkCoordinates point, Occupation site) {
        return Math.hypot(point.posX - site.flagPos[0], point.posZ - site.flagPos[2]);
    }

    private static void settlements(ICommandSender sender, String[] args) {
        String action = args[1];
        World world = sender.getEntityWorld();
        if ("architecturepreview".equals(action)) {
            need(args.length == 9 && "confirm".equals(args[8]), args);
            if (!MilitarySites.isShowcase(world)) throw new CommandException("Architecture previews require gvcoShowcase.");
            int revision = parseIntBounded(sender, args[4], 1, Integer.MAX_VALUE);
            int x = parseIntBounded(sender, args[5], -29999872, 29999872);
            int z = parseIntBounded(sender, args[6], -29999872, 29999872);
            int turn = parseIntBounded(sender, args[7], 0, 3);
            ModularSettlements.architecturePreview(world, args[2], args[3], revision, x, z, turn)
                    .forEach(line -> say(sender, line));
            return;
        }
        if ("modularpreview".equals(action)) {
            need(args.length == 7 && "confirm".equals(args[6]), args);
            if (!MilitarySites.isShowcase(world)) throw new CommandException("Modular previews require a development world with gvcoShowcase enabled.");
            SettlementArchetype archetype;
            try { archetype = SettlementArchetype.valueOf(args[3].toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException unknown) { throw new CommandException("Unknown modular archetype " + args[3]); }
            int x = parseIntBounded(sender, args[4], -29999872, 29999872);
            int z = parseIntBounded(sender, args[5], -29999872, 29999872);
            ModularSettlements.preview(world, args[2], archetype, x, z).forEach(line -> say(sender, line));
            return;
        }
        if ("plan".equals(action)) {
            need(args.length == 2 || args.length == 4, args);
            ChunkCoordinates here = sender.getPlayerCoordinates();
            int x = args.length == 2 ? here.posX : parseIntBounded(sender, args[2], -29999984, 29999984);
            int z = args.length == 2 ? here.posZ : parseIntBounded(sender, args[3], -29999984, 29999984);
            ModularSettlements.describe(world, x, z).forEach(line -> say(sender, line));
            return;
        }
        if ("list".equals(action) || "locate".equals(action)) {
            need(args.length >= ("locate".equals(action) ? 3 : 2) && args.length <= 4, args);
            String filter = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "";
            List<Occupation> entries = WorldSavedData_Flag.get(world).settlements();
            entries.removeIf(site -> !filter.isEmpty() && !filter.equals(site.id.toString()) && !filter.equals(site.faction())
                    && !filter.equals(site.category().name().toLowerCase(Locale.ROOT)) && !filter.equals(site.type)
                    && !ModularSettlements.matches(world, site, filter));
            ChunkCoordinates point = sender.getPlayerCoordinates();
            entries.sort(Comparator.comparingDouble((Occupation post) -> distance(point, post)).thenComparing(post -> post.id));
            page(sender, entries.stream().map(MilitaryAdministration::location).collect(Collectors.toList()), args, 3);
            return;
        }
        need(args.length == ("owner".equals(action) ? 5 : 3), args);
        Occupation site = settlement(sender, args[2]);
        if ("info".equals(action)) {
            say(sender, location(site) + " | Homeland " + site.civilization() + " | State " + site.state);
            String commander = TerritoryAtlas.captureCommanderName(site);
            if (!commander.isEmpty()) sender.addChatMessage(new ChatComponentTranslation("gvc.atlas.capture_commander", commander));
        } else if ("teleport".equals(action)) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            if (!SettlementTravel.adminArrival(player, site)) throw new CommandException("No safe arrival point.");
            say(sender, location(site));
        } else if ("owner".equals(action)) {
            need("confirm".equals(args[4]), args);
            String next = faction(args[3]);
            if (MilitaryRelations.INDEPENDENT.equals(next)) throw new CommandException("For personal holdings, use occupy independent <owner>.");
            changeOwner(sender, world, site, next, null);
        }
    }

    static void changeOwner(ICommandSender sender, World world, Occupation site, String next, UUID owner) {
        String former = site.faction();
        TerritoryCapture.transfer(world, site, next, owner);
        FMLLog.info("[GVCO admin] %s changed %s from %s to %s", sender.getCommandSenderName(), site.id, former, next);
        say(sender, "Controller updated. " + location(site));
    }

    private static String location(Occupation site) {
        int[] p = site.flagPos;
        return site.id + " | " + site.displayName() + " | " + site.category() + " | " + site.faction()
                + " | " + p[0] + ", " + p[1] + ", " + p[2];
    }

    private static void sieges(ICommandSender sender, String[] args) {
        String action = args[1];
        World world = sender.getEntityWorld();
        if ("info".equals(action) || "inspect".equals(action)) {
            need(args.length == 2 || args.length == 3 || args.length == 5 && siegeMode(args[3]), args);
            Occupation site = settlement(sender, args.length >= 3 ? args[2] : "nearest");
            SiegeState state = site.siege;
            say(sender, location(site));
            String mode = !site.attacked ? "none" : site.claimant != null ? "player " + site.claimant : "autonomous NPC";
            say(sender, "Phase " + state.phase + " | Attacker " + site.attackingFaction + " | Lead " + mode
                    + " | Holding ticks " + site.captureTicks + " | Block " + state.block);
            say(sender, "Defenders " + state.standing + "/" + state.reinforcement + " | Reserves "
                    + state.available(site) + "/" + state.capacity(site) + " | Waves sent " + state.deployed + " | Failed " + state.failures);
            say(sender, "Target eligibility: " + (site.capturable() ? "Capturable" : siegeExplanation(site.captureRestriction())));
            if (args.length == 5 && "npc".equals(args[3])) {
                say(sender, "Autonomous NPC (" + args[4] + "): "
                        + siegeExplanation(TerritoryCapture.administrativeEligibility(world, site, null, args[4])));
            } else if (args.length == 5 || sender instanceof EntityPlayerMP) {
                EntityPlayerMP player = args.length == 5 ? getPlayer(sender, args[4]) : (EntityPlayerMP)sender;
                say(sender, "Player-led (" + player.getCommandSenderName() + ", " + TerritoryCapture.claimFaction(player.getUniqueID()) + "): "
                        + siegeExplanation(TerritoryCapture.administrativeEligibility(world, site, player, null)));
            } else {
                say(sender, "Add player <online player> or npc <faction> to inspect a specific attacker's eligibility.");
            }
            return;
        }
        if ("start".equals(action)) {
            need((args.length == 5 || args.length == 6 && siegeMode(args[3]))
                    && "confirm".equals(args[args.length - 1]), args);
            Occupation site = settlement(sender, args[2]);
            EntityPlayerMP leader = args.length == 6 && "player".equals(args[3]) ? getPlayer(sender, args[4]) : null;
            String npc = leader == null ? args[args.length - 2] : null;
            String result = TerritoryCapture.adminStart(world, site, leader, npc);
            if (!"capture_started".equals(result)) throw new CommandException("gvc.atlas." + result);
            String mode = leader == null ? "autonomous NPC " + npc : "player-led " + leader.getCommandSenderName();
            FMLLog.info("[GVCO admin] %s started a %s siege at %s", sender.getCommandSenderName(), mode, site.id);
            say(sender, "Started a " + mode + " siege at " + site.id + ".");
            return;
        }
        need(args.length == ("reserves".equals(action) ? 5 : 4) && "confirm".equals(args[args.length - 1]), args);
        Occupation site = settlement(sender, args[2]);
        if ("cancel".equals(action)) {
            if (!TerritoryCapture.adminCancel(world, site)) throw new CommandException("There is no active siege.");
        } else {
            if (!site.capturable()) throw new CommandException("gvc.atlas." + site.captureRestriction());
            if (!SiegeRules.reserves) throw new CommandException("Siege reserves are disabled.");
            int capacity = site.siege.capacity(site);
            if (capacity == 0) throw new CommandException("The settlement has no reserve capacity.");
            if ("recover".equals(action) && site.attacked) throw new CommandException("Reinforcement reserves cannot recover during an active siege.");
            site.siege.waves = "recover".equals(action) ? capacity : parseIntBounded(sender, args[3], 0, capacity);
            if (site.attacked) site.captureRewardSpent = true;
            site.siege.recoverFrom = world.getTotalWorldTime();
            WorldSavedData_Flag.get(world).siegeChanged(site);
        }
        FMLLog.info("[GVCO admin] %s ran siege %s at %s", sender.getCommandSenderName(), action, site.id);
        say(sender, "Siege " + action + " applied to " + site.id);
    }

    private static boolean siegeMode(String value) { return "player".equals(value) || "npc".equals(value); }

    private static String siegeExplanation(String eligibility) {
        return "capture_ready".equals(eligibility) ? "Eligible." : new ChatComponentTranslation("gvc.atlas." + eligibility).getUnformattedText();
    }

    private static void personnel(ICommandSender sender, String[] args) {
        if ("spawn".equals(args[1])) {
            need(args.length == 4 || args.length == 6 && "confirm".equals(args[5]), args);
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            UnitPresets.Preset preset = UnitPresets.pool(faction(args[2]), true).stream()
                    .filter(p -> p.id.equals(args[3]) || p.classification.equals(args[3])).findFirst()
                    .orElseThrow(() -> new CommandException("No deployed preset for role " + args[3] + " in " + args[2]));
            int amount = args.length == 6 ? parseIntBounded(sender, args[4], 1, 8) : 1;
            int spawned = 0;
            for (int i = 0; i < amount; i++) {
                EntityMilitaryUnit unit = new EntityMilitaryUnit(player.worldObj);
                ChunkCoordinates position = MilitaryOccupation.findSpace(player.worldObj, (int)Math.floor(player.posX),
                        (int)Math.floor(player.posY), (int)Math.floor(player.posZ), 2, 7, false, unit);
                if (position == null) break;
                unit.setPosition(position.posX + .5, position.posY, position.posZ + .5);
                unit.configure(preset, null, null);
                unit.getEntityData().setBoolean(CampaignProgress.ADMIN_ENTITY, true);
                if (!player.worldObj.spawnEntityInWorld(unit)) break;
                unit.setPlatoon(PlatoonOBJ.create(unit));
                spawned++;
            }
            if (spawned == 0) throw new CommandException("No safe deployment space near the operator.");
            say(sender, "Spawned " + spawned + " " + preset.name + " [" + preset.faction + "]");
            return;
        }
        need(args.length <= 4, args);
        List<String> rows = new ArrayList<>();
        for (MilitaryEconomy.Account account : MilitaryEconomy.get().accounts()) {
            for (MilitaryEconomy.Personnel member : account.roster.values()) {
                UnitPresets.Preset preset = UnitPresets.get(member.preset);
                String faction = preset == null ? "" : preset.faction;
                if (member.active() && matches(args, faction, account.owner, account.knownName)) {
                    rows.add(member.id + " | " + member.name + " | " + faction + " | " + account.knownName);
                }
            }
        }
        rows.sort(String::compareTo);
        page(sender, rows, args, 3);
    }

    private static void squads(ICommandSender sender, String[] args) {
        World world = sender.getEntityWorld();
        if ("info".equals(args[1])) {
            need(args.length == 3, args);
            UUID id = MilitaryEconomy.parseUuid(args[2]);
            PlatoonOBJ squad = id == null ? null : PlatoonOBJ.find(world, id);
            if (squad == null) throw new CommandException("No squad with that ID in this dimension.");
            say(sender, squad.id() + " | " + squad.size() + " members | " + squad.getOrder() + " | Leader " + squad.leaderId());
            return;
        }
        need(args.length <= 4, args);
        Set<String> rows = new LinkedHashSet<>();
        for (Object entry : world.loadedEntityList) {
            if (!(entry instanceof EntityMilitaryUnit)) continue;
            EntityMilitaryUnit unit = (EntityMilitaryUnit)entry;
            PlatoonOBJ squad = unit.getPlatoon();
            MilitaryEconomy.Account account = unit.owner() == null ? null : MilitaryEconomy.get().findAccount(unit.owner());
            if (squad != null && matches(args, unit.faction(), unit.owner(), account == null ? "" : account.knownName)) {
                rows.add(squad.id() + " | " + unit.faction() + " | " + squad.size() + " members | " + squad.getOrder());
            }
        }
        page(sender, new ArrayList<>(rows), args, 3);
    }

    private static boolean matches(String[] args, String faction, UUID owner, String name) {
        return args.length < 3 || args[2].equals(faction) || args[2].equalsIgnoreCase(name)
                || owner != null && args[2].equals(owner.toString());
    }

    private static void page(ICommandSender sender, List<String> rows, String[] args, int index) {
        int pages = Math.max(1, (rows.size() + 7) / 8);
        int page = args.length > index ? parseIntBounded(sender, args[index], 1, pages) : 1;
        say(sender, rows.size() + " matches | Page " + page + "/" + pages);
        rows.subList((page - 1) * 8, Math.min(rows.size(), page * 8)).forEach(row -> say(sender, row));
    }

    private static void result(ICommandSender sender, String result) {
        net.minecraft.util.ChatComponentTranslation message = new net.minecraft.util.ChatComponentTranslation("gvc.faction.office." + result);
        if (result.endsWith("_saved") || result.endsWith("_founded")) sender.addChatMessage(message);
        else throw new CommandException(message.getUnformattedText());
    }

    private static void say(ICommandSender sender, String message) { sender.addChatMessage(new ChatComponentText(message)); }

    static List complete(ICommandSender sender, String[] args) {
        if (args.length == 1 || args.length == 2 && "help".equals(args[0])) return getListOfStringsMatchingLastWord(args, GROUPS);
        int group = Arrays.asList(GROUPS).indexOf(args[0]);
        if (group < 1 || group > 6) return null;
        if (args.length == 2) return getListOfStringsMatchingLastWord(args, ACTIONS[group]);
        if (group == 1 && "delete".equals(args[1])) return completeDelete(args);
        if (group == 1 && args.length == 5 && "create".equals(args[1])) return getListOfStringsMatchingLastWord(args,
                Arrays.stream(FactionDoctrine.values()).map(Enum::name).toArray(String[]::new));
        if (group == 1 && "member".equals(args[1]) && args.length == 3) return getListOfStringsMatchingLastWord(args, "add", "remove");
        if (group == 1 && args.length == 4 && "policy".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "disallowed", "allowed", "encouraged");
        }
        if (group == 3 && Arrays.asList("preview", "live", "showcase").contains(args[1])) return null;
        if ((group == 3 || group == 4) && args.length == 3) {
            List<String> options = new ArrayList<>();
            options.add("nearest");
            options.addAll(MilitaryRelations.factions());
            for (SettlementCategory category : SettlementCategory.values()) options.add(category.name().toLowerCase(Locale.ROOT));
            for (Occupation site : WorldSavedData_Flag.get(sender.getEntityWorld()).settlements()) if (options.size() < 96) options.add(site.id.toString());
            return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
        }
        if (group == 4 && args.length >= 4 && Arrays.asList("info", "inspect", "start").contains(args[1])) {
            if (args.length == 4) {
                List<String> choices = new ArrayList<>(Arrays.asList("player", "npc"));
                if ("start".equals(args[1])) choices.addAll(MilitaryRelations.factions());
                return getListOfStringsMatchingLastWord(args, choices.toArray(new String[0]));
            }
            if (args.length == 5 && "player".equals(args[3]))
                return getListOfStringsMatchingLastWord(args, net.minecraft.server.MinecraftServer.getServer().getAllUsernames());
            if (args.length == 5 && "npc".equals(args[3]))
                return getListOfStringsMatchingLastWord(args, MilitaryRelations.factions().toArray(new String[0]));
            if ("start".equals(args[1])) return getListOfStringsMatchingLastWord(args, "confirm");
        }
        if (group == 2 && args.length == 3 || group == 1 && "create".equals(args[1]) && args.length == 3
                || group == 1 && "member".equals(args[1]) && args.length == 5) {
            return getListOfStringsMatchingLastWord(args, net.minecraft.server.MinecraftServer.getServer().getAllUsernames());
        }
        if (args.length <= 4) return getListOfStringsMatchingLastWord(args, MilitaryRelations.factions().toArray(new String[0]));
        return null;
    }
}
