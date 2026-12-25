"""Draws MAGIC's own icons for the universal rail node, the Bridge Creator and the Station Entrance, and colours the node.

    python -I tools/make_item_icons.py <repo root>

Everything is in MAGIC's colours: the light pink of its headings (#FFC2D7) up to nearly white, the accent (#E02F75) and
the purple (#3A164F), with the hexagon of the rail connectors' icons.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ASSETS = os.path.join(sys.argv[1], 'common/src/main/resources/assets/jme')
PINK, PALE, WHITE = (0xff, 0xc2, 0xd7), (0xff, 0xe3, 0xec), (0xff, 0xf5, 0xf8)
SHADE, ACCENT, PURPLE = (0xd9, 0x8f, 0xab), (0xe0, 0x2f, 0x75), (0x3a, 0x16, 0x4f)


def item(name):
    return os.path.join(ASSETS, 'textures/item', name + '.png')


def block(name):
    return os.path.join(ASSETS, 'textures/block', name + '.png')


def logo():
    """The hexagon in the middle of the connector's icon."""
    connector = Image.open(os.path.join(sys.argv[1], 'rail_connector_magic.png')).convert('RGBA')
    pixels = np.array(connector)
    region = pixels[8:24, 8:24]
    # Without the pieces of rail beside it: the hexagon is 14 wide.
    region[:, :1] = 0
    region[:, 15:] = 0
    return Image.fromarray(region)


def node_icon():
    scale = 8
    image = Image.new('RGBA', (32 * scale, 32 * scale))
    pen = ImageDraw.Draw(image)
    # Two tracks crossing at an odd angle.
    for (x1, y1, x2, y2), light, dark in (((0, 22, 32, 10), PINK, SHADE), ((9, 0, 23, 32), WHITE, PINK)):
        x1, y1, x2, y2 = (v * scale for v in (x1, y1, x2, y2))
        length = np.hypot(x2 - x1, y2 - y1)
        nx, ny = -(y2 - y1) / length * scale, (x2 - x1) / length * scale
        for t in np.linspace(0.06, 0.94, 7):
            cx, cy = x1 + (x2 - x1) * t, y1 + (y2 - y1) * t
            pen.line((cx - nx * 6, cy - ny * 6, cx + nx * 6, cy + ny * 6), fill=dark + (255,), width=2 * scale)
        for side in (-3.5, 3.5):
            pen.line((x1 + nx * side, y1 + ny * side, x2 + nx * side, y2 + ny * side), fill=light + (255,), width=2 * scale)
    # Down to pixels without soft edges.
    small = np.array(image.resize((32, 32), Image.BOX))
    solid = small[..., 3] >= 128
    colours = np.array([PINK, SHADE, WHITE, PALE])
    nearest = np.argmin(np.abs(small[..., None, :3].astype(int) - colours).sum(-1), -1)
    small[..., :3] = colours[nearest]
    small[..., 3] = np.where(solid, 255, 0)
    image = Image.fromarray(small)
    image.alpha_composite(logo(), (8, 8))
    return image


def bridge_icon():
    image = Image.new('RGBA', (32, 32))
    pen = ImageDraw.Draw(image)
    # Deck, arch and the hangers between them.
    for x in range(5, 28, 4):
        top = 21 - round(16 * (1 - ((x + 0.5 - 16) / 15) ** 2) ** 0.5)
        pen.line((x, top, x, 22), fill=SHADE + (255,))
    for r, colour in ((0, PINK), (1, WHITE), (2, PINK)):
        pen.arc((1 + r, 4 + r, 30 - r, 38 - r), 180, 360, fill=colour + (255,))
    pen.rectangle((0, 21, 31, 22), fill=WHITE + (255,))
    pen.rectangle((0, 23, 31, 24), fill=PINK + (255,))
    pen.rectangle((0, 25, 31, 25), fill=SHADE + (255,))
    for x in (3, 25):
        pen.rectangle((x, 26, x + 3, 31), fill=PINK + (255,))
        pen.line((x + 3, 26, x + 3, 31), fill=SHADE + (255,))
    image.alpha_composite(logo(), (8, 8))
    return image


