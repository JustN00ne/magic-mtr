package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.BlockRules;
import org.justnoone.jme.passengers.nav.Entrance;
import org.justnoone.jme.passengers.nav.NavGraph;
import org.justnoone.jme.passengers.nav.NavNode;
import org.justnoone.jme.passengers.render.GateVisual;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.passengers.util.PlatformServices;
import org.justnoone.jme.passengers.util.Visibility;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos.Mutable;
import org.mtr.core.data.Lift;
import org.mtr.core.data.LiftFloor;
import org.mtr.core.data.Position;
import org.mtr.core.tool.Vector;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.render.PositionAndRotation;

public final class Walker {
   private static final double LIFT_DOOR_OPEN = 0.9;
   private static final double PERSONAL_RADIUS = 0.55;
   private static final int SQUEEZE_AFTER_TICKS = 80;
   private static final int MAX_BLOCKED_TICKS = 900;
   private static final int LEAVING_FADE_TICKS = 30;

   private Walker() {
   }

   static void tick(Npc npc, ClientWorld world, CrowdManager manager) {
      switch (npc.state) {
         case ENTERING:
            if (tickSegment(npc, manager)) {
               npc.x = npc.segToX;
               npc.y = npc.segToY;
               npc.z = npc.segToZ;
               npc.setState(Npc.State.WALKING);
            }
            break;
         case WALKING:
            tickWalking(npc, world, manager);
            break;
         case WAITING:
            tickWaiting(npc, world, manager);
            break;
         case ALIGHT_STEP:
            if (tickSegment(npc, manager)) {
               npc.exiting = true;
               npc.target = null;
               npc.path = null;
               npc.train = null;
               npc.paceFactor = 1.0;
               stop(npc);
               npc.setState(Npc.State.WALKING);
            }
            break;
         case LIFT_WAIT:
            tickLiftWait(npc, world, manager);
            break;
         case LIFT_ENTER:
            if (tickSegment(npc, manager)) {
               npc.setState(Npc.State.LIFT_RIDE);
            }
            break;
         case LIFT_RIDE:
            tickLiftRide(npc, world);
            break;
         case LIFT_EXIT:
            npc.hidden = false;
            if (tickSegment(npc, manager)) {
               if (npc.path != null && npc.pathIndex < npc.path.size() && npc.path.get(npc.pathIndex) == npc.node) {
                  npc.pathIndex++;
               }

               npc.setState(Npc.State.WALKING);
            }
            break;
         case LEAVING:
            tickLeaving(npc, world, manager);
      }

      if (npc.state != Npc.State.DONE) {
         Footsteps.tick(npc, world);
         if (npc.fadingOut) {
            npc.alpha = Math.max(0.0F, npc.alpha - 0.1F);
            if (npc.alpha <= 0.0F) {
               npc.setState(Npc.State.DONE);
            }
         } else if (npc.alpha < 1.0F && npc.state != Npc.State.LEAVING) {
            npc.alpha = Math.min(1.0F, npc.alpha + 0.1F);
         }
      }
   }

