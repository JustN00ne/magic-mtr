/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.rail.universal;

public final class RailPose {
   public static final String KEY = "fangsu_rail_extra";
   public static final double DEFAULT_HALF_GAUGE = 0.7175;
   public static final double MAX_RAIL_TILT_DEGREES = 45.0;
   public static final double DEFAULT_RAIL_TILT_MIDDLE_FRACTION = 0.5;
   public static final RailPose DEFAULT = new RailPose(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.7175, 0.0, 0.0, 0.0, 0.0);
   private static final String PREFIX = "v1";
   private static final String PREFIX_V2 = "v2";
   public final double offsetX1;
   public final double offsetY1;
   public final double offsetZ1;
   public final double offsetX2;
   public final double offsetY2;
   public final double offsetZ2;
   public final double halfGauge;
   public final double pitch1Degrees;
   public final double pitch2Degrees;
   public final double roll1Degrees;
   public final double roll2Degrees;
   public final Double railTiltStartDegrees;
   public final Double railTiltMiddleDegrees;
   public final Double railTiltEndDegrees;
   public final double railTiltMiddleFraction;

   public RailPose(
      double offsetX1,
      double offsetY1,
      double offsetZ1,
      double offsetX2,
      double offsetY2,
      double offsetZ2,
      double halfGauge,
      double pitch1Degrees,
      double pitch2Degrees,
      double roll1Degrees,
      double roll2Degrees
   ) {
      this(
         offsetX1, offsetY1, offsetZ1, offsetX2, offsetY2, offsetZ2, halfGauge, pitch1Degrees, pitch2Degrees, roll1Degrees, roll2Degrees, null, null, null, 0.5
      );
   }

   public RailPose(
      double offsetX1,
      double offsetY1,
      double offsetZ1,
      double offsetX2,
      double offsetY2,
      double offsetZ2,
      double halfGauge,
      double pitch1Degrees,
      double pitch2Degrees,
      double roll1Degrees,
      double roll2Degrees,
      Double railTiltStartDegrees,
      Double railTiltMiddleDegrees,
      Double railTiltEndDegrees,
      double railTiltMiddleFraction
   ) {
      this.offsetX1 = offsetX1;
      this.offsetY1 = offsetY1;
      this.offsetZ1 = offsetZ1;
      this.offsetX2 = offsetX2;
      this.offsetY2 = offsetY2;
      this.offsetZ2 = offsetZ2;
      this.halfGauge = halfGauge > 0.0 ? halfGauge : 0.7175;
      this.pitch1Degrees = pitch1Degrees;
      this.pitch2Degrees = pitch2Degrees;
      this.roll1Degrees = roll1Degrees;
      this.roll2Degrees = roll2Degrees;
      boolean hasAllTilt = railTiltStartDegrees != null && railTiltMiddleDegrees != null && railTiltEndDegrees != null;
      this.railTiltStartDegrees = hasAllTilt ? railTiltStartDegrees : null;
      this.railTiltMiddleDegrees = hasAllTilt ? railTiltMiddleDegrees : null;
      this.railTiltEndDegrees = hasAllTilt ? railTiltEndDegrees : null;
      this.railTiltMiddleFraction = hasAllTilt ? railTiltMiddleFraction : 0.5;
   }

   public RailPose withRailTilt(Double startDegrees, Double middleDegrees, Double endDegrees, double middleFraction, double halfGauge) {
      return startDegrees != null && middleDegrees != null && endDegrees != null
         ? new RailPose(
            this.offsetX1,
            this.offsetY1,
            this.offsetZ1,
            this.offsetX2,
            this.offsetY2,
            this.offsetZ2,
            Double.isFinite(halfGauge) && halfGauge > 0.0 ? halfGauge : this.halfGauge,
            this.pitch1Degrees,
            this.pitch2Degrees,
            this.roll1Degrees,
            this.roll2Degrees,
            startDegrees,
            middleDegrees,
            endDegrees,
            Double.isFinite(middleFraction) ? middleFraction : 0.5
         )
         : new RailPose(
            this.offsetX1,
            this.offsetY1,
            this.offsetZ1,
            this.offsetX2,
            this.offsetY2,
            this.offsetZ2,
            this.halfGauge,
            this.pitch1Degrees,
            this.pitch2Degrees,
            this.roll1Degrees,
            this.roll2Degrees,
            null,
            null,
            null,
            0.5
         );
   }

   public boolean hasRailTilt() {
      return this.railTiltStartDegrees != null && this.railTiltMiddleDegrees != null && this.railTiltEndDegrees != null;
   }

   public boolean isRailTiltZero() {
      return this.hasRailTilt() && this.railTiltStartDegrees == 0.0 && this.railTiltMiddleDegrees == 0.0 && this.railTiltEndDegrees == 0.0;
   }

