package vn.kozu.game.mania.gamestage.chart

import java.security.MessageDigest
import kotlin.math.round

class ChartParseException(
    message: String,
) : Exception(message)

object ManiaChartParser {
    const val MAX_KEYS = 20

    private data class SourceLine(val number: Int, val text: String)

    fun parse(text: String): ManiaChart {
        val general = HashMap<String, String>()
        val difficulty = HashMap<String, String>()
        val timingLines = ArrayList<SourceLine>()
        val objectLines = ArrayList<SourceLine>()
        val eventLines = ArrayList<SourceLine>()

        var section: String? = null
        for ((index, raw) in text.removePrefix("\uFEFF").lineSequence().withIndex()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("//")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length - 1)
                continue
            }
            when (section) {
                "General" -> putKeyValue(general, line)
                "Difficulty" -> putKeyValue(difficulty, line)
                "TimingPoints" -> timingLines += SourceLine(index + 1, line)
                "HitObjects" -> objectLines += SourceLine(index + 1, line)
                "Events" -> eventLines += SourceLine(index + 1, line)
            }
        }

        val mode = general["Mode"]?.let { finiteNumber(it, "Mode") } ?: 0.0
        if (mode != 3.0) throw ChartParseException("This is not a Mania beatmaps (Mode=$mode)")
        val roundedKeys =
            round(difficulty["CircleSize"]?.let { finiteNumber(it, "CircleSize") } ?: 4.0)
        if (roundedKeys < 1 || roundedKeys > MAX_KEYS) {
            throw ChartParseException("Unsupported Mania key count: $roundedKeys")
        }
        val keys = roundedKeys.toInt()
        val od =
            (difficulty["OverallDifficulty"]?.let { finiteNumber(it, "OverallDifficulty") } ?: 5.0)
                .coerceIn(0.0, 10.0)
        val hp =
            (difficulty["HPDrainRate"]?.let { finiteNumber(it, "HPDrainRate") } ?: 5.0).coerceIn(
                0.0,
                10.0,
            )
        val defaultSet =
            when (general["SampleSet"]?.trim()?.lowercase()) {
                "soft" -> 2
                "drum" -> 3
                else -> 1
            }

        val timings = parseTimings(timingLines, defaultSet)
        val notes = parseObjects(objectLines, keys, timings, defaultSet)
        if (notes.isEmpty()) throw ChartParseException("This beatmaps contains no notes")
        val firstBpmPoint = timings.firstOrNull { it.uninherited && it.beatLength > 0 }
        return ManiaChart(
            keys = keys,
            overallDifficulty = od,
            hpDrain = hp,
            audioFilename = general["AudioFilename"].orEmpty(),
            audioLeadInMs = general["AudioLeadIn"]?.let { intTime(it, "AudioLeadIn") } ?: 0,
            bpm = firstBpmPoint?.let { 60000.0 / it.beatLength } ?: 0.0,
            notes = notes,
            breaks = parseBreaks(eventLines),
            timingPoints = timings,
            fingerprint = fingerprint(text),
        )
    }

    fun fingerprint(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        return buildString(digest.size * 2) {
            for (byte in digest) {
                val value = byte.toInt() and 0xff
                append(hex[value ushr 4])
                append(hex[value and 0x0f])
            }
        }
    }

    private fun parseBreaks(lines: List<SourceLine>): List<ChartBreak> =
        lines
            .mapNotNull { line ->
                val fields = line.text.split(',')
                if (fields.firstOrNull()?.trim() !in setOf("2", "Break")) return@mapNotNull null
                val start = intTime(fields.getOrNull(1), "break start at line ${line.number}")
                val end = intTime(fields.getOrNull(2), "break end at line ${line.number}")
                if (end < start)
                    throw ChartParseException(
                        "Break end must not precede its start at line ${line.number}",
                    )
                ChartBreak(start, end)
            }
            .sortedBy { it.endMs }

    private fun parseTimings(
        lines: List<SourceLine>,
        defaultSet: Int,
    ): List<ChartTimingPoint> {
        val out = ArrayList<ChartTimingPoint>()
        for (line in lines) {
            val p = line.text.split(',')
            val time = finiteNumber(p.getOrNull(0), "timing point time at line ${line.number}")
            val beat = finiteNumber(p.getOrNull(1), "beat length at line ${line.number}")
            val meter = p.getOrNull(2)?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: 4
            val set = p.getOrNull(3)?.trim()?.toIntOrNull()?.takeIf { it in 1..3 } ?: defaultSet
            val index = p.getOrNull(4)?.trim()?.toIntOrNull() ?: 0
            val volume = p.getOrNull(5)?.trim()?.toIntOrNull()?.coerceIn(0, 100) ?: 100
            val uninherited = p.getOrNull(6)?.trim()?.let { it != "0" } ?: (beat > 0)
            if ((uninherited && beat <= 0.0) || (!uninherited && beat >= 0.0))
                throw ChartParseException("Invalid beat length at line ${line.number}")
            val effects = p.getOrNull(7)?.trim()?.toIntOrNull() ?: 0
            out += ChartTimingPoint(time, beat, meter, set, index, volume, uninherited, effects)
        }

        return out.sortedBy { it.time }
    }

    private fun timingAt(
        timings: List<ChartTimingPoint>,
        time: Double,
    ): ChartTimingPoint? {
        if (timings.isEmpty()) return null
        var lo = 0
        var hi = timings.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (timings[mid].time <= time) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return if (ans < 0) null else timings[ans]
    }

    private class RawNote(
        val column: Int,
        val time: Int,
        val end: Int,
        val sample: NoteSample,
    )

    private fun parseObjects(
        lines: List<SourceLine>,
        keys: Int,
        timings: List<ChartTimingPoint>,
        defaultSet: Int,
    ): List<ChartNote> {
        val raws = ArrayList<RawNote>(lines.size)
        for (line in lines) {
            val p = line.text.split(',')
            if (p.size < 5) throw ChartParseException("Invalid hit object at line ${line.number}")
            val x = finiteNumber(p[0], "hit object x at line ${line.number}")
            if (x < 0.0 || x > 512.0)
                throw ChartParseException("Hit object x outside playfield at line ${line.number}")
            val time = intTime(p[2], "hit object time at line ${line.number}")
            val type =
                p[3].trim().toIntOrNull()
                    ?: throw ChartParseException("Invalid hit object type at line ${line.number}")
            val hitSound =
                p[4].trim().toIntOrNull()
                    ?: throw ChartParseException("Invalid hitsound at line ${line.number}")
            val isHold = (type and 128) != 0
            val isNote = (type and 1) != 0
            if (!isHold && !isNote)
                throw ChartParseException(
                    "Unsupported hit object type at line ${line.number}: $type",
                )

            val extras = p.getOrNull(5)?.split(':').orEmpty()
            val end: Int
            val fields: List<String>
            if (isHold) {
                end = intTime(extras.getOrNull(0), "hold end time at line ${line.number}")
                if (end <= time)
                    throw ChartParseException(
                        "Hold end must be after its start at line ${line.number}",
                    )
                fields = extras.drop(1)
            } else {
                end = time
                fields = extras
            }

            val column = ((x * keys / 512.0).toInt()).coerceIn(0, keys - 1)
            val t = timingAt(timings, time.toDouble())
            val normalSet = fields.intAt(0)?.takeIf { it != 0 } ?: t?.sampleSet ?: defaultSet
            val additionSet = fields.intAt(1)?.takeIf { it != 0 } ?: normalSet
            val index = fields.intAt(2)?.takeIf { it != 0 } ?: t?.sampleIndex ?: 0
            val volume = fields.intAt(3)?.takeIf { it != 0 } ?: t?.volume ?: 100
            val custom = fields.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() }
            raws +=
                RawNote(
                    column = column,
                    time = time,
                    end = if (end > time) end else time,
                    sample =
                        NoteSample(
                            normalSet = normalSet.coerceIn(1, 3),
                            additionSet = additionSet.coerceIn(1, 3),
                            index = index,
                            volume = volume.coerceIn(0, 100),
                            hitSound = hitSound,
                            customFile = custom,
                        ),
                )
        }

        raws.sortWith(compareBy<RawNote>({ it.time }, { it.column }))
        val previous = arrayOfNulls<RawNote>(keys)
        for (note in raws) {
            val prior = previous[note.column]
            if (prior != null && (note.time == prior.time || note.time < prior.end)) {
                throw ChartParseException(
                    "Overlapping hit objects in lane ${note.column + 1} at ${note.time}ms",
                )
            }
            previous[note.column] = note
        }
        return raws.mapIndexed { i, r -> ChartNote(i, r.column, r.time, r.end, r.sample) }
    }

    private fun List<String>.intAt(i: Int): Int? = getOrNull(i)?.trim()?.toIntOrNull()

    private fun finiteNumber(value: String?, name: String): Double {
        val number = value?.trim()?.toDoubleOrNull()
        if (number == null || !number.isFinite()) throw ChartParseException("Invalid $name")
        return number
    }

    private fun intTime(value: String?, name: String): Int {
        val number = finiteNumber(value, name)
        if (number < Int.MIN_VALUE || number > Int.MAX_VALUE)
            throw ChartParseException("Invalid $name")
        return number.toInt()
    }

    private fun putKeyValue(
        into: MutableMap<String, String>,
        line: String,
    ) {
        val i = line.indexOf(':')
        if (i <= 0) return
        into[line.substring(0, i).trim()] = line.substring(i + 1).trim()
    }
}
