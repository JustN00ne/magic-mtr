package org.justnoone.jme.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.config.MagicConfigPaths;
import org.justnoone.jme.util.RouteTypeKeys;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Car stop markers: boards next to a platform that say where trains of a given length stop. A marker has a
 * {@link Rule} (car counts such as {@code 4}, {@code 4-8} or {@code 10/12}, a train length such as {@code 130m}, a number
 * of coupled TGV sets such as {@code TGV2}, or {@code S} for every train) and is linked to the closest MTR platform, at
 * its own place along that platform. A train stops with its front at the marker that suits it (see
 * {@link #find(long, Train)}); the {@code S} marker is for every train that no other marker of the platform suits. Two
 * markers of one platform never match the same train the same way (and a platform has at most one {@code S} marker).
 * <p>
 * Stored in {@code config/MAGIC/configs/car_stop_markers.json} on the server and pushed to clients with the route state
 * snapshot.
 * <p>
 * A marker has a {@link Style}: British, French and German boards apply to every train (French TGV boards only to TGVs,
 * French car count boards only to other trains, see {@link Train#isTgv}). Dutch boards apply to the MAGIC route types
 * chosen for each marker (by default Intercity for the blue board; Regional Rail, Metro and Commuter Rail for the white
 * one), so an IC {@code 8} and a Sprinter {@code 8} can be on the same platform, and a blue board can also serve a metro.
 * Rules only conflict between markers that apply to some same route type. A Dutch board shows a single number (or none,
 * for every train); a train with no board of its own stops at the next higher number. A Dutch marker can also count
 * trains by length, as in the Netherlands, where the figures count cars of the shortest train of the kind: with a
 * reference car length, a train counts as its length divided by it, rounded up (see {@link Marker#countCars}).
 * <p>
 * A marker stays in effect while its chunk is unloaded (trains run everywhere); it is removed when its block
 * is broken.
 */
public final class CarStopMarkerRegistry {

    public static final int MAX_CARS = 64;
    /**
     * Longest train length a German length plate can show, in metres (blocks).
     */
    public static final int MAX_LENGTH = 2000;
    /**
     * Most coupled sets a French TGV board can show.
     */
    public static final int MAX_TGV_SETS = 4;
    /**
     * A train counts as no longer than a German length plate up to this much over it (rounding of car lengths).
     */
    private static final double LENGTH_TOLERANCE = 0.5;
    /**
     * Length of one TGV set (two power cars and eight trailers, about 200 m), to count coupled sets by length.
     */
    private static final double TGV_SET_LENGTH = 200;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path configPath() {
        // Resolved when first needed, so the matching rules can run without Minecraft (unit tests).
        return MagicConfigPaths.resolveConfigFile("car_stop_markers.json");
    }

    private static final Map<String, Marker> MARKERS = new ConcurrentHashMap<>();
    private static volatile Map<Long, List<Marker>> byPlatform = Collections.emptyMap();
    private static volatile boolean loaded;
    private static volatile boolean persistenceEnabled = true;
    private static volatile int revision;

    private CarStopMarkerRegistry() {
    }

    @Nullable
    public static Marker get(String dimension, long x, long y, long z) {
        ensureLoaded();
        return MARKERS.get(key(dimension, x, y, z));
    }

    /**
     * The markers of a platform.
     */
    public static List<Marker> getForPlatform(long platformId) {
        ensureLoaded();
        final List<Marker> markers = byPlatform.get(platformId);
        return markers == null ? Collections.emptyList() : markers;
    }

    public static boolean hasMarkers(long platformId) {
        ensureLoaded();
        return byPlatform.containsKey(platformId);
    }

    /**
     * The marker a train stops at on the platform, of the markers that apply to it (Dutch markers: its route type; French
     * TGV boards: TGVs only; French car count boards: other trains only), by priority:
     * <ol>
     * <li>a French TGV board for its number of coupled sets;</li>
     * <li>a marker whose car counts include the train's;</li>
     * <li>German boards (Ne 5, as in the Signalbuch): the first board the train reaches whose length plate is equal to
     * or longer than the train, and at the latest the board without a plate;</li>
     * <li>a Dutch board: the next higher number, as in the Netherlands;</li>
     * <li>the platform's {@code S} marker (British {@code S}, Dutch blank board, French {@code TT}, German H without a
     * plate);</li>
     * </ol>
     * else {@code null}.
     *
     * @param entry where the train comes onto the platform ({@code x, y, z} of that end of the platform's rail), to know
     *              which German board it reaches first; {@code null} takes the shortest plate that fits
     */
    @Nullable
    public static Marker find(long platformId, Train train, @Nullable long[] entry) {
        return find(getForPlatform(platformId), train, entry);
    }

    /**
     * {@link #find(long, Train, long[])} among the given markers (of one platform).
     */
    @Nullable
    public static Marker find(List<Marker> markers, Train train, @Nullable long[] entry) {
        Marker tgv = null;
        Marker cars = null;
        Marker length = null;
        Marker higher = null;
        Marker fallback = null;
        Marker germanPlain = null;
        int higherCount = Integer.MAX_VALUE;
        double firstLength = Double.MAX_VALUE;
        for (final Marker marker : markers) {
            if (marker.style.isDutch() && !marker.appliesTo(train.getRouteTypeKey())) {
                continue;
            }
            final Rule rule = marker.rule;
            switch (rule.kind) {
                case ALL:
                    if (marker.style == Style.DE) {
                        germanPlain = marker;
                    }
                    fallback = marker;
                    break;
                case TGV:
                    if (train.isTgv() && rule.min == train.getTgvSets()) {
                        tgv = marker;
                    }
                    break;
                case LENGTH:
                    if (train.length <= rule.min + LENGTH_TOLERANCE) {
                        final double order = entry == null ? rule.min : marker.fractionFromEntry(entry[0], entry[1], entry[2]);
                        if (order < firstLength) {
                            length = marker;
                            firstLength = order;
                        }
                    }
                    break;
                default:
                    if (marker.style == Style.FR && train.isTgv()) {
                        break;
                    }
                    final int count = marker.countCars(train.carCount, train.length);
                    if (rule.matches(count)) {
                        cars = marker;
                    } else if (marker.style.isDutch() && rule.min > count && rule.min < higherCount) {
                        higher = marker;
                        higherCount = rule.min;
                    }
                    break;
            }
        }
        // "At the latest at the board without a plate": a plain German board reached before every fitting plate wins.
        if (length != null && germanPlain != null && entry != null && germanPlain.fractionFromEntry(entry[0], entry[1], entry[2]) < firstLength) {
            length = germanPlain;
        }
        return tgv != null ? tgv : cars != null ? cars : length != null ? length : higher != null ? higher : fallback;
    }

    /**
     * {@link #find(long, Train, long[])} without knowing where the train comes in.
     */
    @Nullable
    public static Marker find(long platformId, Train train) {
        return find(platformId, train, null);
    }

    /**
     * {@link #find(long, Train)} for a train that is not a TGV.
     */
    @Nullable
    public static Marker find(long platformId, int carCount, double trainLength, String routeTypeKey) {
        return find(platformId, new Train(carCount, trainLength, () -> routeTypeKey, Collections::emptyList, () -> ""));
    }

    /**
     * Changes every time a marker is set or removed (for client caches).
     */
    public static int getRevision() {
        return revision;
    }

    /**
     * Sets a marker, replacing the one at its place.
     *
     * @return {@code null} on success, otherwise why it was rejected (nothing is changed then)
     */
    @Nullable
    public static synchronized String set(Marker marker) {
        ensureLoaded();
        final String ruleError = marker.style.checkRule(marker.rule);
        if (ruleError != null) {
            return ruleError;
        }
        final String error = findConflict(marker);
        if (error != null) {
            return error;
        }
        MARKERS.put(marker.key(), marker);
        reindex();
        save();
        return null;
    }

    /**
     * @return why the marker's rule overlaps another marker of its platform, or {@code null}
     */
    @Nullable
    public static String findConflict(Marker marker) {
        for (final Marker other : getForPlatform(marker.platformId)) {
            if (other.key().equals(marker.key()) || !marker.overlaps(other)) {
                continue;
            }
            if (marker.rule.isS() && other.rule.isS()) {
                return "This platform already has " + other.describe() + " (at " + other.x + ", " + other.y + ", " + other.z + ")";
            }
            if (marker.rule.overlaps(other.rule)) {
                return "Overlaps " + other.describe() + " of this platform (at " + other.x + ", " + other.y + ", " + other.z + ")";
            }
        }
        return null;
    }

    public static synchronized void remove(String dimension, long x, long y, long z) {
        ensureLoaded();
        if (MARKERS.remove(key(dimension, x, y, z)) != null) {
            reindex();
            save();
        }
    }

    public static synchronized List<Marker> getSnapshot() {
        ensureLoaded();
        return new ArrayList<>(MARKERS.values());
    }

    /**
     * Replaces the markers with the server's (client side, multiplayer).
     */
    public static synchronized void applySyncedSnapshot(List<Marker> snapshot) {
        loaded = true;
        MARKERS.clear();
        if (snapshot != null) {
            snapshot.forEach(marker -> MARKERS.put(marker.key(), marker));
        }
        reindex();
        save();
    }

    public static void setPersistenceEnabled(boolean enabled) {
        persistenceEnabled = enabled;
    }

    public static synchronized void reloadFromDisk() {
        loaded = true;
        load();
        reindex();
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (CarStopMarkerRegistry.class) {
            if (!loaded) {
                load();
                reindex();
                loaded = true;
            }
        }
    }

    private static void reindex() {
        final Map<Long, List<Marker>> index = new HashMap<>();
        MARKERS.values().forEach(marker -> index.computeIfAbsent(marker.platformId, ignored -> new ArrayList<>()).add(marker));
        byPlatform = index;
        revision++;
    }

    private static String key(String dimension, long x, long y, long z) {
        return dimension + "|" + x + "|" + y + "|" + z;
    }

    private static void load() {
        MARKERS.clear();
        if (!Files.exists(configPath())) {
            return;
        }
        try {
            final JsonElement element = new JsonParser().parse(new String(Files.readAllBytes(configPath()), StandardCharsets.UTF_8));
            if (!element.isJsonObject() || !element.getAsJsonObject().has("markers")) {
                return;
            }
            for (final JsonElement markerElement : element.getAsJsonObject().getAsJsonArray("markers")) {
                try {
                    final JsonObject object = markerElement.getAsJsonObject();
                    final Rule rule = Rule.parse(object.get("rule").getAsString(), new String[1]);
                    if (rule == null) {
                        continue;
                    }
                    final Marker marker = new Marker(
                            object.get("dimension").getAsString(),
                            object.get("x").getAsLong(), object.get("y").getAsLong(), object.get("z").getAsLong(),
                            rule,
                            Long.parseUnsignedLong(object.get("platform").getAsString(), 16),
                            object.get("fraction").getAsDouble(),
                            object.get("fromX").getAsLong(), object.get("fromY").getAsLong(), object.get("fromZ").getAsLong(),
                            Style.fromId(object.has("style") ? object.get("style").getAsString() : null),
                            readRouteTypes(object),
                            object.has("carLength") ? object.get("carLength").getAsDouble() : 0
                    );
                    MARKERS.put(marker.key(), marker);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Nullable
    private static Set<String> readRouteTypes(JsonObject object) {
        if (!object.has("routeTypes") || !object.get("routeTypes").isJsonArray()) {
            return null;
        }
        final Set<String> routeTypes = new TreeSet<>();
        object.getAsJsonArray("routeTypes").forEach(element -> routeTypes.add(element.getAsString()));
        return routeTypes;
    }

    private static void save() {
        if (!persistenceEnabled) {
            return;
        }
        final JsonArray markers = new JsonArray();
        MARKERS.values().stream().sorted((a, b) -> a.key().compareTo(b.key())).forEach(marker -> {
            final JsonObject object = new JsonObject();
            object.addProperty("dimension", marker.dimension);
            object.addProperty("x", marker.x);
            object.addProperty("y", marker.y);
            object.addProperty("z", marker.z);
            object.addProperty("rule", marker.rule.toString());
            object.addProperty("style", marker.style.id);
            if (marker.style.isDutch()) {
                final JsonArray routeTypes = new JsonArray();
                marker.routeTypes.forEach(routeTypes::add);
                object.add("routeTypes", routeTypes);
                if (marker.carLength > 0) {
                    object.addProperty("carLength", marker.carLength);
                }
            }
            object.addProperty("platform", String.format("%016X", marker.platformId));
            object.addProperty("fraction", marker.fraction);
            object.addProperty("fromX", marker.fromX);
            object.addProperty("fromY", marker.fromY);
            object.addProperty("fromZ", marker.fromZ);
            markers.add(object);
        });
        final JsonObject root = new JsonObject();
        root.add("markers", markers);
        try {
            Files.createDirectories(configPath().getParent());
            Files.write(configPath(), GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    /**
     * What a marker says: car counts ({@code 4}, a range {@code 4-8}, a list {@code 10/12}, or both {@code 2/4-6}), a train
     * length ({@code 130m}: German plates, for trains up to that long), a number of coupled TGV sets ({@code TGV2}), or
     * {@code S} (also written {@code TT}): every train no other marker suits.
     */
    public static final class Rule {

        public enum Kind {ALL, CARS, LENGTH, TGV}

        public final Kind kind;
        /**
         * Car counts: the smallest and the largest; length: the metres; TGV: the number of sets (in both).
         */
        public final int min;
        public final int max;
        /**
         * Car counts: bit {@code n - 1} for each count {@code n}.
         */
        private final long counts;
        private final String text;

        private Rule(Kind kind, int min, int max, long counts, String text) {
            this.kind = kind;
            this.min = min;
            this.max = max;
            this.counts = counts;
            this.text = text;
        }

        public static Rule s() {
            return new Rule(Kind.ALL, 0, 0, 0, "S");
        }

        public static Rule range(int min, int max) {
            long counts = 0;
            for (int i = min; i <= max; i++) {
                counts |= 1L << (i - 1);
            }
            return new Rule(Kind.CARS, min, max, counts, min == max ? Integer.toString(min) : min + "-" + max);
        }

        public static Rule length(int metres) {
            return new Rule(Kind.LENGTH, metres, metres, 0, metres + "m");
        }

        public static Rule tgv(int sets) {
            return new Rule(Kind.TGV, sets, sets, 0, "TGV" + sets);
        }

        public boolean isS() {
            return kind == Kind.ALL;
        }

        /**
         * Whether this is a single car count (the only car rule of Dutch boards).
         */
        public boolean isSingleCount() {
            return kind == Kind.CARS && min == max;
        }

        /**
         * Whether this is car counts without ranges (French boards).
         */
        public boolean isCountList() {
            return kind == Kind.CARS && !text.contains("-");
        }

        public boolean matches(int carCount) {
            return kind == Kind.CARS && carCount >= 1 && carCount <= MAX_CARS && (counts & (1L << (carCount - 1))) != 0;
        }

        /**
         * The parts of a car count rule as written ({@code 10/12} gives {@code 10} and {@code 12}); otherwise the rule.
         */
        public String[] getParts() {
            return kind == Kind.CARS ? text.split("/") : new String[]{text};
        }

        /**
         * Whether some train is matched by both rules in the same way (so two markers for the same trains cannot have
         * both). Rules of different kinds never overlap: the train takes the one {@link #find(long, Train)} prefers.
         */
        public boolean overlaps(Rule other) {
            if (kind != other.kind) {
                return false;
            }
            switch (kind) {
                case ALL:
                    return true;
                case CARS:
                    return (counts & other.counts) != 0;
                default:
                    return min == other.min;
            }
        }

        /**
         * @param error set to why the text is not a rule
         * @return the rule of {@code "4"}, {@code "4-8"}, {@code "10/12"}, {@code "130m"}, {@code "TGV2"} or {@code "S"}
         * (also {@code "TT"}), or {@code null}
         */
        @Nullable
        public static Rule parse(String text, String[] error) {
            final String trimmed = text == null ? "" : text.trim().toUpperCase(Locale.ROOT).replace(" ", "");
            if (trimmed.equals("S") || trimmed.equals("TT")) {
                return s();
            }
            if (trimmed.isEmpty()) {
                error[0] = "Enter a car count (4), a range (4-8) or S";
                return null;
            }
            try {
                if (trimmed.startsWith("TGV")) {
                    final int sets = Integer.parseInt(trimmed.substring(3));
                    if (sets < 1 || sets > MAX_TGV_SETS) {
                        error[0] = "TGV boards are for 1 to " + MAX_TGV_SETS + " coupled sets";
                        return null;
                    }
                    return tgv(sets);
                }
                if (trimmed.endsWith("M")) {
                    final int metres = Integer.parseInt(trimmed.substring(0, trimmed.length() - 1));
                    if (metres < 1 || metres > MAX_LENGTH) {
                        error[0] = "Lengths go from 1 to " + MAX_LENGTH + " m";
                        return null;
                    }
                    return length(metres);
                }
                long counts = 0;
                int min = Integer.MAX_VALUE;
                int max = 0;
                final List<String> parts = new ArrayList<>();
                for (final String part : trimmed.split("/", -1)) {
                    final String[] bounds = part.split("-", -1);
                    if (bounds.length > 2) {
                        error[0] = "Use a car count (4), a range (4-8) or S";
                        return null;
                    }
                    final int from = Integer.parseInt(bounds[0]);
                    final int to = bounds.length == 2 ? Integer.parseInt(bounds[1]) : from;
                    if (from < 1 || to > MAX_CARS) {
                        error[0] = "Car counts go from 1 to " + MAX_CARS;
                        return null;
                    }
                    if (from > to) {
                        error[0] = "The range must go from the smaller count to the larger one";
                        return null;
                    }
                    for (int i = from; i <= to; i++) {
                        counts |= 1L << (i - 1);
                    }
                    min = Math.min(min, from);
                    max = Math.max(max, to);
                    parts.add(from == to ? Integer.toString(from) : from + "-" + to);
                }
                return new Rule(Kind.CARS, min, max, counts, String.join("/", parts));
            } catch (NumberFormatException exception) {
                error[0] = "\"" + text.trim() + "\" is not a car count, a range or S";
                return null;
            }
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * The kind of board, which also says which trains the marker applies to.
     */
    public enum Style {
        /**
         * British Rail: a black board; every train.
         */
        UK("uk", "car stop marker"),
        /**
         * Dutch Intercity: a blue diamond; by default for trains on Intercity routes.
         */
        NL_INTERCITY("nl_ic", "Intercity marker"),
        /**
         * Dutch Sprinter: a white diamond; by default for trains on Regional Rail, Metro and Commuter Rail routes.
         */
        NL_SPRINTER("nl_sprinter", "Sprinter marker"),
        /**
         * French stopping board: white on a black square. {@code TT} (tête de train) for every train, car counts
         * ({@code 3 V}, {@code 10/12 V}) for trains that are not TGVs, or {@code TGV} and the number of coupled sets, for
         * TGVs only.
         */
        FR("fr", "French stopping board"),
        /**
         * German Ne 5 stop board (Haltetafel): a black H on a white board with a black border, or a white H on black, with
         * a plate below giving a train length ({@code 130 m}); without a plate, for every train (see {@link #find}).
         */
        DE("de", "German stop board");

        public final String id;
        public final String label;

        Style(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static Style fromId(@Nullable String id) {
            for (final Style style : values()) {
                if (style.id.equals(id)) {
                    return style;
                }
            }
            return UK;
        }

        /**
         * The route types ({@link RouteTypeKeys}) a new marker of this style applies to; empty for markers that apply to
         * every train.
         */
        public Set<String> defaultRouteTypes() {
            final Set<String> routeTypes = new TreeSet<>();
            if (this == NL_INTERCITY) {
                routeTypes.add(RouteTypeKeys.TRAIN_INTERCITY);
            } else if (this == NL_SPRINTER) {
                routeTypes.add(RouteTypeKeys.TRAIN_REGIONAL);
                routeTypes.add(RouteTypeKeys.TRAIN_METRO);
                routeTypes.add(RouteTypeKeys.TRAIN_SBAHN);
            }
            return routeTypes;
        }

        public boolean isDutch() {
            return this == NL_INTERCITY || this == NL_SPRINTER;
        }

        /**
         * @return why boards of this style cannot show the rule, or {@code null}
         */
        @Nullable
        public String checkRule(Rule rule) {
            switch (rule.kind) {
                case ALL:
                    return null;
                case TGV:
                    return this == FR ? null : "Only French boards are for TGVs";
                case LENGTH:
                    return this == DE ? null : "Only German boards give a train length";
                default:
                    if (isDutch() && !rule.isSingleCount()) {
                        return "A Dutch board shows one number (or none, for every train)";
                    }
                    if (this == FR && !rule.isCountList()) {
                        return "A French board lists car counts (eg 10/12), not ranges";
                    }
                    if (this == DE) {
                        return "A German plate shows a train length (eg 130 m)";
                    }
                    return null;
            }
        }
    }

    public static final class Marker {

        public final String dimension;
        public final long x;
        public final long y;
        public final long z;
        public final Rule rule;
        public final long platformId;
        /**
         * Where the marker is along its platform: 0 at {@code from} (one end of the platform), 1 at the other end.
         */
        public final double fraction;
        public final long fromX;
        public final long fromY;
        public final long fromZ;
        public final Style style;
        /**
         * Dutch markers: the route types ({@link RouteTypeKeys}) the marker applies to. Empty for other markers, which
         * apply to every train.
         */
        public final Set<String> routeTypes;
        /**
         * Dutch markers: the reference car length in blocks (a car of the shortest train of the kind); trains count as
         * their length divided by it, rounded up. 0 counts the train's own cars.
         */
        public final double carLength;

        public Marker(String dimension, long x, long y, long z, Rule rule, long platformId, double fraction, long fromX, long fromY, long fromZ, Style style) {
            this(dimension, x, y, z, rule, platformId, fraction, fromX, fromY, fromZ, style, null, 0);
        }

        /**
         * @param routeTypes {@code null} for the style's default route types
         */
        public Marker(String dimension, long x, long y, long z, Rule rule, long platformId, double fraction, long fromX, long fromY, long fromZ, Style style, @Nullable Set<String> routeTypes, double carLength) {
            final Style markerStyle = style == null ? Style.UK : style;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            // Dutch boards show a single number: a range saved by an earlier version (eg 4-8) becomes its largest count,
            // which, with trains stopping at the next higher number, still serves the shorter trains.
            this.rule = markerStyle.isDutch() && rule.kind == Rule.Kind.CARS && !rule.isSingleCount() ? Rule.range(rule.max, rule.max) : rule;
            this.platformId = platformId;
            this.fraction = Math.max(0, Math.min(1, fraction));
            this.fromX = fromX;
            this.fromY = fromY;
            this.fromZ = fromZ;
            this.style = markerStyle;
            if (!this.style.isDutch()) {
                this.routeTypes = Collections.emptySet();
                this.carLength = 0;
            } else {
                final Set<String> types = new TreeSet<>();
                if (routeTypes == null) {
                    types.addAll(this.style.defaultRouteTypes());
                } else {
                    routeTypes.forEach(type -> {
                        final String normalized = RouteTypeKeys.normalizeTrainType(type);
                        if (!normalized.isEmpty()) {
                            types.add(normalized);
                        }
                    });
                }
                this.routeTypes = Collections.unmodifiableSet(types);
                this.carLength = Double.isFinite(carLength) && carLength > 0 ? carLength : 0;
            }
        }

        /**
         * This marker with other route types and reference car length (Dutch markers).
         */
        public Marker withOptions(@Nullable Set<String> routeTypes, double carLength) {
            return new Marker(dimension, x, y, z, rule, platformId, fraction, fromX, fromY, fromZ, style, routeTypes, carLength);
        }

        public boolean appliesTo(String routeTypeKey) {
            return !style.isDutch() || routeTypes.contains(routeTypeKey);
        }

        /**
         * Whether some train is served by both markers (so their rules must not overlap): Dutch markers that share no route
         * type never serve the same train.
         */
        public boolean overlaps(Marker other) {
            if (!style.isDutch() || !other.style.isDutch()) {
                return true;
            }
            for (final String routeType : routeTypes) {
                if (other.routeTypes.contains(routeType)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * The number of cars this marker counts a train as: its own cars, or with a reference car length, its length
         * divided by that, rounded up (with a little tolerance, so a train of exactly 4 reference cars counts as 4).
         */
        public int countCars(int carCount, double trainLength) {
            if (carLength <= 0 || !(trainLength > 0)) {
                return carCount;
            }
            return Math.max(1, (int) Math.ceil(trainLength / carLength - 0.05));
        }

        /**
         * For messages: "the S Sprinter marker", "the 4-8 car stop marker".
         */
        public String describe() {
            return "the " + rule + " " + style.label;
        }

        public String key() {
            return CarStopMarkerRegistry.key(dimension, x, y, z);
        }

        /**
         * Where the marker is along the platform, from 0 at the end where a train comes in (at {@code entryX/Y/Z}).
         */
        public double fractionFromEntry(long entryX, long entryY, long entryZ) {
            return entryX == fromX && entryY == fromY && entryZ == fromZ ? fraction : 1 - fraction;
        }
    }

    /**
     * What markers need to know about a train. The route type, the cars' vehicle IDs and the route name are only asked
     * for when a marker needs them.
     */
    public static final class Train {

        public final int carCount;
        /**
         * In blocks (metres).
         */
        public final double length;
        private final Supplier<String> routeTypeKey;
        private final Supplier<List<String>> vehicleIds;
        private final Supplier<String> routeName;
        private String cachedRouteTypeKey;
        private int tgvSets = -1;

        /**
         * @param routeTypeKey the MAGIC route type of the train's route ({@link RouteTypeKeys}, eg {@code train_intercity})
         * @param vehicleIds   the MTR vehicle IDs of the train's cars, front first
         * @param routeName    the name of the train's route
         */
        public Train(int carCount, double length, Supplier<String> routeTypeKey, Supplier<List<String>> vehicleIds, Supplier<String> routeName) {
            this.carCount = carCount;
            this.length = Double.isFinite(length) ? Math.max(0, length) : 0;
            this.routeTypeKey = routeTypeKey;
            this.vehicleIds = vehicleIds;
            this.routeName = routeName;
        }

        public String getRouteTypeKey() {
            if (cachedRouteTypeKey == null) {
                final String key = routeTypeKey.get();
                cachedRouteTypeKey = key == null ? "" : key;
            }
            return cachedRouteTypeKey;
        }

        /**
         * Whether the train is a TGV: one of its cars' vehicle IDs, or its route's name, says {@code TGV}.
         */
        public boolean isTgv() {
            return getTgvSets() > 0;
        }

        /**
         * The number of coupled TGV sets, or 0 if the train is not a TGV.
         */
        public int getTgvSets() {
            if (tgvSets < 0) {
                final List<String> ids = vehicleIds.get();
                tgvSets = isTgv(ids, routeName.get()) ? countSets(ids, length) : 0;
            }
            return tgvSets;
        }

        public static boolean isTgv(@Nullable List<String> vehicleIds, @Nullable String routeName) {
            if (vehicleIds != null) {
                for (final String id : vehicleIds) {
                    if (id != null && id.toLowerCase(Locale.ROOT).contains("tgv")) {
                        return true;
                    }
                }
            }
            return routeName != null && routeName.toLowerCase(Locale.ROOT).contains("tgv");
        }

        /**
         * The number of coupled sets of a train (1 to {@link #MAX_TGV_SETS}). Each set starts with the same power car as
         * the front of the train, and also ends with it (turned round) when both ends of the train are that vehicle. When
         * the cars do not tell (every car has the same vehicle ID), one set per 200 blocks of length.
         */
        public static int countSets(@Nullable List<String> vehicleIds, double length) {
            int sets = 0;
            if (vehicleIds != null && vehicleIds.size() > 1) {
                final String front = vehicleIds.get(0);
                int frontCars = 0;
                for (final String id : vehicleIds) {
                    if (front != null && front.equals(id)) {
                        frontCars++;
                    }
                }
                final boolean sameEnds = front != null && front.equals(vehicleIds.get(vehicleIds.size() - 1));
                if (frontCars < vehicleIds.size() && (!sameEnds || frontCars % 2 == 0)) {
                    sets = sameEnds ? frontCars / 2 : frontCars;
                }
            }
            if (sets <= 0) {
                sets = (int) Math.round(length / TGV_SET_LENGTH);
            }
            return Math.max(1, Math.min(MAX_TGV_SETS, sets));
        }
    }
}
