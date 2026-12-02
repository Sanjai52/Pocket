package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.local.SubcategoryDefaults
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentCategorySelectionTest {
    private val allDefaults = SubcategoryDefaults.CATEGORY_NAMES.mapIndexed { index, name ->
        CategoryEntity(id = index + 1L, name = name)
    }
    private val foodId = allDefaults.first { it.name == "Food" }.id
    private val otherId = allDefaults.first { it.name == "Other" }.id

    @Test
    fun defaultCategory_isAlwaysFood() {
        assertEquals(foodId, PaymentCategorySelection.defaultCategoryId(allDefaults))
    }

    @Test
    fun defaultCategory_isFoodEvenWhenOtherAndCustomCategoriesExist() {
        val categories = allDefaults + category("Pet Care")

        assertEquals(foodId, PaymentCategorySelection.defaultCategoryId(categories))
        assertNotEquals(otherId, PaymentCategorySelection.defaultCategoryId(categories))
    }

    @Test
    fun defaultCategory_fallsBackToFirstVisibleWhenFoodIsMissing() {
        val entertainmentId = allDefaults.first { it.name == "Entertainment" }.id
        val withoutFood = allDefaults.filterNot { it.name == "Food" }

        assertEquals(entertainmentId, PaymentCategorySelection.defaultCategoryId(withoutFood))
    }

    @Test
    fun defaultCategory_isNullWhenNothingIsVisible() {
        val hiddenOnly = listOf(category("Transport"), category("Shopping"))

        assertNull(PaymentCategorySelection.defaultCategoryId(hiddenOnly))
    }

    private fun category(name: String): CategoryEntity = CategoryEntity(id = 100, name = name)
}
