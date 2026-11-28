#!/usr/bin/env python3
"""Generates the extra decorative particle sprites (white + alpha, tinted in game).

    python3 tools/gen_particles.py        (run from win-visuals/)
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources",
                   "assets", "winvisuals", "textures", "particle")
S = 64
SS = 4  # supersampling


def canvas():
    return Image.new("L", (S * SS, S * SS), 0)


def soft(mask, radius):
    return mask.filter(ImageFilter.GaussianBlur(radius * SS))


def finish(mask, name, glow=2.2):
    """mask: 'L' canvas at SS scale. Adds a soft halo so the sprite reads as light, then saves RGBA."""
    core = mask.resize((S, S), Image.LANCZOS)
    halo = soft(mask, glow).resize((S, S), Image.LANCZOS).point(lambda v: int(v * 0.55))
    alpha = ImageChops.lighter(core, halo)
    img = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    img.putalpha(alpha)
    img.save(os.path.join(OUT, name + ".png"))
    print("wrote", name)


def heart():
    m = canvas()
    d = ImageDraw.Draw(m)
    cx, cy = S * SS / 2, S * SS / 2 + 2 * SS
    pts = []
    for i in range(361):
        t = math.radians(i)
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        k = 1.35 * SS
        pts.append((cx + x * k, cy - y * k))
    d.polygon(pts, fill=255)
    finish(m, "heart")


def crystal():
    m = canvas()
    d = ImageDraw.Draw(m)
    c = S * SS / 2
    w, h = 15 * SS, 27 * SS
    pts = [(c, c - h), (c + w, c - h * 0.15), (c, c + h), (c - w, c - h * 0.15)]
    d.polygon(pts, fill=255)
    # facet lines: darker lines give the "cut" look after tinting
    line = Image.new("L", m.size, 0)
    ld = ImageDraw.Draw(line)
    ld.line([(c, c - h), (c, c + h)], fill=110, width=2 * SS)
    ld.line([(c - w, c - h * 0.15), (c + w, c - h * 0.15)], fill=110, width=2 * SS)
    m = ImageChops.subtract(m, line)
    finish(m, "crystal", glow=2.0)


def snowflake():
    m = canvas()
    d = ImageDraw.Draw(m)
    c = S * SS / 2
    r = 27 * SS
    for i in range(6):
        a = math.radians(60 * i)
        ex, ey = c + math.cos(a) * r, c + math.sin(a) * r
        d.line([(c, c), (ex, ey)], fill=255, width=int(2.6 * SS))
        for f in (0.45, 0.7):
            bx, by = c + math.cos(a) * r * f, c + math.sin(a) * r * f
            for s in (-1, 1):
                b = a + s * math.radians(50)
                d.line([(bx, by), (bx + math.cos(b) * r * 0.26, by + math.sin(b) * r * 0.26)], fill=255, width=int(2.2 * SS))
    d.ellipse([c - 3 * SS, c - 3 * SS, c + 3 * SS, c + 3 * SS], fill=255)
    finish(m, "snowflake", glow=1.6)


def bolt():
    m = canvas()
    d = ImageDraw.Draw(m)
    k = SS
    pts = [(36, 3), (17, 34), (30, 34), (24, 61), (47, 26), (33, 26), (42, 3)]
    d.polygon([(x * k, y * k) for x, y in pts], fill=255)
    finish(m, "bolt", glow=2.4)


def flame():
    m = canvas()
    c = S * SS / 2
    arr = np.zeros((S * SS, S * SS), np.float32)
    yy, xx = np.mgrid[0:S * SS, 0:S * SS].astype(np.float32)
    nx = (xx - c) / (S * SS / 2)
    ny = (yy - S * SS * 0.58) / (S * SS / 2)
    # teardrop: width shrinks towards the top, round at the bottom
    top = np.clip(1.0 - (-ny) / 0.95, 0, 1)            # 1 at the middle, 0 at the tip
    width = np.where(ny < 0, 0.50 * top ** 0.9, 0.50 * np.sqrt(np.clip(1 - (ny / 0.42) ** 2, 0, 1)))
    inside = np.abs(nx - 0.06 * np.sin(ny * 6)) < width
    inside &= (ny > -0.95) & (ny < 0.42)
    arr[inside] = 255
    m = Image.fromarray(arr.astype(np.uint8), "L")
    m = soft(m, 0.8)
    finish(m, "flame", glow=2.6)


def smoke():
    rng = random.Random(7)
    img = Image.new("L", (S, S), 0)
    arr = np.zeros((S, S), np.float32)
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    for _ in range(9):
        cx = S / 2 + rng.uniform(-9, 9)
        cy = S / 2 + rng.uniform(-9, 9)
        r = rng.uniform(9, 15)
        arr = arr + 0.55 * np.exp(-(((xx - cx) ** 2 + (yy - cy) ** 2) / (2 * (r * 0.70) ** 2)))
    arr = 1.0 - np.exp(-arr * 1.6)
    edge = np.clip(1.0 - np.hypot(xx - S / 2, yy - S / 2) / (S / 2 - 1), 0, 1)
    arr = arr * np.minimum(1, edge * 3.0)
    alpha = Image.fromarray((np.clip(arr, 0, 1) * 235).astype(np.uint8), "L")
    out = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    out.putalpha(alpha)
    out.save(os.path.join(OUT, "smoke.png"))
    print("wrote smoke")


def cross():
    m = canvas()
    d = ImageDraw.Draw(m)
    c = S * SS / 2
    L = 27 * SS
    for ang in (0, 90):
        a = math.radians(ang)
        dx, dy = math.cos(a), math.sin(a)
        # tapered arms
        w0 = 4.5 * SS
        pts = [(c + dx * L, c + dy * L), (c - dy * w0, c + dx * w0), (c - dx * L, c - dy * L), (c + dy * w0, c - dx * w0)]
        d.polygon(pts, fill=255)
    d.ellipse([c - 5 * SS, c - 5 * SS, c + 5 * SS, c + 5 * SS], fill=255)
    finish(m, "cross", glow=2.2)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for fn in (heart, crystal, snowflake, bolt, flame, smoke, cross):
        fn()
