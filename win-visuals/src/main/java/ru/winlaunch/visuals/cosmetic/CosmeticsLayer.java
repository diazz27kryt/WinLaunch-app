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
    private static final Identifier CAPE = texture("cape_winvisuals");
    private static long drawn;

    public static long drawn() {
        return drawn;
    }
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

        drawn++;
        long time = mc.level == null ? 0L : mc.level.getGameTime();
        int rgb = Palette.rgb(time, 0f);

        if (cfg.cosmeticWings && !state.isFallFlying) {
            wings(poseStack, collector, state);
        }
        if (cfg.cosmeticCape && !state.isFallFlying) cape(poseStack, collector, state, rgb);
        if (cfg.cosmeticAura) aura(poseStack, collector, state, rgb);
        if (cfg.cosmeticGlow) glow(poseStack, collector, rgb);
        if (cfg.glasses != VisualsConfig.GlassesStyle.OFF) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            glasses(poseStack, collector, cfg.glasses, rgb);
            poseStack.popPose();
        }
        if (cfg.cosmeticMask) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            mask(poseStack, collector, rgb);
            poseStack.popPose();
        }
        if (cfg.cosmeticHat || cfg.cosmeticHalo) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            if (cfg.cosmeticHat) hats(poseStack, collector, state, cfg.hatStyle, rgb);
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
        // Just behind the chestplate. The cloth has to write depth (cutout, not translucent): armour is drawn
        // after it, and would otherwise paint over a cape that is in front of it.
        poseStack.translate(0f, 0.02f, 0.215f);
        if (VisualsConfig.get().capeDesign == VisualsConfig.CapeDesign.WINVISUALS) {
            collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(CAPE), (pose, out) -> {
                int parts = 12;
                float half = 0.3f, height = 0.96f;
                for (int i = 0; i < parts; i++) {
                    float k0 = (float) i / parts, k1 = (float) (i + 1) / parts;
                    float z0 = k0 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k0 * 4f) * 0.03f * k0;
                    float z1 = k1 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k1 * 4f) * 0.03f * k1;
                    // Seen from behind, +X is on the viewer's left, so u runs against x.
                    textured(pose, out, -half, k0 * height, z0, half, k0 * height, z0, half, k1 * height, z1,
                        -half, k1 * height, z1, 1f, k0, 0f, k0, 0f, k1, 1f, k1);
                }
            });
            poseStack.popPose();
            return;
        }
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(WHITE), (pose, out) -> {
            int parts = 8;
            for (int i = 0; i < parts; i++) {
                float k0 = (float) i / parts, k1 = (float) (i + 1) / parts;
                float z0 = k0 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k0 * 4f) * 0.03f * k0;
                float z1 = k1 * (0.05f + 0.55f * walk) + (float) Math.sin(time * 0.15f + k1 * 4f) * 0.03f * k1;
                quad(pose, out, -0.28f, k0 * 0.95f, z0, 0.28f, k0 * 0.95f, z0, 0.28f, k1 * 0.95f, z1,
                    -0.28f, k1 * 0.95f, z1, argb(255, i == parts - 1 ? mix(rgb, 0.55f) : shade(rgb, 1f - k0 * 0.45f)));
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
        VisualsConfig.AuraStyle style = VisualsConfig.get().auraStyle;
        if (style == VisualsConfig.AuraStyle.ORBIT) {
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                for (int i = 0; i < 7; i++) {
                    float a = state.ageInTicks * 0.09f + i * (float) (Math.PI * 2 / 7);
                    float y = 0.7f + (float) Math.sin(state.ageInTicks * 0.05f + i * 1.3f) * 0.65f;
                    float x = (float) Math.cos(a) * 0.72f, z = (float) Math.sin(a) * 0.72f;
                    box(pose, out, x - 0.05f, y - 0.05f, z - 0.05f, x + 0.05f, y + 0.05f, z + 0.05f, mix(rgb, 0.4f), 255);
                    box(pose, out, x - 0.1f, y - 0.1f, z - 0.1f, x + 0.1f, y + 0.1f, z + 0.1f, rgb, 70);
                }
            });
            return;
        }
        if (style == VisualsConfig.AuraStyle.HELIX) {
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                for (int strand = 0; strand < 2; strand++) {
                    for (int i = 0; i < 18; i++) {
                        float t = (float) i / 17f;
                        float a = state.ageInTicks * 0.08f + t * 9f + strand * (float) Math.PI;
                        float y = -0.2f + t * 1.65f;
                        float x = (float) Math.cos(a) * 0.62f, z = (float) Math.sin(a) * 0.62f;
                        float r = 0.028f + 0.02f * (1f - t);
                        box(pose, out, x - r, y - r, z - r, x + r, y + r, z + r, mix(rgb, strand == 0 ? 0.35f : 0.1f), 235);
                        box(pose, out, x - r * 2f, y - r * 2f, z - r * 2f, x + r * 2f, y + r * 2f, z + r * 2f, rgb, 50);
                    }
                }
            });
            return;
        }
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


    // ---------------------------------------------------------------- hats, glasses, glow

    private static final int RED = 0xD8262F, WHITE_RGB = 0xF4F4F4;

    private void hats(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state,
                      VisualsConfig.HatStyle style, int rgb) {
        switch (style) {
            case CONE -> hat(poseStack, collector, rgb);
            case SANTA -> collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                float rim = HEAD_TOP + 0.02f;
                tube(pose, out, rim - 0.07f, 0f, 0.36f, rim + 0.03f, 0f, 0.36f, WHITE_RGB);
                disc(pose, out, rim - 0.07f, 0f, 0.36f, WHITE_RGB);
                float[] r = {0.34f, 0.25f, 0.16f, 0.07f};
                for (int k = 0; k < 3; k++) {
                    tube(pose, out, rim - 0.07f - k * 0.14f, k * k * 0.035f, r[k],
                        rim - 0.07f - (k + 1) * 0.14f, (k + 1) * (k + 1) * 0.035f, r[k + 1], RED);
                }
                float ty = rim - 0.07f - 0.42f, tz = 9 * 0.035f;
                box(pose, out, -0.06f, ty - 0.07f, tz - 0.06f, 0.06f, ty + 0.05f, tz + 0.06f, WHITE_RGB, 255);
            });
            case TOP_HAT -> collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                float rim = HEAD_TOP + 0.02f;
                int black = 0x15151A;
                tube(pose, out, rim - 0.03f, 0f, 0.38f, rim + 0.02f, 0f, 0.38f, black);
                disc(pose, out, rim - 0.03f, 0f, 0.38f, black);
                disc(pose, out, rim + 0.02f, 0f, 0.38f, 0x0B0B0E);
                tube(pose, out, rim - 0.42f, 0f, 0.215f, rim - 0.03f, 0f, 0.215f, black);
                disc(pose, out, rim - 0.42f, 0f, 0.215f, 0x26262C);
                tube(pose, out, rim - 0.12f, 0f, 0.222f, rim - 0.03f, 0f, 0.222f, 0xB01E2A);
            });
            case PROPELLER -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                    float top = HEAD_TOP - 0.14f, bottom = HEAD_TOP + 0.01f;
                    box(pose, out, -0.28f, top, -0.28f, 0f, bottom, 0f, 0xE23B3B, 255);
                    box(pose, out, 0f, top, -0.28f, 0.28f, bottom, 0f, 0x2F6FE0, 255);
                    box(pose, out, -0.28f, top, 0f, 0f, bottom, 0.28f, 0xF2C230, 255);
                    box(pose, out, 0f, top, 0f, 0.28f, bottom, 0.28f, 0x35B84F, 255);
                    box(pose, out, -0.2f, bottom - 0.03f, -0.5f, 0.2f, bottom, -0.28f, 0x2F6FE0, 255);
                    box(pose, out, -0.03f, top - 0.05f, -0.03f, 0.03f, top, 0.03f, 0xF4F4F4, 255);
                });
                poseStack.pushPose();
                poseStack.translate(0f, HEAD_TOP - 0.2f, 0f);
                float walk = Math.min(1f, state.walkAnimationSpeed);
                poseStack.mulPose(Axis.YP.rotationDegrees(state.ageInTicks * (22f + 30f * walk)));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                    box(pose, out, -0.34f, -0.012f, -0.035f, 0.34f, 0.012f, 0.035f, 0xF4F4F4, 255);
                    box(pose, out, -0.035f, -0.012f, -0.34f, 0.035f, 0.012f, 0.34f, 0xE23B3B, 255);
                });
                poseStack.popPose();
            }
        }
    }

    /** Glasses on the front of the face. Head space: y down, the face is at z = -0.25. */
    private static void glasses(PoseStack poseStack, SubmitNodeCollector collector, VisualsConfig.GlassesStyle style, int rgb) {
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
            float z0 = -0.31f, z1 = -0.28f;
            switch (style) {
                case PIXEL -> {
                    int black = 0x0E0E10;
                    box(pose, out, -0.23f, -0.29f, z0, -0.02f, -0.19f, z1, black, 255);
                    box(pose, out, 0.02f, -0.29f, z0, 0.23f, -0.19f, z1, black, 255);
                    box(pose, out, -0.03f, -0.29f, z0, 0.03f, -0.26f, z1, black, 255);
                    box(pose, out, -0.28f, -0.29f, z0, -0.23f, -0.26f, z1, black, 255);
                    box(pose, out, 0.23f, -0.29f, z0, 0.28f, -0.26f, z1, black, 255);
                    box(pose, out, -0.29f, -0.29f, -0.31f, -0.25f, -0.26f, 0.05f, black, 255);
                    box(pose, out, 0.25f, -0.29f, -0.31f, 0.29f, -0.26f, 0.05f, black, 255);
                    box(pose, out, -0.2f, -0.27f, z0 - 0.005f, -0.14f, -0.25f, z0, 0xFFFFFF, 255);
                    box(pose, out, 0.05f, -0.27f, z0 - 0.005f, 0.11f, -0.25f, z0, 0xFFFFFF, 255);
                }
                case ROUND -> {
                    int gold = 0xE8C15B;
                    for (int side = -1; side <= 1; side += 2) {
                        ringZ(pose, out, side * 0.125f, -0.235f, z0, 0.095f, 0.012f, argb(255, gold));
                        disc2(pose, out, side * 0.125f, -0.235f, z0, 0.092f, argb(70, 0x6FB8FF));
                    }
                    box(pose, out, -0.03f, -0.245f, z0 - 0.01f, 0.03f, -0.225f, z0 + 0.01f, gold, 255);
                    box(pose, out, -0.255f, -0.245f, z0, -0.225f, -0.225f, 0.05f, gold, 255);
                    box(pose, out, 0.225f, -0.245f, z0, 0.255f, -0.225f, 0.05f, gold, 255);
                }
                case HEART -> {
                    String[] heart = {".X.X.", "XXXXX", ".XXX.", "..X.."};
                    float px = 0.04f;
                    for (int side = -1; side <= 1; side += 2) {
                        float cx = side * 0.125f - 2.5f * px, cy = -0.33f;
                        for (int row = 0; row < heart.length; row++) {
                            for (int col = 0; col < 5; col++) {
                                if (heart[row].charAt(col) != 'X') continue;
                                box(pose, out, cx + col * px, cy + row * px, z0, cx + (col + 1) * px, cy + (row + 1) * px, z1,
                                    row == 0 && col < 2 ? 0xFF9FC4 : 0xF2457A, 255);
                            }
                        }
                    }
                    box(pose, out, -0.03f, -0.3f, z0, 0.03f, -0.28f, z1, 0xF2457A, 255);
                }
                default -> {}
            }
        });
    }

    /** Two soft shells around every body part: a glow that follows the silhouette. */
    private void glow(PoseStack poseStack, SubmitNodeCollector collector, int rgb) {
        var model = getParentModel();
        float[][] boxes = {
            {-0.25f, -0.5f, -0.25f, 0.25f, 0f, 0.25f},      // head
            {-0.25f, 0f, -0.125f, 0.25f, 0.75f, 0.125f},    // body
            {-0.1875f, -0.125f, -0.125f, 0.0625f, 0.625f, 0.125f},   // right arm
            {-0.0625f, -0.125f, -0.125f, 0.1875f, 0.625f, 0.125f},   // left arm
            {-0.125f, 0f, -0.125f, 0.125f, 0.75f, 0.125f},  // legs
        };
        net.minecraft.client.model.geom.ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg};
        for (int i = 0; i < parts.length + 1; i++) {
            net.minecraft.client.model.geom.ModelPart part = i < parts.length ? parts[i] : model.leftLeg;
            float[] b = boxes[Math.min(i, boxes.length - 1)];
            poseStack.pushPose();
            part.translateAndRotate(poseStack);
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE), (pose, out) -> {
                // Thin and faint: a haze around the silhouette, not a coat over the skin.
                float[] margin = {0.03f, 0.065f, 0.11f};
                int[] alpha = {20, 11, 6};
                for (int layer = 0; layer < margin.length; layer++) {
                    float g = margin[layer];
                    box(pose, out, b[0] - g, b[1] - g, b[2] - g, b[3] + g, b[4] + g, b[5] + g, mix(rgb, 0.3f), alpha[layer]);
                }
            });
            poseStack.popPose();
        }
    }

    // ---------------------------------------------------------------- shapes

    /** A box with every face shaded a little differently so it keeps its volume under full-bright rendering. */
    private static void box(PoseStack.Pose pose, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1,
                            int rgb, int alpha) {
        int top = argb(alpha, shade(rgb, 1f)), side = argb(alpha, shade(rgb, 0.82f));
        int side2 = argb(alpha, shade(rgb, 0.68f)), bottom = argb(alpha, shade(rgb, 0.5f));
        quad(pose, out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, top);
        quad(pose, out, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, bottom);
        quad(pose, out, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, side);
        quad(pose, out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, side);
        quad(pose, out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, side2);
        quad(pose, out, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, side2);
    }

    /** The side of a cone or cylinder between two rings; each ring has its own height, depth offset and radius. */
    private static void tube(PoseStack.Pose pose, VertexConsumer out, float y0, float cz0, float r0, float y1, float cz1, float r1, int rgb) {
        int seg = 28;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            float shade = 0.7f + 0.3f * (float) Math.cos(a0 - 0.8);
            quad(pose, out, (float) Math.cos(a0) * r0, y0, cz0 + (float) Math.sin(a0) * r0,
                (float) Math.cos(a1) * r0, y0, cz0 + (float) Math.sin(a1) * r0,
                (float) Math.cos(a1) * r1, y1, cz1 + (float) Math.sin(a1) * r1,
                (float) Math.cos(a0) * r1, y1, cz1 + (float) Math.sin(a0) * r1, argb(255, shade(rgb, shade)));
        }
    }

    private static void disc(PoseStack.Pose pose, VertexConsumer out, float y, float cz, float r, int rgb) {
        int seg = 28;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            quad(pose, out, 0f, y, cz, (float) Math.cos(a0) * r, y, cz + (float) Math.sin(a0) * r,
                (float) Math.cos(a1) * r, y, cz + (float) Math.sin(a1) * r, (float) Math.cos(a1) * r, y, cz + (float) Math.sin(a1) * r,
                argb(255, rgb));
        }
    }

    /** A flat disc facing forward (in the XY plane). */
    private static void disc2(PoseStack.Pose pose, VertexConsumer out, float cx, float cy, float z, float r, int color) {
        int seg = 20;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            quad(pose, out, cx, cy, z, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, z,
                cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, z, cx + (float) Math.cos(a1) * r,
                cy + (float) Math.sin(a1) * r, z, color);
        }
    }

    /** A ring in the XY plane with a round cross-section. */
    private static void ringZ(PoseStack.Pose pose, VertexConsumer out, float cx, float cy, float z, float radius, float tube, int color) {
        int seg = 24, sides = 6;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            for (int j = 0; j < sides; j++) {
                double b0 = Math.PI * 2 * j / sides, b1 = Math.PI * 2 * (j + 1) / sides;
                quad(pose, out, ringX(cx, radius, tube, a0, b0), ringY(cy, radius, tube, a0, b0), z + (float) Math.sin(b0) * tube,
                    ringX(cx, radius, tube, a1, b0), ringY(cy, radius, tube, a1, b0), z + (float) Math.sin(b0) * tube,
                    ringX(cx, radius, tube, a1, b1), ringY(cy, radius, tube, a1, b1), z + (float) Math.sin(b1) * tube,
                    ringX(cx, radius, tube, a0, b1), ringY(cy, radius, tube, a0, b1), z + (float) Math.sin(b1) * tube, color);
            }
        }
    }

    private static float ringX(float cx, float radius, float tube, double a, double b) {
        return cx + (float) (Math.cos(a) * (radius + Math.cos(b) * tube));
    }

    private static float ringY(float cy, float radius, float tube, double a, double b) {
        return cy + (float) (Math.sin(a) * (radius + Math.cos(b) * tube));
    }

    /** A textured quad drawn from both sides; the uv pairs follow the corner order a, b, c, d. */
    private static void textured(PoseStack.Pose pose, VertexConsumer out, float ax, float ay, float az, float bx, float by, float bz,
                                 float cx, float cy, float cz, float dx, float dy, float dz,
                                 float ua, float va, float ub, float vb, float uc, float vc, float ud, float vd) {
        int color = argb(255, 0xFFFFFF);
        vertex(pose, out, ax, ay, az, ua, va, color);
        vertex(pose, out, bx, by, bz, ub, vb, color);
        vertex(pose, out, cx, cy, cz, uc, vc, color);
        vertex(pose, out, dx, dy, dz, ud, vd, color);
        vertex(pose, out, dx, dy, dz, ud, vd, color);
        vertex(pose, out, cx, cy, cz, uc, vc, color);
        vertex(pose, out, bx, by, bz, ub, vb, color);
        vertex(pose, out, ax, ay, az, ua, va, color);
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
