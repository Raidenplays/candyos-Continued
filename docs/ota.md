# OTA updates

Every CandyOS device build checks for new CandyOS builds itself, from the first
install on: Settings → System updates (CandyOS updates, CM11's CMUpdater
ported to Android 17 — `apps/Updater`; it installs A/B updates through
`update_engine` in the background, then offers a restart). Release files are
named `candyos-<version>-<device>.zip`.

- **Where it looks:** `lineage.updater.uri`, set by CandyOS in vendor/lineage
  (patch 0006), is
  `https://raw.githubusercontent.com/Raidenplays/candyos-Continued/ota/{device}.json`.
  The Updater replaces `{device}` with the device's code name (`FP4`).
- **What it reads:** `<device>.json` on the repo's `ota` branch, a list of builds
  in the Updater's v2 format (newest first, the last five kept).
- **Where the files are:** GitHub Releases on this repo, one release per build
  (`candyos-fp4-YYYYMMDD-HHMM`, marked pre-release).

## Publishing a build

After `candyos-server-build.sh <tree> <results> FP4` succeeds, on the build server
(with the `gh` CLI signed in to an account that can push to the repo):

```
scripts/candyos-publish-ota.sh <tree> FP4
```

It uploads the flashable zip to a new release and adds the build to `FP4.json`.
`scripts/candyos-ota-entry.py` builds the entry from the build's own
`build.prop` and OTA metadata: date, type, Android SDK level, security patch,
size, SHA-256, and the A/B streaming offsets. With those offsets the FP4
installs the update while it downloads.

## What the Updater accepts
- **Newer builds only:** `datetime` is later than the installed build's
  `ro.build.date.utc`.
- **The same type:** `unofficial` for CandyOS builds.
- **An Android version no older than the installed one** (`os_sdk_level`).
- **The same signing keys** as the installed build. Keep signing every build
  with the same keys; changing keys means flashing by hand once.

Files on GitHub Releases are limited to 2 GiB; the script refuses a bigger zip.
