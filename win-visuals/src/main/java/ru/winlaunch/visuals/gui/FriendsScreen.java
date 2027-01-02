package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;
import ru.winlaunch.visuals.FriendStore;
import ru.winlaunch.visuals.Friends;
import ru.winlaunch.visuals.Waypoints;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static ru.winlaunch.visuals.gui.Ui.*;

/**
 * The friends window: the saved friends (colour, marker and panel switches, remove) and the players of the current
 * server to add. Dark glass cards like the waypoint window, a finger can drag the list, and every button is large
 * enough to hit.
 */
public class FriendsScreen extends Screen {
    private static final int DRAG_SLOP = 4;
    private static final long OPEN_MS = 200;

    private final long openedAt = System.currentTimeMillis();
    private boolean serverTab;
    private String query = "";
    private boolean searching;
    private float scroll, shownScroll;
    private boolean pressing, moved;
    private double pressX, pressY;
    private float pressScroll;
    private List<Friends.Online> onlineList = new ArrayList<>();
    private final Set<UUID> onlineNow = new HashSet<>();
    private String toast = "";
    private long toastAt;
    /** Hover amount of each row (0..1), so that cards light up smoothly. */
    private final Map<String, Float> hover = new HashMap<>();

    public FriendsScreen() {
        super(Component.literal("Friends"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui.friends." + key);
    }

    // ------------------------------------------------------------------ layout

    private int w() {
        return Math.min(width - 16, 440);
    }

    private int x0() {
        return (width - w()) / 2;
    }

    private boolean compact() {
        return height < 250;
    }

    private int headH() {
        return compact() ? 32 : 46;
    }

    private int panelY() {
        return headH();
    }

    private int panelH() {
        return height - panelY() - 32;
    }

    private int tabsY() {
        return panelY() + 5;
    }

    private int searchY() {
        return panelY() + 30;
    }

    private int listY() {
        return panelY() + 56;
    }

    private int listH() {
        return panelH() - 62;
    }

    private int rowH() {
        return compact() ? 26 : 30;
    }

    private int rowStep() {
        return rowH() + 3;
    }

    /** One row of the current list. */
    private record Entry(UUID id, String name, FriendStore.Friend friend) {}

    /** Reads the tab list once per frame; everything below uses this copy. */
    private void refreshOnline() {
        onlineList = Friends.online(Minecraft.getInstance());
        onlineNow.clear();
        for (Friends.Online o : onlineList) onlineNow.add(o.id());
    }

    private List<Entry> entries() {
        FriendStore store = Friends.store();
        String q = query.toLowerCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        if (!serverTab) {
            for (FriendStore.Friend f : store.list()) {
                String name = f.name.isEmpty() ? f.uuid.substring(0, 8) : f.name;
                if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
                out.add(new Entry(f.id(), name, f));
            }
        } else {
            for (Friends.Online o : onlineList) {
                if (!q.isEmpty() && !o.name().toLowerCase(Locale.ROOT).contains(q)) continue;
                out.add(new Entry(o.id(), o.name(), store.find(o.id())));
            }
        }
        return out;
    }

    private float maxScroll(int count) {
        return Math.max(0, count * rowStep() - listH());
    }

    private float anim() {
        float k = Math.min(1f, (System.currentTimeMillis() - openedAt) / (float) OPEN_MS);
        return 1f - (1f - k) * (1f - k);
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, a(0x90000000, anim()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g, mx, my, pt);
        refreshOnline();
        float an = anim();
        g.pose().pushMatrix();
        g.pose().translate(0f, (1f - an) * 10f);
        int x0 = x0(), w = w();
        boolean comp = compact();
        Minecraft mc = Minecraft.getInstance();
        FriendStore store = Friends.store();

        // Header.
        int ic = comp ? 16 : 24;
        icon(g, "users", x0 + 2, 6, ic, a(ACCENT, an));
        glow(g, x0 - 8, 0, ic + 20, ic + 18, a(0x309B6BFF, an));
        g.pose().pushMatrix();
        g.pose().translate(x0 + ic + 10, comp ? 6 : 8);
        g.pose().scale(comp ? 1.2f : 1.6f, comp ? 1.2f : 1.6f);
        g.drawString(font, t("title"), 0, 0, a(TEXT, an), true);
        g.pose().popMatrix();
        if (!comp) g.drawString(font, t("subtitle"), x0 + ic + 10, 28, a(TEXT_DIM, an), false);
        int cs = comp ? 20 : 26;
        int cx = x0 + w - cs;
        button(g, cx, 4, cs, cs, inside(mx, my, cx, 4, cs, cs), 0);
        icon(g, "close", cx + cs / 2 - 5, 4 + cs / 2 - 5, 10, a(TEXT, an));

        // Panel.
        int py = panelY(), ph = panelH();
        panel(g, FILL, x0, py, w, ph, 10, a(0xA0090A10, an));
        panel(g, STROKE, x0, py, w, ph, 10, a(0x40FFFFFF, an));

        // Tabs.
        int tw = (w - 18) / 2;
        tab(g, x0 + 6, tabsY(), tw, t("tab.friends") + " " + store.size(), !serverTab, mx, my, an);
        tab(g, x0 + 12 + tw, tabsY(), tw, t("tab.server") + " " + onlineList.size(), serverTab, mx, my, an);

        // Search.
        int sx = x0 + 6, sy = searchY(), sw = w - 12, sh = 20;
        panel(g, FILL, sx, sy, sw, sh, 8, a(0xCC000000, an));
        panel(g, STROKE, sx, sy, sw, sh, 8, a(searching ? 0xCC9B6BFF : 0x40FFFFFF, an));
        icon(g, "search", sx + 6, sy + 5, 10, a(TEXT_DIM, an));
        boolean blink = searching && (System.currentTimeMillis() / 500) % 2 == 0;
        String shown = query.isEmpty() && !searching ? t("search") : query + (blink ? "_" : "");
        while (font.width(shown) > sw - 26 && shown.length() > 1) shown = shown.substring(1);
        g.drawString(font, shown, sx + 20, sy + 6, a(query.isEmpty() && !searching ? TEXT_DIM : TEXT, an), false);

        // List.
        List<Entry> list = entries();
        scroll = Math.max(0, Math.min(scroll, maxScroll(list.size())));
        shownScroll += (scroll - shownScroll) * 0.35f;
        if (Math.abs(scroll - shownScroll) < 0.3f) shownScroll = scroll;
        int ly = listY(), lh = listH(), lx = x0 + 6, lw = w - 12 - 6;
        g.enableScissor(x0, ly, x0 + w, ly + lh);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            int ry = ly + i * rowStep() - Math.round(shownScroll);
            if (ry + rowH() < ly || ry > ly + lh) continue;
            drawRow(g, list.get(i), lx, ry, lw, mx, my, an, seen);
        }
        hover.keySet().retainAll(seen);
        if (list.isEmpty()) {
            String empty = t(serverTab ? "empty.server" : (query.isEmpty() ? "empty.friends" : "empty.search"));
            g.drawString(font, empty, x0 + (w - font.width(empty)) / 2, ly + lh / 2 - 4, a(TEXT_DIM, an), false);
        }
        g.disableScissor();
        float max = maxScroll(list.size());
        if (max > 0) {
            int bx = x0 + w - 7, bh = Math.max(16, (int) (lh * lh / (lh + max)));
            int by = ly + (int) ((lh - bh) * (shownScroll / max));
            panel(g, FILL, bx, ly, 3, lh, 2, a(0x30FFFFFF, an));
            panel(g, FILL, bx, by, 3, bh, 2, a(0xAAB8A4FF, an));
        }

        // Bottom bar: settings button and the latest message.
        int by2 = height - 28;
        int gs = 24;
        boolean hotGear = inside(mx, my, x0 + w - gs, by2, gs, 22);
        button(g, x0 + w - gs, by2, gs, 22, hotGear, 0);
        icon(g, "gear", x0 + w - gs + 6, by2 + 5, 12, a(TEXT, an));
        String hint = System.currentTimeMillis() - toastAt < 2500 ? toast : t(serverTab ? "hint.server" : "hint.friends");
        g.drawString(font, font.plainSubstrByWidth(hint, w - gs - 12), x0 + 4, by2 + 7, a(TEXT_DIM, an), false);
        g.pose().popMatrix();
        super.render(g, mx, my, pt);
    }

    private void tab(GuiGraphics g, int x, int y, int w, String label, boolean on, int mx, int my, float an) {
        boolean hot = inside(mx, my, x, y, w, 20);
        panel(g, FILL, x, y, w, 20, 8, a(on ? 0xCC2A2438 : (hot ? 0xCC20202C : 0xAA14141C), an));
        panel(g, STROKE, x, y, w, 20, 8, a(on ? 0xCCB8A4FF : 0x40FFFFFF, an));
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 6, a(on ? TEXT : TEXT_DIM, an), false);
    }

