package org.justnoone.jme.passengers.nav;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds where a station's people come from. It walks from the platforms towards the street and keeps the places where
 * the shortest walks get there <b>through</b> something that looks like an entrance: a station name sign, else ticket
 * gates, else a door, staircase or roof edge. Only a platform with none of these is entered straight from the street.
 */
final class EntranceFinder {

    private static final int MAX_ENTRANCES = 12;
    private static final int CELLS_PER_ENTRANCE = 10;
    /** Portals this close together are one entrance, such as a row of ticket gates. */
    private static final int SAME_ENTRANCE = 3;
    private static final int SIGN_REACH = 4;
    private static final double EXTRA_WALK = 6.0;

    private interface Portal {
        boolean between(NavNode from, NavNode to);
    }

    private static final class Arrival {
        final NavNode cell;
        final NavNode portal;
        final double cost;

        Arrival(NavNode cell, NavNode portal, double cost) {
            this.cell = cell;
            this.portal = portal;
            this.cost = cost;
        }
    }

    private final NavGraph graph;
    private final int size;

    EntranceFinder(NavGraph graph) {
        this.graph = graph;
        this.size = graph.size();
    }

    /** @param platforms the cells of each platform; @param signs {x, y, z} of blocks that name an entrance */
    List<Entrance> find(Collection<List<NavNode>> platforms, List<int[]> signs) {
        return find(platforms, signs, new ArrayList<>());
    }

    /**
     * @param markers {x, y, z} of Station Entrance blocks: entrances in addition to those found here
     */
    List<Entrance> find(Collection<List<NavNode>> platforms, List<int[]> signs, List<int[]> markers) {
        final List<Entrance> found = marked(platforms, markers);
        final Set<Integer> served = new HashSet<>();
        final boolean hasGates = graph.allNodes().stream().anyMatch(n -> n.type == NavNode.Type.GATE);

        if (!signs.isEmpty()) {
            search(found, served, platforms, Entrance.Kind.SIGN, (from, to) -> nearSign(to, signs));
        }
        if (hasGates) {
            search(found, served, platforms, Entrance.Kind.GATE, (from, to) -> to.type == NavNode.Type.GATE);
        }
        search(found, served, platforms, Entrance.Kind.DOORWAY, EntranceFinder::doorway);
        search(found, served, platforms, Entrance.Kind.STREET, null);
        for (final List<NavNode> platform : platforms) {
            if (!platform.isEmpty() && !served.contains(platform.get(0).liftZone)) {
                // Closed in: people come from the far end of its corridors.
                final List<Arrival> end = farthest(platform);
                for (final Entrance entrance : group(Entrance.Kind.FARTHEST, end)) {
                    found.add(entrance);
                    served.add(entrance.portal.liftZone);
                }
            }
        }
        return found;
    }

