package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.VisualsConfig;

import java.util.HashMap;
import java.util.Map;

/** Drawing helpers and animation state of the menu: rounded glass shapes, text, switches and colours. */
final class Kit {
    final Identifier fill = Ui.FILL, stroke = Ui.STROKE, glowTex = Ui.GLOW;

    // Colours of this frame (ARGB), read from the settings by refresh().
    int main, accent, toggle, select, text, sub, glow;
    boolean glowOn = true;
    /** Colours that a Christmas theme sets for buttons, headings, outlines and icons (0 / defaults without a theme). */
    int btnFill = 0xFF16161C, btnHot = 0xFF3A3A48, title, border, iconTint;
    /** The Christmas theme drawn this frame, or null for the standard look. */
    XmasThemes.Pal xmas;
    boolean xmasDecor;
    float panelAlpha = 0.9f;
    boolean animate = true;
    VisualsConfig.UiStyle style = VisualsConfig.UiStyle.CLASSIC;
    boolean parallax = true;
    float parStr = 0.7f;
    /** Smoothed parallax offset, -1..1 on each axis (set by the screen every frame). */
    float parX, parY;
    /** Cursor position in menu coordinates (for the light that follows it). */
    double lx = -9999, ly = -9999;
    float dt = 0.016f;
    long now;
    private long lastNanos;
    private final Map<String, Float> anims = new HashMap<>();

    Font font() {
        return Minecraft.getInstance().font;
    }

    /** Reads the colours and advances the animation clock; call once at the start of each frame. */
    void refresh() {
        VisualsConfig c = VisualsConfig.get();
        main = UiColors.argb(UiColors.Slot.MAIN);
        accent = UiColors.argb(UiColors.Slot.ACCENT);
        toggle = UiColors.argb(UiColors.Slot.TOGGLE);
        select = UiColors.argb(UiColors.Slot.SELECT);
        text = UiColors.argb(UiColors.Slot.TEXT);
        sub = UiColors.argb(UiColors.Slot.SUBTEXT);
        glow = UiColors.argb(UiColors.Slot.GLOW);
        glowOn = c.uiGlowOn;
        xmas = XmasThemes.active();
        xmasDecor = xmas != null && XmasSettings.get().decor;
        if (xmas != null) {
            main = xmas.main();
            accent = xmas.accent();
            toggle = xmas.toggle();
            select = xmas.select();
            text = xmas.text();
            sub = xmas.sub();
            glow = xmas.glow();
            glowOn = true;
            btnFill = xmas.btn();
            btnHot = xmas.btnHot();
            title = xmas.title();
            border = xmas.border();
            iconTint = xmas.icon();
        } else {
            btnFill = 0xFF16161C;
            btnHot = 0xFF3A3A48;
            title = text;
            border = 0;
            iconTint = 0;
        }
        panelAlpha = c.menuOpacity;
        animate = c.uiAnimations;
        style = c.uiStyle;
        parallax = c.uiParallax;
        parStr = c.uiParallaxStrength;
        long n = System.nanoTime();
        dt = lastNanos == 0 ? 0.016f : Math.max(0.001f, Math.min(0.05f, (n - lastNanos) / 1e9f));
        lastNanos = n;
        now = System.currentTimeMillis();
    }

    /** Smoothly moves a named value toward its target (instantly when animations are off). */
    float an(String key, float target, float speed) {
        if (!animate) {
            anims.put(key, target);
            return target;
        }
        float cur = anims.getOrDefault(key, target);
        cur += (target - cur) * Math.min(1f, dt * speed);
        if (Math.abs(target - cur) < 0.002f) cur = target;
        anims.put(key, cur);
        return cur;
    }

    /** The value an animation currently has (target when unknown). */
    float peek(String key, float def) {
        return anims.getOrDefault(key, def);
    }

    // ---------------------------------------------------------------- colours

    static int a(int argb, float k) {
        return UiColors.alpha(argb, k);
    }

    static int mix(int c1, int c2, float t) {
        return UiColors.mix(c1, c2, t);
    }

    /** Glass body colour: the main colour at the panel opacity, lifted a little toward white. */
    int body(float lift, float alpha) {
        int c = mix(main, 0xFFFFFFFF, lift);
        return a(c, panelAlpha * alpha * (main >>> 24) / 255f);
    }

