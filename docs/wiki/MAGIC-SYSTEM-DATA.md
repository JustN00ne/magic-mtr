# MAGIC System Data

> **Editing from the map:** `/magic auth` signs you in on the web map; its pencil button opens the editor, which writes these files for you
> (select rails or an area, pick a category, set the values). See the [MAGIC API](../MAGIC-API.md#map-editor-post-apieditor).


Rail data for the web map (port 8088) that MTR does not have: electrification, track gauge, what the line is used
for, who operates it. One file per category, in `config/MAGIC/system/`.

Everything MTR has comes from MTR Core and needs no configuration: rail positions and curves, speed limits (per
direction), lengths, stations, platforms, routes and trains.

## Files

The folder is created with these files the first time the map is opened:

| File | Values |
| --- | --- |
| `electrification.json` | `electrified` (`contact_line`, `rail`, `4th_rail`, `ground-level_power_supply`, `no`), `voltage` (V), `frequency` (Hz, `0` = DC) |
| `gauge.json` | `gauge` (mm, eg `1435`, `1668`, `1000`) |
| `usage.json` | `railway` (`rail`, `light_rail`, `subway`, `tram`, `narrow_gauge`, `monorail`, `funicular`, ...), `usage` (`main`, `branch`, `industrial`, `military`, `tourism`, `test`) |
| `operator.json` | `operator`, `operatorShort`, `ref` |

Any other `<category>.json` you add works the same way, and its values can be used by map styles
([MAGIC Map Style](MAGIC-MAP-STYLE.md)), eg an `owner.json` with an `owner` value.

## Format

```json
{
  "default": { "electrified": "no" },
  "sections": [
    {
      "name": "Main line",
      "match": {
        "trackIds": ["<rail ID>"],
        "routeIds": ["<route ID or name>"],
        "area": { "x1": -500, "z1": -500, "x2": 500, "z2": 500 }
      },
      "values": { "electrified": "contact_line", "voltage": 25000, "frequency": 50 }
    }
  ]
}
```

- A rail takes the `values` of the **first** section in the file that matches it, otherwise the file's `default`.
  Each file is matched on its own, so a rail can be in one electrification section and another gauge section.
- `match` accepts any of `trackIds` (click a rail on the map to see its ID), `routeIds` (every rail a route runs on)
  and `area` (any rail with a point inside the rectangle). One is enough.
- An electrified rail without a `voltage` is 3000 V DC; an AC voltage (4000 V and up) without a `frequency` is 50 Hz.
- Keys starting with `_` are ignored (use them for notes).

Files are read again a few seconds after you save them, without a restart. If a file has a JSON error, the map keeps
its last working version and shows the error at the top.

## map.yaml

`config/MAGIC/config/map.yaml` ([MAGIC Railways](MAGIC-RAILWAYS.md)) still works. Where both set a value, the
`system/` files win. A `maxspeed` in `map.yaml` is only used for rails that have no speed limit in MTR.
