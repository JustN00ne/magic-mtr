package org.justnoone.jme.rail;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks how long each train has been standing still away from a platform, and says when it counts as jammed and
 * when it moves again. Free of MTR and Minecraft classes so it can be unit tested; {@link JamAlerts} feeds it.
 * <p>
 * Time is the simulation's own ({@code millisElapsed} of each simulation step), so a paused server does not make
 * trains look jammed. A train counts as standing while its rail progress stays the same; moving even a little
 * starts the count again.
 */
public final class JamTracker {

    public enum Event {
        NONE,
        /** The train has just reached the jam threshold (reported once per stop). */
        JAMMED,
        /** A train that was reported jammed has moved again. */
        CLEARED
    }

    private static final double SAME_PLACE_METERS = 0.01;
    /** Entries not updated for this long (the train was removed, or its world unloaded) are dropped. */
    private static final long FORGET_AFTER_MILLIS = 60_000;

    private final Map<Long, Entry> entries = new ConcurrentHashMap<>();

    /**
     * A simulation step in which the train is standing still.
     *
     * @param awayFromPlatform false while the train stands at a platform (dwelling), or is driven manually: then it
     *                         is not counted, and a reported jam is cleared
     * @param thresholdMillis  how long it must stand before it counts as jammed
     * @param nowMillis        wall clock, only used to forget trains that are no longer simulated
     */
    public Event stopped(long vehicleId, double railProgress, long millisElapsed, boolean awayFromPlatform, long thresholdMillis, long nowMillis) {
        if (!awayFromPlatform) {
            return moved(vehicleId);
        }
        final Entry entry = entries.computeIfAbsent(vehicleId, id -> new Entry(railProgress));
        entry.lastSeenMillis = nowMillis;
        if (Math.abs(entry.railProgress - railProgress) > SAME_PLACE_METERS) {
            final boolean wasReported = entry.reported;
            entry.railProgress = railProgress;
            entry.stoppedMillis = 0;
            entry.reported = false;
            if (wasReported) {
                return Event.CLEARED;
            }
        }
        entry.stoppedMillis += Math.max(0, millisElapsed);
        if (!entry.reported && entry.stoppedMillis >= thresholdMillis) {
            entry.reported = true;
            return Event.JAMMED;
        }
        return Event.NONE;
    }

    /**
     * A simulation step in which the train is moving (or arrived at a platform).
     */
    public Event moved(long vehicleId) {
        final Entry entry = entries.remove(vehicleId);
        return entry != null && entry.reported ? Event.CLEARED : Event.NONE;
    }

    /**
     * How long the train has been standing in its current place, in simulation milliseconds (0 if not tracked).
     */
    public long stoppedMillis(long vehicleId) {
        final Entry entry = entries.get(vehicleId);
        return entry == null ? 0 : entry.stoppedMillis;
    }

    public void forgetStale(long nowMillis) {
        for (final Iterator<Entry> iterator = entries.values().iterator(); iterator.hasNext(); ) {
            if (nowMillis - iterator.next().lastSeenMillis > FORGET_AFTER_MILLIS) {
                iterator.remove();
            }
        }
    }

    public void clear() {
        entries.clear();
    }

    private static final class Entry {
        private double railProgress;
        private long stoppedMillis;
        private boolean reported;
        private long lastSeenMillis;

        private Entry(double railProgress) {
            this.railProgress = railProgress;
        }
    }
}
