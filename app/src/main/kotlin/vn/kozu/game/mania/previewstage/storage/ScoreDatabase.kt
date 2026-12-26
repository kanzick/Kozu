package vn.kozu.game.mania.previewstage.storage

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import java.io.Closeable
import java.io.File
import vn.kozu.game.mania.previewstage.model.ScoreRecord
import vn.kozu.game.mania.previewstage.model.ScoringRule

class ScoreDatabase
private constructor(
    private val db: SQLiteDatabase,
) : Closeable {
    fun insert(s: ScoreRecord): Boolean {
        if (s.mods.isNotEmpty()) {
            require(s.scoringRule == ScoringRule.REBUILD) {
                "Modded scores require rebuild scoring"
            }
            db.insertOrThrow(
                "mod_score",
                null,
                ContentValues().apply {
                    put("player_name", s.playerName)
                    put("song_id", s.songId)
                    put("difficulty", s.difficulty)
                    put("mods", s.mods)
                    put("multiplier_version", multiplierVersion(s.mods))
                    put("score", s.score)
                    put("accuracy", s.accuracy)
                    put("rank", s.rank)
                    put("true_combo", s.trueCombo)
                    put("max_combo", s.maxCombo)
                    put("played_at", if (s.playedAt > 0) s.playedAt else System.currentTimeMillis())
                },
            )
            return true
        }
        db.beginTransaction()
        try {
            val playedAt = if (s.playedAt > 0) s.playedAt else System.currentTimeMillis()
            val existingPlayedAt =
                db.rawQuery(
                        """SELECT played_at FROM score_play_history
                   WHERE player_name = ? AND song_id = ? AND difficulty = ? AND scoring_rule = ?""",
                        arrayOf(
                            s.playerName,
                            s.songId.toString(),
                            s.difficulty,
                            s.scoringRule.storageKey,
                        ),
                    )
                    .use { if (it.moveToFirst()) it.getLong(0) else null }
            if (existingPlayedAt == null) {
                db.insertOrThrow(
                    "score_play_history",
                    null,
                    ContentValues().apply {
                        put("player_name", s.playerName)
                        put("song_id", s.songId)
                        put("difficulty", s.difficulty)
                        put("scoring_rule", s.scoringRule.storageKey)
                        put("played_at", playedAt)
                    },
                )
            } else if (playedAt > existingPlayedAt) {
                db.update(
                    "score_play_history",
                    ContentValues().apply { put("played_at", playedAt) },
                    "player_name = ? AND song_id = ? AND difficulty = ? AND scoring_rule = ?",
                    arrayOf(
                        s.playerName,
                        s.songId.toString(),
                        s.difficulty,
                        s.scoringRule.storageKey,
                    ),
                )
            }
            val personalBest =
                db.rawQuery(
                        """SELECT score, accuracy FROM score_personal_best
                   WHERE player_name = ? AND song_id = ? AND difficulty = ? AND scoring_rule = ?""",
                        arrayOf(
                            s.playerName,
                            s.songId.toString(),
                            s.difficulty,
                            s.scoringRule.storageKey,
                        ),
                    )
                    .use { if (it.moveToFirst()) it.getLong(0) to it.getDouble(1) else null }
            if (
                personalBest == null ||
                    s.score > personalBest.first ||
                    (s.score == personalBest.first && s.accuracy > personalBest.second)
            ) {
                db.insertWithOnConflict(
                    "score_personal_best",
                    null,
                    ContentValues().apply {
                        put("player_name", s.playerName)
                        put("song_id", s.songId)
                        put("difficulty", s.difficulty)
                        put("scoring_rule", s.scoringRule.storageKey)
                        put("score", s.score)
                        put("accuracy", s.accuracy)
                        put("rank", s.rank)
                        put("true_combo", s.trueCombo)
                        put("max_combo", s.maxCombo)
                        put("played_at", playedAt)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            val cutoff =
                db.rawQuery(
                        """SELECT score FROM score WHERE song_id = ? AND difficulty = ? AND scoring_rule = ?
                   ORDER BY score DESC, played_at ASC, id ASC LIMIT 1 OFFSET ${MAX_SCORES_PER_DIFFICULTY - 1}""",
                        arrayOf(s.songId.toString(), s.difficulty, s.scoringRule.storageKey),
                    )
                    .use { if (it.moveToFirst()) it.getLong(0) else null }
            if (cutoff != null && s.score <= cutoff) {
                db.setTransactionSuccessful()
                return false
            }

            db.insertOrThrow(
                "score",
                null,
                ContentValues().apply {
                    put("player_name", s.playerName)
                    put("song_id", s.songId)
                    put("difficulty", s.difficulty)
                    put("scoring_rule", s.scoringRule.storageKey)
                    put("score", s.score)
                    put("accuracy", s.accuracy)
                    put("rank", s.rank)
                    put("true_combo", s.trueCombo)
                    put("max_combo", s.maxCombo)
                    put("played_at", playedAt)
                },
            )
            db.execSQL(
                """DELETE FROM score WHERE song_id = ? AND difficulty = ? AND scoring_rule = ? AND id NOT IN (
                       SELECT id FROM score WHERE song_id = ? AND difficulty = ? AND scoring_rule = ?
                       ORDER BY score DESC, played_at ASC, id ASC LIMIT $MAX_SCORES_PER_DIFFICULTY)""",
                arrayOf<Any>(
                    s.songId,
                    s.difficulty,
                    s.scoringRule.storageKey,
                    s.songId,
                    s.difficulty,
                    s.scoringRule.storageKey,
                ),
            )
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun topScores(
        songId: Long,
        difficulty: String,
        limit: Int = MAX_SCORES_PER_DIFFICULTY,
        scoringRule: ScoringRule = ScoringRule.LEGACY,
        mods: String = "",
    ): List<ScoreRecord> {
        if (mods.isNotEmpty()) {
            require(scoringRule == ScoringRule.REBUILD)
            return db.rawQuery(
                    """SELECT player_name, song_id, difficulty, score, accuracy, "rank",
                    true_combo, max_combo, played_at, 'rebuild_v1', mods FROM mod_score
                    WHERE song_id = ? AND difficulty = ? AND mods = ? AND multiplier_version = ?
                    ORDER BY score DESC, played_at ASC, id ASC LIMIT ?""",
                    arrayOf(
                        songId.toString(),
                        difficulty,
                        mods,
                        multiplierVersion(mods).toString(),
                        limit.toString(),
                    ),
                )
                .use { it.toRecords() }
        }
        return db.rawQuery(
                """SELECT s.player_name, s.song_id, s.difficulty, s.score, s.accuracy, s."rank",
                      s.true_combo, s.max_combo, s.played_at, s.scoring_rule
               FROM score s
               WHERE s.song_id = ? AND s.difficulty = ? AND s.scoring_rule = ?
               ORDER BY s.score DESC, s.played_at ASC, s.id ASC
               LIMIT ?""",
                arrayOf(songId.toString(), difficulty, scoringRule.storageKey, limit.toString()),
            )
            .use { it.toRecords() }
    }

    fun bestScore(
        songId: Long,
        difficulty: String,
        playerName: String,
        scoringRule: ScoringRule = ScoringRule.LEGACY,
        mods: String = "",
    ): ScoreRecord? {
        if (mods.isNotEmpty()) {
            require(scoringRule == ScoringRule.REBUILD)
            return db.rawQuery(
                    """SELECT player_name, song_id, difficulty, score, accuracy, "rank",
                    true_combo, max_combo, played_at, 'rebuild_v1', mods FROM mod_score
                    WHERE song_id = ? AND difficulty = ? AND player_name = ? AND mods = ? AND multiplier_version = ?
                    ORDER BY score DESC, accuracy DESC, played_at ASC, id ASC LIMIT 1""",
                    arrayOf(
                        songId.toString(),
                        difficulty,
                        playerName,
                        mods,
                        multiplierVersion(mods).toString(),
                    ),
                )
                .use { it.toRecords().firstOrNull() }
        }
        return db.rawQuery(
                """SELECT player_name, song_id, difficulty, score, accuracy, "rank", true_combo, max_combo, played_at, scoring_rule
               FROM score_personal_best
               WHERE song_id = ? AND difficulty = ? AND player_name = ? AND scoring_rule = ?
               LIMIT 1""",
                arrayOf(songId.toString(), difficulty, playerName, scoringRule.storageKey),
            )
            .use { it.toRecords().firstOrNull() }
    }

    fun bestScores(
        songId: Long,
        playerName: String,
        scoringRule: ScoringRule = ScoringRule.LEGACY,
    ): List<ScoreRecord> =
        db.rawQuery(
                """SELECT player_name, song_id, difficulty, score, accuracy, "rank", true_combo, max_combo, played_at, scoring_rule
               FROM score_personal_best
               WHERE song_id = ? AND player_name = ? AND scoring_rule = ?
               ORDER BY difficulty""",
                arrayOf(songId.toString(), playerName, scoringRule.storageKey),
            )
            .use { it.toRecords() }

    fun latestPlayedAt(
        songId: Long,
        playerName: String,
        scoringRule: ScoringRule = ScoringRule.LEGACY,
    ): Map<String, Long> {
        val result =
            db.rawQuery(
                    """SELECT difficulty, played_at FROM score_play_history
               WHERE song_id = ? AND player_name = ? AND scoring_rule = ?""",
                    arrayOf(songId.toString(), playerName, scoringRule.storageKey),
                )
                .use { cursor ->
                    buildMap {
                        while (cursor.moveToNext()) put(cursor.getString(0), cursor.getLong(1))
                    }
                }
        if (scoringRule != ScoringRule.REBUILD) return result
        val latest = result.toMutableMap()
        db.rawQuery(
                """SELECT difficulty, MAX(played_at) FROM mod_score
                WHERE song_id = ? AND player_name = ? GROUP BY difficulty""",
                arrayOf(songId.toString(), playerName),
            )
            .use { cursor ->
                while (cursor.moveToNext()) {
                    val difficulty = cursor.getString(0)
                    latest[difficulty] = maxOf(latest[difficulty] ?: 0L, cursor.getLong(1))
                }
            }
        return latest
    }

    private fun Cursor.toRecords(): List<ScoreRecord> {
        val out = ArrayList<ScoreRecord>()
        while (moveToNext()) {
            out +=
                ScoreRecord(
                    playerName = getString(0),
                    songId = getLong(1),
                    difficulty = getString(2),
                    score = getLong(3),
                    accuracy = getDouble(4),
                    rank = getString(5),
                    trueCombo = if (isNull(6)) null else getInt(6),
                    maxCombo = if (isNull(7)) null else getInt(7),
                    playedAt = getLong(8),
                    scoringRule =
                        ScoringRule.entries.firstOrNull { it.storageKey == getString(9) }
                            ?: error("Unknown scoring rule: ${getString(9)}"),
                    mods = if (columnCount > 10) getString(10) else "",
                )
        }
        return out
    }

    override fun close() = db.close()

    companion object {
        const val MAX_SCORES_PER_DIFFICULTY = 50
        private const val SCHEMA_VERSION = 10

        private fun multiplierVersion(mods: String): Int =
            if (mods.split('+').any { it == "DT" || it == "HD" || it == "FL" }) 2 else 1

        fun open(file: File): ScoreDatabase {
            val db = SQLiteDatabase.openOrCreateDatabase(file, null)
            try {
                check(db.version <= SCHEMA_VERSION) {
                    "Score database version ${db.version} is newer than supported version $SCHEMA_VERSION"
                }
                if (db.version < SCHEMA_VERSION) {
                    db.transaction {
                        if (db.version < 1) {
                            db.execSQL(
                                """CREATE TABLE IF NOT EXISTS score (
                                    id          INTEGER PRIMARY KEY AUTOINCREMENT,
                                    player_name TEXT    NOT NULL,
                                    song_id     INTEGER NOT NULL,
                                    difficulty  TEXT    NOT NULL DEFAULT '',
                                    score       INTEGER NOT NULL,
                                    accuracy    REAL    NOT NULL,
                                    "rank"      TEXT    NOT NULL,
                                    true_combo INTEGER,
                                    max_combo   INTEGER,
                                    played_at   INTEGER NOT NULL DEFAULT 0
                                )""",
                            )
                        } else if (db.version < 2) {
                            db.execSQL(
                                "ALTER TABLE score ADD COLUMN difficulty TEXT NOT NULL DEFAULT ''",
                            )
                            db.execSQL(
                                "ALTER TABLE score ADD COLUMN played_at INTEGER NOT NULL DEFAULT 0",
                            )
                            db.execSQL("DROP INDEX IF EXISTS idx_score_song")
                        }
                        if (db.version in 1 until 3) {
                            db.execSQL("ALTER TABLE score ADD COLUMN max_combo INTEGER")
                        }
                        if (db.version in 1 until 4) {
                            db.execSQL("ALTER TABLE score ADD COLUMN true_combo INTEGER")
                        }
                        if (db.version in 1 until 5) {
                            db.execSQL("UPDATE score SET true_combo = max_combo, max_combo = NULL")
                        }
                        db.execSQL(
                            """CREATE TABLE IF NOT EXISTS score_play_history (
                                player_name TEXT NOT NULL,
                                song_id INTEGER NOT NULL,
                                difficulty TEXT NOT NULL,
                                played_at INTEGER NOT NULL,
                                PRIMARY KEY (player_name, song_id, difficulty)
                            )""",
                        )
                        if (db.version < 6) {
                            db.execSQL(
                                """INSERT OR REPLACE INTO score_play_history (player_name, song_id, difficulty, played_at)
                                   SELECT player_name, song_id, difficulty, MAX(played_at)
                                   FROM score GROUP BY player_name, song_id, difficulty""",
                            )
                        }
                        db.execSQL(
                            """CREATE TABLE IF NOT EXISTS score_personal_best (
                                player_name TEXT NOT NULL,
                                song_id INTEGER NOT NULL,
                                difficulty TEXT NOT NULL,
                                score INTEGER NOT NULL,
                                accuracy REAL NOT NULL,
                                "rank" TEXT NOT NULL,
                                true_combo INTEGER,
                                max_combo INTEGER,
                                played_at INTEGER NOT NULL,
                                PRIMARY KEY (player_name, song_id, difficulty)
                            )""",
                        )
                        if (db.version < 7) {
                            db.execSQL(
                                """INSERT OR REPLACE INTO score_personal_best
                                   (player_name, song_id, difficulty, score, accuracy, "rank", true_combo, max_combo, played_at)
                                   SELECT s.player_name, s.song_id, s.difficulty, s.score, s.accuracy, s."rank",
                                          s.true_combo, s.max_combo, s.played_at
                                   FROM score s
                                   WHERE s.id = (
                                       SELECT s2.id FROM score s2
                                       WHERE s2.player_name = s.player_name AND s2.song_id = s.song_id
                                         AND s2.difficulty = s.difficulty
                                       ORDER BY s2.score DESC, s2.accuracy DESC, s2.played_at ASC, s2.id ASC LIMIT 1
                                   )""",
                            )
                        }
                        if (db.version < 8) {
                            db.execSQL(
                                "ALTER TABLE score ADD COLUMN scoring_rule TEXT NOT NULL DEFAULT 'legacy'",
                            )
                            db.execSQL(
                                "ALTER TABLE score_play_history RENAME TO score_play_history_v7",
                            )
                            db.execSQL(
                                """CREATE TABLE score_play_history (
                                    player_name TEXT NOT NULL,
                                    song_id INTEGER NOT NULL,
                                    difficulty TEXT NOT NULL,
                                    scoring_rule TEXT NOT NULL,
                                    played_at INTEGER NOT NULL,
                                    PRIMARY KEY (player_name, song_id, difficulty, scoring_rule)
                                )""",
                            )
                            db.execSQL(
                                """INSERT INTO score_play_history (player_name, song_id, difficulty, scoring_rule, played_at)
                                   SELECT player_name, song_id, difficulty, 'legacy', played_at FROM score_play_history_v7""",
                            )
                            db.execSQL("DROP TABLE score_play_history_v7")
                            db.execSQL(
                                "ALTER TABLE score_personal_best RENAME TO score_personal_best_v7",
                            )
                            db.execSQL(
                                """CREATE TABLE score_personal_best (
                                    player_name TEXT NOT NULL,
                                    song_id INTEGER NOT NULL,
                                    difficulty TEXT NOT NULL,
                                    scoring_rule TEXT NOT NULL,
                                    score INTEGER NOT NULL,
                                    accuracy REAL NOT NULL,
                                    "rank" TEXT NOT NULL,
                                    true_combo INTEGER,
                                    max_combo INTEGER,
                                    played_at INTEGER NOT NULL,
                                    PRIMARY KEY (player_name, song_id, difficulty, scoring_rule)
                                )""",
                            )
                            db.execSQL(
                                """INSERT INTO score_personal_best
                                   (player_name, song_id, difficulty, scoring_rule, score, accuracy, "rank", true_combo, max_combo, played_at)
                                   SELECT player_name, song_id, difficulty, 'legacy', score, accuracy, "rank", true_combo, max_combo, played_at
                                   FROM score_personal_best_v7""",
                            )
                            db.execSQL("DROP TABLE score_personal_best_v7")
                            db.execSQL("DROP INDEX IF EXISTS idx_score_song_diff")
                        }
                        if (db.version < 9) {
                            db.execSQL(
                                """CREATE TABLE mod_score (
                                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                                    player_name TEXT NOT NULL,
                                    song_id INTEGER NOT NULL,
                                    difficulty TEXT NOT NULL,
                                    mods TEXT NOT NULL,
                                    score INTEGER NOT NULL,
                                    accuracy REAL NOT NULL,
                                    "rank" TEXT NOT NULL,
                                    true_combo INTEGER,
                                    max_combo INTEGER,
                                    played_at INTEGER NOT NULL
                                )""",
                            )
                            db.execSQL(
                                "CREATE INDEX idx_mod_score_lookup ON mod_score(song_id, difficulty, mods, score DESC)",
                            )
                        }
                        if (db.version < 10) {
                            db.execSQL(
                                "ALTER TABLE mod_score ADD COLUMN multiplier_version INTEGER NOT NULL DEFAULT 1",
                            )
                        }
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS idx_score_song_diff ON score(song_id, difficulty, scoring_rule, score DESC)",
                        )
                        db.version = SCHEMA_VERSION
                    }
                }
            } catch (t: Throwable) {
                db.close()
                throw t
            }
            return ScoreDatabase(db)
        }
    }
}
