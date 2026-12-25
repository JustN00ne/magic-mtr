package org.justnoone.jme.util;

/**
 * The 16 directions (22.5° steps, like MTR's rail nodes) crossing equipment is placed in, kept free of Minecraft classes
 * so it can be unit tested. A step counts clockwise seen from above from south, like Minecraft's yaw.
 */
public final class CrossingAngle {

    public static final float STEP_DEGREES = 22.5F;
    public static final int STEPS_PER_QUARTER = 4;
    private static final int STEPS = 16;

    private CrossingAngle() {
    }

    /**
     * The direction that faces a player looking along {@code playerYaw}, as a step from 0 to 15.
     */
    public static int stepFacing(float playerYaw) {
        return Math.floorMod(Math.round((playerYaw + 180) / STEP_DEGREES), STEPS);
    }

    /**
     * The block's facing: quarter turns clockwise from south.
     */
    public static int quarterTurns(int step) {
        return step / STEPS_PER_QUARTER;
    }

    /**
     * The steps left over from the facing (0 to 3).
     */
    public static int turn(int step) {
        return step % STEPS_PER_QUARTER;
    }

    /**
     * Whether the leftover steps include 45°.
     */
    public static boolean isDiagonal(int step) {
        return turn(step) >= 2;
    }

    /**
     * 1 if the leftover steps include 22.5°, else 0.
     */
    public static int halfDiagonal(int step) {
        return step % 2;
    }
}
