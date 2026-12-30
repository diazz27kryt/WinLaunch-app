package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import ru.winlaunch.visuals.gui.HudKit;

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

    private static final net.minecraft.resources.Identifier LOGO =
        net.minecraft.resources.Identifier.fromNamespaceAndPath("winvisuals", "textures/gui/logo.png");

    private static int ping(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return 0;
        var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : Math.max(0, info.getLatency());
    }

    /** Top-centre watermark: a glass pill with the logo, name, FPS and ping, and a small one with time and nickname. */
    public static void render(GuiGraphics gui, Minecraft mc) {
        if (VisualsConfig.get().compactWatermark) {
            compact(gui, mc);
            return;
        }
        final float sc = 0.82f;
        final int h = 18, y = 6, pad = 8, gap = 6;
        String nick = mc.player == null ? mc.getUser().getName() : mc.player.getName().getString();
        String fps = Math.round(PerfGovernor.fps()) + " fps";
        String ms = ping(mc) + " ms";
        String time = OffsetDateTime.now(MSK).format(TIME);
        int bat = battery();

        long t = mc.level == null ? 0L : mc.level.getGameTime();
        int accent = 0xFF000000 | Palette.rgb(t, 0f);
        int soft = 0xFF8A90A2;

        String win = "Win", vis = "Visuals";
        int logoH = 11, logoW = Math.round(logoH * 256f / 104f);
        int wWin = HudKit.textWidth(win, sc) + 1, wVis = HudKit.textWidth(vis, sc);
        int wFps = HudKit.textWidth(fps, sc), wMs = HudKit.textWidth(ms, sc);
        int sep = gap * 2 + 2;
        int leftW = pad + logoW + 5 + wWin + wVis + sep + wFps + sep + wMs + pad;

        String tail = bat >= 0 ? time + "  " + bat + "%" : time;
        int wTail = HudKit.textWidth(tail, sc), wNick = HudKit.textWidth(nick, sc);
        int rightW = pad + wNick + sep + wTail + pad;

        int total = leftW + 4 + rightW;
        int x = (gui.guiWidth() - total) / 2;
        int ty = y + HudKit.textY(h, sc);

        HudKit.glass(gui, x, y, leftW, h);
        int cx = x + pad;
        HudKit.image(gui, LOGO, cx, y + (h - logoH) / 2, logoW, logoH, 256, 104, 0xFFFFFFFF);
        cx += logoW + 5;
        HudKit.text(gui, win, cx, ty, 0xFFF4F6FB, sc);
        HudKit.text(gui, win, cx + 1, ty, 0xFFF4F6FB, sc);
        cx += wWin;
        HudKit.text(gui, vis, cx, ty, 0xFF9AA0B2, sc);
        cx += wVis + gap;
        HudKit.dot(gui, cx, y + h / 2, 0x55FFFFFF);
        cx += gap + 2;
        HudKit.text(gui, fps, cx, ty, 0xFFE8ECF6, sc);
        cx += wFps + gap;
        HudKit.dot(gui, cx, y + h / 2, 0x55FFFFFF);
        cx += gap + 2;
        HudKit.text(gui, ms, cx, ty, 0xFFB4B8C6, sc);

        int rx = x + leftW + 4;
        HudKit.glass(gui, rx, y, rightW, h);
        cx = rx + pad;
        HudKit.text(gui, nick, cx, ty, accent, sc);
        cx += wNick + gap;
        HudKit.dot(gui, cx, y + h / 2, 0x55FFFFFF);
        cx += gap + 2;
        HudKit.text(gui, tail, cx, ty, bat >= 0 && bat <= 15 ? 0xFFFF6B6B : 0xFFB4B8C6, sc);
    }

    /** One small dark plate at the top centre: logo, WV, FPS and ping, split by thin lines. */
    private static void compact(GuiGraphics gui, Minecraft mc) {
        final float sc = 0.82f;
        final int h = 17, y = 5, pad = 7, gap = 6;
        final int logoH = 9, logoW = Math.round(logoH * 256f / 104f);
        String[] parts = {"WV", Math.round(PerfGovernor.fps()) + " fps", ping(mc) + "ms"};

        int w = pad + logoW + 4 + pad;
        for (String s : parts) w += HudKit.textWidth(s, sc);
        w += (parts.length - 1) * (gap * 2 + 1);
        int x = (gui.guiWidth() - w) / 2;
        int ty = y + HudKit.textY(h, sc);

        // Soft shadow, hairline rim, then the plate itself.
        HudKit.fill(gui, x - 2, y - 1, w + 4, h + 4, 7, 0x30000000);
        HudKit.fill(gui, x - 1, y - 1, w + 2, h + 2, 6, 0x24FFFFFF);
        HudKit.fill(gui, x, y, w, h, 5, 0xF20D0F14);

        int cx = x + pad;
        HudKit.image(gui, LOGO, cx, y + (h - logoH) / 2, logoW, logoH, 256, 104, 0xFFFFFFFF);
        cx += logoW + 4;
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                cx += gap;
                gui.fill(cx, y + 5, cx + 1, y + h - 5, 0x50FFFFFF);
                cx += 1 + gap;
            }
            HudKit.text(gui, parts[i], cx, ty, i == 0 ? 0xFFFFFFFF : 0xFFDDE0EA, sc);
            cx += HudKit.textWidth(parts[i], sc);
        }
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
