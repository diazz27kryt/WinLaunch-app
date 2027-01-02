package ru.winlaunch.visuals.cosmetic.studio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import ru.winlaunch.visuals.VisualsConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Settings of Cosmetic Studio, kept apart from winvisuals.json. Which cosmetics are worn (and the old style choices)
 * still live in {@link VisualsConfig}; this file holds the look of each element. With the defaults nothing changes.
 */
public final class StudioConfig {
    public enum Element { HALO, HAT, GLASSES, MASK, WINGS, CAPE, BACK, AURA, GLOW }

    public static final int PRESET_SLOTS = 5;
    public static final String FORMAT = "winvisuals-cosmetics";

    public static final int AURA_BASE = 1, AURA_ORBITS = 2, AURA_CRYSTALS = 4, AURA_SHAPES = 8, AURA_ARCS = 16;

    /** The look of one element. An empty colour follows the theme colour of the mod. */
    public static final class Part {
        public String color = "", color2 = "";
        public float size = 1f, alpha = 1f, glow = 1f, speed = 1f, x, y, z, rot, extra = 1f;
        public int variant, anim, layers = AURA_BASE;
        public boolean on, edge, flight;

        void sanitize() {
            color = validColor(color) ? color : "";
            color2 = validColor(color2) ? color2 : "";
            size = fix(size, 0.5f, 1.8f, 1f);
            alpha = fix(alpha, 0.1f, 1f, 1f);
            glow = fix(glow, 0f, 2.5f, 1f);
            speed = fix(speed, 0f, 3f, 1f);
            x = fix(x, -0.5f, 0.5f, 0f);
            y = fix(y, -0.5f, 0.5f, 0f);
            z = fix(z, -0.5f, 0.5f, 0f);
            rot = fix(rot, -180f, 180f, 0f);
            extra = fix(extra, 0.4f, 2f, 1f);
            variant = Math.max(0, Math.min(variant, 7));
            anim = Math.max(0, Math.min(anim, 3));
            layers &= 31;
        }

        public int rgb(int theme) {
            return color.isEmpty() ? theme : VisualsConfig.hex(color, theme);
        }

        public int rgb2(int fallback) {
            return color2.isEmpty() ? fallback : VisualsConfig.hex(color2, fallback);
        }
    }

    /** A complete outfit: what is worn and how each element looks. Also the export format. */
    public static final class Outfit {
        public String format = FORMAT;
        public Map<String, Part> parts = new LinkedHashMap<>();
        public Map<String, Boolean> worn = new LinkedHashMap<>();
        public String hatStyle, glasses, capeDesign, auraStyle;
    }

    private static final class Data {
        Map<String, Part> parts = new LinkedHashMap<>();
        Map<String, Outfit> presets = new LinkedHashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static long dirtyAt;

    private StudioConfig() {}

    private static boolean validColor(String s) {
        return s != null && s.matches("[0-9a-fA-F]{6}");
    }

    private static float fix(float v, float lo, float hi, float def) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : def;
    }

