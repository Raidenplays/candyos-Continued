#!/bin/bash
# Rebuilds CandyBlobExtras.ttf from png/ with Noto's emoji tools
# (https://github.com/googlefonts/noto-emoji; pip: fonttools, notofonttools).
#   NOTO=/path/to/noto-emoji ./build.sh
# Then copy CandyBlobExtras.ttf over data/fonts/ in frameworks/base (patch 0035).
set -e
cd "$(dirname "$0")"
: "${NOTO:?set NOTO to a noto-emoji checkout}"
( cd "$NOTO" && python3 add_glyphs.py -f "$OLDPWD/CandyBlobExtras.tmpl.ttx.tmpl" \
      -o "$OLDPWD/build.tmpl.ttx" -d "$OLDPWD/png" )
rm -f build.tmpl.ttf && ttx -q build.tmpl.ttx
( cd "$NOTO" && python3 third_party/color_emoji/emoji_builder.py -S \
      "$OLDPWD/build.tmpl.ttf" "$OLDPWD/CandyBlobExtras.ttf" "$OLDPWD/png/emoji_u" )
rm -f build.tmpl.ttx build.tmpl.ttf
echo "built CandyBlobExtras.ttf"
