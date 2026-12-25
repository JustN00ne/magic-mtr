# MAGIC (jme) - Features & How To Use Them

Mod ID: `jme`  
Config root folder: `.minecraft/config/MAGIC/`

## Install/Requirements

Required:
- Fabric Loader + Fabric API
- Minecraft Transit Railway (MTR)

Optional (recommended):
- Mod Menu (to open settings easily)
- Cloth Config or YACL (nicer settings UI)
- BlueMap (server-side rail layers)

Multiplayer note:
- Many features are client-side visuals/UI, but anything that changes rails, routing, sensors, or server data requires MAGIC on the server as well. For best results, install MAGIC on both client and server.

## Where Files Are Saved

MAGIC stores everything under `.minecraft/config/MAGIC/`:
- Main settings: `configs/magic.json` (migrates from legacy `jme.json`)
- Rail tilt registry: `configs/rail_tilt.json`
- Alternative platforms: `configs/alternative_platforms.json`
- Route type overrides: `configs/route_types.json`
- Dashboard route folders: `configs/dashboard_folders.json`
- Dashboard map areas: `configs/dashboard_areas.lzma2`
- Siding slider cache: `configs/siding_speed_slider.properties`
- Depot cancellations (advanced/hidden UI): `configs/depot_cancellations.json`
- System Map overrides: `map/system_map.css`, `map/system_map.js`
- System Map overlay cache (optional): `map/system_map_overlay_cache_<worldKey>_<dimension>.lzma2`
- Dashboard overlay cache (automatic): `map/dashboard_overlay_cache_<context>_<dimension>.lzma2`
- Exports: `exports/`

## Opening MAGIC Settings

You can open MAGIC settings in several places:
- MTR "Config" screen: click the MAGIC icon button (top-right).
- Mod Menu: click Configure on MAGIC.
- System Map (port 8888): use the in-page MAGIC menu (top-right).

MAGIC chooses the best available settings UI automatically:
1. Cloth Config (if installed)
2. YACL (if installed)
3. MAGIC built-in settings screen (tabs: General, Dashboard, System Map, Track Colors)

Common settings that affect multiple features:
- `Use mph`: changes MAGIC speed labels (connector UI, sliders, etc) and also patches MTR's vehicle speed text (`gui.mtr.vehicle_speed`) to show mph instead of km/h.
- `Camera Tilt` + `Camera Tilt Strength`: controls whether (and how strongly) the camera rolls while riding on tilted/canted rails.

## Items & Blocks (MAGIC Creative Tab)

MAGIC adds a creative tab named `MAGIC` with the following player-facing items/blocks.

### MAGIC Universal Rail Connector

Item name: `MAGIC Universal Rail Connector`

What it does:
- Places rails like MTR's rail connector, but lets you configure:
  - speed limit (1..400 km/h, clamped to steps of 10)
  - rail model/style
  - easing (rail shape)
  - rail cant/tilt (start/middle/end, -45..45 degrees)

How to open the config screen:
1. Hold the connector in your hand.
2. Sneak (Shift).
3. Right-click (use) either in the air or on a block.

Connector config screen (exact labels/controls):
- Title text: `Rail Connector`
- Slider: `Speed` (displays `km/h` or `mph` depending on settings)
- Button: `Style: ...` (opens the rail model list)
- Button: `Easing: ...` (cycles shapes like `Quadratic (Default)`, `Two Radii`, `Cable`, etc)
- Sliders (each shows `X deg`):
  - `Tilt Start`
  - `Tilt Middle`
  - `Tilt End`
- Preview panel:
  - Label: `Preview`
  - Small toggle button: `||` / `>` (toggles the animated train preview in the 3D preview)
- Button: `Done` (saves and closes)

Saving behavior:
- `Done` saves immediately.
- Pressing `Esc` also saves (the screen saves on close).

What gets applied when you place rails with this connector:
- Speed limit and style/easing are applied to normal rails (not platforms, not sidings, not turnback rails).
- Tilt is stored per rail in `config/MAGIC/configs/rail_tilt.json` and affects rendering/vehicle roll.

Legacy support:
- Older MAGIC versions used MTR's `rail_connector_300` item as the universal connector. MAGIC still treats a `rail_connector_300` as universal if (and only if) it already has MAGIC NBT on it.

Tooltip:
- In inventory tooltips, the connector shows:
  - `MAGIC speed: ...`
  - `MAGIC style: ...`
  - `MAGIC easing: ...`
  - `MAGIC tilt: start/middle/end deg`

### MAGIC One-way Rail Connector

Item name: `MAGIC One-way Rail Connector`

How to use:
- Same config screen and controls as the Universal Rail Connector (Shift + Right-click to configure).
- When placing one-way rails, MAGIC preserves which direction is blocked and applies the configured speed only to the allowed direction.

### Train Detector

Block name: `Train Detector`

What it does:
- A powered sensor block that outputs redstone power when a matching train is detected.
- Supports two detection modes:
  - Node range mode: detect trains within N reachable rail-graph nodes of the detector
  - Seconds offset mode: detect trains based on time to/from passing the detector's rail position

How to use:
1. Place the `Train Detector` block near a rail (it will attach to the nearest rail node/segment it can find).
2. Right-click the block to open its GUI.
3. Configure filters and detection mode (details below).

Train Detector GUI (exact labels added by MAGIC):
- Text field: `Activation Range (Nodes)` (1..64)
- Text field: `Activation Offset (Seconds)` (-86400..86400)
- Checkbox: `Use Seconds Offset`

