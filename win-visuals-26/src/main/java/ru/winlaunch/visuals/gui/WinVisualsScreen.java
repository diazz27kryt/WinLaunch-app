package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiPipeline;
import ru.winlaunch.visuals.Keys;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.ConfigStore;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.WinVisuals;
import ru.winlaunch.visuals.gui.Modules.Kind;
import ru.winlaunch.visuals.gui.Modules.Module;
import ru.winlaunch.visuals.gui.Modules.Setting;

import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The WinVisuals menu: one large glass window with the categories on the left and a grid of feature
 * cards on the right. Every card has a switch, a star and a settings panel; the same window also holds
 * the saved configurations and the interface (colour) settings.
 */
public class WinVisualsScreen extends Screen {
    // ---- layout (menu units, scaled to fit the screen)
    private static final int PW = 580, PH = 292;
    private static final int SB_X = 6, SB_W = 100;
    private static final int MX = 114, MW = PW - MX - 8;
    private static final int TOP = 36, VIEW_H = PH - TOP - 8;
    private static final int SHEET_W = 204;
    private static final int GAP = 5;
    private static final int SLOP = 4;
    private static final Identifier LOGO = Ui.tex("logo");
    private static final Identifier SPACE = Ui.tex("space_bg");

    private static final String[] NAV_TOP = {"all", "world", "combat", "player", "style", "screen", "interface", "render", "misc"};
    private static final String[] NAV_CLIENT = {"configs", "favorites", "uipage", "xmas"};

    private final Kit kit = new Kit();
    private final VisualsConfig cfg = VisualsConfig.get();
    private final long openedAt = System.currentTimeMillis();

    private String nav = "all";
    private String query = "";
    private boolean searchFocus;

    /** True while the search box takes typed letters (other mods' hotkeys must not fire then). */
    public boolean isTyping() {
        return searchFocus;
    }
    private Module sheet, sheetLast;
    private int sheetScroll, gridScroll, pageScroll, cfgScroll;
    private Popups.Popup popup;
    private boolean closing;
    private long closeAt, navChangedAt = System.currentTimeMillis();
    private boolean snowBurstDone;
    private float scale = 1f;
    private int px, py;
    private String toast = "";
    private boolean toastErr;
    private long toastUntil;

    // pointer state
    private enum Area { NONE, GRID, SHEET, PAGE, CFGLIST }

    private Area pressArea = Area.NONE;
    private double pressX, pressY;
    private int pressScroll;
    private boolean moved;
    private Setting dragSlider;
    private int sliderX, sliderW;

    // configurations page
    private List<ConfigStore.Entry> configs = new ArrayList<>();
    private String selectedConfig = "";

    // interface page
    private List<Setting> pageRows;
    private List<UiColors.Theme> savedThemes;

    private final Map<String, String> searchText = new HashMap<>();
    private List<Module> shown = new ArrayList<>();
    private boolean dirty = true;

    public WinVisualsScreen() {
        super(Component.literal("Win Visuals"));
        refreshConfigs();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ================================================================= helpers

    private static String t(String key) {
        return I18n.get("winvisuals.gui." + key);
    }

    private Minecraft mc() {
        return Minecraft.getInstance();
    }

    // ---------------------------------------------------------------- walk pad
    // On a touch screen the launcher's stick is unusable while a menu is open, so the menu has its own latching pad:
    // tap a key to start holding it, tap again to let go.

    private boolean padOpen;
    private final boolean[] padOn = new boolean[6];
    private static final int PAD_BW = 34, PAD_BH = 18, PAD_GAP = 4;

    private net.minecraft.client.KeyMapping padKey(int i) {
        var o = mc().options;
        return switch (i) {
            case 0 -> o.keyUp;
            case 1 -> o.keyLeft;
            case 2 -> o.keyDown;
            case 3 -> o.keyRight;
            case 4 -> o.keyJump;
            default -> o.keySprint;
        };
    }

    private String padLabel(int i) {
        return switch (i) {
            case 0 -> "W";
            case 1 -> "A";
            case 2 -> "S";
            case 3 -> "D";
            case 4 -> t("walk.jump");
            default -> t("walk.sprint");
        };
    }

    private int padW() {
        return 6 * PAD_BW + 5 * PAD_GAP + 12;
    }

    private int padX() {
        return px + (PW - padW()) / 2;
    }

    private int padY() {
        return py + PH - 30;
    }

    private void applyPad() {
        if (mc().level == null) return;
        for (int i = 0; i < padOn.length; i++) if (padOn[i]) padKey(i).setDown(true);
    }

    private void releasePad() {
        for (int i = 0; i < padOn.length; i++) {
            if (padOn[i] && mc().options != null) padKey(i).setDown(false);
            padOn[i] = false;
        }
    }

    private void renderPad(GuiGraphicsExtractor g, double mx, double my, float vis) {
        if (!padOpen || mc().level == null) return;
        int x = padX(), y = padY(), w = padW();
        kit.glass(g, x, y, w, 24, 10, 0.05f, vis, true);
        for (int i = 0; i < 6; i++) {
            int bx = x + 6 + i * (PAD_BW + PAD_GAP), by = y + 3;
            boolean hov = Kit.inside(mx, my, bx, by, PAD_BW, PAD_BH);
            float ov = kit.an("pad" + i, padOn[i] ? 1f : 0f, 16);
            kit.rr(g, bx, by, PAD_BW, PAD_BH, 7, Kit.a(Kit.mix(0x33FFFFFF, kit.toggle, ov), vis * (0.55f + 0.25f * (hov ? 1 : 0) + 0.2f * ov)));
            kit.ro(g, bx, by, PAD_BW, PAD_BH, 7, Kit.a(Kit.mix(0x66FFFFFF, kit.select, ov), vis));
            float sc = Math.min(0.85f, (PAD_BW - 6f) / Math.max(1, kit.tw(padLabel(i), 1f)));
            kit.textC(g, padLabel(i), bx + PAD_BW / 2, by + kit.ty(PAD_BH, sc), Kit.a(ov > 0.5f ? 0xFF101014 : kit.text, vis), sc, false);
        }
    }

    private boolean tapPad(double mx, double my) {
        if (!padOpen || mc().level == null) return false;
        int x = padX(), y = padY();
        if (!Kit.inside(mx, my, x, y, padW(), 24)) return false;
        for (int i = 0; i < 6; i++) {
            if (Kit.inside(mx, my, x + 6 + i * (PAD_BW + PAD_GAP), y + 3, PAD_BW, PAD_BH)) {
                padOn[i] = !padOn[i];
                if (!padOn[i]) padKey(i).setDown(false);
            }
        }
        return true;
    }

    @Override
    public void removed() {
        releasePad();
        XmasFx.close();
        super.removed();
    }

    private float visibility() {
        if (!cfg.uiAnimations) return closing ? 0f : 1f;
        long now = System.currentTimeMillis();
        float in = Math.min(1f, (now - openedAt) / 260f);
        float out = closing ? 1f - Math.min(1f, (now - closeAt) / 160f) : 1f;
        in = 1f - (1f - in) * (1f - in) * (1f - in);
        return Math.max(0f, in * out);
    }

    /** Opening pops out with a small overshoot; closing shrinks back. */
    private float popScale(float vis) {
        if (!cfg.uiAnimations) return 1f;
        if (closing) return 0.94f + 0.06f * vis;
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 460f);
        float c1 = 1.9f, c3 = c1 + 1f, u = t - 1f;
        float back = 1f + c3 * u * u * u + c1 * u * u;
        return 0.86f + 0.14f * back;
    }

    /** Moves the parallax offset toward the cursor, with a slow drift so it lives on touch screens too. */
    private void updateParallax(int mouseX, int mouseY) {
        float tx = 0f, ty = 0f;
        if (cfg.uiParallax) {
            float t = System.currentTimeMillis() / 1000f;
            float nx = this.width > 0 ? (mouseX / (float) this.width - 0.5f) * 2f : 0f;
            float ny = this.height > 0 ? (mouseY / (float) this.height - 0.5f) * 2f : 0f;
            tx = nx * 0.8f;
            ty = ny * 0.8f;
            if (cfg.uiAnimations) {
                tx += (float) Math.sin(t * 0.35f) * 0.3f;
                ty += (float) Math.cos(t * 0.27f) * 0.22f;
            }
        }
        kit.parX = kit.an("parx", tx, 5f);
        kit.parY = kit.an("pary", ty, 5f);
    }

    private float fit() {
        return Math.min(1f, Math.min((this.width - 8f) / PW, (this.height - 8f) / PH));
    }

    private double toX(double mx) {
        return (mx - this.width / 2.0) / scale + this.width / 2.0;
    }

