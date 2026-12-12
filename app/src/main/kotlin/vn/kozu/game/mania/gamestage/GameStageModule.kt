package vn.kozu.game.mania.gamestage

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.game.mania.gamestage.audio.DefaultHitsound
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.chart.ManiaChartParser
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.scoring.GameResult
import vn.kozu.game.mania.gamestage.session.GameSession
import vn.kozu.game.mania.gamestage.settings.GameSettings
import vn.kozu.game.mania.gamestage.settings.SettingsStore
import vn.kozu.game.mania.previewstage.PreviewStageModule
import vn.kozu.game.mania.previewstage.model.DifficultyRecord
import vn.kozu.game.mania.previewstage.model.ScoreRecord
import vn.kozu.game.mania.previewstage.model.ScoringRule
import vn.kozu.game.mania.previewstage.model.SongEntry
import vn.kozu.game.mania.previewstage.storage.ScoreDatabase
import vn.kozu.game.mania.skin.SkinStore
import vn.kozu.util.AppStrings

data class SubmitOutcome(
    val isNewBest: Boolean,
    val previousBest: ScoreRecord?,
    val recorded: Boolean = true,
)

class GameStageModule
private constructor(
    @Suppress("unused") context: Context,
    val preview: PreviewStageModule,
) {
    val dataDir: File = File(preview.paths.root, "gamestage")
    private val store = SettingsStore(File(dataDir, "settings.properties"))
    private val defaultHitFile = File(dataDir, "default_hit.wav")
    private val skins = SkinStore(preview.paths.root)

    @Volatile
    var settings: GameSettings = GameSettings()
        private set

    @Volatile private var started = false

    suspend fun start() {
        if (started) return
        withContext(Dispatchers.IO) {
            dataDir.mkdirs()
            settings = store.load()
            DefaultHitsound.ensure(defaultHitFile)
        }
        started = true
    }

    suspend fun updateSettings(newSettings: GameSettings) {
        val s = newSettings.coerced()
        settings = s
        withContext(Dispatchers.IO) { store.save(s) }
    }

    suspend fun loadChart(
        song: SongEntry,
        difficulty: DifficultyRecord,
    ): ManiaChart =
        withContext(Dispatchers.IO) {
            val chartFile = File(song.folder, difficulty.osuFile)
            if (!chartFile.isFile)
                throw IOException(AppStrings.get(R.string.s_the_selected_chart_file_could_not_be_f))
            if (chartFile.length() > MAX_CHART_FILE_BYTES)
                throw IOException(AppStrings.get(R.string.s_the_selected_chart_file_is_too_large))
            ManiaChartParser.parse(readChartText(chartFile))
        }

    private fun readChartText(file: File): String {
        val output = ByteArrayOutputStream(minOf(file.length(), 64L * 1024L).toInt())
        file.inputStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_CHART_FILE_BYTES)
                    throw IOException(
                        AppStrings.get(R.string.s_the_selected_chart_file_is_too_large),
                    )
                output.write(buffer, 0, count)
            }
        }
        return String(output.toByteArray(), Charsets.UTF_8)
    }

    fun newSession(
        song: SongEntry,
        difficulty: DifficultyRecord,
        chart: ManiaChart,
        mods: GameMods = GameMods(),
    ): GameSession = GameSession(song, difficulty, chart, settings, defaultHitFile, skins, mods)

    private suspend fun scoreDb(): ScoreDatabase {
        preview.start()
        return preview.scores ?: error(AppStrings.get(R.string.s_the_score_database_is_not_ready))
    }

    suspend fun bestScore(
        song: SongEntry,
        difficulty: DifficultyRecord,
        scoringRule: ScoringRule = ScoringRule.REBUILD,
        mods: GameMods = GameMods(),
    ): ScoreRecord? =
        withContext(Dispatchers.IO) {
            scoreDb()
                .bestScore(
                    song.songId,
                    difficulty.version,
                    settings.playerName,
                    scoringRule,
                    mods.storageKey,
                )
        }

    suspend fun bestScores(song: SongEntry): Map<String, ScoreRecord> =
        withContext(Dispatchers.IO) {
            scoreDb()
                .bestScores(song.songId, settings.playerName, ScoringRule.REBUILD)
                .associateBy {
                    it.difficulty
                }
        }

    suspend fun latestPlayedAt(song: SongEntry): Map<String, Long> =
        withContext(Dispatchers.IO) {
            scoreDb().latestPlayedAt(song.songId, settings.playerName, ScoringRule.REBUILD)
        }

    suspend fun leaderboard(
        song: SongEntry,
        difficulty: DifficultyRecord,
        limit: Int = 50,
        scoringRule: ScoringRule = ScoringRule.REBUILD,
        mods: GameMods = GameMods(),
    ): List<ScoreRecord> =
        withContext(Dispatchers.IO) {
            scoreDb()
                .topScores(song.songId, difficulty.version, limit, scoringRule, mods.storageKey)
        }

    suspend fun submitResult(
        song: SongEntry,
        difficulty: DifficultyRecord,
        result: GameResult,
    ): SubmitOutcome =
        withContext(Dispatchers.IO) {
            val db = scoreDb()
            val name = settings.playerName
            val previous =
                db.bestScore(
                    song.songId,
                    difficulty.version,
                    name,
                    ScoringRule.REBUILD,
                    result.mods.storageKey,
                )
            val recorded =
                db.insert(
                    ScoreRecord(
                        playerName = name,
                        songId = song.songId,
                        difficulty = difficulty.version,
                        score = result.score,
                        accuracy = result.accuracyPercent,
                        rank = result.rank,
                        trueCombo = result.trueCombo,
                        maxCombo = result.maxCombo,
                        scoringRule = ScoringRule.REBUILD,
                        mods = result.mods.storageKey,
                    ),
                )
            val isNewBest =
                previous == null ||
                    result.score > previous.score ||
                    (result.score == previous.score && result.accuracyPercent > previous.accuracy)
            SubmitOutcome(isNewBest, previous, recorded)
        }

    companion object {
        private const val MAX_CHART_FILE_BYTES = 8L * 1024L * 1024L

        @Volatile private var instance: GameStageModule? = null

        fun get(
            context: Context,
            preview: PreviewStageModule,
        ): GameStageModule =
            instance
                ?: synchronized(this) {
                    instance
                        ?: GameStageModule(context.applicationContext, preview).also {
                            instance = it
                        }
                }
    }
}
