# Installing CandyOS on the Fairphone 4 (FP4)

CandyOS is LineageOS 24 (Android 17) underneath, and LineageOS supports the
Fairphone 4 (codename **FP4**) officially. You install CandyOS the same way you'd
install LineageOS, using CandyOS's files.

**Installing wipes the phone.** Back up your photos and anything else you want to
keep first.

## What you need

- The Fairphone 4 and a good USB cable, plugged straight into the computer (no hubs).
- A computer with **Chrome or Edge** for the web flasher (Firefox can't do WebUSB),
  or Android platform-tools (`adb` and `fastboot`) if you prefer a terminal.
- From the [downloads page](/get/FP4): `candyos-<build>-<date>-FP4.zip`,
  `recovery.img` and `dtbo.img`.

Keep LineageOS's own [Fairphone 4 install guide](https://wiki.lineageos.org/devices/FP4/install/)
open alongside this one. It's the reference for anything Fairphone-specific, like
the exact unlock steps and any firmware the phone needs first.

## 1. Unlock the bootloader

1. On the phone, open Settings > About phone and tap **Build number** seven times to
   turn on Developer options.
2. In Settings > System > Developer options, turn on **OEM unlocking**.
3. Fairphone may ask for an unlock code for your phone. Follow the unlock steps in
   LineageOS's Fairphone 4 guide; it links to Fairphone's page for the code.
4. Power off, then hold **Volume Down + Power** to start in fastboot mode.
5. Open [flash.lineageos.org](https://flash.lineageos.org) in Chrome, go to the
   **Fastboot** tab and click **Connect**, then pick the phone.
6. Run the unlock command from LineageOS's guide and confirm it on the phone with the
   volume and power keys. **This erases the phone.**

## 2. Flash CandyOS Recovery

Still in fastboot mode, on the **Fastboot** tab, use **Flash image** for each file:

- `dtbo.img` onto `dtbo`
- `recovery.img` onto `recovery`

Or with platform-tools:

```
fastboot flash dtbo dtbo.img
fastboot flash recovery recovery.img
```

If LineageOS's Fairphone 4 guide names different partitions for these images, do
what it says. It always has the current steps for the phone.

Then use the volume keys on the phone to choose **Recovery mode** and press Power.
You'll see CandyOS Recovery.

## 3. Format the phone

In CandyOS Recovery, tap **Wipe**, then **Format data / factory reset**, and confirm.
This is needed the first time, coming from the Fairphone's own Android or another OS.

## 4. Install CandyOS

1. Tap **Install**, then **Apply from ADB**.
2. In the web flasher, switch to the **ADB** tab and click **Connect** again (the phone
   shows up as a new device after each change of mode; that's normal).
3. Choose `candyos-<build>-<date>-FP4.zip` and click **Sideload**.

Or with platform-tools:

```
adb sideload candyos-<build>-<date>-FP4.zip
```

It's normal for the progress to stop at 47% for a while, and for the computer to
say "Total xfer: 1.00x" or similar when it's done.

## 5. First boot

Back in CandyOS Recovery, tap **Reboot**, then **System**. The first boot takes a
few minutes.

## After installing

Updates arrive in **Settings > System updates**. They download and install in the
background and bring the newest CandyOS Recovery with them.

## If something goes wrong

- **The web flasher can't see the phone:** try another cable or USB port first, and on
  Linux close any other `adb` (`adb kill-server`). On Windows you may need Google's
  USB driver.
- **Recovery shows "Try again / Factory data reset":** choose **Try again**. Don't
  factory reset to fix a problem unless you've been asked to.
- **Don't relock the bootloader** with CandyOS installed. It can stop the phone from
  starting.

If anything fails, stop and ask before going further: open an
[issue on GitHub](https://github.com/Raidenplays/candyos-Continued/issues) or send a
[bug report](/report).
