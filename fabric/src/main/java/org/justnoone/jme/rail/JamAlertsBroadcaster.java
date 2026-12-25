package org.justnoone.jme.rail;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.MutableText;
import org.justnoone.jme.compat.McCompat;
import org.mtr.mapping.mapper.TextHelper;

/**
 * Sends the jam alerts {@link JamAlerts} queued on MTR's simulation threads to everyone on the server, on the server
 * thread. They go out as the server's own announcements (like "X joined the game"), which the server also writes to
 * its log and which mods that relay the server chat to Discord can pick up. The coordinates can be clicked to
 * teleport there (only works for players allowed to use {@code /tp}).
 */
public final class JamAlertsBroadcaster {

    private static final int MAX_MESSAGES_PER_TICK = 5;
    private static boolean registered;

    private JamAlertsBroadcaster() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(JamAlertsBroadcaster::tick);
    }

    private static void tick(MinecraftServer server) {
        for (int i = 0; i < MAX_MESSAGES_PER_TICK; i++) {
            final JamAlerts.Alert alert = JamAlerts.pollChatMessage();
            if (alert == null) {
                return;
            }
            try {
                McCompat.broadcastSystemMessage(server, toText(alert));
            } catch (Throwable throwable) {
                org.apache.logging.log4j.LogManager.getLogger("MAGIC").info(alert.plainText());
            }
        }
    }

    private static net.minecraft.text.Text toText(JamAlerts.Alert alert) {
        final String color = alert.kind == JamAlerts.Alert.Kind.JAMMED ? "§c" : alert.kind == JamAlerts.Alert.Kind.CLEARED ? "§a" : "§e";
        final MutableText text = TextHelper.literal(color + alert.before).data;
        if (!alert.coordinates.isEmpty()) {
            text.append(alert.command.isEmpty()
                    ? TextHelper.literal(alert.coordinates).data
                    : McCompat.commandLink(alert.coordinates, alert.command, "Click to teleport there (" + alert.command + ")"));
        }
        if (!alert.after.isEmpty()) {
            text.append(TextHelper.literal(color + alert.after).data);
        }
        return text;
    }
}
