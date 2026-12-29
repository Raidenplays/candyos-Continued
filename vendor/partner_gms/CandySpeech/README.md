# CandyOS Speech blobs

Fetched by `scripts/candyos-fetch-apps.sh` (pinned versions and SHA-256s), never committed:

| File | What | License |
|---|---|---|
| `libs/vosk-android.aar` | Vosk speech recognition for Android 0.3.75 (Maven Central `com.alphacephei:vosk-android`) | Apache-2.0 |
| `libs/jna.aar` | JNA 5.18.1, which Vosk calls its native library through | Apache-2.0 / LGPL-2.1 (dual) |
| `model-en-us/` | Vosk small US English model 0.15 (alphacephei.com), unpacked | Apache-2.0 |

`Android.bp` turns the AARs into libraries for `apps/CandySpeech`; `products/gms.mk` installs
the model to `/product/etc/candyos-speech/en-us`, where CandyOS Speech reads it in place.