Filter controls (from MTR sensor UI):
- Route filter list (select which routes are allowed to trigger this sensor)
- Stopped/moving filters (if present in your MTR version's sensor UI)

Detection modes (how "Activation Offset (Seconds)" works):
- If `Use Seconds Offset` is OFF:
  - The detector powers when any matching train occupies any node within `Activation Range (Nodes)` nodes of the detector's node.
- If `Use Seconds Offset` is ON:
  - `0` seconds: powers while a matching train is currently over the detector point.
  - Positive value (e.g. `15`): powers if a matching train will reach the detector point within the next N seconds (prediction based on current speed/progress).
  - Negative value (e.g. `-10`): powers if the matching train's tail cleared the detector point within the last N seconds.

### MTR Train Schedule Sensor: Rail Detect Enhancement

What it does:
- MAGIC adds a server-side detection path to MTR's `Train Schedule Sensor` so it can power when a matching train is currently on the rail node nearest to the sensor block.

How to use:
1. Place an MTR `Train Schedule Sensor` near a rail.
2. Configure its existing filter UI normally (routes, etc).
3. When a matching train occupies the nearest rail node to the sensor, the sensor will power.

### Decorative Platform Blocks

Blocks (each also has a slab variant):
- German Platform, German Platform Slab
- Polish Platform, Polish Platform Slab
- Czech Platform, Czech Platform Slab
- Portuguese Platform, Portuguese Platform Slab
- Blue American Platform, Blue American Platform Slab
- Swedish Platform, Swedish Platform Slab
- Dutch Platform, Dutch Platform Slab
- Tactile Platform (Blue 1/2), slab variants
- Tactile Platform (White 1/2), slab variants
- Tactile Platform (Yellow 1/2), slab variants

These are cosmetic building blocks (non-opaque platform-style blocks).

## Rail Profile Tools

### Brush "Copy/Apply Rail Profile" (using MTR Brush on a Node)

What it does:
- Lets you copy a rail's profile (speed/style/easing/tilt) into the MTR Brush item, then apply it to other rails.

How to copy:
1. Hold the MTR `Brush` item.
2. Look at (face) a rail you want to copy settings from.
3. Right-click an MTR `Node` block.
4. MAGIC copies the facing rail's profile into the Brush NBT and syncs it to the server.

How to apply:
1. Hold the same MTR `Brush` item that contains a copied profile.
2. Look at a rail you want to update.
3. Sneak (Shift).
4. Right-click an MTR `Node` block.
5. MAGIC applies the stored profile to the facing rail and syncs it to the server.

What is included in the profile:
- Speed (clamped to steps of 10 in the 1..400 km/h range)
- Style (rail model id)
- Easing/shape
- Tilt start/middle/end (degrees)

One-way rails:
- Applying a profile preserves blocked directions (0 speed in blocked direction stays blocked).

## Rail Tilt (Cant) System

MAGIC's tilt affects:
- Rail surface rendering (canted track bed)
- Rail models (where possible)
- Vehicle roll on tilted rails
- Optional camera roll while riding (configurable)

Camera tilt (what it is):
- When `Camera Tilt` is enabled, MAGIC rolls the camera while you are riding an MTR vehicle, based on the tilt of the nearest tilted rail. The effect is smoothed and multiplied by `Camera Tilt Strength` (0.0 to 2.0).

### Setting Tilt While Placing Rails (Connector Screen)
- Use the connector config screen sliders:
  - `Tilt Start`, `Tilt Middle`, `Tilt End`
- Place rails normally with the connector; tilt is stored per rail in `config/MAGIC/configs/rail_tilt.json`.

### Editing Tilt On Existing Rails (MTR Rail Modifier Screen)

Where:
- Open the MTR Rail Modifier GUI for a rail.

What MAGIC adds:
- A collapsible section button:
  - `Tilt ▶` (collapsed)
  - `Tilt ▼` (expanded)
- Three sliders (shown when expanded):
  - `Tilt Start`
  - `Tilt Middle`
  - `Tilt End`

Changing any tilt slider:
- Updates `config/MAGIC/configs/rail_tilt.json`
- Syncs to the server immediately

## Track Speed Coloring & Labels

### Speed-Based Rail Colors

What it does:
- MAGIC overrides rail coloring for normal rails (not platforms/sidings/turnback) based on the rail's speed limit.

Where you see it:
- In-world rails
- Dashboard rail overlay
- System Map overlay (when `Show Details` is enabled in settings and the overlay is visible)
- BlueMap speed layer (if BlueMap integration is enabled)
- Preview coloring while dragging/placing rails (uses the held connector's configured speed)

Settings:
- `Track Color Mode`:
  - `OPEN_RAILWAY_MAP` (default)
  - `MTR_DEFAULT`
  - `CUSTOM_GRADIENT`
- Custom gradient stops (if using `CUSTOM_GRADIENT`):
  - In Cloth Config: edit the list `Custom Gradient Stops` using `speed=#RRGGBB` format.
  - In YACL: use the `Custom Gradient Editor` button.
  - In the built-in settings UI: use `Edit Custom Gradient`.

### In-World Speed Text

What it does:
- MAGIC renders a small `NNNkmh` (or `NNNmph`) label periodically on rails that have a speed limit.

Notes:
- The label respects `Use mph` (switches to `mph`).
- This feature is disabled by default because rendering lots of floating text can reduce FPS on large networks.

## Dashboard (In-Game Map) Features

These features apply to MTR's in-game Dashboard screens.

### Rail/Vehicle Overlay (with Culling)

What it does:
- Draws a rail network overlay on the Dashboard map, including:
  - rails (with speed coloring)
  - signal arrows (when zoomed in enough)
  - vehicles (when zoomed in enough)
- Uses a persistent cache so rails/vehicles don't instantly disappear when chunks unload.

Settings (MAGIC settings -> Dashboard):
- `Rail Overlay Mode`:
  - `ALL`: draw all known overlay rails
  - `CULL`: limit how many rails are drawn per map cell (for FPS)
  - `OFF`: disable overlay rendering
- `Overlay Cull Max (Per Cell)`: only used when mode is `CULL`

### Route Destination Folders (Dashboard Route Editing)

What it does:
- When you edit a route's destinations in the Dashboard, MAGIC can show the stop list as folders.
- Folders exist only in the Dashboard UI; they do not remove stops from the route.

Enable/disable:
- MAGIC settings -> Dashboard -> `Route List Layout`
  - `FOLDERS`: folder UI is active
  - `FLAT`: uses the normal flat platform list

Folder row visuals (what you will see in the route list):
- Collapsed: `▶ 🗀 FolderName`
- Expanded: `▼ 🗀 FolderName`
- Child stops (when expanded) are prefixed with bullets; the first stop in a folder is marked with a star.

Click behavior:
- Click a folder row to expand/collapse it.
- Click a platform row to edit that route destination.

Right-click context menu (exact button labels):
- `Make Folder`
- `Edit Folder` (folders only)
- `Sort` (folders only)
- `Remove`
- `Duplicate` (platform rows only; duplicates the stop in the route list)

Folder edit/create screen fields:
- `Name`
- `Icon Color (#RRGGBB, optional)`

Drag & drop:
- You can drag folder rows to reorder/nest folders.
- You can drag a non-folder platform row onto a folder to add that platform to the folder.

Storage file:
- `config/MAGIC/configs/dashboard_folders.json`

### Dashboard Map Auto-Save

What it does:
- Remembers the last Dashboard map position/zoom and restores it next time you open the Dashboard.

Setting:
- MAGIC settings -> Dashboard -> `Auto-save Dashboard Map`

Storage file:
- `config/MAGIC/configs/dashboard_areas.lzma2`

### Export Rails From Dashboard

What it does:
- Adds a MAGIC icon button on the Dashboard map (top-right of the map widget).
- Exports the rail network to image/vector files.

How to use:
1. Open the Dashboard.
2. Click the MAGIC icon on the map.
3. Click one of the menu entries:
   - `Export PNG (viewport)`
   - `Export SVG (viewport)`
   - `Export SVG (all rails)`

Where exports go:
- `config/MAGIC/exports/`
- Filenames are timestamped, e.g. `rails-20260101-235959-viewport.png`

### Whole Network From The Web Map

What it does:
- The Dashboard map also shows the rails and the terrain of chunks this client never loaded, from the server's web map
  (port 8088): rails from `/api/rail-tiles`, the world map from `/api/tiles` (top view, overworld only).
- Only what is on screen is loaded, in the detail of the zoom, in the background. Rails load again when the server's
  rail version changes, the world map every two minutes.
- Zoomed far out, only the web map's simplified rails are drawn.

Requirements:
- The server runs MAGIC's web map, and players can reach its port. Set `publicUrl` in
  `config/MAGIC/configs/dashboard_server.json` if players reach the map at another address than the server's
  (eg behind a proxy); otherwise the Dashboard uses the host the player joined, with the map's port.
- In singleplayer the game's own web map is used.
- If the map cannot be reached, the Dashboard shows what it showed before and asks again a minute later.

### Route Waypoints

What it does:
- Makes a route's trains run through rail nodes you pick between two stops, eg to take one track of a junction
  and not the other one, or a longer line that MTR's fastest path would skip.

How to use:
1. Edit a route in the Dashboard (the route's stops are shown on the map).
2. Move the mouse over the map: a ring shows the snap radius, and the rail node a click would pick is circled.
   - The radius is 100 pixels. Where rails run close together it shrinks to half the distance between the closest
     node and the closest node of another rail, so only a click clearly next to a rail picks it.
3. Click (do not drag) to add a waypoint. It goes to the part of the route it is closest to (or after the last stop),
   where it makes the shortest detour. The route's line on the map goes through it.
4. Right click a waypoint to remove it.
5. Finish editing the route: the waypoints are sent to the server and the route's depots are generated again.

Notes:
- Each waypoint belongs to the way after one stop. When stops are added or removed in front of it, it moves with its
  stop; when its stop is removed it is shown grey and no longer used.
- If no way through a waypoint can be found (eg its rail was removed), the trains keep MTR's way between those two
  stops, and the server log says which waypoint.
- At most 64 waypoints per route. Stored in `config/MAGIC/configs/route_waypoints.json`.

## Platform Stop Position

The platform screen's `Stop Position` button opens a drawing of the platform with a train on it:
- Drag the yellow line to where the front of the train stops (it snaps to whole blocks), or use `Start`, `Middle` or
  `End (MTR)`.
- The train drawn is one of the trains of the depots whose routes stop at the platform; the button at the bottom
  switches between them and names the depot of the train shown (trains with the same cars and length are listed once).
- `In` and `Out` mark the end where trains come in and the end where they leave.
- A train never stops with its rear off the platform when it fits on it: if the line is too close to the entry for a
  train, the drawing shows where it really stops.
- Saved in `config/MAGIC/configs/platform_stop_positions.json`: `"middle"`, `"start"`, or a number from 0 (the end
  where trains come in) to 1 for a custom line.

## Car Stop Markers

Boards that make trains of different lengths stop at different places on the same platform. Six kinds, all in the
MAGIC creative tab:
- `Car Stop Marker`: the British board (black, white figures, "Car stop" along the bottom). For every train.
- `Car Stop Marker (NL Intercity)`: the Dutch blue diamond with white figures. By default for trains on
  **Intercity** routes.
- `Car Stop Marker (NL Sprinter)`: the Dutch white diamond with blue figures. By default for trains on
  **Regional Rail**, **Metro** and **Commuter Rail** routes.
- A Dutch board shows **one number** (or none: the blank board, for every train); there are no ranges. A train with no
  board of its own stops at the **next higher** number (a 3-car train at the `4`), and longer than every number, at
  the blank board. Ranges saved by earlier versions become their largest number (`4-8` becomes `8`).
- `Stopping Board (France)`: white on a black square. `TT` (tête de train) for every train; car counts with a `V`
  (`3V`, or `10/12 V` for both 10 and 12 cars) for trains that are not TGVs; or `TGV` and the number of coupled sets
  (1 or 2), for TGVs only. A train is a TGV when one of its cars' MTR vehicle IDs, or its route's name, contains
  `TGV`. Its sets are counted from its cars (each set starts with the same power car as the front of the train), or
  from its length (one set per 200 blocks) when all cars have the same ID. A TGV with no TGV board of its own stops
  at `TT`; a train whose car count no board lists, too.
- `Stop Board Ne 5 (Germany)` (white H on black) and `Stop Board Ne 5, White (Germany)` (black H on white): the H with a
  plate below giving a train length (`130 m`), or no plate. As in the German signal book: a train stops at the
  **first** board it reaches whose length is equal to or longer than the train, and at the latest at the H without a
  plate. The plate appears when a length is saved.
- The route types of each Dutch marker can be changed in its screen (eg a blue board for one metro stock and a white
  one for another). Trains on route types a Dutch marker is not set for ignore it.
- A Dutch marker can count trains by length, as in the Netherlands, where the figures count cars of the shortest
  train of the kind: set **Car length** to the length in blocks of one such car, and a train counts as its length
  divided by it, rounded up (6 cars of 25 blocks with a car length of 20 count as 8). Left empty, the marker counts
  the train's own cars.

How to use:
1. Place a `Car Stop Marker` (MAGIC creative tab) next to an MTR platform, where the **front** of the train should
   stop. The board faces you.
2. Sneak + right-click it with MTR's brush and pick its rule:
   - **Car count**, eg `4`: trains of 4 cars.
   - **Range**, eg `4` to `8`: trains of 4 to 8 cars (British boards only).
   - **S**: every train that no other marker of the platform matches.
   - Dutch boards: **Number** or **All (blank)**. French boards: **Cars** (`8` or `10/12`), **TGV** (sets) or **TT**.
     German boards: **Length** (metres = blocks) or **No plate**.
3. Click **Save**. The marker links itself to the closest MTR platform (its rail within 6 blocks to the side and
   4 up or down) and the chat names the platform. The board shows the rule (`?` while it has none).

How trains use them:
- A train coming into the platform stops with its front level with: a French TGV board for its sets; else the marker
  whose rule matches its number of cars; else a German board (first fitting length plate); else a Dutch board (next
  higher number); else the platform's `S` / blank / `TT` / plain H marker; if there is none either, as before (the platform's stop position, or
  MTR's end of the platform).
- Markers work in both directions: the place along the platform is what counts.
- Two markers of one platform cannot match the same car count, and a platform has at most one `S` marker: such a
  rule is refused, with the marker it overlaps. Intercity and Sprinter markers never overlap each other (they are for
  different trains), so a platform can have an IC `8` and a Sprinter `8`, and an `S` of each; a British marker
  overlaps both.
- A train's route type is the one of the route it is running (MAGIC's route type selector in MTR's route screen).
- Dutch markers only overlap when they share a route type.
- **Clear** in the screen removes the rule; breaking the block removes the marker.
- The marker is a piece of MTR's signal pole with a black board on its face (where MTR's signal heads go), so it
  lines up with MTR signal poles: stack them under and over it to put the board at the height you want. The rule
  (any count or range, or `S`) and "Car stop" are written on the board in Gill Sans Bold; `?` while it has no rule.
- The Dutch markers are the same pole with a diamond board (a square standing on a corner). The rule is written in the
  middle; the `S` rule ("All (blank)" in the screen) leaves the diamond blank, like the Dutch board for every train.
- Stored in `config/MAGIC/configs/car_stop_markers.json` on the server.

## Dutch Station and Street Furniture (NL Deco)

Models from the NL Deco pack by Szandor13, as MAGIC blocks (creative tab, names starting with `NL`): five bus shelters,
three bus stop signs, two timetable boards and twelve station signs.

- They face the player who places them, in 22.5° steps (so 45° too), like the level crossings.
- They have no collision: players walk through them, like through MTR's eye candy.
- **Station signs show the name of the MTR station they stand in**, on both faces, in bold letters starting at the left of
  the board like the signs of the Dutch railways. A renamed station shows on its signs within a second. Long names are
  written smaller. A name in two languages (`東京|Tokyo`) takes two lines. Outside a station the sign says `Untitled`.
- Station signs come standing (on two posts), hanging (place it right under the ceiling) and for the wall (place it
  against the wall), each in blue (NS), red (R-net), grey (MRW) and orange (OVG).
- **Bus stop signs show the lines that stop there**, on both faces, a bit like a PIDS. A sign takes the nearest platform
  within 10 blocks:
  - the symbol of a bus if a route of the type Bus or Trolleybus stops there, of a tram for Tram or Light Rail (see
    [Route Types](#route-types-extra-train-route-types)), or both. Other types are not on the sign;
  - the stop's name (the station's), and its [station code](#station-codes) in a red box if it has one;
  - for each line its number and next stops. The number is the light rail number set in MTR, or the one at the start of
    the route's name (`24 Kijkduin`, `N5 Night bus`, `Line 6`), or else the name. With more than four lines they take
    turns, every 6 seconds.

  Only routes that are not hidden and that a depot runs are shown. Changes to a route show within about 10 seconds.

## Station Codes

A station can have a short code, eg `LIP` or `LMI` for "Lorem Ipsum":
- Set it in MTR's station screen, in the `Code` field next to the fare zone: up to 4 letters or digits, stored in upper
  case. Two stations cannot have the same code. Leave it empty to remove it.
- Web map: search finds stations by code (an exact code first), and the code shows before the name in the panel.
  Zoomed out, while any station has a code, stations are labelled with their codes only, from further out than names;
  stations without a code get no label there.
- Stored in `config/MAGIC/configs/station_codes.json` (station ID in hexadecimal to code).

## Train Signals

Light signals with MAGIC's models that work exactly like MTR's own signal lights: same placement and rotation (22.5°
steps), the MTR brush opens MTR's signal colour screen (which signal colours the signal follows, redstone in/out), and
the aspect comes from MTR's signal blocks the same way as for MTR's 4-aspect signal. They do not stop trains
themselves: MTR's signal blocks do.

Blocks (MAGIC creative tab):
- `Portuguese 4-Aspect Signal` (4 blocks tall, with its own post)
- `Portuguese 4-Aspect Signal (Head Only)` (the same signal without its post, the head starting at the bottom of the
  block; put it on MTR's signal poles)
- `German Ks Main Signal (Head Only)`, `German Ks Block Signal (Head Only)`, `German Ks Distant Signal (Head Only)` (signal heads only; put them on
  `German Ks Signal Pole` blocks, or on MTR's signal poles)
- `German Ks Signal Pole`: the German signals' green lattice mast (model by JN, on the German signals' texture). Stack
  as many blocks as you need, like MTR's signal poles; the highest block gets the mast's closed top. A German signal
  head placed on it sits on the mast like on real Ks signals: the mast's top goes up into the head's green clamp, under
  its platform, and the lattice side of the mast faces across the track (its narrow side faces the train). Poles turn in 22.5° steps like the signals, and a pole or signal
  placed on or under a pole or MAGIC signal faces the same way as it. The pole is only a model: the brush does nothing
  on it.

How to use:
1. Paint the track with MTR's signal colours, as for MTR's signals.
2. Place the signal next to the track like an MTR signal light; it links itself to the closest rail node next to it
   (MTR's search: a few blocks around the signal). Without a rail node it stays dark.
3. Optional: right-click it with MTR's brush to pick the signal colours it follows.

Aspects (MTR's aspect: the block is occupied; then for 2 seconds and 2 more seconds while the train runs on; clear):

| MTR aspect | Portuguese | German main | German block | German distant |
|---|---|---|---|---|
| occupied | red | red (Hp 0) | red | yellow (Ks 2) |
| first 2 s after | lower yellow | yellow (Ks 2) | green | yellow (Ks 2) |
| next 2 s | both yellows | green (Ks 1) | green | green (Ks 1) |
| clear | green | green (Ks 1) | green | green (Ks 1) |

Notes:
- The models are converted from the files at the repository root (`sinal_4.obj`, `german_signal_i_think.bbmodel`,
  `german signal poles/model.obj` and `col.png`, reduced to 2048 × 2048) with `python -I tools/convert_signals.py .`.
  The mast is made of 0.31 m cells; one pole block is three cells (0.93 m, stretched to one block).

## Alternative Platforms (Dynamic Platform Rerouting)

What it does:
- Lets a route stop use other platforms in the same station as alternatives.
- MAGIC can select an alternative platform at departure time (depot/siding dispatch) and can also reroute mid-route if a train gets stuck behind a signal before a station throat.
- Early choice: a train approaching its next stop (35 path nodes or less) claims that platform; the first train to
  claim a platform keeps it. If the platform in the train's path is already claimed by another train, the train is
  sent to a free alternative while it can still change track (beyond its braking distance), and keeps that choice.
- Departure boards (PIDS) follow the train's path: a train sent to an alternative platform disappears from its
  scheduled platform's board and appears on the board of the platform it really uses, with the same times.

### Configuring Alternatives In The Dashboard

Step-by-step guide for players: [TUTORIAL-ALTERNATIVE-PLATFORMS.md](TUTORIAL-ALTERNATIVE-PLATFORMS.md).

Alternative platforms are off by default: turn on `Alternative Platforms` in MAGIC's settings (Dashboard tab). On a
server only the server's switch counts: an operator turns it on with `/magic alternativeplatforms on`.

While a route is being edited in the Dashboard, an `Alternative platforms...` button is shown under its stop list,
above the route's name and colour (with the number of alternatives of the selected stop). It opens the route's
alternative platforms screen at the selected stop, or at the route's first stop whose station has another platform.
The same screen opens from a stop's right-click menu (`Alternative Platforms`) and its `...` menu.

The screen lists the route's stops on the left (with their number of alternatives); click one to edit it. On the right
it shows that stop's main platform (`★ Main platform`), its alternatives (`Remove`) and the other platforms of the same
station that can be added (`Add`). Changes apply immediately and are synced to the server.
`Any free platform of the station` toggles the wildcard (all compatible platforms of the station, including ones built
later).

In the route's stop list, a stop with alternatives shows a mark after its name (`⎇1`, `⎇2`, `⎇ all`).

At a terminus where one route of a depot ends and the next starts at the same platform, the alternatives configured on
either route apply; the screen says so for such a stop.

Rules:
- Only platforms of the same station and transport mode can be alternatives. Entries that become invalid (platform
  removed or moved) are ignored by trains and shown as `Unavailable platform` in the menu so they can be removed.
- Trains always use the primary platform unless it is blocked or busier than an alternative.

Storage file (server side; the server sends its state to every client):
- `config/MAGIC/configs/alternative_platforms.json`

Advanced wildcard:
- An alternatives list containing `-1` means "all compatible platforms in this station" (the menu toggle above).

Enable/disable:
- Global toggle: `config/MAGIC/configs/magic.json` -> `alternative_platforms_enabled`
- Optional per-route override: `config/MAGIC/configs/route_types.json` -> `alternative_platforms_enabled` (map of route ID to boolean)

## Jam Alerts

What it does:
- When a train has been standing still away from a platform for a few minutes (held at a signal, blocked by another
  train, stuck on a broken path), the server announces it in the chat with the train's line and depot, its
  coordinates and the station it is in, or the nearest one and how far it is, eg
  `[MAGIC] Train jammed: 1 Line 1 (Depot A) has been stopped for 3 min at 120 64 -450, near Station X (85 blocks away)`.
  A second message says when it moves again.
- Clicking the coordinates in the chat teleports you there (`/tp @s x y z`, or `/execute in <dimension> run tp ...`
  outside the overworld). This only works for players allowed to use `/tp` (usually ops); for others the click does
  nothing.
- The messages are sent as the server's own announcements (like "X joined the game"), so they are also in the server
  log, and mods that relay the server chat to Discord may pass them on (whether they do depends on the mod). The
  webhook below works without such a mod.
- Trains dwelling at a platform and trains driven manually are never reported. Time is the simulation's own, so a
  paused server does not count.
- Optionally, the same messages are posted to a Discord channel through a webhook (a separate channel keeps the chat
  clean). Mentions in route or station names never ping anyone.

Commands (ops, server side):
- `/magic jamalerts` shows whether it is on, the minutes and whether a webhook is set.
- `/magic jamalerts on` / `off` (off by default).
- `/magic jamalerts minutes <n>`: how long a train must stand before it is reported (1-120, default 3).
- `/magic jamalerts test`: sends a test message to the chat and the webhook.

Settings in the server's `config/MAGIC/magic.json`:
- `jam_alerts_enabled`, `jam_alerts_minutes`
- `jam_alerts_discord_webhook`: a Discord webhook URL (Discord channel settings -> Integrations -> Webhooks); empty
  for chat only. Only `https://` URLs are used. After editing the file, `/magic debug config reload`.

## AI Passengers

Since 1.7.0. People wait on platforms, walk through stations, board and ride trains, change lines and leave. Each
player's own client simulates and draws the passengers near that player.

Step-by-step guide for players: [TUTORIAL-AI-PASSENGERS.md](TUTORIAL-AI-PASSENGERS.md).

- **Server switch:** off by default. Ops: `/magic passengers on|off` (shows the state with no argument). Stored as
  `passengers_enabled` in the server's `magic.json` and sent to players when they join.
- **Travel ranges** (`magic.json`): `passengers_local_share` (0.6) within `passengers_local_radius` (5000 blocks),
  `passengers_regional_share` (0.3) within `passengers_regional_radius` (15000); the rest go anywhere. A destination
  beyond a passenger's radius is rare but possible.
- **Journey choice:** each passenger scores its options with
  `U = 100 - wT*T - wX*X - wW*W - wC*C + wR*R - wQ*Q` (journey time beyond the fastest option, changes, walking,
  platform crowding, line reliability, waiting). The weights come from its personality (commuter, tourist,
  elderly, student, impatient, accessibility-conscious) with a personal variation. Lines that keep making passengers
  wait lose reliability; a passenger that waits far too long for its line plans again without it.
- **Where there are no passengers:** in trains leaving for their first stop or returning to the depot, in trains on a
  Freight route, and at platforms without a passenger train within `activeServiceMinutes` (30), from the same arrivals
  as MTR's PIDS (asked for every 20 seconds). Hidden routes do not make a platform active.
- **Entrances:** people come and go at every `Station Entrance` block (invisible unless one is in your hand, no
  collision), and also at the entrances found automatically: a Station Name (Entrance) block, else ticket gates, else doors, stairs or
  roof edges, else the nearest street.
- **Client settings:** `config/magic_passengers/config.json`. Names whose skins are worn:
  `config/magic_passengers/names.txt`. Skin images: `config/magic_passengers/skins/*.png`.
- **Client command:** `/magicpassengers` (`toggle`, `stats`, `reload`, `debug`, `why`, `cell`, `hud`, `record`).

## Universal Rails

Since 1.7.0. Rails at any angle, with offset, pitch, roll and tilt, on the universal rail node
(`jme:universal_node`).

- **Connecting:** use any MTR rail connector between universal nodes, or between a universal node and an MTR node. A
  node's direction is free until a rail binds it; between two free nodes the rail is straight and climbs straight
  (both nodes get its pitch). A free node next to a bound one or an MTR node takes the widest curve that fits.
  Rail removers, signal and other MTR node tools work on universal nodes too.
- **Seeing them:** nodes are light pink. One without rails is always visible (and spins until it has a direction); one with
  rails while you hold any item of MTR or MAGIC.
- **Node screen** (MTR's brush on the node), a panel at the left with the world beside it: the node and lines along its
  rails (pink centre line, white rails) show every change before it is saved; Cancel puts everything back. Drag the
  mouse beside the panel to look around. Each setting has a slider and a field for an exact value: direction (bound or free), offset X/Y/Z (±2 blocks), pitch (±60°), roll
  (±45°), superelevation (the roll applies to the rails only when it is on) and half gauge (0.25 to 2 m, the
  distance from the centre line to a rail, for where the rail is rolled about). Saving a node with rails rebuilds
  them; a rail that cannot be made with the new settings is kept as it was. Its rails are listed with **Shape**
  (MTR's rail shape screen) and **Tilt**.
- **Rail tilt** (ops, or players in creative mode, within 32 blocks): the roll at the rail's start, middle and end
  (±45°), in place of the nodes' roll; **Clear tilt** goes back to the nodes' roll.
- **Train paths:** a path continues through a node along a rail within 22.5° of the direction it arrived in, if that
  rail is about as well aligned (within 0.5°) as the best one there, so paths never turn off a straight line into a
  branch. Servers can change the tolerance (0 to 45) with the Java property `-Dmagic.pathAngleTolerance=`.
- **Rolled rails:** drawn rolled; trains on them roll (bodies, bogies, gangways) and riding players move with them.
  The camera does not roll.
- **Compatibility:** MAGIC and FangSu are incompatible mods. Fabric stops with an error if both are installed.

## MAGIC Bridge Creator

Since 1.7.0. Item name: `MAGIC Bridge Creator` (`jme:bridge_creator`). Builds what you draw along a rail: bridges, viaducts,
tunnels, walls, catenary posts.

The quick way, with a ready-made bridge:
1. Right-click with it, away from a rail node, to open the editor. It opens at **Presets** while your design is empty.
2. Choose a bridge, and set:
   - `Tracks`: 1 to 4 side by side on the same bridge;
   - `Apart`: metres from the middle of one track to the next (2 to 8; less when the bridge would get too wide);
   - `Clicked rail`: which of the tracks you will click, counted from the left as seen from the node you click first;
   - `Edge`: free blocks beside the outer tracks (1 to 6);
   - `Span`: metres from one pillar to the next (12 to 40, in steps of 4).

   The picture shows the bridge from the side and at a pillar, with a frame for every track (pink: the one you click).
3. Press **Use this bridge**, then **Save**, and click the two nodes of a rail, straight, diagonal or curved.
   With more tracks, build along one rail only: the bridge carries them all. Their rails must be parallel, at the
   distance you set.

| Preset | Usual span |
|---|---|
| Stone viaduct | 20 m |
| Brick arcade | 12 m |
| Concrete arches | 40 m |
| Red truss, stone towers | 28 m |
| Truss on stone arches | 24 m |
| Timber trestle | 40 m |
| Lattice towers | 28 m |
| Sandstone, stepped | 16 m |
| Steel arches, brick pillars | 32 m |

Every preset leaves at least 7 free blocks above the deck, for pantographs and overhead lines (the red truss is the only
one with beams above the train).

A preset becomes a normal section, so you can change its blocks in **Draw**. **Add to my design** keeps what you had.

To draw your own:
1. Open **Sections**. A new design has one empty section.
2. In **Draw**, choose a block at the right and draw the cross section. The pink frame is the cell the rail runs through, so
   a deck goes in the row under it.
3. **Save**, then click the two nodes of a rail (MTR's or universal). Distances count from the node you click first.

The build shows its progress above the hotbar and is in MTR's list of rail actions, where it can be cancelled. There is no
undo, so try a new design on a copy of the world or a short rail first.

- **Sections:** a design has up to 64, built one after the other (a later one can build over an earlier one). Each has:
  - `Starts after`: metres from the node clicked first;
  - `Gap between repeats`: 0 builds it without a break; 9 puts a pillar one block thick every 10 metres;
  - `Width` and `Height`: 1 to 101, always odd so there is a middle;
  - `Layers`: drawings one behind the other along the rail (eg 3 for a pillar three blocks deep), going onwards or back;
  - `Lowest row`: `As drawn`, or `Goes down to the ground`: the blocks of the lowest row go on down to the ground, through
    water, plants and trees. Blocks set to `Builds only in air` then also stop at the ground, and also replace water and
    plants. Where there is no ground below (or none within 384 blocks), the row stays as drawn;
  - `Last repeat`: `Cut off at the end`, or `Stretched to end whole`: the repeats are made a little longer or shorter so a
    whole number of them fits the rail.
- **Draw:** left button draws, right button erases, Shift + click fills a rectangle from the last cell, the middle button
  picks the block of a cell (or moves the drawing if you drag), the wheel zooms, Ctrl + Z undoes. The drawing is seen from
  the second node, looking back to the first.
  - Under the chosen block are its properties (`facing`, `half`, ...): click one for its next value, right-click for the
    one before. In the drawing `north` is along the rail and `east` is to the right.
  - `Builds over other blocks` / `Builds only in air` (cells with an orange corner) is set for the cells you draw next.
  - `Air` (blue, the first in the list) clears blocks, eg inside a tunnel. An empty cell leaves what is there.
- **Mixes:** blocks chosen at random by weight, eg 3 stone bricks to 1 cracked. They are the first in the block list of Draw.
- **Files:** saves the design (or only the selected section) in the `magic_bridges` folder of the game, or copies it as text.
  Importing adds to the design or replaces it. Files with only sections, one section or one mix can be imported too.

Blocks turn with the rail, slabs follow slopes in half blocks, and corners in curves are filled. Rail nodes and blocks
with contents or settings (chests, signs, MTR's machines) are never built over. Blocks only operators can place (command
blocks, structure blocks) are refused for other players.

## Route Types (Extra Train Route Types)

What it does:
- Extends the Train route type selector to support more display types (used by UI and the System Map).

Where:
- MTR `Edit Route` screen, for `TransportMode.TRAIN` routes.

How to use:
1. Open the route edit screen.
2. Click the route type button (MAGIC replaces the cycle behavior with a dropdown that always fits on screen).
3. Choose one of: Train (MTR's normal type), Metro, Commuter Rail, Regional Rail, Intercity, High-Speed Rail,
   Light Rail, Tram, Bus, Trolleybus, Ferry, Freight.

Storage file (for non-vanilla types; server side, sent to every client so all players see the same type):
- `config/MAGIC/configs/route_types.json`

System Map:
- Every type has its own icon and label on the System Map (route list, route details and directions), eg
  Regional Rail, Intercity, Trolleybus and Ferry no longer fall back to "Train", and the icon and route name are
  spaced like MTR's own entries.

## Siding Screen: "Maximum Drive Speed" Improvements

What it does:
- Keeps the `Maximum Drive Speed` slider visible even when manual mode is disabled.
- Shows `No limit` at the max slider value.
- Internally stores a high cap (1000 km/h) for `No limit` to avoid vanilla MTR's 300 km/h ceiling.
- Remembers the slider position per siding.

How to use:
1. Open an MTR Siding screen.
2. Use the `Maximum Drive Speed` slider.
3. Set it to the maximum value to show `No limit`.
4. Close the screen; MAGIC syncs the updated siding speed to the server.

Storage file:
- `config/MAGIC/configs/siding_speed_slider.properties`

## System Map (Port 8888) Enhancements

MAGIC injects an overlay and a menu into the MTR System Map web UI (usually `http://<server>:8888/`).

### Hide Player/Clients Layer

Setting (server-side): `Hide Player`
- When enabled, the System Map `/clients` layer will be empty (your player marker and other clients will not be shown).

### MAGIC Menu Location
- The MAGIC menu button appears in the top-right corner of the System Map page.

### Rails Overlay Menu (Exact Options)

Section: `Rails Overlay`
- `All`
- `Cull`
- `Off`
- Field (visible when Cull is selected): `Cull max per cell`

Section: `Overlay Layers` (these toggles apply in your browser; they are stored in local storage)
- `Rails (orange)`
- `Details (speed, signals, trains)`
- `Signals`
- `Vehicles`
- `Respect route filters`

Section: `Line Mode` (visible when `Details` is enabled)
- `Speed` (default)
- `Usage`
- `Freq`
- `Delay`

Section: `Config` (these controls patch `config/MAGIC/configs/magic.json` on the server)
- `Use mph`
- `Camera tilt`
- `Camera tilt strength`
- `Route list mode`
- `Map auto-save`
- `Name language`
- `Overlay cache`
- `Persist cache to disk`

Section: `Custom Styling`
- Custom CSS editor (injected live):
  - `Preview`
  - `Save CSS`
  - `Clear`
- Custom JS editor (runs on page load):
  - `Save JS`
  - `Clear`

Section: `Export Rails`
- `PNG (viewport)` (downloads `magic-rails-<dimension>-viewport.png`)
- `SVG (viewport)` (downloads `magic-rails-<dimension>-viewport.svg`)
- `SVG (all rails)` (downloads `magic-rails-<dimension>-full.svg`)

### System Map Name Language Modes

Setting: `Name language` / `system_map_language_display`
- `NORMAL`:
  - Station names containing `|` are reduced to a 2-line stacked label: `CJK|Other` (CJK shown first, larger).
  - If no clean 2-line split is possible, names are joined into one line with ` / `.
- `CJK_ONLY`: filters to the CJK portion (keeps digits/punctuation for readability).
- `NON_CJK_ONLY`: filters to the non-CJK portion.

### System Map Overlay Cache

Setting (server-side): `Overlay cache`
- When enabled, MAGIC merges rails/vehicles snapshots into a long-lived server-side cache so rails/vehicles can remain visible even when chunks unload.

Setting (server-side): `Persist cache to disk`
- When enabled, the cache is saved under `config/MAGIC/map/` as `.lzma2` files.

## BlueMap Integration (Optional)

What it does:
- If the BlueMap mod is installed on the server, MAGIC can publish rail layers as BlueMap marker sets.
- Two marker sets are supported:
  - Base rails/type layer (by default labeled `MAGIC Rails`)
  - Speed-colored layer (by default labeled `MAGIC Rails (Speed)`)

Where to configure:
- MAGIC settings -> `BlueMap` (Cloth Config/YACL)
- Or edit `config/MAGIC/configs/magic.json` directly

Common useful settings (keys in `magic.json`):
- `blue_map_enabled`
- Refresh timing:
  - `blue_map_refresh_interval_seconds`
  - `blue_map_refresh_initial_delay_seconds`
- Marker set ids/labels:
  - `blue_map_base_marker_set_id`, `blue_map_base_marker_set_label`
  - `blue_map_speed_marker_set_id`, `blue_map_speed_marker_set_label`
- Line width and vertical bias:
  - `blue_map_base_line_width`, `blue_map_speed_line_width`
  - `blue_map_line_y_bias`
- Base layer colors:
  - `blue_map_base_color`
  - `blue_map_base_platform_color`
  - `blue_map_base_siding_color`
  - `blue_map_base_turn_back_color`
- Speed layer overrides:
  - `blue_map_platform_rails_force_red_enabled`, `blue_map_platform_color`
  - `blue_map_high_speed_threshold_kmh`, `blue_map_high_speed_color`
  - `blue_map_high_speed_rails_force_red_enabled`

## Commands

MAGIC registers client commands under `/magic`.

All commands are under `/magic settings ...`:
- `/magic settings resources reload`
  - Reloads MAGIC state and triggers a client resource reload.
- `/magic settings functions reloadtilt`
  - Reloads `magic.json` and clears camera/vehicle tilt smoothing caches.
- `/magic settings functions reloadstate`
  - Reloads MAGIC state from disk (config + registries) and clears tilt smoothing caches.
- `/magic settings rails syncPositionsOnDash`
  - Forces the Dashboard rail node/rail-position cache to sync from the live client cache (useful if the Dashboard overlay seems out of date).

## Advanced/Hidden Features

### Depot Delay Cancellations

What it does:
- Cancels a depot's trains whose delay exceeds a threshold: the train is despawned immediately, its remaining stops
  disappear from every departure board (also after a server restart) and a "Service Cancelled" notice is shown at
  its current platform.
- The delay is computed live (MTR only refreshes a train's delay when it starts or stops, so a train held at a red
  signal never looked late before).

Where:
- MTR depot screen -> `Cancellations` (next to `Instant Deploy`).

Storage (server side, sent to every client so the screen shows the server's settings in multiplayer):
- `config/MAGIC/configs/depot_cancellations.json` (settings) and `canceled_trips.json` (cancelled trips)

File format example:
```json
{
  "12345": {
    "enabled": true,
    "threshold_minutes": 120,
    "action": "despawn"
  }
}
```
(`return_to_depot` from older versions is treated as `despawn`.)

## Route Settings (Timetable And Headcode Class)

MTR's route screen has a **Timetable** button that opens the route's settings:
- **Departs +** for each stop: when the train leaves it, counted from its departure from the depot (`H:MM:SS`, real
  time); blank keeps the platform's dwell time. MAGIC turns the times into dwell times, so MTR's timetable, PIDS and
  delays match them.
- **Minimum dwell time**: no stop of the route is shorter, late trains included (at most 1 hour).
- **Headcode class** (`9` > `1` > `2` > `3`, or none): the overtaking order at stations with alternative platforms.
- **Save** regenerates the route's depots; **Remove** deletes the settings. Stored in
  `config/MAGIC/configs/route_timetables.json` on the server.

Step-by-step guide for players: [TUTORIAL-ROUTE-SETTINGS.md](TUTORIAL-ROUTE-SETTINGS.md).

## Cron Timetables

What it does:
- Schedules a depot's departures with a standard five-field cron expression
  (`minute hour day-of-month month day-of-week`), or a six-field one with seconds in front
  (`second minute hour day-of-month month day-of-week`), instead of MTR's hourly frequencies or departure list.
- Several expressions, separated by `;`, combine: a departure runs when any of them schedules it.
- Depots without a cron timetable keep using MTR's own scheduling unchanged.

Where:
- MTR depot screen -> `Cron` (next to `Cancellations`; shows `Cron: On` while active).

Screen:
- `Expression`: the cron expression, or several separated by `;`. The screen checks it as you type and previews the
  next departures.
- Pasting a list with one expression per line (as in a crontab) puts `; ` between them.
- `Time zone`: blank for the server's zone, or eg `Europe/London`, `America/New_York`, `UTC`, `+08:00`.
- `Clock`: `Real world` (wall-clock time in that zone; sets the depot to MTR's real-time mode) or `Minecraft`
  (Minecraft time of day; the day, month and weekday fields are ignored).
- `Enabled` / `Disabled`, `Remove`, `Cancel`, `Save`. Saving regenerates the depot (like MTR's Refresh button).

Syntax:
- `*` any value; lists `0,15,30,45`; ranges `5-23`; steps `*/30`, `5-23/2`, `10/15` (from 10 to the end, every 15).
- Month names `JAN`-`DEC`, weekday names `SUN`-`SAT`; weekday `0` and `7` are both Sunday; `?` = `*` in the day fields.
- Macros: `@yearly`/`@annually`, `@monthly`, `@weekly`, `@daily`/`@midnight`, `@hourly`.
- As in standard cron, if both day-of-month and day-of-week are restricted, a day matches if either matches.
- Six fields: the first is the second (0-59). Five fields depart at second 0.
- `;` separates expressions; each is checked on its own (its own day fields), and a time two expressions share
  departs once.
- At most 8640 departures a day (one every 10 seconds).

Examples:
- `*/30 5-23 * * 1-5` every 30 minutes from 05:00 to 23:30, Monday to Friday
- `0,15,30,45 * * * *` every quarter hour
- `0 0 25 12 *` midnight on Christmas Day
- `*/10 7-9 * * MON-FRI` every 10 minutes in the weekday morning peak
- `30 */20 6-22 * * *` every 20 minutes at half past the minute (06:00:30, 06:20:30, ...)
- `*/10 7-9 * * 1-5; */30 10-22 * * 1-5; 0 8-20 * * 6,0` a weekday peak, the weekday off-peak and an hourly weekend
- `49 6 * * 1-5; 52 10 * * 1-5; 45 16 * * 1-5; 51 18 * * 1-5` four weekday trains at 06:49, 10:52, 16:45 and 18:51

How it works:
- MTR repeats one list of departures every day. MAGIC fills that list from the second, minute and hour fields of every expression; the day, month
  and weekday fields (and daylight-saving changes) are checked for each departure at dispatch time, so a departure the
  expression does not schedule that day neither spawns a train nor appears on departure boards.
- Each departure still needs a free train in one of the depot's sidings, exactly as with MTR's own schedules.
- Local times skipped by a daylight-saving change do not depart; repeated local times depart twice.

Storage (server side, sent to every client):
- `config/MAGIC/configs/cron_timetables.json`:
```json
{
  "12345": { "cron": "*/30 5-23 * * 1-5", "time_zone": "Europe/Lisbon", "enabled": true }
}
```

## Service Hours (Repeat Indefinitely depots)

What it does:
- Trains of a depot with MTR's `Repeat Indefinitely` loop on their route forever and never go back to the depot.
  Service hours limit the loop to one or more periods of the day. Outside them, no train leaves the depot, and each
  train on the loop finishes the lap it is on and then returns to its siding.
- Example, a peak-hour service Sintra <-> Alverca with the depot in Alverca: `06:30-10:00, 16:30-20:00`. When
  the morning peak ends, each train finishes its lap and parks in Alverca. The trains leave again at 16:30.

Where:
- MTR depot screen -> `Service hours`, at the end of the `Repeat Indefinitely` row (shows `Hours: Set` while set).

Screen:
- One or more periods, separated by commas: `06:30-10:00, 16:30-20:00`. A period can run past midnight
  (`22:00-02:00`). `24:00` means midnight.
- Times use the depot's clock: Minecraft time, or real-world time when the depot uses real time (in the time zone
  of its cron timetable, or the server's).
- `Loop all day` removes the service hours; `Save` keeps them.

How it works:
- A lap ends where the depot's way back to the siding starts: normally the last platform of the depot's route
  list. Put the route that ends next to the depot last (in the example, the Sintra -> Alverca route), so the trains
  park right after the last stop instead of running empty across the line.
- A train that is already past that point when the service ends runs one more lap.
- When service starts again, trains leave on the depot's normal departures, with the normal looping path.
- Departure boards stop showing trains that will not come. During the return, only the trains still finishing
  their lap are listed.
- Ignored for manual sidings, continuous-movement transport (cable cars) and depots without `Repeat Indefinitely`.

Storage (server side, sent to every client):
- `config/MAGIC/configs/depot_service_hours.json`:
```json
{
  "12345": { "service": ["06:30-10:00", "16:30-20:00"] }
}
```

## Railway Crossings

Step-by-step guide for players: [TUTORIAL-LEVEL-CROSSING.md](TUTORIAL-LEVEL-CROSSING.md).

Blocks `Polish Level Crossing`, `Dutch Level Crossing`, `Dutch Level Crossing Light`, `Dutch Level Crossing Single Light`,
`Railroad Crossing Controller`, `Polish Crossing Gate (Left)` and `Polish Crossing Gate (Right)`, items `Axle Counter` and `Crossing Linker`. The crossing controller is either a `Railroad Crossing Controller` (a
lineside cabinet without lamps) or any level crossing (Polish or Dutch); the crossing's other level crossings and its gates are
linked to it as objects and it controls them all. (The old `Crossing Controller` and axle counter blocks are no longer
obtainable, but those already placed keep working.)

Axle counters are placed directly on existing MTR rails: hold the `Axle Counter` and right-click while aiming at a rail.
The counter clamps onto the rail to the right of the direction you are looking along it; the rail itself is not
changed. Hit it (left click) with MTR's brush in hand to remove it. If the rail is removed the counter drops as an item; if the rail is reshaped
the counter follows it. A counter only detects trains passing over its own point of the rail.

Crossing Linker modes (sneak + right-click to cycle; the icon shows the mode; this never changes a connection):
Inactive -> Start Node (green) -> End Node (red) -> Object Linking (blue).

Setup:
1. Start Node mode: right-click the controller (green outline, and a green line to where you aim), then right-click
   an axle counter on one side of the crossing. Or right-click the counter first, then the controller.
2. End Node mode: the same for the counters on the other side (red).
3. Object Linking mode: right-click the controller (blue outline), then right-click each level crossing or gate that
   should switch with it (the aimed one gets a blue outline; no line is drawn). Up to 16 objects.
- A controller can have up to 16 start and 16 end counters (eg one per track), at any distance. Linking a counter or
  object that is already linked the same way unlinks it; a counter cannot be both start and end. Right-click the
  selected block again to cancel.
- The selection is cancelled when you put the linker away, set it to Inactive or change dimension (not by distance, so
  you can walk from a far counter to the controller). Objects must be within 256 blocks of the controller.

Seeing the connections: hold an MTR brush. Each controller in range shows a green line from each start counter, a red
line from each end counter (arrows point to the controller) and a blue line to each linked object (arrows point to the
object). Without a brush nothing is shown.

Screens (right-click with MTR's brush; they cover the whole screen, slightly transparent, and do not pause the game):
- A controller (Railroad Crossing Controller or level crossing): *Components* lists every counter and object with its
  coordinates, each can be unlinked; *Timeline & Controls* switches between automatic and closed by hand, and edits
  when the lights switch on and the gates start lowering after a train is detected, and when the gates start rising
  and the lights switch off after the crossing clears (drag the markers or use the buttons, 0.05 s steps, up to 15 s);
  *Lights* (level crossings) chooses the bell sound or no sound, and the flash rate. Sneak + right-click a level
  crossing opens its Lights tab directly.
- A crossing gate: its arm length (4 to 11 blocks) and its bell sound or no sound (silent by default).
- Bells: 1 to 4, 5 (British alarm), 6 (Portuguese), 7 (Dutch mechanical, the old bell) and 8 (Dutch electronic, the
  new one).

A level crossing, gate or railroad crossing controller faces the player who places it, in steps of 22.5° like MTR's
rail nodes, eg for a crossing on a curve. A left gate's arm swings to the left as seen from the road in front of it, a right
gate's to the right.

Dutch crossings:
- `Dutch Level Crossing`: two lamps to each side, crosses and a barrier on one post, as on the Dutch railways. Place it to
  the right of the road: its barrier goes down to the left, over the half of the road that leads to the track. The barrier
  follows the gates of the timeline (its own, or that of the controller it is linked to), so it needs no separate crossing
  gates. A redstone signal lowers it too. The crossing rings the Dutch electronic bell unless another is chosen.
- *Barriers* in its *Lights* tab (right-click it with MTR's brush) is left, right, both (the second for a foot or cycle path
  beside the road) or none; *Barrier length* is 4 to 11 blocks (6 by default).
- `Dutch Level Crossing Light`: a striped post with two lamps to each side, for the left of the road or a path. Silent unless a bell is chosen.
- `Dutch Level Crossing Single Light`: a post striped along its whole length with one flashing lamp to each side, for a foot or
  cycle path. Silent unless a bell is chosen.
- Everything else (linking, screens, redstone output, 22.5° steps) is the same as for the Polish Level Crossing.

Behaviour:
- The crossing activates as soon as a train reaches any counter and stays active while the section is occupied.
  It clears once every train that entered has passed a counter on the other side, so it works in both directions
  and with closely following trains. With only start (or only end) counters linked, it is active while one is occupied.
- Fail-safe: if no counter has seen a train for 2 minutes (eg a train reversed back out), the crossing clears.
- The timeline then switches the lights and the gates (default: lights at once, gates 5 s later; both open as soon as
  the crossing clears). Gates take 5 s to lower or rise.
- While on, the lights' two lamps flash alternately (every 0.5 s by default) and a bell rings (heard up to 24 blocks
  away) unless set to no sound; while idle both lamps are dark.
- State is saved with the world; lights and gates in unloaded chunks catch up when loaded.

Redstone:
- Each level crossing and Railroad Crossing Controller outputs a redstone signal (15) while a train is in the crossing.
- Each gate outputs a signal (15) while its controller has it closed.
- Legacy axle counter blocks output a signal (15) while a train occupies their rail node.
- A level crossing also flashes and rings, and a gate lowers, while it receives a redstone signal (lever, button,
  detector rail, ...), without any linking. A redstone input never switches on their redstone output or linked
  equipment (which would latch through adjacent dust).

Performance:
- Train positions are read once per second per dimension (shared by all counters); a counter looks its rail up by id
  instead of searching the rails. Crossings never load chunks while running (linking a counter to a far controller
  loads the controller's chunk once).

### MTR File Loader Thread Limit (Performance/Stability)

What it does:
- Limits MTR's file loader to a bounded thread pool instead of an unbounded cached thread pool, reducing the chance of runaway thread creation during heavy IO.
