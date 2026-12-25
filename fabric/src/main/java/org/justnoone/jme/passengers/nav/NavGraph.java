package org.justnoone.jme.passengers.nav;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.util.Hash;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.world.BlockView;
import net.minecraft.util.math.BlockPos.Mutable;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public final class NavGraph {
   private static final double MAX_STEP_UP = 0.6;
   private static final double MAX_STEP_STAIRS = 1.55;
   private static final double MAX_STEP_DOWN = 1.05;
   private static final double LIFT_EDGE_COST = 12.0;
   private static final double EDGE_LANE_PENALTY = 0.75;
   private static final double SECOND_LANE_PENALTY = 0.25;
   private static final double LEVEL_TOLERANCE = 0.6;
   private static final double EXIT_TRACK_DISTANCE = 5.0;
   private static final double TRACKSIDE_PENALTY = 4.0;
   private static final double NEAR_TRACK_PENALTY = 1.5;
   private static final int[][] DIRECTIONS = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
   /** How far people are looked for past the station and across grass: enough for a path, not for the whole field. */
   private static final int OUTSIDE_REACH = 8;
   private static final int SOFT_GROUND_REACH = 24;
   private final Long2ObjectOpenHashMap<NavNode> nodes = new Long2ObjectOpenHashMap<>();
   private final List<NavNode> exits = new ArrayList<>();
   private List<Entrance> entrances = Collections.emptyList();
   private java.util.Set<BlockPos> entranceMarkers = Collections.emptySet();
   private final Map<Long, List<NavNode>> platformEdges = new HashMap<>();
   private final Map<Long, List<NavNode>> platformWaits = new HashMap<>();
   private final Map<Long, Map<Integer, NavNode>> liftLandings = new HashMap<>();
   private final List<BlockPos> dynamicBlocks = new ArrayList<>();
   private long dynamicHash;
   private final NavGraph.Bounds bounds;
   private NavGraph.Bounds stationArea;
   /** Cells looked at by every search so far (client thread only), to limit the work done in one tick. */
   private static long totalExpansions;
   /** Search tables, by {@link NavNode#index}. An entry counts only if its stamp is the current search's. */
   private double[] searchCost = new double[0];
   private NavNode[] searchFrom = new NavNode[0];
   private int[] searchStamp = new int[0];
   private int[] searchDone = new int[0];
   private NavNode[] byIndex = new NavNode[0];
   private int searchId;
   private final CostHeap open = new CostHeap();
   private double minStepCost = 1.0;

   public static boolean stepOk(NavNode from, NavNode to) {
      double diff = to.surfaceY - from.surfaceY;
      if (diff < -1.05) {
         return false;
      } else if (diff <= 0.6) {
         return true;
      } else {
         boolean stairsOrEscalator = from.stairs || to.stairs || from.type == NavNode.Type.ESCALATOR || to.type == NavNode.Type.ESCALATOR;
         return stairsOrEscalator && diff <= 1.55;
      }
   }

   private NavGraph(NavGraph.Bounds bounds) {
      this.bounds = bounds;
   }

   public int size() {
      return this.nodes.size();
   }

   public NavGraph.Bounds bounds() {
      return this.bounds;
   }

   public Collection<NavNode> allNodes() {
      return this.nodes.values();
   }

   public NavNode get(long key) {
      return this.nodes.get(key);
   }

   public List<NavNode> exits() {
      return this.exits;
   }

   public List<Entrance> entrances() {
      return this.entrances;
   }

   /** Whether two cells are connected, by lift if need be. */
   public static boolean connected(NavNode a, NavNode b) {
      return a.liftZone == b.liftZone;
   }

   /** The way out: to the entrance's portal, then to one of its cells. Null if there is none. */
   public List<NavNode> pathOut(NavNode from, Entrance entrance, NavNode cell, boolean avoidLifts, long laneSeed) {
      return this.join(this.findPathTo(from, entrance.portal, avoidLifts, 30000, laneSeed), entrance.portal, cell, avoidLifts, laneSeed);
   }

   /** The way in: from one of the entrance's cells to its portal, then to a spot. Null if there is none. */
   public List<NavNode> pathIn(NavNode cell, Entrance entrance, NavNode to, boolean avoidLifts, long laneSeed) {
      return this.join(this.findPathTo(cell, entrance.portal, avoidLifts, 30000, laneSeed), entrance.portal, to, avoidLifts, laneSeed);
   }

   private List<NavNode> join(List<NavNode> first, NavNode middle, NavNode to, boolean avoidLifts, long laneSeed) {
      List<NavNode> second = first == null ? null : this.findPathTo(middle, to, avoidLifts, 30000, laneSeed);
      if (second != null) {
         first.addAll(second);
         return first;
      } else {
         return null;
      }
   }

   public List<NavNode> platformEdges(long platformId) {
      return this.platformEdges.getOrDefault(platformId, Collections.emptyList());
   }

   public List<NavNode> platformWaits(long platformId) {
      return this.platformWaits.getOrDefault(platformId, Collections.emptyList());
   }

   public Map<Integer, NavNode> liftLandings(long liftId) {
      return this.liftLandings.getOrDefault(liftId, Collections.emptyMap());
   }

   /** Reads the world only through the snapshot, so it may run on any thread. */
   public static NavGraph build(
      ChunkSnapshot world,
      NavGraph.Bounds clip,
      NavGraph.Bounds stationArea,
      List<double[]> trackSamples,
      Map<Long, List<double[]>> platformSamples,
      List<NavGraph.LiftInfo> lifts,
      CrowdConfig cfg,
      double clearance
   ) {
      NavGraph graph = new NavGraph(clip);
      graph.stationArea = stationArea;
      LongOpenHashSet forbidden = forbiddenCells(trackSamples, clearance);
      LongOpenHashSet failed = new LongOpenHashSet();
      LongOpenHashSet enqueued = new LongOpenHashSet();
      ArrayDeque<NavNode> queue = new ArrayDeque<>();
      Mutable pos = new Mutable();
      int reach = (int)Math.ceil(cfg.trackClearance) + 2;
      NavGraph.Bounds explored = stationArea;

      for (List<double[]> samples : platformSamples.values()) {
         for (int i = 0; i < samples.size(); i += 4) {
            double[] s = samples.get(i);
            int bx = (int)Math.floor(s[0]);
            int by = (int)Math.floor(s[1]);
            int bz = (int)Math.floor(s[2]);
            explored = explored.including(bx, bz);

            for (int dx = -reach; dx <= reach; dx++) {
               for (int dz = -reach; dz <= reach; dz++) {
                  for (int dy = -1; dy <= 3; dy++) {
                     NavNode n = graph.obtain(world, bx + dx, by + dy, bz + dz, forbidden, failed, pos);
                     if (n != null && enqueued.add(n.key)) {
                        queue.add(n);
                     }
                  }
               }
            }
         }
      }

      explored = explored.grow(OUTSIDE_REACH);

      while (!queue.isEmpty() && graph.nodes.size() < cfg.maxGraphNodes) {
         NavNode n = queue.poll();
         if (n.softRun > SOFT_GROUND_REACH || n.sky && !explored.containsXZ(n.x, n.z)) {
            continue;
         }

         for (int[] d : DIRECTIONS) {
            for (int dy = -1; dy <= 1; dy++) {
               NavNode m = graph.obtain(world, n.x + d[0], n.y + dy, n.z + d[1], forbidden, failed, pos);
               if (m != null && stepOk(n, m) && enqueued.add(m.key)) {
                  m.softRun = m.sky && m.softGround ? n.softRun + 1 : 0;
                  queue.add(m);
               }
            }
         }
      }

      NavGraph.SampleIndex trackIndex = new NavGraph.SampleIndex(trackSamples);
      List<double[]> allPlatformSamples = new ArrayList<>();

      for (List<double[]> l : platformSamples.values()) {
         allPlatformSamples.addAll(l);
      }

      NavGraph.SampleIndex platformIndex = new NavGraph.SampleIndex(allPlatformSamples);
      graph.computeDistToTrack(forbidden);
      graph.markLifts(lifts);
      graph.markTrackProximity(trackIndex, platformIndex, clearance);
      graph.markStreet();
      graph.markPlatforms(platformSamples, clearance);
      graph.dynamicHash = graph.computeDynamicHash(world);
      graph.prepareSearch();
      List<int[]> signs = new ArrayList<>();

      for (BlockPos sign : world.entranceSigns()) {
         signs.add(new int[]{sign.getX(), sign.getY(), sign.getZ()});
      }

      List<int[]> markers = new ArrayList<>();

      for (BlockPos marker : world.entranceMarkers()) {
         markers.add(new int[]{marker.getX(), marker.getY(), marker.getZ()});
      }

      graph.entranceMarkers = new java.util.HashSet<>(world.entranceMarkers());
      graph.findEntrances(signs, markers);
      return graph;
   }

   private void markTrackProximity(NavGraph.SampleIndex trackIndex, NavGraph.SampleIndex platformIndex, double clearance) {
      double platformArea = clearance + 7.0;

      for (NavNode n : this.nodes.values()) {
         double[] p = platformIndex.nearest(n.cx(), n.cz(), platformArea);
         n.platform = p != null && Math.abs(n.surfaceY - p[1]) <= 2.5;
         double[] rail = trackIndex.nearest(n.cx(), n.cz(), 16.0);
         n.trackDist = rail == null ? 16.0 : Math.sqrt(n.horizontalDistanceSq(rail[0], rail[2]));
         n.trackside = !n.platform
            && !n.marker
            && n.type == NavNode.Type.NORMAL
            && n.distToTrack <= 2
            && rail != null
            && n.trackDist <= clearance + 3.5
            && n.surfaceY <= rail[1] + 0.4;
      }
   }

   private NavNode obtain(ChunkSnapshot world, int x, int y, int z, LongOpenHashSet forbidden, LongOpenHashSet failed, Mutable pos) {
      long key = BlockPos.asLong(x, y, z);
      NavNode existing = this.nodes.get(key);
      if (existing != null) {
         return existing;
      } else if (!failed.contains(key) && this.bounds.contains(x, y, z) && !forbidden.contains(key)) {
         NavNode n = createNode(world, x, y, z, pos);
         if (n == null) {
            failed.add(key);
            return null;
         } else {
            n.sky = world.openSky(x, y, z);
            this.nodes.put(key, n);
            if (n.type == NavNode.Type.ESCALATOR) {
               this.dynamicBlocks.add(new BlockPos(x, y, z));
            }

            return n;
         }
      } else {
         failed.add(key);
         return null;
      }
   }

   private static NavNode createNode(BlockView world, int x, int y, int z, Mutable pos) {
      pos.set(x, y, z);
      BlockState feet = world.getBlockState(pos);
      BlockRules.Kind feetKind = BlockRules.kind(feet, world, pos);
      pos.set(x, y + 1, z);
      BlockState head = world.getBlockState(pos);
      BlockRules.Kind headKind = BlockRules.kind(head, world, pos);
      if (!BlockRules.passable(headKind)) {
         return null;
      } else {
         boolean stairs = false;
         boolean marker = false;
         BlockState ground = null;
         NavNode.Type type = NavNode.Type.NORMAL;
         double surface;
         if (feetKind == BlockRules.Kind.ESCALATOR) {
            pos.set(x, y, z);
            double top = BlockRules.shapeTop(feet, world, pos);
            surface = (double)y + top;
            if (top > 0.2 && !headPassable(world, x, y + 2, z, pos)) {
               return null;
            }

            type = NavNode.Type.ESCALATOR;
         } else if (BlockRules.passable(feetKind)) {
            pos.set(x, y - 1, z);
            BlockState floor = world.getBlockState(pos);
            BlockRules.Kind floorKind = BlockRules.kind(floor, world, pos);
            if (floorKind == BlockRules.Kind.ESCALATOR) {
               return null;
            }

            double top = floorKind == BlockRules.Kind.SOLID ? BlockRules.shapeTop(floor, world, pos) : 0.0;
            if (floorKind != BlockRules.Kind.SOLID || top < 0.5 || !BlockRules.isWideFloor(floor, world, pos)) {
               return null;
            }

            surface = (double)(y - 1) + top;
            stairs = BlockRules.isStairs(floor, world, pos);
            marker = BlockRules.isPlatformMarker(floor.getBlock()) && floorKind != BlockRules.Kind.TRAIN_DOOR;
            ground = floor;
            if (feetKind == BlockRules.Kind.GATE) {
               type = NavNode.Type.GATE;
            } else if (feetKind == BlockRules.Kind.DOOR) {
               type = NavNode.Type.DOOR;
            }
         } else {
            if (feetKind != BlockRules.Kind.SOLID) {
               return null;
            }

            pos.set(x, y, z);
            double topx = BlockRules.shapeTop(feet, world, pos);
            if (topx > 0.6 || BlockRules.isStairs(feet, world, pos) || !BlockRules.isWideFloor(feet, world, pos)) {
               return null;
            }

            surface = (double)y + topx;
            if (topx > 0.2 && !headPassable(world, x, y + 2, z, pos)) {
               return null;
            }

            marker = BlockRules.isPlatformMarker(feet.getBlock()) && feetKind != BlockRules.Kind.TRAIN_DOOR;
            ground = feet;
         }

         NavNode node = new NavNode(x, y, z, surface, type);
         node.stairs = stairs;
         node.marker = marker;
         if (ground != null && BlockRules.isSoftGround(ground.getBlock())) {
            node.softGround = true;
            node.groundPenalty = CrowdConfig.get().softGroundPenalty;
         }

         if (feetKind == BlockRules.Kind.THIN || headKind == BlockRules.Kind.THIN) {
            node.groundPenalty = node.groundPenalty + CrowdConfig.get().thinObstaclePenalty;
         }

         if (ground != null && BlockRules.isBench(ground.getBlock())) {
            node.bench = true;
            node.stairs = false;
            int[] facing = BlockRules.facingVector(BlockRules.property(ground, "facing"));
            if (facing != null) {
               node.benchYaw = (float)Math.toDegrees(Math.atan2((double)facing[0], (double)(-facing[1])));
            }
         }

         if (type == NavNode.Type.ESCALATOR) {
            String status = BlockRules.property(feet, "status");
            String direction = BlockRules.property(feet, "direction");
            int[] facing = BlockRules.facingVector(BlockRules.property(feet, "facing"));
            if ("true".equals(status) && facing != null) {
               boolean forward = "true".equals(direction);
               node.moveDx = forward ? facing[0] : -facing[0];
               node.moveDz = forward ? facing[1] : -facing[1];
            }
         } else if (type == NavNode.Type.GATE && CrowdConfig.get().respectGateDirection) {
            int[] facing = BlockRules.facingVector(BlockRules.property(feet, "facing"));
            if (facing != null) {
               boolean entrance = BlockRules.isMtrEntranceBarrier(feet);
               boolean exit = BlockRules.isMtrExitBarrier(feet);
               if (entrance) {
                  node.gateDx = facing[0];
                  node.gateDz = facing[1];
               } else if (exit) {
                  node.gateDx = -facing[0];
                  node.gateDz = -facing[1];
               }
            }
         }

         return node;
      }
   }

   private static boolean headPassable(BlockView world, int x, int y, int z, Mutable pos) {
      pos.set(x, y, z);
      BlockState s = world.getBlockState(pos);
      return BlockRules.passable(BlockRules.kind(s, world, pos));
   }

   private static LongOpenHashSet forbiddenCells(List<double[]> samples, double clearance) {
      LongOpenHashSet set = new LongOpenHashSet();
      double r = clearance + 0.5;

      for (double[] s : samples) {
         int minX = (int)Math.floor(s[0] - r);
         int maxX = (int)Math.floor(s[0] + r);
         int minZ = (int)Math.floor(s[2] - r);
         int maxZ = (int)Math.floor(s[2] + r);
         int baseY = (int)Math.floor(s[1]);

         for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
               double dx = (double)x + 0.5 - s[0];
               double dz = (double)z + 0.5 - s[2];
               if (!(dx * dx + dz * dz > r * r)) {
                  for (int y = baseY - 1; y <= baseY + 3; y++) {
                     set.add(BlockPos.asLong(x, y, z));
                  }
               }
            }
         }
      }

      return set;
   }

   private void markLifts(List<NavGraph.LiftInfo> lifts) {
      for (NavGraph.LiftInfo lift : lifts) {
         Map<Integer, NavNode> landings = new HashMap<>();
         double inner = lift.cabinRadius + 0.5;
         double outer = lift.cabinRadius + 3.0;

         for (int floor = 0; floor < lift.floorPositions.size(); floor++) {
            int[] p = lift.floorPositions.get(floor);
            NavNode best = null;
            double bestD = Double.MAX_VALUE;

            for (int dx = -4; dx <= 4; dx++) {
               for (int dz = -4; dz <= 4; dz++) {
                  double d = Math.sqrt((double)(dx * dx + dz * dz));
                  if (!(d < inner) && !(d > outer)) {
                     for (int dy = -1; dy <= 1; dy++) {
                        NavNode n = this.nodes.get(BlockPos.asLong(p[0] + dx, p[1] + dy, p[2] + dz));
                        if (n != null && n.type == NavNode.Type.NORMAL && n.liftId == 0L) {
                           n.liftId = lift.id;
                           n.liftFloor = floor;
                           if (d < bestD) {
                              bestD = d;
                              best = n;
                           }
                        }
                     }
                  }
               }
            }

            if (best != null) {
               landings.put(floor, best);
            }
         }

         if (landings.size() >= 2) {
            this.liftLandings.put(lift.id, landings);
         } else {
            for (NavNode n : this.nodes.values()) {
               if (n.liftId == lift.id) {
                  n.liftId = 0L;
                  n.liftFloor = -1;
               }
            }
         }
      }
   }

   private void computeDistToTrack(LongOpenHashSet forbidden) {
      ArrayDeque<NavNode> queue = new ArrayDeque<>();
      int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

      for (NavNode n : this.nodes.values()) {
         n.distToTrack = Integer.MAX_VALUE;
      }

      for (NavNode n : this.nodes.values()) {
         boolean edge = false;

         for (int[] d : dirs) {
            for (int dy = -1; dy <= 1 && !edge; dy++) {
               if (forbidden.contains(BlockPos.asLong(n.x + d[0], n.y + dy, n.z + d[1]))) {
                  edge = true;
               }
            }
         }

         if (edge) {
            n.distToTrack = 0;
            queue.add(n);
         }
      }

      while (!queue.isEmpty()) {
         NavNode n = queue.poll();
         this.forEachNeighbour(n, false, (m, cost) -> {
            if (m.distToTrack > n.distToTrack + 1) {
               m.distToTrack = n.distToTrack + 1;
               queue.add(m);
            }
         });
      }
   }

   public static boolean exitCandidate(NavNode n) {
      return n.type == NavNode.Type.NORMAL && !n.platform && !n.trackside && !n.inStation && n.liftId == 0L && n.trackDist >= 5.0;
   }

   /** Open air inside the station's area: the way out of a station whose area is larger than its building. */
   static boolean exitCandidateInside(NavNode n) {
      return n.sky && n.type == NavNode.Type.NORMAL && !n.platform && !n.trackside && n.liftId == 0L && n.trackDist >= EXIT_TRACK_DISTANCE;
   }

   private void markStreet() {
      for (NavNode n : this.nodes.values()) {
         n.inStation = this.stationArea.containsXZ(n.x, n.z);
         n.street = exitCandidate(n) && (n.sky || this.bounds.onBoundary(n.x, n.z));
      }
   }

   /** Whether Station Entrance blocks were placed or removed since this graph was built. */
   public boolean entranceMarkersChanged(net.minecraft.client.world.ClientWorld world) {
      return ChunkSnapshot.entranceMarkersChanged(world, this.bounds, this.entranceMarkers);
   }

   void findEntrances(List<int[]> signs) {
      this.findEntrances(signs, new ArrayList<>());
   }

   void findEntrances(List<int[]> signs, List<int[]> markers) {
      Map<Long, List<NavNode>> platforms = new LinkedHashMap<>();

      for (Map.Entry<Long, List<NavNode>> e : this.platformEdges.entrySet()) {
         List<NavNode> waits = this.platformWaits(e.getKey());
         platforms.put(e.getKey(), waits.isEmpty() ? e.getValue() : waits);
      }

      this.entrances = new EntranceFinder(this).find(platforms.values(), signs, markers);

      for (Entrance entrance : this.entrances) {
         for (NavNode n : entrance.cells) {
            if (n.entrance == null) {
               n.entrance = entrance;
               n.exit = true;
               this.exits.add(n);
            }
         }
      }
   }

   private void markPlatforms(Map<Long, List<double[]>> platformSamples, double clearance) {
      double min = clearance;
      double max = clearance + 2.6;
      double platformMax = clearance + 7.0;

      for (Map.Entry<Long, List<double[]>> e : platformSamples.entrySet()) {
         List<double[]> samples = e.getValue();
         NavGraph.SampleIndex index = new NavGraph.SampleIndex(samples);
         List<NavNode> band = new ArrayList<>();
         LongOpenHashSet platformCells = new LongOpenHashSet();

         for (NavNode n : this.nodes.values()) {
            if (n.type == NavNode.Type.NORMAL) {
               double[] nearest = index.nearest(n.cx(), n.cz(), platformMax);
               if (nearest != null && !(Math.abs(n.surfaceY - nearest[1]) > 2.5)) {
                  platformCells.add(n.key);
                  double best = Math.sqrt(n.horizontalDistanceSq(nearest[0], nearest[2]));
                  if (best >= min && best <= max && (n.distToTrack == 0 || !this.canStepTowards(n, nearest))) {
                     band.add(n);
                  }
               }
            }
         }

         List<NavNode> markers = new ArrayList<>();

         for (long key : platformCells) {
            NavNode nx = this.nodes.get(key);
            if (nx != null && nx.marker) {
               markers.add(nx);
            }
         }

         double level = platformLevel(band, markers);
         boolean fromMarkers = markers.size() >= 3;
         List<NavNode> edges = new ArrayList<>();

         for (NavNode nx : band) {
            if (Double.isNaN(level) || Math.abs(nx.surfaceY - level) <= 0.6) {
               edges.add(nx);
            }
         }

         Map<Long, Integer> depth = new HashMap<>();
         ArrayDeque<NavNode> queue = new ArrayDeque<>();

         for (NavNode nxx : edges) {
            depth.put(nxx.key, 0);
            queue.add(nxx);
         }

         List<NavNode> waits = new ArrayList<>();
         List<NavNode> nearEdge = new ArrayList<>();

         while (!queue.isEmpty()) {
            NavNode nxx = queue.poll();
            int d = depth.get(nxx.key);
            boolean onLevel = Double.isNaN(level) || Math.abs(nxx.surfaceY - level) <= 0.6;
            if (nxx.type == NavNode.Type.NORMAL && nxx.liftId == 0L && !nxx.stairs && !nxx.exit && onLevel) {
               if (nxx.distToTrack >= 1 && nxx.distToTrack != Integer.MAX_VALUE) {
                  waits.add(nxx);
               } else {
                  nearEdge.add(nxx);
               }
            }

            if (d < 10) {
               this.forEachNeighbour(nxx, true, (m, cost) -> {
                  if (platformCells.contains(m.key) && !depth.containsKey(m.key) && (Double.isNaN(level) || Math.abs(m.surfaceY - level) <= 0.65)) {
                     depth.put(m.key, d + 1);
                     queue.add(m);
                  }
               });
            }
         }

         if (fromMarkers) {
            int minDist = Integer.MAX_VALUE;

            for (NavNode m : markers) {
               if (Math.abs(m.surfaceY - level) <= 0.6) {
                  minDist = Math.min(minDist, m.distToTrack);
               }
            }

            Set<Long> nearMarker = this.bfsFrom(markers, platformCells, level, 4);
            int finalMin = minDist;
            List<NavNode> filtered = new ArrayList<>(waits);
            filtered.removeIf(nxxx -> !nxxx.bench && (!nearMarker.contains(nxxx.key) || nxxx.distToTrack < finalMin));
            List<NavNode> filteredNear = new ArrayList<>(nearEdge);
            filteredNear.removeIf(nxxx -> !nxxx.bench && (!nearMarker.contains(nxxx.key) || nxxx.distToTrack < finalMin));
            if (!filtered.isEmpty() || !filteredNear.isEmpty()) {
               waits = filtered;
               nearEdge = filteredNear;
            }
         } else if (!Double.isNaN(level)) {
            List<NavNode> raised = new ArrayList<>();

            for (NavNode nxxx : waits) {
               if (nxxx.surfaceY >= level + 0.4) {
                  raised.add(nxxx);
               }
            }

            if (raised.size() >= Math.max(6, (int)Math.ceil((double)waits.size() * 0.25))) {
               waits = raised;
            }
         }

         if (waits.isEmpty()) {
            waits = nearEdge;
         }

         List<NavNode> firm = new ArrayList<>(waits);
         firm.removeIf(nxxxx -> nxxxx.groundPenalty > 0.0 && !nxxxx.bench);
         if (firm.size() >= Math.max(4, (int)Math.ceil((double)waits.size() * 0.3))) {
            waits = firm;
         }

         if (!waits.isEmpty()) {
            Set<Long> reachable = this.bfsFrom(waits, platformCells, level, 12);
            List<NavNode> connected = new ArrayList<>(edges);
            connected.removeIf(nxxxx -> !reachable.contains(nxxxx.key));
            if (!connected.isEmpty()) {
               edges = connected;
            }
         }

         edges.sort((a, b) -> Long.compare(a.key, b.key));
         this.platformEdges.put(e.getKey(), edges);
         waits.sort((a, b) -> Long.compare(a.key, b.key));
         this.platformWaits.put(e.getKey(), waits);
      }
   }

   private static double platformLevel(List<NavNode> band, List<NavNode> markers) {
      Map<Long, Integer> markerCount = new HashMap<>();
      Map<Long, Integer> count = new HashMap<>();

      for (NavNode n : band) {
         count.merge(Math.round(n.surfaceY * 2.0), 1, Integer::sum);
      }

      for (NavNode n : markers) {
         markerCount.merge(Math.round(n.surfaceY * 2.0), 1, Integer::sum);
      }

      long bestBucket = Long.MIN_VALUE;
      int bestCount = 0;

      for (Map.Entry<Long, Integer> e : markerCount.entrySet()) {
         if (e.getValue() > bestCount || e.getValue() == bestCount && e.getKey() > bestBucket) {
            bestCount = e.getValue();
            bestBucket = e.getKey();
         }
      }

      if (bestCount >= 3) {
         return (double)bestBucket / 2.0;
      } else if (band.size() < 3) {
         return Double.NaN;
      } else {
         int needed = Math.max(3, (int)Math.ceil((double)band.size() * 0.2));
         long highest = Long.MIN_VALUE;
         long mostPopulated = Long.MIN_VALUE;
         int most = 0;

         for (Map.Entry<Long, Integer> ex : count.entrySet()) {
            if (ex.getValue() >= needed && ex.getKey() > highest) {
               highest = ex.getKey();
            }

            if (ex.getValue() > most) {
               most = ex.getValue();
               mostPopulated = ex.getKey();
            }
         }

         return (double)(highest == Long.MIN_VALUE ? mostPopulated : highest) / 2.0;
      }
   }

   private Set<Long> bfsFrom(List<NavNode> from, LongOpenHashSet area, double level, int maxDepth) {
      Map<Long, Integer> depth = new HashMap<>();
      ArrayDeque<NavNode> queue = new ArrayDeque<>();

      for (NavNode n : from) {
         if (depth.putIfAbsent(n.key, 0) == null) {
            queue.add(n);
         }
      }

      while (!queue.isEmpty()) {
         NavNode nx = queue.poll();
         int d = depth.get(nx.key);
         if (d < maxDepth) {
            this.forEachNeighbour(nx, true, (m, cost) -> {
               if (area.contains(m.key) && !depth.containsKey(m.key) && (Double.isNaN(level) || Math.abs(m.surfaceY - level) <= 0.65)) {
                  depth.put(m.key, d + 1);
                  queue.add(m);
               }
            });
         }
      }

      return depth.keySet();
   }

   private boolean canStepTowards(NavNode n, double[] s) {
      double dx = s[0] - n.cx();
      double dz = s[2] - n.cz();
      int sx;
      int sz;
      if (Math.abs(dx) >= Math.abs(dz)) {
         sx = dx >= 0.0 ? 1 : -1;
         sz = 0;
      } else {
         sx = 0;
         sz = dz >= 0.0 ? 1 : -1;
      }

      for (int dy = -1; dy <= 1; dy++) {
         NavNode m = this.nodes.get(BlockPos.asLong(n.x + sx, n.y + dy, n.z + sz));
         if (m != null && stepOk(n, m)) {
            return true;
         }
      }

      return false;
   }

   private long computeDynamicHash(BlockView world) {
      long h = 17L;

      for (BlockPos p : this.dynamicBlocks) {
         h = h * 31L + (long)System.identityHashCode(world.getBlockState(p));
      }

      return h;
   }

   public boolean isStale(BlockView world) {
      return this.computeDynamicHash(world) != this.dynamicHash;
   }

   public void forEachNeighbour(NavNode n, boolean avoidLifts, NavGraph.NeighbourConsumer consumer) {
      if (n.links != null) {
         for (int i = 0; i < n.links.length; i++) {
            consumer.accept(n.links[i], n.linkCosts[i]);
         }
      } else {
         this.forEachStep(n, consumer);
      }

      if (!avoidLifts && n.liftId != 0L) {
         Map<Integer, NavNode> landings = this.liftLandings.get(n.liftId);
         if (landings != null) {
            for (Map.Entry<Integer, NavNode> e : landings.entrySet()) {
               if (e.getKey() != n.liftFloor) {
                  consumer.accept(e.getValue(), LIFT_EDGE_COST);
               }
            }
         }
      }
   }

   /** The steps from a cell on foot, looked up in the grid. */
   private void forEachStep(NavNode n, NavGraph.NeighbourConsumer consumer) {
      for (int[] d : DIRECTIONS) {
         if ((!n.isRunningEscalator() || d[0] == n.moveDx && d[1] == n.moveDz) && (!n.isOneWayGate() || d[0] == n.gateDx && d[1] == n.gateDz)) {
            for (int dy = -1; dy <= 1; dy++) {
               NavNode m = this.nodes.get(BlockPos.asLong(n.x + d[0], n.y + dy, n.z + d[1]));
               if (m != null
                  && stepOk(n, m)
                  && (!m.isRunningEscalator() || d[0] == m.moveDx && d[1] == m.moveDz)
                  && (!m.isOneWayGate() || d[0] == m.gateDx && d[1] == m.gateDz)) {
                  double cost = m.isRunningEscalator() ? 0.6 : 1.0 + 0.6 * Math.abs(m.surfaceY - n.surfaceY) + lanePenalty(m);
                  consumer.accept(m, cost);
               }
            }
         }
      }
   }

   private static double lanePenalty(NavNode m) {
      double cost = m.groundPenalty;
      if (m.trackside) {
         return cost + 4.0;
      } else if (!m.platform && m.trackDist < 5.0) {
         return cost + 1.5;
      } else {
         return m.distToTrack == 0 ? cost + 0.75 : cost + (m.distToTrack == 1 ? 0.25 : 0.0);
      }
   }

   /** A graph of these cells only, for tests. */
   static NavGraph ofCells(Collection<NavNode> cells) {
      return ofCells(cells, Collections.emptyList());
   }

   /** A graph of these cells with one platform, for tests. */
   static NavGraph ofCells(Collection<NavNode> cells, List<NavNode> platform) {
      NavGraph graph = new NavGraph(new NavGraph.Bounds(0, 0, 0, 0, 0, 0));

      for (NavNode n : cells) {
         graph.nodes.put(n.key, n);
      }

      graph.platformEdges.put(1L, platform);
      graph.prepareSearch();
      return graph;
   }

   /** Call once every cell and lift is in place. */
   private void prepareSearch() {
      int size = this.nodes.size();
      List<NavNode> all = new ArrayList<>(this.nodes.values());
      this.searchCost = new double[size];
      this.searchFrom = new NavNode[size];
      this.searchStamp = new int[size];
      this.searchDone = new int[size];
      this.byIndex = all.toArray(new NavNode[0]);

      for (int i = 0; i < size; i++) {
         NavNode n = all.get(i);
         n.index = i;
         if (n.isRunningEscalator()) {
            this.minStepCost = 0.6;
         }
      }

      List<NavNode> links = new ArrayList<>();
      double[] costs = new double[DIRECTIONS.length * 3];

      for (NavNode n : all) {
         links.clear();
         this.forEachStep(n, (m, cost) -> {
            costs[links.size()] = cost;
            links.add(m);
         });
         n.links = links.toArray(new NavNode[0]);
         n.linkCosts = Arrays.copyOf(costs, links.size());
      }

      int[] parent = new int[size];

      for (int i = 0; i < size; i++) {
         parent[i] = i;
      }

      for (NavNode n : all) {
         this.forEachNeighbour(n, true, (m, cost) -> parent[root(parent, n.index)] = root(parent, m.index));
      }

      for (NavNode n : all) {
         n.zone = root(parent, n.index);
      }

      for (Map<Integer, NavNode> landings : this.liftLandings.values()) {
         NavNode first = null;

         for (NavNode n : landings.values()) {
            if (first == null) {
               first = n;
            } else {
               parent[root(parent, n.index)] = root(parent, first.index);
            }
         }
      }

      for (NavNode n : all) {
         n.liftZone = root(parent, n.index);
      }
   }

   private static int root(int[] parent, int i) {
      while (parent[i] != i) {
         parent[i] = parent[parent[i]];
         i = parent[i];
      }

      return i;
   }

   public static long totalExpansions() {
      return totalExpansions;
   }

   /** The cheapest way to the nearest cell that is a goal. To go to one known cell use {@link #findPathTo}. */
   public List<NavNode> findPath(NavNode start, Predicate<NavNode> goal, boolean avoidLifts, int maxExpansions) {
      return this.findPath(start, goal, avoidLifts, maxExpansions, 0L);
   }

   public List<NavNode> findPath(NavNode start, Predicate<NavNode> goal, boolean avoidLifts, int maxExpansions, long laneSeed) {
      return this.search(start, goal, null, avoidLifts, maxExpansions, laneSeed);
   }

   public List<NavNode> findPathTo(NavNode start, NavNode target, boolean avoidLifts, int maxExpansions) {
      return this.findPathTo(start, target, avoidLifts, maxExpansions, 0L);
   }

   /** The way to one cell: it searches towards the cell, and gives up at once if nothing connects the two. */
   public List<NavNode> findPathTo(NavNode start, NavNode target, boolean avoidLifts, int maxExpansions, long laneSeed) {
      if (start == null || target == null) {
         return null;
      } else if (start == target) {
         return new ArrayList<>();
      } else {
         NavNode from = this.nodes.get(start.key);
         if (from == null || this.nodes.get(target.key) != target || (avoidLifts ? from.zone != target.zone : from.liftZone != target.liftZone)) {
            return null;
         } else {
            return this.search(from, n -> n == target, target, avoidLifts, maxExpansions, laneSeed);
         }
      }
   }

   private List<NavNode> search(NavNode startCell, Predicate<NavNode> goal, NavNode towards, boolean avoidLifts, int maxExpansions, long laneSeed) {
      if (startCell == null) {
         return null;
      } else if (goal.test(startCell)) {
         return new ArrayList<>();
      } else {
         // The cell may come from this station's previous graph.
         NavNode start = this.nodes.get(startCell.key);
         if (start == null) {
            return null;
         }

         int id = ++this.searchId;
         double[] best = this.searchCost;
         NavNode[] cameFrom = this.searchFrom;
         int[] stamp = this.searchStamp;
         int[] done = this.searchDone;
         CostHeap open = this.open;
         NavNode[] byIndex = this.byIndex;
         open.clear();
         best[start.index] = 0.0;
         cameFrom[start.index] = null;
         stamp[start.index] = id;
         done[start.index] = 0;
         open.add(0.0, start.index);
         int expansions = 0;

         try {
            while (!open.isEmpty() && expansions < maxExpansions) {
               NavNode node = byIndex[open.poll()];
               if (done[node.index] != id) {
                  done[node.index] = id;
                  expansions++;
                  if (goal.test(node)) {
                     return reconstruct(cameFrom, start, node);
                  }

                  double cost = best[node.index];
                  this.forEachNeighbour(node, avoidLifts, (m, step) -> {
                     double c = cost + step + (laneSeed == 0L ? 0.0 : 0.08 * Hash.unit(laneSeed, m.key));
                     if (stamp[m.index] != id || c < best[m.index] - 1.0E-9) {
                        stamp[m.index] = id;
                        best[m.index] = c;
                        cameFrom[m.index] = node;
                        double rest = towards == null ? 0.0 : this.minStepCost * (double)(Math.abs(m.x - towards.x) + Math.abs(m.z - towards.z));
                        // A cell already looked at is looked at again if a cheaper way to it turns up (lifts allow it).
                        done[m.index] = 0;
                        open.add(c + rest, m.index);
                     }
                  });
               }
            }

            return null;
         } finally {
            totalExpansions += (long)expansions;
         }
      }
   }

   private static List<NavNode> reconstruct(NavNode[] cameFrom, NavNode start, NavNode end) {
      ArrayList<NavNode> path = new ArrayList<>();
      NavNode cur = end;

      while (cur != null && cur != start) {
         path.add(cur);
         cur = cameFrom[cur.index];
      }

      Collections.reverse(path);
      return path;
   }

   public NavNode nearest(double x, double y, double z, double maxHorizontal) {
      int r = (int)Math.ceil(maxHorizontal);
      int bx = (int)Math.floor(x);
      int by = (int)Math.floor(y);
      int bz = (int)Math.floor(z);
      NavNode best = null;
      double bestD = Double.MAX_VALUE;

      for (int dx = -r; dx <= r; dx++) {
         for (int dz = -r; dz <= r; dz++) {
            for (int dy = -3; dy <= 3; dy++) {
               NavNode n = this.nodes.get(BlockPos.asLong(bx + dx, by + dy, bz + dz));
               if (n != null && !(Math.abs(n.surfaceY - y) > 2.5)) {
                  double d = n.horizontalDistanceSq(x, z);
                  if (d < bestD && d <= maxHorizontal * maxHorizontal) {
                     bestD = d;
                     best = n;
                  }
               }
            }
         }
      }

      return best;
   }

   public NavNode standable(double x, double y, double z, double tolerance) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int by = (int)Math.floor(y + 0.01);
      NavNode best = null;
      double bestDiff = tolerance;

      for (int dy = -1; dy <= 1; dy++) {
         NavNode n = this.nodes.get(BlockPos.asLong(bx, by + dy, bz));
         if (n != null) {
            double diff = Math.abs(n.surfaceY - y);
            if (diff <= bestDiff) {
               bestDiff = diff;
               best = n;
            }
         }
      }

      return best;
   }

   public static NavNode pick(List<NavNode> list, long seed) {
      return list != null && !list.isEmpty() ? list.get(Hash.nextInt(Hash.of(seed, 156L), list.size())) : null;
   }

   public static final class Bounds {
      public final int minX;
      public final int minY;
      public final int minZ;
      public final int maxX;
      public final int maxY;
      public final int maxZ;

      public Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
         this.minX = Math.min(minX, maxX);
         this.minY = Math.min(minY, maxY);
         this.minZ = Math.min(minZ, maxZ);
         this.maxX = Math.max(minX, maxX);
         this.maxY = Math.max(minY, maxY);
         this.maxZ = Math.max(minZ, maxZ);
      }

      public boolean contains(int x, int y, int z) {
         return x >= this.minX && x <= this.maxX && y >= this.minY && y <= this.maxY && z >= this.minZ && z <= this.maxZ;
      }

      public boolean onBoundary(int x, int z) {
         return x == this.minX || x == this.maxX || z == this.minZ || z == this.maxZ;
      }

      public boolean containsXZ(int x, int z) {
         return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
      }

      public NavGraph.Bounds including(int x, int z) {
         return this.containsXZ(x, z)
            ? this
            : new NavGraph.Bounds(Math.min(this.minX, x), this.minY, Math.min(this.minZ, z), Math.max(this.maxX, x), this.maxY, Math.max(this.maxZ, z));
      }

      public NavGraph.Bounds grow(int amount) {
         return new NavGraph.Bounds(this.minX - amount, this.minY - amount, this.minZ - amount, this.maxX + amount, this.maxY + amount, this.maxZ + amount);
      }
   }

   public static final class LiftInfo {
      public final long id;
      public final List<int[]> floorPositions;
      public final double cabinRadius;

      public LiftInfo(long id, List<int[]> floorPositions, double cabinRadius) {
         this.id = id;
         this.floorPositions = floorPositions;
         this.cabinRadius = cabinRadius;
      }
   }

   public interface NeighbourConsumer {
      void accept(NavNode var1, double var2);
   }

   private static final class SampleIndex {
      private final Map<Long, List<double[]>> cells = new HashMap<>();

      SampleIndex(List<double[]> samples) {
         for (double[] s : samples) {
            this.cells.computeIfAbsent(key(s[0], s[2]), k -> new ArrayList<>()).add(s);
         }
      }

      private static long key(double x, double z) {
         long cx = (long)Math.floor(x / 4.0);
         long cz = (long)Math.floor(z / 4.0);
         return cx << 32 ^ cz & 4294967295L;
      }

      double[] nearest(double x, double z, double radius) {
         int r = (int)Math.ceil(radius / 4.0);
         long cx = (long)Math.floor(x / 4.0);
         long cz = (long)Math.floor(z / 4.0);
         double best = radius * radius;
         double[] found = null;

         // From the middle outwards: once a sample is nearer than the next ring of cells, the rest cannot be.
         for (int ring = 0; ring <= r; ring++) {
            double ringDistance = Math.max(0, ring - 1) * 4.0;
            if (ringDistance * ringDistance > best) {
               break;
            }

            for (int dx = -ring; dx <= ring; dx++) {
               int step = Math.abs(dx) == ring ? 1 : Math.max(1, 2 * ring);

               for (int dz = -ring; dz <= ring; dz += step) {
                  List<double[]> list = this.cells.get(cx + (long)dx << 32 ^ cz + (long)dz & 4294967295L);
                  if (list != null) {
                     for (double[] s : list) {
                        double ox = s[0] - x;
                        double oz = s[2] - z;
                        double d = ox * ox + oz * oz;
                        if (d <= best) {
                           best = d;
                           found = s;
                        }
                     }
                  }
               }
            }
         }

         return found;
      }
   }
}
