package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.mixin.VehicleRailProgressAccessor;
import org.justnoone.jme.passengers.MagicPassengersClient;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.BlockRules;
import org.justnoone.jme.passengers.nav.NavNode;
import org.justnoone.jme.passengers.nav.PlatformBlocks;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.passengers.util.Visibility;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.util.math.Direction.Axis;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.VehicleCar;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.tool.Utilities;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectListIterator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mapping.holder.Box;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.resource.VehicleResource;
import org.mtr.mod.resource.VehicleResourceCache;

public final class TrainCrowd {
   private static final double EXCHANGE_DOOR_VALUE = 0.9;
   private static final double PATH_LOOK_BEHIND = 1.0;
   private static final int LATECOMER_DELAY_TICKS = 30;
   private static final double BOARDING_REACH = 10.0;
   private static final double PERSONAL_RADIUS = 0.5;
   private static final double LOOK_AHEAD = 1.0;
   private static final double DOOR_CELL_REACH = 3.5;
   private static final double DOOR_CELL_DROP = 2.5;
   public final long vehicleId;
   public final long sidingId;
   public final long departureIndex;
   public final List<TrainCrowd.CarLayout> layouts = new ArrayList<>();
   public final List<List<Npc>> riders = new ArrayList<>();
   private final List<PositionAndRotation> transforms = new ArrayList<>();
   private final boolean hasPitch;
   private long lastExchangedPlatform;
   private int doorOpenTicks;
   private int exchangeTick = -1;
   private boolean doorTargetOpen;
   private long currentPlatform;
   private double lastDoorValue;
   private String lastExchangeNote = "";
   private boolean lastContinues;
   private boolean flushRiders;
   private boolean exchangedThisTrip;
   public boolean disposed;
   private List<List<double[]>> lateDoors;
   private List<List<NavNode>> lateCells;
   private int[] lateWanted;
   private long lateStopKey;
   private long lateRouteId;
   private List<Long> lateAhead;
   long lastRouteId;
   private long lastResumeTick = -1L;
   private ServiceRules.TrainState state = ServiceRules.TrainState.IN_SERVICE;

   private TrainCrowd(VehicleExtension vehicle) {
      this.vehicleId = vehicle.getId();
      this.sidingId = vehicle.vehicleExtraData.getSidingId();
      this.departureIndex = vehicle.getDepartureIndex();
      TransportMode mode = vehicle.getTransportMode();
      this.hasPitch = mode.hasPitchAscending || mode.hasPitchDescending;
   }

   public static Vector headPosition(ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars) {
      if (!cars.isEmpty() && !((ObjectArrayList)((ObjectObjectImmutablePair)cars.get(0)).right()).isEmpty()) {
         ObjectObjectImmutablePair<Vector, Vector> bogie = (ObjectObjectImmutablePair<Vector, Vector>)((ObjectArrayList)((ObjectObjectImmutablePair)cars.get(0))
               .right())
            .get(0);
         return Vector.getAverage((Vector)bogie.left(), (Vector)bogie.right());
      } else {
         return null;
      }
   }

   /** Whether this train carries passengers now, from the piece of path it is on (see {@link ServiceRules}). */
   static ServiceRules.TrainState stateOf(VehicleExtension vehicle) {
      VehicleExtraData extra = vehicle.vehicleExtraData;
      List<PathData> path = extra.immutablePath;
      // A train stops where its platform's rail ends, which is also where the next rail starts: look a bit behind.
      double progress = ((VehicleRailProgressAccessor)(Object)vehicle).jme$getRailProgress() - PATH_LOOK_BEHIND;
      int index = path.isEmpty() ? -1 : Math.max(0, Utilities.getIndexFromConditionalList(path, progress));
      int stopIndex = index < 0 ? 0 : path.get(index).getStopIndex();
      long savedRailAhead = 0L;

      for (int i = index; i >= 0 && i < path.size() && savedRailAhead == 0L; i++) {
         savedRailAhead = path.get(i).getSavedRailBaseId();
      }

      long routeId = extra.getThisRouteId();
      return ServiceRules.trainState(vehicle.getIsOnRoute(), routeId, MtrAccess.isFreightRoute(routeId), stopIndex, savedRailAhead, extra.getSidingId());
   }

   private static long currentLoadKey(VehicleExtension vehicle) {
      VehicleExtraData extra = vehicle.vehicleExtraData;

      boolean onRoute;
      try {
         onRoute = vehicle.getIsOnRoute();
      } catch (RuntimeException var4) {
         onRoute = true;
      }

      if (onRoute && extra.getPreviousPlatformId() != 0L && extra.getThisPlatformId() != 0L) {
         return extra.getPreviousRouteId() != 0L && extra.getPreviousRouteId() != extra.getThisRouteId() ? 0L : extra.getPreviousPlatformId();
      } else {
         return 0L;
      }
   }

   public static TrainCrowd materialize(
      VehicleExtension vehicle,
      ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars,
      ClientWorld world,
      CrowdManager manager,
      boolean fadeIn
   ) {
      TrainCrowd crowd = new TrainCrowd(vehicle);
      VehicleExtraData extra = vehicle.vehicleExtraData;
      boolean inService = stateOf(vehicle) == ServiceRules.TrainState.IN_SERVICE;
      long loadKey = inService ? currentLoadKey(vehicle) : 0L;
      double demand = DemandModel.timeDemand(world.getTimeOfDay()) * DemandModel.stationWeight(DemandModel.stationById(extra.getThisStationId()));
      Vector head = headPosition(cars);
      int[] counts = new int[cars.size()];

      for (int car = 0; car < cars.size(); car++) {
         TrainCrowd.CarLayout layout = layoutFor(vehicle, (VehicleCar)((ObjectObjectImmutablePair)cars.get(car)).left(), car, cars.size());
         crowd.layouts.add(layout);
         crowd.riders.add(new ArrayList<>());
         counts[car] = loadKey == 0L ? 0 : DemandModel.occupancy(crowd.sidingId, crowd.departureIndex, loadKey, car, layout.capacity, demand);
      }

      int[] placed = new int[cars.size()];
      if (inService) {
         crowd.resumeRiders(vehicle, world, manager, fadeIn, false, placed);
      }

      boolean progress = true;
      boolean budgetLeft = true;

      while (progress && budgetLeft) {
         progress = false;

         for (int car = 0; car < cars.size() && budgetLeft; car++) {
            if (placed[car] < counts[car]) {
               if (head == null ? !manager.canSpawn() : !manager.requestSlot(world, head.x, head.y, head.z)) {
                  budgetLeft = false;
                  break;
               }

               List<Npc> list = crowd.riders.get(car);
               Npc npc = new Npc(Hash.of(crowd.sidingId, crowd.departureIndex, (long)car, (long)placed[car], 10L));
               crowd.placeRider(npc, car, crowd.layouts.get(car), Hash.of(npc.seed, 5L), list).setState(Npc.State.RIDING);
               if (fadeIn) {
                  npc.alpha = npc.prevAlpha = 0.0F;
               }

               list.add(npc);
               manager.add(npc);
               placed[car]++;
               progress = true;
            }
         }
      }

      crowd.updateTransforms(cars);

      for (int carx = 0; carx < crowd.riders.size(); carx++) {
         for (Npc npc : crowd.riders.get(carx)) {
            crowd.updateRiderPose(npc, true);
         }
      }

      return crowd;
   }

   private void resumeRiders(VehicleExtension vehicle, ClientWorld world, CrowdManager manager, boolean fadeIn, boolean checkVisibility, int[] placed) {
      VehicleExtraData extra = vehicle.vehicleExtraData;
      List<Journey> back = manager.journeys()
         .takeAboard(this.vehicleId, this.departureIndex, extra.getThisRouteId(), extra.getPreviousPlatformId(), extra.getThisPlatformId());
      if (!back.isEmpty()) {
         for (Journey j : back) {
            int car = Math.max(0, Math.min(this.layouts.size() - 1, j.car));
            if (this.layouts.isEmpty()) {
               manager.journeys().giveBack(j, manager.tick());
            } else {
               TrainCrowd.CarLayout layout = this.layouts.get(car);
               List<Npc> list = this.riders.get(car);
               PositionAndRotation t = this.transform(car);
               boolean fade = fadeIn;
               if (checkVisibility && t != null) {
                  Vector centre = toWorld(t, 0.0, layout.floors.get(0)[4], 0.0);
                  Visibility.Result v = Visibility.check(world, centre.x, centre.y, centre.z);
                  if (v == Visibility.Result.VISIBLE) {
                     manager.journeys().giveBack(j, manager.tick());
                     continue;
                  }

                  fade = fadeIn || v == Visibility.Result.FAR;
               }

               if (list.size() >= layout.capacity + 2) {
                  manager.journeys().giveBack(j, manager.tick());
               } else {
                  Vector centre = t == null ? null : toWorld(t, 0.0, layout.floors.get(0)[4], 0.0);
                  if (centre == null ? manager.canSpawn() : manager.requestSlot(world, centre.x, centre.y, centre.z)) {
                     Npc npc = new Npc(j.seed);
                     npc.journey = j;
                     j.car = car;
                     j.phase = Journey.Phase.ABOARD;
                     j.suspendedTick = -1L;
                     Journey.Leg leg = j.current();
                     npc.destPlatform = leg == null ? 0L : leg.alightPlatform;
                     npc.transferAtDest = !j.lastLeg();
                     npc.mustLeave = false;
                     this.placeRider(npc, car, layout, Hash.of(npc.seed, 5L), list).setState(Npc.State.RIDING);
                     if (fade) {
                        npc.alpha = npc.prevAlpha = 0.0F;
                     }

                     list.add(npc);
                     manager.add(npc);
                     if (placed != null) {
                        placed[car]++;
                     }

                     this.updateRiderPose(npc, true);
                  } else {
                     manager.journeys().giveBack(j, manager.tick());
                  }
               }
            }
         }
      }
   }

