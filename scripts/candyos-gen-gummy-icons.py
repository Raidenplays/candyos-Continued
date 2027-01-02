#!/usr/bin/env python3
"""Candy Stripe's gummy icons: quick settings and Settings section icons, redrawn from
scratch in a puffy "gummy sweet" style - fat, rounded strokes and blobs, white, with a
soft shine along the top and a faint pink shade underneath so each one looks plump.

    python3 scripts/candyos-gen-gummy-icons.py

Writes them into apps/CandyStripeTheme/assets/overlays/ under CM11's names
(com.android.systemui ic_qs_*, com.android.settings ic_settings_*), over the automatic
gummy versions scripts/candyos-gen-theme-candystripe.py makes of the rest. Off states
are the same shapes in dim grey; "connected, no internet" levels are candy gold (where
KitKat used orange). Drawn on a 24-unit grid at 4x. CC0.
"""
import math
import os

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROBOTO = "/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto[wdth,wght].ttf"

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OV = os.path.join(ROOT, "apps", "CandyStripeTheme", "assets", "overlays")

WHITE = (255, 255, 255)
DIM = (150, 140, 146)
GOLD = (245, 184, 46)
MINT = (62, 201, 167)
PINK = (240, 110, 169)
S = 4          # supersampling


class Icon:
    """A 24x24-unit drawing: strokes and shapes in layers (bright / dim)."""

    def __init__(self, px):
        self.px = px
        self.u = px * S / 24.0
        self.layers = {}

    def _d(self, layer):
        if layer not in self.layers:
            self.layers[layer] = Image.new("L", (self.px * S, self.px * S), 0)
        return ImageDraw.Draw(self.layers[layer])

    def P(self, x, y):
        return (x * self.u, y * self.u)

    def line(self, pts, w=3.0, layer="on"):
        d = self._d(layer)
        pp = [self.P(*p) for p in pts]
        ww = w * self.u
        d.line(pp, fill=255, width=int(ww), joint="curve")
        for p in pp:
            d.ellipse([p[0] - ww / 2, p[1] - ww / 2, p[0] + ww / 2, p[1] + ww / 2], fill=255)

    def arc(self, cx, cy, r, a0, a1, w=3.0, layer="on"):
        pts = [(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)))
               for a in frange(a0, a1, 4)]
        self.line(pts, w, layer)

    def circle(self, cx, cy, r, layer="on", fill=True, w=3.0):
        if fill:
            self._d(layer).ellipse([*self.P(cx - r, cy - r), *self.P(cx + r, cy + r)], fill=255)
        else:
            self.arc(cx, cy, r, 0, 360, w, layer)

    def rrect(self, x0, y0, x1, y1, r, layer="on", fill=True, w=3.0):
        d = self._d(layer)
        if fill:
            d.rounded_rectangle([*self.P(x0, y0), *self.P(x1, y1)], radius=r * self.u, fill=255)
        else:
            d.rounded_rectangle([*self.P(x0, y0), *self.P(x1, y1)], radius=r * self.u,
                                outline=255, width=int(w * self.u))

    def ellipse(self, x0, y0, x1, y1, layer="on"):
        self._d(layer).ellipse([*self.P(x0, y0), *self.P(x1, y1)], fill=255)

    def pieslice(self, cx, cy, r, a0, a1, layer="on"):
        self._d(layer).pieslice([*self.P(cx - r, cy - r), *self.P(cx + r, cy + r)], a0, a1, fill=255)

    def text(self, cx, cy, txt, size, layer="on", weight=800):
        f = ImageFont.truetype(ROBOTO, int(size * self.u))
        try:
            f.set_variation_by_axes([weight, 100])
        except Exception:
            pass
        self._d(layer).text(self.P(cx, cy), txt, font=f, fill=255, anchor="mm")

    def poly(self, pts, layer="on"):
        self._d(layer).polygon([self.P(*p) for p in pts], fill=255)

    def cut(self, fn):
        """Erase: fn draws on a scratch icon whose marks are removed from every layer."""
        scratch = Icon(self.px)
        fn(scratch)
        if "on" not in scratch.layers:
            return
        m = scratch.layers["on"]
        for k in self.layers:
            self.layers[k] = ImageChops.subtract(self.layers[k], m)

    def render(self, on=WHITE, dim=DIM, off=False):
        big = self.px * S
        out = Image.new("RGBA", (big, big), (0, 0, 0, 0))
        order = [("dim", dim, 0.55), ("on", DIM if off else on, 0.75 if off else 1.0),
                 ("gold", DIM if off else GOLD, 0.75 if off else 1.0),
                 ("mint", DIM if off else MINT, 0.75 if off else 1.0),
                 ("pink", DIM if off else PINK, 0.75 if off else 1.0)]
        for name, col, op in order:
            if name not in self.layers:
                continue
            out = Image.alpha_composite(out, gummy_layer(self.layers[name], col, op, off or name == "dim"))
        # accents sit on the white: a thin dark line around them keeps them crisp
        return out.resize((self.px, self.px), Image.LANCZOS)


