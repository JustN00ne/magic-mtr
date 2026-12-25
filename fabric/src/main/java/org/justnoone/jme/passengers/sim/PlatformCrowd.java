package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.Entrance;
import org.justnoone.jme.passengers.nav.NavGraph;
import org.justnoone.jme.passengers.nav.NavNode;
import org.justnoone.jme.passengers.skin.SkinRepository;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.PlatformServices;
import org.justnoone.jme.passengers.util.Visibility;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.world.ClientWorld;
import org.mtr.core.data.Platform;
import org.mtr.mod.client.MinecraftClientData;

public final class PlatformCrowd {
   private static final int INITIAL_FILL_PER_TICK = 4;
   private static final int INITIAL_FILL_MAX_TICKS = 100;
   private static final int MIN_ARRIVAL_GAP = 12;
   private static final int THIN_MARGIN = 6;
   private static final int THIN_INTERVAL = 600;
   private static final double ENTRANCE_FADE_DISTANCE = 12.0;
   public final long platformId;
   private final StationCrowd station;
   private final List<Npc> waiting = new ArrayList<>();
   private long lastDepartureTick = -1L;
   private int spawnCounter;
   private int initialFillTicks;
   private boolean initialFillDone;
   private int nextArrivalIn;
   private int groupLeft;
   private NavNode groupSource;
   private Npc groupLeader;
   private long steppedBackFor;
   private long lastExchangeTick = -1L;
   private long lastThinTick = -1L;
   public int lastTarget;
   private final ArrayDeque<Long> departures = new ArrayDeque<>();
   public double lastRate;
   public long lastHeadwayTicks;

   PlatformCrowd(long var1, StationCrowd var3) {
      this.platformId = var1;
      this.station = var3;
   }

   public List<Npc> waiting() {
      return this.waiting;
   }

   public void trainDeparted(long var1) {
      if (this.lastDepartureTick < 0L || var1 - this.lastDepartureTick >= 200L) {
         this.lastDepartureTick = var1;
         this.departures.addLast(var1);

         while (this.departures.size() > 6) {
            this.departures.pollFirst();
         }
      }
   }

   long headwayTicks() {
      if (this.departures.size() < 2) {
         return 20L * (long)CrowdConfig.get().defaultHeadwaySeconds;
      } else {
         ArrayList var1 = new ArrayList();
         Long var2 = null;

         for (Long var4 : this.departures) {
            if (var2 != null) {
               var1.add(var4 - var2);
            }

            var2 = var4;
         }

         Collections.sort(var1);
         long var5 = (Long)var1.get(var1.size() / 2);
         return Math.max(600L, Math.min(72000L, var5));
      }
   }

