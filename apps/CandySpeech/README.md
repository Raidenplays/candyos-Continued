# CandyOS Speech

Offline speech recognition for CandyOS: an `android.speech.RecognitionService` on the
open-source [Vosk](https://alphacephei.com/vosk/) engine with its small US English model.
Speech is recognized on the phone and never sent anywhere.

It exists so the CM11 keyboard's voice typing works on CandyOS, which ships microG instead of
Google's apps (and so has no other speech service). The keyboard uses it automatically when
it's the only recognizer, or when "Offline voice typing" is on in the keyboard's settings.
Any other app that asks Android to recognize speech can use it too.

- `VoskRecognitionService`: one phrase per session, like Android's other recognizers: partial
  results while you speak, the final text at the pause (or when the caller stops), loudness
  updates for the mic animation, and the standard errors (no speech, no microphone, language
  not available - only English for now).
- `ModelStore`: uses the model installed at `/product/etc/candyos-speech/en-us` in place. A
  standalone APK (for testing on other phones) carries the model in `assets/model-en-us`
  instead and unpacks it once.
- `SpeechSettingsActivity`: what it is, and the microphone permission (pre-granted in the ROM
  by `candyos/default-permissions-speech.xml`; the keyboard opens this screen if it's missing).

Engine and model: `vendor/partner_gms/CandySpeech` (fetched by `scripts/candyos-fetch-apps.sh`).
