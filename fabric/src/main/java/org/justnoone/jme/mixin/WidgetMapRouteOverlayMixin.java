package org.justnoone.jme.mixin;

import org.justnoone.jme.client.DashboardRouteRenderState;
import org.justnoone.jme.client.DashboardMapOverlayCacheStore;
import org.justnoone.jme.client.PositionAngleKey;
import org.justnoone.jme.config.JmeConfig;
import org.justnoone.jme.rail.AlternativePlatformRegistry;
import org.justnoone.jme.rail.MagicRailSpeedColor;
import org.justnoone.jme.rail.WaypointRegistry;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.tool.Vector;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.holder.ClientWorld;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.World;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.RailType;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.screen.WidgetMap;
import org.mtr.mod.Init;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.awt.Color;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

@Mixin(value = WidgetMap.class, remap = false)
public abstract class WidgetMapRouteOverlayMixin {

    @Shadow
    private double scale;

    @Shadow
    private double centerX;

    @Shadow
    private double centerY;

    @Shadow
    private boolean showStations;

    @Unique
    private static final Map<String, List<Object[]>> jme$pathCache = new HashMap<>();
    @Unique
    private static int jme$railsHash = Integer.MIN_VALUE;
    @Unique
    private static final Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> jme$mergedGraph = new Object2ObjectOpenHashMap<>();
    @Unique
    private static int jme$mergedGraphHash = Integer.MIN_VALUE;
    @Unique
    private static final long JME_RAIL_MERGE_INTERVAL_MILLIS = 1000;
    @Unique
    private static long jme$lastRailMergeMillis;
    @Unique
    private static int jme$lastRailMergeSignature;
    @Unique
    private static String jme$lastRailMergeDimension = "";

    @Inject(
            method = "render",
            at = @At(value = "INVOKE", target = "Lorg/mtr/mapping/mapper/GuiDrawing;beginDrawingRectangle()V", ordinal = 1, shift = At.Shift.AFTER),
            locals = LocalCapture.CAPTURE_FAILSOFT,
            remap = false
    )
    private void jme$renderRouteOverlay(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo ci, GuiDrawing guiDrawing, org.mtr.libraries.it.unimi.dsi.fastutil.doubles.DoubleDoubleImmutablePair mouseWorldPos, org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntIntImmutablePair topLeft, org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntIntImmutablePair bottomRight) {
        if (guiDrawing == null) {
            return;
        }
        final Route editingRoute = showStations ? DashboardRouteRenderState.getEditingRoute() : null;
        final List<Platform> routePlatforms = new ArrayList<>();
        // Index in the route of each platform drawn (stops whose platform is unknown here are skipped).
        final List<Integer> routeStopIndices = new ArrayList<>();
        if (editingRoute != null) {
            int stopIndex = 0;
            for (final RoutePlatformData routePlatformData : editingRoute.getRoutePlatforms()) {
                if (routePlatformData.platform != null) {
                    routePlatforms.add(routePlatformData.platform);
                    routeStopIndices.add(stopIndex);
                }
                stopIndex++;
            }
        }

        final int routeColor = editingRoute == null ? 0xFFFFFF : editingRoute.getColor() & 0xFFFFFF;
        final int mainLineColor = jme$withAlpha(routeColor, 0xE6);
        final int alternativeLineColor = jme$withAlpha(jme$withSaturation(routeColor, 0.5F), 0xD0);
        final double lineThickness = Math.max(1.35D, Math.min(4.5D, 1.45D + scale * 0.035D));
        final int mapWidth = jme$getWidth2();
        final int mapHeight = jme$getHeight2();
        final MinecraftClientData railData = jme$getPreferredRailData();
        if (railData == null) {
            return;
        }
        final int currentRailsHash;
        if (editingRoute != null) {
            currentRailsHash = jme$getCombinedRailsHash(railData);
            if (currentRailsHash != jme$railsHash) {
                jme$railsHash = currentRailsHash;
                jme$pathCache.clear();
            }
        } else {
            currentRailsHash = 0;
        }

        // We're already inside WidgetMap's rectangle draw pass here.
        // Draw the rail overlay first so MTR's platform/siding selection squares remain on top.
        if (editingRoute != null) {
            // Grey out the dashboard map while a route is being edited.
            guiDrawing.drawRectangle(jme$getX2(), jme$getY2(), jme$getX2() + mapWidth, jme$getY2() + mapHeight, 0x66545454);
        }

        // Draw vehicles first so the rail overlay sits on top (the "tiny dot" shouldn't break the rails).
        if (scale >= 0.075D) {
            jme$drawVisibleVehicles(guiDrawing, editingRoute, mapWidth, mapHeight);
        }

        // Zoomed out, only the rails of the web map (simplified for the zoom) are drawn: the cache has every rail in full.
        if (scale >= 0.1D || (scale >= 0.002D && org.justnoone.jme.client.DashboardRemoteMap.isAvailable())) {
            final JmeConfig.DashboardRailOverlayMode overlayMode = JmeConfig.dashboardRailOverlayMode();
            if (overlayMode != JmeConfig.DashboardRailOverlayMode.OFF) {
                final List<DashboardMapOverlayCacheStore.RailSnapshot> railsToDraw = jme$selectAllKnownRailsForOverlay(overlayMode, mapWidth, mapHeight);
                jme$drawKnownRails(guiDrawing, railsToDraw, Math.max(1.0D, lineThickness * 0.68D), mapWidth, mapHeight, editingRoute != null);
                final int signalColor = editingRoute == null ? jme$withAlpha(0xDCE7FF, 0x8C) : jme$withAlpha(0x9A9A9A, 0x6A);
                jme$drawKnownSignalArrows(guiDrawing, railsToDraw, signalColor, Math.max(0.9D, lineThickness * 0.6D), mapWidth, mapHeight);
            }
        }

        // Draw waypoints using station-like styling (name label + diamond marker).
        if (showStations && scale >= 0.05D) {
            jme$drawWaypoints(guiDrawing, mapWidth, mapHeight);
        }

        if (editingRoute != null && !routePlatforms.isEmpty()) {
            final Set<String> renderedRouteGeometry = new HashSet<>();
            final List<org.justnoone.jme.rail.RouteWaypointRegistry.Waypoint> routeWaypoints = org.justnoone.jme.client.RouteWaypointEditor.get(editingRoute);
            final long[] routePlatformIds = routeWaypoints.isEmpty() ? new long[0] : org.justnoone.jme.client.RouteWaypointEditor.getPlatformIds(editingRoute);
            for (int i = 0; i < routePlatforms.size(); i++) {
                final List<Position> segmentWaypoints = routeWaypoints.isEmpty() ? Collections.emptyList() : jme$waypointsAfter(routeWaypoints, routePlatformIds, routeStopIndices.get(i));
                final Platform next = i + 1 < routePlatforms.size() ? routePlatforms.get(i + 1) : null;
                if (!segmentWaypoints.isEmpty()) {
                    jme$drawWaypointPath(guiDrawing, routePlatforms.get(i), segmentWaypoints, next, mainLineColor, lineThickness, mapWidth, mapHeight, currentRailsHash);
                } else if (next != null) {
                    jme$drawRailPath(guiDrawing, routePlatforms.get(i), next, mainLineColor, lineThickness, mapWidth, mapHeight, currentRailsHash, renderedRouteGeometry);
                }
            }

            final int selectedIndex = DashboardRouteRenderState.getEditingRoutePlatformIndex();
            for (int i = 0; i < routePlatforms.size(); i++) {
                final Platform platform = routePlatforms.get(i);
                final double markerRadius = i == selectedIndex ? 3 : 2;
                jme$drawPoint(guiDrawing, platform.getMidPosition(), markerRadius, mainLineColor, mapWidth, mapHeight);

                final List<Long> candidateIds = AlternativePlatformRegistry.getCandidatePlatformIds(editingRoute, platform);
                final long primaryPlatformId = platform.getId();
                for (final long candidateId : candidateIds) {
                    if (candidateId == primaryPlatformId || candidateId == 0) {
                        continue;
                    }

                    Platform alternativePlatform = railData.platformIdMap.get(candidateId);
                    if (alternativePlatform == null) {
                        final MinecraftClientData dashboardData = MinecraftClientData.getDashboardInstance();
                        if (dashboardData != null) {
                            alternativePlatform = dashboardData.platformIdMap.get(candidateId);
                        }
                    }
                    if (alternativePlatform == null) {
                        final MinecraftClientData liveData = MinecraftClientData.getInstance();
                        if (liveData != null) {
                            alternativePlatform = liveData.platformIdMap.get(candidateId);
                        }
                    }
                    if (alternativePlatform == null) {
                        continue;
                    }
                    jme$drawRailPath(guiDrawing, platform, alternativePlatform, alternativeLineColor, Math.max(1.25D, lineThickness * 0.8D), mapWidth, mapHeight, currentRailsHash, renderedRouteGeometry);
                    jme$drawPoint(guiDrawing, alternativePlatform.getMidPosition(), 1.8D, alternativeLineColor, mapWidth, mapHeight);
                }
            }
        }
    }

