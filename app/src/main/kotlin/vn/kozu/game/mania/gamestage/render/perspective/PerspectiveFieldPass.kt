package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.skin.ManiaSkin
import vn.kozu.game.mania.skin.SkinComponent
import vn.kozu.game.mania.skin.SkinSizingPolicy

internal class PerspectiveFieldPass(
    private val projection: PerspectiveProjection,
    private val keys: Int,
    private val clipEnd: Double,
    internal val viewportWidth: Int,
    internal val viewportHeight: Int,
    private val lineWidthPx: Double,
    private val lineHeightPx: Double,
    private val skin: PerspectiveSkinTable,
    textureIds: IntArray,
    private val batch: GlesSpriteBatch,
    private val pixelsPerSkinPixel: Double = 1.0,
    private val receptorLaneInset: Double = 0.08,
) {
    private val textures = textureIds.copyOf()
    private val quad = PerspectiveQuadGeometry(projection)
    private val positions = FloatArray(16)
    private val uvs = FloatArray(8)
    private val noMask = PerspectiveVisibility.create(
        vn.kozu.game.mania.gamestage.mods.GameMods(), 0, projection.judgeY.toFloat(), viewportHeight.toFloat(), false,
    )
    private val lineThickness: Double

    init {
        require(keys in 1..20 && clipEnd in 1.0..projection.maximumProgress)
        require(viewportWidth > 0 && viewportHeight > 0 && projection.judgeY in 0.0..viewportHeight.toDouble())
        require(lineWidthPx.isFinite() && lineWidthPx > 0.0)
        require(lineHeightPx.isFinite() && lineHeightPx > 0.0 && lineHeightPx <= projection.judgeY - projection.farY)
        require(pixelsPerSkinPixel.isFinite() && pixelsPerSkinPixel > 0.0)
        require(receptorLaneInset.isFinite() && receptorLaneInset >= 0.0 && receptorLaneInset < 0.5)
        require(textures.isNotEmpty() && textures.all { it > 0 })
        lineThickness = 1.0 - projection.progressAtY(projection.judgeY - lineHeightPx)
    }

    fun submit(commands: PerspectiveCommands, index: Int, chartTimeMs: Double): Boolean {
        val component = commands.component(index)
        if (component == PerspectiveComponent.JUDGE_LINE && !ManiaSkin.SHOW_JUDGEMENT_LINE) return true
        val type = when (component) {
            PerspectiveComponent.FIELD -> SkinComponent.FIELD
            PerspectiveComponent.LANE -> SkinComponent.LANE
            PerspectiveComponent.PRESSED_LANE -> SkinComponent.PRESSED_LANE
            PerspectiveComponent.SEPARATOR -> SkinComponent.SEPARATOR
            PerspectiveComponent.BARLINE -> SkinComponent.BARLINE
            PerspectiveComponent.STAGE_BOTTOM -> SkinComponent.STAGE_BOTTOM
            PerspectiveComponent.RECEPTOR -> if (commands.isHeld(index)) SkinComponent.KEY_DOWN else SkinComponent.KEY
            PerspectiveComponent.JUDGE_LINE -> SkinComponent.JUDGE_LINE
            PerspectiveComponent.STAGE_HINT -> SkinComponent.STAGE_HINT
            else -> return false
        }
        require(chartTimeMs.isFinite())
        val lane = commands.lane(index).coerceIn(0, keys - 1)
        val sprite = skin.sprite(type, lane, PerspectiveSpriteState.DEFAULT)
        val opacity =
            if (component == PerspectiveComponent.JUDGE_LINE && sprite.opacity == 0f) 1f
            else sprite.opacity
        if (opacity == 0f) return true
        val planeReceptor = component == PerspectiveComponent.RECEPTOR && sprite.receptorHeightFraction > 0f
        val frame = sprite.frame(chartTimeMs, 0.0, commands.isHeld(index))
        require(frame.region.pageIndex in textures.indices)
        batch.setBlend(sprite.blend)
        batch.setVisibility(noMask)
        batch.setScreenLinearV(false)
        val left: Double
        val right: Double
        when (component) {
            PerspectiveComponent.LANE, PerspectiveComponent.PRESSED_LANE, PerspectiveComponent.RECEPTOR -> {
                val inset = if (planeReceptor) receptorLaneInset else 0.0
                left = (lane + inset) / keys
                right = (lane + 1.0 - inset) / keys
            }
            PerspectiveComponent.SEPARATOR -> {
                val boundary = commands.lane(index).toDouble() / keys
                left = boundary - lineWidthPx / (2.0 * projection.nearWidth)
                right = boundary + lineWidthPx / (2.0 * projection.nearWidth)
            }
            else -> { left = 0.0; right = 1.0 }
        }
        val isLine = component == PerspectiveComponent.BARLINE || component == PerspectiveComponent.JUDGE_LINE ||
            component == PerspectiveComponent.RECEPTOR || component == PerspectiveComponent.STAGE_BOTTOM ||
            component == PerspectiveComponent.STAGE_HINT
        val anchor = if (isLine) commands.startProgress(index) else commands.endProgress(index)
        val start: Double
        val end: Double
        if (planeReceptor) {
            if (anchor !in 0.0..clipEnd) return true
            val anchorY = projection.y(anchor)
            val clipEndY = projection.y(clipEnd)
            val topLimit = if (sprite.pivotY > 0f) (anchorY - projection.farY) / sprite.pivotY else Double.POSITIVE_INFINITY
            val bottomLimit = if (sprite.pivotY < 1f) {
                (minOf(viewportHeight.toDouble(), clipEndY) - anchorY) / (1.0 - sprite.pivotY)
            } else Double.POSITIVE_INFINITY
            val height = minOf(projection.nearWidth / keys * sprite.receptorHeightFraction, topLimit, bottomLimit)
            if (height <= 0.0) return true
            val top = anchorY - height * sprite.pivotY
            val bottom = anchorY + height * (1.0 - sprite.pivotY)
            start = if (top <= projection.farY) 0.0 else projection.progressAtY(top)
            end = if (bottom >= clipEndY) clipEnd else projection.progressAtY(bottom)
        } else {
            start = if (isLine) anchor - lineThickness / 2.0 else commands.startProgress(index)
            end = if (isLine) start + lineThickness else commands.endProgress(index)
        }
        val screenWidth = when (sprite.sizing) {
            SkinSizingPolicy.PLANE -> 0.0
            SkinSizingPolicy.SCREEN -> frame.pixelWidth * pixelsPerSkinPixel
            SkinSizingPolicy.BILLBOARD -> {
                if (anchor !in 0.0..clipEnd) return true
                (right - left) * projection.width(anchor)
            }
        }
        fun drawPart(from: Double, to: Double, region: vn.kozu.game.mania.skin.SkinUvRect) {
            val v0 = if (sprite.flipY) region.bottom else region.top
            val v1 = if (sprite.flipY) region.top else region.bottom
            val drawn = if (sprite.sizing != SkinSizingPolicy.PLANE) {
                if (anchor !in 0.0..clipEnd) return
                val widthAtAnchor = projection.width(anchor)
                val center = projection.centerX + ((left + right) * 0.5 - 0.5) * widthAtAnchor
                val height = screenWidth * frame.pixelHeight / frame.pixelWidth
                val x0 = center - screenWidth * sprite.pivotX + (from - left) / (right - left) * screenWidth
                val x1 = center - screenWidth * sprite.pivotX + (to - left) / (right - left) * screenWidth
                val top = projection.y(anchor) - height * sprite.pivotY
                require(x0.isFinite() && x1.isFinite() && top.isFinite() && height.isFinite())
                for (vertex in 0..3) {
                    val x = if (vertex == 1 || vertex == 2) x1 else x0
                    val y = if (vertex >= 2) top + height else top
                    positions[vertex * 4] = (2.0 * x / viewportWidth - 1.0).toFloat()
                    positions[vertex * 4 + 1] = (1.0 - 2.0 * y / viewportHeight).toFloat()
                    positions[vertex * 4 + 2] = 0f
                    positions[vertex * 4 + 3] = 1f
                    uvs[vertex * 2] = if (vertex == 1 || vertex == 2) region.right else region.left
                    uvs[vertex * 2 + 1] = if (vertex >= 2) v1 else v0
                }
                true
            } else {
                quad.planeQuad(
                    from, to, start, end, 0.0, clipEnd,
                    region.left.toDouble(), region.right.toDouble(), v0.toDouble(), v1.toDouble(),
                    viewportWidth, viewportHeight, positions, uvs, component == PerspectiveComponent.SEPARATOR,
                    if (component == PerspectiveComponent.SEPARATOR) 1.0 else 0.0,
                )
            }
            if (drawn) batch.quad(textures[frame.region.pageIndex], positions, uvs, sprite.red, sprite.green, sprite.blue, opacity)
        }
        val slice = sprite.slice
        val regions = frame.slices
        if (slice == null || regions == null) {
            drawPart(left, right, frame.region.uv)
        } else {
            val pixelWidth = frame.pixelWidth * pixelsPerSkinPixel /
                if (sprite.sizing == SkinSizingPolicy.PLANE) projection.nearWidth else screenWidth / (right - left)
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
