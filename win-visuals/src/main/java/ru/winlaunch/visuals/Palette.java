package ru.winlaunch.visuals;

import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;

import java.awt.Color;

/** Picks the particle colour according to the config. */
public final class Palette {
    private Palette() {}

    public static int rgb(long gameTime, float offset) {
        VisualsConfig cfg = VisualsConfig.get();
        float t = gameTime * 0.01f * cfg.colorSpeed + offset;
        float w = 0.5f + 0.5f * (float) Math.sin(t * 6.2831853f);
        switch (cfg.colorMode) {
            case SOLID -> {
                return cfg.solidRgb();
            }
            case PULSE -> {
                int base = cfg.solidRgb();
                float k = 0.65f + 0.35f * (float) Math.sin(t * 6.0f);
                int r = Math.min(255, (int) (((base >> 16) & 0xFF) * k));
                int g = Math.min(255, (int) (((base >> 8) & 0xFF) * k));
                int b = Math.min(255, (int) ((base & 0xFF) * k));
                return (r << 16) | (g << 8) | b;
            }
            case FIRE -> {
                return hsb(0.01f + 0.12f * w, 0.95f, 1.0f);
            }
            case ICE -> {
                return hsb(0.50f + 0.13f * w, 0.45f, 1.0f);
            }
            case TOXIC -> {
                return hsb(0.24f + 0.14f * w, 0.95f, 0.95f);
            }
            case GOLD -> {
                return hsb(0.10f + 0.06f * w, 1.0f, 1.0f);
            }
            case VOID -> {
                return hsb(0.76f + 0.15f * w, 0.85f, 0.85f);
            }
            case OCEAN -> {
                return hsb(0.52f + 0.16f * w, 0.85f, 1.0f);
            }
            case RAINBOW -> {
                return Color.HSBtoRGB(t % 1.0f, 0.75f, 1.0f) & 0xFFFFFF;
            }
            default -> {
                return Color.HSBtoRGB(t % 1.0f, 0.75f, 1.0f) & 0xFFFFFF;
            }
        }
    }

    public static DustParticleOptions dust(long gameTime, float offset) {
        int c = rgb(gameTime, offset);
        Vector3f v = new Vector3f(((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f);
        return new DustParticleOptions(v, VisualsConfig.get().particleSize);
    }

    private static int hsb(float hue, float saturation, float value) {
        return Color.HSBtoRGB(hue % 1.0f, Math.max(0f, Math.min(1f, saturation)), Math.max(0f, Math.min(1f, value))) & 0xFFFFFF;
    }
}
