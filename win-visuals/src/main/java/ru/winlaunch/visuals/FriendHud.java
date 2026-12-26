package ru.winlaunch.visuals;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.gui.HudKit;

/** Friend markers in the world and the round minimap that shows nobody but the added friends. */
public final class FriendHud {
    private FriendHud() {}

    public static final int MAP = 96;
    private static final int TEXT = 0xFFF2F3F7;
    private static final int DIM = 0xFFAEB1BC;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    /** Smoothed minimap positions, so shared coordinates glide instead of jumping. */
    private static final Map<String, double[]> SMOOTH = new HashMap<>();
    private static long lastFrame;
    private static int mapDots, markers;

    public static int mapDots() {
        return mapDots;
    }

    public static int markers() {
        return markers;
    }

    /** "287 бл." or "1.2k бл.". */
    public static String blocks(double d) {
        String n = d < 1000 ? String.valueOf(Math.round(d)) : String.format(java.util.Locale.ROOT, "%.1fk", d / 1000);
        return I18n.get("winvisuals.gui.fr.blocks", n);
    }

    public static String time(long millis) {
        return TIME.format(Instant.ofEpochMilli(millis));
    }

    public static int color(FriendTracker.Status s) {
        return switch (s) {
            case ONLINE -> 0xFF5CE37A;
            case STALE -> 0xFFFFD23F;
            case LOST -> 0xFFFF5C5C;
            case OFFLINE -> 0xFF8A8D96;
        };
    }

    private record Friend(String id, String name, int shape, FriendTracker.Status status, Vec3 pos, long seen) {}

