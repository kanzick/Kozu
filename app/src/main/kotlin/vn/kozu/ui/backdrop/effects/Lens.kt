/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package vn.kozu.ui.backdrop.effects

import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import vn.kozu.ui.backdrop.BackdropEffectScope
import vn.kozu.ui.backdrop.internal.RoundedRectRefractionShaderString
import vn.kozu.ui.backdrop.internal.RoundedRectRefractionWithDispersionShaderString
import vn.kozu.ui.backdrop.internal.RuntimeShaderEffect
import vn.kozu.ui.backdrop.isRuntimeShaderSupported

fun BackdropEffectScope.lens(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return

    val cornerRadii = cornerRadii
    val smallestCorner = cornerRadii?.filter { it > 0f }?.minOrNull() ?: 0f
    val height = refractionHeight.fastCoerceAtMost(smallestCorner)
    val amount = refractionAmount.fastCoerceAtMost(height)
    if (cornerRadii != null && height <= 0f) return

    if (padding > 0f) {
        padding = (padding - height).fastCoerceAtLeast(0f)
    }

    val effect =
        if (cornerRadii != null) {
            val shader =
                if (!chromaticAberration) {
                    obtainRuntimeShader("Refraction", RoundedRectRefractionShaderString)
                } else {
                    obtainRuntimeShader(
                        "RefractionWithDispersion",
                        RoundedRectRefractionWithDispersionShaderString,
                    )
                }
            shader.apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("offset", -padding, -padding)
                setFloatUniform("cornerRadii", cornerRadii)
                setFloatUniform("refractionHeight", height)
                setFloatUniform("refractionAmount", -amount)
                setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
                if (chromaticAberration) {
                    setFloatUniform("chromaticAberration", 1f)
                }
            }
            RuntimeShaderEffect(shader, "content")
        } else {
            throwUnsupportedSDFException()
        }
    effect(effect)
}

// Vendored change: support for io.github.kyant0:shapes' RoundedRectangularShape was
// dropped so the vendored sources have no external dependency; this app only passes
// CornerBasedShape here.
private val BackdropEffectScope.cornerRadii: FloatArray?
    get() {
        val buffer =
            (this as? vn.kozu.ui.backdrop.BackdropEffectScopeImpl)?.cornerRadiiBuffer
                ?: FloatArray(4)
        return when (val shape = shape) {
            is AbsoluteRoundedCornerShape -> {
                val size = size
                val maxRadius = size.minDimension / 2f
                val scale =
                    (this as? vn.kozu.ui.backdrop.BackdropEffectScopeImpl)?.contentScale ?: 1f
                val topLeft = shape.topStart.toPx(size, this) * scale
                val topRight = shape.topEnd.toPx(size, this) * scale
                val bottomRight = shape.bottomEnd.toPx(size, this) * scale
                val bottomLeft = shape.bottomStart.toPx(size, this) * scale
                buffer[0] = topLeft.fastCoerceAtMost(maxRadius)
                buffer[1] = topRight.fastCoerceAtMost(maxRadius)
                buffer[2] = bottomRight.fastCoerceAtMost(maxRadius)
                buffer[3] = bottomLeft.fastCoerceAtMost(maxRadius)
                buffer
            }
            is CornerBasedShape -> {
                val size = size
                val maxRadius = size.minDimension / 2f
                val scale =
                    (this as? vn.kozu.ui.backdrop.BackdropEffectScopeImpl)?.contentScale ?: 1f
                val isLtr = layoutDirection == LayoutDirection.Ltr
                val topLeft =
                    if (isLtr) shape.topStart.toPx(size, this) * scale
                    else shape.topEnd.toPx(size, this) * scale
                val topRight =
                    if (isLtr) shape.topEnd.toPx(size, this) * scale
                    else shape.topStart.toPx(size, this) * scale
                val bottomRight =
                    if (isLtr) shape.bottomEnd.toPx(size, this) * scale
                    else shape.bottomStart.toPx(size, this) * scale
                val bottomLeft =
                    if (isLtr) shape.bottomStart.toPx(size, this) * scale
                    else shape.bottomEnd.toPx(size, this) * scale
                buffer[0] = topLeft.fastCoerceAtMost(maxRadius)
                buffer[1] = topRight.fastCoerceAtMost(maxRadius)
                buffer[2] = bottomRight.fastCoerceAtMost(maxRadius)
                buffer[3] = bottomLeft.fastCoerceAtMost(maxRadius)
                buffer
            }
            else -> null
        }
    }

private fun throwUnsupportedSDFException(): Nothing {
    throw UnsupportedOperationException(
        "Only RoundedRectangularShape or CornerBasedShape is supported in lens effects.",
    )
}
