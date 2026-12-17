
package hmggvcmob.military.client;

import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.MilitaryContainer;
import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.MilitarySupplies;
import hmggvcmob.military.TroopSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.text.NumberFormat;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;

public final class MilitaryScreen extends GuiContainer {
    private static final int WIDTH = 288, HEIGHT = 234;
    private static final int INK = 0xEEEBDD, MUTED = 0xBABDAC, GOLD = 0xE7CE87;
    private static final int GREEN = 0x9BCD96, YELLOW = 0xEAC36F, RED = 0xF09885;
    private static final int PANEL = 0xFF343C33, INSET = 0xFF292F29;
    private static final int LINE = 0xFF576354, PICKED = 0xFF4B5947;
    private static final int LIST_X = 11, LIST_Y = 65, LIST_W = 125, ROW_H = 21, SCROLL_X = 138;
    private static final int RIGHT = 150;
    private static final ResourceLocation ICONS = new ResourceLocation("gvcmob:textures/gui/military_icons.png");
    private static final int OVERVIEW = 0, PERSONNEL = 1, TREASURY = MilitaryContainer.TREASURY,
            SUPPLIES = MilitaryContainer.SUPPLIES, VEHICLES = MilitaryContainer.VEHICLES, JOURNAL = MilitaryContainer.JOURNAL;
    private static final int OPEN_DISMISSAL = 67, DISMISS_SELECTED = 68, DISMISS_ALL_AWAY = 69, CLOSE_DISMISSAL = 78;
    private static final int[] TABS = {OVERVIEW, PERSONNEL, VEHICLES, TREASURY, SUPPLIES, JOURNAL};
    private static final String[] TAB_KEYS = {"overview", "personnel", "vehicles", "treasury", "supplies", "quests"};
    private static final String[] FILTERS = {"everyone", "deployed", "away", "losses"};
    private static final int[] QUICK = {100, 500, 1000};
    private static int lastTab;
    private static int requestedTab = -1;
    private static long requestTime;
    private static WeakReference<WorldClient> lastWorld = new WeakReference<>(null);
    private static RosterPosition lastPersonnel = new RosterPosition();
    private static RosterPosition lastVehicles = new RosterPosition();

    private final MilitaryContainer container;
    private final boolean recruiting;
    private NBTTagCompound snapshot = new NBTTagCompound();
    private NBTTagCompound selected;
    private String selectedId = "";
    private String feedback = "";
    private GuiTextField amount, groupName;
    private NumberFormat numbers;
    private int tab, filter, offset, ticks, transaction, pending, confirmAmount;
    private boolean grouping, dragging, restoreRoster = true;
    private int previewAmount = -1;
    private int[] previewDenominations = {};
    private String preview = "", portraitId = "";
    private EntityMilitaryUnit portrait;
    private List<String> hover = Collections.emptyList();
    private final Set<String> selectedUnits = new LinkedHashSet<>();
    private final Set<String> dismissalSelection = new LinkedHashSet<>();
    private boolean dismissing, savedGrouping;
    private int savedFilter, savedOffset, dismissalAction = -1, dismissalCount;
    private boolean organization, allegianceView;
    private int serviceTab = MilitaryContainer.RECRUIT;
    private final net.minecraft.client.renderer.entity.RenderItem itemRender = new net.minecraft.client.renderer.entity.RenderItem();
    private final QuestPanel journal = new QuestPanel();
    private int groupOffset, nameAction = -1, confirmation = -1;
    private int crewOffset;
    private String selectedGroup = "-";

    public MilitaryScreen(EntityPlayer player, int trader) {
        this(new MilitaryContainer(player, trader));
    }

    public MilitaryScreen(MilitaryContainer container) {
        super(container);
        this.container = container;
        recruiting = container.isRecruitment();
        if (!recruiting) {
            trackWorld();
            tab = requestedTab >= 0 && System.currentTimeMillis() - requestTime < 5000 ? requestedTab : lastTab;
            requestedTab = -1;
            restorePosition();
        }
        xSize = WIDTH;
        ySize = HEIGHT;
    }

    static void open(int tab) {
        trackWorld();
        requestedTab = tab;
        requestTime = System.currentTimeMillis();
        MilitaryNetwork.request(0, MilitaryNetwork.OPEN, 0);
    }

    private static void trackWorld() {
        WorldClient world = Minecraft.getMinecraft().theWorld;
        if (lastWorld.get() == world) return;
        lastWorld = new WeakReference<>(world);
        lastTab = OVERVIEW;
        requestedTab = -1;
        lastPersonnel = new RosterPosition();
        lastVehicles = new RosterPosition();
    }

    private RosterPosition position() { return tab == VEHICLES ? lastVehicles : lastPersonnel; }

    private void restorePosition() {
        RosterPosition saved = position();
        offset = saved.offset;
        selectedId = saved.id;
        if (tab == PERSONNEL) {
            filter = saved.filter;
            grouping = saved.grouping;
            selectedGroup = saved.group;
            groupOffset = saved.groupOffset;
            organization = saved.organization;
        }
    }

    private void savePosition() {
        if (recruiting || !hasList() || dismissing) return;
        RosterPosition saved = position();
        saved.offset = offset;
        saved.id = selectedId;
        if (tab == PERSONNEL) {
            saved.filter = filter;
            saved.grouping = grouping;
            saved.group = selectedGroup;
            saved.groupOffset = groupOffset;
            saved.organization = organization;
        }
    }

    private static final class RosterPosition {
        int offset, filter, groupOffset;
        String id = "", group = "-";
        boolean grouping, organization;
    }

    void resumeService(NBTTagCompound data, int sequence, int view) {
        snapshot = data;
        transaction = sequence;
        priorRole = data.getString("Role");
        serviceTab = view;
        if (questView()) journal.reconcile();
        request(MilitaryNetwork.TAB, serviceTab);
        if (hasList()) requestRoster();
        refreshControls();
    }

    public void applySnapshot(int window, NBTTagCompound data) {
        if (inventorySlots.windowId != window || data == null) return;
        boolean hadAwayPersonnel = outOfArea() > 0;
        snapshot = data;
        if (recruiting && priorRole.isEmpty() && !snapshot.getString("Role").isEmpty()) {
            priorRole = snapshot.getString("Role");
            if (snapshot.getBoolean("CanBuy") || snapshot.getBoolean("CanSell")) {
                openMerchant();
                return;
            }
            if (!snapshot.getBoolean("CanRecruit") && snapshot.getBoolean("QuestsEnabled")) selectService(MilitaryContainer.CONTRACTS);
            else refreshControls();
        }
        if (questView()) journal.reconcile();
        if (hasList() && data.getInteger("View") == (recruiting ? serviceTab : tab)) {
            if (restoreRoster) {
                restoreRoster = false;
                scrollTo(offset);
            } else offset = data.getInteger("Offset");
            String state = selected == null ? "" : selected.getString("State");
            if (offset == data.getInteger("Offset")) reconcileSelection();
            if (!recruiting && tab == PERSONNEL && !organization
                    && !state.equals(selected == null ? "" : selected.getString("State"))) refreshControls();
        }
        if (data.getInteger("Ack") >= pending && pending > 0) {
            feedback = data.getString("Result");
            if ("dismissed".equals(feedback)) dismissalSelection.clear();
            pending = 0;
            refreshControls();
        }
        if (data.hasKey("Groups")) {
            if (group(selectedGroup) == null) selectedGroup = "-";
            groupOffset = Math.min(groupOffset, Math.max(0, groups().tagCount() - 3));
        }
        if (!recruiting && tab == PERSONNEL && !dismissing && hadAwayPersonnel != (outOfArea() > 0)) refreshControls();
    }

    @Override public void initGui() {
        String input = amount == null ? "" : amount.getText();
        String groupInput = groupName == null ? "" : groupName.getText();
        boolean stores = !recruiting && (tab == TREASURY || tab == SUPPLIES);
        boolean overview = !recruiting && tab == OVERVIEW;
        boolean room = hasList() || stores || overview;
        xSize = room ? Math.max(WIDTH, Math.min(stores ? 360 : overview ? 448 : 540, width - 12)) : WIDTH;
        ySize = hasList() ? Math.max(HEIGHT, Math.min(465, height - 6)) : HEIGHT;
        super.initGui();
        Locale locale = Locale.forLanguageTag(mc.getLanguageManager().getCurrentLanguage().getLanguageCode().replace('_', '-'));
        numbers = NumberFormat.getNumberInstance(locale);
        numbers.setMaximumFractionDigits(2);
        amount = new GuiTextField(fontRendererObj, guiLeft + 157 + rightShift(), guiTop + 69, 113, 15);
        amount.setMaxStringLength(7);
        amount.setText(input);
        groupName = new GuiTextField(fontRendererObj, guiLeft + 156 + rightShift(), guiTop + 127, 115, 16);
        groupName.setMaxStringLength(32);
        groupName.setText(groupInput);
        container.positionInventory(tab, (xSize - WIDTH) / 2, ySize - HEIGHT);
        if (hasList()) requestRoster();
        refreshControls();
    }

    private int rightShift() { return (xSize - WIDTH) * 2 / 3; }
    private int rosterCapacity() { return Math.min(MilitaryContainer.MAX_ROSTER_ROWS, Math.max(1, (ySize - LIST_Y - 27) / ROW_H)); }

