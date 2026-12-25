package org.justnoone.jme.passengers.sim;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which trains carry passengers and which arrivals count as an active service. No Minecraft or MTR classes in here. */
public final class ServiceRules {

   public enum TrainState {
      /** Between its first and its last stop: people ride, get on and get off. */
      IN_SERVICE("in service"),
      /** On its way from the siding to the first stop: empty, people get on at that stop. */
      LEAVING_DEPOT("out of service, going to its first stop"),
      /** Parked, or on its way back to the siding. */
      OUT_OF_SERVICE("out of service"),
      /** Running a route of a freight type. */
      FREIGHT("freight");

      public final String label;

      TrainState(String label) {
         this.label = label;
      }
   }

   private ServiceRules() {
   }

   /**
    * MTR's own route and platform ids are not enough: on the way out of a depot they name the last stops of the
    * timetable (the stop index is -1 there and MTR's lists wrap around), as if the train came from there.
    *
    * @param onRoute        whether the train has left its siding
    * @param routeId        the route MTR says the train is on, 0 for none
    * @param freight        whether that route is a freight one
    * @param stopIndex      the stop index of the piece of path under the train: -1 from the siding to the first stop
    * @param savedRailAhead the next platform or siding on the train's path, counting the one it is on; 0 if unknown
    * @param sidingId       the siding of the train
    */
   public static TrainState trainState(boolean onRoute, long routeId, boolean freight, int stopIndex, long savedRailAhead, long sidingId) {
      if (!onRoute) {
         return TrainState.OUT_OF_SERVICE;
      } else if (stopIndex < 0) {
         return TrainState.LEAVING_DEPOT;
      } else if (savedRailAhead != 0L && savedRailAhead == sidingId) {
         return TrainState.OUT_OF_SERVICE;
      } else if (routeId == 0L) {
         // Standing at its last stop MTR already gives no route: people still have to get off there.
         return savedRailAhead != 0L ? TrainState.IN_SERVICE : TrainState.OUT_OF_SERVICE;
      } else {
         return freight ? TrainState.FREIGHT : TrainState.IN_SERVICE;
      }
   }

   /**
    * The routes people can get on at a platform, from the routes of the trains coming to it. A route that ends here
    * takes nobody, but its train may go on as another route that starts here: MTR merges those two stops and only
    * announces the arriving route, so every route starting here counts then.
    *
    * @param stops the platforms of each passenger route, in order
    */
   public static Set<Long> boardableRoutes(long platformId, Set<Long> arriving, Map<Long, List<Long>> stops) {
      Set<Long> out = new HashSet<>();
      boolean trainEndsHere = false;

      for (Long routeId : arriving) {
         List<Long> platforms = stops.getOrDefault(routeId, Collections.emptyList());
         int first = platforms.indexOf(platformId);
         if (first >= 0) {
            if (first < platforms.size() - 1) {
               out.add(routeId);
            }

            trainEndsHere |= platforms.get(platforms.size() - 1) == platformId;
         }
      }

      if (trainEndsHere) {
         stops.forEach((routeId, platforms) -> {
            if (platforms.size() > 1 && platforms.get(0) == platformId) {
               out.add(routeId);
            }
         });
      }

      return out;
   }

   /** Whether a train arriving and leaving at these times is at the platform now or comes within the window. */
   public static boolean comesSoon(long arrival, long departure, long now, long windowMillis) {
      return Math.max(arrival, departure) >= now && arrival - now <= windowMillis;
   }
}
