package org.justnoone.jme.passengers.nav;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Finding a way through a station: the same ways as a full search, for much less work. */
class NavGraphSearchTest {

    private static final int WIDTH = 160;
    private static final int DEPTH = 80;

    /** A floor with walls that leave a gap at alternating ends, and a separate island beside it. */
    private static List<NavNode> floor() {
        final List<NavNode> cells = new ArrayList<>();
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                final boolean wall = x % 20 == 10 && (x % 40 == 10 ? z < DEPTH - 3 : z >= 3);
                if (!wall) {
                    cells.add(new NavNode(x, 64, z, 64, NavNode.Type.NORMAL));
                }
            }
        }
        for (int x = 200; x < 220; x++) {
            cells.add(new NavNode(x, 64, 0, 64, NavNode.Type.NORMAL));
        }
        return cells;
    }

    private static NavNode at(List<NavNode> cells, int x, int z) {
        return cells.stream().filter(n -> n.x == x && n.z == z).findFirst().orElseThrow(AssertionError::new);
    }

    @Test
    void searchingTowardsACellIsAsShortAsAFullSearch() {
        final List<NavNode> cells = floor();
        final NavGraph graph = NavGraph.ofCells(cells);
        final int[][] pairs = {{0, 0, 159, 79}, {5, 70, 8, 2}, {0, 40, 45, 40}, {100, 10, 20, 60}, {60, 0, 61, 0}};
        for (final int[] p : pairs) {
            final NavNode from = at(cells, p[0], p[1]);
            final NavNode to = at(cells, p[2], p[3]);
            final List<NavNode> full = graph.findPath(from, n -> n == to, true, 100000);
            final List<NavNode> towards = graph.findPathTo(from, to, true, 100000);
            assertNotNull(full);
            assertNotNull(towards);
            assertEquals(full.size(), towards.size());
            assertEquals(to, towards.get(towards.size() - 1));
            NavNode previous = from;
            for (final NavNode n : towards) {
                assertTrue(previous.adjacentTo(n));
                previous = n;
            }
        }
    }

    @Test
    void aCellNothingLeadsToIsRefusedWithoutSearching() {
        final List<NavNode> cells = floor();
        final NavGraph graph = NavGraph.ofCells(cells);
        final long before = NavGraph.totalExpansions();
        assertNull(graph.findPathTo(at(cells, 0, 0), at(cells, 210, 0), false, 30000));
        assertEquals(before, NavGraph.totalExpansions());
    }

    @Test
    void aNearCellTakesLittleWork() {
        final List<NavNode> cells = floor();
        final NavGraph graph = NavGraph.ofCells(cells);
        final NavNode from = at(cells, 80, 40);
        final NavNode to = at(cells, 85, 48);
        long before = NavGraph.totalExpansions();
        graph.findPath(from, n -> n == to, true, 30000);
        final long full = NavGraph.totalExpansions() - before;
        before = NavGraph.totalExpansions();
        graph.findPathTo(from, to, true, 30000);
        final long towards = NavGraph.totalExpansions() - before;
        System.out.println("[search] cells looked at: full " + full + ", towards the cell " + towards);
        assertTrue(towards * 2 <= full, towards + " of " + full);
    }

    @Test
    void theCellMayComeFromThePreviousGraph() {
        final List<NavNode> old = floor();
        NavGraph.ofCells(old);
        final List<NavNode> cells = floor();
        final NavGraph graph = NavGraph.ofCells(cells);
        assertNotNull(graph.findPathTo(at(old, 0, 0), at(cells, 9, 9), true, 30000));
        assertNull(graph.findPathTo(at(cells, 0, 0), at(old, 9, 9), true, 30000));
    }
}
