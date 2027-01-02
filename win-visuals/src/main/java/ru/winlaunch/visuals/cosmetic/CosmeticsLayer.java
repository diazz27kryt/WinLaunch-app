package ru.winlaunch.visuals.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import ru.winlaunch.visuals.Palette;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.cosmetic.studio.CosmeticStudio;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element;
import ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Part;

import java.util.function.Consumer;

import static ru.winlaunch.visuals.cosmetic.Brush.argb;
import static ru.winlaunch.visuals.cosmetic.Brush.lerp;
import static ru.winlaunch.visuals.cosmetic.Brush.mix;

/**
 * Win Visuals cosmetics drawn on the player model. Purely client-side. The look of every element comes from
 * Cosmetic Studio. All coordinates are in model space: blocks, Y points down, -Z is the front.
 */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WHITE = texture("white");
    private static final Identifier WING = texture("wing");
    private static final Identifier CAPE = texture("cape_winvisuals");
    private static long drawn;

    public static long drawn() {
        return drawn;
    }

    /** Top of the head, measured from the neck pivot. */
    private static final float HEAD_TOP = -0.5f;

    /** Where the wing root sits inside wing.png, and the size of the whole textured quad in blocks. */
    private static final float ROOT_U = 0.039f;
    private static final float ROOT_V = 0.547f;
    private static final float WING_SIZE = 1.25f;

    private static final int RED = 0xD8262F, WHITE_RGB = 0xF4F4F4;

    public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("winvisuals", "textures/cosmetic/" + name + ".png");
    }

    /** What the elements need about this frame. */
    private record Frame(PoseStack stack, SubmitNodeCollector collector, AvatarRenderState state, int theme,
                         float time, float walk, boolean flying) {}

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || state.isInvisible) return;
        Minecraft mc = Minecraft.getInstance();
        boolean self = mc.player != null && state.id == mc.player.getId();
        if (!self && !cfg.showOthers) return;

        drawn++;
        long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
        boolean flying = CosmeticStudio.flyingPreview == state || (self && mc.player.getAbilities().flying);
        Frame f = new Frame(poseStack, collector, state, Palette.rgb(gameTime, 0f), state.ageInTicks,
            Math.min(1f, state.walkAnimationSpeed), flying);
        PlayerModel model = getParentModel();

        if (cfg.cosmeticWings) wings(f, StudioConfig.part(Element.WINGS));
        if (cfg.cosmeticCape && !state.isFallFlying) cape(f, cfg);
        Part back = StudioConfig.part(Element.BACK);
        if (back.on && !state.isFallFlying) back(f, back);
        if (cfg.cosmeticAura) aura(f, cfg, StudioConfig.part(Element.AURA));
        if (cfg.cosmeticGlow) glow(f, StudioConfig.part(Element.GLOW));
        if (cfg.glasses != VisualsConfig.GlassesStyle.OFF) {
            onHead(poseStack, model, () -> glasses(f, cfg.glasses, StudioConfig.part(Element.GLASSES)));
        }
        if (cfg.cosmeticMask) onHead(poseStack, model, () -> mask(f, StudioConfig.part(Element.MASK)));
        if (cfg.cosmeticHat || cfg.cosmeticHalo) {
            onHead(poseStack, model, () -> {
                if (cfg.cosmeticHat) hat(f, cfg.hatStyle, StudioConfig.part(Element.HAT));
                if (cfg.cosmeticHalo) halo(f, StudioConfig.part(Element.HALO), cfg.cosmeticHat);
            });
        }
    }

    private static void onHead(PoseStack stack, PlayerModel model, Runnable draw) {
        stack.pushPose();
        model.head.translateAndRotate(stack);
        draw.run();
        stack.popPose();
    }

    /** Applies the position, turn and size of a part around the point (0, ay, az) of the current space. */
    private static void place(PoseStack stack, Part p, float ay, float az) {
        stack.translate(p.x, ay - p.y, az + p.z);
        if (p.rot != 0f) stack.mulPose(Axis.YP.rotationDegrees(p.rot));
        if (p.size != 1f) stack.scale(p.size, p.size, p.size);
        stack.translate(0f, -ay, -az);
    }

    private static void draw(Frame f, RenderType type, float alpha, Consumer<Brush> painter) {
        f.collector().submitCustomGeometry(f.stack(), type, (pose, out) -> painter.accept(new Brush(pose, out, alpha)));
    }

    private static void soft(Frame f, Part p, Consumer<Brush> painter) {
        draw(f, RenderTypes.entityTranslucentEmissive(WHITE), p.alpha, painter);
    }

    // ---------------------------------------------------------------- halo

    private static void halo(Frame f, Part p, boolean overHat) {
        int rgb = p.rgb(f.theme()), rgb2 = p.rgb2(rgb);
        float t = f.time() * p.speed;
        // The halo floats higher when the hat is worn too.
        float y = HEAD_TOP - (overHat ? 0.42f : 0.2f) + (float) Math.sin(t * 0.09f) * 0.025f;
        float w = p.extra, glow = p.glow;
        f.stack().pushPose();
        place(f.stack(), p, y, 0f);
        soft(f, p, b -> {
            switch (p.variant) {
                case 1 -> { // two rings
                    b.torus(y, 0.40f, 0.014f * w, argb(255, mix(rgb, 0.45f)));
                    b.torus(y - 0.07f, 0.28f, 0.012f * w, argb(255, mix(rgb2, 0.45f)));
                    b.torus(y, 0.40f, 0.04f * w, argb((int) (60 * glow), rgb));
                    b.torus(y - 0.07f, 0.28f, 0.035f * w, argb((int) (60 * glow), rgb2));
                }
                case 2 -> { // crown of spikes
                    b.torus(y, 0.34f, 0.016f * w, argb(255, mix(rgb, 0.4f)));
                    b.torus(y, 0.34f, 0.045f * w, argb((int) (60 * glow), rgb));
                    for (int i = 0; i < 9; i++) {
                        double a = t * 0.02 + Math.PI * 2 * i / 9;
                        float x = (float) Math.cos(a) * 0.34f, z = (float) Math.sin(a) * 0.34f;
                        b.crystal(x, y - 0.09f, z, 0.028f * w, i % 2 == 0 ? 0.1f : 0.06f, rgb2, 240);
                    }
                }
                case 3 -> { // turning segments
                    for (int i = 0; i < 12; i++) {
                        double a = t * 0.05 + Math.PI * 2 * i / 12, a2 = a + 0.34;
                        int c = i % 2 == 0 ? rgb : rgb2;
                        b.beam((float) Math.cos(a) * 0.4f, y, (float) Math.sin(a) * 0.4f,
                            (float) Math.cos(a2) * 0.4f, y, (float) Math.sin(a2) * 0.4f, 0.018f * w, c, glow);
                    }
                }
                default -> {
                    b.torus(y, 0.40f, 0.016f * w, argb(255, mix(rgb, 0.45f)));
                    b.torus(y, 0.40f, 0.036f * w, argb((int) (80 * glow), rgb));
                    b.torus(y, 0.40f, 0.062f * w, argb((int) (34 * glow), rgb2));
                }
            }
        });
        f.stack().popPose();
    }

    // ---------------------------------------------------------------- wings

    private void wings(Frame f, Part p) {
        AvatarRenderState state = f.state();
        // With an elytra out the wings are hidden unless "in flight" is chosen.
        if (state.isFallFlying && !p.flight) return;
        float t = f.time() * p.speed;
        float walk = f.walk();
        float flap = switch (p.anim) {
            case 1 -> (float) Math.sin(t * 0.05f) * 12f;
            case 2 -> (float) Math.sin(t * 0.65f) * 4f;
            case 3 -> 0f;
            default -> (float) Math.sin(t * 0.11f) * (7f + 5f * walk);
        };
        float sweep = 28f + flap * p.extra;
        if (f.flying() || state.isFallFlying) sweep = 12f + (float) Math.sin(t * 0.32f) * 22f * p.extra;
        int rgb = p.rgb(f.theme()), rgb2 = p.rgb2(mix(rgb, 0.6f));

        PoseStack stack = f.stack();
        stack.pushPose();
        getParentModel().body.translateAndRotate(stack);
        stack.translate(0f, 0.24f, 0.155f);
        place(stack, p, 0f, 0f);
        for (int side = -1; side <= 1; side += 2) {
            stack.pushPose();
            stack.translate(side * 0.07f, 0f, 0f);
            // Both wings are swept backwards (towards +Z).
            stack.mulPose(Axis.YP.rotationDegrees(-side * sweep));
            final int s = side;
            switch (p.variant) {
                case 1 -> soft(f, p, b -> featherWing(b, s, rgb, rgb2, t, p.glow));
                case 2 -> soft(f, p, b -> energyWing(b, s, rgb, rgb2, t, p.glow));
                case 3 -> soft(f, p, b -> crystalWing(b, s, rgb, rgb2, t, p.glow));
                case 4 -> soft(f, p, b -> neonWing(b, s, rgb, rgb2, t, p.glow));
                default -> {
                    int tint = p.color.isEmpty() ? 0xFFFFFF : rgb;
                    draw(f, RenderTypes.entityTranslucentEmissive(WING), p.alpha, b -> {
                        float inner = -s * ROOT_U * WING_SIZE, outer = s * (1f - ROOT_U) * WING_SIZE;
                        float top = -ROOT_V * WING_SIZE, bottom = (1f - ROOT_V) * WING_SIZE;
                        b.image(inner, top, outer, bottom, 0f, 0f, 1f, argb(240, tint));
                    });
                }
            }
            stack.popPose();
        }
        stack.popPose();
    }

    private static void featherWing(Brush b, int s, int rgb, int tip, float t, float glow) {
        for (int row = 0; row < 2; row++) {
            int count = row == 0 ? 11 : 8;
            float z = row * 0.012f;
            for (int i = 0; i < count; i++) {
                float k = (float) i / (count - 1);
                double a = Math.toRadians(-48 + 112 * k) + Math.sin(t * 0.09 + i * 0.5) * 0.025;
                float len = (row == 0 ? 1.05f : 0.6f) * (1f - 0.5f * k * k);
                float dx = s * (float) Math.cos(a), dy = (float) Math.sin(a);
                float nx = -(float) Math.sin(a) * s, ny = (float) Math.cos(a);
                float w = 0.075f - 0.025f * k;
                float mx = dx * len * 0.65f, my = dy * len * 0.65f;
                int root = argb(235, row == 0 ? rgb : lerp(rgb, tip, 0.5f));
                int end = argb(220, tip);
                b.quad(0f, 0f, z, root, mx + nx * w, my + ny * w, z, root, dx * len, dy * len, z, end,
                    mx - nx * w, my - ny * w, z, root);
                int quill = argb((int) (90 * glow), mix(tip, 0.5f));
                b.line(0f, 0f, z, dx * len * 0.9f, dy * len * 0.9f, z, 0.006f, quill, quill);
            }
        }
    }

    private static void energyWing(Brush b, int s, int rgb, int rgb2, float t, float glow) {
        float px = 0f, py = 0f;
        for (int i = 0; i < 7; i++) {
            float k = i / 6f;
            double a = Math.toRadians(-50 + 105 * k);
            float pulse = 1f + 0.08f * (float) Math.sin(t * 0.22 + i * 1.1);
            float len = (1.15f - 0.55f * k * k) * pulse;
            float x = s * (float) Math.cos(a) * len, y = (float) Math.sin(a) * len;
            int c = lerp(rgb, rgb2, k);
            b.beam(s * 0.06f, 0f, 0f, x, y, 0f, 0.014f, c, glow);
            if (i > 0) {
                // A faint membrane between neighbouring rays.
                int edge = argb((int) (46 * Math.min(1.6f, glow + 0.3f)), c);
                int centre = argb(20, c);
                b.quad(0f, 0f, 0f, centre, px, py, 0f, edge, x, y, 0f, edge, 0f, 0f, 0f, centre);
            }
            px = x;
            py = y;
        }
    }

    private static void crystalWing(Brush b, int s, int rgb, int rgb2, float t, float glow) {
        for (int i = 0; i < 8; i++) {
            float k = i / 7f;
            double a = Math.toRadians(-52 + 100 * k);
            float r = 0.62f - 0.18f * k * k;
            float bob = (float) Math.sin(t * 0.1 + i * 0.8) * 0.025f;
            float x = s * (float) Math.cos(a) * r, y = (float) Math.sin(a) * r + bob;
            float big = 0.24f - 0.13f * k;
            int c = lerp(rgb, rgb2, k);
            b.crystal(x * 1.35f, y * 1.35f, 0f, 0.05f, big, c, 225);
            b.crystal(x * 0.7f, y * 0.7f, 0.02f, 0.03f, big * 0.55f, rgb2, 200);
            int soft = argb((int) (45 * glow), c);
            b.line(s * 0.05f, 0f, 0f, x * 1.35f, y * 1.35f, 0f, 0.01f, soft, soft);
        }
    }

    private static final float[][] NEON_OUTLINE = {
        {0.04f, -0.02f}, {0.28f, -0.34f}, {0.62f, -0.55f}, {1.08f, -0.62f}, {0.94f, -0.34f}, {1.0f, -0.16f},
        {0.74f, -0.08f}, {0.82f, 0.14f}, {0.52f, 0.14f}, {0.54f, 0.38f}, {0.24f, 0.22f}, {0.04f, 0.04f},
    };

    private static void neonWing(Brush b, int s, int rgb, int rgb2, float t, float glow) {
        int n = NEON_OUTLINE.length;
        for (int i = 0; i < n - 1; i++) {
            float[] a = NEON_OUTLINE[i], c = NEON_OUTLINE[i + 1];
            float flow = 0.5f + 0.5f * (float) Math.sin(t * 0.15f - i * 0.6f);
            b.beam(s * a[0], a[1], 0f, s * c[0], c[1], 0f, 0.012f, lerp(rgb, rgb2, flow), glow);
        }
        for (int i : new int[] {3, 5, 7, 9}) {
            float[] a = NEON_OUTLINE[i];
            b.beam(s * 0.05f, 0f, 0f, s * a[0] * 0.86f, a[1] * 0.86f, 0f, 0.006f, rgb2, glow * 0.6f);
        }
    }

    // ---------------------------------------------------------------- cape

    private static float capeZ(float k, float walk, float t) {
        return k * (0.05f + 0.55f * walk) + (float) Math.sin(t * 0.15f + k * 4f) * 0.03f * k;
    }

    /** A cloth that waves and lifts while walking, with an optional pattern and glowing edges. */
    private void cape(Frame f, VisualsConfig cfg) {
        Part p = StudioConfig.part(Element.CAPE);
        float walk = f.walk();
        float t = f.time() * p.speed;
        int rgb = p.rgb(f.theme()), rgb2 = p.rgb2(mix(rgb, 0.55f));
        boolean art = cfg.capeDesign == VisualsConfig.CapeDesign.WINVISUALS;
        PoseStack stack = f.stack();
        stack.pushPose();
        getParentModel().body.translateAndRotate(stack);
        // Just behind the chestplate. The cloth has to write depth (cutout, not translucent): armour is drawn
        // after it, and would otherwise paint over a cape that is in front of it.
        stack.translate(0f, 0.02f, 0.215f);
        place(stack, p, 0f, 0f);
        int parts = 12;
        float half = art ? 0.3f : 0.28f, height = art ? 0.96f : 0.95f;
        RenderType cloth = p.alpha < 0.99f ? RenderTypes.entityTranslucentEmissive(art ? CAPE : WHITE)
            : RenderTypes.entityCutoutNoCull(art ? CAPE : WHITE);
        draw(f, cloth, p.alpha, b -> {
            for (int i = 0; i < parts; i++) {
                float k0 = (float) i / parts, k1 = (float) (i + 1) / parts;
                float z0 = capeZ(k0, walk, t), z1 = capeZ(k1, walk, t);
                if (art) {
                    int c = argb(255, p.color.isEmpty() ? 0xFFFFFF : rgb);
                    // Seen from behind, +X is on the viewer's left, so u runs against x.
                    b.vertex(-half, k0 * height, z0, 1f, k0, c);
                    b.vertex(half, k0 * height, z0, 0f, k0, c);
                    b.vertex(half, k1 * height, z1, 0f, k1, c);
                    b.vertex(-half, k1 * height, z1, 1f, k1, c);
                    b.vertex(-half, k1 * height, z1, 1f, k1, c);
                    b.vertex(half, k1 * height, z1, 0f, k1, c);
                    b.vertex(half, k0 * height, z0, 0f, k0, c);
                    b.vertex(-half, k0 * height, z0, 1f, k0, c);
                } else {
                    int c = argb(255, i == parts - 1 ? rgb2 : lerp(0, rgb, 1f - k0 * 0.45f));
                    b.quad(-half, k0 * height, z0, half, k0 * height, z0, half, k1 * height, z1, -half, k1 * height, z1, c);
                }
            }
        });
        if (p.variant > 0 || p.edge) {
            soft(f, p, b -> {
                float lift = 0.006f;
                float glowA = Math.min(1f, 0.55f + 0.3f * p.glow);
                if (p.edge) {
                    int c = argb((int) (255 * glowA), rgb2), soft = argb((int) (60 * p.glow), rgb2);
                    for (int i = 0; i < parts; i++) {
                        float k0 = (float) i / parts, k1 = (float) (i + 1) / parts;
                        float z0 = capeZ(k0, walk, t) + lift, z1 = capeZ(k1, walk, t) + lift;
                        for (float x : new float[] {-half, half}) {
                            b.line(x, k0 * height, z0, x, k1 * height, z1, 0.012f, c, c);
                            b.line(x, k0 * height, z0, x, k1 * height, z1, 0.032f, soft, soft);
                        }
                    }
                    float end = capeZ(1f, walk, t) + lift;
                    b.line(-half, height, end, half, height, end, 0.014f, c, c);
                    b.line(-half, height, end, half, height, end, 0.036f, soft, soft);
                }
                if (p.variant > 0) capePattern(b, p, rgb2, half, height, walk, t);
            });
        }
        stack.popPose();
    }

    /** Patterns are made of small cells, so they bend together with the cloth. */
    private static void capePattern(Brush b, Part p, int rgb, float half, float height, float walk, float t) {
        int cols = 10, rows = 16;
        for (int row = 0; row < rows; row++) {
            float k0 = (float) row / rows, k1 = (float) (row + 1) / rows;
            float z0 = capeZ(k0, walk, t) + 0.005f, z1 = capeZ(k1, walk, t) + 0.005f;
            for (int col = 0; col < cols; col++) {
                int a = switch (p.variant) {
                    case 1 -> (row + col) % 5 < 2 ? 130 : 0;                                   // diagonal stripes
                    case 2 -> Math.abs(col - 4.5f) <= (row % 5) + 0.5f && row % 5 < 4 ? 140 : 0; // triangles
                    case 3 -> Math.abs(col % 5 - 2) + Math.abs(row % 5 - 2) == 2 ? 170 : 0;     // diamonds
                    default -> (int) (20 + 120 * Math.pow(Math.max(0,
                        Math.sin(col * 0.35 + row * 0.5 - t * 0.14)), 4));                      // shimmer
                };
                if (a == 0) continue;
                int c = argb((int) (a * Math.min(1.6f, p.glow)), p.variant == 4 ? mix(rgb, 0.3f) : rgb);
                float x0 = -half + 2f * half * col / cols, x1 = -half + 2f * half * (col + 1) / cols;
                b.quad(x0, k0 * height, z0, x1, k0 * height, z0, x1, k1 * height, z1, x0, k1 * height, z1, c);
            }
        }
    }

    // ---------------------------------------------------------------- back decorations

    private void back(Frame f, Part p) {
        int rgb = p.rgb(f.theme()), rgb2 = p.rgb2(mix(rgb, 0.55f));
        float t = f.time() * p.speed;
        PoseStack stack = f.stack();
        stack.pushPose();
        getParentModel().body.translateAndRotate(stack);
        // Behind the cape, and further away while it is lifted by walking.
        stack.translate(0f, 0.28f, 0.3f + 0.2f * f.walk());
        place(stack, p, 0f, 0f);
        float glow = p.glow;
        soft(f, p, b -> {
            switch (p.variant) {
                case 1 -> { // floating shards in a fan
                    for (int i = 0; i < 7; i++) {
                        double a = Math.PI * (1.08 + 0.14 * i);
                        float bob = (float) Math.sin(t * 0.1 + i * 0.9) * 0.025f;
                        float x = (float) Math.cos(a) * 0.46f, y = (float) Math.sin(a) * 0.46f + 0.08f + bob;
                        b.crystal(x, y, 0f, 0.045f, 0.16f - 0.02f * Math.abs(i - 3), i % 2 == 0 ? rgb : rgb2, 230);
                        int soft = argb((int) (50 * glow), rgb);
                        b.line(0f, 0.08f, 0f, x, y, 0f, 0.006f, soft, soft);
                    }
                    b.crystal(0f, 0.08f, 0f, 0.07f, 0.1f, rgb2, 240);
                }
                case 2 -> { // turning wire construction
                    for (int shell = 0; shell < 2; shell++) {
                        float r = shell == 0 ? 0.34f : 0.18f;
                        double a = t * (shell == 0 ? 0.045 : -0.08);
                        float c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r;
                        float[][] ring = {{c, 0, s}, {-s, 0, c}, {-c, 0, -s}, {s, 0, -c}};
                        int col = shell == 0 ? rgb : rgb2;
                        for (int i = 0; i < 4; i++) {
                            float[] u = ring[i], v = ring[(i + 1) % 4];
                            float uz = u[2] * 0.4f, vz = v[2] * 0.4f;
                            b.beam(u[0], 0f, uz, v[0], 0f, vz, 0.008f, col, glow);
                            b.beam(0f, -r, 0f, u[0], 0f, uz, 0.008f, col, glow);
                            b.beam(0f, r, 0f, u[0], 0f, uz, 0.008f, col, glow);
                        }
                    }
                }
                case 3 -> { // glowing W emblem in a ring
                    float k = 1f + 0.04f * (float) Math.sin(t * 0.12);
                    float[][] w = {{0.2f, -0.13f}, {0.11f, 0.13f}, {0f, -0.04f}, {-0.11f, 0.13f}, {-0.2f, -0.13f}};
                    for (int i = 0; i < w.length - 1; i++) {
                        b.beam(w[i][0] * k, w[i][1] * k, 0f, w[i + 1][0] * k, w[i + 1][1] * k, 0f, 0.022f, rgb, glow);
                    }
                    b.polygon(0f, 0f, 0f, 0.31f * k, 32, 0f, 0.008f, argb(220, rgb2));
                    b.polygon(0f, 0f, 0f, 0.36f * k, 6, t * 0.02f, 0.006f, argb((int) (100 * glow), rgb2));
                }
                default -> { // rune seal
                    float turn = t * 0.03f;
                    b.polygon(0f, 0f, 0f, 0.38f, 40, turn, 0.009f, argb(230, mix(rgb, 0.35f)));
                    b.polygon(0f, 0f, 0f, 0.38f, 40, turn, 0.028f, argb((int) (50 * glow), rgb));
                    b.polygon(0f, 0f, 0.003f, 0.29f, 3, -turn, 0.007f, argb(220, rgb2));
                    b.polygon(0f, 0f, 0.003f, 0.29f, 3, -turn + (float) (Math.PI / 3), 0.007f, argb(220, rgb2));
                    b.polygon(0f, 0f, 0f, 0.11f, 20, turn, 0.008f, argb(230, rgb));
                    for (int i = 0; i < 8; i++) {
                        double a = -turn * 1.5 + Math.PI * 2 * i / 8;
                        float x = (float) Math.cos(a) * 0.46f, y = (float) Math.sin(a) * 0.46f;
                        b.polygon(x, y, 0f, 0.035f, 3 + i % 3, turn * 2, 0.006f, argb(230, i % 2 == 0 ? rgb : rgb2));
                    }
                }
            }
        });
        stack.popPose();
    }

    // ---------------------------------------------------------------- mask, aura

    /** A half mask over the lower face with glowing stripes. */
    private static void mask(Frame f, Part p) {
        int rgb = p.rgb(0x15151A), stripe = p.rgb2(f.theme());
        f.stack().pushPose();
        place(f.stack(), p, -0.11f, -0.3f);
        float pulse = p.speed == 1f ? 1f : 0.75f + 0.25f * (float) Math.sin(f.time() * 0.12f * p.speed);
        int a = (int) (255 * pulse);
        soft(f, p, b -> {
            flat(b, -0.27f, -0.22f, 0.27f, -0.01f, -0.322f, argb(245, rgb));
            flat(b, -0.2f, -0.16f, -0.05f, -0.13f, -0.327f, argb(a, stripe));
            flat(b, 0.05f, -0.16f, 0.2f, -0.13f, -0.327f, argb(a, stripe));
            flat(b, -0.14f, -0.07f, 0.14f, -0.05f, -0.327f, argb(a, mix(stripe, 0.4f)));
        });
        f.stack().popPose();
    }

    private static void flat(Brush b, float x0, float y0, float x1, float y1, float z, int color) {
        b.quad(x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z, color);
    }

    private static void aura(Frame f, VisualsConfig cfg, Part p) {
        int rgb = p.rgb(f.theme()), rgb2 = p.rgb2(mix(rgb, 0.4f));
        float t = f.time() * p.speed;
        float k = p.extra, glow = p.glow;
        int layers = p.layers;
        f.stack().pushPose();
        place(f.stack(), p, 0.7f, 0f);
        soft(f, p, b -> {
            if ((layers & StudioConfig.AURA_BASE) != 0) baseAura(b, cfg.auraStyle, rgb, t, k, glow);
            if ((layers & StudioConfig.AURA_ORBITS) != 0) {
                for (int i = 0; i < 3; i++) {
                    float a = t * 0.06f + i * 2.094f;
                    float x = (float) Math.cos(a) * 0.85f * k, z = (float) Math.sin(a) * 0.85f * k;
                    float y = 0.6f + (float) Math.sin(t * 0.04f + i * 2f) * 0.5f;
                    b.crystal(x, y, z, 0.04f, 0.04f, rgb2, 245);
                    int trail = argb((int) (110 * glow), rgb);
                    for (int s = 0; s < 6; s++) {
                        float a0 = a - s * 0.09f, a1 = a - (s + 1) * 0.09f;
                        b.line((float) Math.cos(a0) * 0.85f * k, y, (float) Math.sin(a0) * 0.85f * k,
                            (float) Math.cos(a1) * 0.85f * k, y, (float) Math.sin(a1) * 0.85f * k,
                            0.016f * (1f - s / 7f), trail, trail);
                    }
                }
            }
            if ((layers & StudioConfig.AURA_CRYSTALS) != 0) {
                for (int i = 0; i < 12; i++) {
                    float a = -t * 0.035f + i * 0.5236f;
                    float y = 1.25f + (float) Math.sin(t * 0.08f + i) * 0.04f;
                    b.crystal((float) Math.cos(a) * 0.66f * k, y, (float) Math.sin(a) * 0.66f * k,
                        0.035f, i % 2 == 0 ? 0.12f : 0.07f, i % 2 == 0 ? rgb : rgb2, 225);
                }
            }
            if ((layers & StudioConfig.AURA_SHAPES) != 0) {
                for (int i = 0; i < 5; i++) {
                    float a = t * 0.025f + i * 1.2566f;
                    float y = 0.1f + i * 0.3f + (float) Math.sin(t * 0.05f + i) * 0.08f;
                    float x = (float) Math.cos(a) * 0.78f * k, z = (float) Math.sin(a) * 0.78f * k;
                    b.polygon(x, y, z, 0.09f, 3 + i % 4, t * 0.06f + i, 0.007f, argb(235, i % 2 == 0 ? rgb : rgb2));
                }
            }
            if ((layers & StudioConfig.AURA_ARCS) != 0) {
                for (int arc = 0; arc < 3; arc++) {
                    float a = t * (0.11f + 0.02f * arc) + arc * 2.1f;
                    float y = 0.25f + arc * 0.45f;
                    float px = 0, py = 0, pz = 0;
                    for (int s = 0; s <= 9; s++) {
                        float an = a + s * 0.17f;
                        float jitter = (float) Math.sin(t * 0.9f + s * 2.7f + arc) * 0.045f;
                        float x = (float) Math.cos(an) * 0.6f * k, z = (float) Math.sin(an) * 0.6f * k, yy = y + jitter;
                        if (s > 0) b.beam(px, py, pz, x, yy, z, 0.008f, arc == 1 ? rgb2 : rgb, glow);
                        px = x;
                        py = yy;
                        pz = z;
                    }
                }
            }
        });
        f.stack().popPose();
    }

    private static void baseAura(Brush b, VisualsConfig.AuraStyle style, int rgb, float t, float k, float glow) {
        if (style == VisualsConfig.AuraStyle.ORBIT) {
            for (int i = 0; i < 7; i++) {
                float a = t * 0.09f + i * (float) (Math.PI * 2 / 7);
                float y = 0.7f + (float) Math.sin(t * 0.05f + i * 1.3f) * 0.65f;
                float x = (float) Math.cos(a) * 0.72f * k, z = (float) Math.sin(a) * 0.72f * k;
                b.box(x - 0.05f, y - 0.05f, z - 0.05f, x + 0.05f, y + 0.05f, z + 0.05f, mix(rgb, 0.4f), 255);
                b.box(x - 0.1f, y - 0.1f, z - 0.1f, x + 0.1f, y + 0.1f, z + 0.1f, rgb, (int) (70 * glow));
            }
        } else if (style == VisualsConfig.AuraStyle.HELIX) {
            for (int strand = 0; strand < 2; strand++) {
                for (int i = 0; i < 18; i++) {
                    float n = (float) i / 17f;
                    float a = t * 0.08f + n * 9f + strand * (float) Math.PI;
                    float y = -0.2f + n * 1.65f;
                    float x = (float) Math.cos(a) * 0.62f * k, z = (float) Math.sin(a) * 0.62f * k;
                    float r = 0.028f + 0.02f * (1f - n);
                    b.box(x - r, y - r, z - r, x + r, y + r, z + r, mix(rgb, strand == 0 ? 0.35f : 0.1f), 235);
                    b.box(x - r * 2f, y - r * 2f, z - r * 2f, x + r * 2f, y + r * 2f, z + r * 2f, rgb, (int) (50 * glow));
                }
            }
        } else {
            for (int i = 0; i < 2; i++) {
                float y = 0.55f + (float) Math.sin(t * 0.07f + i * Math.PI) * 0.85f;
                b.torus(y, 0.62f * k, 0.014f, argb(210, mix(rgb, 0.35f)));
                b.torus(y, 0.62f * k, 0.045f, argb((int) (45 * glow), rgb));
            }
        }
    }

    // ---------------------------------------------------------------- hats, glasses, glow

    private void hat(Frame f, VisualsConfig.HatStyle style, Part p) {
        PoseStack stack = f.stack();
        stack.pushPose();
        place(stack, p, HEAD_TOP, 0f);
        switch (style) {
            case CONE -> { // a wide see-through cone with a bright rim
                int rgb = p.rgb(f.theme()), rim = p.rgb2(rgb);
                float tipY = HEAD_TOP - 0.25f, rimY = HEAD_TOP + 0.04f, radius = 0.58f;
                soft(f, p, b -> {
                    int tip = argb(175, mix(rgb, 0.35f)), edge = argb(85, rgb);
                    for (int i = 0; i < 64; i++) {
                        double a0 = Math.PI * 2 * i / 64, a1 = Math.PI * 2 * (i + 1) / 64;
                        float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
                        float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                        b.vertex(0, tipY, 0, 0.5f, 0.5f, tip);
                        b.vertex(x0, rimY, z0, 0.5f, 0.5f, edge);
                        b.vertex(x1, rimY, z1, 0.5f, 0.5f, edge);
                        b.vertex(0, tipY, 0, 0.5f, 0.5f, tip);
                    }
                    b.torus(rimY, radius, 0.011f, argb(255, mix(rim, 0.4f)));
                    b.torus(rimY, radius, 0.032f, argb((int) (60 * p.glow), rim));
                });
            }
            case SANTA -> {
                int main = p.rgb(RED), trim = p.rgb2(WHITE_RGB);
                soft(f, p, b -> {
                    float rim = HEAD_TOP + 0.02f;
                    b.tube(rim - 0.07f, 0f, 0.36f, rim + 0.03f, 0f, 0.36f, trim);
                    b.disc(rim - 0.07f, 0f, 0.36f, trim);
                    float[] r = {0.34f, 0.25f, 0.16f, 0.07f};
                    for (int k = 0; k < 3; k++) {
                        b.tube(rim - 0.07f - k * 0.14f, k * k * 0.035f, r[k],
                            rim - 0.07f - (k + 1) * 0.14f, (k + 1) * (k + 1) * 0.035f, r[k + 1], main);
                    }
                    float ty = rim - 0.07f - 0.42f, tz = 9 * 0.035f;
                    b.box(-0.06f, ty - 0.07f, tz - 0.06f, 0.06f, ty + 0.05f, tz + 0.06f, trim, 255);
                });
            }
            case TOP_HAT -> {
                int main = p.rgb(0x15151A), band = p.rgb2(0xB01E2A);
                soft(f, p, b -> {
                    float rim = HEAD_TOP + 0.02f;
                    b.tube(rim - 0.03f, 0f, 0.38f, rim + 0.02f, 0f, 0.38f, main);
                    b.disc(rim - 0.03f, 0f, 0.38f, main);
                    b.disc(rim + 0.02f, 0f, 0.38f, lerp(main, 0, 0.35f));
                    b.tube(rim - 0.42f, 0f, 0.215f, rim - 0.03f, 0f, 0.215f, main);
                    b.disc(rim - 0.42f, 0f, 0.215f, mix(main, 0.07f));
                    b.tube(rim - 0.12f, 0f, 0.222f, rim - 0.03f, 0f, 0.222f, band);
                });
            }
            case PROPELLER -> {
                int a = p.rgb(0xE23B3B), c = p.rgb2(0x2F6FE0);
                soft(f, p, b -> {
                    float top = HEAD_TOP - 0.14f, bottom = HEAD_TOP + 0.01f;
                    b.box(-0.28f, top, -0.28f, 0f, bottom, 0f, a, 255);
                    b.box(0f, top, -0.28f, 0.28f, bottom, 0f, c, 255);
                    b.box(-0.28f, top, 0f, 0f, bottom, 0.28f, 0xF2C230, 255);
                    b.box(0f, top, 0f, 0.28f, bottom, 0.28f, 0x35B84F, 255);
                    b.box(-0.2f, bottom - 0.03f, -0.5f, 0.2f, bottom, -0.28f, c, 255);
                    b.box(-0.03f, top - 0.05f, -0.03f, 0.03f, top, 0.03f, WHITE_RGB, 255);
                });
                stack.pushPose();
                stack.translate(0f, HEAD_TOP - 0.2f, 0f);
                stack.mulPose(Axis.YP.rotationDegrees(f.time() * p.speed * (22f + 30f * f.walk())));
                soft(f, p, b -> {
                    b.box(-0.34f, -0.012f, -0.035f, 0.34f, 0.012f, 0.035f, WHITE_RGB, 255);
                    b.box(-0.035f, -0.012f, -0.34f, 0.035f, 0.012f, 0.34f, a, 255);
                });
                stack.popPose();
            }
        }
        stack.popPose();
    }

    /** Glasses on the front of the face. Head space: y down, the face is at z = -0.25. */
    private static void glasses(Frame f, VisualsConfig.GlassesStyle style, Part p) {
        f.stack().pushPose();
        place(f.stack(), p, -0.24f, -0.29f);
        soft(f, p, b -> {
            float z0 = -0.31f, z1 = -0.28f;
            switch (style) {
                case PIXEL -> {
                    int frame = p.rgb(0x0E0E10), shine = p.rgb2(0xFFFFFF);
                    b.box(-0.23f, -0.29f, z0, -0.02f, -0.19f, z1, frame, 255);
                    b.box(0.02f, -0.29f, z0, 0.23f, -0.19f, z1, frame, 255);
                    b.box(-0.03f, -0.29f, z0, 0.03f, -0.26f, z1, frame, 255);
                    b.box(-0.28f, -0.29f, z0, -0.23f, -0.26f, z1, frame, 255);
                    b.box(0.23f, -0.29f, z0, 0.28f, -0.26f, z1, frame, 255);
                    b.box(-0.29f, -0.29f, -0.31f, -0.25f, -0.26f, 0.05f, frame, 255);
                    b.box(0.25f, -0.29f, -0.31f, 0.29f, -0.26f, 0.05f, frame, 255);
                    b.box(-0.2f, -0.27f, z0 - 0.005f, -0.14f, -0.25f, z0, shine, 255);
                    b.box(0.05f, -0.27f, z0 - 0.005f, 0.11f, -0.25f, z0, shine, 255);
                }
                case ROUND -> {
                    int frame = p.rgb(0xE8C15B), glass = p.rgb2(0x6FB8FF);
                    for (int side = -1; side <= 1; side += 2) {
                        b.polygon(side * 0.125f, -0.235f, z0, 0.095f, 24, 0f, 0.012f, argb(255, frame));
                        b.lens(side * 0.125f, -0.235f, z0, 0.092f, argb(70, glass));
                    }
                    b.box(-0.03f, -0.245f, z0 - 0.01f, 0.03f, -0.225f, z0 + 0.01f, frame, 255);
                    b.box(-0.255f, -0.245f, z0, -0.225f, -0.225f, 0.05f, frame, 255);
                    b.box(0.225f, -0.245f, z0, 0.255f, -0.225f, 0.05f, frame, 255);
                }
                case HEART -> {
                    int main = p.rgb(0xF2457A), shine = p.rgb2(0xFF9FC4);
                    String[] heart = {".X.X.", "XXXXX", ".XXX.", "..X.."};
                    float px = 0.04f;
                    for (int side = -1; side <= 1; side += 2) {
                        float cx = side * 0.125f - 2.5f * px, cy = -0.33f;
                        for (int row = 0; row < heart.length; row++) {
                            for (int col = 0; col < 5; col++) {
                                if (heart[row].charAt(col) != 'X') continue;
                                b.box(cx + col * px, cy + row * px, z0, cx + (col + 1) * px, cy + (row + 1) * px, z1,
                                    row == 0 && col < 2 ? shine : main, 255);
                            }
                        }
                    }
                    b.box(-0.03f, -0.3f, z0, 0.03f, -0.28f, z1, main, 255);
                }
                default -> {}
            }
        });
        f.stack().popPose();
    }

    private static final float[][] SHELLS = {
        {-0.25f, -0.5f, -0.25f, 0.25f, 0f, 0.25f},               // head
        {-0.25f, 0f, -0.125f, 0.25f, 0.75f, 0.125f},             // body
        {-0.1875f, -0.125f, -0.125f, 0.0625f, 0.625f, 0.125f},   // right arm
        {-0.0625f, -0.125f, -0.125f, 0.1875f, 0.625f, 0.125f},   // left arm
        {-0.125f, 0f, -0.125f, 0.125f, 0.75f, 0.125f},           // legs
        {-0.125f, 0f, -0.125f, 0.125f, 0.75f, 0.125f},
    };

    /** Soft shells around every body part: a glow that follows the silhouette. */
    private void glow(Frame f, Part p) {
        PlayerModel model = getParentModel();
        ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        int rgb = p.rgb(f.theme()), outer = p.rgb2(rgb);
        float pulse = p.speed == 1f ? 1f : 0.8f + 0.2f * (float) Math.sin(f.time() * 0.1f * p.speed);
        float strength = p.glow * pulse;
        for (int i = 0; i < parts.length; i++) {
            float[] s = SHELLS[i];
            f.stack().pushPose();
            parts[i].translateAndRotate(f.stack());
            soft(f, p, b -> {
                // Thin and faint: a haze around the silhouette, not a coat over the skin.
                float[] margin = {0.03f, 0.065f, 0.11f};
                int[] alpha = {20, 11, 6};
                for (int layer = 0; layer < margin.length; layer++) {
                    float g = margin[layer] * p.extra;
                    b.box(s[0] - g, s[1] - g, s[2] - g, s[3] + g, s[4] + g, s[5] + g,
                        mix(layer == 0 ? rgb : outer, 0.3f), (int) (alpha[layer] * strength));
                }
            });
            f.stack().popPose();
        }
    }
}
