# QR Category/Subcategory and Emoji UI Alignment — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make QR payments use the same six-category picker and database-backed subcategories as Add Expense, then carry the category emoji visual language through Add Expense, QR, Home, Calendar, and category lists without putting emoji on subcategories.

**Follow-up (2026-12-01):** The Home/Calendar transaction row was simplified after
verification to show category + subcategory only. The payee/merchant remains the
stored `merchant` and is still shown on the QR setup screen, but the merchant line
was removed from the shared list row because it was redundant.

**Architecture:** Add one shared category catalog for picker ordering, emoji, and color. Add shared Compose pickers/badges and reuse them in Add Expense and QR. Extend `PaymentSetupViewModel` to hold `selectedCategoryId` and `selectedSubcategoryId`, load subcategories from the existing repository, and persist `subcategoryId` with the QR-created transaction. Replace the duplicated Home/Calendar row markup with one shared row so both screens show the same category/subcategory/payee hierarchy.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Room-backed `CategoryEntity`/`SubcategoryEntity`, existing `TransactionRepository`, Navigation Compose.

**Spec:** User-approved UI brief in the 2026-12-01 session; prior subcategory model: `docs/history/plans/2026-10-15-subcategory-ledger.md`; current QR record: `docs/history/context/pay-ui-redesign-test.md`.

## Global Constraints

- Use the existing Room category/subcategory rows and IDs. No schema migration and no new dependency.
- Category picker order: **Food, Entertainment, Groceries, Health, Bills, Other**, followed by custom categories.
- Custom categories created from Add Expense must appear in both Add Expense and QR pickers.
- Category tiles use the same emoji visual language as the QR page.
- Subcategory chips are **text-only**; do not add emoji to subcategory names or chips.
- QR category is selected before subcategory; changing category clears the subcategory.
- Subcategory is optional, matching Add Expense.
- Keep the QR app picker, QR image share, return confirmation, and **Yes/No** recording behavior unchanged.
- The payee remains the transaction’s `merchant`. It must not be used as the subcategory fallback.
- Existing transactions without subcategories must continue to display and edit correctly.
- Do not commit, push, tag, or create a release. Project rule `AGENTS.md` overrides the plan skill’s usual commit steps.
- After implementation, run the full `AGENTS.md` verify pipeline: build, reinstall, drive both Add Expense and QR flows, assert via UI dumps, and check `gfxinfo`.

## Review Focus

- A category renamed or hidden after being saved in preferences must not leave QR with no selected category.
- A custom category created from “Other” must not disappear from the picker after the Add Expense screen recomposes.
- Switching category after selecting a subcategory must not record the old subcategory.
- QR must show the chosen subcategory on Home and Calendar, while the payee remains a separate merchant line.
- Old transactions with `subcategoryId == null` and existing categories named Transport/Shopping/Education must still render with a sensible emoji or fallback.

---

### Task 1: Shared Category Catalog

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/ui/common/CategoryCatalog.kt`
- Test: `app/src/test/java/in/pocket/pocket/ui/common/CategoryCatalogTest.kt`

**Interfaces:**
- Consumes: `CategoryEntity` from `in.marxen.pocket.data.local.entity`.
- Produces:
  - `data class CategoryVisual(val emoji: String, val color: Color)`
  - `object CategoryCatalog`
  - `val CategoryCatalog.primaryNames: List<String>`
  - `fun CategoryCatalog.visibleForPicker(categories: List<CategoryEntity>): List<CategoryEntity>`
  - `fun CategoryCatalog.visualFor(name: String): CategoryVisual`

- [ ] **Step 1: Write the failing tests**

Create `CategoryCatalogTest` with category entities for all eleven defaults plus a custom category. Assert:

```kotlin
@Test
fun visibleForPicker_keepsSixPrimaryAndAppendsCustom() {
    val names = CategoryCatalog.visibleForPicker(allDefaults + category("Pet Care"))
        .map { it.name }

    assertEquals(
        listOf("Food", "Entertainment", "Groceries", "Health", "Bills", "Other", "Pet Care"),
        names,
    )
}

