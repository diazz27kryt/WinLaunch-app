package ru.winlaunch.visuals.christmas;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Settings of the Christmas effects. Stored inside {@code VisualsConfig.xmas}, so it lives in the same JSON file.
 * Every effect is one {@link Opt} looked up by id; a missing entry (old config) is created with the defaults,
 * and everything is OFF by default.
 */
public final class XmasConfig {
    /** 0 = Low, 1 = Balanced, 2 = High. */
    public int quality = 1;
    public Map<String, Opt> fx = new LinkedHashMap<>();

    /** Settings of one effect. Not every effect uses every field. */
    public static final class Opt {
        public boolean on = false;
        /** Hex colour without #, empty = the effect's own default palette. */
        public String color = "";
        public float size = 1f;
        public float speed = 1f;
        public float intensity = 1f;
        public float opacity = 1f;
        public int count = 12;
        public float lifetime = 1f;
        public float radius = 1f;
        public float rotation = 1f;
        public float thickness = 1f;
        public float glow = 1f;

        void sanitize() {
            if (color == null || !color.matches("[0-9a-fA-F]{6}")) color = "";
            size = c(size, 0.3f, 3f);
            speed = c(speed, 0.2f, 3f);
            intensity = c(intensity, 0.1f, 2f);
            opacity = c(opacity, 0.1f, 1f);
            count = Math.max(1, Math.min(count, 60));
            lifetime = c(lifetime, 0.3f, 2.5f);
            radius = c(radius, 0.5f, 2.5f);
            rotation = c(rotation, 0.1f, 4f);
            thickness = c(thickness, 0.5f, 4f);
            glow = c(glow, 0f, 2f);
        }

        /** The chosen colour, or {@code fallback}. */
        public int rgb(int fallback) {
            if (color == null || color.isEmpty()) return fallback;
            try {
                return Integer.parseInt(color, 16);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
    }

    private static float c(float v, float lo, float hi) {
        if (Float.isNaN(v)) return 1f;
        return Math.max(lo, Math.min(v, hi));
    }

    /** The settings of an effect (see {@link XmasModules}); created on first use. */
    public Opt get(String id) {
        if (fx == null) fx = new LinkedHashMap<>();
        return fx.computeIfAbsent(id, k -> new Opt());
    }

    public boolean on(String id) {
        if (fx == null) return false;
        Opt o = fx.get(id);
        return o != null && o.on;
    }

    /** Particle budget factor of the quality mode. */
    public float q() {
        return quality <= 0 ? 0.4f : quality == 1 ? 1f : 1.6f;
    }

    public void sanitize() {
        quality = Math.max(0, Math.min(quality, 2));
        if (fx == null) fx = new LinkedHashMap<>();
        fx.values().removeIf(o -> o == null);
        for (Opt o : fx.values()) o.sanitize();
    }

    /** True when any Christmas effect is switched on; used to skip all work otherwise. */
    public boolean any() {
        if (fx == null) return false;
        for (Opt o : fx.values()) if (o.on) return true;
        return false;
    }
}
