/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

public final class RailRollProfile {
   public static final RailRollProfile NONE = new RailRollProfile(new double[]{0.0, 1.0}, new double[]{0.0, 0.0});
   public static final double MIN_MIDDLE_FRACTION = 1.0E-6;
   public static final double MAX_MIDDLE_FRACTION = 0.999999;
   private final double[] fractions;
   private final double[] radians;

   public RailRollProfile(double[] fractions, double[] radians) {
      if (fractions != null && radians != null && fractions.length != 0 && fractions.length == radians.length) {
         this.fractions = (double[])fractions.clone();
         this.radians = (double[])radians.clone();

         for (int i = 1; i < this.fractions.length; i++) {
            if (this.fractions[i] < this.fractions[i - 1]) {
               throw new IllegalArgumentException("RailRollProfile: fractions must be ascending");
            }
         }
      } else {
         throw new IllegalArgumentException("RailRollProfile: fractions/radians must be non-empty and same length");
      }
   }

   public static RailRollProfile twoPoint(double roll1Radians, double roll2Radians) {
      return new RailRollProfile(new double[]{0.0, 1.0}, new double[]{roll1Radians, roll2Radians});
   }

   public static RailRollProfile twoPointDegrees(double roll1Degrees, double roll2Degrees) {
      return twoPoint(Math.toRadians(roll1Degrees), Math.toRadians(roll2Degrees));
   }

   public static RailRollProfile threePointDegrees(double startDegrees, double middleDegrees, double endDegrees, double middleFraction) {
      return new RailRollProfile(
         new double[]{0.0, normalizeMiddleFraction(middleFraction), 1.0},
         new double[]{Math.toRadians(finiteOrZero(startDegrees)), Math.toRadians(finiteOrZero(middleDegrees)), Math.toRadians(finiteOrZero(endDegrees))}
      );
   }

   private static double finiteOrZero(double value) {
      return Double.isFinite(value) ? value : 0.0;
   }

   private static double normalizeMiddleFraction(double fraction) {
      double value = Double.isFinite(fraction) ? fraction : 0.5;
      if (value < 1.0E-6) {
         return 1.0E-6;
      } else {
         return value > 0.999999 ? 0.999999 : value;
      }
   }

   public boolean isZero() {
      for (double value : this.radians) {
         if (value != 0.0) {
            return false;
         }
      }

      return true;
   }

   public double getRadians(double fraction) {
      double t = fraction < 0.0 ? 0.0 : (fraction > 1.0 ? 1.0 : fraction);
      int size = this.fractions.length;
      if (t <= this.fractions[0]) {
         return this.radians[0];
      } else if (t >= this.fractions[size - 1]) {
         return this.radians[size - 1];
      } else {
         for (int i = 1; i < size; i++) {
            double previous = this.fractions[i - 1];
            double current = this.fractions[i];
            if (t < current) {
               double span = current - previous;
               if (span <= 0.0) {
                  return this.radians[i];
               }

               double ratio = (t - previous) / span;
               return this.radians[i - 1] * (1.0 - ratio) + this.radians[i] * ratio;
            }
         }

         return this.radians[size - 1];
      }
   }

   public int size() {
      return this.fractions.length;
   }

   public double fractionAt(int index) {
      return this.fractions[index];
   }

   public double radiansAt(int index) {
      return this.radians[index];
   }
}
