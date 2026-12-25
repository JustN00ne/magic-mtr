package org.justnoone.jme.util;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationSignTextTest {

    @Test
    void oneLinePerLanguage() {
        assertEquals(Collections.singletonList("Rotterdam Centraal"), StationSignText.lines("Rotterdam Centraal"));
        assertEquals(Arrays.asList("東京", "Tokyo"), StationSignText.lines("東京|Tokyo"));
        assertEquals(Arrays.asList("A", "B"), StationSignText.lines(" A | |B|C"));
    }

    @Test
    void remarksAndEmptyNames() {
        assertEquals(Collections.singletonList("Steenwijk"), StationSignText.lines("Steenwijk||closed"));
        assertTrue(StationSignText.lines(null).isEmpty());
        assertTrue(StationSignText.lines("").isEmpty());
        assertTrue(StationSignText.lines("||x").isEmpty());
    }

    @Test
    void lettersTheSignFontHas() {
        assertTrue(StationSignText.isInSignFont("Utrecht Zuilen"));
        assertTrue(StationSignText.isInSignFont("São João d’Estação (é)"));
        assertTrue(StationSignText.isInSignFont("Łódź Żabieniec"));
        assertTrue(StationSignText.isInSignFont("Москва"));
        assertFalse(StationSignText.isInSignFont("東京"));
        assertFalse(StationSignText.isInSignFont("Țăndărei ş"));
    }
}
