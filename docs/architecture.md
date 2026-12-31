# CandyOS architecture

## The three mechanisms

**1. Patch series** — for repos upstream actively develops (frameworks/base,
Settings, vendor/lineage, lineage-sdk, packages/modules/Permission,
plus the three P33 launcher-icon apps:
DocumentsUI, AudioFX, Stk). The repos stay as *stock*
LineageOS checkouts in the manifest; after every sync, `candyos-sync.sh`
resets each one to the plain upstream revision and replays an ordered
`git format-patch` series with `git am -3`. Patches are plain files in this
repo, so they review, diff, and merge like any other change.

**2. Vendored apps** — for self-contained KitKat-era app ports that share no
history with the app they replace. These live whole under `apps/` and are
copied into their slots after every sync. The stock project is removed from
the manifest (`manifest/candyos.xml`) so `repo sync` never resurrects it.

**3. Vendor overlays** — for content that is added to the tree without
replacing any stock project. Directories under `vendor/` are copied
verbatim into the tree after every sync (same reset-and-copy discipline as
the vendored apps, but into otherwise-unoccupied paths). Currently:
`vendor/partner_gms` (microG Services + microG Companion + Aurora Store
— the opt-in Play compatibility stack — plus Organic Maps; see
`vendor/partner_gms/README.md`), which plugs into the
*stock* LineageOS `WITH_GMS` hook in `vendor/lineage/config/common.mk`
(the flag itself is set by the `patches/vendor-lineage/` series), and
`vendor/candyos` — the **generated wallpaper overlay**
(`scripts/candyos-gen-wallpapers.py` from `assets/wallpapers/`:
the single `default.<ext>` image becomes the system default wallpaper by
overriding
framework-res `default_wallpaper` in all three density buckets; see
`vendor/candyos/README.md`). The
partner_gms blobs are pinned downloads managed by
`scripts/candyos-fetch-apps.sh`, not committed files; see
`vendor/partner_gms/README.md` for the details, including the
signature-spoofing story (framework patch
`patches/frameworks-base/0016` + the scoped privapp whitelist) and the
per-user enable/disable flow the CandyOS Experience app drives. The APKs
are universal, so the emulator QA images bundle the whole stack too. (The
former `vendor/testing` overlay was sunset 2026-10-26 —
its test bench moved into the CandyOS Experience app's Testing menu; see
`docs/phases/TASKS.md`, Phases 23 and 25.)

## Change map