    // ---------------------------------------------------------------- shapes

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void rr(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, fill, x, y, w, h, r, color);
    }

    void ro(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, stroke, x, y, w, h, r, color);
    }

    void circle(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        Ui.panel(g, fill, cx - r, cy - r, r * 2, r * 2, r, color);
    }

    void ring(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        Ui.panel(g, stroke, cx - r, cy - r, r * 2, r * 2, r, color);
    }

    void halo(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (!glowOn) return;
        Ui.glow(g, x, y, w, h, color);
    }

    /** A frosted glass panel: soft outer ring, body, a lighter sheen on top and a fine outline. */
    void scissor(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.enableScissor(x, y, x + Math.max(1, w), y + Math.max(1, h));
    }

    void unscissor(GuiGraphicsExtractor g) {
        g.disableScissor();
    }

    void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float lift, float alpha, boolean outer) {
        glassBase(g, x, y, w, h, r, lift, alpha, outer);
        if (border != 0) {
            // Christmas theme: a frosty outline in the colour of the theme, brighter on the big panels
            ro(g, x, y, w, h, r, a(border, alpha * (outer ? 0.75f : 0.5f)));
            if (outer) ro(g, x - 1, y - 1, w + 2, h + 2, r + 1, a(border, alpha * 0.18f));
        }
    }

    private void glassBase(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float lift, float alpha, boolean outer) {
        if (style != VisualsConfig.UiStyle.CLASSIC) {
            GlassFx.panel(this, g, x, y, w, h, r, lift, alpha, outer);
            return;
        }
        if (outer) ro(g, x - 2, y - 2, w + 4, h + 4, r + 2, a(0x18FFFFFF, alpha));
        rr(g, x, y, w, h, r, body(lift, alpha));
        if (h > 20) rr(g, x + 1, y + 1, w - 2, Math.min(h - 2, Math.max(r * 2, h / 5)), r, a(0x0DFFFFFF, alpha));
        ro(g, x, y, w, h, r, a(mix(0x40FFFFFF, accent, 0.25f), alpha));
        if (h > 14 && w > 4 * r + 8) {
            // liquid glass: a bright specular line along the top that fades toward the right, and a dim lower lip
            int len = w - 2 * r - 2, steps = 10;
            for (int i = 0; i < steps; i++) {
                int sx = x + r + 1 + len * i / steps, ex = x + r + 1 + len * (i + 1) / steps;
                float f = 1f - i / (float) steps;
                g.fill(sx, y + 1, ex, y + 2, a(0xFFFFFFFF, alpha * (0.07f + 0.30f * f * f)));
            }
            g.fill(x + r + 4, y + h - 2, x + w - r - 4, y + h - 1, a(0xFFFFFFFF, alpha * 0.07f));
        }
    }

    void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        if (xmasDecor) name = XmasThemes.iconFor(name);
        if (iconTint != 0) color = mix(color, (color & 0xFF000000) | (iconTint & 0xFFFFFF), 0.55f);
        Ui.icon(g, name, x, y, size, color);
    }

    /** A small downward or upward chevron built from pixels. */
    void chevron(GuiGraphicsExtractor g, int x, int y, int color, boolean down) {
        if ((color >>> 24) < 4) return;
        for (int i = 0; i < 3; i++) {
            int yy = down ? y + i : y + 2 - i;
            g.fill(x + i, yy, x + 6 - i, yy + 1, color);
        }
        g.fill(x + 2, down ? y + 3 : y - 1, x + 4, down ? y + 4 : y, color);
    }

    // ---------------------------------------------------------------- text

    /** The WinVisuals text font: Inter drawn from a bitmap atlas, so it looks the same on every device. */
    private static final net.minecraft.network.chat.Style INTER = net.minecraft.network.chat.Style.EMPTY.withFont(
        new net.minecraft.network.chat.FontDescription.Resource(net.minecraft.resources.Identifier.fromNamespaceAndPath("winvisuals", "inter")));

    private static net.minecraft.network.chat.Component inter(String s) {
        return net.minecraft.network.chat.Component.literal(s).setStyle(INTER);
    }

    /** The atlas is drawn at twice the size, so every text scale is halved. */
    private static final float FS = 0.5f;

    private float rw(String s) {
        return font().width(inter(s));
    }

    int tw(String s, float sc) {
        return (int) Math.ceil(rw(s) * sc * FS);
    }

    void text(GuiGraphicsExtractor g, String s, int x, int y, int color, float sc, boolean shadow) {
        if (s == null || s.isEmpty() || (color >>> 24) < 6) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc * FS, sc * FS);
        g.drawString(font(), inter(s), 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    void textC(GuiGraphicsExtractor g, String s, int cx, int y, int color, float sc, boolean shadow) {
        text(g, s, cx - tw(s, sc) / 2, y, color, sc, shadow);
    }

    /** Text shortened with ... so that it fits in maxPx at the given scale. */
    String fit(String s, int maxPx, float sc) {
        if (s == null) return "";
        if (tw(s, sc) <= maxPx) return s;
        String dots = "...";
        int dw = tw(dots, sc);
        int end = s.length();
        while (end > 0 && tw(s.substring(0, end), sc) + dw > maxPx) end--;
        return s.substring(0, Math.max(0, end)) + dots;
    }

    /** Vertical offset that centres text of the given scale in a box of height h. */
    /** Splits a name into at most two lines that fit {@code maxPx}; the second line is empty when one is enough. */
    String[] wrap2(String s, int maxPx, float sc) {
        if (tw(s, sc) <= maxPx) return new String[] {s, ""};
        String best1 = null, best2 = null;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 1; i < s.length() - 1; i++) {
            if (s.charAt(i) != ' ') continue;
            String a = s.substring(0, i), b = s.substring(i + 1);
            int score = Math.max(tw(a, sc), tw(b, sc));
            if (score < bestScore) {
                bestScore = score;
                best1 = a;
                best2 = b;
            }
        }
        if (best1 == null) return new String[] {fit(s, maxPx, sc), ""};
        return new String[] {fit(best1, maxPx, sc), fit(best2, maxPx, sc)};
    }

    int ty(int h, float sc) {
        return Math.round((h - 8 * sc) / 2f);
    }

    // ---------------------------------------------------------------- controls

    /** A pill switch; {@code on} is the animated position 0..1. */
    void switchPill(GuiGraphicsExtractor g, int x, int y, float on, float alpha, boolean hot) {
        int w = 20, h = 10;
        int off = a(0x66FFFFFF, alpha * 0.55f);
        int onC = a(toggle, alpha);
        rr(g, x, y, w, h, 5, mix(a(0x33000000, alpha), onC, on));
        ro(g, x, y, w, h, 5, a(mix(0x55FFFFFF, toggle, on), alpha * (hot ? 1f : 0.85f)));
        int kx = x + 2 + Math.round(on * (w - 8 - 4));
        int kc = mix(a(0xFFC8C8D0, alpha), a(0xFF101014, alpha), on);
        if (style == VisualsConfig.UiStyle.CLASSIC) {
            circle(g, kx + 3, y + h / 2, 3, kc);
        } else {
            // the knob stretches while it travels, like a drop of liquid
            int stretch = Math.round(3f * (float) Math.sin(Math.PI * on));
            int kw = 6 + stretch;
            int kl = on < 0.5f ? kx : kx - stretch;
            rr(g, kl, y + 2, kw, 6, 3, kc);
            rr(g, kl + 1, y + 2, Math.max(1, kw - 2), 2, 1, a(0x66FFFFFF, alpha * (1f - on * 0.6f)));
        }
        if (on > 0.3f) halo(g, x - 4, y - 4, w + 8, h + 8, a(glow, alpha * 0.14f * on));
        if (off == 0) return;
    }

    void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean hot, boolean enabled, float alpha) {
        float al = enabled ? alpha : alpha * 0.4f;
        rr(g, x, y, w, h, Math.min(7, h / 2), a(mix(btnFill, btnHot, hot && enabled ? 1f : 0f), al * 0.9f));
        ro(g, x, y, w, h, Math.min(7, h / 2), a(hot && enabled ? accent : (border != 0 ? border : 0x66FFFFFF), al));
        float sc = Math.min(0.9f, (w - 6f) / Math.max(1, rw(label) * FS));
        textC(g, label, x + w / 2, y + ty(h, sc), a(text, al), sc, false);
    }
}
