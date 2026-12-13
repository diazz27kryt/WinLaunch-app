package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/** Small slide-in plates when a module is switched on or off. They are only shown, nothing is sent anywhere. */
public final class Notifications {
    private static final long LIFE = 2600L;
    private static final long SLIDE = 220L;
    private static final long FADE = 400L;
    private static final int MAX = 4;

    private record Note(String text, boolean on, long at) {}

    private static final List<Note> NOTES = new ArrayList<>();
    private static boolean[] last;
    private static long shown = 0;

    private Notifications() {}

    /** Plates shown since start (used by the game test). */
    public static long shown() {
        return shown;
    }

    /** Puts a plate on the screen. */
    public static void push(String text, boolean on) {
        NOTES.add(new Note(text, on, System.currentTimeMillis()));
        while (NOTES.size() > MAX) NOTES.remove(0);
        shown++;
    }

    /** Watches the module switches; a change made in the menu, by command or key becomes a plate. */
    private static void watch(VisualsConfig cfg) {
        int n = ModuleList.ENTRIES.size();
        boolean[] now = new boolean[n];
        int changed = 0;
        for (int i = 0; i < n; i++) {
            now[i] = ModuleList.ENTRIES.get(i).on().test(cfg);
            if (last != null && last.length == n && now[i] != last[i]) changed++;
        }
        // A whole config loaded at once is not worth a wall of plates.
        if (last != null && last.length == n && changed > 0 && changed <= 3) {
            for (int i = 0; i < n; i++) {
                if (now[i] != last[i]) {
                    String name = ModuleList.name(ModuleList.ENTRIES.get(i));
                    push(name + " \u2014 " + I18n.get(now[i] ? "winvisuals.notify.on" : "winvisuals.notify.off"), now[i]);
                }
            }
        }
        last = now;
    }

    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg) {
        watch(cfg);
        long now = System.currentTimeMillis();
        NOTES.removeIf(n -> now - n.at() > LIFE);
        if (NOTES.isEmpty()) return;
        int h = 18;
        int y = g.guiHeight() - 90;
        for (int i = NOTES.size() - 1; i >= 0; i--) {
            Note n = NOTES.get(i);
            long age = now - n.at();
            float in = Math.min(1f, age / (float) SLIDE);
            float out = age > LIFE - FADE ? (LIFE - age) / (float) FADE : 1f;
            float eased = 1f - (1f - in) * (1f - in);
            int w = mc.font.width(n.text()) + 28;
            int x = g.guiWidth() - 6 - Math.round(w * eased);
            int a = Math.max(8, Math.round(255 * Math.max(0f, Math.min(1f, out))));
            int dot = (a << 24) | (n.on() ? 0x7CF29A : 0xFF6B6B);
            Island.pill(g, x - 1, y - 1, w + 2, h + 2, ((a * 0x44 / 255) << 24) | 0xFFFFFF);
            Island.pill(g, x, y, w, h, ((a * 0xE6 / 255) << 24) | 0x0A0C12);
            g.fill(x + 8, y + 7, x + 12, y + 11, dot);
            g.drawString(mc.font, n.text(), x + 18, y + 5, (a << 24) | 0xE8ECF6, false);
            y -= h + 4;
        }
    }
}
