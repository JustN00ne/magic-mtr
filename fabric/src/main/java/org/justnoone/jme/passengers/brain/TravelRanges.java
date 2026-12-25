package org.justnoone.jme.passengers.brain;

import org.justnoone.jme.passengers.util.Hash;

/**
 * How far passengers travel: by default 60% stay within 5 km (5000 blocks) of where they start, 30% within 15 km and
 * 10% have no limit. Set by the server ({@code passengers_*} in magic.json) and sent to clients.
 * <p>
 * The radius is a habit, not a wall: a destination beyond it is chosen much less often, but it can still be chosen.
 */
public final class TravelRanges {

    public static final TravelRanges DEFAULT = new TravelRanges(0.6, 5000, 0.3, 15000);

    /** How much less likely a destination beyond the passenger's radius is. */
    static final double OUTSIDE_FACTOR = 0.04;

    public final double localShare;
    public final double localRadius;
    public final double regionalShare;
    public final double regionalRadius;

    public TravelRanges(double localShare, double localRadius, double regionalShare, double regionalRadius) {
        this.localShare = clamp(localShare);
        this.regionalShare = Math.min(clamp(regionalShare), 1 - this.localShare);
        this.localRadius = Math.max(16, localRadius);
        this.regionalRadius = Math.max(this.localRadius, regionalRadius);
    }

    private static double clamp(double value) {
        return Double.isNaN(value) ? 0 : Math.max(0, Math.min(1, value));
    }

    public PassengerProfile.Range pick(long seed) {
        final double u = Hash.unit(seed, 91_200L);
        if (u < localShare) {
            return PassengerProfile.Range.LOCAL;
        }
        return u < localShare + regionalShare ? PassengerProfile.Range.REGIONAL : PassengerProfile.Range.UNLIMITED;
    }

    public double radius(PassengerProfile.Range range) {
        switch (range) {
            case LOCAL:
                return localRadius;
            case REGIONAL:
                return regionalRadius;
            default:
                return Double.POSITIVE_INFINITY;
        }
    }

    /** Multiplier for a destination {@code distance} blocks away, for a passenger with this range. */
    public double destinationFactor(PassengerProfile.Range range, double distance) {
        return distance <= radius(range) ? 1 : OUTSIDE_FACTOR;
    }
}
