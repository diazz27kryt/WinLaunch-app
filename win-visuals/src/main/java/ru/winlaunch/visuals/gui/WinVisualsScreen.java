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
import ru.winlaunch.visuals.RenderResources;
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
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Win Visuals settings screen. Opens on Right Shift. A glass window over a space backdrop: a sidebar with the
 * logo and the five main sections, a header with window buttons, section tabs, a preview card and a list of
 * glass rows (switches, sliders, drop-down lists, the sky preset cards). Works with touch: dragging the list
 * scrolls it, sliders react to horizontal drags.
 */
public class WinVisualsScreen extends Screen {
    // ---- layout (GUI units)
    private static final int PW = 460;
    private static final int PH = 256;
    private static final int SW = 86;
    private static final int PAD = 8;
    private static final int GAP = 3;
    private static final int PREVIEW_W = 100;
    private static final int NAV_H = 24;
    private static final int NAV_STEP = 25;
    private static final int TAB_H = 16;

    // ---- colours
    private static final int PANEL = 0xB8090A10;
    private static final int SIDEBAR = 0xB0070810;
    private static final int ROW = 0x96101118;
    private static final int BORDER = 0x40FFFFFF;
    private static final int BORDER_HOT = 0xAAFFFFFF;
    private static final int TEXT = 0xFFF5F5F7;
    private static final int TEXT_DIM = 0xFF9A9AA6;

    /** Setting groups. They are the tabs inside the five main sections. */
    private static final String[] SECTIONS = {
        "sky", "visuals", "hits", "kill", "totem", "target", "particles", "trails", "cosmetics",
        "hud", "crosshair", "stretch", "interface", "resources", "color", "performance", "settings", "waypoints", "quick"
    };
    private static final String[] SECTION_ICONS = {
        "moon", "sparkle", "burst", "star", "burst", "ring", "particles", "spiral", "cube",
        "grid", "ring", "expand", "monitor", "cube", "palette", "bolt", "gear", "pin", "bolt"
    };
    private static final String[] CATEGORIES = {"world", "combat", "style", "screen", "render", "system"};
    private static final String[] CATEGORY_ICONS = {"moon", "burst", "sparkle", "monitor", "cube", "gear"};
    private static final String[][] CONTENTS = {
        {"sky", "waypoints"},
        {"kill", "hits", "totem", "target"},
        {"cosmetics"},
        {"hud", "crosshair", "stretch", "interface"},
        {"visuals", "trails", "particles", "resources", "color", "performance"},
        {"settings", "quick"}
    };
    private static final String[] PATTERNS = {"BURST", "RING", "SPIRAL", "FOUNTAIN"};
    /** Finger or mouse movement (GUI units) after which a press becomes a drag. */
    private static final int DRAG_SLOP = 4;
    private static final int[] PRESETS = {
        0xFFFFFF, 0xC8C8CE, 0xFF8FB8, 0xFF5C8A, 0xB48CFF, 0x6FB8FF, 0x5CF2C0, 0xFFD86B
    };
    private static final int[] AURORA = {0x2CFF9A, 0x27D8F0, 0x8C6CFF};
    private static final VisualsConfig.SkyPreset[] SKIES = VisualsConfig.SkyPreset.values();
    private static final int SKY_COLS = 4;

    private static final Identifier FILL = tex("round_fill");
    private static final Identifier STROKE = tex("round_stroke");
    private static final Identifier LOGO = tex("logo");
    private static final Identifier GLOW = tex("glow");
    private static final Identifier SPACE = tex("space_bg");

    private final VisualsConfig cfg = VisualsConfig.get();
    private final long openedAt = System.currentTimeMillis();
    private final List<Row> rows = new ArrayList<>();
    private int category = 0;
    /** The tab shown in each main section. */
    private final String[] openSection = new String[CATEGORIES.length];
    private final float[] navAnim = new float[CATEGORIES.length];
    private final float[] tabAnim = new float[SECTIONS.length];
    private final float[] skyAnim = new float[SKIES.length];
    private final float[] skyHover = new float[SKIES.length];
    /** What the list shows: the selected tab, search results or the favourites. */
    private enum View { TAB, SEARCH, FAVORITES }

    private View view = View.TAB;
    private String query = "";
    /** The tab the rows being built belong to. */
    private String building = "sky";
    private long tabChangedAt = 0;
    private int tabDir = 1;
    private Row active;
    private int scroll;
    /** A press on the list that has not yet turned into a scroll, a slider drag or a click. */
    private Row pressedRow;
    private boolean pressed, scrolling;
    private double pressX, pressY;
    private int pressScroll, pressedY;
    private boolean collapsed;
    private boolean closing;
    private long closeAt;
    private int px, py;
    private float scale = 1f;
    private long flashUntil;
    private Dropdown dropdown;
    private boolean dropPress, dropMoved;
    private double dropPressY;
    private int dropPressScroll;

    public WinVisualsScreen() {
        super(Component.literal("Win Visuals"));
        for (int c = 0; c < CONTENTS.length; c++) openSection[c] = CONTENTS[c][0];
        for (int i = 0; i < navAnim.length; i++) navAnim[i] = i == category ? 1f : 0f;
        buildTab();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 0..1: grows while the menu opens and falls while it closes. */
    private float visibility() {
        if (!cfg.uiAnimations) return closing ? 0f : 1f;
        long now = System.currentTimeMillis();
        float in = Math.min(1f, (now - openedAt) / 240f);
        float out = closing ? 1f - Math.min(1f, (now - closeAt) / 150f) : 1f;
        in = 1f - (1f - in) * (1f - in) * (1f - in);
        return Math.max(0f, in * out);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float vis = visibility();
        int w = this.width, h = this.height;
        g.fill(0, 0, w, h, a(0xFA020309, vis));
        // Cover-fit space picture.
        final int tw = 800, th = 450;
        float sa = (float) w / Math.max(1, h);
        int rw, rh;
        float u, v;
        if (sa > tw / (float) th) {
            rw = tw;
            rh = Math.round(tw / sa);
            u = 0f;
            v = (th - rh) / 2f;
        } else {
            rh = th;
            rw = Math.round(th * sa);
            v = 0f;
            u = (tw - rw) / 2f;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, SPACE, 0, 0, u, v, w, h, rw, rh, tw, th, a(0xFFFFFFFF, vis));
        float dim = Math.min(0.7f, Math.max(0f, cfg.backgroundDim * 0.75f));
        g.fill(0, 0, w, h, a(((int) (dim * 255f) << 24), vis));
        // A few twinkling stars and, now and then, a silver shooting streak.
        long now = System.currentTimeMillis();
        float t = (now % 3_600_000L) / 1000f;
        Random rnd = new Random(4242);
        for (int i = 0; i < 44; i++) {
            int sx = rnd.nextInt(Math.max(1, w)), sy = rnd.nextInt(Math.max(1, h * 7 / 10));
            float tw2 = 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (0.6f + rnd.nextFloat() * 1.8f) + rnd.nextFloat() * 20f));
            g.fill(sx, sy, sx + 1, sy + 1, a(argb((int) (230 * tw2), 0xDCE6FF), vis));
        }
        float cyc = (t % 9f) / 1.1f;
        if (cyc < 1f) {
            int sx = (int) (w * (0.15f + 0.5f * ((int) (t / 9f) % 3) / 3f)) + (int) (cyc * w * 0.22f);
            int sy = (int) (h * 0.08f) + (int) (cyc * h * 0.2f);
            for (int i = 0; i < 16; i++) {
                float fade = (1f - i / 16f) * (1f - cyc);
                g.fill(sx - i * 2, sy - i, sx - i * 2 + 2, sy - i + 1, a(argb((int) (200 * fade), 0xE8EEFF), vis));
            }
        }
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

    private int mainX() {
        return px + SW + 10;
    }

    private int mainW() {
        return PW - SW - 18;
    }

    private boolean hasPreview() {
        return view == View.TAB && !cfg.compactUi;
    }

    private int previewX() {
        return mainX();
    }

    private int contentX() {
        return mainX() + (hasPreview() ? PREVIEW_W + 6 : 0);
    }

    private int contentW() {
        return mainW() - (hasPreview() ? PREVIEW_W + 6 : 0) - 6;
    }

    private int tabsY() {
        return py + 35;
    }

    private int rowsTop() {
        return py + (view == View.TAB ? 57 : 42);
    }

    private int rowGap() {
        return cfg.compactUi ? 1 : GAP;
    }

    private int buttonsY() {
        return py + PH - PAD - 20;
    }

    private int listBottom() {
        return buttonsY() - 5;
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float vis = visibility();
        renderBackground(g, mouseX, mouseY, partialTick);

        scale = Math.max(0.3f, cfg.uiScale * fit()) * (0.96f + 0.04f * vis);
        double mx = toX(mouseX);
        double my = toY(mouseY);
        g.pose().pushMatrix();
        g.pose().translate(this.width / 2.0f, this.height / 2.0f);
        g.pose().scale(scale, scale);
        g.pose().translate(-this.width / 2.0f, -this.height / 2.0f);

        px = (this.width - PW) / 2;
        py = (this.height - PH) / 2 + (int) ((1f - vis) * 10);

        int h = panelH();
        glass(g, px, py, PW, h, 10, themed(PANEL, 0.10f, cfg.menuOpacity), themed(0x80FFFFFF, accentMix(), 1f), vis);

        if (collapsed) {
            renderBar(g, mx, my, vis);
        } else {
            renderSidebar(g, mx, my, vis);
            renderHeader(g, mx, my, vis);
            if (view == View.TAB) renderTabs(g, mx, my, vis);
            renderContent(g, mx, my, vis);
            renderButtons(g, mx, my, vis);
            if (dropdown != null) dropdown.render(g, mx, my, vis);
        }
        g.pose().popMatrix();
    }

