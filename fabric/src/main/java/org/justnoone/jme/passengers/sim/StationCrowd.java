package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.MagicPassengersClient;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.ChunkSnapshot;
import org.justnoone.jme.passengers.nav.Entrance;
import org.justnoone.jme.passengers.nav.NavGraph;
import org.justnoone.jme.passengers.nav.NavNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.client.world.ClientWorld;
import org.mtr.core.data.Lift;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Station;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.mtr.mod.client.MinecraftClientData;

public final class StationCrowd {
   private static final int STALE_CHECK_INTERVAL = 200;
   /** Graphs of big stations take seconds to build: one at a time, away from the game's thread. */
   private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "magic-passenger-stations");
      t.setDaemon(true);
      t.setPriority(Thread.MIN_PRIORITY);
      return t;
   });

   private static final class Built {
      final NavGraph graph;
      final List<long[]> missingChunks;
      final String info;

      Built(NavGraph graph, List<long[]> missingChunks, String info) {
         this.graph = graph;
         this.missingChunks = missingChunks;
         this.info = info;
      }
   }

   /** How a build is going. */
   enum Progress {
      NONE, RUNNING, DONE, FAILED
   }

   private Future<Built> building;
   public final long id;
   public final boolean lone;
   private final Map<Long, PlatformCrowd> platforms = new LinkedHashMap<>();
   private final Map<Long, List<int[]>> liftFloors = new HashMap<>();
   private NavGraph graph;
   private long lastStaleCheck;
   private boolean waitingForChunks;
   private final List<int[]> anchorBlocks = new ArrayList<>();
   private final List<long[]> missingChunks = new ArrayList<>();
   public double centerX;
   public double centerY;
   public double centerZ;
   public String lastBuildInfo = "not built";

   StationCrowd(long id) {
      this(id, false);
   }

   StationCrowd(long id, boolean lone) {
      this.id = id;
      this.lone = lone;
   }

   public NavGraph graph() {
      return this.graph;
   }

   public PlatformCrowd platform(long platformId) {
      return this.platforms.get(platformId);
   }

   public Iterable<PlatformCrowd> platforms() {
      return this.platforms.values();
   }

   public List<int[]> liftFloors(long liftId) {
      return this.liftFloors.getOrDefault(liftId, Collections.emptyList());
   }

   List<Platform> currentPlatforms(MinecraftClientData data) {
      List<Platform> list = new ArrayList<>();
      if (this.lone) {
         Platform p = (Platform)data.platformIdMap.get(this.id);
         if (p != null) {
            list.add(p);
         }
      } else {
         Station station = (Station)data.stationIdMap.get(this.id);
         if (station != null) {
            ObjectIterator var4 = station.savedRails.iterator();

            while (var4.hasNext()) {
               Object saved = var4.next();
               if (saved instanceof Platform) {
                  list.add((Platform)saved);
               }
            }
         }
      }

      return list;
   }

   private static int missingEdges(NavGraph graph, List<Platform> platforms) {
      int n = 0;

      for (Platform p : platforms) {
         if (graph.platformEdges(p.getId()).isEmpty()) {
            n++;
         }
      }

      return n;
   }

   /** Reads what the graph needs from MTR and the world, and starts building it. False if it cannot be built now. */
   boolean startBuild(ClientWorld world, MinecraftClientData data) {
      this.waitingForChunks = false;
      List<Platform> list = this.currentPlatforms(data);
      if (list.isEmpty()) {
         this.lastBuildInfo = "no platform found in MTR data";
         return false;
      } else {
         CrowdConfig cfg = CrowdConfig.get();
         Station station = this.lone ? null : (Station)data.stationIdMap.get(this.id);
         Map<Long, List<double[]>> platformSamples = new LinkedHashMap<>();
         double minY = Double.MAX_VALUE;
         double maxY = -Double.MAX_VALUE;
         double sumX = 0.0;
         double sumY = 0.0;
         double sumZ = 0.0;
         int count = 0;
         int minX = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int minZ = Integer.MAX_VALUE;
         int maxZ = Integer.MIN_VALUE;

         for (Platform platform : list) {
            List<double[]> samples = sampleRail(data, platform);
            if (!samples.isEmpty()) {
               platformSamples.put(platform.getId(), samples);

               for (double[] s : samples) {
                  minY = Math.min(minY, s[1]);
                  maxY = Math.max(maxY, s[1]);
                  minX = Math.min(minX, (int)Math.floor(s[0]));
                  maxX = Math.max(maxX, (int)Math.floor(s[0]));
                  minZ = Math.min(minZ, (int)Math.floor(s[2]));
                  maxZ = Math.max(maxZ, (int)Math.floor(s[2]));
                  sumX += s[0];
                  sumY += s[1];
                  sumZ += s[2];
                  count++;
               }
            }
         }

         if (count == 0) {
            this.lastBuildInfo = "no rail geometry for the platforms";
            return false;
         } else {
            this.centerX = sumX / (double)count;
            this.centerY = sumY / (double)count;
            this.centerZ = sumZ / (double)count;
            int margin = cfg.stationMargin;
            int bx0 = minX - margin;
            int bz0 = minZ - margin;
            int bx1 = maxX + margin;
            int bz1 = maxZ + margin;
            int by0 = (int)Math.floor(minY) - 8;
            int by1 = (int)Math.floor(maxY) + 24;
            if (station != null) {
               bx0 = Math.min(bx0, (int)station.getMinX() - 16);
               bz0 = Math.min(bz0, (int)station.getMinZ() - 16);
               bx1 = Math.max(bx1, (int)station.getMaxX() + 16);
               bz1 = Math.max(bz1, (int)station.getMaxZ() + 16);
               by0 = Math.min(by0, (int)station.getMinY());
               by1 = Math.max(by1, (int)station.getMaxY());
            }

            NavGraph.Bounds bounds = new NavGraph.Bounds(bx0, by0, bz0, bx1, by1, bz1);
            NavGraph.Bounds area = station != null
               ? new NavGraph.Bounds((int)station.getMinX(), by0, (int)station.getMinZ(), (int)station.getMaxX(), by1, (int)station.getMaxZ())
               : new NavGraph.Bounds(minX - 12, by0, minZ - 12, maxX + 12, by1, maxZ + 12);

            for (int cx = minX - 4 >> 4; cx <= maxX + 4 >> 4; cx++) {
               for (int cz = minZ - 4 >> 4; cz <= maxZ + 4 >> 4; cz++) {
                  if (!world.isChunkLoaded(cx, cz)) {
                     this.waitingForChunks = true;
                     this.lastBuildInfo = "chunk " + cx + "," + cz + " around the platforms not loaded yet";
                     return false;
                  }
               }
            }

            ChunkSnapshot snapshot = new ChunkSnapshot(world, bounds);
            List<double[]> trackSamples = new ArrayList<>();
            NavGraph.Bounds railBounds = bounds.grow(8);
            Set<Rail> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            ObjectIterator var61 = data.positionsToRail.entrySet().iterator();

            while (var61.hasNext()) {
               Entry<Position, Object2ObjectOpenHashMap<Position, Rail>> e = (Entry<Position, Object2ObjectOpenHashMap<Position, Rail>>)var61.next();
               Position p1 = e.getKey();
               ObjectIterator var70 = e.getValue().entrySet().iterator();

               while (var70.hasNext()) {
                  Entry<Position, Rail> f = (Entry<Position, Rail>)var70.next();
                  Position p2 = f.getKey();
                  Rail rail = f.getValue();
                  if (rail != null && seen.add(rail)) {
                     boolean near = railBounds.contains((int)p1.getX(), (int)p1.getY(), (int)p1.getZ())
                        || railBounds.contains((int)p2.getX(), (int)p2.getY(), (int)p2.getZ());
                     if (near) {
                        trackSamples.addAll(sampleRail(rail, p1, p2));
                     }
                  }
               }
            }

            for (List<double[]> samples : platformSamples.values()) {
               trackSamples.addAll(samples);
            }

            List<NavGraph.LiftInfo> lifts = new ArrayList<>();
            this.liftFloors.clear();

            for (Lift lift : new ArrayList<>(data.lifts)) {
               List<int[]> floors = new ArrayList<>();
               lift.iterateFloors(floor -> {
                  Position p = floor.getPosition();
                  floors.add(new int[]{(int)p.getX(), (int)p.getY(), (int)p.getZ()});
               });
               boolean inside = false;

               for (int[] f : floors) {
                  if (bounds.contains(f[0], f[1], f[2])) {
                     inside = true;
                     break;
                  }
               }

               if (inside && floors.size() >= 2) {
                  double radius = Math.max(lift.getWidth(), lift.getDepth()) / 2.0;
                  lifts.add(new NavGraph.LiftInfo(lift.getId(), floors, radius));
                  this.liftFloors.put(lift.getId(), floors);
               }
            }

            this.building = BUILDER.submit(() -> buildGraph(this.id, snapshot, bounds, area, trackSamples, platformSamples, lifts, list, cfg));
            return true;
         }
      }
   }

   /** Runs on the builder thread. */
   private static Built buildGraph(
      long id,
      ChunkSnapshot world,
      NavGraph.Bounds bounds,
      NavGraph.Bounds area,
      List<double[]> trackSamples,
      Map<Long, List<double[]>> platformSamples,
      List<NavGraph.LiftInfo> lifts,
      List<Platform> list,
      CrowdConfig cfg
   ) {
      long start = System.nanoTime();
      NavGraph built = NavGraph.build(world, bounds, area, trackSamples, platformSamples, lifts, cfg, cfg.trackClearance);
      String clearanceNote = "";
      if (cfg.trackClearance > 0.4 && built.size() > 0 && missingEdges(built, list) > 0) {
         NavGraph retry = NavGraph.build(world, bounds, area, trackSamples, platformSamples, lifts, cfg, 0.4);
         if (missingEdges(retry, list) < missingEdges(built, list) || retry.size() > built.size() * 2) {
            built = retry;
            clearanceNote = " (trackClearance 0.4 chosen automatically: a platform had no edge cell at " + cfg.trackClearance + ")";
         }
      }

      long ms = (System.nanoTime() - start) / 1000000L;
      StringBuilder detail = new StringBuilder();

      for (Entrance entrance : built.entrances()) {
         detail.append(' ').append(entrance.kind).append(" entrance at ")
            .append(entrance.portal.x).append('/').append(entrance.portal.y).append('/').append(entrance.portal.z).append(';');
      }

      for (Platform platform : list) {
         List<NavNode> edges = built.platformEdges(platform.getId());
         String reach = edges.isEmpty() ? "no edge cell" : "NO ENTRANCE REACHABLE";
         for (Entrance entrance : built.entrances()) {
            if (!edges.isEmpty() && NavGraph.connected(edges.get(0), entrance.portal)) {
               reach = "entrance reachable";
               break;
            }
         }

         detail.append(" platform ").append(platform.getId()).append(": ").append(edges.size()).append(" edge cells, ")
            .append(built.platformWaits(platform.getId()).size()).append(" waiting spots, ").append(reach).append(';');
      }

      String info = built.size() + " cells, " + built.entrances().size() + " entrances, " + lifts.size() + " lifts, "
         + trackSamples.size() + " track samples, " + world.missingChunks().size() + " chunks not loaded, bounds "
         + bounds.minX + ".." + bounds.maxX + " / " + bounds.minY + ".." + bounds.maxY + " / " + bounds.minZ + ".." + bounds.maxZ
         + clearanceNote + ";" + detail;
      MagicPassengersClient.LOGGER.info("[MAGIC passengers] Graph for station {} built in {} ms (in the background): {}", id, ms, info);
      return new Built(built, world.missingChunks(), info);
   }

   /** Takes over a finished build, on the client thread. DONE and FAILED are said once. */
   Progress pollBuild(MinecraftClientData data) {
      if (this.building == null) {
         return Progress.NONE;
      }

      if (!this.building.isDone()) {
         return Progress.RUNNING;
      }

      Built built = null;

      try {
         built = this.building.get();
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
      } catch (ExecutionException e) {
         // The world may change while it is read; the next try usually succeeds.
         this.lastBuildInfo = "error: " + e.getCause();
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not build the graph of station {}", this.id, e.getCause());
      }

      this.building = null;
      if (built == null) {
         return Progress.FAILED;
      }

      this.lastBuildInfo = built.info;
      if (built.graph.size() == 0) {
         return Progress.FAILED;
      }

      this.graph = built.graph;
      this.missingChunks.clear();
      this.missingChunks.addAll(built.missingChunks);
      this.anchorBlocks.clear();

      for (Platform platform : this.currentPlatforms(data)) {
         Position mid = platform.getMidPosition();
         this.anchorBlocks.add(new int[]{(int)mid.getX(), (int)mid.getY(), (int)mid.getZ()});
         this.platforms.computeIfAbsent(platform.getId(), pid -> new PlatformCrowd(pid, this));
      }

      return Progress.DONE;
   }

   private boolean missingChunkLoaded(ClientWorld world) {
      for (long[] c : this.missingChunks) {
         if (world.isChunkLoaded((int)c[0], (int)c[1])) {
            return true;
         }
      }

      return false;
   }

   /** Whether the last build stopped only because the platforms' chunks had not arrived. */
   boolean waitingForChunks() {
      return this.waitingForChunks;
   }

   boolean chunksLoaded(ClientWorld world) {
      for (int[] a : this.anchorBlocks) {
         if (!world.isChunkLoaded(a[0] >> 4, a[2] >> 4)) {
            return false;
         }
      }

      return !this.anchorBlocks.isEmpty();
   }

   private static List<double[]> sampleRail(MinecraftClientData data, Platform platform) {
      Position p1 = platform.getRandomPosition();
      Position p2 = platform.getOtherPosition(p1);
      Rail rail = null;
      Object2ObjectOpenHashMap<Position, Rail> inner = (Object2ObjectOpenHashMap<Position, Rail>)data.positionsToRail.get(p1);
      if (inner != null) {
         rail = (Rail)inner.get(p2);
      }

      return sampleRail(rail, p1, p2);
   }

   private static List<double[]> sampleRail(Rail rail, Position p1, Position p2) {
      List<double[]> samples = new ArrayList<>();
      if (rail != null) {
         try {
            double length = rail.railMath.getLength();
            if (length > 0.0 && length < 4096.0) {
               for (double d = 0.0; d <= length; d += 0.5) {
                  Vector v = rail.railMath.getPosition(d, false);
                  if (v != null) {
                     samples.add(new double[]{v.x, v.y, v.z});
                  }
               }

               return samples;
            }
         } catch (RuntimeException var22) {
            samples.clear();
         }
      }

      double x1 = (double)p1.getX() + 0.5;
      double y1 = (double)p1.getY();
      double z1 = (double)p1.getZ() + 0.5;
      double x2 = (double)p2.getX() + 0.5;
      double y2 = (double)p2.getY();
      double z2 = (double)p2.getZ() + 0.5;
      double length = Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1) + (z2 - z1) * (z2 - z1));
      int steps = Math.max(1, (int)Math.ceil(length / 0.5));

      for (int i = 0; i <= steps; i++) {
         double f = (double)i / (double)steps;
         samples.add(new double[]{x1 + (x2 - x1) * f, y1 + (y2 - y1) * f, z1 + (z2 - z1) * f});
      }

      return samples;
   }

   void tick(ClientWorld world, MinecraftClientData data, CrowdManager manager) {
      if (this.graph != null) {
         NavGraph old = this.graph;
         if (this.pollBuild(data) == Progress.DONE) {
            manager.remapStation(this, old);
         }

         if (this.building == null && manager.tick() - this.lastStaleCheck >= STALE_CHECK_INTERVAL) {
            this.lastStaleCheck = manager.tick();
            if (this.chunksLoaded(world) && (this.graph.isStale(world) || this.missingChunkLoaded(world) || this.graph.entranceMarkersChanged(world))) {
               this.startBuild(world, data);
            }
         }

         for (Platform platform : this.currentPlatforms(data)) {
            PlatformCrowd pc = this.platforms.get(platform.getId());
            if (pc != null) {
               pc.tick(world, manager, platform);
            }
         }
      }
   }

   void remap(Npc npc) {
      if (this.graph == null) {
         npc.setState(Npc.State.DONE);
      } else if (npc.state == Npc.State.LIFT_RIDE) {
         npc.target = npc.target == null ? null : this.graph.get(npc.target.key);
         npc.path = null;
      } else {
         NavNode node = this.graph.nearest(npc.x, npc.y, npc.z, 1.5);
         if (node == null) {
            npc.setState(Npc.State.DONE);
         } else {
            npc.node = node;
            npc.target = npc.target == null ? null : this.graph.get(npc.target.key);
            npc.path = null;
         }
      }
   }

   void clear() {
      if (this.building != null) {
         this.building.cancel(false);
         this.building = null;
      }

      for (PlatformCrowd pc : this.platforms.values()) {
         pc.clear();
      }
   }
}
