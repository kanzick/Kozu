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
import vn.kozu.game.mania.previewstage.model.LocalScoreV2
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
    context: Context,
    val preview: PreviewStageModule,
) {
    val dataDir: File = File(preview.paths.root, "gamestage")
    private val appContext = context.applicationContext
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
            if (!chartFile.isFile) throw IOException(AppStrings.get(R.string.selected_chart_file))
            if (chartFile.length() > MAX_CHART_FILE_BYTES)
                throw IOException(AppStrings.get(R.string.selected_chart_file_too))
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
                        AppStrings.get(R.string.selected_chart_file_too),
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
    ): GameSession =
        GameSession(song, difficulty, chart, settings, defaultHitFile, skins, mods).apply {
            configureAudioFocus(appContext)
        }

    private suspend fun scoreDb(): ScoreDatabase {
        preview.start()
        return preview.scores ?: error(AppStrings.get(R.string.score_db_not_ready))
    }

    suspend fun bestScore(
        song: SongEntry,
        difficulty: DifficultyRecord,
        scoringRule: ScoringRule = ScoringRule.MANIA_MOBILE_V2,
        mods: GameMods = GameMods(),
    ): ScoreRecord? =
        withContext(Dispatchers.IO) {
            if (scoringRule == ScoringRule.MANIA_MOBILE_V2) {
                val chart = loadChart(song, difficulty)
                return@withContext scoreDb().bestScoreV2(
                    song.songId, difficulty.version, settings.playerName,
                    chart.fingerprint, chart.keys, mods.storageKey,
                )
            }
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
            val db = scoreDb()
            buildMap {
                for (difficulty in song.difficulties) {
                    val chart = loadChart(song, difficulty)
                    db.bestScoreV2(
                        song.songId, difficulty.version, settings.playerName,
                        chart.fingerprint, chart.keys, "",
                    )?.let { put(difficulty.version, it) }
                }
            }
        }

    suspend fun latestPlayedAt(song: SongEntry): Map<String, Long> =
        withContext(Dispatchers.IO) {
            val db = scoreDb()
            val latest = db.latestPlayedAt(song.songId, settings.playerName, ScoringRule.REBUILD).toMutableMap()
            for ((difficulty, time) in db.latestPlayedAtV2(song.songId, settings.playerName)) {
                latest[difficulty] = maxOf(latest[difficulty] ?: 0L, time)
            }
            latest
        }

    suspend fun leaderboard(
        song: SongEntry,
        difficulty: DifficultyRecord,
        limit: Int = 50,
        scoringRule: ScoringRule = ScoringRule.MANIA_MOBILE_V2,
        mods: GameMods = GameMods(),
    ): List<ScoreRecord> =
        withContext(Dispatchers.IO) {
            if (scoringRule == ScoringRule.MANIA_MOBILE_V2) {
                val chart = loadChart(song, difficulty)
                return@withContext scoreDb().topScoresV2(
                    song.songId, difficulty.version, chart.fingerprint, chart.keys,
                    mods.storageKey, limit,
                )
            }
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
            val outcome =
                db.insertV2(
                    LocalScoreV2(
                        score = ScoreRecord(
                        playerName = name,
                        songId = song.songId,
                        difficulty = difficulty.version,
                        score = result.score,
                        accuracy = result.accuracyPercent,
                        rank = result.rank,
                        trueCombo = result.trueCombo,
                        maxCombo = result.maxCombo,
                        scoringRule = ScoringRule.MANIA_MOBILE_V2,
                        mods = result.mods.storageKey,
                        ),
                        sessionId = result.sessionId,
                        chartFingerprint = result.chartFingerprint,
                        keys = result.keyCount,
                        multiplierVersion = GameMods.MULTIPLIER_VERSION,
                        playType = result.playType,
                        rawScore = result.rawScore,
                        perfect = result.perfect,
                        great = result.great,
                        good = result.good,
                        ok = result.ok,
                        meh = result.meh,
                        miss = result.miss,
                    ),
                )
            val previous = outcome.previous
            val isNewBest =
                outcome.inserted && (previous == null ||
                    result.score > previous.score ||
                    (result.score == previous.score && result.accuracyPercent > previous.accuracy))
            SubmitOutcome(isNewBest, previous, recorded = true)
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
