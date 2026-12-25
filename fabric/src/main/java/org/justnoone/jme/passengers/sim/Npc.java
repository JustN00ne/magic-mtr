package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.nav.NavNode;
import org.justnoone.jme.passengers.skin.SkinProfile;
import org.justnoone.jme.passengers.skin.SkinRepository;
import org.justnoone.jme.passengers.util.Hash;
import java.util.List;

public final class Npc {
   public final long seed;
   public final String name;
   /** Once it wears a real skin it keeps it: nobody changes clothes in front of the player. */
   private SkinProfile skin;
   public final Npc.Archetype archetype;
   public final org.justnoone.jme.passengers.brain.PassengerProfile profile;
   public Npc.State state = Npc.State.WAITING;
   public int stateTicks;
   public double x;
   public double y;
   public double z;
   public double prevX;
   public double prevY;
   public double prevZ;
   public float yaw;
   public float prevYaw;
   public boolean walking;
   public float limb;
   public float prevLimb;
   public float limbAmp;
   public float prevLimbAmp;
   public double curSpeed;
   public double moveSpeed;
   public double moveDirX;
   public double moveDirZ;
   public double leaveDirX;
   public double leaveDirZ;
   public int blockedTicks;
   public int totalBlockedTicks;
   public boolean squeezing;
   public double speedFactor;
   public final double lateralOffset;
   public double paceFactor = 1.0;
   public float alpha = 1.0F;
   public float prevAlpha = 1.0F;
   public boolean hidden;
   public boolean fadingOut;
   public int gestureTicks;
   public final boolean prefersLift;
   public boolean avoidLifts;
   public TrainCrowd train;
   public int car;
   public double lx;
   public double ly;
   public double lz;
   public double prevLx;
   public double prevLy;
   public double prevLz;
   public double targetLx;
   public double targetLy;
   public double targetLz;
   public double doorWx;
   public double doorWy;
   public double doorWz;
   public boolean mustLeave;
   public long destPlatform;
   public boolean transferAtDest;
   public int phoneTicks;
   public final boolean phoneUser;
   public double lookX;
   public double lookZ;
   public int lookTicks;
   public float lookPitch;
   public boolean sitting;
   public Npc leader;
   public long preparedFor;
   public boolean playerProxy;
   public boolean hurrying;
   public int doorWaitTicks;
   public int reactionTicks;
   public final int idleOffset;
   public double stepAccum;
   public Journey journey;
   public StationCrowd station;
   public NavNode node;
   public List<NavNode> path;
   public int pathIndex;
   public NavNode target;
   public boolean exiting;
   public NavNode queueCell;
   public boolean pseudoExit;
   public boolean waitHidden;
   /** The train stop (see TrainCrowd) whose doors this person has no way to: it is not asked to board there again. */
   public long unreachableStop;
   public long platformId;
   public int lastProgressIndex = -1;
   public int stuckTicks;
   public boolean replanned;
   public double segFromX;
   public double segFromY;
   public double segFromZ;
   public double segToX;
   public double segToY;
   public double segToZ;
   public double segProgress;
   public long liftId;
   public int liftFloorFrom = -1;
   public int liftFloorTo = -1;
   public int liftWaitTicks;
   public double cabinLx;
   public double cabinLz;
   public final float idlePhase;

   public Npc(long seed) {
      this.seed = seed;
      this.name = SkinRepository.get().acquire(seed);
      CrowdConfig cfg = CrowdConfig.get();
      // MAGIC passengers: the personality that chooses the journey also sets how the person walks.
      this.profile = Passengers.profile(seed);
      switch (this.profile.personality) {
         case ELDERLY:
         case ACCESSIBILITY:
            this.archetype = Npc.Archetype.ELDERLY;
            break;
         case TOURIST:
            this.archetype = Npc.Archetype.TOURIST;
            break;
         case STUDENT:
            this.archetype = Npc.Archetype.YOUNG;
            break;
         default:
            this.archetype = Npc.Archetype.COMMUTER;
      }

      double u = Hash.unit(seed, 95L);
      double liftShare = cfg.liftShare;
      double phoneShare = cfg.phoneShare;
      switch (this.archetype) {
         case TOURIST:
            this.speedFactor = 0.75 + 0.2 * u;
            phoneShare = Math.min(1.0, phoneShare * 1.5);
            break;
         case ELDERLY:
            this.speedFactor = 0.6 + 0.2 * u;
            liftShare = Math.min(1.0, liftShare * 4.0);
            phoneShare *= 0.3;
            break;
         case YOUNG:
            this.speedFactor = 0.95 + 0.25 * u;
            phoneShare = Math.min(1.0, phoneShare * 1.8);
            break;
         default:
            this.speedFactor = 0.9 + 0.25 * u;
      }

      this.prefersLift = this.profile.stepFree() || Hash.unit(seed, 4599L) < liftShare;
      if (this.profile.personality == org.justnoone.jme.passengers.brain.PassengerProfile.Personality.IMPATIENT) {
         this.speedFactor = Math.min(1.35, this.speedFactor * 1.15);
      }
      this.idlePhase = (float)(Hash.unit(seed, 7454L) * Math.PI * 2.0);
      this.lateralOffset = (Hash.unit(seed, 423L) - 0.5) * 0.5;
      this.phoneUser = Hash.unit(seed, 158L) < phoneShare;
      this.idleOffset = (int)(seed & 63L);
   }

