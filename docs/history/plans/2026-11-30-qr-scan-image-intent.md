# QR Scan → Amount → QR Image → GPay Share Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Scan a UPI QR, enter the amount in Pocket, render a new QR image containing that amount, share the image to Google Pay, and record the expense after the user confirms.

**Architecture:** CameraX + ML Kit decode the scanned QR; a pure Kotlin parser validates it. The setup screen rebuilds the UPI URI with the entered amount (dropping a merchant `sign` only when the amount changes), ZXing renders a PNG, and a FileProvider content URI is sent with `ACTION_SEND image/png` to GPay. A chooser and a save-image action are the fallback. When the user returns, a confirmation dialog records a Room transaction.

**Tech Stack:** Kotlin, Jetpack Compose, CameraX 1.4.1, ML Kit barcode-scanning 17.3.0, ZXing core 3.5.3, Room 2.8.5, Navigation Compose 2.8.9.

**Spec:** Owner-approved flow in chat, 2026-11-30. Test-sized change; no separate design document.

**Approved flow:**

1. Home → Scan (camera or gallery).
2. Payment Setup: merchant, amount, category. Amount is entered in Pocket, not GPay.
3. Pocket rebuilds the URI with `am=<amount>`, renders a 1024px QR PNG, and shows a preview.
4. Share the PNG to GPay via `ACTION_SEND`. If GPay is missing or does not handle it, use the system share sheet; the image can be saved and picked in GPay's gallery scanner.
5. On return, ask "Did you pay ₹X to Y?" Yes records an expense; No discards it.

**Signature rule:** If the scanned amount equals the entered amount, pass the raw URI through untouched and keep `sign`. If the amount is added or changed, rebuild the URI and drop `sign` (it cannot be re-signed), with a visible warning. This is the old `qr-feature.md` rule.

## Global Constraints

- Work on branch `qr-scan-image-intent`, created from `main`.
- App id/namespace is `in.marxen.pocket`; source files live under `app/src/main/java/in/pocket/pocket/` but declare `package in.marxen.pocket...` (backtick `in`).
- minSdk 26, compileSdk/targetSdk 36, JVM 17, Kotlin 2.4.20.
- Do not commit, push, tag, or open PRs. `AGENTS.md` overrides the usual commit step. Each task ends with a verification checkpoint instead.
- No Room migration. Pending payment state lives in the setup ViewModel for this test build.
- No new storage permission. Gallery uses `ActivityResultContracts.GetContent()` launched with `"image/*"`; save-image uses `ActivityResultContracts.CreateDocument("image/png")`.
- Only add the `CAMERA` permission and the camera feature (`required=false`).
- GPay package: `com.google.android.apps.nbu.paisa.user`.
- Do not add `mode` or `orgid` to a QR payload; those were intent parameters, not QR parameters.
- After every code task: `./gradlew assembleDebug` must end `BUILD SUCCESSFUL`.
- Final verification follows `AGENTS.md`: build → uninstall → install → launch → drive → assert dumps → `gfxinfo` freeze check.

## Review Focus

1. **Signed QR with a changed amount** — `sign` is dropped exactly once, a warning is shown before sharing, and an unchanged amount passes the original URI through byte-for-byte.
2. **Amount input edge cases** — empty, zero, negative, more than two decimals, commas, values above the parser maximum, and values below `mam` produce a clear error and never crash or generate a QR.
3. **URI encoding** — raw percent-encoded values survive the rebuild (`%20` stays `%20`), and no duplicate `am`, `cu`, or `sign` keys are emitted.
4. **FileProvider/share** — the content URI carries `ClipData` and `FLAG_GRANT_READ_URI_PERMISSION`; GPay direct share falls back to a chooser; no `FileUriExposedException`.
5. **Scanner and recording** — camera denial still offers gallery; a non-UPI image shows an error and does not navigate; recording inserts a lowercase `expense` with a valid category id and the entered paise amount.

---

## File Structure

**Create**

- `app/src/main/java/in/pocket/pocket/data/qr/UpiQrParser.kt` — validate `upi://pay` payloads and expose `ScannedUpiPayment`.
- `app/src/main/java/in/pocket/pocket/data/qr/QrScanSession.kt` — hand the exact scanned URI from scanner to setup without route re-encoding.
- `app/src/main/java/in/pocket/pocket/data/qr/QrAmount.kt` — parse rupee text to paise and format paise for a URI.
- `app/src/main/java/in/pocket/pocket/data/qr/UpiPaymentUriBuilder.kt` — pass through or rebuild the URI with the amount.
- `app/src/main/java/in/pocket/pocket/data/qr/UpiQrEncoder.kt` — ZXing `BitMatrix` generation.
- `app/src/main/java/in/pocket/pocket/data/qr/UpiQrImage.kt` — `BitMatrix` → `Bitmap` → cache PNG / document PNG.
- `app/src/main/java/in/pocket/pocket/data/qr/UpiShareIntent.kt` — `ACTION_SEND image/png` intent, GPay target, chooser fallback.
- `app/src/main/java/in/pocket/pocket/ui/qr/QRScannerViewModel.kt` — scan/error state.
- `app/src/main/java/in/pocket/pocket/ui/qr/QRScannerScreen.kt` — camera, gallery, permission screen.
- `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupValidator.kt` — pure amount validation and signature-warning decision.
- `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupViewModel.kt` — setup state, QR generation, share, recording.
- `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupScreen.kt` — merchant, amount, category, CTA, dialogs.
- `app/src/main/java/in/pocket/pocket/ui/qr/QrPreviewSheet.kt` — QR preview, share/save actions.
- `app/src/main/res/xml/file_paths.xml` — FileProvider cache path.
- `app/src/main/res/drawable/ic_qr_scan.xml` — Home header scan icon.
- `app/src/test/java/in/pocket/pocket/data/qr/UpiQrParserTest.kt`
- `app/src/test/java/in/pocket/pocket/data/qr/QrAmountTest.kt`
- `app/src/test/java/in/pocket/pocket/data/qr/UpiPaymentUriBuilderTest.kt`
- `app/src/test/java/in/pocket/pocket/data/qr/UpiQrEncoderTest.kt`
- `app/src/test/java/in/pocket/pocket/ui/qr/QRScannerViewModelTest.kt`
- `app/src/test/java/in/pocket/pocket/ui/qr/PaymentSetupValidatorTest.kt`

