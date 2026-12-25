package org.justnoone.jme.passengers.render;

import java.util.Collections;
import java.util.List;

public final class DebugHud {
   private static boolean enabled;
   private static volatile List<String> lines = Collections.emptyList();

   private DebugHud() {
   }

   public static boolean enabled() {
      return enabled;
   }

   public static void toggle() {
      enabled = !enabled;
      if (!enabled) {
         lines = Collections.emptyList();
      }
   }

   public static void update(List<String> fresh) {
      lines = fresh;
   }

   /**
    * These lines are not drawn as a HUD panel: the HUD API differs between the Minecraft versions MAGIC supports, so
    * MAGIC shows the latest lines in the chat instead ({@code /magicpassengers hud}).
    */
   public static List<String> lines() {
      return lines;
   }

   public static void register() {
   }
}
