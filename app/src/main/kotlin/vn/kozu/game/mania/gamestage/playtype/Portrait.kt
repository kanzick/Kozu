package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.max
import kotlin.math.min
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.engine.NoteScroll
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.ui.PlayColors
import vn.kozu.game.mania.gamestage.ui.PlayfieldLayout
import vn.kozu.game.mania.gamestage.ui.drawJudgmentXLine
import vn.kozu.game.mania.gamestage.ui.judgementKeyBounds
import vn.kozu.game.mania.skin.ManiaSkin

object Portrait :
    PlayType(
        storageKey = "PORTRAIT",
        isLandscape = false,
    )

internal fun DrawScope.drawPortraitPlayfield(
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
    circularNotes: Boolean = true,
    mods: GameMods = GameMods(),
    combo: Int = 0,
) {
    val height = size.height
    drawRoundRect(
        color = surface.copy(alpha = 0.78f),
        topLeft = Offset(layout.left, 0f),
        size = Size(layout.right - layout.left, height),
        cornerRadius = CornerRadius(layout.columnWidth * 0.12f),
    )
    for (boundary in 0..chart.keys) {
        val x = layout.left + boundary * layout.columnWidth
        drawRect(onSurface.copy(alpha = 0.3f), Offset(x - 1f, 0f), Size(2f, height))
    }

    if (layout.judgmentXlineY > 0f) {
        val end = chart.scrollTimeline.timeAtDistance(nowMs, travelMs)
        var index = chart.barlineAtOrAfter(nowMs)
        while (index < chart.barlineCount && chart.barlineTime(index) <= end) {
            val time = chart.barlineTime(index)
            val distance = chart.scrollTimeline.distanceBetween(nowMs, time)
            val y = NoteScroll.yAt(distance, 0.0, travelMs, layout.judgmentXlineY)
            drawLine(onSurface.copy(alpha = 0.2f), Offset(layout.left, y), Offset(layout.right, y))
            val nextTime = chart.scrollTimeline.timeAtDistance(time, travelMs / layout.judgmentXlineY)
            index = maxOf(index + 1, chart.barlineAtOrAfter(nextTime))
        }
    }

    for (column in 0 until chart.keys) {
        if (engine.keyDown[column]) {
            drawRect(
                primary.copy(alpha = 0.22f),
                Offset(layout.columnX(column), layout.judgeY - height * 0.2f),
                Size(layout.columnWidth, height * 0.2f),
            )
        }
        val left = layout.columnX(column)
        val image =
            skin?.columns?.get(column)?.let { if (engine.keyDown[column]) it.keyDown else it.key }
        if (image != null) {
            val bounds = judgementKeyBounds(left, layout.columnWidth, layout.judgeY, height)
            val frame = skin.frame(image, nowMs)
            drawSkinKey(frame, skin.keyBounds(frame), bounds)
        } else {
            drawJudgmentXLine(
                left,
                left + layout.columnWidth,
                layout.judgeY,
                onSurface,
                judgementLineHeight,
            )
        }
    }

    drawModNotes(
        mods,
        combo,
        layout.judgeY,
        chart.breaks.any { nowMs >= it.startMs && nowMs <= it.endMs },
    ) {
        val pad = layout.columnWidth * NOTE_PADDING
        val noteWidth = layout.columnWidth - pad * 2
        for (column in 0 until chart.keys) {
            val ids = chart.columns[column]
            val x = layout.columnX(column) + pad
            val color = PlayColors.noteColor(column, chart.keys, primary, tertiary)
            val skinColumn = skin?.columns?.get(column)
            var index = firstVisible[column]
            while (index < ids.size) {
                val id = ids[index]
                val note = chart.notes[id]
                val state = engine.state[id]
                val noteHeight = if (circularNotes) noteWidth else layout.noteHeight
                val radius =
                    CornerRadius(
                        if (circularNotes) noteWidth / 2f
                        else min(noteWidth * 0.28f, noteHeight * 0.45f),
                    )
                if (state == JudgementEngine.STATE_DONE) {
                    if (index == firstVisible[column]) firstVisible[column]++
                    index++
                    continue
                }
                val headDistance = chart.scrollTimeline.distanceBetween(nowMs, note.timeMs.toDouble())
                if (headDistance > travelMs + 50) break

                val headY =
                    NoteScroll.yAt(headDistance, 0.0, travelMs, layout.judgmentXlineY)
                if (!note.isHold) {
                    val image = skinColumn?.note?.let { skin.frame(it, nowMs) }
                    val noteTop = if (circularNotes) headY - noteHeight / 2f else headY - noteHeight
                    if (noteTop < height && noteTop + noteHeight > 0f) {
                        drawFlatNote(
                            image,
                            x,
                            noteTop,
                            noteWidth,
                            noteHeight,
                            radius,
                            circularNotes,
                            color,
                            layout.columnWidth,
                        )
                    }
                } else {
                    val holding = state == JudgementEngine.STATE_HOLDING
                    val tailY =
                        NoteScroll.yAt(
                            chart.scrollTimeline.distanceBetween(nowMs, note.endTimeMs.toDouble()),
                            0.0,
                            travelMs,
                            layout.judgmentXlineY,
                        )
                    val headDrawY = if (holding) min(headY, layout.judgmentXlineY) else headY
                    val bodyColor = if (engine.broken[id]) PlayColors.broken else color
                    val image = skinColumn?.note?.let { skin.frame(it, nowMs) }
                    val appearance = image?.let { skin.noteAppearance(it) }
                    val fill = appearance?.color ?: bodyColor
                    val bodyLeft =
                        if (image != null && appearance != null)
                            x + appearance.bounds.left.toFloat() / image.width * noteWidth
                        else x
                    val bodyRight =
                        if (image != null && appearance != null)
                            x + appearance.bounds.right.toFloat() / image.width * noteWidth
                        else x + noteWidth
                    val top = tailY
                    val defaultTop = max(top, 0f)
                    val defaultBottom = min(headDrawY, height)
                    if (defaultBottom > defaultTop) {
                        drawRect(
                            color = fill.copy(alpha = if (engine.broken[id]) 0.5f else 1f),
                            topLeft = Offset(bodyLeft, defaultTop),
                            size = Size(bodyRight - bodyLeft, defaultBottom - defaultTop),
                        )
                    }
                    val alpha = if (engine.broken[id]) 0.5f else 1f
                    val tailTop = if (circularNotes) tailY - noteHeight / 2f else tailY - noteHeight
                    val headTop =
                        if (circularNotes) headDrawY - noteHeight / 2f else headDrawY - noteHeight
                    drawFlatNote(
                        image,
                        x,
                        tailTop,
                        noteWidth,
                        noteHeight,
                        radius,
                        circularNotes,
                        bodyColor,
                        layout.columnWidth,
                        alpha,
                    )
                    drawFlatNote(
                        image,
                        x,
                        headTop,
                        noteWidth,
                        noteHeight,
                        radius,
                        circularNotes,
                        bodyColor,
                        layout.columnWidth,
                        alpha,
                    )
                }
                index++
            }
        }
    }
}

private fun DrawScope.drawFlatNote(
    image: Bitmap?,
    x: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: CornerRadius,
    circular: Boolean,
    color: Color,
    columnWidth: Float,
    alpha: Float = 1f,
) {
    if (image != null) {
        if (circular) drawCircularSkin(image, Rect(x, top, x + width, top + height), alpha)
        else drawSkinRect(image, x, top, x + width, top + height, alpha)
    } else {
        val topLeft = Offset(x, top)
        val noteSize = Size(width, height)
        drawRoundRect(color, topLeft, noteSize, radius)
        drawRoundRect(
            Color.White.copy(alpha = 0.32f),
            topLeft,
            noteSize,
            radius,
            style = Stroke(width = (columnWidth * 0.035f).coerceAtLeast(1f)),
        )
    }
}

private const val NOTE_PADDING = 0.06f
