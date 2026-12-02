# APK Size and ABI Findings

Date: 2026-12-02
Branch: `qr-scan-image-intent`
Release context: Pocket v1.6 (versionCode 7)

This document records why the QR feature increases the APK size, which ABIs
are actually needed, and why v1.6 still ships one universal APK.

## Short answer

- Pocket v1.5 is 10,907,083 bytes (~10.9 MB).
- The current universal build is 34,827,745 bytes (~34.8 MB).
- Bundled ML Kit barcode scanning adds about 20.4 MB of native libraries, plus
  about 0.9 MB of model assets and about 2.0 MB of extra dex.
- The category/subcategory work added only about 16.6 KB over the first QR
  build. It is not the reason for the size jump.
- A physical phone only needs one ABI at runtime, but the universal APK still
  contains all four ABIs. Shipping an ARM-only APK is the practical way to cut
  size if that becomes important.
- v1.6 keeps the bundled ML Kit scanner and the universal APK. No ABI filtering
  or scanner replacement is part of this release.

## Measured artifacts

| Artifact | Size | Notes |
|---|---:|---|
| `releases/Pocket-v1.5-release.apk` | 10,907,083 bytes | Official v1.5, universal APK, almost no native libraries |
| `test-releases/Pocket-v1.6-qr-image-intent.apk` | 34,811,105 bytes | First QR image-intent test build |
| `test-releases/Pocket-v1.6.5-qr-category-editing.apk` | 34,827,745 bytes | Current test build; includes category editing and theme lint fix |

The category/subcategory and emoji work accounts for 16,640 bytes (about
16.6 KB) over the first QR build. The size increase came with the QR scanner
dependencies, not with the shared category UI.

## What is inside the APK

Native libraries, measured from the current test APK:

| ABI | Native library bytes | Primary use |
|---|---:|---|
| `arm64-v8a` | 4,998,440 | Modern 64-bit ARM phones |
| `armeabi-v7a` | 3,281,428 | Older 32-bit ARM phones |
| `x86` | 6,179,780 | 32-bit Intel/AMD emulator images and rare x86 devices |
| `x86_64` | 5,980,408 | 64-bit Intel/AMD emulator images; current Pixel_6 AVD |
| **Total** | **20,440,056** | All four ABIs |

`libbarhopper_v3.so` alone accounts for 20,222,808 bytes across the four ABIs.
The rest is supporting native code such as image processing and AndroidX
libraries.

Other measured additions versus v1.5:

- ML Kit model assets: 880,888 bytes (`barcode_ssd_mobilenet_v1_dmp25_quant.tflite`,
  `oned_feature_extractor_mobile.tflite`, `oned_auto_regressor_mobile.tflite`).
- Extra dex: about 2.04 MB.
- Extra Android resources: about 0.49 MB.
- The official v1.5 APK also declares all four ABIs; it is small because it does
  not bundle the ML Kit scanner, not because it is a single-ABI build.

## ABI facts verified on this machine

- The Pixel_6 AVD reports `ro.product.cpu.abi=x86_64`.
- Its `ro.product.cpu.abilist` is `x86_64,arm64-v8a`; the primary ABI is still
  `x86_64`.
- After installing Pocket, `dumpsys package in.marxen.pocket` reports
  `primaryCpuAbi=x86_64` and `secondaryCpuAbi=null`.
- `aapt dump badging` reports all four native-code ABIs in both the v1.5
  release APK and the current QR test APK.

A modern physical phone normally reports `arm64-v8a`. An older 32-bit phone
would need `armeabi-v7a`. The Samsung SM-M215F used for the physical-phone
checklist is expected to be `arm64-v8a`, but no phone was connected during this
run, so that has not been re-verified on-device.

`x86` and `x86_64` are not strictly emulator-only in Android's compatibility
model: rare x86 Android devices exist. For Pocket's practical distribution,
they are emulator/desktop-virtualization ABIs, not the ABIs used by mainstream
Android phones.

## Estimated size of narrower builds

These estimates remove the other ABIs' native libraries from the current
universal APK and keep everything else unchanged. Packaging alignment can move
the exact number by a small amount.

| Variant | Estimated size | Covers | Does not cover |
|---|---:|---|---|
| Universal (current) | 34.8 MB | ARM 32/64-bit phones; x86/x86_64 emulators | Nothing targeted by the project |
| ARM-only (`arm64-v8a` + `armeabi-v7a`) | 22.7 MB | All ARM phones, old and new | x86/x86_64 emulator |
| `arm64-v8a` only | 19.4 MB | Modern 64-bit ARM phones | 32-bit ARM phones; x86/x86_64 emulator |
| `x86_64` only | 20.4 MB | Current Pixel_6 AVD and other 64-bit x86 emulators | Physical phones |

The ARM-only APK is the safer phone-only option because it keeps support for
older 32-bit phones. The `arm64-v8a`-only APK is smaller but loses those older
devices. The emulator should keep a universal or explicitly x86_64 build so the
current development loop keeps working.

## Options considered

1. **Keep the universal APK (chosen for v1.6).**
   - Simplest release path and keeps the emulator and all phone ABIs working.
   - Size cost is accepted for now; the scanner remains fully offline and
     bundled.
2. **Build an ARM-only release.**
   - Removes about 12.2 MB of x86/x86_64 native libraries.
   - Estimated 22.7 MB; keeps 32-bit and 64-bit ARM phone support.
   - Keep a universal debug/emulator APK.
3. **Build an `arm64-v8a`-only release.**
   - Estimated 19.4 MB.
   - Best for modern phones, but drops older 32-bit ARM phones.
4. **Use ABI splits or an App Bundle.**
   - Produces per-device artifacts and avoids shipping unused native libraries.
   - Adds signing, artifact naming, and release-process complexity. An App
     Bundle is only useful if distribution moves to a store that supports it.
5. **Switch to unbundled Play Services ML Kit.**
   - Would remove the bundled native libraries but require a Play Services
     download and a different offline/first-use behavior. Not chosen.
6. **Use ZXing only.**
   - Smaller, but changes scanner behavior and decoding quality. Not chosen.

## Decision for v1.6

Ship the current universal APK with the bundled ML Kit scanner. Keep the camera
and gallery scanning behavior exactly as tested. Do not introduce ABI splits,
flavors, or a different scanner in this release.

If size becomes a real distribution concern, the next safe step is an optional
ARM-only release artifact built from the same source, while keeping the
universal APK for the emulator and local testing.

## References

- Android NDK ABI guide: https://developer.android.com/ndk/guides/abis
- Android fat APK / ABI split guidance:
  https://developer.android.com/ndk/guides/abis#fat-apk
- Google Play 64-bit requirement:
  https://developer.android.com/google/play/requirements/64-bit
