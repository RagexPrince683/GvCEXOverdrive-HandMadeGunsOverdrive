package hmggvcmob.military;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

final class CampaignDiagnostics {
    private static final int ASSETS_PER_PAGE = 12;
    private CampaignDiagnostics() {}

    static void run(ICommandSender sender, String[] args) {
        if (args.length >= 2) switch (args[1]) {
            case "metrics":
                if (args.length != 2) break;
                send(sender, metrics().toString());
                return;
            case "operation":
                if (args.length > 3) break;
                Occupation site = MilitaryAdministration.settlement(sender, args.length == 3 ? args[2] : "nearest");
                send(sender, CampaignResistance.diagnostics(sender.getEntityWorld(), site).toString());
                return;
            case "player":
                if (args.length != 3) break;
                UUID player = MilitaryAdministration.player(sender, args[2]);
                requireAccount(player);
                CampaignCapability.Summary capability = CampaignCapability.get(player);
                send(sender, CampaignProgress.diagnostics(player).toString());
                send(sender, String.format(Locale.ROOT,
                        "soldiers=%d veterans=%d elites=%d squads=%d officers=%d hulls=%d operational=%d fullCrew=%d",
                        capability.soldiers, capability.veterans, capability.elites, capability.squads, capability.officers,
                        capability.vehicles, capability.operationalVehicles, capability.crewedVehicles));
                send(sender, String.format(Locale.ROOT, "strength=%.2f infantry=%.2f ground/naval=%.2f air=%.2f organization=%.2f",
                        capability.strength, capability.infantry, capability.armor, capability.air, capability.organization));
                NBTTagCompound revenue = new NBTTagCompound();
                MilitaryEconomy.get().revenue.describe(player, revenue);
                send(sender, revenue.toString());
                return;
            case "assets":
                if (args.length < 3 || args.length > 4) break;
                UUID owner = MilitaryAdministration.player(sender, args[2]);
                int page = args.length == 4 ? CommandBase.parseIntBounded(sender, args[3], 1, 10000) : 1;
                assets(sender, requireAccount(owner), page);
                return;
            default: break;
        }
        throw new WrongUsageException("/militaryadmin campaign player <player> | assets <player> [page] | operation [nearest|site ID] | metrics");
    }

    static NBTTagCompound metrics() {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Assets", CampaignCapability.metrics());
        root.setTag("Achievements", CampaignProgress.metrics());
        root.setTag("Operations", CampaignResistance.metrics());
        root.setTag("Network", MilitaryNetwork.campaignMetrics());
        root.setTag("Territory", TerritoryAtlas.metrics());
        return root;
    }

    private static MilitaryEconomy.Account requireAccount(UUID owner) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(owner);
        if (account == null) throw new CommandException("commands.generic.player.notFound");
        return account;
    }

    private static void assets(ICommandSender sender, MilitaryEconomy.Account account, int page) {
        int first = (page - 1) * ASSETS_PER_PAGE;
        int last = first + ASSETS_PER_PAGE;
        int index = 0;
        for (MilitaryEconomy.Personnel member : account.roster.values()) {
            if (index >= first && index < last) {
                UnitPresets.Preset preset = UnitPresets.get(member.preset);
                double weight = member.active() && !member.missing && !member.campaignAdmin && preset != null
                        ? CampaignCapability.personnelWeight(member, preset) : 0;
                send(sender, String.format(Locale.ROOT, "%s %s %s skill=%d crew=%s weight=%.2f",
                        member.id, member.preset, member.missing ? "missing" : member.state, member.skill, member.vehicle, weight));
            }
            index++;
        }
        for (MilitaryEconomy.OwnedHull hull : MilitaryEconomy.get().ownedHulls(account.owner)) {
            if (index >= first && index < last) {
                Set<Integer> seats = new HashSet<>();
                for (MilitaryEconomy.Personnel member : account.roster.values()) {
                    if (member.active() && !member.missing && !member.campaignAdmin && member.crewCapability >= 0 && !member.passenger
                            && member.seat >= 0 && hull.id.equals(member.vehicle)) seats.add(member.seat);
                }
                double weight = hull.destroyed || hull.campaignAdmin ? 0
                        : CampaignStrength.vehicle(hull.category, seats.size(), hull.crewRequired,
                                hull.mobileReady && (!hull.driverRequired || seats.contains(0)));
                send(sender, String.format(Locale.ROOT, "%s %s %s savedCrew=%d savedWeight=%.2f",
                        hull.id, hull.category, hull.destroyed ? "destroyed" : hull.name, seats.size(), weight));
            }
            index++;
        }
        send(sender, "Campaign assets page " + page + " / " + Math.max(1, (index + ASSETS_PER_PAGE - 1) / ASSETS_PER_PAGE));
    }

    private static void send(ICommandSender sender, String message) {
        sender.addChatMessage(new ChatComponentText(message));
    }
}
