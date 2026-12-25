package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.ui.PlayColors
import vn.kozu.game.mania.gamestage.ui.PlayfieldLayout
import vn.kozu.game.mania.gamestage.ui.drawJudgmentXLine
import vn.kozu.game.mania.skin.ManiaSkin

object Landscape3DPerspective :
    PlayType(
        storageKey = "LANDSCAPE_3D_PERSPECTIVE",
        isLandscape = true,
    )

internal fun DrawScope.drawPerspectivePlayfield(
    chart: ManiaChart,
    engine: JudgementEngine,
    layout: PlayfieldLayout,
    nowMs: Double,
    travelMs: Double,
    firstVisible: IntArray,
    primary: Color,
    tertiary: Color,
    onSurface: Color,
    surface: Color,
    judgementLineHeight: Float,
    skin: ManiaSkin?,
    mods: GameMods = GameMods(),
    combo: Int = 0,
) {
    val projection = LandscapeProjection(layout, size.width)
    val height = size.height
    val bottomProgress = projection.progressAtY(height)
    val keyY = projection.keyYRange(height)

    val field =
        Path().apply {
            moveTo(projection.boundaryAt(0, 0f), projection.topY)
            lineTo(projection.boundaryAt(chart.keys, 0f), projection.topY)
            lineTo(projection.boundaryAt(chart.keys, bottomProgress), height)
            lineTo(projection.boundaryAt(0, bottomProgress), height)
            close()
        }
    drawPath(field, surface.copy(alpha = 0.78f))

    for (boundary in 0..chart.keys) {
        val thickness = 2f
        val top = Offset(projection.boundaryAt(boundary, 0f), projection.topY)
        val judgment = Offset(projection.boundaryAt(boundary, 1f), layout.judgeY)
        drawLine(onSurface.copy(alpha = 0.16f), top, judgment, thickness)
        val bottomBoundary = projection.boundaryAt(boundary, bottomProgress)
        drawLine(onSurface.copy(alpha = 0.16f), judgment, Offset(bottomBoundary, height), thickness)
    }

    if (height > 0f) {
        val end = chart.scrollTimeline.timeAtDistance(nowMs, travelMs)
        var index = chart.barlineAtOrAfter(nowMs)
        while (index < chart.barlineCount && chart.barlineTime(index) <= end) {
            val time = chart.barlineTime(index)
            val distance = chart.scrollTimeline.distanceBetween(nowMs, time)
            val progress = projection.acceleratedProgressAt(distance, 0.0, travelMs)
            val y = projection.yAt(progress)
            drawLine(
                onSurface.copy(alpha = 0.2f),
                Offset(projection.boundaryAt(0, progress), y),
                Offset(projection.boundaryAt(chart.keys, progress), y),
            )
            val nextTime = chart.scrollTimeline.timeAtDistance(time, travelMs / height)
            index = maxOf(index + 1, chart.barlineAtOrAfter(nextTime))
        }
    }

    for (column in 0 until chart.keys) {
        if (engine.keyDown[column]) {
            val topProgress = 0.75f
            val activeLane =
                Path().apply {
                    moveTo(projection.boundaryAt(column, topProgress), projection.yAt(topProgress))
                    lineTo(
                        projection.boundaryAt(column + 1, topProgress),
                        projection.yAt(topProgress),
                    )
                    lineTo(projection.boundaryAt(column + 1, 1f), layout.judgeY)
                    lineTo(projection.boundaryAt(column, 1f), layout.judgeY)
                    close()
                }
            drawPath(activeLane, primary.copy(alpha = 0.22f))
        }
        val left = projection.boundaryAt(column, 1f)
        val right = projection.boundaryAt(column + 1, 1f)
        val image =
            skin?.columns?.get(column)?.let { if (engine.keyDown[column]) it.keyDown else it.key }
        if (image != null) {
            val frame = skin.frame(image, nowMs)
            drawPerspectiveSkin(
                frame,
                projection,
                column,
                keyY.start,
                keyY.endInclusive,
                NOTE_INSET,
                sourceBounds = skin.keyBounds(frame),
            )
        } else {
            drawJudgmentXLine(left, right, layout.judgeY, onSurface, judgementLineHeight)
        }
    }

    drawModNotes(
        mods,
        combo,
        layout.judgeY,
        chart.breaks.any { nowMs >= it.startMs && nowMs <= it.endMs },
    ) {
        for (column in 0 until chart.keys) {
            val ids = chart.columns[column]
            val color = PlayColors.noteColor(column, chart.keys, primary, tertiary)
            val skinColumn = skin?.columns?.get(column)
            var index = firstVisible[column]
            while (index < ids.size) {
                val id = ids[index]
                val note = chart.notes[id]
                val state = engine.state[id]
                if (state == JudgementEngine.STATE_DONE) {
                    if (index == firstVisible[column]) firstVisible[column]++
                    index++
                    continue
                }
                val headDistance = chart.scrollTimeline.distanceBetween(nowMs, note.timeMs.toDouble())
                if (headDistance > travelMs) break

                val headProgress =
                    projection.acceleratedProgressAt(headDistance, 0.0, travelMs)
                if (headProgress < 0f) {
                    index++
                    continue
                }
                val headY = projection.yAt(headProgress)
                val headHeight = projection.noteHeight(headProgress)
                val tailProgress =
                    projection.acceleratedProgressAt(
                        chart.scrollTimeline.distanceBetween(nowMs, note.endTimeMs.toDouble()),
                        0.0,
                        travelMs,
                    )
                val tailY = projection.yAt(tailProgress)
                if (!note.isHold) {
                    val image = skinColumn?.note?.let { skin.frame(it, nowMs) }
                    val imageHeight = headHeight
                    if (headY - imageHeight < height && headY > projection.topY) {
                        drawPerspectiveNote(image, projection, column, headProgress, color)
                    }
                } else {
                    val holding = state == JudgementEngine.STATE_HOLDING
                    val drawHeadProgress = if (holding) 1f else headProgress
                    val headDrawY = projection.yAt(drawHeadProgress)
                    val bodyColor = if (engine.broken[id]) PlayColors.broken else color
                    val image = skinColumn?.note?.let { skin.frame(it, nowMs) }
                    val appearance = image?.let { skin.noteAppearance(it) }
                    val leftFraction =
                        if (image != null && appearance != null)
                            appearance.bounds.left.toFloat() / image.width
                        else 0f
                    val rightFraction =
                        if (image != null && appearance != null)
                            appearance.bounds.right.toFloat() / image.width
                        else 1f
                    val visibleCenter =
                        if (image != null && appearance != null) {
                            (appearance.bounds.top.toFloat() + appearance.bounds.bottom) /
                                (2f * image.height)
                        } else 0.5f
                    val headCenter =
                        projection.noteCenterY(drawHeadProgress, visibleCenter, image != null)
                    val tailCenter =
                        projection.noteCenterY(tailProgress, visibleCenter, image != null)
                    val headOffset = min(HOLD_BODY_OFFSET_PX, headDrawY - headCenter)
                    val tailOffset = max(HOLD_BODY_OFFSET_PX, tailY - tailCenter)
                    val bodyRange =
                        perspectiveHoldBodyRange(
                            headDrawY,
                            tailY,
                            projection.topY,
                            height,
                            headOffset,
                            tailOffset,
                        )
                    if (bodyRange.endInclusive > bodyRange.start) {
                        drawPerspectiveHoldBody(
                            projection,
                            column,
                            bodyRange.start,
                            bodyRange.endInclusive,
                            (appearance?.color ?: bodyColor).copy(
                                alpha = if (engine.broken[id]) 0.5f else 1f,
                            ),
                            leftFraction,
                            rightFraction,
                        )
                    }

                    val alpha = if (engine.broken[id]) 0.5f else 1f
                    drawPerspectiveNote(image, projection, column, tailProgress, bodyColor, alpha)
                    drawPerspectiveNote(
                        image,
                        projection,
                        column,
                        drawHeadProgress,
                        bodyColor,
                        alpha,
                    )
                }
                index++
            }
        }
    }
}

