package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.local.entity.CategoryEntity
import `in`.marxen.pocket.ui.common.CategoryCatalog

object PaymentCategorySelection {
    /**
     * QR Payment Setup always starts on Food. A category remembered from an
     * earlier payment must not change the QR default, so no persisted selection
     * is consulted here. If Food is unavailable, the first visible category is
     * used instead.
     */
    fun defaultCategoryId(categories: List<CategoryEntity>): Long? {
        val visible = CategoryCatalog.visibleForPicker(categories)
        return visible.firstOrNull { it.name.trim().equals("Food", ignoreCase = true) }?.id
            ?: visible.firstOrNull()?.id
    }
}
