/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

import org.mtr.core.data.Position;
import org.mtr.core.data.RailMath;
import org.mtr.core.data.Rail.Shape;
import org.mtr.core.data.RailMath.RenderRail;
import org.mtr.core.tool.Angle;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.doubles.DoubleDoubleImmutablePair;

public class UniversalRailMath extends RailMath {
   private static final double DEGENERATE_SEGMENT_LENGTH = 1.0E-6;
   private final RailGeometryCore core;
   private final Shape shape;
   private final RailPose pose;
   private final boolean firstIsPosition1;
   private static boolean firstInstallLogged = false;

   public static boolean markFirstInstallLogged() {
      if (firstInstallLogged) {
         return false;
      } else {
         firstInstallLogged = true;
         return true;
      }
   }

   public UniversalRailMath(
      Position firstPosition,
      Angle firstAngle,
      Position secondPosition,
      Angle secondAngle,
      Shape shape,
      double verticalRadius,
      RailPose pose,
      boolean firstIsPosition1
   ) {
      super(firstPosition, firstAngle, secondPosition, secondAngle, shape, verticalRadius);
      this.shape = shape;
      this.pose = pose;
      this.firstIsPosition1 = firstIsPosition1;
      double offsetX1 = firstIsPosition1 ? pose.offsetX1 : pose.offsetX2;
      double offsetY1 = firstIsPosition1 ? pose.offsetY1 : pose.offsetY2;
      double offsetZ1 = firstIsPosition1 ? pose.offsetZ1 : pose.offsetZ2;
      double offsetX2 = firstIsPosition1 ? pose.offsetX2 : pose.offsetX1;
      double offsetY2 = firstIsPosition1 ? pose.offsetY2 : pose.offsetY1;
      double offsetZ2 = firstIsPosition1 ? pose.offsetZ2 : pose.offsetZ1;
      double pitch1 = Math.toRadians(firstIsPosition1 ? pose.pitch1Degrees : pose.pitch2Degrees);
      double pitch2 = Math.toRadians(firstIsPosition1 ? pose.pitch2Degrees : pose.pitch1Degrees);
      RailRollProfile rollProfile = rollProfileFor(pose, firstIsPosition1);
      double[] anchor1 = new double[]{
         (double)firstPosition.getX() + offsetX1, (double)firstPosition.getY() + offsetY1, (double)firstPosition.getZ() + offsetZ1
      };
      double[] anchor2 = new double[]{
         (double)secondPosition.getX() + offsetX2, (double)secondPosition.getY() + offsetY2, (double)secondPosition.getZ() + offsetZ2
      };
      this.core = new RailGeometryCore(
         anchor1, anchor2, firstAngle.angleRadians, secondAngle.angleRadians, shapeMode(shape), verticalRadius, pitch1, pitch2, rollProfile, pose.halfGauge
      );
      ((RailMathBounds) (Object) this).jme$setBounds(this.core.minX, this.core.minY, this.core.minZ, this.core.maxX, this.core.maxY, this.core.maxZ);
   }

   public static int shapeMode(Shape shape) {
      if (shape == Shape.TWO_RADII) {
         return 1;
      } else {
         return shape == Shape.CABLE ? 2 : 0;
      }
   }

   public RailPose jme$getPose() {
      return this.pose;
   }

   public RailGeometryCore getGeometryCore() {
      return this.core;
   }

   public static RailRollProfile rollProfileFor(RailPose pose, boolean firstIsPosition1) {
      if (pose.hasRailTilt()) {
         double middleFraction = pose.railTiltMiddleFraction;
         return firstIsPosition1
            ? RailRollProfile.threePointDegrees(pose.railTiltStartDegrees, pose.railTiltMiddleDegrees, pose.railTiltEndDegrees, middleFraction)
            : RailRollProfile.threePointDegrees(pose.railTiltEndDegrees, pose.railTiltMiddleDegrees, pose.railTiltStartDegrees, 1.0 - middleFraction);
      } else {
         return firstIsPosition1
            ? RailRollProfile.twoPointDegrees(pose.roll1Degrees, pose.roll2Degrees)
            : RailRollProfile.twoPointDegrees(pose.roll2Degrees, pose.roll1Degrees);
      }
   }

