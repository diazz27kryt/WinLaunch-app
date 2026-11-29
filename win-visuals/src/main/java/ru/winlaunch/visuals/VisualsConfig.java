package ru.winlaunch.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Config stored in .minecraft/config/winvisuals.json. Edit it and restart, or toggle with the keybind. */
public class VisualsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("winvisuals.json");

    public enum ColorMode { RAINBOW, SOLID, PULSE, GRADIENT, PRESET }

    /** Named colour palettes used by the PRESET colour mode. */
    public enum Preset { AURORA, FIRE, ICE, NEON, SUNSET, SAKURA, MONO }

    /** Where an effect takes its colour from: its own natural colours, the global palette or one fixed colour. */
    public enum ColorSource { NATURAL, THEME, CUSTOM }

    /** Sprite used for the decorative particles of the generic effects. */
    public enum DecorShape { MIXED, STAR, HEART, SPARKLE, CROSS, CRYSTAL, SNOWFLAKE, FLAME }

    public enum HitStyle { FLASH, RINGS, STARS, SHAPES, ELECTRIC, FIRE, MAGIC, CRIT, RAINBOW }

    public enum TrailType { RAINBOW, FIRE, ELECTRIC, MAGIC, STAR, GRADIENT, PARTICLE, HEART, SMOKE, CRYSTAL }

    public enum EspStyle { BOX, CORNERS, FRAME, GLOW, MARKER }

    /** Settings of one kill effect. */
    public static class KillSettings {
        public boolean enabled = false;
        public ColorSource source = ColorSource.NATURAL;
        public String color = "FFFFFF";
        public float size = 1f;
        public float count = 1f;
        public float duration = 1f;
        /** Only used by the CUSTOM kill effect: sprite name (DecorShape) and pattern (BURST, RING, SPIRAL, FOUNTAIN). */
        public String shape = "STAR";
        public String pattern = "BURST";
    }

    public boolean enabled = true;

    // Sky and menu options exposed by the WinVisuals interface.
    public boolean auroraSky = true;
    public boolean skyStars = true;
    public boolean skyNebula = true;
    public boolean skyFog = false;
    public float skyIntensity = 1.0f;


    /** Client-side Night Vision effect: caves and the night look like with a potion. */
    public boolean nightVision = false;

    /** Island at the top centre: name, FPS, Moscow time, battery. */
    public boolean showIsland = true;

    public boolean showHud = true;
    public boolean uiAnimations = true;
    public boolean compactUi = false;
    public float uiScale = 1.0f;
    public boolean reducedParticles = false;
    public float backgroundDim = 0.55f;
    /** Also show effects for other players, not only for you. */
    public boolean showOthers = false;

    public ColorMode colorMode = ColorMode.SOLID;
    /** Used by SOLID and PULSE modes, hex RRGGBB. */
    public String color = "FF8FB8";
    /** Rainbow / pulse speed. */
    public float colorSpeed = 1.0f;
    public float particleSize = 1.0f;
    /** Second colour of the GRADIENT mode, hex RRGGBB. */
    public String color2 = "6FB8FF";
    public Preset preset = Preset.AURORA;
    public DecorShape decorShape = DecorShape.MIXED;
    /** Global multipliers for every particle effect of the mod. */
    public float particleSpeed = 1.0f;
    public float particleLifetime = 1.0f;
    public float particleDensity = 1.0f;
    /** Master intensity of all effects: scales how many particles each effect creates. */
    public float effectIntensity = 1.0f;
    /** Effects farther than this from the camera are not created, in blocks. */
    public int effectDistance = 48;
    /** Hard cap of the particles of this mod alive at the same time. */
    public int maxParticles = 300;

    public boolean trails = true;
    /** Particles per tick while moving. */
    public int trailDensity = 2;
    /** Only show the trail while sprinting. */
    public boolean trailOnlySprint = false;
    /** Also show the trail while flying with elytra. */
    public boolean trailElytra = true;
    /** Which trails are drawn (key = TrailType name). All enabled trails are drawn together. */
    public Map<String, Boolean> trailTypes = defaultTrails();
    public ColorSource trailColorSource = ColorSource.NATURAL;
    public String trailColor = "FFFFFF";
    /** Multipliers: how long the trail lives, how fast it fades and how big its particles are. */
    public float trailLength = 1.0f;
    public float trailFade = 1.0f;
    public float trailSize = 1.0f;

    public boolean hitEffects = true;
    public int hitParticles = 18;
    /** Which hit styles are played (key = HitStyle name). */
    public Map<String, Boolean> hitStyles = defaultHits();
    public ColorSource hitColorSource = ColorSource.THEME;
    public String hitColor = "FFFFFF";
    public float hitSize = 1.0f;
    public float hitDuration = 1.0f;

    public boolean jumpEffects = true;
    public int jumpParticles = 14;

    /** Cosmetics drawn on the player; visible in third person. */
    public boolean cosmeticHalo = false;
    public boolean cosmeticHat = false;
    public boolean cosmeticWings = false;

    public boolean landingEffects = true;
    public int landingParticles = 18;

    public enum KillMode {
        SHAHED, FREEZE, SINGULARITY, DUEL, EXPLOSION,
        LIGHTNING, FIREWORK, SOUL, HEART, RAINBOW, CRYSTAL, SNOW, STAR, ELECTRIC, PORTAL, CUSTOM, PITBIKE
    }

    /** OFF = no limits, AUTO = lowers the mod's cost when FPS drops, MAX = lightest sky and fewest particles. */
    public enum PerfMode { OFF, AUTO, MAX }

    public PerfMode perfMode = PerfMode.AUTO;
    /** FPS the adaptive control tries to hold. */
    public int targetFps = 60;
    /** Apply a light graphics profile (render distance etc.) once. */
    public boolean tuneGameSettings = true;
    /** Version of the graphics profile that was already applied; 0 = not yet. */
    public int perfProfileApplied = 0;
    /** Small FPS and quality-level label on the screen. */
    public boolean showFps = false;

    /** Glowing marker and a health card for the current target. Off by default (fair-play pack). */
    public boolean targetEsp = false;
    public boolean targetHud = false;
    public EspStyle espStyle = EspStyle.CORNERS;
    public ColorSource espColorSource = ColorSource.THEME;
    public String espColor = "FFFFFF";
    public float espThickness = 1.0f;
    public float espAlpha = 0.85f;
    public float espSize = 1.0f;

    /** Optional HUD panels, all off by default (some servers restrict them). */
    public boolean armorHud = false;
    public boolean potionHud = false;
    public boolean keystrokes = false;
    public boolean combatHud = false;
    public boolean itemHud = false;
    public boolean damageIndicator = false;

    /** Animated effect where an entity you hit has died. */
    public boolean killEffects = true;
    public KillMode killMode = KillMode.EXPLOSION;
    public boolean killSound = true;
    /** Only play the kill effect for players, not for mobs. */
    public boolean killOnlyPlayers = false;
    /** Use the particle colour from the menu instead of the natural colours of each effect. */
    public boolean killThemeColor = false;
    /** Per-effect settings (key = KillMode name). An enabled effect is played on a kill; with several, one at random. */
    public Map<String, KillSettings> killFx = new LinkedHashMap<>();
    /** The effect currently shown in the menu. */
    public KillMode killEdit = KillMode.EXPLOSION;

    private static VisualsConfig instance;

    public static VisualsConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static VisualsConfig load() {
        try {
            if (Files.exists(FILE)) {
                VisualsConfig cfg = GSON.fromJson(Files.readString(FILE), VisualsConfig.class);
                if (cfg != null) {
                    cfg.sanitize();
                    cfg.save();
                    return cfg;
                }
            }
        } catch (Exception e) {
            WinVisuals.LOGGER.warn("Could not read winvisuals.json, using defaults", e);
        }
        VisualsConfig cfg = new VisualsConfig();
        cfg.applyDeviceDefaults();
        cfg.sanitize();
        cfg.save();
        return cfg;
    }

    /** True when the game runs inside the WinLaunch / Zalith launcher on Android. */
    public static boolean isAndroid() {
        return System.getenv("POJAV_RENDERER") != null
            || System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("android");
    }

    private static Map<String, Boolean> defaultTrails() {
        Map<String, Boolean> m = new LinkedHashMap<>();
        for (TrailType t : TrailType.values()) m.put(t.name(), t == TrailType.PARTICLE);
        return m;
    }

    private static Map<String, Boolean> defaultHits() {
        Map<String, Boolean> m = new LinkedHashMap<>();
        for (HitStyle h : HitStyle.values()) m.put(h.name(), h == HitStyle.STARS);
        return m;
    }

    public boolean trailOn(TrailType t) {
        return Boolean.TRUE.equals(trailTypes.get(t.name()));
    }

    public boolean hitOn(HitStyle h) {
        return Boolean.TRUE.equals(hitStyles.get(h.name()));
    }

    /** Settings of a kill effect (created on demand). */
    public KillSettings kill(KillMode mode) {
        return killFx.computeIfAbsent(mode.name(), k -> new KillSettings());
    }

    /** Kill effects that are switched on. */
    public java.util.List<KillMode> enabledKills() {
        java.util.List<KillMode> out = new java.util.ArrayList<>();
        for (KillMode m : KillMode.values()) {
            KillSettings ks = killFx.get(m.name());
            if (ks != null && ks.enabled) out.add(m);
        }
        return out;
    }

    private void sanitize() {
        if (colorMode == null) colorMode = ColorMode.RAINBOW;
        if (killMode == null) killMode = KillMode.EXPLOSION;
        if (perfMode == null) perfMode = PerfMode.AUTO;
        if (preset == null) preset = Preset.AURORA;
        if (decorShape == null) decorShape = DecorShape.MIXED;
        if (hitColorSource == null) hitColorSource = ColorSource.THEME;
        if (trailColorSource == null) trailColorSource = ColorSource.NATURAL;
        if (espColorSource == null) espColorSource = ColorSource.THEME;
        if (espStyle == null) espStyle = EspStyle.CORNERS;
        if (killEdit == null) killEdit = KillMode.EXPLOSION;
        if (trailTypes == null) trailTypes = defaultTrails();
        if (hitStyles == null) hitStyles = defaultHits();
        for (TrailType t : TrailType.values()) trailTypes.putIfAbsent(t.name(), false);
        for (HitStyle h : HitStyle.values()) hitStyles.putIfAbsent(h.name(), false);
        if (killFx == null) killFx = new LinkedHashMap<>();
        boolean fresh = killFx.isEmpty();
        for (KillMode m : KillMode.values()) {
            KillSettings ks = kill(m);
            if (ks.source == null) ks.source = ColorSource.NATURAL;
            if (ks.color == null || !ks.color.matches("(?i)#?[0-9a-f]{6}")) ks.color = "FFFFFF";
            if (ks.shape == null) ks.shape = "STAR";
            if (ks.pattern == null) ks.pattern = "BURST";
            ks.size = Math.max(0.3f, Math.min(ks.size, 3f));
            ks.count = Math.max(0.2f, Math.min(ks.count, 3f));
            ks.duration = Math.max(0.4f, Math.min(ks.duration, 3f));
        }
        if (fresh) {
            // First start with per-effect settings: keep the effect the player had selected before.
            KillMode keep = killMode == null ? KillMode.EXPLOSION : killMode;
            KillSettings ks = kill(keep);
            ks.enabled = true;
            if (killThemeColor) ks.source = ColorSource.THEME;
        }
        if (color2 == null || !color2.matches("(?i)#?[0-9a-f]{6}")) color2 = "6FB8FF";
        if (hitColor == null || !hitColor.matches("(?i)#?[0-9a-f]{6}")) hitColor = "FFFFFF";
        if (trailColor == null || !trailColor.matches("(?i)#?[0-9a-f]{6}")) trailColor = "FFFFFF";
        if (espColor == null || !espColor.matches("(?i)#?[0-9a-f]{6}")) espColor = "FFFFFF";
        particleSpeed = Math.max(0.3f, Math.min(particleSpeed, 3f));
        particleLifetime = Math.max(0.4f, Math.min(particleLifetime, 3f));
        particleDensity = Math.max(0.25f, Math.min(particleDensity, 3f));
        effectIntensity = Math.max(0.2f, Math.min(effectIntensity, 2f));
        effectDistance = Math.max(16, Math.min(effectDistance, 96));
        maxParticles = Math.max(40, Math.min(maxParticles, 1000));
        hitSize = Math.max(0.4f, Math.min(hitSize, 3f));
        hitDuration = Math.max(0.4f, Math.min(hitDuration, 3f));
        trailLength = Math.max(0.3f, Math.min(trailLength, 3f));
        trailFade = Math.max(0.4f, Math.min(trailFade, 3f));
        trailSize = Math.max(0.3f, Math.min(trailSize, 3f));
        espThickness = Math.max(0.4f, Math.min(espThickness, 4f));
        espAlpha = Math.max(0.15f, Math.min(espAlpha, 1f));
        espSize = Math.max(0.8f, Math.min(espSize, 1.6f));
        targetFps = Math.max(20, Math.min(targetFps, 240));
        if (color == null || !color.matches("(?i)#?[0-9a-f]{6}")) color = "55AAFF";
        trailDensity = Math.max(0, Math.min(trailDensity, 10));
        hitParticles = Math.max(0, Math.min(hitParticles, 80));
        jumpParticles = Math.max(0, Math.min(jumpParticles, 60));
        landingParticles = Math.max(0, Math.min(landingParticles, 60));
        colorSpeed = Math.max(0.05f, Math.min(colorSpeed, 10f));
        particleSize = Math.max(0.3f, Math.min(particleSize, 3f));
        skyIntensity = Math.max(0.1f, Math.min(skyIntensity, 2f));
        uiScale = Math.max(0.75f, Math.min(uiScale, 1.5f));
        backgroundDim = Math.max(0.2f, Math.min(backgroundDim, 0.9f));
    }

    /** Restores every option to its default value (the file is rewritten by the next save). */
    public void resetToDefaults() {
        VisualsConfig defaults = new VisualsConfig();
        for (Field f : VisualsConfig.class.getDeclaredFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) || Modifier.isFinal(m) || !Modifier.isPublic(m)) continue;
            try {
                f.set(this, f.get(defaults));
            } catch (IllegalAccessException ignored) {
                // public fields only, cannot happen
            }
        }
        applyDeviceDefaults();
        sanitize();
    }

    /** Phones and tablets: fewer and closer particles by default. */
    private void applyDeviceDefaults() {
        if (!isAndroid()) return;
        effectIntensity = 0.6f;
        maxParticles = 160;
        effectDistance = 32;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not save winvisuals.json", e);
        }
    }

    /** RGB of the configured solid colour. */
    public int solidRgb() {
        return hex(color, 0xFFFFFF);
    }

    /** Parses RRGGBB (optionally with #); returns the fallback for anything else. */
    public static int hex(String value, int fallback) {
        try {
            String h = value.startsWith("#") ? value.substring(1) : value;
            return Integer.parseInt(h, 16) & 0xFFFFFF;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
