# QR pay app-picker overlay — test results

Date: 2026-12-01
Branch: `qr-scan-image-intent` (base `main` at `1cedf86`)
Build: debug + signed release; release APK smoke-tested on the emulator
Device: Pixel_6 AVD (`sdk_gphone64_x86_64`), `emulator-5554`, Android 16 / API 36

> **Final release:** this flow is included in Pocket v1.6 (versionCode 7). The
> `v1.6.3` artifact below is historical; the final internal version is 1.6. See
> `docs/releases/v1.6.md`.

## What changed

The on-screen **Pay with** grid and the **setup-needed** section are gone.

- **Pay securely** opens a Material 3 bottom-sheet picker of installed UPI apps.
- The picker only includes packages that resolve an `ACTION_SEND` intent with
  `image/png` (including handlers advertising `image/*`).
- Candidates are discovered from both enabled and disabled `upi://pay`
  handlers. This is deliberate: GPay-style apps can have a disabled UPI alias
  while still exposing an enabled image-share target.
- Selecting an app generates the 1024×1024 QR PNG, writes it under
  `cache/qr/`, exposes it through the app FileProvider, and starts that exact
  package with `ACTION_SEND`, `image/png`, `EXTRA_STREAM`, `ClipData`, and
  `FLAG_GRANT_READ_URI_PERMISSION`.
- QR generation happens after the app is chosen, not before the picker opens.
  Dismissing the picker therefore does no QR work and leaves no cached image.
- Returning from the app still asks **“Did you pay ₹X?”**. **No** returns home
  without recording; **Yes, record** records the expense and returns home.

## Artifact

- `test-releases/Pocket-v1.6.3-qr-app-picker.apk`
- 34,827,745 bytes
- SHA-256 `b6b3727c6bef82f5f1e6ec3bba2c0432ea9cb90909853af8682518a8a3c65223`
- Release-signed with the Pocket release key
  (`CN=Sanjai, OU=Pocket, O=Pocket, L=Chennai, ST=TN, C=IN`)
- Internal `versionName 1.5` / `versionCode 6`; the `v1.6.3` label is the test
  artifact name, not the internal version.
- Installed successfully on the API 36 emulator and exercised end to end.
  If a phone has an older Pocket test build with the same version code, remove
  the old test build first if the installer refuses to replace it.

## Automated tests

`:app:testDebugUnitTest` passed: 70 tests, 0 failures, 0 errors, 0 skipped.
`assembleDebug` and `assembleRelease` both ended `BUILD SUCCESSFUL`.

New coverage:

- `UpiQrEncoderTest` encodes and decodes the exact UPI URI at 1024×1024 and
  writes `app/build/test-qr/upi-test.png` for emulator scanning.
- `UpiQrImageTest` maps QR modules to black/white ARGB pixels.
- `UpiAppsTest` keeps only image-share-capable apps and preserves the known
  app ordering.

## Emulator end-to-end

Test packages:

| Package | Label | UPI handler | Image share |
|---|---|---|---|
| `in.pocket.upisharestub` | Share UPI | enabled | accepts `image/*` |
| `in.pocket.upidisabledstub` | Setup-needed UPI | disabled alias | accepts `image/*` |
| `in.pocket.upihoststub` | Host UPI | enabled | none |
| `in.pocket.upistub` | Stub UPI | enabled | none |

Verified:

1. The setup screen contains **Pay securely** but no **Pay with** grid and no
   setup-needed section.
2. **Pay securely** opens **Choose UPI app** with the subtitle
   “Only apps that can receive the QR image are shown.”
3. The picker lists **Setup-needed UPI** and **Share UPI**. **Host UPI** and
   **Stub UPI** are absent, proving the filter is based on image-share
   capability rather than UPI registration state.
4. **Setup-needed UPI** appears even though its `upi://pay` alias is disabled,
   covering the GPay-like case.
5. Selecting **Share UPI** delivers:

   ```text
   Action: android.intent.action.SEND
   Type: image/png
   Stream: content://in.marxen.pocket.fileprovider/qr_cache/upi_<timestamp>.png
   Image received: 1024x1024
   ```

6. Returning shows **“Did you pay ₹1.00?”**.
   - **No** returns to Home with ₹0.00 and no transaction.
   - **Yes, record** returns to Home with ₹1.00, **Other**, and
     **Pocket Test Merchant**.
7. With both image-share stubs removed, the picker shows
   “No installed UPI app can receive the QR image.” **Close** returns to the
   setup screen without a confirmation prompt. `cache/qr/` is empty.
8. After the real share-and-return and after a dismissed picker,
   `cache/qr/` is empty in the debug build (`run-as` check).

The final signed release APK was installed and repeated the picker → share →
return → **No** path on the emulator, including the same `image/png`,
FileProvider URI, and 1024×1024 image in the receiving stub.

## Rendering check

`dumpsys gfxinfo in.marxen.pocket reset` was run before opening the picker.

- The frame counter freezes after the picker settles: 9–11 total frames across
  two 4-second samples.
- Resetting while the picker is idle reports
  `Total frames rendered: 0` and `Number Slow UI thread: 0`; there is no
  continuing recomposition loop or blank screen.
- The first picker composition still reports 4–8 slow-UI frames on this
  emulator (debug 8, signed release 5 before the QR-timing change). A plain
  category-tap baseline also reports 1 slow-UI frame, so some of this is
  emulator/Compose animation jank rather than a frozen UI. The QR bitmap was
  moved out of the picker-open path, but it did not eliminate the sheet’s
  first-composition jank. This remains a polish item, not a functional failure.

## Physical-phone verification — pending

No phone was connected to adb during this run (`adb devices` listed only
`emulator-5554`). GPay and BHIM on the Samsung SM-M215F still need manual
verification.

Relevant GPay finding from its base APK:

- Package: `com.google.android.apps.nbu.paisa.user`
- Share alias: `com.google.nbu.paisa.flutter.gpay.app.ShareIntentFilter`
- Filter: `ACTION_SEND` with `image/*`
- The alias is statically declared `android:enabled="false"`; the old
  image-share release only reached GPay if runtime enablement after UPI setup
  made that alias resolvable.

The picker will include GPay only when its runtime share target resolves. If
GPay is missing on the phone, check the runtime alias state before changing the
filter. BHIM and any other app should likewise appear only if they can receive
the image; the requirement intentionally excludes image-unaware UPI apps.

Suggested phone check:

```text
adb install -r test-releases/Pocket-v1.6.3-qr-app-picker.apk
```

Scan the same QR, tap **Pay securely**, confirm GPay/BHIM presence, select the
app, verify the QR arrives in that app, return, and confirm the **Yes/No**
recording path.

## Release status

Included in Pocket v1.6 (versionCode 7). The final release APK passed the
emulator smoke test and the 80-test suite. Physical GPay/BHIM verification
remains pending. See `docs/releases/v1.6.md` for the shipped APK details.
