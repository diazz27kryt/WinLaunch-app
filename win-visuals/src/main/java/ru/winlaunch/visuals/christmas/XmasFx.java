package ru.winlaunch.visuals.christmas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.GlowParticle;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.christmas.XmasConfig.Opt;

/**
 * Particle based Christmas effects: weather and sky, auras, snow trail, hit and kill effects, and the frost on the
 * screen. Everything is client side and cosmetic. Nothing runs while no Christmas module is switched on, and every
 * effect has its own switch. Particles are the mod's {@link GlowParticle}, so the global particle limits and the
 * performance governor apply; on top of that a per-tick budget scaled by the quality mode caps what this class makes.
 */
public final class XmasFx {
    private XmasFx() {}

    private static final int WHITE = 0xFFFFFF, ICE = 0x9EE3FF, RED = 0xE5303A, GREEN = 0x2FCB4A, GOLD = 0xFFC83A;
    private static final int[] CONFETTI = {0xE5303A, 0x2FCB4A, 0xFFC83A, 0x4FA8FF, 0xFF6BD0, 0xFFFFFF};

    private static int budget;
    private static int spawned;
    private static long frames;

    /** Particles this class made in the last tick (used by the game test). */
    public static int lastSpawned() {
        return spawned;
    }

    public static long hudFrames() {
        return frames;
    }

    private static Opt on(String id) {
        XmasConfig x = VisualsConfig.get().xmas;
        if (x.fx == null) return null;
        Opt o = x.fx.get(id);
        return o != null && o.on ? o : null;
    }

    private static float q() {
        return VisualsConfig.get().xmas.q();
    }

    private static void p(ClientLevel level, Shape s, double x, double y, double z, double vx, double vy, double vz,
                          int rgb, float size, int life, float alpha, float gravity, float friction) {
        if (budget <= 0) return;
        budget--;
        spawned++;
        GlowParticle.spawn(level, s, x, y, z, vx, vy, vz, rgb, size, life, Math.max(0.05f, Math.min(alpha, 1f)),
            gravity, friction, 1.8f);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(ClientLevel level, Minecraft mc) {
        VisualsConfig cfg = VisualsConfig.get();
        XmasConfig x = cfg.xmas;
        spawned = 0;
        NewYearShow.tick(level, mc);
        if (!cfg.enabled || !x.any() || mc.player == null) return;
        budget = Math.round(70 * x.q());
        long t = level.getGameTime();
        RandomSource r = level.random;
        Player me = mc.player;

        Opt o = on("fx_snowfall");
        if (o != null) snowfall(level, me, o, r, t);
        o = on("fx_snowflakes");
        if (o != null) snowflakes(level, me, o, r);
        o = on("fx_aurora");
        if (o != null) aurora(level, me, o, r, t);
        o = on("fx_magic");
        if (o != null) magic(level, me, o, r, t);

        boolean anyAura = false, anyTrail = on("cos_trail") != null;
        for (String id : AURAS) if (on(id) != null) anyAura = true;
        if (!anyAura && !anyTrail) return;
        double far = Math.min(cfg.effectDistance, 40);
        for (Player pl : level.players()) {
            if (pl.isSpectator() || pl.isInvisible()) continue;
            if (pl != me && (!cfg.showOthers || pl.distanceToSqr(me) > far * far)) continue;
            for (String id : AURAS) {
                Opt a = on(id);
                if (a != null) aura(level, pl, id, a, r, t);
            }
            Opt tr = on("cos_trail");
            if (tr != null) trail(level, pl, tr, r);
        }
    }

    private static final String[] AURAS = {"aura_frozen", "aura_xmas", "aura_galaxy", "aura_royal", "aura_storm"};

    private static void snowfall(ClientLevel level, Player me, Opt o, RandomSource r, long t) {
        int n = Math.round(7 * o.intensity * q());
        int rgb = o.rgb(WHITE);
        for (int i = 0; i < n; i++) {
            double x = me.getX() + (r.nextDouble() - 0.5) * 32, z = me.getZ() + (r.nextDouble() - 0.5) * 32;
            double y = me.getY() + 8 + r.nextDouble() * 3;
            if (!level.canSeeSky(BlockPos.containing(x, y, z))) continue;
            double drift = Math.sin(t * 0.03 + x) * 0.012;
            p(level, Shape.SNOWFLAKE, x, y, z, drift, -0.085 * o.speed, drift * 0.7, rgb, 0.07f * o.size,
                110, 0.9f * o.opacity, 0f, 0.99f);
        }
    }

    private static void snowflakes(ClientLevel level, Player me, Opt o, RandomSource r) {
        int n = Math.round(1.4f * o.intensity * q());
        int rgb = o.rgb(0xDFF4FF);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 1.5 + r.nextDouble() * 4.5;
            p(level, Shape.SNOWFLAKE, me.getX() + Math.cos(a) * d, me.getY() + 1 + r.nextDouble() * 3.5,
                me.getZ() + Math.sin(a) * d, (r.nextDouble() - 0.5) * 0.01, -0.03 * o.speed, (r.nextDouble() - 0.5) * 0.01,
                rgb, 0.17f * o.size, 90, 0.95f * o.opacity, 0f, 0.98f);
        }
    }

