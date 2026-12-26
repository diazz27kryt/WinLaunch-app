package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.winlaunch.visuals.FriendHud;
import ru.winlaunch.visuals.FriendTracker;
import ru.winlaunch.visuals.Friends;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.Waypoints;
import ru.winlaunch.visuals.WinVisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static ru.winlaunch.visuals.gui.Ui.*;

/** Friend Waypoints (key K): the friend list, adding and linking, and the settings of markers and minimap. */
public class FriendScreen extends Screen {
    private static final int WHITE = 0xFFF2F3F7;
    private static final int GREY = 0xFF9DA0AB;
    private static final int ROW = 32;

    /** A clickable rectangle of the last drawn frame; {@code list} ones only count inside the list. */
    private record Hit(int x, int y, int w, int h, boolean list, Runnable run) {}

    private final VisualsConfig cfg = VisualsConfig.get();
    private final List<Hit> hits = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private boolean settings;
    private boolean adding;
    private String query = "";
    private String confirmDelete = "";
    private int scroll, contentH;
    private boolean pressing, moved;
    private double pressX, pressY;
    private int pressScroll;
    private int mx, my;

    public FriendScreen() {
        super(Component.literal("Friend Waypoints"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui.fr." + key);
    }

    private int pw() {
        return Math.min(width - 12, 320);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int py() {
        return 6;
    }

    private int ph() {
        return Math.min(height - 12, 300);
    }

    private int listY() {
        return py() + (settings ? 50 : 74);
    }

    private int listH() {
        return py() + ph() - (settings ? 8 : 32) - listY();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x60000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        mx = mouseX;
        my = mouseY;
        hits.clear();
        int x = px(), y = py(), w = pw(), h = ph();
        float in = cfg.uiAnimations ? Math.min(1f, (System.currentTimeMillis() - opened) / 160f) : 1f;
        g.pose().pushMatrix();
        g.pose().translate(0f, (1f - in) * (1f - in) * 12f);

        glow(g, x - 12, y - 8, w + 24, h + 20, 0x50000000);
        panel(g, FILL, x, y, w, h, 12, a(0xE0090A0E, in));
        panel(g, FILL, x + 1, y + 1, w - 2, 22, 11, a(0x10FFFFFF, in));
        panel(g, STROKE, x, y, w, h, 12, a(0x50FFFFFF, in));

        text(g, "WV", x + 10, y + 7, WHITE, 1.2f);
        g.fill(x + 34, y + 6, x + 35, y + 18, 0x30FFFFFF);
        text(g, "WinVisuals", x + 41, y + 8, WHITE, 1f);
        icon(g, "close", x + w - 18, y + 8, 9, inside(mx, my, x + w - 22, y + 4, 18, 18) ? WHITE : GREY);
        hit(x + w - 22, y + 4, 18, 18, false, this::onClose);

        int tabW = (w - 16) / 3;
        tab(g, x + 8, y + 26, tabW, t("tab.waypoints"), false, () -> minecraft.setScreen(new WaypointScreen()));
        tab(g, x + 8 + tabW, y + 26, tabW, t("tab.friends"), !settings, () -> open(false));
        tab(g, x + 8 + tabW * 2, y + 26, tabW, t("tab.settings"), settings, () -> open(true));

        if (!settings) addBar(g, x + 8, y + 50, w - 16);
        int ly = listY(), lh = listH();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - lh)));
        g.enableScissor(x, ly, x + w, ly + lh);
        if (settings) settingsList(g, x + 8, ly - scroll, w - 16);
        else if (adding) playerList(g, x + 8, ly - scroll, w - 16);
        else friendList(g, x + 8, ly - scroll, w - 16);
        g.disableScissor();

        if (!settings) {
            int by = y + h - 28;
            button(g, x + 8, by, w - 16, 22, inside(mx, my, x + 8, by, w - 16, 22), 0);
            centered(g, t("refresh"), x + w / 2, by + 7, WHITE);
            hit(x + 8, by, w - 16, 22, false, () -> FriendTracker.refresh(minecraft));
        }
        g.pose().popMatrix();
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void open(boolean s) {
        settings = s;
        adding = false;
        scroll = 0;
    }

    private void hit(int x, int y, int w, int h, boolean list, Runnable run) {
        hits.add(new Hit(x, y, w, h, list, run));
    }

    private void text(GuiGraphics g, String s, int x, int y, int color, float scale) {
        HudKit.text(g, s, x, y, color, scale);
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color) {
        text(g, s, cx - HudKit.textWidth(s, 1f) / 2, y, color, 1f);
    }

    private void tab(GuiGraphics g, int x, int y, int w, String label, boolean on, Runnable run) {
        if (on) panel(g, FILL, x + 2, y, w - 4, 19, 6, 0x22FFFFFF);
        centered(g, label, x + w / 2, y + 5, on ? WHITE : GREY);
        g.fill(x, y + 20, x + w, y + 21, on ? 0xFFFFFFFF : 0x25FFFFFF);
        hit(x, y, w, 20, false, run);
    }

    private void addBar(GuiGraphics g, int x, int y, int w) {
        boolean hot = inside(mx, my, x, y, w, 20);
        panel(g, FILL, x, y, w, 20, 8, hot || adding ? 0xB0202028 : 0x90121218);
        panel(g, STROKE, x, y, w, 20, 8, adding ? 0xAAFFFFFF : 0x40FFFFFF);
        icon(g, "plus", x + 8, y + 5, 10, WHITE);
        String shown = !adding ? t("add") : query + ((System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
        text(g, shown, x + 26, y + 6, adding ? WHITE : GREY, 1f);
        hit(x, y, w, 20, false, () -> {
            adding = !adding;
            query = "";
            scroll = 0;
        });
    }

    private List<PlayerInfo> candidates() {
        List<PlayerInfo> out = new ArrayList<>();
        if (minecraft.getConnection() == null || minecraft.player == null) return out;
        String q = query.toLowerCase(Locale.ROOT);
        for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            UUID id = info.getProfile().id();
            String name = info.getProfile().name();
            if (id.equals(minecraft.player.getUUID()) || cfg.friends.containsKey(id.toString())) continue;
            if (name.matches("\\w{1,16}") && name.toLowerCase(Locale.ROOT).contains(q)) out.add(info);
        }
        out.sort((p, r) -> p.getProfile().name().compareToIgnoreCase(r.getProfile().name()));
        return out;
    }

    private void add(PlayerInfo info) {
        Friends.add(info.getProfile().id(), info.getProfile().name());
        adding = false;
        scroll = 0;
    }

    private void playerList(GuiGraphics g, int x, int y, int w) {
        List<PlayerInfo> list = candidates();
        contentH = list.size() * 23;
        for (PlayerInfo info : list) {
            if (y + 22 >= listY() && y <= listY() + listH()) {
                panel(g, FILL, x, y, w, 21, 6, inside(mx, my, x, y, w, 21) ? 0xB0282830 : 0x80141419);
                PlayerFaceRenderer.draw(g, info.getSkin(), x + 5, y + 3, 15);
                text(g, info.getProfile().name(), x + 26, y + 7, WHITE, 1f);
                hit(x, y, w, 21, true, () -> add(info));
            }
            y += 23;
        }
        if (list.isEmpty()) centered(g, t("nobody"), x + w / 2, listY() + 10, GREY);
    }

    private void friendList(GuiGraphics g, int x, int y, int w) {
        contentH = cfg.friends.size() * (ROW + 3);
        for (Map.Entry<String, String> f : cfg.friends.entrySet()) {
            if (y + ROW >= listY() && y <= listY() + listH()) row(g, f.getKey(), f.getValue(), x, y, w);
            y += ROW + 3;
        }
        if (cfg.friends.isEmpty()) centered(g, t("empty"), x + w / 2, listY() + 14, GREY);
    }

    private void row(GuiGraphics g, String id, String name, int x, int y, int w) {
        VisualsConfig.FriendData d = FriendTracker.data(id);
        FriendTracker.Status status = FriendTracker.status(minecraft, id);
        float alpha = d.track ? 1f : 0.55f;
        panel(g, FILL, x, y, w, ROW, 8, inside(mx, my, x, y, w, ROW) ? 0xA01E1E26 : 0x80121218);
        panel(g, STROKE, x, y, w, ROW, 8, 0x30FFFFFF);

        PlayerInfo info = FriendTracker.info(minecraft, id);
        try {
            PlayerFaceRenderer.draw(g, info != null ? info.getSkin() : DefaultPlayerSkin.get(UUID.fromString(id)), x + 5, y + 5, 22);
        } catch (IllegalArgumentException ignored) {
            // a hand-edited config with a broken id: the row works, only the face is missing
        }
        text(g, name, x + 33, y + 6, a(WHITE, alpha), 1f);

        // Status, direction with distance, and the time of the position.
        int cx = x + 33, ly = y + 19;
        panel(g, FILL, cx, ly + 1, 5, 5, 2, FriendHud.color(status));
        cx += 8;
        String label = t("status." + status.name().toLowerCase(Locale.ROOT));
        text(g, label, cx, ly, GREY, 0.8f);
        cx += HudKit.textWidth(label, 0.8f) + 8;
        if (FriendTracker.hasPosition(minecraft, d) && minecraft.player != null) {
            if (d.dim.equals(Waypoints.dimKey(minecraft))) {
                double dx = d.x - minecraft.player.getX(), dz = d.z - minecraft.player.getZ();
                double angle = Math.toRadians(Math.toDegrees(Math.atan2(-dx, dz)) - minecraft.player.getYRot());
                Waypoints.arrow(g, cx + 3, ly + 3, 4f, angle, a(WHITE, alpha));
                cx += 10;
                String dist = FriendHud.blocks(Math.sqrt(dx * dx + dz * dz + Math.pow(d.y - minecraft.player.getY(), 2)));
                text(g, dist, cx, ly, a(WHITE, alpha), 0.8f);
                cx += HudKit.textWidth(dist, 0.8f) + 6;
            } else {
                String other = t("otherdim");
                text(g, other, cx, ly, GREY, 0.8f);
                cx += HudKit.textWidth(other, 0.8f) + 6;
            }
            if (cx + HudKit.textWidth(FriendHud.time(d.seen), 0.75f) < x + w - 104) {
                text(g, FriendHud.time(d.seen), cx, ly, GREY, 0.75f);
            }
        } else {
            text(g, t("nodata"), cx, ly, GREY, 0.8f);
        }

        // Delete (asks twice).
        int tx = x + w - 22;
        boolean sure = confirmDelete.equals(id);
        icon(g, "trash", tx + 4, y + 11, 10, sure ? 0xFFFF6B6B : (inside(mx, my, tx, y + 6, 18, 20) ? WHITE : GREY));
        hit(tx, y + 6, 18, 20, true, () -> {
            if (sure) FriendTracker.remove(minecraft, id);
            confirmDelete = sure ? "" : id;
        });
        // Tracking switch.
        int sx = tx - 30;
        toggle(g, sx, y + 10, d.track);
        hit(sx - 2, y + 6, 28, 20, true, () -> {
            d.track = !d.track;
            cfg.save();
        });
        // Link / accept / send my position.
        if (info != null) {
            boolean linked = FriendTracker.linked(id);
            boolean asked = !linked && FriendTracker.requested(id);
            String b = t(linked ? "share" : asked ? "accept" : d.mine.isEmpty() ? "link" : "waiting");
            int bw = Math.max(34, HudKit.textWidth(b, 0.8f) + 12), bx = sx - bw - 8;
            panel(g, FILL, bx, y + 8, bw, 16, 7, asked ? 0x50FFFFFF : inside(mx, my, bx, y + 8, bw, 16) ? 0x30FFFFFF : 0x18FFFFFF);
            panel(g, STROKE, bx, y + 8, bw, 16, 7, asked ? 0xFFFFFFFF : 0x40FFFFFF);
            text(g, b, bx + (bw - HudKit.textWidth(b, 0.8f)) / 2, y + 13, WHITE, 0.8f);
            hit(bx, y + 8, bw, 16, true, () -> {
                if (linked) {
                    if (FriendTracker.share(minecraft, id) && minecraft.player != null) {
                        minecraft.player.displayClientMessage(Component.literal(t("sent") + " " + name), true);
                    }
                } else {
                    FriendTracker.link(minecraft, id);
                }
            });
        }
    }

    private void toggle(GuiGraphics g, int x, int y, boolean on) {
        panel(g, FILL, x, y, 24, 12, 6, on ? 0xFF8C8F99 : 0xFF2A2B32);
        panel(g, STROKE, x, y, 24, 12, 6, 0x50FFFFFF);
        panel(g, FILL, on ? x + 13 : x + 1, y + 1, 10, 10, 5, on ? 0xFFFFFFFF : 0xFFB6B8C0);
    }

    // ------------------------------------------------------------------ settings

    private int line(GuiGraphics g, int x, int y, int w, String label, String value, Boolean on, Runnable run) {
        panel(g, FILL, x, y, w, 19, 6, inside(mx, my, x, y, w, 19) ? 0xA01E1E26 : 0x80121218);
        text(g, label, x + 8, y + 6, WHITE, 0.9f);
        if (on != null) toggle(g, x + w - 30, y + 4, on);
        else text(g, value, x + w - 8 - HudKit.textWidth(value, 0.9f), y + 6, GREY, 0.9f);
        hit(x, y, w, 19, true, run);
        return y + 21;
    }

    private void save(Runnable change) {
        change.run();
        cfg.save();
    }

    private void settingsList(GuiGraphics g, int x, int y, int w) {
        int start = y;
        VisualsConfig.HudLayout map = cfg.hud("friendmap");
        y = line(g, x, y, w, t("set.markers"), "", cfg.friendWaypoints, () -> save(() -> cfg.friendWaypoints = !cfg.friendWaypoints));
        y = line(g, x, y, w, t("set.map"), "", cfg.friendMap, () -> save(() -> cfg.friendMap = !cfg.friendMap));
        y = line(g, x, y, w, t("set.names"), "", cfg.friendMapNames, () -> save(() -> cfg.friendMapNames = !cfg.friendMapNames));
        y = line(g, x, y, w, t("set.distance"), "", cfg.friendMapDistance,
            () -> save(() -> cfg.friendMapDistance = !cfg.friendMapDistance));
        y = line(g, x, y, w, t("set.range"), FriendHud.blocks(cfg.friendMapRange), null,
            () -> save(() -> cfg.friendMapRange = cfg.friendMapRange >= 512 ? 32 : cfg.friendMapRange * 2));
        y = line(g, x, y, w, t("set.size"), Math.round(map.scale * 100) + "%", null,
            () -> save(() -> map.scale = map.scale >= 1.75f ? 0.5f : Math.round(map.scale * 4 + 1) / 4f));
        String corner = map.x < 0 ? (map.y > 0 ? "bl" : "tl") : (map.y > 0 ? "br" : "tr");
        y = line(g, x, y, w, t("set.corner"), t("corner." + corner), null, () -> save(() -> {
            // Far offsets are clamped to the screen edge, so a corner stays a corner at any window size.
            switch (corner) {
                case "tr" -> map.y = 10000f;
                case "br" -> map.x = -10000f;
                case "bl" -> map.y = 0f;
                default -> map.x = 0f;
            }
        }));
        y = line(g, x, y, w, t("set.drag"), ">", null, () -> minecraft.setScreen(new HudEditorScreen(this)));
        y = line(g, x, y, w, t("set.autoshare"), "", cfg.friendAutoShare, () -> save(() -> cfg.friendAutoShare = !cfg.friendAutoShare));
        if (!cfg.friends.isEmpty()) {
            text(g, t("set.shown"), x + 4, y + 5, GREY, 0.85f);
            y += 17;
            for (Map.Entry<String, String> f : cfg.friends.entrySet()) {
                VisualsConfig.FriendData d = FriendTracker.data(f.getKey());
                y = line(g, x, y, w, f.getValue(), "", d.onMap, () -> save(() -> d.onMap = !d.onMap));
            }
        }
        contentH = y - start;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        pressing = true;
        moved = false;
        pressX = event.x();
        pressY = event.y();
        pressScroll = scroll;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!pressing) return super.mouseDragged(event, dx, dy);
        if (Math.abs(event.y() - pressY) > 4) moved = true;
        if (moved) scroll = pressScroll - (int) Math.round(event.y() - pressY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!pressing) return super.mouseReleased(event);
        pressing = false;
        if (!moved) click(pressX, pressY);
        return true;
    }

    private void click(double x, double y) {
        for (Hit h : new ArrayList<>(hits)) {
            if (!inside(x, y, h.x, h.y, h.w, h.h)) continue;
            if (h.list && !inside(x, y, px(), listY(), pw(), listH())) continue;
            h.run.run();
            return;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.round(scrollY * 18);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (adding) {
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ENTER) {
                for (PlayerInfo info : candidates()) {
                    if (info.getProfile().name().equalsIgnoreCase(query)) {
                        add(info);
                        break;
                    }
                }
                return true;
            }
        } else if (WinVisuals.friendsKey().matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!adding) return super.charTyped(event);
        if (query.length() < 16) query += event.codepointAsString();
        scroll = 0;
        return true;
    }

    @Override
    public void onClose() {
        cfg.save();
        super.onClose();
    }
}