@Test
fun visibleForPicker_removesNonPickerDefaults() {
    val names = CategoryCatalog.visibleForPicker(allDefaults).map { it.name }

    assertFalse(names.contains("Transport"))
    assertFalse(names.contains("Shopping"))
    assertFalse(names.contains("Education"))
    assertFalse(names.contains("Travel"))
    assertFalse(names.contains("Personal"))
}

@Test
fun visualFor_usesEmojiForKnownCategoriesAndFallbackForCustom() {
    assertEquals("🍜", CategoryCatalog.visualFor("Food").emoji)
    assertEquals("🎬", CategoryCatalog.visualFor("Entertainment").emoji)
    assertEquals("🥦", CategoryCatalog.visualFor("Groceries").emoji)
    assertEquals("💊", CategoryCatalog.visualFor("Health").emoji)
    assertEquals("📋", CategoryCatalog.visualFor("Bills").emoji)
    assertEquals("📌", CategoryCatalog.visualFor("Other").emoji)
    assertEquals("🏷️", CategoryCatalog.visualFor("Pet Care").emoji)
}
```

Use simple `CategoryEntity(id = ..., name = ...)` fixtures; timestamps are not relevant.

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "*CategoryCatalogTest"`  
Expected: FAIL because `CategoryCatalog` does not exist.

- [ ] **Step 3: Implement the catalog**

In `CategoryCatalog.kt`, define the six primary order, all eleven default names, emoji/color mapping, custom-name fallback, and:

```kotlin
fun visibleForPicker(categories: List<CategoryEntity>): List<CategoryEntity> {
    val primary = categories
        .filter { it.name in primaryNames }
        .sortedBy { primaryNames.indexOf(it.name) }
    val custom = categories
        .filter { it.name !in defaultNames }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
    return primary + custom
}
```

Use the existing category colors from `AddExpenseScreen`/`CategoryListScreen`. Emoji map must cover all eleven defaults with these exact values:

```text
Food 🍜
Entertainment 🎬
Groceries 🥦
Health 💊
Bills 📋
Other 📌
Transport 🚗
Shopping 🛍️
Education 📚
Travel ✈️
Personal 🧑
```

Use `🏷️` for custom names. Keep this file UI-only; no database access.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "*CategoryCatalogTest"`  
Expected: PASS.

---

### Task 2: Shared Category and Subcategory UI

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/ui/common/CategoryPicker.kt`
- Modify: `app/src/main/java/in/pocket/pocket/ui/expense/AddExpenseScreen.kt` (category grid, subcategory row, unused imports/maps)
- Test: build + emulator UI; no separate Compose test harness exists in this project.

**Interfaces:**
- Consumes: `CategoryCatalog`, `CategoryEntity`, `SubcategoryEntity`.
- Produces:
  - `@Composable fun CategoryGrid(categories: List<CategoryEntity>, selectedCategoryId: Long?, onCategorySelected: (Long) -> Unit, onAddCustomCategory: (() -> Unit)?, modifier: Modifier = Modifier)`
  - `@Composable fun SubcategoryChips(subcategories: List<SubcategoryEntity>, selectedSubcategoryId: Long?, onSubcategorySelected: (Long) -> Unit, onAddCustomSubcategory: (() -> Unit)? = null, modifier: Modifier = Modifier)`
  - `@Composable fun CategoryEmojiBadge(name: String, modifier: Modifier = Modifier)`

- [ ] **Step 1: Implement the shared UI**

`CategoryGrid` uses `CategoryCatalog.visibleForPicker(categories)`, renders three tiles per row, uses the category emoji inside the existing colored 56dp tile, keeps the selected green border, and puts the existing small plus affordance on “Other” only when `onAddCustomCategory != null`. The label remains below the tile; custom categories get the fallback emoji/color.

