package org.justnoone.jme.dashboard;

/**
 * What a client knows about the web map of the server it is on, sent with the route state snapshot: whether the map
 * runs, its port and its public address. The MTR dashboard uses it to load rails and the world map from it.
 */
public final class DashboardClientInfo {

    private static volatile boolean known;
    private static volatile boolean running;
    private static volatile int port;
    private static volatile String publicUrl = "";

    private DashboardClientInfo() {
    }

    public static void set(boolean running, int port, String publicUrl) {
        DashboardClientInfo.running = running;
        DashboardClientInfo.port = port;
        DashboardClientInfo.publicUrl = publicUrl == null ? "" : publicUrl.trim();
        known = true;
    }

    public static void clear() {
        known = false;
        running = false;
        port = 0;
        publicUrl = "";
    }

    public static boolean isKnown() {
        return known;
    }

    public static boolean isRunning() {
        return known && running && port > 0;
    }

    public static int getPort() {
        return port;
    }

    public static String getPublicUrl() {
        return publicUrl;
    }
}
