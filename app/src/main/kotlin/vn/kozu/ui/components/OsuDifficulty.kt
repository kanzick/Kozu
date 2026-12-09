package vn.kozu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

private val StarDomain = doubleArrayOf(0.1, 1.25, 2.0, 2.5, 3.3, 4.2, 4.9, 5.8, 6.7, 7.7, 9.0)

private val StarColors =
    listOf(
        Color(0xFF4290FB),
        Color(0xFF4FC0FF),
        Color(0xFF4FFFD5),
        Color(0xFF7CFF4F),
        Color(0xFFF6F05C),
        Color(0xFFFF8068),
        Color(0xFFFF4E6F),
        Color(0xFFC645B8),
        Color(0xFF6563DE),
        Color(0xFF18158E),
        Color(0xFF000000),
    )

private val TextDomain = doubleArrayOf(9.0, 9.9, 10.6, 11.5, 12.4)

private val TextColors =
    listOf(Color(0xFFF6F05C), Color(0xFFFF8068), Color(0xFFFF4E6F), Color(0xFFC645B8), Color(0xFF6563DE), Color(0xFF18158E))

private const val SPECTRUM_GAMMA = 2.2

private fun gammaMix(
    from: Color,
    to: Color,
    fraction: Float,
): Color {
    fun channel(
        a: Float,
        b: Float,
    ): Float {
        val start = Math.pow(a.toDouble(), SPECTRUM_GAMMA)
        val end = Math.pow(b.toDouble(), SPECTRUM_GAMMA)
        return Math.pow(start + (end - start) * fraction, 1.0 / SPECTRUM_GAMMA).toFloat()
    }
    return Color(channel(from.red, to.red), channel(from.green, to.green), channel(from.blue, to.blue))
}

private fun spectrum(
    value: Double,
    domain: DoubleArray,
    colors: List<Color>,
): Color {
    if (value <= domain.first()) return colors.first()
    if (value >= domain.last()) return colors.last()
    val upper = domain.indexOfFirst { it >= value }
    val lower = upper - 1
    val fraction = ((value - domain[lower]) / (domain[upper] - domain[lower])).toFloat()
    return gammaMix(colors[lower], colors[upper], fraction)
}

fun osuDifficultyColor(stars: Double): Color =
    when {
        stars < 0.1 -> Color(0xFFAAAAAA)
        stars >= 9.0 -> Color.Black
        else -> spectrum(stars, StarDomain, StarColors)
    }

fun osuDifficultyTextColor(stars: Double): Color =
    when {
        stars < 6.5 -> Color.Black
        stars < 9.0 -> Color(0xFFF6F05C)
        else -> spectrum(stars, TextDomain, TextColors)
    }

@Composable
fun OsuModeGlyph(
    mode: Int,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.12f
        when (mode) {
            0 -> {
                drawCircle(color, radius = s * 0.42f, style = Stroke(stroke))
                drawCircle(color, radius = s * 0.12f)
            }

            1 -> {
                drawCircle(color, radius = s * 0.42f, style = Stroke(stroke * 1.6f))
                drawCircle(color, radius = s * 0.2f)
            }

            2 -> {
                drawCircle(color, radius = s * 0.3f, center = Offset(s / 2f, s * 0.58f))
                drawCircle(color, radius = s * 0.1f, center = Offset(s * 0.62f, s * 0.18f))
            }

            else -> {
                val bar = s * 0.16f
                val gap = (s - bar * 4f) / 3f
                repeat(4) { i ->
                    val height = s * (0.5f + 0.15f * (i % 2))
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * (bar + gap), (s - height) / 2f),
                        size = Size(bar, height),
                        cornerRadius = CornerRadius(bar / 2f),
                    )
                }
            }
        }
    }
}

@Composable
fun DifficultyBadge(
    stars: Double,
    modifier: Modifier = Modifier,
) {
    val color = osuDifficultyColor(stars)
    Row(
        modifier =
            modifier
                .background(color, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val textColor = osuDifficultyTextColor(stars)
        Text("★", style = MaterialTheme.typography.labelMedium, color = textColor)
        Spacer(Modifier.width(4.dp))
        Text(
            text = String.format(Locale.US, "%.2f", stars),
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
        )
    }
}

@Composable
fun DifficultyStrip(
    stars: List<Double>,
    modifier: Modifier = Modifier,
    dot: Dp = 9.dp,
) {
    if (stars.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stars.forEach { rating ->
            Spacer(Modifier.size(dot).background(osuDifficultyColor(rating), CircleShape))
        }
    }
}
