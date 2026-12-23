
package hmggvcmob.military;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import hmggvcmob.GVCMobPlus;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class MilitaryNetwork {
    public static final int OPEN = 0, ROSTER = 1, WITHDRAW = 2, DEPOSIT_COINS = 3, DEPOSIT_FOOD = 4,
            TAB = 5, ALL_COINS = 6, HIRE = 7, GROUP_EDIT = 8, GROUP_FILTER = 9,
            COMMAND_MENU = 10, COMMAND_ORDER = 11, PLEDGE = 12, CAPTURE = 13, TRADE = 15,
            COMMAND_SUPPORT_MENU = 17, ATLAS_REFRESH = 18, ATLAS_SITE = 19, ATLAS_OPEN = 20, ATLAS_RENOUNCE = 21,
            CASUALTIES = 22, ATLAS_TRAVEL = 23, ATLAS_PAN = 24, ATLAS_SYNC = 25, FACTION_EDIT = 26, DISMISS_PERSONNEL = 27;
    public static final int COMMAND_MENU_WINDOW = -1, COMMAND_MARKER_WINDOW = -2, MANUAL_WINDOW = -3;
    public static final int ALLEGIANCE_WINDOW = -4, COMMAND_SUPPORT_WINDOW = -5;
    public static final int ATLAS_WINDOW = -6, QUEST_INDICATORS_WINDOW = -7, SIEGE_WINDOW = -8, FACTION_WINDOW = -9;
    public static final int TITLES = 30, TITLES_WINDOW = -11, RESOURCES_WINDOW = -12;
    public static final int FACTION_OVERVIEW = 31, FACTION_OVERVIEW_WINDOW = -13;
    public static final int CAMPAIGN = 32, CAMPAIGN_WINDOW = -14, CAMPAIGN_TOAST_WINDOW = -15;
    public static final int TRAINING_INTRO = 33;
    public static final int TRAINING_INTRO_WINDOW = -16;
    public static final int MAX_DISMISSAL_SELECTION = 512;
    private static final int DISMISSAL_BYTES = MAX_DISMISSAL_SELECTION * 37 - 1;
    static final int GUI = 21;
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("GVCMilitary");
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, NBTTagCompound> HUD_SNAPSHOTS = new HashMap<>(), QUEST_INDICATORS = new HashMap<>();

    private static final Map<UUID, NBTTagCompound> SIEGE_HUD = new HashMap<>();
    private static final Map<UUID, NBTTagCompound> RESOURCES = new HashMap<>();
    private static final Map<UUID, Long> CAMPAIGN_REQUESTS = new HashMap<>();
    private static final AtomicLong CAMPAIGN_SNAPSHOTS = new AtomicLong(), CAMPAIGN_TOASTS = new AtomicLong(),
            CAMPAIGN_PAYLOAD_BYTES = new AtomicLong();
    private static final AtomicLong ATLAS_SNAPSHOTS = new AtomicLong(), ATLAS_PAYLOAD_BYTES = new AtomicLong();

    private MilitaryNetwork() {}

    static void init() {
        CHANNEL.registerMessage(RequestHandler.class, Request.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SnapshotHandler.class, Snapshot.class, 1, Side.CLIENT);
    }

    public static void request(int window, int action, int value) {
        request(window, action, value, 0, "");
    }

    public static void request(int window, int action, int value, int transaction, String preset) {
        CHANNEL.sendToServer(new Request(window, action, value, transaction, preset));
    }

    static void send(EntityPlayerMP player, int window, NBTTagCompound snapshot) {
        CHANNEL.sendTo(new Snapshot(window, snapshot), player);
    }

    static void campaignAchievement(EntityPlayerMP player, String achievementId) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("Id", achievementId);
        data.setInteger("Dimension", player.dimension);
        send(player, CAMPAIGN_TOAST_WINDOW, data);
    }

    static NBTTagCompound campaignMetrics() {
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("SnapshotPackets", CAMPAIGN_SNAPSHOTS.get());
        data.setLong("ToastPackets", CAMPAIGN_TOASTS.get());
        data.setLong("PayloadBytes", CAMPAIGN_PAYLOAD_BYTES.get());
        return data;
    }

    static NBTTagCompound atlasMetrics() {
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("SnapshotPackets", ATLAS_SNAPSHOTS.get());
        data.setLong("PayloadBytes", ATLAS_PAYLOAD_BYTES.get());
        return data;
    }

    private static int[] atlasMapPage(String viewport) {
        if (viewport == null || !viewport.startsWith("map:")) return null;
        String[] values = viewport.substring(4).split(":", -1);
        if (values.length != 2) return null;
        try {
            int span = Integer.parseInt(values[0]), page = Integer.parseInt(values[1]);
            if (span < 512 || span > 60000000 || page < 0 || page > 100000) return null;
            return new int[]{span, page};
        } catch (NumberFormatException invalidPage) {
            return null;
        }
    }

    static void syncAllegiance(EntityPlayerMP player) {
        updateReputationHud(player, true);
    }

    static void updateReputationHud(EntityPlayerMP player, boolean force) {
        updateReputationHud(player, force, null);
        updateResources(player, force);
    }

    static void updateResources(EntityPlayerMP player, boolean force) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(player.getUniqueID());
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("Dimension", player.dimension);
        data.setLong("Treasury", account == null ? 0 : account.currency);
        data.setLong("Rations", account == null ? 0 : account.food);
        data.setIntArray("Denominations", MilitaryConfig.denominations);
        if (force || !data.equals(RESOURCES.get(player.getUniqueID()))) {
            RESOURCES.put(player.getUniqueID(), data);
            send(player, RESOURCES_WINDOW, data);
        }
    }

    static void updateReputationHud(EntityPlayerMP player, boolean force, NBTTagList changes) {
        UUID id = player.getUniqueID();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Dimension", player.dimension);
        tag.setString("Allegiance", MilitaryRelations.allegiance(id));
        tag.setBoolean("Showcase", MilitarySites.isShowcase(player.worldObj));
        TerritoryAtlas.writeSettlementLocation(player, tag);
        NBTTagList factions = new NBTTagList();
        for (String faction : MilitaryRelations.factions()) {
            if (!MilitaryRelations.available(faction)) continue;
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("Id", faction);
            entry.setString("Name", MilitaryRelations.displayName(faction));
            MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
            entry.setInteger("Color", profile.color);
            entry.setInteger("Secondary", profile.secondaryColor);
            entry.setInteger("Accent", profile.accentColor);
            entry.setString("Insignia", profile.insignia);
            entry.setString("Uniform", profile.uniform);
            int score = MilitaryRelations.personalReputation(id, faction);
            entry.setInteger("Reputation", score);
            entry.setString("Standing", MilitaryRelations.standing(score).label);
            entry.setString("AlignmentTitle", AlignmentTitles.key(faction, score));
            factions.appendTag(entry);
        }
        tag.setTag("Factions", factions);
        if (force || changes != null || !tag.equals(HUD_SNAPSHOTS.get(id))) {
            HUD_SNAPSHOTS.put(id, tag);
            if (changes != null) {
                tag = (NBTTagCompound) tag.copy();
                tag.setTag("Changes", changes);
            }
            send(player, ALLEGIANCE_WINDOW, tag);
        }
    }

    static void updateSiegeHud(EntityPlayerMP player) {
        NBTTagCompound status = TerritoryCapture.hud(player);
        status.setInteger("Dimension", player.dimension);
        if (!status.equals(SIEGE_HUD.put(player.getUniqueID(), status))) send(player, SIEGE_WINDOW, status);
    }

    static void updateQuestIndicators(EntityPlayerMP player) {
        NBTTagCompound tag = MilitaryQuests.indicatorSnapshot(player);
        if (!tag.equals(QUEST_INDICATORS.put(player.getUniqueID(), tag))) send(player, QUEST_INDICATORS_WINDOW, tag);
    }

    static void removeReputationHud(UUID player) {
        FactionOffice.clearConfirmation(player);
        SIEGE_HUD.remove(player);
        HUD_SNAPSHOTS.remove(player);
        RESOURCES.remove(player);
        QUEST_INDICATORS.remove(player);
        CAMPAIGN_REQUESTS.remove(player);
    }

    static void drain() {
        if (PENDING.isEmpty()) return;
        for (Object playerEntry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP) playerEntry;
            Pending batch = PENDING.remove(player.getUniqueID());
            if (batch == null || batch.sender != player || !player.isEntityAlive()) continue;
            if (batch.titles != null && player.openContainer == player.inventoryContainer) {
                AlignmentTitles.request(player, batch.titles.value, batch.titles.preset, batch.titles.transaction == 1);
            }
            if (batch.faction != null && player.openContainer == player.inventoryContainer) {
                MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
                long now = MilitaryEconomy.now();
                if (now >= account.nextFactionRequest || FactionOffice.matchesConfirmation(account.owner, batch.faction.preset)) {
                    account.nextFactionRequest = now + 5;
                    FactionOffice.action(player, batch.faction.preset);
                }
            }
            if (batch.travel != null && player.openContainer == player.inventoryContainer) {
                String result = SettlementTravel.travel(player, batch.travel.preset);
                if ("travel_arrived".equals(result)) TerritoryAtlas.center(player, null, null);
                TerritoryAtlas.send(player, -1, result);
            } else if (batch.atlasSite != null && player.openContainer == player.inventoryContainer) {
                String result = TerritoryCapture.resolve(player, batch.atlasSite.preset, batch.atlasSite.value == 1);
                TerritoryAtlas.send(player, -1, result);
            } else if (batch.atlasRenounce != null && player.openContainer == player.inventoryContainer) {
                String result = FactionOffice.requestRenounce(player);
                if (!"faction_confirmation_open".equals(result)) TerritoryAtlas.send(player, -1, result);
            } else if (batch.atlas != null && batch.atlas.action == ATLAS_SYNC) {
                int[] mapPage = atlasMapPage(batch.atlas.preset);
                if (mapPage == null) TerritoryAtlas.sendJourneyMap(player, null, null, 4096);
                else TerritoryAtlas.sendJourneyMap(player, batch.atlas.value, batch.atlas.transaction, mapPage[0], mapPage[1]);
            } else if (batch.atlas != null) {
                int page = batch.atlas.action == ATLAS_OPEN ? batch.atlas.value : -1;
                if (batch.atlas.action == ATLAS_PAN) {
                    TerritoryAtlas.center(player, batch.atlas.preset.isEmpty() ? batch.atlas.value : null,
                            batch.atlas.preset.isEmpty() ? batch.atlas.transaction : null);
                }
                if (batch.atlas.action == ATLAS_REFRESH && !batch.atlas.preset.isEmpty()) TerritoryAtlas.checkTravel(player, batch.atlas.preset);
                if (page >= 0 && player.openContainer instanceof MilitaryContainer) player.closeScreen();
                if (page < 0 || player.openContainer == player.inventoryContainer) TerritoryAtlas.send(player, page, "");
            }
            if (player.openContainer == player.inventoryContainer) {
                if (batch.introduction != null) {
                    if (batch.introduction.value == 0) QuestTraining.introduction(player);
                    else QuestTraining.prompt(player, null);
                }
                if (batch.campaign != null) {
                    UUID id = player.getUniqueID();
                    long now = MilitaryEconomy.now();
                    Long previous = CAMPAIGN_REQUESTS.get(id);
                    if (previous == null || now - previous >= 20) {
                        CAMPAIGN_REQUESTS.put(id, now);
                        NBTTagCompound data = CampaignProgress.snapshot(player);
                        data.setInteger("Request", batch.campaign.value);
                        send(player, CAMPAIGN_WINDOW, data);
                    }
                }
                if (batch.overview != null) {
                    MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
                    long now = MilitaryEconomy.now();
                    if (now >= account.nextFactionOverview) {
                        account.nextFactionOverview = now + 4;
                        FactionOverview.send(player, batch.overview.preset);
                    }
                }
                if (batch.menu != null) {
                    MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
                    long now = MilitaryEconomy.now();
                    if (now - account.lastMenu >= 4) {
                        account.lastMenu = now;
                        ArmyOrders.menu(player);
                    }
                }
                if (batch.order != null) ArmyOrders.issue(player, ArmyOrders.Order.values()[batch.order.value], batch.order.preset, true);
                if (batch.support != null) {
                    MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
                    long now = MilitaryEconomy.now();
                    if (now - account.lastMenu >= 4) {
                        account.lastMenu = now;
                        FireSupportOrders.menu(player, account, batch.support.preset, batch.support.value);
                    }
                }
                if (batch.open != null) open(player);
            }
            if (player.openContainer instanceof MilitaryContainer) {
                deliver((MilitaryContainer)player.openContainer, batch.tab);
                deliver((MilitaryContainer)player.openContainer, batch.roster);
                deliver((MilitaryContainer)player.openContainer, batch.group);
                deliver((MilitaryContainer)player.openContainer, batch.transaction);
            }
        }
        // Drop requests from sessions that disconnected before the game thread handled them.
        PENDING.entrySet().removeIf(entry -> !MinecraftServer.getServer().getConfigurationManager().playerEntityList.contains(entry.getValue().sender));
    }

    static void clear() {
        FactionOffice.clearConfirmations();
        PENDING.clear();
        HUD_SNAPSHOTS.clear();
        RESOURCES.clear();
        QUEST_INDICATORS.clear();
        CAMPAIGN_REQUESTS.clear();
        CAMPAIGN_SNAPSHOTS.set(0);
        CAMPAIGN_TOASTS.set(0);
        CAMPAIGN_PAYLOAD_BYTES.set(0);
        ATLAS_SNAPSHOTS.set(0);
        ATLAS_PAYLOAD_BYTES.set(0);
    }

    private static void deliver(MilitaryContainer container, Request request) {
        if (request != null && container.windowId == request.window) {
            container.action(request.action, request.value, request.transaction, request.preset);
        }
    }

    private static final class Pending {
        Request overview, campaign, introduction;
        final EntityPlayerMP sender;
        Request titles;
        Request open, tab, roster, group, transaction, menu, order, support, atlas, atlasSite, atlasRenounce, travel, faction;

        Pending(EntityPlayerMP sender) { this.sender = sender; }

        Pending enqueue(Request request) {
            if (request.action == TRAINING_INTRO) {
                if (introduction == null || request.value == 0) introduction = request;
            }
            else if (request.action == CAMPAIGN) campaign = request;
            else if (request.action == FACTION_OVERVIEW) overview = request;
            else if (request.action == TITLES) titles = request;
            else if (request.action == OPEN) open = request;
            else if (request.action == TAB) tab = request;
            else if (request.action == ROSTER) roster = request;
            else if (request.action == GROUP_FILTER) group = request;
            else if (request.action == COMMAND_MENU) menu = request;
            else if (request.action == COMMAND_SUPPORT_MENU) support = request;
            else if (request.action == ATLAS_OPEN || request.action == ATLAS_PAN
                    || request.action == ATLAS_REFRESH && !request.preset.isEmpty()
                    || (request.action == ATLAS_REFRESH || request.action == ATLAS_SYNC) && atlas == null) atlas = request;
            else if (request.action == FACTION_EDIT) faction = request;
            else if (request.action == ATLAS_RENOUNCE) atlasRenounce = request;
            else if (request.action == ATLAS_SITE) atlasSite = request;
            else if (request.action == ATLAS_TRAVEL) travel = request;
            else if (request.action == COMMAND_ORDER) {
                if (order == null) order = request;
            }
            else if (transaction == null) transaction = request;
            return this;
        }
    }

    private static boolean hasText(int action) {
        return action == HIRE || action == GROUP_EDIT || action == GROUP_FILTER || action == COMMAND_ORDER
                || action == PLEDGE || action == CAPTURE || action == TRADE
                || action == COMMAND_SUPPORT_MENU || action == ATLAS_SITE || action == CASUALTIES
                || action == ATLAS_TRAVEL || action == ATLAS_PAN || action == ATLAS_SYNC || action == FACTION_EDIT
                || action == TITLES || action == FACTION_OVERVIEW;
    }

    static void open(EntityPlayerMP player) {
        if (QuestTraining.prompt(player, () -> openManagement(player))) return;
        openManagement(player);
    }

    private static void openManagement(EntityPlayerMP player) {
        QuestTraining.event(player, "manage");
        player.openGui(GVCMobPlus.INSTANCE, GUI, player.worldObj, -1, 0, 0);
    }

    static void openRecruitment(EntityPlayerMP player, EntityMilitaryTrader trader) {
        openProvider(player, trader);
    }

    static void openProvider(EntityPlayerMP player, net.minecraft.entity.Entity provider) {
        player.openGui(GVCMobPlus.INSTANCE, GUI, player.worldObj, provider.getEntityId(), 0, 0);
    }

    public static final class Request implements IMessage {
        int window, action, value, transaction;
        String preset;
        public Request() {}
        Request(int window, int action, int value, int transaction, String preset) {
            this.window = window;
            this.action = action;
            this.value = value;
            this.transaction = transaction;
            this.preset = preset;
        }
        @Override public void fromBytes(ByteBuf buffer) {
            window = buffer.readInt();
            action = buffer.readUnsignedByte();
            value = buffer.readInt();
            transaction = buffer.readInt();
            if (action == DISMISS_PERSONNEL) {
                int length = buffer.readUnsignedShort();
                if (length > DISMISSAL_BYTES || length != buffer.readableBytes()) throw new IllegalArgumentException("Invalid dismissal list length");
                preset = buffer.toString(buffer.readerIndex(), length, StandardCharsets.US_ASCII);
                buffer.skipBytes(length);
            } else preset = hasText(action) ? ByteBufUtils.readUTF8String(buffer) : "";
        }
        @Override public void toBytes(ByteBuf buffer) {
            buffer.writeInt(window).writeByte(action).writeInt(value).writeInt(transaction);
            if (action == DISMISS_PERSONNEL) {
                // Forge's string codec only accepts a two-byte VarInt length.
                byte[] ids = preset.getBytes(StandardCharsets.US_ASCII);
                if (ids.length > DISMISSAL_BYTES) throw new IllegalArgumentException("Dismissal list is too long");
                buffer.writeShort(ids.length).writeBytes(ids);
            } else if (hasText(action)) ByteBufUtils.writeUTF8String(buffer, preset);
        }
    }

    public static final class RequestHandler implements IMessageHandler<Request, IMessage> {
        @Override public IMessage onMessage(Request request, MessageContext context) {
            if (request.action < OPEN || request.action > TRAINING_INTRO || request.preset.length() > 20000
                    || request.action == TRAINING_INTRO && (request.window != TRAINING_INTRO_WINDOW
                    || request.value < 0 || request.value > 1 || request.transaction != 0)
                    || request.action == CAMPAIGN && (request.window != CAMPAIGN_WINDOW || request.transaction != 0)
                    || request.action == FACTION_OVERVIEW && (request.window != FACTION_OVERVIEW_WINDOW
                        || !request.preset.isEmpty() && !MilitaryRelations.validId(request.preset))
                    || request.action == TITLES && (request.window != TITLES_WINDOW || request.value < 0
                        || request.transaction < 0 || request.transaction > 1 || request.preset.length() > 96
                        || request.transaction == 0 && !request.preset.isEmpty())
                    || request.action == ATLAS_OPEN && (request.value < 0 || request.value > TerritoryAtlas.SETTLEMENTS_PAGE)
                    || request.action >= ATLAS_REFRESH && request.action <= ATLAS_RENOUNCE && request.window != ATLAS_WINDOW
                    || request.action >= ATLAS_TRAVEL && request.action <= ATLAS_SYNC && request.window != ATLAS_WINDOW
                    || request.action == FACTION_EDIT && (request.window != FACTION_WINDOW || request.preset.length() > 512)
                    || request.action == ATLAS_TRAVEL && request.preset.length() != 36
                    || request.action == ATLAS_REFRESH && !request.preset.isEmpty() && request.preset.length() != 36
                    || request.action == ATLAS_PAN && (Math.abs((long)request.value) > 29998000
                        || Math.abs((long)request.transaction) > 29998000 || !request.preset.isEmpty() && !"center".equals(request.preset))
                    || request.action == ATLAS_SYNC && (Math.abs((long)request.value) > 29998000
                        || Math.abs((long)request.transaction) > 29998000
                        || !request.preset.isEmpty() && atlasMapPage(request.preset) == null)
                    || request.action == CASUALTIES && (request.value < 0 || request.value > 2
                        || request.preset.length() != (request.value == 0 ? 36 : 0))
                    || request.action == DISMISS_PERSONNEL && (request.window <= 0 || request.value < 0 || request.value > 2
                        || request.value == 0 && request.preset.length() != 36
                        || request.value == 1 && request.preset.length() % 37 != 36
                        || request.value == 2 && !request.preset.isEmpty())
                    || request.action == ATLAS_SITE && (request.preset.length() != 36 || request.value < 0 || request.value > 1)
                    || request.action == COMMAND_SUPPORT_MENU && (request.preset.length() > 36 || request.value < 0 || request.value > 512)
                    || request.action == TRADE && (request.window <= 0 || request.value <= 0
                        || request.preset.length() > MilitaryCommerce.BATCH_PAYLOAD_LIMIT)
                    || request.action == HIRE && !MilitaryRelations.validId(request.preset) && !MilitaryVehicles.isCrewOffer(request.preset)
                    || request.action == PLEDGE && !request.preset.isEmpty() && !MilitaryRelations.validId(request.preset)
                    || request.action == COMMAND_ORDER && (request.value < 0 || request.value >= ArmyOrders.Order.values().length
                        || request.preset.length() > 36)
                    || (request.action == CAPTURE || request.action == GROUP_FILTER) && request.preset.length() > 36) return null;
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            PENDING.compute(player.getUniqueID(), (id, previous) ->
                    (previous == null || previous.sender != player ? new Pending(player) : previous).enqueue(request));
            return null;
        }
    }

    public static final class Snapshot implements IMessage {
        private static final int MAX_ATLAS_BYTES = 1024 * 1024;
        int window;
        NBTTagCompound data;
        public Snapshot() {}
        Snapshot(int window, NBTTagCompound data) {
            this.window = window;
            this.data = data;
        }
        @Override public void fromBytes(ByteBuf buffer) {
            window = buffer.readInt();
            if (window != ATLAS_WINDOW && window != FACTION_WINDOW && window != FACTION_OVERVIEW_WINDOW) {
                data = ByteBufUtils.readTag(buffer);
                return;
            }
            int size = buffer.readInt();
            if (size <= 0 || size > MAX_ATLAS_BYTES || size != buffer.readableBytes()) {
                throw new IllegalArgumentException("Invalid atlas snapshot length");
            }
            byte[] payload = new byte[size];
            buffer.readBytes(payload);
            try {
                data = net.minecraft.nbt.CompressedStreamTools.func_152457_a(payload,
                        new net.minecraft.nbt.NBTSizeTracker(4L * MAX_ATLAS_BYTES));
            } catch (java.io.IOException failure) {
                throw new IllegalArgumentException("Invalid atlas snapshot", failure);
            }
        }
        @Override public void toBytes(ByteBuf buffer) {
            int start = buffer.writerIndex();
            buffer.writeInt(window);
            if (window != ATLAS_WINDOW && window != FACTION_WINDOW && window != FACTION_OVERVIEW_WINDOW) {
                ByteBufUtils.writeTag(buffer, data);
                if (window == CAMPAIGN_WINDOW || window == CAMPAIGN_TOAST_WINDOW) {
                    AtomicLong packets = window == CAMPAIGN_WINDOW ? CAMPAIGN_SNAPSHOTS : CAMPAIGN_TOASTS;
                    packets.incrementAndGet();
                    CAMPAIGN_PAYLOAD_BYTES.addAndGet(buffer.writerIndex() - start);
                }
                return;
            }
            try {
                byte[] payload = net.minecraft.nbt.CompressedStreamTools.compress(data);
                buffer.writeInt(payload.length);
                buffer.writeBytes(payload);
                if (window == ATLAS_WINDOW) {
                    ATLAS_SNAPSHOTS.incrementAndGet();
                    ATLAS_PAYLOAD_BYTES.addAndGet(buffer.writerIndex() - start);
                }
            } catch (java.io.IOException failure) {
                throw new IllegalStateException("Could not encode atlas snapshot", failure);
            }
        }
    }

    public static final class SnapshotHandler implements IMessageHandler<Snapshot, IMessage> {
        @Override public IMessage onMessage(Snapshot message, MessageContext context) {
            GVCMobPlus.proxy.handleMilitarySnapshot(message.window, message.data);
            return null;
        }
    }
}