   private static void tickWalking(Npc npc, ClientWorld world, CrowdManager manager) {
      NavGraph graph = npc.station == null ? null : npc.station.graph();
      if (graph != null && npc.node != null) {
         if (npc.train == null || !npc.train.disposed && npc.train.doorsOpenAt(npc.platformId)) {
            if (npc.path == null) {
               if (!manager.takePathBudget()) {
                  stop(npc);
                  return;
               }

               if (npc.exiting) {
                  if (!transferOrLeave(npc, graph, manager)) {
                     npc.exiting = false;
                     npc.waitHidden = true;
                     npc.setState(Npc.State.LEAVING);
                  }

                  return;
               }

               if (npc.target == null) {
                  npc.setState(Npc.State.DONE);
                  return;
               }

               NavNode target = npc.target;
               npc.path = graph.findPathTo(npc.node, target, npc.avoidLifts, 8000);
               npc.pathIndex = 0;
               if (npc.path == null) {
                  if (!npc.avoidLifts) {
                     npc.avoidLifts = true;
                     return;
                  }

                  arrive(npc, manager, graph);
                  return;
               }
            }

            if (npc.pathIndex >= npc.path.size()) {
               arrive(npc, manager, graph);
            } else if (npc.reactionTicks > 0) {
               npc.reactionTicks--;
               stop(npc);
            } else {
               if (npc.pathIndex != npc.lastProgressIndex) {
                  npc.lastProgressIndex = npc.pathIndex;
                  npc.stuckTicks = 0;
               } else if (++npc.stuckTicks > 200) {
                  npc.stuckTicks = 0;
                  npc.lastProgressIndex = -1;
                  if (!npc.replanned) {
                     npc.replanned = true;
                     NavNode near = graph.nearest(npc.x, npc.y, npc.z, 1.5);
                     if (near != null) {
                        npc.node = near;
                     }

                     npc.path = null;
                  } else {
                     unstick(npc, world, manager);
                  }

                  return;
               }

               NavNode next = npc.path.get(npc.pathIndex);
               if (npc.node.adjacentTo(next)) {
                  CrowdConfig cfg = CrowdConfig.get();
                  boolean onEscalator = npc.node.isRunningEscalator() || next.isRunningEscalator() && npc.node.type == NavNode.Type.ESCALATOR;
                  double maxSpeed = (onEscalator ? cfg.escalatorSpeed : cfg.walkSpeed * npc.speedFactor * npc.paceFactor) / 20.0;
                  Npc leader = npc.leader;
                  if (leader != null && !onEscalator) {
                     if (leader.state == Npc.State.DONE || leader.station != npc.station) {
                        npc.leader = null;
                     } else if (leader.state == Npc.State.WALKING && leader.moveSpeed > 0.004) {
                        double dx = leader.x - npc.x;
                        double dz = leader.z - npc.z;
                        double gap = Math.sqrt(dx * dx + dz * dz);
                        maxSpeed = gap > 2.5 ? Math.max(maxSpeed, leader.curSpeed * 1.15) : (gap < 1.0 ? Math.min(maxSpeed, leader.curSpeed * 0.9) : maxSpeed);
                     }
                  }

                  double lookAhead = cfg.lookAhead();
                  if (npc.gestureTicks > 6) {
                     maxSpeed *= 0.5;
                  }

                  boolean lastCell = npc.pathIndex == npc.path.size() - 1;
                  double tx = next.cx();
                  double tz = next.cz();
                  int ddx = next.x - npc.node.x;
                  int ddz = next.z - npc.node.z;
                  if (!onEscalator && !lastCell && next.type == NavNode.Type.NORMAL && npc.node.type == NavNode.Type.NORMAL) {
                     tx += (double)(-ddz) * npc.lateralOffset;
                     tz += (double)ddx * npc.lateralOffset;
                  }

                  double dx = tx - npc.x;
                  double dz = tz - npc.z;
                  double dist = Math.sqrt(dx * dx + dz * dz);
                  if (dist < 1.0E-6) {
                     enterNode(npc, world, next);
                  } else {
                     double dirX = dx / dist;
                     double dirZ = dz / dist;
                     if (onEscalator) {
                        double[] q = queueFactor(npc, manager, dirX, dirZ, 0.55, false, lookAhead);
                        double speed = maxSpeed * q[0];
                        npc.curSpeed = speed;
                        if (npc.node.isRunningEscalator()) {
                           npc.face((double)npc.node.moveDx, (double)npc.node.moveDz);
                        } else {
                           npc.face(dirX, dirZ);
                        }

                        advance(npc, dirX * speed, dirZ * speed, next, dist, false);
                        npc.walking = false;
                        if (dist <= speed) {
                           npc.x = tx;
                           npc.z = tz;
                           enterNode(npc, world, next);
                        }
                     } else {
                        boolean squeeze = npc.squeezing;
                        double personal = squeeze ? 0.32 : 0.55;
                        double[] steer = steer(npc, manager, dirX, dirZ, personal, squeeze, lookAhead, maxSpeed);
                        double slow = steer[0];
                        double pushX = steer[1];
                        double pushZ = steer[2];
                        double vx = dirX * slow + pushX;
                        double vz = dirZ * slow + pushZ;
                        double vLen = Math.sqrt(vx * vx + vz * vz);
                        double targetSpeed;
                        double ux;
                        double uz;
                        if (vLen < 1.0E-4) {
                           targetSpeed = 0.0;
                           ux = dirX;
                           uz = dirZ;
                        } else {
                           targetSpeed = maxSpeed * Math.min(1.0, vLen);
                           ux = vx / vLen;
                           uz = vz / vLen;
                        }

                        targetSpeed = Math.min(targetSpeed, Math.max(dist, 0.02));
                        double delta = targetSpeed - npc.curSpeed;
                        npc.curSpeed = npc.curSpeed + Math.max(-cfg.deceleration(), Math.min(cfg.acceleration(), delta));
                        if (npc.curSpeed < 0.0) {
                           npc.curSpeed = 0.0;
                        }

                        double stepX = ux * npc.curSpeed;
                        double stepZ = uz * npc.curSpeed;
                        boolean moved = false;
                        if (npc.curSpeed > 1.0E-5) {
                           if (allowedPosition(graph, npc, next, npc.x + stepX, npc.z + stepZ)) {
                              advance(npc, stepX, stepZ, next, dist, true);
                              moved = true;
                           } else {
                              double straight = Math.min(npc.curSpeed, maxSpeed * slow);
                              if (straight > 1.0E-5 && allowedPosition(graph, npc, next, npc.x + dirX * straight, npc.z + dirZ * straight)) {
                                 advance(npc, dirX * straight, dirZ * straight, next, dist, true);
                                 npc.curSpeed = straight;
                                 moved = true;
                              } else {
                                 npc.curSpeed = 0.0;
                              }
                           }
                        }

                        if (!moved) {
                           npc.moveSpeed = 0.0;
                           npc.walking = false;
                        }

                        boolean blockedByPeople = slow < 0.25;
                        npc.updateBlocked(blockedByPeople, 30);
                        if (blockedByPeople) {
                           npc.stuckTicks = Math.max(0, npc.stuckTicks - 1);
                           npc.totalBlockedTicks++;
                           if (npc.totalBlockedTicks > 900) {
                              npc.totalBlockedTicks = 0;
                              unstick(npc, world, manager);
                              return;
                           }
                        } else {
                           npc.totalBlockedTicks = 0;
                        }

                        if (npc.moveSpeed > 0.004) {
                           npc.face(npc.moveDirX, npc.moveDirZ);
                        } else {
                           npc.face(dirX, dirZ);
                        }

                        double rx = tx - npc.x;
                        double rz = tz - npc.z;
                        boolean nearAim = rx * rx + rz * rz <= 0.0064 || moved && dist <= npc.curSpeed + 1.0E-6;
                        boolean inside = (int)Math.floor(npc.x) == next.x && (int)Math.floor(npc.z) == next.z;
                        if (nearAim || inside && (!lastCell || npc.blockedTicks > 40)) {
                           enterNode(npc, world, next);
                        }
                     }
                  }
               } else if (npc.node.liftId != 0L && next.liftId == npc.node.liftId && next.liftFloor != npc.node.liftFloor) {
                  npc.liftId = npc.node.liftId;
                  npc.liftFloorFrom = npc.node.liftFloor;
                  npc.liftFloorTo = next.liftFloor;
                  npc.liftWaitTicks = 0;
                  stop(npc);
                  npc.setState(Npc.State.LIFT_WAIT);
               } else {
                  npc.path = null;
               }
            }
         } else {
            npc.train = null;
            returnToWaiting(npc, graph);
         }
      } else {
         npc.setState(Npc.State.DONE);
      }
   }

   private static void advance(Npc npc, double stepX, double stepZ, NavNode next, double distBefore, boolean recordDirection) {
      npc.x += stepX;
      npc.z += stepZ;
      double stepLen = Math.sqrt(stepX * stepX + stepZ * stepZ);
      npc.y = npc.y + (next.surfaceY - npc.y) * Math.min(1.0, stepLen / Math.max(distBefore, 1.0E-6));
      npc.moveSpeed = stepLen;
      npc.walking = stepLen > 0.004;
      if (recordDirection && stepLen > 1.0E-6) {
         npc.moveDirX = stepX / stepLen;
         npc.moveDirZ = stepZ / stepLen;
      }
   }

