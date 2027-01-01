# Installing CandyOS on the Google Pixel 6a (bluejay)

CandyOS is LineageOS 24 (Android 17) underneath, built from LineageOS's own
Pixel 6a device tree, so the install follows LineageOS's bluejay guide with
CandyOS's files.

**Installing wipes the phone.** Back up first. **Do not continue after something fails.**

1. **Update stock first.** Run the Pixel on the latest stock Android (with the
   newest security update) before the first install. Check every function works:
   calls, SMS, Wi-Fi calling, camera.
2. **Unlock the bootloader.** Settings > About phone > tap Build number 7 times,
   then Developer options > turn on **OEM unlocking** and USB debugging. Then:
   ```
   adb -d reboot bootloader
   fastboot devices
   fastboot flashing unlock
   ```
   Confirm on the phone. Unlocking erases it; turn USB debugging back on after.
3. **Download** from the newest `candyos-bluejay-…` release on GitHub:
   `boot.img`, `dtbo.img`, `vendor_boot.img` and `candyos-<build>-<date>-bluejay.zip`.
4. **Flash the boot images.** In the bootloader (power off, Volume Down + Power):
   ```
   fastboot flash boot boot.img
   fastboot flash dtbo dtbo.img
   fastboot reboot bootloader
   fastboot flash vendor_boot vendor_boot.img
   ```
   `vendor_boot.img` carries CandyOS Recovery.
5. **Boot CandyOS Recovery.** Use the volume keys to pick **Recovery Mode**, and
   press power. You should see the CandyOS Recovery screen. If you don't, stop.
6. **Format data.** Factory reset, then Format data / factory reset.
7. **Sideload CandyOS.** Apply update, then Apply from ADB, then on the computer:
   ```
   adb -d sideload candyos-<build>-<date>-bluejay.zip
   ```
   "failed to read command: Success" at the end is normal.
8. **Reboot system now.**

After that, updates arrive in Settings > System updates.
