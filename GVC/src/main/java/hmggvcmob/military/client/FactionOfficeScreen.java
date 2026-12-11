package hmggvcmob.military.client;

import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.TerritoryAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.Locale;

/** Faction office for founding, pledge applications, diplomacy and crew contracts. */
public final class FactionOfficeScreen extends GuiScreen {
    private static final String[] TABS = {"found", "members", "diplomacy", "crew"};
    private static final String[] EMBLEMS = {"independent", "defense", "insurgents", "company", "boreal", "northline", "orkhon", "dune", "cooperative"};
    private static final String[] UNIFORMS = {"free_company", "maritime", "insurgency", "boreal", "northline", "orkhon", "dunewatch"};
    private static final String[] POLICIES = {"DISALLOWED", "ALLOWED", "ENCOURAGED"};
    private int left, top, frameWidth, frameHeight, body, split, end;
    private int page, emblem, uniform, doctrine, policy, offset, selected, equipmentPage, confirmation;
    private boolean vehiclePreview;
    private GuiTextField name, primary, secondary;
    private NBTTagCompound data;
    private NBTTagList doctrines;
    private String inputName = "", color = "849861", accent = "D5C198";
    private EntityMilitaryUnit portrait;
    private final net.minecraft.client.renderer.entity.RenderItem iconRenderer = new net.minecraft.client.renderer.entity.RenderItem();

    private FactionOfficeScreen(NBTTagCompound packet) {
        data = packet;
        doctrines = packet.getTagList("Doctrines", 10);
        if (!packet.getString("Allegiance").isEmpty()) page = 1;
    }

    public static void receive(Minecraft mc, NBTTagCompound update) {
        if (mc.currentScreen instanceof FactionOfficeScreen) {
            FactionOfficeScreen screen = (FactionOfficeScreen)mc.currentScreen;
            screen.data = update;
            if (update.hasKey("Doctrines")) screen.doctrines = update.getTagList("Doctrines", 10);
            if ("faction_founded".equals(update.getString("Result"))) screen.page = 1;
            screen.confirmation = 0;
            screen.rebuild();
        } else if (update.hasKey("Doctrines")) {
            mc.displayGuiScreen(new FactionOfficeScreen(update));
        }
    }

    @Override public void initGui() {
        frameWidth = Math.min(524, width - 14);
        frameHeight = Math.min(320, height - 12);
        left = (width - frameWidth) / 2;
        top = (height - frameHeight) / 2;
        body = top + 54;
        split = left + frameWidth / 2;
        end = top + frameHeight - 28;
        rebuild();
    }

    private void rebuild() {
        buttonList.clear();
        name = primary = secondary = null;
        int tabs = (frameWidth - 16) / TABS.length;
        for (int i = 0; i < TABS.length; i++) btn(i, left + 8 + tabs * i, top + 29, tabs - 2, text(TABS[i]), true);
        btn(5, left + frameWidth - 69, top + 6, 60, text("back"), true);
        btn(4, left + 8, top + frameHeight - 22, 60, text("refresh"), true);
        if (page == 0) buildFound();
        else buildActions();
    }

    private void buildFound() {
        boolean candidate = data.getString("Allegiance").isEmpty();
        if (!candidate) return;
        int x = left + 13, wide = split - x - 10, half = (wide - 5) / 2;
        name = input(x, body + 23, wide, 40, inputName);
        primary = input(x, body + 51, half, 6, color);
        secondary = input(x + half + 5, body + 51, half, 6, accent);
        btn(6, x, body + 73, wide, text("emblem", label(EMBLEMS[emblem])), true);
        btn(7, x, body + 90, wide, text("uniform", label(UNIFORMS[uniform])), true);
        btn(8, x, body + 107, wide, doctrine().getString("Name"), doctrines.tagCount() > 0);
        btn(9, x, body + 124, wide, text("policy_short", policy(POLICIES[policy])), true);
        btn(10, split + 8, top + frameHeight - 22, frameWidth / 2 - 17,
                text(confirmation == 10 ? "confirm_found" : "create"), doctrines.tagCount() > 0);
        btn(11, split + 8, body + 73, frameWidth / 2 - 17, text(vehiclePreview ? "view_personnel" : "view_vehicles"), true);
    }

