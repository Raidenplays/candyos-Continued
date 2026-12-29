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
- Runtime fixes: preferences and dictionaries use private files
  (`MODE_WORLD_READABLE` is refused since API 24), the emoji pager is the
  AndroidX ViewPager, and the contacts dictionary checks its permission.
- Backing up to the end of a word marks that word for suggestions in place
  (`setComposingRegion` at the editor's real cursor) instead of deleting and
  retyping it by count, which joined words in apps that apply edits late.

## CandyOS additions

- **Paste chips** (`PasteSuggestions`, `PastePictures`): with nothing typed,
  the suggestion strip offers a one-time code that CandyOS Messaging found in
  a text (10 minutes; digits only in number fields), text copied in the last
  3 minutes, a copied picture, and a screenshot from the last 2 minutes
  (after a one-time "Show screenshots here" chip asks for photo access).
  Password fields and sensitive clips show dots. Pictures are copied into the
  keyboard's cache and shared through its own FileProvider: apps that take
  pictures get them via `commitContent`, others through the clipboard and
  Paste. A used chip isn't offered again; nothing is stored or sent.
- **Voice typing** (`VoiceInputPanel`): the mic key opens a KitKat-style panel
  in place of the keys instead of handing off to another app's voice
  keyboard. The platform's speech recognition service listens; the mic key
  only shows when one is installed.
- **Emoji 17.0**: `res/values-v19/emoji-categories.xml` lists all
  fully-qualified Emoji 17.0 emoji (from unicode-emoji-json 0.9.0, MIT) in
  KitKat's tabs; emoji the fonts can't draw are left out at load.
