package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.engine.NoteScroll
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.render.RenderSnapshot
import vn.kozu.game.mania.gamestage.render.HitExplosion
import vn.kozu.game.mania.gamestage.render.HitExplosionAnimation
import vn.kozu.game.mania.gamestage.render.HoldLight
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
    snapshot: RenderSnapshot,
    layout: PlayfieldLayout,
    nowMs: Double,
    travelMs: Double,
    primary: Color,
    tertiary: Color,
    onSurface: Color,
    surface: Color,
    judgementLineHeight: Float,
    skin: ManiaSkin?,
    skinDrawingCache: SkinDrawingCache,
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
    for (column in 0 until chart.keys) {
        if (snapshot.isPressed(column)) {
            drawRect(
                primary.copy(alpha = 0.22f),
                Offset(layout.columnX(column), 0f),
                Size(layout.columnWidth, height),
            )
        }
    }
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
        val left = layout.columnX(column)
        val image =
            skin?.columns?.get(column)?.let { if (snapshot.isPressed(column)) it.keyDown else it.key }
        if (image != null) {
            val bounds = judgementKeyBounds(left, layout.columnWidth, layout.judgeY, height)
            val frame = skin.frame(image, nowMs)
            drawSkinKey(skinDrawingCache, frame, skin.keyBounds(frame), bounds)
        }
        if (ManiaSkin.SHOW_JUDGEMENT_LINE) {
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
        for (pass in 0..1) for (column in 0 until chart.keys) {
            val bodyPass = pass == 0
            val x = layout.columnX(column) + pad
            val color = PlayColors.noteColor(column, chart.keys, primary, tertiary)
            val skinColumn = skin?.columns?.get(column)
            var index = snapshot.start(column)
            while (index < snapshot.end(column)) {
                val id = snapshot.noteId(index)
                val note = chart.notes[id]
                val state = snapshot.state(index)
                val noteHeight = if (circularNotes) noteWidth else layout.noteHeight
                val radius =
                    CornerRadius(
                        if (circularNotes) noteWidth / 2f
                        else min(noteWidth * 0.28f, noteHeight * 0.45f),
                    )
                val headDistance = chart.scrollTimeline.distanceBetween(nowMs, note.timeMs.toDouble())

                val headY =
                    NoteScroll.yAt(headDistance, 0.0, travelMs, layout.judgmentXlineY)
                if (!note.isHold) {
                    if (bodyPass) {
                        index++
                        continue
                    }
                    val image = skinColumn?.note?.let { skin.frame(it, nowMs) }
                    val noteTop = if (circularNotes) headY - noteHeight / 2f else headY - noteHeight
                    if (noteTop < height && noteTop + noteHeight > 0f) {
                        drawFlatNote(
                            skinDrawingCache,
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
                    val broken = snapshot.isBroken(index)
                    drawFlatHold(
                        skinDrawingCache.holds, x, noteWidth, headY, tailY,
                        layout.judgmentXlineY, holding, broken, bodyPass,
                        skinColumn?.head?.let { skin.frame(it, nowMs) },
                        skinColumn?.body?.let { skin.frame(it, if (holding) nowMs else 0.0) },
                        skinColumn?.tail?.let { skin.frame(it, nowMs) },
                        skin?.config?.stretchHoldBody == true, color, layout.noteHeight,
                    )
                }
                index++
            }
        }
    }
}

private fun DrawScope.drawFlatNote(
    skinDrawingCache: SkinDrawingCache,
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
        if (circular) drawCircularSkin(skinDrawingCache, image, Rect(x, top, x + width, top + height), alpha)
        else drawSkinRect(skinDrawingCache, image, x, top, x + width, top + height, alpha)
    } else {
        val topLeft = Offset(x, top)
        val noteSize = Size(width, height)
        drawRoundRect(color.copy(alpha = color.alpha * alpha), topLeft, noteSize, radius)
        drawRoundRect(
            Color.White.copy(alpha = 0.32f * alpha),
            topLeft,
            noteSize,
            radius,
            style = Stroke(width = (columnWidth * 0.035f).coerceAtLeast(1f)),
        )
    }
}

private const val NOTE_PADDING = 0.06f

internal fun DrawScope.drawHitExplosions(
    skin: ManiaSkin?,
    effects: List<HitExplosion>,
    timeMs: Double,
    layout: PlayfieldLayout,
    cache: SkinDrawingCache,
) {
    val frames = skin?.hitExplosionFrames().orEmpty()
    if (frames.isEmpty() || effects.isEmpty()) return
    cache.paint.xfermode = cache.additive
    try {
        for (effect in effects) {
            val elapsed = timeMs - effect.startMs
            val alpha = HitExplosionAnimation.alpha(elapsed)
            if (alpha <= 0f) continue
            val frame = frames[HitExplosionAnimation.frameIndex(elapsed, frames.size)]
            drawLightingFrame(cache, frame, effect.column, layout, alpha)
        }
    } finally {
        cache.paint.xfermode = null
    }
}

internal fun DrawScope.drawHoldLights(
    skin: ManiaSkin?,
    effects: List<HoldLight>,
    timeMs: Double,
    layout: PlayfieldLayout,
    cache: SkinDrawingCache,
) {
    val frames = skin?.holdLightFrames().orEmpty()
    if (frames.isEmpty() || effects.isEmpty()) return
    cache.paint.xfermode = cache.additive
    try {
        for (effect in effects) {
            val alpha = effect.alpha(timeMs)
            if (alpha <= 0f) continue
            drawLightingFrame(cache, frames[effect.frameIndex(timeMs, frames.size)], effect.column, layout, alpha)
        }
    } finally {
        cache.paint.xfermode = null
    }
}

private fun DrawScope.drawLightingFrame(
    cache: SkinDrawingCache,
    frame: Bitmap,
    column: Int,
    layout: PlayfieldLayout,
    alpha: Float,
) {
    val width = layout.columnWidth * 2f
    val height = skinHeight(width, frame.width, frame.height)
    val centerX = layout.columnX(column) + layout.columnWidth / 2f
    drawSkinRect(
        cache, frame, centerX - width / 2f, layout.judgeY - height / 2f,
        centerX + width / 2f, layout.judgeY + height / 2f, alpha,
    )
}