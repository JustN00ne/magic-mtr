"""Converts the Dutch level crossing and the NL Deco objects into MAGIC's OBJ assets, item icons and block JSON files.

    python -I tools/convert_dutch.py <repo root> <folder of dutch_crossing_modular.zip> <folder of NL Deco.zip>

Run convert_bus_stop.py after it: that makes the boards and icons of the bus stop signs again.

Both folders are the extracted zips (they are not in the repository). What is changed from the originals:

Dutch level crossing (crossing.obj, pole_single.obj):
  - crossing.obj is split into the post and each barrier's motor and arm, so the barriers can be hidden and each arm turns
    about its own axle. Its middle lamp is left out: a Dutch crossing with barriers has two lamps to each side.
  - pole_single.obj has one lamp to each side. It is kept as it is for the single light, with stripes along the whole
    post, and gets crossing.obj's pair of lamps instead for the light with two lamps.
  - the lit lamps are orange in the source and are made red;
  - the item icons have the Dutch flag in the corner.

NL Deco (by Szandor13 / szandorthe13th, see THIRD_PARTY_NOTICES):
  - the hanging station signs are moved down so their ceiling plates touch the top of the block they are placed in, and
    the wall signs so they are in the middle of their block;
  - the blue station signs get the white square of the real NS signs in the upper left corner of both faces.

Every OBJ: 1 unit = 1 block, y up from the bottom of the block, centred on the block; v measured from the top of the
texture (how MTR reads it).
"""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT, CROSSING, NL = sys.argv[1], sys.argv[2], sys.argv[3]
ASSETS = os.path.join(ROOT, 'common/src/main/resources/assets/jme')
CANDY = os.path.join(NL, 'assets/mtrsteamloco/eyecandies/nl_deco')
ICON_SIZE = 64

# The parts of crossing.obj that turn with each barrier: clamp, two side plates and counterweight. The barrier in ARM_LEFT
# goes down towards -z (the left of the road in front of the crossing), the other towards +z.
ARM_LEFT = {'mesh.003', 'mesh.001', 'mesh.002', 'mesh.004'}
ARM_RIGHT = {'mesh.015', 'mesh.018', 'mesh.010', 'mesh.008'}
# Each barrier's boom, made in every length the game offers (BlockCrossingGate.MIN_LENGTH to MAX_LENGTH, in blocks); in
# the source it is as long as length 6. Its side faces run along the whole boom, across the whole texture.
BOOMS = {'boom_left': {'cylinder.031'}, 'boom_right': {'cylinder.038'}}
BOOM_LENGTHS = range(4, 12)
BOOM_SOURCE_LENGTH = 6
# The motor each arm turns on.
MOTOR_LEFT = {'beveled_cuboid', 'beveled_cuboid.001', 'cylinder.025'}
MOTOR_RIGHT = {'beveled_cuboid.002', 'beveled_cuboid.003', 'cylinder.034'}
# The middle lamp on both sides, with its hanger; the other two are the flashing pair.
THIRD_LIGHT = {'cylinder', 'cylinder.002', 'cylinder.003', 'cylinder.016', 'cylinder.017', 'cylinder.018', 'cylinder.019', 'cylinder.020',
               'cylinder.022', 'cylinder.023', 'cylinder.024', 'cylinder.026', 'cylinder.027', 'cylinder.028', 'cylinder.029', 'cylinder.030',
               'sphere.002', 'sphere.006', 'tube.004', 'tube.005'}
# The flashing pair of lamps on both sides, with their hangers: what is left of these kinds of parts.
LAMP_KINDS = ('cylinder', 'sphere', 'tube', 'CrossBar')

# The white square on the NS signs, as measured on photos: 0.22 of the board's height.
MARK_SIZE = 0.11
BOARD_TOP = 3.03125
BOARD_HALF_WIDTH = 1.5
BOARD_FACE = 0.15625
# The post of pole_single.obj (bottom and top) and the stripes of the single light, in blocks; its texture runs along the
# post from left to right, over the first rows.
POST = (0.369, 4.381)
POST_ROWS = 1 / 8
STRIPE = 0.25
STRIPES = ((232, 232, 232), (200, 41, 45))
DUTCH_FLAG = ((174, 28, 40), (245, 245, 245), (33, 70, 139))
HANGING_SHIFT = 1 - 3.5625
WALL_SHIFT = 0.5 - (2.46875 + 3.09375) / 2


