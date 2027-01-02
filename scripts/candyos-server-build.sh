#!/usr/bin/env bash
# CandyOS server build: sync a shallow tree and build CandyOS.
# Run by .github/workflows/build.yml, and usable by hand on any machine
# prepared by candyos-server-setup.sh.
#
# Usage: candyos-server-build.sh <lineage-tree> [results-dir] [target]
#   target is FP4 (Fairphone 4 flashable package, the default) or
#   emulator (x86_64 image packaged for Android Studio).
#
# Re-running reuses the tree and earlier output. The build keeps going past
# failures, so one run reports as many errors as it can. On failure,
# results-dir gets errors.txt (error lines only) and error.log (full).
# On success, results-dir gets the flashable zip plus the boot/recovery
# images the FP4 install guide calls for (or the emulator zip), with a
# sha256sums.txt. The same files stay in the tree's out/ directory, so
# they can be copied straight off the server if the Actions artifact
# upload is refused (storage quota) - do that before deleting the server.

set -euo pipefail
. "$(dirname "$0")/common.sh"

[ -n "${1:-}" ] || die "usage: $0 <lineage-tree> [results-dir] [FP4|rav|bluejay|aston|emulator]"
mkdir -p "$1" "${2:-$CANDYOS_ROOT/results}"
tree="$(cd "$1" && pwd)"
results="$(cd "${2:-$CANDYOS_ROOT/results}" && pwd)"
target="${3:-FP4}"
# A phone target is a LineageOS device codename (FP4: Fairphone 4, rav: moto g8,
# bluejay: Pixel 6a, aston: OnePlus 12R);
# each has manifest/<codename lowercase>.xml with its device, kernel and vendor trees.
phone=0; [ "$target" != emulator ] && phone=1
device="$target"
device_manifest="$(echo "$device" | tr '[:upper:]' '[:lower:]').xml"
case "$target" in
    FP4|rav|bluejay|aston|emulator) ;;
    *) die "unknown target '$target' (expected FP4, rav, bluejay, aston or emulator)" ;;
