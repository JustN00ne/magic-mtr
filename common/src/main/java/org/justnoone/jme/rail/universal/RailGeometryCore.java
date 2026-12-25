/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

public final class RailGeometryCore {
   public static final int SHAPE_QUADRATIC = 0;
   public static final int SHAPE_TWO_RADII = 1;
   public static final int SHAPE_CABLE = 2;
   private static final double ACCEPT_THRESHOLD = 1.0E-4;
   private static final int CABLE_CURVATURE_SCALE = 1000;
   private static final int MAX_CABLE_DIP = 8;
   private static final double RENDER_SEGMENT_LOOP_MARGIN = 0.1;
   public final long minX;
   public final long minY;
   public final long minZ;
   public final long maxX;
   public final long maxY;
   public final long maxZ;
   private final double xStart;
   private final double zStart;
   private final double xEnd;
   private final double zEnd;
   private final double angle1Radians;
   private final double angle2Radians;
   private final int shape;
   private final double yStart;
   private final double yEnd;
   private final double h1;
   private final double k1;
   private final double r1;
   private final double tStart1;
   private final double tEnd1;
   private final double h2;
   private final double k2;
   private final double r2;
   private final double tStart2;
   private final double tEnd2;
   private final boolean reverseT1;
   private final boolean reverseT2;
   private final boolean isStraight1;
   private final boolean isStraight2;
   private final boolean valid;
   private final double verticalRadius;
   private final double slope1;
   private final double slope2;
   private final boolean hermite;
   private final RailRollProfile rollProfile;
   private final double halfGauge;

   public RailGeometryCore(double[] anchor1, double[] anchor2, double angle1Radians, double angle2Radians, int shape, double verticalRadius) {
      this(anchor1, anchor2, angle1Radians, angle2Radians, shape, verticalRadius, 0.0, 0.0, RailRollProfile.NONE, 0.7175);
   }

