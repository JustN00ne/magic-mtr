package org.justnoone.jme.dashboard;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;
import org.justnoone.jme.compat.McCompat;
import org.justnoone.jme.config.MagicConfigPaths;
import org.mtr.core.Main;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * The world map under the web map (port 8088).
 *
 * <h2>Projection</h2>
 * The web map is linear in blocks: the whole Minecraft world, {@code WORLD_SIZE} = 2^26 blocks across centred on 0,0,
 * is the unit square of the map's Web Mercator plane (see {@code map-core.js}). Tile {@code (x, y)} at zoom {@code z}
 * covers blocks {@code [x * 2^(26-z) - 2^25, (x + 1) * 2^(26-z) - 2^25)} in X, and the same with {@code y} in Z. At
 * zoom 18 one tile is 256 blocks, one pixel per block. There is no wrap-around and nothing is stretched.
 *
 * <h2>Colours</h2>
 * Tiles are never read from the world on the HTTP threads. Instead the server thread samples chunks around players
 * (and spawn) while they are loaded, a few per tick, and keeps their colours in 512 x 512 block regions, saved to
 * {@code config/MAGIC/map/dashboard_world/}. Tiles are drawn from those regions, so every area that has been loaded
 * once stays on the map, and the map fills in as players explore. Areas never loaded are transparent.
 *
 * Zoomed-out tiles use downsampled copies of the regions: 1 pixel per 4 blocks and 1 pixel per 16 blocks.
 *
 * <h2>BlueMap</h2>
 * When BlueMap runs on the same server, its rendered terrain ({@link BlueMapTiles}) is drawn first and MAGIC's own
 * sampling only fills what BlueMap has not rendered (setting {@code worldMap} in {@code dashboard_server.json}), so
 * the whole world shows from the start. BlueMap's map is looked for again every minute until it appears. Once it is
 * found, MAGIC samples fewer chunks per tick and resamples them every 30 minutes instead of 5.
 *
 * <h2>Performance</h2>
 * Sampling stops for a tick after {@code SAMPLE_BUDGET_NANOS}. Tiles are cached a minute; at most a few are rendered
 * at once, at low priority, and requests for a tile being rendered wait for it.
 */
public final class TileRenderer {