   static double doorValue(VehicleExtension vehicle) {
      try {
         if (vehicle.persistentVehicleData != null) {
            return vehicle.persistentVehicleData.getDoorValue();
         }
      } catch (RuntimeException var2) {
      }

      return 0.0;
   }

   static boolean doorsOpen(VehicleExtension vehicle) {
      return doorValue(vehicle) > 0.001;
   }

   private Npc placeRider(Npc npc, int car, TrainCrowd.CarLayout layout, long seed, List<Npc> others) {
      double[] spot = randomFloorSpot(layout, seed, others, null);
      npc.train = this;
      npc.car = car;
      npc.setLocal(spot[0], spot[1], spot[2]);
      npc.targetLx = spot[0];
      npc.targetLy = spot[1];
      npc.targetLz = spot[2];
      npc.station = null;
      npc.node = null;
      npc.path = null;
      return npc;
   }

   static double[] randomFloorSpot(TrainCrowd.CarLayout layout, long seed, List<Npc> others, Npc self) {
      if (layout.floors.isEmpty()) {
         return new double[]{0.0, 1.0, 0.0};
      } else {
         double[] best = null;
         double bestScore = -1.0;

         for (int attempt = 0; attempt < 12; attempt++) {
            double[] candidate = rawFloorSpot(layout, Hash.of(seed, (long)attempt));
            double score = Double.MAX_VALUE;

            for (Npc other : others) {
               if (other != self && other.state != Npc.State.DONE && !other.fadingOut) {
                  double ox = other.targetLx - candidate[0];
                  double oz = other.targetLz - candidate[2];
                  score = Math.min(score, ox * ox + oz * oz);
                  ox = other.lx - candidate[0];
                  oz = other.lz - candidate[2];
                  score = Math.min(score, ox * ox + oz * oz);
               }
            }

            for (double[] d : layout.doors) {
               double ox = (d[0] + d[3]) / 2.0 - candidate[0];
               double oz = (d[2] + d[5]) / 2.0 - candidate[2];
               score = Math.min(score, (ox * ox + oz * oz) * 1.5);
            }

            if (score > bestScore) {
               bestScore = score;
               best = candidate;
            }

            if (score >= 0.36) {
               break;
            }
         }

         return best;
      }
   }

   private static double[] rawFloorSpot(TrainCrowd.CarLayout layout, long seed) {
      double pick = Hash.unit(seed, 1L) * layout.area;
      double[] box = layout.floors.get(layout.floors.size() - 1);

      for (double[] f : layout.floors) {
         double a = Math.max(0.01, (f[3] - f[0]) * (f[5] - f[2]));
         if (pick <= a) {
            box = f;
            break;
         }

         pick -= a;
      }

      double margin = 0.3;
      double minX = box[0] + margin;
      double maxX = box[3] - margin;
      double minZ = box[2] + margin;
      double maxZ = box[5] - margin;
      double x = maxX <= minX ? (box[0] + box[3]) / 2.0 : minX + (maxX - minX) * Hash.unit(seed, 2L);
      double z = maxZ <= minZ ? (box[2] + box[5]) / 2.0 : minZ + (maxZ - minZ) * Hash.unit(seed, 3L);
      return new double[]{x, box[4], z};
   }

   private static TrainCrowd.CarLayout layoutFor(VehicleExtension vehicle, VehicleCar car, int index, int total) {
      TrainCrowd.CarLayout layout = new TrainCrowd.CarLayout();
      VehicleResourceCache[] cache = new VehicleResourceCache[1];

      try {
         CustomResourceLoader.getVehicleById(vehicle.getTransportMode(), car.getVehicleId(), pair -> {
            if (pair != null && pair.left() != null) {
               cache[0] = ((VehicleResource)pair.left()).getCachedVehicleResource(index, total, false);
            }
         });
      } catch (RuntimeException var22) {
      }

      if (cache[0] != null) {
         ObjectListIterator area = cache[0].floors.iterator();

         while (area.hasNext()) {
            Box box = (Box)area.next();
            layout.floors.add(toArray(box));
         }

         area = cache[0].doorways.iterator();

         while (area.hasNext()) {
            Box box = (Box)area.next();
            layout.doors.add(toArray(box));
         }

         layout.fromModel = !layout.floors.isEmpty();
      }

      if (layout.floors.isEmpty()) {
         double hw = Math.max(0.5, car.getWidth() / 2.0 + 0.3);
         double hl = Math.max(0.5, car.getLength() / 2.0 - 0.5);
         layout.floors.add(new double[]{-hw, 0.0, -hl, hw, 0.0, hl});
      }

      if (layout.doors.isEmpty()) {
         double minX = Double.MAX_VALUE;
         double maxX = -Double.MAX_VALUE;
         double minZ = Double.MAX_VALUE;
         double maxZ = -Double.MAX_VALUE;
         double y = 0.0;

         for (double[] f : layout.floors) {
            minX = Math.min(minX, f[0]);
            maxX = Math.max(maxX, f[3]);
            minZ = Math.min(minZ, f[2]);
            maxZ = Math.max(maxZ, f[5]);
            y = f[4];
         }

         double length = maxZ - minZ;
         int doorsPerSide = Math.max(1, (int)Math.round(length / 6.0));

         for (int i = 0; i < doorsPerSide; i++) {
            double z = minZ + ((double)i + 0.5) * (length / (double)doorsPerSide);
            layout.doors.add(new double[]{maxX - 0.1, y, z - 0.7, maxX + 0.3, y, z + 0.7});
            layout.doors.add(new double[]{minX - 0.3, y, z - 0.7, minX + 0.1, y, z + 0.7});
         }

         layout.syntheticDoors = true;
      }

      double area = 0.0;

      for (double[] f : layout.floors) {
         area += Math.max(0.0, (f[3] - f[0]) * (f[5] - f[2]));
      }

      layout.area = Math.max(1.0, area);
      layout.capacity = DemandModel.capacity(layout.area);
      return layout;
   }

   private static double[] toArray(Box box) {
      return new double[]{box.getMinXMapped(), box.getMinYMapped(), box.getMinZMapped(), box.getMaxXMapped(), box.getMaxYMapped(), box.getMaxZMapped()};
   }

   private void refreshLayouts(
      VehicleExtension vehicle, ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars
   ) {
      for (int car = 0; car < this.layouts.size() && car < cars.size(); car++) {
         TrainCrowd.CarLayout old = this.layouts.get(car);
         if (!old.fromModel) {
            boolean busy = false;

            for (Npc npc : this.riders.get(car)) {
               if (npc.state != Npc.State.RIDING) {
                  busy = true;
                  break;
               }
            }

            if (!busy) {
               TrainCrowd.CarLayout fresh = layoutFor(vehicle, (VehicleCar)((ObjectObjectImmutablePair)cars.get(car)).left(), car, cars.size());
               if (fresh.fromModel) {
                  this.layouts.set(car, fresh);
                  List<Npc> list = this.riders.get(car);
                  List<Npc> placed = new ArrayList<>();

                  for (Npc npcx : list) {
                     double[] spot = randomFloorSpot(fresh, Hash.of(npcx.seed, 5L), placed, npcx);
                     npcx.setLocal(spot[0], spot[1], spot[2]);
                     npcx.targetLx = spot[0];
                     npcx.targetLy = spot[1];
                     npcx.targetLz = spot[2];
                     placed.add(npcx);
                     this.updateRiderPose(npcx, true);
                  }
               }
            }
         }
      }
   }

   public void updateTransforms(ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars) {
      this.transforms.clear();
      ObjectListIterator var2 = cars.iterator();

      while (var2.hasNext()) {
         ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>> car = (ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>)var2.next();
         this.transforms.add(this.carTransform(car));
      }
   }

   private PositionAndRotation carTransform(ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>> car) {
      ObjectArrayList<PositionAndRotation> bogies = new ObjectArrayList();
      ObjectListIterator var3 = ((ObjectArrayList)car.right()).iterator();

      while (var3.hasNext()) {
         ObjectObjectImmutablePair<Vector, Vector> bogie = (ObjectObjectImmutablePair<Vector, Vector>)var3.next();
         bogies.add(new PositionAndRotation((Vector)bogie.left(), (Vector)bogie.right(), true));
      }

      return new PositionAndRotation(bogies, (VehicleCar)car.left(), this.hasPitch);
   }

   public PositionAndRotation transform(int car) {
      return car >= 0 && car < this.transforms.size() ? this.transforms.get(car) : null;
   }

   public static Vector toWorld(PositionAndRotation t, double lx, double ly, double lz) {
      return (Vector)t.transformForwards(new Vector(lx, ly, lz), (v, a) -> v.rotateX((double)a), (v, a) -> v.rotateY((double)a), (v, x, y, z) -> v.add(x, y, z));
   }

