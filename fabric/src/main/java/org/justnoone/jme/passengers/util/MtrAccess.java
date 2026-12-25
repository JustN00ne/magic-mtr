package org.justnoone.jme.passengers.util;

import org.justnoone.jme.config.RouteTypeOverrideConfig;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.util.RouteTypeKeys;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.mtr.core.data.Platform;
import org.mtr.core.data.SimplifiedRoute;
import org.mtr.core.data.SimplifiedRoutePlatform;
import org.mtr.mod.client.MinecraftClientData;

/**
 * The routes this client knows. In play the server only sends MTR's simplified routes (id, colour and stops, without
 * hidden routes); the full routes exist in the dashboard's data only. The route type comes from MAGIC's own table.
 */
public final class MtrAccess {
   private static final long CHECK_MILLIS = 5000L;
   private static final long REBUILD_MILLIS = 60000L;
   private static final MtrAccess.Service UNKNOWN_SERVICE = new MtrAccess.Service(1, 1.0, "unknown service");
   private static final MtrAccess.Service NO_SERVICE = new MtrAccess.Service(0, 0.0, "no passenger route");
   private static final MtrAccess.Routes NO_ROUTES = new MtrAccess.Routes();
   private static MtrAccess.Routes current = NO_ROUTES;
   private static Object currentData;
   private static long checkedAt;
   private static long builtAt;

   private MtrAccess() {
   }

   public static synchronized void reset() {
      current = NO_ROUTES;
      currentData = null;
   }

   private static synchronized MtrAccess.Routes routes(MinecraftClientData data) {
      if (data == null) {
         return NO_ROUTES;
      } else {
         long now = System.currentTimeMillis();
         if (data != currentData || now - checkedAt >= CHECK_MILLIS) {
            MtrAccess.Routes fresh = new MtrAccess.Routes(data);
            // The planner starts over with every new object, so an unchanged network keeps the old one for a while
            // (not forever: the positions of platforms further away arrive as the player moves).
            if (data != currentData || now - builtAt >= REBUILD_MILLIS || !fresh.stops.equals(current.stops) || !fresh.colors.equals(current.colors)) {
               current = fresh;
               builtAt = now;
            }

            currentData = data;
            checkedAt = now;
         }

         return current;
      }
   }

   /** False until the server has sent the first routes. */
   public static boolean routesKnown(MinecraftClientData data) {
      return data != null && !data.simplifiedRoutes.isEmpty();
   }

   public static long lastPlatformId(MinecraftClientData data, long routeId) {
      List<Long> stops = routePlatformIds(data, routeId);
      return stops.isEmpty() ? 0L : stops.get(stops.size() - 1);
   }

   public static List<Long> routePlatformIds(MinecraftClientData data, long routeId) {
      return routes(data).stops.getOrDefault(routeId, Collections.emptyList());
   }

   /** Colours of the passenger routes at each platform. */
   public static Map<Long, Set<Long>> platformColors(MinecraftClientData data) {
      return routes(data).colors;
   }

   public static MtrAccess.Service service(MinecraftClientData data, long platformId) {
      return !routesKnown(data) ? UNKNOWN_SERVICE : routes(data).services.getOrDefault(platformId, NO_SERVICE);
   }

   public static boolean hasPassengerRoute(MinecraftClientData data, long platformId) {
      return routes(data).colors.containsKey(platformId);
   }

   /** A route shown to passengers: one the server sent (hidden routes are not) and not a freight one. */
   public static boolean isPassengerRoute(MinecraftClientData data, long routeId) {
      return routes(data).stops.containsKey(routeId) && !isFreightRoute(routeId);
   }

   public static boolean isFreightRoute(long routeId) {
      return routeId != 0L && CrowdConfig.get().isFreightRouteType(routeType(routeId));
   }

   public static Map<Long, MtrAccess.RouteStops> network(MinecraftClientData data) {
      return routes(data).network;
   }

   public static boolean isArrivalOnly(MinecraftClientData data, long platformId) {
      return Boolean.TRUE.equals(routes(data).arrivalOnly.get(platformId));
   }

   private static String routeType(long routeId) {
      String type = RouteTypeOverrideConfig.getRouteType(RouteTypeKeys.toRouteIdHex(routeId));
      if (type == null || type.isEmpty()) {
         return "normal";
      } else {
         return type.startsWith("train_") ? type.substring("train_".length()) : type;
      }
   }

   private static double weight(Map<String, Double> map, String key) {
      Double v = map == null ? null : map.get(key);
      return v == null ? 1.0 : Math.max(0.0, v);
   }

   private static final class Routes {
      final Map<Long, List<Long>> stops = new HashMap<>();
      final Map<Long, Set<Long>> colors = new HashMap<>();
      final Map<Long, Boolean> arrivalOnly = new HashMap<>();
      final Map<Long, MtrAccess.Service> services = new HashMap<>();
      final Map<Long, MtrAccess.RouteStops> network = new HashMap<>();

      Routes() {
      }

      Routes(MinecraftClientData data) {
         Map<Long, List<String>> types = new HashMap<>();

         for (SimplifiedRoute route : data.simplifiedRoutes) {
            long routeId = route.getId();
            long color = (long)route.getColor();
            List<Long> ids = new ArrayList<>();

            for (SimplifiedRoutePlatform stop : route.getPlatforms()) {
               if (stop.getPlatformId() != 0L) {
                  ids.add(stop.getPlatformId());
               }
            }

            this.stops.put(routeId, Collections.unmodifiableList(ids));
            if (!isFreightRoute(routeId)) {
               String type = routeType(routeId);
               List<Long> distinct = new ArrayList<>(ids.size());

               for (int i = 0; i < ids.size(); i++) {
                  Long platformId = ids.get(i);
                  this.colors.computeIfAbsent(platformId, k -> new HashSet<>()).add(color);
                  types.computeIfAbsent(platformId, k -> new ArrayList<>()).add(type);
                  this.arrivalOnly.merge(platformId, i == ids.size() - 1, Boolean::logicalAnd);
                  if (distinct.isEmpty() || !distinct.get(distinct.size() - 1).equals(platformId)) {
                     distinct.add(platformId);
                  }
               }

               if (distinct.size() >= 2) {
                  this.network.put(routeId, new MtrAccess.RouteStops(routeId, color, Collections.unmodifiableList(distinct)));
               }
            }
         }

         CrowdConfig cfg = CrowdConfig.get();
         types.forEach((platformId, list) -> {
            Platform platform = (Platform)data.platformIdMap.get(platformId.longValue());
            String mode = platform == null ? "train" : platform.getTransportMode().toString().toLowerCase(Locale.ROOT);
            double sum = 0.0;

            for (String type : list) {
               sum += weight(cfg.routeTypeWeights, type) * weight(cfg.transportModeWeights, mode);
            }

            int lines = this.colors.get(platformId).size();
            this.services
               .put(platformId, new MtrAccess.Service(lines, sum / (double)list.size(), lines + " line(s), " + String.join(", ", new LinkedHashSet<>(list)) + "/" + mode));
         });
      }
   }

   public static final class RouteStops {
      public final long id;
      public final long color;
      public final List<Long> stops;

      public RouteStops(long id, long color, List<Long> stops) {
         this.id = id;
         this.color = color;
         this.stops = stops;
      }
   }

   public static final class Service {
      public final int lines;
      public final double typeWeight;
      public final String description;

      Service(int lines, double typeWeight, String description) {
         this.lines = lines;
         this.typeWeight = typeWeight;
         this.description = description;
      }
   }
}
