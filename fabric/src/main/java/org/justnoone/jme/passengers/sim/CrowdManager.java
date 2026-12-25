package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.MagicPassengersClient;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.NavGraph;
import org.justnoone.jme.passengers.render.DebugHud;
import org.justnoone.jme.passengers.render.GateVisual;
import org.justnoone.jme.passengers.render.NpcRenderer;
import org.justnoone.jme.passengers.skin.SkinRepository;
import org.justnoone.jme.passengers.util.Hash;
import org.justnoone.jme.passengers.util.MtrAccess;
import org.justnoone.jme.passengers.util.PlatformServices;
import org.justnoone.jme.passengers.util.Visibility;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Station;
import org.mtr.core.data.VehicleCar;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;

public final class CrowdManager {
   private static final CrowdManager INSTANCE = new CrowdManager();
   private static final int FREE_WINDOW_TICKS = 60;
   private static final int MAX_TRAIN_DEFERRAL_TICKS = 200;
   private final List<Npc> npcs = new ArrayList<>();
   private final Map<Long, StationCrowd> stations = new HashMap<>();
   /** Stations whose first graph is still being built. */
   private final Map<Long, StationCrowd> building = new HashMap<>();
   private final Map<Long, TrainCrowd> trains = new HashMap<>();
   private final Map<Long, Integer> deferredTrains = new HashMap<>();
   private final Map<Long, Long> failedStations = new HashMap<>();
   private final Map<Long, Integer> stationFailures = new HashMap<>();
   private static final long MAX_EXPANSIONS_PER_TICK = 20000L;
   private long expansionsBefore;
   private final JourneyRegistry journeys = new JourneyRegistry();
   private final Map<Long, VehicleExtension> vehicleMap = new HashMap<>();
   private long tick;
   private long freeUntil;
   private Vec3d lastPlayerPos;
   private ClientWorld lastWorld;
   private boolean enabled = true;
   private int lastTickPaths;
   private int pathsThisTick;
   private List<Npc> evictionOrder;
   private long evictionOrderTick = -1L;
   private final Map<Long, List<Npc>> grid = new HashMap<>();
   private final Map<Integer, Npc> playerProxies = new HashMap<>();
   private String lastBuildFailure;
   private long lastTimeOfDay;
   private double lastRadius;
   private final Set<Long> trainPlatforms = new HashSet<>();

   private CrowdManager() {
   }

   public static CrowdManager get() {
      return INSTANCE;
   }

   public long tick() {
      return this.tick;
   }

   public boolean freeWindow() {
      return this.tick < this.freeUntil;
   }

   public JourneyRegistry journeys() {
      return this.journeys;
   }

   public double lastRadius() {
      return this.lastRadius;
   }

   public int pathsUsedThisTick() {
      return this.pathsThisTick;
   }

   public Iterable<TrainCrowd> trains() {
      return this.trains.values();
   }

   public TrainCrowd trainCrowd(long vehicleId) {
      return this.trains.get(vehicleId);
   }

