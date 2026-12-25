package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.MagicPassengersClient;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.mtr.core.data.Lift;
import org.mtr.mapping.holder.ClientWorld;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.RenderLifts;

public final class LiftAccess {
   private static Method method;
   private static Constructor<?> worldHolder;
   private static boolean failed;

   private LiftAccess() {
   }

   private static boolean init() {
      if (method != null) {
         return true;
      } else if (failed) {
         return false;
      } else {
         try {
            Class<?> holder = ClientWorld.class;

            for (Constructor<?> c : holder.getConstructors()) {
               if (c.getParameterCount() == 1 && c.getParameterTypes()[0].isAssignableFrom(net.minecraft.client.world.ClientWorld.class)) {
                  worldHolder = c;
                  break;
               }
            }

            if (worldHolder == null) {
               throw new NoSuchMethodException("ClientWorld holder constructor");
            } else {
               Method m = RenderLifts.class.getDeclaredMethod("getLiftPositionAndRotation", holder, Lift.class);
               m.setAccessible(true);
               method = m;
               return true;
            }
         } catch (ReflectiveOperationException | RuntimeException var51) {
            failed = true;
            MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Lift cabin position unavailable ({}); NPCs will be hidden while riding lifts", var51.toString());
            return false;
         }
      }
   }

   public static PositionAndRotation cabin(net.minecraft.client.world.ClientWorld world, Lift lift) {
      if (!init()) {
         return null;
      } else {
         try {
            Object holder = worldHolder.newInstance(world);
            Object result = method.invoke(null, holder, lift);
            return result instanceof PositionAndRotation ? (PositionAndRotation)result : null;
         } catch (ReflectiveOperationException | RuntimeException var41) {
            failed = true;
            method = null;
            return null;
         }
      }
   }
}