**Modify**

- `gradle/libs.versions.toml` — CameraX, ML Kit, ZXing versions and libraries.
- `app/build.gradle.kts` — add CameraX, ML Kit, ZXing dependencies.
- `app/src/main/AndroidManifest.xml` — camera permission/feature, GPay + `ACTION_SEND` queries, FileProvider.
- `app/src/main/java/in/pocket/pocket/navigation/Routes.kt` — scanner/setup routes.
- `app/src/main/java/in/pocket/pocket/navigation/PocketNavHost.kt` — wire screens and Home scan action.
- `app/src/main/java/in/pocket/pocket/ui/home/HomeScreen.kt` — scan icon in the header row.
- `docs/history/context/qr-scan-image-intent-test.md` — verification results and GPay manual checklist.

---

### Task 1: UPI Parsing, Amount Parsing, and URI Rebuilding

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/data/qr/UpiQrParser.kt`
- Create: `app/src/main/java/in/pocket/pocket/data/qr/QrAmount.kt`
- Create: `app/src/main/java/in/pocket/pocket/data/qr/UpiPaymentUriBuilder.kt`
- Test: `app/src/test/java/in/pocket/pocket/data/qr/UpiQrParserTest.kt`
- Test: `app/src/test/java/in/pocket/pocket/data/qr/QrAmountTest.kt`
- Test: `app/src/test/java/in/pocket/pocket/data/qr/UpiPaymentUriBuilderTest.kt`

**Interfaces:**
- Produces: `UpiQrParser.parse(payload: String): ParseResult`
- Produces: `ScannedUpiPayment` with `rawUri`, `payeeVpa`, `payeeVpaKey`, `payeeName`, `merchantCategoryCode`, `qrTransactionRef`, `qrNote`, `qrReferenceUrl`, `qrAmountPaise`, `minAmountPaise`, `hasSignature`, `kind`
- Produces: `QrAmount.parse(input: String): Long?`, `QrAmount.format(paise: Long): String`
- Produces: `UpiPaymentUriBuilder.build(scanned: ScannedUpiPayment, amountPaise: Long): RebuiltUpiUri` with `uri` and `signatureDropped`

- [ ] **Step 1: Write the failing parser tests**

Create `UpiQrParserTest.kt` with tests for:

```kotlin
@Test fun `parses a merchant static qr`() {
    val payment = (UpiQrParser.parse(
        "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&tr=T1&tn=Lunch",
    ) as ParseResult.Valid).payment
    assertEquals("shop@okhdfcbank", payment.payeeVpa)
    assertEquals("Shop", payment.payeeName)
    assertEquals("5411", payment.merchantCategoryCode)
    assertNull(payment.qrAmountPaise)
    assertFalse(payment.hasSignature)
    assertEquals(QrKind.MERCHANT_STATIC, payment.kind)
}

@Test fun `parses a signed dynamic qr`() {
    val payment = (UpiQrParser.parse(
        "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR",
    ) as ParseResult.Valid).payment
    assertEquals(1000L, payment.qrAmountPaise)
    assertTrue(payment.hasSignature)
    assertEquals(QrKind.MERCHANT_DYNAMIC, payment.kind)
}

@Test fun `rejects a non upi payload`() {
    assertEquals(ParseResult.NotUpi, UpiQrParser.parse("https://example.com"))
}

@Test fun `rejects a bad vpa`() {
    assertEquals(ParseResult.Invalid(ParseReason.BAD_VPA), UpiQrParser.parse("upi://pay?pa=nope"))
}

@Test fun `rejects non inr`() {
    assertEquals(
        ParseResult.Invalid(ParseReason.NON_INR),
        UpiQrParser.parse("upi://pay?pa=shop@okhdfcbank&mc=5411&cu=USD"),
    )
}

@Test fun `rejects duplicate pa`() {
    assertEquals(
        ParseResult.Invalid(ParseReason.DUPLICATE_PARAM),
        UpiQrParser.parse("upi://pay?pa=a@okhdfcbank&pa=b@okhdfcbank"),
    )
}

@Test fun `parses mam and treats am zero as absent`() {
    val payment = (UpiQrParser.parse(
        "upi://pay?pa=shop@okhdfcbank&mc=5411&am=0.00&mam=5.00",
    ) as ParseResult.Valid).payment
    assertNull(payment.qrAmountPaise)
    assertEquals(500L, payment.minAmountPaise)
}
```

- [ ] **Step 2: Run the parser tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.UpiQrParserTest"`
Expected: FAIL with unresolved references to `UpiQrParser` / `ScannedUpiPayment`.

