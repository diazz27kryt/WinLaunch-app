package ru.winlaunch.visuals;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Particle spawning for all effects. Everything here is client-side and cosmetic. */
public final class Effects {
    private Effects() {}

    private static final double TAU = Math.PI * 2.0;

    /** Coloured trail behind a moving player. */
    public static void trail(ClientLevel level, Player p, double dx, double dz) {
        VisualsConfig cfg = VisualsConfig.get();
        switch (cfg.trailMode) {
            case ORBIT -> orbit(level, p, cfg);
            case SPARK -> spark(level, p, dx, dz, cfg);
            case COMET -> comet(level, p, dx, dz, cfg);
            case RAIN -> rain(level, p, cfg);
            case RIBBON -> ribbon(level, p, dx, dz, cfg);
            default -> ribbon(level, p, dx, dz, cfg);
        }
    }

    private static void ribbon(ClientLevel level, Player p, double dx, double dz, VisualsConfig cfg) {
        RandomSource r = level.random;
        long t = level.getGameTime();
        for (int i = 0; i < cfg.trailDensity; i++) {
            double x = p.getX() - dx * 0.5 + (r.nextDouble() - 0.5) * 0.35;
            double y = p.getY() + 0.1 + r.nextDouble() * 0.25;
            double z = p.getZ() - dz * 0.5 + (r.nextDouble() - 0.5) * 0.35;
            level.addParticle(Palette.dust(t, i * 0.03f), x, y, z, 0, 0.01, 0);
        }
    }

    private static void orbit(ClientLevel level, Player p, VisualsConfig cfg) {
        long t = level.getGameTime();
        int count = Math.max(3, cfg.trailDensity);
        for (int i = 0; i < count; i++) {
            double a = t * 0.28 + TAU * i / count;
            double radius = 0.42 + 0.08 * Math.sin(t * 0.08 + i);
            double x = p.getX() + Math.cos(a) * radius;
            double z = p.getZ() + Math.sin(a) * radius;
            double y = p.getY() + 0.25 + (i % 5) * 0.22;
            level.addParticle(Palette.dust(t, i / (float) count), x, y, z, -Math.sin(a) * 0.03, 0.01, Math.cos(a) * 0.03);
        }
    }

