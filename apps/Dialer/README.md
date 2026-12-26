# Phone (CyanogenMod 11)

CyanogenMod 11's Phone app, `com.android.dialer`, from the `cm-11.0` branch. CM11 is
Android 4.4 with CyanogenMod's additions, and CandyOS ports CM11's versions of the
KitKat apps so the CM11 theme engine can be added later (see `docs/contributing.md`).
In 4.4 the app was three projects built as one, and it still is:

| Directory | CM11 project | What it is |
|---|---|---|
| `.` (`src/`, `res/`) | `packages/apps/Dialer` | Speed dial, dialpad, call history and statistics, search, number lookup |
| `InCallUI/` | `packages/apps/InCallUI` | The in-call screen, including the GlowPad answer ring |
| `../ContactsCommon/` | `packages/apps/ContactsCommon` | Contact lists, photos, SIM contacts and vCard import/export, shared with Contacts as a library |
| `third_party/` | see `third_party/SOURCES` | Libraries the app was built with |

It replaces LineageOS's Dialer: `candyos-sync.sh` copies this directory to
`packages/apps/Dialer`, and the module keeps the name `Dialer`, the shared certificate
and the privileged location, so a phone moving from LineageOS keeps its call settings.

The first commit under this directory is the untouched donor source, so
`git log -p -- apps/Dialer` shows every change made to it. The look is the donor's:
layouts, drawables and strings are CM11's own.

## What CM11 adds over 4.4

Call statistics (a Statistics tab in the call history), forward, people and reverse
number lookup with a choice of providers, a blacklist (block from the in-call screen or
the call details menu), call recording, a choice of incoming-call screen style, smart
dial for Korean, Greek, Russian, Hebrew and Chinese keypads, dual SIM, and CodeAurora's
IMS video calling and IP-call prefix.

## Try it without building the ROM