    private void refreshControls() {
        buttonList.clear();
        if (recruiting) {
            int left = 10;
            if (snapshot.getBoolean("CanRecruit")) {
                styled(70, left, 28, 51, 17, label("recruit_tab"), -1, serviceTab == MilitaryContainer.RECRUIT);
                left += 53;
            }
            if (snapshot.getBoolean("CanBuy") || snapshot.getBoolean("CanSell")) {
                styled(71, left, 28, 51, 17, label("trade_tab"), -1, false);
                left += 53;
            }
            if (snapshot.getBoolean("QuestsEnabled")) {
                styled(74, left, 28, 49, 17, label("quests"), -1, serviceTab == MilitaryContainer.CONTRACTS);
                left += 51;
            }
            if (snapshot.getBoolean("CanRecruit")) styled(73, left, 28, 58, 17, label("allegiance"), -1, allegianceView);
            if (questView()) {
                journal.controls();
                return;
            }
            if (allegianceView) control(61, 157, 199, 113, 20, label("pledge"));
            else control(20, 157, 199, 113, 20, label("hire"));
            return;
        }
        buttonList.add(GvcoDestinationScreen.menuButton(guiLeft + xSize - 61, guiTop + 6, 51));
        for (int i = 0; i < TABS.length; i++) {
            int tabWidth = (xSize - 18) / TABS.length;
            styled(TABS[i], 9 + i * tabWidth, 28, tabWidth - 1, 17, label(TAB_KEYS[i]), -1, tab == TABS[i]);
        }
        if (tab == PERSONNEL) {
            if (dismissing) {
                control(DISMISS_SELECTED, 156, 160, 118, 16, label("dismiss_selected", dismissalSelection.size()));
                control(DISMISS_ALL_AWAY, 156, 180, 118, 16, label("dismiss_all_away", outOfArea()));
                control(CLOSE_DISMISSAL, 156, 200, 118, 16, label("dismiss_back"));
                return;
            }
            if (outOfArea() > 0) styled(OPEN_DISMISSAL, xSize - rightShift() - 144, 6, 80, 16, label("dismiss_personnel"), -1, false);
            control(10, 11, 50, 68, 13, label(FILTERS[filter]));
            control(11, 81, 50, 64, 13, label(grouping ? "grouped" : "individual"));
            control(40, 151, 50, organization ? 67 : 127, 13, label(organization ? "unit_details" : "manage_groups"));
            if (organization) groupControls();
            else {
                if (selected != null && "casualty".equals(selected.getString("State"))) {
                    control(75, 156, 198, 118, 15, label("remove_casualty"));
                }
                control(76, 9, 218, 132, 15, label("clear_casualties"));
                control(77, 148, 218, 129, 15, label(snapshot.getBoolean("AutoClearCasualties") ? "auto_clear_on" : "auto_clear_off"));
            }
        } else if (tab == TREASURY) {
            control(12, 42, 84, 91, 16, label("deposit_stack"));
            control(13, 17, 108, 116, 16, label("deposit_all_coins"));
            for (int i = 0; i < QUICK.length; i++) control(30 + i, 157 + i * 38, 87, 36, 13, number(QUICK[i]));
            control(14, 157, 114, 113, 17, label("withdraw"));
        } else if (tab == SUPPLIES) {
            control(15, 17, 108, 56, 16, label("deposit_one"));
            control(16, 77, 108, 56, 16, label("full_stack"));
        } else if (tab == JOURNAL) journal.controls();
    }

    private void groupControls() {
        control(41, 221, 50, 16, 13, "<");
        control(42, 240, 50, 16, 13, ">");
        control(43, 259, 50, 16, 13, "+");
        if (nameAction >= 0) {
            control(44, 155, 151, 56, 16, label("save"));
            control(45, 215, 151, 57, 16, label("cancel"));
            return;
        }
        control(46, 154, 167, 59, 13, label("view_group"));
        control(47, 216, 167, 57, 13, label("assign_group"));
        control(48, 154, 181, 59, 13, label("set_leader"));
        control(49, 216, 181, 57, 13, label("quick_slot"));
        control(50, 154, 195, 59, 13, label("rename"));
        control(51, 216, 195, 57, 13, label("delete_group"));
        control(52, 154, 209, 28, 13, "↑");
        control(53, 185, 209, 28, 13, "↓");
        control(54, 216, 209, 57, 13, label("clear_leader"));
    }

    private void control(int id, int x, int y, int width, int height, String title) {
        styled(id, x, y, width, height, title, -1, false);
    }

    private void styled(int id, int x, int y, int width, int height, String title, int icon, boolean active) {
        buttonList.add(new DeskButton(id, guiLeft + x + (id >= 10 && id < 80 && id != 66
                && (id < 70 || id > 74) && x >= 148 && !questView() ? rightShift() : 0),
                guiTop + y + (id == 76 || id == 77 ? ySize - HEIGHT : 0), width, height, title, icon, active));
    }

    private void switchTab(int selected) {
        if (dismissing && selected != PERSONNEL) closeDismissal();
        if (tab == selected) return;
        savePosition();
        tab = lastTab = selected;
        this.selected = null;
        restorePosition();
        restoreRoster = true;
        feedback = "";
        confirmAmount = 0;
        confirmation = -1;
        nameAction = -1;
        amount.setFocused(false);
        request(MilitaryNetwork.TAB, tab);
        initGui();
    }

    @Override protected void actionPerformed(GuiButton button) {
        int id = button.id;
        if (id == GvcoDestinationScreen.MENU_BUTTON) {
            mc.thePlayer.closeScreen();
            GvcoMenuScreen.open();
            return;
        }
        if (recruiting && id >= 70 && id <= 74) {
            if (id == 71) openMerchant();
            else selectService(MilitaryContainer.RECRUIT + id - 70);
            return;
        }
        if (questView() && id >= 90 && id <= 94) {
            journal.action(id);
            return;
        }
        if (!recruiting && (id == VEHICLES || id <= JOURNAL)) {
            switchTab(id);
            return;
        }
        if (id == OPEN_DISMISSAL && pending == 0 && outOfArea() > 0) {
            openDismissal();
        } else if (id == CLOSE_DISMISSAL) {
            if (pending == 0) closeDismissal();
        } else if (id == DISMISS_SELECTED || id == DISMISS_ALL_AWAY) {
            dismissPersonnel(id == DISMISS_ALL_AWAY);
        } else if (id == 10) {
            filter = (filter + 1) % FILTERS.length;
            scrollTo(0);
            refreshControls();
        } else if (id == 11) {
            grouping = !grouping;
            scrollTo(0);
            refreshControls();
        } else if (id == 40) {
            organization = !organization;
            nameAction = -1;
            if (organization && grouping) {
                grouping = false;
                scrollTo(0);
            }
            refreshControls();
        } else if (id >= 75 && id <= 77) {
            transact(MilitaryNetwork.CASUALTIES, id - 75, id == 75 ? selectedId : "");
        } else if (id >= 41 && id <= 54) {
            groupAction(id);
        } else if (id == 60 || id == 61) {
            factionAction(id);
        } else if (id == 12) {
            transact(MilitaryNetwork.DEPOSIT_COINS, -1, "");
        } else if (id == 13) {
            transact(MilitaryNetwork.ALL_COINS, 0, "");
        } else if (id == 14) {
            withdraw();
        } else if (id == 15 || id == 16) {
            transact(MilitaryNetwork.DEPOSIT_FOOD, id == 15 ? 1 : -1, "");
        } else if (id == 20 && selected != null && offerReason(selected).isEmpty()) {
            transact(MilitaryNetwork.HIRE, 0, selectedId);
        } else if (id >= 30 && id < 30 + QUICK.length) {
            amount.setText(Integer.toString(QUICK[id - 30]));
            confirmAmount = 0;
            feedback = "";
        }
    }

    private int outOfArea() { return snapshot.getInteger("Dismissible"); }

    private static boolean dismissible(NBTTagCompound row) {
        return row != null && row.getBoolean("Dismissible");
    }

    private void openDismissal() {
        savedFilter = filter;
        savedGrouping = grouping;
        savedOffset = offset;
        dismissalSelection.clear();
        if (dismissible(selected)) dismissalSelection.add(selectedId);
        filter = 2;
        grouping = false;
        dismissing = true;
        feedback = "";
        scrollTo(0);
        refreshControls();
    }

    private void closeDismissal() {
        dismissing = false;
        dismissalAction = -1;
        dismissalSelection.clear();
        filter = savedFilter;
        grouping = savedGrouping;
        feedback = "";
        offset = savedOffset;
        requestRoster();
        refreshControls();
    }

    private void dismissPersonnel(boolean all) {
        int count = all ? outOfArea() : dismissalSelection.size();
        if (!dismissing || pending != 0 || count <= 0) return;
        int action = all ? 2 : count == 1 ? 0 : 1;
        if (dismissalAction != action || dismissalCount != count) {
            dismissalAction = action;
            dismissalCount = count;
            feedback = "";
            return;
        }
        dismissalAction = -1;
        transact(MilitaryNetwork.DISMISS_PERSONNEL, action, all ? "" : String.join(",", dismissalSelection));
    }

