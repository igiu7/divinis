"""
Builds the Arcane Enchanting Table block in Blender: medieval fantasy, black stone with violet: a plinth of black
bricks with a violet band, a carved body with a violet rune on each side, four corner pillars crowned with glowing
violet crystals, a top slab with a violet magic circle, and an open book on a slanted rest. A block model (JSON
elements, one 64x64 texture); the crystals and the runes glow (NeoForge's emissive elements).

  blender -b --python tools/models/build_enchanting_table.py -- <out.blend> <texture.png>

then tools/models/export_item.py makes models/block/arcane_enchanting_table.json from the .blend. Scene layout: see
itemmodel.py. The model faces north (the book's reader stands to the north); the blockstate turns it.
"""
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from itemmodel import build, el  # noqa: E402
from mcmodel import Tex  # noqa: E402

BLACK = (26, 24, 30)
BLACK_D = (16, 15, 19)
BLACK_L = (42, 39, 50)
EDGE = (58, 54, 68)
VIOLET = (118, 46, 196)
VIOLET_D = (70, 24, 120)
VIOLET_L = (170, 104, 246)
GLOW = (214, 160, 255)
LEATHER = (58, 20, 78)
LEATHER_L = (86, 36, 112)
PAGE = (226, 216, 196)
PAGE_D = (190, 178, 156)

# texture regions in model UV units (0..16 over the 64 pixels: one unit is 4 pixels)
BRICKS = [0, 0, 8, 4]      # the plinth's sides: black bricks
TOP = [8, 0, 16, 8]        # the top slab, from above: the magic circle
PANEL = [0, 4, 8, 8]       # the body's sides: a carved panel, a rune
BAND = [0, 8, 8, 10]       # a black band with a violet line (the trims, the slab's sides)
PILLAR = [8, 8, 10, 16]    # the corner pillars
CRYSTAL = [10, 8, 12, 12]  # the crystals
COVER = [12, 8, 16, 10]    # the book's leather
PAGES = [12, 10, 16, 14]   # the open pages
DARK = [0, 10, 8, 16]      # plain black stone (tops and bottoms hardly seen)

DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
}


def box(name, frm, to, side, up=DARK, down=DARK, **kw):
    return el(name, frm, to, uv=side, faces={"up": up, "down": down}, **kw)


def pillar(name, x, z):
    return [box(name, [x, 2, z], [x + 2.5, 12.5, z + 2.5], PILLAR),
            el(name + "_crystal", [x + 0.5, 12.5, z + 0.5], [x + 2, 15, z + 2], "y", 45, [x + 1.25, 13, z + 1.25],
               uv=CRYSTAL, glow=12)]


ELEMENTS = [
    box("plinth", [0, 0, 0], [16, 2, 16], BRICKS),
    box("plinth_band", [0.5, 2, 0.5], [15.5, 3, 15.5], BAND),
    el("body", [2, 3, 2], [14, 10, 14], uv=PANEL, faces={"up": DARK, "down": DARK}, glow=4),
    box("slab", [1, 10, 1], [15, 12, 15], BAND, up=TOP),
    *pillar("pillar_nw", 0.25, 0.25),
    *pillar("pillar_ne", 13.25, 0.25),
    *pillar("pillar_sw", 0.25, 13.25),
    *pillar("pillar_se", 13.25, 13.25),
    box("rest", [6, 12, 7], [10, 13, 10], BAND),
    # the open book, slanted towards its reader (north)
    el("book", [3.5, 13, 5], [12.5, 13.75, 11], "x", -22.5, [8, 13, 8], uv=COVER, faces={"up": PAGES}),
]


