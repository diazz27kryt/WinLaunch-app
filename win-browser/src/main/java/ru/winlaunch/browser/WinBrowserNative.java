package ru.winlaunch.browser;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Game-side handle of the WinLaunch in-game browser. The page is rendered by the phone's Android WebView;
 * the pixels (RGBA, top row first) arrive in a direct buffer. Only works inside WinLaunch on Android.
 */
public final class WinBrowserNative {
    private static boolean loaded;

    private WinBrowserNative() {}

    /** True when the native bridge loaded and the launcher answered. */
    public static synchronized boolean available() {
        if (!loaded) {
            try {
                String dir = System.getenv("POJAV_NATIVEDIR");
                if (dir != null) System.load(new File(dir, "libwvbrowser.so").getAbsolutePath());
                else System.loadLibrary("wvbrowser");
                loaded = init();
            } catch (Throwable t) {
                System.out.println("[WinBrowser] native bridge unavailable: " + t);
                return false;
            }
        }
        return loaded;
    }

    static native boolean init();

    static native int create(int w, int h, byte[] url);

    static native void load(int id, byte[] url);

    static native boolean resize(int id, int w, int h);

    /** Pixels of the page, valid until the next resize. */
    static native ByteBuffer pixels(int id);

    /** Counter that grows each time a new picture has been written into the buffer. */
    static native int frame(int id);

    /** action 0 down, 1 up, 2 move; x and y in page pixels. */
    static native void touch(int id, int action, float x, float y);

    static native void scroll(int id, int dy);

    static native void key(int id, int androidKeyCode, int unicode, boolean down);

    /** 0 back, 1 forward, 2 reload. */
    static native void nav(int id, int what);

    static native byte[] status(int id);

    static native void destroy(int id);

    public static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    public static String statusText(int id) {
        return new String(status(id), StandardCharsets.UTF_8);
    }
}