    @Unique
    private void jme$drawRailPath(GuiDrawing guiDrawing, Platform startPlatform, Platform endPlatform, int color, double thickness, int mapWidth, int mapHeight, int railsHash, Set<String> renderedGeometry) {
        final Position startMid = startPlatform.getMidPosition();
        final Position endMid = endPlatform.getMidPosition();
        final List<Object[]> path = jme$getRailPath(startPlatform, endPlatform, railsHash);
        if (renderedGeometry != null && !renderedGeometry.add(jme$routeGeometryKey(startPlatform, endPlatform, path, color, thickness))) {
            return;
        }

        if (path.isEmpty()) {
            jme$drawWorldSegment(guiDrawing, startMid.getX() + 0.5D, startMid.getZ() + 0.5D, endMid.getX() + 0.5D, endMid.getZ() + 0.5D, color, thickness, mapWidth, mapHeight);
            return;
        }

        for (final Object[] pathEdge : path) {
            final Position from = (Position) pathEdge[0];
            final Position to = (Position) pathEdge[1];
            final Rail rail = (Rail) pathEdge[2];
            jme$drawRailEdge(guiDrawing, from, to, rail, color, thickness, mapWidth, mapHeight);
            jme$drawRailSignalArrows(guiDrawing, from, to, rail, color, Math.max(0.9D, thickness * 0.8D), mapWidth, mapHeight);
        }
    }

    @Unique
    private static List<Position> jme$waypointsAfter(List<org.justnoone.jme.rail.RouteWaypointRegistry.Waypoint> waypoints, long[] platformIds, int stopIndex) {
        final List<Position> result = new ArrayList<>();
        for (final org.justnoone.jme.rail.RouteWaypointRegistry.Waypoint waypoint : waypoints) {
            if (org.justnoone.jme.rail.RouteWaypointRegistry.resolveStopIndex(waypoint, platformIds) == stopIndex) {
                result.add(waypoint.position);
            }
        }
        return result;
    }

    /**
     * The way from a stop through its waypoints to the next stop ({@code endPlatform} {@code null}: the route's last stop,
     * whose waypoints lead nowhere yet), found on the rails this client knows, or straight lines where it knows none.
     */
    @Unique
    private void jme$drawWaypointPath(GuiDrawing guiDrawing, Platform startPlatform, List<Position> waypoints, Platform endPlatform, int color, double thickness, int mapWidth, int mapHeight, int railsHash) {
        final StringBuilder key = new StringBuilder("wp:").append(startPlatform.getId()).append('>');
        for (final Position waypoint : waypoints) {
            key.append(waypoint.getX()).append(',').append(waypoint.getY()).append(',').append(waypoint.getZ()).append('>');
        }
        key.append(endPlatform == null ? 0 : endPlatform.getId()).append(':').append(railsHash);
        List<Object[]> path = jme$pathCache.get(key.toString());
        if (path == null) {
            path = new ArrayList<>();
            boolean complete = true;
            Position from = null;
            final SavedRailBasePositionAccessor startAccessor = (SavedRailBasePositionAccessor) (Object) startPlatform;
            // From the end of the first platform that is closer to the first waypoint.
            double best = Double.MAX_VALUE;
            for (final Position candidate : new Position[]{startAccessor.jme$getPosition1(), startAccessor.jme$getPosition2()}) {
                final AbstractMap.SimpleImmutableEntry<List<Object[]>, Double> leg = candidate == null ? null : jme$findPath(candidate, waypoints.get(0));
                if (leg != null && leg.getValue() < best) {
                    best = leg.getValue();
                    from = candidate;
                }
            }
            if (from == null) {
                from = startPlatform.getMidPosition();
            }
            final List<Position> targets = new ArrayList<>(waypoints);
            for (final Position target : targets) {
                final AbstractMap.SimpleImmutableEntry<List<Object[]>, Double> leg = jme$findPath(from, target);
                if (leg == null) {
                    complete = false;
                    path.add(new Object[]{from, target, null});
                } else {
                    path.addAll(leg.getKey());
                }
                from = target;
            }
            if (endPlatform != null) {
                final SavedRailBasePositionAccessor endAccessor = (SavedRailBasePositionAccessor) (Object) endPlatform;
                List<Object[]> bestLeg = null;
                double bestCost = Double.MAX_VALUE;
                for (final Position candidate : new Position[]{endAccessor.jme$getPosition1(), endAccessor.jme$getPosition2()}) {
                    final AbstractMap.SimpleImmutableEntry<List<Object[]>, Double> leg = candidate == null ? null : jme$findPath(from, candidate);
                    if (leg != null && leg.getValue() < bestCost) {
                        bestCost = leg.getValue();
                        bestLeg = leg.getKey();
                    }
                }
                if (bestLeg == null) {
                    complete = false;
                    path.add(new Object[]{from, endPlatform.getMidPosition(), null});
                } else {
                    path.addAll(bestLeg);
                }
            }
            if (complete || path.size() > 0) {
                jme$pathCache.put(key.toString(), path);
            }
        }

        for (final Object[] pathEdge : path) {
            final Position from = (Position) pathEdge[0];
            final Position to = (Position) pathEdge[1];
            final Rail rail = (Rail) pathEdge[2];
            if (rail == null) {
                // No known rails between them: a thin straight line.
                jme$drawWorldSegment(guiDrawing, from.getX() + 0.5D, from.getZ() + 0.5D, to.getX() + 0.5D, to.getZ() + 0.5D, jme$withAlpha(color & 0xFFFFFF, 0x80), Math.max(1D, thickness * 0.5D), mapWidth, mapHeight);
            } else {
                jme$drawRailEdge(guiDrawing, from, to, rail, color, thickness, mapWidth, mapHeight);
                jme$drawRailSignalArrows(guiDrawing, from, to, rail, color, Math.max(0.9D, thickness * 0.8D), mapWidth, mapHeight);
            }
        }
    }

