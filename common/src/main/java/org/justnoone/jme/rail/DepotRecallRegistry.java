package org.justnoone.jme.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service hours of depots set to "Repeat Indefinitely", per depot: one or more periods of the day in which its trains
 * loop. The periods are on the depot's clock, or on Minecraft time or real time when set (eg a depot whose trains run
 * on a real-time schedule but stop looping when it gets dark in game). Outside them the depot sends no trains out, and every train on the loop finishes the
 * lap it is on and then returns to its siding (eg a peak-hour service: {@code 06:30-10:00, 16:30-20:00}). See
 * {@link DepotRecall}.
 * <p>
 * Stored in {@code config/MAGIC/configs/depot_service_hours.json} on the server and pushed to clients with the route
 * state snapshot.
 */
public final class DepotRecallRegistry {

    public static final int MINUTES_PER_DAY = 24 * 60;
    public static final int MAX_PERIODS = 12;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = MagicConfigPaths.resolveConfigFile("depot_service_hours.json");

    private static final Map<Long, Settings> ENTRIES = new ConcurrentHashMap<>();
    private static volatile boolean loaded;
    private static volatile boolean persistenceEnabled = true;

    private DepotRecallRegistry() {
    }

    /**
     * @return the depot's service hours, or {@code null} if its trains loop all day
     */
    @Nullable
    public static Settings get(long depotId) {
        ensureLoaded();
        return ENTRIES.isEmpty() ? null : ENTRIES.get(depotId);
    }

    public static boolean isEmpty() {
        ensureLoaded();
        return ENTRIES.isEmpty();
    }

    /**
     * @return {@code null} on success, otherwise why the service hours were rejected (nothing is changed then)
     */
    @Nullable
    public static synchronized String set(long depotId, Settings settings) {
        ensureLoaded();
        if (depotId == 0) {
            return "Unknown depot";
        }
        final String error = settings == null ? "No service hours" : settings.validate();
        if (error != null) {
            return error;
        }
        ENTRIES.put(depotId, settings);
        save();
        return null;
    }

    public static synchronized void remove(long depotId) {
        ensureLoaded();
        if (ENTRIES.remove(depotId) != null) {
            save();
        }
    }

    public static synchronized Map<Long, Settings> getSnapshot() {
        ensureLoaded();
        return new HashMap<>(ENTRIES);
    }

