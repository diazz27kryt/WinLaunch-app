package ru.winlaunch.visuals.gui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.GameTuner;
import ru.winlaunch.visuals.HitEffects;
import ru.winlaunch.visuals.KillEffects;
import ru.winlaunch.visuals.PerfGovernor;
import ru.winlaunch.visuals.HitSounds;
import ru.winlaunch.visuals.Profiles;
import ru.winlaunch.visuals.TotemEffects;
import net.minecraft.client.input.CharacterEvent;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.VisualsConfig.ColorMode;
import ru.winlaunch.visuals.VisualsConfig.ColorSource;
import ru.winlaunch.visuals.VisualsConfig.DecorShape;
import ru.winlaunch.visuals.VisualsConfig.EspStyle;
import ru.winlaunch.visuals.VisualsConfig.HitStyle;
import ru.winlaunch.visuals.VisualsConfig.KillSettings;
import ru.winlaunch.visuals.VisualsConfig.Preset;
import ru.winlaunch.visuals.VisualsConfig.TrailType;
import ru.winlaunch.visuals.VisualsConfig.KillMode;
import ru.winlaunch.visuals.WinVisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Win Visuals settings screen. Opens on Right Shift. A black "liquid glass" window: sidebar with the
 * logo and category tabs, a header with window buttons, an animated sky preview and a scrollable list of
 * rows. Works with touch: dragging the list scrolls it, sliders react to horizontal drags.
 */
public class WinVisualsScreen extends Screen {
    // ---- layout (GUI units)
    private static final int PW = 400;
    private static final int PH = 232;
    private static final int SW = 96;
    private static final int PAD = 8;
    private static final int GAP = 2;
    private static final int PREVIEW_H = 44;

    // ---- colours
    private static final int PANEL = 0xDC0C0C0F;
    private static final int SIDEBAR = 0xE6070709;
    private static final int ROW = 0xA6000000;
    private static final int BORDER = 0x40FFFFFF;
    private static final int BORDER_HOT = 0x99FFFFFF;
    private static final int TEXT = 0xFFF5F5F7;
    private static final int TEXT_DIM = 0xFF8E8E96;

    /** Setting groups. They are shown as foldable headers inside the big categories. */
    private static final String[] SECTIONS = {
        "sky", "visuals", "hits", "kill", "totem", "target", "particles", "trails", "cosmetics",
        "hud", "crosshair", "stretch", "interface", "performance", "settings"
    };
    private static final String[] SECTION_ICONS = {
        "moon", "sparkle", "burst", "star", "burst", "ring", "particles", "spiral", "cube",
        "grid", "ring", "expand", "monitor", "bolt", "gear"
    };
    private static final String[] CATEGORIES = {"world", "combat", "style", "screen", "system"};
    private static final String[] CATEGORY_ICONS = {"moon", "burst", "sparkle", "monitor", "gear"};
    private static final String[][] CONTENTS = {
        {"sky", "visuals"},
        {"hits", "kill", "totem", "target"},
        {"particles", "trails", "cosmetics"},
        {"hud", "crosshair", "stretch", "interface"},
        {"performance", "settings"}
    };
    private static final String[] PATTERNS = {"BURST", "RING", "SPIRAL", "FOUNTAIN"};
    /** Finger or mouse movement (GUI units) after which a press becomes a drag. */
    private static final int DRAG_SLOP = 4;
    private static final int[] PRESETS = {
        0xFFFFFF, 0xC8C8CE, 0xFF8FB8, 0xFF5C8A, 0xB48CFF, 0x6FB8FF, 0x5CF2C0, 0xFFD86B
    };
    private static final int[] AURORA = {0x2CFF9A, 0x27D8F0, 0x8C6CFF};

    private static final Identifier FILL = tex("round_fill");
    private static final Identifier STROKE = tex("round_stroke");
    private static final Identifier LOGO = tex("logo");
    private static final Identifier GLOW = tex("glow");

    private final VisualsConfig cfg = VisualsConfig.get();
    private final long openedAt = System.currentTimeMillis();
    private final List<Row> rows = new ArrayList<>();
    private int category = 0;
    /** The unfolded section of each category, or null when all are folded. */
    private final String[] openSection = new String[CATEGORIES.length];
    /** What the list shows: the selected tab, search results or the favourites. */
    private enum View { TAB, SEARCH, FAVORITES }

    private View view = View.TAB;
    private String query = "";
    /** The tab the rows being built belong to. */
    private String building = "sky";
    private long tabChangedAt = 0;
    private Row active;
    private int scroll;
    /** A press on the list that has not yet turned into a scroll, a slider drag or a click. */
    private Row pressedRow;
    private boolean pressed, scrolling;
    private double pressX, pressY;
    private int pressScroll, pressedY;
    private boolean collapsed;
    private int px, py;
    private float scale = 1f;
    private long flashUntil;

    public WinVisualsScreen() {
        super(Component.literal("Win Visuals"));
        buildTab();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Own dim, no vanilla blur.
        float open = cfg.uiAnimations ? Math.min(1f, (System.currentTimeMillis() - openedAt) / 200f) : 1f;
        int alpha = Math.max(0, Math.min(220, (int) (cfg.backgroundDim * 255f * open)));
        g.fill(0, 0, this.width, this.height, (alpha << 24));
    }

    // ---------------------------------------------------------------- layout helpers

    private float fit() {
        return Math.min(1f, Math.min((this.width - 8f) / PW, (this.height - 8f) / PH));
    }

    private double toX(double mx) {
        return (mx - this.width / 2.0) / scale + this.width / 2.0;
    }

    private double toY(double my) {
        return (my - this.height / 2.0) / scale + this.height / 2.0;
    }

    private int panelH() {
        return collapsed ? 30 : PH;
    }

    private int contentX() {
        return px + SW + PAD;
    }

    private int contentW() {
        return PW - SW - PAD * 2;
    }

    private boolean hasPreview() {
        return view == View.TAB && "sky".equals(openSection[category]) && !cfg.compactUi;
    }

    private int rowsTop() {
        return py + 36 + (hasPreview() ? PREVIEW_H + 4 : 0);
    }

    private int rowGap() {
        return cfg.compactUi ? 1 : GAP;
    }

    private int buttonsY() {
        return py + PH - PAD - 18;
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float open = cfg.uiAnimations ? Math.min(1f, (System.currentTimeMillis() - openedAt) / 200f) : 1f;
        float ease = 1f - (1f - open) * (1f - open);
        renderBackground(g, mouseX, mouseY, partialTick);

        scale = Math.max(0.3f, cfg.uiScale * fit());
        double mx = toX(mouseX);
        double my = toY(mouseY);
        g.pose().pushMatrix();
        g.pose().translate(this.width / 2.0f, this.height / 2.0f);
        g.pose().scale(scale, scale);
        g.pose().translate(-this.width / 2.0f, -this.height / 2.0f);

        px = (this.width - PW) / 2;
        py = (this.height - PH) / 2 + (int) ((1f - ease) * 10);

        int h = panelH();
        // window body
        panel(g, FILL, px - 1, py - 1, PW + 2, h + 2, 9, a(0x30000000, ease));
        panel(g, FILL, px, py, PW, h, 8, a(themed(PANEL, 0.10f, cfg.menuOpacity), ease));
        panel(g, STROKE, px, py, PW, h, 8, a(themed(0x7CFFFFFF, accentMix(), 1f), ease));

        if (collapsed) {
            renderBar(g, mx, my, ease);
        } else {
            renderSidebar(g, mx, my, ease);
            renderHeader(g, mx, my, ease);
            renderContent(g, mx, my, ease);
            renderButtons(g, mx, my, ease);
        }
        g.pose().popMatrix();
    }

    private void renderBar(GuiGraphics g, double mx, double my, float ease) {
        icon(g, LOGO, px + 8, py + 4, 22, 0xFFFFFFFF, ease);
        text(g, "WinVisuals", px + 36, py + 10, a(TEXT, ease), 1f, true);
        windowButtons(g, mx, my, ease);
    }

