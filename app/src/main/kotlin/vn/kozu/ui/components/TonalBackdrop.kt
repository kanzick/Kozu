package vn.kozu.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import vn.kozu.domain.model.Beatmap
import coil3.request.crossfade
import coil3.request.ImageRequest
import coil3.compose.rememberAsyncImagePainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import vn.kozu.domain.model.Beatmap

private const val GLOW_DURATION_MS = 700

@Stable
class TonalGlow
internal constructor(
    private val primary: State<Color>,
    private val tertiary: State<Color>,
    private val surface: State<Color>,
    private val art: Painter?,
    saturation: Float,
) {
    private val artFilter =
        if (saturation == 1f) null
        else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })

    fun drawSurface(scope: DrawScope) {
        scope.drawRect(surface.value)
        if (art == null) {
            drawGlow(scope)
        } else {
            with(scope) {
                val side = maxOf(size.width, size.height)
                translate((size.width - side) / 2f, (size.height - side) / 2f) {
                    with(art) { draw(Size(side, side), alpha = 0.55f, colorFilter = artFilter) }
                }
            }
        }
    }

    fun drawGlow(scope: DrawScope) {
        with(scope) {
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

const val PAGE_ART_SIZE = 48
const val PAGE_ART_BLUR = 4
const val CARD_ART_SIZE = 96

fun cardArtBlur(blurDp: Int): Int = (blurDp + 4) / 8

@Composable
fun rememberBackdropArt(beatmap: Beatmap?, sizePx: Int, blurRadius: Int): Painter? {
    if (beatmap == null) return null
    val context = LocalContext.current
    val request =
        remember(beatmap.id, sizePx, blurRadius) {
            ImageRequest.Builder(context)
                .data(beatmap.thumbUrl)
                .size(sizePx)
                .transformations(
                    if (blurRadius > 0) listOf(BoxBlurTransformation(blurRadius)) else emptyList(),
                )
                .crossfade(400)
                .build()
        }
    return rememberAsyncImagePainter(request)
}

@Composable
fun BackdropArtLayer(art: Painter?) {
    if (art == null) return
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.72f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.12f)),
        )
    }
}

@Composable
fun rememberTonalGlow(art: Painter? = null, saturation: Float = 1f): TonalGlow {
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
    return remember(primary, tertiary, surface, art, saturation) {
        TonalGlow(primary, tertiary, surface, art, saturation)
    }
}

@Composable
fun Modifier.tonalBackdrop(): Modifier {
    val glow = rememberTonalGlow()
    val surface = MaterialTheme.colorScheme.surface
    val glassActive = LocalGlassBackdrop.current != null
    return (if (glassActive) this else background(surface)).then(
        if (LocalPerformanceMode.current || glassActive) Modifier
        else Modifier.drawBehind { glow.drawGlow(this) },
    )
}
