package ru.winlaunch.visuals;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.VisualsConfig.TrailType;

/**
 * Ribbon trails: the path of a player is stored as a list of points and drawn every frame as a solid strip of
 * polygons that always faces the camera. The strip gets thinner and more transparent towards its tail, and the glow
 * is made of a few wider, fainter strips under the bright core. Nothing here is a particle.
 */
public final class RibbonTrails {
    private RibbonTrails() {}

    private static final int CAP = 100;
    private static final int PINK = 0xFF5CC8;
    private static final int VIOLET = 0xB36CFF;
    private static final int CYAN = 0x6FE8FF;
    private static final int AMBER = 0xFFB84A;
    private static final int DASH_BLUE = 0x6C7CFF;

    /** Path of one entity, newest point first. */
    private static final class Path {
        final double[] x = new double[CAP], y = new double[CAP], z = new double[CAP];
        final long[] t = new long[CAP];
        int n;
        long last;
    }

    private static final Map<Integer, Path> PATHS = new HashMap<>();
    private static long frames = 0;

    // Scratch arrays reused every frame, so drawing does not allocate lists.
    private static final int M = CAP * 2 + 8;
    private static final double[] px = new double[M], py = new double[M], pz = new double[M], page = new double[M];
    private static final double[] sx = new double[M], sy = new double[M], sz = new double[M];
    private static final double[] nx = new double[M], ny = new double[M], nz = new double[M];
    private static final long[] pt = new long[M];
    private static int count;

    /** Frames in which at least one ribbon was drawn (used by the game test). */
    public static long frames() {
        return frames;
    }

    public static boolean wanted(VisualsConfig cfg) {
        return cfg.trailOn(TrailType.RIBBON) || cfg.trailOn(TrailType.DOUBLE_SPIRAL)
            || cfg.trailOn(TrailType.TAIL) || cfg.trailOn(TrailType.DASH);
    }

    private static int lifeTicks(VisualsConfig cfg) {
        return Math.max(8, Math.min(CAP - 2, Math.round(34 * cfg.trailLength)));
    }

    /** Called once per tick for a player that is moving: remembers where the player is. */
    public static void record(ClientLevel level, Player p) {
        VisualsConfig cfg = VisualsConfig.get();
        long now = level.getGameTime();
        Path path = PATHS.computeIfAbsent(p.getId(), k -> new Path());
        if (path.last == now) return;
        path.last = now;
        double x = p.getX(), y = p.getY() + 0.55, z = p.getZ();
        if (path.n > 0) {
            double dx = x - path.x[0], dy = y - path.y[0], dz = z - path.z[0];
            if (dx * dx + dy * dy + dz * dz < 0.0009) return;
        }
        int keep = Math.min(path.n, CAP - 1);
        if (keep > 0) {
            System.arraycopy(path.x, 0, path.x, 1, keep);
            System.arraycopy(path.y, 0, path.y, 1, keep);
            System.arraycopy(path.z, 0, path.z, 1, keep);
            System.arraycopy(path.t, 0, path.t, 1, keep);
        }
        path.x[0] = x;
        path.y[0] = y;
        path.z[0] = z;
        path.t[0] = now;
        path.n = Math.min(CAP, keep + 1);
        // Forget points that are too old to be seen.
        int life = lifeTicks(cfg);
        while (path.n > 1 && now - path.t[path.n - 1] > life) path.n--;
    }

    public static void clear() {
        PATHS.clear();
    }

