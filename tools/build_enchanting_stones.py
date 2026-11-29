"""
The enchanting stones (registry.ModStones, client.EnchantingStones), 16x16 pixel art, each twice: as it lies in the
inventory (solid) and as it is held in the hand (see-through: the body clear, the outline and the glints solid):
  textures/item/enchanting_stone.png (_held)         a rough violet stone, rounded, lit from the top left, a magenta rune
                                                     glowing in it
  textures/item/clear_enchanting_stone.png (_held)   a cut crystal, clear as water with a hint of ice blue: an octagon,
                                                     its table on top, the facets round it each catching the light
                                                     its own way
  textures/item/astral_enchanting_stone.png (_held)  the best: a long cut gem of the night sky - deep indigo, stars
                                                     in it, a gold rim

  python tools/build_enchanting_stones.py   (from the common folder, as the other tools)
"""
import math

from PIL import Image

A = "src/main/resources/assets/divinis/textures/item/"
N = 16
LIGHT = (-0.6, -0.75)  # where the light comes from (top left)


def save(name, px, alpha_body):
    """the stone solid, and held: its body see-through at alpha_body, the outline and the glints solid"""
    for held in (False, True):
        img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        for (x, y), (c, kind) in px.items():
            a = 255
            if held and kind == "body":
                a = alpha_body
            elif held and kind == "edge":
                a = 235
            img.putpixel((x, y), c + (a,))
        img.save(A + name + ("_held" if held else "") + ".png")


def outline(inside):
    """the pixels inside that touch the outside"""
    return {(x, y) for (x, y) in inside
            if any((x + dx, y + dy) not in inside for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


def enchanting_stone():
    cx, cy, rx, ry = 7.5, 8.2, 6.1, 6.6
    inside = {(x, y) for x in range(N) for y in range(N)
              if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1}
    tones = [(54, 22, 84), (88, 40, 132), (122, 64, 176), (160, 102, 214), (204, 160, 240)]
    edge = outline(inside)
    px = {}
    for (x, y) in inside:
        if (x, y) in edge:
            px[(x, y)] = ((38, 14, 60), "edge")
            continue
        nx, ny = (x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry
        lit = (nx * LIGHT[0] + ny * LIGHT[1]) * 0.9 + 0.35 * (1 - nx * nx - ny * ny)
        # a little roughness: a few pixels a tone up or down
        lit += 0.18 * (((x * 7 + y * 13) % 5) - 2) / 2
        k = max(0, min(len(tones) - 1, int((lit + 0.6) / 1.5 * len(tones))))
        px[(x, y)] = (tones[k], "body")
    # the rune: a small glowing mark in the middle
    for p in ((7, 6), (7, 7), (7, 8), (7, 9), (6, 8), (8, 7), (6, 10), (8, 10)):
        px[p] = ((255, 120, 236), "glint")
    for p in ((4, 4), (5, 4), (4, 5)):
        px[p] = ((246, 232, 255), "glint")
    save("enchanting_stone", px, 170)


def octagon(cx, cy, r, x, y):
    dx, dy = abs(x + 0.5 - cx), abs(y + 0.5 - cy)
    return dx <= r and dy <= r and dx + dy <= r * 1.42


def clear_enchanting_stone():
    cx, cy = 8.0, 8.0
    inside = {(x, y) for x in range(N) for y in range(N) if octagon(cx, cy, 6.6, x, y)}
    table = {(x, y) for x in range(N) for y in range(N) if octagon(cx, cy, 3.1, x, y)}
    edge = outline(inside)
    px = {}
    for (x, y) in inside:
        if (x, y) in edge:
            px[(x, y)] = ((92, 128, 150), "edge")
            continue
        if (x, y) in table:
            c = (226, 244, 252) if (x + y) % 7 else (250, 254, 255)
            px[(x, y)] = (c, "body")
            continue
        # the facets round the table, each lit by its angle to the light
        ang = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        facet = round(ang / (math.pi / 4)) * (math.pi / 4)
        lit = math.cos(facet) * LIGHT[0] + math.sin(facet) * LIGHT[1]
        tones = [(120, 170, 196), (160, 206, 226), (196, 230, 244), (236, 250, 255)]
        k = max(0, min(3, int((lit + 1) / 2 * 4)))
        px[(x, y)] = (tones[k], "body")
    for p in ((5, 5), (6, 4), (6, 5), (11, 10)):
        px[p] = ((255, 255, 255), "glint")
    save("clear_enchanting_stone", px, 110)


def astral_enchanting_stone():
    cx, cy = 7.5, 8.0
    # a long cut gem, pointed top and bottom
    inside = {(x, y) for x in range(N) for y in range(N)
              if abs(x + 0.5 - cx) / 5.6 + abs(y + 0.5 - cy) / 7.6 <= 1 and abs(x + 0.5 - cx) <= 4.8}
    edge = outline(inside)
    px = {}
    for (x, y) in inside:
        if (x, y) in edge:
            px[(x, y)] = ((214, 160, 52) if y < cy else (168, 112, 30), "edge")
            continue
        nx, ny = (x + 0.5 - cx) / 5.6, (y + 0.5 - cy) / 7.6
        side = 1 if x + 0.5 < cx else 0  # the left half catches the light
        top = 1 if y + 0.5 < cy else 0
        tones = [(16, 14, 48), (26, 24, 78), (40, 36, 112), (62, 52, 150)]
        k = min(3, side + top + (1 if abs(nx) + abs(ny) < 0.35 else 0))
        px[(x, y)] = (tones[k], "body")
    # the stars in it, and a glint
    for p, c in (((6, 5), (255, 246, 200)), ((9, 8), (255, 255, 255)), ((6, 10), (200, 210, 255)),
                 ((8, 12), (255, 236, 170)), ((9, 4), (220, 226, 255)), ((5, 8), (255, 255, 255))):
        if p in px and p not in edge:
            px[p] = (c, "glint")
    for p in ((5, 6), (6, 3)):
        if p in px and p not in edge:
            px[p] = ((255, 255, 255), "glint")
    save("astral_enchanting_stone", px, 165)


def main():
    enchanting_stone()
    clear_enchanting_stone()
    astral_enchanting_stone()


if __name__ == "__main__":
    main()
