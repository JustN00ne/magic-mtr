package org.justnoone.jme.config;

import org.justnoone.jme.Jme;
import org.mtr.core.Main;
import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Rail data that MTR Core does not have, one file per category in {@code config/MAGIC/system/}:
 * {@code electrification.json}, {@code gauge.json}, {@code usage.json}, {@code operator.json}, and any other
 * {@code <category>.json} a server adds. The web map (port 8088) reads speeds, positions, curves and trains from
 * MTR Core and everything else from these files.
 *
 * <pre>{
 *   "default": { "electrified": "no" },
 *   "sections": [
 *     {
 *       "name": "Main line",
 *       "match": { "trackIds": ["..."], "routeIds": ["..."], "area": { "x1": -500, "z1": -500, "x2": 500, "z2": 500 } },
 *       "values": { "electrified": "contact_line", "voltage": 25000, "frequency": 50 }
 *     }
 *   ]
 * }</pre>
 *
 * A rail takes the {@code values} of the first section of each file that matches it (by track ID, then route, then
 * area), or the file's {@code default}. Files are re-read when they change; a file with a JSON error keeps its last
 * working version and the error is shown on the map.
 */
public final class MagicSystemDataConfig {

    private static final long RESCAN_MILLIS = 2000;
    private static final Map<String, Entry> ENTRIES = new TreeMap<>();
    private static long lastScan;

    private static final String[][] DEFAULT_FILES = {
            {"electrification", "{\n"
                    + "  \"_help\": \"Electrification of the rails. values: electrified (contact_line, rail, 4th_rail, ground-level_power_supply, no), voltage (V), frequency (Hz, 0 = DC). A rail takes the first matching section, else default. See docs/wiki/MAGIC-SYSTEM-DATA.md\",\n"
                    + "  \"default\": { \"electrified\": \"no\" },\n"
                    + "  \"sections\": [\n"
                    + "    { \"name\": \"Example (remove me)\", \"match\": { \"trackIds\": [], \"routeIds\": [], \"area\": null }, \"values\": { \"electrified\": \"contact_line\", \"voltage\": 25000, \"frequency\": 50 } }\n"
                    + "  ]\n"
                    + "}\n"},
            {"gauge", "{\n"
                    + "  \"_help\": \"Track gauge in millimetres. values: gauge (e.g. 1435, 1668, 1000). A rail takes the first matching section, else default.\",\n"
                    + "  \"default\": { \"gauge\": 1435 },\n"
                    + "  \"sections\": []\n"
                    + "}\n"},
            {"usage", "{\n"
                    + "  \"_help\": \"What the line is. values: railway (rail, light_rail, subway, tram, narrow_gauge, monorail, funicular, ...), usage (main, branch, industrial, military, tourism, test). A rail takes the first matching section, else default.\",\n"
                    + "  \"default\": {},\n"
                    + "  \"sections\": []\n"
                    + "}\n"},
            {"operator", "{\n"
                    + "  \"_help\": \"Who runs the line and its reference. values: operator, operatorShort, ref. A rail takes the first matching section, else default.\",\n"
                    + "  \"default\": {},\n"
                    + "  \"sections\": []\n"
                    + "}\n"},
    };

    private MagicSystemDataConfig() {
    }

    private static final class Entry {
        long modified;
        JsonObject data;
        String error;
    }

    /** All categories as {@code {"categories": {name: {default, sections}}, "errors": {name: message}}}. */
    public static synchronized JsonObject toJson() {
        rescan();
        final JsonObject categories = new JsonObject();
        final JsonObject errors = new JsonObject();
        for (final Map.Entry<String, Entry> entry : ENTRIES.entrySet()) {
            final Entry value = entry.getValue();
            if (value.data != null) {
                final JsonObject category = new JsonObject();
                category.add("default", value.data.has("default") && value.data.get("default").isJsonObject() ? value.data.get("default") : new JsonObject());
                category.add("sections", value.data.has("sections") && value.data.get("sections").isJsonArray() ? value.data.get("sections") : new org.mtr.libraries.com.google.gson.JsonArray());
                categories.add(entry.getKey(), category);
            }
            if (value.error != null) {
                errors.addProperty(entry.getKey(), value.error);
            }
        }
        final JsonObject root = new JsonObject();
        root.addProperty("folder", "config/MAGIC/system");
        root.add("categories", categories);
        root.add("errors", errors);
        return root;
    }

