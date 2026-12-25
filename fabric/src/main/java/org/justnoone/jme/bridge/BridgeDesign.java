/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Everything a Bridge Creator builds: its sections, in order, and its mixes. Stored on the item and, with the same names,
 * in JSON files.
 */
public final class BridgeDesign {

    public static final int MAX_SECTIONS = 64;
    public static final int MAX_MIXES = 128;
    public static final int MAX_MIX_ENTRIES = 64;
    /**
     * An item with more data than about 2 MB disconnects whoever sees it, so a design stays far below.
     */
    public static final int MAX_CELL_BYTES = 700_000;

    static final String KEY_SECTIONS = "tasks";
    static final String KEY_MIXES = "schemes";
    private static final String KEY_TYPE = "type";
    private static final String TYPE_SECTION = "Slice";
    private static final String KEY_ORDER = "order";
    private static final String KEY_NAME = "name";
    private static final String KEY_WIDTH = "width";
    private static final String KEY_HEIGHT = "height";
    private static final String KEY_START = "start";
    private static final String KEY_STEP = "step";
    private static final String KEY_GAP = "interval";
    private static final String KEY_CELLS = "lumps";
    private static final String KEY_BLOCK_NAMES = "blockNames";
    private static final String KEY_THICKNESS = "thickness";
    private static final String KEY_FORWARDS = "thickDir";
    private static final String KEY_GROUND = "ground";
    private static final String KEY_FIT = "fit";
    private static final String KEY_SHIFT = "shift";
    private static final String KEY_ENTRIES = "entries";
    private static final String KEY_BLOCK = "block";
    private static final String KEY_PROPERTIES = "props";
    private static final String KEY_WEIGHT = "weight";
    private static final String KEY_MIX_FILES = "scheme_presets";

    private static final int NBT_STRING = 8;
    private static final int NBT_COMPOUND = 10;

    public final List<BridgeSection> sections = new ArrayList<>();
    public final List<BridgeMix> mixes = new ArrayList<>();

    /**
     * @return the size of the cells as stored, or -1 if the design is too big for an item
     */
    public int checkSize() {
        if (sections.size() > MAX_SECTIONS || mixes.size() > MAX_MIXES || mixes.stream().anyMatch(mix -> mix.entries.size() > MAX_MIX_ENTRIES)) {
            return -1;
        }
        long total = 0;
        for (final BridgeSection section : sections) {
            total += section.cellBytes(section.blockNames()).length;
        }
        return total > MAX_CELL_BYTES ? -1 : (int) total;
    }

    /**
     * Adds another design's sections and mixes after this one's.
     */
    public void append(BridgeDesign other) {
        final int offset = mixes.size();
        for (final BridgeMix mix : other.mixes) {
            mixes.add(mix.copy());
        }
        for (final BridgeSection section : other.sections) {
            final BridgeSection copy = section.copy();
            copy.remapMixes(index -> index < other.mixes.size() ? index + offset : -1);
            sections.add(copy);
        }
    }

    /**
     * Removes a mix; cells that use it become empty.
     */
    public void removeMix(int removed) {
        mixes.remove(removed);
        sections.forEach(section -> section.remapMixes(index -> index == removed ? -1 : index > removed ? index - 1 : index));
    }

    // The item