    /** A frosted-glass rounded panel: soft halo, dark body, a lighter sheen on top and a silver outline. */
    private void glass(GuiGraphics g, int x, int y, int w, int h, int r, int fill, int stroke, float alpha) {
        panel(g, STROKE, x - 2, y - 2, w + 4, h + 4, r + 2, a(0x16FFFFFF, alpha));
        panel(g, FILL, x, y, w, h, r, a(fill, alpha));
        if (h > 24) panel(g, FILL, x + 1, y + 1, w - 2, Math.min(h - 2, Math.max(r * 2, h / 4)), r, a(0x0EFFFFFF, alpha));
        panel(g, STROKE, x, y, w, h, r, a(stroke, alpha));
    }

    private void renderBar(GuiGraphics g, double mx, double my, float ease) {
        icon(g, LOGO, px + 8, py + 4, 22, 0xFFFFFFFF, ease);
        text(g, "WinVisuals", px + 36, py + 10, a(TEXT, ease), 1f, true);
        windowButtons(g, mx, my, ease);
    }

    private int navY(int i) {
        return py + 78 + i * NAV_STEP;
    }

    private void renderSidebar(GuiGraphics g, double mx, double my, float ease) {
        int sx = px + 6, sy = py + 6, sw = SW - 4, sh = PH - 12;
        glass(g, sx, sy, sw, sh, 8, themed(SIDEBAR, 0.07f, cfg.menuOpacity), 0x40FFFFFF, ease);

        // Logo with a soft halo, name below.
        blit(g, GLOW, sx + sw / 2 - 34, py + 8, 68, 56, a(0x38FFFFFF, ease));
        icon(g, LOGO, sx + (sw - 44) / 2, py + 12, 44, 0xFFFFFFFF, ease);
        String name = "WinVisuals";
        float ns = Math.min(1.2f, (sw - 8f) / Math.max(1, font.width(name)));
        text(g, name, sx + (sw - (int) (font.width(name) * ns)) / 2, py + 58, a(TEXT, ease), ns, true);

        for (int i = 0; i < CATEGORIES.length; i++) {
            int ty = navY(i);
            boolean sel = i == category && view == View.TAB;
            boolean hov = inside(mx, my, sx + 5, ty, sw - 10, NAV_H);
            navAnim[i] += ((sel ? 1f : (hov ? 0.35f : 0f)) - navAnim[i]) * 0.25f;
            float k = navAnim[i];
            if (k > 0.02f) {
                blit(g, GLOW, sx + 2, ty - 6, sw - 4, NAV_H + 12, a(0x30FFFFFF, ease * Math.max(0f, k - 0.3f) / 0.7f));
            }
            panel(g, FILL, sx + 5, ty, sw - 10, NAV_H, 8, a(blend(0x66000000, themed(0xB0FFFFFF, accentMix(), 1f), k * 0.55f) & 0xFFFFFF | ((int) (0x66 + 0x44 * k) << 24), ease));
            panel(g, STROKE, sx + 5, ty, sw - 10, NAV_H, 8, a(blend(0x38FFFFFF, 0xFFFFFFFF, k) & 0xFFFFFF | ((int) (0x38 + 0xA0 * k) << 24), ease));
            icon(g, tex("icon_" + CATEGORY_ICONS[i]), sx + 11, ty + (NAV_H - 14) / 2, 14, blend(0xFFB4B4BC, 0xFFFFFFFF, k), ease);
            String label = t("cat." + CATEGORIES[i]);
            float ls = Math.min(1f, (sw - 38f) / Math.max(1, font.width(label)));
            text(g, label, sx + 30, ty + (NAV_H - 8) / 2, a(blend(0xFFC4C4CA, TEXT, k), ease), ls, k > 0.5f);
        }
        String ver = "WinVisuals v" + modVersion();
        float vs = Math.min(0.8f, (sw - 8f) / Math.max(1, font.width(ver)));
        text(g, ver, sx + (sw - (int) (font.width(ver) * vs)) / 2, py + PH - 20, a(TEXT_DIM, ease), vs, false);
    }

    private void renderHeader(GuiGraphics g, double mx, double my, float ease) {
        int cx = mainX();
        icon(g, tex("icon_" + CATEGORY_ICONS[category]), cx, py + 9, 20, 0xFFFFFFFF, ease);
        String title = view == View.TAB ? t("cat." + CATEGORIES[category]) : t("view." + low(view));
        String sub = view == View.TAB ? t("catdesc." + CATEGORIES[category])
            : view == View.SEARCH ? "> " + query + (System.currentTimeMillis() / 400 % 2 == 0 ? "_" : "") : t("view.favhint");
        text(g, title, cx + 27, py + 8, a(TEXT, ease), 1.5f, true);
        float ss = Math.min(0.8f, (closeX() - 66f - (cx + 27)) / Math.max(1, font.width(sub)));
        text(g, sub, cx + 27, py + 22, a(TEXT_DIM, ease), ss, false);
        circleButton(g, closeX() - 60, py + 8, view == View.SEARCH || inside(mx, my, closeX() - 60, py + 8, 16, 16), ease, "ring");
        circleButton(g, closeX() - 40, py + 8, view == View.FAVORITES || inside(mx, my, closeX() - 40, py + 8, 16, 16), ease, "star");
        windowButtons(g, mx, my, ease);
    }

    private void windowButtons(GuiGraphics g, double mx, double my, float ease) {
        int cx = closeX();
        int by = py + 8;
        circleButton(g, cx - 20, by, inside(mx, my, cx - 20, by, 16, 16), ease, "minus");
        circleButton(g, cx, by, inside(mx, my, cx, by, 16, 16), ease, "close");
    }

    private int closeX() {
        return px + PW - PAD - 16;
    }

    private void circleButton(GuiGraphics g, int x, int y, boolean hov, float ease, String icon) {
        panel(g, FILL, x, y, 16, 16, 8, a(hov ? 0x55FFFFFF : 0x99000000, ease));
        panel(g, STROKE, x, y, 16, 16, 8, a(hov ? 0xCCFFFFFF : 0x66FFFFFF, ease));
        icon(g, tex("icon_" + icon), x + 4, y + 4, 8, 0xFFFFFFFF, ease);
    }

    // ---- tabs

    private int[] tabLayout() {
        String[] names = CONTENTS[category];
        int n = names.length;
        int[] w = new int[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            w[i] = font.width(t("tab." + names[i])) + 20;
            total += w[i];
        }
        int avail = mainW() - 5 * (n - 1);
        float k = total > avail ? (float) avail / total : 1f;
        int[] out = new int[n * 2];
        int x = mainX();
        for (int i = 0; i < n; i++) {
            int wi = Math.round(w[i] * k);
            out[i * 2] = x;
            out[i * 2 + 1] = wi;
            x += wi + 5;
        }
        return out;
    }

    private void renderTabs(GuiGraphics g, double mx, double my, float ease) {
        String[] names = CONTENTS[category];
        int[] lay = tabLayout();
        int y = tabsY();
        for (int i = 0; i < names.length; i++) {
            int x = lay[i * 2], w = lay[i * 2 + 1];
            int idx = java.util.Arrays.asList(SECTIONS).indexOf(names[i]);
            boolean sel = names[i].equals(openSection[category]);
            boolean hov = inside(mx, my, x, y, w, TAB_H);
            tabAnim[idx] += ((sel ? 1f : (hov ? 0.3f : 0f)) - tabAnim[idx]) * 0.25f;
            float k = tabAnim[idx];
            if (k > 0.5f) blit(g, GLOW, x - 4, y - 5, w + 8, TAB_H + 10, a(0x26FFFFFF, ease * (k - 0.5f) * 2f));
            panel(g, FILL, x, y, w, TAB_H, 8, a((int) (0x60 + 0x40 * k) << 24 | (blend(0xFF050508, themed(0xFFFFFFFF, accentMix(), 1f), k * 0.45f) & 0xFFFFFF), ease));
            panel(g, STROKE, x, y, w, TAB_H, 8, a((int) (0x40 + 0xB0 * k) << 24 | 0xFFFFFF, ease));
            String label = t("tab." + names[i]);
            float ls = Math.min(1f, (w - 10f) / Math.max(1, font.width(label)));
            int tw = (int) (font.width(label) * ls);
            text(g, label, x + (w - tw) / 2, y + (TAB_H - (int) (8 * ls)) / 2, a(blend(0xFFC4C4CA, TEXT, k), ease), ls, false);
        }
    }

    // ---- list

