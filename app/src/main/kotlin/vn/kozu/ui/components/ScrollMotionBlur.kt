package vn.kozu.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlin.math.abs
import kotlin.math.max

val LocalMotionBlurIntensity = compositionLocalOf { 0f }

private const val VELOCITY_THRESHOLD = 300f
private const val VELOCITY_RANGE = 4000f
private const val MAX_BLUR_PX = 18f
private const val DECAY_PX_PER_SECOND = 160f
private const val NANOS_PER_SECOND = 1_000_000_000f

@Composable
fun Modifier.scrollMotionBlur(): Modifier {
    val intensity = LocalMotionBlurIntensity.current
    if (intensity <= 0f || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this

    var radius by remember { mutableFloatStateOf(0f) }
    var kick by remember { mutableIntStateOf(0) }
    val connection =
        remember(intensity) {
            object : NestedScrollConnection {
                private var lastEventAt = 0L

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    val now = SystemClock.uptimeMillis()
                    val elapsed = (now - lastEventAt).coerceIn(1L, 64L)
                    lastEventAt = now
                    val velocity = abs(consumed.y) / elapsed * 1000f
                    if (velocity > VELOCITY_THRESHOLD) {
                        val limit = MAX_BLUR_PX * intensity
                        val target =
                            ((velocity - VELOCITY_THRESHOLD) / VELOCITY_RANGE * limit).coerceIn(
                                0f,
                                limit,
                            )
                        radius = max(radius, target)
                        kick++
                    }
                    return Offset.Zero
                }
            }
        }

    LaunchedEffect(kick) {
        var last = withFrameNanos { it }
        while (radius > 0.5f) {
            val now = withFrameNanos { it }
            radius -= DECAY_PX_PER_SECOND * (now - last) / NANOS_PER_SECOND
            last = now
        }
        radius = 0f
    }

    return nestedScroll(connection).graphicsLayer {
        renderEffect =
            if (radius > 0.5f)
                BlurEffect(radiusX = 0f, radiusY = radius, edgeTreatment = TileMode.Decal)
            else null
    }
}
