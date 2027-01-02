# CandyOS's own sounds

Ringtones in the spirit of CyanogenMod 11's (short, bright, synthesised loops),
with candy names: Gumdrop, Jawbreaker, Lollipop, Sherbet and Taffy.

They're synthesised from scratch by `scripts/candyos-gen-ringtones.py` (no samples),
so they're CandyOS's own, released under CC0 (public domain). Each is tagged
`ANDROID_LOOP=true` so the phone loops it seamlessly.

Regenerate: `python3 scripts/candyos-gen-ringtones.py vendor/candyos/audio/candy/ringtones`
