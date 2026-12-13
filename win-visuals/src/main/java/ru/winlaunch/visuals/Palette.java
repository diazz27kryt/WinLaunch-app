package ru.winlaunch.visuals;

import ru.winlaunch.visuals.VisualsConfig.ColorSource;
import ru.winlaunch.visuals.VisualsConfig.Preset;

import java.awt.Color;

/** Picks the particle colour according to the config. */
public final class Palette {
    private Palette() {}

    private static final int[][] PRESETS = {
        /* AURORA */ {0x2CFF9A, 0x27D8F0, 0x8C6CFF, 0xFF6CC8},
        /* FIRE   */ {0xFF4A12, 0xFF8A1E, 0xFFD54A, 0xFF8A1E},
        /* ICE    */ {0xFFFFFF, 0x8FE3FF, 0x4AA8FF, 0xBFEFFF},
        /* NEON   */ {0xFF2BD6, 0x2BFFF0, 0xB6FF2B, 0xFF2B6C},
        /* SUNSET */ {0xFF5E62, 0xFF9966, 0xFFCB6B, 0xC86BFF},
        /* SAKURA */ {0xFFD0E4, 0xFF8FB8, 0xFFFFFF, 0xFF5C8A},
        /* MONO   */ {0xFFFFFF, 0xB8B8C0, 0x6A6A72, 0xDCDCE2}
    };

    /** Colours of a palette preset, in cycle order. */
    public static int[] preset(Preset p) {
        return PRESETS[p.ordinal()];
    }

    /** The colour of the global palette (colour mode of the Particles tab) at a given time and offset. */
    public static int rgb(long gameTime, float offset) {
        VisualsConfig cfg = VisualsConfig.get();
        if (cfg.globalColorOn) return VisualsConfig.hex(cfg.globalColor, 0xFF5CC8);
        float t = gameTime * 0.01f * cfg.colorSpeed + offset;
        switch (cfg.colorMode) {
            case SOLID:
                return cfg.solidRgb();
            case PULSE: {
                int base = cfg.solidRgb();
                float k = 0.65f + 0.35f * (float) Math.sin(t * 6.0f);
                return scale(base, k);
            }
            case GRADIENT: {
                float k = 0.5f + 0.5f * (float) Math.sin(t * 6.2832f);
                return lerp(cfg.solidRgb(), VisualsConfig.hex(cfg.color2, 0x6FB8FF), k);
            }
            case PRESET:
                return cycle(PRESETS[cfg.preset.ordinal()], t);
            case RAINBOW:
            default:
                return Color.HSBtoRGB(t % 1.0f, 0.75f, 1.0f) & 0xFFFFFF;
        }
    }

    /**
     * Colour for an effect: its own {@code natural} colour, the global palette or one fixed colour,
     * depending on the source chosen for that effect.
     */
    public static int pick(ColorSource source, String custom, int natural, long gameTime, float offset) {
        VisualsConfig g = VisualsConfig.get();
        if (g.globalColorOn) return VisualsConfig.hex(g.globalColor, natural);
        switch (source) {
            case THEME:
                return rgb(gameTime, offset);
            case CUSTOM:
                return VisualsConfig.hex(custom, natural);
            case NATURAL:
            default:
                return natural;
        }
    }

    /** Smooth walk through a list of colours; {@code t} is in cycles (wraps around). */
    public static int cycle(int[] colors, float t) {
        float f = (t - (float) Math.floor(t)) * colors.length;
        int i = (int) f;
        return lerp(colors[i % colors.length], colors[(i + 1) % colors.length], f - i);
    }

    public static int lerp(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        int r = (int) (((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
        int g = (int) (((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
        int bl = (int) ((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
        return (r << 16) | (g << 8) | bl;
    }

    public static int scale(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k));
        int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    public static int hue(float h) {
        return Color.HSBtoRGB(h - (float) Math.floor(h), 0.8f, 1.0f) & 0xFFFFFF;
    }
}