    /**
     * Replaces the settings with the server's (client side, multiplayer).
     */
    public static synchronized void applySyncedSnapshot(Map<Long, Settings> snapshot) {
        loaded = true;
        ENTRIES.clear();
        if (snapshot != null) {
            ENTRIES.putAll(snapshot);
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

    /**
     * @return minutes since midnight of an {@code HH:MM} time, or -1 if it is not one ({@code 24:00} is midnight)
     */
    public static int parseTime(String text) {
        if (text == null) {
            return -1;
        }
        final String[] parts = text.trim().split(":");
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].length() != 2) {
            return -1;
        }
        try {
            final int hours = Integer.parseInt(parts[0]);
            final int minutes = Integer.parseInt(parts[1]);
            if (hours == 24 && minutes == 0) {
                return 0;
            }
            return hours >= 0 && hours < 24 && minutes >= 0 && minutes < 60 ? hours * 60 + minutes : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String formatTime(int minuteOfDay) {
        return String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    /**
     * Parses {@code 06:30-10:00, 16:30-20:00}.
     *
     * @return the service hours, or {@code null} with the reason in {@code error[0]}
     */
    @Nullable
    public static Settings parse(String text, String[] error) {
        final String[] periods = text == null ? new String[0] : text.split("[,;]");
        final int[] starts = new int[periods.length];
        final int[] ends = new int[periods.length];
        int count = 0;
        for (final String period : periods) {
            if (period.trim().isEmpty()) {
                continue;
            }
            final String[] times = period.split("-");
            final int start = times.length == 2 ? parseTime(times[0]) : -1;
            final int end = times.length == 2 ? parseTime(times[1]) : -1;
            if (start < 0 || end < 0) {
                error[0] = "\"" + period.trim() + "\" is not a period like 06:30-10:00";
                return null;
            }
            starts[count] = start;
            ends[count] = end;
            count++;
        }
        final Settings settings = new Settings(java.util.Arrays.copyOf(starts, count), java.util.Arrays.copyOf(ends, count));
        error[0] = settings.validate();
        return error[0] == null ? settings : null;
    }

    private static void ensureLoaded() {
        if (!loaded) {
            synchronized (DepotRecallRegistry.class) {
                if (!loaded) {
                    load();
                    loaded = true;
                }
            }
        }
    }

    private static void load() {
        ENTRIES.clear();
        if (!Files.exists(CONFIG_PATH)) {
            return;
        }
        try {
            final JsonElement element = new JsonParser().parse(new String(Files.readAllBytes(CONFIG_PATH), StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                return;
            }
            element.getAsJsonObject().entrySet().forEach(mapEntry -> {
                try {
                    final long depotId = Long.parseLong(mapEntry.getKey());
                    final JsonArray service = mapEntry.getValue().getAsJsonObject().getAsJsonArray("service");
                    final StringBuilder text = new StringBuilder();
                    service.forEach(period -> text.append(period.getAsString()).append(','));
                    final Settings settings = parse(text.toString(), new String[1]);
                    if (settings != null) {
                        final JsonElement clock = mapEntry.getValue().getAsJsonObject().get("clock");
                        ENTRIES.put(depotId, settings.withClock(clock == null ? Settings.CLOCK_DEPOT : Settings.clockFromId(clock.getAsString())));
                    }
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    private static void save() {
        if (!persistenceEnabled) {
            return;
        }
        final JsonObject root = new JsonObject();
        ENTRIES.forEach((depotId, settings) -> {
            final JsonArray service = new JsonArray();
            for (int i = 0; i < settings.starts.length; i++) {
                service.add(formatTime(settings.starts[i]) + "-" + formatTime(settings.ends[i]));
            }
            final JsonObject object = new JsonObject();
            object.add("service", service);
            if (settings.clock != Settings.CLOCK_DEPOT) {
                object.addProperty("clock", Settings.clockId(settings.clock));
            }
            root.add(Long.toString(depotId), object);
        });
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.write(CONFIG_PATH, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    public static final class Settings {

        /**
         * The periods are on the depot's clock: real time if it uses real time, else Minecraft time.
         */
        public static final int CLOCK_DEPOT = 0;
        public static final int CLOCK_MINECRAFT = 1;
        public static final int CLOCK_REAL = 2;

        /**
         * Minutes since midnight. A period ending at or before its start runs past midnight.
         */
        public final int[] starts;
        public final int[] ends;
        /**
         * Which clock the periods are on: {@link #CLOCK_DEPOT}, {@link #CLOCK_MINECRAFT} or {@link #CLOCK_REAL}.
         */
        public final int clock;

        public Settings(int[] starts, int[] ends) {
            this(starts, ends, CLOCK_DEPOT);
        }

        public Settings(int[] starts, int[] ends, int clock) {
            this.starts = starts;
            this.ends = ends;
            this.clock = clock == CLOCK_MINECRAFT || clock == CLOCK_REAL ? clock : CLOCK_DEPOT;
        }

        public Settings withClock(int newClock) {
            return new Settings(starts, ends, newClock);
        }

        /**
         * @return whether the periods are on real time, for a depot that does ({@code depotUsesRealTime}) or does not
         */
        public boolean usesRealTime(boolean depotUsesRealTime) {
            return clock == CLOCK_REAL || clock == CLOCK_DEPOT && depotUsesRealTime;
        }

        public static String clockId(int clock) {
            return clock == CLOCK_MINECRAFT ? "minecraft" : clock == CLOCK_REAL ? "real" : "depot";
        }

        public static int clockFromId(String id) {
            return "minecraft".equals(id) ? CLOCK_MINECRAFT : "real".equals(id) ? CLOCK_REAL : CLOCK_DEPOT;
        }

        /**
         * @return {@code null} if valid, otherwise why not
         */
        @Nullable
        public String validate() {
            if (starts.length == 0 || starts.length != ends.length) {
                return "Enter at least one period, eg 06:30-10:00";
            }
            if (starts.length > MAX_PERIODS) {
                return "At most " + MAX_PERIODS + " periods";
            }
            for (int i = 0; i < starts.length; i++) {
                if (starts[i] < 0 || starts[i] >= MINUTES_PER_DAY || ends[i] < 0 || ends[i] >= MINUTES_PER_DAY) {
                    return "Times must be between 00:00 and 24:00";
                }
                if (starts[i] == ends[i]) {
                    return "A period must not start and end at the same time";
                }
            }
            return null;
        }

        /**
         * @param timeOfDay time of day in {@code dayLength} units
         * @return how long ago (same units) the last service period ended if the depot is out of service then, else -1
         */
        public long timeSinceServiceEnded(long timeOfDay, long dayLength) {
            long sinceEnd = Long.MAX_VALUE;
            for (int i = 0; i < starts.length; i++) {
                final long start = starts[i] * dayLength / MINUTES_PER_DAY;
                final long end = ends[i] * dayLength / MINUTES_PER_DAY;
                final long length = Math.floorMod(end - start, dayLength);
                if (Math.floorMod(timeOfDay - start, dayLength) < length) {
                    return -1;
                }
                sinceEnd = Math.min(sinceEnd, Math.floorMod(timeOfDay - end, dayLength));
            }
            return sinceEnd;
        }

        public String format() {
            final StringBuilder text = new StringBuilder();
            for (int i = 0; i < starts.length; i++) {
                if (i > 0) {
                    text.append(", ");
                }
                text.append(formatTime(starts[i])).append('-').append(formatTime(ends[i]));
            }
            return text.toString();
        }
    }
}
