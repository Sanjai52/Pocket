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

    private const val OTHER_KEY = "other"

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
     * Local, offline emoji hints for custom category names. Groups are ordered
     * by priority; the first group with a matching word wins. Matching is
     * word-based so "Pet Care" does not accidentally match "car".
     */
    private val keywordHints: List<KeywordHint> = listOf(
        hint("🐾", 0xFF8D6E63, "pet", "pets", "petcare", "petfood", "vet", "veterinary"),
        hint("☕", 0xFF795548, "coffee", "cafe", "café", "tea", "chai"),
        hint("🏋️", 0xFFEF6C00, "gym", "fitness", "workout", "exercise"),
        hint(
            "✈️",
            0xFF00BCD4,
            "travel", "trip", "trips", "flight", "flights", "vacation", "holiday", "tour",
        ),
        hint("🎁", 0xFFE91E63, "gift", "gifts", "present", "presents"),
        hint("🏠", 0xFF795548, "rent", "rental", "rents", "home", "house", "mortgage"),
        hint(
            "📚",
            0xFF3F51B5,
            "education", "course", "courses", "tuition", "school", "college", "book", "books",
        ),
        hint("💅", 0xFFE91E63, "beauty", "salon", "spa", "makeup", "grooming", "haircut"),
        hint("🚗", 0xFF2196F3, "car", "cars", "fuel", "petrol", "diesel", "taxi", "transport"),
        hint("🛍️", 0xFF9C27B0, "shopping", "clothes", "shoes", "electronics"),
    )

    /**
     * Returns the five pickable primary categories in product order, followed by
     * custom categories and finally the "Other" tile. Keeping "Other" last leaves
     * it as the add-your-own entry point. The seeded categories that are
     * intentionally absent from the picker (Transport, Shopping, Education,
     * Travel, Personal) are omitted.
     */
    fun visibleForPicker(categories: List<CategoryEntity>): List<CategoryEntity> {
        val primary = categories
            .filter { it.name.key() in primaryKeys && it.name.key() != OTHER_KEY }
            .sortedBy { primaryKeys.indexOf(it.name.key()) }

        val custom = categories
            .filter { it.name.key() !in allDefaultNames }
            .sortedBy { it.name.key() }

        val other = categories.filter { it.name.key() == OTHER_KEY }

        return primary + custom + other
    }

    fun visualFor(name: String): CategoryVisual =
        visuals[name.key()] ?: keywordVisualFor(name) ?: fallbackVisual

    private fun keywordVisualFor(name: String): CategoryVisual? {
        val tokens = name.key()
            .split(tokenSeparator)
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val compact = tokens.joinToString(separator = "")
        return keywordHints.firstOrNull { hint ->
            hint.keywords.any { keyword -> keyword in tokens || keyword == compact }
        }?.visual
    }

    private fun hint(emoji: String, color: Long, vararg keywords: String): KeywordHint =
        KeywordHint(CategoryVisual(emoji, Color(color)), keywords.toSet())

    private data class KeywordHint(
        val visual: CategoryVisual,
        val keywords: Set<String>,
    )

    private val tokenSeparator = Regex("[^\\p{L}\\p{N}]+")

    private fun String.key(): String = trim().lowercase(Locale.ROOT)
}
