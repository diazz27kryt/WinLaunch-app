package ru.winlaunch.visuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.VisualsConfig.ColorSource;
import ru.winlaunch.visuals.VisualsConfig.LandingStyle;

/**
 * Flat marks drawn on the ground under the player when he jumps or lands: a glassy blue wave ring, a circle with angle
 * ticks, a smiley and a ring of glowing runes. They grow quickly, hold for a moment and fade.
 */
public final class LandingDecals {
    private LandingDecals() {}

    private static final int LIFE = 56;
    private static final int MAX = 10;

    private static final class Decal {
        final LandingStyle style;
        final double x, y, z;
        final float yaw;
        final long start;
        final float size;

        Decal(LandingStyle style, double x, double y, double z, float yaw, long start, float size) {
            this.size = size;
            this.style = style;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.start = start;
        }
    }

    private static final List<Decal> DECALS = new ArrayList<>();
    private static long frames;

    public static int active() {
        return DECALS.size();
    }

    public static long frames() {
        return frames;
    }

    public static void spawn(ClientLevel level, Player p, LandingStyle style, float size) {
        spawn(level, p, p.getY(), style, size);
    }

    /** A mark under the player at the given height. New styles: add to the enum and to the switch in render. */
    public static void spawn(ClientLevel level, Player p, double y, LandingStyle style, float size) {
        if (style == LandingStyle.CLASSIC) return;
        if (DECALS.size() >= MAX) DECALS.remove(0);
        DECALS.add(new Decal(style, p.getX(), y, p.getZ(), p.getYRot(), level.getGameTime(), size));
    }

