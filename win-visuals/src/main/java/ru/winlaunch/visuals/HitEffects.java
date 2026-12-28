package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig.HitStyle;

/**
 * Effects played where the local player hits something. Every style can be switched on and off on its own;
 * all enabled styles play together. Colour, size, amount and duration come from the Hits tab of the menu.
 * Purely cosmetic and client-side.
 */
public final class HitEffects {
    private HitEffects() {}

    private static final int WHITE = 0xFFFFFF;
    private static final int GOLD = 0xFFD36B;
    private static final int ORANGE = 0xFF8A1E;
    private static final int YELLOW = 0xFFE15A;
    private static final int EMBER = 0xFF4A12;
    private static final int ELECTRIC = 0xBFD9FF;
    private static final int SPARK = 0xFFF27A;
    private static final int VIOLET = 0xA05CFF;
    private static final int PINK = 0xFF6CC8;
    private static final int CYAN = 0x6FE8FF;
    private static final int RED = 0xFF2A1A;
    private static final int MAGENTA = 0xD62BFF;

    /** Per-hit working state. */
    private static final class Ctx {
        final ClientLevel level;
        final VisualsConfig cfg = VisualsConfig.get();
        final RandomSource r;
        final long t;
        final double cx, cy, cz, h, w;
        /** Horizontal unit vector pointing to the right of the player's view (for flat shapes facing the player). */
        final double rx, rz;
        final float amount;

        Ctx(ClientLevel level, double x, double y, double z, double height, double width) {
            this.level = level;
            this.r = level.random;
            this.t = level.getGameTime();
            this.cx = x;
            this.cy = y + height * 0.55;
            this.cz = z;
            this.h = height;
            this.w = Math.max(0.4, width);
            Minecraft mc = Minecraft.getInstance();
            double yaw = mc.player == null ? 0.0 : Math.toRadians(mc.player.getYRot());
            this.rx = Math.cos(yaw);
            this.rz = Math.sin(yaw);
            this.amount = Math.max(0f, cfg.hitParticles / 18f);
        }

        int n(float base) {
            return Fx.count(base * amount);
        }

        int col(int natural, float offset) {
            return Palette.pick(cfg.hitColorSource, cfg.hitColor, natural, t, offset);
        }

        void p(Shape shape, double x, double y, double z, double vx, double vy, double vz, int rgb, float size, int life,
               float alpha, float gravity, float friction) {
            GlowParticle.spawn(level, shape, x, y, z, vx, vy, vz, rgb, size * cfg.hitSize,
                Math.max(2, Math.round(life * cfg.hitDuration)), alpha, gravity, friction, 1.8f);
        }

        void p(Shape shape, double x, double y, double z, double vx, double vy, double vz, int rgb, float size, int life) {
            p(shape, x, y, z, vx, vy, vz, rgb, size, life, 1f, 0f, 0.88f);
        }
    }

    /** Plays every enabled hit style. {@code crit} is true for a critical hit (needed by the CRIT style). */
    public static void hit(ClientLevel level, Entity target, boolean crit) {
        VisualsConfig cfg = VisualsConfig.get();
        ru.winlaunch.visuals.christmas.XmasFx.hit(level, target);
        if (!cfg.hitEffects || cfg.hitParticles <= 0) return;
        Ctx c = null;
        for (HitStyle style : HitStyle.values()) {
            if (!cfg.hitOn(style)) continue;
            if (style == HitStyle.CRIT && !crit) continue;
            if (c == null) {
                c = new Ctx(level, target.getX(), target.getY(), target.getZ(), target.getBbHeight(), target.getBbWidth());
            }
            play(style, c);
        }
    }

    /** Plays every enabled style at a point, including CRIT (used by the menu preview). */
    public static void preview(ClientLevel level, double x, double y, double z) {
        VisualsConfig cfg = VisualsConfig.get();
        Ctx c = new Ctx(level, x, y, z, 1.8, 0.6);
        for (HitStyle style : HitStyle.values()) {
            if (cfg.hitOn(style)) play(style, c);
        }
    }

