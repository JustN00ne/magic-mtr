/* MAGIC web map core (/).

   Projection: the map is linear in blocks. The whole Minecraft world, 2^26 blocks across centred on 0,0, is the unit
   square of MapLibre's Web Mercator plane, so there is no wrap-around, no stretching away from z = 0, and the map pans
   as far as the world goes in every direction. Tiles from /api/tiles use the same square (see TileRenderer.java).
   One block is one pixel at zoom 17. MC.Z(z) turns the zoom levels the pages used before (64 blocks per degree) into
   this projection's, so a zoom that showed a whole town still does.

   Trains: MC.Trains moves each train along the track ahead of it between two snapshots of /api/rails?mode=core-vehicles,
   the way MTR Core drives it: it accelerates and brakes with the train's own acceleration and deceleration, keeps to
   the speed limit of each rail, brakes in time for lower limits ahead, and stops at platforms. */
(function(global){
'use strict';

var WORLD = 67108864;          /* 2^26 blocks */
var HALF = WORLD / 2;
var ZOOM_OFFSET = Math.log(WORLD / 23040) / Math.LN2;   /* old projection: 360 degrees x 64 blocks */
var D2R = Math.PI / 180;

/* Block x/z to [lng, lat]. */
function ll(x, z){
  var mx = (x + HALF) / WORLD, my = (z + HALF) / WORLD;
  return [mx * 360 - 180, 360 / Math.PI * Math.atan(Math.exp((180 - my * 360) * D2R)) - 90];
}
/* [lng, lat] or {lng, lat} to block {x, z}. */
function toBlock(lngLat){
  var lng = Array.isArray(lngLat) ? lngLat[0] : lngLat.lng, lat = Array.isArray(lngLat) ? lngLat[1] : lngLat.lat;
  var mx = (lng + 180) / 360;
  var my = (180 - Math.log(Math.tan(Math.PI / 4 + lat * D2R / 2)) / D2R) / 360;
  return { x: mx * WORLD - HALF, z: my * WORLD - HALF };
}
function Z(oldZoom){ return oldZoom + ZOOM_OFFSET; }
/* Blocks per screen pixel at a zoom (MapLibre's world is 512 px wide at zoom 0). */
function blocksPerPixel(zoom){ return WORLD / (512 * Math.pow(2, zoom)); }

/* Options every MAGIC map uses. */
function mapOptions(extra){
  var o = { center: ll(0, 0), zoom: Z(3), minZoom: 2, maxZoom: 22, renderWorldCopies: false, attributionControl: false };
  for (var k in extra) if (Object.prototype.hasOwnProperty.call(extra, k)) o[k] = extra[k];
  return o;
}

/* The world map underlay. Tiles of areas that were loaded since the last refresh appear when the source is refreshed
   (every TILE_REFRESH_MS, or with refreshWorld()). */
var TILE_REFRESH_MS = 120000;
function tileUrl(apiFn){
  var base = location.origin + (apiFn ? apiFn('/api/tiles/{z}/{x}/{y}.png') : '/api/tiles/{z}/{x}/{y}.png');
  return base + (base.indexOf('?') < 0 ? '?' : '&') + 'p=blocks&v=' + Math.floor(Date.now() / TILE_REFRESH_MS);
}
function addWorldLayer(map, id, paint, layout, apiFn, before){
  map.addSource(id, { type: 'raster', tiles: [tileUrl(apiFn)], tileSize: 256, minzoom: 0, maxzoom: 18 });
  map.addLayer({ id: id, type: 'raster', source: id, layout: layout || {}, paint: paint || {} }, before);
  setInterval(function(){ refreshWorld(map, id, apiFn); }, TILE_REFRESH_MS);
}
function refreshWorld(map, id, apiFn){
  var src = map.getSource(id);
  if (src && typeof src.setTiles === 'function') src.setTiles([tileUrl(apiFn)]);
}

/* ── train motion ── */
var DEFAULT_ACCEL = 1e-6;      /* 1 m/s² in blocks per ms², if MTR Core did not send one */
var STEP_MS = 50;
var BLEND_MS = 700;

function lastAtOrBefore(pairs, d){
  var v = pairs.length ? pairs[0][1] : 0;
  for (var i = 0; i < pairs.length && pairs[i][0] <= d + 1e-6; i++) v = pairs[i][1];
  return v;
}

/* Point and direction at distance d along points [[x, z, d], ...]. */
function along(points, d, hint){
  var i = Math.max(1, hint || 1);
  while (i > 1 && points[i - 1][2] > d) i--;
  while (i < points.length - 1 && points[i][2] < d) i++;
  var a = points[i - 1], b = points[i], len = b[2] - a[2];
  var f = len > 0 ? Math.max(0, Math.min(1, (d - a[2]) / len)) : 1;
  var dx = b[0] - a[0], dz = b[1] - a[1], dl = Math.sqrt(dx * dx + dz * dz) || 1;
  return { x: a[0] + dx * f, z: a[1] + dz * f, dir: [dx / dl, dz / dl], i: i };
}

function MotionState(v, now){
  var m = v.motion;
  this.points = m.points;
  this.length = m.points[m.points.length - 1][2];
  this.limits = m.limits && m.limits.length ? m.limits : [[0, Math.abs(v.speedLimit || 0) || Math.abs(v.speed || 0)]];
  this.stops = (m.stops || []).map(function(s){ return s[0]; });
  if (m.stopAt > 0) this.stops.push(m.stopAt);
  this.stops.sort(function(a, b){ return a - b; });
  this.accel = m.accel > 0 ? m.accel : DEFAULT_ACCEL;
  this.decel = m.decel > 0 ? m.decel : DEFAULT_ACCEL;
  this.speed = Math.abs(v.speed || 0);
  this.d = 0;
  this.t = now;
  this.hint = 1;
  /* A train standing at a platform stays there until a snapshot shows it moving. */
  this.holding = this.speed < 1e-6;
}

/* Highest speed allowed at distance d: the limit here, braking curves to lower limits ahead, and the next stop. */
MotionState.prototype.allowed = function(d){
  var b2 = 2 * this.decel, max = lastAtOrBefore(this.limits, d), i;
  for (i = 0; i < this.limits.length; i++) {
    var L = this.limits[i];
    if (L[0] > d && L[1] < max) max = Math.min(max, Math.sqrt(L[1] * L[1] + b2 * (L[0] - d)));
  }
  for (i = 0; i < this.stops.length; i++) {
    if (this.stops[i] > d - 0.05) { max = Math.min(max, Math.sqrt(b2 * Math.max(0, this.stops[i] - d))); break; }
  }
  /* Never run off the end of the known track. */
  return Math.min(max, Math.sqrt(b2 * Math.max(0, this.length - d)));
};

MotionState.prototype.advance = function(now){
  var left = now - this.t;
  this.t = now;
  if (this.holding) return;
  while (left > 0) {
    var dt = Math.min(STEP_MS, left), cap = this.allowed(this.d);
    if (this.speed < cap) this.speed = Math.min(cap, this.speed + this.accel * dt);
    else this.speed = Math.max(cap, this.speed - this.decel * dt * 1.5);
    this.d = Math.min(this.length, this.d + this.speed * dt);
    left -= dt;
  }
};

MotionState.prototype.position = function(){
  var p = along(this.points, this.d, this.hint);
  this.hint = p.i;
  return p;
};

/* Keeps every train's drawn position. update() with each snapshot, positions(now) every frame. */
function Trains(){ this.byId = {}; }

Trains.prototype.update = function(list, now){
  var seen = {}, self = this;
  (list || []).forEach(function(v){
    if (!v || v.id == null || !v.position) return;
    var id = String(v.id), t = self.byId[id], drawn = t && t.drawn;
    seen[id] = true;
    if (!t) t = self.byId[id] = { id: id };
    t.v = v;
    t.motion = v.motion && v.motion.points && v.motion.points.length > 1 ? new MotionState(v, now) : null;
    var target = t.motion ? t.motion.position() : { x: v.position.x, z: v.position.z, dir: null };
    /* Ease from where the train is drawn to the new snapshot, unless it jumped (new trip, depot). */
    if (drawn && Math.abs(drawn.x - target.x) + Math.abs(drawn.z - target.z) < 300) { t.blendFrom = { x: drawn.x, z: drawn.z }; t.blendAt = now; }
    else t.blendFrom = null;
    if (!t.motion) { t.fixed = target; }
  });
  Object.keys(this.byId).forEach(function(id){ if (!seen[id]) delete self.byId[id]; });
};

/* Advances every train to now and returns [{ id, v, x, z, dir, speed }]. */
Trains.prototype.positions = function(now){
  var out = [], ids = Object.keys(this.byId);
  for (var i = 0; i < ids.length; i++) {
    var t = this.byId[ids[i]], p, speed;
    if (t.motion) { t.motion.advance(now); p = t.motion.position(); speed = t.motion.speed; }
    else { p = t.fixed; speed = Math.abs(t.v.speed || 0); }
    var x = p.x, z = p.z;
    if (t.blendFrom) {
      var k = (now - t.blendAt) / BLEND_MS;
      if (k >= 1) t.blendFrom = null;
      else { k = k * k * (3 - 2 * k); x = t.blendFrom.x + (x - t.blendFrom.x) * k; z = t.blendFrom.z + (z - t.blendFrom.z) * k; }
    }
    t.drawn = { x: x, z: z };
    out.push({ id: t.id, v: t.v, x: x, z: z, dir: p.dir, speed: speed });
  }
  return out;
};

Trains.prototype.get = function(id){ return this.byId[String(id)] || null; };

/* Compass bearing in degrees (0 = north, -Z) of a direction [dx, dz], or -1. */
function bearing(dir){
  if (!dir) return -1;
  var b = Math.atan2(dir[0], -dir[1]) * 180 / Math.PI;
  return b < 0 ? b + 360 : b;
}

global.MagicMapCore = {
  WORLD: WORLD, ll: ll, toBlock: toBlock, Z: Z, blocksPerPixel: blocksPerPixel, mapOptions: mapOptions,
  addWorldLayer: addWorldLayer, refreshWorld: refreshWorld, Trains: Trains, along: along, bearing: bearing
};
})(window);
