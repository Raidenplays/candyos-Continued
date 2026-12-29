# cLock (CyanogenMod 11's LockClock)

CyanogenMod 11's clock, weather and calendar widget, for the home screen and the
lock screen (`com.cyanogenmod.lockclock`), from the `cm-11.0` branch of
CyanogenMod/android_packages_apps_LockClock. CM's own README follows the
CandyOS notes.

## What CandyOS changed

Only what Android 10-17 requires:

- **Weather from Open-Meteo.** CM11's two sources are gone: Yahoo! Weather's
  API shut down in 2019, and the OpenWeatherMap key CM shipped has expired.
  `OpenMeteoProvider` uses open-meteo.com (free, no key, no account). It sends
  coordinates rounded to about a kilometre, or the place name typed into the
  custom location search. WMO weather codes are mapped onto the Yahoo codes
  that cLock's icon sets and condition strings use.
- **No Google Play services.** 4.4 asked Play services whether to skip GPS.
  Location now comes from LocationManager alone.
- **HttpURLConnection**, since Apache HttpClient is gone from the platform.
- **Background work.** cLock is on the power-save allowlist
  (`candyos/sysconfig-lockclock.xml`), so its IntentServices start from its
  alarms as they did on 4.4. Network-back and calendar-changed, which Android
  no longer sends apps as broadcasts, come from JobScheduler
  (`misc/ChangeJobs`).
- **Runtime permissions.** Calendar and location access are asked for in
  cLock's settings, which open when the widget is added. Location also needs
  "allow all the time" because updates run from an alarm. Without location,
  the weather works with a custom location.
- **Next alarm** from AlarmManager.getNextAlarmClock, since
  Settings.System.NEXT_ALARM_FORMATTED is gone.

Lock Clock
==========

A lock and home screen clock widget with weather and calendar