   private static void enterNode(Npc npc, ClientWorld world, NavNode next) {
      npc.y = next.surfaceY;
      npc.node = next;
      npc.pathIndex++;
      onNodeEntered(npc, world, next);
   }

   private static void stop(Npc npc) {
      npc.walking = false;
      npc.moveSpeed = 0.0;
      npc.curSpeed = 0.0;
   }

   private static boolean allowedPosition(NavGraph graph, Npc npc, NavNode next, double x, double z) {
      NavNode cell = graph.standable(x, npc.y, z, 1.1);
      if (cell == null) {
         return false;
      } else {
         return cell != npc.node && cell != next
            ? cell.type == NavNode.Type.NORMAL && cell.liftId == 0L && !cell.exit && Math.abs(cell.surfaceY - npc.y) <= 0.7
            : true;
      }
   }

   static boolean standsIndefinitely(Npc other) {
      return other.state == Npc.State.WAITING
         || other.state == Npc.State.LIFT_WAIT
         || other.state == Npc.State.WALKING && other.train != null && other.path != null && other.path.isEmpty();
   }

   private static double[] steer(Npc npc, CrowdManager manager, double dirX, double dirZ, double personal, boolean squeeze, double lookAhead, double maxSpeed) {
      double[] out = new double[]{1.0, 0.0, 0.0};
      Steering.Other person = new Steering.Other();
      manager.forEachNearby(npc, npc.x, npc.y, npc.z, lookAhead + 0.1, other -> {
         person.offsetX = other.x - npc.x;
         person.offsetZ = other.z - npc.z;
         person.dirX = other.moveDirX;
         person.dirZ = other.moveDirZ;
         person.speed = other.curSpeed;
         person.moving = other.moveSpeed > 0.004;
         person.standing = standsIndefinitely(other);
         person.walking = other.state == Npc.State.WALKING && !person.standing;
         person.seed = other.seed;
         Steering.avoid(out, npc.seed, dirX, dirZ, personal, squeeze, lookAhead, maxSpeed, person);
      });
      return out;
   }

   private static double[] queueFactor(Npc npc, CrowdManager manager, double dirX, double dirZ, double personal, boolean squeeze, double lookAhead) {
      return queueFactor(npc, manager, dirX, dirZ, personal, squeeze, lookAhead, false);
   }

   private static double[] queueFactor(
      Npc npc, CrowdManager manager, double dirX, double dirZ, double personal, boolean squeeze, double lookAhead, boolean squeezeAll
   ) {
      double[] out = new double[]{1.0};
      manager.forEachNearby(npc, npc.x, npc.y, npc.z, lookAhead, other -> {
         double ox = other.x - npc.x;
         double oz = other.z - npc.z;
         double d = Math.sqrt(ox * ox + oz * oz);
         if (!(d < 1.0E-6)) {
            double along = (ox * dirX + oz * dirZ) / d;
            if (along > 0.55) {
               double gap = Math.max(0.0, d - personal);
               double factor = Math.min(1.0, gap / (lookAhead - personal));
               if (other.moveSpeed > 0.004 && other.moveDirX * dirX + other.moveDirZ * dirZ > 0.5) {
                  factor = Math.max(factor, 0.6);
               }

               if (squeeze && (squeezeAll || standsIndefinitely(other))) {
                  factor = Math.max(factor, 0.45);
               }

               out[0] = Math.min(out[0], factor);
            }
         }
      });
      return out;
   }

   private static void onNodeEntered(Npc npc, ClientWorld world, NavNode node) {
      if (node.type == NavNode.Type.GATE || node.type == NavNode.Type.DOOR) {
         if (node.type == NavNode.Type.GATE) {
            npc.gestureTicks = 12;
         }

         if (CrowdConfig.get().clientStateGates()) {
            GateVisual.open(world, new BlockPos(node.x, node.y, node.z));
         }
      }
   }

   private static void arrive(Npc npc, CrowdManager manager, NavGraph graph) {
      npc.path = null;
      npc.replanned = false;
      npc.lastProgressIndex = -1;
      npc.blockedTicks = 0;
      stop(npc);
      if (npc.train == null) {
         if (npc.platformId != 0L && npc.station != null && npc.station.platform(npc.platformId) != null && npc.node == npc.target) {
            npc.paceFactor = 1.0;
            npc.hurrying = false;
            npc.setState(Npc.State.WAITING);
            npc.sitting = npc.node.bench;
            if (npc.sitting) {
               npc.phoneTicks = 0;
               if (!Float.isNaN(npc.node.benchYaw)) {
                  npc.yaw = npc.prevYaw = npc.node.benchYaw;
               }
            }
         } else if (npc.node != null && npc.node.exit) {
            npc.pseudoExit = false;
            npc.waitHidden = false;
            npc.finishJourney();
            npc.setState(Npc.State.LEAVING);
         } else if (npc.journey != null && npc.platformId != 0L && npc.station != null && npc.station.platform(npc.platformId) != null) {
            returnToWaiting(npc, graph);
         } else if (npc.pseudoExit) {
            npc.pseudoExit = false;
            npc.waitHidden = true;
            npc.setState(Npc.State.LEAVING);
         } else if (!leave(npc, graph)) {
            npc.waitHidden = true;
            npc.setState(Npc.State.LEAVING);
         }
      } else if (npc.node == npc.target || npc.queueCell != null && npc.node == npc.queueCell) {
         if (npc.train.beginBoardStep(npc, manager)) {
            return;
         }

         if (npc.node == npc.target) {
            NavNode back = queueCellFor(npc, graph, manager);
            if (back != null) {
               npc.queueCell = back;
               npc.path = new ArrayList<>();
               npc.path.add(back);
               npc.pathIndex = 0;
               npc.paceFactor = CrowdConfig.get().strollFactor;
               return;
            }
         }

         npc.face(npc.train.doorWorldX(npc) - npc.x, npc.train.doorWorldZ(npc) - npc.z);
         npc.path = new ArrayList<>();
      } else {
         npc.train = null;
         npc.queueCell = null;
         returnToWaiting(npc, graph);
      }
   }

