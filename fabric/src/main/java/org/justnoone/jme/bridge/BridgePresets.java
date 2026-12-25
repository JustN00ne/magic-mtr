package org.justnoone.jme.bridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Ready-made bridges, drawn for a width and a span. Each is one section: a whole span, with a pillar's middle at its
 * start, that is stretched to fit the rail a whole number of times and stands on the ground.
 */
public final class BridgePresets {

    public static final int MAX_TRACKS = 4;
    public static final int MIN_EDGE = 1;
    public static final int MAX_EDGE = 6;
    public static final int MIN_APART = 2;
    public static final int MAX_APART = 8;
    /**
     * The most free blocks to the left and right of the rail together.
     */
    static final int MAX_ROOM = 24;
    public static final int MIN_SPAN = 12;
    public static final int MAX_SPAN = 40;

    private static final String STONE = "stone_bricks|stone_bricks|stone_bricks|stone_bricks|mossy_stone_bricks|cracked_stone_bricks";
    private static final String TRACK_BED = "andesite";

    public static final List<Preset> ALL = Collections.unmodifiableList(Arrays.asList(
            new Preset("Stone viaduct", "Round arches with a parapet and a turret on every pillar.", 20, BridgePresets::stoneViaduct),
            new Preset("Brick arcade", "A low wall of stone arches filled in with bricks.", 12, BridgePresets::brickArcade),
            new Preset("Concrete arches", "Wide white arches that carry the deck on thin columns.", 40, BridgePresets::concreteArches),
            new Preset("Red truss, stone towers", "A closed truss between stone towers. The train runs through it.", 28, BridgePresets::redTruss),
            new Preset("Truss on stone arches", "An open truss on a dark girder, over stone arches.", 24, BridgePresets::trussOnArches),
            new Preset("Timber trestle", "A wooden lattice with one large arch in every span.", 40, BridgePresets::timberTrestle),
            new Preset("Lattice towers", "A timber girder on tall braced towers.", 28, BridgePresets::latticeTowers),
            new Preset("Sandstone, stepped", "Sandstone pillars with stepped heads, and lanterns.", 16, BridgePresets::sandstone),
            new Preset("Steel arches, brick pillars", "Flat dark arches between brick pillars with lamps.", 32, BridgePresets::steelArches)
    ));

    private BridgePresets() {
    }

    /**
     * The span a preset is drawn with: its patterns repeat every 4 blocks.
     */
    public static int span(int span) {
        return Math.max(MIN_SPAN, Math.min(MAX_SPAN, Math.round(span / 4F) * 4));
    }

    public static int edge(int edge) {
        return Math.max(MIN_EDGE, Math.min(MAX_EDGE, edge));
    }

    /**
     * The distance between tracks that is used: the bridge cannot be wider than {@link #MAX_ROOM} allows.
     */
    public static int apart(int apart, int tracks, int edge) {
        final int widest = tracks > 1 ? (MAX_ROOM - 2 * edge(edge)) / (tracks - 1) : MAX_APART;
        return Math.max(MIN_APART, Math.min(Math.min(MAX_APART, widest), apart));
    }

    // The bridges. s: along the rail, 0 is the middle of a pillar. y: 0 is the cell the rail runs through.
    // c: across, 0 is the rail; left and right are the bridge's edges.

