"""Converts the train signal models at the repository root into MAGIC's OBJ assets.

    python -I tools/convert_signals.py <repo root>

Portuguese 4-aspect signal (sinal_4.obj / sinal_4.mtl / sinal_principal.png, Blender, metres):
  - signal_pt4_body.obj: everything but the four lenses, on one atlas (signal_pt4.png): the back plate's texture on the
    left, a cell per plain material colour on the right.
  - signal_pt4_lamp_<n>.obj: each lens (0 top yellow, 1 green, 2 red, 3 bottom yellow), drawn with a lamp texture.
  The model is exported twice in the .blend (Cube.001 and Cube.012, and every lens twice); only one copy is kept.

German signals (german_signal_i_think.bbmodel / col.png, Blockbench mesh elements, 1/16 block):
  - three signal heads, one OBJ each (signal_de_<n>_body.obj), on col.png reduced to 2048 x 2048 (signal_de.png);
  - their lamps (faces mapped on the red, yellow and green lamp spots of col.png) in signal_de_<n>_lamp_<colour>.obj.

German signal mast (german signal poles/model.obj, Blockbench OBJ in metres, on the same col.png as the heads):
  - signal_de_pole_top.obj / signal_de_pole_middle.obj: one block of mast each (see convert_de_poles).

Every OBJ: 1 unit = 1 block, y up from the bottom of the model, centred on the post, lamps towards +z; v measured from
the top of the texture (how MTR reads it). The lamp OBJs map every face on the middle of the texture, which is one plain
colour (lamp_off.png / lamp_<colour>.png).
"""
import json
import math
import os
import sys

from PIL import Image

Image.MAX_IMAGE_PIXELS = None

ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'
OUT_OBJ = os.path.join(ROOT, 'common/src/main/resources/assets/jme/models/obj')
OUT_TEX = os.path.join(ROOT, 'common/src/main/resources/assets/jme/textures/block')


def _normal(poly):
    n = [0.0, 0.0, 0.0]
    for i in range(len(poly)):
        a, b = poly[i], poly[(i + 1) % len(poly)]
        n[0] += (a[1] - b[1]) * (a[2] + b[2])
        n[1] += (a[2] - b[2]) * (a[0] + b[0])
        n[2] += (a[0] - b[0]) * (a[1] + b[1])
    return n


def _projected(poly):
    """The polygon in 2D (dropping the axis it faces most), counter-clockwise when seen from its front."""
    n = _normal(poly)
    axis = max(range(3), key=lambda k: abs(n[k]))
    i, j = [k for k in range(3) if k != axis]
    pts = [(p[i], p[j]) for p in poly]
    return pts if n[axis] > 0 else [(-x, y) for x, y in pts]


def _cross(o, a, b):
    return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])


def is_convex(poly):
    pts = _projected(poly)
    return all(_cross(pts[i - 1], pts[i], pts[(i + 1) % len(pts)]) >= -1e-12 for i in range(len(pts)))


def triangulate(poly):
    """Ear clipping: triangles (as indices into the polygon) with the polygon's winding."""
    pts = _projected(poly)
    remaining = list(range(len(pts)))
    triangles = []
    guard = 0
    while len(remaining) > 3 and guard < 10000:
        guard += 1
        clipped = False
        for k in range(len(remaining)):
            a, b, c = remaining[k - 1], remaining[k], remaining[(k + 1) % len(remaining)]
            if _cross(pts[a], pts[b], pts[c]) <= 1e-12:
                continue
            inside = False
            for m in remaining:
                if m in (a, b, c):
                    continue
                p = pts[m]
                if _cross(pts[a], pts[b], p) >= 0 and _cross(pts[b], pts[c], p) >= 0 and _cross(pts[c], pts[a], p) >= 0:
                    inside = True
                    break
            if not inside:
                triangles.append((a, b, c))
                remaining.pop(k)
                clipped = True
                break
        if not clipped:
            break
    if len(remaining) >= 3:
        # Degenerate leftovers (collinear points): fan them.
        for k in range(1, len(remaining) - 1):
            triangles.append((remaining[0], remaining[k], remaining[k + 1]))
    return triangles


