package org.justnoone.jme.universal;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Counts the older nodes turned into MAGIC universal nodes, for the server log.
 */
final class UniversalNodeMigration {

    private static final Logger LOGGER = LogManager.getLogger("MAGIC");
    private static int converted;

    private UniversalNodeMigration() {
    }

    static synchronized void onConverted(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        converted++;
        if (converted <= 5 || converted % 100 == 0) {
            LOGGER.info("[MAGIC] Converted older universal node at {} into a MAGIC universal node ({} so far)", pos.toShortString(), converted);
        }
    }
}