   public RailGeometryCore(
      double[] anchor1,
      double[] anchor2,
      double angle1Radians,
      double angle2Radians,
      int shape,
      double verticalRadius,
      double pitch1Radians,
      double pitch2Radians,
      RailRollProfile rollProfile,
      double halfGauge
   ) {
      this.xStart = anchor1[0];
      this.zStart = anchor1[2];
      this.xEnd = anchor2[0];
      this.zEnd = anchor2[2];
      this.yStart = anchor1[1];
      this.yEnd = anchor2[1];
      this.angle1Radians = angle1Radians;
      this.angle2Radians = angle2Radians;
      this.shape = shape;
      this.slope1 = Math.tan(pitch1Radians);
      this.slope2 = Math.tan(pitch2Radians);
      this.hermite = this.slope1 != 0.0 || this.slope2 != 0.0;
      this.rollProfile = rollProfile == null ? RailRollProfile.NONE : rollProfile;
      this.halfGauge = halfGauge > 0.0 ? halfGauge : 0.7175;
      float degrees1 = normalize180f((float)Math.toDegrees(angle1Radians));
      float degrees2 = normalize180f((float)Math.toDegrees(angle2Radians));
      double cos1 = Math.cos(angle1Radians);
      double sin1 = Math.sin(angle1Radians);
      double cos2 = Math.cos(angle2Radians);
      double sin2 = Math.sin(angle2Radians);
      double rotateCos = Math.cos((double)((float)angle1Radians));
      double rotateSin = Math.sin((double)((float)angle1Radians));
      double differenceX = this.xEnd - this.xStart;
      double differenceZ = this.zEnd - this.zStart;
      double deltaSide = differenceX * rotateCos + differenceZ * rotateSin;
      double deltaForward = differenceZ * rotateCos - differenceX * rotateSin;
      double localH1 = 0.0;
      double localK1 = 0.0;
      double localR1 = 0.0;
      double localTStart1 = 0.0;
      double localTEnd1 = 0.0;
      double localH2 = 0.0;
      double localK2 = 0.0;
      double localR2 = 0.0;
      double localTStart2 = 0.0;
      double localTEnd2 = 0.0;
      boolean localReverseT1 = false;
      boolean localReverseT2 = false;
      boolean localIsStraight1 = true;
      boolean localIsStraight2 = true;
      if (isParallel(degrees1, degrees2)) {
         if (Math.abs(deltaForward) < 1.0E-4) {
            localH1 = cos1;
            localK1 = sin1;
            if (Math.abs(cos1) >= 0.5 && Math.abs(sin1) >= 0.5) {
               localR1 = (cos1 * this.zStart - sin1 * this.xStart) / cos1 / cos1;
               localTStart1 = this.xStart / cos1;
               localTEnd1 = this.xEnd / cos1;
            } else {
               double divisor = Math.cos(radiansOf(normalize180f(degrees1 + degrees1)));
               localR1 = (cos1 * this.zStart - sin1 * this.xStart) / divisor;
               localTStart1 = (cos1 * this.xStart - sin1 * this.zStart) / divisor;
               localTEnd1 = (cos1 * this.xEnd - sin1 * this.zEnd) / divisor;
            }

            localReverseT1 = localTStart1 > localTEnd1;
            localIsStraight1 = true;
            localIsStraight2 = true;
         } else if (Math.abs(deltaSide) > 1.0E-4) {
            double radius = (deltaForward * deltaForward + deltaSide * deltaSide) / (4.0 * deltaForward);
            localR1 = Math.abs(radius);
            localR2 = localR1;
            localH1 = this.xStart - radius * sin1;
            localK1 = this.zStart + radius * cos1;
            localH2 = this.xEnd - radius * sin2;
            localK2 = this.zEnd + radius * cos2;
            localReverseT1 = deltaForward < 0.0 != deltaSide < 0.0;
            localReverseT2 = !localReverseT1;
            localTStart1 = getTBounds(this.xStart, localH1, this.zStart, localK1, localR1);
            localTEnd1 = getTBounds(this.xStart + differenceX / 2.0, localH1, this.zStart + differenceZ / 2.0, localK1, localR1, localTStart1, localReverseT1);
            localTStart2 = getTBounds(this.xStart + differenceX / 2.0, localH2, this.zStart + differenceZ / 2.0, localK2, localR1);
            localTEnd2 = getTBounds(this.xEnd, localH2, this.zEnd, localK2, localR1, localTStart2, localReverseT2);
            localIsStraight1 = false;
            localIsStraight2 = false;
         }
      } else {
         boolean flip1 = deltaSide < -1.0E-4;
         float newDegrees1 = flip1 ? normalize180f(degrees1 + 180.0F) : degrees1;
         double newAngle1Radians = flip1 ? radiansOf(newDegrees1) : angle1Radians;
         boolean flip2 = cos2 * differenceX + sin2 * differenceZ < -1.0E-4;
         float newDegrees2 = flip2 ? normalize180f(degrees2 + 180.0F) : degrees2;
         double newAngle2Radians = flip2 ? radiansOf(newDegrees2) : angle2Radians;
         double angleForward = Math.atan2(deltaForward, deltaSide);
         double angleDifference = radiansOf(normalize180f(newDegrees2 - newDegrees1));
         if (Math.signum(angleForward) == Math.signum(angleDifference)) {
            double absAngleForward = Math.abs(angleForward);
            double newCos1 = Math.cos(newAngle1Radians);
            double newSin1 = Math.sin(newAngle1Radians);
            double newCos2 = Math.cos(newAngle2Radians);
            double newSin2 = Math.sin(newAngle2Radians);
            double cosDifference = Math.cos(angleDifference);
            double sinDifference = Math.sin(angleDifference);
            double tanDifference = Math.tan(angleDifference);
            double halfTanDifference = Math.tan(angleDifference / 2.0);
            if (absAngleForward - Math.abs(angleDifference / 2.0) < 1.0E-4) {
               double offsetSide = Math.abs(deltaForward / halfTanDifference);
               double remainingSide = deltaSide - offsetSide;
               double deltaXEnd = this.xStart + remainingSide * newCos1;
               double deltaZEnd = this.zStart + remainingSide * newSin1;
               localH1 = newCos1;
               localK1 = newSin1;
               if (Math.abs(newCos1) >= 0.5 && Math.abs(newSin1) >= 0.5) {
                  localR1 = (newCos1 * this.zStart - newSin1 * this.xStart) / newCos1 / newCos1;
                  localTStart1 = this.xStart / newCos1;
                  localTEnd1 = deltaXEnd / newCos1;
               } else {
                  double divisor = Math.cos(radiansOf(normalize180f(newDegrees1 + newDegrees1)));
                  localR1 = (newCos1 * this.zStart - newSin1 * this.xStart) / divisor;
                  localTStart1 = (newCos1 * this.xStart - newSin1 * this.zStart) / divisor;
                  localTEnd1 = (newCos1 * deltaXEnd - newSin1 * deltaZEnd) / divisor;
               }

               localIsStraight1 = true;
               localReverseT1 = localTStart1 > localTEnd1;
               double radius = deltaForward / (1.0 - cosDifference);
               localR2 = Math.abs(radius);
               localH2 = deltaXEnd - radius * newSin1;
               localK2 = deltaZEnd + radius * newCos1;
               localReverseT2 = deltaForward < 0.0;
               localTStart2 = getTBounds(deltaXEnd, localH2, deltaZEnd, localK2, localR2);
               localTEnd2 = getTBounds(this.xEnd, localH2, this.zEnd, localK2, localR2, localTStart2, localReverseT2);
               localIsStraight2 = false;
            } else if (absAngleForward - Math.abs(angleDifference) < 1.0E-4) {
               double crossSide = deltaForward / tanDifference;
               double remainingSide = (deltaSide - crossSide) * (1.0 + cosDifference);
               double remainingForward = (deltaSide - crossSide) * sinDifference;
               double deltaXEnd = this.xStart + remainingSide * newCos1 - remainingForward * newSin1;
               double deltaZEnd = this.zStart + remainingSide * newSin1 + remainingForward * newCos1;
               double radius = (deltaSide - deltaForward / tanDifference) / halfTanDifference;
               localR1 = Math.abs(radius);
               localH1 = this.xStart - radius * newSin1;
               localK1 = this.zStart + radius * newCos1;
               localIsStraight1 = false;
               localReverseT1 = deltaForward < 0.0;
               localTStart1 = getTBounds(this.xStart, localH1, this.zStart, localK1, localR1);
               localTEnd1 = getTBounds(deltaXEnd, localH1, deltaZEnd, localK1, localR1, localTStart1, localReverseT1);
               localH2 = newCos2;
               localK2 = newSin2;
               if (Math.abs(newCos2) >= 0.5 && Math.abs(newSin2) >= 0.5) {
                  localR2 = (newCos2 * deltaZEnd - newSin2 * deltaXEnd) / newCos2 / newCos2;
                  localTStart2 = deltaXEnd / newCos2;
                  localTEnd2 = this.xEnd / newCos2;
               } else {
                  double divisor = Math.cos(radiansOf(normalize180f(newDegrees2 + newDegrees2)));
                  localR2 = (newCos2 * deltaZEnd - newSin2 * deltaXEnd) / divisor;
                  localTStart2 = (newCos2 * deltaXEnd - newSin2 * deltaZEnd) / divisor;
                  localTEnd2 = (newCos2 * this.xEnd - newSin2 * this.zEnd) / divisor;
               }

               localIsStraight2 = true;
               localReverseT2 = localTStart2 > localTEnd2;
            }
         }
      }

      this.h1 = localH1;
      this.k1 = localK1;
      this.r1 = localR1;
      this.tStart1 = localTStart1;
      this.tEnd1 = localTEnd1;
      this.h2 = localH2;
      this.k2 = localK2;
      this.r2 = localR2;
      this.tStart2 = localTStart2;
      this.tEnd2 = localTEnd2;
      this.reverseT1 = localReverseT1;
      this.reverseT2 = localReverseT2;
      this.isStraight1 = localIsStraight1;
      this.isStraight2 = localIsStraight2;
      this.valid = this.h1 != 0.0
         || this.k1 != 0.0
         || this.h2 != 0.0
         || this.k2 != 0.0
         || this.r1 != 0.0
         || this.r2 != 0.0
         || this.tStart1 != 0.0
         || this.tStart2 != 0.0
         || this.tEnd1 != 0.0
         || this.tEnd2 != 0.0;
      this.verticalRadius = Math.min(verticalRadius, this.getMaxVerticalRadius());
      double[] bounds = new double[]{Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
      this.sampleSegment(this.h1, this.k1, this.r1, this.tStart1, this.tEnd1, 0.0, 0.1, this.reverseT1, this.isStraight1, bounds);
      this.sampleSegment(
         this.h2, this.k2, this.r2, this.tStart2, this.tEnd2, Math.abs(this.tEnd1 - this.tStart1), 0.1, this.reverseT2, this.isStraight2, bounds
      );
      this.minX = bounds[0] > bounds[3] ? 0L : (long)Math.floor(bounds[0]);
      this.minY = bounds[1] > bounds[4] ? 0L : (long)Math.floor(bounds[1]);
      this.minZ = bounds[2] > bounds[5] ? 0L : (long)Math.floor(bounds[2]);
      this.maxX = bounds[3] < bounds[0] ? 0L : (long)Math.ceil(bounds[3]);
      this.maxY = bounds[4] < bounds[1] ? 0L : (long)Math.ceil(bounds[4]);
      this.maxZ = bounds[5] < bounds[2] ? 0L : (long)Math.ceil(bounds[5]);
   }

   public double getLength() {
      return this.getLength1() + this.getLength2();
   }

   public double getLength1() {
      return Math.abs(this.tEnd1 - this.tStart1);
   }

   public double getLength2() {
      return Math.abs(this.tEnd2 - this.tStart2);
   }

   public double getHorizontalRadius1() {
      return this.isStraight1 ? 0.0 : Math.abs(this.r1);
   }

   public double getHorizontalRadius2() {
      return this.isStraight2 ? 0.0 : Math.abs(this.r2);
   }

   public double getVerticalRadius() {
      return this.verticalRadius;
   }

   public int getShapeMode() {
      return this.shape;
   }

   public boolean isValid() {
      return this.valid;
   }

   public boolean isHermite() {
      return this.hermite;
   }

   public RailRollProfile getRollProfile() {
      return this.rollProfile;
   }

   public double getHalfGauge() {
      return this.halfGauge;
   }

   public double getMaxVerticalRadius() {
      double length = this.getLength();
      double height = this.yEnd - this.yStart;
      return Math.floor((length * length + height * height) * 100.0 / Math.abs(4.0 * height)) / 100.0;
   }

   public double[] getPosition(double rawValue, boolean reverse) {
      double count1 = this.getLength1();
      double count2 = this.getLength2();
      double clampedValue = clampSafe(rawValue, 0.0, count1 + count2);
      double value = reverse ? count1 + count2 - clampedValue : clampedValue;
      double y = this.getPositionY(value);
      double[] xz;
      if (value <= count1) {
         xz = getPositionXZ(this.h1, this.k1, this.r1, (this.reverseT1 ? -1.0 : 1.0) * value + this.tStart1, 0.0, this.isStraight1);
      } else {
         xz = getPositionXZ(this.h2, this.k2, this.r2, (this.reverseT2 ? -1.0 : 1.0) * (value - count1) + this.tStart2, 0.0, this.isStraight2);
      }

      return new double[]{xz[0], y, xz[2]};
   }

   public double[] getOffsetPosition(double value, double radiusOffset) {
      double count1 = this.getLength1();
      double clamped = clampSafe(value, 0.0, this.getLength());
      double[] xz;
      if (clamped <= count1) {
         xz = getPositionXZ(this.h1, this.k1, this.r1, (this.reverseT1 ? -1.0 : 1.0) * clamped + this.tStart1, radiusOffset, this.isStraight1);
      } else {
         xz = getPositionXZ(this.h2, this.k2, this.r2, (this.reverseT2 ? -1.0 : 1.0) * (clamped - count1) + this.tStart2, radiusOffset, this.isStraight2);
      }

      return new double[]{xz[0], this.getPositionY(clamped), xz[2]};
   }

   public double getPositionY(double value) {
      return this.basePositionY(value) + this.rollLift(value);
   }

   public double rollLift(double value) {
      return this.rollProfile.isZero() ? 0.0 : Math.abs(this.halfGauge * Math.sin(this.getRollRadians(value)));
   }

   public double getRollRadians(double value) {
      return this.rollProfile.getRadians(this.fractionAt(value));
   }

   public double getRollRadians(double value, boolean reverse) {
      return this.getRollRadians(reverse ? this.getLength() - value : value);
   }

   public double fractionAt(double value) {
      double length = this.getLength();
      return length <= 0.0 ? 0.0 : clampSafe(value, 0.0, length) / length;
   }

   public double parameterAt(double x, double z) {
      double candidate1 = this.projectOnSegment(this.h1, this.k1, this.r1, this.tStart1, this.tEnd1, this.reverseT1, this.isStraight1, 0.0, x, z);
      double candidate2 = this.projectOnSegment(this.h2, this.k2, this.r2, this.tStart2, this.tEnd2, this.reverseT2, this.isStraight2, this.getLength1(), x, z);
      double length = this.getLength();
      if (Double.isNaN(candidate1)) {
         return clampSafe(candidate2, 0.0, length);
      } else if (Double.isNaN(candidate2)) {
         return clampSafe(candidate1, 0.0, length);
      } else {
         double[] position1 = this.getPosition(candidate1, false);
         double[] position2 = this.getPosition(candidate2, false);
         double distance1 = squaredDistance(position1[0], position1[2], x, z);
         double distance2 = squaredDistance(position2[0], position2[2], x, z);
         return clampSafe(distance2 < distance1 ? candidate2 : candidate1, 0.0, length);
      }
   }

   private static double[] getPositionXZ(double h, double k, double r, double t, double radiusOffset, boolean isStraight) {
      return !isStraight
         ? new double[]{h + (r + radiusOffset) * Math.cos(t / r) + 0.5, 0.0, k + (r + radiusOffset) * Math.sin(t / r) + 0.5}
         : new double[]{h * t + k * ((Math.abs(h) >= 0.5 && Math.abs(k) >= 0.5 ? 0.0 : r) + radiusOffset) + 0.5, 0.0, k * t + h * (r - radiusOffset) + 0.5};
   }

   private double basePositionY(double value) {
      if (this.hermite) {
         return this.hermitePositionY(value);
      } else if (this.yStart == this.yEnd) {
         return this.yStart;
      } else {
         double length = this.getLength();
         switch (this.shape) {
            case 1:
               if (this.verticalRadius <= 0.0) {
                  return value / length * (this.yEnd - this.yStart) + this.yStart;
               } else {
                  double vTheta = this.getVTheta();
                  double curveLength = Math.sin(vTheta) * this.verticalRadius;
                  double curveHeight = (1.0 - Math.cos(vTheta)) * this.verticalRadius;
                  int sign = this.yStart < this.yEnd ? 1 : -1;
                  if (value < curveLength) {
                     return (double)sign * (this.verticalRadius - Math.sqrt(this.verticalRadius * this.verticalRadius - value * value)) + this.yStart;
                  } else {
                     if (value > length - curveLength) {
                        double remaining = length - value;
                        return (double)(-sign) * (this.verticalRadius - Math.sqrt(this.verticalRadius * this.verticalRadius - remaining * remaining))
                           + this.yEnd;
                     }

                     return (double)sign
                           * ((value - curveLength) / (length - 2.0 * curveLength) * (Math.abs(this.yEnd - this.yStart) - 2.0 * curveHeight) + curveHeight)
                        + this.yStart;
                  }
               }
            case 2:
               if (value < 0.5) {
                  return this.yStart;
               } else {
                  if (value > length - 0.5) {
                     return this.yEnd;
                  }

                  double cableOffsetValue = value - 0.5;
                  double offsetLength = length - 1.0;
                  double posY = this.yStart + (this.yEnd - this.yStart) * cableOffsetValue / offsetLength;
                  double dip = offsetLength * offsetLength / 4.0 / 1000.0;
                  return posY + (dip > 8.0 ? 8.0 / dip : 1.0) * (cableOffsetValue - offsetLength) * cableOffsetValue / 1000.0;
               }
            default:
               double intercept = length / 2.0;
               double yChange;
               double yInitial;
               double offsetValue;
               if (value < intercept) {
                  yChange = (this.yEnd - this.yStart) / 2.0;
                  yInitial = this.yStart;
                  offsetValue = value;
               } else {
                  yChange = (this.yStart - this.yEnd) / 2.0;
                  yInitial = this.yEnd;
                  offsetValue = length - value;
               }

               return yChange * offsetValue * offsetValue / (intercept * intercept) + yInitial;
         }
      }
   }

   private double hermitePositionY(double value) {
      double length = this.getLength();
      if (length <= 0.0) {
         return this.yStart;
      } else {
         double t = clampSafe(value, 0.0, length) / length;
         double t2 = t * t;
         double t3 = t2 * t;
         double h00 = 2.0 * t3 - 3.0 * t2 + 1.0;
         double h10 = t3 - 2.0 * t2 + t;
         double h01 = -2.0 * t3 + 3.0 * t2;
         double h11 = t3 - t2;
         return h00 * this.yStart + h10 * this.slope1 * length + h01 * this.yEnd + h11 * this.slope2 * length;
      }
   }

   private double getVTheta() {
      double height = Math.abs(this.yEnd - this.yStart);
      double length = this.getLength();
      return 2.0 * Math.atan2(Math.sqrt(height * height - 4.0 * this.verticalRadius * height + length * length) - length, height - 4.0 * this.verticalRadius);
   }

   private void sampleSegment(
      double h, double k, double r, double tStart, double tEnd, double rawValueOffset, double interval, boolean reverseT, boolean isStraight, double[] bounds
   ) {
      double count = Math.abs(tEnd - tStart);
      double increment = !(count < 0.5) && !(interval <= 0.0) ? count / (double)Math.round(count) * interval : 0.5;
      boolean hasPrevious = false;
      double previousX = 0.0;
      double previousY = 0.0;
      double previousZ = 0.0;

      for (double i = 0.0; i < count + increment - 0.1; i += increment) {
         double t = (reverseT ? -1.0 : 1.0) * i + tStart;
         double y = this.getPositionY(i + rawValueOffset);
         double[] corner = getPositionXZ(h, k, r, t, 0.0, isStraight);
         if (hasPrevious) {
            accumulate(bounds, previousX, previousY, previousZ);
            accumulate(bounds, corner[0], y, corner[2]);
         }

         previousX = corner[0];
         previousY = y;
         previousZ = corner[2];
         hasPrevious = true;
      }
   }

   private static void accumulate(double[] bounds, double x, double y, double z) {
      bounds[0] = Math.min(x, bounds[0]);
      bounds[1] = Math.min(y, bounds[1]);
      bounds[2] = Math.min(z, bounds[2]);
      bounds[3] = Math.max(x, bounds[3]);
      bounds[4] = Math.max(y, bounds[4]);
      bounds[5] = Math.max(z, bounds[5]);
   }

   private static double getTBounds(double x, double h, double z, double k, double r) {
      return Math.atan2(z - k, x - h) * r;
   }

   private static double getTBounds(double x, double h, double z, double k, double r, double tStart, boolean reverse) {
      double t = getTBounds(x, h, z, k, r);
      if (t < tStart && !reverse) {
         return t + (Math.PI * 2) * r;
      } else {
         return t > tStart && reverse ? t - (Math.PI * 2) * r : t;
      }
   }

   private static boolean isParallel(float degrees1, float degrees2) {
      double difference = (double)normalize180f(degrees1 - degrees2);
      return Math.abs(difference) < 0.001 || Math.abs(Math.abs(difference) - 180.0) < 0.001;
   }

   private static float normalize180f(float degrees) {
      float result = degrees % 360.0F;
      if (result < -180.0F) {
         result += 360.0F;
      } else if (result >= 180.0F) {
         result -= 360.0F;
      }

      return result;
   }

   private static double radiansOf(float degrees) {
      return Math.toRadians((double)degrees);
   }

   private static double clampSafe(double value, double minimum, double maximum) {
      return value < minimum ? minimum : (value > maximum ? maximum : value);
   }

   private static double squaredDistance(double x1, double z1, double x2, double z2) {
      double dx = x2 - x1;
      double dz = z2 - z1;
      return dx * dx + dz * dz;
   }

   private double projectOnSegment(
      double h, double k, double r, double tStart, double tEnd, boolean reverse, boolean isStraight, double rawValueOffset, double x, double z
   ) {
      double count = Math.abs(tEnd - tStart);
      if (count != 0.0 && (h != 0.0 || k != 0.0 || r != 0.0)) {
         double lower = Math.min(tStart, tEnd);
         double upper = Math.max(tStart, tEnd);
         double t;
         if (isStraight) {
            double base = Math.abs(h) >= 0.5 && Math.abs(k) >= 0.5 ? 0.0 : r;
            double centreX = x - 0.5 - k * base;
            double centreZ = z - 0.5 - h * r;
            double denominator = h * h + k * k;
            double projected = (centreX * h + centreZ * k) / denominator;
            t = clampSafe(projected, lower, upper);
         } else {
            double raw = r * Math.atan2(z - 0.5 - k, x - 0.5 - h);
            double period = (Math.PI * 2) * r;
            double best = Double.NaN;
            double bestDistance = Double.MAX_VALUE;

            for (int shift = -2; shift <= 2; shift++) {
               double candidate = raw + (double)shift * period;
               double clamped = clampSafe(candidate, lower, upper);
               double distance = Math.abs(candidate - clamped);
               if (distance < bestDistance) {
                  bestDistance = distance;
                  best = clamped;
               }
            }

            t = best;
         }

         if (Double.isNaN(t)) {
            return Double.NaN;
         } else {
            double parameterInSegment = reverse ? -(t - tStart) : t - tStart;
            return rawValueOffset + parameterInSegment;
         }
      } else {
         return Double.NaN;
      }
   }
}
