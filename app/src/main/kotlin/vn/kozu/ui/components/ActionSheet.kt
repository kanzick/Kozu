@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package vn.kozu.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Immutable
data class SheetItem(
    val label: String,
    val icon: ImageVector? = null,
    val supporting: String? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun ActionSheet(title: String?, actions: List<SheetItem>, onDismiss: () -> Unit) {
    val sheetState = rememberSheetState()
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val dismiss: () -> Unit = {
        val _ = scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { SheetHandle() },
        containerColor = popupContainerColor(),
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .sheetContentMaxHeight()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
        ) {
            if (title != null) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 20.dp)
                            .semantics { heading() },
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                actions.forEachIndexed { index, action ->
                    val tint = if (action.destructive) scheme.error else scheme.onSurface
                    val rowShapes =
                        ListItemDefaults.segmentedShapes(index = index, count = actions.size)
                    SegmentedListItem(
                        selected = action.selected,
                        onClick = {
                            action.onClick()
                            dismiss()
                        },
                        enabled = action.enabled,
                        shapes = rowShapes,
                        modifier = Modifier.sheetRowGlass(rowShapes.shape, action.selected),
                        colors =
                            ListItemDefaults.segmentedColors(
                                containerColor =
                                    sheetRowContainer(false, scheme.surfaceContainerHigh),
                                contentColor = tint,
                                selectedContainerColor =
                                    sheetRowContainer(
                                        true,
                                        scheme.surfaceContainerHigh,
                                        scheme.secondaryContainer,
                                    ),
                                selectedContentColor =
                                    sheetRowContent(
                                        true,
                                        scheme.onSurface,
                                        scheme.onSecondaryContainer,
                                    ),
                            ),
                        leadingContent =
                            action.icon?.let { vector ->
                                {
                                    Icon(
                                        vector,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            },
                        trailingContent =
                            if (action.selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        supportingContent =
                            action.supporting?.let { text ->
                                { Text(text, style = MaterialTheme.typography.bodyMedium) }
                            },
                    ) {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight =
                                if (action.selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
