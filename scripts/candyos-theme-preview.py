#!/usr/bin/env python3
"""Mock up a theme's CandyOS Settings screen from the files inside its APK.

Draws KitKat's Settings homepage the way Great Freedom's own preview shows it (status
bar, Settings action bar, WIRELESS & NETWORKS with three switches, Personalisation,
Device), using the theme's own pieces wherever it has them: action bar, background,
section dividers, list dividers, switch track and thumb, Settings icons, accent colour
and font. Anything the theme doesn't change comes from stock KitKat (frameworks/base and
CandyOS Settings). It's a mock-up built from real assets, not a phone screenshot.

Usage: candyos-theme-preview.py <theme.apk or theme dir> <out.jpg> <frameworks-base> <settings>
"""
import io
import os
import re
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

W, H = 720, 1296          # drawn at xhdpi (2 px per dp), saved at 600 x 1080
DP = 2
DENS = [("xhdpi", 1.0), ("xxhdpi", 2 / 3), ("xxxhdpi", 0.5), ("hdpi", 4 / 3), ("nodpi", None),
        ("", None), ("mdpi", 2.0)]
STOCK_FONT = "/tmp/Roboto-Regular.ttf"
STOCK_FONT_BOLD = "/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto[wdth,wght].ttf"


class Source:
    """Files of a theme (APK or folder) under assets/, or of a res/ tree."""

    def __init__(self, path):
        self.zip = zipfile.ZipFile(path) if path.endswith(".apk") else None
        self.dir = None if self.zip else path
        self.names = (set(self.zip.namelist()) if self.zip else
                      {os.path.relpath(os.path.join(r, f), path).replace(os.sep, "/")
                       for r, _, fs in os.walk(path) for f in fs})

    def read(self, name):
        if self.zip:
            return self.zip.read(name)
        with open(os.path.join(self.dir, name), "rb") as f:
            return f.read()

    def has(self, name):
        return name in self.names


def load_png(src, base, names):
    """First of `names` found under base/drawable-<density>/, scaled to xhdpi."""
    for name in names:
        for dens, scale in DENS:
            folder = "drawable-" + dens if dens else "drawable"
            for ext in (".9.png", ".png", ".jpg"):
                p = (f"{base}/" if base not in ("", ".") else "") + f"{folder}/{name}{ext}"
                if src.has(p):
                    im = Image.open(io.BytesIO(src.read(p))).convert("RGBA")
                    nine = ext == ".9.png"
                    if scale and scale != 1.0:
                        if nine:
                            im = scale_nine(im, scale)
                        else:
                            im = im.resize((max(1, round(im.width * scale)),
                                            max(1, round(im.height * scale))), Image.LANCZOS)
                    return im, nine
    return None, False


def scale_nine(im, s):
    body = im.crop((1, 1, im.width - 1, im.height - 1))
    top = [im.getpixel((x, 0))[3] > 128 for x in range(1, im.width - 1)]
    left = [im.getpixel((0, y))[3] > 128 for y in range(1, im.height - 1)]
    bw, bh = max(1, round(body.width * s)), max(1, round(body.height * s))
    body = body.resize((bw, bh), Image.LANCZOS)
    out = Image.new("RGBA", (bw + 2, bh + 2), (0, 0, 0, 0))
    out.paste(body, (1, 1))
    d = ImageDraw.Draw(out)
    for i, on in enumerate(top):
        if on:
            d.point((1 + min(bw - 1, int(i * s)), 0), fill=(0, 0, 0, 255))
    for i, on in enumerate(left):
        if on:
            d.point((0, 1 + min(bh - 1, int(i * s))), fill=(0, 0, 0, 255))
    return out


def draw_nine(im, w, h):
    """Stretch a source nine-patch to w x h."""
    top = [x for x in range(1, im.width - 1) if im.getpixel((x, 0))[3] > 128]
    left = [y for y in range(1, im.height - 1) if im.getpixel((0, y))[3] > 128]
    body = im.crop((1, 1, im.width - 1, im.height - 1))
    bw, bh = body.size
    x0, x1 = (top[0] - 1, top[-1]) if top else (0, bw)
    y0, y1 = (left[0] - 1, left[-1]) if left else (0, bh)
    x0, y0 = min(x0, w), min(y0, h)
    rx, ry = bw - x1, bh - y1
    cw, ch = max(0, w - x0 - rx), max(0, h - y0 - ry)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    xs = [(0, x0, 0, x0), (x0, x1, x0, cw), (x1, bw, x0 + cw, rx)]
    ys = [(0, y0, 0, y0), (y0, y1, y0, ch), (y1, bh, y0 + ch, ry)]
    for sx0, sx1, dx, dw in xs:
        for sy0, sy1, dy, dh in ys:
            if sx1 <= sx0 or sy1 <= sy0 or dw <= 0 or dh <= 0:
                continue
            out.paste(body.crop((sx0, sy0, sx1, sy1)).resize((dw, dh)), (dx, dy))
    return out