`SubcategoryChips` renders the existing text-only `FilterChip` row. It must not render emoji. Preserve the “Custom” subcategory chip when `onAddCustomSubcategory` is provided.

`CategoryEmojiBadge` renders the category emoji in the existing 40dp tinted circle for transaction rows. It is used by Home/Calendar.

- [ ] **Step 2: Replace the Add Expense inline category section**

In `AddExpenseScreen`, remove the local `categoryIcons`, `categoryColors`, `displayCategories`, and the inline category `Column`. Pass the active `categories` to `CategoryGrid` with:

```kotlin
onAddCustomCategory = viewModel::showAddCategoryDialog
```

Pass the active `subcategories` to `SubcategoryChips` with:

```kotlin
onAddCustomSubcategory = viewModel::showAddSubcategoryDialog
```

Keep the existing custom category/subcategory dialogs and the existing Add Expense save behavior. The custom category created through the Other plus must now remain visible because the shared picker includes custom names.

- [ ] **Step 3: Build the app**

Run: `./gradlew :app:assembleDebug`  
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Drive Add Expense on the emulator**

With the debug build installed:
1. Open Add Expense.
2. Assert the six category labels are in the required order.
3. Assert the tile icons render as emoji, not the old vector line icons.
4. Select Food and assert text-only subcategory chips appear.
5. Create a custom category from the Other plus and assert it appears after Other.
6. Save an expense with a subcategory and confirm it returns to Home.

---

### Task 3: QR Category and Subcategory State

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentCategorySelection.kt`
- Modify: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupViewModel.kt`
- Test: `app/src/test/java/in/pocket/pocket/ui/qr/PaymentCategorySelectionTest.kt`

**Interfaces:**
- Consumes: `CategoryCatalog`, `CategoryEntity`, `TransactionRepository`, `PocketPrefs`.
- Produces:
  - `object PaymentCategorySelection`
  - `fun PaymentCategorySelection.defaultCategoryId(categories: List<CategoryEntity>, lastSelectedId: Long): Long?`
  - `PaymentSetupViewModel.categories: StateFlow<List<CategoryEntity>>`
  - `PaymentSetupViewModel.subcategories: StateFlow<List<SubcategoryEntity>>`
  - `PaymentSetupUiState.selectedCategoryId: Long?`
  - `PaymentSetupUiState.selectedSubcategoryId: Long?`
  - `fun onCategorySelected(categoryId: Long)`
  - `fun onSubcategorySelected(subcategoryId: Long)`

- [ ] **Step 1: Write failing selection tests**

```kotlin
@Test
fun defaultCategory_usesLastSelectedWhenItIsVisible() {
    val categories = allDefaults + category("Pet Care")
    assertEquals(foodId, PaymentCategorySelection.defaultCategoryId(categories, foodId))
}

@Test
fun defaultCategory_fallsBackToOtherWhenLastSelectionIsHidden() {
    val categories = allDefaults
    val transportId = categories.first { it.name == "Transport" }.id
    assertEquals(otherId, PaymentCategorySelection.defaultCategoryId(categories, transportId))
}

@Test
fun defaultCategory_fallsBackToFirstVisibleWhenOtherIsMissing() {
    val categories = listOf(category("Food"), category("Pet Care"))
    assertEquals(foodId, PaymentCategorySelection.defaultCategoryId(categories, 999L))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*PaymentCategorySelectionTest"`  
Expected: FAIL because the helper does not exist.

- [ ] **Step 3: Implement the helper and ViewModel state**

`defaultCategoryId` must use `CategoryCatalog.visibleForPicker(categories)`, prefer the last selected visible ID, then `Other`, then the first visible category.

