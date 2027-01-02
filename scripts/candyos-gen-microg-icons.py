#!/usr/bin/env python3
"""Draw KitKat-style (Android 4.4, 2013) launcher icons for Aurora Store and microG.

4.4's stock icons were simple objects with light from above, a soft shadow underneath and
no background shape. These are CandyOS's own drawings in that style (CC0), not Google's:
  Aurora Store       a paper shopping bag in Aurora's indigo, with Aurora's triangle on it
  microG Services    a steel-blue cog with "µG" on its face
  microG Settings    the same cog with a white slider panel
  microG Companion   a shipping box in microG blue
They go into vendor/partner_gms/microg/icons/<overlay>/res as PNGs per density, and each
app's launcher icon is pointed at them by a static resource overlay.

Usage: scripts/candyos-gen-microg-icons.py   (needs Pillow)
"""
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "vendor", "partner_gms", "microg", "icons")
S = 512   # drawn large, scaled down per density
DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def lerp(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def vgrad(size, top, bottom):
    w, h = size
    g = Image.new("RGBA", size)
    d = ImageDraw.Draw(g)
    for y in range(h):
        d.line([(0, y), (w, y)], fill=lerp(top, bottom, y / max(1, h - 1)) + (255,))
    return g


def shaded(mask, top, bottom):
    """Fill a shape with a top-to-bottom gradient (4.4's light from above)."""
    layer = vgrad(mask.size, top, bottom)
    layer.putalpha(mask)
    return layer


def shadow(mask, offset=10, blur=14, alpha=110):
    sh = Image.new("RGBA", mask.size, (0, 0, 0, 0))
    m = mask.point(lambda v: v * alpha // 255)
    sh.putalpha(m)
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    out = Image.new("RGBA", mask.size, (0, 0, 0, 0))
    out.alpha_composite(sh, (0, offset))
    return out


def poly_mask(points):
    m = Image.new("L", (S, S), 0)
    ImageDraw.Draw(m).polygon(points, fill=255)
    return m


def compose(parts, mask_for_shadow):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    img.alpha_composite(shadow(mask_for_shadow))
    for p in parts:
        img.alpha_composite(p)
    return img


def aurora():
    # a paper bag, slightly wider at the bottom, with a folded top lip and handles
    body = [(120, 170), (392, 170), (420, 452), (92, 452)]
    bag = poly_mask(body)
    parts = [shaded(bag, (0x7c, 0x6d, 0xf2), (0x4b, 0x3c, 0xc4))]
    lip = Image.new("L", (S, S), 0)
    ImageDraw.Draw(lip).polygon([(120, 170), (392, 170), (396, 206), (116, 206)], fill=255)
    parts.append(shaded(lip, (0x9b, 0x8f, 0xff), (0x7a, 0x6c, 0xee)))
    handles = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    hd = ImageDraw.Draw(handles)
    for cx in (200, 312):
        hd.arc([cx - 46, 86, cx + 46, 230], 180, 360, fill=(0xe8, 0xe4, 0xff, 255), width=14)
    parts.insert(0, handles)
    # Aurora's triangle, as a white outline with a coloured inner stroke
    tri = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    td = ImageDraw.Draw(tri)
    t = [(256, 250), (338, 398), (174, 398)]
    td.line(t + [t[0]], fill=(255, 255, 255, 255), width=22, joint="curve")
    td.line([(256, 290), (306, 380)], fill=(0xff, 0x9f, 0x43, 255), width=12)
    td.line([(256, 290), (206, 380)], fill=(0x3e, 0xc9, 0xe6, 255), width=12)
    parts.append(tri)
    # a soft sheen on the left face
    sheen = Image.new("L", (S, S), 0)
    ImageDraw.Draw(sheen).polygon([(120, 206), (180, 206), (160, 452), (92, 452)], fill=40)
    parts.append(Image.merge("RGBA", (Image.new("L", (S, S), 255),) * 3 + (sheen,)))
    return compose(parts, bag)


def cog_mask(teeth=9, r_out=200, r_in=168, r_hole=0):
    import math
    m = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(m)
    c = S / 2
    pts = []
    for i in range(teeth * 4):
        a = 2 * math.pi * i / (teeth * 4) - math.pi / 2
        r = r_out if i % 4 in (1, 2) else r_in
        pts.append((c + r * math.cos(a), c + r * math.sin(a)))
    d.polygon(pts, fill=255)
    d.ellipse([c - r_in + 6, c - r_in + 6, c + r_in - 6, c + r_in - 6], fill=255)
    if r_hole:
        d.ellipse([c - r_hole, c - r_hole, c + r_hole, c + r_hole], fill=0)
    return m


def microg_cog(settings=False):
    cog = cog_mask()
    parts = [shaded(cog, (0x7f, 0xa8, 0xc9), (0x3d, 0x6a, 0x8f))]
    # the raised face
    face = Image.new("L", (S, S), 0)
    ImageDraw.Draw(face).ellipse([136, 136, 376, 376], fill=255)
    parts.append(shaded(face, (0xf4, 0xf7, 0xfa), (0xc9, 0xd6, 0xe0)))
    top = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    td = ImageDraw.Draw(top)
    if settings:
        # three slider tracks with knobs, 4.4 settings style
        for i, (y, x) in enumerate(((206, 300), (256, 220), (306, 270))):
            td.rounded_rectangle([176, y - 7, 336, y + 7], 7, fill=(0x7a, 0x8c, 0x9b, 255))
            td.ellipse([x - 20, y - 20, x + 20, y + 20], fill=(0x3d, 0x6a, 0x8f, 255))
    else:
        f = ImageFont.truetype(FONT, 104)
        td.text((S / 2, S / 2 + 4), "\u00b5G", font=f, fill=(0x3d, 0x6a, 0x8f, 255), anchor="mm")
    parts.append(top)
    return compose(parts, cog)


def companion():
    # an isometric shipping box
    top = poly_mask([(256, 96), (424, 176), (256, 256), (88, 176)])
    left = poly_mask([(88, 176), (256, 256), (256, 440), (88, 360)])
    right = poly_mask([(256, 256), (424, 176), (424, 360), (256, 440)])
    parts = [shaded(left, (0x5d, 0x8c, 0xb3), (0x3d, 0x6a, 0x8f)),
             shaded(right, (0x4a, 0x78, 0x9f), (0x2e, 0x55, 0x75)),
             shaded(top, (0x9c, 0xc3, 0xe0), (0x7f, 0xa8, 0xc9))]
    tape = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(tape).polygon([(214, 116), (248, 100), (416, 180), (382, 196)],
                                 fill=(0xf4, 0xf7, 0xfa, 220))
    parts.append(tape)
    whole = Image.new("L", (S, S), 0)
    for m in (top, left, right):
        whole.paste(255, (0, 0), m)
    return compose(parts, whole)


def save(img, overlay, name):
    for dens, px in DENSITIES.items():
        d = os.path.join(OUT, overlay, "res", "drawable-" + dens)
        os.makedirs(d, exist_ok=True)
        img.resize((px, px), Image.LANCZOS).save(os.path.join(d, name + ".png"), optimize=True)


def main():
    save(aurora(), "CandyIconAurora", "candy_kitkat_icon")
    save(microg_cog(), "CandyIconGms", "candy_kitkat_icon")
    save(microg_cog(settings=True), "CandyIconGms", "candy_kitkat_icon_settings")
    save(companion(), "CandyIconVending", "candy_kitkat_icon")
    sheet = Image.new("RGBA", (4 * 200, 200), (0x2b, 0x2b, 0x2b, 255))
    for i, im in enumerate((aurora(), microg_cog(), microg_cog(True), companion())):
        sheet.alpha_composite(im.resize((192, 192), Image.LANCZOS), (i * 200 + 4, 4))
    sheet.save("/tmp/microg-icons.png")
    print("icons in", OUT)


if __name__ == "__main__":
    main()
