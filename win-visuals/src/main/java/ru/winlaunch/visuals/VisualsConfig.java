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

    public enum HitStyle { FLASH, RINGS, STARS, SHAPES, ELECTRIC, FIRE, MAGIC, CRIT, RAINBOW, CUBES, AURA, BLOOD }

    public enum TrailType { RAINBOW, FIRE, ELECTRIC, MAGIC, STAR, GRADIENT, PARTICLE, HEART, SMOKE, CRYSTAL, RIBBON, DOUBLE_SPIRAL, TAIL, DASH }

    public enum LandingStyle { CLASSIC, WAVE, UNIT, SMILEY, RUNES }

    public enum EspStyle { BOX, CORNERS, FRAME, GLOW, MARKER, HELIX, ORBIT, SPIRAL, WEB, CIRCLE, LIGHTNING, RUNE, CRYSTALS, AURA }

    public enum TotemStyle { GOLD, PHOENIX, ANGEL, SOULS, CRYSTAL, LIGHTNING, SAKURA, CUSTOM }

    public enum HitSound { OFF, DING, POP, CRIT, CHIME, ARROW, PING, MACE }

    public enum CrosshairStyle { CROSS, T_SHAPE, DOT, CIRCLE, SQUARE }

    public enum OutlineStyle { BOX, CORNERS, FILLED }

    public enum UiStyle { CLASSIC, LIQUID, PRISM }
    public enum Theme { MONO, VIOLET, OCEAN, SAKURA, EMERALD, SUNSET }

    /** Built-in resource pack profiles exposed in the Render category. */
    public enum RenderPack { OFF, PLAYER_FOCUS, PLAYER_BEAUTY }

    /** Lightweight world tint. */
    public enum ColorTemperature { COOL, NEUTRAL, WARM }

    /** Look of the night sky. VANILLA leaves the game sky alone; the rest are drawn by the sky shader (index = ordinal). */
    public enum SkyPreset { VANILLA, BLOOD, STORM, FULLMOON, COSMIC, GALAXY, BLACKHOLE, ANCIENT, AURORA, METEOR, ECLIPSE, CRYSTAL }

    /** Aspect ratio the world picture is stretched from. */
    public enum Stretch {
        OFF(0f), R16_9(16f / 9f), R16_10(16f / 10f), R4_3(4f / 3f), R5_4(5f / 4f);

        public final float ratio;

        Stretch(float ratio) {
            this.ratio = ratio;
        }
    }

    public Stretch stretch = Stretch.OFF;

    public RenderPack renderPack = RenderPack.OFF;
    public ColorTemperature colorTemperature = ColorTemperature.NEUTRAL;
    /** 0.5–1.0; 1.0 leaves the world colours unchanged. */
    public float colorSaturation = 1f;

    /** Where one HUD panel was moved to (offset from its normal place) and how it looks. */
    public static class HudLayout {
        public float x = 0f;
        public float y = 0f;
        public float scale = 1f;
        public float alpha = 1f;
    }

    public boolean totemEffects = false;
    public boolean totemOthers = true;
    public TotemStyle totemStyle = TotemStyle.GOLD;
    public ColorSource totemColorSource = ColorSource.NATURAL;
    public String totemColor = "FFD54A";
    public float totemSize = 1f;
    public float totemCount = 1f;
    public float totemDuration = 1f;
    public boolean totemSound = true;

    public HitSound hitSound = HitSound.OFF;
    public float hitVolume = 0.6f;

    public boolean crosshair = false;
    public CrosshairStyle crosshairStyle = CrosshairStyle.CROSS;
    public ColorSource crosshairColorSource = ColorSource.CUSTOM;
    public String crosshairColor = "FFFFFF";
    public int crosshairSize = 5;
    public int crosshairGap = 2;
    public int crosshairThickness = 1;

    public boolean blockOutline = false;
    public OutlineStyle outlineStyle = OutlineStyle.BOX;
    public enum SwingStyle { VANILLA, SPIN, CHOP, STAB, SWEEP }
    /** Module "hands": place, size and tilt of the held item and the look of its swing. */
    public boolean handView = false;
    /** Module "character": a .glb model from a file instead of the player's own body. */
    public boolean charModel = false;
    public String charFile = "";
    public float charSize = 1f;
    public int charTurn = 0;
    public SwingStyle swingStyle = SwingStyle.VANILLA;
    public int handX = 0, handY = 0, handZ = 0;
    public float handSize = 1f, handTilt = 0f, swingPower = 1f;

    /** Module "mini items": the item in the first person hand is drawn smaller. */
    public boolean miniItems = false;
    public float miniSize = 0.6f;
    public ColorSource outlineColorSource = ColorSource.THEME;
    public String outlineColor = "FFFFFF";
    public float outlineWidth = 1f;

    public boolean cosmeticCape = false;
    public boolean cosmeticMask = false;
    public boolean cosmeticAura = false;

    public Theme theme = Theme.MONO;
    /** Menu colours, RRGGBB or AARRGGBB. Edited in the colour palette of the menu. */
    public String uiMain = "0A0B10";
    public String uiAccent = "E8E8F2";
    public String uiToggle = "F4F4FA";
    public String uiSelect = "FFFFFF";
    public String uiText = "F5F5F7";
    public String uiSubtext = "9A9AA6";
    public String uiGlow = "8FA8FF";
    public boolean uiGlowOn = true;
    public float menuOpacity = 0.9f;
    public java.util.Set<String> favorites = new java.util.LinkedHashSet<>();
    public Map<String, HudLayout> hudLayout = new LinkedHashMap<>();
    /** Colours picked recently in the colour picker, newest first. */
    public java.util.List<String> recentColors = new java.util.ArrayList<>();

    public HudLayout hud(String id) {
        return hudLayout.computeIfAbsent(id, k -> new HudLayout());
    }

    /** True for RRGGBB or AARRGGBB (optionally with #). */
    public static boolean validColor(String v) {
        return v != null && v.matches("#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");
    }

    /** Parses RRGGBB (opaque) or AARRGGBB into an ARGB int. */
    public static int argb(String v, int fallback) {
        if (!validColor(v)) return fallback;
        String h = v.startsWith("#") ? v.substring(1) : v;
        long n = Long.parseLong(h, 16);
        return h.length() == 6 ? (int) (0xFF000000L | n) : (int) n;
    }

    /** The settings as a JSON tree (used by saved configurations). */
    public com.google.gson.JsonElement toTree() {
        return GSON.toJsonTree(this);
    }

    /** Reads a settings tree; null when it is not a valid settings object. Does not touch the live settings. */
    public static VisualsConfig parse(com.google.gson.JsonElement tree) {
        try {
            if (tree == null || !tree.isJsonObject() || tree.getAsJsonObject().size() == 0) return null;
            VisualsConfig other = GSON.fromJson(tree, VisualsConfig.class);
            if (other == null) return null;
            other.sanitize();
            return other;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Replaces every option with the ones from an already validated settings object and saves. */
    public void applyFrom(VisualsConfig other) {
        copyFrom(other);
        sanitize();
        save();
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** Replaces every option with the ones from a saved profile. */
    public boolean loadFrom(String json) {
        VisualsConfig other = GSON.fromJson(json, VisualsConfig.class);
        if (other == null) return false;
        other.sanitize();
        copyFrom(other);
        save();
        return true;
    }

    private void copyFrom(VisualsConfig other) {
        for (Field f : VisualsConfig.class.getDeclaredFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) || Modifier.isFinal(m) || !Modifier.isPublic(m)) continue;
            try {
                f.set(this, f.get(other));
            } catch (IllegalAccessException ignored) {
                // public fields only, cannot happen
            }
        }
    }

    private void sanitizeExtras() {
        if (charFile == null || charFile.contains("/") || charFile.contains("\\") || charFile.startsWith(".")) charFile = "";
        charSize = charSize >= 0.3f ? Math.min(charSize, 2f) : 1f;
        charTurn = Math.floorMod(charTurn, 360);
        if (swingStyle == null) swingStyle = SwingStyle.VANILLA;
        handX = Math.max(-10, Math.min(handX, 10));
        handY = Math.max(-10, Math.min(handY, 10));
        handZ = Math.max(-10, Math.min(handZ, 10));
        handSize = handSize >= 0.4f ? Math.min(handSize, 1.6f) : 1f;
        miniSize = miniSize >= 0.3f ? Math.min(miniSize, 1f) : 0.6f;
        handTilt = handTilt >= -60f ? Math.min(handTilt, 60f) : 0f;
        swingPower = swingPower >= 0.2f ? Math.min(swingPower, 2f) : 1f;
        if (totemStyle == null) totemStyle = TotemStyle.GOLD;
        if (totemColorSource == null) totemColorSource = ColorSource.NATURAL;
        if (hitSound == null) hitSound = HitSound.OFF;
        if (crosshairStyle == null) crosshairStyle = CrosshairStyle.CROSS;
        if (crosshairColorSource == null) crosshairColorSource = ColorSource.CUSTOM;
        if (outlineStyle == null) outlineStyle = OutlineStyle.BOX;
        if (outlineColorSource == null) outlineColorSource = ColorSource.THEME;
        if (theme == null) theme = Theme.MONO;
        if (uiStyle == null) uiStyle = UiStyle.LIQUID;
        if (xmasGui == null) xmasGui = new ru.winlaunch.visuals.gui.XmasSettings();
        xmasGui.sanitize();
        uiParallaxStrength = Math.max(0.2f, Math.min(uiParallaxStrength, 1.5f));
        if (freeLookMode == null) freeLookMode = FreeLookMode.HOLD;
        if (skyPreset == null) skyPreset = SkyPreset.COSMIC;
        if (stretch == null) stretch = Stretch.OFF;
        if (renderPack == null) renderPack = RenderPack.OFF;
        if (colorTemperature == null) colorTemperature = ColorTemperature.NEUTRAL;
        colorSaturation = Math.max(0.5f, Math.min(colorSaturation, 1f));
        motionBlurStrength = Math.max(0.1f, Math.min(motionBlurStrength, 1f));
        if (landingStyle == null) landingStyle = LandingStyle.CLASSIC;
        if (jumpStyle == null) jumpStyle = LandingStyle.CLASSIC;
        jumpSize = Math.max(0.4f, Math.min(jumpSize, 2.5f));
        landingSize = Math.max(0.4f, Math.min(landingSize, 2.5f));
        fogDistance = Math.max(20f, Math.min(fogDistance, 150f));
        fogSoftness = Math.max(0.1f, Math.min(fogSoftness, 0.9f));
        if (!validColor(fogColor)) fogColor = "A9B8D8";
        if (capeDesign == null) capeDesign = CapeDesign.WINVISUALS;
        if (hatStyle == null) hatStyle = HatStyle.CONE;
        if (glasses == null) glasses = GlassesStyle.OFF;
        if (auraStyle == null) auraStyle = AuraStyle.RINGS;
        wallpaperIndex = 0;
        if (!validColor(uiMain)) uiMain = "0A0B10";
        if (!validColor(uiAccent)) uiAccent = "E8E8F2";
        if (!validColor(uiToggle)) uiToggle = "F4F4FA";
        if (!validColor(uiSelect)) uiSelect = "FFFFFF";
        if (!validColor(uiText)) uiText = "F5F5F7";
        if (!validColor(uiSubtext)) uiSubtext = "9A9AA6";
        if (!validColor(uiGlow)) uiGlow = "8FA8FF";
        if (favorites == null) favorites = new java.util.LinkedHashSet<>();
        if (hudLayout == null) hudLayout = new LinkedHashMap<>();
        if (!validColor(globalColor)) globalColor = "FF5CC8";
        if (recentColors == null) recentColors = new java.util.ArrayList<>();
        recentColors.removeIf(c -> c == null || !c.matches("[0-9A-Fa-f]{6}"));
        totemSize = Math.max(0.4f, Math.min(totemSize, 2.5f));
        totemCount = Math.max(0.2f, Math.min(totemCount, 2.5f));
        totemDuration = Math.max(0.4f, Math.min(totemDuration, 2.5f));
        hitVolume = Math.max(0.1f, Math.min(hitVolume, 1f));
        crosshairSize = Math.max(1, Math.min(crosshairSize, 15));
        crosshairGap = Math.max(0, Math.min(crosshairGap, 10));
        crosshairThickness = Math.max(1, Math.min(crosshairThickness, 4));
        outlineWidth = Math.max(0.4f, Math.min(outlineWidth, 4f));
        menuOpacity = Math.max(0.4f, Math.min(menuOpacity, 1f));
        for (HudLayout h : hudLayout.values()) {
            h.scale = Math.max(0.5f, Math.min(h.scale, 2f));
            h.alpha = Math.max(0.2f, Math.min(h.alpha, 1f));
        }
    }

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
    public SkyPreset skyPreset = SkyPreset.COSMIC;


    /** Client-side Night Vision effect: caves and the night look like with a potion. */
    public boolean nightVision = false;
    /** Own fog: colour and the distance (in blocks) at which nothing can be seen any more. */
    public boolean fog = false;
    public float fogDistance = 80f;
    public String fogColor = "A9B8D8";
    /** Take the fog colour from the interface theme. */
    public boolean fogTheme = false;
    /** 0.1 = a sharp wall, 0.9 = a long soft gradient. */
    public float fogSoftness = 0.6f;

    /** Freelook: the camera turns around the player while the player keeps looking and walking straight. */
    public boolean freeLook = true;
    public FreeLookMode freeLookMode = FreeLookMode.HOLD;
    /** Switch to the third-person view while freelook is on, and back afterwards. */
    public boolean freeLookThird = true;

    /** Island at the top centre: name, FPS, Moscow time, battery. */
    public boolean showIsland = true;
    /** The small one-plate watermark (logo, WV, FPS, ping) instead of the two wide pills. */
    public boolean compactWatermark = true;

    // ---- extra HUD (all off by default)
    public boolean nametags = false;
    public boolean nametagHead = true;
    public boolean nametagHealth = true;
    public boolean infoLine = false;
    public boolean infoFps = true;
    public boolean infoCoords = true;
    public boolean infoTime = true;
    public boolean infoPing = true;
    public boolean moduleList = false;
    public boolean notifications = false;

    // ---- one colour for every effect (off by default)
    public boolean globalColorOn = false;
    public String globalColor = "FF5CC8";
    public boolean motionBlur = false;
    public float motionBlurStrength = 0.5f;

    public boolean showHud = true;
    public boolean uiAnimations = true;
    public UiStyle uiStyle = UiStyle.LIQUID;
    public boolean uiParallax = true;
    /** The menu does not blur the world and lets the player keep walking while it is open. */
    public boolean menuOverlay = true;
    /** Christmas look of the menu: themes, snow, cursor (gui/XmasSettings). */
    public ru.winlaunch.visuals.gui.XmasSettings xmasGui = new ru.winlaunch.visuals.gui.XmasSettings();
    public float uiParallaxStrength = 0.7f;
    public boolean compactUi = false;
    /** Wallpapers instead of the vanilla panorama on the main menu of the game. */
    public boolean titleWallpaper = true;
    public int wallpaperIndex = 0;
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
    public float jumpSize = 1f;
    public float landingSize = 1f;
    /** Dropped items lie flat on the ground instead of hovering and spinning. */
    public boolean itemPhysics = false;
    public int jumpParticles = 14;

    /** Cosmetics drawn on the player; visible in third person. */
    public boolean cosmeticHalo = false;
    public boolean cosmeticHat = false;
    public enum CapeDesign { WINVISUALS, COLOR }
    public enum HatStyle { CONE, SANTA, PROPELLER, TOP_HAT }
    public enum GlassesStyle { OFF, PIXEL, ROUND, HEART }
    public enum AuraStyle { RINGS, ORBIT, HELIX }
    public CapeDesign capeDesign = CapeDesign.WINVISUALS;
    public HatStyle hatStyle = HatStyle.CONE;
    public GlassesStyle glasses = GlassesStyle.OFF;
    public AuraStyle auraStyle = AuraStyle.RINGS;
    public boolean cosmeticGlow = false;
    public boolean cosmeticWings = false;

    public boolean landingEffects = true;
    public LandingStyle landingStyle = LandingStyle.CLASSIC;
    /** Mark left where a jump starts; the same styles as the landing marks. */
    public LandingStyle jumpStyle = LandingStyle.CLASSIC;
    public int landingParticles = 18;

    public enum KillMode {
        SHAHED, FREEZE, SINGULARITY, DUEL, EXPLOSION,
        LIGHTNING, FIREWORK, SOUL, HEART, RAINBOW, CRYSTAL, SNOW, STAR, ELECTRIC, PORTAL, CUSTOM, PITBIKE, UFO, ANVIL, DRAGON,
        SHOCKWAVE, BURN, PRISON, KNEEL, KNOCKOUT, THROW, TELEKINESIS
    }

    /** OFF = no limits, AUTO = lowers the mod's cost when FPS drops, MAX = lightest sky and fewest particles. */
    public enum PerfMode { OFF, AUTO, MAX }

    /** How the freelook key works: held down, or pressed once to switch it on and again to switch it off. */
    public enum FreeLookMode { HOLD, TOGGLE }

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

    public boolean waypoints = true;
    public boolean wpDistance = true;
    public boolean wpBeam = true;
    public boolean wpScreenshot = true;
    public float wpSize = 1.0f;
    /** Points farther than this many blocks are hidden; 0 means no limit. */
    public int wpMaxDist = 0;
    public String wpNewColor = "9B6BFF";

    /** Optional HUD panels, all off by default (some servers restrict them). */
    public boolean armorHud = false;
    public boolean potionHud = false;
    public boolean keystrokes = false;
    public boolean combatHud = false;
    public boolean itemHud = false;
    public boolean damageIndicator = false;

    /** Animated effect where an entity you hit has died. */
    public boolean killEffects = true;

    /** Christmas effects (everything off by default); see the christmas package. */
    public ru.winlaunch.visuals.christmas.XmasConfig xmas = new ru.winlaunch.visuals.christmas.XmasConfig();
    public KillMode killMode = KillMode.EXPLOSION;
    public boolean killSound = true;
    /** Only play the kill effect for players, not for mobs. */
    public boolean killOnlyPlayers = false;
    /** Use the particle colour from the menu instead of the natural colours of each effect. */
    public boolean killThemeColor = false;
    /** Per-effect settings (key = KillMode name). An enabled effect is played on a kill; with several, one at random. */
    public Map<String, KillSettings> killFx = new LinkedHashMap<>();
    /** The effect currently shown in the menu. */
    /** The effect picked in the menu. */
    public KillMode killEdit = KillMode.EXPLOSION;
    /** When on, a random one of the effects marked for it plays instead of the picked one. */
    public boolean killRandom = false;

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
        sanitizeExtras();
        if (xmas == null) xmas = new ru.winlaunch.visuals.christmas.XmasConfig();
        xmas.sanitize();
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
        wpSize = Math.max(0.6f, Math.min(wpSize, 2f));
        wpMaxDist = Math.max(0, Math.min(wpMaxDist, 5000));
        if (wpNewColor == null || !wpNewColor.matches("(?i)#?[0-9a-f]{6}")) wpNewColor = "9B6BFF";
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
        copyFrom(new VisualsConfig());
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
