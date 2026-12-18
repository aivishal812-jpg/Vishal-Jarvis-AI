#!/usr/bin/env python3
"""Generate legacy launcher PNGs from the VJ logo (variant 8).

The adaptive icon is a vector (res/drawable/ic_launcher_foreground.xml);
these PNGs cover legacy mipmap densities and the old drawable logos so no
surface still shows the previous icon. Run in CI before the APK build.
"""
import math
import os

from PIL import Image, ImageDraw

BG = (25, 25, 25)
TEAL = (16, 42, 40)
AMBER = (255, 190, 110)
WHITE = (245, 242, 235)
ROOT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")


def draw_logo(size, round_mask=False):
    scale = 4
    s = size * scale
    im = Image.new("RGBA", (s, s), BG + (255,))
    d = ImageDraw.Draw(im)
    inset = s * 0.168
    d.rounded_rectangle(
        [inset, inset, s - inset, s - inset],
        radius=s * 0.156,
        fill=TEAL,
        outline=AMBER,
        width=max(2, int(s * 0.02)),
    )
    cx = cy = s / 2
    for i in range(7):
        h = (50 + 140 * math.exp(-((i - 3) ** 2) / 4.0)) / 340.0 * s * 0.56
        x = cx + (i - 3) * s * 0.085
        w = s * 0.048
        d.rounded_rectangle(
            [x - w / 2, cy - h / 2, x + w / 2, cy + h / 2], radius=w / 2, fill=WHITE
        )
    im = im.resize((size, size), Image.LANCZOS)
    if round_mask:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size, size], fill=255)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(im, (0, 0), mask)
        im = out
    return im


def main():
    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, size in densities.items():
        path = os.path.join(ROOT, folder)
        os.makedirs(path, exist_ok=True)
        draw_logo(size).save(os.path.join(path, "ic_launcher.png"))
        draw_logo(size, round_mask=True).save(os.path.join(path, "ic_launcher_round.png"))
    draw_logo(512).save(os.path.join(ROOT, "drawable", "jarvis_launcher_logo.png"))
    xxx = os.path.join(ROOT, "drawable-xxxhdpi")
    os.makedirs(xxx, exist_ok=True)
    draw_logo(192).save(os.path.join(xxx, "vishal_jarvis_icon.png"))
    print("launcher icons generated")


if __name__ == "__main__":
    main()