def nine_padding(im):
    """Content padding (left, right) from the bottom border of a source nine-patch."""
    bottom = [x for x in range(1, im.width - 1) if im.getpixel((x, im.height - 1))[3] > 128]
    if not bottom:
        return 0, 0
    return bottom[0] - 1, (im.width - 2) - bottom[-1]


def colours(src, base):
    out = {}
    for name in sorted(src.names):
        if name.startswith(base + "/values") and name.endswith(".xml"):
            txt = src.read(name).decode("utf-8", "ignore")
            for k, v in re.findall(r'<color name="([^"]+)">\s*(#[0-9a-fA-F]{3,8})', txt):
                out.setdefault(k, v)
    return out


def rgba(hexv, default):
    if not hexv:
        return default
    h = hexv.lstrip("#")
    if len(h) in (3, 4):
        h = "".join(c * 2 for c in h)
    if len(h) == 6:
        h = "ff" + h
    a, r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4, 6))
    return (r, g, b, a)


def font_for(src, bold=False):
    fonts = [n for n in src.names if n.startswith("assets/fonts/") and n.endswith(".ttf")]
    prefer = (["Roboto-Bold", "Lato-Bold", "FiraSans-Bold", "DejaVuSans-Bold"] if bold else
              ["Roboto-Regular", "Lato-Regular", "FiraSans-Regular", "DejaVuSans."])
    for p in prefer:
        for f in fonts:
            b = os.path.basename(f)
            if b == p.rstrip(".") + ".ttf":
                return src.read(f)
    return None