    private void renderSidebar(GuiGraphics g, double mx, double my, float ease) {
        panel(g, FILL, px + 4, py + 4, SW - 4, PH - 8, 6, a(themed(SIDEBAR, 0.07f, cfg.menuOpacity), ease));
        panel(g, STROKE, px + 4, py + 4, SW - 4, PH - 8, 6, a(0x2EFFFFFF, ease));

        int sx = px + 4;
        int sw = SW - 4;
        icon(g, LOGO, sx + 8, py + 10, 24, 0xFFFFFFFF, ease);
        text(g, "Win", sx + 36, py + 13, a(TEXT, ease), 1f, true);
        text(g, "Visuals", sx + 36, py + 23, a(TEXT, ease), 1f, true);

        for (int i = 0; i < CATEGORIES.length; i++) {
            int ty = navY(i);
            boolean sel = i == category && view == View.TAB;
            boolean hov = inside(mx, my, sx + 6, ty, sw - 12, NAV_H);
            panel(g, FILL, sx + 6, ty, sw - 12, NAV_H, 7,
                a(sel ? themed(0x66FFFFFF, accentMix(), 1f) : (hov ? 0x1CFFFFFF : 0x66000000), ease));
            panel(g, STROKE, sx + 6, ty, sw - 12, NAV_H, 7, a(sel ? 0xE6FFFFFF : (hov ? 0x66FFFFFF : 0x33FFFFFF), ease));
            icon(g, tex("icon_" + CATEGORY_ICONS[i]), sx + 12, ty + (NAV_H - 14) / 2, 14, sel ? 0xFFFFFFFF : 0xFFB4B4BC, ease);
            String label = t("cat." + CATEGORIES[i]);
            float ls = Math.min(1f, (sw - 45f) / Math.max(1, font.width(label)));
            text(g, label, sx + 32, ty + (NAV_H - 8) / 2, a(sel ? TEXT : 0xFFC4C4CA, ease), ls, false);
        }
    }

    private static final int NAV_H = 28;

    private int navY(int i) {
        return py + 44 + i * 33;
    }

    private void renderHeader(GuiGraphics g, double mx, double my, float ease) {
        int cx = contentX();
        icon(g, tex("icon_" + CATEGORY_ICONS[category]), cx, py + 8, 18, 0xFFFFFFFF, ease);
        String title = view == View.TAB ? t("cat." + CATEGORIES[category]) : t("view." + low(view));
        String sub = view == View.TAB ? t("catdesc." + CATEGORIES[category])
            : view == View.SEARCH ? "> " + query + (System.currentTimeMillis() / 400 % 2 == 0 ? "_" : "") : t("view.favhint");
        text(g, title, cx + 25, py + 8, a(TEXT, ease), 1.5f, true);
        text(g, sub, cx + 25, py + 22, a(TEXT_DIM, ease), 0.8f, false);
        circleButton(g, closeX() - 60, py + 7, view == View.SEARCH || inside(mx, my, closeX() - 60, py + 7, 16, 16), ease, "ring");
        circleButton(g, closeX() - 40, py + 7, view == View.FAVORITES || inside(mx, my, closeX() - 40, py + 7, 16, 16), ease, "star");
        windowButtons(g, mx, my, ease);
    }

    private void windowButtons(GuiGraphics g, double mx, double my, float ease) {
        int cx = closeX();
        int by = py + 7;
        boolean hovClose = inside(mx, my, cx, by, 16, 16);
        boolean hovMin = inside(mx, my, cx - 20, by, 16, 16);
        circleButton(g, cx - 20, by, hovMin, ease, "minus");
        circleButton(g, cx, by, hovClose, ease, "close");
    }

    private int closeX() {
        return px + PW - PAD - 16;
    }

    private void circleButton(GuiGraphics g, int x, int y, boolean hov, float ease, String icon) {
        panel(g, FILL, x, y, 16, 16, 8, a(hov ? 0x55FFFFFF : 0x99000000, ease));
        panel(g, STROKE, x, y, 16, 16, 8, a(hov ? 0xCCFFFFFF : 0x55FFFFFF, ease));
        icon(g, tex("icon_" + icon), x + 4, y + 4, 8, 0xFFFFFFFF, ease);
    }

    private void renderContent(GuiGraphics g, double mx, double my, float ease) {
        int cx = contentX();
        int cw = contentW();
        float slide = 1f;
        if (cfg.uiAnimations && tabChangedAt > 0) {
            slide = Math.min(1f, (System.currentTimeMillis() - tabChangedAt) / 160f);
            slide = 1f - (1f - slide) * (1f - slide);
        }
        float ta = ease * (0.25f + 0.75f * slide);
        int off = (int) ((1f - slide) * 6);

        if (hasPreview()) {
            drawPreview(g, cx, py + 36, cw, PREVIEW_H, ta);
        }
        clampScroll();
        int top = rowsTop();
        int bottom = listBottom();
        boolean over = my >= top && my < bottom;
        g.enableScissor(cx - 2, top, cx + cw + 4, bottom);
        int y = top + off - scroll;
        for (Row r : rows) {
            if (y + r.h() > top && y < bottom) {
                r.render(g, cx, y, cw, over ? mx : -1000, over ? my : -1000, ta);
            }
            y += r.h() + rowGap();
        }
        g.disableScissor();

        int max = maxScroll();
        if (max > 0) {
            int view = bottom - top;
            int bar = Math.max(14, view * view / (view + max));
            int by = top + (view - bar) * scroll / max;
            g.fill(cx + cw + 3, top, cx + cw + 5, bottom, a(0x22FFFFFF, ease));
            g.fill(cx + cw + 3, by, cx + cw + 5, by + bar, a(0xAAFFFFFF, ease));
        }
    }

    private int listBottom() {
        return buttonsY() - 4;
    }

