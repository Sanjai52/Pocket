package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.local.entity.CategoryEntity
import `in`.marxen.pocket.ui.common.CategoryCatalog

object PaymentCategorySelection {
    fun defaultCategoryId(
        categories: List<CategoryEntity>,
        lastSelectedId: Long,
    ): Long? {
        val visible = CategoryCatalog.visibleForPicker(categories)
        return visible.firstOrNull { it.id == lastSelectedId }?.id
            ?: visible.firstOrNull { it.name.trim().equals("Other", ignoreCase = true) }?.id
            ?: visible.firstOrNull()?.id
    }
}