   public static Vector toLocal(PositionAndRotation t, double wx, double wy, double wz) {
      Vector d = new Vector(wx - t.position.x, wy - t.position.y, wz - t.position.z);
      return d.rotateY(-t.yaw).rotateX(-t.pitch);
   }

   public static float carYaw(PositionAndRotation t) {
      return (float)(-Math.toDegrees(t.yaw));
   }

   void updateRiderPose(Npc npc, boolean snap) {
      PositionAndRotation t = this.transform(npc.car);
      if (t != null) {
         Vector w = toWorld(t, npc.lx, npc.ly, npc.lz);
         if (snap) {
            npc.teleport(w.x, w.y, w.z);
            npc.yaw = npc.prevYaw = Npc.wrap(carYaw(t) + (float)(Hash.unit(npc.seed, 154L) * 360.0));
         } else {
            npc.x = w.x;
            npc.y = w.y;
            npc.z = w.z;
         }
      }
   }

   public void tick(
      VehicleExtension vehicle,
      ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars,
      ClientWorld world,
      CrowdManager manager
   ) {
      this.updateTransforms(cars);
      if (!this.disposed) {
         this.refreshLayouts(vehicle, cars);
      }

      VehicleExtraData extra = vehicle.vehicleExtraData;
      if (extra.getThisRouteId() != 0L) {
         this.lastRouteId = extra.getThisRouteId();
      }

      this.state = stateOf(vehicle);
      boolean inService = this.state == ServiceRules.TrainState.IN_SERVICE;
      if (!this.disposed && inService && manager.journeys().size() > 0 && manager.tick() - this.lastResumeTick >= 40L) {
         this.lastResumeTick = manager.tick();
         this.resumeRiders(vehicle, world, manager, false, true, null);
      }

      double doorValue = this.disposed ? 0.0 : doorValue(vehicle);
      this.lastDoorValue = doorValue;
      boolean doorsOpen = doorValue > 0.001;
      this.doorTargetOpen = !this.disposed && extra.getDoorMultiplier() > 0;
      boolean doorsUsable = doorsOpen && this.doorTargetOpen;
      Platform platform = doorsOpen ? this.findPlatform(extra, cars) : null;
      boolean doorsJustClosed = false;
      if (platform != null) {
         if (platform.getId() != this.currentPlatform) {
            this.currentPlatform = platform.getId();
            this.doorOpenTicks = 0;
            this.exchangeTick = -1;
         }

         this.doorOpenTicks++;
      } else {
         if (this.currentPlatform != 0L) {
            doorsJustClosed = true;
            StationCrowd station = manager.stationOf(this.currentPlatform);
            if (station != null) {
               PlatformCrowd pc = station.platform(this.currentPlatform);
               if (pc != null) {
                  pc.trainDeparted(manager.tick());
               }
            }
         }

         this.currentPlatform = 0L;
         this.doorOpenTicks = 0;
         this.exchangeTick = -1;
         this.lastExchangedPlatform = 0L;
      }

      for (int car = 0; car < this.riders.size(); car++) {
         PositionAndRotation t = this.transform(car);
         List<Npc> list = this.riders.get(car);
         TrainCrowd.CarLayout layout = this.layouts.get(car);

         for (int i = list.size() - 1; i >= 0; i--) {
            Npc npc = list.get(i);
            switch (npc.state) {
               case DONE:
                  list.remove(i);
                  continue;
               case BOARD_STEP:
                  this.tickBoardStep(npc, list);
                  break;
               case ALIGHT_TO_DOOR:
               case BOARD_TO_SPOT:
                  if (npc.reactionTicks > 0) {
                     npc.reactionTicks--;
                     npc.walking = false;
                     npc.moveSpeed = 0.0;
                     this.updateRiderPose(npc, false);
                  } else {
                     boolean arrived = this.moveLocal(npc, list, layout);
                     if (arrived && npc.state == Npc.State.ALIGHT_TO_DOOR && t != null && npc.target != null && doorsUsable) {
                        Vector w = toWorld(t, npc.lx, npc.ly, npc.lz);
                        npc.x = w.x;
                        npc.y = w.y;
                        npc.z = w.z;
                        npc.segFromX = w.x;
                        npc.segFromY = w.y;
                        npc.segFromZ = w.z;
                        npc.segToX = npc.target.cx();
                        npc.segToY = npc.target.surfaceY;
                        npc.segToZ = npc.target.cz();
                        npc.segProgress = 0.0;
                        npc.curSpeed = Math.min(npc.curSpeed, CrowdConfig.get().walkTick());
                        npc.node = npc.target;
                        npc.train = null;
                        npc.setState(Npc.State.ALIGHT_STEP);
                        list.remove(i);
                        continue;
                     }

                     if (arrived) {
                        npc.setState(Npc.State.RIDING);
                     } else if (npc.state == Npc.State.ALIGHT_TO_DOOR && !doorsUsable) {
                        npc.targetLx = npc.lx;
                        npc.targetLz = npc.lz;
                        npc.setState(Npc.State.RIDING);
                     }

                     double px = npc.x;
                     double pz = npc.z;
                     this.updateRiderPose(npc, false);
                     if (npc.moveSpeed > 0.004) {
                        npc.face(npc.x - px, npc.z - pz);
                     }
                  }
                  break;
               case RIDING:
                  if (t != null) {
                     float target;
                     if (npc.preparedFor != 0L && npc.preparedFor == vehicle.vehicleExtraData.getThisPlatformId()) {
                        Vector a = toWorld(t, npc.lx, npc.ly, npc.lz);
                        Vector b = toWorld(t, npc.lx + (double)(npc.lx >= 0.0 ? 1 : -1), npc.ly, npc.lz);
                        target = (float)Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
                     } else {
                        target = Npc.wrap(carYaw(t) + (float)(Hash.unit(npc.seed, 154L) * 360.0));
                     }

                     npc.yaw = Npc.wrap(npc.yaw + Math.max(-6.0F, Math.min(6.0F, Npc.wrap(target - npc.yaw))));
                  }

                  npc.rollIdle();
                  npc.walking = false;
                  npc.moveSpeed = 0.0;
                  npc.curSpeed = 0.0;
                  this.updateRiderPose(npc, false);
                  break;
               default:
                  list.remove(i);
                  continue;
            }

            if (npc.fadingOut) {
               npc.alpha = Math.max(0.0F, npc.alpha - 0.1F);
               if (npc.alpha <= 0.0F) {
                  npc.setState(Npc.State.DONE);
                  list.remove(i);
               }
            } else if (npc.alpha < 1.0F) {
               npc.alpha = Math.min(1.0F, npc.alpha + 0.1F);
            }
         }
      }

      if (!this.disposed) {
         boolean opening = platform != null && extra.getDoorMultiplier() > 0;
         if (platform != null && this.exchangeTick < 0 && opening && doorValue >= 0.9 && platform.getId() != this.lastExchangedPlatform) {
            this.lastExchangedPlatform = platform.getId();
            this.exchangeTick = this.doorOpenTicks;
            this.exchange(vehicle, platform, world, manager);
         } else if (platform != null && this.exchangeTick >= 0 && this.doorOpenTicks > this.exchangeTick && opening) {
            int sinceExchange = this.doorOpenTicks - this.exchangeTick;
            if (this.lastContinues && inService && sinceExchange % 10 == 0) {
               this.lateBoard(platform, world, manager);
            }

            if (sinceExchange == 30
               && this.lastContinues
               && Hash.unit(this.sidingId, this.departureIndex, platform.getId(), 28L) < CrowdConfig.get().latecomerChance) {
               StationCrowd station = manager.stationOf(platform.getId());
               PlatformCrowd pc = station != null && station.graph() != null ? station.platform(platform.getId()) : null;
               if (pc != null && this.lateCells != null) {
                  List<NavNode> all = new ArrayList<>();

                  for (List<NavNode> l : this.lateCells) {
                     all.addAll(l);
                  }

                  pc.spawnLatecomer(world, manager, station.graph(), all, this.lateRouteId, this.lateAhead);
               }
            }
         }

         if (platform == null) {
            this.lateDoors = null;
            this.lateCells = null;
            this.lateWanted = null;
            if (vehicle.getSpeed() > 0.001) {
               this.prepareToAlight(vehicle);
               long next = vehicle.vehicleExtraData.getThisPlatformId();
               StationCrowd station = next == 0L ? null : manager.stationOf(next);
               PlatformCrowd pc = station != null && station.graph() != null ? station.platform(next) : null;
               if (pc != null) {
                  MinecraftClientData data = MinecraftClientData.getInstance();
                  Platform p = data == null ? null : (Platform)data.platformIdMap.get(next);
                  Vector head = headPosition(cars);
                  if (p != null && head != null) {
                     Position mid = p.getMidPosition();
                     double dx = head.x - ((double)mid.getX() + 0.5);
                     double dz = head.z - ((double)mid.getZ() + 0.5);
                     if (dx * dx + dz * dz < 3600.0) {
                        pc.stepBackFromEdge(this.vehicleId, station.graph());
                     }
                  }
               }
            }
         }

         if (this.flushRiders) {
            if (doorsJustClosed) {
               for (List<Npc> list : this.riders) {
                  for (Npc npc : list) {
                     if (npc.mustLeave && npc.state != Npc.State.DONE) {
                        parkOrFinish(npc, manager);
                        npc.fadingOut = true;
                     }
                  }
               }

               this.flushRiders = false;
               this.exchangedThisTrip = vehicle.vehicleExtraData.getNextPlatformId() != 0L;
            } else {
               for (List<Npc> list : this.riders) {
                  for (Npc npcx : list) {
                     if (npcx.mustLeave && npcx.state == Npc.State.RIDING && !npcx.fadingOut) {
                        Visibility.Result v = Visibility.check(world, npcx.x, npcx.y, npcx.z);
                        if (v == Visibility.Result.HIDDEN) {
                           parkOrFinish(npcx, manager);
                           npcx.setState(Npc.State.DONE);
                        } else if (v == Visibility.Result.FAR) {
                           parkOrFinish(npcx, manager);
                           npcx.fadingOut = true;
                        }
                     }
                  }
               }
            }
         }

         if (!this.exchangedThisTrip && platform == null && currentLoadKey(vehicle) == 0L && this.count() > 0) {
            this.fadeAllRiders();
         }

         // Nobody rides a train out of service or a freight one. Moving with its doors shut: people had their stop.
         if (!inService && platform == null && vehicle.getSpeed() > 0.001 && this.count() > 0) {
            this.fadeAllRiders();
         }
      }
   }