   void tick(ClientWorld var1, CrowdManager var2, Platform var3) {
      this.waiting.removeIf(var0 -> var0.state == Npc.State.DONE || var0.train != null || var0.state == Npc.State.LEAVING);
      NavGraph var4 = this.station.graph();
      if (var4 != null && var3 != null) {
         PlatformServices.Status status = PlatformServices.status(MinecraftClientData.getInstance(), this.platformId);
         if (status == PlatformServices.Status.UNKNOWN) {
            // The first fill waits for the server's answer (a few seconds after the station loads).
            this.lastRate = 0.0;
            this.lastTarget = 0;
            return;
         }

         boolean inactive = status == PlatformServices.Status.INACTIVE;
         long var5 = this.lastDepartureTick < 0L ? -1L : var2.tick() - this.lastDepartureTick;
         int var7 = var4.platformWaits(this.platformId).size();
         long var8 = this.headwayTicks();
         this.lastHeadwayTicks = var8;
         this.lastRate = DemandModel.arrivalRatePerTick(var3, var1.getTime(), var1.getTimeOfDay(), var7);
         int var10 = DemandModel.waitingTarget(var3, var1.getTime(), var1.getTimeOfDay(), var5, var7, var8);
         int var11 = Math.max(var10, DemandModel.waitingTarget(var3, var1.getTime(), var1.getTimeOfDay(), -1L, var7, var8));
         this.lastTarget = var10;
         if (!inactive && var2.journeys().size() > 0 && var2.tick() % 5L == 0L) {
            for (Journey var13 : var2.journeys().takeWaiting(this.platformId, 2)) {
               if (!this.placeOnSpot(var1, var2, var4, var13)) {
                  var2.journeys().giveBack(var13, var2.tick());
               }
            }
         }

         if (!this.initialFillDone) {
            this.initialFillTicks++;
            int var18 = 0;

            while (this.waiting.size() < var10 && var18 < 4 && this.placeOnSpot(var1, var2, var4)) {
               var18++;
            }

            if (this.waiting.size() >= var10 || this.initialFillTicks > 100) {
               this.initialFillDone = true;
               this.nextArrivalIn = 12;
            }
         } else {
            if (inactive) {
               this.groupLeft = 0;
            }

            if (this.groupLeft > 0) {
               if (--this.nextArrivalIn <= 0) {
                  Npc var20 = this.groupLeader != null && this.groupLeader.state != Npc.State.DONE && this.waiting.contains(this.groupLeader)
                     ? this.groupLeader
                     : null;
                  if (this.spawnFrom(var1, var2, var4, this.groupSource, var20, 1.0) != null) {
                     this.groupLeft--;
                     this.nextArrivalIn = this.groupLeft > 0 ? 4 + Hash.nextInt(Hash.of(this.platformId, (long)this.spawnCounter, 97L), 6) : this.arrivalGap();
                  } else {
                     this.groupLeft = 0;
                     this.nextArrivalIn = this.arrivalGap();
                  }
               }
            } else if (this.waiting.size() < var10 && --this.nextArrivalIn <= 0) {
               NavNode var19 = this.pickSource(var1, var2, var4);
               Npc var23 = var19 == null ? null : this.spawnFrom(var1, var2, var4, var19, null, 1.0);
               if (var23 != null) {
                  long var14 = Hash.of(this.platformId, (long)this.spawnCounter, 98L);
                  double var16 = Hash.unit(var14);
                  this.groupLeft = var16 < 0.05 ? 2 : (var16 < 0.3 ? 1 : 0);
                  this.groupSource = var19;
                  this.groupLeader = var23;
                  this.nextArrivalIn = this.groupLeft > 0 ? 4 + Hash.nextInt(var14, 6) : this.arrivalGap();
               } else {
                  this.nextArrivalIn = 24;
               }
            }

            if (var10 == 0 && var11 == 0 && !this.waiting.isEmpty() && var2.tick() % 20L == 0L) {
               for (Npc var25 : this.waiting) {
                  if (var25.state == Npc.State.WAITING && (inactive || var25.journey == null) && Walker.leave(var25, var4)) {
                     this.waiting.remove(var25);
                     break;
                  }
               }
            } else if (this.waiting.size() > var10 + 6 && (this.lastThinTick < 0L || var2.tick() - this.lastThinTick >= 600L) && (var5 < 0L || var5 > var8)) {
               for (Npc var24 : this.waiting) {
                  if (var24.state == Npc.State.WAITING && var24.journey == null && Walker.leave(var24, var4)) {
                     this.waiting.remove(var24);
                     this.lastThinTick = var2.tick();
                     break;
                  }
               }
            }
         }
      }
   }

   private int arrivalGap() {
      double var1 = this.lastRate > 1.0E-9 ? 1.0 / this.lastRate : 20.0 * (double)CrowdConfig.get().defaultHeadwaySeconds;
      double var3 = Math.max(1.0E-6, Hash.unit(Hash.of(this.platformId, (long)this.spawnCounter, 99L)));
      double var5 = -Math.log(var3) * var1;
      return (int)Math.max(12.0, Math.min(var1 * 4.0, var5));
   }

   /** An entrance cell to come in from: near entrances of this platform more often than far ones. */
   private NavNode pickSource(ClientWorld var1, CrowdManager var2, NavGraph var3) {
      List<NavNode> edges = var3.platformWaits(this.platformId);
      if (edges.isEmpty()) {
         return null;
      }

      NavNode platform = edges.get(edges.size() / 2);
      for (int i = 0; i < 4; i++) {
         long seed = Hash.of(this.platformId, (long)this.spawnCounter, var2.tick(), 225L + i);
         Entrance entrance = Walker.pickEntrance(var3, platform, seed, null);
         if (entrance == null) {
            return null;
         }

         NavNode cell = NavGraph.pick(entrance.cells, seed);
         if (!var2.playerNear(cell.cx(), cell.surfaceY, cell.cz(), 2.0)) {
            if (var2.freeWindow() || canComeIn(var1, cell.cx(), cell.surfaceY, cell.cz())) {
               return cell;
            }

            double[] approach = this.approachPoint(var1, cell);
            if (approach != null && canComeIn(var1, approach[0], approach[1], approach[2])) {
               return cell;
            }
         }
      }

      return null;
   }

