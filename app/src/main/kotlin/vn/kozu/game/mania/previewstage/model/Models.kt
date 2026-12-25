package vn.kozu.game.mania.previewstage.model

import java.io.File

data class DifficultyRecord(
    val songId: Long,
    val osuFile: String,
    val audioFilename: String,
    val audioLeadIn: Int,
    val previewTime: Int,
    val countdown: Int,
    val sampleSet: String,
    val stackLeniency: Double,
    val mode: Int,
    val letterboxInBreaks: Int,
    val widescreenStoryboard: Int,
    val specialStyle: Int,
    val title: String,
    val titleUnicode: String,
    val artist: String,
    val artistUnicode: String,
    val creator: String,
    val version: String,
    val source: String,
    val tags: String,
    val beatmapId: Long,
    val beatmapSetId: Long,
    val hpDrainRate: Double,
    val circleSize: Double,
    val overallDifficulty: Double,
    val approachRate: Double,
    val sliderMultiplier: Double,
    val sliderTickRate: Double,
    val starRating: Double = 0.0,
    val backgroundFilename: String?,
    val audioPath: String?,
    val audioExists: Boolean,
    val backgroundPath: String?,
    val backgroundExists: Boolean,
) {
    fun audioFile(songDir: File): File? =
        audioPath?.takeIf { audioExists }?.let { File(songDir, it) }

    fun backgroundFile(songDir: File): File? =
        backgroundPath?.takeIf { backgroundExists }?.let { File(songDir, it) }
}

data class SongEntry(
    val songId: Long,
    val folder: File,
    val difficulties: List<DifficultyRecord>,
    val importedAt: Long = 0L,
    val collections: List<String> = emptyList(),
) {
    val defaultPreview: DifficultyRecord?
        get() = difficulties.firstOrNull { it.audioFile(folder) != null }

    val displayTitle: String
        get() = difficulties.firstOrNull()?.title.orEmpty()

    val displayArtist: String
        get() = difficulties.firstOrNull()?.artist.orEmpty()
}

enum class ScoringRule(val storageKey: String) {
    LEGACY("legacy"),
    LAZER("lazer"),
    REBUILD("rebuild_v1"),
    MANIA_MOBILE_V2("mania_mobile_v2"),
}

data class ScoreRecord(
    val playerName: String,
    val songId: Long,
    val difficulty: String,
    val score: Long,
    val accuracy: Double,
    val rank: String,
    val trueCombo: Int? = null,
    val maxCombo: Int? = null,
    val playedAt: Long = 0L,
    val scoringRule: ScoringRule = ScoringRule.LEGACY,
    val mods: String = "",
)

data class LocalScoreV2(
    val score: ScoreRecord,
    val sessionId: String,
    val chartFingerprint: String,
    val keys: Int,
    val multiplierVersion: Int,
    val playType: String,
    val rawScore: Long,
    val perfect: Int,
    val great: Int,
    val good: Int,
    val ok: Int,
    val meh: Int,
    val miss: Int,
)

data class ImportFailure(
    val fileName: String,
    val reason: String,
)

data class StartupReport(
    val rootDir: File,
    val importedSongIds: List<Long>,
    val skippedSongIds: List<Long>,
    val failed: List<ImportFailure>,
    val loadedSongs: Int,
    val loadedDifficulties: Int,
    val elapsedMs: Long,
)