    private static int hex(FriendStore.Friend f) {
        return f == null ? 0x9B6BFF : f.rgb();
    }

    private void drawRow(GuiGraphics g, Entry e, int x, int y, int w, int mx, int my, float an, Set<String> seen) {
        FriendStore.Friend f = e.friend;
        boolean hot = inside(mx, my, x, y, w, rowH()) && inside(mx, my, 0, listY(), width, listH());
        String key = e.id.toString();
        seen.add(key);
        float hv = hover.getOrDefault(key, 0f);
        hv += ((hot ? 1f : 0f) - hv) * 0.25f;
        hover.put(key, hv);
        int h = rowH();
        float dim = f != null && f.hidden && !serverTab ? 0.55f : 1f;
        panel(g, FILL, x, y, w, h, 8, a(lerpColor(0xA0101118, 0xC01C1C2A, hv), an * dim));
        panel(g, STROKE, x, y, w, h, 8, a(lerpColor(0x33FFFFFF, 0x88B8A4FF, hv), an * dim));
        if (hv > 0.05f) glow(g, x - 4, y - 5, w + 8, h + 10, a(0x209B6BFF, an * hv));

        Minecraft mc = Minecraft.getInstance();
        Player p = Friends.loaded(mc, e.id);
        String status;
        int statusColor = TEXT_DIM;
        if (p != null && mc.player != null) {
            status = Waypoints.distanceText(Math.sqrt(mc.player.distanceToSqr(p)));
            statusColor = 0xFF7CE0A0;
        } else if (onlineNow.contains(e.id)) {
            status = t("status.online");
        } else {
            status = t("status.offline");
        }

        int rgb = hex(f);
        int sq = h - 12;
        int sqx = x + 6, sqy = y + 6;
        if (!serverTab) {
            panel(g, FILL, sqx, sqy, sq, sq, 6, a(0xFF000000 | rgb, an * dim));
            panel(g, STROKE, sqx, sqy, sq, sq, 6, a(0x88FFFFFF, an * dim));
        } else {
            icon(g, "users", sqx + 1, sqy + 1, sq - 2, a(f != null ? 0xFF000000 | rgb : TEXT_DIM, an));
        }
        int tx = x + 6 + sq + 8;
        g.drawString(font, e.name, tx, y + (h >= 30 ? 6 : 4), a(TEXT, an * dim), false);
        g.drawString(font, status, tx, y + (h >= 30 ? 17 : 14), a(statusColor, an * dim), false);

        int bs = 20, by = y + (h - bs) / 2;
        if (!serverTab) {
            int delX = x + w - bs - 5;
            boolean hotDel = inside(mx, my, delX, by, bs, bs);
            button(g, delX, by, bs, bs, hotDel, hotDel ? 0xCCFF5C6A : 0);
            icon(g, "trash", delX + 5, by + 5, 10, a(hotDel ? 0xFFFF8A94 : TEXT, an));
            int hudX = delX - 4 - chipW(), markX = hudX - 4 - chipW();
            chip(g, hudX, by, chipW(), bs, t("chip.hud"), !f.hudHidden, mx, my, an);
            chip(g, markX, by, chipW(), bs, t("chip.mark"), !f.hidden, mx, my, an);
        } else if (f == null) {
            int addX = x + w - bs - 5;
            boolean hotAdd = inside(mx, my, addX, by, bs, bs);
            button(g, addX, by, bs, bs, hotAdd, hotAdd ? 0xCC9B6BFF : 0);
            icon(g, "plus", addX + 4, by + 4, 12, a(TEXT, an));
        } else {
            String in = t("infriends");
            g.drawString(font, in, x + w - 8 - font.width(in), y + h / 2 - 4, a(0xFF7CE0A0, an), false);
        }
    }