    private void groupAction(int id) {
        if (id == 41 || id == 42) {
            groupOffset = Math.max(0, Math.min(Math.max(0, groups().tagCount() - 3), groupOffset + (id == 41 ? -3 : 3)));
        } else if (id == 43 || id == 50) {
            nameAction = id == 43 ? 0 : 1;
            NBTTagCompound current = group(selectedGroup);
            groupName.setText(id == 43 || current == null ? "" : current.getString("Name"));
            groupName.setFocused(true);
            refreshControls();
        } else if (id == 44) {
            saveGroupName();
        } else if (id == 45) {
            nameAction = -1;
            refreshControls();
        } else if (id == 46) {
            String filter = snapshot.getString("GroupFilter");
            MilitaryNetwork.request(inventorySlots.windowId, MilitaryNetwork.GROUP_FILTER, 0, 0,
                    selectedGroup.equals(filter) ? "all" : selectedGroup);
        } else if (id == 47 && !selectedUnits.isEmpty()) {
            transact(MilitaryNetwork.GROUP_EDIT, 3, selectedGroup + "|" + String.join(",", selectedUnits));
        } else if (id == 48 && selectedUnits.size() == 1) {
            transact(MilitaryNetwork.GROUP_EDIT, 4, selectedGroup + "|" + selectedUnits.iterator().next());
        } else if (id == 49) {
            NBTTagCompound row = group(selectedGroup);
            if (row != null) transact(MilitaryNetwork.GROUP_EDIT, 6, selectedGroup + "|" + (row.getInteger("Slot") + 1) % 9);
        } else if (id == 51) {
            if (confirmation == id) {
                transact(MilitaryNetwork.GROUP_EDIT, 2, selectedGroup);
                confirmation = -1;
            } else {
                confirmation = id;
                feedback = "confirm_delete_group";
            }
        } else if (id == 52 || id == 53) {
            transact(MilitaryNetwork.GROUP_EDIT, 5, selectedGroup + (id == 52 ? "|up" : "|down"));
        } else if (id == 54) {
            transact(MilitaryNetwork.GROUP_EDIT, 4, selectedGroup + "|");
        }
    }

    private void saveGroupName() {
        String name = groupName.getText().trim();
        if (name.isEmpty() || pending != 0) return;
        transact(MilitaryNetwork.GROUP_EDIT, nameAction, nameAction == 0 ? name : selectedGroup + "|" + name);
        nameAction = -1;
        refreshControls();
    }

    private void factionAction(int id) {
        if (id == 60) {
            allegianceView = !allegianceView;
            confirmation = -1;
            feedback = "";
            refreshControls();
        } else {
            confirmation = -1;
            transact(MilitaryNetwork.PLEDGE, 0, snapshot.getString("FactionId"));
        }
    }

    private void withdraw() {
        int value = withdrawal();
        if (value <= 0 || value > snapshot.getInteger("MaxWithdrawal")) {
            feedback = "amount";
        } else if (value > snapshot.getLong("Currency")) {
            feedback = "funds";
        } else if (confirmAmount != value) {
            confirmAmount = value;
            feedback = "confirm_withdraw";
        } else {
            confirmAmount = 0;
            transact(MilitaryNetwork.WITHDRAW, value, "");
        }
    }

    private void transact(int action, int value, String id) {
        if (pending != 0 || inventorySlots.windowId == 0) return;
        feedback = "";
        pending = ++transaction;
        MilitaryNetwork.request(inventorySlots.windowId, action, value, pending, id);
    }

    private void request(int action, int value) {
        if (inventorySlots.windowId != 0) MilitaryNetwork.request(inventorySlots.windowId, action, value);
    }

    private void scrollTo(int requested) {
        offset = Math.max(0, Math.min(maxScroll(), requested));
        requestRoster();
    }

    private void requestRoster() {
        int flags = tab == PERSONNEL && !recruiting ? filter << 10 | (grouping ? 4096 : 0) : 0;
        request(MilitaryNetwork.ROSTER, offset | flags | rosterCapacity() << 13);
    }

    private int maxScroll() {
        return Math.max(0, snapshot.getInteger("Total") - rosterCapacity());
    }

    private boolean hasList() { return recruiting ? serviceTab == MilitaryContainer.RECRUIT : tab == PERSONNEL || tab == VEHICLES; }

    private String priorRole = "";

    private void openMerchant() {
        if (pending == 0) mc.displayGuiScreen(new MerchantScreen(container, snapshot, transaction));
    }

    private boolean questView() {
        return recruiting ? serviceTab == MilitaryContainer.CONTRACTS : tab == JOURNAL;
    }

    private void selectService(int service) {
        serviceTab = service;
        allegianceView = service == MilitaryContainer.ALLEGIANCE;
        confirmation = -1;
        feedback = "";
        request(MilitaryNetwork.TAB, service);
        if (questView()) journal.reconcile();
        initGui();
    }

    private NBTTagList rows() { return snapshot.getTagList("Rows", 10); }
    private NBTTagList groups() { return snapshot.getTagList("Groups", 10); }
    private NBTTagList factions() { return snapshot.getTagList("Factions", 10); }

    private NBTTagCompound group(String id) { return findRow(groups(), id); }
    private NBTTagCompound faction(String id) { return findRow(factions(), id); }

