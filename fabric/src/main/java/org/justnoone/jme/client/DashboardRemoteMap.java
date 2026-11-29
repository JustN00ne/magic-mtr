package org.justnoone.jme.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.dashboard.DashboardClientInfo;
import org.justnoone.jme.dashboard.MagicDashboardServer;
import org.mtr.core.data.Position;
import org.mtr.mapping.holder.ClientWorld;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.NativeImage;
import org.mtr.mapping.holder.NativeImageBackedTexture;
import org.mtr.mapping.holder.World;
import org.mtr.mod.Init;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

/**
 * The MTR dashboard's map with the whole network, like the web map: the rails and the world map come from the web map
 * of the server ({@code /api/rail-tiles} and {@code /api/tiles}) instead of only from the chunks this client has loaded.
 * Only the tiles on screen are loaded, in the detail of the dashboard's zoom, on background threads; the rails again
 * when the server's rail version changes, the world map every two minutes.
 * <p>
 * The address is the one the server sends (its web map's port and {@code publicUrl}), on the host the player joined;
 * in singleplayer the map of this game. Nothing is loaded while the server runs no web map, and after a failed request
 * nothing is asked for a minute.
 */
public final class DashboardRemoteMap {

    private static final long WORLD = 1L << 26;
    private static final long HALF = WORLD / 2;
    private static final int MAX_RAIL_TILES_PER_VIEW = 48;
    private static final int MAX_WORLD_TILES_PER_VIEW = 96;
    private static final int MAX_WORLD_TEXTURES = 320;
    private static final int UPLOADS_PER_FRAME = 6;
    private static final long META_INTERVAL_MILLIS = 15000;
    private static final long WORLD_REFRESH_MILLIS = 120000;
    private static final long FAILURE_BACKOFF_MILLIS = 60000;
    private static final int TIMEOUT_MILLIS = 8000;

