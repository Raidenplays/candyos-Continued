# Messaging (Android 4.4)

The KitKat Messaging app, `com.android.mms`, from `android-4.4.4_r1` `packages/apps/Mms`:
the conversation list, the conversation screen with recipient chips, MMS attachments and
slideshows, delivery reports, SIM messages, search, the widget and its settings.

It replaces LineageOS's Messaging: `candyos-sync.sh` copies this directory to
`packages/apps/Messaging` and the module takes that app's name, `messaging`, so the
product package lists pick it up. The package stays 4.4's `com.android.mms`. Messages live
in the telephony provider, not in the app, so none are lost by the switch.
`vendor/candyos` makes it the default SMS app (`config_defaultSms`).

The first commit under this directory is the untouched donor source, plus the three
libraries 4.4 built it with (see `third_party/SOURCES`). `git log -p -- apps/Messaging`
shows every change made to them. The look is the donor's.

## Try it without building the ROM

```
cd apps/Messaging/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29). The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* The first time it opens it asks to be the default SMS app, then for any permissions
  still missing. If you say no, it opens with 4.4's own "Messaging is not your SMS app"
  banner. In the ROM it is already the default, so nothing is asked.
* It installs beside LineageOS Messaging (different package).

## What changed from the donor, and why

| Area | Change |
|---|---|
| Default SMS app | It is a role now. `PermissionGateActivity` asks for it on first launch, `MmsConfig.isSmsEnabled()` checks the role, and the settings entry and banner ask for the role or open Default apps. 4.4 sent `ACTION_CHANGE_DEFAULT` to Settings, which no longer handles it. |
| Sending and downloading MMS | 4.4 brought up the mobile MMS network itself and spoke HTTP to the carrier's MMSC. Apps cannot do that any more, so `MmsTransport` hands the same PDUs to the platform MMS service (`SmsManager.sendMultimediaMessage` and `downloadMultimediaMessage`) through `MmsFileProvider`. The carrier settings now come from the platform, not 4.4's APN lookup. `HttpUtils` and `ProgressCallbackEntity` are gone; the send progress bar only shows start and finish. |
| MMS PDU library | Bundled from `frameworks/opt/mms` as 4.4 built it, but renamed from `com.google.android.mms` to `com.android.mms.mmslib`. The platform carries its own hidden copy under the old name, which would shadow the app's. Later AOSP Messaging did the same. |
| Permissions | The SMS role grants them; anything still missing is asked for. Android 13 notification permission added. Before access is granted, a refused message-store read is treated like 4.4 treated a database error, and the start-up caches are filled once access comes. |
| Notifications | Channels for messages and alerts. Messages keep 4.4's own ringtone and vibration settings, so the channel itself is silent. `setLatestEventInfo` notifications (failed messages, SIM full, rejected) are rebuilt with `Notification.Builder`. |
| Telephony hidden APIs | `TelephonyCompat` holds 4.4's own versions of the hidden `Telephony` helpers (email and phone address checks, moving messages between folders, adding to the inbox or sent box) and the constants that were hidden. Service state, roaming and country come from `TelephonyManager`. Emergency-callback mode cannot be read by apps; the phone itself still blocks sending in it. |
| Background starts | Android 12 and later refuse to let a background app start a service, which 4.4 did from anywhere (including when its process started in the background). `ServiceStarter` skips a refused start instead of crashing; the queued work runs the next time a message arrives or the app opens. |
| Storage warning | 4.4 drew it with the framework's internal `AlertController`; it is the same Holo alert as a public `AlertDialog`. |
| Other | `getContext()` for hidden `View` fields, Google's libphonenumber for the address check, framework resources looked up by name, `MediaMetadataRetriever.release()`'s new checked exception. |

Removed: the old makefiles, ProGuard file and the instrumentation tests (`apptests`),
which need the platform's internal test APIs.

## Tested

On the Android 11 emulator with a simulated SIM, 2026-12-26: sending a text and getting
it back, receiving a text from another number with the app closed (notification, opening
the conversation from it), the conversation list, deleting a conversation, settings, the
link to Default apps, and SIM messages.

On the Android 17 emulator with a simulated SIM: receiving texts from two numbers
(unread count, opening the conversations) and sending. Without a SIM: the first-launch
default SMS app prompt and a new message with recipient suggestions from Contacts.

Not tested: MMS of any kind (the emulator has no MMSC; this is the part most changed),
delivery reports, the widget, search, dual SIM, a real phone and carrier, and the ROM
(Soong) build.
