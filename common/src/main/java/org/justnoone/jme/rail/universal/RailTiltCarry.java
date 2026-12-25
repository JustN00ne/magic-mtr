/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;


public final class RailTiltCarry {
   public final boolean hasRailTilt;
   public final double startDegrees;
   public final double middleDegrees;
   public final double endDegrees;
   public final double middleFraction;
   public final double halfGauge;

   public RailTiltCarry(boolean hasRailTilt, double startDegrees, double middleDegrees, double endDegrees, double middleFraction, double halfGauge) {
      this.hasRailTilt = hasRailTilt;
      this.startDegrees = startDegrees;
      this.middleDegrees = middleDegrees;
      this.endDegrees = endDegrees;
      this.middleFraction = middleFraction;
      this.halfGauge = halfGauge;
   }

   public static final RailTiltCarry NONE = new RailTiltCarry(false, 0.0, 0.0, 0.0, 0.5, 0.7175);

   public static RailTiltCarry fromPose(RailPose pose, boolean reversed) {
      if (pose == null || !pose.hasRailTilt()) {
         return NONE;
      } else {
         return !reversed
            ? new RailTiltCarry(
               true, pose.railTiltStartDegrees, pose.railTiltMiddleDegrees, pose.railTiltEndDegrees, pose.railTiltMiddleFraction, pose.halfGauge
            )
            : new RailTiltCarry(
               true, pose.railTiltEndDegrees, pose.railTiltMiddleDegrees, pose.railTiltStartDegrees, 1.0 - pose.railTiltMiddleFraction, pose.halfGauge
            );
      }
   }

   public RailPose mergeInto(RailPose nodePose) {
      return !this.hasRailTilt ? nodePose : nodePose.withRailTilt(this.startDegrees, this.middleDegrees, this.endDegrees, this.middleFraction, this.halfGauge);
   }
}