    public static BridgeDesign fromNbt(NbtCompound tag) {
        final BridgeDesign design = new BridgeDesign();
        if (tag == null) {
            return design;
        }
        final NbtCompound sectionsTag = tag.getCompound(KEY_SECTIONS);
        final List<Ordered> ordered = new ArrayList<>();
        for (final String key : sectionsTag.getKeys()) {
            final NbtCompound sectionTag = sectionsTag.getCompound(key);
            final List<String> names = new ArrayList<>();
            for (final NbtElement name : sectionTag.getList(KEY_BLOCK_NAMES, NBT_STRING)) {
                names.add(name.asString());
            }
            try {
                final BridgeSection section = BridgeSection.read(sectionTag.getString(KEY_NAME), sectionTag.getInt(KEY_WIDTH), sectionTag.getInt(KEY_HEIGHT),
                        sectionTag.getDouble(KEY_START), sectionTag.contains(KEY_STEP) ? sectionTag.getDouble(KEY_STEP) : 1, sectionTag.getDouble(KEY_GAP),
                        sectionTag.contains(KEY_THICKNESS) ? sectionTag.getInt(KEY_THICKNESS) : 1, sectionTag.getBoolean(KEY_FORWARDS),
                        names, sectionTag.contains(KEY_BLOCK_NAMES), sectionTag.getByteArray(KEY_CELLS));
                section.ground = sectionTag.getBoolean(KEY_GROUND);
                section.fit = sectionTag.getBoolean(KEY_FIT);
                section.shift = BridgeSection.validShift(sectionTag.getInt(KEY_SHIFT));
                ordered.add(new Ordered(sectionTag.getInt(KEY_ORDER), section));
            } catch (IllegalArgumentException ignored) {
                // A damaged section is left out.
            }
        }
        design.addInOrder(ordered);
        for (final NbtElement element : tag.getList(KEY_MIXES, NBT_COMPOUND)) {
            final NbtCompound mixTag = (NbtCompound) element;
            final BridgeMix mix = new BridgeMix(mixTag.getString(KEY_NAME));
            for (final NbtElement entryElement : mixTag.getList(KEY_ENTRIES, NBT_COMPOUND)) {
                final NbtCompound entryTag = (NbtCompound) entryElement;
                mix.entries.add(new BridgeMix.Entry(BridgeCell.parse(entryTag.getString(KEY_BLOCK), entryTag.getString(KEY_PROPERTIES)), entryTag.getInt(KEY_WEIGHT)));
            }
            design.mixes.add(mix);
        }
        return design;
    }

    public void writeNbt(NbtCompound tag) {
        final NbtCompound sectionsTag = new NbtCompound();
        for (int i = 0; i < sections.size(); i++) {
            final BridgeSection section = sections.get(i);
            final List<String> names = section.blockNames();
            final NbtList namesTag = new NbtList();
            names.forEach(name -> namesTag.add(NbtString.of(name)));
            final NbtCompound sectionTag = new NbtCompound();
            sectionTag.putString(KEY_TYPE, TYPE_SECTION);
            sectionTag.putInt(KEY_ORDER, i);
            sectionTag.putString(KEY_NAME, section.name);
            sectionTag.putInt(KEY_WIDTH, section.getWidth());
            sectionTag.putInt(KEY_HEIGHT, section.getHeight());
            sectionTag.putDouble(KEY_START, section.start);
            sectionTag.putDouble(KEY_STEP, section.step);
            sectionTag.putDouble(KEY_GAP, section.gap);
            sectionTag.putInt(KEY_THICKNESS, section.getThickness());
            sectionTag.putBoolean(KEY_FORWARDS, section.forwards);
            sectionTag.putBoolean(KEY_GROUND, section.ground);
            sectionTag.putBoolean(KEY_FIT, section.fit);
            sectionTag.putInt(KEY_SHIFT, section.shift);
            sectionTag.put(KEY_BLOCK_NAMES, namesTag);
            sectionTag.putByteArray(KEY_CELLS, section.cellBytes(names));
            sectionsTag.put(String.valueOf(i), sectionTag);
        }
        tag.put(KEY_SECTIONS, sectionsTag);
        final NbtList mixesTag = new NbtList();
        for (final BridgeMix mix : mixes) {
            final NbtList entriesTag = new NbtList();
            for (final BridgeMix.Entry entry : mix.entries) {
                final NbtCompound entryTag = new NbtCompound();
                entryTag.putString(KEY_BLOCK, entry.state == null ? "" : BridgeCell.blockName(entry.state));
                entryTag.putString(KEY_PROPERTIES, entry.state == null ? "" : BridgeCell.properties(entry.state));
                entryTag.putInt(KEY_WEIGHT, entry.weight);
                entriesTag.add(entryTag);
            }
            final NbtCompound mixTag = new NbtCompound();
            mixTag.putString(KEY_NAME, mix.name);
            mixTag.put(KEY_ENTRIES, entriesTag);
            mixesTag.add(mixTag);
        }
        tag.put(KEY_MIXES, mixesTag);
    }

