package ru.winlaunch.visuals;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import ru.winlaunch.visuals.GlowParticle.Shape;

/** Particle spawning for all effects. Everything here is client-side and cosmetic. */
public final class Effects {
    private Effects() {}

    /** Glowing circle under the feet and a few sparkles when jumping. */
    public static void jump(ClientLevel level, Player p) {
        VisualsConfig cfg = VisualsConfig.get();
        int count = Fx.count(cfg.jumpParticles);
        if (cfg.jumpStyle != VisualsConfig.LandingStyle.CLASSIC) {
            // Last tick's height is the ground the player jumped from.
            LandingDecals.spawn(level, p, p.yo, cfg.jumpStyle, cfg.jumpSize);
            if (count > 0) sparks(level, p, Math.max(3, count / 2), 0.08);
            return;
        }
        if (count <= 0) return;
        circle(level, p, 0.9f * cfg.jumpSize, 14);
        sparks(level, p, count, 0.09);
    }

    /** Two bigger circles and more sparkles on landing. */
    public static void landing(ClientLevel level, Player p) {
        VisualsConfig cfg = VisualsConfig.get();
        int count = Fx.count(cfg.landingParticles);
        if (cfg.landingStyle != VisualsConfig.LandingStyle.CLASSIC) {
            LandingDecals.spawn(level, p, cfg.landingStyle, cfg.landingSize);
            if (count > 0) sparks(level, p, Math.max(4, count / 2), 0.1);
            return;
        }
        if (count <= 0) return;
        circle(level, p, 1.3f * cfg.landingSize, 16);
        circle(level, p, 0.8f * cfg.landingSize, 11);
        sparks(level, p, count, 0.14);
    }

    private static void circle(ClientLevel level, Player p, float radius, int life) {
        long t = level.getGameTime();
        // Slightly different heights keep overlapping circles from flickering.
        GlowParticle.spawn(level, Shape.RING, p.getX(), p.getY() + 0.04 + radius * 0.01, p.getZ(), 0, 0, 0,
            Palette.rgb(t, radius * 0.1f), radius * (0.7f + 0.3f * VisualsConfig.get().particleSize), life, 1f);
    }

    private static void sparks(ClientLevel level, Player p, int count, double speed) {
        RandomSource r = level.random;
        long t = level.getGameTime();
        for (int i = 0; i < count; i++) {
            double a = (Math.PI * 2.0 * i) / count;
            Shape shape = Fx.decor(i);
            GlowParticle.spawn(level, shape,
                p.getX() + Math.cos(a) * 0.3, p.getY() + 0.1, p.getZ() + Math.sin(a) * 0.3,
                Math.cos(a) * speed, 0.02 + r.nextDouble() * 0.04, Math.sin(a) * speed,
                Palette.rgb(t, (float) i / count), 0.05f + r.nextFloat() * 0.05f, 12 + r.nextInt(10), 1f);
        }
    }
}
