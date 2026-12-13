package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Compact "island" at the top centre of the screen: mod name, FPS, Moscow time and, when the device
 * exposes it, the battery charge.
 */
public final class Island {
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

    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("winvisuals", "textures/gui/logo.png");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int GLASS = 0xE60A0C12;
    private static final int EDGE = 0x44FFFFFF;

    /** Ping to the server in ms; 0 in a single-player world. */
    private static int ping(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null || mc.hasSingleplayerServer()) return 0;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : Math.max(0, info.getLatency());
    }

    /** Top-centre watermark: two glass pills. Left: logo and name. Right: FPS, ping, time, nickname. */
    public static void render(GuiGraphics gui, Minecraft mc) {
        String name = "WinVisuals";
        String nick = mc.player == null ? mc.getUser().getName() : mc.player.getName().getString();
        String[] parts = {
            Math.round(PerfGovernor.fps()) + " fps",
            ping(mc) + " ms",
            LocalTime.now().format(CLOCK),
            nick
        };
        int bat = battery();
        if (bat >= 0) parts = new String[] {parts[0], parts[1], parts[2], bat + "%", parts[3]};

        int h = 16, pad = 8, gap = 6, y = 5;
        int logoH = 10, logoW = Math.round(logoH * 256f / 106f);
        int leftW = pad - 2 + logoW + 5 + mc.font.width(name) + pad;
        int rightW = pad * 2;
        for (String part : parts) rightW += mc.font.width(part);
        rightW += (parts.length - 1) * (gap * 2 + 1);
        int total = leftW + 4 + rightW;
        int x = (gui.guiWidth() - total) / 2;

        long t = mc.level == null ? 0L : mc.level.getGameTime();
        int accent = 0xFF000000 | Palette.rgb(t, 0f);

        pill(gui, x - 1, y - 1, leftW + 2, h + 2, EDGE);
        pill(gui, x, y, leftW, h, GLASS);
        gui.blit(RenderPipelines.GUI_TEXTURED, LOGO, x + pad - 2, y + (h - logoH) / 2, 0f, 0f, logoW, logoH, 256, 106, 256, 106);
        gui.drawString(mc.font, name, x + pad - 2 + logoW + 5, y + 4, 0xFFF2F4FA, false);

        int rx = x + leftW + 4;
        pill(gui, rx - 1, y - 1, rightW + 2, h + 2, EDGE);
        pill(gui, rx, y, rightW, h, GLASS);
        int cx = rx + pad;
        for (int i = 0; i < parts.length; i++) {
            boolean last = i == parts.length - 1;
            int color = last ? accent : (bat >= 0 && i == 3 ? (bat <= 15 ? 0xFFFF6B6B : 0xFF8FE8B0) : (i == 0 ? 0xFFE8ECF6 : 0xFFB4B8C6));
            gui.drawString(mc.font, parts[i], cx, y + 4, color, false);
            cx += mc.font.width(parts[i]);
            if (!last) {
                cx += gap;
                cx = separator(gui, cx, y, h, gap);
            }
        }
    }

    private static String facing(Minecraft mc) {
        if (mc.player == null) return "";
        return switch (mc.player.getDirection()) {
            case NORTH -> "N";
            case SOUTH -> "S";
            case EAST -> "E";
            default -> "W";
        };
    }

    /** Glass pill above the hotbar with the player's own coordinates and facing. */
    public static void renderBottom(GuiGraphics gui, Minecraft mc) {
        if (mc.player == null) return;
        String text = Math.round(mc.player.getX()) + "x  " + Math.round(mc.player.getY()) + "y  "
            + Math.round(mc.player.getZ()) + "z  " + facing(mc);
        int h = 16, pad = 10;
        int w = pad * 2 + mc.font.width(text);
        int x = (gui.guiWidth() - w) / 2;
        int y = gui.guiHeight() - 64;
        pill(gui, x - 1, y - 1, w + 2, h + 2, EDGE);
        pill(gui, x, y, w, h, GLASS);
        gui.drawString(mc.font, text, x + pad, y + 4, 0xFFE8ECF6, false);
    }

    private static int separator(GuiGraphics gui, int x, int y, int h, int gap) {
        gui.fill(x, y + 4, x + 1, y + h - 4, 0x44FFFFFF);
        return x + 1 + gap;
    }

    /** Filled rectangle with fully rounded ends. */
    static void pill(GuiGraphics gui, int x, int y, int w, int h, int color) {
        int r = h / 2;
        for (int i = 0; i < h; i++) {
            double dy = (i + 0.5) - r;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            gui.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
        }
    }
}
