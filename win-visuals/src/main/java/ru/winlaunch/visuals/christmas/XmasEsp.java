package ru.winlaunch.visuals.christmas;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.CombatTracker;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.christmas.XmasConfig.Opt;

/**
 * Christmas styles of the target highlight. They are drawn for the same target as the normal Target ESP and use the
 * same line renderer, so nothing extra is created per frame beyond a few dozen lines. Visual only.
 */
public final class XmasEsp {
    private XmasEsp() {}

    private static final int RED = 0xE5303A, GREEN = 0x2FCB4A, ICE = 0x8FD8FF, WHITE = 0xFFFFFF;
    private static long frames;

    public static long frames() {
        return frames;
    }

    private static Opt on(String id) {
        XmasConfig x = VisualsConfig.get().xmas;
        if (x.fx == null) return null;
        Opt o = x.fx.get(id);
        return o != null && o.on ? o : null;
    }

    /** Called once per frame from {@code TargetEsp.render}, while the world collects its lines. */
    public static void render(float pt) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.xmas.any()) return;
        Opt box = on("esp_box"), snow = on("esp_snow"), frost = on("esp_frost"), glow = on("esp_glow");
        if (box == null && snow == null && frost == null && glow == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = CombatTracker.visibleTarget(mc);
        if (e == null || mc.level == null) return;
        Vec3 pos = e.getPosition(pt);
        AABB b = e.getBoundingBox().move(pos.subtract(e.position()));
        double t = mc.level.getGameTime() + pt;
        frames++;
        if (box != null) christmasBox(b, box, t);
        if (snow != null) snowOutline(b, snow, t);
        if (frost != null) frostGlow(b, frost, t);
        if (glow != null) christmasGlow(b, glow, t);
    }

    private static int col(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static void line(double x0, double y0, double z0, double x1, double y1, double z1, int color, float w) {
        Gizmos.line(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1), color, w);
    }

    /** The 12 edges of a box, each cut into {@code segs} pieces that alternate between two colours. */
    private static void edges(AABB b, int c1, int c2, int segs, float w, double shift) {
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        for (int i = 0; i < 8; i++) {
            for (int axis = 0; axis < 3; axis++) {
                if (((i >> axis) & 1) != 0) continue;
                int j = i | (1 << axis);
                double fx = xs[i & 1], fy = ys[(i >> 1) & 1], fz = zs[(i >> 2) & 1];
                double tx = xs[j & 1], ty = ys[(j >> 1) & 1], tz = zs[(j >> 2) & 1];
                for (int s = 0; s < segs; s++) {
                    double k0 = (double) s / segs, k1 = (double) (s + 1) / segs;
                    line(fx + (tx - fx) * k0, fy + (ty - fy) * k0, fz + (tz - fz) * k0,
                        fx + (tx - fx) * k1, fy + (ty - fy) * k1, fz + (tz - fz) * k1, ((s + (int) shift) & 1) == 0 ? c1 : c2, w);
                }
            }
        }
    }

    private static void christmasBox(AABB b, Opt o, double t) {
        float w = 2.5f * o.thickness;
        int c1 = col(o.rgb(RED), o.opacity), c2 = col(GREEN, o.opacity);
        edges(b, c1, c2, 4, w, t * 0.1 * o.speed);
        // Santa hat on top: a ring, a cone leaning to the back and a white pom-pom.
        double cx = (b.minX + b.maxX) * 0.5, cz = (b.minZ + b.maxZ) * 0.5, top = b.maxY;
        double r = Math.max(b.getXsize(), b.getZsize()) * 0.5 * 0.9 * o.size;
        double hh = 0.55 * o.size;
        int n = 10;
        int hat = col(RED, o.opacity), rim = col(WHITE, o.opacity);
        double tipX = cx + r * 0.45, tipY = top + hh, tipZ = cz;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            double x0 = cx + Math.cos(a0) * r, z0 = cz + Math.sin(a0) * r, x1 = cx + Math.cos(a1) * r, z1 = cz + Math.sin(a1) * r;
            line(x0, top, z0, x1, top, z1, rim, w * 1.4f);
            line(x0, top + 0.04, z0, x1, top + 0.04, z1, rim, w);
            line(x0, top + 0.04, z0, tipX, tipY, tipZ, hat, w);
        }
        double p = 0.06 * o.size;
        line(tipX - p, tipY, tipZ, tipX + p, tipY, tipZ, rim, w * 2f);
        line(tipX, tipY - p, tipZ, tipX, tipY + p, tipZ, rim, w * 2f);
        line(tipX, tipY, tipZ - p, tipX, tipY, tipZ + p, rim, w * 2f);
    }

    private static void snowOutline(AABB b, Opt o, double t) {
        float w = 2.2f * o.thickness;
        int rgb = o.rgb(WHITE);
        // Thin full edges, bright corner pieces.
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        for (int i = 0; i < 8; i++) {
            double fx = xs[i & 1], fy = ys[(i >> 1) & 1], fz = zs[(i >> 2) & 1];
            for (int axis = 0; axis < 3; axis++) {
                if (((i >> axis) & 1) != 0) continue;
                int j = i | (1 << axis);
                double tx = xs[j & 1], ty = ys[(j >> 1) & 1], tz = zs[(j >> 2) & 1];
                line(fx, fy, fz, tx, ty, tz, col(rgb, o.opacity * 0.35f), w * 0.6f);
            }
            for (int axis = 0; axis < 3; axis++) {
                int j = i ^ (1 << axis);
                double tx = xs[j & 1], ty = ys[(j >> 1) & 1], tz = zs[(j >> 2) & 1];
                line(fx, fy, fz, fx + (tx - fx) * 0.25, fy + (ty - fy) * 0.25, fz + (tz - fz) * 0.25, col(rgb, o.opacity), w * 1.4f);
            }
        }
        // Little snowflakes falling along the sides.
        int flakes = Math.max(3, Math.round(8 * o.intensity * VisualsConfig.get().xmas.q()));
        double h = b.getYsize();
        for (int i = 0; i < flakes; i++) {
            double ph = (t * 0.02 * o.speed + i * 0.137) % 1.0;
            double a = i * 2.399 + t * 0.01 * o.speed;
            double rx = b.getXsize() * 0.5 + 0.12, rz = b.getZsize() * 0.5 + 0.12;
            double fx = (b.minX + b.maxX) * 0.5 + Math.cos(a) * rx, fz = (b.minZ + b.maxZ) * 0.5 + Math.sin(a) * rz;
            double fy = b.maxY + 0.2 - ph * (h + 0.3);
            double s = 0.05 * o.size;
            int c = col(rgb, o.opacity * (float) (1.0 - ph * 0.6));
            line(fx - s, fy, fz, fx + s, fy, fz, c, w * 0.8f);
            line(fx, fy - s, fz, fx, fy + s, fz, c, w * 0.8f);
            line(fx, fy, fz - s, fx, fy, fz + s, c, w * 0.8f);
        }
    }

    private static void frostGlow(AABB b, Opt o, double t) {
        float w = 2.2f * o.thickness;
        int rgb = o.rgb(ICE);
        double pulse = 0.85 + 0.15 * Math.sin(t * 0.15 * o.speed);
        for (int k = 4; k >= 1; k--) {
            double g = k * 0.045 * o.glow * o.size;
            AABB bb = b.inflate(g);
            edges(bb, col(rgb, (float) (o.opacity * (0.5 - k * 0.1) * pulse)), col(rgb, (float) (o.opacity * (0.5 - k * 0.1) * pulse)),
                1, w * (1f + k * 0.5f), 0);
        }
        edges(b, col(0xFFFFFF, o.opacity), col(rgb, o.opacity), 2, w * 1.2f, 0);
        // Ice crystals growing from the top corners.
        double[] xs = {b.minX, b.maxX}, zs = {b.minZ, b.maxZ};
        for (int i = 0; i < 4; i++) {
            double len = (0.28 + 0.1 * Math.sin(t * 0.2 + i)) * o.size;
            double x = xs[i & 1], z = zs[(i >> 1) & 1];
            double dx = (i & 1) == 0 ? -0.1 : 0.1, dz = (i & 2) == 0 ? -0.1 : 0.1;
            line(x, b.maxY, z, x + dx * 0.5, b.maxY + len, z + dz * 0.5, col(WHITE, o.opacity), w * 1.6f);
            line(x, b.maxY, z, x + dx, b.maxY + len * 0.6, z + dz, col(rgb, o.opacity), w * 1.2f);
        }
    }

    private static void christmasGlow(AABB b, Opt o, double t) {
        float w = 2.4f * o.thickness;
        double pulse = 0.65 + 0.35 * Math.sin(t * 0.2 * o.speed);
        int red = col(o.rgb(RED), (float) (o.opacity * pulse)), green = col(GREEN, (float) (o.opacity * (1.3 - pulse)));
        edges(b, red, red, 1, w * 1.4f, 0);
        AABB outer = b.inflate(0.07 * o.glow * o.size);
        edges(outer, green, green, 1, w * 1.8f, 0);
        edges(b.inflate(0.14 * o.glow * o.size), col(o.rgb(RED), o.opacity * 0.2f), col(GREEN, o.opacity * 0.2f), 1, w * 2.6f, 0);
        // A ring on the ground whose colours run around.
        double cx = (b.minX + b.maxX) * 0.5, cz = (b.minZ + b.maxZ) * 0.5, y = b.minY + 0.03;
        double r = Math.max(b.getXsize(), b.getZsize()) * 0.7 * o.size;
        int n = 24;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n + t * 0.05 * o.speed, a1 = Math.PI * 2 * (i + 1) / n + t * 0.05 * o.speed;
            line(cx + Math.cos(a0) * r, y, cz + Math.sin(a0) * r, cx + Math.cos(a1) * r, y, cz + Math.sin(a1) * r,
                (i & 1) == 0 ? col(o.rgb(RED), o.opacity) : col(GREEN, o.opacity), w);
        }
    }
}
