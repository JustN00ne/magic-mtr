package org.justnoone.jme.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.justnoone.jme.Jme;
import org.mtr.mapping.mapper.TextHelper;

/**
 * Since 1.6.0 a server only lets players in when they have the same MAGIC version as the server.
 * <p>
 * The check runs in the login phase, before the player joins the world: the server sends a login query with its
 * version and the client answers with its own (see {@code MagicVersionCheckClient}). A client without MAGIC, or with
 * MAGIC 1.5.0 or older, does not understand the query and is disconnected too.
 */
public final class MagicVersionCheck {

    public static final Identifier CHANNEL = new Identifier(Jme.MOD_ID, "version_check");
    private static final int MAX_VERSION_LENGTH = 64;
    private static final Logger LOGGER = LogManager.getLogger("MAGIC");

    private MagicVersionCheck() {
    }

    public static String getVersion() {
        return FabricLoader.getInstance().getModContainer(Jme.MOD_ID)
                .map(modContainer -> modContainer.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    public static void writeVersion(PacketByteBuf packetByteBuf) {
        packetByteBuf.writeString(getVersion(), MAX_VERSION_LENGTH);
    }

    public static String readVersion(PacketByteBuf packetByteBuf) {
        return packetByteBuf.readString(MAX_VERSION_LENGTH);
    }

    public static void registerServer() {
        ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) -> {
            final PacketByteBuf packetByteBuf = PacketByteBufs.create();
            writeVersion(packetByteBuf);
            sender.sendPacket(CHANNEL, packetByteBuf);
        });

        ServerLoginNetworking.registerGlobalReceiver(CHANNEL, (server, handler, understood, packetByteBuf, synchronizer, responseSender) -> {
            final String serverVersion = getVersion();
            String clientVersion = null;
            if (understood) {
                try {
                    clientVersion = readVersion(packetByteBuf);
                } catch (RuntimeException ignored) {
                    // A malformed answer counts as no MAGIC.
                }
            }

            if (serverVersion.equals(clientVersion)) {
                return;
            }

            final String reason = clientVersion == null
                    ? "§cThis server requires MAGIC " + serverVersion + ".\n§7MAGIC is not installed, or your version is older than 1.6.0."
                    : "§cThis server requires MAGIC " + serverVersion + ".\n§7You have MAGIC " + clientVersion + ". Install MAGIC " + serverVersion + " to join.";
            LOGGER.info("[MAGIC] Disconnecting {}: client MAGIC version {} does not match server version {}",
                    handler.getConnectionInfo(), clientVersion == null ? "missing" : clientVersion, serverVersion);
            handler.disconnect(TextHelper.literal(reason).data);
        });
    }
}
