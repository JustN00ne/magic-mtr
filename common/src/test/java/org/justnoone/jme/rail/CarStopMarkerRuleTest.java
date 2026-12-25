package org.justnoone.jme.rail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarStopMarkerRuleTest {

    private static CarStopMarkerRegistry.Rule parse(String text) {
        return CarStopMarkerRegistry.Rule.parse(text, new String[1]);
    }

    @Test
    void parsesACarCount() {
        final CarStopMarkerRegistry.Rule rule = parse("4");
        assertNotNull(rule);
        assertTrue(rule.matches(4));
        assertFalse(rule.matches(3));
        assertFalse(rule.matches(5));
        assertEquals("4", rule.toString());
    }

    @Test
    void parsesARange() {
        final CarStopMarkerRegistry.Rule rule = parse(" 4 - 8 ");
        assertNotNull(rule);
        assertTrue(rule.matches(4));
        assertTrue(rule.matches(8));
        assertFalse(rule.matches(9));
        assertEquals("4-8", rule.toString());
    }

    @Test
    void parsesS() {
        final CarStopMarkerRegistry.Rule rule = parse("s");
        assertNotNull(rule);
        assertTrue(rule.isS());
        // S is the platform's fallback: it never matches a car count by itself.
        assertFalse(rule.matches(4));
        assertEquals("S", rule.toString());
    }

    @Test
    void rejectsInvalidRules() {
        final String[] error = new String[1];
        assertNull(CarStopMarkerRegistry.Rule.parse("", error));
        assertNotNull(error[0]);
        assertNull(parse("8-4"));
        assertNull(parse("0"));
        assertNull(parse("65"));
        assertNull(parse("4-8-12"));
        assertNull(parse("four"));
    }

    private static CarStopMarkerRegistry.Marker marker(CarStopMarkerRegistry.Style style, java.util.Set<String> routeTypes, double carLength) {
        return new CarStopMarkerRegistry.Marker("overworld", 0, 0, 0, parse("8"), 1, 0.5, 0, 0, 0, style, routeTypes, carLength);
    }

    private static java.util.Set<String> types(String... keys) {
        return new java.util.TreeSet<>(java.util.Arrays.asList(keys));
    }

    @Test
    void dutchMarkersDefaultToTheirRouteTypes() {
        final CarStopMarkerRegistry.Marker uk = marker(CarStopMarkerRegistry.Style.UK, null, 0);
        final CarStopMarkerRegistry.Marker ic = marker(CarStopMarkerRegistry.Style.NL_INTERCITY, null, 0);
        final CarStopMarkerRegistry.Marker sprinter = marker(CarStopMarkerRegistry.Style.NL_SPRINTER, null, 0);
        assertTrue(uk.appliesTo("train_intercity"));
        assertTrue(uk.appliesTo("train_normal"));
        assertTrue(ic.appliesTo("train_intercity"));
        assertFalse(ic.appliesTo("train_regional"));
        assertFalse(ic.appliesTo("train_high_speed"));
        assertTrue(sprinter.appliesTo("train_regional"));
        assertTrue(sprinter.appliesTo("train_metro"));
        assertTrue(sprinter.appliesTo("train_sbahn"));
        assertFalse(sprinter.appliesTo("train_intercity"));
        assertFalse(sprinter.appliesTo("train_normal"));
        // An IC 8 and a Sprinter 8 may share a platform; a British 8 overlaps both.
        assertFalse(ic.overlaps(sprinter));
        assertTrue(uk.overlaps(sprinter));
        assertTrue(ic.overlaps(uk));
    }

    @Test
    void dutchMarkersCanServeOtherRouteTypes() {
        // A blue metro board (SG3) next to a white one (SG2): both metro, so their rules overlap.
        final CarStopMarkerRegistry.Marker blueMetro = marker(CarStopMarkerRegistry.Style.NL_INTERCITY, types("metro"), 0);
        final CarStopMarkerRegistry.Marker whiteMetro = marker(CarStopMarkerRegistry.Style.NL_SPRINTER, types("train_metro"), 0);
        assertTrue(blueMetro.appliesTo("train_metro"));
        assertFalse(blueMetro.appliesTo("train_intercity"));
        assertTrue(blueMetro.overlaps(whiteMetro));
        assertFalse(blueMetro.overlaps(marker(CarStopMarkerRegistry.Style.NL_SPRINTER, types("train_regional"), 0)));
        // British markers ignore route types.
        assertTrue(marker(CarStopMarkerRegistry.Style.UK, types("train_metro"), 0).appliesTo("train_bus"));
    }

    @Test
    void countsCarsByLength() {
        final CarStopMarkerRegistry.Marker byCount = marker(CarStopMarkerRegistry.Style.NL_SPRINTER, null, 0);
        assertEquals(6, byCount.countCars(6, 150));
        final CarStopMarkerRegistry.Marker byLength = marker(CarStopMarkerRegistry.Style.NL_SPRINTER, null, 20);
        // 6 cars of 25 blocks are as long as 7.5 cars of the 20-block reference: they stop at 8.
        assertEquals(8, byLength.countCars(6, 150));
        assertEquals(4, byLength.countCars(4, 80));
        assertEquals(4, byLength.countCars(4, 80.5));
        assertEquals(5, byLength.countCars(5, 81.5));
        // British markers always count cars.
        assertEquals(6, marker(CarStopMarkerRegistry.Style.UK, null, 20).countCars(6, 150));
    }

    @Test
    void parsesListsLengthsAndTgvBoards() {
        final CarStopMarkerRegistry.Rule list = parse("10/12");
        assertTrue(list.matches(10));
        assertTrue(list.matches(12));
        assertFalse(list.matches(11));
        assertEquals("10/12", list.toString());
        assertTrue(list.isCountList());
        assertEquals(CarStopMarkerRegistry.Rule.Kind.LENGTH, parse("130 m").kind);
        assertEquals(130, parse("130m").min);
        assertEquals("130m", parse("130M").toString());
        assertEquals(2, parse("tgv2").min);
        assertEquals(CarStopMarkerRegistry.Rule.Kind.TGV, parse("TGV 1").kind);
        assertTrue(parse("TT").isS());
        assertNull(parse("TGV9"));
        assertNull(parse("0m"));
        assertFalse(parse("4-8").isCountList());
    }

    @Test
    void stylesOnlyAllowTheirRules() {
        assertNull(CarStopMarkerRegistry.Style.NL_SPRINTER.checkRule(parse("8")));
        assertNotNull(CarStopMarkerRegistry.Style.NL_SPRINTER.checkRule(parse("4-8")));
        assertNotNull(CarStopMarkerRegistry.Style.NL_INTERCITY.checkRule(parse("6/8")));
        assertNull(CarStopMarkerRegistry.Style.FR.checkRule(parse("10/12")));
        assertNull(CarStopMarkerRegistry.Style.FR.checkRule(parse("TGV2")));
        assertNotNull(CarStopMarkerRegistry.Style.FR.checkRule(parse("4-8")));
        assertNull(CarStopMarkerRegistry.Style.DE.checkRule(parse("130m")));
        assertNotNull(CarStopMarkerRegistry.Style.DE.checkRule(parse("4")));
        assertNotNull(CarStopMarkerRegistry.Style.UK.checkRule(parse("TGV1")));
        assertNotNull(CarStopMarkerRegistry.Style.UK.checkRule(parse("130m")));
        // A Dutch range saved by an earlier version becomes its largest number.
        final CarStopMarkerRegistry.Marker legacy = new CarStopMarkerRegistry.Marker("overworld", 0, 0, 0, parse("4-8"), 1, 0.5, 0, 0, 0, CarStopMarkerRegistry.Style.NL_SPRINTER, null, 0);
        assertEquals("8", legacy.rule.toString());
    }

    @Test
    void recognisesTgvs() {
        assertTrue(CarStopMarkerRegistry.Train.isTgv(java.util.Arrays.asList("sncf_tgv_duplex_head", "x"), ""));
        assertTrue(CarStopMarkerRegistry.Train.isTgv(java.util.Collections.emptyList(), "TGV Paris - Lyon"));
        assertFalse(CarStopMarkerRegistry.Train.isTgv(java.util.Arrays.asList("ter_2n", "ter_2n"), "TER Lyon"));
        // Power car at both ends: one set; two sets coupled: four power cars.
        assertEquals(1, CarStopMarkerRegistry.Train.countSets(java.util.Arrays.asList("pc", "r", "r", "pc"), 200));
        assertEquals(2, CarStopMarkerRegistry.Train.countSets(java.util.Arrays.asList("pc", "r", "r", "pc", "pc", "r", "r", "pc"), 400));
        // Head and tail cars differ: one head per set.
        assertEquals(2, CarStopMarkerRegistry.Train.countSets(java.util.Arrays.asList("head", "r", "tail", "head", "r", "tail"), 400));
        // Every car the same: by length.
        assertEquals(2, CarStopMarkerRegistry.Train.countSets(java.util.Arrays.asList("c", "c", "c", "c"), 390));
        assertEquals(1, CarStopMarkerRegistry.Train.countSets(java.util.Arrays.asList("c", "c"), 90));
    }

    private static CarStopMarkerRegistry.Marker at(long platform, double fraction, String rule, CarStopMarkerRegistry.Style style) {
        return new CarStopMarkerRegistry.Marker("overworld", (long) (fraction * 100), 0, platform, parse(rule), platform, fraction, 0, 0, 0, style, null, 0);
    }

    private static CarStopMarkerRegistry.Train train(int cars, double length, String routeType, String... ids) {
        return new CarStopMarkerRegistry.Train(cars, length, () -> routeType, () -> java.util.Arrays.asList(ids), () -> "");
    }

    private static CarStopMarkerRegistry.Marker find(java.util.List<CarStopMarkerRegistry.Marker> markers, long platform, CarStopMarkerRegistry.Train train, long[] entry) {
        final java.util.List<CarStopMarkerRegistry.Marker> ofPlatform = new java.util.ArrayList<>();
        markers.forEach(marker -> {
            if (marker.platformId == platform) {
                ofPlatform.add(marker);
            }
        });
        return CarStopMarkerRegistry.find(ofPlatform, train, entry);
    }

    @Test
    void findsTheMarkerATrainStopsAt() {
        final CarStopMarkerRegistry.Style nl = CarStopMarkerRegistry.Style.NL_SPRINTER;
        final CarStopMarkerRegistry.Style fr = CarStopMarkerRegistry.Style.FR;
        final CarStopMarkerRegistry.Style de = CarStopMarkerRegistry.Style.DE;
        final java.util.List<CarStopMarkerRegistry.Marker> markers = java.util.Arrays.asList(
                // Dutch: 4, 6 and blank.
                at(1, 0.3, "4", nl), at(1, 0.6, "6", nl), at(1, 0.9, "S", nl),
                // French: 3V, 10/12V, TGV 1, TGV 2 and TT.
                at(2, 0.2, "3", fr), at(2, 0.4, "10/12", fr), at(2, 0.5, "TGV1", fr), at(2, 0.9, "TGV2", fr), at(2, 1, "TT", fr),
                // German: 130 m first, then 160 m, then the plain H; a 200 m board placed after the plain H.
                at(3, 0.3, "130m", de), at(3, 0.5, "160m", de), at(3, 0.7, "S", de), at(3, 0.9, "200m", de)
        );
        final long[] entry = {0, 0, 0};
        // Dutch: exact number, else the next higher one, else blank.
        assertEquals("4", find(markers, 1, train(4, 80, "train_regional"), entry).rule.toString());
        assertEquals("4", find(markers, 1, train(3, 60, "train_regional"), entry).rule.toString());
        assertEquals("6", find(markers, 1, train(5, 100, "train_regional"), entry).rule.toString());
        assertTrue(find(markers, 1, train(8, 160, "train_regional"), entry).rule.isS());
        assertNull(find(markers, 1, train(4, 80, "train_intercity"), entry));
        // French: car counts for other trains, TGV boards for TGVs, else TT.
        assertEquals("3", find(markers, 2, train(3, 60, "train_normal", "ter"), entry).rule.toString());
        assertEquals("10/12", find(markers, 2, train(12, 240, "train_normal", "ter"), entry).rule.toString());
        assertTrue(find(markers, 2, train(5, 100, "train_normal", "ter"), entry).rule.isS());
        assertEquals("TGV1", find(markers, 2, train(10, 200, "train_high_speed", "tgv_pc", "tgv_r", "tgv_pc"), entry).rule.toString());
        assertEquals("TGV2", find(markers, 2, train(20, 400, "train_high_speed", "tgv_pc", "tgv_r", "tgv_pc", "tgv_pc", "tgv_r", "tgv_pc"), entry).rule.toString());
        assertTrue(find(markers, 2, train(3, 600, "train_high_speed", "tgv_pc", "tgv_pc", "tgv_pc", "tgv_pc", "tgv_pc", "tgv_pc"), entry).rule.isS());
        // German: the first board whose plate fits, at the latest the plain H.
        assertEquals("130m", find(markers, 3, train(4, 100, "train_normal"), entry).rule.toString());
        assertEquals("160m", find(markers, 3, train(6, 150, "train_normal"), entry).rule.toString());
        assertTrue(find(markers, 3, train(8, 190, "train_normal"), entry).rule.isS());
        assertTrue(find(markers, 3, train(12, 300, "train_normal"), entry).rule.isS());
        // Coming in from the other end, the 200 m board comes before the plain H.
        assertEquals("200m", find(markers, 3, train(8, 190, "train_normal"), new long[]{1, 1, 1}).rule.toString());
    }

    @Test
    void unknownStyleIdsAreBritish() {
        assertEquals(CarStopMarkerRegistry.Style.UK, CarStopMarkerRegistry.Style.fromId(null));
        assertEquals(CarStopMarkerRegistry.Style.UK, CarStopMarkerRegistry.Style.fromId("x"));
        assertEquals(CarStopMarkerRegistry.Style.NL_SPRINTER, CarStopMarkerRegistry.Style.fromId("nl_sprinter"));
    }
}