   private static NavNode queueCellFor(Npc npc, NavGraph graph, CrowdManager manager) {
      NavNode door = npc.target;
      if (door == null) {
         return null;
      } else {
         int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
         NavNode best = null;
         int bestScore = Integer.MIN_VALUE;

         for (int[] d : dirs) {
            for (int dy = -1; dy <= 1; dy++) {
               NavNode m = graph.get(BlockPos.asLong(door.x + d[0], door.y + dy, door.z + d[1]));
               if (m != null
                  && m.type == NavNode.Type.NORMAL
                  && m.liftId == 0L
                  && !m.exit
                  && !m.stairs
                  && NavGraph.stepOk(door, m)
                  && NavGraph.stepOk(m, door)
                  && !(Math.abs(m.surfaceY - door.surfaceY) > 0.6)) {
                  boolean[] taken = new boolean[]{false};
                  manager.forEachNearby(npc, m.cx(), m.surfaceY, m.cz(), 0.5, other -> taken[0] = true);
                  if (!taken[0]) {
                     int score = (m.distToTrack == door.distToTrack ? 16 : 0) + Hash.nextInt(Hash.of(npc.seed, m.key, 113L), 8);
                     if (score > bestScore) {
                        bestScore = score;
                        best = m;
                     }
                  }
               }
            }
         }

         return best;
      }
   }

   private static void returnToWaiting(Npc npc, NavGraph graph) {
      npc.queueCell = null;
      PlatformCrowd pc = npc.station == null ? null : npc.station.platform(npc.platformId);
      if (pc != null && npc.node != null) {
         List<NavNode> spots = graph.platformWaits(npc.platformId);
         NavNode spot = pc.nearestFreeSpot(spots, npc.x, npc.y, npc.z, 6.0, null);
         if (spot == null) {
            spot = pc.pickFreeSpot(spots, Hash.of(npc.seed, (long)npc.stateTicks, 119L));
         }

         if (spot == null) {
            spot = npc.node;
         }

         npc.target = spot;
         npc.path = null;
         npc.avoidLifts = true;
         npc.paceFactor = CrowdConfig.get().strollFactor;
         pc.giveBack(npc);
         npc.setState(Npc.State.WALKING);
      } else {
         npc.setState(Npc.State.DONE);
      }
   }

   static boolean transferOrLeave(Npc npc, NavGraph graph, CrowdManager manager) {
      StationCrowd station = npc.station;
      if (npc.journey != null) {
         return continueJourney(npc, graph, manager);
      } else {
         boolean wants = npc.destPlatform != 0L ? npc.transferAtDest : Hash.unit(npc.seed, npc.platformId, 127L) < CrowdConfig.get().transferShare;
         if (station != null && npc.node != null && wants) {
            Map<Long, Set<Long>> colors = MtrAccess.platformColors(MinecraftClientData.getInstance());
            Set<Long> mine = colors.getOrDefault(npc.platformId, Collections.emptySet());
            List<PlatformCrowd> others = new ArrayList<>();

            for (PlatformCrowd pc : station.platforms()) {
               if (pc.platformId != npc.platformId
                  && !graph.platformWaits(pc.platformId).isEmpty()
                  && !MtrAccess.isArrivalOnly(MinecraftClientData.getInstance(), pc.platformId)
                  && PlatformServices.isActive(MinecraftClientData.getInstance(), pc.platformId)) {
                  if (!colors.isEmpty()) {
                     Set<Long> theirs = colors.getOrDefault(pc.platformId, Collections.emptySet());
                     if (theirs.isEmpty() || !Collections.disjoint(mine, theirs)) {
                        continue;
                     }
                  }

                  others.add(pc);
               }
            }

            if (!others.isEmpty()) {
               PlatformCrowd pcx = others.get(Hash.nextInt(Hash.of(npc.seed, 128L), others.size()));
               List<NavNode> spots = graph.platformWaits(pcx.platformId);
               NavNode spot = pcx.pickFreeSpot(spots, Hash.of(npc.seed, 129L));
               if (spot != null && spot != npc.node) {
                  boolean avoid = npc.avoidLifts || !npc.prefersLift;
                  List<NavNode> path = graph.findPathTo(npc.node, spot, avoid, 30000, npc.seed);
                  if (path == null && !avoid) {
                     path = graph.findPathTo(npc.node, spot, true, 30000, npc.seed);
                     avoid = true;
                  }

                  if (path != null) {
                     npc.avoidLifts = avoid;
                     npc.path = path;
                     npc.pathIndex = 0;
                     npc.paceFactor = 1.0;
                     npc.pseudoExit = false;
                     npc.destPlatform = 0L;
                     npc.transferAtDest = false;
                     pcx.adopt(npc, spot);
                     npc.setState(Npc.State.WALKING);
                     return true;
                  }
               }
            }
         }

         return leave(npc, graph);
      }
   }

   private static boolean continueJourney(Npc npc, NavGraph graph, CrowdManager manager) {
      Journey j = npc.journey;
      NetworkPlanner planner = manager.journeys().planner();
      Journey.Leg leg = j.current();
      long here = npc.platformId;
      boolean atPlannedStop = leg != null && leg.alightPlatform == here;
      if ((!atPlannedStop || !j.lastLeg()) && (!planner.ready() || planner.stationOf(here) != j.destStation)) {
         Journey.Leg next = null;
         if (atPlannedStop) {
            j.leg++;
            next = j.current();
         } else if (j.replans < 2 && planner.ready()) {
            // Off its plan (it got off somewhere else): it thinks again from where it is (MAGIC passengers' utility).
            List<Journey.Leg> fresh = JourneyChooser.choose(planner, j.seed, here, j.destStation, CrowdConfig.get().journeyMaxTransfers + 1, null);
            if (fresh != null && !fresh.isEmpty()) {
               j.replan(fresh);
               next = j.current();
            }
         }

         return next != null && goBoard(npc, graph, j, next) || leave(npc, graph);
      } else {
         return leave(npc, graph);
      }
   }

