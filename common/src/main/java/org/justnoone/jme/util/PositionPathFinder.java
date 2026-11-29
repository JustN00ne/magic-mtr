package org.justnoone.jme.util;

import org.mtr.core.data.Data;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.SavedRailBase;
import org.mtr.core.data.TransportMode;
import org.mtr.core.path.PathFinder;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Pathfinding helper for a {@link Position}-to-{@link SavedRailBase} path.
 *
 * <p>This is similar to {@link SavedRailPathFinder}, but allows starting from an arbitrary node
 * (for example, a signal right before a station throat) to support mid-route rerouting.
 */
public final class PositionPathFinder {

    private PositionPathFinder() {
    }

    public static ObjectArrayList<PathData> findPath(
            Data data,
            TransportMode transportMode,
            Position startPosition,
            SavedRailBase<?, ?> endSavedRail,
            int stopIndex,
            long cruisingAltitude,
            long timeBudgetMillis,
            int maxStepCalls
    ) {
        return findPath(data, transportMode, startPosition, null, endSavedRail, stopIndex, cruisingAltitude, timeBudgetMillis, maxStepCalls);
    }

    /**
     * @param startAngle direction of travel at the start node (only rails leaving in that direction are used first),
     *                   or {@code null} for any direction
     */
    public static ObjectArrayList<PathData> findPath(
            Data data,
            TransportMode transportMode,
            Position startPosition,
            @Nullable Angle startAngle,
            SavedRailBase<?, ?> endSavedRail,
            int stopIndex,
            long cruisingAltitude,
            long timeBudgetMillis,
            int maxStepCalls
    ) {
        if (data == null || transportMode == null || startPosition == null || endSavedRail == null) {
            return new ObjectArrayList<>();
        }

        final Position endPos1 = endSavedRail.getRandomPosition();
        final Position endPos2 = endSavedRail.getOtherPosition(endPos1);

        final List<Position> ends = new ArrayList<>(2);
        if (endPos1 != null) {
            ends.add(endPos1);
        }
        if (endPos2 != null && !endPos2.equals(endPos1)) {
            ends.add(endPos2);
        }

        final long startMillis = System.currentTimeMillis();
        final long deadlineMillis = startMillis + Math.max(1, timeBudgetMillis);

        PathCandidate best = null;

        for (int i = 0; i < ends.size() && System.currentTimeMillis() < deadlineMillis; i++) {
            final Position endPosition = ends.get(i);
            if (endPosition == null) {
                continue;
            }

            final long remainingMillis = deadlineMillis - System.currentTimeMillis();
            if (remainingMillis <= 0) {
                break;
            }

            final long perAttemptBudget = Math.max(10, remainingMillis / Math.max(1, ends.size() - i));
            final PathCandidate candidate = tryFindPath(
                    data,
                    transportMode,
                    startPosition,
                    startAngle,
                    endSavedRail,
                    stopIndex,
                    cruisingAltitude,
                    endPosition,
                    System.currentTimeMillis() + perAttemptBudget,
                    maxStepCalls
            );
            if (candidate == null) {
                continue;
            }

            if (best == null) {
                best = candidate;
            } else if (candidate.totalDuration < best.totalDuration) {
                best = candidate;
            } else if (candidate.totalDuration == best.totalDuration && candidate.path.size() < best.path.size()) {
                best = candidate;
            }
        }

        return best == null ? new ObjectArrayList<>() : best.path;
    }