    private static Drawing stoneViaduct(Shape b, Drawing d) {
        final int pillar = Math.max(1, b.span / 12);
        final int rise = Math.min(12, b.span / 2 - pillar);
        final int bottom = -4 - rise;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            final boolean atPillar = fromPillar <= pillar;
            deck(b, d, s, STONE, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                for (int y = -2; y >= bottom; y--) {
                    final int above = y - arch(b, s, pillar, rise, -4);
                    if (atPillar || above > 0) {
                        d.set(s, y, c, !atPillar && face && above == 1 ? "polished_andesite" : STONE);
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                if (atPillar) {
                    for (int y = 1; y >= bottom; y--) {
                        d.set(s, y, y >= -3 ? out : side, STONE);
                    }
                    d.set(s, 1, side, STONE);
                    d.set(s, 0, side, STONE);
                    d.set(s, 2, side, "stone_brick_slab[type=bottom]");
                    d.set(s, 2, out, "stone_brick_slab[type=bottom]");
                    d.set(s, -4, out, "stone_brick_slab[type=top]");
                } else {
                    d.set(s, -1, out, "stone_brick_slab[type=top]");
                    d.set(s, 0, side, s % 2 == 0 ? STONE : "stone_brick_slab[type=bottom]");
                }
            }
        }
        return d;
    }

    private static Drawing brickArcade(Shape b, Drawing d) {
        final int pillar = 1;
        final int rise = Math.min(6, b.span / 2 - pillar);
        final int bottom = -3 - rise;
        for (int s = 0; s < b.span; s++) {
            final boolean atPillar = b.fromPillar(s) <= pillar;
            deck(b, d, s, STONE, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                for (int y = -2; y >= bottom; y--) {
                    if (atPillar || y > arch(b, s, pillar, rise, -3)) {
                        d.set(s, y, c, STONE);
                    } else if (!face) {
                        d.set(s, y, c, "bricks");
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                if (b.fromPillar(s) == 0) {
                    for (int y = 1; y >= bottom; y--) {
                        d.set(s, y, out, STONE);
                    }
                    d.set(s, 1, side, STONE);
                    d.set(s, 2, out, "stone_brick_wall");
                } else {
                    d.set(s, -1, out, "stone_brick_slab[type=top]");
                }
                d.set(s, 0, side, b.fromPillar(s) == 0 ? STONE : "stone_brick_wall");
            }
        }
        return d;
    }

    private static Drawing concreteArches(Shape b, Drawing d) {
        final String grey = "light_gray_concrete";
        final int pillar = Math.max(1, b.span / 16);
        final int rise = Math.min(14, b.span / 2 - pillar);
        final int bottom = -4 - rise;
        for (int s = 0; s < b.span; s++) {
            final boolean atPillar = b.fromPillar(s) <= pillar;
            deck(b, d, s, grey, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                final boolean rib = c <= b.left + 1 || c >= b.right - 1;
                for (int y = -2; y >= bottom; y--) {
                    final int above = y - arch(b, s, pillar, rise, -4);
                    if (atPillar || y == -2) {
                        d.set(s, y, c, grey);
                    } else if (above > 0 && above <= 2) {
                        d.set(s, y, c, rib ? "white_concrete" : null);
                    } else if (above > 2 && rib) {
                        // The columns between the arch and the deck, with small heads.
                        d.set(s, y, c, b.fromPillar(s) % 4 == 0 ? grey : y == -3 && b.fromPillar(s) % 2 == 1 ? "smooth_stone_slab[type=top]" : null);
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                d.set(s, 0, side, atPillar ? grey : "andesite_wall");
                d.set(s, -1, out, "smooth_stone_slab[type=top]");
                if (atPillar) {
                    d.set(s, 1, side, "smooth_stone_slab[type=bottom]");
                    for (int y = -2; y >= bottom; y--) {
                        d.set(s, y, out, grey);
                    }
                }
            }
        }
        return d;
    }

    private static Drawing redTruss(Shape b, Drawing d) {
        final String red = "red_terracotta";
        final String thin = "red_nether_bricks";
        final int pillar = Math.max(1, b.span / 14);
        // Seven free blocks above the deck, for pantographs and overhead lines.
        final int top = 7;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            final boolean atPillar = fromPillar <= pillar;
            deck(b, d, s, red, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                if (atPillar) {
                    for (int y = -2; y >= -6; y--) {
                        d.set(s, y, c, STONE);
                    }
                } else if (s % 4 == 0) {
                    d.set(s, -2, c, "red_nether_bricks");
                    d.set(s, top, c, red);
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                if (atPillar) {
                    for (int y = top + 2; y >= -6; y--) {
                        d.set(s, y, side, STONE);
                        d.set(s, y, out, STONE);
                    }
                    d.set(s, top + 3, side, "stone_brick_slab[type=bottom]");
                    d.set(s, top + 3, out, "stone_brick_slab[type=bottom]");
                } else {
                    d.set(s, -2, side, red);
                    d.set(s, -3, side, s % 2 == 0 ? "red_nether_bricks" : "red_nether_brick_slab[type=top]");
                    d.set(s, 0, side, red);
                    d.set(s, top, side, red);
                    for (int y = 1; y < top; y++) {
                        if (s % 4 == 0) {
                            d.set(s, y, side, red);
                        } else if (diagonal(fromPillar, y, top, 8)) {
                            d.set(s, y, side, thin);
                        }
                    }
                }
            }
        }
        return d;
    }

    private static Drawing trussOnArches(Shape b, Drawing d) {
        final String dark = "polished_blackstone_bricks";
        final int pillar = Math.max(1, b.span / 12);
        final int rise = Math.min(10, b.span / 2 - pillar);
        final int bottom = -5 - rise;
        final int top = 5;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            final boolean atPillar = fromPillar <= pillar;
            deck(b, d, s, dark, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                d.set(s, -2, c, dark);
                for (int y = -3; y >= bottom; y--) {
                    final int above = y - arch(b, s, pillar, rise, -5);
                    if (atPillar || above > 0) {
                        d.set(s, y, c, face && !atPillar && above == 1 ? "polished_andesite" : STONE);
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                d.set(s, -1, out, "andesite_slab[type=top]");
                d.set(s, -2, out, s % 2 == 0 ? dark : "polished_blackstone_brick_slab[type=top]");
                if (fromPillar == 0) {
                    for (int y = top; y >= bottom; y--) {
                        d.set(s, y, out, "polished_andesite");
                    }
                    d.set(s, top + 1, out, "andesite_slab[type=bottom]");
                }
                d.set(s, 0, side, "polished_andesite");
                d.set(s, top, side, "polished_andesite");
                for (int y = 1; y < top; y++) {
                    if (fromPillar == 0) {
                        d.set(s, y, side, "polished_andesite");
                    } else if (diagonal(fromPillar, y, top, 8)) {
                        d.set(s, y, side, "andesite");
                    }
                }
            }
        }
        return d;
    }

    private static Drawing timberTrestle(Shape b, Drawing d) {
        final String post = "spruce_log[axis=y]";
        final String along = "spruce_log[axis=z]";
        final String across = "spruce_log[axis=x]";
        final int pillar = 4;
        final int rise = Math.min(12, b.span / 2 - pillar + 2);
        final int bottom = -6 - rise;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            deck(b, d, s, "spruce_planks", "spruce_planks");
            for (int c = b.left; c <= b.right; c++) {
                final boolean frame = c == b.left || c == b.right || b.right - b.left >= 8 && c == (b.left + b.right) / 2;
                for (int y = -2; y >= bottom; y--) {
                    final int above = fromPillar <= pillar ? 99 : y - arch(b, s, pillar, rise, -6);
                    final boolean beam = Math.floorMod(-y, 4) == 2;
                    if (above <= 0 || y == bottom && s % 4 != 0) {
                        continue;
                    }
                    if (frame && s % 4 == 0) {
                        d.set(s, y, c, post);
                    } else if (frame && above <= 2) {
                        d.set(s, y, c, "dark_oak_planks");
                    } else if (frame && beam) {
                        d.set(s, y, c, along);
                    } else if (s % 4 == 0 && beam && y > bottom) {
                        d.set(s, y, c, across);
                    }
                }
            }
            for (final int side : b.sides()) {
                d.set(s, 0, side, "spruce_fence");
                if (s % 4 == 0) {
                    d.set(s, -1, side + Integer.signum(side), across);
                }
            }
        }
        return d;
    }

    private static Drawing latticeTowers(Shape b, Drawing d) {
        final String wood = "acacia_planks";
        final int depth = 22;
        final int leg = 2;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            // From one leg to the other, over the start of the next span.
            final int inTower = s <= leg ? s + leg : s - b.span + leg;
            deck(b, d, s, wood, wood);
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                if (face || s % 4 == 0) {
                    d.set(s, -2, c, face && s % 4 != 0 ? "acacia_fence" : wood);
                    d.set(s, -3, c, face ? "stripped_acacia_log[axis=z]" : "stripped_acacia_log[axis=x]");
                }
                if (fromPillar > leg) {
                    continue;
                }
                for (int y = -4; y >= -3 - depth; y--) {
                    final int level = Math.floorMod(-4 - y, 6);
                    if (fromPillar == leg && face) {
                        d.set(s, y, c, "stripped_dark_oak_log[axis=y]");
                    } else if (level == 0 && (face || fromPillar == leg)) {
                        d.set(s, y, c, face ? "stripped_dark_oak_log[axis=z]" : "stripped_dark_oak_log[axis=x]");
                    } else if (face && y > -3 - depth && (inTower == level - 1 || leg * 2 - inTower == level - 1)) {
                        d.set(s, y, c, "dark_oak_planks");
                    }
                }
            }
            for (final int side : b.sides()) {
                d.set(s, 0, side, "acacia_fence");
                d.set(s, -1, side + Integer.signum(side), "acacia_slab[type=top]");
            }
        }
        return d;
    }

    private static Drawing sandstone(Shape b, Drawing d) {
        final int pillar = 1;
        final int bottom = -9;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            deck(b, d, s, "smooth_sandstone", "smooth_sandstone");
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                d.set(s, -2, c, "sandstone");
                for (int y = -3; y >= bottom; y--) {
                    if (fromPillar <= pillar || face && fromPillar <= pillar + 6 + y) {
                        d.set(s, y, c, y % 4 == 0 ? "cut_sandstone" : "sandstone");
                    } else if (face && y == -7) {
                        // A beam between the pillars, with a post in its middle.
                        d.set(s, y, c, "smooth_sandstone");
                    } else if (face && y > -7 && fromPillar == b.span / 2) {
                        d.set(s, y, c, "sandstone_wall");
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                d.set(s, -1, out, "cut_red_sandstone");
                d.set(s, 0, side, "cut_red_sandstone");
                d.set(s, 1, side, fromPillar == 0 ? "acacia_fence" : "acacia_slab[type=bottom]");
                if (fromPillar == 0) {
                    d.set(s, 2, side, "acacia_fence");
                    d.set(s, 3, side, "lantern");
                    d.set(s, 0, out, "chiseled_red_sandstone");
                    d.set(s, -2, out, "chiseled_red_sandstone");
                    d.set(s, -3, out, "red_sandstone_wall");
                }
            }
        }
        return d;
    }

    private static Drawing steelArches(Shape b, Drawing d) {
        final String steel = "gray_concrete";
        final int pillar = Math.max(1, b.span / 12);
        final int rise = Math.min(8, b.span / 4);
        final int bottom = -5 - rise;
        for (int s = 0; s < b.span; s++) {
            final int fromPillar = b.fromPillar(s);
            final boolean atPillar = fromPillar <= pillar;
            deck(b, d, s, steel, TRACK_BED);
            for (int c = b.left; c <= b.right; c++) {
                final boolean face = c == b.left || c == b.right;
                for (int y = -2; y >= bottom; y--) {
                    final int above = y - arch(b, s, pillar, rise, -4);
                    if (atPillar) {
                        d.set(s, y, c, y == bottom || y == -4 ? STONE : "bricks");
                    } else if (face && (y == -2 || above > 0 && (above <= 2 || fromPillar % 4 == 0))) {
                        d.set(s, y, c, y == -2 || above <= 2 ? steel : "polished_blackstone_wall");
                    } else if (fromPillar % 4 == 0 && above == 1) {
                        d.set(s, y, c, steel);
                    }
                }
            }
            for (final int side : b.sides()) {
                final int out = side + Integer.signum(side);
                d.set(s, 0, side, atPillar ? STONE : "iron_bars");
                d.set(s, -1, out, "polished_blackstone_slab[type=top]");
                if (atPillar) {
                    for (int y = -2; y >= bottom; y--) {
                        d.set(s, y, out, y <= bottom + 1 || y == -4 ? STONE : "bricks");
                    }
                }
                if (fromPillar == 0) {
                    d.set(s, 1, side, "polished_blackstone_wall");
                    d.set(s, 2, side, "polished_blackstone_wall");
                    d.set(s, 3, side, "polished_blackstone_wall");
                    d.set(s, 4, side, "lantern");
                }
            }
        }
        return d;
    }

    // Their parts

    private static void deck(Shape b, Drawing d, int s, String edge, String bed) {
        for (int c = b.left; c <= b.right; c++) {
            d.set(s, -1, c, c == b.left || c == b.right ? edge : bed);
        }
    }

    /**
     * The highest free cell under an arch between two pillars, or far below at a pillar.
     *
     * @param crown the highest free cell in the arch's middle
     */
    private static int arch(Shape b, int s, int pillar, int rise, int crown) {
        final double half = b.span / 2.0 - pillar;
        final double x = Math.abs(s - b.span / 2.0) / half;
        return x >= 1 ? -1000 : crown - (int) Math.round(rise * (1 - Math.sqrt(1 - x * x)));
    }

    /**
     * The zigzag of a truss between y 0 and top.
     */
    private static boolean diagonal(int fromPillar, int y, int top, int length) {
        final int half = length / 2;
        final double here = Math.abs(Math.floorMod(fromPillar, length) - half) * (top - 1.0) / half + 0.5;
        return Math.abs(y - here) <= (top - 1.0) / half / 2 + 0.01;
    }

    static final class Shape {
        final int span;
        final int left;
        final int right;

        private Shape(int left, int right, int span) {
            this.left = -left - 1;
            this.right = right + 1;
            this.span = span;
        }

        private int fromPillar(int s) {
            return Math.min(s, span - s);
        }

        private int[] sides() {
            return new int[]{left, right};
        }
    }

    /**
     * Block names by place.
     */
    static final class Drawing {
        /**
         * {s, y, c} to the block, or several with | between them.
         */
        final Map<List<Integer>, String> cells = new HashMap<>();

        /**
         * The rail is in the middle of a section, so one that is higher than it is deep has rows under its pillars.
         */
        private void reachLowestRow() {
            final int highest = cells.keySet().stream().mapToInt(place -> place.get(1)).max().orElse(0);
            final int lowest = -cells.keySet().stream().mapToInt(place -> -place.get(1)).max().orElse(0);
            for (final Map.Entry<List<Integer>, String> cell : new ArrayList<>(cells.entrySet())) {
                if (cell.getKey().get(1) == lowest) {
                    for (int y = lowest - 1; y >= -highest; y--) {
                        set(cell.getKey().get(0), y, cell.getKey().get(2), cell.getValue());
                    }
                }
            }
        }

        private void set(int s, int y, int c, String block) {
            if (block != null) {
                cells.put(Arrays.asList(s, y, c), block);
            }
        }

    }

    public static final class Preset {
        public final String name;
        public final String description;
        public final int span;
        private final BiFunction<Shape, Drawing, Drawing> painter;

        private Preset(String name, String description, int span, BiFunction<Shape, Drawing, Drawing> painter) {
            this.name = name;
            this.description = description;
            this.span = span;
            this.painter = painter;
        }

        Drawing draw(int left, int right, int chosenSpan) {
            // A drawing is seen from the rail's second node, so its sides are the other way round.
            final Drawing drawing = painter.apply(new Shape(right, left, span(chosenSpan)), new Drawing());
            drawing.reachLowestRow();
            return drawing;
        }

        /**
         * @param tracks how many tracks are on the bridge
         * @param apart  blocks from one track's middle to the next one's
         * @param track  which of them the bridge is built along: 0 is the one on the left, seen from the first node
         * @param edge   free blocks beside the outer tracks' middles
         */
        public BridgeDesign create(int tracks, int apart, int track, int edge, int chosenSpan) {
            final int usedApart = apart(apart, tracks, edge);
            return create(edge(edge) + track * usedApart, edge(edge) + (tracks - 1 - track) * usedApart, chosenSpan);
        }

        /**
         * @param left  free blocks between the rail's own and the left edge, seen along the rail from the first node
         * @param right the same to the right
         */
        BridgeDesign create(int left, int right, int chosenSpan) {
            final Drawing drawing = draw(left, right, chosenSpan);
            final BridgeDesign design = new BridgeDesign();
            final BridgeSection section = emptySection(name, drawing, span(chosenSpan));
            section.ground = true;
            section.fit = true;
            final Map<String, BridgeCell[]> blocks = new HashMap<>();
            drawing.cells.forEach((place, block) -> {
                final BridgeCell[] variants = blocks.computeIfAbsent(block, key -> cells(key, design));
                final int y = place.get(1);
                // The deck cuts through hills; what is under it leaves the ground alone.
                section.set(place.get(0), section.getHeight() / 2 - y, section.railColumn() + place.get(2), variants[y >= -1 ? 0 : 1]);
            });
            design.sections.add(section);
            return design;
        }

        static BridgeSection emptySection(String name, Drawing drawing, int span) {
            int first = 0;
            int last = 0;
            int up = 0;
            for (final List<Integer> place : drawing.cells.keySet()) {
                up = Math.max(up, Math.abs(place.get(1)));
                first = Math.min(first, place.get(2));
                last = Math.max(last, place.get(2));
            }
            final BridgeSection section = new BridgeSection(name);
            section.resize(1, 1, 1);
            section.resize(last - first + 1, up * 2 + 1, span);
            section.shift = first + section.getWidth() / 2;
            return section;
        }

        /**
         * The cell for a block that replaces others, and for one that does not.
         */
        private static BridgeCell[] cells(String block, BridgeDesign design) {
            final List<BridgeMix.Entry> entries = new ArrayList<>();
            for (final String name : block.split("\\|")) {
                final int bracket = name.indexOf('[');
                final net.minecraft.block.BlockState state = BridgeCell.parse("minecraft:" + (bracket < 0 ? name : name.substring(0, bracket)), bracket < 0 ? "" : name.substring(bracket + 1, name.length() - 1));
                final BridgeMix.Entry same = entries.stream().filter(entry -> entry.state == state).findFirst().orElse(null);
                if (same == null) {
                    entries.add(new BridgeMix.Entry(state, 1));
                } else {
                    same.weight++;
                }
            }
            if (entries.size() == 1) {
                return new BridgeCell[]{BridgeCell.of(entries.get(0).state, true), BridgeCell.of(entries.get(0).state, false)};
            }
            final BridgeMix mix = new BridgeMix("Old stone bricks");
            mix.entries.addAll(entries);
            design.mixes.add(mix);
            return new BridgeCell[]{BridgeCell.ofMix(design.mixes.size() - 1, true), BridgeCell.ofMix(design.mixes.size() - 1, false)};
        }
    }
}
