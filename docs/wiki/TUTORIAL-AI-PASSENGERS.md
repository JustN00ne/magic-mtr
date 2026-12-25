# Tutorial: AI passengers

**What you get:** people who come into your stations, wait on the platforms, board the trains, change lines and leave.
You do not place them: they use the MTR stations, routes and trains you already have.

Needs MAGIC 1.7.0 or later, on the server and on each player's game.

---

## Step 1: turn them on

They are **off** by default. In each world or server, an op types:

```
/magic passengers on
```

`/magic passengers` alone shows the state, `/magic passengers off` turns them off for everyone.

Each player's own game creates and draws the people around that player. A player who does not want them types
`/magicpassengers toggle`: it only affects that player.

---

## Step 2: check your trains

People only appear where a passenger train really runs:

1. The platform belongs to an MTR **route**, and the route has at least two different stops.
2. The route is not **hidden**, and its type is not **Freight**.
3. A **depot** runs that route, and a train comes to the platform **within 30 minutes**. This uses the same arrivals as
   MTR's PIDS: if a PIDS on the platform shows no train, there are no passengers either.

No one gets on at a platform where every route ends. Trains going to or from the depot, and freight trains, are empty.

---

## Step 3: check your station

People need a floor to walk on, from the street to the platform.

| Part | What it needs |
|---|---|
| **Station area** | Draw it in MTR's dashboard around the whole station, platforms included. It tells people where the station ends and which platforms belong together. |
| **Way in** | See [Entrances](#where-people-come-in) below. |
| **Corridors** | 2 blocks of free height, and a solid floor. |
| **Platform** | Next to the track, with its floor at most 2.5 blocks above or below the rails. Make it at least 2 blocks deep, so there is room to wait away from the edge. |
| **Height changes** | Stairs, slopes or MTR **escalators**. People step up half a block, but a full block needs stairs. |
| **Lifts** | MTR lifts, with free floor in front of the doors on at least two floors. |
| **Ticket gates, doors, fence gates** | People walk through them. |
| **Platform screen doors** | Work as in MTR. |
| **Benches** | Some people sit down while they wait. |

### Where people come in

People come in and go out through the station's **entrances**. There are two kinds, and people use both.

**The ones you mark**, with MAGIC's **Station Entrance** block. Place it where people should come in: in a door, a passage
or at the top of the stairs, on the floor or up to a few blocks above it. Place as many as you want. The block is
invisible and players walk through it; hold one in your hand to see them all. People must be able to walk from there to the
platform. A new block works after a few seconds, without a reload.

**The ones MAGIC finds**, by walking from the platforms to the street, which is the open air outside the station area, at
least 5 blocks from the rails. It uses the first of these that leads there:

1. A place under MTR's **Station Name (Entrance)** block. Hang one over a door to choose that door yourself.
2. **Ticket gates.**
3. **Doors, stairs, escalators**, or the edge of a roof.
4. If there is nothing of the kind, the nearest street to the platform.

If the street is out of reach, they use the first open air past the entrance, inside the station area. Underground with no
way up, they use the end of the corridors. Nearer entrances are used more than far ones.

People avoid walking on grass, dirt, sand and gravel when there is a better way, and squeeze past thin objects such as
railings and bollards.

**After you change a station, type `/magicpassengers reload`.** Until then, people keep walking as if it had not changed.
(Only escalators and Station Entrance blocks are checked again by themselves, about every 10 seconds.)

---

## Step 4: look at the result

Stand in the station. A platform fills a few seconds after the station loads, then people keep arriving. When a
train opens its doors, people get off first and others get on.

Want a quick test? Set the time to the morning rush: `/time set 1000` (07:00).

---

## How many people come?

The number changes with:

- **Time of day** (Minecraft time): busiest around 07:00 and 17:00, almost empty at night.
- **Platform size:** a bigger platform gets more people, up to 24 waiting.
- **Lines:** more lines at a platform or station mean more people. A tram or bus stop gets fewer than a metro station.
- **How long since the last train:** the longer the gap, the more people wait.

---

## Where do they go?

Each passenger picks a destination it can reach, with up to two changes. By default 60% stay within 5000 blocks, 30%
within 15000, and 10% go anywhere.

Then it compares the ways to get there. What matters most depends on who it is:

| Passenger | Cares most about |
|---|---|
| **Commuter** | A fast and reliable journey |
| **Student** | A fast journey |
| **Tourist** | Few changes |
| **Elderly** | Few changes and short walks |
| **Impatient** | A short wait |
| **Accessibility** | Short walks and lifts instead of stairs |

If the train does not come for a long time, the passenger looks for another line or leaves. Passengers remember lines
that let them down, and avoid them for a while. This memory is lost when you leave the world.

---

## Change the settings

### For the whole server: `magic.json`

| Setting | Default | What it does |
|---|---|---|
| `passengers_enabled` | `false` | Same as `/magic passengers on` / `off` |
| `passengers_local_share`, `passengers_local_radius` | `0.6`, `5000` | Share of short trips, and how far they go (blocks) |
| `passengers_regional_share`, `passengers_regional_radius` | `0.3`, `15000` | Share of medium trips, and how far they go. The rest go anywhere. |

### For one player: `config/magic_passengers/config.json`

This file is on **each player's** computer. Save it, then type `/magicpassengers reload`.

| Setting | Default | What it does |
|---|---|---|
| `maxNpcs` | `250` | Most people at once (up to 1000). **Lower it first if the game is slow.** |
| `renderDistance` | `96` | How far away people are drawn (blocks) |
| `simulationRadius` | `224` | How far away stations and trains have people (blocks). Never more than your render distance. |
| `platformWaitingBase` | `12` | How busy platforms are. `24` is twice as many people. |
| `platformWaitingMax` | `24` | Most people waiting on one platform |
| `activeServiceMinutes` | `30` | People only wait if a train comes within this time |
| `hourlyCurve` | rush hours at 7 and 17 | How busy each hour is (`1.0` is normal) |
| `routeTypeWeights` | | How busy each type of route is (`freight` is `0`) |
| `stationWeights` | empty | How busy one station is, by its exact name |
| `events` | empty | Extra people at a station during some hours |
| `entranceBlocks` | `station_name_entrance` | Blocks that mark an entrance, by part of their name (only blocks with a block entity) |
| `showNameTags` | `true` | Names above people |
| `footstepVolume` | `0.12` | `0` turns footsteps off |

Example: a very busy central station, and a match at the stadium from 19:00 to 22:00.

```json
"stationWeights": { "Central": 3.0 },
"events": [
  { "station": "Stadium", "fromHour": 19, "toHour": 22, "multiplier": 4.0 }
]
```

### Your own skins

Put skin images (`.png`) in `config/magic_passengers/skins/`: each one becomes a passenger, named after its file.
File names can only have letters, digits and `_` (up to 32), for example `lisbon_commuter.png`.

Player names in `config/magic_passengers/names.txt`, one per line, also become passengers, with the skin downloaded from
Mojang. Then type `/magicpassengers reload`.

---

## Something is wrong?

Type `/magicpassengers` first: it says if passengers are on, on the server and in your game.

| Problem | Likely cause | What to do |
|---|---|---|
| No people anywhere | They are off on the server | Step 1: `/magic passengers on` |
| Still no people anywhere | They are off in your game, or another passenger mod is installed | `/magicpassengers toggle`, or remove the other mod |
| One platform is empty | No passenger train within 30 minutes, or a hidden or freight route | Step 2. In `/magicpassengers debug` that platform says `service INACTIVE`. |
| `service UNKNOWN` | The server has not answered yet | Wait a few seconds |
| `ARRIVAL ONLY` | Every route ends at that platform | Normal: people only get off there |
| `service ACTIVE`, but few people | Night, or a small platform | Try `/time set 1000` |
| People do not reach the platform, or appear on it | The way from the street is blocked, or you changed the station | Type `/magicpassengers reload`. If it stays the same, stand on the platform and type `/magicpassengers why`: it shows how many stairs and entrance cells people can reach. |
| Nobody uses a door | MAGIC did not take it for an entrance | Place a Station Entrance block in it |
| People come in at the wrong place | MAGIC took another door for the entrance | Hang MTR's Station Name (Entrance) block over the right one (it replaces the gates and doors MAGIC finds), then `/magicpassengers reload`. The log (`latest.log`) lists the entrances of each station. |
| An empty train passes | It is out of service or freight | Normal. `/magicpassengers debug` shows the state of each train. |
| The game is slow | Too many people | Lower `maxNpcs`, then `renderDistance` |

To report a bug, type `/magicpassengers record 60` while it happens. It saves a file with what the passengers did for 60
seconds; the chat says where it is.