    private static void rescan() {
        final long now = System.currentTimeMillis();
        if (now - lastScan < RESCAN_MILLIS && !ENTRIES.isEmpty()) {
            return;
        }
        lastScan = now;
        final Path dir = MagicConfigPaths.resolveSystemDir();
        try {
            if (!Files.isDirectory(dir)) {
                Files.createDirectories(dir);
                for (final String[] file : DEFAULT_FILES) {
                    Files.write(dir.resolve(file[0] + ".json"), file[1].getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            Main.LOGGER.warn("[{}] Could not create {}", Jme.MOD_ID, dir, e);
        }

        final Map<String, Path> found = new LinkedHashMap<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (final Path path : stream) {
                final String name = path.getFileName().toString();
                found.put(name.substring(0, name.length() - 5).toLowerCase(Locale.ENGLISH), path);
            }
        } catch (Exception ignored) {
        }

        ENTRIES.keySet().retainAll(found.keySet());
        for (final Map.Entry<String, Path> file : found.entrySet()) {
            final Entry entry = ENTRIES.computeIfAbsent(file.getKey(), key -> new Entry());
            try {
                final long modified = Files.getLastModifiedTime(file.getValue()).toMillis();
                if (modified == entry.modified) {
                    continue;
                }
                entry.modified = modified;
                final JsonElement parsed = JsonParser.parseString(new String(Files.readAllBytes(file.getValue()), StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    throw new IllegalStateException("the file must contain one JSON object");
                }
                entry.data = parsed.getAsJsonObject();
                entry.error = null;
            } catch (Exception e) {
                entry.error = file.getValue().getFileName() + ": " + e.getMessage();
                Main.LOGGER.warn("[{}] {} (keeping the last working version)", Jme.MOD_ID, entry.error);
            }
        }
    }

    // ── editing (the web map's editor, /magic auth) ──

    private static final java.util.regex.Pattern CATEGORY_NAME = java.util.regex.Pattern.compile("[a-z0-9_-]{1,40}");
    private static final java.util.regex.Pattern VALUE_KEY = java.util.regex.Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,39}");
    private static final int MAX_TRACK_IDS = 20000;
    private static final int MAX_BACKUPS_PER_CATEGORY = 30;
    private static final org.mtr.libraries.com.google.gson.Gson PRETTY = new org.mtr.libraries.com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * Adds a section to a category file (index -1: at the top, so it wins over older, broader sections) or replaces the
     * section at {@code index}. Only a name, a match (track IDs, route IDs, area) and plain values are kept; who edited
     * it and when is written next to them. The previous file is copied to {@code system/.backup/} first.
     */
    public static synchronized JsonObject saveSection(String category, int index, JsonObject section, String editor) throws Exception {
        final JsonObject data = readForWrite(category);
        final org.mtr.libraries.com.google.gson.JsonArray sections = sections(data);
        final JsonObject clean = new JsonObject();
        final String name = section.has("name") ? section.get("name").getAsString().trim() : "";
        clean.addProperty("name", name.isEmpty() ? "Section" : name.length() > 100 ? name.substring(0, 100) : name);
        clean.add("match", cleanMatch(section.has("match") && section.get("match").isJsonObject() ? section.getAsJsonObject("match") : new JsonObject()));
        clean.add("values", cleanValues(section.has("values") && section.get("values").isJsonObject() ? section.getAsJsonObject("values") : new JsonObject()));
        clean.addProperty("_editedBy", editor);
        clean.addProperty("_editedAt", java.time.Instant.now().toString());
        if (index < 0) {
            final org.mtr.libraries.com.google.gson.JsonArray reordered = new org.mtr.libraries.com.google.gson.JsonArray();
            reordered.add(clean);
            sections.forEach(reordered::add);
            data.add("sections", reordered);
        } else if (index < sections.size()) {
            sections.set(index, clean);
        } else {
            throw new IllegalArgumentException("no section " + index + " in " + category);
        }
        write(category, data);
        return toJson();
    }

    public static synchronized JsonObject deleteSection(String category, int index) throws Exception {
        final JsonObject data = readForWrite(category);
        final org.mtr.libraries.com.google.gson.JsonArray sections = sections(data);
        if (index < 0 || index >= sections.size()) {
            throw new IllegalArgumentException("no section " + index + " in " + category);
        }
        sections.remove(index);
        write(category, data);
        return toJson();
    }

    /** Replaces a category's default values (what rails take when no section matches). */
    public static synchronized JsonObject setDefault(String category, JsonObject values) throws Exception {
        final JsonObject data = readForWrite(category);
        data.add("default", cleanValues(values));
        write(category, data);
        return toJson();
    }

    /** The file as it is on disk now; a new category starts empty. A file with a JSON error is never overwritten. */
    private static JsonObject readForWrite(String category) throws Exception {
        if (category == null || !CATEGORY_NAME.matcher(category).matches()) {
            throw new IllegalArgumentException("invalid category name");
        }
        final Path file = MagicConfigPaths.resolveSystemDir().resolve(category + ".json");
        if (!Files.isRegularFile(file)) {
            final JsonObject fresh = new JsonObject();
            fresh.add("default", new JsonObject());
            fresh.add("sections", new org.mtr.libraries.com.google.gson.JsonArray());
            return fresh;
        }
        final JsonElement parsed;
        try {
            parsed = JsonParser.parseString(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(file.getFileName() + " has a JSON error; fix it by hand first (" + e.getMessage() + ")");
        }
        if (!parsed.isJsonObject()) {
            throw new IllegalStateException(file.getFileName() + " must contain one JSON object");
        }
        return parsed.getAsJsonObject();
    }

    private static org.mtr.libraries.com.google.gson.JsonArray sections(JsonObject data) {
        if (!data.has("sections") || !data.get("sections").isJsonArray()) {
            data.add("sections", new org.mtr.libraries.com.google.gson.JsonArray());
        }
        return data.getAsJsonArray("sections");
    }

    private static JsonObject cleanMatch(JsonObject match) {
        final JsonObject clean = new JsonObject();
        for (final String key : new String[]{"trackIds", "routeIds"}) {
            final org.mtr.libraries.com.google.gson.JsonArray ids = new org.mtr.libraries.com.google.gson.JsonArray();
            if (match.has(key) && match.get(key).isJsonArray()) {
                for (final JsonElement id : match.getAsJsonArray(key)) {
                    if (ids.size() >= MAX_TRACK_IDS) {
                        break;
                    }
                    if (id.isJsonPrimitive()) {
                        final String value = id.getAsString().trim();
                        if (!value.isEmpty() && value.length() <= 200) {
                            ids.add(value);
                        }
                    }
                }
            }
            clean.add(key, ids);
        }
        if (match.has("area") && match.get("area").isJsonObject()) {
            final JsonObject area = match.getAsJsonObject("area");
            final double x1 = area.get("x1").getAsDouble(), z1 = area.get("z1").getAsDouble(), x2 = area.get("x2").getAsDouble(), z2 = area.get("z2").getAsDouble();
            final JsonObject cleanArea = new JsonObject();
            cleanArea.addProperty("x1", Math.round(Math.min(x1, x2)));
            cleanArea.addProperty("z1", Math.round(Math.min(z1, z2)));
            cleanArea.addProperty("x2", Math.round(Math.max(x1, x2)));
            cleanArea.addProperty("z2", Math.round(Math.max(z1, z2)));
            clean.add("area", cleanArea);
        } else {
            clean.add("area", org.mtr.libraries.com.google.gson.JsonNull.INSTANCE);
        }
        return clean;
    }

    /** Plain values only (text, number, true/false), at most 50, with simple keys. Empty text removes a value. */
    private static JsonObject cleanValues(JsonObject values) {
        final JsonObject clean = new JsonObject();
        for (final Map.Entry<String, JsonElement> entry : values.entrySet()) {
            if (clean.size() >= 50 || !VALUE_KEY.matcher(entry.getKey()).matches() || !entry.getValue().isJsonPrimitive()) {
                continue;
            }
            final org.mtr.libraries.com.google.gson.JsonPrimitive value = entry.getValue().getAsJsonPrimitive();
            if (value.isString()) {
                final String text = value.getAsString().trim();
                if (!text.isEmpty()) {
                    clean.addProperty(entry.getKey(), text.length() > 200 ? text.substring(0, 200) : text);
                }
            } else {
                clean.add(entry.getKey(), value);
            }
        }
        return clean;
    }

    private static void write(String category, JsonObject data) throws Exception {
        final Path dir = MagicConfigPaths.resolveSystemDir();
        final Path file = dir.resolve(category + ".json");
        Files.createDirectories(dir);
        if (Files.isRegularFile(file)) {
            final Path backups = dir.resolve(".backup");
            Files.createDirectories(backups);
            final String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new java.util.Date());
            Files.copy(file, backups.resolve(category + "-" + stamp + ".json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            final java.util.List<Path> old = new java.util.ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(backups, category + "-*.json")) {
                stream.forEach(old::add);
            }
            java.util.Collections.sort(old);
            for (int i = 0; i < old.size() - MAX_BACKUPS_PER_CATEGORY; i++) {
                Files.deleteIfExists(old.get(i));
            }
        }
        final Path temp = dir.resolve(category + ".json.tmp");
        Files.write(temp, (PRETTY.toJson(data) + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        reload();
    }

    /** For tests and the reload command: forget what was read so the next request reads every file again. */
    public static synchronized void reload() {
        ENTRIES.values().forEach(entry -> entry.modified = 0);
        lastScan = 0;
    }
}