   private void fadeAllRiders() {
      for (List<Npc> list : this.riders) {
         for (Npc npc : list) {
            if (npc.state != Npc.State.DONE) {
               Journey j = npc.journey;
               if (j != null && j.phase == Journey.Phase.ABOARD) {
                  j.vehicleId = 0L;
                  manager().journeys().giveBack(j, manager().tick());
                  npc.journey = null;
               }

               npc.fadingOut = true;
            }
         }
      }
   }

   private static CrowdManager manager() {
      return CrowdManager.get();
   }

   private static void parkOrFinish(Npc npc, CrowdManager manager) {
      Journey j = npc.journey;
      if (j != null) {
         Journey.Leg next = j.next();
         if (next == null) {
            npc.finishJourney();
         } else {
            j.leg++;
            j.phase = Journey.Phase.WAITING;
            j.waitPlatform = next.boardPlatform;
            j.vehicleId = 0L;
            manager.journeys().giveBack(j, manager.tick());
            npc.journey = null;
         }
      }
   }

   private boolean moveLocal(Npc npc, List<Npc> list, TrainCrowd.CarLayout layout) {
      double dx = npc.targetLx - npc.lx;
      double dz = npc.targetLz - npc.lz;
      double dist = Math.sqrt(dx * dx + dz * dz);
      if (dist <= 0.03) {
         npc.lx = npc.targetLx;
         npc.lz = npc.targetLz;
         npc.ly = npc.targetLy;
         npc.moveSpeed = 0.0;
         npc.curSpeed = 0.0;
         npc.walking = false;
         npc.blockedTicks = 0;
         return true;
      } else {
         double dirX = dx / dist;
         double dirZ = dz / dist;
         CrowdConfig cfg = CrowdConfig.get();
         double maxSpeed = cfg.walkSpeed * npc.speedFactor * cfg.carFactor / 20.0;
         boolean squeeze = npc.squeezing;
         double personal = squeeze ? 0.3 : 0.5;
         double slow = 1.0;
         double pushX = 0.0;
         double pushZ = 0.0;

         for (Npc other : list) {
            if (other != npc && other.state != Npc.State.DONE && !other.fadingOut) {
               double ox = other.lx - npc.lx;
               double oz = other.lz - npc.lz;
               double d2 = ox * ox + oz * oz;
               if (!(d2 > 1.2100000000000002)) {
                  if (d2 < 1.0E-6) {
                     double a = Hash.unit(npc.seed, 94L) * Math.PI * 2.0;
                     pushX += Math.cos(a) * 0.6;
                     pushZ += Math.sin(a) * 0.6;
                  } else {
                     double d = Math.sqrt(d2);
                     double nx = ox / d;
                     double nz = oz / d;
                     if (d < personal) {
                        double f = (personal - d) / personal;
                        pushX -= nx * f * 1.2;
                        pushZ -= nz * f * 1.2;
                     }

                     double along = nx * dirX + nz * dirZ;
                     if (along > 0.55 && d < 1.0) {
                        boolean sameWay = other.moveSpeed > 0.004 && other.moveDirX * dirX + other.moveDirZ * dirZ > 0.5;
                        double factor = Math.max(0.0, d - personal) / (1.0 - personal);
                        if (sameWay) {
                           factor = Math.max(factor, Math.min(1.0, other.curSpeed / Math.max(1.0E-6, maxSpeed) * 0.95));
                        }

                        if (squeeze && other.state == Npc.State.RIDING) {
                           factor = Math.max(factor, 0.45);
                        }

                        slow = Math.min(slow, Math.min(1.0, factor));
                        double perpDot = ox * -dirZ + oz * dirX;
                        double side = Math.abs(perpDot) < 0.05 ? (double)((npc.seed & 1L) == 0L ? 1 : -1) : (double)(perpDot > 0.0 ? -1 : 1);
                        double w = (sameWay ? 0.35 : 0.7) * (1.0 - Math.min(1.0, factor));
                        pushX += -dirZ * side * w;
                        pushZ += dirX * side * w;
                     }
                  }
               }
            }
         }

         double vx = dirX * slow + pushX;
         double vz = dirZ * slow + pushZ;
         double vLen = Math.sqrt(vx * vx + vz * vz);
         double targetSpeed = vLen < 1.0E-4 ? 0.0 : maxSpeed * Math.min(1.0, vLen);
         targetSpeed = Math.min(targetSpeed, Math.max(dist, 0.02));
         npc.curSpeed = npc.curSpeed + Math.max(-cfg.deceleration(), Math.min(cfg.acceleration(), targetSpeed - npc.curSpeed));
         if (npc.curSpeed < 0.0) {
            npc.curSpeed = 0.0;
         }

         double ux = vLen < 1.0E-4 ? dirX : vx / vLen;
         double uz = vLen < 1.0E-4 ? dirZ : vz / vLen;
         double stepX = ux * npc.curSpeed;
         double stepZ = uz * npc.curSpeed;
         boolean moved = false;
         if (npc.curSpeed > 1.0E-5) {
            if (layout.inside(npc.lx + stepX, npc.lz + stepZ, 0.15)) {
               moved = true;
            } else {
               double straight = Math.min(npc.curSpeed, maxSpeed * slow);
               stepX = dirX * straight;
               stepZ = dirZ * straight;
               if (straight > 1.0E-5 && layout.inside(npc.lx + stepX, npc.lz + stepZ, 0.15)) {
                  npc.curSpeed = straight;
                  moved = true;
               } else if (straight > 1.0E-5) {
                  npc.curSpeed = straight;
                  moved = true;
               }
            }
         }

         if (moved) {
            npc.lx += stepX;
            npc.lz += stepZ;
            double stepLen = Math.sqrt(stepX * stepX + stepZ * stepZ);
            npc.ly = npc.ly + (npc.targetLy - npc.ly) * Math.min(1.0, stepLen / dist);
            npc.moveSpeed = stepLen;
            npc.walking = stepLen > 0.004;
            if (stepLen > 1.0E-6) {
               npc.moveDirX = stepX / stepLen;
               npc.moveDirZ = stepZ / stepLen;
            }
         } else {
            npc.moveSpeed = 0.0;
            npc.walking = false;
         }

         npc.updateBlocked(slow < 0.25, 60);
         double rx = npc.targetLx - npc.lx;
         double rz = npc.targetLz - npc.lz;
         if (rx * rx + rz * rz <= 0.0025000000000000005 || rx * rx + rz * rz <= 0.36 && npc.blockedTicks > 60) {
            if (rx * rx + rz * rz <= 0.0025000000000000005) {
               npc.lx = npc.targetLx;
               npc.lz = npc.targetLz;
            } else {
               npc.targetLx = npc.lx;
               npc.targetLz = npc.lz;
            }

            npc.ly = npc.targetLy;
            return true;
         } else {
            return false;
         }
      }
   }

   private Platform findPlatform(
      VehicleExtraData extra, ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars
   ) {
      MinecraftClientData data = MinecraftClientData.getInstance();
      Vector head = headPosition(cars);
      if (data != null && head != null) {
         long[] candidates = new long[]{extra.getThisPlatformId(), extra.getNextPlatformId(), extra.getPreviousPlatformId()};
         double reach = extra.getTotalVehicleLength() + 40.0;
         Platform best = null;
         double bestD = reach * reach;

         for (long id : candidates) {
            Platform p = id == 0L ? null : (Platform)data.platformIdMap.get(id);
            if (p != null) {
               double d = platformDistanceSq(p, head);
               if (d < bestD) {
                  bestD = d;
                  best = p;
               }
            }
         }

         if (best != null) {
            return best;
         } else {
            double near = extra.getTotalVehicleLength() / 2.0 + 12.0;
            bestD = near * near;
            ObjectIterator var21 = data.platforms.iterator();

            while (var21.hasNext()) {
               Platform p = (Platform)var21.next();
               double d = platformDistanceSq(p, head);
               if (d < bestD) {
                  bestD = d;
                  best = p;
               }
            }

            return best;
         }
      } else {
         return null;
      }
   }

   private static double platformDistanceSq(Platform p, Vector head) {
      Position mid = p.getMidPosition();
      double dx = (double)mid.getX() + 0.5 - head.x;
      double dy = (double)mid.getY() - head.y;
      double dz = (double)mid.getZ() + 0.5 - head.z;
      return dx * dx + dz * dz + dy * dy * 4.0;
   }

