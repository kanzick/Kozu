package vn.kozu.ui.components

import vn.kozu.domain.model.Beatmap
import coil3.request.crossfade
import coil3.request.ImageRequest
import coil3.compose.rememberAsyncImagePainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import vn.kozu.ui.backdrop.backdrops.layerBackdrop
import vn.kozu.ui.backdrop.backdrops.LayerBackdrop

private const val GLOW_DURATION_MS = 700

@Stable
class TonalGlow
internal constructor(
    private val primary: State<Color>,
    private val tertiary: State<Color>,
    private val surface: State<Color>,
    private val art: Painter? = null,
) {
    fun drawSurface(scope: DrawScope) {
        scope.drawRect(surface.value)
        drawGlow(scope)
    }

    fun drawGlow(scope: DrawScope) {
        with(scope) {
            art?.let { painter ->
                with(painter) { draw(size, alpha = 0.5f) }
                drawRect(surface.value.copy(alpha = 0.45f))
            }
            val primaryColor = primary.value
            val tertiaryColor = tertiary.value
            val height = minOf(size.height, 620.dp.toPx())
            drawRect(
                Brush.radialGradient(
                    0f to primaryColor,
                    1f to primaryColor.copy(alpha = 0f),
                    center = Offset(size.width * 0.12f, height * 0.16f),
                    radius = height * 0.78f,
                ),
            )
            drawRect(
                Brush.radialGradient(
                    0f to tertiaryColor,
                    1f to tertiaryColor.copy(alpha = 0f),
                    center = Offset(size.width * 0.94f, height * 0.36f),
                    radius = height * 0.56f,
                ),
            )
        }
    }
}

val LocalBackdropArt = staticCompositionLocalOf<Painter?> { null }

@Composable
fun rememberBackdropArt(beatmap: Beatmap?): Painter? {
    if (beatmap == null) return null
    val context = LocalContext.current
    val request =
        remember(beatmap.id) {
            ImageRequest.Builder(context).data(beatmap.thumbUrl).size(64).crossfade(400).build()
        }
    return rememberAsyncImagePainter(request)
}

@Composable
fun rememberTonalGlow(art: Painter? = LocalBackdropArt.current): TonalGlow {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val pure = colors.surface.luminance() < 0.002f
    val primary =
        animateColorAsState(
            targetValue =
                when {
                    pure -> colors.primary.copy(alpha = 0.1f)
                    dark -> colors.primary.copy(alpha = 0.34f)
                    else -> colors.primaryContainer.copy(alpha = 0.85f)
                },
            animationSpec = tween(GLOW_DURATION_MS),
            label = "backdrop-primary",
        )
    val tertiary =
        animateColorAsState(
            targetValue =
                when {
                    pure -> colors.tertiary.copy(alpha = 0.07f)
                    dark -> colors.tertiary.copy(alpha = 0.26f)
                    else -> colors.tertiaryContainer.copy(alpha = 0.7f)
                },
            animationSpec = tween(GLOW_DURATION_MS),
            label = "backdrop-tertiary",
        )
    val surface = rememberUpdatedState(colors.surface)
    return remember(primary, tertiary, surface, art) { TonalGlow(primary, tertiary, surface, art) }
}

@Composable
fun Modifier.tonalBackdrop(): Modifier {
    val glow = rememberTonalGlow()
    val surface = MaterialTheme.colorScheme.surface
    val layer = LocalGlassSurfaceBackdrop.current as? LayerBackdrop
    return background(surface)
        .then(
            if (LocalPerformanceMode.current) Modifier
            else Modifier.drawBehind { glow.drawGlow(this) },
        )
        .then(if (layer != null) Modifier.layerBackdrop(layer) else Modifier)
}