   public static double middleBreakpointFraction(RailGeometryCore geometryCore, boolean firstIsPosition1) {
      double parameterSpaceFraction = parameterSpaceBreakpointFraction(geometryCore);
      return firstIsPosition1 ? parameterSpaceFraction : 1.0 - parameterSpaceFraction;
   }

   public static double middleBreakpointFraction(RailMath railMath) {
      if (railMath instanceof UniversalRailMath) {
         final UniversalRailMath universal = (UniversalRailMath) railMath;
         return middleBreakpointFraction(universal.core, universal.firstIsPosition1);
      }
      return 0.5;
   }

   private static double parameterSpaceBreakpointFraction(RailGeometryCore geometryCore) {
      if (geometryCore == null) {
         return 0.5;
      } else {
         double count1 = geometryCore.getLength1();
         double count2 = geometryCore.getLength2();
         double length = count1 + count2;
         if (!(length > 0.0) || !Double.isFinite(length)) {
            return 0.5;
         } else if (!(count1 <= 1.0E-6) && !(count2 <= 1.0E-6)) {
            double fraction = count1 / length;
            return fraction > 0.0 && !(fraction >= 1.0) ? fraction : 0.5;
         } else {
            return 0.5;
         }
      }
   }

   public Vector getPosition(double rawValue, boolean reverse) {
      if (this.core == null) {
         return super.getPosition(rawValue, reverse);
      } else {
         double[] position = this.core.getPosition(rawValue, reverse);
         return new Vector(position[0], position[1], position[2]);
      }
   }

   public double getLength() {
      return this.core == null ? super.getLength() : this.core.getLength();
   }

   public Shape getShape() {
      return this.core == null ? super.getShape() : this.shape;
   }

   public DoubleDoubleImmutablePair getHorizontalRadii() {
      return this.core == null ? super.getHorizontalRadii() : new DoubleDoubleImmutablePair(this.core.getHorizontalRadius1(), this.core.getHorizontalRadius2());
   }

   public double getVerticalRadius() {
      return this.core == null ? super.getVerticalRadius() : this.core.getVerticalRadius();
   }

   public double getMaxVerticalRadius() {
      return this.core == null ? super.getMaxVerticalRadius() : this.core.getMaxVerticalRadius();
   }

   public void render(RenderRail renderRail, double interval, float offsetRadius1, float offsetRadius2) {
      if (this.core == null) {
         super.render(renderRail, interval, offsetRadius1, offsetRadius2);
      } else {
         this.renderSegment(0.0, this.core.getLength1(), interval, offsetRadius1, offsetRadius2, renderRail);
         this.renderSegment(this.core.getLength1(), this.core.getLength2(), interval, offsetRadius1, offsetRadius2, renderRail);
      }
   }

   private void renderSegment(double rawValueOffset, double count, double interval, float offsetRadius1, float offsetRadius2, RenderRail renderRail) {
      double increment = !(count < 0.5) && !(interval <= 0.0) ? count / (double)Math.round(count) * interval : 0.5;
      boolean sameRadius = offsetRadius1 == offsetRadius2;
      double[] previousCorner1 = null;
      double[] previousCorner2 = null;
      double previousY = 0.0;

      for (double i = 0.0; i < count + increment - 0.1; i += increment) {
         double value = rawValueOffset + i;
         double[] corner1 = this.core.getOffsetPosition(value, (double)offsetRadius1);
         double[] corner2 = sameRadius ? corner1 : this.core.getOffsetPosition(value, (double)offsetRadius2);
         double y = this.core.getPositionY(value);
         if (previousCorner1 != null) {
            renderRail.renderRail(
               previousCorner1[0], previousCorner1[2], previousCorner2[0], previousCorner2[2], corner2[0], corner2[2], corner1[0], corner1[2], previousY, y
            );
         }

         previousCorner1 = corner1;
         previousCorner2 = corner2;
         previousY = y;
      }
   }
}
