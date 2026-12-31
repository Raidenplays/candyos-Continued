#!/usr/bin/env python3
"""Generate the Candy Pop example theme's assets (apps/CandyPopTheme/assets).

Candy Pop is CandyOS's built-in example for the CyanogenMod 11 theme engine. Every
file is made here, so the theme is CandyOS's own and safe to ship:

  overlays/android        pink in place of 4.4's Holo blue accent colours
  icons                   a round candy backing composed behind every app icon
                          (iconback / iconmask / iconupon in appfilter.xml)
  wallpapers, lockscreen  candy-stripe wallpapers
  fonts                   DejaVu Sans (Bitstream Vera licence) as the Roboto styles
  ringtones, notifications, alarms   short chimes synthesised with ffmpeg
  bootanimation           a spinning lollipop (stored zip, desc.txt + frames)

Usage: scripts/candyos-gen-theme-candypop.py   (needs Pillow and ffmpeg)
"""
import math
import os
import shutil
import subprocess
import tempfile
import zipfile

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "apps", "CandyPopTheme", "assets")

PINK = (255, 64, 129)        # the accent
PINK_DARK = (197, 17, 98)
PINK_LIGHT = (255, 128, 171)
YELLOW = (255, 202, 40)
WHITE = (255, 255, 255)
DEJAVU = "/usr/share/fonts/truetype/dejavu"


def fresh(*parts):
    path = os.path.join(ASSETS, *parts)
    shutil.rmtree(path, ignore_errors=True)
    os.makedirs(path)
    return path