   public boolean isDefault() {
      return this.offsetX1 == 0.0
         && this.offsetY1 == 0.0
         && this.offsetZ1 == 0.0
         && this.offsetX2 == 0.0
         && this.offsetY2 == 0.0
         && this.offsetZ2 == 0.0
         && this.pitch1Degrees == 0.0
         && this.pitch2Degrees == 0.0
         && this.roll1Degrees == 0.0
         && this.roll2Degrees == 0.0
         && !this.hasRailTilt();
   }

   public boolean shouldPersist() {
      return !this.isDefault() || this.halfGauge != 0.7175;
   }

   public boolean affectsGeometry() {
      return !this.isDefault();
   }

   public boolean hasPitch() {
      return this.pitch1Degrees != 0.0 || this.pitch2Degrees != 0.0;
   }

   public boolean hasRoll() {
      return this.hasRailTilt() ? !this.isRailTiltZero() : this.roll1Degrees != 0.0 || this.roll2Degrees != 0.0;
   }

   public RailRollProfile toRollProfile() {
      return this.hasRailTilt()
         ? RailRollProfile.threePointDegrees(this.railTiltStartDegrees, this.railTiltMiddleDegrees, this.railTiltEndDegrees, this.railTiltMiddleFraction)
         : RailRollProfile.twoPointDegrees(this.roll1Degrees, this.roll2Degrees);
   }

   public String encode() {
      StringBuilder builder = new StringBuilder();
      builder.append(this.hasRailTilt() ? "v2" : "v1")
         .append(";")
         .append(this.offsetX1)
         .append(",")
         .append(this.offsetY1)
         .append(",")
         .append(this.offsetZ1)
         .append(",")
         .append(this.offsetX2)
         .append(",")
         .append(this.offsetY2)
         .append(",")
         .append(this.offsetZ2)
         .append(";")
         .append(this.halfGauge)
         .append(";")
         .append(this.pitch1Degrees)
         .append(",")
         .append(this.pitch2Degrees)
         .append(";")
         .append(this.roll1Degrees)
         .append(",")
         .append(this.roll2Degrees);
      if (this.hasRailTilt()) {
         builder.append(";")
            .append(this.railTiltStartDegrees)
            .append(",")
            .append(this.railTiltMiddleDegrees)
            .append(",")
            .append(this.railTiltEndDegrees)
            .append(",")
            .append(this.railTiltMiddleFraction);
      }

      return builder.toString();
   }

   public static RailPose decode(String raw) {
      if (raw == null) {
         return DEFAULT;
      } else {
         String text = raw.trim();
         if (text.isEmpty()) {
            return DEFAULT;
         } else {
            try {
               String[] sections = text.split(";");
               if (sections.length < 1) {
                  return DEFAULT;
               } else {
                  String version = sections[0].trim();
                  boolean version2 = "v2".equals(version);
                  if (("v1".equals(version) || version2) && sections.length - 1 >= (version2 ? 5 : 4)) {
                     double[] offsets = parseDoubles(sections[1], 6, "offsets");
                     double[] pitch = parseDoubles(sections[3], 2, "pitch");
                     double[] roll = parseDoubles(sections[4], 2, "roll");
                     double halfGauge = Double.parseDouble(sections[2].trim());
                     if (!version2) {
                        return new RailPose(
                           offsets[0], offsets[1], offsets[2], offsets[3], offsets[4], offsets[5], halfGauge, pitch[0], pitch[1], roll[0], roll[1]
                        );
                     } else {
                        double[] tilt = parseDoubles(sections[5], 4, "railTilt");

                        for (double value : tilt) {
                           if (!Double.isFinite(value)) {
                              return DEFAULT;
                           }
                        }

                        return new RailPose(
                           offsets[0],
                           offsets[1],
                           offsets[2],
                           offsets[3],
                           offsets[4],
                           offsets[5],
                           halfGauge,
                           pitch[0],
                           pitch[1],
                           roll[0],
                           roll[1],
                           tilt[0],
                           tilt[1],
                           tilt[2],
                           tilt[3]
                        );
                     }
                  } else {
                     return DEFAULT;
                  }
               }
            } catch (NumberFormatException var16) {
               return DEFAULT;
            }
         }
      }
   }

   private static double[] parseDoubles(String section, int expected, String what) {
      String[] parts = section.trim().split(",");
      if (parts.length != expected) {
         throw new NumberFormatException(what + ": expected " + expected + " values, got " + parts.length);
      } else {
         double[] result = new double[expected];

         for (int i = 0; i < expected; i++) {
            result[i] = Double.parseDouble(parts[i].trim());
         }

         return result;
      }
   }
}
