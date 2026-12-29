package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/**
 * Win Visuals own particle: full-bright, tinted, with smooth fade, twinkle and spin.
 * It is added straight to the particle engine, so no particle type has to be registered
 * and nothing is sent to or required from the server.
 */
public final class GlowParticle extends SingleQuadParticle {
    public enum Shape {
        STAR("star"), SPARKLE("sparkle"), GLOW("glow"), RING("ring"),
        HEART("heart"), CRYSTAL("crystal"), SNOWFLAKE("snowflake"), BOLT("bolt"), FLAME("flame"), SMOKE("smoke"), CROSS("cross"), CUBE("cube"),
        /** Puff of the explosion atlas; the real sprite is picked per particle (blast_rRcC). */
        BLAST("blast_r1c0"),
        /** Soft dark mark lying on the ground. */
        SCORCH("glow");

        private final Identifier id;

        Shape(String name) {
            id = Identifier.fromNamespaceAndPath("winvisuals", name);
        }
    }

    private static final int FULL_BRIGHT = 0xF000F0;
    /** Turns the camera-facing quad so that it lies on the ground, front side up. */
    private static final FacingCameraMode FLAT =
        (rotation, camera, partialTick) -> rotation.rotationX((float) (-Math.PI / 2));

    private final Shape shape;
    private final float baseSize;
    private final float baseAlpha;
    private final float spin;
    private final float fade;
    private final float phase;
    private boolean counted = true;

    private GlowParticle(ClientLevel level, Shape shape, TextureAtlasSprite sprite, double x, double y, double z,
                         int rgb, float size, int life, float alpha, float gravity, float friction, float fade) {
        super(level, x, y, z, sprite);
        this.shape = shape;
        this.baseSize = size;
        this.baseAlpha = alpha;
        this.lifetime = Math.max(2, life);
        this.hasPhysics = false;
        this.gravity = gravity;
        this.friction = friction;
        this.fade = fade;
        this.xd = 0;
        this.yd = 0;
        this.zd = 0;
        this.quadSize = size;
        this.phase = level.random.nextFloat() * 6.2832f;
        boolean spins = shape == Shape.STAR || shape == Shape.SPARKLE || shape == Shape.CROSS
            || shape == Shape.CRYSTAL || shape == Shape.SNOWFLAKE || shape == Shape.CUBE || shape == Shape.BLAST;
        this.spin = spins ? (level.random.nextFloat() - 0.5f) * (shape == Shape.SPARKLE || shape == Shape.STAR ? 0.25f : shape == Shape.CUBE ? 0.35f : shape == Shape.BLAST ? 0.03f : 0.12f) : 0f;
        // Bolts keep a random fixed angle so a burst of them looks like scattered sparks.
        this.roll = spins ? phase : (shape == Shape.BOLT ? phase : 0f);
        this.oRoll = this.roll;
        setColor(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
        setAlpha(alpha);
    }

    /** Spawns one particle. {@code size} is half of the quad width in blocks. */
    public static void spawn(ClientLevel level, Shape shape, double x, double y, double z,
                             double vx, double vy, double vz, int rgb, float size, int life, float alpha) {
        spawn(level, shape, x, y, z, vx, vy, vz, rgb, size, life, alpha, 0f, 0.88f, 1.8f);
    }

    /**
     * Spawns one particle with its own physics. {@code gravity} is like vanilla (negative rises), {@code friction}
     * the share of the speed kept each tick and {@code fade} how fast the alpha drops towards the end of the life.
     * The global size, speed and lifetime of the menu are applied here.
     */
    public static void spawn(ClientLevel level, Shape shape, double x, double y, double z,
                             double vx, double vy, double vz, int rgb, float size, int life, float alpha,
                             float gravity, float friction, float fade) {
        spawn(level, shape, null, x, y, z, vx, vy, vz, rgb, size, life, alpha, gravity, friction, fade);
    }

    /** Same, with an explicit sprite name (file name in textures/particle) instead of the one of the shape. */
    public static void spawn(ClientLevel level, Shape shape, String sprite, double x, double y, double z,
                             double vx, double vy, double vz, int rgb, float size, int life, float alpha,
                             float gravity, float friction, float fade) {
        Minecraft mc = Minecraft.getInstance();
        VisualsConfig cfg = VisualsConfig.get();
        // Nothing is created for places too far away to be worth drawing.
        double far = cfg.effectDistance;
        if (mc.gameRenderer.getMainCamera().position().distanceToSqr(x, y, z) > far * far) return;
        // Rings are few and cheap; everything else is thinned out when the game is struggling.
        if (shape == Shape.RING ? PerfGovernor.particles() >= cfg.maxParticles : !PerfGovernor.allowParticle(level.random)) return;
        if (shape != Shape.RING) size *= cfg.particleSize;
        life = Math.max(2, Math.round(life * cfg.particleLifetime));
        Identifier spriteId = sprite == null ? shape.id : Identifier.fromNamespaceAndPath("winvisuals", sprite);
        TextureAtlasSprite tex = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES).getSprite(spriteId);
        GlowParticle particle = new GlowParticle(level, shape, tex, x, y, z, rgb, size, life, alpha, gravity, friction, fade);
        particle.xd = vx * cfg.particleSpeed;
        particle.yd = vy * cfg.particleSpeed;
        particle.zd = vz * cfg.particleSpeed;
        mc.particleEngine.add(particle);
        PerfGovernor.particleSpawned();
    }

    @Override
    public void tick() {
        super.tick();
        if (counted && !isAlive()) {
            counted = false;
            PerfGovernor.particleRemoved();
        }
        oRoll = roll;
        roll += spin;
        float left = 1f - (float) age / lifetime;
        // Hold the brightness, then fade out smoothly.
        setAlpha(baseAlpha * (shape == Shape.SMOKE ? 0.55f : 1f) * Math.max(0f, Math.min(1f, left * fade)));
    }

    @Override
    public float getQuadSize(float partialTick) {
        float k = Math.min(1f, (age + partialTick) / lifetime);
        switch (shape) {
            case RING: {
                float out = 1f - (1f - k) * (1f - k) * (1f - k); // fast start, soft stop
                return baseSize * (0.2f + 0.8f * out);
            }
            case GLOW:
                return baseSize * (1f - 0.75f * k);
            case SMOKE:
                return baseSize * (0.6f + 0.9f * k);
            case FLAME:
                return baseSize * (1f - 0.7f * k);
            case BLAST: {
                float out = 1f - (1f - k) * (1f - k);
                return baseSize * (0.3f + 0.7f * out);
            }
            case SCORCH:
                return baseSize * Math.min(1f, (age + partialTick) / 6f);
            case CUBE:
                return baseSize * Math.min(1f, (age + partialTick) / 2f) * (1f - 0.45f * k * k);
            case HEART: {
                float pop = Math.min(1f, (age + partialTick) / 4f);
                return baseSize * pop * (1f + 0.08f * (float) Math.sin((age + partialTick) * 0.5f + phase)) * (1f - 0.35f * k);
            }
            default: {
                float pop = Math.min(1f, (age + partialTick) / 3f);
                float twinkle = 0.85f + 0.15f * (float) Math.sin((age + partialTick) * 0.9f + phase);
                return baseSize * pop * twinkle * (1f - 0.5f * k);
            }
        }
    }

    @Override
    public FacingCameraMode getFacingCameraMode() {
        return shape == Shape.RING || shape == Shape.SCORCH ? FLAT : super.getFacingCameraMode();
    }

    @Override
    protected int getLightColor(float partialTick) {
        return FULL_BRIGHT;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }
}
