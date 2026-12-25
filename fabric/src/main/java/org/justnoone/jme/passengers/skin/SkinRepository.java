package org.justnoone.jme.passengers.skin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.justnoone.jme.passengers.MagicPassengersClient;
import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.util.Hash;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;

public final class SkinRepository {
   private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
   private static final String[] BUILTIN_NAMES = new String[]{
      "Notch",
      "jeb_",
      "Dinnerbone",
      "Grumm",
      "Marc",
      "Searge",
      "Dream",
      "Technoblade",
      "CaptainSparklez",
      "Xisumavoid",
      "Mumbo",
      "Grian",
      "Etho",
      "GoodTimesWithScar",
      "Zedaph",
      "Tango",
      "Iskall85",
      "impulseSV",
      "Docm77",
      "Keralis",
      "Cubfan135",
      "Rendog",
      "Stressmonster101",
      "falsesymmetry",
      "JoeHills",
      "Welsknight",
      "Hypnotizd",
      "VintageBeef",
      "BdoubleO100",
      "GeminiTay",
      "PearlescentMoon",
      "Skizzleman",
      "Smallishbeans",
      "LDShadowLady",
      "Solidarity",
      "fWhip",
      "Shubble",
      "Sausage",
      "Scott",
      "Owengejuice",
      "Katherine",
      "PixlRiffs",
      "Antfrost",
      "Sapnap",
      "GeorgeNotFound",
      "BadBoyHalo",
      "Skeppy",
      "TommyInnit",
      "Tubbo",
      "Ranboo",
      "Philza",
      "WilburSoot",
      "Nihachu",
      "Quackity",
      "KarlJacobs",
      "Punz",
      "Foolish_Gamers",
      "Eret",
      "HBomb94",
      "Fundy",
      "Purpled",
      "Hannahxxrose",
      "CaptainPuffy",
      "Slimecicle",
      "Michaelmcchill",
      "Aimsey",
      "Ponk",
      "Awesamdude",
      "ConnorEatsPants",
      "LazarBeam",
      "Vikkstar123",
      "JoshDub",
      "SB737",
      "PewDiePie",
      "Jacksepticeye",
      "Markiplier",
      "Squid",
      "Stampylonghead",
      "iBallisticSquid",
      "DanTDM",
      "Preston",
      "UnspeakableGaming",
      "TapL",
      "Fruitberries",
      "Illumina",
      "Krtzyy",
      "Ph1LzA",
      "Vurb",
      "SylveeDreams",
      "Shroud",
      "Ludwig",
      "Sykkuno",
      "Valkyrae",
      "Disguised",
      "Fuslie",
      "Corpse",
      "Karl",
      "Ranbooo",
      "Jschlatt",
      "Ted",
      "Minx",
      "Aphmau",
      "Ein",
      "Zane",
      "Garroth",
      "Laurance",
      "KawaiiChan",
      "Travis",
      "Nicole",
      "SmallAnt",
      "Couriway",
      "Feinberg",
      "Zylenox",
      "Xcelent",
      "Brentilda",
      "Pearl",
      "Lizzie",
      "Joey",
      "Katherineelizabeth",
      "Jimmy",
      "Jack",
      "Oli",
      "Sausagehead",
      "Martyn",
      "Ren",
      "Bigb",
      "Scar",
      "Cleo",
      "Impulse",
      "Tangotek",
      "Skizz",
      "Bdubs",
      "Gem",
      "Mumbojumbo",
      "Xisuma",
      "Hypno",
      "Beef",
      "Joehills",
      "Zed",
      "Cub",
      "Doc",
      "False",
      "Wels",
      "Stress",
      "Iskall",
      "Keralis1",
      "Sky",
      "SSundee",
      "BajanCanadian",
      "JeromeASF",
      "Lachlan",
      "PopularMMOs",
      "SmallishBeans",
      "Smajor1995",
      "Kenadian",
      "PrestonPlayz",
      "Syndicate",
      "AntVenom",
      "xNestorio",
      "TheDiamondMinecart",
      "Thinknoodles",
      "ItsFunneh",
      "KreekCraft",
      "Unspeakable",
      "MrBeast",
      "Ninja",
      "Jynxzi",
      "Clix",
      "Bugha",
      "IShowSpeed",
      "Ph1LzA",
      "Wisp",
      "Parrot",
      "Tapl",
      "Biffle",
      "Doni",
      "Feinberg",
      "Seapeekay",
      "Huahwi",
      "Rekrap2",
      "Nooblet",
      "Lunar",
      "Sigils",
      "Calvin",
      "Seltzer",
      "PeteZahHutt",
      "Tommyinnit",
      "Jack_Manifold",
      "Hbomb94",
      "Antfrost",
      "Smajor",
      "Spifey",
      "Bdoubleo100",
      "Shubble",
      "TheOrionSound",
      "Wemmbu",
      "Parrot_",
      "Fruitberries",
      "Michael",
      "Hannah",
      "Lizzie",
      "Rendog",
      "ImpulseSV",
      "Etho",
      "Docm77",
      "ZombieCleo",
      "Pixlriffs",
      "Smiffy",
      "Grian",
      "Mumbo",
      "Joel",
      "Sausage",
      "Jimmy",
      "Scott",
      "Martyn",
      "Katherine",
      "Oli",
      "Pearl",
      "Gem",
      "Joey",
      "Fwhip",
      "Shrimp",
      "Ryguyrocky",
      "Bekyamon",
      "Kara",
      "CaptainSparklez",
      "Vegetta777",
      "Willyrex",
      "elrubiusOMG",
      "AuronPlay",
      "Ibai",
      "Mangel",
      "Luzu",
      "Alexby11",
      "Frigo",
      "Siwon",
      "Squeezie",
      "Gotaga",
      "Inoxtag",
      "Michou",
      "Fuze_III",
      "Furious_Jumper",
      "Aypierre",
      "Zerator",
      "Frigiel",
      "Siphano",
      "Bob_Lennon",
      "Nexus",
      "Zelbyx",
      "Pomme",
      "Laink",
      "Terracid",
      "Topson",
      "Vanoss",
      "Nogla",
      "Moo_Snuckel",
      "Wildcat",
      "Terroriser",
      "Daithi",
      "Basically",
      "Kryoz",
      "Lui_Calibre",
      "H2O_Delirious",
      "Cartoonz",
      "Bigdaddy",
      "Dakotaz",
      "Jelly",
      "Kwebbelkop",
      "Slogo",
      "Crainer",
      "Gizzy",
      "Tewtiy",
      "Logdotzip",
      "Sapnap",
      "Quackity",
      "Karl",
      "Punz",
      "Purpled",
      "Fundy",
      "Nihachu",
      "Ranboo",
      "Tubbo",
      "BadBoyHalo",
      "Skeppy",
      "Spoke",
      "Illumina",
      "Couriway",
      "Feinberg_",
      "Doc",
      "Xisumavoid",
      "Keralis",
      "Iskall85",
      "TangoTek",
      "Zedaph",
      "VintageBeef",
      "Welsknight",
      "JoeHills",
      "Hypno",
      "GeminiTay",
      "PearlescentMoon",
      "Cubfan135",
      "GoodTimesWithScar"
   };
   private static final SkinRepository INSTANCE = new SkinRepository();
   private final Map<String, SkinProfile> profiles = new ConcurrentHashMap<>();
   private volatile List<String> names = Collections.emptyList();
   private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "magic-passenger-skins");
      t.setDaemon(true);
      return t;
   });
   /** Images come from a server made for it: several at a time, unlike the player look-ups. */
   private final ExecutorService downloads = Executors.newFixedThreadPool(4, r -> {
      Thread t = new Thread(r, "magic-passenger-skin-images");
      t.setDaemon(true);
      return t;
   });
   private static final int NAMES_PER_REQUEST = 10;
   private static final long RETRY_AFTER_MILLIS = 60000L;
   private static final int MAX_PAUSES = 4;
   private static final long PAUSE_MILLIS = 5000L;
   private static final long SLOW_INTERVAL_MILLIS = 1000L;
   /** Client look-ups are spaced this far apart once Mojang has asked for a pause. */
   private long slowInterval;
   /** Skins that can be worn now, and what people wear whose own skin is not here yet. Client thread only. */
   private final List<SkinProfile> ready = new ArrayList<>();
   private final Map<String, SkinProfile> borrowed = new HashMap<>();
   /** Names somebody on screen wears: downloaded before the others. */
   private final java.util.Set<String> wanted = ConcurrentHashMap.newKeySet();
   /** Names with no player or no skin behind them. */
   private final java.util.Set<String> unusable = ConcurrentHashMap.newKeySet();
   private final java.util.concurrent.atomic.AtomicBoolean loading = new java.util.concurrent.atomic.AtomicBoolean();
   private volatile long nextLoadMillis;
   private volatile long lastRequestMillis;
   private final Path dir = CrowdConfig.directory().resolve("skins");
   private final Map<String, Integer> inUse = new HashMap<>();

   public static SkinRepository get() {
      return INSTANCE;
   }

   public void reloadNames() {
      List<String> list = new ArrayList<>();
      Path namesFile = CrowdConfig.directory().resolve("names.txt");

      try {
         Files.createDirectories(CrowdConfig.directory());
         if (!Files.exists(namesFile)) {
            StringBuilder sb = new StringBuilder("# One Minecraft username per line. Lines starting with # are ignored.\n");

            for (String n : BUILTIN_NAMES) {
               sb.append(n).append('\n');
            }

            Files.write(namesFile, sb.toString().getBytes(StandardCharsets.UTF_8));
         }

         for (String line : Files.readAllLines(namesFile, StandardCharsets.UTF_8)) {
            addName(list, line);
         }
      } catch (IOException var8) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not read names.txt", var8);
      }

      // MAGIC: every skin image dropped in config/magic_passengers/skins/ becomes a passenger, named after its file
      // (for example a skin downloaded from NameMC and saved as "lisbon_commuter.png").
      try {
         if (Files.isDirectory(this.dir)) {
            try (java.util.stream.Stream<Path> files = Files.list(this.dir)) {
               files.forEach(file -> {
                  String fileName = file.getFileName().toString().toLowerCase(Locale.ROOT);
                  if (fileName.endsWith(".png")) {
                     String n = fileName.substring(0, fileName.length() - 4);
                     if (LOCAL_NAME.matcher(n).matches()) {
                        addLocalName(list, n);
                     }
                  }
               });
            }
         }
      } catch (IOException | RuntimeException e) {
         MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not list the skins folder", e);
      }

      if (list.isEmpty()) {
         for (String n : BUILTIN_NAMES) {
            addName(list, n);
         }
      }

      this.names = Collections.unmodifiableList(list);
      this.unusable.clear();
      this.nextLoadMillis = 0L;
      if (MagicPassengersClient.active()) {
         this.preload();
      }

      String url = CrowdConfig.get().namesUrl;
      if (url != null && !url.trim().isEmpty()) {
         this.worker
            .submit(
               () -> {
                  try {
                     byte[] body = httpGet(url.trim());
                     if (body != null) {
                        List<String> merged = new ArrayList<>(this.names);

                        for (String line : new String(body, StandardCharsets.UTF_8).split("\\r?\\n")) {
                           addName(merged, line);
                        }

                        this.names = Collections.unmodifiableList(merged);
                     }
                  } catch (Exception var8x) {
                     MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not download names from {}", url, var8x);
                  }
               }
            );
      }
   }

   private static final Pattern LOCAL_NAME = Pattern.compile("^[a-z0-9_]{1,32}$");

   private static void addLocalName(List<String> list, String n) {
      for (String existing : list) {
         if (existing.equalsIgnoreCase(n)) {
            return;
         }
      }

      list.add(n);
   }

   private static void addName(List<String> list, String raw) {
      if (raw != null) {
         String n = raw.trim();
         if (!n.isEmpty() && !n.startsWith("#") && VALID_NAME.matcher(n).matches()) {
            for (String existing : list) {
               if (existing.equalsIgnoreCase(n)) {
                  return;
               }
            }

            list.add(n);
         }
      }
   }

   public String nameFor(long seed) {
      List<String> list = this.names;
      return list.isEmpty() ? "Steve" : list.get(Hash.nextInt(Hash.of(seed, 24301L), list.size()));
   }

   public String acquire(long seed) {
      List<String> list = this.names;
      if (list.isEmpty()) {
         return "Steve";
      } else {
         synchronized (this.inUse) {
            int size = list.size();
            int start = Hash.nextInt(Hash.of(seed, 24301L), size);
            int stride = size <= 2 ? 1 : Math.max(2, size / 3);

            while (size > 2 && gcd(stride, size) != 1) {
               stride++;
            }

            String best = null;
            int bestCount = Integer.MAX_VALUE;
            String notReady = null;

            for (int i = 0; i < size; i++) {
               String name = list.get((start + i * stride) % size);
               if (this.unusable.contains(name)) {
                  continue;
               }

               int c = this.inUse.getOrDefault(name, 0);
               if (c == 0) {
                  if (this.profiles.containsKey(name)) {
                     best = name;
                     bestCount = 0;
                     break;
                  }

                  if (notReady == null) {
                     notReady = name;
                  }

                  continue;
               }

               if (c < bestCount) {
                  bestCount = c;
                  best = name;
               }
            }

            if (bestCount > 0 && notReady != null) {
               best = notReady;
            } else if (best == null) {
               best = list.get(start);
            }

            this.inUse.merge(best, 1, Integer::sum);
            return best;
         }
      }
   }

   public void release(String name) {
      if (name != null) {
         synchronized (this.inUse) {
            Integer c = this.inUse.get(name);
            if (c != null) {
               if (c <= 1) {
                  this.inUse.remove(name);
               } else {
                  this.inUse.put(name, c - 1);
               }
            }
         }
      }
   }

   public int duplicateCount() {
      synchronized (this.inUse) {
         int n = 0;

         for (int c : this.inUse.values()) {
            if (c > 1) {
               n += c - 1;
            }
         }

         return n;
      }
   }

   public int nameCount() {
      return this.names.size();
   }

   private static int gcd(int a, int b) {
      while (b != 0) {
         int t = a % b;
         a = b;
         b = t;
      }

      return a;
   }

   public int readyCount() {
      return this.ready.size();
   }

   public SkinProfile get(String name) {
      SkinProfile p = this.profiles.get(name);
      if (p != null) {
         return p;
      }

      if (!this.unusable.contains(name)) {
         this.wanted.add(name);
         this.preload();
      }

      p = this.borrowed.get(name);
      if (p == null) {
         if (this.ready.isEmpty()) {
            return SkinProfile.DEFAULT;
         }

         p = this.ready.get(Math.floorMod(name.hashCode(), this.ready.size()));
         this.borrowed.put(name, p);
      }

      return p;
   }

   /** Loads the skins of every name in the background, so they are there before their passengers are. */
   public void preload() {
      if (System.currentTimeMillis() >= this.nextLoadMillis && this.loading.compareAndSet(false, true)) {
         this.worker.submit(() -> {
            try {
               this.loadAll();
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
            } catch (Exception e) {
               MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Could not download skins, trying again later: {}", e.toString());
            } finally {
               this.nextLoadMillis = System.currentTimeMillis() + RETRY_AFTER_MILLIS;
               this.loading.set(false);
            }
         });
      }
   }

   private Path file(String name, String extension) {
      return this.dir.resolve(name.toLowerCase(Locale.ROOT) + extension);
   }

   private void loadAll() throws Exception {
      Files.createDirectories(this.dir);
      List<String> missing = new ArrayList<>();

      for (String name : this.names) {
         if (this.profiles.containsKey(name) || this.unusable.contains(name)) {
            continue;
         }

         Path png = this.file(name, ".png");
         if (Files.exists(png)) {
            try {
               this.register(name, Files.readAllBytes(png), Files.exists(this.file(name, ".slim")));
            } catch (IOException e) {
               this.unusable.add(name);
               MagicPassengersClient.LOGGER.warn("[MAGIC passengers] Skin file {} cannot be used: {}", png, e.toString());
            }

            // Each one is uploaded to the graphics card by the client thread: a few per frame.
            Thread.sleep(3L);
         } else if (VALID_NAME.matcher(name).matches()) {
            missing.add(name);
         } else {
            this.unusable.add(name);
         }
      }

      while (!missing.isEmpty()) {
         missing.sort(java.util.Comparator.comparing(n -> !this.wanted.contains(n)));
         List<String> batch = new ArrayList<>(missing.subList(0, Math.min(NAMES_PER_REQUEST, missing.size())));
         missing.removeAll(batch);
         Map<String, String> ids = this.playerIds(batch);

         for (String name : batch) {
            String id = ids.get(name.toLowerCase(Locale.ROOT));
            String[] skin = id == null ? null : this.fetchSkin(id);
            if (skin == null) {
               this.unusable.add(name);
            } else {
               this.downloads.submit(() -> this.downloadSkin(name, skin[0], "slim".equals(skin[1])));
            }
         }
      }
   }

   private void downloadSkin(String name, String url, boolean slim) {
      try {
         byte[] bytes = request(url.replace("http://", "https://"), null);
         if (bytes != null) {
            if (slim) {
               Files.write(this.file(name, ".slim"), "slim".getBytes(StandardCharsets.UTF_8));
            }

            Files.write(this.file(name, ".png"), bytes);
            this.register(name, bytes, slim);
         }
      } catch (IOException | RuntimeException e) {
         MagicPassengersClient.LOGGER.debug("[MAGIC passengers] Skin {} unavailable: {}", name, e.toString());
      }
   }

   private void throttle() throws InterruptedException {
      long wait = this.lastRequestMillis + Math.max(this.slowInterval, (long)CrowdConfig.get().skinFetchIntervalMs) - System.currentTimeMillis();
      if (wait > 0L) {
         Thread.sleep(wait);
      }

      this.lastRequestMillis = System.currentTimeMillis();
   }

   private static byte[] httpGet(String url) throws IOException {
      return request(url, null);
   }

   /** GET, or POST of a JSON body, over HTTPS (Java 8: no java.net.http). Null if there is no such thing; any other failure throws. */
   private static byte[] request(String url, String json) throws IOException {
      java.net.HttpURLConnection connection = (java.net.HttpURLConnection)new java.net.URL(url).openConnection();
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(20000);
      connection.setRequestProperty("User-Agent", "MAGIC-passengers");
      try {
         if (json != null) {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            try (java.io.OutputStream out = connection.getOutputStream()) {
               out.write(json.getBytes(StandardCharsets.UTF_8));
            }
         }

         int code = connection.getResponseCode();
         if (code == 404 || code == 204) {
            return null;
         }
         if (code / 100 != 2) {
            String message = "HTTP " + code + " from " + connection.getURL().getHost();
            throw code == 429 ? new TooManyRequestsException(message) : new IOException(message);
         }
         try (java.io.InputStream in = connection.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
               out.write(buffer, 0, read);
               if (out.size() > 1 << 20) {
                  return null;
               }
            }
            return out.toByteArray();
         }
      } finally {
         connection.disconnect();
      }
   }

   private static final class TooManyRequestsException extends IOException {
      TooManyRequestsException(String message) {
         super(message);
      }
   }

   /**
    * A player look-up. Mojang answers a quick burst of about 40 and then asks for a pause: this waits, goes on more
    * slowly, and asks again.
    */
   private byte[] patientRequest(String url, String json) throws Exception {
      for (int tries = 0; ; tries++) {
         this.throttle();
         try {
            return request(url, json);
         } catch (TooManyRequestsException e) {
            if (tries >= MAX_PAUSES) {
               throw e;
            }

            this.slowInterval = SLOW_INTERVAL_MILLIS;
            Thread.sleep(PAUSE_MILLIS << tries);
         }
      }
   }

   /** Up to 10 players at once: name in lower case to id. Names nobody has are left out. */
   private Map<String, String> playerIds(List<String> names) throws Exception {
      JsonArray query = new JsonArray();
      for (String name : names) {
         query.add(new com.google.gson.JsonPrimitive(name));
      }

      Map<String, String> ids = new HashMap<>();
      byte[] body = this.patientRequest("https://api.minecraftservices.com/minecraft/profile/lookup/bulk/byname", query.toString());
      if (body != null) {
         for (com.google.gson.JsonElement e : new JsonParser().parse(new String(body, StandardCharsets.UTF_8)).getAsJsonArray()) {
            JsonObject player = e.getAsJsonObject();
            ids.put(player.get("name").getAsString().toLowerCase(Locale.ROOT), player.get("id").getAsString());
         }
      }

      return ids;
   }

   /** {address of the image, model}, or null if the player has no skin. */
   private String[] fetchSkin(String uuid) throws Exception {
      byte[] sessionBody = this.patientRequest("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid, null);
      if (sessionBody == null) {
         return null;
      }
      JsonObject session = new JsonParser().parse(new String(sessionBody, StandardCharsets.UTF_8)).getAsJsonObject();
      JsonArray properties = session.getAsJsonArray("properties");
      if (properties == null) {
         return null;
      }
      for (int i = 0; i < properties.size(); i++) {
         JsonObject property = properties.get(i).getAsJsonObject();
         if ("textures".equals(property.get("name").getAsString())) {
            String decoded = new String(Base64.getDecoder().decode(property.get("value").getAsString()), StandardCharsets.UTF_8);
            JsonObject textures = new JsonParser().parse(decoded).getAsJsonObject().getAsJsonObject("textures");
            if (textures != null && textures.has("SKIN")) {
               JsonObject skin = textures.getAsJsonObject("SKIN");
               String url = skin.get("url").getAsString();
               String model = "default";
               if (skin.has("metadata") && skin.getAsJsonObject("metadata").has("model")) {
                  model = skin.getAsJsonObject("metadata").get("model").getAsString();
               }
               return new String[]{url, model};
            }
            return null;
         }
      }
      return null;
   }

   private void register(String name, byte[] bytes, boolean slimHint) throws IOException {
      NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
      if (image.getWidth() == 64 && (image.getHeight() == 64 || image.getHeight() == 32)) {
         NativeImage finalImage = image.getHeight() == 32 ? upgradeLegacy(image) : image;
         boolean slim = slimHint || org.justnoone.jme.compat.PassengerCompat.pixelColor(finalImage, 54, 20) >>> 24 == 0;
         MinecraftClient client = MinecraftClient.getInstance();
         client.execute(() -> {
            try {
               Identifier id = new Identifier("jme", "passenger_skins/" + name.toLowerCase(Locale.ROOT));
               client.getTextureManager().registerTexture(id, new NativeImageBackedTexture(finalImage));
               SkinProfile profile = new SkinProfile(name, id, slim, true);
               if (this.profiles.put(name, profile) == null) {
                  this.ready.add(profile);
               }
            } catch (Exception var6x) {
               finalImage.close();
               MagicPassengersClient.LOGGER.debug("[MAGIC passengers] Could not register skin {}", name, var6x);
            }
         });
      } else {
         image.close();
         this.unusable.add(name);
      }
   }

   private static NativeImage upgradeLegacy(NativeImage old) {
      NativeImage image = new NativeImage(64, 64, true);
      image.copyFrom(old);
      old.close();
      image.fillRect(0, 32, 64, 32, 0);
      image.copyRect(4, 16, 16, 32, 4, 4, true, false);
      image.copyRect(8, 16, 16, 32, 4, 4, true, false);
      image.copyRect(0, 20, 24, 32, 4, 12, true, false);
      image.copyRect(4, 20, 16, 32, 4, 12, true, false);
      image.copyRect(8, 20, 8, 32, 4, 12, true, false);
      image.copyRect(12, 20, 16, 32, 4, 12, true, false);
      image.copyRect(44, 16, -8, 32, 4, 4, true, false);
      image.copyRect(48, 16, -8, 32, 4, 4, true, false);
      image.copyRect(40, 20, 0, 32, 4, 12, true, false);
      image.copyRect(44, 20, -8, 32, 4, 12, true, false);
      image.copyRect(48, 20, -16, 32, 4, 12, true, false);
      image.copyRect(52, 20, -8, 32, 4, 12, true, false);
      return image;
   }
}
