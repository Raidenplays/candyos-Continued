#!/usr/bin/env python3
"""Candy Glow: a second CandyOS boot animation, in the spirit of CyanogenMod 11's (the
logo spins in with a bounce and a glow blooms behind it, then a slow pulsing loop).
Built into the ROM as a boot-animation-only theme (apps/CandyGlowBootAnim), so it's
listed in Theme Manager > Boot animation next to the default one.

Drawn from scratch: candyos.net's logo (the pink-to-gold disc with the white ring and
the pink/gold pinwheel swirl) and wordmark ("candy" in pink, "os" in grey). CC0.

    python3 scripts/candyos-gen-bootanimation-glow.py <out.zip>

Writes a standard bootanimation.zip (stored, as bootanimation needs): part0 plays once,
part1 loops until boot finishes. 540x540 frames on black at 30 fps, centred on screen.
"""
import io
import math
import os
import sys
import zipfile

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

SIZE = 540
SS = 2
FPS = 30
INTRO = 40
LOOP = 48

PINK = (232, 62, 140)
GOLD = (245, 184, 46)
GREY = (205, 205, 205)
ROBOTO = "/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto[wdth,wght].ttf"

CX, CY = SIZE // 2, int(SIZE * 0.42)
R_DISC = 88
R_SWIRL = 61


def ease_out_back(t, s=1.6):
    t -= 1
    return t * t * ((s + 1) * t + s) + 1


def ease_out(t):
    return 1 - (1 - t) ** 3


def clamp(x, a=0.0, b=1.0):
    return max(a, min(b, x))


def disc_gradient(r):
    d = 2 * r * SS
    g = Image.linear_gradient("L").resize((d, d))          # 0 at the top, 255 at the bottom
    g = Image.blend(g.convert("L"), g.rotate(90).convert("L"), 0.5)   # diagonal
    g = g.transpose(Image.FLIP_LEFT_RIGHT)
    return Image.composite(Image.new("RGB", (d, d), GOLD), Image.new("RGB", (d, d), PINK), g)


ARMS = 12                  # pink and gold arms, alternating (the old logo's swirl)
TWIST = 2.2                # how far an arm curls from the centre to the edge (radians)


