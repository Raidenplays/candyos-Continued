#!/usr/bin/env bash
# Shared CandyOS definitions and helpers. Sourced by the candyos-* scripts.

CANDYOS_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LINEAGE_MANIFEST_URL="https://github.com/LineageOS/android.git"
LINEAGE_BRANCH="lineage-24.0"

# Repos modified via patch series: "<patches/ subdirectory> <path in the LineageOS tree>".
# These stay as STOCK LineageOS checkouts; candyos-sync.sh replays the series on
# top of the current upstream revision after every sync.
CANDYOS_PATCHED=(
    "frameworks-base    frameworks/base"
    "settings           packages/apps/Settings"
    "vendor-lineage     vendor/lineage"
    "lineage-sdk        lineage-sdk"
    "permission         packages/modules/Permission"
    # CM11 settings parity: CM11's entries in LineageParts' screens
    "lineageparts       packages/apps/LineageParts"
    # P33 KitKat launcher icons (reference/icons via candyos-gen-icons.py)
    "documentsui        packages/apps/DocumentsUI"
    "audiofx            packages/apps/AudioFX"
    "stk                packages/apps/Stk"
    # KitKat setup screens: the setup (GLIF) libraries every setup screen uses
    "setupcompat        external/setupcompat"
    "setupdesign        external/setupdesign"
    # CandyOS Recovery: TWRP-style touch recovery in Holo, on Lineage Recovery
    "recovery           bootable/recovery"
)

# Patched projects LineageOS takes straight from AOSP rather than forking:
# "<path> <AOSP project>", fetched at CANDYOS_AOSP_TAG (the tag LineageOS's
# manifest pins for the aosp remote). Only the stand-alone patch check needs
# this; in a synced tree repo gives these projects the same m/ ref as the rest.
CANDYOS_AOSP_TAG="android-17.0.0_r1"
CANDYOS_AOSP_PROJECTS=(
    "external/setupdesign   platform/external/setupdesign"
)

# Self-contained app ports vendored wholesale: "<apps/ directory> <slot in the
# LineageOS tree>". The stock project is removed from the manifest (see
# manifest/candyos.xml) and the slot is populated from apps/ after every sync.
CANDYOS_VENDORED=(
    "CandyLauncher      packages/apps/Launcher3"
    "Calculator         packages/apps/ExactCalculator"
    "SoundRecorder      packages/apps/Recorder"
    # CM11's music player, Apollo (module Twelve, overrides Music).
    "Music             packages/apps/Twelve"
    # CM11's clock (platform-signed: alarms can switch the system profile).
    "DeskClock         packages/apps/DeskClock"
    "Calendar          packages/apps/Etar"
    "Gallery           packages/apps/Glimpse"
    "Dialer            packages/apps/Dialer"
    "Contacts          packages/apps/Contacts"
    "Messaging         packages/apps/Messaging"
    "Browser           packages/apps/Jelly"
    "Camera            packages/apps/Aperture"
    # ContactsCommon is a library both apps above link (CandyContactsCommon).
    # LineageOS has no project at this path, so it is a fresh slot.
    "ContactsCommon    packages/apps/ContactsCommon"
    "CandyExperience   packages/apps/SetupWizard"
    # CM11's cLock widget (com.cyanogenmod.lockclock): LineageOS has no cLock,
    # so this is a fresh slot too.
    "LockClock         packages/apps/LockClock"
    # CM11's keyboard (module LatinIME, as the stock one): replaces LineageOS's
    # keyboard and the old patches/latinime/ KitKat-look series.
    "LatinIME          packages/inputmethods/LatinIME"
    # CandyOS Speech: offline voice typing (Vosk) - a fresh slot.
    "CandySpeech       packages/apps/CandySpeech"
    # open-rcs client: privileged RCS provisioning test (github.com/Raidenplays/open-rcs).
    "OpenRcs           packages/apps/OpenRcs"
    # CyanogenMod 11's theme engine apps (fresh slots; the framework side is
    # patches/frameworks-base 0050+).
    "ThemeChooser      packages/apps/ThemeChooser"
    "ThemesProvider    packages/providers/ThemesProvider"
    # Candy Stripe, the built-in theme (CC0; candyos.net's colours, Candy Glow boot animation)
    "CandyStripeTheme  packages/apps/CandyStripeTheme"
    # CM11's Trebuchet launcher: a fresh slot (LineageOS 24 has no Trebuchet),
    # offered next to CandyLauncher.
    "Trebuchet         packages/apps/Trebuchet"
    # CM11's CMUpdater as "CandyOS updates": replaces LineageOS's Updater in its
    # slot, with its module and package name (see apps/Updater/Android.bp).
    "Updater           packages/apps/Updater"
    # DashClock 1.6, the 4.4-era lock screen widget: a fresh slot.
    "DashClock         packages/apps/DashClock"
    # CM11's File Manager: a fresh slot (LineageOS 24 has none).
    "FileManager       packages/apps/CMFileManager"
    # CM11's DSP Manager (audio effects), replacing AudioFX: a fresh slot.
    "DSPManager        packages/apps/DSPManager"
    # CM11's Torch: a fresh slot.
    "Torch             packages/apps/Torch"
    # Android Terminal Emulator (CM11's Terminal): a fresh slot.
    "Terminal          packages/apps/Terminal"
    # CM11's Email (IMAP/POP): a fresh slot.
    "Email             packages/apps/Email"
    # CandyOS Bug Reporter (reports to the CandyOS website): a fresh slot.
    "CandyBugReport    packages/apps/CandyBugReport"
    # CandyOS-original apps (docs/apps.md): fresh slots with no stock
    # project to remove - repo leaves untracked dirs alone, and
    # candyos-sync.sh refreshes them from apps/ on every sync.
    # (Maps is the prebuilt Organic Maps APK via vendor/partner_gms,
    # not a source app - see candyos-fetch-apps.sh.)
    "Notes              packages/apps/Notes"
    "Reminders          packages/apps/Reminders"
)

