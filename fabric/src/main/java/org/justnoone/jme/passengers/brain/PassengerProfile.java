package org.justnoone.jme.passengers.brain;

import org.justnoone.jme.passengers.util.Hash;

/**
 * Who a passenger is, as far as choosing a journey goes: a personality, the weights it gives to each part of a
 * journey, and how far it usually travels.
 * <p>
 * Everything here comes from the passenger's seed, so every player's client gives the same passenger the same
 * profile. The personality only sets the starting weights; each passenger then gets its own variation, so two
 * commuters can still choose different routes.
 */
public final class PassengerProfile {

    /** Personalities and what they mostly care about. */
    public enum Personality {
        /** Travel time and reliability. */
        COMMUTER(1.3, 0.8, 0.8, 0.5, 1.4, 1.0),
        /** Simple journeys (few transfers), little hurry. */
        TOURIST(0.6, 1.6, 0.9, 0.7, 0.6, 0.6),
        /** Few transfers and short walks. */
        ELDERLY(0.6, 1.8, 1.8, 1.2, 0.8, 0.8),
        /** Travel time (cost is not modelled: MTR fares are not known to passengers). */
        STUDENT(1.2, 0.7, 0.6, 0.4, 0.7, 0.9),
        /** Waiting. */
        IMPATIENT(1.0, 0.9, 0.7, 0.6, 0.9, 2.0),
        /** Step-free, short and simple journeys. */
        ACCESSIBILITY(0.6, 1.7, 2.2, 1.4, 0.9, 0.8);

        final double time;
        final double transfers;
        final double walking;
        final double crowding;
        final double reliability;
        final double waiting;

        Personality(double time, double transfers, double walking, double crowding, double reliability, double waiting) {
            this.time = time;
            this.transfers = transfers;
            this.walking = walking;
            this.crowding = crowding;
            this.reliability = reliability;
            this.waiting = waiting;
        }
    }

    /** How far from where it starts a passenger usually goes. */
    public enum Range {
        LOCAL, REGIONAL, UNLIMITED
    }

    public final long seed;
    public final Personality personality;
    public final Range range;
    /** Weights of U(a) = -wT*T - wX*X - wW*W - wC*C + wR*R - wQ*Q (Q: expected wait). */
    public final double wTime;
    public final double wTransfers;
    public final double wWalking;
    public final double wCrowding;
    public final double wReliability;
    public final double wWaiting;

    private PassengerProfile(long seed, Personality personality, Range range) {
        this.seed = seed;
        this.personality = personality;
        this.range = range;
        // +-35% around the personality's weights, different for each weight.
        this.wTime = personality.time * vary(seed, 1);
        this.wTransfers = personality.transfers * vary(seed, 2);
        this.wWalking = personality.walking * vary(seed, 3);
        this.wCrowding = personality.crowding * vary(seed, 4);
        this.wReliability = personality.reliability * vary(seed, 5);
        this.wWaiting = personality.waiting * vary(seed, 6);
    }

    private static double vary(long seed, long salt) {
        return 0.65 + 0.7 * Hash.unit(seed, 91_000L + salt);
    }

    /**
     * The profile of the passenger with this seed.
     *
     * @param shares the share of each personality, in {@link Personality} order (they need not add up to 1)
     */
    public static PassengerProfile of(long seed, double[] shares, TravelRanges ranges) {
        return new PassengerProfile(seed, pickPersonality(seed, shares), ranges.pick(seed));
    }

    static Personality pickPersonality(long seed, double[] shares) {
        final Personality[] all = Personality.values();
        double total = 0;
        for (int i = 0; i < all.length && i < shares.length; i++) {
            total += Math.max(0, shares[i]);
        }
        if (total <= 0) {
            return Personality.COMMUTER;
        }
        double pick = Hash.unit(seed, 91_100L) * total;
        for (int i = 0; i < all.length && i < shares.length; i++) {
            pick -= Math.max(0, shares[i]);
            if (pick < 0) {
                return all[i];
            }
        }
        return Personality.COMMUTER;
    }

    /** Whether the passenger avoids stairs and escalators where it can (it takes lifts). */
    public boolean stepFree() {
        return personality == Personality.ACCESSIBILITY;
    }

    @Override
    public String toString() {
        return personality + "/" + range + String.format(" wT=%.2f wX=%.2f wW=%.2f wC=%.2f wR=%.2f wQ=%.2f",
                wTime, wTransfers, wWalking, wCrowding, wReliability, wWaiting);
    }
}
