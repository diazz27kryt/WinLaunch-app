package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig.DecorShape;
import ru.winlaunch.visuals.VisualsConfig.KillMode;
import ru.winlaunch.visuals.VisualsConfig.KillSettings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Animated kill effects. Every effect is a short "scene" that is stepped once per client tick and
 * spawns {@link GlowParticle}s (plus a few vanilla particles) around the place where the target died.
 * Purely cosmetic and client-side.
 */
public final class KillEffects {
    private KillEffects() {}

    private static final int ORANGE = 0xFF8A1E;
    private static final int YELLOW = 0xFFD54A;
    private static final int EMBER = 0xFF4A12;
    private static final int WHITE = 0xFFFFFF;
    private static final int ICE = 0x8FE3FF;
    private static final int FROST = 0xDDF6FF;
    private static final int VIOLET = 0xA05CFF;
    private static final int VOID = 0x1B0833;
    private static final int GOLD = 0xFFD36B;
    private static final int STEEL = 0xDDE6F2;
    private static final int GREY = 0xB8BCC8;
    private static final int RED = 0xFF2A2A;
    /** Air-raid siren with a rotor buzz, shipped as winvisuals:shahed_alarm (assets/winvisuals/sounds). */
    private static final SoundEvent SHAHED_ALARM = SoundEvent.createVariableRangeEvent(
        Identifier.fromNamespaceAndPath("winvisuals", "shahed_alarm"));

    private static final int MAX_SCENES = 12;

    private static final class Scene {
        final ClientLevel level;
        final KillMode mode;
        final KillSettings fx;
        /** Position on the effect's own timeline; runs slower when the duration setting is above 1. */
        double clock;
        final double x, y, z, h;
        /** Direction from the victim towards the local player, in radians. */
        final double facing;
        int age;

        Scene(ClientLevel level, KillMode mode, double x, double y, double z, double h) {
            this.level = level;
            this.mode = mode;
            this.fx = VisualsConfig.get().kill(mode);
            this.x = x;
            this.y = y;
            this.z = z;
            this.h = Math.max(0.6, h);
            Player p = Minecraft.getInstance().player;
            this.facing = p == null ? level.random.nextDouble() * Math.PI * 2.0
                : Math.atan2(p.getZ() - z, p.getX() - x);
        }

        double cy() {
            return y + h * 0.5;
        }
    }

    private static final List<Scene> SCENES = new ArrayList<>();

    public static void clear() {
        SCENES.clear();
    }

