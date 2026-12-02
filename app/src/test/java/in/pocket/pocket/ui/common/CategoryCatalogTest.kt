package `in`.marxen.pocket.ui.common

import `in`.marxen.pocket.data.local.SubcategoryDefaults
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CategoryCatalogTest {
    private val allDefaults = SubcategoryDefaults.CATEGORY_NAMES.mapIndexed { index, name ->
        CategoryEntity(id = index + 1L, name = name)
    }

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
    fun visibleForPicker_sortsCustomCategoriesCaseInsensitively() {
        val names = CategoryCatalog.visibleForPicker(
            allDefaults + category("zoo") + category("Art"),
        ).map { it.name }

        assertEquals("Art", names[names.lastIndex - 1])
        assertEquals("zoo", names.last())
    }

    @Test
    fun visualFor_usesEmojiForKnownCategoriesAndFallbackForCustom() {
        assertEquals("🍜", CategoryCatalog.visualFor("Food").emoji)
        assertEquals("🎬", CategoryCatalog.visualFor("Entertainment").emoji)
        assertEquals("🥦", CategoryCatalog.visualFor("Groceries").emoji)
        assertEquals("💊", CategoryCatalog.visualFor("Health").emoji)
        assertEquals("📋", CategoryCatalog.visualFor("Bills").emoji)
        assertEquals("📌", CategoryCatalog.visualFor("Other").emoji)
        assertEquals("🚗", CategoryCatalog.visualFor("Transport").emoji)
        assertEquals("🛍️", CategoryCatalog.visualFor("Shopping").emoji)
        assertEquals("📚", CategoryCatalog.visualFor("Education").emoji)
        assertEquals("✈️", CategoryCatalog.visualFor("Travel").emoji)
        assertEquals("🧑", CategoryCatalog.visualFor("Personal").emoji)
        assertEquals("🏷️", CategoryCatalog.visualFor("Pet Care").emoji)
    }

    private fun category(name: String): CategoryEntity = CategoryEntity(id = 100, name = name)
}
