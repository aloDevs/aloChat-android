package alochat.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * MD3 Expressive segmented list: rows of one group sit 2 dp apart on their own containers,
 * the first and last rows are rounder (like Android 16 settings).
 */
fun segmentShape(index: Int, count: Int): Shape {
    val big = 20.dp
    val small = 4.dp
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

class SegmentScope internal constructor() {
    internal val rows = mutableListOf<@Composable (Shape) -> Unit>()

    /** Adds a row; it gets its segment shape. */
    fun item(row: @Composable (shape: Shape) -> Unit) {
        rows += row
    }
}

/** A group of segmented rows with an optional label above it. */
@Composable
fun SegmentedGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    horizontal: Dp = 16.dp,
    content: SegmentScope.() -> Unit,
) {
    val scope = SegmentScope().apply(content)
    if (scope.rows.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = horizontal, vertical = 6.dp)) {
        if (title != null) Text(
            title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp, top = 6.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            scope.rows.forEachIndexed { i, row -> row(segmentShape(i, scope.rows.size)) }
        }
    }
}

/**
 * One row of a [SegmentedGroup]: icon (or any [leading]), title, optional overline/subtitle,
 * a trailing slot or a chevron when it opens something.
 */
@Composable
fun SegmentRow(
    shape: Shape,
    title: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    overline: String? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    chevron: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val item: @Composable () -> Unit = {
        ListItem(
            leadingContent = leading ?: icon?.let { { Icon(it, null, tint = if (danger || !enabled) content else MaterialTheme.colorScheme.onSurfaceVariant) } },
            overlineContent = overline?.let { { Text(it) } },
            headlineContent = { Text(title, color = content, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            supportingContent = subtitle?.let { { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
            trailingContent = trailing ?: if (chevron) ({ Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }) else null,
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
    val color = MaterialTheme.colorScheme.surfaceContainer
    if (onClick != null) Surface(onClick = onClick, enabled = enabled, shape = shape, color = color, modifier = Modifier.fillMaxWidth()) { item() }
    else Surface(shape = shape, color = color, modifier = Modifier.fillMaxWidth()) { item() }
}