    /**
     * The nodes of the fastest way from one node to another, or {@code null} if there is none (or the time ran out).
     *
     * @param startAngle direction of travel at the start node, or {@code null} for any direction
     */
    @Nullable
    public static NodePath findNodePath(Data data, TransportMode transportMode, Position startPosition, @Nullable Angle startAngle, Position endPosition, long deadlineMillis) {
        if (data == null || transportMode == null || startPosition == null || endPosition == null) {
            return null;
        }
        if (startPosition.equals(endPosition)) {
            final ObjectArrayList<Position> positions = new ObjectArrayList<>();
            positions.add(startPosition);
            return new NodePath(positions, startAngle);
        }
        final FlexiblePathFinder pathFinder = new FlexiblePathFinder(data, transportMode, startPosition, startAngle, endPosition);
        for (int i = 0; i < 1 << 20 && System.currentTimeMillis() < deadlineMillis; i++) {
            final NodePath nodePath = pathFinder.tickToNodePath();
            if (nodePath != null) {
                return nodePath.positions.size() < 2 ? null : nodePath;
            }
        }
        return null;
    }

    /**
     * The rails along the nodes, as path data of the stop {@code stopIndex} (none of them a stop), or an empty list if two
     * nodes are not connected.
     */
    public static ObjectArrayList<PathData> toPathData(Data data, ObjectArrayList<Position> positions, int stopIndex) {
        final ObjectArrayList<PathData> path = new ObjectArrayList<>();
        for (int i = 1; i < positions.size(); i++) {
            final Position position1 = positions.get(i - 1);
            final Position position2 = positions.get(i);
            final Rail rail = Data.tryGet(data.positionsToRail, position1, position2);
            if (rail == null) {
                return new ObjectArrayList<>();
            }
            final boolean turnBack = rail.canTurnBack() && i < positions.size() - 1 && positions.get(i + 1).equals(position1);
            path.add(new PathData(rail, 0, turnBack ? 1 : 0, stopIndex, position1, position2));
        }
        return path;
    }

    public static final class NodePath {
        public final ObjectArrayList<Position> positions;
        /**
         * Direction of travel at the last node, or {@code null} if unknown.
         */
        @Nullable
        public final Angle endAngle;

        private NodePath(ObjectArrayList<Position> positions, @Nullable Angle endAngle) {
            this.positions = positions;
            this.endAngle = endAngle;
        }
    }

    @Nullable
    private static PathCandidate tryFindPath(
            Data data,
            TransportMode transportMode,
            Position startPosition,
            @Nullable Angle startAngle,
            SavedRailBase<?, ?> endSavedRail,
            int stopIndex,
            long cruisingAltitude,
            Position endPosition,
            long attemptDeadlineMillis,
            int maxStepCalls
    ) {
        final FlexiblePathFinder pathFinder = new FlexiblePathFinder(data, transportMode, startPosition, startAngle, endPosition);

        // PathFinder#findPath() is incremental; the number of calls required can be high on real networks.
        // Bound by time first, and keep a generous hard cap to avoid "fail early" behavior.
        final int maxCalls = Math.max(256, Math.max(8, maxStepCalls) * 64);
        for (int i = 0; i < maxCalls && System.currentTimeMillis() < attemptDeadlineMillis; i++) {
            final PathCandidate candidate = pathFinder.tickToCandidate(endSavedRail, stopIndex, cruisingAltitude);
            if (candidate == null) {
                continue;
            }

            if (candidate.path.isEmpty() || candidate.path.size() < 2) {
                return null;
            }
            return candidate;
        }

        return null;
    }

    private static void padPositions(
            ObjectArrayList<Position> positions,
            SavedRailBase<?, ?> savedRail,
            Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> positionsToRail
    ) {
        if (positions == null || positions.isEmpty() || savedRail == null || positionsToRail == null) {
            return;
        }

        final Position edgePosition = positions.get(positions.size() - 1);
        if (edgePosition == null) {
            return;
        }

        if (!savedRail.containsPos(edgePosition)) {
            final Object2ObjectOpenHashMap<Position, Rail> railConnections = positionsToRail.get(edgePosition);
            if (railConnections == null) {
                return;
            }

            Position newPosition = null;
            for (final Position connected : railConnections.keySet()) {
                if (savedRail.containsPos(connected)) {
                    newPosition = connected;
                    break;
                }
            }
            if (newPosition == null) {
                return;
            }

            final Position other = savedRail.getOtherPosition(newPosition);
            positions.add(newPosition);
            positions.add(other);
        } else if (positions.size() > 1) {
            final Position adjacent = positions.get(positions.size() - 2);
            if (adjacent != null && !savedRail.containsPos(adjacent)) {
                final Position other = savedRail.getOtherPosition(edgePosition);
                positions.add(other);
            }
        }
    }

