/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client.screen;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.Sprite;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Property;
import org.justnoone.jme.bridge.BridgeCell;
import org.justnoone.jme.bridge.BridgeCreatorItem;
import org.justnoone.jme.bridge.BridgeDesign;
import org.justnoone.jme.bridge.BridgeMix;
import org.justnoone.jme.bridge.BridgePackets;
import org.justnoone.jme.bridge.BridgePresets;
import org.justnoone.jme.bridge.BridgeSection;
import org.justnoone.jme.client.BridgeDesignFiles;
import org.justnoone.jme.compat.McClientCompat;
import org.justnoone.jme.compat.McCompat;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mapping.tool.TextCase;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * The editor of the MAGIC Bridge Creator: the sections and how they repeat, the drawing of a section, the mixes of blocks,
 * and designs in files. Nothing is changed on the item until Save.
 */
public class BridgeCreatorScreen extends ScreenExtension {

    private static final int TAB_PRESETS = 0;
    private static final int TAB_SECTIONS = 1;
    private static final int TAB_DRAW = 2;
    private static final int TAB_MIXES = 3;
    private static final int TAB_FILES = 4;
    private static final String[] TABS = {"Presets", "Sections", "Draw", "Mixes", "Files"};
    private static final int TAB_WIDTH = 70;
    private static final String[] ORDINALS = {"1st", "2nd", "3rd", "4th"};

    private static final int MARGIN = 8;
    private static final int TOP = MagicUiStyle.HEADER_HEIGHT + 6;
    private static final int LIST_WIDTH = 196;
    private static final int LIST_ROW = 14;
    private static final int ENTRY_ROW = 22;
    private static final int PALETTE_WIDTH = 200;
    private static final int PALETTE_CELL = 19;
    private static final int PALETTE_COLUMNS = 10;
    private static final int PROPERTY_ROW = 11;
    private static final int PROPERTY_ROWS = 6;
    private static final int UNDO_STEPS = 50;
    private static final int KEY_ESCAPE = 256;
    private static final int KEY_Z = 90;

    private static final int COLOR_GRID = 0xFF2B2430;
    private static final int COLOR_CELL = 0xFF17131A;
    private static final int COLOR_AIR = 0x9059B8E8;
    private static final int COLOR_MIX = 0xFFFFC2D7;
    private static final int COLOR_ONLY_AIR = 0xFFFFB547;

    private static final Identifier BLOCK_ATLAS = new Identifier("minecraft", "textures/atlas/blocks.png");

    private final boolean offHand;
    private final BridgeDesign design;
    private String savedJson;
    private boolean confirmedDiscard;

    private int tab = TAB_SECTIONS;
    private String status = "";
    private int statusColor = MagicUiStyle.TEXT_MUTED;

    private int selectedSection;
    private int sectionScroll;
    /**
     * The section as it was before its size was typed in: "1" on the way to "15" must not cut anything off.
     */
    private BridgeSection beforeResize;

    private int layer;
    private boolean replaces = true;
    private BlockState brushState = Blocks.STONE_BRICKS.getDefaultState();
    private int brushMix = -1;
    private int cellSize;
    private double panX;
    private double panY;
    private int dragButton = -1;
    private boolean dragMoved;
    private int lastRow;
    private int lastColumn;
    private boolean hasLast;
    private final ArrayDeque<BridgeSection> undo = new ArrayDeque<>();

    private final List<PaletteBlock> allBlocks = new ArrayList<>();
    private final List<BridgeCell> palette = new ArrayList<>();
    private String search = "";
    private int paletteScroll;

    private int selectedMix;
    private int mixScroll;
    private int selectedEntry = -1;
    private int entryScroll;

    private List<String> files = new ArrayList<>();
    private int selectedFile = -1;
    private int fileScroll;
    private String fileName = "";
    private boolean onlySelectedSection;

    private int selectedPreset;
    private int presetScroll;
    private int presetTracks = 1;
    private int presetApart = 4;
    /**
     * Which track the bridge is built along, counted from the left.
     */
    private int presetTrack;
    private int presetEdge = 2;
    private int presetSpan = BridgePresets.ALL.get(0).span;
    private BridgeDesign preset;

    private BridgeCreatorScreen(boolean offHand, BridgeDesign design) {
        this.offHand = offHand;
        this.design = design;
        savedJson = design.toJson();
        if (design.sections.isEmpty()) {
            design.sections.add(new BridgeSection("Section 1"));
            savedJson = design.toJson();
        }
        if (isBlank()) {
            tab = TAB_PRESETS;
        }
        for (final Block block : McCompat.getBlocks()) {
            if (block.asItem() != Items.AIR || block == Blocks.AIR) {
                final String name = block.getName().getString();
                allBlocks.add(new PaletteBlock(block.getDefaultState(), (name + " " + McCompat.getBlockId(block)).toLowerCase(Locale.ROOT)));
            }
        }
    }

    /**
     * Opens the editor for the Bridge Creator in a hand.
     */
    public static void open(boolean offHand) {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        final ItemStack stack = offHand ? client.player.getOffHandStack() : client.player.getMainHandStack();
        if (stack.getItem() instanceof BridgeCreatorItem) {
            org.mtr.mapping.holder.MinecraftClient.getInstance().openScreen(new org.mtr.mapping.holder.Screen(new BridgeCreatorScreen(offHand, BridgeDesign.fromNbt(McCompat.getNbt(stack)))));
        }
    }

    // Layout

    @Override
    protected void init2() {
        super.init2();
        clampSelections();
        for (int i = 0; i < TABS.length; i++) {
            final int newTab = i;
            final ButtonWidgetExtension button = new MagicButton(width - MARGIN - (TABS.length - i) * (TAB_WIDTH + 2), 3, TAB_WIDTH, 17, i == tab ? MagicUiStyle.selectedLabel(TABS[i]) : TextHelper.literal(TABS[i]), pressed -> {
                tab = newTab;
                relayout();
            });
            addChild(new ClickableWidget(button));
        }
        addButton(width - MARGIN - 72, height - 26, 72, "Save", this::save);
        addButton(width - MARGIN - 148, height - 26, 72, "Cancel", this::onClose2);
        switch (tab) {
            case TAB_PRESETS:
                initPresets();
                break;
            case TAB_SECTIONS:
                initSections();
                break;
            case TAB_DRAW:
                initDraw();
                break;
            case TAB_MIXES:
                initMixes();
                break;
            default:
                initFiles();
        }
    }

