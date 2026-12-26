package ru.winlaunch.visuals;

import net.minecraft.util.RandomSource;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig.DecorShape;

/** Small helpers shared by all effects: particle counts and the decorative sprite. */
public final class Fx {
    private Fx() {}

    /** Scales a base particle count by the density, the master intensity and the "reduced particles" switch. */
    public static int count(float base) {
        VisualsConfig cfg = VisualsConfig.get();
        float k = cfg.particleDensity * cfg.effectIntensity * (cfg.reducedParticles ? 0.5f : 1f);
        return Math.max(0, Math.round(base * k));
    }

    /** Like {@link #count(float)} with an extra multiplier of one effect. */
    public static int count(float base, float extra) {
        return count(base * extra);
    }

    /** Sprite for the {@code i}-th decorative particle, following the "particle shape" setting. */
    public static Shape decor(int i) {
        return decor(VisualsConfig.get().decorShape, i);
    }

    public static Shape decor(DecorShape shape, int i) {
        switch (shape) {
            case STAR: return Shape.STAR;
            case HEART: return Shape.HEART;
            case SPARKLE: return Shape.SPARKLE;
            case CROSS: return Shape.CROSS;
            case CRYSTAL: return Shape.CRYSTAL;
            case SNOWFLAKE: return Shape.SNOWFLAKE;
            case FLAME: return Shape.FLAME;
            case MIXED:
            default:
                return i % 2 == 0 ? Shape.STAR : Shape.SPARKLE;
        }
    }

    /** Random point on a unit sphere. */
    public static double[] sphere(RandomSource r) {
        double th = r.nextDouble() * Math.PI * 2.0;
        double cp = r.nextDouble() * 2.0 - 1.0;
        double sp = Math.sqrt(1.0 - cp * cp);
        return new double[] {Math.cos(th) * sp, cp, Math.sin(th) * sp};
    }
}
