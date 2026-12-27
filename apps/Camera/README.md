# Camera (CyanogenMod 11)

CyanogenMod 11's camera, `com.android.camera2`, from CyanogenMod/LineageOS
`android_packages_apps_Camera2` at `cm-11.0` (`8eb57c10`): Android 4.4's camera with
the filmstrip, the pie menu, photo, video, panorama, Photo Sphere stub and Tiny Planet,
plus CM's additions (Qualcomm photo controls such as ISO, denoise, sharpness, contrast,
saturation, burst, ZSL, high-frame-rate and HDR video, smart scene, storage choice).

It replaces LineageOS's Aperture: `candyos-sync.sh` copies this directory to
`packages/apps/Aperture` and the module takes Aperture's name so the product package list
picks it up. The package stays 4.4's `com.android.camera2`.

The first commit under this directory is the untouched donor source, with the 4.4
xmp_toolkit it links (`third_party/`, the same copy as the Gallery's).
`git log -p -- apps/Camera` shows every change made to them. The look is the donor's.

## Try it without building the ROM

```
cd apps/Camera/standalone
gradle assembleRelease
```

Needs the Android SDK (platform 37) and NDK 28. The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key. It installs
as `com.android.camera2.candyos`, beside any other camera (phones and emulators that
ship AOSP's own `com.android.camera2` would refuse a second one). Needs Android 10 or newer.

## What changed from the donor, and why

| Area | Change |
|---|---|
| Several rear cameras | New: `Lenses`. 4.4 knew one back and one front camera; CM11's switch stepped through every camera id with only two icons. The front/back switch now goes between the current rear lens and the front camera, and a lens button above the shutter (a Holo pill, "0.6x", "1x", "2x" from each lens's field of view) steps through the rear lenses, in photo and video. Depth-only, monochrome and duplicate camera ids are left out, as is anything in `config_ignoredCameraIds`. The last rear lens is remembered. Everything comes from what the camera driver reports: labels from focal length and sensor size, so a 5x or 10x periscope reads "5x" / "10x"; a lens that focuses at 5 cm or closer (and 1.5x closer than the main lens) is labelled "Macro" and sorted last. Pinch zoom counts from the open lens's optical zoom, so a 10x lens zooming digitally reads 10x up to its total ("100x" on such phones), whole numbers from 10x. |
| CM11 camera parameters | CM11 added Qualcomm extras to `Camera.Parameters` in its framework. They were named parameters; `CameraCompat` reads and sets the same names (CM11's `Camera.java`). A camera that reports one gets the feature, as on CM11; otherwise CM11's code already hides it. |
| CM11 native camera calls | The histogram, metadata and longshot calls went to CM's own camera service; they report "unsupported". |
| Video qualities | CM11 numbered its extra qualities 8-13, numbers Android later gave to other qualities (8 is 2160p now). 4K DCI, 4K UHD and VGA use the platform's values; FWVGA, WVGA and WQVGA, which no longer exist, use ids no profile has. |
| Power-key shutter | CM11's `PREVENT_POWER_KEY` window flag isn't in Android 17; the option is hidden until the framework has it (CM11 parity list). |
| Runtime permissions | `PermissionsActivity` asks for the camera and microphone (and storage and location) before the camera opens, then relaunches it. In the ROM, camera, microphone and storage are pre-granted (`default-permissions-com.android.camera2.xml`). |
| Hidden platform APIs | `SystemProperties` read by name (`compat/SystemProperties`), `EncoderCapabilities` from `MediaCodecList` (`compat/EncoderCapabilities`), the public storage-volume list, `config_deviceHardwareKeys` by name, Android Beam (gone in 14) dropped, `FloatMath` and `Canvas.MATRIX_SAVE_FLAG` replaced, `MediaMetadataRetriever.release()`'s new checked exception. |
| Native code | The panorama and Tiny Planet libraries build for Soong and CMake as `libcandyos_camera_mosaic` / `libcandyos_camera_tinyplanet`; `IMAGE_TYPE_NOIMAGE` is a null pointer and a missing `<string.h>` is included, as modern compilers require. |
| Resources | `res-auto` instead of the package-named attribute namespace; `product=` string variants flattened. |
| Build | `Android.bp` and the standalone Gradle build replace the makefiles; the instrumentation tests, which need platform test APIs, are removed. |

## Tested

On the Android 17 emulator, 2026-12-27: the permission requests and relaunch, the live
preview, CM11's location prompt, taking a photo (saved to `DCIM/Camera`).

Not tested: the lens button with real extra lenses (the emulator has one back camera),
video, panorama, the filmstrip and its editor hand-off, CM11's Qualcomm controls on real
hardware, and the ROM (Soong) build.