internal fun perspectiveHoldBodyRange(
    headY: Float,
    tailY: Float,
    topY: Float,
    height: Float,
    headOffset: Float,
    tailOffset: Float,
): ClosedFloatingPointRange<Float> =
    max(topY, min(headY, tailY) - tailOffset)..min(height, max(headY, tailY) - headOffset)

private fun DrawScope.drawPerspectiveHoldBody(
    projection: LandscapeProjection,
    column: Int,
    top: Float,
    bottom: Float,
    color: Color,
    leftFraction: Float,
    rightFraction: Float,
) {
    if (bottom <= top) return
    val topProgress = projection.progressAtY(top)
    val bottomProgress = projection.progressAtY(bottom)
    fun edges(progress: Float): Pair<Float, Float> {
        val left = projection.boundaryAt(column, progress)
        val right = projection.boundaryAt(column + 1, progress)
        val inset = (right - left) * NOTE_INSET
        val noteLeft = left + inset
        val noteWidth = right - left - 2f * inset
        return (noteLeft + noteWidth * leftFraction) to (noteLeft + noteWidth * rightFraction)
    }
    val (topLeft, topRight) = edges(topProgress)
    val (bottomLeft, bottomRight) = edges(bottomProgress)
    val body =
        Path().apply {
            moveTo(topLeft, top)
            lineTo(topRight, top)
            lineTo(bottomRight, bottom)
            lineTo(bottomLeft, bottom)
            close()
        }
    drawPath(body, color)
}

