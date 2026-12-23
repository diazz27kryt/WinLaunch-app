package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Target marks made of glowing ribbons, bolts, rings and crystals around the target. Everything is a layered
 * translucent shape (a wide soft layer, a narrower one and a bright core), so it reads as light and not as a wire.
 */
public final class EspShapes {
    private EspShapes() {}

    /** {width multiplier, alpha multiplier, mix with white}. */
    private static final float[][] SOFT = {{3.2f, 0.10f, 0f}, {1.9f, 0.22f, 0.10f}, {1.0f, 0.85f, 0.55f}};
    private static final float[][] THIN = {{3.0f, 0.14f, 0f}, {1.0f, 0.95f, 0.6f}};

    private static final int MAXP = 96;
    private static final double[] X = new double[MAXP], Y = new double[MAXP], Z = new double[MAXP], W = new double[MAXP];
    private static final float[] A = new float[MAXP];
    private static Vec3 cam = Vec3.ZERO;

    private static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24) | (rgb & 0xFFFFFF);
    }

    private static void rect(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        GizmoStyle s = GizmoStyle.fill(color);
        Gizmos.rect(a, b, c, d, s);
        Gizmos.rect(d, c, b, a, s);
    }

    /** Camera-facing ribbon through the first n points of X/Y/Z with half widths W and alphas A. */
    private static void ribbon(int n, int rgb, float[][] layers, float alpha) {
        if (n < 2) return;
        double[] sx = new double[n], sy = new double[n], sz = new double[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            double tx = X[b] - X[a], ty = Y[b] - Y[a], tz = Z[b] - Z[a];
            double vx = cam.x - X[i], vy = cam.y - Y[i], vz = cam.z - Z[i];
            double cx = ty * vz - tz * vy, cy = tz * vx - tx * vz, cz = tx * vy - ty * vx;
            double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (len < 1e-6) {
                sx[i] = 0;
                sy[i] = 1;
                sz[i] = 0;
            } else {
                sx[i] = cx / len;
                sy[i] = cy / len;
                sz[i] = cz / len;
            }
        }
        for (float[] l : layers) {
            for (int i = 0; i < n - 1; i++) {
                float al = (A[i] + A[i + 1]) * 0.5f * l[1] * alpha;
                if (al < 0.01f) continue;
                int col = argb(al, Palette.lerp(rgb, 0xFFFFFF, l[2]));
                double w0 = W[i] * l[0], w1 = W[i + 1] * l[0];
                rect(new Vec3(X[i] - sx[i] * w0, Y[i] - sy[i] * w0, Z[i] - sz[i] * w0),
                    new Vec3(X[i] + sx[i] * w0, Y[i] + sy[i] * w0, Z[i] + sz[i] * w0),
                    new Vec3(X[i + 1] + sx[i + 1] * w1, Y[i + 1] + sy[i + 1] * w1, Z[i + 1] + sz[i + 1] * w1),
                    new Vec3(X[i + 1] - sx[i + 1] * w1, Y[i + 1] - sy[i + 1] * w1, Z[i + 1] - sz[i + 1] * w1), col);
            }
        }
    }

    private static void line(double x0, double y0, double z0, double x1, double y1, double z1, int color, float width) {
        Gizmos.line(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1), color, width);
    }

    public static void begin() {
        cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
    }

    // ------------------------------------------------------------------ comets: curved swooshes circling the body

    public static void orbit(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double height = b.getYsize();
        for (int k = 0; k < 3; k++) {
            double tiltA = 0.55 + k * 0.45, tiltB = k * 2.1;
            double speed = (0.085 + 0.02 * k) * (k == 1 ? -1 : 1);
            double head = time * speed + k * 2.1;
            double rr = radius * (1.0 + 0.12 * k);
            double yc = b.minY + height * (0.35 + 0.2 * k);
            int n = 40;
            double span = 2.0;
            for (int i = 0; i < n; i++) {
                double f = (double) i / (n - 1);
                double ang = head - f * span * Math.signum(speed);
                double ex = Math.cos(ang) * rr, ez = Math.sin(ang) * rr;
                double ey = Math.sin(ang) * rr * Math.sin(tiltA) * 0.9;
                ez *= Math.cos(tiltA);
                double rx = ex * Math.cos(tiltB) - ez * Math.sin(tiltB), rz = ex * Math.sin(tiltB) + ez * Math.cos(tiltB);
                X[i] = c.x + rx;
                Y[i] = yc + ey * 0.8;
                Z[i] = c.z + rz;
                W[i] = (0.02 + 0.1 * Math.pow(1.0 - f, 0.8)) * thick;
                A[i] = (float) Math.pow(1.0 - f, 1.3);
            }
            ribbon(n, rgb, SOFT, alpha);
        }
    }

    // ------------------------------------------------------------------ spiral ribbon up the body

    public static void spiral(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double height = b.getYsize() * 1.1;
        for (int s = 0; s < 2; s++) {
            int n = 64;
            double phase = time * 0.07 * (s == 0 ? 1 : -1) + s * Math.PI;
            double turns = 2.4;
            double headF = (time * 0.018 + s * 0.5) % 1.0;
            for (int i = 0; i < n; i++) {
                double f = (double) i / (n - 1);
                double ang = phase + f * Math.PI * 2 * turns * (s == 0 ? 1 : -1);
                X[i] = c.x + Math.cos(ang) * radius * (1.0 + 0.08 * Math.sin(f * 9 + time * 0.1));
                Y[i] = b.minY + 0.02 + f * height;
                Z[i] = c.z + Math.sin(ang) * radius * (1.0 + 0.08 * Math.sin(f * 9 + time * 0.1));
                double d = ((headF - f) % 1.0 + 1.0) % 1.0;
                W[i] = (0.025 + 0.05 * (1.0 - d)) * thick * (s == 0 ? 1.0 : 0.6);
                A[i] = (float) (Math.pow(1.0 - d, 1.5) * Math.sin(Math.PI * f));
            }
            ribbon(n, rgb, SOFT, alpha);
        }
    }

    // ------------------------------------------------------------------ electric web

    public static void web(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        int seed = (int) (time / 2.5f);
        double height = b.getYsize();
        for (int k = 0; k < 8; k++) {
            java.util.Random r = new java.util.Random(seed * 7919L + k * 104729L);
            double a0 = r.nextDouble() * Math.PI * 2, a1 = a0 + (r.nextDouble() - 0.5) * 3.0;
            double y0 = b.minY + r.nextDouble() * height, y1 = b.minY + r.nextDouble() * height;
            int n = 8;
            for (int i = 0; i < n; i++) {
                double f = (double) i / (n - 1);
                double ang = a0 + (a1 - a0) * f;
                double rad = radius * (0.95 + 0.25 * Math.sin(f * Math.PI));
                double jx = i == 0 || i == n - 1 ? 0 : (r.nextDouble() - 0.5) * 0.14;
                double jy = i == 0 || i == n - 1 ? 0 : (r.nextDouble() - 0.5) * 0.14;
                X[i] = c.x + Math.cos(ang) * rad + jx;
                Y[i] = y0 + (y1 - y0) * f + jy;
                Z[i] = c.z + Math.sin(ang) * rad + jx;
                W[i] = 0.012 * thick;
                A[i] = 0.75f + 0.25f * (float) Math.sin(time * 1.3 + k);
            }
            ribbon(n, rgb, THIN, alpha);
        }
    }

    // ------------------------------------------------------------------ magic circle

    public static void circle(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double y = b.minY + 0.03;
        double r = radius * 1.6;
        int gold = Palette.lerp(rgb, 0xFFE9A8, 0.55f);
        ring(c, y, r, gold, alpha, thick, 40);
        ring(c, y, r * 0.86, gold, alpha * 0.75f, thick, 40);
        ring(c, y, r * 1.12, gold, alpha * 0.45f, thick, 40);
        // runes: short ticks between the outer rings
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12 + time * 0.012;
            double r0 = r * 0.88, r1 = r * (i % 2 == 0 ? 1.06 : 0.98);
            line(c.x + Math.cos(a) * r0, y, c.z + Math.sin(a) * r0, c.x + Math.cos(a) * r1, y, c.z + Math.sin(a) * r1,
                argb(alpha * 0.7f, gold), 1.6f * thick);
        }
        // two counter-rotating triangles make the star
        for (int t = 0; t < 2; t++) {
            double rot = time * 0.02 * (t == 0 ? 1 : -1) + t * Math.PI / 3.0;
            for (int i = 0; i < 3; i++) {
                double a0 = rot + i * Math.PI * 2 / 3, a1 = rot + (i + 1) * Math.PI * 2 / 3;
                double sr = r * 0.84;
                double x0 = c.x + Math.cos(a0) * sr, z0 = c.z + Math.sin(a0) * sr, x1 = c.x + Math.cos(a1) * sr, z1 = c.z + Math.sin(a1) * sr;
                line(x0, y, z0, x1, y, z1, argb(alpha * 0.18f, gold), 6f * thick);
                line(x0, y, z0, x1, y, z1, argb(alpha * 0.9f, Palette.lerp(gold, 0xFFFFFF, 0.4f)), 1.8f * thick);
            }
        }
        ring(c, y, r * 0.3, gold, alpha * 0.8f, thick, 20);
        // a ring that rises along the body and fades
        double rise = (time * 0.02) % 1.0;
        double ry = b.minY + rise * b.getYsize() * 1.1;
        float fade = (float) Math.sin(Math.PI * rise);
        ring(c, ry, radius * 1.05, rgb, alpha * fade, thick, 28);
    }

    private static void ring(Vec3 c, double y, double r, int rgb, float alpha, float thick, int steps) {
        for (int i = 0; i < steps; i++) {
            double a0 = Math.PI * 2 * i / steps, a1 = Math.PI * 2 * (i + 1) / steps;
            double x0 = c.x + Math.cos(a0) * r, z0 = c.z + Math.sin(a0) * r, x1 = c.x + Math.cos(a1) * r, z1 = c.z + Math.sin(a1) * r;
            line(x0, y, z0, x1, y, z1, argb(alpha * 0.16f, rgb), 7f * thick);
            line(x0, y, z0, x1, y, z1, argb(alpha * 0.9f, Palette.lerp(rgb, 0xFFFFFF, 0.35f)), 1.7f * thick);
        }
    }

    // ------------------------------------------------------------------ soft round glow, always facing the camera

    private static final int SIDES = 8;

    private static void disc(Vec3 p, double r, int color) {
        double vx = cam.x - p.x, vy = cam.y - p.y, vz = cam.z - p.z;
        double h = Math.sqrt(vx * vx + vz * vz), len = Math.sqrt(h * h + vy * vy);
        if (h < 1e-4 || len < 1e-4) return;
        double rx = vz / h, rz = -vx / h;
        double ux = vy * rz / len, uy = (vz * rx - vx * rz) / len, uz = -vy * rx / len;
        Vec3[] v = new Vec3[SIDES];
        for (int i = 0; i < SIDES; i++) {
            double a = Math.PI * 2 * i / SIDES, cs = Math.cos(a) * r, sn = Math.sin(a) * r;
            v[i] = new Vec3(p.x + rx * cs + ux * sn, p.y + uy * sn, p.z + rz * cs + uz * sn);
        }
        for (int i = 0; i < SIDES; i += 2) rect(p, v[i], v[i + 1], v[(i + 2) % SIDES], color);
    }

    /** A glowing ball: faint wide halo, denser body, white-hot core. */
    private static void orb(Vec3 p, double r, int rgb, float alpha) {
        if (alpha < 0.02f) return;
        disc(p, r * 2.6, argb(alpha * 0.07f, rgb));
        disc(p, r * 1.7, argb(alpha * 0.16f, rgb));
        disc(p, r, argb(alpha * 0.55f, Palette.lerp(rgb, 0xFFFFFF, 0.25f)));
        disc(p, r * 0.48, argb(alpha, Palette.lerp(rgb, 0xFFFFFF, 0.85f)));
    }

    // ------------------------------------------------------------------ souls: glowing orbs with smoky tails

    private static Vec3 soulAt(AABB b, Vec3 c, double time, int i, double radius) {
        int pair = i / 2;
        double a = time * 0.16 + (i % 2) * Math.PI + pair * Math.PI / 3.0;
        double tilt = (pair - 1) * 0.55;
        double r = radius * (1.0 + 0.06 * Math.sin(time * 0.09 + i));
        double y = c.y + b.getYsize() * ((pair - 1) * 0.2 + 0.22 * Math.sin(a) * Math.sin(tilt)
            + 0.04 * Math.sin(time * 0.13 + i * 2.0));
        return new Vec3(c.x + Math.cos(a) * r, y, c.z + Math.sin(a) * r);
    }

    public static void souls(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        int n = 22;
        for (int s = 0; s < 6; s++) {
            for (int i = 0; i < n; i++) {
                double f = (double) i / (n - 1);
                Vec3 p = soulAt(b, c, time - i * 0.42, s, radius);
                X[i] = p.x;
                Y[i] = p.y;
                Z[i] = p.z;
                W[i] = (0.008 + 0.075 * (1.0 - f)) * thick;
                A[i] = (float) Math.pow(1.0 - f, 1.4);
            }
            ribbon(n, rgb, SOFT, alpha * 0.85f);
            orb(soulAt(b, c, time, s, radius), 0.085 * thick, rgb, alpha);
            // two embers left behind
            for (int k = 1; k <= 2; k++) {
                Vec3 p = soulAt(b, c, time - 6.0 - k * 3.0, s, radius);
                double wob = 0.05 * k;
                orb(p.add(Math.sin(time * 0.3 + s + k) * wob, Math.cos(time * 0.23 + s * 2 + k) * wob, 0),
                    0.022 * thick, rgb, alpha * (0.6f - 0.2f * k));
            }
        }
    }

    // ------------------------------------------------------------------ rings: thin halos sliding up and down the body

    public static void rings(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double height = b.getYsize();
        for (int k = 0; k < 3; k++) {
            double phase = time * 0.085 - k * 0.55;
            float a = alpha * (1.0f - 0.28f * k);
            double r = radius * (1.0 + 0.1 * k);
            int n = 49;
            for (int i = 0; i < n; i++) {
                double f = (double) i / (n - 1);
                double ang = f * Math.PI * 2;
                X[i] = c.x + Math.cos(ang) * r;
                Y[i] = b.minY + height * (0.5 + 0.5 * Math.sin(phase));
                Z[i] = c.z + Math.sin(ang) * r;
                W[i] = 0.016 * thick;
                // a bright arc runs around each ring
                A[i] = (float) (0.55 + 0.45 * Math.sin(ang + time * 0.12 * (k == 1 ? -1 : 1) + k * 2.0));
            }
            ribbon(n, rgb, SOFT, a);
            orb(new Vec3(c.x + Math.cos(time * 0.14 + k * 2.1) * r, Y[0], c.z + Math.sin(time * 0.14 + k * 2.1) * r),
                0.035 * thick, rgb, a);
        }
    }

    // ------------------------------------------------------------------ helix: comets climbing the body

    public static void helix(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double height = b.getYsize() * 1.05;
        for (int s = 0; s < 4; s++) {
            double offset = (s / 2) * 0.5;
            double head = (time * 0.016 + offset) % 1.0;
            int n = 0;
            for (int i = 0; i < 26; i++) {
                double t = time - i * 0.7;
                double rise = ((t * 0.016 + offset) % 1.0 + 1.0) % 1.0;
                if (rise > head) break; // the tail must not jump back to the top
                double f = i / 25.0;
                double ang = t * 0.14 + (s % 2) * Math.PI + offset * Math.PI;
                X[n] = c.x + Math.cos(ang) * radius;
                Y[n] = b.minY + 0.02 + rise * height;
                Z[n] = c.z + Math.sin(ang) * radius;
                W[n] = (0.008 + 0.07 * (1.0 - f)) * thick;
                A[n] = (float) (Math.pow(1.0 - f, 1.2) * Math.sin(Math.PI * rise));
                n++;
            }
            ribbon(n, rgb, SOFT, alpha);
            if (n > 0) orb(new Vec3(X[0], Y[0], Z[0]), 0.07 * thick, rgb, alpha * (float) Math.sin(Math.PI * head));
        }
    }

    // ------------------------------------------------------------------ crystals

    public static void crystals(AABB b, Vec3 c, float time, int rgb, float alpha, float thick, double radius) {
        double height = b.getYsize();
        int count = 13;
        for (int i = 0; i < count; i++) {
            double fr = (i * 0.618034) % 1.0;
            double ang = i * 2.399963 + time * (0.035 + 0.02 * fr) * (i % 2 == 0 ? 1 : -1);
            double rad = radius * (0.85 + 0.55 * ((i * 0.37) % 1.0));
            double cx = c.x + Math.cos(ang) * rad, cz = c.z + Math.sin(ang) * rad;
            double cy = b.minY + 0.1 + fr * height * 1.05 + Math.sin(time * 0.08 + i) * 0.06;
            double size = (0.06 + 0.07 * ((i * 0.53) % 1.0)) * thick;
            shard(cx, cy, cz, size, time * 0.09 + i, rgb, alpha);
        }
    }

    /** A faceted gem that always faces the camera and spins around the view axis. */
    private static void shard(double x, double y, double z, double size, double spin, int rgb, float alpha) {
        double vx = cam.x - x, vy = cam.y - y, vz = cam.z - z;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (vl < 1e-4) return;
        vx /= vl;
        vy /= vl;
        vz /= vl;
        double rx = vz, ry = 0, rz = -vx;
        double rl = Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-6) return;
        rx /= rl;
        rz /= rl;
        double ux = vy * rz - vz * ry, uy = vz * rx - vx * rz, uz = vx * ry - vy * rx;
        double cs = Math.cos(spin), sn = Math.sin(spin);
        double ax = rx * cs + ux * sn, ay = ry * cs + uy * sn, az = rz * cs + uz * sn;
        double bx = -rx * sn + ux * cs, by = -ry * sn + uy * cs, bz = -rz * sn + uz * cs;
        double h = size * 1.6, w = size;
        Vec3 top = new Vec3(x + bx * h, y + by * h, z + bz * h);
        Vec3 bot = new Vec3(x - bx * h, y - by * h, z - bz * h);
        Vec3 right = new Vec3(x + ax * w, y + ay * w, z + az * w);
        Vec3 left = new Vec3(x - ax * w, y - ay * w, z - az * w);
        Vec3 mid = new Vec3(x + (ax * 0.25 + bx * 0.3) * w, y + (ay * 0.25 + by * 0.3) * w, z + (az * 0.25 + bz * 0.3) * w);
        // soft glow behind
        double g = 2.2;
        rect(new Vec3(x + bx * h * g, y + by * h * g, z + bz * h * g), new Vec3(x + ax * w * g, y + ay * w * g, z + az * w * g),
            new Vec3(x - bx * h * g, y - by * h * g, z - bz * h * g), new Vec3(x - ax * w * g, y - ay * w * g, z - az * w * g),
            argb(alpha * 0.10f, rgb));
        rect(top, right, mid, mid, argb(alpha * 0.95f, Palette.lerp(rgb, 0xFFFFFF, 0.55f)));
        rect(right, bot, mid, mid, argb(alpha * 0.85f, rgb));
        rect(bot, left, mid, mid, argb(alpha * 0.8f, Palette.lerp(rgb, 0x000000, 0.25f)));
        rect(left, top, mid, mid, argb(alpha * 0.9f, Palette.lerp(rgb, 0xFFFFFF, 0.3f)));
        int edge = argb(alpha, Palette.lerp(rgb, 0xFFFFFF, 0.8f));
        Gizmos.line(top, right, edge, 1.4f);
        Gizmos.line(right, bot, edge, 1.4f);
        Gizmos.line(bot, left, edge, 1.4f);
        Gizmos.line(left, top, edge, 1.4f);
    }
}
