package org.justnoone.jme.passengers.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Journey {
   public final long seed;
   public final long originPlatform;
   public final long destStation;
   public final List<Journey.Leg> legs = new ArrayList<>();
   public int leg;
   public Journey.Phase phase = Journey.Phase.TO_PLATFORM;
   public long waitPlatform;
   public long vehicleId;
   public long departureIndex;
   public int car;
   public long suspendedTick = -1L;
   public int replans;
   public long companionSeed;

   public Journey(long seed, long originPlatform, long destStation, List<Journey.Leg> legs) {
      this.seed = seed;
      this.originPlatform = originPlatform;
      this.destStation = destStation;
      this.legs.addAll(legs);
   }

   public Journey.Leg current() {
      return this.leg >= 0 && this.leg < this.legs.size() ? this.legs.get(this.leg) : null;
   }

   public Journey.Leg next() {
      return this.leg + 1 < this.legs.size() ? this.legs.get(this.leg + 1) : null;
   }

   public boolean lastLeg() {
      return this.leg >= this.legs.size() - 1;
   }

   public boolean suspended() {
      return this.suspendedTick >= 0L;
   }

   public boolean floating() {
      return this.phase == Journey.Phase.ABOARD && this.vehicleId == 0L;
   }

   public void replan(List<Journey.Leg> fresh) {
      this.legs.clear();
      this.legs.addAll(fresh);
      this.leg = 0;
      this.replans++;
   }

   public List<Journey.Leg> remaining() {
      return this.leg < this.legs.size() ? Collections.unmodifiableList(this.legs.subList(this.leg, this.legs.size())) : Collections.emptyList();
   }

   public String describe() {
      StringBuilder sb = new StringBuilder();
      sb.append(this.phase).append(' ');
      switch (this.phase) {
         case TO_PLATFORM:
         case WAITING:
            sb.append("platform ").append(this.waitPlatform);
            break;
         case ABOARD:
            sb.append(
               this.vehicleId == 0L
                  ? "a train of route " + (this.current() == null ? "?" : this.current().routeId)
                  : "vehicle " + this.vehicleId + " car " + this.car
            );
      }

      sb.append(", leg ").append(this.leg + 1).append('/').append(this.legs.size()).append(" to station ").append(this.destStation);
      if (this.suspended()) {
         sb.append(" (suspended)");
      }

      return sb.toString();
   }

   public static final class Leg {
      public final long boardPlatform;
      public final long routeId;
      public final long alightPlatform;

      public Leg(long boardPlatform, long routeId, long alightPlatform) {
         this.boardPlatform = boardPlatform;
         this.routeId = routeId;
         this.alightPlatform = alightPlatform;
      }

      @Override
      public String toString() {
         return this.boardPlatform + " -(" + this.routeId + ")-> " + this.alightPlatform;
      }
   }

   public static enum Phase {
      TO_PLATFORM,
      WAITING,
      ABOARD,
      TO_EXIT,
      DONE;
   }
}