def main(theme, out, fb, settings):
    t = Source(theme)
    stock_fw = Source(os.path.join(fb, "core", "res", "res"))
    stock_set = Source(os.path.join(settings, "res"))
    tfw = "assets/overlays/android/res"
    tset = "assets/overlays/com.android.settings/res"

    def fw(*names):
        im, nine = load_png(t, tfw, names)
        return (im, nine) if im else load_png(stock_fw, ".", names)

    col = colours(t, tfw)
    text1 = rgba(col.get("primary_text_holo_dark") or col.get("bright_foreground_holo_dark"),
                 (255, 255, 255, 255))
    text2 = rgba(col.get("secondary_text_holo_dark") or col.get("dim_foreground_holo_dark"),
                 (190, 190, 190, 255))

    fbytes = font_for(t)
    fbold = font_for(t, bold=True)

    def tf(data, size, fallback=STOCK_FONT):
        return ImageFont.truetype(io.BytesIO(data) if data else fallback, size)

    title_f = tf(fbytes, 18 * DP)
    row_f = tf(fbytes, 18 * DP)
    if fbold or fbytes:
        head_f = tf(fbold or fbytes, 14 * DP)
    else:
        head_f = ImageFont.truetype(STOCK_FONT_BOLD, 14 * DP)
        try:
            head_f.set_variation_by_name("Bold")
        except Exception:
            pass
    sw_f = tf(fbold or fbytes, 12 * DP)
    clock_f = tf(fbytes, 15 * DP)

    # background: the theme's background_holo_dark, else KitKat's gradient
    img = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    bg, _ = load_png(t, tfw, ["background_holo_dark"])
    if bg:
        img.paste(bg.convert("RGBA").resize((W, H)), (0, 0))
    else:
        g = ImageDraw.Draw(img)
        for y in range(H):
            f = y / H
            g.line([(0, y), (W, y)], fill=(round(0x27 * f), round(0x2d * f), round(0x33 * f), 255))
    d = ImageDraw.Draw(img)

    # status bar
    sb = 25 * DP
    d.rectangle([0, 0, W, sb], fill=(0, 0, 0, 255))
    d.text((W - 16 * DP, sb // 2), "4:12", font=clock_f, fill=(255, 255, 255, 255), anchor="rm")
    bx = W - 16 * DP - d.textlength("4:12", font=clock_f) - 14 * DP
    d.rectangle([bx, 6 * DP, bx + 7 * DP, sb - 5 * DP], fill=(255, 255, 255, 255))
    d.rectangle([bx + 2 * DP, 4 * DP, bx + 5 * DP, 6 * DP], fill=(255, 255, 255, 255))
    wx = bx - 12 * DP
    d.pieslice([wx - 11 * DP, 6 * DP, wx + 11 * DP, sb + 10 * DP], 225, 315, fill=(255, 255, 255, 255))

    # action bar
    ab = 48 * DP
    abim, nine = fw("ab_solid_dark_holo")
    if abim and nine:
        img.alpha_composite(draw_nine(abim, W, ab), (0, sb))
    else:
        d.rectangle([0, sb, W, sb + ab], fill=(0x22, 0x22, 0x22, 255))
    icon, _ = load_png(t, tset, ["ic_launcher_settings"])
    if icon is None:
        icon, _ = load_png(stock_set, ".", ["ic_launcher_settings", "cm11_ic_launcher_settings"])
    if icon is None:   # KitKat gear
        icon = Image.new("RGBA", (32 * DP, 32 * DP), (0, 0, 0, 0))
        gd = ImageDraw.Draw(icon)
        c = 16 * DP
        for i in range(8):
            import math
            a = i * math.pi / 4
            gd.rectangle([c + math.cos(a) * 11 * DP - 3 * DP, c + math.sin(a) * 11 * DP - 3 * DP,
                          c + math.cos(a) * 11 * DP + 3 * DP, c + math.sin(a) * 11 * DP + 3 * DP],
                         fill=(0xE0, 0xE0, 0xE0, 255))
        gd.ellipse([c - 11 * DP, c - 11 * DP, c + 11 * DP, c + 11 * DP], fill=(0xE0, 0xE0, 0xE0, 255))
        gd.ellipse([c - 5 * DP, c - 5 * DP, c + 5 * DP, c + 5 * DP], fill=(0x55, 0x55, 0x55, 255))
    icon = icon.resize((32 * DP, 32 * DP), Image.LANCZOS)
    img.alpha_composite(icon, (10 * DP, sb + 8 * DP))
    d.text((50 * DP, sb + ab // 2), "Settings", font=title_f, fill=text1, anchor="lm")

    # list pieces
    sect, sect9 = fw("list_section_divider_holo_dark")
    div, div9 = fw("list_divider_holo_dark")
    track, track9 = fw("switch_bg_holo_dark", "switch_bg_off_holo_dark")
    track_on, _ = load_png(t, tfw, ["switch_bg_on_holo_dark_normal"])
    thumb_on, _ = fw("switch_thumb_activated_holo_dark")
    margin = 16 * DP
    row_h = 48 * DP
    y = sb + ab

    def section(title):
        nonlocal y
        h = 32 * DP
        if sect is not None and sect9:
            img.alpha_composite(draw_nine(sect, W - 2 * 8 * DP, h), (8 * DP, y))
        else:
            d.line([(8 * DP, y + h - 2), (W - 8 * DP, y + h - 2)], fill=(0x55, 0x55, 0x55, 255), width=2 * DP)
        d.text((margin, y + h // 2 - 1 * DP), title, font=head_f, fill=text2, anchor="lm")
        y += h

    def row(label, icons, on=False, last=False):
        nonlocal y
        ic, _ = load_png(t, tset, icons)
        if ic is None:
            ic, _ = load_png(stock_set, ".", ["cm11_" + n for n in icons])
        if ic is not None:
            ic = ic.resize((32 * DP, 32 * DP), Image.LANCZOS)
            img.alpha_composite(ic, (margin, y + (row_h - 32 * DP) // 2))
        d.text((margin + 44 * DP, y + row_h // 2), label, font=row_f, fill=text1, anchor="lm")
        if on:
            sw_w, sw_h = 96 * DP, 32 * DP
            sx, sy = W - margin - sw_w, y + (row_h - sw_h) // 2
            tr = track_on if track_on is not None else track
            if tr is not None:
                img.alpha_composite(draw_nine(tr, sw_w, sw_h), (sx, sy))
            tw = max(int(d.textlength("ON", font=sw_f)) + 24 * DP, sw_w // 2)
            if thumb_on is not None:
                # like Android's Switch: the thumb image reaches past the thumb by its padding
                pl, pr = nine_padding(thumb_on)
                img.alpha_composite(draw_nine(thumb_on, tw + pl + pr, sw_h),
                                    (sx + sw_w - tw - pl, sy))
            d.text((sx + sw_w - tw // 2, sy + sw_h // 2), "ON", font=sw_f,
                   fill=(255, 255, 255, 255), anchor="mm")
        if not last:
            if div is not None and div9:
                img.alpha_composite(draw_nine(div, W - 2 * 8 * DP, max(1, div.height - 2)),
                                    (8 * DP, y + row_h - 1))
            else:
                d.line([(8 * DP, y + row_h - 1), (W - 8 * DP, y + row_h - 1)],
                       fill=(255, 255, 255, 30))
        y += row_h

    section("WIRELESS & NETWORKS")
    row("Wi-Fi", ["ic_settings_wireless"], on=True)
    row("Bluetooth", ["ic_settings_bluetooth2", "ic_settings_bluetooth"], on=True)
    row("Mobile networks", ["ic_settings_mobilenetworks", "ic_settings_sim"], on=True)
    row("Data usage", ["ic_settings_data_usage"])
    row("More\u2026", ["__none__"], last=True)
    section("PERSONALISATION")
    row("Home", ["ic_settings_home"])
    row("Lock screen", ["ic_settings_lockscreen"])
    row("Themes", ["ic_settings_themes", "prd_ic_themepacks"])
    row("Status bar", ["ic_settings_system", "ic_settings_interface"], last=True)
    section("DEVICE")
    row("Sound", ["ic_settings_sound"])

    img.convert("RGB").resize((600, 1080), Image.LANCZOS).save(out, quality=88)


if __name__ == "__main__":
    main(*sys.argv[1:5])
