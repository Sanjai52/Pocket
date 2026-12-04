# QR scan → image intent — test results

> **Superseded 2026-12-01:** the image-share flow below is historical. The current
> build opens the selected installed UPI app directly; see
> `docs/history/context/pay-ui-redesign-test.md`.

Date: 2026-12-01
Branch: `qr-scan-image-intent` (base `main` at `1cedf86`)
Build: debug APK for the emulator; signed release APK for the physical-phone test
Device: Pixel_6 AVD (`sdk_gphone64_x86_64`), `emulator-5554`, Android 16 / API 36

## What passed on the emulator

- **Build and unit tests:** `./gradlew assembleDebug` and `./gradlew assembleRelease` both ended `BUILD SUCCESSFUL`; `:app:testDebugUnitTest` ran 63 tests with 0 failures.
- **Gallery scan:** selected `app/build/test-qr/upi-test.png` through the photo picker. Payment Setup showed **Pocket Test Merchant**, `pocket.test@okhdfcbank`, and **Merchant QR**.
- **Amount and category:** entered `1.00` and selected **Food**. No subcategory was required.
- **QR image:** the preview sheet showed the QR, **₹1.00**, and the merchant. The cached PNG was `cache/qr/upi_1796118223703.png`: header `89504e470d0a1a0a`, 8,628 bytes, 1024×1024 RGBA.
- **Share sheet:** the primary button read **Share QR image**. With no GPay on the emulator, the chooser offered Google **Search image** (Lens), Photos, Gmail, Drive, Maps, Print, and Quick Share — and no GPay.
- **Lens:** opened the shared image and recognised it as a UPI payment QR (`This QR code contains a UPI payment request…`), proving the PNG is readable by an external app.
- **Return and confirmation:** returning from Lens showed **Payment to Pocket Test Merchant** / **Did you pay ₹1.00?** with **No** and **Yes, record**.
  - **No:** returned Home with no transaction and `₹0.00 spent this month`.
  - **Yes, record:** returned Home with **Food / Pocket Test Merchant / ₹1.00** and the monthly total updated to **₹1.00**.
- **Rendering:** on the static setup screen, `Total frames rendered` froze at 4 after a category tap. `Slow UI thread` reported 1 frame; the pre-existing Home tab navigation baseline on the same emulator reported 6 slow frames out of 10, so the residual jank is emulator-wide (software rendering), not a QR-screen regression.

### Correction made during verification

The QR record path originally inserted `type = "expense"` (lowercase), as the plan specified. The Home list showed the transaction, but **spent this month** stayed `₹0.00` because `TransactionDao` and the calendar/insights consumers filter on uppercase `EXPENSE`. The insert was changed to `type = "EXPENSE"` and the emulator Yes path then updated the monthly total to `₹1.00`.

## Physical-phone GPay checklist

Run this on an India-region phone with GPay installed and signed in.

1. Install `test-releases/Pocket-v1.6-qr-image-intent.apk` (signed with the Pocket release key).
2. Open Pocket → the scan entry in the Home header → either scan a QR with the camera or pick one from the gallery.
3. In Payment Setup, enter **₹1**, choose a category, and tap **Create QR & Share**.
4. Record whether **Google Pay** appears in the share sheet, whether it opens a QR/payment screen, and whether the amount is prefilled. Record the exact error text if it fails.
5. If GPay does not appear, tap **Save image**, then open GPay's gallery QR scanner and pick the saved image.
6. Repeat with an unsigned personal/merchant QR first, then a signed merchant static QR. Note whether GPay rejects the rebuilt image because the signature was dropped when the amount changed.
7. Note GPay's reported ₹2,000 gallery-QR limit if it appears.

Expected current behaviour: Pocket sends an `image/png` through the system share sheet (directly to GPay when GPay resolves the intent, otherwise the chooser). After the share activity returns, Pocket asks **Did you pay ₹X?**; **Yes** records the expense and **No** discards it.

## Known limitations

- GPay's acceptance of an `ACTION_SEND` image and its gallery-QR limit are **unverified** until the physical-phone test above.
- The confirmation is based on the share activity returning, not on a payment-success callback from the UPI app. Android does not expose a reliable payment result, so the user confirms the payment.
- This build uses the Android share sheet; a custom "Pay securely" app picker (GPay/BHIM/other UPI apps) is a future change.
## Release status

The final Pocket v1.6 release uses versionCode 7 / versionName 1.6. This test
record remains historical and describes the earlier image-share flow; see
`pay-ui-redesign-test.md` for the current direct UPI app picker and
`docs/releases/v1.6.md` for the shipped APK.
