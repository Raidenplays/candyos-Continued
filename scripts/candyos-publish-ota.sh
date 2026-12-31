#!/usr/bin/env bash
# CandyOS OTA publishing: make a finished device build available to phones'
# Updater (Settings > System updates).
#
# Usage: candyos-publish-ota.sh <lineage-tree> [device]   (device defaults to FP4)
#
# Run on the build server after candyos-server-build.sh succeeds: the "Build
# CandyOS" workflow does it after every FP4 build (GH_TOKEN is the workflow's
# token), or by hand with the gh CLI signed in to an account that can push to
# the repo. It:
#   1. uploads the flashable zip to a GitHub Release (candyos-<device>-<date>),
#   2. adds the build to <device>.json on the repo's "ota" branch (newest
#      first, the last five kept), which every CandyOS build's Updater reads
#      (lineage.updater.uri, set in vendor/lineage by CandyOS).
#
# The phone then offers the build as an update. Updates verify against the
# signing keys of the installed build, so keep signing every build with the
# same keys.
set -euo pipefail

REPO="${CANDYOS_REPO:-Raidenplays/candyos-Continued}"
KEEP=5
here="$(cd "$(dirname "$0")" && pwd)"

die() { echo "candyos-publish-ota: $*" >&2; exit 1; }

tree="${1:-}"; device="${2:-FP4}"
[ -n "$tree" ] || die "usage: $0 <lineage-tree> [device]"
out="$tree/out/target/product/$device"
prop="$out/system/build.prop"
[ -f "$prop" ] || die "no $prop - build $device first"
zip="$(ls -t "$out"/lineage-*-"$device".zip 2>/dev/null | head -1)"
[ -n "$zip" ] || die "no flashable zip in $out"
# CandyOS branding: the build system names the zip lineage-<version>-<device>.zip;
# publish it as candyos-<version>-<device>.zip (a hard link, same bytes).
named="$(mktemp -d)"
ln "$zip" "$named/candyos-$(basename "$zip" | sed 's/^lineage-//')" 2>/dev/null ||
    cp "$zip" "$named/candyos-$(basename "$zip" | sed 's/^lineage-//')"
zip="$(ls "$named"/candyos-*.zip)"
command -v gh >/dev/null || die "the gh CLI is needed (and signed in)"

size=$(stat -c %s "$zip")
[ "$size" -lt 2147483648 ] || die "$(basename "$zip") is over GitHub's 2 GiB release file limit"

datetime=$(sed -n 's/^ro.build.date.utc=//p' "$prop")
tag="candyos-$(echo "$device" | tr '[:upper:]' '[:lower:]')-$(date -u -d "@$datetime" +%Y%m%d-%H%M)"
file="$(basename "$zip")"
url="https://github.com/$REPO/releases/download/$tag/$file"

echo "candyos: publishing $file as $tag"
gh release view "$tag" --repo "$REPO" >/dev/null 2>&1 ||
    gh release create "$tag" --repo "$REPO" --prerelease \
        --title "CandyOS $device $(date -u -d "@$datetime" +%Y-%m-%d)" \
        --notes "CandyOS build for $device. On a phone already running CandyOS: Settings > System updates. First install: flash dtbo.img and recovery.img from this page, then sideload the zip in CandyOS Recovery (docs/install-webusb.md)."
gh release upload "$tag" "$zip" --repo "$REPO" --clobber
# The images a first install flashes before sideloading the zip (the FP4
# guide: dtbo, then CandyOS Recovery), so a fresh phone needs only this page.
for img in dtbo.img recovery.img; do
    [ -f "$out/$img" ] && gh release upload "$tag" "$out/$img" --repo "$REPO" --clobber
done

entry="$(python3 "$here/candyos-ota-entry.py" "$zip" "$prop" "$url")"

work="$(mktemp -d)"; trap 'rm -rf "$work" "$named"' EXIT
git clone -q "https://github.com/$REPO.git" "$work/ota"
cd "$work/ota"
if git ls-remote --exit-code --heads origin ota >/dev/null 2>&1; then
    git checkout -q ota
else
    git checkout -q --orphan ota
    git rm -rqf .
    printf '# CandyOS OTA\n\nBuild lists read by the CandyOS Updater (one JSON file per device).\nWritten by scripts/candyos-publish-ota.sh; do not edit by hand.\n' > README.md
fi
list="$device.json"
[ -f "$list" ] || echo "[]" > "$list"
python3 - "$list" "$KEEP" <<EOF
import json, sys
path, keep = sys.argv[1], int(sys.argv[2])
entry = json.loads('''$entry''')
builds = [b for b in json.load(open(path)) if b.get("datetime") != entry["datetime"]]
builds.insert(0, entry)
json.dump(builds[:keep], open(path, "w"), indent=2)
EOF
git add -A
git -c user.name="CandyOS build" -c user.email="candyos@users.noreply.github.com" \
    commit -q -m "OTA: $device $tag"
# Push with the workflow's token (GH_TOKEN), or else the gh login's.
token="${GH_TOKEN:-$(gh auth token)}"
git push -q "https://x-access-token:$token@github.com/$REPO.git" HEAD:ota
echo "candyos: $device phones will now be offered $file"
