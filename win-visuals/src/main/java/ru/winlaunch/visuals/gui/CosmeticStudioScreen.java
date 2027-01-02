package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.cosmetic.studio.CosmeticStudio;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Part;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * Cosmetic Studio: elements on the left, the real player model in the middle, settings on the right.
 * The preview goes through the game's own player renderer, so it shows exactly what is drawn in the world.
 */
public class CosmeticStudioScreen extends Screen {
    private static final String[] NAMES = {"Нимб", "Шляпа", "Очки", "Маска", "Крылья", "Плащ", "Спина", "Аура", "Свечение"};
    private static final int PRESETS = NAMES.length;
    private static final String[] MODES = {"Стоит", "Идёт", "Летит"};
    private static final int ROW = 20;

    /** One line of the settings panel. */
    private record Row(String label, Supplier<String> value, Runnable tap, Supplier<Double> get, DoubleConsumer set,
                       double min, double max, Consumer<String> color, Supplier<String> colorNow, boolean on) {}

    private final Screen parent;
    private int tab;
    private float yaw = 200f;
    private boolean autoTurn = true;
    private int mode;
    private double scroll, dragStartY, dragScroll;
    private int drag; // 0 nothing, 1 rotate, 2 slider, 3 scroll or tap
    private boolean moved;
    private Row dragRow;
    private boolean saving, confirmReset;
    private String note = "";
    private long lastFrame;

    public CosmeticStudioScreen(Screen parent) {
        super(Component.literal("Cosmetic Studio"));
        this.parent = parent;
    }

    // ---------------------------------------------------------------- layout