- [ ] **Step 3: Implement the parser**

Copy `app/src/main/java/in/marxen/pocket/data/qr/UpiQrParser.kt` from branch `qr-scan` (commit `4ccea0a`):

```bash
git show qr-scan:app/src/main/java/in/marxen/pocket/data/qr/UpiQrParser.kt
```

Place it at `app/src/main/java/in/pocket/pocket/data/qr/UpiQrParser.kt`; keep `package in.marxen.pocket.data.qr`. Do not change the parsing rules: max 2048 chars, VPA regex, INR-only, duplicate rejection, `am=0` treated as absent, `mam` parsed, `sign` presence recorded.

- [ ] **Step 4: Run the parser tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.UpiQrParserTest"`
Expected: PASS.

- [ ] **Step 5: Write the failing amount and builder tests**

`QrAmountTest.kt`:

```kotlin
@Test fun `parses rupees to paise`() {
    assertEquals(100L, QrAmount.parse("1"))
    assertEquals(150L, QrAmount.parse("1.5"))
    assertEquals(150L, QrAmount.parse("1.50"))
    assertEquals(123456L, QrAmount.parse("1,234.56"))
}

@Test fun `rejects invalid amounts`() {
    assertNull(QrAmount.parse(""))
    assertNull(QrAmount.parse("0"))
    assertNull(QrAmount.parse("-1"))
    assertNull(QrAmount.parse("1.234"))
    assertNull(QrAmount.parse("abc"))
}

@Test fun `formats paise with two decimals`() {
    assertEquals("12.34", QrAmount.format(1234))
}
```

`UpiPaymentUriBuilderTest.kt`:

```kotlin
private fun payment(raw: String) =
    (UpiQrParser.parse(raw) as ParseResult.Valid).payment

@Test fun `adds amount to an unsigned merchant qr`() {
    val result = UpiPaymentUriBuilder.build(
        payment("upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411&tr=T1"),
        1234,
    )
    assertEquals(
        "upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411&tr=T1&am=12.34&cu=INR",
        result.uri,
    )
    assertFalse(result.signatureDropped)
}

@Test fun `changing a signed amount drops sign once`() {
    val result = UpiPaymentUriBuilder.build(
        payment("upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR"),
        2500,
    )
    assertEquals(
        "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=25.00&cu=INR",
        result.uri,
    )
    assertTrue(result.signatureDropped)
    assertEquals(1, result.uri.split("&am=").size - 1)
    assertEquals(0, result.uri.split("&sign=").size - 1)
}

@Test fun `unchanged signed amount passes the raw uri through`() {
    val raw = "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR"
    val result = UpiPaymentUriBuilder.build(payment(raw), 1000)
    assertEquals(raw, result.uri)
    assertFalse(result.signatureDropped)
}

@Test fun `preserves raw percent encoding`() {
    val result = UpiPaymentUriBuilder.build(
        payment("upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411"),
        100,
    )
    assertTrue(result.uri.contains("pn=My%20Shop"))
    assertFalse(result.uri.contains("pn=My+Shop"))
}
```

- [ ] **Step 6: Run the amount and builder tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.QrAmountTest" --tests "in.marxen.pocket.data.qr.UpiPaymentUriBuilderTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 7: Implement `QrAmount` and `UpiPaymentUriBuilder`**

`QrAmount.parse` must:

- Strip commas, `₹`, and whitespace.
- Parse with `BigDecimal`; return `null` on failure.
- Reject values `<= 0` or `> 999999999.99`.
- Reject more than two significant decimal places (`stripTrailingZeros().scale() > 2`).
- Return `movePointRight(2).longValueExact()`.

`QrAmount.format(paise)` returns `BigDecimal.valueOf(paise, 2).toPlainString()` and requires `paise > 0`.

`UpiPaymentUriBuilder.build` must:

- Return `RebuiltUpiUri(scanned.rawUri, false)` when `scanned.qrAmountPaise == amountPaise`.
- Otherwise split the raw query on `&`, keep every non-empty raw pair whose lowercased key is not `am`, `sign`, or `cu`, then append `am=<QrAmount.format(amountPaise)>` and `cu=INR`.
- Preserve the raw pair text exactly; never decode and re-encode values.
- Set `signatureDropped = scanned.hasSignature`.

- [ ] **Step 8: Run all data-layer tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.*"`
Expected: PASS.

- [ ] **Step 9: Verification checkpoint**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`. Do not commit.

---

### Task 2: QR Rendering and FileProvider

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/in/pocket/pocket/data/qr/UpiQrEncoder.kt`
- Create: `app/src/main/java/in/pocket/pocket/data/qr/UpiQrImage.kt`
- Create: `app/src/main/res/xml/file_paths.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/in/pocket/pocket/data/qr/UpiQrEncoderTest.kt`

**Interfaces:**
- Produces: `UpiQrEncoder.encode(content: String, sizePx: Int = 1024): BitMatrix`
- Produces: `UpiQrImage.toBitmap(matrix: BitMatrix): Bitmap`
- Produces: `UpiQrImage.writeToCache(context: Context, bitmap: Bitmap): Uri`
- Produces: `UpiQrImage.writeToDocument(context: Context, bitmap: Bitmap, uri: Uri)`
- Produces: `UpiQrImage.clearCache(context: Context)`
- FileProvider authority: `${applicationId}.fileprovider`; cache path `qr/`.