def load(path):
    vertices, uvs, normals, parts = [], [], [], []
    for line in open(path, encoding='utf-8'):
        p = line.split()
        if not p:
            continue
        if p[0] == 'v':
            vertices.append(tuple(map(float, p[1:4])))
        elif p[0] == 'vt':
            uvs.append((float(p[1]), 1 - float(p[2])))
        elif p[0] == 'vn':
            normals.append(tuple(map(float, p[1:4])))
        elif p[0] == 'o':
            parts.append((p[1], []))
        elif p[0] == 'f':
            face = []
            for corner in p[1:]:
                v, t, n = (corner.split('/') + ['', ''])[:3]
                face.append((vertices[int(v) - 1], uvs[int(t) - 1], normals[int(n) - 1] if n else None))
            parts[-1][1].append(face)
    return parts


def faces(parts, names=None, without=()):
    return [f for name, part in parts if (names is None or name in names) and name not in without for f in part]


def same(first, second):
    def key(face_list):
        return sorted(repr(sorted((v, t) for v, t, _ in f)) for f in face_list)
    return key(first) == key(second)


def without_lamps(face_list):
    """The faces that are not connected to anything sticking out of the post at the height of the lamps."""
    parent = {}

    def find(point):
        while parent.setdefault(point, point) != point:
            point = parent[point]
        return point

    keys = [[tuple(round(x, 4) for x in v) for v, _, _ in f] for f in face_list]
    for key in keys:
        for point in key[1:]:
            parent[find(point)] = find(key[0])
    lamps = {find(point) for point in list(parent) if abs(point[0]) > 0.3 and point[1] > 2}
    return [f for f, key in zip(face_list, keys) if find(key[0]) not in lamps]


def resize_boom(face_list, blocks):
    """The boom made longer or shorter by a number of blocks, its stripes kept their size and counted from its tip."""
    side = next(f for f in face_list if len(f) == 4)
    near = np.array(next(v for v, t, _ in side if t[0] < 0.5))
    far = np.array(next(v for v, t, _ in side if t[0] > 0.5))
    # Of the two edges along the boom, take the corners of the same one.
    near = min((np.array(v) for v, t, _ in side if t[0] < 0.5), key=lambda v: np.linalg.norm(far - v))
    along = far - near
    source = np.linalg.norm(along)
    length = 1 + blocks / source
    direction = along / np.linalg.norm(along)
    middle = (near + far) / 2 @ direction
    result = []
    for f in face_list:
        if len(f) == 4:
            # Sections of at most the source's length, from the tip to the clamp.
            start = 0
            while start < length - 1e-6:
                end = min(length, start + 1)
                section = []
                for v, t, n in f:
                    at_far = t[0] > 0.5
                    u_near, u_far = min(c[1][0] for c in f), max(c[1][0] for c in f)
                    back = start if at_far else end
                    root = np.array(v) - (along if at_far else 0)
                    u = u_far - (back - start) * (u_far - u_near)
                    section.append((tuple(root + along * (length - back)), (u, t[1]), n))
                result.append(section)
                start = end
        else:
            result.append([(tuple(np.array(v) + (along * (length - 1) if np.array(v) @ direction > middle else 0)), t, n) for v, t, n in f])
    return result


def shift(face_list, dy):
    return [[((v[0], v[1] + dy, v[2]), t, n) for v, t, n in f] for f in face_list]


def number(x):
    return ('%.5f' % x).rstrip('0').rstrip('.').replace('-0', '0') if abs(x) < 5e-6 else ('%.5f' % x).rstrip('0').rstrip('.')


def write_obj(name, source, face_list):
    tables = {'v': {}, 'vt': {}, 'vn': {}}
    lines = []

    def index(kind, value):
        return tables[kind].setdefault(' '.join(number(x) for x in value), len(tables[kind]) + 1)

    for f in face_list:
        corners = []
        for v, t, n in f:
            corner = '%d/%d' % (index('v', v), index('vt', t))
            corners.append(corner + ('/%d' % index('vn', n) if n else ''))
        lines.append('f ' + ' '.join(corners))
    with open(os.path.join(ASSETS, 'models/obj', name + '.obj'), 'w', newline='\n') as out:
        out.write('# Converted from %s by tools/convert_dutch.py; v is measured from the top of the texture.\n' % source)
        out.write('mtllib signal.mtl\no %s\nusemtl signal\n' % name)
        for kind in ('v', 'vt', 'vn'):
            out.writelines('%s %s\n' % (kind, value) for value in tables[kind])
        out.write('\n'.join(lines) + '\n')