    @Unique
    private static String jme$routeGeometryKey(Platform startPlatform, Platform endPlatform, List<Object[]> path, int color, double thickness) {
        final StringBuilder key = new StringBuilder();
        key.append(color).append(':').append(Math.round(thickness * 100D)).append(':');
        if (path == null || path.isEmpty()) {
            final long first = startPlatform == null ? 0L : startPlatform.getId();
            final long second = endPlatform == null ? 0L : endPlatform.getId();
            key.append(Math.min(first, second)).append('-').append(Math.max(first, second));
            return key.toString();
        }

        final List<String> railIds = new ArrayList<>();
        for (final Object[] pathEdge : path) {
            if (pathEdge == null || pathEdge.length < 3 || !(pathEdge[2] instanceof Rail)) {
                continue;
            }
            railIds.add(((Rail) pathEdge[2]).getHexId());
        }
        Collections.sort(railIds);
        for (final String railId : railIds) {
            key.append(railId).append(';');
        }
        return key.toString();
    }

    @Unique
    private List<Object[]> jme$getRailPath(Platform startPlatform, Platform endPlatform, int railsHash) {
        final String cacheKey = startPlatform.getId() + ">" + endPlatform.getId() + ":" + railsHash;
        final List<Object[]> cached = jme$pathCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        final SavedRailBasePositionAccessor startAccessor = (SavedRailBasePositionAccessor) (Object) startPlatform;
        final SavedRailBasePositionAccessor endAccessor = (SavedRailBasePositionAccessor) (Object) endPlatform;
        final Position[] startPositions = new Position[]{startAccessor.jme$getPosition1(), startAccessor.jme$getPosition2()};
        final Position[] endPositions = new Position[]{endAccessor.jme$getPosition1(), endAccessor.jme$getPosition2()};

        List<Object[]> bestPath = Collections.emptyList();
        double bestDistance = Double.MAX_VALUE;

        for (final Position startPosition : startPositions) {
            for (final Position endPosition : endPositions) {
                final AbstractMap.SimpleImmutableEntry<List<Object[]>, Double> pathResult = jme$findPath(startPosition, endPosition);
                if (pathResult != null && pathResult.getValue() < bestDistance) {
                    bestDistance = pathResult.getValue();
                    bestPath = pathResult.getKey();
                }
            }
        }

        jme$pathCache.put(cacheKey, bestPath);
        return bestPath;
    }

    @Unique
    private AbstractMap.SimpleImmutableEntry<List<Object[]>, Double> jme$findPath(Position start, Position end) {
        final MinecraftClientData railData = jme$getPreferredRailData();
        if (railData == null) {
            return null;
        }
        final Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> graph = jme$getRailGraph(railData);
        if (start == null || end == null || graph == null || graph.isEmpty()) {
            return null;
        }
        if (start.equals(end)) {
            return new AbstractMap.SimpleImmutableEntry<>(Collections.emptyList(), 0D);
        }

        // Mirror the core path-finder logic (one-way tracks + angle continuity).
        // Use A* (Dijkstra + admissible heuristic) for much better performance on large graphs.
        final double maxHeuristicSpeed = 400D / 3600D; // 400 km/h in meters per millisecond.
        final PositionAngleKey startKey = new PositionAngleKey(start, null);
        final Map<PositionAngleKey, Double> distances = new HashMap<>();
        final Map<PositionAngleKey, PositionAngleKey> previousNode = new HashMap<>();
        final Map<PositionAngleKey, Rail> previousRail = new HashMap<>();
        final PriorityQueue<Map.Entry<PositionAngleKey, Double>> queue = new PriorityQueue<>(Comparator.comparingDouble(Map.Entry::getValue));

        distances.put(startKey, 0D);
        queue.add(new AbstractMap.SimpleImmutableEntry<>(startKey, jme$estimateCostMillis(start, end, maxHeuristicSpeed)));

        PositionAngleKey bestEnd = null;
        while (!queue.isEmpty()) {
            final Map.Entry<PositionAngleKey, Double> current = queue.poll();
            final PositionAngleKey currentKey = current.getKey();
            final double recordedDistance = distances.getOrDefault(currentKey, Double.MAX_VALUE);
            final double expectedPriority = recordedDistance + jme$estimateCostMillis(currentKey.position, end, maxHeuristicSpeed);
            if (current.getValue() > expectedPriority + 1.0E-9) {
                continue;
            }

            if (currentKey.position.equals(end)) {
                bestEnd = currentKey;
                break;
            }

            final Object2ObjectOpenHashMap<Position, Rail> edges = graph.get(currentKey.position);
            if (edges == null || edges.isEmpty()) {
                continue;
            }

            edges.forEach((neighbor, rail) -> {
                if (neighbor == null || rail == null) {
                    return;
                }

                final double speedLimit = rail.getSpeedLimitMetersPerMillisecond(currentKey.position);
                if (speedLimit <= 0) {
                    return;
                }

                final Angle requiredAngle = rail.getStartAngle(currentKey.position);
                if (currentKey.angle != null && currentKey.angle != requiredAngle && !rail.canTurnBack()) {
                    return;
                }

                final Angle nextAngle = rail.getStartAngle(neighbor).getOpposite();
                final PositionAngleKey neighborKey = new PositionAngleKey(neighbor, nextAngle);
                final double nextDistance = recordedDistance + rail.railMath.getLength() / speedLimit;
                if (nextDistance < distances.getOrDefault(neighborKey, Double.MAX_VALUE)) {
                    distances.put(neighborKey, nextDistance);
                    previousNode.put(neighborKey, currentKey);
                    previousRail.put(neighborKey, rail);
                    queue.add(new AbstractMap.SimpleImmutableEntry<>(neighborKey, nextDistance + jme$estimateCostMillis(neighbor, end, maxHeuristicSpeed)));
                }
            });
        }

        if (bestEnd == null) {
            return null;
        }

        final List<Object[]> path = new ArrayList<>();
        PositionAngleKey currentKey = bestEnd;
        while (!currentKey.equals(startKey)) {
            final PositionAngleKey previous = previousNode.get(currentKey);
            final Rail rail = previousRail.get(currentKey);
            if (previous == null || rail == null) {
                return null;
            }
            path.add(new Object[]{previous.position, currentKey.position, rail});
            currentKey = previous;
        }
        Collections.reverse(path);
        return new AbstractMap.SimpleImmutableEntry<>(path, distances.get(bestEnd));
    }

