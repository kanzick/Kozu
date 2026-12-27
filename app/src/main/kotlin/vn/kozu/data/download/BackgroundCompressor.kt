package vn.kozu.data.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object BackgroundCompressor {
    const val THRESHOLD_BYTES = 600L * 1024L
    private const val MAX_EDGE = 1280
    private const val JPEG_QUALITY = 82

    fun compress(file: File): Long {
        val before = file.length()
        if (!file.isFile || before <= THRESHOLD_BYTES) return 0L
        val temporary = File(file.parentFile, ".${file.name}.part")
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val edge = max(bounds.outWidth, bounds.outHeight)
            if (edge <= 0) return 0L
            var sample = 1
            while (edge / (sample * 2) >= MAX_EDGE) sample *= 2
            val decoded =
                BitmapFactory.decodeFile(
                    file.path,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return 0L
            val scale = MAX_EDGE.toFloat() / max(decoded.width, decoded.height)
            val scaled =
                if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).roundToInt().coerceAtLeast(1),
                        (decoded.height * scale).roundToInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    decoded
                }
            val written =
                temporary.outputStream().use {
                    scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
                }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            val after = temporary.length()
            if (written && after in 1..before * 4 / 5 && temporary.renameTo(file)) before - after
            else 0L
        } catch (_: Exception) {
            0L
        } catch (_: OutOfMemoryError) {
            0L
        } finally {
            temporary.delete()
        }
    }
}