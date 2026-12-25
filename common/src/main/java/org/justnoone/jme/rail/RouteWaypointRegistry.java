package org.justnoone.jme.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.config.MagicConfigPaths;
import org.mtr.core.data.Position;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Waypoints of routes: rail nodes a route's trains must pass between two of its stops. Set on the MTR dashboard while
 * editing a route (click a rail node next to the route). When a depot builds the path of its trains, the way from a stop
 * to the next one is found through that stop's waypoints, in order (see {@code DepotRouteWaypointMixin}).
 * <p>
 * A waypoint belongs to the way after the route's stop at {@link Waypoint#afterIndex}. The stop's platform is kept as
 * well, so the waypoint follows its stop when stops are added or removed in front of it, and is dropped when its stop
 * is gone.
 * <p>
 * Stored in {@code config/MAGIC/configs/route_waypoints.json} on the server and pushed to clients with the route state
 * snapshot.
 */
public final class RouteWaypointRegistry {

    public static final int MAX_WAYPOINTS_PER_ROUTE = 64;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = MagicConfigPaths.resolveConfigFile("route_waypoints.json");

    private static final Map<Long, List<Waypoint>> WAYPOINTS = new ConcurrentHashMap<>();
    private static volatile boolean loaded;
    private static volatile boolean persistenceEnabled = true;
    private static volatile int revision;

    private RouteWaypointRegistry() {
    }

    /**
     * @return the route's waypoints in order (stop by stop, then in the order they are passed), never {@code null}
     */
    public static List<Waypoint> get(long routeId) {
        ensureLoaded();
        final List<Waypoint> waypoints = WAYPOINTS.get(routeId);
        return waypoints == null ? Collections.emptyList() : waypoints;
    }

    public static boolean isEmpty() {
        ensureLoaded();
        return WAYPOINTS.isEmpty();
    }

    /**
     * Changes whenever any route's waypoints change (for caches).
     */
    public static int getRevision() {
        return revision;
    }

    /**
     * The waypoints of the way from the route's stop {@code stopIndex} to the next stop.
     *
     * @param platformIds the platform of each stop of the route, in order
     */
    public static List<Position> getBetween(long routeId, long[] platformIds, int stopIndex) {
        final List<Waypoint> waypoints = get(routeId);
        if (waypoints.isEmpty() || stopIndex < 0 || stopIndex >= platformIds.length) {
            return Collections.emptyList();
        }
        final List<Position> result = new ArrayList<>();
        for (final Waypoint waypoint : waypoints) {
            if (resolveStopIndex(waypoint, platformIds) == stopIndex) {
                result.add(waypoint.position);
            }
        }
        return result;
    }

    /**
     * @return the stop the waypoint follows: {@link Waypoint#afterIndex} if that stop still has the waypoint's platform,
     * else the stop with that platform closest to it, else -1 (the stop is gone)
     */
    public static int resolveStopIndex(Waypoint waypoint, long[] platformIds) {
        final int index = waypoint.afterIndex;
        if (index >= 0 && index < platformIds.length && (waypoint.fromPlatformId == 0 || platformIds[index] == waypoint.fromPlatformId)) {
            return index;
        }
        int best = -1;
        for (int i = 0; i < platformIds.length; i++) {
            if (platformIds[i] == waypoint.fromPlatformId && (best < 0 || Math.abs(i - index) < Math.abs(best - index))) {
                best = i;
            }
        }
        return best;
    }

    /**
     * Sets or (with an empty list) removes a route's waypoints.
     *
     * @return {@code null} on success, otherwise why the waypoints were rejected (nothing is changed then)
     */
    @Nullable
    public static synchronized String set(long routeId, List<Waypoint> waypoints) {
        ensureLoaded();
        if (routeId == 0) {
            return "Unknown route";
        }
        if (waypoints == null || waypoints.isEmpty()) {
            if (WAYPOINTS.remove(routeId) != null) {
                revision++;
                save();
            }
            return null;
        }
        if (waypoints.size() > MAX_WAYPOINTS_PER_ROUTE) {
            return "A route has at most " + MAX_WAYPOINTS_PER_ROUTE + " waypoints";
        }
        for (final Waypoint waypoint : waypoints) {
            if (waypoint == null || waypoint.position == null || waypoint.afterIndex < 0) {
                return "Invalid waypoint";
            }
        }
        WAYPOINTS.put(routeId, Collections.unmodifiableList(new ArrayList<>(waypoints)));
        revision++;
        save();
        return null;
    }

