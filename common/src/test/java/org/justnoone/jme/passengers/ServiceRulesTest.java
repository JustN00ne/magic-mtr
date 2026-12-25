package org.justnoone.jme.passengers;

import org.junit.jupiter.api.Test;
import org.justnoone.jme.passengers.sim.ServiceRules;
import org.justnoone.jme.passengers.sim.ServiceRules.TrainState;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceRulesTest {

    private static final long ROUTE = 7;
    private static final long PLATFORM = 20;
    private static final long SIDING = 99;

    private static Set<Long> set(Long... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    @Test
    void trainBetweenItsStopsCarriesPassengers() {
        assertEquals(TrainState.IN_SERVICE, ServiceRules.trainState(true, ROUTE, false, 0, PLATFORM, SIDING));
        assertEquals(TrainState.IN_SERVICE, ServiceRules.trainState(true, ROUTE, false, 3, 0, SIDING));
    }

    @Test
    void trainLeavingTheDepotIsEmptyEvenThoughMtrNamesARoute() {
        assertEquals(TrainState.LEAVING_DEPOT, ServiceRules.trainState(true, ROUTE, false, -1, PLATFORM, SIDING));
    }

    @Test
    void parkedOrReturningTrainIsOutOfService() {
        assertEquals(TrainState.OUT_OF_SERVICE, ServiceRules.trainState(false, ROUTE, false, 0, PLATFORM, SIDING));
        assertEquals(TrainState.OUT_OF_SERVICE, ServiceRules.trainState(true, 0, false, 5, SIDING, SIDING));
        assertEquals(TrainState.OUT_OF_SERVICE, ServiceRules.trainState(true, 0, false, 5, 0, SIDING));
        // A "Repeat Indefinitely" train recalled by MAGIC: MTR still names the first route of the loop.
        assertEquals(TrainState.OUT_OF_SERVICE, ServiceRules.trainState(true, ROUTE, false, 5, SIDING, SIDING));
    }

    @Test
    void peopleStillGetOffAtTheLastStop() {
        assertEquals(TrainState.IN_SERVICE, ServiceRules.trainState(true, 0, false, 4, PLATFORM, SIDING));
    }

    @Test
    void freightCarriesNobody() {
        assertEquals(TrainState.FREIGHT, ServiceRules.trainState(true, ROUTE, true, 2, PLATFORM, SIDING));
    }

    @Test
    void onlyTrainsWithinTheWindowCount() {
        assertTrue(ServiceRules.comesSoon(1_000, 2_000, 1_500, 60_000));
        assertTrue(ServiceRules.comesSoon(61_000, 62_000, 1_000, 60_000));
        assertFalse(ServiceRules.comesSoon(61_001, 62_000, 1_000, 60_000));
        assertFalse(ServiceRules.comesSoon(1_000, 2_000, 2_001, 60_000));
    }

    @Test
    void routesThatEndHereTakeNobodyUnlessTheTrainGoesOn() {
        final Map<Long, List<Long>> stops = new HashMap<>();
        stops.put(1L, Arrays.asList(10L, 20L, 30L));
        assertEquals(set(1L), ServiceRules.boardableRoutes(20, set(1L), stops));
        assertEquals(Collections.emptySet(), ServiceRules.boardableRoutes(30, set(1L), stops));
        stops.put(2L, Arrays.asList(30L, 20L, 10L));
        assertEquals(set(2L), ServiceRules.boardableRoutes(30, set(1L), stops));
        assertEquals(Collections.emptySet(), ServiceRules.boardableRoutes(20, Collections.emptySet(), stops));
        assertEquals(Collections.emptySet(), ServiceRules.boardableRoutes(20, set(3L), stops));
    }
}