    @Unique
    private static double jme$estimateCostMillis(Position from, Position to, double maxSpeedMetersPerMillisecond) {
        if (from == null || to == null || maxSpeedMetersPerMillisecond <= 0) {
            return 0D;
        }

        final double dx = (double) (to.getX() - from.getX());
        final double dy = (double) (to.getY() - from.getY());
        final double dz = (double) (to.getZ() - from.getZ());
        final double distanceMeters = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return distanceMeters / maxSpeedMetersPerMillisecond;
    }

    @Unique
    private void jme$drawRailEdge(GuiDrawing guiDrawing, Position from, Position to, Rail rail, int color, double thickness, int mapWidth, int mapHeight) {
        final List<double[]> points = new ArrayList<>();
        rail.railMath.render((x1, z1, x2, z2, x3, z3, x4, z4, y1, y2) -> {
            final double centerXPrevious = (x1 + x2) * 0.5D;
            final double centerZPrevious = (z1 + z2) * 0.5D;
            final double centerXCurrent = (x3 + x4) * 0.5D;
            final double centerZCurrent = (z3 + z4) * 0.5D;
            jme$appendPolylinePoint(points, centerXPrevious, centerZPrevious);
            jme$appendPolylinePoint(points, centerXCurrent, centerZCurrent);
        }, 1, 0, 0);

        if (points.size() < 2) {
            jme$drawWorldSegment(guiDrawing, from.getX() + 0.5D, from.getZ() + 0.5D, to.getX() + 0.5D, to.getZ() + 0.5D, color, thickness, mapWidth, mapHeight);
            return;
        }

        final double fromX = from.getX() + 0.5D;
        final double fromZ = from.getZ() + 0.5D;
        final double[] firstPoint = points.get(0);
        final double[] lastPoint = points.get(points.size() - 1);
        if (Math.hypot(firstPoint[0] - fromX, firstPoint[1] - fromZ) > Math.hypot(lastPoint[0] - fromX, lastPoint[1] - fromZ)) {
            Collections.reverse(points);
        }

        for (int i = 1; i < points.size(); i++) {
            final double[] previousPoint = points.get(i - 1);
            final double[] currentPoint = points.get(i);
            jme$drawWorldSegment(guiDrawing, previousPoint[0], previousPoint[1], currentPoint[0], currentPoint[1], color, thickness, mapWidth, mapHeight);
        }
    }

    @Unique
    private List<DashboardMapOverlayCacheStore.RailSnapshot> jme$selectAllKnownRailsForOverlay(JmeConfig.DashboardRailOverlayMode overlayMode, int mapWidth, int mapHeight) {
        final String dimensionId = jme$getDashboardOverlayDimensionId();

        // Merge currently-known rails into the persistent cache. This walks every known rail (building and parsing a
        // hex id string for each) so it used to dominate frame time on large networks; only redo it when the rail data
        // changed, with a periodic refresh to pick up in-place edits (eg speed changes) that keep the counts the same.
        final long now = System.currentTimeMillis();
        final int railDataSignature = jme$getCombinedRailsHash(jme$getPreferredRailData());
        if (railDataSignature != jme$lastRailMergeSignature || !dimensionId.equals(jme$lastRailMergeDimension) || now - jme$lastRailMergeMillis >= JME_RAIL_MERGE_INTERVAL_MILLIS) {
            jme$lastRailMergeSignature = railDataSignature;
            jme$lastRailMergeDimension = dimensionId;
            jme$lastRailMergeMillis = now;
            final LinkedHashMap<String, Rail> liveRailsById = new LinkedHashMap<>();
            jme$appendKnownRails(liveRailsById, jme$getPreferredRailData());
            jme$appendKnownRails(liveRailsById, MinecraftClientData.getDashboardInstance());
            jme$appendKnownRails(liveRailsById, MinecraftClientData.getInstance());
            DashboardMapOverlayCacheStore.mergeLiveRails(dimensionId, liveRailsById.values());
        }

        // The whole network from the server's web map (the rails on screen, in the detail of the zoom), plus the rails this
        // client has seen; zoomed out only the web map's, which are simplified for the zoom.
        final double halfWidth = mapWidth / 2D / Math.max(1e-6, scale);
        final double halfHeight = mapHeight / 2D / Math.max(1e-6, scale);
        final List<DashboardMapOverlayCacheStore.RailSnapshot> remoteRails = org.justnoone.jme.client.DashboardRemoteMap.getRails(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight, scale);
        final List<DashboardMapOverlayCacheStore.RailSnapshot> cachedRails = scale >= 0.1D ? DashboardMapOverlayCacheStore.getRailsForRender(dimensionId) : null;
        final List<DashboardMapOverlayCacheStore.RailSnapshot> allRails;
        if (remoteRails.isEmpty()) {
            allRails = cachedRails;
        } else if (cachedRails == null || cachedRails.isEmpty()) {
            allRails = remoteRails;
        } else {
            final LinkedHashMap<String, DashboardMapOverlayCacheStore.RailSnapshot> merged = new LinkedHashMap<>();
            for (final DashboardMapOverlayCacheStore.RailSnapshot rail : cachedRails) {
                merged.put(rail.id, rail);
            }
            for (final DashboardMapOverlayCacheStore.RailSnapshot rail : remoteRails) {
                merged.putIfAbsent(rail.id, rail);
            }
            allRails = new ArrayList<>(merged.values());
        }
        if (allRails == null || allRails.isEmpty()) {
            return Collections.emptyList();
        }

        final int cellSize = 26;
        final int maxPerCell = Math.max(1, Math.min(64, JmeConfig.dashboardRailOverlayCullMaxPerCell()));
        final Map<Long, Integer> countsByCell = new HashMap<>();
        final List<DashboardMapOverlayCacheStore.RailSnapshot> result = new ArrayList<>();

        for (final DashboardMapOverlayCacheStore.RailSnapshot rail : allRails) {
            if (rail == null || rail.points == null || rail.points.size() < 2) {
                continue;
            }

            final double[] mid = rail.points.get(rail.points.size() / 2);
            if (mid == null || mid.length < 2) {
                continue;
            }

            // Whether any part of the rail is on screen: zoomed in, a long rail crosses the map with its middle far
            // outside it, and testing only the middle dropped every rail but the short ones near the player.
            double minMapX = Double.MAX_VALUE, minMapY = Double.MAX_VALUE, maxMapX = -Double.MAX_VALUE, maxMapY = -Double.MAX_VALUE;
            for (final double[] point : rail.points) {
                if (point == null || point.length < 2) {
                    continue;
                }
                final double pointMapX = jme$toMapX(point[0]);
                final double pointMapY = jme$toMapY(point[1]);
                minMapX = Math.min(minMapX, pointMapX);
                minMapY = Math.min(minMapY, pointMapY);
                maxMapX = Math.max(maxMapX, pointMapX);
                maxMapY = Math.max(maxMapY, pointMapY);
            }
            if (maxMapX < -cellSize || maxMapY < -cellSize || minMapX > mapWidth + cellSize || minMapY > mapHeight + cellSize) {
                continue;
            }

            if (overlayMode == JmeConfig.DashboardRailOverlayMode.CULL) {
                // The rail's cell: its middle, or the nearest place on screen when the middle is off it.
                final double mapX = Math.max(0, Math.min(mapWidth, jme$toMapX(mid[0])));
                final double mapY = Math.max(0, Math.min(mapHeight, jme$toMapY(mid[1])));
                final int cellX = (int) Math.floor(mapX / cellSize);
                final int cellY = (int) Math.floor(mapY / cellSize);
                final long cellKey = (((long) cellX) << 32) ^ (cellY & 0xFFFFFFFFL);
                final int count = countsByCell.getOrDefault(cellKey, 0);
                if (count >= maxPerCell) {
                    continue;
                }
                countsByCell.put(cellKey, count + 1);
            }

            result.add(rail);
        }

        return result;
    }

