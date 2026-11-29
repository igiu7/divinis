"""
The flame wings (client.WingsLayer): each wing painted as one picture, smooth, as with a soft brush (needs Pillow).
The picture is stretched over the wing's mesh (client.WingRig): its left edge at the root, its right edge at the tip,
its top along the bones (the wing's upper edge), its bottom at the ends of the rays.
  textures/effect/flame_wing.png       1024x1024: the wing woven of flames - waves running across it from the root out,
                                       close together and over each other (no gaps), each waving up and down, crossing
                                       its neighbours (lying over some of them, under others), drawn out to a point at its
                                       end and curling up there like a flame. Drawn flat: each wave one flame colour
                                       (white, yellow, light, plain or dark orange, red-orange, deep red, and greys
                                       from light to charcoal - scattered, no two next to each other alike) with a thin darker line along its edges. Every wave
                                       starts at the root, by the body, and runs out to the tip (the mesh lays them
                                       along the shape of a bird's wing). Cut out (drawn full bright)
  textures/effect/flame_wing_glow.png  2048x512: what glows on it, as light (premultiplied: black is nothing), in 4
                                       frames of 512x512 side by side (a loop, the renderer fades between them): a soft
                                       haze of fire round the wing (only faint over it), and each wave glowing faintly in its own
                                       colour, pulses running along it from the root out (hidden where another lies
                                       over it)
  textures/effect/flame_feather_fall.png  32x64: a small wave of flame come loose, falling off the wings (cut out,
                                       drawn full bright)

  python tools/build_wing_fx.py   (from the common folder, as the other tools)
"""
import math
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter

A = "src/main/resources/assets/divinis/"
S = 2048          # the wing painted this big, then brought down to 1024 (smooth edges)
G = 1024          # the glow painted this big, then brought down to 512
FRAMES = 4
WAVES = 40

# the waves' colours, scattered over the wing: fire (white, pale yellow, yellow, light orange, orange, dark orange,
# red-orange, deep red) and ash and smoke (light grey, grey, dark grey, charcoal)
COLOURS = [(255, 248, 228), (255, 230, 140), (255, 204, 70), (255, 176, 72), (255, 140, 34), (232, 100, 24), (214, 68, 24),
           (170, 40, 22), (196, 192, 188), (140, 136, 134), (88, 84, 84), (48, 44, 46)]
UNDER = (232, 96, 24)  # under all the waves (nothing ever shows through)


def darker(c, k=0.62):
    return tuple(int(x * k) for x in c)


def smooth(x):
    x = max(0.0, min(1.0, x))
    return x * x * (3 - 2 * x)


class Wave:
    """one wave of flame across the picture (0..1): where it runs, how it sways, how thick, its colour"""

    def __init__(self, i, rnd):
        k = i / (WAVES - 1)  # 0 at the top of the wing .. 1 at the bottom
        self.y0 = 0.04 + 0.86 * k + rnd.uniform(-0.008, 0.008)
        self.amp = 0.012 + 0.014 * rnd.random()
        self.freq = rnd.uniform(1.0, 2.0)
        self.phase = rnd.random()
        self.weave = rnd.random()
        self.thick = (0.052 - 0.012 * k) * rnd.uniform(0.85, 1.15)
        # every wave starts at the root, by the body (the mesh gathers them all in there)
        self.u0 = rnd.uniform(0.0, 0.015)
        # all run out to the tip, a few ending a little sooner (the mesh gives the wing its shape)
        self.u1 = min(1.0, 1.0 - 0.05 * k + rnd.uniform(-0.04, 0.02))
        self.curl = 0.06 + 0.06 * rnd.random() + 0.05 * (1 - k)  # how far its end curls up
        self.colour = None  # (picked in waves(): scattered, never the same as the wave next to it)
        self.seed = rnd.random() * 100
        self.order = rnd.random()  # where it lies among the others: over some neighbours, under others

    def centre(self, u):
        y = self.y0 + self.amp * math.sin(math.tau * (u * self.freq + self.phase))
        y -= self.curl * smooth((u - (self.u1 - 0.35)) / 0.35) ** 2  # the end curling up like a flame
        return u, y

    def thickness(self, u):
        start = min(1.0, max(0.0, u - self.u0) / 0.1) ** 0.6  # starting in a point at the root
        left = (self.u1 - u) / 0.22
        end = 1.0 if left >= 1 else max(0.0, left) ** 0.75  # drawn out to a point
        return self.thick * max(0.0, start) * end

    def depth(self, u):
        """how far up it lies at u among the waves round it: over its neighbours, then under them"""
        return math.sin(math.tau * (u * 2.0 + self.weave))

    def edges(self, ua, ub, scale, k=1.0, n=10):
        top, bottom = [], []
        for i in range(n + 1):
            u = ua + (ub - ua) * i / n
            x, y = self.centre(u)
            x2, y2 = self.centre(min(1.0, u + 0.004))
            x1, y1 = self.centre(max(0.0, u - 0.004))
            tx, ty = x2 - x1, y2 - y1
            ln = math.hypot(tx, ty) or 1
            nx, ny = -ty / ln, tx / ln  # across the wave
            h = self.thickness(u) * 0.5 * k
            top.append(((x - nx * h) * scale, (y - ny * h) * scale))
            bottom.append(((x + nx * h) * scale, (y + ny * h) * scale))
        return top, bottom

    def outline(self, ua, ub, scale, k=1.0, n=10):
        top, bottom = self.edges(ua, ub, scale, k, n)
        return top + bottom[::-1]


