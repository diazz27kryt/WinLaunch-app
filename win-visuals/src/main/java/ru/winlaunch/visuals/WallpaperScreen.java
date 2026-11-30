package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.NativeImage;

/** Menu for choosing the main menu wallpaper: a grid of previews, the chosen one stays live behind it. */
public final class WallpaperScreen extends Screen {
    private final Screen parent;
    private final TitleWallpaper.WallTexture[] thumbs = new TitleWallpaper.WallTexture[TitleWallpaper.COUNT];

    public WallpaperScreen(Screen parent) {
        super(Component.translatable("winvisuals.wall.title"));
        this.parent = parent;
    }

    private static Identifier id(int i) {
        return Identifier.fromNamespaceAndPath("winvisuals", "wall_thumb_" + i);
    }

    /** Preview area {x, y, w, h} of wallpaper i in GUI coordinates (three per row). */
    public static int[] thumb(int width, int height, int i) {
        int gap = 8;
        int w = Math.max(60, Math.min(190, (width - 4 * gap) / 3));
        int h = w * 9 / 16;
        int left = (width - (3 * w + 2 * gap)) / 2;
        int top = Math.max(26, (height - (2 * (h + 14) + gap)) / 2);
        return new int[] {left + (i % 3) * (w + gap), top + (i / 3) * (h + 14 + gap), w, h};
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < thumbs.length; i++) {
            if (thumbs[i] != null) continue;
            byte[] data = TitleWallpaper.readResource("wallpapers/thumb/" + i + ".jpg");
            NativeImage img = data == null ? null : TitleWallpaper.decodeImage(data);
            if (img == null) continue;
            thumbs[i] = new TitleWallpaper.WallTexture(img);
            mc.getTextureManager().register(id(i), thumbs[i]);
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
            .bounds(width / 2 - 60, height - 26, 120, 20).build());
    }

    @Override
    public void removed() {
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < thumbs.length; i++) {
            if (thumbs[i] != null) mc.getTextureManager().release(id(i));
            thumbs[i] = null;
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
        int chosen = TitleWallpaper.index();
        for (int i = 0; i < TitleWallpaper.COUNT; i++) {
            int[] a = thumb(width, height, i);
            boolean hov = mx >= a[0] && my >= a[1] && mx < a[0] + a[2] && my < a[1] + a[3];
            if (thumbs[i] != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, id(i), a[0], a[1], 0f, 0f, a[2], a[3], 320, 180, 320, 180);
            } else {
                g.fill(a[0], a[1], a[0] + a[2], a[1] + a[3], 0xFF202020);
            }
            int line = i == chosen ? 0xFFFFFFFF : hov ? 0xBBFFFFFF : 0x55FFFFFF;
            int t = i == chosen ? 2 : 1;
            g.fill(a[0] - t, a[1] - t, a[0] + a[2] + t, a[1], line);
            g.fill(a[0] - t, a[1] + a[3], a[0] + a[2] + t, a[1] + a[3] + t, line);
            g.fill(a[0] - t, a[1], a[0], a[1] + a[3], line);
            g.fill(a[0] + a[2], a[1], a[0] + a[2] + t, a[1] + a[3], line);
            g.drawCenteredString(font, Component.translatable("winvisuals.wall." + i), a[0] + a[2] / 2, a[1] + a[3] + 3,
                i == chosen ? 0xFFFFFFFF : 0xFFBBBBBB);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (int i = 0; i < TitleWallpaper.COUNT; i++) {
                int[] a = thumb(width, height, i);
                if (event.x() >= a[0] && event.y() >= a[1] && event.x() < a[0] + a[2] && event.y() < a[1] + a[3]) {
                    TitleWallpaper.select(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
