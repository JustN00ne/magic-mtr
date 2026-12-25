package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.passengers.util.PlatformServices;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Station;
import org.mtr.mod.client.MinecraftClientData;

public final class NetworkPlanner {
   private static final double BOARD_COST = 3.0;
   private static final double TRANSFER_COST = 6.0;
   private static final int MAX_EXPANSIONS = 20000;
   private Map<Long, MtrAccess.RouteStops> network = Collections.emptyMap();
   private final Map<Long, List<long[]>> routesAt = new HashMap<>();
   private final Map<Long, Long> stationOfPlatform = new HashMap<>();
   private final Map<Long, List<Long>> platformsOfStation = new HashMap<>();
   private final Map<Long, Map<Long, Double>> reachCache = new HashMap<>();
   private final Map<Long, List<Journey.Leg>> planCache = new HashMap<>();
   private MinecraftClientData lastData;
   private int lastServices;
   private LongPredicate arrivalOnly = pid -> false;
   private final Map<Long, double[]> platformPositions = new HashMap<>();
   private final Map<Long, List<List<Journey.Leg>>> candidateCache = new HashMap<>();
   private static final LongPredicate NO_ROUTE = id -> false;

   public boolean ready() {
      return !this.network.isEmpty();
   }

   public int routeCount() {
      return this.network.size();
   }

   public int platformCount() {
      return this.routesAt.size();
   }

   public void refresh(MinecraftClientData data) {
      Map<Long, MtrAccess.RouteStops> fresh = MtrAccess.network(data);
      int services = PlatformServices.version();
      if (fresh != this.network || data != this.lastData || services != this.lastServices) {
         this.lastData = data;
         this.lastServices = services;
         this.loadTables(fresh, pid -> stationKeyOf(data, pid), pid -> MtrAccess.isArrivalOnly(data, pid), PlatformServices::mayRun);
         this.platformPositions.clear();
         for (Long pid : this.stationOfPlatform.keySet()) {
            Platform platform = data == null ? null : (Platform)data.platformIdMap.get(pid);
            if (platform != null) {
               try {
                  org.mtr.core.data.Position mid = platform.getMidPosition();
                  this.platformPositions.put(pid, new double[]{mid.getX(), mid.getY(), mid.getZ()});
               } catch (RuntimeException ignored) {
               }
            }
         }
      }
   }

   /** Whether people can get on a route at a platform. */
   interface Boarding {
      boolean allowed(long routeId, long platformId);
   }

   void loadTables(Map<Long, MtrAccess.RouteStops> fresh, LongUnaryOperator stationKey, LongPredicate arrivalOnly, NetworkPlanner.Boarding boarding) {
      this.network = fresh;
      this.arrivalOnly = arrivalOnly;
      this.routesAt.clear();
      this.stationOfPlatform.clear();
      this.platformsOfStation.clear();
      this.reachCache.clear();
      this.planCache.clear();
      this.candidateCache.clear();

      for (MtrAccess.RouteStops r : this.network.values()) {
         for (int i = 0; i < r.stops.size(); i++) {
            long pid = r.stops.get(i);
            if (boarding.allowed(r.id, pid)) {
               this.routesAt.computeIfAbsent(pid, k -> new ArrayList<>(2)).add(new long[]{r.id, (long)i});
            }

            if (!this.stationOfPlatform.containsKey(pid)) {
               long key = stationKey.applyAsLong(pid);
               this.stationOfPlatform.put(pid, key);
               this.platformsOfStation.computeIfAbsent(key, k -> new ArrayList<>(2)).add(pid);
            }
         }
      }
   }

   public static long stationKeyOf(MinecraftClientData data, long platformId) {
      Platform p = data == null ? null : (Platform)data.platformIdMap.get(platformId);
      Station s = p == null ? null : (Station)p.area;
      return s == null ? platformId : s.getId();
   }

   public long stationOf(long platformId) {
      Long key = this.stationOfPlatform.get(platformId);
      return key == null ? platformId : key;
   }

   public int indexOf(long routeId, long platformId) {
      MtrAccess.RouteStops r = this.network.get(routeId);
      return r == null ? -1 : r.stops.indexOf(platformId);
   }

   public List<Long> stopsOf(long routeId) {
      MtrAccess.RouteStops r = this.network.get(routeId);
      return r == null ? Collections.emptyList() : r.stops;
   }

   private static long stateKey(long platform, int legs) {
      return platform * 31L + (long)legs;
   }

   public List<Journey.Leg> plan(long origin, long destStation, long seed, int maxLegs) {
      long cacheKey = Hash.of(origin, destStation, seed & 3L, (long)maxLegs);
      List<Journey.Leg> cached = this.planCache.get(cacheKey);
      if (cached != null) {
         return cached.isEmpty() ? null : cached;
      } else {
         NetworkPlanner.Label goal = this.search(origin, destStation, seed & 3L, maxLegs, null, NO_ROUTE);
         List<Journey.Leg> legs = new ArrayList<>();

         for (NetworkPlanner.Label l = goal; l != null; l = l.parent) {
            if (l.via != null) {
               legs.add(l.via);
            }
         }

         Collections.reverse(legs);
         if (this.planCache.size() > 4096) {
            this.planCache.clear();
         }

         this.planCache.put(cacheKey, Collections.unmodifiableList(legs));
         return legs.isEmpty() ? null : legs;
      }
   }

