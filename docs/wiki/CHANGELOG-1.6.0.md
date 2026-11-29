# MAGIC 1.6.0

The web map on dedicated servers, new signals and car stop markers, route waypoints, station codes and service hours for looping depots. Changes since 1.5.0.

## New

- **Web map on dedicated servers.** Port and bind address are set in `config/MAGIC/configs/dashboard_server.json`
  (`"port"`, `"bindAddress"`), or with `-Dmagic.dashboard.port` / `-Dmagic.dashboard.bind`. With the default
  `"bindAddress": "auto"`, a dedicated server listens on all interfaces, so players can open
  `http://<server-ip>:8088/` and `/livemap`. Singleplayer and LAN hosts stay on `localhost` only.

- **Rail data per category in `config/MAGIC/system/`.** Electrification, gauge, usage and operator are set in
  `electrification.json`, `gauge.json`, `usage.json` and `operator.json` (one section list per file, matched by track
  ID, route or area). Speeds, positions, curves, stations and trains always come from MTR Core. Other
  `<category>.json` files can be added for custom map styles. See [MAGIC System Data](MAGIC-SYSTEM-DATA.md).
  `map.yaml` keeps working; where both set a value, the `system/` files win.

- **Trains move along the track on the web map.** Both the map (`/`) and the Livemap get the track ahead of every
  train once a second, with the speed limit of each rail, the platforms it stops at and the train's acceleration and
  deceleration from MTR Core. Between snapshots the train speeds up, brakes in time for lower limits and stops at
  platforms, like it does in game. Before, the map only moved trains every 15 seconds.

- **BlueMap terrain under the web map.** If BlueMap runs on the same server, the map (`/`) and the Livemap draw
  the terrain BlueMap has rendered, so the whole world shows and not only the areas players have been near. MAGIC's
  own sampling still fills whatever BlueMap has not rendered yet. Nothing to install or set up: MAGIC reads BlueMap's
  tiles from `bluemap/web/maps/overworld/` (file storage, BlueMap's default) and checks again every minute until it
  finds them. In `dashboard_server.json`, `"worldMap"` is `"auto"` (default), `"bluemap"` (BlueMap only) or
  `"magic"` (ignore BlueMap), and `"blueMapPath"` points at another map folder or webroot. BlueMap's SQL storage is
  not read.

- **The map loads rails by tile, in the detail of each zoom.** The map (`/`) used to download every rail, station,
  platform, siding and route of the network every 15 seconds. Now it only asks for the rails on screen
  (`/api/rail-tiles/{z}/{x}/{y}.json`), and only again when a rail changes. Zoomed out, rails are snapped to a coarser
  grid and simplified (small rails disappear, double tracks are drawn once); zoomed in, every curve point is kept.
  All JSON from the web map's server is gzip-compressed. See [MAGIC API](../MAGIC-API.md#get-apirail-tiles).

- **The Livemap is part of the map.** The map (`/`) has the Livemap's live panel: stations, delays and lines, and for
  each station the trains heading there, for each line its trains and stops (its rails are highlighted on the map),
  for each train its delay, next stop, speed and stops, with "Follow train". Trains show their line number and a ring
  in the colour of their punctuality; speeds on the trains are an option. Search finds stations, lines, trains and
  railways. The map is in all the Livemap's languages (English, French, Dutch, Portuguese, Polish, Czech, Russian,
  Chinese, Korean, Japanese, Spanish), picked from the browser's language. `/livemap` opens the map with the panel.
  A station's details list its **next arrivals for the next 24 hours** from MTR's timetable (the PIDS list): time,
  minutes or hours to go, line, destination, platform, and the delay of trains already running or "Scheduled" for
  trains still in their depot. Before, only trains whose next stop was that station were listed.
  **Players on the map.** The locate button lists the players online; picking one opens their details and follows
  them. A player on a train shows the line, destination, delay, next stop, the train's speed and its stops; on foot,
  their position, height and speed. Train details list the players on board, and search finds players. Spectators and
  invisible players are never shown; `"showPlayers": false` in `dashboard_server.json` hides all players.
  Players show as their **skin's head**, fetched by the server from Mojang once per player (the viewers' browsers
  never contact anyone else); offline-mode players get a pattern from their UUID.

