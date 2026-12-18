package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.ClickEvent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Server-thread proposals and receipts. Account mutations and receipts share the account save. */
final class AlliedTransfers {
    private static final String USAGE = "gvc.military.transfer.usage";
    private static final int EXPIRY = 12000, MAX_OFFERS = 4096, MAX_INBOX = 16, MAX_RECEIPTS = 128;
    private final Map<UUID, Offer> offers = new LinkedHashMap<>();
    private final Deque<Offer> receipts = new ArrayDeque<>();

    void command(EntityPlayerMP player, String[] args) {
        MilitarySystem.requireServerThread();
        MilitaryEconomy economy = MilitaryEconomy.get();
        long now = MilitaryEconomy.now();
        UUID actor = player.getUniqueID();
        if (offers.values().removeIf(offer -> offer.expires <= now)) economy.markDirty();
        if (args.length == 1) {
            boolean found = false;
            for (Offer offer : offers.values()) {
                if (actor.equals(offer.sender)) {
                    showOffer(economy, player, offer, "outgoing", offer.site == null ? "confirm" : "cancel");
                    found = true;
                } else if (actor.equals(offer.recipient) && offer.site != null) {
                    showOffer(economy, player, offer, "incoming", "accept");
                    found = true;
                }
            }
            if (!found) message(player, "empty");
            return;
        }
        if (args.length == 3) {
            Offer offer = offers.get(MilitaryEconomy.parseUuid(args[2]));
            if ("confirm".equals(args[1]) || "accept".equals(args[1]) || "cancel".equals(args[1])) {
                resolve(economy, player, offer, args[1]);
                return;
            }
        }
        if (args.length != 4) throw new WrongUsageException(USAGE);
        Kind kind;
        switch (args[1]) {
            case "coins": kind = Kind.COINS; break;
            case "rations": kind = Kind.RATIONS; break;
            case "settlement": kind = Kind.SETTLEMENT; break;
            default: throw new WrongUsageException(USAGE);
        }
        UUID target = MilitaryAdministration.player(player, args[2]);
        checkRelationship(economy, actor, target);
        if (offers.size() >= MAX_OFFERS || offers.values().stream().anyMatch(offer -> actor.equals(offer.sender))
                || offers.values().stream().filter(offer -> target.equals(offer.recipient)).count() >= MAX_INBOX)
            throw error("queue");
        Offer offer;
        if (kind == Kind.SETTLEMENT) {
            Occupation site = "nearest".equals(args[3]) ? TerritoryCapture.nearbyPost(player)
                    : WorldSavedData_Flag.get(player.worldObj).byId(MilitaryEconomy.parseUuid(args[3]));
            checkHolding(site, actor, target);
            offer = new Offer(UUID.randomUUID(), actor, target, kind, 0L, site.id, player.dimension, site.tenure, now + EXPIRY);
        } else {
            long amount;
            try {
                amount = Long.parseLong(args[3]);
            } catch (NumberFormatException invalid) {
                throw error("amount");
            }
            if (amount <= 0 || amount > MilitaryEconomy.MAX_BALANCE) throw error("amount");
            checkFunds(economy, actor, target, kind, amount);
            offer = new Offer(UUID.randomUUID(), actor, target, kind, amount, null, 0, 0, now + EXPIRY);
        }
        offers.put(offer.id, offer);
        economy.markDirty();
        if (offer.site == null) showOffer(economy, player, offer, "outgoing", "confirm");
        else {
            showOffer(economy, player, offer, "outgoing", "cancel");
            EntityPlayerMP recipient = online(target);
            if (recipient != null) showOffer(economy, recipient, offer, "incoming", "accept");
        }
    }