    private static final ExecutorService EXECUTOR = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), runnable -> {
        final Thread thread = new Thread(runnable, "MAGIC-Dashboard-Remote");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static final Map<String, RailTile> RAIL_TILES = new ConcurrentHashMap<>();
    private static final Map<String, WorldTile> WORLD_TILES = new ConcurrentHashMap<>();
    private static final Map<Position, Set<Position>> NODES = new ConcurrentHashMap<>();

    private static volatile String version = "";
    private static volatile String versionDimension = "";
    private static volatile long lastMetaMillis;
    private static volatile boolean metaLoading;
    private static volatile long failedUntilMillis;
    private static volatile String lastBaseUrl = "";

    private DashboardRemoteMap() {
    }

    /**
     * The web map's address for this client, or {@code null} if there is none.
     */
    @Nullable
    public static String getBaseUrl() {
        try {
            if (MagicDashboardServer.isRunning() && net.minecraft.client.MinecraftClient.getInstance().isIntegratedServerRunning()) {
                return "http://127.0.0.1:" + MagicDashboardServer.PORT;
            }
        } catch (Throwable ignored) {
        }
        if (!DashboardClientInfo.isRunning()) {
            return null;
        }
        final String publicUrl = DashboardClientInfo.getPublicUrl();
        if (publicUrl.startsWith("http://") || publicUrl.startsWith("https://")) {
            return publicUrl.replaceAll("/+$", "");
        }
        final String host = getServerHost();
        return host == null ? null : "http://" + host + ":" + DashboardClientInfo.getPort();
    }

    /**
     * The host of the server this client joined (without its port), or {@code null}.
     */
    @Nullable
    private static String getServerHost() {
        try {
            final net.minecraft.client.network.ServerInfo serverInfo = net.minecraft.client.MinecraftClient.getInstance().getCurrentServerEntry();
            if (serverInfo == null || serverInfo.address == null || serverInfo.address.trim().isEmpty()) {
                return null;
            }
            String address = serverInfo.address.trim();
            if (address.startsWith("[")) {
                final int end = address.indexOf(']');
                return end > 0 ? address.substring(0, end + 1) : null;
            }
            final int colon = address.lastIndexOf(':');
            if (colon > 0 && address.indexOf(':') == colon) {
                address = address.substring(0, colon);
            }
            return address;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean isAvailable() {
        return getBaseUrl() != null;
    }

    /**
     * The rails of the tiles that cover the area (in blocks), in a detail for {@code scale} pixels per block; tiles not
     * loaded yet are requested. Empty while the server has no web map.
     */
    public static List<DashboardMapOverlayCacheStore.RailSnapshot> getRails(double minX, double minZ, double maxX, double maxZ, double scale) {
        final String baseUrl = getBaseUrl();
        if (baseUrl == null) {
            return Collections.emptyList();
        }
        final String dimension = getDimension();
        checkBaseUrl(baseUrl);
        refreshMeta(baseUrl, dimension);
        final String currentVersion = version;
        if (currentVersion.isEmpty() || !dimension.equals(versionDimension)) {
            return Collections.emptyList();
        }

        // About 1024 pixels per tile: 2^(26 - z) blocks * scale.
        final int zoom = clamp((int) Math.round(26 - log2(1024 / Math.max(1e-6, scale))), 6, 17);
        final List<int[]> tiles = tilesCovering(zoom, minX, minZ, maxX, maxZ, MAX_RAIL_TILES_PER_VIEW);
        final Map<String, DashboardMapOverlayCacheStore.RailSnapshot> rails = new LinkedHashMap<>();
        final long now = System.currentTimeMillis();
        for (final int[] tile : tiles) {
            final String key = dimension + "/" + zoom + "/" + tile[0] + "/" + tile[1];
            final RailTile railTile = RAIL_TILES.get(key);
            if (railTile == null || (!railTile.loading && !currentVersion.equals(railTile.version))) {
                requestRailTile(baseUrl, dimension, key, zoom, tile[0], tile[1], currentVersion, railTile);
            }
            final RailTile loaded = RAIL_TILES.get(key);
            if (loaded != null && loaded.rails != null) {
                loaded.lastUsedMillis = now;
                for (final DashboardMapOverlayCacheStore.RailSnapshot rail : loaded.rails) {
                    rails.putIfAbsent(rail.id, rail);
                }
            }
        }
        evictRailTiles(now);
        return new ArrayList<>(rails.values());
    }

    /**
     * Draws the world map tiles that cover the area, through {@code drawTexture(textureId, x1, z1, x2, z2)} in world
     * coordinates. Only in the overworld (the web map's world map is of the overworld).
     */
    public static void drawWorld(double minX, double minZ, double maxX, double maxZ, double scale, TextureDrawer drawer) {
        final String baseUrl = getBaseUrl();
        if (baseUrl == null || !getDimension().endsWith("overworld")) {
            return;
        }
        checkBaseUrl(baseUrl);
        // About 256 pixels per tile of 256 pixels.
        final int zoom = clamp((int) Math.round(26 - log2(256 / Math.max(1e-6, scale))), 6, 18);
        final List<int[]> tiles = tilesCovering(zoom, minX, minZ, maxX, maxZ, MAX_WORLD_TILES_PER_VIEW);
        final long now = System.currentTimeMillis();
        int uploads = 0;
        for (final int[] tile : tiles) {
            final String key = zoom + "/" + tile[0] + "/" + tile[1];
            WorldTile worldTile = WORLD_TILES.get(key);
            if (worldTile == null || (!worldTile.loading && now - worldTile.fetchedMillis > WORLD_REFRESH_MILLIS)) {
                requestWorldTile(baseUrl, key, zoom, tile[0], tile[1], worldTile);
                worldTile = WORLD_TILES.get(key);
            }
            if (worldTile == null) {
                continue;
            }
            worldTile.lastUsedMillis = now;
            if (worldTile.pendingPixels != null && uploads < UPLOADS_PER_FRAME) {
                upload(worldTile);
                uploads++;
            }
            if (worldTile.textureId != null) {
                final long size = WORLD >> zoom;
                final double x1 = tile[0] * (double) size - HALF;
                final double z1 = tile[1] * (double) size - HALF;
                drawer.draw(worldTile.textureId, x1, z1, x1 + size, z1 + size);
            }
        }
        evictWorldTiles(now);
    }

    /**
     * The rail nodes of the loaded rail tiles (for snapping waypoints to rails this client has not loaded).
     */
    public static Collection<Position> getRemoteNodes() {
        return NODES.isEmpty() ? Collections.emptyList() : new ArrayList<>(NODES.keySet());
    }

    public static Collection<Position> getRemoteNeighbours(Position node) {
        final Set<Position> neighbours = NODES.get(node);
        return neighbours == null ? Collections.emptyList() : neighbours;
    }

    /**
     * Forgets everything (another server or world).
     */
    public static void clear() {
        RAIL_TILES.clear();
        NODES.clear();
        version = "";
        versionDimension = "";
        lastMetaMillis = 0;
        failedUntilMillis = 0;
        final List<WorldTile> tiles = new ArrayList<>(WORLD_TILES.values());
        WORLD_TILES.clear();
        MinecraftClient.getInstance().execute(() -> tiles.forEach(DashboardRemoteMap::destroy));
    }

    private static void checkBaseUrl(String baseUrl) {
        if (!baseUrl.equals(lastBaseUrl)) {
            final boolean first = lastBaseUrl.isEmpty();
            lastBaseUrl = baseUrl;
            if (!first) {
                clear();
                lastBaseUrl = baseUrl;
            }
        }
    }

    private static void refreshMeta(String baseUrl, String dimension) {
        final long now = System.currentTimeMillis();
        if (metaLoading || now < failedUntilMillis || (now - lastMetaMillis < META_INTERVAL_MILLIS && dimension.equals(versionDimension))) {
            return;
        }
        metaLoading = true;
        lastMetaMillis = now;
        EXECUTOR.execute(() -> {
            try {
                final JsonObject meta = new JsonParser().parse(new String(fetch(baseUrl + "/api/rail-tiles/meta?dimension=" + encode(dimension)), StandardCharsets.UTF_8)).getAsJsonObject();
                final String newVersion = meta.has("version") ? meta.get("version").getAsString() : "";
                if (!newVersion.equals(version) || !dimension.equals(versionDimension)) {
                    if (!dimension.equals(versionDimension)) {
                        RAIL_TILES.clear();
                        NODES.clear();
                    }
                    version = newVersion;
                    versionDimension = dimension;
                }
            } catch (Exception exception) {
                failedUntilMillis = System.currentTimeMillis() + FAILURE_BACKOFF_MILLIS;
            } finally {
                metaLoading = false;
            }
        });
    }

    private static void requestRailTile(String baseUrl, String dimension, String key, int zoom, int x, int y, String requestedVersion, @Nullable RailTile previous) {
        if (System.currentTimeMillis() < failedUntilMillis) {
            return;
        }
        final RailTile railTile = new RailTile(requestedVersion);
        railTile.loading = true;
        // Keep drawing the old rails until the new ones are there.
        railTile.rails = previous == null ? null : previous.rails;
        RAIL_TILES.put(key, railTile);
        EXECUTOR.execute(() -> {
            try {
                final String url = String.format(Locale.ROOT, "%s/api/rail-tiles/%d/%d/%d.json?v=%s&dimension=%s", baseUrl, zoom, x, y, encode(requestedVersion), encode(dimension));
                final JsonObject json = new JsonParser().parse(new String(fetch(url), StandardCharsets.UTF_8)).getAsJsonObject();
                final List<DashboardMapOverlayCacheStore.RailSnapshot> rails = new ArrayList<>();
                if (json.has("rails") && json.get("rails").isJsonArray()) {
                    for (final JsonElement element : json.getAsJsonArray("rails")) {
                        final DashboardMapOverlayCacheStore.RailSnapshot rail = parseRail(element.getAsJsonObject());
                        if (rail != null) {
                            rails.add(rail);
                        }
                    }
                }
                railTile.rails = rails;
            } catch (Exception exception) {
                failedUntilMillis = System.currentTimeMillis() + FAILURE_BACKOFF_MILLIS;
                if (railTile.rails == null) {
                    railTile.rails = Collections.emptyList();
                }
            } finally {
                railTile.loading = false;
            }
        });
    }

    @Nullable
    private static DashboardMapOverlayCacheStore.RailSnapshot parseRail(JsonObject json) {
        if (!json.has("id") || !json.has("p")) {
            return null;
        }
        final String id = json.get("id").getAsString();
        final JsonArray flat = json.getAsJsonArray("p");
        final List<double[]> points = new ArrayList<>(flat.size() / 2);
        for (int i = 0; i + 1 < flat.size(); i += 2) {
            points.add(new double[]{flat.get(i).getAsDouble(), flat.get(i + 1).getAsDouble()});
        }
        if (points.size() < 2) {
            return null;
        }
        final long speed1 = json.has("s1") ? json.get("s1").getAsLong() : 0;
        final long speed2 = json.has("s2") ? json.get("s2").getAsLong() : 0;
        final boolean platform = json.has("rt") && json.get("rt").isJsonArray() && json.getAsJsonArray("rt").size() > 0;
        addNodes(id);
        return DashboardMapOverlayCacheStore.RailSnapshot.remote(id, points, (int) Math.max(1, Math.min(1000, Math.max(speed1, speed2))), speed1 > 0, speed2 > 0, platform);
    }

    private static void addNodes(String railId) {
        final String[] split = railId.split("-");
        if (split.length != 6) {
            return;
        }
        try {
            final Position position1 = new Position(Long.parseUnsignedLong(split[0], 16), Long.parseUnsignedLong(split[1], 16), Long.parseUnsignedLong(split[2], 16));
            final Position position2 = new Position(Long.parseUnsignedLong(split[3], 16), Long.parseUnsignedLong(split[4], 16), Long.parseUnsignedLong(split[5], 16));
            NODES.computeIfAbsent(position1, ignored -> ConcurrentHashMap.newKeySet()).add(position2);
            NODES.computeIfAbsent(position2, ignored -> ConcurrentHashMap.newKeySet()).add(position1);
        } catch (NumberFormatException ignored) {
        }
    }

    private static void requestWorldTile(String baseUrl, String key, int zoom, int x, int y, @Nullable WorldTile previous) {
        if (System.currentTimeMillis() < failedUntilMillis) {
            return;
        }
        final WorldTile worldTile = previous == null ? new WorldTile() : previous;
        worldTile.loading = true;
        worldTile.fetchedMillis = System.currentTimeMillis();
        WORLD_TILES.put(key, worldTile);
        EXECUTOR.execute(() -> {
            try {
                final String url = String.format(Locale.ROOT, "%s/api/tiles/%d/%d/%d.png?p=blocks&v=%d", baseUrl, zoom, x, y, System.currentTimeMillis() / WORLD_REFRESH_MILLIS);
                final byte[] bytes = fetchOrNull(url);
                if (bytes != null) {
                    final BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
                    if (image != null) {
                        final int width = image.getWidth();
                        final int height = image.getHeight();
                        final int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
                        worldTile.pendingWidth = width;
                        worldTile.pendingHeight = height;
                        worldTile.pendingPixels = pixels;
                    }
                }
            } catch (Exception exception) {
                failedUntilMillis = System.currentTimeMillis() + FAILURE_BACKOFF_MILLIS;
            } finally {
                worldTile.loading = false;
            }
        });
    }

    /**
     * Makes (or refills) the tile's texture, on the render thread.
     */
    private static void upload(WorldTile worldTile) {
        final int[] pixels = worldTile.pendingPixels;
        final int width = worldTile.pendingWidth;
        final int height = worldTile.pendingHeight;
        worldTile.pendingPixels = null;
        if (pixels == null || width <= 0 || height <= 0) {
            return;
        }
        try {
            if (worldTile.texture == null || worldTile.width != width || worldTile.height != height) {
                destroy(worldTile);
                final NativeImage nativeImage = new NativeImage(width, height, false);
                worldTile.texture = new NativeImageBackedTexture(nativeImage);
                worldTile.textureId = MinecraftClient.getInstance().getTextureManager().registerDynamicTexture("magic_dashboard_world", worldTile.texture);
                worldTile.width = width;
                worldTile.height = height;
            }
            final NativeImage image = worldTile.texture.getImage();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    final int argb = pixels[y * width + x];
                    // NativeImage wants ABGR.
                    final int abgr = (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
                    image.setPixelColor(x, y, abgr);
                }
            }
            worldTile.texture.upload();
        } catch (Throwable ignored) {
            destroy(worldTile);
        }
    }

    private static void destroy(WorldTile worldTile) {
        try {
            if (worldTile.textureId != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(worldTile.textureId);
            }
        } catch (Throwable ignored) {
        }
        worldTile.textureId = null;
        worldTile.texture = null;
    }

    private static void evictRailTiles(long now) {
        if (RAIL_TILES.size() <= MAX_RAIL_TILES_PER_VIEW * 6) {
            return;
        }
        final Iterator<Map.Entry<String, RailTile>> iterator = RAIL_TILES.entrySet().iterator();
        while (iterator.hasNext()) {
            final RailTile railTile = iterator.next().getValue();
            if (!railTile.loading && now - railTile.lastUsedMillis > 30000) {
                iterator.remove();
            }
        }
    }

    private static void evictWorldTiles(long now) {
        if (WORLD_TILES.size() <= MAX_WORLD_TEXTURES) {
            return;
        }
        final List<Map.Entry<String, WorldTile>> entries = new ArrayList<>(WORLD_TILES.entrySet());
        entries.sort((a, b) -> Long.compare(a.getValue().lastUsedMillis, b.getValue().lastUsedMillis));
        for (int i = 0; i < entries.size() - MAX_WORLD_TEXTURES; i++) {
            final WorldTile worldTile = entries.get(i).getValue();
            if (!worldTile.loading && now - worldTile.lastUsedMillis > 1000) {
                WORLD_TILES.remove(entries.get(i).getKey());
                destroy(worldTile);
            }
        }
    }

    /**
     * Tiles {@code {x, y}} of the zoom that cover the area, at most {@code max} (closest to the middle first).
     */
    private static List<int[]> tilesCovering(int zoom, double minX, double minZ, double maxX, double maxZ, int max) {
        final double size = WORLD >> zoom;
        final int tiles = 1 << zoom;
        final int x1 = clamp((int) Math.floor((minX + HALF) / size), 0, tiles - 1);
        final int x2 = clamp((int) Math.floor((maxX + HALF) / size), 0, tiles - 1);
        final int y1 = clamp((int) Math.floor((minZ + HALF) / size), 0, tiles - 1);
        final int y2 = clamp((int) Math.floor((maxZ + HALF) / size), 0, tiles - 1);
        final List<int[]> result = new ArrayList<>();
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                result.add(new int[]{x, y});
            }
        }
        if (result.size() > max) {
            final double midX = (x1 + x2) / 2D;
            final double midY = (y1 + y2) / 2D;
            result.sort((a, b) -> Double.compare(Math.hypot(a[0] - midX, a[1] - midY), Math.hypot(b[0] - midX, b[1] - midY)));
            return new ArrayList<>(result.subList(0, max));
        }
        return result;
    }

    private static byte[] fetch(String url) throws IOException {
        final byte[] bytes = fetchOrNull(url);
        if (bytes == null) {
            throw new IOException("Not found: " + url);
        }
        return bytes;
    }

    /**
     * The body of a GET, {@code null} for a 404 (eg a world map tile nobody has explored).
     */
    @Nullable
    private static byte[] fetchOrNull(String url) throws IOException {
        final HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("Accept-Encoding", "gzip");
        connection.setRequestProperty("User-Agent", "MAGIC-Dashboard");
        try {
            final int code = connection.getResponseCode();
            if (code == 404) {
                return null;
            }
            if (code != 200) {
                throw new IOException("HTTP " + code + ": " + url);
            }
            try (InputStream raw = connection.getInputStream();
                 InputStream inputStream = "gzip".equalsIgnoreCase(connection.getContentEncoding()) ? new GZIPInputStream(raw) : raw) {
                final ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                final byte[] buffer = new byte[16384];
                int read;
                while ((read = inputStream.read(buffer)) > 0) {
                    outputStream.write(buffer, 0, read);
                    if (outputStream.size() > 32 << 20) {
                        throw new IOException("Too large: " + url);
                    }
                }
                return outputStream.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }

    /**
     * The client's dimension as MTR names it (eg {@code minecraft/overworld}).
     */
    public static String getDimension() {
        try {
            final ClientWorld clientWorld = MinecraftClient.getInstance().getWorldMapped();
            if (clientWorld == null) {
                return "";
            }
            final String worldId = Init.getWorldId(new World(clientWorld.data));
            return worldId == null ? "" : worldId;
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception ignored) {
            return "";
        }
    }

    private static double log2(double value) {
        return Math.log(value) / Math.log(2);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @FunctionalInterface
    public interface TextureDrawer {
        void draw(Identifier textureId, double x1, double z1, double x2, double z2);
    }

    private static final class RailTile {
        private final String version;
        private volatile List<DashboardMapOverlayCacheStore.RailSnapshot> rails;
        private volatile boolean loading;
        private volatile long lastUsedMillis = System.currentTimeMillis();

        private RailTile(String version) {
            this.version = version;
        }
    }

    private static final class WorldTile {
        private volatile boolean loading;
        private volatile long fetchedMillis;
        private volatile long lastUsedMillis = System.currentTimeMillis();
        private volatile int[] pendingPixels;
        private volatile int pendingWidth;
        private volatile int pendingHeight;
        private NativeImageBackedTexture texture;
        private Identifier textureId;
        private int width;
        private int height;
    }
}
