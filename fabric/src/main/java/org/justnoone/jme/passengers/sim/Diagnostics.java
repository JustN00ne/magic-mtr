package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.nav.BlockRules;
import org.justnoone.jme.passengers.nav.NavGraph;
import org.justnoone.jme.passengers.nav.NavNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

public final class Diagnostics {
   private Diagnostics() {
   }

   private static StationCrowd stationNear(CrowdManager manager, double x, double y, double z) {
      StationCrowd best = null;
      double bestD = Double.MAX_VALUE;

      for (StationCrowd s : manager.stations()) {
         if (s.graph() != null) {
            double dx = s.centerX - x;
            double dz = s.centerZ - z;
            double d = dx * dx + dz * dz;
            if (d < bestD) {
               bestD = d;
               best = s;
            }
         }
      }

      return best;
   }

   private static String describe(ClientWorld world, BlockPos pos) {
      BlockState state = world.getBlockState(pos);
      BlockRules.Kind kind = BlockRules.kind(state, world, pos);
      String id = org.justnoone.jme.compat.PassengerCompat.blockId(state.getBlock()).toString();
      StringBuilder sb = new StringBuilder(id).append(" -> ").append(kind);
      if (kind == BlockRules.Kind.SOLID || kind == BlockRules.Kind.THIN) {
         sb.append(", top ")
            .append(String.format("%.2f", BlockRules.shapeTop(state, world, pos)))
            .append(BlockRules.isWideFloor(state, world, pos) ? ", wide" : ", NARROW (not a floor)")
            .append(BlockRules.isStairs(state, world, pos) ? ", stairs" : "");
      }

      return sb.toString();
   }

   public static List<String> cell(MinecraftClient client, CrowdManager manager) {
      List<String> lines = new ArrayList<>();
      ClientWorld world = client.world;
      if (world != null && client.player != null) {
         double px = client.player.getX();
         double py = client.player.getY();
         double pz = client.player.getZ();
         int x = (int)Math.floor(px);
         int y = (int)Math.floor(py + 0.05);
         int z = (int)Math.floor(pz);
         lines.add("cell " + x + "/" + y + "/" + z + " (player at " + String.format("%.2f/%.2f/%.2f", px, py, pz) + ")");
         lines.add("  head  y+1: " + describe(world, new BlockPos(x, y + 1, z)));
         lines.add("  feet  y  : " + describe(world, new BlockPos(x, y, z)));
         lines.add("  floor y-1: " + describe(world, new BlockPos(x, y - 1, z)));
         StationCrowd station = stationNear(manager, px, py, pz);
         if (station == null) {
            lines.add("  no station graph built near here");
            return lines;
         } else {
            NavGraph graph = station.graph();
            lines.add("  nearest graph: station " + station.id + " (" + graph.size() + " cells)");
            NavNode node = null;

            for (int dy = -1; dy <= 1 && node == null; dy++) {
               node = graph.get(BlockPos.asLong(x, y + dy, z));
            }

            if (node == null) {
               NavNode near = graph.nearest(px, py, pz, 3.0);
               lines.add(
                  "  NOT a graph cell (y-1..y+1). Nearest cell: "
                     + (near == null ? "none within 3 blocks" : near.x + "/" + near.y + "/" + near.z + " surface " + String.format("%.2f", near.surfaceY))
               );
               return lines;
            } else {
               lines.add(
                  "  graph cell "
                     + node.x
                     + "/"
                     + node.y
                     + "/"
                     + node.z
                     + ": type "
                     + node.type
                     + ", surface "
                     + String.format("%.2f", node.surfaceY)
                     + (node.stairs ? ", stairs" : "")
                     + (node.platform ? ", platform" : "")
                     + (node.trackside ? ", trackside" : "")
                     + (node.exit ? ", EXIT" : "")
                     + (node.inStation ? ", in station area" : ", outside station area")
                     + ", distToTrack "
                     + node.distToTrack
                     + ", trackDist "
                     + String.format("%.1f", node.trackDist)
                     + (node.liftId != 0L ? ", lift " + node.liftId : "")
                     + (node.bench ? ", bench" : "")
                     + (node.groundPenalty > 0.0 ? ", penalty " + node.groundPenalty : "")
               );
               int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
               String[] names = new String[]{"east", "west", "south", "north"};

               for (int i = 0; i < 4; i++) {
                  StringBuilder sb = new StringBuilder("  ").append(names[i]).append(": ");
                  boolean any = false;

                  for (int dy = -1; dy <= 1; dy++) {
                     NavNode m = graph.get(BlockPos.asLong(node.x + dirs[i][0], node.y + dy, node.z + dirs[i][1]));
                     if (m != null) {
                        any = true;
                        sb.append("cell at y")
                           .append(dy >= 0 ? "+" : "")
                           .append(dy)
                           .append(" surface ")
                           .append(String.format("%.2f", m.surfaceY))
                           .append(m.stairs ? " (stairs)" : "")
                           .append(NavGraph.stepOk(node, m) ? " step ok" : " STEP TOO HIGH")
                           .append("; ");
                     }
                  }

                  if (!any) {
                     sb.append("no cell (").append(describe(world, new BlockPos(node.x + dirs[i][0], node.y, node.z + dirs[i][1]))).append(")");
                  }

                  lines.add(sb.toString());
               }

               return lines;
            }
         }
      } else {
         return lines;
      }
   }