```
cd apps/Dialer/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29) and NDK 28. The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* On first launch it asks to become the default phone app, because only the default
  phone app gets the in-call screen. If you say no, it asks for its permissions instead,
  and calls show the system's in-call screen.
* It cannot be installed over a ROM's own `com.android.dialer` (different signature).
  Uninstalling or disabling that is up to you; on most ROMs it can only be disabled.

## How calls work now

In 4.4 the phone service bound the in-call screen over a private interface
(`ICallHandlerService` in, `ICallCommandService` out) and sent it ready-made call
objects. That interface no longer exists; the platform's equivalent is
`android.telecom.InCallService`.

`CallHandlerService` keeps its 4.4 name and is now that `InCallService` (declared as
`InCallServiceImpl`, the name Telecom uses for the system's in-call screen). It turns
each Telecom call into the 4.4 `Call` object and hands it to the same `CallList`,
`InCallPresenter` and `AudioModeProvider` the 4.4 messages fed, so every screen above it
is unchanged. `CallCommandClient` keeps its methods and sends them to the Telecom calls
instead: answer, reject, hang up, hold, swap, merge, split, mute, audio route, touch
tones and post-dial waits. The 4.4 audio-mode bits and Telecom's route constants have
the same values, so audio routing passes straight through.

CM11 added commands of its own, rebuilt on Telecom the same way:

| CM11 command | Now |
|---|---|
| Answer as video, change call type, accept or refuse a change | `VideoProfile` and the call's `VideoCall` |
| Blacklist and hang up | Adds the number to the system's blocked numbers, then rejects or ends the call |
| Hang up a conference participant by address | Ends the matching child call |
| Active / conversation subscription (dual-SIM dual-active) | Kept as the app's choice; Telecom decides which SIM's call has the audio |
| Mute one SIM's calls | Mutes the microphone, as Telecom has one mute |

## CM11 settings

CM11 kept its settings in its own `Settings.System` keys, which apps can no longer
write, and showed them in its Phone app's call settings, which CandyOS doesn't have.
`CMSettings` keeps the same keys and CM11's defaults in the app's preferences (shared
with the in-call screen's process), and **Settings** in the menu opens
`CallSettingsActivity`: CM11's own screen for them, with its handlers, plus a link to
the system's call settings for voicemail, forwarding and the rest.

The blacklist is the system's blocked-numbers list, which the phone stack checks on
every incoming call the way CM11's checked its own list. Blocked calls are logged with
the platform's blocked type, which gets its own icon in the call history.

## What changed from the donor, and why

| Area | Change |
|---|---|
| In-call connection | `CallHandlerService` and `CallCommandClient`, as above. `setSystemBarNavigationEnabled` does nothing: apps can no longer turn off the navigation bar. |
| Incoming calls | The ringing screen opens directly, as 4.4's full-screen notification did. Full-screen notifications now only open on a locked or off screen. |
| Dual SIM | CodeAurora's `MSimTelephonyManager`, `MSimConstants` and the multi-SIM settings are rebuilt on `SubscriptionManager` and `TelephonyManager` (`ContactsCommon`'s `compat/`). Calls on a chosen SIM carry that SIM's Telecom phone account; `SelectPhoneAccountActivity` asks when no default is set. |
| Call log | CM11's subscription and duration-type columns: the SIM comes from the call's phone account, and every call shows its connected time (CM11's default). CodeAurora's video-call log types used numbers the platform now gives to declined, blocked and answered-elsewhere calls; those are moved out of the way and the platform's types shown. |
| Placing calls | The dialpad places calls with `TelecomManager.placeCall()`, which also covers emergency numbers. Other screens use `ACTION_CALL`. IP calls get their prefix from the app, as the phone service no longer adds it. |
| Phone-service calls | Showing the call screen, MMI and PIN codes, secret codes and clearing the missed-call notification go through `TelecomManager` and `TelephonyManager` instead of the private `ITelephony`. |
| Video calling | CM11's IMS video calls ran on Qualcomm's `libvt_jni.so` and `libimscamera_jni.so`, which only Qualcomm vendor images had. Without them video stays off and voice calls are unaffected; CodeAurora's circuit-switched video service (`ICsvtService`) is never active. |
| Smart cover | Uses the lid broadcast's values by name, and CM's cover window size only if the framework has it. |
| Volume boost | Still switched off on audio route changes, through the vendor audio parameter; does nothing where the audio HAL doesn't know it. |
| Number lookup | Provider addresses moved to HTTPS. The Apache HTTP client the providers use is requested in the manifest. The providers scrape 2014-era pages, so some may no longer return results. |
| Default phone app | Asks for the role on first launch, or for permissions if declined. In the ROM it is already the default and nothing is shown. |
| Notifications | Channels added for incoming calls, ongoing calls, voicemail and contact import/export. Neither call channel makes a sound; Telecom plays the ringtone. |
| Background services | Since Android 8 an app in the background may not start a service. The optional ones (high-resolution contact photo, call-log notification refresh) are skipped when refused. |
| Favourites | Pinning writes each contact's `PINNED` column; the private pinned-position URI is gone. |
| Sort and display order | Kept in the app's preferences. 4.4 kept them in system settings apps can no longer write. |
| Voicemail speed control | The 4.4 native engine is built again, as `libcandyos_variablespeed`, with a small standard-library stand-in for libutils' locks (`candyos_threads.h`) and two 64-bit type fixes. |
| GlowPad | Fixed a read from a recycled `TypedArray` that 4.4 tolerated and newer Android throws on. |
| Hidden APIs | Public replacements for the rest: libphonenumber, country detection, SIP-address checks, `android.icu` transliteration for pinyin, Guava for the framework's collection helpers, AndroidX for the support library, reflection by name for system properties and private framework resources. Library resource IDs are not constants, so `switch` statements on them became `if`/`else`. |
| Shared user | CM11's `android:sharedUserId` is removed: nothing else shares it, and a shared user can't be added to an installed app. |
| Permissions | `CALL_PHONE`, full-screen intent and notification permissions added. Platform-only ones the app could never hold are removed. Voicemail uses `READ_VOICEMAIL` and `WRITE_VOICEMAIL`, which the platform's allowlist for `com.android.dialer` grants. |

Removed: the test-only activity in the manifest and `ContactsCommon/TestCommon`, the old
makefiles and ProGuard files, CodeAurora's private telephony AIDL files, and the part of
`CallLogAsync` that wrote call log entries (only the phone service used it).
`MSimInCallActivity`, CodeAurora's in-call screen for dual-SIM dual-active phones, is no
longer declared in the manifest, as Telecom handles calls on two SIMs; its source stays.

## Tested

On the full Android 17 emulator with its simulated SIM, 2026-12-26:

* Speed dial, the recent-call card, smart dial by name, a call from a search result.
* Incoming call: CM11's full-screen photo style, answer with the call key, in-call
  controls, hang up from the screen.
* Blacklist: block from the in-call screen (confirm dialog, number added to the system's
  blocked numbers, call ended), the next call from it rejected and logged as blocked,
  removed again from the call details menu.
* Call history with All, Missed and Statistics tabs; call details.
* CM11 call settings: all entries shown; switching the incoming-call style to Classic
  changes the next ringing screen.
* Outgoing call from the dialer through to the in-call screen.

The 4.4-based port was also tested on Android 11 with two calls (call waiting, swap,
merge, conference, split); that code is unchanged here.

Not tested: a real SIM, dual SIM, IP calls, video calls (they need Qualcomm's
libraries), call recording, number lookup against the live providers, emergency calls,
voicemail, SIM contact import, and the ROM (Soong) build. On an emulator without a GPU
the GlowPad's animation is heavy enough to slow touch input; on a phone it is drawn by
the GPU.
