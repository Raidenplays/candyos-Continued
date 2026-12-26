# ContactsCommon (Android 4.4)

The contact lists, photos, account types and vCard import and export that the KitKat
Phone and Contacts apps share, from `android-4.4.4_r1` `packages/apps/ContactsCommon`,
with the 4.4 libraries it was built with (`third_party/SOURCES`).

4.4 compiled this directory into each app. Here it builds once, as the
`CandyContactsCommon` library that `apps/Dialer` and `apps/Contacts` both link, and
`candyos-sync.sh` copies it to its own slot, `packages/apps/ContactsCommon`. Each app's
standalone Gradle build includes `standalone/` as its `:common` module.

The source was imported unchanged with the Phone app (see `git log -p --follow` on any
file here).

## What changed from the donor, and why

| Area | Change |
|---|---|
| Placing calls | `CallUtil` makes `ACTION_CALL` intents for Telecom. 4.4 sent `CALL_PRIVILEGED` straight to the phone app's outgoing-call broadcaster. |
| Sort and display order | Kept in the app's preferences. 4.4 kept them in system settings that apps can no longer write. |
| Contacts provider | Columns and extras it no longer has are left out: `name_verified` (the contact loader's column numbers moved up by one) and the hidden address-book index extras, replaced by their public names. |
| vCard import and export | Use Downloads, which apps can write to without a permission since Android 11; 4.4 used the top of shared storage. Android 10 asks for the storage permission first. The translucent screens use `windowIsTranslucent`, since `windowNoDisplay` activities must now finish before they resume. A notification channel is added. |
| Hidden APIs | Public replacements: country detection, SIP-address checks, libphonenumber, Guava for the framework's collection helpers, the public attributes for a sync adapter's ContactsDataKind (`ContactsDataKindAttrs`), `getContext()` and the layout direction for the hidden `View` fields. |
| Library build | Resource IDs in a library are not constants, so `switch` statements on them became `if`/`else`. |
| Removed | `TestCommon` (tests only), JUnit uses, and the part of `CallLogAsync` that wrote call log entries (only the phone service used it). |