   public static List<String> why(MinecraftClient client, CrowdManager manager) {
      List<String> lines = new ArrayList<>();
      if (client.player == null) {
         return lines;
      } else {
         double px = client.player.getX();
         double py = client.player.getY();
         double pz = client.player.getZ();
         StationCrowd station = stationNear(manager, px, py, pz);
         if (station == null) {
            lines.add("no station graph built near here");
            return lines;
         } else {
            NavGraph graph = station.graph();
            PlatformCrowd nearest = null;
            double bestD = Double.MAX_VALUE;

            for (PlatformCrowd pc : station.platforms()) {
               for (NavNode n : graph.platformEdges(pc.platformId)) {
                  double d = n.horizontalDistanceSq(px, pz);
                  if (d < bestD) {
                     bestD = d;
                     nearest = pc;
                  }
               }
            }

            if (nearest == null) {
               lines.add("station " + station.id + ": no platform with edge cells (see /magicpassengers debug)");
               return lines;
            } else {
               List<NavNode> edges = graph.platformEdges(nearest.platformId);
               lines.add(
                  "station "
                     + station.id
                     + ", platform "
                     + nearest.platformId
                     + ": "
                     + edges.size()
                     + " edge cells, graph "
                     + graph.size()
                     + " cells, "
                     + graph.entrances().size()
                     + " entrances"
               );
               Set<NavNode> seen = new HashSet<>(edges);
               ArrayDeque<NavNode> queue = new ArrayDeque<>(edges);
               int stairsReached = 0;
               int exitsReached = 0;
               int gates = 0;
               int doors = 0;
               int lifts = 0;
               int escalators = 0;
               double minY = Double.MAX_VALUE;
               double maxY = -Double.MAX_VALUE;

               while (!queue.isEmpty()) {
                  NavNode nx = queue.poll();
                  minY = Math.min(minY, nx.surfaceY);
                  maxY = Math.max(maxY, nx.surfaceY);
                  if (nx.stairs) {
                     stairsReached++;
                  }

                  if (nx.exit) {
                     exitsReached++;
                  }

                  if (nx.type == NavNode.Type.GATE) {
                     gates++;
                  }

                  if (nx.type == NavNode.Type.DOOR) {
                     doors++;
                  }

                  if (nx.type == NavNode.Type.ESCALATOR) {
                     escalators++;
                  }

                  if (nx.liftId != 0L) {
                     lifts++;
                  }

                  graph.forEachNeighbour(nx, false, (m, cost) -> {
                     if (seen.add(m)) {
                        queue.add(m);
                     }
                  });
               }

               int stairsTotal = 0;
               int blockedStairs = 0;
               List<String> blocked = new ArrayList<>();

               for (NavNode nxx : graph.allNodes()) {
                  if (nxx.stairs) {
                     stairsTotal++;
                     if (!seen.contains(nxx)) {
                        blockedStairs++;
                        if (blocked.size() < 6) {
                           blocked.add(nxx.x + "/" + nxx.y + "/" + nxx.z);
                        }
                     }
                  }
               }

               lines.add(
                  "  reachable from the platform: "
                     + seen.size()
                     + " cells, heights "
                     + String.format("%.1f..%.1f", minY, maxY)
                     + ", stairs cells "
                     + stairsReached
                     + "/"
                     + stairsTotal
                     + ", gates "
                     + gates
                     + ", doors "
                     + doors
                     + ", escalators "
                     + escalators
                     + ", lift landings "
                     + lifts
                     + ", entrance cells "
                     + exitsReached
                     + "/"
                     + graph.exits().size()
               );
               if (exitsReached == 0) {
                  lines.add(
                     "  NO ENTRANCE REACHABLE."
                        + (
                           blockedStairs > 0
                              ? " Stairs cells in the graph but not reachable from the platform: "
                                 + blockedStairs
                                 + " (e.g. "
                                 + String.join(", ", blocked)
                                 + "): stand on the first step and run /magicpassengers cell to see which move fails."
                              : (
                                 stairsTotal == 0
                                    ? " The graph has no stairs cell at all: the steps are not recognised as stairs, or their cells are not walkable (stand on one and run /magicpassengers cell)."
                                    : " Every stairs cell is reachable: the way beyond the stairs does not reach an exit (a door, a gate, an unloaded chunk, or the box border inside the station area)."
                              )
                        )
                  );
               }

               int stuck = 0;
               String sample = null;

               for (Npc npc : manager.npcs()) {
                  if (npc.station == station && npc.state == Npc.State.LEAVING && npc.waitHidden) {
                     stuck++;
                     if (sample == null) {
                        sample = String.format("%.1f/%.1f/%.1f", npc.x, npc.y, npc.z);
                     }
                  }
               }

               if (stuck > 0) {
                  lines.add("  people waiting to be out of sight (no exit reached): " + stuck + ", e.g. at " + sample);
               }

               return lines;
            }
         }
      }
   }
}
