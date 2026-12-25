package org.justnoone.jme.client.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import org.mtr.mapping.holder.ScreenAbstractMapping;

/**
 * Makes room for MAGIC's own screens: at a large GUI scale (or in a small window) there are too few pixels for them and
 * their texts and buttons would overlap. While such a screen is open it is drawn at the largest scale it fits in; closing
 * it brings the player's own scale back. MTR's screens, also those MAGIC adds controls to, always keep the player's scale.
 */
public final class MagicGuiScale {

    private static final int MIN_WIDTH = 640;
    private static final int MIN_HEIGHT = 340;

    private static ScreenAbstractMapping owner;
    private static double previousScale;
    private static int framebufferWidth;
    private static int framebufferHeight;

    private MagicGuiScale() {
    }

    /**
     * Called when a screen starts laying itself out: when it opens and after the window is resized.
     */
    public static void fit(ScreenAbstractMapping screen) {
        if (!needsRoom(screen)) {
            return;
        }
        final Window window = MinecraftClient.getInstance().getWindow();
        final double current = window.getScaleFactor();
        final boolean sameWindow = framebufferWidth == window.getFramebufferWidth() && framebufferHeight == window.getFramebufferHeight();
        if (owner == screen && sameWindow && current < previousScale) {
            // Laid out again without a resize: the scale is still the one set here.
            return;
        }
        owner = null;
        int scale = (int) current;
        while (scale > 1 && (window.getFramebufferWidth() / scale < MIN_WIDTH || window.getFramebufferHeight() / scale < MIN_HEIGHT)) {
            scale--;
        }
        if (scale < (int) current) {
            owner = screen;
            previousScale = current;
            framebufferWidth = window.getFramebufferWidth();
            framebufferHeight = window.getFramebufferHeight();
            window.setScaleFactor(scale);
            final Screen minecraftScreen = (Screen) (Object) screen;
            minecraftScreen.width = window.getScaledWidth();
            minecraftScreen.height = window.getScaledHeight();
        }
    }

    /**
     * Called when a screen closes, before the next one is laid out.
     */
    public static void restore(ScreenAbstractMapping screen) {
        if (owner == screen) {
            owner = null;
            MinecraftClient.getInstance().getWindow().setScaleFactor(previousScale);
        }
    }

    private static boolean needsRoom(Object screen) {
        return screen.getClass().getName().startsWith("org.justnoone.jme.");
    }
}
