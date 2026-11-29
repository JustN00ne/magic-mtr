package org.justnoone.jme.client.render;

import org.justnoone.jme.config.JmeConfig;
import org.mtr.mapping.mapper.MinecraftClientHelper;

/**
 * How far, in blocks, MAGIC's block entity renderers are drawn from the camera.
 * <p>
 * MTR's {@code BlockEntityRenderer.getRenderDistance2()} falls back to vanilla's {@code getRenderDistance()}, which is
 * 64 blocks, so crossings, gates and signals vanished at 64 blocks however far the client's render distance was. This
 * follows the client's render distance instead (chunks x 16, from {@link MinecraftClientHelper#getRenderDistance()}),
 * never less than {@link JmeConfig#BLOCK_ENTITY_RENDER_DISTANCE_MIN} and never more than
 * {@link JmeConfig#blockEntityRenderDistanceMax()} ({@code block_entity_render_distance_max} in {@code magic.json},
 * 128 by default).
 * <p>
 * Most of these renderers draw beyond their block (gate booms, tall signals), so Minecraft does not cull them: they
 * would be drawn every frame even behind the player. {@link #isBehindCamera} lets them skip themselves there.
 */
public final class MagicBlockEntityRenderDistance {

    private MagicBlockEntityRenderDistance() {
    }

    public static int blocks() {
        final int max = Math.max(JmeConfig.BLOCK_ENTITY_RENDER_DISTANCE_MIN, JmeConfig.blockEntityRenderDistanceMax());
        int clientBlocks;
        try {
            clientBlocks = MinecraftClientHelper.getRenderDistance() * 16;
        } catch (Throwable ignored) {
            clientBlocks = max;
        }
        return Math.max(JmeConfig.BLOCK_ENTITY_RENDER_DISTANCE_MIN, Math.min(max, clientBlocks));
    }

    /**
     * Whether a model around the block (reaching at most {@code radius} blocks from the block's centre) is entirely
     * behind the camera, so it cannot be on screen. Only the half of space behind the camera is ruled out, which is
     * safe for any field of view.
     */
    public static boolean isBehindCamera(org.mtr.mapping.holder.BlockPos pos, double radius) {
        try {
            final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
            if (client == null || client.gameRenderer == null) {
                return false;
            }
            final net.minecraft.client.render.Camera camera = client.gameRenderer.getCamera();
            if (camera == null) {
                return false;
            }
            final net.minecraft.util.math.Vec3d eye = camera.getPos();
            final double yaw = Math.toRadians(camera.getYaw());
            final double pitch = Math.toRadians(camera.getPitch());
            final double cosPitch = Math.cos(pitch);
            final double lookX = -Math.sin(yaw) * cosPitch;
            final double lookY = -Math.sin(pitch);
            final double lookZ = Math.cos(yaw) * cosPitch;
            final double dx = pos.getX() + 0.5 - eye.x;
            final double dy = pos.getY() + 0.5 - eye.y;
            final double dz = pos.getZ() + 0.5 - eye.z;
            return dx * lookX + dy * lookY + dz * lookZ < -radius;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
