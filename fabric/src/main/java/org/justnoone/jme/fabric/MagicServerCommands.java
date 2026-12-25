package org.justnoone.jme.fabric;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import org.justnoone.jme.config.MagicConfigReloader;
import org.justnoone.jme.dashboard.DashboardAuth;
import org.justnoone.jme.rail.WaypointNodeCreator;
import org.justnoone.jme.rail.WaypointRegistry;
import org.mtr.core.data.Data;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.mapping.holder.World;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Supplier;

public final class MagicServerCommands {

    private static final String COMMAND_CALLBACK_V2 = "net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback";
    private static final String COMMAND_CALLBACK_V1 = "net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback";

    private MagicServerCommands() {
    }

    public static void register() {
        if (registerWithCallback(COMMAND_CALLBACK_V2)) {
            return;
        }
        registerWithCallback(COMMAND_CALLBACK_V1);
    }

    private static boolean registerWithCallback(String callbackClassName) {
        try {
            final Class<?> callbackClass = Class.forName(callbackClassName);
            final Object event = callbackClass.getField("EVENT").get(null);
            final Method registerMethod = findEventRegisterMethod(event, callbackClass);
            if (registerMethod == null) {
                throw new NoSuchMethodException(event.getClass().getName() + ".register(...)");
            }

            final Object callback = Proxy.newProxyInstance(callbackClass.getClassLoader(), new Class<?>[]{callbackClass}, (proxy, method, args) -> {
                if (!"register".equals(method.getName()) || args == null || args.length < 1 || !(args[0] instanceof CommandDispatcher)) {
                    return null;
                }

                @SuppressWarnings("unchecked") final CommandDispatcher<ServerCommandSource> dispatcher = (CommandDispatcher<ServerCommandSource>) args[0];
                dispatcher.register(buildRootCommand());
                return null;
            });

            registerMethod.invoke(event, callback);
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        } catch (Throwable throwable) {
            System.err.println("[MAGIC] Failed to register server commands: " + throwable.getMessage());
            return false;
        }
    }

