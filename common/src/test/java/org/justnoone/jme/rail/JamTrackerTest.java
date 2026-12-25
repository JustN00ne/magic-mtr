package org.justnoone.jme.rail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JamTrackerTest {

    private static final long THRESHOLD = 180_000;

    @Test
    void reportsOnceWhenStandingAwayFromPlatformLongEnough() {
        final JamTracker tracker = new JamTracker();
        assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 500, 100_000, true, THRESHOLD, 0));
        assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 500, 79_999, true, THRESHOLD, 0));
        assertEquals(JamTracker.Event.JAMMED, tracker.stopped(1, 500, 1, true, THRESHOLD, 0));
        assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 500, 60_000, true, THRESHOLD, 0));
        assertEquals(240_000, tracker.stoppedMillis(1));
    }

    @Test
    void dwellingAtPlatformNeverCounts() {
        final JamTracker tracker = new JamTracker();
        for (int i = 0; i < 10; i++) {
            assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 500, 60_000, false, THRESHOLD, 0));
        }
        assertEquals(0, tracker.stoppedMillis(1));
    }

    @Test
    void movingStartsTheCountAgain() {
        final JamTracker tracker = new JamTracker();
        tracker.stopped(1, 500, 170_000, true, THRESHOLD, 0);
        assertEquals(JamTracker.Event.NONE, tracker.moved(1));
        assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 520, 170_000, true, THRESHOLD, 0));
        // Creeping forward to another place also restarts it.
        assertEquals(JamTracker.Event.NONE, tracker.stopped(1, 530, 170_000, true, THRESHOLD, 0));
        assertEquals(170_000, tracker.stoppedMillis(1));
    }

    @Test
    void reportedJamIsClearedWhenTheTrainMoves() {
        final JamTracker tracker = new JamTracker();
        assertEquals(JamTracker.Event.JAMMED, tracker.stopped(1, 500, THRESHOLD, true, THRESHOLD, 0));
        assertEquals(JamTracker.Event.CLEARED, tracker.moved(1));
        assertEquals(JamTracker.Event.NONE, tracker.moved(1));

        assertEquals(JamTracker.Event.JAMMED, tracker.stopped(2, 500, THRESHOLD, true, THRESHOLD, 0));
        // Moved between two stopped steps (no moving step seen).
        assertEquals(JamTracker.Event.CLEARED, tracker.stopped(2, 600, 50, true, THRESHOLD, 0));

        assertEquals(JamTracker.Event.JAMMED, tracker.stopped(3, 500, THRESHOLD, true, THRESHOLD, 0));
        // Reached a platform or switched to manual driving.
        assertEquals(JamTracker.Event.CLEARED, tracker.stopped(3, 500, 50, false, THRESHOLD, 0));
    }

    @Test
    void trainsAreTrackedSeparately() {
        final JamTracker tracker = new JamTracker();
        tracker.stopped(1, 500, 100_000, true, THRESHOLD, 0);
        tracker.stopped(2, 500, 100_000, true, THRESHOLD, 0);
        tracker.moved(2);
        assertEquals(JamTracker.Event.JAMMED, tracker.stopped(1, 500, 80_000, true, THRESHOLD, 0));
        assertEquals(JamTracker.Event.NONE, tracker.stopped(2, 500, 80_000, true, THRESHOLD, 0));
    }

    @Test
    void forgetsTrainsNoLongerSimulated() {
        final JamTracker tracker = new JamTracker();
        tracker.stopped(1, 500, 100_000, true, THRESHOLD, 0);
        tracker.forgetStale(30_000);
        assertEquals(100_000, tracker.stoppedMillis(1));
        tracker.forgetStale(61_000);
        assertEquals(0, tracker.stoppedMillis(1));
    }
}
