# QR category/subcategory and emoji alignment — test record

Date: 2026-12-01
Branch: `qr-scan-image-intent`
Build: debug (`assembleDebug`), unit tests, fresh install
Device: Pixel_6 AVD (`emulator-5554`), Android 16 / API 36

## Scope

Verified the shared category/subcategory UI across Add Expense, QR setup, Home,
Calendar, and Insights category rows. This includes the follow-up requirement:
Home and Calendar list rows show the category and subcategory, but **not** the
payee/merchant. The QR setup screen still shows the payee and `UPI ID:` label.

## Build and tests

- `./gradlew :app:assembleDebug :app:testDebugUnitTest` — `BUILD SUCCESSFUL`.
- Unit results: 78 tests, 0 failures, 0 errors (17 result files).
- Fresh install: uninstalled the previous device copy, installed the debug APK,
  launched, and skipped Welcome.
- QR fixture: `app/build/test-qr/upi-test.png` pushed to
  `/sdcard/Pictures/pocket_test_qr.png`.

## Add Expense

- Category order observed in a fresh UI dump:
  **Food, Entertainment, Groceries, Health, Bills, Other**, then custom
  **Pet Care**.
- Category tiles render emoji: 🍜, 🎬, 🥦, 💊, 📋, 📌, 🏷️.
- Subcategory chips are text-only (no emoji).
- Created custom category **Pet Care** from the Other plus affordance, then
  created custom subcategory **Vet** under it.
- Created a `Pet Care / Vet` expense at ₹10.00. Home and Calendar both showed
  the category and subcategory.
- Created a normal `Food / Snacks` expense at ₹20.00. Home and Calendar both
  showed the same hierarchy.

## QR setup and payment

- QR fixture parsed to payee **Pocket Test Merchant** and displayed:
  **`UPI ID: pocket.test@okhdfcbank`**.
- QR categories matched Add Expense: the six ordered categories plus custom
  **Pet Care**. QR has no custom-category plus affordance.
- QR subcategory section is labelled **Optional** and uses the same text-only
  chips. It is visible for the selected category when subcategories exist.
- Selected `Pet Care / Vet`, then switched to Food: Vet was cleared and Food's
  subcategories appeared (Breakfast, Dinner, Drinks, Lunch, Snacks).
- Selected `Food / Snacks`, entered ₹15.00, chose **Pay securely**, selected the
  **Share UPI** test stub, returned to Pocket, and chose **Yes, record**.
- The share stub received `ACTION_SEND`, `image/png`, a FileProvider URI, and a
  1024×1024 image.
- The resulting transaction appeared on Home and Calendar as:
  **Food / Snacks** + ₹15.00. The payee line was present at that point, before
  the follow-up removal.
- Re-opened QR and tapped **Close**: returned to the transaction screen with no
  new transaction.
- Re-opened QR, entered ₹1.00 without a subcategory, completed share → return →
  **No**: the total was unchanged. This confirms subcategory is optional and
  the No path does not record a transaction.
- Re-opened QR after a confirmed QR payment: the previously confirmed Food
  category was the default selection.

## Payee removal follow-up

`TransactionRow` originally rendered `entity.merchant` below the subcategory.
After the follow-up request, the shared row no longer renders the merchant.
The QR setup screen was not changed and continues to show the payee name and
`UPI ID:`.

A fresh install/database was used for this check:

- QR transaction: `Food / Snacks`, ₹5.00.
- Home row: **Food**, **Snacks**, **₹5.00**; no `Pocket Test Merchant` text.
- Calendar row: **Food**, **Snacks**, **₹5.00**; no payee text.
- The shared row is also used for manual expenses, so both screens stay
  consistent.

## Insights category rows

Opened **Insights → See all** and confirmed the category list uses the same
emoji badge: Food 🍜 and custom Pet Care 🏷️, keeping the existing totals and
percentages.

## Scan button icon

Follow-up on 2026-12-02: emoji alternatives were rejected, so the original
`ic_qr_scan` vector was restored in the centre scan button. On the freshly
installed build, the button still exposes `content-desc="Scan QR"` and opens the
QR scanner (camera permission prompt → scanner screen). No functional change to
the scan or gallery flow.

## Rendering check

`dumpsys gfxinfo in.marxen.pocket reset` was run on Home and Calendar.

- Home idle: `Total frames rendered: 0`, `Number Slow UI thread: 0`.
- Calendar after tab switch: 4 frames rendered, 3 slow-UI frames, then frozen at
  4 across a second sample. Resetting while idle returned 0 frames / 0 slow-UI.
- Earlier Home tab transitions showed 4–5 slow-UI frames, then froze. This is
  the same emulator/Compose first-composition animation jank already recorded
  in `pay-ui-redesign-test.md`; there is no continuing recomposition loop or
  blank screen.

## Limitations

- No physical phone was connected to adb. GPay/BHIM runtime verification on the
  Samsung SM-M215F remains pending.
## Release status

Included in Pocket v1.6 (versionCode 7). The final release adds the splash
resource lint fix on top of this test build; the category/subcategory behavior
is unchanged. Physical-phone GPay/BHIM verification remains pending. See
`docs/releases/v1.6.md` for the shipped APK details.