esac
rm -f "${results:?}"/*

export HOME="${HOME:-/root}"
git config --global user.name  >/dev/null || git config --global user.name CandyOS
git config --global user.email >/dev/null || git config --global user.email candyos@localhost
git config --global color.ui false

# About 4 GB of RAM per job keeps javac, R8 and the linker from being killed.
ram_gb=$(awk '/MemTotal/ {print int($2 / 1048576 + 0.5)}' /proc/meminfo)
jobs=$((ram_gb / 4))
[ "$jobs" -le "$(nproc)" ] || jobs=$(nproc)
[ "$jobs" -ge 1 ] || jobs=1

"$CANDYOS_ROOT/scripts/candyos-fetch-apps.sh"
if [ ! -d "$tree/.repo" ]; then
    # Shallow: history alone would be well over 100 GB.
    (cd "$tree" && repo init --depth=1 --git-lfs --no-clone-bundle \
        -u "$LINEAGE_MANIFEST_URL" -b "$LINEAGE_BRANCH" </dev/null)
fi
"$CANDYOS_ROOT/scripts/candyos-init.sh" "$tree"

# FP4 device/kernel/vendor trees come from manifest/fp4.xml, installed
# before the sync so one sync pulls them. An emulator build does not
# need them, so the manifest comes back out.
# Only this build's device manifest is installed; the others come back out.
# candyos.xml, CandyOS's own manifest, is not a device manifest and always stays.
for m in "$CANDYOS_ROOT"/manifest/*.xml; do
    [ "$(basename "$m")" != candyos.xml ] || continue
    rm -f "$tree/.repo/local_manifests/$(basename "$m")"
done
if [ "$phone" = 1 ]; then
    cp "$CANDYOS_ROOT/manifest/$device_manifest" "$tree/.repo/local_manifests/$device_manifest"
    echo "candyos: installed manifest/$device_manifest -> $tree/.repo/local_manifests/$device_manifest"
fi

# Signing keys. An FP4 build is signed with CandyOS's own release keys, so
# phones accept its OTA updates (the Updater only installs updates signed
# like the installed build). The keys live on the build server only, in
# CANDYOS_KEYS_DIR (default ~/.android-certs of the user the runner runs
# as), never in git. For the build they are copied into
# vendor/lineage-priv/keys, which LineageOS 21+ reads (keys.mk + BUILD.bazel),
# and removed again when the build ends. Emulator builds use test keys.
keys_src="${CANDYOS_KEYS_DIR:-$HOME/.android-certs}"
keys_dst="$tree/vendor/lineage-priv/keys"
remove_build_keys() { rm -rf "$tree/vendor/lineage-priv"; }
remove_build_keys
if [ "$phone" = 1 ]; then
    if [ "${CANDYOS_TEST_KEYS:-0}" = 1 ]; then
        echo "candyos: WARNING: CANDYOS_TEST_KEYS=1, building $device with public test keys;" \
            "OTA updates to this build will need a wipe once release keys are used"
    else
        missing=""
        for k in releasekey platform shared media networkstack sdk_sandbox bluetooth nfc; do
            for ext in pk8 x509.pem; do
                [ -r "$keys_src/$k.$ext" ] || missing="$missing $k.$ext"
            done
        done
        [ -z "$missing" ] || die "release keys missing in $keys_src:$missing
  Generate them once on this server (see docs/ota.md, 'Release keys'), or set
  CANDYOS_KEYS_DIR in the runner's .env to where they are."
        mkdir -p "$keys_dst"
        chmod 700 "$tree/vendor/lineage-priv" "$keys_dst"
        cp "$keys_src"/*.pk8 "$keys_src"/*.x509.pem "$keys_dst"/
        chmod 600 "$keys_dst"/*
        echo "PRODUCT_DEFAULT_DEV_CERTIFICATE := vendor/lineage-priv/keys/releasekey" \
            > "$keys_dst/keys.mk"
        cat > "$keys_dst/BUILD.bazel" <<'BAZEL'
filegroup(
    name = "android_certificate_directory",
    srcs = glob([
        "*.pk8",
        "*.pem",
    ]),
    visibility = ["//visibility:public"],
)
BAZEL
        trap remove_build_keys EXIT
        echo "candyos: signing with the release keys in $keys_src"
    fi
fi

# A cancelled run can die in the middle of "repo sync" or a patch replay and
# leave git's lock files behind (run #9: libdmabufheap.git/shallow.lock), and
# every later sync then refuses to touch that project. Only one build runs at
# a time (concurrency: candyos-build), so once no repo/git process is working
# in this tree, any lock file left is stale: clear them, and abandon any
# half-finished "git am" in the patched projects (the sync replays them anyway).
if ! pgrep -f "($tree/\.repo/repo/main\.py|git .*$tree)" >/dev/null 2>&1; then
    stale="$(find "$tree/.repo/projects" "$tree/.repo/project-objects" \
        -name '*.lock' -type f 2>/dev/null || true)"
    if [ -n "$stale" ]; then
        echo "candyos: clearing $(printf '%s\n' "$stale" | wc -l) stale git lock file(s) from a cancelled run"
        printf '%s\n' "$stale" | sed 's/^/candyos:   /'
        printf '%s\n' "$stale" | xargs -r -d '\n' rm -f
    fi
    for pair in "${CANDYOS_PATCHED[@]}"; do
        path="${pair##*[[:space:]]}"
        [ -d "$tree/$path/.git" ] || [ -f "$tree/$path/.git" ] || continue
        gitdir="$(git -C "$tree/$path" rev-parse --absolute-git-dir 2>/dev/null)" || continue
        rm -f "$gitdir/index.lock"
        if [ -d "$gitdir/rebase-apply" ] || [ -d "$gitdir/rebase-merge" ]; then
            echo "candyos: abandoning a half-applied patch series in $path"
            git -C "$tree/$path" am --abort >/dev/null 2>&1 \
                || git -C "$tree/$path" rebase --abort >/dev/null 2>&1 || true
        fi
    done

    # The server's tree only ever holds the last build's patch series (never
    # hand-made work), and the runner builds different branches in turn: a
    # theme-engine build leaves more frameworks-base commits than fp4-test's
    # series has, which candyos-sync.sh's guard rightly refuses for a human's
    # tree. Here, reset each patched project to plain LineageOS first; the sync
    # re-applies this branch's series.
    for pair in "${CANDYOS_PATCHED[@]}"; do
        path="${pair##*[[:space:]]}"
        [ -d "$tree/$path/.git" ] || [ -f "$tree/$path/.git" ] || continue
        if git -C "$tree/$path" rev-parse --verify -q "m/$LINEAGE_BRANCH" >/dev/null; then
            git -C "$tree/$path" reset -q --hard >/dev/null 2>&1 || true
            git -C "$tree/$path" checkout -q --detach "m/$LINEAGE_BRANCH" >/dev/null 2>&1 \
                && echo "candyos: reset $path to $LINEAGE_BRANCH for this build's patches"
        fi
    done
fi

# Disk space (build #39, the first moto g8 build, ran out at 75%): a second phone needs
# a whole second product folder. Before each phone build, drop what's safe to lose:
# earlier builds' files in the results folder (they're on GitHub once published), other
# phones' product folders (their compiled intermediates in out/soong are kept, so they
# don't rebuild from scratch) and this phone's old packaging leftovers.
free_gb() { df -BG --output=avail "$1" | tail -n 1 | tr -dc '0-9'; }
echo "candyos: $(free_gb "$tree") GB free before cleaning"
find "$results" -maxdepth 1 -type f \( -name '*.zip' -o -name '*.img' -o -name '*.txt' \
    -o -name '*.log' \) -delete 2>/dev/null || true
if [ "$phone" = 1 ] && [ -d "$tree/out/target/product" ]; then
    for other in "$tree"/out/target/product/*/; do
        name="$(basename "$other")"
        [ "$name" = "$device" ] && continue
        echo "candyos: removing out/target/product/$name (another phone's output)"
        rm -rf "$other"
    done
    rm -rf "$tree/out/target/product/$device/obj/PACKAGING" \
        "$tree/out/target/product/$device"/lineage-*.zip \
        "$tree/out/target/product/$device"/*-ota-*.zip \
        "$tree/out/target/product/$device"/*target_files*.zip 2>/dev/null || true
fi
rm -rf "$tree/out/dist" 2>/dev/null || true
command -v ccache >/dev/null && ccache -M 50G >/dev/null 2>&1 || true
have="$(free_gb "$tree")"
echo "candyos: $have GB free for the build"
# (before the sync, which needs room too)
# a phone's first build needs roughly 150 GB, later ones much less
if [ "${have:-0}" -lt 60 ]; then
    df -h "$tree"
    die "only ${have} GB free on the build server; a build needs at least 60 GB (first build of a phone ~150 GB)"
fi

"$CANDYOS_ROOT/scripts/candyos-sync.sh" "$tree" -j8 --no-tags --force-sync

# A privileged app missing a privapp-permissions entry builds fine and then stops
# the phone from booting (builds #22 and #28): catch it before the 2-hour build.
python3 "$CANDYOS_ROOT/scripts/candyos-check-privapp.py" "$tree" "$CANDYOS_ROOT/apps" ||
    die "a privileged app needs a privapp-permissions entry (see above)"

# Built-in apps don't ask for permissions, as on CM11: pre-grant each one the
# runtime permissions it asks for (installed into the SetupWizard slot).
python3 "$CANDYOS_ROOT/scripts/candyos-gen-default-perms.py" "$tree" "$CANDYOS_ROOT/apps" \
    "$tree/packages/apps/SetupWizard/default-permissions-candyos-apps.xml" ||
    die "could not generate the built-in apps' default permissions"

echo "candyos: building $target with -j$jobs"
rm -f "$tree/out/error.log"
status=0
(
    set +eu
    cd "$tree" || exit 1
    source build/envsetup.sh >/dev/null
    if [ "$phone" = 1 ]; then
        # breakfast fetches anything still missing and lunches the
        # device; bacon is the flashable OTA package. Plain m with
        # our job count, not mka/brunch, so a 32 GB server is not
        # handed one job per core.
        # Builds from this server are CandyOS nightlies, numbered by GitHub's
        # run number; About phone shows 24.0-<date>-NIGHTLY-build<N>-FP4. A tested
        # nightly becomes a stable by promotion (the same zip; promote.yml).
        if [ -n "${GITHUB_RUN_NUMBER:-}" ]; then
            export RELEASE_TYPE=NIGHTLY
            export CANDYOS_BUILD_ID="build$GITHUB_RUN_NUMBER"
        fi
        breakfast "$device" || exit 1
        # Old packages would be mistaken for this build's: clear them first.
        rm -f out/target/product/"$device"/lineage-*.zip
        m -k -j"$jobs" bacon
    else
        lunch lineage_sdk_phone_x86_64-aosp_current-userdebug || exit 1
        m -k -j"$jobs"
    fi
) 2>&1 | tee "$results/build.log" || status=$?

if [ "$status" -ne 0 ]; then
    if [ -s "$tree/out/error.log" ]; then
        cp "$tree/out/error.log" "$results/error.log"
    else
        tail -n 400 "$results/build.log" > "$results/error.log"
    fi
    grep -E '(^|[^[:alnum:]_])error:|^FAILED:' "$results/error.log" |
        awk '!seen[$0]++' > "$results/errors.txt" || true
    [ -s "$results/errors.txt" ] || tail -n 60 "$results/error.log" > "$results/errors.txt"
    rm -f "$results/build.log"
    die "build failed, $(wc -l < "$results/errors.txt") error line(s) in $results/errors.txt"
fi
rm -f "$results/build.log"

if [ "$phone" = 1 ]; then
    out="$tree/out/target/product/$device"
    # Newest flashable package, plus whichever install images this
    # device produces (A/B: boot carries recovery; super_empty only
    # on retrofitted dynamic-partition devices).
    # This build's package: by its build number when it has one.
    if [ -n "${GITHUB_RUN_NUMBER:-}" ]; then
        zip="$(ls "$out"/lineage-*-build"$GITHUB_RUN_NUMBER"-*.zip 2>/dev/null | head -1)"
    else
        zip="$(ls -t "$out"/lineage-*.zip 2>/dev/null | head -1)"
    fi
    [ -n "$zip" ] || die "build passed but no lineage-*.zip in $out"
    # The OTA certificate inside the zip must be the release key's, or phones
    # running this build would refuse every later update.
    if [ -d "$keys_dst" ]; then
        want="$(openssl x509 -noout -fingerprint -sha256 -in "$keys_dst/releasekey.x509.pem")"
        got="$(unzip -p "$zip" META-INF/com/android/otacert | openssl x509 -noout -fingerprint -sha256)"
        [ "$want" = "$got" ] || die "$(basename "$zip") is not signed with the release key
  expected $want
  found    $got"
        echo "candyos: $(basename "$zip") is signed with the release key ($want)"
    fi
    cp "$zip" "$results/"
    for img in boot.img init_boot.img vendor_boot.img vendor_kernel_boot.img recovery.img \
            super_empty.img dtbo.img vbmeta.img; do
        [ -f "$out/$img" ] && cp "$out/$img" "$results/"
    done
    (cd "$results" && sha256sum -- * > sha256sums.txt)
    echo "candyos: build passed: $results/$(basename "$zip")"
    ls -lh "$results"
else
    "$CANDYOS_ROOT/scripts/candyos-build-avd-zip.sh" --skip-build "$tree"
    mv "$CANDYOS_ROOT/CandyOS-AndroidStudio-x86_64.zip" "$results/"
    echo "candyos: build passed: $results/CandyOS-AndroidStudio-x86_64.zip"
fi