    private static void spark(ClientLevel level, Player p, double dx, double dz, VisualsConfig cfg) {
        RandomSource r = level.random;
        long t = level.getGameTime();
        int count = Math.max(1, cfg.trailDensity / 2);
        for (int i = 0; i < count; i++) {
            double x = p.getX() - dx * (0.4 + i * 0.25) + (r.nextDouble() - 0.5) * 0.25;
            double y = p.getY() + 0.35 + r.nextDouble() * 0.8;
            double z = p.getZ() - dz * (0.4 + i * 0.25) + (r.nextDouble() - 0.5) * 0.25;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z,
                (r.nextDouble() - 0.5) * 0.25, (r.nextDouble() - 0.2) * 0.18, (r.nextDouble() - 0.5) * 0.25);
            if (i % 3 == 0) {
                level.addParticle(Palette.dust(t, i * 0.07f), x, y, z, 0, 0.02, 0);
            }
        }
    }

    private static void comet(ClientLevel level, Player p, double dx, double dz, VisualsConfig cfg) {
        ribbon(level, p, dx, dz, cfg);
        long t = level.getGameTime();
        double x = p.getX() - dx * 0.75;
        double y = p.getY() + 0.55;
        double z = p.getZ() - dz * 0.75;
        level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.015, 0);
        level.addParticle(Palette.dust(t, 0.4f), p.getX() - dx * 0.25, p.getY() + 1.0, p.getZ() - dz * 0.25, 0, 0.01, 0);
    }

    private static void rain(ClientLevel level, Player p, VisualsConfig cfg) {
        RandomSource r = level.random;
        long t = level.getGameTime();
        for (int i = 0; i < cfg.trailDensity; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 1.35;
            double z = p.getZ() + (r.nextDouble() - 0.5) * 1.35;
            double y = p.getY() + 1.55 + r.nextDouble() * 0.9;
            level.addParticle(Palette.dust(t, i * 0.05f), x, y, z, 0, -0.22 - r.nextDouble() * 0.08, 0);
        }
    }

    /** Expanding coloured ring at the feet when jumping. */
    public static void jump(ClientLevel level, Player p) {
        ring(level, p, VisualsConfig.get().jumpParticles, 0.35, 0.12, false);
    }

    /** Bigger ring plus dust puff on landing. */
    public static void landing(ClientLevel level, Player p) {
        ring(level, p, VisualsConfig.get().landingParticles, 0.4, 0.2, true);
    }

    private static void ring(ClientLevel level, Player p, int count, double radius, double speed, boolean puff) {
        if (count <= 0) return;
        long t = level.getGameTime();
        for (int i = 0; i < count; i++) {
            double a = (TAU * i) / count;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double x = p.getX() + cos * radius;
            double z = p.getZ() + sin * radius;
            double y = p.getY() + 0.05;
            // Dust particles damp their initial velocity, so the speed is scaled up.
            level.addParticle(Palette.dust(t, (float) i / count), x, y, z, cos * speed * 4, 0.05, sin * speed * 4);
            if (puff && i % 3 == 0) {
                level.addParticle(ParticleTypes.CLOUD, x, y, z, cos * speed * 0.5, 0.02, sin * speed * 0.5);
            }
        }
    }

    /** Burst of coloured particles around a hit entity, styled by the selected hit mode. */
    public static void hit(ClientLevel level, Entity target) {
        VisualsConfig cfg = VisualsConfig.get();
        if (cfg.hitParticles <= 0) return;
        RandomSource r = level.random;
        long t = level.getGameTime();
        Vec3 c = center(target);
        int count = cfg.hitParticles;
        switch (cfg.hitMode) {
            case SHOCKWAVE -> {
                ringWave(level, target, count, t, 0.22, 0.85, 0.04);
                ringWave(level, target, Math.max(8, count / 2), t, 0.48, 1.15, 0.08);
            }
            case CRIT_STORM -> {
                sparks(level, c, Math.max(8, count * 2), t, 1.0);
                dustBurst(level, c, Math.max(6, count / 2), t, 0.65);
            }
            case SOUL_STEAL -> {
                for (int i = 0; i < count; i++) {
                    double vx = (r.nextDouble() - 0.5) * 0.45;
                    double vz = (r.nextDouble() - 0.5) * 0.45;
                    double vy = 0.25 + r.nextDouble() * 0.75;
                    if (i % 3 == 0) {
                        level.addParticle(i % 6 == 0 ? ParticleTypes.SOUL : ParticleTypes.SOUL_FIRE_FLAME,
                            c.x, c.y, c.z, vx, vy, vz);
                    } else {
                        level.addParticle(Palette.dust(t, (float) i / count), c.x, c.y, c.z, vx, vy, vz);
                    }
                }
            }
            case EXPLOSION -> {
                for (int i = 0; i < count; i++) {
                    double vx = (r.nextDouble() - 0.5) * 2.4;
                    double vy = (r.nextDouble() - 0.15) * 1.8;
                    double vz = (r.nextDouble() - 0.5) * 2.4;
                    level.addParticle(Palette.dust(t, (float) i / count), c.x, c.y, c.z, vx, vy, vz);
                    if (i % 4 == 0) level.addParticle(ParticleTypes.FLAME, c.x, c.y, c.z, vx * 0.35, vy * 0.35, vz * 0.35);
                    if (i % 7 == 0) level.addParticle(ParticleTypes.CLOUD, c.x, c.y, c.z, vx * 0.2, 0.05, vz * 0.2);
                    if (i % 11 == 0) level.addParticle(ParticleTypes.DRAGON_BREATH, c.x, c.y, c.z, vx * 0.25, vy * 0.25, vz * 0.25);
                }
            }
            case BURST -> {
                dustBurst(level, c, count, t, 1.0);
                sparks(level, c, Math.max(4, count / 4), t, 0.85);
            }
            default -> {
                dustBurst(level, c, count, t, 1.0);
                sparks(level, c, Math.max(4, count / 4), t, 0.85);
            }
        }
    }

    /** Cosmetic kill burst shown shortly after a tracked melee target dies. */
    public static void kill(ClientLevel level, Entity target) {
        VisualsConfig cfg = VisualsConfig.get();
        if (cfg.killParticles <= 0) return;
        long t = level.getGameTime();
        int count = cfg.killParticles;
        switch (cfg.killMode) {
            case RAY -> {
                int n = Math.max(1, count - 1);
                for (int i = 0; i < count; i++) {
                    double p = i / (double) n;
                    double a = t * 0.12 + i * 0.7;
                    double x = target.getX() + Math.cos(a) * 0.18;
                    double z = target.getZ() + Math.sin(a) * 0.18;
                    double y = target.getY() + 0.08 + p * 3.0;
                    if (i % 4 == 0) {
                        level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.04, 0);
                    } else {
                        level.addParticle(Palette.dust(t, (float) p), x, y, z, 0, 0.035, 0);
                    }
                }
            }
            case ASCEND -> {
                int n = Math.max(1, count - 1);
                for (int i = 0; i < count; i++) {
                    double p = i / (double) n;
                    double a = t * 0.08 + i * 0.55;
                    double radius = 0.25 + 0.45 * p;
                    double x = target.getX() + Math.cos(a) * radius;
                    double z = target.getZ() + Math.sin(a) * radius;
                    double y = target.getY() + 0.1 + p * 2.7;
                    if (i % 4 == 0) {
                        level.addParticle(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 0, 0.08, 0);
                    } else if (i % 5 == 0) {
                        level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0, 0.05, 0);
                    } else {
                        level.addParticle(Palette.dust(t, (float) p), x, y, z, 0, 0.05, 0);
                    }
                }
            }
            case RIPPLE -> {
                int per = Math.max(8, count / 4);
                for (int ring = 0; ring < 4; ring++) {
                    ringWave(level, target, per, t, 0.22 + ring * 0.24, 0.75 + ring * 0.22, 0.05);
                }
                sparks(level, center(target), Math.max(6, count / 3), t, 0.8);
            }
            case BURST -> {
                Vec3 c = center(target);
                dustBurst(level, c, count, t, 1.45);
                sparks(level, c, Math.max(8, count / 2), t, 1.0);
                for (int i = 0; i < Math.max(6, count / 6); i++) {
                    level.addParticle(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z,
                        (level.random.nextDouble() - 0.5) * 0.35, 0.25 + level.random.nextDouble() * 0.45,
                        (level.random.nextDouble() - 0.5) * 0.35);
                }
            }
            default -> {
                Vec3 c = center(target);
                dustBurst(level, c, count, t, 1.45);
                sparks(level, c, Math.max(8, count / 2), t, 1.0);
            }
        }
    }

    /** Initial marker when an entity is attacked. */
    public static void targetMark(ClientLevel level, Entity target, VisualsConfig.TargetMode mode) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.targetEffects || target == null) return;
        long t = level.getGameTime();
        switch (mode) {
            case RING -> ringWave(level, target, 22, t, 0.45, 1.0, 0.08);
            case BEAM -> beam(level, target, 18, t);
            case MARK -> {
                ringWave(level, target, 14, t, 0.32, 0.8, 0.05);
                sparks(level, center(target), 6, t, 0.45);
            }
            default -> {
                ringWave(level, target, 14, t, 0.32, 0.8, 0.05);
                sparks(level, center(target), 6, t, 0.45);
            }
        }
    }

    /** Repeated marker particles while the target marker is active. */
    public static void targetTick(ClientLevel level, Entity target, VisualsConfig.TargetMode mode, int age, int maxAge) {
        if (target == null || target.isRemoved() || maxAge <= 0) return;
        float life = Math.max(0f, 1f - age / (float) maxAge);
        int density = Math.max(1, Math.round(4 * life));
        long t = level.getGameTime() + age;
        switch (mode) {
            case RING -> {
                if (age % 3 == 0) {
                    ringWave(level, target, Math.max(8, Math.round(18 * life)), t, 0.35 + 0.1 * (float) Math.sin(age * 0.3), 0.65, 0.04);
                }
            }
            case BEAM -> beam(level, target, density + 1, t);
            case MARK -> {
                for (int i = 0; i < density; i++) {
                    double a = age * 0.22 + TAU * i / density;
                    double radius = 0.5 + 0.08 * Math.sin(age * 0.18);
                    double x = target.getX() + Math.cos(a) * radius;
                    double z = target.getZ() + Math.sin(a) * radius;
                    double y = target.getY() + 0.25 + target.getBbHeight() * (i / (float) density);
                    level.addParticle(Palette.dust(t, i / (float) density), x, y, z, 0, 0.02, 0);
                }
            }
            default -> {
                for (int i = 0; i < density; i++) {
                    double a = age * 0.22 + TAU * i / density;
                    double radius = 0.5 + 0.08 * Math.sin(age * 0.18);
                    double x = target.getX() + Math.cos(a) * radius;
                    double z = target.getZ() + Math.sin(a) * radius;
                    double y = target.getY() + 0.25 + target.getBbHeight() * (i / (float) density);
                    level.addParticle(Palette.dust(t, i / (float) density), x, y, z, 0, 0.02, 0);
                }
            }
        }
    }

    private static Vec3 center(Entity target) {
        return new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
    }

    private static void dustBurst(ClientLevel level, Vec3 c, int count, long t, double power) {
        if (count <= 0) return;
        RandomSource r = level.random;
        for (int i = 0; i < count; i++) {
            double vx = (r.nextDouble() - 0.5) * 2.0 * power;
            double vy = (r.nextDouble() - 0.2) * 1.5 * power;
            double vz = (r.nextDouble() - 0.5) * 2.0 * power;
            level.addParticle(Palette.dust(t, (float) i / count), c.x, c.y, c.z, vx, vy, vz);
        }
    }

    private static void sparks(ClientLevel level, Vec3 c, int count, long t, double power) {
        if (count <= 0) return;
        RandomSource r = level.random;
        for (int i = 0; i < count; i++) {
            double vx = (r.nextDouble() - 0.5) * 1.4 * power;
            double vy = (r.nextDouble() - 0.2) * 1.0 * power;
            double vz = (r.nextDouble() - 0.5) * 1.4 * power;
            if (i % 3 == 0) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, vx, vy, vz);
            } else {
                level.addParticle(ParticleTypes.CRIT, c.x, c.y, c.z, vx, vy, vz);
            }
        }
    }

    private static void ringWave(ClientLevel level, Entity target, int count, long t, double radius, double speed, double lift) {
        if (count <= 0) return;
        double y = target.getY() + 0.08;
        for (int i = 0; i < count; i++) {
            double a = (TAU * i) / count;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double x = target.getX() + cos * radius;
            double z = target.getZ() + sin * radius;
            level.addParticle(Palette.dust(t, (float) i / count), x, y, z, cos * speed, lift, sin * speed);
            if (i % 4 == 0) {
                level.addParticle(ParticleTypes.END_ROD, x, y, z, cos * speed * 1.2, lift * 1.4, sin * speed * 1.2);
            }
        }
    }

    private static void beam(ClientLevel level, Entity target, int count, long t) {
        if (count <= 0) return;
        int n = Math.max(1, count - 1);
        for (int i = 0; i < count; i++) {
            double p = i / (double) n;
            double a = t * 0.18 + i * 0.9;
            double x = target.getX() + Math.cos(a) * 0.12;
            double z = target.getZ() + Math.sin(a) * 0.12;
            double y = target.getY() + 0.05 + p * (target.getBbHeight() + 1.2);
            level.addParticle(Palette.dust(t, (float) p), x, y, z, 0, 0.025, 0);
        }
    }
}