   /** Out of sight, or far enough from the player to fade in. */
   private static boolean canComeIn(ClientWorld world, double x, double y, double z) {
      return Visibility.fartherThan(x, y, z, ENTRANCE_FADE_DISTANCE) || Visibility.check(world, x, y, z) != Visibility.Result.VISIBLE;
   }

   private double[] approachPoint(ClientWorld var1, NavNode var2) {
      double var3 = CrowdConfig.get().entranceApproach;
      if (var3 <= 0.0) {
         return null;
      } else {
         // Straight out of the entrance; without one to look back at, away from the station.
         NavNode portal = var2.entrance == null || var2.entrance.portal == var2 ? null : var2.entrance.portal;
         double var5 = var2.cx() - (portal == null ? this.station.centerX : portal.cx());
         double var7 = var2.cz() - (portal == null ? this.station.centerZ : portal.cz());
         double var9 = Math.sqrt(var5 * var5 + var7 * var7);
         if (var9 < 1.0E-6) {
            return null;
         } else {
            var5 /= var9;
            var7 /= var9;
            double[] var11 = null;
            double var12 = var2.surfaceY;

            for (double var14 = 1.0; var14 <= var3; var14++) {
               double var16 = var2.cx() + var5 * var14;
               double var18 = var2.cz() + var7 * var14;
               double var20 = Walker.surfaceAt(var1, var16, var12, var18);
               if (Double.isNaN(var20) || Math.abs(var20 - var12) > 1.1) {
                  break;
               }

               var12 = var20;
               var11 = new double[]{var16, var20, var18};
            }

            return var11;
         }
      }
   }

   private static List<NavNode> wayIn(NavGraph graph, NavNode from, NavNode to, boolean avoidLifts, long seed) {
      return from.entrance == null
         ? graph.findPathTo(from, to, avoidLifts, 30000, seed)
         : graph.pathIn(from, from.entrance, to, avoidLifts, seed);
   }

   Npc spawnFrom(ClientWorld var1, CrowdManager var2, NavGraph var3, NavNode var4, Npc var5, double var6) {
      List var8 = var3.platformWaits(this.platformId);
      if (var8.isEmpty()) {
         return null;
      } else {
         long var9 = var5 != null && var5.journey != null
            ? JourneyRegistry.companionSeed(var5.seed, this.spawnCounter++)
            : Hash.of(this.platformId, var1.getTime() / 1200L, (long)(this.spawnCounter++), 176L);
         boolean var11 = var2.freeWindow();
         double[] var12 = this.approachPoint(var1, var4);
         boolean var13 = var12 != null && (var11 || canComeIn(var1, var12[0], var12[1], var12[2]));
         boolean var14 = var11 || canComeIn(var1, var4.cx(), var4.surfaceY, var4.cz());
         if (!var13 && !var14) {
            return null;
         } else {
            Npc var15 = new Npc(var9);
            NavNode var16 = null;
            if (var5 != null && var5.target != null) {
               var16 = this.nearestFreeSpot(var8, var5.target.cx(), var5.target.surfaceY, var5.target.cz(), 2.5, null);
            }

            if (var16 == null && Hash.unit(var9, 78L) < var15.benchAffinity()) {
               var16 = this.pickFreeBench(var8, var9);
            }

            if (var16 == null) {
               var16 = this.pickSpotNear(var8, var4, var9);
            }

            if (var16 == null) {
               SkinRepository.get().release(var15.name);
               return null;
            } else if (!var2.requestSlot(var1, var4.cx(), var4.surfaceY, var4.cz())) {
               SkinRepository.get().release(var15.name);
               return null;
            } else {
               NavNode var17 = var16;
               var15.station = this.station;
               var15.platformId = this.platformId;
               var15.node = var4;
               var15.teleport(var4.cx(), var4.surfaceY, var4.cz());
               var15.avoidLifts = !var15.prefersLift;
               List var18 = wayIn(var3, var4, var17, var15.avoidLifts, var15.seed);
               if (var18 == null && !var15.avoidLifts) {
                  var15.avoidLifts = true;
                  var18 = wayIn(var3, var4, var17, true, var15.seed);
               }

               if (var18 == null) {
                  SkinRepository.get().release(var15.name);
                  return null;
               } else {
                  var15.path = var18;
                  var15.pathIndex = 0;
                  var15.target = var16;
                  var15.leader = var5;
                  var15.paceFactor = var6;
                  var15.journey = var2.journeys().planFrom(var9, this.platformId, var1.getTimeOfDay(), var5 == null ? null : var5.journey);
                  Visibility.Result var19;
                  if (var13) {
                     var15.teleport(var12[0], var12[1], var12[2]);
                     var15.segFromX = var12[0];
                     var15.segFromY = var12[1];
                     var15.segFromZ = var12[2];
                     var15.segToX = var4.cx();
                     var15.segToY = var4.surfaceY;
                     var15.segToZ = var4.cz();
                     var15.segProgress = 0.0;
                     var15.setState(Npc.State.ENTERING);
                     var19 = var11 ? Visibility.Result.HIDDEN : Visibility.check(var1, var12[0], var12[1], var12[2]);
                  } else {
                     var15.setState(Npc.State.WALKING);
                     var19 = var11 ? Visibility.Result.HIDDEN : Visibility.check(var1, var4.cx(), var4.surfaceY, var4.cz());
                  }

                  var15.alpha = var15.prevAlpha = var19 == Visibility.Result.HIDDEN ? 1.0F : 0.0F;
                  this.waiting.add(var15);
                  var2.add(var15);
                  return var15;
               }
            }
         }
      }
   }

