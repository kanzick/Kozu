package vn.kozu.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vn.kozu.ui.theme.Oklch
import androidx.compose.material3.Surface as MaterialSurface

private const val GlassMinAlpha = 0.04f
private const val GlassMaxAlpha = 0.97f
private const val TonalChroma = 0.045

@Composable
private fun glassOverlay(color: Color): Color? {
    if (!isGlassActive() || LocalGlassNested.current) return null
    if (color.alpha < GlassMinAlpha || color.alpha > GlassMaxAlpha) return null
    val tonal = remember(color) { Oklch.fromColor(color.copy(alpha = 1f)).c > TonalChroma }
    return if (tonal) color else Color.Transparent
}

@Composable
fun Surface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    glassOutline: Boolean = true,
    content: @Composable () -> Unit,
) {
    val overlay = glassOverlay(color)
    val surfaceBorder = if (glassOutline) border else null
    if (overlay == null) {
        MaterialSurface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = surfaceBorder,
            content = content,
        )
    } else {
        MaterialSurface(
            modifier = modifier.glassSurface(shape, glassOutline),
            shape = shape,
            color = overlay,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = surfaceBorder,
        ) {
            CompositionLocalProvider(LocalGlassNested provides true, content = content)
        }
    }
}

@Composable
fun Surface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    glassOutline: Boolean = true,
    content: @Composable () -> Unit,
) {
    val overlay = glassOverlay(color)
    val surfaceBorder = if (glassOutline) border else null
    if (overlay == null) {
        MaterialSurface(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = surfaceBorder,
            interactionSource = interactionSource,
            content = content,
        )
    } else {
        MaterialSurface(
            onClick = onClick,
            modifier = modifier.minimumInteractiveComponentSize().glassSurface(shape, glassOutline),
            enabled = enabled,
            shape = shape,
            color = overlay,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = surfaceBorder,
            interactionSource = interactionSource,
        ) {
            CompositionLocalProvider(LocalGlassNested provides true, content = content)
        }
    }
}