package org.justnoone.jme.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.config.MagicConfigPaths;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short codes of stations (eg {@code LIP} for "Lorem Ipsum"): one to {@link #MAX_LENGTH} letters or digits, stored in
 * upper case. The web map searches them and, zoomed out, labels stations with their code only.
 * <p>
 * Stored in {@code config/MAGIC/configs/station_codes.json} on the server (station ID in hexadecimal to code) and
 * pushed to clients with the route state snapshot.
 */
public final class StationCodeRegistry {

    public static final int MAX_LENGTH = 4;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = MagicConfigPaths.resolveConfigFile("station_codes.json");

    private static final Map<Long, String> CODES = new ConcurrentHashMap<>();
    private static volatile boolean loaded;
    private static volatile boolean persistenceEnabled = true;

    private StationCodeRegistry() {
    }

    /**
     * @return the station's code, or an empty string if it has none
     */
    public static String get(long stationId) {
        ensureLoaded();
        final String code = CODES.get(stationId);
        return code == null ? "" : code;
    }

    /**
     * Upper case, without spaces. Does not check the length or the characters, see {@link #validate(String)}.
     */
    public static String normalize(@Nullable String code) {
        return code == null ? "" : code.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /**
     * @return {@code null} if the (normalized) code can be used, otherwise why not
     */
    @Nullable
    public static String validate(String code) {
        if (code.isEmpty()) {
            return null;
        }
        if (code.codePointCount(0, code.length()) > MAX_LENGTH) {
            return "A station code has at most " + MAX_LENGTH + " characters";
        }
        for (int i = 0; i < code.length(); ) {
            final int codePoint = code.codePointAt(i);
            if (!Character.isLetterOrDigit(codePoint)) {
                return "A station code can only have letters and digits";
            }
            i += Character.charCount(codePoint);
        }
        return null;
    }

    /**
     * Sets or (with an empty code) removes a station's code.
     *
     * @return {@code null} on success, otherwise why the code was rejected (nothing is changed then)
     */
    @Nullable
    public static synchronized String set(long stationId, @Nullable String rawCode) {
        ensureLoaded();
        if (stationId == 0) {
            return "Unknown station";
        }
        final String code = normalize(rawCode);
        final String error = validate(code);
        if (error != null) {
            return error;
        }
        if (code.isEmpty()) {
            if (CODES.remove(stationId) != null) {
                save();
            }
            return null;
        }
        for (final Map.Entry<Long, String> entry : CODES.entrySet()) {
            if (entry.getKey() != stationId && entry.getValue().equals(code)) {
                return "Another station already has the code " + code;
            }
        }
        CODES.put(stationId, code);
        save();
        return null;
    }

    public static synchronized Map<Long, String> getSnapshot() {
        ensureLoaded();
        return new HashMap<>(CODES);
    }

    /**
     * Replaces the codes with the server's (client side, multiplayer).
     */
    public static synchronized void applySyncedSnapshot(Map<Long, String> snapshot) {
        loaded = true;
        CODES.clear();
        if (snapshot != null) {
            snapshot.forEach((stationId, code) -> {
                final String normalized = normalize(code);
                if (stationId != 0 && !normalized.isEmpty() && validate(normalized) == null) {
                    CODES.put(stationId, normalized);
                }
            });
        }
        save();
    }

    public static void setPersistenceEnabled(boolean enabled) {
        persistenceEnabled = enabled;
    }

    public static synchronized void reloadFromDisk() {
        loaded = true;
        load();
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (StationCodeRegistry.class) {
            if (!loaded) {
                load();
                loaded = true;
            }
        }
    }

    private static void load() {
        CODES.clear();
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
                    final long stationId = Long.parseUnsignedLong(entry.getKey(), 16);
                    final String code = normalize(entry.getValue().getAsString());
                    if (stationId != 0 && !code.isEmpty() && validate(code) == null) {
                        CODES.put(stationId, code);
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
        final Map<String, String> sorted = new TreeMap<>();
        CODES.forEach((stationId, code) -> sorted.put(String.format("%016X", stationId), code));
        final JsonObject root = new JsonObject();
        sorted.forEach(root::addProperty);
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.write(CONFIG_PATH, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }
}
