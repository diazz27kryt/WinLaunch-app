package ru.winlaunch.visuals.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Shapes used by the cosmetics. Coordinates are in model space; every surface is drawn from both sides. */
final class Brush {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int STEPS = 192;
    private static final float[] SIN = new float[STEPS];
    private static final float[] COS = new float[STEPS];

    static {
        for (int i = 0; i < STEPS; i++) {
            SIN[i] = (float) Math.sin(Math.PI * 2 * i / STEPS);
            COS[i] = (float) Math.cos(Math.PI * 2 * i / STEPS);
        }
    }

    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final float alpha;

    Brush(PoseStack.Pose pose, VertexConsumer out, float alpha) {
        this.pose = pose;
        this.out = out;
        this.alpha = alpha;
    }

    static int argb(int a, int rgb) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int rgb, float k) {
        return lerp(rgb, 0xFFFFFF, k);
    }

    static int lerp(int c1, int c2, float k) {
        int r = (c1 >> 16) & 255, g = (c1 >> 8) & 255, b = c1 & 255;
        r += (int) ((((c2 >> 16) & 255) - r) * k);
        g += (int) ((((c2 >> 8) & 255) - g) * k);
        b += (int) (((c2 & 255) - b) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static int shade(int rgb, float k) {
        return lerp(0, rgb, k);
    }

    void vertex(float x, float y, float z, float u, float v, int color) {
        int a = (int) ((color >>> 24) * alpha);
        out.addVertex(pose, x, y, z)
            .setColor((a << 24) | (color & 0xFFFFFF))
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_BRIGHT)
            .setNormal(pose, 0f, -1f, 0f);
    }

    /** Four corners in order, each with its own colour; both windings. */
    void quad(float ax, float ay, float az, int ac, float bx, float by, float bz, int bc,
              float cx, float cy, float cz, int cc, float dx, float dy, float dz, int dc) {
        vertex(ax, ay, az, 0.5f, 0.5f, ac);
        vertex(bx, by, bz, 0.5f, 0.5f, bc);
        vertex(cx, cy, cz, 0.5f, 0.5f, cc);
        vertex(dx, dy, dz, 0.5f, 0.5f, dc);
        vertex(dx, dy, dz, 0.5f, 0.5f, dc);
        vertex(cx, cy, cz, 0.5f, 0.5f, cc);
        vertex(bx, by, bz, 0.5f, 0.5f, bc);
        vertex(ax, ay, az, 0.5f, 0.5f, ac);
    }

    void quad(float ax, float ay, float az, float bx, float by, float bz,
              float cx, float cy, float cz, float dx, float dy, float dz, int color) {
        quad(ax, ay, az, color, bx, by, bz, color, cx, cy, cz, color, dx, dy, dz, color);
    }

    /** A textured rectangle in the XY plane; u0 belongs to x0. */
    void image(float x0, float y0, float x1, float y1, float z, float u0, float u1, int color) {
        vertex(x0, y0, z, u0, 0f, color);
        vertex(x0, y1, z, u0, 1f, color);
        vertex(x1, y1, z, u1, 1f, color);
        vertex(x1, y0, z, u1, 0f, color);
        vertex(x0, y0, z, u0, 0f, color);
        vertex(x1, y0, z, u1, 0f, color);
        vertex(x1, y1, z, u1, 1f, color);
        vertex(x0, y1, z, u0, 1f, color);
    }

    /** A box with every face shaded a little differently so it keeps its volume under full-bright rendering. */
    void box(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int a) {
        int top = argb(a, rgb), side = argb(a, shade(rgb, 0.82f));
        int side2 = argb(a, shade(rgb, 0.68f)), bottom = argb(a, shade(rgb, 0.5f));
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, top);
        quad(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, bottom);
        quad(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, side);
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, side);
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, side2);
        quad(x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, side2);
    }

    /** A thin beam between two points: two crossed ribbons, visible from any angle. */
    void line(float ax, float ay, float az, float bx, float by, float bz, float w, int ac, int bc) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) return;
        dx /= len;
        dy /= len;
        dz /= len;
        // A side vector: cross with Z, or with X when the beam runs along Z.
        float sx = dy, sy = -dx, sz = 0f;
        if (sx * sx + sy * sy < 0.01f) {
            sx = 0f;
            sy = dz;
            sz = -dy;
        }
        float n = w / (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx *= n;
        sy *= n;
        sz *= n;
        float tx = dy * sz - dz * sy, ty = dz * sx - dx * sz, tz = dx * sy - dy * sx;
        quad(ax - sx, ay - sy, az - sz, ac, ax + sx, ay + sy, az + sz, ac, bx + sx, by + sy, bz + sz, bc,
            bx - sx, by - sy, bz - sz, bc);
        quad(ax - tx, ay - ty, az - tz, ac, ax + tx, ay + ty, az + tz, ac, bx + tx, by + ty, bz + tz, bc,
            bx - tx, by - ty, bz - tz, bc);
    }

    /** A beam with a soft halo around it. */
    void beam(float ax, float ay, float az, float bx, float by, float bz, float w, int rgb, float glow) {
        int core = argb(245, mix(rgb, 0.45f));
        line(ax, ay, az, bx, by, bz, w, core, core);
        if (glow > 0f) {
            int soft = argb((int) (55 * glow), rgb);
            line(ax, ay, az, bx, by, bz, w * 2.8f, soft, soft);
        }
    }

    /** A gem: two four-sided pyramids base to base. */
    void crystal(float x, float y, float z, float rx, float ry, int rgb, int a) {
        for (int i = 0; i < 4; i++) {
            float c0 = i == 0 ? rx : i == 2 ? -rx : 0f, s0 = i == 1 ? rx : i == 3 ? -rx : 0f;
            float c1 = i == 3 ? rx : i == 1 ? -rx : 0f, s1 = i == 0 ? rx : i == 2 ? -rx : 0f;
            int light = argb(a, mix(rgb, i % 2 == 0 ? 0.5f : 0.15f));
            int dark = argb(a, shade(rgb, i % 2 == 0 ? 0.85f : 0.55f));
            quad(x, y - ry, z, light, x + c0, y, z + s0, light, x + c1, y, z + s1, light, x, y - ry, z, light);
            quad(x, y + ry, z, dark, x + c0, y, z + s0, dark, x + c1, y, z + s1, dark, x, y + ry, z, dark);
        }
    }

    /** A flat ring lying horizontally, with a round cross-section. */
    void torus(float y, float radius, float tube, int color) {
        int seg = 64, sides = 8, st = STEPS / seg, ss = STEPS / sides;
        for (int i = 0; i < seg; i++) {
            int a0 = i * st, a1 = (a0 + st) % STEPS;
            for (int j = 0; j < sides; j++) {
                int b0 = j * ss, b1 = (b0 + ss) % STEPS;
                float r0 = radius + COS[b0] * tube, r1 = radius + COS[b1] * tube;
                float y0 = y + SIN[b0] * tube, y1 = y + SIN[b1] * tube;
                vertex(COS[a0] * r0, y0, SIN[a0] * r0, 0.5f, 0.5f, color);
                vertex(COS[a1] * r0, y0, SIN[a1] * r0, 0.5f, 0.5f, color);
                vertex(COS[a1] * r1, y1, SIN[a1] * r1, 0.5f, 0.5f, color);
                vertex(COS[a0] * r1, y1, SIN[a0] * r1, 0.5f, 0.5f, color);
            }
        }
    }

    /** A circle or polygon of beams facing forward (XY plane), turned by {@code turn} radians. */
    void polygon(float cx, float cy, float z, float r, int sides, float turn, float w, int color) {
        float px = cx + (float) Math.cos(turn) * r, py = cy + (float) Math.sin(turn) * r;
        for (int i = 1; i <= sides; i++) {
            double a = turn + Math.PI * 2 * i / sides;
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            line(px, py, z, x, y, z, w, color, color);
            px = x;
            py = y;
        }
    }

    /** The side of a cone or cylinder between two rings; each ring has its own height, depth offset and radius. */
    void tube(float y0, float cz0, float r0, float y1, float cz1, float r1, int rgb) {
        int seg = 32, st = STEPS / seg;
        for (int i = 0; i < seg; i++) {
            int a0 = i * st, a1 = (a0 + st) % STEPS;
            float k = 0.7f + 0.3f * (float) Math.cos(Math.PI * 2 * i / seg - 0.8);
            quad(COS[a0] * r0, y0, cz0 + SIN[a0] * r0, COS[a1] * r0, y0, cz0 + SIN[a1] * r0,
                COS[a1] * r1, y1, cz1 + SIN[a1] * r1, COS[a0] * r1, y1, cz1 + SIN[a0] * r1, argb(255, shade(rgb, k)));
        }
    }

    void disc(float y, float cz, float r, int rgb) {
        int seg = 32, st = STEPS / seg, c = argb(255, rgb);
        for (int i = 0; i < seg; i++) {
            int a0 = i * st, a1 = (a0 + st) % STEPS;
            quad(0f, y, cz, COS[a0] * r, y, cz + SIN[a0] * r, COS[a1] * r, y, cz + SIN[a1] * r,
                COS[a1] * r, y, cz + SIN[a1] * r, c);
        }
    }

    /** A flat disc facing forward (in the XY plane). */
    void lens(float cx, float cy, float z, float r, int color) {
        int seg = 24, st = STEPS / seg;
        for (int i = 0; i < seg; i++) {
            int a0 = i * st, a1 = (a0 + st) % STEPS;
            quad(cx, cy, z, cx + COS[a0] * r, cy + SIN[a0] * r, z, cx + COS[a1] * r, cy + SIN[a1] * r, z,
                cx + COS[a1] * r, cy + SIN[a1] * r, z, color);
        }
    }
}