   /** Walks a passenger to a free spot on the platform where {@code next} boards. False if it cannot get there. */
   private static boolean goBoard(Npc npc, NavGraph graph, Journey j, Journey.Leg next) {
      StationCrowd station = npc.station;
      if (station == null || npc.node == null) {
         return false;
      }
      PlatformCrowd pc = station.platform(next.boardPlatform);
      if (pc == null
         || graph.platformWaits(pc.platformId).isEmpty()
         || PlatformServices.status(MinecraftClientData.getInstance(), pc.platformId) == PlatformServices.Status.INACTIVE) {
         return false;
      }
      List<NavNode> spots = graph.platformWaits(pc.platformId);
      NavNode spot = pc.pickFreeSpot(spots, Hash.of(npc.seed, 129L));
      if (spot == null || spot == npc.node) {
         spot = pc.pickFreeSpot(spots, Hash.of(npc.seed, (long)j.leg, 130L));
      }
      if (spot == null) {
         return false;
      }
      NavNode goal = spot;
      boolean avoid = npc.avoidLifts || !npc.prefersLift;
      List<NavNode> path = graph.findPathTo(npc.node, goal, avoid, 30000, npc.seed);
      if (path == null && !avoid) {
         path = graph.findPathTo(npc.node, goal, true, 30000, npc.seed);
         avoid = true;
      }
      if (path == null) {
         return false;
      }
      npc.avoidLifts = avoid;
      npc.path = path;
      npc.pathIndex = 0;
      npc.paceFactor = 1.0;
      npc.pseudoExit = false;
      npc.destPlatform = 0L;
      npc.transferAtDest = false;
      j.phase = Journey.Phase.TO_PLATFORM;
      j.waitPlatform = pc.platformId;
      j.vehicleId = 0L;
      pc.adopt(npc, spot);
      npc.setState(Npc.State.WALKING);
      return true;
   }

   /**
    * MAGIC passengers: a passenger who has waited far longer than its line's usual interval decides the train is not
    * coming (cancelled, delayed, sent back to the depot). It remembers that of the line and plans again without it:
    * another line from this station, or it gives up and leaves.
    */
   private static boolean rethinkLongWait(Npc npc, CrowdManager manager) {
      Journey j = npc.journey;
      if (j == null || j.phase != Journey.Phase.WAITING || npc.station == null || npc.station.graph() == null || npc.platformId == 0L) {
         return false;
      }
      Journey.Leg leg = j.current();
      PlatformCrowd pc = npc.station.platform(npc.platformId);
      if (leg == null || pc == null || leg.boardPlatform != npc.platformId) {
         return false;
      }
      long headway = pc.lastHeadwayTicks > 0 ? pc.lastHeadwayTicks : 20L * CrowdConfig.get().defaultHeadwaySeconds;
      // Patience: 3 intervals, at least 4 minutes, less for the impatient (their waiting weight is higher).
      double patience = Math.max(4800.0, 3.0 * headway) / Math.max(0.5, npc.profile.wWaiting);
      if (npc.stateTicks < patience || manager.doorsOpenAt(npc.platformId)) {
         return false;
      }
      Passengers.memory().recordCancelled(leg.routeId);
      NetworkPlanner planner = manager.journeys().planner();
      long badRoute = leg.routeId;
      List<Journey.Leg> fresh = planner.ready() && j.replans < 3
         ? JourneyChooser.choose(planner, j.seed, npc.platformId, j.destStation, CrowdConfig.get().journeyMaxTransfers + 1, id -> id == badRoute)
         : null;
      if (fresh == null || fresh.isEmpty()) {
         return leave(npc, npc.station.graph());
      }
      j.replan(fresh);
      Journey.Leg next = j.current();
      if (next.boardPlatform == npc.platformId) {
         npc.stateTicks = 0;
         return true;
      }
      return goBoard(npc, npc.station.graph(), j, next) || leave(npc, npc.station.graph());
   }

   /** An entrance connected to this cell: the nearer it is, the likelier. {@code not} is left out. */
   static Entrance pickEntrance(NavGraph graph, NavNode from, long seed, Entrance not) {
      double total = 0.0;
      for (Entrance e : graph.entrances()) {
         total += e == not ? 0.0 : entranceWeight(e, from);
      }

      double pick = Hash.unit(seed, 226L) * total;
      Entrance last = null;
      for (Entrance e : graph.entrances()) {
         double weight = e == not ? 0.0 : entranceWeight(e, from);
         if (weight > 0.0) {
            last = e;
            pick -= weight;
            if (pick <= 0.0) {
               break;
            }
         }
      }

      return last;
   }

   private static double entranceWeight(Entrance entrance, NavNode from) {
      if (!NavGraph.connected(entrance.portal, from)) {
         return 0.0;
      }

      double distance = 16.0 + Math.sqrt(entrance.portal.horizontalDistanceSq(from.cx(), from.cz())) + 2.0 * Math.abs(entrance.portal.surfaceY - from.surfaceY);
      return 1.0 / (distance * distance);
   }

   static boolean leave(Npc npc, NavGraph graph) {
      if (graph != null && npc.node != null) {
         boolean avoid = npc.avoidLifts || !npc.prefersLift;
         List<NavNode> path = null;
         Entrance first = null;

         for (int i = 0; i < 2 && path == null; i++) {
            Entrance entrance = pickEntrance(graph, npc.node, Hash.of(npc.seed, 9L), first);
            if (entrance == null) {
               break;
            }

            NavNode cell = NavGraph.pick(entrance.cells, npc.seed);
            path = graph.pathOut(npc.node, entrance, cell, avoid, npc.seed);
            if (path == null) {
               // The other way with lifts: some places are only reached with them, others not with them.
               path = graph.pathOut(npc.node, entrance, cell, !avoid, npc.seed);
               avoid = path == null ? avoid : !avoid;
            }

            first = entrance;
         }

         boolean pseudo = false;
         if (path == null) {
            path = graph.findPath(npc.node, n -> n != npc.node && NavGraph.exitCandidate(n) && n.trackDist >= 8.0, true, 6000, npc.seed);
            if (path == null) {
               path = graph.findPath(npc.node, n -> n != npc.node && n.type == NavNode.Type.NORMAL && !n.trackside && n.distToTrack >= 4, true, 6000, npc.seed);
            }

            if (path == null) {
               return false;
            }

            pseudo = true;
            avoid = true;
         }

         npc.pseudoExit = pseudo;
         npc.avoidLifts = avoid;
         npc.exiting = false;
         npc.waitHidden = false;
         npc.finishJourney();
         npc.path = path;
         npc.pathIndex = 0;
         npc.target = path.isEmpty() ? npc.node : path.get(path.size() - 1);
         npc.train = null;
         npc.queueCell = null;
         npc.platformId = 0L;
         npc.paceFactor = 1.0;
         npc.setState(Npc.State.WALKING);
         return true;
      } else {
         npc.setState(Npc.State.DONE);
         return false;
      }
   }