    /** Plays the effect picked in the menu, or in random mode one of the effects marked for it. */
    public static void start(ClientLevel level, Entity e) {
        VisualsConfig cfg = VisualsConfig.get();
        List<KillMode> on = cfg.killRandom ? cfg.enabledKills() : List.of(cfg.killEdit);
        if (on.isEmpty()) return;
        start(level, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), on.get(level.random.nextInt(on.size())));
    }

    /** The newest running effect (used by the game test). */
    public static KillMode lastMode() {
        return SCENES.isEmpty() ? null : SCENES.get(SCENES.size() - 1).mode;
    }

    /** Scenes running right now (used by the game test). */
    public static int active() {
        return SCENES.size();
    }

    public static void start(ClientLevel level, double x, double y, double z, double height, KillMode mode) {
        if (SCENES.size() >= MAX_SCENES) SCENES.remove(0);
        SCENES.add(new Scene(level, mode, x, y, z, height));
    }

    public static void tick(ClientLevel level) {
        Iterator<Scene> it = SCENES.iterator();
        while (it.hasNext()) {
            Scene s = it.next();
            if (s.level != level) {
                it.remove();
                continue;
            }
            s.clock += 1.0 / s.fx.duration;
            while (s.age < s.clock && s.age <= lifetime(s.mode)) {
                step(s);
                s.age++;
            }
            if (s.age > lifetime(s.mode)) it.remove();
        }
    }

    private static int lifetime(KillMode mode) {
        switch (mode) {
            case SHAHED: return 56;
            case FREEZE: return 30;
            case SINGULARITY: return 34;
            case DUEL: return 22;
            case LIGHTNING: return 16;
            case FIREWORK: return 30;
            case SOUL: return 34;
            case HEART: return 26;
            case RAINBOW: return 24;
            case CRYSTAL: return 24;
            case SNOW: return 34;
            case STAR: return 24;
            case ELECTRIC: return 22;
            case PORTAL: return 30;
            case CUSTOM: return 22;
            case PITBIKE: return 42;
            case UFO: return 46;
            case ANVIL: return 34;
            case DRAGON: return 44;
            case EXPLOSION:
            default: return 18;
        }
    }

    private static void step(Scene s) {
        switch (s.mode) {
            case SHAHED -> shahed(s);
            case FREEZE -> freeze(s);
            case SINGULARITY -> singularity(s);
            case DUEL -> duel(s);
            case LIGHTNING -> lightning(s);
            case FIREWORK -> firework(s);
            case SOUL -> soul(s);
            case HEART -> heart(s);
            case RAINBOW -> rainbow(s);
            case CRYSTAL -> crystal(s);
            case SNOW -> snow(s);
            case STAR -> star(s);
            case ELECTRIC -> electric(s);
            case PORTAL -> portal(s);
            case CUSTOM -> custom(s);
            case PITBIKE -> pitbike(s);
            case UFO -> ufo(s);
            case ANVIL -> anvil(s);
            case DRAGON -> dragon(s);
            default -> explosion(s);
        }
    }

    // ------------------------------------------------------------------ modes

    /** A loitering drone dives from above the player onto the victim and blows up. */
    /** Drone strike: a quadcopter with spinning rotors and a red beacon flies in, dives under an air-raid siren, then blows up. */
    private static void shahed(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        final int dive = 26;
        if (a == 0) sound(s, SHAHED_ALARM, 0.9f, 1f);

        if (a < dive) {
            double u = 1.0 - a / (double) dive;          // 1 far away -> 0 on the target
            double dx = Math.cos(s.facing), dz = Math.sin(s.facing);
            double wx = -dz, wz = dx;
            double px = cx + dx * 14.0 * u;
            double pz = cz + dz * 14.0 * u;
            double py = cy + 0.5 + 12.0 * u * u;
            boolean diving = a >= 16;

            // Body and arms of the quadcopter.
            glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, WHITE, 0f, 0.22f, 2, 1f);
            glow(s, Shape.GLOW, px + dx * 0.3, py + 0.05, pz + dz * 0.3, 0, 0, 0, ORANGE, 0.05f, 0.14f, 3, 0.9f);
            for (int sign = -1; sign <= 1; sign += 2) {
                double ax = px + wx * 0.55 * sign, az = pz + wz * 0.55 * sign;
                glow(s, Shape.GLOW, ax, py, az, 0, 0, 0, GREY, 0.1f, 0.1f, 2, 1f);
                // Spinning rotor disc: a flat ring at each arm end, a little bigger each tick so it reads as motion.
                glow(s, Shape.RING, ax, py + 0.06, az, 0, 0, 0, GREY, 0.02f * (a % 3), 0.2f + 0.02f * (a % 2), 2, 0.7f);
            }

            // Red beacon that blinks while it flies.
            if ((a / 4) % 2 == 0) {
                glow(s, Shape.GLOW, px, py + 0.2, pz, 0, 0, 0, RED, 0f, 0.14f, 3, 1f);
            }

            // Exhaust: smoke from the back, sparks once it dives.
            if (a % 2 == 0) {
                s.level.addParticle(ParticleTypes.SMOKE, px - dx * 0.4, py, pz - dz * 0.4, 0, 0.01, 0);
            }
            if (diving) {
                for (int i = 0; i < n(s, 3); i++) {
                    glow(s, Shape.SPARKLE, px - dx * r.nextDouble() * 0.8 + (r.nextDouble() - 0.5) * 0.3,
                        py + (r.nextDouble() - 0.5) * 0.3, pz - dz * r.nextDouble() * 0.8 + (r.nextDouble() - 0.5) * 0.3,
                        (r.nextDouble() - 0.5) * 0.02, 0.01, (r.nextDouble() - 0.5) * 0.02, GOLD, 0.05f, 0.1f, 10, 1f);
                }
            }
        } else if (a == dive) {
            // Impact.
            explode(s, 1.8f, true);
            ring(s, 0, 4.2f, 22, ORANGE);
            ring(s, 0, 2.8f, 18, YELLOW);
            burst(s, cx, cy, cz, n(s, 28), 0.45, STEEL, 0.1f, 22);
            burst(s, cx, cy, cz, n(s, 14), 0.3, GOLD, 0.09f, 20);
            for (int i = 0; i < n(s, 10); i++) {
                s.level.addParticle(ParticleTypes.CLOUD, cx + (r.nextDouble() - 0.5) * 1.6, s.y + 0.1,
                    cz + (r.nextDouble() - 0.5) * 1.6, 0, 0.02, 0);
            }
        } else {
            // Aftermath: fire at the base, smoke column rising, ash and embers drifting down.
            int t = a - dive;
            if (t <= 14) embers(s, 3);
            if (t % 3 == 0 && t > 3) {
                s.level.addParticle(ParticleTypes.LARGE_SMOKE, cx + (r.nextDouble() - 0.5) * 0.8, s.y + 0.2,
                    cz + (r.nextDouble() - 0.5) * 0.8, 0, 0.05 + r.nextDouble() * 0.04, 0);
            }
            if (t % 2 == 0 && t <= 26) {
                glow(s, Shape.GLOW, cx + (r.nextDouble() - 0.5) * 1.6, cy + 1.2 + r.nextDouble(), cz + (r.nextDouble() - 0.5) * 1.6,
                    0, -0.02, 0, GREY, 0.05f, 0.12f, 30, 0.6f);
            }
        }
    }

    /** The victim is wrapped in a growing ice tower that then shatters. */
    private static void freeze(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        if (a == 0) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, ICE, 0f, 1.1f, 6, 0.8f);
            ring(s, 0, 1.8f, 14, ICE);
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.7f);
        }
        if (a <= 10) {
            ring(s, a * 0.18, 0.7f + 0.1f * (a % 3), 8, a % 2 == 0 ? ICE : FROST);
            for (int i = 0; i < n(s, 3); i++) {
                double ang = r.nextDouble() * Math.PI * 2.0;
                glow(s, Shape.STAR, s.x + Math.cos(ang) * 0.5, s.y + r.nextDouble() * s.h, s.z + Math.sin(ang) * 0.5,
                    0, 0.02, 0, FROST, 0.1f, 0.08f, 14, 1f);
            }
            s.level.addParticle(ParticleTypes.SNOWFLAKE, s.x + (r.nextDouble() - 0.5), s.y + r.nextDouble() * s.h,
                s.z + (r.nextDouble() - 0.5), 0, 0.02, 0);
        }
        if (a == 12) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, WHITE, 0f, 1.3f, 5, 0.9f);
            burst(s, s.x, s.cy(), s.z, n(s, 50), 0.3, ICE, 0.1f, 20);
            burst(s, s.x, s.cy(), s.z, n(s, 20), 0.16, WHITE, 0.07f, 16);
            ring(s, 0, 2.6f, 12, ICE);
            for (int i = 0; i < n(s, 14); i++) {
                s.level.addParticle(ParticleTypes.SNOWFLAKE, s.x, s.cy(), s.z,
                    (r.nextDouble() - 0.5) * 0.3, r.nextDouble() * 0.2, (r.nextDouble() - 0.5) * 0.3);
            }
            sound(s, SoundEvents.GLASS_BREAK, 1f, 0.9f);
        }
    }

    /** A dark core pulls particles in along spirals and collapses into a shockwave. */
    private static void singularity(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a <= 22) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, VIOLET, 0f, 0.55f, 3, 0.35f);
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, VOID, 0f, 0.25f + a * 0.012f, 3, 1f);
            for (int arm = 0; arm < 3; arm++) {
                double ang = a * 0.45 + arm * 2.094;
                double rad = 2.4 * (1.0 - a / 24.0) + 0.15;
                glow(s, Shape.STAR, cx + Math.cos(ang) * rad, cy + Math.sin(a * 0.3 + arm) * 0.3, cz + Math.sin(ang) * rad,
                    0, 0, 0, VIOLET, 0.07f * arm, 0.09f, 6, 1f);
            }
            for (int i = 0; i < n(s, 3); i++) {
                double th = r.nextDouble() * Math.PI * 2.0;
                double cp = r.nextDouble() * 2.0 - 1.0;
                double sp = Math.sqrt(1.0 - cp * cp);
                double dx = Math.cos(th) * sp, dy = cp, dz = Math.sin(th) * sp;
                glow(s, Shape.SPARKLE, cx + dx * 2.6, cy + dy * 2.6, cz + dz * 2.6,
                    -dx * 0.26, -dy * 0.26, -dz * 0.26, VIOLET, 0.12f, 0.08f, 8, 1f);
            }
        }
        if (a == 23) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.5f, 5, 0.95f);
            ring(s, 0, 3.0f, 12, VIOLET);
            ring(s, 0, 4.5f, 16, VIOLET);
            burst(s, cx, cy, cz, n(s, 40), 0.45, VIOLET, 0.1f, 18);
            sound(s, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
        }
    }

    /** Two sword slashes cross over the victim; the clash ends in a golden burst. */
    private static void duel(Scene s) {
        int a = s.age;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a == 0) {
            ring(s, 0, 1.8f, 16, GOLD);
            ring(s, 0, 1.2f, 12, STEEL);
            sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 1.2f);
        }
        // Unit vector perpendicular to the view direction, so the X faces the player.
        double rx = -Math.sin(s.facing), rz = Math.cos(s.facing);
        if (a <= 5) slash(s, a, 1, cx, cy, cz, rx, rz);
        if (a >= 4 && a <= 9) slash(s, a - 4, -1, cx, cy, cz, rx, rz);
        if (a == 10) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.1f, 5, 0.95f);
            burst(s, cx, cy, cz, n(s, 30), 0.26, GOLD, 0.1f, 14);
            ring(s, 0, 2.4f, 12, GOLD);
            sound(s, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 1f);
        }
    }

    private static void slash(Scene s, int i, int dir, double cx, double cy, double cz, double rx, double rz) {
        for (int j = 0; j < 3; j++) {
            double sp = -1.3 + i * 0.45 + j * 0.15;
            double px = cx + rx * sp;
            double py = cy + dir * sp * 0.9;
            double pz = cz + rz * sp;
            glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, STEEL, 0f, 0.13f, 6, 1f);
            glow(s, Shape.SPARKLE, px, py, pz, rx * 0.01, 0.01, rz * 0.01, GOLD, 0.05f, 0.1f, 10, 1f);
        }
    }

    private static void explosion(Scene s) {
        if (s.age == 0) explode(s, 1f, false);
        else if (s.age <= 10) embers(s, 3);
    }

    /** A jagged bolt strikes from the sky. No lightning entity is created: it is only particles. */
    private static void lightning(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        if (a == 0 || a == 4) {
            double x = s.x + (r.nextDouble() - 0.5) * 2.0, y = s.y + 9.0, z = s.z + (r.nextDouble() - 0.5) * 2.0;
            for (int i = 1; i <= 9; i++) {
                double f = i / 9.0;
                double nx = x + (s.x - x) / (10 - i) + (i < 9 ? (r.nextDouble() - 0.5) * 0.8 : 0);
                double ny = s.y + 9.0 * (1.0 - f);
                double nz = z + (s.z - z) / (10 - i) + (i < 9 ? (r.nextDouble() - 0.5) * 0.8 : 0);
                line(s, x, y, z, nx, ny, nz, 6, 0xBFD9FF, 0.14f, 6);
                x = nx;
                y = ny;
                z = nz;
            }
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, WHITE, 0f, 1.4f, 4, 0.95f);
            ring(s, 0, 2.6f, 12, 0xBFD9FF);
            burst(s, s.x, s.y + 0.2, s.z, n(s, 18), 0.28, 0xFFF27A, 0.09f, 12);
            sound(s, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.8f, a == 0 ? 1f : 1.4f);
        }
    }

    /** Three rockets rise from the spot and burst in different colours. */
    private static void firework(Scene s) {
        int a = s.age;
        int[] colors = {0xFF5C8A, 0x6FE8FF, YELLOW};
        for (int k = 0; k < 3; k++) {
            int begin = k * 5;
            int pop = begin + 11;
            double side = (k - 1) * 1.3;
            double rx = -Math.sin(s.facing) * side, rz = Math.cos(s.facing) * side;
            if (a == begin) sound(s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7f, 1f + 0.15f * k);
            if (a >= begin && a < pop) {
                double f = (a - begin) / 11.0;
                glow(s, Shape.GLOW, s.x + rx * f, s.y + 0.3 + (3.0 + k * 0.4) * f, s.z + rz * f, 0, -0.02, 0,
                    colors[k], k * 0.3f, 0.14f, 8, 1f);
            }
            if (a == pop) {
                double y = s.y + 3.3 + k * 0.4;
                glow(s, Shape.GLOW, s.x + rx, y, s.z + rz, 0, 0, 0, WHITE, 0f, 0.8f, 4, 0.9f);
                burst(s, s.x + rx, y, s.z + rz, n(s, 30), 0.28, colors[k], 0.1f, 18);
                sound(s, SoundEvents.FIREWORK_ROCKET_BLAST, 0.8f, 1f);
            }
        }
    }

    /** A pale ghost leaves the body and spirals upwards. */
    private static void soul(Scene s) {
        int a = s.age;
        int cyan = 0x7DF9FF;
        if (a == 0) {
            ring(s, 0, 1.6f, 18, cyan);
            sound(s, SoundEvents.BEACON_DEACTIVATE, 0.7f, 1.6f);
        }
        if (a <= 28) {
            double y = s.cy() + a * 0.12;
            float fade = 1f - a / 40f;
            glow(s, Shape.GLOW, s.x, y, s.z, 0, 0, 0, cyan, 0f, 0.42f, 4, 0.55f * fade);
            glow(s, Shape.GLOW, s.x, y + 0.34, s.z, 0, 0, 0, WHITE, 0.1f, 0.2f, 4, 0.8f * fade);
            for (int arm = 0; arm < 2; arm++) {
                double ang = a * 0.5 + arm * Math.PI;
                glow(s, Shape.SPARKLE, s.x + Math.cos(ang) * 0.55, y - 0.4, s.z + Math.sin(ang) * 0.55,
                    0, 0.02, 0, cyan, arm * 0.2f, 0.09f, 12, 0.9f);
            }
        }
    }

    /** A heart outline appears facing the player and little hearts float up. */
    private static void heart(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        int pink = 0xFF4D7D;
        if (a == 0 || a == 8) {
            double rx = -Math.sin(s.facing), rz = Math.cos(s.facing);
            double scale = a == 0 ? 0.075 : 0.055;
            int points = Math.max(16, n(s, 32));
            for (int i = 0; i < points; i++) {
                double u = Math.PI * 2.0 * i / points;
                double hx = 16 * Math.pow(Math.sin(u), 3) * scale;
                double hy = (13 * Math.cos(u) - 5 * Math.cos(2 * u) - 2 * Math.cos(3 * u) - Math.cos(4 * u)) * scale;
                glow(s, Shape.GLOW, s.x + rx * hx, s.cy() + 0.4 + hy, s.z + rz * hx, rx * hx * 0.025, hy * 0.025, rz * hx * 0.025,
                    pink, (float) i / points, 0.13f, 18, 1f);
            }
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, a == 0 ? 1.2f : 1.6f);
        }
        if (a <= 18) {
            for (int i = 0; i < n(s, 2); i++) {
                glow(s, Shape.HEART, s.x + (r.nextDouble() - 0.5) * 1.2, s.y + r.nextDouble() * s.h, s.z + (r.nextDouble() - 0.5) * 1.2,
                    0, 0.05 + r.nextDouble() * 0.03, 0, i % 2 == 0 ? pink : 0xFF9DBA, 0.1f * i, 0.16f, 18, 1f);
            }
        }
    }

    /** A rainbow column of rings and a colourful burst. */
    private static void rainbow(Scene s) {
        int a = s.age;
        if (a <= 14 && a % 2 == 0) {
            int hue = Palette.hue(a / 14f);
            ring(s, a * 0.18, 1.1f, 12, hue);
        }
        if (a <= 16) {
            for (int arm = 0; arm < 3; arm++) {
                double ang = a * 0.55 + arm * 2.094;
                glow(s, Shape.GLOW, s.x + Math.cos(ang) * 0.8, s.y + a * 0.17, s.z + Math.sin(ang) * 0.8, 0, 0, 0,
                    Palette.hue(a / 16f + arm / 3f), arm * 0.3f, 0.17f, 12, 1f);
            }
        }
        if (a == 0) sound(s, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.8f, 1.2f);
        if (a == 16) {
            for (int k = 0; k < 6; k++) {
                burst(s, s.x, s.y + 2.8, s.z, n(s, 9), 0.3, Palette.hue(k / 6f), 0.1f, 16);
            }
        }
    }

    /** Crystals grow around the victim, then break apart. */
    private static void crystal(Scene s) {
        int a = s.age;
        int ice = 0x6FE8FF;
        if (a <= 12 && a % 2 == 0) {
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.PI / 3.0 + a * 0.05;
                double rad = 0.9 - a * 0.025;
                glow(s, Shape.CRYSTAL, s.x + Math.cos(ang) * rad, s.y + 0.15 + a * 0.13, s.z + Math.sin(ang) * rad,
                    0, 0, 0, i % 2 == 0 ? ice : 0xC9A0FF, i / 6f, 0.17f, 16 - a / 2, 1f);
            }
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.8f + a * 0.06f);
        }
        if (a == 15) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, WHITE, 0f, 1.1f, 5, 0.9f);
            ring(s, 0, 2.2f, 12, ice);
            sprites(s, Shape.CRYSTAL, s.x, s.cy(), s.z, n(s, 28), 0.3, ice, 0.15f, 18);
            sound(s, SoundEvents.GLASS_BREAK, 0.9f, 1.4f);
        }
    }

    /** A small snow storm swirls around the spot. */
    private static void snow(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        if (a == 0) {
            ring(s, 0, 2.0f, 16, FROST);
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.5f);
        }
        if (a <= 24) {
            for (int i = 0; i < n(s, 4); i++) {
                double ang = a * 0.35 + r.nextDouble() * Math.PI * 2.0;
                double rad = 0.3 + r.nextDouble() * 1.2;
                glow(s, Shape.SNOWFLAKE, s.x + Math.cos(ang) * rad, s.y + 0.4 + r.nextDouble() * 2.2, s.z + Math.sin(ang) * rad,
                    -Math.sin(ang) * 0.07, -0.03, Math.cos(ang) * 0.07, i % 2 == 0 ? WHITE : FROST, r.nextFloat(), 0.12f, 14, 1f);
            }
        }
    }

    /** A large five-pointed star unfolds above the victim and showers small stars. */
    private static void star(Scene s) {
        int a = s.age;
        double rx = -Math.sin(s.facing), rz = Math.cos(s.facing);
        double top = s.cy() + 1.2;
        if (a < 10 && a % 2 == 0) {
            int i = a / 2;
            double a0 = Math.PI / 2 + i * Math.PI * 4.0 / 5.0;
            double a1 = Math.PI / 2 + (i + 1) * Math.PI * 4.0 / 5.0;
            double x0 = Math.cos(a0) * 1.2, y0 = Math.sin(a0) * 1.2;
            double x1 = Math.cos(a1) * 1.2, y1 = Math.sin(a1) * 1.2;
            line(s, s.x + rx * x0, top + y0, s.z + rz * x0, s.x + rx * x1, top + y1, s.z + rz * x1,
                Math.max(8, n(s, 12)), GOLD, 0.11f, 20 - a);
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 1f + i * 0.2f);
        }
        if (a == 11) {
            glow(s, Shape.GLOW, s.x, top, s.z, 0, 0, 0, WHITE, 0f, 1.2f, 5, 0.9f);
            sprites(s, Shape.STAR, s.x, top, s.z, n(s, 34), 0.34, GOLD, 0.16f, 20);
            sound(s, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.9f, 1f);
        }
    }

    /** Short arcs crackle over the body and end in a discharge. */
    private static void electric(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        int blue = 0x58B8FF;
        if (a <= 14) {
            for (int k = 0; k < 2; k++) {
                double[] u = Fx.sphere(r);
                double[] v = Fx.sphere(r);
                line(s, s.x + u[0] * 0.6, s.cy() + u[1] * s.h * 0.5, s.z + u[2] * 0.6,
                    s.x + v[0] * 0.6, s.cy() + v[1] * s.h * 0.5, s.z + v[2] * 0.6, 5, k == 0 ? blue : WHITE, 0.08f, 3);
            }
            glow(s, Shape.BOLT, s.x + (r.nextDouble() - 0.5), s.y + r.nextDouble() * s.h, s.z + (r.nextDouble() - 0.5),
                0, 0, 0, 0xFFF27A, r.nextFloat(), 0.22f, 4, 1f);
            if (a % 5 == 0) sound(s, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.5f, 1.8f);
        }
        if (a == 15) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, blue, 0f, 1.3f, 5, 0.9f);
            ring(s, 0, 2.8f, 12, blue);
            sprites(s, Shape.BOLT, s.x, s.cy(), s.z, n(s, 18), 0.36, blue, 0.18f, 12);
            sound(s, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 1.8f);
        }
    }

    /** An upright portal opens, pulls sparks in and snaps shut. */
    private static void portal(Scene s) {
        int a = s.age;
        double rx = -Math.sin(s.facing), rz = Math.cos(s.facing);
        double cy = s.cy() + 0.2;
        if (a == 0) sound(s, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.7f);
        if (a <= 22) {
            double open = Math.min(1.0, a / 6.0) * (a > 18 ? Math.max(0.1, (23 - a) / 5.0) : 1.0);
            for (int i = 0; i < 10; i++) {
                double ang = a * 0.3 + i * Math.PI / 5.0;
                double u = Math.cos(ang) * 0.75 * open, v = Math.sin(ang) * 1.15 * open;
                glow(s, Shape.GLOW, s.x + rx * u, cy + v, s.z + rz * u, 0, 0, 0, i % 2 == 0 ? VIOLET : 0xFF6CC8, i / 10f, 0.13f, 3, 1f);
            }
            for (int i = 0; i < n(s, 2); i++) {
                double ang = s.level.random.nextDouble() * Math.PI * 2.0;
                double u = Math.cos(ang) * 1.8, v = Math.sin(ang) * 1.8;
                glow(s, Shape.SPARKLE, s.x + rx * u, cy + v, s.z + rz * u, -rx * u * 0.16, -v * 0.16, -rz * u * 0.16,
                    VIOLET, 0.1f * i, 0.09f, 9, 1f);
            }
        }
        if (a == 23) {
            glow(s, Shape.GLOW, s.x, cy, s.z, 0, 0, 0, WHITE, 0f, 1.0f, 5, 0.95f);
            burst(s, s.x, cy, s.z, n(s, 26), 0.3, VIOLET, 0.1f, 14);
            sound(s, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.5f);
        }
    }

    /** Player-built effect: the chosen sprite in one of four patterns. */
    private static void custom(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        DecorShape decor;
        try {
            decor = DecorShape.valueOf(s.fx.shape);
        } catch (IllegalArgumentException e) {
            decor = DecorShape.STAR;
        }
        int color = Palette.hue(0.9f);
        switch (s.fx.pattern) {
            case "RING" -> {
                if (a % 5 == 0 && a <= 15) {
                    int count = Math.max(6, n(s, 20));
                    for (int i = 0; i < count; i++) {
                        double ang = Math.PI * 2.0 * i / count;
                        glow(s, Fx.decor(decor, i), s.x, s.y + 0.2 + a * 0.1, s.z, Math.cos(ang) * 0.22, 0, Math.sin(ang) * 0.22,
                            color, (float) i / count, 0.15f, 16, 1f);
                    }
                }
            }
            case "SPIRAL" -> {
                if (a <= 18) {
                    for (int arm = 0; arm < Math.max(1, n(s, 3)); arm++) {
                        double ang = a * 0.5 + arm * 2.094;
                        double rad = 1.0 - a * 0.03;
                        glow(s, Fx.decor(decor, a + arm), s.x + Math.cos(ang) * rad, s.y + a * 0.15, s.z + Math.sin(ang) * rad,
                            0, 0.01, 0, color, a / 18f, 0.16f, 14, 1f);
                    }
                }
            }
            case "FOUNTAIN" -> {
                if (a <= 14) {
                    for (int i = 0; i < n(s, 4); i++) {
                        glow(s, Fx.decor(decor, i), s.x, s.y + 0.4, s.z, (r.nextDouble() - 0.5) * 0.16,
                            0.2 + r.nextDouble() * 0.16, (r.nextDouble() - 0.5) * 0.16, color, r.nextFloat(), 0.15f, 20, 1f);
                    }
                }
            }
            default -> {
                if (a == 0 || a == 7) {
                    sprites(s, Fx.decor(decor, a), s.x, s.cy(), s.z, n(s, 32), 0.32, color, 0.16f, 18);
                }
            }
        }
        if (a == 0) {
            ring(s, 0, 2.0f, 14, color);
            sound(s, SoundEvents.FIREWORK_ROCKET_BLAST, 0.8f, 1.2f);
        }
    }

    /** Tick at which the bike reaches the victim. */
    private static final double BIKE_HIT = 12;

    /** Sounds, dust and the final disappearing puff; the bike itself is drawn every frame by {@link #render}. */
    private static void pitbike(Scene s) {
        int a = s.age;
        if (a == 0 || a == 6 || a == 18 || a == 26) sound(s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6f, 0.5f);
        if (a == (int) BIKE_HIT) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, WHITE, 0f, 0.8f, 4, 0.9f);
            burst(s, s.x, s.cy(), s.z, n(s, 14), 0.2, YELLOW, 0.09f, 10);
            sound(s, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.6f);
        }
        if (a <= 38) {
            double back = bikeX(a) - 0.9 * s.fx.size;
            double[] r = right(s);
            for (int i = 0; i < n(s, 2); i++) {
                glow(s, Shape.SMOKE, s.x + r[0] * back, s.y + 0.15, s.z + r[1] * back,
                    -r[0] * 0.04, 0.03, -r[1] * 0.04, GREY, 0.1f * i, 0.18f, 12, 0.8f);
            }
        }
        if (a == 39) {
            double[] r = right(s);
            double x = s.x + r[0] * bikeX(a), z = s.z + r[1] * bikeX(a);
            glow(s, Shape.GLOW, x, s.y + 0.8, z, 0, 0, 0, WHITE, 0f, 1.2f, 5, 0.9f);
            burst(s, x, s.y + 0.8, z, n(s, 24), 0.22, WHITE, 0.1f, 12);
        }
    }

    /** Horizontal direction of travel: across the player's view, so the bike is seen from the side. */
    private static double[] right(Scene s) {
        return new double[] {-Math.sin(s.facing), Math.cos(s.facing)};
    }

    /** Distance of the bike's centre from the victim along the road at a time in ticks. */
    private static double bikeX(double t) {
        // Arrives with its front wheel at the victim, then speeds away.
        if (t < BIKE_HIT) return -0.9 - (BIKE_HIT - t) * 0.55;
        double d = t - BIKE_HIT;
        return -0.9 + d * 0.22 + d * d * 0.004;
    }

    /** Draws the models of the running pit bike scenes. Called once per rendered frame. */
    public static void render(float partialTick) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled) return;
        ClientLevel level = Minecraft.getInstance().level;
        for (Scene s : SCENES) {
            if (s.level != level) continue;
            double t = Math.max(0, s.clock + (partialTick - 1) / s.fx.duration);
            if (s.mode == KillMode.UFO) drawUfo(s, t);
            if (s.mode == KillMode.ANVIL) drawAnvil(s, t);
            if (s.mode == KillMode.DRAGON) drawDragon(s, t);
            if (s.mode != KillMode.PITBIKE) continue;
            if (t >= 39) continue;
            double x = bikeX(t);
            drawBike(s, x, t);
        }
    }

    // ------------------------------------------------------------ UFO, anvil, dragon

    private static void ufo(Scene s) {
        int a = s.age;
        if (a == 0) sound(s, SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.8f);
        if (a == 12) sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.6f);
        if (a >= 12 && a <= 30 && a % 3 == 0) ring(s, (a - 12) * 0.16, 0.8f, 10, 0x7CFF9A);
        if (a == 33) sound(s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 1.6f);
    }

    private static void drawUfo(Scene s, double t) {
        if (t >= 45) return;
        // Comes down, hovers while lifting the figure, then shoots away.
        double h = t < 12 ? 9.0 - 5.6 * Math.sin(t / 12 * Math.PI / 2) : t < 33 ? 3.4 + Math.sin(t * 0.4) * 0.08
            : 3.4 + (t - 33) * (t - 33) * 0.09;
        double x = t > 33 ? (t - 33) * (t - 33) * 0.05 : 0;
        int hull = tint(s, 0x9AA6B8, 0f);
        quadPrism(s, x, new double[] {-1.3, 1.3, 0.8, -0.8}, new double[] {h, h, h + 0.28, h + 0.28}, 0, 0.8, hull);
        quadPrism(s, x, new double[] {-0.8, 0.8, 1.3, -1.3}, new double[] {h - 0.22, h - 0.22, h, h}, 0, 0.8, 0x6C7688);
        quadPrism(s, x, new double[] {-0.55, 0.55, 0.3, -0.3}, new double[] {h + 0.28, h + 0.28, h + 0.72, h + 0.72}, 0, 0.4, 0x7DE8FF);
        for (int i = -2; i <= 2; i++) {
            int lamp = ((int) (t / 3) + i) % 2 == 0 ? 0xFFE15A : 0xFF5C8A;
            quadPrism(s, x + i * 0.5, new double[] {-0.07, 0.07, 0.07, -0.07}, new double[] {h - 0.02, h - 0.02, h + 0.1, h + 0.1}, 0, 0.82, lamp);
        }
        if (t >= 12 && t < 33) {
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10 + t * 0.1;
                Gizmos.line(point(s, Math.cos(a) * 0.45 * s.fx.size, (h - 0.2) * s.fx.size, Math.sin(a) * 0.45 * s.fx.size),
                    point(s, Math.cos(a) * 0.9 * s.fx.size, 0.05, Math.sin(a) * 0.9 * s.fx.size), 0x607CFF9A, 5f);
            }
            double lift = (t - 12) / 21.0 * (h - 1.0);
            figure(s, Math.sin(t * 0.5) * 0.15, lift, Math.sin(t * 0.9) * 0.2);
        }
    }

    private static void anvil(Scene s) {
        int a = s.age;
        if (a == 0) sound(s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.5f, 0.5f);
        if (a == 12) {
            ring(s, 0, 2.6f, 12, GREY);
            burst(s, s.x, s.y + 0.2, s.z, n(s, 26), 0.26, GREY, 0.12f, 12);
            sound(s, SoundEvents.GLASS_BREAK, 0.7f, 0.5f);
            sound(s, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.8f, 0.5f);
        }
        if (a == 30) burst(s, s.x, s.y + 0.5, s.z, n(s, 14), 0.18, WHITE, 0.09f, 10);
    }

    private static void drawAnvil(Scene s, double t) {
        if (t >= 31) return;
        double y = t < 12 ? 8.0 * (1 - (t / 12) * (t / 12)) + 0.25 : 0.25;
        // The figure is squashed flat when the anvil lands.
        if (t < 12) {
            quadPrism(s, 0, new double[] {-0.22, 0.22, 0.22, -0.22}, new double[] {0.0, 0.0, 1.3, 1.3}, 0, 0.18, VICTIM);
        } else {
            quadPrism(s, 0, new double[] {-0.9, 0.9, 0.9, -0.9}, new double[] {0.02, 0.02, 0.09, 0.09}, 0, 0.55, VICTIM);
        }
        int iron = tint(s, 0x4A4A55, 0f);
        if (t >= 12) y = 0.1;
        quadPrism(s, 0, new double[] {-0.55, 0.55, 0.45, -0.45}, new double[] {y, y, y + 0.2, y + 0.2}, 0, 0.45, iron);
        quadPrism(s, 0, new double[] {-0.28, 0.28, 0.2, -0.2}, new double[] {y + 0.2, y + 0.2, y + 0.55, y + 0.55}, 0, 0.24, iron);
        quadPrism(s, 0, new double[] {-0.8, 0.6, 0.85, -0.55}, new double[] {y + 0.55, y + 0.55, y + 0.95, y + 0.95}, 0, 0.4, iron);
    }

    private static void dragon(Scene s) {
        int a = s.age;
        if (a == 0 || a == 18) sound(s, SoundEvents.ENDERMAN_TELEPORT, 0.5f, 0.5f);
        if (a == 16) {
            burst(s, s.x, s.cy(), s.z, n(s, 18), 0.2, ORANGE, 0.1f, 12);
            sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.6f);
        }
        if (a == 41) {
            double x = dragonX(a), h = dragonH(a);
            burst(s, s.x + right(s)[0] * x, s.y + h, s.z + right(s)[1] * x, n(s, 24), 0.24, ORANGE, 0.11f, 12);
        }
    }

    private static double dragonX(double t) {
        return (t - 16) * 0.3;
    }

    private static double dragonH(double t) {
        return 1.7 + (t - 16) * (t - 16) * (t < 16 ? 0.025 : 0.007);
    }

    /** The mod's own small blocky dragon. */
    private static void drawDragon(Scene s, double t) {
        if (t >= 41) return;
        double x = dragonX(t), h = dragonH(t);
        int skin = tint(s, 0x3FBF6B, 0f);
        quadPrism(s, x, new double[] {-0.7, 0.5, 0.45, -0.65}, new double[] {h, h + 0.05, h + 0.55, h + 0.45}, 0, 0.28, skin);
        beam(s, x, 0.4, h + 0.4, 0.95, h + 0.85, 0.24, 0, 0.14, skin);
        quadPrism(s, x, new double[] {0.85, 1.45, 1.4, 0.85}, new double[] {h + 0.72, h + 0.78, h + 1.0, h + 1.12}, 0, 0.18, skin);
        beam(s, x, 0.95, h + 1.08, 0.7, h + 1.35, 0.08, 0.12, 0.04, 0xF4E9C8);
        beam(s, x, 0.95, h + 1.08, 0.7, h + 1.35, 0.08, -0.12, 0.04, 0xF4E9C8);
        beam(s, x, 1.15, h + 0.98, 1.24, h + 0.99, 0.07, 0, 0.19, 0xFFE15A);
        beam(s, x, -0.65, h + 0.25, -1.3, h + 0.1, 0.2, 0, 0.12, skin);
        beam(s, x, -1.3, h + 0.1, -1.85, h + 0.3, 0.12, 0, 0.06, skin);
        double flap = Math.sin(t * 0.7) * 0.55;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 4; i++) {
                double out = side * (0.36 + i * 0.28);
                double up = h + 0.45 + flap * (i + 1) * 0.3;
                quadPrism(s, x, new double[] {-0.5 + i * 0.1, 0.3 - i * 0.06, 0.25 - i * 0.06, -0.55 + i * 0.1},
                    new double[] {up, up, up + 0.08, up + 0.08}, out, 0.14, 0xE8743B);
            }
        }
        for (double leg : new double[] {-0.17, 0.17}) {
            beam(s, x, -0.1, h + 0.1, 0.05, h - 0.35, 0.12, leg, 0.07, skin);
        }
        // Carried away in the claws after the swoop.
        if (t >= 16) figure(s, x + 0.05, h - 1.5, Math.sin(t * 0.9) * 0.2);
        else figure(s, 0, 0, 0);
    }

    /** A simple standing figure with swinging arms and legs; {@code base} lifts it above the ground. */
    private static void figure(Scene s, double x, double base, double swing) {
        quadPrism(s, x, new double[] {-0.2, 0.2, 0.2, -0.2}, new double[] {base + 0.55, base + 0.55, base + 1.15, base + 1.15}, 0, 0.17, VICTIM);
        quadPrism(s, x, new double[] {-0.17, 0.17, 0.17, -0.17}, new double[] {base + 1.17, base + 1.17, base + 1.5, base + 1.5}, 0, 0.16, VICTIM);
        for (double side : new double[] {-0.1, 0.1}) {
            double f = side > 0 ? swing : -swing;
            beam(s, x, 0, base + 0.55, f, base + 0.02, 0.15, side, 0.07, VICTIM_LEGS);
            beam(s, x, 0, base + 1.08, -f * 1.6, base + 0.6, 0.11, side * 2.6, 0.055, VICTIM);
        }
    }

    private static final int TYRE = 0x1B1B20, METAL = 0xB9BCC6, DARK = 0x26262D, GOLDEN = 0xD9A62E, PLATE = 0xF1F1F4;
    private static final int JEANS = 0x2E3D63, JACKET = 0x3A3A45, VICTIM = 0xE9E9F0, VICTIM_LEGS = 0x8A93B8;

    /**
     * The mod's own solid low-poly pit bike. Coordinates: along the road (forward is positive), height above
     * the ground and, for the width, distance to the side from the middle plane.
     */
    private static void drawBike(Scene s, double x, double t) {
        int body = tint(s, 0xFF7A1A, 0f);

        for (double wx : new double[] {-0.68, 0.68}) {
            solidWheel(s, x, wx, 0.34, x * 3.0 / Math.max(0.3, s.fx.size), body);
        }

        // Frame, swingarm and engine with cooling fins.
        for (double side : new double[] {-0.1, 0.1}) {
            beam(s, x, -0.68, 0.34, -0.12, 0.45, 0.07, side, 0.025, DARK);
            beam(s, x, -0.12, 0.45, 0.40, 0.86, 0.08, side * 0.8, 0.025, body);
            beam(s, x, -0.12, 0.45, -0.62, 0.74, 0.06, side * 0.8, 0.02, body);
            // Front fork: golden upper tubes, metal lower tubes.
            beam(s, x, 0.68, 0.34, 0.54, 0.69, 0.07, side, 0.028, METAL);
            beam(s, x, 0.54, 0.69, 0.40, 1.04, 0.09, side, 0.035, GOLDEN);
        }
        quadPrism(s, x, new double[] {-0.14, 0.22, 0.24, -0.08}, new double[] {0.30, 0.30, 0.54, 0.56}, 0, 0.14, METAL);
        for (int i = 0; i < 4; i++) {
            beam(s, x, 0.02, 0.55 + i * 0.045, 0.27, 0.58 + i * 0.045, 0.022, 0, 0.12, DARK);
        }

        // Tank with side shrouds, long flat seat and tail.
        quadPrism(s, x, new double[] {-0.10, 0.36, 0.30, -0.10}, new double[] {0.64, 0.72, 0.98, 0.88}, 0, 0.14, body);
        quadPrism(s, x, new double[] {0.08, 0.50, 0.40, 0.04}, new double[] {0.56, 0.84, 0.94, 0.76}, 0.15, 0.025, body);
        quadPrism(s, x, new double[] {0.08, 0.50, 0.40, 0.04}, new double[] {0.56, 0.84, 0.94, 0.76}, -0.15, 0.025, body);
        quadPrism(s, x, new double[] {-0.72, -0.06, -0.08, -0.74}, new double[] {0.78, 0.80, 0.89, 0.86}, 0, 0.10, DARK);
        quadPrism(s, x, new double[] {-1.08, -0.68, -0.70, -1.06}, new double[] {0.80, 0.72, 0.86, 0.87}, 0, 0.11, body);
        quadPrism(s, x, new double[] {-0.58, -0.20, -0.26, -0.62}, new double[] {0.58, 0.60, 0.74, 0.74}, 0.13, 0.015, PLATE);
        quadPrism(s, x, new double[] {-0.58, -0.20, -0.26, -0.62}, new double[] {0.58, 0.60, 0.74, 0.74}, -0.13, 0.015, PLATE);

        // Front mudguard, number plate, handlebar, grips and exhaust.
        beam(s, x, 0.48, 0.72, 0.74, 0.78, 0.045, 0, 0.11, body);
        beam(s, x, 0.74, 0.78, 1.04, 0.68, 0.04, 0, 0.09, body);
        quadPrism(s, x, new double[] {0.47, 0.55, 0.48, 0.40}, new double[] {0.88, 0.90, 1.10, 1.08}, 0, 0.11, PLATE);
        quadPrism(s, x, new double[] {0.32, 0.40, 0.40, 0.32}, new double[] {1.12, 1.12, 1.18, 1.18}, 0, 0.36, DARK);
        beam(s, x, 0.14, 0.36, -0.40, 0.42, 0.07, 0.17, 0.035, METAL);
        beam(s, x, -0.40, 0.42, -0.98, 0.60, 0.11, 0.17, 0.055, DARK);
        beam(s, x, -0.04, 0.30, 0.10, 0.30, 0.04, 0, 0.26, METAL);

        // Rider: boots, bent legs, leaning body, arms to the grips and a helmet with a visor.
        for (double side : new double[] {-0.19, 0.19}) {
            beam(s, x, 0.04, 0.33, 0.18, 0.33, 0.09, side, 0.07, DARK);
            beam(s, x, 0.08, 0.38, 0.14, 0.78, 0.13, side, 0.07, JEANS);
            beam(s, x, 0.14, 0.80, -0.30, 0.94, 0.16, side * 0.8, 0.08, JEANS);
            beam(s, x, -0.14, 1.34, 0.12, 1.17, 0.10, side * 1.35, 0.05, JACKET);
            beam(s, x, 0.12, 1.17, 0.35, 1.15, 0.09, side * 1.55, 0.045, JACKET);
        }
        beam(s, x, -0.30, 0.94, -0.10, 1.40, 0.24, 0, 0.19, JACKET);
        quadPrism(s, x, new double[] {-0.20, 0.08, 0.04, -0.20}, new double[] {1.48, 1.50, 1.76, 1.78}, 0, 0.15, body);
        quadPrism(s, x, new double[] {0.07, 0.11, 0.08, 0.04}, new double[] {1.56, 1.57, 1.68, 1.68}, 0, 0.13, DARK);

        // After the hit the victim lies across the front of the bike, arms and legs waving.
        if (t >= BIKE_HIT) {
            double flap = Math.sin(t * 1.3) * 0.14;
            beam(s, x, 0.62, 1.12, 1.18, 1.24, 0.24, 0, 0.18, VICTIM);
            quadPrism(s, x, new double[] {1.22, 1.52, 1.48, 1.18}, new double[] {1.14, 1.22, 1.52, 1.44}, 0, 0.15, VICTIM);
            for (double side : new double[] {-0.23, 0.23}) {
                double f = side > 0 ? flap : -flap;
                beam(s, x, 1.08, 1.22, 1.22 + f, 1.72, 0.09, side, 0.05, VICTIM);
                beam(s, x, 0.64, 1.12, 1.04 + f, 0.86, 0.12, side * 0.6, 0.065, VICTIM_LEGS);
                beam(s, x, 1.04 + f, 0.86, 1.28 - f, 0.62, 0.10, side * 0.6, 0.055, VICTIM_LEGS);
            }
        }
    }

    /** Knobby tyre, coloured rim, spinning spokes and a hub. */
    private static void solidWheel(Scene s, double x, double centre, double height, double spin, int rim) {
        int parts = 14;
        for (int i = 0; i < parts; i++) {
            double a = spin + Math.PI * 2 * i / parts, b = spin + Math.PI * 2 * (i + 1) / parts;
            ringPiece(s, x, centre, height, a, b, 0.24, 0.34, 0.085, TYRE);
            ringPiece(s, x, centre, height, a, b, 0.205, 0.24, 0.05, rim);
        }
        for (int i = 0; i < 6; i++) {
            double a = spin + Math.PI * i / 3;
            beam(s, x, centre, height, centre + Math.cos(a) * 0.21, height + Math.sin(a) * 0.21, 0.018, 0, 0.012, METAL);
        }
        beam(s, x, centre - 0.05, height, centre + 0.05, height, 0.10, 0, 0.12, METAL);
    }

    private static void ringPiece(Scene s, double x, double centre, double height, double a, double b,
                                  double in, double out, double half, int color) {
        quadPrism(s, x,
            new double[] {centre + Math.cos(a) * in, centre + Math.cos(a) * out, centre + Math.cos(b) * out, centre + Math.cos(b) * in},
            new double[] {height + Math.sin(a) * in, height + Math.sin(a) * out, height + Math.sin(b) * out, height + Math.sin(b) * in},
            0, half, color);
    }

    /** A bar from one side-view point to another with the given thickness and half width. */
    private static void beam(Scene s, double x, double a0, double h0, double a1, double h1, double thick,
                             double side, double half, int color) {
        double da = a1 - a0, dh = h1 - h0;
        double len = Math.max(1.0e-4, Math.sqrt(da * da + dh * dh));
        double na = -dh / len * thick / 2, nh = da / len * thick / 2;
        quadPrism(s, x, new double[] {a0 + na, a1 + na, a1 - na, a0 - na},
            new double[] {h0 + nh, h1 + nh, h1 - nh, h0 - nh}, side, half, color);
    }

    /** A solid made by giving a four-cornered side outline a width. */
    private static void quadPrism(Scene s, double x, double[] along, double[] up, double side, double half, int color) {
        Vec3[] near = new Vec3[4], far = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            near[i] = point(s, x + along[i] * s.fx.size, up[i] * s.fx.size, (side + half) * s.fx.size);
            far[i] = point(s, x + along[i] * s.fx.size, up[i] * s.fx.size, (side - half) * s.fx.size);
        }
        // Fixed shades per face give the flat colours some volume.
        face(near[0], near[1], near[2], near[3], color, 1.0f);
        face(far[0], far[1], far[2], far[3], color, 0.82f);
        float[] shade = {1.12f, 0.9f, 0.55f, 0.72f};
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) % 4;
            face(near[i], near[n], far[n], far[i], color, shade[i]);
        }
    }

    private static Vec3 point(Scene s, double along, double up, double side) {
        double[] r = right(s);
        double fx = Math.cos(s.facing), fz = Math.sin(s.facing);
        return new Vec3(s.x + r[0] * along + fx * side, s.y + up, s.z + r[1] * along + fz * side);
    }

    /** Drawn with both windings so that the face is visible whichever way it is culled. */
    private static void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float shade) {
        GizmoStyle style = GizmoStyle.fill(0xFF000000 | Palette.scale(color, shade));
        Gizmos.rect(a, b, c, d, style);
        Gizmos.rect(d, c, b, a, style);
    }

    // ---------------------------------------------------------------- helpers

    /** Evenly spaced glowing dots on a straight segment. */
    private static void line(Scene s, double x0, double y0, double z0, double x1, double y1, double z1, int points,
                             int rgb, float size, int life) {
        for (int i = 0; i < points; i++) {
            double f = (double) i / points;
            glow(s, Shape.GLOW, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, z0 + (z1 - z0) * f, 0, 0, 0,
                rgb, (float) f * 0.2f, size, life, 1f);
        }
    }

    /** Like {@link #burst} but with one fixed sprite. */
    private static void sprites(Scene s, Shape shape, double x, double y, double z, int count, double speed, int rgb,
                                float size, int life) {
        for (int i = 0; i < count; i++) {
            double[] d = Fx.sphere(s.level.random);
            double v = speed * (0.5 + 0.5 * s.level.random.nextDouble());
            glow(s, shape, x, y, z, d[0] * v, d[1] * v, d[2] * v, rgb, (float) i / Math.max(1, count), size,
                life + s.level.random.nextInt(6), 1f);
        }
    }

    private static void explode(Scene s, float scale, boolean fire) {
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.4f * scale, 6, 0.9f);
        glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, ORANGE, 0.05f, 0.9f * scale, 9, 0.8f);
        ring(s, 0, 1.6f * scale, 10, ORANGE);
        ring(s, 0, 2.4f * scale, 14, YELLOW);
        ring(s, 0, 3.2f * scale, 18, EMBER);
        burst(s, cx, cy, cz, n(s, 36), 0.34 * scale, ORANGE, 0.11f, 18);
        burst(s, cx, cy, cz, n(s, 16), 0.2 * scale, YELLOW, 0.08f, 16);
        s.level.addParticle(ParticleTypes.EXPLOSION, cx, cy, cz, 0, 0, 0);
        if (fire) {
            for (int i = 0; i < n(s, 8); i++) {
                s.level.addParticle(ParticleTypes.FLAME, cx + (r.nextDouble() - 0.5), s.y + 0.1, cz + (r.nextDouble() - 0.5),
                    (r.nextDouble() - 0.5) * 0.2, 0.05 + r.nextDouble() * 0.1, (r.nextDouble() - 0.5) * 0.2);
            }
        }
        for (int i = 0; i < n(s, 6); i++) {
            s.level.addParticle(ParticleTypes.LARGE_SMOKE, cx + (r.nextDouble() - 0.5), cy, cz + (r.nextDouble() - 0.5),
                0, 0.06 + r.nextDouble() * 0.05, 0);
        }
        sound(s, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.7f);
    }

    private static void embers(Scene s, int count) {
        RandomSource r = s.level.random;
        for (int i = 0; i < n(s, count); i++) {
            glow(s, Shape.GLOW, s.x + (r.nextDouble() - 0.5), s.y + 0.2, s.z + (r.nextDouble() - 0.5),
                (r.nextDouble() - 0.5) * 0.04, 0.08 + r.nextDouble() * 0.06, (r.nextDouble() - 0.5) * 0.04,
                ORANGE, 0.1f, 0.08f, 14, 0.9f);
        }
    }

    /** Stars and sparkles flying out of a point in every direction. */
    private static void burst(Scene s, double cx, double cy, double cz, int count, double speed, int rgb, float sz, int life) {
        RandomSource r = s.level.random;
        for (int i = 0; i < count; i++) {
            double th = r.nextDouble() * Math.PI * 2.0;
            double cp = r.nextDouble() * 2.0 - 1.0;
            double sp = Math.sqrt(1.0 - cp * cp);
            double v = speed * (0.5 + 0.5 * r.nextDouble());
            glow(s, i % 2 == 0 ? Shape.STAR : Shape.SPARKLE, cx, cy, cz,
                Math.cos(th) * sp * v, cp * v, Math.sin(th) * sp * v, rgb, (float) i / Math.max(1, count), sz, life + r.nextInt(6), 1f);
        }
    }

    /** Flat ring on the ground; {@code dy} lifts it above the feet. */
    private static void ring(Scene s, double dy, float radius, int life, int rgb) {
        // A tiny height offset per radius keeps overlapping rings from z-fighting.
        GlowParticle.spawn(s.level, Shape.RING, s.x, s.y + 0.04 + dy + radius * 0.01, s.z, 0, 0, 0,
            tint(s, rgb, radius * 0.1f), radius * (0.7f + 0.3f * VisualsConfig.get().particleSize) * (0.6f + 0.4f * s.fx.size),
            Math.max(2, Math.round(life * s.fx.duration)), 1f);
    }

    private static void glow(Scene s, Shape shape, double x, double y, double z, double vx, double vy, double vz,
                             int rgb, float offset, float size, int life, float alpha) {
        GlowParticle.spawn(s.level, shape, x, y, z, vx, vy, vz, tint(s, rgb, offset),
            size * s.fx.size, Math.max(2, Math.round(life * s.fx.duration)), alpha);
    }

    private static int tint(Scene s, int natural, float offset) {
        return Palette.pick(s.fx.source, s.fx.color, natural, s.level.getGameTime(), offset);
    }

    private static int n(Scene s, int base) {
        return Math.max(1, Fx.count(base, s.fx.count));
    }

    private static void sound(Scene s, SoundEvent event, float volume, float pitch) {
        if (!VisualsConfig.get().killSound) return;
        s.level.playLocalSound(s.x, s.cy(), s.z, event, SoundSource.PLAYERS, volume, pitch, false);
    }
}
