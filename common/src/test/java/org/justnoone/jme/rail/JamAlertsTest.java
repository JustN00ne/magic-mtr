package org.justnoone.jme.rail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JamAlertsTest {

    @Test
    void teleportCommandInOverworld() {
        assertEquals("/tp @s 120 65 -450", JamAlerts.teleportCommand("minecraft/overworld", 120, 65, -450));
        assertEquals("/tp @s 1 2 3", JamAlerts.teleportCommand(null, 1, 2, 3));
        assertEquals("/tp @s 1 2 3", JamAlerts.teleportCommand("minecraft:overworld", 1, 2, 3));
    }

    @Test
    void teleportCommandInOtherDimensions() {
        assertEquals("/execute in minecraft:the_nether run tp @s 10 70 -5", JamAlerts.teleportCommand("minecraft/the_nether", 10, 70, -5));
        assertEquals("/execute in mymod:metro run tp @s 0 64 0", JamAlerts.teleportCommand("mymod:metro", 0, 64, 0));
    }

    @Test
    void alertPlainTextJoinsItsParts() {
        final JamAlerts.Alert alert = new JamAlerts.Alert(JamAlerts.Alert.Kind.JAMMED,
                "[MAGIC] Train jammed: 1 Line 1 (Depot A) has been stopped for 3 min at ", "120 64 -450", "/tp @s 120 65 -450",
                ", near Station X (85 blocks away)");
        assertEquals("[MAGIC] Train jammed: 1 Line 1 (Depot A) has been stopped for 3 min at 120 64 -450, near Station X (85 blocks away)", alert.plainText());
    }
}