   public double benchAffinity() {
      switch (this.archetype) {
         case TOURIST:
            return 0.5;
         case ELDERLY:
            return 0.9;
         case YOUNG:
            return 0.25;
         default:
            return 0.2;
      }
   }

   public void rollIdle() {
      if ((this.stateTicks + this.idleOffset) % 100 == 0) {
         long h = Hash.of(this.seed, (long)this.stateTicks / 100L, 30L);
         if (this.phoneTicks == 0 && this.phoneUser && Hash.unit(h) < 0.35) {
            this.phoneTicks = 200 + Hash.nextInt(h, 400);
         }
      }
   }

   public SkinProfile skin() {
      if (this.skin == null || !this.skin.resolved) {
         this.skin = SkinRepository.get().get(this.name);
      }

      return this.skin;
   }

   public void setState(Npc.State s) {
      if (this.state != s) {
         if (s == Npc.State.DONE && !this.playerProxy) {
            if (this.journey != null) {
               CrowdManager.get().journeys().suspend(this, CrowdManager.get().tick());
               this.journey = null;
            }

            SkinRepository.get().release(this.name);
         }

         if (this.state == Npc.State.WAITING && (s == Npc.State.BOARD_STEP || s == Npc.State.BOARD_TO_SPOT)) {
            this.rememberWait();
         }

         this.state = s;
         this.stateTicks = 0;
         if (s != Npc.State.WAITING) {
            this.sitting = false;
         }
      }
   }

   /** MAGIC passengers: how long it waited for its train, compared with how often that line comes. */
   private void rememberWait() {
      Journey.Leg leg = this.journey == null ? null : this.journey.current();
      if (leg != null && leg.boardPlatform == this.platformId) {
         PlatformCrowd pc = JourneyChooser.platformCrowd(this.platformId);
         long headway = pc != null && pc.lastHeadwayTicks > 0 ? pc.lastHeadwayTicks : 20L * CrowdConfig.get().defaultHeadwaySeconds;
         Passengers.memory().recordWait(leg.routeId, this.stateTicks / 20.0, headway / 20.0);
      }
   }

   public void finishJourney() {
      if (this.journey != null) {
         this.journey.phase = Journey.Phase.DONE;
         this.journey = null;
      }
   }

   public boolean isOnTrain() {
      return this.state == Npc.State.RIDING || this.state == Npc.State.ALIGHT_TO_DOOR || this.state == Npc.State.BOARD_TO_SPOT;
   }

   public boolean isOnFoot() {
      return !this.isOnTrain() && this.state != Npc.State.LIFT_RIDE && this.state != Npc.State.DONE;
   }

   public void beginTick() {
      this.prevX = this.x;
      this.prevY = this.y;
      this.prevZ = this.z;
      this.prevYaw = this.yaw;
      this.prevLimb = this.limb;
      this.prevLimbAmp = this.limbAmp;
      this.prevAlpha = this.alpha;
      this.prevLx = this.lx;
      this.prevLy = this.ly;
      this.prevLz = this.lz;
      this.stateTicks++;
      if (this.gestureTicks > 0) {
         this.gestureTicks--;
      }

      if (this.phoneTicks > 0) {
         this.phoneTicks--;
      }

      if (this.lookTicks > 0) {
         this.lookTicks--;
      }
   }

   public void teleport(double nx, double ny, double nz) {
      this.x = this.prevX = nx;
      this.y = this.prevY = ny;
      this.z = this.prevZ = nz;
   }

   public boolean updateBlocked(boolean blocked, int threshold) {
      if (blocked) {
         this.blockedTicks = Math.min(threshold * 4, this.blockedTicks + 1);
      } else if (this.blockedTicks > 0) {
         this.blockedTicks--;
      }

      if (this.blockedTicks > threshold) {
         this.squeezing = true;
      } else if (this.blockedTicks == 0) {
         this.squeezing = false;
      }

      return this.squeezing;
   }

   public void setLocal(double nx, double ny, double nz) {
      this.lx = this.prevLx = nx;
      this.ly = this.prevLy = ny;
      this.lz = this.prevLz = nz;
   }

   public void face(double dx, double dz) {
      if (dx * dx + dz * dz > 1.0E-8) {
         float target = (float)Math.toDegrees(Math.atan2(-dx, dz));
         float diff = wrap(target - this.yaw);
         this.yaw = wrap(this.yaw + Math.max(-25.0F, Math.min(25.0F, diff)));
      }
   }

   public static float wrap(float deg) {
      deg %= 360.0F;
      if (deg >= 180.0F) {
         deg -= 360.0F;
      }

      if (deg < -180.0F) {
         deg += 360.0F;
      }

      return deg;
   }

   public static enum Archetype {
      COMMUTER,
      TOURIST,
      ELDERLY,
      YOUNG;
   }

   public static enum State {
      RIDING,
      ALIGHT_TO_DOOR,
      ALIGHT_STEP,
      ENTERING,
      WALKING,
      WAITING,
      BOARD_STEP,
      BOARD_TO_SPOT,
      LIFT_WAIT,
      LIFT_ENTER,
      LIFT_RIDE,
      LIFT_EXIT,
      LEAVING,
      DONE;
   }
}
