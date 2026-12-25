package org.justnoone.jme.bridge;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shapes of the ready-made bridges, without their blocks (those need the game). */
class BridgePresetsTest {

    @Test
    void everyBridgeIsWholeAtEverySize() {
        for (final BridgePresets.Preset preset : BridgePresets.ALL) {
            for (final int span : new int[]{BridgePresets.MIN_SPAN, 16, 20, 28, BridgePresets.MAX_SPAN}) {
                for (final int[] room : new int[][]{{1, 1}, {2, 2}, {2, 7}, {21, 3}, {1, 23}, {12, 12}}) {
                    final String what = preset.name + " " + span + " " + room[0] + "/" + room[1];
                    final BridgePresets.Drawing drawing = preset.draw(room[0], room[1], span);
                    final BridgeSection section = BridgePresets.Preset.emptySection("", drawing, span);
                    assertEquals(span, section.getThickness(), what);
                    // The rail's column has the deck of the rail, and the edges fit beside it.
                    assertTrue(section.railColumn() >= room[1] + 1 && section.getWidth() - section.railColumn() >= room[0] + 2, what);
                    final int lowest = -drawing.cells.keySet().stream().mapToInt(place -> -place.get(1)).max().orElse(0);
                    assertEquals(section.getHeight() / 2, -lowest, what);
                    for (int s = 0; s < span; s++) {
                        for (int c = -room[1] - 1; c <= room[0] + 1; c++) {
                            assertTrue(drawing.cells.containsKey(Arrays.asList(s, -1, c)), what + ": hole in the deck");
                            for (int y = 0; y < 7 && c >= -room[1] && c <= room[0]; y++) {
                                assertTrue(!drawing.cells.containsKey(Arrays.asList(s, y, c)), what + ": in the train's way");
                            }
                        }
                    }
                    // Only pillars reach the lowest row: it goes on down to the ground.
                    assertTrue(drawing.cells.keySet().stream().anyMatch(place -> place.get(1) == lowest && Math.min(place.get(0), span - place.get(0)) <= 4), what);
                    if (!preset.name.equals("Brick arcade")) {
                        assertTrue(drawing.cells.keySet().stream().filter(place -> place.get(1) == lowest).allMatch(place -> Math.min(place.get(0), span - place.get(0)) <= 4), what + ": a wall down to the ground");
                    }
                }
            }
        }
    }

    @Test
    void tracksFitOnTheBridge() {
        for (int tracks = 1; tracks <= BridgePresets.MAX_TRACKS; tracks++) {
            for (int edge = BridgePresets.MIN_EDGE; edge <= BridgePresets.MAX_EDGE; edge++) {
                final int apart = BridgePresets.apart(99, tracks, edge);
                assertTrue(apart >= 4 && (tracks - 1) * apart + 2 * edge <= BridgePresets.MAX_ROOM, tracks + " " + edge + " " + apart);
            }
        }
    }

    @Test
    void repetitionsAreStretchedToEndWhole() {
        for (double length = 1; length < 300; length += 0.7) {
            final double stretch = BridgeBuildAction.stretch(length, 20);
            final double count = length / (20 * stretch);
            assertEquals(Math.rint(count), count, 1E-9);
            assertTrue(stretch <= 1.4 && (length < 14 || stretch >= 0.65), length + ": " + stretch);
        }
    }
}