    // JSON

    public String toJson() {
        final JsonObject sectionsJson = new JsonObject();
        for (int i = 0; i < sections.size(); i++) {
            final BridgeSection section = sections.get(i);
            final List<String> names = section.blockNames();
            final JsonArray namesJson = new JsonArray();
            names.forEach(namesJson::add);
            final JsonArray cellsJson = new JsonArray();
            for (final byte cell : section.cellBytes(names)) {
                cellsJson.add(cell);
            }
            final JsonObject sectionJson = new JsonObject();
            sectionJson.addProperty(KEY_TYPE, TYPE_SECTION);
            sectionJson.addProperty(KEY_ORDER, i);
            sectionJson.addProperty(KEY_NAME, section.name);
            sectionJson.addProperty(KEY_WIDTH, section.getWidth());
            sectionJson.addProperty(KEY_HEIGHT, section.getHeight());
            sectionJson.addProperty(KEY_START, section.start);
            sectionJson.addProperty(KEY_STEP, section.step);
            sectionJson.addProperty(KEY_GAP, section.gap);
            sectionJson.addProperty(KEY_THICKNESS, section.getThickness());
            sectionJson.addProperty(KEY_FORWARDS, section.forwards ? 1 : 0);
            sectionJson.addProperty(KEY_GROUND, section.ground ? 1 : 0);
            sectionJson.addProperty(KEY_FIT, section.fit ? 1 : 0);
            sectionJson.addProperty(KEY_SHIFT, section.shift);
            sectionJson.add(KEY_BLOCK_NAMES, namesJson);
            sectionJson.add(KEY_CELLS, cellsJson);
            sectionsJson.add(String.valueOf(i), sectionJson);
        }
        final JsonArray mixesJson = new JsonArray();
        for (final BridgeMix mix : mixes) {
            final JsonArray entriesJson = new JsonArray();
            for (final BridgeMix.Entry entry : mix.entries) {
                final JsonObject entryJson = new JsonObject();
                entryJson.addProperty(KEY_BLOCK, entry.state == null ? "" : BridgeCell.blockName(entry.state));
                entryJson.addProperty(KEY_PROPERTIES, entry.state == null ? "" : BridgeCell.properties(entry.state));
                entryJson.addProperty(KEY_WEIGHT, entry.weight);
                entriesJson.add(entryJson);
            }
            final JsonObject mixJson = new JsonObject();
            mixJson.addProperty(KEY_NAME, mix.name);
            mixJson.add(KEY_ENTRIES, entriesJson);
            mixesJson.add(mixJson);
        }
        final JsonObject json = new JsonObject();
        json.add(KEY_SECTIONS, sectionsJson);
        json.add(KEY_MIXES, mixesJson);
        return json.toString();
    }

    public static BridgeDesign fromJson(String text) {
        return fromJson(text, name -> null);
    }

