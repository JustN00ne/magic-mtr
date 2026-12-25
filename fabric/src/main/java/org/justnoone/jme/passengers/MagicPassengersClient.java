package org.justnoone.jme.passengers;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.passengers.brain.TravelRanges;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.BlockRules;
import org.justnoone.jme.passengers.render.DebugHud;
import org.justnoone.jme.passengers.render.NpcRenderer;
import org.justnoone.jme.passengers.sim.CrowdManager;
import org.justnoone.jme.passengers.sim.DebugRecorder;
import org.justnoone.jme.passengers.sim.Diagnostics;
import org.justnoone.jme.passengers.sim.Passengers;
import org.justnoone.jme.passengers.skin.SkinRepository;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.rail.MagicRailConstants;

import java.nio.file.Path;
import java.util.List;

/**
 * AI passengers (MAGIC 1.7.0): people who wait on platforms, ride trains and use stairs, escalators and lifts.
 * <p>
 * The crowd is simulated and drawn by each player's own client. It only runs while the server says so
 * ({@code /magic passengers on}), and it stays off on a client that has another passenger mod it knows, so the two
 * never draw two crowds. Licence notices: {@code THIRD_PARTY_NOTICES} in the jar.
 */
public final class MagicPassengersClient {

    public static final String MOD_ID = "jme";
    public static final Logger LOGGER = LogManager.getLogger("MAGIC");

    /** What the server last said ({@code null}: no MAGIC 1.7.0 server, or singleplayer before it said anything). */
    private static volatile Boolean serverEnabled;
    private static boolean otherPassengerModLoaded;

    private MagicPassengersClient() {
    }

    /** True while passengers should be simulated and drawn on this client. */
    public static boolean active() {
        return !otherPassengerModLoaded && Boolean.TRUE.equals(serverEnabled);
    }

    public static boolean otherPassengerModLoaded() {
        return otherPassengerModLoaded;
    }

