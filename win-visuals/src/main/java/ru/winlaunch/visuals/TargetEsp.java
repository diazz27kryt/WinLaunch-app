package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Highlight of the selected target, drawn with the game's own 3D lines. The lines are depth tested, so
 * blocks hide them, and nothing is drawn for a target the player has no line of sight to.
 */
public final class TargetEsp {
    private TargetEsp() {}

    private static final int NATURAL = 0xFF5C8A;
    private static long frames = 0;

    /** Frames in which a highlight was drawn (used by the game test). */
    public static long frames() {
        return frames;
    }

    /** Called once per rendered frame while the world collects its debug lines. */
    public static void render(float partialTick) {
        ru.winlaunch.visuals.christmas.XmasEsp.render(partialTick);
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.targetEsp) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = CombatTracker.visibleTarget(mc);
        if (e == null || mc.level == null) return;

        // Move the box with the entity between ticks so it does not jitter.
        Vec3 pos = e.getPosition(partialTick);
        AABB raw = e.getBoundingBox().move(pos.subtract(e.position()));
        double hw = raw.getXsize() * 0.5 * cfg.espSize;
        double hz = raw.getZsize() * 0.5 * cfg.espSize;
        double hh = raw.getYsize() * 0.5 * cfg.espSize;
        Vec3 c = raw.getCenter();
        AABB box = new AABB(c.x - hw, c.y - hh, c.z - hz, c.x + hw, c.y + hh, c.z + hz);

        long t = mc.level.getGameTime();
        int rgb = Palette.pick(cfg.espColorSource, cfg.espColor, NATURAL, t, 0f);
        int color = argb(cfg.espAlpha, rgb);
        float width = 2.5f * cfg.espThickness;