    /**
     * Reads a design, or one of the parts other files have: only sections, one section, or one mix.
     *
     * @param mixFiles reads the JSON of a mix stored in a file of its own, or gives null
     * @throws IllegalArgumentException if the text is none of these
     */
    public static BridgeDesign fromJson(String text, Function<String, String> mixFiles) {
        final BridgeDesign design = new BridgeDesign();
        try {
            final JsonObject json = new JsonParser().parse(text).getAsJsonObject();
            if (json.has(KEY_ENTRIES)) {
                design.mixes.add(readMix(json));
            } else if (json.has(KEY_CELLS)) {
                final BridgeSection section = readSection(json);
                final int[] indices = new int[MAX_MIXES];
                java.util.Arrays.fill(indices, -1);
                if (json.has(KEY_MIX_FILES)) {
                    for (final Map.Entry<String, JsonElement> file : json.getAsJsonObject(KEY_MIX_FILES).entrySet()) {
                        final int index = Integer.parseInt(file.getKey());
                        final String mixText = mixFiles.apply(file.getValue().getAsString());
                        if (mixText != null && index >= 0 && index < indices.length) {
                            indices[index] = design.mixes.size();
                            design.mixes.add(readMix(new JsonParser().parse(mixText).getAsJsonObject()));
                        }
                    }
                }
                section.remapMixes(index -> index < indices.length ? indices[index] : -1);
                design.sections.add(section);
            } else {
                final boolean complete = json.has(KEY_SECTIONS);
                final List<Ordered> ordered = new ArrayList<>();
                for (final Map.Entry<String, JsonElement> entry : (complete ? json.getAsJsonObject(KEY_SECTIONS) : json).entrySet()) {
                    final JsonObject sectionJson = entry.getValue().getAsJsonObject();
                    ordered.add(new Ordered(sectionJson.has(KEY_ORDER) ? sectionJson.get(KEY_ORDER).getAsInt() : ordered.size(), readSection(sectionJson)));
                }
                design.addInOrder(ordered);
                if (complete && json.has(KEY_MIXES)) {
                    for (final JsonElement mix : json.getAsJsonArray(KEY_MIXES)) {
                        design.mixes.add(readMix(mix.getAsJsonObject()));
                    }
                }
                // A cell may only use a mix that is there.
                design.sections.forEach(section -> section.remapMixes(index -> index < design.mixes.size() ? index : -1));
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Not a bridge design", e);
        }
        return design;
    }

    private static BridgeSection readSection(JsonObject json) {
        final List<String> names = new ArrayList<>();
        if (json.has(KEY_BLOCK_NAMES)) {
            json.getAsJsonArray(KEY_BLOCK_NAMES).forEach(name -> names.add(name.getAsString()));
        }
        final JsonArray cellsJson = json.getAsJsonArray(KEY_CELLS);
        final byte[] cells = new byte[cellsJson.size()];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = cellsJson.get(i).getAsByte();
        }
        final BridgeSection section = BridgeSection.read(json.get(KEY_NAME).getAsString(), json.get(KEY_WIDTH).getAsInt(), json.get(KEY_HEIGHT).getAsInt(),
                number(json, KEY_START, 0), number(json, KEY_STEP, 1), number(json, KEY_GAP, 0), (int) number(json, KEY_THICKNESS, 1),
                number(json, KEY_FORWARDS, 0) != 0, names, json.has(KEY_BLOCK_NAMES), cells);
        section.ground = number(json, KEY_GROUND, 0) != 0;
        section.fit = number(json, KEY_FIT, 0) != 0;
        section.shift = BridgeSection.validShift(number(json, KEY_SHIFT, 0));
        return section;
    }

    private static BridgeMix readMix(JsonObject json) {
        final BridgeMix mix = new BridgeMix(json.has(KEY_NAME) ? json.get(KEY_NAME).getAsString() : "");
        for (final JsonElement element : json.getAsJsonArray(KEY_ENTRIES)) {
            final JsonObject entry = element.getAsJsonObject();
            mix.entries.add(new BridgeMix.Entry(BridgeCell.parse(entry.get(KEY_BLOCK).getAsString(), entry.get(KEY_PROPERTIES).getAsString()), entry.get(KEY_WEIGHT).getAsInt()));
        }
        return mix;
    }

    private static double number(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    private void addInOrder(List<Ordered> ordered) {
        ordered.sort(Comparator.comparingInt(entry -> entry.order));
        ordered.forEach(entry -> sections.add(entry.section));
    }

    private static final class Ordered {
        private final int order;
        private final BridgeSection section;

        private Ordered(int order, BridgeSection section) {
            this.order = order;
            this.section = section;
        }
    }
}
