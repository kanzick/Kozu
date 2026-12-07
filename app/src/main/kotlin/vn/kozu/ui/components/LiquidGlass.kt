package vn.kozu.ui.components

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

val LocalGlassSurfaceBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
fun isGlassActive(): Boolean = LocalGlassBackdrop.current != null

@Composable
fun glassContainerColor(color: Color): Color = if (isGlassActive()) Color.Transparent else color

@Composable
fun Modifier.liquidGlass(shape: Shape): Modifier {
    val backdrop = LocalGlassBackdrop.current ?: return this
    val tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.34f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(6.dp.toPx())
            lens(14.dp.toPx(), 28.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}

@Composable
fun Modifier.glassSurface(
    shape: Shape,
    tint: Color,
): Modifier {
    val backdrop = LocalGlassSurfaceBackdrop.current ?: return this
    if (LocalGlassBackdrop.current == null) return this
    val fill = tint.copy(alpha = 0.42f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(4.dp.toPx())
            lens(10.dp.toPx(), 20.dp.toPx())
        },
        onDrawSurface = { drawRect(fill) },
    )
}

@Composable
fun glassAccent(
    color: Color,
    alpha: Float = 0.62f,
): Color = if (LocalGlassBackdrop.current != null) color.copy(alpha = alpha) else color

@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    if (LocalGlassBackdrop.current == null) return this
    val sheen =
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.28f)),
        )
    return border(0.8.dp, sheen, shape)
}
