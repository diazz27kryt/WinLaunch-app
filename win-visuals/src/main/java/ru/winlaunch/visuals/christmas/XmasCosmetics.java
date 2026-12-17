package ru.winlaunch.visuals.christmas;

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
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.christmas.XmasConfig.Opt;

/**
 * Christmas cosmetics worn on the player model: Snow Crown, Christmas Tree, Santa Hat and Scarf (the Snow Trail is a
 * particle effect in {@link XmasFx}). Separate toggles, own colour and size. Cheap solid geometry, no textures.
 * Model space: blocks, Y points down, -Z is the front.
 */
public final class XmasCosmetics extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WHITE_TEX = Identifier.fromNamespaceAndPath("winvisuals", "textures/cosmetic/white.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float HEAD_TOP = -0.5f;
    private static final int RED = 0xD8262F, SNOW = 0xF4F4F4, GREEN = 0x1F8A3B, GOLD = 0xFFC83A, ICE = 0xDDF4FF;
    private static long drawn;

    public static long drawn() {
        return drawn;
    }

    public XmasCosmetics(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    private static Opt on(String id) {
        XmasConfig x = VisualsConfig.get().xmas;
        if (x.fx == null) return null;
        Opt o = x.fx.get(id);
        return o != null && o.on ? o : null;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || state.isInvisible || !cfg.xmas.any()) return;
        Opt hat = on("cos_hat"), crown = on("cos_crown"), tree = on("cos_tree"), scarf = on("cos_scarf");
        if (hat == null && crown == null && tree == null && scarf == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean self = mc.player != null && state.id == mc.player.getId();
        if (!self && !cfg.showOthers) return;
        drawn++;

        if (hat != null || crown != null || tree != null) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            float lift = 0f;
            if (hat != null) {
                head(poseStack, collector, hat, 0f, 0);
                lift += 0.3f * hat.size;
            }
            if (crown != null) {
                head(poseStack, collector, crown, lift, 1);
                lift += 0.2f * crown.size;
            }
            if (tree != null) head(poseStack, collector, tree, lift, 2);
            poseStack.popPose();
        }
        if (scarf != null) {
            poseStack.pushPose();
            getParentModel().body.translateAndRotate(poseStack);
            scarf(poseStack, collector, state, scarf);
            poseStack.popPose();
        }
    }

    private static void head(PoseStack poseStack, SubmitNodeCollector collector, Opt o, float lift, int kind) {
        poseStack.pushPose();
        poseStack.translate(0f, -lift, 0f);
        float s = Math.max(0.6f, Math.min(o.size, 1.6f));
        poseStack.scale(s, s, s);
        int alpha = Math.round(255 * o.opacity);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE_TEX), (pose, out) -> {
            switch (kind) {
                case 0 -> santaHat(pose, out, o.rgb(RED), alpha);
                case 1 -> crown(pose, out, o.rgb(ICE), alpha);
                default -> tree(pose, out, o.rgb(GREEN), alpha);
            }
        });
        poseStack.popPose();
    }

    private static void santaHat(PoseStack.Pose pose, VertexConsumer out, int red, int a) {
        float rim = HEAD_TOP + 0.02f;
        tube(pose, out, rim - 0.07f, 0f, 0.36f, rim + 0.03f, 0f, 0.36f, SNOW, a);
        disc(pose, out, rim - 0.07f, 0f, 0.36f, SNOW, a);
        float[] r = {0.34f, 0.25f, 0.16f, 0.07f};
        for (int k = 0; k < 3; k++) {
            tube(pose, out, rim - 0.07f - k * 0.14f, k * k * 0.035f, r[k],
                rim - 0.07f - (k + 1) * 0.14f, (k + 1) * (k + 1) * 0.035f, r[k + 1], red, a);
        }
        float ty = rim - 0.07f - 0.42f, tz = 9 * 0.035f;
        box(pose, out, -0.06f, ty - 0.07f, tz - 0.06f, 0.06f, ty + 0.05f, tz + 0.06f, SNOW, a);
    }

    /** A band with eight icy points, snow on the tips and small blue gems. */
    private static void crown(PoseStack.Pose pose, VertexConsumer out, int ice, int a) {
        float base = HEAD_TOP + 0.02f;
        tube(pose, out, base, 0f, 0.35f, base - 0.08f, 0f, 0.35f, ice, a);
        for (int i = 0; i < 8; i++) {
            double a0 = Math.PI * 2 * i / 8 - 0.2, a1 = Math.PI * 2 * i / 8 + 0.2, am = Math.PI * 2 * i / 8;
            float r = 0.35f;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
            float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float tx = (float) Math.cos(am) * r, tz = (float) Math.sin(am) * r;
            float tip = base - 0.08f - (i % 2 == 0 ? 0.2f : 0.13f);
            quad(pose, out, x0, base - 0.08f, z0, x1, base - 0.08f, z1, tx, tip, tz, tx, tip, tz, ice, a);
            box(pose, out, tx - 0.025f, tip - 0.03f, tz - 0.025f, tx + 0.025f, tip + 0.02f, tz + 0.025f, SNOW, a);
            if (i % 2 == 0) box(pose, out, tx - 0.02f, base - 0.07f, tz - 0.02f, tx + 0.02f, base - 0.03f, tz + 0.02f, 0x4FB8FF, a);
        }
    }

    private static void tree(PoseStack.Pose pose, VertexConsumer out, int green, int a) {
        float y0 = HEAD_TOP + 0.02f;
        float[][] tiers = {{0.30f, 0.11f, 0.15f}, {0.24f, 0.08f, 0.14f}, {0.18f, 0.03f, 0.13f}};
        float y = y0;
        for (int i = 0; i < tiers.length; i++) {
            tube(pose, out, y, 0f, tiers[i][0], y - tiers[i][2], 0f, tiers[i][1], green, a);
            disc(pose, out, y, 0f, tiers[i][0], shade(green, 0.6f), a);
            y -= tiers[i][2] - 0.025f;
        }
        box(pose, out, -0.045f, y - 0.07f, -0.045f, 0.045f, y + 0.01f, 0.045f, GOLD, a);
        int[] orn = {RED, GOLD, 0x4FB8FF, RED, GOLD};
        for (int i = 0; i < orn.length; i++) {
            double an = i * 2.4;
            float rr = 0.2f - 0.035f * (i % 3);
            float yy = y0 - 0.06f - 0.07f * (i % 3) - (i >= 3 ? 0.0f : 0.0f);
            box(pose, out, (float) Math.cos(an) * rr - 0.02f, yy - 0.02f, (float) Math.sin(an) * rr - 0.02f,
                (float) Math.cos(an) * rr + 0.02f, yy + 0.02f, (float) Math.sin(an) * rr + 0.02f, orn[i], a);
        }
    }

    private void scarf(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state, Opt o) {
        float s = Math.max(0.7f, Math.min(o.size, 1.4f));
        int red = o.rgb(RED), a = Math.round(255 * o.opacity);
        float walk = Math.min(1f, state.walkAnimationSpeed);
        float sway = (float) Math.sin(state.ageInTicks * 0.15f) * (4f + 22f * walk);
        poseStack.pushPose();
        poseStack.scale(s, s, s);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE_TEX), (pose, out) -> {
            for (int i = 0; i < 6; i++) {
                float x0 = -0.3f + i * 0.1f;
                box(pose, out, x0, -0.05f, -0.17f, x0 + 0.1f, 0.09f, 0.17f, i % 2 == 0 ? red : SNOW, a);
            }
            box(pose, out, 0.08f, 0.09f, -0.19f, 0.22f, 0.52f, -0.15f, red, a);
            box(pose, out, 0.08f, 0.3f, -0.195f, 0.22f, 0.35f, -0.145f, SNOW, a);
            box(pose, out, 0.08f, 0.47f, -0.195f, 0.22f, 0.52f, -0.145f, SNOW, a);
        });
        // The back end swings with the walk.
        poseStack.pushPose();
        poseStack.translate(-0.15f, 0.09f, 0.19f);
        poseStack.mulPose(Axis.XP.rotationDegrees(sway));
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WHITE_TEX), (pose, out) -> {
            box(pose, out, -0.07f, 0f, -0.02f, 0.07f, 0.4f, 0.02f, red, a);
            box(pose, out, -0.07f, 0.2f, -0.025f, 0.07f, 0.25f, 0.025f, SNOW, a);
        });
        poseStack.popPose();
        poseStack.popPose();
    }

    // ---------------------------------------------------------------- geometry helpers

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

    private static void tube(PoseStack.Pose pose, VertexConsumer out, float y0, float cz0, float r0, float y1, float cz1, float r1,
                             int rgb, int alpha) {
        int seg = 20;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            float sh = 0.7f + 0.3f * (float) Math.cos(a0 - 0.8);
            quad(pose, out, (float) Math.cos(a0) * r0, y0, cz0 + (float) Math.sin(a0) * r0,
                (float) Math.cos(a1) * r0, y0, cz0 + (float) Math.sin(a1) * r0,
                (float) Math.cos(a1) * r1, y1, cz1 + (float) Math.sin(a1) * r1,
                (float) Math.cos(a0) * r1, y1, cz1 + (float) Math.sin(a0) * r1, argb(alpha, shade(rgb, sh)));
        }
    }

    private static void disc(PoseStack.Pose pose, VertexConsumer out, float y, float cz, float r, int rgb, int alpha) {
        int seg = 20;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            quad(pose, out, 0f, y, cz, (float) Math.cos(a0) * r, y, cz + (float) Math.sin(a0) * r,
                (float) Math.cos(a1) * r, y, cz + (float) Math.sin(a1) * r, (float) Math.cos(a1) * r, y, cz + (float) Math.sin(a1) * r,
                argb(alpha, rgb));
        }
    }

    /** Both windings, so it is visible from either side. */
    private static void quad(PoseStack.Pose pose, VertexConsumer out, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int color) {
        v(pose, out, ax, ay, az, color);
        v(pose, out, bx, by, bz, color);
        v(pose, out, cx, cy, cz, color);
        v(pose, out, dx, dy, dz, color);
        v(pose, out, dx, dy, dz, color);
        v(pose, out, cx, cy, cz, color);
        v(pose, out, bx, by, bz, color);
        v(pose, out, ax, ay, az, color);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int rgb, int alpha) {
        quad(pose, out, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, argb(alpha, rgb));
    }

    private static void v(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, int color) {
        out.addVertex(pose, x, y, z)
            .setColor(color)
            .setUv(0.5f, 0.5f)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_BRIGHT)
            .setNormal(pose, 0f, -1f, 0f);
    }

    private static int argb(int alpha, int rgb) {
        return (Math.max(0, Math.min(alpha, 255)) << 24) | (rgb & 0xFFFFFF);
    }

    private static int shade(int rgb, float k) {
        int r = (int) (((rgb >> 16) & 0xFF) * k), g = (int) (((rgb >> 8) & 0xFF) * k), b = (int) ((rgb & 0xFF) * k);
        return (r << 16) | (g << 8) | b;
    }
}