- [ ] **Step 1: Add ZXing to the version catalog and app dependencies**

Add to `[versions]`:

```toml
zxing = "3.5.3"
```

Add to `[libraries]`:

```toml
zxing-core = { group = "com.google.zxing", name = "core", version.ref = "zxing" }
```

Add to `app/build.gradle.kts` dependencies:

```kotlin
implementation(libs.zxing.core)
```

- [ ] **Step 2: Write the failing encode/decode test**

`UpiQrEncoderTest.kt`:

```kotlin
@Test fun `encodes and decodes the exact upi uri`() {
    val payload = "upi://pay?pa=pocket.test@okhdfcbank&pn=Pocket%20Test%20Merchant&mc=5411&tr=POCKETTEST1"
    val matrix = UpiQrEncoder.encode(payload)
    assertEquals(1024, matrix.width)
    assertEquals(payload, decode(matrix))
}

@Test fun `writes the emulator fixture`() {
    val dir = File("build/test-qr").apply { mkdirs() }
    writePng(UpiQrEncoder.encode(TEST_FIXTURE_URI), File(dir, "upi-test.png"))
    assertTrue(File(dir, "upi-test.png").length() > 0)
}
```

`decode` uses `RGBLuminanceSource` + `BinaryBitmap` + `HybridBinarizer` + `MultiFormatReader`; `writePng` uses `BufferedImage` + `ImageIO` (JVM only). `TEST_FIXTURE_URI` is:

```text
upi://pay?pa=pocket.test@okhdfcbank&pn=Pocket%20Test%20Merchant&mc=5411&tr=POCKETTEST1&tn=Test%20payment&cu=INR
```

- [ ] **Step 3: Run the encoder test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.UpiQrEncoderTest"`
Expected: FAIL with unresolved `UpiQrEncoder`.

- [ ] **Step 4: Implement `UpiQrEncoder`**

Use `QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)` with:

- `EncodeHintType.MARGIN` = `4`
- `EncodeHintType.ERROR_CORRECTION` = `ErrorCorrectionLevel.M`
- `EncodeHintType.CHARACTER_SET` = `"UTF-8"`

- [ ] **Step 5: Run the encoder test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.UpiQrEncoderTest"`
Expected: PASS; `app/build/test-qr/upi-test.png` exists.

- [ ] **Step 6: Implement the Android image/cache helper and FileProvider**

`UpiQrImage.toBitmap` converts each `BitMatrix` cell to `0xFF000000` (set) or `0xFFFFFFFF` (unset) in an `IntArray`, then `Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)`.

`writeToCache`:

- `val dir = File(context.cacheDir, "qr").apply { mkdirs() }`
- Delete files older than 10 minutes.
- Write `upi_<timestamp>.png` with `Bitmap.compress(PNG, 100, outputStream)`.
- Return `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)`.

`writeToDocument` opens `context.contentResolver.openOutputStream(uri)` and compresses the bitmap. `clearCache` deletes every file in `cacheDir/qr` and swallows failures. Call it only after a share has returned or the preview is dismissed.

Add `res/xml/file_paths.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <cache-path name="qr_cache" path="qr/" />
</paths>
```

Add to `<application>` in `AndroidManifest.xml`:

```xml
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/file_paths" />
</provider>
```

- [ ] **Step 7: Verification checkpoint**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`. Do not commit.

---

### Task 3: Scanner (Camera + Gallery)

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/QRScannerViewModel.kt`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/QRScannerScreen.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/in/pocket/pocket/ui/qr/QRScannerViewModelTest.kt`

**Interfaces:**
- Produces: `QRScannerViewModel.uiState: StateFlow<QRScannerUiState>`
- Produces: `QRScannerViewModel.onBarcodeScanned(rawValue: String)`
- Produces: `QRScannerViewModel.onGalleryError(message: String)`
- Produces: `QRScannerViewModel.clearError()`
- Produces: `QRScannerScreen(onBack: () -> Unit, onScanned: (String) -> Unit)`

- [ ] **Step 1: Add CameraX and ML Kit dependencies**

Add to `[versions]`:

```toml
camerax = "1.4.1"
mlkit = "17.3.0"
```

Add to `[libraries]`:

```toml
androidx-camera-core = { group = "androidx.camera", name = "camera-core", version.ref = "camerax" }
androidx-camera-camera2 = { group = "androidx.camera", name = "camera-camera2", version.ref = "camerax" }
androidx-camera-lifecycle = { group = "androidx.camera", name = "camera-lifecycle", version.ref = "camerax" }
androidx-camera-view = { group = "androidx.camera", name = "camera-view", version.ref = "camerax" }
mlkit-barcode-scanning = { group = "com.google.mlkit", name = "barcode-scanning", version.ref = "mlkit" }
```

Add to `app/build.gradle.kts` dependencies:

```kotlin
implementation(libs.androidx.camera.core)
implementation(libs.androidx.camera.camera2)
implementation(libs.androidx.camera.lifecycle)
implementation(libs.androidx.camera.view)
implementation(libs.mlkit.barcode.scanning)
```

- [ ] **Step 2: Write the failing scanner ViewModel tests**

`QRScannerViewModelTest.kt`:

```kotlin
@Test fun `valid upi qr is accepted once`() {
    val vm = QRScannerViewModel()
    vm.onBarcodeScanned("upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411")
    assertTrue(vm.uiState.value.scannedPayment is ParseResult.Valid)
    vm.onBarcodeScanned("upi://pay?pa=other@okhdfcbank&pn=Other&mc=5411")
    assertEquals(
        "shop@okhdfcbank",
        (vm.uiState.value.scannedPayment as ParseResult.Valid).payment.payeeVpa,
    )
}

