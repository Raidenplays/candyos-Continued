#!/usr/bin/env bash
# CandyOS: create the release keys FP4 builds are signed with, on the build
# server. Run once, as the user the GitHub runner runs as (root):
#
#   sudo bash scripts/candyos-make-keys.sh [/srv/candyos/lineage]
#
# - Creates only keys that don't exist yet; never overwrites one (a phone's
#   installed build may be signed with it, and replacing it would mean
#   wiping the phone to take the next update).
# - No password on the keys (the build can't use password-protected keys).
# - The certificates name CandyOS only: anyone can read them from an APK or
#   an OTA, so they carry no personal details.
# - Keys stay on this server. Back them up encrypted (see the end of the
#   output); never put them in git.
set -euo pipefail
tree="${1:-/srv/candyos/lineage}"
dir="${CANDYOS_KEYS_DIR:-$HOME/.android-certs}"
make_key="$tree/development/tools/make_key"
subject='/C=CA/O=CandyOS/OU=CandyOS/CN=CandyOS'
[ -x "$make_key" ] || { echo "candyos-make-keys: no $make_key (is $tree a synced Lineage tree?)" >&2; exit 1; }
command -v openssl >/dev/null || { echo "candyos-make-keys: openssl is needed" >&2; exit 1; }

umask 077
mkdir -p "$dir"
chmod 700 "$dir"
made=0
for k in releasekey platform shared media networkstack testkey cyngn-priv-app \
         bluetooth sdk_sandbox verifiedboot nfc; do
    if [ -e "$dir/$k.pk8" ] || [ -e "$dir/$k.x509.pem" ]; then
        if [ -e "$dir/$k.pk8" ] && [ -e "$dir/$k.x509.pem" ]; then
            echo "candyos: $k: already there, kept"
        else
            echo "candyos-make-keys: $k is half there (only one of .pk8/.x509.pem); fix by hand" >&2
            exit 1
        fi
        continue
    fi
    # make_key asks for a password twice; empty means none.
    printf '\n\n' | "$make_key" "$dir/$k" "$subject" >/dev/null 2>&1 || true
    [ -s "$dir/$k.pk8" ] && [ -s "$dir/$k.x509.pem" ] ||
        { echo "candyos-make-keys: make_key failed for $k" >&2; exit 1; }
    echo "candyos: $k: created"
    made=$((made + 1))
done
chmod 600 "$dir"/*

echo
echo "candyos: release key (OTA certificate) fingerprint:"
openssl x509 -noout -fingerprint -sha256 -in "$dir/releasekey.x509.pem"
echo
echo "candyos: $made key(s) created in $dir"
if [ "$made" -gt 0 ]; then
    cat <<MSG

Back these up now, encrypted, in two places (the homelab and an offline USB
drive). Losing them means every CandyOS phone must be wiped to take the next
build. For example (gpg asks for a passphrase: type it yourself, keep it safe,
never paste it in a chat):

  tar -C "$(dirname "$dir")" -czf - "$(basename "$dir")" | gpg -c -o candyos-keys.tar.gz.gpg

Then copy candyos-keys.tar.gz.gpg off this server and delete the local copy.
MSG
fi
