#!/usr/bin/env python3
"""Draw KitKat-style (Android 4.4, 2013) launcher icons for Aurora Store and microG.

4.4's stock icons were simple objects with light from above, a soft shadow underneath and
no background shape. These are CandyOS's own drawings in that style (CC0), not Google's:
  Aurora Store       a paper shopping bag in Aurora's indigo, with Aurora's triangle on it
  microG Services    a steel-blue cog with "µG" on its face
  microG Settings    the same cog with a white slider panel
  microG Companion   a shipping box in microG blue
  Organic Maps       a folded paper map with Organic Maps' green leaf pin
  Notes, Reminders   CandyOS's own apps: a yellow legal pad; a checklist card
  open-rcs           two chat bubbles, teal and white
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
    # a paper shopping bag seen a little from the side: front face in Aurora's indigo, a
    # darker side gusset, folded lip, rope handles, and Aurora's triangle printed on it
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    front_pts = [(112, 180), (368, 180), (388, 456), (92, 456)]
    side_pts = [(368, 180), (414, 196), (426, 440), (388, 456)]
    whole = poly_mask(front_pts + [(414, 196), (426, 440)])
    img.alpha_composite(shadow(whole, offset=14, blur=18, alpha=130))
    # handles behind the bag
    hd = ImageDraw.Draw(img)
    for cx in (190, 294):
        hd.arc([cx - 50, 92, cx + 50, 250], 185, 355, fill=(0x3a, 0x2c, 0x9c, 255), width=18)
        hd.arc([cx - 50, 92, cx + 50, 250], 185, 355, fill=(0xd9, 0xd4, 0xff, 255), width=10)
    side = poly_mask(side_pts)
    img.alpha_composite(shaded(side, (0x56, 0x47, 0xc9), (0x35, 0x28, 0x94)))
    front = poly_mask(front_pts)
    img.alpha_composite(shaded(front, (0x86, 0x78, 0xf6), (0x55, 0x45, 0xcf)))
    img.alpha_composite(gloss(front, 70))
    # folded lip along the top
    lip = poly_mask([(112, 180), (368, 180), (370, 212), (110, 212)])
    img.alpha_composite(shaded(lip, (0xa8, 0x9e, 0xff), (0x83, 0x76, 0xf0)))
    lip_s = poly_mask([(368, 180), (414, 196), (415, 226), (370, 212)])
    img.alpha_composite(shaded(lip_s, (0x74, 0x66, 0xe0), (0x5a, 0x4b, 0xcc)))
    ld = ImageDraw.Draw(img)
    ld.line([(110, 213), (370, 213)], fill=(0x3a, 0x2c, 0x9c, 160), width=3)
    # Aurora's triangle, with a soft drop shadow so it sits on the paper
    tri_pts = [(240, 262), (320, 412), (160, 412)]
    tri = Image.new("L", (S, S), 0)
    ImageDraw.Draw(tri).line(tri_pts + [tri_pts[0]], fill=255, width=24, joint="curve")
    img.alpha_composite(shadow(tri, offset=5, blur=5, alpha=110))
    img.alpha_composite(shaded(tri, (0xff, 0xff, 0xff), (0xe4, 0xe0, 0xff)))
    td = ImageDraw.Draw(img)
    td.line([(240, 304), (290, 394)], fill=(0xff, 0x9f, 0x43, 255), width=12)
    td.line([(240, 304), (190, 394)], fill=(0x3e, 0xc9, 0xe6, 255), width=12)
    # crisp edges
    img.alpha_composite(edge(front, (0x2e, 0x22, 0x80), 2))
    img.alpha_composite(edge(side, (0x24, 0x1a, 0x6a), 2))
    return img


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


def organic_maps():
    # a map folded in three panels (4.4's object style), land and water on it, and Organic
    # Maps' green pin with a leaf standing on it
    panels = [
        [(80, 150), (200, 118), (200, 410), (80, 442)],
        [(200, 118), (312, 150), (312, 442), (200, 410)],
        [(312, 150), (432, 118), (432, 410), (312, 442)],
    ]
    whole = Image.new("L", (S, S), 0)
    parts = []
    shades = [((0xe9, 0xf2, 0xe4), (0xcf, 0xe0, 0xc7)),
              ((0xd6, 0xe6, 0xcf), (0xb8, 0xcf, 0xae)),
              ((0xe9, 0xf2, 0xe4), (0xcf, 0xe0, 0xc7))]
    for pts, (top, bottom) in zip(panels, shades):
        m = poly_mask(pts)
        whole.paste(255, (0, 0), m)
        parts.append(shaded(m, top, bottom))
    # water and a road, clipped to the map
    art = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ad = ImageDraw.Draw(art)
    ad.polygon([(80, 330), (170, 300), (260, 352), (350, 318), (432, 336), (432, 410),
                (312, 442), (200, 410), (80, 442)], fill=(0x7e, 0xc3, 0xe6, 255))
    ad.line([(80, 250), (200, 230), (312, 270), (432, 236)], fill=(0xff, 0xff, 0xff, 230),
            width=14)
    art.putalpha(Image.fromarray(__import__("numpy").minimum(
        __import__("numpy").array(art.split()[3]), __import__("numpy").array(whole))))
    parts.append(art)
    # the pin
    pin = Image.new("L", (S, S), 0)
    pd = ImageDraw.Draw(pin)
    pd.ellipse([196, 60, 316, 180], fill=255)
    pd.polygon([(204, 150), (308, 150), (256, 266)], fill=255)
    pin_sh = shadow(pin, offset=8, blur=10, alpha=120)
    parts.append(pin_sh)
    parts.append(shaded(pin, (0x3f, 0xc0, 0x5a), (0x1f, 0x8c, 0x3a)))
    leaf = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ld = ImageDraw.Draw(leaf)
    ld.ellipse([222, 86, 290, 154], fill=(255, 255, 255, 255))
    ld.pieslice([230, 94, 282, 146], 200, 20, fill=(0x3f, 0xc0, 0x5a, 255))
    ld.line([(236, 140), (276, 100)], fill=(255, 255, 255, 255), width=6)
    parts.append(leaf)
    return compose(parts, whole)


def _np():
    return __import__("numpy")


def _min_alpha(img, mask):
    np = _np()
    a = np.minimum(np.array(img.split()[3]), np.array(mask))
    img.putalpha(Image.fromarray(a.astype("uint8")))
    return img


def gloss(mask, strength=70):
    """4.4's top highlight: a soft white fade over the upper part of a shape."""
    w, h = mask.size
    g = Image.new("L", (w, h), 0)
    bbox = mask.getbbox()
    if not bbox:
        return Image.new("RGBA", (w, h), (0, 0, 0, 0))
    x0, y0, x1, y1 = bbox
    gd = ImageDraw.Draw(g)
    span = max(1, (y1 - y0) // 2)
    for y in range(y0, y0 + span):
        gd.line([(x0, y), (x1, y)], fill=round(strength * (1 - (y - y0) / span)))
    np = _np()
    a = np.minimum(np.array(g), np.array(mask))
    layer = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    layer.putalpha(Image.fromarray(a.astype("uint8")))
    return layer


def edge(mask, color, width=4):
    """A fine darker outline, the crisp edge 4.4 icons have."""
    outer = mask.filter(ImageFilter.MaxFilter(width * 2 + 1))
    np = _np()
    ring = np.clip(np.array(outer, dtype="int16") - np.array(mask, dtype="int16"), 0, 255)
    layer = Image.new("RGBA", mask.size, color + (0,))
    layer.putalpha(Image.fromarray(ring.astype("uint8")))
    return layer


def notes():
    # a yellow legal pad seen from slightly above: three sheets stacked with their edges
    # showing, a glossy red binding with a metal rim, blue rules and a lifted corner
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    top = [(118, 120), (394, 120), (418, 432), (94, 432)]      # front sheet, in perspective
    pad_all = poly_mask([(118, 120), (394, 120), (424, 452), (88, 452)])
    img.alpha_composite(shadow(pad_all, offset=14, blur=18, alpha=130))
    # the stack below: thickness in two darker slices
    for i, col in enumerate(((0xd4, 0xb0, 0x3c), (0xe6, 0xc6, 0x4c))):
        off = (2 - i) * 7
        m = poly_mask([(118, 120 + off), (394, 120 + off), (418 + off // 2, 432 + off),
                       (94 - off // 2, 432 + off)])
        img.alpha_composite(shaded(m, lerp(col, (255, 255, 255), 0.15), col))
    front = poly_mask(top)
    img.alpha_composite(shaded(front, (0xff, 0xf6, 0xb0), (0xf7, 0xdc, 0x68)))
    # rules, narrowing with the perspective
    rules = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rules)
    for y in range(204, 420, 36):
        t = (y - 120) / (432 - 120)
        xl, xr = 118 - 24 * t + 20, 394 + 24 * t - 20
        rd.line([(xl, y), (xr, y)], fill=(0x7f, 0xa9, 0xd1, 235), width=5)
    rd.line([(166, 168), (161, 428)], fill=(0xe0, 0x5a, 0x5a, 210), width=4)
    img.alpha_composite(_min_alpha(rules, front))
    # lifted corner: cut it out, draw the underside of the fold and its little shadow
    fold = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fold)
    # the page underneath shows where the corner lifts
    fd.polygon([(350, 433), (419, 433), (414, 376)], fill=(0xee, 0xd0, 0x5a, 255))
    fd.polygon([(352, 431), (412, 378), (376, 392)], fill=(0, 0, 0, 50))
    fd.polygon([(352, 431), (412, 378), (370, 384)], fill=(0xdd, 0xbf, 0x4a, 255))
    fd.line([(352, 431), (412, 378)], fill=(0xff, 0xf3, 0xa8, 255), width=3)
    img.alpha_composite(fold)
    # binding: a glossy red band with a metal rim and stitching
    bind = poly_mask([(108, 92), (404, 92), (408, 162), (104, 162)])
    img.alpha_composite(shadow(bind, offset=5, blur=6, alpha=90))
    img.alpha_composite(shaded(bind, (0xf0, 0x5a, 0x48), (0xa8, 0x22, 0x18)))
    img.alpha_composite(gloss(bind, 90))
    rim = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(rim).rectangle([104, 156, 408, 166], fill=(0xbd, 0xbd, 0xbd, 255))
    ImageDraw.Draw(rim).line([(104, 157), (408, 157)], fill=(0xf2, 0xf2, 0xf2, 255), width=2)
    img.alpha_composite(rim)
    st = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(st)
    for x in range(124, 392, 22):
        sd.line([(x, 104), (x + 11, 104)], fill=(0xff, 0xc4, 0xbb, 200), width=3)
    img.alpha_composite(st)
    img.alpha_composite(edge(bind, (0x6e, 0x12, 0x0c), 2))
    return img


def reminders():
    # a white task card standing slightly tilted, with a visible card thickness, a glossy
    # blue header with rings, and bevelled check boxes (two ticked)
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    face = [(116, 108), (396, 108), (412, 424), (100, 424)]
    body = poly_mask([(116, 108), (396, 108), (412, 446), (100, 446)])
    img.alpha_composite(shadow(body, offset=14, blur=18, alpha=130))
    thick = poly_mask([(100, 424), (412, 424), (412, 446), (100, 446)])
    img.alpha_composite(shaded(thick, (0xb8, 0xb8, 0xb8), (0x8e, 0x8e, 0x8e)))
    card = poly_mask(face)
    img.alpha_composite(shaded(card, (0xff, 0xff, 0xff), (0xe2, 0xe2, 0xe2)))
    img.alpha_composite(edge(card, (0xa0, 0xa0, 0xa0), 2))
    head = poly_mask([(116, 108), (396, 108), (400, 180), (112, 180)])
    img.alpha_composite(shaded(head, (0x5c, 0xc0, 0xf2), (0x1a, 0x7c, 0xbd)))
    img.alpha_composite(gloss(head, 110))
    img.alpha_composite(edge(head, (0x0f, 0x55, 0x85), 2))
    rings = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(rings)
    for x in (176, 256, 336):
        gd.rounded_rectangle([x - 10, 86, x + 10, 128], 10, fill=(0x9e, 0x9e, 0x9e, 255))
        gd.rounded_rectangle([x - 6, 88, x + 2, 124], 4, fill=(0xee, 0xee, 0xee, 255))
    img.alpha_composite(rings)
    rows = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rows)
    for i, y in enumerate((236, 310, 384)):
        t = (y - 108) / (424 - 108)
        xl = 116 - 16 * t + 24
        xr = 396 + 16 * t - 26
        # bevelled box: dark rim, light inner, subtle inner shadow
        rd.rounded_rectangle([xl, y - 24, xl + 48, y + 24], 8, fill=(0x7a, 0x7a, 0x7a, 255))
        rd.rounded_rectangle([xl + 4, y - 20, xl + 44, y + 20], 6, fill=(0xfa, 0xfa, 0xfa, 255))
        rd.line([(xl + 6, y - 17), (xl + 42, y - 17)], fill=(0xd0, 0xd0, 0xd0, 255), width=3)
        rd.rounded_rectangle([xl + 68, y - 7, xr, y + 7], 7,
                             fill=(0xbf, 0xbf, 0xbf, 255) if i < 2 else (0x9a, 0x9a, 0x9a, 255))
        if i < 2:
            rd.line([(xl + 8, y - 2), (xl + 22, y + 14), (xl + 56, y - 30)],
                    fill=(0x1f, 0x7a, 0x28, 255), width=14, joint="curve")
            rd.line([(xl + 8, y - 4), (xl + 22, y + 11), (xl + 55, y - 32)],
                    fill=(0x4c, 0xc2, 0x55, 255), width=8, joint="curve")
    img.alpha_composite(rows)
    return img


def bubble_mask(box, tail, r=60):
    m = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle(box, r, fill=255)
    d.polygon(tail, fill=255)
    return m


def open_rcs():
    # two chat bubbles, 4.4 style: a teal one behind, a white one in front with three dots
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    back = bubble_mask([84, 92, 372, 300], [(300, 290), (352, 290), (356, 356)])
    front = bubble_mask([148, 196, 432, 400], [(188, 390), (240, 390), (168, 452)])
    both = Image.new("L", (S, S), 0)
    both.paste(255, (0, 0), back)
    both.paste(255, (0, 0), front)
    img.alpha_composite(shadow(both, offset=14, blur=18, alpha=130))
    img.alpha_composite(shaded(back, (0x4c, 0xd6, 0xb4), (0x1f, 0x9a, 0x7e)))
    img.alpha_composite(gloss(back, 80))
    img.alpha_composite(edge(back, (0x12, 0x6b, 0x56), 2))
    img.alpha_composite(shadow(front, offset=6, blur=8, alpha=90))
    img.alpha_composite(shaded(front, (0xff, 0xff, 0xff), (0xdc, 0xdc, 0xdc)))
    img.alpha_composite(edge(front, (0x9a, 0x9a, 0x9a), 2))
    dots = ImageDraw.Draw(img)
    for x in (222, 290, 358):
        dots.ellipse([x - 20, 278, x + 20, 318], fill=(0x1f, 0x9a, 0x7e, 255))
        dots.ellipse([x - 12, 284, x + 4, 298], fill=(0x7f, 0xe3, 0xcb, 255))
    return img


def app_icon(img, app):
    for dens, px in DENSITIES.items():
        d = os.path.join(ROOT, "apps", app, "res", "mipmap-" + dens)
        os.makedirs(d, exist_ok=True)
        img.resize((px, px), Image.LANCZOS).save(os.path.join(d, "ic_launcher.png"),
                                                 optimize=True)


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
    save(organic_maps(), "CandyIconOrganicMaps", "candy_kitkat_icon")
    app_icon(notes(), "Notes")
    app_icon(reminders(), "Reminders")
    app_icon(open_rcs(), "OpenRcs")
    icons = (aurora(), microg_cog(), microg_cog(True), companion(), organic_maps(), notes(),
             reminders(), open_rcs())
    sheet = Image.new("RGBA", (len(icons) * 200, 200), (0x2b, 0x2b, 0x2b, 255))
    for i, im in enumerate(icons):
        sheet.alpha_composite(im.resize((192, 192), Image.LANCZOS), (i * 200 + 4, 4))
    sheet.save("/tmp/microg-icons.png")
    print("icons in", OUT)


if __name__ == "__main__":
    main()
