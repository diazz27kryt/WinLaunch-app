package ru.winlaunch.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import ru.winlaunch.visuals.mixin.PostChainAccessor;
import ru.winlaunch.visuals.mixin.PostPassAccessor;

/**
 * Directional motion blur through the vanilla post-effect system. The strength and direction come from how far the
 * camera turned since the last frame; no earlier frames are kept. The effect only softens the picture.
 */
public final class MotionBlur {
    private MotionBlur() {}

    private static final Identifier CHAIN = Identifier.fromNamespaceAndPath("winvisuals", "motion_blur");
    private static float lastYaw, lastPitch;
    private static boolean haveLast;
    private static float smoothX, smoothY;
    private static long applied;

    /** Frames in which the blur pass really ran (used by the game test). */
    public static long applied() {
        return applied;
    }

    public static void apply(GraphicsResourceAllocator allocator) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || !cfg.motionBlur || mc.level == null || mc.player == null) {
            haveLast = false;
            smoothX = smoothY = 0f;
            return;
        }
        float yaw = mc.gameRenderer.getMainCamera().yRot();
        float pitch = mc.gameRenderer.getMainCamera().xRot();
        if (!haveLast) {
            lastYaw = yaw;
            lastPitch = pitch;
            haveLast = true;
            return;
        }
        float dyaw = yaw - lastYaw;
        while (dyaw > 180f) dyaw -= 360f;
        while (dyaw < -180f) dyaw += 360f;
        float dpitch = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        // Degrees to picture units: roughly a 100 degree wide view, and a little over 60 high.
        float s = cfg.motionBlurStrength * 2.2f;
        float tx = -dyaw / 100f * s, ty = -dpitch / 60f * s;
        smoothX += (tx - smoothX) * 0.6f;
        smoothY += (ty - smoothY) * 0.6f;
        float len = (float) Math.sqrt(smoothX * smoothX + smoothY * smoothY);
        if (len < 0.0015f) return;
        float cap = 0.09f;
        float k = len > cap ? cap / len : 1f;
        PostChain chain = mc.getShaderManager().getPostChain(CHAIN, LevelTargetBundle.MAIN_TARGETS);
        if (chain == null) return;
        List<PostPass> passes = ((PostChainAccessor) chain).winvisuals$passes();
        if (passes.isEmpty()) return;
        Map<String, GpuBuffer> uniforms = ((PostPassAccessor) passes.get(0)).winvisuals$uniforms();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder b = Std140Builder.onStack(stack, 16);
            b.putVec4(smoothX * k, smoothY * k, 0f, 0f);
            GpuBuffer fresh = RenderSystem.getDevice().createBuffer(() -> "winvisuals motion blur", GpuBuffer.USAGE_UNIFORM, b.get());
            GpuBuffer old = uniforms.put("BlurConfig", fresh);
            if (old != null) old.close();
        }
        chain.process(mc.getMainRenderTarget(), allocator);
        applied++;
    }
}
