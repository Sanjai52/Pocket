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
    fun visibleForPicker_keepsFivePrimaryThenCustomWithOtherLast() {
        val names = CategoryCatalog.visibleForPicker(allDefaults + category("Pet Care"))
            .map { it.name }

        assertEquals(
            listOf("Food", "Entertainment", "Groceries", "Health", "Bills", "Pet Care", "Other"),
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

        assertEquals("Art", names[names.lastIndex - 2])
        assertEquals("zoo", names[names.lastIndex - 1])
        assertEquals("Other", names.last())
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
        assertEquals("🐾", CategoryCatalog.visualFor("Pet Care").emoji)
    }

    @Test
    fun visualFor_suggestsLocalEmojiForCustomCategoryKeywords() {
        assertEquals("🐾", CategoryCatalog.visualFor("Pet Care").emoji)
        assertEquals("☕", CategoryCatalog.visualFor("Coffee").emoji)
        assertEquals("🏋️", CategoryCatalog.visualFor("Gym").emoji)
        assertEquals("🏋️", CategoryCatalog.visualFor("Fitness").emoji)
        assertEquals("✈️", CategoryCatalog.visualFor("Trip").emoji)
        assertEquals("✈️", CategoryCatalog.visualFor("Flight").emoji)
        assertEquals("🎁", CategoryCatalog.visualFor("Gift").emoji)
        assertEquals("🏠", CategoryCatalog.visualFor("Rent").emoji)
        assertEquals("🏠", CategoryCatalog.visualFor("Home").emoji)
        assertEquals("📚", CategoryCatalog.visualFor("Course").emoji)
        assertEquals("💅", CategoryCatalog.visualFor("Salon").emoji)
        assertEquals("💅", CategoryCatalog.visualFor("Beauty").emoji)
    }

    @Test
    fun visualFor_keepsTagFallbackForUnknownCustomCategory() {
        assertEquals("🏷️", CategoryCatalog.visualFor("Miscellaneous").emoji)
        assertEquals("🏷️", CategoryCatalog.visualFor("Zoo").emoji)
    }

    private fun category(name: String): CategoryEntity = CategoryEntity(id = 100, name = name)
}
