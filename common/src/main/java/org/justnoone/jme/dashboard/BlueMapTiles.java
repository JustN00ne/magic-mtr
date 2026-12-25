package org.justnoone.jme.dashboard;

import org.justnoone.jme.Jme;
import org.mtr.core.Main;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Reads the terrain BlueMap has already rendered, so the web map shows the whole world and not only the areas MAGIC
 * has sampled around players. Only BlueMap's files are read (file storage, the default); no BlueMap code is called,
 * so this works with any BlueMap version that keeps the same tile layout (3.x to 5.x) and with BlueMap absent.
 *
 * <h2>BlueMap's lowres tiles</h2>
 * {@code <map>/tiles/<lod>/x<digits>/z<digits>.png}, where each coordinate is split into one folder per digit
 * ({@code x=12, z=-34} is {@code x1/2/z-3/4.png}). LOD {@code n} (1-based) covers {@code tileSize * lodFactor^(n-1)}
 * blocks per tile, starting at block 0. The image is {@code (tileSize + 1)} wide and {@code 2 * (tileSize + 1)} high:
 * the top half holds the colours, the bottom half the metadata (red = block light, green/blue = signed 16-bit height).
 * Unrendered columns are transparent. Defaults (tileSize 500, lodFactor 5, lodCount 3) come from the map's
 * {@code settings.json} when it is there.
 */
public final class BlueMapTiles {

    private static final int MAX_TILES_IN_MEMORY = 48;
    /** A tile file is checked for changes (re-renders) at most this often. */
    private static final long RECHECK_MILLIS = 60_000L;

    private final Path mapDir;
    private final int tileSizeX;
    private final int tileSizeZ;
    private final int lodFactor;
    private final int lodCount;
    private final LinkedHashMap<Long, Tile> tiles = new LinkedHashMap<>(64, 0.75F, true);

    private BlueMapTiles(Path mapDir, int tileSizeX, int tileSizeZ, int lodFactor, int lodCount) {
        this.mapDir = mapDir;
        this.tileSizeX = tileSizeX;
        this.tileSizeZ = tileSizeZ;
        this.lodFactor = lodFactor;
        this.lodCount = lodCount;
    }

    private static final class Tile {
        /** Shaded ARGB colours, {@code width x tileSizeZ}; null when the file does not exist. */
        final int[] colors;
        final int width;
        final long modified;
        long checkedAt;

        Tile(int[] colors, int width, long modified, long checkedAt) {
            this.colors = colors;
            this.width = width;
            this.modified = modified;
            this.checkedAt = checkedAt;
        }
    }

    public Path getMapDir() {
        return mapDir;
    }

    // ── finding the map ──

    /**
     * The overworld map BlueMap renders under {@code gameDir}, or null if there is none yet.
     *
     * @param configured a map folder, a {@code maps} folder or a BlueMap webroot (relative to {@code gameDir}), or
     *                   empty to look in BlueMap's default place, {@code bluemap/web/maps/}
     */
    public static BlueMapTiles find(Path gameDir, String configured) {
        final Path dir;
        if (configured != null && !configured.trim().isEmpty()) {
            dir = findMapDir(gameDir.resolve(configured.trim()));
        } else {
            dir = findMapDir(gameDir.resolve("bluemap").resolve("web").resolve("maps"));
        }
        return dir == null ? null : open(dir);
    }