@Test fun `non upi qr shows an error`() {
    val vm = QRScannerViewModel()
    vm.onBarcodeScanned("https://example.com")
    assertNull(vm.uiState.value.scannedPayment)
    assertEquals("This isn't a UPI payment QR", vm.uiState.value.error)
}

@Test fun `gallery error is surfaced`() {
    val vm = QRScannerViewModel()
    vm.onGalleryError("Could not read that image")
    assertEquals("Could not read that image", vm.uiState.value.error)
}
```

- [ ] **Step 3: Run the scanner tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.ui.qr.QRScannerViewModelTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 4: Implement `QRScannerViewModel`**

Port the logic from `qr-scan` `QRScannerViewModel.kt`; keep the state fields `isScanning`, `error`, `scannedPayment`. Ignore additional scans once `scannedPayment != null`. Map `ParseResult.Invalid` to `"Invalid QR: <reason>"`, `NotUpi` to `"This isn't a UPI payment QR"`. Add `onGalleryError`.

- [ ] **Step 5: Run the scanner tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.ui.qr.QRScannerViewModelTest"`
Expected: PASS.

- [ ] **Step 6: Implement `QRScannerScreen`**

Port the camera preview and permission UI from `qr-scan` `QRScannerScreen.kt`, then add:

- A `rememberLauncherForActivityResult(ActivityResultContracts.GetContent())` gallery picker.
- Gallery decode with `InputImage.fromFilePath(context, uri)` and `BarcodeScanning.getClient(...)`, restricted to `FORMAT_QR_CODE`; on success call `viewModel.onBarcodeScanned(rawValue)`; on failure call `viewModel.onGalleryError(...)`; close the client in `addOnCompleteListener`.
- A "Choose from gallery" button in the camera overlay and in the camera-permission-denied screen.
- The permission-denied screen must not be a dead end: it offers "Choose from gallery" and "Go Back".
- Keep the existing error `AlertDialog`; `LaunchedEffect(uiState.scannedPayment)` calls `onScanned` only for `ParseResult.Valid`.
- Do not request storage permission.

- [ ] **Step 7: Add manifest camera entries and GPay/share queries**

Add before `<application>`:

```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature android:name="android.hardware.camera" android:required="false" />
```

Add after `<application>`:

```xml
<queries>
    <package android:name="com.google.android.apps.nbu.paisa.user" />
    <intent>
        <action android:name="android.intent.action.SEND" />
        <data android:mimeType="image/png" />
    </intent>
</queries>
```

- [ ] **Step 8: Verification checkpoint**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`. Do not commit.

---

### Task 4: Payment Setup, QR Preview, Share, and Confirmation

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/data/qr/UpiShareIntent.kt`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupValidator.kt`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupViewModel.kt`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupScreen.kt`
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/QrPreviewSheet.kt`
- Test: `app/src/test/java/in/pocket/pocket/ui/qr/PaymentSetupValidatorTest.kt`

**Interfaces:**
- Produces: `PaymentSetupValidator.validateAmount(payment: ScannedUpiPayment, input: String): AmountValidation`
- Produces: `AmountValidation(amountPaise: Long?, error: String?, willDropSignature: Boolean)`
- Produces: `UpiShareIntent.build(context: Context, imageUri: Uri): Intent`
- Produces: `UpiShareIntent.isGpayInstalled(context: Context): Boolean`
- Produces: `UpiShareIntent.gpayHandlesImageShare(context: Context): Boolean`
- Produces: `PaymentSetupViewModel` with `uiState`, `onAmountChanged`, `onCategorySelected`, `onCreateQr`, `onShareClicked`, `onShareLaunched`, `onShareReturned`, `onSaveImage`, `onConfirmPaid`, `onDismissConfirm`, `onDismissPreview(context)`, `clearMessage`
- Produces: `PaymentSetupScreen(scannedPaymentUri: String, onBack: () -> Unit, onFinished: () -> Unit, appContainer: AppContainer)`
- Produces: `QrPreviewSheet(preview, gpayHandlesShare, onShare, onSave, onDismiss)`

- [ ] **Step 1: Write the failing validator tests**

`PaymentSetupValidatorTest.kt`:

```kotlin
private fun payment(raw: String) =
    (UpiQrParser.parse(raw) as ParseResult.Valid).payment

@Test fun `rejects empty amount`() {
    assertNotNull(PaymentSetupValidator.validateAmount(payment(BASE), "").error)
}

@Test fun `accepts two decimals`() {
    assertEquals(1234L, PaymentSetupValidator.validateAmount(payment(BASE), "12.34").amountPaise)
}

@Test fun `rejects three decimals`() {
    assertNotNull(PaymentSetupValidator.validateAmount(payment(BASE), "12.345").error)
}

@Test fun `enforces mam`() {
    val result = PaymentSetupValidator.validateAmount(payment("$BASE&mam=5.00"), "4.99")
    assertNotNull(result.error)
    assertNull(result.amountPaise)
}

@Test fun `warns when a signed amount changes`() {
    val result = PaymentSetupValidator.validateAmount(payment("$BASE&am=10.00&sign=abc"), "25.00")
    assertTrue(result.willDropSignature)
}

@Test fun `does not warn when a signed amount is unchanged`() {
    val result = PaymentSetupValidator.validateAmount(payment("$BASE&am=10.00&sign=abc"), "10.00")
    assertFalse(result.willDropSignature)
}
```