    public static void clear() {
        DECALS.clear();
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24) | (rgb & 0xFFFFFF);
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        GizmoStyle s = GizmoStyle.fill(color);
        Gizmos.rect(a, b, c, d, s);
        Gizmos.rect(d, c, b, a, s);
    }

    private static void line(double x0, double y, double z0, double x1, double z1, int color, float width) {
        Gizmos.line(new Vec3(x0, y, z0), new Vec3(x1, y, z1), color, width);
    }

    /** Called once per rendered frame with the other world marks. */
    public static void render(float partialTick) {
        VisualsConfig cfg = VisualsConfig.get();
        if (DECALS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || mc.level == null) {
            DECALS.clear();
            return;
        }
        long now = mc.level.getGameTime();
        DECALS.removeIf(d -> now - d.start > LIFE);
        for (Decal d : new ArrayList<>(DECALS)) {
            float age = now - d.start + partialTick;
            float grow = (1f - (float) Math.pow(1f - Math.min(1f, age / 7f), 3)) * d.size;
            float fade = Math.min(1f, (LIFE - age) / 16f);
            if (fade <= 0.01f) continue;
            switch (d.style) {
                case WAVE -> wave(d, age, grow, fade, now);
                case UNIT -> unit(d, age, grow, fade, now);
                case SMILEY -> smiley(d, age, grow, fade, now);
                case RUNES -> runes(d, age, grow, fade, now);
                default -> { }
            }
        }
        frames++;
    }

    private static int color(int natural, long now, float off) {
        return Palette.pick(ColorSource.NATURAL, "", natural, now, off);
    }

    // ------------------------------------------------------------------ glassy blue wave ring

    private static void wave(Decal d, float age, float grow, float fade, long now) {
        int blue = color(0x4FA8FF, now, 0f);
        double R = 1.5 * grow;
        double y = d.y + 0.03;
        int steps = 56;
        for (int band = 0; band < 3; band++) {
            double phase = age * 0.09 * (band % 2 == 0 ? 1 : -1) + band * 2.0;
            double rBase = R * (0.78 + 0.11 * band);
            for (int i = 0; i < steps; i++) {
                double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
                double r0 = rBase * (1 + 0.07 * Math.sin(a0 * 3 + phase)), r1 = rBase * (1 + 0.07 * Math.sin(a1 * 3 + phase));
                double w0 = R * (0.06 + 0.05 * (1 + Math.sin(a0 * 2 + phase * 0.8 + band)) * 0.5 * (band + 1));
                double w1 = R * (0.06 + 0.05 * (1 + Math.sin(a1 * 2 + phase * 0.8 + band)) * 0.5 * (band + 1));
                double yy = y + band * 0.012;
                Vec3 a = new Vec3(d.x + Math.cos(a0) * (r0 - w0), yy, d.z + Math.sin(a0) * (r0 - w0));
                Vec3 b = new Vec3(d.x + Math.cos(a0) * (r0 + w0), yy, d.z + Math.sin(a0) * (r0 + w0));
                Vec3 c = new Vec3(d.x + Math.cos(a1) * (r1 + w1), yy, d.z + Math.sin(a1) * (r1 + w1));
                Vec3 e = new Vec3(d.x + Math.cos(a1) * (r1 - w1), yy, d.z + Math.sin(a1) * (r1 - w1));
                float al = fade * (0.16f + 0.1f * band);
                quad(a, b, c, e, argb(al, Palette.lerp(blue, 0xFFFFFF, 0.1f * band)));
                // brighter hair line along the outer edge
                line(d.x + Math.cos(a0) * (r0 + w0), yy + 0.004, d.z + Math.sin(a0) * (r0 + w0),
                    d.x + Math.cos(a1) * (r1 + w1), d.z + Math.sin(a1) * (r1 + w1), argb(fade * 0.7f, Palette.lerp(blue, 0xFFFFFF, 0.55f)), 1.4f);
            }
        }
    }

    // ------------------------------------------------------------------ circle with angle ticks and chords

    private static void unit(Decal d, float age, float grow, float fade, long now) {
        int col = color(0xE8F2FF, now, 0f);
        int accent = color(0x4FD0FF, now, 0.3f);
        double R = 1.45 * grow;
        double y = d.y + 0.03;
        int steps = 72;
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
            line(d.x + Math.cos(a0) * R, y, d.z + Math.sin(a0) * R, d.x + Math.cos(a1) * R, d.z + Math.sin(a1) * R, argb(fade * 0.95f, col), 2.2f);
        }
        for (int deg = 0; deg < 360; deg += 10) {
            double a = Math.toRadians(deg);
            boolean big = deg % 30 == 0 || deg % 45 == 0;
            double r0 = R * (big ? 0.88 : 0.94), r1 = R * 1.04;
            line(d.x + Math.cos(a) * r0, y, d.z + Math.sin(a) * r0, d.x + Math.cos(a) * r1, d.z + Math.sin(a) * r1, argb(fade * (big ? 0.95f : 0.55f), col), big ? 1.8f : 1.1f);
        }
        // axes
        line(d.x - R, y, d.z, d.x + R, d.z, argb(fade * 0.7f, col), 1.4f);
        line(d.x, y, d.z - R, d.x, d.z + R, argb(fade * 0.7f, col), 1.4f);
        // chords for the special angles: a rectangle of lines to the axes, like a unit circle table
        int[] marks = {30, 45, 60, 120, 135, 150, 210, 225, 240, 300, 315, 330};
        double sweep = Math.min(1.0, age / 14.0);
        for (int deg : marks) {
            double a = Math.toRadians(deg);
            double px = d.x + Math.cos(a) * R, pz = d.z + Math.sin(a) * R;
            int c = deg % 90 == 45 ? accent : (deg % 30 == 0 ? Palette.lerp(accent, 0xFFD54A, 0.8f) : col);
            line(px, y + 0.004, pz, d.x + Math.cos(a) * R, d.z, argb(fade * 0.55f * (float) sweep, c), 1.2f);
            line(px, y + 0.004, pz, d.x, d.z + Math.sin(a) * R, argb(fade * 0.55f * (float) sweep, c), 1.2f);
            double s = 0.045;
            quad(new Vec3(px - s, y + 0.008, pz - s), new Vec3(px + s, y + 0.008, pz - s), new Vec3(px + s, y + 0.008, pz + s), new Vec3(px - s, y + 0.008, pz + s),
                argb(fade, Palette.lerp(c, 0xFFFFFF, 0.3f)));
        }
        // a turning radius with a swept arc, the mark of an angle
        double sa = age * 0.16;
        line(d.x, y + 0.006, d.z, d.x + Math.cos(sa) * R, d.z + Math.sin(sa) * R, argb(fade, accent), 2.4f);
        for (int i = 0; i < 18; i++) {
            double a0 = sa - 0.9 + i * 0.05, a1 = a0 + 0.05;
            line(d.x + Math.cos(a0) * R * 0.45, y + 0.006, d.z + Math.sin(a0) * R * 0.45, d.x + Math.cos(a1) * R * 0.45, d.z + Math.sin(a1) * R * 0.45,
                argb(fade * (i / 18f), accent), 2.0f);
        }
    }

    // ------------------------------------------------------------------ smiley

    private static void disc(double x, double y, double z, double rx, double rz, double rot, int color, int steps) {
        double c = Math.cos(rot), s = Math.sin(rot);
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
            double x0 = Math.cos(a0) * rx, z0 = Math.sin(a0) * rz, x1 = Math.cos(a1) * rx, z1 = Math.sin(a1) * rz;
            Vec3 centre = new Vec3(x, y, z);
            Vec3 p0 = new Vec3(x + x0 * c - z0 * s, y, z + x0 * s + z0 * c);
            Vec3 p1 = new Vec3(x + x1 * c - z1 * s, y, z + x1 * s + z1 * c);
            quad(centre, p0, p1, p1, color);
        }
    }

    private static void smiley(Decal d, float age, float grow, float fade, long now) {
        int yellow = color(0xFFE23A, now, 0f);
        int black = 0x0A0804;
        double R = 1.1 * grow * (1.0 + 0.04 * Math.sin(age * 0.5));
        double rot = Math.toRadians(d.yaw) + Math.PI;
        double c = Math.cos(rot), s = Math.sin(rot);
        double y = d.y + 0.04;
        disc(d.x, y, d.z, R, R, 0, argb(fade, yellow), 40);
        disc(d.x - R * 0.2, y + 0.02, d.z - R * 0.25, R * 0.5, R * 0.4, 0, argb(fade * 0.25f, 0xFFFFFF), 24);
        // outline, eyes and smile are thick lines on top, so nothing is drawn twice in the same place
        int steps = 48;
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
            line(d.x + Math.cos(a0) * R, y + 0.03, d.z + Math.sin(a0) * R, d.x + Math.cos(a1) * R, d.z + Math.sin(a1) * R, argb(fade, black), 5f);
        }
        for (int side = -1; side <= 1; side += 2) {
            double ex = side * R * 0.34, ez = -R * 0.28;
            Vec3 a = face(d, ex, ez - R * 0.13, c, s, y + 0.03), b = face(d, ex, ez + R * 0.13, c, s, y + 0.03);
            Gizmos.line(a, b, argb(fade, black), 11f);
        }
        int seg = 24;
        for (int i = 0; i < seg; i++) {
            double[] p0 = smilePoint((double) i / seg, R), p1 = smilePoint((double) (i + 1) / seg, R);
            Gizmos.line(face(d, p0[0], p0[1], c, s, y + 0.03), face(d, p1[0], p1[1], c, s, y + 0.03), argb(fade, black), 7f);
        }
    }

    private static double[] smilePoint(double t, double R) {
        double x = (t - 0.5) * 2 * R * 0.62;
        double z = R * 0.12 + R * 0.38 * (1.0 - Math.pow((t - 0.5) * 2, 2)) * 0.9 - R * 0.0;
        return new double[] {x, z};
    }

    private static Vec3 face(Decal d, double fx, double fz, double c, double s, double y) {
        return new Vec3(d.x + fx * c - fz * s, y, d.z + fx * s + fz * c);
    }

    // ------------------------------------------------------------------ rune circle

    private static void runes(Decal d, float age, float grow, float fade, long now) {
        int fire = color(0xFF8A2A, now, 0f);
        int hot = Palette.lerp(fire, 0xFFE2A0, 0.55f);
        double R = 1.7 * grow;
        double y = d.y + 0.03;
        double spin = age * 0.03;
        ring(d, y, R, fire, hot, fade, 2.0f, 64);
        ring(d, y, R * 0.93, fire, hot, fade * 0.8f, 1.4f, 64);
        ring(d, y, R * 0.7, fire, hot, fade, 1.8f, 48);
        ring(d, y, R * 0.42, fire, hot, fade * 0.9f, 1.6f, 36);
        // glyph band between the outer rings
        for (int i = 0; i < 40; i++) {
            Random r = new Random(i * 7771L + 5);
            double a = Math.PI * 2 * i / 40 + spin;
            double cx = d.x + Math.cos(a) * R * 0.965, cz = d.z + Math.sin(a) * R * 0.965;
            double tx = -Math.sin(a), tz = Math.cos(a), nx = Math.cos(a), nz = Math.sin(a);
            double gx = cx, gz = cz;
            for (int sgm = 0; sgm < 3; sgm++) {
                double du = (r.nextDouble() - 0.3) * R * 0.04, dn = (r.nextDouble() - 0.5) * R * 0.04;
                double ex = gx + tx * du + nx * dn, ez = gz + tz * du + nz * dn;
                line(gx, y + 0.004, gz, ex, ez, argb(fade * 0.9f, hot), 1.5f);
                gx = ex;
                gz = ez;
            }
        }
        // two counter-rotating squares and a triangle make the star
        for (int k = 0; k < 2; k++) {
            double rot = spin * (k == 0 ? 1 : -1.4) + k * Math.PI / 4;
            polygon(d, y + 0.006, R * 0.7, 4, rot, fire, hot, fade);
        }
        polygon(d, y + 0.01, R * 0.42, 3, -spin * 2, fire, hot, fade);
        polygon(d, y + 0.012, R * 0.42, 3, -spin * 2 + Math.PI, fire, hot, fade);
        // sparks rising
        Random rs = new Random(d.start * 13);
        for (int i = 0; i < 26; i++) {
            double a = rs.nextDouble() * Math.PI * 2, rr = Math.sqrt(rs.nextDouble()) * R * 0.9;
            double life = (age * (0.02 + rs.nextDouble() * 0.03) + rs.nextDouble()) % 1.0;
            double sx = d.x + Math.cos(a) * rr, sz = d.z + Math.sin(a) * rr;
            double sy = y + life * (0.5 + rs.nextDouble());
            Gizmos.line(new Vec3(sx, sy, sz), new Vec3(sx, sy + 0.09, sz), argb(fade * (1f - (float) life), hot), 2.0f);
        }
    }

    private static void ring(Decal d, double y, double r, int fire, int hot, float fade, float width, int steps) {
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
            line(d.x + Math.cos(a0) * r, y, d.z + Math.sin(a0) * r, d.x + Math.cos(a1) * r, d.z + Math.sin(a1) * r, argb(fade * 0.2f, fire), width * 4.5f);
            line(d.x + Math.cos(a0) * r, y, d.z + Math.sin(a0) * r, d.x + Math.cos(a1) * r, d.z + Math.sin(a1) * r, argb(fade * 0.95f, hot), width);
        }
    }

    private static void polygon(Decal d, double y, double r, int n, double rot, int fire, int hot, float fade) {
        for (int i = 0; i < n; i++) {
            double a0 = rot + Math.PI * 2 * i / n, a1 = rot + Math.PI * 2 * (i + 1) / n;
            double x0 = d.x + Math.cos(a0) * r, z0 = d.z + Math.sin(a0) * r, x1 = d.x + Math.cos(a1) * r, z1 = d.z + Math.sin(a1) * r;
            line(x0, y, z0, x1, z1, argb(fade * 0.18f, fire), 6f);
            line(x0, y, z0, x1, z1, argb(fade * 0.95f, hot), 1.6f);
        }
    }
}
