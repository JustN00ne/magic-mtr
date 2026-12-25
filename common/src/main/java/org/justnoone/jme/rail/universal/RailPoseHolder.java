/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Rail.Shape;
import org.mtr.core.tool.Angle;

public interface RailPoseHolder {
   RailPose jme$getPose();

   void jme$setPose(RailPose var1);

   default void jme$rebuildRailMath() {
   }

   Position jme$railPosition1();

   Position jme$railPosition2();

   Angle jme$railAngle1();

   Angle jme$railAngle2();

   Shape jme$railShape();

   double jme$railVerticalRadius();

   static void apply(Rail rail, RailPose pose) {
      if (rail != null) {
         RailPoseHolder holder = (RailPoseHolder) (Object) rail;
         holder.jme$setPose(pose);
         holder.jme$rebuildRailMath();
      }
   }

   static RailPose peek(Rail rail) {
      return rail == null ? RailPose.DEFAULT : ((RailPoseHolder) (Object) rail).jme$getPose();
   }
}