private fun DrawScope.drawPerspectiveNote(
    image: Bitmap?,
    projection: LandscapeProjection,
    column: Int,
    progress: Float,
    color: Color,
    alpha: Float = 1f,
) {
    if (progress < 0f) return
    val y = projection.yAt(progress)
    if (image != null) {
        clipRect(top = projection.topY) {
            drawPerspectiveSkin(
                image,
                projection,
                column,
                max(projection.topY, y - projection.noteHeight(progress)),
                y,
                NOTE_INSET,
                alpha,
            )
        }
    } else {
        val noteShape = projection.notePath(column, progress)
        drawPath(noteShape, color)
        drawPath(
            noteShape,
            Color.White.copy(alpha = 0.2f),
            style = Stroke(width = (projection.noteWidth(progress) * 0.025f).coerceAtLeast(1f)),
        )
    }
}

internal class LandscapeProjection(
    private val layout: PlayfieldLayout,
    screenWidth: Float,
) {
    private val fieldWidth = layout.right - layout.left
    private val centerX = (layout.left + layout.right) / 2f
    private val originalBaseWidth = min(fieldWidth, 2f * layout.judgeY / TAN_SIDE_ANGLE)
    val baseWidth = screenWidth * BASE_WIDTH_FRACTION
    val baseLeft = centerX - baseWidth / 2f
    val baseColumnWidth = baseWidth / layout.keys
    private val fullTriangleHeight = originalBaseWidth * TAN_SIDE_ANGLE / 2f
    private val apexY = layout.judgeY - fullTriangleHeight
    val topY = apexY + fullTriangleHeight * TIP_CUT_FRACTION

    fun scale(progress: Float): Float {
        val depth = projectedDepth(progress)
        val widthAtProgress =
            originalBaseWidth * TIP_CUT_FRACTION +
                (baseWidth - originalBaseWidth * TIP_CUT_FRACTION) * depth
        return widthAtProgress / fieldWidth
    }

    fun yAt(progress: Float): Float = topY + (layout.judgeY - topY) * projectedDepth(progress)

    fun progressAtY(y: Float): Float {
        val depth = ((y - topY) / (layout.judgeY - topY)).coerceAtLeast(0f)
        val acceleration = PERSPECTIVE_ACCELERATION
        return ((sqrt(1.0 + 4.0 * acceleration * (1.0 + acceleration) * depth) - 1.0) /
                (2.0 * acceleration))
            .toFloat()
    }

    private fun projectedDepth(progress: Float): Float {
        val visibleProgress = progress.coerceAtLeast(0f)
        val acceleration = PERSPECTIVE_ACCELERATION
        return (visibleProgress + acceleration * visibleProgress * visibleProgress) /
            (1f + acceleration)
    }

    fun acceleratedProgressAt(
        eventTimeMs: Double,
        nowMs: Double,
        travelMs: Double,
    ): Float {
        val timeProgress = progressAt(eventTimeMs, nowMs, travelMs)
        if (timeProgress <= 0f) return timeProgress
        return timeProgress * timeProgress
    }

    fun boundaryAt(
        boundary: Int,
        progress: Float,
    ): Float {
        val x = layout.left + boundary * layout.columnWidth
        return centerX + (x - centerX) * scale(progress)
    }

    fun columnCenterAt(
        column: Int,
        progress: Float,
    ): Float {
        val x = layout.columnX(column) + layout.columnWidth / 2f
        return centerX + (x - centerX) * scale(progress)
    }

    fun noteWidth(progress: Float): Float =
        layout.columnWidth * noteScale(progress) * (1f - NOTE_PADDING * 2f)

    fun noteHeight(progress: Float): Float = layout.noteHeight * scale(progress) / scale(1f)

    fun noteCenterY(progress: Float, sourceY: Float, textured: Boolean): Float {
        val bottom = yAt(progress)
        val top = max(topY, bottom - noteHeight(progress))
        if (!textured || bottom <= top) return (top + bottom) / 2f
        val topWidth = scale(progressAtY(top))
        val bottomWidth = scale(progressAtY(bottom))
        val projectedY = sourceY * topWidth / (bottomWidth * (1f - sourceY) + topWidth * sourceY)
        return top + (bottom - top) * projectedY
    }

    fun keyYRange(screenHeight: Float): ClosedFloatingPointRange<Float> {
        val halfHeight =
            minOf(noteHeight(1f) / 2f, layout.judgeY - topY, screenHeight - layout.judgeY)
                .coerceAtLeast(0f)
        return (layout.judgeY - halfHeight)..(layout.judgeY + halfHeight)
    }

    private fun noteScale(progress: Float): Float = scale(progress)

    fun notePath(
        column: Int,
        bottomProgress: Float,
        heightFraction: Float = 1f,
    ): Path {
        val bottomY = yAt(bottomProgress)
        val noteTopY = max(topY, bottomY - noteHeight(bottomProgress) * heightFraction)
        return notePathBetween(column, noteTopY, bottomY)
    }

    fun notePathBetween(
        column: Int,
        topY: Float,
        bottomY: Float,
        insetFraction: Float = NOTE_PADDING,
    ): Path {
        val topProgress = progressAtY(topY)
        val bottomProgress = progressAtY(bottomY)
        val topLeft = boundaryAt(column, topProgress)
        val topRight = boundaryAt(column + 1, topProgress)
        val bottomLeft = boundaryAt(column, bottomProgress)
        val bottomRight = boundaryAt(column + 1, bottomProgress)
        val topInset = (topRight - topLeft) * insetFraction
        val bottomInset = (bottomRight - bottomLeft) * insetFraction
        return Path().apply {
            moveTo(topLeft + topInset, yAt(topProgress))
            lineTo(topRight - topInset, yAt(topProgress))
            lineTo(bottomRight - bottomInset, yAt(bottomProgress))
            lineTo(bottomLeft + bottomInset, yAt(bottomProgress))
            close()
        }
    }

    private companion object {
        const val TAN_SIDE_ANGLE = 1.7320508f
        const val TIP_CUT_FRACTION = 0.125f
        const val NOTE_PADDING = 0.08f
        const val BASE_WIDTH_FRACTION = 0.84f
        const val PERSPECTIVE_ACCELERATION = 1.3f
    }
}

private fun progressAt(
    eventTimeMs: Double,
    nowMs: Double,
    travelMs: Double,
): Float = (1.0 - (eventTimeMs - nowMs) / travelMs).toFloat()

private const val NOTE_INSET = 0.08f
private const val HOLD_BODY_OFFSET_PX = 0.2f
