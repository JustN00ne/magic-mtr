package org.justnoone.jme.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CrossingAngleTest {

    @Test
    void facesThePlayerInAll16Directions() {
        for (int turns = -2; turns <= 2; turns++) {
            for (int i = 0; i < 16; i++) {
                final float yaw = i * 22.5F + turns * 360;
                for (final float wobble : new float[]{-11, 0, 11}) {
                    final int step = CrossingAngle.stepFacing(yaw + wobble);
                    final float front = CrossingAngle.quarterTurns(step) * 90 + (CrossingAngle.isDiagonal(step) ? 45 : 0) + CrossingAngle.halfDiagonal(step) * 22.5F;
                    assertEquals((i * 22.5F + 180) % 360, front, 1E-4);
                    assertEquals(front, CrossingAngle.quarterTurns(step) * 90 + CrossingAngle.turn(step) * 22.5F, 1E-4);
                }
            }
        }
    }
}