   public List<String> hudLines() {
      List<String> l = new ArrayList<>();
      MinecraftClientData data = MinecraftClientData.getInstance();
      int riding = 0;
      int waiting = 0;
      int walking = 0;
      int entering = 0;
      int leaving = 0;
      int fading = 0;
      int withTrip = 0;

      for (Npc n : this.npcs) {
         if (n.isOnTrain() || n.state == Npc.State.BOARD_STEP) {
            riding++;
         } else if (n.state == Npc.State.WAITING) {
            waiting++;
         } else if (n.state == Npc.State.ENTERING) {
            entering++;
         } else if (n.state == Npc.State.LEAVING) {
            leaving++;
         } else {
            walking++;
         }

         if (n.fadingOut) {
            fading++;
         }

         if (n.journey != null) {
            withTrip++;
         }
      }

      CrowdConfig cfg = CrowdConfig.get();
      DebugRecorder rec = DebugRecorder.get();
      l.add(
         "MAGIC passengers "
            + (this.enabled ? "on" : "OFF")
            + "  tick "
            + this.tick
            + "  npcs "
            + this.npcs.size()
            + "/"
            + cfg.maxNpcs
            + " (riding "
            + riding
            + ", waiting "
            + waiting
            + ", walking "
            + walking
            + ", entering "
            + entering
            + ", leaving "
            + leaving
            + ", fading "
            + fading
            + ")  paths "
            + this.lastTickPaths
            + "/"
            + cfg.pathsPerTick
            + (this.freeWindow() ? "  FREE WINDOW" : "")
      );
      l.add(
         "trains "
            + this.trains.size()
            + " simulated / "
            + (data == null ? 0 : data.vehicles.size())
            + " in data, deferred "
            + this.deferredTrains.size()
            + " | stations "
            + this.stations.size()
            + " built, "
            + this.failedStations.size()
            + " failed | radius "
            + (int)this.lastRadius
            + " | "
            + String.format("%.1f", DemandModel.hourOf(this.lastTimeOfDay))
            + " h demand x"
            + String.format("%.2f", DemandModel.timeDemand(this.lastTimeOfDay))
      );
      l.add("trips " + withTrip + " embodied; " + this.journeys.debugLine(this.tick));
      if (rec.active()) {
         l.add("# RECORDING " + rec.file().getFileName() + ", " + rec.secondsLeft(this.tick) + " s left");
      }

      if (this.lastBuildFailure != null) {
         l.add("! last build failure: " + this.lastBuildFailure);
      }

      if (this.lastPlayerPos != null) {
         StationCrowd near = null;
         double best = Double.MAX_VALUE;

         for (StationCrowd s : this.stations.values()) {
            double dx = s.centerX - this.lastPlayerPos.x;
            double dz = s.centerZ - this.lastPlayerPos.z;
            if (dx * dx + dz * dz < best) {
               best = dx * dx + dz * dz;
               near = s;
            }
         }

         if (near != null) {
            l.add(
               "station "
                  + stationName(data, near.id, near.lone)
                  + " ("
                  + near.id
                  + ") "
                  + (int)Math.sqrt(best)
                  + " m: "
                  + (near.graph() == null ? "NO GRAPH" : near.graph().size() + " cells, " + near.graph().entrances().size() + " entrances")
                  + " | "
                  + near.lastBuildInfo
            );
            int shown = 0;

            for (PlatformCrowd pc : near.platforms()) {
               if (shown++ >= 6) {
                  l.add("  ...");
                  break;
               }

               Platform p = data == null ? null : (Platform)data.platformIdMap.get(pc.platformId);
               l.add(
                  "  platform "
                     + (p == null ? "?" : p.getName())
                     + " ("
                     + pc.platformId
                     + "): waiting "
                     + pc.waiting().size()
                     + " / target "
                     + pc.lastTarget
                     + ", "
                     + String.format("%.1f", pc.lastRate * 1200.0)
                     + "/min, headway "
                     + pc.lastHeadwayTicks / 20L
                     + " s"
                     + (
                        near.graph() == null
                           ? ""
                           : ", spots " + near.graph().platformWaits(pc.platformId).size() + ", edge cells " + near.graph().platformEdges(pc.platformId).size()
                     )
                     + (this.doorsOpenAt(pc.platformId) ? ", DOORS OPEN" : "")
               );
            }
         }

         TrainCrowd nearTrain = null;
         best = Double.MAX_VALUE;

         for (TrainCrowd t : this.trains.values()) {
            for (List<Npc> list : t.riders) {
               Iterator var20 = list.iterator();
               if (var20.hasNext()) {
                  Npc n = (Npc)var20.next();
                  double d = this.lastPlayerPos.squaredDistanceTo(n.x, n.y, n.z);
                  if (d < best) {
                     best = d;
                     nearTrain = t;
                  }
               }
            }
         }

         if (nearTrain != null) {
            l.add(nearTrain.debugLine() + " (" + (int)Math.sqrt(best) + " m)");
         }
      }

      for (String e : rec.recentEvents()) {
         l.add("  > " + (e.length() > 140 ? e.substring(0, 140) + "..." : e));
      }

      return l;
   }

   public VehicleExtension vehicle(long id) {
      return this.vehicleMap.get(id);
   }

   public boolean takePathBudget() {
      if (this.pathsThisTick >= CrowdConfig.get().pathsPerTick || NavGraph.totalExpansions() - this.expansionsBefore >= MAX_EXPANSIONS_PER_TICK) {
         return false;
      } else {
         this.pathsThisTick++;
         return true;
      }
   }

   public boolean canSpawn() {
      return this.npcs.size() < CrowdConfig.get().maxNpcs;
   }