    private static ObjectArrayList<PathData> buildPathData(
            Data data,
            TransportMode transportMode,
            SavedRailBase<?, ?> endSavedRail,
            int stopIndex,
            long cruisingAltitude,
            ObjectArrayList<Position> positions
    ) {
        final ObjectArrayList<PathData> path = new ObjectArrayList<>();
        if (data == null || transportMode == null || endSavedRail == null || positions == null || positions.size() < 2) {
            return path;
        }

        for (int i = 1; i < positions.size(); i++) {
            final Position position1 = positions.get(i - 1);
            final Position position2 = positions.get(i);
            if (position1 == null || position2 == null) {
                return new ObjectArrayList<>();
            }

            final Rail rail = Data.tryGet(data.positionsToRail, position1, position2);
            if (rail == null) {
                return new ObjectArrayList<>();
            }

            if (i == positions.size() - 1) {
                final long dwellTime = endSavedRail instanceof Platform ? ((Platform) endSavedRail).getDwellTime() : 1;
                path.add(new PathData(rail, endSavedRail.getId(), dwellTime, stopIndex + 1, position1, position2));
            } else if (rail.canTurnBack() && i < positions.size() - 1 && positions.get(i + 1).equals(position1)) {
                path.add(new PathData(rail, 0, 1, stopIndex, position1, position2));
            } else {
                path.add(new PathData(rail, 0, 0, stopIndex, position1, position2));
            }
        }

        return path;
    }

    private static final class PathCandidate {
        private final ObjectArrayList<PathData> path;
        private final long totalDuration;

        private PathCandidate(ObjectArrayList<PathData> path, long totalDuration) {
            this.path = path;
            this.totalDuration = totalDuration;
        }
    }

    private static final class FlexiblePathFinder extends PathFinder<PositionAndAngle> {

        private final Data data;
        private final TransportMode transportMode;
        private final Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> positionsToRail;
        private final Object2ObjectOpenHashMap<Position, Rail> runwaysInbound;
        private final ObjectOpenHashSet<Position> runwaysOutbound;

        private static final class Connection extends ConnectionDetails<PositionAndAngle> {
            private Connection(PositionAndAngle node, long duration, long waitingTime, long routeId) {
                super(node, duration, waitingTime, routeId);
            }
        }

        private final Position startPosition;

        private FlexiblePathFinder(Data data, TransportMode transportMode, Position start, @Nullable Angle startAngle, Position end) {
            super(new PositionAndAngle(start, startAngle), new PositionAndAngle(end, null));
            this.startPosition = start;
            this.data = data;
            this.transportMode = transportMode;
            this.positionsToRail = data.positionsToRail;
            this.runwaysInbound = data.runwaysInbound;
            this.runwaysOutbound = data.runwaysOutbound;
        }