    public static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals").resolve("cosmetic-studio.json");
    }

    public static Path exportFile() {
        return file().resolveSibling("cosmetic-export.json");
    }

    private static Data data() {
        if (data == null) load();
        return data;
    }

    /** Reads the file; a damaged one is put aside as cosmetic-studio.broken.json and defaults are used. */
    public static void load() {
        data = new Data();
        Path f = file();
        if (!Files.isRegularFile(f)) return;
        try {
            Data read = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class);
            if (read == null || read.parts == null) throw new IllegalStateException("empty");
            if (read.presets == null) read.presets = new LinkedHashMap<>();
            read.parts.values().removeIf(p -> p == null);
            read.parts.values().forEach(Part::sanitize);
            read.presets.values().removeIf(o -> o == null || o.parts == null || o.worn == null);
            data = read;
        } catch (IOException | RuntimeException e) {
            try {
                Files.move(f, f.resolveSibling("cosmetic-studio.broken.json"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // Defaults are used either way.
            }
        }
    }

    public static Part part(Element e) {
        return data().parts.computeIfAbsent(e.name(), k -> new Part());
    }

    /** Call after every change; the file is written shortly after the last one. */
    public static void changed() {
        dirtyAt = System.currentTimeMillis();
    }

    public static void tick() {
        if (dirtyAt != 0 && System.currentTimeMillis() - dirtyAt > 600) flush();
    }

    public static void flush() {
        if (dirtyAt == 0) return;
        dirtyAt = 0;
        write(file(), GSON.toJson(data()));
        VisualsConfig.get().save();
    }

    private static void write(Path f, String text) {
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("WinVisuals: cannot save " + f + ": " + e);
        }
    }

    // ---------------------------------------------------------------- worn, outfits, reset

    public static boolean worn(Element e) {
        VisualsConfig c = VisualsConfig.get();
        return switch (e) {
            case HALO -> c.cosmeticHalo;
            case HAT -> c.cosmeticHat;
            case GLASSES -> c.glasses != VisualsConfig.GlassesStyle.OFF;
            case MASK -> c.cosmeticMask;
            case WINGS -> c.cosmeticWings;
            case CAPE -> c.cosmeticCape;
            case BACK -> part(e).on;
            case AURA -> c.cosmeticAura;
            case GLOW -> c.cosmeticGlow;
        };
    }

    public static void wear(Element e, boolean on) {
        VisualsConfig c = VisualsConfig.get();
        switch (e) {
            case HALO -> c.cosmeticHalo = on;
            case HAT -> c.cosmeticHat = on;
            case GLASSES -> c.glasses = on ? (c.glasses == VisualsConfig.GlassesStyle.OFF ? VisualsConfig.GlassesStyle.PIXEL : c.glasses)
                : VisualsConfig.GlassesStyle.OFF;
            case MASK -> c.cosmeticMask = on;
            case WINGS -> c.cosmeticWings = on;
            case CAPE -> c.cosmeticCape = on;
            case BACK -> part(e).on = on;
            case AURA -> c.cosmeticAura = on;
            case GLOW -> c.cosmeticGlow = on;
        }
        changed();
    }

    private static Outfit snapshot() {
        VisualsConfig c = VisualsConfig.get();
        Outfit o = new Outfit();
        for (Element e : Element.values()) {
            o.parts.put(e.name(), GSON.fromJson(GSON.toJson(part(e)), Part.class));
            o.worn.put(e.name(), worn(e));
        }
        o.hatStyle = c.hatStyle.name();
        o.glasses = c.glasses.name();
        o.capeDesign = c.capeDesign.name();
        o.auraStyle = c.auraStyle.name();
        return o;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        for (E v : type.getEnumConstants()) if (v.name().equals(name)) return v;
        return fallback;
    }

    private static void apply(Outfit o) {
        VisualsConfig c = VisualsConfig.get();
        c.hatStyle = parse(VisualsConfig.HatStyle.class, o.hatStyle, c.hatStyle);
        c.glasses = parse(VisualsConfig.GlassesStyle.class, o.glasses, c.glasses);
        c.capeDesign = parse(VisualsConfig.CapeDesign.class, o.capeDesign, c.capeDesign);
        c.auraStyle = parse(VisualsConfig.AuraStyle.class, o.auraStyle, c.auraStyle);
        for (Element e : Element.values()) {
            Part p = o.parts.get(e.name());
            if (p != null) {
                Part copy = GSON.fromJson(GSON.toJson(p), Part.class);
                copy.sanitize();
                data().parts.put(e.name(), copy);
            }
            wear(e, Boolean.TRUE.equals(o.worn.get(e.name())));
        }
        changed();
    }

    public static boolean hasPreset(int slot) {
        return data().presets.containsKey("slot" + slot);
    }

    public static void savePreset(int slot) {
        data().presets.put("slot" + slot, snapshot());
        changed();
    }

    public static boolean loadPreset(int slot) {
        Outfit o = data().presets.get("slot" + slot);
        if (o == null) return false;
        apply(o);
        return true;
    }

    /** Writes the outfit to cosmetic-export.json and returns the same text for the clipboard. */
    public static String export() {
        String text = GSON.toJson(snapshot());
        write(exportFile(), text);
        return text;
    }

    public static boolean importText(String text) {
        try {
            if (text == null || text.length() > 100_000) return false;
            Outfit o = GSON.fromJson(text, Outfit.class);
            if (o == null || !FORMAT.equals(o.format) || o.parts == null || o.worn == null) return false;
            apply(o);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void reset(Element e) {
        Part fresh = new Part();
        fresh.on = part(e).on;
        data().parts.put(e.name(), fresh);
        changed();
    }

    /** Every look back to default; what is worn from the main menu stays on, the back decoration is taken off. */
    public static void resetAll() {
        data().parts.clear();
        changed();
    }
}