   public Map<Long, Double> reachable(long origin, int maxLegs) {
      Map<Long, Double> cached = this.reachCache.get(origin);
      if (cached != null) {
         return cached;
      } else {
         Map<Long, Double> out = new HashMap<>();
         this.search(origin, 0L, 0L, maxLegs, out, NO_ROUTE);
         out.remove(this.stationOf(origin));
         Map<Long, Double> result = Collections.unmodifiableMap(out);
         if (this.reachCache.size() > 512) {
            this.reachCache.clear();
         }

         this.reachCache.put(origin, result);
         return result;
      }
   }

   private NetworkPlanner.Label search(long origin, long destStation, long seed, int maxLegs, Map<Long, Double> collect, LongPredicate skipRoute) {
      if (!this.network.isEmpty() && this.routesAt.containsKey(origin)) {
         PriorityQueue<NetworkPlanner.Label> open = new PriorityQueue<>(
            (a, b) -> a.cost != b.cost ? Double.compare(a.cost, b.cost) : Long.compare(a.tie, b.tie)
         );
         Map<Long, Double> best = new HashMap<>();
         // The cheapest cost queued so far for each state: dearer ways to it are not queued at all.
         Map<Long, Double> queued = new HashMap<>();
         open.add(new NetworkPlanner.Label(origin, 0, 0.0, 0L, null, null));
         int expansions = 0;

         while (!open.isEmpty() && expansions++ < 20000) {
            NetworkPlanner.Label cur = open.poll();
            long key = stateKey(cur.platform, cur.legs);
            Double known = best.get(key);
            if (known == null || !(known <= cur.cost)) {
               best.put(key, cur.cost);
               long station = this.stationOf(cur.platform);
               if (cur.legs > 0) {
                  if (collect != null) {
                     Double c = collect.get(station);
                     if (c == null || cur.cost < c) {
                        collect.put(station, cur.cost);
                     }
                  } else if (station == destStation) {
                     return cur;
                  }
               }

               if (cur.legs < maxLegs) {
                  List<long[]> here = this.routesAt.get(cur.platform);
                  if (here != null) {
                     for (long[] ri : here) {
                        MtrAccess.RouteStops r = this.network.get(ri[0]);
                        if (r != null && !skipRoute.test(r.id)) {
                           int from = (int)ri[1];

                           for (int j = from + 1; j < r.stops.size(); j++) {
                              long to = r.stops.get(j);
                              if (this.stationOf(to) != station) {
                                 double cost = cur.cost + 3.0 + (double)(j - from);
                                 long k2 = stateKey(to, cur.legs + 1);
                                 Double kb = best.get(k2);
                                 if ((kb == null || !(kb <= cost)) && queued.merge(k2, cost, Math::min) >= cost) {
                                    open.add(
                                       new NetworkPlanner.Label(
                                          to, cur.legs + 1, cost, Hash.of(seed, to, r.id, 486L), cur, new Journey.Leg(cur.platform, r.id, to)
                                       )
                                    );
                                 }
                              }
                           }
                        }
                     }
                  }
               }

               if (cur.legs > 0 && cur.legs < maxLegs) {
                  List<Long> mates = this.platformsOfStation.get(station);
                  if (mates != null) {
                     for (long q : mates) {
                        if (q != cur.platform && this.routesAt.containsKey(q) && !this.arrivalOnly.test(q)) {
                           double cost = cur.cost + 6.0;
                           long k2 = stateKey(q, cur.legs);
                           Double kb = best.get(k2);
                           if ((kb == null || !(kb <= cost)) && queued.merge(k2, cost, Math::min) >= cost) {
                              open.add(new NetworkPlanner.Label(q, cur.legs, cost, Hash.of(seed, q, 487L), cur, null));
                           }
                        }
                     }
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static List<Journey.Leg> legsOf(NetworkPlanner.Label goal) {
      List<Journey.Leg> legs = new ArrayList<>();
      for (NetworkPlanner.Label l = goal; l != null; l = l.parent) {
         if (l.via != null) {
            legs.add(l.via);
         }
      }
      Collections.reverse(legs);
      return legs;
   }

   /**
    * The different ways of going from the platform {@code origin} to the station {@code destStation} that a passenger
    * weighs (MAGIC passengers): the fastest one with at most 1, 2, ... {@code maxLegs} legs, and every line from
    * {@code origin} that goes there directly (a stopping train and an express are two options).
    *
    * @param skipRoute lines the passenger will not take (for example one it saw stop running)
    */
   public List<List<Journey.Leg>> candidates(long origin, long destStation, long seed, int maxLegs, LongPredicate skipRoute) {
      long cacheKey = Hash.of(origin, destStation, (long)maxLegs, 7731L);
      if (skipRoute == null) {
         List<List<Journey.Leg>> cached = this.candidateCache.get(cacheKey);
         if (cached != null) {
            return cached;
         }
      }
      LongPredicate skip = skipRoute == null ? NO_ROUTE : skipRoute;
      List<List<Journey.Leg>> out = new ArrayList<>();
      java.util.Set<String> seen = new java.util.HashSet<>();
      List<long[]> here = this.routesAt.get(origin);
      if (here != null) {
         for (long[] ri : here) {
            MtrAccess.RouteStops r = this.network.get(ri[0]);
            if (r == null || skip.test(r.id)) {
               continue;
            }
            for (int j = (int)ri[1] + 1; j < r.stops.size(); j++) {
               long to = r.stops.get(j);
               if (this.stationOf(to) == destStation) {
                  List<Journey.Leg> legs = new ArrayList<>(1);
                  legs.add(new Journey.Leg(origin, r.id, to));
                  if (seen.add(legs.toString())) {
                     out.add(Collections.unmodifiableList(legs));
                  }
                  break;
               }
            }
         }
      }
      for (int k = 1; k <= maxLegs; k++) {
         NetworkPlanner.Label goal = this.search(origin, destStation, seed & 3L, k, null, skip);
         if (goal != null) {
            List<Journey.Leg> legs = legsOf(goal);
            if (!legs.isEmpty() && seen.add(legs.toString())) {
               out.add(Collections.unmodifiableList(legs));
            }
         }
      }
      List<List<Journey.Leg>> result = Collections.unmodifiableList(out);
      if (skipRoute == null) {
         if (this.candidateCache.size() > 4096) {
            this.candidateCache.clear();
         }
         this.candidateCache.put(cacheKey, result);
      }
      return result;
   }

   /** Stops the leg passes (alighting stop included), or -1 if its line no longer serves its platforms in that order. */
   public int stopsOf(Journey.Leg leg) {
      MtrAccess.RouteStops r = this.network.get(leg.routeId);
      if (r == null) {
         return -1;
      }
      int from = r.stops.indexOf(leg.boardPlatform);
      int to = from < 0 ? -1 : r.stops.subList(from + 1, r.stops.size()).indexOf(leg.alightPlatform);
      return to < 0 ? -1 : to + 1;
   }

   /** Horizontal distance in blocks between a platform and a station's nearest platform, or 0 if unknown. */
   public double distance(long platformId, long station) {
      double[] a = this.platformPositions.get(platformId);
      List<Long> mates = this.platformsOfStation.get(station);
      if (a == null || mates == null) {
         return 0.0;
      }
      double best = Double.POSITIVE_INFINITY;
      for (long q : mates) {
         double[] b = this.platformPositions.get(q);
         if (b != null) {
            double dx = a[0] - b[0];
            double dz = a[2] - b[2];
            best = Math.min(best, Math.sqrt(dx * dx + dz * dz));
         }
      }
      return Double.isInfinite(best) ? 0.0 : best;
   }

   public long chooseDestination(long seed, long origin, long timeOfDay, int maxLegs) {
      Map<Long, Double> reach = this.reachable(origin, maxLegs);
      if (reach.isEmpty()) {
         return 0L;
      } else {
         List<Long> keys = new ArrayList<>(reach.keySet());
         Collections.sort(keys);
         double[] w = new double[keys.size()];
         double total = 0.0;

         for (int i = 0; i < keys.size(); i++) {
            long s = keys.get(i);
            double cost = reach.get(s);
            double weight = DemandModel.destinationWeight(DemandModel.stationById(s), timeOfDay) * (0.5 + 1.0 / (1.0 + cost / 15.0));
            // MAGIC passengers: most people stay near where they start (60% within 5 km, 30% within 15 km by default).
            weight *= Passengers.ranges().destinationFactor(Passengers.profile(seed).range, this.distance(origin, s));
            w[i] = Math.max(0.0, weight);
            total += w[i];
         }

         if (total <= 0.0) {
            return 0L;
         } else {
            double pick = Hash.unit(seed, origin, 56919L) * total;

            for (int i = 0; i < keys.size(); i++) {
               pick -= w[i];
               if (pick <= 0.0) {
                  return keys.get(i);
               }
            }

            return keys.get(keys.size() - 1);
         }
      }
   }

   private static final class Label {
      final long platform;
      final int legs;
      final double cost;
      final long tie;
      final NetworkPlanner.Label parent;
      final Journey.Leg via;

      Label(long platform, int legs, double cost, long tie, NetworkPlanner.Label parent, Journey.Leg via) {
         this.platform = platform;
         this.legs = legs;
         this.cost = cost;
         this.tie = tie;
         this.parent = parent;
         this.via = via;
      }
   }
}
