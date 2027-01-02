#!/usr/bin/env bash
# CandyOS stables: promote a tested nightly to the stable branch.
#
# Usage: candyos-promote-stable.sh <device> <build number>
#        e.g. candyos-promote-stable.sh FP4 41
#
# Like CyanogenMod's stables, a CandyOS stable is a nightly that was tested on
# the phone. Nothing is rebuilt: the nightly's own zip (same bytes, same
# signature, the one that was tested) is added to <device>-stable.json on the
# repo's "ota" branch, the list read by phones whose Updater is on the
# "Stable" branch, and its GitHub release is marked as the stable one. The
# nightly publisher keeps a promoted build's release while the stable list
# offers it.
#
# Run by the "Promote to stable" workflow (promote.yml) with its token, or by
# hand with the gh CLI signed in to an account that can push to the repo.
set -euo pipefail

REPO="${CANDYOS_REPO:-Raidenplays/candyos-Continued}"
# Stables offered: the newest one (older stables stay in the list, and hosted,
# for a by-hand reinstall).
KEEP=2

die() { echo "candyos-promote-stable: $*" >&2; exit 1; }

device="${1:-}"; num="${2:-}"
[ -n "$device" ] && [ -n "$num" ] || die "usage: $0 <device> <build number>"
case "$num" in *[!0-9]*) die "the build number is a number, like 41" ;; esac
command -v gh >/dev/null || die "the gh CLI is needed (and signed in)"

prefix="candyos-$(echo "$device" | tr '[:upper:]' '[:lower:]')-"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT

# The nightly's release: the one holding candyos-<num>-<date>-<device>.zip.
tag=""
while read -r t; do
    [ -n "$t" ] || continue
    if gh release view "$t" --repo "$REPO" --json assets --jq '.assets[].name' 2>/dev/null |
            grep -q "^candyos-$num-[0-9]\{8\}-$device\.zip\$"; then
        tag="$t"; break
    fi
done < <(gh api "repos/$REPO/releases?per_page=100" --jq '.[].tag_name' | grep "^$prefix" || true)
[ -n "$tag" ] || die "no published $device build $num (only the last two nightlies and promoted stables stay on GitHub)"
echo "candyos: promoting $device build $num ($tag) to stable"

# Its Updater entry: saved in the release by the publisher, or (for builds
# published before that) the nightly list's entry if it's still this build.
git clone -q "https://github.com/$REPO.git" "$work/ota"
cd "$work/ota"
git checkout -q ota || die "no ota branch yet"
if gh release download "$tag" --repo "$REPO" --pattern ota-entry.json --dir "$work" 2>/dev/null; then
    cp "$work/ota-entry.json" "$work/entry.json"
else
    python3 - "$device.json" "$num" "$device" > "$work/entry.json" <<'EOF' ||
import json, re, sys
path, num, device = sys.argv[1:]
for b in json.load(open(path)):
    if any(re.fullmatch(rf"candyos-{num}-\d{{8}}-{re.escape(device)}\.zip", f["filename"])
           for f in b.get("files", [])):
        print(json.dumps(b)); break
else:
    sys.exit(1)
EOF
        die "build $num's Updater entry isn't saved in its release or the nightly list"
fi

list="$device-stable.json"
[ -f "$list" ] || echo "[]" > "$list"
python3 - "$list" "$work/entry.json" "$KEEP" <<'EOF'
import json, sys
path, entry_path, keep = sys.argv[1], sys.argv[2], int(sys.argv[3])
entry = json.load(open(entry_path))
entry["type"] = "stable"
builds = [b for b in json.load(open(path)) if b.get("datetime") != entry["datetime"]]
builds.append(entry)
builds.sort(key=lambda b: b.get("datetime", 0), reverse=True)
json.dump(builds[:keep], open(path, "w"), indent=2)
EOF
git add -A
if git diff --cached --quiet; then
    echo "candyos: build $num is already the $device stable"
else
    git -c user.name="CandyOS build" -c user.email="candyos@users.noreply.github.com" \
        commit -q -m "OTA: $device build $num is stable"
    token="${GH_TOKEN:-$(gh auth token)}"
    git push -q "https://x-access-token:$token@github.com/$REPO.git" HEAD:ota
fi

gh release edit "$tag" --repo "$REPO" --prerelease=false --latest \
    --title "CandyOS $device stable (build $num)" >/dev/null
echo "candyos: $device build $num is now stable; phones on the Stable branch will be offered it"