    private static Method findEventRegisterMethod(Object event, Class<?> callbackClass) {
        if (event == null || callbackClass == null) {
            return null;
        }

        // EVENT is an instance of Fabric's package-private ArrayBackedEvent; invoking its public methods reflectively
        // through that class throws IllegalAccessException. Go through the public API type instead.
        try {
            final Class<?> eventApiClass = Class.forName("net.fabricmc.fabric.api.event.Event");
            if (eventApiClass.isInstance(event)) {
                return eventApiClass.getMethod("register", Object.class);
            }
        } catch (Exception ignored) {
        }

        for (final Method method : event.getClass().getMethods()) {
            if (!"register".equals(method.getName()) || method.getParameterCount() != 1) {
                continue;
            }
            if (method.getParameterTypes()[0].isAssignableFrom(callbackClass)) {
                return method;
            }
        }

        for (final Method method : event.getClass().getDeclaredMethods()) {
            if (!"register".equals(method.getName()) || method.getParameterCount() != 1) {
                continue;
            }
            if (method.getParameterTypes()[0].isAssignableFrom(callbackClass)) {
                method.setAccessible(true);
                return method;
            }
        }

        return null;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildRootCommand() {
        return CommandManager.literal("magic")
                // The one way to sign in on the web map (and so into its editor for config/MAGIC/system/):
                // a 6-digit code to type on any device, and a link that signs in on this computer.
                .then(CommandManager.literal("auth")
                        .executes(context -> generateAuthCode(context.getSource())))
                .then(CommandManager.literal("waypoint")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("add")
                                .then(CommandManager.argument("name", StringArgumentType.word())
                                        .executes(context -> addWaypoint(context.getSource(), StringArgumentType.getString(context, "name")))))
                        .then(CommandManager.literal("remove")
                                .then(CommandManager.argument("name", StringArgumentType.word())
                                        .executes(context -> removeWaypoint(context.getSource(), StringArgumentType.getString(context, "name")))))
                        .then(CommandManager.literal("list")
                                .executes(context -> listWaypoints(context.getSource())))
                )
                // Alternative platforms are off by default and only the server's own switch moves trains: the one in
                // a player's settings is that player's machine only. Ops turn it on for the server here.
                .then(CommandManager.literal("alternativeplatforms")
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(context -> alternativePlatforms(context.getSource(), null))
                        .then(CommandManager.literal("on")
                                .executes(context -> alternativePlatforms(context.getSource(), true)))
                        .then(CommandManager.literal("off")
                                .executes(context -> alternativePlatforms(context.getSource(), false))))
                // Jam alerts: a chat message (and a Discord webhook post, if set in magic.json) when a train has
                // been standing away from a platform for some minutes.
                .then(CommandManager.literal("jamalerts")
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(context -> jamAlerts(context.getSource(), null))
                        .then(CommandManager.literal("on")
                                .executes(context -> jamAlerts(context.getSource(), true)))
                        .then(CommandManager.literal("off")
                                .executes(context -> jamAlerts(context.getSource(), false)))
                        .then(CommandManager.literal("test")
                                .executes(context -> jamAlertsTest(context.getSource())))
                        .then(CommandManager.literal("minutes")
                                .then(CommandManager.argument("minutes", IntegerArgumentType.integer(1, org.justnoone.jme.config.JmeConfig.JAM_ALERTS_MAX_MINUTES))
                                        .executes(context -> jamAlertsMinutes(context.getSource(), IntegerArgumentType.getInteger(context, "minutes"))))))
                // AI passengers (1.7.0): off by default. Each player's client draws them while the server says on.
                .then(CommandManager.literal("passengers")
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(context -> passengers(context.getSource(), null))
                        .then(CommandManager.literal("on")
                                .executes(context -> passengers(context.getSource(), true)))
                        .then(CommandManager.literal("off")
                                .executes(context -> passengers(context.getSource(), false))))
                .then(CommandManager.literal("debug")
                        .requires(source -> source.hasPermissionLevel(2))
                        // Writes why each train keeps or changes platform to the server log ("[MAGIC alternatives]").
                        .then(CommandManager.literal("alternatives")
                                .then(CommandManager.literal("on")
                                        .executes(context -> alternativesDebug(context.getSource(), true)))
                                .then(CommandManager.literal("off")
                                        .executes(context -> alternativesDebug(context.getSource(), false))))
                        .then(CommandManager.literal("config")
                                .then(CommandManager.literal("reload")
                                        .executes(context -> reloadConfig(context.getSource())))
                                .then(CommandManager.literal("status")
                                        .executes(context -> status(context.getSource()))))
                        .then(CommandManager.literal("reload")
                                .then(CommandManager.literal("all")
                                        .executes(context -> reloadAll(context.getSource())))));
    }

    private static int alternativePlatforms(ServerCommandSource source, Boolean enabled) {
        if (enabled != null && enabled != org.justnoone.jme.config.JmeConfig.alternativePlatformsEnabled()) {
            org.justnoone.jme.config.JmeConfig.setAlternativePlatformsEnabled(enabled);
            org.justnoone.jme.config.JmeConfig.save();
            org.justnoone.jme.rail.AlternativePlatformRegistry.reloadFromDisk();
            // Players' menus follow the server's switch. (ServerCommandSource.getServer() is not in 1.16.)
            org.justnoone.jme.network.MagicRouteStateSync.broadcast(source.getWorld().getServer());
        }
        sendFeedback(source, "[MAGIC] Alternative platforms on this server: " + (org.justnoone.jme.rail.AlternativePlatformRegistry.isEnabled() ? "§aON" : "§cOFF")
                + (enabled == null ? "§r (/magic alternativeplatforms on|off)" : ""));
        return Command.SINGLE_SUCCESS;
    }