    private static Path findMapDir(Path path) {
        if (Files.isDirectory(path.resolve("tiles"))) {
            return path;
        }
        if (Files.isDirectory(path.resolve("maps"))) {
            return findMapDir(path.resolve("maps"));
        }
        if (!Files.isDirectory(path)) {
            return null;
        }
        // BlueMap names the overworld map "overworld" on Fabric/Forge and "world" on Bukkit servers.
        for (final String name : new String[]{"overworld", "world"}) {
            if (Files.isDirectory(path.resolve(name).resolve("tiles"))) {
                return path.resolve(name);
            }
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
            for (final Path child : stream) {
                final String name = child.getFileName().toString().toLowerCase();
                if (!name.contains("nether") && !name.contains("end") && Files.isDirectory(child.resolve("tiles"))) {
                    return child;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static BlueMapTiles open(Path mapDir) {
        int tileSizeX = 500;
        int tileSizeZ = 500;
        int lodFactor = 5;
        int lodCount = 3;
        final Path settings = mapDir.resolve("settings.json");
        if (Files.isRegularFile(settings)) {
            try {
                final JsonObject root = JsonParser.parseString(new String(Files.readAllBytes(settings), StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.has("lowres") && root.get("lowres").isJsonObject()) {
                    final JsonObject lowres = root.getAsJsonObject("lowres");
                    if (lowres.has("tileSize") && lowres.get("tileSize").isJsonArray()) {
                        final JsonArray size = lowres.getAsJsonArray("tileSize");
                        tileSizeX = size.get(0).getAsInt();
                        tileSizeZ = size.get(size.size() > 1 ? 1 : 0).getAsInt();
                    }
                    if (lowres.has("lodFactor")) {
                        lodFactor = lowres.get("lodFactor").getAsInt();
                    }
                    if (lowres.has("lodCount")) {
                        lodCount = lowres.get("lodCount").getAsInt();
                    }
                }
            } catch (Exception e) {
                Main.LOGGER.warn("[{}] Could not read BlueMap settings {} - using BlueMap's defaults", Jme.MOD_ID, settings, e);
            }
        }
        if (tileSizeX < 1 || tileSizeZ < 1 || lodFactor < 1 || lodCount < 1) {
            return null;
        }
        return new BlueMapTiles(mapDir, tileSizeX, tileSizeZ, lodFactor, lodCount);
    }

    // ── sampling ──

    /** The LOD (1-based) that best matches a tile drawn at {@code blocksPerPixel}. */
    public int lodFor(double blocksPerPixel) {
        int lod = 1;
        double scale = 1;
        // Move to the next LOD once it is closer (in log scale) than the current one.
        while (lod < lodCount && blocksPerPixel >= scale * Math.sqrt(lodFactor)) {
            scale *= lodFactor;
            lod++;
        }
        return lod;
    }

    /** A reader for one map tile request; remembers the last BlueMap tile, so call it for neighbouring pixels. */
    public Cursor cursor(int lod) {
        return new Cursor(Math.max(1, Math.min(lodCount, lod)));
    }

    public final class Cursor {
        private final int lod;
        private final long scale;
        private long lastKey = Long.MIN_VALUE;
        private Tile last;

        private Cursor(int lod) {
            this.lod = lod;
            long s = 1;
            for (int i = 1; i < lod; i++) {
                s *= lodFactor;
            }
            this.scale = s;
        }

        /** Opaque ARGB colour BlueMap rendered for this block column, or 0 if it has not rendered it. */
        public int color(long blockX, long blockZ) {
            final long spanX = tileSizeX * scale;
            final long spanZ = tileSizeZ * scale;
            final long tileX = Math.floorDiv(blockX, spanX);
            final long tileZ = Math.floorDiv(blockZ, spanZ);
            final long key = (tileX << 32) | (tileZ & 0xFFFFFFFFL);
            if (key != lastKey) {
                lastKey = key;
                last = tile(lod, (int) tileX, (int) tileZ);
            }
            if (last == null || last.colors == null) {
                return 0;
            }
            final int px = (int) ((blockX - tileX * spanX) / scale);
            final int pz = (int) ((blockZ - tileZ * spanZ) / scale);
            return last.colors[pz * last.width + px];
        }
    }

    private Tile tile(int lod, int tileX, int tileZ) {
        final long key = ((long) lod << 58) | ((tileX & 0x1FFFFFFFL) << 29) | (tileZ & 0x1FFFFFFFL);
        final long now = System.currentTimeMillis();
        Tile cached;
        synchronized (tiles) {
            cached = tiles.get(key);
        }
        if (cached != null && now - cached.checkedAt < RECHECK_MILLIS) {
            return cached;
        }
        final Path path = tilePath(lod, tileX, tileZ);
        final Path file = Files.isRegularFile(path) ? path : path.resolveSibling(path.getFileName() + ".gz");
        long modified = -1;
        try {
            if (Files.isRegularFile(file)) {
                modified = Files.getLastModifiedTime(file).toMillis();
            }
        } catch (Exception ignored) {
        }
        if (cached != null && cached.modified == modified) {
            cached.checkedAt = now;
            return cached;
        }
        final Tile tile = modified < 0 ? new Tile(null, 0, -1, now) : read(file, lod, modified, now);
        synchronized (tiles) {
            tiles.put(key, tile);
            final Iterator<Map.Entry<Long, Tile>> iterator = tiles.entrySet().iterator();
            while (tiles.size() > MAX_TILES_IN_MEMORY && iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
        }
        return tile;
    }

    private Tile read(Path file, int lod, long modified, long now) {
        final BufferedImage image;
        try (InputStream raw = Files.newInputStream(file);
             InputStream in = file.getFileName().toString().endsWith(".gz") ? new GZIPInputStream(raw) : raw) {
            image = ImageIO.read(in);
        } catch (Exception e) {
            return new Tile(null, 0, modified, now);
        }
        if (image == null || image.getWidth() < tileSizeX + 1 || image.getHeight() < 2 * (tileSizeZ + 1)) {
            return new Tile(null, 0, modified, now);
        }
        final int width = image.getWidth();
        final int metaOffset = image.getHeight() / 2;
        final int rows = tileSizeZ + 1;
        final int[] colors = image.getRGB(0, 0, width, rows, null, 0, width);
        final int[] meta = image.getRGB(0, metaOffset, width, rows, null, 0, width);
        final double lodScale = Math.pow(lodFactor, lod - 1);
        final int[] shaded = new int[width * tileSizeZ];
        for (int z = 0; z < tileSizeZ; z++) {
            for (int x = 0; x < tileSizeX; x++) {
                final int color = colors[z * width + x];
                if ((color >>> 24) == 0) {
                    continue;
                }
                // BlueMap's own lowres shading: brighter where the ground is above its east and south neighbours.
                final int height = height(meta[z * width + x]);
                final int heightX = height(meta[z * width + x + 1]);
                final int heightZ = height(meta[(z + 1) * width + x]);
                final double diff = ((height - heightX) + (height - heightZ)) / lodScale;
                final int shade = (int) Math.round(Math.max(-0.2, Math.min(0.04, diff * 0.06)) * 255);
                final int red = clamp(((color >> 16) & 0xFF) + shade);
                final int green = clamp(((color >> 8) & 0xFF) + shade);
                final int blue = clamp((color & 0xFF) + shade);
                shaded[z * width + x] = 0xFF000000 | (red << 16) | (green << 8) | blue;
            }
        }
        return new Tile(shaded, width, modified, now);
    }

    private static int height(int meta) {
        return (short) (((meta >> 8) & 0xFF) << 8 | (meta & 0xFF));
    }

    private static int clamp(int value) {
        return value < 0 ? 0 : value > 255 ? 255 : value;
    }

    private Path tilePath(int lod, int tileX, int tileZ) {
        // Same as BlueMap's pathFromCoords: "x" + digits + "z" + digits, a folder after every digit but the last.
        final String coords = "x" + splitDigits(tileX) + "z" + splitDigits(tileZ);
        return mapDir.resolve("tiles").resolve(Integer.toString(lod)).resolve(coords.substring(0, coords.length() - 1) + ".png");
    }

    private static String splitDigits(int value) {
        final StringBuilder builder = new StringBuilder();
        if (value < 0) {
            builder.append('-');
        }
        final String digits = Long.toString(Math.abs((long) value));
        for (int i = 0; i < digits.length(); i++) {
            builder.append(digits.charAt(i)).append('/');
        }
        return builder.toString();
    }
}
