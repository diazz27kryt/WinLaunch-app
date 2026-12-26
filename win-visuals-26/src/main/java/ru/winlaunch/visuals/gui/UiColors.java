package ru.winlaunch.visuals.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.WinVisuals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The menu colours (from the settings) and the colour themes the player saved. */
public final class UiColors {
    private UiColors() {}

    /** The colour slots that can be edited, in the order of the interface page. */
    public enum Slot { MAIN, ACCENT, TOGGLE, SELECT, TEXT, SUBTEXT, GLOW }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // ---------------------------------------------------------------- current colours

    public static int argb(Slot s) {
        VisualsConfig c = VisualsConfig.get();
        return switch (s) {
            case MAIN -> VisualsConfig.argb(c.uiMain, 0xFF0A0B10);
            case ACCENT -> VisualsConfig.argb(c.uiAccent, 0xFFE8E8F2);
            case TOGGLE -> VisualsConfig.argb(c.uiToggle, 0xFFF4F4FA);
            case SELECT -> VisualsConfig.argb(c.uiSelect, 0xFFFFFFFF);
            case TEXT -> VisualsConfig.argb(c.uiText, 0xFFF5F5F7);
            case SUBTEXT -> VisualsConfig.argb(c.uiSubtext, 0xFF9A9AA6);
            case GLOW -> VisualsConfig.argb(c.uiGlow, 0xFF8FA8FF);
        };
    }

    public static String get(Slot s) {
        VisualsConfig c = VisualsConfig.get();
        return switch (s) {
            case MAIN -> c.uiMain;
            case ACCENT -> c.uiAccent;
            case TOGGLE -> c.uiToggle;
            case SELECT -> c.uiSelect;
            case TEXT -> c.uiText;
            case SUBTEXT -> c.uiSubtext;
            case GLOW -> c.uiGlow;
        };
    }

    public static void set(Slot s, String hex) {
        if (!VisualsConfig.validColor(hex)) return;
        String v = hex.startsWith("#") ? hex.substring(1) : hex;
        VisualsConfig c = VisualsConfig.get();
        switch (s) {
            case MAIN -> c.uiMain = v;
            case ACCENT -> c.uiAccent = v;
            case TOGGLE -> c.uiToggle = v;
            case SELECT -> c.uiSelect = v;
            case TEXT -> c.uiText = v;
            case SUBTEXT -> c.uiSubtext = v;
            case GLOW -> c.uiGlow = v;
        }
    }

    public static int alpha(int argb, float k) {
        int a = Math.max(0, Math.min(255, (int) ((argb >>> 24) * k)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = (int) (((c1 >>> 24) & 0xFF) * (1 - t) + ((c2 >>> 24) & 0xFF) * t);
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** The ten ready colours of the palette. */
    public static final int[] PRESETS = {
        0xFFFFFF, 0x0A0A0A, 0xFF4B4B, 0x3B7BFF, 0x4FD8FF, 0xA06BFF, 0x4BE08B, 0xFF7AC0, 0xFF9A3D, 0xFFE24A
    };

    /** Ready looks for the menu: accent, glow. */
    public static final String[][] LOOKS = {
        {"mono", "E8E8F2", "8FA8FF"},
        {"violet", "B48CFF", "9B6BFF"},
        {"ocean", "6FD0FF", "2FA8E8"},
        {"sakura", "FF9CC4", "F27BAA"},
        {"emerald", "5CF2C0", "30C98B"},
        {"sunset", "FFB36B", "F28A3C"}
    };

    public static void applyLook(String[] look) {
        VisualsConfig c = VisualsConfig.get();
        c.uiAccent = look[1];
        c.uiToggle = look[1];
        c.uiGlow = look[2];
        c.uiSelect = "FFFFFF";
    }

    // ---------------------------------------------------------------- saved themes

    public record Theme(String name, Map<String, String> colors, float opacity, boolean glow) {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals").resolve("themes.json");
    }

    public static List<Theme> themes() {
        List<Theme> out = new ArrayList<>();
        try {
            if (!Files.isRegularFile(file())) return out;
            JsonElement root = JsonParser.parseString(Files.readString(file()));
            if (!root.isJsonObject()) return out;
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject o = e.getValue().getAsJsonObject();
                Map<String, String> colors = new LinkedHashMap<>();
                for (Slot s : Slot.values()) {
                    String key = s.name().toLowerCase();
                    if (o.has(key) && VisualsConfig.validColor(o.get(key).getAsString())) colors.put(key, o.get(key).getAsString());
                }
                if (colors.size() != Slot.values().length) continue;
                float op = o.has("opacity") ? o.get("opacity").getAsFloat() : 0.9f;
                boolean glow = !o.has("glowon") || o.get("glowon").getAsBoolean();
                out.add(new Theme(e.getKey(), colors, Math.max(0.4f, Math.min(op, 1f)), glow));
            }
        } catch (IOException | RuntimeException e) {
            WinVisuals.LOGGER.warn("Could not read saved colour themes", e);
        }
        return out;
    }

    private static void write(List<Theme> all) {
        JsonObject root = new JsonObject();
        for (Theme t : all) {
            JsonObject o = new JsonObject();
            t.colors().forEach(o::addProperty);
            o.addProperty("opacity", t.opacity());
            o.addProperty("glowon", t.glow());
            root.add(t.name(), o);
        }
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(root));
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not save colour themes", e);
        }
    }

    /** Stores the current menu colours under a name (replacing a theme of the same name). */
    public static String saveCurrent(String raw) {
        String name = ru.winlaunch.visuals.ConfigStore.cleanName(raw);
        if (name.isEmpty()) return null;
        VisualsConfig c = VisualsConfig.get();
        Map<String, String> colors = new LinkedHashMap<>();
        for (Slot s : Slot.values()) colors.put(s.name().toLowerCase(), get(s));
        List<Theme> all = themes();
        all.removeIf(t -> t.name().equals(name));
        all.add(new Theme(name, colors, c.menuOpacity, c.uiGlowOn));
        write(all);
        return name;
    }

    public static boolean apply(String name) {
        for (Theme t : themes()) {
            if (!t.name().equals(name)) continue;
            VisualsConfig c = VisualsConfig.get();
            for (Slot s : Slot.values()) set(s, t.colors().get(s.name().toLowerCase()));
            c.menuOpacity = t.opacity();
            c.uiGlowOn = t.glow();
            c.save();
            return true;
        }
        return false;
    }

    public static boolean delete(String name) {
        List<Theme> all = themes();
        boolean removed = all.removeIf(t -> t.name().equals(name));
        if (removed) write(all);
        return removed;
    }
}