    private void renderContent(GuiGraphics g, double mx, double my, float ease) {
        int cx = contentX();
        int cw = contentW();
        int top = rowsTop();
        int bottom = listBottom();
        long now = System.currentTimeMillis();
        float slide = 1f;
        if (cfg.uiAnimations && tabChangedAt > 0) {
            slide = Math.min(1f, (now - tabChangedAt) / 180f);
            slide = 1f - (1f - slide) * (1f - slide);
        }
        if (hasPreview()) {
            drawPreview(g, previewX(), top, PREVIEW_W, bottom - top, ease * (0.3f + 0.7f * slide));
        }
        clampScroll();
        boolean over = my >= top && my < bottom;
        g.enableScissor(cx - 3, top - 1, cx + cw + 6, bottom + 1);
        int y = top - scroll;
        int idx = 0;
        for (Row r : rows) {
            if (y + r.h() > top && y < bottom) {
                float ra = ease;
                int off = 0;
                if (cfg.uiAnimations && tabChangedAt > 0) {
                    float rk = Math.max(0f, Math.min(1f, (now - tabChangedAt - idx * 22L) / 170f));
                    rk = 1f - (1f - rk) * (1f - rk);
                    ra = ease * rk;
                    off = (int) ((1f - rk) * 8 * tabDir);
                }
                r.render(g, cx + off, y, cw, over ? mx : -1000, over ? my : -1000, ra);
            }
            y += r.h() + rowGap();
            idx++;
        }
        g.disableScissor();

        int max = maxScroll();
        if (max > 0) {
            int view = bottom - top;
            int bar = Math.max(14, view * view / (view + max));
            int by = top + (view - bar) * scroll / max;
            panel(g, FILL, cx + cw + 1, top, 3, bottom - top, 1, a(0x22FFFFFF, ease));
            panel(g, FILL, cx + cw + 1, by, 3, bar, 1, a(0xAAFFFFFF, ease));
        }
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
        int cx = mainX();
        int cw = mainW();
        int by = buttonsY();
        int rw = Math.min(160, cw / 2 - 4);
        int aw = 100;
        button(g, cx + (hasPreview() ? 0 : 0), by, rw, 20, "refresh", t("reset"), inside(mx, my, cx, by, rw, 20), false, ease);
        boolean flash = System.currentTimeMillis() < flashUntil;
        button(g, cx + cw - aw, by, aw, 20, "check", t("apply"),
            inside(mx, my, cx + cw - aw, by, aw, 20), flash, ease);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String icon, String label, boolean hov,
                        boolean flash, float ease) {
        if (hov || flash) blit(g, GLOW, x - 4, y - 5, w + 8, h + 10, a(0x26FFFFFF, ease));
        panel(g, FILL, x, y, w, h, 9, a(flash ? 0x66FFFFFF : (hov ? 0x40FFFFFF : 0xA0000000), ease));
        panel(g, STROKE, x, y, w, h, 9, a(hov || flash ? 0xEEFFFFFF : 0x77FFFFFF, ease));
        float ls = Math.min(1f, (w - 34f) / Math.max(1, font.width(label)));
        int tw = (int) (font.width(label) * ls);
        int total = 12 + 5 + tw;
        int bx = x + (w - total) / 2;
        icon(g, tex("icon_" + icon), bx, y + (h - 12) / 2, 12, 0xFFFFFFFF, ease);
        text(g, label, bx + 17, y + (h - (int) (8 * ls)) / 2, a(TEXT, ease), ls, false);
    }

    // ---------------------------------------------------------------- preview card

    private static Identifier skyTex(VisualsConfig.SkyPreset p) {
        return Identifier.fromNamespaceAndPath("winvisuals", "textures/gui/sky/" + low(p) + ".png");
    }

    /** Draws the middle of a texture so that it covers the box. */
    private void cover(GuiGraphics g, Identifier id, int tw, int th, int x, int y, int w, int h, int color) {
        if ((color >>> 24) < 3 || w <= 0 || h <= 0) return;
        float ba = (float) w / h, ta = (float) tw / th;
        int rw, rh;
        float u, v;
        if (ba > ta) {
            rw = tw;
            rh = Math.max(1, Math.round(tw / ba));
            u = 0f;
            v = (th - rh) / 2f;
        } else {
            rh = th;
            rw = Math.max(1, Math.round(th * ba));
            v = 0f;
            u = (tw - rw) / 2f;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, rw, rh, tw, th, color);
    }

