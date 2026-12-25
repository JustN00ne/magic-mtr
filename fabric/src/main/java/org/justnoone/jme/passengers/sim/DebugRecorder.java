package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.MagicPassengersClient;
import org.justnoone.jme.passengers.config.CrowdConfig;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.mtr.core.data.Platform;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.VehicleExtension;

public final class DebugRecorder {
   private static final DebugRecorder INSTANCE = new DebugRecorder();
   private static final int SNAPSHOT_INTERVAL = 20;
   private static final int RECENT_EVENTS = 8;
   private BufferedWriter out;
   private Path file;
   private long stopAtTick = -1L;
   private long startedTick;
   private long lastSnapshot = -1L;
   private int events;
   private int snapshots;
   private String lastError;
   private final ArrayDeque<String> recent = new ArrayDeque<>();

   private DebugRecorder() {
   }

   public static DebugRecorder get() {
      return INSTANCE;
   }

   public boolean active() {
      return this.out != null;
   }

   public Path file() {
      return this.file;
   }

   public List<String> recentEvents() {
      return new ArrayList<>(this.recent);
   }

   public long secondsLeft(long tick) {
      return this.out == null ? 0L : Math.max(0L, (this.stopAtTick - tick) / 20L);
   }

   public Path start(int seconds, CrowdManager manager) {
      this.stop(manager);

      try {
         Path dir = CrowdConfig.directory().resolve("records");
         Files.createDirectories(dir);
         String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
         this.file = dir.resolve("magic-passengers-" + stamp + ".jsonl.gz");
         this.out = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(this.file)), StandardCharsets.UTF_8), 65536);
         this.startedTick = manager.tick();
         this.stopAtTick = this.startedTick + 20L * (long)Math.max(1, Math.min(3600, seconds));
         this.lastSnapshot = -1L;
         this.events = 0;
         this.snapshots = 0;
         this.lastError = null;
         this.recent.clear();
         this.writeHeader(manager);
         return this.file;
      } catch (IOException | RuntimeException var51) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not start the recording", var51);
         this.closeQuietly();
         return null;
      }
   }

   public Path stop(CrowdManager manager) {
      if (this.out == null) {
         return null;
      } else {
         Path written = this.file;

         try {
            if (manager != null) {
               this.snapshot(manager, true);
            }

            DebugRecorder.Json j = new DebugRecorder.Json()
               .obj()
               .str("t", "end")
               .num("events", (long)this.events)
               .num("snapshots", (long)this.snapshots)
               .num("ticks", manager == null ? 0L : manager.tick() - this.startedTick);
            if (this.lastError != null) {
               j.str("lastError", this.lastError);
            }

            this.line(j.done());
         } catch (RuntimeException var4) {
         }

         this.closeQuietly();
         return written;
      }
   }

   private void closeQuietly() {
      if (this.out != null) {
         try {
            this.out.close();
         } catch (IOException var2) {
         }
      }

      this.out = null;
      this.stopAtTick = -1L;
   }

   public void tick(CrowdManager manager) {
      if (this.out != null) {
         long tick = manager.tick();
         if (this.lastSnapshot < 0L || tick - this.lastSnapshot >= 20L) {
            this.snapshot(manager, false);
            this.lastSnapshot = tick;
         }

         if (tick >= this.stopAtTick) {
            Path written = this.stop(manager);
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null && written != null) {
               client.player.sendMessage(Text.of("[MAGIC passengers] recording saved: " + written.getFileName()), false);
            }
         }
      }
   }

   public void event(String kind, String text) {
      this.recent.addLast(kind + ": " + firstLine(text));

      while (this.recent.size() > 8) {
         this.recent.pollFirst();
      }

      if (this.out != null) {
         this.events++;
         this.line(new DebugRecorder.Json().obj().str("t", "event").num("tick", CrowdManager.get().tick()).str("kind", kind).str("text", text).done());
      }
   }

   public void error(String where, Throwable e) {
      StringBuilder sb = new StringBuilder(where).append(": ").append(e);
      int n = 0;

      for (StackTraceElement el : e.getStackTrace()) {
         sb.append("\n    at ").append(el);
         if (++n >= 25) {
            break;
         }
      }

      this.lastError = firstLine(sb.toString());
      this.event("error", sb.toString());
   }

   private static String firstLine(String s) {
      int i = s.indexOf(10);
      return i < 0 ? s : s.substring(0, i);
   }

   private void line(String json) {
      if (this.out != null) {
         try {
            this.out.write(json);
            this.out.write(10);
         } catch (IOException var3) {
            MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Recording stopped: {}", var3.toString());
            this.closeQuietly();
         }
      }
   }

   private void writeHeader(CrowdManager manager) {
      DebugRecorder.Json j = new DebugRecorder.Json()
         .obj()
         .str("t", "header")
         .str("mod", modVersion("jme"))
         .str("minecraft", modVersion("minecraft"))
         .str("mtr", modVersion("mtr"))
         .str("fabricloader", modVersion("fabricloader"))
         .num("tick", manager.tick());
      List<String> mods = new ArrayList<>();

      try {
         for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
            mods.add(m.getMetadata().getId() + " " + m.getMetadata().getVersion().getFriendlyString());
         }
      } catch (RuntimeException var7) {
      }

      Collections.sort(mods);
      j.strList("mods", mods);

      String config;
      try {
         config = new String(Files.readAllBytes(CrowdConfig.directory().resolve("config.json")), StandardCharsets.UTF_8);
      } catch (IOException | RuntimeException var6) {
         config = "(unreadable: " + var6 + ")";
      }

      j.str("config", config);
      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && client.options != null) {
         j.num("viewDistance", (long)org.justnoone.jme.compat.PassengerCompat.viewDistanceChunks(client))
            .num("fov", (long)org.justnoone.jme.compat.PassengerCompat.fovDegrees(client));
      }

      this.line(j.done());
   }

   private static String modVersion(String id) {
      try {
         return FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("absent");
      } catch (RuntimeException var2) {
         return "?";
      }
   }

   private void snapshot(CrowdManager manager, boolean last) {
      try {
         MinecraftClient client = MinecraftClient.getInstance();
         ClientWorld world = client.world;
         DebugRecorder.Json j = new DebugRecorder.Json().obj().str("t", "snap").num("tick", manager.tick()).bool("last", last);
         if (client.player != null) {
            Vec3d p = client.player.getPos();
            j.nums(
               "player",
               r(p.x),
               r(p.y),
               r(p.z),
               r((double)org.justnoone.jme.compat.PassengerCompat.yaw(client.player)),
               r((double)org.justnoone.jme.compat.PassengerCompat.pitch(client.player))
            );
            Camera cam = client.gameRenderer.getCamera();
            if (cam != null) {
               j.nums(
                  "camera",
                  r(cam.getPos().x),
                  r(cam.getPos().y),
                  r(cam.getPos().z),
                  r((double)cam.getYaw()),
                  r((double)cam.getPitch())
               );
            }
         }

         if (world != null) {
            j.num("timeOfDay", world.getTimeOfDay() % 24000L).num("worldTime", world.getTime());
         }

         j.num("radius", manager.lastRadius())
            .bool("freeWindow", manager.freeWindow())
            .num("maxNpcs", (long)CrowdConfig.get().maxNpcs)
            .num("pathsUsed", (long)manager.pathsUsedThisTick());
         j.key("npcs").arr();

         for (Npc n : manager.npcs()) {
            j.arr()
               .val(n.seed)
               .val(n.state.name())
               .val(r(n.x))
               .val(r(n.y))
               .val(r(n.z))
               .val(r((double)n.alpha))
               .val(n.train == null ? 0L : n.train.vehicleId)
               .val(n.train == null ? -1L : (long)n.car)
               .val(n.platformId)
               .val(n.destPlatform);
            if (n.journey != null) {
               j.val(n.journey.phase.name()).val(n.journey.leg + 1 + "/" + n.journey.legs.size()).val(n.journey.destStation);
            } else {
               j.val("-").val("-").val(0L);
            }

            StringBuilder flags = new StringBuilder();
            if (n.fadingOut) {
               flags.append('f');
            }

            if (n.hidden) {
               flags.append('h');
            }

            if (n.exiting) {
               flags.append('x');
            }

            if (n.mustLeave) {
               flags.append('m');
            }

            if (n.sitting) {
               flags.append('s');
            }

            if (n.hurrying) {
               flags.append('r');
            }

            if (n.leader != null) {
               flags.append('g');
            }

            if (n.waitHidden) {
               flags.append('w');
            }

            if (n.squeezing) {
               flags.append('q');
            }

            j.val(flags.toString()).val((long)n.stateTicks).val(n.path == null ? -1L : (long)(n.path.size() - n.pathIndex)).close();
         }

         j.close();
         j.key("trains").arr();

         for (TrainCrowd t : manager.trains()) {
            j.obj()
               .num("id", t.vehicleId)
               .num("departure", t.departureIndex)
               .num("riders", (long)t.count())
               .num("cars", (long)t.riders.size())
               .bool("disposed", t.disposed)
               .str("state", t.debugLine())
               .close();
         }

         j.close();
         MinecraftClientData data = MinecraftClientData.getInstance();
         j.key("stations").arr();

         for (StationCrowd s : manager.stations()) {
            j.obj()
               .num("id", s.id)
               .bool("lone", s.lone)
               .str("build", s.lastBuildInfo)
               .num("cells", s.graph() == null ? 0L : (long)s.graph().size())
               .num("exits", s.graph() == null ? 0L : (long)s.graph().exits().size());
            j.key("platforms").arr();

            for (PlatformCrowd pc : s.platforms()) {
               Platform p = data == null ? null : (Platform)data.platformIdMap.get(pc.platformId);
               j.obj()
                  .num("id", pc.platformId)
                  .str("name", p == null ? "?" : p.getName())
                  .num("waiting", (long)pc.waiting().size())
                  .num("target", (long)pc.lastTarget)
                  .num("ratePerMin", r(pc.lastRate * 1200.0))
                  .num("headwayS", pc.lastHeadwayTicks / 20L)
                  .num("spots", s.graph() == null ? 0L : (long)s.graph().platformWaits(pc.platformId).size())
                  .num("edges", s.graph() == null ? 0L : (long)s.graph().platformEdges(pc.platformId).size())
                  .close();
            }

            j.close().close();
         }

         j.close();
         j.str("journeys", manager.journeys().debugLine(manager.tick()));
         j.key("suspended").arr();

         for (Journey jo : manager.journeys().suspendedView()) {
            j.arr().val(jo.seed).val(jo.describe()).val(jo.remaining().toString()).close();
         }

         j.close();
         j.key("vehicles").arr();
         if (data != null) {
            for (VehicleExtension v : new ArrayList<>(data.vehicles)) {
               try {
                  VehicleExtraData x = v.vehicleExtraData;
                  j.obj()
                     .num("id", v.getId())
                     .num("departure", v.getDepartureIndex())
                     .num("route", x.getThisRouteId())
                     .num("speed", r(v.getSpeed() * 1000.0))
                     .num("door", r(TrainCrowd.doorValue(v)))
                     .bool("doorTarget", x.getDoorMultiplier() > 0)
                     .num("prev", x.getPreviousPlatformId())
                     .num("this", x.getThisPlatformId())
                     .num("next", x.getNextPlatformId())
                     .bool("simulated", manager.trainCrowd(v.getId()) != null)
                     .close();
               } catch (RuntimeException var12) {
                  j.obj().num("id", v.getId()).str("error", var12.toString()).close();
               }
            }
         }

         j.close();
         j.strList("recentEvents", new ArrayList<>(this.recent));
         this.line(j.done());
         this.snapshots++;
      } catch (RuntimeException var131) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Snapshot failed", var131);
         this.lastError = "snapshot: " + var131;
      }
   }

   private static double r(double v) {
      return (double)Math.round(v * 100.0) / 100.0;
   }

   static final class Json {
      private final StringBuilder sb = new StringBuilder(256);
      private final ArrayDeque<Character> containers = new ArrayDeque<>();
      private final ArrayDeque<Boolean> empty = new ArrayDeque<>();
      private boolean afterKey;

      private void beforeValue() {
         if (this.afterKey) {
            this.afterKey = false;
         } else if (!this.empty.isEmpty()) {
            if (!this.empty.peek()) {
               this.sb.append(',');
            }

            this.empty.pop();
            this.empty.push(Boolean.FALSE);
         }
      }

      DebugRecorder.Json obj() {
         this.beforeValue();
         this.sb.append('{');
         this.containers.push('{');
         this.empty.push(Boolean.TRUE);
         return this;
      }

      DebugRecorder.Json arr() {
         this.beforeValue();
         this.sb.append('[');
         this.containers.push('[');
         this.empty.push(Boolean.TRUE);
         return this;
      }

      DebugRecorder.Json close() {
         char c = this.containers.pop();
         this.empty.pop();
         this.sb.append((char)(c == '{' ? '}' : ']'));
         return this;
      }

      DebugRecorder.Json key(String k) {
         this.beforeValue();
         this.quote(k);
         this.sb.append(':');
         this.afterKey = true;
         return this;
      }

      DebugRecorder.Json val(String v) {
         this.beforeValue();
         this.quote(v == null ? "" : v);
         return this;
      }

      DebugRecorder.Json val(long v) {
         this.beforeValue();
         this.sb.append(v);
         return this;
      }

      DebugRecorder.Json val(double v) {
         this.beforeValue();
         this.sb.append(fmt(v));
         return this;
      }

      DebugRecorder.Json val(boolean v) {
         this.beforeValue();
         this.sb.append(v);
         return this;
      }

      DebugRecorder.Json raw(String json) {
         this.beforeValue();
         this.sb.append(json);
         return this;
      }

      DebugRecorder.Json str(String k, String v) {
         return this.key(k).val(v);
      }

      DebugRecorder.Json num(String k, long v) {
         return this.key(k).val(v);
      }

      DebugRecorder.Json num(String k, double v) {
         return this.key(k).val(v);
      }

      DebugRecorder.Json bool(String k, boolean v) {
         return this.key(k).val(v);
      }

      DebugRecorder.Json strList(String k, List<String> list) {
         this.key(k).arr();

         for (String s : list) {
            this.val(s);
         }

         return this.close();
      }

      DebugRecorder.Json nums(String k, double... values) {
         this.key(k).arr();

         for (double v : values) {
            this.val(v);
         }

         return this.close();
      }

      String done() {
         while (!this.containers.isEmpty()) {
            this.close();
         }

         return this.sb.toString();
      }

      private static String fmt(double v) {
         if (!Double.isNaN(v) && !Double.isInfinite(v)) {
            return v == Math.rint(v) && Math.abs(v) < 1.0E15 ? Long.toString((long)v) : Double.toString(v);
         } else {
            return "null";
         }
      }

      private void quote(String s) {
         this.sb.append('"');

         for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
               case '\t':
                  this.sb.append("\\t");
                  break;
               case '\n':
                  this.sb.append("\\n");
                  break;
               case '\r':
                  this.sb.append("\\r");
                  break;
               case '"':
                  this.sb.append("\\\"");
                  break;
               case '\\':
                  this.sb.append("\\\\");
                  break;
               default:
                  if (c < ' ') {
                     this.sb.append(String.format("\\u%04x", Integer.valueOf(c)));
                  } else {
                     this.sb.append(c);
                  }
            }
         }

         this.sb.append('"');
      }
   }
}
