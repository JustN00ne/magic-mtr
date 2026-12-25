package org.justnoone.jme.block;

import org.justnoone.jme.util.CrossingGateMotion;

/**
 * Client only: where the arm of a crossing gate or of a level crossing's barriers is, animated while drawing.
 */
final class CrossingArmAnimation {

    private final CrossingGateMotion motion = new CrossingGateMotion();
    private boolean started;
    private long lastNanos;

    /**
     * Advances the animation to now.
     *
     * @return how far the arm is lowered (0 = up, 1 = down)
     */
    float update(boolean lowered) {
        final long now = System.nanoTime();
        if (!started) {
            // An arm coming into view is drawn where it is, not animated from the top.
            started = true;
            motion.snap(lowered);
        } else {
            motion.update(lowered, Math.min(1, (now - lastNanos) / 1E9F));
        }
        lastNanos = now;
        return motion.getFraction();
    }
}
