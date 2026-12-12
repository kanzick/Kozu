package vn.kozu.game.mania.gamestage.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.min
import vn.kozu.game.mania.gamestage.scoring.Judgement

class PlayfieldLayout(
    width: Float,
    height: Float,
    val keys: Int,
) {
    val columnWidth: Float =
        if (width > height && keys in LANDSCAPE_EXPANDED_KEY_RANGE) {
            width * LANDSCAPE_FIELD_WIDTH_FRACTION / keys
        } else {
            val maxFieldWidth =
                if (width > height) width * LANDSCAPE_FIELD_WIDTH_FRACTION else width
            min(maxFieldWidth / keys, height * 0.22f)
        }
    val left: Float = (width - columnWidth * keys) / 2f
    val right: Float = left + columnWidth * keys
    val judgeY: Float = height * 0.82f
    val noteHeight: Float = columnWidth * 0.30f

    fun columnAt(x: Float): Int = ((x - left) / columnWidth).toInt().coerceIn(0, keys - 1)

    fun columnX(c: Int): Float = left + c * columnWidth

    val judgmentXlineY: Float
        get() = judgeY

    private companion object {
        const val LANDSCAPE_FIELD_WIDTH_FRACTION = 0.84f
        val LANDSCAPE_EXPANDED_KEY_RANGE = 4..6
    }
}

internal fun judgementKeyBounds(left: Float, width: Float, judgeY: Float, height: Float): Rect {
    val diameter = min(width * 0.88f, (height - judgeY).coerceAtLeast(0f) * 1.8f)
    val centerX = left + width / 2f
    return Rect(
        centerX - diameter / 2f,
        judgeY - diameter / 2f,
        centerX + diameter / 2f,
        judgeY + diameter / 2f,
    )
}

internal fun DrawScope.drawJudgmentXLine(
    left: Float,
    right: Float,
    y: Float,
    color: Color,
    thickness: Float,
) {
    if (right <= left || thickness <= 0f) return
    drawLine(
        color = color,
        start = Offset(left, y),
        end = Offset(right, y),
        strokeWidth = thickness,
        cap = StrokeCap.Round,
    )
}

internal object PlayColors {
    val white = Color(0xFFF2F2F2)
    val blue = Color(0xFF63B3FF)
    val yellow = Color(0xFFFFD54F)
    val broken = Color(0xFF8A8A8A)

    fun noteColor(
        column: Int,
        keys: Int,
        primary: Color,
        tertiary: Color,
    ): Color {
        if (keys % 2 == 1 && column == keys / 2) return tertiary
        return if (minOf(column, keys - 1 - column) % 2 == 0) primary
        else tertiary.copy(alpha = 0.9f)
    }

    fun judgement(j: Judgement): Color =
        when (j) {
            Judgement.PERFECT -> Color(0xFF7FF0FF)
            Judgement.GREAT -> Color(0xFFFFE066)
            Judgement.GOOD -> Color(0xFF7CE08A)
            Judgement.OK -> Color(0xFF6FA8FF)
            Judgement.MEH -> Color(0xFFB0B0B0)
            Judgement.MISS -> Color(0xFFFF5A5A)
        }

    fun rank(rank: String): Color =
        when (rank) {
            "SSH",
            "XH",
            "SH" -> Color(0xFFD8E1ED)
            "SS" -> Color(0xFFFFE066)
            "S" -> Color(0xFFFFC94D)
            "A" -> Color(0xFF7CE08A)
            "B" -> Color(0xFF6FA8FF)
            "C" -> Color(0xFFC792EA)
            else -> Color(0xFFFF7A7A)
        }
}