   private void exchange(VehicleExtension vehicle, Platform platform, ClientWorld world, CrowdManager manager) {
      VehicleExtraData extra = vehicle.vehicleExtraData;
      StationCrowd station = manager.stationOf(platform.getId());
      PlatformCrowd platformCrowd = station == null ? null : station.platform(platform.getId());
      boolean graphReady = station != null && station.graph() != null;
      long stopKey = platform.getId();
      boolean inService = this.state == ServiceRules.TrainState.IN_SERVICE;
      boolean terminating = !inService || isTerminus(extra, platform);
      boolean continues = inService && extra.getNextPlatformId() != 0L && (!terminating || extra.getNextPlatformId() == stopKey);
      if (continues && terminating) {
         long nextRouteId = extra.getNextRouteId() == 0L ? extra.getThisRouteId() : extra.getNextRouteId();
         if (MtrAccess.isFreightRoute(nextRouteId)) {
            continues = false;
         }
      }

      double alightRatio = terminating ? 1.0 : DemandModel.alightRatio(platform, this.sidingId, this.departureIndex);
      double demand = DemandModel.timeDemand(world.getTimeOfDay())
         * DemandModel.stationWeight(DemandModel.stationOf(platform))
         * MtrAccess.service(MinecraftClientData.getInstance(), stopKey).typeWeight;
      this.exchangedThisTrip = true;
      if (terminating) {
         this.flushRiders = true;
      }

      this.lastContinues = continues;
      this.lastExchangeNote = (terminating ? "terminus" : "intermediate stop")
         + (continues ? ", continues to " + extra.getNextPlatformId() : ", back to the depot")
         + " (MTR isTerminating "
         + extra.getIsTerminating()
         + ", next platform "
         + extra.getNextPlatformId()
         + ")";
      MinecraftClientData data = MinecraftClientData.getInstance();
      List<Long> thisRoute = MtrAccess.routePlatformIds(data, extra.getThisRouteId());
      int here = thisRoute.indexOf(stopKey);
      List<Long> fromHere = here < 0 ? null : thisRoute.subList(here, thisRoute.size());
      List<Long> ahead = here < 0 ? null : thisRoute.subList(here + 1, thisRoute.size());
      long boardRouteId = extra.getThisRouteId();
      List<Long> boardAhead = ahead;
      if (terminating && continues) {
         long next = extra.getNextRouteId();
         List<Long> nextRoute = MtrAccess.routePlatformIds(data, next == 0L ? extra.getThisRouteId() : next);
         int idx = nextRoute.indexOf(stopKey);
         boardAhead = nextRoute.isEmpty() ? null : nextRoute.subList(idx + 1, nextRoute.size());
         boardRouteId = next == 0L ? extra.getThisRouteId() : next;
      }

      boolean planned = fromHere != null;
      boolean debug = CrowdConfig.get().debugExchange;
      boolean verbose = debug || DebugRecorder.get().active();
      StringBuilder log = verbose ? new StringBuilder() : null;
      List<NavNode> edges = graphReady ? station.graph().platformEdges(platform.getId()) : Collections.emptyList();
      if (log != null) {
         log.append("[MAGIC passengers] exchange vehicle ")
            .append(this.vehicleId)
            .append(" at platform ")
            .append(stopKey)
            .append(" (station ")
            .append(station == null ? "none" : String.valueOf(station.id))
            .append(", graph ")
            .append(graphReady ? "ready" : "MISSING")
            .append(", platformCrowd ")
            .append(platformCrowd == null ? "MISSING" : platformCrowd.waiting().size() + " waiting")
            .append(", edge cells ")
            .append(edges.size())
            .append(", doorValue ")
            .append(String.format("%.2f", this.lastDoorValue))
            .append(", terminating ")
            .append(terminating)
            .append(", continues ")
            .append(continues)
            .append(", route ")
            .append(extra.getThisRouteId())
            .append(" stop index ")
            .append(here)
            .append(", thisPlatform ")
            .append(extra.getThisPlatformId())
            .append(")");
      }

      int cars = this.riders.size();
      List<List<double[]>> usableDoorsPerCar = new ArrayList<>();
      List<List<NavNode>> doorCellsPerCar = new ArrayList<>();
      int[] wanted = new int[cars];

      for (int car = 0; car < cars; car++) {
         TrainCrowd.CarLayout layout = this.layouts.get(car);
         PositionAndRotation t = this.transform(car);
         List<Npc> list = this.riders.get(car);
         List<double[]> usableDoors = new ArrayList<>();
         List<NavNode> doorCells = new ArrayList<>();
         if (t != null && graphReady) {
            matchDoors(world, t, layout, edges, usableDoors, doorCells);
         }

         usableDoorsPerCar.add(usableDoors);
         doorCellsPerCar.add(doorCells);
         if (log != null) {
            int side = 0;

            for (double[] d : layout.doors) {
               if (Math.abs((d[0] + d[3]) / 2.0) >= 0.5) {
                  side++;
               }
            }

            log.append("\n  car ")
               .append(car)
               .append(": transform ")
               .append(t == null ? "MISSING" : "ok")
               .append(", layout ")
               .append(layout.fromModel ? "model" : "flat")
               .append(", doorways ")
               .append(layout.doors.size())
               .append(" (side ")
               .append(side)
               .append(layout.syntheticDoors ? ", synthetic" : "")
               .append(")")
               .append(", usable doors ")
               .append(usableDoors.size())
               .append(", riders ")
               .append(list.size());
         }

         if (platformCrowd != null && !doorCells.isEmpty()) {
            platformCrowd.makeRoom(doorCells, station.graph(), manager.tick());
            platformCrowd.faceDoors(doorCells);
         }

         List<Npc> onboard = new ArrayList<>();

         for (Npc npc : list) {
            if (npc.state == Npc.State.BOARD_TO_SPOT && !npc.fadingOut) {
               npc.targetLx = npc.lx;
               npc.targetLz = npc.lz;
               npc.setState(Npc.State.RIDING);
            }

            if (npc.state == Npc.State.RIDING && !npc.fadingOut) {
               onboard.add(npc);
            }
         }

         if (terminating) {
            for (Npc npc : onboard) {
               npc.mustLeave = true;
            }
         }

         int leaving;
         if (planned && !terminating) {
            for (Npc npc : onboard) {
               if (npc.destPlatform == 0L) {
                  npc.destPlatform = DemandModel.chooseDestination(npc.seed, extra.getThisRouteId(), fromHere, world.getTimeOfDay());
                  npc.transferAtDest = DemandModel.transfersAt(npc.seed, npc.destPlatform);
               }
            }

            List<Npc> off = new ArrayList<>();
            List<Npc> stay = new ArrayList<>();

            for (Npc npcx : onboard) {
               if (npcx.destPlatform != stopKey && ahead.contains(npcx.destPlatform)) {
                  stay.add(npcx);
               } else {
                  off.add(npcx);
               }
            }

            leaving = off.size();
            onboard = off;
            off.addAll(stay);
         } else {
            onboard.sort(Comparator.comparingLong(n -> Hash.of(n.seed, stopKey, 167L)));
            leaving = terminating ? onboard.size() : (int)Math.round((double)onboard.size() * alightRatio);
         }

         int left = 0;
         if (!usableDoors.isEmpty()) {
            int[] doorLoad = new int[usableDoors.size()];

            for (int i = 0; i < leaving && i < onboard.size(); i++) {
               Npc npcxx = onboard.get(i);
               int door = pickDoor(usableDoors, doorLoad, npcxx.lx, npcxx.lz);
               doorLoad[door]++;
               double[] dx = usableDoors.get(door);
               npcxx.targetLx = dx[0];
               npcxx.targetLy = dx[1];
               npcxx.targetLz = dx[2];
               npcxx.target = doorCells.get(door);
               npcxx.station = station;
               npcxx.platformId = platform.getId();
               npcxx.blockedTicks = 0;
               npcxx.reactionTicks = Hash.nextInt(Hash.of(npcxx.seed, stopKey, 46L), 14);
               npcxx.setState(Npc.State.ALIGHT_TO_DOOR);
               left++;
            }
         } else if (debug) {
            log.append(", NO USABLE DOOR: ").append(leaving).append(" would alight invisibly");
         } else {
            if (log != null) {
               log.append(", NO USABLE DOOR: ").append(leaving).append(" alight unseen (planned trips stay aboard)");
            }

            for (int i = 0; i < leaving && i < onboard.size(); i++) {
               Npc npcxx = onboard.get(i);
               if (npcxx.journey == null) {
                  Visibility.Result v = Visibility.check(world, npcxx.x, npcxx.y, npcxx.z);
                  if (v == Visibility.Result.HIDDEN) {
                     npcxx.setState(Npc.State.DONE);
                     left++;
                  } else if (v == Visibility.Result.FAR) {
                     npcxx.fadingOut = true;
                     left++;
                  }
               }
            }
         }

         if (continues) {
            int target = DemandModel.occupancy(this.sidingId, this.departureIndex, stopKey, car, layout.capacity, demand);
            int staying = terminating ? 0 : onboard.size() - left;
            wanted[car] = Math.max(0, Math.min(layout.capacity - staying, target - staying));
            if (log != null) {
               log.append(", alighting ").append(left).append("/").append(leaving).append(", target ").append(target).append(", wanted ").append(wanted[car]);
            }
         }
      }

      List<int[]> doorLoadPerCar = new ArrayList<>();

      for (int car = 0; car < cars; car++) {
         doorLoadPerCar.add(new int[doorCellsPerCar.get(car).size()]);
      }

      int[] boarding = new int[cars];
      boolean progress = platformCrowd != null;

      while (progress) {
         progress = false;

         for (int car = 0; car < cars; car++) {
            if (wanted[car] > 0 && !doorCellsPerCar.get(car).isEmpty()) {
               List<double[]> usableDoorsx = usableDoorsPerCar.get(car);
               List<NavNode> doorCellsx = doorCellsPerCar.get(car);
               Npc npcxx = platformCrowd.takeBoarder(doorCellsx, 10.0, Hash.of(this.sidingId, this.departureIndex, stopKey), boardRouteId, boardAhead, false);
               if (npcxx != null) {
                  progress = true;
                  if (this.boardOne(
                     npcxx,
                     car,
                     usableDoorsx,
                     doorCellsx,
                     doorLoadPerCar.get(car),
                     platform,
                     station,
                     platformCrowd,
                     boardRouteId,
                     boardAhead,
                     world.getTimeOfDay(),
                     stopKey
                  )) {
                     wanted[car]--;
                     boarding[car]++;
                  }
               }
            }
         }
      }

      progress = platformCrowd != null && continues;

      while (progress) {
         progress = false;

         for (int carx = 0; carx < cars; carx++) {
            if (!doorCellsPerCar.get(carx).isEmpty() && this.riders.get(carx).size() + boarding[carx] < this.layouts.get(carx).capacity) {
               Npc npcxx = platformCrowd.takeBoarder(
                  doorCellsPerCar.get(carx), 10.0, Hash.of(this.sidingId, this.departureIndex, stopKey), boardRouteId, boardAhead, true
               );
               if (npcxx != null) {
                  progress = true;
                  if (this.boardOne(
                     npcxx,
                     carx,
                     usableDoorsPerCar.get(carx),
                     doorCellsPerCar.get(carx),
                     doorLoadPerCar.get(carx),
                     platform,
                     station,
                     platformCrowd,
                     boardRouteId,
                     boardAhead,
                     world.getTimeOfDay(),
                     stopKey
                  )) {
                     boarding[carx]++;
                  }
               }
            }
         }
      }

      this.lateDoors = usableDoorsPerCar;
      this.lateCells = doorCellsPerCar;
      this.lateWanted = wanted;
      this.lateStopKey = stopKey;
      this.lateRouteId = boardRouteId;
      this.lateAhead = boardAhead;
      if (platformCrowd != null) {
         platformCrowd.exchangeHappened(manager.tick());
      }

      if (log != null) {
         int boarded = 0;

         for (int carxx = 0; carxx < cars; carxx++) {
            boarded += ((int[])doorLoadPerCar.get(carxx)).length == 0 ? 0 : Arrays.stream(doorLoadPerCar.get(carxx)).sum();
         }

         log.append("\n  boarded from the platform: ")
            .append(boarded)
            .append(", still wanted: ")
            .append(Arrays.toString(wanted))
            .append(debug ? " (no top-up: debugExchange)" : "");
         if (debug) {
            MagicPassengersClient.LOGGER.info(log.toString());
         }

         DebugRecorder.get().event("exchange", log.toString());
         if (debug) {
            return;
         }
      }

      if (!graphReady || platformCrowd == null) {
         for (int carxx = 0; carxx < cars; carxx++) {
            PositionAndRotation tx = this.transform(carxx);
            if (wanted[carxx] > 0 && tx != null) {
               Vector centre = toWorld(tx, 0.0, this.layouts.get(carxx).floors.get(0)[4], 0.0);
               Visibility.Result v = Visibility.check(world, centre.x, centre.y, centre.z);
               if (v != Visibility.Result.VISIBLE) {
                  List<Npc> listx = this.riders.get(carxx);
                  TrainCrowd.CarLayout layoutx = this.layouts.get(carxx);
                  int topUp = wanted[carxx];

                  for (int ix = 0; ix < topUp && manager.requestSlot(world, centre.x, centre.y, centre.z); ix++) {
                     wanted[carxx]--;
                     Npc npcxx = new Npc(Hash.of(this.sidingId, this.departureIndex, stopKey, (long)carxx, (long)ix, 11L));
                     this.placeRider(npcxx, carxx, layoutx, Hash.of(npcxx.seed, 5L), listx).setState(Npc.State.RIDING);
                     npcxx.mustLeave = false;
                     npcxx.destPlatform = boardAhead == null ? 0L : DemandModel.chooseDestination(npcxx.seed, boardRouteId, boardAhead, world.getTimeOfDay());
                     npcxx.transferAtDest = npcxx.destPlatform != 0L && DemandModel.transfersAt(npcxx.seed, npcxx.destPlatform);
                     if (v == Visibility.Result.FAR) {
                        npcxx.alpha = npcxx.prevAlpha = 0.0F;
                     }

                     listx.add(npcxx);
                     manager.add(npcxx);
                     this.updateRiderPose(npcxx, true);
                  }
               }
            }
         }
      }
   }

