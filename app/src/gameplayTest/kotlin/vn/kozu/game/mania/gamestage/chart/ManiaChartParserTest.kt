package vn.kozu.game.mania.gamestage.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ManiaChartParserTest {
    private fun chart(objects: String, keys: String = "4", timing: String = "0,500,4,2,3,80,1") =
        """
        osu file format v14

        [General]
        Mode: 3
        AudioFilename: song.mp3
        [Difficulty]
        CircleSize: $keys
        OverallDifficulty: 8
        [TimingPoints]
        $timing
        [HitObjects]
        $objects
        """.trimIndent()

    @Test
    fun parsesSortedNotesHoldsColumnsAndSamples() {
        val parsed = ManiaChartParser.parse(
            chart("448,192,2000,128,8,2500:0:0:0:0:\n64,192,1000,1,0,0:0:0:0:"),
        )
        assertEquals(4, parsed.keys)
        assertEquals(120.0, parsed.bpm, 0.0)
        assertEquals(listOf(1000, 2000), parsed.notes.map { it.timeMs })
        assertEquals(listOf(0, 3), parsed.notes.map { it.column })
        assertEquals(2500, parsed.notes[1].endTimeMs)
        assertEquals(1, parsed.holdCount)
        assertEquals(listOf("soft-hitnormal3"), parsed.notes[0].sample.sampleNames())
        assertEquals(listOf("soft-hitclap3"), parsed.notes[1].sample.sampleNames())
        assertEquals(80, parsed.notes[1].sample.volume)
    }

    @Test
    fun matchesLazerKeyCountRoundingAndDualStages() {
        assertEquals(4, ManiaChartParser.parse(chart("64,192,1000,1,0", "4.5")).keys)
        assertEquals(10, ManiaChartParser.parse(chart("64,192,1000,1,0", "11")).keys)
        assertEquals(12, ManiaChartParser.parse(chart("64,192,1000,1,0", "12")).keys)
    }

    @Test
    fun rejectsInvalidObjectsInsteadOfSilentlyDroppingThem() {
        for (invalid in listOf(
            "64,192,abc,1,0",
            "NaN,192,1000,1,0",
            "64,192,2147483648,1,0",
            "64,192,1000,128,0,999:0:0:0:0:",
            "64,192,1000,2,0",
        )) {
            try {
                ManiaChartParser.parse(chart("64,192,500,1,0\n$invalid"))
                fail("Expected failure for $invalid")
            } catch (e: ChartParseException) {
                assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("line"))
            }
        }
    }

    @Test
    fun rejectsNonFiniteDifficultyAndInvalidTiming() {
        for (text in listOf(
            chart("64,192,1000,1,0", keys = "NaN"),
            chart("64,192,1000,1,0", keys = "21"),
            chart("64,192,1000,1,0", timing = "0,Infinity"),
        )) {
            try {
                ManiaChartParser.parse(text)
                fail("Expected invalid chart to fail")
            } catch (_: ChartParseException) {
            }
        }
    }
}
