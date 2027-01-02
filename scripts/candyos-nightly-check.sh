#!/usr/bin/env bash
# Which phones need a nightly tonight (nightly.yml): prints devices=["FP4",...].
#
# Usage: candyos-nightly-check.sh <branch>     (FORCE=true: every phone)
#
# A phone gets a nightly when it already has a published build (ota/<device>.json)
# and the branch has commits since the one that build was made from. Phones with
# no published build yet are started by hand the first time (Build CandyOS).
set -euo pipefail

REPO="${CANDYOS_REPO:-Raidenplays/candyos-Continued}"
DEVICES="FP4 rav bluejay aston"
branch="${1:-fp4-test}"

head="$(gh api "repos/$REPO/commits/$branch" --jq .sha)"
picked=()
for device in $DEVICES; do
    feed="$(gh api "repos/$REPO/contents/$device.json?ref=ota" --jq .content 2>/dev/null |
        base64 -d 2>/dev/null || true)"
    if [ -z "$feed" ]; then
        echo "$device: no published build yet, skipped" >&2
        continue
    fi
    last="$(printf '%s' "$feed" | python3 -c 'import json,sys
try:
    d=json.load(sys.stdin); print(d[0].get("commit","") if d else "")
except Exception: print("")')"
    if [ "${FORCE:-false}" = true ]; then
        echo "$device: forced" >&2
    elif [ "$last" = "$head" ]; then
        echo "$device: nothing changed since its last nightly, skipped" >&2
        continue
    elif [ -n "$last" ] && [ "$(gh api "repos/$REPO/compare/$last...$head" --jq .ahead_by 2>/dev/null || echo 1)" = 0 ]; then
        echo "$device: no new commits, skipped" >&2
        continue
    else
        echo "$device: changed since ${last:0:8}, building" >&2
    fi
    picked+=("\"$device\"")
done
echo "devices=[$(IFS=,; echo "${picked[*]}")]"