    private int maxScroll() {
        int total = 0;
        for (Row r : rows) total += r.h() + rowGap();
        return Math.max(0, total - rowGap() - (listBottom() - rowsTop()));
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private void renderButtons(GuiGraphics g, double mx, double my, float ease) {
        int cx = contentX();
        int cw = contentW();
        int by = buttonsY();
        int rw = Math.min(150, cw / 2 - 4);
        int aw = 96;
        button(g, cx, by, rw, 18, "refresh", t("reset"), inside(mx, my, cx, by, rw, 18), false, ease);
        boolean flash = System.currentTimeMillis() < flashUntil;
        button(g, cx + cw - aw, by, aw, 18, "check", t("apply"),
            inside(mx, my, cx + cw - aw, by, aw, 18), flash, ease);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String icon, String label, boolean hov,
                        boolean flash, float ease) {
        panel(g, FILL, x, y, w, h, 7, a(flash ? 0x55FFFFFF : (hov ? 0x33FFFFFF : 0x99000000), ease));
        panel(g, STROKE, x, y, w, h, 7, a(hov || flash ? 0xDDFFFFFF : 0x66FFFFFF, ease));
        int tw = font.width(label);
        int total = 12 + 5 + tw;
        int bx = x + (w - total) / 2;
        icon(g, tex("icon_" + icon), bx, y + 3, 12, 0xFFFFFFFF, ease);
        text(g, label, bx + 17, y + 5, a(TEXT, ease), 1f, false);
    }

    // ---------------------------------------------------------------- sky preview

    private void drawPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        float intensity = Math.max(0.1f, Math.min(1f, cfg.skyIntensity));
        int r = 6;
        g.enableScissor(x, y, x + w, y + h);
        for (int i = 0; i < w; i++) {
            int inset = cornerInset(i, w, r);
            int y0 = y + inset;
            int y1 = y + h - inset;
            g.fillGradient(x + i, y0, x + i + 1, y1, a(0xFF03040A, alpha), a(0xFF121729, alpha));

            if (cfg.auroraSky) {
                for (int k = 0; k < 3; k++) {
                    float centre = y + h * (0.52f + 0.09f * k)
                        + (float) Math.sin(i * 0.034f * (1f + 0.25f * k) + t * (0.5f + 0.15f * k) + k * 1.7f) * h * 0.12f;
                    float ray = 0.5f + 0.5f * (float) Math.sin(i * 0.37f + t * (1.3f + 0.2f * k) + k * 5f);
                    float env = 0.55f + 0.45f * (float) Math.sin(i * 0.05f - t * 0.4f + k * 2.1f);
                    float amp = (0.35f + 0.65f * ray) * env * intensity;
                    int top = Math.max(y0, (int) (centre - h * 0.46f * (0.6f + 0.4f * ray)));
                    int mid = Math.max(y0, Math.min(y1, (int) centre));
                    int c = AURORA[k];
                    int cTop = AURORA[(k + 2) % 3];
                    if (mid > top) {
                        g.fillGradient(x + i, top, x + i + 1, mid, a(argb(0, cTop), alpha), a(argb((int) (150 * amp), c), alpha));
                    }
                    int low = Math.min(y1, mid + 5);
                    if (low > mid) {
                        g.fillGradient(x + i, mid, x + i + 1, low, a(argb((int) (110 * amp), c), alpha), a(argb(0, c), alpha));
                    }
                }
            }

            // pine silhouettes along the bottom
            float tri = Math.abs((i % 9) / 4.5f - 1f);
            float envTree = 0.5f + 0.5f * (float) Math.sin(i * 0.05f + 2f);
            int th = (int) (h * 0.08f + (1f - tri) * h * 0.10f * envTree + envTree * h * 0.05f);
            g.fill(x + i, Math.max(y0, y1 - th), x + i + 1, y1, a(0xFF020204, alpha));
        }

        if (cfg.skyNebula) {
            blit(g, GLOW, x + (int) (w * 0.08f), y - 4, (int) (w * 0.5f), h + 8, a(0x40603CB4, alpha));
            blit(g, GLOW, x + (int) (w * 0.46f), y + 2, (int) (w * 0.45f), h, a(0x303060A8, alpha));
        }
        if (cfg.skyStars) {
            Random rnd = new Random(1207);
            for (int i = 0; i < 70; i++) {
                int sx = x + rnd.nextInt(w);
                int sy = y + 2 + rnd.nextInt((int) (h * 0.62f));
                float tw = 0.55f + 0.45f * (float) Math.sin(t * (1.2f + rnd.nextFloat() * 2.5f) + rnd.nextFloat() * 20f);
                int al = (int) (255 * tw * (0.4f + 0.6f * rnd.nextFloat()));
                g.fill(sx, sy, sx + 1, sy + 1, a(argb(al, 0xDCE6FF), alpha));
                if (i % 11 == 0) {
                    g.fill(sx - 1, sy, sx + 2, sy + 1, a(argb(al / 3, 0xDCE6FF), alpha));
                    g.fill(sx, sy - 1, sx + 1, sy + 2, a(argb(al / 3, 0xDCE6FF), alpha));
                }
            }
        }
        // moon
        int mxp = x + (int) (w * 0.78f);
        int myp = y + (int) (h * 0.26f);
        blit(g, GLOW, mxp - 14, myp - 14, 28, 28, a(0x55FFFFFF, alpha));
        g.fill(mxp - 3, myp - 3, mxp + 3, myp + 3, a(0xFFF2F2F6, alpha));
        g.fill(mxp - 1, myp - 2, mxp + 2, myp, a(0xFFC8C8D0, alpha));
        g.disableScissor();
        panel(g, STROKE, x, y, w, h, r, a(0x66FFFFFF, alpha));
    }