    private void initSections() {
        final int third = (LIST_WIDTH - 8) / 3;
        final int y = bottom() - 43;
        addButton(MARGIN, y, third, "Add", () -> addSection(new BridgeSection("Section " + (design.sections.size() + 1)))).setActiveMapped(design.sections.size() < BridgeDesign.MAX_SECTIONS);
        final BridgeSection section = section();
        addButton(MARGIN + third + 4, y, third, "Copy", () -> addSection(section.copy())).setActiveMapped(section != null && design.sections.size() < BridgeDesign.MAX_SECTIONS);
        addButton(MARGIN + (third + 4) * 2, y, third, "Delete", () -> {
            design.sections.remove(selectedSection);
            sectionChanged();
        }).setActiveMapped(section != null);
        addButton(MARGIN, y + 23, third, "Up", () -> moveSection(-1)).setActiveMapped(selectedSection > 0);
        addButton(MARGIN + third + 4, y + 23, third, "Down", () -> moveSection(1)).setActiveMapped(selectedSection < design.sections.size() - 1);
        addButton(MARGIN + (third + 4) * 2, y + 23, third, "Draw", () -> {
            tab = TAB_DRAW;
            relayout();
        }).setActiveMapped(section != null);

        if (section == null) {
            return;
        }
        beforeResize = section.copy();
        final int x = fieldX();
        addField(x, TOP, 180, 64, null, section.name, text -> section().name = text);
        addNumber(x, 1, section.start, value -> section().start = value);
        addNumber(x, 2, section.gap, value -> section().gap = value);
        addNumber(x, 3, section.getWidth(), value -> resize((int) value, section().getHeight(), section().getThickness()));
        addNumber(x, 4, section.getHeight(), value -> resize(section().getWidth(), (int) value, section().getThickness()));
        addNumber(x, 5, section.getThickness(), value -> resize(section().getWidth(), section().getHeight(), (int) value));
        addButton(x + 78, TOP + 5 * 24, 102, section.forwards ? "Onwards" : "Backwards", () -> {
            section().forwards = !section().forwards;
            relayout();
        });
        addButton(x, TOP + 6 * 24, 180, section.ground ? "Goes down to the ground" : "As drawn", () -> {
            section().ground = !section().ground;
            relayout();
        });
        addButton(x, TOP + 7 * 24, 180, section.fit ? "Stretched to end whole" : "Cut off at the end", () -> {
            section().fit = !section().fit;
            relayout();
        });
    }

    private void initPresets() {
        final int x = MARGIN + LIST_WIDTH + 14;
        addButton(x + 50, TOP + 16, 36, String.valueOf(presetTracks), () -> {
            presetTracks = presetTracks % BridgePresets.MAX_TRACKS + 1;
            presetTrack = Math.min(presetTrack, presetTracks - 1);
            relayout();
        });
        if (presetTracks > 1) {
            addPresetNumber(x + 148, TOP + 16, presetApart, value -> presetApart = value);
            addButton(x + 236, TOP + 16, 176, "Clicked rail: " + ORDINALS[presetTrack] + " from the left", () -> {
                presetTrack = (presetTrack + 1) % presetTracks;
                relayout();
            });
        }
        addPresetNumber(x + 50, TOP + 40, presetEdge, value -> presetEdge = value);
        addPresetNumber(x + 236, TOP + 40, presetSpan, value -> presetSpan = value);
        final boolean blank = isBlank();
        addButton(x, bottom() - 20, 150, blank ? "Use this bridge" : "Replace my design", () -> usePreset(true));
        addButton(x + 156, bottom() - 20, 150, "Add to my design", () -> usePreset(false)).setActiveMapped(!blank);
        makePreset();
    }

    private void addPresetNumber(int x, int y, int value, java.util.function.IntConsumer setter) {
        addField(x, y, 36, 2, null, String.valueOf(value), typed -> {
            try {
                setter.accept(Integer.parseInt(typed.trim()));
                makePreset();
            } catch (NumberFormatException ignored) {
                // Not a number yet: the last value stays.
            }
        });
    }

    private boolean isBlank() {
        return design.sections.stream().allMatch(BridgeSection::isBlank);
    }

    private void makePreset() {
        preset = BridgePresets.ALL.get(selectedPreset).create(presetTracks, presetApart, presetTrack, presetEdge, presetSpan);
    }

    private void usePreset(boolean replace) {
        apply(preset, replace);
        status("Added: " + preset.sections.get(0).name + ". Press Save, then click the two nodes of a rail", MagicUiStyle.TEXT_OK);
        relayout();
    }

    private void initDraw() {
        initPalette();
        if (cellSize == 0) {
            fitCanvas();
        }
        final BridgeSection section = section();
        final int x = paletteX();
        addButton(x, TOP, 20, "<", () -> changeLayer(-1)).setActiveMapped(section != null && section.getThickness() > 1);
        addButton(x + PALETTE_WIDTH - 20, TOP, 20, ">", () -> changeLayer(1)).setActiveMapped(section != null && section.getThickness() > 1);
        addButton(x, TOP + 23, PALETTE_WIDTH, replaces ? "Builds over other blocks" : "Builds only in air", () -> {
            replaces = !replaces;
            relayout();
        });
    }

    private void initMixes() {
        initPalette();
        final int third = (mixListWidth() - 8) / 3;
        final int y = bottom() - 20;
        addButton(MARGIN, y, third, "Add", () -> {
            design.mixes.add(new BridgeMix("Mix " + (design.mixes.size() + 1)));
            selectMix(design.mixes.size() - 1);
        }).setActiveMapped(design.mixes.size() < BridgeDesign.MAX_MIXES);
        addButton(MARGIN + third + 4, y, third, "Copy", () -> {
            design.mixes.add(mix().copy());
            selectMix(design.mixes.size() - 1);
        }).setActiveMapped(mix() != null && design.mixes.size() < BridgeDesign.MAX_MIXES);
        addButton(MARGIN + (third + 4) * 2, y, third, "Delete", () -> {
            design.removeMix(selectedMix);
            undo.clear();
            brushMix = -1;
            selectMix(selectedMix);
        }).setActiveMapped(mix() != null);
        if (mix() != null) {
            addField(entriesX() + 34, TOP, entriesWidth() - 34, 64, null, mix().name, text -> mix().name = text);
        }
    }

    private void initPalette() {
        final TextFieldWidgetExtension field = addField(paletteX(), paletteTop() - 22, PALETTE_WIDTH, 40, "Search blocks", search, text -> {
            search = text;
            paletteScroll = 0;
            fillPalette();
        });
        field.setText2(search);
        fillPalette();
    }

    private void initFiles() {
        files = BridgeDesignFiles.list();
        selectedFile = Math.min(selectedFile, files.size() - 1);
        final int x = fieldX() - 150;
        addField(x, TOP + 14, 200, 64, "Name", fileName, text -> fileName = text);
        addButton(x + 206, TOP + 13, 90, "Save file", this::writeFile);
        addButton(x, TOP + 38, 200, onlySelectedSection ? "What: selected section" : "What: whole design", () -> {
            onlySelectedSection = !onlySelectedSection;
            relayout();
        });
        addButton(x + 206, TOP + 38, 90, "Copy text", () -> {
            MinecraftClient.getInstance().keyboard.setClipboard(exported().toJson());
            status("Copied to the clipboard", MagicUiStyle.TEXT_OK);
        });
        final String file = selectedFile >= 0 ? files.get(selectedFile) : null;
        addButton(x, TOP + 88, 98, "Add file", () -> importFile(file, false)).setActiveMapped(file != null);
        addButton(x + 102, TOP + 88, 98, "Replace by file", () -> importFile(file, true)).setActiveMapped(file != null);
        addButton(x, TOP + 112, 98, "Add text", () -> importText(false));
        addButton(x + 102, TOP + 112, 98, "Replace by text", () -> importText(true));
    }

    private ButtonWidgetExtension addButton(int x, int y, int buttonWidth, String label, Runnable onPress) {
        final ButtonWidgetExtension button = new MagicButton(x, y, buttonWidth, MagicUiStyle.ROW_HEIGHT, label, pressed -> onPress.run());
        addChild(new ClickableWidget(button));
        return button;
    }

    private TextFieldWidgetExtension addField(int x, int y, int fieldWidth, int maxLength, String hint, String value, Consumer<String> listener) {
        final TextFieldWidgetExtension field = new TextFieldWidgetExtension(x + 1, y + 1, fieldWidth - 2, MagicUiStyle.ROW_HEIGHT - 2, maxLength, TextCase.DEFAULT, null, hint);
        field.setText2(value);
        field.setChangedListener2(listener);
        addChild(new ClickableWidget(field));
        return field;
    }