`BASE` is `"upi://pay?pa=shop@okhdfcbank&mc=5411"`.

- [ ] **Step 2: Run the validator tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.ui.qr.PaymentSetupValidatorTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 3: Implement `PaymentSetupValidator`**

Rules:

- Parse the input with `QrAmount.parse`; on `null`, return the error `"Enter a valid amount"`.
- If `payment.minAmountPaise != null` and `amount < min`, return `"Minimum amount is ₹<formatPaiseAsRupees(min)>"`.
- `willDropSignature = payment.hasSignature && amount != payment.qrAmountPaise`.
- Return the parsed `amountPaise` when valid; `null` otherwise.

- [ ] **Step 4: Run the validator tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.ui.qr.PaymentSetupValidatorTest"`
Expected: PASS.

- [ ] **Step 5: Implement `UpiShareIntent`**

`build`:

- Create `Intent(ACTION_SEND).apply { type = "image/png"; putExtra(EXTRA_STREAM, imageUri); clipData = ClipData.newUri(context.contentResolver, "UPI QR", imageUri); addFlags(FLAG_GRANT_READ_URI_PERMISSION) }`.
- Try a direct GPay intent: `Intent(send).setPackage(GPAY_PACKAGE)`; if `resolveActivity(context.packageManager) != null`, return it.
- Otherwise return `Intent.createChooser(send, "Share UPI QR")` with `FLAG_GRANT_READ_URI_PERMISSION` added.

`isGpayInstalled` uses `getPackageInfo(GPAY_PACKAGE, 0)` and returns false on `NameNotFoundException`. `gpayHandlesImageShare` builds `Intent(ACTION_SEND).setType("image/png").setPackage(GPAY_PACKAGE)` and returns whether `resolveActivity(context.packageManager)` is non-null.

- [ ] **Step 6: Implement `PaymentSetupViewModel`**

State:

```kotlin
data class PaymentSetupUiState(
    val payment: ScannedUpiPayment? = null,
    val amountInput: String = "",
    val amountPaise: Long? = null,
    val amountError: String? = null,
    val selectedCategory: String = "Other",
    val categoryIds: Map<String, Long> = emptyMap(),
    val willDropSignature: Boolean = false,
    val preview: QrPreview? = null,
    val shareIntent: Intent? = null,
    val showConfirm: Boolean = false,
    val navigateHome: Boolean = false,
    val message: String? = null,
)
```

`QrPreview` holds `bitmap: Bitmap`, `imageUri: Uri`, `payload: String`, `amountPaise: Long`, `signatureDropped: Boolean`.

Behavior:

- Parse `scannedPaymentUri` in `init`; expose the payment or an error.
- Collect `repository.getActiveCategories().first()` into `categoryIds` (lowercase name → id) and default `selectedCategory` from `prefs.lastSelectedCategory.first()` when that name is in `Food, Groceries, Transport, Shopping, Bills, Other`; otherwise `Other`.
- `onAmountChanged` calls the validator and updates the state.
- `onCreateQr(context)` runs on `Dispatchers.Default`: build the URI with `UpiPaymentUriBuilder`, encode the matrix with `UpiQrEncoder`, convert with `UpiQrImage.toBitmap`, write with `UpiQrImage.writeToCache`, and set `preview`. Catch failures into `message`.
- `onShareClicked(context)` builds the share intent and stores it in `shareIntent`.
- `onShareLaunched()` clears `shareIntent`.
- `onShareReturned()` sets `showConfirm = true` and `preview = null`.
- `onSaveImage(context, uri)` calls `UpiQrImage.writeToDocument` on `Dispatchers.IO` and sets `message = "QR image saved"`.
- `onConfirmPaid()` inserts `TransactionEntity(type = "expense", amountPaise = amount, categoryId = categoryId, merchant = payment.payeeName ?: payment.payeeVpa, transactionDate = asiaKolkataToday(), createdAt = Instant.now(), updatedAt = Instant.now())`, calls `prefs.setLastSelectedCategory(categoryId)`, then sets `navigateHome = true`. If no category id resolves, set `message = "Category not available"` and do not insert.
- `onDismissConfirm()` sets `navigateHome = true` without recording.
- `onDismissPreview(context)` calls `UpiQrImage.clearCache(context)`, clears `preview`, and sets `shareIntent = null`.
- `clearMessage()` clears `message`.

Use `context.applicationContext` for cache writes. Do not add a Room migration or a payment-attempt table.

- [ ] **Step 7: Implement `PaymentSetupScreen` and `QrPreviewSheet`**

`PaymentSetupScreen`:

- Header with back arrow and "Scan & Pay".
- Merchant card: payee name, VPA, QR kind label.
- Amount card: `OutlinedTextField`, prefix `₹`, `KeyboardType.Decimal`, error/supporting text.
- Signature warning when `uiState.willDropSignature`: "Changing the amount removes the merchant signature. GPay may still accept the QR image; this is for testing."
- Category chips in rows of three using `Food`, `Groceries`, `Transport`, `Shopping`, `Bills`, `Other`.
- Primary button "Create QR & Share", enabled when `amountPaise != null` and a category id exists.
- Footer text: "You'll confirm the payment in GPay."
- `LaunchedEffect(uiState.shareIntent)` launches `ActivityResultContracts.StartActivityForResult`, then calls `onShareLaunched`; the result callback calls `onShareReturned`.
- `LaunchedEffect(uiState.navigateHome)` calls `onFinished`.
- `LaunchedEffect(uiState.message)` shows a Toast and calls `clearMessage`.
- A `CreateDocument("image/png")` launcher saves the preview bitmap through `viewModel.onSaveImage`.
- Compute `gpayHandlesShare = UpiShareIntent.gpayHandlesImageShare(context)` and pass it to `QrPreviewSheet`.
- A confirmation `AlertDialog` when `showConfirm`: title "Payment to <merchant>", text "Did you pay ₹<amount>?", confirm "Yes, record", dismiss "No".

