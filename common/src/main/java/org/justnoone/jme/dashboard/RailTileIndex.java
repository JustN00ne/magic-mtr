package org.justnoone.jme.dashboard;

import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The rails of one MTR Core snapshot, cut into tiles for the web map, so a page loads only the rails it shows, in
 * the detail its zoom needs, instead of the whole network every 15 seconds.
 *
 * <h2>Tiles</h2>
 * Same square as the world map tiles ({@link #WORLD_SHIFT}): tile {@code (x, y)} at zoom {@code z} covers blocks
 * {@code [x * 2^(26-z) - 2^25, (x + 1) * 2^(26-z) - 2^25)} in X and the same with {@code y} in Z. The page asks for
 * tiles about 1024 screen pixels across, so a tile's rails need one point per {@code 2^(26-z) / 1024} blocks.
 *
 * <h2>Detail (LOD)</h2>
 * From tile zoom {@link #FULL_DETAIL_ZOOM} on, rails keep every curve point. Below it, points are snapped to a grid of
 * {@code cell = 2^(26-z) / 512} blocks (two screen pixels), runs of points in the same cell are merged and what is left
 * is simplified (Douglas-Peucker, tolerance one cell). The further out, the coarser and blockier the rails get;
 * rails smaller than a cell disappear. Rails that end up on the same cells (the two tracks of a double track) are all
 * sent, as their system data may differ. Connected rails share their snapped end points, so the
 * network stays connected at every zoom.
 *
 * <h2>Versions</h2>
 * {@link #version} is a hash of everything a tile contains. It only changes when rails change, so the page keeps its
 * tiles (and the browser its cache) until then.
 */
public final class RailTileIndex {

    public static final int WORLD_SHIFT = 26;
    private static final long WORLD_HALF = 1L << (WORLD_SHIFT - 1);
    /** Tiles from this zoom on have cells of one block or less: every curve point is kept. */
    public static final int FULL_DETAIL_ZOOM = 17;
    private static final int GRID_SHIFT = 10;
    /** Tiles covering more grid cells than this scan every rail instead of the grid. */
    private static final int MAX_GRID_CELLS_PER_QUERY = 4096;
    private static final int MAX_CACHED_TILES = 768;

    public final String version;
    public final JsonObject source;
    private final List<Rail> rails = new ArrayList<>();
    private final Map<String, Rail> railsById = new HashMap<>();
    private final Map<Long, List<Rail>> grid = new HashMap<>();
    private final double[] bounds = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
    private final LinkedHashMap<String, String> tileCache = new LinkedHashMap<>(256, 0.75F, true);
    private volatile String metaJson;

    private static final class Rail {
        final String id;
        final long speedLimit1;
        final long speedLimit2;
        final double length;
        /** Routes stopping at the rail's ends (platform rails), as MTR Core sends them. */
        final List<String> routes;
        /** x0, z0, x1, z1, ... */
        final double[] points;
        final double minX, minZ, maxX, maxZ;

        Rail(String id, long speedLimit1, long speedLimit2, double length, List<String> routes, double[] points) {
            this.id = id;
            this.speedLimit1 = speedLimit1;
            this.speedLimit2 = speedLimit2;
            this.length = length;
            this.routes = routes;
            this.points = points;
            double x0 = Double.POSITIVE_INFINITY, z0 = Double.POSITIVE_INFINITY, x1 = Double.NEGATIVE_INFINITY, z1 = Double.NEGATIVE_INFINITY;
            for (int i = 0; i + 1 < points.length; i += 2) {
                x0 = Math.min(x0, points[i]);
                x1 = Math.max(x1, points[i]);
                z0 = Math.min(z0, points[i + 1]);
                z1 = Math.max(z1, points[i + 1]);
            }
            minX = x0;
            minZ = z0;
            maxX = x1;
            maxZ = z1;
        }
    }

    // ── building ──

    /** Index of the rails in an MTR Core snapshot ({@code /api/rails?mode=core-rails}). */
    public static RailTileIndex build(JsonObject snapshot) {
        return new RailTileIndex(snapshot);
    }

    /**
     * Index of a new snapshot that keeps the tiles already built from {@code previous} when no rail changed (MTR
     * Core rebuilds its snapshot every 15 seconds whether or not anything changed).
     */
    public static RailTileIndex build(JsonObject snapshot, RailTileIndex previous) {
        final RailTileIndex index = new RailTileIndex(snapshot);
        if (previous != null && previous.version.equals(index.version)) {
            synchronized (previous.tileCache) {
                index.tileCache.putAll(previous.tileCache);
            }
        }
        return index;
    }

    private RailTileIndex(JsonObject snapshot) {
        source = snapshot;
        long hash = 1125899906842597L;
        final JsonArray railsJson = snapshot != null && snapshot.has("rails") && snapshot.get("rails").isJsonArray() ? snapshot.getAsJsonArray("rails") : new JsonArray();
        for (final JsonElement element : railsJson) {
            try {
                final Rail rail = parseRail(element.getAsJsonObject());
                if (rail == null || railsById.containsKey(rail.id)) {
                    continue;
                }
                rails.add(rail);
                railsById.put(rail.id, rail);
                hash = 31 * hash + rail.id.hashCode();
                hash = 31 * hash + rail.speedLimit1 * 7 + rail.speedLimit2;
                hash = 31 * hash + rail.routes.hashCode();
                for (final double v : rail.points) {
                    hash = 31 * hash + Math.round(v * 10);
                }
                bounds[0] = Math.min(bounds[0], rail.minX);
                bounds[1] = Math.min(bounds[1], rail.minZ);
                bounds[2] = Math.max(bounds[2], rail.maxX);
                bounds[3] = Math.max(bounds[3], rail.maxZ);
                for (long cx = (long) Math.floor(rail.minX) >> GRID_SHIFT; cx <= (long) Math.floor(rail.maxX) >> GRID_SHIFT; cx++) {
                    for (long cz = (long) Math.floor(rail.minZ) >> GRID_SHIFT; cz <= (long) Math.floor(rail.maxZ) >> GRID_SHIFT; cz++) {
                        grid.computeIfAbsent(gridKey(cx, cz), k -> new ArrayList<>()).add(rail);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        version = Long.toHexString(hash ^ rails.size());
    }

    private static Rail parseRail(JsonObject json) {
        if (!json.has("id") || !json.has("curvePoints") || !json.get("curvePoints").isJsonArray()) {
            return null;
        }
        final JsonArray curve = json.getAsJsonArray("curvePoints");
        final double[] points = new double[curve.size() * 2];
        int n = 0;
        for (final JsonElement p : curve) {
            final JsonObject point = p.getAsJsonObject();
            points[n++] = point.get("x").getAsDouble();
            points[n++] = point.get("z").getAsDouble();
        }
        if (n < 4) {
            return null;
        }
        final List<String> routes = new ArrayList<>();
        if (json.has("connectedNodes") && json.get("connectedNodes").isJsonArray()) {
            for (final JsonElement node : json.getAsJsonArray("connectedNodes")) {
                final JsonObject nodeJson = node.getAsJsonObject();
                if (nodeJson.has("routes") && nodeJson.get("routes").isJsonArray()) {
                    for (final JsonElement route : nodeJson.getAsJsonArray("routes")) {
                        final String routeId = route.getAsString();
                        if (!routes.contains(routeId)) {
                            routes.add(routeId);
                        }
                    }
                }
            }
        }
        return new Rail(json.get("id").getAsString(),
                json.has("speedLimit1") ? json.get("speedLimit1").getAsLong() : 0,
                json.has("speedLimit2") ? json.get("speedLimit2").getAsLong() : 0,
                json.has("length") ? json.get("length").getAsDouble() : 0,
                routes, points);
    }

    private static long gridKey(long cx, long cz) {
        return (cx << 32) | (cz & 0xFFFFFFFFL);
    }

    // ── tiles ──

    /** JSON of the rails crossing a tile, simplified for its zoom; null for a tile outside the world. */
    public String tileJson(int zoom, int tileX, int tileY) {
        if (zoom < 0 || zoom > 24) {
            return null;
        }
        final long tiles = 1L << zoom;
        if (tileX < 0 || tileY < 0 || tileX >= tiles || tileY >= tiles) {
            return null;
        }
        final String key = zoom + "/" + tileX + "/" + tileY;
        synchronized (tileCache) {
            final String cached = tileCache.get(key);
            if (cached != null) {
                return cached;
            }
        }
        final String json = buildTile(zoom, tileX, tileY);
        synchronized (tileCache) {
            tileCache.put(key, json);
            while (tileCache.size() > MAX_CACHED_TILES) {
                tileCache.remove(tileCache.keySet().iterator().next());
            }
        }
        return json;
    }

    /** Blocks per grid cell that rails are snapped to at a tile zoom; 0 for full detail. */
    public static double cellSize(int zoom) {
        return zoom >= FULL_DETAIL_ZOOM ? 0 : Math.pow(2, WORLD_SHIFT - zoom) / 512;
    }

    private String buildTile(int zoom, int tileX, int tileY) {
        final double span = Math.pow(2, WORLD_SHIFT - zoom);
        final double x0 = tileX * span - WORLD_HALF;
        final double z0 = tileY * span - WORLD_HALF;
        final double x1 = x0 + span;
        final double z1 = z0 + span;
        final double cell = cellSize(zoom);

        final StringBuilder out = new StringBuilder(4096);
        out.append("{\"v\":\"").append(version).append("\",\"z\":").append(zoom).append(",\"c\":").append(num(cell)).append(",\"rails\":[");
        boolean first = true;
        for (final Rail rail : candidates(x0, z0, x1, z1)) {
            if (rail.maxX < x0 || rail.minX >= x1 || rail.maxZ < z0 || rail.minZ >= z1) {
                continue;
            }
            final double[] points = cell > 0 ? simplify(rail.points, cell) : rail.points;
            if (points == null) {
                continue;
            }
            final String coords = coords(points, cell);
            // Both tracks of a double track are sent even where they fall on the same cells: electrification, gauge
            // and the other system data can be set on one track only (by track ID), and sending only one of the two
            // made a coloured line turn grey in places when zooming out (GeoRailways, 1.5.2). The map draws rails
            // with system data on top.
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append("{\"id\":\"").append(escape(rail.id)).append("\",\"s1\":").append(rail.speedLimit1).append(",\"s2\":").append(rail.speedLimit2)
                    .append(",\"l\":").append(Math.round(rail.length));
            if (!rail.routes.isEmpty()) {
                out.append(",\"rt\":[");
                for (int i = 0; i < rail.routes.size(); i++) {
                    out.append(i == 0 ? "" : ",").append('"').append(escape(rail.routes.get(i))).append('"');
                }
                out.append(']');
            }
            out.append(",\"p\":[").append(coords).append("]}");
        }
        return out.append("]}").toString();
    }

    private Collection<Rail> candidates(double x0, double z0, double x1, double z1) {
        final long cx0 = (long) Math.floor(x0) >> GRID_SHIFT, cx1 = (long) Math.floor(x1) >> GRID_SHIFT;
        final long cz0 = (long) Math.floor(z0) >> GRID_SHIFT, cz1 = (long) Math.floor(z1) >> GRID_SHIFT;
        if ((cx1 - cx0 + 1) * (cz1 - cz0 + 1) > Math.min(MAX_GRID_CELLS_PER_QUERY, grid.size())) {
            return rails;
        }
        final LinkedHashMap<String, Rail> found = new LinkedHashMap<>();
        for (long cx = cx0; cx <= cx1; cx++) {
            for (long cz = cz0; cz <= cz1; cz++) {
                final List<Rail> list = grid.get(gridKey(cx, cz));
                if (list != null) {
                    for (final Rail rail : list) {
                        found.put(rail.id, rail);
                    }
                }
            }
        }
        return found.values();
    }

    /** Points snapped to the cell grid and simplified, or null when the rail fits in one cell. */
    static double[] simplify(double[] points, double cell) {
        final double[] snapped = new double[points.length];
        int n = 0;
        for (int i = 0; i + 1 < points.length; i += 2) {
            final double x = Math.round(points[i] / cell) * cell;
            final double z = Math.round(points[i + 1] / cell) * cell;
            if (n >= 2 && snapped[n - 2] == x && snapped[n - 1] == z) {
                continue;
            }
            snapped[n++] = x;
            snapped[n++] = z;
        }
        if (n < 4) {
            return null;
        }
        final int count = n / 2;
        final boolean[] keep = new boolean[count];
        keep[0] = true;
        keep[count - 1] = true;
        douglasPeucker(snapped, 0, count - 1, cell * cell, keep);
        int kept = 0;
        for (final boolean k : keep) {
            if (k) {
                kept++;
            }
        }
        final double[] result = new double[kept * 2];
        int r = 0;
        for (int i = 0; i < count; i++) {
            if (keep[i]) {
                result[r++] = snapped[i * 2];
                result[r++] = snapped[i * 2 + 1];
            }
        }
        return result;
    }

    private static void douglasPeucker(double[] p, int from, int to, double tolerance2, boolean[] keep) {
        if (to - from < 2) {
            return;
        }
        final double ax = p[from * 2], az = p[from * 2 + 1], bx = p[to * 2], bz = p[to * 2 + 1];
        final double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        double worst = -1;
        int index = -1;
        for (int i = from + 1; i < to; i++) {
            final double px = p[i * 2] - ax, pz = p[i * 2 + 1] - az;
            final double d2;
            if (len2 == 0) {
                d2 = px * px + pz * pz;
            } else {
                final double t = Math.max(0, Math.min(1, (px * dx + pz * dz) / len2));
                final double ex = px - t * dx, ez = pz - t * dz;
                d2 = ex * ex + ez * ez;
            }
            if (d2 > worst) {
                worst = d2;
                index = i;
            }
        }
        if (worst > tolerance2) {
            keep[index] = true;
            douglasPeucker(p, from, index, tolerance2, keep);
            douglasPeucker(p, index, to, tolerance2, keep);
        }
    }


    private static String coords(double[] points, double cell) {
        final StringBuilder b = new StringBuilder(points.length * 6);
        for (int i = 0; i < points.length; i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(cell >= 1 ? Long.toString(Math.round(points[i])) : num(Math.round(points[i] * 10) / 10.0));
        }
        return b.toString();
    }

    private static String num(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "");
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // ── everything but the rails ──

    /**
     * Version, extent of the network, and the stations and routes (trimmed to what the map draws), for a page to
     * poll instead of the whole snapshot.
     */
    public String metaJson() {
        String json = metaJson;
        if (json != null) {
            return json;
        }
        final JsonObject meta = new JsonObject();
        meta.addProperty("version", version);
        meta.addProperty("cachedResponseTime", source != null && source.has("cachedResponseTime") ? source.get("cachedResponseTime").getAsLong() : System.currentTimeMillis());
        meta.addProperty("railCount", rails.size());
        meta.addProperty("fullDetailZoom", FULL_DETAIL_ZOOM);
        if (!rails.isEmpty()) {
            final JsonArray b = new JsonArray();
            for (final double v : bounds) {
                b.add(Math.round(v));
            }
            meta.add("bounds", b);
        }
        meta.add("stations", trimmed("stations", "id", "name", "color", "position1", "position2"));
        meta.add("routes", trimmed("routes", "id", "name", "color", "type", "jmeType", "number", "routeNumber"));
        json = meta.toString();
        metaJson = json;
        return json;
    }

    private JsonArray trimmed(String key, String... fields) {
        final JsonArray out = new JsonArray();
        if (source == null || !source.has(key) || !source.get(key).isJsonArray()) {
            return out;
        }
        for (final JsonElement element : source.getAsJsonArray(key)) {
            if (!element.isJsonObject()) {
                continue;
            }
            final JsonObject from = element.getAsJsonObject();
            final JsonObject to = new JsonObject();
            for (final String field : fields) {
                if (from.has(field)) {
                    to.add(field, from.get(field));
                }
            }
            // MTR writes 64-bit ids as JSON numbers, which lose precision in the browser; trains and lines use hex.
            if (from.has("id") && from.get("id").isJsonPrimitive() && from.get("id").getAsJsonPrimitive().isNumber()) {
                to.addProperty("hex", Long.toHexString(from.get("id").getAsLong()));
            }
            out.add(to);
        }
        return out;
    }

    /**
     * IDs of every rail that runs through a rectangle (a point inside it or a segment crossing it), at most {@code max},
     * for the map editor's area selection. Uses the full rails, not the simplified tiles, so double tracks and small
     * rails a far-out view leaves out are included.
     */
    public List<String> idsInArea(double ax, double az, double bx, double bz, int max) {
        final double x0 = Math.min(ax, bx), x1 = Math.max(ax, bx), z0 = Math.min(az, bz), z1 = Math.max(az, bz);
        final List<String> ids = new ArrayList<>();
        for (final Rail rail : candidates(x0, z0, x1, z1)) {
            if (ids.size() >= max) {
                break;
            }
            if (rail.maxX < x0 || rail.minX > x1 || rail.maxZ < z0 || rail.minZ > z1) {
                continue;
            }
            final double[] p = rail.points;
            for (int i = 0; i + 3 < p.length; i += 2) {
                if (segmentHitsBox(p[i], p[i + 1], p[i + 2], p[i + 3], x0, z0, x1, z1)) {
                    ids.add(rail.id);
                    break;
                }
            }
        }
        return ids;
    }

    /** Liang-Barsky clipping: does the segment touch the box? */
    private static boolean segmentHitsBox(double ax, double az, double bx, double bz, double x0, double z0, double x1, double z1) {
        double t0 = 0, t1 = 1;
        final double dx = bx - ax, dz = bz - az;
        final double[] p = {-dx, dx, -dz, dz};
        final double[] q = {ax - x0, x1 - ax, az - z0, z1 - az};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) {
                    return false;
                }
            } else {
                final double t = q[i] / p[i];
                if (p[i] < 0) {
                    t0 = Math.max(t0, t);
                } else {
                    t1 = Math.min(t1, t);
                }
                if (t0 > t1) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Extent of the given rails ({x0, z0, x1, z1}), or null if none of them exists. */
    public double[] boundsOf(Collection<String> ids) {
        double x0 = Double.POSITIVE_INFINITY, z0 = Double.POSITIVE_INFINITY, x1 = Double.NEGATIVE_INFINITY, z1 = Double.NEGATIVE_INFINITY;
        for (final String id : ids) {
            final Rail rail = railsById.get(id);
            if (rail != null) {
                x0 = Math.min(x0, rail.minX);
                z0 = Math.min(z0, rail.minZ);
                x1 = Math.max(x1, rail.maxX);
                z1 = Math.max(z1, rail.maxZ);
            }
        }
        return Double.isInfinite(x0) ? null : new double[]{x0, z0, x1, z1};
    }
}