    @Unique
    private void jme$drawKnownRails(
            GuiDrawing guiDrawing,
            List<DashboardMapOverlayCacheStore.RailSnapshot> rails,
            double thickness,
            int mapWidth,
            int mapHeight,
            boolean dimmed
    ) {
        if (rails == null || rails.isEmpty()) {
            return;
        }

        final int alpha = dimmed ? 0x70 : 0x95;
        for (final DashboardMapOverlayCacheStore.RailSnapshot rail : rails) {
            if (rail == null || rail.points == null || rail.points.size() < 2) {
                continue;
            }

            final int railColor = jme$getRailOverlayColor(rail, alpha);
            jme$drawRailPolyline(guiDrawing, rail.points, railColor, thickness, mapWidth, mapHeight);
        }
    }

    @Unique
    private static int jme$getRailOverlayColor(DashboardMapOverlayCacheStore.RailSnapshot rail, int alpha) {
        if (rail == null) {
            return jme$withAlpha(0x3F8BFF, alpha);
        }

        if (rail.isPlatform) {
            return jme$withAlpha(RailType.PLATFORM.color, alpha);
        }
        if (rail.isSiding) {
            return jme$withAlpha(RailType.SIDING.color, alpha);
        }
        if (rail.canTurnBack) {
            return jme$withAlpha(RailType.TURN_BACK.color, alpha);
        }

        return jme$getRailSpeedColor(rail.speedKmh, alpha);
    }

    @Unique
    private void jme$drawKnownSignalArrows(GuiDrawing guiDrawing, List<DashboardMapOverlayCacheStore.RailSnapshot> rails, int color, double thickness, int mapWidth, int mapHeight) {
        if (rails == null || rails.isEmpty()) {
            return;
        }

        for (final DashboardMapOverlayCacheStore.RailSnapshot rail : rails) {
            if (rail == null || !rail.hasSignals || rail.points == null || rail.points.size() < 2) {
                continue;
            }

            final List<double[]> points = rail.points;
            if (points.size() < 2) {
                continue;
            }

            if (rail.allowForward) {
                final double[] start = points.get(0);
                final double[] startNext = points.get(1);
                jme$drawArrowWorld(guiDrawing, start[0], start[1], startNext[0], startNext[1], color, thickness, mapWidth, mapHeight);
            }

            if (rail.allowReverse) {
                final double[] end = points.get(points.size() - 1);
                final double[] endPrevious = points.get(points.size() - 2);
                jme$drawArrowWorld(guiDrawing, end[0], end[1], endPrevious[0], endPrevious[1], color, thickness, mapWidth, mapHeight);
            }
        }
    }

    @Unique
    private void jme$drawRailPolyline(GuiDrawing guiDrawing, List<double[]> points, int color, double thickness, int mapWidth, int mapHeight) {
        if (points == null || points.size() < 2) {
            return;
        }

        for (int i = 1; i < points.size(); i++) {
            final double[] previous = points.get(i - 1);
            final double[] current = points.get(i);
            if (previous == null || current == null || previous.length < 2 || current.length < 2) {
                continue;
            }
            jme$drawWorldSegment(guiDrawing, previous[0], previous[1], current[0], current[1], color, thickness, mapWidth, mapHeight);
        }
    }

