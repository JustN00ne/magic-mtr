package org.justnoone.jme.client.render;

import org.justnoone.jme.config.JmeConfig;
import org.justnoone.jme.util.BlockEntityRenderMath;
import org.mtr.mapping.mapper.MinecraftClientHelper;

/**
 * How far, in blocks, MAGIC's block entity renderers are drawn from the camera.
 * <p>
 * MTR's {@code BlockEntityRenderer.getRenderDistance2()} falls back to vanilla's {@code getRenderDistance()}, which is
 * 64 blocks, so crossings, gates and signals vanished at 64 blocks however far the client's render distance was. This
 * follows the client's render distance instead (chunks x 16, from {@link MinecraftClientHelper#getRenderDistance()},
 * which returns chunks), never less than {@link JmeConfig#BLOCK_ENTITY_RENDER_DISTANCE_MIN} and never more than
 * {@link JmeConfig#blockEntityRenderDistanceMax()} ({@code block_entity_render_distance_max} in {@code magic.json},
 * 128 by default).
 * <p>
 * Most of these renderers draw beyond their block (gate booms, tall signals), so Minecraft does not cull them: they
 * would be drawn every frame even behind the player. {@link #isBehindCamera} lets them skip themselves there.
 * <p>
 * Other mods can still hide block entities before MAGIC's renderer runs: Sodium Extras' block entity distance culling
 * (MAGIC's block entities are exempt from it, see {@code SodiumExtrasWhitelistMixin}) and Entity Culling's occlusion
 * culling (blocks hidden behind other blocks, within 64 blocks). Start the game with
 * {@code -Dmagic.debugBlockEntityRender=true} to log, for each MAGIC OBJ block, its distance to the camera and why it
 * was or was not drawn (see {@link #debug}).
 */
public final class MagicBlockEntityRenderDistance {

    private static final boolean DEBUG = Boolean.getBoolean("magic.debugBlockEntityRender");
    private static final long DEBUG_INTERVAL_MILLIS = 2000;
    private static final java.util.Map<String, Long> DEBUG_LAST_LOGGED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("MAGIC");

    private MagicBlockEntityRenderDistance() {
    }

    public static int blocks() {
        int clientChunks;
        try {
            clientChunks = MinecraftClientHelper.getRenderDistance();
        } catch (Throwable ignored) {
            clientChunks = -1;
        }
        return BlockEntityRenderMath.renderDistanceBlocks(JmeConfig.blockEntityRenderDistanceMax(), clientChunks);
    }

    /**
     * Whether the block's centre is within {@link #blocks()} of the camera, as vanilla tests it.
     */
    public static boolean isInRenderDistance(org.mtr.mapping.holder.BlockPos pos, org.mtr.mapping.holder.Vector3d cameraPos) {
        return BlockEntityRenderMath.isWithinDistance(
                pos.getX() + 0.5 - cameraPos.getXMapped(),
                pos.getY() + 0.5 - cameraPos.getYMapped(),
                pos.getZ() + 0.5 - cameraPos.getZMapped(),
                blocks());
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
            return BlockEntityRenderMath.isBehindCamera(
                    pos.getX() + 0.5 - eye.x, pos.getY() + 0.5 - eye.y, pos.getZ() + 0.5 - eye.z,
                    camera.getYaw(), camera.getPitch(), radius);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isDebugEnabled() {
        return DEBUG;
    }

    /**
     * With {@code -Dmagic.debugBlockEntityRender=true}, logs one line per block and step at most every 2 seconds:
     * the block, its distance to the camera (total, horizontal and vertical), MAGIC's render distance and the decision.
     * A block that logs {@code in distance} but never {@code drawn} or {@code skipped} was hidden by another mod
     * before MAGIC's renderer ran.
     */
    public static void debug(String renderer, org.mtr.mapping.holder.BlockPos pos, String step, String decision) {
        if (!DEBUG) {
            return;
        }
        final String key = renderer + '|' + pos.getX() + ',' + pos.getY() + ',' + pos.getZ() + '|' + step;
        final long now = System.currentTimeMillis();
        final Long last = DEBUG_LAST_LOGGED.get(key);
        if (last != null && now - last < DEBUG_INTERVAL_MILLIS) {
            return;
        }
        DEBUG_LAST_LOGGED.put(key, now);
        if (DEBUG_LAST_LOGGED.size() > 4096) {
            DEBUG_LAST_LOGGED.clear();
        }
        try {
            final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
            final net.minecraft.util.math.Vec3d eye = client.gameRenderer.getCamera().getPos();
            final double dx = pos.getX() + 0.5 - eye.x;
            final double dy = pos.getY() + 0.5 - eye.y;
            final double dz = pos.getZ() + 0.5 - eye.z;
            LOGGER.info("[MAGIC render] {} at {} {} {}: {} {} (distance {} blocks, horizontal {}, vertical {}; MAGIC draws up to {})",
                    renderer, pos.getX(), pos.getY(), pos.getZ(), step, decision,
                    String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(dx * dx + dy * dy + dz * dz)),
                    String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(dx * dx + dz * dz)),
                    String.format(java.util.Locale.ROOT, "%+.1f", dy),
                    blocks());
        } catch (Throwable ignored) {
        }
    }
}
