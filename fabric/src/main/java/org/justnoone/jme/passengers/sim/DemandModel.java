package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.live.LiveData;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.passengers.util.PlatformServices;
import java.util.List;
import java.util.Map;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Station;
import org.mtr.mod.client.MinecraftClientData;

public final class DemandModel {
   private static final double LIVE_FULL_VEHICLE = 0.7;
   private static volatile double lastTimeDemand = 1.0;

   private DemandModel() {
   }

   public static boolean liveMode() {
      return CrowdConfig.get().serverCrowd && LiveData.active();
   }

   public static double stationWeight(Station var0) {
      CrowdConfig var1 = CrowdConfig.get();
      if (var0 == null) {
         return 1.0;
      } else {
         Double var2 = var1.stationWeights.get(var0.getName());
         if (var2 != null) {
            return Math.max(0.0, var2);
         } else {
            int var3 = 0;

            try {
               var3 = var0.getOneInterchangeRouteFromEachColor(false).size();
            } catch (RuntimeException var5) {
            }

            return 1.0 + 0.5 * (double)Math.max(0, var3 - 1);
         }
      }
   }

   public static double hourOf(long var0) {
      double var2 = (double)((var0 % 24000L + 24000L) % 24000L) / 1000.0 + 6.0;
      return var2 >= 24.0 ? var2 - 24.0 : var2;
   }

   private static double morning(double var0) {
      return Math.max(0.0, 1.0 - Math.abs(var0 - 8.0) / 2.5);
   }

   private static double evening(double var0) {
      return Math.max(0.0, 1.0 - Math.abs(var0 - 18.0) / 2.5);
   }

   private static double profile(Station var0, String var1, double var2) {
      if (var0 == null) {
         return var2;
      } else {
         Map var4 = CrowdConfig.get().stationProfiles.get(var0.getName());
         if (var4 == null) {
            return var2;
         } else {
            Double var5 = (Double)var4.get(var1);
            return var5 == null ? var2 : Math.max(0.0, var5);
         }
      }
   }

   public static double eventMultiplier(Station var0, long var1) {
      if (var0 == null) {
         return 1.0;
      } else {
         double var3 = hourOf(var1);
         double var5 = 1.0;

         for (Map var8 : CrowdConfig.get().events) {
            try {
               if (var0.getName().equals(String.valueOf(var8.get("station")))) {
                  double var9 = ((Number)var8.get("fromHour")).doubleValue();
                  double var11 = ((Number)var8.get("toHour")).doubleValue();
                  double var13 = ((Number)var8.get("multiplier")).doubleValue();
                  boolean var15 = var9 <= var11 ? var3 >= var9 && var3 < var11 : var3 >= var9 || var3 < var11;
                  if (var15) {
                     var5 *= Math.max(0.0, var13);
                  }
               }
            } catch (RuntimeException var16) {
            }
         }

         return var5;
      }
   }

   public static double destinationWeight(Station var0, long var1) {
      double var3 = stationWeight(var0);
      double var5 = profile(var0, "residential", var3);
      double var7 = profile(var0, "attraction", var3);
      double var9 = hourOf(var1);
      double var11 = morning(var9);
      double var13 = evening(var9);
      double var15 = var7 * var11 + var5 * var13 + (var3 + var7 + var5) / 3.0 * Math.max(0.0, 1.0 - var11 - var13);
      return Math.max(0.05, var15) * eventMultiplier(var0, var1);
   }

   public static double originWeight(Station var0, long var1) {
      double var3 = stationWeight(var0);
      double var5 = profile(var0, "residential", var3);
      double var7 = profile(var0, "attraction", var3);
      double var9 = hourOf(var1);
      double var11 = morning(var9);
      double var13 = evening(var9);
      double var15 = var5 * var11 + var7 * var13 + (var3 + var7 + var5) / 3.0 * Math.max(0.0, 1.0 - var11 - var13);
      return Math.max(0.05, var15) * eventMultiplier(var0, var1);
   }

   public static Station stationOf(Platform var0) {
      return var0 == null ? null : (Station)var0.area;
   }

   public static Station stationById(long var0) {
      MinecraftClientData var2 = MinecraftClientData.getInstance();
      return var2 == null ? null : (Station)var2.stationIdMap.get(var0);
   }

   public static double timeDemand(long var0) {
      double var2 = CrowdConfig.get().demandAt(var0);
      lastTimeDemand = var2;
      return var2;
   }

   public static int capacity(double var0) {
      return Math.max(1, (int)Math.round(var0 / CrowdConfig.get().areaPerPerson));
   }