def write_json(path, data):
    with open(os.path.join(ASSETS, path), 'w', newline='\n') as out:
        json.dump(data, out, indent=2)
        out.write('\n')


def write_block(block, particle, icon):
    write_json('blockstates/%s.json' % block, {'variants': {'': {'model': 'jme:block/%s' % particle}}})
    write_json('models/item/%s.json' % block, {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jme:item/%s' % block}})
    icon.save(os.path.join(ASSETS, 'textures/item', block + '.png'), optimize=True)


def render(face_list, texture, yaw, pitch):
    """A small software renderer for the item icons, seen from the model's front (-z) turned by yaw and pitch."""
    size = ICON_SIZE * 4
    a, b = np.radians(yaw), np.radians(pitch)
    turn_y = np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
    turn_x = np.array([[1, 0, 0], [0, np.cos(b), np.sin(b)], [0, -np.sin(b), np.cos(b)]])
    matrix = np.diag([-1, 1, 1]) @ turn_x @ turn_y
    points = np.array([v for f in face_list for v, _, _ in f]) @ matrix.T
    low, high = points[:, :2].min(0), points[:, :2].max(0)
    scale, centre = size * 0.96 / max(high - low), (low + high) / 2
    light = np.array([0.35, 0.75, -0.55]) / np.linalg.norm([0.35, 0.75, 0.55])
    image, depth = np.zeros((size, size, 4), np.uint8), np.full((size, size), 1e9)
    height, width = texture.shape[:2]
    for f in face_list:
        for k in range(1, len(f) - 1):
            corners = (f[0], f[k], f[k + 1])
            p = np.array([c[0] for c in corners]) @ matrix.T
            uv = np.array([c[1] for c in corners])
            normal = np.cross(p[1] - p[0], p[2] - p[0])
            if np.linalg.norm(normal) == 0:
                continue
            shade = 0.65 + 0.35 * abs(normal @ light) / np.linalg.norm(normal)
            x, y = (p[:, 0] - centre[0]) * scale + size / 2, size / 2 - (p[:, 1] - centre[1]) * scale
            area = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
            if abs(area) < 1e-9:
                continue
            x0, x1 = max(0, int(x.min())), min(size - 1, int(x.max()) + 1)
            y0, y1 = max(0, int(y.min())), min(size - 1, int(y.max()) + 1)
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
            w0 = ((y[1] - y[2]) * (gx - x[2]) + (x[2] - x[1]) * (gy - y[2])) / area
            w1 = ((y[2] - y[0]) * (gx - x[2]) + (x[0] - x[2]) * (gy - y[2])) / area
            w2 = 1 - w0 - w1
            z = w0 * p[0, 2] + w1 * p[1, 2] + w2 * p[2, 2]
            tx = np.clip(((w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]) * width).astype(int), 0, width - 1)
            ty = np.clip(((w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]) * height).astype(int), 0, height - 1)
            colour = texture[ty, tx]
            window = (slice(y0, y1 + 1), slice(x0, x1 + 1))
            visible = (w0 >= 0) & (w1 >= 0) & (w2 >= 0) & (z < depth[window]) & (colour[..., 3] > 25)
            image[window][visible] = np.concatenate([(colour[..., :3][visible] * shade).astype(np.uint8), np.full((visible.sum(), 1), 255, np.uint8)], 1)
            depth[window][visible] = z[visible]
    return Image.fromarray(image).resize((ICON_SIZE, ICON_SIZE), Image.LANCZOS)


