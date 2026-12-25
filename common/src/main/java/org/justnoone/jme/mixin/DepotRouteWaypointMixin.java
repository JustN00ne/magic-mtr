package org.justnoone.jme.mixin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.justnoone.jme.rail.RouteWaypointRegistry;
import org.justnoone.jme.util.PositionPathFinder;
import org.mtr.core.data.Data;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.TransportMode;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Route waypoints ({@link RouteWaypointRegistry}): once MTR has found the way along all stops of a depot, every way from
 * a stop to the next one that has waypoints is found again through them, in order: from the stop to the first waypoint,
 * from there to the next, ..., and from the last one to the next stop. A way that cannot be found keeps MTR's path (and
 * is logged), so a waypoint on a rail that was removed never stops the depot from running.
 * <p>
 * The changed path is what MTR then saves and gives to the sidings, so it survives restarts.
 */
@Mixin(value = Depot.class, remap = false)
public abstract class DepotRouteWaypointMixin {

    @Unique
    private static final Logger JME_LOGGER = LogManager.getLogger("MAGIC");

    @Unique
    private static final long JME_LEG_TIME_BUDGET_MILLIS = 400;

    @Unique
    private static volatile Field jme$dataField;

    @Shadow
    @Final
    private ObjectArrayList<PathData> path;

    @Shadow
    @Final
    private ObjectArrayList<?> platformsInRoute;

    @Shadow
    public abstract long getCruisingAltitude();

    /**
     * MTR's "path found" callback of {@code Depot#tick}, before it saves the path and generates the sidings' paths.
     */
    @Inject(method = "lambda$tick$3", at = @At("HEAD"), remap = false, require = 0)
    private void jme$applyRouteWaypoints(CallbackInfo ci) {
        if (RouteWaypointRegistry.isEmpty() || path == null || path.isEmpty() || platformsInRoute == null || platformsInRoute.size() < 2) {
            return;
        }
        try {
            final Depot depot = (Depot) (Object) this;
            final Data data = jme$getData(depot);
            if (data == null) {
                return;
            }
            final TransportMode transportMode = depot.getTransportMode();
            for (int stop = 0; stop < platformsInRoute.size() - 1; stop++) {
                final DepotPlatformRouteDetailsAccessor from = (DepotPlatformRouteDetailsAccessor) platformsInRoute.get(stop);
                final DepotPlatformRouteDetailsAccessor to = (DepotPlatformRouteDetailsAccessor) platformsInRoute.get(stop + 1);
                final Route route = from.jme$getRoute();
                if (route == null || from.jme$getPlatform() == null || to.jme$getPlatform() == null) {
                    continue;
                }
                final List<Position> waypoints = RouteWaypointRegistry.getBetween(route.getId(), jme$getPlatformIds(route), from.jme$getPlatformIndex());
                if (!waypoints.isEmpty()) {
                    jme$rerouteSegment(depot, data, transportMode, stop, from.jme$getPlatform(), to.jme$getPlatform(), waypoints);
                }
            }
        } catch (Throwable throwable) {
            // Never stop a depot from running because of waypoints.
            JME_LOGGER.warn("[MAGIC] Route waypoints could not be applied", throwable);
        }
    }

