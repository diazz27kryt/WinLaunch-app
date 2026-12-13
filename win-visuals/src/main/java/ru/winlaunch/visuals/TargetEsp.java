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
        int rgb = Friends.is(e) ? Friends.COLOR : Palette.pick(cfg.espColorSource, cfg.espColor, NATURAL, t, 0f);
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
            case CRYSTALS -> { EspShapes.begin(); EspShapes.crystals(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.5); }
            case HELIX -> helix(box, c, t + partialTick, rgb, cfg.espAlpha, cfg.espThickness, Math.max(hw, hz) * 1.45);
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
}
