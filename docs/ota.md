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

## Release keys

Every FP4 build is signed with CandyOS's own release keys, never Android's public
test keys: phones only install updates signed like the build they run, so the first
install and every OTA after it must use the same keys.

- **Where they live:** on the build server only, in `~/.android-certs` of the user
  the GitHub runner runs as (or the folder `CANDYOS_KEYS_DIR` names in the runner's
  `.env`). Never in git. Encrypted copies go on the homelab and an offline USB drive;
  losing the keys means every phone has to be wiped to take the next build.
- **What the build does:** `candyos-server-build.sh` copies them into
  `vendor/lineage-priv/keys` (with the `keys.mk` and `BUILD.bazel` LineageOS 21+
  reads), builds, removes them again, and checks that the zip's OTA certificate is
  the release key's. A missing key stops the FP4 build with the list of what's
  missing. `CANDYOS_TEST_KEYS=1` builds with test keys instead, for a throwaway test
  only.
- **Generating them:** once, on the build server, as the runner's user:

  ```
  sudo bash scripts/candyos-make-keys.sh /srv/candyos/lineage
  ```

  It creates only the keys that are missing (never replaces one), without a password
  (the build can't use password-protected keys), with certificates that name CandyOS
  only (anyone can read them from an APK), and prints the release key's fingerprint
  and how to make the encrypted backup.

## Publishing a build

The "Build CandyOS" workflow publishes every green FP4 build itself (its **publish**
option, on by default), with the workflow's own token. By hand, after
`candyos-server-build.sh <tree> <results> FP4` succeeds, on the build server (with
the `gh` CLI signed in to an account that can push to the repo):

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