    private void buildActions() {
        NBTTagCompound row = selected();
        String id = row.getString("Id"), allegiance = data.getString("Allegiance");
        boolean founder = data.getBoolean("Founder");
        int x = split + 8, wide = left + frameWidth - x - 8;
        if (page == 1 && founder) {
            btn(20, x, body + 29, wide, text("accept"), row.getBoolean("Pending"));
            btn(21, x, body + 47, wide, text("reject"), row.getBoolean("Pending"));
            btn(22, x, body + 65, wide, text(confirmation == 22 ? "confirm_remove" : "remove"),
                    !id.isEmpty() && !row.getBoolean("Founder") && !row.getBoolean("Pending"));
            NBTTagCompound ours = profile(allegiance);
            name = input(x, body + 96, wide, 40, inputName.isEmpty() ? ours.getString("Name") : inputName);
            btn(24, x, body + 114, wide, text("rename"), true);
            btn(25, x, end - 17, wide, text("policy_short", policy(ours.getString("CivilianPolicy"))), true);
        } else if (page == 1) {
            btn(23, x, body + 55, wide, text(allegiance.isEmpty() ? "apply" : confirmation == 23 ? "confirm_leave" : "leave"),
                    allegiance.isEmpty() ? !id.isEmpty() && !id.equals(data.getString("Request")) : allegiance.startsWith("player_"));
        } else if (page == 2 && founder) {
            btn(27, x, body + 52, wide, text(confirmation == 27 ? "confirm_hostile" : "declare_hostile"), !id.isEmpty());
            btn(28, x, body + 72, wide, text(confirmation == 28 ? "confirm_war" : "declare_war"), !id.isEmpty());
        } else if (page == 3) {
            btn(26, x, body + 52, wide, text(confirmation == 26 ? "confirm_hire" : "recruit_crew"), !id.isEmpty());
        }
    }

    private GuiTextField input(int x, int y, int w, int max, String value) {
        GuiTextField field = new GuiTextField(fontRendererObj, x, y, w, 15);
        field.setMaxStringLength(max);
        field.setText(value);
        return field;
    }

