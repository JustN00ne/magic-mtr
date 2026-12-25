package org.justnoone.jme.client;

import org.justnoone.jme.network.BusStopPackets;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.util.BusStopLine;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The lines of the platforms whose stop signs are in view, asked from the server again now and then.
 */
public final class BusStopClient {

    private static final long REFRESH_MILLIS = 10_000;
    private static final Map<Long, List<BusStopLine>> LINES = new ConcurrentHashMap<>();
    private static final Map<Long, Long> ASKED = new ConcurrentHashMap<>();

    private BusStopClient() {
    }

    public static void register() {
        MagicNetworkingCompat.registerClientReceiver(BusStopPackets.PACKET_ID, (client, buf) -> {
            final long platformId = buf.readLong();
            LINES.put(platformId, BusStopPackets.read(buf));
        });
    }

    public static void clear() {
        LINES.clear();
        ASKED.clear();
    }

    /**
     * The platform's lines as last heard from the server; empty until it answers.
     */
    public static List<BusStopLine> getLines(long platformId) {
        final long now = System.currentTimeMillis();
        final Long asked = ASKED.get(platformId);
        if (asked == null || now - asked > REFRESH_MILLIS) {
            ASKED.put(platformId, now);
            BusStopPackets.request(platformId);
        }
        return LINES.getOrDefault(platformId, Collections.emptyList());
    }
}