def waves():
    rnd = random.Random(21)
    every = [Wave(i, rnd) for i in range(WAVES)]
    pick = random.Random(8)
    for i, w in enumerate(every):
        near = {every[j].colour for j in (i - 1, i - 2) if j >= 0}
        w.colour = pick.choice([c for c in COLOURS if c not in near])
    return every


def stacked(every):
    """the waves in the order they are painted: mixed, so each lies over some of its neighbours and under others"""
    return sorted(every, key=lambda w: w.order)


def paint_body():
    every = waves()
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for w in every:  # under it all: one solid flame, so no gap ever shows
        d.polygon(w.outline(w.u0, w.u1, S, 1.4, 60), fill=UNDER + (255,))
    top = every[0]  # and up to the very top edge, along the bones
    d.polygon([(0, 0), (top.u1 * S, 0)] + [(x, y) for x, y in reversed(top.edges(top.u0, top.u1, S, 0, 60)[0])], fill=top.colour + (255,))
    line = max(3, S // 512)
    for w in stacked(every):
        d.polygon(w.outline(w.u0, w.u1, S, 1.0, 80), fill=w.colour + (255,))
        top, bottom = w.edges(w.u0, w.u1, S, 1.0, 80)
        d.line(top, fill=darker(w.colour) + (255,), width=line, joint="curve")
        d.line(bottom, fill=darker(w.colour) + (255,), width=line, joint="curve")
    img = img.resize((S // 2, S // 2), Image.LANCZOS)
    img.putalpha(img.getchannel("A").point(lambda a: 255 if a >= 128 else 0))
    return img


def paint_glow(frame):
    ph = frame / FRAMES
    every = waves()
    # a soft haze of fire round the whole wing
    haze = Image.new("L", (G, G))
    hd = ImageDraw.Draw(haze)
    for w in every:
        hd.polygon(w.outline(w.u0, w.u1, G, 1.8, 40), fill=255)
    wing = haze.copy()
    haze = haze.filter(ImageFilter.GaussianBlur(24))
    # round the wing, not over it (the waves keep their own colours, the greys stay grey)
    haze = ImageChops.multiply(haze, ImageChops.invert(wing.filter(ImageFilter.GaussianBlur(4))).point(lambda a: 40 + a * 0.85))
    img = Image.composite(Image.new("RGB", (G, G), (150, 50, 10)), Image.new("RGB", (G, G)), haze.point(lambda a: a * 0.6))
    # each wave glowing faintly in its own colour, pulses running along it (hidden where another lies over it)
    waves_light = Image.new("RGB", (G, G))
    d = ImageDraw.Draw(waves_light)
    for w in stacked(every):
        n = 64
        for p in range(n):
            ua = w.u0 + (w.u1 - w.u0) * p / n
            ub = w.u0 + (w.u1 - w.u0) * (p + 1) / n
            pulse = 0.04 + 0.16 * max(0.0, math.sin(math.tau * ((ua + ub) / 2 * 2.5 - ph) + w.seed)) ** 2
            d.polygon(w.outline(ua, ub + 0.004, G), fill=tuple(int(c * pulse) for c in w.colour))
    light = ImageChops.add(img, waves_light.filter(ImageFilter.GaussianBlur(5)))
    return light.resize((G // 2, G // 2), Image.LANCZOS)


def falling():
    """a small wave of flame come loose (cut out, drawn full bright)"""
    rnd = random.Random(4)
    w = Wave(10, rnd)
    w.y0, w.amp, w.freq, w.thick, w.u0, w.u1, w.curl, w.colour = 0.55, 0.1, 0.9, 0.22, 0.02, 0.98, 0.15, COLOURS[3]
    size = 256
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.polygon(w.outline(w.u0, w.u1, size, 1.0, 40), fill=w.colour + (255,))
    top, bottom = w.edges(w.u0, w.u1, size, 1.0, 40)
    d.line(top, fill=darker(w.colour) + (255,), width=6, joint="curve")
    d.line(bottom, fill=darker(w.colour) + (255,), width=6, joint="curve")
    img = img.rotate(90).resize((32, 64), Image.LANCZOS)  # standing up, as the renderer draws it
    img.putalpha(img.getchannel("A").point(lambda a: 255 if a >= 110 else 0))
    return img


def main():
    paint_body().save(A + "textures/effect/flame_wing.png")
    sheet = Image.new("RGB", (G // 2 * FRAMES, G // 2))
    for f in range(FRAMES):
        sheet.paste(paint_glow(f), (f * G // 2, 0))
    sheet.convert("RGBA").save(A + "textures/effect/flame_wing_glow.png")
    falling().save(A + "textures/effect/flame_feather_fall.png")


if __name__ == "__main__":
    main()
