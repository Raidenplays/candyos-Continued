# Installing CandyOS on the OnePlus 12R (aston)

CandyOS is LineageOS 24 (Android 17) underneath, built from LineageOS's own
OnePlus 12R device tree. The OnePlus install has more steps than most phones
(several boot images and a partition-copy step), so follow **LineageOS's own
OnePlus 12R install guide** exactly, using CandyOS's files in place of LineageOS's:

https://wiki.lineageos.org/devices/aston/install/

**Installing wipes the phone.** Back up first. **Do not continue after something fails.**

- Before starting: run the latest stock OxygenOS for the Android version LineageOS's
  guide asks for, make sure calls, SMS, VoLTE and Wi-Fi calling work on stock, and
  remove your Google account from the phone (so Factory Reset Protection doesn't
  trigger).
- Fastboot on the 12R: with the phone off, hold **Volume Up + Volume Down + Power**.
- Where LineageOS's guide says to download `boot.img`, `dtbo.img`, `init_boot.img`,
  `vendor_boot.img`, `recovery.img` or the LineageOS zip, download the file of the
  same name from the newest `candyos-aston-…` release on GitHub instead
  (the zip is `candyos-<build>-<date>-aston.zip`).
- Extra files LineageOS's guide lists that aren't in the CandyOS release (such as
  its copy-partitions zip) come from LineageOS's guide itself.

After that, updates arrive in Settings > System updates.
