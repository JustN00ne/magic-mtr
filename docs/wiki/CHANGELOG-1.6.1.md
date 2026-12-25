# MAGIC 1.6.1

Fixes, and two small additions. Changes since 1.6.0.

## Added

- **Reset detection on level crossings.** A crossing can stay closed when the trains it counted in its section do
  not all leave past an end node. The `Components` tab of a crossing controller's screen now has a
  `Reset detection` button: the crossing forgets the trains it counted and opens (a train still on one of its axle
  counters closes it again at once). Linking or unlinking a start or end node, or one of them being removed, now
  resets the count too.
- **Service hours on Minecraft time or real time.** The service hours of a depot used the depot's clock, so a depot
  on a real-time schedule could not stop looping when it gets dark in game. The service hours screen now has a
  `Clock` button: the depot's own clock (as before), Minecraft time, or real time.
- **Jam alerts.** When a train has been standing still away from a platform for some minutes (held at a signal,
  blocked by another train), the server announces it in the chat: `[MAGIC] Train jammed: <line> (<depot>) has been
  stopped for 3 min at <x y z>, near <station> (<n> blocks away)`, and again when it moves. Clicking the coordinates
  teleports you there (for players allowed to use `/tp`). The messages are the server's own announcements, so they
  are in the server log and chat-to-Discord mods may relay them. Trains dwelling at a platform or driven manually
  are left out. Off by default: ops use `/magic jamalerts on|off|test|minutes <n>` (3 minutes by
  default). With `jam_alerts_discord_webhook` in the server's `magic.json`, the alerts are also posted to a Discord
  channel. See [Features](FEATURES.md#jam-alerts).

## Fixes

- **Car stop markers on curved platforms.** A marker looked for its platform along the straight line between the
  platform's two ends, which on a curve runs well inside the track, so a board beside the outer side of a curved
  platform found no platform ("No MTR platform within 6 blocks"), and boards that did link stopped trains at the wrong
  place. Markers now measure to the rail itself, following its curve, and their place along the platform is the
  distance along the curve. Boards already saved on a curve keep their old place until they are saved again (open the
  board and press Done).
- **Vehicles stopping twice on "repeat infinitely" routes.** On a depot set to repeat infinitely, a vehicle that
  stopped in the middle of the loop's first platform (stop position `middle`, `start`, a custom position or a car stop
  marker) at the end of each lap then drove on to the end of the platform and stopped again there. It now goes round
  the loop from where it stopped.
- **Turn-back rails on another addon's nodes stayed plain rails.** With a MAGIC connector, a turn-back, platform or siding
  rail connected to another addon's multi-direction node was rebuilt as an ordinary rail, so trains could no longer
  turn back there (and platforms and sidings got the connector's speed). These rails now keep their type and MTR's
  speed; only the connector's style is applied to them.
- **Alternative platforms did nothing on servers.** The `Alternative Platforms` switch in MAGIC's settings only
  changes the player's own machine, but on a server only the server moves trains, and its switch is off by default
  with no way to turn it on in game. Players saw the feature on, could pick alternatives and saw them saved, yet the
  server dropped the changes and its trains never changed platform. Now:
  - operators turn it on for the server with `/magic alternativeplatforms on` (`off`, or no argument to see whether
    it is on); everyone's menus update at once;
  - on a server, the menus follow the server's switch, and the setting reads `ON (server: OFF)` while the server has
    it off.
  - `/magic debug alternatives on` (ops) writes why each train keeps or changes platform to the server log, lines
    starting with `[MAGIC alternatives]`; before, this needed an environment variable at server start.
- **Trains kept running over removed rails.** When a depot's route was refreshed and no way could be found along its
  stops any more (rails removed), MTR kept the depot's old path and its trains drove on over rails that no longer
  exist. Such a refresh now takes the depot's trains off and sends none out until a refresh finds a way again; the
  server log says how many trains were taken off.
- **Line badges cut to their first word.** In the web map's delay list and in a route's trains, a line with no
  number got a badge with only the first word of its name, so "Line 1" showed as "Line". Short names are now shown
  whole, and a longer name shows its part with a number in it ("U2 Pankow" shows "U2").
- **Rails vanishing from the MTR dashboard map when zoomed in.** MAGIC's rail overlay drew a rail only when its
  middle was on the map, so zoomed in, every rail longer than the view (its middle off screen) disappeared and only
  MTR's own rails of the chunks around the player were left. A rail is now drawn when any part of it is on the map,
  and only that part is drawn, so zooming in on long rails stays fast.
- **Less lag from the web map's terrain (port 8088), with or without BlueMap.** Every chunk MAGIC sampled for the
  map's terrain (up to 120 a second) threw away all the map tiles already made, so nearly every tile a browser asked
  for was made again: BlueMap's tiles read and decoded, a new PNG encoded, on up to 16 threads at once, taking CPU
  from the server. Now:
  - tiles are kept for a minute (new terrain shows within a minute);
  - at most 1 to 3 tiles are made at the same time (a quarter of the CPU cores), at low priority, and a browser asking
    for a tile that is being made waits for it instead of making it again;
  - once BlueMap's map is found (`"worldMap": "auto"`), MAGIC samples 2 chunks per tick instead of 6 and samples a
    chunk again every 30 minutes instead of 5, since BlueMap keeps its own map up to date;
  - sampling never takes more than 2 ms of a server tick.
  MAGIC never loads chunks and never makes BlueMap render: chunks being rendered all the time is BlueMap's own work
  (its render threads are set in BlueMap's `core.conf`). With `"worldMap": "bluemap"` in
  `config/MAGIC/configs/dashboard_server.json`, MAGIC does not sample chunks at all.
- **Axle counters, crossings, gates and signals vanishing about 30 blocks away with Sodium Extras.** These blocks are
  OBJ models drawn by block entity renderers (in 1.2 the axle counter was still a plain block model baked into the
  chunk, which no block entity culling touches). Sodium Extras' block entity distance culling (`[embeddiumextras.performance.distanceCulling.tileEntities]`
  in `config/sodiumextras-client.toml`, on by default) hides every block entity more than `cullingMaxDistanceY`
  blocks above or below the camera (32 by default, counted from 4 blocks below the eyes, so a block 28 blocks below
  you disappears) or more than 64 blocks away horizontally (`cullingMaxDistanceX = 4096`, the distance squared),
  before MAGIC's renderer is asked. MAGIC's block entities are now exempt from it, as if `"jme:*"` were in that
  option's `whitelist` (the file is not changed), so MAGIC's own distance applies: the client's render distance, at
  least 64 and at most `block_entity_render_distance_max` blocks (`magic.json`, 128 by default, up to 4096).
  Entity Culling still hides MAGIC blocks that are behind other blocks within 64 blocks of the camera, as it does for
  every block entity (`skipBlockEntityCulling` in `config/entityculling.json` turns that off).
  To see why a MAGIC OBJ block (the axle counter) is or is not drawn, start the game with the JVM argument
  `-Dmagic.debugBlockEntityRender=true`: the log gets `[MAGIC render]` lines with the block, its distance to the
  camera (total, horizontal, vertical), MAGIC's distance, and `in distance`, `drawn` or why it was skipped. A block
  that logs `in distance` but never `drawn` or `skipped` was hidden by another mod.