    /**
     * An entrance at every marker that can be walked to from a platform. People come in and leave right there, also
     * inside a building or underground, so unlike the other kinds it needs no street behind it.
     */
    private List<Entrance> marked(Collection<List<NavNode>> platforms, List<int[]> markers) {
        final List<Entrance> found = new ArrayList<>();
        if (markers.isEmpty()) {
            return found;
        }
        final double[] best = new double[size];
        Arrays.fill(best, Double.MAX_VALUE);
        final NavNode[] cells = new NavNode[size];
        final CostHeap open = new CostHeap();
        for (final List<NavNode> platform : platforms) {
            for (final NavNode n : platform) {
                cells[n.index] = n;
                best[n.index] = 0;
                open.add(0, n.index);
            }
        }
        final List<List<NavNode>> atMarker = new ArrayList<>();
        for (int i = 0; i < markers.size(); i++) {
            atMarker.add(new ArrayList<>());
        }
        while (!open.isEmpty()) {
            final double cost = open.minCost();
            final int index = open.poll();
            if (cost > best[index]) {
                continue;
            }
            final NavNode n = cells[index];
            if (n.type == NavNode.Type.NORMAL && !n.trackside && n.liftId == 0L) {
                for (int i = 0; i < markers.size(); i++) {
                    if (markerDistance(n, markers.get(i)) >= 0) {
                        atMarker.get(i).add(n);
                    }
                }
            }
            graph.forEachNeighbour(n, false, (m, step) -> {
                if (cost + step < best[m.index] - 1.0E-9) {
                    best[m.index] = cost + step;
                    cells[m.index] = m;
                    open.add(cost + step, m.index);
                }
            });
        }

        final Set<NavNode> taken = new HashSet<>();
        for (int i = 0; i < markers.size(); i++) {
            final int[] marker = markers.get(i);
            final List<NavNode> near = atMarker.get(i);
            near.removeIf(taken::contains);
            if (!near.isEmpty()) {
                near.sort(java.util.Comparator.comparingInt(n -> markerDistance(n, marker)));
                taken.addAll(near);
                found.add(new Entrance(Entrance.Kind.MARKER, near.get(0), near, best[near.get(0).index]));
            }
        }
        return found;
    }

    /** How far the cell is from the marker's own block, or -1 if it is not at the marker (which may hang above it). */
    private static int markerDistance(NavNode n, int[] marker) {
        final int dx = Math.abs(marker[0] - n.x);
        final int dz = Math.abs(marker[2] - n.z);
        final int above = marker[1] - n.y;
        return dx <= 1 && dz <= 1 && above >= -1 && above <= 3 ? dx + dz + 3 * Math.abs(above) : -1;
    }

    private static boolean nearSign(NavNode n, List<int[]> signs) {
        for (final int[] s : signs) {
            final int above = s[1] - n.y;
            if (Math.abs(s[0] - n.x) <= SIGN_REACH && Math.abs(s[2] - n.z) <= SIGN_REACH && above >= -1 && above <= 6) {
                return true;
            }
        }
        return false;
    }

    private static boolean doorway(NavNode from, NavNode to) {
        // A platform's own canopy or steps are not the way out of the station.
        return !to.platform && !from.platform
                && (to.type == NavNode.Type.DOOR || to.type == NavNode.Type.ESCALATOR || to.stairs || to.sky && !from.sky);
    }

    /** Looks for entrances of one kind for the platforms that have none yet: on the street, else inside the station. */
    private void search(List<Entrance> found, Set<Integer> served, Collection<List<NavNode>> platforms, Entrance.Kind kind, Portal portal) {
        for (int inside = 0; inside < 2; inside++) {
            final List<NavNode> sources = new ArrayList<>();
            for (final List<NavNode> platform : platforms) {
                for (final NavNode n : platform) {
                    if (!served.contains(n.liftZone)) {
                        sources.add(n);
                    }
                }
            }
            if (sources.isEmpty()) {
                return;
            }
            for (final Entrance entrance : group(kind, arrivals(sources, portal, inside == 1))) {
                found.add(entrance);
                served.add(entrance.portal.liftZone);
            }
        }
    }

