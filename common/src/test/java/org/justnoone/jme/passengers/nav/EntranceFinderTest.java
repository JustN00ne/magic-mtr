package org.justnoone.jme.passengers.nav;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** People come in where the station has a way in, not wherever its area ends. */
class EntranceFinderTest {

    /**
     * An open platform (z 0..3, x 0..59) whose far end (x 60..) runs straight onto the street, and a covered hall
     * (z 4..19, x 0..9) with a street in front of it (z 20..29).
     */
    private static final class Station {
        final Map<Long, NavNode> cells = new LinkedHashMap<>();
        final List<NavNode> platform = new ArrayList<>();

        Station(NavNode.Type atTheDoor) {
            for (int x = 0; x < 60; x++) {
                for (int z = 0; z < 4; z++) {
                    final NavNode n = add(x, z, NavNode.Type.NORMAL, true);
                    n.platform = true;
                    platform.add(n);
                }
            }
            for (int x = 60; x < 70; x++) {
                for (int z = 0; z < 4; z++) {
                    add(x, z, NavNode.Type.NORMAL, true).street = true;
                }
            }
            for (int x = 0; x < 10; x++) {
                for (int z = 4; z < 19; z++) {
                    add(x, z, NavNode.Type.NORMAL, false);
                }
            }
            for (int x = 4; x < 7; x++) {
                add(x, 19, atTheDoor, false);
            }
            for (int x = -20; x < 40; x++) {
                for (int z = 20; z < 30; z++) {
                    add(x, z, NavNode.Type.NORMAL, true).street = true;
                }
            }
        }

        NavNode add(int x, int z, NavNode.Type type, boolean sky) {
            final NavNode n = new NavNode(x, 64, z, 64, type);
            n.sky = sky;
            cells.put(n.key, n);
            return n;
        }

        NavGraph graph(List<int[]> signs) {
            final NavGraph graph = NavGraph.ofCells(cells.values(), platform);
            graph.findEntrances(signs);
            return graph;
        }
    }

    @Test
    void ticketGatesAreTheWayInEvenIfThePlatformEndIsNearer() {
        final Station station = new Station(NavNode.Type.GATE);
        final NavGraph graph = station.graph(Collections.emptyList());
        assertEquals(1, graph.entrances().size());
        final Entrance entrance = graph.entrances().get(0);
        assertEquals(Entrance.Kind.GATE, entrance.kind);
        assertEquals(19, entrance.portal.z);
        for (final NavNode n : entrance.cells) {
            assertTrue(n.z >= 20 && n.z <= 27 && n.x >= -3 && n.x <= 13, n.x + "/" + n.z);
        }

        final NavNode farEnd = station.platform.get(station.platform.size() - 1);
        final NavNode street = entrance.cells.get(0);
        final List<NavNode> out = graph.pathOut(farEnd, entrance, street, true, 5);
        final List<NavNode> in = graph.pathIn(street, entrance, farEnd, true, 5);
        assertNotNull(out);
        assertNotNull(in);
        assertTrue(out.stream().anyMatch(n -> n.type == NavNode.Type.GATE));
        assertTrue(in.stream().anyMatch(n -> n.type == NavNode.Type.GATE));
        NavNode previous = farEnd;
        for (final NavNode n : out) {
            assertTrue(previous.adjacentTo(n));
            previous = n;
        }
        assertEquals(street, previous);
    }

    @Test
    void withoutGatesTheDoorOfTheBuildingIsTheWayIn() {
        for (final NavNode.Type type : new NavNode.Type[]{NavNode.Type.DOOR, NavNode.Type.NORMAL}) {
            final NavGraph graph = new Station(type).graph(Collections.emptyList());
            assertEquals(1, graph.entrances().size());
            assertEquals(Entrance.Kind.DOORWAY, graph.entrances().get(0).kind);
            assertTrue(graph.entrances().get(0).portal.z >= 19);
        }
    }

    @Test
    void aStationNameSignDecidesFirst() {
        final NavGraph graph = new Station(NavNode.Type.GATE).graph(Collections.singletonList(new int[]{64, 67, 1}));
        assertEquals(1, graph.entrances().size());
        assertEquals(Entrance.Kind.SIGN, graph.entrances().get(0).kind);
        assertTrue(graph.entrances().get(0).portal.x >= 60);
    }

    @Test
    void aBarePlatformIsEnteredFromTheStreet() {
        final Station station = new Station(NavNode.Type.NORMAL);
        station.cells.values().removeIf(n -> n.z >= 4);
        final NavGraph graph = station.graph(Collections.emptyList());
        assertFalse(graph.entrances().isEmpty());
        assertEquals(Entrance.Kind.STREET, graph.entrances().get(0).kind);
    }

    @Test
    void aClosedStationUsesTheFarEndOfItsCorridor() {
        final Station station = new Station(NavNode.Type.NORMAL);
        station.cells.values().removeIf(n -> n.street);
        final NavGraph graph = station.graph(Collections.emptyList());
        assertEquals(1, graph.entrances().size());
        assertEquals(Entrance.Kind.FARTHEST, graph.entrances().get(0).kind);
        assertEquals(19, graph.entrances().get(0).portal.z);
    }

    @Test
    void aStationEntranceBlockIsAWayInNextToTheGates() {
        final Station station = new Station(NavNode.Type.GATE);
        final NavGraph graph = NavGraph.ofCells(station.cells.values(), station.platform);
        graph.findEntrances(Collections.emptyList(), Collections.singletonList(new int[]{64, 64, 1}));
        assertTrue(graph.entrances().stream().anyMatch(entrance -> entrance.kind == Entrance.Kind.GATE));
        assertTrue(graph.entrances().stream().anyMatch(entrance -> entrance.kind == Entrance.Kind.MARKER));
    }
}
