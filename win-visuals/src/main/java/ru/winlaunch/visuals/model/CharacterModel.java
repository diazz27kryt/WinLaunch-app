package ru.winlaunch.visuals.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Pose;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import ru.winlaunch.visuals.VisualsConfig;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Module "character" (off by default): the player's own body is drawn with a model from a .glb file the player picked.
 * Only this client sees it.
 */
public final class CharacterModel {
    private CharacterModel() {}

    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("winvisuals", "textures/cosmetic/white.png");

    private static GlbModel model;
    private static String loaded = "";
    private static final List<Identifier> TEXTURES = new ArrayList<>();
    private static long drawn;

    /** Frames drawn with the model (used by the game test). */
    public static long drawn() {
        return drawn;
    }

    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals").resolve("models");
    }

    /**
     * Loads a file, keeps a copy of it with the settings and switches the module on.
     * Returns null on success, else the reason code.
     */
    public static String use(Path file) {
        try {
            if (Files.size(file) > GlbModel.MAX_BYTES) return "size";
            byte[] data = Files.readAllBytes(file);
            GlbModel m = GlbModel.read(data);
            String name = file.getFileName().toString();
            Files.createDirectories(folder());
            Path copy = folder().resolve(name);
            if (!Files.exists(copy) || !Files.isSameFile(copy, file)) Files.write(copy, data);
            set(m, name);
            VisualsConfig cfg = VisualsConfig.get();
            cfg.charFile = name;
            cfg.charModel = true;
            cfg.save();
            return null;
        } catch (GlbModel.Bad e) {
            return e.getMessage();
        } catch (IOException | RuntimeException e) {
            return "read";
        }
    }

    private static void set(GlbModel m, String name) {
        Minecraft mc = Minecraft.getInstance();
        for (Identifier id : TEXTURES) {
            if (!id.equals(WHITE)) mc.getTextureManager().release(id);
        }
        TEXTURES.clear();
        for (int i = 0; i < m.images.size(); i++) TEXTURES.add(texture(m.images.get(i), i));
        model = m;
        loaded = name;
    }

    /** PNG or JPEG bytes to a registered texture, shrunk to at most 1024 pixels. White if it cannot be read. */
    private static Identifier texture(byte[] data, int index) {
        ByteBuffer in = MemoryUtil.memAlloc(data.length);
        ByteBuffer pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            in.put(data).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), c = stack.mallocInt(1);
            if (!STBImage.stbi_info_from_memory(in, w, h, c) || w.get(0) > 4096 || h.get(0) > 4096) return WHITE;
            pixels = STBImage.stbi_load_from_memory(in, w, h, c, 4);
            if (pixels == null) return WHITE;
            int step = Math.max(1, (Math.max(w.get(0), h.get(0)) + 1023) / 1024);
            int width = Math.max(1, w.get(0) / step), height = Math.max(1, h.get(0) / step);
            NativeImage image = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int at = (y * step * w.get(0) + x * step) * 4;
                    int argb = (pixels.get(at + 3) & 0xFF) << 24 | (pixels.get(at) & 0xFF) << 16
                        | (pixels.get(at + 1) & 0xFF) << 8 | (pixels.get(at + 2) & 0xFF);
                    image.setPixel(x, y, argb);
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath("winvisuals", "character/" + index);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "winvisuals character", image));
            return id;
        } finally {
            if (pixels != null) STBImage.stbi_image_free(pixels);
            MemoryUtil.memFree(in);
        }
    }

    /** Draws the model instead of the player. False leaves the normal player on screen. */
    public static boolean render(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || !cfg.charModel || cfg.charFile.isEmpty() || mc.player == null) return false;
        if (!(state instanceof AvatarRenderState avatar) || avatar.id != mc.player.getId() || state.isInvisible) return false;
        if (state.pose != Pose.STANDING && state.pose != Pose.CROUCHING) return false;
        if (!loaded.equals(cfg.charFile)) {
            // first frame after a restart; a broken or missing file switches the module off
            if (use(folder().resolve(cfg.charFile)) != null) {
                cfg.charModel = false;
                return false;
            }
        }

        boolean moving = state.walkAnimationSpeed > 0.05f;
        GlbModel.Anim anim = null;
        if (!mc.player.onGround() && !mc.player.getAbilities().flying) anim = model.find("jump", "fall");
        if (anim == null && moving && mc.player.isSprinting()) anim = model.find("run", "sprint", "walk");
        if (anim == null && moving) anim = model.find("walk", "run");
        if (anim == null && !moving) anim = model.find("idle", "stand");

        float scale = 1.8f / model.height * cfg.charSize;
        pose.pushPose();
        // without a walk animation the model at least steps up and down
        if (moving && model.find("walk", "run") == null) {
            pose.translate(0f, Math.abs((float) Math.sin(state.walkAnimationPos * 0.66f)) * 0.08f, 0f);
        }
        pose.mulPose(Axis.YP.rotationDegrees(-state.bodyRot + cfg.charTurn));
        pose.scale(scale, scale * (state.pose == Pose.CROUCHING ? 0.85f : 1f), scale);
        pose.translate(-model.centerX, -model.minY, -model.centerZ);

        int light = state.lightCoords;
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(state.hasRedOverlay));
        for (GlbModel.Posed part : model.pose(anim, state.ageInTicks / 20f)) {
            Identifier texture = part.part().image < 0 ? WHITE : TEXTURES.get(part.part().image);
            int color = part.part().color;
            collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(texture), (at, out) -> {
                float[] p = part.pos(), n = part.nrm(), uv = part.uv();
                int[] ix = part.indices();
                for (int t = 0; t + 2 < ix.length; t += 3) {
                    // the pipeline draws quads: the last corner is repeated
                    for (int k = 0; k < 4; k++) {
                        int v = ix[t + Math.min(k, 2)];
                        out.addVertex(at, p[v * 3], p[v * 3 + 1], p[v * 3 + 2])
                            .setColor(color)
                            .setUv(uv[v * 2], uv[v * 2 + 1])
                            .setOverlay(overlay)
                            .setLight(light)
                            .setNormal(at, n[v * 3], n[v * 3 + 1], n[v * 3 + 2]);
                    }
                }
            });
        }
        pose.popPose();
        drawn++;
        return true;
    }
}