    private static int cornerInset(int i, int w, int r) {
        int d = Math.min(i, w - 1 - i);
        if (d >= r) return 0;
        double dx = r - d - 0.5;
        return r - (int) Math.floor(Math.sqrt(Math.max(0.0, r * r - dx * dx)));
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = toX(event.x());
        double my = toY(event.y());

        int cx = closeX();
        int by = py + 7;
        if (inside(mx, my, cx, by, 16, 16)) {
            onClose();
            return true;
        }
        if (inside(mx, my, cx - 20, by, 16, 16)) {
            collapsed = !collapsed;
            active = null;
            pressed = false;
            return true;
        }
        if (collapsed) return true;
        if (inside(mx, my, cx - 60, by, 16, 16)) {
            setView(view == View.SEARCH ? View.TAB : View.SEARCH);
            return true;
        }
        if (inside(mx, my, cx - 40, by, 16, 16)) {
            setView(view == View.FAVORITES ? View.TAB : View.FAVORITES);
            return true;
        }

        for (int i = 0; i < CATEGORIES.length; i++) {
            if (inside(mx, my, px + 10, navY(i), SW - 16, NAV_H)) {
                selectCategory(i);
                return true;
            }
        }

        int bx = contentX();
        int bw = contentW();
        int rw = Math.min(150, bw / 2 - 4);
        if (inside(mx, my, bx, buttonsY(), rw, 18)) {
            resetAll();
            return true;
        }
        if (inside(mx, my, bx + bw - 96, buttonsY(), 96, 18)) {
            cfg.save();
            flashUntil = System.currentTimeMillis() + 350;
            onClose();
            return true;
        }

        if (inside(mx, my, bx - 2, rowsTop(), bw + 10, listBottom() - rowsTop())) {
            pressed = true;
            scrolling = false;
            pressX = mx;
            pressY = my;
            pressScroll = scroll;
            pressedRow = null;
            int y = rowsTop() - scroll;
            for (Row r : rows) {
                if (my >= y && my < y + r.h()) {
                    pressedRow = r;
                    pressedY = y;
                    break;
                }
                y += r.h() + rowGap();
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = toX(event.x());
        double my = toY(event.y());
        if (active != null) {
            active.drag(contentX(), contentW(), mx);
            return true;
        }
        if (pressed) {
            double movedX = mx - pressX, movedY = my - pressY;
            if (!scrolling) {
                if (Math.abs(movedY) > DRAG_SLOP && Math.abs(movedY) >= Math.abs(movedX)) {
                    scrolling = true;
                } else if (Math.abs(movedX) > DRAG_SLOP && pressedRow != null
                        && pressedRow.draggable(contentX(), contentW(), pressX)) {
                    active = pressedRow;
                    pressed = false;
                    active.drag(contentX(), contentW(), mx);
                }
            }
            if (scrolling) {
                scroll = pressScroll - (int) Math.round(movedY);
                clampScroll();
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (active != null) {
            active = null;
            cfg.save();
            return true;
        }
        if (pressed) {
            pressed = false;
            // A tap: the press never turned into a drag, so it is a click on the row.
            if (!scrolling && pressedRow != null && rows.contains(pressedRow)) {
                if (pressX < contentX() + 22 && !(pressedRow instanceof Header)) toggleFavorite(pressedRow.id);
                else if (pressedRow.click(contentX(), pressedY, contentW(), pressX, pressY)) cfg.save();
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.round(scrollY * 18);
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (WinVisuals.openKey().matches(event)) {
            onClose();
            return true;
        }
        if (view == View.SEARCH && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            if (!query.isEmpty()) setQuery(query.substring(0, query.length() - 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (view != View.SEARCH) return super.charTyped(event);
        if (query.length() < 24) setQuery(query + event.codepointAsString());
        return true;
    }

    private void setView(View next) {
        view = next;
        query = "";
        scroll = 0;
        pressed = false;
        buildTab();
    }

    /** Fills the search box (also used by the game test). */
    public void setQuery(String text) {
        view = View.SEARCH;
        query = text;
        scroll = 0;
        buildTab();
    }

    /** Opens the favourites list (used by the game test). */
    public void showFavorites() {
        setView(View.FAVORITES);
    }

    public int rowCount() {
        return rows.size();
    }

    public void toggleFavorite(String id) {
        if (!cfg.favorites.remove(id)) cfg.favorites.add(id);
        cfg.save();
        if (view == View.FAVORITES) buildTab();
    }

    /** Rebuilds the rows after a value was changed by another screen. */
    public void refresh() {
        buildTab();
    }

    @Override
    public void onClose() {
        cfg.save();
        super.onClose();
    }

    /** Closes the menu and plays the enabled hit styles a few blocks in front of the player. */
    private void previewHit() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle();
            HitEffects.preview(mc.level, mc.player.getX() + look.x * 3.0, mc.player.getY(), mc.player.getZ() + look.z * 3.0);
        }
        onClose();
    }

    /** Closes the menu and plays the selected kill effect a few blocks in front of the player. */
    private void previewKill() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle();
            KillEffects.start(mc.level, mc.player.getX() + look.x * 4.0, mc.player.getY(), mc.player.getZ() + look.z * 4.0,
                1.8, cfg.killEdit);
        }
        onClose();
    }

    private void resetAll() {
        cfg.resetToDefaults();
        cfg.save();
        buildTab();
    }

    // ---------------------------------------------------------------- tabs

    /** Number of setting sections (used by the in-CI game test). */
    public static int tabCount() {
        return SECTIONS.length;
    }

    public static int categoryCount() {
        return CATEGORIES.length;
    }

    /** Scroll position of the list (used by the in-CI game test). */
    public int scrollOffset() {
        return scroll;
    }

    /** Window position of a point in the middle of the list, in GUI units (used by the in-CI game test). */
    public double[] listCentre() {
        double x = contentX() + 40, y = (rowsTop() + listBottom()) / 2.0;
        return new double[] {(x - width / 2.0) * scale + width / 2.0, (y - height / 2.0) * scale + height / 2.0};
    }

    /** Scrolls the list of the current tab to its end (used by the in-CI game test). */
    public void scrollToEnd() {
        scroll = Integer.MAX_VALUE / 2;
    }

    /** Shows the category of a section with that section unfolded (used by the in-CI game test). */
    public void selectTab(int index) {
        if (index < 0 || index >= SECTIONS.length) return;
        for (int c = 0; c < CONTENTS.length; c++) {
            if (java.util.Arrays.asList(CONTENTS[c]).contains(SECTIONS[index])) {
                openSection[c] = SECTIONS[index];
                selectCategory(c);
            }
        }
    }

    public void selectCategory(int index) {
        view = View.TAB;
        category = index;
        scroll = 0;
        pressed = false;
        tabChangedAt = System.currentTimeMillis();
        buildTab();
    }

    /** The unfolded section of the shown category, or an empty string. */
    public String openedSection() {
        return openSection[category] == null ? "" : openSection[category];
    }

    /** Window position of the n-th visible section header, in GUI units (used by the in-CI game test). */
    public double[] headerCentre(int n) {
        int y = rowsTop() - scroll;
        for (Row r : rows) {
            if (r instanceof Header && n-- == 0) {
                double x = contentX() + 60, cy = y + r.h() / 2.0;
                return new double[] {(x - width / 2.0) * scale + width / 2.0, (cy - height / 2.0) * scale + height / 2.0};
            }
            y += r.h() + rowGap();
        }
        return new double[] {0, 0};
    }

    /** Folds or unfolds a section; only one is open at a time, and it is scrolled to the top. */
    private void toggleSection(String name) {
        openSection[category] = name.equals(openSection[category]) ? null : name;
        buildTab();
        scroll = 0;
        if (openSection[category] != null) {
            for (Row r : rows) {
                if (r instanceof Header && r.key.equals(name)) break;
                scroll += r.h() + rowGap();
            }
        }
        clampScroll();
    }

    private void buildTab() {
        rows.clear();
        active = null;
        if (view == View.TAB) {
            for (String name : CONTENTS[category]) {
                building = name;
                rows.add(new Header(name));
                if (name.equals(openSection[category])) addRows(name);
            }
        } else {
            List<Row> found = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            String q = query.trim().toLowerCase(Locale.ROOT);
            for (String name : SECTIONS) {
                rows.clear();
                addRows(name);
                for (Row r : rows) {
                    boolean match = view == View.FAVORITES ? cfg.favorites.contains(r.id)
                        : !q.isEmpty() && (t("opt." + r.key) + " " + t("desc." + r.key) + " " + t("tab." + name))
                            .toLowerCase(Locale.ROOT).contains(q);
                    if (match && seen.add(r.key)) found.add(r);
                }
            }
            rows.clear();
            rows.addAll(found);
        }
        clampScroll();
    }

    private void addRows(String name) {
        building = name;
        switch (name) {
            case "sky" -> {
                rows.add(toggle("aurora", "aurora", () -> cfg.auroraSky, v -> cfg.auroraSky = v));
                rows.add(slider("sun", "intensity", 0.1f, 2f, 0.05f, () -> cfg.skyIntensity, v -> cfg.skyIntensity = v, Fmt.PERCENT));
                rows.add(toggle("star", "stars", () -> cfg.skyStars, v -> cfg.skyStars = v));
                rows.add(toggle("spiral", "nebula", () -> cfg.skyNebula, v -> cfg.skyNebula = v));
                rows.add(toggle("cloud", "fog", () -> cfg.skyFog, v -> cfg.skyFog = v));
            }
            case "visuals" -> {
                rows.add(toggle("sun", "nightvision", () -> cfg.nightVision, v -> cfg.nightVision = v));
                rows.add(toggle("arrow_up", "jump", () -> cfg.jumpEffects, v -> cfg.jumpEffects = v));
                rows.add(toggle("ring", "landing", () -> cfg.landingEffects, v -> cfg.landingEffects = v));
                rows.add(toggle("users", "others", () -> cfg.showOthers, v -> cfg.showOthers = v));
                rows.add(toggle("cube", "blockoutline", () -> cfg.blockOutline, v -> cfg.blockOutline = v));
                rows.add(choice("cube", "outlinestyle", VisualsConfig.OutlineStyle.values(), () -> cfg.outlineStyle, v -> cfg.outlineStyle = v, "outline"));
                rows.add(slider("minus", "outlinewidth", 0.4f, 4f, 0.1f, () -> cfg.outlineWidth, v -> cfg.outlineWidth = v, Fmt.TIMES));
                rows.add(choice("palette", "outlinecolorsource", ColorSource.values(), () -> cfg.outlineColorSource, v -> cfg.outlineColorSource = v, "source"));
                if (cfg.outlineColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("outlinecolor", () -> cfg.outlineColor, v -> cfg.outlineColor = v));
                }
            }
            case "hits" -> {
                rows.add(toggle("burst", "hits", () -> cfg.hitEffects, v -> cfg.hitEffects = v));
                rows.add(action("check", "hittest", t("do.test"), this::previewHit));
                rows.add(choice("bolt", "hitsound", VisualsConfig.HitSound.values(), () -> cfg.hitSound, v -> cfg.hitSound = v, "hitsound"));
                rows.add(slider("expand", "hitvolume", 0.1f, 1f, 0.05f, () -> cfg.hitVolume, v -> cfg.hitVolume = v, Fmt.PERCENT));
                rows.add(action("check", "soundtest", t("do.test"), () -> {
                    if (client().level != null && client().player != null) HitSounds.play(client().level, client().player);
                }));
                for (HitStyle h : HitStyle.values()) {
                    rows.add(toggle("sparkle", "hit_" + low(h), () -> cfg.hitOn(h), v -> cfg.hitStyles.put(h.name(), v)));
                }
                rows.add(slider("particles", "hitamount", 2, 60, 1, () -> (float) cfg.hitParticles, v -> cfg.hitParticles = Math.round(v), Fmt.INT));
                rows.add(slider("ring", "hitsize", 0.4f, 3f, 0.1f, () -> cfg.hitSize, v -> cfg.hitSize = v, Fmt.TIMES));
                rows.add(slider("bolt", "hitduration", 0.4f, 3f, 0.1f, () -> cfg.hitDuration, v -> cfg.hitDuration = v, Fmt.TIMES));
                rows.add(choice("palette", "colorsource", ColorSource.values(), () -> cfg.hitColorSource, v -> cfg.hitColorSource = v, "source"));
                if (cfg.hitColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("owncolor", () -> cfg.hitColor, v -> cfg.hitColor = v));
                }
            }
            case "totem" -> {
                rows.add(toggle("burst", "totem", () -> cfg.totemEffects, v -> cfg.totemEffects = v));
                rows.add(choice("sparkle", "totemstyle", VisualsConfig.TotemStyle.values(), () -> cfg.totemStyle, v -> cfg.totemStyle = v, "totem"));
                rows.add(action("check", "totemtest", t("do.test"), this::previewTotem));
                rows.add(choice("palette", "totemcolorsource", ColorSource.values(), () -> cfg.totemColorSource, v -> cfg.totemColorSource = v, "source"));
                if (cfg.totemColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("totemcolor", () -> cfg.totemColor, v -> cfg.totemColor = v));
                }
                rows.add(slider("ring", "totemsize", 0.4f, 2.5f, 0.1f, () -> cfg.totemSize, v -> cfg.totemSize = v, Fmt.TIMES));
                rows.add(slider("particles", "totemcount", 0.2f, 2.5f, 0.1f, () -> cfg.totemCount, v -> cfg.totemCount = v, Fmt.TIMES));
                rows.add(slider("bolt", "totemduration", 0.4f, 2.5f, 0.1f, () -> cfg.totemDuration, v -> cfg.totemDuration = v, Fmt.TIMES));
                rows.add(toggle("bolt", "totemsound", () -> cfg.totemSound, v -> cfg.totemSound = v));
                rows.add(toggle("users", "totemothers", () -> cfg.totemOthers, v -> cfg.totemOthers = v));
            }
            case "trails" -> {
                rows.add(toggle("particles", "trails", () -> cfg.trails, v -> cfg.trails = v));
                for (TrailType type : TrailType.values()) {
                    rows.add(toggle("spiral", "trail_" + low(type), () -> cfg.trailOn(type), v -> cfg.trailTypes.put(type.name(), v)));
                }
                rows.add(slider("particles", "density", 1, 10, 1, () -> (float) cfg.trailDensity, v -> cfg.trailDensity = Math.round(v), Fmt.INT));
                rows.add(slider("expand", "traillength", 0.3f, 3f, 0.1f, () -> cfg.trailLength, v -> cfg.trailLength = v, Fmt.TIMES));
                rows.add(slider("moon", "trailfade", 0.4f, 3f, 0.1f, () -> cfg.trailFade, v -> cfg.trailFade = v, Fmt.TIMES));
                rows.add(slider("ring", "trailsize", 0.3f, 3f, 0.1f, () -> cfg.trailSize, v -> cfg.trailSize = v, Fmt.TIMES));
                rows.add(choice("palette", "colorsource", ColorSource.values(), () -> cfg.trailColorSource, v -> cfg.trailColorSource = v, "source"));
                if (cfg.trailColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("owncolor", () -> cfg.trailColor, v -> cfg.trailColor = v));
                }
                rows.add(toggle("bolt", "sprint", () -> cfg.trailOnlySprint, v -> cfg.trailOnlySprint = v));
                rows.add(toggle("sparkle", "elytra", () -> cfg.trailElytra, v -> cfg.trailElytra = v));
            }
            case "kill" -> {
                KillSettings ks = cfg.kill(cfg.killEdit);
                rows.add(toggle("burst", "killeffect", () -> cfg.killEffects, v -> cfg.killEffects = v));
                rows.add(choice("sparkle", "killmode", KillMode.values(), () -> cfg.killEdit, v -> cfg.killEdit = v, "kill"));
                rows.add(toggle("refresh", "killrandom", () -> cfg.killRandom, v -> {
                    cfg.killRandom = v;
                    buildTab();
                }));
                if (cfg.killRandom) {
                    rows.add(toggle("check", "killon", () -> ks.enabled, v -> ks.enabled = v));
                }
                rows.add(action("star", "killtest", t("do.test"), this::previewKill));
                rows.add(choice("palette", "colorsource", ColorSource.values(), () -> ks.source, v -> ks.source = v, "source"));
                if (ks.source == ColorSource.CUSTOM) {
                    rows.add(swatches("owncolor", () -> ks.color, v -> ks.color = v));
                }
                rows.add(slider("ring", "killsize", 0.3f, 3f, 0.1f, () -> ks.size, v -> ks.size = v, Fmt.TIMES));
                rows.add(slider("particles", "killcount", 0.2f, 3f, 0.1f, () -> ks.count, v -> ks.count = v, Fmt.TIMES));
                rows.add(slider("bolt", "killduration", 0.4f, 3f, 0.1f, () -> ks.duration, v -> ks.duration = v, Fmt.TIMES));
                if (cfg.killEdit == KillMode.CUSTOM) {
                    DecorShape[] shapes = DecorShape.values();
                    rows.add(choice("cube", "killshape", shapes, () -> parseShape(ks.shape), v -> ks.shape = v.name(), "shape"));
                    rows.add(action("spiral", "killpattern", t("pattern." + ks.pattern.toLowerCase(Locale.ROOT)), () -> {
                        int i = java.util.Arrays.asList(PATTERNS).indexOf(ks.pattern);
                        ks.pattern = PATTERNS[(i + 1) % PATTERNS.length];
                        cfg.save();
                        buildTab();
                    }));
                }
                rows.add(toggle("bolt", "killsound", () -> cfg.killSound, v -> cfg.killSound = v));
                rows.add(toggle("users", "killplayers", () -> cfg.killOnlyPlayers, v -> cfg.killOnlyPlayers = v));
            }
            case "target" -> {
                rows.add(toggle("users", "targetesp", () -> cfg.targetEsp, v -> cfg.targetEsp = v));
                rows.add(choice("ring", "espstyle", EspStyle.values(), () -> cfg.espStyle, v -> cfg.espStyle = v, "esp"));
                rows.add(choice("palette", "colorsource", ColorSource.values(), () -> cfg.espColorSource, v -> cfg.espColorSource = v, "source"));
                if (cfg.espColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("owncolor", () -> cfg.espColor, v -> cfg.espColor = v));
                }
                rows.add(slider("minus", "espthickness", 0.4f, 4f, 0.1f, () -> cfg.espThickness, v -> cfg.espThickness = v, Fmt.TIMES));
                rows.add(slider("moon", "espalpha", 0.15f, 1f, 0.05f, () -> cfg.espAlpha, v -> cfg.espAlpha = v, Fmt.PERCENT));
                rows.add(slider("expand", "espsize", 0.8f, 1.6f, 0.05f, () -> cfg.espSize, v -> cfg.espSize = v, Fmt.PERCENT));
                rows.add(toggle("monitor", "targethud", () -> cfg.targetHud, v -> cfg.targetHud = v));
            }
            case "hud" -> {
                rows.add(action("expand", "hudedit", t("do.open"), () -> client().setScreen(new HudEditorScreen(this))));
                rows.add(toggle("cube", "armorhud", () -> cfg.armorHud, v -> cfg.armorHud = v));
                rows.add(toggle("monitor", "targethud", () -> cfg.targetHud, v -> cfg.targetHud = v));
                rows.add(toggle("grid", "keystrokes", () -> cfg.keystrokes, v -> cfg.keystrokes = v));
                rows.add(toggle("sparkle", "potionhud", () -> cfg.potionHud, v -> cfg.potionHud = v));
                rows.add(toggle("burst", "combathud", () -> cfg.combatHud, v -> cfg.combatHud = v));
                rows.add(toggle("star", "itemhud", () -> cfg.itemHud, v -> cfg.itemHud = v));
                rows.add(toggle("ring", "damageind", () -> cfg.damageIndicator, v -> cfg.damageIndicator = v));
            }
            case "crosshair" -> {
                rows.add(toggle("ring", "crosshair", () -> cfg.crosshair, v -> cfg.crosshair = v));
                rows.add(choice("ring", "crossstyle", VisualsConfig.CrosshairStyle.values(), () -> cfg.crosshairStyle, v -> cfg.crosshairStyle = v, "cross"));
                rows.add(slider("expand", "crosssize", 1, 15, 1, () -> (float) cfg.crosshairSize, v -> cfg.crosshairSize = Math.round(v), Fmt.INT));
                rows.add(slider("minus", "crossgap", 0, 10, 1, () -> (float) cfg.crosshairGap, v -> cfg.crosshairGap = Math.round(v), Fmt.INT));
                rows.add(slider("bolt", "crossthick", 1, 4, 1, () -> (float) cfg.crosshairThickness, v -> cfg.crosshairThickness = Math.round(v), Fmt.INT));
                rows.add(choice("palette", "crosscolorsource", ColorSource.values(), () -> cfg.crosshairColorSource, v -> cfg.crosshairColorSource = v, "source"));
                if (cfg.crosshairColorSource == ColorSource.CUSTOM) {
                    rows.add(swatches("crosscolor", () -> cfg.crosshairColor, v -> cfg.crosshairColor = v));
                }
            }
            case "stretch" -> rows.add(choice("expand", "stretchratio", VisualsConfig.Stretch.values(), () -> cfg.stretch, v -> cfg.stretch = v, "stretch"));
            case "particles" -> {
                rows.add(choice("palette", "mode", ColorMode.values(), () -> cfg.colorMode, v -> cfg.colorMode = v, "mode"));
                rows.add(swatches("color", () -> cfg.color, v -> {
                    cfg.color = v;
                    if (cfg.colorMode == ColorMode.RAINBOW || cfg.colorMode == ColorMode.PRESET) cfg.colorMode = ColorMode.SOLID;
                }));
                if (cfg.colorMode == ColorMode.GRADIENT) {
                    rows.add(swatches("color2", () -> cfg.color2, v -> cfg.color2 = v));
                }
                if (cfg.colorMode == ColorMode.PRESET) {
                    rows.add(choice("aurora", "preset", Preset.values(), () -> cfg.preset, v -> cfg.preset = v, "preset"));
                }
                rows.add(choice("star", "shape", DecorShape.values(), () -> cfg.decorShape, v -> cfg.decorShape = v, "shape"));
                rows.add(slider("bolt", "speed", 0.1f, 5f, 0.1f, () -> cfg.colorSpeed, v -> cfg.colorSpeed = v, Fmt.TIMES));
                rows.add(slider("ring", "size", 0.3f, 3f, 0.1f, () -> cfg.particleSize, v -> cfg.particleSize = v, Fmt.TIMES));
                rows.add(slider("arrow_up", "pspeed", 0.3f, 3f, 0.1f, () -> cfg.particleSpeed, v -> cfg.particleSpeed = v, Fmt.TIMES));
                rows.add(slider("refresh", "plife", 0.4f, 3f, 0.1f, () -> cfg.particleLifetime, v -> cfg.particleLifetime = v, Fmt.TIMES));
                rows.add(slider("particles", "pdensity", 0.25f, 3f, 0.05f, () -> cfg.particleDensity, v -> cfg.particleDensity = v, Fmt.PERCENT));
            }
            case "cosmetics" -> {
                rows.add(toggle("ring", "halo", () -> cfg.cosmeticHalo, v -> cfg.cosmeticHalo = v));
                rows.add(toggle("burst", "hat", () -> cfg.cosmeticHat, v -> cfg.cosmeticHat = v));
                rows.add(choice("burst", "hatstyle", VisualsConfig.HatStyle.values(), () -> cfg.hatStyle, v -> cfg.hatStyle = v, "hatstyle"));
                rows.add(choice("users", "glasses", VisualsConfig.GlassesStyle.values(), () -> cfg.glasses, v -> cfg.glasses = v, "glasses"));
                rows.add(toggle("sparkle", "wings", () -> cfg.cosmeticWings, v -> cfg.cosmeticWings = v));
                rows.add(toggle("cloud", "cape", () -> cfg.cosmeticCape, v -> cfg.cosmeticCape = v));
                rows.add(choice("cloud", "capedesign", VisualsConfig.CapeDesign.values(), () -> cfg.capeDesign, v -> cfg.capeDesign = v, "capedesign"));
                rows.add(toggle("users", "mask", () -> cfg.cosmeticMask, v -> cfg.cosmeticMask = v));
                rows.add(toggle("spiral", "aura", () -> cfg.cosmeticAura, v -> cfg.cosmeticAura = v));
                rows.add(choice("spiral", "aurastyle", VisualsConfig.AuraStyle.values(), () -> cfg.auraStyle, v -> cfg.auraStyle = v, "aurastyle"));
                rows.add(toggle("sun", "glow", () -> cfg.cosmeticGlow, v -> cfg.cosmeticGlow = v));
            }
            case "interface" -> {
                rows.add(choice("palette", "theme", VisualsConfig.Theme.values(), () -> cfg.theme, v -> cfg.theme = v, "theme"));
                rows.add(slider("moon", "menuopacity", 0.4f, 1f, 0.05f, () -> cfg.menuOpacity, v -> cfg.menuOpacity = v, Fmt.PERCENT));
                rows.add(toggle("sparkle", "island", () -> cfg.showIsland, v -> cfg.showIsland = v));
                rows.add(toggle("monitor", "hud", () -> cfg.showHud, v -> cfg.showHud = v));
                rows.add(toggle("sparkle", "animations", () -> cfg.uiAnimations, v -> cfg.uiAnimations = v));
                rows.add(toggle("grid", "compact", () -> cfg.compactUi, v -> cfg.compactUi = v));
                rows.add(toggle("moon", "titlewall", () -> cfg.titleWallpaper, v -> cfg.titleWallpaper = v));
                rows.add(slider("expand", "scale", 0.75f, 1.5f, 0.05f, () -> cfg.uiScale, v -> cfg.uiScale = v, Fmt.PERCENT));
                rows.add(slider("moon", "dim", 0.2f, 0.9f, 0.05f, () -> cfg.backgroundDim, v -> cfg.backgroundDim = v, Fmt.PERCENT));
            }
            case "performance" -> {
                for (Profiles.Builtin profile : Profiles.Builtin.values()) {
                    rows.add(action("bolt", "profile_" + low(profile), t("do.apply"), () -> {
                        Profiles.apply(profile);
                        flash();
                        buildTab();
                    }));
                }
                for (int i = 1; i <= 3; i++) {
                    int slot = i;
                    rows.add(action("check", "slot" + slot + "save", t("do.save"), () -> {
                        if (Profiles.save(slot)) flash();
                        buildTab();
                    }));
                    if (Profiles.exists(slot)) {
                        rows.add(action("refresh", "slot" + slot + "load", t("do.apply"), () -> {
                            if (Profiles.load(slot)) flash();
                            buildTab();
                        }));
                    }
                }
                rows.add(action("bolt", "perfmode", t("perf." + cfg.perfMode.name().toLowerCase()), () -> {
                    VisualsConfig.PerfMode[] all = VisualsConfig.PerfMode.values();
                    cfg.perfMode = all[(cfg.perfMode.ordinal() + 1) % all.length];
                    cfg.perfProfileApplied = 0;
                    cfg.save();
                    buildTab();
                }));
                rows.add(slider("monitor", "targetfps", 30, 144, 5, () -> (float) cfg.targetFps, v -> cfg.targetFps = Math.round(v), Fmt.INT));
                rows.add(toggle("gear", "tune", () -> cfg.tuneGameSettings, v -> cfg.tuneGameSettings = v));
                rows.add(action("refresh", "applynow", t("do.apply"), () -> {
                    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                    GameTuner.apply(mc, cfg);
                    flashUntil = System.currentTimeMillis() + 500;
                }));
                rows.add(slider("sparkle", "intensityfx", 0.2f, 2f, 0.05f, () -> cfg.effectIntensity, v -> cfg.effectIntensity = v, Fmt.PERCENT));
                rows.add(slider("particles", "maxparticles", 40, 1000, 20, () -> (float) cfg.maxParticles, v -> cfg.maxParticles = Math.round(v), Fmt.INT));
                rows.add(slider("expand", "distance", 16, 96, 4, () -> (float) cfg.effectDistance, v -> cfg.effectDistance = Math.round(v), Fmt.INT));
                rows.add(toggle("minus", "reduced", () -> cfg.reducedParticles, v -> cfg.reducedParticles = v));
                rows.add(toggle("users", "showfps", () -> cfg.showFps, v -> cfg.showFps = v));
                rows.add(info("cube", "stats", Math.round(PerfGovernor.fps()) + " FPS, Q" + (PerfGovernor.MAX_LEVEL - PerfGovernor.level())));
            }
            case "settings" -> {
                rows.add(toggle("gear", "enabled", () -> cfg.enabled, v -> cfg.enabled = v));
                rows.add(action("check", "save", t("do.save"), () -> {
                    cfg.save();
                    flashUntil = System.currentTimeMillis() + 500;
                }));
                rows.add(action("refresh", "reset", t("do.reset"), this::resetAll));
                rows.add(info("cube", "config", configPath()));
            }
            default -> { }
        }
    }

