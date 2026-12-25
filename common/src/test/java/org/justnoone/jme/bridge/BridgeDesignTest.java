package org.justnoone.jme.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Designs without blocks (those need the game): sizes, mixes and the JSON format. */
class BridgeDesignTest {

    private static BridgeDesign design() {
        final BridgeDesign design = new BridgeDesign();
        design.mixes.add(new BridgeMix("A"));
        design.mixes.add(new BridgeMix("B"));
        final BridgeSection section = new BridgeSection("Deck");
        section.resize(5, 3, 2);
        section.start = 1.5;
        section.gap = 8;
        section.ground = true;
        section.fit = true;
        section.shift = -3;
        section.forwards = false;
        section.set(1, 1, 2, BridgeCell.ofMix(1, false));
        section.set(0, 0, 0, BridgeCell.ofMix(0, true));
        design.sections.add(section);
        return design;
    }

    @Test
    void resizingKeepsTheMiddle() {
        final BridgeSection section = design().sections.get(0);
        section.resize(8, 7, 3);
        assertEquals(9, section.getWidth());
        assertEquals(1, section.get(1, 3, 4).mix);
        section.resize(1, 1, 2);
        assertEquals(1, section.get(1, 0, 0).mix);
        assertTrue(section.get(0, 0, 0).isEmpty());
        section.resize(1000, 1000, 1000);
        assertEquals(BridgeSection.MAX_SIZE, section.getWidth());
        assertTrue(section.getWidth() * section.getHeight() * section.getThickness() <= BridgeSection.MAX_CELLS);
    }

    @Test
    void jsonGivesTheSameDesign() {
        final BridgeDesign read = BridgeDesign.fromJson(design().toJson());
        assertEquals(design().toJson(), read.toJson());
        assertEquals(1.5, read.sections.get(0).start);
        assertTrue(read.sections.get(0).ground && read.sections.get(0).fit);
        assertEquals(-3, read.sections.get(0).shift);
        assertEquals(1, read.sections.get(0).get(1, 1, 2).mix);
        assertEquals(false, read.sections.get(0).get(1, 1, 2).replaces);
    }

    @Test
    void readsFilesWithOnlySectionsOrOneSection() {
        final String section = "{\"type\":\"Slice\",\"order\":0,\"name\":\"S\",\"width\":1,\"height\":1,\"start\":0,\"step\":1,\"interval\":0,\"thickness\":1,\"thickDir\":1,"
                + "\"blockNames\":[],\"lumps\":[0,0,0,1,2,0,0,0,0,1]";
        final BridgeDesign several = BridgeDesign.fromJson("{\"0\":" + section + "},\"1\":" + section + "}}");
        assertEquals(2, several.sections.size());
        // The mix it uses is not in the file.
        assertTrue(several.sections.get(0).isBlank());
        final BridgeDesign one = BridgeDesign.fromJson(section + ",\"scheme_presets\":{\"0\":\"m.json\"}}", name -> "{\"name\":\"M\",\"entries\":[]}");
        assertEquals("M", one.mixes.get(0).name);
        assertEquals(0, one.sections.get(0).get(0, 0, 0).mix);
        assertThrows(IllegalArgumentException.class, () -> BridgeDesign.fromJson("[1]"));
        assertThrows(IllegalArgumentException.class, () -> BridgeDesign.fromJson("not json {"));
        assertThrows(IllegalArgumentException.class, () -> BridgeDesign.fromJson(section.replace("\"width\":1", "\"width\":100000") + "}"));
    }

    @Test
    void mixesKeepTheirCells() {
        final BridgeDesign design = design();
        design.append(design());
        assertEquals(3, design.sections.get(1).get(1, 1, 2).mix);
        design.removeMix(1);
        assertTrue(design.sections.get(0).get(1, 1, 2).isEmpty());
        assertEquals(2, design.sections.get(1).get(1, 1, 2).mix);
    }
}
