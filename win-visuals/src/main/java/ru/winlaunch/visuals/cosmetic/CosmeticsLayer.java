package ru.winlaunch.visuals.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.Palette;
import ru.winlaunch.visuals.VisualsConfig;

/**
 * Win Visuals cosmetics drawn on the player model: glowing halo, translucent cone hat and feathered wings.
 * Purely client-side. All coordinates are in model space: blocks, Y points down, -Z is the front.
 */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WHITE = texture("white");
    private static final Identifier WING = texture("wing");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int SEGMENTS = 64;

    /** Top of the head, measured from the neck pivot. */
    private static final float HEAD_TOP = -0.5f;

    /** Where the wing root sits inside wing.png, and the size of the whole textured quad in blocks. */
    private static final float ROOT_U = 0.039f;
    private static final float ROOT_V = 0.547f;
    private static final float WING_SIZE = 1.25f;

    public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("winvisuals", "textures/cosmetic/" + name + ".png");
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || state.isInvisible) return;
        Minecraft mc = Minecraft.getInstance();
        boolean self = mc.player != null && state.id == mc.player.getId();
        if (!self && !cfg.showOthers) return;

        long time = mc.level == null ? 0L : mc.level.getGameTime();
        int rgb = Palette.rgb(time, 0f);

        if (cfg.cosmeticWings && !state.isFallFlying) {
            wings(poseStack, collector, state);
        }
        if (cfg.cosmeticCape && !state.isFallFlying) cape(poseStack, collector, state, rgb);
        if (cfg.cosmeticAura) aura(poseStack, collector, state, rgb);
        if (cfg.cosmeticMask) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            mask(poseStack, collector, rgb);
            poseStack.popPose();
        }
        if (cfg.cosmeticHat || cfg.cosmeticHalo) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            if (cfg.cosmeticHat) hat(poseStack, collector, rgb);
            if (cfg.cosmeticHalo) {
                float bob = (float) Math.sin(state.ageInTicks * 0.09f) * 0.025f;
                // The halo floats higher when the hat is worn too.
                halo(poseStack, collector, rgb, HEAD_TOP - (cfg.cosmeticHat ? 0.42f : 0.2f) + bob);
            }
            poseStack.popPose();
        }
    }

    // ---------------------------------------------------------------- halo and hat

    private static void halo(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float y) {
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            torus(pose, out, y, 0.40f, 0.016f, argb(255, mix(rgb, 0.45f)));
            torus(pose, out, y, 0.40f, 0.036f, argb(80, rgb));
            torus(pose, out, y, 0.40f, 0.062f, argb(34, rgb));
        });
    }

    /** A wide see-through cone with a bright rim. */
    private static void hat(PoseStack poseStack, SubmitNodeCollector collector, int rgb) {
        float tipY = HEAD_TOP - 0.25f;
        float rimY = HEAD_TOP + 0.04f;
        float radius = 0.58f;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            int tip = argb(175, mix(rgb, 0.35f));
            int edge = argb(85, rgb);
            for (int i = 0; i < SEGMENTS; i++) {
                double a0 = Math.PI * 2 * i / SEGMENTS;
                double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
                float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
                float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                vertex(pose, out, 0, tipY, 0, 0.5f, 0.5f, tip);
                vertex(pose, out, x0, rimY, z0, 0.5f, 0.5f, edge);
                vertex(pose, out, x1, rimY, z1, 0.5f, 0.5f, edge);
                vertex(pose, out, 0, tipY, 0, 0.5f, 0.5f, tip);
            }
            torus(pose, out, rimY, radius, 0.011f, argb(255, mix(rgb, 0.4f)));
            torus(pose, out, rimY, radius, 0.032f, argb(60, rgb));
        });
    }

    /** A ring with a round cross-section, so it stays visible from every angle. */
    private static void torus(PoseStack.Pose pose, VertexConsumer out, float y, float radius, float tube, int color) {
        int sides = 8;
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            for (int j = 0; j < sides; j++) {
                double b0 = Math.PI * 2 * j / sides;
                double b1 = Math.PI * 2 * (j + 1) / sides;
                torusVertex(pose, out, y, radius, tube, a0, b0, color);
                torusVertex(pose, out, y, radius, tube, a1, b0, color);
                torusVertex(pose, out, y, radius, tube, a1, b1, color);
                torusVertex(pose, out, y, radius, tube, a0, b1, color);
            }
        }
    }

    private static void torusVertex(PoseStack.Pose pose, VertexConsumer out, float y, float radius, float tube,
                                    double a, double b, int color) {
        double r = radius + Math.cos(b) * tube;
        vertex(pose, out, (float) (Math.cos(a) * r), y + (float) (Math.sin(b) * tube), (float) (Math.sin(a) * r),
            0.5f, 0.5f, color);
    }

    // ---------------------------------------------------------------- wings

    private void wings(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state) {
        // Slow idle flapping that gets quicker and wider while walking.
        float walk = Math.min(1f, state.walkAnimationSpeed);
        float flap = (float) Math.sin(state.ageInTicks * 0.11f) * (7f + 5f * walk);
        float sweep = 28f + flap;

        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(0f, 0.24f, 0.155f);
        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            poseStack.translate(side * 0.07f, 0f, 0f);
            // Both wings are swept backwards (towards +Z).
            poseStack.mulPose(Axis.YP.rotationDegrees(-side * sweep));
            final int s = side;
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WING), (pose, out) -> {
                float inner = -s * ROOT_U * WING_SIZE;
                float outer = s * (1f - ROOT_U) * WING_SIZE;
                float top = -ROOT_V * WING_SIZE;
                float bottom = (1f - ROOT_V) * WING_SIZE;
                int color = argb(240, 0xFFFFFF);
                vertex(pose, out, inner, top, 0f, 0f, 0f, color);
                vertex(pose, out, inner, bottom, 0f, 0f, 1f, color);
                vertex(pose, out, outer, bottom, 0f, 1f, 1f, color);
                vertex(pose, out, outer, top, 0f, 1f, 0f, color);
                // Back face too: the mirrored wing would otherwise be culled and only one wing would show.
                vertex(pose, out, inner, top, 0f, 0f, 0f, color);
                vertex(pose, out, outer, top, 0f, 1f, 0f, color);
                vertex(pose, out, outer, bottom, 0f, 1f, 1f, color);
                vertex(pose, out, inner, bottom, 0f, 0f, 1f, color);
            });
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    // ---------------------------------------------------------------- cape, mask, aura

    /** A cloth that waves and lifts while walking, in strips from the shoulders down. */
    private void cape(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state, int rgb) {
        float walk = Math.min(1f, state.walkAnimationSpeed);
        float time = state.ageInTicks;
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        // Just behind the chestplate, so armour does not swallow it.
        poseStack.translate(0f, 0.02f, 0.205f);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            int parts = 8;
            for (int i = 0; i < parts; i++) {
                float k0 = (float) i / parts, k1 = (float) (i + 1) / parts;
                float z0 = k0 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k0 * 4f) * 0.03f * k0;
                float z1 = k1 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k1 * 4f) * 0.03f * k1;
                quad(pose, out, -0.28f, k0 * 0.95f, z0, 0.28f, k0 * 0.95f, z0, 0.28f, k1 * 0.95f, z1,
                    -0.28f, k1 * 0.95f, z1, argb(235, i == parts - 1 ? mix(rgb, 0.55f) : shade(rgb, 1f - k0 * 0.45f)));
            }
        });
        poseStack.popPose();
    }

    /** A half mask over the lower face with two glowing stripes. */
    private static void mask(PoseStack poseStack, SubmitNodeCollector collector, int rgb) {
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            flat(pose, out, -0.27f, -0.22f, 0.27f, -0.01f, -0.322f, argb(245, 0x15151A));
            flat(pose, out, -0.2f, -0.16f, -0.05f, -0.13f, -0.327f, argb(255, rgb));
            flat(pose, out, 0.05f, -0.16f, 0.2f, -0.13f, -0.327f, argb(255, rgb));
            flat(pose, out, -0.14f, -0.07f, 0.14f, -0.05f, -0.327f, argb(255, mix(rgb, 0.4f)));
        });
    }

    /** Two rings travelling up and down around the body. */
    private static void aura(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state, int rgb) {
        float time = state.ageInTicks * 0.07f;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            for (int i = 0; i < 2; i++) {
                float y = 0.55f + (float) Math.sin(time + i * Math.PI) * 0.85f;
                torus(pose, out, y, 0.62f, 0.014f, argb(210, mix(rgb, 0.35f)));
                torus(pose, out, y, 0.62f, 0.045f, argb(45, rgb));
            }
        });
    }

    private static void flat(PoseStack.Pose pose, VertexConsumer out, float x0, float y0, float x1, float y1, float z, int color) {
        quad(pose, out, x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z, color);
    }

    /** Both windings, so it is visible from either side. */
    private static void quad(PoseStack.Pose pose, VertexConsumer out, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int color) {
        vertex(pose, out, ax, ay, az, 0.5f, 0.5f, color);
        vertex(pose, out, bx, by, bz, 0.5f, 0.5f, color);
        vertex(pose, out, cx, cy, cz, 0.5f, 0.5f, color);
        vertex(pose, out, dx, dy, dz, 0.5f, 0.5f, color);
        vertex(pose, out, dx, dy, dz, 0.5f, 0.5f, color);
        vertex(pose, out, cx, cy, cz, 0.5f, 0.5f, color);
        vertex(pose, out, bx, by, bz, 0.5f, 0.5f, color);
        vertex(pose, out, ax, ay, az, 0.5f, 0.5f, color);
    }

    private static int shade(int rgb, float k) {
        return ru.winlaunch.visuals.Palette.scale(rgb, k);
    }

    // ---------------------------------------------------------------- helpers

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float u, float v,
                               int color) {
        out.addVertex(pose, x, y, z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_BRIGHT)
            .setNormal(pose, 0f, -1f, 0f);
    }

    private static int argb(int alpha, int rgb) {
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    /** Mixes the colour with white by {@code k}. */
    private static int mix(int rgb, float k) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        r += (int) ((255 - r) * k);
        g += (int) ((255 - g) * k);
        b += (int) ((255 - b) * k);
        return (r << 16) | (g << 8) | b;
    }
}