    private static void aurora(ClientLevel level, Player me, Opt o, RandomSource r, long t) {
        int n = Math.round(3 * o.intensity * q());
        int custom = o.rgb(-1);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 18 + r.nextDouble() * 14;
            double y = me.getY() + 20 + Math.sin(a * 3 + t * 0.01) * 5 + r.nextDouble() * 4;
            double w = 0.5 + 0.5 * Math.sin(a * 2 + t * 0.02);
            int rgb = custom >= 0 ? custom : (w < 0.4 ? 0x3DFF9A : w < 0.75 ? 0x3FD9FF : 0xA06BFF);
            double tx = -Math.sin(a) * 0.03 * o.speed, tz = Math.cos(a) * 0.03 * o.speed;
            p(level, Shape.GLOW, me.getX() + Math.cos(a) * d, y, me.getZ() + Math.sin(a) * d, tx, 0.004, tz,
                rgb, 2.6f * o.size, 80, 0.16f * o.opacity, 0f, 0.99f);
        }
    }

    private static void magic(ClientLevel level, Player me, Opt o, RandomSource r, long t) {
        int n = Math.round(2 * o.intensity * q());
        for (int i = 0; i < n; i++) {
            double a = t * 0.15 * o.speed + i * 2.1;
            double y = me.getY() + ((t * 0.04 * o.speed + i * 0.4) % 1.0) * 2.0;
            int rgb = o.rgb(i % 3 == 0 ? 0xC86BFF : i % 3 == 1 ? GOLD : 0x6BE0FF);
            p(level, i % 2 == 0 ? Shape.SPARKLE : Shape.STAR, me.getX() + Math.cos(a) * 0.75, y, me.getZ() + Math.sin(a) * 0.75,
                -Math.sin(a) * 0.02, 0.025, Math.cos(a) * 0.02, rgb, 0.07f * o.size, 26, 0.95f * o.opacity, 0f, 0.93f);
        }
    }

    private static void aura(ClientLevel level, Player pl, String id, Opt o, RandomSource r, long t) {
        int k = Math.max(1, Math.round(o.count / 8f * o.intensity * q()));
        double rad = 0.75 * o.radius;
        double spin = t * 0.12 * o.rotation;
        double x = pl.getX(), y = pl.getY(), z = pl.getZ();
        float al = 0.95f * o.opacity;
        for (int j = 0; j < k; j++) {
            double a = spin + j * Math.PI * 2 / k;
            double c = Math.cos(a), s = Math.sin(a);
            double tx = -s * 0.04 * o.speed, tz = c * 0.04 * o.speed;
            switch (id) {
                case "aura_frozen" -> {
                    double yy = y + 0.1 + ((t * 0.03 * o.speed + j * 0.31) % 1.0) * 1.7;
                    p(level, j % 2 == 0 ? Shape.SNOWFLAKE : Shape.CRYSTAL, x + c * rad, yy, z + s * rad, tx, 0.004, tz,
                        o.rgb(j % 3 == 0 ? WHITE : ICE), 0.07f, 20, al, 0f, 0.95f);
                }
                case "aura_xmas" -> {
                    double yy = y + 0.9 + Math.sin(t * 0.08 + j) * 0.7;
                    p(level, j % 2 == 0 ? Shape.SPARKLE : Shape.STAR, x + c * rad, yy, z + s * rad, tx, 0, tz,
                        j % 2 == 0 ? o.rgb(RED) : GREEN, 0.075f, 20, al, 0f, 0.95f);
                }
                case "aura_galaxy" -> {
                    double rr = rad * (0.6 + 0.5 * Math.sin(t * 0.05 + j));
                    double yy = y + 0.2 + r.nextDouble() * 1.6;
                    int[] pal = {0x7A4BFF, 0x3B7CFF, 0xC86BFF};
                    p(level, j % 2 == 0 ? Shape.STAR : Shape.GLOW, x + Math.cos(a * 1.3) * rr, yy, z + Math.sin(a * 1.3) * rr,
                        tx * 0.5, 0.002, tz * 0.5, o.rgb(pal[j % 3]), j % 2 == 0 ? 0.06f : 0.12f, 22, al * 0.9f, 0f, 0.95f);
                }
                case "aura_royal" -> {
                    double yy = y + ((t * 0.035 * o.speed + j * 0.37) % 1.0) * 1.9;
                    p(level, j % 2 == 0 ? Shape.SPARKLE : Shape.CROSS, x + c * rad * 0.9, yy, z + s * rad * 0.9, tx * 0.4, 0.01, tz * 0.4,
                        o.rgb(j % 2 == 0 ? GOLD : 0xFFF1A8), 0.075f, 22, al, 0f, 0.95f);
                }
                default -> { // snowstorm
                    double rr = rad * 1.45;
                    double yy = y + r.nextDouble() * 2.0;
                    p(level, Shape.SNOWFLAKE, x + c * rr, yy, z + s * rr, tx * 2.2, -0.01, tz * 2.2,
                        o.rgb(j % 2 == 0 ? WHITE : 0xCFEFFF), 0.08f, 26, al, 0f, 0.96f);
                }
            }
        }
    }

    private static void trail(ClientLevel level, Player pl, Opt o, RandomSource r) {
        Vec3 d = pl.getDeltaMovement();
        if (!pl.onGround() || d.x * d.x + d.z * d.z < 0.0009) return;
        int n = Math.max(1, Math.round(2 * o.intensity * q()));
        for (int i = 0; i < n; i++) {
            p(level, Shape.SNOWFLAKE, pl.getX() + (r.nextDouble() - 0.5) * 0.4, pl.getY() + 0.05,
                pl.getZ() + (r.nextDouble() - 0.5) * 0.4, 0, 0.012 * o.speed, 0, o.rgb(WHITE), 0.065f * o.size,
                Math.round(34 * 1f), 0.9f * o.opacity, 0f, 0.95f);
        }
    }

    // ------------------------------------------------------------------ hits and kills

    /** Called for every melee hit the player lands, regardless of the mod's other hit effects. */
    public static void hit(ClientLevel level, Entity target) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.xmas.any()) return;
        budget = Math.round(70 * cfg.xmas.q());
        double x = target.getX(), y = target.getY() + target.getBbHeight() * 0.55, z = target.getZ();
        for (String id : new String[] {"hit_snow", "hit_ice", "hit_xmas", "hit_hearts", "hit_stars", "hit_crystal", "hit_confetti"}) {
            Opt o = on(id);
            if (o == null) continue;
            int n = Math.min(60, Math.round(o.count * o.intensity * q()));
            for (int i = 0; i < n; i++) burst(level, id, o, x, y, z, i, 0.18 * o.speed, 0.09f * o.size,
                Math.round((16 + level.random.nextInt(8)) * o.lifetime), o.opacity);
        }
    }

    /** Called when a kill is detected. Plays every enabled Christmas kill effect. */
    public static void kill(ClientLevel level, Entity e) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.xmas.any()) return;
        budget = Math.round(160 * cfg.xmas.q());
        double x = e.getX(), y = e.getY(), z = e.getZ(), h = e.getBbHeight();
        for (String id : new String[] {"kill_snow", "kill_crystal", "kill_star", "kill_confetti"}) {
            Opt o = on(id);
            if (o == null) continue;
            int n = Math.min(90, Math.round(o.count * 3 * o.intensity * q()));
            for (int i = 0; i < n; i++) burst(level, id.equals("kill_star") ? "hit_stars" : id.replace("kill_", "hit_"), o, x, y + h * 0.5, z, i, 0.32,
                0.13f * o.size, Math.round((26 + level.random.nextInt(14)) * o.lifetime), o.opacity);
        }
        Opt st = on("kill_statue");
        if (st != null) statue(level, st, x, y, z, h, e.getBbWidth());
    }

    private static void burst(ClientLevel level, String id, Opt o, double x, double y, double z, int i, double speed,
                              float size, int life, float opacity) {
        RandomSource r = level.random;
        double[] d = ru.winlaunch.visuals.Fx.sphere(r);
        double sp = speed * (0.5 + r.nextDouble() * 0.7);
        Shape shape;
        int rgb;
        float grav = 0.015f;
        switch (id) {
            case "hit_snow" -> { shape = Shape.SNOWFLAKE; rgb = o.rgb(i % 2 == 0 ? WHITE : 0xCFEFFF); }
            case "hit_ice" -> { shape = i % 3 == 0 ? Shape.SPARKLE : Shape.CRYSTAL; rgb = o.rgb(i % 2 == 0 ? ICE : WHITE); }
            case "hit_xmas" -> { shape = i % 2 == 0 ? Shape.STAR : Shape.SPARKLE; rgb = o.rgb(i % 3 == 0 ? RED : i % 3 == 1 ? GREEN : GOLD); }
            case "hit_hearts" -> { shape = Shape.HEART; rgb = o.rgb(i % 2 == 0 ? 0xFF4F7A : 0xFF9CB8); grav = -0.01f; }
            case "hit_stars" -> { shape = Shape.STAR; rgb = o.rgb(i % 2 == 0 ? GOLD : 0xFFF1A8); }
            case "hit_crystal" -> { shape = Shape.CRYSTAL; rgb = o.rgb(i % 2 == 0 ? 0xB26BFF : 0x6BE0FF); }
            default -> { shape = i % 2 == 0 ? Shape.SPARKLE : Shape.CROSS; rgb = o.rgb(CONFETTI[i % CONFETTI.length]); grav = 0.05f; }
        }
        p(level, shape, x, y, z, d[0] * sp, d[1] * sp + 0.03, d[2] * sp, rgb, size, Math.max(6, life),
            0.95f * opacity, grav, 0.9f);
    }

    /** A hollow ice shell in the shape of the victim that stays for a moment. Visual only. */
    private static void statue(ClientLevel level, Opt o, double x, double y, double z, double h, double w) {
        int layers = Math.max(4, Math.round(8 * q()));
        int per = Math.max(4, Math.round(6 * q()));
        int life = Math.round(42 * o.lifetime);
        for (int l = 0; l < layers; l++) {
            double k = (double) l / (layers - 1);
            double rad = Math.max(0.12, w * 0.5 * (k < 0.7 ? 1.0 : 0.65)) * (1.0 + 0.1 * Math.sin(k * 6));
            for (int i = 0; i < per; i++) {
                double a = i * Math.PI * 2 / per + l * 0.5;
                p(level, i % 3 == 0 ? Shape.SPARKLE : Shape.CRYSTAL, x + Math.cos(a) * rad, y + k * h, z + Math.sin(a) * rad,
                    0, 0, 0, o.rgb(i % 2 == 0 ? ICE : 0xDFF6FF), 0.11f * o.size, life, 0.9f * o.opacity, 0f, 1f);
            }
        }
    }

    // ------------------------------------------------------------------ screen frost

    /** Frost on the edges of the screen. Called from the HUD callback. */
    public static void hud(GuiGraphics gui, Minecraft mc) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || mc.player == null || mc.screen != null || mc.options.hideGui) return;
        NewYearShow.hud(gui, mc);
        Opt o = on("fx_frost");
        if (o == null) return;
        frames++;
        int w = gui.guiWidth(), h = gui.guiHeight();
        int rgb = o.rgb(0xBFE9FF);
        float pulse = 0.88f + 0.12f * (float) Math.sin((mc.level == null ? 0 : mc.level.getGameTime()) * 0.05);
        int a = Math.min(200, Math.round(95 * o.intensity * o.opacity * pulse));
        int edge = Math.round(Math.min(w, h) * 0.2f * o.size);
        gui.fillGradient(0, 0, w, edge, (a << 24) | rgb, rgb);
        gui.fillGradient(0, h - edge, w, h, rgb, (a << 24) | rgb);
        int step = cfg.xmas.quality == 0 ? 6 : 3;
        for (int i = 0; i < edge; i += step) {
            float k = 1f - (float) i / edge;
            int c = (Math.round(a * k * k) << 24) | rgb;
            gui.fill(i, edge, i + step, h - edge, c);
            gui.fill(w - i - step, edge, w - i, h - edge, c);
        }
        // Icicles hanging from the top edge.
        int gap = cfg.xmas.quality == 0 ? 28 : cfg.xmas.quality == 1 ? 16 : 11;
        int col = (Math.min(255, a + 70) << 24) | 0xEAF8FF;
        for (int x = 4; x < w; x += gap) {
            int hash = (x * 7919) ^ (x >> 3) * 104729;
            int len = Math.round((5 + (hash & 15) * 1.6f) * o.size);
            gui.fill(x, 0, x + 2, len, col);
            gui.fill(x, len, x + 1, len + 3, col);
        }
    }
}