   /** Sends a waiting person to a door. False if there is no way to it: the person goes on waiting. */
   private boolean boardOne(
      Npc npc,
      int car,
      List<double[]> usableDoors,
      List<NavNode> doorCells,
      int[] doorLoad,
      Platform platform,
      StationCrowd station,
      PlatformCrowd platformCrowd,
      long routeId,
      List<Long> ahead,
      long timeOfDay,
      long stopKey
   ) {
      int door = 0;
      double bestD = Double.MAX_VALUE;

      for (int k = 0; k < doorCells.size(); k++) {
         double d = Math.sqrt(doorCells.get(k).horizontalDistanceSq(npc.x, npc.z)) + 0.8 * (double)doorLoad[k];
         if (d < bestD) {
            bestD = d;
            door = k;
         }
      }

      List<NavNode> path = station.graph().findPathTo(npc.node, doorCells.get(door), true, 6000);
      if (path == null) {
         // Never offered this train again: the loops in exchange() would pick the same person for ever.
         npc.unreachableStop = Hash.of(this.sidingId, this.departureIndex, stopKey);
         platformCrowd.giveBack(npc);
         npc.target = npc.node;
         npc.path = null;
         npc.setState(Npc.State.WALKING);
         return false;
      }

      doorLoad[door]++;
      double[] d = usableDoors.get(door);
      TrainCrowd.CarLayout layout = this.layouts.get(car);
      List<Npc> list = this.riders.get(car);
      double[] spot = randomFloorSpot(layout, Hash.of(npc.seed, stopKey, 91L), list, npc);
      npc.train = this;
      npc.car = car;
      npc.mustLeave = false;
      npc.queueCell = null;
      npc.preparedFor = 0L;
      Journey.Leg leg = npc.journey == null ? null : npc.journey.current();
      if (leg != null && ahead != null && ahead.contains(leg.alightPlatform)) {
         npc.destPlatform = leg.alightPlatform;
         npc.transferAtDest = !npc.journey.lastLeg();
         npc.journey.phase = Journey.Phase.ABOARD;
         npc.journey.vehicleId = this.vehicleId;
         npc.journey.departureIndex = this.departureIndex;
         npc.journey.car = car;
      } else {
         npc.destPlatform = ahead == null ? 0L : DemandModel.chooseDestination(npc.seed, routeId, ahead, timeOfDay);
         npc.transferAtDest = npc.destPlatform != 0L && DemandModel.transfersAt(npc.seed, npc.destPlatform);
         if (npc.journey != null) {
            npc.journey.phase = Journey.Phase.ABOARD;
            npc.journey.vehicleId = this.vehicleId;
            npc.journey.departureIndex = this.departureIndex;
            npc.journey.car = car;
         }
      }

      npc.targetLx = spot[0];
      npc.targetLy = spot[1];
      npc.targetLz = spot[2];
      npc.doorWx = d[0];
      npc.doorWy = d[1];
      npc.doorWz = d[2];
      npc.target = doorCells.get(door);
      npc.platformId = platform.getId();
      npc.path = path;
      npc.pathIndex = 0;
      npc.avoidLifts = true;
      npc.blockedTicks = 0;
      boolean hurries = path.size() > 6 && Hash.unit(npc.seed, stopKey, 44L) < 0.4;
      npc.paceFactor = npc.hurrying ? Math.max(CrowdConfig.get().hurryFactor, 1.45) : (hurries ? CrowdConfig.get().hurryFactor : 1.0);
      npc.doorWaitTicks = 0;
      npc.reactionTicks = npc.hurrying ? 0 : Hash.nextInt(Hash.of(npc.seed, stopKey, 45L), 16);
      npc.phoneTicks = 0;
      npc.setState(Npc.State.WALKING);
      return true;
   }

