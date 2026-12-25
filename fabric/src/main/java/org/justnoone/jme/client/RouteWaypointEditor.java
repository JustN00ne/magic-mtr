package org.justnoone.jme.client;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.mixin.RoutePlatformDataAccessor;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.network.MagicRouteStateSync;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.RouteWaypointRegistry;
import org.mtr.core.data.Position;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The waypoints of the route being edited on the MTR dashboard. Clicking a rail node next to the route adds one after the
 * selected stop (or the last stop), a right click on a waypoint removes it. The changes are sent to the server when the
 * route editing ends.
 */
public final class RouteWaypointEditor {

    private static long routeId;
    private static final List<RouteWaypointRegistry.Waypoint> WAYPOINTS = new ArrayList<>();
    private static boolean dirty;

    private RouteWaypointEditor() {
    }

    /**
     * The waypoints of the route, from the edits not yet sent when it is the route being edited.
     */
    public static List<RouteWaypointRegistry.Waypoint> get(Route route) {
        if (route == null) {
            return Collections.emptyList();
        }
        return route.getId() == routeId && dirty ? Collections.unmodifiableList(WAYPOINTS) : RouteWaypointRegistry.get(route.getId());
    }

    /**
     * Adds a waypoint after the stop {@code afterIndex} (after the waypoints it already has).
     *
     * @return why it was not added, or {@code null}
     */
    @Nullable
    public static String add(Route route, int afterIndex, int slot, Position position) {
        begin(route);
        final long[] platformIds = getPlatformIds(route);
        if (afterIndex < 0 || afterIndex >= platformIds.length) {
            return "Add a first stop to the route before its waypoints";
        }
        if (WAYPOINTS.size() >= RouteWaypointRegistry.MAX_WAYPOINTS_PER_ROUTE) {
            return "A route has at most " + RouteWaypointRegistry.MAX_WAYPOINTS_PER_ROUTE + " waypoints";
        }
        for (final RouteWaypointRegistry.Waypoint waypoint : WAYPOINTS) {
            if (waypoint.position.equals(position) && RouteWaypointRegistry.resolveStopIndex(waypoint, platformIds) == afterIndex) {
                return "This node is already a waypoint of this stop";
            }
        }
        // Before the slot-th waypoint of that stop, or after its last one.
        int insertAt = WAYPOINTS.size();
        int seen = 0;
        for (int i = 0; i < WAYPOINTS.size(); i++) {
            final int stop = RouteWaypointRegistry.resolveStopIndex(WAYPOINTS.get(i), platformIds);
            if (stop == afterIndex) {
                if (seen == slot) {
                    insertAt = i;
                    break;
                }
                seen++;
            } else if (stop > afterIndex) {
                insertAt = i;
                break;
            }
        }
        WAYPOINTS.add(insertAt, new RouteWaypointRegistry.Waypoint(afterIndex, platformIds[afterIndex], position));
        dirty = true;
        return null;
    }

    public static void remove(Route route, RouteWaypointRegistry.Waypoint waypoint) {
        begin(route);
        for (int i = 0; i < WAYPOINTS.size(); i++) {
            final RouteWaypointRegistry.Waypoint existing = WAYPOINTS.get(i);
            if (existing.position.equals(waypoint.position) && existing.afterIndex == waypoint.afterIndex) {
                WAYPOINTS.remove(i);
                dirty = true;
                return;
            }
        }
    }

    /**
     * Sends the route's changed waypoints to the server (and keeps them locally until its answer arrives).
     */
    public static void commit() {
        if (!dirty || routeId == 0) {
            dirty = false;
            return;
        }
        final List<RouteWaypointRegistry.Waypoint> waypoints = new ArrayList<>(WAYPOINTS);
        RouteWaypointRegistry.set(routeId, waypoints);
        final PacketByteBuf packet = PacketByteBufs.create();
        packet.writeLong(routeId);
        MagicRouteStateSync.writeWaypoints(packet, waypoints);
        MagicNetworkingCompat.sendToServer(MagicRailConstants.SET_ROUTE_WAYPOINTS_PACKET_ID, packet);
        dirty = false;
    }

    public static long[] getPlatformIds(Route route) {
        final List<RoutePlatformData> routePlatforms = route.getRoutePlatforms();
        final long[] platformIds = new long[routePlatforms.size()];
        for (int i = 0; i < platformIds.length; i++) {
            platformIds[i] = ((RoutePlatformDataAccessor) (Object) routePlatforms.get(i)).jme$getPlatformId();
        }
        return platformIds;
    }

    /**
     * Where a click on the map snaps to: the rail node ({@code null} if none is close enough) and the snap radius in
     * pixels around the cursor.
     */
    public static final class Snap {
        @Nullable
        public final Position node;
        public final double radius;

        public Snap(@Nullable Position node, double radius) {
            this.node = node;
            this.radius = radius;
        }
    }

    private static void begin(Route route) {
        if (route.getId() == routeId && dirty) {
            return;
        }
        if (route.getId() != routeId) {
            commit();
        }
        routeId = route.getId();
        WAYPOINTS.clear();
        WAYPOINTS.addAll(RouteWaypointRegistry.get(routeId));
    }
}