def overlays():
    d = fresh("overlays", "android", "res", "values")
    hexc = lambda c: "#ff%02x%02x%02x" % c
    with open(os.path.join(d, "colors.xml"), "w") as f:
        f.write(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Candy Pop: pink in place of Android 4.4's Holo blue accents. -->
<resources>
    <color name="holo_blue_light">{hexc(PINK_LIGHT)}</color>
    <color name="holo_blue_bright">{hexc(PINK)}</color>
    <color name="holo_blue_dark">{hexc(PINK_DARK)}</color>
</resources>
""")


def stripes(w, h):
    img = Image.new("RGB", (w, h), PINK)
    draw = ImageDraw.Draw(img)
    band = w // 6
    for i in range(-h // band - 2, w // band + 4):
        x = i * band * 2
        color = WHITE if i % 2 == 0 else YELLOW
        draw.polygon([(x, 0), (x + band, 0), (x + band - h, h), (x - h, h)], fill=color)
    # soft vignette so icons stay readable
    shade = Image.new("L", (w, h), 0)
    sd = ImageDraw.Draw(shade)
    sd.ellipse((-w // 2, -h // 4, w * 3 // 2, h * 5 // 4), fill=200)
    shade = shade.filter(ImageFilter.GaussianBlur(w // 6))
    dark = Image.new("RGB", (w, h), (40, 10, 30))
    return Image.composite(img, dark, shade)


def wallpapers():
    stripes(1440, 2560).save(os.path.join(fresh("wallpapers"), "candypop.jpg"), quality=88)
    lock = stripes(1080, 1920).transpose(Image.FLIP_LEFT_RIGHT)
    lock.save(os.path.join(fresh("lockscreen"), "candypop_lock.jpg"), quality=88)


def icons():
    size = 192
    d = fresh("icons", "res", "drawable-xxxhdpi")
    x = fresh("icons", "res", "xml")
    # iconback: a pink candy disc with a light rim
    back = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bd = ImageDraw.Draw(back)
    bd.ellipse((6, 6, size - 6, size - 6), fill=PINK + (255,))
    bd.ellipse((14, 14, size - 14, size - 14), fill=PINK_LIGHT + (255,))
    bd.ellipse((22, 22, size - 22, size - 22), fill=PINK + (255,))
    back.save(os.path.join(d, "candypop_iconback.png"))
    # iconmask: cuts the app icon to a circle inside the rim
    mask = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    md = ImageDraw.Draw(mask)
    md.rectangle((0, 0, size, size), fill=(0, 0, 0, 255))
    md.ellipse((30, 30, size - 30, size - 30), fill=(0, 0, 0, 0))
    mask.save(os.path.join(d, "candypop_iconmask.png"))
    # iconupon: a gloss highlight on top
    upon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ud = ImageDraw.Draw(upon)
    ud.ellipse((40, 26, size - 40, size // 2), fill=(255, 255, 255, 60))
    upon.save(os.path.join(d, "candypop_iconupon.png"))
    with open(os.path.join(x, "appfilter.xml"), "w") as f:
        f.write("""<?xml version="1.0" encoding="utf-8"?>
<!-- Candy Pop: every app icon on a round candy backing (CM11 composed icons). -->
<resources>
    <iconback img1="candypop_iconback" />
    <iconmask img1="candypop_iconmask" />
    <iconupon img1="candypop_iconupon" />
    <scale factor="0.62" />
</resources>
""")


def fonts():
    d = fresh("fonts")
    pairs = {
        "Roboto-Regular.ttf": "DejaVuSans.ttf",
        "Roboto-Bold.ttf": "DejaVuSans-Bold.ttf",
        "Roboto-Italic.ttf": "DejaVuSans-Oblique.ttf",
        "Roboto-BoldItalic.ttf": "DejaVuSans-BoldOblique.ttf",
        "Roboto-Light.ttf": "DejaVuSans-ExtraLight.ttf",
    }
    for dst, src in pairs.items():
        shutil.copy(os.path.join(DEJAVU, src), os.path.join(d, dst))
    with open(os.path.join(ASSETS, "FONTS-LICENSE.txt"), "w") as f:
        f.write("The fonts in fonts/ are DejaVu Sans (https://dejavu-fonts.github.io/),\n"
                "renamed after the Roboto styles they replace. DejaVu fonts are based on\n"
                "Bitstream Vera; Bitstream Vera Fonts Copyright (c) 2003 Bitstream, Inc.\n"
                "DejaVu changes are in the public domain. Redistribution is permitted under\n"
                "the Bitstream Vera Fonts licence (see the DejaVu project for its full text).\n")


def tone(path, notes, seconds_each):
    expr = []
    t0 = 0.0
    for freq in notes:
        expr.append(f"between(t,{t0:.3f},{t0 + seconds_each:.3f})*sin(2*PI*{freq}*t)"
                    f"*exp(-4*(t-{t0:.3f}))")
        t0 += seconds_each
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i",
                    f"aevalsrc='0.5*({'+'.join(expr)})':s=44100:d={t0 + 0.4:.2f}",
                    "-c:a", "vorbis", "-strict", "-2", "-ac", "2", path], check=True)


def sounds():
    tone(os.path.join(fresh("ringtones"), "CandyPop.ogg"),
         [659, 784, 988, 784, 659, 784, 988, 1319] * 2, 0.22)
    tone(os.path.join(fresh("notifications"), "CandyPing.ogg"), [988, 1319], 0.18)
    tone(os.path.join(fresh("alarms"), "CandyMorning.ogg"),
         [523, 659, 784, 1047, 784, 659] * 3, 0.25)


def bootanimation():
    d = fresh("bootanimation")
    w = h = 480
    frames = 24
    tmp = tempfile.mkdtemp()
    os.makedirs(os.path.join(tmp, "part0"))
    for i in range(frames):
        img = Image.new("RGB", (w, h), (0, 0, 0))
        dr = ImageDraw.Draw(img)
        cx, cy, r = w // 2, h // 2 - 30, 120
        dr.rectangle((cx - 8, cy + r - 10, cx + 8, cy + r + 130), fill=WHITE)  # stick
        angle = i * (360 / frames)
        for k in range(8):
            a0 = angle + k * 45
            dr.pieslice((cx - r, cy - r, cx + r, cy + r), a0, a0 + 45,
                        fill=PINK if k % 2 == 0 else YELLOW)
        dr.ellipse((cx - 22, cy - 22, cx + 22, cy + 22), fill=WHITE)
        img.save(os.path.join(tmp, "part0", "%03d.png" % i))
    with open(os.path.join(tmp, "desc.txt"), "w") as f:
        f.write(f"{w} {h} 24\np 0 0 part0\n")
    out = os.path.join(d, "bootanimation.zip")
    with zipfile.ZipFile(out, "w", zipfile.ZIP_STORED) as z:  # must be stored, not deflated
        z.write(os.path.join(tmp, "desc.txt"), "desc.txt")
        for i in range(frames):
            z.write(os.path.join(tmp, "part0", "%03d.png" % i), "part0/%03d.png" % i)
    shutil.rmtree(tmp)


if __name__ == "__main__":
    overlays()
    wallpapers()
    icons()
    fonts()
    sounds()
    bootanimation()
    print("Candy Pop assets written to", ASSETS)
