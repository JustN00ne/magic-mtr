"""Makes the faces of the Dutch bus and tram stop sign (NL Bus Stop Sign) and its item icons.

    python -I tools/convert_bus_stop.py <repo root> <Nederlands_verkeersbord_L3.svg> <Chrome executable> <empty work folder>

The drawing is the Dutch road sign L3 ("bus and tram stop"). Its example texts are left out, because the game writes the
real ones (RenderNlDeco), and it is drawn with the bus, the tram, both or neither, with and without the red box for the
stop's code. Run it after tools/convert_dutch.py, whose teal bus sign texture becomes the grey of the drawing here.

The drawing inside its grey edge (EDGE) is stretched over the board of nl_bus_sign.obj.
"""
import os
import re
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT, SVG, CHROME, WORK = sys.argv[1:5]
ASSETS = os.path.join(ROOT, 'common/src/main/resources/assets/jme')
WIDTH, HEIGHT = 250, 300
EDGE = 8
SCALE = 4
SIZE = (512, 640)
# The board of nl_bus_sign.obj: half its width, its bottom and top, and how far in front of its middle the face is.
BOARD = (0.25, 2.53125, 3.15625, 0.008)
GREY = (0x8f, 0x96, 0x95)
TEXTS = ('zwart_getal_6', 'zwart_getal_28', 'zwart_getal_54', 'zwarte_tekst_Dorpstraat', 'witte_tekst_5331',
         'zwarte_tekst_onder_getal_6', 'zwarte_tekst_onder_getal_28', 'zwarte_tekst_onder_getal_54')
BUS = ('witte_achtergrond_voor_bus', 'zwarte_autobus')
TRAM = ('witte_achtergrond_voor_tram', 'zwarte_tram')
CODE = ('rode_achtergrond_voor_getal_5331',)
# One pictogram stands in the middle of the header.
MIDDLE = {'bus': 57.2, 'tram': -57.2}


def draw(source, name, symbols, code):
    for part in TEXTS + (() if 'bus' in symbols else BUS) + (() if 'tram' in symbols else TRAM) + (() if code else CODE):
        source, count = re.subn(r'<path[^>]*?id="%s"[^>]*?/>' % part, '', source, flags=re.S)
        assert count == 1, part
    if len(symbols) == 1:
        for part in BUS if 'bus' in symbols else TRAM:
            source, count = re.subn(r'(<path)([^>]*?id="%s")' % part, r'\1 transform="translate(%s 0)"\2' % MIDDLE[symbols[0]], source, flags=re.S)
            assert count == 1, part
    # The grey of the edge also in the rounded corners.
    page = os.path.join(WORK, name + '.html')
    picture = os.path.join(WORK, name + '.png')
    source = source[source.index('<svg'):].replace('width="250" height="300"', 'width="%d" height="%d"' % (WIDTH * SCALE, HEIGHT * SCALE), 1)
    with open(page, 'w', encoding='utf-8') as file:
        file.write('<body style="margin:0;background:rgb%s">%s</body>' % (str(GREY), source))
    subprocess.run([CHROME, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--user-data-dir=' + os.path.join(WORK, 'profile'),
                    '--window-size=%d,%d' % (WIDTH * SCALE, HEIGHT * SCALE + 200), '--screenshot=' + picture, 'file:///' + page.replace('\\', '/')],
                   check=True, timeout=60, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    image = Image.open(picture).convert('RGB').crop((EDGE * SCALE, EDGE * SCALE, (WIDTH - EDGE) * SCALE, (HEIGHT - EDGE) * SCALE)).resize(SIZE, Image.LANCZOS)
    image.quantize(64).save(os.path.join(ASSETS, 'textures/block', 'nl_bus_stop_%s.png' % name), optimize=True)
    return image


def board():
    half, bottom, top, face = BOARD
    lines = ['# Face of the Dutch bus and tram stop sign, made by tools/convert_bus_stop.py', 'mtllib signal.mtl']
    for side in (-1, 1):
        # Seen from -z the left is +x, seen from +z it is -x.
        for x, y in ((-side, top), (-side, bottom), (side, bottom), (side, top)):
            lines.append('v %g %g %g' % (x * half, y, side * face))
    lines += ['vt 0 0', 'vt 0 1', 'vt 1 1', 'vt 1 0', 'vn 0 0 -1', 'vn 0 0 1', 'o board', 'usemtl signal']
    lines += ['f 1/1/1 2/2/1 3/3/1', 'f 1/1/1 3/3/1 4/4/1', 'f 5/1/2 6/2/2 7/3/2', 'f 5/1/2 7/3/2 8/4/2']
    with open(os.path.join(ASSETS, 'models/obj/nl_bus_stop_board.obj'), 'w', newline='\n') as file:
        file.write('\n'.join(lines) + '\n')


def icon(face, info):
    scale = 8
    image = Image.new('RGBA', (64 * scale, 64 * scale))
    pen = ImageDraw.Draw(image)

    def box(x1, y1, x2, y2, radius, colour):
        pen.rounded_rectangle((x1 * scale, y1 * scale, x2 * scale, y2 * scale), radius * scale, fill=colour)
    box(30, 38, 34, 64, 0, (0x6f, 0x75, 0x75, 255))
    box(15, 0, 49, 42, 4, GREY + (255,))
    image.paste(face.resize((30 * scale, 38 * scale), Image.LANCZOS), (17 * scale, 2 * scale))
    if info == '_front':
        box(24, 46, 40, 61, 1, GREY + (255,))
        box(25.5, 47.5, 38.5, 59.5, 0, (0xf7, 0xfb, 0xf5, 255))
    elif info == '_side':
        box(34, 46, 38, 61, 1, (0x9f, 0xa6, 0xa5, 255))
    image.resize((64, 64), Image.LANCZOS).save(os.path.join(ASSETS, 'textures/item', 'nl_bus_sign%s.png' % info), optimize=True)


with open(SVG, encoding='utf-8') as svg:
    original = svg.read()
faces = {}
for symbol_name, shown in (('none', ()), ('bus', ('bus',)), ('tram', ('tram',)), ('both', ('bus', 'tram'))):
    faces[symbol_name] = draw(original, symbol_name, shown, False)
    draw(original, symbol_name + '_code', shown, True)
board()
sign = os.path.join(ASSETS, 'textures/block/nl_bus_sign.png')
pixels = np.array(Image.open(sign).convert('RGBA'))
teal = (pixels[..., 0] < 40) & (pixels[..., 3] > 0)
pixels[teal, :3] = GREY
Image.fromarray(pixels).save(sign, optimize=True)
for info_sign in ('', '_front', '_side'):
    icon(faces['bus'], info_sign)
