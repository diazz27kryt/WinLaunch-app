package ru.winlaunch.browser;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryUtil;

/**
 * Full-screen browser: a toolbar (back, forward, reload, address box, close) and below it the page picture.
 * The page lives in the phone's WebView; this screen uploads its pixels to a texture and sends mouse and keys back.
 * The page keeps running between openings (it is only created once).
 */
public final class BrowserScreen extends Screen {
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("winbrowser", "page");
    private static final int BAR = 24;
    private static final int MAX_W = 1280;
    private static final String HOME = "https://www.google.com";

    private static int pageId = -1;
    private static int pageW, pageH;

    private PageTexture texture;
    private int texW, texH;
    private int lastFrame = -1;
    private EditBox urlBox;
    private boolean pageFocus = true;
    private boolean pageDown;
    private int progress = 100;
    private int statusTick;
    private final boolean available = WinBrowserNative.available();

    public BrowserScreen() {
        super(Component.translatable("winbrowser.title"));
    }

    /** Linear filtering so a scaled page stays smooth. */
    private static final class PageTexture extends DynamicTexture {
        PageTexture(int w, int h) {
            super(() -> "winbrowser_page", w, h, false);
            this.sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, false);
        }
    }

    private int areaH() {
        return height - BAR;
    }

    @Override
    protected void init() {
        int x = 4;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> WinBrowserNative.nav(pageId, 0)).bounds(x, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> WinBrowserNative.nav(pageId, 1)).bounds(x + 22, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("R"), b -> WinBrowserNative.nav(pageId, 2)).bounds(x + 44, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("X"), b -> onClose()).bounds(width - 24, 2, 20, 20).build());
        urlBox = new EditBox(font, x + 68, 2, width - x - 68 - 28, 20, Component.translatable("winbrowser.url"));
        urlBox.setMaxLength(2048);
        urlBox.setHint(Component.translatable("winbrowser.url"));
        addRenderableWidget(urlBox);

        if (!available) return;
        Minecraft mc = Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        int pw = Math.max(64, (int) Math.round(width * scale));
        int ph = Math.max(64, (int) Math.round(areaH() * scale));
        if (pw > MAX_W) {
            ph = ph * MAX_W / pw;
            pw = MAX_W;
        }
        if (pageId < 0) {
            pageId = WinBrowserNative.create(pw, ph, WinBrowserNative.utf8(HOME));
            pageW = pw;
            pageH = ph;
        } else if (pw != pageW || ph != pageH) {
            if (WinBrowserNative.resize(pageId, pw, ph)) {
                pageW = pw;
                pageH = ph;
            }
        }
        if (pageId < 0) return;
        if (texture == null || texW != pageW || texH != pageH) {
            if (texture != null) mc.getTextureManager().release(TEX);
            texture = new PageTexture(pageW, pageH);
            texW = pageW;
            texH = pageH;
            mc.getTextureManager().register(TEX, texture);
            lastFrame = -1;
        }
        syncUrl();
    }

    @Override
    public void removed() {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEX);
            texture = null;
        }
        if (pageDown && pageId >= 0) WinBrowserNative.touch(pageId, 1, 0f, 0f);
        pageDown = false;
    }

    private String statusField(String key, String end) {
        String s = WinBrowserNative.statusText(pageId);
        int i = s.indexOf(key);
        if (i < 0) return "";
        i += key.length();
        int j = end == null ? s.length() : s.indexOf(end, i);
        return j < 0 ? s.substring(i) : s.substring(i, j);
    }

    private void syncUrl() {
        if (pageId < 0) return;
        String st = WinBrowserNative.statusText(pageId);
        try {
            int p = st.indexOf("progress=");
            if (p >= 0) {
                int e = st.indexOf(' ', p);
                progress = Integer.parseInt(st.substring(p + 9, e < 0 ? st.length() : e));
            }
        } catch (NumberFormatException ignored) {
        }
        if (urlBox != null && !urlBox.isFocused()) {
            String u = statusField(" url=", " note=");
            if (!u.isEmpty() && !u.equals(urlBox.getValue())) urlBox.setValue(u);
        }
    }

    @Override
    public void tick() {
        if (available && pageId >= 0 && ++statusTick >= 10) {
            statusTick = 0;
            syncUrl();
        }
    }

    private static String normalize(String in) {
        String s = in.trim();
        if (s.isEmpty()) return HOME;
        if (s.contains("://")) return s;
        if (!s.contains(" ") && s.contains(".")) return "https://" + s;
        return "https://www.google.com/search?q=" + URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private void uploadFrame() {
        if (texture == null || pageId < 0) return;
        int fr = WinBrowserNative.frame(pageId);
        if (fr == lastFrame) return;
        ByteBuffer b = WinBrowserNative.pixels(pageId);
        NativeImage img = texture.getPixels();
        if (b == null || img == null) return;
        long bytes = (long) texW * texH * 4L;
        if (b.capacity() != bytes || img.getWidth() != texW || img.getHeight() != texH) return;
        MemoryUtil.memCopy(MemoryUtil.memAddress(b), img.getPointer(), bytes);
        texture.upload();
        lastFrame = fr;
    }

    /** No blurred world behind the page. */
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, BAR, 0xFF1B1B1B);
        g.fill(0, BAR, width, height, 0xFF101010);
        if (!available || pageId < 0) {
            g.drawCenteredString(font, Component.translatable("winbrowser.unavailable"), width / 2, height / 2 - 12, 0xFFFFFFFF);
            String why = !available ? WinBrowserNative.error : "could not create the page (create returned -1)";
            int maxW = Math.max(80, width - 20);
            int ty = height / 2 + 2;
            for (net.minecraft.util.FormattedCharSequence line : font.split(Component.literal(why), maxW)) {
                g.drawCenteredString(font, line, width / 2, ty, 0xFFFF8080);
                ty += 10;
            }
        } else {
            uploadFrame();
            if (lastFrame >= 0) {
                g.blit(RenderPipelines.GUI_TEXTURED, TEX, 0, BAR, 0f, 0f, width, areaH(), texW, texH, texW, texH);
            }
            if (progress < 100) {
                g.fill(0, BAR, width * progress / 100, BAR + 2, 0xFF4C9BFF);
            }
        }
        super.render(g, mx, my, partial);
    }

    private boolean inPage(double x, double y) {
        return y >= BAR;
    }

    private float px(double x) {
        return (float) (x * pageW / (double) width);
    }

    private float py(double y) {
        return (float) ((y - BAR) * pageH / (double) areaH());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (available && pageId >= 0 && event.button() == 0 && inPage(event.x(), event.y())) {
            pageFocus = true;
            urlBox.setFocused(false);
            setFocused(null);
            pageDown = true;
            WinBrowserNative.touch(pageId, 0, px(event.x()), py(event.y()));
            return true;
        }
        boolean r = super.mouseClicked(event, doubleClick);
        if (event.y() < BAR) pageFocus = !urlBox.isFocused();
        return r;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (pageDown && pageId >= 0) {
            WinBrowserNative.touch(pageId, 2, px(event.x()), py(event.y()));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pageDown && pageId >= 0) {
            pageDown = false;
            WinBrowserNative.touch(pageId, 1, px(event.x()), py(event.y()));
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (available && pageId >= 0 && inPage(mouseX, mouseY)) {
            WinBrowserNative.scroll(pageId, (int) Math.round(-scrollY * 120.0));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** GLFW key to Android KeyEvent code, 0 when the key is not forwarded. */
    private static int androidKey(int glfw) {
        return switch (glfw) {
            case GLFW.GLFW_KEY_BACKSPACE -> 67;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 66;
            case GLFW.GLFW_KEY_TAB -> 61;
            case GLFW.GLFW_KEY_DELETE -> 112;
            case GLFW.GLFW_KEY_LEFT -> 21;
            case GLFW.GLFW_KEY_UP -> 19;
            case GLFW.GLFW_KEY_RIGHT -> 22;
            case GLFW.GLFW_KEY_DOWN -> 20;
            case GLFW.GLFW_KEY_HOME -> 122;
            case GLFW.GLFW_KEY_END -> 123;
            case GLFW.GLFW_KEY_PAGE_UP -> 92;
            case GLFW.GLFW_KEY_PAGE_DOWN -> 93;
            default -> 0;
        };
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(event);
        if (urlBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (pageId >= 0) WinBrowserNative.load(pageId, WinBrowserNative.utf8(normalize(urlBox.getValue())));
                urlBox.setFocused(false);
                setFocused(null);
                pageFocus = true;
                return true;
            }
            return super.keyPressed(event);
        }
        int code = androidKey(key);
        if (available && pageId >= 0 && pageFocus && code != 0) {
            WinBrowserNative.key(pageId, code, 0, true);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int code = androidKey(event.key());
        if (available && pageId >= 0 && pageFocus && !urlBox.isFocused() && code != 0) {
            WinBrowserNative.key(pageId, code, 0, false);
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (available && pageId >= 0 && pageFocus && !urlBox.isFocused()) {
            WinBrowserNative.key(pageId, 0, event.codepoint(), true);
            return true;
        }
        return super.charTyped(event);
    }
}
