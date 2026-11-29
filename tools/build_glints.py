"""
The enchanting glints by level (client.Glints, enchanting.Enchanting): Minecraft's own glint textures, recoloured -
blue (+6 and +7), gold (+8 and +9), red (+10) - for items and for entities (armour worn).
  textures/misc/glint_<colour>_item.png, glint_<colour>_entity.png

  python tools/build_glints.py <minecraft client jar>   (from the common folder, as the other tools; needs Pillow)
"""
import io
import sys
import zipfile

from PIL import Image

A = "src/main/resources/assets/divinis/textures/misc/"
COLOURS = {"blue": (70, 130, 255), "gold": (255, 196, 60), "red": (255, 52, 40)}


def main():
    jar = zipfile.ZipFile(sys.argv[1])
    for kind in ("item", "entity"):
        src = Image.open(io.BytesIO(jar.read(f"assets/minecraft/textures/misc/enchanted_glint_{kind}.png"))).convert("RGBA")
        for name, (r, g, b) in COLOURS.items():
            out = Image.new("RGBA", src.size)
            px, po = src.load(), out.load()
            for y in range(src.height):
                for x in range(src.width):
                    sr, sg, sb, sa = px[x, y]
                    lum = max(sr, sg, sb) / 255
                    po[x, y] = (int(r * lum), int(g * lum), int(b * lum), sa)
            out.save(A + f"glint_{name}_{kind}.png")


if __name__ == "__main__":
    main()
