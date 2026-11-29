package org.justnoone.jme.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.config.MagicConfigPaths;
import org.mtr.core.data.PathData;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PlatformStopPositionRegistry {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = MagicConfigPaths.resolveConfigFile("platform_stop_positions.json", "jme_platform_stop_positions.json");
    private static final Map<Long, StopPosition> STOP_POSITION_BY_PLATFORM = new ConcurrentHashMap<>();
    /**
     * Where the front of a train stops with {@link StopPosition#CUSTOM}: 0 at the end of the platform where trains come
     * in, 1 at the end where they leave.
     */
    private static final Map<Long, Double> CUSTOM_FRACTION_BY_PLATFORM = new ConcurrentHashMap<>();
    private static volatile boolean loaded;
    private static volatile boolean persistenceEnabled = true;

    private PlatformStopPositionRegistry() {
    }

    public static StopPosition get(long platformId) {
        ensureLoaded();
        return STOP_POSITION_BY_PLATFORM.getOrDefault(platformId, StopPosition.END);
    }

    public static synchronized void set(long platformId, StopPosition stopPosition) {
        ensureLoaded();
        if (platformId == 0) {
            return;
        }

        final StopPosition sanitized = stopPosition == null || stopPosition == StopPosition.CUSTOM ? StopPosition.END : stopPosition;
        CUSTOM_FRACTION_BY_PLATFORM.remove(platformId);
        if (sanitized == StopPosition.END) {
            STOP_POSITION_BY_PLATFORM.remove(platformId);
        } else {
            STOP_POSITION_BY_PLATFORM.put(platformId, sanitized);
        }
        save();
    }

    /**
     * Trains stop with their front at {@code fraction} of the platform (0: the end where they come in, 1: the end where
     * they leave), or as close to it as the whole train still fits on the platform.
     */
    public static synchronized void setCustom(long platformId, double fraction) {
        ensureLoaded();
        if (platformId == 0 || !Double.isFinite(fraction)) {
            return;
        }
        final double clamped = Math.round(Math.max(0, Math.min(1, fraction)) * 1000) / 1000D;
        if (clamped >= 1) {
            set(platformId, StopPosition.END);
            return;
        }
        STOP_POSITION_BY_PLATFORM.put(platformId, StopPosition.CUSTOM);
        CUSTOM_FRACTION_BY_PLATFORM.put(platformId, clamped);
        save();
    }

    /**
     * @return where the front of a train stops, from 0 (the end of the platform where trains come in) to 1 (the end
     * where they leave), for a train and a platform of the given lengths (in blocks); the same as the trains do
     */
    public static double getFrontFraction(long platformId, double platformLength, double trainLength) {
        final StopPosition stopPosition = get(platformId);
        final double length = Math.max(1e-3, platformLength);
        final double train = Math.max(0, Math.min(length, trainLength));
        final double wanted;
        switch (stopPosition) {
            case START:
                wanted = train;
                break;
            case MIDDLE:
                wanted = (length + train) * 0.5;
                break;
            case CUSTOM:
                wanted = getCustomFraction(platformId) * length;
                break;
            case END:
            default:
                wanted = length;
                break;
        }
        return Math.max(train, Math.min(length, wanted)) / length;
    }

    /**
     * @return the fraction of a {@link StopPosition#CUSTOM} stop position (1 if there is none)
     */
    public static double getCustomFraction(long platformId) {
        ensureLoaded();
        return CUSTOM_FRACTION_BY_PLATFORM.getOrDefault(platformId, 1D);
    }

    public static synchronized StopPosition cycle(long platformId) {
        final StopPosition next = get(platformId).next();
        set(platformId, next);
        return next;
    }

    /**
     * Stop positions by platform: {@code "middle"}, {@code "start"}, or the fraction of a custom position as text.
     */
    public static synchronized Map<Long, String> getSnapshot() {
        ensureLoaded();
        final Map<Long, String> snapshot = new java.util.HashMap<>();
        STOP_POSITION_BY_PLATFORM.forEach((platformId, stopPosition) -> snapshot.put(platformId, serialize(platformId, stopPosition)));
        return snapshot;
    }

    /**
     * Replaces the stop positions with the server's (client side, multiplayer).
     */
    public static synchronized void applySyncedSnapshot(Map<Long, String> snapshot) {
        loaded = true;
        STOP_POSITION_BY_PLATFORM.clear();
        CUSTOM_FRACTION_BY_PLATFORM.clear();
        if (snapshot != null) {
            snapshot.forEach(PlatformStopPositionRegistry::putSerialized);
        }
        save();
    }

    public static void setPersistenceEnabled(boolean enabled) {
        persistenceEnabled = enabled;
    }

    private static String serialize(long platformId, StopPosition stopPosition) {
        return stopPosition == StopPosition.CUSTOM ? Double.toString(CUSTOM_FRACTION_BY_PLATFORM.getOrDefault(platformId, 1D)) : stopPosition.serializedId;
    }

    private static void putSerialized(long platformId, String value) {
        if (platformId == 0 || value == null) {
            return;
        }
        try {
            final double fraction = Double.parseDouble(value.trim());
            if (Double.isFinite(fraction) && fraction >= 0 && fraction < 1) {
                STOP_POSITION_BY_PLATFORM.put(platformId, StopPosition.CUSTOM);
                CUSTOM_FRACTION_BY_PLATFORM.put(platformId, fraction);
            }
            return;
        } catch (NumberFormatException ignored) {
        }
        final StopPosition stopPosition = StopPosition.fromString(value);
        if (stopPosition != StopPosition.END && stopPosition != StopPosition.CUSTOM) {
            STOP_POSITION_BY_PLATFORM.put(platformId, stopPosition);
        }
    }

    /**
     * Whether trains may stop somewhere else than at the end of the platform: it has a stop position or car stop
     * markers.
     */
    public static boolean isAdjusted(long platformId) {
        return get(platformId) != StopPosition.END || CarStopMarkerRegistry.hasMarkers(platformId);
    }

    /**
     * Where a train of {@code carCount} cars stops: at the car stop marker of the platform that matches its car count
     * ({@link CarStopMarkerRegistry}), else at the platform's stop position.
     *
     * @param train what the markers need to know about the train (its route type for Dutch markers, its cars and route
     *              name for French TGV boards); only asked for when the platform has car stop markers
     */
    public static double adjustStoppingPoint(PathData pathData, double defaultStoppingPoint, double trainLengthBlocks, int carCount, java.util.function.Supplier<CarStopMarkerRegistry.Train> train) {
        if (pathData != null && carCount > 0 && CarStopMarkerRegistry.hasMarkers(pathData.getSavedRailBaseId())) {
            // The end of the platform rail the train comes in at (getOrderedPosition1/2 are sorted, reversePositions says the
            // train runs from 2 to 1).
            final org.mtr.core.data.Position entry = pathData.reversePositions ? pathData.getOrderedPosition2() : pathData.getOrderedPosition1();
            final CarStopMarkerRegistry.Marker marker = CarStopMarkerRegistry.find(pathData.getSavedRailBaseId(), train.get(), new long[]{entry.getX(), entry.getY(), entry.getZ()});
            if (marker != null) {
                final double start = pathData.getStartDistance();
                final double end = pathData.getEndDistance();
                final double wanted = start + marker.fractionFromEntry(entry.getX(), entry.getY(), entry.getZ()) * Math.max(0, end - start);
                return Math.max(start, Math.min(end, wanted));
            }
        }
        return adjustStoppingPoint(pathData, defaultStoppingPoint, trainLengthBlocks);
    }

    public static double adjustStoppingPoint(PathData pathData, double defaultStoppingPoint, double trainLengthBlocks) {
        if (pathData == null) {
            return defaultStoppingPoint;
        }

        final StopPosition stopPosition = get(pathData.getSavedRailBaseId());
        if (stopPosition == StopPosition.END) {
            return defaultStoppingPoint;
        }

        final double start = pathData.getStartDistance();
        final double end = pathData.getEndDistance();
        final double platformLength = Math.max(0D, end - start);
        final double trainLength = Math.max(0D, trainLengthBlocks);
        final double wanted;
        if (stopPosition == StopPosition.START) {
            wanted = start + trainLength;
        } else if (stopPosition == StopPosition.CUSTOM) {
            // Keep the whole train on the platform where it fits.
            wanted = start + Math.max(Math.min(trainLength, platformLength), getCustomFraction(pathData.getSavedRailBaseId()) * platformLength);
        } else {
            wanted = start + (platformLength + trainLength) * 0.5D;
        }

        return Math.max(start, Math.min(end, wanted));
    }

    public static synchronized void reloadFromDisk() {
        loaded = true;
        load();
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (PlatformStopPositionRegistry.class) {
            if (!loaded) {
                load();
                loaded = true;
            }
        }
    }

    private static void load() {
        STOP_POSITION_BY_PLATFORM.clear();
        CUSTOM_FRACTION_BY_PLATFORM.clear();
        if (!Files.exists(CONFIG_PATH)) {
            return;
        }

        try {
            final JsonObject root = new JsonParser().parse(new String(Files.readAllBytes(CONFIG_PATH), StandardCharsets.UTF_8)).getAsJsonObject();
            for (final Map.Entry<String, JsonElement> entry : root.entrySet()) {
                try {
                    // "middle" / "start", or a number: the fraction of a custom stop position.
                    putSerialized(Long.parseUnsignedLong(entry.getKey(), 16), entry.getValue().getAsString());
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
        try {
            final JsonObject root = new JsonObject();
            STOP_POSITION_BY_PLATFORM.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> {
                        final String key = String.format("%016X", entry.getKey());
                        if (entry.getValue() == StopPosition.CUSTOM) {
                            root.addProperty(key, getCustomFraction(entry.getKey()));
                        } else {
                            root.addProperty(key, entry.getValue().serializedId);
                        }
                    });
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.write(CONFIG_PATH, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    public enum StopPosition {
        END("end", "End"),
        MIDDLE("middle", "Middle"),
        START("start", "Start"),
        /**
         * The front of the train stops where the platform screen's stop line was put ({@link #setCustom}).
         */
        CUSTOM("custom", "Custom");

        private final String serializedId;
        private final String displayName;

        StopPosition(String serializedId, String displayName) {
            this.serializedId = serializedId;
            this.displayName = displayName;
        }

        public String getSerializedId() {
            return serializedId;
        }

        public String getDisplayName() {
            return displayName;
        }

        private StopPosition next() {
            switch (this) {
                case END:
                    return MIDDLE;
                case MIDDLE:
                    return START;
                case START:
                case CUSTOM:
                default:
                    return END;
            }
        }

        public static StopPosition fromString(String value) {
            final String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ENGLISH);
            for (final StopPosition stopPosition : values()) {
                if (stopPosition.serializedId.equals(normalized) || stopPosition.name().toLowerCase(Locale.ENGLISH).equals(normalized)) {
                    return stopPosition;
                }
            }
            return END;
        }
    }
}
