# CandyOS's own sounds

Ringtones, notifications and alarms in the spirit of CyanogenMod 11's
(short, bright, synthesised), with candy names: 13 ringtones, 8 notifications, 4 alarms, plus a ringtone for each
Android dessert from Cupcake (1.5) to Quince Tart (10, Google's internal name), each in
that version's spirit.

They're synthesised from scratch by `scripts/candyos-gen-ringtones.py` (no samples),
so they're CandyOS's own, released under CC0 (public domain). Ringtones and alarms are tagged
`ANDROID_LOOP=true` so the phone loops them seamlessly.

Regenerate: `python3 scripts/candyos-gen-ringtones.py vendor/candyos/audio/candy`