def frange(a, b, step):
    n = max(2, int(abs(b - a) / step) + 1)
    return [a + (b - a) * i / (n - 1) for i in range(n)]


def gummy_layer(mask, col, opacity, flat):
    """Round the mask's corners and shade it like a gummy sweet."""
    r = mask.filter(ImageFilter.GaussianBlur(S * 0.9)).point(
        lambda v: 0 if v < 100 else (255 if v > 155 else (v - 100) * 255 // 55))
    body = Image.new("RGBA", r.size, col + (0,))
    body.putalpha(r.point(lambda v: int(v * opacity)))
    if flat:
        return body
    off = S * 2
    lower = ImageChops.subtract(r, ImageChops.offset(r, 0, -off))
    upper = ImageChops.subtract(r, ImageChops.offset(r, 0, off))
    shade = Image.new("RGBA", r.size, (200, 60, 130, 0))
    shade.putalpha(lower.filter(ImageFilter.GaussianBlur(S * 1.2)).point(lambda v: v * 90 // 255))
    shine = Image.new("RGBA", r.size, (255, 255, 255, 0))
    shine.putalpha(ImageChops.multiply(upper.filter(ImageFilter.GaussianBlur(S)), r)
                   .point(lambda v: v * 120 // 255))
    out = Image.alpha_composite(body, shade)
    out = Image.alpha_composite(out, shine)
    out.putalpha(ImageChops.multiply(out.getchannel("A"), r.point(lambda v: 255 if v else 0)))
    return out


# ---- shapes ---------------------------------------------------------------------

def wifi(i, level=4, layer="on", rest="dim"):
    # a fan of fat arcs with a dot, from the bottom centre
    for k, rad in enumerate((15.5, 11, 6.5)):
        lv = 4 - k
        i.arc(12, 20.5, rad, 225, 315, 3.2, layer if level >= lv else rest)
    i.circle(12, 19.2, 2.3, ("mint" if layer == "on" else layer) if level >= 1 else rest)


def signal(i, level=4, layer="on", rest="dim"):
    for k in range(4):
        x = 5 + k * 4.5
        top = 18 - (k + 1) * 3.2
        lit = layer if level > k else rest
        if lit == "on" and k == level - 1:
            lit = "mint"
        i.rrect(x - 1.5, top, x + 1.5, 19.5, 1.5, lit)


def bluetooth(i, layer="on", dots=False):
    i.line([(7.5, 8), (16, 15.5), (12, 19.5), (12, 4.5), (16, 8.5), (7.5, 16)], 2.6, layer)
    if dots:
        i.circle(4.5, 12, 1.5, "mint")
        i.circle(19.5, 12, 1.5, "mint")


def pin(i, layer="on"):
    i.circle(12, 9.5, 6.2, layer)
    i.poly([(6.6, 12), (17.4, 12), (12, 21)], layer)
    i.cut(lambda c: c.circle(12, 9.5, 2.3))
    i.circle(12, 9.5, 2.0, "gold")


def plane(i, layer="on"):
    i.line([(12, 3.5), (12, 18.5)], 3.2, layer)
    i.line([(4, 13.5), (12, 9), (20, 13.5)], 3.0, layer)
    i.line([(8.5, 20), (12, 18), (15.5, 20)], 2.6, layer)


def gear(i, layer="on", cx=12, cy=12, r=6.0):
    # chunky square-ish teeth (the gummy rounding softens them) around a fat ring
    for k in range(8):
        a = math.radians(k * 45)
        ca, sa = math.cos(a), math.sin(a)
        px, py = -sa, ca
        w0, w1, r0, r1 = 2.0, 1.6, r - 1, r + 3.2
        i.poly([(cx + ca * r0 + px * w0, cy + sa * r0 + py * w0),
                (cx + ca * r1 + px * w1, cy + sa * r1 + py * w1),
                (cx + ca * r1 - px * w1, cy + sa * r1 - py * w1),
                (cx + ca * r0 - px * w0, cy + sa * r0 - py * w0)], layer)
    i.circle(cx, cy, r + 0.3, layer)
    i.cut(lambda c: c.circle(cx, cy, r * 0.45))
    i.circle(cx, cy, r * 0.3, "gold")


def sun(i, layer="on", letter=True):
    for k in range(8):
        a = math.radians(k * 45 + 22.5)
        i.line([(12 + 6.5 * math.cos(a), 12 + 6.5 * math.sin(a)),
                (12 + 9 * math.cos(a), 12 + 9 * math.sin(a))], 2.4, layer)
    i.circle(12, 12, 5.6, "gold")
    if letter:
        i.cut(lambda c: (c.line([(9.8, 14.6), (12, 9.2), (14.2, 14.6)], 1.5),
                         c.line([(10.6, 12.8), (13.4, 12.8)], 1.3)))


def clock(i, layer="on"):
    i.circle(12, 13, 7.3, layer, fill=False, w=2.8)
    i.line([(12, 9.2), (12, 13), (14.8, 14.8)], 2.4, "gold" if layer == "on" else layer)


def alarm(i, layer="on"):
    clock(i, layer)
    i.arc(5.5, 6, 2.6, 180, 300, 2.4, "gold")
    i.arc(18.5, 6, 2.6, 240, 360, 2.4, "gold")


def torch(i, layer="on"):
    i.rrect(9, 11, 15, 21, 2.2, layer)
    i.poly([(6, 4), (18, 4), (15.6, 11.5), (8.4, 11.5)], "gold" if layer == "on" else layer)
    i.cut(lambda c: c.circle(12, 15.5, 1.3))


def tag(i, layer="on"):     # NFC: a rounded chip with waves cut out of it
    i.rrect(4, 4, 20, 20, 5, layer)
    i.cut(lambda c: (c.circle(9, 12, 1.6), c.arc(9, 12, 4.2, 300, 420, 1.8),
                     c.arc(9, 12, 7.2, 310, 410, 1.8)))


def person(i, layer="on", cx=12, scale=1.0):
    i.circle(cx, 8.5, 3.8 * scale, layer)
    i.rrect(cx - 6.5 * scale, 13.5, cx + 6.5 * scale, 20.5, 4 * scale,
            "mint" if layer == "on" else layer)


def bell(i, layer="on"):
    i.rrect(6.5, 6, 17.5, 17, 5, layer)
    i.rrect(4.5, 14.5, 19.5, 17.5, 1.5, layer)
    i.circle(12, 19.3, 1.8, "gold")
    i.circle(12, 4.6, 1.4, layer)


def phone(i, layer="on"):
    i.rrect(7, 3, 17, 21, 2.8, layer, fill=False, w=2.6)
    i.circle(12, 17.6, 1.2, layer)


def rotate(i, layer="on"):
    phone(i, layer)
    i.arc(12, 12, 10, 190, 250, 2.2, "gold")
    i.arc(12, 12, 10, 10, 70, 2.2, "gold")


def padlock(i, layer="on", open_=False):
    i.rrect(5.5, 11, 18.5, 20.5, 2.8, layer)
    sh = "gold" if layer == "on" else layer
    if open_:
        i.arc(15.5, 8.5, 3.8, 180, 360, 2.6, sh)
        i.line([(11.7, 8.5), (11.7, 11)], 2.6, sh)
    else:
        i.arc(12, 9, 4.2, 180, 360, 2.6, sh)
        i.line([(7.8, 9), (7.8, 11)], 2.6, sh)
        i.line([(16.2, 9), (16.2, 11)], 2.6, sh)
    i.cut(lambda c: c.circle(12, 15.6, 1.4))


def sync(i, layer="on"):
    i.arc(12, 12, 7, 200, 340, 2.8, layer)
    i.arc(12, 12, 7, 20, 160, 2.8, layer)
    i.poly([(17.5, 7.5), (21, 11), (16, 12)], "gold")
    i.poly([(6.5, 16.5), (3, 13), (8, 12)], "gold")


def speaker(i, layer="on", waves=2):
    i.poly([(4, 9.5), (8, 9.5), (13, 5), (13, 19), (8, 14.5), (4, 14.5)], layer)
    if waves >= 1:
        i.arc(13, 12, 3.6, 300, 420, 2.2, "mint")
    if waves >= 2:
        i.arc(13, 12, 7, 305, 415, 2.2, "mint")


def vibrate(i, layer="on"):
    i.rrect(8, 4, 16, 20, 2.2, layer)
    for x in (4.5, 19.5):
        i.line([(x, 8.5), (x, 15.5)], 2.0, layer)


def slash(i):
    i.cut(lambda c: c.line([(3, 3), (21, 21)], 5.2))
    i.line([(4.5, 4.5), (19.5, 19.5)], 2.6, "on")


def moon(i, layer="on"):
    i.circle(12, 12, 8, "gold" if layer == "on" else layer)
    i.cut(lambda c: c.circle(16, 9, 7))


def camera(i, layer="on"):
    i.rrect(3.5, 7.5, 20.5, 19, 3, layer)
    i.rrect(8, 5, 16, 9, 1.5, layer)
    i.cut(lambda c: c.circle(12, 13.2, 3.8))
    i.circle(12, 13.2, 2.4, "mint")


def bug(i, layer="on"):
    i.rrect(8, 8, 16, 19.5, 4, layer)
    i.circle(12, 6.8, 2.8, layer)
    for y in (10.5, 14, 17.5):
        i.line([(4.5, y - 1), (8, y)], 2.0, layer)
        i.line([(19.5, y - 1), (16, y)], 2.0, layer)


def hotspot(i, layer="on"):
    i.circle(12, 13, 2.2, "mint")
    i.arc(12, 13, 5, 200, 340, 2.4, layer)
    i.arc(12, 13, 8.5, 205, 335, 2.4, layer)
    i.line([(12, 15), (12, 20)], 2.4, layer)


def timer(i, layer="on"):
    i.circle(12, 13, 7.3, layer, fill=False, w=2.8)
    i.line([(12, 13), (12, 9)], 2.4, "gold")
    i.line([(9.5, 3.5), (14.5, 3.5)], 2.4, layer)


def heads_up(i, layer="on"):
    i.rrect(4, 4, 20, 20, 3, layer, fill=False, w=2.4)
    i.rrect(6.5, 6.5, 17.5, 11, 1.5, layer)


# ---- Settings-only shapes ---------------------------------------------------------

def pie(i):
    i.pieslice(11.2, 12.8, 8, 0, 270)
    i.pieslice(13, 11, 7.6, 270, 360, "gold")


def house(i):
    i.poly([(3.5, 12), (12, 4), (20.5, 12)])
    i.rrect(6, 10.5, 18, 20, 2)
    i.cut(lambda c: c.rrect(10.3, 14, 13.7, 21, 1.5))
    i.rrect(10.8, 14.5, 13.2, 20, 1.2, "gold")


def battery(i):
    i.rrect(7, 5, 17, 21, 2.5, fill=False, w=2.4)
    i.rrect(10, 2.5, 14, 5.5, 1)
    i.rrect(9.4, 11, 14.6, 18.6, 1.2, "mint")


def storage(i):
    for y, l in ((5, "on"), (10.5, "gold"), (16, "on")):
        i.rrect(4.5, y, 19.5, y + 4, 2, l)


def apps_grid(i):
    cols = ["on", "gold", "on", "mint", "on", "pink", "on", "gold", "mint"]
    for k, (y, x) in enumerate([(y, x) for y in (6, 12, 18) for x in (6, 12, 18)]):
        i.circle(x, y, 2.3, cols[k])


def shield(i):
    i.poly([(12, 3), (19.5, 6), (19, 13), (12, 21), (5, 13), (4.5, 6)])
    i.cut(lambda c: c.line([(8.6, 12), (11, 14.4), (15.6, 9.4)], 2.6))
    i.line([(8.6, 12), (11, 14.4), (15.6, 9.4)], 1.8, "mint")


def eye(i):
    i.ellipse(2.5, 6, 21.5, 18)
    i.cut(lambda c: c.ellipse(5.5, 8.6, 18.5, 15.4))
    i.circle(12, 12, 3.2, "mint")


def key(i):
    i.circle(8, 12, 4.5, "gold")
    i.cut(lambda c: c.circle(7, 12, 1.5))
    i.line([(12, 12), (20.5, 12)], 2.8)
    i.line([(17, 12), (17, 15.5)], 2.4)
    i.line([(20, 12), (20, 15)], 2.4)


def globe(i):
    i.circle(12, 12, 8, fill=False, w=2.4)
    i.arc(12, 12, 8, 0, 0, 2.4)
    i.line([(4.5, 12), (19.5, 12)], 2.0, "mint")
    i.arc(18, 12, 8, 130, 230, 2.0, "mint")
    i.arc(6, 12, 8, 310, 410, 2.0, "mint")


def access(i):
    i.circle(12, 4.8, 2.2, "gold")
    i.line([(4.5, 8.5), (12, 9.8), (19.5, 8.5)], 2.6)
    i.line([(12, 9.8), (12, 14)], 2.8)
    i.line([(8.5, 20.5), (12, 14), (15.5, 20.5)], 2.6)


def cloud(i):
    i.circle(8.5, 14, 4.2)
    i.circle(13, 10.5, 5.4)
    i.circle(17, 14.2, 3.8)
    i.rrect(5, 14, 19.5, 18.2, 2)
    i.line([(12, 18.5), (12, 11.5)], 2.0, "mint")
    i.line([(9.8, 13.6), (12, 11.4), (14.2, 13.6)], 2.0, "mint")


def brackets(i):
    i.line([(9, 6), (4.5, 12), (9, 18)], 2.8)
    i.line([(15, 6), (19.5, 12), (15, 18)], 2.8, "mint")


def info(i):
    i.circle(12, 12, 8.5, fill=False, w=2.6)
    i.circle(12, 8, 1.8, "gold")
    i.line([(12, 11), (12, 16.5)], 2.8)


def gauge(i):
    i.arc(12, 14, 8, 180, 360, 3)
    i.line([(12, 14), (16.5, 9)], 2.6, "gold")
    i.circle(12, 14, 2, "gold")


def two_people(i):
    person(i, "on", 8.5, 0.8)
    i.circle(16, 8.5, 3.0, "gold")
    i.rrect(10.8, 13.5, 21.2, 20.5, 3.2, "gold")


def nav_buttons(i):
    i.poly([(3.5, 12), (8.5, 8), (8.5, 16)])
    i.rrect(10, 8.5, 14, 15.5, 1.5, "gold")
    i.rrect(15.5, 8.5, 20.5, 15.5, 1.5, fill=False, w=2.0)


def swipe(i):
    i.line([(5, 15), (17, 15)], 2.6)
    i.poly([(16, 11.5), (20.5, 15), (16, 18.5)])
    i.circle(5.5, 9, 2.6, "gold")


def card(i):
    i.rrect(3.5, 6, 20.5, 18, 2.5)
    i.cut(lambda c: c.rrect(3, 9, 21, 11, 0.1))
    i.cut(lambda c: c.rrect(6, 13.5, 11, 15.5, 0.5))
    i.rrect(3.5, 9, 20.5, 11, 0.1, "gold")


def palette(i):     # Themes
    i.ellipse(3, 4, 21, 20)
    i.cut(lambda c: (c.circle(8, 10, 2.1), c.circle(12.5, 7.8, 2.1), c.circle(16.5, 10.5, 2.1),
                     c.circle(14.5, 16.5, 2.6)))
    i.circle(8, 10, 1.7, "pink")
    i.circle(12.5, 7.8, 1.7, "gold")
    i.circle(16.5, 10.5, 1.7, "mint")


def display(i):
    i.rrect(4, 5, 20, 16, 2.5, fill=False, w=2.4)
    i.line([(9, 19.5), (15, 19.5)], 2.4, "gold")
    i.line([(12, 16), (12, 19.5)], 2.4, "gold")
    i.circle(12, 10.5, 2.4, "mint")


def calendar_clock(i):
    clock(i)


def screen_sun(i):
    sun(i, letter=False)


# ---- what gets drawn, under which name ----------------------------------------------

def qs_icons():
    out = {}

    def add(name, fn, **kw):
        out["ic_qs_" + name] = (fn, kw)

    for lv in range(5):
        add(f"wifi_{lv}", lambda i, lv=lv: wifi(i, lv, "gold"))
        add(f"signal_{lv}", lambda i, lv=lv: signal(i, lv, "gold"))
        add(f"signal_full_{lv}", lambda i, lv=lv: signal(i, lv))
    for lv in range(1, 5):
        add(f"wifi_full_{lv}", lambda i, lv=lv: wifi(i, lv))
    add("wifi_no_network", lambda i: wifi(i, 0, rest="dim"))
    add("signal_no_signal", lambda i: signal(i, 0))
    add("airplane_on", plane)
    add("airplane_off", plane, off=True)
    add("bluetooth_on", lambda i: bluetooth(i, dots=True))
    add("bluetooth_not_connected", bluetooth)
    add("bluetooth_off", bluetooth, off=True)
    add("location_on", pin)
    add("location_lowpower", pin)
    add("location_off", pin, off=True)
    add("settings", gear)
    add("brightness_auto_on", sun)
    add("brightness_auto_off", lambda i: sun(i, letter=False))
    add("alarm_on", alarm)
    add("torch_on", torch)
    add("torch_off", torch, off=True)
    add("nfc_on", tag)
    add("nfc_off", tag, off=True)
    add("default_user", person)
    add("auto_rotate", rotate)
    add("rotation_locked", lambda i: (phone(i), padlock_small(i)))
    add("ring_on", lambda i: speaker(i, waves=2))
    add("ring_off", lambda i: (speaker(i, waves=0), slash(i)))
    add("vibrate_on", vibrate)
    add("ring_vibrate_on", lambda i: (speaker(i, waves=1),))
    add("sync_on", sync)
    add("sync_off", sync, off=True)
    add("lock_screen_on", padlock)
    add("lock_screen_off", lambda i: padlock(i, open_=True), off=True)
    add("screen_timeout_on", timer)
    add("sleep", moon)
    add("quiet_hours_on", moon)
    add("quiet_hours_off", moon, off=True)
    add("camera", camera)
    add("bug_report", bug)
    add("wifi_ap_on", hotspot)
    add("wifi_ap_off", hotspot, off=True)
    add("heads_up_on", heads_up)
    add("heads_up_off", heads_up, off=True)
    # network types and the rest of the tiles you can add
    for t, txt in (("2g3g_on", "2G3G"), ("2g_on", "2G"), ("3g_on", "3G")):
        add(t, lambda i, txt=txt: badge(i, txt))
    add("lte_on", lambda i: badge(i, "LTE"))
    add("lte_off", lambda i: badge(i, "LTE"), off=True)
    for t, txt in (("1x", "1X"), ("3g", "3G"), ("4g", "4G"), ("e", "E"), ("g", "G"), ("h", "H"),
                   ("hp", "H+"), ("lte", "LTE")):
        add(f"signal_full_{t}", lambda i, txt=txt: signal_typed(i, txt))
    add("signal_data_off", data_off)
    add("cast_available", lambda i: cast(i, 0))
    add("cast_connected", lambda i: cast(i, 2))
    for k in range(3):     # the "connecting" animation's frames
        add(f"cast_connecting_{k}", lambda i, k=k: cast_step(i, k))
    add("compass_on", compass)
    add("compass_off", lambda i: compass(i, "dim"), off=True)
    add("ime", keyboard)
    add("network_adb_on", adb)
    add("network_adb_off", lambda i: adb(i, "dim"), off=True)
    add("perf_profile_bal", gauge)
    add("perf_profile_pwrsv", leaf)
    add("profiles", profiles)
    add("quiet_hours_on_timed", quiet_timed)
    add("quiet_hours_off_timed", quiet_timed, off=True)
    add("unexpected_network", wifi_alert)
    add("usb_tether_on", usb)
    add("usb_tether_connected", usb)
    add("usb_tether_off", lambda i: usb(i, "dim"), off=True)
    for lv in range(5):
        add(f"volume_{lv}", lambda i, lv=lv: volume(i, lv))
    # CandyOS's own "Android panel" tile (its icon has CandyOS's name, not a CM11 one)
    out["candyshade_ic_qs_system_panel"] = (system_panel, {})
    return out


def badge(i, txt, layer="on"):
    """A network type (2G, 3G, LTE...) as a gummy rounded tag with the letters cut out."""
    i.rrect(3, 6.5, 21, 17.5, 4.5, layer)
    size = 9 if len(txt) <= 2 else (7 if len(txt) == 3 else 5.4)
    i.cut(lambda c: c.text(12, 12.2, txt, size))


def signal_typed(i, txt):
    signal(i, 4)
    i.cut(lambda c: c.rrect(1, 1, 12.5, 10.5, 2))
    i.rrect(1.8, 1.8, 11.7, 9.7, 2.5, "gold")
    i.cut(lambda c: c.text(6.75, 5.9, txt, 5.6 if len(txt) <= 2 else 4.2))


def cast(i, level=2):
    i.rrect(4, 5, 20, 18, 2.5, fill=False, w=2.4)
    i.cut(lambda c: c.rrect(2, 12.5, 11, 20, 0.5))
    col = "mint" if level == 2 else "on"
    i.circle(4.6, 18.4, 1.7, col)
    i.arc(4.2, 18.8, 4.5, 270, 360, 2.0, col)
    i.arc(4.2, 18.8, 8, 270, 360, 2.0, col)


def cast_step(i, k):
    i.rrect(4, 5, 20, 18, 2.5, fill=False, w=2.4)
    i.cut(lambda c: c.rrect(2, 12.5, 11, 20, 0.5))
    i.circle(4.6, 18.4, 1.7, "mint" if k >= 0 else "on")
    i.arc(4.2, 18.8, 4.5, 270, 360, 2.0, "mint" if k >= 1 else "on")
    i.arc(4.2, 18.8, 8, 270, 360, 2.0, "mint" if k >= 2 else "on")


def compass(i, layer="on"):
    i.circle(12, 12, 8.5, layer, fill=False, w=2.4)
    i.poly([(12, 5), (14.4, 12), (9.6, 12)], "pink" if layer == "on" else layer)
    i.poly([(12, 19), (14.4, 12), (9.6, 12)], layer)
    i.circle(12, 12, 1.3, "gold" if layer == "on" else layer)


def keyboard(i):
    i.rrect(2.5, 6, 21.5, 18, 3)
    for y in (9, 12):
        for x in (6, 9.3, 12.6, 15.9, 19.2):
            i.cut(lambda c, x=x, y=y: c.rrect(x - 1.1, y - 1, x + 1.1, y + 1, 0.5))
    i.cut(lambda c: c.rrect(7.5, 14.3, 16.5, 16, 0.8))
    i.rrect(8, 14.7, 16, 15.6, 0.4, "mint")


def adb(i, layer="on"):
    brackets(i) if layer == "on" else None
    if layer != "on":
        i.line([(9, 6), (4.5, 12), (9, 18)], 2.8, layer)
        i.line([(15, 6), (19.5, 12), (15, 18)], 2.8, layer)
    i.arc(12, 16, 3.5, 225, 315, 1.8, "gold" if layer == "on" else layer)
    i.circle(12, 15.2, 1.2, "gold" if layer == "on" else layer)


def leaf(i):     # power save: a battery with a little mint charge and a leaf vein
    i.rrect(7, 5, 17, 21, 2.5, fill=False, w=2.4)
    i.rrect(10, 2.5, 14, 5.5, 1)
    i.rrect(9.4, 15.5, 14.6, 18.6, 1.2, "mint")
    i.line([(10, 13), (14, 9)], 1.6, "mint")


def profiles(i):
    i.rrect(3.5, 5, 20.5, 19, 3)
    i.cut(lambda c: (c.circle(9, 10.5, 2.4), c.rrect(5.5, 13.8, 12.5, 17, 1.6)))
    i.line([(14.5, 10), (18, 10)], 1.6, "gold")
    i.line([(14.5, 13.8), (18, 13.8)], 1.6, "mint")


def quiet_timed(i, off=False):
    moon(i)
    i.cut(lambda c: c.circle(17.5, 17.5, 5.5))
    i.circle(17.5, 17.5, 4.3, "on", fill=False, w=1.8)
    i.line([(17.5, 15.4), (17.5, 17.6), (19, 18.6)], 1.5, "on")


def wifi_alert(i):
    wifi(i, 4, "gold")
    i.cut(lambda c: c.rrect(15, 11, 23, 23, 2.5))
    i.rrect(17.6, 12.2, 20.4, 18.8, 1.4, "pink")
    i.circle(19, 21.2, 1.5, "pink")


def usb(i, layer="on"):
    i.line([(12, 20), (12, 5)], 2.6, layer)
    i.poly([(12, 2.5), (14.8, 6.5), (9.2, 6.5)], layer)
    i.line([(12, 15), (7, 11.5), (7, 9)], 2.2, layer)
    i.line([(12, 13), (17, 10), (17, 8)], 2.2, layer)
    i.circle(7, 8.2, 1.8, "mint" if layer == "on" else layer)
    i.rrect(15.5, 6, 18.5, 9, 0.6, "gold" if layer == "on" else layer)
    i.circle(12, 20, 2.2, layer)


def volume(i, lv):
    speaker(i, waves=0)
    if lv == 0:
        i.cut(lambda c: c.line([(14, 8), (21, 16)], 3.2))
        i.line([(15, 9), (20, 15)], 2.0, "pink")
        i.line([(20, 9), (15, 15)], 2.0, "pink")
        return
    for k in range(4):
        i.arc(13, 12, 2.6 + k * 2.2, 305, 415, 1.6, "mint" if k < lv else "dim")


def data_off(i):
    signal(i, 0)
    i.cut(lambda c: c.line([(3, 3), (21, 21)], 5))
    i.line([(4.5, 4.5), (19.5, 19.5)], 2.6, "pink")


def system_panel(i):     # the "Android panel" tile: a 2x2 grid of candy tiles
    for (x, y), col in zip(((4, 4), (13, 4), (4, 13), (13, 13)), ("on", "pink", "gold", "mint")):
        i.rrect(x, y, x + 7, y + 7, 2.2, col)


def headphones(i, mic=False):
    i.arc(12, 13, 7.5, 180, 360, 2.6)
    i.rrect(3.5, 12.5, 8, 20, 2.2, "mint")
    i.rrect(16, 12.5, 20.5, 20, 2.2, "mint")
    if mic:
        i.line([(18, 19.5), (18, 21.5), (13, 21.5)], 1.6)
        i.circle(12.2, 21.5, 1.3, "gold")


def dnd(i):
    i.circle(12, 12, 8.5, "pink")
    i.cut(lambda c: c.rrect(7, 10.6, 17, 13.4, 1.4))


def data_saver(i):
    i.circle(12, 12, 8, fill=False, w=2.6)
    i.line([(12, 8), (12, 16)], 2.2, "mint")
    i.line([(8, 12), (16, 12)], 2.2, "mint")


def statusbar_icons():
    """Status bar icons (Android 17's names): the same gummy drawings, for the bar."""
    sysui = {
        "stat_sys_alarm": (alarm, {}),
        "stat_sys_alarm_dim": (alarm, {"off": True}),
        "stat_sys_data_bluetooth_connected": (lambda i: bluetooth(i, dots=True), {}),
        "stat_sys_data_saver": (data_saver, {}),
        "stat_sys_dnd": (dnd, {}),
        "stat_sys_headset": (headphones, {}),
        "stat_sys_headset_mic": (lambda i: headphones(i, mic=True), {}),
        "stat_sys_hotspot": (hotspot, {}),
        "stat_sys_ringer_silent": (lambda i: (speaker(i, waves=0), slash_pink(i)), {}),
        "stat_sys_ringer_vibrate": (vibrate, {}),
        "stat_sys_rotate_portrait": (rotate, {}),
        "stat_sys_rotate_landscape": (rotate, {}),
        "stat_sys_vpn_ic": (key, {}),
    }
    # Wi-Fi: both of Android 17's icon sets (the flag-gated 4-step one too); gold when
    # connected without internet
    for lv in range(5):
        sysui[f"ic_no_internet_wifi_signal_{lv}"] = (lambda i, lv=lv: wifi(i, lv, "gold"), {})
    for k, lv in enumerate((0, 1, 2, 4)):
        sysui[f"ic_wifi_{k}"] = (lambda i, lv=lv: wifi(i, lv), {})
        sysui[f"ic_wifi_{k}_error"] = (lambda i, lv=lv: wifi(i, lv, "gold"), {})
    android = {f"ic_wifi_signal_{lv}": (lambda i, lv=lv: wifi(i, lv), {}) for lv in range(5)}
    return sysui, android


def slash_pink(i):
    i.cut(lambda c: c.line([(3, 3), (21, 21)], 3.8))
    i.line([(4.5, 4.5), (19.5, 19.5)], 2.6, "pink")


def padlock_small(i):
    i.cut(lambda c: c.rrect(12, 11, 22, 22, 2))
    i.rrect(13.5, 15.5, 20.5, 21, 1.5)
    i.arc(17, 15.5, 2.3, 180, 360, 1.8)


def settings_icons():
    m = {
        "wireless": lambda i: wifi(i, 4),
        "bluetooth2": lambda i: bluetooth(i, dots=True),
        "mobilenetworks": lambda i: signal(i, 4),
        "data_usage": pie,
        "display": display,
        "sound": lambda i: speaker(i, waves=2),
        "battery": battery,
        "storage": storage,
        "applications": apps_grid,
        "home": house,
        "lockscreen": padlock,
        "security": shield,
        "location": pin,
        "privacy": eye,
        "passwords": key,
        "language": globe,
        "accessibility": access,
        "backup": cloud,
        "date_time": clock,
        "development": brackets,
        "about": info,
        "system": gear,
        "performance": gauge,
        "profiles": person,
        "multiuser": two_people,
        "buttons": nav_buttons,
        "gestures": swipe,
        "nfc_payment": card,
        "priority_modes": bell,
        "themes": palette,
    }
    return {"ic_settings_" + k: (fn, {}) for k, fn in m.items()}


def draw(fn, px, off=False):
    i = Icon(px)
    fn(i)
    return i.render(off=off)


def main():
    n = 0
    sb_sysui, sb_android = statusbar_icons()
    targets = [("com.android.systemui", qs_icons(), [("xxhdpi", 96)]),
               ("com.android.settings", settings_icons(), [("xhdpi", 64), ("xxhdpi", 96)]),
               # status bar icons are about 20dp: 60 px at xxhdpi
               ("com.android.systemui", sb_sysui, [("xxhdpi", 60)]),
               ("android", sb_android, [("xxhdpi", 60)])]
    for pkg, icons, dens in targets:
        for d, px in dens:
            out = os.path.join(OV, pkg, "res", "drawable-" + d)
            os.makedirs(out, exist_ok=True)
            for name, (fn, kw) in icons.items():
                draw(fn, px, kw.get("off", False)).save(os.path.join(out, name + ".png"), optimize=True)
                n += 1
    print(f"candyos: {n} gummy icons drawn")


if __name__ == "__main__":
    main()