    @Unique
    private void jme$drawRailSignalArrows(GuiDrawing guiDrawing, Position from, Position to, Rail rail, int color, double thickness, int mapWidth, int mapHeight) {
        if (rail.getSignalColors().isEmpty()) {
            return;
        }

        final boolean allowForward = rail.getSpeedLimitMetersPerMillisecond(from) > 0;
        final boolean allowReverse = rail.getSpeedLimitMetersPerMillisecond(to) > 0;

        final List<double[]> points = new ArrayList<>();
        rail.railMath.render((x1, z1, x2, z2, x3, z3, x4, z4, y1, y2) -> {
            final double centerXPrevious = (x1 + x2) * 0.5D;
            final double centerZPrevious = (z1 + z2) * 0.5D;
            final double centerXCurrent = (x3 + x4) * 0.5D;
            final double centerZCurrent = (z3 + z4) * 0.5D;
            jme$appendPolylinePoint(points, centerXPrevious, centerZPrevious);
            jme$appendPolylinePoint(points, centerXCurrent, centerZCurrent);
        }, 1, 0, 0);

        if (points.size() < 2) {
            if (allowForward) {
                jme$drawArrowWorld(guiDrawing, from.getX() + 0.5D, from.getZ() + 0.5D, to.getX() + 0.5D, to.getZ() + 0.5D, color, thickness, mapWidth, mapHeight);
            }
            if (allowReverse) {
                jme$drawArrowWorld(guiDrawing, to.getX() + 0.5D, to.getZ() + 0.5D, from.getX() + 0.5D, from.getZ() + 0.5D, color, thickness, mapWidth, mapHeight);
            }
            return;
        }

        final double fromX = from.getX() + 0.5D;
        final double fromZ = from.getZ() + 0.5D;
        final double[] firstPoint = points.get(0);
        final double[] lastPoint = points.get(points.size() - 1);
        if (Math.hypot(firstPoint[0] - fromX, firstPoint[1] - fromZ) > Math.hypot(lastPoint[0] - fromX, lastPoint[1] - fromZ)) {
            Collections.reverse(points);
        }

        final double[] start = points.get(0);
        final double[] startNext = points.get(1);
        final double[] end = points.get(points.size() - 1);
        final double[] endPrevious = points.get(points.size() - 2);
        if (allowForward) {
            jme$drawArrowWorld(guiDrawing, start[0], start[1], startNext[0], startNext[1], color, thickness, mapWidth, mapHeight);
        }
        if (allowReverse) {
            jme$drawArrowWorld(guiDrawing, end[0], end[1], endPrevious[0], endPrevious[1], color, thickness, mapWidth, mapHeight);
        }
    }

    @Unique
    private void jme$drawArrowWorld(
            GuiDrawing guiDrawing,
            double fromX,
            double fromZ,
            double toX,
            double toZ,
            int color,
            double thickness,
            int mapWidth,
            int mapHeight
    ) {
        final double dx = toX - fromX;
        final double dz = toZ - fromZ;
        final double distance = Math.hypot(dx, dz);
        if (distance < 0.001D) {
            return;
        }

        final double ux = dx / distance;
        final double uz = dz / distance;
        final double px = -uz;
        final double pz = ux;

        final double baseX = fromX + ux * 0.35D;
        final double baseZ = fromZ + uz * 0.35D;
        final double tipX = fromX + ux * 1.05D;
        final double tipZ = fromZ + uz * 1.05D;
        final double wingLength = 0.42D;
        final double wingWidth = 0.22D;
        final double wingLeftX = tipX - ux * wingLength + px * wingWidth;
        final double wingLeftZ = tipZ - uz * wingLength + pz * wingWidth;
        final double wingRightX = tipX - ux * wingLength - px * wingWidth;
        final double wingRightZ = tipZ - uz * wingLength - pz * wingWidth;

        jme$drawWorldSegment(guiDrawing, baseX, baseZ, tipX, tipZ, color, thickness, mapWidth, mapHeight);
        jme$drawWorldSegment(guiDrawing, tipX, tipZ, wingLeftX, wingLeftZ, color, Math.max(0.8D, thickness * 0.9D), mapWidth, mapHeight);
        jme$drawWorldSegment(guiDrawing, tipX, tipZ, wingRightX, wingRightZ, color, Math.max(0.8D, thickness * 0.9D), mapWidth, mapHeight);
    }

    @Unique
    private static void jme$appendKnownRails(LinkedHashMap<String, Rail> railsById, MinecraftClientData railData) {
        if (railData == null) {
            return;
        }
        railData.rails.forEach(rail -> railsById.putIfAbsent(rail.getHexId(), rail));
        railData.railIdMap.values().forEach(rail -> railsById.putIfAbsent(rail.getHexId(), rail));
        railData.positionsToRail.values().forEach(edges -> edges.values().forEach(rail -> railsById.putIfAbsent(rail.getHexId(), rail)));
    }

    @Unique
    private void jme$drawVisibleVehicles(GuiDrawing guiDrawing, Route editingRoute, int mapWidth, int mapHeight) {
        final String dimensionId = jme$getDashboardOverlayDimensionId();

        // Merge live vehicles into the persistent cache.
        final LinkedHashMap<Long, VehicleExtension> liveVehiclesById = new LinkedHashMap<>();
        jme$appendVehicles(liveVehiclesById, jme$getPreferredRailData());
        jme$appendVehicles(liveVehiclesById, MinecraftClientData.getDashboardInstance());
        jme$appendVehicles(liveVehiclesById, MinecraftClientData.getInstance());
        DashboardMapOverlayCacheStore.mergeLiveVehicles(dimensionId, liveVehiclesById.values());

        final List<DashboardMapOverlayCacheStore.VehicleSnapshot> vehicles = DashboardMapOverlayCacheStore.getVehiclesForRender(dimensionId);
        if (vehicles == null || vehicles.isEmpty()) {
            return;
        }

        final int margin = 20;
        for (final DashboardMapOverlayCacheStore.VehicleSnapshot vehicle : vehicles) {
            if (vehicle == null) {
                continue;
            }

            final double mapX = jme$toMapX(vehicle.x);
            final double mapY = jme$toMapY(vehicle.z);
            if (mapX < -margin || mapY < -margin || mapX > mapWidth + margin || mapY > mapHeight + margin) {
                continue;
            }

            final long vehicleRouteId = vehicle.routeId;
            final boolean isFocusedRoute = editingRoute != null && vehicleRouteId == editingRoute.getId();
            final int routeColor = jme$getRouteColor(vehicleRouteId);
            final int markerColor = editingRoute == null ? jme$withAlpha(routeColor, 0xE6) : (isFocusedRoute ? jme$withAlpha(routeColor, 0xEE) : jme$withAlpha(0xB4B4B4, 0x99));
            final int outlineColor = editingRoute == null ? 0xA0000000 : (isFocusedRoute ? 0xCC000000 : 0x88000000);

            jme$drawPoint(guiDrawing, vehicle.x, vehicle.z, 2.4D, outlineColor, mapWidth, mapHeight);
            jme$drawPoint(guiDrawing, vehicle.x, vehicle.z, 1.6D, markerColor, mapWidth, mapHeight);
        }
    }

    @Unique
    private static void jme$appendVehicles(LinkedHashMap<Long, VehicleExtension> vehiclesById, MinecraftClientData railData) {
        if (railData == null) {
            return;
        }
        railData.vehicles.forEach(vehicle -> vehiclesById.putIfAbsent(vehicle.getId(), vehicle));
    }