    private void resolve(MilitaryEconomy economy, EntityPlayerMP player, Offer offer, String action) {
        UUID actor = player.getUniqueID();
        if (offer == null) throw error("stale");
        boolean sender = actor.equals(offer.sender), recipient = actor.equals(offer.recipient);
        if ("cancel".equals(action) && (sender || recipient && offer.site != null)) {
            offers.remove(offer.id);
            economy.markDirty();
            message(player, "cancelled");
            return;
        }
        if (!("accept".equals(action) && recipient && offer.site != null
                || "confirm".equals(action) && sender && offer.site == null)) throw error("stale");
        checkRelationship(economy, offer.sender, offer.recipient);
        IChatComponent subject = subject(offer);
        if (offer.site != null) {
            WorldServer world = DimensionManager.getWorld(offer.dimension);
            if (world == null) throw error("dimension");
            Occupation site = WorldSavedData_Flag.get(world).byId(offer.site);
            checkHolding(site, offer.sender, offer.recipient);
            if (site.tenure != offer.tenure) throw error("stale");
            TerritoryCapture.transferHolding(world, site, offer.recipient);
        } else {
            checkFunds(economy, offer.sender, offer.recipient, offer.kind, offer.amount);
            MilitaryEconomy.Account from = economy.findAccount(offer.sender), to = economy.findAccount(offer.recipient);
            if (offer.kind == Kind.COINS) {
                from.currency -= offer.amount;
                to.currency += offer.amount;
            } else {
                from.food -= offer.amount;
                to.food += offer.amount;
            }
            economy.changed(from);
            economy.changed(to);
        }
        offers.remove(offer.id);
        receipts.addLast(new Offer(offer.id, offer.sender, offer.recipient, offer.kind, offer.amount, offer.site,
                offer.dimension, offer.tenure, MilitaryEconomy.now()));
        if (receipts.size() > MAX_RECEIPTS) receipts.removeFirst();
        economy.markDirty();
        EntityPlayerMP from = online(offer.sender), to = online(offer.recipient);
        CampaignProgress.transferred(from, to);
        if (from != null) message(from, "sent", subject, name(economy, offer.recipient));
        if (to != null) message(to, "received", subject, name(economy, offer.sender));
        if (offer.site == null) {
            if (from != null) MilitaryNetwork.syncAllegiance(from);
            if (to != null) MilitaryNetwork.syncAllegiance(to);
        }
    }

    void ownershipChanged(Occupation site) {
        if (offers.values().removeIf(offer -> site.id.equals(offer.site) && site.dimension() == offer.dimension))
            MilitaryEconomy.get().markDirty();
    }

    private static void checkRelationship(MilitaryEconomy economy, UUID sender, UUID recipient) {
        if (sender.equals(recipient) || economy.findAccount(sender) == null || economy.findAccount(recipient) == null)
            throw error("recipient");
        String power = MilitaryRelations.serviceFaction(sender);
        if (power.isEmpty() || MilitaryRelations.INDEPENDENT.equals(power) || !MilitaryRelations.available(power)
                || !power.equals(MilitaryRelations.serviceFaction(recipient)) || MilitaryRelations.hostileToPlayer(sender, power)
                || MilitaryRelations.hostileToPlayer(recipient, power)) throw error("relationship");
    }

    private static void checkFunds(MilitaryEconomy economy, UUID sender, UUID recipient, Kind kind, long amount) {
        MilitaryEconomy.Account from = economy.findAccount(sender), to = economy.findAccount(recipient);
        long source = kind == Kind.COINS ? from.currency : from.food;
        long balance = kind == Kind.COINS ? to.currency : to.food;
        if (source < amount) throw error("funds");
        if (balance > MilitaryEconomy.MAX_BALANCE - amount) throw error("capacity");
    }

    private static void checkHolding(Occupation site, UUID owner, UUID recipient) {
        if (site == null || !site.occupied() || !site.capturable()) throw error("holding");
        boolean personal = MilitaryRelations.INDEPENDENT.equals(site.faction()) && owner.equals(site.owner);
        boolean founder = site.faction().equals(FactionOffice.founded(owner)) && MilitaryRelations.member(owner, site.faction())
                && MilitaryRelations.member(recipient, site.faction());
        if (!personal && !founder) throw error("holding");
        if (site.attacked) throw error("siege");
    }