def write_obj(name, header, faces):
    """faces: list of [(x, y, z, u, v), ...] polygons, v from the top."""
    verts = {}
    vts = {}
    lines_v, lines_vt, lines_f = [], [], []
    for poly in faces:
        idx = []
        for x, y, z, u, v in poly:
            key = (round(x, 5), round(y, 5), round(z, 5))
            if key not in verts:
                verts[key] = len(verts) + 1
                lines_v.append('v %.5f %.5f %.5f' % key)
            tkey = (round(u, 6), round(v, 6))
            if tkey not in vts:
                vts[tkey] = len(vts) + 1
                lines_vt.append('vt %.6f %.6f' % tkey)
            idx.append('%d/%d' % (verts[key], vts[tkey]))
        if len(idx) <= 3 or (len(idx) == 4 and is_convex(poly)):
            lines_f.append('f ' + ' '.join(idx))
        else:
            # MTR's OBJ reader only takes triangles and (convex) quads; some of Blender's n-gons are concave (the caps
            # of the lamp hoods), so they are cut into triangles by ear clipping, keeping their winding.
            for a, b, c in triangulate(poly):
                lines_f.append('f %s %s %s' % (idx[a], idx[b], idx[c]))
    with open(os.path.join(OUT_OBJ, name + '.obj'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# ' + header + '\n# 1 unit = 1 block; v is measured from the top of the texture like MTR reads it.\n')
        f.write('mtllib signal.mtl\no %s\nusemtl signal\n' % name)
        f.write('\n'.join(lines_v) + '\n' + '\n'.join(lines_vt) + '\n' + '\n'.join(lines_f) + '\n')
    print(name, len(faces), 'faces')


def solid_png(name, rgba):
    Image.new('RGBA', (4, 4), rgba).save(os.path.join(OUT_TEX, name + '.png'))


# ---------------------------------------------------------------- Portuguese signal

def read_mtl(path):
    mats, cur = {}, None
    for line in open(path, encoding='utf-8'):
        p = line.split()
        if not p:
            continue
        if p[0] == 'newmtl':
            cur = p[1]
            mats[cur] = {}
        elif p[0] == 'Kd' and cur:
            mats[cur]['kd'] = tuple(float(c) for c in p[1:4])
        elif p[0] == 'map_Kd' and cur:
            mats[cur]['map'] = p[1]
    return mats


def convert_pt():
    mats = read_mtl(os.path.join(ROOT, 'sinal_4.mtl'))
    v, vt = [], []
    objects = []  # [name, material, [faces of (vi, ti)]]
    cur_o, cur_m = None, None
    for line in open(os.path.join(ROOT, 'sinal_4.obj'), encoding='utf-8'):
        p = line.split()
        if not p:
            continue
        if p[0] == 'v':
            v.append(tuple(float(c) for c in p[1:4]))
        elif p[0] == 'vt':
            vt.append(tuple(float(c) for c in p[1:3]))
        elif p[0] == 'o':
            cur_o = p[1]
        elif p[0] == 'usemtl':
            cur_m = p[1]
            objects.append([cur_o, cur_m, []])
        elif p[0] == 'f':
            face = []
            for q in p[1:]:
                parts = q.split('/')
                face.append((int(parts[0]) - 1, int(parts[1]) - 1 if len(parts) > 1 and parts[1] else -1))
            objects[-1][2].append(face)

    # Drop the second copy of the model: same material and the same vertices.
    seen = set()
    kept = []
    for name, mat, faces in objects:
        key = (mat, tuple(sorted(tuple(round(c, 4) for c in v[i]) for f in faces for i, _ in f)))
        if key in seen:
            continue
        seen.add(key)
        kept.append((name, mat, faces))

    lens_mats = {}  # material -> lamp index, by height (top first)
    lens = [(mat, max(v[i][1] for f in faces for i, _ in f)) for name, mat, faces in kept
            if 'kd' in mats.get(mat, {}) and max(mats[mat]['kd']) > 0.35 and 'map' not in mats[mat] and len(faces) == 80]
    for n, (mat, _) in enumerate(sorted(lens, key=lambda t: -t[1])):
        lens_mats[mat] = n
    print('PT lenses (top first):', [(m, mats[m]['kd']) for m, _ in sorted(lens, key=lambda t: -t[1])])

    # Atlas: back plate texture on the left (256 x 910 of 512 x 1024), plain colours in 32 px cells on the right.
    atlas = Image.new('RGBA', (512, 1024), (0, 0, 0, 255))
    plate = Image.open(os.path.join(ROOT, 'sinal_principal.png')).convert('RGBA').resize((256, 910), Image.LANCZOS)
    atlas.paste(plate, (0, 0))
    cells = {}

    def cell(rgb):
        key = tuple(int(round(min(1, c) ** (1 / 2.2) * 255)) for c in rgb)  # Blender's Kd is linear
        if key not in cells:
            n = len(cells)
            cx, cy = 288 + (n % 6) * 36, 16 + (n // 6) * 36
            atlas.paste(Image.new('RGBA', (32, 32), key + (255,)), (cx, cy))
            cells[key] = ((cx + 16) / 512, (cy + 16) / 1024)
        return cells[key]

    xs = [p[0] for p in v]
    zs = [p[2] for p in v]
    cx0 = (min(xs) + max(xs)) / 2
    # The post: the material whose faces reach the ground (the signal head and its bracket start at about 2.4 blocks).
    post_mats = {mat for name, mat, faces in kept if min(v[i][1] for f in faces for i, _ in f) < 0.1}
    print('PT post material:', post_mats)
    body, lamps = [], {n: [] for n in range(4)}
    head_body = []
    for name, mat, faces in kept:
        info = mats.get(mat, {})
        lamp = lens_mats.get(mat)
        for f in faces:
            poly = []
            for vi, ti in f:
                x, y, z = v[vi]
                x -= cx0
                if lamp is not None:
                    poly.append((x, y, z + 0.002, 0.5, 0.5))
                elif 'map' in info and ti >= 0:
                    u, vv = vt[ti]
                    poly.append((x, y, z, u * 256 / 512, (1 - vv) * 910 / 1024))
                else:
                    u, vv = cell(info.get('kd', (0.3, 0.3, 0.3)))
                    poly.append((x, y, z, u, vv))
            # Drawn from both sides: some faces of the .blend (eg the back plate) face away from the front.
            (lamps[lamp] if lamp is not None else body).append(poly)
            (lamps[lamp] if lamp is not None else body).append(list(reversed(poly)))
            if lamp is None and mat not in post_mats:
                head_body.append(poly)
                head_body.append(list(reversed(poly)))
    atlas.save(os.path.join(OUT_TEX, 'signal_pt4.png'))
    write_obj('signal_pt4_body', 'Portuguese 4-aspect signal, converted from sinal_4.obj (lenses in signal_pt4_lamp_*).', body)
    for n, polys in lamps.items():
        write_obj('signal_pt4_lamp_%d' % n, 'Portuguese 4-aspect signal, lens %d (0 = top).' % n, polys)

    # Without the post: the head (with its bracket) moved down to the bottom of the block, to put on MTR's signal poles.
    head_y = min(p[1] for poly in head_body for p in poly)
    print('PT head starts at y = %.3f' % head_y)

    def lowered(polys):
        return [[(x, y - head_y, z, u, vv) for x, y, z, u, vv in poly] for poly in polys]

    write_obj('signal_pt4_head_body', 'Portuguese 4-aspect signal without its post (lenses in signal_pt4_head_lamp_*).', lowered(head_body))
    for n, polys in lamps.items():
        write_obj('signal_pt4_head_lamp_%d' % n, 'Portuguese 4-aspect signal without its post, lens %d (0 = top).' % n, lowered(polys))


# ---------------------------------------------------------------- German signals

def lamp_colour(rgb, cv):
    """The lamp a face is mapped on in col.png (cv: v of the face's centre, 0 at the top), or None."""
    r, g, b = rgb[:3]
    if r > 200 and g < 80 and b < 80:
        return 'red'
    if r > 200 and g > 200 and b < 80:
        return 'yellow'
    if g > 200 and r < 150 and b < 100:
        return 'green'
    # The white lamp (Zs 1 / identification light) is the white spot in the top row of col.png; other white areas
    # (boards, stripes) are lower down.
    if r > 235 and g > 235 and b > 235 and cv < 0.03:
        return 'white'
    return None


def sorted_quad(pts):
    """Blockbench stores a quad's corners in any order: take the order with the largest area (not self-crossing)."""
    if len(pts) != 4:
        return pts
    best, best_area = pts, -1
    for order in ((0, 1, 2, 3), (0, 1, 3, 2), (0, 2, 1, 3)):
        poly = [pts[i] for i in order]
        nx = ny = nz = 0.0
        for i in range(4):
            a, b = poly[i][0], poly[(i + 1) % 4][0]
            nx += (a[1] - b[1]) * (a[2] + b[2])
            ny += (a[2] - b[2]) * (a[0] + b[0])
            nz += (a[0] - b[0]) * (a[1] + b[1])
        area = math.sqrt(nx * nx + ny * ny + nz * nz)
        if area > best_area:
            best, best_area = poly, area
    return best


def convert_de():
    model = json.load(open(os.path.join(ROOT, 'german_signal_i_think.bbmodel'), encoding='utf-8'))
    res_w, res_h = model['resolution']['width'], model['resolution']['height']
    tex = Image.open(os.path.join(ROOT, 'col.png')).convert('RGBA')
    probe = tex.resize((1024, 1024), Image.BOX)
    tex.resize((2048, 2048), Image.LANCZOS).save(os.path.join(OUT_TEX, 'signal_de.png'), optimize=True)

    polys = []  # (points [(xyz, uv)], lamp colour or None)
    for element in model['elements']:
        if element.get('type') != 'mesh':
            continue
        verts = element['vertices']
        origin = element.get('origin', [0, 0, 0])
        for face in element.get('faces', {}).values():
            keys = [k for k in face.get('vertices', []) if k in verts and k in face.get('uv', {})]
            if len(keys) < 3:
                continue
            pts = [([verts[k][i] + origin[i] for i in range(3)], face['uv'][k]) for k in keys]
            pts = sorted_quad(pts)
            cu = sum(p[1][0] for p in pts) / len(pts) / res_w
            cv = sum(p[1][1] for p in pts) / len(pts) / res_h
            colour = lamp_colour(probe.getpixel((min(1023, max(0, int(cu * 1024))), min(1023, max(0, int(cv * 1024))))), cv)
            polys.append((pts, colour))

    # The three heads stand apart along x: split at the two widest gaps between faces.
    centres = sorted(sum(p[0][0] for p in pts) / len(pts) for pts, _ in polys)
    gaps = sorted(((centres[i + 1] - centres[i], (centres[i + 1] + centres[i]) / 2) for i in range(len(centres) - 1)), reverse=True)[:2]
    cuts = sorted(g[1] for g in gaps)
    print('DE cuts at x =', cuts)
    groups = [[], [], []]
    for pts, colour in polys:
        x = sum(p[0][0] for p in pts) / len(pts)
        groups[sum(1 for c in cuts if x > c)].append((pts, colour))

    for n, group in enumerate(groups):
        all_pts = [p[0] for pts, _ in group for p in pts]
        cx = (min(p[0] for p in all_pts) + max(p[0] for p in all_pts)) / 2
        cz = (min(p[2] for p in all_pts) + max(p[2] for p in all_pts)) / 2
        y0 = min(p[1] for p in all_pts)
        body, lamps = [], {}
        for pts, colour in group:
            out = []
            for (x, y, z), (u, vv) in pts:
                bx, by, bz = (x - cx) / 16, (y - y0) / 16, (z - cz) / 16
                if colour:
                    out.append((bx, by, bz, 0.5, 0.5))
                else:
                    out.append((bx, by, bz, u / res_w, vv / res_h))
            if colour:
                lamps.setdefault(colour, []).append(out)
            else:
                # Blockbench's winding is not reliable: draw both sides.
                body.append(out)
                body.append(list(reversed(out)))
        # The head's lowest part is a thin rod (8 cm wide) under it; the head itself (its bracket, the lowest part wider
        # than 0.2 blocks) starts about 0.23 blocks higher, so on a mast the head floated over the mast's top. Put the
        # bracket on the bottom of the block (on the top of the pole under it) and cut the rod at the bracket.
        base = min(min(p[1] for p in poly) for poly in body
                   if max(p[0] for p in poly) - min(p[0] for p in poly) > 0.2)
        print('DE head', n, 'bracket at y = %.3f' % base)

        def seated(polys):
            return [[(x, max(y, base) - base, z, u, vv) for x, y, z, u, vv in poly] for poly in polys]

        body = seated(body)
        lamps = {colour: seated(polys) for colour, polys in lamps.items()}
        for colour in list(lamps):
            lamps[colour] = lamps[colour] + [list(reversed(p)) for p in lamps[colour]]
        size = (max(p[0] for p in all_pts) - min(p[0] for p in all_pts)) / 16, (max(p[1] for p in all_pts) - y0) / 16
        print('DE head', n, 'size %.2f x %.2f blocks' % size, 'lamps', {c: len(p) // 2 for c, p in lamps.items()})
        write_obj('signal_de_%d_body' % n, 'German signal head %d, converted from german_signal_i_think.bbmodel.' % n, body)
        for colour, faces in lamps.items():
            write_obj('signal_de_%d_lamp_%s' % (n, colour), 'German signal head %d, %s lamps.' % (n, colour), faces)


# ---------------------------------------------------------------- German signal poles

POLE_DIR = 'german signal poles'


def read_pole_objects():
    """The objects of german signal poles/model.obj (Blockbench, metres = blocks): {name: [polygons of (x, y, z, u, v)]}.
    v is turned to be measured from the top (the file's v is from the bottom, like every OBJ)."""
    v, vt, objects, cur = [], [], {}, None
    for line in open(os.path.join(ROOT, POLE_DIR, 'model.obj'), encoding='utf-8'):
        p = line.split()
        if not p:
            continue
        if p[0] == 'v':
            v.append(tuple(float(c) for c in p[1:4]))
        elif p[0] == 'vt':
            vt.append(tuple(float(c) for c in p[1:3]))
        elif p[0] == 'o':
            cur = objects.setdefault(p[1], [])
        elif p[0] == 'f':
            poly = []
            for q in p[1:]:
                parts = q.split('/')
                x, y, z = v[int(parts[0]) - 1]
                u, vv = vt[int(parts[1]) - 1]
                poly.append((x, y, z, u, 1 - vv))
            cur.append(poly)
    return objects


def convert_de_poles():
    """The Ks signal mast (the green lattice mast of german signal poles/, on the signal heads' texture, signal_de.png).

    The mast is made of 0.309 m cells (legs, then a cross bar at the top of the cell): the files' 'Mittelteil' is two
    cells, 'Endteil' the top cell (closed on top), and the 1000 to 4020 mm masts are Mittelteil pieces with Endteil on
    top. A MAGIC pole block is three cells (0.928 m, stretched to one block, so poles stack block by block and a signal
    head sits on the top of the block):
      - signal_de_pole_top.obj: two cells and the top cell (the 1000 mm mast), for the highest pole block;
      - signal_de_pole_middle.obj: three middle cells, for the blocks under it.
    """
    objects = read_pole_objects()

    def find(word):
        return next(faces for name, faces in objects.items() if word in name)

    def centred(polys, dy=0.0):
        xs = [p[0] for poly in polys for p in poly]
        zs = [p[2] for poly in polys for p in poly]
        cx, cz = (min(xs) + max(xs)) / 2, (min(zs) + max(zs)) / 2
        # Turned a quarter turn: the lattice (the wide side, 0.3 m, with its rungs) faces sideways, across the track,
        # and the narrow side (0.1 m) faces the train, like the signal screen; in the file the wide side faces +z.
        return [[(z - cz, y + dy, -(x - cx), u, vv) for x, y, z, u, vv in poly] for poly in polys]

    middle = centred(find('Mittelteil'))
    cell = max(p[1] for poly in middle for p in poly) / 2
    lower_cell = [poly for poly in middle if max(p[1] for p in poly) <= cell + 1e-3]
    middle3 = middle + [[(x, y + 2 * cell, z, u, vv) for x, y, z, u, vv in poly] for poly in lower_cell]
    top3 = centred(find('1000mm'))
    print('DE pole cell %.4f m, middle %d faces, top %d faces' % (cell, len(middle3), len(top3)))

    def to_block(polys):
        height = max(p[1] for poly in polys for p in poly)
        out = []
        for poly in polys:
            scaled = [(x, y / height, z, u, vv) for x, y, z, u, vv in poly]
            # Drawn from both sides, as the heads (Blockbench's winding is not reliable).
            out.append(scaled)
            out.append(list(reversed(scaled)))
        return out

    write_obj('signal_de_pole_top', 'German Ks signal mast, top block (3 cells), converted from german signal poles/model.obj.', to_block(top3))
    write_obj('signal_de_pole_middle', 'German Ks signal mast, middle block (3 cells), converted from german signal poles/model.obj.', to_block(middle3))

    # The top of the mast inside each head's block, drawn when the head is on a pole block. Each head has a green clamp
    # (a sleeve as wide and deep as the mast, a little above the bottom of the head) that sits on the mast's top, so the
    # mast goes on up into it, as on real Ks signals: the mast's top cell, squeezed to end at the top of the clamp.
    end_cell = centred(find('Endteil'))
    end_y0 = min(p[1] for poly in end_cell for p in poly)
    end_h = max(p[1] for poly in end_cell for p in poly) - end_y0
    for n in range(3):
        clamp_top = max(max(p[1] for p, _ in f) for f in read_obj('signal_de_%d_body' % n)
                        if all(abs(p[0]) < 0.06 and -0.2 < p[2] < 0.15 for p, _ in f) and min(p[1] for p, _ in f) > 0.01
                        and max(p[1] for p, _ in f) < 0.6)
        stub = [[(x, (y - end_y0) / end_h * clamp_top, z, u, vv) for x, y, z, u, vv in poly] for poly in end_cell]
        stub = stub + [list(reversed(poly)) for poly in stub]
        print('DE head %d: clamp top at %.3f, mast top drawn up to it' % (n, clamp_top))
        write_obj('signal_de_%d_mast' % n, 'German Ks signal head %d: the top of the mast, up into the clamp of the head (drawn on a pole block).' % n, stub)


def read_obj(name):
    v, vt, faces = [], [], []
    for line in open(os.path.join(OUT_OBJ, name + '.obj'), encoding='utf-8'):
        p = line.split()
        if not p:
            continue
        if p[0] == 'v':
            v.append(tuple(map(float, p[1:4])))
        elif p[0] == 'vt':
            vt.append(tuple(map(float, p[1:3])))
        elif p[0] == 'f':
            faces.append([(v[int(q.split('/')[0]) - 1], vt[int(q.split('/')[1]) - 1]) for q in p[1:]])
    return faces


def icon(name, parts, size=32, supersample=8, min_y=-1e9, side=False):
    """An item icon: the model seen from the front (or from the side), on a transparent background."""
    from PIL import ImageDraw
    big = size * supersample
    polys = []
    for obj, tex_name, dy in parts:
        tex = Image.open(os.path.join(OUT_TEX, tex_name + '.png')).convert('RGBA')
        for f in read_obj(obj):
            cu = sum(t[0] for _, t in f) / len(f)
            cv = sum(t[1] for _, t in f) / len(f)
            colour = tex.getpixel((min(tex.width - 1, int(cu * tex.width)), min(tex.height - 1, int(cv * tex.height))))
            if max(p[1] + dy for p, _ in f) >= min_y:
                h, d = (2, 0) if side else (0, 2)
                polys.append((sum(p[d] for p, _ in f) / len(f), [(p[h], max(min_y, p[1] + dy)) for p, _ in f], colour))
    pts = [p for _, poly, _ in polys for p in poly]
    minx, maxx = min(p[0] for p in pts), max(p[0] for p in pts)
    miny, maxy = min(p[1] for p in pts), max(p[1] for p in pts)
    scale = (big - 2 * supersample) / max(maxx - minx, maxy - miny)
    ox = (big - (maxx - minx) * scale) / 2
    img = Image.new('RGBA', (big, big), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    for _, poly, colour in sorted(polys, key=lambda t: t[0]):
        draw.polygon([(ox + (x - minx) * scale, big - supersample - (y - miny) * scale) for x, y in poly], fill=colour[:3] + (255,))
    os.makedirs(os.path.join(ROOT, 'common/src/main/resources/assets/jme/textures/item'), exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(os.path.join(ROOT, 'common/src/main/resources/assets/jme/textures/item', name + '.png'))


def icons():
    icon('signal_pt4', [('signal_pt4_body', 'signal_pt4', 0), ('signal_pt4_lamp_0', 'signal_lamp_off', 0), ('signal_pt4_lamp_1', 'signal_lamp_off', 0),
                        ('signal_pt4_lamp_2', 'signal_lamp_red', 0), ('signal_pt4_lamp_3', 'signal_lamp_off', 0)])
    icon('signal_pt4_head', [('signal_pt4_head_body', 'signal_pt4', 0), ('signal_pt4_head_lamp_0', 'signal_lamp_off', 0), ('signal_pt4_head_lamp_1', 'signal_lamp_green', 0),
                             ('signal_pt4_head_lamp_2', 'signal_lamp_off', 0), ('signal_pt4_head_lamp_3', 'signal_lamp_off', 0)])
    for n, name, lit in ((0, 'signal_de_main', 'red'), (1, 'signal_de_block', 'red'), (2, 'signal_de_distant', 'yellow')):
        parts = [('signal_de_%d_body' % n, 'signal_de', 0)]
        for colour in ('red', 'yellow', 'green', 'white'):
            if os.path.exists(os.path.join(OUT_OBJ, 'signal_de_%d_lamp_%s.obj' % (n, colour))):
                parts.append(('signal_de_%d_lamp_%s' % (n, colour), 'signal_lamp_' + (colour if colour == lit else 'off'), 0))
        icon(name, parts)
    # The pole: two blocks of mast, seen from the side (its lattice), so the icon is not a thin line.
    icon('signal_de_pole', [('signal_de_pole_middle', 'signal_de', 0), ('signal_de_pole_top', 'signal_de', 1)], side=True)


if __name__ == '__main__':
    os.makedirs(OUT_OBJ, exist_ok=True)
    with open(os.path.join(OUT_OBJ, 'signal.mtl'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# Signal material. map_Kd default.png makes MTR use the texture the renderer passes in.\nnewmtl signal\nmap_Kd default.png\n')
    solid_png('signal_lamp_off', (24, 24, 24, 255))
    solid_png('signal_lamp_red', (255, 40, 30, 255))
    solid_png('signal_lamp_yellow', (255, 196, 40, 255))
    solid_png('signal_lamp_green', (40, 255, 90, 255))
    solid_png('signal_lamp_white', (240, 240, 255, 255))
    convert_pt()
    convert_de()
    convert_de_poles()
    icons()
