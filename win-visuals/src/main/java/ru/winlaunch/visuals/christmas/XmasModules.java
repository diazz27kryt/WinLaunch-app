package ru.winlaunch.visuals.christmas;

import java.util.ArrayList;
import java.util.List;

/**
 * Registry of the Christmas modules for the menu. The GUI only needs to iterate {@link #ALL}: every entry has an id
 * (the key in {@code VisualsConfig.xmas.fx}), a group, names in English and Russian and the list of its settings.
 * Reading and writing a setting goes through {@link #get(String, String)} / {@link #set(String, String, float)}.
 */
public final class XmasModules {
    private XmasModules() {}

    public static final String ESP = "xmas_esp", HIT = "xmas_hit", AURA = "xmas_aura", COSMETICS = "xmas_cosmetics",
        KILL = "xmas_kill", PARTICLES = "xmas_particles";
    public static final String[] GROUPS = {ESP, HIT, AURA, COSMETICS, KILL, PARTICLES};
    public static final String[] GROUP_NAMES_EN = {"Christmas ESP", "Christmas hits", "Auras", "Christmas cosmetics", "Christmas kills", "Winter particles"};
    public static final String[] GROUP_NAMES_RU = {"Новогодний ESP", "Новогодние удары", "Ауры", "Новогодняя косметика", "Новогодние убийства", "Зимние частицы"};

    /** Setting keys: "on", "color", "size", "speed", "intensity", "opacity", "count", "lifetime", "radius", "rotation", "thickness", "glow". */
    public record Module(String id, String group, String nameEn, String nameRu, String[] settings) {}

    public static final List<Module> ALL = new ArrayList<>();

    private static final String[] ESP_S = {"on", "color", "thickness", "glow", "opacity", "speed", "size"};
    private static final String[] HIT_S = {"on", "color", "count", "size", "speed", "lifetime", "opacity", "intensity"};
    private static final String[] AURA_S = {"on", "color", "radius", "opacity", "rotation", "count", "intensity", "speed"};
    private static final String[] COS_S = {"on", "color", "size", "opacity"};
    private static final String[] KILL_S = {"on", "color", "count", "size", "lifetime", "intensity", "opacity"};
    private static final String[] PART_S = {"on", "color", "size", "speed", "intensity", "opacity"};

    private static void add(String id, String group, String en, String ru, String[] s) {
        ALL.add(new Module(id, group, en, ru, s));
    }