In `PaymentSetupViewModel`:
- Replace `PAYMENT_CATEGORY_LABELS`, `selectedCategory`, and `categoryIds`.
- Add `selectedCategoryId`, `selectedSubcategoryId` to `PaymentSetupUiState`.
- Expose `categories` from `repository.getActiveCategories()`.
- Expose `subcategories` by mapping `selectedCategoryId` through `flatMapLatest` to `repository.getActiveSubcategoriesByCategoryId`, with an empty flow when no category is selected.
- Initialize `selectedCategoryId` from `PaymentCategorySelection.defaultCategoryId(categories, prefs.lastSelectedCategory.first())`.
- `onCategorySelected(id)` sets the category and clears `selectedSubcategoryId`.
- `onSubcategorySelected(id)` sets the subcategory only when a category is selected.
- `onPayClicked()` requires `selectedCategoryId`.
- `onConfirmPaid()` writes `subcategoryId = state.selectedSubcategoryId` into the `TransactionEntity` and keeps the payee in `merchant`.
- Save the selected category ID with `prefs.setLastSelectedCategory(categoryId)`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "*PaymentCategorySelectionTest"`  
Expected: PASS.

- [ ] **Step 5: Run the existing unit suite and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`  
Expected: all tests pass, `BUILD SUCCESSFUL`.

---

### Task 4: QR Category/Subcategory UI and UPI ID Label

**Files:**
- Modify: `app/src/main/java/in/pocket/pocket/ui/qr/PaymentSetupScreen.kt`

**Interfaces:**
- Consumes: shared `CategoryGrid`, `SubcategoryChips`, `PaymentSetupViewModel.categories`, `PaymentSetupViewModel.subcategories`, `PaymentSetupUiState.selectedCategoryId`, `PaymentSetupUiState.selectedSubcategoryId`.
- Produces: QR payment screen with category → subcategory selection and labeled UPI ID.

- [ ] **Step 1: Replace the static QR category grid**

Remove `CategoryOption`, `CATEGORY_OPTIONS`, and the inline QR category grid. Collect:

```kotlin
val categories by viewModel.categories.collectAsState()
val subcategories by viewModel.subcategories.collectAsState()
```

Render `CategoryGrid(categories, uiState.selectedCategoryId, viewModel::onCategorySelected, onAddCustomCategory = null)`.

QR does not create new custom categories or subcategories. It shows the custom categories/subcategories that already exist from Add Expense. Render a “Subcategory” heading and `SubcategoryChips(subcategories, uiState.selectedSubcategoryId, viewModel::onSubcategorySelected)` below the categories when the list is not empty. Do not add emoji to the heading or chips.

- [ ] **Step 2: Update BottomCta and PayeeLine**

`BottomCta` must check `uiState.selectedCategoryId != null` instead of the old `categoryIds` map.

`PayeeLine` must render the label exactly as:

```text
UPI ID: <payee vpa>
```

Keep the payee name as the primary line when available. If the name is absent, use a readable fallback for the primary line rather than duplicating the raw VPA unlabeled.

- [ ] **Step 3: Build and drive the QR screen**

Run: `./gradlew :app:assembleDebug`  
Expected: `BUILD SUCCESSFUL`.

On the emulator:
1. Scan/pick the QR and reach Scan and Pay.
2. Assert the six categories are in the required order.
3. Select Food; assert text-only subcategory chips appear.
4. Select Snacks; change the category to Health; assert Snacks is cleared and Health’s chips appear.
5. Assert the payee block contains `UPI ID:`.
6. Select a UPI app, complete the image share, return, and choose **Yes, record**.
7. Assert Home and Calendar show Food / Snacks (and, after the follow-up, no payee/merchant line), not payee-as-subcategory.

---

### Task 5: Shared Transaction Row for Home and Calendar

**Files:**
- Create: `app/src/main/java/in/pocket/pocket/ui/common/TransactionRow.kt`
- Modify: `app/src/main/java/in/pocket/pocket/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/in/pocket/pocket/ui/calendar/CalendarScreen.kt`

