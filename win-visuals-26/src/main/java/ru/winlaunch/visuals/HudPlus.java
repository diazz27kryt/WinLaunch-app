package ru.winlaunch.visuals;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import ru.winlaunch.visuals.gui.Modules;

/**
 * Small information overlays: a thin line with FPS, coordinates, time and ping, the list of enabled modules and
 * pop-up notifications. They only show things the client already knows. All of them are off by default.
 */
public final class HudPlus {
    private HudPlus() {}

    private static final int BACK = 0xB00B0E18;
    private static final int TEXT = 0xFFE8ECF6;
    private static final int DIM = 0xFFB4B8C6;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    /** Modules that are not listed: the master switch and the ones that are not about the game view. */
    private static boolean hiddenFromList(String id) {
        return id.equals("general") || id.equals("titlewall") || id.equals("hud") || id.equals("island");
    }

    // ------------------------------------------------------------------ notifications

    private static final class Note {
        final String text;
        final boolean on;
        int age;

        Note(String text, boolean on) {
            this.text = text;
            this.on = on;
        }
    }

    private static final int NOTE_LIFE = 70;
    private static final List<Note> NOTES = new ArrayList<>();
    private static final Map<String, Boolean> LAST = new HashMap<>();
    private static boolean primed;
    private static int framesDrawn;

    public static int framesDrawn() {
        return framesDrawn;
    }

    public static int noteCount() {
        return NOTES.size();
    }

    /** Shows a pop-up (only while notifications are on). */
    public static void push(String text, boolean on) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.notifications) return;
        NOTES.add(new Note(text, on));
        while (NOTES.size() > 5) NOTES.remove(0);
    }

    /** Called every client tick: ages pop-ups and notices modules that were switched. */
    public static void tick() {
        VisualsConfig cfg = VisualsConfig.get();
        NOTES.removeIf(n -> ++n.age > NOTE_LIFE);
        if (!cfg.enabled || !cfg.notifications) {
            primed = false;
            NOTES.clear();
            return;
        }
        boolean first = !primed;
        primed = true;
        for (Modules.Module m : Modules.all()) {
            if (!m.hasSwitch() || m.id.equals("general")) continue;
            boolean now = m.on.getAsBoolean();
            Boolean before = LAST.put(m.id, now);
            if (!first && before != null && before != now) push(m.name(), now);
        }
    }

    // ------------------------------------------------------------------ drawing

    public static void render(GuiGraphicsExtractor g, Minecraft mc, VisualsConfig cfg) {
        int w = mc.getWindow().getGuiScaledWidth();
        if (cfg.infoLine) infoLine(g, mc, cfg, w);
        if (cfg.moduleList) moduleList(g, mc, w);
        if (cfg.notifications) notes(g, mc, w, mc.getWindow().getGuiScaledHeight());
        framesDrawn++;
    }

    private static int accent(Minecraft mc) {
        return 0xFF000000 | Palette.rgb(mc.level == null ? 0L : mc.level.getGameTime(), 0f);
    }

    private static int ping(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return -1;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    private static void infoLine(GuiGraphicsExtractor g, Minecraft mc, VisualsConfig cfg, int w) {
        List<String> parts = new ArrayList<>();
        if (cfg.infoFps) parts.add(Math.round(PerfGovernor.fps()) + " FPS");
        if (cfg.infoCoords && mc.player != null) {
            parts.add(Math.round(mc.player.getX()) + " " + Math.round(mc.player.getY()) + " " + Math.round(mc.player.getZ()));
        }
        if (cfg.infoTime) parts.add(LocalTime.now().format(CLOCK));
        if (cfg.infoPing) {
            int p = ping(mc);
            parts.add(p < 0 ? "-- ms" : p + " ms");
        }
        if (parts.isEmpty()) return;
        String sep = "  |  ";
        int total = 0;
        for (int i = 0; i < parts.size(); i++) total += mc.font.width(parts.get(i)) + (i > 0 ? mc.font.width(sep) : 0);
        int x = (w - total) / 2 - 6;
        int y = cfg.showIsland ? 26 : 3;
        g.fill(x, y, x + total + 12, y + 12, BACK);
        g.fill(x, y + 11, x + total + 12, y + 12, accent(mc));
        int tx = x + 6;
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                g.drawString(mc.font, sep, tx, y + 2, DIM, false);
                tx += mc.font.width(sep);
            }
            g.drawString(mc.font, parts.get(i), tx, y + 2, TEXT, false);
            tx += mc.font.width(parts.get(i));
        }
    }

    /** Names of the modules that are on, widest first. */
    public static List<String> enabledNames() {
        List<String> names = new ArrayList<>();
        for (Modules.Module m : Modules.all()) {
            if (!m.hasSwitch() || hiddenFromList(m.id) || !m.on.getAsBoolean()) continue;
            names.add(m.name());
        }
        Minecraft mc = Minecraft.getInstance();
        names.sort((a, b) -> mc.font.width(b) - mc.font.width(a));
        return names;
    }

    private static void moduleList(GuiGraphicsExtractor g, Minecraft mc, int w) {
        List<String> names = enabledNames();
        int y = 4;
        int acc = accent(mc);
        for (String n : names) {
            int tw = mc.font.width(n);
            int x1 = w - 4, x0 = x1 - tw - 8;
            g.fill(x0, y, x1, y + 11, BACK);
            g.fill(x1 - 1, y, x1, y + 11, acc);
            g.drawString(mc.font, n, x0 + 4, y + 2, TEXT, false);
            y += 12;
            if (y > 200) break;
        }
    }

    private static void notes(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
        int y = h - 46;
        for (int i = NOTES.size() - 1; i >= 0; i--) {
            Note n = NOTES.get(i);
            String state = n.on ? "ON" : "OFF";
            String text = n.text + "  " + state;
            int tw = mc.font.width(text);
            float in = Math.min(1f, n.age / 6f);
            float out = Math.min(1f, (NOTE_LIFE - n.age) / 8f);
            float k = Math.max(0f, Math.min(in, out));
            int slide = Math.round((1f - in) * 30f);
            int a = Math.round(k * 255f);
            if (a < 6) continue;
            int x1 = w - 6 + slide, x0 = x1 - tw - 14;
            g.fill(x0, y, x1, y + 15, (Math.round(k * 0xB0) << 24) | 0x0B0E18);
            g.fill(x0, y, x0 + 2, y + 15, (a << 24) | (n.on ? 0x5CF2C0 : 0xFF6B8A));
            g.drawString(mc.font, text, x0 + 8, y + 4, (a << 24) | 0xE8ECF6, false);
            y -= 18;
        }
    }
}
