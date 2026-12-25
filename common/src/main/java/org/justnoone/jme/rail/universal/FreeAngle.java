/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

import java.util.concurrent.ConcurrentHashMap;
import org.mtr.core.tool.Angle;

public interface FreeAngle {
   ConcurrentHashMap<Float, Angle> PHANTOM_CACHE = new ConcurrentHashMap<>();

   Angle jme$fromDegrees(double var1);

   Angle jme$fromRadians(double var1);

   void jme$setRadians(double var1);

   static Angle fromDegrees(double degrees) {
      return ((FreeAngle) (Object) Angle.S).jme$fromDegrees(degrees);
   }

   static Angle fromRadians(double radians) {
      return ((FreeAngle) (Object) Angle.S).jme$fromRadians(radians);
   }
}
