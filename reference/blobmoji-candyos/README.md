# CandyOS blob emoji (CandyBlobExtras.ttf)

Blob-style art for the 44 Emoji 15.1-17.0 emoji that Blobmoji (the font CandyOS uses for
blob emoji; github.com/C1710/blobmoji) never drew, so every emoji up to Emoji 17.0 is a
blob on CandyOS. Approved by Raiden from `contact-sheet.png`.

- `derived.py`: the 28 built from Blobmoji's own glyphs (18 facing-right people mirrored;
  lime and brown mushroom recoloured; broken chain, phoenix, head shakes and the new
  families composed from existing blobs).
- `new.py`: the 16 drawn new in the same flat style (16.0: face with bags under eyes,
  fingerprint, leafless tree, root vegetable, harp, shovel, splatter, Sark flag; 17.0:
  distorted face, fight cloud, hairy creature, orca, landslide, trombone, treasure chest,
  ballet dancer).
- `png/`: the font's images, 136x128 (`emoji_u<codepoints>.png`, Noto naming): the 44
  plus the 27 Blobmoji pieces their sequences are made of.
- `build.sh`: builds the font with Noto's tools; `CandyBlobExtras.tmpl.ttx.tmpl` is Noto's
  template with this font's names.

The font is in frameworks/base `data/fonts` (patch `0035`), registered right after Blobmoji
in the emoji fallback chain (`candyos_emoji_font_config.json`, priority -5).

License: SIL Open Font License 1.1 (`OFL.txt`), as Blobmoji, whose art it builds on.
