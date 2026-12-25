package org.justnoone.jme.rail;

import org.justnoone.jme.config.JmeConfig;
import org.mtr.core.data.Data;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Position;
import org.mtr.core.data.Station;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Utilities;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Jam alerts: when a train has been standing still away from a platform for {@link JmeConfig#jamAlertsMinutes()}
 * minutes (held at a signal, blocked by another train, stuck on a broken path), a message goes to everyone on the
 * server, and to a Discord channel if {@code jam_alerts_discord_webhook} is set in {@code magic.json}:
 * <pre>[MAGIC] Train jammed: Line 1 (Depot A) has been stopped for 3 min at 120 64 -450, near Station X (85 blocks away)</pre>
 * In the game chat the coordinates can be clicked to teleport there (for players allowed to use {@code /tp}).
 * A second message says when it moves again. Off by default; ops turn it on with {@code /magic jamalerts on}.
 * <p>
 * The trains are simulated on MTR's own threads, so messages for the chat are queued here and sent by the server
 * thread ({@link #pollChatMessage()}); Discord messages are posted from a background thread.
 */
public final class JamAlerts {

    private static final JamTracker TRACKER = new JamTracker();
    private static final Queue<Alert> CHAT_MESSAGES = new ConcurrentLinkedQueue<>();
    private static final int MAX_QUEUED_MESSAGES = 50;
    private static final long FORGET_INTERVAL_MILLIS = 30_000;
    private static final double PLATFORM_EPSILON = 1e-3;
    private static volatile long lastForgetMillis;
    private static volatile long lastWebhookErrorLogMillis;
    private static ExecutorService webhookExecutor;

    private JamAlerts() {
    }

    /**
     * Called for every simulation step of a train standing still ({@code Vehicle.simulateStopped}).
     */
    public static void onStopped(Vehicle vehicle, @Nullable Data data, double railProgress, int currentIndex, long millisElapsed) {
        if (!JmeConfig.jamAlertsEnabled() || vehicle == null || !(data instanceof Simulator)) {
            return;
        }
        final VehicleExtraData extraData = vehicle.vehicleExtraData;
        if (extraData == null || extraData.immutablePath == null || extraData.immutablePath.isEmpty()) {
            return;
        }
        final boolean awayFromPlatform = !extraData.getIsCurrentlyManual() && !isAtPlatform(extraData.immutablePath, currentIndex, railProgress);
        final long now = System.currentTimeMillis();
        final JamTracker.Event event = TRACKER.stopped(vehicle.getId(), railProgress, millisElapsed, awayFromPlatform, JmeConfig.jamAlertsMinutes() * 60_000L, now);
        handle(event, vehicle, (Simulator) data);
        if (now - lastForgetMillis > FORGET_INTERVAL_MILLIS) {
            lastForgetMillis = now;
            TRACKER.forgetStale(now);
        }
    }

    /**
     * Called for every simulation step of a moving train ({@code Vehicle.simulateMoving}).
     */
    public static void onMoving(Vehicle vehicle, @Nullable Data data) {
        if (vehicle == null || !(data instanceof Simulator)) {
            return;
        }
        handle(TRACKER.moved(vehicle.getId()), vehicle, (Simulator) data);
    }

    /**
     * The next message for the server chat, or null. Called on the server thread.
     */
    @Nullable
    public static Alert pollChatMessage() {
        return CHAT_MESSAGES.poll();
    }

    /**
     * Forgets every tracked train (when the feature is turned off), so turning it on again starts fresh.
     */
    public static void reset() {
        TRACKER.clear();
        CHAT_MESSAGES.clear();
    }

    /**
     * Sends a test message to the chat and, if set, the Discord webhook.
     */
    public static void sendTest() {
        send(new Alert(Alert.Kind.INFO, "[MAGIC] Jam alerts test: this is where jammed trains will be reported.", "", "", ""));
    }

    /**
     * Whether the train stands at the stopping point of a platform stop: the start of a path segment that follows a
     * segment with a dwell time (where MTR stops trains at platforms).
     */
    static boolean isAtPlatform(List<PathData> path, int currentIndex, double railProgress) {
        final PathData current = Utilities.getElement(path, currentIndex);
        final PathData previous = Utilities.getElement(path, currentIndex - 1);
        if (current == null || previous == null || previous.getDwellTime() <= 0) {
            return false;
        }
        return Math.abs(railProgress - current.getStartDistance()) < PLATFORM_EPSILON;
    }

    private static void handle(JamTracker.Event event, Vehicle vehicle, Simulator simulator) {
        if (event == JamTracker.Event.NONE || !JmeConfig.jamAlertsEnabled()) {
            return;
        }
        try {
            final String train = describeTrain(vehicle, simulator);
            final Vector head = vehicle.getHeadPosition();
            final long x = Math.round(head.x);
            final long y = Math.round(head.y);
            final long z = Math.round(head.z);
            final String coordinates = x + " " + y + " " + z;
            final String command = teleportCommand(simulator.dimension, x, y + 1, z);
            final String after = describeSurroundings(simulator, x, y, z);
            if (event == JamTracker.Event.JAMMED) {
                send(new Alert(Alert.Kind.JAMMED, String.format(Locale.ROOT, "[MAGIC] Train jammed: %s has been stopped for %d min at ", train, JmeConfig.jamAlertsMinutes()), coordinates, command, after));
            } else {
                send(new Alert(Alert.Kind.CLEARED, String.format(Locale.ROOT, "[MAGIC] Moving again: %s, was jammed at ", train), coordinates, command, after));
            }
        } catch (Throwable ignored) {
        }
    }

    private static String describeTrain(Vehicle vehicle, Simulator simulator) {
        final VehicleExtraData extraData = vehicle.vehicleExtraData;
        final String routeName = formatName(extraData.getThisRouteName());
        final String routeNumber = formatName(extraData.getThisRouteNumber());
        final Depot depot = simulator.depotIdMap.get(extraData.getDepotId());
        final String depotName = depot == null ? "" : formatName(depot.getName());
        final StringBuilder builder = new StringBuilder();
        if (!routeNumber.isEmpty()) {
            builder.append(routeNumber);
        }
        if (!routeName.isEmpty()) {
            builder.append(builder.length() > 0 ? " " : "").append(routeName);
        }
        if (!depotName.isEmpty()) {
            builder.append(builder.length() > 0 ? " (" + depotName + ")" : "a train from " + depotName);
        }
        return builder.length() > 0 ? builder.toString() : "a train";
    }

    /**
     * What follows the coordinates: the dimension if it is not the overworld, and the station the train is in, or the
     * nearest one with its distance (horizontal, to the station's centre).
     */
    static String describeSurroundings(Simulator simulator, long x, long y, long z) {
        final StringBuilder builder = new StringBuilder();
        if (simulator.dimension != null && !simulator.dimension.endsWith("overworld")) {
            builder.append(" in ").append(minecraftDimension(simulator.dimension));
        }
        final Position position = new Position(x, y, z);
        final Station station = nearestStation(simulator, position);
        if (station != null) {
            if (station.inArea(position)) {
                builder.append(", in ").append(formatName(station.getName()));
            } else {
                final Position center = station.getCenter();
                final long distance = center == null ? -1 : Math.round(Math.sqrt(Math.pow(center.getX() - x, 2) + Math.pow(center.getZ() - z, 2)));
                builder.append(", near ").append(formatName(station.getName()));
                if (distance >= 0) {
                    builder.append(" (").append(distance).append(distance == 1 ? " block away)" : " blocks away)");
                }
            }
        }
        return builder.toString();
    }

    /**
     * The command that takes a player to the train: {@code /tp @s x y z}, run in the train's dimension if it is not the
     * overworld.
     */
    static String teleportCommand(@Nullable String dimension, long x, long y, long z) {
        final String tp = "tp @s " + x + " " + y + " " + z;
        if (dimension == null || dimension.isEmpty() || dimension.endsWith("overworld")) {
            return "/" + tp;
        }
        return "/execute in " + minecraftDimension(dimension) + " run " + tp;
    }

    /**
     * MTR writes dimensions with a slash ({@code minecraft/the_nether}); Minecraft commands want a colon.
     */
    static String minecraftDimension(String dimension) {
        return dimension.contains(":") ? dimension : dimension.replaceFirst("/", ":");
    }

    @Nullable
    private static Station nearestStation(Simulator simulator, Position position) {
        Station nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (final Station station : simulator.stations) {
            if (station.inArea(position)) {
                return station;
            }
            final Position center = station.getCenter();
            if (center == null) {
                continue;
            }
            final double dx = center.getX() - position.getX();
            final double dz = center.getZ() - position.getZ();
            final double distance = dx * dx + dz * dz;
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = station;
            }
        }
        return nearest;
    }

    /**
     * MTR names keep their languages apart with {@code |} ("Lisboa|Lisbon"); show them side by side.
     */
    private static String formatName(@Nullable String name) {
        return name == null ? "" : name.replace("|", " / ").trim();
    }

    private static void send(Alert alert) {
        if (CHAT_MESSAGES.size() < MAX_QUEUED_MESSAGES) {
            CHAT_MESSAGES.add(alert);
        }
        final String webhook = JmeConfig.jamAlertsDiscordWebhook();
        if (webhook != null && webhook.startsWith("https://")) {
            postToWebhook(webhook, alert.plainText());
        }
    }

    private static synchronized void postToWebhook(String webhook, String message) {
        if (webhookExecutor == null) {
            webhookExecutor = Executors.newSingleThreadExecutor(runnable -> {
                final Thread thread = new Thread(runnable, "MAGIC jam alerts webhook");
                thread.setDaemon(true);
                return thread;
            });
        }
        webhookExecutor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                final JsonObject body = new JsonObject();
                body.addProperty("content", message);
                // Never ping anyone, whatever a route or station is called.
                final JsonObject allowedMentions = new JsonObject();
                allowedMentions.add("parse", new JsonArray());
                body.add("allowed_mentions", allowedMentions);
                final byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection = (HttpURLConnection) new URL(webhook).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("User-Agent", "MAGIC jam alerts");
                try (OutputStream outputStream = connection.getOutputStream()) {
                    outputStream.write(bytes);
                }
                final int code = connection.getResponseCode();
                if (code >= 300) {
                    logWebhookError("HTTP " + code);
                }
            } catch (Throwable throwable) {
                logWebhookError(throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void logWebhookError(String error) {
        final long now = System.currentTimeMillis();
        if (now - lastWebhookErrorLogMillis > 60_000) {
            lastWebhookErrorLogMillis = now;
            org.apache.logging.log4j.LogManager.getLogger("MAGIC").warn("[MAGIC] Jam alerts: could not post to the Discord webhook ({})", error);
        }
    }

    /**
     * One alert: the text before the coordinates, the coordinates (clickable in the game chat, running
     * {@link #command}) and the text after them.
     */
    public static final class Alert {

        public enum Kind {JAMMED, CLEARED, INFO}

        public final Kind kind;
        public final String before;
        public final String coordinates;
        public final String command;
        public final String after;

        public Alert(Kind kind, String before, String coordinates, String command, String after) {
            this.kind = kind;
            this.before = before;
            this.coordinates = coordinates;
            this.command = command;
            this.after = after;
        }

        public String plainText() {
            return before + coordinates + after;
        }
    }
}
