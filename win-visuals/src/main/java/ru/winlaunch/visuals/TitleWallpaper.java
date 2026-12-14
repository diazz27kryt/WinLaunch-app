package ru.winlaunch.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Wallpapers for the main menu of the game instead of the vanilla panorama. Wallpaper 0 is a still picture with the
 * menu drawn into it, 1..5 are animated (pre-cut JPEG frames played at 12 fps). Purely visual; the buttons only open
 * the same screens as the vanilla ones.
 */
public final class TitleWallpaper {
    private TitleWallpaper() {}

    public static final int COUNT = 1;
    private static final int[] FRAMES = {0, 132, 132, 28, 108, 132};
    private static final int FPS = 12;
    private static final int VW = 1280, VH = 720;
    private static final int DW = 1672, DH = 941;
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("winvisuals", "title_wallpaper");

    /** Hit areas in the coordinates of the 1672x941 design picture. */
    private static final int[][] RECTS = {
        {1215, 480, 1605, 560},   // 0 play
        {1205, 580, 1597, 660},   // 1 servers
        {1175, 680, 1588, 762},   // 2 options
        {1075, 792, 1312, 860},   // 3 language
        {1340, 792, 1585, 860},   // 4 quit
        {1523, 30, 1637, 127}     // 5 wallpaper switch
    };
    private static final String[] LABELS = {"play", "servers", "options", "language", "quit"};

    /** Sampler with linear filtering so scaled frames stay smooth. */
    static final class WallTexture extends DynamicTexture {
        WallTexture(NativeImage image) {
            super(() -> "winvisuals_wallpaper", image);
            smooth();
        }

        WallTexture(int w, int h) {
            super(() -> "winvisuals_wallpaper", w, h, false);
            smooth();
        }

