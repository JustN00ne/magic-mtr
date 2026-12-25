package org.justnoone.jme.passengers.sim;

/**
 * How someone walking gives way to one person near them. Works on plain numbers, so it can be tested without a world.
 * <p>
 * People who meet face to face both keep to their right and never both stop; people already inside each other are pulled
 * apart, one of them (the lower seed) walking on.
 */
final class Steering {

    /** Closer than this, two people are standing in each other. */
    static final double OVERLAP = 0.3;
    /** With less sideways room than this it is not clear on which side to pass: both keep right. */
    private static final double NARROW = 0.15;

    private Steering() {
    }

    /** The other person: where they are from here, and where they are going. */
    static final class Other {
        double offsetX, offsetZ;
        /** The direction they last walked in, also while they stand. */
        double dirX, dirZ;
        double speed;
        boolean moving;
        /** On their way somewhere, not waiting. */
        boolean walking;
        /** Waiting for something: they will not move out of the way. */
        boolean standing;
        long seed;
    }

    /**
     * @param out {share of the full speed, sideways x, sideways z}: changed by this person
     */
    static void avoid(double[] out, long seed, double dirX, double dirZ, double personal, boolean squeeze, double lookAhead, double maxSpeed, Other other) {
        final double d2 = other.offsetX * other.offsetX + other.offsetZ * other.offsetZ;
        final boolean first = seed < other.seed;
        if (d2 < 1.0E-6) {
            // In exactly the same place: one to the right, one to the left of the one who walks on.
            final double away = first ? 0.6 : -0.6;
            final double baseX = first ? dirX : other.dirX;
            final double baseZ = first ? dirZ : other.dirZ;
            out[1] += -baseZ * away;
            out[2] += baseX * away;
            return;
        }

        final double d = Math.sqrt(d2);
        final double nx = other.offsetX / d;
        final double nz = other.offsetZ / d;
        final boolean faceToFace = other.walking && other.dirX * dirX + other.dirZ * dirZ < -0.3;
        if (d < personal) {
            final double f = (personal - d) / personal;
            double pushX = -nx * f * 1.2;
            double pushZ = -nz * f * 1.2;
            if (faceToFace || other.walking && d < OVERLAP) {
                // Only apart sideways: pushed back, they would walk into each other again and again.
                final double back = pushX * dirX + pushZ * dirZ;
                if (back < 0) {
                    pushX -= back * dirX;
                    pushZ -= back * dirZ;
                }
            }
            out[1] += pushX;
            out[2] += pushZ;
        }

        final double along = nx * dirX + nz * dirZ;
        if (along <= 0.55 || d >= lookAhead) {
            return;
        }
        final double otherAlong = other.moving ? other.dirX * dirX + other.dirZ * dirZ : -1.0;
        final boolean sameWay = otherAlong > 0.5;
        double factor = Math.max(0.0, d - personal) / (lookAhead - personal);
        if (sameWay) {
            factor = Math.max(factor, Math.min(1.0, other.speed / Math.max(1.0E-6, maxSpeed) * 0.95));
        }
        if (squeeze && (other.standing || other.walking)) {
            factor = Math.max(factor, 0.45);
        }
        final double sideways = 1.0 - Math.min(1.0, factor);
        if (faceToFace) {
            factor = Math.max(factor, 0.4);
        }
        if (first && other.walking && d < OVERLAP) {
            factor = Math.max(factor, 0.8);
        }
        out[0] = Math.min(out[0], Math.max(0.0, Math.min(1.0, factor)));

        final double perpDot = other.offsetX * -dirZ + other.offsetZ * dirX;
        final double side;
        if (faceToFace && Math.abs(perpDot) < NARROW) {
            side = 1.0;
        } else if (Math.abs(perpDot) < 0.05) {
            side = (seed & 1L) == 0L ? 1.0 : -1.0;
        } else {
            side = perpDot > 0.0 ? -1.0 : 1.0;
        }
        final double w = (sameWay ? 0.35 : 0.7) * sideways;
        out[1] += -dirZ * side * w;
        out[2] += dirX * side * w;
    }
}
