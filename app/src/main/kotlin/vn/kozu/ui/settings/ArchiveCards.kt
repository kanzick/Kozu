@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package vn.kozu.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.glassSurface
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.rememberSheetState
import vn.kozu.ui.theme.MorphShape
import vn.kozu.ui.theme.Motion

@Composable
internal fun GlyphBadge(
    icon: ImageVector,
    glyph: RoundedPolygon,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = HubDimens.ItemIconSize,
    iconSize: Dp = HubDimens.ItemIconInnerSize,
) {
    val shape = remember(glyph) { MorphShape(Morph(glyph, glyph), 0f) }
    Box(
        modifier = modifier.size(size).background(container, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = content)
    }
}

@Composable
internal fun SurfaceCard(
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = container) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
internal fun animatedBytes(target: Long): Long {
    val value by
        animateFloatAsState(
            targetValue = target.toFloat(),
            animationSpec = tween(durationMillis = 900),
            label = "bytesCountUp",
        )
    return value.toLong()
}

@Composable
internal fun SegmentedBar(
    segments: List<Pair<Float, Color>>,
    track: Color,
    modifier: Modifier = Modifier,
) {
    val filled = segments.filter { it.first > 0f }
    val used = filled.sumOf { it.first.toDouble() }.toFloat().coerceAtMost(1f)
    Row(
        modifier = modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(track),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        filled.forEach { (weight, color) ->
            Box(Modifier.weight(weight).fillMaxHeight().background(color))
        }
        if (used < 1f) Spacer(Modifier.weight((1f - used).coerceAtLeast(0.0001f)))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LimitSheet(
    title: String,
    description: String?,
    options: List<Int>,
    selected: Int,
    label: (Int) -> String,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberSheetState()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableIntStateOf(selected) }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { SheetHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Column(
                modifier =
                    Modifier.weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 20.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { option ->
                        val checked = option == pending
                        ToggleButton(checked = checked, onCheckedChange = { pending = option }) {
                            AnimatedVisibility(visible = checked) {
                                Row {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(ButtonDefaults.IconSize),
                                    )
                                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                }
                            }
                            Text(label(option))
                        }
                    }
                }
            }
            Button(
                onClick = {
                    onApply(pending)
                    val _ = scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier =
                    Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 20.dp).height(56.dp),
            ) {
                Text(stringResource(R.string.apply))
            }
        }
    }
}

@Composable
internal fun SettingRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checked: Boolean? = null,
    chip: String? = null,
    showArrow: Boolean = false,
    setting: Setting? = null,
) {
    val colors = MaterialTheme.colorScheme
    val glass = isGlassActive()
    val highlighted = checked == true
    val container by
        animateColorAsState(
            targetValue =
                if (highlighted) colors.secondaryContainer else colors.surfaceContainerLow,
            animationSpec = Motion.effects(),
            label = "settingRowContainer",
        )
    val bring = remember { BringIntoViewRequester() }
    val flash = rememberHubFlash(setting, bring)
    val glyph =
        remember(highlighted) { if (highlighted) HubGlyphs.Appearance else HubGlyphs.Library }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (glass) Modifier.glassSurface(groupShape(index, count)) else Modifier)
                .bringIntoViewRequester(bring)
                .graphicsLayer { alpha = if (enabled) 1f else 0.5f },
        shape = groupShape(index, count),
        color = if (glass) Color.Transparent else lerp(container, colors.primaryContainer, flash),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(
                icon = icon,
                glyph = glyph,
                container = if (highlighted) colors.secondary else colors.surfaceContainerHighest,
                content = if (highlighted) colors.onSecondary else colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (chip != null) {
                    Surface(shape = CircleShape, color = colors.secondaryContainer) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (checked != null) {
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                    thumbContent =
                        if (checked) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                )
            } else if (showArrow) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}