    public static final int WORLD_SHIFT = 26;
    private static final long WORLD_HALF = 1L << (WORLD_SHIFT - 1);
    private static final int TILE_SIZE = 256;
    private static final int REGION_SHIFT = 9;
    private static final int REGION_SIZE = 1 << REGION_SHIFT;
    private static final int CHUNKS_PER_REGION = REGION_SIZE / 16;
    private static final int MAX_TRANSPARENT_SCAN_DEPTH = 32;
    /** Chunks around each player that are kept up to date. */
    private static final int PLAYER_RADIUS_CHUNKS = 10;
    private static final int SPAWN_RADIUS_CHUNKS = 6;
    /** A chunk is sampled again after this long, so new builds show on the map. */
    // Chunks seldom change: sampling everything around every player again every 90 s kept the server sampling all
    // the time on busy servers. New chunks are still sampled as soon as they are loaded.
    private static final long RESAMPLE_MILLIS = 300_000L;
    private static final int CHUNKS_PER_TICK = 6;
    /**
     * With BlueMap's map found ("worldMap": "auto"), MAGIC's samples only fill what BlueMap has not rendered, and
     * BlueMap keeps its own map up to date: sample less, and much less often.
     */
    private static final int CHUNKS_PER_TICK_WITH_BLUEMAP = 2;
    private static final long RESAMPLE_MILLIS_WITH_BLUEMAP = 1_800_000L;
    /** Sampling stops for the tick once it has taken this long, whatever is left in the queue. */
    private static final long SAMPLE_BUDGET_NANOS = 2_000_000L;
    private static final int MAX_FULL_REGIONS_IN_MEMORY = 32;
    private static final int MAX_MEDIUM_REGIONS_IN_MEMORY = 256;
    private static final long SAVE_INTERVAL_MILLIS = 30_000L;
    // Tiles were cached 15 s and the whole cache was thrown away for every chunk sampled (up to 120 a second), so on
    // a busy server nearly every tile request rendered its tile again (BlueMap tiles decoded, a PNG encoded). A tile
    // is now kept a minute: new samples show within a minute (plus the browser's 30 s cache).
    private static final long TILE_CACHE_MILLIS = 60_000L;
    private static final int MAX_CACHED_TILES = 1024;
    /** Tiles rendered at the same time, whatever the number of web map requests: the rest wait (see getTile). */
    private static final java.util.concurrent.Semaphore RENDER_PERMITS = new java.util.concurrent.Semaphore(Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 4)));
    private static final ConcurrentHashMap<String, Object> RENDER_LOCKS = new ConcurrentHashMap<>();
    private static final int FILE_VERSION = 1;
    private static final long BLUEMAP_SEARCH_MILLIS = 60_000L;

    private static final Path BASE_DIR = MagicConfigPaths.resolveMapFile("dashboard_world");
    /** One folder per world (singleplayer saves must not mix), set when the server starts. */
    private static volatile Path DIR = BASE_DIR.resolve("default").resolve("overworld");

    private static final Object LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    /** Full resolution regions (1 pixel per block), most recently used last. */
    private static final LinkedHashMap<Long, Region> FULL = new LinkedHashMap<>(64, 0.75F, true);
    /** 1 pixel per 4 blocks (128 x 128 per region). */
    private static final LinkedHashMap<Long, int[]> MEDIUM = new LinkedHashMap<>(256, 0.75F, true);
    /** 1 pixel per 16 blocks (32 x 32 per region), for every region on disk; small enough to keep all. */
    private static final HashMap<Long, int[]> SMALL = new HashMap<>();
    private static final LinkedHashSet<Long> QUEUE = new LinkedHashSet<>();
    private static final HashMap<Long, Long> SAMPLED_AT = new HashMap<>();
    private static final ConcurrentHashMap<String, CachedTile> TILE_CACHE = new ConcurrentHashMap<>();
    private static volatile boolean smallLoaded;
    private static long lastSave;
    private static int tickCounter;
    private static boolean registered;
    private static volatile BlueMapTiles blueMap;
    private static volatile long blueMapSearchedAt;

    private TileRenderer() {
    }

    private static final class Region {
        final int[] pixels = new int[REGION_SIZE * REGION_SIZE];
        boolean dirty;
    }

    private static final class CachedTile {
        final byte[] bytes;
        final long at;

        CachedTile(byte[] bytes, long at) {
            this.bytes = bytes;
            this.at = at;
        }
    }

    /** Starts sampling chunks on the server thread. Call once at mod init. */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(TileRenderer::tick);
    }

    // ── sampling (server thread) ──

    private static void tick(MinecraftServer server) {
        final ServerWorld world = server.getOverworld();
        if (world == null) {
            return;
        }
        // With "worldMap": "bluemap" the web map never draws MAGIC's own samples once BlueMap's map is found (it is
        // looked for by the tile requests, off the server thread): don't sample at all then.
        if (blueMap != null && DashboardServerConfig.WORLD_MAP_BLUEMAP.equals(MagicDashboardServer.serverConfig().worldMap)) {
            QUEUE.clear();
            return;
        }
        final long now = System.currentTimeMillis();
        final boolean withBlueMap = blueMap != null && !DashboardServerConfig.WORLD_MAP_MAGIC.equals(MagicDashboardServer.serverConfig().worldMap);
        final long resampleMillis = withBlueMap ? RESAMPLE_MILLIS_WITH_BLUEMAP : RESAMPLE_MILLIS;
        if (++tickCounter % 20 == 0) {
            final List<ServerPlayerEntity> players = new ArrayList<>(world.getPlayers());
            for (final ServerPlayerEntity player : players) {
                final BlockPos pos = player.getBlockPos();
                enqueueAround(world, pos.getX() >> 4, pos.getZ() >> 4, PLAYER_RADIUS_CHUNKS, now, resampleMillis);
            }
            final BlockPos spawn = world.getSpawnPos();
            enqueueAround(world, spawn.getX() >> 4, spawn.getZ() >> 4, SPAWN_RADIUS_CHUNKS, now, resampleMillis);
        }

        int budget = withBlueMap ? CHUNKS_PER_TICK_WITH_BLUEMAP : CHUNKS_PER_TICK;
        final long startNanos = System.nanoTime();
        final Iterator<Long> iterator = QUEUE.iterator();
        while (budget > 0 && iterator.hasNext() && System.nanoTime() - startNanos < SAMPLE_BUDGET_NANOS) {
            final long key = iterator.next();
            iterator.remove();
            final int chunkX = (int) (key >> 32);
            final int chunkZ = (int) key;
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                continue;
            }
            try {
                sampleChunk(world, chunkX, chunkZ);
                SAMPLED_AT.put(key, now);
            } catch (Exception ignored) {
            }
            budget--;
        }

        if (now - lastSave > SAVE_INTERVAL_MILLIS) {
            lastSave = now;
            saveDirtyRegionsAsync();
        }
    }

    private static void enqueueAround(ServerWorld world, int centerX, int centerZ, int radius, long now, long resampleMillis) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                final int chunkX = centerX + dx;
                final int chunkZ = centerZ + dz;
                final long key = chunkKey(chunkX, chunkZ);
                final Long sampledAt = SAMPLED_AT.get(key);
                if (sampledAt != null && now - sampledAt < resampleMillis) {
                    continue;
                }
                if (world.isChunkLoaded(chunkX, chunkZ)) {
                    QUEUE.add(key);
                }
            }
        }
        if (SAMPLED_AT.size() > 200_000) {
            SAMPLED_AT.clear();
        }
    }

    private static void sampleChunk(ServerWorld world, int chunkX, int chunkZ) {
        final WorldChunk chunk = world.getChunk(chunkX, chunkZ);
        final WorldChunk northChunk = world.isChunkLoaded(chunkX, chunkZ - 1) ? world.getChunk(chunkX, chunkZ - 1) : null;
        final int bottomY = McCompat.getBottomY(world);
        final BlockPos.Mutable pos = new BlockPos.Mutable();
        final int[] colors = new int[256];
        final int[] heights = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int y = Math.max(bottomY, chunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, x, z));
                int color = 0;
                pos.set((chunkX << 4) + x, y, (chunkZ << 4) + z);
                for (int scanned = 0; pos.getY() >= bottomY && scanned < MAX_TRANSPARENT_SCAN_DEPTH; scanned++) {
                    color = mapColor(chunk.getBlockState(pos), world, pos);
                    if (color != 0) {
                        break;
                    }
                    pos.setY(pos.getY() - 1);
                }
                heights[z * 16 + x] = pos.getY();
                colors[z * 16 + x] = color;
            }
        }
        // Shade like Minecraft's maps: brighter where the ground rises towards the south, darker where it falls.
        final int[] shaded = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                final int color = colors[z * 16 + x];
                if (color == 0) {
                    continue;
                }
                final int y = heights[z * 16 + x];
                final int northY = z > 0 ? heights[(z - 1) * 16 + x]
                        : northChunk != null ? Math.max(bottomY, northChunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, x, 15)) : y;
                final int multiplier = y > northY ? 255 : y < northY ? 180 : 220;
                final int red = ((color >> 16) & 0xFF) * multiplier / 255;
                final int green = ((color >> 8) & 0xFF) * multiplier / 255;
                final int blue = (color & 0xFF) * multiplier / 255;
                shaded[z * 16 + x] = 0xFF000000 | (red << 16) | (green << 8) | blue;
            }
        }
        writeChunk(chunkX, chunkZ, shaded);
    }

    private static int mapColor(BlockState state, ServerWorld world, BlockPos pos) {
        try {
            return McCompat.getMapColor(state, world, pos);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void writeChunk(int chunkX, int chunkZ, int[] colors) {
        final int regionX = chunkX >> 5;
        final int regionZ = chunkZ >> 5;
        final long key = chunkKey(regionX, regionZ);
        synchronized (LOCK) {
            Region region = getFullRegion(regionX, regionZ);
            if (region == null) {
                region = new Region();
                putFull(key, region);
            }
            final int offsetX = (chunkX & (CHUNKS_PER_REGION - 1)) * 16;
            final int offsetZ = (chunkZ & (CHUNKS_PER_REGION - 1)) * 16;
            for (int z = 0; z < 16; z++) {
                System.arraycopy(colors, z * 16, region.pixels, (offsetZ + z) * REGION_SIZE + offsetX, 16);
            }
            region.dirty = true;
            // Keep the downsampled copies in step.
            final int[] medium = MEDIUM.get(key);
            if (medium != null) {
                downsampleInto(region.pixels, medium, 4, offsetX, offsetZ, 16);
            }
            int[] small = SMALL.get(key);
            if (small == null) {
                small = new int[(REGION_SIZE / 16) * (REGION_SIZE / 16)];
                SMALL.put(key, small);
            }
            downsampleInto(region.pixels, small, 16, offsetX, offsetZ, 16);
        }
    }

    // ── tiles (HTTP threads) ──

    /** PNG of the tile at the given XYZ coordinates (y = 0 at the top), in the linear block projection above. */
    public static byte[] getTile(Object serverObj, int tileX, int tileY, int zoom) {
        if (!(serverObj instanceof MinecraftServer) || zoom < 0 || zoom > 24) {
            return null;
        }
        final long tiles = 1L << zoom;
        if (tileX < 0 || tileY < 0 || tileX >= tiles || tileY >= tiles) {
            return null;
        }
        ensureSmallLoaded();
        final String cacheKey = zoom + "/" + tileX + "/" + tileY;
        final long now = System.currentTimeMillis();
        final CachedTile cached = TILE_CACHE.get(cacheKey);
        if (cached != null && now - cached.at < TILE_CACHE_MILLIS) {
            return cached.bytes;
        }

        // One render per tile at a time (requests for the same tile wait for it and get the cached result), and only a
        // few tiles rendered at once, at low priority, so the web map never takes the CPU the server needs.
        final Object lock = RENDER_LOCKS.computeIfAbsent(cacheKey, key -> new Object());
        synchronized (lock) {
            try {
                final CachedTile rendered = TILE_CACHE.get(cacheKey);
                if (rendered != null && System.currentTimeMillis() - rendered.at < TILE_CACHE_MILLIS) {
                    return rendered.bytes;
                }
                RENDER_PERMITS.acquireUninterruptibly();
                final Thread thread = Thread.currentThread();
                final int priority = thread.getPriority();
                thread.setPriority(Thread.MIN_PRIORITY);
                try {
                    return renderTile(cacheKey, tileX, tileY, zoom, System.currentTimeMillis());
                } finally {
                    thread.setPriority(priority);
                    RENDER_PERMITS.release();
                }
            } finally {
                RENDER_LOCKS.remove(cacheKey, lock);
            }
        }
    }

    private static byte[] renderTile(String cacheKey, int tileX, int tileY, int zoom, long now) {
        final double blocksPerPixel = Math.pow(2, WORLD_SHIFT - zoom) / TILE_SIZE;
        final int level = blocksPerPixel >= 16 ? 16 : blocksPerPixel >= 4 ? 4 : 1;
        final double originX = tileX * Math.pow(2, WORLD_SHIFT - zoom) - WORLD_HALF;
        final double originZ = tileY * Math.pow(2, WORLD_SHIFT - zoom) - WORLD_HALF;
        final BufferedImage image = new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB);
        final int[] row = new int[TILE_SIZE];
        boolean any = false;
        final String mode = MagicDashboardServer.serverConfig().worldMap;
        final BlueMapTiles blueMapTiles = DashboardServerConfig.WORLD_MAP_MAGIC.equals(mode) ? null : blueMap(now);
        final BlueMapTiles.Cursor blueMapCursor = blueMapTiles == null ? null : blueMapTiles.cursor(blueMapTiles.lodFor(blocksPerPixel));
        final boolean useMagic = blueMapCursor == null || !DashboardServerConfig.WORLD_MAP_BLUEMAP.equals(mode);

        long lastKey = Long.MIN_VALUE;
        int[] lastPixels = null;
        for (int py = 0; py < TILE_SIZE; py++) {
            final long blockZ = (long) Math.floor(originZ + (py + 0.5) * blocksPerPixel);
            for (int px = 0; px < TILE_SIZE; px++) {
                final long blockX = (long) Math.floor(originX + (px + 0.5) * blocksPerPixel);
                int color = blueMapCursor == null ? 0 : blueMapCursor.color(blockX, blockZ);
                if (color != 0 || !useMagic) {
                    row[px] = color;
                    any |= color != 0;
                    continue;
                }
                final long key = chunkKey((int) (blockX >> REGION_SHIFT), (int) (blockZ >> REGION_SHIFT));
                if (key != lastKey) {
                    lastKey = key;
                    lastPixels = pixelsFor((int) (blockX >> REGION_SHIFT), (int) (blockZ >> REGION_SHIFT), level);
                }
                if (lastPixels != null) {
                    final int size = REGION_SIZE / level;
                    final int lx = (int) ((blockX & (REGION_SIZE - 1)) / level);
                    final int lz = (int) ((blockZ & (REGION_SIZE - 1)) / level);
                    color = lastPixels[lz * size + lx];
                }
                row[px] = color;
                any |= color != 0;
            }
            image.setRGB(0, py, TILE_SIZE, 1, row, 0, TILE_SIZE);
        }

        byte[] bytes = null;
        if (any) {
            try {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(image, "png", out);
                bytes = out.toByteArray();
            } catch (IOException ignored) {
            }
        }
        if (bytes == null) {
            bytes = emptyTile();
        }
        if (TILE_CACHE.size() >= MAX_CACHED_TILES) {
            // Drop the expired tiles first; only if that is not enough, start over.
            TILE_CACHE.values().removeIf(tile -> now - tile.at >= TILE_CACHE_MILLIS);
            if (TILE_CACHE.size() >= MAX_CACHED_TILES) {
                TILE_CACHE.clear();
            }
        }
        TILE_CACHE.put(cacheKey, new CachedTile(bytes, now));
        return bytes;
    }

    private static int[] pixelsFor(int regionX, int regionZ, int level) {
        final long key = chunkKey(regionX, regionZ);
        synchronized (LOCK) {
            if (level == 16) {
                return SMALL.get(key);
            }
            if (level == 4) {
                int[] medium = MEDIUM.get(key);
                if (medium == null && SMALL.containsKey(key)) {
                    final Region region = getFullRegion(regionX, regionZ);
                    if (region != null) {
                        medium = new int[(REGION_SIZE / 4) * (REGION_SIZE / 4)];
                        downsampleInto(region.pixels, medium, 4, 0, 0, REGION_SIZE);
                        MEDIUM.put(key, medium);
                        while (MEDIUM.size() > MAX_MEDIUM_REGIONS_IN_MEMORY) {
                            MEDIUM.remove(MEDIUM.keySet().iterator().next());
                        }
                    }
                }
                return medium;
            }
            final Region region = SMALL.containsKey(key) ? getFullRegion(regionX, regionZ) : null;
            return region == null ? null : region.pixels;
        }
    }

    /**
     * Averages {@code factor x factor} blocks into one pixel of {@code target}, for the area starting at
     * ({@code fromX}, {@code fromZ}) of size {@code size} blocks. Pixels nobody has seen yet do not count.
     */
    private static void downsampleInto(int[] full, int[] target, int factor, int fromX, int fromZ, int size) {
        final int targetSize = REGION_SIZE / factor;
        for (int tz = fromZ / factor; tz < (fromZ + size + factor - 1) / factor; tz++) {
            for (int tx = fromX / factor; tx < (fromX + size + factor - 1) / factor; tx++) {
                int r = 0, g = 0, b = 0, n = 0;
                for (int z = tz * factor; z < tz * factor + factor; z++) {
                    for (int x = tx * factor; x < tx * factor + factor; x++) {
                        final int c = full[z * REGION_SIZE + x];
                        if (c != 0) {
                            r += (c >> 16) & 0xFF;
                            g += (c >> 8) & 0xFF;
                            b += c & 0xFF;
                            n++;
                        }
                    }
                }
                target[tz * targetSize + tx] = n == 0 ? 0 : 0xFF000000 | ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
    }

    // ── storage ──

    /** Full region from memory or disk, or null if it was never sampled. Call with LOCK held. */
    private static Region getFullRegion(int regionX, int regionZ) {
        final long key = chunkKey(regionX, regionZ);
        Region region = FULL.get(key);
        if (region == null) {
            region = readRegion(regionPath(regionX, regionZ));
            if (region != null) {
                putFull(key, region);
            }
        }
        return region;
    }

    private static void putFull(long key, Region region) {
        FULL.put(key, region);
        while (FULL.size() > MAX_FULL_REGIONS_IN_MEMORY) {
            final Map.Entry<Long, Region> eldest = FULL.entrySet().iterator().next();
            if (eldest.getValue().dirty) {
                writeRegion(eldest.getKey(), eldest.getValue());
            }
            FULL.remove(eldest.getKey());
        }
    }

    /** Builds the 1-in-16 overview of every saved region once, so zoomed-out tiles show the whole explored world. */
    private static void ensureSmallLoaded() {
        if (smallLoaded) {
            return;
        }
        synchronized (LOCK) {
            if (smallLoaded) {
                return;
            }
            smallLoaded = true;
            if (!Files.isDirectory(DIR)) {
                return;
            }
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(DIR, "r.*.*.bin")) {
                for (final Path path : stream) {
                    final String[] parts = path.getFileName().toString().split("\\.");
                    if (parts.length != 4) {
                        continue;
                    }
                    final long key = chunkKey(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                    if (SMALL.containsKey(key)) {
                        continue;
                    }
                    final Region region = readRegion(path);
                    if (region != null) {
                        final int[] small = new int[(REGION_SIZE / 16) * (REGION_SIZE / 16)];
                        downsampleInto(region.pixels, small, 16, 0, 0, REGION_SIZE);
                        SMALL.put(key, small);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void saveDirtyRegionsAsync() {
        final Map<Long, int[]> toSave = new HashMap<>();
        synchronized (LOCK) {
            for (final Map.Entry<Long, Region> entry : FULL.entrySet()) {
                if (entry.getValue().dirty) {
                    entry.getValue().dirty = false;
                    toSave.put(entry.getKey(), entry.getValue().pixels.clone());
                }
            }
        }
        if (toSave.isEmpty()) {
            return;
        }
        final Thread thread = new Thread(() -> toSave.forEach(TileRenderer::writePixels), "MAGIC-MapSave");
        thread.setDaemon(true);
        thread.start();
    }

    /** BlueMap's overworld map, looked for again every minute while there is none. */
    private static BlueMapTiles blueMap(long now) {
        BlueMapTiles tiles = blueMap;
        if (tiles == null && now - blueMapSearchedAt > BLUEMAP_SEARCH_MILLIS) {
            synchronized (TileRenderer.class) {
                tiles = blueMap;
                if (tiles == null && now - blueMapSearchedAt > BLUEMAP_SEARCH_MILLIS) {
                    blueMapSearchedAt = now;
                    try {
                        tiles = BlueMapTiles.find(FabricLoader.getInstance().getGameDir(), MagicDashboardServer.serverConfig().blueMapPath);
                    } catch (Exception e) {
                        tiles = null;
                    }
                    if (tiles != null) {
                        Main.LOGGER.info("[MAGIC] Web map terrain: using BlueMap tiles from {}", tiles.getMapDir());
                        TILE_CACHE.clear();
                    }
                    blueMap = tiles;
                }
            }
        }
        return tiles;
    }

    /** Picks this world's folder. Call when the server has started (after the overlay cache knows the world). */
    public static void onServerStarted(String worldKey) {
        blueMap = null;
        blueMapSearchedAt = 0;
        synchronized (LOCK) {
            final String safe = worldKey == null || worldKey.isEmpty() ? "default" : worldKey.replaceAll("[^A-Za-z0-9_-]", "_");
            DIR = BASE_DIR.resolve(safe.length() > 16 ? safe.substring(0, 16) : safe).resolve("overworld");
            clearMemory();
        }
    }

    /** Saves everything still in memory and forgets it. Call when the server stops. */
    public static void saveAll() {
        synchronized (LOCK) {
            for (final Map.Entry<Long, Region> entry : FULL.entrySet()) {
                if (entry.getValue().dirty) {
                    writeRegion(entry.getKey(), entry.getValue());
                }
            }
            clearMemory();
        }
    }

    private static void clearMemory() {
        FULL.clear();
        MEDIUM.clear();
        SMALL.clear();
        TILE_CACHE.clear();
        smallLoaded = false;
        QUEUE.clear();
        SAMPLED_AT.clear();
    }

    private static void writeRegion(long key, Region region) {
        region.dirty = false;
        writePixels(key, region.pixels);
    }

    private static void writePixels(long key, int[] pixels) {
        final Path path = regionPath((int) (key >> 32), (int) key);
        final ByteBuffer buffer = ByteBuffer.allocate(4 + pixels.length * 4);
        buffer.putInt(FILE_VERSION);
        buffer.asIntBuffer().put(pixels);
        synchronized (IO_LOCK) {
            try {
                Files.createDirectories(DIR);
                final Path temp = path.resolveSibling(path.getFileName() + ".tmp");
                final Deflater deflater = new Deflater(Deflater.BEST_SPEED);
                try (OutputStream out = new DeflaterOutputStream(Files.newOutputStream(temp), deflater, 65536)) {
                    out.write(buffer.array());
                } finally {
                    deflater.end();
                }
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
            }
        }
    }

    private static Region readRegion(Path path) {
        if (!Files.isRegularFile(path)) {
            return null;
        }
        final byte[] bytes = new byte[4 + REGION_SIZE * REGION_SIZE * 4];
        synchronized (IO_LOCK) {
            final Inflater inflater = new Inflater();
            try (DataInputStream in = new DataInputStream(new InflaterInputStream(Files.newInputStream(path), inflater, 65536))) {
                in.readFully(bytes);
            } catch (Exception ignored) {
                return null;
            } finally {
                inflater.end();
            }
        }
        final ByteBuffer buffer = ByteBuffer.wrap(bytes);
        if (buffer.getInt() != FILE_VERSION) {
            return null;
        }
        final Region region = new Region();
        buffer.asIntBuffer().get(region.pixels);
        return region;
    }

    private static Path regionPath(int regionX, int regionZ) {
        return DIR.resolve("r." + regionX + "." + regionZ + ".bin");
    }

    private static long chunkKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static volatile byte[] emptyTilePng;

    private static byte[] emptyTile() {
        byte[] bytes = emptyTilePng;
        if (bytes == null) {
            try {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB), "png", out);
                bytes = out.toByteArray();
            } catch (IOException e) {
                bytes = new byte[0];
            }
            emptyTilePng = bytes;
        }
        return bytes;
    }
}
