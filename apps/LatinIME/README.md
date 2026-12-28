# CM11 keyboard (CyanogenMod 11's LatinIME)

CyanogenMod 11's keyboard (`com.android.inputmethod.latin`), from the `cm-11.0`
branch of CyanogenMod/android_packages_inputmethods_LatinIME, with its built
dictionaries (English, German, Spanish, French, Italian, Brazilian Portuguese,
Russian). It replaces LineageOS's keyboard in packages/inputmethods/LatinIME.

## What CandyOS changed

Only what Android 10-17 requires:

- **Native engine:** built with the current NDK and libc++. The pre-C++11
  `hash_map` is gone, so `utils/hash_map_compat.h` maps it to
  `std::unordered_map`, which the code's own TODO already asked for.
- **AndroidX** instead of the Android support library.
- **inputmethodcommon** (the shared "Input languages" settings entry) is
  vendored from frameworks/opt/inputmethodcommon, cm-11.0, under
  `third_party/`.
- `Canvas.clipRegion` (removed in API 26) became `clipPath` of the same region.
- Views that borrowed framework-private ids (`@+android:id/...`) got their own.
- Manifest: SDK levels set in Android.bp (target 29), `exported` on every
  component with an intent filter.
- tests/ and tools/ (dicttool, make-keyboard-text) aren't built, and the source
  word lists behind the dictionaries were left out.
