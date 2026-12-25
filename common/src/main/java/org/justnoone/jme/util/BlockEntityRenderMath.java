package org.justnoone.jme.util;

/**
 * The arithmetic behind how far MAGIC's block entity renderers are drawn and when they skip themselves, kept free of
 * Minecraft classes so it can be unit tested (see {@code MagicBlockEntityRenderDistance} for the client side).
 */
public final class BlockEntityRenderMath {

    /**
     * Vanilla's block entity render distance, and the least MAGIC uses.
     */
    public static final int MIN_DISTANCE = 64;

    private BlockEntityRenderMath() {
    }

    /**
     * How far, in blocks, a MAGIC block entity is drawn.
     *
     * @param configuredMax       {@code block_entity_render_distance_max} from {@code magic.json}, in blocks
     * @param clientRenderChunks  the client's render distance option, in chunks (what
     *                            {@code MinecraftClientHelper.getRenderDistance()} returns), or a negative number if
     *                            it could not be read
     * @return the client's render distance in blocks, at least {@link #MIN_DISTANCE} and at most {@code configuredMax}
     */
    public static int renderDistanceBlocks(int configuredMax, int clientRenderChunks) {
        final int max = Math.max(MIN_DISTANCE, configuredMax);
        final int clientBlocks = clientRenderChunks < 0 ? max : clientRenderChunks * 16;
        return Math.max(MIN_DISTANCE, Math.min(max, clientBlocks));
    }

    /**
     * Whether a block's centre is within {@code distance} blocks of the camera (the same test as vanilla's
     * {@code BlockEntityRenderer.isInRenderDistance}).
     *
     * @param dx block centre minus camera, x
     * @param dy block centre minus camera, y
     * @param dz block centre minus camera, z
     */
    public static boolean isWithinDistance(double dx, double dy, double dz, int distance) {
        return dx * dx + dy * dy + dz * dz < (double) distance * distance;
    }

    /**
     * Whether a model reaching at most {@code radius} blocks from a block's centre lies entirely behind the camera.
     * Only the half of space behind the camera's plane is ruled out, which is safe for any field of view, any distance
     * and any height difference: a block in front of the camera, however far or however much above or below, is never
     * reported as behind.
     *
     * @param dx           block centre minus camera, x
     * @param dy           block centre minus camera, y
     * @param dz           block centre minus camera, z
     * @param yawDegrees   the camera's yaw as Minecraft gives it (0 looks south, +z; 90 looks west, -x)
     * @param pitchDegrees the camera's pitch as Minecraft gives it (positive looks down)
     */
    public static boolean isBehindCamera(double dx, double dy, double dz, double yawDegrees, double pitchDegrees, double radius) {
        final double yaw = Math.toRadians(yawDegrees);
        final double pitch = Math.toRadians(pitchDegrees);
        final double cosPitch = Math.cos(pitch);
        // Minecraft's look vector (Entity.getRotationVector): x = -sin(yaw)cos(pitch), y = -sin(pitch), z = cos(yaw)cos(pitch).
        final double lookX = -Math.sin(yaw) * cosPitch;
        final double lookY = -Math.sin(pitch);
        final double lookZ = Math.cos(yaw) * cosPitch;
        // Signed distance of the block centre along the view direction; the model reaches radius further at most.
        return dx * lookX + dy * lookY + dz * lookZ < -Math.abs(radius);
    }
}