        private void smooth() {
            this.sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, false);
        }
    }

    private static WallTexture texture;
    private static int loadedIndex = -1;
    private static int lastFrame = -1;
    private static long startNanos;
    private static boolean inTitle;
    private static long drawn;

    public static long drawn() {
        return drawn;
    }

    public static boolean active() {
        return VisualsConfig.get().titleWallpaper;
    }

    /** True only while the title screen itself is being drawn (logo and splash are skipped then). */
    public static boolean inTitle() {
        return inTitle && active();
    }

    public static void setInTitle(boolean v) {
        inTitle = v;
    }

    public static int index() {
        return Math.floorMod(VisualsConfig.get().wallpaperIndex, COUNT);
    }

    public static void select(int index) {
        VisualsConfig cfg = VisualsConfig.get();
        cfg.wallpaperIndex = Math.floorMod(index, COUNT);
        cfg.save();
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen && active()) {
                // Our own buttons replace these; the copyright line stays.
                for (AbstractWidget widget : Screens.getButtons(screen)) {
                    if (widget instanceof PlainTextButton) continue;
                    widget.visible = false;
                    widget.active = false;
                }
            }
        });
        // The textures are only needed while a menu without a world is open.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) release();
        });
    }

    public static void release() {
        generation++;
        pending = false;
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEX);
            texture = null;
        }
        loadedIndex = -1;
        lastFrame = -1;
    }

    private static byte[] read(Minecraft mc, String path) {
        try (InputStream in = mc.getResourceManager().open(Identifier.fromNamespaceAndPath("winvisuals", path))) {
            return in.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    private static void load(Minecraft mc, int index) {
        release();
        loadedIndex = index;
        startNanos = System.nanoTime();
        try {
            if (index == 0) {
                byte[] data = read(mc, "wallpapers/default.png");
                if (data == null) return;
                texture = new WallTexture(NativeImage.read(data));
            } else {
                texture = new WallTexture(VW, VH);
            }
            mc.getTextureManager().register(TEX, texture);
        } catch (Exception e) {
            WinVisuals.LOGGER.warn("Wallpaper {} failed to load", index, e);
            texture = null;
        }
    }

    /** A decoded frame waiting for the render thread. */
    private static final class Ready {
        ByteBuffer px;
        int w, h, n, gen;
    }

    private static final Object LOCK = new Object();
    private static Ready ready;
    private static boolean pending;
    private static int generation;
    private static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "winvisuals-wallpaper");
        t.setDaemon(true);
        return t;
    });

    /** Decodes a JPEG into a new NativeImage (STB is bundled with the game). */
    static NativeImage decodeImage(byte[] data) {
        ByteBuffer src = MemoryUtil.memAlloc(data.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            src.put(data).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), c = stack.mallocInt(1);
            ByteBuffer px = STBImage.stbi_load_from_memory(src, w, h, c, 4);
            if (px == null) return null;
            try {
                NativeImage img = new NativeImage(w.get(0), h.get(0), false);
                MemoryUtil.memCopy(MemoryUtil.memAddress(px), img.getPointer(), (long) w.get(0) * h.get(0) * 4L);
                return img;
            } finally {
                STBImage.stbi_image_free(px);
            }
        } finally {
            MemoryUtil.memFree(src);
        }
    }

    static byte[] readResource(String path) {
        return read(Minecraft.getInstance(), path);
    }

    /** Decodes the next frame on a worker thread so the menu never waits for the JPEG. */
    private static void requestFrame(Minecraft mc, int index, int n) {
        pending = true;
        final int gen = generation;
        POOL.execute(() -> {
            Ready r = null;
            byte[] data = read(mc, String.format("wallpapers/w%d/%04d.jpg", index, n + 1));
            if (data != null) {
                ByteBuffer src = MemoryUtil.memAlloc(data.length);
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    src.put(data).flip();
                    IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), c = stack.mallocInt(1);
                    ByteBuffer px = STBImage.stbi_load_from_memory(src, w, h, c, 4);
                    if (px != null) {
                        r = new Ready();
                        r.px = px;
                        r.w = w.get(0);
                        r.h = h.get(0);
                        r.n = n;
                        r.gen = gen;
                    }
                } finally {
                    MemoryUtil.memFree(src);
                }
            }
            synchronized (LOCK) {
                if (ready != null) STBImage.stbi_image_free(ready.px);
                ready = r;
            }
        });
    }

    /** Copies a finished frame into the texture; the copy itself is a single memcpy. */
    private static void takeFrame() {
        Ready r;
        synchronized (LOCK) {
            r = ready;
            ready = null;
        }
        if (r == null) return;
        pending = false;
        try {
            NativeImage img = texture == null ? null : texture.getPixels();
            if (r.gen == generation && img != null && r.w == img.getWidth() && r.h == img.getHeight()) {
                MemoryUtil.memCopy(MemoryUtil.memAddress(r.px), img.getPointer(), (long) r.w * r.h * 4L);
                texture.upload();
                lastFrame = r.n;
            }
        } finally {
            STBImage.stbi_image_free(r.px);
        }
    }

    /** Draws the wallpaper behind a menu. The title screen gets the full picture, other menus a darker one. */
    public static void drawBackground(GuiGraphics g, int width, int height, boolean title) {
        Minecraft mc = Minecraft.getInstance();
        int index = index();
        if (index != loadedIndex) load(mc, index);
        g.fill(0, 0, width, height, 0xFF000000);
        if (texture == null) return;
        if (index > 0) {
            int n = (int) ((System.nanoTime() - startNanos) / (1_000_000_000L / FPS)) % FRAMES[index];
            takeFrame();
            if (n != lastFrame && !pending) requestFrame(mc, index, n);
        }
        int tw = index == 0 ? DW : VW, th = index == 0 ? DH : VH;
        // The still picture keeps its menu layout; frames and other menus fill the screen.
        float s = (index == 0 && title) ? Math.min(width / (float) tw, height / (float) th)
            : Math.max(width / (float) tw, height / (float) th);
        int dw = Math.round(tw * s), dh = Math.round(th * s);
        g.blit(RenderPipelines.GUI_TEXTURED, TEX, (width - dw) / 2, (height - dh) / 2, 0f, 0f, dw, dh, tw, th, tw, th);
        if (!title) g.fill(0, 0, width, height, 0x99000000);
        else if (index > 0) g.fill(0, 0, width, height, 0x33000000);
        drawn++;
    }

    private static float scale(int width, int height) {
        return Math.min(width / (float) DW, height / (float) DH);
    }

    /** Area of a button in screen coordinates: {x, y, w, h}. */
    public static int[] area(int width, int height, int i) {
        float s = scale(width, height);
        float ox = (width - DW * s) / 2f, oy = (height - DH * s) / 2f;
        int[] r = RECTS[i];
        return new int[] {Math.round(ox + r[0] * s), Math.round(oy + r[1] * s),
            Math.round((r[2] - r[0]) * s), Math.round((r[3] - r[1]) * s)};
    }

    private static boolean inside(int[] a, double x, double y) {
        return x >= a[0] && y >= a[1] && x < a[0] + a[2] && y < a[1] + a[3];
    }

    /** Buttons on top of the title screen: highlights on the still picture, the full set on animated ones. */
    public static void drawUi(GuiGraphics g, Screen screen, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        int w = screen.width, h = screen.height;
        boolean still = index() == 0;
        for (int i = 0; i < RECTS.length; i++) {
            int[] a = area(w, h, i);
            boolean hov = inside(a, mx, my);
            if (still) {
                if (hov) g.fill(a[0], a[1], a[0] + a[2], a[1] + a[3], 0x33FFFFFF);
                continue;
            }
            g.fill(a[0], a[1], a[0] + a[2], a[1] + a[3], hov ? 0x88404040 : 0x66000000);
            int line = hov ? 0xFFFFFFFF : 0x99FFFFFF;
            g.fill(a[0], a[1], a[0] + a[2], a[1] + 1, line);
            g.fill(a[0], a[1] + a[3] - 1, a[0] + a[2], a[1] + a[3], line);
            g.fill(a[0], a[1], a[0] + 1, a[1] + a[3], line);
            g.fill(a[0] + a[2] - 1, a[1], a[0] + a[2], a[1] + a[3], line);
            if (i < LABELS.length) {
                g.drawCenteredString(mc.font, Component.translatable("winvisuals.title." + LABELS[i]),
                    a[0] + a[2] / 2, a[1] + (a[3] - 8) / 2, 0xFFFFFFFF);
            } else {
                // Picture icon: frame, sun and a hill.
                int ix = a[0] + a[2] / 4, iy = a[1] + a[3] / 4, iw = a[2] / 2, ih = a[3] / 2;
                g.fill(ix, iy, ix + iw, iy + 1, 0xFFFFFFFF);
                g.fill(ix, iy + ih - 1, ix + iw, iy + ih, 0xFFFFFFFF);
                g.fill(ix, iy, ix + 1, iy + ih, 0xFFFFFFFF);
                g.fill(ix + iw - 1, iy, ix + iw, iy + ih, 0xFFFFFFFF);
                g.fill(ix + 3, iy + 3, ix + 6, iy + 6, 0xFFFFFFFF);
                g.fill(ix + iw / 3, iy + ih * 2 / 3, ix + iw - 1, iy + ih - 1, 0xFFFFFFFF);
            }
        }
        if (!still) {
            // Wordmark on the animated wallpapers (the still picture has it drawn in).
            int k = Math.max(2, Math.round(scale(w, h) * 9f));
            g.pose().pushMatrix();
            g.pose().translate(Math.round(w * 0.06f), Math.round(h * 0.42f));
            g.pose().scale(k, k);
            g.drawString(mc.font, "WinLaunch", 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
        }
    }

    /** Handles a tap or click on the title screen. Returns true when it hit one of the buttons. */
    public static boolean click(Screen screen, double x, double y) {
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < RECTS.length; i++) {
            if (!inside(area(screen.width, screen.height, i), x, y)) continue;
            switch (i) {
                case 0 -> mc.setScreen(new SelectWorldScreen(screen));
                case 1 -> {
                    if (mc.allowsMultiplayer()) {
                        mc.setScreen(mc.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(screen) : new SafetyScreen(screen));
                    }
                }
                case 2 -> mc.setScreen(new OptionsScreen(screen, mc.options));
                case 3 -> mc.setScreen(new LanguageSelectScreen(screen, mc.options, mc.getLanguageManager()));
                case 4 -> mc.stop();
                default -> {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