    private void addNumber(int x, int row, double value, DoubleConsumer setter) {
        final String text = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        addField(x, TOP + row * 24, 70, 8, null, text, typed -> {
            try {
                setter.accept(Math.max(0, Double.parseDouble(typed.trim().replace(',', '.'))));
            } catch (NumberFormatException ignored) {
                // Not a number yet: the last value stays.
            }
        });
    }

    private void relayout() {
        dragButton = -1;
        resize2(org.mtr.mapping.holder.MinecraftClient.getInstance(), width, height);
    }

    private int bottom() {
        return height - 32;
    }

    private int fieldX() {
        return MARGIN + LIST_WIDTH + 14 + 150;
    }

    private int paletteX() {
        return width - MARGIN - PALETTE_WIDTH;
    }

    private int propertiesTop() {
        return TOP + 68;
    }

    private int paletteTop() {
        return propertiesTop() + PROPERTY_ROWS * PROPERTY_ROW + 26;
    }

    private int paletteRows() {
        return Math.max(1, (bottom() - paletteTop()) / PALETTE_CELL);
    }

    private int canvasRight() {
        return paletteX() - 8;
    }

    private int canvasBottom() {
        return bottom() - 24;
    }

    private int mixListWidth() {
        return 150;
    }

    private int entriesX() {
        return MARGIN + mixListWidth() + 10;
    }

    private int entriesWidth() {
        return paletteX() - 10 - entriesX();
    }

    // The design

    private BridgeSection section() {
        return selectedSection >= 0 && selectedSection < design.sections.size() ? design.sections.get(selectedSection) : null;
    }

    private BridgeMix mix() {
        return selectedMix >= 0 && selectedMix < design.mixes.size() ? design.mixes.get(selectedMix) : null;
    }

    private void clampSelections() {
        selectedSection = Math.max(0, Math.min(design.sections.size() - 1, selectedSection));
        selectedMix = Math.max(0, Math.min(design.mixes.size() - 1, selectedMix));
        if (mix() == null || selectedEntry >= mix().entries.size()) {
            selectedEntry = -1;
        }
        if (brushMix >= design.mixes.size()) {
            brushMix = -1;
        }
        layer = section() == null ? 0 : Math.max(0, Math.min(section().getThickness() - 1, layer));
    }

    private void addSection(BridgeSection section) {
        design.sections.add(section);
        selectedSection = design.sections.size() - 1;
        sectionChanged();
    }

    private void moveSection(int by) {
        Collections.swap(design.sections, selectedSection, selectedSection + by);
        selectedSection += by;
        sectionChanged();
    }

    private void sectionChanged() {
        undo.clear();
        cellSize = 0;
        layer = 0;
        hasLast = false;
        relayout();
    }

    private void resize(int newWidth, int newHeight, int newThickness) {
        final BridgeSection current = section();
        final BridgeSection resized = beforeResize.copy();
        resized.name = current.name;
        resized.start = current.start;
        resized.gap = current.gap;
        resized.forwards = current.forwards;
        resized.ground = current.ground;
        resized.fit = current.fit;
        resized.shift = current.shift;
        resized.resize(newWidth, newHeight, newThickness);
        design.sections.set(selectedSection, resized);
        undo.clear();
        cellSize = 0;
        hasLast = false;
        layer = 0;
    }

    private void selectMix(int index) {
        selectedMix = index;
        selectedEntry = -1;
        entryScroll = 0;
        relayout();
    }

    private void changeLayer(int by) {
        layer = Math.floorMod(layer + by, section().getThickness());
        hasLast = false;
    }

    private void save() {
        if (tab == TAB_PRESETS && isBlank()) {
            // Chosen and saved without pressing "Use this bridge" first.
            usePreset(true);
        }
        if (BridgePackets.send(design, offHand)) {
            savedJson = design.toJson();
            onClose2();
        } else {
            status("Too big to save: use smaller or fewer sections", MagicUiStyle.TEXT_ERROR);
        }
    }

    @Override
    public void onClose2() {
        if (!confirmedDiscard && !design.toJson().equals(savedJson)) {
            confirmedDiscard = true;
            status("Not saved: press Cancel or Esc again to discard your changes", MagicUiStyle.TEXT_WARNING);
            return;
        }
        super.onClose2();
    }

    private void status(String text, int color) {
        status = text;
        statusColor = color;
    }

    // Files

    private BridgeDesign exported() {
        if (!onlySelectedSection || section() == null) {
            return design;
        }
        final BridgeDesign part = new BridgeDesign();
        final BridgeSection copy = section().copy();
        // Only the mixes the section uses.
        final int[] indices = new int[design.mixes.size()];
        java.util.Arrays.fill(indices, -1);
        copy.remapMixes(index -> {
            if (index >= indices.length) {
                return -1;
            }
            if (indices[index] < 0) {
                indices[index] = part.mixes.size();
                part.mixes.add(design.mixes.get(index).copy());
            }
            return indices[index];
        });
        part.sections.add(copy);
        return part;
    }

    private void writeFile() {
        if (fileName.trim().isEmpty()) {
            status("Type a name for the file first", MagicUiStyle.TEXT_WARNING);
            return;
        }
        if (BridgeDesignFiles.exists(fileName) && !status.startsWith("There is already")) {
            status("There is already a file with this name: press Save file again to overwrite it", MagicUiStyle.TEXT_WARNING);
            return;
        }
        try {
            status("Saved as magic_bridges/" + BridgeDesignFiles.write(fileName, exported()), MagicUiStyle.TEXT_OK);
            relayout();
        } catch (IOException e) {
            status("The file could not be written", MagicUiStyle.TEXT_ERROR);
        }
    }

    private void importFile(String file, boolean replace) {
        try {
            apply(BridgeDesignFiles.read(file), replace);
        } catch (IOException | IllegalArgumentException e) {
            status("The file is not a bridge design", MagicUiStyle.TEXT_ERROR);
        }
    }

    private void importText(boolean replace) {
        try {
            apply(BridgeDesign.fromJson(MinecraftClient.getInstance().keyboard.getClipboard()), replace);
        } catch (IllegalArgumentException e) {
            status("The clipboard does not have a bridge design", MagicUiStyle.TEXT_ERROR);
        }
    }

    private void apply(BridgeDesign imported, boolean replace) {
        if (imported.sections.isEmpty() && imported.mixes.isEmpty()) {
            status("There is nothing in it", MagicUiStyle.TEXT_WARNING);
            return;
        }
        if (replace) {
            design.sections.clear();
            design.mixes.clear();
        }
        design.append(imported);
        status("Imported. Sections: " + imported.sections.size() + ", mixes: " + imported.mixes.size(), MagicUiStyle.TEXT_OK);
        selectedSection = Math.max(0, design.sections.size() - imported.sections.size());
        brushMix = -1;
        sectionChanged();
    }

    // Palette

    private void fillPalette() {
        palette.clear();
        final String[] words = search.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (tab == TAB_DRAW) {
            for (int i = 0; i < design.mixes.size(); i++) {
                if (matches(design.mixes.get(i).name.toLowerCase(Locale.ROOT), words)) {
                    palette.add(BridgeCell.ofMix(i, true));
                }
            }
        }
        for (final PaletteBlock block : allBlocks) {
            if (matches(block.search, words)) {
                palette.add(BridgeCell.of(block.state, true));
            }
        }
    }

