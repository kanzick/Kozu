/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package vn.kozu.ui.backdrop.internal

import android.graphics.BlurMaskFilter
import androidx.collection.LruCache
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.nativePaint
import vn.kozu.ui.backdrop.RuntimeShader
import vn.kozu.ui.backdrop.asAndroidRuntimeShader

private val blurMaskFilterCache = LruCache<Float, BlurMaskFilter>(16)

internal fun Paint.blur(radius: Float) {
    this.nativePaint.maskFilter =
        if (radius > 0f) {
            blurMaskFilterCache.get(radius)
                ?: BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL).also {
                    blurMaskFilterCache.put(radius, it)
                }
        } else null
}

internal fun Paint.setRuntimeShader(runtimeShader: RuntimeShader?) {
    val fwPaint = this.nativePaint
    val androidShader = runtimeShader?.asAndroidRuntimeShader()
    if (fwPaint.shader !== androidShader) {
        fwPaint.shader = androidShader
    }
}
