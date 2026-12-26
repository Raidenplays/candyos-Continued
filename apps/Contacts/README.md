# Contacts (Android 4.4)

The KitKat People app, `com.android.contacts`, from `android-4.4.4_r1`
`packages/apps/Contacts`: the contact list with its Favourites and Groups tabs, contact
details, the editor, joining, search and vCard import and export.

It replaces LineageOS's Contacts: `candyos-sync.sh` copies this directory to
`packages/apps/Contacts`, and the module keeps the name `Contacts`, the shared
certificate and the privileged location, so a phone moving from LineageOS keeps its
settings. The contact lists, photos and vCard code it shares with the Phone app are the
`CandyContactsCommon` library in `../ContactsCommon`, as 4.4 shared that project.

The first commit under this directory is the untouched donor source, so
`git log -p -- apps/Contacts` shows every change made to it. The look is the donor's.

## Try it without building the ROM

```
cd apps/Contacts/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29). The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* It asks for the contacts permissions the first time it opens. In the ROM the system
  grants them to its contacts app, so nothing is asked.
* It cannot be installed over a ROM's own `com.android.contacts` (different signature).

## What changed from the donor, and why

| Area | Change |
|---|---|
| Permissions | Asks for them on first launch (`PermissionGateActivity`); 4.4 had them at install. `CALL_PHONE` and notification permissions added; platform-only and social stream permissions removed. No shared user ID, matching LineageOS Contacts. |
| Contacts provider | Things it no longer has are left out: `name_verified` when joining contacts (the provider now picks the joined name itself), and the extra status column. Its "upgrading" and "no contacts" states map to today's busy and empty; the locale-change and out-of-memory states it no longer reports keep their screens but cannot be reached. |
| Favourites | Undemoting uses the public `PinnedPositions.undemote()`. |
| Updates tab | The social stream ("Updates") is gone from the platform and nothing writes it, so contacts never have updates and the tab stays hidden, as 4.4 hid it for contacts without any. Its column names are kept in `StreamItemContract` so the 4.4 code is unchanged. |
| Android Beam | Removed from the platform; sending a contact by holding phones together does nothing. Sharing from the menu still works. |
| Date picker | 4.4's own picker, on public APIs: `DateFormat` for the field order in place of libcore's ICU, its own two-digit formatter, and the public `startYear`/`endYear` attributes and dialog themes. |
| Hidden APIs | Public replacements or the provider's own string values for the rest, collected in `ContactsContractCompat`: the contact-list intents other apps send, join suggestions, the photo authorization call, and website addresses. `getContext()` and padding getters for the hidden `View` fields. AndroidX for the support library, `androidx.core` for the file provider. |

Removed: the old makefiles and ProGuard file.

## Tested

On the Android 17 emulator, 2026-12-26: first-launch permission prompt, contact list,
Favourites and Groups tabs, contact details, starring, editing and saving, creating a
phone-only contact (with 4.4's "won't be backed up" question), joining two contacts,
deleting, search, and vCard export and import.

Not tested: contacts from a Google or other synced account (and with them groups and the
birthday date picker), photos, the contact shortcut and widget, SIM import, and the ROM
(Soong) build.
