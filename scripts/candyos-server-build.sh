#!/usr/bin/env bash
# CandyOS server build: sync a shallow tree, build the emulator image and
# package it for Android Studio. Run by .github/workflows/build.yml, and
# usable by hand on any machine prepared by candyos-server-setup.sh.
#
# Usage: candyos-server-build.sh <lineage-tree> [results-dir]
#
# Re-running reuses the tree and earlier output. The build keeps going past
# failures, so one run reports as many errors as it can. On failure,
# results-dir gets errors.txt (error lines only) and error.log (full).

set -euo pipefail
. "$(dirname "$0")/common.sh"

[ -n "${1:-}" ] || die "usage: $0 <lineage-tree> [results-dir]"
mkdir -p "$1" "${2:-$CANDYOS_ROOT/results}"
tree="$(cd "$1" && pwd)"
results="$(cd "${2:-$CANDYOS_ROOT/results}" && pwd)"
rm -f "${results:?}"/*
target=lineage_sdk_phone_x86_64-aosp_current-userdebug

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
"$CANDYOS_ROOT/scripts/candyos-sync.sh" "$tree" -j8 --no-tags --force-sync

echo "candyos: building $target with -j$jobs"
rm -f "$tree/out/error.log"
status=0
(
    set +eu
    cd "$tree" || exit 1
    source build/envsetup.sh >/dev/null
    lunch "$target" || exit 1
    m -k -j"$jobs"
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

"$CANDYOS_ROOT/scripts/candyos-build-avd-zip.sh" --skip-build "$tree"
mv "$CANDYOS_ROOT/CandyOS-AndroidStudio-x86_64.zip" "$results/"
echo "candyos: build passed: $results/CandyOS-AndroidStudio-x86_64.zip"
