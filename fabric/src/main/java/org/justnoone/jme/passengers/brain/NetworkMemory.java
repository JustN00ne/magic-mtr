package org.justnoone.jme.passengers.brain;

import java.util.HashMap;
import java.util.Map;

/**
 * What passengers remember of the network: how long they waited for each line compared with how often it should
 * come, and the lines that stopped running while they waited for them.
 * <p>
 * Memories fade (half-life {@link #HALF_LIFE_MILLIS}), so one bad journey does not decide a passenger's choices for
 * good. This memory is kept by each client for the passengers it simulates, and it is lost when the game closes.
 */
public final class NetworkMemory {

    public static final long HALF_LIFE_MILLIS = 20L * 60 * 1000;

    private static final class Record {
        /** Faded sums of observed "on time" scores (0..1) and of their weights. */
        double score;
        double weight;
        long updated;
    }

    private final Map<Long, Record> routes = new HashMap<>();
    private final Clock clock;

    /** Time source, replaceable in tests. */
    public interface Clock {
        long millis();
    }

    public NetworkMemory() {
        this(System::currentTimeMillis);
    }

    public NetworkMemory(Clock clock) {
        this.clock = clock;
    }

    public synchronized void clear() {
        routes.clear();
    }

    /**
     * A passenger waited {@code waitedSeconds} for a train of {@code routeId}, which normally comes every
     * {@code headwaySeconds}. Waiting up to a headway is on time; three headways or more is a bad experience.
     */
    public synchronized void recordWait(long routeId, double waitedSeconds, double headwaySeconds) {
        final double headway = Math.max(30, headwaySeconds);
        final double lateness = Math.max(0, waitedSeconds - headway) / (2 * headway);
        record(routeId, 1 - Math.min(1, lateness));
    }

    /** A line stopped running (cancelled, sent to the depot) while a passenger waited for it. */
    public synchronized void recordCancelled(long routeId) {
        record(routeId, 0);
    }

    private void record(long routeId, double onTime) {
        final Record r = fade(routes.computeIfAbsent(routeId, k -> new Record()));
        r.score += onTime;
        r.weight += 1;
        if (routes.size() > 4096) {
            routes.clear();
        }
    }

    private Record fade(Record r) {
        final long now = clock.millis();
        if (r.updated != 0 && now > r.updated) {
            final double f = Math.pow(0.5, (now - r.updated) / (double) HALF_LIFE_MILLIS);
            r.score *= f;
            r.weight *= f;
        }
        r.updated = now;
        return r;
    }

    /**
     * 0 to 1. A line nobody remembers anything about is trusted (0.9); each memory moves it towards what was seen,
     * the more so the more there are.
     */
    public synchronized double reliability(long routeId) {
        final Record r = routes.get(routeId);
        if (r == null) {
            return 0.9;
        }
        fade(r);
        final double prior = 2;
        return (0.9 * prior + r.score) / (prior + r.weight);
    }
}
