package org.justnoone.jme.passengers.util;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.sim.ServiceRules;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.mtr.core.operation.ArrivalResponse;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.ArrivalsCacheClient;
import org.mtr.mod.packet.PacketFetchArrivals;

/**
 * Which platforms have passenger trains coming, from the arrivals the server also gives to MTR's PIDS. Only the
 * platforms of the stations around the player are asked for, in one request every {@link #REFRESH_MILLIS}.
 */
public final class PlatformServices {
   private static final long REFRESH_MILLIS = 20000L;
   private static final long MIN_REQUEST_GAP_MILLIS = 2000L;
   /** Passenger routes with a train coming that can be boarded, by platform. A platform without an answer yet has no entry. */
   private static final Map<Long, Set<Long>> RUNNING = new HashMap<>();
   private static final Set<Long> ASKED = new HashSet<>();
   private static long lastFullRequest;
   private static long lastRequest;
   private static int generation;
   private static int version;

   public enum Status {
      /** Routes or arrivals not received yet. */
      UNKNOWN,
      /** No passenger route stops here, or none has a train coming. */
      INACTIVE,
      ACTIVE
   }

   private PlatformServices() {
   }

   public static synchronized void reset() {
      RUNNING.clear();
      ASKED.clear();
      lastFullRequest = 0L;
      lastRequest = 0L;
      generation++;
      version++;
   }

   /** Changes whenever the routes running at some platform change. */
   public static synchronized int version() {
      return version;
   }

   public static synchronized Status status(MinecraftClientData data, long platformId) {
      if (!MtrAccess.routesKnown(data)) {
         return Status.UNKNOWN;
      } else if (!MtrAccess.hasPassengerRoute(data, platformId)) {
         return Status.INACTIVE;
      } else {
         Set<Long> routes = RUNNING.get(platformId);
         return routes == null ? Status.UNKNOWN : (routes.isEmpty() ? Status.INACTIVE : Status.ACTIVE);
      }
   }

   public static boolean isActive(MinecraftClientData data, long platformId) {
      return status(data, platformId) == Status.ACTIVE;
   }

   /** False only for a route known to have no train coming to that platform (far platforms are not asked for). */
   public static synchronized boolean mayRun(long routeId, long platformId) {
      Set<Long> routes = RUNNING.get(platformId);
      return routes == null || routes.contains(routeId);
   }

   /** Called on the client thread, about once a second. */
   public static void update(MinecraftClientData data, Collection<Long> platformIds) {
      long now = System.currentTimeMillis();
      LongAVLTreeSet request = new LongAVLTreeSet();
      int requestGeneration;
      synchronized (PlatformServices.class) {
         if (now - lastRequest < MIN_REQUEST_GAP_MILLIS) {
            return;
         }

         boolean all = now - lastFullRequest >= REFRESH_MILLIS;
         if (all) {
            ASKED.clear();
            if (RUNNING.keySet().retainAll(new HashSet<>(platformIds))) {
               version++;
            }
         }

         for (long platformId : platformIds) {
            if (MtrAccess.hasPassengerRoute(data, platformId) && ASKED.add(platformId)) {
               request.add(platformId);
            }
         }

         if (request.isEmpty()) {
            return;
         }

         if (all) {
            lastFullRequest = now;
         }

         lastRequest = now;
         requestGeneration = generation;
      }

      // The packet keeps the set: give it one of its own.
      InitClient.REGISTRY_CLIENT
         .sendPacketToServer(new PacketFetchArrivals(new LongAVLTreeSet(request), (time, arrivals) -> receive(data, request, requestGeneration, time, arrivals)));
   }

   private static void receive(MinecraftClientData data, LongAVLTreeSet request, int requestGeneration, long time, Collection<ArrivalResponse> arrivals) {
      long now = time > 0L ? time : System.currentTimeMillis() + ArrivalsCacheClient.INSTANCE.getMillisOffset();
      long window = 60000L * (long)Math.max(1, CrowdConfig.get().activeServiceMinutes);
      Map<Long, Set<Long>> running = new HashMap<>();

      for (ArrivalResponse arrival : arrivals) {
         if (ServiceRules.comesSoon(arrival.getArrival(), arrival.getDeparture(), now, window)
            && MtrAccess.isPassengerRoute(data, arrival.getRouteId())) {
            running.computeIfAbsent(arrival.getPlatformId(), k -> new HashSet<>()).add(arrival.getRouteId());
         }
      }

      Map<Long, List<Long>> stops = new HashMap<>();
      MtrAccess.network(data).forEach((routeId, route) -> stops.put(routeId, route.stops));
      synchronized (PlatformServices.class) {
         if (requestGeneration == generation) {
            for (long platformId : request) {
               Set<Long> routes = ServiceRules.boardableRoutes(platformId, running.getOrDefault(platformId, Collections.emptySet()), stops);
               if (!routes.equals(RUNNING.put(platformId, routes))) {
                  version++;
               }
            }
         }
      }
   }
}
