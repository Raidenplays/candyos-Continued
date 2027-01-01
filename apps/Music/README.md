# Music (CyanogenMod 11's Apollo)

CyanogenMod 11's music player, Apollo (`com.andrew.apollo`), from CyanogenMod
`android_packages_apps_Apollo` at `cm-11.0` (`085099c`): the swipeable Artists /
Albums / Songs / Playlists / Genres / Recent tabs, artist and album profiles with
artwork, the now-playing screen with its queue, favourites, gapless
playback, four home-screen widgets, and Apollo's colour themes.

It replaces the Android 4.4.4 Music app that used to fill this slot.
`candyos-sync.sh` copies this directory to `packages/apps/Twelve` and the module takes
the name `Twelve` (los-24's media3 player is removed from the manifest), so
vendor/lineage's product list picks it up. It overrides `Music`, as it always did.

The first commit under this directory is the untouched donor source.
`git log -p -- apps/Music` shows every change made to it. The look is the donor's.

## Try it without building the ROM

```
gradle -p apps/Music/standalone assembleRelease
```

Needs the Android SDK (platform 37). The APK lands in
`standalone/build/outputs/apk/release/`. It installs as `com.andrew.apollo.candyos`,
beside any other music app. Needs Android 10 or newer.

## What changed from the donor, and why

Everything CandyOS adds is marked `CandyOS:` in the source; the Android 8+ helpers
live in `CandyCompat.java`.

- **Build**: Soong `Android.bp` in place of `Android.mk`; the support-v4 library
  becomes androidx (same classes, new package names). Layouts use `res-auto` for
  Apollo's own attributes, so the package name isn't baked in. `FloatMath` and
  Apache HTTP, both removed from Android, are replaced with `Math` and a plain
  status code.
- **Lock screen, shade, Bluetooth and headset controls**: Apollo's
  `RemoteControlClient` does nothing since Android 10, so the playback service
  publishes a `MediaSession` instead: track, artist, album, artwork, position and
  play / pause / next / previous / seek.
- **Keeping the music playing**: the playback notification is what keeps the
  service foreground, so it now stays while music plays even with Apollo open
  (Android stops background services otherwise). It's on a quiet notification
  channel, keeps Apollo's KitKat notification layout, and shows on the lock screen.
- **Starting from the background**: headset buttons and the widgets start the
  service as a foreground service, which goes foreground at once (Android 8+ rule).
  The idle shutdown timer runs inside the service, since alarms can no longer start
  it. Pausing when headphones are unplugged is registered by the service, because
  Android 8+ doesn't deliver that broadcast to the manifest.
- **Other apps pausing the music**: Apollo also accepts the 4.4 Music app's
  `com.android.music.musicservicecommand`, which CandyOS's Camera, Sound Recorder and
  Messaging send while they record or play.
- **Recent albums widget**: row taps open the app directly; Android 12+ blocks
  activities started from a widget's broadcast.
- **Android 12+ rules**: every `PendingIntent` is immutable (the recents widget's row
  template stays mutable, as row taps fill it in), and every component with an
  intent filter says whether it's exported.
- **Permissions**: asks for the music library permission on first launch and reloads
  once it's granted. Target SDK 29 with legacy storage, like CandyOS's other 4.4
  ports.
- **Deleting songs**: Android 11+ deletes other apps' files only after its own
  confirmation, which Apollo now shows. The lists refresh once you agree.
- **Set as ringtone**: opens "Modify system settings" when Apollo doesn't have it
  yet; set the ringtone again after allowing it.
- **Pin to home screen**: Android 8+ launchers take pin requests; the old
  `INSTALL_SHORTCUT` broadcast is kept only as a fallback.
- **Last.fm**: album and artist info is fetched over HTTPS. Last.fm stopped serving
  artist photos in 2019, and its grey "no photo" star is now skipped, so artists
  without a photo keep Apollo's default artwork.