    private static boolean matches(String text, String[] words) {
        for (final String word : words) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void choose(BridgeCell cell) {
        if (tab == TAB_DRAW) {
            brushMix = cell.mix;
            if (cell.state != null) {
                brushState = cell.state;
            }
        } else if (mix() == null) {
            status("Add a mix first", MagicUiStyle.TEXT_WARNING);
        } else if (mix().entries.size() < BridgeDesign.MAX_MIX_ENTRIES) {
            mix().entries.add(new BridgeMix.Entry(cell.state, 1));
            selectedEntry = mix().entries.size() - 1;
            entryScroll = Integer.MAX_VALUE;
        }
    }

    /**
     * The block whose properties are shown: the brush, or the selected block of the mix.
     */
    private BlockState editedState() {
        if (tab == TAB_DRAW) {
            return brushMix >= 0 ? null : brushState;
        }
        return mix() != null && selectedEntry >= 0 ? mix().entries.get(selectedEntry).state : null;
    }

    private static <T extends Comparable<T>> BlockState cycle(BlockState state, Property<T> property, int by) {
        final List<T> values = new ArrayList<>(property.getValues());
        return state.with(property, values.get(Math.floorMod(values.indexOf(state.get(property)) + by, values.size())));
    }

    // Drawing on the canvas

    private void fitCanvas() {
        final BridgeSection section = section();
        if (section == null) {
            return;
        }
        final int canvasWidth = canvasRight() - MARGIN;
        final int canvasHeight = canvasBottom() - TOP;
        cellSize = Math.max(4, Math.min(24, Math.min((canvasWidth - 8) / section.getWidth(), (canvasHeight - 8) / section.getHeight())));
        panX = (canvasWidth - section.getWidth() * cellSize) / 2.0;
        panY = (canvasHeight - section.getHeight() * cellSize) / 2.0;
    }

    private boolean inCanvas(double mouseX, double mouseY) {
        return tab == TAB_DRAW && section() != null && mouseX >= MARGIN && mouseX < canvasRight() && mouseY >= TOP && mouseY < canvasBottom();
    }

    private int columnAt(double mouseX) {
        return (int) Math.floor((mouseX - MARGIN - panX) / cellSize);
    }

    private int rowAt(double mouseY) {
        return (int) Math.floor((mouseY - TOP - panY) / cellSize);
    }

    private boolean inSection(int row, int column) {
        return row >= 0 && column >= 0 && row < section().getHeight() && column < section().getWidth();
    }

    private void paint(int row, int column, boolean erase) {
        if (inSection(row, column)) {
            section().set(layer, row, column, erase ? BridgeCell.EMPTY : brushMix >= 0 ? BridgeCell.ofMix(brushMix, replaces) : BridgeCell.of(brushState, replaces));
        }
    }

    private void paintLine(int toRow, int toColumn, boolean erase) {
        final int steps = Math.max(1, Math.max(Math.abs(toRow - lastRow), Math.abs(toColumn - lastColumn)));
        for (int i = 0; i <= steps; i++) {
            paint(lastRow + Math.round((toRow - lastRow) * i / (float) steps), lastColumn + Math.round((toColumn - lastColumn) * i / (float) steps), erase);
        }
        lastRow = toRow;
        lastColumn = toColumn;
    }

    private void paintRectangle(int toRow, int toColumn, boolean erase) {
        for (int row = Math.min(lastRow, toRow); row <= Math.max(lastRow, toRow); row++) {
            for (int column = Math.min(lastColumn, toColumn); column <= Math.max(lastColumn, toColumn); column++) {
                paint(row, column, erase);
            }
        }
        lastRow = toRow;
        lastColumn = toColumn;
    }

    // Input

    @Override
    public boolean mouseClicked2(double mouseX, double mouseY, int button) {
        confirmedDiscard = confirmedDiscard && mouseY > bottom();
        if (inCanvas(mouseX, mouseY)) {
            final int row = rowAt(mouseY);
            final int column = columnAt(mouseX);
            dragButton = button;
            dragMoved = false;
            if (button == 0 || button == 1) {
                undo.push(section().copy());
                if (undo.size() > UNDO_STEPS) {
                    undo.removeLast();
                }
                if (hasShiftDown2() && hasLast) {
                    paintRectangle(row, column, button == 1);
                } else {
                    lastRow = row;
                    lastColumn = column;
                    paint(row, column, button == 1);
                }
                hasLast = true;
            }
            return true;
        }
        if (tab == TAB_PRESETS) {
            final int clicked = listRowAt(mouseX, mouseY, MARGIN, TOP, LIST_WIDTH, bottom() - TOP, presetScroll, BridgePresets.ALL.size());
            if (clicked >= 0) {
                selectedPreset = clicked;
                presetSpan = BridgePresets.ALL.get(clicked).span;
                relayout();
                return true;
            }
        } else if (tab == TAB_SECTIONS) {
            final int clicked = listRowAt(mouseX, mouseY, MARGIN, TOP, LIST_WIDTH, bottom() - 48 - TOP, sectionScroll, design.sections.size());
            if (clicked >= 0) {
                selectedSection = clicked;
                sectionChanged();
                return true;
            }
        } else if (tab == TAB_FILES) {
            final int clicked = listRowAt(mouseX, mouseY, MARGIN, TOP, LIST_WIDTH, bottom() - TOP, fileScroll, files.size());
            if (clicked >= 0) {
                selectedFile = clicked;
                final String name = files.get(clicked);
                fileName = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\.json$", "");
                relayout();
                return true;
            }
        } else if (clickPalette(mouseX, mouseY, button) || tab == TAB_MIXES && clickMixes(mouseX, mouseY)) {
            return true;
        }
        return super.mouseClicked2(mouseX, mouseY, button);
    }

    private boolean clickPalette(double mouseX, double mouseY, int button) {
        final int index = paletteIndexAt(mouseX, mouseY);
        if (index >= 0) {
            choose(palette.get(index));
            return true;
        }
        final BlockState state = editedState();
        final int row = (int) Math.floor((mouseY - propertiesTop()) / PROPERTY_ROW);
        if (state != null && mouseX >= paletteX() && mouseX < paletteX() + PALETTE_WIDTH && row >= 0 && row < Math.min(PROPERTY_ROWS, state.getProperties().size())) {
            final BlockState changed = cycle(state, new ArrayList<Property<?>>(state.getProperties()).get(row), button == 1 ? -1 : 1);
            if (tab == TAB_DRAW) {
                brushState = changed;
            } else {
                mix().entries.get(selectedEntry).state = changed;
            }
            return true;
        }
        return false;
    }

    private boolean clickMixes(double mouseX, double mouseY) {
        final int clicked = listRowAt(mouseX, mouseY, MARGIN, TOP, mixListWidth(), bottom() - 25 - TOP, mixScroll, design.mixes.size());
        if (clicked >= 0) {
            selectMix(clicked);
            return true;
        }
        final int index = entryAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        final BridgeMix.Entry entry = mix().entries.get(index);
        final double fromRight = entriesX() + entriesWidth() - mouseX;
        final int step = hasShiftDown2() ? 10 : 1;
        if (fromRight < 16) {
            mix().entries.remove(index);
            selectedEntry = -1;
            return true;
        }
        if (fromRight < 34) {
            entry.weight = Math.min(1000, entry.weight + step);
        } else if (fromRight >= 62 && fromRight < 80) {
            entry.weight = Math.max(0, entry.weight - step);
        }
        selectedEntry = index;
        return true;
    }

    @Override
    public boolean mouseDragged2(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragButton == 2) {
            panX += deltaX;
            panY += deltaY;
            dragMoved |= Math.abs(deltaX) + Math.abs(deltaY) > 0.5;
            return true;
        }
        if (dragButton >= 0) {
            if (!hasShiftDown2()) {
                paintLine(rowAt(mouseY), columnAt(mouseX), dragButton == 1);
            }
            return true;
        }
        return super.mouseDragged2(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased2(double mouseX, double mouseY, int button) {
        if (dragButton >= 0) {
            if (dragButton == 2 && !dragMoved && inCanvas(mouseX, mouseY) && inSection(rowAt(mouseY), columnAt(mouseX))) {
                final BridgeCell picked = section().get(layer, rowAt(mouseY), columnAt(mouseX));
                if (!picked.isEmpty()) {
                    brushMix = picked.mix;
                    brushState = picked.state == null ? brushState : picked.state;
                    replaces = picked.replaces;
                    relayout();
                }
            }
            dragButton = -1;
            return true;
        }
        return super.mouseReleased2(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled2(double mouseX, double mouseY, double amount) {
        final int by = -(int) Math.signum(amount);
        if (inCanvas(mouseX, mouseY)) {
            final double column = (mouseX - MARGIN - panX) / cellSize;
            final double row = (mouseY - TOP - panY) / cellSize;
            cellSize = Math.max(3, Math.min(40, cellSize - by * Math.max(1, cellSize / 6)));
            panX = mouseX - MARGIN - column * cellSize;
            panY = mouseY - TOP - row * cellSize;
        } else if (tab == TAB_PRESETS && mouseX < MARGIN + LIST_WIDTH) {
            presetScroll += by * 2;
        } else if (tab == TAB_SECTIONS && mouseX < MARGIN + LIST_WIDTH) {
            sectionScroll += by * 2;
        } else if (tab == TAB_FILES && mouseX < MARGIN + LIST_WIDTH) {
            fileScroll += by * 2;
        } else if ((tab == TAB_DRAW || tab == TAB_MIXES) && mouseX >= paletteX()) {
            paletteScroll += by;
        } else if (tab == TAB_MIXES && mouseX < MARGIN + mixListWidth()) {
            mixScroll += by * 2;
        } else if (tab == TAB_MIXES) {
            entryScroll += by;
        } else {
            return super.mouseScrolled2(mouseX, mouseY, amount);
        }
        return true;
    }

    @Override
    public boolean keyPressed2(int keyCode, int scanCode, int modifiers) {
        if (tab == TAB_DRAW && keyCode == KEY_Z && hasControlDown2() && !undo.isEmpty()) {
            design.sections.set(selectedSection, undo.pop());
            return true;
        }
        if (keyCode != KEY_ESCAPE) {
            confirmedDiscard = false;
        }
        return super.keyPressed2(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen2() {
        return false;
    }

    // Rendering

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        MagicUiStyle.drawScreen(graphicsHolder, width, height, MagicUiStyle.HEADER_HEIGHT, "MAGIC Bridge Creator", "");
        clampSelections();
        switch (tab) {
            case TAB_PRESETS:
                renderPresets(graphicsHolder, mouseX, mouseY);
                break;
            case TAB_SECTIONS:
                renderSections(graphicsHolder, mouseX, mouseY);
                break;
            case TAB_DRAW:
                renderCanvas(graphicsHolder, mouseX, mouseY);
                renderPalette(graphicsHolder, mouseX, mouseY);
                break;
            case TAB_MIXES:
                renderMixes(graphicsHolder, mouseX, mouseY);
                renderPalette(graphicsHolder, mouseX, mouseY);
                break;
            default:
                renderFiles(graphicsHolder, mouseX, mouseY);
        }
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(status, width - 180), MARGIN, height - 20, statusColor);
        super.render(graphicsHolder, mouseX, mouseY, delta);
    }

    private void renderSections(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final List<String> names = new ArrayList<>();
        design.sections.forEach(section -> names.add((names.size() + 1) + ". " + section.name));
        sectionScroll = drawList(graphicsHolder, names, selectedSection, MARGIN, TOP, LIST_WIDTH, bottom() - 48 - TOP, sectionScroll, mouseX, mouseY, "No sections");
        final BridgeSection section = section();
        if (section == null) {
            return;
        }
        final String[] labels = {"Name", "Starts after (m)", "Gap between repeats (m)", "Width (blocks)", "Height (blocks)", "Layers", "Lowest row", "Last repeat"};
        final int labelX = fieldX() - 150;
        for (int i = 0; i < labels.length; i++) {
            MagicUiStyle.drawText(graphicsHolder, labels[i], labelX, TOP + i * 24 + 6, MagicUiStyle.TEXT_SECONDARY);
        }
        final int noteX = fieldX() + 78;
        MagicUiStyle.drawText(graphicsHolder, "from the node clicked first", noteX, TOP + 30, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, "0: without a break", noteX, TOP + 54, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, "is " + section.getWidth() + ", always odd", noteX, TOP + 78, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, "is " + section.getHeight() + ", always odd", noteX, TOP + 102, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, "is " + section.getThickness(), fieldX() + 186, TOP + 126, MagicUiStyle.TEXT_MUTED);
        final int helpY = TOP + 8 * 24 + 4;
        final String[] help = {
                "Every section is repeated along the whole rail, in the order of the list.",
                "Layers: drawings one behind the other, eg the three blocks of a pillar.",
                "Build: click the two nodes of a rail with the Bridge Creator."
        };
        for (int i = 0; i < help.length; i++) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(help[i], width - MARGIN - labelX), labelX, helpY + i * 12, MagicUiStyle.TEXT_MUTED);
        }
    }

    private void renderPresets(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final List<String> names = new ArrayList<>();
        BridgePresets.ALL.forEach(entry -> names.add(entry.name));
        presetScroll = drawList(graphicsHolder, names, selectedPreset, MARGIN, TOP, LIST_WIDTH, bottom() - TOP, presetScroll, mouseX, mouseY, "");
        final int x = MARGIN + LIST_WIDTH + 14;
        final int right = width - MARGIN;
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(BridgePresets.ALL.get(selectedPreset).description, right - x), x, TOP + 4, MagicUiStyle.TEXT);
        MagicUiStyle.drawText(graphicsHolder, "Tracks", x, TOP + 22, MagicUiStyle.TEXT_SECONDARY);
        if (presetTracks > 1) {
            MagicUiStyle.drawText(graphicsHolder, "Apart (m)", x + 98, TOP + 22, MagicUiStyle.TEXT_SECONDARY);
            drawRange(graphicsHolder, x + 188, TOP + 22, presetApart, BridgePresets.apart(presetApart, presetTracks, presetEdge), BridgePresets.MIN_APART, BridgePresets.apart(BridgePresets.MAX_APART, presetTracks, presetEdge));
        }
        MagicUiStyle.drawText(graphicsHolder, "Edge (m)", x, TOP + 46, MagicUiStyle.TEXT_SECONDARY);
        drawRange(graphicsHolder, x + 90, TOP + 46, presetEdge, BridgePresets.edge(presetEdge), BridgePresets.MIN_EDGE, BridgePresets.MAX_EDGE);
        MagicUiStyle.drawText(graphicsHolder, "Span (m)", x + 186, TOP + 46, MagicUiStyle.TEXT_SECONDARY);
        drawRange(graphicsHolder, x + 276, TOP + 46, presetSpan, BridgePresets.span(presetSpan), BridgePresets.MIN_SPAN, BridgePresets.MAX_SPAN);
        final String hint = presetTracks > 1 ? "Build along one rail only. Left is as seen from the node you click first." : "Edge: free blocks beside the outer rails.";
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(hint, right - x), x, TOP + 66, MagicUiStyle.TEXT_MUTED);

        final int top = TOP + 82;
        final int bottom = bottom() - 28;
        MagicUiStyle.drawInset(graphicsHolder, x, top, right - x, bottom - top);
        final BridgeSection section = preset.sections.get(0);
        final int span = section.getThickness();
        int firstRow = section.getHeight() / 2;
        for (int row = firstRow; row >= 0; row--) {
            for (int column = 0; column < section.getWidth() * span; column++) {
                if (!section.get(column / section.getWidth(), row, column % section.getWidth()).isEmpty()) {
                    firstRow = row;
                    break;
                }
            }
        }
        final int rows = section.getHeight() - firstRow;
        final int shownLayers = span * 2 + 1;
        // From the side, two spans long, and beside it the end of the bridge at a pillar.
        final int columns = shownLayers + 3 + section.getWidth();
        final double size = Math.min((right - x - 12) / (double) columns, (bottom - top - 12) / (double) rows);
        final double x0 = x + (right - x - columns * size) / 2;
        final double y0 = top + (bottom - top - rows * size) / 2 - firstRow * size;
        final int[] clip = {x + 1, top + 1, right - 1, bottom - 1};
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingTexture(BLOCK_ATLAS);
        for (int row = firstRow; row < section.getHeight(); row++) {
            for (int i = 0; i < shownLayers; i++) {
                for (int column = section.getWidth() - 1; column >= 0; column--) {
                    final BridgeCell cell = section.get(i % span, row, column);
                    if (!cell.isEmpty()) {
                        drawBlock(guiDrawing, presetState(cell), x0 + i * size, y0 + row * size, size, clip);
                        break;
                    }
                }
            }
            for (int column = 0; column < section.getWidth(); column++) {
                drawBlock(guiDrawing, presetState(section.get(0, row, column)), x0 + (shownLayers + 3 + column) * size, y0 + row * size, size, clip);
            }
        }
        guiDrawing.finishDrawingTexture();
        guiDrawing.beginDrawingRectangle();
        // Whole pixels: a line of one pixel between two of them may not be drawn at all.
        final double railY = Math.round(y0 + (section.getHeight() / 2 + 1) * size);
        fill(guiDrawing, x0, railY - 1, x0 + shownLayers * size, railY, MagicUiStyle.COLOR_ACCENT, clip);
        final int apart = BridgePresets.apart(presetApart, presetTracks, presetEdge);
        final long frame = Math.max(3, Math.round(size));
        for (int i = 0; i < presetTracks; i++) {
            // Seen from the second node: the first track from the left is on the right.
            final int column = section.railColumn() + (presetTrack - i) * apart;
            outline(guiDrawing, Math.round(x0 + (shownLayers + 3 + column) * size), railY - frame, frame, i == presetTrack ? MagicUiStyle.COLOR_ACCENT : 0xFFFFFFFF, clip);
        }
        guiDrawing.finishDrawingRectangle();
    }

