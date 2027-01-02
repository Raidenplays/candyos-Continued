#!/bin/bash
# Build and sign a CandyOS theme APK (assets-only) outside the ROM build.
# Usage: candyos-build-theme-apk.sh <theme dir> <keystore> <out.apk>
# Needs Android SDK build-tools (aapt2, zipalign, apksigner) in $BUILD_TOOLS and an
# android.jar in $ANDROID_JAR. The keystore's password is read from $THEME_KEY_PASS and
# never printed. Sounds, pictures and fonts are stored uncompressed, as in the ROM.
set -euo pipefail
dir="$1"; ks="$2"; out="$3"
: "${BUILD_TOOLS:?set BUILD_TOOLS}" "${ANDROID_JAR:?set ANDROID_JAR}" "${THEME_KEY_PASS:?set THEME_KEY_PASS}"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
"$BUILD_TOOLS/aapt2" compile --dir "$dir/res" -o "$work/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$dir/AndroidManifest.xml" \
    -A "$dir/assets" -0 ogg -0 zip -0 jpg -0 png -0 ttf \
    -o "$work/unsigned.apk" "$work/res.zip"
"$BUILD_TOOLS/zipalign" -f -p 4 "$work/unsigned.apk" "$work/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$ks" --ks-pass env:THEME_KEY_PASS \
    --out "$out" "$work/aligned.apk"
"$BUILD_TOOLS/apksigner" verify "$out"
echo "built $out"
