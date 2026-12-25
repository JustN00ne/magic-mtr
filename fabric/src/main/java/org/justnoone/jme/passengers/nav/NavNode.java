package org.justnoone.jme.passengers.nav;

import net.minecraft.util.math.BlockPos;

public final class NavNode {
   public final int x;
   public final int y;
   public final int z;
   public final long key;
   public final double surfaceY;
   public final NavNode.Type type;
   public int moveDx;
   public int moveDz;
   public int gateDx;
   public int gateDz;
   public long liftId;
   public int liftFloor = -1;
   public boolean stairs;
   public int distToTrack = Integer.MAX_VALUE;
   public boolean exit;
   public boolean inStation;
   public boolean platform;
   public boolean marker;
   public double trackDist = 16.0;
   public boolean trackside;
   public boolean bench;
   public float benchYaw = Float.NaN;
   public double groundPenalty;
   /** Nothing above it. */
   public boolean sky;
   /** Outside the station: people come from here and leave to here, through an {@link Entrance}. */
   public boolean street;
   /** The entrance this cell belongs to, if people appear and disappear here. */
   public Entrance entrance;
   /** The cells one can step to from here and what each step costs, set once the graph is complete. */
   NavNode[] links;
   double[] linkCosts;
   /** Soft-ground cells crossed since the last firm one, while the graph is being built. */
   int softRun;
   boolean softGround;
   /** Position in its graph's search tables, set once the graph is complete. */
   int index = -1;
   /** Cells with different zones are never connected; {@code zone} without lifts, {@code liftZone} with them. */
   int zone;
   int liftZone;

   public NavNode(int x, int y, int z, double surfaceY, NavNode.Type type) {
      this.x = x;
      this.y = y;
      this.z = z;
      this.key = BlockPos.asLong(x, y, z);
      this.surfaceY = surfaceY;
      this.type = type;
   }

   public double cx() {
      return (double)this.x + 0.5;
   }

   public double cz() {
      return (double)this.z + 0.5;
   }

   public boolean isRunningEscalator() {
      return this.type == NavNode.Type.ESCALATOR && (this.moveDx != 0 || this.moveDz != 0);
   }

   public boolean isOneWayGate() {
      return this.type == NavNode.Type.GATE && (this.gateDx != 0 || this.gateDz != 0);
   }

   public boolean adjacentTo(NavNode other) {
      return Math.abs(other.x - this.x) + Math.abs(other.z - this.z) == 1 && Math.abs(other.y - this.y) <= 1;
   }

   public double horizontalDistanceSq(double px, double pz) {
      double dx = this.cx() - px;
      double dz = this.cz() - pz;
      return dx * dx + dz * dz;
   }

   public static enum Type {
      NORMAL,
      GATE,
      DOOR,
      ESCALATOR,
      LIFT;
   }
}
