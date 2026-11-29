package org.justnoone.jme.dashboard;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The players online, for the web map's player list. The loader side ({@code JmeFabric}) replaces the list about once a
 * second from the server thread; the web server only reads it. Spectators and invisible players are left out there.
 */
public final class DashboardPlayers {

    public static final class Player {
        public final UUID uuid;
        public final String name;
        /** Dimension ID, e.g. {@code minecraft:overworld}. */
        public final String dimension;
        public final double x;
        public final double y;
        public final double z;

        public Player(UUID uuid, String name, String dimension, double x, double y, double z) {
            this.uuid = uuid;
            this.name = name;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static volatile List<Player> players = Collections.emptyList();
    private static volatile long updatedAt;

    private DashboardPlayers() {
    }

    public static void update(List<Player> list) {
        players = Collections.unmodifiableList(list);
        updatedAt = System.currentTimeMillis();
    }

    public static List<Player> list() {
        return players;
    }

    public static long updatedAt() {
        return updatedAt;
    }
}