    private int chipW() {
        return 38;
    }

    private void chip(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, int mx, int my, float an) {
        boolean hot = inside(mx, my, x, y, w, h);
        panel(g, FILL, x, y, w, h, 8, a(on ? (hot ? 0xCC3A3150 : 0xCC2A2438) : (hot ? 0xCC20202C : 0xAA14141C), an));
        panel(g, STROKE, x, y, w, h, 8, a(on ? 0xAAB8A4FF : 0x33FFFFFF, an));
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 6, a(on ? TEXT : TEXT_DIM, an), false);
    }

    private static int lerpColor(int from, int to, float k) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int f = (from >>> shift) & 255, tt = (to >>> shift) & 255;
            out |= Math.round(f + (tt - f) * k) << shift;
        }
        return out;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int x0 = x0(), w = w();
        int cs = compact() ? 20 : 26;
        if (inside(mx, my, x0 + w - cs, 4, cs, cs)) {
            onClose();
            return true;
        }
        int tw = (w - 18) / 2;
        if (inside(mx, my, x0 + 6, tabsY(), tw, 20)) {
            switchTab(false);
            return true;
        }
        if (inside(mx, my, x0 + 12 + tw, tabsY(), tw, 20)) {
            switchTab(true);
            return true;
        }
        searching = inside(mx, my, x0 + 6, searchY(), w - 12, 20);
        if (searching) return true;
        int by2 = height - 28;
        if (inside(mx, my, x0 + w - 24, by2, 24, 22)) {
            minecraft.setScreen(new WinVisualsScreen().openTab("friends"));
            return true;
        }
        if (inside(mx, my, x0, listY(), w, listH())) {
            pressing = true;
            moved = false;
            pressX = mx;
            pressY = my;
            pressScroll = scroll;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void switchTab(boolean server) {
        if (serverTab == server) return;
        serverTab = server;
        scroll = 0;
        shownScroll = 0;
        hover.clear();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (pressing) {
            if (!moved && Math.abs(event.y() - pressY) > DRAG_SLOP) moved = true;
            if (moved) {
                scroll = (float) (pressScroll - (event.y() - pressY));
                scroll = Math.max(0, Math.min(scroll, maxScroll(entries().size())));
                shownScroll = scroll;
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pressing) {
            pressing = false;
            if (!moved) clickList(event.x(), event.y());
            return true;
        }
        return super.mouseReleased(event);
    }

    private void clickList(double mx, double my) {
        List<Entry> list = entries();
        int x0 = x0(), w = w();
        int lx = x0 + 6, lw = w - 12 - 6;
        for (int i = 0; i < list.size(); i++) {
            int ry = listY() + i * rowStep() - Math.round(shownScroll);
            if (!inside(mx, my, lx, ry, lw, rowH())) continue;
            Entry e = list.get(i);
            int bs = 20, by = ry + (rowH() - bs) / 2;
            int sq = rowH() - 12;
            if (!serverTab) {
                FriendStore.Friend f = e.friend;
                int delX = lx + lw - bs - 5, hudX = delX - 4 - chipW(), markX = hudX - 4 - chipW();
                if (inside(mx, my, delX, by, bs, bs)) {
                    Friends.remove(e.id);
                    say(e.name + " — " + t("removed"));
                } else if (inside(mx, my, hudX, by, chipW(), bs)) {
                    f.hudHidden = !f.hudHidden;
                    Friends.save();
                } else if (inside(mx, my, markX, by, chipW(), bs)) {
                    f.hidden = !f.hidden;
                    Friends.save();
                } else if (inside(mx, my, lx + 6, ry + 6, sq, sq)) {
                    UUID id = e.id;
                    minecraft.setScreen(new ColorPickerScreen(this, () -> {
                        FriendStore.Friend cur = Friends.store().find(id);
                        return cur == null ? "9B6BFF" : cur.color;
                    }, v -> {
                        if (Friends.store().setColor(id, v)) Friends.save();
                    }));
                }
            } else if (e.friend == null && inside(mx, my, lx + lw - bs - 5, by, bs, bs)) {
                FriendStore.AddResult r = Friends.add(e.id, e.name);
                say(e.name + " — " + t(r == FriendStore.AddResult.ADDED ? "added" : "infriends"));
            }
            return;
        }
    }

    private void say(String text) {
        toast = text;
        toastAt = System.currentTimeMillis();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(maxScroll(entries().size()), scroll - (float) scrollY * 24f));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searching && event.key() == GLFW.GLFW_KEY_BACKSPACE) {
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
            scroll = 0;
            return true;
        }
        if (searching && event.key() == GLFW.GLFW_KEY_ENTER) {
            searching = false;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!searching) return super.charTyped(event);
        if (query.length() < 24) query += event.codepointAsString();
        scroll = 0;
        return true;
    }
}
