package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Compact "island" at the top centre of the screen: mod name, FPS, Moscow time and, when the device
 * exposes it, the battery charge.
 */
public final class Island {
    private static final ZoneOffset MSK = ZoneOffset.ofHours(3);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Path[] BATTERY_FILES = {
        Path.of("/sys/class/power_supply/battery/capacity"),
        Path.of("/sys/class/power_supply/BAT0/capacity"),
        Path.of("/sys/class/power_supply/BAT1/capacity")
    };

    private static int battery = -1;
    private static long batteryReadAt = 0;

    private Island() {}

    /** Battery percent, or -1 when it cannot be read. Re-read every 15 seconds. */
    private static int battery() {
        long now = System.currentTimeMillis();
        if (now - batteryReadAt < 15_000L) return battery;
        batteryReadAt = now;
        battery = -1;
        for (Path p : BATTERY_FILES) {
            try {
                if (Files.isReadable(p)) {
                    int v = Integer.parseInt(Files.readString(p).trim());
                    if (v >= 0 && v <= 100) {
                        battery = v;
                        break;
                    }
                }
            } catch (Exception ignored) {
                // not readable on this device, keep -1
            }
        }
        return battery;
    }

    public static void render(GuiGraphics gui, Minecraft mc) {
        String name = "WinVisuals";
        String fps = Math.round(PerfGovernor.fps()) + " fps";
        int ping = -1;
        if (mc.getConnection() != null && mc.player != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        String ms = (ping < 0 ? 0 : ping) + " ms";
        String time = OffsetDateTime.now(MSK).format(TIME);
        int bat = battery();
        String charge = bat >= 0 ? bat + "%" : null;

        int h = 18;
        int gap = 7;
        int logo = 12;
        int dotW = 3;
        // first pill: logo, name, fps, ping
        int w1 = 6 + logo + 6 + mc.font.width(name) + gap + dotW + gap + mc.font.width(fps) + gap + dotW + gap + mc.font.width(ms) + 9;
        // second pill: clock and time (and battery when the device shows it)
        int w2 = 8 + 9 + 5 + mc.font.width(time) + 9 + (charge != null ? gap + dotW + gap + mc.font.width(charge) : 0);
        int between = 5;
        int total = w1 + between + w2;
        int x = (gui.guiWidth() - total) / 2;
        int y = 5;

        long t = mc.level == null ? 0L : mc.level.getGameTime();
        int accent = 0xFF000000 | Palette.rgb(t, 0f);
        int soft = 0xFF8A90A2;
        int ty = y + (h - 8) / 2;

        pill(gui, x - 1, y - 1, w1 + 2, h + 2, 0x33FFFFFF);
        pill(gui, x, y, w1, h, 0xEE0B0D14);
        // logo: rounded accent square with a W
        int lx = x + 6, ly = y + (h - logo) / 2;
        gui.fill(lx + 1, ly, lx + logo - 1, ly + logo, accent);
        gui.fill(lx, ly + 1, lx + logo, ly + logo - 1, accent);
        gui.drawString(mc.font, "W", lx + 3, ly + 2, 0xFFFFFFFF, false);
        int cx = lx + logo + 6;
        gui.drawString(mc.font, name, cx, ty, 0xFFFFFFFF, true);
        cx += mc.font.width(name) + gap;
        cx = dot(gui, cx, y, h, gap);
        gui.drawString(mc.font, fps, cx, ty, soft, false);
        cx += mc.font.width(fps) + gap;
        cx = dot(gui, cx, y, h, gap);
        gui.drawString(mc.font, ms, cx, ty, soft, false);

        int x2 = x + w1 + between;
        pill(gui, x2 - 1, y - 1, w2 + 2, h + 2, 0x33FFFFFF);
        pill(gui, x2, y, w2, h, 0xEE0B0D14);
        int kx = x2 + 8, ky = y + (h - 9) / 2;
        clock(gui, kx, ky, accent);
        cx = kx + 9 + 5;
        gui.drawString(mc.font, time, cx, ty, 0xFFFFFFFF, false);
        cx += mc.font.width(time) + gap;
        if (charge != null) {
            cx = dot(gui, cx, y, h, gap);
            gui.drawString(mc.font, charge, cx, ty, bat <= 15 ? 0xFFFF6B6B : 0xFF8FE8B0, false);
        }
    }

    private static int dot(GuiGraphics gui, int x, int y, int h, int gap) {
        gui.fill(x, y + h / 2 - 1, x + 2, y + h / 2 + 1, 0x66FFFFFF);
        return x + 2 + gap;
    }

    /** A small round clock face with two hands, drawn with rectangles. */
    private static void clock(GuiGraphics gui, int x, int y, int color) {
        int[][] ring = {{3, 0}, {4, 0}, {5, 0}, {2, 1}, {6, 1}, {1, 2}, {7, 2}, {0, 3}, {8, 3}, {0, 4}, {8, 4}, {0, 5}, {8, 5},
            {1, 6}, {7, 6}, {2, 7}, {6, 7}, {3, 8}, {4, 8}, {5, 8}};
        for (int[] p : ring) gui.fill(x + p[0], y + p[1], x + p[0] + 1, y + p[1] + 1, color);
        gui.fill(x + 4, y + 2, x + 5, y + 5, color);
        gui.fill(x + 5, y + 4, x + 7, y + 5, color);
    }

    private static int separator(GuiGraphics gui, int x, int y, int h, int gap) {
        gui.fill(x, y + 4, x + 1, y + h - 4, 0x44FFFFFF);
        return x + 1 + gap;
    }

    /** Filled rectangle with fully rounded ends. */
    private static void pill(GuiGraphics gui, int x, int y, int w, int h, int color) {
        int r = h / 2;
        for (int i = 0; i < h; i++) {
            double dy = (i + 0.5) - r;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            gui.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
        }
    }
}
