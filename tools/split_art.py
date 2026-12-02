"""Split the original art into individual, runtime-ready WebP assets."""
from pathlib import Path
import argparse
from PIL import Image, ImageEnhance, ImageOps

parser = argparse.ArgumentParser()
parser.add_argument("ships", type=Path)
parser.add_argument("interface", type=Path)
parser.add_argument("environments", type=Path)
parser.add_argument("effects", type=Path, nargs="?")
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
output = root / "app/src/main/assets/art"
output.mkdir(parents=True, exist_ok=True)

def split(source, cols, rows):
    image = Image.open(source)
    for i in range(cols * rows):
        col, row = i % cols, i // cols
        yield image.crop((round(col * image.width / cols), round(row * image.height / rows),
                          round((col + 1) * image.width / cols), round((row + 1) * image.height / rows)))

def sprite(image, name, threshold=19):
    image = image.convert("RGBA")
    alpha = image.getchannel("A").point(lambda value: 0 if value < threshold else value)
    image.putalpha(alpha)
    box = alpha.getbbox()
    if box is None:
        raise ValueError(f"Empty sprite {name}")
    image = image.crop(box)
    image.thumbnail((650, 360))
    image.save(output / (name + ".webp"), quality=90, method=6)
    return image

names = [f"ship_{i}" for i in range(8)] + [f"enemy_{i}" for i in range(15)]
names += [f"boss_{i}" for i in range(5)] + ["asteroid", "pickup"]
for tile, name in zip(split(args.ships, 6, 5), names, strict=True):
    sprite(tile, name, 35)

for tile, name in zip(split(args.interface, 2, 3),
                      ["button", "pressed", "focused", "selected", "panel", "warning"], strict=True):
    sprite(tile, name)
    if name == "button":
        dark = ImageEnhance.Brightness(tile.convert("RGB")).enhance(.62)
        disabled = ImageOps.grayscale(dark).convert("RGBA")
        disabled.putalpha(tile.getchannel("A"))
        sprite(disabled, "disabled")
for i, tile in enumerate(split(args.environments, 3, 2)):
    tile.save(output / f"space_{i}.webp", quality=85, method=6)
if args.effects:
    names = [f"flame_{i}" for i in range(4)] + ["laser", "plasma"]
    names += [f"explosion_{i}" for i in range(4)] + ["missile", "shield"]
    for tile, name in zip(split(args.effects, 6, 2), names, strict=True):
        sprite(tile, name, 24)
