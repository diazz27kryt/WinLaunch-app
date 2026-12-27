package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The custom outline of the block under the crosshair. Depth tested like the rest of the world. */
public final class WorldExtras {
    private WorldExtras() {}

    private static long outlines = 0;

    public static long outlines() {
        return outlines;
    }

    public static boolean customOutline() {
        VisualsConfig cfg = VisualsConfig.get();
        return cfg.enabled && cfg.blockOutline;
    }

    public static void render() {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!customOutline() || mc.level == null || mc.player == null || mc.gui.hud.isHidden() || mc.player.isSpectator()
            || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        VoxelShape shape = state.getShape(mc.level, pos);
        if (state.isAir() || shape.isEmpty()) return;
        AABB b = shape.bounds().move(pos).inflate(0.003);
        int rgb = Palette.pick(cfg.outlineColorSource, cfg.outlineColor, 0xFFFFFF, mc.level.getGameTime(), 0f);
        int color = 0xFF000000 | rgb;
        float width = 2.5f * cfg.outlineWidth;

        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        double part = cfg.outlineStyle == VisualsConfig.OutlineStyle.CORNERS ? 0.25 : 1.0;
        for (int i = 0; i < 8; i++) {
            Vec3 from = new Vec3(xs[i & 1], ys[(i >> 1) & 1], zs[(i >> 2) & 1]);
            for (int axis = 0; axis < 3; axis++) {
                // Full edges are drawn once; corner pieces start from both ends.
                if (part == 1.0 && ((i >> axis) & 1) != 0) continue;
                int j = i ^ (1 << axis);
                Vec3 to = new Vec3(xs[j & 1], ys[(j >> 1) & 1], zs[(j >> 2) & 1]);
                Gizmos.line(from, from.lerp(to, part), color, width);
            }
        }
        if (cfg.outlineStyle == VisualsConfig.OutlineStyle.FILLED) {
            GizmoStyle fill = GizmoStyle.fill(0x40000000 | rgb);
            for (int axis = 0; axis < 3; axis++) {
                for (int side = 0; side < 2; side++) {
                    int u = (axis + 1) % 3, w = (axis + 2) % 3;
                    Vec3[] v = new Vec3[4];
                    for (int k = 0; k < 4; k++) {
                        int bits = (side << axis) | (((k == 1 || k == 2) ? 1 : 0) << u) | ((k >= 2 ? 1 : 0) << w);
                        v[k] = new Vec3(xs[bits & 1], ys[(bits >> 1) & 1], zs[(bits >> 2) & 1]);
                    }
                    Gizmos.rect(v[0], v[1], v[2], v[3], fill);
                }
            }
        }
        outlines++;
    }
}
