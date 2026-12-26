# ContactsCommon (CyanogenMod 11)

The contact lists, photos, account types, SIM contacts and vCard import and export that
the Phone and Contacts apps share, from CyanogenMod 11's `cm-11.0`
`packages/apps/ContactsCommon`, with the libraries it was built with
(`third_party/SOURCES`).

CM11 compiled this directory into each app. Here it builds once, as the
`CandyContactsCommon` library that `apps/Dialer` and `apps/Contacts` both link, and
`candyos-sync.sh` copies it to its own slot, `packages/apps/ContactsCommon`. Each app's
standalone Gradle build includes `standalone/` as its `:common` module.

The source was imported unchanged with the Phone app (see `git log -p --follow` on any
file here).

## `compat/`

Stand-ins for CodeAurora and CyanogenMod framework classes the platform doesn't have,
built on public APIs. Both apps use them.

| Class | Replaces |
|---|---|
| `MSimTelephonyManager`, `MSimConstants` | CodeAurora's multi-SIM telephony manager, on `SubscriptionManager` and `TelephonyManager`; also each SIM's Telecom phone account and phone-book URI |
| `CMSettings` | CM11's `Settings.System` keys, in the app's own preferences (readable from the in-call process) |
| `BlacklistUtils` | CM11's phone blacklist, on the platform's blocked-numbers list |
| `LocalAccount` | CodeAurora's on-phone account, stored as no account (see `apps/Contacts/README.md`) |
| `LocalGroups`, `LocalGroup` | CodeAurora's local groups API; the provider is in the Contacts app |
| `SystemPropertiesCompat`, `PhoneNumberCompat`, `IoUtils`, `AsyncResult`, `Registrant`, `RegistrantList` | Hidden framework helpers |
| `ServiceStarter` | `startService()` without the crash Android 8 and later throw in the background |

## What changed from the donor, and why

| Area | Change |
|---|---|
| Placing calls | `CallUtil` makes `ACTION_CALL` intents for Telecom, sent only to the system's call handler so no other calling app is offered. 4.4 sent `CALL_PRIVILEGED` straight to the phone app. IP calls get their prefix here. |
| Dual SIM and SIM contacts | Through `compat/`, as above. The SIM's phone-book size can't be read by apps now. |
| Sort and display order | Kept in the app's preferences. 4.4 kept them in system settings that apps can no longer write. |
| Contacts provider | Columns and extras it no longer has are left out, as in the 4.4 port. CodeAurora's "hide SIM contacts" query flags are dropped: the platform's provider reads the account type beside them as "only this account" and returns nothing. |
| vCard import and export | Use Downloads, with the storage permission asked for (the apps use legacy storage so import can find vCards other apps saved). CM11's choice of internal storage or SD card both go to Downloads, as apps can't write elsewhere. A notification channel is added. |
| Hidden APIs | Public replacements: country detection, SIP-address checks, libphonenumber, Guava, `android.icu` transliteration, the public attributes for a sync adapter's ContactsDataKind, `getContext()` and the layout direction for hidden `View` fields. |
| Library build | Resource IDs in a library are not constants, so `switch` statements on them became `if`/`else`. |
| Removed | `TestCommon` (tests only), JUnit uses, and the part of `CallLogAsync` that wrote call log entries (only the phone service used it). |
