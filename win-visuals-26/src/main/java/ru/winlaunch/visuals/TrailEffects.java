package ru.winlaunch.visuals;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig.TrailType;

/**
 * Trails behind a moving player. Each of the ten trail types can be switched on and off on its own and the
 * enabled ones are drawn together. Length, density, fade speed, size and colour come from the Trails tab.
 */
public final class TrailEffects {
    private TrailEffects() {}

    private static final int ORANGE = 0xFF8A1E;
    private static final int YELLOW = 0xFFD54A;
    private static final int EMBER = 0xFF4A12;
    private static final int ELECTRIC = 0xBFD9FF;
    private static final int VIOLET = 0xA05CFF;
    private static final int PINK = 0xFF6CC8;
    private static final int CYAN = 0x6FE8FF;
    private static final int HEART = 0xFF4D7D;
    private static final int GOLD = 0xFFD36B;
    private static final int GREY = 0x9A9AA2;

    /** True when at least one trail type is on (lets the caller skip all the work otherwise). */
    public static boolean anyOn(VisualsConfig cfg) {
        if (!cfg.trails || cfg.trailDensity <= 0) return false;
        for (TrailType t : TrailType.values()) {
            if (cfg.trailOn(t)) return true;
        }
        return false;
    }

    private static final class Ctx {
        final ClientLevel level;
        final VisualsConfig cfg = VisualsConfig.get();
        final RandomSource r;
        final Player p;
        final long t;
        final double dx, dz;
        /** Particle budget of this tick. */
        final int d;

        Ctx(ClientLevel level, Player p, double dx, double dz) {
            this.level = level;
            this.p = p;
            this.dx = dx;
            this.dz = dz;
            this.r = level.getRandom();
            this.t = level.getGameTime();
            this.d = Fx.count(cfg.trailDensity);
        }

        int col(int natural, float off) {
            return Palette.pick(cfg.trailColorSource, cfg.trailColor, natural, t, off);
        }

        void p(Shape shape, double x, double y, double z, double vx, double vy, double vz, int rgb, float size, int life,
               float alpha, float gravity, float friction) {
            GlowParticle.spawn(level, shape, x, y, z, vx, vy, vz, rgb, size * cfg.trailSize,
                Math.max(2, Math.round(life * cfg.trailLength)), alpha, gravity, friction, 1.8f * cfg.trailFade);
        }

        void p(Shape shape, double x, double y, double z, double vx, double vy, double vz, int rgb, float size, int life) {
            p(shape, x, y, z, vx, vy, vz, rgb, size, life, 1f, 0f, 0.88f);
        }
    }

