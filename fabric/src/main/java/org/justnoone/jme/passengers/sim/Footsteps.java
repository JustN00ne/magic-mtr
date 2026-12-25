package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.util.Hash;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.client.world.ClientWorld;

final class Footsteps {
   private static final double RANGE = 12.0;
   private static final int MAX_PER_TICK = 2;
   private static long lastTick = -1L;
   private static int playedThisTick;

   private Footsteps() {
   }

   static void tick(Npc npc, ClientWorld world) {
      double volume = CrowdConfig.get().footstepVolume;
      if (!(volume <= 0.0) && npc.walking && !(npc.moveSpeed < 0.02) && !npc.hidden && !(npc.alpha < 0.5F)) {
         npc.stepAccum = npc.stepAccum + npc.moveSpeed;
         if (!(npc.stepAccum < 0.75)) {
            npc.stepAccum = 0.0;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null && client.gameRenderer != null && client.gameRenderer.getCamera() != null) {
               Vec3d cam = client.gameRenderer.getCamera().getPos();
               double distSq = cam.squaredDistanceTo(npc.x, npc.y, npc.z);
               if (!(distSq > 144.0)) {
                  long tick = CrowdManager.get().tick();
                  if (tick != lastTick) {
                     lastTick = tick;
                     playedThisTick = 0;
                  }

                  if (playedThisTick < 2) {
                     playedThisTick++;
                     float falloff = (float)(1.0 - Math.sqrt(distSq) / 12.0);
                     float pitch = 0.9F + (float)Hash.unit(npc.seed, tick, 81L) * 0.2F;

                     try {
                        world.playSound(npc.x, npc.y, npc.z, SoundEvents.BLOCK_STONE_STEP, SoundCategory.NEUTRAL, (float)volume * falloff, pitch, true);
                     } catch (RuntimeException var13) {
                     }
                  }
               }
            }
         }
      } else {
         npc.stepAccum = 0.0;
      }
   }
}
