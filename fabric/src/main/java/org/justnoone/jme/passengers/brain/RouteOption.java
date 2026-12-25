package org.justnoone.jme.passengers.brain;

import java.util.Collections;
import java.util.List;

/**
 * One way of making a journey, with what a passenger weighs when choosing it. The legs are kept as an opaque list so
 * that this package has no tie to the simulation or to Minecraft.
 *
 * @param <L> the simulation's leg type
 */
public final class RouteOption<L> {

    public final List<L> legs;
    /** Minutes on board, estimated from the stops passed. */
    public final double rideMinutes;
    public final int transfers;
    /** Minutes walking between platforms when changing. */
    public final double walkMinutes;
    /** Minutes expected waiting on platforms (first boarding and changes). */
    public final double waitMinutes;
    /** 0 (empty) to 1 (full) on the busiest platform where the passenger boards. */
    public final double crowding;
    /** 0 (never on time) to 1 (always on time), from what passengers have seen of these lines. */
    public final double reliability;
    /** Whether every line of it is running now. */
    public final boolean running;

    public RouteOption(List<L> legs, double rideMinutes, int transfers, double walkMinutes, double waitMinutes, double crowding, double reliability, boolean running) {
        this.legs = Collections.unmodifiableList(legs);
        this.rideMinutes = rideMinutes;
        this.transfers = transfers;
        this.walkMinutes = walkMinutes;
        this.waitMinutes = waitMinutes;
        this.crowding = Math.max(0, Math.min(1, crowding));
        this.reliability = Math.max(0, Math.min(1, reliability));
        this.running = running;
    }

    public double totalMinutes() {
        return rideMinutes + walkMinutes + waitMinutes;
    }

    @Override
    public String toString() {
        return String.format("%d legs, ride %.1f min, %d changes, walk %.1f, wait %.1f, crowd %.2f, rel %.2f%s",
                legs.size(), rideMinutes, transfers, walkMinutes, waitMinutes, crowding, reliability, running ? "" : " (not running)");
    }
}
