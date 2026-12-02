package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.local.SubcategoryDefaults
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentCategorySelectionTest {
    private val allDefaults = SubcategoryDefaults.CATEGORY_NAMES.mapIndexed { index, name ->
        CategoryEntity(id = index + 1L, name = name)
    }
    private val foodId = allDefaults.first { it.name == "Food" }.id
    private val otherId = allDefaults.first { it.name == "Other" }.id

    @Test
    fun defaultCategory_usesLastSelectedWhenItIsVisible() {
        val categories = allDefaults + category("Pet Care")

        assertEquals(foodId, PaymentCategorySelection.defaultCategoryId(categories, foodId))
    }

    @Test
    fun defaultCategory_usesLastSelectedCustomCategory() {
        val custom = category("Pet Care")
        val categories = allDefaults + custom

        assertEquals(custom.id, PaymentCategorySelection.defaultCategoryId(categories, custom.id))
    }

    @Test
    fun defaultCategory_fallsBackToOtherWhenLastSelectionIsHidden() {
        val transportId = allDefaults.first { it.name == "Transport" }.id

        assertEquals(otherId, PaymentCategorySelection.defaultCategoryId(allDefaults, transportId))
    }

    @Test
    fun defaultCategory_fallsBackToFirstVisibleWhenOtherIsMissing() {
        val food = category("Food")
        val categories = listOf(food, category("Pet Care"))

        assertEquals(food.id, PaymentCategorySelection.defaultCategoryId(categories, 999L))
    }

    private fun category(name: String): CategoryEntity = CategoryEntity(id = 100, name = name)
}
