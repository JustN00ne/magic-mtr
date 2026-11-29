package org.justnoone.jme.dashboard;

import org.justnoone.jme.config.MagicConfigPaths;
import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Player heads for the web map: the face of the player's skin (with its hat layer), 32 x 32 pixels in a white frame.
 *
 * The server, not the viewer's browser, asks Mojang for the skin (session server, then textures.minecraft.net), once
 * per player, and keeps the head in memory and in {@code config/MAGIC/map/heads/} for a day. Offline-mode players, and
 * any failure, get a pattern made from the UUID instead, so nothing ever waits on Mojang for long. Only players online
 * on the server are looked up, so the map cannot be used to fetch arbitrary skins.
 */
public final class PlayerHeads {

    private static final int FACE = 32;
    private static final int BORDER = 2;
    private static final long MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L;
    private static final long RETRY_FAILED_MILLIS = 30 * 60 * 1000L;
    private static final int TIMEOUT_MILLIS = 4000;
    private static final Path DIR = MagicConfigPaths.resolveMapFile("heads");
    private static final Map<UUID, Head> HEADS = new ConcurrentHashMap<>();
    private static final Map<UUID, CompletableFuture<Head>> LOADING = new ConcurrentHashMap<>();
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        final Thread thread = new Thread(runnable, "MAGIC-PlayerHeads");
        thread.setDaemon(true);
        return thread;
    });

    private PlayerHeads() {
    }

    private static final class Head {
        final byte[] png;
        final boolean real;
        final long at;

        Head(byte[] png, boolean real, long at) {
            this.png = png;
            this.real = real;
            this.at = at;
        }
    }

    /**
     * PNG of a player's head; waits up to {@code waitMillis} for Mojang on the first request, else answers with the
     * generated head and keeps fetching in the background. {@code real} in the result tells which one it is.
     */
    public static byte[] head(UUID uuid, long waitMillis, boolean[] real) {
        final long now = System.currentTimeMillis();
        Head head = HEADS.get(uuid);
        if (head == null) {
            head = readFromDisk(uuid);
            if (head != null) {
                HEADS.put(uuid, head);
            }
        }
        final boolean stale = head == null || now - head.at > (head.real ? MAX_AGE_MILLIS : RETRY_FAILED_MILLIS);
        if (stale) {
            CompletableFuture<Head> loading = LOADING.get(uuid);
            if (loading == null) {
                final CompletableFuture<Head> created = new CompletableFuture<>();
                final CompletableFuture<Head> previous = LOADING.putIfAbsent(uuid, created);
                if (previous != null) {
                    loading = previous;
                } else {
                    loading = created;
                    EXECUTOR.execute(() -> {
                        final Head result = fetch(uuid);
                        HEADS.put(uuid, result);
                        LOADING.remove(uuid);
                        created.complete(result);
                    });
                }
            }
            if (head == null) {
                try {
                    head = loading.get(waitMillis, TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {
                }
            }
        }
        if (head == null) {
            head = new Head(generated(uuid), false, now);
        }
        real[0] = head.real;
        return head.png;
    }

    private static Head fetch(UUID uuid) {
        final long now = System.currentTimeMillis();
        try {
            final String profile = new String(get("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid.toString().replace("-", "")), StandardCharsets.UTF_8);
            String skinUrl = null;
            for (final JsonElement property : JsonParser.parseString(profile).getAsJsonObject().getAsJsonArray("properties")) {
                final JsonObject p = property.getAsJsonObject();
                if ("textures".equals(p.get("name").getAsString())) {
                    final JsonObject textures = JsonParser.parseString(new String(Base64.getDecoder().decode(p.get("value").getAsString()), StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonObject("textures");
                    if (textures.has("SKIN")) {
                        skinUrl = textures.getAsJsonObject("SKIN").get("url").getAsString();
                    }
                }
            }
            // Only Mojang's own skin server.
            if (skinUrl == null || !new URL(skinUrl).getHost().endsWith("textures.minecraft.net")) {
                throw new IllegalStateException("no skin");
            }
            final BufferedImage skin = ImageIO.read(new java.io.ByteArrayInputStream(get(skinUrl.replace("http://", "https://"))));
            final byte[] png = render(skin);
            final Head head = new Head(png, true, now);
            writeToDisk(uuid, png);
            return head;
        } catch (Exception e) {
            return new Head(generated(uuid), false, now);
        }
    }

    private static byte[] get(String url) throws Exception {
        final HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("User-Agent", "MAGIC-Minecraft-mod");
        if (connection.getResponseCode() != 200) {
            throw new IllegalStateException("HTTP " + connection.getResponseCode());
        }
        try (InputStream in = connection.getInputStream()) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) {
                if (out.size() > 1 << 20) {
                    throw new IllegalStateException("too large");
                }
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** Face (8 x 8 at 8, 8) with the hat layer (8 x 8 at 40, 8) over it, scaled up without smoothing, in a frame. */
    private static byte[] render(BufferedImage skin) throws Exception {
        if (skin == null || skin.getWidth() < 64 || skin.getHeight() < 32) {
            throw new IllegalStateException("not a skin");
        }
        final int scale = skin.getWidth() / 64;
        final int[] face = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int color = skin.getRGB((8 + x) * scale, (8 + y) * scale) | 0xFF000000;
                final int hat = skin.getRGB((40 + x) * scale, (8 + y) * scale);
                final int alpha = hat >>> 24;
                if (alpha > 0) {
                    color = blend(color, hat, alpha);
                }
                face[y * 8 + x] = color;
            }
        }
        return frame(face);
    }

    private static int blend(int under, int over, int alpha) {
        final int r = (((over >> 16) & 0xFF) * alpha + ((under >> 16) & 0xFF) * (255 - alpha)) / 255;
        final int g = (((over >> 8) & 0xFF) * alpha + ((under >> 8) & 0xFF) * (255 - alpha)) / 255;
        final int b = ((over & 0xFF) * alpha + (under & 0xFF) * (255 - alpha)) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** A symmetric 8 x 8 pattern in two colours from the UUID, for players without a skin (no fonts needed). */
    static byte[] generated(UUID uuid) {
        final long bits = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
        final float hue = ((bits >>> 40) & 0xFFFF) / 65535F;
        final int main = java.awt.Color.HSBtoRGB(hue, 0.55F, 0.80F) | 0xFF000000;
        final int dark = java.awt.Color.HSBtoRGB(hue, 0.60F, 0.42F) | 0xFF000000;
        final int[] face = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 4; x++) {
                final boolean on = ((bits >>> ((y * 4 + x) % 40)) & 1) == 1;
                face[y * 8 + x] = on ? main : dark;
                face[y * 8 + 7 - x] = on ? main : dark;
            }
        }
        try {
            return frame(face);
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static byte[] frame(int[] face) throws Exception {
        final int size = FACE + BORDER * 2;
        final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                final int fx = x - BORDER, fy = y - BORDER;
                image.setRGB(x, y, fx < 0 || fy < 0 || fx >= FACE || fy >= FACE ? 0xFFFFFFFF : face[(fy * 8 / FACE) * 8 + fx * 8 / FACE]);
            }
        }
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static Head readFromDisk(UUID uuid) {
        try {
            final Path file = DIR.resolve(uuid + ".png");
            if (Files.isRegularFile(file)) {
                return new Head(Files.readAllBytes(file), true, Files.getLastModifiedTime(file).toMillis());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void writeToDisk(UUID uuid, byte[] png) {
        try {
            Files.createDirectories(DIR);
            Files.write(DIR.resolve(uuid + ".png"), png);
        } catch (Exception ignored) {
        }
    }
}
