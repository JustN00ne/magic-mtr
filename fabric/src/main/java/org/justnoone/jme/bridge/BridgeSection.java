/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import net.minecraft.block.Block;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A cross section that is repeated along the rail: a grid of cells {@link #width} across and {@link #height} tall, and
 * {@link #thickness} such grids one behind the other. The rail runs through the middle cell.
 */
public final class BridgeSection {

    public static final int MAX_SIZE = 101;
    public static final int MAX_THICKNESS = 64;
    public static final int MAX_CELLS = 65_536;
    private static final int CELL_EMPTY = 0;
    private static final int CELL_BLOCK = 1;
    private static final int CELL_MIX = 2;

    public String name;
    /**
     * Metres from the node clicked first to the first repetition.
     */
    public double start;
    /**
     * Metres left free between two repetitions.
     */
    public double gap;
    /**
     * Stored for other readers of the format; not used.
     */
    double step = 1;
    /**
     * Whether the grids after the first follow it along the rail, or lie before it.
     */
    public boolean forwards = true;
    /**
     * Whether the section stands on the ground: its lowest row goes on down to it, and nothing that only replaces air is
     * built under it.
     */
    public boolean ground;
    /**
     * Whether the repetitions are stretched or squeezed along the rail so that the last one is whole.
     */
    public boolean fit;
    /**
     * How many blocks the middle column is to the right of the rail in the drawing, for a bridge with more tracks.
     */
    public int shift;
    private int width;
    private int height;
    private int thickness;
    private BridgeCell[] cells;

    public BridgeSection(String name) {
        this(name, 11, 11, 1);
    }

    private BridgeSection(String name, int width, int height, int thickness) {
        this.name = name;
        this.width = width;
        this.height = height;
        this.thickness = thickness;
        cells = emptyCells(width * height * thickness);
    }

    /**
     * @throws IllegalArgumentException if the numbers make no sense
     */
    static BridgeSection read(String name, int width, int height, double start, double step, double gap, int thickness, boolean forwards, List<String> blockNames, boolean hasBlockNames, byte[] cellBytes) {
        if (width < 1 || height < 1 || thickness < 1 || width > MAX_SIZE || height > MAX_SIZE || thickness > MAX_THICKNESS || (long) width * height * thickness > MAX_CELLS) {
            throw new IllegalArgumentException("Section size " + width + " x " + height + " x " + thickness);
        }
        final BridgeSection section = new BridgeSection(name.length() > 64 ? name.substring(0, 64) : name, width, height, thickness);
        section.start = finite(start);
        section.step = step > 0 && finite(step) > 0 ? step : 1;
        section.gap = finite(gap);
        section.forwards = forwards;
        final List<BridgeCell> read = hasBlockNames ? readCells(cellBytes, blockNames) : readOldCells(cellBytes);
        if (read.size() == section.cells.length) {
            section.cells = read.toArray(new BridgeCell[0]);
        }
        return section;
    }

    public BridgeSection copy() {
        final BridgeSection copy = new BridgeSection(name, width, height, thickness);
        copy.start = start;
        copy.step = step;
        copy.gap = gap;
        copy.forwards = forwards;
        copy.ground = ground;
        copy.fit = fit;
        copy.shift = shift;
        copy.cells = cells.clone();
        return copy;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getThickness() {
        return thickness;
    }

    /**
     * The column the rail runs through; it may be outside the drawing.
     */
    public int railColumn() {
        return width / 2 - shift;
    }

    static int validShift(double shift) {
        return (int) Math.max(-MAX_SIZE, Math.min(MAX_SIZE, shift));
    }

    /**
     * @param row 0 is the top
     */
    public BridgeCell get(int slice, int row, int column) {
        return cells[(slice * height + row) * width + column];
    }

    public void set(int slice, int row, int column, BridgeCell cell) {
        cells[(slice * height + row) * width + column] = cell;
    }

    /**
     * Changes the size, keeping the middle where it is. Width and height are made odd, so there is a middle cell.
     */
    public void resize(int newWidth, int newHeight, int newThickness) {
        final int w = Math.max(1, Math.min(MAX_SIZE, newWidth)) | 1;
        final int h = Math.max(1, Math.min(MAX_SIZE, newHeight)) | 1;
        final int t = Math.max(1, Math.min(Math.min(MAX_THICKNESS, MAX_CELLS / (w * h)), newThickness));
        final BridgeSection resized = new BridgeSection(name, w, h, t);
        final int dx = w / 2 - width / 2;
        final int dy = h / 2 - height / 2;
        for (int slice = 0; slice < Math.min(t, thickness); slice++) {
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    if (row + dy >= 0 && row + dy < h && column + dx >= 0 && column + dx < w) {
                        resized.set(slice, row + dy, column + dx, get(slice, row, column));
                    }
                }
            }
        }
        width = w;
        height = h;
        thickness = t;
        cells = resized.cells;
    }

    /**
     * Gives every cell with a mix the mix's new index (-1: the cell becomes empty).
     */
    public void remapMixes(java.util.function.IntUnaryOperator newIndex) {
        for (int i = 0; i < cells.length; i++) {
            if (cells[i].mix >= 0) {
                cells[i] = BridgeCell.ofMix(newIndex.applyAsInt(cells[i].mix), cells[i].replaces);
            }
        }
    }

    public boolean isBlank() {
        return Arrays.stream(cells).allMatch(BridgeCell::isEmpty);
    }

    List<String> blockNames() {
        final java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        for (final BridgeCell cell : cells) {
            if (cell.state != null) {
                names.add(BridgeCell.blockName(cell.state));
            }
        }
        return new ArrayList<>(names);
    }

    byte[] cellBytes(List<String> blockNames) {
        final java.util.Map<String, Integer> indices = new java.util.HashMap<>();
        for (int i = 0; i < blockNames.size(); i++) {
            indices.put(blockNames.get(i), i);
        }
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (final DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(cells.length);
            for (final BridgeCell cell : cells) {
                if (cell.mix >= 0) {
                    out.writeByte(CELL_MIX);
                    out.writeInt(cell.mix);
                } else if (cell.state != null) {
                    out.writeByte(CELL_BLOCK);
                    out.writeInt(indices.get(BridgeCell.blockName(cell.state)));
                    out.writeUTF(BridgeCell.properties(cell.state));
                } else {
                    out.writeByte(CELL_EMPTY);
                }
                out.writeBoolean(cell.replaces);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    private static List<BridgeCell> readCells(byte[] bytes, List<String> blockNames) {
        final List<BridgeCell> read = new ArrayList<>();
        try (final DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            final int size = Math.min(MAX_CELLS, in.readInt());
            for (int i = 0; i < size; i++) {
                final int type = in.readByte();
                net.minecraft.block.BlockState state = null;
                int mix = -1;
                if (type == CELL_BLOCK) {
                    final int index = in.readInt();
                    final String properties = in.readUTF();
                    state = index >= 0 && index < blockNames.size() ? BridgeCell.parse(blockNames.get(index), properties) : null;
                } else if (type == CELL_MIX) {
                    mix = in.readInt();
                } else if (type != CELL_EMPTY) {
                    throw new IllegalArgumentException("Cell type " + type);
                }
                final boolean replaces = in.readBoolean();
                read.add(mix >= 0 ? BridgeCell.ofMix(mix, replaces) : BridgeCell.of(state, replaces));
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("The cells are cut short", e);
        }
        return read;
    }

    /**
     * The oldest version of the format: raw block state numbers.
     */
    private static List<BridgeCell> readOldCells(byte[] bytes) {
        final List<BridgeCell> read = new ArrayList<>();
        try (final DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            final int size = Math.min(MAX_CELLS, in.readInt());
            for (int i = 0; i < size; i++) {
                final net.minecraft.block.BlockState state = in.readBoolean() ? Block.getStateFromRawId(in.readInt()) : null;
                read.add(BridgeCell.of(state, in.readBoolean()));
            }
        } catch (IOException e) {
            read.clear();
        }
        return read;
    }

    private static BridgeCell[] emptyCells(int count) {
        final BridgeCell[] empty = new BridgeCell[count];
        Arrays.fill(empty, BridgeCell.EMPTY);
        return empty;
    }

    private static double finite(double value) {
        return Double.isNaN(value) || Double.isInfinite(value) ? 0 : Math.max(0, Math.min(100_000, value));
    }
}