    private void drawPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        glass(g, x, y, w, h, 8, 0x80000000, 0x55FFFFFF, alpha);
        int ix = x + 3, iy = y + 3, iw = w - 6, ih = h - 6;
        g.enableScissor(ix, iy, ix + iw, iy + ih);
        switch (category) {
            case 0 -> drawSkyPreview(g, ix, iy, iw, ih, alpha);
            case 1 -> drawCombatPreview(g, ix, iy, iw, ih, alpha);
            case 2 -> drawStylePreview(g, ix, iy, iw, ih, alpha);
            case 3 -> drawScreenPreview(g, ix, iy, iw, ih, alpha);
            case 4 -> drawRenderPreview(g, ix, iy, iw, ih, alpha);
            default -> drawSystemPreview(g, ix, iy, iw, ih, alpha);
        }
        g.disableScissor();
        panel(g, STROKE, x, y, w, h, 8, a(0x66FFFFFF, alpha));
    }

    private void drawSkyPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        cover(g, skyTex(cfg.skyPreset), 192, 108, x, y, w, h, a(0xFFFFFFFF, alpha));
        if (cfg.skyPreset != VisualsConfig.SkyPreset.VANILLA && cfg.skyStars) {
            Random rnd = new Random(1207);
            for (int i = 0; i < 26; i++) {
                int sx = x + rnd.nextInt(w), sy = y + rnd.nextInt(Math.max(1, h * 3 / 4));
                float tw = 0.4f + 0.6f * (float) Math.abs(Math.sin(t * (0.8f + rnd.nextFloat() * 2f) + rnd.nextFloat() * 20f));
                g.fill(sx, sy, sx + 1, sy + 1, a(argb((int) (230 * tw), 0xFFFFFF), alpha));
            }
        }
        // Dark ground so the picture reads as a landscape.
        for (int i = 0; i < w; i++) {
            float tri = Math.abs((i % 9) / 4.5f - 1f);
            float env = 0.5f + 0.5f * (float) Math.sin(i * 0.06f + 2f);
            int th = (int) (h * 0.05f + (1f - tri) * h * 0.04f * env + env * h * 0.03f);
            g.fill(x + i, y + h - th, x + i + 1, y + h, a(0xFF020204, alpha));
        }
        g.fillGradient(x, y + h - 26, x + w, y + h, a(0x00000000, alpha), a(0xC0000000, alpha));
        String name = t("sky." + low(cfg.skyPreset));
        float ls = Math.min(1f, (w - 8f) / Math.max(1, font.width(name)));
        text(g, name, x + (w - (int) (font.width(name) * ls)) / 2, y + h - 12, a(TEXT, alpha), ls, true);
    }

    private void drawCombatPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        g.fillGradient(x, y, x + w, y + h, a(0xFF05060C, alpha), a(0xFF181432, alpha));
        int cx = x + w / 2, cy = y + h / 2 - 6;
        blit(g, GLOW, cx - 46, cy - 50, 92, 100, a(0x40905CFF, alpha));
        int accent = themeColor(0xB48CFF);
        boolean fx = cfg.killEffects || cfg.hitEffects;
        drawPlayer(g, cx, y + h - 22, 3, alpha, false, t);
        if (fx) {
            float k = Math.max(0.3f, cfg.effectIntensity);
            int n = (int) (10 * Math.min(1.5f, k)) + 4;
            for (int i = 0; i < n; i++) {
                float ph = (t * 0.5f + i / (float) n) % 1f;
                double ang = i * 2.4 + t * 0.7;
                float rad = 14 + 30 * ph;
                int sx = cx + (int) (Math.cos(ang) * rad);
                int sy = cy + 10 - (int) (ph * 46) + (int) (Math.sin(ang) * 6);
                float fade = (float) Math.sin(ph * Math.PI);
                blit(g, GLOW, sx - 4, sy - 4, 8, 8, a(argb((int) (200 * fade), i % 3 == 0 ? 0xFFFFFF : accent), alpha));
                g.fill(sx, sy, sx + 1, sy + 1, a(argb((int) (255 * fade), 0xFFFFFF), alpha));
            }
        }
        if (cfg.hitEffects) {
            float ph = (t % 1.8f) / 1.8f;
            if (ph < 0.5f) {
                float r = 6 + ph * 44;
                for (int i = 0; i < 10; i++) {
                    double ang = i * Math.PI / 5;
                    int sx = cx + (int) (Math.cos(ang) * r), sy = cy + (int) (Math.sin(ang) * r);
                    g.fill(sx, sy, sx + 2, sy + 2, a(argb((int) (255 * (1f - ph * 2f)), 0xFFFFFF), alpha));
                }
            }
        }
        String name = t("tab." + openSection[category]);
        float ls = Math.min(1f, (w - 8f) / Math.max(1, font.width(name)));
        text(g, name, x + (w - (int) (font.width(name) * ls)) / 2, y + h - 11, a(TEXT_DIM, alpha), ls, false);
    }

    private void drawStylePreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        g.fillGradient(x, y, x + w, y + h, a(0xFF07070C, alpha), a(0xFF15151E, alpha));
        int cx = x + w / 2;
        blit(g, GLOW, cx - 48, y + h / 2 - 54, 96, 108, a(0x30FFFFFF, alpha));
        // Pedestal ring.
        for (int i = 0; i < 28; i++) {
            double ang = t * 0.5 + i * Math.PI / 14;
            int sx = cx + (int) (Math.cos(ang) * 30), sy = y + h - 17 + (int) (Math.sin(ang) * 6);
            g.fill(sx, sy, sx + 1, sy + 1, a(argb(i % 2 == 0 ? 150 : 70, 0xFFFFFF), alpha));
        }
        drawPlayer(g, cx, y + h - 20, 3, alpha, true, t);
    }

    /** A blocky player seen from the front. With {@code cosmetics} the enabled decorations are drawn on it. */
    private void drawPlayer(GuiGraphics g, int cx, int base, int u, float alpha, boolean cosmetics, float t) {
        int head = base - 32 * u, body = base - 24 * u, legs = base - 12 * u;
        boolean glow = cosmetics && cfg.cosmeticGlow;
        if (glow) blit(g, GLOW, cx - 40, head - 6, 80, 32 * u + 12, a(0x40FFFFFF, alpha));
        if (cosmetics && cfg.cosmeticAura) aura(g, cx, base, u, alpha, t, false);
        if (cosmetics && cfg.cosmeticWings) {
            float flap = 0.85f + 0.15f * (float) Math.sin(t * 2.2f);
            for (int j = 0; j < 12; j++) {
                int wid = (int) ((6 + (j < 6 ? j * 3 : (12 - j) * 3)) * flap);
                int yy = body - 8 + j * 2;
                g.fill(cx - 4 * u - wid, yy, cx - 4 * u, yy + 2, a(0x88E8EAF4, alpha));
                g.fill(cx + 4 * u, yy, cx + 4 * u + wid, yy + 2, a(0x88E8EAF4, alpha));
            }
        }
        if (cosmetics && cfg.cosmeticCape) {
            int cc = cfg.capeDesign == VisualsConfig.CapeDesign.WINVISUALS ? 0xFFC9CCD8 : 0xFF7C8CFF;
            g.fill(cx - 5 * u, body, cx + 5 * u, base - 4 * u, a(cc, alpha));
            g.fill(cx - 5 * u, body, cx - 5 * u + 1, base - 4 * u, a(0xFFFFFFFF, alpha));
            g.fill(cx + 5 * u - 1, body, cx + 5 * u, base - 4 * u, a(0xFFFFFFFF, alpha));
        }
        // legs, body, arms
        g.fill(cx - 4 * u, legs, cx + 4 * u, base, a(0xFF0E0E13, alpha));
        g.fill(cx - 4 * u, base - 2 * u, cx + 4 * u, base, a(0xFFEDEDF2, alpha));
        g.fill(cx, legs, cx + 1, base - 2 * u, a(0xFF2A2A32, alpha));
        g.fill(cx - 4 * u, body, cx + 4 * u, legs, a(0xFF14141A, alpha));
        g.fill(cx - 4 * u, body, cx + 4 * u, body + u, a(0xFFEDEDF2, alpha));
        g.fill(cx - 1, body + u, cx + 1, legs, a(0xFFEDEDF2, alpha));
        g.fill(cx - 8 * u, body, cx - 4 * u, legs, a(0xFF101015, alpha));
        g.fill(cx + 4 * u, body, cx + 8 * u, legs, a(0xFF101015, alpha));
        g.fill(cx - 8 * u, legs - 2 * u, cx - 4 * u, legs, a(0xFFEDEDF2, alpha));
        g.fill(cx + 4 * u, legs - 2 * u, cx + 8 * u, legs, a(0xFFEDEDF2, alpha));
        // head
        g.fill(cx - 4 * u, head, cx + 4 * u, body, a(0xFFD8D8E0, alpha));
        g.fill(cx - 4 * u, head, cx + 4 * u, head + 2 * u, a(0xFFF1F1F6, alpha));
        g.fill(cx - 4 * u, head + 2 * u, cx - 3 * u, head + 4 * u, a(0xFFF1F1F6, alpha));
        g.fill(cx + 3 * u, head + 2 * u, cx + 4 * u, head + 4 * u, a(0xFFF1F1F6, alpha));
        g.fill(cx - 3 * u, head + 4 * u, cx - u, head + 5 * u, a(0xFF202028, alpha));
        g.fill(cx + u, head + 4 * u, cx + 3 * u, head + 5 * u, a(0xFF202028, alpha));
        if (!cosmetics) return;
        if (cfg.cosmeticMask) {
            g.fill(cx - 4 * u, head + 5 * u, cx + 4 * u, body, a(0xFF0B0B10, alpha));
            g.fill(cx - 4 * u, head + 5 * u, cx + 4 * u, head + 5 * u + 1, a(0xAAFFFFFF, alpha));
        }
        if (cfg.glasses != VisualsConfig.GlassesStyle.OFF) {
            int gc = cfg.glasses == VisualsConfig.GlassesStyle.HEART ? 0xFFFF5C8A
                : (cfg.glasses == VisualsConfig.GlassesStyle.ROUND ? 0xFF3A3A55 : 0xFF000000);
            g.fill(cx - 4 * u, head + 4 * u - 1, cx + 4 * u, head + 4 * u, a(gc, alpha));
            g.fill(cx - 3 * u - 1, head + 3 * u, cx - u + 1, head + 5 * u + 1, a(gc, alpha));
            g.fill(cx + u - 1, head + 3 * u, cx + 3 * u + 1, head + 5 * u + 1, a(gc, alpha));
            g.fill(cx - 3 * u, head + 3 * u + 1, cx - u, head + 5 * u, a(0x66AFC8FF, alpha));
            g.fill(cx + u, head + 3 * u + 1, cx + 3 * u, head + 5 * u, a(0x66AFC8FF, alpha));
        }
        if (cfg.cosmeticHat) {
            switch (cfg.hatStyle) {
                case CONE -> {
                    for (int i = 0; i < 6; i++) {
                        int half = (int) ((4 * u) * (1f - i / 6.4f));
                        g.fill(cx - half, head - (i + 1) * 4, cx + half, head - i * 4, a(0xFFB48CFF, alpha));
                    }
                }
                case SANTA -> {
                    g.fill(cx - 4 * u, head - 3 * u, cx + 4 * u, head, a(0xFFE23B3B, alpha));
                    g.fill(cx - 5 * u, head - u, cx + 5 * u, head, a(0xFFF4F4F7, alpha));
                    g.fill(cx - u, head - 4 * u, cx + 2 * u, head - 3 * u, a(0xFFF4F4F7, alpha));
                }
                case PROPELLER -> {
                    g.fill(cx - 4 * u, head - 2 * u, cx + 4 * u, head, a(0xFF4A8CFF, alpha));
                    int sw = (int) (Math.abs(Math.cos(t * 9f)) * 8 * u) + 2;
                    g.fill(cx - sw, head - 2 * u - 2, cx + sw, head - 2 * u, a(0xFFF0F0F4, alpha));
                    g.fill(cx - 1, head - 3 * u, cx + 1, head - 2 * u, a(0xFFF0F0F4, alpha));
                }
                default -> {
                    g.fill(cx - 5 * u, head - u, cx + 5 * u, head, a(0xFF0B0B10, alpha));
                    g.fill(cx - 3 * u, head - 5 * u, cx + 3 * u, head - u, a(0xFF14141A, alpha));
                    g.fill(cx - 3 * u, head - 2 * u, cx + 3 * u, head - u, a(0xFFB48CFF, alpha));
                }
            }
        }
        if (cfg.cosmeticHalo) {
            for (int i = 0; i < 20; i++) {
                double ang = t * 1.4 + i * Math.PI / 10;
                int sx = cx + (int) (Math.cos(ang) * 5 * u), sy = head - 6 - (cfg.cosmeticHat ? 12 : 0) + (int) (Math.sin(ang) * 2);
                blit(g, GLOW, sx - 3, sy - 3, 6, 6, a(0x66FFE9A0, alpha));
                g.fill(sx, sy, sx + 1, sy + 1, a(0xFFFFF4C8, alpha));
            }
        }
        if (cfg.cosmeticAura) aura(g, cx, base, u, alpha, t, true);
    }

    private void aura(GuiGraphics g, int cx, int base, int u, float alpha, float t, boolean front) {
        int mid = base - 16 * u;
        for (int i = 0; i < 22; i++) {
            double ang = t * 1.3 + i * Math.PI * 2 / 22;
            boolean isFront = Math.sin(ang) >= 0;
            if (isFront != front) continue;
            int sx, sy;
            switch (cfg.auraStyle) {
                case HELIX -> {
                    sx = cx + (int) (Math.cos(ang * 2) * 7 * u);
                    sy = base - (int) (((i / 22.0 + t * 0.15) % 1.0) * 32 * u);
                }
                case ORBIT -> {
                    sx = cx + (int) (Math.cos(ang) * 8 * u);
                    sy = mid + (int) (Math.sin(ang) * 6 * u * 0.5 + Math.cos(ang) * 2 * u);
                }
                default -> {
                    int ringN = i % 2;
                    sx = cx + (int) (Math.cos(ang) * 7 * u);
                    sy = mid + (ringN == 0 ? -7 * u : 7 * u) + (int) (Math.sin(ang) * 2 * u);
                }
            }
            blit(g, GLOW, sx - 4, sy - 4, 8, 8, a(0x66C8D0FF, alpha));
            g.fill(sx, sy, sx + 2, sy + 1, a(0xFFFFFFFF, alpha));
        }
    }

    private void drawScreenPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        String sec = openSection[category];
        // Scene: dark dusk with pines on the horizon.
        g.fillGradient(x, y, x + w, y + h, a(0xFF0B0D18, alpha), a(0xFF3A3A48, alpha));
        Random srnd = new Random(900);
        for (int i = 0; i < 24; i++) {
            int sx = x + srnd.nextInt(w), sy = y + srnd.nextInt(Math.max(1, h / 2));
            g.fill(sx, sy, sx + 1, sy + 1, a(argb(60 + srnd.nextInt(150), 0xDCE6FF), alpha));
        }
        int horizon = y + h * 62 / 100;
        for (int i = 0; i < w; i++) {
            float tri = Math.abs((i % 11) / 5.5f - 1f);
            float env = 0.5f + 0.5f * (float) Math.sin(i * 0.07f + 1f);
            int th = (int) (h * 0.05f + (1f - tri) * h * 0.07f * env + env * h * 0.03f);
            g.fill(x + i, horizon - th, x + i + 1, horizon, a(0xFF050508, alpha));
        }
        g.fillGradient(x, horizon, x + w, y + h, a(0xFF18181F, alpha), a(0xFF0A0A0E, alpha));
        float hudA = cfg.showHud ? alpha : alpha * 0.25f;
        // Hearts and hotbar.
        int hbY = y + h - 20, slot = Math.max(6, (w - 8) / 9);
        int hbX = x + (w - slot * 9) / 2;
        for (int i = 0; i < 9; i++) {
            g.fill(hbX + i * slot, hbY, hbX + (i + 1) * slot - 1, hbY + slot - 1, a(0x88101015, hudA));
            g.fill(hbX + i * slot, hbY, hbX + (i + 1) * slot - 1, hbY + 1, a(0x66FFFFFF, hudA));
        }
        g.fill(hbX, hbY, hbX + slot - 1, hbY + slot - 1, a(0x66FFFFFF, hudA));
        for (int i = 0; i < 10; i++) {
            int hx = hbX + (i * (slot * 9)) / 10;
            g.fill(hx, hbY - 8, hx + 4, hbY - 4, a(i < 8 ? 0xFFE0384A : 0xFF4A1A22, hudA));
        }
        // Crosshair.
        int cx = x + w / 2, cy = y + h * 40 / 100;
        if ("crosshair".equals(sec) && cfg.crosshair) {
            int s = Math.max(2, cfg.crosshairSize / 2), gap = cfg.crosshairGap / 2 + 1;
            int col = a(0xFF000000 | VisualsConfig.hex(cfg.crosshairColor, 0xFFFFFF), alpha);
            switch (cfg.crosshairStyle) {
                case DOT -> g.fill(cx - 1, cy - 1, cx + 1, cy + 1, col);
                case CIRCLE -> {
                    for (int i = 0; i < 16; i++) {
                        double ang = i * Math.PI / 8;
                        g.fill(cx + (int) (Math.cos(ang) * (s + gap)), cy + (int) (Math.sin(ang) * (s + gap)),
                            cx + (int) (Math.cos(ang) * (s + gap)) + 1, cy + (int) (Math.sin(ang) * (s + gap)) + 1, col);
                    }
                }
                case SQUARE -> {
                    g.fill(cx - s - gap, cy - s - gap, cx + s + gap, cy - s - gap + 1, col);
                    g.fill(cx - s - gap, cy + s + gap - 1, cx + s + gap, cy + s + gap, col);
                    g.fill(cx - s - gap, cy - s - gap, cx - s - gap + 1, cy + s + gap, col);
                    g.fill(cx + s + gap - 1, cy - s - gap, cx + s + gap, cy + s + gap, col);
                }
                default -> {
                    g.fill(cx - gap - s, cy, cx - gap, cy + 1, col);
                    g.fill(cx + gap, cy, cx + gap + s, cy + 1, col);
                    if (cfg.crosshairStyle != VisualsConfig.CrosshairStyle.T_SHAPE) g.fill(cx, cy - gap - s, cx + 1, cy - gap, col);
                    g.fill(cx, cy + gap, cx + 1, cy + gap + s, col);
                }
            }
        } else {
            g.fill(cx - 3, cy, cx + 4, cy + 1, a(0xAAFFFFFF, alpha));
            g.fill(cx, cy - 3, cx + 1, cy + 4, a(0xAAFFFFFF, alpha));
        }
        if ("stretch".equals(sec) && cfg.stretch != VisualsConfig.Stretch.OFF) {
            String r = t("stretch." + low(cfg.stretch));
            text(g, r, x + (w - font.width(r)) / 2, y + 6, a(TEXT, alpha), 1f, true);
        }
        String name = t("tab." + sec);
        float ls = Math.min(1f, (w - 8f) / Math.max(1, font.width(name)));
        text(g, name, x + (w - (int) (font.width(name) * ls)) / 2, y + h - 10, a(TEXT_DIM, alpha), ls, false);
    }

    private void drawRenderPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.fillGradient(x, y, x + w, y + h, a(0xFF080A10, alpha), a(0xFF171B28, alpha));
        int left = x + 7;
        text(g, "PLAYER", left, y + 8, a(TEXT_DIM, alpha), 0.75f, false);
        text(g, "FOCUS 8x8", left, y + 19, a(0xFFB7E5A0, alpha), 0.92f, true);
        g.fill(left, y + 31, x + w - 7, y + 35, a(0xFF4F8E32, alpha));
        text(g, "BEAUTY", left, y + 43, a(0xFFFFD49A, alpha), 0.9f, true);
        g.fill(left, y + 55, x + w - 7, y + 59, a(0xFFB77C42, alpha));
        String activePack = t("pack." + low(cfg.renderPack));
        float fit = Math.min(0.82f, (w - 12f) / Math.max(1, font.width(activePack)));
        text(g, activePack, left, y + h - 12, a(TEXT_DIM, alpha), fit, false);
    }

    private void drawSystemPreview(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        g.fillGradient(x, y, x + w, y + h, a(0xFF05050A, alpha), a(0xFF12121C, alpha));
        int cx = x + w / 2, cy = y + h / 2 - 4;
        blit(g, GLOW, cx - 50, cy - 50, 100, 100, a(0x40FFFFFF, alpha));
        for (int ring = 0; ring < 2; ring++) {
            for (int i = 0; i < 36; i++) {
                double ang = t * (ring == 0 ? 0.7 : -0.5) + i * Math.PI / 18;
                int sx = cx + (int) (Math.cos(ang) * (ring == 0 ? 40 : 30));
                int sy = cy + (int) (Math.sin(ang) * (ring == 0 ? 14 : 10)) + (ring == 0 ? 6 : -4);
                float k = (float) (0.5 + 0.5 * Math.sin(ang * 2 + t));
                g.fill(sx, sy, sx + 1, sy + 1, a(argb((int) (60 + 190 * k), 0xFFFFFF), alpha));
            }
        }
        icon(g, LOGO, cx - 24, cy - 26, 48, 0xFFFFFFFF, alpha);
        String name = "WinVisuals";
        text(g, name, x + (w - font.width(name)) / 2, y + h - 22, a(TEXT, alpha), 1f, true);
        String ver = "v" + modVersion();
        text(g, ver, x + (w - font.width(ver)) / 2, y + h - 11, a(TEXT_DIM, alpha), 1f, false);
    }

    // ---------------------------------------------------------------- drop-down list

    /** The open list of a choice row, drawn above everything else. */
    private final class Dropdown {
        static final int ITEM = 13;
        final Row owner;
        final int x, w;
        final String[] labels;
        final int selected;
        final IntConsumer pick;
        int y;
        int scroll;

        Dropdown(Row owner, int x, int y, int w, String[] labels, int selected, IntConsumer pick) {
            this.owner = owner;
            this.x = x;
            this.w = w;
            this.labels = labels;
            this.selected = selected;
            this.pick = pick;
            this.y = y;
            int visible = Math.min(labels.length, 7);
            int boxH = visible * ITEM + 4;
            if (y + boxH > py + PH - 4) this.y = Math.max(py + 2, y - boxH - 18);
            this.scroll = Math.max(0, Math.min(maxScroll(), selected * ITEM - ITEM * 2));
        }

        int visible() {
            return Math.min(labels.length, 7);
        }

        int boxH() {
            return visible() * ITEM + 4;
        }

        int maxScroll() {
            return Math.max(0, labels.length * ITEM - visible() * ITEM);
        }

        boolean contains(double mx, double my) {
            return inside(mx, my, x, y, w, boxH());
        }

        int indexAt(double mx, double my) {
            if (!contains(mx, my)) return -1;
            int i = (int) ((my - (y + 2) + scroll) / ITEM);
            return i >= 0 && i < labels.length ? i : -1;
        }

        void render(GuiGraphics g, double mx, double my, float alpha) {
            glass(g, x, y, w, boxH(), 6, 0xF2090A10, 0xCCFFFFFF, alpha);
            g.enableScissor(x + 1, y + 2, x + w - 1, y + boxH() - 2);
            int hover = indexAt(mx, my);
            for (int i = 0; i < labels.length; i++) {
                int iy = y + 2 + i * ITEM - scroll;
                if (iy + ITEM < y || iy > y + boxH()) continue;
                boolean sel = i == selected;
                if (i == hover || sel) panel(g, FILL, x + 2, iy, w - 4 - (maxScroll() > 0 ? 3 : 0), ITEM - 1, 5, a(sel ? 0x55FFFFFF : 0x30FFFFFF, alpha));
                String label = labels[i];
                float ls = Math.min(1f, (w - 16f) / Math.max(1, font.width(label)));
                text(g, label, x + 7, iy + (ITEM - (int) (8 * ls)) / 2 - 1, a(sel ? TEXT : 0xFFC8C8D0, alpha), ls, false);
            }
            g.disableScissor();
            if (maxScroll() > 0) {
                int bar = Math.max(8, boxH() * visible() * ITEM / (labels.length * ITEM));
                int by = y + 2 + (boxH() - 4 - bar) * scroll / maxScroll();
                g.fill(x + w - 4, by, x + w - 2, by + bar, a(0xAAFFFFFF, alpha));
            }
        }
    }

    private void openDropdown(Row owner, int x, int y, int w, String[] labels, int selected, IntConsumer pick) {
        if (dropdown != null && dropdown.owner == owner) {
            dropdown = null;
            return;
        }
        dropdown = new Dropdown(owner, x, y + 16, Math.max(w, 96), labels, selected, pick);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        if (closing) return true;
        double mx = toX(event.x());
        double my = toY(event.y());

        if (dropdown != null && !collapsed) {
            if (dropdown.contains(mx, my)) {
                dropPress = true;
                dropMoved = false;
                dropPressY = my;
                dropPressScroll = dropdown.scroll;
            } else {
                dropdown = null;
            }
            return true;
        }

        int cx = closeX();
        int by = py + 8;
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
            if (inside(mx, my, px + 11, navY(i), SW - 14, NAV_H)) {
                selectCategory(i);
                return true;
            }
        }
        if (view == View.TAB) {
            String[] names = CONTENTS[category];
            int[] lay = tabLayout();
            for (int i = 0; i < names.length; i++) {
                if (inside(mx, my, lay[i * 2], tabsY(), lay[i * 2 + 1], TAB_H)) {
                    selectSection(names[i]);
                    return true;
                }
            }
        }

        int bx = mainX();
        int bw = mainW();
        int rw = Math.min(160, bw / 2 - 4);
        if (inside(mx, my, bx, buttonsY(), rw, 20)) {
            resetAll();
            return true;
        }
        if (inside(mx, my, bx + bw - 100, buttonsY(), 100, 20)) {
            cfg.save();
            flashUntil = System.currentTimeMillis() + 350;
            onClose();
            return true;
        }

        if (inside(mx, my, contentX() - 2, rowsTop(), contentW() + 10, listBottom() - rowsTop())) {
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
        if (dropPress && dropdown != null) {
            double moved = my - dropPressY;
            if (Math.abs(moved) > DRAG_SLOP) dropMoved = true;
            if (dropMoved) dropdown.scroll = Math.max(0, Math.min(dropdown.maxScroll(), dropPressScroll - (int) Math.round(moved)));
            return true;
        }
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
        double mx = toX(event.x());
        double my = toY(event.y());
        if (dropPress) {
            dropPress = false;
            if (!dropMoved && dropdown != null) {
                int i = dropdown.indexAt(mx, my);
                if (i >= 0) {
                    IntConsumer pick = dropdown.pick;
                    dropdown = null;
                    pick.accept(i);
                }
            }
            return true;
        }
        if (active != null) {
            active = null;
            cfg.save();
            return true;
        }
        if (pressed) {
            pressed = false;
            // A tap: the press never turned into a drag, so it is a click on the row.
            if (!scrolling && pressedRow != null && rows.contains(pressedRow)) {
                if (pressX < contentX() + 22 && pressedRow.favoritable()) toggleFavorite(pressedRow.id);
                else if (pressedRow.click(contentX(), pressedY, contentW(), pressX, pressY)) cfg.save();
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double mx = toX(mouseX), my = toY(mouseY);
        if (dropdown != null && dropdown.contains(mx, my)) {
            dropdown.scroll = Math.max(0, Math.min(dropdown.maxScroll(), dropdown.scroll - (int) Math.round(scrollY * 13)));
            return true;
        }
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
        if (dropdown != null && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            dropdown = null;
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
        tabChangedAt = System.currentTimeMillis();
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
    /** Opens the menu on the given tab (for example "waypoints"). */
    public WinVisualsScreen openTab(String tab) {
        for (int c = 0; c < CONTENTS.length; c++) {
            for (String name : CONTENTS[c]) {
                if (name.equals(tab)) {
                    category = c;
                    openSection[c] = tab;
                    for (int i = 0; i < navAnim.length; i++) navAnim[i] = i == c ? 1f : 0f;
                    buildTab();
                    return this;
                }
            }
        }
        return this;
    }

    public void refresh() {
        buildTab();
    }

    @Override
    public void tick() {
        super.tick();
        if (closing && System.currentTimeMillis() - closeAt >= 150) {
            closing = false;
            super.onClose();
        }
    }

    /** Fades the window out and then closes it (at once when the animations are off). */
    @Override
    public void onClose() {
        cfg.save();
        if (closing) return;
        if (!cfg.uiAnimations || minecraft == null || minecraft.screen != this) {
            super.onClose();
            return;
        }
        closing = true;
        closeAt = System.currentTimeMillis();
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
        flashUntil = System.currentTimeMillis() + 350;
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

    /** Shows the category of a section with that section's tab open (used by the in-CI game test). */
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
        tabDir = index >= category ? 1 : -1;
        category = index;
        scroll = 0;
        pressed = false;
        tabChangedAt = System.currentTimeMillis();
        buildTab();
    }

    /** Opens a tab of the shown section. */
    private void selectSection(String name) {
        if (name.equals(openSection[category])) return;
        String[] names = CONTENTS[category];
        tabDir = java.util.Arrays.asList(names).indexOf(name) >= java.util.Arrays.asList(names).indexOf(openSection[category]) ? 1 : -1;
        openSection[category] = name;
        scroll = 0;
        pressed = false;
        tabChangedAt = System.currentTimeMillis();
        buildTab();
    }

    /** The tab shown in the current section. */
    public String openedSection() {
        return openSection[category];
    }

    /** Window position of the centre of the n-th tab of the shown section, in GUI units (used by the in-CI game test). */
    public double[] tabCentre(int n) {
        int[] lay = tabLayout();
        if (n < 0 || n * 2 + 1 >= lay.length) return new double[] {0, 0};
        double x = lay[n * 2] + lay[n * 2 + 1] / 2.0, cy = tabsY() + TAB_H / 2.0;
        return new double[] {(x - width / 2.0) * scale + width / 2.0, (cy - height / 2.0) * scale + height / 2.0};
    }

    /** Window position of the n-th sky card, in GUI units (used by the in-CI game test). */
    public double[] skyCardCentre(int n) {
        int cw = (contentW() - 3 * 4) / SKY_COLS;
        double x = contentX() + (n % SKY_COLS) * (cw + 4) + cw / 2.0;
        double y = rowsTop() - scroll + 2 + (n / SKY_COLS) * (SKY_CARD_H + 4) + SKY_CARD_H / 2.0;
        return new double[] {(x - width / 2.0) * scale + width / 2.0, (y - height / 2.0) * scale + height / 2.0};
    }

    private void buildTab() {
        rows.clear();
        active = null;
        dropdown = null;
        dropPress = false;
        if (view == View.TAB) {
            building = openSection[category];
            addRows(building);
        } else {
            List<Row> found = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            String q = query.trim().toLowerCase(Locale.ROOT);
            for (String name : SECTIONS) {
                rows.clear();
                addRows(name);
                for (Row r : rows) {
                    if (!r.favoritable()) continue;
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
                rows.add(skyGrid());
                rows.add(toggle("aurora", "aurora", () -> cfg.auroraSky, v -> cfg.auroraSky = v));
                rows.add(slider("sun", "intensity", 0.1f, 2f, 0.05f, () -> cfg.skyIntensity, v -> cfg.skyIntensity = v, Fmt.PERCENT));
                rows.add(toggle("star", "stars", () -> cfg.skyStars, v -> cfg.skyStars = v));
                rows.add(toggle("spiral", "nebula", () -> cfg.skyNebula, v -> cfg.skyNebula = v));
                rows.add(toggle("cloud", "fog", () -> cfg.skyFog, v -> cfg.skyFog = v));
            }
            case "visuals" -> {
                rows.add(toggle("sun", "nightvision", () -> cfg.nightVision, v -> cfg.nightVision = v));
                rows.add(toggle("expand", "freelook", () -> cfg.freeLook, v -> cfg.freeLook = v));
                rows.add(choice("expand", "freelookmode", VisualsConfig.FreeLookMode.values(), () -> cfg.freeLookMode, v -> cfg.freeLookMode = v, "freelookmode"));
                rows.add(toggle("users", "freelookthird", () -> cfg.freeLookThird, v -> cfg.freeLookThird = v));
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
                rows.add(toggle("users", "nametags", () -> cfg.nametagHealth, v -> cfg.nametagHealth = v));
                rows.add(toggle("grid", "modulelist", () -> cfg.moduleList, v -> cfg.moduleList = v));
                rows.add(toggle("sparkle", "notify", () -> cfg.notifications, v -> cfg.notifications = v));
                rows.add(toggle("monitor", "infobottom", () -> cfg.infoBottom, v -> cfg.infoBottom = v));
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
            case "quick" -> {
                for (ru.winlaunch.visuals.QuickCommands.Entry e : ru.winlaunch.visuals.QuickCommands.ENTRIES) {
                    rows.add(action(e.icon(), "qc_" + e.id(), t("do.run"), () -> ru.winlaunch.visuals.QuickCommands.run(e)));
                }
            }
            case "waypoints" -> {
                rows.add(action("pin", "wplist", t("do.open"), () -> client().setScreen(new WaypointScreen())));
                rows.add(toggle("pin", "wpshow", () -> cfg.waypoints, v -> cfg.waypoints = v));
                rows.add(toggle("users", "wpdistance", () -> cfg.wpDistance, v -> cfg.wpDistance = v));
                rows.add(toggle("bolt", "wpbeam", () -> cfg.wpBeam, v -> cfg.wpBeam = v));
                rows.add(toggle("monitor", "wpshot", () -> cfg.wpScreenshot, v -> cfg.wpScreenshot = v));
                rows.add(slider("expand", "wpsize", 0.6f, 2f, 0.1f, () -> cfg.wpSize, v -> cfg.wpSize = v, Fmt.TIMES));
                rows.add(slider("arrow_up", "wpmaxdist", 0, 5000, 100, () -> (float) cfg.wpMaxDist, v -> cfg.wpMaxDist = Math.round(v), Fmt.INT));
            }
            case "stretch" -> {
                rows.add(choice("expand", "stretchratio", VisualsConfig.Stretch.values(), () -> cfg.stretch, v -> cfg.stretch = v, "stretch"));
                rows.add(toggle("burst", "motionblur", () -> cfg.motionBlur, v -> cfg.motionBlur = v));
                if (cfg.motionBlur) {
                    rows.add(slider("expand", "blurstrength", 0.4f, 2f, 0.1f, () -> cfg.motionBlurStrength, v -> cfg.motionBlurStrength = v, Fmt.TIMES));
                }
            }
            case "resources" -> {
                rows.add(action("cube", "focuspack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.PLAYER_FOCUS)));
                rows.add(action("sparkle", "beautypack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.PLAYER_BEAUTY)));
                rows.add(action("minus", "clearpack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.OFF)));
                rows.add(info("check", "activepack", t("pack." + low(cfg.renderPack))));
            }
            case "color" -> {
                rows.add(action("palette", "colortemp", t("temperature." + low(cfg.colorTemperature)), () -> {
                    VisualsConfig.ColorTemperature[] modes = VisualsConfig.ColorTemperature.values();
                    cfg.colorTemperature = modes[(cfg.colorTemperature.ordinal() + 1) % modes.length];
                    cfg.save();
                    buildTab();
                }));
                rows.add(slider("sparkle", "saturation", 0.5f, 1f, 0.05f, () -> cfg.colorSaturation, v -> cfg.colorSaturation = v, Fmt.PERCENT));
            }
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
                rows.add(info("monitor", "cpuramstats", cpuRamStats()));
                rows.add(info("cube", "gpufpsstats", gpuFpsStats()));
            }
            case "settings" -> {
                rows.add(toggle("gear", "enabled", () -> cfg.enabled, v -> cfg.enabled = v));
                rows.add(toggle("sparkle", "animations", () -> cfg.uiAnimations, v -> cfg.uiAnimations = v));
                rows.add(toggle("bolt", "reduced", () -> cfg.reducedParticles, v -> cfg.reducedParticles = v));
                rows.add(choice("palette", "theme", VisualsConfig.Theme.values(), () -> cfg.theme, v -> cfg.theme = v, "theme"));
                rows.add(slider("moon", "menuopacity", 0.4f, 1f, 0.05f, () -> cfg.menuOpacity, v -> cfg.menuOpacity = v, Fmt.PERCENT));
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

    private void selectRenderPack(VisualsConfig.RenderPack pack) {
        if (RenderResources.apply(pack)) {
            cfg.renderPack = pack;
            cfg.save();
            flash();
        } else {
            WinVisuals.LOGGER.warn("Could not activate WinVisuals resource pack: {}", pack);
        }
        buildTab();
    }

    private String cpuRamStats() {
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        long max = runtime.maxMemory() / (1024L * 1024L);
        return "CPU " + systemCpuPercent() + " · RAM " + used + "/" + max + " MB";
    }

    private String gpuFpsStats() {
        double gpu = client().getGpuUtilization();
        String gpuText = Double.isFinite(gpu) && gpu >= 0d ? Math.round(gpu) + "%" : "—";
        return "GPU " + gpuText + " · FPS " + client().getFps();
    }

    private static String systemCpuPercent() {
        try {
            Class<?> factory = Class.forName("java.lang.management.ManagementFactory");
            Object bean = factory.getMethod("getOperatingSystemMXBean").invoke(null);
            Class<?> extended = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (extended.isInstance(bean)) {
                Object value = extended.getMethod("getCpuLoad").invoke(bean);
                if (value instanceof Number n && n.doubleValue() >= 0d && Double.isFinite(n.doubleValue())) {
                    double load = n.doubleValue();
                    return Math.round(load <= 1d ? load * 100d : load) + "%";
                }
            }
        } catch (Throwable ignored) {
            // Android Java runtimes may not expose the extended operating-system bean.
        }
        return "—";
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
        float hoverAnim;

        Row(String icon, String key) {
            this.id = building + ":" + key;
            this.icon = icon;
            this.key = key;
        }

        int h() {
            return cfg.compactUi ? 17 : 24;
        }

        /** Space taken by the control on the right of the row. */
        int controlW(int w) {
            return 40;
        }

        boolean favoritable() {
            return true;
        }

        abstract void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha);

        abstract boolean click(int x, int y, int w, double mx, double my);

        void drag(int x, int w, double mx) { }

        /** True when a horizontal drag starting at {@code mx} moves a control in this row. */
        boolean draggable(int x, int w, double mx) {
            return false;
        }

        /** Glass background, icon and the two text lines. */
        void base(GuiGraphics g, int x, int y, int w, boolean hov, float alpha) {
            hoverAnim += ((hov ? 1f : 0f) - hoverAnim) * 0.25f;
            int fill = ((int) (0x96 + 0x34 * hoverAnim) << 24) | 0x12131A;
            panel(g, FILL, x, y, w, h(), 7, a(themed(fill, 0.12f, 1f), alpha));
            panel(g, FILL, x + 1, y + 1, w - 2, Math.max(2, h() / 2 - 1), 6, a(0x0BFFFFFF, alpha));
            int stroke = ((int) (0x40 + 0x6A * hoverAnim) << 24) | 0xFFFFFF;
            panel(g, STROKE, x, y, w, h(), 7, a(hoverAnim > 0.02f ? themed(stroke, accentMix(), 1f) : stroke, alpha));
            if (icon != null) {
                icon(g, tex("icon_" + icon), x + 7, y + (h() - 12) / 2, 12, blend(0xFFC8C8D0, 0xFFFFFFFF, hoverAnim), alpha);
            }
            if (cfg.favorites.contains(id)) {
                icon(g, tex("icon_star"), x + 2, y + 2, 7, 0xFFFFD54A, alpha);
            }
            int avail = w - 25 - controlW(w) - 6;
            String label = t("opt." + key);
            float ls = Math.min(1f, avail / (float) Math.max(1, font.width(label)));
            if (cfg.compactUi) {
                text(g, label, x + 25, y + (h() - (int) (8 * ls)) / 2, a(TEXT, alpha), ls, false);
            } else {
                text(g, label, x + 25, y + 4, a(TEXT, alpha), ls, false);
                String desc = t("desc." + key);
                float ds = Math.min(0.72f, avail / (float) Math.max(1, font.width(desc)));
                text(g, desc, x + 25, y + 14, a(TEXT_DIM, alpha), ds, false);
            }
        }
    }

    /** The sky presets as a grid of cards with a preview picture each. */
    private Row skyGrid() {
        return new Row("moon", "skygrid") {
            @Override
            int h() {
                return 3 * SKY_CARD_H + 2 * 4 + 4;
            }

            @Override
            boolean favoritable() {
                return false;
            }

            private int cardW(int w) {
                return (w - (SKY_COLS - 1) * 4) / SKY_COLS;
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                int cw = cardW(w);
                for (int i = 0; i < SKIES.length; i++) {
                    int cx = x + (i % SKY_COLS) * (cw + 4);
                    int cy = y + 2 + (i / SKY_COLS) * (SKY_CARD_H + 4);
                    boolean sel = cfg.skyPreset == SKIES[i];
                    boolean hov = inside(mx, my, cx, cy, cw, SKY_CARD_H);
                    skyAnim[i] += ((sel ? 1f : 0f) - skyAnim[i]) * 0.22f;
                    skyHover[i] += ((hov ? 1f : 0f) - skyHover[i]) * 0.25f;
                    float s = skyAnim[i], hv = skyHover[i];
                    if (s > 0.03f) blit(g, GLOW, cx - 5, cy - 5, cw + 10, SKY_CARD_H + 10, a(themed(0x66FFFFFF, accentMix(), 1f), alpha * s));
                    panel(g, FILL, cx, cy, cw, SKY_CARD_H, 6, a(0xB0090A10, alpha));
                    int inset = s > 0.5f ? 1 : 2;
                    cover(g, skyTex(SKIES[i]), 192, 108, cx + inset + 1, cy + inset + 1, cw - 2 * inset - 2, SKY_CARD_H - 13 - inset, a(0xFFFFFFFF, alpha * (0.78f + 0.22f * Math.max(s, hv))));
                    int stroke = ((int) (0x48 + 0xB6 * Math.max(s, hv * 0.7f)) << 24) | 0xFFFFFF;
                    panel(g, STROKE, cx, cy, cw, SKY_CARD_H, 6, a(s > 0.03f ? themed(stroke, accentMix(), 1f) : stroke, alpha));
                    String name = t("sky." + low(SKIES[i]));
                    float ls = Math.min(0.72f, (cw - 6f) / Math.max(1, font.width(name)));
                    text(g, name, cx + (cw - (int) (font.width(name) * ls)) / 2, cy + SKY_CARD_H - 9, a(blend(0xFFB0B0BA, TEXT, Math.max(s, hv)), alpha), ls, false);
                    if (s > 0.3f) {
                        int dx = cx + cw - 11, dy = cy + 4;
                        panel(g, FILL, dx, dy, 8, 8, 4, a(0xFFF4F4F7, alpha * s));
                        icon(g, tex("icon_check"), dx + 1, dy + 1, 6, 0xFF101014, alpha * s);
                    }
                }
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                int cw = cardW(w);
                for (int i = 0; i < SKIES.length; i++) {
                    int cx = x + (i % SKY_COLS) * (cw + 4);
                    int cy = y + 2 + (i / SKY_COLS) * (SKY_CARD_H + 4);
                    if (inside(mx, my, cx, cy, cw, SKY_CARD_H)) {
                        cfg.skyPreset = SKIES[i];
                        if (SKIES[i] == VisualsConfig.SkyPreset.AURORA) cfg.auroraSky = true;
                        if (SKIES[i] == VisualsConfig.SkyPreset.GALAXY || SKIES[i] == VisualsConfig.SkyPreset.METEOR) cfg.skyStars = true;
                        return true;
                    }
                }
                return false;
            }
        };
    }

    private Row toggle(String icon, String key, BooleanSupplier get, Consumer<Boolean> set) {
        return new Row(icon, key) {
            float anim = get.getAsBoolean() ? 1f : 0f;

            @Override
            int controlW(int w) {
                return 36;
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                anim += ((get.getAsBoolean() ? 1f : 0f) - anim) * 0.3f;
                int sw = 28, sh = 13;
                int sx = x + w - sw - 8, sy = y + (h() - sh) / 2;
                if (anim > 0.05f) blit(g, GLOW, sx - 5, sy - 5, sw + 10, sh + 10, a(0x30FFFFFF, alpha * anim));
                panel(g, FILL, sx, sy, sw, sh, 6, a(blend(0xFF23232A, 0xFF000000 | themeColor(0xD6D9E4), anim), alpha));
                panel(g, STROKE, sx, sy, sw, sh, 6, a(0x66FFFFFF, alpha));
                int kx = sx + 1 + (int) ((sw - sh) * anim);
                panel(g, FILL, kx, sy + 1, sh - 2, sh - 2, 5, a(blend(0xFFB9BAC4, 0xFFFFFFFF, anim), alpha));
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
            @Override
            int controlW(int w) {
                return (int) (w * 0.5f);
            }

            int trackX(int x, int w) {
                return x + (int) (w * 0.5f);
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
                panel(g, FILL, tx, ty, tw, 4, 2, a(0xFF26262D, alpha));
                float p = Math.max(0f, Math.min(1f, (v - min) / (max - min)));
                int fw = Math.max(4, (int) (tw * p));
                for (int i = 0; i < fw; i++) {
                    float k = (float) i / Math.max(1, tw);
                    int c = blend(0xFFEDEDF2, gradient(k), 0.30f);
                    g.fill(tx + i, ty + 1, tx + i + 1, ty + 3, a(c, alpha));
                }
                blit(g, GLOW, tx + fw - 8, ty - 6, 16, 16, a(0x40FFFFFF, alpha * (0.5f + 0.5f * hoverAnim)));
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
            int controlW(int w) {
                return font.width(label) + 22;
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                int bw = font.width(label) + 16;
                int bx = x + w - bw - 6;
                int by = y + (h() - 14) / 2;
                boolean hovB = inside(mx, my, bx, by, bw, 14);
                panel(g, FILL, bx, by, bw, 14, 7, a(hovB ? 0x50FFFFFF : 0x88000000, alpha));
                panel(g, STROKE, bx, by, bw, 14, 7, a(hovB ? 0xEEFFFFFF : 0x77FFFFFF, alpha));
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
            int controlW(int w) {
                return (int) (font.width(value) * 0.75f) + 10;
            }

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

    /** A value picked from a drop-down list. */
    private <E extends Enum<E>> Row choice(String icon, String key, E[] all, Supplier<E> get, Consumer<E> set, String prefix) {
        return new Row(icon, key) {
            @Override
            int controlW(int w) {
                return boxW(w) + 6;
            }

            private int boxW(int w) {
                return Math.max(74, Math.min(108, w * 42 / 100));
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                boolean hov = inside(mx, my, x, y, w, h());
                base(g, x, y, w, hov, alpha);
                int cw = boxW(w);
                int bx = x + w - cw - 6;
                int by = y + (h() - 14) / 2;
                boolean open = dropdown != null && dropdown.owner == this;
                boolean hovB = inside(mx, my, bx, by, cw, 14);
                panel(g, FILL, bx, by, cw, 14, 7, a(open || hovB ? 0x50FFFFFF : 0x99000000, alpha));
                panel(g, STROKE, bx, by, cw, 14, 7, a(open || hovB ? 0xEEFFFFFF : 0x77FFFFFF, alpha));
                String label = t(prefix + "." + low(get.get()));
                float ls = Math.min(1f, (cw - 22f) / Math.max(1, font.width(label)));
                text(g, label, bx + 7, by + 7 - (int) (4 * ls), a(TEXT, alpha), ls, false);
                int ax = bx + cw - 12, ay = by + 5;
                int tc = a(TEXT, alpha);
                g.fill(ax, ay, ax + 7, ay + 1, tc);
                g.fill(ax + 1, ay + 1, ax + 6, ay + 2, tc);
                g.fill(ax + 2, ay + 2, ax + 5, ay + 3, tc);
                g.fill(ax + 3, ay + 3, ax + 4, ay + 4, tc);
            }

            @Override
            boolean click(int x, int y, int w, double mx, double my) {
                int cw = boxW(w);
                int bx = x + w - cw - 6;
                if (!inside(mx, my, bx - 2, y, cw + 4, h())) return false;
                String[] labels = new String[all.length];
                for (int i = 0; i < all.length; i++) labels[i] = t(prefix + "." + low(all[i]));
                openDropdown(this, bx, y + (h() - 14) / 2, cw, labels, get.get().ordinal(), i -> {
                    set.accept(all[i]);
                    cfg.save();
                    buildTab();
                });
                return true;
            }
        };
    }

    private Row swatches(String key, Supplier<String> get, Consumer<String> set) {
        return new Row("palette", key) {
            private static final int SIZE = 11;

            private int startX(int x) {
                return x + 76;
            }

            private int gap(int w) {
                return Math.max(1, (w - 76 - 8 - 36 - PRESETS.length * SIZE) / (PRESETS.length - 1));
            }

            @Override
            void render(GuiGraphics g, int x, int y, int w, double mx, double my, float alpha) {
                hoverAnim += ((inside(mx, my, x, y, w, h()) ? 1f : 0f) - hoverAnim) * 0.25f;
                panel(g, FILL, x, y, w, h(), 7, a(themed(((int) (0x96 + 0x34 * hoverAnim) << 24) | 0x12131A, 0.12f, 1f), alpha));
                panel(g, STROKE, x, y, w, h(), 7, a(((int) (0x40 + 0x6A * hoverAnim) << 24) | 0xFFFFFF, alpha));
                icon(g, tex("icon_palette"), x + 7, y + (h() - 12) / 2, 12, 0xFFE6E6EA, alpha);
                if (cfg.favorites.contains(id)) icon(g, tex("icon_star"), x + 2, y + 2, 7, 0xFFFFD54A, alpha);
                String label = t("opt." + key);
                float ls = Math.min(1f, 46f / Math.max(1, font.width(label)));
                text(g, label, x + 25, y + (h() - (int) (8 * ls)) / 2, a(TEXT, alpha), ls, false);
                int current = VisualsConfig.hex(get.get(), -1);
                for (int i = 0; i < PRESETS.length; i++) {
                    int sx = startX(x) + i * (SIZE + gap(w)), sy = y + (h() - SIZE) / 2;
                    if (current == PRESETS[i]) panel(g, STROKE, sx - 2, sy - 2, SIZE + 4, SIZE + 4, 7, a(0xFFFFFFFF, alpha));
                    panel(g, FILL, sx, sy, SIZE, SIZE, 5, a(0xFF000000 | PRESETS[i], alpha));
                }
                int bx = x + w - 36, by = y + (h() - 14) / 2;
                panel(g, FILL, bx, by, 30, 14, 7, a(0xFF000000 | Math.max(0, current), alpha));
                panel(g, STROKE, bx, by, 30, 14, 7, a(0xFFFFFFFF, alpha));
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

    private static final int SKY_CARD_H = 44;

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer("winvisuals")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("1.0");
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
