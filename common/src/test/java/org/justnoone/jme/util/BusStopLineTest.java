package org.justnoone.jme.util;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BusStopLineTest {

    @Test
    void numberComesFromMtrOrFromTheName() {
        assertEquals("6", BusStopLine.number("6", "Harbour line"));
        assertEquals("110", BusStopLine.number("", "110 Hilversum - Naarden"));
        assertEquals("N12", BusStopLine.number(null, "N12: Centraal"));
        assertEquals("28", BusStopLine.number("", "Lijn 28|Line 28||via the school"));
        assertEquals("Harbour line", BusStopLine.number("", "Harbour line"));
        assertEquals("1st Avenue", BusStopLine.number("", "1st Avenue"));
    }

    @Test
    void onlyBusesAndTramsAreShown() {
        assertEquals(0, BusStopLine.kind(RouteTypeKeys.TRAIN_BUS));
        assertEquals(0, BusStopLine.kind(RouteTypeKeys.TRAIN_TROLLEYBUS));
        assertEquals(1, BusStopLine.kind(RouteTypeKeys.TRAIN_TRAM));
        assertEquals(1, BusStopLine.kind(RouteTypeKeys.TRAIN_LIGHT_RAIL));
        assertEquals(-1, BusStopLine.kind(RouteTypeKeys.TRAIN_NORMAL));
    }

    @Test
    void variantsAreMergedAndSortedByNumber() {
        final List<BusStopLine> merged = BusStopLine.merge(Arrays.asList(
                new BusStopLine("54", false, Collections.singletonList("A")),
                new BusStopLine("6", false, Collections.singletonList("A")),
                new BusStopLine("54", false, Arrays.asList("A", "B")),
                new BusStopLine("Harbour", false, Collections.singletonList("C"))));
        assertEquals(Arrays.asList("6", "54", "Harbour"), Arrays.asList(merged.get(0).number, merged.get(1).number, merged.get(2).number));
        assertEquals(2, merged.get(1).stops.size());
    }

    @Test
    void theDestinationIsAlwaysShown() {
        assertEquals(Arrays.asList("A", "B", "E"), BusStopLine.shown(Arrays.asList("A", "B", "C", "D", "E"), 3));
        assertEquals(Arrays.asList("A", "B"), BusStopLine.shown(Arrays.asList("A", "B"), 3));
    }
}
