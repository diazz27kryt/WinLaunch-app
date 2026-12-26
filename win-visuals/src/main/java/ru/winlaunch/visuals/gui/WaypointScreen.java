package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.Waypoints;
import ru.winlaunch.visuals.Waypoints.Waypoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static ru.winlaunch.visuals.gui.Ui.*;

/** The list of waypoints: search, dimension filter, rows with direction and distance, add / edit / delete. */
public class WaypointScreen extends Screen {
    private static final String[] FILTERS = {"all", "overworld", "the_nether", "the_end"};
    private static final int DRAG_SLOP = 4;

    private final VisualsConfig cfg = VisualsConfig.get();
    private String query = "";
    private boolean searching;
    private int filter;
    private int scroll;
    private int selected = -1;
    private Waypoint preview;

    private boolean pressing, moved;
    private double pressX, pressY;
    private int pressScroll;

    public WaypointScreen() {
        super(Component.literal("Waypoints"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui.wp." + key);
    }

    // ------------------------------------------------------------------ layout

    private int w() {
        return Math.min(width - 16, 440);
    }

    private int x0() {
        return (width - w()) / 2;
    }

    private boolean compact() {
        return height < 250;
    }

    private int headH() {
        return compact() ? 32 : 46;
    }

    private int panelY() {
        return headH();
    }

    private int panelH() {
        return height - panelY() - 32;
    }

    private int listY() {
        return panelY() + 30;
    }

    private int listH() {
        return panelH() - 36;
    }

    private int rowH() {
        return cfg.wpScreenshot ? (compact() ? 30 : 38) : (compact() ? 26 : 30);
    }

    private int thumbH() {
        return rowH() - 8;
    }

    private int thumbW() {
        return thumbH() * 16 / 9;
    }

    private int rowStep() {
        return rowH() + 3;
    }

    private List<Waypoint> visibleList() {
        Minecraft mc = Minecraft.getInstance();
        List<Waypoint> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (Waypoint wp : Waypoints.inWorld(mc)) {
            if (filter > 0 && !FILTERS[filter].equals(wp.dim)) continue;
            if (!q.isEmpty() && !wp.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(wp);
        }
        return out;
    }

    private int maxScroll(int count) {
        return Math.max(0, count * rowStep() - listH());
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x90000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g, mx, my, pt);
        int x0 = x0(), w = w();
        boolean comp = compact();

        // Header.
        int ic = comp ? 16 : 24;
        icon(g, "pin", x0 + 2, 6, ic, ACCENT);
        glow(g, x0 - 8, 0, ic + 20, ic + 18, 0x309B6BFF);
        g.pose().pushMatrix();
        g.pose().translate(x0 + ic + 10, comp ? 6 : 8);
        g.pose().scale(comp ? 1.2f : 1.6f, comp ? 1.2f : 1.6f);
        g.drawString(font, "Waypoints", 0, 0, TEXT, true);
        g.pose().popMatrix();
        if (!comp) g.drawString(font, t("subtitle"), x0 + ic + 10, 28, TEXT_DIM, false);
        int cs = comp ? 20 : 26;
        int cx = x0 + w - cs, cy = 4;
        button(g, cx, cy, cs, cs, inside(mx, my, cx, cy, cs, cs), 0);
        icon(g, "close", cx + cs / 2 - 5, cy + cs / 2 - 5, 10, TEXT);

        // Panel.
        int py = panelY(), ph = panelH();
        panel(g, FILL, x0, py, w, ph, 10, 0xA0090A10);
        panel(g, STROKE, x0, py, w, ph, 10, 0x40FFFFFF);

        // Search + filter.
        int fw = Math.min(92, w / 4);
        int sx = x0 + 6, sy = py + 5, sw = w - fw - 18, sh = 20;
        panel(g, FILL, sx, sy, sw, sh, 8, 0xCC000000);
        panel(g, STROKE, sx, sy, sw, sh, 8, searching ? 0xCC9B6BFF : 0x40FFFFFF);
        icon(g, "search", sx + 6, sy + 5, 10, TEXT_DIM);
        boolean blink = searching && (System.currentTimeMillis() / 500) % 2 == 0;
        String shown = query.isEmpty() && !searching ? t("search") : query + (blink ? "_" : "");
        int maxText = sw - 26;
        while (font.width(shown) > maxText && shown.length() > 1) shown = shown.substring(1);
        g.drawString(font, shown, sx + 20, sy + 6, query.isEmpty() && !searching ? TEXT_DIM : TEXT, false);
        int fx = sx + sw + 6;
        boolean hotF = inside(mx, my, fx, sy, fw, sh);
        button(g, fx, sy, fw, sh, hotF, 0);
        String flabel = t("filter." + FILTERS[filter]);
        g.drawString(font, flabel, fx + 8, sy + 6, TEXT, false);
        Waypoints.fillTriangle(g, fx + fw - 14, sy + 8, fx + fw - 6, sy + 8, fx + fw - 10, sy + 12, TEXT);

        // List.
        List<Waypoint> list = visibleList();
        scroll = Math.max(0, Math.min(scroll, maxScroll(list.size())));
        int ly = listY(), lh = listH();
        int lx = x0 + 6, lw = w - 12 - 6;
        g.enableScissor(x0, ly, x0 + w, ly + lh);
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        String dim = Waypoints.dimKey(mc);
        float partial = pt;
        for (int i = 0; i < list.size(); i++) {
            int ry = ly + i * rowStep() - scroll;
            if (ry + rowH() < ly || ry > ly + lh) continue;
            drawRow(g, list.get(i), i, lx, ry, lw, mx, my, p, dim, partial);
        }
        if (list.isEmpty()) {
            String empty = t("empty");
            g.drawString(font, empty, x0 + (w - font.width(empty)) / 2, ly + lh / 2 - 4, TEXT_DIM, false);
        }
        g.disableScissor();

        // Scrollbar.
        int max = maxScroll(list.size());
        if (max > 0) {
            int bx = x0 + w - 7, bh = Math.max(16, lh * lh / (lh + max));
            int by = ly + (int) ((lh - bh) * (scroll / (float) max));
            panel(g, FILL, bx, ly, 3, lh, 2, 0x30FFFFFF);
            panel(g, FILL, bx, by, 3, bh, 2, 0xAAB8A4FF);
        }

        // Bottom buttons.
        int bw = Math.min(150, w - 100), bh2 = 22, by2 = height - 28;
        boolean hotAdd = inside(mx, my, x0, by2, bw, bh2);
        button(g, x0, by2, bw, bh2, hotAdd, 0xCC9B6BFF);
        if (hotAdd) glow(g, x0 - 6, by2 - 6, bw + 12, bh2 + 12, 0x309B6BFF);
        icon(g, "plus", x0 + 10, by2 + 5, 12, TEXT);
        g.drawString(font, t("add"), x0 + 28, by2 + 7, TEXT, false);
        int frx = x0 + bw + 6, frw = Math.min(70, w - bw - 66);
        button(g, frx, by2, frw, 22, inside(mx, my, frx, by2, frw, 22), 0);
        String friendsLabel = I18n.get("winvisuals.gui.fr.tab.friends");
        g.drawString(font, friendsLabel, frx + (frw - font.width(friendsLabel)) / 2, by2 + 7, TEXT, false);
        int gx = x0 + w - 2 * 26 - 4, gy = by2;
        button(g, gx, gy, 24, 22, inside(mx, my, gx, gy, 24, 22), 0);
        icon(g, "gear", gx + 6, gy + 5, 12, TEXT);
        int pxx = x0 + w - 24, pyy = by2;
        button(g, pxx, pyy, 24, 22, inside(mx, my, pxx, pyy, 24, 22), 0);
        g.fill(pxx + 6, pyy + 5, pxx + 18, pyy + 17, 0xFF000000 | VisualsConfig.hex(cfg.wpNewColor, 0x9B6BFF));
        g.renderOutline(pxx + 6, pyy + 5, 12, 12, 0xCCFFFFFF);

        if (preview != null) {
            net.minecraft.resources.Identifier shot = Waypoints.shotTexture(preview);
            g.fill(0, 0, width, height, 0xD0000000);
            if (shot != null) {
                int prw = Math.min(width - 24, (height - 40) * 16 / 9), prh = prw * 9 / 16;
                int pxx2 = (width - prw) / 2, pyy2 = (height - prh) / 2;
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, shot, pxx2, pyy2, 0f, 0f, prw, prh, prw, prh, prw, prh, 0xFFFFFFFF);
                g.renderOutline(pxx2 - 1, pyy2 - 1, prw + 2, prh + 2, 0x88FFFFFF);
                g.drawString(font, preview.name, pxx2, pyy2 - 12, TEXT, true);
            }
        }
        super.render(g, mx, my, pt);
    }

    private void drawRow(GuiGraphics g, Waypoint wp, int index, int x, int y, int w, int mx, int my,
                         LocalPlayer p, String dim, float partial) {
        float alpha = wp.visible ? 1f : 0.45f;
        int h = rowH();
        boolean sel = index == selected;
        boolean hot = inside(mx, my, x, y, w, h) && inside(mx, my, 0, listY(), width, listH());
        int rgb = wp.rgb();
        panel(g, FILL, x, y, w, h, 8, a(hot ? 0xB01C1C26 : 0xA0101118, alpha));
        panel(g, STROKE, x, y, w, h, 8, a(sel ? 0xFFB8A4FF : 0x33FFFFFF, alpha));
        if (sel) glow(g, x - 4, y - 5, w + 8, h + 10, 0x209B6BFF);

        Waypoints.diamond(g, x + 17, y + h / 2, 7, a(0xFF000000 | rgb, alpha));
        Waypoints.diamond(g, x + 17, y + h / 2, 3, a(0x66FFFFFF, alpha));
        int tx = x + 32;
        if (cfg.wpScreenshot) {
            int tw = thumbW(), th = thumbH(), ty = y + 4;
            net.minecraft.resources.Identifier shot = Waypoints.shotTexture(wp);
            if (shot != null) {
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, shot, tx, ty, 0f, 0f, tw, th, tw, th, tw, th, a(0xFFFFFFFF, alpha));
            } else {
                g.fill(tx, ty, tx + tw, ty + th, a(0xFF0A0B10, alpha));
                icon(g, "pin", tx + tw / 2 - 5, ty + th / 2 - 5, 10, a(0x55FFFFFF, alpha));
            }
            g.renderOutline(tx, ty, tw, th, a(0x55FFFFFF, alpha));
            tx += tw + 6;
        }
        g.drawString(font, wp.name, tx, y + (h >= 34 ? 9 : (h >= 30 ? 6 : 4)), a(TEXT, alpha), false);
        String coords = "X: " + wp.x + "  Y: " + wp.y + "  Z: " + wp.z;
        g.drawString(font, coords, tx, y + (h >= 34 ? 21 : (h >= 30 ? 17 : 14)), a(TEXT_DIM, alpha), false);

        int bs = 20;
        int delX = x + w - bs - 5, edX = delX - bs - 4, by = y + (h - bs) / 2;
        int dx = edX - 6;
        if (wp.dim.equals(dim) && p != null) {
            double ang = Waypoints.relativeAngle(p, wp, partial);
            String d = Waypoints.distanceText(Waypoints.distance(p, wp));
            int tw = font.width(d);
            g.drawString(font, d, dx - tw, y + h / 2 - 4, a(0xFF000000 | brighten(rgb), alpha), false);
            Waypoints.arrow(g, dx - tw - 12, y + h / 2, 6f, ang, a(0xFF000000 | rgb, alpha));
        } else {
            String d = t("dim." + wp.dim);
            g.drawString(font, d, dx - font.width(d), y + h / 2 - 4, a(TEXT_DIM, alpha), false);
        }
        button(g, edX, by, bs, bs, inside(mx, my, edX, by, bs, bs), 0);
        icon(g, "pencil", edX + 5, by + 5, 10, a(TEXT, alpha));
        boolean hotDel = inside(mx, my, delX, by, bs, bs);
        button(g, delX, by, bs, bs, hotDel, hotDel ? 0xCCFF5C6A : 0);
        icon(g, "trash", delX + 5, by + 5, 10, a(hotDel ? 0xFFFF8A94 : TEXT, alpha));
    }