    private static NBTTagCompound findRow(NBTTagList list, String id) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            if (id.equals(row.getString("Id"))) return row;
        }
        return null;
    }

    private void reconcileSelection() {
        NBTTagList rows = rows();
        for (int index = 0; index < rows.tagCount(); index++) {
            NBTTagCompound row = rows.getCompoundTagAt(index);
            if (row.getString("Id").equals(selectedId)) {
                selected = row;
                return;
            }
        }
        select(rows.tagCount() == 0 ? null : rows.getCompoundTagAt(0));
    }

    private void select(NBTTagCompound row) {
        String id = row == null ? "" : row.getString("Id");
        if (!id.equals(selectedId)) crewOffset = 0;
        selected = row;
        selectedId = id;
        feedback = "";
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int x = Mouse.getEventX() * width / mc.displayWidth - guiLeft;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1 - guiTop;
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && hasList() && x >= LIST_X && x < SCROLL_X + rightShift() + 8 && y >= LIST_Y && y < LIST_Y + ROW_H * rosterCapacity()) {
            scrollTo(offset + (wheel < 0 ? 1 : -1));
        } else if (wheel != 0 && !recruiting && tab == VEHICLES && selected != null
                && x >= RIGHT + rightShift() && y >= 125 && y < ySize - 10) {
            int total = selected.getTagList("CrewMembers", 10).tagCount();
            crewOffset = Math.max(0, Math.min(total - crewCapacity(), crewOffset + (wheel < 0 ? 1 : -1)));
        } else if (wheel != 0 && !recruiting && tab == PERSONNEL && organization && !dismissing
                && x >= 150 + rightShift() && y >= 64 && y < 106) {
            groupOffset = Math.max(0, Math.min(Math.max(0, groups().tagCount() - 3), groupOffset + (wheel < 0 ? 1 : -1)));
        }
    }

    @Override public void updateScreen() {
        super.updateScreen();
        ticks++;
        if (!recruiting && pending == 0 && ticks % 8 == 1 && snapshot.getInteger("View") != tab) request(MilitaryNetwork.TAB, tab);
        if (recruiting && pending == 0 && ticks % 8 == 1 && snapshot.getInteger("View") != serviceTab) request(MilitaryNetwork.TAB, serviceTab);
        amount.updateCursorCounter();
        groupName.updateCursorCounter();
        NBTTagCompound group = group(selectedGroup), pledge = faction(snapshot.getString("FactionId"));
        boolean custom = group != null && !"-".equals(selectedGroup);
        boolean ready = pending == 0;
        if (questView()) journal.update();
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton)entry;
            if (!(button instanceof DeskButton)) continue;
            switch (button.id) {
                case 12: button.enabled = pending == 0 && depositCount(0) > 0; break;
                case 13: button.enabled = pending == 0 && (snapshot.getLong("CarriedCoins") > 0 || depositCount(0) > 0); break;
                case 14:
                    button.enabled = pending == 0;
                    button.displayString = confirmAmount > 0 ? label("confirm") : label("withdraw");
                    break;
                case 15:
                case 16: button.enabled = pending == 0 && depositCount(1) > 0 && snapshot.getInteger("FoodDeposit") > 0; break;
                case 20:
                    button.enabled = pending == 0 && selected != null && offerReason(selected).isEmpty();
                    button.displayString = selected == null ? label("hire") : label("hire_for", number(selected.getLong("Price")));
                    break;
                case 11: button.enabled = !organization; break;
                case 75: case 76: case 77: button.enabled = pending == 0; break;
                case OPEN_DISMISSAL: button.enabled = ready && outOfArea() > 0; break;
                case DISMISS_SELECTED:
                    button.enabled = ready && !dismissalSelection.isEmpty();
                    button.displayString = label(dismissalAction == 0 || dismissalAction == 1 ? "confirm_action" : "dismiss_selected",
                            dismissalSelection.size());
                    break;
                case DISMISS_ALL_AWAY:
                    button.enabled = ready && outOfArea() > 0;
                    button.displayString = label(dismissalAction == 2 ? "confirm_action" : "dismiss_all_away", outOfArea());
                    break;
                case CLOSE_DISMISSAL: button.enabled = ready; break;
                case 41: button.enabled = groupOffset > 0; break;
                case 42: button.enabled = groupOffset + 3 < groups().tagCount(); break;
                case 43: button.enabled = ready && groups().tagCount() - 1 < snapshot.getInteger("GroupLimit"); break;
                case 46:
                    button.enabled = group != null;
                    button.displayString = label(selectedGroup.equals(snapshot.getString("GroupFilter")) ? "view_all" : "view_group");
                    break;
                case 47: button.enabled = ready && group != null && !selectedUnits.isEmpty(); break;
                case 48: button.enabled = ready && custom && selectedUnits.size() == 1; break;
                case 49:
                    button.enabled = ready && custom;
                    button.displayString = label("slot_number", group == null || group.getInteger("Slot") == 0 ? "–" : group.getInteger("Slot"));
                    break;
                case 50: case 51: case 52: case 53: case 54:
                    button.enabled = ready && custom;
                    if (button.id == 51) button.displayString = label(confirmation == 51 ? "confirm_action" : "delete_group");
                    break;
                case 61:
                    button.enabled = ready && pledge != null && pledge.getBoolean("CanPledge")
                            && !snapshot.getString("Allegiance").equals(pledge.getString("Id")) && snapshot.getLong("AllegianceWait") == 0;
                    button.displayString = I18n.format("gvc.faction.office.pledge_service");
                    break;
                default: break;
            }
        }
    }

    @Override protected void keyTyped(char character, int key) {
        if (dismissing && key == 1) {
            if (pending == 0) closeDismissal();
            return;
        }
        if (!recruiting && key == 15) {
            int current = 0;
            while (current < TABS.length - 1 && TABS[current] != tab) current++;
            switchTab(TABS[(current + (isShiftKeyDown() ? TABS.length - 1 : 1)) % TABS.length]);
            return;
        }
        if (!recruiting && tab == PERSONNEL && organization && !dismissing && nameAction >= 0 && groupName.isFocused()) {
            if (key == 28 || key == 156) saveGroupName();
            else if (key == 1) {
                nameAction = -1;
                refreshControls();
            } else groupName.textboxKeyTyped(character, key);
            return;
        }
        if (tab == TREASURY && !recruiting && amount.isFocused() && key != 1) {
            if (key == 28 || key == 156) {
                withdraw();
                return;
            }
            if (amount.textboxKeyTyped(character, key)) {
                if (confirmAmount != withdrawal()) confirmAmount = 0;
                if (pending == 0) feedback = "";
                return;
            }
        }
        super.keyTyped(character, key);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        int relativeX = x - guiLeft, relativeY = y - guiTop;
        if (questView() && button == 0 && journal.click(relativeX, relativeY)) return;
        if (!recruiting && tab == PERSONNEL && organization && !dismissing && button == 0) {
            if (nameAction >= 0) groupName.mouseClicked(x, y, button);
            if (inside(relativeX - rightShift(), relativeY, 153, 65, 122, 39)) {
                int index = groupOffset + (relativeY - 65) / 13;
                if (index < groups().tagCount()) {
                    selectedGroup = groups().getCompoundTagAt(index).getString("Id");
                    nameAction = -1;
                    confirmation = -1;
                    feedback = "";
                    refreshControls();
                }
                return;
            }
        }
        if (hasList() && button == 0 && relativeY >= LIST_Y && relativeY < LIST_Y + ROW_H * rosterCapacity()) {
            if (relativeX >= SCROLL_X + rightShift() && relativeX < 147 + rightShift() && maxScroll() > 0) {
                dragging = true;
                drag(relativeY);
                return;
            }
            if (relativeX >= LIST_X && relativeX < LIST_X + LIST_W + rightShift()) {
                int index = (relativeY - LIST_Y) / ROW_H;
                if (index < rows().tagCount()) {
                    NBTTagCompound row = rows().getCompoundTagAt(index);
                    select(row);
                    if (dismissing) {
                        dismissalAction = -1;
                        if (!isCtrlKeyDown()) dismissalSelection.clear();
                        if (dismissible(row) && !dismissalSelection.remove(selectedId)
                                && dismissalSelection.size() < MilitaryNetwork.MAX_DISMISSAL_SELECTION) dismissalSelection.add(selectedId);
                        return;
                    }
                    if (!recruiting && tab == PERSONNEL && !organization) refreshControls();
                    if (!recruiting && tab == PERSONNEL && organization && !grouping && "active".equals(row.getString("State"))) {
                        if (!isCtrlKeyDown()) selectedUnits.clear();
                        if (!selectedUnits.add(selectedId)) selectedUnits.remove(selectedId);
                    }
                }
                return;
            }
        }
        if (!recruiting && tab == TREASURY) amount.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long duration) {
        if (dragging) drag(y - guiTop);
        else super.mouseClickMove(x, y, button, duration);
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        if (dragging && button == 0) {
            dragging = false;
            drag(y - guiTop);
            return;
        }
        super.mouseMovedOrUp(x, y, button);
    }

    private void drag(int y) {
        int next = (int)Math.round((y - LIST_Y - 7) * (double)maxScroll() / Math.max(1, ROW_H * rosterCapacity() - 15));
        if (next != offset) scrollTo(next);
    }

    @Override public void onGuiClosed() {
        if (dismissing) {
            filter = savedFilter;
            grouping = savedGrouping;
            offset = savedOffset;
            dismissing = false;
        }
        savePosition();
        if (!recruiting) lastTab = tab;
        super.onGuiClosed();
    }

    @Override public void drawScreen(int x, int y, float partialTicks) {
        hover = Collections.emptyList();
        super.drawScreen(x, y, partialTicks);
        if (!hover.isEmpty()) drawHoveringText(hover, x, y, fontRendererObj);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        FieldMenuStyle.frame(mc, guiLeft, guiTop, xSize, ySize, 27);
        if (hasList() || allegianceView) background(149 + rightShift(), LIST_Y, xSize - 10, ySize - 10, PANEL);
        if (questView()) {
            background(9, 66, 145, 223, PANEL);
            background(149, 66, 278, 223, PANEL);
        }
        if (!recruiting && (tab == TREASURY || tab == SUPPLIES)) {
            background(9, 51, 140 + rightShift(), 131, PANEL);
            background(149 + rightShift(), 51, xSize - 9, 131, PANEL);
            slot(17, 84);
            for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) slot(61 + (xSize - WIDTH) / 2 + column * 18, 145 + ySize - HEIGHT + row * 18);
            for (int column = 0; column < 9; column++) slot(61 + (xSize - WIDTH) / 2 + column * 18, 203 + ySize - HEIGHT);
            if (tab == TREASURY) amount.drawTextBox();
        }
    }

    private void background(int x, int y, int right, int bottom, int color) {
        drawRect(guiLeft + x, guiTop + y, guiLeft + right, guiTop + bottom, color);
    }

    private void slot(int x, int y) {
        background(x - 1, y - 1, x + 17, y + 17, LINE);
        background(x, y, x + 16, y + 16, INSET);
    }

    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        emblem(recruiting ? PERSONNEL : OVERVIEW, 10, 7);
        title(recruiting ? label("role." + (priorRole.isEmpty() ? "quartermaster" : priorRole)) : label("title"), 31, 11,
                !recruiting && outOfArea() > 0 && tab == PERSONNEL ? xSize - 180 : 151);
        if (recruiting) {
            String coins = label("trade_balance", number(snapshot.getLong("Currency")));
            title(coins, Math.max(174, xSize - 11 - fontRendererObj.getStringWidth(coins)), 11, 135, GOLD);
        }
        if (questView()) journal.draw(x, y);
        else if (recruiting) roster(x, y);
        else if (tab == OVERVIEW) overview(x, y);
        else if (tab == PERSONNEL || tab == VEHICLES) roster(x, y);
        else if (tab == TREASURY || tab == SUPPLIES) {
            if (tab == TREASURY) treasury(x, y);
            else supplies(x, y);
        }
        if (!recruiting && y >= 28 && y < 45) {
            int tabWidth = (xSize - 18) / TABS.length;
            for (int i = 0; i < TABS.length; i++) {
                if (x >= 9 + i * tabWidth && x < 9 + (i + 1) * tabWidth) {
                    hover = Collections.singletonList(label(TAB_KEYS[i] + "_tip"));
                    break;
                }
            }
        }
    }

    private void overview(int x, int y) {
        long balance = snapshot.getLong("Currency"), wage = snapshot.getLong("Wage");
        long food = snapshot.getLong("Food"), ration = snapshot.getLong("Ration");
        int active = snapshot.getInteger("Active"), deployed = snapshot.getInteger("Deployed"), warnings = snapshot.getInteger("Warnings");
        int cardWidth = (xSize - 32) / 2, right = 20 + cardWidth, reportsY = ySize - 66;
        int cardHeight = Math.max(49, (reportsY - 70) / 2);
        card(12, 56, cardWidth, cardHeight, TREASURY, label("account_balance"), number(balance), label("coins"));
        card(right, 56, cardWidth, cardHeight, PERSONNEL, label("army_size"), number(active), label("number_deployed", number(deployed)));
        card(12, 63 + cardHeight, cardWidth, cardHeight, OVERVIEW, label("daily_wages"), number(daily(wage)), label("coins_day"));
        card(right, 63 + cardHeight, cardWidth, cardHeight, SUPPLIES, label("food_reserve"), number(food), label("food_day", number(daily(ration))));

        drawRect(12, reportsY, xSize - 12, ySize - 11, INSET);
        boolean critical = active > 0 && (wage > balance || ration > food);
        double foodDays = days(food, ration);
        double wageDays = days(balance, wage);
        double runway = Math.min(foodDays, wageDays);
        int color = critical ? RED : warnings > 0 || active > 0 && runway < 2 ? YELLOW : GREEN;
        String readiness = active == 0 ? label("no_personnel")
                : critical ? label("critical") : warnings > 0 || runway < 2 ? label("low_reserves") : label("ready");
        emblem(active == 0 ? PERSONNEL : color == GREEN ? 5 : 4, 20, reportsY + 6);
        title(readiness, 40, reportsY + 10, xSize - 68, active == 0 ? MUTED : color);
        if (active == 0) {
            wrapped(label("visit_trader"), 22, reportsY + 31, xSize - 44, 2, MUTED);
        } else {
            title(label("food_runway", time(foodDays)), 22, reportsY + 28, cardWidth);
            title(label("wage_runway", time(wageDays)), right, reportsY + 28, cardWidth);
            drawRect(22, ySize - 23, xSize - 24, ySize - 18, 0xFF414940);
            int progress = (int)(Math.min(7, runway) / 7 * (xSize - 46));
            drawRect(22, ySize - 23, 22 + progress, ySize - 18, 0xFF000000 | color);
        }
        if (inside(x, y, 12, reportsY, xSize - 24, 55) && active > 0) {
            hint(label("warn_count", number(warnings)), label("food_runway", realTime(foodDays)),
                    label("wage_runway", realTime(wageDays)), label("day_tip"));
        }
    }

    private void card(int x, int y, int w, int h, int icon, String heading, String value, String unit) {
        drawRect(x, y, x + w, y + h, PANEL);
        drawRect(x, y, x + w, y + 1, LINE);
        emblem(icon, x + 6, y + 5);
        title(heading, x + 26, y + 9, w - 32);
        title(value, x + 9, y + h - 23, w - 17, GOLD);
        title(unit, x + 9, y + h - 11, w - 18, MUTED);
    }

    private void roster(int x, int y) {
        NBTTagList rows = rows();
        boolean vehicles = !recruiting && tab == VEHICLES;
        if (recruiting) {
            NBTTagCompound faction = faction(snapshot.getString("FactionId"));
            String factionName = snapshot.getString("FactionLabel");
            if (faction != null) FactionInsignia.drawIdentity(faction, 12, 47, 11);
            title(factionName, 27, 49, 121, MUTED);
            if (faction != null) {
                title(label("faction_score", I18n.format(faction.getString("AlignmentTitle")), number(faction.getInteger("Score"))), RIGHT, 47, 125, MUTED);
            }
        }
        if (rows.tagCount() == 0) {
            drawRect(LIST_X, LIST_Y, LIST_X + (LIST_W + rightShift()), LIST_Y + 49, INSET);
            wrapped(label(recruiting ? "no_offers" : vehicles ? "empty_vehicles" : "empty_roster"), LIST_X + 8, LIST_Y + 8,
                    (LIST_W + rightShift()) - 16, 3, MUTED);
        }
        for (int i = 0; i < Math.min(rows.tagCount(), rosterCapacity()); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int rowY = LIST_Y + i * ROW_H;
            String identifier = row.getString("Id");
            boolean active = dismissing ? dismissalSelection.contains(identifier)
                    : !recruiting && !vehicles && organization ? selectedUnits.contains(identifier) : identifier.equals(selectedId);
            boolean pointed = inside(x, y, LIST_X, rowY, (LIST_W + rightShift()), ROW_H);
            drawRect(LIST_X, rowY, LIST_X + (LIST_W + rightShift()), rowY + ROW_H - 1, active || pointed ? PICKED : INSET);
            if (active) drawRect(LIST_X, rowY, LIST_X + 2, rowY + ROW_H - 1, 0xFFE7CE87);
            emblem(vehicles ? 7 : row.getInteger("Capacity") > 0 ? 6 : PERSONNEL, LIST_X + 5, rowY + 2);
            String name = vehicles ? vehicleName(row) : row.hasKey("Crew") ? itemName(row) : row.getString("Name");
            int count = row.getInteger("Count");
            if (count > 1) name = label("unit_count", name, number(count));
            title(name, LIST_X + 24, rowY + 3, 97 + rightShift(), INK);
            String sub = recruiting
                    ? row.hasKey("Crew") ? label("crew_offer_row", number(row.getLong("Price")))
                        : label("offer_row", number(row.getInteger("Tier")), number(row.getLong("Price")))
                    : vehicles ? vehicleStatus(row) : label("status_row", number(row.getInteger("Tier")), status(row));
            int tint = recruiting ? offerColor(row) : vehicles ? vehicleStatusColor(row) : statusColor(row);
            title(sub, LIST_X + 24, rowY + 13, 97 + rightShift(), tint);
            if (pointed && vehicles) hint(name, sub, lastLocation(row));
            else if (pointed) {
                String location = location(row);
                if (recruiting || location.isEmpty()) hint(name, sub, recruiting ? offerHint(row) : assignment(row));
                else hint(name, sub, assignment(row), location);
            }
        }
        int track = ROW_H * rosterCapacity();
        drawRect((SCROLL_X + rightShift()), LIST_Y, (SCROLL_X + rightShift()) + 6, LIST_Y + track, INSET);
        int total = snapshot.getInteger("Total");
        int thumb = Math.min(track, Math.max(15, track * rosterCapacity() / Math.max(1, total)));
        int top = LIST_Y + (maxScroll() == 0 ? 0 : offset * (track - thumb) / maxScroll());
        drawRect((SCROLL_X + rightShift()) + 1, top, (SCROLL_X + rightShift()) + 5, top + thumb, LINE);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(rightShift(), 0, 0);
            if (vehicles && selected != null) vehicleDetails(selected, x - rightShift(), y);
            else if (vehicles) wrapped(label("pick_vehicle"), 157, LIST_Y + 9, 111, 3, MUTED);
            else if (recruiting && allegianceView) allegiancePanel();
            else if (dismissing) dismissalPanel();
            else if (!recruiting && organization) organizationPanel(x - rightShift(), y);
            else if (selected != null) details(selected, x - rightShift(), y);
            else wrapped(label(recruiting ? "pick_offer" : "pick_unit"), 157, LIST_Y + 9, 111, 3, MUTED);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private String vehicleName(NBTTagCompound row) {
        String name = row.getString("Name");
        if (!name.isEmpty()) return name;
        String id = row.getString("Id");
        return label("vehicle_reference", id.substring(0, Math.min(8, id.length())));
    }

    private String vehicleStatus(NBTTagCompound row) {
        return label(row.getBoolean("Destroyed") ? "vehicle_destroyed" : row.getBoolean("Loaded") ? "deployed" : "unloaded_personnel");
    }

    private int vehicleStatusColor(NBTTagCompound row) {
        return row.getBoolean("Destroyed") ? RED : row.getBoolean("Loaded") ? GREEN : MUTED;
    }

    private int crewCapacity() { return Math.max(1, (ySize - 161) / 19); }

    private void vehicleDetails(NBTTagCompound row, int x, int y) {
        int detailWidth = xSize - rightShift() - 169;
        wrapped(vehicleName(row), 157, 72, detailWidth, 2, GOLD);
        title(vehicleStatus(row), 157, 96, detailWidth, vehicleStatusColor(row));
        title(lastLocation(row), 157, 108, detailWidth, MUTED);
        if (inside(x, y, 152, 70, detailWidth + 5, 51)) hint(vehicleName(row), vehicleStatus(row), lastLocation(row), row.getString("Id"));
        NBTTagList crew = row.getTagList("CrewMembers", 10);
        int first = Math.min(crewOffset, Math.max(0, crew.tagCount() - crewCapacity()));
        title(label("vehicle_crew", crew.tagCount()), 157, 126, detailWidth, INK);
        for (int i = first; i < crew.tagCount() && i < first + crewCapacity(); i++) {
            NBTTagCompound member = crew.getCompoundTagAt(i);
            int top = 139 + (i - first) * 19;
            String name = member.getString("Name");
            String role = member.getBoolean("Passenger") ? label("vehicle_passenger")
                    : label("vehicle_seat", member.getInteger("Seat") + 1);
            String status = label(member.getBoolean("Loaded") ? "deployed" : "unloaded_personnel");
            drawRect(155, top, 159 + detailWidth, top + 18, INSET);
            title(name, 158, top + 1, detailWidth, INK);
            title(role + " / " + status, 158, top + 10, detailWidth, MUTED);
            if (inside(x, y, 155, top, detailWidth + 4, 18)) hint(name, role, status, assignmentLabel(member.getString("Assignment")));
        }
        if (crew.tagCount() > crewCapacity()) {
            title(label("vehicle_crew_page", first + 1, first + crewCapacity(), crew.tagCount()), 157, ySize - 18, detailWidth, MUTED);
        }
    }

    private void dismissalPanel() {
        title(label("dismiss_personnel"), 157, 72, 116, GOLD);
        title(label("out_of_area_count", outOfArea()), 157, 87, 116, INK);
        if (dismissalAction >= 0) {
            wrapped(label("dismiss_warning", dismissalCount), 157, 104, 116, 5, YELLOW);
        } else if (!feedback.isEmpty()) {
            wrapped(result(feedback), 157, 104, 116, 5, feedbackColor());
        } else {
            wrapped(label("dismiss_selection_tip"), 157, 104, 116, 5, MUTED);
        }
    }

    private void icon(NBTTagCompound row, int x, int y, float scale) {
        renderItemIcon(ItemStack.loadItemStackFromNBT(row.getCompoundTag("Stack")), x, y, scale);
    }

    private void renderItemIcon(ItemStack item, int x, int y, float scale) {
        if (item == null) return;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 0);
            GL11.glScalef(scale, scale, 1);
            net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), item, 0, 0);
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        } finally {
            GL11.glPopMatrix();
        }
    }

    private String itemName(NBTTagCompound row) {
        if (row.hasKey("CustomName")) return row.getString("CustomName");
        ItemStack stack = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Stack"));
        return stack == null ? "?" : stack.getDisplayName();
    }

    private final class QuestPanel {
        private String selected = "";
        private boolean accepted, confirming;
        private int page;

        NBTTagList rows() {
            return snapshot.getTagList(recruiting && !accepted ? "QuestOffers" : "Contracts", 10);
        }

        NBTTagCompound current() { return findRow(rows(), selected); }

        void reconcile() {
            NBTTagList rows = rows();
            page = Math.max(0, Math.min(page, (rows.tagCount() - 1) / 6));
            if (current() == null) {
                selected = rows.tagCount() == 0 ? "" : rows.getCompoundTagAt(page * 6).getString("Id");
                confirming = false;
            }
        }

        void controls() {
            if (recruiting) {
                styled(90, 11, 48, 62, 15, label("quest_offers"), -1, !accepted);
                styled(91, 76, 48, 66, 15, label("quest_active"), -1, accepted);
            }
            control(92, 152, 204, 122, 18, label(recruiting && !accepted ? "quest_accept" : "quest_abandon"));
            if (recruiting && accepted) control(93, 152, 183, 122, 17, label("quest_report"));
            if (rows().tagCount() > 6) control(94, 11, 204, 130, 16, label("quest_more"));
        }

        void action(int id) {
            if (id == 90 || id == 91 || id == 94) {
                if (id == 94) page = (page + 1) % (Math.max(0, rows().tagCount() - 1) / 6 + 1);
                else {
                    accepted = id == 91;
                    page = 0;
                }
                selected = "";
                feedback = "";
                reconcile();
                refreshControls();
                return;
            }
            if (current() == null) return;
            if (id == 93) transact(MilitaryNetwork.QUEST, 1, selected);
            else if (recruiting && !accepted) transact(MilitaryNetwork.QUEST, 0, selected);
            else if (confirming) {
                confirming = false;
                transact(MilitaryNetwork.QUEST, 2, selected);
            } else confirming = true;
        }

        void update() {
            NBTTagCompound row = current();
            for (Object entry : buttonList) {
                GuiButton button = (GuiButton)entry;
                if (button.id == 92) {
                    button.enabled = pending == 0 && row != null && (!recruiting || accepted || !row.getBoolean("Invalid"));
                    if (confirming) button.displayString = label("confirm_action");
                } else if (button.id == 93) button.enabled = pending == 0 && row != null && row.getBoolean("TurnIn");
            }
        }

        boolean click(int x, int y) {
            if (!inside(x, y, 11, 77, 131, 120)) return false;
            int i = page * 6 + (y - 77) / 20;
            NBTTagList rows = rows();
            if (i < rows.tagCount()) {
                selected = rows.getCompoundTagAt(i).getString("Id");
                confirming = false;
                feedback = "";
            }
            return true;
        }

        void draw(int x, int y) {
            NBTTagList rows = rows();
            boolean offers = recruiting && !accepted;
            title(label(offers ? "quest_available" : "quest_active_count", snapshot.getTagList("Contracts", 10).tagCount(),
                    snapshot.getInteger("QuestLimit")), 11, 69, 129, MUTED);
            if (rows.tagCount() == 0) {
                wrapped(label(!snapshot.getBoolean("QuestsEnabled") ? "quest_disabled" : offers ? "quest_no_offers" : "quest_empty"),
                        15, 88, 121, 4, MUTED);
            }
            for (int i = 0; i < 6 && page * 6 + i < rows.tagCount(); i++) {
                int ry = 77 + i * 20;
                NBTTagCompound row = rows.getCompoundTagAt(page * 6 + i);
                drawRect(11, ry, 142, ry + 19, selected.equals(row.getString("Id")) ? PICKED : INSET);
                title(questName(row), 14, ry + 2, 125, INK);
                title(offers ? label("trade_balance", number(row.getLong("Reward"))) : questStatus(row), 14, ry + 10, 125, MUTED);
            }
            NBTTagCompound row = current();
            if (row != null) {
                title(questName(row), 153, 72, 120, INK);
                title(row.getString("FactionName"), 153, 84, 120, GOLD);
                wrapped(questObjective(row), 153, 96, 119, 3, INK);
                int[] location = row.getIntArray("Location");
                if (location.length == 3) title(label("quest_coordinates", location[0], location[2]), 153, 121, 120, MUTED);
                title(offers ? questProvider(row) : questStatus(row), 153, 132, 120, row.getBoolean("Invalid") ? RED : MUTED);
                title(label("quest_reward", number(row.getLong("Reward")), row.getInteger("ReputationReward")), 153, 143, 120, GOLD);
                NBTTagList rewards = row.getTagList("RewardItems", 10);
                for (int i = 0; i < rewards.tagCount(); i++) {
                    NBTTagCompound reward = rewards.getCompoundTagAt(i);
                    ItemStack stack = ItemStack.loadItemStackFromNBT(reward);
                    if (stack == null) continue;
                    NBTTagCompound icon = new NBTTagCompound();
                    icon.setTag("Stack", reward);
                    int position = 153 + i * 15;
                    icon(icon, position, 155, .75F);
                    if (inside(x, y, position, 155, 14, 14)) hint(label("quest_reward_item", reward.getInteger("RewardCount"), stack.getDisplayName()));
                }
                if (inside(x, y, 151, 70, 126, 84)) {
                    ArrayList<String> lines = new ArrayList<>();
                    lines.add(questName(row));
                    lines.add(questProvider(row));
                    lines.add(questObjective(row));
                    if (location.length == 3) lines.add(label("quest_location", location[0], location[1], location[2], row.getInteger("Dimension")));
                    if (row.getLong("Remaining") >= 0) lines.add(label("quest_remaining", (row.getLong("Remaining") + 1199) / 1200));
                    hover = lines;
                }
            }
            if (!feedback.isEmpty()) title(result(feedback), 11, 223, 262, feedbackColor());
        }

        String questStatus(NBTTagCompound row) {
            return row.getBoolean("Invalid") ? label("quest_invalid") : row.getBoolean("Complete") ? label("quest_complete")
                    : label("quest_progress", row.getInteger("Progress"), row.getInteger("Amount"));
        }

        String questProvider(NBTTagCompound row) {
            String provider = row.getString("Provider");
            return label("quest_provider", row.getBoolean("ProviderRole") ? label("role." + provider) : provider);
        }

        String questObjective(NBTTagCompound row) {
            int amount = row.getInteger("Amount");
            String type = row.getString("Type");
            ItemStack item = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Required"));
            if (item != null) return label("quest_objective." + type, amount, item.getDisplayName());
            if ("HOSTILES".equals(type)) return label("quest_objective.HOSTILES", amount);
            if ("FACTION".equals(type)) return label("quest_objective.FACTION", amount, row.getString("TargetFactionName"));
            if ("UNIT".equals(type)) return label("quest_objective.UNIT", amount,
                    row.getString("Classification").replace('_', ' '), row.getString("TargetFactionName"));
            return label("quest_objective." + type, label("site." + row.getString("TargetType")));
        }

        String questName(NBTTagCompound row) {
            String id = row.getString("Definition"), text = label("quest_name." + id);
            return text.startsWith("gvc.military.gui.") ? questObjective(row) : text;
        }
    }

    private void organizationPanel(int x, int y) {
        for (int index = 0; index < 3 && index + groupOffset < groups().tagCount(); index++) {
            NBTTagCompound row = groups().getCompoundTagAt(index + groupOffset);
            int top = 65 + index * 13;
            boolean active = selectedGroup.equals(row.getString("Id"));
            drawRect(153, top, 275, top + 12, active ? PICKED : INSET);
            title(groupTitle(row), 157, top + 2, 95, active ? GOLD : INK);
            title(number(row.getInteger("Count")), 252, top + 2, 21, MUTED);
            if (inside(x, y, 153, top, 122, 12)) hint(groupTitle(row), label("unit_count", "", row.getInteger("Count")));
        }
        if (nameAction >= 0) {
            title(label(nameAction == 0 ? "new_group" : "rename"), 156, 113, 117, GOLD);
            GL11.glPushMatrix();
            GL11.glTranslatef(-guiLeft - rightShift(), -guiTop, 0);
            groupName.drawTextBox();
            GL11.glPopMatrix();
            return;
        }
        NBTTagCompound row = group(selectedGroup);
        if (row != null) {
            int count = row.getInteger("Count"), capacity = row.getInteger("Capacity");
            boolean warning = capacity > 0 && count > capacity || !"-".equals(selectedGroup)
                    && snapshot.getBoolean("RequireOfficer") && !row.getBoolean("OfficerDeployed");
            title(label("group_deployed", row.getInteger("Deployed"), count), 157, 106, 114, INK);
            String leader = row.getString("Leader");
            title(leader.isEmpty() ? label("no_officer") : label("group_officer", leader, capacity), 157, 117, 114, warning ? RED : MUTED);
            title(label("group_upkeep", number(daily(row.getLong("Wage"))), number(daily(row.getLong("Ration")))),
                    157, 128, 114, MUTED);
            String orders = row.getString("Orders");
            List<String> translated = new ArrayList<>();
            if (!orders.isEmpty()) for (String order : orders.split(",")) {
                translated.add("unassigned".equals(order) ? label("unassigned") : I18n.format("gvc.order.mode." + order));
            }
            title(translated.isEmpty() ? label("no_orders") : String.join(", ", translated), 157, 139, 114, GOLD);
            title(warning ? label("leadership_warning") : label("selected_units", selectedUnits.size()), 157, 151, 114, warning ? RED : INK);
            if (inside(x, y, 151, 105, 126, 58)) {
                ArrayList<String> lines = new ArrayList<>();
                lines.add(groupTitle(row));
                if (!translated.isEmpty()) lines.addAll(translated);
                if (!leader.isEmpty()) lines.add(label("group_officer", leader, capacity));
                NBTTagList roles = row.getTagList("Composition", 10);
                for (int i = 0; i < roles.tagCount(); i++) {
                    NBTTagCompound role = roles.getCompoundTagAt(i);
                    lines.add(label("unit_count", classification(role), role.getInteger("Count")));
                }
                lines.add(label("multiselect_tip"));
                hover = lines;
            }
        }
        if (!feedback.isEmpty()) title(result(feedback), 11, ySize - 16, 134, feedbackColor());
        else title(label("multiselect_short"), 11, ySize - 16, 134, MUTED);
    }

    private static String groupTitle(NBTTagCompound row) {
        return "-".equals(row.getString("Id")) ? label("unassigned_pool") : row.getString("Name");
    }

    private void allegiancePanel() {
        NBTTagCompound row = faction(snapshot.getString("FactionId"));
        if (row == null) return;
        String allegiance = snapshot.getString("Allegiance");
        NBTTagCompound previous = faction(allegiance);
        title(row.getString("Name"), 156, 72, 117, GOLD);
        wrapped(previous == null ? label("unaligned") : label("pledged_to", previous.getString("Name")), 156, 85, 115, 2, INK);
        title(row.getBoolean("Pledging") ? label("pledge_required", number(row.getInteger("PledgeRequired"))) : label("pledge_disabled"),
                156, 106, 116, MUTED);
        title(I18n.format("gvc.faction.office.service_current", number(row.getInteger("PersonalScore"))), 156, 118, 116, INK);
        int tier = row.getInteger("Tier"), next = row.getInteger("NextRecruit");
        title(I18n.format(tier == 0 ? "gvc.faction.office.service_no_tier" : "gvc.faction.office.service_tier", tier),
                156, 130, 116, MUTED);
        if (next <= hmggvcmob.military.MilitaryRelations.MAX_REPUTATION) {
            wrapped(I18n.format("gvc.faction.office.service_next", number(next)), 156, 142, 116, 2, MUTED);
        }
        String message = row.getBoolean("Commissioned") ? label("already_pledged")
                : snapshot.getLong("AllegianceWait") > 0 ? label("pledge_wait")
                : row.getBoolean("CanPledge") ? label("pledge_ready") : label("pledge_unavailable");
        wrapped(message, 156, 162, 116, 2, MUTED);
        if (!feedback.isEmpty()) title(result(feedback), 156, 187, 116, feedbackColor());
    }

    private void details(NBTTagCompound row, int x, int y) {
        if (row.hasKey("Crew")) {
            crewOfferDetails(row, x, y);
            return;
        }
        wrapped(row.getString("Name"), 157, 72, 114, 2, INK);
        title(label("tier", number(row.getInteger("Tier"))), 157, 94, 34, GOLD);
        title(classification(row), 193, 94, 77, MUTED);
        ItemStack weapon = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Weapon"));
        String equipment = weapon == null ? label("no_weapon") : weapon.getDisplayName();
        drawRect(156, 106, 197, 155, INSET);
        drawRect(157, 107, 196, 108, LINE);
        if (recruiting) previewEntity(row, x, y);
        else renderItemIcon(weapon, 166, 119, 1.3F);
        title(label("health", number(row.hasKey("CurrentHealth") ? row.getFloat("CurrentHealth") : row.getFloat("Health"))), 202, 110, 70, INK);
        title(recruiting ? label("armor", number(row.getInteger("Armor"))) : skill(row), 202, 122, 72, MUTED);
        if (row.getInteger("Capacity") > 0) title(label("command", number(row.getInteger("Capacity"))), 202, 134, 72, MUTED);
        else if (!recruiting) title(label("unit_rank", row.getInteger("Rank")), 202, 134, 72, MUTED);
        title(equipment, 157, 158, 113, INK);
        title(label("unit_wage", number(daily(row.getLong("Wage")))), 157, 169, 113, MUTED);
        title(label("unit_ration", number(daily(row.getLong("Ration")))), 157, 180, 113, MUTED);

        if (recruiting) {
            String line = feedback.isEmpty() ? offerHint(row) : result(feedback);
            title(line, 157, 190, 113, feedback.isEmpty() ? offerColor(row) : "hired".equals(feedback) ? GREEN : RED);
        } else if (!"casualty".equals(row.getString("State"))) {
            title(assignment(row), 157, 192, 113, statusColor(row));
            String location = location(row);
            if (!location.isEmpty()) title(location, 157, 204, xSize - rightShift() - 166, MUTED);
            else if (row.hasKey("LeaderName")) title(label("leader", row.getString("LeaderName")), 157, 204, 113, MUTED);
            else if (row.hasKey("Squad") && row.getInteger("Count") == 1) title(label("independent"), 157, 204, 113, MUTED);
        }
        if (inside(x, y, 150, 64, 128, 128)) {
            List<String> lines = new ArrayList<>();
            lines.add(row.getString("Name"));
            lines.add(label("tier_class", number(row.getInteger("Tier")), classification(row)));
            lines.add(equipment);
            if (!row.getString("Description").isEmpty()) lines.addAll(fontRendererObj.listFormattedStringToWidth(row.getString("Description"), 180));
            lines.add(label("range", number(row.getInteger("Range"))));
            lines.add(label("resistance", number(row.getFloat("Resistance") * 100)));
            if (!recruiting) {
                lines.add(skill(row));
                lines.add(label("unit_rank", row.getInteger("Rank")));
                lines.add(assignment(row));
                if (!location(row).isEmpty()) lines.add(location(row));
                if (row.hasKey("LeaderName")) lines.add(label("leader", row.getString("LeaderName")));
                if (row.hasKey("Vehicle")) lines.add(label("unit_vehicle",
                        row.getString("Vehicle").substring(0, Math.min(8, row.getString("Vehicle").length()))));
                if (weapon != null) lines.addAll(weapon.getTooltip(mc.thePlayer, false));
            }
            hover = lines;
        }
    }

    private void crewOfferDetails(NBTTagCompound row, int x, int y) {
        String name = itemName(row);
        wrapped(name, 157, 72, 114, 2, INK);
        icon(row, 157, 96, 1.25F);
        title(label("crew_offer_personnel", number(row.getInteger("Crew"))), 182, 100, 90, INK);
        title(row.getString("CrewPreset"), 157, 119, 113, MUTED);
        title(label("crew_offer_price", number(row.getLong("Price"))), 157, 132, 113, GOLD);
        title(label("unit_wage", number(daily(row.getLong("Wage")))), 157, 149, 113, MUTED);
        title(label("unit_ration", number(daily(row.getLong("Ration")))), 157, 160, 113, MUTED);
        String message = feedback.isEmpty() ? offerHint(row) : result(feedback);
        wrapped(message, 157, 175, 114, 2, feedback.isEmpty() ? offerColor(row) : feedbackColor());
        if (inside(x, y, 156, 69, 117, 69)) {
            hint(name, label("crew_offer_personnel", number(row.getInteger("Crew"))), label("crew_offer_parking"));
        }
    }

    private void previewEntity(NBTTagCompound row, int mouseX, int mouseY) {
        String key = row.getString("Id") + row.getString("Faction") + row.getCompoundTag("Weapon").toString();
        if (!key.equals(portraitId)) {
            portraitId = key;
            portrait = new EntityMilitaryUnit(mc.theWorld);
            portrait.configurePreview(row.getString("Faction"), ItemStack.loadItemStackFromNBT(row.getCompoundTag("Weapon")));
        }
        if (portrait == null) {
            emblem(PERSONNEL, 168, 122);
            return;
        }
        float previousYaw = RenderManager.instance.playerViewY;
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_SCISSOR_BIT);
        try {
            int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor((guiLeft + 156 + rightShift()) * scale, mc.displayHeight - (guiTop + 155) * scale, 41 * scale, 49 * scale);
            // GuiContainer can reach its foreground with depth testing disabled when there are no inventory slots.
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GuiInventory.func_147046_a(177, 151, 20,
                    Math.max(-18, Math.min(18, 175 - mouseX)), Math.max(-10, Math.min(10, 125 - mouseY)), portrait);
        } catch (RuntimeException failedRender) {
            portrait = null;
        } finally {
            RenderManager.instance.playerViewY = previousYaw;
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            while (GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) > depth) GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void treasury(int x, int y) {
        long deposit = depositCount(0) * (long)snapshot.getInteger("CoinDeposit");
        title(label("account_balance"), 17, 58, 116, MUTED);
        title(number(snapshot.getLong("Currency")), 17, 71, 116, GOLD);
        title(label("deposit_value", number(deposit)), 42, 101, 96, MUTED);
        title(label("withdraw_coins"), 157 + rightShift(), 56, 114);
        updatePreview();
        title(preview.isEmpty() ? label("denomination_hint") : preview, 157 + rightShift(), 102, 115, MUTED);
        if (inside(x, y, 157 + rightShift(), 101, 115, 11) && !preview.isEmpty()) hint(label("denominations"), preview);
        if (inside(x, y, 17, 57, 116, 22)) hint(label("account_coins", number(snapshot.getLong("Currency"))));
        if (inside(x, y, 17, 108, 116, 16)) hint(label("all_coins_tip", number(snapshot.getLong("CarriedCoins") + deposit)));
        inventoryCaption();
        footer(feedback.isEmpty() ? label("shift_coins") : result(feedback), feedback.isEmpty() ? MUTED : feedbackColor());
    }

    private void supplies(int x, int y) {
        int details = 157 + rightShift();
        title(label("supply_count", number(snapshot.getLong("Food"))), 17, 58, 117, GOLD);
        title(label("ration_day", number(daily(snapshot.getLong("Ration")))), 17, 71, 117, MUTED);
        long value = depositCount(1) * (long)snapshot.getInteger("FoodDeposit");
        title(label("deposit_value", number(value)), 42, 89, 91, INK);
        title(label("remaining_food"), details, 58, 115);
        title(time(days(snapshot.getLong("Food"), snapshot.getLong("Ration"))), details, 73, 115, GOLD);
        if (value > 0 && snapshot.getLong("Ration") > 0) {
            title(label("adds_time", time(days(value, snapshot.getLong("Ration")))), details, 91, 115, GREEN);
        }
        if (snapshot.getInteger("Warnings") > 0) title(label("supply_warning"), details, 111, 115, YELLOW);
        if (inside(x, y, 17, 84, 116, 17)) hint(label("nutrients"), label("nutrient_tip"));
        if (inside(x, y, details, 58, 115, 42)) hint(label("day_tip"),
                label("food_runway", realTime(days(snapshot.getLong("Food"), snapshot.getLong("Ration")))));
        inventoryCaption();
        footer(feedback.isEmpty() ? label("shift_food") : result(feedback), feedback.isEmpty() ? MUTED : feedbackColor());
    }

    private void inventoryCaption() {
        title(I18n.format("container.inventory"), 61 + (xSize - WIDTH) / 2, 135 + ySize - HEIGHT, 162, MUTED);
    }

    private void footer(String message, int color) {
        title(message, 35 + (xSize - WIDTH) / 2, 223 + ySize - HEIGHT, 241, color);
    }

    private int feedbackColor() {
        switch (feedback) {
            case "deposited": case "supplied": case "withdrawn": case "hired": case "crew_vehicle_hired": case "group_saved":
            case "pledged": case "renounced": case "occupied": case "capture_started": case "capture_cancelled": case "dismissed": return GREEN;
            case "confirm_withdraw": case "confirm_delete_group": return YELLOW;
            default: return RED;
        }
    }

    private int depositCount(int slot) {
        ItemStack stack = container.getSlot(slot).getStack();
        return stack == null ? 0 : stack.stackSize;
    }

    private String assignment(NBTTagCompound row) {
        if (!"active".equals(row.getString("State"))) return status(row);
        return assignmentLabel(row.getString("Assignment"));
    }

    private String assignmentLabel(String order) {
        return order.isEmpty() || order.equals("unassigned") ? label("unassigned") : I18n.format("gvc.order.mode." + order);
    }

    private String skill(NBTTagCompound row) {
        int level = row.getInteger("Skill");
        if (level <= 0 || level > TroopSkill.values().length) return label("skill_unknown");
        return label("skill." + TroopSkill.values()[level - 1].name().toLowerCase(Locale.ROOT));
    }

    private String classification(NBTTagCompound row) {
        String type = row.getString("Classification");
        if (type.isEmpty()) return label("infantry");
        String key = "gvc.military.class." + type;
        String translated = I18n.format(key);
        if (!translated.equals(key)) return translated;
        String plain = type.replace('_', ' ').replace('-', ' ');
        return Character.toUpperCase(plain.charAt(0)) + plain.substring(1);
    }

    private String status(NBTTagCompound row) {
        switch (row.getString("State")) {
            case "casualty": return label("fallen");
            case "deserted": return label("deserted");
            case "invalid": return label("invalid_record");
            default: return label(row.getBoolean("Loaded") ? "deployed" : row.getBoolean("Missing") ? "missing_personnel" : "unloaded_personnel");
        }
    }

    private String location(NBTTagCompound row) {
        if (row.getInteger("Count") != 1 || !("active".equals(row.getString("State")) || "invalid".equals(row.getString("State")))) return "";
        return lastLocation(row);
    }

    private String lastLocation(NBTTagCompound row) {
        int[] position = row.getIntArray("LastLocation");
        if (position.length != 3) return label("unknown_location");
        return label("last_location", position[0], position[1], position[2], row.getInteger("Dimension"));
    }

    private int statusColor(NBTTagCompound row) {
        return !row.getString("State").equals("active") || row.getBoolean("Missing") ? RED : row.getBoolean("Loaded") ? GREEN : MUTED;
    }

    private String offerReason(NBTTagCompound row) {
        String lock = row.getString("Lock");
        if (!lock.isEmpty()) return lock;
        if (Math.max(1, row.getInteger("Crew")) > snapshot.getInteger("Limit") - snapshot.getInteger("Active")) return "limit";
        if (snapshot.getLong("Currency") < row.getLong("Price")) return "funds";
        return "";
    }

    private String offerHint(NBTTagCompound row) {
        String reason = offerReason(row);
        if (reason.equals("reputation_locked")) return row.getInteger("Required") > 1000000 ? label("tier_disabled")
                : label("needs_reputation", number(row.getInteger("Required")));
        return reason.isEmpty() ? label("available") : result(reason);
    }

    private int offerColor(NBTTagCompound row) {
        String reason = offerReason(row);
        return reason.isEmpty() ? GREEN : reason.equals("funds") ? YELLOW : RED;
    }

    private void updatePreview() {
        int value = withdrawal();
        int[] denominations = snapshot.getIntArray("Denominations");
        if (value == previewAmount && Arrays.equals(denominations, previewDenominations)) return;
        previewAmount = value;
        previewDenominations = denominations;
        int[] change = value <= snapshot.getInteger("MaxWithdrawal") ? MilitarySupplies.previewChange(value, denominations) : null;
        StringBuilder breakdown = new StringBuilder();
        if (change != null) {
            for (int i = change.length - 1; i >= 0; i--) {
                if (change[i] == 0) continue;
                if (breakdown.length() > 0) breakdown.append(" + ");
                breakdown.append(number(change[i])).append('×').append(number(denominations[i]));
            }
        }
        preview = breakdown.toString();
    }

    private int withdrawal() {
        try { return Integer.parseInt(amount.getText()); }
        catch (NumberFormatException invalid) { return 0; }
    }

    private double daily(long amount) { return amount * 24000.0 / Math.max(1, snapshot.getInteger("Interval")); }
    private double days(long amount, long rate) { return rate == 0 ? Double.POSITIVE_INFINITY : amount / daily(rate); }
    private String time(double days) {
        if (Double.isInfinite(days)) return label("no_usage");
        if (days < .05) return label("time_short_seconds", number(Math.round(days * 1200)));
        if (days < 1) return label("time_short_minutes", number(days * 20));
        return label("time_days", number(days));
    }
    private String realTime(double days) {
        if (Double.isInfinite(days)) return label("no_usage");
        return label("time_minutes", number(days * 20));
    }

    private String number(double value) { return numbers.format(value); }
    private String number(long value) { return numbers.format(value); }

    private void hint(String... lines) { hover = Arrays.asList(lines); }

    private static boolean inside(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private void title(String value, int x, int y, int width) { title(value, x, y, width, INK); }

    private void title(String value, int x, int y, int width, int color) {
        fontRendererObj.drawString(fit(mc, value, width), x, y, color);
    }

    private void wrapped(String value, int x, int y, int width, int maximum, int color) {
        List<String> lines = fontRendererObj.listFormattedStringToWidth(value, width);
        for (int i = 0; i < Math.min(lines.size(), maximum); i++) {
            String line = lines.get(i);
            if (i == maximum - 1 && i < lines.size() - 1) line += "…";
            title(line, x, y + 10 * i, width, color);
        }
    }

    private static String fit(Minecraft client, String text, int width) {
        return client.fontRenderer.getStringWidth(text) <= width ? text : client.fontRenderer.trimStringToWidth(text, width - 6) + "…";
    }

    static void emblem(int icon, int x, int y) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(ICONS);
        GL11.glColor4f(1, 1, 1, 1);
        Gui.func_146110_a(x, y, icon * 16, 0, 16, 16, 128, 16);
    }

    static String label(String key, Object... args) { return I18n.format("gvc.military.gui." + key, args); }

    private static String result(String key) { return I18n.format("gvc.military.result." + key); }

    private static final class DeskButton extends GuiButton {
        private final int icon;
        private final boolean selected;

        DeskButton(int id, int x, int y, int width, int height, String text, int icon, boolean selected) {
            super(id, x, y, width, height, text);
            this.icon = icon;
            this.selected = selected;
        }

        @Override public void drawButton(Minecraft client, int x, int y) {
            if (!visible) return;
            field_146123_n = inside(x, y, xPosition, yPosition, width, height);
            int face = !enabled ? 0xFF303630 : selected || field_146123_n ? PICKED : PANEL;
            drawRect(xPosition, yPosition, xPosition + width, yPosition + height, LINE);
            drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + height - 1, face);
            if (selected) drawRect(xPosition + 1, yPosition + height - 2, xPosition + width - 1, yPosition + height - 1, 0xFFE7CE87);
            int left = xPosition + (icon < 0 ? 2 : 13);
            if (icon >= 0) {
                GL11.glPushMatrix();
                GL11.glTranslatef(xPosition + 1, yPosition + (height - 10) / 2F, 0);
                GL11.glScalef(.625F, .625F, 1);
                emblem(icon, 0, 0);
                GL11.glPopMatrix();
            }
            if ((id >= 0 && id <= JOURNAL) || (id >= 70 && id <= 74)) {
                drawTabLabel(client);
                return;
            }
            String title = fit(client, displayString, xPosition + width - left - 3);
            if (icon < 0) left = xPosition + (width - client.fontRenderer.getStringWidth(title)) / 2;
            client.fontRenderer.drawString(title, left, yPosition + (height - 8) / 2, enabled ? selected ? GOLD : INK : 0x91988B);
        }

        private void drawTabLabel(Minecraft client) {
            int textWidth = client.fontRenderer.getStringWidth(displayString);
            float scale = textWidth == 0 ? 1F : Math.max(.82F, Math.min(1F, (width - 5F) / textWidth));
            String text = fit(client, displayString, (int)((width - 4F) / scale));
            float left = xPosition + (width - client.fontRenderer.getStringWidth(text) * scale) / 2F;
            float top = yPosition + (height - 8 * scale) / 2F;
            GL11.glPushMatrix();
            try {
                GL11.glTranslatef(left, top, 0);
                GL11.glScalef(scale, scale, 1);
                client.fontRenderer.drawString(text, 0, 0, enabled ? selected ? GOLD : INK : 0x91988B);
            } finally {
                GL11.glPopMatrix();
            }
        }
    }
}
