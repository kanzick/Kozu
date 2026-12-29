package vn.kozu.game.mania.skin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import vn.kozu.game.mania.gamestage.scoring.Judgement

internal data class SkinColumn(
    val note: Bitmap?,
    val head: Bitmap?,
    val body: Bitmap?,
    val tail: Bitmap?,
    val key: Bitmap?,
    val keyDown: Bitmap?,
)

internal class ManiaSkin(
    val columns: List<SkinColumn>,
    val config: ManiaSkinConfig,
    val stageBottom: Bitmap?,
    val stageHint: Bitmap?,
    private val hitExplosion: Bitmap?,
    private val holdLight: Bitmap?,
    val judgements: Map<Judgement, Bitmap>,
    private val animations: Map<Bitmap, List<Bitmap>>,
    private val keyBounds: Map<Bitmap, Rect>,
    val renderDescriptors: SkinRenderDescriptorSet,
    private val bitmapRegions: Map<String, Bitmap>,
) {
    fun frame(bitmap: Bitmap, timeMs: Double, fps: Int = config.animationFps): Bitmap {
        val frames = animations[bitmap] ?: return bitmap
        val index = ((timeMs.coerceAtLeast(0.0) * fps / 1000.0).toLong() % frames.size).toInt()
        return frames[index]
    }

    fun keyBounds(bitmap: Bitmap): Rect = keyBounds.getValue(bitmap)

    fun hitExplosionFrames(): List<Bitmap> =
        hitExplosion?.let { animations[it] ?: listOf(it) } ?: emptyList()

    fun holdLightFrames(): List<Bitmap> =
        holdLight?.let { animations[it] ?: listOf(it) } ?: emptyList()

    fun renderDescriptor(component: SkinComponent, lane: Int = 0, state: String = "default"): SkinRenderDescriptor? =
        renderDescriptors.descriptors[descriptorKey(component, lane, state)]

    fun atlasEntries(): List<SkinBitmapAtlasEntry> =
        bitmapRegions.entries.sortedBy { it.key }.map { (regionId, bitmap) ->
            SkinBitmapAtlasEntry(regionId, bitmap)
        }

    companion object {
        const val SHOW_JUDGEMENT_LINE = false
        private val descriptorGeneration = AtomicLong(0)

        internal fun descriptorKey(component: SkinComponent, lane: Int, state: String): String =
            "${component.name.lowercase(Locale.ROOT)}:$lane:$state"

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

            fun image(name: String?, animatedFirst: Boolean = false, allowOneBased: Boolean = false): Bitmap? {
                if (name.isNullOrBlank()) return null
                val base = name.replace('\\', '/').lowercase(Locale.ROOT).removeSuffix(".png")
                val zeroFrame =
                    listOf("$base-0@2x.png", "$base-0.png").firstNotNullOfOrNull(indexed::get)
                val oneFrame =
                    if (allowOneBased && zeroFrame == null)
                        listOf("$base-1@2x.png", "$base-1.png").firstNotNullOfOrNull(indexed::get)
                    else null
                val firstFrame = zeroFrame ?: oneFrame
                val static = listOf("$base@2x.png", "$base.png").firstNotNullOfOrNull(indexed::get)
                if (!animatedFirst && static != null) return decode(static)
                if (firstFrame == null) return static?.let(::decode)
                val first = decode(firstFrame)
                if (first in animations) return first
                val frames = mutableListOf(first)
                var index = if (zeroFrame != null) 1 else 2
                while (true) {
                    val next =
                        listOf("$base-$index@2x.png", "$base-$index.png")
                            .firstNotNullOfOrNull(indexed::get) ?: break
                    if (frames.size >= MAX_ANIMATION_FRAMES)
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
            val stageBottom =
                image(config.value("StageBottom") ?: "mania-stage-bottom", animatedFirst = true)
            val stageHint = image(config.value("StageHint") ?: "mania-stage-hint")
            val hitExplosion = image("lightingN", animatedFirst = true, allowOneBased = true)
            val holdLight = image("lightingL", animatedFirst = true, allowOneBased = true)
            val bitmapRegions = mutableMapOf<String, Bitmap>()
            val descriptors = mutableMapOf<String, SkinRenderDescriptor>()

            fun resolveFrames(bitmap: Bitmap?, baseRegionId: String): List<SkinFrameDescriptor> {
                if (bitmap == null) return emptyList()
                val frames = animations[bitmap] ?: listOf(bitmap)
                return frames.mapIndexed { index, frame ->
                    val regionId =
                        if (frames.size == 1) baseRegionId else "$baseRegionId-$index"
                    bitmapRegions[regionId] = frame
                    SkinFrameDescriptor(regionId, frame.width, frame.height)
                }
            }

            fun addDescriptor(
                component: SkinComponent,
                lane: Int,
                state: String,
                bitmap: Bitmap?,
                baseRegionId: String,
                sizing: SkinSizingPolicy = SkinSizingPolicy.PLANE,
                bodyMode: SkinBodyMode = SkinBodyMode.STRETCH,
                clock: SkinAnimationClock = SkinAnimationClock.CHART_TIME,
                flipY: Boolean = false,
                receptorHeightFraction: Float = 0f,
            ) {
                val frames = resolveFrames(bitmap, baseRegionId)
                if (frames.isEmpty()) return
                descriptors[descriptorKey(component, lane, state)] =
                    SkinRenderDescriptor(
                        component = component,
                        lane = lane,
                        state = state,
                        frames = frames,
                        fps = config.animationFps,
                        clock = clock,
                        sizing = sizing,
                        bodyMode = bodyMode,
                        fallbackRegionId = frames.first().regionId,
                        flipY = flipY,
                        receptorHeightFraction = receptorHeightFraction,
                    )
            }

            columns.forEachIndexed { column, skinColumn ->
                addDescriptor(SkinComponent.TAP, column, "default", skinColumn.note, "tap-$column")
                addDescriptor(SkinComponent.HOLD_HEAD, column, "default", skinColumn.head, "hold-head-$column")
                addDescriptor(
                    SkinComponent.HOLD_BODY,
                    column,
                    "default",
                    skinColumn.body,
                    "hold-body-$column",
                    SkinSizingPolicy.PLANE,
                    if (config.stretchHoldBody) SkinBodyMode.STRETCH else SkinBodyMode.TILE,
                )
                addDescriptor(SkinComponent.HOLD_TAIL, column, "default", skinColumn.tail, "hold-tail-$column", flipY = true)
                addDescriptor(SkinComponent.KEY, column, "up", skinColumn.key, "key-$column-up", receptorHeightFraction = PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION)
                addDescriptor(SkinComponent.KEY_DOWN, column, "down", skinColumn.keyDown, "key-$column-down", receptorHeightFraction = PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION)
            }
            addDescriptor(SkinComponent.STAGE_BOTTOM, 0, "default", stageBottom, "stage-bottom", SkinSizingPolicy.SCREEN)
            addDescriptor(SkinComponent.STAGE_HINT, 0, "default", stageHint, "stage-hint", SkinSizingPolicy.SCREEN)
            resolveFrames(hitExplosion, "hit-explosion")
            resolveFrames(holdLight, "hold-light")
            judgements.forEach { (judgement, bitmap) ->
                addDescriptor(
                    SkinComponent.JUDGEMENT,
                    0,
                    judgement.name,
                    bitmap,
                    "judgement-${judgement.name}",
                    SkinSizingPolicy.SCREEN,
                    clock = SkinAnimationClock.EVENT_TIME,
                )
            }
            val renderDescriptors =
                SkinRenderDescriptorSet(descriptorGeneration.incrementAndGet(), descriptors)
            return ManiaSkin(
                columns,
                config,
                stageBottom,
                stageHint,
                hitExplosion,
                holdLight,
                judgements,
                animations,
                keyFrames.associateWith(::visibleBounds),
                renderDescriptors,
                bitmapRegions,
            )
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