    /** The first street cells reached (or open-air cells of the station, if {@code inside}), after passing a portal. */
    private List<Arrival> arrivals(List<NavNode> sources, Portal portal, boolean inside) {
        // Every cell counts twice: reached before any portal, and after one.
        final double[] best = new double[size * 2];
        Arrays.fill(best, Double.MAX_VALUE);
        final NavNode[] via = new NavNode[size * 2];
        final NavNode[] cells = new NavNode[size];
        final CostHeap open = new CostHeap();
        final List<Arrival> arrivals = new ArrayList<>();
        final int first = portal == null ? size : 0;

        for (final NavNode n : sources) {
            cells[n.index] = n;
            best[n.index + first] = 0;
            open.add(0, n.index + first);
        }

        while (!open.isEmpty()) {
            final double cost = open.minCost();
            final int state = open.poll();
            if (cost > best[state]) {
                continue;
            }
            final boolean passed = state >= size;
            final NavNode n = cells[passed ? state - size : state];
            if (passed && (inside ? NavGraph.exitCandidateInside(n) : n.street)) {
                arrivals.add(new Arrival(n, via[state], cost));
                continue;
            }
            if (n.street) {
                // Nobody walks around the building to come back in by the front door.
                continue;
            }
            graph.forEachNeighbour(n, false, (m, step) -> {
                final boolean through = portal != null && portal.between(n, m);
                final int next = passed || through ? m.index + size : m.index;
                if (cost + step < best[next] - 1.0E-9) {
                    best[next] = cost + step;
                    via[next] = through ? m : via[state];
                    cells[m.index] = m;
                    open.add(cost + step, next);
                }
            });
        }
        return arrivals;
    }

    private List<Arrival> farthest(List<NavNode> sources) {
        final double[] best = new double[size];
        Arrays.fill(best, Double.MAX_VALUE);
        final NavNode[] cells = new NavNode[size];
        final CostHeap open = new CostHeap();
        for (final NavNode n : sources) {
            cells[n.index] = n;
            best[n.index] = 0;
            open.add(0, n.index);
        }
        Arrival end = null;
        while (!open.isEmpty()) {
            final double cost = open.minCost();
            final int index = open.poll();
            if (cost > best[index]) {
                continue;
            }
            final NavNode n = cells[index];
            if (n.type == NavNode.Type.NORMAL && !n.platform && !n.trackside && n.liftId == 0L) {
                end = new Arrival(n, null, cost);
            }
            graph.forEachNeighbour(n, false, (m, step) -> {
                if (cost + step < best[m.index] - 1.0E-9) {
                    best[m.index] = cost + step;
                    cells[m.index] = m;
                    open.add(cost + step, m.index);
                }
            });
        }
        return end == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(end));
    }

    /** Arrivals come nearest first, so each entrance is made of the cells nearest to its portal. */
    private static List<Entrance> group(Entrance.Kind kind, List<Arrival> arrivals) {
        final boolean firm = arrivals.stream().anyMatch(a -> a.cell.groundPenalty <= 0);
        final List<List<Arrival>> groups = new ArrayList<>();
        final Map<NavNode, List<Arrival>> byPortal = new HashMap<>();
        for (final Arrival a : arrivals) {
            if (firm && a.cell.groundPenalty > 0) {
                continue;
            }
            final NavNode portal = a.portal == null ? a.cell : a.portal;
            List<Arrival> group = byPortal.get(portal);
            if (group == null) {
                for (final List<Arrival> other : groups) {
                    final NavNode p = other.get(0).portal == null ? other.get(0).cell : other.get(0).portal;
                    if (Math.abs(p.x - portal.x) <= SAME_ENTRANCE && Math.abs(p.z - portal.z) <= SAME_ENTRANCE && Math.abs(p.y - portal.y) <= 2) {
                        group = other;
                        break;
                    }
                }
                if (group == null) {
                    if (groups.size() >= MAX_ENTRANCES) {
                        continue;
                    }
                    group = new ArrayList<>();
                    groups.add(group);
                }
                byPortal.put(portal, group);
            }
            if (group.size() < CELLS_PER_ENTRANCE && (group.isEmpty() || a.cost <= group.get(0).cost + EXTRA_WALK)) {
                group.add(a);
            }
        }

        final List<Entrance> entrances = new ArrayList<>();
        for (final List<Arrival> group : groups) {
            final Arrival nearest = group.get(0);
            final List<NavNode> cells = new ArrayList<>();
            for (final Arrival a : group) {
                cells.add(a.cell);
            }
            entrances.add(new Entrance(kind, nearest.portal == null ? nearest.cell : nearest.portal, cells, nearest.cost));
        }
        return entrances;
    }
}