| CandyOS piece | LineageOS location | Mechanism | Notes |
|---|---|---|---|
| `patches/frameworks-base/` | `frameworks/base` | 19-patch series | Holo theme, 2013 Roboto + hybrid emoji fonts, SystemUI (status bar, navbar, volume, power menu, recents, keyguard), 4.4 UI sounds, monet pinning, and — re-landed in P28 — the KitKat notification shade + QS (48dp donor header, QQS = notifications-only, two-panel flip + gear toggle, donor QS grid/tiles/brightness dialog, KitKatPanelFling physics), P24 opaque shade panel/header, and — P34 — the hidden `FAKE_PACKAGE_SIGNATURE` permission plus the scoped, metadata-independent signature spoof that lets the bundled microG packages pass Google-signature checks (CalyxOS approach; see `vendor/partner_gms/README.md`). The old fork-tree TASKS.md tracker commits were folded out in P28 (docs/phases/TASKS.md is the only tracker). P35: 4.4 translucent nav bar gradient scrim; P36: two-button navbar layout fix; P37: homescreen navbar gradient scrim (translucent nav forced on home windows) — re-land of the 2026-11-04 hand-forged patch as a real commit; P38: SettingsLib switch styles reparented to `Widget.Holo.CompoundButton.Switch` (the 4.4 donor switch drawables, incl. the main switch bar and panel dialogs). 0027: the framework's Material checkbox, radio button and switch styles draw the Holo widgets too (`btn_check/btn_radio_holo` as the Material themes' `listChoiceIndicator*`, Holo ON/OFF switch), so every app on a Material or DeviceDefault theme gets 4.4 widgets. 0028–0030: 4.4 status bar — black opaque bars with white icons over apps (no Material bar tinting), 4.4 portrait battery, CM11 hidden clock/battery, CM11 brightness slide, notification count and signal dBm. 0031: heads-up off by default (CM11). 0032: **CyanogenMod 11's notification shade** (`com.android.systemui.candyshade`) replaces the P28 restyle of Android 17's shade for every pull: CM11's PanelBar with the notification panel and quick settings panel (flip on phones, two side panels on tablets and in landscape), CM11's tiles on Android 17 backends and CM11's notification rows drawn with 4.4's templates; `CandyShadeHost` owns its window and takes the status bar's pulls. 0033: **CyanogenMod 11's lock screen** (`com.android.systemui.candylock`): CM11's keyguard (ring with slider shortcuts, widget pages, camera page, music, PIN/password/pattern/SIM screens) in front of Android 17's, which still locks and unlocks; `CandyLockHost` covers the notification shade window while the keyguard shows, checks credentials through LockPatternChecker and answers bouncer requests with CM11's security screen. Fingerprint comes after the ring (the sensor is gated in KeyguardUpdateMonitor), and the lock screen has no nav bar. lineage-sdk 0005 / lineageparts 0005: its settings keys and the Settings > Lock screen page with CM11's slider shortcuts editor. |
| `patches/settings/` | `packages/apps/Settings` | 7-patch series | Holo reskin: layouts, icons, styling; P33: the drawer/launcher icon is the authentic 4.4 donor `ic_launcher_settings` (per-density bitmaps, adaptive icon removed); P38: the row toggle is the plain 4.4 framework Holo switch (M3 MaterialSwitch + its DayNight overlay dropped) and the DayNight light-mode leaks are pinned dark — the AndroidX alert dialogs (dark AppCompat parent + `system_neutral1_800` background, mirroring the SettingsLib dialog fix) and the TabTheme/CollapsingToolbar Material surfaces. |
| `patches/vendor-lineage/` | `vendor/lineage` | 6-patch series | P22: sets `WITH_GMS := true` so `vendor/partner_gms` is inherited; P24: adds the CandyOS-original Notes and Reminders to `PRODUCT_PACKAGES`; P26: replaces the generated boot animation with the CandyOS wordmark from `assets/CandyOSwordswhite.svg` — candy spinning, text static, fade in at start and fade out on boot completion (6:1 movie with built-in margins so it renders centered at ~75% of the screen width; frames regenerated by `scripts/candyos-gen-bootanimation.py` with the bundled Roboto 2013); P28 (two patches): deletes the eight `default_wallpaper.png` entries from the LOS product RRO (it re-clobbered the KitKat framework-res wallpaper on every sync) and registers `vendor/candyos/overlay` as the last `PRODUCT_PACKAGE_OVERLAY`; 0006: the Updater reads CandyOS's own build list (`lineage.updater.uri`, see docs/ota.md). Everything else in vendor/lineage stays stock. |
| `patches/lineage-sdk/` | `lineage-sdk` | 1-patch series | Brands the `lineageos.platform` strings (system label, version, updates, API level) as CandyOS. |
| `patches/lineageparts/` | `packages/apps/LineageParts` | 1-patch series | CM11 settings parity (docs/cm11-settings-parity.md): Buttons → Navigation bar → "Buttons and layout" opens CyanogenMod 11's nav bar editor in CandyOS Settings. |
| `patches/setupcompat/` | `external/setupcompat` | 1-patch series | KitKat setup screens: `CANDYOS_KITKAT` turns off partner customization and the Material 3 Expressive setup style; footer buttons are plain Holo buttons (4.4 `setup_preference.xml`). |
| `patches/setupdesign/` | `external/setupdesign` (AOSP project, `CANDYOS_AOSP_PROJECTS`) | 1-patch series | KitKat setup screens: every GLIF screen (Settings' screen lock, fingerprint and Wi-Fi setup, …) gets AOSP 4.4's setup design — Holo dark background, light 25dp Holo-blue title in the top 15% with a 3dip divider, no header icon, 5% margins, Holo text and widgets (`CandyKitKat`, `res/values/candyos_kitkat.xml`). |
| `patches/permission/` | `packages/modules/Permission` | 1-patch series | P28 (was a live-tree edit): GrantPermissions theme re-parented from Material Light to `Theme.DeviceDefault.Dialog.Alert` — the runtime permission dialog renders 4.4 dark chrome; behavior unchanged. |
| `patches/documentsui/` | `packages/apps/DocumentsUI` | 1-patch series | P33: KitKat launcher icon (reference `Downloads.png` — Files' 4.4 drawer ancestor), legacy full-bleed PNGs, adaptive icon removed. |
| `patches/audiofx/` | `packages/apps/AudioFX` | 1-patch series | P33: no 4.4 counterpart (CM11 shipped DSPManager) — synthesized KitKat-family EQ tile, legacy full-bleed PNGs, adaptive icon removed. |
| `patches/stk/` | `packages/apps/Stk` | 1-patch series | P33: no reference PNG — synthesized KitKat-family SIM-card tile, legacy full-bleed PNGs, adaptive icon removed. |
| `apps/CandyLauncher/` | `packages/apps/Launcher3` | vendored | Prebuilt CandyLauncher APK (Flutter launcher, `com.example.thelauncher`); imported as `Launcher3QuickStep`, the module name `vendor/lineage` expects (los-24: upstream replaced Trebuchet with stock Launcher3, which this repo removes from the manifest). Non-privileged install: no privapp whitelist ships for it. |
| `apps/Calculator/` | `packages/apps/ExactCalculator` | vendored | CyanogenMod 11's calculator (Xlythe's; cm-11.0 `0770ac6c`): matrices, graphing, hex/binary, floating calculator, widget, themes; module name kept. Overlay and shortcut updated for Android 8+, Glass screens removed; see `apps/Calculator/README.md`. |
| `apps/SoundRecorder/` | `packages/apps/Recorder` | vendored | 4.4.4 SoundRecorder port, scoped storage, module name kept. |
| `apps/Music/` | `packages/apps/Twelve` | vendored | CyanogenMod 11's Apollo (`com.andrew.apollo`, cm-11.0 `085099c`), module name `Twelve` (los-24 replaced Eleven with the media3 Twelve player, which this repo removes from the manifest); overrides `Music`. MediaSession controls, foreground playback, Android 11+ delete confirmation; see `apps/Music/README.md`. |
| `apps/DeskClock/` | `packages/apps/DeskClock` | vendored | CyanogenMod 11's clock (cm-11.0 `16dfc66`): alarm profiles (Lineage SDK; platform-signed privileged in system_ext, `MODIFY_PROFILES` allow-listed), world-clock "add a city", timer sounds. Datetimepicker and ViewPager vendored in-tree, module name kept. Doze-proof alarms, notification channels, foreground ringing; see `apps/DeskClock/README.md`. |
| `apps/Calendar/` | `packages/apps/Etar` | vendored | 4.4.4 Calendar with picker libs vendored in-tree, module name kept. |
| `apps/Gallery/` | `packages/apps/Glimpse` | vendored | CyanogenMod 11 Gallery2 (`com.android.gallery3d`, Android 4.4 with CM's additions) with its photo editor, module name `Glimpse` kept. Package name is the platform's default `config_systemGallery`. Every change from the donor is listed in `apps/Gallery/README.md`; `standalone/` builds it as an ordinary APK. |
| `apps/Dialer/` | `packages/apps/Dialer` | vendored | CyanogenMod 11 Phone app (Android 4.4 with CM's additions): Dialer and InCallUI built as one app, as in 4.4, linking ContactsCommon. The in-call screen now runs as an `InCallService`. Every change from the donor is listed in `apps/Dialer/README.md`; `standalone/` builds it as an ordinary APK. |
| `apps/Contacts/` | `packages/apps/Contacts` | vendored | CyanogenMod 11 Contacts ("People", Android 4.4 with CM's additions, including local groups), linking ContactsCommon. Every change from the donor is listed in `apps/Contacts/README.md`; `standalone/` builds it as an ordinary APK. |
| `apps/LatinIME/` | `packages/inputmethods/LatinIME` | vendored | CyanogenMod 11's keyboard (`com.android.inputmethod.latin`, cm-11.0), replacing LineageOS's keyboard and the old `patches/latinime/` KitKat-look series; module name `LatinIME` as the stock one. CandyOS additions: one-tap paste chips (texted codes from Messaging, recent copies, screenshots and copied pictures), KitKat-style voice typing panel on the mic key (platform speech recognizer), and the Emoji 17.0 list in the 4.4 emoji tabs. Every change from the donor is listed in `apps/LatinIME/README.md`. |
| `apps/CandySpeech/` | `packages/apps/CandySpeech` | vendored (fresh slot) | CandyOS Speech (`org.candyos.speech`): offline `RecognitionService` on Vosk for the keyboard's voice typing, since CandyOS ships microG and so no other speech service. Engine AARs and the small English model are fetched pinned into `vendor/partner_gms/CandySpeech` by `candyos-fetch-apps.sh`; the model installs to `/product/etc/candyos-speech/en-us` (`products/gms.mk`); microphone pre-granted via `default-permissions`. See `apps/CandySpeech/README.md`. |
| `apps/OpenRcs/` | `packages/apps/OpenRcs` | vendored (fresh slot) | The open-rcs client (github.com/Raidenplays/open-rcs, Apache-2.0) as a privileged app: one button that checks whether the SIM's carrier/Google RCS server will provision an independent client, signing in with the SIM (GBA). Falls back to Wi-Fi when the phone has no mobile data. `READ_PRIVILEGED_PHONE_STATE`/`MODIFY_PHONE_STATE` whitelisted. See `apps/OpenRcs/README.md`. |
| `apps/Messaging/` | `packages/apps/Messaging` | vendored | CyanogenMod 11 Messaging (`com.android.mms`, Android 4.4 with CM's additions: QuickMessage, templates, group MMS) with its MMS PDU library (renamed `com.android.mms.mmslib`) and recipient chips bundled; module name `messaging` taken from LineageOS Messaging, and the default SMS app through `config_defaultSms` in `vendor/candyos`. MMS goes through the platform MMS service. Every change from the donor is listed in `apps/Messaging/README.md`; `standalone/` builds it as an ordinary APK. |
| `apps/Browser/` | `packages/apps/Jelly` | vendored | CyanogenMod 11 Browser (`com.android.browser`, Android 4.4 with CM's additions: more search engines, user agent, cookie whitelist, most-visited home page) with the hidden platform classes it needs moved into the app (`com.android.browser.platformsupport`); module name `Jelly` taken from LineageOS's browser, overriding the platform's `BookmarkProvider` stub (same provider authorities), and the default browser through `config_defaultBrowser` in `vendor/candyos`. Every change from the donor is listed in `apps/Browser/README.md`; `standalone/` builds it as an ordinary APK. |
| `apps/Camera/` | `packages/apps/Aperture` | vendored | CyanogenMod 11 camera (`com.android.camera2`, Android 4.4's Camera2 with CM's Qualcomm controls) with panorama and Tiny Planet native code, module name `Aperture` kept. Adds a lens button for phones with several rear cameras (`Lenses`); CM11's framework camera extras via their named parameters (`CameraCompat`). Every change is listed in `apps/Camera/README.md`; `standalone/` builds a test APK. |
| `apps/ContactsCommon/` | `packages/apps/ContactsCommon` | vendored, fresh slot | CyanogenMod 11 ContactsCommon as the `CandyContactsCommon` library the Phone and Contacts apps link. Changes in its `README.md`. |
| `apps/CandyExperience/` | `packages/apps/SetupWizard` | vendored | CandyOS Experience (Kotlin): the first-run onboarding (Wi-Fi, optional default apps, navigation style) and the menu app that stays in the drawer — About the system, plus the Testing bench (ported from the sunset `vendor/testing` overlay): 4.4 ticker posts, Holo widget gallery, Roboto 2013 + hybrid-emoji samples, Holo dialog/toast, volume panel, immersive, rotation, second activity for the 4.4 transitions and KitKatRecentsActivity; plus the **Wallpapers** screen (P28): every image in `assets/wallpapers/` (generated res via `scripts/candyos-gen-wallpapers.py`) in a Holo grid, applied as the system + lock wallpaper (platform-signed, SET_WALLPAPER_HINTS signature-granted). Privileged system_ext app on the platform certificate (WRITE_SECURE_SETTINGS, CHANGE_COMPONENT_ENABLED_STATE) with its own privapp whitelist and default-permissions pre-grant; module name `LineageSetupWizard` kept so `vendor/lineage` product config resolves unchanged. P34 adds the **Google services** management surfaces: the OTE wizard's dedicated play step (SetupActivity) and the Experience-menu `PlayServicesActivity`, both built on `PlayConfig` (Configs.kt) — they enable/disable the preloaded microG Services/Companion + Aurora Store packages per user, instantly, at first run and anytime after (the wizard also pins the preloads disabled on first boot so nothing Google-ish runs before the user opts in). P39.1 adds the **Navigation** surfaces: the OTE wizard's nav-style step and the Experience-menu `NavigationActivity`, both on `NavConfig` (Configs.kt) — they pick the system navigation mode by enabling the `com.android.internal.systemui.navbar.*` mode overlays (`IOverlayManager.setEnabledExclusiveInCategory`, what Settings does; 3-button is the default via the `vendor/candyos` overlay pin). Also the bundled-app GitHub release updater (updates/): a daily persisted JobScheduler pass that polls `releases/latest` per tracked app (ETag-cached, Wi-Fi only) and silently installs newer `.apk` assets through PackageInstaller (INSTALL_PACKAGES in the whitelist, sha256-checked against the API digest); since P34 it tracks the two microG packages from the shared `microg/GmsCore` release repo (per-entry asset filters, per-package ETag keys) — see [updater.md](updater.md). |
| `vendor/partner_gms/` | `vendor/partner_gms` | vendor overlay | microG Services + Companion (product **priv**-apps with the tightly-scoped P34 spoofing whitelist), Aurora Store + Organic Maps (regular product apps), all PRESIGNED, universal APKs, picked up by the stock `WITH_GMS` hook (P22). Preloaded disabled; enabled per user by the CandyOS Experience OTE step + menu. Pinned downloads fetched by `candyos-fetch-apps.sh` (see its README). |
| `vendor/candyos/` | `vendor/candyos` | vendor overlay (generated + hand-maintained) | The CandyOS framework overlay, registered as the last `PRODUCT_PACKAGE_OVERLAYS` by `patches/vendor-lineage/0005`. Ships the **default wallpaper** (`default_wallpaper` in all three density buckets, from `assets/wallpapers/default.<ext>` — generated by `scripts/candyos-gen-wallpapers.py`, which regenerates only its own drawable buckets) and, hand-maintained (P39.1), `values/candyos_defaults.xml`: `config_navBarInteractionMode = 0` — **3-button KitKat navigation as the system default**, a default, not a lock (the CandyOS Experience wizard/menu switch modes via the navbar RROs). See `vendor/candyos/README.md`. |

Keeping the stock module names is deliberate: `vendor/lineage` product config
references them (`PRODUCT_PACKAGES`), so the build wires the vendored apps in
with zero product-config changes.

## Patch series details

* Each `patches/<series>/` directory holds an ordered `NNNN-*.patch` chain
  generated by `git format-patch` — the numbering is the apply order.
* `patches/<series>/BASE` records the upstream commit the series was last
  generated against. It is informational: `git am -3` is self-contained and
  does not need the base, but BASE tells you how far upstream has drifted
  since the last refresh.
* Applying uses `git am -3` first (three-way merge against upstream drift),
  with a plain `git am` as fallback.
* The mbox `From <sha>` header of each patch is zeroed by `candyos-save.sh`:
  `git am` mints new commit shas on every replay, so patch identity is the
  content, not the sha.
* Legacy commit messages in the series use the old project's prefixes
  (`KITKAT-P<n>`, `KitKat UI P<n>:`). New commits use `CandyOS P<n>:`
  (see docs/contributing.md).

## Launcher icons (P33)

Every built-in app's drawer icon is KitKat-styled. Sources, by app:

* **Already authentic** (no change): the vendored 4.4 ports — Calculator,
  Browser, Calendar, Contacts, DeskClock, Gallery, Messaging, Music (CM11 Apollo), Phone, Sound Recorder — carry their donor
  `ic_launcher_*` PNGs, which match the reference set. CandyOS Experience
  keeps its candy mark by design (already period-styled; user direction).
* **4.4 donor assets, byte-identical** (Settings, LatinIME keyboard): the
  `settings-4.4` / `latinime-4.4` donor mipmap sets, vendored under
  `reference/donor-icons/` (the donor tree itself is local-only, per the
  rules).
* **Reference set** (DocumentsUI, Aperture, Notes): `reference/icons/*.png` — People, Phone,
  Messaging, Browser, Downloads, Camera, and the user-supplied
  Notes.png (non-square reference art is auto-cropped to its content and
  square-padded by the generator).
* **Re-tiled CandyOS originals** (Reminders): the existing brand art
  from `reference/originals/` re-tiled onto the reference family's tile
  geometry (rounded corners, darker border ring, soft shadow).
* **Synthesized** (AudioFX, Stk): no 4.4 counterpart exists, so
  KitKat-family tiles are drawn programmatically (Holo-dark EQ faders;
  gray SIM card).

`scripts/candyos-gen-icons.py` is the single generator: it regenerates the
vendored app PNGs repo-side and, given a tree argument, pushes the
in-tree copies (the eleven patched projects above + the two vendored
slots). Icon changes therefore flow: edit `reference/icons/` (or the
originals/donor dirs), re-run the script with the tree path, commit each
patched project (Flow B), `candyos-save.sh`, done.

Mechanism note: every replaced icon ships as legacy full-bleed density
PNGs (48/72/96/144/192) with the adaptive `ic_launcher*.xml` and its
background/foreground/monochrome drawables removed — the 4.4 behavior,
which is what keeps the art unmasked and square like the donor ports.

Accepted exceptions (rule 5 — cannot be restyled without breaking
signatures): CandyLauncher itself (prebuilt PRESIGNED Flutter APK, shows
in its own drawer as "thelauncher"), the microG Services / Companion /
Aurora Store APKs, and Organic Maps (PRESIGNED product apps).

## History and provenance

The patch series were extracted — unchanged — from the original dev forks,
which remain on GitHub as read-only historical mirrors (with the original
`kitkat/p<n>` phase tags):

* `EHowardHill/android_frameworks_base` (branch `kitkat-mods` history)
* `EHowardHill/android_packages_apps_Settings`
* `EHowardHill/android_packages_inputmethods_LatinIME`
* the app-port forks under `EHowardHill/` for the six vendored apps

The forks are not needed to build or develop CandyOS; the canonical content
lives in this repo.

## Tree state after `candyos-sync.sh`

* Patched projects: detached HEAD at `m/lineage-24.0` (the synced upstream
  revision) plus the CandyOS patch commits on top. Never keep personal
  branches checked out in these projects — `candyos-sync.sh` resets them.
* Vendored slots: plain directories (no `.git`), exact copies of `apps/`.
* Overlay paths (e.g. `vendor/partner_gms`): plain directories (no `.git`),
  exact copies of `vendor/`.
* Everything else: untouched stock LineageOS.
