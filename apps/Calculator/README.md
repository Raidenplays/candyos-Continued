# Calculator (CyanogenMod 11)

CyanogenMod 11's calculator, `com.android.calculator2`, from CyanogenMod
`android_packages_apps_Calculator` at `cm-11.0` (`0770ac6c`): Xlythe's calculator,
with swipeable pages for basic, advanced, hex/binary/decimal, matrices and graphing,
history, a floating calculator bubble that sits over other apps, a home-screen
widget, and downloadable themes.

It replaces the Android 4.4.4 calculator that used to fill this slot.
`candyos-sync.sh` copies this directory to `packages/apps/ExactCalculator`, and the
module takes that name so vendor/lineage's product list picks it up.

The first commit under this directory is the untouched donor.
`git log -p -- apps/Calculator` shows every change. The look is the donor's.

## Try it without building the ROM

```
gradle -p apps/Calculator/standalone assembleRelease
```

Installs as `com.android.calculator2.candyos`, beside any other calculator.

## What changed from the donor, and why

- **Build**: Soong `Android.bp`; the jars CM11 ships in `libs/` (arity, EJML,
  slider, Gson) are imported under CandyOS-only module names. support-v4 becomes
  androidx (`LruCache` is the framework's). The theme attribute `font` is renamed
  `themeFont`, because androidx core defines `font` too. The fragments' own
  `getContext()` is gone, since Fragment has one now.
- **Google Glass**: the Glass screens and the Glass SDK stub are removed; they only
  ever ran on Glass.
- **Floating calculator**: drawn as an app overlay (Android 8+ refuses the old phone
  window type). It asks for "Display over other apps" when that's missing, and stops
  cleanly if the access is taken away.
- **Home-screen shortcut** for the floating calculator: made through Android 8+'s
  shortcut manager.
- **Android 12+ rules**: the widget's buttons use immutable PendingIntents, and every
  component with an intent filter says whether it's exported. Target SDK 29, like the
  other 4.4 ports.
- **Themes**: the store list still comes from CyanogenMod's GitHub; themes install
  through the app store link (Aurora Store on CandyOS).