   private static void tickWaiting(Npc npc, ClientWorld world, CrowdManager manager) {
      stop(npc);
      if ((npc.stateTicks + npc.idleOffset) % 100 == 50 && rethinkLongWait(npc, manager)) {
         return;
      }
      if (!npc.sitting) {
         npc.rollIdle();
      }

      if (CrowdConfig.get().avoidPlayers && npc.station != null && npc.station.graph() != null && !npc.sitting) {
         double[] push = new double[]{0.0, 0.0};
         manager.forEachNearby(npc, npc.x, npc.y, npc.z, 0.7, other -> {
            double reach = other.playerProxy ? 0.7 : 0.45;
            double ox = npc.x - other.x;
            double oz = npc.z - other.z;
            double d = Math.sqrt(ox * ox + oz * oz);
            if (!(d >= reach)) {
               if (d < 0.001) {
                  double a = Hash.unit(npc.seed, 94L) * Math.PI * 2.0;
                  ox = Math.cos(a);
                  oz = Math.sin(a);
                  d = 1.0;
               }

               double f = (reach - d) / reach * (other.playerProxy ? 0.08 : 0.03);
               push[0] += ox / d * f;
               push[1] += oz / d * f;
            }
         });
         if (push[0] != 0.0 || push[1] != 0.0) {
            NavGraph graph = npc.station.graph();
            double nx = npc.x + push[0];
            double nz = npc.z + push[1];
            NavNode cell = graph.standable(nx, npc.y, nz, 0.7);
            if (cell != null && cell.type == NavNode.Type.NORMAL && cell.liftId == 0L && (cell == npc.node || cell.distToTrack >= 1)) {
               npc.x = nx;
               npc.z = nz;
               npc.y = cell.surfaceY;
               npc.node = cell;
            }
         }
      }

      if (npc.lookTicks > 0) {
         npc.face(npc.lookX - npc.x, npc.lookZ - npc.z);
      } else if ((npc.stateTicks + npc.idleOffset) % 100 == 0) {
         long h = Hash.of(npc.seed, (long)npc.stateTicks / 100L, 29L);
         double u = Hash.unit(h);
         double glance = npc.archetype == Npc.Archetype.TOURIST ? 0.35 : 0.15;
         if (u < glance && !npc.sitting && npc.phoneTicks == 0 && lookAtScreen(npc, world)) {
            return;
         }

         if (u < 0.4 && !npc.sitting) {
            float target = (float)(Hash.unit(h, 2L) * 360.0 - 180.0);
            npc.yaw = Npc.wrap(npc.yaw + Math.max(-60.0F, Math.min(60.0F, Npc.wrap(target - npc.yaw))));
         }

         CrowdConfig cfg = CrowdConfig.get();
         boolean restless = Hash.unit(npc.seed, 59L) < cfg.wanderShare;
         if (restless
            && !npc.sitting
            && npc.phoneTicks == 0
            && npc.stateTicks > 100
            && Hash.unit(h, 3L) < cfg.wanderChance
            && npc.station != null
            && npc.station.graph() != null
            && npc.platformId != 0L
            && !manager.doorsOpenAt(npc.platformId)) {
            PlatformCrowd pc = npc.station.platform(npc.platformId);
            NavNode spot = pc == null ? null : pc.wanderSpot(npc, npc.station.graph(), h);
            if (spot != null) {
               npc.target = spot;
               npc.path = null;
               npc.avoidLifts = true;
               npc.paceFactor = cfg.strollFactor;
               npc.setState(Npc.State.WALKING);
            }
         }
      }
   }

   private static boolean lookAtScreen(Npc npc, ClientWorld world) {
      Mutable pos = new Mutable();
      int bx = (int)Math.floor(npc.x);
      int by = (int)Math.floor(npc.y);
      int bz = (int)Math.floor(npc.z);
      double best = Double.MAX_VALUE;
      int fx = 0;
      int fy = 0;
      int fz = 0;

      for (int dx = -5; dx <= 5; dx++) {
         for (int dz = -5; dz <= 5; dz++) {
            for (int dy = 1; dy <= 4; dy++) {
               pos.set(bx + dx, by + dy, bz + dz);
               if (BlockRules.isScreen(world.getBlockState(pos).getBlock())) {
                  double d = (double)(dx * dx + dz * dz) + (double)dy * 0.5;
                  if (d < best) {
                     best = d;
                     fx = bx + dx;
                     fy = by + dy;
                     fz = bz + dz;
                  }
               }
            }
         }
      }

      if (best == Double.MAX_VALUE) {
         return false;
      } else if (Visibility.lineBlocked(world, npc.x, npc.y + 1.6, npc.z, (double)fx + 0.5, (double)fy + 0.5, (double)fz + 0.5)) {
         return false;
      } else {
         double horiz = Math.max(
            0.5, Math.sqrt(((double)fx + 0.5 - npc.x) * ((double)fx + 0.5 - npc.x) + ((double)fz + 0.5 - npc.z) * ((double)fz + 0.5 - npc.z))
         );
         npc.lookX = (double)fx + 0.5;
         npc.lookZ = (double)fz + 0.5;
         npc.lookPitch = (float)(-Math.atan2((double)fy + 0.5 - (npc.y + 1.6), horiz));
         npc.lookTicks = 50 + Hash.nextInt(Hash.of(npc.seed, (long)npc.stateTicks, 31L), 40);
         return true;
      }
   }

   private static void unstick(Npc npc, ClientWorld world, CrowdManager manager) {
      npc.stuckTicks = 100;
      npc.blockedTicks = 0;
      npc.squeezing = false;
      if (npc.path == null || npc.pathIndex >= npc.path.size()) {
         npc.path = null;
      } else if (Visibility.check(world, npc.x, npc.y, npc.z) != Visibility.Result.VISIBLE) {
         NavNode next = npc.path.get(npc.pathIndex);
         npc.teleport(next.cx(), next.surfaceY, next.cz());
         npc.node = next;
         npc.pathIndex++;
         npc.replanned = false;
         npc.lastProgressIndex = -1;
      }
   }