    private net.minecraft.client.Minecraft client() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    private void previewTotem() {
        net.minecraft.client.Minecraft mc = client();
        if (mc.player != null && mc.level != null) {
            net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle();
            TotemEffects.preview(mc.level, mc.player.getX() + look.x * 3.5, mc.player.getY(), mc.player.getZ() + look.z * 3.5,
                mc.player.getYRot() + 180f, cfg.totemStyle);
        }
        onClose();
    }

    private void flash() {
        flashUntil = System.currentTimeMillis() + 500;
    }

    private static String low(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static DecorShape parseShape(String name) {
        try {
            return DecorShape.valueOf(name);
        } catch (IllegalArgumentException e) {
            return DecorShape.STAR;
        }
    }

    // ---------------------------------------------------------------- rows

    private enum Fmt { PERCENT, TIMES, INT }

    private abstract class Row {
        final String icon;
        final String key;
        /** Stable name used by the favourites. */
        final String id;

        Row(String icon, String key) {
            this.id = building + ":" + key;
            this.icon = icon;
            this.key = key;
        }

        int h() {
            return cfg.compactUi ? 17 : 22;
        }

        abstract void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha);

        abstract boolean click(int x, int y, int w, double mx, double my);

        void drag(int x, int w, double mx) { }

        /** True when a horizontal drag starting at {@code mx} moves a control in this row. */
        boolean draggable(int x, int w, double mx) {
            return false;
        }

        /** Background, icon and the two text lines. */
        void base(GuiGraphics g, int x, int y, int w, boolean hov, float alpha) {
            panel(g, FILL, x, y, w, h(), 6, a(themed(hov ? 0xB0141418 : ROW, 0.12f, 1f), alpha));
            panel(g, STROKE, x, y, w, h(), 6, a(hov ? themed(BORDER_HOT, accentMix(), 1f) : BORDER, alpha));
            if (icon != null) {
                icon(g, tex("icon_" + icon), x + 7, y + (h() - 12) / 2, 12, 0xFFE6E6EA, alpha);
            }
            if (cfg.favorites.contains(id)) {
                icon(g, tex("icon_star"), x + 2, y + 2, 7, 0xFFFFD54A, alpha);
            }
            if (cfg.compactUi) {
                text(g, t("opt." + key), x + 25, y + (h() - 8) / 2, a(TEXT, alpha), 1f, false);
            } else {
                text(g, t("opt." + key), x + 25, y + 3, a(TEXT, alpha), 1f, false);
                text(g, t("desc." + key), x + 25, y + 13, a(TEXT_DIM, alpha), 0.75f, false);
            }
        }
    }

