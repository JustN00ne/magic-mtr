# MAGIC 1.7.0

The Christmas release: AI passengers, universal rails and the MAGIC Bridge Creator. Changes since 1.6.1.

## Added

- **AI passengers.** People wait on platforms, walk through stations (stairs, escalators, lifts, ticket gates),
  board and ride trains, change lines and leave at their destination. They are simulated and drawn by each player's
  own client, near that player. Off by default: ops turn them on for the whole server with
  `/magic passengers on|off` (like alternative platforms). See the
  [tutorial](TUTORIAL-AI-PASSENGERS.md) and [Features](FEATURES.md#ai-passengers).
  - Works on every Minecraft version MAGIC supports (1.16.5 to 1.20.4).
- **Passengers choose their journeys.** Every passenger has a personality (commuter, tourist, elderly, student,
  impatient or accessibility-conscious) and its own weights for journey time, changes, walking, waiting, crowding
  and reliability. It weighs the ways of making its journey (direct lines, an express against a stopping train, one
  or two changes) and takes the best one for it, so two passengers going to the same place can take different
  routes. Now and then a passenger takes a slightly worse route than its best (never a much worse one).
- **Passengers react and remember.** A passenger who has waited far longer than its line usually takes decides the
  train is not coming (cancelled, delayed, recalled to the depot), plans again without that line, and walks to
  another platform or leaves. Passengers who get off somewhere unplanned plan again from there. They remember how
  long they waited for each line and avoid lines that keep letting them down; memories fade after about 20 minutes.
- **How far passengers travel.** By default 60% of passengers travel within 5 km (5000 blocks) of where they start,
  30% within 15 km and 10% anywhere. Set by the server in `magic.json`: `passengers_local_share`,
  `passengers_local_radius`, `passengers_regional_share`, `passengers_regional_radius`.
- **Only trains and platforms in passenger service.** Trains on their way out of or back to a depot, and trains on a
  route of the Freight type, carry nobody. People only wait at (and change to) platforms where a passenger train comes
  within 30 minutes (`activeServiceMinutes` in `config/magic_passengers/config.json`); when the last one has gone, those
  still waiting leave. Platforms served only by freight or hidden routes stay empty.
- **More people.** About 300 player names whose skins passengers wear, and any skin image dropped into
  `config/magic_passengers/skins/` (for example one saved from NameMC) becomes a passenger, named after its file.
- **Station Entrance block.** An invisible block, seen only with one in your hand (like Minecraft's barrier), that marks
  where people come in and leave. Place it in a door, a passage or at the top of stairs, as many as you want. It adds an
  entrance to those MAGIC finds by itself, and works without a reload.
- **People use the station's entrances.** Besides the Station Entrance blocks, they come in and leave under a Station Name
  (Entrance) block, else through the ticket gates, else through doors, stairs or the edge of the roof, and only at a bare platform straight from the
  street. See [where people come in](TUTORIAL-AI-PASSENGERS.md#where-people-come-in).
- **Light on the game.** Stations are read in the background, so loading a big one no longer freezes the game. At most
  250 people are simulated, within 224 blocks, and drawn within 96 (`maxNpcs`, `simulationRadius`, `renderDistance`).
- **Skins load ahead.** All skins are loaded in the background as soon as passengers are on, those of the people in view
  first. Until a passenger's own skin arrives, it wears one that is already loaded.
- `/magicpassengers` (client): this player's view of the passengers: `toggle`, `stats`, `reload`, `debug`, `why`,
  `cell`, `hud`, `record`.
- **Universal rails.** A universal rail node (`jme:universal_node`, in MAGIC's creative tab) connects rails at any
  angle, not only MTR's 16 directions. A node's direction is free until its first rail binds it (an unbound node
  spins); two free nodes make a straight rail between them, also climbing straight. The nodes are light pink, and are seen
  while you hold any item of MTR or MAGIC. MTR's signals and signal removers work on their rails. Right-click a node with
  MTR's brush to set its direction, offset inside the block (up to 2 blocks each way), pitch (up to 60°), roll (up to 45°),
  superelevation and half gauge; saving rebuilds its rails. The screen is a panel at the side of the window: the node and
  lines along its rails show each change at once, before you save, and dragging the mouse beside the panel looks around. It lists the node's rails with buttons for MTR's
  shape screen and for the rail's own tilt (start, middle and end, for ops or creative mode). Rolled rails, the
  trains on them (bodies, bogies, gangways) and riding players roll with them. See
  [Features](FEATURES.md#universal-rails).
  - **MAGIC and FangSu are incompatible mods**: Fabric refuses to start with both installed.
  - The camera does not roll with the train; MAGIC's own rail tilt camera option is unchanged.
  - A train path follows the best aligned rail at a universal node (tolerance 22.5°, `-Dmagic.pathAngleTolerance=`), so
    it never turns into a branch.
  - MAGIC now needs Fabric Loader 0.15.0 or later.

- **MAGIC Bridge Creator.** Draw the cross section of a bridge, a viaduct, a tunnel or a wall, and build it along a rail by
  clicking the rail's two nodes (MTR's or universal ones). Right-click away from a node opens its editor:
  - nine ready-made bridges (stone viaduct, brick arcade, concrete arches, trusses, timber trestle, ...), for one
    to four tracks and with the span you choose, also on diagonal and curved rails;
  - pillars that go down to the ground, through water and trees, and spans stretched to end whole at the end of the rail;
  - several sections in one design, each with its own start, gap between repeats, size (up to 101 x 101) and layers (drawings
    one behind the other, eg a pillar);
  - a block list with search, each block's properties (facing, half, ...), mixes of blocks with weights, air to clear blocks,
    and blocks that are only built in air;
  - designs as files in the game's `magic_bridges` folder, or as text in the clipboard.

  Blocks are turned to the rail, slabs follow slopes in half blocks and gaps in curves are filled. It builds a little every
  tick, in MTR's list of rail actions, where it can be cancelled. See [Features](FEATURES.md#magic-bridge-creator).
- **Dutch level crossings.** `Dutch Level Crossing` has lamps, crosses and a barrier that goes down with the crossing's
  timeline, on one post; its screen sets the barrier to the left, the right, both or none, and 4 to 11 blocks long. `Dutch Level Crossing Light` is a striped post with only the lamps,
  and `Dutch Level Crossing Single Light` one with a single lamp to each side. They are linked and set
  up like the Polish Level Crossing. See [Features](FEATURES.md#railway-crossings).
- **Dutch station and street furniture**, from the NL Deco pack by Szandor13: bus shelters, bus stop signs, timetable
  boards and station signs, placed in 22.5° steps. The station signs show the name of the station they stand in.
  The bus stop signs work like a PIDS: within 10 blocks of a platform they show the stop's name and its lines, with
  their numbers and next stops. Bus and Trolleybus routes give the bus symbol, Tram and Light Rail routes the tram symbol. See
  [Features](FEATURES.md#dutch-station-and-street-furniture-nl-deco).

## Changed

- **The crossing gates are now called `Polish Crossing Gate (Left)` and `Polish Crossing Gate (Right)`.** The icons of the
  Polish and Dutch crossing equipment have the country's flag. Gates already placed are not affected.
- **Crossing equipment turns in 22.5° steps**, like MTR's rail nodes: level crossings and gates (were 45°) and the
  railroad crossing controller (was 90°). Those already placed keep their direction. MAGIC's train signals already
  turned in 22.5° steps.
- **Axle counters are only broken with MTR's brush in hand** (either hand), in creative mode too, so they are not
  knocked off a rail by accident. A counter still drops when its rail is removed.

## Fixes

- **Invisible blocks on Minecraft 1.16.5.** Level crossings, crossing gates, axle counters and train signals could be
  placed but were not seen there, because MTR cannot draw OBJ models on that version. MAGIC now draws them itself, and
  the new blocks too. Other Minecraft versions were not affected.
- **Crossing gates dropped with the lights.** Level crossings and crossing controllers give a redstone signal as soon
  as a train is detected, and a gate next to one of them took that signal and started lowering at once, together
  with the lights, ignoring the timeline. Gates now ignore the signal of MAGIC's crossing equipment and follow its
  timeline instead (a gate that is only placed next to a level crossing, not linked, closes when that crossing's
  timeline lowers its gates). Other redstone signals still lower a gate at once.
- **Gates wait 5 seconds after the lights by default** (was 3), as on real crossings, so a car already on the crossing
  can clear it. Crossings already built keep the delay saved in their timeline (`Defaults` in the controller's
  timeline sets 5 s).
- **The MTR dashboard's map jumped back to the player.** With `Auto-save Dashboard Map` on, the map was centred on
  the player again every time the dashboard came back (after closing a station, route or platform editor, or
  resizing the window), losing the place being worked on. It is now placed (saved zoom, centred on the player) only
  when the dashboard opens.
- **Overlapping texts and buttons in MAGIC's screens.** At a large GUI scale, or in a small window, texts and buttons
  were drawn on top of each other. MAGIC's own screens now use a smaller scale while they are open when they do not fit,
  and the scale set in the options comes back when they close. MTR's screens always keep the scale set in the options;
  in the siding screen, `Cancellations` is now next to `Drivable Vehicle`.
  These overlaps were fixed at every scale:
  - platform screen: the numbers under the dwell time were over the `Stop Position` button;
  - rail screen: the names of the `Tilt` sliders were over the sliders (the name is now part of each slider's text);
  - `Cancellations` of a depot, `Rail Connector`, `Custom Track Gradient`, the train detector, the universal rail node
    and the level crossing screens.