        switch (cfg.espStyle) {
            case BOX -> box(box, color, width);
            case CORNERS -> corners(box, color, width);
            case FRAME -> frame(mc, c, Math.max(hw, hz) * 1.25, hh * 1.08, color, width);
            case GLOW -> {
                // A bright core surrounded by outlines that grow outwards and fade: a soft halo.
                double rx = Math.max(hw, hz) * 1.25;
                double ry = hh * 1.08;
                for (int k = 4; k >= 1; k--) {
                    frame(mc, c, rx + k * 0.035, ry + k * 0.035, argb(cfg.espAlpha * (0.55f - k * 0.11f), rgb), width * 2.0f);
                }
                frame(mc, c, rx, ry, color, width * 1.2f);
                circle(c.x, box.minY + 0.03, c.z, rx, color, width);
                circle(c.x, box.minY + 0.03, c.z, rx + 0.09, argb(cfg.espAlpha * 0.3f, rgb), width * 2.0f);
            }
            case MARKER -> marker(box, c, t + partialTick, color, width, Math.max(hw, hz) * 1.3);
            case ORBIT -> { EspShapes.begin(); EspShapes.orbit(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.5); }
            case SPIRAL -> { EspShapes.begin(); EspShapes.spiral(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.4); }
            case WEB -> { EspShapes.begin(); EspShapes.web(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.15); }
            case CIRCLE -> { EspShapes.begin(); EspShapes.circle(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.3); }
            case HELIX -> { EspShapes.begin(); EspShapes.helix(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.45); }
            case LIGHTNING -> lightning(box, c, t, rgb, cfg.espAlpha, cfg.espThickness);
            case RUNE -> rune(c, box.minY + 0.03, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.7);
            case CRYSTALS -> crystals(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.5);
            case AURA -> {
                lightning(box, c, t, rgb, cfg.espAlpha * 0.9f, cfg.espThickness);
                rune(c, box.minY + 0.03, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.7);
                crystals(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.5);
            }
        }
        frames++;
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24) | (rgb & 0xFFFFFF);
    }

    private static void line(double x0, double y0, double z0, double x1, double y1, double z1, int color, float width) {
        Gizmos.line(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1), color, width);
    }

    private static void box(AABB b, int color, float width) {
        double[] xs = {b.minX, b.maxX};
        double[] ys = {b.minY, b.maxY};
        double[] zs = {b.minZ, b.maxZ};
        for (double y : ys) {
            for (double z : zs) line(b.minX, y, z, b.maxX, y, z, color, width);
        }
        for (double x : xs) {
            for (double z : zs) line(x, b.minY, z, x, b.maxY, z, color, width);
        }
        for (double x : xs) {
            for (double y : ys) line(x, y, b.minZ, x, y, b.maxZ, color, width);
        }
    }

    /** Only the eight corners of the box. */
    private static void corners(AABB b, int color, float width) {
        double lx = b.getXsize() * 0.28, ly = b.getYsize() * 0.18, lz = b.getZsize() * 0.28;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? b.minX : b.maxX;
            double y = (i & 2) == 0 ? b.minY : b.maxY;
            double z = (i & 4) == 0 ? b.minZ : b.maxZ;
            line(x, y, z, x + ((i & 1) == 0 ? lx : -lx), y, z, color, width);
            line(x, y, z, x, y + ((i & 2) == 0 ? ly : -ly), z, color, width);
            line(x, y, z, x, y, z + ((i & 4) == 0 ? lz : -lz), color, width);
        }
    }

    /** A flat rectangle that always faces the player. */
    private static void frame(Minecraft mc, Vec3 c, double hw, double hh, int color, float width) {
        if (mc.player == null) return;
        double dx = c.x - mc.player.getX(), dz = c.z - mc.player.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        double rx = len < 1.0e-4 ? 1.0 : -dz / len;
        double rz = len < 1.0e-4 ? 0.0 : dx / len;
        double ax = c.x - rx * hw, az = c.z - rz * hw;
        double bx = c.x + rx * hw, bz = c.z + rz * hw;
        double low = c.y - hh, high = c.y + hh;
        line(ax, low, az, bx, low, bz, color, width);
        line(ax, high, az, bx, high, bz, color, width);
        line(ax, low, az, ax, high, az, color, width);
        line(bx, low, bz, bx, high, bz, color, width);
    }

    private static void circle(double x, double y, double z, double radius, int color, float width) {
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2.0 * i / steps, a1 = Math.PI * 2.0 * (i + 1) / steps;
            line(x + Math.cos(a0) * radius, y, z + Math.sin(a0) * radius,
                x + Math.cos(a1) * radius, y, z + Math.sin(a1) * radius, color, width);
        }
    }

    /** A spinning diamond above the head and a ring at the feet. */
    private static void marker(AABB b, Vec3 c, float time, int color, float width, double ring) {
        double y = b.maxY + 0.55 + Math.sin(time * 0.15) * 0.08;
        double r = 0.22;
        for (int i = 0; i < 4; i++) {
            double a0 = time * 0.12 + i * Math.PI / 2.0, a1 = a0 + Math.PI / 2.0;
            double x0 = c.x + Math.cos(a0) * r, z0 = c.z + Math.sin(a0) * r;
            double x1 = c.x + Math.cos(a1) * r, z1 = c.z + Math.sin(a1) * r;
            line(x0, y, z0, x1, y, z1, color, width);
            line(x0, y, z0, c.x, y + 0.3, c.z, color, width);
            line(x0, y, z0, c.x, y - 0.3, c.z, color, width);
        }
        circle(c.x, b.minY + 0.03, c.z, ring, color, width);
    }

    /** Glowing blobs that wind around the body in two spirals and turn slowly. */
    private static void helix(AABB b, Vec3 c, float time, int rgb, float alpha, float thickness, double radius) {
        int perStrand = 9;
        double height = b.getYsize() * 1.05;
        for (int strand = 0; strand < 2; strand++) {
            for (int k = 0; k < perStrand; k++) {
                double f = (double) k / perStrand;
                double a0 = time * 0.11 + strand * Math.PI + f * Math.PI * 3.2;
                double rise = (f + time * 0.012) % 1.0;
                double y = b.minY + 0.05 + rise * height;
                double a1 = a0 + 0.30;
                double x0 = c.x + Math.cos(a0) * radius, z0 = c.z + Math.sin(a0) * radius;
                double x1 = c.x + Math.cos(a1) * radius, z1 = c.z + Math.sin(a1) * radius;
                float edge = (float) Math.sin(rise * Math.PI);
                float a = alpha * (0.25f + 0.75f * edge);
                int white = Palette.lerp(rgb, 0xFFFFFF, 0.6f);
                line(x0, y, z0, x1, y + 0.03, z1, argb(a * 0.18f, rgb), 11f * thickness);
                line(x0, y, z0, x1, y + 0.03, z1, argb(a * 0.45f, rgb), 6f * thickness);
                line(x0, y, z0, x1, y + 0.03, z1, argb(a, white), 2.4f * thickness);
            }
        }
    }

    /** A line with a wide soft glow under a thin white-ish core. */
    private static void glowLine(double x0, double y0, double z0, double x1, double y1, double z1,
                                 int rgb, float alpha, float thickness) {
        int white = Palette.lerp(rgb, 0xFFFFFF, 0.75f);
        line(x0, y0, z0, x1, y1, z1, argb(alpha * 0.22f, rgb), 8f * thickness);
        line(x0, y0, z0, x1, y1, z1, argb(alpha, white), 2.0f * thickness);
    }

    /** Jagged electric arcs running up the body; they re-roll every two ticks so they crackle. */
    private static void lightning(AABB b, Vec3 c, long tick, int rgb, float alpha, float thickness) {
        double hx = b.getXsize() * 0.5, hz = b.getZsize() * 0.5, h = b.getYsize();
        for (int bolt = 0; bolt < 6; bolt++) {
            java.util.Random r = new java.util.Random((tick / 2) * 7919L + bolt * 104729L);
            double ang = r.nextDouble() * Math.PI * 2.0;
            int segs = 7;
            double px = c.x + Math.cos(ang) * hx * 1.1, pz = c.z + Math.sin(ang) * hz * 1.1;
            double py = b.minY + r.nextDouble() * h * 0.3;
            double span = h * (0.45 + r.nextDouble() * 0.5);
            for (int i = 0; i < segs; i++) {
                double ny = py + span / segs;
                double nx = px + (r.nextDouble() - 0.5) * 0.34, nz = pz + (r.nextDouble() - 0.5) * 0.34;
                // keep the arc hugging the body
                double dx = nx - c.x, dz = nz - c.z;
                double len = Math.max(1.0e-4, Math.sqrt(dx * dx + dz * dz));
                double lim = Math.max(hx, hz) * 1.25;
                if (len > lim) {
                    nx = c.x + dx / len * lim;
                    nz = c.z + dz / len * lim;
                }
                glowLine(px, py, pz, nx, ny, nz, rgb, alpha, thickness);
                px = nx;
                py = ny;
                pz = nz;
            }
        }
    }

    /** A magic circle on the ground: two rings, a turning pentagram and rune ticks between the rings. */
    private static void rune(Vec3 c, double y, float time, int rgb, float alpha, float thickness, double radius) {
        int white = Palette.lerp(rgb, 0xFFFFFF, 0.55f);
        float w = 2.2f * thickness;
        circle(c.x, y, c.z, radius, argb(alpha, white), w);
        circle(c.x, y, c.z, radius * 1.06, argb(alpha * 0.35f, rgb), w * 2.4f);
        circle(c.x, y, c.z, radius * 0.86, argb(alpha * 0.85f, white), w * 0.8f);
        double spin = time * 0.03;
        // pentagram
        double pr = radius * 0.84;
        for (int i = 0; i < 5; i++) {
            double a0 = spin + i * Math.PI * 2.0 / 5.0, a1 = spin + ((i + 2) % 5) * Math.PI * 2.0 / 5.0;
            line(c.x + Math.cos(a0) * pr, y, c.z + Math.sin(a0) * pr,
                c.x + Math.cos(a1) * pr, y, c.z + Math.sin(a1) * pr, argb(alpha * 0.9f, white), w * 0.9f);
        }
        // runes: short strokes between the two rings, turning the other way
        for (int i = 0; i < 18; i++) {
            double a = -spin * 1.6 + i * Math.PI * 2.0 / 18.0;
            double r0 = radius * 0.88, r1 = radius * (i % 3 == 0 ? 1.03 : 0.96);
            double ca = Math.cos(a), sa = Math.sin(a);
            line(c.x + ca * r0, y, c.z + sa * r0, c.x + ca * r1, y, c.z + sa * r1, argb(alpha * 0.8f, white), w * 0.7f);
            if (i % 2 == 0) {
                double a2 = a + 0.07;
                line(c.x + ca * r1, y, c.z + sa * r1, c.x + Math.cos(a2) * r0, y, c.z + Math.sin(a2) * r0,
                    argb(alpha * 0.7f, white), w * 0.6f);
            }
        }
    }

    /** Small glass diamonds that orbit the body, turning and bobbing. */
    private static void crystals(AABB b, Vec3 c, float time, int rgb, float alpha, float thickness, double radius) {
        int n = 7;
        double height = b.getYsize();
        int white = Palette.lerp(rgb, 0xFFFFFF, 0.6f);
        for (int i = 0; i < n; i++) {
            double a = time * (0.05 + (i % 3) * 0.012) + i * Math.PI * 2.0 / n;
            double rr = radius * (0.85 + 0.25 * Math.sin(i * 2.3 + time * 0.04));
            double cx = c.x + Math.cos(a) * rr, cz = c.z + Math.sin(a) * rr;
            double cy = b.minY + height * (0.15 + 0.75 * ((i * 0.37 + time * 0.004) % 1.0))
                + Math.sin(time * 0.1 + i) * 0.05;
            double s = 0.075 + 0.04 * (i % 3);
            double spin = time * 0.12 + i;
            double[][] eq = new double[4][];
            for (int k = 0; k < 4; k++) {
                double e = spin + k * Math.PI / 2.0;
                eq[k] = new double[] {cx + Math.cos(e) * s, cz + Math.sin(e) * s};
            }
            for (int k = 0; k < 4; k++) {
                double[] p0 = eq[k], p1 = eq[(k + 1) % 4];
                line(p0[0], cy, p0[1], p1[0], cy, p1[1], argb(alpha, white), 2.2f * thickness);
                line(p0[0], cy, p0[1], cx, cy + s * 1.7, cz, argb(alpha, white), 2.0f * thickness);
                line(p0[0], cy, p0[1], cx, cy - s * 1.7, cz, argb(alpha, white), 2.0f * thickness);
            }
            // soft glow along the vertical axis
            line(cx, cy - s * 1.7, cz, cx, cy + s * 1.7, cz, argb(alpha * 0.30f, rgb), 9f * thickness);
        }
    }
}
