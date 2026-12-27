package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.skin.SkinComponent
import vn.kozu.game.mania.skin.SkinSizingPolicy
import vn.kozu.game.mania.skin.PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION

/**
 * Submits one semantic note command in caller order. Static field commands must
 * be submitted separately by the field pass.
 */
internal class PerspectiveNotePass(
    private val projection: PerspectiveProjection,
    private val keys: Int,
    private val clipEnd: Double,
    internal val viewportWidth: Int,
    internal val viewportHeight: Int,
    private val laneInset: Double,
    private val skin: PerspectiveSkinTable,
    textureIds: IntArray,
    private val batch: GlesSpriteBatch,
    maxBodyTiles: Int,
    private val pixelsPerSkinPixel: Double,
) {
    private val textures = textureIds.copyOf()
    private val quad = PerspectiveQuadGeometry(projection)
    private val positions = FloatArray(16)
    private val uvs = FloatArray(8)
    private var currentTexture = 0
    private lateinit var currentSprite: PerspectiveSprite
    private val emitBody: (FloatArray, FloatArray) -> Unit = { clip, uv ->
        batch.quad(currentTexture, clip, uv, currentSprite.red, currentSprite.green, currentSprite.blue, currentSprite.opacity)
    }

    init {
        require(keys in 1..20 && clipEnd in 1.0..projection.maximumProgress)
        require(viewportWidth > 0 && viewportHeight > 0 && laneInset >= 0.0 && laneInset < 0.5)
        require(textures.isNotEmpty() && textures.all { it > 0 } && maxBodyTiles > 0)
        require(pixelsPerSkinPixel.isFinite() && pixelsPerSkinPixel > 0.0)
    }

    fun submit(commands: PerspectiveCommands, index: Int, chartTimeMs: Double, eventTimeMs: Double, visibility: PerspectiveVisibility): Boolean {
        val component = when (commands.component(index)) {
            PerspectiveComponent.TAP -> SkinComponent.TAP
            PerspectiveComponent.HOLD_HEAD -> SkinComponent.HOLD_HEAD
            PerspectiveComponent.HOLD_TAIL -> SkinComponent.HOLD_TAIL
            PerspectiveComponent.HOLD_BODY -> SkinComponent.HOLD_BODY
            else -> return false
        }
        val lane = commands.lane(index)
        require(lane in 0 until keys && chartTimeMs.isFinite() && eventTimeMs.isFinite())
        val held = commands.isHeld(index)
        val state = when {
            commands.isBroken(index) -> PerspectiveSpriteState.BROKEN
            held -> PerspectiveSpriteState.HOLDING
            else -> PerspectiveSpriteState.DEFAULT
        }
        val sprite = skin.sprite(component, lane, state)
        check(component != SkinComponent.HOLD_BODY || sprite.sizing == SkinSizingPolicy.PLANE) {
            "Hold body must use plane sizing"
        }
        val frame = sprite.frame(chartTimeMs, eventTimeMs, held)
        require(frame.region.pageIndex in textures.indices)
        val laneWidth = (1.0 - laneInset * 2.0) / keys
        val left = (lane + 0.5) / keys - laneWidth * sprite.pivotX
        val right = left + laneWidth
        val widthAtJudge = (right - left) * projection.nearWidth
        val heightAtJudge = widthAtJudge * frame.pixelHeight / frame.pixelWidth
        val thicknessAtJudge =
            if (sprite.sizing == SkinSizingPolicy.PLANE && component != SkinComponent.HOLD_BODY) {
                projection.capSpanAtJudge(
                    heightAtJudge, projection.nearWidth / keys * PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION,
                    sprite.pivotY.toDouble(), viewportHeight,
                )
            } else 0.0
        val anchor = commands.startProgress(index)
        val capScale = if (thicknessAtJudge > 0.0) {
            projection.width(anchor.coerceIn(0.0, clipEnd)) / projection.nearWidth
        } else 0.0
        val capTop = if (thicknessAtJudge > 0.0) {
            projection.capTopAtJudge(thicknessAtJudge, sprite.pivotY.toDouble()) * capScale
        } else 0.0
        val capBottom = if (thicknessAtJudge > 0.0) {
            projection.capBottomAtJudge(thicknessAtJudge, sprite.pivotY.toDouble()) * capScale
        } else 0.0
        val capStart = if (thicknessAtJudge > 0.0) projection.capProgressAtOffset(anchor, -capTop, clipEnd) else anchor
        val capEnd = if (thicknessAtJudge > 0.0) projection.capProgressAtOffset(anchor, capBottom, clipEnd) else anchor
        val denominator = (1.0 - anchor) + projection.farRatio * anchor
        if (sprite.sizing != SkinSizingPolicy.PLANE) {
            require(denominator.isFinite())
            if (denominator <= 0.0) return true
        }
        val screenWidth = when (sprite.sizing) {
            SkinSizingPolicy.PLANE -> 0.0
            SkinSizingPolicy.BILLBOARD -> laneWidth * projection.farWidth / denominator
            SkinSizingPolicy.SCREEN -> frame.pixelWidth * pixelsPerSkinPixel
        }
        currentTexture = textures[frame.region.pageIndex]
        currentSprite = sprite
        batch.setBlend(sprite.blend)
        batch.setVisibility(visibility)
        batch.setScreenLinearV(true)
        fun drawPart(from: Double, to: Double, region: vn.kozu.game.mania.skin.SkinUvRect) {
            val u0 = region.left.toDouble()
            val u1 = region.right.toDouble()
            val v0 = (if (sprite.flipY) region.bottom else region.top).toDouble()
            val v1 = (if (sprite.flipY) region.top else region.bottom).toDouble()
            if (component == SkinComponent.HOLD_BODY) {
                if (quad.planeQuad(
                    from, to, anchor, commands.endProgress(index), 0.0, clipEnd,
                    u0, u1, v0, v1, viewportWidth, viewportHeight, positions, uvs, true,
                )) emitBody(positions, uvs)
            } else if (sprite.sizing == SkinSizingPolicy.PLANE) {
                if (quad.planeQuad(
                    from, to, capStart, capEnd, 0.0, clipEnd,
                    u0, u1, v0, v1,
                    viewportWidth, viewportHeight, positions, uvs, true, screenLinearV = true,
                )) emitBody(positions, uvs)
            } else {
                val centerX = projection.centerX + ((lane + 0.5) / keys - 0.5) * projection.farWidth / denominator
                val centerY = projection.farY + (projection.judgeY - projection.farY) * projection.farRatio * anchor / denominator
                val height = screenWidth * frame.pixelHeight / frame.pixelWidth
                val x0 = centerX - screenWidth * sprite.pivotX + (from - left) / laneWidth * screenWidth
                val x1 = centerX - screenWidth * sprite.pivotX + (to - left) / laneWidth * screenWidth
                val y0 = centerY - height * sprite.pivotY
                val y1 = y0 + height
                require(x0.isFinite() && x1.isFinite() && y0.isFinite() && y1.isFinite())
                for (vertex in 0..3) {
                    positions[vertex * 4] = (2.0 * (if (vertex == 1 || vertex == 2) x1 else x0) / viewportWidth - 1.0).toFloat()
                    positions[vertex * 4 + 1] = (1.0 - 2.0 * (if (vertex >= 2) y1 else y0) / viewportHeight).toFloat()
                    positions[vertex * 4 + 2] = 0f
                    positions[vertex * 4 + 3] = 1f
                    uvs[vertex * 2] = if (vertex == 1 || vertex == 2) region.right else region.left
                    uvs[vertex * 2 + 1] = (if (vertex >= 2) v1 else v0).toFloat()
                }
                emitBody(positions, uvs)
            }
        }
        val slice = sprite.slice
        val regions = frame.slices
        if (slice == null || regions == null) {
            drawPart(left, right, frame.region.uv)
        } else {
            val pixelWidth = frame.pixelWidth * pixelsPerSkinPixel /
                if (sprite.sizing == SkinSizingPolicy.PLANE) projection.nearWidth else screenWidth / laneWidth
            PerspectiveRibbon.slices(
                left, right, pixelWidth * slice.left, pixelWidth * (1f - slice.right),
                slice.left.toDouble(), slice.right.toDouble(),
            ) { from, to, u0, u1 ->
                val part = when {
                    slice.left > 0f && u1 == slice.left.toDouble() -> 0
                    slice.right < 1f && u0 == slice.right.toDouble() -> 2
                    else -> 1
                }
                drawPart(from, to, regions[part])
            }
        }
        return true
    }
}
