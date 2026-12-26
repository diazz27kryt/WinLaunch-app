package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig.TotemStyle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Extra visuals shown when the game reports that a totem of undying was used. Cosmetic only. */
public final class TotemEffects {
    private TotemEffects() {}

    private static final class Scene {
        final ClientLevel level;
        final Entity entity;
        /** Fixed place of a preview; ignored while following an entity. */
        double px, py, pz;
        float pyaw;
        final TotemStyle style;
        double clock;
        int age;

        Scene(ClientLevel level, Entity entity, TotemStyle style) {
            this.level = level;
            this.entity = entity;
            this.style = style;
        }
    }

    private static final List<Scene> SCENES = new ArrayList<>();

    public static int active() {
        return SCENES.size();
    }

    public static void clear() {
        SCENES.clear();
    }

    /** Called by the network hook when any entity in sight uses a totem. */
    public static void onTotem(Entity entity) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || !cfg.totemEffects || mc.level == null) return;
        if (entity != mc.player && !cfg.totemOthers) return;
        start(mc.level, entity, cfg.totemStyle);
    }

    public static void start(ClientLevel level, Entity entity, TotemStyle style) {
        if (SCENES.size() >= 6) SCENES.remove(0);
        SCENES.add(new Scene(level, entity, style));
    }

    /** Plays the selected effect at a point (menu preview and game test). */
    public static void preview(ClientLevel level, double x, double y, double z, float yaw, TotemStyle style) {
        Scene s = new Scene(level, null, style);
        s.px = x;
        s.py = y;
        s.pz = z;
        s.pyaw = yaw;
        SCENES.add(s);
    }

    public static void tick(ClientLevel level) {
        VisualsConfig cfg = VisualsConfig.get();
        Iterator<Scene> it = SCENES.iterator();
        while (it.hasNext()) {
            Scene s = it.next();
            if (s.level != level || (s.entity != null && s.entity.isRemoved())) {
                it.remove();
                continue;
            }
            s.clock += 1.0 / cfg.totemDuration;
            while (s.age < s.clock && s.age <= 30) {
                step(s, cfg);
                s.age++;
            }
            if (s.age > 30) it.remove();
        }
    }

    private static void step(Scene s, VisualsConfig cfg) {
        int a = s.age;
        RandomSource r = s.level.getRandom();
        boolean fixed = s.entity == null;
        double x = fixed ? s.px : s.entity.getX(), y = fixed ? s.py : s.entity.getY(), z = fixed ? s.pz : s.entity.getZ();
        double yaw = Math.toRadians(fixed ? s.pyaw : s.entity.getYRot());
        double rx = Math.cos(yaw), rz = Math.sin(yaw);
        double bx = Math.sin(yaw), bz = -Math.cos(yaw);
        switch (s.style) {
            case GOLD -> {
                if (a == 0) {
                    p(s, cfg, Shape.GLOW, x, y + 1, z, 0, 0, 0, 0xFFF3B0, 1.4f, 6);
                    ring(s, cfg, x, y + 0.05, z, 0xFFD54A, 2.8f, 16);
                    burst(s, cfg, x, y + 1, z, Shape.STAR, 0xFFD54A, 50, 0.34);
                }
                if (a == 8) ring(s, cfg, x, y + 0.08, z, 0xFFF3B0, 2.0f, 14);
            }
            case PHOENIX -> {
                if (a % 3 == 0 && a <= 18) {
                    for (int side = -1; side <= 1; side += 2) {
                        for (int i = 1; i <= count(cfg, 9); i++) {
                            double span = i * 0.17, lift = Math.sin(i * 0.33) * 0.7;
                            p(s, cfg, Shape.FLAME, x + side * rx * span + bx * 0.35, y + 1.1 + lift - r.nextDouble() * 0.3,
                                z + side * rz * span + bz * 0.35, 0, 0.012, 0,
                                Palette.lerp(0xFF3D12, 0xFFD54A, (float) i / 10f), 0.17f, 9);
                        }
                    }
                }
                if (a > 18) rise(s, cfg, x, y, z, Shape.GLOW, 0xFF8A1E, 3, 0.8);
            }
            case ANGEL -> {
                if (a % 2 == 0) {
                    ring(s, cfg, x, y + 2.35, z, 0xFFF1A8, 0.55f, 5);
                    for (int i = 0; i < 5; i++) {
                        p(s, cfg, Shape.GLOW, x, y + i * 0.65 + (a % 6) * 0.1, z, 0, 0.1, 0, 0xFFFBE0, 0.32f, 7);
                    }
                }
                rise(s, cfg, x, y, z, Shape.SPARKLE, 0xFFFFFF, 2, 0.9);
            }
            case SOULS -> {
                for (int arm = 0; arm < 3; arm++) {
                    double ang = a * 0.4 + arm * 2.094;
                    p(s, cfg, Shape.GLOW, x + Math.cos(ang), y + a * 0.09, z + Math.sin(ang), 0, 0.02, 0, 0x6FF5FF, 0.2f, 12);
                }
            }
            case CRYSTAL -> {
                if (a <= 14 && a % 2 == 0) {
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4 + a * 0.08;
                        p(s, cfg, Shape.CRYSTAL, x + Math.cos(ang) * 1.1, y + a * 0.13, z + Math.sin(ang) * 1.1, 0, 0, 0,
                            i % 2 == 0 ? 0x7DE8FF : 0xC9A0FF, 0.2f, 18 - a);
                    }
                }
                if (a == 18) burst(s, cfg, x, y + 1, z, Shape.CRYSTAL, 0x7DE8FF, 40, 0.3);
            }
            case LIGHTNING -> {
                if (a <= 20) {
                    for (int i = 0; i < count(cfg, 5); i++) {
                        double ang = r.nextDouble() * Math.PI * 2;
                        p(s, cfg, Shape.BOLT, x + Math.cos(ang) * 0.9, y + r.nextDouble() * 2, z + Math.sin(ang) * 0.9,
                            0, 0, 0, i % 2 == 0 ? 0x9CCBFF : 0xFFF27A, 0.25f, 4);
                    }
                }
                if (a == 0 || a == 10) ring(s, cfg, x, y + 0.05, z, 0xBFD9FF, 3.0f, 12);
            }
            case SAKURA -> {
                for (int i = 0; i < count(cfg, 4); i++) {
                    double ang = a * 0.35 + i * 1.57;
                    double rad = 0.6 + r.nextDouble() * 0.8;
                    p(s, cfg, i % 2 == 0 ? Shape.HEART : Shape.SPARKLE, x + Math.cos(ang) * rad, y + r.nextDouble() * 2.2,
                        z + Math.sin(ang) * rad, -Math.sin(ang) * 0.09, 0.02, Math.cos(ang) * 0.09,
                        i % 2 == 0 ? 0xFF8FB8 : 0xFFD6E7, 0.15f, 14);
                }
            }
            case CUSTOM -> {
                if (a % 6 == 0 && a <= 18) {
                    int n = count(cfg, 24);
                    for (int i = 0; i < n; i++) {
                        double ang = Math.PI * 2 * i / n;
                        p(s, cfg, Fx.decor(i), x, y + 0.3 + a * 0.08, z, Math.cos(ang) * 0.22, 0.03, Math.sin(ang) * 0.22,
                            Palette.rgb(s.level.getGameTime(), (float) i / n), 0.15f, 18);
                    }
                }
            }
        }
        if (a == 0 && cfg.totemSound) {
            SoundEvent sound = switch (s.style) {
                case LIGHTNING -> SoundEvents.LIGHTNING_BOLT_IMPACT;
                case PHOENIX, GOLD -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
                default -> SoundEvents.AMETHYST_BLOCK_CHIME;
            };
            s.level.playLocalSound(x, y + 1, z, sound, SoundSource.PLAYERS, 0.7f, 1.1f, false);
        }
    }

    private static int count(VisualsConfig cfg, int base) {
        return Math.max(1, Fx.count(base, cfg.totemCount));
    }

    private static int color(Scene s, VisualsConfig cfg, int natural) {
        return Palette.pick(cfg.totemColorSource, cfg.totemColor, natural, s.level.getGameTime(), 0f);
    }

    private static void p(Scene s, VisualsConfig cfg, Shape shape, double x, double y, double z, double vx, double vy,
                          double vz, int rgb, float size, int life) {
        GlowParticle.spawn(s.level, shape, x, y, z, vx, vy, vz, color(s, cfg, rgb), size * cfg.totemSize,
            Math.max(2, Math.round(life * cfg.totemDuration)), 1f);
    }

    private static void ring(Scene s, VisualsConfig cfg, double x, double y, double z, int rgb, float radius, int life) {
        p(s, cfg, Shape.RING, x, y, z, 0, 0, 0, rgb, radius, life);
    }

    private static void burst(Scene s, VisualsConfig cfg, double x, double y, double z, Shape shape, int rgb, int base,
                              double speed) {
        for (int i = 0; i < count(cfg, base); i++) {
            double[] d = Fx.sphere(s.level.getRandom());
            p(s, cfg, shape, x, y, z, d[0] * speed, d[1] * speed, d[2] * speed, rgb, 0.13f, 18);
        }
    }

    private static void rise(Scene s, VisualsConfig cfg, double x, double y, double z, Shape shape, int rgb, int base,
                             double radius) {
        RandomSource r = s.level.getRandom();
        for (int i = 0; i < count(cfg, base); i++) {
            p(s, cfg, shape, x + (r.nextDouble() - 0.5) * 2 * radius, y + r.nextDouble(),
                z + (r.nextDouble() - 0.5) * 2 * radius, 0, 0.09, 0, rgb, 0.09f, 14);
        }
    }
}
