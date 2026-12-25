package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.brain.NetworkMemory;
import org.justnoone.jme.passengers.brain.PassengerProfile;
import org.justnoone.jme.passengers.brain.TravelRanges;
import org.justnoone.jme.passengers.config.CrowdConfig;

/**
 * The passengers' "minds" (MAGIC 1.7.0): profiles, the travel ranges the server set, and what they remember of the
 * network. Kept apart from the movement code, which only carries out the journeys chosen here.
 */
public final class Passengers {

    private static volatile TravelRanges ranges = TravelRanges.DEFAULT;
    private static final NetworkMemory MEMORY = new NetworkMemory();

    private Passengers() {
    }

    public static TravelRanges ranges() {
        return ranges;
    }

    /** Set from the server's magic.json ({@code passengers_*}); {@code null} restores the defaults. */
    public static void setRanges(TravelRanges serverRanges) {
        ranges = serverRanges == null ? TravelRanges.DEFAULT : serverRanges;
    }

    public static NetworkMemory memory() {
        return MEMORY;
    }

    public static PassengerProfile profile(long seed) {
        final CrowdConfig cfg = CrowdConfig.get();
        final double elderly = Math.max(0, cfg.elderlyShare);
        final double tourist = Math.max(0, cfg.touristShare);
        final double student = Math.max(0, cfg.youngShare);
        final double impatient = Math.max(0, cfg.impatientShare);
        final double accessibility = Math.max(0, cfg.accessibilityShare);
        final double commuter = Math.max(0.05, 1 - elderly - tourist - student - impatient - accessibility);
        // In PassengerProfile.Personality order.
        return PassengerProfile.of(seed, new double[]{commuter, tourist, elderly, student, impatient, accessibility}, ranges);
    }
}