    private double toY(double my) {
        return (my - this.height / 2.0) / scale + this.height / 2.0;
    }

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer("winvisuals")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("1.0");
    }

    private void toast(String msg, boolean err) {
        toast = msg;
        toastErr = err;
        toastUntil = System.currentTimeMillis() + 3200;
    }

    private void touch() {
        dirty = true;
    }

    // ================================================================= data

    private boolean isGridNav() {
        return !nav.equals("configs") && !isPageNav();
    }

    /** The two pages made of setting rows: the colours page and the Christmas page. */
    private boolean isPageNav() {
        return nav.equals("uipage") || nav.equals("xmas");
    }

    private String textOf(Module m) {
        return searchText.computeIfAbsent(m.id, k -> {
            StringBuilder sb = new StringBuilder(m.name()).append(' ').append(m.desc());
            for (Setting s : m.settings) {
                if (s.kind != Kind.HEADER && s.key != null) sb.append(' ').append(t("opt." + s.key));
            }
            return sb.toString().toLowerCase(Locale.ROOT);
        });
    }

    private List<Module> modulesShown() {
        if (!dirty) return shown;
        List<Module> out = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (Module m : Modules.all()) {
            boolean ok;
            if (!q.isEmpty()) ok = textOf(m).contains(q);
            else if (nav.equals("favorites")) ok = cfg.favorites.contains(m.favId());
            else ok = nav.equals("all") || nav.equals(m.category);
            if (ok) out.add(m);
        }
        shown = out;
        dirty = false;
        return out;
    }

    private int categoryCount(String cat) {
        int n = 0;
        for (Module m : Modules.all()) if (cat.equals("all") || m.category.equals(cat)) n++;
        return n;
    }

    private boolean on(Module m) {
        return m.on != null && m.on.getAsBoolean();
    }

    private void toggleModule(Module m) {
        if (m.on == null || m.setOn == null) return;
        m.setOn.accept(!m.on.getAsBoolean());
        cfg.save();
    }

    private void toggleFav(Module m) {
        if (!cfg.favorites.remove(m.favId())) cfg.favorites.add(m.favId());
        cfg.save();
        touch();
    }

    private void refreshConfigs() {
        configs = ConfigStore.list();
        if (!selectedConfig.isEmpty() && !ConfigStore.exists(selectedConfig)) selectedConfig = "";
    }

    // ================================================================= geometry

    private int cols() {
        return MW >= 396 ? 4 : (MW >= 300 ? 3 : 2);
    }

    private int cardH() {
        return 26;
    }

    private int gridW() {
        return MW - 5;
    }

    private int cardW() {
        return (gridW() - GAP * (cols() - 1)) / cols();
    }

    /** One entry of the card grid (a heading or a card), y counted from the top of the view. */
    private static final class Cell {
        Module m;
        String heading;
        int x, y, w, h;
    }

    private int gridHeight;

    private List<Cell> cells() {
        List<Cell> out = new ArrayList<>();
        List<Module> list = modulesShown();
        boolean grouped = nav.equals("all") && query.trim().isEmpty();
        int cw = cardW(), ch = cardH();
        int y = 0, col = 0;
        String lastCat = null;
        for (Module m : list) {
            if (grouped && !m.category.equals(lastCat)) {
                if (col != 0) {
                    y += ch + GAP;
                    col = 0;
                }
                Cell h = new Cell();
                h.heading = m.category;
                h.x = 0;
                h.y = y;
                h.w = gridW();
                h.h = 14;
                out.add(h);
                y += 16;
                lastCat = m.category;
            }
            Cell c = new Cell();
            c.m = m;
            c.x = col * (cw + GAP);
            c.y = y;
            c.w = cw;
            c.h = ch;
            out.add(c);
            if (++col >= cols()) {
                col = 0;
                y += ch + GAP;
            }
        }
        if (col != 0) y += ch + GAP;
        gridHeight = y;
        return out;
    }

    private int maxGridScroll() {
        cells();
        return Math.max(0, gridHeight - VIEW_H);
    }

    private int viewX() {
        return px + MX;
    }

    private int viewY() {
        return py + TOP;
    }

    // sidebar item rectangles
    private int navY(int index) {
        if (index < NAV_TOP.length) return py + 6 + 44 + index * 15;
        return py + 6 + 44 + NAV_TOP.length * 15 + 14 + (index - NAV_TOP.length) * 15;
    }

    private String navId(int index) {
        return index < NAV_TOP.length ? NAV_TOP[index] : NAV_CLIENT[index - NAV_TOP.length];
    }

    private String navIcon(String id) {
        return switch (id) {
            case "all" -> "grid";
            case "configs" -> "pencil";
            case "favorites" -> "star";
            case "uipage" -> "palette";
            case "xmas" -> "snowflake";
            default -> Modules.CATEGORY_ICONS[java.util.Arrays.asList(Modules.CATEGORIES).indexOf(id)];
        };
    }

    private String navLabel(String id) {
        return switch (id) {
            case "all", "configs", "favorites" -> t("nav." + id);
            case "uipage" -> t("nav.interface");
            case "xmas" -> XmasText.t("nav.xmas.short");
            default -> t("c8." + id);
        };
    }

    private int closeX() {
        return px + MX + MW - 18;
    }

    private int topY() {
        return py + 8;
    }

    private int searchX() {
        return closeX() - 20 - 20 - 20 - 6 - 118;
    }

    // ================================================================= render

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        float vis = visibility();
        int w = this.width, h = this.height;
        kit.now = System.currentTimeMillis();
        if (mc().level != null) {
            if (cfg.menuOverlay) {
                // light overlay: no blur, so the game stays smooth and visible behind the menu
                g.fill(0, 0, w, h, Kit.a(0xFF000000, 0.22f * vis));
                return;
            }
            extractTransparentBackground(g);
            g.fill(0, 0, w, h, Kit.a(0xFF000000, Math.min(0.7f, cfg.backgroundDim * 0.8f) * vis));
            GlassFx.backdrop(kit, g, w, h, vis);
            return;
        }
        g.fill(0, 0, w, h, Kit.a(0xFA020309, vis));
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
        // parallax: look at a slightly smaller part of the picture and slide it against the cursor
        int sw = Math.round(rw * 0.92f), sh = Math.round(rh * 0.92f);
        float par = cfg.uiParallax ? kit.parStr : 0f;
        float uu = u + (rw - sw) / 2f * (1f - kit.parX * par);
        float vv = v + (rh - sh) / 2f * (1f - kit.parY * par);
        g.blit(GuiPipeline.TEXTURED, SPACE, 0, 0, uu, vv, w, h, sw, sh, tw, th, Kit.a(0xFFFFFFFF, vis));
        g.fill(0, 0, w, h, Kit.a(((int) (Math.min(0.7f, cfg.backgroundDim * 0.75f) * 255f) << 24), vis));
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        Random rnd = new Random(4242);
        for (int i = 0; i < 40; i++) {
            int sx = rnd.nextInt(Math.max(1, w)), sy = rnd.nextInt(Math.max(1, h * 7 / 10));
            float tw2 = 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (0.6f + rnd.nextFloat() * 1.8f) + rnd.nextFloat() * 20f));
            g.fill(sx, sy, sx + 1, sy + 1, Kit.a(0xFFDCE6FF, vis * tw2));
        }
        GlassFx.backdrop(kit, g, w, h, vis);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        kit.refresh();
        float vis = visibility();
        // Screen.renderWithTooltip() already renders the background before render().
        // Calling it again here runs renderBlurredBackground() twice in one frame on 1.21.11.

        updateParallax(mouseX, mouseY);
        scale = Math.max(0.3f, cfg.uiScale * fit()) * popScale(vis);
        double mx = toX(mouseX), my = toY(mouseY);
        kit.lx = mx;
        kit.ly = my;
        g.pose().pushMatrix();
        g.pose().translate(this.width / 2.0f, this.height / 2.0f);
        g.pose().scale(scale, scale);
        g.pose().translate(-this.width / 2.0f, -this.height / 2.0f);

        int offX = cfg.uiParallax ? Math.round(kit.parX * 3.5f * kit.parStr) : 0;
        int offY = cfg.uiParallax ? Math.round(kit.parY * 2.5f * kit.parStr) : 0;
        px = (this.width - PW) / 2 + offX;
        py = (this.height - PH) / 2 + (int) ((1f - vis) * 10) + offY;

        // the halo sits one layer deeper than the panel, so it slides the other way
        int hx0 = cfg.uiParallax ? Math.round(-kit.parX * 7f * kit.parStr) : 0;
        int hy0 = cfg.uiParallax ? Math.round(-kit.parY * 5f * kit.parStr) : 0;
        kit.halo(g, px - 24 + hx0, py - 24 + hy0, PW + 48, PH + 48, Kit.a(kit.glow, vis * 0.16f));
        kit.glass(g, px, py, PW, PH, 12, 0.0f, vis, true);
        if (!snowBurstDone) {
            snowBurstDone = true;
            SnowFx.burst();
        }
        float openT = Math.min(1f, (System.currentTimeMillis() - openedAt) / 800f);
        if (kit.xmasDecor) {
            if (cfg.uiAnimations && openT < 1f) {
                // opening: a ring of frost spreads out from the panel
                int e = Math.round((1f - openT) * 12f);
                kit.ro(g, px - e, py - e, PW + 2 * e, PH + 2 * e, 12 + e, Kit.a(kit.border, (1f - openT) * vis * 0.7f));
            }
            float grow = cfg.uiAnimations ? 1f - (1f - openT) * (1f - openT) : 1f;
            XmasDecor.icicles(kit, g, px + MX, py + 1, MW, vis, grow);
            XmasDecor.garland(kit, g, px + SB_X + 4, py + 6, SB_W - 8, vis);
        }

        boolean blocked = popup != null;
        double hx = blocked ? -9999 : mx, hy = blocked ? -9999 : my;
        renderSidebar(g, hx, hy, vis);
        renderTopbar(g, hx, hy, vis);
        // switching pages: the page fades in and slides up a little
        float pt = 1f;
        if (cfg.uiAnimations && XmasSettings.get().transitions) {
            pt = Math.min(1f, (System.currentTimeMillis() - navChangedAt) / 240f);
            pt = 1f - (1f - pt) * (1f - pt);
        }
        g.pose().pushMatrix();
        if (pt < 1f && !nav.equals("all") ) g.pose().translate(0f, Math.round((1f - pt) * 8f));
        float pv = vis * (nav.equals("all") ? 1f : 0.25f + 0.75f * pt);
        switch (nav) {
            case "configs" -> renderConfigs(g, hx, hy, pv);
            case "uipage", "xmas" -> renderPage(g, hx, hy, pv);
            default -> renderGrid(g, hx, hy, vis);
        }
        g.pose().popMatrix();
        renderSheet(g, hx, hy, vis);
        renderPad(g, hx, hy, vis);
        if (cfg.uiAnimations) GlassFx.ripples(kit, g, px, py, PW, PH, vis);
        renderToast(g, vis);
        if (popup != null) {
            popup.render(g, mx, my, vis, this.width, this.height);
            if (popup.closed) popup = null;
        }
        g.pose().popMatrix();
        XmasFx.overlay(g, this.width, this.height, mouseX, mouseY, vis);
    }

    // ---------------------------------------------------------------- sidebar

    private void renderSidebar(GuiGraphicsExtractor g, double mx, double my, float vis) {
        int x = px + SB_X, y = py + 6, w = SB_W, h = PH - 12;
        kit.glass(g, x, y, w, h, 9, -0.02f, vis, false);
        kit.halo(g, x + 2, y + 2, 36, 36, Kit.a(kit.glow, vis * 0.3f));
        g.blit(GuiPipeline.TEXTURED, LOGO, x + 8, y + 8, 0f, 0f, 22, 22, 256, 256, 256, 256, Kit.a(0xFFFFFFFF, vis));
        kit.text(g, "WinVisuals", x + 34, y + 10, Kit.a(kit.text, vis), 0.95f, true);
        kit.text(g, "v" + modVersion(), x + 34, y + 21, Kit.a(kit.sub, vis), 0.65f, false);
        kit.text(g, t("nav.categories"), x + 10, y + 34, Kit.a(kit.sub, vis * 0.8f), 0.62f, false);
        int total = NAV_TOP.length + NAV_CLIENT.length;
        long since = System.currentTimeMillis() - openedAt;
        for (int i = 0; i < total; i++) {
            float ap = cfg.uiAnimations ? Math.max(0f, Math.min(1f, (since - 90 - i * 30L) / 260f)) : 1f;
            ap = 1f - (1f - ap) * (1f - ap);
            float va = vis * ap;
            g.pose().pushMatrix();
            g.pose().translate(Math.round((1f - ap) * -12f), 0f);
            if (i == NAV_TOP.length) kit.text(g, t("nav.client"), x + 10, navY(i) - 11, Kit.a(kit.sub, va * 0.8f), 0.62f, false);
            String id = navId(i);
            int iy = navY(i);
            boolean hov = Kit.inside(mx, my, x + 4, iy, w - 8, 14);
            boolean sel = nav.equals(id) && query.trim().isEmpty() || (nav.equals(id) && !isGridNav());
            float sv = kit.an("n:" + id, sel ? 1f : 0f, 14);
            float hv = kit.an("nh:" + id, hov ? 1f : 0f, 16);
            if (sv > 0.01f || hv > 0.01f) {
                kit.rr(g, x + 4, iy, w - 8, 14, 6, Kit.a(Kit.mix(0xFFFFFFFF, kit.accent, 0.4f), va * (0.05f + 0.07f * hv + 0.12f * sv)));
            }
            if (sv > 0.01f) kit.rr(g, x + 4, iy + 3, 2, 8, 1, Kit.a(kit.select, va * sv));
            int col = Kit.mix(kit.sub, kit.select, Math.max(sv, hv * 0.6f));
            kit.icon(g, navIcon(id), x + 11, iy + 3, 8, Kit.a(col, va));
            kit.text(g, kit.fit(navLabel(id), w - 54, 0.85f), x + 24, iy + kit.ty(14, 0.85f), Kit.a(col, va), 0.85f, false);
            String badge = null;
            if (id.equals("favorites")) badge = Integer.toString(cfg.favorites.size());
            else if (i < NAV_TOP.length) badge = Integer.toString(categoryCount(id));
            else if (id.equals("configs")) badge = Integer.toString(configs.size());
            if (badge != null) kit.text(g, badge, x + w - 10 - kit.tw(badge, 0.7f), iy + kit.ty(14, 0.7f), Kit.a(kit.sub, va * 0.9f), 0.7f, false);
            g.pose().popMatrix();
        }
        String who = mc().getUser() == null ? "" : mc().getUser().getName();
        if (!who.isEmpty()) {
            int by = y + h - 18;
            kit.rr(g, x + 6, by, 14, 14, 7, Kit.a(0xFFFFFFFF, vis * 0.12f));
            kit.textC(g, who.substring(0, 1).toUpperCase(Locale.ROOT), x + 13, by + 3, Kit.a(kit.text, vis), 0.9f, false);
            kit.text(g, kit.fit(who, w - 34, 0.8f), x + 24, by + 3, Kit.a(kit.text, vis), 0.8f, false);
        }
    }

    // ---------------------------------------------------------------- top bar

    private String titleText() {
        if (!query.trim().isEmpty() && isGridNav()) return t("view.search");
        return switch (nav) {
            case "all", "configs", "favorites" -> t("nav." + nav);
            case "uipage" -> t("nav.interface");
            case "xmas" -> XmasText.t("nav.xmas");
            default -> t("c8." + nav);
        };
    }

    private void renderTopbar(GuiGraphicsExtractor g, double mx, double my, float vis) {
        int x = px + MX, y = topY();
        kit.icon(g, nav.equals("favorites") ? "star" : (nav.equals("uipage") ? "palette" : (nav.equals("xmas") ? "snowflake" : "grid")), x + 2, y + 5, 10, Kit.a(kit.select, vis));
        kit.text(g, titleText(), x + 17, y + 5, Kit.a(kit.title, vis), 1.1f, true);
        if (kit.xmasDecor) XmasDecor.headingFlake(kit, g, x + 21 + kit.tw(titleText(), 1.1f) + 1 + (isGridNav() ? 36 : 0), y + 9, 3, vis, 1);
        if (isGridNav()) {
            int n = modulesShown().size(), total = Modules.all().size();
            String cnt = n + "/" + total;
            kit.text(g, cnt, x + 21 + kit.tw(titleText(), 1.1f), y + 8, Kit.a(kit.sub, vis), 0.7f, false);
        }
        // search field
        int sx = searchX(), sy = y + 1, sw = 118, sh = 18;
        boolean hovS = Kit.inside(mx, my, sx, sy, sw, sh);
        float fv = kit.an("search", searchFocus ? 1f : (hovS ? 0.5f : 0f), 14);
        kit.rr(g, sx, sy, sw, sh, 8, Kit.a(0xFF050508, vis * 0.85f));
        kit.ro(g, sx, sy, sw, sh, 8, Kit.a(Kit.mix(0x55FFFFFF, kit.accent, fv), vis * (0.6f + 0.4f * fv)));
        kit.icon(g, "search", sx + 6, sy + 5, 8, Kit.a(kit.sub, vis));
        String shown = query.isEmpty() ? t("view.searchhint") : query;
        int tc = query.isEmpty() ? Kit.a(kit.sub, vis * 0.8f) : Kit.a(kit.text, vis);
        String cut = shown;
        while (cut.length() > 1 && kit.tw(cut, 0.85f) > sw - 28) cut = query.isEmpty() ? cut.substring(0, cut.length() - 1) : cut.substring(1);
        kit.text(g, cut, sx + 18, sy + kit.ty(sh, 0.85f), tc, 0.85f, false);
        if (searchFocus && (kit.now / 450) % 2 == 0) {
            int cx = sx + 18 + kit.tw(query.isEmpty() ? "" : cut, 0.85f);
            g.fill(cx, sy + 4, cx + 1, sy + sh - 4, Kit.a(kit.text, vis));
        }
        // buttons: favourites, interface, close
        if (mc().level != null) topButton(g, closeX() - 60, y + 1, "arrow_up", padOpen, mx, my, vis, 0xFF7BE0A0);
        topButton(g, closeX() - 40, y + 1, "star", nav.equals("favorites"), mx, my, vis, 0xFFFFD54A);
        topButton(g, closeX() - 20, y + 1, "palette", nav.equals("uipage"), mx, my, vis, kit.select);
        topButton(g, closeX(), y + 1, "close", false, mx, my, vis, 0xFFFF7B7B);
    }

    private void topButton(GuiGraphicsExtractor g, int x, int y, String icon, boolean active, double mx, double my, float vis, int tint) {
        boolean hov = Kit.inside(mx, my, x, y, 18, 18);
        float hv = kit.an("tb:" + icon, hov ? 1f : 0f, 16);
        kit.rr(g, x, y, 18, 18, 8, Kit.a(0xFFFFFFFF, vis * (0.05f + 0.1f * hv + (active ? 0.12f : 0f))));
        if (active) kit.ro(g, x, y, 18, 18, 8, Kit.a(tint, vis * 0.7f));
        kit.icon(g, icon, x + 4, y + 4, 10, Kit.a(active || hov ? tint : kit.sub, vis));
    }

    // ---------------------------------------------------------------- card grid

    private void renderGrid(GuiGraphicsExtractor g, double mx, double my, float vis) {
        int vx = viewX(), vy = viewY();
        int maxScroll = maxGridScroll();
        gridScroll = Math.max(0, Math.min(maxScroll, gridScroll));
        List<Cell> cells = cells();
        boolean inView = Kit.inside(mx, my, vx, vy, gridW(), VIEW_H);
        boolean sheetCovers = sheet != null && mx >= sheetX();
        long since = System.currentTimeMillis() - navChangedAt;

        g.enableScissor(vx - 4, vy - 1, vx + MW, vy + VIEW_H + 1);
        int index = 0;
        for (Cell c : cells) {
            int cy = vy + c.y - gridScroll;
            if (cy + c.h < vy - 2 || cy > vy + VIEW_H + 2) {
                index++;
                continue;
            }
            float appear = cfg.uiAnimations ? Math.max(0f, Math.min(1f, (since - index * 14L) / 200f)) : 1f;
            appear = 1f - (1f - appear) * (1f - appear);
            float al = vis * appear;
            int off = Math.round((1f - appear) * 7f);
            if (c.heading != null) {
                String name = t("c8." + c.heading);
                kit.icon(g, Modules.CATEGORY_ICONS[java.util.Arrays.asList(Modules.CATEGORIES).indexOf(c.heading)], vx + 2, cy + off + 3, 8, Kit.a(kit.sub, al));
                kit.text(g, name.toUpperCase(Locale.ROOT), vx + 14, cy + off + 4, Kit.a(kit.sub, al), 0.7f, false);
                g.fill(vx + 18 + kit.tw(name.toUpperCase(Locale.ROOT), 0.7f), cy + off + 7, vx + gridW(), cy + off + 8, Kit.a(0xFFFFFFFF, al * 0.08f));
            } else {
                boolean hover = inView && !sheetCovers && Kit.inside(mx, my, vx + c.x, cy, c.w, c.h) && sheet == null;
                renderCard(g, c.m, vx + c.x, cy + off, c.w, c.h, hover, al);
            }
            index++;
        }
        g.disableScissor();

        if (modulesShown().isEmpty()) {
            String msg = nav.equals("favorites") && query.trim().isEmpty() ? t("view.favhint") : t("view.empty");
            kit.textC(g, msg, vx + gridW() / 2, vy + VIEW_H / 2 - 4, Kit.a(kit.sub, vis), 0.9f, false);
        }
        if (maxScroll > 0) {
            int th = Math.max(14, VIEW_H * VIEW_H / (gridHeight));
            int ty = vy + (int) ((VIEW_H - th) * (gridScroll / (float) maxScroll));
            kit.rr(g, vx + gridW() + 1, ty, 2, th, 1, Kit.a(0xFFFFFFFF, vis * 0.35f));
        }
    }

    private void renderCard(GuiGraphicsExtractor g, Module m, int x, int y, int w, int h, boolean hover, float al) {
        boolean isOn = on(m);
        float hv = kit.an("h:" + m.id, hover ? 1f : 0f, 16);
        float ov = kit.an("o:" + m.id, isOn ? 1f : 0f, 12);
        float sv = kit.an("s:" + m.id, sheet == m ? 1f : 0f, 14);
        if (ov > 0.02f) kit.halo(g, x - 4, y - 4, w + 8, h + 8, Kit.a(kit.glow, al * 0.07f * ov));
        // a small pop when the card is switched
        int inf = kit.animate ? Math.round(1.6f * (float) Math.sin(Math.PI * ov)) : 0;
        if (kit.style == VisualsConfig.UiStyle.CLASSIC) {
            kit.rr(g, x - inf, y - inf, w + 2 * inf, h + 2 * inf, 6, kit.body(0.03f + 0.05f * hv + 0.03f * ov, al * (0.7f + 0.2f * hv)));
            kit.ro(g, x - inf, y - inf, w + 2 * inf, h + 2 * inf, 6, Kit.a(Kit.mix(0x2EFFFFFF, kit.accent, Math.max(ov * 0.35f, sv)), al * (0.55f + 0.35f * hv + 0.3f * ov)));
        } else {
            GlassFx.card(kit, g, x - inf, y - inf, w + 2 * inf, h + 2 * inf, 6, hv, ov, sv, al);
        }
        // white bar of an enabled card
        if (ov > 0.02f) kit.rr(g, x, y + 4, 2, h - 8, 1, Kit.a(kit.select, al * ov));

        int mid = y + (h - 9) / 2;
        int iconCol = Kit.mix(kit.sub, kit.select, 0.4f + 0.6f * ov);
        kit.icon(g, m.icon, x + 7, mid, 9, Kit.a(iconCol, al));

        // right cluster, from the right edge: switch, star, chevron, key chip
        int rx = x + w - 5;
        if (m.hasSwitch()) {
            rx -= 20;
            kit.switchPill(g, rx, y + (h - 10) / 2, ov, al, hover);
        } else {
            rx -= 10;
            kit.icon(g, "gear", rx, mid, 9, Kit.a(kit.sub, al * (0.55f + 0.45f * hv)));
        }
        boolean fav = cfg.favorites.contains(m.favId());
        if (fav || hv > 0.05f) {
            rx -= 11;
            kit.icon(g, "star", rx, mid + 1, 7, Kit.a(fav ? 0xFFFFD54A : kit.sub, al * (fav ? 1f : 0.8f * hv)));
        }
        if (!m.settings.isEmpty() && m.hasSwitch()) {
            rx -= 10;
            kit.chevron(g, rx, mid + 3, Kit.a(Kit.mix(kit.sub, kit.select, Math.max(hv, sv)), al), sheet != m);
        }
        String key = null;
        if (m.bind != null) key = kit.fit(m.bind.getTranslatedKeyMessage().getString(), 30, 0.6f);
        if (key != null) {
            int kw = kit.tw(key, 0.6f) + 6;
            rx -= kw + 3;
            kit.rr(g, rx, y + (h - 9) / 2, kw, 9, 4, Kit.a(0xFFFFFFFF, al * 0.1f));
            kit.textC(g, key, rx + kw / 2, y + (h - 9) / 2 + 1, Kit.a(kit.sub, al), 0.6f, false);
        }
        int nameW = rx - (x + 20) - 3;
        int nameCol = Kit.a(Kit.mix(kit.text, kit.select, ov), al);
        String[] lines = kit.wrap2(m.name(), nameW, 0.85f);
        if (lines[1].isEmpty()) {
            kit.text(g, lines[0], x + 20, y + kit.ty(h, 0.85f), nameCol, 0.85f, false);
        } else {
            int y0 = y + (h - 17) / 2;
            kit.text(g, lines[0], x + 20, y0, nameCol, 0.85f, false);
            kit.text(g, lines[1], x + 20, y0 + 9, nameCol, 0.85f, false);
        }
    }

    // ---------------------------------------------------------------- settings sheet

    private int sheetX() {
        float t = kit.peek("sheet", sheet != null ? 1f : 0f);
        return px + MX + MW - SHEET_W + Math.round((1f - t) * (SHEET_W + 14));
    }

    private int sheetY() {
        return py + 34;
    }

    private int sheetH() {
        return PH - 34 - 6;
    }

    private List<String> wrap(String s, int maxPx, float sc, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String tryLine = cur.length() == 0 ? word : cur + " " + word;
            if (kit.tw(tryLine, sc) <= maxPx || cur.length() == 0) {
                cur = new StringBuilder(tryLine);
            } else {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
                if (lines.size() == maxLines) break;
            }
        }
        if (cur.length() > 0 && lines.size() < maxLines) lines.add(cur.toString());
        return lines;
    }

    private int sheetBodyTop(Module m) {
        int lines = wrap(m.desc(), SHEET_W - 24, 0.72f, 2).size();
        return sheetY() + 34 + lines * 9 + 6;
    }

    private void renderSheet(GuiGraphicsExtractor g, double mx, double my, float vis) {
        float st = kit.an("sheet", sheet != null ? 1f : 0f, 14);
        if (sheet != null) sheetLast = sheet;
        if (st < 0.01f || sheetLast == null) return;
        Module m = sheetLast;
        // dim the card grid behind the panel
        g.fill(px + MX - 6, py + TOP - 2, px + MX + MW + 4, py + PH - 6, Kit.a(0xFF000000, vis * 0.38f * st));
        int x = sheetX(), y = sheetY(), w = SHEET_W, h = sheetH();
        kit.halo(g, x - 12, y - 12, w + 24, h + 24, Kit.a(kit.glow, vis * 0.14f * st));
        kit.glass(g, x, y, w, h, 10, 0.02f, vis, true);
        boolean isOn = on(m);
        kit.icon(g, m.icon, x + 10, y + 9, 12, Kit.a(kit.select, vis));
        kit.text(g, kit.fit(m.name(), w - 90, 1f), x + 28, y + 8, Kit.a(kit.text, vis), 1f, true);
        kit.text(g, t("c8." + m.category), x + 28, y + 19, Kit.a(kit.sub, vis), 0.62f, false);
        int cx = x + w - 20;
        boolean hovClose = Kit.inside(mx, my, cx, y + 7, 14, 14);
        kit.icon(g, "close", cx + 2, y + 9, 10, Kit.a(hovClose ? 0xFFFF7B7B : kit.sub, vis));
        if (m.hasSwitch()) {
            float ov = kit.an("sw:" + m.id, isOn ? 1f : 0f, 14);
            kit.switchPill(g, cx - 30, y + 10, ov, vis, Kit.inside(mx, my, cx - 32, y + 8, 26, 14));
        }
        boolean fav = cfg.favorites.contains(m.favId());
        kit.icon(g, "star", cx - (m.hasSwitch() ? 46 : 18), y + 10, 9, Kit.a(fav ? 0xFFFFD54A : kit.sub, vis * (fav ? 1f : 0.7f)));
        List<String> desc = wrap(m.desc(), w - 24, 0.72f, 2);
        for (int i = 0; i < desc.size(); i++) kit.text(g, desc.get(i), x + 12, y + 31 + i * 9, Kit.a(kit.sub, vis), 0.72f, false);
        int top = sheetBodyTop(m);
        g.fill(x + 10, top - 3, x + w - 10, top - 2, Kit.a(0xFFFFFFFF, vis * 0.08f));
        int bottom = y + h - 6;
        List<Setting> rows = visible(m.settings);
        int total = rowsHeight(rows);
        sheetScroll = Math.max(0, Math.min(Math.max(0, total - (bottom - top)), sheetScroll));
        g.enableScissor(x + 2, top - 1, x + w - 2, bottom);
        renderRows(g, rows, x + 12, top - sheetScroll, w - 24, top, bottom, mx, my, vis);
        g.disableScissor();
        if (total > bottom - top) {
            int th = Math.max(10, (bottom - top) * (bottom - top) / total);
            int ty = top + (int) ((bottom - top - th) * (sheetScroll / (float) (total - (bottom - top))));
            kit.rr(g, x + w - 5, ty, 2, th, 1, Kit.a(0xFFFFFFFF, vis * 0.35f));
        }
        if (rows.isEmpty()) kit.textC(g, t("view.nosettings"), x + w / 2, top + 20, Kit.a(kit.sub, vis), 0.85f, false);
    }

    // ---------------------------------------------------------------- setting rows

    private static List<Setting> visible(List<Setting> all) {
        List<Setting> out = new ArrayList<>(all.size());
        for (Setting s : all) if (s.visible.getAsBoolean()) out.add(s);
        return out;
    }

    private static int rowH(Setting s) {
        return switch (s.kind) {
            case SLIDER -> 27;
            case HEADER -> 20;
            case INFO -> 16;
            case TOGGLE -> 19;
            case THEMES -> 106;
            default -> 21;
        };
    }

    private static int rowsHeight(List<Setting> rows) {
        int h = 0;
        for (Setting s : rows) h += rowH(s);
        return h;
    }

    private String labelOf(Setting s) {
        if (s.label != null) return s.label;
        return t("opt." + s.key);
    }

    private static String valueText(Setting s, float v) {
        return switch (s.fmt) {
            case PERCENT -> Math.round(v * 100f) + "%";
            case TIMES -> String.format(Locale.ROOT, "%.1fx", v);
            case INT -> Integer.toString(Math.round(v));
        };
    }

    private void renderRows(GuiGraphicsExtractor g, List<Setting> rows, int x, int top, int w, int clipTop, int clipBottom,
                            double mx, double my, float vis) {
        int y = top;
        for (Setting s : rows) {
            int h = rowH(s);
            if (y + h >= clipTop && y <= clipBottom) {
                boolean hov = my >= Math.max(y, clipTop) && my < Math.min(y + h, clipBottom) && mx >= x - 6 && mx < x + w + 6;
                renderRow(g, s, x, y, w, h, hov, mx, my, vis);
            }
            y += h;
        }
    }

    private int choiceW(int w) {
        return Math.max(76, Math.min(104, w * 46 / 100));
    }

    private int actionW(Setting s, int w) {
        String label = s.button.isEmpty() ? s.info.get() : s.button;
        return Math.max(46, Math.min(w / 2, kit.tw(label, 0.85f) + 16));
    }

    private void renderRow(GuiGraphicsExtractor g, Setting s, int x, int y, int w, int h, boolean hov, double mx, double my, float vis) {
        String label = s.kind == Kind.HEADER ? (s.label != null ? s.label : t("ui.sec." + s.key)) : labelOf(s);
        switch (s.kind) {
            case HEADER -> {
                if (kit.xmasDecor) {
                    XmasDecor.headingFlake(kit, g, x + 3, y + 12, 2, vis, label.length());
                    x += 9;
                    w -= 9;
                }
                kit.text(g, label.toUpperCase(Locale.ROOT), x, y + 9, Kit.a(kit.xmas != null ? kit.title : kit.sub, vis), 0.68f, false);
                g.fill(x + kit.tw(label.toUpperCase(Locale.ROOT), 0.68f) + 5, y + 12, x + w, y + 13, Kit.a(0xFFFFFFFF, vis * 0.08f));
            }
            case TOGGLE -> {
                float ov = kit.an("t:" + s.key + y, s.getBool.getAsBoolean() ? 1f : 0f, 14);
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - 30, 0.88f), x, y + kit.ty(h - 1, 0.88f), Kit.a(kit.text, vis), 0.88f, false);
                kit.switchPill(g, x + w - 22, y + (h - 10) / 2, ov, vis, hov);
            }
            case SLIDER -> {
                float v = s.getFloat.get();
                float f = (v - s.min) / (s.max - s.min);
                f = Math.max(0f, Math.min(1f, f));
                float fv = kit.an("sl:" + s.key + y, f, 22);
                if (dragSlider == s) fv = f;
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - 40, 0.88f), x, y + 3, Kit.a(kit.text, vis), 0.88f, false);
                String val = valueText(s, v);
                kit.text(g, val, x + w - kit.tw(val, 0.82f), y + 3, Kit.a(kit.select, vis), 0.82f, false);
                int tx = x + 2, tw = w - 4, ty = y + 18;
                kit.rr(g, tx, ty, tw, 3, 1, Kit.a(0xFFFFFFFF, vis * 0.14f));
                int fw = Math.max(2, Math.round(tw * fv));
                kit.rr(g, tx, ty, fw, 3, 1, Kit.a(kit.toggle, vis));
                if (hov || dragSlider == s) kit.halo(g, tx + fw - 8, ty - 7, 16, 16, Kit.a(kit.glow, vis * 0.25f));
                kit.circle(g, tx + fw, ty + 1, 4, Kit.a(0xFF050508, vis));
                kit.circle(g, tx + fw, ty + 1, 3, Kit.a(kit.select, vis));
            }
            case CHOICE -> {
                int bw = choiceW(w);
                int bx = x + w - bw, by = y + 3;
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - bw - 6, 0.88f), x, y + kit.ty(h - 1, 0.88f), Kit.a(kit.text, vis), 0.88f, false);
                boolean hb = Kit.inside(mx, my, bx, by, bw, 14);
                kit.rr(g, bx, by, bw, 14, 6, Kit.a(0xFF050508, vis * 0.85f));
                kit.ro(g, bx, by, bw, 14, 6, Kit.a(hb ? kit.accent : 0x66FFFFFF, vis));
                String cur = t(s.labels[Math.max(0, Math.min(s.labels.length - 1, s.getIndex.getAsInt()))]);
                kit.text(g, kit.fit(cur, bw - 20, 0.85f), bx + 6, by + kit.ty(14, 0.85f), Kit.a(kit.text, vis), 0.85f, false);
                kit.chevron(g, bx + bw - 11, by + 5, Kit.a(kit.sub, vis), true);
            }
            case COLOR -> {
                String hex = s.getHex.get();
                int argb = VisualsConfig.argb(hex, 0xFFFFFFFF);
                int bx = x + w - 36, by = y + 3;
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - 90, 0.88f), x, y + kit.ty(h - 1, 0.88f), Kit.a(kit.text, vis), 0.88f, false);
                String shownHex = "#" + hex.replace("#", "").toUpperCase(Locale.ROOT);
                kit.text(g, kit.fit(shownHex, 52, 0.7f), bx - 4 - Math.min(52, kit.tw(shownHex, 0.7f)), y + kit.ty(h - 1, 0.7f), Kit.a(kit.sub, vis), 0.7f, false);
                kit.rr(g, bx, by, 36, 14, 6, Kit.a(0xFF2A2A30, vis));
                kit.rr(g, bx, by, 36, 14, 6, Kit.a(argb, vis));
                kit.ro(g, bx, by, 36, 14, 6, Kit.a(Kit.inside(mx, my, bx, by, 36, 14) ? 0xFFFFFFFF : 0x88FFFFFF, vis));
            }
            case ACTION -> {
                int bw = actionW(s, w);
                int bx = x + w - bw, by = y + 2;
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - bw - 6, 0.88f), x, y + kit.ty(h - 1, 0.88f), Kit.a(kit.text, vis), 0.88f, false);
                String btn = s.button.isEmpty() ? s.info.get() : s.button;
                kit.button(g, bx, by, bw, 16, btn, Kit.inside(mx, my, bx, by, bw, 16), true, vis);
            }
            case INFO -> {
                kit.text(g, kit.fit(label, w - 60, 0.88f), x, y + kit.ty(h, 0.88f), Kit.a(kit.sub, vis), 0.88f, false);
                String val = s.info.get();
                kit.text(g, kit.fit(val, w - 70, 0.85f), x + w - kit.tw(kit.fit(val, w - 70, 0.85f), 0.85f), y + kit.ty(h, 0.85f), Kit.a(kit.text, vis), 0.85f, false);
            }
            case THEMES -> renderThemes(g, x, y, w, mx, my, vis);
            case ITEM -> {
                if (hov) kit.rr(g, x - 4, y, w + 8, h - 1, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
                kit.text(g, kit.fit(label, w - 80, 0.9f), x, y + kit.ty(h - 1, 0.9f), Kit.a(kit.text, vis), 0.9f, false);
                int bw = 50;
                int bx = x + w - bw - 22, by = y + 2;
                kit.button(g, bx, by, bw, 16, s.button, Kit.inside(mx, my, bx, by, bw, 16), true, vis);
                boolean hd = Kit.inside(mx, my, x + w - 18, by, 18, 16);
                kit.rr(g, x + w - 18, by, 18, 16, 7, Kit.a(hd ? 0xFF5A2428 : 0xFF16161C, vis * 0.9f));
                kit.ro(g, x + w - 18, by, 18, 16, 7, Kit.a(hd ? 0xFFFF7B7B : 0x66FFFFFF, vis));
                kit.icon(g, "trash", x + w - 14, by + 4, 8, Kit.a(hd ? 0xFFFF9B9B : kit.sub, vis));
            }
        }
    }

    /** Handles a tap on a row. Returns true when the row used it. */
    private boolean tapRow(Setting s, int x, int y, int w, int h, double mx, double my) {
        switch (s.kind) {
            case TOGGLE -> {
                s.setBool.accept(!s.getBool.getAsBoolean());
                cfg.save();
                touch();
                return true;
            }
            case CHOICE -> {
                int bw = choiceW(w);
                int bx = x + w - bw, by = y + 3;
                if (!Kit.inside(mx, my, bx - 4, y, bw + 8, h)) return false;
                popup = new Popups.Dropdown(kit, bx, by, bw, 14, s.labels, s.getIndex.getAsInt(), this.height, i -> {
                    s.setIndex.accept(i);
                    cfg.save();
                    pageRows = null;
                });
                return true;
            }
            case COLOR -> {
                popup = new Popups.ColorPopup(kit, labelOf(s), s.getHex.get(), s.alpha, s.setHex);
                return true;
            }
            case ACTION -> {
                int bw = actionW(s, w);
                if (!Kit.inside(mx, my, x + w - bw - 4, y, bw + 8, h)) return false;
                s.run.run();
                cfg.save();
                return true;
            }
            case THEMES -> {
                return tapThemes(x, y, w, mx, my);
            }
            case ITEM -> {
                int bw = 50;
                int bx = x + w - bw - 22;
                if (Kit.inside(mx, my, bx, y + 2, bw, 16)) {
                    s.run.run();
                    return true;
                }
                if (Kit.inside(mx, my, x + w - 18, y + 2, 18, 16)) {
                    s.run2.run();
                    return true;
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    /** Finds the row at the pointer; fills the row's top y into out[0]. */
    private Setting rowAt(List<Setting> rows, int top, double my, int[] out) {
        int y = top;
        for (Setting s : rows) {
            int h = rowH(s);
            if (my >= y && my < y + h) {
                out[0] = y;
                return s;
            }
            y += h;
        }
        return null;
    }

    private void setSliderFromX(Setting s, double mx) {
        double f = (mx - (sliderX + 2)) / Math.max(1.0, sliderW - 4.0);
        f = Math.max(0.0, Math.min(1.0, f));
        float v = s.min + (float) f * (s.max - s.min);
        v = Math.round((v - s.min) / s.step) * s.step + s.min;
        v = Math.max(s.min, Math.min(s.max, v));
        s.setFloat.accept(v);
    }

    // ---------------------------------------------------------------- interface page

    private void invalidatePage() {
        pageRows = null;
        savedThemes = null;
    }

    private List<Setting> pageRows() {
        if (pageRows != null) return pageRows;
        if (nav.equals("xmas")) return pageRows = xmasRows();
        List<Setting> r = new ArrayList<>();
        r.add(Modules.header("colors"));
        UiColors.Slot[] slots = UiColors.Slot.values();
        String[] keys = {"ui_main", "ui_accent", "ui_toggle", "ui_select", "ui_text", "ui_subtext", "ui_glow"};
        for (int i = 0; i < slots.length; i++) {
            UiColors.Slot slot = slots[i];
            Setting s = Modules.color(keys[i], () -> UiColors.get(slot), v -> UiColors.set(slot, v));
            s.alpha = true;
            r.add(s);
        }
        r.add(Modules.choice("theme", VisualsConfig.Theme.values(), () -> cfg.theme, v -> {
            cfg.theme = v;
            UiColors.applyLook(UiColors.LOOKS[v.ordinal()]);
        }, "theme"));
        r.add(Modules.header("look"));
        r.add(Modules.toggle("ui_glowon", () -> cfg.uiGlowOn, v -> cfg.uiGlowOn = v));
        r.add(Modules.slider("menuopacity", 0.4f, 1f, 0.05f, () -> cfg.menuOpacity, v -> cfg.menuOpacity = v, Modules.Fmt.PERCENT));
        r.add(Modules.slider("dim", 0.2f, 0.9f, 0.05f, () -> cfg.backgroundDim, v -> cfg.backgroundDim = v, Modules.Fmt.PERCENT));
        r.add(Modules.slider("scale", 0.75f, 1.5f, 0.05f, () -> cfg.uiScale, v -> cfg.uiScale = v, Modules.Fmt.PERCENT));
        r.add(Modules.choice("uistyle", VisualsConfig.UiStyle.values(), () -> cfg.uiStyle, v -> cfg.uiStyle = v, "uistyle"));
        r.add(Modules.toggle("animations", () -> cfg.uiAnimations, v -> cfg.uiAnimations = v));
        r.add(Modules.toggle("overlay", () -> cfg.menuOverlay, v -> cfg.menuOverlay = v));
        r.add(Modules.toggle("parallax", () -> cfg.uiParallax, v -> cfg.uiParallax = v));
        r.add(Modules.slider("parallaxstr", 0.2f, 1.5f, 0.1f, () -> cfg.uiParallaxStrength, v -> cfg.uiParallaxStrength = v, Modules.Fmt.PERCENT));
        r.add(Modules.toggle("compact", () -> cfg.compactUi, v -> cfg.compactUi = v));
        r.add(Modules.header("themes"));
        r.add(Modules.action("ui_savetheme", t("do.save"), () -> openThemePrompt()));
        if (savedThemes == null) savedThemes = UiColors.themes();
        for (UiColors.Theme th : savedThemes) {
            r.add(Modules.item(th.name(), t("do.apply"), () -> {
                UiColors.apply(th.name());
                invalidatePage();
                toast(String.format(t("ui.applied"), th.name()), false);
            }, () -> {
                popup = new Popups.Confirm(kit, String.format(t("ui.deletetheme"), th.name()), () -> {
                    UiColors.delete(th.name());
                    invalidatePage();
                });
            }));
        }
        r.add(Modules.action("ui_resetcolors", t("do.reset"), () -> {
            VisualsConfig d = new VisualsConfig();
            cfg.uiMain = d.uiMain;
            cfg.uiAccent = d.uiAccent;
            cfg.uiToggle = d.uiToggle;
            cfg.uiSelect = d.uiSelect;
            cfg.uiText = d.uiText;
            cfg.uiSubtext = d.uiSubtext;
            cfg.uiGlow = d.uiGlow;
            cfg.uiGlowOn = d.uiGlowOn;
            cfg.theme = d.theme;
            cfg.save();
        }));
        pageRows = r;
        return r;
    }


    // ---------------------------------------------------------------- Christmas page

    private static final XmasSettings.Theme[] THEME_ORDER = {
        XmasSettings.Theme.OFF, XmasSettings.Theme.CLASSIC, XmasSettings.Theme.FROST,
        XmasSettings.Theme.GOLDEN, XmasSettings.Theme.MIDNIGHT, XmasSettings.Theme.CANDY
    };

    private static Setting xl(Setting s, String key) {
        s.label = XmasText.t("opt." + key);
        return s;
    }

    private static Setting xh(String key) {
        Setting s = Modules.header(key);
        s.label = XmasText.t("sec." + key);
        return s;
    }

    private List<Setting> xmasRows() {
        List<Setting> r = new ArrayList<>();
        r.add(xh("themes"));
        r.add(new Setting(Kind.THEMES, "themes"));
        r.add(xl(Modules.toggle("xdecor", () -> XmasSettings.get().decor, v -> XmasSettings.get().decor = v), "decor"));
        r.add(xl(Modules.toggle("xtrans", () -> XmasSettings.get().transitions, v -> XmasSettings.get().transitions = v), "transitions"));
        r.add(xh("snow"));
        r.add(xl(Modules.toggle("snowon", () -> XmasSettings.get().snowOn, v -> {
            XmasSettings.get().snowOn = v;
            if (v) SnowFx.burst();
        }), "snowon"));
        r.add(xl(Modules.slider("snowcount", 10f, XmasSettings.SNOW_MAX, 10f, () -> (float) XmasSettings.get().snowCount,
            v -> XmasSettings.get().snowCount = Math.round(v), Modules.Fmt.INT), "snowcount"));
        r.add(xl(Modules.slider("snowspeed", 0.3f, 3f, 0.1f, () -> XmasSettings.get().snowSpeed, v -> XmasSettings.get().snowSpeed = v, Modules.Fmt.TIMES), "snowspeed"));
        r.add(xl(Modules.slider("snowsize", 0.5f, 2.5f, 0.1f, () -> XmasSettings.get().snowSize, v -> XmasSettings.get().snowSize = v, Modules.Fmt.TIMES), "snowsize"));
        r.add(xl(Modules.slider("snowalpha", 0.1f, 1f, 0.05f, () -> XmasSettings.get().snowAlpha, v -> XmasSettings.get().snowAlpha = v, Modules.Fmt.PERCENT), "snowalpha"));
        r.add(xl(Modules.color("snowcolor", () -> XmasSettings.get().snowColor, v -> {
            if (VisualsConfig.validColor(v)) XmasSettings.get().snowColor = v.startsWith("#") ? v.substring(1) : v;
        }), "snowcolor"));
        r.add(xl(Modules.slider("snowintensity", 0.2f, 2f, 0.1f, () -> XmasSettings.get().snowIntensity, v -> XmasSettings.get().snowIntensity = v, Modules.Fmt.TIMES), "snowintensity"));
        r.add(xl(Modules.toggle("snowglow", () -> XmasSettings.get().snowGlow, v -> XmasSettings.get().snowGlow = v), "snowglow"));
        r.add(xh("cursor"));
        r.add(xl(Modules.choice("xcursor", XmasSettings.Cursor.values(), () -> XmasSettings.get().cursor, v -> XmasSettings.get().cursor = v, "xcursor"), "cursor"));
        r.add(xl(Modules.slider("cursorsize", 0.6f, 2f, 0.1f, () -> XmasSettings.get().cursorSize, v -> XmasSettings.get().cursorSize = v, Modules.Fmt.TIMES), "cursorsize"));
        r.add(xl(Modules.toggle("cursorcoloron", () -> XmasSettings.get().cursorColorOn, v -> XmasSettings.get().cursorColorOn = v), "cursorcoloron"));
        r.add(xl(Modules.color("cursorcolor", () -> XmasSettings.get().cursorColor, v -> {
            if (VisualsConfig.validColor(v)) XmasSettings.get().cursorColor = v.startsWith("#") ? v.substring(1) : v;
        }), "cursorcolor").when(() -> XmasSettings.get().cursorColorOn));
        r.add(xl(Modules.toggle("cursorglow", () -> XmasSettings.get().cursorGlow, v -> XmasSettings.get().cursorGlow = v), "cursorglow"));
        r.add(xl(Modules.toggle("cursortrail", () -> XmasSettings.get().cursorTrail, v -> XmasSettings.get().cursorTrail = v), "cursortrail"));
        r.add(xh("reset"));
        r.add(xl(Modules.action("xreset", XmasText.t("do.reset"), () -> {
            cfg.xmasGui = new XmasSettings();
            XmasFx.close();
            invalidatePage();
            toast(XmasText.t("reset.done"), false);
        }), "reset"));
        return r;
    }

    private static int themeTileW(int w) {
        return (w - 5 * 6) / 6;
    }

    /** The six theme tiles: each is a small preview window drawn in the colours of the theme. Pointing at one previews it on the whole menu. */
    private void renderThemes(GuiGraphicsExtractor g, int x, int y, int w, double mx, double my, float vis) {
        XmasSettings xs = XmasSettings.get();
        int tw = themeTileW(w), th = 80;
        for (int i = 0; i < THEME_ORDER.length; i++) {
            XmasSettings.Theme id = THEME_ORDER[i];
            XmasThemes.Pal p = XmasThemes.of(id);
            int tx = x + i * (tw + 6), ty = y + 4;
            boolean hov = Kit.inside(mx, my, tx, ty, tw, th + 14);
            boolean sel = xs.theme == id;
            float hv = kit.an("xt:" + i, hov ? 1f : 0f, 16), sv = kit.an("xs:" + i, sel ? 1f : 0f, 14);
            int bg = p != null ? p.main() : 0xFF0A0B10, ac = p != null ? p.accent() : 0xFFE8E8F2;
            int tg = p != null ? p.toggle() : 0xFFF4F4FA, bd = p != null ? p.border() : 0x66FFFFFF;
            int ttl = p != null ? p.title() : 0xFFF5F5F7, glw = p != null ? p.glow() : 0xFF8FA8FF;
            int btn = p != null ? p.btn() : 0xFF16161C;
            float lift = Math.max(sv, hv);
            if (kit.glowOn) kit.halo(g, tx - 5, ty - 5, tw + 10, th + 10, Kit.a(glw, vis * (0.08f + 0.3f * lift)));
            kit.rr(g, tx, ty, tw, th, 7, Kit.a(bg, vis));
            kit.ro(g, tx, ty, tw, th, 7, Kit.a(Kit.mix(bd, kit.select, sv * 0.6f), vis * (0.55f + 0.45f * lift)));
            // mini sidebar with the first item chosen
            kit.rr(g, tx + 3, ty + 3, 16, th - 6, 4, Kit.a(0xFFFFFFFF, vis * 0.07f));
            for (int j = 0; j < 5; j++) {
                kit.rr(g, tx + 5, ty + 7 + j * 7, 12, 4, 2, Kit.a(j == 0 ? ac : 0xFFFFFFFF, vis * (j == 0 ? 0.9f : 0.2f)));
            }
            kit.text(g, "WinVisuals", tx + 22, ty + 5, Kit.a(ttl, vis), 0.5f, false);
            int cw = (tw - 28) / 2;
            kit.rr(g, tx + 22, ty + 16, cw, 15, 3, Kit.a(0xFFFFFFFF, vis * 0.09f));
            kit.rr(g, tx + 24 + cw, ty + 16, cw, 15, 3, Kit.a(0xFFFFFFFF, vis * 0.09f));
            // a switch (on), a slider and a button, as in the real menu
            kit.rr(g, tx + 24, ty + 20, 10, 5, 2, Kit.a(tg, vis));
            kit.circle(g, tx + 31, ty + 22, 2, Kit.a(0xFFFFFFFF, vis));
            kit.rr(g, tx + 26 + cw, ty + 25, cw - 6, 2, 1, Kit.a(0xFFFFFFFF, vis * 0.2f));
            kit.rr(g, tx + 26 + cw, ty + 25, (cw - 6) * 2 / 3, 2, 1, Kit.a(tg, vis));
            kit.circle(g, tx + 26 + cw + (cw - 6) * 2 / 3, ty + 26, 2, Kit.a(p != null ? p.select() : 0xFFFFFFFF, vis));
            kit.rr(g, tx + 22, ty + 36, tw - 28, 11, 4, Kit.a(btn, vis));
            kit.ro(g, tx + 22, ty + 36, tw - 28, 11, 4, Kit.a(bd, vis * 0.8f));
            kit.rr(g, tx + 22, ty + 52, tw - 28, 3, 1, Kit.a(0xFFFFFFFF, vis * 0.16f));
            kit.rr(g, tx + 22, ty + 52, (tw - 28) * (i + 2) / 8, 3, 1, Kit.a(tg, vis));
            if (p != null) {
                XmasDecor.flake(g, tx + tw - 8, ty + 8, 3, Kit.a(p.snow(), vis), 0.55f + 0.45f * (float) Math.sin(kit.now / 700f + i));
                XmasDecor.flake(g, tx + 29, ty + th - 10, 2, Kit.a(p.snow(), vis * 0.8f), 0.6f + 0.4f * (float) Math.sin(kit.now / 900f + i * 2f));
            }
            if (sel) kit.icon(g, "check", tx + tw - 12, ty + th - 12, 8, Kit.a(ac, vis));
            String name = XmasText.t("theme." + (p != null ? p.key() : "off"));
            kit.textC(g, kit.fit(name, tw + 4, 0.72f), tx + tw / 2, ty + th + 4, Kit.a(sel ? kit.select : (hov ? kit.text : kit.sub), vis), 0.72f, false);
            if (hov) XmasThemes.setPreview(p, p == null);
        }
    }

    private boolean tapThemes(int x, int y, int w, double mx, double my) {
        int tw = themeTileW(w);
        for (int i = 0; i < THEME_ORDER.length; i++) {
            int tx = x + i * (tw + 6), ty = y + 4;
            if (!Kit.inside(mx, my, tx, ty, tw, 94)) continue;
            XmasSettings xs = XmasSettings.get();
            xs.theme = THEME_ORDER[i];
            cfg.save();
            XmasThemes.clearPreview();
            toast(String.format(XmasText.t("theme.applied"), XmasText.t("theme." + (xs.theme == XmasSettings.Theme.OFF ? "off" : xs.theme.name().toLowerCase(Locale.ROOT)))), false);
            return true;
        }
        return false;
    }

    private void openThemePrompt() {
        popup = new Popups.Prompt(kit, t("ui.themename"), "", 24, false, null, name -> {
            String saved = UiColors.saveCurrent(name);
            if (saved == null) return "noname";
            invalidatePage();
            toast(String.format(t("ui.saved"), saved), false);
            return null;
        });
    }

    private void renderPage(GuiGraphicsExtractor g, double mx, double my, float vis) {
        int x = viewX(), y = viewY(), w = MW;
        kit.glass(g, x - 2, y - 2, w + 2, VIEW_H + 4, 9, 0.0f, vis * 0.9f, false);
        List<Setting> rows = visible(pageRows());
        int total = rowsHeight(rows);
        pageScroll = Math.max(0, Math.min(Math.max(0, total - (VIEW_H - 8)), pageScroll));
        int top = y + 4;
        boolean inView = Kit.inside(mx, my, x, y, w, VIEW_H) && !(sheet != null);
        g.enableScissor(x, y, x + w - 2, y + VIEW_H);
        renderRows(g, rows, x + 14, top - pageScroll, w - 34, y, y + VIEW_H, inView ? mx : -9999, inView ? my : -9999, vis);
        g.disableScissor();
        if (total > VIEW_H - 8) {
            int th = Math.max(12, (VIEW_H - 8) * (VIEW_H - 8) / total);
            int ty = top + (int) ((VIEW_H - 8 - th) * (pageScroll / (float) (total - (VIEW_H - 8))));
            kit.rr(g, x + w - 8, ty, 2, th, 1, Kit.a(0xFFFFFFFF, vis * 0.35f));
        }
    }

    // ---------------------------------------------------------------- configurations page

    private static final int CFG_LIST_W = 198;

    private int cfgBtnY(int i) {
        return viewY() + 62 + i * 19;
    }

    private String[] cfgButtons() {
        return new String[] {"new", "load", "update", "rename", "duplicate", "delete", "export", "import"};
    }

    private boolean cfgButtonEnabled(String id) {
        return switch (id) {
            case "new", "import" -> true;
            default -> !selectedConfig.isEmpty();
        };
    }

    private void renderConfigs(GuiGraphicsExtractor g, double mx, double my, float vis) {
        int x = viewX(), y = viewY();
        // list
        kit.glass(g, x - 2, y - 2, CFG_LIST_W, VIEW_H + 4, 9, 0.0f, vis * 0.9f, false);
        kit.text(g, t("cfg.saved") + " (" + configs.size() + ")", x + 8, y + 5, Kit.a(kit.sub, vis), 0.72f, false);
        int listTop = y + 18, listBottom = y + VIEW_H - 2;
        int rowH = 25;
        int total = configs.size() * rowH;
        cfgScroll = Math.max(0, Math.min(Math.max(0, total - (listBottom - listTop)), cfgScroll));
        String active = ConfigStore.active();
        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yyyy HH:mm");
        g.enableScissor(x, listTop, x + CFG_LIST_W - 4, listBottom);
        for (int i = 0; i < configs.size(); i++) {
            ConfigStore.Entry e = configs.get(i);
            int ry = listTop + i * rowH - cfgScroll;
            if (ry + rowH < listTop || ry > listBottom) continue;
            boolean sel = e.name().equals(selectedConfig);
            boolean hov = Kit.inside(mx, my, x + 4, ry, CFG_LIST_W - 14, rowH - 3) && my >= listTop && my < listBottom;
            float sv = kit.an("cf:" + e.name(), sel ? 1f : 0f, 14);
            kit.rr(g, x + 4, ry, CFG_LIST_W - 14, rowH - 3, 7, kit.body(0.03f + 0.06f * sv + (hov ? 0.04f : 0f), vis * 0.8f));
            kit.ro(g, x + 4, ry, CFG_LIST_W - 14, rowH - 3, 7, Kit.a(Kit.mix(0x33FFFFFF, kit.accent, sv), vis * (0.6f + 0.4f * sv)));
            boolean act = e.name().equals(active);
            kit.circle(g, x + 13, ry + (rowH - 3) / 2, 3, Kit.a(act ? 0xFF5CF2A0 : 0x44FFFFFF, vis));
            kit.text(g, kit.fit(e.name(), CFG_LIST_W - 70, 0.92f), x + 22, ry + 4, Kit.a(Kit.mix(kit.text, kit.select, sv), vis), 0.92f, false);
            kit.text(g, fmt.format(new Date(e.modified())), x + 22, ry + 14, Kit.a(kit.sub, vis), 0.62f, false);
            if (act) kit.text(g, t("cfg.active"), x + CFG_LIST_W - 14 - kit.tw(t("cfg.active"), 0.66f), ry + 5, Kit.a(0xFF5CF2A0, vis), 0.66f, false);
        }
        g.disableScissor();
        if (configs.isEmpty()) {
            kit.textC(g, t("cfg.empty"), x + CFG_LIST_W / 2 - 2, y + VIEW_H / 2 - 8, Kit.a(kit.sub, vis), 0.85f, false);
        }
        // actions
        int ax = x + CFG_LIST_W + 6, aw = MW - CFG_LIST_W - 6;
        kit.glass(g, ax - 2, y - 2, aw + 2, VIEW_H + 4, 9, 0.0f, vis * 0.9f, false);
        kit.text(g, t("cfg.current"), ax + 8, y + 6, Kit.a(kit.sub, vis), 0.68f, false);
        kit.text(g, kit.fit(active.isEmpty() ? t("cfg.none") : active, aw - 18, 1f), ax + 8, y + 16, Kit.a(kit.select, vis), 1f, true);
        boolean autoOn = ConfigStore.autoSave();
        float av = kit.an("cfgauto", autoOn ? 1f : 0f, 14);
        boolean hovA = Kit.inside(mx, my, ax + 4, y + 32, aw - 8, 20);
        if (hovA) kit.rr(g, ax + 4, y + 32, aw - 8, 20, 5, Kit.a(0xFFFFFFFF, vis * 0.05f));
        kit.text(g, kit.fit(t("cfg.auto"), aw - 46, 0.82f), ax + 8, y + 32 + kit.ty(20, 0.82f), Kit.a(kit.text, vis), 0.82f, false);
        kit.switchPill(g, ax + aw - 30, y + 37, av, vis, hovA);
        String[] ids = cfgButtons();
        for (int i = 0; i < ids.length; i++) {
            int by = cfgBtnY(i);
            boolean en = cfgButtonEnabled(ids[i]);
            kit.button(g, ax + 6, by, aw - 12, 16, t("cfg." + ids[i]), en && Kit.inside(mx, my, ax + 6, by, aw - 12, 16), en, vis);
        }
    }

    private void tapConfigs(double mx, double my) {
        int x = viewX(), y = viewY();
        int ax = x + CFG_LIST_W + 6, aw = MW - CFG_LIST_W - 6;
        if (Kit.inside(mx, my, ax + 4, y + 32, aw - 8, 20)) {
            ConfigStore.setAutoSave(!ConfigStore.autoSave());
            return;
        }
        String[] ids = cfgButtons();
        for (int i = 0; i < ids.length; i++) {
            if (Kit.inside(mx, my, ax + 6, cfgBtnY(i), aw - 12, 16) && cfgButtonEnabled(ids[i])) {
                runConfigAction(ids[i]);
                return;
            }
        }
    }

    private void tapConfigList(double mx, double my) {
        int listTop = viewY() + 18;
        int i = (int) ((my - listTop + cfgScroll) / 25);
        if (i >= 0 && i < configs.size() && Kit.inside(mx, my, viewX() + 4, listTop, CFG_LIST_W - 10, VIEW_H - 20)) {
            selectedConfig = configs.get(i).name();
        }
    }

    private String errText(ConfigStore.StoreException e) {
        return t("cfg.err." + e.key);
    }

    private void runConfigAction(String id) {
        String sel = selectedConfig;
        switch (id) {
            case "new" -> popup = new Popups.Prompt(kit, t("cfg.newtitle"), ConfigStore.uniqueName("Config"), 32, false, null, name -> {
                try {
                    String n = ConfigStore.create(name);
                    refreshConfigs();
                    selectedConfig = n;
                    toast(String.format(t("cfg.ok.saved"), n), false);
                    return null;
                } catch (ConfigStore.StoreException e) {
                    return e.key;
                }
            });
            case "load" -> {
                try {
                    ConfigStore.load(sel);
                    touch();
                    invalidatePage();
                    toast(String.format(t("cfg.ok.loaded"), sel), false);
                } catch (ConfigStore.StoreException e) {
                    toast(errText(e), true);
                }
            }
            case "update" -> {
                try {
                    ConfigStore.update(sel);
                    refreshConfigs();
                    toast(String.format(t("cfg.ok.updated"), sel), false);
                } catch (ConfigStore.StoreException e) {
                    toast(errText(e), true);
                }
            }
            case "rename" -> popup = new Popups.Prompt(kit, t("cfg.renametitle"), sel, 32, false, null, name -> {
                try {
                    String n = ConfigStore.rename(sel, name);
                    refreshConfigs();
                    selectedConfig = n;
                    toast(String.format(t("cfg.ok.renamed"), n), false);
                    return null;
                } catch (ConfigStore.StoreException e) {
                    return e.key;
                }
            });
            case "duplicate" -> {
                try {
                    String n = ConfigStore.duplicate(sel);
                    refreshConfigs();
                    selectedConfig = n;
                    toast(String.format(t("cfg.ok.duplicated"), n), false);
                } catch (ConfigStore.StoreException e) {
                    toast(errText(e), true);
                }
            }
            case "delete" -> popup = new Popups.Confirm(kit, String.format(t("cfg.confirmdelete"), sel), () -> {
                try {
                    ConfigStore.delete(sel);
                    refreshConfigs();
                    selectedConfig = "";
                    toast(String.format(t("cfg.ok.deleted"), sel), false);
                } catch (ConfigStore.StoreException e) {
                    toast(errText(e), true);
                }
            });
            case "export" -> {
                try {
                    Path p = ConfigStore.exportFile(sel);
                    String code = ConfigStore.exportCode(sel);
                    mc().keyboardHandler.setClipboard(code);
                    String rel;
                    try {
                        rel = FabricLoader.getInstance().getGameDir().relativize(p).toString().replace('\\', '/');
                    } catch (RuntimeException ex) {
                        rel = p.toString();
                    }
                    toast(String.format(t("cfg.ok.exported"), rel), false);
                } catch (ConfigStore.StoreException e) {
                    toast(errText(e), true);
                }
            }
            case "import" -> popup = new Popups.Prompt(kit, t("cfg.importtitle"), "", 4000, true, ConfigStore.importable(), src -> {
                try {
                    String n = ConfigStore.importFrom(src);
                    refreshConfigs();
                    selectedConfig = n;
                    toast(String.format(t("cfg.ok.imported"), n), false);
                    return null;
                } catch (ConfigStore.StoreException e) {
                    return e.key;
                }
            });
            default -> { }
        }
    }

    // ---------------------------------------------------------------- toast

    private void renderToast(GuiGraphicsExtractor g, float vis) {
        long left = toastUntil - System.currentTimeMillis();
        if (left <= 0 || toast.isEmpty()) return;
        float al = Math.min(1f, left / 400f) * vis;
        String s = kit.fit(toast, PW - 60, 0.9f);
        int w = kit.tw(s, 0.9f) + 22;
        int x = px + (PW - w) / 2, y = py + PH - 26;
        kit.glass(g, x, y, w, 16, 8, 0.04f, al, false);
        kit.circle(g, x + 8, y + 8, 2, Kit.a(toastErr ? 0xFFFF6B6B : 0xFF5CF2A0, al));
        kit.text(g, s, x + 14, y + kit.ty(16, 0.9f), Kit.a(kit.text, al), 0.9f, false);
    }

    // ================================================================= input

    private Area areaAt(double mx, double my) {
        if (sheet != null && Kit.inside(mx, my, sheetX(), sheetY(), SHEET_W, sheetH())) return Area.SHEET;
        if (sheet != null) return Area.NONE;
        if (nav.equals("configs")) {
            if (Kit.inside(mx, my, viewX(), viewY() + 18, CFG_LIST_W - 4, VIEW_H - 20)) return Area.CFGLIST;
            return Area.NONE;
        }
        if (isPageNav()) return Kit.inside(mx, my, viewX(), viewY(), MW, VIEW_H) ? Area.PAGE : Area.NONE;
        return Kit.inside(mx, my, viewX(), viewY(), gridW() + 4, VIEW_H) ? Area.GRID : Area.NONE;
    }

    private int scrollOf(Area a) {
        return switch (a) {
            case GRID -> gridScroll;
            case SHEET -> sheetScroll;
            case PAGE -> pageScroll;
            case CFGLIST -> cfgScroll;
            default -> 0;
        };
    }

    private void setScroll(Area a, int v) {
        switch (a) {
            case GRID -> gridScroll = Math.max(0, Math.min(maxGridScroll(), v));
            case SHEET -> sheetScroll = Math.max(0, v);
            case PAGE -> pageScroll = Math.max(0, v);
            case CFGLIST -> cfgScroll = Math.max(0, v);
            default -> { }
        }
    }

    private void leaveSearch() {
        searchFocus = false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        if (closing) return true;
        double mx = toX(event.x()), my = toY(event.y());
        if (cfg.uiAnimations && Kit.inside(mx, my, px, py, PW, PH)) GlassFx.ripple(mx, my, kit.select);
        if (popup != null) {
            popup.click(mx, my);
            if (popup.closed) popup = null;
            return true;
        }
        if (tapPad(mx, my)) return true;
        pressArea = Area.NONE;
        moved = false;
        pressX = mx;
        pressY = my;

        int ty = topY();
        if (mc().level != null && Kit.inside(mx, my, closeX() - 60, ty + 1, 18, 18)) {
            padOpen = !padOpen;
            if (!padOpen) releasePad();
            return true;
        }
        if (Kit.inside(mx, my, closeX(), ty + 1, 18, 18)) {
            onClose();
            return true;
        }
        if (Kit.inside(mx, my, closeX() - 20, ty + 1, 18, 18)) {
            selectNav(nav.equals("uipage") ? "all" : "uipage");
            return true;
        }
        if (Kit.inside(mx, my, closeX() - 40, ty + 1, 18, 18)) {
            selectNav(nav.equals("favorites") ? "all" : "favorites");
            return true;
        }
        if (Kit.inside(mx, my, searchX(), ty + 1, 118, 18)) {
            searchFocus = true;
            if (!isGridNav()) selectNav("all");
            return true;
        }
        searchFocus = false;
        int total = NAV_TOP.length + NAV_CLIENT.length;
        for (int i = 0; i < total; i++) {
            if (Kit.inside(mx, my, px + SB_X + 4, navY(i), SB_W - 8, 14)) {
                query = "";
                selectNav(navId(i));
                return true;
            }
        }

        // the settings panel
        if (sheet != null) {
            int x = sheetX(), y = sheetY();
            if (!Kit.inside(mx, my, x, y, SHEET_W, sheetH())) {
                sheet = null;
                return true;
            }
            int cx = x + SHEET_W - 20;
            if (Kit.inside(mx, my, cx, y + 7, 14, 14)) {
                sheet = null;
                return true;
            }
            if (sheet.hasSwitch() && Kit.inside(mx, my, cx - 32, y + 8, 26, 14)) {
                toggleModule(sheet);
                return true;
            }
            int sx = cx - (sheet.hasSwitch() ? 46 : 18);
            if (Kit.inside(mx, my, sx - 2, y + 8, 13, 13)) {
                toggleFav(sheet);
                return true;
            }
            int top = sheetBodyTop(sheet);
            if (my >= top) {
                List<Setting> rows = visible(sheet.settings);
                int[] ry = new int[1];
                Setting s = rowAt(rows, top - sheetScroll, my, ry);
                if (s != null && s.kind == Kind.SLIDER && my >= ry[0] + 12) {
                    dragSlider = s;
                    sliderX = x + 12;
                    sliderW = SHEET_W - 24;
                    setSliderFromX(s, mx);
                    return true;
                }
            }
            pressArea = Area.SHEET;
            pressScroll = sheetScroll;
            return true;
        }

        if (nav.equals("configs")) {
            tapConfigs(mx, my);
            Area a = areaAt(mx, my);
            if (a == Area.CFGLIST) {
                pressArea = a;
                pressScroll = cfgScroll;
            }
            return true;
        }
        if (isPageNav()) {
            List<Setting> rows = visible(pageRows());
            int[] ry = new int[1];
            Setting s = rowAt(rows, viewY() + 4 - pageScroll, my, ry);
            if (s != null && s.kind == Kind.SLIDER && Kit.inside(mx, my, viewX(), viewY(), MW, VIEW_H) && my >= ry[0] + 12) {
                dragSlider = s;
                sliderX = viewX() + 14;
                sliderW = MW - 34;
                setSliderFromX(s, mx);
                return true;
            }
            pressArea = areaAt(mx, my);
            pressScroll = pageScroll;
            return true;
        }
        pressArea = areaAt(mx, my);
        pressScroll = gridScroll;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = toX(event.x()), my = toY(event.y());
        if (popup != null) {
            popup.drag(mx, my);
            return true;
        }
        if (dragSlider != null) {
            setSliderFromX(dragSlider, mx);
            return true;
        }
        if (pressArea != Area.NONE) {
            if (!moved && Math.abs(my - pressY) > SLOP) moved = true;
            if (moved) setScroll(pressArea, pressScroll - (int) (my - pressY));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mx = toX(event.x()), my = toY(event.y());
        if (popup != null) {
            popup.release(mx, my);
            if (popup.closed) popup = null;
            return true;
        }
        if (dragSlider != null) {
            dragSlider = null;
            cfg.save();
            return true;
        }
        if (pressArea != Area.NONE) {
            Area a = pressArea;
            pressArea = Area.NONE;
            if (!moved) tap(a, pressX, pressY);
            return true;
        }
        return super.mouseReleased(event);
    }

    /** A press that did not become a scroll: act on the card or row under it. */
    private void tap(Area a, double mx, double my) {
        switch (a) {
            case GRID -> tapGrid(mx, my);
            case SHEET -> {
                if (sheet == null) return;
                int top = sheetBodyTop(sheet);
                if (my < top) return;
                List<Setting> rows = visible(sheet.settings);
                int[] ry = new int[1];
                Setting s = rowAt(rows, top - sheetScroll, my, ry);
                if (s != null) tapRow(s, sheetX() + 12, ry[0], SHEET_W - 24, rowH(s), mx, my);
            }
            case PAGE -> {
                List<Setting> rows = visible(pageRows());
                int[] ry = new int[1];
                Setting s = rowAt(rows, viewY() + 4 - pageScroll, my, ry);
                if (s != null) tapRow(s, viewX() + 14, ry[0], MW - 34, rowH(s), mx, my);
            }
            case CFGLIST -> tapConfigList(mx, my);
            default -> { }
        }
    }

    private void tapGrid(double mx, double my) {
        int vx = viewX(), vy = viewY();
        for (Cell c : cells()) {
            if (c.m == null) continue;
            int x = vx + c.x, y = vy + c.y - gridScroll;
            if (!Kit.inside(mx, my, x, y, c.w, c.h)) continue;
            Module m = c.m;
            int sw = m.hasSwitch() ? 25 : 15;
            if (m.hasSwitch() && Kit.inside(mx, my, x + c.w - sw, y, sw, c.h)) {
                toggleModule(m);
            } else if (Kit.inside(mx, my, x + c.w - sw - 11, y, 11, c.h) && (cfg.favorites.contains(m.favId()) || Kit.inside(mx, my, x, y, c.w, c.h))) {
                toggleFav(m);
            } else if (m.hasSwitch() && !m.settings.isEmpty() && Kit.inside(mx, my, x + c.w - sw - 21, y, 10, c.h)) {
                openSheet(m);
            } else if (m.hasSwitch()) {
                toggleModule(m);
            } else {
                openSheet(m);
            }
            return;
        }
    }

    private void openSheet(Module m) {
        sheet = m;
        sheetLast = m;
        sheetScroll = 0;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double mx = toX(mouseX), my = toY(mouseY);
        if (popup != null) {
            popup.scroll(mx, my, scrollY);
            return true;
        }
        Area a = areaAt(mx, my);
        if (a == Area.NONE && sheet == null && nav.equals("configs")) a = Area.CFGLIST;
        if (a == Area.NONE && sheet == null) a = isPageNav() ? Area.PAGE : (isGridNav() ? Area.GRID : Area.NONE);
        if (a != Area.NONE) setScroll(a, scrollOf(a) - (int) Math.round(scrollY * 18));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (popup != null) {
            popup.key(event);
            if (popup.closed) popup = null;
            return true;
        }
        if (WinVisuals.openKey().matches(event)) {
            onClose();
            return true;
        }
        if (event.isEscape()) {
            if (searchFocus || !query.isEmpty()) {
                query = "";
                searchFocus = false;
                touch();
                return true;
            }
            if (sheet != null) {
                sheet = null;
                return true;
            }
            onClose();
            return true;
        }
        if (searchFocus) {
            if (event.key() == Keys.BACKSPACE) {
                if (!query.isEmpty()) setQuery(query.substring(0, query.length() - 1));
                return true;
            }
            if (event.key() == Keys.V && event.hasControlDown()) {
                String clip = mc().keyboardHandler.getClipboard();
                if (clip != null) setQuery((query + clip.replace('\n', ' ')).substring(0, Math.min(40, query.length() + clip.length())));
                return true;
            }
            if (event.isConfirmation()) {
                searchFocus = false;
                return true;
            }
        }
        if (cfg.menuOverlay && mc().level != null && !searchFocus && passToGame(event, true)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (cfg.menuOverlay && mc().level != null) passToGame(event, false);
        return super.keyReleased(event);
    }

    /** Walking keys keep working while the menu is open: they are handed to the game as if no screen was shown. */
    private boolean passToGame(KeyEvent event, boolean down) {
        var o = mc().options;
        net.minecraft.client.KeyMapping[] keys = {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint};
        for (net.minecraft.client.KeyMapping k : keys) {
            if (k.matches(event)) {
                net.minecraft.client.KeyMapping.set(com.mojang.blaze3d.platform.InputConstants.getKey(event), down);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (popup != null) {
            popup.typed(event.codepointAsString());
            return true;
        }
        if (searchFocus && query.length() < 40) {
            setQuery(query + event.codepointAsString());
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        if (ConfigStore.autoSave() && !ConfigStore.active().isEmpty()) {
            try {
                ConfigStore.update(ConfigStore.active());
            } catch (ConfigStore.StoreException e) {
                WinVisuals.LOGGER.warn("Could not update the active configuration: {}", e.key);
            }
        }
        cfg.save();
        if (closing) return;
        if (!cfg.uiAnimations || minecraft == null || minecraft.gui.screen() != this) {
            super.onClose();
            return;
        }
        closing = true;
        closeAt = System.currentTimeMillis();
    }

    @Override
    public void tick() {
        applyPad();
        if (closing && System.currentTimeMillis() - closeAt > 170) {
            closing = false;
            super.onClose();
        }
    }

    // ================================================================= public API (also used by the game test)

    private void selectNav(String id) {
        nav = id;
        gridScroll = 0;
        pageScroll = 0;
        cfgScroll = 0;
        sheet = null;
        navChangedAt = System.currentTimeMillis();
        if (isGridNav()) query = query.trim().isEmpty() ? "" : query;
        if (id.equals("configs")) refreshConfigs();
        if (id.equals("uipage") || id.equals("xmas")) invalidatePage();
        touch();
    }

    public void setQuery(String text) {
        query = text == null ? "" : text;
        gridScroll = 0;
        sheet = null;
        if (!isGridNav()) nav = "all";
        navChangedAt = System.currentTimeMillis();
        touch();
    }

    public WinVisualsScreen openTab(String tab) {
        Module m = Modules.find(tab);
        if (m != null) {
            nav = m.category;
            openSheet(m);
            touch();
        }
        return this;
    }

    public static int categoryCount() {
        return Modules.CATEGORIES.length;
    }

    public static int moduleCount() {
        return Modules.all().size();
    }

    /** Opens a category (by number) of the sidebar. */
    /** Shows the walk pad and latches the key with the given index (W, A, S, D, jump, sprint); used by the game test. */
    public void latchPadKey(int i) {
        padOpen = true;
        padOn[i] = !padOn[i];
        if (!padOn[i]) padKey(i).setDown(false);
    }

    public void selectCategory(int index) {
        selectNav(Modules.CATEGORIES[Math.max(0, Math.min(Modules.CATEGORIES.length - 1, index))]);
    }

    public void showNav(String id) {
        selectNav(id);
    }

    public void showFavorites() {
        selectNav("favorites");
    }

    public String openedNav() {
        return nav;
    }

    public void toggleFavorite(String moduleId) {
        Module m = Modules.find(moduleId);
        if (m != null) toggleFav(m);
    }

    public void openModule(String id) {
        Module m = Modules.find(id);
        if (m != null) openSheet(m);
    }

    public String openedModule() {
        return sheet == null ? "" : sheet.id;
    }

    public int shownCount() {
        return modulesShown().size();
    }

    public int scrollOffset() {
        return gridScroll;
    }

    public boolean popupOpen() {
        return popup != null;
    }

    /** Opens the colour palette for one of the interface colours (game test). */
    public void openPalette(int slot) {
        nav = "uipage";
        invalidatePage();
        UiColors.Slot s = UiColors.Slot.values()[Math.max(0, Math.min(UiColors.Slot.values().length - 1, slot))];
        popup = new Popups.ColorPopup(kit, "Test", UiColors.get(s), true, v -> UiColors.set(s, v));
    }

    public void closePopup() {
        popup = null;
    }

    /** Window position of a card's centre in screen pixels (game test). */
    public double[] cardCentre(String id) {
        px = (this.width - PW) / 2;
        py = (this.height - PH) / 2;
        for (Cell c : cells()) {
            if (c.m != null && c.m.id.equals(id)) {
                double x = viewX() + c.x + c.w * 0.4;
                double y = viewY() + c.y - gridScroll + c.h * 0.7;
                return new double[] {(x - width / 2.0) * scale + width / 2.0, (y - height / 2.0) * scale + height / 2.0};
            }
        }
        return null;
    }

    public void refresh() {
        touch();
        invalidatePage();
    }

    /** Called by the colour pickers of other screens. */
    public void flash() {
        touch();
    }
}