   private static void tickLeaving(Npc npc, ClientWorld world, CrowdManager manager) {
      if (npc.waitHidden) {
         stop(npc);
         npc.rollIdle();
         if (npc.stateTicks % 20 == 1) {
            Visibility.Result v = manager.freeWindow() ? Visibility.Result.HIDDEN : Visibility.check(world, npc.x, npc.y, npc.z);
            if (v == Visibility.Result.HIDDEN) {
               npc.setState(Npc.State.DONE);
               return;
            }

            if (v == Visibility.Result.FAR) {
               npc.fadingOut = true;
            }
         }

         NavGraph graph = npc.station == null ? null : npc.station.graph();
         if (npc.stateTicks % 200 == 100 && graph != null && npc.node != null && !npc.fadingOut && leave(npc, graph)) {
            npc.waitHidden = false;
         }
      } else {
         if (npc.stateTicks <= 1 || npc.stateTicks % 20 == 0) {
            Visibility.Result vx = manager.freeWindow() ? Visibility.Result.HIDDEN : Visibility.check(world, npc.x, npc.y, npc.z);
            if (vx == Visibility.Result.HIDDEN) {
               npc.setState(Npc.State.DONE);
               return;
            }
         }

         if (npc.stateTicks <= 1) {
            double len = Math.sqrt(npc.moveDirX * npc.moveDirX + npc.moveDirZ * npc.moveDirZ);
            if (len > 1.0E-6) {
               npc.leaveDirX = npc.moveDirX / len;
               npc.leaveDirZ = npc.moveDirZ / len;
            } else {
               double yaw = Math.toRadians((double)npc.yaw);
               npc.leaveDirX = -Math.sin(yaw);
               npc.leaveDirZ = Math.cos(yaw);
            }
         }

         double step = CrowdConfig.get().walkTick() * npc.speedFactor;
         double nx = npc.x + npc.leaveDirX * step;
         double nz = npc.z + npc.leaveDirZ * step;
         double ny = surfaceAt(world, nx, npc.y, nz);
         if (!Double.isNaN(ny)) {
            npc.x = nx;
            npc.y = ny;
            npc.z = nz;
            npc.walking = true;
            npc.moveSpeed = step;
            npc.curSpeed = step;
            npc.face(npc.leaveDirX, npc.leaveDirZ);
         } else {
            stop(npc);
         }

         npc.alpha = Math.max(0.0F, npc.alpha - 0.033333335F);
         if (npc.alpha <= 0.0F) {
            npc.setState(Npc.State.DONE);
         }
      }
   }

   static double surfaceAt(ClientWorld world, double x, double y, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int by = (int)Math.floor(y + 0.05);
      Mutable pos = new Mutable();

      for (int dy = 0; dy >= -1; dy--) {
         int fy = by + dy;
         pos.set(bx, fy, bz);
         BlockState feet = world.getBlockState(pos);
         BlockRules.Kind feetKind = BlockRules.kind(feet, world, pos);
         pos.set(bx, fy + 1, bz);
         if (BlockRules.passable(BlockRules.kind(world.getBlockState(pos), world, pos))) {
            if (feetKind == BlockRules.Kind.SOLID) {
               pos.set(bx, fy, bz);
               double top = BlockRules.shapeTop(feet, world, pos);
               if (top <= 0.6 && BlockRules.isWideFloor(feet, world, pos)) {
                  return (double)fy + top;
               }
            } else if (BlockRules.passable(feetKind)) {
               pos.set(bx, fy - 1, bz);
               BlockState floor = world.getBlockState(pos);
               if (BlockRules.kind(floor, world, pos) == BlockRules.Kind.SOLID) {
                  double top = BlockRules.shapeTop(floor, world, pos);
                  if (top >= 0.5 && BlockRules.isWideFloor(floor, world, pos)) {
                     return (double)(fy - 1) + top;
                  }
               }
            }
         }
      }

      return Double.NaN;
   }

   private static boolean tickSegment(Npc npc, CrowdManager manager) {
      double dx = npc.segToX - npc.segFromX;
      double dy = npc.segToY - npc.segFromY;
      double dz = npc.segToZ - npc.segFromZ;
      double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
      double dirX = dx / len;
      double dirZ = dz / len;
      CrowdConfig cfg = CrowdConfig.get();
      double maxSpeed = cfg.walkSpeed * npc.speedFactor / 20.0;
      boolean squeezeAll = npc.state == Npc.State.ALIGHT_STEP && npc.squeezing;
      double factor = queueFactor(npc, manager, dirX, dirZ, 0.55, npc.squeezing, cfg.lookAhead(), squeezeAll)[0];
      double target = maxSpeed * factor;
      npc.curSpeed = npc.curSpeed + Math.max(-cfg.deceleration(), Math.min(cfg.acceleration(), target - npc.curSpeed));
      npc.updateBlocked(factor < 0.25, npc.state == Npc.State.ALIGHT_STEP ? 80 : 160);
      double before = npc.segProgress;
      npc.segProgress = Math.min(1.0, npc.segProgress + npc.curSpeed / len);
      npc.x = npc.segFromX + dx * npc.segProgress;
      npc.y = npc.segFromY + dy * npc.segProgress;
      npc.z = npc.segFromZ + dz * npc.segProgress;
      npc.moveSpeed = (npc.segProgress - before) * len;
      npc.walking = npc.moveSpeed > 0.004;
      npc.moveDirX = dirX;
      npc.moveDirZ = dirZ;
      npc.face(dx, dz);
      return npc.segProgress >= 1.0;
   }

   private static void startSegment(Npc npc, double toX, double toY, double toZ) {
      npc.segFromX = npc.x;
      npc.segFromY = npc.y;
      npc.segFromZ = npc.z;
      npc.segToX = toX;
      npc.segToY = toY;
      npc.segToZ = toZ;
      npc.segProgress = 0.0;
   }

   private static Lift findLift(long id) {
      return MinecraftClientData.getLift(id);
   }

   private static boolean liftAtFloor(Lift lift, StationCrowd station, int floorIndex) {
      List<int[]> floors = station.liftFloors(lift.getId());
      if (floorIndex >= 0 && floorIndex < floors.size()) {
         LiftFloor current = lift.getCurrentFloor();
         if (current == null) {
            return false;
         } else {
            Position p = current.getPosition();
            int[] f = floors.get(floorIndex);
            return p.getX() == (long)f[0] && p.getY() == (long)f[1] && p.getZ() == (long)f[2];
         }
      } else {
         return false;
      }
   }

