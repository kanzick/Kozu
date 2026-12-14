package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContentColor
import vn.kozu.ui.components.isGlassActive

@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (suspend () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SettingsPageScaffold(
        title = title,
        onBack = onBack,
        modifier = modifier,
        onRefresh = onRefresh,
        content = content,
    )
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = isGlassActive()
    val container =
        when {
            glass && highlight -> scheme.primary.copy(alpha = 0.28f)
            glass -> Color.Transparent
            highlight -> scheme.primaryContainer
            else -> scheme.surfaceContainerLow
        }
    Surface(
        modifier = modifier.glassCard(RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor =
            glassContentColor(if (highlight) scheme.onPrimaryContainer else scheme.onSurface),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = LocalContentColor.current.copy(alpha = 0.7f),
            )
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun formatInt(value: Number): String = "%,d".format(value.toLong())

fun formatDurationLong(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${formatInt(hours)}h ${minutes}m" else "${minutes}m"
}

fun formatCompact(value: Long): String =
    when {
        value >= 1_000_000_000L -> "%.2fB".format(value / 1_000_000_000.0)
        value >= 1_000_000L -> "%.1fM".format(value / 1_000_000.0)
        value >= 1_000L -> "%.1fK".format(value / 1_000.0)
        else -> value.toString()
    }

fun formatBytes(bytes: Long): String =
    when {
        bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes > 0L -> "${bytes / 1024 + 1} KB"
        else -> "0 MB"
    }