def swirl(r, angle):
    """The old CandyOS candy's swirl: curved pink and gold arms spiralling out from the
    centre, with the pale glow at its heart and a little shading at the rim, turned by
    `angle` degrees. The pattern repeats every 360/ARMS*2 degrees."""
    d = 2 * r * SS
    yy, xx = np.mgrid[0:d, 0:d].astype(np.float32)
    dx, dy = xx - d / 2 + 0.5, yy - d / 2 + 0.5
    rad = np.sqrt(dx * dx + dy * dy) / (d / 2)
    theta = np.arctan2(dy, dx) - np.radians(angle) + TWIST * rad
    band = np.floor(theta / (2 * np.pi / ARMS)).astype(np.int64) % 2
    rgb = np.where(band[..., None] == 0, np.array(PINK, np.float32), np.array(GOLD, np.float32))
    centre = np.clip(1 - rad / 0.55, 0, 1)[..., None] ** 1.5      # pale glow in the middle
    rgb = rgb + (np.array([255, 240, 215], np.float32) - rgb) * centre * 0.75
    rim = np.clip((rad - 0.72) / 0.28, 0, 1)[..., None] ** 2      # darker towards the edge
    rgb = rgb * (1 - 0.28 * rim)
    alpha = np.clip((1 - rad) * d / 2, 0, 1) * 255                # antialiased circle
    out = np.dstack([np.clip(rgb, 0, 255), alpha]).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def wordmark():
    font = ImageFont.truetype(ROBOTO, 56 * SS)
    try:
        font.set_variation_by_axes([700, 100])   # weight, width
    except Exception:
        pass
    a, b = "candy", "os"
    wa, wb = font.getlength(a), font.getlength(b)
    img = Image.new("RGBA", (int(wa + wb) + 8 * SS, 84 * SS), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    dr.text((0, 0), a, font=font, fill=PINK)
    dr.text((wa, 0), b, font=font, fill=GREY)
    return img


def shine(r):
    """The old CandyOS candy logo's gloss (apps/assets/3dcandylogo.svg): a crescent of
    light across the top of the candy, bright at the top and fading down. It sits on top
    of the swirl and never turns with it."""
    d = 2 * r * SS
    inside = Image.new("L", (d, d), 0)
    ImageDraw.Draw(inside).ellipse([int(d * 0.04), int(d * 0.03), int(d * 0.96), int(d * 0.95)], fill=255)
    cut = Image.new("L", (d, d), 0)          # the crescent's lower edge: a circle set lower-left
    ImageDraw.Draw(cut).ellipse([int(-d * 0.18), int(d * 0.30), int(d * 0.98), int(d * 1.46)], fill=255)
    band = Image.composite(Image.new("L", (d, d), 0), inside, cut)
    fade = Image.linear_gradient("L").resize((d, d)).point(lambda v: int(170 * (1 - v / 255) ** 1.4))
    alpha = Image.composite(fade, Image.new("L", (d, d), 0), band).filter(ImageFilter.GaussianBlur(SS))
    img = Image.new("RGBA", (d, d), (255, 255, 255, 0))
    img.putalpha(alpha)
    return img


SHINE = shine(R_SWIRL)
DISC = disc_gradient(R_DISC)
WORD = wordmark()


def frame(scale, angle, glow, word_alpha):
    W = SIZE * SS
    canvas = Image.new("RGB", (W, W), (0, 0, 0))
    if glow > 0:
        g = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        gr = int((R_DISC + 30 + 24 * glow) * SS * max(scale, 0.01))
        ImageDraw.Draw(g).ellipse([CX * SS - gr, CY * SS - gr, CX * SS + gr, CY * SS + gr],
                                  fill=PINK + (int(120 * glow),))
        g = g.filter(ImageFilter.GaussianBlur(28 * SS))
        canvas.paste(g, (0, 0), g)
    if scale > 0.01:
        rd = int(R_DISC * SS * scale)
        rr = rd + int(5 * SS * scale)
        ImageDraw.Draw(canvas).ellipse([CX * SS - rr, CY * SS - rr, CX * SS + rr, CY * SS + rr],
                                       fill=(255, 255, 255))
        disc = DISC.resize((2 * rd, 2 * rd), Image.LANCZOS)
        mask = Image.new("L", (2 * rd, 2 * rd), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, 2 * rd - 1, 2 * rd - 1], fill=255)
        canvas.paste(disc, (CX * SS - rd, CY * SS - rd), mask)
        rs = int(R_SWIRL * SS * scale)
        sh = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        so = int(4 * SS * scale)
        ImageDraw.Draw(sh).ellipse([CX * SS - rs - so, CY * SS - rs, CX * SS + rs + so, CY * SS + rs + 2 * so],
                                   fill=(90, 20, 50, 110))
        sh = sh.filter(ImageFilter.GaussianBlur(6 * SS))
        canvas.paste(sh, (0, 0), sh)
        rim = int(4 * SS * scale)
        ImageDraw.Draw(canvas).ellipse([CX * SS - rs - rim, CY * SS - rs - rim, CX * SS + rs + rim,
                                        CY * SS + rs + rim], fill=(255, 255, 255))
        sw = swirl(R_SWIRL, angle).resize((2 * rs, 2 * rs), Image.LANCZOS)
        canvas.paste(sw, (CX * SS - rs, CY * SS - rs), sw)
        canvas.paste(SHINE.resize((2 * rs, 2 * rs), Image.LANCZOS), (CX * SS - rs, CY * SS - rs),
                     SHINE.resize((2 * rs, 2 * rs), Image.LANCZOS))
    if word_alpha > 0:
        w = WORD.copy()
        w.putalpha(w.getchannel("A").point(lambda v: int(v * word_alpha)))
        x = (W - w.width) // 2
        y = int((CY + R_DISC + 38) * SS) + int((1 - word_alpha) * 10 * SS)
        canvas.paste(w, (x, y), w)
    return canvas.resize((SIZE, SIZE), Image.LANCZOS)


def png(img):
    buf = io.BytesIO()
    img.save(
        buf, "PNG", optimize=True)
    return buf.getvalue()


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "bootanimation.zip"
    frames = {}
    for i in range(INTRO):
        t = i / (INTRO - 1)
        scale = ease_out_back(clamp(t / 0.6)) if t > 0 else 0
        angle = -270 * (1 - ease_out(clamp(t / 0.7)))
        glow = ease_out(clamp((t - 0.25) / 0.5)) * 0.75 + 0.25 * ease_out(clamp((t - 0.25) / 0.5))
        word = ease_out(clamp((t - 0.55) / 0.45))
        frames[f"part0/{i:03d}.png"] = png(frame(scale, angle, min(glow, 1.0), word))
    # the swirl's pattern repeats every two arms: turning that far per loop is seamless
    period = 720 / ARMS
    for i in range(LOOP):
        t = i / LOOP
        frames[f"part1/{i:03d}.png"] = png(
            frame(1.0, period * t, 0.75 + 0.25 * math.cos(2 * math.pi * t), 1.0))
    # "p" parts: every bootanimation since Android 4.x reads them (KitKat has no "c"),
    # so the animation also plays on CyanogenMod 11 itself
    desc = f"{SIZE} {SIZE} {FPS}\np 1 0 part0\np 0 0 part1\n"
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_STORED) as z:
        z.writestr("desc.txt", desc)
        for name in sorted(frames):
            z.writestr(name, frames[name])
    print(f"candyos: {out} ({os.path.getsize(out) / 1e6:.1f} MB, {len(frames)} frames)")


if __name__ == "__main__":
    main()