   public boolean requestSlot(ClientWorld world, double x, double y, double z) {
      if (this.canSpawn()) {
         return true;
      } else if (this.lastPlayerPos != null && world != null) {
         double requesterDist = Math.sqrt(this.lastPlayerPos.squaredDistanceTo(x, y, z));
         if (this.evictionOrderTick != this.tick) {
            this.evictionOrderTick = this.tick;
            this.evictionOrder = new ArrayList<>(this.npcs);
            this.evictionOrder.sort((a, b) -> Double.compare(this.evictionScore(b), this.evictionScore(a)));
         }

         int tried = 0;
         Iterator<Npc> it = this.evictionOrder.iterator();

         while (it.hasNext() && tried < 6) {
            Npc npc = it.next();
            if (npc.state != Npc.State.DONE && !npc.fadingOut) {
               double dist = Math.sqrt(this.lastPlayerPos.squaredDistanceTo(npc.x, npc.y, npc.z));
               if (dist < requesterDist + 16.0 && npc.state != Npc.State.LEAVING) {
                  return false;
               }

               tried++;
               Visibility.Result v = Visibility.check(world, npc.x, npc.y, npc.z);
               if (v == Visibility.Result.HIDDEN) {
                  npc.setState(Npc.State.DONE);
                  it.remove();
                  this.npcs.remove(npc);
                  return true;
               }

               if (v == Visibility.Result.FAR) {
                  npc.fadingOut = true;
                  it.remove();
                  return true;
               }
            } else {
               it.remove();
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static long gridKey(long cx, long cz) {
      return cx << 32 ^ cz & 4294967295L;
   }

   private void rebuildGrid() {
      this.grid.clear();

      for (Npc npc : this.npcs) {
         if (npc.state != Npc.State.DONE && (npc.state != Npc.State.LEAVING || npc.waitHidden) && npc.isOnFoot() && !npc.hidden) {
            long cx = (long)Math.floor(npc.x / 2.0);
            long cz = (long)Math.floor(npc.z / 2.0);
            this.grid.computeIfAbsent(gridKey(cx, cz), k -> new ArrayList<>(4)).add(npc);
         }
      }

      for (Npc proxy : this.playerProxies.values()) {
         long cx = (long)Math.floor(proxy.x / 2.0);
         long cz = (long)Math.floor(proxy.z / 2.0);
         this.grid.computeIfAbsent(gridKey(cx, cz), k -> new ArrayList<>(4)).add(proxy);
      }
   }

   public boolean playerNear(double x, double y, double z, double radius) {
      for (Npc proxy : this.playerProxies.values()) {
         double dx = proxy.x - x;
         double dz = proxy.z - z;
         if (dx * dx + dz * dz <= radius * radius && Math.abs(proxy.y - y) <= 2.0) {
            return true;
         }
      }

      return false;
   }

   private void updatePlayerProxies(ClientWorld world) {
      if (!CrowdConfig.get().avoidPlayers) {
         this.playerProxies.clear();
      } else {
         Set<Integer> seen = new HashSet<>();

         for (PlayerEntity player : world.getPlayers()) {
            if (!player.isSpectator()) {
               int id = org.justnoone.jme.compat.PassengerCompat.entityId(player);
               seen.add(id);
               Npc proxy = this.playerProxies.get(id);
               if (proxy == null) {
                  proxy = new Npc(Hash.of((long)id, 61863L));
                  proxy.playerProxy = true;
                  SkinRepository.get().release(proxy.name);
                  proxy.setState(Npc.State.WAITING);
                  this.playerProxies.put(id, proxy);
                  proxy.teleport(player.getX(), player.getY(), player.getZ());
               }

               double dx = player.getX() - proxy.x;
               double dz = player.getZ() - proxy.z;
               double moved = Math.sqrt(dx * dx + dz * dz);
               proxy.x = player.getX();
               proxy.y = player.getY();
               proxy.z = player.getZ();
               proxy.moveSpeed = moved;
               proxy.curSpeed = moved;
               proxy.walking = moved > 0.004;
               if (moved > 1.0E-6) {
                  proxy.moveDirX = dx / moved;
                  proxy.moveDirZ = dz / moved;
               }
            }
         }

         this.playerProxies.keySet().retainAll(seen);
      }
   }

   public void forEachNearby(Npc self, double x, double y, double z, double radius, Consumer<Npc> consumer) {
      long cx = (long)Math.floor(x / 2.0);
      long cz = (long)Math.floor(z / 2.0);
      double r2 = radius * radius;

      for (long dx = -1L; dx <= 1L; dx++) {
         for (long dz = -1L; dz <= 1L; dz++) {
            List<Npc> cell = this.grid.get(gridKey(cx + dx, cz + dz));
            if (cell != null) {
               for (Npc other : cell) {
                  if (other != self && other.state != Npc.State.DONE && !other.hidden && !(Math.abs(other.y - y) > 1.4)) {
                     double ox = other.x - x;
                     double oz = other.z - z;
                     if (ox * ox + oz * oz <= r2) {
                        consumer.accept(other);
                     }
                  }
               }
            }
         }
      }
   }

   private double evictionScore(Npc npc) {
      double d = this.lastPlayerPos.squaredDistanceTo(npc.x, npc.y, npc.z);
      return npc.state == Npc.State.LEAVING ? d + 1.0E7 : d;
   }

   public List<Npc> npcs() {
      return this.npcs;
   }

   public int stationCount() {
      return this.stations.size();
   }

   public Iterable<StationCrowd> stations() {
      return this.stations.values();
   }

   public List<String> debugLines() {
      List<String> lines = new ArrayList<>();
      lines.add(
         "tick "
            + this.tick
            + ", npcs "
            + this.npcs.size()
            + ", trains "
            + this.trains.size()
            + ", stations "
            + this.stations.size()
            + ", failed stations "
            + this.failedStations.size()
            + (this.lastBuildFailure == null ? "" : " (last: " + this.lastBuildFailure + ")")
      );
      MinecraftClientData data = MinecraftClientData.getInstance();
      lines.add(
         "mtr data: "
            + (
               data == null
                  ? "none"
                  : data.platforms.size()
                     + " platforms, "
                     + data.stationIdMap.size()
                     + " stations, "
                     + data.vehicles.size()
                     + " vehicles, "
                     + data.positionsToRail.size()
                     + " rail nodes, "
                     + data.lifts.size()
                     + " lifts"
            )
      );
      if (data != null) {
         lines.add(
            "time of day "
               + String.format("%.1f", DemandModel.hourOf(this.lastTimeOfDay))
               + " h, demand x"
               + String.format("%.2f", DemandModel.timeDemand(this.lastTimeOfDay))
               + " (hourlyCurve), effective simulation radius "
               + (int)this.lastRadius
               + " (min of simulationRadius and render distance x 16: MTR only sends platforms and trains that close)"
         );
      }

      for (StationCrowd s : this.stations.values()) {
         lines.add("station " + s.id + " " + stationName(data, s.id, s.lone) + ": " + s.lastBuildInfo);

         for (PlatformCrowd pc : s.platforms()) {
            Platform p = data == null ? null : (Platform)data.platformIdMap.get(pc.platformId);
            lines.add(
               "  platform "
                  + pc.platformId
                  + ": waiting "
                  + pc.waiting().size()
                  + ", target "
                  + pc.lastTarget
                  + (
                     p != null && s.graph() != null
                        ? ", arrivals "
                           + DemandModel.explain(
                              p,
                              this.lastWorld == null ? 0L : this.lastWorld.getTime(),
                              this.lastTimeOfDay,
                              s.graph().platformWaits(pc.platformId).size(),
                              pc.lastHeadwayTicks
                           )
                        : ""
                  )
            );
         }
      }

      for (Entry<Long, Long> e : this.failedStations.entrySet()) {
         lines.add(
            "FAILED station "
               + e.getKey()
               + " "
               + stationName(data, e.getKey(), data == null || !data.stationIdMap.containsKey(e.getKey()))
               + ": retry in "
               + Math.max(0L, e.getValue() - this.tick)
               + " ticks"
         );
      }

      for (TrainCrowd t : this.trains.values()) {
         lines.add(t.debugLine());
      }

      if (data != null) {
         for (VehicleExtension vehicle : new ArrayList<>(data.vehicles)) {
            lines.add(this.vehicleLine(data, vehicle));
         }
      }

      if (!this.deferredTrains.isEmpty()) {
         lines.add("trains deferred (in view, not yet materialised): " + this.deferredTrains.keySet());
      }

      int riding = 0;
      int walking = 0;
      int waiting = 0;

      for (Npc n : this.npcs) {
         if (n.isOnTrain()) {
            riding++;
         } else if (n.state == Npc.State.WAITING) {
            waiting++;
         } else {
            walking++;
         }
      }

      int withJourney = 0;

      for (Npc nx : this.npcs) {
         if (nx.journey != null) {
            withJourney++;
         }
      }

      lines.add("npc states: riding " + riding + ", waiting " + waiting + ", other " + walking + "; with a planned trip " + withJourney);
      lines.add(this.journeys.debugLine(this.tick));
      SkinRepository skins = SkinRepository.get();
      lines.add(
         "skins: "
            + skins.nameCount()
            + " names, "
            + skins.readyCount()
            + " loaded, "
            + skins.duplicateCount()
            + " people wearing a skin somebody else wears"
            + (skins.nameCount() < CrowdConfig.get().maxNpcs ? " (names.txt is shorter than maxNpcs: doubles are unavoidable at the cap)" : "")
      );
      return lines;
   }

   private static String stationName(MinecraftClientData data, long key, boolean lone) {
      if (data == null) {
         return "";
      } else if (lone) {
         Platform p = (Platform)data.platformIdMap.get(key);
         return "(platform " + (p == null ? "?" : "\"" + p.getName() + "\"") + " outside any station area)";
      } else {
         Station st = (Station)data.stationIdMap.get(key);
         return st == null ? "(not in MTR data)" : "\"" + st.getName() + "\"";
      }
   }

   private String vehicleLine(MinecraftClientData data, VehicleExtension vehicle) {
      StringBuilder sb = new StringBuilder("mtr vehicle ").append(vehicle.getId());

      try {
         VehicleExtraData extra = vehicle.vehicleExtraData;
         Vector head = TrainCrowd.headPosition(vehicle.getSmoothedVehicleCarsAndPositions(0L));
         sb.append(": speed ")
            .append(String.format("%.3f", vehicle.getSpeed() * 1000.0))
            .append(" b/s, doorValue ")
            .append(String.format("%.2f", TrainCrowd.doorValue(vehicle)))
            .append(", doorTarget ")
            .append(extra.getDoorMultiplier() > 0 ? "open" : "closed")
            .append(", route ")
            .append(extra.getThisRouteId())
            .append(", head ")
            .append(head == null ? "?" : (int)head.x + "/" + (int)head.y + "/" + (int)head.z);
         long[] ids = new long[]{extra.getPreviousPlatformId(), extra.getThisPlatformId(), extra.getNextPlatformId()};
         String[] names = new String[]{"prev", "this", "next"};

         for (int i = 0; i < 3; i++) {
            sb.append(", ").append(names[i]).append(" ").append(ids[i]);
            Platform p = ids[i] == 0L ? null : (Platform)data.platformIdMap.get(ids[i]);
            if (ids[i] != 0L) {
               if (p == null) {
                  sb.append(" (NOT in client data)");
               } else if (head != null) {
                  Position mid = p.getMidPosition();
                  double dx = (double)mid.getX() + 0.5 - head.x;
                  double dz = (double)mid.getZ() + 0.5 - head.z;
                  sb.append(" (\"").append(p.getName()).append("\", ").append((int)Math.sqrt(dx * dx + dz * dz)).append(" blocks from the head)");
               }
            }
         }

         if (head != null && this.trains.get(vehicle.getId()) == null) {
            double dist = this.lastPlayerPos == null ? -1.0 : Math.sqrt(this.lastPlayerPos.squaredDistanceTo(head.x, head.y, head.z));
            sb.append(", not simulated (").append((int)dist).append(" blocks away)");
         }
      } catch (RuntimeException var151) {
         sb.append(": unreadable (").append(var151).append(")");
      }

      return sb.toString();
   }

   public boolean doorsOpenAt(long platformId) {
      for (TrainCrowd t : this.trains.values()) {
         if (t.doorsOpenAt(platformId)) {
            return true;
         }
      }

      return false;
   }

   public int trainCount() {
      return this.trains.size();
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public void setEnabled(boolean enabled) {
      this.enabled = enabled;
      if (!enabled) {
         this.reset();
      }
   }

   void add(Npc npc) {
      this.npcs.add(npc);
   }

   public void reset() {
      for (Npc npc : this.npcs) {
         npc.setState(Npc.State.DONE);
      }

      this.npcs.clear();

      for (StationCrowd s : this.stations.values()) {
         s.clear();
      }

      this.stations.clear();

      for (StationCrowd s : this.building.values()) {
         s.clear();
      }

      this.building.clear();
      this.trains.clear();
      this.deferredTrains.clear();
      this.failedStations.clear();
      this.stationFailures.clear();
      this.playerProxies.clear();
      this.journeys.clear();
      PlatformServices.reset();
      GateVisual.reset();
      this.lastPlayerPos = null;
   }

   public void openFreeWindow() {
      this.freeUntil = this.tick + 60L;
   }

   public StationCrowd stationOf(long platformId) {
      MinecraftClientData data = MinecraftClientData.getInstance();
      if (data == null) {
         return null;
      } else {
         Platform platform = (Platform)data.platformIdMap.get(platformId);
         return platform == null ? null : this.stations.get(stationKey(platform));
      }
   }

   private static long stationKey(Platform platform) {
      Station station = DemandModel.stationOf(platform);
      return station == null ? platform.getId() : station.getId();
   }

   private static boolean loneKey(Platform platform) {
      return DemandModel.stationOf(platform) == null;
   }

   public void onClientTick(MinecraftClient client) {
      try {
         this.tickInternal(client);
      } catch (RuntimeException var4) {
         MagicPassengersClient.LOGGER.error("[MAGIC passengers] Simulation error, resetting", var4);
         DebugRecorder.get().error("tick", var4);
         this.reset();
      }

      try {
         DebugRecorder.get().tick(this);
         if (DebugHud.enabled()) {
            DebugHud.update(this.hudLines());
         }
      } catch (RuntimeException var3) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Debug output error", var3);
      }
   }

   private void tickInternal(MinecraftClient client) {
      if (!client.isPaused()) {
         this.tick++;
         ClientWorld world = client.world;
         if (this.enabled && MagicPassengersClient.active() && world != null && client.player != null && CrowdConfig.get().enabled) {
            if (world != this.lastWorld) {
               this.reset();
               this.lastWorld = world;
               this.openFreeWindow();
            }

            Vec3d playerPos = client.player.getPos();
            if (this.lastPlayerPos != null && playerPos.squaredDistanceTo(this.lastPlayerPos) > 576.0) {
               this.openFreeWindow();
            }

            this.lastPlayerPos = playerPos;
            MinecraftClientData data = MinecraftClientData.getInstance();
            if (data != null) {
               CrowdConfig cfg = CrowdConfig.get();
               double radius = (double)Math.min(cfg.simulationRadius, Math.max(64, org.justnoone.jme.compat.PassengerCompat.viewDistanceChunks(client) * 16 - 8));
               this.lastRadius = radius;
               this.lastTimeOfDay = world.getTimeOfDay();

               for (Npc npc : this.npcs) {
                  npc.beginTick();
               }

               this.vehicleMap.clear();

               for (VehicleExtension vehicle : new ArrayList<>(data.vehicles)) {
                  this.vehicleMap.put(vehicle.getId(), vehicle);
               }

               if (this.tick % 20L == 0L) {
                  this.updateServices(data);
                  this.journeys.planner().refresh(data);
                  this.journeys.tick(data, this.vehicleMap, this.tick);
               }

               this.updatePlayerProxies(world);
               this.rebuildGrid();
               this.pathsThisTick = 0;
               this.expansionsBefore = NavGraph.totalExpansions();
               this.tickTrains(world, data, playerPos, radius);
               this.tickStations(world, data, playerPos, radius);

               for (Npc npc : new ArrayList<>(this.npcs)) {
                  if (npc.state != Npc.State.DONE) {
                     if (npc.isOnTrain() || npc.state == Npc.State.BOARD_STEP) {
                        NpcRenderer.tickAnimation(npc);
                     } else if (npc.station != null && !this.stations.containsValue(npc.station)) {
                        npc.setState(Npc.State.DONE);
                     } else {
                        Walker.tick(npc, world, this);
                        NpcRenderer.tickAnimation(npc);
                     }
                  }
               }

               this.npcs.removeIf(n -> n.state == Npc.State.DONE);
               this.enforceCap(world, playerPos);
               GateVisual.tick();
               this.lastTickPaths = this.pathsThisTick;
            }
         } else {
            if (!this.npcs.isEmpty() || !this.stations.isEmpty()) {
               this.reset();
            }

            this.lastWorld = world;
         }
      }
   }

   private void updateServices(MinecraftClientData data) {
      Set<Long> platformIds = new HashSet<>();

      for (StationCrowd station : this.stations.values()) {
         for (PlatformCrowd platform : station.platforms()) {
            platformIds.add(platform.platformId);
         }
      }

      PlatformServices.update(data, platformIds);
   }

   private void tickTrains(ClientWorld world, MinecraftClientData data, Vec3d playerPos, double radius) {
      Set<Long> seen = new HashSet<>();
      this.trainPlatforms.clear();

      for (VehicleExtension vehicle : new ArrayList<>(data.vehicles)) {
         ObjectArrayList<ObjectObjectImmutablePair<VehicleCar, ObjectArrayList<ObjectObjectImmutablePair<Vector, Vector>>>> cars;
         try {
            cars = vehicle.getSmoothedVehicleCarsAndPositions(0L);
         } catch (RuntimeException var22) {
            continue;
         }

         Vector head = TrainCrowd.headPosition(cars);
         if (head != null) {
            long id = vehicle.getId();
            double distSq = playerPos.squaredDistanceTo(head.x, head.y, head.z);
            TrainCrowd crowd = this.trains.get(id);
            ServiceRules.TrainState state = TrainCrowd.stateOf(vehicle);

            if (distSq > (radius + 16.0) * (radius + 16.0)) {
               if (crowd != null) {
                  DebugRecorder.get().event("train dropped", id + ": " + crowd.count() + " riders suspended/removed (out of radius)");
                  crowd.dispose(false, this, vehicle.vehicleExtraData.getThisRouteId());
                  this.trains.remove(id);
               }

               this.deferredTrains.remove(id);
            } else {
               seen.add(id);
               if (distSq <= radius * radius) {
                  for (long pid : new long[]{
                     vehicle.vehicleExtraData.getThisPlatformId(),
                     vehicle.vehicleExtraData.getNextPlatformId(),
                     vehicle.vehicleExtraData.getPreviousPlatformId()
                  }) {
                     if (pid != 0L) {
                        this.trainPlatforms.add(pid);
                     }
                  }
               }

               if (crowd != null && crowd.departureIndex != vehicle.getDepartureIndex()) {
                  crowd.dispose(true, this, 0L);
               }

               if (crowd != null && crowd.disposed) {
                  crowd.tick(vehicle, cars, world, this);
                  if (crowd.count() == 0) {
                     this.trains.remove(id);
                  }
               } else if (crowd == null) {
                  if (state != ServiceRules.TrainState.IN_SERVICE && state != ServiceRules.TrainState.LEAVING_DEPOT) {
                     this.deferredTrains.remove(id);
                  } else if (!(distSq > radius * radius)) {
                     int deferred = this.deferredTrains.getOrDefault(id, 0);
                     Visibility.Result visibility = this.freeWindow() ? Visibility.Result.HIDDEN : Visibility.check(world, head.x, head.y, head.z);
                     boolean fade = visibility == Visibility.Result.FAR;
                     if (visibility == Visibility.Result.VISIBLE && deferred < 200) {
                        this.deferredTrains.put(id, deferred + 1);
                     } else {
                        if (visibility == Visibility.Result.VISIBLE) {
                           fade = true;
                        }

                        this.deferredTrains.remove(id);
                        crowd = TrainCrowd.materialize(vehicle, cars, world, this, fade);
                        this.trains.put(id, crowd);
                        DebugRecorder.get()
                           .event(
                              "train materialised",
                              id + ": " + crowd.count() + " riders, head " + visibility + (fade ? " (fade)" : "") + ", deferred " + deferred + " ticks"
                           );
                     }
                  }
               } else {
                  crowd.tick(vehicle, cars, world, this);
               }
            }
         }
      }

      Iterator<Entry<Long, TrainCrowd>> it = this.trains.entrySet().iterator();

      while (it.hasNext()) {
         Entry<Long, TrainCrowd> e = it.next();
         if (!seen.contains(e.getKey())) {
            e.getValue().dispose(false, this, e.getValue().lastRouteId);
            it.remove();
         }
      }

      this.deferredTrains.keySet().retainAll(seen);
   }

   private void tickStations(ClientWorld world, MinecraftClientData data, Vec3d playerPos, double radius) {
      Set<Long> active = new HashSet<>();
      boolean startedThisTick = false;

      for (Platform platform : new ArrayList<>(data.platforms)) {
         Position mid = platform.getMidPosition();
         double distSq = playerPos.squaredDistanceTo((double)mid.getX() + 0.5, (double)mid.getY(), (double)mid.getZ() + 0.5);
         if (!(distSq > radius * radius) || this.trainPlatforms.contains(platform.getId())) {
            long key = stationKey(platform);
            active.add(key);
            if (!this.stations.containsKey(key)
               && !this.building.containsKey(key)
               && !startedThisTick
               && this.failedStations.getOrDefault(key, 0L) <= this.tick
               && world.isChunkLoaded((int)mid.getX() >> 4, (int)mid.getZ() >> 4)) {
               StationCrowd station = new StationCrowd(key, loneKey(platform));
               startedThisTick = true;

               try {
                  if (station.startBuild(world, data)) {
                     this.building.put(key, station);
                  } else {
                     this.stationFailed(data, station);
                  }
               } catch (RuntimeException var18) {
                  MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not read station {}", key, var18);
                  this.stationFailed(data, station);
               }
            }
         }
      }

      Iterator<StationCrowd> unfinished = this.building.values().iterator();

      while (unfinished.hasNext()) {
         StationCrowd station = unfinished.next();
         StationCrowd.Progress progress = station.pollBuild(data);
         if (progress != StationCrowd.Progress.RUNNING) {
            unfinished.remove();
            if (progress == StationCrowd.Progress.DONE) {
               this.stations.put(station.id, station);
               this.failedStations.remove(station.id);
               this.stationFailures.remove(station.id);
               DebugRecorder.get().event("station built", station.id + " " + stationName(data, station.id, station.lone) + ": " + station.lastBuildInfo);
            } else {
               this.stationFailed(data, station);
            }
         }
      }

      Iterator<Entry<Long, StationCrowd>> it = this.stations.entrySet().iterator();

      while (it.hasNext()) {
         Entry<Long, StationCrowd> e = it.next();
         StationCrowd station = e.getValue();
         if (!active.contains(e.getKey())) {
            double dx = station.centerX - playerPos.x;
            double dz = station.centerZ - playerPos.z;
            if (dx * dx + dz * dz > (radius + 32.0) * (radius + 32.0)) {
               DebugRecorder.get().event("station dropped", e.getKey() + " (out of radius)");
               station.clear();
               it.remove();
               continue;
            }
         }

         station.tick(world, data, this);
      }
   }

   private void stationFailed(MinecraftClientData data, StationCrowd station) {
      long key = station.id;
      // A station with nothing to walk on is tried less and less often: 10 s, 20 s, ... up to about 5 min.
      int failures = station.waitingForChunks() ? 0 : this.stationFailures.merge(key, 1, Integer::sum) - 1;
      this.failedStations.put(key, this.tick + (200L << Math.min(5, failures)));
      this.lastBuildFailure = "station " + key + ": " + station.lastBuildInfo;
      MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Graph of station {} not built: {}", key, station.lastBuildInfo);
      DebugRecorder.get().event("station FAILED", key + " " + stationName(data, key, station.lone) + ": " + station.lastBuildInfo);
   }

   void remapStation(StationCrowd station, NavGraph oldGraph) {
      for (Npc npc : this.npcs) {
         if (npc.station == station && (npc.isOnFoot() || npc.state == Npc.State.LIFT_RIDE) && npc.state != Npc.State.BOARD_STEP) {
            station.remap(npc);
         }
      }
   }

   private void enforceCap(ClientWorld world, Vec3d playerPos) {
      int max = CrowdConfig.get().maxNpcs;
      if (this.npcs.size() > max) {
         List<Npc> candidates = new ArrayList<>(this.npcs);
         candidates.sort((a, b) -> Double.compare(playerPos.squaredDistanceTo(b.x, b.y, b.z), playerPos.squaredDistanceTo(a.x, a.y, a.z)));
         int toRemove = this.npcs.size() - max;

         for (Npc npc : candidates) {
            if (toRemove <= 0) {
               break;
            }

            if (!npc.fadingOut && npc.state != Npc.State.DONE) {
               Visibility.Result v = Visibility.check(world, npc.x, npc.y, npc.z);
               if (v == Visibility.Result.HIDDEN) {
                  npc.setState(Npc.State.DONE);
                  toRemove--;
               } else if (v == Visibility.Result.FAR) {
                  npc.fadingOut = true;
                  toRemove--;
               }
            }
         }

         this.npcs.removeIf(n -> n.state == Npc.State.DONE);
      }
   }
}