    /**
     * The values a field takes, or the one used instead of what is typed.
     */
    private static void drawRange(GraphicsHolder graphicsHolder, int x, int y, int typed, int used, int min, int max) {
        MagicUiStyle.drawText(graphicsHolder, typed == used ? min + "-" + max : "is " + used, x, y, typed == used ? MagicUiStyle.TEXT_MUTED : MagicUiStyle.TEXT_WARNING);
    }

    private BlockState presetState(BridgeCell cell) {
        return cell.mix < 0 ? cell.state : preset.mixes.get(cell.mix).mainState();
    }

    private void renderCanvas(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final int right = canvasRight();
        final int bottom = canvasBottom();
        MagicUiStyle.drawInset(graphicsHolder, MARGIN - 1, TOP - 1, right - MARGIN + 2, bottom - TOP + 2);
        final BridgeSection section = section();
        if (section == null) {
            MagicUiStyle.drawCenteredText(graphicsHolder, "Add a section first", (MARGIN + right) / 2, (TOP + bottom) / 2, MagicUiStyle.TEXT_MUTED);
            return;
        }
        final double x0 = MARGIN + panX;
        final double y0 = TOP + panY;
        final int[] clip = {MARGIN, TOP, right, bottom};
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        fill(guiDrawing, x0, y0, x0 + section.getWidth() * cellSize, y0 + section.getHeight() * cellSize, COLOR_GRID, clip);
        for (int row = 0; row < section.getHeight(); row++) {
            for (int column = 0; column < section.getWidth(); column++) {
                fill(guiDrawing, x0 + column * cellSize, y0 + row * cellSize, x0 + (column + 1) * cellSize - 1, y0 + (row + 1) * cellSize - 1, COLOR_CELL, clip);
            }
        }
        guiDrawing.finishDrawingRectangle();

        guiDrawing.beginDrawingTexture(BLOCK_ATLAS);
        for (int row = 0; row < section.getHeight(); row++) {
            for (int column = 0; column < section.getWidth(); column++) {
                drawBlock(guiDrawing, shownState(section.get(layer, row, column)), x0 + column * cellSize, y0 + row * cellSize, cellSize - 1, clip);
            }
        }
        guiDrawing.finishDrawingTexture();

        final int hoveredRow = rowAt(mouseY);
        final int hoveredColumn = columnAt(mouseX);
        final boolean hovering = inCanvas(mouseX, mouseY) && inSection(hoveredRow, hoveredColumn);
        guiDrawing.beginDrawingRectangle();
        for (int row = 0; row < section.getHeight(); row++) {
            for (int column = 0; column < section.getWidth(); column++) {
                final BridgeCell cell = section.get(layer, row, column);
                final double x = x0 + column * cellSize;
                final double y = y0 + row * cellSize;
                if (cell.state != null && cell.state.isAir()) {
                    fill(guiDrawing, x, y, x + cellSize - 1, y + cellSize - 1, COLOR_AIR, clip);
                }
                if (cell.mix >= 0) {
                    outline(guiDrawing, x, y, cellSize - 1, COLOR_MIX, clip);
                }
                if (!cell.isEmpty() && !cell.replaces) {
                    fill(guiDrawing, x, y, x + Math.max(2, cellSize / 4), y + Math.max(2, cellSize / 4), COLOR_ONLY_AIR, clip);
                }
            }
        }
        // The cell the rail runs through.
        outline(guiDrawing, x0 + section.railColumn() * cellSize - 1, y0 + section.getHeight() / 2 * cellSize - 1, cellSize + 1, MagicUiStyle.COLOR_ACCENT, clip);
        if (hovering) {
            outline(guiDrawing, x0 + hoveredColumn * cellSize, y0 + hoveredRow * cellSize, cellSize - 1, 0xFFFFFFFF, clip);
        }
        guiDrawing.finishDrawingRectangle();

        final String first = hovering
                ? (hoveredColumn - section.railColumn()) + ", " + (section.getHeight() / 2 - hoveredRow) + ": " + describe(section.get(layer, hoveredRow, hoveredColumn))
                : "Pink frame: the rail. Seen from the second node, looking back to the first.";
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(first, right - MARGIN), MARGIN, bottom + 4, MagicUiStyle.TEXT_SECONDARY);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Left: draw. Right: erase. Shift: rectangle. Middle: pick, move. Ctrl+Z: undo.", right - MARGIN), MARGIN, bottom + 15, MagicUiStyle.TEXT_MUTED);
    }

    private void renderPalette(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final int x = paletteX();
        if (tab == TAB_DRAW) {
            final BridgeSection section = section();
            MagicUiStyle.drawCenteredText(graphicsHolder, "Layer " + (layer + 1) + " / " + (section == null ? 1 : section.getThickness()), x + PALETTE_WIDTH / 2, TOP + 6, MagicUiStyle.TEXT);
        } else {
            MagicUiStyle.drawText(graphicsHolder, "Click a block to add it to the mix.", x, TOP + 6, MagicUiStyle.TEXT_SECONDARY);
            MagicUiStyle.drawText(graphicsHolder, "Mixes are first in the Draw tab's list.", x, TOP + 18, MagicUiStyle.TEXT_MUTED);
        }

        final BlockState edited = editedState();
        final BlockState shown = tab == TAB_DRAW && brushMix >= 0 ? design.mixes.get(brushMix).mainState() : edited;
        final int rows = paletteRows();
        final int top = paletteTop();
        paletteScroll = clampScroll(paletteScroll, (palette.size() + PALETTE_COLUMNS - 1) / PALETTE_COLUMNS, rows);
        MagicUiStyle.drawInset(graphicsHolder, x, top, PALETTE_WIDTH, rows * PALETTE_CELL + 2);
        final int first = paletteScroll * PALETTE_COLUMNS;
        final int last = Math.min(palette.size(), first + rows * PALETTE_COLUMNS);

        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingTexture(BLOCK_ATLAS);
        drawBlock(guiDrawing, shown, x, TOP + 48, 16, MagicUiStyle.NO_CLIP);
        for (int i = first; i < last; i++) {
            drawBlock(guiDrawing, shownState(palette.get(i)), paletteCellX(i), paletteCellY(i), 16, MagicUiStyle.NO_CLIP);
        }
        guiDrawing.finishDrawingTexture();

        final int hovered = paletteIndexAt(mouseX, mouseY);
        guiDrawing.beginDrawingRectangle();
        if (shown != null && shown.isAir()) {
            guiDrawing.drawRectangle(x, TOP + 48, x + 16, TOP + 64, COLOR_AIR);
        }
        for (int i = first; i < last; i++) {
            final BridgeCell cell = palette.get(i);
            if (cell.state != null && cell.state.isAir()) {
                guiDrawing.drawRectangle(paletteCellX(i), paletteCellY(i), paletteCellX(i) + 16, paletteCellY(i) + 16, COLOR_AIR);
            }
            if (cell.mix >= 0) {
                outline(guiDrawing, paletteCellX(i) - 1, paletteCellY(i) - 1, 18, COLOR_MIX, MagicUiStyle.NO_CLIP);
            }
            if (i == hovered) {
                outline(guiDrawing, paletteCellX(i) - 1, paletteCellY(i) - 1, 18, 0xFFFFFFFF, MagicUiStyle.NO_CLIP);
            }
        }
        final int totalRows = (palette.size() + PALETTE_COLUMNS - 1) / PALETTE_COLUMNS;
        if (totalRows > rows) {
            final int trackHeight = rows * PALETTE_CELL;
            final int thumbY = top + trackHeight * paletteScroll / totalRows;
            MagicUiStyle.drawScrollBar(guiDrawing, x + PALETTE_WIDTH - 5, x + PALETTE_WIDTH - 2, top + 1, top + 1 + trackHeight, thumbY + 1, thumbY + Math.max(6, trackHeight * rows / totalRows), false);
        }
        guiDrawing.finishDrawingRectangle();

        final String label = hovered >= 0 ? describe(palette.get(hovered)) : tab == TAB_DRAW && brushMix >= 0 ? describe(BridgeCell.ofMix(brushMix, true)) : edited == null ? "" : blockName(edited);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(label, PALETTE_WIDTH - 20), x + 20, TOP + 52, hovered >= 0 ? MagicUiStyle.TEXT_ACCENT : MagicUiStyle.TEXT);
        if (edited != null) {
            int row = 0;
            for (final Property<?> property : edited.getProperties()) {
                if (row == PROPERTY_ROWS) {
                    break;
                }
                final int y = propertiesTop() + row * PROPERTY_ROW;
                final boolean over = mouseX >= x && mouseX < x + PALETTE_WIDTH && mouseY >= y && mouseY < y + PROPERTY_ROW;
                MagicUiStyle.drawText(graphicsHolder, property.getName(), x + 2, y + 1, MagicUiStyle.TEXT_MUTED);
                MagicUiStyle.drawText(graphicsHolder, value(edited, property), x + 100, y + 1, over ? MagicUiStyle.TEXT_ACCENT : MagicUiStyle.TEXT_SECONDARY);
                row++;
            }
        }
    }

    private void renderMixes(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final List<String> names = new ArrayList<>();
        design.mixes.forEach(mix -> names.add(mix.name));
        mixScroll = drawList(graphicsHolder, names, selectedMix, MARGIN, TOP, mixListWidth(), bottom() - 25 - TOP, mixScroll, mouseX, mouseY, "No mixes yet");
        final BridgeMix mix = mix();
        if (mix == null) {
            return;
        }
        final int x = entriesX();
        final int right = x + entriesWidth();
        MagicUiStyle.drawText(graphicsHolder, "Name", x, TOP + 6, MagicUiStyle.TEXT_SECONDARY);
        final int rows = entryRows();
        entryScroll = clampScroll(entryScroll, mix.entries.size(), rows);
        if (mix.entries.isEmpty()) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Empty: click blocks on the right", entriesWidth()), x, entriesTop() + 6, MagicUiStyle.TEXT_MUTED);
        }
        final int last = Math.min(mix.entries.size(), entryScroll + rows);
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        for (int i = entryScroll; i < last; i++) {
            final int y = entriesTop() + (i - entryScroll) * ENTRY_ROW;
            guiDrawing.drawRectangle(x, y, right, y + ENTRY_ROW - 2, i == selectedEntry ? 0xFF4A1E64 : 0x60000000);
        }
        guiDrawing.finishDrawingRectangle();
        guiDrawing.beginDrawingTexture(BLOCK_ATLAS);
        for (int i = entryScroll; i < last; i++) {
            drawBlock(guiDrawing, mix.entries.get(i).state, x + 2, entriesTop() + (i - entryScroll) * ENTRY_ROW + 2, 16, MagicUiStyle.NO_CLIP);
        }
        guiDrawing.finishDrawingTexture();
        final int total = Math.max(1, mix.entries.stream().mapToInt(entry -> entry.state == null ? 0 : entry.weight).sum());
        for (int i = entryScroll; i < last; i++) {
            final BridgeMix.Entry entry = mix.entries.get(i);
            final int y = entriesTop() + (i - entryScroll) * ENTRY_ROW + 6;
            final String name = entry.state == null ? "Unknown block" : Math.round(100.0 * entry.weight / total) + "% " + blockName(entry.state);
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(name, entriesWidth() - 24 - 82), x + 22, y, entry.state == null ? MagicUiStyle.TEXT_ERROR : MagicUiStyle.TEXT);
            MagicUiStyle.drawCenteredText(graphicsHolder, "-", right - 71, y, MagicUiStyle.TEXT_ACCENT);
            MagicUiStyle.drawCenteredText(graphicsHolder, String.valueOf(entry.weight), right - 48, y, MagicUiStyle.TEXT);
            MagicUiStyle.drawCenteredText(graphicsHolder, "+", right - 25, y, MagicUiStyle.TEXT_ACCENT);
            MagicUiStyle.drawCenteredText(graphicsHolder, "x", right - 8, y, MagicUiStyle.TEXT_ERROR);
        }
    }

    private void renderFiles(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        fileScroll = drawList(graphicsHolder, files, selectedFile, MARGIN, TOP, LIST_WIDTH, bottom() - TOP, fileScroll, mouseX, mouseY, "No files in magic_bridges");
        final int x = fieldX() - 150;
        MagicUiStyle.drawSection(graphicsHolder, "Export", x, TOP, 296);
        MagicUiStyle.drawSection(graphicsHolder, "Import", x, TOP + 72, 296);
        MagicUiStyle.drawText(graphicsHolder, "of the list", x + 206, TOP + 94, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, "in the clipboard", x + 206, TOP + 118, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Files are in the folder magic_bridges of the game.", width - MARGIN - x), x, TOP + 146, MagicUiStyle.TEXT_MUTED);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Add keeps your sections, Replace removes them first.", width - MARGIN - x), x, TOP + 158, MagicUiStyle.TEXT_MUTED);
    }

    private static int drawList(GraphicsHolder graphicsHolder, List<String> names, int selected, int x, int y, int listWidth, int listHeight, int scroll, int mouseX, int mouseY, String emptyText) {
        MagicUiStyle.drawInset(graphicsHolder, x, y, listWidth, listHeight);
        final int rows = (listHeight - 4) / LIST_ROW;
        final int firstRow = clampScroll(scroll, names.size(), rows);
        final int hovered = listRowAt(mouseX, mouseY, x, y, listWidth, listHeight, firstRow, names.size());
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        for (int i = firstRow; i < Math.min(names.size(), firstRow + rows); i++) {
            if (i == selected || i == hovered) {
                final int rowY = y + 2 + (i - firstRow) * LIST_ROW;
                guiDrawing.drawRectangle(x + 2, rowY, x + listWidth - 2, rowY + LIST_ROW, i == selected ? 0xFF4A1E64 : 0xFF2A1836);
            }
        }
        if (names.size() > rows) {
            final int track = rows * LIST_ROW;
            final int thumb = y + 2 + track * firstRow / names.size();
            MagicUiStyle.drawScrollBar(guiDrawing, x + listWidth - 5, x + listWidth - 2, y + 2, y + 2 + track, thumb, thumb + Math.max(6, track * rows / names.size()), false);
        }
        guiDrawing.finishDrawingRectangle();
        for (int i = firstRow; i < Math.min(names.size(), firstRow + rows); i++) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(names.get(i), listWidth - 16), x + 6, y + 5 + (i - firstRow) * LIST_ROW, i == selected ? MagicUiStyle.TEXT_ACCENT : MagicUiStyle.TEXT);
        }
        if (names.isEmpty()) {
            MagicUiStyle.drawText(graphicsHolder, emptyText, x + 6, y + 6, MagicUiStyle.TEXT_MUTED);
        }
        return firstRow;
    }

    private static int listRowAt(double mouseX, double mouseY, int x, int y, int listWidth, int listHeight, int firstRow, int size) {
        final int rows = (listHeight - 4) / LIST_ROW;
        final int row = (int) Math.floor((mouseY - y - 2) / LIST_ROW);
        return mouseX >= x && mouseX < x + listWidth && row >= 0 && row < rows && firstRow + row < size ? firstRow + row : -1;
    }

    private static int clampScroll(int scroll, int size, int rows) {
        return Math.max(0, Math.min(size - rows, scroll));
    }

    private int entriesTop() {
        return TOP + 26;
    }

    private int entryRows() {
        return Math.max(1, (bottom() - entriesTop()) / ENTRY_ROW);
    }

    private int entryAt(double mouseX, double mouseY) {
        final int row = (int) Math.floor((mouseY - entriesTop()) / ENTRY_ROW);
        return mix() != null && mouseX >= entriesX() && mouseX < entriesX() + entriesWidth() && row >= 0 && row < entryRows() && entryScroll + row < mix().entries.size() ? entryScroll + row : -1;
    }

    private int paletteCellX(int index) {
        return paletteX() + 3 + index % PALETTE_COLUMNS * PALETTE_CELL;
    }

    private int paletteCellY(int index) {
        return paletteTop() + 2 + (index / PALETTE_COLUMNS - paletteScroll) * PALETTE_CELL;
    }

    private int paletteIndexAt(double mouseX, double mouseY) {
        final int column = (int) Math.floor((mouseX - paletteX() - 2) / PALETTE_CELL);
        final int row = (int) Math.floor((mouseY - paletteTop() - 1) / PALETTE_CELL);
        if (column < 0 || column >= PALETTE_COLUMNS || row < 0 || row >= paletteRows()) {
            return -1;
        }
        final int index = (paletteScroll + row) * PALETTE_COLUMNS + column;
        return index < palette.size() ? index : -1;
    }

    private BlockState shownState(BridgeCell cell) {
        return cell.mix < 0 ? cell.state : cell.mix < design.mixes.size() ? design.mixes.get(cell.mix).mainState() : null;
    }

    private String describe(BridgeCell cell) {
        if (cell.mix >= 0) {
            return "Mix: " + (cell.mix < design.mixes.size() ? design.mixes.get(cell.mix).name : "?");
        }
        return cell.state == null ? "nothing" : blockName(cell.state);
    }

    private static String blockName(BlockState state) {
        return state.isAir() ? "Air (clears blocks)" : state.getBlock().getName().getString();
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return BridgeCell.valueName(property, state.get(property));
    }

    /**
     * A block as a flat picture; slabs as their half. Inside {@code beginDrawingTexture} of the block atlas.
     */
    private static void drawBlock(GuiDrawing guiDrawing, BlockState state, double x, double y, double size, int[] clip) {
        if (state == null || state.isAir()) {
            return;
        }
        double from = 0;
        double to = 1;
        if (state.getBlock() instanceof SlabBlock && state.get(SlabBlock.TYPE) != SlabType.DOUBLE) {
            from = state.get(SlabBlock.TYPE) == SlabType.TOP ? 0 : 0.5;
            to = from + 0.5;
        }
        final double x1 = Math.max(x, clip[0]);
        final double x2 = Math.min(x + size, clip[2]);
        final double y1 = Math.max(y + size * from, clip[1]);
        final double y2 = Math.min(y + size * to, clip[3]);
        if (x1 >= x2 || y1 >= y2) {
            return;
        }
        final Sprite sprite = McClientCompat.getBlockSprite(state);
        final float u = sprite.getMinU();
        final float v = sprite.getMinV();
        final double uSize = (sprite.getMaxU() - u) / size;
        final double vSize = (sprite.getMaxV() - v) / size;
        guiDrawing.drawTexture(x1, y1, x2, y2, (float) (u + (x1 - x) * uSize), (float) (v + (y1 - y) * vSize), (float) (u + (x2 - x) * uSize), (float) (v + (y2 - y) * vSize));
    }

    private static void fill(GuiDrawing guiDrawing, double x1, double y1, double x2, double y2, int color, int[] clip) {
        final double left = Math.max(x1, clip[0]);
        final double top = Math.max(y1, clip[1]);
        final double right = Math.min(x2, clip[2]);
        final double bottom = Math.min(y2, clip[3]);
        if (left < right && top < bottom) {
            guiDrawing.drawRectangle(left, top, right, bottom, color);
        }
    }

    private static void outline(GuiDrawing guiDrawing, double x, double y, double size, int color, int[] clip) {
        fill(guiDrawing, x, y, x + size, y + 1, color, clip);
        fill(guiDrawing, x, y + size - 1, x + size, y + size, color, clip);
        fill(guiDrawing, x, y, x + 1, y + size, color, clip);
        fill(guiDrawing, x + size - 1, y, x + size, y + size, color, clip);
    }

    private static final class PaletteBlock {
        private final BlockState state;
        private final String search;

        private PaletteBlock(BlockState state, String search) {
            this.state = state;
            this.search = search;
        }
    }
}
