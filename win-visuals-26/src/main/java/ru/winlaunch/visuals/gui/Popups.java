package ru.winlaunch.visuals.gui;

import ru.winlaunch.visuals.Keys;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.VisualsConfig;

import java.awt.Color;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/** Small windows that open above the menu: a list, the colour palette, a text prompt and a confirmation. */
final class Popups {
    private Popups() {}

    static String t(String key) {
        return I18n.get("winvisuals.gui." + key);
    }

    /** Base of every popup. Coordinates are menu units (the same as the menu uses). */
    abstract static class Popup {
        final Kit kit;
        boolean closed;

        Popup(Kit kit) {
            this.kit = kit;
        }

        abstract void render(GuiGraphicsExtractor g, double mx, double my, float vis, int sw, int sh);

        /** Returns true when the click was used (every click is used: popups are modal). */
        abstract boolean click(double mx, double my);

        boolean drag(double mx, double my) {
            return false;
        }

        boolean release(double mx, double my) {
            return false;
        }

        boolean scroll(double mx, double my, double dy) {
            return false;
        }

        boolean key(KeyEvent e) {
            if (e.isEscape()) {
                closed = true;
                return true;
            }
            return false;
        }

        boolean typed(String s) {
            return false;
        }

        void scrim(GuiGraphicsExtractor g, float vis, int sw, int sh) {
            g.fill(-4000, -4000, 4000, 4000, Kit.a(0x99000000, vis));
        }
    }

    /** A line of text the player can edit. */
    static final class Field {
        final StringBuilder sb = new StringBuilder();
        final int max;
        final String allowed;

        Field(String init, int max, String allowed) {
            this.max = max;
            this.allowed = allowed;
            type(init == null ? "" : init);
        }