   private NavNode pickFreeBench(List<NavNode> var1, long var2) {
      ArrayList var4 = new ArrayList();

      for (NavNode var6 : var1) {
         if (var6.bench && !this.isTaken(var6)) {
            var4.add(var6);
         }
      }

      return var4.isEmpty() ? null : (NavNode)var4.get(Hash.nextInt(Hash.of(var2, 79L), var4.size()));
   }

   private NavNode pickSpotNear(List<NavNode> var1, NavNode var2, long var3) {
      NavNode var5 = null;
      double var6 = Double.MAX_VALUE;
      int var8 = Hash.nextInt(Hash.of(var3, 87L), var1.size());
      int var9 = coprimeStride(var1.size());
      int var10 = 0;

      for (int var11 = 0; var11 < var1.size() && var10 < 5; var11++) {
         NavNode var12 = (NavNode)var1.get((int)(((long)var8 + (long)var11 * (long)var9) % (long)var1.size()));
         if (!var12.bench && !this.isTaken(var12)) {
            var10++;
            double var13 = Math.sqrt(var12.horizontalDistanceSq(var2.cx(), var2.cz())) + Hash.unit(var3, var12.key, 86L) * 8.0;
            if (var13 < var6) {
               var6 = var13;
               var5 = var12;
            }
         }
      }

      return var5 != null ? var5 : this.pickFreeSpot(var1, var3);
   }

   void spawnLatecomer(ClientWorld var1, CrowdManager var2, NavGraph var3, List<NavNode> var4, long var5, List<Long> var7) {
      NavNode var8 = this.pickSource(var1, var2, var3);
      if (var8 != null && !var4.isEmpty()) {
         Npc var9 = this.spawnFrom(var1, var2, var3, var8, null, Math.max(CrowdConfig.get().hurryFactor, 1.45));
         if (var9 != null) {
            Journey var10 = var2.journeys().planTowards(var9.seed, this.platformId, var5, var7, var1.getTimeOfDay());
            if (var10 != null) {
               var9.journey = var10;
            }

            var9.phoneTicks = 0;
            var9.hurrying = true;
            NavNode var11 = (NavNode)var4.get(Hash.nextInt(Hash.of(var9.seed, 27L), var4.size()));
            NavNode var12 = this.nearestFreeSpot(var3.platformWaits(this.platformId), var11.cx(), var11.surfaceY, var11.cz(), 4.0, var4);
            if (var12 != null) {
               var9.target = var12;
               var9.path = null;
            }
         }
      }
   }

   void exchangeHappened(long var1) {
      this.lastExchangeTick = var1;
   }

