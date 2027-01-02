# vendor/candyos — the CandyOS vendor overlay

The overlay directory is registered as a build-time
`PRODUCT_PACKAGE_OVERLAYS` entry (appended after the LineageOS overlays in
`vendor/lineage/config/common.mk` by `patches/vendor-lineage/`, so it has the
higher priority) and ships:

* `frameworks/base/core/res/res/drawable{,-sw600dp,-sw720dp}-nodpi/default_wallpaper.*`
  — **the system default wallpaper**, from `assets/wallpapers/default.jpg`.
  It overrides the framework-res default (the KitKat 4.4 wallpaper the
  frameworks/base P8 patch installs as fallback) in all three density
  buckets, the same mechanism the LineageOS product overlay used before P28
  deleted its eight wallpaper entries from it.

  **These drawable buckets are GENERATED** by
  `scripts/candyos-gen-wallpapers.py` from `assets/wallpapers/` — never edit
  them directly; edit the wallpapers folder and re-run the script (a plain
  `candyos-sync.sh` re-runs it too). The generator removes and regenerates
  only the three drawable buckets, nothing else under `overlay/`.

* `frameworks/base/core/res/res/values/candyos_defaults.xml` — **hand-maintained
  framework defaults** (not touched by the generator). P39.1:
  `config_navBarInteractionMode = 0` — KitKat-style 3-button navigation, the
  only mode since gesture navigation was removed (2026-12-27; no gestural
  overlay is built, frameworks-base 0026), and
  `config_swipe_up_gesture_setting_available = false`, which hides Settings'
  System navigation screen.
  P16 Tier 3: `config_defaultSms = com.android.mms`, so the CyanogenMod 11 Messaging port
  (`apps/Messaging`) is the default SMS app on first boot; the user can still
  pick another in Default apps. Likewise `config_defaultBrowser = com.android.browser`
  for the CyanogenMod 11 Browser port (`apps/Browser`).

Every image in `assets/wallpapers/` (the default included) is additionally
bundled into the CandyOS Experience app (`apps/CandyExperience/res/`,
generated the same way) and listed by its **Wallpapers** screen, which
applies the picked image as the system and lock-screen wallpaper.

To change the wallpaper set: drop/remove/rename files in
`assets/wallpapers/` (the default is the single `default.<ext>` image, any
extension), then `scripts/candyos-gen-wallpapers.py [tree]` — or just
`candyos-sync.sh`, which regenerates and re-vendors it on every sync — and
commit the result.

## One phone only: `overlay-<codename>/`

`vendor/candyos/overlay-<codename>` (e.g. `overlay-rav`, the moto g8) is laid out like
`overlay/` and is added to that phone's builds only (`patches/vendor-lineage/0025`).
