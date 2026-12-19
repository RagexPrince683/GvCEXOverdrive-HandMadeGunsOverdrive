package hmggvcmob.military.client;

import hmggvcmob.military.MilitaryContainer;
import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.TradeSearch;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import static hmggvcmob.military.client.FieldMenuStyle.*;

/** Contextual inventory and pending order for a single merchant. */
public final class MerchantScreen extends GuiContainer {
    private static final String[] CATEGORIES = {"all", "firearms", "ammunition", "attachments", "armor", "supplies", "vehicles", "misc"};
    private static final int ROW_Y = 72, ROW_HEIGHT = 24, INVENTORY_Y = 56, CART_Y = 148;
    private static final int GREEN = 0xFFB1D796;
    private final MilitaryContainer container;
    private final Map<String, Offer> current = new HashMap<>();
    private final Map<String, Line> cart = new LinkedHashMap<>();
    private final List<Offer> catalogue = new ArrayList<>(), filtered = new ArrayList<>();
    private final Offer[] sales = new Offer[36];
    private NBTTagCompound snapshot;
    private GuiTextField search;
    private FieldMenuStyle.Button confirm, cancel, categoryButton;
    private String feedback = "";
    private int category, stockTop, cartTop, transaction, pending;
    private boolean requestedView;
    private List<String> tooltip = Collections.emptyList();

    public MerchantScreen(MilitaryContainer container, NBTTagCompound snapshot, int transaction) {
        super(container);
        this.container = container;
        this.snapshot = snapshot;
        this.transaction = Math.max(transaction, snapshot.getInteger("Ack"));
        readQuote();
    }

    public void applySnapshot(int window, NBTTagCompound data) {
        if (window != container.windowId || data == null || data.getInteger("View") != MilitaryContainer.BUY) return;
        snapshot = data;
        if (pending > 0 && snapshot.getInteger("Ack") >= pending) {
            pending = 0;
            feedback = snapshot.getString("Result");
            if ("trade_complete".equals(feedback)) cart.clear();
        }
        readQuote();
    }

    private void readQuote() {
        current.clear();
        catalogue.clear();
        NBTTagList rows = snapshot.getTagList("TradeRows", 10);
        for (int index = 0; index < rows.tagCount(); index++) {
            NBTTagCompound row = rows.getCompoundTagAt(index);
            ItemStack stack = ItemStack.loadItemStackFromNBT(row.getCompoundTag("Stack"));
            if (stack == null) continue;
            Offer offer = new Offer(row, stack);
            catalogue.add(offer);
            current.put(offer.key, offer);
        }
        java.util.Arrays.fill(sales, null);
        rows = snapshot.getTagList("TradeSales", 10);
        for (int index = 0; index < rows.tagCount(); index++) {
            Offer offer = new Offer(rows.getCompoundTagAt(index), null);
            if (offer.slot < 0 || offer.slot >= sales.length) continue;
            sales[offer.slot] = offer;
            current.put(offer.key, offer);
        }
        filter();
    }

    @Override public void initGui() {
        xSize = Math.min(width - 8, 485);
        ySize = Math.min(height - 8, 415);
        String query = search == null ? "" : search.getText();
        boolean focused = search != null && search.isFocused();
        super.initGui();
        buttonList.clear();
        int right = inventoryX();
        categoryButton = button(1, right - 65, 52, 61, 16, categoryName());
        search = new GuiTextField(fontRendererObj, guiLeft + 8, guiTop + 53, right - 79, 14);
        search.setMaxStringLength(80);
        search.setText(query);
        search.setFocused(focused);
        confirm = button(2, right + 73, ySize - 21, 96, 15, label("trade_confirm"));
        cancel = button(3, right, ySize - 21, 68, 15, label("trade_clear"));
        if (snapshot.getBoolean("QuestsEnabled")) button(4, xSize - 62, 5, 56, 16, label("quests"));
        if (snapshot.getBoolean("CanRecruit")) button(5, xSize - 124, 5, 58, 16, label("recruit_tab"));
        filter();
        keepScrollInRange();
        if (!requestedView) {
            requestedView = true;
            requestTab(MilitaryContainer.BUY);
        }
    }