**Interfaces:**
- Consumes: `TransactionUi` from `in.marxen.pocket.ui.home`, `CategoryEmojiBadge`.
- Produces: `@Composable fun TransactionRow(txn: TransactionUi, onClick: () -> Unit)`.

- [ ] **Step 1: Create the shared row**

The row uses `CategoryEmojiBadge(txn.categoryName)`, shows the category name prominently, shows the subcategory in a secondary line when present, and shows the amount on the right. It must not substitute the merchant for a missing subcategory. Per the 2026-12-01 follow-up, the merchant/payee line is intentionally omitted from this row.

- [ ] **Step 2: Replace both private rows and local category maps**

Use the shared `TransactionRow` in both Home and Calendar inside their existing swipe containers. Remove the local `categoryIcons` maps, the local `TransactionRow` functions, and unused `R.drawable.ic_*` imports. Keep Home/Calendar swipe-to-delete behavior unchanged.

- [ ] **Step 3: Verify both screens**

Run: `./gradlew :app:assembleDebug`  
Expected: `BUILD SUCCESSFUL`.

On the emulator:
1. Home row for a normal Add Expense shows category emoji, category, subcategory, and the amount.
2. Calendar row for the same transaction shows the same category/subcategory hierarchy.
3. A QR-recorded expense with a selected subcategory shows that subcategory on both screens, with no payee/merchant line.
4. A QR-recorded expense without a subcategory shows no payee text in the subcategory slot.
5. An old transaction category such as Transport/Shopping still renders with a sensible emoji.

---

### Task 6: Category List Visual Consistency

**Files:**
- Modify: `app/src/main/java/in/pocket/pocket/ui/insights/CategoryListScreen.kt`

**Interfaces:**
- Consumes: `CategoryEmojiBadge` and `CategoryCatalog`.
- Produces: category rows that use the same emoji badge as the rest of the app.

- [ ] **Step 1: Replace the local icon/color maps**

Use `CategoryEmojiBadge` for the category badge and remove the local `categoryIcons`/`categoryColors` maps. Keep the existing category totals, click navigation, and percentages unchanged.

- [ ] **Step 2: Build and check the screen**

Run: `./gradlew :app:assembleDebug`  
Expected: `BUILD SUCCESSFUL`.

Open Insights → Spending by Category and confirm the category rows use the same emoji style. The subcategory chart/rows remain text-based.

---

### Task 7: Full Verification and Test Record

**Files:**
- Modify: `docs/history/context/pay-ui-redesign-test.md` or add a focused UI record under `docs/history/context/`.
- No source changes unless verification finds a defect.

- [ ] **Step 1: Run the full unit/build pipeline**

Run:

```text
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

Expected: all tests pass and `BUILD SUCCESSFUL`.

- [ ] **Step 2: Follow the AGENTS.md device pipeline**

1. Uninstall the device copy.
2. Install the new debug build.
3. Launch and pass Welcome if needed; seed the QR photo and test data.
4. Drive Add Expense end to end.
5. Drive QR scan → category → subcategory → Pay securely → UPI share → return → Yes.
6. Assert the resulting Home and Calendar rows through fresh `uiautomator dump` output.
7. Verify text-only subcategory chips and emoji category tiles.
8. Verify the six-category order and custom category.
9. Run `dumpsys gfxinfo in.marxen.pocket reset` on each touched screen; confirm the frame counter freezes and idle counters settle. Record any residual animation jank without claiming zero if the emulator still shows it.

- [ ] **Step 3: Update the test record**

Document:
- exact category/subcategory recorded by the QR flow,
- Home/Calendar rendering,
- UPI ID label,
- custom category path,
- test commands and results,
- residual rendering or physical-phone caveats.

- [ ] **Step 4: Final checks**

Run `git diff --check`; report changed files and evidence. Do not commit, push, tag, or release.