    private static int passengers(ServerCommandSource source, Boolean enabled) {
        if (enabled != null && enabled != org.justnoone.jme.config.JmeConfig.passengersEnabled()) {
            org.justnoone.jme.config.JmeConfig.setPassengersEnabled(enabled);
            org.justnoone.jme.config.JmeConfig.save();
            org.justnoone.jme.network.MagicPassengersSync.broadcast(source.getWorld().getServer());
        }
        sendFeedback(source, "[MAGIC] AI passengers on this server: " + (org.justnoone.jme.config.JmeConfig.passengersEnabled() ? "§aON" : "§cOFF")
                + "§r (drawn by each player's own client; players with another passenger mod keep that mod's)"
                + (enabled == null ? " - /magic passengers on|off" : ""));
        return Command.SINGLE_SUCCESS;
    }

    private static int jamAlerts(ServerCommandSource source, Boolean enabled) {
        if (enabled != null && enabled != org.justnoone.jme.config.JmeConfig.jamAlertsEnabled()) {
            org.justnoone.jme.config.JmeConfig.setJamAlertsEnabled(enabled);
            org.justnoone.jme.config.JmeConfig.save();
            org.justnoone.jme.rail.JamAlerts.reset();
        }
        final String webhook = org.justnoone.jme.config.JmeConfig.jamAlertsDiscordWebhook();
        sendFeedback(source, "[MAGIC] Jam alerts on this server: " + (org.justnoone.jme.config.JmeConfig.jamAlertsEnabled() ? "§aON" : "§cOFF")
                + "§r (trains stopped away from a platform for " + org.justnoone.jme.config.JmeConfig.jamAlertsMinutes() + " min; Discord webhook "
                + (webhook != null && webhook.startsWith("https://") ? "set" : "not set") + ")"
                + (enabled == null ? " - /magic jamalerts on|off|test|minutes <n>" : ""));
        return Command.SINGLE_SUCCESS;
    }

    private static int jamAlertsMinutes(ServerCommandSource source, int minutes) {
        org.justnoone.jme.config.JmeConfig.setJamAlertsMinutes(minutes);
        org.justnoone.jme.config.JmeConfig.save();
        return jamAlerts(source, null);
    }

    private static int jamAlertsTest(ServerCommandSource source) {
        org.justnoone.jme.rail.JamAlerts.sendTest();
        sendFeedback(source, "[MAGIC] Test alert sent to the chat" + (org.justnoone.jme.config.JmeConfig.jamAlertsDiscordWebhook().startsWith("https://") ? " and the Discord webhook (errors go to the server log)." : "."));
        return Command.SINGLE_SUCCESS;
    }

