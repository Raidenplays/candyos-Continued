#!/usr/bin/env python3
"""Generate the Candy Stripe theme (apps/CandyStripeTheme): candyos.net's colours.

Candy Stripe is CandyOS's own CyanogenMod 11 theme, made entirely here (CC0):
  overlays/android            Holo blue -> candy pink, Holo orange -> gold, Holo green -> mint,
                              as colours and as recoloured Holo images (checkboxes, switches,
                              sliders, text fields, tabs, lists, progress...)
  overlays/com.android.systemui  shade header with a pink edge, warm dark panel and tiles
  wallpapers, lockscreen      the candy stripe from the top of candyos.net
  images                      previews for the Theme Chooser and the website

The Holo images are read from frameworks/base (source nine-patches, border and all) and
recoloured pixel by pixel: anything Holo blue takes the same shade of pink.

Usage: scripts/candyos-gen-theme-candystripe.py <frameworks-base tree> <Settings tree>   (needs Pillow)
"""
import colorsys
import os
import shutil
import sys

from PIL import ImageChops, Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP = os.path.join(ROOT, "apps", "CandyStripeTheme")
ASSETS = os.path.join(APP, "assets")

# candyos.net (website/server/site/static/site.css)
PINK = (0xE8, 0x3E, 0x8C)
PINK_DARK = (0xC2, 0x24, 0x6E)
PINK_LIGHT = (0xF0, 0x6E, 0xA9)
GOLD = (0xF5, 0xB8, 0x2E)
GOLD_DARK = (0xD9, 0x9A, 0x12)
MINT = (0x3E, 0xC9, 0xA7)
MINT_DARK = (0x2A, 0x9D, 0x80)
INK = (0x1B, 0x16, 0x19)

PINK_H = colorsys.rgb_to_hsv(*(c / 255 for c in PINK))[0]


def fresh(*parts):
    path = os.path.join(ASSETS, *parts)
    shutil.rmtree(path, ignore_errors=True)
    os.makedirs(path)
    return path


def hexc(c, a=0xFF):
    return "#%02x%02x%02x%02x" % ((a,) + tuple(c))