        void type(String s) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c < 32 || sb.length() >= max) continue;
                if (allowed != null && !String.valueOf(c).matches(allowed)) continue;
                sb.append(c);
            }
        }

        void back() {
            if (sb.length() > 0) sb.setLength(sb.length() - 1);
        }

        void set(String s) {
            sb.setLength(0);
            type(s);
        }

        String get() {
            return sb.toString();
        }

        void draw(Kit k, GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focus, String hint, float vis) {
            k.rr(g, x, y, w, h, 5, Kit.a(0xFF050508, vis * 0.9f));
            k.ro(g, x, y, w, h, 5, Kit.a(focus ? k.accent : 0x66FFFFFF, vis));
            float sc = 0.9f;
            String shown = sb.length() == 0 && !focus ? hint : sb.toString();
            int color = sb.length() == 0 ? Kit.a(k.sub, vis * 0.8f) : Kit.a(k.text, vis);
            String cut = shown;
            while (cut.length() > 1 && k.tw(cut, sc) > w - 10) cut = cut.substring(1);
            k.text(g, cut, x + 5, y + k.ty(h, sc), color, sc, false);
            if (focus && (k.now / 450) % 2 == 0) {
                int cx = x + 5 + k.tw(sb.length() == 0 ? "" : cut, sc);
                g.fill(cx, y + 3, cx + 1, y + h - 3, Kit.a(k.text, vis));
            }
        }
    }

    // ================================================================= dropdown

    static final class Dropdown extends Popup {
        private static final int ITEM = 14;
        private final int x, w;
        private int y;
        private final String[] labels;
        private final int selected;
        private final IntConsumer pick;
        private final int visible;
        private int scroll;
        private double pressY;
        private int pressScroll;
        private boolean pressed, moved;
        private final int height;

        Dropdown(Kit kit, int ax, int ay, int aw, int ah, String[] labels, int selected, int limitBottom, IntConsumer pick) {
            super(kit);
            this.labels = labels;
            this.selected = selected;
            this.pick = pick;
            this.x = ax;
            this.w = aw;
            this.visible = Math.min(7, labels.length);
            this.height = visible * ITEM + 4;
            int below = ay + ah + 2;
            this.y = below + height > limitBottom ? Math.max(4, ay - height - 2) : below;
            this.scroll = Math.max(0, Math.min(labels.length - visible, selected - visible / 2)) * ITEM;
        }

        private int maxScroll() {
            return Math.max(0, labels.length * ITEM - visible * ITEM);
        }

        @Override
        void render(GuiGraphicsExtractor g, double mx, double my, float vis, int sw, int sh) {
            Kit k = kit;
            k.halo(g, x - 8, y - 8, w + 16, height + 16, Kit.a(k.glow, vis * 0.12f));
            k.rr(g, x, y, w, height, 7, Kit.a(0xF2090A10, vis));
            k.ro(g, x, y, w, height, 7, Kit.a(k.accent, vis * 0.7f));
            g.enableScissor(x + 1, y + 2, x + w - 1, y + height - 2);
            for (int i = 0; i < labels.length; i++) {
                int iy = y + 2 + i * ITEM - scroll;
                if (iy + ITEM < y || iy > y + height) continue;
                boolean hov = Kit.inside(mx, my, x + 2, iy, w - 4, ITEM) && Kit.inside(mx, my, x, y, w, height);
                if (i == selected) k.rr(g, x + 3, iy, w - 6, ITEM - 1, 4, Kit.a(k.accent, vis * 0.22f));
                else if (hov) k.rr(g, x + 3, iy, w - 6, ITEM - 1, 4, Kit.a(0xFFFFFFFF, vis * 0.1f));
                float sc = 0.9f;
                k.text(g, k.fit(t(labels[i]), w - 16, sc), x + 8, iy + k.ty(ITEM - 1, sc), Kit.a(i == selected ? k.select : k.text, vis), sc, false);
            }
            g.disableScissor();
            if (maxScroll() > 0) {
                int th = Math.max(8, height * visible * ITEM / (labels.length * ITEM));
                int ty = y + 2 + (int) ((height - 4 - th) * (scroll / (float) maxScroll()));
                k.rr(g, x + w - 4, ty, 2, th, 1, Kit.a(0xFFFFFFFF, vis * 0.4f));
            }
        }

        @Override
        boolean click(double mx, double my) {
            if (!Kit.inside(mx, my, x, y, w, height)) {
                closed = true;
                return true;
            }
            pressed = true;
            moved = false;
            pressY = my;
            pressScroll = scroll;
            return true;
        }

        @Override
        boolean drag(double mx, double my) {
            if (!pressed) return false;
            if (Math.abs(my - pressY) > 3) moved = true;
            if (moved) scroll = Math.max(0, Math.min(maxScroll(), pressScroll - (int) (my - pressY)));
            return true;
        }

        @Override
        boolean release(double mx, double my) {
            if (!pressed) return false;
            pressed = false;
            if (moved) return true;
            int i = (int) ((my - y - 2 + scroll) / ITEM);
            if (i >= 0 && i < labels.length) {
                pick.accept(i);
                closed = true;
            }
            return true;
        }

        @Override
        boolean scroll(double mx, double my, double dy) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(dy * 13)));
            return true;
        }
    }

    // ================================================================= confirmation

    static final class Confirm extends Popup {
        private static final int W = 190, H = 70;
        private final String message;
        private final Runnable yes;

        Confirm(Kit kit, String message, Runnable yes) {
            super(kit);
            this.message = message;
            this.yes = yes;
        }

        private int x(int sw) {
            return (sw - W) / 2;
        }

        private int y(int sh) {
            return (sh - H) / 2;
        }

        private int sw = 480, sh = 270;

        @Override
        void render(GuiGraphicsExtractor g, double mx, double my, float vis, int sw, int sh) {
            this.sw = sw;
            this.sh = sh;
            scrim(g, vis, sw, sh);
            Kit k = kit;
            int x = x(sw), y = y(sh);
            k.glass(g, x, y, W, H, 10, 0.05f, vis, true);
            k.textC(g, k.fit(message, W - 20, 1f), x + W / 2, y + 14, Kit.a(k.text, vis), 1f, false);
            k.button(g, x + 14, y + H - 26, 76, 17, t("cfg.no"), Kit.inside(mx, my, x + 14, y + H - 26, 76, 17), true, vis);
            k.button(g, x + W - 90, y + H - 26, 76, 17, t("cfg.yes"), Kit.inside(mx, my, x + W - 90, y + H - 26, 76, 17), true, vis);
        }

        @Override
        boolean click(double mx, double my) {
            int x = x(sw), y = y(sh);
            if (Kit.inside(mx, my, x + W - 90, y + H - 26, 76, 17)) {
                closed = true;
                yes.run();
            } else if (Kit.inside(mx, my, x + 14, y + H - 26, 76, 17) || !Kit.inside(mx, my, x, y, W, H)) {
                closed = true;
            }
            return true;
        }

        @Override
        boolean key(KeyEvent e) {
            if (e.isConfirmation()) {
                closed = true;
                yes.run();
                return true;
            }
            return super.key(e);
        }
    }

    // ================================================================= text prompt

    static final class Prompt extends Popup {
        private static final int W = 230;
        private final String title;
        private final Field field;
        private final Function<String, String> ok;
        private final List<String> choices;
        private final boolean paste;
        private String error = "";
        private int sw = 480, sh = 270;
        private int listScroll;

        /**
         * @param ok     receives the text, returns an error key (shown to the player) or null to close
         * @param choices optional entries the player can tap to fill the field
         */
        Prompt(Kit kit, String title, String initial, int max, boolean paste, List<String> choices, Function<String, String> ok) {
            super(kit);
            this.title = title;
            this.field = new Field(initial, max, null);
            this.ok = ok;
            this.choices = choices;
            this.paste = paste;
        }

        private int h() {
            return 84 + (choices != null && !choices.isEmpty() ? 14 + Math.min(4, choices.size()) * 13 : 0);
        }

        private void submit() {
            String err = ok.apply(field.get());
            if (err == null) closed = true;
            else error = t("cfg.err." + err);
        }

        @Override
        void render(GuiGraphicsExtractor g, double mx, double my, float vis, int sw, int sh) {
            this.sw = sw;
            this.sh = sh;
            scrim(g, vis, sw, sh);
            Kit k = kit;
            int h = h();
            int x = (sw - W) / 2, y = (sh - h) / 2;
            k.glass(g, x, y, W, h, 10, 0.05f, vis, true);
            k.text(g, title, x + 12, y + 10, Kit.a(k.text, vis), 1f, true);
            int fw = W - 24 - (paste ? 54 : 0);
            field.draw(k, g, x + 12, y + 26, fw, 16, true, "", vis);
            if (paste) k.button(g, x + W - 12 - 50, y + 26, 50, 16, t("cfg.paste"), Kit.inside(mx, my, x + W - 62, y + 26, 50, 16), true, vis);
            int cy = y + 48;
            if (choices != null && !choices.isEmpty()) {
                k.text(g, t("cfg.files"), x + 12, cy, Kit.a(k.sub, vis), 0.75f, false);
                cy += 11;
                int shown = Math.min(4, choices.size());
                for (int i = 0; i < shown; i++) {
                    int idx = i + listScroll;
                    if (idx >= choices.size()) break;
                    int ry = cy + i * 13;
                    boolean hov = Kit.inside(mx, my, x + 12, ry, W - 24, 12);
                    k.rr(g, x + 12, ry, W - 24, 12, 4, Kit.a(0xFFFFFFFF, vis * (hov ? 0.14f : 0.06f)));
                    k.text(g, k.fit(choices.get(idx), W - 34, 0.85f), x + 17, ry + k.ty(12, 0.85f), Kit.a(k.text, vis), 0.85f, false);
                }
                cy += shown * 13 + 3;
            }
            if (!error.isEmpty()) k.text(g, k.fit(error, W - 24, 0.85f), x + 12, cy, Kit.a(0xFFFF6B6B, vis), 0.85f, false);
            k.button(g, x + 12, y + h - 24, 70, 16, t("cfg.cancel"), Kit.inside(mx, my, x + 12, y + h - 24, 70, 16), true, vis);
            k.button(g, x + W - 82, y + h - 24, 70, 16, t("cfg.ok"), Kit.inside(mx, my, x + W - 82, y + h - 24, 70, 16), true, vis);
        }

        @Override
        boolean click(double mx, double my) {
            int h = h();
            int x = (sw - W) / 2, y = (sh - h) / 2;
            if (!Kit.inside(mx, my, x, y, W, h)) {
                closed = true;
                return true;
            }
            if (Kit.inside(mx, my, x + W - 82, y + h - 24, 70, 16)) {
                submit();
            } else if (Kit.inside(mx, my, x + 12, y + h - 24, 70, 16)) {
                closed = true;
            } else if (paste && Kit.inside(mx, my, x + W - 62, y + 26, 50, 16)) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                field.set(clip == null ? "" : clip.trim());
                error = "";
            } else if (choices != null && !choices.isEmpty()) {
                int cy = y + 59;
                int shown = Math.min(4, choices.size());
                for (int i = 0; i < shown; i++) {
                    if (Kit.inside(mx, my, x + 12, cy + i * 13, W - 24, 12) && i + listScroll < choices.size()) {
                        field.set(choices.get(i + listScroll));
                        error = "";
                    }
                }
            }
            return true;
        }

        @Override
        boolean scroll(double mx, double my, double dy) {
            if (choices != null) listScroll = Math.max(0, Math.min(Math.max(0, choices.size() - 4), listScroll - (int) Math.signum(dy)));
            return true;
        }

        @Override
        boolean key(KeyEvent e) {
            if (e.isEscape()) {
                closed = true;
                return true;
            }
            if (e.isConfirmation()) {
                submit();
                return true;
            }
            if (e.key() == Keys.BACKSPACE) {
                field.back();
                error = "";
                return true;
            }
            if (e.key() == Keys.V && e.hasControlDown()) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) field.type(clip.trim());
                return true;
            }
            return true;
        }

        @Override
        boolean typed(String s) {
            field.type(s);
            error = "";
            return true;
        }
    }

    // ================================================================= colour palette

    static final class ColorPopup extends Popup {
        private static final int W = 252, H = 204;
        private static final int WHEEL = 88, BAR_W = 9;
        private static final Identifier WHEEL_ID = Identifier.fromNamespaceAndPath("winvisuals", "dynamic/color_wheel");
        private static boolean wheelReady;

        private final String title;
        private final boolean hasAlpha;
        private final Consumer<String> setter;
        private final String original;
        private float hue, sat, val;
        private int alpha = 255;
        private boolean changed;
        private int dragging; // 0 none, 1 wheel, 2 brightness, 3 alpha
        private final Field hexF, rF, gF, bF, aF;
        private Field focus;
        private int sw = 480, sh = 270;

        ColorPopup(Kit kit, String title, String current, boolean hasAlpha, Consumer<String> setter) {
            super(kit);
            this.title = title;
            this.hasAlpha = hasAlpha;
            this.setter = setter;
            this.original = current;
            int argb = VisualsConfig.argb(current, 0xFFFFFFFF);
            alpha = hasAlpha ? argb >>> 24 : 255;
            float[] hsv = Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, null);
            hue = hsv[0];
            sat = hsv[1];
            val = hsv[2];
            hexF = new Field("", 6, "[0-9A-Fa-f]");
            rF = new Field("", 3, "[0-9]");
            gF = new Field("", 3, "[0-9]");
            bF = new Field("", 3, "[0-9]");
            aF = new Field("", 3, "[0-9]");
            syncFields(null);
            ensureWheel();
        }

        private static void ensureWheel() {
            if (wheelReady) return;
            try {
                final int n = 192;
                DynamicTexture tex = new DynamicTexture(() -> "winvisuals_color_wheel", n, n, false);
                NativeImage img = tex.getPixels();
                float c = (n - 1) / 2f;
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        float dx = x - c, dy = y - c;
                        float d = (float) Math.sqrt(dx * dx + dy * dy) / c;
                        if (d > 1f) {
                            img.setPixel(x, y, 0);
                            continue;
                        }
                        float h = (float) (Math.atan2(dy, dx) / (Math.PI * 2));
                        if (h < 0) h += 1f;
                        int rgb = Color.HSBtoRGB(h, Math.min(1f, d), 1f) & 0xFFFFFF;
                        int a = d > 0.985f ? Math.max(0, (int) ((1f - d) / 0.015f * 255)) : 255;
                        img.setPixel(x, y, (a << 24) | rgb);
                    }
                }
                tex.upload();
                Minecraft.getInstance().getTextureManager().register(WHEEL_ID, tex);
                wheelReady = true;
            } catch (RuntimeException e) {
                ru.winlaunch.visuals.WinVisuals.LOGGER.warn("Could not create the colour wheel", e);
            }
        }

        private int rgb() {
            return Color.HSBtoRGB(hue, sat, val) & 0xFFFFFF;
        }

        /** The colour as the string stored in the settings. */
        String hexOut() {
            return hasAlpha ? String.format("%02X%06X", alpha, rgb()) : String.format("%06X", rgb());
        }

        private void syncFields(Field keep) {
            int rgb = rgb();
            if (keep != hexF) hexF.set(String.format("%06X", rgb));
            if (keep != rF) rF.set(Integer.toString((rgb >> 16) & 255));
            if (keep != gF) gF.set(Integer.toString((rgb >> 8) & 255));
            if (keep != bF) bF.set(Integer.toString(rgb & 255));
            if (keep != aF) aF.set(Integer.toString(alpha));
        }

        private void apply(Field keep) {
            changed = true;
            setter.accept(hexOut());
            syncFields(keep);
        }

        private void setRgb(int rgb) {
            float[] hsv = Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
            if (hsv[1] > 0f && hsv[2] > 0f) hue = hsv[0];
            sat = hsv[1];
            val = hsv[2];
        }

        private int px() {
            return (sw - W) / 2;
        }

        private int py() {
            return (sh - H) / 2;
        }

        private void close() {
            closed = true;
            if (changed) {
                VisualsConfig c = VisualsConfig.get();
                String six = String.format("%06X", rgb());
                c.recentColors.remove(six);
                c.recentColors.add(0, six);
                while (c.recentColors.size() > 10) c.recentColors.remove(c.recentColors.size() - 1);
                c.save();
            }
        }

        @Override
        void render(GuiGraphicsExtractor g, double mx, double my, float vis, int sw, int sh) {
            this.sw = sw;
            this.sh = sh;
            scrim(g, vis, sw, sh);
            Kit k = kit;
            int x = px(), y = py();
            k.glass(g, x, y, W, H, 10, 0.05f, vis, true);
            k.text(g, title, x + 10, y + 8, Kit.a(k.text, vis), 1f, true);

            // Wheel, with the brightness pulled over it.
            int wx = x + 10, wy = y + 24;
            int gray = Math.round(val * 255);
            int tint = 0xFF000000 | (gray << 16) | (gray << 8) | gray;
            if (wheelReady) {
                g.blit(RenderPipelines.GUI_TEXTURED, WHEEL_ID, wx, wy, 0f, 0f, WHEEL, WHEEL, 192, 192, 192, 192, Kit.a(tint, vis));
            }
            k.ring(g, wx + WHEEL / 2, wy + WHEEL / 2, WHEEL / 2 + 1, Kit.a(0x55FFFFFF, vis));
            double ang = hue * Math.PI * 2;
            int mkx = wx + WHEEL / 2 + (int) Math.round(Math.cos(ang) * sat * (WHEEL / 2 - 1));
            int mky = wy + WHEEL / 2 + (int) Math.round(Math.sin(ang) * sat * (WHEEL / 2 - 1));
            k.ring(g, mkx, mky, 4, Kit.a(0xFF000000, vis));
            k.ring(g, mkx, mky, 3, Kit.a(0xFFFFFFFF, vis));

            int base = 0xFF000000 | (Color.HSBtoRGB(hue, sat, 1f) & 0xFFFFFF);
            int vx = x + 104;
            g.fillGradient(vx, wy, vx + BAR_W, wy + WHEEL, base, 0xFF000000);
            k.ro(g, vx - 1, wy - 1, BAR_W + 2, WHEEL + 2, 3, Kit.a(0x66FFFFFF, vis));
            int vky = wy + Math.round((1f - val) * (WHEEL - 1));
            k.rr(g, vx - 2, vky - 1, BAR_W + 4, 3, 1, Kit.a(0xFFFFFFFF, vis));

            if (hasAlpha) {
                int ax = x + 117;
                for (int cy = 0; cy < WHEEL; cy += 4) {
                    for (int cx = 0; cx < BAR_W; cx += 3) {
                        boolean odd = ((cy / 4) + (cx / 3)) % 2 == 0;
                        g.fill(ax + cx, wy + cy, Math.min(ax + BAR_W, ax + cx + 3), Math.min(wy + WHEEL, wy + cy + 4), odd ? 0xFF8A8A92 : 0xFF4A4A52);
                    }
                }
                g.fillGradient(ax, wy, ax + BAR_W, wy + WHEEL, 0xFF000000 | rgb(), rgb());
                k.ro(g, ax - 1, wy - 1, BAR_W + 2, WHEEL + 2, 3, Kit.a(0x66FFFFFF, vis));
                int aky = wy + Math.round((1f - alpha / 255f) * (WHEEL - 1));
                k.rr(g, ax - 2, aky - 1, BAR_W + 4, 3, 1, Kit.a(0xFFFFFFFF, vis));
            }

            // Preview, hex and channels.
            int cx0 = x + 136;
            int oldArgb = VisualsConfig.argb(original, 0xFFFFFFFF);
            int newArgb = (alpha << 24) | rgb();
            k.rr(g, cx0, wy, 52, 16, 5, Kit.a(oldArgb, vis));
            k.rr(g, cx0 + 52, wy, 52, 16, 5, Kit.a(newArgb, vis));
            k.ro(g, cx0, wy, 104, 16, 5, Kit.a(0x88FFFFFF, vis));
            k.text(g, "#", cx0, wy + 24, Kit.a(k.sub, vis), 0.9f, false);
            hexF.draw(k, g, cx0 + 8, wy + 20, 96, 14, focus == hexF, "RRGGBB", vis);
            String[] lab = {"R", "G", "B"};
            Field[] fs = {rF, gF, bF};
            for (int i = 0; i < 3; i++) {
                int fx = cx0 + i * 37;
                k.text(g, lab[i], fx + 1, wy + 39, Kit.a(k.sub, vis), 0.75f, false);
                fs[i].draw(k, g, fx, wy + 48, 32, 14, focus == fs[i], "0", vis);
            }
            if (hasAlpha) {
                k.text(g, "A", cx0 + 1, wy + 67, Kit.a(k.sub, vis), 0.75f, false);
                aF.draw(k, g, cx0, wy + 76, 32, 14, focus == aF, "255", vis);
                k.text(g, Math.round(alpha * 100f / 255f) + "%", cx0 + 38, wy + 76 + k.ty(14, 0.9f), Kit.a(k.sub, vis), 0.9f, false);
            }

            // Ready colours and recent ones.
            int py1 = y + 120;
            int[] pre = UiColors.PRESETS;
            for (int i = 0; i < pre.length; i++) {
                int sx = x + 8 + i * 24, sy = py1;
                boolean hov = Kit.inside(mx, my, sx, sy, 20, 14);
                k.rr(g, sx, sy, 20, 14, 5, Kit.a(0xFF000000 | pre[i], vis));
                k.ro(g, sx, sy, 20, 14, 5, Kit.a(hov ? 0xFFFFFFFF : 0x66FFFFFF, vis));
            }
            k.text(g, t("pal.recent"), x + 10, y + 140, Kit.a(k.sub, vis), 0.75f, false);
            List<String> recent = VisualsConfig.get().recentColors;
            for (int i = 0; i < Math.min(10, recent.size()); i++) {
                int sx = x + 8 + i * 24, sy = y + 150;
                boolean hov = Kit.inside(mx, my, sx, sy, 20, 12);
                k.rr(g, sx, sy, 20, 12, 5, Kit.a(0xFF000000 | VisualsConfig.hex(recent.get(i), 0), vis));
                k.ro(g, sx, sy, 20, 12, 5, Kit.a(hov ? 0xFFFFFFFF : 0x55FFFFFF, vis));
            }
            k.button(g, x + 10, y + H - 24, 76, 16, t("pal.reset"), Kit.inside(mx, my, x + 10, y + H - 24, 76, 16), true, vis);
            k.button(g, x + W - 86, y + H - 24, 76, 16, t("pal.done"), Kit.inside(mx, my, x + W - 86, y + H - 24, 76, 16), true, vis);
        }

        private void pickWheel(double mx, double my) {
            int wx = px() + 10, wy = py() + 24;
            double dx = mx - (wx + WHEEL / 2.0), dy = my - (wy + WHEEL / 2.0);
            double d = Math.sqrt(dx * dx + dy * dy) / (WHEEL / 2.0);
            double h = Math.atan2(dy, dx) / (Math.PI * 2);
            if (h < 0) h += 1;
            hue = (float) h;
            sat = (float) Math.min(1.0, d);
            focus = null;
            apply(null);
        }

        private void pickBar(double my, boolean brightness) {
            int wy = py() + 24;
            float f = 1f - (float) Math.max(0.0, Math.min(1.0, (my - wy) / (WHEEL - 1.0)));
            if (brightness) val = f;
            else alpha = Math.round(f * 255);
            focus = null;
            apply(null);
        }

        @Override
        boolean click(double mx, double my) {
            int x = px(), y = py();
            if (!Kit.inside(mx, my, x, y, W, H)) {
                close();
                return true;
            }
            int wx = x + 10, wy = y + 24;
            double dx = mx - (wx + WHEEL / 2.0), dy = my - (wy + WHEEL / 2.0);
            if (dx * dx + dy * dy <= (WHEEL / 2.0 + 3) * (WHEEL / 2.0 + 3)) {
                dragging = 1;
                pickWheel(mx, my);
                return true;
            }
            if (Kit.inside(mx, my, x + 102, wy - 2, BAR_W + 4, WHEEL + 4)) {
                dragging = 2;
                pickBar(my, true);
                return true;
            }
            if (hasAlpha && Kit.inside(mx, my, x + 115, wy - 2, BAR_W + 4, WHEEL + 4)) {
                dragging = 3;
                pickBar(my, false);
                return true;
            }
            int cx0 = x + 136;
            if (Kit.inside(mx, my, cx0 + 8, wy + 20, 96, 14)) focus = hexF;
            else if (Kit.inside(mx, my, cx0, wy + 48, 32, 14)) focus = rF;
            else if (Kit.inside(mx, my, cx0 + 37, wy + 48, 32, 14)) focus = gF;
            else if (Kit.inside(mx, my, cx0 + 74, wy + 48, 32, 14)) focus = bF;
            else if (hasAlpha && Kit.inside(mx, my, cx0, wy + 76, 32, 14)) focus = aF;
            else {
                for (int i = 0; i < UiColors.PRESETS.length; i++) {
                    if (Kit.inside(mx, my, x + 8 + i * 24, y + 120, 20, 14)) {
                        setRgb(UiColors.PRESETS[i]);
                        focus = null;
                        apply(null);
                        return true;
                    }
                }
                List<String> recent = VisualsConfig.get().recentColors;
                for (int i = 0; i < Math.min(10, recent.size()); i++) {
                    if (Kit.inside(mx, my, x + 8 + i * 24, y + 150, 20, 12)) {
                        setRgb(VisualsConfig.hex(recent.get(i), 0));
                        focus = null;
                        apply(null);
                        return true;
                    }
                }
                if (Kit.inside(mx, my, x + 10, y + H - 24, 76, 16)) {
                    int argb = VisualsConfig.argb(original, 0xFFFFFFFF);
                    setRgb(argb & 0xFFFFFF);
                    alpha = hasAlpha ? argb >>> 24 : 255;
                    focus = null;
                    apply(null);
                } else if (Kit.inside(mx, my, x + W - 86, y + H - 24, 76, 16)) {
                    close();
                }
            }
            return true;
        }

        @Override
        boolean drag(double mx, double my) {
            if (dragging == 1) pickWheel(mx, my);
            else if (dragging == 2) pickBar(my, true);
            else if (dragging == 3) pickBar(my, false);
            return true;
        }

        @Override
        boolean release(double mx, double my) {
            dragging = 0;
            return true;
        }

        private void fieldEdited() {
            if (focus == hexF) {
                if (hexF.get().length() == 6) {
                    setRgb(Integer.parseInt(hexF.get(), 16));
                    apply(hexF);
                }
            } else if (focus == aF) {
                if (!aF.get().isEmpty()) {
                    alpha = Math.max(0, Math.min(255, Integer.parseInt(aF.get())));
                    apply(aF);
                }
            } else if (focus != null) {
                int r = channel(rF), gg = channel(gF), b = channel(bF);
                setRgb((r << 16) | (gg << 8) | b);
                apply(focus);
            }
        }

        private static int channel(Field f) {
            if (f.get().isEmpty()) return 0;
            return Math.max(0, Math.min(255, Integer.parseInt(f.get())));
        }

        @Override
        boolean key(KeyEvent e) {
            if (e.isEscape() || (e.isConfirmation() && focus == null)) {
                close();
                return true;
            }
            if (e.isConfirmation()) {
                focus = null;
                return true;
            }
            if (focus != null && e.key() == Keys.BACKSPACE) {
                focus.back();
                fieldEdited();
                return true;
            }
            if (focus != null && e.key() == Keys.V && e.hasControlDown()) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) {
                    focus.type(clip.trim().replace("#", ""));
                    fieldEdited();
                }
                return true;
            }
            return true;
        }

        @Override
        boolean typed(String s) {
            if (focus == null) return true;
            focus.type(s);
            fieldEdited();
            return true;
        }
    }
}