    /** Called once per client tick for every player that should leave a trail. */
    public static void tick(ClientLevel level, Player p, double dx, double dz) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!anyOn(cfg)) return;
        Ctx c = new Ctx(level, p, dx, dz);
        if (c.d <= 0) return;
        for (TrailType type : TrailType.values()) {
            if (!cfg.trailOn(type)) continue;
            switch (type) {
                case PARTICLE -> particle(c);
                case RAINBOW -> rainbow(c);
                case GRADIENT -> gradient(c);
                case FIRE -> fire(c);
                case ELECTRIC -> electric(c);
                case MAGIC -> magic(c);
                case STAR -> stars(c);
                case HEART -> hearts(c);
                case SMOKE -> smoke(c);
                case CRYSTAL -> crystal(c);
                case RIBBON, DOUBLE_SPIRAL, TAIL, DASH -> RibbonTrails.record(level, p);
            }
        }
    }

    /** Ribbon along the path covered in this tick, so it has no gaps. */
    private static void ribbon(Ctx c, int steps, float size, int life, java.util.function.IntFunction<Integer> colour) {
        for (int i = 0; i < steps; i++) {
            double k = (double) i / steps;
            c.p(Shape.GLOW, c.p.getX() - c.dx * k, c.p.getY() + 0.35, c.p.getZ() - c.dz * k, 0, 0, 0,
                colour.apply(i), size, life, 0.55f, 0f, 0.88f);
        }
    }

    private static void scatter(Ctx c, Shape shape, int count, float size, int life, int rgbNatural, double up, double gravity) {
        for (int i = 0; i < count; i++) {
            c.p(shape,
                c.p.getX() + (c.r.nextDouble() - 0.5) * 0.7, c.p.getY() + 0.1 + c.r.nextDouble() * 1.0, c.p.getZ() + (c.r.nextDouble() - 0.5) * 0.7,
                (c.r.nextDouble() - 0.5) * 0.02, up * (0.5 + c.r.nextDouble()), (c.r.nextDouble() - 0.5) * 0.02,
                c.col(rgbNatural, i * 0.07f), size * (0.8f + c.r.nextFloat() * 0.5f), life + c.r.nextInt(8), 1f, (float) gravity, 0.9f);
        }
    }

    /** The default look: ribbon in the colour of the global palette with a few decorative particles. */
    private static void particle(Ctx c) {
        int steps = 2 + c.d * 2;
        ribbon(c, steps, 0.11f, 9, i -> c.col(Palette.rgb(c.t, (float) i / steps * 0.05f), (float) i / steps * 0.05f));
        for (int i = 0; i < c.d; i++) {
            if (c.r.nextInt(4) != 0) continue;
            c.p(Fx.decor(i),
                c.p.getX() + (c.r.nextDouble() - 0.5) * 0.7, c.p.getY() + 0.1 + c.r.nextDouble() * 1.0, c.p.getZ() + (c.r.nextDouble() - 0.5) * 0.7,
                (c.r.nextDouble() - 0.5) * 0.02, 0.005 + c.r.nextDouble() * 0.015, (c.r.nextDouble() - 0.5) * 0.02,
                c.col(Palette.rgb(c.t, i * 0.07f), i * 0.07f), 0.07f + c.r.nextFloat() * 0.06f, 16 + c.r.nextInt(14), 1f, 0f, 0.88f);
        }
    }

    private static void rainbow(Ctx c) {
        int steps = 2 + c.d * 2;
        ribbon(c, steps, 0.12f, 11, i -> {
            // Rainbow always cycles through the hues, only a fixed custom colour overrides it.
            int hue = Palette.hue(c.t * 0.015f + (float) i / steps * 0.12f);
            return c.cfg.trailColorSource == VisualsConfig.ColorSource.CUSTOM ? c.col(hue, 0f) : hue;
        });
        if (c.r.nextInt(3) == 0) {
            scatter(c, Shape.SPARKLE, 1, 0.08f, 14, Palette.hue(c.t * 0.02f), 0.01, 0);
        }
    }

    private static void gradient(Ctx c) {
        int steps = 2 + c.d * 2;
        int a = c.cfg.trailColorSource == VisualsConfig.ColorSource.CUSTOM ? VisualsConfig.hex(c.cfg.trailColor, 0xFFFFFF) : c.cfg.solidRgb();
        int b = VisualsConfig.hex(c.cfg.color2, 0x6FB8FF);
        ribbon(c, steps, 0.12f, 12, i -> {
            float k = 0.5f + 0.5f * (float) Math.sin(c.t * 0.12 + (double) i / steps * 0.8);
            return Palette.lerp(a, b, k);
        });
    }

    private static void fire(Ctx c) {
        int n = Math.max(1, c.d);
        for (int i = 0; i < n; i++) {
            double k = c.r.nextDouble();
            c.p(Shape.FLAME, c.p.getX() - c.dx * k + (c.r.nextDouble() - 0.5) * 0.35, c.p.getY() + 0.05 + c.r.nextDouble() * 0.35,
                c.p.getZ() - c.dz * k + (c.r.nextDouble() - 0.5) * 0.35,
                (c.r.nextDouble() - 0.5) * 0.01, 0.03 + c.r.nextDouble() * 0.04, (c.r.nextDouble() - 0.5) * 0.01,
                c.col(Palette.lerp(EMBER, YELLOW, c.r.nextFloat()), i * 0.05f), 0.16f + c.r.nextFloat() * 0.08f, 12 + c.r.nextInt(6),
                0.95f, -0.012f, 0.94f);
        }
        if (c.r.nextInt(3) == 0) {
            c.p(Shape.GLOW, c.p.getX() + (c.r.nextDouble() - 0.5) * 0.5, c.p.getY() + 0.2, c.p.getZ() + (c.r.nextDouble() - 0.5) * 0.5,
                0, 0.05, 0, c.col(ORANGE, 0f), 0.06f, 18, 0.9f, 0.01f, 0.92f);
        }
    }

    private static void electric(Ctx c) {
        int n = Math.max(1, c.d / 2);
        for (int i = 0; i < n; i++) {
            double x = c.p.getX() + (c.r.nextDouble() - 0.5) * 0.9;
            double y = c.p.getY() + 0.1 + c.r.nextDouble() * 1.4;
            double z = c.p.getZ() + (c.r.nextDouble() - 0.5) * 0.9;
            c.p(Shape.BOLT, x, y, z, 0, 0, 0, c.col(i % 2 == 0 ? ELECTRIC : 0xFFF27A, i * 0.1f), 0.13f, 5);
            c.p(Shape.GLOW, x + (c.r.nextDouble() - 0.5) * 0.2, y + (c.r.nextDouble() - 0.5) * 0.2, z + (c.r.nextDouble() - 0.5) * 0.2,
                0, 0, 0, c.col(0xFFFFFF, 0f), 0.06f, 3, 1f, 0f, 0.9f);
        }
        c.p(Shape.GLOW, c.p.getX() - c.dx * 0.5, c.p.getY() + 0.3, c.p.getZ() - c.dz * 0.5, 0, 0, 0, c.col(ELECTRIC, 0.2f), 0.1f, 4, 0.7f, 0f, 0.9f);
    }

    private static void magic(Ctx c) {
        int[] cols = {VIOLET, PINK, CYAN};
        int n = Math.max(1, c.d / 2);
        for (int i = 0; i < n; i++) {
            double a = c.t * 0.55 + i * (Math.PI * 2.0 / n);
            double rad = 0.5;
            c.p(i % 2 == 0 ? Shape.SPARKLE : Shape.CROSS,
                c.p.getX() + Math.cos(a) * rad, c.p.getY() + 0.2 + (c.t % 18) / 18.0 * 1.4, c.p.getZ() + Math.sin(a) * rad,
                -Math.sin(a) * 0.01, 0.012, Math.cos(a) * 0.01, c.col(cols[(int) ((c.t + i) % 3)], i * 0.1f), 0.1f, 16, 1f, -0.001f, 0.92f);
        }
        c.p(Shape.GLOW, c.p.getX() - c.dx * 0.5, c.p.getY() + 0.3, c.p.getZ() - c.dz * 0.5, 0, 0, 0, c.col(VIOLET, 0f), 0.09f, 8, 0.6f, 0f, 0.9f);
    }

    private static void stars(Ctx c) {
        int[] cols = {GOLD, 0xFFFFFF, PINK};
        for (int i = 0; i < Math.max(1, c.d / 2); i++) {
            c.p(i % 2 == 0 ? Shape.STAR : Shape.SPARKLE,
                c.p.getX() - c.dx * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.5, c.p.getY() + 0.1 + c.r.nextDouble() * 1.2,
                c.p.getZ() - c.dz * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.5,
                (c.r.nextDouble() - 0.5) * 0.02, 0.0, (c.r.nextDouble() - 0.5) * 0.02,
                c.col(cols[c.r.nextInt(3)], i * 0.1f), 0.09f + c.r.nextFloat() * 0.06f, 20 + c.r.nextInt(12), 1f, 0.012f, 0.95f);
        }
    }

    private static void hearts(Ctx c) {
        if (c.r.nextInt(3) != 0) return;
        scatter(c, Shape.HEART, Math.max(1, c.d / 3), 0.12f, 22, HEART, 0.025, -0.001);
    }

    private static void smoke(Ctx c) {
        for (int i = 0; i < Math.max(1, c.d / 2); i++) {
            c.p(Shape.SMOKE, c.p.getX() - c.dx * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.3, c.p.getY() + 0.1 + c.r.nextDouble() * 0.2,
                c.p.getZ() - c.dz * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.3,
                (c.r.nextDouble() - 0.5) * 0.01, 0.025 + c.r.nextDouble() * 0.02, (c.r.nextDouble() - 0.5) * 0.01,
                c.col(GREY, i * 0.05f), 0.2f + c.r.nextFloat() * 0.1f, 24 + c.r.nextInt(10), 0.8f, -0.002f, 0.96f);
        }
    }

    private static void crystal(Ctx c) {
        if (c.r.nextInt(2) != 0) return;
        for (int i = 0; i < Math.max(1, c.d / 2); i++) {
            c.p(Shape.CRYSTAL, c.p.getX() - c.dx * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.5, c.p.getY() + 0.1 + c.r.nextDouble() * 1.2,
                c.p.getZ() - c.dz * c.r.nextDouble() + (c.r.nextDouble() - 0.5) * 0.5,
                (c.r.nextDouble() - 0.5) * 0.02, 0.0, (c.r.nextDouble() - 0.5) * 0.02,
                c.col(c.r.nextBoolean() ? CYAN : 0xFFFFFF, i * 0.1f), 0.1f + c.r.nextFloat() * 0.05f, 18 + c.r.nextInt(10), 1f, 0.008f, 0.95f);
        }
    }
}
