package vn.kozu.ui.components

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

val LocalGlassSurfaceBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable fun isGlassActive(): Boolean = LocalGlassBackdrop.current != null

@Composable
private fun isDarkGlass(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
fun glassContainerColor(color: Color): Color = if (isGlassActive()) Color.Transparent else color

@Composable
fun glassFill(color: Color): Color =
    when {
        !isGlassActive() -> color
        isDarkGlass() -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.7f)
    }

@Composable
fun popupContainerColor(): Color {
    val colors = MaterialTheme.colorScheme
    if (!isGlassActive()) return colors.surfaceContainerHigh
    val veil =
        if (isDarkGlass()) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.7f)
    return veil.compositeOver(colors.surface.copy(alpha = 1f))
}

@Composable
fun Modifier.liquidGlass(shape: Shape): Modifier {
    val backdrop = LocalGlassBackdrop.current ?: return this
    val tint =
        if (isDarkGlass()) Color.White.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.38f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        shadow = null,
        effects = {
            vibrancy()
            blur(10.dp.toPx())
            lens(16.dp.toPx(), 32.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}

@Composable
fun Modifier.glassSurface(shape: Shape): Modifier {
    val backdrop = LocalGlassSurfaceBackdrop.current ?: return this
    if (!isGlassActive()) return this
    val tint =
        if (isDarkGlass()) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.3f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        shadow = null,
        effects = {
            vibrancy()
            blur(8.dp.toPx())
            lens(10.dp.toPx(), 22.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}

@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    if (!isGlassActive()) return this
    val sheen =
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.5f),
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.28f),
            ),
        )
    return border(0.8.dp, sheen, shape)
}
