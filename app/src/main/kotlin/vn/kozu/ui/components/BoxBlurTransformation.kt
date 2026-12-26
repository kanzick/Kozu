package vn.kozu.ui.components

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation

internal class BoxBlurTransformation(private val radius: Int) : Transformation() {
    override val cacheKey: String = "box_blur_$radius"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        var source = IntArray(width * height)
        input.getPixels(source, 0, width, 0, 0, width, height)
        var target = IntArray(source.size)
        repeat(PASSES) {
            boxPass(source, target, width, height, radius)
            boxPass(target, source, height, width, radius)
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(source, 0, width, 0, 0, width, height)
        return output
    }

    private companion object {
        const val PASSES = 3
    }
}

internal fun boxPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    val window = radius * 2 + 1
    for (row in 0 until height) {
        val start = row * width
        var red = 0
        var green = 0
        var blue = 0
        for (offset in -radius..radius) {
            val pixel = source[start + offset.coerceIn(0, width - 1)]
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
        }
        for (column in 0 until width) {
            target[column * height + row] =
                (0xFF shl 24) or
                    (red / window shl 16) or
                    (green / window shl 8) or
                    (blue / window)
            val added = source[start + (column + radius + 1).coerceAtMost(width - 1)]
            val removed = source[start + (column - radius).coerceAtLeast(0)]
            red += (added shr 16 and 0xFF) - (removed shr 16 and 0xFF)
            green += (added shr 8 and 0xFF) - (removed shr 8 and 0xFF)
            blue += (added and 0xFF) - (removed and 0xFF)
        }
    }
}