   Npc takeLateBoarder(List<NavNode> var1, double var2, long var4, boolean var6, long var7, List<Long> var9) {
      for (Npc var11 : this.waiting) {
         if (canBoard(var11)
            && var11.unreachableStop != var4
            && (var11.hurrying || !var6 && var11.stateTicks <= 100)
            && goesMyWay(var11, var7, var9)
            && (var11.hurrying || !(Hash.unit(skipSeed(var11), var4, 59L) < DemandModel.boardSkipShare(this.platformId)))) {
            for (NavNode var13 : var1) {
               if (Math.abs(var11.y - var13.surfaceY) <= 1.2 && var13.horizontalDistanceSq(var11.x, var11.z) <= var2 * var2) {
                  this.waiting.remove(var11);
                  return var11;
               }
            }
         }
      }

      return null;
   }

   void stepBackFromEdge(long var1, NavGraph var3) {
      if (this.steppedBackFor != var1) {
         this.steppedBackFor = var1;
         List<NavNode> var4 = var3.platformWaits(this.platformId);

         for (Npc var6 : this.waiting) {
            if (var6.state == Npc.State.WAITING && var6.node != null && var6.node.distToTrack == 0 && !var6.sitting) {
               NavNode var7 = null;
               double var8 = 9.0;

               for (NavNode var11 : var4) {
                  if (var11.distToTrack >= 1 && !(Math.abs(var11.surfaceY - var6.y) > 1.2) && !this.isTaken(var11)) {
                     double var12 = var11.horizontalDistanceSq(var6.x, var6.z);
                     if (var12 < var8) {
                        var8 = var12;
                        var7 = var11;
                     }
                  }
               }

               if (var7 != null) {
                  var6.target = var7;
                  var6.path = null;
                  var6.avoidLifts = true;
                  var6.paceFactor = CrowdConfig.get().strollFactor;
                  var6.setState(Npc.State.WALKING);
               }
            }
         }
      }
   }

   private boolean placeOnSpot(ClientWorld var1, CrowdManager var2, NavGraph var3) {
      return this.placeOnSpot(var1, var2, var3, null);
   }

   private boolean placeOnSpot(ClientWorld var1, CrowdManager var2, NavGraph var3, Journey var4) {
      List var5 = var3.platformWaits(this.platformId);
      if (var5.isEmpty()) {
         return false;
      } else {
         boolean var6 = var2.freeWindow();
         double var7 = (double)CrowdConfig.get().initialFillFadeDistance;
         long var9 = var4 != null ? var4.seed : Hash.of(this.platformId, var1.getTime() / 1200L, (long)this.spawnCounter, 177L);
         int var11 = Hash.nextInt(Hash.of(var9, 88L), var5.size());
         int var12 = coprimeStride(var5.size());
         int var13 = 0;

         NavNode var14;
         boolean var15;
         while (true) {
            if (var13 >= var5.size()) {
               return false;
            }

            var14 = (NavNode)var5.get((int)(((long)var11 + (long)var13 * (long)var12) % (long)var5.size()));
            if (!this.isTaken(var14) && !var2.playerNear(var14.cx(), var14.surfaceY, var14.cz(), 1.5)) {
               Visibility.Result var16 = var6 ? Visibility.Result.HIDDEN : Visibility.check(var1, var14.cx(), var14.surfaceY, var14.cz());
               var15 = var16 == Visibility.Result.FAR;
               if (var16 != Visibility.Result.VISIBLE) {
                  break;
               }

               if (Visibility.fartherThan(var14.cx(), var14.surfaceY, var14.cz(), var7)) {
                  var15 = true;
                  break;
               }
            }

            var13++;
         }

         if (!var2.requestSlot(var1, var14.cx(), var14.surfaceY, var14.cz())) {
            return false;
         } else {
            if (var4 == null) {
               this.spawnCounter++;
            }

            Npc var19 = new Npc(var9);
            if (!var14.bench && Hash.unit(var9, 78L) < var19.benchAffinity()) {
               NavNode var17 = this.pickFreeBench(var5, var9);
               if (var17 != null
                  && (
                     var6
                        || Visibility.check(var1, var17.cx(), var17.surfaceY, var17.cz()) != Visibility.Result.VISIBLE
                        || Visibility.fartherThan(var17.cx(), var17.surfaceY, var17.cz(), var7)
                  )) {
                  Visibility.Result var18 = var6 ? Visibility.Result.HIDDEN : Visibility.check(var1, var17.cx(), var17.surfaceY, var17.cz());
                  var15 = var15 || var18 != Visibility.Result.HIDDEN;
                  var14 = var17;
               }
            }

            if (var4 != null) {
               var19.journey = var4;
               var4.phase = Journey.Phase.WAITING;
               var4.waitPlatform = this.platformId;
               var4.suspendedTick = -1L;
            } else {
               var19.journey = var2.journeys().planFrom(var9, this.platformId, var1.getTimeOfDay(), null);
            }

            var19.station = this.station;
            var19.platformId = this.platformId;
            var19.node = var14;
            var19.target = var14;
            var19.teleport(var14.cx(), var14.surfaceY, var14.cz());
            var19.yaw = var19.prevYaw = (float)(Hash.unit(var9, 89L) * 360.0 - 180.0);
            var19.avoidLifts = true;
            var19.setState(Npc.State.WAITING);
            var19.sitting = var14.bench;
            var19.alpha = var19.prevAlpha = var15 ? 0.0F : 1.0F;
            this.waiting.add(var19);
            var2.add(var19);
            return true;
         }
      }
   }

