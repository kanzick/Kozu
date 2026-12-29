package vn.kozu.game.mania.skin

import android.graphics.Bitmap
import android.graphics.Color
import vn.kozu.game.mania.gamestage.render.perspective.PerspectiveSkinTable

internal class PerspectiveSkinAssets private constructor(
    val atlas: SkinBitmapAtlas,
    val table: PerspectiveSkinTable,
    val hitExplosionFrames: List<SkinAtlasRegion>,
    val holdLightFrames: List<SkinAtlasRegion>,
    private val neutral: Bitmap,
) : AutoCloseable {
    private var closed = false

    override fun close() {
        if (closed) return
        atlas.pages.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        if (!neutral.isRecycled) neutral.recycle()
        closed = true
    }

    companion object {
        private const val NEUTRAL = "__kozu_perspective_neutral__"

        fun prepare(skin: ManiaSkin?, keys: Int, budget: SkinResourceBudget): PerspectiveSkinAssets {
            require(keys in 1..20)
            val neutral = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            neutral.eraseColor(Color.WHITE)
            var atlas: SkinBitmapAtlas? = null
            var complete = false
            try {
                val fallbacks = defaults()
                val descriptors = withLaneDefaults(
                    skin?.renderDescriptors ?: SkinRenderDescriptorSet(0, emptyMap()), fallbacks, keys,
                )
                val entries = (skin?.atlasEntries() ?: emptyList()) + SkinBitmapAtlasEntry(NEUTRAL, neutral)
                atlas = SkinBitmapAtlasBuilder.build(entries, budget)
                val table = PerspectiveSkinTable(keys, descriptors, fallbacks, atlas.layout)
                fun frames(base: String, frameCount: Int): List<SkinAtlasRegion> =
                    List(frameCount) { index ->
                        val id = if (frameCount == 1) base else "$base-$index"
                        atlas.layout.regions.getValue(id)
                    }
                val explosionFrames = frames("hit-explosion", skin?.hitExplosionFrames()?.size ?: 0)
                val holdFrames = frames("hold-light", skin?.holdLightFrames()?.size ?: 0)
                complete = true
                return PerspectiveSkinAssets(atlas, table, explosionFrames, holdFrames, neutral)
            } finally {
                if (!complete) {
                    atlas?.pages?.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                    if (!neutral.isRecycled) neutral.recycle()
                }
            }
        }

        private fun withLaneDefaults(
            source: SkinRenderDescriptorSet,
            fallbacks: Map<SkinComponent, SkinRenderDescriptor>,
            keys: Int,
        ): SkinRenderDescriptorSet {
            val result = source.descriptors.toMutableMap()
            val components = listOf(SkinComponent.TAP, SkinComponent.HOLD_HEAD, SkinComponent.HOLD_BODY, SkinComponent.HOLD_TAIL)
            for (component in components) {
                for (lane in 0 until keys) {
                    if (source.descriptors.values.any { it.component == component && it.lane == lane && it.state == "default" }) continue
                    val center = keys % 2 == 1 && lane == keys / 2
                    val yellow = center || minOf(lane, keys - 1 - lane) % 2 != 0
                    val opacity = when {
                        component == SkinComponent.HOLD_BODY -> 0.7f
                        yellow && !center -> 0.9f
                        else -> 1f
                    }
                    val base = fallbacks.getValue(component).copy(
                        lane = lane,
                        tintRed = if (yellow) 1f else 128f / 255f,
                        tintGreen = if (yellow) 219f / 255f else 200f / 255f,
                        tintBlue = if (yellow) 122f / 255f else 1f,
                        opacity = opacity,
                    )
                    val key = "__kozu_default_${component.name}_$lane"
                    check(key !in result) { "Reserved perspective skin descriptor key: $key" }
                    result[key] = base
                    if (component == SkinComponent.HOLD_BODY &&
                        source.descriptors.values.none { it.component == component && it.lane == lane && it.state == "holding" }
                    ) {
                        val holdingKey = "__kozu_holding_${component.name}_$lane"
                        check(holdingKey !in result) { "Reserved perspective skin descriptor key: $holdingKey" }
                        result[holdingKey] = base.copy(state = "holding", opacity = 0.85f)
                    }
                }
            }
            val values = result.values.toList()
            for (component in listOf(SkinComponent.HOLD_HEAD, SkinComponent.HOLD_BODY, SkinComponent.HOLD_TAIL)) {
                for (lane in 0 until keys) {
                    if (values.any { it.component == component && it.lane == lane && it.state == "broken" }) continue
                    val base = values.firstOrNull { it.component == component && it.lane == lane && it.state == "default" }
                        ?: fallbacks.getValue(component).copy(lane = lane)
                    val key = "__kozu_broken_${component.name}_$lane"
                    check(key !in result) { "Reserved perspective skin descriptor key: $key" }
                    result[key] = base.copy(
                        state = "broken",
                        tintRed = base.tintRed / 3f,
                        tintGreen = base.tintGreen / 3f,
                        tintBlue = base.tintBlue / 3f,
                    )
                }
            }
            return SkinRenderDescriptorSet(source.skinGeneration, result)
        }

        private fun defaults(): Map<SkinComponent, SkinRenderDescriptor> {
            fun descriptor(
                component: SkinComponent,
                width: Int,
                height: Int,
                red: Float,
                green: Float,
                blue: Float,
                opacity: Float,
                sizing: SkinSizingPolicy = SkinSizingPolicy.PLANE,
            ) = SkinRenderDescriptor(
                component = component,
                lane = 0,
                state = "default",
                frames = listOf(SkinFrameDescriptor(NEUTRAL, width, height)),
                fps = 60,
                clock = SkinAnimationClock.CHART_TIME,
                sizing = sizing,
                opacity = opacity,
                tintRed = red,
                tintGreen = green,
                tintBlue = blue,
            )
            return listOf(
                descriptor(SkinComponent.FIELD, 1, 1, 24f / 255f, 28f / 255f, 36f / 255f, 0.78f),
                descriptor(SkinComponent.LANE, 1, 1, 1f, 1f, 1f, 0f),
                descriptor(SkinComponent.PRESSED_LANE, 1, 1, 128f / 255f, 200f / 255f, 1f, 0.22f),
                descriptor(SkinComponent.SEPARATOR, 1, 1, 1f, 1f, 1f, 0.16f),
                descriptor(SkinComponent.BARLINE, 1, 1, 1f, 1f, 1f, 0.2f),
                descriptor(SkinComponent.JUDGE_LINE, 1, 1, 1f, 1f, 1f, 0f),
                descriptor(SkinComponent.KEY, 1, 1, 1f, 1f, 1f, 1f),
                descriptor(SkinComponent.KEY_DOWN, 1, 1, 1f, 1f, 1f, 1f),
                descriptor(SkinComponent.TAP, 100, 20, 128f / 255f, 200f / 255f, 1f, 1f),
                descriptor(SkinComponent.HOLD_HEAD, 100, 20, 128f / 255f, 200f / 255f, 1f, 1f),
                descriptor(SkinComponent.HOLD_BODY, 100, 100, 128f / 255f, 200f / 255f, 1f, 1f),
                descriptor(SkinComponent.HOLD_TAIL, 100, 20, 128f / 255f, 200f / 255f, 1f, 1f),
            ).associateBy { it.component }
        }
    }
}
