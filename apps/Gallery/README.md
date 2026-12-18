# Gallery (Android 4.4.4)

The KitKat Gallery, `com.android.gallery3d`, from `android-4.4.4_r1`
`packages/apps/Gallery2`, including the photo editor, the video trimmer and
the home screen widget. It replaces LineageOS's Glimpse: `candyos-sync.sh`
copies this directory to `packages/apps/Glimpse`, and the module keeps the
name `Glimpse`.

The first commit under this directory is the untouched donor source, so
`git log -p -- apps/Gallery` shows every change made to it. The look is the
donor's: layouts, drawables, strings and the OpenGL UI are 4.4's own.

## Try it without building the ROM

```
cd apps/Gallery/standalone
gradle assembleRelease
```

This needs the Android SDK (platform 29) and NDK 28. The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer (tested on 11 and 17).
* It cannot be installed on a ROM that already ships an app called
  `com.android.gallery3d`, because the signatures differ.
* Android 14 and newer may warn that the app targets an older version.

## What changed from the donor, and why

| Area | Change |
|---|---|
| Storage | Targets SDK 29 with legacy external storage, as the Music port does, because the Gallery works on file paths throughout. Asks for the storage permission on first open. |
| Album list | Newer MediaProviders reject the donor's `GROUP BY` and `count(*)` queries. Albums are grouped and counted in Java. |
| Dates | Files with no "date taken" sort by modified date instead of landing in 1970. |
| Rotate | MediaProvider no longer accepts a rotation written straight into its database. The rotation is written to the photo's EXIF and the file is rescanned. |
| Editor: saving | The original is copied to `.aux/` first and only replaced once the edited photo is fully written, so a failed save cannot lose a photo. |
| Editor: filters | RenderScript is gone from the platform. The four scripts the editor used, and the built-in effects, are rewritten in C (`jni/filters/rs_effects.c`) behind the same class names (`filtershow/rs/`). |
| Editor: Sharpness | Fixed a crash that was already in the donor. |
| Locations | Read from each photo's EXIF, since the library no longer lists them. |
| Libraries | Support library to AndroidX; Apache HTTP, junit and FloatMath uses replaced. `xmp_toolkit` and `mp4parser` (4.4.4) are in `third_party/`. |
| Notifications, pending intents | Channels and immutability flags added where newer Android requires them. |

Removed: Android Beam (no longer in the platform), the launcher alias for
the old Camera app, and the unfinished `com.android.photos` rewrite that the
donor shipped but never showed.

## Tested

On emulators, 2026-12-18:

* Android 17: albums, grid, photo view, editor filters, saving an edit with
  the original kept, rotate, delete. It is given the system gallery role and
  its permissions with no extra configuration.
* Android 11: the same, plus crop, the rest of the editor's adjustments,
  details, sorting by time, video playback, trimming, slideshow and picking a
  photo for another app.

Not tested: a real phone, the Soong build (`Android.bp`), set as wallpaper,
the widget, printing, sharing, muting a video, and undoing a saved edit.
"Group by location" depends on the device having a geocoder.
