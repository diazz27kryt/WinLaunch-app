package ru.winlaunch.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Config stored in .minecraft/config/winvisuals.json. Edit it and restart, or toggle with the keybind. */
public class VisualsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("winvisuals.json");

    public enum ColorMode { RAINBOW, SOLID, PULSE, FIRE, ICE, TOXIC, GOLD, VOID, OCEAN }
    public enum TrailMode { RIBBON, ORBIT, SPARK, COMET, RAIN }
    public enum HitMode { BURST, SHOCKWAVE, CRIT_STORM, SOUL_STEAL, EXPLOSION }
    public enum KillMode { RAY, ASCEND, BURST, RIPPLE }
    public enum TargetMode { MARK, RING, BEAM }

    public boolean enabled = true;
    /** Also show effects for other players, not only for you. */
    public boolean showOthers = false;

    public ColorMode colorMode = ColorMode.RAINBOW;
    /** Used by SOLID and PULSE modes, hex RRGGBB. */
    public String color = "55AAFF";
    /** Rainbow / pulse / gradient speed. */
    public float colorSpeed = 1.0f;
    public float particleSize = 1.0f;

    public boolean trails = true;
    public TrailMode trailMode = TrailMode.RIBBON;
    /** Particles per tick while moving. */
    public int trailDensity = 2;
    /** Only show the trail while sprinting. */
    public boolean trailOnlySprint = false;
    /** Also show the trail while flying with elytra. */
    public boolean trailElytra = true;

    public boolean hitEffects = true;
    public HitMode hitMode = HitMode.BURST;
    public int hitParticles = 18;

    public boolean jumpEffects = true;
    public int jumpParticles = 14;

    public boolean landingEffects = true;
    public int landingParticles = 18;

    public boolean killEffects = true;
    public KillMode killMode = KillMode.BURST;
    public int killParticles = 36;

    /** Client-side cosmetic marker on the last attacked entity. No through-wall/ESP rendering. */
    public boolean targetEffects = true;
    public TargetMode targetMode = TargetMode.MARK;
    public float targetSeconds = 2.0f;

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
        cfg.save();
        return cfg;
    }

    private void sanitize() {
        if (colorMode == null) colorMode = ColorMode.RAINBOW;
        if (trailMode == null) trailMode = TrailMode.RIBBON;
        if (hitMode == null) hitMode = HitMode.BURST;
        if (killMode == null) killMode = KillMode.BURST;
        if (targetMode == null) targetMode = TargetMode.MARK;
        if (color == null || !color.matches("(?i)#?[0-9a-f]{6}")) color = "55AAFF";
        trailDensity = Math.max(0, Math.min(trailDensity, 20));
        hitParticles = Math.max(0, Math.min(hitParticles, 120));
        jumpParticles = Math.max(0, Math.min(jumpParticles, 60));
        landingParticles = Math.max(0, Math.min(landingParticles, 60));
        killParticles = Math.max(0, Math.min(killParticles, 120));
        colorSpeed = Math.max(0.05f, Math.min(colorSpeed, 10f));
        particleSize = Math.max(0.3f, Math.min(particleSize, 3f));
        targetSeconds = Math.max(0.5f, Math.min(targetSeconds, 10f));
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
        String hex = color.startsWith("#") ? color.substring(1) : color;
        return Integer.parseInt(hex, 16);
    }
}