def outline(image, colour):
    """The icon with a line around it: a first node is chosen."""
    pixels = np.array(image)
    solid = pixels[..., 3] > 0
    grown = solid.copy()
    grown[1:] |= solid[:-1]
    grown[:-1] |= solid[1:]
    grown[:, 1:] |= solid[:, :-1]
    grown[:, :-1] |= solid[:, 1:]
    pixels[grown & ~solid] = colour + (255,)
    return Image.fromarray(pixels)


def entrance():
    image = Image.new('RGBA', (32, 32))
    pen = ImageDraw.Draw(image)
    pen.rectangle((0, 0, 31, 31), outline=ACCENT + (255,), width=2)
    # A doorway, and an arrow going in.
    pen.rectangle((14, 5, 26, 27), outline=WHITE + (255,), width=2)
    pen.rectangle((14, 13, 15, 19), fill=(0, 0, 0, 0))
    pen.rectangle((4, 15, 16, 17), fill=ACCENT + (255,))
    for i in range(6):
        pen.line((22 - i, 16 - i, 22 - i, 16 + i), fill=ACCENT + (255,))
    return image


def tint(name, dark, light):
    """The texture's own pattern between two colours."""
    grey = np.array(Image.open(block(name)).convert('L')).astype(float)
    low, high = grey.min(), grey.max()
    share = ((grey - low) / max(1, high - low))[..., None]
    pixels = np.array(dark) * (1 - share) + np.array(light) * share
    Image.fromarray(pixels.round().astype(np.uint8)).save(block(name), optimize=True)


def cube():
    lines = ['# The Station Entrance block as seen with one in hand, made by tools/make_item_icons.py', 'mtllib signal.mtl']
    low, high, faces = 0.01, 0.99, []
    a, b = low - 0.5, high - 0.5
    corners = {
        '0 0 -1': ((b, high, a), (b, low, a), (a, low, a), (a, high, a)), '0 0 1': ((a, high, b), (a, low, b), (b, low, b), (b, high, b)),
        '1 0 0': ((b, high, b), (b, low, b), (b, low, a), (b, high, a)), '-1 0 0': ((a, high, a), (a, low, a), (a, low, b), (a, high, b)),
        '0 1 0': ((a, high, a), (a, high, b), (b, high, b), (b, high, a)), '0 -1 0': ((a, low, b), (a, low, a), (b, low, a), (b, low, b)),
    }
    for points in corners.values():
        lines += ['v %g %g %g' % p for p in points]
    lines += ['vt 0 0', 'vt 0 1', 'vt 1 1', 'vt 1 0'] + ['vn ' + n for n in corners] + ['o entrance', 'usemtl signal']
    for i in range(6):
        v = [i * 4 + k + 1 for k in range(4)]
        lines += ['f %d/1/%d %d/2/%d %d/3/%d' % (v[0], i + 1, v[1], i + 1, v[2], i + 1), 'f %d/1/%d %d/3/%d %d/4/%d' % (v[0], i + 1, v[2], i + 1, v[3], i + 1)]
    with open(os.path.join(ASSETS, 'models/obj/station_entrance.obj'), 'w', newline='\n') as file:
        file.write('\n'.join(lines) + '\n')


node_icon().save(item('universal_node'), optimize=True)
bridge_icon().save(item('bridge_creator'), optimize=True)
outline(bridge_icon(), (0xa6, 0xff, 0x9e)).save(item('bridge_creator_selected'), optimize=True)
entrance().save(item('station_entrance'), optimize=True)
entrance().save(block('station_entrance'), optimize=True)
tint('universal_node_metal', PALE, WHITE)
tint('universal_node_wood', (0xe6, 0xa3, 0xbd), PALE)
Image.new('RGB', (16, 16), PINK).save(block('universal_node_connected'), optimize=True)
cube()