    private static void play(HitStyle style, Ctx c) {
        switch (style) {
            case FLASH -> flash(c);
            case RINGS -> rings(c);
            case STARS -> stars(c);
            case SHAPES -> shapes(c);
            case ELECTRIC -> electric(c);
            case FIRE -> fire(c);
            case MAGIC -> magic(c);
            case CRIT -> crit(c);
            case RAINBOW -> rainbow(c);
            case CUBES -> cubes(c);
            case AURA -> aura(c);
            case BLOOD -> blood(c);
        }
    }

    // ---------------------------------------------------------------- styles

    /** Overlapping coloured flashes. */
    private static void flash(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(WHITE, 0f), 0.7f, 5, 0.95f, 0f, 0.88f);
        for (int i = 0; i < 3; i++) {
            double a = c.r.nextDouble() * Math.PI * 2.0;
            c.p(Shape.GLOW, c.cx + Math.cos(a) * 0.12, c.cy + (c.r.nextDouble() - 0.5) * 0.2, c.cz + Math.sin(a) * 0.12,
                Math.cos(a) * 0.03, 0.01, Math.sin(a) * 0.03,
                c.col(Palette.hue(c.r.nextFloat()), i * 0.12f), 0.5f - i * 0.08f, 7 + i * 2, 0.85f, 0f, 0.9f);
        }
    }

    /** Flat rings and a wave of particles running outwards. */
    private static void rings(Ctx c) {
        float size = c.cfg.hitSize;
        int life1 = Math.round(10 * c.cfg.hitDuration);
        int life2 = Math.round(14 * c.cfg.hitDuration);
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy, c.cz, 0, 0, 0, c.col(CYAN, 0f), 0.9f * (0.6f + 0.4f * size), life1, 1f);
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy + 0.02, c.cz, 0, 0, 0, c.col(WHITE, 0.1f), 1.5f * (0.6f + 0.4f * size), life2, 0.8f);
        int n = c.n(22);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2.0 * i / Math.max(1, n);
            c.p(Shape.GLOW, c.cx, c.cy, c.cz, Math.cos(a) * 0.2, 0.0, Math.sin(a) * 0.2,
                c.col(i % 2 == 0 ? CYAN : WHITE, (float) i / n), 0.09f, 11, 0.9f, 0f, 0.86f);
        }
    }

    /** The classic burst of stars and sparkles. */
    private static void stars(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(GOLD, 0f), 0.5f, 5, 0.6f, 0f, 0.88f);
        int n = c.n(18);
        for (int i = 0; i < n; i++) {
            c.p(Fx.decor(i), c.cx, c.cy, c.cz,
                (c.r.nextDouble() - 0.5) * 0.36, (c.r.nextDouble() - 0.35) * 0.28, (c.r.nextDouble() - 0.5) * 0.36,
                c.col(Palette.hue((float) i / Math.max(1, n)), (float) i / Math.max(1, n)),
                0.07f + c.r.nextFloat() * 0.08f, 14 + c.r.nextInt(14));
        }
    }

    /** Expanding triangle / square / pentagon / hexagon outlines facing the player. */
    private static void shapes(Ctx c) {
        for (int k = 0; k < 2; k++) {
            int sides = 3 + c.r.nextInt(4);
            double rot = c.r.nextDouble() * Math.PI;
            double radius = 0.35 + k * 0.3;
            int perEdge = Math.max(1, c.n(3));
            int rgbBase = k == 0 ? CYAN : PINK;
            for (int i = 0; i < sides; i++) {
                double a0 = rot + Math.PI * 2.0 * i / sides;
                double a1 = rot + Math.PI * 2.0 * (i + 1) / sides;
                for (int j = 0; j < perEdge; j++) {
                    double f = (double) j / perEdge;
                    double a = a0 + (a1 - a0) * f;
                    // Interpolate along the straight edge instead of the circle.
                    double ex = Math.cos(a0) * (1 - f) + Math.cos(a1) * f;
                    double ey = Math.sin(a0) * (1 - f) + Math.sin(a1) * f;
                    double px = ex * radius, py = ey * radius;
                    double wx = c.cx + c.rx * px, wz = c.cz + c.rz * px, wy = c.cy + py;
                    double vx = c.rx * ex * 0.05, vz = c.rz * ex * 0.05, vy = ey * 0.05;
                    c.p(j == 0 ? Shape.CRYSTAL : Shape.GLOW, wx, wy, wz, vx, vy, vz,
                        c.col(rgbBase, (float) (i + f) / sides), j == 0 ? 0.1f : 0.07f, 13, 1f, 0f, 0.95f);
                }
            }
        }
    }

    /** Jagged lightning bolts leaving the hit point. */
    private static void electric(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(ELECTRIC, 0f), 0.55f, 4, 0.9f, 0f, 0.88f);
        int bolts = Math.max(2, c.n(5));
        for (int b = 0; b < bolts; b++) {
            double[] d = Fx.sphere(c.r);
            double x = c.cx, y = c.cy, z = c.cz;
            for (int s = 0; s < 5; s++) {
                d[0] += (c.r.nextDouble() - 0.5) * 0.9;
                d[1] += (c.r.nextDouble() - 0.5) * 0.9;
                d[2] += (c.r.nextDouble() - 0.5) * 0.9;
                double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                if (len < 1.0e-4) len = 1.0;
                double step = 0.2;
                for (int q = 0; q < 2; q++) {
                    double nx = x + d[0] / len * step * (q + 1) / 2.0;
                    double ny = y + d[1] / len * step * (q + 1) / 2.0;
                    double nz = z + d[2] / len * step * (q + 1) / 2.0;
                    c.p(Shape.GLOW, nx, ny, nz, 0, 0, 0, c.col(q == 0 ? ELECTRIC : WHITE, 0.1f * s), 0.075f, 5, 1f, 0f, 0.9f);
                }
                x += d[0] / len * step;
                y += d[1] / len * step;
                z += d[2] / len * step;
            }
            c.p(Shape.BOLT, x, y, z, 0, 0, 0, c.col(SPARK, 0.5f), 0.14f, 7);
        }
    }

    /** Flames and embers rising from the hit point. */
    private static void fire(Ctx c) {
        int n = c.n(12);
        for (int i = 0; i < n; i++) {
            c.p(Shape.FLAME, c.cx + (c.r.nextDouble() - 0.5) * 0.4, c.cy + (c.r.nextDouble() - 0.5) * 0.3, c.cz + (c.r.nextDouble() - 0.5) * 0.4,
                (c.r.nextDouble() - 0.5) * 0.05, 0.05 + c.r.nextDouble() * 0.08, (c.r.nextDouble() - 0.5) * 0.05,
                c.col(Palette.lerp(EMBER, YELLOW, c.r.nextFloat()), (float) i / Math.max(1, n)),
                0.15f + c.r.nextFloat() * 0.1f, 14 + c.r.nextInt(8), 0.95f, -0.01f, 0.93f);
        }
        int embers = c.n(6);
        for (int i = 0; i < embers; i++) {
            double[] d = Fx.sphere(c.r);
            c.p(Shape.GLOW, c.cx, c.cy, c.cz, d[0] * 0.16, Math.abs(d[1]) * 0.14 + 0.03, d[2] * 0.16,
                c.col(ORANGE, 0.2f), 0.07f, 16, 0.9f, 0.02f, 0.9f);
        }
        for (int i = 0; i < c.n(3); i++) {
            c.p(Shape.SMOKE, c.cx + (c.r.nextDouble() - 0.5) * 0.3, c.cy + 0.2, c.cz + (c.r.nextDouble() - 0.5) * 0.3,
                0, 0.03, 0, c.col(0x6A6A72, 0f), 0.2f, 22, 0.8f, -0.003f, 0.96f);
        }
    }

    /** A spiral of violet and pink sparkles. */
    private static void magic(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(VIOLET, 0f), 0.55f, 6, 0.8f, 0f, 0.88f);
        int n = Math.max(6, c.n(18));
        int[] cols = {VIOLET, PINK, CYAN};
        for (int i = 0; i < n; i++) {
            double a = i * 0.7;
            double rad = 0.15 + 0.03 * i;
            c.p(i % 3 == 0 ? Shape.CROSS : Shape.SPARKLE,
                c.cx + Math.cos(a) * rad, c.cy - 0.25 + i * 0.035, c.cz + Math.sin(a) * rad,
                -Math.sin(a) * 0.05, 0.03, Math.cos(a) * 0.05,
                c.col(cols[i % 3], (float) i / n), 0.09f, 16 + i % 6, 1f, -0.002f, 0.92f);
        }
    }

    /** Sharp cross flash, a gold ring and fast stars; only for critical hits. */
    private static void crit(Ctx c) {
        c.p(Shape.CROSS, c.cx, c.cy, c.cz, 0, 0, 0, c.col(WHITE, 0f), 0.55f, 7);
        c.p(Shape.CROSS, c.cx, c.cy, c.cz, 0, 0, 0, c.col(YELLOW, 0.1f), 0.4f, 9);
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy, c.cz, 0, 0, 0, c.col(YELLOW, 0f),
            1.2f * (0.6f + 0.4f * c.cfg.hitSize), Math.round(9 * c.cfg.hitDuration), 1f);
        int n = c.n(14);
        for (int i = 0; i < n; i++) {
            double[] d = Fx.sphere(c.r);
            double v = 0.18 + c.r.nextDouble() * 0.18;
            c.p(Shape.STAR, c.cx, c.cy, c.cz, d[0] * v, d[1] * v, d[2] * v, c.col(i % 2 == 0 ? YELLOW : WHITE, (float) i / n),
                0.09f + c.r.nextFloat() * 0.05f, 12 + c.r.nextInt(6));
        }
    }

    /** Rainbow-coloured burst with hues spread around the circle. */
    private static void rainbow(Ctx c) {
        int n = Math.max(6, c.n(22));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2.0 * i / n;
            double up = (c.r.nextDouble() - 0.4) * 0.18;
            float hue = (float) i / n + (c.t % 40) / 40f;
            c.p(i % 3 == 0 ? Shape.STAR : Shape.GLOW, c.cx, c.cy, c.cz, Math.cos(a) * 0.22, up, Math.sin(a) * 0.22,
                c.col(Palette.hue(hue), (float) i / n), i % 3 == 0 ? 0.11f : 0.09f, 12 + c.r.nextInt(5));
        }
        for (int k = 0; k < 3; k++) {
            GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy + k * 0.02, c.cz, 0, 0, 0, c.col(Palette.hue(k / 3f + (c.t % 40) / 40f), k * 0.3f),
                (0.8f + k * 0.25f) * (0.6f + 0.4f * c.cfg.hitSize), Math.round((10 + k * 2) * c.cfg.hitDuration), 0.9f);
        }
    }

    /** A burst of red cubes that tumble outwards and fall, with a white flash in the middle. */
    private static void cubes(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(WHITE, 0f), 0.65f, 4, 0.9f, 0f, 0.88f);
        int n = Math.max(8, c.n(20));
        for (int i = 0; i < n; i++) {
            double[] d = Fx.sphere(c.r);
            double v = 0.10 + c.r.nextDouble() * 0.16;
            float size = 0.06f + c.r.nextFloat() * 0.07f;
            int rgb = c.col(Palette.lerp(RED, 0xFF6A3A, c.r.nextFloat() * 0.5f), (float) i / n);
            c.p(Shape.CUBE, c.cx, c.cy, c.cz, d[0] * v, d[1] * v * 0.8 + 0.05, d[2] * v, rgb, size, 16 + c.r.nextInt(10), 1f, 0.045f, 0.92f);
        }
    }

    /** A soft magenta cloud that swirls round the target, with fine sparkles inside it. */
    private static void aura(Ctx c) {
        int puffs = Math.max(6, c.n(9));
        for (int i = 0; i < puffs; i++) {
            double a = Math.PI * 2.0 * i / puffs + c.r.nextDouble() * 0.4;
            double rad = c.w * (0.45 + c.r.nextDouble() * 0.25);
            double y = c.cy - c.h * 0.35 + c.r.nextDouble() * c.h * 0.8;
            c.p(Shape.GLOW, c.cx + Math.cos(a) * rad, y, c.cz + Math.sin(a) * rad,
                -Math.sin(a) * 0.05, 0.012, Math.cos(a) * 0.05,
                c.col(Palette.lerp(MAGENTA, 0xFF7AE8, c.r.nextFloat() * 0.6f), (float) i / puffs), 0.46f + c.r.nextFloat() * 0.22f, 15 + c.r.nextInt(7), 0.42f, 0f, 0.93f);
        }
        int sp = Math.max(4, c.n(10));
        for (int i = 0; i < sp; i++) {
            double a = c.r.nextDouble() * Math.PI * 2.0;
            double rad = c.w * (0.4 + c.r.nextDouble() * 0.5);
            c.p(Shape.SPARKLE, c.cx + Math.cos(a) * rad, c.cy - c.h * 0.3 + c.r.nextDouble() * c.h * 0.7, c.cz + Math.sin(a) * rad,
                -Math.sin(a) * 0.035, 0.02, Math.cos(a) * 0.035, c.col(0xFFD6FA, 0.2f), 0.07f + c.r.nextFloat() * 0.05f, 14 + c.r.nextInt(8));
        }
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy - c.h * 0.45, c.cz, 0, 0, 0, c.col(MAGENTA, 0.3f),
            1.1f * (0.6f + 0.4f * c.cfg.hitSize), Math.round(12 * c.cfg.hitDuration), 0.8f);
    }

    /** Red droplets and cubes flying out of the hit with two thin rings round it. */
    private static void blood(Ctx c) {
        c.p(Shape.GLOW, c.cx, c.cy, c.cz, 0, 0, 0, c.col(RED, 0f), 0.7f, 5, 0.85f, 0f, 0.88f);
        int n = Math.max(10, c.n(26));
        for (int i = 0; i < n; i++) {
            double[] d = Fx.sphere(c.r);
            double v = 0.08 + c.r.nextDouble() * 0.2;
            boolean cube = i % 3 == 0;
            c.p(cube ? Shape.CUBE : Shape.GLOW, c.cx, c.cy, c.cz, d[0] * v, d[1] * v * 0.7 + 0.03, d[2] * v,
                c.col(Palette.lerp(0xB01010, 0xFF3A2A, c.r.nextFloat()), (float) i / n), cube ? 0.045f + c.r.nextFloat() * 0.04f : 0.07f + c.r.nextFloat() * 0.06f,
                14 + c.r.nextInt(10), 0.95f, 0.04f, 0.9f);
        }
        float k = 0.6f + 0.4f * c.cfg.hitSize;
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy - c.h * 0.2, c.cz, 0, 0, 0, c.col(0xFF5A3A, 0f), 1.0f * k, Math.round(10 * c.cfg.hitDuration), 0.9f);
        GlowParticle.spawn(c.level, Shape.RING, c.cx, c.cy - c.h * 0.2 + 0.03, c.cz, 0, 0, 0, c.col(0xFFB09A, 0.2f), 1.7f * k, Math.round(14 * c.cfg.hitDuration), 0.6f);
    }
}
