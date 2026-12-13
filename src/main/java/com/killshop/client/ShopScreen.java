package com.killshop.client;

import com.killshop.Catalog;
import com.killshop.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class ShopScreen extends Screen {
    private static final String[] IDS = {"weapon", "ammo", "armor", "vehicle", "food", "gear", "blocks", "attach"};
    private static final String[] NAMES = {"Оружие", "Патроны", "Броня", "Техника", "Еда", "Снаряж.", "Блоки", "Обвесы"};
    private static final int ROW = 24;

    private static final String[] SLOT_IDS = {"", "_helmet", "_chestplate", "_leggings", "_boots"};
    private static final String[] SLOT_NAMES = {"Все", "Шлемы", "Торс", "Штаны", "Ботинки"};
    private static int slot;

    private static Network.State state;
    private static int tab, page;

    public ShopScreen() {
        super(Component.literal("Военный магазин"));
        state = null;
    }

    public static void receive(Network.State s) {
        state = s;
        if (Minecraft.getInstance().screen instanceof ShopScreen screen) screen.rebuildWidgets();
    }

    private int panelW() { return Math.min(width - 16, 420); }
    private int left() { return (width - panelW()) / 2; }
    private int rows() { return Math.max(1, (height - 48 - top()) / ROW); }
    /** В разделе брони под вкладками есть ещё ряд фильтров. */
    private int top() { return IDS[tab].equals("armor") ? 70 : 52; }

    private List<Catalog.Offer> visible() {
        List<Catalog.Offer> list = new ArrayList<>();
        if (state != null) for (Catalog.Offer o : state.offers()) if (o.category().equals(IDS[tab])
                && (!IDS[tab].equals("armor") || o.key().contains(SLOT_IDS[slot]))) list.add(o);
        if (IDS[tab].equals("armor")) list.sort(java.util.Comparator.comparingInt(Catalog.Offer::price));
        return list;
    }

    private int pages() { return Math.max(1, (visible().size() + rows() - 1) / rows()); }

    @Override
    protected void init() {
        page = Math.max(0, Math.min(page, pages() - 1));
        int x = left(), w = panelW(), tw = w / IDS.length;
        for (int i = 0; i < IDS.length; i++) {
            int t = i;
            Button b = Button.builder(Component.literal(NAMES[i]), btn -> { tab = t; page = 0; rebuildWidgets(); })
                    .bounds(x + i * tw, 28, tw - 2, 18).build();
            b.active = i != tab;
            addRenderableWidget(b);
        }
        if (IDS[tab].equals("armor")) {
            int sw = w / SLOT_IDS.length;
            for (int i = 0; i < SLOT_IDS.length; i++) {
                int n = i;
                Button b = Button.builder(Component.literal(SLOT_NAMES[i]), btn -> { slot = n; page = 0; rebuildWidgets(); })
                        .bounds(x + i * sw, 49, sw - 2, 18).build();
                b.active = i != slot;
                addRenderableWidget(b);
            }
        }
        List<Catalog.Offer> list = visible();
        for (int i = 0; i < rows() && page * rows() + i < list.size(); i++) {
            Catalog.Offer o = list.get(page * rows() + i);
            int y = top() + i * ROW;
            Button buy = Button.builder(Component.literal("Купить"), btn -> Network.request(o.key()))
                    .bounds(x + w - 56, y + 2, 52, 18).build();
            buy.active = state.balance() >= o.price();
            addRenderableWidget(buy);
            if (!o.ammoKey().isEmpty()) {
                addRenderableWidget(Button.builder(Component.literal("Патроны"), btn -> Network.request(o.ammoKey()))
                        .bounds(x + w - 112, y + 2, 52, 18).build());
            }
        }
        addRenderableWidget(Button.builder(Component.literal("← Карта"), b -> backToMap())
                .bounds(x, height - 24, 70, 18).build());
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1))
                .bounds(x + w - 90, height - 24, 20, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1))
                .bounds(x + w - 20, height - 24, 20, 18).build());
    }

    private void turn(int d) {
        int next = Math.max(0, Math.min(page + d, pages() - 1));
        if (next != page) {
            page = next;
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        turn(delta < 0 ? 1 : -1);
        return true;
    }

    private void backToMap() {
        try {
            minecraft.setScreen((Screen) Class.forName(MapButton.MAP).getConstructor().newInstance());
        } catch (Exception e) {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        int x = left(), w = panelW();
        g.fill(x - 6, 4, x + w + 6, height - 2, 0xEE14180F);
        g.fill(x - 6, 4, x + w + 6, 6, 0xFFC9A227);
        String faction = state == null || state.team() < 0 ? "" : state.team() == 0 ? " — РУБЕЖ" : " — ЭГИДА";
        g.drawString(font, "ВОЕННЫЙ МАГАЗИН" + faction, x, 12, 0xFFFFE9A8);
        if (state != null) {
            String money = "Монеты: " + state.balance();
            g.drawString(font, money, x + w - font.width(money), 12, 0xFFFFD447);
        }
        List<Catalog.Offer> list = visible();
        Catalog.Offer hovered = null;
        for (int i = 0; i < rows() && page * rows() + i < list.size(); i++) {
            Catalog.Offer o = list.get(page * rows() + i);
            int y = top() + i * ROW;
            g.fill(x, y, x + w, y + ROW - 2, 0xFF252C1B);
            g.renderItem(o.stack(), x + 3, y + 3);
            g.renderItemDecorations(font, o.stack(), x + 3, y + 3);
            String name = o.stack().getHoverName().getString() + (o.count() > 1 ? " ×" + o.count() : "");
            if (o.stack().getItem() instanceof net.minecraft.world.item.ArmorItem armor) name = "[+" + armor.getDefense() + "] " + name;
            g.drawString(font, font.plainSubstrByWidth(name, w - 200), x + 24, y + 7, 0xFFE8E8D8);
            String price = String.valueOf(o.price());
            g.drawString(font, price, x + w - 118 - font.width(price), y + 7, 0xFFFFD447);
            if (mouseX >= x && mouseX < x + 22 && mouseY >= y && mouseY < y + ROW) hovered = o;
        }
        if (state == null) g.drawCenteredString(font, "Загрузка...", width / 2, top() + 8, 0xFFAAAAAA);
        else if (state.team() < 0) g.drawCenteredString(font, "Сначала вступи в команду", width / 2, 60, 0xFFFF7777);
        else if (list.isEmpty()) g.drawCenteredString(font, "Здесь пока пусто", width / 2, 60, 0xFFAAAAAA);
        g.drawCenteredString(font, (page + 1) + "/" + pages(), x + w - 45, height - 19, 0xFFAAAAAA);
        if (state != null) g.drawCenteredString(font, state.message(), width / 2, height - 36, 0xFFFFFFFF);
        super.render(g, mouseX, mouseY, partial);
        if (hovered != null) g.renderTooltip(font, hovered.stack(), mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