def paint(tex):
    rnd = random.Random(11)

    def region(uv):
        return [int(n * 4) for n in uv]  # UV units -> pixels of the 64x64 texture

    def stone(x, y, base=BLACK, noise=0.08):
        n = rnd.random()
        tex.set(x, y, BLACK_D if n < 0.1 else BLACK_L if n > 0.92 else base, noise)

    # the plinth: black bricks, dark mortar, the odd lighter edge
    x0, y0, x1, y1 = region(BRICKS)
    for y in range(y0, y1):
        for x in range(x0, x1):
            row = (y - y0) // 4
            mortar = (y - y0) % 4 == 3 or (x - x0 + (4 if row % 2 else 0)) % 8 == 7
            if mortar:
                tex.set(x, y, BLACK_D, 0.04)
            elif (y - y0) % 4 == 0:
                tex.set(x, y, EDGE, 0.06)
            else:
                stone(x, y)

    # the magic circle on the top slab
    x0, y0, x1, y1 = region(TOP)
    cx, cy = (x0 + x1 - 1) / 2, (y0 + y1 - 1) / 2
    for y in range(y0, y1):
        for x in range(x0, x1):
            r = math.hypot(x - cx, y - cy)
            a = math.atan2(y - cy, x - cx)
            if x in (x0, x1 - 1) or y in (y0, y1 - 1):
                tex.set(x, y, EDGE, 0.04)
            elif 12.5 <= r < 14 or 7.5 <= r < 8.6:
                tex.set(x, y, VIOLET, 0.05)
            elif 8.6 <= r < 12.5 and abs(math.sin(a * 4)) < 0.12:
                tex.set(x, y, VIOLET_D, 0.05)  # spokes between the rings
            elif r < 2:
                tex.set(x, y, GLOW, 0.02)
            else:
                stone(x, y, BLACK)
    # a star in the inner ring
    for k in range(5):
        a0, a1 = math.tau * k / 5 - math.pi / 2, math.tau * (k + 2) / 5 - math.pi / 2
        for i in range(30):
            t = i / 29
            x = cx + 7.5 * ((1 - t) * math.cos(a0) + t * math.cos(a1))
            y = cy + 7.5 * ((1 - t) * math.sin(a0) + t * math.sin(a1))
            tex.set(int(round(x)), int(round(y)), VIOLET_L, 0.03)
    # small runes round the outer ring
    for k in range(8):
        a = math.tau * k / 8 + math.pi / 8
        rx, ry = int(round(cx + 10.5 * math.cos(a))), int(round(cy + 10.5 * math.sin(a)))
        for dx, dy in ((0, -1), (0, 0), (0, 1), (-1, 0) if k % 2 else (1, 1)):
            tex.set(rx + dx, ry + dy, VIOLET_L, 0.03)

    # the body's carved panel, a rune in the middle
    x0, y0, x1, y1 = region(PANEL)
    for y in range(y0, y1):
        for x in range(x0, x1):
            ix, iy = x - x0, y - y0
            if ix < 2 or ix >= 30 or iy < 2 or iy >= 14:
                tex.set(x, y, EDGE if (ix in (0, 31) or iy in (0, 15)) else BLACK_L, 0.06)
            elif ix in (2, 29) or iy in (2, 13):
                tex.set(x, y, BLACK_D, 0.03)  # the panel's carved edge
            else:
                stone(x, y, BLACK)
    rune = ["..#..", ".###.", "#.#.#", "..#..", ".#.#.", "#...#", "..#.."]
    for ry, line in enumerate(rune):
        for rx, ch in enumerate(line):
            if ch == "#":
                tex.set(x0 + 14 + rx, y0 + 4 + ry, GLOW, 0.02)
    for sx in (5, 26):  # violet studs
        for sy in (5, 10):
            tex.set(x0 + sx, y0 + sy, VIOLET_L, 0.03)
            tex.set(x0 + sx + 1, y0 + sy, VIOLET, 0.03)

    # bands: black, a violet line along the middle
    x0, y0, x1, y1 = region(BAND)
    for y in range(y0, y1):
        for x in range(x0, x1):
            iy = y - y0
            if iy in (3, 4):
                tex.set(x, y, VIOLET if iy == 3 else VIOLET_D, 0.05)
            elif iy == 0:
                tex.set(x, y, EDGE, 0.05)
            else:
                stone(x, y)

    # pillars: banded black stone, a violet inlay up the middle
    x0, y0, x1, y1 = region(PILLAR)
    for y in range(y0, y1):
        for x in range(x0, x1):
            ix, iy = x - x0, y - y0
            if ix in (3, 4) and 4 <= iy < 28:
                tex.set(x, y, VIOLET if ix == 3 else VIOLET_D, 0.05)
            elif iy % 8 == 0:
                tex.set(x, y, EDGE, 0.05)
            elif ix in (0, 7):
                tex.set(x, y, BLACK_D, 0.04)
            else:
                stone(x, y)

    # crystals: light at the top, deep below
    x0, y0, x1, y1 = region(CRYSTAL)
    for y in range(y0, y1):
        up = (y1 - y) / (y1 - y0)
        for x in range(x0, x1):
            c = GLOW if up > 0.8 else VIOLET_L if up > 0.45 else VIOLET
            if x == x1 - 1:
                c = VIOLET_D
            tex.set(x, y, c, 0.05)

    # the book: violet-black leather, a lighter edge; the open pages with violet writing
    x0, y0, x1, y1 = region(COVER)
    for y in range(y0, y1):
        for x in range(x0, x1):
            tex.set(x, y, LEATHER_L if y in (y0, y1 - 1) else LEATHER, 0.06)
    x0, y0, x1, y1 = region(PAGES)
    mid = (x0 + x1) // 2
    for y in range(y0, y1):
        for x in range(x0, x1):
            if x in (x0, x1 - 1) or y in (y0, y1 - 1):
                tex.set(x, y, LEATHER, 0.05)
            elif x in (mid - 1, mid):
                tex.set(x, y, PAGE_D, 0.03)  # the spine's fold
            elif (y - y0) % 3 == 1 and x not in (x0 + 1, mid - 2, mid + 1, x1 - 2) and rnd.random() < 0.8:
                tex.set(x, y, VIOLET_D, 0.05)  # lines of writing
            else:
                tex.set(x, y, PAGE, 0.03)

    # plain black stone
    x0, y0, x1, y1 = region(DARK)
    for y in range(y0, y1):
        for x in range(x0, x1):
            stone(x, y)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    blend_path, tex_path = argv[0], argv[1]
    tex = Tex(64, 64)
    paint(tex)
    tex.save(tex_path)
    build(ELEMENTS, tex_path, "divinis:block/arcane_enchanting_table", blend_path, DISPLAY)
    print("saved", blend_path, tex_path)


main()
