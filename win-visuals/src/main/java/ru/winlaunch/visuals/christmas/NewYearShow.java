package ru.winlaunch.visuals.christmas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import ru.winlaunch.visuals.GlowParticle;
import ru.winlaunch.visuals.GlowParticle.Shape;
import ru.winlaunch.visuals.VisualsConfig;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * New Year fireworks (module {@code fx_fireworks}, off by default). Rockets go up in the distance and burst into
 * spheres, rings, hearts, stars and willows; the coming year is written in the sky when the module is switched on and
 * at midnight, and a countdown is shown during the last day of the year. Client side only: particles and sounds.
 */
public final class NewYearShow {
    private NewYearShow() {}

    private static final String ID = "fx_fireworks";
    private static final int[] COLORS = {0xFF4F5E, 0x45E06A, 0xFFC83A, 0x4FB6FF, 0xC77BFF, 0xFF7AD1, 0xFFF4D0};
    /** 3x5 dot font for the digits, one row per 3 bits, top row first. */
    private static final int[] DIGITS = {0x7B6F, 0x2C97, 0x73E7, 0x73CF, 0x5BC9, 0x79CF, 0x79EF, 0x7249, 0x7BEF, 0x7BCF};

    /** Set by the game test to pretend it is another moment. */
    public static LocalDateTime testNow;
    private static int bursts, texts;

    private static final class Rocket {
        double x, y, z, top;
        int rgb, kind;
    }

    private static final List<Rocket> ROCKETS = new ArrayList<>();
    private static ClientLevel world;
    private static boolean wasOn;
    private static int wait, textIn = -1, greetedYear;

    public static int bursts() {
        return bursts;
    }

    public static int texts() {
        return texts;
    }

    private static LocalDateTime now() {
        return testNow != null ? testNow : LocalDateTime.now();
    }

    /** The year being celebrated: the next one, or this one during the first days of January. */
    private static int year(LocalDateTime t) {
        return t.getMonthValue() == 1 ? t.getYear() : t.getYear() + 1;
    }

    /** The first quarter of an hour of the new year. */
    private static boolean midnight(LocalDateTime t) {
        return t.getDayOfYear() == 1 && t.getHour() == 0 && t.getMinute() < 15;
    }

    static void tick(ClientLevel level, Minecraft mc) {
        VisualsConfig cfg = VisualsConfig.get();
        boolean on = cfg.enabled && cfg.xmas.on(ID) && mc.player != null;
        if (!on || level != world) {
            ROCKETS.clear();
            world = level;
            wasOn = false;
            textIn = -1;
            if (!on) return;
        }
        XmasConfig.Opt o = cfg.xmas.get(ID);
        Player me = mc.player;
        RandomSource r = level.random;
        LocalDateTime t = now();
        boolean finale = midnight(t);
        if (!wasOn) {
            wasOn = true;
            wait = 5;
            textIn = 50;
        }
        // Indoors there is no sky to look at.
        boolean sky = level.canSeeSky(BlockPos.containing(me.getX(), me.getEyeY(), me.getZ()));
        if (finale && greetedYear != year(t)) {
            greetedYear = year(t);
            textIn = 1;
        }
        if (textIn > 0 && --textIn == 0 && sky) writeYear(level, me, o, year(t));

        if (sky && --wait <= 0) {
            wait = Math.max(5, Math.round((finale ? 8 : 34) / o.intensity) + r.nextInt(6));
            launch(level, me, o, r);
        }
        for (int i = ROCKETS.size() - 1; i >= 0; i--) {
            Rocket k = ROCKETS.get(i);
            k.y += 0.9 * o.speed;
            spark(level, Shape.GLOW, k.x, k.y, k.z, 0, -0.04, 0, 0xFFD890, 0.22f, 9, o.opacity, 0f, 0.9f);
            if (k.y >= k.top) {
                ROCKETS.remove(i);
                explode(level, k, o, r);
            }
        }
    }

    private static double distance() {
        return Math.min(VisualsConfig.get().effectDistance * 0.7, 30);
    }

    private static void launch(ClientLevel level, Player me, XmasConfig.Opt o, RandomSource r) {
        // Mostly in front of the player, so the show is seen.
        double a = Math.toRadians(me.getYRot() + (r.nextDouble() - 0.5) * 130);
        double d = distance() * (0.75 + r.nextDouble() * 0.25);
        Rocket k = new Rocket();
        k.x = me.getX() - Math.sin(a) * d;
        k.z = me.getZ() + Math.cos(a) * d;
        k.y = me.getY() + 1;
        k.top = me.getY() + 10 + r.nextDouble() * 9;
        k.rgb = o.rgb(COLORS[r.nextInt(COLORS.length)]);
        k.kind = r.nextInt(5);
        ROCKETS.add(k);
        sound(level, k.x, k.y, k.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9f + r.nextFloat() * 0.2f);
    }