    /** Tracked friends that have a position in this world and dimension. */
    private static List<Friend> friends(Minecraft mc, float partial) {
        List<Friend> out = new ArrayList<>();
        int index = -1;
        for (Map.Entry<String, String> f : VisualsConfig.get().friends.entrySet()) {
            index++;
            VisualsConfig.FriendData d = FriendTracker.data(f.getKey());
            if (!d.track || !FriendTracker.hasPosition(mc, d) || !Waypoints.dimKey(mc).equals(d.dim)) continue;
            Player p = FriendTracker.visible(mc, f.getKey());
            Vec3 pos = p != null ? p.getPosition(partial) : new Vec3(d.x, d.y, d.z);
            FriendTracker.Status s = p != null ? FriendTracker.Status.ONLINE : FriendTracker.status(mc, f.getKey());
            out.add(new Friend(f.getKey(), f.getValue(), index % 4, s, pos, d.seen));
        }
        return out;
    }

    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg, float partial) {
        if (mc.player == null || mc.level == null || mc.options.hideGui || (!cfg.friendWaypoints && !cfg.friendMap)) return;
        List<Friend> list = friends(mc, partial);
        if (cfg.friendWaypoints) markers(g, mc, list, partial);
        if (cfg.friendMap) map(g, mc, cfg, list, partial);
    }

    private static void markers(GuiGraphics g, Minecraft mc, List<Friend> list, float partial) {
        LocalPlayer p = mc.player;
        int sw = g.guiWidth(), sh = g.guiHeight(), margin = 22;
        List<int[]> taken = new ArrayList<>();
        for (Friend f : list) {
            double dist = p.getPosition(partial).distanceTo(f.pos);
            double[] s = Waypoints.project(mc, p, partial, f.pos.x, f.pos.y + 2.3, f.pos.z, sw, sh);
            String d = blocks(dist);
            boolean on = !Double.isNaN(s[0]) && s[0] >= margin && s[0] <= sw - margin && s[1] >= margin && s[1] <= sh - margin;
            markers++;
            if (on) {
                int cx = (int) Math.round(s[0]), cy = (int) Math.round(s[1]);
                Waypoints.diamond(g, cx, cy, 5, 0xCC000000);
                Waypoints.diamond(g, cx, cy, 3, TEXT);
                // The age is written out for anything that is not live.
                String second = f.status == FriendTracker.Status.ONLINE ? d : d + " · " + I18n.get("winvisuals.gui.fr.seen", time(f.seen));
                int w = Math.max(HudKit.textWidth(f.name, 1f) + 10, HudKit.textWidth(second, 0.85f)) + 12;
                int x = cx - w / 2, y = cy - 32;
                HudKit.fill(g, x, y, w, 24, 6, 0xC00B0D14);
                HudKit.outline(g, x, y, w, 24, 6, 0x50FFFFFF);
                HudKit.dot(g, x + 8, y + 7, color(f.status));
                HudKit.fill(g, x + 6, y + 5, 4, 4, 2, color(f.status));
                HudKit.text(g, f.name, x + 14, y + 3, TEXT, 1f);
                HudKit.text(g, second, x + 6, y + 14, DIM, 0.85f);
            } else {
                double dx = Double.isNaN(s[0]) ? s[3] : s[0] - sw / 2.0;
                double dy = Double.isNaN(s[0]) ? -s[4] : s[1] - sh / 2.0;
                double len = Math.hypot(dx, dy);
                if (len < 1e-6) {
                    dx = 0;
                    dy = 1;
                    len = 1;
                }
                dx /= len;
                dy /= len;
                double k = Math.min(Math.abs(dx) < 1e-6 ? 1e9 : (sw / 2.0 - margin) / Math.abs(dx),
                    Math.abs(dy) < 1e-6 ? 1e9 : (sh / 2.0 - margin) / Math.abs(dy));
                float ex = (float) (sw / 2.0 + dx * k), ey = (float) (sh / 2.0 + dy * k);
                double angle = Math.atan2(dx, -dy);
                Waypoints.arrow(g, ex, ey, 8, angle, 0xCC000000);
                Waypoints.arrow(g, ex, ey, 6, angle, color(f.status));
                String label = f.name + " " + d;
                int w = HudKit.textWidth(label, 0.85f);
                int tx = Math.max(3, Math.min(sw - w - 3, Math.round(ex) - w / 2));
                int ty = ey < sh / 2f ? Math.round(ey) + 9 : Math.round(ey) - 17;
                ty = freeRow(taken, tx, ty, w, 9, ty < sh / 2 ? 10 : -10);
                HudKit.text(g, label, tx, ty, TEXT, 0.85f);
            }
        }
    }

    // ------------------------------------------------------------------ minimap

    /**
     * Spreads angles (radians) so that neighbours on the rim are at least {@code gap} apart.
     * Returns the new angles in the input order.
     */
    public static double[] spread(double[] angles, double gap) {
        int n = angles.length;
        double[] out = angles.clone();
        if (n < 2) return out;
        gap = Math.min(gap, Math.PI * 2 / n);
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> angles[i]));
        for (int pass = 0; pass < 60; pass++) {
            boolean moved = false;
            for (int k = 0; k < n; k++) {
                int a = order[k], b = order[(k + 1) % n];
                double diff = out[b] - out[a] + (k == n - 1 ? Math.PI * 2 : 0);
                if (diff < gap - 1e-4) {
                    double push = (gap - diff) / 2;
                    out[a] -= push;
                    out[b] += push;
                    moved = true;
                }
            }
            if (!moved) break;
        }
        return out;
    }

    private static void shape(GuiGraphics g, int shape, int x, int y, int color) {
        switch (shape) {
            case 0 -> Waypoints.diamond(g, x, y, 3, color);
            case 1 -> HudKit.fill(g, x - 3, y - 3, 7, 7, 3, color);
            case 2 -> g.fill(x - 2, y - 2, x + 3, y + 3, color);
            default -> Waypoints.fillTriangle(g, x, y - 3.5f, x - 3.5f, y + 3, x + 3.5f, y + 3, color);
        }
    }

    private static void map(GuiGraphics g, Minecraft mc, VisualsConfig cfg, List<Friend> list, float partial) {
        int[] b = Huds.base("friendmap", g.guiWidth(), g.guiHeight());
        Huds.begin(g, "friendmap", b[0], b[1], b[2], b[3]);
        int x = b[0], y = b[1], cx = x + MAP / 2, cy = y + MAP / 2;
        float radius = MAP / 2f - 8;
        HudKit.glow(g, x - 8, y - 6, MAP + 16, MAP + 16, 0x50000000);
        disc(g, cx, cy, MAP / 2, Huds.fade(0xB80B0D14));
        ring(g, cx, cy, MAP / 2, Huds.fade(0x90FFFFFF));
        ring(g, cx, cy, MAP / 4, Huds.fade(0x30FFFFFF));

        LocalPlayer p = mc.player;
        double yaw = p.getViewYRot(partial);
        String[] letters = {"S", "W", "N", "E"};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90 - yaw);
            int lx = (int) Math.round(cx + Math.sin(a) * (radius + 2)), ly = (int) Math.round(cy - Math.cos(a) * (radius + 2));
            HudKit.text(g, letters[i], lx - HudKit.textWidth(letters[i], 0.75f) / 2, ly - 3, Huds.fade(i == 2 ? TEXT : DIM), 0.75f);
        }
        Waypoints.arrow(g, cx, cy, 5, 0, Huds.fade(TEXT));

        long now = System.currentTimeMillis();
        float ease = Math.min(1f, (now - lastFrame) / 150f);
        lastFrame = now;
        List<Friend> shown = new ArrayList<>(), far = new ArrayList<>();
        List<double[]> farInfo = new ArrayList<>();
        List<int[]> taken = new ArrayList<>();
        taken.add(new int[] {cx - 5, cy - 5, 10, 10});
        Vec3 me = p.getPosition(partial);
        for (Friend f : list) {
            if (!FriendTracker.data(f.id).onMap) continue;
            double[] s = SMOOTH.computeIfAbsent(f.id, k -> new double[] {f.pos.x, f.pos.z});
            boolean jump = Math.hypot(f.pos.x - s[0], f.pos.z - s[1]) > 64;
            s[0] += (f.pos.x - s[0]) * (jump ? 1f : ease);
            s[1] += (f.pos.z - s[1]) * (jump ? 1f : ease);
            double dx = s[0] - me.x, dz = s[1] - me.z;
            double flat = Math.hypot(dx, dz);
            double rel = Math.toRadians(Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
            rel = Math.atan2(Math.sin(rel), Math.cos(rel));
            double dist = me.distanceTo(f.pos);
            mapDots++;
            if (flat <= cfg.friendMapRange) {
                double r = flat / cfg.friendMapRange * (radius - 7);
                int px = (int) Math.round(cx + Math.sin(rel) * r), py = (int) Math.round(cy - Math.cos(rel) * r);
                shape(g, f.shape, px, py, color(f.status));
                taken.add(new int[] {px - 3, py - 3, 7, 7});
                shown.add(f);
                farInfo.add(new double[] {px, py, dist, 0});
            } else {
                far.add(f);
                shown.add(f);
                farInfo.add(new double[] {0, 0, dist, 1, rel});
            }
        }
        // Friends beyond the map: arrows on the rim, spread so they never cover each other.
        double[] angles = new double[far.size()];
        int k = 0;
        for (double[] i : farInfo) {
            if (i[3] == 1) angles[k++] = i[4];
        }
        double[] placed = spread(angles, 15.0 / radius);
        k = 0;
        for (int i = 0; i < shown.size(); i++) {
            double[] info = farInfo.get(i);
            if (info[3] != 1) continue;
            float ax = (float) (cx + Math.sin(placed[k]) * (radius - 4)), ay = (float) (cy - Math.cos(placed[k]) * (radius - 4));
            Waypoints.arrow(g, ax, ay, 5, angles[k], color(shown.get(i).status));
            info[0] = ax;
            info[1] = ay;
            taken.add(new int[] {Math.round(ax) - 4, Math.round(ay) - 4, 9, 9});
            k++;
        }
        if (cfg.friendMapNames || cfg.friendMapDistance) {
            for (int i = 0; i < shown.size(); i++) {
                double[] info = farInfo.get(i);
                String label = cfg.friendMapNames ? shown.get(i).name : "";
                if (cfg.friendMapDistance) label = (label.isEmpty() ? "" : label + " ") + blocks(info[2]);
                label(g, label, (int) info[0], (int) info[1], cx, taken);
            }
        }
        Huds.end(g);
    }

    /** Writes a label next to a point in the first of several places that is still free. */
    private static void label(GuiGraphics g, String s, int px, int py, int cx, List<int[]> taken) {
        int w = HudKit.textWidth(s, 0.7f) + 4, h = 8;
        int side = px > cx ? px - w - 5 : px + 5;
        int[][] spots = {{px - w / 2, py + 5}, {px - w / 2, py - 13}, {side, py - 4}, {px - w / 2, py + 13}, {px - w / 2, py - 21}};
        int[] pick = null;
        for (int[] c : spots) {
            boolean free = true;
            for (int[] t : taken) {
                if (c[0] < t[0] + t[2] && c[0] + w > t[0] && c[1] < t[1] + t[3] && c[1] + h > t[1]) {
                    free = false;
                    break;
                }
            }
            if (free) {
                pick = c;
                break;
            }
        }
        if (pick == null) pick = new int[] {px - w / 2, freeRow(taken, px - w / 2, py + 5, w, h, py > cx - MAP / 2 + 10 ? -9 : 9)};
        taken.add(new int[] {pick[0], pick[1], w, h});
        HudKit.fill(g, pick[0], pick[1], w, h, 3, Huds.fade(0xB0000000));
        HudKit.text(g, s, pick[0] + 2, pick[1] + 1, Huds.fade(TEXT), 0.7f);
    }

    /** The first y from {@code y}, stepping by {@code step}, where the box does not cover an earlier one; remembers it. */
    private static int freeRow(List<int[]> taken, int x, int y, int w, int h, int step) {
        for (int tries = 0; tries < 12; tries++) {
            boolean free = true;
            for (int[] t : taken) {
                if (x < t[0] + t[2] && x + w > t[0] && y < t[1] + t[3] && y + h > t[1]) {
                    free = false;
                    break;
                }
            }
            if (free) break;
            y += step;
        }
        taken.add(new int[] {x, y, w, h});
        return y;
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5)));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5)));
            double next = Math.abs(dy + 0.5) + 1;
            int inner = next >= r ? 0 : (int) Math.round(Math.sqrt(r * r - next * next));
            int edge = Math.max(1, half - inner);
            g.fill(cx - half, cy + dy, cx - half + edge, cy + dy + 1, color);
            g.fill(cx + half - edge, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    // ------------------------------------------------------------------ world

    /** A thin white beam at each friend's marker (depth-tested, so it does not show through terrain). */
    public static void renderWorld(float partial) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || !cfg.friendWaypoints || mc.player == null || mc.level == null) return;
        for (Friend f : friends(mc, partial)) {
            double d = mc.player.position().distanceTo(f.pos);
            if (d < 6 || d > 400) continue;
            int c = f.status == FriendTracker.Status.ONLINE ? 0xA0FFFFFF : (color(f.status) & 0xFFFFFF) | 0x80000000;
            Gizmos.line(f.pos.add(0, 2.6, 0), f.pos.add(0, 40, 0), c, 2.5f);
        }
    }
}
