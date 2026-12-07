#!/usr/bin/env python3
"""
Procedural pixel-art texture generator for Shuko Boss items, projectiles, and mob effect icons.

(Note: Shuko's entity texture `textures/entity/shuko.png`, geometry `geo/entity/shuko.geo.json`, and
animations `animations/entity/shuko.animation.json` are converted directly from the Yes Steve Model
`wine_fox` pack via `tools/ysm2geckolib/convert.py`.)

Produces:
  textures/entity/foxfire.png           16x16 (foxfire projectile billboard)
  textures/item/fox_sacred_sake.png     16x16 (summon item)
  textures/item/special_inari_sushi.png 16x16 (boss drop / food)
  textures/mob_effect/shuko_curse.png   18x18 (purple miasma)
  textures/mob_effect/severe_burn.png   18x18 (blue/orange flame)
  textures/mob_effect/inari_blessing.png 18x18 (golden fox blessing)
"""
import os
import random

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "shuko_boss", "textures")
random.seed(1206)

T = (0, 0, 0, 0)
RED = (200, 28, 40, 255)
GOLD = (255, 200, 60, 255)
DARK = (40, 24, 30, 255)


def px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), c)


def radial(size, cx, cy, stops):
    img = Image.new("RGBA", (size, size), T)
    for x in range(size):
        for y in range(size):
            r = ((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2) ** 0.5
            col = T
            for rad, c in stops:
                if r <= rad:
                    col = c
                    break
            img.putpixel((x, y), col)
    return img


def flame_shape(img, ox, oy, w, h, outer, mid, inner):
    cx = ox + w / 2
    for y in range(h):
        t = y / (h - 1)
        half = (w / 2) * (t ** 0.7) * (1.0 if t < 0.8 else (1 - (t - 0.8) * 2.0))
        for x in range(w):
            dx = abs(ox + x + 0.5 - cx)
            if dx <= half:
                rel = dx / max(half, 0.01)
                c = inner if rel < 0.35 and t > 0.35 else mid if rel < 0.7 else outer
                px(img, ox + x, oy + y, c)


def foxfire_texture():
    return radial(16, 8, 8, [
        (2.0, (255, 255, 255, 255)),
        (3.5, (190, 240, 255, 255)),
        (5.2, (90, 170, 255, 230)),
        (7.0, (60, 90, 255, 150)),
        (8.0, (120, 60, 255, 70)),
    ])


def sake_item():
    img = Image.new("RGBA", (16, 16), T)
    body = (245, 242, 232, 255)
    shade = (205, 200, 190, 255)
    rows = {2: (7, 9), 3: (7, 9), 4: (6, 10), 5: (6, 10), 6: (5, 11), 7: (4, 12), 8: (3, 13),
            9: (3, 13), 10: (3, 13), 11: (3, 13), 12: (4, 12), 13: (5, 11)}
    for y, (a, b) in rows.items():
        for x in range(a, b):
            px(img, x, y, shade if x >= b - 2 else body)
        px(img, a - 1, y, DARK); px(img, b, y, DARK)
    for x in range(6, 10):
        px(img, x, 1, RED)
    for x in range(5, 11):
        px(img, x, 14, DARK)
        px(img, x, 5, RED)
    px(img, 4, 6, RED); px(img, 3, 7, GOLD)
    px(img, 6, 9, RED); px(img, 9, 9, RED)
    for x in range(6, 10):
        px(img, x, 10, (230, 60, 60, 255))
    px(img, 7, 11, RED); px(img, 8, 11, RED)
    return img


def inari_item():
    img = Image.new("RGBA", (16, 16), T)
    tofu = (214, 150, 66, 255)
    tofu_sh = (170, 104, 40, 255)
    tofu_hi = (240, 190, 110, 255)
    rice = (250, 250, 245, 255)
    rows = {4: (5, 11), 5: (3, 13), 6: (2, 14), 7: (2, 14), 8: (2, 14), 9: (2, 14), 10: (2, 14), 11: (3, 13), 12: (4, 12)}
    for y, (a, b) in rows.items():
        for x in range(a, b):
            c = tofu_hi if (x + y) % 5 == 0 else tofu
            if y >= 11 or x == b - 1:
                c = tofu_sh
            px(img, x, y, c)
        px(img, a - 1, y, (90, 50, 20, 255)); px(img, b, y, (90, 50, 20, 255))
    for x in range(4, 12):
        px(img, x, 4, rice)
        if 5 <= x <= 10:
            px(img, x, 3, rice)
    px(img, 7, 2, rice); px(img, 8, 2, rice)
    px(img, 6, 3, (255, 220, 120, 255))
    px(img, 12, 2, GOLD); px(img, 13, 1, (255, 255, 200, 255)); px(img, 2, 3, GOLD)
    px(img, 9, 3, (60, 120, 60, 255))
    return img


def curse_icon():
    img = Image.new("RGBA", (18, 18), T)
    flame_shape(img, 2, 1, 14, 16, (90, 20, 140, 255), (160, 60, 220, 255), (230, 180, 255, 255))
    for (x, y) in ((6, 10), (11, 10)):
        px(img, x, y, (255, 40, 120, 255)); px(img, x + 1, y, (255, 40, 120, 255))
    for x in range(7, 12):
        px(img, x, 13, (60, 0, 90, 255))
    return img


def burn_icon():
    img = Image.new("RGBA", (18, 18), T)
    flame_shape(img, 1, 1, 16, 16, (220, 60, 10, 255), (255, 150, 30, 255), (255, 240, 160, 255))
    flame_shape(img, 6, 6, 7, 11, (40, 110, 255, 255), (120, 200, 255, 255), (230, 250, 255, 255))
    return img


def blessing_icon():
    img = Image.new("RGBA", (18, 18), T)
    gold = (255, 205, 70, 255)
    gold_sh = (210, 150, 30, 255)
    for y in range(2, 7):
        for x in range(3 + (y - 2) // 2, 6):
            px(img, x, y, gold)
        for x in range(12, 15 - (y - 2) // 2):
            px(img, x, y, gold)
    for y in range(6, 15):
        w = 7 - max(0, y - 10)
        for x in range(9 - w, 9 + w):
            px(img, x, y, gold_sh if y > 12 else gold)
    for (x, y) in ((6, 9), (11, 9)):
        px(img, x, y, RED); px(img, x + 1, y, RED)
    px(img, 8, 13, DARK); px(img, 9, 13, DARK)
    px(img, 1, 1, (255, 255, 220, 255)); px(img, 16, 3, (255, 255, 220, 255)); px(img, 15, 15, (255, 255, 220, 255))
    return img


def save(img, rel):
    path = os.path.join(ASSETS, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print("  wrote", os.path.relpath(path, ROOT))


def main():
    save(foxfire_texture(), "entity/foxfire.png")
    save(sake_item(), "item/fox_sacred_sake.png")
    save(inari_item(), "item/special_inari_sushi.png")
    save(curse_icon(), "mob_effect/shuko_curse.png")
    save(burn_icon(), "mob_effect/severe_burn.png")
    save(blessing_icon(), "mob_effect/inari_blessing.png")


if __name__ == "__main__":
    main()