# Overlay directories vendored into the tree without replacing a stock
# project: "<directory under this repo's vendor/> <path in the LineageOS
# tree>". The tree copy is regenerated from this repo after every sync.
CANDYOS_VENDOR_TREES=(
    "partner_gms        vendor/partner_gms"
    "candyos            vendor/candyos"
)

die() {
    echo "candyos: ERROR: $*" >&2
    exit 1
}

# Resolve the LineageOS tree path (first script argument, or
# $CANDYOS_ANDROID_TREE) into $TREE.
resolve_tree() {
    TREE="${1:-${CANDYOS_ANDROID_TREE:-}}"
    [ -n "$TREE" ] || die "usage: $0 <lineage-tree> [extra args]"
    [ -d "$TREE/.repo" ] || die "'$TREE' is not a repo-initialized LineageOS tree (run candyos-init.sh first)"
}

patch_count() {
    ls "$1"/*.patch 2>/dev/null | wc -l
}

# Refuse to touch a patched project that holds unsaved work.
guard_project() {
    local path="$1" series="$2" ahead expected
    [ -e "$path/.git/rebase-apply" ] &&
        die "$path: a 'git am' is in progress — resolve it (git am --continue) or abort it first"
    [ -n "$(git -C "$path" status --porcelain)" ] &&
        die "uncommitted changes in $path — commit or stash them first"
    if git -C "$path" rev-parse --verify "m/$LINEAGE_BRANCH" >/dev/null 2>&1; then
        ahead=$(git -C "$path" rev-list --count "m/$LINEAGE_BRANCH..HEAD")
        expected=$(patch_count "$CANDYOS_ROOT/patches/$series")
        [ "$ahead" -gt "$expected" ] &&
            die "$path has $ahead local commits but only $expected are saved in CandyOS — run candyos-save.sh first"
    fi
    return 0
}

# Put a patched project onto the plain upstream revision, discarding CandyOS
# patches (they are reapplied immediately afterwards).
reset_project() {
    local path="$1"
    git -C "$path" checkout --detach "m/$LINEAGE_BRANCH" >/dev/null 2>&1 ||
        die "$path: no m/$LINEAGE_BRANCH ref — run candyos-sync.sh once first"
    git -C "$path" reset --hard >/dev/null 2>&1
    git -C "$path" clean -fd >/dev/null 2>&1
}

# A 3-way merge needs the files the series was written against. A shallow tree
# lacks them, so fetch the recorded BASE. Best effort: git am copes without it
# whenever the patches still apply directly.
fetch_series_base() {
    local path="$1" series="$2" path_in_tree base
    path_in_tree="${path#"$TREE"/}"
    base="$(tr -d '[:space:]' < "$CANDYOS_ROOT/patches/$series/BASE")"
    git -C "$path" cat-file -e "$base^{commit}" 2>/dev/null && return 0
    git -C "$path" fetch -q --depth 1 \
        "https://github.com/LineageOS/android_${path_in_tree//\//_}" "$base" || true
}

# Apply a patch series with git am: 3-way first (handles upstream drift),
# then a plain retry, then a loud failure.
apply_series() {
    local path="$1" series="$2" n
    n=$(patch_count "$CANDYOS_ROOT/patches/$series")
    [ "$n" -gt 0 ] || die "no patches found in patches/$series"
    fetch_series_base "$path" "$series"
    echo "candyos: $path: applying $n patch(es)"
    if git -C "$path" am -3 "$CANDYOS_ROOT/patches/$series"/*.patch; then
        return 0
    fi
    git -C "$path" am --abort >/dev/null 2>&1 || true
    if git -C "$path" am "$CANDYOS_ROOT/patches/$series"/*.patch; then
        return 0
    fi
    git -C "$path" am --abort >/dev/null 2>&1 || true
    die "$path: the patch series no longer applies — upstream has moved.
        Recover by hand:
          git -C $path am -3 $CANDYOS_ROOT/patches/$series/*.patch
          (resolve each conflict, git add ..., git am --continue)
          $CANDYOS_ROOT/scripts/candyos-save.sh <lineage-tree>   # refresh the series
        then commit the refreshed patches to the CandyOS repo."
}

# Copy every vendored app into its LineageOS slot, replacing whatever is there.
# The slots vendored last time are listed in $TREE/.candyos-vendored-slots; a
# slot this branch doesn't vendor any more (a build server alternating between
# branches, an app dropped) is removed, or Soong would still build the stale
# copy. Only slots CandyOS itself filled are ever removed.
vendor_apps() {
    local name slot list="$TREE/.candyos-vendored-slots" old current=""
    for pair in "${CANDYOS_VENDORED[@]}"; do
        current="$current ${pair##*[[:space:]]} "
    done
    # First run with this list: seed it with slots other branches are known to
    # vendor (theme-engine's apps), so a tree a theme-engine build left behind
    # is cleaned too.
    if [ ! -f "$list" ]; then
        printf '%s\n' packages/apps/ThemeChooser packages/providers/ThemesProvider \
            packages/apps/CandyPopTheme > "$list"
    fi
    if [ -f "$list" ]; then
        while IFS= read -r old; do
            [ -n "$old" ] || continue
            case "$current" in *" $old "*) ;; *)
                rm -rf "${TREE:?}/$old"
                echo "candyos: removed $old (no longer vendored on this branch)"
                ;;
            esac
        done < "$list"
    fi
    : > "$list"
    for pair in "${CANDYOS_VENDORED[@]}"; do
        echo "${pair##*[[:space:]]}" >> "$list"
    done
    for pair in "${CANDYOS_VENDORED[@]}"; do
        name="${pair%%[[:space:]]*}"
        slot="${pair##*[[:space:]]}"
        rm -rf "$TREE/$slot"
        rsync -a "$CANDYOS_ROOT/apps/$name/" "$TREE/$slot/"
        echo "candyos: vendored apps/$name -> $slot"
    done
}

# Copy every overlay directory into its place in the LineageOS tree.
vendor_trees() {
    local name slot
    for pair in "${CANDYOS_VENDOR_TREES[@]}"; do
        name="${pair%%[[:space:]]*}"
        slot="${pair##*[[:space:]]}"
        rm -rf "$TREE/$slot"
        rsync -a "$CANDYOS_ROOT/vendor/$name/" "$TREE/$slot/"
        echo "candyos: vendored vendor/$name -> $slot"
    done
}

# Warn (loudly, but do not fail) about bundled-app blobs that are missing or
# stale in the candyos repo - candyos-fetch-apps.sh is the fix.
check_partner_gms_apks() {
    local missing=0 apk
    for apk in OrganicMaps/OrganicMaps.apk \
              microg/com.google.android.gms.apk \
              microg/com.android.vending.apk \
              microg/com.aurora.store.apk; do
        if [ ! -s "$CANDYOS_ROOT/vendor/partner_gms/$apk" ]; then
            echo "candyos: WARNING: vendor/partner_gms/$apk is missing!" >&2
            missing=1
        fi
    done
    [ "$missing" -eq 0 ] && return 0
    echo "candyos: the Google-services/Maps packages cannot build without them. Run:" >&2
    echo "  $CANDYOS_ROOT/scripts/candyos-fetch-apps.sh" >&2
    echo "candyos: (the microG/Aurora/Maps APKs are pinned downloads," >&2
    echo "  not committed files - see vendor/partner_gms/README.md)" >&2
    return 0
}
