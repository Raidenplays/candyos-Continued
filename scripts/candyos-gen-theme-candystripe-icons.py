#!/usr/bin/env python3
"""Candy Stripe's icons: CandyOS's own stock (KitKat/CM11) app icons, recoloured in
candy colours - blues become candy pink, greens mint, yellows and oranges gold, reds
raspberry and purples plum - keeping each icon's shape, shading and highlights.

    python3 scripts/candyos-gen-theme-candystripe-icons.py

Writes apps/CandyStripeTheme/assets/icons/ in CyanogenMod 11's icon-pack layout:
res/xml/appfilter.xml (component -> drawable) and res/drawable-xxhdpi/<name>.png.
The source icons are the apps' own (apps/*, the Settings donor icon, Aurora's CandyOS
icon); the recoloured copies are CC0 like the rest of Candy Stripe.
"""
import glob
import os
import re
import shutil
import xml.etree.ElementTree as ET

import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "apps", "CandyStripeTheme", "assets", "icons")
A = "{http://schemas.android.com/apk/res/android}"
SIZE = 144  # xxhdpi launcher icon

# extra icons that don't live in an apps/ manifest: component -> source png
EXTRA = {
    "com.android.settings/com.android.settings.Settings":
        "reference/donor-icons/settings/mipmap-xxhdpi/ic_launcher_settings.png",
    "com.aurora.store/com.aurora.store.ComposeActivity":
        "vendor/partner_gms/microg/icons/CandyIconAurora/res/drawable-xxhdpi/candy_kitkat_icon.png",
}

# Trebuchet's launcher entries are debug tools, not apps
SKIP = {"com.android.launcher3"}

# hue ranges (degrees) -> candy hue, and a saturation boost
CANDY = [
    ((170, 265), 332, 1.15),   # blue, cyan   -> candy pink
    ((265, 330), 305, 1.10),   # purple       -> plum
    ((58, 170), 165, 1.05),    # green (yellow-green too) -> mint
    ((15, 58), 42, 1.10),      # yellow, orange -> gold
    ((330, 375), 345, 1.10),   # red, magenta -> raspberry
]


def launcher_icons():
    found = {}
    for man in sorted(glob.glob(os.path.join(ROOT, "apps", "*", "AndroidManifest.xml"))):
        appdir = os.path.dirname(man)
        try:
            root = ET.parse(man).getroot()
        except ET.ParseError:
            continue
        pkg, app = root.get("package"), root.find("application")
        if app is None or not pkg:
            continue
        for act in list(app.findall("activity")) + list(app.findall("activity-alias")):
            launcher = any(c.get(A + "name") == "android.intent.category.LAUNCHER"
                           for f in act.findall("intent-filter") for c in f.findall("category"))
            if not launcher:
                continue
            name = act.get(A + "name")
            cls = pkg + name if name.startswith(".") else (name if "." in name else pkg + "." + name)
            icon = act.get(A + "icon") or app.get(A + "icon")
            if not icon or not icon.startswith("@"):
                continue
            kind, res = icon[1:].split("/")
            png = best_png(appdir, kind, res)
            if png and pkg not in SKIP:
                found[f"{pkg}/{cls}"] = png
    for comp, rel in EXTRA.items():
        p = os.path.join(ROOT, rel)
        if os.path.exists(p):
            found[comp] = p
    return found


def best_png(appdir, kind, res):
    for dens in ("xxxhdpi", "xxhdpi", "xhdpi", "hdpi", "mdpi"):
        for d in glob.glob(os.path.join(appdir, "res", f"{kind}-{dens}*", f"{res}.png")):
            return d
    return None


def candy(img):
    rgba = np.asarray(img.convert("RGBA")).astype(np.float32) / 255
    rgb, a = rgba[..., :3], rgba[..., 3:]
    mx, mn = rgb.max(-1), rgb.min(-1)
    v, c = mx, mx - mn
    s = np.where(mx > 0, c / np.maximum(mx, 1e-6), 0)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    h = np.zeros_like(mx)
    m = c > 1e-6
    h = np.where(m & (mx == r), ((g - b) / np.maximum(c, 1e-6)) % 6, h)
    h = np.where(m & (mx == g), (b - r) / np.maximum(c, 1e-6) + 2, h)
    h = np.where(m & (mx == b), (r - g) / np.maximum(c, 1e-6) + 4, h)
    h = h * 60
    hh = np.where(h < 15, h + 360, h)
    nh, ns = h.copy(), s.copy()
    for (lo, hi), target, boost in CANDY:
        sel = (hh >= lo) & (hh < hi) & (s > 0.3) & (v > 0.15)
        nh = np.where(sel, target, nh)
        ns = np.where(sel, np.clip(s * boost, 0, 1), ns)
    # HSV -> RGB
    hp = (nh % 360) / 60
    cc = v * ns
    x = cc * (1 - np.abs(hp % 2 - 1))
    z = np.zeros_like(hp)
    i = np.floor(hp).astype(int) % 6
    rr = np.choose(i, [cc, x, z, z, x, cc])
    gg = np.choose(i, [x, cc, cc, x, z, z])
    bb = np.choose(i, [z, z, x, cc, cc, x])
    out = np.stack([rr, gg, bb], -1) + (v - cc)[..., None]
    return Image.fromarray((np.concatenate([np.clip(out, 0, 1), a], -1) * 255).astype(np.uint8), "RGBA")


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    dd = os.path.join(OUT, "res", "drawable-xxhdpi")
    os.makedirs(dd)
    os.makedirs(os.path.join(OUT, "res", "xml"))
    items = []
    for comp, png in sorted(launcher_icons().items()):
        name = "candy_" + re.sub(r"[^a-z0-9]+", "_", comp.lower()).strip("_")
        img = Image.open(png).convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
        candy(img).save(os.path.join(dd, name + ".png"), optimize=True)
        items.append(f'    <item component="ComponentInfo{{{comp}}}" drawable="{name}" />')
    with open(os.path.join(OUT, "res", "xml", "appfilter.xml"), "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                "<!-- Candy Stripe: CandyOS's stock icons in candy colours "
                "(scripts/candyos-gen-theme-candystripe-icons.py) -->\n<resources>\n"
                + "\n".join(items) + "\n</resources>\n")
    print(f"candyos: {len(items)} candy icons in {os.path.relpath(OUT, ROOT)}")


if __name__ == "__main__":
    main()
