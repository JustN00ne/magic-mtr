package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;

public final class JourneyRegistry {
   private final Map<Long, Journey> suspended = new HashMap<>();
   private final NetworkPlanner planner = new NetworkPlanner();
   private int closedVirtually;
   private int resumed;
   private int created;
   private int suspensions;

   public NetworkPlanner planner() {
      return this.planner;
   }

   public int size() {
      return this.suspended.size();
   }

   public Collection<Journey> suspendedView() {
      return Collections.unmodifiableCollection(this.suspended.values());
   }

   public void clear() {
      this.suspended.clear();
   }

   private static boolean enabled() {
      return CrowdConfig.get().journeys;
   }

   public Journey planFrom(long seed, long platformId, long timeOfDay, Journey companion) {
      if (enabled() && this.planner.ready()) {
         int maxLegs = CrowdConfig.get().journeyMaxTransfers + 1;
         long dest = companion != null ? companion.destStation : this.planner.chooseDestination(seed, platformId, timeOfDay, maxLegs);
         if (dest == 0L) {
            return null;
         } else {
            // MAGIC passengers: the passenger weighs the ways of getting there and takes the one that suits it best.
            List<Journey.Leg> legs = JourneyChooser.choose(this.planner, seed, platformId, dest, maxLegs, null);
            if (legs != null && !legs.isEmpty() && legs.get(0).boardPlatform == platformId) {
               Journey j = new Journey(seed, platformId, dest, legs);
               j.phase = Journey.Phase.TO_PLATFORM;
               j.waitPlatform = platformId;
               j.companionSeed = companion == null ? 0L : companion.seed;
               this.created++;
               return j;
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   public Journey planTowards(long seed, long platformId, long routeId, List<Long> ahead, long timeOfDay) {
      if (enabled() && this.planner.ready() && routeId != 0L && ahead != null && !ahead.isEmpty()) {
         long stop = DemandModel.chooseDestination(seed, routeId, ahead, timeOfDay);
         if (stop == 0L) {
            return null;
         } else {
            long dest = this.planner.stationOf(stop);
            int maxLegs = CrowdConfig.get().journeyMaxTransfers + 1;
            List<Journey.Leg> legs = this.planner.plan(platformId, dest, seed, maxLegs);
            if (legs == null
               || legs.isEmpty()
               || legs.get(0).boardPlatform != platformId
               || legs.get(0).routeId != routeId && !ahead.contains(legs.get(0).alightPlatform)) {
               legs = new ArrayList<>(1);
               legs.add(new Journey.Leg(platformId, routeId, stop));
            }

            Journey j = new Journey(seed, platformId, dest, legs);
            j.phase = Journey.Phase.TO_PLATFORM;
            j.waitPlatform = platformId;
            this.created++;
            return j;
         }
      } else {
         return null;
      }
   }

   public Journey adoptRider(Npc npc, long routeId) {
      if (enabled() && npc.destPlatform != 0L && routeId != 0L) {
         List<Journey.Leg> legs = new ArrayList<>(1);
         legs.add(new Journey.Leg(0L, routeId, npc.destPlatform));
         Journey j = new Journey(npc.seed, 0L, this.planner.stationOf(npc.destPlatform), legs);
         j.phase = Journey.Phase.ABOARD;
         this.created++;
         return j;
      } else {
         return null;
      }
   }

   public boolean suspend(Npc npc, long tick) {
      Journey j = npc.journey;
      if (j != null && enabled()) {
         boolean kept = this.suspendInternal(npc, j, tick);
         if (kept) {
            this.suspensions++;
         }

         return kept;
      } else {
         return false;
      }
   }

   private boolean suspendInternal(Npc npc, Journey j, long tick) {
      switch (npc.state) {
         case RIDING:
         case ALIGHT_TO_DOOR:
         case BOARD_TO_SPOT:
         case BOARD_STEP:
            if (npc.train == null) {
               return false;
            }

            j.phase = Journey.Phase.ABOARD;
            j.vehicleId = npc.train.vehicleId;
            j.departureIndex = npc.train.departureIndex;
            j.car = npc.car;
            break;
         case WAITING:
         case WALKING:
         case ENTERING:
         case LIFT_WAIT:
         case LIFT_ENTER:
         case LIFT_RIDE:
         case LIFT_EXIT:
         case ALIGHT_STEP:
            if (!npc.exiting && npc.state != Npc.State.ALIGHT_STEP) {
               if (npc.platformId == 0L) {
                  return false;
               }

               j.phase = Journey.Phase.WAITING;
               j.waitPlatform = npc.platformId;
            } else {
               if (j.lastLeg()) {
                  j.phase = Journey.Phase.DONE;
                  return false;
               }

               Journey.Leg leg = j.current();
               if (leg != null && leg.alightPlatform == npc.platformId) {
                  j.leg++;
                  Journey.Leg next = j.current();
                  j.waitPlatform = next == null ? 0L : next.boardPlatform;
               } else {
                  j.waitPlatform = npc.platformId;
               }

               j.phase = Journey.Phase.WAITING;
               if (j.waitPlatform == 0L || npc.platformId == 0L) {
                  return false;
               }
            }
            break;
         default:
            return false;
      }

      j.suspendedTick = tick;
      this.suspended.put(j.seed, j);
      return true;
   }

   public List<Journey> takeAboard(long vehicleId, long departureIndex, long routeId, long previousPlatform, long thisPlatform) {
      List<Journey> out = new ArrayList<>();
      if (this.suspended.isEmpty()) {
         return out;
      } else {
         int prevIdx = previousPlatform == 0L ? -1 : this.planner.indexOf(routeId, previousPlatform);
         int thisIdx = thisPlatform == 0L ? -1 : this.planner.indexOf(routeId, thisPlatform);
         Iterator<Journey> it = this.suspended.values().iterator();

         while (it.hasNext()) {
            Journey j = it.next();
            if (j.phase == Journey.Phase.ABOARD) {
               boolean take = false;
               if (j.vehicleId != 0L) {
                  take = j.vehicleId == vehicleId && j.departureIndex == departureIndex;
               } else {
                  Journey.Leg leg = j.current();
                  if (leg != null && leg.routeId == routeId && prevIdx >= 0 && thisIdx >= 0) {
                     int board = this.planner.indexOf(routeId, leg.boardPlatform);
                     int alight = this.planner.indexOf(routeId, leg.alightPlatform);
                     take = board >= 0 && alight >= 0 && board <= prevIdx && alight >= thisIdx;
                  }
               }

               if (take) {
                  it.remove();
                  j.vehicleId = vehicleId;
                  j.departureIndex = departureIndex;
                  out.add(j);
                  this.resumed++;
               }
            }
         }

         return out;
      }
   }

   public List<Journey> takeWaiting(long platformId, int max) {
      List<Journey> out = new ArrayList<>();
      if (this.suspended.isEmpty()) {
         return out;
      } else {
         Iterator<Journey> it = this.suspended.values().iterator();

         while (it.hasNext() && out.size() < max) {
            Journey j = it.next();
            if ((j.phase == Journey.Phase.WAITING || j.phase == Journey.Phase.TO_PLATFORM) && j.waitPlatform == platformId) {
               it.remove();
               out.add(j);
               this.resumed++;
            }
         }

         return out;
      }
   }

   public void giveBack(Journey j, long tick) {
      if (j.suspendedTick < 0L) {
         j.suspendedTick = tick;
      }

      this.suspended.put(j.seed, j);
   }

   public void tick(MinecraftClientData data, Map<Long, VehicleExtension> vehicles, long tick) {
      if (!this.suspended.isEmpty()) {
         CrowdConfig cfg = CrowdConfig.get();
         long timeout = 1200L * (long)Math.max(1, cfg.journeySuspendMinutes);
         long headway = 20L * (long)cfg.defaultHeadwaySeconds;
         Iterator<Journey> it = this.suspended.values().iterator();

         while (it.hasNext()) {
            Journey j = it.next();
            long age = tick - j.suspendedTick;
            if (age > timeout * 2L) {
               this.close(it, j);
            } else {
               switch (j.phase) {
                  case ABOARD:
                     if (j.vehicleId == 0L) {
                        if (age > timeout) {
                           this.close(it, j);
                        }
                     } else {
                        VehicleExtension v = vehicles.get(j.vehicleId);
                        if (v == null) {
                           if (age > timeout) {
                              this.close(it, j);
                           }
                        } else {
                           Journey.Leg leg = j.current();
                           long route = v.vehicleExtraData.getThisRouteId();
                           if (v.getDepartureIndex() != j.departureIndex || leg == null) {
                              this.close(it, j);
                           } else if (route != 0L && route != leg.routeId) {
                              this.close(it, j);
                           } else {
                              int thisIdx = this.planner.indexOf(leg.routeId, v.vehicleExtraData.getThisPlatformId());
                              int alight = this.planner.indexOf(leg.routeId, leg.alightPlatform);
                              if (thisIdx > alight && alight >= 0) {
                                 this.close(it, j);
                              }
                           }
                        }
                     }
                     break;
                  case WAITING:
                  case TO_PLATFORM:
                     if ((double)age > (double)headway * 1.5 && j.current() != null && !MtrAccessArrivalOnly(data, j.waitPlatform)) {
                        j.phase = Journey.Phase.ABOARD;
                        j.vehicleId = 0L;
                        j.departureIndex = 0L;
                     } else if (age > timeout) {
                        this.close(it, j);
                     }
                     break;
                  default:
                     this.close(it, j);
               }
            }
         }
      }
   }

   private static boolean MtrAccessArrivalOnly(MinecraftClientData data, long platformId) {
      return MtrAccess.isArrivalOnly(data, platformId);
   }

   private void close(Iterator<Journey> it, Journey j) {
      j.phase = Journey.Phase.DONE;
      it.remove();
      this.closedVirtually++;
   }

   public long oldest(long tick) {
      long oldest = 0L;

      for (Journey j : this.suspended.values()) {
         oldest = Math.max(oldest, tick - j.suspendedTick);
      }

      return oldest;
   }

   public String debugLine(long tick) {
      int aboard = 0;
      int floating = 0;
      int waiting = 0;

      for (Journey j : this.suspended.values()) {
         if (j.phase == Journey.Phase.ABOARD) {
            if (j.vehicleId == 0L) {
               floating++;
            } else {
               aboard++;
            }
         } else {
            waiting++;
         }
      }

      return "journeys: planner "
         + (this.planner.ready() ? this.planner.routeCount() + " routes, " + this.planner.platformCount() + " platforms" : "no route data")
         + "; suspended "
         + this.suspended.size()
         + " (aboard a known train "
         + aboard
         + ", aboard an unknown train "
         + floating
         + ", on a platform "
         + waiting
         + "), oldest "
         + this.oldest(tick) / 20L
         + " s; created "
         + this.created
         + ", suspended "
         + this.suspensions
         + ", resumed "
         + this.resumed
         + ", closed out of sight "
         + this.closedVirtually;
   }

   public static long companionSeed(long leaderSeed, int index) {
      return Hash.of(leaderSeed, (long)index, 192L);
   }
}