   private static double[] cabinCentre(ClientWorld world, Lift lift, StationCrowd station, int floorIndex) {
      PositionAndRotation t = LiftAccess.cabin(world, lift);
      if (t != null) {
         return new double[]{t.position.x, t.position.y + CrowdConfig.get().liftCabinYOffset, t.position.z, -Math.toDegrees(t.yaw)};
      } else {
         List<int[]> floors = station.liftFloors(lift.getId());
         if (floorIndex >= 0 && floorIndex < floors.size()) {
            int[] f = floors.get(floorIndex);
            return new double[]{(double)f[0] + 0.5, (double)f[1], (double)f[2] + 0.5, 0.0};
         } else {
            return null;
         }
      }
   }

   private static void tickLiftWait(Npc npc, ClientWorld world, CrowdManager manager) {
      stop(npc);
      NavGraph graph = npc.station == null ? null : npc.station.graph();
      Lift lift = findLift(npc.liftId);
      if (graph != null && lift != null) {
         npc.liftWaitTicks++;
         if (npc.liftWaitTicks > CrowdConfig.get().liftWaitTimeoutSeconds * 20) {
            giveUpLift(npc);
         } else if (liftAtFloor(lift, npc.station, npc.liftFloorFrom) && (double)lift.getDoorValue() > 0.9) {
            double[] cabin = cabinCentre(world, lift, npc.station, npc.liftFloorFrom);
            if (cabin == null) {
               giveUpLift(npc);
               return;
            }

            double half = Math.max(0.3, Math.min(lift.getWidth(), lift.getDepth()) / 2.0 - 0.4);
            double bestLx = 0.0;
            double bestLz = 0.0;
            double bestScore = -1.0;

            for (int attempt = 0; attempt < 8; attempt++) {
               double lx = (Hash.unit(npc.seed, (long)attempt, 196L) * 2.0 - 1.0) * half;
               double lz = (Hash.unit(npc.seed, (long)attempt, 197L) * 2.0 - 1.0) * half;
               double score = Double.MAX_VALUE;

               for (Npc other : manager.npcs()) {
                  if (other != npc && other.liftId == npc.liftId && (other.state == Npc.State.LIFT_RIDE || other.state == Npc.State.LIFT_ENTER)) {
                     double ox = other.cabinLx - lx;
                     double oz = other.cabinLz - lz;
                     score = Math.min(score, ox * ox + oz * oz);
                  }
               }

               if (score > bestScore) {
                  bestScore = score;
                  bestLx = lx;
                  bestLz = lz;
               }

               if (score >= 0.30250000000000005) {
                  break;
               }
            }

            if (bestScore >= 0.0 && bestScore < 0.09) {
               return;
            }

            npc.cabinLx = bestLx;
            npc.cabinLz = bestLz;
            double[] target = cabinPoint(cabin, npc.cabinLx, npc.cabinLz);
            startSegment(npc, target[0], target[1], target[2]);
            npc.setState(Npc.State.LIFT_ENTER);
         } else {
            List<int[]> floors = npc.station.liftFloors(npc.liftId);
            if (npc.liftFloorFrom >= 0 && npc.liftFloorFrom < floors.size()) {
               int[] f = floors.get(npc.liftFloorFrom);
               npc.face((double)f[0] + 0.5 - npc.x, (double)f[2] + 0.5 - npc.z);
            }
         }
      } else {
         giveUpLift(npc);
      }
   }

   private static double[] cabinPoint(double[] cabin, double lx, double lz) {
      Vector v = new Vector(lx, 0.0, lz).rotateY(Math.toRadians(-cabin[3]));
      return new double[]{cabin[0] + v.x, cabin[1], cabin[2] + v.z};
   }

   private static void giveUpLift(Npc npc) {
      npc.avoidLifts = true;
      npc.path = null;
      npc.hidden = false;
      npc.setState(Npc.State.WALKING);
   }

   private static void tickLiftRide(Npc npc, ClientWorld world) {
      stop(npc);
      Lift lift = findLift(npc.liftId);
      if (lift != null && npc.station != null) {
         PositionAndRotation t = LiftAccess.cabin(world, lift);
         if (t != null) {
            npc.hidden = false;
            Vector w = (Vector)t.transformForwards(
               new Vector(npc.cabinLx, CrowdConfig.get().liftCabinYOffset, npc.cabinLz),
               (v, a) -> v.rotateX((double)a),
               (v, a) -> v.rotateY((double)a),
               (v, x, y, z) -> v.add(x, y, z)
            );
            npc.x = w.x;
            npc.y = w.y;
            npc.z = w.z;
         } else {
            npc.hidden = true;
         }

         if (liftAtFloor(lift, npc.station, npc.liftFloorTo) && (double)lift.getDoorValue() > 0.9) {
            NavGraph graph = npc.station.graph();
            NavNode landing = npc.path != null && npc.pathIndex < npc.path.size() ? npc.path.get(npc.pathIndex) : null;
            if (graph == null || landing == null || landing.liftId != npc.liftId || landing.liftFloor != npc.liftFloorTo) {
               landing = graph == null ? null : graph.liftLandings(npc.liftId).get(npc.liftFloorTo);
               if (landing == null) {
                  npc.hidden = false;
                  npc.setState(Npc.State.DONE);
                  return;
               }

               npc.path = null;
               npc.pathIndex = 0;
            }

            npc.hidden = false;
            if (t == null) {
               double[] cabin = cabinCentre(world, lift, npc.station, npc.liftFloorTo);
               if (cabin != null) {
                  npc.teleport(cabin[0], cabin[1], cabin[2]);
               }
            }

            startSegment(npc, landing.cx(), landing.surfaceY, landing.cz());
            npc.node = landing;
            npc.setState(Npc.State.LIFT_EXIT);
         } else if (npc.stateTicks > CrowdConfig.get().liftWaitTimeoutSeconds * 20 * 4
            && Visibility.check(world, npc.x, npc.y, npc.z) != Visibility.Result.VISIBLE) {
            npc.hidden = false;
            npc.setState(Npc.State.DONE);
         }
      } else {
         npc.hidden = false;
         npc.setState(Npc.State.DONE);
      }
   }
}
