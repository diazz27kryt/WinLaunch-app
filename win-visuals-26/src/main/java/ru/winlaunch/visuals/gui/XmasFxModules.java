package ru.winlaunch.visuals.gui;

import ru.winlaunch.visuals.christmas.XmasModules;

import java.util.List;

import static ru.winlaunch.visuals.gui.Modules.Fmt;
import static ru.winlaunch.visuals.gui.Modules.Module;
import static ru.winlaunch.visuals.gui.Modules.Setting;

/**
 * Cards for the Christmas effects (package {@code christmas}). One card per entry of {@link XmasModules#ALL};
 * every card is off by default and keeps its settings in {@code VisualsConfig.xmas}.
 */
final class XmasFxModules {
    private XmasFxModules() {}

    static void addTo(List<Module> out) {
        for (XmasModules.Module m : XmasModules.ALL) {
            String id = m.id();
            Module card = Modules.mod(id, category(m.group()), icon(m.group()),
                () -> XmasModules.get(id, "on") >= 0.5f, v -> XmasModules.set(id, "on", v ? 1f : 0f));
            for (String key : m.settings()) {
                if (key.equals("on")) continue;
                Setting s = setting(id, key);
                if (s != null) card.settings.add(s);
            }
            card.settings.add(Modules.slider("xfxquality", 0, 2, 1, () -> (float) quality(), v -> XmasModules.setQuality(Math.round(v)), Fmt.INT));
            out.add(card);
        }
    }

    private static int quality() {
        return ru.winlaunch.visuals.VisualsConfig.get().xmas.quality;
    }

    private static String category(String group) {
        return switch (group) {
            case XmasModules.ESP, XmasModules.HIT, XmasModules.KILL -> "combat";
            default -> "render";
        };
    }

    private static String icon(String group) {
        return switch (group) {
            case XmasModules.ESP -> "users";
            case XmasModules.HIT -> "burst";
            case XmasModules.KILL -> "star";
            case XmasModules.AURA -> "ring";
            case XmasModules.COSMETICS -> "sparkle";
            default -> "snowflake";
        };
    }

    private static Setting setting(String id, String key) {
        if (key.equals("color")) {
            return Modules.color("xfxcolor", () -> {
                String h = XmasModules.getColor(id);
                return h == null || h.isEmpty() ? "FFFFFF" : h;
            }, v -> XmasModules.setColor(id, v));
        }
        float min, max, step;
        Fmt fmt;
        switch (key) {
            case "size" -> { min = 0.3f; max = 3f; step = 0.1f; fmt = Fmt.TIMES; }
            case "speed" -> { min = 0.2f; max = 3f; step = 0.1f; fmt = Fmt.TIMES; }
            case "intensity" -> { min = 0.1f; max = 2f; step = 0.05f; fmt = Fmt.PERCENT; }
            case "opacity" -> { min = 0.1f; max = 1f; step = 0.05f; fmt = Fmt.PERCENT; }
            case "count" -> { min = 1f; max = 60f; step = 1f; fmt = Fmt.INT; }
            case "lifetime" -> { min = 0.3f; max = 2.5f; step = 0.1f; fmt = Fmt.TIMES; }
            case "radius" -> { min = 0.5f; max = 2.5f; step = 0.1f; fmt = Fmt.TIMES; }
            case "rotation" -> { min = 0.1f; max = 4f; step = 0.1f; fmt = Fmt.TIMES; }
            case "thickness" -> { min = 0.5f; max = 4f; step = 0.1f; fmt = Fmt.TIMES; }
            case "glow" -> { min = 0f; max = 2f; step = 0.05f; fmt = Fmt.PERCENT; }
            default -> { return null; }
        }
        return Modules.slider("xfx" + key, min, max, step, () -> XmasModules.get(id, key), v -> XmasModules.set(id, key, v), fmt);
    }
}
