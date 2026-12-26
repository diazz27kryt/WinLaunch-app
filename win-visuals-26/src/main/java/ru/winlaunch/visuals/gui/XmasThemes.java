package ru.winlaunch.visuals.gui;

/** The five Christmas colour themes. A theme replaces the menu colours for drawing; the player's own colours stay saved. */
public final class XmasThemes {
    private XmasThemes() {}

    /** All the colours and the animation character of one theme (ARGB). */
    public record Pal(XmasSettings.Theme id, String key,
                      int main, int accent, int toggle, int select, int text, int sub, int glow,
                      int btn, int btnHot, int title, int border, int icon,
                      int[] bulbs, float twinkle, int snow) {}

    private static int[] c(int... v) {
        return v;
    }

    public static final Pal CLASSIC = new Pal(XmasSettings.Theme.CLASSIC, "classic",
        0xFF1A0A0D, 0xFFFF5757, 0xFF35C76A, 0xFFFFFFFF, 0xFFFFF6F0, 0xFFD9A3A3, 0xFFFF3B3B,
        0xFF3A1017, 0xFF7C1F29, 0xFFFFFFFF, 0xFFD4474B, 0xFFFFD6D6,
        c(0xFFFF4B4B, 0xFF3FD97A, 0xFFFFFFFF, 0xFFFFC94B), 1.0f, 0xFFFFFFFF);
    public static final Pal FROST = new Pal(XmasSettings.Theme.FROST, "frost",
        0xFF08151F, 0xFF9FE3FF, 0xFF5CCBFF, 0xFFFFFFFF, 0xFFEAF7FF, 0xFF8EB4CC, 0xFF6FD8FF,
        0xFF123049, 0xFF1F5E88, 0xFFDFF6FF, 0xFFA8E8FF, 0xFFCFF1FF,
        c(0xFFBFEFFF, 0xFFFFFFFF, 0xFF7FD6FF), 0.8f, 0xFFE6F7FF);
    public static final Pal GOLDEN = new Pal(XmasSettings.Theme.GOLDEN, "golden",
        0xFF110E07, 0xFFFFD36B, 0xFFF2B632, 0xFFFFF1C2, 0xFFFFF4DC, 0xFFB59E6B, 0xFFFFC247,
        0xFF2B2110, 0xFF5A4515, 0xFFFFE08A, 0xFFE3B24A, 0xFFFFE3A0,
        c(0xFFFFD36B, 0xFFFFF1C2, 0xFFE8A52A), 0.9f, 0xFFFFF1C2);
    public static final Pal MIDNIGHT = new Pal(XmasSettings.Theme.MIDNIGHT, "midnight",
        0xFF060917, 0xFF8EA2FF, 0xFF6F86FF, 0xFFE6EBFF, 0xFFE8ECFF, 0xFF8088B0, 0xFF5E7BFF,
        0xFF12183A, 0xFF232C66, 0xFFCFD8FF, 0xFF5A6CD8, 0xFFB7C3FF,
        c(0xFF8EA2FF, 0xFFD9E0FF, 0xFF5A6CD8), 0.6f, 0xFFD9E3FF);
    public static final Pal CANDY = new Pal(XmasSettings.Theme.CANDY, "candy",
        0xFF2A1426, 0xFFFF8FC2, 0xFFFF6FAE, 0xFFFFFFFF, 0xFFFFF0F7, 0xFFD9A5C2, 0xFFFF86C8,
        0xFF4A1F44, 0xFF8A3A7A, 0xFFFFD1E8, 0xFFFFA3D0, 0xFFFFC9E4,
        c(0xFFFF8FC2, 0xFF8FFFD0, 0xFFFFFFFF, 0xFFFFE08A), 1.2f, 0xFFFFE6F2);

    public static final Pal[] ALL = {CLASSIC, FROST, GOLDEN, MIDNIGHT, CANDY};

    /** A theme the player points at in the page: the whole menu shows it until the pointer leaves. */
    private static Pal preview;
    private static boolean previewOff;
    private static long previewAt;

    /** Points at a theme (null: the standard look). The preview ends by itself when it is not renewed every frame. */
    public static void setPreview(Pal p, boolean standard) {
        preview = p;
        previewOff = standard;
        previewAt = System.nanoTime();
    }

    public static void clearPreview() {
        preview = null;
        previewOff = false;
    }

    private static boolean previewLive() {
        return (preview != null || previewOff) && System.nanoTime() - previewAt < 150_000_000L;
    }

    public static Pal of(XmasSettings.Theme t) {
        return switch (t) {
            case CLASSIC -> CLASSIC;
            case FROST -> FROST;
            case GOLDEN -> GOLDEN;
            case MIDNIGHT -> MIDNIGHT;
            case CANDY -> CANDY;
            default -> null;
        };
    }

    /** The theme in use right now (the previewed one first), or null for the standard look. */
    public static Pal active() {
        if (previewLive()) return previewOff ? null : preview;
        return of(XmasSettings.get().theme);
    }

    /** Festive replacements of some menu icons while a theme is on. */
    public static String iconFor(String name) {
        return switch (name) {
            case "grid" -> "gift";
            case "sparkle" -> "snowflake";
            case "gear" -> "bell";
            case "palette" -> "tree";
            case "star" -> "star";
            default -> name;
        };
    }
}
