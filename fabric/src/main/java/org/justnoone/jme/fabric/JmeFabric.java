package org.justnoone.jme.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.justnoone.jme.Jme;
import org.justnoone.jme.block.CrossingConfigPackets;
import org.justnoone.jme.block.CrossingLinkerHandler;
import org.justnoone.jme.block.CrossingSignal;
import org.justnoone.jme.block.CrossingTicker;
import org.justnoone.jme.entity.ModEntities;
import org.justnoone.jme.block.ModBlocks;
import org.justnoone.jme.item.ModItemGroups;
import org.justnoone.jme.item.ModItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.justnoone.jme.network.MagicRailNetworking;
import org.justnoone.jme.network.MagicRouteStateSync;
import org.justnoone.jme.network.MagicVersionCheck;
import org.justnoone.jme.config.MagicConfigReloader;
import org.justnoone.jme.dashboard.MagicDashboardServer;
import org.justnoone.jme.systemmap.SystemMapOverlayCacheStore;
import org.mtr.mapping.registry.Registry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class JmeFabric implements ModInitializer {

    private static final Logger LOGGER = LogManager.getLogger("MAGIC");

    @Override
    public void onInitialize() {
        jme$logStartupBanner();
        final Registry registry = new Registry();
        ModItemGroups.registerModItemGroups(registry);
        ModItems.registerModItems(registry);
        ModBlocks.registerModBlocks(registry);
        ModEntities.register();
        CrossingSignal.registerSounds();
        ModItemGroups.fillTabs();
        Jme.init(registry);
        registry.init();
        MagicRailNetworking.registerServer();
        // Players need the server's exact MAGIC version to join (since 1.6.0).
        MagicVersionCheck.registerServer();
        MagicServerCommands.register();
        CrossingLinkerHandler.register();
        CrossingConfigPackets.register();
        // Universal rail nodes: the brush opens their screen, which sends their settings.
        org.justnoone.jme.universal.UniversalNodeInteraction.register();
        org.justnoone.jme.universal.UniversalNodePackets.register();
        // The Bridge Creator's editor saves its design on the item.
        org.justnoone.jme.bridge.BridgePackets.register();
        // Bus and tram stop signs ask for the lines of their platform.
        org.justnoone.jme.network.BusStopPackets.register();
        CrossingTicker.register();
        // Car stop markers: right-click opens their screen; markers whose block is gone are removed.
        org.justnoone.jme.block.CarStopMarkerInteraction.register();
        // Samples loaded chunks around players for the web map's world underlay.
        org.justnoone.jme.dashboard.TileRenderer.register();
        // Players online, for the web map's player list.
        org.justnoone.jme.dashboard.DashboardPlayerSampler.register();
        // Jam alerts: trains stopped away from a platform, reported in the chat (/magic jamalerts).
        org.justnoone.jme.rail.JamAlertsBroadcaster.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            final MagicConfigReloader.ReloadResult result = MagicConfigReloader.reloadAllFromDisk();
            LOGGER.info("[MAGIC] Reloaded config on server start: {}", result.toDebugString());
            SystemMapOverlayCacheStore.onServerStarted(server);
            org.justnoone.jme.dashboard.TileRenderer.onServerStarted(SystemMapOverlayCacheStore.getWorldKey());
            MagicDashboardServer.setTileProvider((x, z, zoom) -> org.justnoone.jme.dashboard.TileRenderer.getTile(server, x, z, zoom));
            // Dedicated servers listen on all interfaces so players can open http://<server-ip>:8088/livemap.
            MagicDashboardServer.start(FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER);
        });

        // Clients render route types and alternative platforms from the server's state, not their local files.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> MagicRouteStateSync.sendTo(handler.player));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> org.justnoone.jme.network.MagicPassengersSync.sendTo(handler.player));

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            MagicDashboardServer.stop();
            org.justnoone.jme.dashboard.TileRenderer.saveAll();
            org.justnoone.jme.dashboard.DashboardPlayerSampler.clear();
            SystemMapOverlayCacheStore.onServerStopping();
        });
    }

    private static void jme$logStartupBanner() {
        final String version = FabricLoader.getInstance()
                .getModContainer(Jme.MOD_ID)
                .map(modContainer -> modContainer.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");

        final String banner = String.join("\n",
                ":            .......           ",
                ":        ###........###       ",
                ":     #####.............#     ",
                ":   #######...............##  ",
                ":  #########       .......... ",
                ":  #######    #..    ........ ",
                ":  ######    #####    ....... ",
                ":  ######  #######  ......... ",
                ":  @@#####    #####    ....... ",
                ":  @@@#####    ###    ####.#.. ",
                ":  @@@@@#####       ########## ",
                ":   @@@@@@#################### ",
                ":     @@@@@@###############    ",
                ":        @@@@@##########       ",
                ":            @@@@###           ",
                String.format(": %s - JustNoone - 2026 MIT", version)
        );
        LOGGER.info(banner);
    }
}