    /** Called once per frame while the level collects its 3D shapes. */
    public static void render(float partialTick) {
        VisualsConfig cfg = VisualsConfig.get();
        if (PATHS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !cfg.enabled || !cfg.trails || !wanted(cfg)) {
            if (level == null) PATHS.clear();
            return;
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        double time = level.getGameTime() + partialTick;
        int life = lifeTicks(cfg);
        boolean any = false;
        Iterator<Map.Entry<Integer, Path>> it = PATHS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Path> en = it.next();
            Path path = en.getValue();
            if (path.n == 0 || time - path.t[0] > life + 4) {
                it.remove();
                continue;
            }
            Entity e = level.getEntity(en.getKey());
            double hx, hy, hz;
            if (e != null) {
                Vec3 pos = e.getPosition(partialTick);
                hx = pos.x;
                hy = pos.y + 0.55;
                hz = pos.z;
            } else {
                hx = path.x[0];
                hy = path.y[0];
                hz = path.z[0];
            }
            build(path, hx, hy, hz, time, life, cp);
            if (count < 2) continue;
            int id = en.getKey();
            if (cfg.trailOn(TrailType.RIBBON)) ribbon(cfg, time, cp);
            if (cfg.trailOn(TrailType.TAIL)) tail(cfg, time);
            if (cfg.trailOn(TrailType.DOUBLE_SPIRAL)) spiral(cfg, time);
            if (cfg.trailOn(TrailType.DASH)) dash(cfg, time, id);
            any = true;
        }
        if (any) frames++;
        if (any && frames % 15 == 0) {
            System.out.println("WVDBG ribbon quads=" + dbgQuads + " maxA=" + dbgAlpha + " n=" + count
                + " head=" + px[0] + "," + py[0] + "," + pz[0] + " cam=" + cp.x + "," + cp.y + "," + cp.z
                + " tail=" + px[count - 1] + "," + py[count - 1] + "," + pz[count - 1]);
            dbgQuads = 0;
            dbgAlpha = 0;
        }
    }

    // ------------------------------------------------------------------ geometry