   public static int occupancy(long var0, long var2, long var4, int var6, int var7, double var8) {
      if (liveMode()) {
         LiveData.Entry var19 = LiveData.get(var4);
         double var11 = var19 == null ? 0.0 : Math.min(1.0, (double)var19.load * lastTimeDemand);
         double var13 = 0.85 + 0.3 * Hash.unit(var0, var2, 1953L);
         double var15 = 0.85 + 0.3 * Hash.unit(var0, var2, var4, (long)var6, 204L);
         double var17 = (double)var7 * var11 * 0.7 * var13 * var15;
         return Math.max(0, Math.min(var7, (int)Math.round(var17)));
      } else {
         double var10 = 0.7 + 0.6 * Hash.unit(var0, var2, 1953L);
         double var12 = 0.8 + 0.4 * Hash.unit(var0, var2, var4, 205L);
         double var14 = 0.85 + 0.3 * Hash.unit(var0, var2, var4, (long)var6, 204L);
         double var16 = (double)var7 * Math.min(1.6, var8) * 0.4 * var10 * var12 * var14;
         return Math.max(0, Math.min(var7, (int)Math.round(var16)));
      }
   }

   public static long chooseDestination(long var0, long var2, List<Long> var4) {
      return chooseDestination(var0, var2, var4, 0L);
   }

   public static long chooseDestination(long var0, long var2, List<Long> var4, long var5) {
      if (var4 != null && !var4.isEmpty()) {
         MinecraftClientData var7 = MinecraftClientData.getInstance();
         double[] var8 = new double[var4.size()];
         double var9 = 0.0;
         boolean var11 = liveMode();

         for (int var12 = 0; var12 < var4.size(); var12++) {
            if (var11) {
               LiveData.Entry var13 = LiveData.get((Long)var4.get(var12));
               var8[var12] = var13 == null ? 0.02 : 0.02 + (double)var13.alightLevel;
            } else {
               Platform var16 = var7 == null ? null : (Platform)var7.platformIdMap.get(var4.get(var12));
               var8[var12] = destinationWeight(stationOf(var16), var5);
            }

            var9 += var8[var12];
         }

         double var15 = Hash.unit(var0, var2, 213L) * var9;

         for (int var14 = 0; var14 < var4.size(); var14++) {
            var15 -= var8[var14];
            if (var15 <= 0.0) {
               return (Long)var4.get(var14);
            }
         }

         return (Long)var4.get(var4.size() - 1);
      } else {
         return 0L;
      }
   }

   public static double boardSkipShare(long var0) {
      double var2 = CrowdConfig.get().boardSkipShare;
      if (liveMode()) {
         LiveData.Entry var4 = LiveData.get(var0);
         if (var4 != null) {
            return Math.max(var2, Math.min(0.9, (double)var4.left));
         }
      }

      return var2;
   }

   public static boolean transfersAt(long var0, long var2) {
      if (liveMode()) {
         LiveData.Entry var10 = LiveData.get(var2);
         return var10 != null && Hash.unit(var0, var2, 51L) < (double)var10.transfer;
      } else {
         MinecraftClientData var4 = MinecraftClientData.getInstance();
         Platform var5 = var4 == null ? null : (Platform)var4.platformIdMap.get(var2);
         Station var6 = stationOf(var5);
         int var7 = 0;
         if (var6 != null) {
            try {
               var7 = var6.getOneInterchangeRouteFromEachColor(false).size();
            } catch (RuntimeException var9) {
            }
         }

         return var7 >= 2 && Hash.unit(var0, var2, 51L) < CrowdConfig.get().transferShare;
      }
   }

   public static double alightRatio(Platform var0, long var1, long var3) {
      if (liveMode() && var0 != null) {
         LiveData.Entry var12 = LiveData.get(var0.getId());
         double var13 = var12 == null ? 0.0 : (double)var12.alight;
         var13 *= 0.85 + 0.3 * Hash.unit(var1, var3, var0.getId(), 2577L);
         return Math.max(0.0, Math.min(1.0, var13));
      } else {
         CrowdConfig var5 = CrowdConfig.get();
         Station var6 = stationOf(var0);
         double var7 = var5.defaultAlightRatio;
         if (var6 != null) {
            int var9 = 0;

            try {
               var9 = var6.getOneInterchangeRouteFromEachColor(false).size();
            } catch (RuntimeException var11) {
            }

            var7 += var5.interchangeAlightBonus * (double)Math.max(0, var9 - 1);
         }

         var7 *= 0.7 + 0.6 * Hash.unit(var1, var3, var0 == null ? 0L : var0.getId(), 2577L);
         return Math.max(0.0, Math.min(0.9, var7));
      }
   }

