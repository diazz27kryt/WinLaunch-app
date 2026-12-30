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
    /** The dive and the blast, recorded from the left and from the right (assets of the Pulse Kill Effect mod). */
    private static final SoundEvent SHAHED_LEFT = SoundEvent.createVariableRangeEvent(
        Identifier.fromNamespaceAndPath("winvisuals", "shahed_left"));
    private static final SoundEvent SHAHED_RIGHT = SoundEvent.createVariableRangeEvent(
        Identifier.fromNamespaceAndPath("winvisuals", "shahed_right"));

    private static SoundEvent own(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("winvisuals", name));
    }

    private static final SoundEvent BOOM = own("kill_boom");
    private static final SoundEvent SEAL = own("kill_seal");
    private static final SoundEvent SHATTER = own("kill_shatter");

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
            case SHAHED: return 220;
            case FREEZE: return 42;
            case SINGULARITY: return 48;
            case DUEL: return 30;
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
            case UFO: return 56;
            case ANVIL: return 34;
            case DRAGON: return 44;
            case SHOCKWAVE: return 30;
            case BURN: return 56;
            case PRISON: return 52;
            case KNEEL: return 50;
            case KNOCKOUT: return 48;
            case THROW: return 44;
            case TELEKINESIS: return 56;
            case EXPLOSION:
            default: return 40;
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
            case SHOCKWAVE -> shockwave(s);
            case BURN -> burn(s);
            case PRISON -> prison(s);
            case KNEEL -> kneel(s);
            case KNOCKOUT -> knockout(s);
            case THROW -> thrown(s);
            case TELEKINESIS -> telekinesis(s);
            default -> explosion(s);
        }
    }

    // ------------------------------------------------------------------ modes

    /** A loitering drone dives from above the player onto the victim and blows up. */
    // ============================================================ shared helpers for the reworked scenes

    private static double clamp01(double v) {
        return v < 0 ? 0 : Math.min(1, v);
    }

    private static double easeOut(double v) {
        v = clamp01(v);
        return 1 - (1 - v) * (1 - v) * (1 - v);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private static int argb(int rgb, double alpha) {
        return ((int) (clamp01(alpha) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static Vec3 pt(Scene s, double dx, double dy, double dz) {
        return new Vec3(s.x + dx, s.y + dy, s.z + dz);
    }

    private static void tri(Vec3 a, Vec3 b, Vec3 c, int color, float shade) {
        face(a, b, c, c, color, shade);
    }

    private static void gline(Vec3 a, Vec3 b, int rgb, double alpha, float width) {
        Gizmos.line(a, b, argb(rgb, alpha), width);
    }

    /** Glowing shard that falls under gravity. */
    private static void shard(Scene s, double x, double y, double z, double vx, double vy, double vz, int rgb, float size, int life, float gravity) {
        GlowParticle.spawn(s.level, Shape.CRYSTAL, x, y, z, vx, vy, vz, tint(s, rgb, (float) frac(x * 3.1 + z)),
            size * s.fx.size, Math.max(2, Math.round(life * s.fx.duration)), 1f, gravity, 0.92f, 1.8f);
    }

    /** Low-poly sphere made of flat shaded quads. */
    private static void sphere(Scene s, double cx, double cy, double cz, double r, int color, int lat, int lon) {
        if (r <= 0.006) return;
        Vec3[][] g = new Vec3[lat + 1][lon + 1];
        for (int i = 0; i <= lat; i++) {
            double ph = Math.PI * i / lat;
            double y = Math.cos(ph) * r, rr = Math.sin(ph) * r;
            for (int j = 0; j <= lon; j++) {
                double th = Math.PI * 2 * j / lon;
                g[i][j] = new Vec3(cx + Math.cos(th) * rr, cy + y, cz + Math.sin(th) * rr);
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                float shade = 0.5f + 0.5f * (float) (0.5 + 0.5 * Math.cos(Math.PI * (i + 0.5) / lat)) + ((i + j) % 2 == 0 ? 0.08f : 0f);
                face(g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j], color, shade);
            }
        }
    }

    // ============================================================ Shahed: loitering munition, uses the supplied 3D model

    /** The drone dives for 1.9 s, the fire burns until 4.2 s and the aftermath lasts until about 10.9 s. */
    private static final int SH_ALARM = 0, SH_IMPACT = 38, SH_FIRE_END = 84, SH_END = 218;
    private static float[] shV;
    private static int[] shF, shC;
    private static boolean shTried;

    /** Loads the decimated model (assets/winvisuals/models/shahed.bin: floats for vertices, then triangles with a baked colour). */
    private static void loadShahed() {
        if (shTried) return;
        shTried = true;
        try (java.io.InputStream in = KillEffects.class.getResourceAsStream("/assets/winvisuals/models/shahed.bin")) {
            if (in == null) return;
            java.io.DataInputStream d = new java.io.DataInputStream(new java.io.BufferedInputStream(in));
            int nv = d.readInt(), nf = d.readInt();
            float[] v = new float[nv * 3];
            for (int i = 0; i < v.length; i++) v[i] = d.readFloat();
            int[] f = new int[nf * 3], c = new int[nf];
            for (int i = 0; i < nf; i++) {
                f[i * 3] = d.readUnsignedShort();
                f[i * 3 + 1] = d.readUnsignedShort();
                f[i * 3 + 2] = d.readUnsignedShort();
                c[i] = (d.readUnsignedByte() << 16) | (d.readUnsignedByte() << 8) | d.readUnsignedByte();
            }
            shV = v;
            shF = f;
            shC = c;
        } catch (java.io.IOException | RuntimeException e) {
            shV = null;
        }
    }

    /** Offset of the drone from the victim's centre: a long curved approach that steepens into a dive. */
    private static double[] shahedOffset(Scene s, double t) {
        double u = clamp01(t / SH_IMPACT);
        double dist = 64.0 * Math.pow(1.0 - u, 1.7);
        double ang = s.facing + 0.9 + 0.8 * (1.0 - u) * (1.0 - u);
        double height = 40.0 * Math.pow(1.0 - u, 1.35);
        return new double[] {Math.cos(ang) * dist, height, Math.sin(ang) * dist};
    }

    /** One puff of the explosion atlas: row 0 light smoke, 1 fire, 2 dark smoke, 3 glow. Keeps the sprite's own colours. */
    private static void blast(Scene s, int row, double x, double y, double z, double vx, double vy, double vz,
                              float size, int life, float alpha, float gravity) {
        RandomSource r = s.level.random;
        GlowParticle.spawn(s.level, Shape.BLAST, "blast_r" + row + "c" + r.nextInt(4), x, y, z, vx, vy, vz, 0xFFFFFF,
            size * s.fx.size, Math.max(2, Math.round(life * s.fx.duration)), alpha, gravity, 0.93f, 1.6f);
    }

    private static void shahed(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a == 0) {
            // The two recordings of the mod are the same dive heard from the left or from the right.
            boolean left = Math.sin(s.facing + 0.9) > 0;
            sound(s, left ? SHAHED_LEFT : SHAHED_RIGHT, 1.2f, 1f);
        }

        if (a < SH_IMPACT) {
            // Flight: orange exhaust and a long grey trail along the path.
            double[] o0 = shahedOffset(s, a - 1), o1 = shahedOffset(s, a);
            double[] d = {o1[0] - o0[0], o1[1] - o0[1], o1[2] - o0[2]};
            for (int k = 0; k < 3; k++) {
                double f = k / 3.0;
                double px = cx + o0[0] + d[0] * f, py = cy + o0[1] + d[1] * f, pz = cz + o0[2] + d[2] * f;
                glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, ORANGE, 0.05f, 0.5f, 3, 0.95f);
                glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, YELLOW, 0.05f, 0.22f, 2, 1f);
            }
            if (a % 2 == 0) {
                blast(s, 0, cx + o1[0], cy + o1[1], cz + o1[2], 0, 0.004, 0, 1.1f + 0.02f * (float) Math.sqrt(o1[0] * o1[0] + o1[2] * o1[2]), 38, 0.55f, 0f);
            }
        } else if (a == SH_IMPACT) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 5.5f, 5, 1f);
            ring(s, 0, 6.5f, 16, ORANGE);
            ring(s, 0, 4.0f, 12, YELLOW);
            // fireball
            for (int i = 0; i < n(s, 36); i++) {
                double[] d = Fx.sphere(r);
                blast(s, 1, cx + d[0] * 0.8, cy + Math.abs(d[1]) * 0.8, cz + d[2] * 0.8,
                    d[0] * 0.06, 0.03 + Math.abs(d[1]) * 0.09, d[2] * 0.06, 2.0f + r.nextFloat() * 1.2f, 26 + r.nextInt(14), 0.95f, -0.004f);
            }
            for (int i = 0; i < n(s, 12); i++) {
                blast(s, 3, cx + (r.nextDouble() - 0.5), cy + r.nextDouble() * 0.8, cz + (r.nextDouble() - 0.5), 0, 0.02, 0, 3.6f, 10, 0.85f, 0f);
            }
            // dark smoke column, the rest follows over the next ticks
            for (int i = 0; i < n(s, 20); i++) {
                blast(s, 2, cx + (r.nextDouble() - 0.5) * 1.2, s.y + 0.4 + r.nextDouble(), cz + (r.nextDouble() - 0.5) * 1.2,
                    (r.nextDouble() - 0.5) * 0.04, 0.05 + r.nextDouble() * 0.05, (r.nextDouble() - 0.5) * 0.04, 2.2f + r.nextFloat(), 80 + r.nextInt(30), 0.8f, -0.001f);
            }
            // dark metal debris and embers
            for (int i = 0; i < n(s, 60); i++) {
                double[] d = Fx.sphere(r);
                double v = 0.2 + r.nextDouble() * 0.35;
                GlowParticle.spawn(s.level, Shape.CUBE, cx, cy, cz, d[0] * v, Math.abs(d[1]) * v + 0.1, d[2] * v,
                    i % 3 == 0 ? 0x5A5A60 : 0x26262A, (0.09f + r.nextFloat() * 0.1f) * s.fx.size, Math.round((40 + r.nextInt(25)) * s.fx.duration), 1f, 0.06f, 0.95f, 1.8f);
            }
            for (int i = 0; i < n(s, 90); i++) {
                double[] d = Fx.sphere(r);
                double v = 0.12 + r.nextDouble() * 0.3;
                glow(s, Shape.GLOW, cx, cy, cz, d[0] * v, Math.abs(d[1]) * v + 0.05, d[2] * v, ORANGE, 0.1f, 0.07f, 40 + r.nextInt(30), 0.95f);
            }
            // burnt ground
            GlowParticle.spawn(s.level, Shape.SCORCH, s.x, s.y + 0.03, s.z, 0, 0, 0, 0x0A0A0C, 2.8f * s.fx.size,
                Math.max(2, Math.round((SH_END - SH_IMPACT) * s.fx.duration)), 0.75f, 0f, 1f, 3f);
            GlowParticle.spawn(s.level, Shape.SCORCH, s.x, s.y + 0.032, s.z, 0, 0, 0, 0x000000, 1.5f * s.fx.size,
                Math.max(2, Math.round((SH_END - SH_IMPACT) * s.fx.duration)), 0.85f, 0f, 1f, 3f);
        } else {
            int t = a - SH_IMPACT;
            if (a < SH_FIRE_END) {
                double k = 1.0 - (double) t / (SH_FIRE_END - SH_IMPACT);
                if (true) {
                    blast(s, 1, cx + (r.nextDouble() - 0.5) * 2.2, s.y + 0.2 + r.nextDouble() * 0.5, cz + (r.nextDouble() - 0.5) * 2.2,
                        0, 0.03 + r.nextDouble() * 0.03, 0, (float) (0.9 + 1.2 * k), 16 + r.nextInt(8), 0.85f, -0.003f);
                }
                if (t % 2 == 0) {
                    blast(s, 2, cx + (r.nextDouble() - 0.5) * 1.6, s.y + 0.6, cz + (r.nextDouble() - 0.5) * 1.6,
                        (r.nextDouble() - 0.5) * 0.02, 0.06, (r.nextDouble() - 0.5) * 0.02, (float) (1.4 + 1.2 * k), 70, 0.7f, -0.001f);
                }
                if (t % 4 == 1) embers(s, 3);
            } else if (a % 3 == 0 && a < SH_END - 30) {
                double k = 1.0 - (double) (a - SH_FIRE_END) / (SH_END - SH_FIRE_END);
                blast(s, 2, cx + (r.nextDouble() - 0.5), s.y + 0.4, cz + (r.nextDouble() - 0.5),
                    (r.nextDouble() - 0.5) * 0.01, 0.045, (r.nextDouble() - 0.5) * 0.01, (float) (1.0 + 0.6 * k), 60, (float) (0.25 + 0.4 * k), -0.0005f);
                if (r.nextInt(3) == 0) embers(s, 1);
            }
        }
    }

    private static void drawShahed(Scene s, double t) {
        if (t < SH_ALARM || t >= SH_IMPACT) return;
        loadShahed();
        if (shV == null) return;
        double[] o = shahedOffset(s, t);
        double len = Math.sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]);
        if (len < 1.0e-3) return;
        // The nose looks along the flight line, towards the victim.
        double fx = -o[0] / len, fy = -o[1] / len, fz = -o[2] / len;
        // right = fwd x up, then up' = right x fwd.
        double rx = -fz, ry = 0, rz = fx;
        double rl = Math.sqrt(rx * rx + rz * rz);
        rx /= rl;
        rz /= rl;
        double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
        double roll = Math.sin(t * 0.8) * 0.07, cr = Math.cos(roll), sr = Math.sin(roll);
        double ax = rx * cr + ux * sr, ay = ry * cr + uy * sr, az = rz * cr + uz * sr;
        double bx = ux * cr - rx * sr, by = uy * cr - ry * sr, bz = uz * cr - rz * sr;
        double scale = 3.0 * s.fx.size;
        double px = o[0], py = s.h * 0.5 + o[1], pz = o[2];
        int nv = shV.length / 3;
        Vec3[] w = new Vec3[nv];
        for (int i = 0; i < nv; i++) {
            double x = shV[i * 3], y = shV[i * 3 + 1], z = -shV[i * 3 + 2];
            w[i] = pt(s, px + (ax * x + bx * y + fx * z) * scale, py + (ay * x + by * y + fy * z) * scale, pz + (az * x + bz * y + fz * z) * scale);
        }
        for (int i = 0; i < shC.length; i++) {
            tri(w[shF[i * 3]], w[shF[i * 3 + 1]], w[shF[i * 3 + 2]], shC[i], 1f);
        }
    }

    // ============================================================ Freeze: ice crystals grow, the shell holds, then shatters

    private static final int FZ_SHATTER = 27;

    private static void freeze(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a == 0) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, FROST, 0f, 1.5f, 5, 0.7f);
            ring(s, 0, 2.0f, 16, ICE);
            sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.7f);
        }
        if (a <= 14) {
            // Frost creeps across the ground and cold dust rises in a spiral.
            if (a % 3 == 0) ring(s, 0.01 * a, 0.5f + a * 0.12f, 12, a % 2 == 0 ? ICE : FROST);
            for (int k = 0; k < n(s, 2); k++) {
                double ang = a * 0.6 + k * Math.PI;
                double rad = 0.9 - a * 0.03;
                glow(s, Shape.SPARKLE, cx + Math.cos(ang) * rad, s.y + 0.1 + a * 0.12, cz + Math.sin(ang) * rad, 0, 0.03, 0, FROST, 0.1f, 0.09f, 12, 1f);
            }
        }
        if (a >= 4 && a < FZ_SHATTER && a % 2 == 0) {
            // Cold glow that pulses inside the shell.
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, ICE, 0f, 0.9f + 0.1f * (float) Math.sin(a * 0.7), 3, 0.22f);
            double ang = r.nextDouble() * Math.PI * 2;
            glow(s, Shape.STAR, cx + Math.cos(ang) * 0.6, s.y + r.nextDouble() * s.h, cz + Math.sin(ang) * 0.6, 0, 0.01, 0, WHITE, 0.1f, 0.08f, 8, 1f);
        }
        if (a == FZ_SHATTER - 3) sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.6f);
        if (a == FZ_SHATTER) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.5f, 5, 0.9f);
            ring(s, 0, 3.0f, 14, ICE);
            ring(s, 0, 1.8f, 10, WHITE);
            burst(s, cx, cy, cz, n(s, 24), 0.28, ICE, 0.1f, 18);
            for (int i = 0; i < n(s, 16); i++) {
                double ang = r.nextDouble() * Math.PI * 2, sp = 0.08 + r.nextDouble() * 0.2;
                shard(s, cx + Math.cos(ang) * 0.4, s.y + r.nextDouble() * s.h, cz + Math.sin(ang) * 0.4,
                    Math.cos(ang) * sp, 0.08 + r.nextDouble() * 0.16, Math.sin(ang) * sp, i % 3 == 0 ? WHITE : ICE, 0.13f, 28, 0.045f);
            }
            sound(s, SoundEvents.GLASS_BREAK, 1f, 0.9f);
        }
        if (a > FZ_SHATTER && a % 2 == 0) {
            // The remains melt away as cold mist and snow.
            s.level.addParticle(ParticleTypes.SNOWFLAKE, cx + (r.nextDouble() - 0.5) * 1.6, s.y + r.nextDouble() * s.h,
                cz + (r.nextDouble() - 0.5) * 1.6, 0, 0.02, 0);
            glow(s, Shape.GLOW, cx + (r.nextDouble() - 0.5) * 1.4, s.y + 0.1 + r.nextDouble() * 0.6, cz + (r.nextDouble() - 0.5) * 1.4,
                0, 0.03, 0, FROST, 0.05f, 0.35f, 14, 0.25f);
        }
    }

    private static void spike(Scene s, double cx, double cz, double w, double hh, double lx, double lz, int color) {
        Vec3[] b = new Vec3[4], m = new Vec3[4];
        double[][] c = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int j = 0; j < 4; j++) {
            b[j] = pt(s, cx + c[j][0] * w, 0, cz + c[j][1] * w);
            m[j] = pt(s, cx + lx * 0.55 + c[j][0] * w * 0.9, hh * 0.55, cz + lz * 0.55 + c[j][1] * w * 0.9);
        }
        Vec3 apex = pt(s, cx + lx, hh, cz + lz);
        float[] shade = {1.1f, 0.85f, 0.6f, 0.78f};
        for (int j = 0; j < 4; j++) {
            int k = (j + 1) % 4;
            face(b[j], b[k], m[k], m[j], color, shade[j]);
            tri(m[j], m[k], apex, color, shade[j] * 1.08f);
        }
    }

    private static void drawFreeze(Scene s, double t) {
        if (t < 2 || t >= FZ_SHATTER) return;
        double k = s.fx.size;
        double hs = Math.max(0.8, s.h / 1.8);
        for (int i = 0; i < 11; i++) {
            double g = easeOut((t - 2 - i * 0.45) / 8.0);
            if (g <= 0) continue;
            double ang = i * 2.39996;
            double rad = (0.38 + 0.38 * frac(i * 0.618)) * k;
            double hh = (0.55 + 1.05 * frac(i * 0.7548 + 0.2)) * hs * g * k;
            double w = (0.1 + 0.08 * frac(i * 0.37)) * k * (0.6 + 0.4 * g);
            double lean = 0.16 * hh;
            int col = tint(s, i % 2 == 0 ? ICE : FROST, i * 0.07f);
            spike(s, Math.cos(ang) * rad, Math.sin(ang) * rad, w, hh, Math.cos(ang) * lean, Math.sin(ang) * lean, col);
        }
        // Ice shell: a hexagonal cage that closes from the ground upwards.
        double q = clamp01((t - 6) / 11.0) * s.h * k;
        if (q > 0.02) {
            double R = 0.62 * k;
            double flick = 0.55 + 0.25 * Math.sin(t * 0.9);
            for (int j = 0; j < 6; j++) {
                double a0 = j * Math.PI / 3, a1 = (j + 1) * Math.PI / 3;
                gline(pt(s, Math.cos(a0) * R, 0, Math.sin(a0) * R), pt(s, Math.cos(a0) * R, q, Math.sin(a0) * R), FROST, flick, 3f);
                for (int ring = 0; ring <= 3; ring++) {
                    double y = ring * s.h * k / 3;
                    if (y > q) break;
                    gline(pt(s, Math.cos(a0) * R, y, Math.sin(a0) * R), pt(s, Math.cos(a1) * R, y, Math.sin(a1) * R), ICE, flick, 3f);
                }
            }
        }
    }

    // ============================================================ Singularity: core, accretion ring, lensing, collapse

    private static final int SG_COLLAPSE = 36;

    private static double coreRadius(double t) {
        if (t < 6) return 0.04 + 0.16 * (t / 6);
        if (t < 30) return 0.2 + 0.16 * easeOut((t - 6) / 10) + 0.025 * Math.sin(t * 1.3);
        if (t < SG_COLLAPSE) return 0.36 * (1 - Math.pow((t - 30) / 6.0, 2)) + 0.02;
        return 0;
    }

    private static double ringRadius(double t) {
        if (t < 8) return 0;
        if (t < 14) return 1.7 * easeOut((t - 8) / 6.0);
        if (t < 28) return 1.7;
        return 1.7 * Math.max(0, 1 - (t - 28) / 8.0);
    }

    /** A point of the tilted, precessing accretion ring. */
    private static Vec3 ringPoint(Scene s, double cy, double radius, double th, double t) {
        double tilt = 0.5 + 0.18 * Math.sin(t * 0.1), spin = t * 0.08;
        double x = radius * Math.cos(th), z = radius * Math.sin(th);
        double y1 = -z * Math.sin(tilt), z1 = z * Math.cos(tilt);
        double x2 = x * Math.cos(spin) + z1 * Math.sin(spin), z2 = -x * Math.sin(spin) + z1 * Math.cos(spin);
        return new Vec3(s.x + x2, cy + y1, s.z + z2);
    }

    private static void singularity(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a == 0) sound(s, SoundEvents.BEACON_DEACTIVATE, 0.9f, 0.5f);
        if (a < SG_COLLAPSE) {
            double cr = coreRadius(a);
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, VIOLET, 0f, (float) (0.5 + cr * 1.8), 3, 0.32f);
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, (float) (0.12 + cr * 0.5), 3, 0.5f);
            // Matter spirals inwards from three arms; they tighten as the ring collapses.
            if (a >= 3) {
                for (int arm = 0; arm < 3; arm++) {
                    double ang = a * 0.5 + arm * 2.094;
                    double rad = Math.max(0.2, (a < 28 ? 2.6 - a * 0.05 : 1.2 * (1 - (a - 28) / 8.0)) + 0.1 * arm);
                    glow(s, Shape.STAR, cx + Math.cos(ang) * rad, cy + Math.sin(a * 0.3 + arm) * 0.25, cz + Math.sin(ang) * rad,
                        0, 0, 0, VIOLET, 0.07f * arm, 0.09f, 6, 1f);
                }
            }
            // Accretion disc: bright points orbit faster the closer they are.
            double rr = ringRadius(a);
            if (rr > 0.1) {
                for (int k = 0; k < n(s, 6); k++) {
                    double rad = rr * (0.5 + 0.5 * frac(k * 0.37 + a * 0.05));
                    double th = a * (0.55 / (0.4 + rad)) + k * Math.PI * 2 / 6;
                    Vec3 p = ringPoint(s, cy, rad, th, a);
                    glow(s, k % 2 == 0 ? Shape.SPARKLE : Shape.GLOW, p.x, p.y, p.z, 0, 0, 0, k % 3 == 0 ? WHITE : VIOLET, 0.1f, 0.08f, 4, 0.95f);
                }
            }
            // Gravity pulls dust in from far away.
            for (int i = 0; i < n(s, 2); i++) {
                double th = r.nextDouble() * Math.PI * 2, cp = r.nextDouble() * 2 - 1, sp = Math.sqrt(1 - cp * cp);
                double dx = Math.cos(th) * sp, dy = cp, dz = Math.sin(th) * sp;
                glow(s, Shape.SPARKLE, cx + dx * 2.8, cy + dy * 2.8, cz + dz * 2.8, -dx * 0.28, -dy * 0.28, -dz * 0.28, VIOLET, 0.12f, 0.08f, 9, 1f);
            }
            // Polar jets once the disc is spinning.
            if (a >= 12 && a < 30) {
                glow(s, Shape.GLOW, cx, cy, cz, 0, 0.3, 0, WHITE, 0f, 0.1f, 8, 0.8f);
                glow(s, Shape.GLOW, cx, cy, cz, 0, -0.3, 0, VIOLET, 0f, 0.1f, 8, 0.8f);
            }
        }
        if (a == SG_COLLAPSE) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.8f, 6, 0.95f);
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, VIOLET, 0.1f, 1.1f, 10, 0.7f);
            ring(s, 0, 3.0f, 12, VIOLET);
            ring(s, 0, 4.5f, 16, WHITE);
            ring(s, 0, 6.0f, 20, VIOLET);
            burst(s, cx, cy, cz, n(s, 40), 0.5, VIOLET, 0.1f, 18);
            burst(s, cx, cy, cz, n(s, 14), 0.3, WHITE, 0.08f, 16);
            sound(s, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
        }
        if (a > SG_COLLAPSE && a % 2 == 0) {
            // Afterglow dissolves slowly.
            glow(s, Shape.SPARKLE, cx + (r.nextDouble() - 0.5) * 1.4, cy + (r.nextDouble() - 0.5) * 1.4, cz + (r.nextDouble() - 0.5) * 1.4,
                0, 0.02, 0, VIOLET, 0.1f, 0.09f, 14, 0.9f);
        }
    }

    private static void drawSingularity(Scene s, double t) {
        if (t >= SG_COLLAPSE) return;
        double k = s.fx.size, cy = s.cy();
        sphere(s, s.x, cy, s.z, coreRadius(t) * k, 0x1A0B33, 5, 8);
        double rr = ringRadius(t) * k;
        if (rr > 0.1) {
            double flick = 0.6 + 0.2 * Math.sin(t * 0.8);
            for (int layer = 0; layer < 2; layer++) {
                double rad = rr * (layer == 0 ? 1.0 : 0.72);
                int col = layer == 0 ? 0xE9D8FF : VIOLET;
                Vec3 prev = ringPoint(s, cy, rad, 0, t);
                for (int j = 1; j <= 24; j++) {
                    Vec3 p = ringPoint(s, cy, rad, j * Math.PI * 2 / 24, t);
                    gline(prev, p, col, flick, layer == 0 ? 3f : 4f);
                    prev = p;
                }
            }
            // Lensing: three thin shells that contract and wobble around the core.
            double lr = (0.5 + 0.35 * clamp01(rr / (1.7 * k))) * k * (1 + 0.04 * Math.sin(t * 1.1));
            for (int plane = 0; plane < 3; plane++) {
                double spin = t * 0.09 + plane * 1.05;
                Vec3 prev = null;
                for (int j = 0; j <= 18; j++) {
                    double th = j * Math.PI * 2 / 18;
                    double c = Math.cos(th) * lr, d = Math.sin(th) * lr;
                    double x, y, z;
                    if (plane == 0) { x = c; y = d; z = 0; }
                    else if (plane == 1) { x = 0; y = c; z = d; }
                    else { x = c; y = 0; z = d; }
                    double x2 = x * Math.cos(spin) + z * Math.sin(spin), z2 = -x * Math.sin(spin) + z * Math.cos(spin);
                    Vec3 p = new Vec3(s.x + x2, cy + y, s.z + z2);
                    if (prev != null) gline(prev, p, 0xB48CFF, 0.28, 2f);
                    prev = p;
                }
            }
        }
    }

    // ============================================================ Duel: two arc slashes cross, the clash flares

    private static void duel(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        double rx = -Math.sin(s.facing), rz = Math.cos(s.facing);
        if (a == 0) {
            ring(s, 0, 1.8f, 16, GOLD);
            ring(s, 0, 1.2f, 12, STEEL);
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, GOLD, 0f, 0.9f, 5, 0.35f);
            sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 1.2f);
        }
        if (a >= 2 && a <= 8) arc(s, a - 2, 1, cx, cy, cz, rx, rz);
        if (a >= 6 && a <= 12) {
            if (a == 6) sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 1.5f);
            arc(s, a - 6, -1, cx, cy, cz, rx, rz);
        }
        if (a == 12) {
            glow(s, Shape.GLOW, cx, cy, cz, 0, 0, 0, WHITE, 0f, 1.3f, 6, 0.95f);
            glow(s, Shape.STAR, cx, cy, cz, 0, 0, 0, GOLD, 0f, 1.1f, 7, 1f);
            burst(s, cx, cy, cz, n(s, 30), 0.28, GOLD, 0.1f, 16);
            burst(s, cx, cy, cz, n(s, 12), 0.18, WHITE, 0.07f, 14);
            ring(s, 0, 2.6f, 14, GOLD);
            ring(s, 0, 3.6f, 18, STEEL);
            sound(s, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 1f);
        }
        if (a > 12 && a < 26 && a % 2 == 0) {
            glow(s, Shape.SPARKLE, cx + (r.nextDouble() - 0.5) * 1.6, cy + (r.nextDouble() - 0.5) * 1.6, cz + (r.nextDouble() - 0.5) * 1.6,
                0, -0.01, 0, GOLD, 0.05f, 0.08f, 16, 1f);
        }
    }

    /** One tick of a curved slash: the blade head sweeps along a half circle and leaves a fading trail. */
    private static void arc(Scene s, int i, int dir, double cx, double cy, double cz, double rx, double rz) {
        for (int j = 0; j < 3; j++) {
            double u = (i + j / 3.0) / 7.0;
            double ang = Math.PI * (0.18 + 0.64 * u);
            double along = Math.cos(ang) * 1.5 * -dir;
            double up = (Math.sin(ang) - 0.55) * 1.2 * dir;
            double px = cx + rx * along, py = cy + up, pz = cz + rz * along;
            glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, WHITE, 0f, 0.15f, 3, 1f);
            glow(s, Shape.GLOW, px, py, pz, 0, 0, 0, STEEL, 0f, 0.2f, 8, 0.7f);
            if (j == 0) glow(s, Shape.SPARKLE, px, py, pz, rx * 0.01, 0.015, rz * 0.01, GOLD, 0.05f, 0.1f, 12, 1f);
        }
    }

    // ============================================================ Explosion: flash, fireball, shockwaves, mushroom cloud

    private static void explosion(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double cx = s.x, cy = s.cy(), cz = s.z;
        if (a == 0) {
            explode(s, 1f, false);
            for (int i = 0; i < n(s, 8); i++) {
                shard(s, cx, cy, cz, (r.nextDouble() - 0.5) * 0.4, 0.12 + r.nextDouble() * 0.2, (r.nextDouble() - 0.5) * 0.4, ORANGE, 0.08f, 22, 0.05f);
            }
        }
        if (a == 2) ring(s, 0, 3.4f, 16, ORANGE);
        if (a == 4) ring(s, 0, 4.4f, 18, EMBER);
        // Fireball that billows for the first moments.
        if (a >= 1 && a <= 7) {
            for (int i = 0; i < n(s, 3); i++) {
                glow(s, Shape.GLOW, cx + (r.nextDouble() - 0.5) * 0.9, cy + (r.nextDouble() - 0.3) * 0.8, cz + (r.nextDouble() - 0.5) * 0.9,
                    0, 0.03, 0, i % 2 == 0 ? ORANGE : YELLOW, 0.05f, 0.55f - a * 0.04f, 7, 0.75f);
            }
        }
        // Smoke rises in a column and spreads into a cap.
        if (a >= 4 && a <= 24 && a % 2 == 0) {
            double sp = a > 12 ? 0.07 : 0.0;
            for (int i = 0; i < n(s, 2); i++) {
                double ang = r.nextDouble() * Math.PI * 2;
                s.level.addParticle(ParticleTypes.LARGE_SMOKE, cx + (r.nextDouble() - 0.5) * 0.5, cy + (a - 4) * 0.1, cz + (r.nextDouble() - 0.5) * 0.5,
                    Math.cos(ang) * sp, 0.07 + r.nextDouble() * 0.04, Math.sin(ang) * sp);
            }
        }
        if (a >= 6 && a <= 20 && a % 3 == 0) embers(s, 2);
        if (a > 20 && a < 38 && a % 4 == 0) {
            glow(s, Shape.GLOW, cx + (r.nextDouble() - 0.5) * 1.6, cy + 1.0 + r.nextDouble() * 1.2, cz + (r.nextDouble() - 0.5) * 1.6,
                0, -0.015, 0, GREY, 0.05f, 0.14f, 22, 0.45f);
        }
    }

    // ============================================================ UFO: saucer with a tractor beam that lifts the figure away

    private static final int UFO_ARRIVE = 14, UFO_BEAM = 16, UFO_ABSORB = 44, UFO_EXIT = 46, UFO_END = 54;

    /** Saucer offset from the victim: {dx, height above the feet, dz}. */
    private static double[] ufoPos(Scene s, double t) {
        double hov = 4.6, ang = s.facing + 1.15;
        if (t < UFO_ARRIVE) {
            double e = easeOut(t / UFO_ARRIVE);
            return new double[] {Math.cos(ang) * 16 * (1 - e), hov + 11 * (1 - e), Math.sin(ang) * 16 * (1 - e)};
        }
        double dy = hov + Math.sin(t * 0.35) * 0.07;
        double dx = 0, dz = 0;
        if (t > 34) dy += (t - 34) * 0.14;
        if (t > UFO_EXIT) {
            double u = t - UFO_EXIT;
            dy += u * u * 0.5;
            dx = Math.cos(ang) * u * u * 0.3;
            dz = Math.sin(ang) * u * u * 0.3;
        }
        return new double[] {dx, dy, dz};
    }

    private static double beamPower(double t) {
        if (t < UFO_BEAM) return 0;
        if (t < 21) return (t - UFO_BEAM) / 5.0;
        if (t < 40) return 1;
        return clamp01(1 - (t - 40) / 6.0);
    }

    private static final int BEAM_GREEN = 0x7CFF9A;

    private static void ufo(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        double[] p = ufoPos(s, a);
        double ux = s.x + p[0], uy = s.y + p[1], uz = s.z + p[2];
        if (a == 0) {
            sound(s, SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.8f);
            glow(s, Shape.GLOW, ux, uy, uz, 0, 0, 0, WHITE, 0f, 1.2f, 4, 0.8f);
        }
        if (a < UFO_ARRIVE) {
            glow(s, Shape.GLOW, ux, uy, uz, 0, 0, 0, BEAM_GREEN, 0f, 0.22f, 6, 0.7f);
            glow(s, Shape.SPARKLE, ux, uy - 0.2, uz, (r.nextDouble() - 0.5) * 0.04, -0.02, (r.nextDouble() - 0.5) * 0.04, WHITE, 0.1f, 0.08f, 10, 1f);
        }
        if (a == UFO_ARRIVE) {
            glow(s, Shape.GLOW, ux, uy, uz, 0, 0, 0, WHITE, 0f, 1.0f, 4, 0.7f);
            ring(s, 0, 1.4f, 14, BEAM_GREEN);
        }
        if (a == UFO_BEAM) sound(s, SoundEvents.BEACON_DEACTIVATE, 0.9f, 1.4f);
        if (a == 22) sound(s, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.6f);
        double power = beamPower(a);
        if (power > 0) {
            double top = p[1] - 0.35;
            // Two spiral arms of light run up the beam; a ring of motes spins on the ground.
            for (int arm = 0; arm < 2; arm++) {
                double q = frac(a * 0.07 + arm * 0.5);
                double yy = q * top;
                double rad = (1.25 - 0.9 * q) * s.fx.size;
                double ang = a * 0.55 + arm * Math.PI + q * 6;
                glow(s, Shape.SPARKLE, s.x + p[0] * q + Math.cos(ang) * rad, s.y + yy, s.z + p[2] * q + Math.sin(ang) * rad,
                    0, 0.02, 0, BEAM_GREEN, 0.1f, 0.09f, 6, (float) power);
            }
            for (int k = 0; k < 3; k++) {
                double ang = -a * 0.4 + k * 2.094;
                glow(s, Shape.GLOW, s.x + Math.cos(ang) * 1.25, s.y + 0.06, s.z + Math.sin(ang) * 1.25, 0, 0.015, 0, BEAM_GREEN, 0.05f, 0.12f, 4, (float) power);
            }
            if (a % 4 == 0) ring(s, ((a - UFO_BEAM) % 16) * 0.28, 0.9f, 10, BEAM_GREEN);
            // Energy sparks leave the emitter.
            if (a % 2 == 0) glow(s, Shape.SPARKLE, ux + (r.nextDouble() - 0.5) * 1.4, uy - 0.3, uz + (r.nextDouble() - 0.5) * 1.4, 0, -0.03, 0, WHITE, 0.1f, 0.08f, 8, 1f);
        }
        if (a == UFO_ABSORB) {
            glow(s, Shape.GLOW, ux, uy - 0.4, uz, 0, 0, 0, WHITE, 0f, 1.0f, 5, 0.85f);
            burst(s, ux, uy - 0.4, uz, n(s, 14), 0.16, BEAM_GREEN, 0.09f, 12);
        }
        if (a == UFO_EXIT) sound(s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 1.6f);
        if (a > UFO_EXIT && a < UFO_END) {
            glow(s, Shape.GLOW, ux, uy, uz, 0, 0, 0, BEAM_GREEN, 0f, 0.35f, 6, 0.7f);
            glow(s, Shape.GLOW, ux - p[0] * 0.02, uy - 0.6, uz, 0, -0.05, 0, WHITE, 0.1f, 0.14f, 8, 0.6f);
        }
        if (a == UFO_END - 1) {
            glow(s, Shape.GLOW, ux, uy, uz, 0, 0, 0, WHITE, 0f, 1.6f, 5, 0.95f);
            burst(s, ux, uy, uz, n(s, 26), 0.34, BEAM_GREEN, 0.1f, 16);
            burst(s, ux, uy, uz, n(s, 10), 0.22, WHITE, 0.08f, 14);
        }
    }

    private static void drawUfo(Scene s, double t) {
        if (t >= UFO_END - 1) return;
        double k = s.fx.size;
        double[] p = ufoPos(s, t);
        double ux = p[0], uy = p[1], uz = p[2];
        double spin = t * 0.22;
        // Profile (radius, height) from the top of the dome to the underside.
        double[][] prof = {{0.0, 0.64}, {0.28, 0.6}, {0.48, 0.44}, {0.58, 0.3}, {1.28, 0.1}, {1.4, 0.0}, {1.28, -0.1}, {0.62, -0.3}, {0.42, -0.34}};
        int[] colours = {0x8FE9FF, 0x8FE9FF, 0xA9B3C6, 0xA9B3C6, 0xC9D0DC, 0x7E889C, 0x6C7688, 0x4A5367};
        final int seg = 14;
        for (int band = 0; band < prof.length - 1; band++) {
            for (int i = 0; i < seg; i++) {
                double a0 = spin + i * Math.PI * 2 / seg, a1 = spin + (i + 1) * Math.PI * 2 / seg;
                Vec3 v0 = pt(s, ux + Math.cos(a0) * prof[band][0] * k, uy + prof[band][1] * k, uz + Math.sin(a0) * prof[band][0] * k);
                Vec3 v1 = pt(s, ux + Math.cos(a1) * prof[band][0] * k, uy + prof[band][1] * k, uz + Math.sin(a1) * prof[band][0] * k);
                Vec3 v2 = pt(s, ux + Math.cos(a1) * prof[band + 1][0] * k, uy + prof[band + 1][1] * k, uz + Math.sin(a1) * prof[band + 1][0] * k);
                Vec3 v3 = pt(s, ux + Math.cos(a0) * prof[band + 1][0] * k, uy + prof[band + 1][1] * k, uz + Math.sin(a0) * prof[band + 1][0] * k);
                // Fixed world light, so the shading slides across the hull as the saucer turns.
                float shade = (float) (0.78 + 0.28 * Math.cos((a0 + a1) / 2 - 0.8)) * (i % 2 == 0 ? 1f : 0.9f);
                int col = colours[band];
                if (band == 4 || band == 5) {
                    // Rim lamps that chase each other round the hull.
                    col = ((i - (int) (t * 0.9)) & 3) == 0 ? 0xFFE15A : ((i & 1) == 0 ? 0x5C6578 : 0x3E4658);
                    shade = 1f;
                } else if (band >= 6 && band == prof.length - 2) {
                    col = beamPower(t) > 0 ? BEAM_GREEN : 0x4A5367;
                    shade = 1f;
                }
                face(v0, v1, v2, v3, tint(s, col, band * 0.03f), shade);
            }
        }
        double power = beamPower(t);
        if (power > 0) {
            double top = uy - 0.34 * k;
            double grow = easeOut((t - UFO_BEAM) / 5.0);
            double bottomY = top + (0.05 - top) * grow;
            double r0 = 0.4 * k, r1 = 0.4 * k + (1.25 * k - 0.4 * k) * grow;
            for (int i = 0; i < 14; i++) {
                double an = i * Math.PI * 2 / 14 + t * 0.12;
                double px = ux + (p[0] != 0 ? 0 : 0), pz = uz;
                gline(pt(s, ux + Math.cos(an) * r0, top, uz + Math.sin(an) * r0),
                    pt(s, ux * (1 - grow) + Math.cos(an) * r1, bottomY, uz * (1 - grow) + Math.sin(an) * r1), BEAM_GREEN, 0.4 * power, 4f);
            }
            for (int ring = 0; ring < 4; ring++) {
                double q = frac(t * 0.05 + ring * 0.25);
                double y = top + (bottomY - top) * q;
                double rad = r0 + (r1 - r0) * q;
                double cxx = ux * (1 - grow * q);
                double czz = uz * (1 - grow * q);
                Vec3 prev = pt(s, cxx + rad, y, czz);
                for (int j = 1; j <= 16; j++) {
                    double an = j * Math.PI * 2 / 16;
                    Vec3 np = pt(s, cxx + Math.cos(an) * rad, y, czz + Math.sin(an) * rad);
                    gline(prev, np, 0xD8FFE4, 0.75 * power * (1 - 0.5 * q), 3f);
                    prev = np;
                }
            }
            // The captured figure rises along the beam, turning slowly.
            if (t >= 22 && t < UFO_ABSORB) {
                double rise = clamp01((t - 22) / (UFO_ABSORB - 22.0));
                double base = rise * Math.max(0.5, uy - 1.7);
                figure(s, Math.sin(t * 0.5) * 0.12, base, Math.sin(t * 0.9) * 0.2);
            }
        }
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
            if (s.mode == KillMode.SHAHED) drawShahed(s, t);
            if (s.mode == KillMode.FREEZE) drawFreeze(s, t);
            if (s.mode == KillMode.SINGULARITY) drawSingularity(s, t);
            if (s.mode == KillMode.ANVIL) drawAnvil(s, t);
            if (s.mode == KillMode.DRAGON) drawDragon(s, t);
            if (s.mode == KillMode.SHOCKWAVE) drawShockwave(s, t);
            if (s.mode == KillMode.BURN) drawBurn(s, t);
            if (s.mode == KillMode.PRISON) drawPrison(s, t);
            if (s.mode == KillMode.KNEEL) drawKneel(s, t);
            if (s.mode == KillMode.KNOCKOUT) drawKnockout(s, t);
            if (s.mode == KillMode.THROW) drawThrown(s, t);
            if (s.mode == KillMode.TELEKINESIS) drawTelekinesis(s, t);
            if (s.mode != KillMode.PITBIKE) continue;
            if (t >= 39) continue;
            double x = bikeX(t);
            drawBike(s, x, t);
        }
    }

    // ------------------------------------------------------------ UFO, anvil, dragon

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

    // ============================================================ scenes with a posed figure of the victim

    /** Figure pose: angles in radians, pitch is around the side axis, positive leans towards the player. */
    private static final class Pose {
        double lift, slide, pitch, roll, spin;
        double legL, legR, kneeL, kneeR, armL, armR, spread, head;
    }

    private static Vec3 rotX(Vec3 v, double a) {
        double c = Math.cos(a), n = Math.sin(a);
        return new Vec3(v.x, v.y * c - v.z * n, v.y * n + v.z * c);
    }

    private static Vec3 rotY(Vec3 v, double a) {
        double c = Math.cos(a), n = Math.sin(a);
        return new Vec3(v.x * c + v.z * n, v.y, v.z * c - v.x * n);
    }

    private static Vec3 rotZ(Vec3 v, double a) {
        double c = Math.cos(a), n = Math.sin(a);
        return new Vec3(v.x * c - v.y * n, v.x * n + v.y * c, v.z);
    }

    /** Local figure space (x side, y up, z towards the player, origin at the hips) to the world. */
    private static Vec3 world(Scene s, Pose p, Vec3 v) {
        Vec3 r = rotY(rotZ(rotX(v, p.pitch), p.roll), p.spin);
        double fx = Math.cos(s.facing), fz = Math.sin(s.facing);
        return new Vec3(s.x + fx * (r.z + p.slide) - fz * r.x, s.y + p.lift + r.y, s.z + fz * (r.z + p.slide) + fx * r.x);
    }

    /** A box hanging from {@code from} to {@code to}, in figure space. */
    private static void limb(Scene s, Pose p, Vec3 from, Vec3 to, double half, int color) {
        Vec3 axis = to.subtract(from).normalize();
        Vec3 side = new Vec3(1, 0, 0);
        Vec3 u = side.subtract(axis.scale(axis.dot(side))).normalize().scale(half);
        Vec3 w = axis.cross(u).normalize().scale(half);
        Vec3[] a = {from.add(u).add(w), from.subtract(u).add(w), from.subtract(u).subtract(w), from.add(u).subtract(w)};
        Vec3[] b = new Vec3[4];
        for (int i = 0; i < 4; i++) b[i] = world(s, p, a[i].add(to.subtract(from)));
        for (int i = 0; i < 4; i++) a[i] = world(s, p, a[i]);
        float[] shade = {1f, 0.82f, 0.68f, 0.82f};
        for (int i = 0; i < 4; i++) face(a[i], a[(i + 1) % 4], b[(i + 1) % 4], b[i], color, shade[i]);
        face(a[0], a[1], a[2], a[3], color, 0.6f);
        face(b[0], b[1], b[2], b[3], color, 1f);
    }

    /** Direction of a hanging limb swung forward by {@code angle} and out to the side by {@code out}. */
    private static Vec3 hang(double length, double angle, double out) {
        return new Vec3(Math.sin(out) * length, -Math.cos(angle) * Math.cos(out) * length, Math.sin(angle) * Math.cos(out) * length);
    }

    private static void body(Scene s, Pose p, int skin, int legs) {
        limb(s, p, new Vec3(0, 0, 0), new Vec3(0, 0.62, 0), 0.17, skin);
        Vec3 neck = new Vec3(0, 0.64, 0);
        limb(s, p, neck, neck.add(rotX(new Vec3(0, 0.38, 0), p.head)), 0.19, skin);
        for (int side = -1; side <= 1; side += 2) {
            double leg = side < 0 ? p.legL : p.legR, knee = side < 0 ? p.kneeL : p.kneeR, arm = side < 0 ? p.armL : p.armR;
            Vec3 hip = new Vec3(side * 0.09, 0, 0);
            Vec3 k = hip.add(hang(0.36, leg, 0));
            limb(s, p, hip, k, 0.085, legs);
            limb(s, p, k, k.add(hang(0.36, leg - knee, 0)), 0.078, legs);
            Vec3 shoulder = new Vec3(side * 0.26, 0.58, 0);
            limb(s, p, shoulder, shoulder.add(hang(0.62, arm, side * p.spread)), 0.075, skin);
        }
    }

    private static void seg(Scene s, double y, double r0, double r1, double a0, double a1, int color) {
        face(pt(s, Math.cos(a0) * r0, y, Math.sin(a0) * r0), pt(s, Math.cos(a0) * r1, y, Math.sin(a0) * r1),
            pt(s, Math.cos(a1) * r1, y, Math.sin(a1) * r1), pt(s, Math.cos(a1) * r0, y, Math.sin(a1) * r0), color, 1f);
    }

    private static void circle(Scene s, double y, double r, int rgb, double alpha, float width) {
        for (int i = 0; i < 48; i++) {
            double a0 = Math.PI * 2 * i / 48, a1 = Math.PI * 2 * (i + 1) / 48;
            gline(pt(s, Math.cos(a0) * r, y, Math.sin(a0) * r), pt(s, Math.cos(a1) * r, y, Math.sin(a1) * r), rgb, alpha, width);
        }
    }

    // ------------------------------------------------------------ shockwave

    private static void shockwave(Scene s) {
        if (s.age == 0) sound(s, BOOM, 1f, 1f);
        if (s.age == 2) {
            glow(s, Shape.GLOW, s.x, s.cy(), s.z, 0, 0, 0, WHITE, 0f, 1.5f, 6, 0.9f);
            burst(s, s.x, s.y + 0.2, s.z, n(s, 28), 0.34, ICE, 0.09f, 14);
        }
    }

    private static void drawShockwave(Scene s, double t) {
        for (int w = 0; w < 3; w++) {
            double u = (t - w * 4) / 18.0;
            if (u <= 0 || u >= 1) continue;
            double r = easeOut(u) * (5.5 - w) * s.fx.size, a = 1 - u;
            int col = tint(s, w == 0 ? WHITE : ICE, w * 0.2f);
            circle(s, 0.05 + w * 0.02, r, col, a, 5f);
            circle(s, 0.05 + w * 0.02, r * 0.9, col, a * 0.5, 2f);
            circle(s, 0.3 * (1 - u), r * 0.96, col, a * 0.35, 1.5f);
        }
        // cracks running out along the ground
        double grow = easeOut(t / 6.0), fade = clamp01((28 - t) / 8.0);
        for (int i = 0; i < 9; i++) {
            double ang = i * Math.PI * 2 / 9 + 0.3, x = 0, z = 0;
            for (int j = 0; j < 4; j++) {
                double turn = ang + Math.sin(i * 12.9 + j * 4.7) * 0.6, len = 0.55 * grow * s.fx.size;
                double nx = x + Math.cos(turn) * len, nz = z + Math.sin(turn) * len;
                gline(pt(s, x, 0.03, z), pt(s, nx, 0.03, nz), 0x101014, fade, 4f - j * 0.7f);
                x = nx;
                z = nz;
            }
        }
    }

    // ------------------------------------------------------------ burn

    private static void burn(Scene s) {
        int a = s.age;
        RandomSource r = s.level.random;
        if (a == 0) sound(s, SoundEvents.FIRECHARGE_USE, 1f, 0.8f);
        if (a % 8 == 0 && a < 40) sound(s, SoundEvents.FIRE_AMBIENT, 1f, 1.1f);
        double left = 1.8 * (1 - clamp01((a - 28) / 24.0));
        if (a < 46) {
            for (int i = 0; i < n(s, 3); i++) {
                double x = s.x + (r.nextDouble() - 0.5) * 0.6, y = s.y + r.nextDouble() * Math.max(0.2, left), z = s.z + (r.nextDouble() - 0.5) * 0.6;
                s.level.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0.04, 0);
                glow(s, Shape.GLOW, x, y, z, 0, 0.05, 0, i % 2 == 0 ? ORANGE : EMBER, 0f, 0.3f, 9, 0.6f);
            }
        }
        if (a % 3 == 0 && a > 10) s.level.addParticle(ParticleTypes.LARGE_SMOKE, s.x, s.y + left, s.z, 0, 0.07, 0);
        if (a >= 28 && a % 2 == 0) embers(s, 2);
    }

    private static void drawBurn(Scene s, double t) {
        Pose p = new Pose();
        double crumble = clamp01((t - 28) / 20.0);
        p.lift = 0.72 * (1 - crumble * 0.9);
        p.armL = p.armR = Math.sin(t * 0.9) * 0.5 * (1 - crumble) + 0.3;
        p.spread = 0.35;
        p.kneeL = p.kneeR = crumble * 2.4;
        p.legL = p.legR = crumble * 1.3;
        p.pitch = crumble * 1.1;
        int char_ = Palette.lerp(0xE9E9F0, 0x14100E, (float) clamp01(t / 22.0));
        if (t < 50) body(s, p, char_, char_);
        // glowing ash left on the ground
        double a = clamp01((t - 30) / 12.0);
        for (int i = 0; i < 22 && a > 0; i++) {
            double ang = i * 2.4, rr = 0.55 * Math.sqrt((i + 1) / 22.0) * a;
            seg(s, 0.02 + i * 0.001, rr * 0.5, rr, ang, ang + 0.7, i % 4 == 0 ? Palette.scale(EMBER, (float) clamp01((56 - t) / 16.0) + 0.2f) : 0x1A1614);
        }
    }

    // ------------------------------------------------------------ prison: a sealed cube closes on the figure

    private static final int PR_CLOSE = 20, PR_BREAK = 42;

    private static void prison(Scene s) {
        int a = s.age;
        if (a == 0) sound(s, SEAL, 1f, 1f);
        if (a == PR_BREAK) {
            sound(s, SHATTER, 1f, 1f);
            for (int i = 0; i < n(s, 26); i++) {
                RandomSource r = s.level.random;
                shard(s, s.x, s.y + 0.6, s.z, (r.nextDouble() - 0.5) * 0.4, r.nextDouble() * 0.3, (r.nextDouble() - 0.5) * 0.4, VIOLET, 0.09f, 18, 0.04f);
            }
            burst(s, s.x, s.y + 0.6, s.z, n(s, 18), 0.2, WHITE, 0.08f, 12);
        }
    }

    private static void drawPrison(Scene s, double t) {
        if (t >= PR_BREAK) return;
        double close = easeOut(t / PR_CLOSE);
        Pose p = new Pose();
        p.lift = 0.72 + 0.25 * close;
        p.armL = p.armR = 0.2;
        p.spread = 0.5 * close;
        double shrink = clamp01((t - 32) / 10.0);
        if (shrink < 0.6) body(s, p, 0xE9E9F0, VICTIM_LEGS);
        double cy = 0.95, half = (1.9 - 1.15 * close) * (1 - 0.75 * shrink) * s.fx.size;
        double turn = (1 - close) * 2.2 + shrink * 5;
        int edge = tint(s, VIOLET, 0f);
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            Vec3 v = rotY(new Vec3((i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half), turn);
            c[i] = pt(s, v.x, cy + v.y, v.z);
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
        for (int[] f : faces) {
            GizmoStyle glass = GizmoStyle.fill(argb(VOID, 0.18 + 0.6 * clamp01((t - PR_CLOSE) / 12.0)));
            Gizmos.rect(c[f[0]], c[f[1]], c[f[2]], c[f[3]], glass);
            Gizmos.rect(c[f[3]], c[f[2]], c[f[1]], c[f[0]], glass);
            for (int k = 0; k < 4; k++) gline(c[f[k]], c[f[(k + 1) % 4]], edge, 1, 5f);
            // diagonals make the sealing marks
            gline(c[f[0]], c[f[2]], edge, 0.45 * close, 2f);
            gline(c[f[1]], c[f[3]], edge, 0.45 * close, 2f);
        }
        circle(s, 0.04, half * 1.5, edge, close, 3f);
        circle(s, 0.04, half * 1.2, edge, close * 0.6, 1.5f);
    }

    // ------------------------------------------------------------ kneel

    private static void kneel(Scene s) {
        if (s.age == 12) {
            sound(s, BOOM, 0.6f, 1.4f);
            ring(s, 0, 1.4f, 12, GREY);
        }
        if (s.age == 46) burst(s, s.x, s.y + 0.6, s.z, n(s, 24), 0.12, WHITE, 0.08f, 16);
    }

    private static void drawKneel(Scene s, double t) {
        if (t >= 46) return;
        double k = easeOut((t - 4) / 9.0), bow = easeOut((t - 22) / 14.0);
        Pose p = new Pose();
        p.lift = 0.72 - 0.32 * k;
        p.legL = p.legR = 0.15 * k;
        p.kneeL = p.kneeR = 1.75 * k;
        p.pitch = 0.28 * bow;
        p.head = 0.7 * bow;
        p.armL = p.armR = 0.35 * k;
        body(s, p, 0xE9E9F0, VICTIM_LEGS);
    }

    // ------------------------------------------------------------ knockout

    private static void knockout(Scene s) {
        if (s.age == 0) sound(s, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.8f);
        if (s.age == 16) {
            sound(s, BOOM, 0.5f, 1.6f);
            ring(s, 0, 1.6f, 10, GREY);
        }
    }

    private static void drawKnockout(Scene s, double t) {
        if (t >= 46) return;
        double fall = clamp01((t - 4) / 12.0);
        fall *= fall;
        double bounce = t > 16 && t < 22 ? Math.sin((t - 16) / 6.0 * Math.PI) * 0.1 : 0;
        Pose p = new Pose();
        p.lift = 0.72 - 0.54 * fall + bounce;
        p.pitch = -Math.PI / 2 * fall;
        p.roll = t < 4 ? Math.sin(t * 2.5) * 0.15 : 0;
        p.slide = -0.7 * fall;
        p.armL = 2.5 * fall;
        p.armR = 0.4 * fall;
        p.spread = 0.7 * fall;
        p.legL = 0.3 * fall;
        body(s, p, 0xE9E9F0, VICTIM_LEGS);
        // stars circling over the head
        if (t > 18) {
            Vec3 head = world(s, p, new Vec3(0, 0.85, 0));
            for (int i = 0; i < 4; i++) {
                double a = t * 0.3 + i * Math.PI / 2;
                Vec3 m = head.add(Math.cos(a) * 0.35, 0.4, Math.sin(a) * 0.35);
                int col = tint(s, YELLOW, i * 0.2f);
                gline(m.add(-0.08, 0, 0), m.add(0.08, 0, 0), col, 1, 3f);
                gline(m.add(0, -0.08, 0), m.add(0, 0.08, 0), col, 1, 3f);
                gline(m.add(0, 0, -0.08), m.add(0, 0, 0.08), col, 1, 3f);
            }
        }
    }

    // ------------------------------------------------------------ throw: the body flies away and lands

    private static final int TH_LAND = 24;

    private static Pose thrownPose(double t) {
        double u = clamp01(t / TH_LAND);
        Pose p = new Pose();
        p.slide = -6.0 * u - (t > TH_LAND ? 0.9 * easeOut((t - TH_LAND) / 8.0) : 0);
        p.lift = 0.72 + 6.6 * u * (1 - u) - 0.54 * u;
        p.pitch = -Math.PI * 2.5 * u;
        p.armL = p.armR = 2.2 * Math.sin(u * Math.PI);
        p.spread = 0.6;
        p.legL = 0.6 * Math.sin(u * 9);
        p.legR = -p.legL;
        return p;
    }

    private static void thrown(Scene s) {
        if (s.age == 0) sound(s, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
        if (s.age == TH_LAND) {
            double back = 6.0;
            double x = s.x - Math.cos(s.facing) * back, z = s.z - Math.sin(s.facing) * back;
            burst(s, x, s.y + 0.2, z, n(s, 30), 0.25, GREY, 0.11f, 14);
            sound(s, BOOM, 0.8f, 1.2f);
        }
    }

    private static void drawThrown(Scene s, double t) {
        if (t >= 42) return;
        Pose p = thrownPose(Math.min(t, TH_LAND + 8));
        body(s, p, 0xE9E9F0, VICTIM_LEGS);
        for (int i = 1; i < 10; i++) {
            double t0 = Math.min(TH_LAND, t) - i, t1 = t0 + 1;
            if (t0 < 0 || t > TH_LAND + 6) break;
            gline(world(s, thrownPose(t0), new Vec3(0, 0.3, 0)), world(s, thrownPose(t1), new Vec3(0, 0.3, 0)),
                tint(s, WHITE, i * 0.1f), 1 - i / 10.0, 6f - i * 0.5f);
        }
    }

    // ------------------------------------------------------------ telekinesis: lifted, twisted, slammed

    private static final int TK_DROP = 40;

    private static void telekinesis(Scene s) {
        int a = s.age;
        if (a == 0) sound(s, SEAL, 0.8f, 1.6f);
        if (a == TK_DROP + 4) {
            sound(s, BOOM, 1f, 0.9f);
            ring(s, 0, 2.8f, 14, VIOLET);
            burst(s, s.x, s.y + 0.2, s.z, n(s, 30), 0.3, VIOLET, 0.1f, 16);
        }
        if (a > 4 && a < TK_DROP && a % 3 == 0) {
            RandomSource r = s.level.random;
            glow(s, Shape.SPARKLE, s.x + (r.nextDouble() - 0.5) * 1.6, s.y + 0.1, s.z + (r.nextDouble() - 0.5) * 1.6,
                0, 0.09, 0, VIOLET, 0f, 0.09f, 18, 1f);
        }
    }

    private static void drawTelekinesis(Scene s, double t) {
        if (t >= 54) return;
        double up = easeOut(t / 26.0), drop = clamp01((t - TK_DROP) / 4.0);
        drop *= drop;
        Pose p = new Pose();
        p.lift = (0.72 + 2.0 * up + Math.sin(t * 0.25) * 0.08 * up) * (1 - drop) + 0.18 * drop;
        p.spin = up * Math.sin(t * 0.09) * 1.4 * (1 - drop);
        p.pitch = -0.35 * up * (1 - drop) - Math.PI / 2 * drop;
        p.roll = Math.sin(t * 0.17) * 0.3 * up * (1 - drop);
        p.head = -0.5 * up;
        p.armL = p.armR = 0.4 * up;
        p.spread = 1.1 * up;
        p.legL = -0.2 * up;
        p.kneeR = 0.8 * up * (1 - drop);
        body(s, p, 0xE9E9F0, VICTIM_LEGS);
        if (t >= TK_DROP) return;
        int col = tint(s, VIOLET, 0f);
        for (int i = 0; i < 3; i++) {
            double y = p.lift - 0.5 + i * 0.55 + Math.sin(t * 0.3 + i) * 0.1;
            circle(s, y, (0.75 - i * 0.08) * up, col, 0.8 * up, 2.5f);
        }
        circle(s, 0.04, 1.1 * up, col, up, 4f);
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