    /**
     * Replaces the way from stop {@code stop} to the next one by one through the waypoints.
     */
    @Unique
    private void jme$rerouteSegment(Depot depot, Data data, TransportMode transportMode, int stop, Platform fromPlatform, Platform toPlatform, List<Position> waypoints) {
        // The rail of the train's stop at the first platform, and the rail of its stop at the next one.
        int arrivalIndex = -1;
        for (int i = 0; i < path.size(); i++) {
            final PathData pathData = path.get(i);
            if (pathData.getSavedRailBaseId() == fromPlatform.getId() && pathData.getStopIndex() == stop) {
                arrivalIndex = i;
            }
        }
        if (arrivalIndex < 0) {
            return;
        }
        int nextIndex = -1;
        for (int i = arrivalIndex + 1; i < path.size(); i++) {
            final PathData pathData = path.get(i);
            if (pathData.getSavedRailBaseId() == toPlatform.getId() && pathData.getStopIndex() == stop + 1) {
                nextIndex = i;
                break;
            }
        }
        if (nextIndex < 0) {
            return;
        }

        final PathData arrival = path.get(arrivalIndex);
        // getOrderedPosition1/2 are the rail's ends in sorted order; reversePositions says the train runs from 2 to 1.
        final Position start = arrival.reversePositions ? arrival.getOrderedPosition1() : arrival.getOrderedPosition2();
        final Position arrivalFrom = arrival.reversePositions ? arrival.getOrderedPosition2() : arrival.getOrderedPosition1();
        final Rail arrivalRail = Data.tryGet(data.positionsToRail, arrivalFrom, start);
        Angle angle = arrivalRail == null ? null : arrivalRail.getStartAngle(start).getOpposite();

        final ObjectArrayList<Position> nodes = new ObjectArrayList<>();
        nodes.add(start);
        for (final Position waypoint : waypoints) {
            final Position legStart = nodes.get(nodes.size() - 1);
            final PositionPathFinder.NodePath leg = PositionPathFinder.findNodePath(data, transportMode, legStart, angle, waypoint, System.currentTimeMillis() + JME_LEG_TIME_BUDGET_MILLIS);
            if (leg == null) {
                JME_LOGGER.warn("[MAGIC] Depot {}: no way from {} to the waypoint at {} {} {}; the trains keep MTR's way to {}",
                        depot.getName(), legStart.getX() + " " + legStart.getY() + " " + legStart.getZ(), waypoint.getX(), waypoint.getY(), waypoint.getZ(), toPlatform.getName());
                return;
            }
            for (int i = 1; i < leg.positions.size(); i++) {
                nodes.add(leg.positions.get(i));
            }
            angle = leg.endAngle;
        }

        final Position last = nodes.get(nodes.size() - 1);
        final ObjectArrayList<PathData> lastLeg = PositionPathFinder.findPath(data, transportMode, last, angle, toPlatform, stop, getCruisingAltitude(), JME_LEG_TIME_BUDGET_MILLIS, 48);
        final ObjectArrayList<PathData> legs = PositionPathFinder.toPathData(data, nodes, stop);
        if (lastLeg.isEmpty() || (nodes.size() > 1 && legs.isEmpty())) {
            JME_LOGGER.warn("[MAGIC] Depot {}: no way from the last waypoint to {}; the trains keep MTR's way", depot.getName(), toPlatform.getName());
            return;
        }
        final PathData lastLegEnd = lastLeg.get(lastLeg.size() - 1);
        if (lastLegEnd.getSavedRailBaseId() != toPlatform.getId()) {
            return;
        }

        // Replace everything after the first stop up to and including the stop at the next platform. The new path is put
        // together first and swapped in at once: addElements(elements()) handed MTR's PathData[] an Object[] (a
        // ClassCastException after the old way was already removed), so the trains jumped from the platform straight
        // to the following stop across the countryside.
        final ObjectArrayList<PathData> newPath = new ObjectArrayList<>(path.size() - (nextIndex - arrivalIndex) + legs.size() + lastLeg.size());
        for (int i = 0; i <= arrivalIndex; i++) {
            newPath.add(path.get(i));
        }
        newPath.addAll(legs);
        newPath.addAll(lastLeg);
        for (int i = nextIndex + 1; i < path.size(); i++) {
            newPath.add(path.get(i));
        }
        path.clear();
        path.addAll(newPath);
    }

    @Unique
    private static long[] jme$getPlatformIds(Route route) {
        final ObjectArrayList<RoutePlatformData> routePlatforms = route.getRoutePlatforms();
        final long[] platformIds = new long[routePlatforms.size()];
        for (int i = 0; i < platformIds.length; i++) {
            platformIds[i] = ((RoutePlatformDataAccessor) (Object) routePlatforms.get(i)).jme$getPlatformId();
        }
        return platformIds;
    }

    @Unique
    private static Data jme$getData(Depot depot) {
        try {
            Field dataField = jme$dataField;
            if (dataField == null) {
                Class<?> check = depot.getClass();
                while (check != null && dataField == null) {
                    try {
                        dataField = check.getDeclaredField("data");
                    } catch (NoSuchFieldException ignored) {
                        check = check.getSuperclass();
                    }
                }
                if (dataField == null) {
                    return null;
                }
                dataField.setAccessible(true);
                jme$dataField = dataField;
            }
            final Object dataObject = dataField.get(depot);
            return dataObject instanceof Data ? (Data) dataObject : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