    /** The foldable title of a section. */
    private final class Header extends Row {
        Header(String name) {
            super(SECTION_ICONS[java.util.Arrays.asList(SECTIONS).indexOf(name)], name);
        }

        @Override
        int h() {
            return cfg.compactUi ? 20 : 28;
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
            boolean open = key.equals(openSection[category]);
            boolean hov = inside(mx, my, x, y, w, h());
            panel(g, FILL, x, y, w, h(), 7, a(open ? themed(0x55FFFFFF, accentMix(), 1f) : (hov ? 0x33FFFFFF : 0xB0141418), alpha));
            panel(g, STROKE, x, y, w, h(), 7, a(open || hov ? 0xCCFFFFFF : 0x55FFFFFF, alpha));
            icon(g, tex("icon_" + icon), x + 8, y + (h() - 14) / 2, 14, 0xFFFFFFFF, alpha);
            if (cfg.compactUi) {
                text(g, t("tab." + key), x + 29, y + (h() - 8) / 2, a(TEXT, alpha), 1f, true);
            } else {
                text(g, t("tab." + key), x + 29, y + 5, a(TEXT, alpha), 1f, true);
                text(g, t("tabdesc." + key), x + 29, y + 17, a(0xFFB4B4BC, alpha), 0.75f, false);
            }
            text(g, open ? "v" : ">", x + w - 14, y + (h() - 8) / 2, a(TEXT, alpha), 1f, true);
        }

