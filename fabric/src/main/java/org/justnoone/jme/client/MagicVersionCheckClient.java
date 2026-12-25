package org.justnoone.jme.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.network.MagicVersionCheck;

import java.util.concurrent.CompletableFuture;

/**
 * Answers the server's MAGIC version query with this client's version. The server decides whether the versions
 * match and disconnects the player if they do not (see {@link MagicVersionCheck}).
 */
public final class MagicVersionCheckClient {

    private MagicVersionCheckClient() {
    }

    public static void register() {
        ClientLoginNetworking.registerGlobalReceiver(MagicVersionCheck.CHANNEL, (client, handler, packetByteBuf, listenerAdder) -> {
            final PacketByteBuf response = PacketByteBufs.create();
            MagicVersionCheck.writeVersion(response);
            return CompletableFuture.completedFuture(response);
        });
    }
}