    private static void explode(ClientLevel level, Rocket k, XmasConfig.Opt o, RandomSource r) {
        bursts++;
        int n = Math.round(70 * VisualsConfig.get().xmas.q());
        float size = 0.24f * o.size;
        // Flat shapes are drawn in the plane facing the camera.
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        double dx = k.x - cam.x, dz = k.z - cam.z, len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        double rx = -dz / len, rz = dx / len;
        int second = o.rgb(COLORS[r.nextInt(COLORS.length)]);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n, vx, vy, vz;
            float grav = 0.12f, friction = 0.9f;
            int life = 30 + r.nextInt(14), rgb = k.rgb;
            Shape shape = Shape.SPARKLE;
            if (k.kind == 1 || k.kind == 2) {
                double px, py;
                if (k.kind == 1) { // heart
                    double s = Math.sin(a);
                    px = s * s * s;
                    py = (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a)) / 16.0;
                } else { // five pointed star
                    double f = (a / (Math.PI * 2) * 5) % 1.0;
                    double rad = 0.45 + 0.55 * Math.abs(f - 0.5) * 2;
                    px = Math.sin(a) * rad;
                    py = Math.cos(a) * rad;
                }
                vx = rx * px * 0.55;
                vy = py * 0.55;
                vz = rz * px * 0.55;
                grav = 0.03f;
            } else {
                double[] d = ru.winlaunch.visuals.Fx.sphere(r);
                double sp = k.kind == 3 ? 0.55 : 0.25 + r.nextDouble() * 0.35;
                vx = d[0] * sp;
                vy = d[1] * sp;
                vz = d[2] * sp;
                if (k.kind == 0 && i % 2 == 0) rgb = second;
                if (k.kind == 3) shape = Shape.STAR; // hollow ring-like shell
                if (k.kind == 4) { // golden willow that droops
                    rgb = o.rgb(0xFFD27A);
                    shape = Shape.GLOW;
                    grav = 0.35f;
                    friction = 0.92f;
                    life += 22;
                }
            }
            spark(level, shape, k.x, k.y, k.z, vx, vy, vz, rgb, size, life, o.opacity, grav, friction);
        }
        spark(level, Shape.GLOW, k.x, k.y, k.z, 0, 0, 0, k.rgb, 2.6f * o.size, 8, 0.7f * o.opacity, 0f, 1f);
        sound(level, k.x, k.y, k.z, SoundEvents.FIREWORK_ROCKET_BLAST, 0.85f + r.nextFloat() * 0.3f);
        if (r.nextBoolean()) sound(level, k.x, k.y, k.z, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f);
    }

    private static void writeYear(ClientLevel level, Player me, XmasConfig.Opt o, int year) {
        texts++;
        String s = Integer.toString(year);
        double a = Math.toRadians(me.getYRot()), d = distance();
        double fx = -Math.sin(a), fz = Math.cos(a), rx = -fz, rz = fx, cell = 0.85;
        double cx = me.getX() + fx * d, cz = me.getZ() + fz * d, top = me.getY() + 17;
        double left = -(s.length() * 4 - 1) * cell / 2;
        for (int c = 0; c < s.length(); c++) {
            int bits = DIGITS[s.charAt(c) - '0'];
            for (int row = 0; row < 5; row++) {
                for (int col = 0; col < 3; col++) {
                    if ((bits >> (14 - row * 3 - col) & 1) == 0) continue;
                    double off = left + (c * 4 + col) * cell;
                    spark(level, Shape.STAR, cx + rx * off, top - row * cell, cz + rz * off, 0, -0.008, 0,
                        o.rgb(COLORS[(c * 2 + 2) % COLORS.length]), 0.42f * o.size, 110, o.opacity, 0f, 1f);
                }
            }
        }
        sound(level, cx, top, cz, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f);
    }

    private static void spark(ClientLevel level, Shape shape, double x, double y, double z, double vx, double vy,
                              double vz, int rgb, float size, int life, float alpha, float gravity, float friction) {
        GlowParticle.spawn(level, shape, x, y, z, vx, vy, vz, rgb, size, life, Math.max(0.05f, Math.min(alpha, 1f)),
            gravity, friction, 2.2f);
    }

    private static void sound(ClientLevel level, double x, double y, double z, SoundEvent e, float pitch) {
        level.playLocalSound(x, y, z, e, SoundSource.AMBIENT, 2.5f, pitch, false);
    }

    /** The countdown of the last day of the year and the greeting after midnight. */
    static void hud(GuiGraphics gui, Minecraft mc) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.xmas.on(ID) || mc.player == null || mc.screen != null || mc.options.hideGui) return;
        LocalDateTime t = now();
        boolean ru = mc.options.languageCode.startsWith("ru");
        String text;
        if (midnight(t)) {
            text = (ru ? "С Новым годом, " : "Happy New Year, ") + year(t) + "!";
        } else if (t.getMonthValue() == 12 && t.getDayOfMonth() == 31) {
            long s = Duration.between(t, LocalDateTime.of(t.getYear() + 1, 1, 1, 0, 0)).getSeconds();
            text = (ru ? "До Нового года " : "New Year in ") + String.format("%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        } else {
            return;
        }
        int w = mc.font.width(text), x = (gui.guiWidth() - w) / 2, y = gui.guiHeight() / 5;
        gui.fill(x - 6, y - 4, x + w + 6, y + 12, 0xA0101420);
        gui.fill(x - 6, y + 12, x + w + 6, y + 13, 0xFFFFC83A);
        gui.drawString(mc.font, text, x, y, 0xFFFFFFFF, true);
    }
}