    private static EntityPlayerMP online(UUID id) {
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP)entry;
            if (id.equals(player.getUniqueID())) return player;
        }
        return null;
    }

    private static String name(MilitaryEconomy economy, UUID player) {
        EntityPlayerMP connected = online(player);
        if (connected != null) return connected.getCommandSenderName();
        MilitaryEconomy.Account account = economy.findAccount(player);
        return account == null || account.knownName.isEmpty() ? player.toString() : account.knownName;
    }

    private static IChatComponent subject(Offer offer) {
        if (offer.site != null) {
            WorldServer world = DimensionManager.getWorld(offer.dimension);
            Occupation site = world == null ? null : WorldSavedData_Flag.get(world).byId(offer.site);
            return site == null ? new ChatComponentText(offer.site.toString()) : SiteNames.chat(site.type);
        }
        return new ChatComponentTranslation("gvc.military.transfer." + (offer.kind == Kind.COINS ? "coins" : "rations"),
                offer.amount);
    }

    private static void showOffer(MilitaryEconomy economy, EntityPlayerMP player, Offer offer, String direction, String action) {
        UUID other = "incoming".equals(direction) ? offer.sender : offer.recipient;
        IChatComponent line = new ChatComponentTranslation("gvc.military.transfer." + direction, subject(offer), name(economy, other));
        IChatComponent button = new ChatComponentTranslation("gvc.military.transfer.button." + action);
        button.getChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/military transfer " + action + " " + offer.id));
        line.appendSibling(new ChatComponentText(" ")).appendSibling(button);
        if (!"cancel".equals(action)) {
            IChatComponent cancel = new ChatComponentTranslation("gvc.military.transfer.button.cancel");
            cancel.getChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/military transfer cancel " + offer.id));
            line.appendSibling(new ChatComponentText(" ")).appendSibling(cancel);
        }
        player.addChatMessage(line);
    }

    private static void message(EntityPlayerMP player, String key, Object... args) {
        player.addChatMessage(new ChatComponentTranslation("gvc.military.transfer." + key, args));
    }

    private static CommandException error(String key) { return new CommandException("gvc.military.transfer." + key); }

    NBTTagCompound write() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList pending = new NBTTagList(), completed = new NBTTagList();
        offers.values().forEach(offer -> pending.appendTag(offer.write()));
        receipts.forEach(offer -> completed.appendTag(offer.write()));
        root.setTag("Offers", pending);
        root.setTag("Receipts", completed);
        return root;
    }

    void read(NBTTagCompound root) {
        offers.clear();
        receipts.clear();
        NBTTagList pending = root.getTagList("Offers", 10), completed = root.getTagList("Receipts", 10);
        for (int i = 0; i < Math.min(MAX_OFFERS, pending.tagCount()); i++) {
            Offer offer = Offer.read(pending.getCompoundTagAt(i));
            if (offer != null) offers.putIfAbsent(offer.id, offer);
        }
        for (int i = Math.max(0, completed.tagCount() - MAX_RECEIPTS); i < completed.tagCount(); i++) {
            Offer offer = Offer.read(completed.getCompoundTagAt(i));
            if (offer != null) {
                receipts.addLast(offer);
                offers.remove(offer.id);
            }
        }
    }

    private enum Kind { COINS, RATIONS, SETTLEMENT }

    private static final class Offer {
        final UUID id, sender, recipient, site;
        final Kind kind;
        final long amount, expires;
        final int dimension, tenure;

        Offer(UUID id, UUID sender, UUID recipient, Kind kind, long amount, UUID site, int dimension, int tenure, long expires) {
            this.id = id;
            this.sender = sender;
            this.recipient = recipient;
            this.kind = kind;
            this.amount = amount;
            this.site = site;
            this.dimension = dimension;
            this.tenure = tenure;
            this.expires = expires;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", id.toString());
            tag.setString("Sender", sender.toString());
            tag.setString("Recipient", recipient.toString());
            tag.setString("Kind", kind.name());
            tag.setLong("Amount", amount);
            tag.setLong("Time", expires);
            if (site != null) {
                tag.setString("Site", site.toString());
                tag.setInteger("Dimension", dimension);
                tag.setInteger("Tenure", tenure);
            }
            return tag;
        }

        static Offer read(NBTTagCompound tag) {
            UUID id = MilitaryEconomy.parseUuid(tag.getString("Id")), sender = MilitaryEconomy.parseUuid(tag.getString("Sender"));
            UUID recipient = MilitaryEconomy.parseUuid(tag.getString("Recipient")), site = MilitaryEconomy.parseUuid(tag.getString("Site"));
            long amount = tag.getLong("Amount");
            Kind kind;
            try {
                kind = Kind.valueOf(tag.getString("Kind"));
            } catch (IllegalArgumentException invalid) {
                return null;
            }
            if (id == null || sender == null || recipient == null || Objects.equals(sender, recipient)
                    || (kind == Kind.SETTLEMENT ? site == null : site != null || amount <= 0 || amount > MilitaryEconomy.MAX_BALANCE))
                return null;
            return new Offer(id, sender, recipient, kind, amount, site, tag.getInteger("Dimension"),
                    tag.getInteger("Tenure"), tag.getLong("Time"));
        }
    }
}