        @Nullable
        private PathCandidate tickToCandidate(
                SavedRailBase<?, ?> endSavedRail,
                int stopIndex,
                long cruisingAltitude
        ) {
            final ObjectArrayList<ConnectionDetails<PositionAndAngle>> connectionDetailsList = findPath();
            if (connectionDetailsList == null) {
                return null;
            }

            if (connectionDetailsList.isEmpty()) {
                return new PathCandidate(new ObjectArrayList<>(), Long.MAX_VALUE);
            }

            long totalDuration = 0;
            final ObjectArrayList<Position> positions = new ObjectArrayList<>();
            // MTR's PathFinder lists the nodes reached, not the start node: without it the path would begin one rail
            // ahead of the train and could never be joined to the train's current path.
            positions.add(startPosition);
            for (int i = 0; i < connectionDetailsList.size(); i++) {
                final ConnectionDetails<PositionAndAngle> details = connectionDetailsList.get(i);
                if (details == null || details.node == null || details.node.position == null) {
                    continue;
                }

                totalDuration += details.duration + details.waitingTime;
                if (!details.node.position.equals(positions.get(positions.size() - 1))) {
                    positions.add(details.node.position);
                }
            }

            if (positions.size() < 2) {
                return new PathCandidate(new ObjectArrayList<>(), totalDuration);
            }

            // Ensure the path includes the "full" end saved rail, matching MTR behavior.
            padPositions(positions, endSavedRail, positionsToRail);

            final ObjectArrayList<PathData> path = buildPathData(data, transportMode, endSavedRail, stopIndex, cruisingAltitude, positions);
            return new PathCandidate(path, totalDuration);
        }

        /**
         * @return {@code null} while still searching, the nodes (empty if there is no way) when done
         */
        @Nullable
        private NodePath tickToNodePath() {
            final ObjectArrayList<ConnectionDetails<PositionAndAngle>> connectionDetailsList = findPath();
            if (connectionDetailsList == null) {
                return null;
            }
            final ObjectArrayList<Position> positions = new ObjectArrayList<>();
            if (connectionDetailsList.isEmpty()) {
                return new NodePath(positions, null);
            }
            positions.add(startPosition);
            Angle endAngle = null;
            for (final ConnectionDetails<PositionAndAngle> details : connectionDetailsList) {
                if (details == null || details.node == null || details.node.position == null) {
                    continue;
                }
                if (!details.node.position.equals(positions.get(positions.size() - 1))) {
                    positions.add(details.node.position);
                }
                endAngle = details.node.angle;
            }
            return new NodePath(positions, endAngle);
        }

        @Override
        protected ObjectArrayList<ConnectionDetails<PositionAndAngle>> getConnections(long elapsedTime, PositionAndAngle node, @Nullable Long previousRouteId) {
            final ObjectArrayList<ConnectionDetails<PositionAndAngle>> connections = new ObjectArrayList<>();
            final Object2ObjectOpenHashMap<Position, Rail> railConnections = positionsToRail.get(node.position);

            if (railConnections != null) {
                railConnections.forEach((position, rail) -> {
                    final double speedLimit = rail.getSpeedLimitMetersPerMillisecond(node.position);
                    if (speedLimit > 0 && (node.angle == null || node.angle == rail.getStartAngle(node.position) || rail.canTurnBack())) {
                        connections.add(new Connection(
                                new PositionAndAngle(position, rail.getStartAngle(position).getOpposite()),
                                Math.round(rail.railMath.getLength() / speedLimit),
                                0,
                                0
                        ));
                    }
                });
            }

            if (transportMode == TransportMode.AIRPLANE && runwaysOutbound.contains(node.position)) {
                runwaysInbound.forEach((position, rail) -> connections.add(new Connection(new PositionAndAngle(position, rail.getStartAngle(position)), 1, 0, 0)));
            }

            return connections;
        }

        @Override
        protected long getWeightFromEndNode(PositionAndAngle node) {
            return node.position.manhattanDistance(endNode.position);
        }
    }

    private static final class PositionAndAngle {

        private final Position position;
        @Nullable
        private final Angle angle;

        private PositionAndAngle(Position position, @Nullable Angle angle) {
            this.position = position;
            this.angle = angle;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof PositionAndAngle)) {
                return false;
            }
            final PositionAndAngle other = (PositionAndAngle) obj;
            return position.equals(other.position) && (angle == null || other.angle == null || angle == other.angle);
        }

        @Override
        public int hashCode() {
            return position.hashCode() ^ ((angle == null ? 0 : angle.ordinal() + 1) << 8);
        }
    }
}