        @Override
        boolean click(int x, int y, int w, double mx, double my) {
            if (!inside(mx, my, x, y, w, h())) return false;
            toggleSection(key);
            return true;
        }
    }

    private Row toggle(String icon, String key, BooleanSupplier get, Consumer<Boolean> set) {
        return new Row(icon, key) {
            float anim = get.getAsBoolean() ? 1f : 0f;

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                anim += ((get.getAsBoolean() ? 1f : 0f) - anim) * 0.3f;
                int sw = 26, sh = 12;
                int sx = x + w - sw - 8, sy = y + (h() - sh) / 2;
                panel(g, FILL, sx, sy, sw, sh, 6, a(blend(0xFF2B2B30, 0xFF000000 | themeColor(0x7C7C84), anim), alpha));
                panel(g, STROKE, sx, sy, sw, sh, 6, a(0x55FFFFFF, alpha));
                int kx = sx + 1 + (int) ((sw - sh) * anim);
                panel(g, FILL, kx, sy + 1, sh - 2, sh - 2, 5, a(0xFFF4F4F7, alpha));
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                if (!inside(mx, my, x, y, w, h())) return false;
                set.accept(!get.getAsBoolean());
                cfg.save();
                return true;
            }
        };
    }

    private Row slider(String icon, String key, float min, float max, float step, Supplier<Float> get,
                       Consumer<Float> set, Fmt fmt) {
        return new Row(icon, key) {
            int trackX(int x, int w) {
                return x + (int) (w * 0.46f);
            }

            int trackW(int x, int w) {
                return x + w - 38 - trackX(x, w);
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                float v = get.get();
                String s = switch (fmt) {
                    case PERCENT -> Math.round(v * 100f) + "%";
                    case TIMES -> String.format("%.1fx", v);
                    case INT -> String.valueOf(Math.round(v));
                };
                text(g, s, x + w - 8 - font.width(s), y + (h() - 8) / 2, a(TEXT, alpha), 1f, false);
                int tx = trackX(x, w);
                int tw = trackW(x, w);
                int ty = y + h() / 2 - 2;
                panel(g, FILL, tx, ty, tw, 4, 2, a(0xFF2A2A30, alpha));
                float p = Math.max(0f, Math.min(1f, (v - min) / (max - min)));
                int fw = Math.max(4, (int) (tw * p));
                for (int i = 0; i < fw; i++) {
                    float k = (float) i / Math.max(1, tw);
                    int c = blend(0xFFEDEDF2, gradient(k), 0.30f);
                    g.fill(tx + i, ty + 1, tx + i + 1, ty + 3, a(c, alpha));
                }
                panel(g, FILL, tx + fw - 4, ty - 2, 8, 8, 4, a(0xFFFFFFFF, alpha));
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                if (!inside(mx, my, trackX(x, w) - 6, y, trackW(x, w) + 12, h())) return false;
                drag(x, w, mx);
                return true;
            }

            @Override
            boolean draggable(int x, int w, double mx) {
                return mx >= trackX(x, w) - 6 && mx <= trackX(x, w) + trackW(x, w) + 6;
            }

            @Override
            void drag(int x, int w, double mx) {
                int tx = trackX(x, w);
                float p = (float) ((mx - tx) / trackW(x, w));
                p = Math.max(0f, Math.min(1f, p));
                float v = min + p * (max - min);
                v = Math.round(v / step) * step;
                set.accept(Math.max(min, Math.min(max, v)));
            }
        };
    }

    private Row action(String icon, String key, String label, Runnable run) {
        return new Row(icon, key) {
            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                int bw = font.width(label) + 16;
                int bx = x + w - bw - 6;
                int by = y + (h() - 14) / 2;
                boolean hovB = inside(mx, my, bx, by, bw, 14);
                panel(g, FILL, bx, by, bw, 14, 6, a(hovB ? 0x44FFFFFF : 0x80000000, alpha));
                panel(g, STROKE, bx, by, bw, 14, 6, a(hovB ? 0xCCFFFFFF : 0x66FFFFFF, alpha));
                text(g, label, bx + 8, by + 3, a(TEXT, alpha), 1f, false);
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                int bw = font.width(label) + 16;
                if (!inside(mx, my, x + w - bw - 6, y + (h() - 14) / 2, bw, 14)) return false;
                run.run();
                return true;
            }
        };
    }

    private Row info(String icon, String key, String value) {
        return new Row(icon, key) {
            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                base(g, x, y, w, false, alpha);
                text(g, value, x + w - 8 - (int) (font.width(value) * 0.75f), y + (h() - 6) / 2,
                    a(TEXT_DIM, alpha), 0.75f, false);
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                return false;
            }
        };
    }

    /** A value picked with two large arrow buttons: previous and next. */
    private <E extends Enum<E>> Row choice(String icon, String key, E[] all, Supplier<E> get, Consumer<E> set, String prefix) {
        return new Row(icon, key) {
            private static final int BOX = 112;
            private static final int ARROW = 18;

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                int bx = x + w - BOX - 6;
                int by = y + (h() - 14) / 2;
                arrow(g, bx, by, "<", inside(mx, my, bx, y, ARROW, h()), alpha);
                arrow(g, bx + BOX - ARROW, by, ">", inside(mx, my, bx + BOX - ARROW, y, ARROW, h()), alpha);
                String label = t(prefix + "." + low(get.get()));
                float ls = Math.min(1f, (BOX - ARROW * 2 - 4f) / Math.max(1, font.width(label)));
                text(g, label, bx + (BOX - (int) (font.width(label) * ls)) / 2, y + (h() - 8) / 2, a(TEXT, alpha), ls, false);
            }

            private void arrow(GuiGraphics g, int x, int y, String s, boolean hov, float alpha) {
                panel(g, FILL, x, y, ARROW, 14, 6, a(hov ? 0x44FFFFFF : 0x80000000, alpha));
                panel(g, STROKE, x, y, ARROW, 14, 6, a(hov ? 0xCCFFFFFF : 0x66FFFFFF, alpha));
                text(g, s, x + (ARROW - font.width(s)) / 2, y + 3, a(TEXT, alpha), 1f, false);
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                int bx = x + w - BOX - 6;
                if (!inside(mx, my, bx, y, BOX, h())) return false;
                int step = mx < bx + ARROW ? all.length - 1 : 1;
                set.accept(all[(get.get().ordinal() + step) % all.length]);
                cfg.save();
                buildTab();
                return true;
            }
        };
    }

    private Row swatches(String key, Supplier<String> get, Consumer<String> set) {
        return new Row("palette", key) {
            private static final int SIZE = 12;

            private int startX(int x) {
                return x + 82;
            }

            private int gap(int w) {
                return (w - 82 - 8 - 36 - PRESETS.length * SIZE) / (PRESETS.length - 1);
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                panel(g, FILL, x, y, w, h(), 6, a(ROW, alpha));
                panel(g, STROKE, x, y, w, h(), 6, a(BORDER, alpha));
                icon(g, tex("icon_palette"), x + 7, y + (h() - 12) / 2, 12, 0xFFE6E6EA, alpha);
                if (cfg.favorites.contains(id)) icon(g, tex("icon_star"), x + 2, y + 2, 7, 0xFFFFD54A, alpha);
                String label = t("opt." + key);
                float ls = Math.min(1f, 52f / Math.max(1, font.width(label)));
                text(g, label, x + 25, y + (h() - 8) / 2, a(TEXT, alpha), ls, false);
                int current = VisualsConfig.hex(get.get(), -1);
                for (int i = 0; i < PRESETS.length; i++) {
                    int sx = startX(x) + i * (SIZE + gap(w)), sy = y + (h() - SIZE) / 2;
                    if (current == PRESETS[i]) panel(g, STROKE, sx - 2, sy - 2, 16, 16, 8, a(0xFFFFFFFF, alpha));
                    panel(g, FILL, sx, sy, SIZE, SIZE, 6, a(0xFF000000 | PRESETS[i], alpha));
                }
                int bx = x + w - 36, by = y + (h() - 14) / 2;
                panel(g, FILL, bx, by, 30, 14, 6, a(0xFF000000 | Math.max(0, current), alpha));
                panel(g, STROKE, bx, by, 30, 14, 6, a(0xFFFFFFFF, alpha));
                text(g, "...", bx + 11, by + 1, a(current > 0x909090 ? 0xFF101014 : TEXT, alpha), 1f, false);
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                if (inside(mx, my, x + w - 38, y, 36, h())) {
                    client().setScreen(new ColorPickerScreen(WinVisualsScreen.this, get, set));
                    return true;
                }
                int step = SIZE + gap(w);
                for (int i = 0; i < PRESETS.length; i++) {
                    if (inside(mx, my, startX(x) + i * step - 1, y, Math.max(SIZE + 2, step), h())) {
                        set.accept(String.format("%06X", PRESETS[i]));
                        cfg.save();
                        buildTab();
                        return true;
                    }
                }
                return false;
            }
        };
    }

    // ---------------------------------------------------------------- drawing helpers

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("winvisuals", "textures/gui/" + name + ".png");
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui." + key);
    }

    private static String mcVersion() {
        return FabricLoader.getInstance().getModContainer("minecraft")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("1.21.11");
    }

    private static String configPath() {
        return ".minecraft/config/winvisuals.json";
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int a(int argb, float alpha) {
        int base = argb >>> 24;
        int na = Math.max(0, Math.min(255, (int) (base * alpha)));
        return (na << 24) | (argb & 0xFFFFFF);
    }

    private int themeColor(int fallback) {
        return switch (cfg.theme) {
            case MONO -> fallback;
            case VIOLET -> 0x9B6BFF;
            case OCEAN -> 0x2FA8E8;
            case SAKURA -> 0xF27BAA;
            case EMERALD -> 0x30C98B;
            case SUNSET -> 0xF28A3C;
        };
    }

    private float accentMix() {
        return 0.85f;
    }

    /** Tints a base colour with the theme accent and multiplies its opacity. */
    private int themed(int argb, float mix, float opacity) {
        int alpha = Math.min(255, (int) ((argb >>> 24) * opacity / 0.9f));
        if (opacity == 1f) alpha = argb >>> 24;
        int rgb = argb & 0xFFFFFF;
        if (cfg.theme != VisualsConfig.Theme.MONO) rgb = blend(0xFF000000 | rgb, 0xFF000000 | themeColor(rgb), mix) & 0xFFFFFF;
        return (alpha << 24) | rgb;
    }

    private static int argb(int alpha, int rgb) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    private static int blend(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Aurora gradient (green, cyan, violet) sampled at k in 0..1. */
    private static int gradient(float k) {
        k = Math.max(0f, Math.min(1f, k)) * 2f;
        return k < 1f ? blend(0xFF000000 | AURORA[0], 0xFF000000 | AURORA[1], k)
            : blend(0xFF000000 | AURORA[1], 0xFF000000 | AURORA[2], k - 1f);
    }

    private void text(GuiGraphics g, String s, int x, int y, int color, float sc, boolean shadow) {
        if ((color >>> 24) < 6) return;
        if (sc == 1f) {
            g.drawString(font, s, x, y, color, shadow);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc, sc);
        g.drawString(font, s, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    private void icon(GuiGraphics g, Identifier id, int x, int y, int size, int color, float alpha) {
        int c = a(color, alpha);
        if ((c >>> 24) < 4) return;
        int tex = id == LOGO ? 256 : 64;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, size, size, tex, tex, tex, tex, c);
    }

    private void blit(GuiGraphics g, Identifier id, int x, int y, int w, int h, int color) {
        if ((color >>> 24) < 3) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, h, 64, 64, 64, 64, color);
    }

    /** Nine-slice draw of a rounded-rect texture (24 px corners in a 64 px texture), tinted by colour. */
    private void panel(GuiGraphics g, Identifier tex, int x, int y, int w, int h, int r, int color) {
        if ((color >>> 24) < 3 || w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        final int c = 24, t = 64, m = t - 2 * c;
        var p = RenderPipelines.GUI_TEXTURED;
        g.blit(p, tex, x, y, 0f, 0f, r, r, c, c, t, t, color);
        g.blit(p, tex, x + w - r, y, (float) (t - c), 0f, r, r, c, c, t, t, color);
        g.blit(p, tex, x, y + h - r, 0f, (float) (t - c), r, r, c, c, t, t, color);
        g.blit(p, tex, x + w - r, y + h - r, (float) (t - c), (float) (t - c), r, r, c, c, t, t, color);
        if (w > 2 * r) {
            g.blit(p, tex, x + r, y, (float) c, 0f, w - 2 * r, r, m, c, t, t, color);
            g.blit(p, tex, x + r, y + h - r, (float) c, (float) (t - c), w - 2 * r, r, m, c, t, t, color);
        }
        if (h > 2 * r) {
            g.blit(p, tex, x, y + r, 0f, (float) c, r, h - 2 * r, c, m, t, t, color);
            g.blit(p, tex, x + w - r, y + r, (float) (t - c), (float) c, r, h - 2 * r, c, m, t, t, color);
        }
        if (w > 2 * r && h > 2 * r) {
            g.blit(p, tex, x + r, y + r, (float) c, (float) c, w - 2 * r, h - 2 * r, m, m, t, t, color);
        }
    }
}
