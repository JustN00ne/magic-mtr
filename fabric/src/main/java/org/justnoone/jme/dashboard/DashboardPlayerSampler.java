package org.justnoone.jme.dashboard;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Copies the players online into {@link DashboardPlayers} once a second, on the server thread, for the web map's
 * player list. Spectators and invisible players are left out. Nothing is collected when {@code showPlayers} is off.
 */
public final class DashboardPlayerSampler {

    private static final int INTERVAL_TICKS = 20;
    private static boolean registered;
    private static int ticks;

    private DashboardPlayerSampler() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(DashboardPlayerSampler::tick);
    }

    private static void tick(MinecraftServer server) {
        if (++ticks % INTERVAL_TICKS != 0) {
            return;
        }
        if (!MagicDashboardServer.serverConfig().showPlayers) {
            if (!DashboardPlayers.list().isEmpty()) {
                DashboardPlayers.update(new ArrayList<>());
            }
            return;
        }
        final List<DashboardPlayers.Player> players = new ArrayList<>();
        try {
            for (final ServerWorld world : server.getWorlds()) {
                final String dimension = world.getRegistryKey().getValue().toString();
                for (final ServerPlayerEntity player : world.getPlayers()) {
                    if (player.isSpectator() || player.isInvisible()) {
                        continue;
                    }
                    players.add(new DashboardPlayers.Player(player.getUuid(), player.getGameProfile().getName(), dimension, player.getX(), player.getY(), player.getZ()));
                }
            }
        } catch (Exception ignored) {
            return;
        }
        DashboardPlayers.update(players);
    }

    /** Forgets everyone (server stopping). */
    public static void clear() {
        DashboardPlayers.update(new ArrayList<>());
    }
}
