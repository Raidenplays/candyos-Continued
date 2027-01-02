#!/usr/bin/env bash
# CandyOS OTA publishing: make a finished device build available to phones'
# Updater (Settings > System updates) as a nightly.
#
# Usage: candyos-publish-ota.sh <lineage-tree> [device]   (device defaults to FP4)
#
# Run on the build server after candyos-server-build.sh succeeds: the "Build
# CandyOS" workflow does it after every FP4 build (GH_TOKEN is the workflow's
# token), or by hand with the gh CLI signed in to an account that can push to
# the repo. It:
#   1. uploads the flashable zip to a GitHub Release (candyos-<device>-<date>),
#   2. adds the build to <device>.json on the repo's "ota" branch, the nightly
#      list, which every CandyOS build's Updater reads (lineage.updater.uri, set
#      in vendor/lineage by CandyOS) on the "Stable + nightlies" branch.
# Its Updater entry is also kept in the release (ota-entry.json), so a tested
# nightly can later be promoted to the stable list (<device>-stable.json) by
# scripts/candyos-promote-stable.sh without rebuilding.
#
# The phone then offers the build as an update. Updates verify against the
# signing keys of the installed build, so keep signing every build with the
# same keys.
set -euo pipefail

REPO="${CANDYOS_REPO:-Raidenplays/candyos-Continued}"
# Only the newest build is offered; an A/B phone keeps the previous one on its other slot
# and falls back to it by itself. GitHub keeps this release and the one before it.
KEEP=1
KEEP_RELEASES=2
# The build number (GitHub's run number) names the zip and the release, so versions go up.
# The build number; CANDYOS_PUBLISH_BUILD publishes an earlier build's package
# (a publish-only run has a run number of its own).
num="${CANDYOS_PUBLISH_BUILD:-${GITHUB_RUN_NUMBER:-}}"
here="$(cd "$(dirname "$0")" && pwd)"
# The commit built: the checkout's own (a nightly started by the schedule has
# GITHUB_SHA of the default branch, not of the branch it built).
GITHUB_SHA="$(git -C "$here" rev-parse HEAD 2>/dev/null || echo "${GITHUB_SHA:-}")"

die() { echo "candyos-publish-ota: $*" >&2; exit 1; }

tree="${1:-}"; device="${2:-FP4}"
[ -n "$tree" ] || die "usage: $0 <lineage-tree> [device]"
out="$tree/out/target/product/$device"
prop="$out/system/build.prop"
[ -f "$prop" ] || die "no $prop - build $device first"
# The package of build $num (lineage-<version>-NIGHTLY-build<num>-<device>.zip);
# never just the newest file, which picked an old package once.
if [ -n "$num" ]; then
    zip="$(ls "$out"/lineage-*-build"$num"-"$device".zip 2>/dev/null | head -1)"
    [ -n "$zip" ] || die "no package for build $num in $out"
else
    zip="$(ls -t "$out"/lineage-*-"$device".zip 2>/dev/null | head -1)"
fi
[ -n "$zip" ] || die "no flashable zip in $out"
echo "candyos: publishing $(basename "$zip")"
# CandyOS branding: the build system names the zip lineage-<version>-<device>.zip;
# publish it as candyos-<version>-<device>.zip (a hard link, same bytes).
named="$(mktemp -d)"
if [ -n "$num" ]; then
    pubname="candyos-$num-$(date -u +%Y%m%d)-$device.zip"
else
    pubname="candyos-$(basename "$zip" | sed 's/^lineage-//')"
fi
ln "$zip" "$named/$pubname" 2>/dev/null || cp "$zip" "$named/$pubname"
zip="$(ls "$named"/candyos-*.zip)"
command -v gh >/dev/null || die "the gh CLI is needed (and signed in)"

size=$(stat -c %s "$zip")
[ "$size" -lt 2147483648 ] || die "$(basename "$zip") is over GitHub's 2 GiB release file limit"

