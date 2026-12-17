package vn.kozu.game.mania.skin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import androidx.compose.ui.graphics.Color
import java.io.File
import java.io.IOException
import java.util.Locale
import vn.kozu.game.mania.gamestage.scoring.Judgement

internal data class SkinColumn(
    val note: Bitmap?,
    val head: Bitmap?,
    val body: Bitmap?,
    val tail: Bitmap?,
    val key: Bitmap?,
    val keyDown: Bitmap?,
)

internal data class NoteAppearance(val bounds: Rect, val color: Color?)

internal class ManiaSkin(
    val columns: List<SkinColumn>,
    val config: ManiaSkinConfig,
    val stageBottom: Bitmap?,
    val stageHint: Bitmap?,
    val judgements: Map<Judgement, Bitmap>,
    private val animations: Map<Bitmap, List<Bitmap>>,
    private val keyBounds: Map<Bitmap, Rect>,
    private val noteAppearances: Map<Bitmap, NoteAppearance>,
) {
    fun frame(bitmap: Bitmap, timeMs: Double, fps: Int = config.animationFps): Bitmap {
        val frames = animations[bitmap] ?: return bitmap
        val index = ((timeMs.coerceAtLeast(0.0) * fps / 1000.0).toLong() % frames.size).toInt()
        return frames[index]
    }

    fun keyBounds(bitmap: Bitmap): Rect = keyBounds.getValue(bitmap)

    fun noteAppearance(bitmap: Bitmap): NoteAppearance = noteAppearances.getValue(bitmap)

    companion object {
        fun load(directory: File, keys: Int): ManiaSkin {
            val files = directory.walkTopDown().filter { it.isFile }.toList()
            val indexed = files.associateBy {
                it.relativeTo(directory).path.replace('\\', '/').lowercase(Locale.ROOT)
            }
            val ini = indexed["skin.ini"]
            if (ini != null && ini.length() > 1024L * 1024L)
                throw IOException("skin.ini is too large")
            val config = ManiaSkinConfig.parse(ini?.readText(Charsets.UTF_8).orEmpty(), keys)
            val decoded = mutableMapOf<String, Bitmap>()
            val animations = mutableMapOf<Bitmap, List<Bitmap>>()
            var decodedPixels = 0L

            fun decode(file: File): Bitmap {
                return decoded.getOrPut(file.path) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, options)
                    if (options.outWidth <= 0 || options.outHeight <= 0) {
                        throw IOException("Invalid skin image: ${file.name}")
                    }
                    val sample = imageSampleSize(options.outWidth, options.outHeight)
                    val estimatedWidth = (options.outWidth.toLong() + sample - 1) / sample
                    val estimatedHeight = (options.outHeight.toLong() + sample - 1) / sample
                    if (decodedPixels + estimatedWidth * estimatedHeight > MAX_SKIN_PIXELS) {
                        throw IOException("Skin images exceed the memory limit")
                    }
                    val bitmap =
                        BitmapFactory.decodeFile(
                            file.path,
                            BitmapFactory.Options().apply { inSampleSize = sample },
                        ) ?: throw IOException("Cannot decode skin image: ${file.name}")
                    val pixels = bitmap.width.toLong() * bitmap.height
                    if (
                        bitmap.width > MAX_IMAGE_DIMENSION ||
                            bitmap.height > MAX_IMAGE_DIMENSION ||
                            pixels > MAX_IMAGE_PIXELS ||
                            decodedPixels + pixels > MAX_SKIN_PIXELS
                    ) {
                        bitmap.recycle()
                        throw IOException(
                            "Decoded skin image exceeds the memory limit: ${file.name}",
                        )
                    }
                    decodedPixels += pixels
                    bitmap
                }
            }

            fun image(name: String?, animatedFirst: Boolean = false): Bitmap? {
                if (name.isNullOrBlank()) return null
                val base = name.replace('\\', '/').lowercase(Locale.ROOT).removeSuffix(".png")
                val firstFrame =
                    listOf("$base-0@2x.png", "$base-0.png").firstNotNullOfOrNull(indexed::get)
                val static = listOf("$base@2x.png", "$base.png").firstNotNullOfOrNull(indexed::get)
                if (!animatedFirst && static != null) return decode(static)
                if (firstFrame == null) return static?.let(::decode)
                val first = decode(firstFrame)
                if (first in animations) return first
                val frames = mutableListOf(first)
                var index = 1
                while (true) {
                    val next =
                        listOf("$base-$index@2x.png", "$base-$index.png")
                            .firstNotNullOfOrNull(indexed::get) ?: break
                    if (index >= MAX_ANIMATION_FRAMES)
                        throw IOException("Skin animation has too many frames: $base")
                    frames += decode(next)
                    index++
                }
                if (frames.size > 1) animations[first] = frames
                return first
            }

            val columns =
                (0 until keys).map { column ->
                    val fallback = ManiaSkinConfig.fallbackColumnIndex(column, keys)
                    val note =
                        image(config.image("NoteImage", column), true)
                            ?: image("mania-note$fallback", true)
                    val head =
                        image(config.image("NoteImage", column, "H"), true)
                            ?: image("mania-note${fallback}H", true)
                            ?: note
                    val tail =
                        image(config.image("NoteImage", column, "T"), true)
                            ?: image("mania-note${fallback}T", true)
                            ?: head
                    val body =
                        image(config.image("NoteImage", column, "L"), true)
                            ?: image("mania-note${fallback}L", true)
                    val key = image(config.image("KeyImage", column)) ?: image("mania-key$fallback")
                    val down =
                        image(config.image("KeyImage", column, "D"))
                            ?: image("mania-key${fallback}D")
                            ?: key
                    SkinColumn(note, head, body, tail, key, down)
                }
            val judgements =
                listOf(
                        Judgement.PERFECT to "300g",
                        Judgement.GREAT to "300",
                        Judgement.GOOD to "200",
                        Judgement.OK to "100",
                        Judgement.MEH to "50",
                        Judgement.MISS to "0",
                    )
                    .mapNotNull { (judgement, suffix) ->
                        image(
                                config.value("Hit$suffix") ?: "mania-hit$suffix",
                                animatedFirst = true,
                            )
                            ?.let {
                                judgement to it
                            }
                    }
                    .toMap()
            val keyFrames =
                columns
                    .flatMap { listOfNotNull(it.key, it.keyDown) }
                    .flatMap { animations[it] ?: listOf(it) }
                    .distinct()
            val noteFrames =
                columns.mapNotNull { it.note }.flatMap { animations[it] ?: listOf(it) }.distinct()
            return ManiaSkin(
                columns,
                config,
                image(config.value("StageBottom") ?: "mania-stage-bottom", animatedFirst = true),
                image(config.value("StageHint") ?: "mania-stage-hint"),
                judgements,
                animations,
                keyFrames.associateWith(::visibleBounds),
                noteFrames.associateWith(::noteAppearance),
            )
        }

        internal fun noteAppearance(bitmap: Bitmap): NoteAppearance {
            val bounds = visibleBounds(bitmap)
            val centerX = bitmap.width / 2
            val centerY = bitmap.height / 2
            var nearestDistance = Long.MAX_VALUE
            var nearestColor: Int? = null
            val row = IntArray(bitmap.width)
            for (y in bounds.top until bounds.bottom) {
                bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
                for (x in bounds.left until bounds.right) {
                    if (row[x] ushr 24 < 128) continue
                    val dx = x.toLong() - centerX
                    val dy = y.toLong() - centerY
                    val distance = dx * dx + dy * dy
                    if (distance < nearestDistance) {
                        nearestDistance = distance
                        nearestColor = row[x]
                    }
                }
            }
            return NoteAppearance(bounds, nearestColor?.let { Color(it or -0x1000000) })
        }

        internal fun visibleBounds(bitmap: Bitmap): Rect {
            val row = IntArray(bitmap.width)
            var left = bitmap.width
            var top = bitmap.height
            var right = 0
            var bottom = 0
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
                for (x in row.indices) {
                    if (row[x] ushr 24 != 0) {
                        left = minOf(left, x)
                        top = minOf(top, y)
                        right = maxOf(right, x + 1)
                        bottom = y + 1
                    }
                }
            }
            return if (right > left && bottom > top) Rect(left, top, right, bottom)
            else Rect(0, 0, bitmap.width, bitmap.height)
        }

        internal fun imageSampleSize(width: Int, height: Int): Int {
            require(width > 0 && height > 0)
            var sample = 1
            while (true) {
                val scaledWidth = (width.toLong() + sample - 1) / sample
                val scaledHeight = (height.toLong() + sample - 1) / sample
                if (
                    scaledWidth <= MAX_IMAGE_DIMENSION &&
                        scaledHeight <= MAX_IMAGE_DIMENSION &&
                        scaledWidth * scaledHeight <= MAX_IMAGE_PIXELS
                )
                    return sample
                sample *= 2
            }
        }

        private const val MAX_IMAGE_DIMENSION = 8192
        private const val MAX_IMAGE_PIXELS = 134_217_728L
        private const val MAX_SKIN_PIXELS = 134_217_728L
        private const val MAX_ANIMATION_FRAMES = 512
    }
}
