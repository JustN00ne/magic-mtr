package org.justnoone.jme.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.justnoone.jme.config.JmeConfig;
import org.justnoone.jme.rail.MagicRailConstants;

/**
 * Tells clients whether AI passengers are on for this server ({@code /magic passengers on|off}). Passengers are drawn
 * by each client only while the server it is on says so; a server without MAGIC 1.7.0 sends nothing, so they stay off.
 */
public final class MagicPassengersSync {

    private MagicPassengersSync() {
    }

    public static void sendTo(ServerPlayerEntity player) {
        if (player != null) {
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBoolean(JmeConfig.passengersEnabled());
            // How far passengers travel: local share, local radius, regional share, regional radius.
            for (final double value : JmeConfig.passengerTravelRanges()) {
                buf.writeDouble(value);
            }
            MagicNetworkingCompat.sendToPlayer(player, MagicRailConstants.SYNC_PASSENGERS_PACKET_ID, buf);
        }
    }

    public static void broadcast(Object server) {
        if (!(server instanceof MinecraftServer)) {
            return;
        }
        for (final ServerPlayerEntity player : ((MinecraftServer) server).getPlayerManager().getPlayerList()) {
            sendTo(player);
        }
    }
}
