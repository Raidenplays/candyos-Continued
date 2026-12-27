#!/usr/bin/env bash
# CandyOS patch check: replay every patch series on the CURRENT upstream
# revision without a synced LineageOS tree. Only the files the patches touch
# are downloaded, so this runs in minutes on a laptop or in CI. It proves the
# series apply; it does not compile anything.
#
# Usage: candyos-check-patches.sh [work-dir]
#   work-dir defaults to a temporary directory that is removed afterwards.
#   Pass one to keep the patched checkouts. It is laid out like a LineageOS
#   tree, so candyos-save.sh and candyos-verify.sh accept it.

set -uo pipefail
. "$(dirname "$0")/common.sh"

if [ -n "${1:-}" ]; then
    mkdir -p "$1" || die "cannot create $1"
    TREE="$(cd "$1" && pwd)"
else
    TREE="$(mktemp -d)"
    trap 'rm -rf "$TREE"' EXIT
fi
mkdir -p "$TREE/.repo"

# git am needs a committer; do not depend on the machine having one set.
export GIT_COMMITTER_NAME="${GIT_COMMITTER_NAME:-CandyOS}"
export GIT_COMMITTER_EMAIL="${GIT_COMMITTER_EMAIL:-candyos@localhost}"

# Fetch one project, limited to the files its series touches.
fetch_project() {
    local path="$1" series="$2" dir="$TREE/$1" url base ref="refs/heads/$LINEAGE_BRANCH" branch="$LINEAGE_BRANCH" p
    url="https://github.com/LineageOS/android_${path//\//_}"
    for p in "${CANDYOS_AOSP_PROJECTS[@]}"; do
        if [ "${p%%[[:space:]]*}" = "$path" ]; then
            url="https://android.googlesource.com/${p##*[[:space:]]}"
            ref="refs/tags/$CANDYOS_AOSP_TAG"
            branch="$CANDYOS_AOSP_TAG"
        fi
    done
    base="$(tr -d '[:space:]' < "$CANDYOS_ROOT/patches/$series/BASE")"
    if [ ! -d "$dir/.git" ]; then
        git clone -q --filter=blob:none --no-checkout --depth 1 \
            -b "$branch" "$url" "$dir" || return 1
        # A clone at a tag has no remote branch; point origin/<branch> at it.
        git -C "$dir" rev-parse -q --verify "refs/remotes/origin/$LINEAGE_BRANCH" >/dev/null ||
            git -C "$dir" update-ref "refs/remotes/origin/$LINEAGE_BRANCH" HEAD || return 1
    else
        git -C "$dir" fetch -q --filter=blob:none --depth 1 origin \
            "+$ref:refs/remotes/origin/$LINEAGE_BRANCH" || return 1
    fi
    # The recorded BASE lets git am fall back to a 3-way merge.
    git -C "$dir" fetch -q --filter=blob:none --depth 1 origin "$base" || return 1
    git -C "$dir" update-ref "refs/remotes/m/$LINEAGE_BRANCH" \
        "refs/remotes/origin/$LINEAGE_BRANCH" || return 1
    sed -n 's#^diff --git a/.* b/\(.*\)$#/\1#p' \
        "$CANDYOS_ROOT/patches/$series"/*.patch | sort -u |
        git -C "$dir" sparse-checkout set --no-cone --stdin
}

failed=()
for pair in "${CANDYOS_PATCHED[@]}"; do
    series="${pair%%[[:space:]]*}"
    path="${pair##*[[:space:]]}"
    if ! fetch_project "$path" "$series"; then
        echo "candyos: FAIL: could not fetch $path" >&2
        failed+=("$series")
        continue
    fi
    (reset_project "$TREE/$path" && apply_series "$TREE/$path" "$series") ||
        failed+=("$series")
done

if [ "${#failed[@]}" -gt 0 ]; then
    echo "candyos: patch check FAILED: ${failed[*]}" >&2
    exit 1
fi
echo "candyos: patch check passed, all ${#CANDYOS_PATCHED[@]} series apply to current $LINEAGE_BRANCH"
