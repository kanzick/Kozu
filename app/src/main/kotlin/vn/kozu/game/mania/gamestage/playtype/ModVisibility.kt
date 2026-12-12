package vn.kozu.game.mania.gamestage.playtype

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods

internal inline fun DrawScope.drawModNotes(
    mods: GameMods,
    combo: Int,
    judgeY: Float,
    inBreak: Boolean,
    drawNotes: DrawScope.() -> Unit,
) {
    val hidden = GameMod.HD in mods.enabled && !inBreak
    val flashlight = GameMod.FL in mods.enabled
    if (GameMod.HD in mods.enabled && flashlight) return
    if (!hidden && !flashlight) {
        drawNotes()
        return
    }

    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
    try {
        drawNotes()
        val brush =
            if (hidden) {
                val coverage = (160f + combo * 0.5f).coerceAtMost(400f) / 768f * size.height
                val end = judgeY - coverage
                Brush.verticalGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    startY = end - size.height * 0.25f,
                    endY = end,
                )
            } else {
                val center = size.height / 2f
                val half = size.height * 50f / 768f * if (inBreak) 2.5f else 1f
                val fade = half * 0.1f
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    (fade / (2f * (half + fade))) to Color.White,
                    ((fade + 2f * half) / (2f * (half + fade))) to Color.White,
                    1f to Color.Transparent,
                    startY = center - half - fade,
                    endY = center + half + fade,
                )
            }
        drawRect(brush = brush, blendMode = BlendMode.DstIn)
    } finally {
        canvas.restore()
    }
}
