package vn.kozu.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

private const val GLOW_DURATION_MS = 700

@Composable
fun Modifier.tonalBackdrop(): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val primaryGlow by animateColorAsState(
        targetValue = if (dark) colors.primary.copy(alpha = 0.34f) else colors.primaryContainer.copy(alpha = 0.85f),
        animationSpec = tween(GLOW_DURATION_MS),
        label = "backdrop-primary",
    )
    val tertiaryGlow by animateColorAsState(
        targetValue = if (dark) colors.tertiary.copy(alpha = 0.26f) else colors.tertiaryContainer.copy(alpha = 0.7f),
        animationSpec = tween(GLOW_DURATION_MS),
        label = "backdrop-tertiary",
    )
    val performance = LocalPerformanceMode.current
    return background(colors.surface).then(
        if (performance) {
            Modifier
        } else {
            Modifier.drawBehind {
                val height = minOf(size.height, 620.dp.toPx())
                drawRect(
                    Brush.radialGradient(
                        0f to primaryGlow,
                        1f to primaryGlow.copy(alpha = 0f),
                        center = Offset(size.width * 0.12f, height * 0.16f),
                        radius = height * 0.78f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        0f to tertiaryGlow,
                        1f to tertiaryGlow.copy(alpha = 0f),
                        center = Offset(size.width * 0.94f, height * 0.36f),
                        radius = height * 0.56f,
                    ),
                )
            }
        },
    )
}
