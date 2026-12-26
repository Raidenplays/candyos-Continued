# Gallery (CyanogenMod 11)

The KitKat Gallery, `com.android.gallery3d`, as CyanogenMod 11 shipped it:
`cm-11.0` `packages/apps/Gallery2` (from the LineageOS mirror), Android 4.4's
Gallery with CyanogenMod's additions, including CodeAurora's video player
(bookmarks, streaming settings, speaker switch). It includes the photo editor,
the video trimmer and the home screen widget. CandyOS ports CyanogenMod 11's
versions of the apps because it plans to bring back the CM11 theme engine. It replaces LineageOS's Glimpse: `candyos-sync.sh`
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
| CyanogenMod video player | The hidden MediaPlayer metadata (pause/seek availability, a stream's server timeout) is not available, so pausing and seeking are always offered and the default timeout is used, as for a stream without metadata. Forcing media to the speaker while a headset is plugged in needs a hidden call; only the speakerphone switch is left. The streaming settings (RTP ports, buffer, APN) are kept in the app's preferences: writing them into the system settings table or system properties is no longer allowed for apps (it crashed at boot), and the APN list cannot be read. |
| CyanogenMod storage | CM's configurable camera storage (`getCameraBucketId()`) is kept. CM's "date taken" in saved edits was off by a factor of 1000; it uses the correct units. |

Removed: Android Beam (no longer in the platform), the launcher alias and
trampoline for the old Camera app (the Camera port will provide its own), and the unfinished `com.android.photos` rewrite that the
donor shipped but never showed.

## Tested

On the Android 17 emulator, 2026-12-26, after the move to CyanogenMod 11's
version: albums, grid, photo view, video playback in CM's player, and the
streaming settings.

Before that, on the AOSP 4.4.4 version, on emulators, 2026-12-18:

* Android 17: albums, grid, photo view, editor filters, saving an edit with
  the original kept, rotate, delete. It is given the system gallery role and
  its permissions with no extra configuration.
* Android 11: the same, plus crop, the rest of the editor's adjustments,
  details, sorting by time, video playback, trimming, slideshow and picking a
  photo for another app.

Not tested: a real phone, the Soong build (`Android.bp`), set as wallpaper,
the widget, printing, sharing, muting a video, and undoing a saved edit.
"Group by location" depends on the device having a geocoder.