   private void lateBoard(Platform platform, ClientWorld world, CrowdManager manager) {
      if (this.lateDoors != null && this.lateCells != null && this.lateWanted != null && this.lateStopKey == platform.getId()) {
         StationCrowd station = manager.stationOf(platform.getId());
         PlatformCrowd platformCrowd = station != null && station.graph() != null ? station.platform(platform.getId()) : null;
         if (platformCrowd != null) {
            for (int car = 0; car < this.riders.size() && car < this.lateCells.size(); car++) {
               List<NavNode> cells = this.lateCells.get(car);
               boolean room = this.riders.get(car).size() < this.layouts.get(car).capacity;
               if (!cells.isEmpty() && (this.lateWanted[car] > 0 || room)) {
                  Npc npc = platformCrowd.takeLateBoarder(
                     cells, 3.0, Hash.of(this.sidingId, this.departureIndex, this.lateStopKey), this.lateWanted[car] <= 0, this.lateRouteId, this.lateAhead
                  );
                  if (npc != null) {
                     if (this.boardOne(
                        npc,
                        car,
                        this.lateDoors.get(car),
                        cells,
                        new int[cells.size()],
                        platform,
                        station,
                        platformCrowd,
                        this.lateRouteId,
                        this.lateAhead,
                        world.getTimeOfDay(),
                        this.lateStopKey
                     )) {
                        this.lateWanted[car]--;
                     }
                     return;
                  }
               }
            }
         }
      }
   }

