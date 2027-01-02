package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * What friends look like on screen: a small marker with name and distance over a friend (and an arrow at the screen
 * edge when the friend is out of view), and a compact panel listing the friends that are around.
 *
 * <p>Only friends the client has loaded are ever placed, and only while there is nothing solid between the local
 * player and them: a friend behind a wall gets no marker and no arrow.
 */
public final class FriendHud {
    private FriendHud() {}

    private static long drawn;

    /** Markers drawn since start (used by the game test). */
    public static long drawn() {
        return drawn;
    }

    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg, float partial) {
        if (!Friends.active() || mc.player == null || mc.level == null || mc.options.hideGui) return;
        FriendStore store = Friends.store();
        if (store.size() == 0) return;
        FriendStore.Settings s = store.settings();
        if (s.marker) marks(g, mc, store, s, partial);
        if (s.hud) panel(g, mc, store, s);
    }

    // ------------------------------------------------------------------ marks over players

    private static void marks(GuiGraphics g, Minecraft mc, FriendStore store, FriendStore.Settings s, float partial) {
        LocalPlayer me = mc.player;
        int sw = g.guiWidth(), sh = g.guiHeight();
        int r = Math.max(2, Math.round(3f * s.size));
        int margin = 14 + r;
        for (FriendStore.Friend f : store.list()) {
            if (f.hidden) continue;
            UUID id = f.id();
            Player p = Friends.loaded(mc, id);
            if (p == null || !Friends.visible(id)) continue;
            int rgb = f.rgb();
            int color = argb(s.alpha, rgb);
            double dist = Math.sqrt(me.distanceToSqr(p));
            var pos = p.getPosition(partial);
            double[] sp = Waypoints.project(mc, me, partial, pos.x, pos.y + p.getBbHeight() + 0.55, pos.z, sw, sh);
            if (sp == null) continue;
            boolean on = !Double.isNaN(sp[0]) && sp[0] >= margin && sp[0] <= sw - margin && sp[1] >= margin && sp[1] <= sh - margin;
            String name = f.name.isEmpty() ? p.getName().getString() : f.name;
            if (on) {
                drawn++;
                int cx = (int) Math.round(sp[0]), cy = (int) Math.round(sp[1]);
                Waypoints.diamond(g, cx, cy, r + 1, argb(s.alpha * 0.7f, 0x000000));
                Waypoints.diamond(g, cx, cy, r, color);
                Waypoints.diamond(g, cx, cy, Math.max(1, r - 2), argb(s.alpha, 0xFFFFFF));
                if (s.showName) label(g, mc, name, cx, cy - r - Math.round(11 * s.size), s.size, color, s.alpha);
                if (s.showDistance) label(g, mc, Waypoints.distanceText(dist), cx, cy + r + 3, s.size, argb(s.alpha, 0xE8ECF6), s.alpha);
            } else if (s.arrow) {
                edgeArrow(g, mc, sp, sw, sh, margin, r, s, color, name, dist);
            }
        }
    }

    /** Centred text, scaled by the size setting, on a faint dark plate. */
    private static void label(GuiGraphics g, Minecraft mc, String text, int cx, int y, float size, int color, float alpha) {
        int w = mc.font.width(text);
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(size, size);
        g.fill(-w / 2 - 2, -1, (w + 1) / 2 + 3, 9, argb(alpha * 0.4f, 0x000000));
        g.drawString(mc.font, text, -w / 2, 0, color, true);
        g.pose().popMatrix();
    }

    private static void edgeArrow(GuiGraphics g, Minecraft mc, double[] sp, int sw, int sh, int margin, int r,
                                  FriendStore.Settings s, int color, String name, double dist) {
        double dx, dy;
        if (Double.isNaN(sp[0])) {
            dx = sp[3];
            dy = -sp[4];
        } else {
            dx = sp[0] - sw / 2.0;
            dy = sp[1] - sh / 2.0;
        }
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6) {
            dx = 0;
            dy = -1;
            len = 1;
        }
        dx /= len;
        dy /= len;
        double hx = sw / 2.0 - margin, hy = sh / 2.0 - margin;
        double k = Math.min(Math.abs(dx) < 1e-6 ? 1e9 : hx / Math.abs(dx), Math.abs(dy) < 1e-6 ? 1e9 : hy / Math.abs(dy));
        float ex = (float) (sw / 2.0 + dx * k), ey = (float) (sh / 2.0 + dy * k);
        double ang = Math.atan2(dx, -dy);
        Waypoints.arrow(g, ex, ey, r + 4, ang, argb(s.alpha * 0.7f, 0x000000));
        Waypoints.arrow(g, ex, ey, r + 3, ang, color);
        drawn++;
        String text = s.showName ? mc.font.plainSubstrByWidth(name, 60) : "";
        if (s.showDistance) text = (text.isEmpty() ? "" : text + " ") + Waypoints.distanceText(dist);
        if (text.isEmpty()) return;
        int tw = mc.font.width(text);
        int tx = Math.max(2, Math.min(sw - tw - 2, Math.round(ex) - tw / 2));
        int ty = ey < sh / 2f ? Math.round(ey) + r + 7 : Math.round(ey) - r - 15;
        g.drawString(mc.font, text, tx, ty, argb(s.alpha, 0xE8ECF6), true);
    }

    // ------------------------------------------------------------------ panel

    /** One line of the panel. {@code dist} is negative for a friend who is online but not around. */
    private record Row(String name, int rgb, double dist) {}

    private static List<Row> rows(Minecraft mc, FriendStore store) {
        List<Row> out = new ArrayList<>();
        Set<UUID> online = new HashSet<>();
        for (Friends.Online o : Friends.online(mc)) online.add(o.id());
        for (FriendStore.Friend f : store.list()) {
            if (f.hudHidden) continue;
            UUID id = f.id();
            Player p = Friends.loaded(mc, id);
            String name = f.name.isEmpty() ? id.toString().substring(0, 8) : f.name;
            if (p != null) out.add(new Row(name, f.rgb(), Math.sqrt(mc.player.distanceToSqr(p))));
            else if (online.contains(id)) out.add(new Row(name, f.rgb(), -1));
        }
        out.sort(Comparator.comparing((Row r) -> r.dist < 0).thenComparingDouble(Row::dist)
            .thenComparing(r -> r.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private static void panel(GuiGraphics g, Minecraft mc, FriendStore store, FriendStore.Settings s) {
        List<Row> rows = rows(mc, store);
        if (rows.isEmpty()) return;
        int shown = Math.min(rows.size(), 8);
        boolean compact = s.hudCompact;
        int rowH = compact ? 10 : 13;
        int head = compact ? 0 : 13;
        int nameW = 0;
        for (int i = 0; i < shown; i++) nameW = Math.max(nameW, mc.font.width(rows.get(i).name));
        String far = I18n.get("winvisuals.gui.friends.hud.online");
        int distW = mc.font.width(far);
        for (int i = 0; i < shown; i++) {
            if (rows.get(i).dist >= 0) distW = Math.max(distW, mc.font.width(Waypoints.distanceText(rows.get(i).dist)));
        }
        int w = Math.max(compact ? 64 : 84, 14 + nameW + 10 + distW + 6);
        int h = head + shown * rowH + 4;
        int[] b = Huds.base("friends", g.guiWidth(), g.guiHeight());
        int x = b[0], y = b[1];
        Huds.begin(g, "friends", x, y, w, h);
        g.fill(x, y, x + w, y + h, Huds.fade(0xB20B0E18));
        g.fill(x, y, x + 2, y + h, Huds.fade(0xFF000000 | Palette.rgb(mc.level.getGameTime(), 0f)));
        int ty = y + 3;
        if (!compact) {
            g.drawString(mc.font, I18n.get("winvisuals.gui.friends.hud.title"), x + 7, ty, Huds.fade(0xFFE8ECF6), false);
            String count = String.valueOf(rows.size());
            g.drawString(mc.font, count, x + w - 5 - mc.font.width(count), ty, Huds.fade(0xFF9A9AA6), false);
            ty += head;
        }
        for (int i = 0; i < shown; i++) {
            Row r = rows.get(i);
            int rgb = 0xFF000000 | r.rgb;
            int dot = compact ? 3 : 4;
            int dy = ty + (rowH - dot) / 2 - 1;
            g.fill(x + 6, dy, x + 6 + dot, dy + dot, Huds.fade(r.dist < 0 ? 0x66000000 | r.rgb : rgb));
            g.drawString(mc.font, r.name, x + 6 + dot + 4, ty, Huds.fade(r.dist < 0 ? 0xFF9A9AA6 : rgb), false);
            String d = r.dist < 0 ? far : Waypoints.distanceText(r.dist);
            g.drawString(mc.font, d, x + w - 5 - mc.font.width(d), ty, Huds.fade(r.dist < 0 ? 0xFF6F7280 : 0xFFE8ECF6), false);
            ty += rowH;
        }
        Huds.end(g);
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