    private int pw() { return Math.min(width - 8, 460); }
    private int ph() { return Math.min(height - 8, 260); }
    private int left() { return (width - pw()) / 2; }
    private int top() { return (height - ph()) / 2; }
    private int railW() { return 66; }
    private int viewW() { return Math.max(90, (pw() - railW()) * 40 / 100); }
    private int viewX() { return left() + railW() + 4; }
    private int setX() { return viewX() + viewW() + 4; }
    private int setW() { return left() + pw() - 4 - setX(); }
    private int bodyY() { return top() + 22; }
    private int bodyH() { return ph() - 26; }
    private int railStep() { return Math.max(14, bodyH() / (NAMES.length + 1)); }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x70000000);
    }

    // ---------------------------------------------------------------- rows

    private static Row toggle(String label, boolean on, Runnable tap) {
        return new Row(label, () -> on ? "Вкл" : "Выкл", tap, null, null, 0, 0, null, null, on);
    }

    private static Row cycle(String label, String value, Runnable tap) {
        return new Row(label, () -> value + "  ›", tap, null, null, 0, 0, null, null, false);
    }

    private static Row button(String label, Runnable tap) {
        return new Row(label, () -> "", tap, null, null, 0, 0, null, null, false);
    }

    private static Row slider(String label, double min, double max, Supplier<Double> get, DoubleConsumer set) {
        return new Row(label, () -> String.format(java.util.Locale.ROOT, "%.2f", get.get()), null, get, set, min, max, null, null, false);
    }

    private static Row color(String label, Supplier<String> get, Consumer<String> set) {
        return new Row(label, () -> get.get().isEmpty() ? "тема" : "#" + get.get(), null, null, null, 0, 0, set, get, false);
    }

    private static <E extends Enum<E>> E next(E v) {
        E[] all = v.getDeclaringClass().getEnumConstants();
        return all[(v.ordinal() + 1) % all.length];
    }

    private static void edit(Runnable r) {
        r.run();
        StudioConfig.changed();
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        if (tab == PRESETS) {
            presetRows(out);
            return out;
        }
        VisualsConfig cfg = VisualsConfig.get();
        Element e = Element.values()[tab];
        Part p = StudioConfig.part(e);
        boolean worn = StudioConfig.worn(e);
        out.add(toggle("Надето", worn, () -> StudioConfig.wear(e, !worn)));
        switch (e) {
            case HALO -> pick(out, "Вид", p, "Кольцо", "Двойное", "Корона", "Сегменты");
            case HAT -> out.add(cycle("Вид", switch (cfg.hatStyle) {
                case CONE -> "Конус";
                case SANTA -> "Санта";
                case PROPELLER -> "Пропеллер";
                case TOP_HAT -> "Цилиндр";
            }, () -> edit(() -> cfg.hatStyle = next(cfg.hatStyle))));
            case GLASSES -> out.add(cycle("Вид", switch (cfg.glasses) {
                case OFF -> "Нет";
                case PIXEL -> "Пиксельные";
                case ROUND -> "Круглые";
                case HEART -> "Сердечки";
            }, () -> edit(() -> {
                cfg.glasses = next(cfg.glasses);
                if (cfg.glasses == VisualsConfig.GlassesStyle.OFF) cfg.glasses = next(cfg.glasses);
            })));
            case WINGS -> {
                pick(out, "Вид", p, "Классика", "Перья", "Энергия", "Кристалл", "Неон");
                String[] anims = {"Взмах", "Плавная", "Трепет", "Покой"};
                out.add(cycle("Анимация", anims[p.anim], () -> edit(() -> p.anim = (p.anim + 1) % anims.length)));
                out.add(toggle("С элитрой", p.flight, () -> edit(() -> p.flight = !p.flight)));
            }
            case CAPE -> {
                out.add(cycle("Основа", cfg.capeDesign == VisualsConfig.CapeDesign.WINVISUALS ? "WinVisuals" : "Цветной",
                    () -> edit(() -> cfg.capeDesign = next(cfg.capeDesign))));
                pick(out, "Узор", p, "Нет", "Полосы", "Треугольники", "Ромбы", "Перелив");
                out.add(toggle("Цветные края", p.edge, () -> edit(() -> p.edge = !p.edge)));
            }
            case BACK -> pick(out, "Вид", p, "Печать", "Кристаллы", "Конструкция", "Эмблема W");
            case AURA -> {
                out.add(cycle("Основа", switch (cfg.auraStyle) {
                    case RINGS -> "Кольца";
                    case ORBIT -> "Орбита";
                    case HELIX -> "Спираль";
                }, () -> edit(() -> cfg.auraStyle = next(cfg.auraStyle))));
                layer(out, "Слой: основа", p, StudioConfig.AURA_BASE);
                layer(out, "Слой: орбиты", p, StudioConfig.AURA_ORBITS);
                layer(out, "Слой: кристаллы", p, StudioConfig.AURA_CRYSTALS);
                layer(out, "Слой: фигуры", p, StudioConfig.AURA_SHAPES);
                layer(out, "Слой: дуги", p, StudioConfig.AURA_ARCS);
            }
            default -> {}
        }
        out.add(color("Цвет", () -> p.color, v -> edit(() -> p.color = v)));
        out.add(color("Цвет 2", () -> p.color2, v -> edit(() -> p.color2 = v)));
        if (e != Element.GLOW) out.add(slider("Размер", 0.5, 1.8, () -> (double) p.size, v -> edit(() -> p.size = (float) v)));
        out.add(slider("Прозрачность", 0.1, 1, () -> (double) p.alpha, v -> edit(() -> p.alpha = (float) v)));
        // Only the controls that change something for this element and style are shown.
        boolean hasGlow = switch (e) {
            case HALO, BACK, AURA, GLOW -> true;
            case WINGS -> p.variant > 0;
            case CAPE -> p.variant > 0 || p.edge;
            case HAT -> cfg.hatStyle == VisualsConfig.HatStyle.CONE;
            default -> false;
        };
        if (hasGlow) out.add(slider("Свечение", 0, 2.5, () -> (double) p.glow, v -> edit(() -> p.glow = (float) v)));
        boolean animated = switch (e) {
            case HALO, WINGS, CAPE, BACK, AURA, GLOW, MASK -> true;
            case HAT -> cfg.hatStyle == VisualsConfig.HatStyle.PROPELLER;
            default -> false;
        };
        if (animated) out.add(slider("Скорость", 0, 3, () -> (double) p.speed, v -> edit(() -> p.speed = (float) v)));
        String extra = switch (e) {
            case HALO -> "Толщина";
            case WINGS -> "Размах";
            case AURA -> "Радиус";
            case GLOW -> "Толщина";
            default -> null;
        };
        if (extra != null) out.add(slider(extra, 0.4, 2, () -> (double) p.extra, v -> edit(() -> p.extra = (float) v)));
        if (e != Element.GLOW) {
            out.add(slider("Вправо/влево", -0.5, 0.5, () -> (double) p.x, v -> edit(() -> p.x = (float) v)));
            out.add(slider("Выше/ниже", -0.5, 0.5, () -> (double) p.y, v -> edit(() -> p.y = (float) v)));
            out.add(slider("От тела", -0.5, 0.5, () -> (double) p.z, v -> edit(() -> p.z = (float) v)));
            out.add(slider("Поворот", -180, 180, () -> (double) p.rot, v -> edit(() -> p.rot = (float) v)));
        }
        out.add(button("Сбросить этот элемент", () -> StudioConfig.reset(e)));
        return out;
    }

    private static void pick(List<Row> out, String label, Part p, String... names) {
        int v = Math.min(p.variant, names.length - 1);
        out.add(cycle(label, names[v], () -> edit(() -> p.variant = (v + 1) % names.length)));
    }

    private static void layer(List<Row> out, String label, Part p, int bit) {
        out.add(toggle(label, (p.layers & bit) != 0, () -> edit(() -> p.layers ^= bit)));
    }

    private void presetRows(List<Row> out) {
        out.add(toggle("Режим сохранения", saving, () -> saving = !saving));
        for (int i = 1; i <= StudioConfig.PRESET_SLOTS; i++) {
            int slot = i;
            String state = StudioConfig.hasPreset(slot) ? (saving ? "перезаписать" : "надеть") : (saving ? "сохранить" : "пусто");
            out.add(cycle("Пресет " + slot, state, () -> {
                if (saving) {
                    StudioConfig.savePreset(slot);
                    saving = false;
                    note = "Пресет " + slot + " сохранён";
                } else if (StudioConfig.loadPreset(slot)) {
                    note = "Пресет " + slot + " надет";
                }
            }));
        }
        out.add(button("Экспорт (в буфер и файл)", () -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(StudioConfig.export());
            note = "Скопировано";
        }));
        out.add(button("Импорт из буфера", () ->
            note = StudioConfig.importText(Minecraft.getInstance().keyboardHandler.getClipboard())
                ? "Настройки загружены" : "В буфере нет настроек"));
        out.add(button(confirmReset ? "Точно сбросить всё?" : "Сбросить все настройки", () -> {
            if (confirmReset) {
                StudioConfig.resetAll();
                note = "Сброшено";
            }
            confirmReset = !confirmReset;
        }));
    }

    // ---------------------------------------------------------------- drawing

    private static void panel(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, Ui.FILL, x, y, w, h, r, color);
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, Ui.STROKE, x, y, w, h, r, color);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int accent = UiColors.argb(UiColors.Slot.ACCENT);
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(0.05f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (autoTurn && drag != 1) yaw += dt * 28f;

        int x = left(), y = top();
        panel(g, x, y, pw(), ph(), 12, 0xE8050507);
        outline(g, x, y, pw(), ph(), 12, 0x40FFFFFF);
        g.drawString(font, "COSMETIC STUDIO", x + 10, y + 8, 0xFFF5F5F7, false);
        if (!note.isEmpty()) g.drawString(font, note, x + 20 + font.width("COSMETIC STUDIO"), y + 8, accent, false);
        g.drawString(font, "✕", x + pw() - 14, y + 8, 0xFFF5F5F7, false);

        int step = railStep();
        for (int i = 0; i <= PRESETS; i++) {
            int ry = bodyY() + i * step;
            boolean sel = i == tab;
            panel(g, x + 4, ry, railW() - 4, step - 2, 6, sel ? Ui.a(accent, 0.45f) : 0x18FFFFFF);
            String label = i == PRESETS ? "Пресеты" : NAMES[i];
            g.drawString(font, label, x + 10, ry + (step - 2 - 8) / 2, sel ? 0xFFFFFFFF : 0xFFB8B8C4, false);
            if (i < PRESETS && StudioConfig.worn(Element.values()[i])) {
                panel(g, x + railW() - 7, ry + (step - 2) / 2 - 2, 4, 4, 2, 0xFF6CE59B);
            }
        }

        preview(g);
        settings(g, accent);
    }

    private void preview(GuiGraphics g) {
        int x = viewX(), y = bodyY(), w = viewW(), h = bodyH() - 18;
        panel(g, x, y, w, h, 10, 0x22FFFFFF);
        outline(g, x, y, w, h, 10, 0x30FFFFFF);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) drawPlayer(g, player, x, y, w, h);
        int half = (w - 4) / 2;
        panel(g, x, y + h + 3, half, 15, 6, 0x22FFFFFF);
        g.drawCenteredString(font, MODES[mode], x + half / 2, y + h + 7, 0xFFF5F5F7);
        panel(g, x + half + 4, y + h + 3, half, 15, 6, autoTurn ? 0x44FFFFFF : 0x22FFFFFF);
        g.drawCenteredString(font, "Вращать", x + half + 4 + half / 2, y + h + 7, 0xFFF5F5F7);
    }

    private <T extends LocalPlayer> void drawPlayer(GuiGraphics g, T player, int x, int y, int w, int h) {
        EntityRenderer<? super T, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        EntityRenderState state = renderer.createRenderState(player, 1f);
        state.lightCoords = 0xF000F0;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180f + yaw;
            living.yRot = 0f;
            living.xRot = 0f;
            if (mode == 1) {
                float age = (System.currentTimeMillis() % 1_000_000L) / 50f;
                living.walkAnimationSpeed = 0.8f;
                living.walkAnimationPos = age * 0.5f;
            } else {
                living.walkAnimationSpeed = 0f;
            }
        }
        CosmeticStudio.flyingPreview = mode == 2 ? state : null;
        float scale = Math.min(h / 3.1f, w / 2.4f);
        g.submitEntityRenderState(state, scale, new Vector3f(0f, 1.05f, 0f), new Quaternionf().rotateZ((float) Math.PI),
            null, x + 2, y + 2, x + w - 2, y + h - 2);
    }

    private void settings(GuiGraphics g, int accent) {
        int x = setX(), y = bodyY(), w = setW(), h = bodyH();
        List<Row> rows = rows();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() * ROW - h)));
        g.enableScissor(x, y, x + w, y + h);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = y + i * ROW - (int) scroll;
            if (ry + ROW < y || ry > y + h) continue;
            panel(g, x, ry, w, ROW - 2, 6, r.on() ? Ui.a(accent, 0.28f) : 0x16FFFFFF);
            String value = r.value().get();
            g.drawString(font, r.label(), x + 6, ry + 5, 0xFFF5F5F7, false);
            g.drawString(font, value, x + w - 6 - font.width(value), ry + 5, 0xFFB8B8C4, false);
            if (r.set() != null) {
                double k = (r.get().get() - r.min()) / (r.max() - r.min());
                g.fill(x + 6, ry + 15, x + w - 6, ry + 16, 0x40FFFFFF);
                g.fill(x + 6, ry + 15, x + 6 + (int) ((w - 12) * k), ry + 16, accent);
                panel(g, x + 4 + (int) ((w - 12) * k), ry + 13, 5, 5, 2, 0xFFFFFFFF);
            }
            if (r.color() != null) {
                String hex = r.colorNow().get();
                if (!hex.isEmpty()) {
                    panel(g, x + w - 14 - font.width(value), ry + 5, 8, 8, 3, 0xFF000000 | VisualsConfig.hex(hex, 0xFFFFFF));
                }
            }
        }
        g.disableScissor();
    }

    // ---------------------------------------------------------------- input

    private Row rowAt(double mx, double my) {
        if (mx < setX() || mx >= setX() + setW() || my < bodyY() || my >= bodyY() + bodyH()) return null;
        int i = (int) ((my - bodyY() + scroll) / ROW);
        List<Row> rows = rows();
        return i >= 0 && i < rows.size() ? rows.get(i) : null;
    }

    private void slide(Row r, double mx) {
        double k = Math.max(0, Math.min(1, (mx - setX() - 6) / (setW() - 12)));
        double v = r.min() + (r.max() - r.min()) * k;
        // Steps of 0.05 (whole degrees for turns), so the neutral value can be hit with a finger.
        v = r.max() > 10 ? Math.round(v / 5) * 5 : Math.round(v * 20) / 20.0;
        r.set().accept(v);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        drag = 0;
        if (Ui.inside(mx, my, left() + pw() - 22, top(), 22, 20)) {
            onClose();
            return true;
        }
        if (Ui.inside(mx, my, left() + 4, bodyY(), railW() - 4, railStep() * (PRESETS + 1))) {
            tab = Math.min(PRESETS, (int) ((my - bodyY()) / railStep()));
            scroll = 0;
            saving = false;
            confirmReset = false;
            note = "";
            return true;
        }
        int vh = bodyH() - 18, half = (viewW() - 4) / 2;
        if (Ui.inside(mx, my, viewX(), bodyY(), viewW(), vh)) {
            drag = 1;
            autoTurn = false;
            return true;
        }
        if (Ui.inside(mx, my, viewX(), bodyY() + vh + 3, half, 15)) {
            mode = (mode + 1) % MODES.length;
            return true;
        }
        if (Ui.inside(mx, my, viewX() + half + 4, bodyY() + vh + 3, half, 15)) {
            autoTurn = !autoTurn;
            return true;
        }
        Row r = rowAt(mx, my);
        if (r == null) return super.mouseClicked(event, doubled);
        dragRow = r;
        dragStartY = my;
        dragScroll = scroll;
        moved = false;
        // A slider is taken by its track (lower half of the row); the rest of the row scrolls.
        boolean onTrack = r.set() != null && (my - bodyY() + scroll) % ROW >= 9;
        drag = onTrack ? 2 : 3;
        if (onTrack) slide(r, mx);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (drag == 1) yaw += (float) dx * 2f;
        else if (drag == 2) slide(dragRow, event.x());
        else if (drag == 3) {
            if (Math.abs(event.y() - dragStartY) > 4) moved = true;
            if (moved) scroll = dragScroll - (event.y() - dragStartY);
        }
        return drag != 0 || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (drag == 3 && !moved) tap(dragRow, event.x());
        drag = 0;
        return super.mouseReleased(event);
    }

    private void tap(Row r, double mx) {
        note = "";
        if (r.color() != null) {
            // Tap on the label side: back to the theme colour. Right side: the palette.
            if (mx < setX() + setW() / 2.0) r.color().accept("");
            else {
                String now = r.colorNow().get();
                minecraft.setScreen(new ColorPickerScreen(this, () -> now.isEmpty() ? "FFFFFF" : now, r.color()));
            }
        } else if (r.tap() != null) {
            r.tap().run();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll -= sy * ROW;
        return true;
    }

    @Override
    public void removed() {
        CosmeticStudio.flyingPreview = null;
        StudioConfig.flush();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // ---------------------------------------------------------------- for the client test

    public void showTab(int index, int previewMode, float turn) {
        tab = index;
        mode = previewMode;
        yaw = turn;
        autoTurn = false;
        scroll = 0;
    }
}