   void adopt(Npc var1, NavNode var2) {
      var1.platformId = this.platformId;
      var1.target = var2;
      var1.train = null;
      var1.exiting = false;
      if (!this.waiting.contains(var1)) {
         this.waiting.add(var1);
      }
   }

   NavNode wanderSpot(Npc var1, NavGraph var2, long var3) {
      List<NavNode> var5 = var2.platformWaits(this.platformId);
      ArrayList var6 = new ArrayList();

      for (NavNode var8 : var5) {
         if (var8 != var1.node && !var8.bench && var8.distToTrack >= 1 && !(Math.abs(var8.surfaceY - var1.y) > 0.6) && !this.isTaken(var8)) {
            double var9 = var8.horizontalDistanceSq(var1.x, var1.z);
            if (var9 >= 4.0 && var9 <= 36.0) {
               var6.add(var8);
            }
         }
      }

      return var6.isEmpty() ? null : (NavNode)var6.get(Hash.nextInt(Hash.of(var3, 58L), var6.size()));
   }

   private boolean isTaken(NavNode var1) {
      for (Npc var3 : this.waiting) {
         if (var3.target == var1 || var3.node == var1 && var3.state == Npc.State.WAITING) {
            return true;
         }
      }

      return false;
   }

   NavNode pickFreeSpot(List<NavNode> var1, long var2) {
      return this.pickFreeSpot(var1, var2, null);
   }

   NavNode pickFreeSpot(List<NavNode> var1, long var2, List<NavNode> var4) {
      if (var1.isEmpty()) {
         return null;
      } else {
         int var5 = Hash.nextInt(Hash.of(var2, 87L), var1.size());
         int var6 = coprimeStride(var1.size());

         for (int var7 = 0; var7 < var1.size(); var7++) {
            NavNode var8 = (NavNode)var1.get((int)(((long)var5 + (long)var7 * (long)var6) % (long)var1.size()));
            if ((var4 == null || !var4.contains(var8)) && !this.isTaken(var8)) {
               return var8;
            }
         }

         return null;
      }
   }

   private static int coprimeStride(int var0) {
      if (var0 <= 2) {
         return 1;
      } else {
         int var1 = Math.max(2, var0 / 3);

         while (gcd(var1, var0) != 1) {
            var1++;
         }

         return var1;
      }
   }

   private static int gcd(int var0, int var1) {
      while (var1 != 0) {
         int var2 = var0 % var1;
         var0 = var1;
         var1 = var2;
      }

      return var0;
   }

   NavNode nearestFreeSpot(List<NavNode> var1, double var2, double var4, double var6, double var8, List<NavNode> var10) {
      NavNode var11 = null;
      double var12 = var8 * var8;

      for (NavNode var15 : var1) {
         if (!(Math.abs(var15.surfaceY - var4) > 1.2) && (var10 == null || !var10.contains(var15))) {
            double var16 = var15.horizontalDistanceSq(var2, var6);
            if (var16 < var12 && !this.isTaken(var15)) {
               var12 = var16;
               var11 = var15;
            }
         }
      }

      return var11;
   }

