package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods

@ConsistentCopyVisibility
internal data class PerspectiveVisibility private constructor(
    val mode: Int,
    val start: Float,
    val innerStart: Float,
    val innerEnd: Float,
    val end: Float,
    val viewportHeight: Float,
) {
    fun alphaAt(topY: Float): Float {
        require(topY.isFinite())
        return when (mode) {
            HIDDEN -> (1f - (topY - start) / (end - start)).coerceIn(0f, 1f)
            FLASHLIGHT -> minOf(
                ((topY - start) / (innerStart - start)).coerceIn(0f, 1f),
                ((end - topY) / (end - innerEnd)).coerceIn(0f, 1f),
            )
            else -> 1f
        }
    }

    companion object {
        const val NONE = 0
        const val HIDDEN = 1
        const val FLASHLIGHT = 2

        fun create(mods: GameMods, combo: Int, judgeY: Float, height: Float, inBreak: Boolean): PerspectiveVisibility {
            require(combo >= 0 && height.isFinite() && height >= 1f && judgeY.isFinite() && judgeY in 0f..height)
            if (GameMod.HD in mods.enabled && !inBreak) {
                val coverage = (160f + combo.toFloat() * 0.5f).coerceAtMost(400f) / 768f * height
                val end = judgeY - coverage
                return PerspectiveVisibility(HIDDEN, end - height * 0.25f, 0f, 0f, end, height)
            }
            if (GameMod.FL in mods.enabled) {
                val center = height / 2f
                val half = height * 50f / 768f * if (inBreak) 2.5f else 1f
                val fade = half * 0.1f
                return PerspectiveVisibility(FLASHLIGHT, center - half - fade, center - half, center + half, center + half + fade, height)
            }
            return PerspectiveVisibility(NONE, 0f, 0f, 0f, 0f, height)
        }
    }
}
