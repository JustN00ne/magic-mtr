package org.justnoone.jme.mixin;

import org.justnoone.jme.client.DashboardRemoteMap;
import org.justnoone.jme.client.DashboardRouteRenderState;
import org.justnoone.jme.client.RouteWaypointEditor;
import org.justnoone.jme.client.screen.MagicUiStyle;
import org.justnoone.jme.rail.RouteWaypointRegistry;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.screen.WidgetMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Route waypoints on the MTR dashboard map, while a route is being edited: a click (not a drag) near a rail node adds a
 * waypoint there, a right click on a waypoint removes it.
 * <p>
 * The click snaps to the closest rail node within {@link #JME_SNAP_RADIUS} pixels of the cursor. Where rails run close
 * together the radius shrinks to half the distance between the closest node and the closest node of another rail, so a
 * click between two rails does not pick one of them by chance. The node under the cursor and the radius are shown while
 * moving the mouse.
 * <p>
 * A new waypoint goes to the part of the route it is closest to (or after the last stop), where it makes the shortest
 * detour; its trains then run through it from that stop to the next.
 */
@Mixin(value = WidgetMap.class, remap = false)
public abstract class WidgetMapRouteWaypointMixin {

    @Unique
    private static final double JME_SNAP_RADIUS = 100;
    @Unique
    private static final double JME_MIN_SNAP_RADIUS = 6;
    @Unique
    private static final double JME_REMOVE_RADIUS = 8;
    @Unique
    private static final double JME_CLICK_TOLERANCE = 3;

    @Shadow
    private double scale;
    @Shadow
    private double centerX;
    @Shadow
    private double centerY;
    @Shadow
    private boolean showStations;

    @Unique
    private double jme$pressX = Double.NaN;
    @Unique
    private double jme$pressY = Double.NaN;
    @Unique
    private String jme$message = "";
    @Unique
    private long jme$messageMillis;

    @Inject(method = "render", at = @At("TAIL"), remap = false)
    private void jme$renderWaypoints(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        final Route route = jme$getEditingRoute();
        if (route == null) {
            return;
        }
        final WidgetMap self = (WidgetMap) (Object) this;
        final int left = self.getX2();
        final int top = self.getY2();
        final int right = left + self.getWidth2();
        final int bottom = top + self.getHeight2();
        final List<RouteWaypointRegistry.Waypoint> waypoints = RouteWaypointEditor.get(route);
        final long[] platformIds = RouteWaypointEditor.getPlatformIds(route);
        final int color = 0xFF000000 | (route.getColor() & 0xFFFFFF);

        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        for (final RouteWaypointRegistry.Waypoint waypoint : waypoints) {
            final double x = jme$toScreenX(waypoint.position);
            final double y = jme$toScreenY(waypoint.position);
            if (x < left - 6 || y < top - 6 || x > right + 6 || y > bottom + 6) {
                continue;
            }
            final boolean orphan = RouteWaypointRegistry.resolveStopIndex(waypoint, platformIds) < 0;
            jme$drawDiamond(guiDrawing, x, y, 5, 0xFF000000);
            jme$drawDiamond(guiDrawing, x, y, 4, orphan ? 0xFF808080 : 0xFFFFFFFF);
            jme$drawDiamond(guiDrawing, x, y, 2.5, orphan ? 0xFF505050 : color);
        }

        final boolean inMap = mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
        RouteWaypointEditor.Snap snap = null;
        if (inMap && jme$waypointUnderCursor(route, mouseX, mouseY) == null && !jme$isOnPlatform(mouseX, mouseY)) {
            snap = jme$findSnap(mouseX, mouseY);
            if (snap != null) {
                jme$drawRing(guiDrawing, mouseX, mouseY, snap.radius, 0x40FFFFFF, left, top, right, bottom);
                if (snap.node != null) {
                    final double x = jme$toScreenX(snap.node);
                    final double y = jme$toScreenY(snap.node);
                    jme$drawRing(guiDrawing, x, y, 5, 0xFFFFD25A, left, top, right, bottom);
                    jme$drawLine(guiDrawing, mouseX, mouseY, x, y, 0x80FFD25A);
                }
            }
        }
        guiDrawing.finishDrawingRectangle();

        final String hint = "Click a rail node: waypoint. Right click a waypoint: remove. (" + waypoints.size() + ")";
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(hint, right - left - 8), left + 4, bottom - 12, MagicUiStyle.TEXT_SECONDARY);
        if (!jme$message.isEmpty() && System.currentTimeMillis() - jme$messageMillis < 3500) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(jme$message, right - left - 8), left + 4, bottom - 24, MagicUiStyle.TEXT_WARNING);
        }
    }

    @Inject(method = "mouseClicked2", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$onMouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        jme$pressX = Double.NaN;
        final Route route = jme$getEditingRoute();
        if (route == null || !jme$isInMap(mouseX, mouseY)) {
            return;
        }
        if (button == 1) {
            final RouteWaypointRegistry.Waypoint waypoint = jme$waypointUnderCursor(route, mouseX, mouseY);
            if (waypoint != null) {
                RouteWaypointEditor.remove(route, waypoint);
                jme$setMessage("Waypoint removed");
                cir.setReturnValue(true);
            }
        } else if (button == 0 && !jme$isOnPlatform(mouseX, mouseY)) {
            jme$pressX = mouseX;
            jme$pressY = mouseY;
        }
    }

    @Inject(method = "mouseReleased2", at = @At("HEAD"), remap = false)
    private void jme$onMouseReleased(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        final double pressX = jme$pressX;
        final double pressY = jme$pressY;
        jme$pressX = Double.NaN;
        final Route route = jme$getEditingRoute();
        if (route == null || button != 0 || Double.isNaN(pressX) || Math.hypot(mouseX - pressX, mouseY - pressY) > JME_CLICK_TOLERANCE) {
            return;
        }
        final RouteWaypointEditor.Snap snap = jme$findSnap(mouseX, mouseY);
        if (snap == null || snap.node == null) {
            return;
        }
        final int[] placement = jme$findPlacement(route, snap.node);
        if (placement == null) {
            jme$setMessage("Add a first stop to the route before its waypoints");
            return;
        }
        final String error = RouteWaypointEditor.add(route, placement[0], placement[1], snap.node);
        jme$setMessage(error == null ? "Waypoint added after stop " + (placement[0] + 1) : error);
    }

    @Unique
    @Nullable
    private Route jme$getEditingRoute() {
        return showStations ? DashboardRouteRenderState.getEditingRoute() : null;
    }

    @Unique
    private void jme$setMessage(String message) {
        jme$message = message;
        jme$messageMillis = System.currentTimeMillis();
    }

    /**
     * The closest rail node and the snap radius around the cursor; the node is {@code null} when none is within it.
     */
    @Unique
    @Nullable
    private RouteWaypointEditor.Snap jme$findSnap(double mouseX, double mouseY) {
        final List<Position> near = new ArrayList<>();
        final List<Double> distances = new ArrayList<>();
        final double searchRadius = JME_SNAP_RADIUS * 2;
        final Set<Position> seen = new HashSet<>();
        for (final Position position : jme$getNodes()) {
            if (!seen.add(position)) {
                continue;
            }
            final double distance = Math.hypot(jme$toScreenX(position) - mouseX, jme$toScreenY(position) - mouseY);
            if (distance <= searchRadius) {
                near.add(position);
                distances.add(distance);
            }
        }
        if (near.isEmpty()) {
            return new RouteWaypointEditor.Snap(null, JME_SNAP_RADIUS);
        }
        int best = 0;
        for (int i = 1; i < near.size(); i++) {
            if (distances.get(i) < distances.get(best)) {
                best = i;
            }
        }
        final Position node = near.get(best);
        // The closest node of another rail: not the node itself and not one joined to it by a rail.
        final Set<Position> neighbours = jme$getNeighbours(node);
        double otherGap = Double.MAX_VALUE;
        final double nodeX = jme$toScreenX(node);
        final double nodeY = jme$toScreenY(node);
        for (int i = 0; i < near.size(); i++) {
            final Position other = near.get(i);
            if (i == best || neighbours.contains(other)) {
                continue;
            }
            final double gap = Math.hypot(jme$toScreenX(other) - nodeX, jme$toScreenY(other) - nodeY);
            if (gap > 0.5) {
                otherGap = Math.min(otherGap, gap);
            }
        }
        final double radius = otherGap == Double.MAX_VALUE ? JME_SNAP_RADIUS : Math.max(JME_MIN_SNAP_RADIUS, Math.min(JME_SNAP_RADIUS, otherGap / 2));
        return new RouteWaypointEditor.Snap(distances.get(best) <= radius ? node : null, radius);
    }

    /**
     * {@code {stop index, slot}}: after which stop of the route the waypoint goes, and before which of that stop's
     * waypoints, where the way gets the shortest detour; {@code null} if the route has no stops.
     */
    @Unique
    @Nullable
    private int[] jme$findPlacement(Route route, Position node) {
        final List<RoutePlatformData> routePlatforms = route.getRoutePlatforms();
        if (routePlatforms.isEmpty()) {
            return null;
        }
        final List<RouteWaypointRegistry.Waypoint> waypoints = RouteWaypointEditor.get(route);
        final long[] platformIds = RouteWaypointEditor.getPlatformIds(route);
        double bestCost = Double.MAX_VALUE;
        int[] best = null;
        for (int stop = 0; stop < routePlatforms.size(); stop++) {
            final Platform from = routePlatforms.get(stop).platform;
            if (from == null) {
                continue;
            }
            final Platform to = stop + 1 < routePlatforms.size() ? routePlatforms.get(stop + 1).platform : null;
            final List<Position> points = new ArrayList<>();
            points.add(from.getMidPosition());
            for (final RouteWaypointRegistry.Waypoint waypoint : waypoints) {
                if (RouteWaypointRegistry.resolveStopIndex(waypoint, platformIds) == stop) {
                    points.add(waypoint.position);
                }
            }
            if (to != null) {
                points.add(to.getMidPosition());
            }
            // Insert between points j and j + 1; after the last stop, appending at the end is a choice as well.
            for (int j = 0; j < points.size(); j++) {
                final double cost;
                if (j + 1 < points.size()) {
                    cost = jme$distance(points.get(j), node) + jme$distance(node, points.get(j + 1)) - jme$distance(points.get(j), points.get(j + 1));
                } else if (to == null) {
                    cost = jme$distance(points.get(j), node);
                } else {
                    continue;
                }
                if (cost < bestCost) {
                    bestCost = cost;
                    best = new int[]{stop, j};
                }
            }
        }
        return best;
    }

    @Unique
    @Nullable
    private RouteWaypointRegistry.Waypoint jme$waypointUnderCursor(Route route, double mouseX, double mouseY) {
        RouteWaypointRegistry.Waypoint best = null;
        double bestDistance = JME_REMOVE_RADIUS;
        for (final RouteWaypointRegistry.Waypoint waypoint : RouteWaypointEditor.get(route)) {
            final double distance = Math.hypot(jme$toScreenX(waypoint.position) - mouseX, jme$toScreenY(waypoint.position) - mouseY);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = waypoint;
            }
        }
        return best;
    }

    /**
     * Whether the cursor is on a platform drawn on the map (MTR adds it to the route on a click then).
     */
    @Unique
    private boolean jme$isOnPlatform(double mouseX, double mouseY) {
        final MinecraftClientData data = MinecraftClientData.getDashboardInstance();
        if (data == null) {
            return false;
        }
        final double tolerance = Math.max(4, scale * 1.5);
        for (final Platform platform : data.platforms) {
            final SavedRailBasePositionAccessor accessor = (SavedRailBasePositionAccessor) (Object) platform;
            final Position position1 = accessor.jme$getPosition1();
            final Position position2 = accessor.jme$getPosition2();
            if (position1 == null || position2 == null) {
                continue;
            }
            if (jme$segmentDistance(mouseX, mouseY, jme$toScreenX(position1), jme$toScreenY(position1), jme$toScreenX(position2), jme$toScreenY(position2)) <= tolerance) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private List<Position> jme$getNodes() {
        final List<Position> nodes = new ArrayList<>();
        for (final MinecraftClientData data : new MinecraftClientData[]{MinecraftClientData.getDashboardInstance(), MinecraftClientData.getInstance()}) {
            if (data != null) {
                nodes.addAll(data.positionsToRail.keySet());
            }
        }
        nodes.addAll(DashboardRemoteMap.getRemoteNodes());
        return nodes;
    }

    @Unique
    private static Set<Position> jme$getNeighbours(Position node) {
        final Set<Position> neighbours = new HashSet<>();
        for (final MinecraftClientData data : new MinecraftClientData[]{MinecraftClientData.getDashboardInstance(), MinecraftClientData.getInstance()}) {
            if (data != null) {
                final Object2ObjectOpenHashMap<Position, Rail> connections = data.positionsToRail.get(node);
                if (connections != null) {
                    neighbours.addAll(connections.keySet());
                }
            }
        }
        neighbours.addAll(DashboardRemoteMap.getRemoteNeighbours(node));
        return neighbours;
    }

    @Unique
    private boolean jme$isInMap(double mouseX, double mouseY) {
        final WidgetMap self = (WidgetMap) (Object) this;
        return mouseX >= self.getX2() && mouseX < self.getX2() + self.getWidth2() && mouseY >= self.getY2() && mouseY < self.getY2() + self.getHeight2();
    }

    @Unique
    private double jme$toScreenX(Position position) {
        final WidgetMap self = (WidgetMap) (Object) this;
        return self.getX2() + (position.getX() + 0.5 - centerX) * scale + self.getWidth2() / 2D;
    }

    @Unique
    private double jme$toScreenY(Position position) {
        final WidgetMap self = (WidgetMap) (Object) this;
        return self.getY2() + (position.getZ() + 0.5 - centerY) * scale + self.getHeight2() / 2D;
    }

    @Unique
    private static double jme$distance(Position a, Position b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    @Unique
    private static double jme$segmentDistance(double px, double py, double ax, double ay, double bx, double by) {
        final double dx = bx - ax;
        final double dy = by - ay;
        final double lengthSquared = dx * dx + dy * dy;
        final double t = lengthSquared <= 1e-9 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / lengthSquared));
        return Math.hypot(px - (ax + dx * t), py - (ay + dy * t));
    }

    @Unique
    private static void jme$drawDiamond(GuiDrawing guiDrawing, double x, double y, double size, int color) {
        for (int i = 0; i <= (int) Math.ceil(size); i++) {
            final double half = size - i;
            guiDrawing.drawRectangle(x - half, y - i - 0.5, x + half, y - i + 0.5, color);
            if (i > 0) {
                guiDrawing.drawRectangle(x - half, y + i - 0.5, x + half, y + i + 0.5, color);
            }
        }
    }

    @Unique
    private static void jme$drawRing(GuiDrawing guiDrawing, double x, double y, double radius, int color, int left, int top, int right, int bottom) {
        final int steps = Math.max(16, (int) Math.ceil(radius * 1.2));
        for (int i = 0; i < steps; i++) {
            final double angle = Math.PI * 2 * i / steps;
            final double px = x + Math.cos(angle) * radius;
            final double py = y + Math.sin(angle) * radius;
            if (px >= left && px < right && py >= top && py < bottom) {
                guiDrawing.drawRectangle(px - 0.6, py - 0.6, px + 0.6, py + 0.6, color);
            }
        }
    }

    @Unique
    private static void jme$drawLine(GuiDrawing guiDrawing, double x1, double y1, double x2, double y2, int color) {
        final double length = Math.hypot(x2 - x1, y2 - y1);
        final int steps = Math.max(1, (int) Math.ceil(length));
        for (int i = 0; i <= steps; i++) {
            final double t = i / (double) steps;
            final double x = x1 + (x2 - x1) * t;
            final double y = y1 + (y2 - y1) * t;
            guiDrawing.drawRectangle(x - 0.4, y - 0.4, x + 0.4, y + 0.4, color);
        }
    }

}
