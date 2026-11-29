package org.justnoone.jme.dashboard;

import org.justnoone.jme.Jme;
import org.justnoone.jme.config.MagicConfigPaths;
import org.mtr.core.Main;
import org.mtr.libraries.com.google.gson.Gson;
import org.mtr.libraries.com.google.gson.GsonBuilder;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Network settings for the MAGIC web dashboard / Livemap.
 * Stored at {@code config/MAGIC/configs/dashboard_server.json}.
 *
 * <pre>{
 *   "bindAddress": "auto",
 *   "port": 8088,
 *   "worldMap": "auto",
 *   "blueMapPath": "",
 *   "showPlayers": true,
 *   "publicUrl": ""
 * }</pre>
 *
 * {@code "auto"} listens on every interface on a dedicated server (so players can open the map) and on
 * loopback only in singleplayer / LAN hosts. Any other value is used as the literal bind address
 * (e.g. {@code "0.0.0.0"} or {@code "127.0.0.1"}). The JVM properties {@code -Dmagic.dashboard.bind}
 * and {@code -Dmagic.dashboard.port} override the file.
 *
 * {@code worldMap} picks the terrain under the map: {@code "auto"} uses BlueMap's rendered tiles when BlueMap is on the
 * server and fills what BlueMap has not rendered with MAGIC's own sampling; {@code "bluemap"} uses BlueMap only;
 * {@code "magic"} ignores BlueMap. {@code blueMapPath} is BlueMap's map folder (or its webroot), relative to the server
 * folder; empty means BlueMap's default, {@code bluemap/web/maps/overworld}.
 *
 * {@code showPlayers} lists the players online on the map (name, position, the train they ride), as BlueMap and the MTR
 * system map do. Spectators and invisible players are never shown. {@code false} hides all players.
 *
 * {@code publicUrl} is the address players open the map at (e.g. {@code http://play.example.org:8088}), for the link
 * {@code /magic auth} sends. Empty: {@code http://localhost:<port>} in singleplayer, and on a dedicated server
 * the player is told to open the map and enter the 6-digit code.
 */
public final class DashboardServerConfig {

    public static final String AUTO = "auto";
    public static final String WORLD_MAP_BLUEMAP = "bluemap";
    public static final String WORLD_MAP_MAGIC = "magic";
    private static final int DEFAULT_PORT = 8088;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE_PATH = MagicConfigPaths.resolveConfigFile("dashboard_server.json");

    public final String bindAddress;
    public final int port;
    /** {@link #AUTO}, {@link #WORLD_MAP_BLUEMAP} or {@link #WORLD_MAP_MAGIC}. */
    public final String worldMap;
    public final String blueMapPath;
    public final boolean showPlayers;
    public final String publicUrl;

    private DashboardServerConfig(String bindAddress, int port, String worldMap, String blueMapPath, boolean showPlayers, String publicUrl) {
        this.bindAddress = bindAddress;
        this.port = port;
        this.worldMap = worldMap;
        this.blueMapPath = blueMapPath;
        this.showPlayers = showPlayers;
        this.publicUrl = publicUrl;
    }

    public static DashboardServerConfig load() {
        String bindAddress = AUTO;
        int port = DEFAULT_PORT;
        String worldMap = AUTO;
        String blueMapPath = "";
        boolean showPlayers = true;
        String publicUrl = "";

        if (Files.isRegularFile(FILE_PATH)) {
            try {
                final JsonObject root = JsonParser.parseString(new String(Files.readAllBytes(FILE_PATH), StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.has("bindAddress")) {
                    bindAddress = root.get("bindAddress").getAsString().trim();
                }
                if (root.has("port")) {
                    port = root.get("port").getAsInt();
                }
                if (root.has("worldMap")) {
                    worldMap = root.get("worldMap").getAsString().trim().toLowerCase();
                }
                if (root.has("blueMapPath")) {
                    blueMapPath = root.get("blueMapPath").getAsString().trim();
                }
                if (root.has("showPlayers")) {
                    showPlayers = root.get("showPlayers").getAsBoolean();
                }
                if (root.has("publicUrl")) {
                    publicUrl = root.get("publicUrl").getAsString().trim().replaceAll("/+$", "");
                }
            } catch (Exception e) {
                Main.LOGGER.error("[{}] Failed to read dashboard_server.json - using defaults", Jme.MOD_ID, e);
            }
        } else {
            final JsonObject root = new JsonObject();
            root.addProperty("bindAddress", AUTO);
            root.addProperty("port", DEFAULT_PORT);
            root.addProperty("worldMap", AUTO);
            root.addProperty("blueMapPath", "");
            root.addProperty("showPlayers", true);
            root.addProperty("publicUrl", "");
            try {
                Files.createDirectories(FILE_PATH.getParent());
                Files.write(FILE_PATH, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                Main.LOGGER.warn("[{}] Failed to write default dashboard_server.json", Jme.MOD_ID, e);
            }
        }

        final String bindProperty = System.getProperty("magic.dashboard.bind");
        if (bindProperty != null && !bindProperty.trim().isEmpty()) {
            bindAddress = bindProperty.trim();
        }
        final String portProperty = System.getProperty("magic.dashboard.port");
        if (portProperty != null && !portProperty.trim().isEmpty()) {
            try {
                port = Integer.parseInt(portProperty.trim());
            } catch (NumberFormatException e) {
                Main.LOGGER.warn("[{}] Invalid -Dmagic.dashboard.port '{}' - using {}", Jme.MOD_ID, portProperty, port);
            }
        }
        if (port < 1 || port > 65535) {
            Main.LOGGER.warn("[{}] Dashboard port {} out of range - using {}", Jme.MOD_ID, port, DEFAULT_PORT);
            port = DEFAULT_PORT;
        }
        if (bindAddress.isEmpty()) {
            bindAddress = AUTO;
        }
        if (!WORLD_MAP_BLUEMAP.equals(worldMap) && !WORLD_MAP_MAGIC.equals(worldMap)) {
            if (!AUTO.equals(worldMap)) {
                Main.LOGGER.warn("[{}] Unknown worldMap '{}' in dashboard_server.json - using auto", Jme.MOD_ID, worldMap);
            }
            worldMap = AUTO;
        }
        return new DashboardServerConfig(bindAddress, port, worldMap, blueMapPath, showPlayers, publicUrl);
    }
}
