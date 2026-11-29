# MAGIC Dashboard API Reference

MAGIC exposes an HTTP API on **port `8088`**. Port and bind address are set in `config/MAGIC/configs/dashboard_server.json` (`"port"`, `"bindAddress"`), or overridden with `-Dmagic.dashboard.port` / `-Dmagic.dashboard.bind`. With the default `"bindAddress": "auto"`, a dedicated server listens on all interfaces (players open `http://<server-ip>:8088/livemap`), while singleplayer / LAN hosts bind to `localhost` only. The API supports CORS for local development. The terrain under the map (`/api/tiles/{z}/{x}/{y}.png`) comes from BlueMap's rendered tiles when BlueMap runs on the server, filled in by MAGIC's own chunk sampling (`"worldMap"`: `"auto"` / `"bluemap"` / `"magic"`, `"blueMapPath"` in the same file).

All responses are `application/json; charset=utf-8`. Every response includes a `cachedResponseTime` (epoch millis) field.

---

## Base URL

```
http://localhost:8088
```

---

## Authentication

None. The server is localhost-only.

---

## CORS

`Access-Control-Allow-Origin: *` is set on all responses. `GET`, `POST`, and `OPTIONS` are allowed methods.

---

## Contents

* [GET /api/depots](#get-apidepots)
* [GET /api/sidings](#get-apisidings)
* [GET /api/resourcepack](#get-apiresourcepack)
* [GET /api/trackgraph](#get-apitrackgraph)
* [GET /api/trains](#get-apitrains)
* [GET /api/rails](#get-apirails)
* [GET /api/rail-tiles/...](#get-apirail-tiles)
* [GET /api/station-arrivals](#get-apistation-arrivals)
* [GET /api/players](#get-apiplayers)
* [Map editor: POST /api/editor/...](#map-editor-post-apieditor)
* [POST /api/routes](#post-apiroutes)
* [POST /api/depots](#post-apidepots)
* [POST /api/platforms](#post-apiplatforms)
* [GET /api/tiles/\{z\}/\{x\}/\{y\}.png](#get-apitileszxypng)
* [GET /api/livemap/lines](#get-apilivemaplines)
* [GET /api/rail-routes](#get-apirail-routes)
* [GET /api/map-style](#get-apimap-style)

---

## GET `/api/depots`

Returns all depots in the world with their metadata, assigned sidings, routes, and train configuration.

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension (`minecraft/overworld`, `minecraft/the_nether`, etc.) |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "depots": [
    {
      "id": "0000000000000001-0000000000000002-0000000000000003-0000000000000004-0000000000000005-0000000000000006",
      "name": "Central Depot",
      "position": { "x": 100, "y": 64, "z": 200 },
      "color": 255,
      "sidings": [
        "0000000000000011-0000000000000012-0000000000000013-0000000000000014-0000000000000015-0000000000000016"
      ],
      "routes": [
        "0000000000000021-0000000000000022"
      ],
      "trainCount": 4,
      "trainLength": 8
    }
  ]
}
```

### Fields

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex-encoded unique ID of the depot |
| `name` | string | User-assigned name |
| `position` | object | World coordinates `{x, y, z}` of the depot's start position |
| `color` | int | ARGB color value |
| `sidings` | string[] | Hex IDs of sidings belonging to this depot |
| `routes` | string[] | Hex IDs of routes assigned to this depot |
| `trainCount` | int | Number of trains this depot spawns |
| `trainLength` | int | Number of cars per train |

---

## GET `/api/sidings`

Returns all sidings with their current vehicle (train) data.

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "sidings": [
    {
      "id": "0000000000000011-0000000000000012-0000000000000013-0000000000000014-0000000000000015-0000000000000016",
      "name": "Siding A",
      "trainCount": 1,
      "trainLength": 8,
      "position": { "x": 100, "y": 64, "z": 200 },
      "depotId": "0000000000000001-0000000000000002-...",
      "vehicles": [
        {
          "id": "0000000000000031-0000000000000032",
          "speed": 0.45,
          "isOnRoute": true,
          "isFixedRoute": false,
          "routeId": "0000000000000021-0000000000000022",
          "platformId": "0000000000000041-0000000000000042"
        }
      ]
    }
  ]
}
```

### Fields

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex-encoded siding ID |
| `name` | string | User-assigned name |
| `trainCount` | int | Max trains this siding holds |
| `trainLength` | int | Max cars per train |
| `position` | object | World coordinates of the siding start |
| `depotId` | string | Hex ID of the parent depot (if any) |
| `vehicles` | array | Currently assigned trains (see below) |

#### Vehicle Object

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex-encoded vehicle ID |
| `speed` | double | Current speed in blocks/tick |
| `isOnRoute` | boolean | Whether the vehicle is currently running its route |
| `isFixedRoute` | boolean | Whether the vehicle is on a fixed path |
| `routeId` | string | Hex ID of the current route |
| `platformId` | string | Hex ID of the next target platform |

---

## GET `/api/resourcepack`

Returns all available vehicle (car) types registered in the MTR resource pack.

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "availableCars": [
    {
      "name": "SP1900",
      "id": "SP1900",
      "length": 23.0,
      "width": 3.0,
      "maxSpeed": 0.5
    },
    {
      "name": "MLR",
      "id": "MLR",
      "length": 19.5,
      "width": 3.0,
      "maxSpeed": 0.361
    }
  ]
}
```

### Fields

| Field | Type | Description |
|-------|------|-------------|
| `name` | string | Display name of the car type |
| `id` | string | Internal identifier |
| `length` | double | Car length in blocks |
| `width` | double | Car width in blocks |
| `maxSpeed` | double | Maximum speed in blocks/tick |

> **Note:** This data is read via reflection from `VehicleVehicle`. If the class structure changes, a fallback message is returned.

---

## GET `/api/trackgraph`

Returns the full track graph as a set of nodes and edges (rails).

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "nodes": [
    { "x": 100, "y": 64, "z": 200 },
    { "x": 120, "y": 64, "z": 200 }
  ],
  "edges": [
    {
      "id": "0000000000000001-0000000000000002-...",
      "from": { "x": 100, "y": 64, "z": 200 },
      "to": { "x": 120, "y": 64, "z": 200 },
      "length": 20.0,
      "speedLimit1": 0.1389,
      "speedLimit2": 0.1389
    }
  ]
}
```

### Fields

#### Node

| Field | Type | Description |
|-------|------|-------------|
| `x` | long | X coordinate (block-level precision) |
| `y` | long | Y coordinate |
| `z` | long | Z coordinate |

#### Edge

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex-encoded rail ID |
| `from` | object | Start node `{x, y, z}` |
| `to` | object | End node `{x, y, z}` |
| `length` | double | Rail length in blocks |
| `speedLimit1` | double | Speed limit at the start node (blocks/ms, i.e. km/h) |
| `speedLimit2` | double | Speed limit at the end node (blocks/ms, i.e. km/h) |

---

## GET `/api/trains`

Returns the real-time positions of all trains across all sidings.

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "trains": [
    {
      "id": "0000000000000031-0000000000000032",
      "sidingId": "0000000000000011-...",
      "speed": 0.45,
      "isOnRoute": true,
      "railProgress": 128.5,
      "routeId": "0000000000000021-0000000000000022",
      "platformId": "0000000000000041-0000000000000042"
    }
  ]
}
```

### Fields

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex-encoded vehicle ID |
| `sidingId` | string | Hex ID of the siding this train is assigned to |
| `speed` | double | Current speed (blocks/tick) |
| `isOnRoute` | boolean | Whether the train is in active service |
| `railProgress` | double | Current progress along the rail path |
| `routeId` | string | Hex ID of the assigned route |
| `platformId` | string | Hex ID of the next platform |

---

## GET `/api/rails`

Legacy endpoint. Returns rails, vehicles, and waypoints for the system map overlay. Same data as the MTR System Map API.

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension |
| `mode` | string | No | `"rails"`, `"vehicles"`, or `"routepath"` to return only that subset. Omit for full response. |
| `routeId` | string | No | When `mode=routepath`, the hex ID of the route to trace |

### Response (mode omitted)

```json
{
  "cachedResponseTime": 1726200000000,
  "jmeRailOverlayMode": "OPEN_RAILWAY_MAP",
  "jmeShowBaseRails": true,
  "jmeShowDetails": true,
  "jmeShowSignals": true,
  "jmeShowVehicles": true,
  "jmeRespectRouteFilters": true,
  "rails": [ ... ],
  "vehicles": [ ... ],
  "waypoints": [ ... ]
}
```

---

## GET `/api/rail-tiles/...`

The rails of MTR Core's live snapshot (the same as `/api/rails?mode=core-rails`), cut into tiles, so a map loads only the
rails it shows, in the detail its zoom needs. The web map (`/`) uses it instead of downloading every rail every 15
seconds. All JSON answers of the API are gzip-compressed when the client accepts it.

### `GET /api/rail-tiles/meta`

```json
{
  "version": "683ae4d748eb6ded",
  "cachedResponseTime": 1726200000000,
  "railCount": 5231,
  "fullDetailZoom": 17,
  "bounds": [-4200, -900, 6100, 3300],
  "stations": [ { "id": 123, "hex": "7b", "name": "Alpha", "color": 255, "position1": {...}, "position2": {...} } ],
  "routes": [ { "id": 171, "hex": "ab", "name": "Red line", "color": 16711680, "type": "train_metro", "jmeType": "train_metro" } ]
}
```

`version` is a hash of all rails: it changes only when a rail is added, removed, reshaped or gets another speed limit
or route. `bounds` is `[x0, z0, x1, z1]` of all rails, in blocks. `hex` is the id in hexadecimal (JSON numbers lose
precision above 2^53 in browsers).

### `GET /api/rail-tiles/{z}/{x}/{y}.json?v={version}`

Tile `(x, y)` at zoom `z` covers blocks `[x * 2^(26-z) - 2^25, (x + 1) * 2^(26-z) - 2^25)` in X, and the same with `y` in
Z (the square of `/api/tiles`). Every rail crossing the tile is sent whole:

```json
{ "v": "683ae4d748eb6ded", "z": 12, "c": 32,
  "rails": [ { "id": "...", "s1": 160, "s2": 160, "l": 52, "rt": ["000000000000ABCD"], "p": [0, 0, 32, 0, 64, 32] } ] }
```

`s1`/`s2` are the speed limits (km/h) from end 1 to 2 and back, `l` the length in blocks, `rt` the routes stopping at
the rail's ends (platform rails only), `p` the points `x0, z0, x1, z1, ...`.

Detail by zoom: from `fullDetailZoom` (17) on, every curve point is kept (one decimal). Below it, points are snapped to
a grid of `c = 2^(26-z) / 512` blocks (about two screen pixels when the tile is drawn 1024 px wide) and simplified, so
rails get coarser and blockier further out; rails that fit in one cell are left out, and at `c >= 2` rails with the
same shape and properties (double track) are sent once. With `v` equal to the current version the answer is cached by
the browser for a day.

### `GET /api/rail-tiles/bounds?ids=a,b,c`

`{ "bounds": [x0, z0, x1, z1] }` of the given rails (for search), or `{}` if none of them exists.

---

## GET `/api/station-arrivals`

The trains arriving at every platform of a station in the next 24 hours, from MTR Core's timetable (the list PIDS
show). MTR builds it from each depot's departures, so trains that have not left their depot yet are included.

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `station` | string | Yes | The station's ID in hexadecimal |
| `dimension` | string | No | Dimension |

```json
{
  "now": 1726200000000,
  "arrivals": [
    { "arrival": 1726200180000, "departure": 1726200240000, "deviation": 180000, "realtime": true, "terminating": false,
      "destination": "Beta", "routeId": "ab", "routeName": "Red line", "routeNumber": "R", "routeColor": 16711680,
      "platformName": "1", "cars": 4 }
  ]
}
```

Times are epoch milliseconds of the server (`now` is its clock). `realtime` is true for a train already running, whose
`deviation` (ms, positive = late) is included in `arrival`; false for a train still to leave its depot. Answers are
cached for 5 seconds per station.

---

## GET `/api/players`

The players online in the dimension, about once a second. Spectators and invisible players are left out. With
`"showPlayers": false` in `dashboard_server.json` the list is always empty and `enabled` is false.

```json
{
  "enabled": true,
  "updatedAt": 1726200000000,
  "players": [
    { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "name": "Steve", "x": 512.3, "y": 70.0, "z": -88.1, "vehicle": "0000000000ABCDEF" }
  ]
}
```

`GET /api/players/{uuid}/head.png` is the player's head (36 x 36 PNG), for players online only. The server gets the
skin from Mojang once per player and caches it for a day in `config/MAGIC/map/heads/`; offline-mode players get a
pattern made from their UUID.

`vehicle` is the ID of the MTR vehicle the player rides (as in `/api/rails?mode=core-vehicles`), absent on foot. Each
vehicle of `core-vehicles` also lists its players as `riders` (UUIDs).

---

## Map editor: POST `/api/editor/...`

Edits `config/MAGIC/system/*.json` from the web map. All other writes of the dashboard stay disabled. Run
`/magic auth` in game (the only way to sign in): it gives a 6-digit code (valid 5 minutes, once; click it in chat to
copy it) to enter in the editor on any device, and players with at least `opLevel` (default 2) or listed under
`editors` in `config/MAGIC/configs/dashboard_auth.json` also get a one-time link (`publicUrl` in `dashboard_server.json`
+ `/?editor=TOKEN`, valid 10 minutes; in singleplayer `http://localhost:<port>`). Every edit checks the
permission again, must come from a page of this server (`Origin`) with the `SameSite=Strict` session cookie, and copies
the previous file to `config/MAGIC/system/.backup/` (30 kept per category). A file with a JSON error is never
overwritten.

| Action | Body | |
|--------|------|-|
| `login` | `{ "token": "..." }` | Signs in with a `/magic auth` code or link token; sets the session cookie |
| `section` | `{ "category": "electrification", "index": -1, "section": { "name", "match": { "trackIds", "routeIds", "area" }, "values" } }` | `index` -1 adds the section at the top (the first matching section wins), otherwise replaces that section |
| `section/delete` | `{ "category", "index" }` | Removes a section |
| `default` | `{ "category", "values" }` | Replaces the category's default values |

Values must be text, numbers or true/false (at most 50, keys `[A-Za-z][A-Za-z0-9_]*`); empty text removes a value.
Each saved section gets `_editedBy` and `_editedAt`. The answer is the new `/api/system-data`. `GET /api/auth/me`
includes `canEdit`. `GET /api/rail-tiles/area?x1=&z1=&x2=&z2=` lists the IDs of all rails through a rectangle (the
editor's area selection).

---

## POST `/api/routes`

Create a route or modify its schedule.

### Request Body

**Create a route:**

```json
{
  "action": "create",
  "name": "Tung Chung Line",
  "color": "FF0000"
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `action` | string | Yes | Must be `"create"` or `"setSchedule"` |
| `name` | string | Yes (create) | Route display name |
| `color` | string | No | Hex color string (with or without `#`). Default: `FFFFFF` |

**Set schedule:**

```json
{
  "action": "setSchedule",
  "routeId": "0000000000000021-0000000000000022",
  "frequency": 120,
  "circular": false
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `action` | string | Yes | Must be `"setSchedule"` |
| `routeId` | string | Yes | Hex ID of the route to modify |
| `frequency` | int | No | Headway in seconds (default: 120) |
| `circular` | boolean | No | Whether the route runs in a loop |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "success": true,
  "routeId": "0000000000000021-0000000000000022"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `success` | boolean | Whether the operation succeeded |
| `routeId` | string | Hex ID of the created/modified route |
| `error` | string | Error message (only when `success` is `false`) |

---

## POST `/api/depots`

Modify depot configuration (train count and train length).

### Request Body

```json
{
  "depotId": "0000000000000001-0000000000000002-...",
  "trainCount": 6,
  "trainLength": 10
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `depotId` | string | Yes | Hex ID of the depot |
| `trainCount` | int | No | New train count |
| `trainLength` | int | No | New train length (cars per train) |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "success": true,
  "depotId": "0000000000000001-0000000000000002-..."
}
```

| Field | Type | Description |
|-------|------|-------------|
| `success` | boolean | Whether the operation succeeded |
| `depotId` | string | Hex ID of the depot |
| `error` | string | Error message (only when `success` is `false`) |
| `note` | string | Informational note (if setter methods were unavailable) |

---

## POST `/api/platforms`

Change platform properties: station name, dwell time.

### Request Body

```json
{
  "platformId": "0000000000000041-0000000000000042",
  "name": "Hong Kong",
  "dwellTime": 30
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `platformId` | string | Yes | Hex ID of the platform |
| `name` | string | No | New station/platform name |
| `dwellTime` | int | No | New dwell time in seconds |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "success": true,
  "platformId": "0000000000000041-0000000000000042"
}
```

| Field | Type | Description |
|-------|------|-------------|
| `success` | boolean | Whether the operation succeeded |
| `platformId` | string | Hex ID of the platform |
| `error` | string | Error message (only when `success` is `false`) |
| `note` | string | Informational note (if setter methods were unavailable) |

---

## GET `/api/tiles/{z}/{x}/{y}.png`

Returns a map tile image.

### Path Parameters

| Parameter | Type | Description |
|-----------|------|-------------|
| `z` | int | Zoom level |
| `x` | int | Tile X coordinate |
| `y` | int | Tile Y coordinate |

### Response

Binary PNG image (`image/png`).

Cache headers: `Cache-Control: public, max-age=30, stale-while-revalidate=600`.

---

## GET `/api/livemap/lines`

The visible routes with their stops in order and their track, plus the stations. Used by the Livemap.

### Query Parameters

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| `dimension` | string | No | Filter by dimension |

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "lines": [
    {
      "id": "00000000000003e8",
      "name": "S1 Pasing - Riem|S1",
      "number": "S1",
      "color": 1491443,
      "transportMode": "TRAIN",
      "circular": false,
      "path": [[[-900.0, -200.0], [-896.1, -199.4]]],
      "stops": [
        { "platformId": "...", "stationId": "...", "name": "Pasing", "x": -900, "z": -200 }
      ]
    }
  ],
  "stations": [
    { "id": "...", "name": "Pasing", "code": "PAS", "color": 0, "x": -900, "z": -200 }
  ]
}
```

### Fields

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Hex route ID (IDs are strings because 64-bit numbers lose precision in JavaScript) |
| `color` | int | Route colour, `0xRRGGBB` |
| `path` | array | The track the route's trains run on, from the path MTR generated for its depot: a list of polylines of `[x, z]` points about every 4 blocks. Empty until the depot has generated its path |
| `stops` | array | The route's platforms in order, with station name and platform centre |
| `stations[].code` | string | The station's code (up to 4 letters or digits, set in game), only for stations that have one |

---

## GET `/api/rail-routes`

For every rail on a route's generated path, the routes that run over it.

### Response

```json
{
  "cachedResponseTime": 1726200000000,
  "rails": {
    "00000001-0000000a-00000005-00000002-0000000b-00000006": ["00000000000003e8"]
  }
}
```

Rails no route runs over (sidings, depots, spare track) are not listed.

---

## GET `/api/map-style`

The contents of `config/MAGIC/config/map-style.yaml` as JSON: `theme`, `background`, `defaultStyle` and `styles`
(see the wiki page *MAGIC Map Style*). If the file has a mistake, the last working version is returned with an
`error` field describing the problem.

---

## Route Types (Rail Categories)

MAGIC supports the following route/rail type categories. These can be assigned to routes via the route type override config or the System Map UI.

| Type Constant | String Value | Aliases |
|---------------|-------------|---------|
| `TRAIN_NORMAL` | `train_normal` | `normal` |
| `TRAIN_LIGHT_RAIL` | `train_light_rail` | `light_rail`, `lightrail` |
| `TRAIN_HIGH_SPEED` | `train_high_speed` | `high_speed`, `highspeed` |
| `TRAIN_METRO` | `train_metro` | `metro` |
| `TRAIN_BUS` | `train_bus` | `bus` |
| `TRAIN_TRAM` | `train_tram` | `tram` |
| `TRAIN_SBAHN` | `train_sbahn` | `sbahn`, `s_bahn`, `commuter`, `commuter_rail` |
| `TRAIN_TROLLEYBUS` | `train_trolleybus` | `trolleybus`, `trolley`, `trolley_bus` |
| `TRAIN_FREIGHT` | `train_freight` | `freight`, `cargo`, `goods` |

---

## Configuration

### Port

The dashboard server port defaults to **8088**. Override with:

```
-Dmagic.dashboard.port=9090
```

### Config Files

All MAGIC configuration files are stored under `config/MAGIC/`:

| File | Description |
|------|-------------|
| `configs/magic.json` | Main settings |
| `configs/route_types.json` | Per-route type overrides |
| `configs/depot_cancellations.json` | Per-depot cancellation settings |
| `configs/alternative_platforms.json` | Alternative platform mappings |
| `configs/platform_stop_positions.json` | Platform stop position settings |
| `configs/waypoints.json` | Custom waypoint nodes |

---

## Cancellation Behavior

When a train is cancelled (delay exceeds the depot threshold), it is **fully removed** from the vehicle list. It does not persist as a 0-car ghost entry. The cancellation record is stored internally for PIDS "Service Cancelled" display but does not appear in any API endpoint's vehicle/train data.

---

## Error Handling

All API endpoints return HTTP 200 with a JSON body containing `"success": false` and an `"error"` field when an operation fails. The server never returns HTTP 500 for application-level errors.

| HTTP Status | Meaning |
|-------------|---------|
| 200 | Request processed (check `success` field) |
| 404 | Endpoint not found |
| 405 | HTTP method not allowed |
| 500 | Internal server error (should not occur) |
