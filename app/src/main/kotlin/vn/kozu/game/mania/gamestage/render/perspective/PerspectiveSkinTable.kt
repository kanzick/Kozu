package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.skin.SkinAnimationClock
import vn.kozu.game.mania.skin.SkinAtlasLayout
import vn.kozu.game.mania.skin.SkinAtlasRegion
import vn.kozu.game.mania.skin.SkinBlendMode
import vn.kozu.game.mania.skin.SkinBodyMode
import vn.kozu.game.mania.skin.SkinComponent
import vn.kozu.game.mania.skin.SkinRenderDescriptor
import vn.kozu.game.mania.skin.SkinRenderDescriptorSet
import vn.kozu.game.mania.skin.SkinSizingPolicy
import vn.kozu.game.mania.skin.SkinSlice
import vn.kozu.game.mania.skin.SkinUvRect

internal enum class PerspectiveSpriteState { DEFAULT, HOLDING, BROKEN }

internal data class PerspectiveSpriteFrame(
    val region: SkinAtlasRegion,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val slice: SkinSlice?,
) {
    val slices: Array<SkinUvRect>? = slice?.let {
        val uv = region.uv
        val leftEdge = uv.left + (uv.right - uv.left) * it.left
        val rightEdge = uv.left + (uv.right - uv.left) * it.right
        arrayOf(
            SkinUvRect(uv.left, uv.top, leftEdge, uv.bottom),
            SkinUvRect(leftEdge, uv.top, rightEdge, uv.bottom),
            SkinUvRect(rightEdge, uv.top, uv.right, uv.bottom),
        )
    }
}

internal class PerspectiveSprite(
    descriptor: SkinRenderDescriptor,
    private val frames: Array<PerspectiveSpriteFrame>,
) {
    val component = descriptor.component
    val sizing: SkinSizingPolicy = descriptor.sizing
    val bodyMode: SkinBodyMode = descriptor.bodyMode
    val blend: SkinBlendMode = descriptor.blend
    val flipY = descriptor.flipY
    val slice: SkinSlice? = descriptor.slice
    val pivotX = descriptor.pivotX
    val pivotY = descriptor.pivotY
    val receptorHeightFraction = descriptor.receptorHeightFraction
    val opacity = descriptor.opacity
    val red = descriptor.tintRed
    val green = descriptor.tintGreen
    val blue = descriptor.tintBlue
    private val fps = descriptor.fps
    private val clock = descriptor.clock
    val frameCount: Int get() = frames.size
    fun frameAt(index: Int): PerspectiveSpriteFrame = frames[index]

    fun frame(chartTimeMs: Double, eventTimeMs: Double, holding: Boolean): PerspectiveSpriteFrame {
        require(chartTimeMs.isFinite() && eventTimeMs.isFinite())
        if (frames.size == 1 || (component == SkinComponent.HOLD_BODY && !holding)) return frames[0]
        val time = maxOf(0.0, if (clock == SkinAnimationClock.CHART_TIME) chartTimeMs else eventTimeMs)
        val duration = 1000.0 / fps * frames.size
        val index = ((time % duration) * fps / 1000.0).toInt().coerceIn(0, frames.lastIndex)
        return frames[index]
    }
}

/**
 * Resolves descriptors and atlas regions once per skin/layout generation.
 * The caller supplies neutral, atlas-backed defaults for missing components.
 */
internal class PerspectiveSkinTable(
    keys: Int,
    descriptors: SkinRenderDescriptorSet,
    fallback: Map<SkinComponent, SkinRenderDescriptor>,
    atlas: SkinAtlasLayout,
) {
    private val components = arrayOf(
        SkinComponent.FIELD, SkinComponent.LANE, SkinComponent.PRESSED_LANE,
        SkinComponent.SEPARATOR, SkinComponent.BARLINE, SkinComponent.JUDGE_LINE,
        SkinComponent.TAP, SkinComponent.HOLD_HEAD, SkinComponent.HOLD_BODY,
        SkinComponent.HOLD_TAIL, SkinComponent.KEY, SkinComponent.KEY_DOWN,
        SkinComponent.STAGE_BOTTOM, SkinComponent.STAGE_HINT,
    )
    private val table: Array<Array<Array<PerspectiveSprite>>>
    val skinGeneration = descriptors.skinGeneration

    init {
        require(keys in 1..20)
        val source = descriptors.descriptors.values.toList()
        require(source.map { Triple(it.component, it.lane, it.state) }.distinct().size == source.size) {
            "Duplicate skin component, lane and state"
        }
        require(fallback.all { (component, descriptor) -> component == descriptor.component }) {
            "Skin fallback component mismatch"
        }
        table = Array(components.size) { componentIndex ->
            val component = components[componentIndex]
            Array(keys) { lane ->
                Array(PerspectiveSpriteState.entries.size) { stateIndex ->
                    val state = PerspectiveSpriteState.entries[stateIndex]
                    val requested = when {
                        component == SkinComponent.KEY -> "up"
                        component == SkinComponent.KEY_DOWN -> "down"
                        state == PerspectiveSpriteState.HOLDING -> "holding"
                        state == PerspectiveSpriteState.BROKEN -> "broken"
                        else -> "default"
                    }
                    fun find(type: SkinComponent, wantedState: String): SkinRenderDescriptor? =
                        source.firstOrNull { it.component == type && it.lane == lane && it.state == wantedState }
                    val default = fallback[component]
                        ?: (if (component == SkinComponent.KEY_DOWN) fallback[SkinComponent.KEY] else null)
                        ?: (if (component == SkinComponent.STAGE_BOTTOM || component == SkinComponent.STAGE_HINT) {
                            fallback[SkinComponent.FIELD]?.copy(component = component, opacity = 0f)
                        } else null)
                    val descriptor = find(component, requested)
                        ?: find(component, "default")
                        ?: (if (component == SkinComponent.KEY_DOWN) find(SkinComponent.KEY, "up") else null)
                        ?: default
                        ?: error("Missing skin fallback for $component lane $lane")
                    val backupRegion = descriptor.fallbackRegionId?.let(atlas.regions::get)
                    val backupFrame = descriptor.frames.firstOrNull {
                        it.regionId == descriptor.fallbackRegionId && backupRegion != null
                    }
                    val defaultFrame = default?.frames?.firstOrNull { atlas.regions.containsKey(it.regionId) }
                    val frames = descriptor.frames.map {
                        val region = atlas.regions[it.regionId]
                        when {
                            region != null -> PerspectiveSpriteFrame(region, it.pixelWidth, it.pixelHeight, descriptor.slice)
                            backupRegion != null -> PerspectiveSpriteFrame(
                                backupRegion,
                                backupFrame?.pixelWidth ?: backupRegion.width,
                                backupFrame?.pixelHeight ?: backupRegion.height,
                                descriptor.slice,
                            )
                            defaultFrame != null -> PerspectiveSpriteFrame(
                                atlas.regions.getValue(defaultFrame.regionId),
                                defaultFrame.pixelWidth, defaultFrame.pixelHeight, descriptor.slice,
                            )
                            else -> error("Missing atlas region ${it.regionId} for $component lane $lane")
                        }
                    }.toTypedArray()
                    PerspectiveSprite(descriptor, frames)
                }
            }
        }
    }

    fun sprite(component: SkinComponent, lane: Int, state: PerspectiveSpriteState): PerspectiveSprite {
        val componentIndex = components.indexOf(component)
        require(componentIndex >= 0 && lane in table[componentIndex].indices)
        return table[componentIndex][lane][state.ordinal]
    }
}
