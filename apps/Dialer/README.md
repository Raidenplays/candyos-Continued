# Phone (Android 4.4)

The KitKat Phone app, `com.android.dialer`, from `android-4.4.4_r1`. In 4.4 it was
three projects built as one app, and it still is:

| Directory | 4.4 project | What it is |
|---|---|---|
| `.` (`src/`, `res/`) | `packages/apps/Dialer` | Speed dial, dialpad, call history, search |
| `InCallUI/` | `packages/apps/InCallUI` | The in-call screen, including the GlowPad answer ring |
| `../ContactsCommon/` | `packages/apps/ContactsCommon` | Contact lists, photos and vCard import/export, shared with Contacts as a library |
| `third_party/` | see `third_party/SOURCES` | 4.4 libraries the app was built with |

It replaces LineageOS's Dialer: `candyos-sync.sh` copies this directory to
`packages/apps/Dialer`, and the module keeps the name `Dialer`, the shared certificate
and the privileged location, so a phone moving from LineageOS keeps its call settings.

The first commit under this directory is the untouched donor source, so
`git log -p -- apps/Dialer` shows every change made to it. The look is the donor's:
layouts, drawables and strings are 4.4's own.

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
is unchanged. `CallCommandClient` keeps its 4.4 methods and sends them to the Telecom
calls instead: answer, reject, hang up, hold, swap, merge, split, mute, audio route,
touch tones and post-dial waits. The 4.4 audio-mode bits and Telecom's route constants
have the same values, so audio routing passes straight through.

## What changed from the donor, and why

| Area | Change |
|---|---|
| In-call connection | `CallHandlerService` and `CallCommandClient`, as above. `setSystemBarNavigationEnabled` does nothing: apps can no longer turn off the navigation bar. |
| Incoming calls | The ringing screen opens directly, as 4.4's full-screen notification did. Full-screen notifications now only open on a locked or off screen. |
| Dual SIM | `SelectPhoneAccountActivity` asks which SIM to call from when no default is set. 4.4 had no dual-SIM support, so this is a plain Holo dialog. |
| Placing calls | The dialpad places calls with `TelecomManager.placeCall()`, which also covers emergency numbers. Other screens use `ACTION_CALL`. 4.4 used `CALL_PRIVILEGED` straight to the phone app. |
| Phone-service calls | Showing the call screen, MMI and PIN codes, secret codes and clearing the missed-call notification go through `TelecomManager` and `TelephonyManager` instead of the private `ITelephony`. |
| Default phone app | Asks for the role on first launch, or for permissions if declined. In the ROM it is already the default and nothing is shown. |
| Notifications | Channels added for incoming calls, ongoing calls, voicemail and contact import/export. Neither call channel makes a sound; Telecom plays the ringtone. |
| Favourites | Pinning writes each contact's `PINNED` column; the private pinned-position URI is gone. |
| Sort and display order | Kept in the app's preferences. 4.4 kept them in system settings apps can no longer write. |
| Voicemail speed control | The 4.4 native engine is built again, as `libcandyos_variablespeed`, with a small standard-library stand-in for libutils' locks (`candyos_threads.h`) and two 64-bit type fixes. |
| GlowPad | Fixed a read from a recycled `TypedArray` that 4.4 tolerated and newer Android throws on. |
| Hidden APIs | Public replacements for the rest: libphonenumber, country detection, SIP-address checks, Guava for the framework's collection helpers, AndroidX for the support library. Library resource IDs are not constants, so a few `switch` statements became `if`/`else`. |
| Permissions | `CALL_PHONE`, full-screen intent and notification permissions added. Platform-only ones the app could never hold are removed. Voicemail uses `READ_VOICEMAIL` and `WRITE_VOICEMAIL`, which the platform's allowlist for `com.android.dialer` grants. |

Removed: the test-only activity in the manifest and `ContactsCommon/TestCommon`, the old
makefiles and ProGuard files, and the part of `CallLogAsync` that wrote call log entries
(only the phone service used it).

## Tested

On an Android 11 emulator with its simulated SIM, 2026-12-26:

* Incoming call: ringing screen, caller's region from the offline geocoder, answer and
  decline with the GlowPad, answer with the call key.
* In a call: mute, speaker and earpiece, hold and resume, in-call dialpad touch tones,
  add call, hang up.
* Two calls: call waiting, swap, merge into a conference, manage conference, split.
* Outgoing call from the dialpad; speed dial screen, recent-call card, call history with
  its All and Missed tabs; the missed-call notification clears.

On the Android 17 emulator, which has no phone stack: the first-launch prompt to become
the default phone app (which grants the permissions), speed dial, the dialpad and its
search by name, All contacts, and a call attempt with no SIM, which fails without a crash.

Not tested: a real SIM, dual SIM, emergency calls, voicemail, the contact detail
screens, vCard import and export, and the ROM (Soong) build. On an emulator
without a GPU the GlowPad's animation is heavy enough to slow touch input; on a phone
it is drawn by the GPU.
