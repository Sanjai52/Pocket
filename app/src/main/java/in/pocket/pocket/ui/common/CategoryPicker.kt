package `in`.marxen.pocket.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import `in`.marxen.pocket.data.local.entity.SubcategoryEntity
import `in`.marxen.pocket.ui.theme.PocketGreen
import `in`.marxen.pocket.ui.theme.PocketText

@Composable
fun CategoryGrid(
    categories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    onCategorySelected: (Long) -> Unit,
    onAddCustomCategory: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val rows = CategoryCatalog.visibleForPicker(categories).chunked(3)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { category ->
                    CategoryTile(
                        category = category,
                        selected = selectedCategoryId == category.id,
                        onSelected = { onCategorySelected(category.id) },
                        onAddCustomCategory = onAddCustomCategory,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: CategoryEntity,
    selected: Boolean,
    onSelected: () -> Unit,
    onAddCustomCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val visual = CategoryCatalog.visualFor(category.name)
    val shape = RoundedCornerShape(12.dp)
    val isOther = category.name.trim().equals("Other", ignoreCase = true)

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PocketGreen.copy(alpha = 0.08f) else Color.Transparent)
            .then(
                if (selected) Modifier.border(2.dp, PocketGreen, shape) else Modifier,
            )
            .clickable(onClick = onSelected)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(visual.color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = visual.emoji,
                fontSize = 24.sp,
            )
        }
        Spacer(modifier = Modifier.size(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.labelSmall,
                color = PocketText,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isOther && onAddCustomCategory != null) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add custom category",
                    tint = PocketGreen,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onAddCustomCategory),
                )
            }
        }
    }
}

@Composable
fun SubcategoryChips(
    subcategories: List<SubcategoryEntity>,
    selectedSubcategoryId: Long?,
    onSubcategorySelected: (Long) -> Unit,
    onAddCustomSubcategory: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(subcategories, key = { it.id }) { subcategory ->
            FilterChip(
                selected = selectedSubcategoryId == subcategory.id,
                onClick = { onSubcategorySelected(subcategory.id) },
                label = { Text(subcategory.name) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PocketGreen,
                    selectedLabelColor = Color.White,
                ),
            )
        }
        if (onAddCustomSubcategory != null) {
            item(key = "custom-subcategory") {
                FilterChip(
                    selected = false,
                    onClick = onAddCustomSubcategory,
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add custom subcategory",
                                tint = PocketGreen,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Custom", color = PocketGreen)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = PocketGreen.copy(alpha = 0.1f),
                    ),
                )
            }
        }
    }
}

@Composable
fun CategoryEmojiBadge(
    name: String,
    modifier: Modifier = Modifier,
) {
    val visual = CategoryCatalog.visualFor(name)

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(visual.color.copy(alpha = 0.15f))
            .semantics { contentDescription = "$name category" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = visual.emoji,
            fontSize = 20.sp,
        )
    }
}
