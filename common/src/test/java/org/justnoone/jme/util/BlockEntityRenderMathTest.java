package org.justnoone.jme.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockEntityRenderMathTest {

    @Test
    void renderDistanceFollowsClientChunksWithinLimits() {
        // MinecraftClientHelper.getRenderDistance() is in chunks: 12 chunks = 192 blocks, capped by the default 128.
        assertEquals(128, BlockEntityRenderMath.renderDistanceBlocks(128, 12));
        // 6 chunks = 96 blocks, under the cap.
        assertEquals(96, BlockEntityRenderMath.renderDistanceBlocks(128, 6));
        // 2 chunks = 32 blocks, raised to vanilla's 64.
        assertEquals(64, BlockEntityRenderMath.renderDistanceBlocks(128, 2));
        // A larger cap lets the client's distance through.
        assertEquals(256, BlockEntityRenderMath.renderDistanceBlocks(512, 16));
        // A cap under 64 is never used.
        assertEquals(64, BlockEntityRenderMath.renderDistanceBlocks(10, 32));
        // Client distance unreadable: the cap.
        assertEquals(128, BlockEntityRenderMath.renderDistanceBlocks(128, -1));
    }

    @Test
    void withinDistanceMatchesVanillaTest() {
        assertTrue(BlockEntityRenderMath.isWithinDistance(100, 0, 0, 128));
        assertTrue(BlockEntityRenderMath.isWithinDistance(0, -100, 0, 128));
        assertFalse(BlockEntityRenderMath.isWithinDistance(128, 0, 0, 128));
        assertFalse(BlockEntityRenderMath.isWithinDistance(100, 60, 60, 128));
    }

    @Test
    void lookingSouthKeepsBlocksInFrontAtAnyDistanceAndHeight() {
        // Yaw 0, pitch 0: looking towards +z.
        for (final double distance : new double[]{5, 30, 31, 64, 100, 500}) {
            assertFalse(BlockEntityRenderMath.isBehindCamera(0, 0, distance, 0, 0, 3), "in front at " + distance);
            assertFalse(BlockEntityRenderMath.isBehindCamera(0, -40, distance, 0, 0, 3), "in front and below at " + distance);
            assertFalse(BlockEntityRenderMath.isBehindCamera(0, 40, distance, 0, 0, 3), "in front and above at " + distance);
            assertFalse(BlockEntityRenderMath.isBehindCamera(distance, 0, 0, 0, 0, 3), "to the side at " + distance);
            assertTrue(BlockEntityRenderMath.isBehindCamera(0, 0, -distance, 0, 0, 3), "behind at " + distance);
        }
    }

    @Test
    void yawFollowsMinecraftConvention() {
        // Yaw 90 looks west (-x), yaw -90 / 270 east (+x), yaw 180 north (-z).
        assertFalse(BlockEntityRenderMath.isBehindCamera(-50, 0, 0, 90, 0, 3));
        assertTrue(BlockEntityRenderMath.isBehindCamera(50, 0, 0, 90, 0, 3));
        assertFalse(BlockEntityRenderMath.isBehindCamera(50, 0, 0, -90, 0, 3));
        assertFalse(BlockEntityRenderMath.isBehindCamera(50, 0, 0, 270, 0, 3));
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, 0, -50, 180, 0, 3));
        assertTrue(BlockEntityRenderMath.isBehindCamera(0, 0, 50, 180, 0, 3));
    }

    @Test
    void pitchFollowsMinecraftConvention() {
        // Pitch 90 looks straight down, -90 straight up.
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, -50, 0, 0, 90, 3));
        assertTrue(BlockEntityRenderMath.isBehindCamera(0, 50, 0, 0, 90, 3));
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, 50, 0, 0, -90, 3));
        // Looking 45 degrees down at a block far ahead and far below.
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, -80, 80, 0, 45, 3));
        // Looking 60 degrees up: a block far ahead at the camera's height is still in front.
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, 0, 100, 0, -60, 3));
    }

    @Test
    void radiusKeepsModelsReachingPastTheCameraPlane() {
        // Block centre 2 blocks behind the camera's plane, model reaching 3 blocks: may still be on screen.
        assertFalse(BlockEntityRenderMath.isBehindCamera(0, 0, -2, 0, 0, 3));
        assertTrue(BlockEntityRenderMath.isBehindCamera(0, 0, -4, 0, 0, 3));
    }
}