- **Map editor** (sign in with `/magic auth`, then the pencil button). Set electrification, voltage, gauge, usage, operator and any other
  `config/MAGIC/system/` value from the web map instead of by hand: click rails or Shift-drag an area, pick a
  category, fill in the values and save it as a section (or edit, show and delete existing sections, and the
  defaults). `/magic auth` is the only way to sign in: it gives a 6-digit code (5 minutes, once; click it in chat
  to copy it) to enter on any device, a phone too, and players with the op level (`opLevel`, default 2) or in the
  `editors` list of `dashboard_auth.json` also get a one-time link that opens the editor signed in (set `publicUrl`
  in `dashboard_server.json` for it on dedicated servers). A right click, or a double click outside the selected
  area, clears the selection. Every save is checked on the server and backed up in `config/MAGIC/system/.backup/`.
  The editor is in English, Portuguese and Russian. See [MAGIC API](../MAGIC-API.md#map-editor-post-apieditor).

  The Livemap's "Live lines" view is a map style now (first button of the style bar): every line in its colour, side
  by side where lines share track, stations across the bundle and trains on their line. It needs no rail tiles, only
  the routes' paths. The separate Livemap page (`livemap.html`) is gone.

- **Service hours for looping depots.** A depot with `Repeat Indefinitely` can be given service hours (depot screen
  -> `Service hours`), eg `06:30-10:00, 16:30-20:00` for a peak-hour service. Outside them no train leaves the
  depot, and each train on the loop finishes its lap and returns to its siding. Before, looping trains never went
  back to the depot. See [Features](FEATURES.md#service-hours-repeat-indefinitely-depots).

- **Cron timetables: several expressions and seconds.** A depot's cron timetable can combine several expressions,
  separated by `;`; a train leaves when any of them schedules one, eg four weekday trains at irregular times:
  `49 6 * * 1-5; 52 10 * * 1-5; 45 16 * * 1-5; 51 18 * * 1-5`. Pasting a list with one expression per line (as in a
  crontab) into the depot's Cron screen puts the `; ` in by itself (Minecraft's text field used to drop the line
  breaks and glue the expressions together). Six fields put seconds in front, as in Quartz and Spring:
  `30 */20 6-22 * * *` departs at 06:00:30, 06:20:30, ... Five-field expressions still depart at second 0, and
  existing `cron_timetables.json` files keep working. At most 8640 departures a day (one every 10 seconds).
  See [Features](FEATURES.md#cron-timetables).

- **Servers require the same MAGIC version.** From 1.6.0 on, a player can only join a MAGIC server with exactly
  the server's MAGIC version. The check happens while logging in, before the player enters the world. Players
  without MAGIC, with MAGIC 1.5.0 or older, or with a different version are disconnected with a message naming the
  version they need. Singleplayer is not affected.

- **The MTR dashboard shows the whole network.** The dashboard's map used to show only the rails and the terrain of
  the chunks this client had loaded. It now also loads them from the server's web map, the way the web map at port
  8088 does: the rails on screen from `/api/rail-tiles` (in the detail of the zoom, again only when a rail changes)
  and the world map under the dashboard's own from `/api/tiles` (top view, overworld, refreshed every two minutes).
  Zoomed far out, the web map's simplified rails are drawn. The server sends its web map's port and `publicUrl` to
  players when they join; without a `publicUrl` the dashboard uses the address the player joined with. In
  singleplayer the game's own web map is used. If the web map cannot be reached, the dashboard works as before and
  tries again a minute later.

- **Route waypoints.** While editing a route on the dashboard, a click on a rail node adds a waypoint, and the route's
  trains run through it. The click snaps to the closest node within 100 pixels of the cursor. Where rails run close
  together, the radius shrinks to half the distance to the closest node of another rail, so a click between two rails
  never picks one by chance. A ring shows the radius and the node it would snap to. A new waypoint goes to the part of
  the route it is closest to (or after the last stop), in the place with the shortest detour. A right click on a
  waypoint removes it. The waypoints are saved when the route editing ends, and the route's depots are generated
  again. If no way through a waypoint is found, MAGIC keeps MTR's path between those two stops and logs it.
  Waypoints are stored per route in `config/MAGIC/configs/route_waypoints.json` and follow their stop when stops are
  added or removed in front of it. See [Features](FEATURES.md#route-waypoints).

- **Stop position: a drawing with a stop line.** The platform screen's "Stop Position" button opens a screen with the
  platform, the train on it and a line for the front of the train. Drag the line to where trains should stop (it
  snaps to whole blocks), or pick Start, Middle or End. The train drawn is one of the trains of the depots whose routes
  stop at the platform; a button switches between them, naming the depot each train comes from (trains with the same
  cars and length are listed once). A train never stops with its rear off the platform
  when it fits on it, and the drawing shows that. A custom position is stored as a fraction of the platform (eg
  `0.35`) in `platform_stop_positions.json`. Stop positions are now also sent to every player, so the screen shows the
  server's setting on dedicated servers.

- **Station codes.** A station can have a code of up to 4 letters or digits, eg `LIP` for "Lorem Ipsum" (new "Code"
  field next to the fare zone in MTR's station screen; codes are upper case, and no two stations can have the same
  one). On the web map, search finds stations by their code (an exact code first), the code shows next to the name in
  the panel, and zoomed out, as soon as a station has a code, stations are labelled with their codes only (from further
  out than names). Stored in `config/MAGIC/configs/station_codes.json`; `/api/livemap/lines` has a `code` for each
  station that has one.

- **Train signals.** New light signals in the MAGIC tab: a Portuguese 4-aspect signal (with its post, or the head only)
  and three German Ks signals (main, block and distant, the heads only; named "(Head Only)"), with the `German Ks
  Signal Pole` to put them on (the German green lattice mast, model by JN: stack pole blocks to the height you want,
  the highest one gets the mast's top; under a head, the mast goes up into the head's clamp, and the lattice faces
  across the track, as on real Ks signals; poles and signals placed on each other face the same way). The heads also fit on MTR's signal
  poles. They are MTR signals with MAGIC's
  models: placed and turned like MTR's signal lights, the MTR brush opens MTR's signal colour screen on them, they
  take and give redstone, and they follow MTR's signal blocks exactly like MTR's 4-aspect signal, linking themselves
  to the closest rail node. Aspects (MTR's: occupied, then two warning steps while the train runs on, then clear):
  - Portuguese: red, lower yellow, both yellows, green.
  - German main: red (Hp 0), yellow (Ks 2), green (Ks 1); block signal: red or green; distant signal: yellow (Ks 2)
    or green (Ks 1).
  Lit lamps are drawn at full brightness; a signal with no rail node near it stays dark. The German models' texture
  is reduced from 8192 to 2048 pixels. See [Features](FEATURES.md#train-signals).

- **Car stop markers (British and Dutch).** A new `Car Stop Marker` board (MAGIC creative tab; a black board on a piece of
  MTR's signal pole, the rule written in Gill Sans Bold) makes trains of different
  lengths stop at different places on one platform. Place it where the front of the train should stop and sneak +
  right-click it with MTR's brush: its rule is a car count (`4`), a range (`4-8`) or `S` (every train no other marker matches). It links itself to
  the closest MTR platform (within 6 blocks), and a rule that overlaps another marker of that platform is refused.
  Trains whose length no marker matches stop as before. This replaces the car stop markers of the MTR Extension addon,
  which changes the same parts of MTR as MAGIC and does not work well together with it. Two Dutch boards come with it:
  `Car Stop Marker (NL Intercity)` (blue diamond, by default for trains on Intercity routes) and
  `Car Stop Marker (NL Sprinter)` (white diamond, by default for Regional Rail, Metro and Commuter Rail routes); the
  route types of each can be changed, and they can count trains by length (a reference car length in blocks), as the
  Dutch figures count cars of the shortest train of the kind. Intercity and Sprinter markers do not
  overlap, so a platform can have an IC `8` and a Sprinter `8`; their `S` rule leaves the diamond blank. A Dutch board
  shows one number or none (no ranges); a train with no board of its own stops at the next higher number. See
  [Features](FEATURES.md#car-stop-markers).

- **French stopping boards.** `Stopping Board (France)`: white on a black square, `TT` for every train, car counts
  (`3V`, `10/12 V`), or `TGV` with 1 or 2 coupled sets for TGVs only (trains whose car vehicle ID or route name
  contains `TGV`).

- **German stop boards (Ne 5).** `Stop Board Ne 5 (Germany)` (white H on black) and its white variant (black H on
  white), with a train length plate (`130 m`) or none. A train stops at the first board it reaches whose length is
  equal to or longer than the train, and at the latest at the H without a plate.

- **Dutch level crossing bells.** Bell 7 (Dutch mechanical, the old AHOB bell) and Bell 8 (Dutch electronic, the
  new one), in a level crossing's or gate's Lights settings.

- **Tutorial: route settings.** [Route settings](TUTORIAL-ROUTE-SETTINGS.md) in the wiki explains the route screen's Timetable
  button step by step: departure times per stop, minimum dwell time, headcode class, and what each error means.

- **One look for every MAGIC screen.** All of MAGIC's own screens now use the same design: a panel with rounded
  corners and a gradient background (#3B1918 at the top, #251130 in the middle, #050C38 at the bottom), a title bar
  with a pink accent line (#E02F75, MAGIC's colour), rounded purple buttons (#3A164F, an accent border while hovered,
  grey while disabled; the selected tab or option is underlined in light pink), the same text colours (white, grey,
  muted, green/red for OK/errors, orange for warnings), sections and tabs drawn the same way, and Cancel / Save at the
  bottom right. This covers the depot screens
  (cancellations, cron, service hours), route settings, alternative platforms, route folders, MAGIC settings, the
  track gradient editor, the rail connector, the crossing controller and gate, and the new stop position screen. The
  train detector and the rail model list keep MTR's look, because they are built on MTR's own screens.

- **Web map on phones and in more languages** (feedback from the GeoRailways test).
  - **The bottom panel can be closed:** a handle with ✕ on top of it, or tap an empty spot of the map. It is also a bit
    shorter (40 % of the screen instead of 46 %).
  - **No more overlapping buttons:** the train / line / delay counts and the scale moved to the bottom left, clear of
    the buttons on the right. The +/− zoom buttons are hidden on touch screens (zoom with two fingers).
  - **Click a train to follow it.** The map follows the train straight away, with its window (destination, next stop,
    delay, speed and service) on top of it. Dragging the map stops following; the window's ✕ or a click anywhere else
    on the map closes it. On a computer the train's details also open in the panel.
  - **Copy coordinates** of a train (in its window and its details) and of a station (in its details), as a
    `/tp @s X Y Z` command (stations: `/tp @s X ~ Z`). Works on `http://` pages too.
  - **Train speeds no longer blink.** The speed next to a train changes at most twice a second, and labels no longer fade
    in at every change.
  - **Train and station names sit on a small box** in the panel colour, so rails never run through the text.
  - **Dashed rails stay dashed when zoomed out** (e.g. electrification under construction). Far out, dashes and gaps
    are kept at least 7 px long instead of merging into a solid line.
  - **Language moved to the map configuration** (the slider button), next to the theme.
  - Translated: the map configuration window, "min" and "km/h", the built-in map styles (Infrastructure, Max speed,
    Electrification, Track gauge), the "Map editor" button, the delayed-trains count, the legend's texts and the new
    buttons, in every language of the map; and in Russian also the rail details window, the train types and the whole
    map editor.
  - **The line types are translated too:** every entry of the built-in styles' legends (main line, branch line,
    high-speed line, subway, tram, ..., the electrification and voltage entries, "Unknown" and "Other"), and the
    railway and usage values in the rail details window and in the map editor's lists, in every language of the map.
    Legend entries someone changed in `map-style.yaml` show as written.
  - **One "Main line" in the legend.** Lines with trains but no rail data were a separate legend entry,
    "Line (no map.yaml entry)", in the same colour as "Main line"; they are part of "Main line" now. The "Unknown
    (no map.yaml entry)" entries of the electrification and gauge styles are just "Unknown" (rail data has been in
    `config/MAGIC/system/` for a while). A rule's `when` in `map-style.yaml` can now be a list of conditions, any of
    which is enough, eg `when: [{usage: main}, {defined: false}]`. A `map-style.yaml` MAGIC wrote earlier and
    nobody edited is replaced with the new defaults on the next start; edited files are left alone.

## Fixes

- **Frame rate on big networks (1.6.0 betas).** Level crossings, gates, signals and MAGIC's OBJ blocks were drawn up to 512 blocks
  away (vanilla stops at 64), and, since their models reach beyond their block, Minecraft drew them every frame even
  behind the player. They are now drawn up to 128 blocks by default (`block_entity_render_distance_max` in
  `magic.json`, at least 64; a `512` written by the betas is read as the new default) and skipped when they are behind
  the camera.
- **Less work for the server's web map terrain.** MAGIC samples the chunks around players again every 5 minutes instead
  of every 90 seconds (new chunks are still sampled as soon as they are loaded), and not at all with `"worldMap":
  "bluemap"` once BlueMap's map is found.
- **Trains on an alternative platform ran through signals.** When a train was sent to an alternative platform, its
  new path was not linked to the world's rails, so it saw no signal colours and reserved no signal blocks: it ran
  through red signals into other trains, and other trains could enter its block and stop dead in front of it. The new
  path now uses the real rails, and checking whether an alternative platform is free no longer reserves its blocks.
- **"Live lines" were drawn as dots.** Routes have a curve point every few blocks, and each new piece of track was
  merged into the end of the previous one instead of getting its own, which left a gap after every piece. Lines are
  solid now at every zoom.
- **Train windows stayed behind.** The window under the mouse stayed where it opened while the train moved on; it
  now moves with the train, like the window of a clicked train. A click just behind a fast train now takes the train,
  not the rail under it.
- **Lines no longer turn grey in places when zooming out.** Far out, only one of the two tracks of a double track was
  sent; when electrification (or other system data) was set on one track only, the other one sometimes showed instead.
  Both tracks are sent now, and rails with system data are drawn on top.
- **Player names on the web map work again.** An invalid style property stopped their label layer from being
  created, which also stopped the theme from being applied to some layers.
- **MAGIC rail connectors on FangSu's multi-direction nodes.** FangSu connects rails to its nodes itself, so they
  ignored the connector's settings and always got 300 km/h. MAGIC now applies the connector's speed (and one-way) and
  style to those rails too, keeping FangSu's node pose (pitch and roll) and curve. Tilt and rotation stay FangSu's on
  its nodes. Nothing changes without FangSu.
- **`/magic auth` and `/magic waypoint` work again on 1.19 and newer.** The client's own
  `/magic` (settings, debug) answered every `/magic` command and rejected the server's subcommands ("incorrect
  argument at position 6"). Commands the client does not know now go to the server, and `/magic debug config
  reload|status` and `/magic debug reload all` also run on the server (for op level 2, when it is another computer).

- **The web map was limited, stretched and repeated.** It used 64 blocks per degree of longitude/latitude, so the
  world ended at about x = ±11 500 (and then repeated sideways) and z = ±5 400, and got more stretched the further
  from z = 0. The map is now linear in blocks over the whole world (±30 million blocks), with no repeat, on `/` and
  `/livemap` alike. One block is one pixel at zoom 17.
- **The world map underneath only showed a small square.** Tiles were drawn from the chunks loaded at that moment,
  and the first answer for a tile was an empty placeholder that the browser kept. Now the server samples the chunks
  around players and spawn while they are loaded (a few per tick, on the server thread) and saves their colours in
  `config/MAGIC/map/dashboard_world/`. Every area loaded once stays on the map, and it fills in as players explore;
  areas never loaded stay empty. The map picks up newly sampled areas every two minutes.
  - The old tile cache `config/MAGIC/map/dashboard_tiles/` is no longer used and can be deleted.
- **Rails were drawn jumbled.** About half the rails were drawn as a zigzag across the rail and back: their points
  were taken in the rail's own direction but started from the other end. Rails now follow their real curve.
- **Removed rails stayed on the web map.** The map read rails from the system map overlay's on-disk cache, which keeps
  rails in unloaded areas, including ones removed since. `/` and `/livemap` now read MTR Core's live data only.

- **The web map stayed empty and the server stopped answering.** `/api/rails` built its full response inside the
  request, which takes seconds on a large network. Every open map asked again every 15 seconds, so the requests
  piled up until no thread was left and the whole web server hung.
  - The full `/api/rails` response is now built by one background thread and served from the last built copy
    (refreshed every 5 seconds). Only the first request after a start waits for it, at most 8 seconds.
  - The offline copy on disk (`dashboard_rails_cache/rails.lzma2`) is written at most every 5 minutes instead of on
    every request.
- **MAGIC Rail Connector icons.** The icons were 64×64 anti-aliased art with 1-pixel arrows, so at normal GUI sizes
  the one-way arrows vanished and the one-way and two-way connectors looked the same. They are now 32×32 pixel art
  (the same size as MTR's connectors) with solid arrows on the rails.
  - While a first node is selected, a pulsing green outline now goes around the gem. Before, MTR's selection overlay
    was drawn on top of the gem.
- **One failing request no longer blanks the map.** The web map gives up on a request after 12 seconds, and if
  `/api/rails` fails it keeps showing the last rails, stations and trains it had (the live dot turns off) instead of
  drawing nothing.