    /** Fills the scratch arrays: head first, then the stored points, smoothed once, with a camera facing side vector. */
    private static void build(Path path, double hx, double hy, double hz, double time, int life, Vec3 cam) {
        int n = 0;
        px[n] = hx;
        py[n] = hy;
        pz[n] = hz;
        page[n] = 0;
        pt[n] = (long) time;
        n++;
        for (int i = 0; i < path.n && n < CAP; i++) {
            double age = time - path.t[i];
            if (age > life) break;
            px[n] = path.x[i];
            py[n] = path.y[i];
            pz[n] = path.z[i];
            page[n] = age;
            pt[n] = path.t[i];
            n++;
        }
        // One round of corner cutting makes tick-sized steps look like a curve. Done in place from the tail.
        if (n >= 3 && n * 2 < M - 2) {
            int m = n * 2 - 1;
            for (int i = n - 1; i >= 0; i--) {
                int j = i * 2;
                px[j] = px[i];
                py[j] = py[i];
                pz[j] = pz[i];
                page[j] = page[i];
                pt[j] = pt[i];
                if (i < n - 1) {
                    px[j + 1] = (px[i] + px[i + 1]) * 0.5;
                    py[j + 1] = (py[i] + py[i + 1]) * 0.5;
                    pz[j + 1] = (pz[i] + pz[i + 1]) * 0.5;
                    page[j + 1] = (page[i] + page[i + 1]) * 0.5;
                    pt[j + 1] = pt[i];
                }
            }
            // Relax the inner points towards the average of their neighbours.
            for (int i = 1; i < m - 1; i++) {
                px[i] = px[i] * 0.5 + (px[i - 1] + px[i + 1]) * 0.25;
                py[i] = py[i] * 0.5 + (py[i - 1] + py[i + 1]) * 0.25;
                pz[i] = pz[i] * 0.5 + (pz[i - 1] + pz[i + 1]) * 0.25;
            }
            n = m;
        }
        count = n;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            double tx = px[a] - px[b], ty = py[a] - py[b], tz = pz[a] - pz[b];
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1.0e-6) {
                tx = 0;
                ty = 1;
                tz = 0;
            } else {
                tx /= tl;
                ty /= tl;
                tz /= tl;
            }
            double vx = px[i] - cam.x, vy = py[i] - cam.y, vz = pz[i] - cam.z;
            double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (vl < 1.0e-6) vl = 1;
            vx /= vl;
            vy /= vl;
            vz /= vl;
            // side = tangent x view, the direction in which the strip is wide
            double ax = ty * vz - tz * vy, ay = tz * vx - tx * vz, az = tx * vy - ty * vx;
            double al = Math.sqrt(ax * ax + ay * ay + az * az);
            if (al < 1.0e-5) {
                ax = 1;
                ay = 0;
                az = 0;
                al = 1;
            }
            sx[i] = ax / al;
            sy[i] = ay / al;
            sz[i] = az / al;
            // second perpendicular = tangent x side
            double bx = ty * sz[i] - tz * sy[i], by = tz * sx[i] - tx * sz[i], bz = tx * sy[i] - ty * sx[i];
            nx[i] = bx;
            ny[i] = by;
            nz[i] = bz;
        }
    }

    private static float smooth(float a, float b, float x) {
        float k = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return k * k * (3f - 2f * k);
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24) | (rgb & 0xFFFFFF);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    /** One quad of a strip, drawn from both sides so that it never disappears. */
    static int dbgQuads;
    static float dbgAlpha;

    private static void quad(double ax, double ay, double az, double bx, double by, double bz,
                             double cx, double cy, double cz, double dx, double dy, double dz, GizmoStyle style) {
        dbgQuads++;
        Vec3 a = v(ax, ay, az), b = v(bx, by, bz), c = v(cx, cy, cz), d = v(dx, dy, dz);
        Gizmos.rect(a, b, c, d, style);
        Gizmos.rect(d, c, b, a, style);
    }

    private interface Width {
        double at(int i, float u);
    }

    private interface Offset {
        /** Index 0..2: displacement of the strip centre along side, second perpendicular and (unused) tangent. */
        double side(int i, float u);

        double up(int i, float u);
    }

    /**
     * Draws a strip along the stored path in several layers: wide faint ones for the glow and a bright core.
     * layers: width multiplier, alpha multiplier and how much the colour is pushed towards white.
     */
    private static void strip(VisualsConfig cfg, long tick, int natural, float colourSpread, Width width, Offset off,
                              float[][] layers, float alphaMul, float fadePower) {
        for (float[] l : layers) {
            for (int i = 0; i < count - 1; i++) {
                float u0 = (float) (page[i] / lifeTicks(cfg)), u1 = (float) (page[i + 1] / lifeTicks(cfg));
                u0 = Math.min(1f, u0);
                u1 = Math.min(1f, u1);
                float um = (u0 + u1) * 0.5f;
                float fade = (float) Math.pow(Math.max(0f, 1f - um), fadePower * cfg.trailFade) * smooth(0f, 0.04f, um + 0.02f);
                float alpha = l[1] * alphaMul * fade;
                if (alpha < 0.012f) continue;
                int rgb = Palette.pick(cfg.trailColorSource, cfg.trailColor, natural, tick, um * colourSpread);
                rgb = Palette.lerp(rgb, 0xFFFFFF, l[2]);
                GizmoStyle style = GizmoStyle.fill(argb(alpha, rgb));
                dbgAlpha = Math.max(dbgAlpha, alpha);
                double w0 = width.at(i, u0) * l[0], w1 = width.at(i + 1, u1) * l[0];
                double o0s = off == null ? 0 : off.side(i, u0), o0u = off == null ? 0 : off.up(i, u0);
                double o1s = off == null ? 0 : off.side(i + 1, u1), o1u = off == null ? 0 : off.up(i + 1, u1);
                double c0x = px[i] + sx[i] * o0s + nx[i] * o0u, c0y = py[i] + sy[i] * o0s + ny[i] * o0u, c0z = pz[i] + sz[i] * o0s + nz[i] * o0u;
                double c1x = px[i + 1] + sx[i + 1] * o1s + nx[i + 1] * o1u, c1y = py[i + 1] + sy[i + 1] * o1s + ny[i + 1] * o1u,
                    c1z = pz[i + 1] + sz[i + 1] * o1s + nz[i + 1] * o1u;
                quad(c0x - sx[i] * w0, c0y - sy[i] * w0, c0z - sz[i] * w0,
                    c0x + sx[i] * w0, c0y + sy[i] * w0, c0z + sz[i] * w0,
                    c1x + sx[i + 1] * w1, c1y + sy[i + 1] * w1, c1z + sz[i + 1] * w1,
                    c1x - sx[i + 1] * w1, c1y - sy[i + 1] * w1, c1z - sz[i + 1] * w1, style);
            }
        }
    }

    private static final float[][] GLOW3 = {{2.8f, 0.10f, 0f}, {1.7f, 0.22f, 0.1f}, {0.75f, 0.92f, 0.65f}};
    private static final float[][] GLOW2 = {{2.2f, 0.16f, 0f}, {0.9f, 0.9f, 0.45f}};

    // ------------------------------------------------------------------ modes

    /** Long glowing ribbon that waves a little, like energy being dragged behind the player. */
    private static void ribbon(VisualsConfig cfg, double time, Vec3 cam) {
        float size = cfg.trailSize;
        long tick = (long) time;
        Width w = (i, u) -> 0.12 * size * Math.pow(Math.max(0.0, 1.0 - u), 0.85) * (0.35 + 0.65 * smooth(0f, 0.08f, u + 0.01f));
        Offset o = new Offset() {
            @Override
            public double side(int i, float u) {
                return Math.sin(page[i] * 0.42 - time * 0.33) * 0.11 * size * smooth(0.02f, 0.5f, u);
            }

            @Override
            public double up(int i, float u) {
                return Math.cos(page[i] * 0.31 - time * 0.27) * 0.07 * size * smooth(0.05f, 0.6f, u);
            }
        };
        strip(cfg, tick, PINK, 0.35f, w, o, GLOW3, 1f, 1.15f);
    }

    /** Wide at the head, drawn out into a thin point, with two thin streaks beside it. */
    private static void tail(VisualsConfig cfg, double time) {
        float size = cfg.trailSize;
        long tick = (long) time;
        Width w = (i, u) -> 0.17 * size * Math.pow(Math.max(0.0, 1.0 - u), 2.1);
        strip(cfg, tick, AMBER, 0.5f, w, null, GLOW3, 1f, 1.0f);
        for (int s = -1; s <= 1; s += 2) {
            final int side = s;
            Width thin = (i, u) -> 0.022 * size * Math.pow(Math.max(0.0, 1.0 - u), 1.4);
            Offset off = new Offset() {
                @Override
                public double side(int i, float u) {
                    return side * (0.16 * size * (1.0 - u) + 0.03 * Math.sin(page[i] * 0.5 + time * 0.2));
                }

                @Override
                public double up(int i, float u) {
                    return 0;
                }
            };
            strip(cfg, tick, AMBER, 0.5f, thin, off, GLOW2, 0.7f, 1.4f);
        }
    }

    /** Two thin strands that wind around the path of the player. */
    private static void spiral(VisualsConfig cfg, double time) {
        float size = cfg.trailSize;
        long tick = (long) time;
        for (int strand = 0; strand < 2; strand++) {
            final double phase = strand * Math.PI;
            Width w = (i, u) -> 0.045 * size * Math.pow(Math.max(0.0, 1.0 - u), 0.7);
            Offset off = new Offset() {
                double theta(int i) {
                    return page[i] * 0.62 + time * 0.25 + phase;
                }

                double radius(float u) {
                    return 0.26 * size * (0.35 + 0.65 * smooth(0f, 0.18f, u)) * (1.0 - 0.4 * u);
                }

                @Override
                public double side(int i, float u) {
                    return Math.cos(theta(i)) * radius(u);
                }

                @Override
                public double up(int i, float u) {
                    return Math.sin(theta(i)) * radius(u);
                }
            };
            strip(cfg, tick, strand == 0 ? VIOLET : CYAN, 0.4f, w, off, GLOW2, 1f, 1.1f);
        }
    }

    // Runes of the Dash trail: little polylines in a unit square, each pair is one line segment.
    private static final float[][] RUNES = {
        {0f, 0f, 0f, 1f, 0f, 1f, 0.8f, 1f, 0f, 0.5f, 0.7f, 0.5f},
        {0f, 0f, 0.5f, 1f, 0.5f, 1f, 1f, 0f, 0.2f, 0.45f, 0.8f, 0.45f},
        {0f, 0.5f, 0.5f, 1f, 0.5f, 1f, 1f, 0.5f, 1f, 0.5f, 0.5f, 0f, 0.5f, 0f, 0f, 0.5f},
        {0f, 1f, 1f, 1f, 0.5f, 1f, 0.5f, 0f, 0f, 0.2f, 1f, 0.2f},
        {0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f},
        {0f, 0f, 0f, 1f, 0f, 0.5f, 0.9f, 0f, 0f, 0.5f, 0.9f, 1f},
    };

    /** Thin blue-violet ribbon with small runes floating beside it. */
    private static void dash(VisualsConfig cfg, double time, int id) {
        float size = cfg.trailSize;
        long tick = (long) time;
        Width w = (i, u) -> 0.06 * size * Math.pow(Math.max(0.0, 1.0 - u), 0.9);
        strip(cfg, tick, DASH_BLUE, 0.3f, w, null, GLOW2, 0.95f, 1.0f);
        int life = lifeTicks(cfg);
        for (int i = 1; i < count - 1; i += 3) {
            float u = (float) Math.min(1.0, page[i] / life);
            float alpha = (float) Math.pow(Math.max(0f, 1f - u), 1.2 * cfg.trailFade);
            if (alpha < 0.05f) continue;
            int h = (int) (pt[i] * 0x9E3779B1L + i * 0x85EBCA6BL + id * 31L);
            h ^= h >>> 15;
            h *= 0x2C1B3C6D;
            h ^= h >>> 12;
            float[] rune = RUNES[(h & 0x7FFFFFFF) % RUNES.length];
            double side = ((h >> 8) & 1) == 0 ? 1 : -1;
            double dist = (0.12 + ((h >> 9) & 7) * 0.025) * size;
            double lift = (((h >> 12) & 7) - 3.5) * 0.045 * size;
            double s = 0.11 * size;
            int rgb = Palette.pick(cfg.trailColorSource, cfg.trailColor, DASH_BLUE, tick, u * 0.3f);
            rgb = Palette.lerp(rgb, 0xFFFFFF, 0.45f);
            int col = argb(alpha * 0.95f, rgb);
            int halo = argb(alpha * 0.25f, rgb);
            double cx = px[i] + sx[i] * side * dist + nx[i] * lift;
            double cy = py[i] + sy[i] * side * dist + ny[i] * lift;
            double cz = pz[i] + sz[i] * side * dist + nz[i] * lift;
            // glyph drawn in the plane of the strip: u along the path (normal vector), v along the side vector
            for (int k = 0; k + 3 < rune.length; k += 4) {
                double ux0 = (rune[k] - 0.5) * s, vy0 = (rune[k + 1] - 0.5) * s;
                double ux1 = (rune[k + 2] - 0.5) * s, vy1 = (rune[k + 3] - 0.5) * s;
                Vec3 a = v(cx + nx[i] * ux0 + sx[i] * vy0, cy + ny[i] * ux0 + sy[i] * vy0, cz + nz[i] * ux0 + sz[i] * vy0);
                Vec3 b = v(cx + nx[i] * ux1 + sx[i] * vy1, cy + ny[i] * ux1 + sy[i] * vy1, cz + nz[i] * ux1 + sz[i] * vy1);
                Gizmos.line(a, b, halo, 4.5f);
                Gizmos.line(a, b, col, 1.6f);
            }
        }
    }
}
