package vn.kozu.game.mania.skin

import java.util.Locale

internal class ManiaSkinConfig
private constructor(
    private val values: Map<String, String>,
    private val general: Map<String, String>,
    private val stageKeys: Int,
) {
    fun image(kind: String, column: Int, suffix: String = ""): String? =
        value("$kind${column % stageKeys}$suffix")

    fun value(key: String): String? = values[key.lowercase(Locale.ROOT)]?.takeIf { it.isNotBlank() }

    fun showJudgementLine(): Boolean = value("JudgementLine") != "0"

    val stretchHoldBody: Boolean
        get() = value("NoteBodyStyle")?.toIntOrNull() == 0

    fun columnLineWidth(boundary: Int): Float? =
        value("ColumnLineWidth")
            ?.split(',')
            ?.getOrNull(boundary % (stageKeys + 1))
            ?.trim()
            ?.toFloatOrNull()

    val animationFps: Int
        get() = general["animationframerate"]?.toIntOrNull()?.takeIf { it > 0 } ?: 60

    companion object {
        fun fallbackColumnIndex(column: Int, keys: Int): String {
            val stageKeys = keys
            val inStage = column % stageKeys
            if (stageKeys % 2 == 1 && inStage == stageKeys / 2) return "S"
            val edge = minOf(inStage, stageKeys - 1 - inStage)
            return if (edge % 2 == 0) "1" else "2"
        }

        fun parse(text: String, keys: Int): ManiaSkinConfig {
            val sections = mutableListOf<Map<String, String>>()
            val general = mutableMapOf<String, String>()
            var current: MutableMap<String, String>? = null
            var inGeneral = false
            for (raw in text.removePrefix("\uFEFF").lineSequence()) {
                val line = raw.trim()
                if (line.startsWith("[") && line.endsWith("]")) {
                    if (current != null) sections += current
                    current =
                        if (line.equals("[Mania]", ignoreCase = true)) mutableMapOf() else null
                    inGeneral = line.equals("[General]", ignoreCase = true)
                } else if (
                    (current != null || inGeneral) && !line.startsWith("//") && ':' in line
                ) {
                    val key = line.substringBefore(':').trim().lowercase(Locale.ROOT)
                    if (inGeneral) general[key] = line.substringAfter(':').trim()
                    else current?.set(key, line.substringAfter(':').trim())
                }
            }
            if (current != null) sections += current
            val stageKeys = keys
            return ManiaSkinConfig(
                sections.firstOrNull { it["keys"]?.toIntOrNull() == stageKeys }.orEmpty(),
                general,
                stageKeys,
            )
        }
    }
}