`QrPreviewSheet`:

- `ModalBottomSheet` with the QR image at 240dp, merchant, amount, and the signature warning when applicable.
- Primary button: "Share to Google Pay" when `gpayHandlesShare`, otherwise "Share QR image".
- Secondary: "Save image".
- Close action calls `onDismiss`.

- [ ] **Step 8: Run all unit tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS for every test.

- [ ] **Step 9: Verification checkpoint**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`. Do not commit.

---

### Task 5: Navigation and Home Entry

**Files:**
- Modify: `app/src/main/java/in/pocket/pocket/navigation/Routes.kt`
- Modify: `app/src/main/java/in/pocket/pocket/navigation/PocketNavHost.kt`
- Modify: `app/src/main/java/in/pocket/pocket/ui/home/HomeScreen.kt`
- Create: `app/src/main/res/drawable/ic_qr_scan.xml`

**Interfaces:**
- Produces: `Routes.QR_SCANNER`, `Routes.PAYMENT_SETUP`
- Produces: `QrScanSession.set(rawUri: String)` / `QrScanSession.consume(): String?`
- Produces: `HomeScreen(..., onScanQr: () -> Unit = {})`

- [ ] **Step 1: Add routes and the scan session holder**

In `Routes.kt`:

```kotlin
const val QR_SCANNER = "qr/scanner"
const val PAYMENT_SETUP = "qr/setup"
```

Do not put the raw URI in a nav argument. Navigation decodes path arguments, which would corrupt percent-encoded merchant names before the raw pass-through. Instead create `data/qr/QrScanSession.kt`:

```kotlin
object QrScanSession {
    private var scannedUri: String? = null

    fun set(rawUri: String) { scannedUri = rawUri }

    fun consume(): String? = scannedUri.also { scannedUri = null }
}
```

The holder is intentionally in-memory for this test build; process death loses the pending scan.

- [ ] **Step 2: Wire the navigation host**

In `PocketNavHost.kt`:

- Pass `onScanQr = { navController.navigate(Routes.QR_SCANNER) }` to `HomeScreen`.
- Add:

```kotlin
composable(Routes.QR_SCANNER) {
    QRScannerScreen(
        onBack = { navController.popBackStack() },
        onScanned = { rawUri ->
            QrScanSession.set(rawUri)
            navController.navigate(Routes.PAYMENT_SETUP) {
                popUpTo(Routes.QR_SCANNER) { inclusive = true }
            }
        },
    )
}
```

- Add a `PAYMENT_SETUP` composable that reads `val rawUri = QrScanSession.consume()`; if null, run `LaunchedEffect(Unit) { navController.popBackStack() }` and return so the user never sees a blank screen. Otherwise pass it to `PaymentSetupScreen`, use `onBack = { navController.popBackStack() }`, and make `onFinished` navigate to `HOME` with `popUpTo(HOME) { inclusive = true }`.
- Keep the existing 4-tab bottom bar; the QR routes are not bottom-bar destinations, so the bar and FAB stay hidden there.

- [ ] **Step 3: Add the Home header scan action**

Add `onScanQr: () -> Unit = {}` to `HomeScreen`. In the header row, wrap the avatar in a `Row` with an `IconButton` using `R.drawable.ic_qr_scan`, content description "Scan QR", tint `PocketGreen`, and the existing avatar. Do not reintroduce a centered FAB.

- [ ] **Step 4: Add the scan icon drawable**

Create `ic_qr_scan.xml` as a 24dp vector with four corner finder squares and three small modules, using `android:fillColor="#FF000000"` so Compose tint applies.

- [ ] **Step 5: Verification checkpoint**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`. Do not commit.

---

### Task 6: End-to-End Emulator Verification and GPay Manual Checklist

**Files:**
- Create: `docs/history/context/qr-scan-image-intent-test.md`

- [ ] **Step 1: Build, uninstall, install, launch**

```bash
./gradlew assembleDebug
adb -s emulator-5554 uninstall in.marxen.pocket
./gradlew installDebug
adb -s emulator-5554 shell am start -n in.marxen.pocket/.MainActivity
```

Expected: `BUILD SUCCESSFUL`, install succeeds, app opens. If the Welcome screen appears, pass it with `adb -s emulator-5554 shell input tap 540 1790`.

- [ ] **Step 2: Push the test QR fixture**

The encoder test writes `app/build/test-qr/upi-test.png`. If it is missing, run `./gradlew :app:testDebugUnitTest --tests "in.marxen.pocket.data.qr.UpiQrEncoderTest"` first. Then push it:

```bash
adb -s emulator-5554 push app/build/test-qr/upi-test.png /sdcard/Pictures/pocket_test_qr.png
```

If DocumentsUI does not show it, use `adb shell content insert` or scan the file with the system media scanner; do not add storage permission to the app.