    private static int alternativesDebug(ServerCommandSource source, boolean enabled) {
        org.justnoone.jme.rail.AlternativePlatformRegistry.setDebugLogging(enabled);
        sendFeedback(source, "[MAGIC] Alternative platform log " + (enabled
                ? "§aON§r: lines starting with [MAGIC alternatives] go to the server log (logs/latest.log)."
                : "§cOFF"));
        if (enabled && !org.justnoone.jme.rail.AlternativePlatformRegistry.isEnabled()) {
            sendFeedback(source, "§e[MAGIC] Alternative platforms are OFF on this server: /magic alternativeplatforms on");
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int reloadConfig(ServerCommandSource source) {
        final MagicConfigReloader.ReloadResult result = MagicConfigReloader.reloadMainConfigFromDisk();
        // Passengers' switch and travel ranges live in magic.json too.
        org.justnoone.jme.network.MagicPassengersSync.broadcast(source.getWorld().getServer());
        sendFeedback(source, "[MAGIC] Reloaded magic.json: " + result.toDebugString());
        return Command.SINGLE_SUCCESS;
    }

    private static int reloadAll(ServerCommandSource source) {
        final MagicConfigReloader.ReloadResult result = MagicConfigReloader.reloadAllFromDisk();
        sendFeedback(source, "[MAGIC] Reloaded all MAGIC configs: " + result.toDebugString());
        return Command.SINGLE_SUCCESS;
    }

    private static int addWaypoint(ServerCommandSource source, String name) {
        final net.minecraft.server.world.ServerWorld serverWorld = source.getWorld();
        final World wrappedWorld = new World(serverWorld);
        final Data data = WaypointNodeCreator.resolveSimulator(wrappedWorld);
        if (data == null) {
            sendFeedback(source, "[MAGIC] Could not resolve MTR data for this world.");
            return 0;
        }

        final int px = (int) Math.floor(source.getPosition().getX());
        final int py = (int) Math.floor(source.getPosition().getY());
        final int pz = (int) Math.floor(source.getPosition().getZ());
        final Position pos = new Position(px, py, pz);
        final Platform platform = WaypointNodeCreator.createWaypointPlatform(data, name, pos);
        if (platform != null) {
            WaypointRegistry.register(platform.getId(), name, 0x5555FF, pos);
            sendFeedback(source, "[MAGIC] Waypoint '" + name + "' created (platform id=" + platform.getId() + ") at " + px + ", " + py + ", " + pz + " [dwellTime=0]");
            return Command.SINGLE_SUCCESS;
        }
        sendFeedback(source, "[MAGIC] Failed to create waypoint '" + name + "'.");
        return 0;
    }

    private static int removeWaypoint(ServerCommandSource source, String name) {
        final net.minecraft.server.world.ServerWorld serverWorld = source.getWorld();
        final World wrappedWorld = new World(serverWorld);
        final Data data = WaypointNodeCreator.resolveSimulator(wrappedWorld);
        if (data == null) {
            sendFeedback(source, "[MAGIC] Could not resolve MTR data for this world.");
            return 0;
        }

        final WaypointRegistry.Waypoint wpEntry = WaypointRegistry.getAllAsList().stream()
                .filter(wp -> wp.name.equals(name))
                .findFirst().orElse(null);
        if (wpEntry != null) {
            WaypointNodeCreator.removeWaypointPlatform(data, wpEntry.id);
            WaypointRegistry.unregister(wpEntry.id);
            sendFeedback(source, "[MAGIC] Waypoint '" + name + "' removed.");
            return Command.SINGLE_SUCCESS;
        }

        for (final Platform p : data.platformIdMap.values()) {
            if (p != null && name.equals(p.getName()) && p.getDwellTime() == 0) {
                WaypointNodeCreator.removeWaypointPlatform(data, p.getId());
                sendFeedback(source, "[MAGIC] Waypoint '" + name + "' removed (platform id=" + p.getId() + ").");
                return Command.SINGLE_SUCCESS;
            }
        }

        sendFeedback(source, "[MAGIC] Waypoint not found: " + name);
        return 0;
    }

    private static int listWaypoints(ServerCommandSource source) {
        final net.minecraft.server.world.ServerWorld serverWorld = source.getWorld();
        final World wrappedWorld = new World(serverWorld);
        final Data data = WaypointNodeCreator.resolveSimulator(wrappedWorld);

        int count = 0;
        if (data != null) {
            for (final Platform p : data.platformIdMap.values()) {
                if (p != null && p.getDwellTime() == 0) {
                    final Position pos = WaypointNodeCreator.getPlatformPosition(p);
                    final String posStr = pos != null
                            ? pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                            : "unknown";
                    sendFeedback(source, "  - " + p.getName() + " (platform id=" + p.getId() + ") @ " + posStr);
                    count++;
                }
            }
        }
        if (count == 0) {
            sendFeedback(source, "[MAGIC] No waypoint platforms found.");
        } else {
            sendFeedback(source, "[MAGIC] Waypoint platforms (" + count + "):");
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int status(ServerCommandSource source) {
        final MagicConfigReloader.ReloadResult result = MagicConfigReloader.current();
        sendFeedback(source, "[MAGIC] Current config: " + result.toDebugString());
        return Command.SINGLE_SUCCESS;
    }

    /**
     * {@code /magic auth}: signs the player in on the web map. The 6-digit code (valid 5 minutes, once) can be typed on
     * any device, a phone too; clicking it copies it. Where the map's address is known, a link (valid 10 minutes,
     * once) opens the map signed in, with the editor open for players who may edit.
     */
    private static int generateAuthCode(ServerCommandSource source) {
        try {
            final net.minecraft.server.network.ServerPlayerEntity player = source.getPlayer();
            final java.util.UUID uuid = player.getUuid();
            final String username = player.getGameProfile().getName();
            final org.justnoone.jme.dashboard.DashboardAuthConfig authConfig = DashboardAuth.getConfig();
            final boolean isAdmin = source.hasPermissionLevel(authConfig.getOpLevel());
            final boolean canEdit = isAdmin || authConfig.isEditor(uuid);

            final String code = DashboardAuth.generateCode(uuid, username, isAdmin);
            final String base = mapAddress();
            sendFeedback(source, "§a[MAGIC] Web map sign-in code (5 min, once). Click it to copy:");
            sendFeedback(source, org.justnoone.jme.compat.McCompat.copyable("   " + code + "   ", code, "Click to copy " + code));
            if (!canEdit) {
                sendFeedback(source, "§7You may view the map; to edit it, an admin can add you to the editors in config/MAGIC/configs/dashboard_auth.json.");
            } else if (base.isEmpty()) {
                sendFeedback(source, "§7Open the MAGIC map (port " + org.justnoone.jme.dashboard.MagicDashboardServer.serverConfig().port + "), click the pencil and enter the code.");
                sendFeedback(source, "§7(An admin can set \"publicUrl\" in config/MAGIC/configs/dashboard_server.json to get a link here.)");
            } else {
                final String token = DashboardAuth.generateLinkToken(uuid, username, isAdmin);
                sendFeedback(source, "§7Or open the map editor directly (10 min, once):");
                sendFeedback(source, org.justnoone.jme.compat.McCompat.link("Open the map editor", base + "/?editor=" + token));
            }
            return Command.SINGLE_SUCCESS;
        } catch (Exception e) {
            sendFeedback(source, "§c[MAGIC] Failed to generate auth code: " + e.getMessage());
            return 0;
        }
    }

    /** The web map's address for links in chat, or "" when unknown (dedicated server without "publicUrl"). */
    private static String mapAddress() {
        final org.justnoone.jme.dashboard.DashboardServerConfig config = org.justnoone.jme.dashboard.MagicDashboardServer.serverConfig();
        String base = config.publicUrl == null ? "" : config.publicUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        // Singleplayer / LAN host: the map runs on this computer. (ServerCommandSource.getServer() is not in 1.16.)
        final boolean dedicated = net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
        if (base.isEmpty() && !dedicated) {
            base = "http://localhost:" + config.port;
        }
        return base;
    }

    private static void sendFeedback(ServerCommandSource source, String message) {
        sendFeedback(source, Text.of(message));
    }

    private static void sendFeedback(ServerCommandSource source, Text text) {
        // sendFeedback takes a Text up to 1.19.4 and a Supplier<Text> from 1.20. Matched by signature, not by name:
        // released jars use intermediary names, so getMethod("sendFeedback", ...) found nothing and every /magic
        // reply was dropped. It is the only public void (Text|Supplier, boolean) method of ServerCommandSource.
        for (final Method method : ServerCommandSource.class.getMethods()) {
            final Class<?>[] parameterTypes = method.getParameterTypes();
            if (method.getReturnType() != void.class || parameterTypes.length != 2 || parameterTypes[1] != boolean.class) {
                continue;
            }
            try {
                if (parameterTypes[0] == Text.class) {
                    method.invoke(source, text, false);
                    return;
                }
                if (parameterTypes[0] == Supplier.class) {
                    method.invoke(source, (Supplier<Text>) () -> text, false);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
    }
}