def colours():
    d = fresh("overlays", "android", "res", "values")
    with open(os.path.join(d, "colors.xml"), "w") as f:
        f.write(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Candy Stripe: candyos.net's pink, gold and mint in place of 4.4's Holo accents. -->
<resources>
    <color name="holo_blue_light">{hexc(PINK_LIGHT)}</color>
    <color name="holo_blue_bright">{hexc(PINK)}</color>
    <color name="holo_blue_dark">{hexc(PINK_DARK)}</color>
    <color name="holo_orange_light">{hexc(GOLD)}</color>
    <color name="holo_orange_dark">{hexc(GOLD_DARK)}</color>
    <color name="holo_green_light">{hexc(MINT)}</color>
    <color name="holo_green_dark">{hexc(MINT_DARK)}</color>
    <color name="highlighted_text_holo_dark">#66e83e8c</color>
    <color name="highlighted_text_holo_light">#66e83e8c</color>
</resources>
""")


def is_blue(h, s, v):
    return 0.50 <= h <= 0.60 and s >= 0.22 and v >= 0.20


def recolour(src, dst):
    """Holo blue pixels -> the same shade of pink. Returns False if nothing was blue."""
    im = Image.open(src).convert("RGBA")
    px = im.load()
    w, h = im.size
    changed = 0
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a < 8:
                continue
            hh, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if not is_blue(hh, s, v):
                continue
            nr, ng, nb = colorsys.hsv_to_rgb(PINK_H, min(1.0, s * 0.95), v)
            px[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
            changed += 1
    if changed < 4:
        return False
    im.save(dst, optimize=True)
    return True


def holo_images(fb):
    count = 0
    for dens in ("xhdpi", "xxhdpi"):
        src = os.path.join(fb, "core", "res", "res", "drawable-" + dens)
        dst = fresh("overlays", "android", "res", "drawable-" + dens)
        for name in sorted(os.listdir(src)):
            if "holo" not in name or not name.endswith(".png"):
                continue
            if recolour(os.path.join(src, name), os.path.join(dst, name)):
                count += 1
    return count


def background():
    """KitKat's window background (black fading to blue-grey), as black fading to plum."""
    d = fresh("overlays", "android", "res", "drawable-nodpi")
    w, h = 16, 1024
    img = Image.new("RGB", (w, h))
    dr = ImageDraw.Draw(img)
    for y in range(h):
        f = y / (h - 1)
        dr.line([(0, y), (w, y)], fill=(round(0x30 * f), round(0x18 * f), round(0x28 * f)))
    img.save(os.path.join(d, "background_holo_dark.png"))


def nine_patch(body, stretch_x, stretch_y, path):
    """A source nine-patch: the image plus a 1px border marking what stretches."""
    w, h = body.size
    out = Image.new("RGBA", (w + 2, h + 2), (0, 0, 0, 0))
    out.paste(body, (1, 1))
    d = ImageDraw.Draw(out)
    d.line([(1 + stretch_x[0], 0), (stretch_x[1], 0)], fill=(0, 0, 0, 255))
    d.line([(0, 1 + stretch_y[0]), (0, stretch_y[1])], fill=(0, 0, 0, 255))
    out.save(path)


def systemui():
    d = fresh("overlays", "com.android.systemui", "res", "drawable-xxhdpi")
    # shade header: near-black with a candy pink edge along the bottom
    hdr = Image.new("RGBA", (12, 24), INK + (255,))
    ImageDraw.Draw(hdr).rectangle([0, 18, 11, 23], fill=PINK + (255,))
    nine_patch(hdr, (2, 9), (2, 14), os.path.join(d, "notification_header_bg.9.png"))
    # the panel behind notifications: warm, slightly see-through dark
    panel = Image.new("RGBA", (12, 12), (0x16, 0x10, 0x14, 0xE8))
    nine_patch(panel, (1, 10), (1, 10), os.path.join(d, "notification_panel_bg.9.png"))
    # quick settings tiles: a deeper plum with a fine pink line at the foot
    tile = Image.new("RGBA", (12, 12), (0x26, 0x1B, 0x22, 0xFF))
    ImageDraw.Draw(tile).line([(0, 11), (11, 11)], fill=PINK + (140,))
    nine_patch(tile, (2, 9), (1, 9), os.path.join(d, "qs_tile_background.9.png"))


def battery_colours():
    """The battery meter (status bar and the Battery tile) in candy colours: mint while
    charging, gold when low, raspberry when critical. CM11's colour names."""
    d = fresh("overlays", "com.android.systemui", "res", "values")
    with open(os.path.join(d, "colors.xml"), "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
                '    <color name="batterymeter_charge_color">#FF3EC9A7</color>\n'
                '    <color name="batterymeter_low">#FFF5B82E</color>\n'
                '    <color name="batterymeter_critical">#FFE8336F</color>\n'
                '</resources>\n')


def gummy(icon):
    """A quick-settings icon redrawn rounder and puffier, like a gummy sweet: every
    corner melted round and the strokes a touch plumper, in the icon's own colour (white
    stays white, the grey 'off' icons stay grey), with a soft shine along the top and a
    slight shade along the bottom so each shape looks plump. Worked at 4x, so thin
    strokes and the gaps between them survive."""
    icon = icon.convert("RGBA")
    if icon.getchannel("A").getbbox() is None:
        return icon
    w, h = icon.size
    S = 4
    big = icon.resize((w * S, h * S), Image.LANCZOS)
    a = big.getchannel("A")
    alpha_max = max(icon.getchannel("A").getdata())
    # round the corners: blur about one original pixel, cut a little under half
    rounded = a.filter(ImageFilter.GaussianBlur(S * 1.5)).point(
        lambda v: 0 if v < 90 else (255 if v > 120 else (v - 90) * 255 // 30))
    px = [p for p in icon.getdata() if p[3] > 200]
    col = tuple(sum(p[i] for p in px) // len(px) for i in range(3)) if px else (255, 255, 255)
    body = Image.new("RGBA", big.size, col + (0,))
    body.putalpha(rounded.point(lambda v: v * alpha_max // 255))
    # plumpness: shade inside the lower edges, shine inside the upper edges
    off = S * 2
    lower = ImageChops.subtract(rounded, ImageChops.offset(rounded, 0, -off))
    upper = ImageChops.subtract(rounded, ImageChops.offset(rounded, 0, off))
    shade = Image.new("RGBA", big.size, (60, 20, 45, 0))
    shade.putalpha(lower.filter(ImageFilter.GaussianBlur(S)).point(lambda v: v * 70 // 255))
    shine = Image.new("RGBA", big.size, (255, 255, 255, 0))
    shine.putalpha(ImageChops.multiply(upper.filter(ImageFilter.GaussianBlur(S)), rounded)
                   .point(lambda v: v * 110 // 255))
    out = Image.alpha_composite(Image.alpha_composite(body, shade), shine)
    out.putalpha(ImageChops.multiply(out.getchannel("A"), rounded.point(lambda v: 255 if v else 0)))
    return out.resize((w, h), Image.LANCZOS)


def qs_icons(fb):
    """Candy Stripe's quick settings icons: CM11's own, redrawn gummy (see gummy())."""
    src = os.path.join(fb, "packages", "SystemUI", "res", "drawable-xxhdpi")
    d = os.path.join(ASSETS, "overlays", "com.android.systemui", "res", "drawable-xxhdpi")
    n = 0
    for f in sorted(os.listdir(src)):
        if f.startswith("cm11_ic_qs_") and f.endswith(".png") and not f.endswith(".9.png"):
            # CM11's own name: CandyOS maps it back to its cm11_ copy
            gummy(Image.open(os.path.join(src, f))).save(os.path.join(d, f[len("cm11_"):]), optimize=True)
            n += 1
    return n


def settings_icons(settings):
    """Candy Stripe's Settings icons (the homepage's section icons): CandyOS Settings'
    own CM11 icons, redrawn gummy like the quick settings ones. Written under CM11's
    names (ic_settings_*); CandyOS maps them to its cm11_ copies."""
    d0 = os.path.join(ASSETS, "overlays", "com.android.settings", "res")
    shutil.rmtree(d0, ignore_errors=True)
    n = 0
    for dens in ("xhdpi", "xxhdpi"):
        src = os.path.join(settings, "res", "drawable-" + dens)
        if not os.path.isdir(src):
            continue
        d = os.path.join(d0, "drawable-" + dens)
        os.makedirs(d, exist_ok=True)
        for f in sorted(os.listdir(src)):
            if f.startswith("cm11_ic_settings_") and f.endswith(".png"):
                gummy(Image.open(os.path.join(src, f))).save(os.path.join(d, f[len("cm11_"):]),
                                                           optimize=True)
                n += 1
    return n


def stripe_band(w, h, band, slant=1.0):
    """candyos.net's header stripe: pink, gold and mint bands on a slant."""
    img = Image.new("RGB", (w, h), INK)
    d = ImageDraw.Draw(img)
    colours_ = [PINK, GOLD, PINK, MINT]
    x = -h
    i = 0
    while x < w + h:
        c = colours_[i % len(colours_)]
        d.polygon([(x, h), (x + band, h), (x + band + h * slant, 0), (x + h * slant, 0)],
                  fill=c)
        x += band * 2
        i += 1
    return img


def wallpapers():
    w, h = 1440, 2560
    img = Image.new("RGB", (w, h), INK)
    # soft glow behind, the stripe across the upper third
    glow = Image.new("RGB", (w, h), INK)
    ImageDraw.Draw(glow).ellipse([-w // 2, h // 4, w + w // 2, h + h // 3], fill=(0x3A, 0x16, 0x2A))
    img = Image.blend(img, glow.filter(ImageFilter.GaussianBlur(220)), 0.9)
    band = stripe_band(w, 180, 90)
    img.paste(band, (0, 720))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 700, w, 712], fill=PINK_DARK)
    d.rectangle([0, 908, w, 920], fill=PINK_DARK)
    wd = fresh("wallpapers")
    img.save(os.path.join(wd, "candystripe.jpg"), quality=90)
    # lock screen: the stripe lower, where the clock isn't
    lock = Image.new("RGB", (w, h), INK)
    lock = Image.blend(lock, glow.filter(ImageFilter.GaussianBlur(220)), 0.9)
    lock.paste(band, (0, 1900))
    ld = ImageDraw.Draw(lock)
    ld.rectangle([0, 1880, w, 1892], fill=PINK_DARK)
    ld.rectangle([0, 2088, w, 2100], fill=PINK_DARK)
    lk = fresh("lockscreen")
    lock.save(os.path.join(lk, "candystripe_lock.jpg"), quality=90)
    return img, lock


def previews(wall, lock):
    d = fresh("images")
    wall.resize((360, 640)).save(os.path.join(d, "wallpaper_preview.jpg"), quality=85)
    lock.resize((360, 640)).save(os.path.join(d, "lockscreen_preview.jpg"), quality=85)
    # a little Holo screen in the theme's colours
    img = Image.new("RGB", (360, 640), (0x10, 0x10, 0x10))
    dr = ImageDraw.Draw(img)
    dr.rectangle([0, 0, 360, 56], fill=(0x22, 0x22, 0x22))
    img.paste(stripe_band(360, 8, 8), (0, 56))
    for i, y in enumerate(range(90, 560, 78)):
        dr.rectangle([24, y + 30, 230, y + 40], fill=(0xDD, 0xDD, 0xDD))
        dr.line([(16, y + 70), (344, y + 70)], fill=(0x33, 0x33, 0x33))
        if i % 3 == 0:   # checkbox
            dr.rectangle([300, y + 20, 330, y + 50], outline=(0xAA, 0xAA, 0xAA), width=2)
            dr.line([(304, y + 34), (313, y + 44), (330, y + 18)], fill=PINK, width=5)
        elif i % 3 == 1:  # switch
            dr.rectangle([250, y + 22, 340, y + 48], fill=(0x44, 0x44, 0x44))
            dr.rectangle([296, y + 22, 340, y + 48], fill=PINK)
        else:             # slider
            dr.line([(24, y + 56), (336, y + 56)], fill=(0x55, 0x55, 0x55), width=4)
            dr.line([(24, y + 56), (210, y + 56)], fill=PINK, width=4)
            dr.ellipse([198, y + 44, 222, y + 68], fill=PINK_LIGHT)
    dr.rectangle([0, 584, 360, 640], fill=(0x22, 0x22, 0x22))
    dr.rectangle([0, 584, 180, 588], fill=GOLD)
    dr.rectangle([180, 584, 360, 588], fill=MINT)
    img.save(os.path.join(d, "styles_preview.jpg"), quality=88)
    return img


def main():
    fb = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "..", "frameworks-base")
    settings = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, "..", "settings")
    colours()
    n = holo_images(fb)
    background()
    systemui()
    battery_colours()
    qs = qs_icons(fb) + settings_icons(settings)
    # the hand-drawn gummy icons replace the automatic ones they cover
    import subprocess
    subprocess.run([sys.executable, os.path.join(ROOT, "scripts", "candyos-gen-gummy-icons.py")],
                   check=True)
    wall, lock = wallpapers()
    style = previews(wall, lock)
    # After building the APK, scripts/candyos-theme-preview.py draws the Settings mock-up
    # used as images/styles_preview.jpg and on candyos.net/themes.
    print(f"candy stripe: {n} Holo images recoloured, {qs} gummy quick settings and Settings icons; "
          f"assets in {ASSETS}")


if __name__ == "__main__":
    main()