   void makeRoom(List<NavNode> var1, NavGraph var2, long var3) {
      List<NavNode> var5 = var2.platformWaits(this.platformId);

      for (Npc var7 : this.waiting) {
         if (var7.state == Npc.State.WAITING && var7.node != null) {
            boolean var8 = false;

            for (NavNode var10 : var1) {
               if (var10 == var7.node || var10.horizontalDistanceSq(var7.x, var7.z) < 0.6400000000000001) {
                  var8 = true;
                  break;
               }
            }

            if (var8) {
               NavNode var11 = this.nearestFreeSpot(var5, var7.x, var7.y, var7.z, 4.0, var1);
               if (var11 != null && var11 != var7.node) {
                  var7.target = var11;
                  var7.path = null;
                  var7.avoidLifts = true;
                  var7.paceFactor = CrowdConfig.get().strollFactor;
                  var7.setState(Npc.State.WALKING);
               }
            }
         }
      }
   }

   void faceDoors(List<NavNode> var1) {
      for (Npc var3 : this.waiting) {
         if (var3.state == Npc.State.WAITING && !var3.sitting) {
            NavNode var4 = null;
            double var5 = 64.0;

            for (NavNode var8 : var1) {
               double var9 = var8.horizontalDistanceSq(var3.x, var3.z);
               if (var9 < var5) {
                  var5 = var9;
                  var4 = var8;
               }
            }

            if (var4 != null) {
               var3.lookX = var4.cx();
               var3.lookZ = var4.cz();
               var3.lookPitch = 0.0F;
               var3.lookTicks = 60;
               var3.phoneTicks = Math.min(var3.phoneTicks, 20);
            }
         }
      }
   }

   Npc takeBoarder(List<NavNode> var1, double var2, long var4, long var6, List<Long> var8, boolean var9) {
      Npc var10 = null;
      double var11 = var2 * var2;
      double var13 = DemandModel.boardSkipShare(this.platformId);

      for (Npc var16 : this.waiting) {
         if (canBoard(var16)
            && var16.unreachableStop != var4
            && (!var9 || var16.journey != null)
            && goesMyWay(var16, var6, var8)
            && (!(var13 > 0.0) || !(Hash.unit(skipSeed(var16), var4, 59L) < var13))) {
            for (NavNode var18 : var1) {
               if (!(Math.abs(var16.y - var18.surfaceY) > 1.2)) {
                  double var19 = var18.horizontalDistanceSq(var16.x, var16.z);
                  if (var16.state != Npc.State.WAITING) {
                     var19 += 4.0;
                  }

                  if (var16.leader != null && var16.leader.state != Npc.State.DONE && var16.leader.train != null) {
                     var19 = Math.max(0.0, var19 - 36.0);
                  }

                  if (var19 < var11) {
                     var11 = var19;
                     var10 = var16;
                  }
               }
            }
         }
      }

      if (var10 != null) {
         this.waiting.remove(var10);
      }

      return var10;
   }

   private static long skipSeed(Npc var0) {
      Npc var1 = var0.leader;
      return var1 != null && var1.state != Npc.State.DONE ? var1.seed : var0.seed;
   }

   private static boolean goesMyWay(Npc var0, long var1, List<Long> var3) {
      Journey.Leg var4 = var0.journey == null ? null : var0.journey.current();
      if (var4 == null) {
         return true;
      } else {
         return var1 != 0L && var4.routeId == var1 ? true : var3 != null && var3.contains(var4.alightPlatform);
      }
   }

   private static boolean canBoard(Npc var0) {
      if (var0.node != null && var0.train == null && !var0.exiting) {
         return var0.state == Npc.State.WAITING
            ? true
            : var0.state == Npc.State.WALKING && var0.node.type == NavNode.Type.NORMAL && var0.node.liftId == 0L && !var0.node.stairs;
      } else {
         return false;
      }
   }

   void giveBack(Npc var1) {
      var1.train = null;
      if (!this.waiting.contains(var1)) {
         this.waiting.add(var1);
      }
   }

   void clear() {
      for (Npc var2 : this.waiting) {
         var2.setState(Npc.State.DONE);
      }

      this.waiting.clear();
   }
}