    @Unique
    private static String jme$getDashboardOverlayDimensionId() {
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client == null) {
                return "";
            }
            final ClientWorld clientWorld = client.getWorldMapped();
            if (clientWorld == null) {
                return "";
            }
            final String worldId = Init.getWorldId(new World(clientWorld.data));
            return worldId == null ? "" : worldId;
        } catch (Exception ignored) {
            return "";
        }
    }

    @Unique
    private static int jme$getRouteColor(long routeId) {
        if (routeId == 0) {
            return 0xFFFFFF;
        }
        final MinecraftClientData preferred = jme$getPreferredRailData();
        if (preferred != null && preferred.routeIdMap.containsKey(routeId)) {
            return preferred.routeIdMap.get(routeId).getColor() & 0xFFFFFF;
        }
        final MinecraftClientData dashboard = MinecraftClientData.getDashboardInstance();
        if (dashboard != null && dashboard.routeIdMap.containsKey(routeId)) {
            return dashboard.routeIdMap.get(routeId).getColor() & 0xFFFFFF;
        }
        final MinecraftClientData live = MinecraftClientData.getInstance();
        if (live != null && live.routeIdMap.containsKey(routeId)) {
            return live.routeIdMap.get(routeId).getColor() & 0xFFFFFF;
        }
        return 0xFFFFFF;
    }

    @Unique
    private void jme$drawWorldSegment(GuiDrawing guiDrawing, double worldX1, double worldZ1, double worldX2, double worldZ2, int color, double thickness, int mapWidth, int mapHeight) {
        final double radius = thickness / 2D;
        final double fromX = jme$toMapX(worldX1);
        final double fromY = jme$toMapY(worldZ1);
        final double toX = jme$toMapX(worldX2);
        final double toY = jme$toMapY(worldZ2);

        // Only the part on the map is drawn dot by dot: zoomed in, a long segment is thousands of pixels long.
        double tStart = 0, tEnd = 1;
        final double dx = toX - fromX, dy = toY - fromY;
        final double[] p = {-dx, dx, -dy, dy};
        final double[] q = {fromX + radius, mapWidth + radius - fromX, fromY + radius, mapHeight + radius - fromY};
        for (int k = 0; k < 4; k++) {
            if (p[k] == 0) {
                if (q[k] < 0) {
                    return;
                }
            } else {
                final double r = q[k] / p[k];
                if (p[k] < 0) {
                    tStart = Math.max(tStart, r);
                } else {
                    tEnd = Math.min(tEnd, r);
                }
            }
        }
        if (tStart > tEnd) {
            return;
        }
        final double x1 = fromX + dx * tStart;
        final double y1 = fromY + dy * tStart;
        final double x2 = fromX + dx * tEnd;
        final double y2 = fromY + dy * tEnd;

        final double distance = Math.hypot(x2 - x1, y2 - y1);
        final int steps = Math.max(1, (int) Math.ceil(distance / Math.max(0.7D, thickness * 0.65D)));

        for (int i = 0; i <= steps; i++) {
            final double t = i / (double) steps;
            final double x = x1 + (x2 - x1) * t;
            final double y = y1 + (y2 - y1) * t;
            if (x + radius < 0 || y + radius < 0 || x - radius > mapWidth || y - radius > mapHeight) {
                continue;
            }
            guiDrawing.drawRectangle(jme$getX2() + x - radius, jme$getY2() + y - radius, jme$getX2() + x + radius, jme$getY2() + y + radius, color);
        }
    }

    private void jme$drawPoint(GuiDrawing guiDrawing, Position position, double radius, int color, int mapWidth, int mapHeight) {
        jme$drawPoint(guiDrawing, position.getX() + 0.5D, position.getZ() + 0.5D, radius, color, mapWidth, mapHeight);
    }

    @Unique
    private void jme$drawPoint(GuiDrawing guiDrawing, double worldX, double worldZ, double radius, int color, int mapWidth, int mapHeight) {
        final double x = jme$toMapX(worldX);
        final double y = jme$toMapY(worldZ);
        if (x + radius < 0 || y + radius < 0 || x - radius > mapWidth || y - radius > mapHeight) {
            return;
        }
        guiDrawing.drawRectangle(jme$getX2() + x - radius, jme$getY2() + y - radius, jme$getX2() + x + radius, jme$getY2() + y + radius, color);
    }

    @Unique
    private void jme$drawWaypoints(GuiDrawing guiDrawing, int mapWidth, int mapHeight) {
        final java.util.Collection<WaypointRegistry.Waypoint> waypoints = WaypointRegistry.getAll();
        if (waypoints.isEmpty()) {
            return;
        }

        final double markerRadius = 2.5D;

        for (final WaypointRegistry.Waypoint wp : waypoints) {
            if (wp == null || wp.position == null) {
                continue;
            }

            final double worldX = wp.position.getX() + 0.5D;
            final double worldZ = wp.position.getZ() + 0.5D;
            final double mapX = jme$toMapX(worldX);
            final double mapY = jme$toMapY(worldZ);

            // Skip off-screen waypoints.
            if (mapX < -50 || mapY < -50 || mapX > mapWidth + 50 || mapY > mapHeight + 50) {
                continue;
            }

            // Draw diamond marker (rotated square) at waypoint position, styled like station icons.
            final int wpColor = jme$withAlpha(wp.color == 0 ? 0x6C63FF : wp.color, 0xD0);
            jme$drawDiamond(guiDrawing, mapX, mapY, markerRadius, wpColor);
        }
    }

    @Unique
    private void jme$drawDiamond(GuiDrawing guiDrawing, double centerX, double centerY, double size, int color) {
        // Draw a small diamond (rotated square) shape using rectangles.
        final double halfDiag = size * 0.707D;
        guiDrawing.drawRectangle(jme$getX2() + centerX - halfDiag, jme$getY2() + centerY - 0.5D, jme$getX2() + centerX + halfDiag, jme$getY2() + centerY + 0.5D, color);
        guiDrawing.drawRectangle(jme$getX2() + centerX - 0.5D, jme$getY2() + centerY - halfDiag, jme$getX2() + centerX + 0.5D, jme$getY2() + centerY + halfDiag, color);
    }

    private double jme$toMapX(double worldX) {
        return (worldX - centerX) * scale + jme$getWidth2() / 2D;
    }

    private double jme$toMapY(double worldZ) {
        return (worldZ - centerY) * scale + jme$getHeight2() / 2D;
    }

    private static int jme$withSaturation(int rgb, float saturationMultiplier) {
        final int red = rgb >> 16 & 0xFF;
        final int green = rgb >> 8 & 0xFF;
        final int blue = rgb & 0xFF;
        final float[] hsb = Color.RGBtoHSB(red, green, blue, null);
        final int saturated = Color.HSBtoRGB(hsb[0], Math.max(0, Math.min(1, hsb[1] * saturationMultiplier)), hsb[2]);
        return saturated & 0xFFFFFF;
    }

    private static int jme$withAlpha(int rgb, int alpha) {
        return (alpha & 0xFF) << 24 | (rgb & 0xFFFFFF);
    }

    @Unique
    private static int jme$getRailSpeedColor(int speedKmh, int alpha) {
        final int clampedSpeed = (int) Math.max(1L, Math.min((long) org.justnoone.jme.rail.MagicRailConstants.MAX_SPEED_KMH, speedKmh <= 0 ? 1 : speedKmh));
        final int rgb = MagicRailSpeedColor.colorForSpeed(clampedSpeed) & 0xFFFFFF;
        return jme$withAlpha(rgb, alpha);
    }

    @Unique
    private static int jme$getRailSpeedColor(Rail rail, int alpha) {
        if (rail == null) {
            return jme$withAlpha(0x3F8BFF, alpha);
        }

        final long speedForward = rail.getSpeedLimitKilometersPerHour(false);
        final long speedReverse = rail.getSpeedLimitKilometersPerHour(true);
        final long resolvedSpeed = Math.max(speedForward, speedReverse);
        return jme$getRailSpeedColor((int) resolvedSpeed, alpha);
    }

    private int jme$getX2() {
        return ((WidgetMap) (Object) this).getX2();
    }

    private int jme$getY2() {
        return ((WidgetMap) (Object) this).getY2();
    }

    private int jme$getWidth2() {
        return ((WidgetMap) (Object) this).getWidth2();
    }

    private int jme$getHeight2() {
        return ((WidgetMap) (Object) this).getHeight2();
    }

    @Unique
    private static void jme$appendPolylinePoint(List<double[]> points, double x, double z) {
        if (points.isEmpty()) {
            points.add(new double[]{x, z});
            return;
        }
        final double[] previousPoint = points.get(points.size() - 1);
        if (Math.hypot(previousPoint[0] - x, previousPoint[1] - z) > 0.08D) {
            points.add(new double[]{x, z});
        }
    }

    @Unique
    private static MinecraftClientData jme$getPreferredRailData() {
        final MinecraftClientData dashboardData = MinecraftClientData.getDashboardInstance();
        if (dashboardData != null && !dashboardData.rails.isEmpty() && !dashboardData.positionsToRail.isEmpty()) {
            return dashboardData;
        }
        final MinecraftClientData liveData = MinecraftClientData.getInstance();
        if (liveData != null && !liveData.rails.isEmpty() && !liveData.positionsToRail.isEmpty()) {
            return liveData;
        }
        return dashboardData;
    }

    @Unique
    private static int jme$getCombinedRailsHash(MinecraftClientData preferredData) {
        // IMPORTANT: avoid calling hashCode() on large rail collections every render tick.
        // MTR tends to replace these collections on sync, so identity + sizes are a good, cheap invalidation key.
        int hash = 1;
        hash = 31 * hash + jme$getRailDataSignature(preferredData);
        hash = 31 * hash + jme$getRailDataSignature(MinecraftClientData.getDashboardInstance());
        hash = 31 * hash + jme$getRailDataSignature(MinecraftClientData.getInstance());
        return hash;
    }

    @Unique
    private static int jme$getRailDataSignature(MinecraftClientData data) {
        if (data == null) {
            return 0;
        }

        int sig = 1;

        try {
            sig = 31 * sig + System.identityHashCode(data.rails);
            sig = 31 * sig + (data.rails == null ? 0 : data.rails.size());
        } catch (Exception ignored) {
        }

        try {
            sig = 31 * sig + System.identityHashCode(data.railIdMap);
            sig = 31 * sig + (data.railIdMap == null ? 0 : data.railIdMap.size());
        } catch (Exception ignored) {
        }

        try {
            sig = 31 * sig + System.identityHashCode(data.positionsToRail);
            sig = 31 * sig + (data.positionsToRail == null ? 0 : data.positionsToRail.size());
        } catch (Exception ignored) {
        }

        return sig;
    }

    @Unique
    private static Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> jme$getRailGraph(MinecraftClientData preferredData) {
        final int railsHash = jme$getCombinedRailsHash(preferredData);
        if (jme$mergedGraphHash == railsHash && !jme$mergedGraph.isEmpty()) {
            return jme$mergedGraph;
        }

        jme$mergedGraph.clear();
        jme$appendGraphData(jme$mergedGraph, preferredData);
        jme$appendGraphData(jme$mergedGraph, MinecraftClientData.getDashboardInstance());
        jme$appendGraphData(jme$mergedGraph, MinecraftClientData.getInstance());
        jme$mergedGraphHash = railsHash;
        return jme$mergedGraph;
    }

    @Unique
    private static void jme$appendGraphData(
            Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> targetGraph,
            MinecraftClientData sourceData
    ) {
        if (sourceData == null) {
            return;
        }

        sourceData.positionsToRail.forEach((position1, connections) -> {
            if (position1 == null || connections == null || connections.isEmpty()) {
                return;
            }
            final Object2ObjectOpenHashMap<Position, Rail> edges = targetGraph.computeIfAbsent(position1, ignored -> new Object2ObjectOpenHashMap<>());
            connections.forEach((position2, rail) -> {
                if (position2 == null || rail == null) {
                    return;
                }
                // Respect one-way tracks.
                if (rail.getSpeedLimitMetersPerMillisecond(position1) <= 0) {
                    return;
                }
                edges.put(position2, rail);
            });
        });

        sourceData.rails.forEach(rail -> jme$addRailFromHexId(targetGraph, rail));
        sourceData.railIdMap.values().forEach(rail -> jme$addRailFromHexId(targetGraph, rail));
    }

    @Unique
    private static void jme$addRailFromHexId(
            Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> targetGraph,
            Rail rail
    ) {
        if (rail == null) {
            return;
        }
        final Position[] positions = jme$parseRailPositions(rail.getHexId());
        final Position position1 = positions[0];
        final Position position2 = positions[1];
        if (position1 == null || position2 == null) {
            return;
        }

        // Respect one-way tracks: only add a directed edge if the rail allows travel from that node.
        if (rail.getSpeedLimitMetersPerMillisecond(position1) > 0) {
            targetGraph.computeIfAbsent(position1, ignored -> new Object2ObjectOpenHashMap<>()).put(position2, rail);
        }
        if (rail.getSpeedLimitMetersPerMillisecond(position2) > 0) {
            targetGraph.computeIfAbsent(position2, ignored -> new Object2ObjectOpenHashMap<>()).put(position1, rail);
        }
    }

    @Unique
    private static Position[] jme$parseRailPositions(String railId) {
        try {
            if (railId == null) {
                return new Position[]{null, null};
            }
            final String[] split = railId.split("-");
            if (split.length != 6) {
                return new Position[]{null, null};
            }
            return new Position[]{
                    new Position(Long.parseUnsignedLong(split[0], 16), Long.parseUnsignedLong(split[1], 16), Long.parseUnsignedLong(split[2], 16)),
                    new Position(Long.parseUnsignedLong(split[3], 16), Long.parseUnsignedLong(split[4], 16), Long.parseUnsignedLong(split[5], 16))
            };
        } catch (Exception ignored) {
            return new Position[]{null, null};
        }
    }

}
