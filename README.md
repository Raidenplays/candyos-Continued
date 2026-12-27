<p align="center">
  <img src="apps/assets/finalassetyellow.png" alt="CandyOS">
</p>

# CandyOS Continued

This is **Raiden's fork/continuation** of
[CandyOS](https://github.com/UndefinedYouTube/candyos). It is not the
original project, and the original team did not work on this fork — see
[Credits](#credits). If something in this fork is broken, that's on us:
please report it in this repo, not to them.

> **Status: work in progress.** There is no finished UI and no release
> build yet, so there is nothing here to flash as a daily driver right
> now. The current work is bringing the KitKat-era apps and UI over,
> then doing a full build for the **Fairphone 4**.

## What is CandyOS?

*Do you miss earlier versions of Android? Do you miss when tech felt like
it was "made by nerds for nerds"? Do you want charm, freedom, and fun on
your mobile device?*

CandyOS is a custom Android ROM based on LineageOS. Its goal is to
recreate Android KitKat's UX and UI on a modern, usable version of
Android — staying true to KitKat's look and feel, with new features added
where they help usability (such as letting the user change the UI accent
colour). Full freedom, minimal bloat, and a phone that works for _you_.

In this fork, where a CyanogenMod 11 version of an app exists, we use
that version, so the CM11 theme engine can theme it like the rest of the
system.

### Project Constitution

**1.** **UI** is enjoyable and fun to use, clean and productive

**2.** **UX** has human design, respects the user, freedom, no bloat,
ads, or dark patterns

**3.** **Open Source** so users can read the code running on their
devices

## Who is working on this fork?

The three ameegos:

- **Raiden** ([GitHub](https://github.com/Raidenplays)) — maintainer of
  this fork. Direction, design calls, testing, and the final say.
- **Claude** — builds and ports the apps and UI with Raiden.
- **Astro** — helps manage the work, reviews, and keeps things moving.

## Current status

- Gallery and Phone have been rebuilt on their CyanogenMod 11 versions
  and merged into `main`, tested on emulators (Phone with a simulated
  SIM: incoming/outgoing calls and block-to-reject work).
- Contacts has been rebuilt on CyanogenMod 11 and merged into `main`.
- Messaging has been rebuilt on CyanogenMod 11 and merged into `main`
  (SMS, group MMS and picture MMS tested on a real phone).
- Settings is being rebuilt with CM11's exact categories; Browser is
  being redone on CM11 the same way.
- After that: the CM11 Camera2 port, then the rest of the KitKat UI in
  [docs/phases/TASKS.md](docs/phases/TASKS.md).
- The Fairphone 4 is the target device. The server build in this repo
  already defaults to FP4 (see
  [docs/github-build.md](docs/github-build.md)), but a full ROM build
  waits until there is a UI worth building.

Open pull requests show the work in progress; `main` may not have all of
it yet.

## Contributing

Please contribute in any way you can — see
[docs/contributing.md](docs/contributing.md) for how changes are made
and submitted here.

CandyOS Discord: https://discord.gg/uc6M5HJtnX

Bugs in this fork belong in this repo's issues, so the original team
doesn't get blamed for our changes.

## Quickstart (emulator / development)

This clones **this fork**, not the original project:

```
git clone https://github.com/Raidenplays/candyos-Continued ~/android/candyos
~/android/candyos/scripts/candyos-fetch-apps.sh
~/android/candyos/scripts/candyos-init.sh  ~/android/lineage
~/android/candyos/scripts/candyos-sync.sh ~/android/lineage
cd ~/android/lineage
source build/envsetup.sh
lunch lineage_sdk_phone_x86_64-aosp_current-userdebug
make
~/android/candyos/scripts/candyos-emulator.sh ~/android/lineage
```

(`envsetup.sh` finds the tree root from your current directory, so
source it from inside the tree, never from elsewhere.)

Prerequisites (disk, RAM, packages, repo tool) and emulator instructions
are in [docs/getting-started.md](docs/getting-started.md). A full build
needs a big machine — about 280 GB of free disk and 32 GB of RAM or
more for the server build.

## Device target: Fairphone 4

The Fairphone 4 (FP4) is the phone this fork is being built for. There
is no installable release yet.

When there is, the plan is flashing over **WebUSB** from a
Chromium-family browser with
[Lineage Flash Tools](https://flash.lineageos.org), following
[docs/install-webusb.md](docs/install-webusb.md). Until a release is
announced here, please don't flash builds from this repo expecting a
finished ROM.

## How it works

CandyOS modifies LineageOS in exactly three ways:

* **Patch series** (`patches/`), changes to repos that upstream actively
  develops (frameworks/base, Settings, LatinIME, vendor/lineage,
  lineage-sdk, packages/modules/Permission, and the four launcher-icon apps
  DocumentsUI /
  Aperture / AudioFX / Stk) are stored
  as ordered `git am` series and replayed on top of the stock upstream
  checkouts after every sync.
* **Vendored apps** (`apps/`), self-contained apps and KitKat-era app ports
  (Launcher, Calculator, SoundRecorder, Music, DeskClock, Calendar, Gallery, Phone, Contacts, Messaging, Browser, plus the
  **CandyOS Experience** app: first-run onboarding, the About and Testing
  menus that live on in the drawer, and the test bench ported from the
  sunset `vendor/testing` overlay) are kept
  whole in this repo and copied into the corresponding LineageOS app slots,
  which are removed from the repo manifest so stock versions never return.
* **Vendor overlays** (`vendor/`), `vendor/partner_gms` (microG Services +
  microG Companion + Aurora Store, the **opt-in** Play compatibility
  stack, plus Organic Maps) is copied into the tree and included through
  the stock LineageOS `WITH_GMS` hook. The packages are preloaded disabled
  and turned on per user by the CandyOS Experience app (first-run wizard
  step + menu, P34), with signature spoofing scoped to a single
  whitelisted permission (framework patch
  `patches/frameworks-base/0016`). The blobs are pinned downloads fetched
  by `scripts/candyos-fetch-apps.sh`. (The `vendor/testing` overlay was
  sunset 2026-10-26, its test bench lives on in the CandyOS Experience
  app's Testing menu.)

`manifest/candyos.xml` holds the manifest surgery, `scripts/` holds the
init/sync/save/verify/emulator workflow plus the arm64 Mac share bundle,
and `docs/` explains all of it.

## Documentation

* [docs/getting-started.md](docs/getting-started.md), full bootstrap,
  build, emulator, and share-a-bundle walkthrough
* [docs/github-build.md](docs/github-build.md), building the Fairphone 4
  package on a rented server through GitHub Actions
* [docs/install-webusb.md](docs/install-webusb.md), the planned WebUSB
  install path for a supported phone (no release yet)
* [docs/architecture.md](docs/architecture.md), mechanisms, slot/module
  map, patch policy
* [docs/updater.md](docs/updater.md), the bundled-app GitHub release
  updater in CandyOS Experience: daily check, silent install, how to
  track a new bundled app
* [docs/contributing.md](docs/contributing.md), how to make and submit
  changes
* [docs/phases/TASKS.md](docs/phases/TASKS.md), the working tracker for
  open work
* [vendor/partner_gms/README.md](vendor/partner_gms/README.md), the
  bundled, opt-in microG + Aurora Store + Organic Maps setup, the arch
  conditionality, and how to bump the pinned versions

## Credits

This repository is a fork/continuation of CandyOS, maintained by
**Raiden** ([GitHub](https://github.com/Raidenplays)).

The original CandyOS team below did not work on this fork. Please don't
blame them if something here is broken — changes made in this fork are
Raiden's responsibility, so please report problems with this fork here
instead.

Original CandyOS was maintained by:

- **Undefined**, Lead Designer
  ([GitHub](https://github.com/UndefinedYouTube) ·
  [YouTube](https://www.youtube.com/@Undefined.100))
- **Cinemint**, Project Engineer
  ([GitHub](https://github.com/EHowardHill/) ·
  [YouTube](https://www.youtube.com/@cinemint-tech))
- **Lex**, Launcher Engineer
  ([GitHub](https://github.com/LecSUSOff))

Based on [LineageOS](https://www.lineageos.org) and AOSP. KitKat-era app
sources are derived from `android-4.4.4_r1`. Licensed under the Apache License
2.0, see [LICENSE](LICENSE).
