# Clock (CyanogenMod 11)

CyanogenMod 11's clock, `com.android.deskclock`, from CyanogenMod
`android_packages_apps_DeskClock` at `cm-11.0` (`16dfc66`): Android 4.4's alarms,
world clock, timers and stopwatch, plus CM's additions: an alarm can switch the
system profile, "add a city" to the world clock (with a locate-me button), a
choice of timer alert sound, random-song alarms, flip and shake actions, and
snoozing to the alarm's own interval during a call.

The first commit under this directory is the untouched donor. The second brings
back what CandyOS's earlier 4.4 clock port had (the in-tree datetimepicker and
ViewPager, exported flags, target SDK 29, the exact-alarm permission) by a
three-way merge from Android 4.4.3, which both the donor and that port grew
from, and then makes CM's additions run. `git log -p -- apps/DeskClock` shows
every change. The look is the donor's.

## What changed from the donor, and why

Everything CandyOS adds is marked `CandyOS:`; the Android 8+ helpers live in
`CandyNotifications.java`.

- **Build**: Soong `Android.bp`; `com.android.datetimepicker` and the support-v4
  ViewPager vendored in-tree, as in the 4.4 port.
- **System profiles**: CM11's `android.app.ProfileManager` is
  `lineageos.app.ProfileManager` in LineageOS, linked from the Lineage SDK. Lineage's
  profile service only takes changes from platform-signed privileged apps, so the
  clock is built like LineageParts (platform certificate, privileged, in system_ext,
  `lineageos.permission.MODIFY_PROFILES` allow-listed).
- **Alarms ring on time**: the ring is scheduled with `setAlarmClock`, which fires
  in Doze and shows as the next alarm on the lock screen; the earlier steps
  (upcoming-alarm notices) fire in Doze too. CM's extra Qualcomm power-off alarm
  is gone: standard Android rejects that alarm type.
- **Notifications show again**: Android 8+ drops notifications that have no
  channel, so every notification now has one: ringing alarms, upcoming and
  snoozed alarms, finished timers, and running timers and the stopwatch. None of
  them makes a sound of its own, as the clock plays its own.
- **The alarm screen**: a ringing alarm runs as a foreground service whose
  notification carries the full-screen alert (`USE_FULL_SCREEN_INTENT`). That's
  the only way Android 10+ lets an app open a screen from the background. The
  timer ringtone service is foreground too, and finished timers fire in Doze.
- **Add a city**: CM looked up the located city's time zone with Google's web API,
  which now refuses requests without a paid key. The located city is where the
  phone is, so the phone's own time zone is used (offline). Without Google
  services, Android's geocoder isn't there; the city name then comes from the time
  zone name. The locate button asks for location permission first.
- **Removed APIs**: `Notification.setLatestEventInfo` and Apache HTTP are replaced.