def with_flag(icon, colours):
    """The icon with a small flag in its lower right corner, like the Polish level crossing's icon."""
    width, height = ICON_SIZE * 22 // 64, ICON_SIZE * 15 // 64
    scale = 8
    flag = Image.new('RGBA', (width * scale, height * scale))
    draw = ImageDraw.Draw(flag)
    for i, colour in enumerate(colours):
        draw.rectangle((0, flag.height * i // len(colours), flag.width, flag.height * (i + 1) // len(colours)), fill=colour + (255,))
    mask = Image.new('L', flag.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, flag.width - 1, flag.height - 1), 2 * scale, fill=255)
    flag.putalpha(mask)
    flag = flag.resize((width, height), Image.LANCZOS)
    icon = icon.copy()
    icon.alpha_composite(flag, (ICON_SIZE - width, ICON_SIZE - height))
    return icon


def striped(image):
    """pole_single's texture with stripes along the whole post, white at the top."""
    image = image.copy()
    draw = ImageDraw.Draw(image)
    for x in range(image.width):
        down = (1 - (x + 0.5) / image.width) * (POST[1] - POST[0])
        draw.line((x, 0, x, int(image.height * POST_ROWS) - 1), fill=STRIPES[int(down / STRIPE) % 2])
    return image


def render_light(pole, lamps, textures):
    # Both textures side by side, so the icon is drawn in one go.
    small, large = textures['dutch_crossing_light'], textures['dutch_crossing_o1']
    texture = np.zeros((large.shape[0], large.shape[1] * 2, 4), np.uint8)
    texture[:, :large.shape[1]] = large
    texture[:, large.shape[1]:] = small.repeat(large.shape[0] // small.shape[0], 0).repeat(large.shape[1] // small.shape[1], 1)

    def move(face_list, du):
        return [[(v, (t[0] / 2 + du, t[1]), n) for v, t, n in f] for f in face_list]
    return render(move(lamps, 0) + move(pole, 0.5), texture, 60, 5)


def convert_crossing():
    textures = {}
    for source, target in (('crossing_off', 'dutch_crossing'), ('crossing_light1', 'dutch_crossing_o1'), ('crossing_light2', 'dutch_crossing_o2'),
                           ('pole_single_off', 'dutch_crossing_light'), ('pole_single_off', 'dutch_crossing_single_light'),
                           ('pole_single_on', 'dutch_crossing_single_light_on')):
        image = Image.open(os.path.join(CROSSING, source + '.png')).convert('RGB')
        pixels = np.array(image).astype(float)
        lit = (pixels[..., 0] > 200) & (pixels[..., 1] > 60) & (pixels[..., 1] < 170) & (pixels[..., 2] < 60)
        pixels[lit] *= (1, 0.3, 0.7)
        image = Image.fromarray(pixels.astype(np.uint8))
        if 'single' in target:
            image = striped(image)
        image.save(os.path.join(ASSETS, 'textures/block', target + '.png'), optimize=True)
        textures[target] = np.array(image.convert('RGBA'))
    parts = load(os.path.join(CROSSING, 'crossing.obj'))
    names = {name for name, _ in parts}
    optional = {'arm_left': ARM_LEFT, 'arm_right': ARM_RIGHT, 'motor_left': MOTOR_LEFT, 'motor_right': MOTOR_RIGHT, **BOOMS}
    assert all(part <= names for part in optional.values()) and THIRD_LIGHT <= names
    write_obj('dutch_crossing_base', 'crossing.obj', faces(parts, without=THIRD_LIGHT.union(*optional.values())))
    for name, part in optional.items():
        if name in BOOMS:
            for length in BOOM_LENGTHS:
                write_obj('dutch_crossing_%s_%d' % (name, length), 'crossing.obj', resize_boom(faces(parts, part), length - BOOM_SOURCE_LENGTH))
        else:
            write_obj('dutch_crossing_' + name, 'crossing.obj', faces(parts, part))
    write_block('dutch_crossing', 'crossing_world', with_flag(render(faces(parts, without=THIRD_LIGHT | ARM_RIGHT | MOTOR_RIGHT | BOOMS['boom_right']), textures['dutch_crossing_o1'], 80, 5), DUTCH_FLAG))
    lamps = [f for name, part in parts if name.startswith(LAMP_KINDS) and name not in THIRD_LIGHT.union(*optional.values()) for f in part]
    write_obj('dutch_crossing_lamps', 'crossing.obj', lamps)
    single = faces(load(os.path.join(CROSSING, 'pole_single.obj')))
    write_obj('dutch_crossing_single_light', 'pole_single.obj', single)
    write_block('dutch_crossing_single_light', 'crossing_world', with_flag(render(single, textures['dutch_crossing_single_light_on'], 60, 5), DUTCH_FLAG))
    pole = without_lamps(single)
    write_obj('dutch_crossing_light', 'pole_single.obj', pole)
    write_block('dutch_crossing_light', 'crossing_world', with_flag(render_light(pole, lamps, textures), DUTCH_FLAG))


def mark(uv):
    """The white square on both faces, upper left as seen from in front of each."""
    square = []
    for side in (-1, 1):
        # Seen from -z the left is +x, seen from +z it is -x.
        outer, inner = -side * BOARD_HALF_WIDTH, -side * (BOARD_HALF_WIDTH - MARK_SIZE)
        z, top, bottom = side * (BOARD_FACE + 0.002), BOARD_TOP, BOARD_TOP - MARK_SIZE
        corners = [(outer, top, z), (outer, bottom, z), (inner, bottom, z), (inner, top, z)]
        square.append([(c, uv, (0, 0, side)) for c in corners])
    return square


def convert_nl_deco():
    def image(folder, name):
        return Image.open(os.path.join(CANDY, folder, name + '.png')).convert('RGBA')

    def save(picture, target):
        picture.save(os.path.join(ASSETS, 'textures/block', target + '.png'), optimize=True)
        return np.array(picture)

    # Bus shelters: each with the texture its own material names (the pack's JSON gives the small one Utrecht's).
    for suffix in ('', '_utrecht', '_large', '_large_ad', '_large_rnet'):
        block = 'nl_bus_shelter' + suffix
        shelter = faces(load(os.path.join(CANDY, 'bus_shelter', block + '.obj')))
        write_obj(block, block + '.obj (NL Deco)', shelter)
        write_block(block, 'nl_deco', render(shelter, save(image('bus_shelter', 'bus_shelter' + suffix), block), 25, 15))
    texture = save(image('bus_sign', 'bus_sign'), 'nl_bus_sign')
    for suffix in ('', '_front', '_side'):
        block = 'nl_bus_sign' + suffix
        sign = faces(load(os.path.join(CANDY, 'bus_sign', block + '.obj')))
        write_obj(block, block + '.obj (NL Deco)', sign)
        write_block(block, 'nl_deco', render(sign, texture, 25, 5))

    schedule = faces(load(os.path.join(CANDY, 'schedule_sign', 'nl_schedule_sign.obj')))
    assert schedule == faces(load(os.path.join(CANDY, 'schedule_sign', 'nl_schedule_sign_ovg.obj')))
    write_obj('nl_schedule_sign', 'nl_schedule_sign.obj (NL Deco)', schedule)
    for suffix in ('', '_ovg'):
        block = 'nl_schedule_sign' + suffix
        write_block(block, 'nl_deco', render(schedule, save(image('schedule_sign', block), block), 25, 10))

    # A white cell in an unused corner of the blue signs' texture, for the square.
    textures = {suffix: image('station_sign', 'nl_station_sign' + suffix) for suffix in ('', '_rnet', '_mrw', '_ovg')}
    blue = textures['']
    assert blue.crop((120, 120, 128, 128)).getextrema()[3] == (0, 0)
    blue.paste((240, 240, 240, 255), (120, 120, 128, 128))
    pixels = {suffix: save(picture, 'nl_station_sign' + suffix) for suffix, picture in textures.items()}
    for shape, dy in (('standing', 0), ('hanging', HANGING_SHIFT), ('wall', WALL_SHIFT)):
        name = 'nl_station_sign_' + shape
        sign = faces(load(os.path.join(CANDY, 'station_sign', name + '.obj')))
        for suffix in ('_rnet', '_mrw', '_ovg'):
            # The same model, with its parts listed in another order.
            assert same(sign, faces(load(os.path.join(CANDY, 'station_sign', name + suffix + '.obj'))))
        write_obj(name, name + '.obj (NL Deco)', shift(sign, dy))
        write_obj(name + '_ns', name + '.obj (NL Deco), with the white square', shift(sign + mark((124 / 128, 124 / 128)), dy))
        for suffix in textures:
            write_block(name + suffix, 'nl_deco', render(sign + (mark((124 / 128, 124 / 128)) if not suffix else []), pixels[suffix], 25, 10))
    write_json('models/block/nl_deco.json', {'textures': {'particle': 'jme:block/signal_lamp_off'}, 'elements': []})


convert_crossing()
convert_nl_deco()