   private void prepareToAlight(VehicleExtension vehicle) {
      VehicleExtraData extra = vehicle.vehicleExtraData;
      long next = extra.getThisPlatformId();
      if (next != 0L) {
         MinecraftClientData data = MinecraftClientData.getInstance();
         Platform p = data == null ? null : (Platform)data.platformIdMap.get(next);
         if (p != null) {
            Position mid = p.getMidPosition();

            for (int car = 0; car < this.riders.size(); car++) {
               PositionAndRotation t = this.transform(car);
               TrainCrowd.CarLayout layout = this.layouts.get(car);
               if (t != null && !layout.doors.isEmpty()) {
                  double dx = t.position.x - ((double)mid.getX() + 0.5);
                  double dz = t.position.z - ((double)mid.getZ() + 0.5);
                  if (!(dx * dx + dz * dz > 2025.0)) {
                     for (Npc npc : this.riders.get(car)) {
                        if (npc.state == Npc.State.RIDING && !npc.fadingOut && npc.destPlatform == next && npc.preparedFor != next) {
                           npc.preparedFor = next;
                           double[] best = null;
                           double bestD = Double.MAX_VALUE;

                           for (double[] door : layout.doors) {
                              double cx = (door[0] + door[3]) / 2.0;
                              double cz = (door[2] + door[5]) / 2.0;
                              if (!(Math.abs(cx) < 0.5)) {
                                 double ddx = cx - npc.lx;
                                 double ddz = cz - npc.lz;
                                 if (ddx * ddx + ddz * ddz < bestD) {
                                    bestD = ddx * ddx + ddz * ddz;
                                    best = door;
                                 }
                              }
                           }

                           if (best != null) {
                              double cx = (best[0] + best[3]) / 2.0;
                              double cz = (best[2] + best[5]) / 2.0;
                              double inward = cx > 0.0 ? -1.0 : 1.0;
                              npc.targetLx = cx + inward * (0.7 + 0.5 * Hash.unit(npc.seed, next, 42L));
                              npc.targetLz = cz + (Hash.unit(npc.seed, next, 43L) - 0.5) * 1.2;
                              npc.targetLy = best[4];
                              npc.blockedTicks = 0;
                              npc.reactionTicks = Hash.nextInt(Hash.of(npc.seed, next, 47L), 30);
                              npc.setState(Npc.State.BOARD_TO_SPOT);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean isTerminus(VehicleExtraData extra, Platform platform) {
      boolean flag;
      try {
         flag = extra.getIsTerminating();
      } catch (RuntimeException var9) {
         flag = false;
      }

      if (!flag && extra.getNextPlatformId() != 0L) {
         long thisRoute = extra.getThisRouteId();
         long last = MtrAccess.lastPlatformId(MinecraftClientData.getInstance(), thisRoute);
         if (last != 0L) {
            return last == platform.getId();
         } else {
            long nextRoute = extra.getNextRouteId();
            return thisRoute != 0L && nextRoute != 0L && nextRoute != thisRoute && extra.getThisPlatformId() == platform.getId();
         }
      } else {
         return true;
      }
   }

   private static void matchDoors(
      ClientWorld world, PositionAndRotation t, TrainCrowd.CarLayout layout, List<NavNode> edges, List<double[]> usableDoors, List<NavNode> doorCells
   ) {
      if (!layout.doors.isEmpty() && !edges.isEmpty()) {
         int doors = layout.doors.size();
         boolean[] opens = new boolean[doors];
         boolean any = false;

         for (int i = 0; i < doors; i++) {
            double[] d = layout.doors.get(i);
            if (!(Math.abs((d[0] + d[3]) / 2.0) < 0.5)) {
               opens[i] = doorwayFacesPlatform(world, t, d);
               any |= opens[i];
            }
         }

         if (!any) {
            double hl = 0.0;

            for (double[] f : layout.floors) {
               hl = Math.max(hl, Math.max(Math.abs(f[2]), Math.abs(f[5])));
            }

            int left = 0;
            int right = 0;

            for (NavNode n : edges) {
               Vector local = toLocal(t, n.cx(), n.surfaceY, n.cz());
               if (Math.abs(local.z) <= hl + 2.0 && Math.abs(local.x) <= 6.0 && Math.abs(local.y) <= 2.5) {
                  if (local.x > 0.0) {
                     right++;
                  } else {
                     left++;
                  }
               }
            }

            if (left == 0 && right == 0) {
               return;
            }

            int side = right >= left ? 1 : -1;

            for (int ix = 0; ix < doors; ix++) {
               double cx = (layout.doors.get(ix)[0] + layout.doors.get(ix)[3]) / 2.0;
               opens[ix] = Math.abs(cx) >= 0.5 && Math.signum(cx) == (double)side;
            }
         }

         for (int ix = 0; ix < doors; ix++) {
            if (opens[ix]) {
               double[] door = layout.doors.get(ix);
               double cx = (door[0] + door[3]) / 2.0;
               double cz = (door[2] + door[5]) / 2.0;
               Vector w = toWorld(t, cx, door[4], cz);
               NavNode clear = null;
               NavNode nearest = null;
               double clearD = Double.MAX_VALUE;
               double nearestD = Double.MAX_VALUE;

               for (NavNode nx : edges) {
                  double d = nx.horizontalDistanceSq(w.x, w.z);
                  if (!(d > 12.25) && !(Math.abs(nx.surfaceY - w.y) > 2.5)) {
                     Vector local = toLocal(t, nx.cx(), nx.surfaceY, nx.cz());
                     if (Math.signum(local.x) == Math.signum(cx) && !(Math.abs(local.x) < Math.abs(cx) - 0.5)) {
                        if (d < nearestD) {
                           nearestD = d;
                           nearest = nx;
                        }

                        if (d < clearD && clearLine(world, w.x, w.y, w.z, nx.cx(), nx.surfaceY, nx.cz())) {
                           clearD = d;
                           clear = nx;
                        }
                     }
                  }
               }

               NavNode cell = clear != null ? clear : nearest;
               if (cell != null) {
                  usableDoors.add(new double[]{cx, door[4], cz});
                  doorCells.add(cell);
               }
            }
         }
      }
   }

   private static boolean doorwayFacesPlatform(ClientWorld world, PositionAndRotation t, double[] d) {
      Vector c1 = toWorld(t, d[0], d[4], d[2]);
      Vector c2 = toWorld(t, d[3], d[4], d[2]);
      Vector c3 = toWorld(t, d[3], d[4], d[5]);
      Vector c4 = toWorld(t, d[0], d[4], d[5]);
      double minX = Math.min(Math.min(c1.x, c2.x), Math.min(c3.x, c4.x));
      double maxX = Math.max(Math.max(c1.x, c2.x), Math.max(c3.x, c4.x));
      double minY = Math.min(Math.min(c1.y, c2.y), Math.min(c3.y, c4.y));
      double maxY = Math.max(Math.max(c1.y, c2.y), Math.max(c3.y, c4.y));
      double minZ = Math.min(Math.min(c1.z, c2.z), Math.min(c3.z, c4.z));
      double maxZ = Math.max(Math.max(c1.z, c2.z), Math.max(c3.z, c4.z));
      return PlatformBlocks.platformNear(world, minX, minY, minZ, maxX, maxY, maxZ);
   }

   static boolean clearLine(ClientWorld world, double x0, double y0, double z0, double x1, double y1, double z1) {
      double dx = x1 - x0;
      double dy = y1 - y0;
      double dz = z1 - z0;
      double len = Math.sqrt(dx * dx + dz * dz);
      int steps = Math.max(1, (int)Math.ceil(len / 0.35));
      Mutable pos = new Mutable();

      for (int i = 1; i < steps; i++) {
         double f = (double)i / (double)steps;
         if (!(f * len < 0.5)) {
            int bx = (int)Math.floor(x0 + dx * f);
            int bz = (int)Math.floor(z0 + dz * f);
            double y = y0 + dy * f;
            double feet = y + 0.35;
            double head = y + 1.7;

            for (int by = (int)Math.floor(y - 0.5); by <= (int)Math.floor(head); by++) {
               pos.set(bx, by, bz);
               BlockState state = world.getBlockState(pos);
               BlockRules.Kind kind = BlockRules.kind(state, world, pos);
               if (!BlockRules.passable(kind) && kind != BlockRules.Kind.TRAIN_DOOR) {
                  VoxelShape shape = state.getCollisionShape(world, pos);
                  if (!shape.isEmpty()) {
                     double top = (double)by + shape.getMax(Axis.Y);
                     double bottom = (double)by + shape.getMin(Axis.Y);
                     if (top > feet && bottom < head) {
                        return false;
                     }
                  }
               }
            }
         }
      }

      return true;
   }

   private static int pickDoor(List<double[]> doors, int[] load, double lx, double lz) {
      int best = 0;
      double bestD = Double.MAX_VALUE;

      for (int i = 0; i < doors.size(); i++) {
         double dx = doors.get(i)[0] - lx;
         double dz = doors.get(i)[2] - lz;
         double d = Math.sqrt(dx * dx + dz * dz) + 0.8 * (double)load[i];
         if (d < bestD) {
            bestD = d;
            best = i;
         }
      }

      return best;
   }

   boolean beginBoardStep(Npc npc, CrowdManager manager) {
      PositionAndRotation t = this.transform(npc.car);
      if (t == null) {
         npc.train = null;
         npc.setState(Npc.State.WAITING);
         return true;
      } else if (!this.doorsOpenAt(npc.platformId)) {
         return false;
      } else {
         Vector doorWorld = toWorld(t, npc.doorWx, npc.doorWy, npc.doorWz);
         List<Npc> list = npc.car >= 0 && npc.car < this.riders.size() ? this.riders.get(npc.car) : null;
         if (list != null) {
            for (Npc other : list) {
               if (other.state == Npc.State.ALIGHT_TO_DOOR && other.target == npc.target) {
                  double ox = other.lx - npc.doorWx;
                  double oz = other.lz - npc.doorWz;
                  if (ox * ox + oz * oz < 1.44) {
                     return false;
                  }
               }
            }
         }

         boolean[] busy = new boolean[]{false};
         manager.forEachNearby(npc, doorWorld.x, doorWorld.y, doorWorld.z, 0.9, otherx -> {
            if (otherx.state == Npc.State.ALIGHT_STEP) {
               busy[0] = true;
            }
         });
         if (!busy[0] && npc.target != null && npc.node != npc.target) {
            boolean patient = npc.doorWaitTicks < 60;
            manager.forEachNearby(npc, npc.target.cx(), npc.target.surfaceY, npc.target.cz(), 0.6, otherx -> {
               if (otherx.state == Npc.State.ALIGHT_STEP || otherx.state == Npc.State.WALKING || otherx.state == Npc.State.WAITING && patient) {
                  busy[0] = true;
               }
            });
         }

         if (busy[0]) {
            npc.doorWaitTicks++;
            return false;
         } else {
            Vector local = toLocal(t, npc.x, npc.y, npc.z);
            npc.setLocal(local.x, npc.doorWy, local.z);
            npc.segFromX = local.x;
            npc.segFromZ = local.z;
            npc.segToX = npc.doorWx;
            npc.segToZ = npc.doorWz;
            npc.segProgress = 0.0;
            npc.node = null;
            npc.path = null;
            npc.queueCell = null;
            npc.blockedTicks = 0;
            npc.reactionTicks = 0;
            npc.setState(Npc.State.BOARD_STEP);
            if (list != null && !list.contains(npc)) {
               list.add(npc);
            }

            return true;
         }
      }
   }

   void tickBoardStep(Npc npc, List<Npc> list) {
      PositionAndRotation t = this.transform(npc.car);
      if (t != null) {
         double dx = npc.segToX - npc.segFromX;
         double dz = npc.segToZ - npc.segFromZ;
         double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
         double dirX = dx / len;
         double dirZ = dz / len;
         double factor = 1.0;

         for (Npc other : list) {
            if (other != npc && other.state != Npc.State.DONE && !other.fadingOut) {
               double ox = other.lx - npc.lx;
               double oz = other.lz - npc.lz;
               double d = Math.sqrt(ox * ox + oz * oz);
               if (!(d < 1.0E-6) && !(d > 1.0) && (ox * dirX + oz * dirZ) / d > 0.55) {
                  double f = Math.max(0.0, d - 0.5) / 0.5;
                  if (other.moveSpeed > 0.004 && other.moveDirX * dirX + other.moveDirZ * dirZ > 0.5) {
                     f = Math.max(f, 0.6);
                  }

                  if (npc.squeezing && other.state == Npc.State.RIDING) {
                     f = Math.max(f, 0.45);
                  }

                  factor = Math.min(factor, Math.min(1.0, f));
               }
            }
         }

         CrowdConfig cfg = CrowdConfig.get();
         double maxSpeed = cfg.walkSpeed * npc.speedFactor / 20.0;
         npc.curSpeed = npc.curSpeed + Math.max(-cfg.deceleration(), Math.min(cfg.acceleration(), maxSpeed * factor - npc.curSpeed));
         npc.updateBlocked(factor < 0.25, 120);
         double before = npc.segProgress;
         npc.segProgress = Math.min(1.0, npc.segProgress + npc.curSpeed / len);
         npc.lx = npc.segFromX + dx * npc.segProgress;
         npc.lz = npc.segFromZ + dz * npc.segProgress;
         npc.moveSpeed = (npc.segProgress - before) * len;
         npc.moveDirX = dirX;
         npc.moveDirZ = dirZ;
         double px = npc.x;
         double pz = npc.z;
         this.updateRiderPose(npc, false);
         if (npc.moveSpeed > 0.004) {
            npc.face(npc.x - px, npc.z - pz);
         }

         npc.walking = npc.moveSpeed > 0.004;
         if (npc.segProgress >= 1.0) {
            npc.setState(Npc.State.BOARD_TO_SPOT);
         }
      }
   }

   double doorWorldX(Npc npc) {
      PositionAndRotation t = this.transform(npc.car);
      return t == null ? npc.x : toWorld(t, npc.doorWx, npc.doorWy, npc.doorWz).x;
   }

   double doorWorldZ(Npc npc) {
      PositionAndRotation t = this.transform(npc.car);
      return t == null ? npc.z : toWorld(t, npc.doorWx, npc.doorWy, npc.doorWz).z;
   }

   public boolean doorsOpenAt(long platformId) {
      return this.currentPlatform == platformId && this.doorOpenTicks > 0 && this.doorTargetOpen;
   }

   public void dispose(boolean fade, CrowdManager manager, long routeId) {
      this.disposed = true;

      for (List<Npc> list : this.riders) {
         for (Npc npc : list) {
            if (fade) {
               npc.finishJourney();
               npc.fadingOut = true;
            } else {
               if (npc.journey == null && !npc.fadingOut && npc.isOnTrain()) {
                  npc.journey = manager.journeys().adoptRider(npc, routeId == 0L ? this.lastRouteId : routeId);
               }

               npc.setState(Npc.State.DONE);
            }
         }

         if (!fade) {
            list.clear();
         }
      }
   }

   public String debugLine() {
      StringBuilder sb = new StringBuilder("train ")
         .append(this.vehicleId)
         .append(": ")
         .append(this.state.label)
         .append(", departure ")
         .append(this.departureIndex)
         .append(", riders ")
         .append(this.count())
         .append(", cars ")
         .append(this.riders.size())
         .append(", doorValue ")
         .append(String.format("%.2f", this.lastDoorValue));
      if (this.currentPlatform != 0L) {
         sb.append(", at platform ")
            .append(this.currentPlatform)
            .append(" for ")
            .append(this.doorOpenTicks)
            .append(" ticks, exchange ")
            .append(this.exchangeTick < 0 ? "pending" : "done at tick " + this.exchangeTick);
      } else {
         sb.append(", between stops");
      }

      int riding = 0;
      int toDoor = 0;
      int mustLeave = 0;
      int fading = 0;

      for (List<Npc> list : this.riders) {
         for (Npc npc : list) {
            if (npc.state != Npc.State.DONE) {
               if (npc.fadingOut) {
                  fading++;
               }

               if (npc.mustLeave) {
                  mustLeave++;
               }

               if (npc.state == Npc.State.ALIGHT_TO_DOOR) {
                  toDoor++;
               } else if (npc.state == Npc.State.RIDING) {
                  riding++;
               }
            }
         }
      }

      sb.append(" [riding ")
         .append(riding)
         .append(", walking to a door ")
         .append(toDoor)
         .append(", must leave ")
         .append(mustLeave)
         .append(", fading ")
         .append(fading)
         .append("]");
      if (!this.lastExchangeNote.isEmpty()) {
         sb.append(", last exchange: ").append(this.lastExchangeNote);
      }

      if (this.disposed) {
         sb.append(", disposed");
      }

      if (!this.exchangedThisTrip) {
         sb.append(", no exchange yet this trip");
      }

      return sb.toString();
   }

   public int count() {
      int n = 0;

      for (List<Npc> list : this.riders) {
         for (Npc npc : list) {
            if (npc.state != Npc.State.DONE) {
               n++;
            }
         }
      }

      return n;
   }

   public static final class CarLayout {
      final List<double[]> floors = new ArrayList<>();
      final List<double[]> doors = new ArrayList<>();
      double area;
      int capacity;
      boolean fromModel;
      boolean syntheticDoors;

      boolean inside(double lx, double lz, double margin) {
         for (double[] f : this.floors) {
            if (lx >= f[0] + margin && lx <= f[3] - margin && lz >= f[2] + margin && lz <= f[5] - margin) {
               return true;
            }
         }

         for (double[] d : this.doors) {
            if (lx >= d[0] - 0.2 && lx <= d[3] + 0.2 && lz >= d[2] - 0.05 && lz <= d[5] + 0.05) {
               return true;
            }
         }

         return false;
      }
   }
}
