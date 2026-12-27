# CyanogenMod 11 settings parity

Raiden's direction (2026-12-26): every setting CM11 had must exist in CandyOS. Where
LineageOS 24 already has an equivalent, CandyOS uses it. Where it doesn't, CandyOS builds
one that does the same job.

Sources compared:
- CM11's Settings: cm-11.0 `res/xml`, CM's screens.
- LineageOS 24: Settings and LineageParts (`lineage-24.0`).

Legend:
- ✅ equivalent exists (where).
- 🟡 partly there (what's missing).
- ❌ missing; to build.
- ⛔ can't exist on Android 17 (why).

"SystemUI" means the work is a CandyOS patch to frameworks/base SystemUI. Like any
Settings or SystemUI patch, it's only compile-tested and device-tested in the ROM build.

## Buttons (CM11 ButtonSettings)

| CM11 setting | Status |
|---|---|
| Enable on-screen nav bar | ✅ LineageParts Buttons |
| Button backlight | ✅ LineageParts (device-dependent) |
| Power menu → items | 🟡 see Power menu |
| Power button ends call | ✅ LineageParts |
| **Navigation bar → Buttons and layout** (rearrange, add/remove buttons) | ✅ built: CM11's editor in CandyOS Settings (settings 0007), entry in LineageParts Buttons (lineageparts 0001), SystemUI applies the layout and CM11's Search / Menu buttons (frameworks-base 0025) |
| Recents long press action | ✅ LineageParts (navigation_app_switch_long_press) |
| Quick launch shortcuts (navigation ring) | ❌ build: SystemUI, swipe up from Home for up to 3 app shortcuts |
| Left-handed mode (landscape nav bar on the left) | ❌ build: SystemUI |
| Arrow keys while typing | ❌ build: SystemUI, show ◀ ▶ keys on the nav bar while the keyboard is up |
| Home / Menu / Search / Recents / Camera / Volume key actions, wake, answer call, playback, cursor control, reorient | ✅ LineageParts (device-dependent) |

## Status bar (CM11 StatusBar)

| CM11 setting | Status |
|---|---|
| Clock style: Default / Center / Hidden | 🟡 LineageParts has Right / Center / Left. Hidden is under System icons → add "Hidden" to the clock list |
| Battery style: **Icon portrait** / Icon landscape / Circle / Text / Hidden | 🟡 LineageParts has landscape, circle, dotted circle, text; hidden is under System icons → build **Icon portrait** (KitKat's battery) and add "Hidden" to the list |
| Show battery percent | ✅ LineageParts (inside / next to the icon) |
| Signal style: Icon / **Text** / Hidden | ❌ build: SystemUI, signal strength as dBm text; Hidden via System icons |
| Brightness control (slide along the status bar) | ❌ build: SystemUI |
| Show notification count | ❌ build: SystemUI, number on stacked notification icons |

## Notification drawer and Quick Settings (CM11 NotificationDrawer, QuickSettings)

| CM11 setting | Status |
|---|---|
| Auto close behavior (after dismissing the last notification) | ❌ build: SystemUI |
| Quick pulldown Off / Right / Left | ✅ LineageParts |
| Auto close panel (after a tile is tapped) | ❌ build: SystemUI |
| Show smaller tiles | ❌ build: SystemUI, compact tile size |
| Tiles and layout | ✅ Android's Quick Settings editor |
| Sound / network / screen timeout / location modes for their tiles | ❌ build: tile options in SystemUI |
| Dynamic tiles: alarm, bug report, IME selector, USB tethering, cast, equalizer, dock battery | 🟡 Android has Cast, Hotspot (USB inside), Alarm, Bug report as tiles → build IME selector tile and Equalizer (AudioFX) tile; dock battery ⛔ (no dock hardware API) |
| Quick access ribbon in the drawer | ✅ Android's collapsed Quick Settings row |
| Heads up: per-app do-not-disturb and blacklist | 🟡 Android's per-app "Pop on screen" → add a CM11-style list page |

## Lock screen (CM11 LockscreenInterface)

| CM11 setting | Status |
|---|---|
| Screen security | ✅ Security → Screen lock |
| Battery status: when charging / always / off | ❌ build: SystemUI keyguard |
| Slider shortcuts (glow pad targets) | 🟡 Android's lock screen shortcuts (two corners) |
| Button actions: Home / Menu / Camera unlock, long-press actions | ❌ build: framework key handling on the lock screen |
| Custom lock screen, custom widgets, camera widget, clock widget, maximize widgets | ❌ build: come back with the port of CM11's lock screen (Raiden, 2026-12-26) |
| Rotate lock screen | ✅ LineageParts Rotation |

## Power menu (CM11 PowerMenu)

| CM11 setting | Status |
|---|---|
| Reboot menu | ✅ LineageParts Advanced restart |
| Screenshot, Airplane mode, User switcher | ✅ LineageParts |
| Expanded desktop | ❌ build with Expanded desktop (below) |
| Profile switcher | ❌ build: SystemUI GlobalActions entry for Lineage profiles |
| Sound panel (silent / vibrate / sound) | ❌ build: SystemUI GlobalActions row, as on 4.4 |

## Display (CM11 additions)

| CM11 setting | Status |
|---|---|
| Rotation modes | ✅ LineageParts Rotation |
| Expanded desktop (hide status and/or nav bar, per app) | ❌ build: SystemUI/framework immersive mode for chosen apps |
| Notification light, Battery light | ✅ LineageParts |
| Adaptive backlight, Sunlight / Color enhancement, Color and Gamma calibration, Screen color | ✅ LiveDisplay (device-dependent) |
| Double-tap to wake | ✅ Android "Tap to wake" (device-dependent) |
| Double-tap to sleep (status bar) | ✅ LineageOS Display |
| Prevent accidental wake-up | ✅ LineageOS Display (proximity on wake) |
| Wake on plug | ✅ LineageOS Display |
| Screen-off animation (electron beam / fade) | ❌ build: framework display power |

## Sound (CM11 additions)

| CM11 setting | Status |
|---|---|
| Volume panel style: Single / Expandable / Expanded / None | ❌ build: SystemUI volume dialog |
| Quiet hours | ✅ Android Modes (schedules) |
| Music effects | ✅ AudioFX |
| Launch music app on headset | ❌ build: LineageOS keeps the setting name but nothing acts on it; framework + Sound toggle |
| Screen lock sound | ✅ Android Sound |
| Volume adjustment sound | ❌ build: setting name kept by LineageOS, no behaviour; SystemUI volume + Sound toggle |
| Vibrate on notification (when sound is off), Vibrate during call | ❌ build: framework notification/telephony vibration + Sound toggles |
| Increasing ring volume | ❌ build: setting name kept by LineageOS, no behaviour; Telecom ringer + Sound toggle |
| Vibrator intensity | ✅ Android vibration intensity |
| Charging sounds | ✅ LineageParts |
| Dock audio / dock sounds | ⛔ no dock hardware on supported phones |

## Performance (CM11 PerformanceSettings)

| CM11 setting | Status |
|---|---|
| Performance profile, per-app profiles | ✅ LineageOS performance profiles (device-dependent) |
| Processor (governor, min/max frequency), I/O scheduler, Memory (KSM, purgeable assets) | ❌ build: needs root-level kernel access; to design with SELinux in mind |
| 16-bit transparency, Force high-end graphics | ⛔ removed from Android's graphics stack |

## Privacy, profiles, themes, other

| CM11 setting | Status |
|---|---|
| Privacy Guard | ✅ Android permission manager |
| Blacklist | ✅ Phone app blocked numbers |
| Superuser | ❌ build: bundle root, toggleable (Raiden, 2026-12-26). Port CM's own su and Superuser (Koush, Apache-2.0; LineageOS `android_system_extras_su` up to 17.1), CM11's Developer options → Root access (Disabled / Apps only / ADB only / Apps and ADB, off by default) and the Superuser per-app policy and log screen, plus the SELinux rules su needs on Android 17 |
| Profiles | ✅ LineageParts |
| Themes (theme engine) | ❌ planned: port CM11's theme engine |
| Stylus gestures | ⛔ no stylus API on supported phones |
| CM statistics | ✅ LineageParts statistics |

## Order of work
1. **Settings-only gaps**:
   - the nav bar layout editor
   - "Hidden" in the clock and battery lists
   - the heads-up list page
2. **Status bar in SystemUI**:
   - portrait battery
   - signal as text
   - notification count
   - brightness control
3. **Drawer and Quick Settings**: auto close, small tiles, tile modes, IME and Equalizer tiles.
4. **Power menu**: sound panel, profile switcher, expanded desktop.
5. **Lock screen**: the CM11 lock screen port (with its widgets), battery status, button actions. **Display and sound**: screen-off animation, volume panel styles.
6. **Navigation ring**, left-handed mode, arrow keys.
7. **Superuser** (bundled, toggleable) and **performance kernel controls**: design first, SELinux included.

