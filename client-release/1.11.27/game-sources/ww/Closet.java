/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.google.gson.JsonObject
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.gui.GuiGraphics
 *  net.minecraft.client.gui.components.Button
 *  net.minecraft.client.gui.components.Tooltip
 *  net.minecraft.client.gui.components.events.GuiEventListener
 *  net.minecraft.client.gui.screens.Screen
 *  net.minecraft.network.chat.Component
 *  net.minecraft.resources.ResourceLocation
 *  net.minecraft.world.item.Item
 *  net.minecraft.world.item.ItemStack
 *  net.minecraft.world.item.Items
 *  net.minecraft.world.level.ItemLike
 */
package ww;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import ww.BundleCards;
import ww.Choice;
import ww.Client;
import ww.Hub;
import ww.MenuAvatar;

final class Closet
extends Hub {
    private final List<Tile> tiles = new ArrayList<Tile>();
    private static final List<String> FILTERS = List.of("\u0412\u0441\u0435", "\u0413\u043e\u043b\u043e\u0432\u0430", "\u0421\u043f\u0438\u043d\u0430", "\u041b\u0438\u0446\u043e", "\u0422\u043e\u0440\u0441", "\u041d\u043e\u0433\u0438", "\u041e\u0431\u0443\u0432\u044c", "\u0420\u0443\u043a\u0438", "\u0411\u0440\u043e\u0448\u0438", "\u0422\u0438\u0442\u0443\u043b\u044b", "\u041a\u043e\u043c\u043f\u043b\u0435\u043a\u0442\u044b");
    private static final List<String> SLOTS = List.of("", "hat", "cape", "face", "torso", "legs", "feet", "hands", "accessory", "title", "bundle");
    private static final Rarity COMMON = new Rarity("\u041e\u0431\u044b\u0447\u043d\u044b\u0439", -5984840);
    private static final Map<String, Rarity> RARITIES = Map.of("free", new Rarity("\u0411\u0435\u0441\u043f\u043b\u0430\u0442\u043d\u043e", -8593474), "common", COMMON, "uncommon", new Rarity("\u041d\u0435\u043e\u0431\u044b\u0447\u043d\u044b\u0439", -8334947), "rare", new Rarity("\u0420\u0435\u0434\u043a\u0438\u0439", -8272650), "epic", new Rarity("\u042d\u043f\u0438\u0447\u0435\u0441\u043a\u0438\u0439", -3629579), "legendary", new Rarity("\u041b\u0435\u0433\u0435\u043d\u0434\u0430\u0440\u043d\u044b\u0439", -10362));
    private float yaw = -20.0f;
    private float targetYaw = -20.0f;
    private boolean shop;
    private boolean busy;
    private boolean dragging;
    private int page;
    private int filter;
    private int railLeft;
    private int railWidth;
    private int previewLeft;
    private int previewRight;
    private int listLeft;
    private int listWidth;
    private int pages;
    private JsonObject state;
    private Choice selected;
    private String message = "";
    private String balance = "\u041c\u043e\u043d\u0435\u0442\u044b: \u2026";
    private boolean readingBalance;
    private boolean balanceStale;
    private long balanceRevision;

    private boolean showBalance(JsonObject jsonObject) {
        if (!(jsonObject != null && jsonObject.has("balance") && jsonObject.get("balance").isJsonPrimitive() && jsonObject.getAsJsonPrimitive("balance").isNumber())) {
            return false;
        }
        try {
            this.balance = "\u041c\u043e\u043d\u0435\u0442\u044b: " + jsonObject.get("balance").getAsBigDecimal().longValueExact();
            ++this.balanceRevision;
            return true;
        }
        catch (ArithmeticException arithmeticException) {
            return false;
        }
    }

    void refreshBalance() {
        if (this.readingBalance) {
            this.balanceStale = true;
            return;
        }
        this.readingBalance = true;
        long l = this.balanceRevision;
        Client.api("/desktop/coins/history", new JsonObject()).whenComplete((jsonObject, throwable) -> this.minecraft.execute(() -> {
            this.readingBalance = false;
            if (!(l != this.balanceRevision || throwable == null && this.showBalance((JsonObject)jsonObject))) {
                this.balance = "\u0411\u0430\u043b\u0430\u043d\u0441 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d";
            }
            if (this.balanceStale) {
                this.balanceStale = false;
                this.refreshBalance();
            }
        }));
    }

    Closet(Screen screen) {
        super(screen, "\u0413\u0430\u0440\u0434\u0435\u0440\u043e\u0431 WoidWatch");
    }

    @Override
    protected void init() {
        if (this.state == null && !this.busy) {
            this.send(new JsonObject());
        } else {
            this.drawButtons();
            this.refreshBalance();
        }
    }

    private void send(JsonObject jsonObject2) {
        if (this.busy) {
            return;
        }
        jsonObject2.addProperty("catalogVersion", (Number)2);
        String string = jsonObject2.has("op") ? jsonObject2.get("op").getAsString() : "view";
        this.busy = true;
        this.message = "\u0421\u0438\u043d\u0445\u0440\u043e\u043d\u0438\u0437\u0430\u0446\u0438\u044f\u2026";
        this.drawButtons();
        Client.api("/desktop/wardrobe", jsonObject2).whenComplete((jsonObject, throwable) -> Minecraft.getInstance().execute(() -> {
            this.busy = false;
            if (throwable == null) {
                this.state = jsonObject;
                this.message = string.equals("buyBundle") ? "\u041a\u043e\u043c\u043f\u043b\u0435\u043a\u0442 \u0432 \u0433\u0430\u0440\u0434\u0435\u0440\u043e\u0431\u0435. \u0427\u0430\u0441\u0442\u0438 \u043c\u043e\u0436\u043d\u043e \u043d\u0430\u0434\u0435\u0432\u0430\u0442\u044c \u043e\u0442\u0434\u0435\u043b\u044c\u043d\u043e." : (string.equals("buy") ? "\u041a\u0443\u043f\u043b\u0435\u043d\u043e. \u041c\u043e\u0436\u043d\u043e \u043d\u0430\u0434\u0435\u0442\u044c." : "");
                if (!this.showBalance((JsonObject)jsonObject)) {
                    this.refreshBalance();
                }
                if (this.selected != null) {
                    this.selected = Choice.rows(this.state, this.shop).stream().filter(choice -> choice.icon().equals(this.selected.icon())).findFirst().orElse(null);
                }
                Client.next.remove(this.minecraft.getUser().getName());
            } else {
                if (this.state == null) {
                    this.refreshBalance();
                }
                this.message = BundleCards.error(throwable);
                if (string.equals("buyBundle")) {
                    this.refreshBalance();
                }
            }
            if (this.minecraft.screen == this) {
                this.drawButtons();
            }
        }));
    }

    private Button control(String string, int n, int n2, int n3, boolean bl, Runnable runnable) {
        return (Button)this.addRenderableWidget(Hub.button(string, n, n2, n3, bl, runnable));
    }

    private void drawButtons() {
        int n;
        int n2;
        int n3;
        this.clearWidgets();
        this.tiles.clear();
        int n4 = Math.min(790, this.width - 16);
        this.railLeft = (this.width - n4) / 2;
        this.railWidth = Math.min(105, Math.max(58, n4 / 7));
        this.previewRight = this.railLeft + n4;
        this.previewLeft = this.previewRight - Math.max(90, Math.min(230, n4 * 27 / 100));
        this.listLeft = this.railLeft + this.railWidth + 8;
        this.listWidth = Math.max(40, this.previewLeft - this.listLeft - 8);
        int n5 = (this.listWidth - 4) / 2;
        this.control("\u0413\u0430\u0440\u0434\u0435\u0440\u043e\u0431", this.listLeft, 26, n5, !this.shop, () -> this.switchMode(false));
        this.control("\u041c\u0430\u0433\u0430\u0437\u0438\u043d", this.listLeft + n5 + 4, 26, this.listWidth - n5 - 4, this.shop, () -> this.switchMode(true));
        this.pages = 1;
        if (this.height >= 250) {
            int n6 = Math.clamp((long)((this.height - 78) / FILTERS.size()), 17, 22);
            for (n3 = 0; n3 < FILTERS.size(); ++n3) {
                final int filterIndex = n3;
                n = 50 + n6 * n3;
                this.control(FILTERS.get(n3), this.railLeft, n, this.railWidth, this.filter == n3, () -> this.filter(filterIndex)).setHeight(n6 - 2);
            }
        } else {
            this.control("<", this.railLeft, 74, this.railWidth / 2 - 2, false, () -> this.filter((this.filter + FILTERS.size() - 1) % FILTERS.size()));
            this.control(">", this.railLeft + this.railWidth / 2 + 1, 74, this.railWidth / 2 - 1, false, () -> this.filter((this.filter + 1) % FILTERS.size()));
        }
        if (this.state != null) {
            List<Choice> list = Choice.rows(this.state, this.shop).stream().filter(choice -> this.filter == 0 || this.slot((Choice)choice).equals(SLOTS.get(this.filter))).toList();
            n3 = Math.clamp((long)(this.listWidth / 74), 1, 5);
            n2 = (this.listWidth - (n3 - 1) * 4) / n3;
            n = n3 * Math.max(1, (this.height - 138) / 51);
            this.pages = Math.max(1, (list.size() + n - 1) / n);
            this.page = Math.min(this.page, this.pages - 1);
            for (int i = 0; i < n && this.page * n + i < list.size(); ++i) {
                Choice object = list.get(this.page * n + i);
                int n7 = this.listLeft + i % n3 * (n2 + 4);
                int n8 = 92 + 51 * (i / n3);
                Button button = (Button)this.addRenderableWidget(Hub.button(((Choice)object).label(), n7, n8, n2, ((Choice)object).equals(this.selected), false, () -> this.selectedAction6(object)));
                button.setHeight(47);
                button.setTooltip(Tooltip.create((Component)Component.literal((String)(((Choice)object).label() + " | " + this.rarity((Choice)object).label()))));
                this.tiles.add(new Tile((Choice)object, n7, n8, n2));
            }
            if (this.pages > 1) {
                this.control((String)"\u2039", (int)this.listLeft, (int)(this.height - 47), (int)26, (boolean)false, this::selectedAction7).active = this.page > 0;
                this.control((String)"\u203a", (int)(this.listLeft + 28), (int)(this.height - 47), (int)26, (boolean)false, this::selectedAction8).active = this.page + 1 < this.pages;
            }
            if (this.selected != null && this.slot(this.selected).equals("bundle")) {
                this.control((String)"\u041e\u0431\u043d\u043e\u0432\u0438\u0442\u044c", (int)this.listLeft, (int)(this.height - 69), (int)Math.min((int)96, (int)this.listWidth), (boolean)false, this::selectedAction9).active = !this.busy;
            }
            if (this.selected != null && !this.selected.op().isEmpty()) {
                String string = switch (this.selected.op()) {
                    case "claim" -> "\u041f\u043e\u043b\u0443\u0447\u0438\u0442\u044c";
                    case "buyBundle" -> "\u041a\u0443\u043f\u0438\u0442\u044c \u043a\u043e\u043c\u043f\u043b\u0435\u043a\u0442";
                    case "buy" -> "\u041a\u0443\u043f\u0438\u0442\u044c \u00b7 " + this.selected.price() + " \u043c\u043e\u043d.";
                    case "equip" -> "\u041d\u0430\u0434\u0435\u0442\u044c";
                    case "remove" -> "\u0421\u043d\u044f\u0442\u044c";
                    case "save" -> "\u0421\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c";
                    default -> "\u041f\u0440\u0438\u043c\u0435\u043d\u0438\u0442\u044c";
                };
                int n9 = Math.min(98, this.listWidth);
                this.control((String)string, (int)(this.listLeft + this.listWidth - n9), (int)(this.height - 47), (int)n9, (boolean)true, this::selectedAction10).active = !this.busy;
            }
        }
        this.control("\u041d\u0430\u0437\u0430\u0434", this.railLeft, this.height - 24, this.railWidth, false, this::onClose);
    }

    private void filter(int n) {
        this.filter = n;
        this.page = 0;
        this.selected = null;
        this.drawButtons();
    }

    private Rarity rarity(Choice choice) {
        if (BundleCards.read(this.state).containsKey(choice.item())) {
            return RARITIES.get("legendary");
        }
        JsonObject jsonObject = this.state.getAsJsonObject("rarities");
        return jsonObject == null ? COMMON : RARITIES.getOrDefault(Client.str(jsonObject, choice.icon()), COMMON);
    }

    private void switchMode(boolean bl) {
        this.shop = bl;
        this.page = 0;
        this.selected = null;
        this.drawButtons();
    }

    private String slot(Choice choice) {
        if (BundleCards.read(this.state).containsKey(choice.item())) {
            return "bundle";
        }
        if (choice.op().equals("remove")) {
            return choice.item();
        }
        JsonObject jsonObject = this.state.getAsJsonObject("catalog");
        return jsonObject.has(choice.item()) ? jsonObject.getAsJsonArray(choice.item()).get(0).getAsString() : "";
    }

    private Client.Look preview() {
        Client.Look look = Client.lookup(this.minecraft.getUser().getName());
        if (look == null) {
            look = new Client.Look(Client.steve, "", "", "", "", false);
        }
        if (this.state == null) {
            return look;
        }
        String string = Client.str(this.state, "hat");
        String string2 = Client.str(this.state, "cape");
        String string3 = Client.str(this.state, "accessory");
        String string4 = look.title();
        Map<String, String> map = Client.extras(this.state);
        if (this.selected != null) {
            BundleCards.Card card = BundleCards.read(this.state).get(this.selected.item());
            if (card != null) {
                map.putAll(card.pieces());
            }
            String string5 = this.selected.op().equals("remove") ? "" : this.selected.item();
            switch (this.slot(this.selected)) {
                case "hat": {
                    string = string5;
                    break;
                }
                case "cape": {
                    string2 = string5;
                    break;
                }
                case "accessory": {
                    string3 = string5;
                    break;
                }
                case "title": {
                    string4 = string5.isEmpty() ? "" : this.state.getAsJsonObject("catalog").getAsJsonArray(string5).get(1).getAsString();
                    break;
                }
                default: {
                    if (!Client.EXTRA_SLOTS.contains(this.slot(this.selected))) break;
                    map.put(this.slot(this.selected), string5);
                }
            }
        }
        return new Client.Look(look.skin(), string4, string3, string, string2, look.slim(), Map.copyOf(map));
    }

    public boolean mouseClicked(double d, double d2, int n) {
        if (n == 0 && d >= (double)this.previewLeft && d < (double)this.previewRight && d2 >= 26.0 && d2 < (double)(this.height - 50)) {
            this.dragging = true;
            return true;
        }
        return super.mouseClicked(d, d2, n);
    }

    public boolean mouseDragged(double d, double d2, int n, double d3, double d4) {
        if (n == 0 && this.dragging) {
            this.targetYaw += (float)(d3 * 2.2);
            return true;
        }
        return super.mouseDragged(d, d2, n, d3, d4);
    }

    public boolean mouseScrolled(double d, double d2, double d3, double d4) {
        if (d >= (double)this.listLeft && d < (double)(this.listLeft + this.listWidth) && d2 >= 92.0 && d2 < (double)(this.height - 52) && d4 != 0.0) {
            int n = Math.clamp((long)(this.page + (d4 < 0.0 ? 1 : -1)), 0, this.pages - 1);
            if (n != this.page) {
                this.page = n;
                this.drawButtons();
            }
            return true;
        }
        return super.mouseScrolled(d, d2, d3, d4);
    }

    public boolean mouseReleased(double d, double d2, int n) {
        if (n == 0 && this.dragging) {
            this.dragging = false;
            return true;
        }
        return super.mouseReleased(d, d2, n);
    }

    private String fit(String string, int n) {
        return this.font.width(string) <= n ? string : this.font.plainSubstrByWidth(string, Math.max(0, n - this.font.width("\u2026"))) + "\u2026";
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    @Override
    public void render(GuiGraphics guiGraphics, int n, int n2, float f) {
        int n3;
        this.renderPanel(guiGraphics, n, n2, f);
        for (Tile tile : this.tiles) {
            Object object;
            boolean selectedTile = tile.choice().equals(this.selected);
            int n4 = tile.x();
            int n5 = tile.y();
            int n6 = tile.width();
            Rarity rarity = this.rarity(tile.choice());
            guiGraphics.fill(n4 + 1, n5 + 1, n4 + n6 - 1, n5 + 46, rarity.color());
            guiGraphics.fill(n4 + 2, n5 + 2, n4 + n6 - 2, n5 + 45, selectedTile ? -14133681 : -15323852);
            String string = tile.choice().icon();
            IconCards.draw(guiGraphics, string, this.slot(tile.choice()), n4, n5, n6);
            object = tile.choice().label().split(" \u00b7 ", 2)[0];
            guiGraphics.drawCenteredString(this.font, this.fit((String)object, n6 - 8), n4 + n6 / 2, n5 + 26, -1707281);
            if (!this.shop) continue;
            Object object2 = BundleCards.read(this.state).get(tile.choice().item());
            String string2 = object2 != null ? (((BundleCards.Card)object2).owned() ? "\u0412 \u043d\u0430\u043b\u0438\u0447\u0438\u0438" : ((BundleCards.Card)object2).price() + " \u043e\u0447\u043a.") : (tile.choice().op().equals("equip") ? "\u0412 \u043d\u0430\u043b\u0438\u0447\u0438\u0438" : (tile.choice().price() == 0 ? "\u0411\u0435\u0441\u043f\u043b\u0430\u0442\u043d\u043e" : tile.choice().price() + " \u043c\u043e\u043d."));
            guiGraphics.drawCenteredString(this.font, this.font.plainSubstrByWidth(string2, n6 - 8), n4 + n6 / 2, n5 + 36, rarity.color());
        }
        int n9 = this.previewRight - this.previewLeft;
        int n10 = this.previewRight;
        guiGraphics.fillGradient(this.previewLeft, 52, n10, this.height - 49, -15189951, -15983323);
        guiGraphics.fill(this.previewLeft, 26, this.previewRight, 45, -4482987);
        guiGraphics.fill(this.previewLeft + 1, 27, this.previewRight - 1, 44, -13556717);
        guiGraphics.drawString(this.font, this.fit(this.balance, n9 - 10), this.previewLeft + 5, 32, -7269);
        n3 = (this.previewLeft + n10) / 2;
        guiGraphics.drawCenteredString(this.font, "\u041f\u0440\u0438\u043c\u0435\u0440\u043e\u0447\u043d\u0430\u044f", n3, 59, -7937335);
        guiGraphics.drawCenteredString(this.font, this.fit("\u041f\u043e\u0442\u044f\u043d\u0438, \u0447\u0442\u043e\u0431\u044b \u043f\u043e\u0432\u0435\u0440\u043d\u0443\u0442\u044c", n9 - 8), n3, this.height - 59, -4927031);
        if (this.height < 250) {
            guiGraphics.drawCenteredString(this.font, FILTERS.get(this.filter), this.railLeft + this.railWidth / 2, 58, -7937335);
        }
        if (this.state != null && this.tiles.isEmpty()) {
            guiGraphics.drawCenteredString(this.font, this.fit("\u0417\u0434\u0435\u0441\u044c \u043f\u043e\u043a\u0430 \u043f\u0443\u0441\u0442\u043e", this.listWidth), this.listLeft + this.listWidth / 2, 112, -4927031);
        }
        if (this.selected != null) {
            Rarity rarity = this.rarity(this.selected);
            guiGraphics.drawString(this.font, this.fit(rarity.label(), this.listWidth - 6), this.listLeft + 3, 57, rarity.color());
            guiGraphics.drawString(this.font, this.fit(this.selected.label(), this.listWidth - 6), this.listLeft + 3, 72, -1707281);
        }
        this.yaw += (this.targetYaw - this.yaw) * 0.27f;
        int n11 = Math.clamp((long)Math.min((this.height - 144) / 5, (n10 - this.previewLeft - 10) / 3), 8, 42);
        guiGraphics.enableScissor(this.previewLeft, 75, n10, this.height - 67);
        try {
            Client.Look look = this.preview();
            MenuAvatar.draw(guiGraphics, look, n3, (this.height + 14) / 2 - 2 * n11, n11, this.yaw, 8.0f);
            if (!look.title().isBlank()) {
                guiGraphics.drawCenteredString(this.font, this.fit(look.title(), n9 - 10), n3, 76, -10362);
            }
        }
        finally {
            guiGraphics.disableScissor();
        }
        if (!this.message.isBlank()) {
            guiGraphics.drawCenteredString(this.font, this.font.plainSubstrByWidth(this.message, this.listWidth), (this.listLeft + this.listLeft + this.listWidth) / 2, this.height - 17, -4927031);
        }
    }

    private void selectedAction10() {
        this.send(this.selected.request());
    }

    private void selectedAction9() {
        this.send(new JsonObject());
    }

    private void selectedAction8() {
        ++this.page;
        this.drawButtons();
    }

    private void selectedAction7() {
        --this.page;
        this.drawButtons();
    }

    private void selectedAction6(Choice choice) {
        this.selected = choice;
        this.drawButtons();
    }

    private record Rarity(String label, int color) {
    }

    private record Tile(Choice choice, int x, int y, int width) {
    }

}