    private FieldMenuStyle.Button button(int id, int x, int y, int w, int h, String title) {
        FieldMenuStyle.Button button = new FieldMenuStyle.Button(id, x + guiLeft, y + guiTop, w, h, title);
        buttonList.add(button);
        return button;
    }

    private void requestTab(int tab) {
        if (container.windowId > 0) MilitaryNetwork.request(container.windowId, MilitaryNetwork.TAB, tab);
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == 1) {
            category = Math.floorMod(category + (isShiftKeyDown() ? -1 : 1), CATEGORIES.length);
            categoryButton.displayString = categoryName();
            stockTop = 0;
            filter();
        } else if (button.id == 2) {
            confirmOrder();
        } else if (button.id == 3) {
            cart.clear();
            cartTop = 0;
            feedback = "";
        } else if (pending == 0 && (button.id == 4 || button.id == 5)) {
            if (button.id == 4) {
                mc.thePlayer.closeScreen();
                OperationJournal.open();
                return;
            }
            int view = MilitaryContainer.RECRUIT;
            MilitaryScreen service = new MilitaryScreen(container);
            mc.displayGuiScreen(service);
            service.resumeService(snapshot, transaction, view);
        }
    }

    private void filter() {
        String[] words = TradeSearch.terms(search == null ? "" : search.getText());
        filtered.clear();
        for (Offer offer : catalogue) {
            if (category != 0 && !CATEGORIES[category].equals(offer.category)) continue;
            if (TradeSearch.matches(offer.search, words)) filtered.add(offer);
        }
        keepScrollInRange();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        tooltip = Collections.emptyList();
        confirm.enabled = ready();
        cancel.enabled = pending == 0 && !cart.isEmpty();
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (!tooltip.isEmpty()) drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        FieldMenuStyle.frame(mc, guiLeft, guiTop, xSize, ySize, 24);
        FieldMenuStyle.recess(guiLeft + 5, guiTop + ROW_Y, inventoryX() - 11, stockRows() * ROW_HEIGHT + 2);
        FieldMenuStyle.recess(guiLeft + inventoryX(), guiTop + CART_Y, 169, cartRows() * 12 + 2);
        search.drawTextBox();
    }

    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        int right = inventoryX();
        String role = snapshot.getString("Role");
        String name = role.isEmpty() ? label("trade_inventory") : label("role." + role);
        caption(name, 8, 9, xSize - 136, INK);
        String balance = label("trade_treasury", number(snapshot.getLong("Currency")));
        caption(balance, 8, 29, right - 12, GOLD);
        long capacity = snapshot.getLong("TradeCapacity");
        if (capacity >= 0 && snapshot.hasKey("TradeCapacity")) {
            caption(label("trade_capacity", number(capacity)), right, 29, 169, GOLD);
        }
        caption(label("trade_inventory"), 8, 41, right - 12, MUTED);
        caption(label("trade_pack"), right, 42, 168, MUTED);
        if (search.getText().isEmpty() && !search.isFocused()) caption(label("trade_search"), 11, 56, right - 83, MUTED);
        drawCatalogue(x, y);
        drawInventory(x, y);
        drawCart(x, y);
        if (buttonHovered(categoryButton, mouseX, mouseY)) tooltip = Collections.singletonList(categoryName());
        String message = feedback.isEmpty() ? label("trade_click_help") : I18n.format("gvc.military.result." + feedback);
        int bottom = ROW_Y + stockRows() * ROW_HEIGHT + 4;
        caption(message, 8, bottom, right - 15, feedback.isEmpty() ? MUTED : "trade_complete".equals(feedback) ? GREEN : RED);
        if (inside(x, y, 6, bottom - 1, right - 12, 14)) tooltip = Collections.singletonList(message);
    }

    private void drawCatalogue(int x, int y) {
        int limit = Math.min(filtered.size(), stockTop + stockRows());
        if (limit == 0) caption(label("trade_no_results"), 9, ROW_Y + 5, inventoryX() - 18, MUTED);
        for (int index = stockTop; index < limit; index++) {
            Offer offer = filtered.get(index);
            int top = ROW_Y + (index - stockTop) * ROW_HEIGHT + 1;
            int right = inventoryX();
            boolean hover = inside(x, y, 7, top, right - 18, ROW_HEIGHT - 1);
            Line line = cart.get(offer.key);
            if (hover || line != null) drawRect(7, top, right - 10, top + ROW_HEIGHT - 1, hover ? 0xFF4B5142 : 0xFF3B4436);
            icon(offer.stack, 9, top + 3);
            caption(offer.name, 29, top + 2, right - 43, offer.max > 0 ? INK : MUTED);
            String detail = label("trade_buy_summary", number(offer.price),
                    offer.unlimited ? "\u221e" : number(offer.stock));
            if (line != null) detail += "  +" + line.quantity;
            caption(detail, 29, top + 13, right - 41, offer.discount > 0 ? GREEN : GOLD);
            if (hover) itemTip(offer.stack, offer, false);
        }
        scrollbar(inventoryX() - 9, ROW_Y + 1, stockRows() * ROW_HEIGHT, filtered.size(), stockRows(), stockTop);
    }

    private void drawInventory(int x, int y) {
        for (int slot = 0; slot < sales.length; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            int left = slotX(slot), top = slotY(slot);
            boolean hover = inside(x, y, left, top, 18, 18);
            Offer offer = sales[slot];
            Line line = offer == null ? null : cart.get(offer.key);
            drawRect(left, top, left + 18, top + 18, 0xFF171A17);
            drawRect(left + 1, top + 1, left + 17, top + 17, hover ? 0xFF5A614C : line != null ? 0xFF454C3C : 0xFF31352E);
            if (stack == null) continue;
            icon(stack, left + 1, top + 1);
            if (offer != null && offer.max > 0) drawRect(left + 1, top + 1, left + 6, top + 2, line == null ? GOLD : GREEN);
            if (hover) itemTip(stack, offer, true);
        }
    }

    private void drawCart(int x, int y) {
        int right = inventoryX();
        caption(label("trade_pending", cart.size()), right, CART_Y - 11, 91, INK);
        String net = label("trade_net", number(netCost()));
        caption(net, right + 92, CART_Y - 11, 78, netCost() > 0 ? GOLD : GREEN);
        List<Line> lines = new ArrayList<>(cart.values());
        int limit = Math.min(lines.size(), cartTop + cartRows());
        if (limit == 0) caption(label("trade_empty"), right + 4, CART_Y + 2, 159, MUTED);
        for (int index = cartTop; index < limit; index++) {
            Line line = lines.get(index);
            Offer present = current.get(line.offer.key);
            int top = CART_Y + (index - cartTop) * 12 + 1;
            boolean hovered = inside(x, y, right, top, 164, 12);
            if (hovered) drawRect(right + 1, top, right + 164, top + 12, 0xFF424A3E);
            String status = (line.offer.slot < 0 ? "+" : "-") + line.quantity + "  " + line.name;
            caption(status, right + 4, top + 2, 111, valid(line, present) ? INK : RED);
            int price = present == null ? line.offer.price : present.price;
            caption(number((long)price * line.quantity), right + 118, top + 2, 31, GOLD);
            caption("\u00d7", right + 153, top + 2, 8, RED);
            if (hovered) {
                tooltip = new ArrayList<>();
                tooltip.add(status);
                String warning = invalidLine(line, present);
                if (!warning.isEmpty()) tooltip.add(I18n.format("gvc.military.result." + warning));
                tooltip.add(label("trade_cart_help"));
            }
        }
        scrollbar(right + 165, CART_Y + 1, cartRows() * 12, lines.size(), cartRows(), cartTop);
    }

    private boolean ready() {
        if (pending != 0 || cart.isEmpty() || !snapshot.hasKey("TradeRevision")) return false;
        for (Line line : cart.values()) if (!valid(line, current.get(line.offer.key))) return false;
        return true;
    }

    private boolean valid(Line line, Offer present) {
        return invalidLine(line, present).isEmpty();
    }

    private String invalidLine(Line line, Offer present) {
        if (present == null || present.price != line.offer.price) return "trade_changed";
        if (present.slot < 0) {
            if (present.stock < line.quantity) return "trade_stock";
            if (!present.allegiance) return "allegiance_locked";
            return present.max < line.quantity ? "reputation_locked" : "";
        }
        if (!ItemStack.areItemStacksEqual(line.carried, mc.thePlayer.inventory.getStackInSlot(present.slot))) return "trade_changed";
        return present.max < line.quantity ? "trade_liquidity" : "";
    }

    private long netCost() {
        long net = 0;
        for (Line line : cart.values()) {
            Offer offer = current.get(line.offer.key);
            if (offer == null) offer = line.offer;
            net += (offer.slot < 0 ? 1L : -1L) * offer.price * line.quantity;
        }
        return net;
    }

    private void confirmOrder() {
        if (!ready()) return;
        StringJoiner entries = new StringJoiner(",");
        for (Line line : cart.values()) entries.add(current.get(line.offer.key).id + ":" + line.quantity);
        pending = ++transaction;
        MilitaryNetwork.request(container.windowId, MilitaryNetwork.TRADE, snapshot.getInteger("TradeRevision"), pending, entries.toString());
    }

    private void itemTip(ItemStack stack, Offer offer, boolean sale) {
        tooltip = new ArrayList<>(stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips));
        if (offer == null) {
            if (sale) tooltip.add(label("trade_not_accepted"));
            return;
        }
        tooltip.add(label(sale ? "trade_sell_value" : "trade_unit_value", number(offer.price)));
        if (!sale) {
            if (!offer.unlimited) tooltip.add(label("trade_stock_count", number(offer.stock)));
            if (offer.discount > 0) tooltip.add(label("trade_special", offer.discount));
            if (offer.surplus > 0) tooltip.add(label("trade_surplus", offer.surplus));
            if (!offer.allegiance) tooltip.add(I18n.format("gvc.military.result.allegiance_locked"));
            else if (offer.stock > 0 && offer.max == 0) tooltip.add(label("trade_reputation", offer.reputation));
        }
        if (offer.max > 0) tooltip.add(label("trade_click_help"));
    }

    private void icon(ItemStack item, int x, int y) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), item, x, y);
        itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), item, x, y, null);
        RenderHelper.disableStandardItemLighting();
        GL11.glPopAttrib();
    }

    private void caption(String text, int x, int y, int length, int color) {
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(text, Math.max(0, length)), x, y, color);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        search.mouseClicked(mouseX, mouseY, button);
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        if (pending == 0) {
            if (inside(x, y, 7, ROW_Y, inventoryX() - 17, ROW_HEIGHT * stockRows())) {
                int index = stockTop + (y - ROW_Y) / ROW_HEIGHT;
                if (index < filtered.size()) select(filtered.get(index), button);
            } else if (inside(x, y, inventoryX(), CART_Y, 164, cartRows() * 12)) {
                int index = cartTop + (y - CART_Y) / 12;
                if (index < cart.size()) {
                    Line line = new ArrayList<>(cart.values()).get(index);
                    if (x >= inventoryX() + 151 || button == 2) cart.remove(line.offer.key);
                    else select(current.getOrDefault(line.offer.key, line.offer), button);
                    keepScrollInRange();
                }
            } else {
                for (int slot = 0; slot < sales.length; slot++) {
                    if (inside(x, y, slotX(slot), slotY(slot), 18, 18)) {
                        select(sales[slot], button);
                        break;
                    }
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void select(Offer offer, int button) {
        if (offer == null) return;
        Line line = cart.get(offer.key);
        if (button == 2 && line != null) {
            cart.remove(offer.key);
        } else if (button == 1 && line != null) {
            if (--line.quantity == 0) cart.remove(offer.key);
        } else if (button == 0 && current.containsKey(offer.key) && offer.max > 0
                && (line != null || cart.size() < MilitaryContainer.MAX_TRADE_LINES)) {
            ItemStack held = offer.slot < 0 ? offer.stack : mc.thePlayer.inventory.getStackInSlot(offer.slot);
            if (held == null) return;
            int quantity = Math.min(offer.max, isShiftKeyDown() ? offer.max : line == null ? 1 : line.quantity + 1);
            if (offer.slot >= 0) quantity = Math.min(quantity, held.stackSize);
            if (quantity > 0) cart.put(offer.key, new Line(offer, quantity, held));
        }
        feedback = "";
        keepScrollInRange();
    }

    @Override protected void handleMouseClick(Slot slot, int slotId, int mouseButton, int mode) {
        // The window's slots carry the actual stacks for rendering and tooltips.
    }

    @Override protected void keyTyped(char character, int key) {
        if (key != Keyboard.KEY_ESCAPE && search.textboxKeyTyped(character, key)) {
            stockTop = 0;
            filter();
            return;
        }
        super.keyTyped(character, key);
    }

    @Override public void updateScreen() {
        super.updateScreen();
        search.updateCursorCounter();
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int direction = Integer.signum(Mouse.getEventDWheel());
        if (direction == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth - guiLeft;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1 - guiTop;
        if (inside(x, y, 5, ROW_Y, inventoryX() - 10, stockRows() * ROW_HEIGHT)) stockTop -= direction * 2;
        if (inside(x, y, inventoryX(), CART_Y, 169, cartRows() * 12)) cartTop -= direction;
        keepScrollInRange();
    }

    private void keepScrollInRange() {
        stockTop = Math.max(0, Math.min(stockTop, filtered.size() - stockRows()));
        cartTop = Math.max(0, Math.min(cartTop, cart.size() - cartRows()));
    }

    private void scrollbar(int x, int y, int height, int total, int shown, int start) {
        if (total <= shown) return;
        int thumb = Math.max(5, height * shown / total);
        int top = y + (height - thumb) * start / (total - shown);
        drawRect(x, y, x + 2, y + height, LINE);
        drawRect(x, top, x + 2, top + thumb, GOLD);
    }

    private static boolean buttonHovered(GuiButton button, int x, int y) {
        return inside(x, y, button.xPosition, button.yPosition, button.width, button.height);
    }

    private int inventoryX() { return xSize - 176; }
    private int stockRows() { return Math.max(1, (ySize - ROW_Y - 21) / ROW_HEIGHT); }
    private int cartRows() { return Math.max(1, (ySize - CART_Y - 23) / 12); }
    private int slotX(int slot) { return inventoryX() + 3 + slot % 9 * 18; }
    private int slotY(int slot) { return INVENTORY_Y + (slot < 9 ? 57 : (slot / 9 - 1) * 18); }
    private String categoryName() { return label("trade_category." + CATEGORIES[category]); }
    private static boolean inside(int x, int y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    private static String label(String key, Object... args) { return I18n.format("gvc.military.gui." + key, args); }
    private static String number(long value) { return String.format("%,d", value); }

    private static final class Offer {
        final int id, slot, price, max, stock, discount, surplus, reputation;
        final boolean allegiance, unlimited;
        final String key, category, name, search;
        final ItemStack stack;

        Offer(NBTTagCompound row, ItemStack stack) {
            id = row.getInteger("Bid");
            slot = row.getInteger("Slot");
            key = (slot < 0 ? "stock:" : slot + ":") + row.getString("Id");
            category = row.getString("Category");
            price = row.getInteger("Price");
            max = row.getInteger("Max");
            stock = row.getInteger("Stock");
            discount = row.getInteger("Offer");
            surplus = row.getInteger("Surplus");
            reputation = row.getInteger("Reputation");
            unlimited = row.getBoolean("Unlimited");
            allegiance = row.getBoolean("Allegiance");
            this.stack = stack;
            name = stack == null ? "" : stack.getDisplayName();
            search = stack == null ? "" : TradeSearch.item(stack, row.getString("Aliases"));
        }
    }

    private static final class Line {
        final Offer offer;
        final ItemStack carried;
        final String name;
        int quantity;

        Line(Offer offer, int quantity, ItemStack stack) {
            this.offer = offer;
            this.quantity = quantity;
            name = stack.getDisplayName();
            carried = offer.slot < 0 ? null : stack.copy();
        }
    }
}
