# Installing CandyOS on the Motorola moto g8 (rav)

CandyOS is LineageOS 24 (Android 17) underneath, and LineageOS supports the
moto g8 (XT2045, codename **rav**) officially, so CandyOS builds for it the
same way it does for the Fairphone 4.

**Installing wipes the phone.** Back up first.

1. **Unlock the bootloader.** Follow Motorola's official unlock process
   (Motorola's support site gives out the unlock code). Unlocking erases the phone.
2. **Check the firmware.** The phone should be on the latest stock Android 11
   firmware before the first install, as LineageOS's own moto g8 guide asks.
3. **Download** from the newest `candyos-rav-…` release on GitHub:
   `dtbo.img`, `recovery.img` and `candyos-<build>-<date>-rav.zip`.
4. **Flash CandyOS Recovery.** With the phone off, hold Volume Down + Power for
   fastboot, then:
   ```
   fastboot flash dtbo dtbo.img
   fastboot flash recovery_a recovery.img
   fastboot flash recovery_b recovery.img
   ```
   Then choose Recovery mode on the phone.
5. **Make both slots' firmware match.** The moto g8 keeps two copies (slots) of its
   firmware, and the one not in use can be empty or very old; booting from it can
   **hard-brick the phone**. Open LineageOS's own moto g8 install guide
   (wiki.lineageos.org, device "rav") and do its step "Ensuring all firmware partitions
   are consistent" with the `copy-partitions` zip linked there: Apply update, then Apply from ADB, then on the computer:
   ```
   adb -d sideload copy-partitions-<date>-signed.zip
   ```
   Then Advanced, Reboot to recovery. Do this on stock firmware only, before the
   first CandyOS install; updates don't need it.
6. **Format data.** In CandyOS Recovery: Factory reset, then Format data / factory reset.
7. **Sideload CandyOS.** Apply update, then Apply from ADB, then on the computer:
   ```
   adb sideload candyos-<build>-<date>-rav.zip
   ```
8. **Reboot system now.**

After that, updates arrive in Settings > System updates, like on the Fairphone.

If anything fails, stop and ask before going further.