   public static double arrivalRatePerTick(Platform var0, long var1, long var3, int var5) {
      CrowdConfig var6 = CrowdConfig.get();
      MinecraftClientData var7 = MinecraftClientData.getInstance();
      if (MtrAccess.isArrivalOnly(var7, var0.getId()) || !PlatformServices.isActive(var7, var0.getId())) {
         return 0.0;
      } else if (liveMode()) {
         LiveData.Entry var21 = LiveData.get(var0.getId());
         if (var21 == null) {
            return 0.0;
         } else {
            double var9 = timeDemand(var3);
            double var11 = 0.5 + Hash.smoothNoise(var0.getId(), (double)var1 / 1200.0);
            double var13 = Math.max(0.3, Math.min(1.8, Math.sqrt((double)Math.max(1, var5) / (double)var6.referenceWaitingSpots)));
            double var22 = var6.platformWaitingBase / ((double)var6.defaultHeadwaySeconds / 120.0);
            return var22 / 1200.0 * (double)var21.level * var9 * var11 * var13;
         }
      } else {
         double var8 = originWeight(stationOf(var0), var3);
         double var10 = timeDemand(var3);
         double var12 = 0.5 + Hash.smoothNoise(var0.getId(), (double)var1 / 1200.0);
         MtrAccess.Service var14 = MtrAccess.service(var7, var0.getId());
         double var15 = 1.0 + var6.extraLineFactor * (double)Math.max(0, var14.lines - 1);
         double var17 = Math.max(0.3, Math.min(1.8, Math.sqrt((double)Math.max(1, var5) / (double)var6.referenceWaitingSpots)));
         double var19 = var6.platformWaitingBase / ((double)var6.defaultHeadwaySeconds / 120.0);
         return var19 / 1200.0 * var8 * var10 * var12 * var15 * var14.typeWeight * var17;
      }
   }

   public static int waitingTarget(Platform var0, long var1, long var3, long var5, int var7, long var8) {
      CrowdConfig var10 = CrowdConfig.get();
      double var11 = arrivalRatePerTick(var0, var1, var3, var7);
      if (var11 <= 0.0) {
         return 0;
      } else {
         double var13 = var5 < 0L ? (double)var8 / 2.0 : (double)Math.min(var5, var8);
         double var15 = var5 < 0L ? 1.0 : 1.0 + 0.6 * Math.max(0.0, Math.min(1.0, ((double)var5 / (double)var8 - var10.lateCrowdAfter) / var10.lateCrowdAfter));
         double var17 = var11 * var13 * var15;
         int var19 = Math.min(var10.platformWaitingMax, (int)Math.floor((double)var7 * var10.platformFillCap));
         return Math.max(0, Math.min(var19, (int)Math.round(var17)));
      }
   }

   public static String explain(Platform var0, long var1, long var3, int var5, long var6) {
      CrowdConfig var8 = CrowdConfig.get();
      MinecraftClientData var9 = MinecraftClientData.getInstance();
      MtrAccess.Service var10 = MtrAccess.service(var9, var0.getId());
      double var11 = Math.max(0.3, Math.min(1.8, Math.sqrt((double)Math.max(1, var5) / (double)var8.referenceWaitingSpots)));
      double var13 = arrivalRatePerTick(var0, var1, var3, var5);
      if (liveMode()) {
         LiveData.Entry var15 = LiveData.get(var0.getId());
         return String.format("%.1f/min", var13 * 1200.0)
            + " (live data: "
            + (
               var15 == null
                  ? "platform without passengers on the server"
                  : "crowd level x"
                     + String.format("%.2f", var15.level)
                     + ", vehicle load x"
                     + String.format("%.2f", var15.load)
                     + ", "
                     + Math.round(var15.alight * 100.0F)
                     + "% get off, "
                     + Math.round(var15.transfer * 100.0F)
                     + "% of them change lines, "
                     + Math.round(var15.left * 100.0F)
                     + "% left on the platform"
            )
            + ", size x"
            + String.format("%.2f", var11)
            + " for "
            + var5
            + " spots, hour x"
            + String.format("%.2f", timeDemand(var3))
            + ", figures received "
            + LiveData.ageMillis() / 1000L
            + " s ago), headway "
            + var6 / 20L
            + " s";
      } else {
         return String.format("%.1f/min", var13 * 1200.0)
            + " ("
            + var10.description
            + ", type x"
            + String.format("%.2f", var10.typeWeight)
            + ", size x"
            + String.format("%.2f", var11)
            + " for "
            + var5
            + " spots, station x"
            + String.format("%.2f", originWeight(stationOf(var0), var3))
            + ", hour x"
            + String.format("%.2f", timeDemand(var3))
            + "), headway "
            + var6 / 20L
            + " s"
            + (MtrAccess.isArrivalOnly(var9, var0.getId()) ? ", ARRIVAL ONLY" : "")
            + ", service "
            + PlatformServices.status(var9, var0.getId());
      }
   }
}