    private static int brighten(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 255) + 40), g = Math.min(255, ((rgb >> 8) & 255) + 40), b = Math.min(255, (rgb & 255) + 40);
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        if (preview != null) {
            preview = null;
            return true;
        }
        double mx = event.x(), my = event.y();
        int x0 = x0(), w = w();
        int cs = compact() ? 20 : 26;
        if (inside(mx, my, x0 + w - cs, 4, cs, cs)) {
            onClose();
            return true;
        }
        int py = panelY();
        int fw = Math.min(92, w / 4);
        int sx = x0 + 6, sy = py + 5, sw = w - fw - 18, sh = 20;
        searching = inside(mx, my, sx, sy, sw, sh);
        if (searching) return true;
        if (inside(mx, my, sx + sw + 6, sy, fw, sh)) {
            filter = (filter + 1) % FILTERS.length;
            scroll = 0;
            return true;
        }
        int bw = Math.min(150, w - 100), by2 = height - 28;
        if (inside(mx, my, x0, by2, bw, 22)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                Waypoint wp = Waypoints.addHere(mc, null);
                if (wp != null) {
                    wp.color = cfg.wpNewColor;
                    Waypoints.save();
                    if (cfg.wpScreenshot) {
                        mc.setScreen(null);
                        Waypoints.requestShot(wp, () -> mc.setScreen(new WaypointEditScreen(new WaypointScreen(), wp)));
                    } else {
                        mc.setScreen(new WaypointEditScreen(this, wp));
                    }
                }
            }
            return true;
        }
        if (inside(mx, my, x0 + bw + 6, by2, Math.min(70, w - bw - 66), 22)) {
            minecraft.setScreen(new FriendScreen());
            return true;
        }
        if (inside(mx, my, x0 + w - 2 * 26 - 4, by2, 24, 22)) {
            minecraft.setScreen(new WinVisualsScreen().openTab("waypoints"));
            return true;
        }
        if (inside(mx, my, x0 + w - 24, by2, 24, 22)) {
            minecraft.setScreen(new ColorPickerScreen(this, () -> cfg.wpNewColor, v -> {
                cfg.wpNewColor = v;
                cfg.save();
            }));
            return true;
        }
        if (inside(mx, my, x0, listY(), w, listH())) {
            pressing = true;
            moved = false;
            pressX = mx;
            pressY = my;
            pressScroll = scroll;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (pressing) {
            if (!moved && Math.abs(event.y() - pressY) > DRAG_SLOP) moved = true;
            if (moved) {
                scroll = pressScroll - (int) Math.round(event.y() - pressY);
                scroll = Math.max(0, Math.min(scroll, maxScroll(visibleList().size())));
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pressing) {
            pressing = false;
            if (!moved) clickList(event.x(), event.y());
            return true;
        }
        return super.mouseReleased(event);
    }

    private void clickList(double mx, double my) {
        List<Waypoint> list = visibleList();
        int x0 = x0(), w = w();
        int lx = x0 + 6, lw = w - 12 - 6;
        for (int i = 0; i < list.size(); i++) {
            int ry = listY() + i * rowStep() - scroll;
            if (!inside(mx, my, lx, ry, lw, rowH())) continue;
            Waypoint wp = list.get(i);
            int tx0 = lx + 32;
            if (cfg.wpScreenshot && wp.shot && inside(mx, my, tx0, ry + 4, thumbW(), thumbH())) {
                preview = wp;
                return;
            }
            int bs = 20, delX = lx + lw - bs - 5, edX = delX - bs - 4;
            if (inside(mx, my, delX, ry + (rowH() - bs) / 2, bs, bs)) {
                Waypoints.remove(wp);
                selected = -1;
            } else if (inside(mx, my, edX, ry + (rowH() - bs) / 2, bs, bs)) {
                minecraft.setScreen(new WaypointEditScreen(this, wp));
            } else if (selected == i) {
                wp.visible = !wp.visible;
                Waypoints.save();
            } else {
                selected = i;
            }
            return;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(maxScroll(visibleList().size()), scroll - (int) Math.round(scrollY * 18)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searching && event.key() == GLFW.GLFW_KEY_BACKSPACE) {
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
            scroll = 0;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!searching) return super.charTyped(event);
        if (query.length() < 24) query += event.codepointAsString();
        scroll = 0;
        return true;
    }
}