    static {
        add("esp_box", ESP, "Christmas Box", "Новогодний бокс", ESP_S);
        add("esp_snow", ESP, "Snow Outline", "Снежный контур", ESP_S);
        add("esp_frost", ESP, "Frost Glow", "Морозное свечение", ESP_S);
        add("esp_glow", ESP, "Christmas Glow", "Новогодний неон", ESP_S);

        add("hit_snow", HIT, "Snow hit", "Снежный удар", HIT_S);
        add("hit_ice", HIT, "Ice hit", "Ледяной удар", HIT_S);
        add("hit_xmas", HIT, "Christmas hit", "Новогодний удар", HIT_S);
        add("hit_hearts", HIT, "Hearts hit", "Сердечки", HIT_S);
        add("hit_stars", HIT, "Stars hit", "Звёзды", HIT_S);
        add("hit_crystal", HIT, "Crystal hit", "Кристаллы", HIT_S);
        add("hit_confetti", HIT, "Confetti hit", "Конфетти", HIT_S);

        add("aura_frozen", AURA, "Frozen aura", "Ледяная аура", AURA_S);
        add("aura_xmas", AURA, "Christmas aura", "Новогодняя аура", AURA_S);
        add("aura_galaxy", AURA, "Galaxy aura", "Аура галактики", AURA_S);
        add("aura_royal", AURA, "Royal aura", "Королевская аура", AURA_S);
        add("aura_storm", AURA, "Snowstorm aura", "Аура метели", AURA_S);

        add("cos_crown", COSMETICS, "Snow Crown", "Снежная корона", COS_S);
        add("cos_tree", COSMETICS, "Christmas Tree", "Ёлочка", COS_S);
        add("cos_hat", COSMETICS, "Santa Hat", "Шапка Деда Мороза", COS_S);
        add("cos_scarf", COSMETICS, "Scarf", "Шарф", COS_S);
        add("cos_trail", COSMETICS, "Snow Trail", "Снежный след", PART_S);

        add("kill_snow", KILL, "Snow Explosion", "Снежный взрыв", KILL_S);
        add("kill_crystal", KILL, "Crystal Burst", "Взрыв кристаллов", KILL_S);
        add("kill_star", KILL, "Star Explosion", "Взрыв звёзд", KILL_S);
        add("kill_confetti", KILL, "Christmas Confetti", "Новогоднее конфетти", KILL_S);
        add("kill_statue", KILL, "Frozen Statue", "Ледяная статуя", KILL_S);

        add("fx_snowfall", PARTICLES, "Snowfall", "Снегопад", PART_S);
        add("fx_snowflakes", PARTICLES, "Snowflakes", "Снежинки", PART_S);
        add("fx_aurora", PARTICLES, "Aurora", "Северное сияние", PART_S);
        add("fx_frost", PARTICLES, "Frost Screen", "Мороз на экране", PART_S);
        add("fx_fireworks", PARTICLES, "New Year fireworks", "Новогодний салют", PART_S);
        add("fx_magic", PARTICLES, "Magic Particles", "Магические частицы", PART_S);
    }

    public static float get(String id, String key) {
        XmasConfig.Opt o = ru.winlaunch.visuals.VisualsConfig.get().xmas.get(id);
        return switch (key) {
            case "on" -> o.on ? 1f : 0f;
            case "size" -> o.size;
            case "speed" -> o.speed;
            case "intensity" -> o.intensity;
            case "opacity" -> o.opacity;
            case "count" -> o.count;
            case "lifetime" -> o.lifetime;
            case "radius" -> o.radius;
            case "rotation" -> o.rotation;
            case "thickness" -> o.thickness;
            case "glow" -> o.glow;
            default -> 0f;
        };
    }

    /** Sets a numeric setting (or "on" as 0/1), clamps it and saves the config. */
    public static void set(String id, String key, float v) {
        ru.winlaunch.visuals.VisualsConfig cfg = ru.winlaunch.visuals.VisualsConfig.get();
        XmasConfig.Opt o = cfg.xmas.get(id);
        switch (key) {
            case "on" -> o.on = v >= 0.5f;
            case "size" -> o.size = v;
            case "speed" -> o.speed = v;
            case "intensity" -> o.intensity = v;
            case "opacity" -> o.opacity = v;
            case "count" -> o.count = Math.round(v);
            case "lifetime" -> o.lifetime = v;
            case "radius" -> o.radius = v;
            case "rotation" -> o.rotation = v;
            case "thickness" -> o.thickness = v;
            case "glow" -> o.glow = v;
            default -> { return; }
        }
        cfg.xmas.sanitize();
        cfg.save();
    }

    public static String getColor(String id) {
        return ru.winlaunch.visuals.VisualsConfig.get().xmas.get(id).color;
    }

    /** Hex without #, or "" for the default palette. */
    public static void setColor(String id, String hex) {
        ru.winlaunch.visuals.VisualsConfig cfg = ru.winlaunch.visuals.VisualsConfig.get();
        cfg.xmas.get(id).color = hex;
        cfg.xmas.sanitize();
        cfg.save();
    }

    public static void setQuality(int q) {
        ru.winlaunch.visuals.VisualsConfig cfg = ru.winlaunch.visuals.VisualsConfig.get();
        cfg.xmas.quality = q;
        cfg.xmas.sanitize();
        cfg.save();
    }
}