    public static synchronized Map<Long, List<Waypoint>> getSnapshot() {
        ensureLoaded();
        return new HashMap<>(WAYPOINTS);
    }

    /**
     * Replaces the waypoints with the server's (client side, multiplayer).
     */
    public static synchronized void applySyncedSnapshot(Map<Long, List<Waypoint>> snapshot) {
        loaded = true;
        WAYPOINTS.clear();
        if (snapshot != null) {
            snapshot.forEach((routeId, waypoints) -> {
                if (routeId != 0 && waypoints != null && !waypoints.isEmpty()) {
                    WAYPOINTS.put(routeId, Collections.unmodifiableList(new ArrayList<>(waypoints)));
                }
            });
        }
        revision++;
        save();
    }

    public static void setPersistenceEnabled(boolean enabled) {
        persistenceEnabled = enabled;
    }

    public static synchronized void reloadFromDisk() {
        loaded = true;
        load();
        revision++;
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (RouteWaypointRegistry.class) {
            if (!loaded) {
                load();
                loaded = true;
            }
        }
    }

    private static void load() {
        WAYPOINTS.clear();
        if (!Files.exists(CONFIG_PATH)) {
            return;
        }
        try {
            final JsonElement element = new JsonParser().parse(new String(Files.readAllBytes(CONFIG_PATH), StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                return;
            }
            for (final Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                try {
                    final long routeId = Long.parseUnsignedLong(entry.getKey(), 16);
                    final List<Waypoint> waypoints = new ArrayList<>();
                    for (final JsonElement waypointElement : entry.getValue().getAsJsonArray()) {
                        final JsonObject object = waypointElement.getAsJsonObject();
                        waypoints.add(new Waypoint(
                                object.get("after").getAsInt(),
                                object.has("from") ? Long.parseUnsignedLong(object.get("from").getAsString(), 16) : 0,
                                new Position(object.get("x").getAsLong(), object.get("y").getAsLong(), object.get("z").getAsLong())
                        ));
                        if (waypoints.size() >= MAX_WAYPOINTS_PER_ROUTE) {
                            break;
                        }
                    }
                    if (routeId != 0 && !waypoints.isEmpty()) {
                        WAYPOINTS.put(routeId, Collections.unmodifiableList(waypoints));
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void save() {
        if (!persistenceEnabled) {
            return;
        }
        final Map<String, JsonArray> sorted = new TreeMap<>();
        WAYPOINTS.forEach((routeId, waypoints) -> {
            final JsonArray array = new JsonArray();
            for (final Waypoint waypoint : waypoints) {
                final JsonObject object = new JsonObject();
                object.addProperty("after", waypoint.afterIndex);
                object.addProperty("from", String.format("%016X", waypoint.fromPlatformId));
                object.addProperty("x", waypoint.position.getX());
                object.addProperty("y", waypoint.position.getY());
                object.addProperty("z", waypoint.position.getZ());
                array.add(object);
            }
            sorted.put(String.format("%016X", routeId), array);
        });
        final JsonObject root = new JsonObject();
        sorted.forEach(root::add);
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.write(CONFIG_PATH, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    public static final class Waypoint {

        /**
         * Index of the route's stop this waypoint follows.
         */
        public final int afterIndex;
        /**
         * Platform of that stop when the waypoint was set (0 if unknown).
         */
        public final long fromPlatformId;
        /**
         * The rail node.
         */
        public final Position position;

        public Waypoint(int afterIndex, long fromPlatformId, Position position) {
            this.afterIndex = afterIndex;
            this.fromPlatformId = fromPlatformId;
            this.position = position;
        }
    }
}
