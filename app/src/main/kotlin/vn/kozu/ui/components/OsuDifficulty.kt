package vn.kozu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.floor
import vn.kozu.R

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
    listOf(
        Color(0xFFF6F05C),
        Color(0xFFFF8068),
        Color(0xFFFF4E6F),
        Color(0xFFC645B8),
        Color(0xFF6563DE),
        Color(0xFF18158E),
    )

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
    return Color(
        channel(from.red, to.red),
        channel(from.green, to.green),
        channel(from.blue, to.blue),
    )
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

fun formatStarRating(stars: Double): String =
    String.format(Locale.US, "%.2f", floor(stars * 100.0) / 100.0)

@Composable
fun OsuModeGlyph(
    mode: Int,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val icon =
        when (mode) {
            1 -> R.drawable.ic_osu_mode_taiko
            2 -> R.drawable.ic_osu_mode_fruits
            3 -> R.drawable.ic_osu_mode_mania
            else -> R.drawable.ic_osu_mode_osu
        }
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = color,
        modifier = modifier.size(size),
    )
}

@Composable
fun DifficultyBadge(
    stars: Double,
    modifier: Modifier = Modifier,
) {
    val color = osuDifficultyColor(stars)
    val textColor = osuDifficultyTextColor(stars)
    Row(
        modifier =
            modifier.background(color, CircleShape).padding(horizontal = 6.5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(7.8.dp),
        )
        Spacer(Modifier.width(5.2.dp))
        Text(
            text = formatStarRating(stars),
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 29.4.dp),
        )
    }
}

fun osuStatusColors(status: String): Pair<Color, Color> {
    val dark = Color(0xFF1C1C1C)
    return when (status.lowercase()) {
        "ranked",
        "approved" -> Color(0xFFB3FF66) to dark
        "loved" -> Color(0xFFFF66AB) to dark
        "qualified" -> Color(0xFF66CCFF) to dark
        "pending" -> Color(0xFFFFD966) to dark
        "wip" -> Color(0xFFFF9966) to dark
        else -> Color.Black to Color(0xFF939393)
    }
}

@Composable
fun StatusBadge(
    status: String,
    modifier: Modifier = Modifier,
) {
    val (container, content) = osuStatusColors(status)
    Text(
        text = status.uppercase(),
        color = content,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier =
            modifier.background(container, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun DifficultyStrip(
    stars: List<Double>,
    mode: Int,
    modifier: Modifier = Modifier,
    maxIcons: Int = 8,
) {
    if (stars.isEmpty()) return
    val shown = stars.sorted().take(maxIcons)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEach { rating -> OsuModeGlyph(mode, osuDifficultyColor(rating), size = 18.dp) }
        val extra = stars.size - shown.size
        if (extra > 0) {
            Text("+$extra", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
