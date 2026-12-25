package org.justnoone.jme.passengers.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.justnoone.jme.passengers.MagicPassengersClient;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import net.fabricmc.loader.api.FabricLoader;

public final class CrowdConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static CrowdConfig instance = new CrowdConfig();
   public static final int CURRENT_VERSION = 6;
   public int configVersion = 0;
   public boolean enabled = true;
   public boolean serverCrowd = true;
   public int simulationRadius = 224;
   public int detailRadius = 16;
   public int farSpawnDistance = 64;
   public int maxNpcs = 250;
   public int renderDistance = 96;
   public int pathsPerTick = 28;
   public double areaPerPerson = 0.7;
   public double platformWaitingBase = 12.0;
   public int platformWaitingMax = 24;
   public double defaultAlightRatio = 0.5;
   public double transferShare = 0.3;
   public double phoneShare = 0.45;
   public double elderlyShare = 0.12;
   public double touristShare = 0.18;
   public double youngShare = 0.2;
   /** MAGIC passengers: shares of the impatient and of the accessibility-conscious (commuters are the rest). */
   public double impatientShare = 0.08;
   public double accessibilityShare = 0.05;
   /** MAGIC passengers: chance that a passenger takes a slightly worse route than its best one. */
   public double mistakeChance = 0.05;
   /** MAGIC passengers: minutes a train takes from one stop to the next, for comparing routes. */
   public double minutesPerStop = 1.5;
   /** MAGIC passengers: minutes to walk between two platforms when changing trains. */
   public double transferWalkMinutes = 1.5;
   public double hurryFactor = 1.3;
   public double latecomerChance = 0.35;
   public Map<String, Map<String, Double>> stationProfiles = new LinkedHashMap<>();
   public List<Map<String, Object>> events = new ArrayList<>();
   public double lateCrowdAfter = 2.0;
   public List<String> benchBlocks = new ArrayList<>(
      java.util.Arrays.asList("mtr:bench*", "metropolis:bench*", "tjmetro:bench*", "*_bench", "hall_seat*", "*_seat", "*_seat_*", "*chair*")
   );
   /** MAGIC passengers: a block entity with one of these in its name marks the entrance it hangs over. */
   public List<String> entranceBlocks = new ArrayList<>(java.util.Arrays.asList("station_name_entrance"));
   public List<String> screenBlocks = new ArrayList<>(java.util.Arrays.asList("pids", "arrival_projector", "station_name_tall", "departure", "display_board", "time_display"));
   public List<String> thinObstacleBlocks = new ArrayList<>(
      java.util.Arrays.asList("*handrail*", "*railing*", "*bollard*", "*_pole", "*_pole_*", "traffic_cone*", "traffic_barrel*", "*delineator*", "traffic_sign_post*")
   );
   public double wanderShare = 0.35;
   public double wanderChance = 0.12;
   public double thinObstaclePenalty = 3.0;
   public List<String> stairsBlocks = new ArrayList<>(java.util.Arrays.asList("*_steps", "*_steps_*", "*stair*", "*_slope", "*_slope_*", "*_ramp", "*_ramp_*"));
   public boolean detectStairsByShape = true;
   public double footstepVolume = 0.12;
   public boolean avoidPlayers = true;
   public double boardSkipShare = 0.15;
   public int platformRefillSeconds = 120;
   public int defaultHeadwaySeconds = 240;
   /** MAGIC passengers: people only wait where a passenger train comes within this many minutes. */
   public int activeServiceMinutes = 30;
   public int referenceWaitingSpots = 60;
   public double platformFillCap = 0.6;
   public double extraLineFactor = 0.35;
   public Map<String, Double> routeTypeWeights = defaultRouteTypeWeights();
   public Map<String, Double> transportModeWeights = defaultTransportModeWeights();
   public List<String> freightRouteTypes = defaultFreightRouteTypes();
   public int initialFillFadeDistance = 24;
   public double interchangeAlightBonus = 0.12;
   public Map<String, Double> stationWeights = new LinkedHashMap<>();
   public Map<String, Double> hourlyCurve = defaultCurve();
   public double walkSpeed = 4.3;
   public double escalatorSpeed = 2.0;
   public double strollFactor = 0.55;
   public double carFactor = 0.75;
   public double liftShare = 0.15;
   public double escalatorShare = 0.7;
   public int liftWaitTimeoutSeconds = 25;
   public double liftCabinYOffset = 0.0;
   public double trackClearance = 1.4;
   public int maxGraphNodes = 60000;
   public int stationMargin = 44;
   public boolean respectGateDirection = false;
   public double softGroundPenalty = 2.0;
   public List<String> softGroundBlocks = defaultSoftGround();
   public boolean debugExchange = false;
   public boolean showNameTags = true;
   public String gateVisual = "gesture";
   public boolean journeys = true;
   public int journeyMaxTransfers = 2;
   public int journeySuspendMinutes = 20;
   public double entranceApproach = 4.0;
   public String namesUrl = "";
   public int skinFetchIntervalMs = 350;
   private transient double[] curveCache;

   private static Map<String, Double> defaultRouteTypeWeights() {
      LinkedHashMap var0 = new LinkedHashMap();
      var0.put("normal", 1.0);
      var0.put("light_rail", 0.6);
      var0.put("high_speed", 0.8);
      var0.put("metro", 1.1);
      var0.put("sbahn", 0.9);
      var0.put("tram", 0.5);
      var0.put("bus", 0.35);
      var0.put("trolleybus", 0.35);
      var0.put("freight", 0.0);
      return var0;
   }

   private static List<String> defaultFreightRouteTypes() {
      return new ArrayList<>(java.util.Arrays.asList("freight"));
   }

   public boolean isFreightRouteType(String var1) {
      if (var1 != null && this.freightRouteTypes != null) {
         String var2 = var1.toLowerCase(Locale.ROOT).trim();
         if (var2.startsWith("train_")) {
            var2 = var2.substring("train_".length());
         }

         return this.freightRouteTypes.contains(var2);
      } else {
         return false;
      }
   }

   private static Map<String, Double> defaultTransportModeWeights() {
      LinkedHashMap var0 = new LinkedHashMap();
      var0.put("train", 1.0);
      var0.put("boat", 0.4);
      var0.put("cable_car", 0.3);
      var0.put("airplane", 0.5);
      return var0;
   }

   public static CrowdConfig get() {
      return instance;
   }

   public static Path directory() {
      return FabricLoader.getInstance().getConfigDir().resolve("magic_passengers");
   }

   public static void load() {
      Path var0 = directory().resolve("config.json");

      try {
         Files.createDirectories(directory());
         boolean var1 = Files.exists(var0);
         if (var1) {
            try (BufferedReader var2 = Files.newBufferedReader(var0, StandardCharsets.UTF_8)) {
               CrowdConfig var3 = (CrowdConfig)GSON.fromJson(var2, CrowdConfig.class);
               if (var3 != null) {
                  instance = var3;
               }
            }
         }

         instance.migrate(var1);
         instance.sanitize();

         try (BufferedWriter var10 = Files.newBufferedWriter(var0, StandardCharsets.UTF_8)) {
            GSON.toJson(instance, var10);
         }
      } catch (IOException | RuntimeException var9) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not read config, using defaults", var9);
         instance = new CrowdConfig();
         instance.migrate(false);
         instance.sanitize();
      }
   }

   private void migrate(boolean var1) {
      if (!var1) {
         this.configVersion = CURRENT_VERSION;
      } else {
         if (this.configVersion < 2) {
            if (this.walkSpeed <= 1.3) {
               this.walkSpeed = 4.3;
            }

            if (this.escalatorSpeed <= 0.9) {
               this.escalatorSpeed = 2.0;
            }

            MagicPassengersClient.LOGGER
               .info("[MAGIC passengers] Config migrated to version {} (walkSpeed {}, escalatorSpeed {})", new Object[]{4, this.walkSpeed, this.escalatorSpeed});
         }

         if (this.configVersion < 3) {
            CrowdConfig var2 = new CrowdConfig();
            addMissing(this.benchBlocks, var2.benchBlocks);
            addMissing(this.screenBlocks, var2.screenBlocks);
         }

         if (this.configVersion < 4) {
            if (this.maxNpcs == 400) {
               this.maxNpcs = 700;
            }

            if (this.renderDistance == 128) {
               this.renderDistance = 176;
            }

            if (this.simulationRadius == 256) {
               this.simulationRadius = 352;
            }

            if (this.pathsPerTick == 16) {
               this.pathsPerTick = 28;
            }

            if (this.stationMargin == 40) {
               this.stationMargin = 44;
            }

            MagicPassengersClient.LOGGER
               .info(
                  "[MAGIC passengers] Config migrated to version {} (maxNpcs {}, renderDistance {}, simulationRadius {}, pathsPerTick {}, stationMargin {})",
                  new Object[]{4, this.maxNpcs, this.renderDistance, this.simulationRadius, this.pathsPerTick, this.stationMargin}
               );
         }

         if (this.configVersion < 5) {
            if (this.routeTypeWeights != null) {
               this.routeTypeWeights.putIfAbsent("trolleybus", 0.35);
               this.routeTypeWeights.putIfAbsent("freight", 0.0);
            }

            if (this.freightRouteTypes == null) {
               this.freightRouteTypes = defaultFreightRouteTypes();
            }

            MagicPassengersClient.LOGGER
               .info("[MAGIC passengers] Config migrated to version {} (added MAGIC route types trolleybus and freight; freight routes carry no passengers)", 5);
         }

         if (this.configVersion < 6) {
            // Lighter defaults. A number the player chose is kept.
            CrowdConfig fresh = new CrowdConfig();
            this.maxNpcs = this.maxNpcs == 700 ? fresh.maxNpcs : this.maxNpcs;
            this.renderDistance = this.renderDistance == 176 ? fresh.renderDistance : this.renderDistance;
            this.simulationRadius = this.simulationRadius == 352 ? fresh.simulationRadius : this.simulationRadius;
            this.platformWaitingMax = this.platformWaitingMax == 40 ? fresh.platformWaitingMax : this.platformWaitingMax;
            this.skinFetchIntervalMs = this.skinFetchIntervalMs == 1000 ? fresh.skinFetchIntervalMs : this.skinFetchIntervalMs;
         }

         this.configVersion = CURRENT_VERSION;
      }
   }

   private static void addMissing(List<String> var0, List<String> var1) {
      if (var0 != null) {
         for (String var3 : var1) {
            if (!var0.contains(var3)) {
               var0.add(var3);
            }
         }
      }
   }

   public double walkTick() {
      return this.walkSpeed / 20.0;
   }

   public double acceleration() {
      return this.walkTick() / 6.0;
   }

   public double deceleration() {
      return this.walkTick() / 3.0;
   }

   public double lookAhead() {
      return Math.max(1.15, Math.min(1.9, this.walkTick() * 7.0));
   }

   private void sanitize() {
      this.simulationRadius = clamp(this.simulationRadius, 32, 2000);
      this.detailRadius = clamp(this.detailRadius, 4, this.simulationRadius);
      this.farSpawnDistance = clamp(this.farSpawnDistance, 16, this.simulationRadius);
      this.maxNpcs = clamp(this.maxNpcs, 0, 1000);
      this.renderDistance = clamp(this.renderDistance, 16, this.simulationRadius + 16);
      this.pathsPerTick = clamp(this.pathsPerTick, 2, 500);
      this.areaPerPerson = Math.max(0.5, this.areaPerPerson);
      this.platformWaitingMax = clamp(this.platformWaitingMax, 0, 200);
      this.defaultAlightRatio = Math.min(1.0, Math.max(0.0, this.defaultAlightRatio));
      this.walkSpeed = Math.max(0.2, this.walkSpeed);
      this.escalatorSpeed = Math.max(0.2, this.escalatorSpeed);
      this.strollFactor = Math.min(1.0, Math.max(0.2, this.strollFactor));
      this.carFactor = Math.min(1.0, Math.max(0.2, this.carFactor));
      this.transferShare = Math.min(1.0, Math.max(0.0, this.transferShare));
      this.boardSkipShare = Math.min(0.9, Math.max(0.0, this.boardSkipShare));
      this.phoneShare = Math.min(1.0, Math.max(0.0, this.phoneShare));
      this.elderlyShare = Math.min(1.0, Math.max(0.0, this.elderlyShare));
      this.touristShare = Math.min(1.0 - this.elderlyShare, Math.max(0.0, this.touristShare));
      this.youngShare = Math.min(1.0 - this.elderlyShare - this.touristShare, Math.max(0.0, this.youngShare));
      this.hurryFactor = Math.min(1.6, Math.max(1.0, this.hurryFactor));
      this.latecomerChance = Math.min(1.0, Math.max(0.0, this.latecomerChance));
      this.lateCrowdAfter = Math.max(1.0, this.lateCrowdAfter);
      this.footstepVolume = Math.min(1.0, Math.max(0.0, this.footstepVolume));
      this.journeyMaxTransfers = clamp(this.journeyMaxTransfers, 0, 4);
      if (this.routeTypeWeights == null) {
         this.routeTypeWeights = defaultRouteTypeWeights();
      }

      if (this.transportModeWeights == null) {
         this.transportModeWeights = defaultTransportModeWeights();
      }

      if (this.stationWeights == null) {
         this.stationWeights = new LinkedHashMap<>();
      }

      for (Map var2 : Arrays.asList(this.routeTypeWeights, this.transportModeWeights, this.stationWeights)) {
         var2.values().removeIf(Objects::isNull);
      }

      this.journeySuspendMinutes = clamp(this.journeySuspendMinutes, 1, 240);
      this.entranceApproach = Math.min(12.0, Math.max(0.0, this.entranceApproach));
      if (this.stationProfiles == null) {
         this.stationProfiles = new LinkedHashMap<>();
      }

      if (this.events == null) {
         this.events = new ArrayList<>();
      }

      if (this.benchBlocks == null) {
         this.benchBlocks = new ArrayList<>();
      }

      if (this.entranceBlocks == null) {
         this.entranceBlocks = new ArrayList<>();
      }

      if (this.screenBlocks == null) {
         this.screenBlocks = new ArrayList<>();
      }

      if (this.stairsBlocks == null) {
         this.stairsBlocks = new ArrayList<>((new CrowdConfig()).stairsBlocks);
      }

      if (this.thinObstacleBlocks == null) {
         this.thinObstacleBlocks = new ArrayList<>((new CrowdConfig()).thinObstacleBlocks);
      }

      this.thinObstaclePenalty = Math.max(0.0, this.thinObstaclePenalty);
      this.wanderShare = Math.min(1.0, Math.max(0.0, this.wanderShare));
      this.wanderChance = Math.min(1.0, Math.max(0.0, this.wanderChance));
      this.platformRefillSeconds = clamp(this.platformRefillSeconds, 10, 900);
      this.defaultHeadwaySeconds = clamp(this.defaultHeadwaySeconds, 30, 3600);
      this.referenceWaitingSpots = clamp(this.referenceWaitingSpots, 5, 500);
      this.platformFillCap = Math.min(1.0, Math.max(0.05, this.platformFillCap));
      this.extraLineFactor = Math.max(0.0, this.extraLineFactor);
      if (this.routeTypeWeights == null || this.routeTypeWeights.isEmpty()) {
         this.routeTypeWeights = defaultRouteTypeWeights();
      }

      for (Entry var7 : defaultRouteTypeWeights().entrySet()) {
         this.routeTypeWeights.putIfAbsent((String)var7.getKey(), (Double)var7.getValue());
      }

      if (this.transportModeWeights == null || this.transportModeWeights.isEmpty()) {
         this.transportModeWeights = defaultTransportModeWeights();
      }

      if (this.freightRouteTypes == null) {
         this.freightRouteTypes = defaultFreightRouteTypes();
      }

      ArrayList var6 = new ArrayList();

      for (String var3 : this.freightRouteTypes) {
         if (var3 != null && !var3.trim().isEmpty()) {
            String var4 = var3.toLowerCase(Locale.ROOT).trim();
            if (var4.startsWith("train_")) {
               var4 = var4.substring("train_".length());
            }

            if (!var6.contains(var4)) {
               var6.add(var4);
            }
         }
      }

      this.freightRouteTypes = var6;
      this.initialFillFadeDistance = clamp(this.initialFillFadeDistance, 0, 256);
      this.liftShare = Math.min(1.0, Math.max(0.0, this.liftShare));
      this.escalatorShare = Math.min(1.0, Math.max(0.0, this.escalatorShare));
      this.liftWaitTimeoutSeconds = clamp(this.liftWaitTimeoutSeconds, 3, 300);
      this.trackClearance = Math.max(0.4, this.trackClearance);
      this.maxGraphNodes = clamp(this.maxGraphNodes, 1000, 500000);
      this.stationMargin = clamp(this.stationMargin, 8, 128);
      this.skinFetchIntervalMs = clamp(this.skinFetchIntervalMs, 100, 60000);
      if (this.stationWeights == null) {
         this.stationWeights = new LinkedHashMap<>();
      }

      if (this.softGroundBlocks == null) {
         this.softGroundBlocks = defaultSoftGround();
      }

      this.softGroundPenalty = Math.max(0.0, this.softGroundPenalty);
      if (this.hourlyCurve == null || this.hourlyCurve.isEmpty()) {
         this.hourlyCurve = defaultCurve();
      }

      if (this.gateVisual == null || !this.gateVisual.equals("gesture") && !this.gateVisual.equals("clientState")) {
         this.gateVisual = "gesture";
      }

      if (this.namesUrl == null) {
         this.namesUrl = "";
      }

      this.curveCache = null;
   }

   public boolean clientStateGates() {
      return "clientState".equals(this.gateVisual);
   }

   private static int clamp(int var0, int var1, int var2) {
      return Math.max(var1, Math.min(var2, var0));
   }

   private static List<String> defaultSoftGround() {
      return new ArrayList<>(
         java.util.Arrays.asList(
            "grass_block",
            "dirt",
            "coarse_dirt",
            "rooted_dirt",
            "podzol",
            "mycelium",
            "mud",
            "muddy_mangrove_roots",
            "gravel",
            "sand",
            "red_sand",
            "suspicious_sand",
            "suspicious_gravel",
            "farmland",
            "dirt_path",
            "moss_block",
            "snow",
            "snow_block",
            "powder_snow",
            "clay",
            "soul_sand",
            "soul_soil",
            "packed_mud"
         )
      );
   }

   private static Map<String, Double> defaultCurve() {
      LinkedHashMap var0 = new LinkedHashMap();
      var0.put("0", 0.15);
      var0.put("5", 0.3);
      var0.put("7", 1.8);
      var0.put("9", 1.0);
      var0.put("12", 1.1);
      var0.put("17", 1.8);
      var0.put("19", 1.0);
      var0.put("22", 0.4);
      return var0;
   }

   public double demandAt(long var1) {
      if (this.curveCache == null) {
         ArrayList<double[]> var3 = new ArrayList<>();

         for (Entry var5 : this.hourlyCurve.entrySet()) {
            try {
               double var6 = Double.parseDouble(((String)var5.getKey()).trim());
               if (var6 >= 0.0 && var6 < 24.0 && var5.getValue() != null) {
                  var3.add(new double[]{var6, Math.max(0.0, (Double)var5.getValue())});
               }
            } catch (NumberFormatException var16) {
            }
         }

         if (var3.isEmpty()) {
            var3.add(new double[]{0.0, 1.0});
         }

         var3.sort((var0, var1x) -> Double.compare(var0[0], var1x[0]));
         double[] var18 = new double[24];

         for (int var19 = 0; var19 < 24; var19++) {
            double[] var21 = (double[])var3.get(var3.size() - 1);
            double[] var7 = (double[])var3.get(0);
            double var8 = var21[0] - 24.0;
            double var10 = var7[0] + 24.0;

            for (double[] var13 : var3) {
               if (var13[0] <= (double)var19) {
                  var21 = var13;
                  var8 = var13[0];
               }
            }

            for (int var24 = var3.size() - 1; var24 >= 0; var24--) {
               if (((double[])var3.get(var24))[0] > (double)var19) {
                  var7 = (double[])var3.get(var24);
                  var10 = var7[0];
               }
            }

            double var25 = var10 - var8;
            double var14 = var25 <= 0.0 ? 0.0 : ((double)var19 - var8) / var25;
            var18[var19] = var21[1] + (var7[1] - var21[1]) * var14;
         }

         this.curveCache = var18;
      }

      double var17 = (double)((var1 % 24000L + 24000L) % 24000L) / 1000.0 + 6.0;
      if (var17 >= 24.0) {
         var17 -= 24.0;
      }

      int var20 = (int)Math.floor(var17) % 24;
      int var22 = (var20 + 1) % 24;
      double var23 = var17 - Math.floor(var17);
      return this.curveCache[var20] + (this.curveCache[var22] - this.curveCache[var20]) * var23;
   }

   public double stationWeight(String var1) {
      if (var1 == null) {
         return 1.0;
      } else {
         Double var2 = this.stationWeights.get(var1);
         return var2 == null ? 1.0 : Math.max(0.0, var2);
      }
   }
}
