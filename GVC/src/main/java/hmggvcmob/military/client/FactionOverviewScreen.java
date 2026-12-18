package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.TroopSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class FactionOverviewScreen extends GvcoDestinationScreen {
    private static final String PREFIX = "gvc.faction.overview.";
    private static final String[] TABS = {"profile", "infantry", "vehicles"};
    private static final RenderItem ITEMS = new RenderItem();
    private static final int FACTION_ROW = 18;
    private static final Map<String, int[]> SCROLL = new HashMap<>();
    private static WeakReference<World> previousWorld = new WeakReference<>(null);
    private static String previousFaction = "";
    private static int previousTab, previousList;

    private final List<DetailLine> lines = new ArrayList<>();
    private final Map<String, NBTTagCompound> details = new HashMap<>();
    private NBTTagCompound summary;
    private NBTTagList factions = new NBTTagList();
    private String selected = previousFaction;
    private int tab = previousTab, listScroll = previousList, scroll;
    private int left, top, wide, tall, listWidth, contentX, contentY, contentWidth, bottom;
    private int refreshTicks, attempts;
    private boolean pending = true;

    public static void open() {
        Minecraft client = Minecraft.getMinecraft();
        if (client.thePlayer == null) return;
        if (client.theWorld != previousWorld.get()) {
            previousWorld = new WeakReference<>(client.theWorld);
            previousFaction = "";
            previousTab = previousList = 0;
            SCROLL.clear();
        }
        client.displayGuiScreen(new FactionOverviewScreen());
    }

    public static void receive(Minecraft client, NBTTagCompound packet) {
        if (client.currentScreen instanceof FactionOverviewScreen) {
            ((FactionOverviewScreen)client.currentScreen).accept(packet);
        }
    }

    @Override public void initGui() {
        wide = Math.min(660, width - 16);
        tall = Math.min(570, height - 16);
        left = (width - wide) / 2;
        top = (height - tall) / 2;
        bottom = top + tall - 8;
        listWidth = Math.min(154, Math.max(91, wide / 3));
        contentX = left + listWidth + 15;
        contentY = top + 72;
        contentWidth = left + wide - contentX - 13;
        addMenuButton(left + wide - 65, top + 4, 59);
        int tabWidth = (contentWidth - 4) / TABS.length;
        for (int i = 0; i < TABS.length; i++) buttonList.add(new FieldMenuStyle.Button(i,
                contentX + i * (tabWidth + 2), top + 49, tabWidth, 16, label(TABS[i])));
        if (summary == null && attempts == 0) request("");
        rebuild();
    }

    private void request(String faction) {
        MilitaryNetwork.request(MilitaryNetwork.FACTION_OVERVIEW_WINDOW, MilitaryNetwork.FACTION_OVERVIEW, 0, 0, faction);
        pending = true;
        refreshTicks = 30;
        attempts++;
    }

    @Override public void updateScreen() {
        if (pending && --refreshTicks <= 0 && attempts < 3) request(summary == null ? "" : selected);
    }

    private void accept(NBTTagCompound packet) {
        if (packet.hasKey("Factions")) {
            summary = packet;
            factions = packet.getTagList("Factions", 10);
            if (find(selected) == null) selected = factions.getCompoundTagAt(0).getString("Id");
            ensureSelectionVisible();
            attempts = 0;
            if (!selected.isEmpty()) request(selected);
            else pending = false;
        } else {
            details.put(packet.getString("Faction"), packet);
            if (packet.getString("Faction").equals(selected)) pending = false;
        }
        rebuild();
    }

    private NBTTagCompound find(String faction) {
        for (int index = 0; index < factions.tagCount(); index++) {
            NBTTagCompound row = factions.getCompoundTagAt(index);
            if (row.getString("Id").equals(faction)) return row;
        }
        return null;
    }

    private void ensureSelectionVisible() {
        for (int index = 0; index < factions.tagCount(); index++) if (selected.equals(factions.getCompoundTagAt(index).getString("Id"))) {
            if (index < listScroll) listScroll = index;
            else if (index >= listScroll + visibleFactions()) listScroll = index - visibleFactions() + 1;
            return;
        }
    }

    private void rebuild() {
        if (fontRendererObj == null) return;
        lines.clear();
        NBTTagCompound faction = find(selected), dossier = details.get(selected);
        if (faction == null) line(label(summary == null ? "loading" : "empty"), FieldMenuStyle.MUTED);
        else if (tab == 0) profile(faction, dossier);
        else if (dossier == null || dossier.getBoolean("Unavailable")) {
            line(label(dossier == null ? "loading" : "empty"), FieldMenuStyle.MUTED);
        } else if (tab == 1) infantry(dossier);
        else vehicles(dossier);
        scroll = Math.min(offsets()[tab], lastDetailOffset());
        for (Object button : buttonList) if (button instanceof FieldMenuStyle.Button) {
            FieldMenuStyle.Button field = (FieldMenuStyle.Button)button;
            if (field.id >= 0 && field.id < TABS.length) field.selected = field.id == tab;
        }
    }

    private void profile(NBTTagCompound faction, NBTTagCompound dossier) {
        line(I18n.format("gvc.atlas.standing", I18n.format(faction.getString("AlignmentTitle")), faction.getInteger("Score")), FieldMenuStyle.INK);
        boolean pledged = selected.equals(summary.getString("Allegiance"));
        line(label(pledged ? "pledged" : faction.getBoolean("Commissioned") ? "commissioned" : "unaligned"), FieldMenuStyle.MUTED);
        if (faction.getBoolean("Pledging") && !pledged) line(I18n.format("gvc.atlas.pledge_threshold", faction.getInteger("PledgeRequired")), FieldMenuStyle.MUTED);
        line(I18n.format("gvc.atlas." + (faction.getBoolean("Trade") ? "trade" : "trade_closed")), FieldMenuStyle.MUTED);
        if (faction.getInteger("Tier") > 0) {
            line(I18n.format("gvc.atlas.recruit_threshold", faction.getInteger("Tier"), faction.getInteger("RecruitRequired")), FieldMenuStyle.MUTED);
        } else line(I18n.format("gvc.atlas.recruitment_closed"), FieldMenuStyle.MUTED);
        if (!faction.getString("Description").isEmpty()) {
            gap();
            line(faction.getString("Description"), FieldMenuStyle.INK);
        }
        if (!faction.getString("Lore").isEmpty()) {
            gap();
            line(faction.getString("Lore"), FieldMenuStyle.INK);
        }
        gap();
        line(label("territory"), FieldMenuStyle.GOLD);
        if (dossier == null) line(label("loading"), FieldMenuStyle.MUTED);
        else {
            line(label("site_count", dossier.getInteger("SiteCount")), FieldMenuStyle.MUTED);
            NBTTagList sites = dossier.getTagList("Sites", 10);
            for (int i = 0; i < sites.tagCount(); i++) {
                NBTTagCompound site = sites.getCompoundTagAt(i);
                String value = label("site", SettlementNames.name(site), site.getInteger("X"), site.getInteger("Z"));
                if (site.getBoolean("RegionalHub")) value += " \u00b7 " + I18n.format("gvc.atlas.regional_hub");
                if (site.getBoolean("Contested")) value += " · " + I18n.format("gvc.atlas.contested");
                lines.add(new DetailLine(value, FieldMenuStyle.INK, Collections.emptyList(), site));
                if (!site.getString("Authority").isEmpty())
                    line(I18n.format("gvc.atlas.regional_authority", site.getString("Authority")), FieldMenuStyle.MUTED);
            }
        }
        gap();
        line(label("diplomacy"), FieldMenuStyle.GOLD);
        NBTTagList diplomacy = faction.getTagList("Diplomacy", 10);
        for (int i = 0; i < diplomacy.tagCount(); i++) {
            NBTTagCompound relation = diplomacy.getCompoundTagAt(i);
            line(I18n.format("gvc.atlas.relation", relation.getString("Name"), I18n.format("gvc.atlas." + relation.getString("State"))), FieldMenuStyle.INK);
        }
    }

    private void infantry(NBTTagCompound dossier) {
        NBTTagList units = dossier.getTagList("Units", 10);
        if (units.tagCount() == 0) line(label("no_infantry"), FieldMenuStyle.MUTED);
        for (int i = 0; i < units.tagCount(); i++) {
            NBTTagCompound row = units.getCompoundTagAt(i);
            if (i != 0) gap();
            line(row.getString("Name"), FieldMenuStyle.GOLD);
            String role = label("role." + row.getString("Role"));
            String skill = row.getInteger("Skill") == 0 ? label("skill.varies") : label("skill."
                    + TroopSkill.values()[Math.min(TroopSkill.values().length, row.getInteger("Skill")) - 1].name().toLowerCase(Locale.ROOT));
            line(label("unit_profile", role, row.getInteger("Tier"), row.getInteger("Rank"), skill), FieldMenuStyle.INK);
            line(row.getString("Description"), FieldMenuStyle.INK);
            if (!row.getBoolean("Recruitable")) line(label("roster_only"), FieldMenuStyle.MUTED);
            else {
                line(label("hire_terms", row.getInteger("Price"), row.getInteger("Required")), FieldMenuStyle.MUTED);
                requirements(row, "at_recruiter");
            }
            List<ItemStack> equipment = items(row.getTagList("Equipment", 10));
            for (int start = 0, fit = Math.max(1, contentWidth / 19); start < equipment.size(); start += fit) {
                lines.add(new DetailLine("", FieldMenuStyle.INK, equipment.subList(start, Math.min(start + fit, equipment.size())), null));
            }
        }
    }

    private void vehicles(NBTTagCompound dossier) {
        NBTTagList vehicles = dossier.getTagList("Vehicles", 10);
        if (vehicles.tagCount() == 0) line(label("no_vehicles"), FieldMenuStyle.MUTED);
        else line(label("vehicle_availability"), FieldMenuStyle.MUTED);
        String category = "";
        for (int i = 0; i < vehicles.tagCount(); i++) {
            NBTTagCompound row = vehicles.getCompoundTagAt(i);
            if (!category.equals(row.getString("Category"))) {
                category = row.getString("Category");
                gap();
                line(I18n.format("gvc.vehicle.category." + category), FieldMenuStyle.GOLD);
            }
            ItemStack item = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Item"));
            if (item == null) continue;
            lines.add(new DetailLine(item.getDisplayName(), FieldMenuStyle.INK, Collections.singletonList(item), null));
            int required = row.getInteger("Required");
            if (required > Integer.MIN_VALUE) line(label("standing_required", required), FieldMenuStyle.MUTED);
            requirements(row, row.getBoolean("Command") ? "command_depot" : "at_vehicle_dealer");
        }
    }

    private void requirements(NBTTagCompound row, String outlet) {
        String lock = row.getString("Restriction");
        if (!lock.isEmpty()) line(I18n.format("denied".equals(lock) ? "gvc.atlas.trade_closed" : "gvc.military.result." + lock), FieldMenuStyle.RED);
        line(label(outlet) + (row.getBoolean("Allegiance") ? " · " + label("requires_allegiance") : ""), FieldMenuStyle.MUTED);
    }

    private static List<ItemStack> items(NBTTagList rows) {
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < rows.tagCount(); i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(rows.getCompoundTagAt(i));
            if (stack != null) result.add(stack);
        }
        return result;
    }

    private void line(String value, int color) {
        if (value.isEmpty()) return;
        for (Object wrapped : fontRendererObj.listFormattedStringToWidth(value, contentWidth)) {
            lines.add(new DetailLine((String)wrapped, color, Collections.emptyList(), null));
        }
    }

    private void gap() { lines.add(new DetailLine("", 0, Collections.emptyList(), null)); }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, left, top, wide, tall, 24);
        fontRendererObj.drawString(label("title"), left + 9, top + 9, FieldMenuStyle.INK);
        FieldMenuStyle.recess(left + 7, top + 30, listWidth + 2, bottom - top - 30);
        String hint = drawFactions(mouseX, mouseY);
        NBTTagCompound faction = find(selected);
        if (faction != null) {
            FactionInsignia.drawIdentity(faction, contentX, top + 28, 18);
            drawShort(faction.getString("Name"), contentX + 24, top + 34, contentWidth - 24, FieldMenuStyle.GOLD);
        }
        FieldMenuStyle.recess(contentX - 3, contentY - 4, contentWidth + 12, bottom - contentY + 4);
        ItemStack hovered = drawDetails(mouseX, mouseY);
        scrollbar(left + listWidth + 6, top + 34, visibleFactions() * FACTION_ROW,
                listScroll, Math.max(0, factions.tagCount() - visibleFactions()));
        scrollbar(contentX + contentWidth + 3, contentY, bottom - contentY - 4, scroll, lastDetailOffset());
        super.drawScreen(mouseX, mouseY, partialTick);
        if (hovered != null) renderToolTip(hovered, mouseX, mouseY);
        else if (!hint.isEmpty()) drawHoveringText(Collections.singletonList(hint), mouseX, mouseY, fontRendererObj);
        else drawButtonHint(mouseX, mouseY);
    }

    private String drawFactions(int mouseX, int mouseY) {
        String hint = "";
        for (int i = 0; i < visibleFactions() && listScroll + i < factions.tagCount(); i++) {
            NBTTagCompound row = factions.getCompoundTagAt(listScroll + i);
            int y = top + 33 + i * FACTION_ROW;
            boolean hover = mouseX >= left + 8 && mouseX < left + listWidth + 5 && mouseY >= y && mouseY < y + FACTION_ROW;
            boolean active = row.getString("Id").equals(selected);
            if (active || hover) drawRect(left + 8, y, left + listWidth + 4, y + FACTION_ROW - 1, active ? 0xFF4E5242 : 0xFF353C32);
            if (active) drawRect(left + 8, y, left + 10, y + FACTION_ROW - 1, row.getInteger("Color") | 0xFF000000);
            FactionInsignia.drawIdentity(row, left + 12, y + 2, 14);
            String name = row.getString("Name");
            if (drawShort(name, left + 29, y + 5, listWidth - 28, active ? FieldMenuStyle.GOLD : FieldMenuStyle.INK) && hover) hint = name;
        }
        return hint;
    }

    private ItemStack drawDetails(int mouseX, int mouseY) {
        ItemStack hovered = null;
        int y = contentY;
        for (int i = scroll; i < lines.size(); i++) {
            DetailLine line = lines.get(i);
            int height = line.height();
            if (y + height > bottom - 3) break;
            if (line.site != null) AtlasSymbol.of(line.site).draw(contentX + 7, y + 8, line.site.getInteger("Color"));
            for (int j = 0; j < line.items.size(); j++) {
                ItemStack stack = line.items.get(j);
                int x = contentX + j * 19;
                GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
                try {
                    RenderHelper.enableGUIStandardItemLighting();
                    ITEMS.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y + 1);
                } finally {
                    GL11.glPopAttrib();
                }
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 18) hovered = stack;
            }
            if (!line.text.isEmpty()) {
                int indent = line.items.isEmpty() ? (line.site == null ? 0 : 17) : 21;
                drawShort(line.text, contentX + indent, y + (indent == 0 ? 1 : 5), contentWidth - indent, line.color);
            }
            y += height;
        }
        return hovered;
    }

    private static void scrollbar(int x, int y, int height, int position, int last) {
        if (last <= 0 || height < 12) return;
        int thumb = Math.max(10, height / (last + 1));
        int top = y + (height - thumb) * position / last;
        drawRect(x, y, x + 2, y + height, FieldMenuStyle.LINE);
        drawRect(x, top, x + 2, top + thumb, FieldMenuStyle.GOLD);
    }

    private boolean drawShort(String value, int x, int y, int available, int color) {
        boolean clipped = fontRendererObj.getStringWidth(value) > available;
        String shown = clipped ? fontRendererObj.trimStringToWidth(value, Math.max(0, available - 9)) + "..." : value;
        fontRendererObj.drawString(shown, x, y, color);
        return clipped;
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id >= 0 && button.id < TABS.length) {
            tab = button.id;
            rebuild();
        } else super.actionPerformed(button);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (button == 0 && x >= left + 8 && x < left + listWidth + 5 && y >= top + 33 && y < top + 33 + visibleFactions() * FACTION_ROW) {
            int index = listScroll + (y - top - 33) / FACTION_ROW;
            String id = factions.getCompoundTagAt(index).getString("Id");
            if (!id.isEmpty() && !id.equals(selected)) {
                selected = id;
                attempts = 0;
                request(id);
                rebuild();
            }
        }
        super.mouseClicked(x, y, button);
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int step = wheel > 0 ? -3 : 3;
        if (x >= left + 7 && x < contentX - 4 && y >= top + 30 && y < bottom) {
            listScroll = Math.max(0, Math.min(Math.max(0, factions.tagCount() - visibleFactions()), listScroll + step));
        } else if (x >= contentX - 3 && x < left + wide && y >= contentY - 4 && y < bottom) scrollDetails(step);
    }

    @Override protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_NEXT) scrollDetails(key == Keyboard.KEY_PRIOR ? -8 : 8);
        else super.keyTyped(character, key);
    }

    private void scrollDetails(int step) {
        scroll = Math.max(0, Math.min(lastDetailOffset(), scroll + step));
        offsets()[tab] = scroll;
    }

    private int[] offsets() { return SCROLL.computeIfAbsent(selected, id -> new int[TABS.length]); }

    private int visibleFactions() { return Math.max(1, (bottom - top - 34) / FACTION_ROW); }

    private int lastDetailOffset() {
        int last = lines.size(), room = bottom - contentY - 3;
        while (last > 0 && (room -= lines.get(last - 1).height()) >= 0) last--;
        return Math.min(last, Math.max(0, lines.size() - 1));
    }

    @Override public void onGuiClosed() {
        previousFaction = selected;
        previousTab = tab;
        previousList = listScroll;
        super.onGuiClosed();
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private static String label(String key, Object... args) { return I18n.format(PREFIX + key, args); }

    private static final class DetailLine {
        final String text;
        final int color;
        final List<ItemStack> items;
        final NBTTagCompound site;

        DetailLine(String text, int color, List<ItemStack> items, NBTTagCompound site) {
            this.text = text;
            this.color = color;
            this.items = items;
            this.site = site;
        }

        int height() { return !items.isEmpty() ? 20 : site != null ? 17 : text.isEmpty() ? 5 : 11; }
    }
}
