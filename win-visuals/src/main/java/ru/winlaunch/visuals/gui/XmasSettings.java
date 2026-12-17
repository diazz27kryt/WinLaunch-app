package ru.winlaunch.visuals.gui;

import ru.winlaunch.visuals.VisualsConfig;

/**
 * Settings of the Christmas look of the menu. Stored as one nested object ("xmasGui") of the main config,
 * so old config files without it keep working and every field has a safe default.
 */
public final class XmasSettings {
    /** The colour themes. OFF is the standard WinVisuals look. */
    public enum Theme { OFF, CLASSIC, FROST, GOLDEN, MIDNIGHT, CANDY }

    /** The menu cursors. OFF keeps the ordinary pointer. */
    public enum Cursor { OFF, SNOWFLAKE, FROST, CHRISTMAS, GOLDEN }

    public Theme theme = Theme.OFF;
    /** Snowflakes by the headings, frosty edges, garland, festive icons. */
    public boolean decor = true;
    /** Pages fade and slide in when the player switches between them. */
    public boolean transitions = true;

    // snow
    public boolean snowOn = false;
    public int snowCount = 140;
    public float snowSpeed = 1.0f;
    public float snowSize = 1.0f;
    public float snowAlpha = 0.75f;
    public String snowColor = "FFFFFF";
    public float snowIntensity = 1.0f;
    public boolean snowGlow = true;

    // cursor
    public Cursor cursor = Cursor.OFF;
    public float cursorSize = 1.0f;
    public boolean cursorColorOn = false;
    public String cursorColor = "FFFFFF";
    public boolean cursorGlow = true;
    public boolean cursorTrail = true;

    public static final int SNOW_MAX = 400;

    /** Brings every value into its valid range (old or hand-edited files). */
    public void sanitize() {
        if (theme == null) theme = Theme.OFF;
        if (cursor == null) cursor = Cursor.OFF;
        snowCount = Math.max(10, Math.min(SNOW_MAX, snowCount));
        snowSpeed = clamp(snowSpeed, 0.3f, 3f);
        snowSize = clamp(snowSize, 0.5f, 2.5f);
        snowAlpha = clamp(snowAlpha, 0.1f, 1f);
        snowIntensity = clamp(snowIntensity, 0.2f, 2f);
        cursorSize = clamp(cursorSize, 0.6f, 2f);
        if (!VisualsConfig.validColor(snowColor)) snowColor = "FFFFFF";
        if (!VisualsConfig.validColor(cursorColor)) cursorColor = "FFFFFF";
    }

    private static float clamp(float v, float lo, float hi) {
        return Float.isNaN(v) ? lo : Math.max(lo, Math.min(v, hi));
    }

    /** The settings of the running game. */
    public static XmasSettings get() {
        VisualsConfig c = VisualsConfig.get();
        if (c.xmasGui == null) {
            c.xmasGui = new XmasSettings();
        }
        return c.xmasGui;
    }
}
