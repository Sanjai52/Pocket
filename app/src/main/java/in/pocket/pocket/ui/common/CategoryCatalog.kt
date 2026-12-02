package `in`.marxen.pocket.ui.common

import androidx.compose.ui.graphics.Color
import `in`.marxen.pocket.data.local.SubcategoryDefaults
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import java.util.Locale

data class CategoryVisual(
    val emoji: String,
    val color: Color,
)

/**
 * Shared category presentation used by the Add Expense picker, QR payment picker,
 * transaction rows, and category totals.
 */
object CategoryCatalog {
    val primaryNames: List<String> = listOf(
        "Food",
        "Entertainment",
        "Groceries",
        "Health",
        "Bills",
        "Other",
    )

    private val allDefaultNames: Set<String> = SubcategoryDefaults.CATEGORY_NAMES
        .map { it.key() }
        .toSet()

    private val primaryKeys: List<String> = primaryNames.map { it.key() }

    private val visuals = mapOf(
        "food" to CategoryVisual("🍜", Color(0xFFFF9800)),
        "entertainment" to CategoryVisual("🎬", Color(0xFFE91E63)),
        "groceries" to CategoryVisual("🥦", Color(0xFF4CAF50)),
        "health" to CategoryVisual("💊", Color(0xFFF44336)),
        "bills" to CategoryVisual("📋", Color(0xFFF44336)),
        "other" to CategoryVisual("📌", Color(0xFF607D8B)),
        "transport" to CategoryVisual("🚗", Color(0xFF2196F3)),
        "shopping" to CategoryVisual("🛍️", Color(0xFF9C27B0)),
        "education" to CategoryVisual("📚", Color(0xFF3F51B5)),
        "travel" to CategoryVisual("✈️", Color(0xFF00BCD4)),
        "personal" to CategoryVisual("🧑", Color(0xFF795548)),
    )

    private val fallbackVisual = CategoryVisual("🏷️", Color(0xFF607D8B))

    /**
     * Returns the six primary categories in product order, followed by custom
     * categories. The seeded categories that are intentionally absent from the
     * picker (Transport, Shopping, Education, Travel, Personal) are omitted.
     */
    fun visibleForPicker(categories: List<CategoryEntity>): List<CategoryEntity> {
        val primary = categories
            .filter { it.name.key() in primaryKeys }
            .sortedBy { primaryKeys.indexOf(it.name.key()) }

        val custom = categories
            .filter { it.name.key() !in allDefaultNames }
            .sortedBy { it.name.key() }

        return primary + custom
    }

    fun visualFor(name: String): CategoryVisual = visuals[name.key()] ?: fallbackVisual

    private fun String.key(): String = trim().lowercase(Locale.ROOT)
}