datetime=$(sed -n 's/^ro.build.date.utc=//p' "$prop")
tag="candyos-$(echo "$device" | tr '[:upper:]' '[:lower:]')-$(date -u -d "@$datetime" +%Y%m%d-%H%M)"
file="$(basename "$zip")"
url="https://github.com/$REPO/releases/download/$tag/$file"

echo "candyos: publishing $file as $tag"
# Changelog: the written section for this build in docs/changelog.md, else the commits
# since the build the feed offered until now (its "commit").
prev_commit="$(gh api "repos/$REPO/contents/$device.json?ref=ota" --jq .content 2>/dev/null |
    base64 -d 2>/dev/null | python3 -c 'import json,sys
try:
    d=json.load(sys.stdin); d=d.get("response",d) if isinstance(d,dict) else d
    print(d[0].get("commit","") if d else "")
except Exception: print("")' || true)"
notes="$(mktemp)"
python3 "$here/candyos-changelog.py" "${num:-?}" "$device" "$prev_commit" "${GITHUB_SHA:-}" \
    > "$notes" || echo "CandyOS build for $device." > "$notes"
title="CandyOS $device $(date -u -d "@$datetime" +%Y-%m-%d)"
[ -n "$num" ] && title="CandyOS $device build $num ($(date -u -d "@$datetime" +%Y-%m-%d))"
gh release view "$tag" --repo "$REPO" >/dev/null 2>&1 ||
    gh release create "$tag" --repo "$REPO" --prerelease --title "$title" --notes-file "$notes"
gh release upload "$tag" "$zip" --repo "$REPO" --clobber
# The images a first install flashes before sideloading the zip (the FP4
# guide: dtbo, then CandyOS Recovery), so a fresh phone needs only this page.
# Every image a first install can need: the FP4 and moto g8 flash dtbo and recovery,
# the Pixel 6a and OnePlus 12R boot, dtbo and vendor_boot (their install guides list which).
for img in dtbo.img recovery.img boot.img vendor_boot.img init_boot.img vendor_kernel_boot.img; do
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
if "${GITHUB_SHA:-}":
    entry["commit"] = "${GITHUB_SHA:-}"
builds = [b for b in json.load(open(path)) if b.get("datetime") != entry["datetime"]]
builds.insert(0, entry)
json.dump(builds[:keep], open(path, "w"), indent=2)
json.dump(entry, open("$work/ota-entry.json", "w"), indent=2)
EOF
gh release upload "$tag" "$work/ota-entry.json" --repo "$REPO" --clobber
git add -A
git -c user.name="CandyOS build" -c user.email="candyos@users.noreply.github.com" \
    commit -q -m "OTA: $device $tag"
# Push with the workflow's token (GH_TOKEN), or else the gh login's.
token="${GH_TOKEN:-$(gh auth token)}"
git push -q "https://x-access-token:$token@github.com/$REPO.git" HEAD:ota
echo "candyos: $device phones will now be offered $file"

# Stop hosting old builds: keep this release and the one before it (a known-good build to
# sideload by hand if ever needed), delete the older ones with their tags.
prefix="candyos-$(echo "$device" | tr '[:upper:]' '[:lower:]')-"
# Builds promoted to stable stay hosted while the stable list offers them.
stable_tags="$(python3 -c 'import json,sys
try:
    for b in json.load(open(sys.argv[1])):
        for f in b.get("files", []): print(f["url"].split("/")[-2])
except Exception: pass' "$device-stable.json")"
# Newest first by the tag's own time (candyos-fp4-YYYYMMDD-HHMM); a release's
# createdAt is its commit's date, which once deleted the newest release.
gh api "repos/$REPO/releases?per_page=100" --jq ".[].tag_name" 2>/dev/null |
    grep "^$prefix[0-9]\{8\}-[0-9]\{4\}\$" | sort -r | tail -n +$((KEEP_RELEASES + 1)) |
while read -r old; do
    [ -n "$old" ] || continue
    if printf '%s\n' "$stable_tags" | grep -qx "$old"; then continue; fi
    echo "candyos: removing old release $old"
    gh release delete "$old" --repo "$REPO" --yes --cleanup-tag || true
done