- [ ] **Step 3: Scan it through the gallery**

- Dump the UI: `adb -s emulator-5554 shell uiautomator dump /sdcard/window.xml && adb -s emulator-5554 shell cat /sdcard/window.xml`.
- Tap the Home scan icon using bounds from the fresh dump.
- If the camera permission dialog appears, either grant it with `adb -s emulator-5554 shell pm grant in.marxen.pocket android.permission.CAMERA` or deny it and use "Choose from gallery".
- Tap "Choose from gallery", navigate DocumentsUI to `Pictures`, select `pocket_test_qr.png`.
- Assert the Payment Setup screen shows "Pocket Test Merchant" and the VPA `pocket.test@okhdfcbank`.

- [ ] **Step 4: Enter the amount and generate the QR**

- Tap the amount field; `adb -s emulator-5554 shell input text "1.00"`.
- Select a category (e.g. Food).
- Tap "Create QR & Share".
- Assert the preview sheet shows a QR image, `₹1.00`, and the merchant.
- Pull the cached PNG and record its path:

```bash
adb -s emulator-5554 shell run-as in.marxen.pocket ls cache/qr
MSYS_NO_PATHCONV=1 adb -s emulator-5554 exec-out run-as in.marxen.pocket cat cache/qr/<file>.png > "C:/Users/sanja/AppData/Local/Temp/opencode/pocket_generated_qr.png"
```

- Assert the cached file exists and is a PNG:

```bash
python -c "print(open(r'C:/Users/sanja/AppData/Local/Temp/opencode/pocket_generated_qr.png','rb').read(8).hex())"
```

Expected: `89504e470d0a1a0a`. The payload is already covered by `UpiQrEncoderTest` and `UpiPaymentUriBuilderTest`.

- [ ] **Step 5: Share and confirm**

- Tap the primary share button (it reads "Share QR image" when GPay does not handle the share). With no GPay installed, assert the system share sheet opens and offers Google Lens/Photos.
- Choose Google Lens; assert it opens the image. Press back.
- Assert Pocket shows "Did you pay ₹1.00 to Pocket Test Merchant?".
- Tap "No"; assert the app returns Home and no transaction was added.
- Repeat the flow; tap "Yes, record"; assert the Home transaction list shows `Pocket Test Merchant` and `₹1.00`.

- [ ] **Step 6: Rendering check**

```bash
adb -s emulator-5554 shell dumpsys gfxinfo in.marxen.pocket reset
# interact with the scanner and setup screen
adb -s emulator-5554 shell dumpsys gfxinfo in.marxen.pocket
```

Expected: `Total frames rendered` stops increasing within a few frames after interaction, and `Slow UI thread` is `0`. Investigate before finishing if either fails.

- [ ] **Step 7: Document results and the GPay manual checklist**

Create `docs/history/context/qr-scan-image-intent-test.md` with:

- Date, device/emulator, build, and branch.
- What passed on the emulator (gallery scan, amount entry, QR preview, cache PNG, share sheet, Lens, record/no-record).
- The exact GPay manual test for a physical India-region phone:
  1. Install GPay and sign in.
  2. Scan an unsigned personal/merchant QR (not a signed merchant QR first).
  3. Enter ₹1 in Pocket, create the image, tap "Share to Google Pay".
  4. Record whether GPay appears in the share sheet, whether it opens a QR/payment screen, whether the amount is prefilled, and the exact error text if it fails.
  5. If GPay is not in the share sheet, save the image to Pictures, open GPay's gallery QR scanner, and repeat.
  6. Repeat with a signed merchant static QR and note whether GPay rejects the rebuilt unsigned image.
  7. Note GPay's reported ₹2,000 gallery-QR limit if it appears.
- Known limitation: GPay acceptance of `ACTION_SEND` images is unverified until the physical-device test.

- [ ] **Step 8: Final verification**

Run `./gradlew assembleDebug` one final time and confirm `BUILD SUCCESSFUL`. Do not commit.

---

## Self-Review

**Spec coverage:**

- Scan via camera and gallery → Task 3.
- Enter amount in Pocket, not GPay → Tasks 1, 4.
- Rebuild URI with `am`, preserve raw when unchanged → Task 1.
- Generate a QR PNG → Task 2.
- Share to GPay with `ACTION_SEND` → Task 4.
- Fallback chooser and save image → Tasks 4, 6.
- Confirm and record → Task 4.
- Home entry, 4-tab nav preserved → Task 5.
- Build/install/drive/rendering verification → Task 6.

**Placeholder scan:** Every step names a file, command, signature, or assertion. No `TBD`, `TODO`, or "handle edge cases".

**Type consistency:** `ScannedUpiPayment`, `RebuiltUpiUri`, `AmountValidation`, `QrPreview`, and the ViewModel method names are used consistently across tasks. `UpiQrEncoder` returns `BitMatrix`; `UpiQrImage` owns all Android `Bitmap`/`Uri` work.

**Review Focus coverage:**

- Signed QR changed amount → Task 1 builder test; Task 4 validator warning test; Task 6 signed-QR manual step.
- Amount edge cases → Task 1 `QrAmountTest`; Task 4 validator tests.
- URI encoding → Task 1 builder tests.
- FileProvider/share → Task 2 provider setup; Task 4 share intent; Task 6 emulator share.
- Scanner/recording → Task 3 ViewModel tests; Task 4 confirmation logic; Task 6 emulator flow.
