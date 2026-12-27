# Messaging (CyanogenMod 11)

CyanogenMod 11's Messaging app, `com.android.mms`, from the `cm-11.0` branch of
`LineageOS/android_packages_apps_Mms`. It's KitKat's Messaging with CM's extras:
QuickMessage pop-ups and quick reply from the notification, message templates (with
gestures), smileys, a delivery delay with undo, privacy mode, blacklist, per-conversation
options, SIM selection on dual-SIM phones, and group MMS.

It replaces LineageOS's Messaging: `candyos-sync.sh` copies this directory to
`packages/apps/Messaging` and the module takes that app's name, `messaging`, so the
product package lists pick it up. The package stays `com.android.mms`. Messages live in
the telephony provider, not in the app, so none are lost by the switch.
`vendor/candyos` makes it the default SMS app (`config_defaultSms`).

CandyOS ports CyanogenMod 11's apps rather than plain 4.4's so that CM11's theme engine
can be brought over later. The first commit under this directory is the untouched CM11
source, plus the MMS library and chips 4.4 built it with (see `third_party/SOURCES`).
`git log -p -- apps/Messaging` shows every change made to them. The look is CM11's.

## Try it without building the ROM

```
cd apps/Messaging/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29). The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* The first time it opens it asks to be the default SMS app, then for any permissions
  still missing. If you say no, it opens with 4.4's "Messaging is not your SMS app"
  banner. In the ROM it is already the default, so nothing is asked.
* It installs beside LineageOS Messaging (different package). While it's the default SMS
  app, Google Messages can't use RCS chat, so test it on a phone where that's acceptable.

## What changed from CM11, and why

| Area | Change |
|---|---|
| Default SMS app | A role now. `PermissionGateActivity` asks for it on first launch, `MmsConfig.isSmsEnabled()` checks the role, and the settings entry and banner ask for the role or open Default apps. 4.4 sent `ACTION_CHANGE_DEFAULT` to Settings, which no longer handles it. |
| Sending and downloading MMS | 4.4 brought up the mobile MMS network itself and spoke HTTP to the MMSC. Apps can't do that now, so `MmsTransport` hands the same PDUs to the platform MMS service (`sendMultimediaMessage` / `downloadMultimediaMessage`) through `MmsFileProvider`, on the SIM the message belongs to. `HttpUtils` and `ProgressCallbackEntity` are gone; the send progress bar only shows start and finish. |
| Dual SIM | CM11 is built on CodeAurora's multi-SIM framework (`MSimTelephonyManager`, `MSimSmsManager`, `MSimConstants`), which Android never adopted. `compat/` rebuilds those on `SubscriptionManager`, working in SIM slots as CM did. CodeAurora switched mobile data to a message's SIM before each MMS (`SelectMmsSubscription`); apps can't do that, and the platform MMS service doesn't need it, so that step reports success and the transaction service no longer skips messages for the SIM without data. |
| Subscription column | CM stored the SIM slot (0 or 1) in messages' `sub_id`. It holds a subscription id now, and Android 17 hides rows whose subscription isn't one of the user's, so a slot number made a message vanish the moment it was saved (every group reply failed with "Bad uri"). Writes store the subscription id; reads convert it back to a slot. |
| Group MMS | Leaving yourself out of a group's members needs your own number. CM read the SIM's stored number, which many carriers leave blank, so you'd show up in your own groups and replies would go to you too. `MyNumbers` also asks Android 13's `SubscriptionManager.getPhoneNumber()` (carrier and IMS), covers every SIM, and falls back to a new "Your phone number" setting. |
| QuickMessage pop-up | Android 10 drops activity starts from the background. With "Display over other apps" allowed the pop-up opens as on CM11; without it, it's the notification's full-screen intent, which opens when the screen is off or locked. Turning the pop-up on offers that setting. "Wake and unlock" uses `setShowWhenLocked` / `setTurnScreenOn`, which the lock screen honours now. |
| MMS PDU library | Bundled from `frameworks/opt/mms` as 4.4 built it, renamed from `com.google.android.mms` to `com.android.mms.mmslib`. The platform carries its own hidden copy under the old name, which would shadow the app's. |
| Permissions | The SMS role grants them; anything still missing is asked for. Android 13 notification permission added. CM's `CHANGE_PHONE_BLACKLIST` and duplicate privileged receiver removed. |
| Notifications | Channels for messages and alerts. Messages keep CM's own ringtone and vibration settings, so the channel itself is silent. `setLatestEventInfo` notifications rebuilt with `Notification.Builder`. |
| Cell broadcasts | CM stored India's cell-broadcast area info (channels 50 and 60) in the inbox, from a broadcast only the system may receive now. The platform's cell broadcast app shows those. |
| Hidden APIs | `TelephonyCompat` holds 4.4's own versions of the hidden `Telephony` helpers and constants; `SystemPropertiesCompat` reads properties; `GsmAlphabet` checks use `SmsMessage.calculateLength`; `CountryDetector` is gone (country comes from the SIM, network or locale); hidden `View`, `Parcel` and `ContactsContract` members replaced. |
| Background starts | Android 12 and later refuse background service starts, which 4.4 did from anywhere. `ServiceStarter` skips a refused start instead of crashing; the queued work runs the next time a message arrives or the app opens. |
| Bug fixed | `TransactionService` locked on its `Integer` reference count, but `mRef++` swaps in a new object, so two threads could hold "the lock" at once (Android 17 also warns that locking on an `Integer` will throw). It locks on a fixed object. |

Removed: the makefiles and tests, which need the platform's internal test APIs.

## Tested

On the Android 17 emulator with a simulated SIM, 2026-12-26:

* Receiving texts (notification with CM's Reply / Mark read / Call actions, contact
  names), opening conversations, sending, the SIM recorded on each message.
* QuickMessage pop-up over the home screen and quick reply from it; with the screen off
  (waiting behind the lock screen, and waking it with "Wake and unlock" on).
* Settings, templates (create, then insert into a message), smileys menu.
* Group MMS against a stand-in MMSC: a group MMS from Alex to the phone, Jordan and Riley
  downloads into one "3 people" conversation without the phone's own number in it; replies
  from that conversation, including one from a saved draft and three in a row, each go out
  as one MMS to the three members.

Not tested: a real carrier's MMSC, picture and other attachments over MMS, delivery
reports, the widget, search, a dual-SIM phone, a real phone, and the ROM (Soong) build.
