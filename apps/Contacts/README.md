# Contacts (CyanogenMod 11)

CyanogenMod 11's People app, `com.android.contacts`, from the `cm-11.0` branch of
`packages/apps/Contacts`: the contact list with its Favourites and Groups tabs, contact
details, the editor, joining, search, vCard import and export, and CM11's additions.
CandyOS ports CM11's versions of the KitKat apps so the CM11 theme engine can be added
later (see `docs/contributing.md`).

It replaces LineageOS's Contacts: `candyos-sync.sh` copies this directory to
`packages/apps/Contacts`, and the module keeps the name `Contacts`, the shared
certificate and the privileged location, so a phone moving from LineageOS keeps its
settings. The contact lists, photos and vCard code it shares with the Phone app are the
`CandyContactsCommon` library in `../ContactsCommon`, as CM11 shared that project.

The first commit under this directory is the untouched donor source, so
`git log -p -- apps/Contacts` shows every change made to it. The look is the donor's.

## What CM11 adds over 4.4

Local groups (phone-only groups that need no account), picking many contacts at once
(to delete, export or add to a group), SIM contacts (import, export and copy, from
CodeAurora), a memory-status screen, "Send contact via SMS", per-contact ringtone, IP
calls and dual-SIM call buttons on the contact screen.

## Try it without building the ROM

```
cd apps/Contacts/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29). The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* It asks for the contacts permissions the first time it opens. In the ROM the system
  grants them to its contacts app, so nothing is asked. Installed from a file on Android
  13 or later, Android may block them until "Allow restricted settings" is turned on in
  the app's info screen.
* It cannot be installed over a ROM's own `com.android.contacts` (different signature).

## Phone-only contacts and local groups

CM11 ran on CodeAurora's framework, which kept phone-only contacts in an account of its
own ("PHONE", type `com.android.localphone`) that its contacts provider accepted without
an account-manager entry, and kept local groups in a table of its contacts provider
(`android.provider.LocalGroups`). The platform's contacts provider removes the contacts
of accounts the account manager doesn't know, keeps phone-only contacts with no account,
and has no local groups. So:

* The app still shows CM11's "Phone-only" account, but stores it as no account and reads
  no account back as it (`ContactsCommon`'s `compat/LocalAccount`). New phone-only
  contacts are therefore safe from the provider's clean-up, and contacts other apps
  saved on the phone show as phone contacts too.
* `LocalGroupsProvider` in this app holds the groups table, under CodeAurora's authority
  `com.android.contacts.groups`, and answers the member query CodeAurora's provider
  answered, from the contacts provider. A contact's membership is an ordinary contacts
  data row with CM11's mime type, as before.

## What changed from the donor, and why

| Area | Change |
|---|---|
| Permissions | Asks for them on first launch (`PermissionGateActivity`); 4.4 had them at install. `CALL_PHONE` and notification permissions added; platform-only, social stream and Baidu cloud permissions removed. No shared user ID, matching LineageOS Contacts. |
| Phone-only account | Stored as no account, as above. A "phone contacts only" list filter can't be asked of the provider by URI, so that filter shows all contacts. |
| Local groups | `LocalGroupsProvider`, as above. Group members can be any contact, not only those in CodeAurora's phone account, which no longer exists. The member list queries again on changes, as its cursor can't requery itself. |
| SIM contacts | The SIM phone book is read through the platform's `IccProvider` (`content://icc/adn/subId/<id>`) in place of CodeAurora's `iccmsim`. Its capacity was read through the phone service's private interfaces; apps can't read it now, so the memory screen leaves it out and a full SIM shows up as a failed write. CodeAurora's "hide SIM contacts" provider flag is gone, as SIM contacts aren't synced into the provider here. |
| Dual SIM | CodeAurora's multi-SIM classes rebuilt on `SubscriptionManager` (in `ContactsCommon`'s `compat/`); IP calls get their prefix from the app and carry the SIM's Telecom phone account. |
| Call log picker | CM11's per-SIM call log filter uses the call's phone account (its subscription id) in place of CM11's slot column. |
| Contacts provider | Things it no longer has are left out: `name_verified` when joining contacts, and the extra status column. Its "upgrading" and "no contacts" states map to today's busy and empty. Address-book index extras use their public names. |
| Favourites | Undemoting uses the public `PinnedPositions.undemote()`. |
| Updates tab | The social stream ("Updates") is gone from the platform and nothing writes it, so the tab stays hidden, as 4.4 hid it for contacts without any. |
| Android Beam | Removed from the platform; sending a contact by holding phones together does nothing. Sharing from the menu still works. |
| Ringtone picker | CM11's framework let the app theme the system ringtone picker; the platform's picker has its own theme. |
| Hidden APIs | Public replacements or the provider's own string values for the rest, in `ContactsContractCompat`. `getContext()` for the hidden `View` and `CursorAdapter` fields, Guava for the framework's collection helpers, the 4.4 framework's contact picture copied in as `fw_ic_contact_picture`. AndroidX for the support library, `androidx.core` for the file provider. |

Removed: the old makefiles, tests and ProGuard file.

## Tested

On the Android 17 emulator, 2026-12-26: contact list, Favourites and Groups tabs;
creating a local group, adding members from CM11's multi-picker (live update of the
member list), adding a contact to a group from the editor; creating a phone-only contact
(stored with no account) and its detail screen; CM11's overflow and import/export menus;
vCard export to Downloads (after the storage permission prompt).

Not tested: contacts from a Google or other synced account, SIM import, export and copy
(needs a real SIM), the memory-status screen, joining, photos, the contact shortcut and
widget, and the ROM (Soong) build.
