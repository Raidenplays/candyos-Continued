# Candy Pop

CandyOS's example theme for the CyanogenMod 11 theme engine (Settings > Themes). It
uses every part of the engine, so it doubles as a template for making your own:

| Folder in `assets/` | What it changes |
| --- | --- |
| `overlays/android/res/values/colors.xml` | Pink in place of 4.4's Holo blue accents |
| `icons/res/` | A round candy backing composed behind every app icon (`appfilter.xml`: iconback, iconmask, iconupon, scale) |
| `wallpapers/`, `lockscreen/` | Candy-stripe home and lock screen wallpapers |
| `fonts/` | DejaVu Sans in place of Roboto |
| `ringtones/`, `notifications/`, `alarms/` | Short synthesised chimes |
| `bootanimation/bootanimation.zip` | A spinning lollipop |

Regenerate everything with `scripts/candyos-gen-theme-candypop.py` (Pillow, ffmpeg).

**Licence:** CC0 1.0. Free to use, modify, redistribute and rehost; no attribution
needed. The DejaVu fonts keep their own licence (see `LICENSE`).
