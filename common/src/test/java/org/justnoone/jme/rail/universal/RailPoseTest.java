package org.justnoone.jme.rail.universal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The format of the saved rail pose must not change, so existing worlds load unchanged.
 */
class RailPoseTest {

    @Test
    void readsVersion1Pose() {
        // Offsets of both ends, half gauge, pitch at both ends, roll at both ends.
        final RailPose pose = RailPose.decode("v1;0.5,0.0,-0.25,0.0,1.0,0.0;0.7175;2.0,-3.0;5.0,6.0");
        assertEquals(0.5, pose.offsetX1);
        assertEquals(-0.25, pose.offsetZ1);
        assertEquals(1.0, pose.offsetY2);
        assertEquals(0.7175, pose.halfGauge);
        assertEquals(2.0, pose.pitch1Degrees);
        assertEquals(-3.0, pose.pitch2Degrees);
        assertEquals(5.0, pose.roll1Degrees);
        assertEquals(6.0, pose.roll2Degrees);
        assertFalse(pose.hasRailTilt());
        assertTrue(pose.hasRoll());
    }

    @Test
    void readsVersion2PoseWithRailTilt() {
        final RailPose pose = RailPose.decode("v2;0.0,0.0,0.0,0.0,0.0,0.0;0.7175;0.0,0.0;0.0,0.0;-4.0,8.0,2.5,0.4");
        assertTrue(pose.hasRailTilt());
        assertEquals(-4.0, pose.railTiltStartDegrees);
        assertEquals(8.0, pose.railTiltMiddleDegrees);
        assertEquals(2.5, pose.railTiltEndDegrees);
        assertEquals(0.4, pose.railTiltMiddleFraction, 1e-9);
    }

    @Test
    void writesTheSameStringBack() {
        for (final String saved : new String[]{
                "v1;0.5,0.0,-0.25,0.0,1.0,0.0;0.7175;2.0,-3.0;5.0,6.0",
                "v2;0.0,0.0,0.0,0.0,0.0,0.0;1.0;0.0,0.0;0.0,0.0;-4.0,8.0,2.5,0.4",
        }) {
            assertEquals(saved, RailPose.decode(saved).encode());
        }
    }

    @Test
    void badOrMissingPoseIsDefault() {
        assertSame(RailPose.DEFAULT, RailPose.decode(null));
        assertSame(RailPose.DEFAULT, RailPose.decode(""));
        assertSame(RailPose.DEFAULT, RailPose.decode("v9;1,2,3"));
        assertSame(RailPose.DEFAULT, RailPose.decode("v1;not,numbers"));
    }
}
