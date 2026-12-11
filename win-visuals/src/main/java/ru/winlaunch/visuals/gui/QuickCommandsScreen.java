package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static ru.winlaunch.visuals.gui.Ui.*;

/**
 * Quick commands: one tap runs one or more chat commands as the player (operator rights are needed).
 * To add a command, add one line to {@link #ENTRIES}: group, id (lang key {@code winvisuals.gui.qc.<id>}),
 * icon name, and the commands without the leading slash.
 */
public class QuickCommandsScreen extends Screen {
    private record Entry(String group, String id, String icon, String... commands) {}

    private static final List<Entry> ENTRIES = List.of(
        new Entry("mode", "survival", "cube", "gamemode survival"),
        new Entry("mode", "creative", "star", "gamemode creative"),
        new Entry("mode", "adventure", "arrow_up", "gamemode adventure"),
        new Entry("mode", "spectator", "monitor", "gamemode spectator"),
        new Entry("time", "day", "sun", "time set day"),
        // Strength V (amplifier 4) for 10 hours = 36000 seconds.
        new Entry("effects", "strength", "bolt", "effect give @s minecraft:strength 36000 4"),
        // Night vision with no end, particles hidden.
        new Entry("effects", "nightvision", "moon", "effect give @s minecraft:night_vision infinite 0 true")
    );

    private static final int COLUMNS = 4;

    private String flash = "";
    private long flashUntil;

    public QuickCommandsScreen() {
        super(Component.literal("Quick commands"));
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui.qc." + key);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int pw() {
        return Math.min(width - 16, 330);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int btnH() {
        return height < 250 ? 30 : 38;
    }

    /** Group names in the order they first appear. */
    private List<String> groups() {
        List<String> out = new ArrayList<>();
        for (Entry e : ENTRIES) {
            if (!out.contains(e.group)) out.add(e.group);
        }
        return out;
    }

    private int groupRows(String group) {
        int n = 0;
        for (Entry e : ENTRIES) {
            if (e.group.equals(group)) n++;
        }
        return (n + COLUMNS - 1) / COLUMNS;
    }

    private int contentHeight() {
        int h = 0;
        for (String g : groups()) h += 14 + groupRows(g) * (btnH() + 4) + 6;
        return h;
    }

    private int top() {
        return Math.max(40, (height - contentHeight() - 40) / 2 + 34);
    }

    /** Returns {x, y, w, h} of the button for an entry. */
    private int[] rect(Entry target) {
        int pw = pw(), px = px();
        int gap = 4, bw = (pw - 20 - gap * (COLUMNS - 1)) / COLUMNS;
        int y = top();
        for (String g : groups()) {
            y += 14;
            int i = 0;
            for (Entry e : ENTRIES) {
                if (!e.group.equals(g)) continue;
                if (e == target) {
                    return new int[] {px + 10 + (i % COLUMNS) * (bw + gap), y + (i / COLUMNS) * (btnH() + 4), bw, btnH()};
                }
                i++;
            }
            y += groupRows(g) * (btnH() + 4) + 6;
        }
        return new int[] {0, 0, 0, 0};
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x90000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g, mx, my, pt);
        int px = px(), pw = pw();
        int top = top();
        int ph = contentHeight() + 34;
        int py = top - 34;
        panel(g, FILL, px, py, pw, ph, 10, 0xE00B0C12);
        panel(g, STROKE, px, py, pw, ph, 10, 0x55FFFFFF);
        icon(g, "bolt", px + 10, py + 8, 14, ACCENT);
        g.drawString(font, t("title"), px + 30, py + 11, TEXT, true);
        int cs = 18;
        int cx = px + pw - cs - 8, cy = py + 6;
        button(g, cx, cy, cs, cs, inside(mx, my, cx, cy, cs, cs), 0);
        icon(g, "close", cx + 4, cy + 4, 10, TEXT);

        int y = top;
        for (String grp : groups()) {
            g.drawString(font, t("group." + grp), px + 12, y + 1, TEXT_DIM, false);
            for (Entry e : ENTRIES) {
                if (!e.group.equals(grp)) continue;
                int[] r = rect(e);
                boolean hot = inside(mx, my, r[0], r[1], r[2], r[3]);
                button(g, r[0], r[1], r[2], r[3], hot, hot ? 0xCC9B6BFF : 0);
                int ic = 14;
                icon(g, e.icon, r[0] + r[2] / 2 - ic / 2, r[1] + 5, ic, hot ? 0xFFFFFFFF : TEXT);
                String label = t(e.id);
                while (font.width(label) > r[2] - 4 && label.length() > 2) label = label.substring(0, label.length() - 1);
                g.drawString(font, label, r[0] + (r[2] - font.width(label)) / 2, r[1] + r[3] - 12, TEXT, false);
            }
            y += 14 + groupRows(grp) * (btnH() + 4) + 6;
        }
        if (System.currentTimeMillis() < flashUntil) {
            g.drawCenteredString(font, flash, width / 2, py + ph + 8, 0xFF8AF0B0);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int px = px(), pw = pw(), py = top() - 34;
        if (inside(mx, my, px + pw - 26, py + 6, 18, 18)) {
            onClose();
            return true;
        }
        for (Entry e : ENTRIES) {
            int[] r = rect(e);
            if (inside(mx, my, r[0], r[1], r[2], r[3])) {
                run(e);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void run(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return;
        for (String cmd : e.commands) mc.player.connection.sendCommand(cmd);
        flash = t("done") + ": " + t(e.id);
        flashUntil = System.currentTimeMillis() + 2500;
    }
}