    public static void init() {
        otherPassengerModLoaded = FabricLoader.getInstance().isModLoaded("ucrcrowd");
        if (otherPassengerModLoaded) {
            LOGGER.info("[MAGIC passengers] another passenger mod is installed: MAGIC's passengers stay off on this client");
        }

        CrowdConfig.load();
        SkinRepository.get().reloadNames();

        MagicNetworkingCompat.registerClientReceiver(MagicRailConstants.SYNC_PASSENGERS_PACKET_ID, (client, buf) -> {
            final boolean enabled = buf.readBoolean();
            final TravelRanges ranges = buf.readableBytes() >= 32
                    ? new TravelRanges(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble())
                    : null;
            MinecraftClient.getInstance().execute(() -> {
                Passengers.setRanges(ranges);
                setServerEnabled(enabled);
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (active()) {
                CrowdManager.get().onClientTick(client);
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            if (!active()) {
                return;
            }
            try {
                NpcRenderer.get().render(context);
            } catch (RuntimeException e) {
                LOGGER.error("[MAGIC passengers] Render error", e);
                CrowdManager.get().reset();
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            CrowdManager.get().reset();
            CrowdManager.get().openFreeWindow();
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            DebugRecorder.get().stop(CrowdManager.get());
            CrowdManager.get().reset();
            serverEnabled = null;
            Passengers.setRanges(null);
            Passengers.memory().clear();
        }));
        DebugHud.register();
    }

    private static void setServerEnabled(boolean enabled) {
        final boolean wasActive = active();
        serverEnabled = enabled;
        if (wasActive && !active()) {
            CrowdManager.get().reset();
        } else if (!wasActive && active()) {
            SkinRepository.get().preload();
            CrowdManager.get().reset();
            CrowdManager.get().openFreeWindow();
        }
    }

    /** {@code /magicpassengers ...}: this player's own view of the passengers (the server switch is /magic passengers). */
    public static LiteralArgumentBuilder<Object> buildCommand() {
        return LiteralArgumentBuilder.<Object>literal("magicpassengers")
                .executes(context -> status())
                .then(LiteralArgumentBuilder.<Object>literal("reload").executes(context -> reload()))
                .then(LiteralArgumentBuilder.<Object>literal("stats").executes(context -> stats()))
                .then(LiteralArgumentBuilder.<Object>literal("toggle").executes(context -> toggle()))
                .then(LiteralArgumentBuilder.<Object>literal("debug").executes(context -> lines(CrowdManager.get().debugLines())))
                .then(LiteralArgumentBuilder.<Object>literal("cell").executes(context -> lines(Diagnostics.cell(MinecraftClient.getInstance(), CrowdManager.get()))))
                .then(LiteralArgumentBuilder.<Object>literal("why").executes(context -> lines(Diagnostics.why(MinecraftClient.getInstance(), CrowdManager.get()))))
                .then(LiteralArgumentBuilder.<Object>literal("hud").executes(context -> hud()))
                .then(LiteralArgumentBuilder.<Object>literal("record")
                        .executes(context -> record(60))
                        .then(LiteralArgumentBuilder.<Object>literal("stop").executes(context -> recordStop()))
                        .then(RequiredArgumentBuilder.<Object, Integer>argument("seconds", IntegerArgumentType.integer(1, 3600))
                                .executes(context -> record(IntegerArgumentType.getInteger(context, "seconds")))));
    }

    private static void say(String message) {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of(message), false);
        }
    }

    /** These commands only change or show this client's side: say so when nothing runs because of the server's switch. */
    private static void warnIfNotActive() {
        if (otherPassengerModLoaded) {
            say("§e[MAGIC] No passengers here: another passenger mod is installed, so MAGIC's stay off.");
        } else if (!active()) {
            say("§e[MAGIC] No passengers yet: they are off on this server or world. An op turns them on with /magic passengers on");
        }
    }

    private static int status() {
        if (otherPassengerModLoaded) {
            say("[MAGIC] Passengers: off on this client, because another passenger mod is installed (it draws them).");
        } else if (serverEnabled == null) {
            say("[MAGIC] Passengers: this server has not turned them on (an op can: /magic passengers on).");
        } else {
            say("[MAGIC] Passengers on this server: " + (serverEnabled ? "§aON" : "§cOFF") + "§r; on this client: "
                    + (CrowdManager.get().isEnabled() ? "§aON" : "§cOFF") + "§r (/magicpassengers toggle|stats|reload|hud)");
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int reload() {
        CrowdConfig.load();
        SkinRepository.get().reloadNames();
        BlockRules.clearCache();
        MtrAccess.reset();
        CrowdManager.get().reset();
        CrowdManager.get().openFreeWindow();
        say("[MAGIC] Passengers: configuration and name list reloaded");
        warnIfNotActive();
        return Command.SINGLE_SUCCESS;
    }

    private static int stats() {
        final CrowdManager m = CrowdManager.get();
        say("[MAGIC] Passengers: " + m.npcs().size() + " people, " + m.stationCount() + " stations, " + m.trainCount()
                + " trains, " + SkinRepository.get().readyCount() + " skins ready");
        warnIfNotActive();
        return Command.SINGLE_SUCCESS;
    }

    private static int lines(List<String> lines) {
        for (final String line : lines) {
            say(line);
            LOGGER.info("[MAGIC passengers] {}", line);
        }
        warnIfNotActive();
        return Command.SINGLE_SUCCESS;
    }

    private static int hud() {
        if (!DebugHud.enabled()) {
            DebugHud.toggle();
            say("[MAGIC passengers] debug lines on: /magicpassengers hud again prints the latest ones");
            return Command.SINGLE_SUCCESS;
        }
        return lines(DebugHud.lines());
    }

    private static int record(int seconds) {
        final Path file = DebugRecorder.get().start(seconds, CrowdManager.get());
        if (file == null) {
            say("[MAGIC passengers] could not start the recording (see the log)");
            return 0;
        }
        say("[MAGIC passengers] recording " + seconds + " s to " + file + " (/magicpassengers record stop to end it early)");
        return Command.SINGLE_SUCCESS;
    }

    private static int recordStop() {
        final Path file = DebugRecorder.get().stop(CrowdManager.get());
        say(file == null ? "[MAGIC passengers] no recording running" : "[MAGIC passengers] recording saved: " + file);
        return Command.SINGLE_SUCCESS;
    }

    private static int toggle() {
        final CrowdManager m = CrowdManager.get();
        m.setEnabled(!m.isEnabled());
        if (m.isEnabled()) {
            m.openFreeWindow();
        }
        say("[MAGIC] Passengers on this client: " + (m.isEnabled() ? "on" : "off"));
        if (m.isEnabled()) {
            warnIfNotActive();
        }
        return Command.SINGLE_SUCCESS;
    }
}