    private void btn(int id, int x, int y, int w, String caption, boolean enabled) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, x, y, w, 16, caption);
        button.enabled = enabled;
        button.selected = id == page;
        buttonList.add(button);
    }

    @Override protected void actionPerformed(GuiButton button) {
        saveInputs();
        int id = button.id;
        if (id < TABS.length) {
            if (page != id) inputName = "";
            page = id;
            offset = selected = confirmation = 0;
            rebuild();
            return;
        }
        if (id == 4) { request(""); return; }
        if (id == 5) {
            MilitaryNetwork.request(MilitaryNetwork.ATLAS_WINDOW, MilitaryNetwork.ATLAS_OPEN, TerritoryAtlas.DIRECTORY_PAGE);
            return;
        }
        if (id == 6) emblem = (emblem + 1) % EMBLEMS.length;
        if (id == 7) uniform = (uniform + 1) % UNIFORMS.length;
        if (id == 8) { doctrine = (doctrine + 1) % doctrines.tagCount(); equipmentPage = 0; }
        if (id == 9) policy = (policy + 1) % POLICIES.length;
        if (id == 11) { vehiclePreview = !vehiclePreview; equipmentPage = 0; }
        if (id >= 6 && id <= 11 && id != 10) { confirmation = 0; rebuild(); return; }
        String target = selected().getString("Id");
        if (id == 20) request("accept|" + target);
        if (id == 21) request("reject|" + target);
        if (id == 23 && data.getString("Allegiance").isEmpty()) { request("apply|" + target); return; }
        if (id == 24) request("rename|" + inputName);
        if (id == 25) {
            String current = profile(data.getString("Allegiance")).getString("CivilianPolicy");
            int index = java.util.Arrays.asList(POLICIES).indexOf(current);
            request("policy|" + POLICIES[(index + 1) % POLICIES.length]);
        }
        if (id == 10 || id == 22 || id == 23 || id == 26 || id == 27 || id == 28) {
            if (confirmation != id) { confirmation = id; rebuild(); return; }
            confirmation = 0;
            if (id == 10) request(String.join("|", "found", inputName.trim(), color, accent, EMBLEMS[emblem],
                    UNIFORMS[uniform], doctrine().getString("Id"), POLICIES[policy]));
            if (id == 22) request("remove|" + target);
            if (id == 23) request("leave");
            if (id == 26) request("crew|" + target);
            if (id == 27 || id == 28) request("stance|" + target + (id == 28 ? "|war" : "|hostile"));
        }
    }

    private static void request(String wire) {
        MilitaryNetwork.request(MilitaryNetwork.FACTION_WINDOW, MilitaryNetwork.FACTION_EDIT, 0, 0, wire);
    }

    private NBTTagCompound doctrine() { return doctrines.getCompoundTagAt(doctrine); }

    private NBTTagCompound profile(String id) {
        NBTTagList profiles = data.getTagList("Factions", 10);
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            if (id.equals(row.getString("Id"))) return row;
        }
        return new NBTTagCompound();
    }

    private NBTTagList list() {
        return data.getTagList(page == 3 ? "CrewSources" : page == 2 ? "Diplomacy" : data.getBoolean("Founder") ? "Members" : "Factions", 10);
    }

    private NBTTagCompound selected() { return list().getCompoundTagAt(Math.max(0, selected)); }

    @Override public void drawScreen(int mouseX, int mouseY, float partial) {
        drawDefaultBackground();
        FieldMenuStyle.frame(mc, left, top, frameWidth, frameHeight, 26);
        fontRendererObj.drawStringWithShadow(text("title"), left + 12, top + 9, FieldMenuStyle.INK);
        FieldMenuStyle.recess(left + 8, body, frameWidth - 16, end - body);
        if (page == 0) drawFound(mouseX, mouseY);
        else drawRecords();
        String result = data.getString("Result");
        if (!result.isEmpty()) {
            String notice = text(result);
            if (notice.startsWith("gvc.")) notice = I18n.format("gvc.military.result." + result);
            if (notice.startsWith("gvc.")) notice = label(result);
            line(notice, left + 76, top + frameHeight - 19, frameWidth - 155, FieldMenuStyle.GOLD);
        }
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        super.drawScreen(mouseX, mouseY, partial);
    }

    private void drawFound(int mouseX, int mouseY) {
        int x = left + 13;
        if (name == null) {
            line(text("must_be_unaffiliated"), x, body + 11, frameWidth - 27, FieldMenuStyle.MUTED);
            return;
        }
        line(text("name"), x, body + 13, split - x - 10, FieldMenuStyle.MUTED);
        int colorWidth = (split - x - 15) / 2;
        line(text("primary"), x, body + 41, colorWidth, FieldMenuStyle.MUTED);
        line(text("secondary"), x + colorWidth + 5, body + 41, colorWidth, FieldMenuStyle.MUTED);
        name.drawTextBox();
        primary.drawTextBox();
        secondary.drawTextBox();
        if (data.getInteger("Cost") > 0) line(text("cost", data.getInteger("Cost")), x, body + 4, split - x - 10, FieldMenuStyle.MUTED);
        int panel = split + 10, w = left + frameWidth - 18 - panel;
        int main = rgb(primary.getText(), 0x849861), trim = rgb(secondary.getText(), 0xD5C198);
        drawRect(panel, body + 9, panel + w, body + 68, 0xFF181C1A);
        drawRect(panel + 1, body + 10, panel + w / 2, body + 67, 0xFF000000 | main);
        drawRect(panel + 1, body + 60, panel + w / 2, body + 67, 0xFF000000 | trim);
        FactionInsignia.fromKey(EMBLEMS[emblem]).draw(panel + w / 4 - 5, body + 30, 0xFF000000 | trim);
        if (mc.theWorld != null) {
            if (portrait == null) portrait = new EntityMilitaryUnit(mc.theWorld);
            portrait.configureFactionPreview(UNIFORMS[uniform], trim);
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            try {
                GuiInventory.func_147046_a(panel + 3 * w / 4, body + 64, 24, -8, 3, portrait);
            } finally {
                GL11.glPopAttrib();
            }
        }
        NBTTagList gear = doctrine().getTagList(vehiclePreview ? "VehicleCategories" : "Roles", 10);
        int count = Math.max(1, (end - body - 97) / 16);
        if (gear.tagCount() == 0) line(text("no_equipment"), panel, body + 96, w, FieldMenuStyle.MUTED);
        for (int i = equipmentPage; i < gear.tagCount() && i < equipmentPage + count; i++) {
            NBTTagCompound row = gear.getCompoundTagAt(i);
            ItemStack item = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Item"));
            int y = body + 92 + 16 * (i - equipmentPage);
            if (item != null) {
                GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
                try {
                    iconRenderer.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), item, panel, y);
                } finally {
                    GL11.glPopAttrib();
                }
            }
            String title = row.getString(vehiclePreview ? "Category" : "Role");
            if (item != null) title = label(title) + " / " + item.getDisplayName();
            line(title, panel + 18, y + 4, w - 17, FieldMenuStyle.INK);
            if (item != null && mouseX >= panel && mouseX < panel + 16 && mouseY >= y && mouseY < y + 16) {
                drawHoveringText(java.util.Arrays.asList(item.getDisplayName(), label(row.getString(vehiclePreview ? "Category" : "Role"))),
                        mouseX, mouseY, fontRendererObj);
            }
        }
        if (gear.tagCount() > count) {
            line(text("equipment_scroll", equipmentPage + 1, Math.min(gear.tagCount(), equipmentPage + count), gear.tagCount()),
                    panel, end - 12, w, FieldMenuStyle.MUTED);
        }
    }

    private void drawRecords() {
        NBTTagList rows = list();
        int x = left + 13, w = split - x - 7;
        if (rows.tagCount() == 0) line(text(page == 3 ? "crew_needs_station" : "none"), x, body + 14, w, FieldMenuStyle.MUTED);
        for (int i = offset; i < rows.tagCount() && i < offset + visible(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            int y = body + 6 + (i - offset) * 16;
            drawRect(x, y, split - 5, y + 15, i == selected ? 0xFF595643 : 0xFF353932);
            int badge = row.hasKey("Insignia") ? 13 : 0;
            if (badge != 0) {
                if (page == 3) FactionInsignia.drawMilitaryBadge(row, x + 2, y + 2, 11);
                else FactionInsignia.drawIdentity(row, x + 2, y + 2, 11);
            }
            line(row.getString("Name") + (row.getBoolean("Pending") ? " *" : ""), x + 4 + badge, y + 4, w - 5 - badge, FieldMenuStyle.INK);
        }
        NBTTagCompound row = selected();
        int panel = split + 8, wide = left + frameWidth - 16 - panel;
        int badge = row.hasKey("Insignia") ? 15 : 0;
        if (badge != 0) FactionInsignia.drawIdentity(row, panel, body + 8, 12);
        line(row.getString("Name"), panel + badge, body + 10, wide - badge, FieldMenuStyle.GOLD);
        if (page == 1) {
            if (!row.getString("Doctrine").isEmpty()) line(row.getString("Doctrine"), panel, body + 27, wide, FieldMenuStyle.MUTED);
            if (row.getString("Id").equals(data.getString("Request")) && !data.getString("Request").isEmpty()) {
                line(text("pending"), panel, body + 43, wide, FieldMenuStyle.MUTED);
            }
            if (name != null) {
                line(text("name"), panel, body + 84, wide, FieldMenuStyle.MUTED);
                name.drawTextBox();
            }
        } else if (page == 2 && row.hasKey("State")) {
            line(text("relation", text(row.getString("State"))), panel, body + 28, wide, FieldMenuStyle.INK);
        } else if (page == 3) {
            line(label(data.getString("CrewType")), panel, body + 28, wide, FieldMenuStyle.INK);
        }
    }

    private void line(String value, int x, int y, int w, int color) {
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(value, Math.max(0, w)), x, y, color);
    }

    private int visible() { return Math.max(1, (end - body - 12) / 16); }
    private static String policy(String id) { return text(id.toLowerCase(Locale.ROOT)); }
    private static String label(String value) { return hmggvcmob.military.SiteNames.fallback(value.toLowerCase(Locale.ROOT)); }
    private static String text(String key, Object... args) { return I18n.format("gvc.faction.office." + key, args); }

    private static int rgb(String input, int fallback) {
        try { return Integer.parseInt(input, 16) & 0xFFFFFF; }
        catch (NumberFormatException invalid) { return fallback; }
    }

    private void saveInputs() {
        if (name != null) inputName = name.getText();
        if (primary != null) { color = primary.getText(); accent = secondary.getText(); }
    }

    @Override public void updateScreen() {
        for (GuiTextField field : new GuiTextField[]{name, primary, secondary}) if (field != null) field.updateCursorCounter();
    }

    @Override protected void keyTyped(char character, int code) {
        for (GuiTextField field : new GuiTextField[]{name, primary, secondary}) if (field != null && field.textboxKeyTyped(character, code)) return;
        super.keyTyped(character, code);
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        for (GuiTextField field : new GuiTextField[]{name, primary, secondary}) if (field != null) field.mouseClicked(x, y, button);
        if (button == 0 && page != 0 && list().tagCount() > 0 && x >= left + 11 && x < split && y >= body + 6 && y < end - 6) {
            saveInputs();
            selected = Math.min(list().tagCount() - 1, offset + (y - body - 6) / 16);
            confirmation = 0;
            rebuild();
        }
        super.mouseClicked(x, y, button);
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int steps = Integer.signum(Mouse.getEventDWheel());
        if (steps == 0) return;
        if (page == 0) {
            NBTTagList gear = doctrine().getTagList(vehiclePreview ? "VehicleCategories" : "Roles", 10);
            equipmentPage = Math.max(0, Math.min(gear.tagCount() - Math.max(1, (end - body - 97) / 16), equipmentPage - steps));
        } else offset = Math.max(0, Math.min(list().tagCount() - visible(), offset - steps));
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
