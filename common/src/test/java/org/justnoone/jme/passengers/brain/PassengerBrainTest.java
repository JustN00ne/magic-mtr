package org.justnoone.jme.passengers.brain;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerBrainTest {

    private static final double[] ONLY_COMMUTERS = {1, 0, 0, 0, 0, 0};
    private static final double[] ONLY_ELDERLY = {0, 0, 1, 0, 0, 0};

    private static RouteOption<String> option(String name, double ride, int transfers, double walk, double wait, double crowding, double reliability, boolean running) {
        return new RouteOption<>(Collections.singletonList(name), ride, transfers, walk, wait, crowding, reliability, running);
    }

    @Test
    void travelRangesFollowTheShares() {
        final TravelRanges ranges = TravelRanges.DEFAULT;
        int local = 0;
        int regional = 0;
        int unlimited = 0;
        for (long seed = 0; seed < 20000; seed++) {
            switch (ranges.pick(seed)) {
                case LOCAL:
                    local++;
                    break;
                case REGIONAL:
                    regional++;
                    break;
                default:
                    unlimited++;
            }
        }
        assertEquals(0.6, local / 20000.0, 0.02);
        assertEquals(0.3, regional / 20000.0, 0.02);
        assertEquals(0.1, unlimited / 20000.0, 0.02);
    }

    @Test
    void destinationsBeyondTheRadiusAreRareButPossible() {
        final TravelRanges ranges = TravelRanges.DEFAULT;
        assertEquals(1.0, ranges.destinationFactor(PassengerProfile.Range.LOCAL, 4999));
        final double outside = ranges.destinationFactor(PassengerProfile.Range.LOCAL, 5001);
        assertTrue(outside > 0 && outside < 0.1);
        assertEquals(1.0, ranges.destinationFactor(PassengerProfile.Range.REGIONAL, 14000));
        assertEquals(1.0, ranges.destinationFactor(PassengerProfile.Range.UNLIMITED, 1e9));
    }

    @Test
    void sharesAreClampedSoTheyNeverExceedOne() {
        final TravelRanges ranges = new TravelRanges(0.8, 5000, 0.8, 1000);
        assertEquals(0.2, ranges.regionalShare, 1e-9);
        assertEquals(5000, ranges.regionalRadius, 1e-9);
    }

    @Test
    void profilesAreTheSameOnEveryClient() {
        final PassengerProfile a = PassengerProfile.of(42, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        final PassengerProfile b = PassengerProfile.of(42, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        assertEquals(a.toString(), b.toString());
        assertEquals(PassengerProfile.Personality.COMMUTER, a.personality);
    }

    @Test
    void twoCommutersCanWeighTransfersDifferently() {
        boolean differ = false;
        final PassengerProfile first = PassengerProfile.of(1, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        for (long seed = 2; seed < 50 && !differ; seed++) {
            differ = Math.abs(PassengerProfile.of(seed, ONLY_COMMUTERS, TravelRanges.DEFAULT).wTransfers - first.wTransfers) > 0.2;
        }
        assertTrue(differ);
    }

    @Test
    void theDirectTrainWinsWhenItIsAlsoFast() {
        final PassengerProfile p = PassengerProfile.of(7, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        final RouteOption<String> direct = option("direct", 20, 0, 0, 2, 0.2, 0.9, true);
        final RouteOption<String> change = option("change", 19, 1, 1.5, 3, 0.2, 0.9, true);
        assertSame(direct, UtilityPlanner.choose(p, Arrays.asList(change, direct), 0, 0));
    }

    @Test
    void theElderlyAvoidChangesThatACommuterTakes() {
        // A much faster route with two changes against a slow direct one.
        final RouteOption<String> direct = option("direct", 30, 0, 0, 3, 0, 0.9, true);
        final RouteOption<String> fast = option("fast", 12, 2, 3, 4, 0, 0.9, true);
        final List<RouteOption<String>> options = Arrays.asList(direct, fast);
        int commutersFast = 0;
        int elderlyDirect = 0;
        for (long seed = 0; seed < 200; seed++) {
            if (UtilityPlanner.choose(PassengerProfile.of(seed, ONLY_COMMUTERS, TravelRanges.DEFAULT), options, 0, 0) == fast) {
                commutersFast++;
            }
            if (UtilityPlanner.choose(PassengerProfile.of(seed, ONLY_ELDERLY, TravelRanges.DEFAULT), options, 0, 0) == direct) {
                elderlyDirect++;
            }
        }
        assertTrue(commutersFast > 100, "commuters taking the fast route: " + commutersFast);
        assertTrue(elderlyDirect > 100, "elderly taking the direct route: " + elderlyDirect);
    }

    @Test
    void aLineThatIsNotRunningIsNeverChosen() {
        final PassengerProfile p = PassengerProfile.of(3, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        final RouteOption<String> cancelled = option("cancelled", 5, 0, 0, 1, 0, 1, false);
        final RouteOption<String> slow = option("slow", 60, 2, 5, 10, 1, 0.3, true);
        assertSame(slow, UtilityPlanner.choose(p, Arrays.asList(cancelled, slow), 0, 1));
        assertNull(UtilityPlanner.choose(p, Collections.singletonList(cancelled), 0, 0));
    }

    @Test
    void mistakesStayReasonable() {
        final RouteOption<String> best = option("best", 20, 0, 0, 2, 0, 0.9, true);
        final RouteOption<String> close = option("close", 21, 0, 0, 3, 0.1, 0.9, true);
        final RouteOption<String> awful = option("awful", 80, 3, 9, 20, 1, 0.1, true);
        int mistakes = 0;
        for (long seed = 0; seed < 500; seed++) {
            final PassengerProfile p = PassengerProfile.of(seed, ONLY_COMMUTERS, TravelRanges.DEFAULT);
            final RouteOption<String> chosen = UtilityPlanner.choose(p, Arrays.asList(best, close, awful), 0, 0.5);
            assertNotNull(chosen);
            assertFalse(chosen == awful);
            if (chosen == close) {
                mistakes++;
            }
        }
        assertTrue(mistakes > 150 && mistakes < 350, "mistakes: " + mistakes);
    }

    @Test
    void passengersDoNotSwitchBetweenEquivalentRoutes() {
        final PassengerProfile p = PassengerProfile.of(11, ONLY_COMMUTERS, TravelRanges.DEFAULT);
        final RouteOption<String> current = option("a", 20, 0, 0, 2, 0.3, 0.9, true);
        final RouteOption<String> sameish = option("b", 19.5, 0, 0, 2, 0.3, 0.9, true);
        assertFalse(UtilityPlanner.shouldSwitch(p, current, sameish));
        final RouteOption<String> cancelled = option("a", 20, 0, 0, 2, 0.3, 0.9, false);
        assertTrue(UtilityPlanner.shouldSwitch(p, cancelled, sameish));
    }

    @Test
    void memoryLearnsFromDelaysAndForgets() {
        final long[] now = {1_000_000};
        final NetworkMemory memory = new NetworkMemory(() -> now[0]);
        assertEquals(0.9, memory.reliability(5), 1e-9);
        for (int i = 0; i < 5; i++) {
            memory.recordCancelled(5);
        }
        assertTrue(memory.reliability(5) < 0.4);
        memory.recordWait(6, 60, 120);
        assertTrue(memory.reliability(6) > 0.9);
        now[0] += 10 * NetworkMemory.HALF_LIFE_MILLIS;
        assertTrue(memory.reliability(5) > 0.85, "faded: " + memory.reliability(5));
    }
}
