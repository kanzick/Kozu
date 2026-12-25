package vn.kozu.game.mania.previewstage.storage

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.roundToLong
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.previewstage.model.LocalScoreV2
import vn.kozu.game.mania.previewstage.model.ScoreRecord
import vn.kozu.game.mania.previewstage.model.ScoringRule

class ScoreDatabase
private constructor(
    private val db: SQLiteDatabase,
) : Closeable {
    data class V2InsertOutcome(val previous: ScoreRecord?, val inserted: Boolean)

    fun insertV2(value: LocalScoreV2): V2InsertOutcome {
        val s = value.score
        val mods = GameMods.fromStorageKey(s.mods)
        require(s.scoringRule == ScoringRule.MANIA_MOBILE_V2)
        require(value.sessionId.isNotBlank() && value.playType.isNotBlank())
        require(value.chartFingerprint.matches(Regex("[0-9a-f]{64}")) && value.keys in 1..20)
        require(value.multiplierVersion == GameMods.MULTIPLIER_VERSION)
        require(value.rawScore in 0..1_000_000 && s.score == (value.rawScore * mods.scoreMultiplier).roundToLong())
        require(s.accuracy.isFinite() && s.accuracy in 0.0..100.0)
        require(s.trueCombo != null && s.maxCombo != null && s.trueCombo in 0..s.maxCombo)
        val counts = listOf(value.perfect, value.great, value.good, value.ok, value.meh, value.miss)
        require(counts.all { it >= 0 } && counts.sumOf { it.toLong() } == s.maxCombo.toLong())
        db.beginTransaction()
        try {
            val existing = db.rawQuery(
                """SELECT chart_fingerprint, player_name, song_id, difficulty, mods, raw_score, score,
                   keys, multiplier_version, play_type, accuracy, "rank", true_combo, max_combo,
                   perfect, great, good, ok, meh, miss, played_at FROM score_v2 WHERE session_id = ?""",
                arrayOf(value.sessionId),
            ).use { cursor ->
                if (!cursor.moveToFirst()) false else {
                    check(cursor.getString(0) == value.chartFingerprint &&
                        cursor.getString(1) == s.playerName && cursor.getLong(2) == s.songId &&
                        cursor.getString(3) == s.difficulty && cursor.getString(4) == s.mods &&
                        cursor.getLong(5) == value.rawScore && cursor.getLong(6) == s.score &&
                        cursor.getInt(7) == value.keys && cursor.getInt(8) == value.multiplierVersion &&
                        cursor.getString(9) == value.playType && cursor.getDouble(10) == s.accuracy &&
                        cursor.getString(11) == s.rank && cursor.getInt(12) == s.trueCombo &&
                        cursor.getInt(13) == s.maxCombo && cursor.getInt(14) == value.perfect &&
                        cursor.getInt(15) == value.great && cursor.getInt(16) == value.good &&
                        cursor.getInt(17) == value.ok && cursor.getInt(18) == value.meh &&
                        cursor.getInt(19) == value.miss && (s.playedAt <= 0 || cursor.getLong(20) == s.playedAt)
                    ) { "Session ID already belongs to a different score" }
                    true
                }
            }
            val payload = v2PayloadDigest(value)
            val alreadySubmitted = if (existing) true else db.rawQuery(
                "SELECT payload, played_at FROM score_v2_sessions WHERE session_id = ?",
                arrayOf(value.sessionId),
            ).use { cursor ->
                if (!cursor.moveToFirst()) false else {
                    check(cursor.getBlob(0).contentEquals(payload) &&
                        (s.playedAt <= 0 || cursor.getLong(1) == s.playedAt)
                    ) { "Session ID already belongs to a different score" }
                    true
                }
            }
            val previous = bestScoreV2(s.songId, s.difficulty, s.playerName, value.chartFingerprint, value.keys, s.mods)
            if (!alreadySubmitted) {
                val playedAt = if (s.playedAt > 0) s.playedAt else System.currentTimeMillis()
                db.insertOrThrow(
                    "score_v2_sessions", null,
                    ContentValues().apply {
                        put("session_id", value.sessionId)
                        put("payload", payload)
                        put("played_at", playedAt)
                    },
                )
                db.insertOrThrow(
                    "score_v2", null,
                    ContentValues().apply {
                        put("session_id", value.sessionId)
                        put("chart_fingerprint", value.chartFingerprint)
                        put("keys", value.keys)
                        put("multiplier_version", value.multiplierVersion)
                        put("play_type", value.playType)
                        put("player_name", s.playerName)
                        put("song_id", s.songId)
                        put("difficulty", s.difficulty)
                        put("mods", s.mods)
                        put("raw_score", value.rawScore)
                        put("score", s.score)
                        put("accuracy", s.accuracy)
                        put("rank", s.rank)
                        put("true_combo", s.trueCombo)
                        put("max_combo", s.maxCombo)
                        put("perfect", value.perfect)
                        put("great", value.great)
                        put("good", value.good)
                        put("ok", value.ok)
                        put("meh", value.meh)
                        put("miss", value.miss)
                        put("played_at", playedAt)
                        put("preserve_existing", 0)
                    },
                )
                db.execSQL(
                    """INSERT OR IGNORE INTO score_v2_latest (player_name, song_id, difficulty, played_at)
                       VALUES (?, ?, ?, ?)""",
                    arrayOf<Any>(s.playerName, s.songId, s.difficulty, playedAt),
                )
                db.execSQL(
                    """UPDATE score_v2_latest SET played_at = MAX(played_at, ?)
                       WHERE player_name = ? AND song_id = ? AND difficulty = ?""",
                    arrayOf<Any>(playedAt, s.playerName, s.songId, s.difficulty),
                )
                pruneV2(value)
            }
            db.setTransactionSuccessful()
            return V2InsertOutcome(previous, !alreadySubmitted)
        } finally {
            db.endTransaction()
        }
    }

    fun topScoresV2(songId: Long, difficulty: String, fingerprint: String, keys: Int, mods: String, limit: Int): List<ScoreRecord> {
        require(limit >= 0)
        GameMods.fromStorageKey(mods)
        return db.rawQuery(
            """SELECT player_name, song_id, difficulty, score, accuracy, "rank", true_combo,
                max_combo, played_at, 'mania_mobile_v2', mods FROM score_v2
                WHERE song_id = ? AND difficulty = ? AND chart_fingerprint = ? AND keys = ?
                AND mods = ? AND multiplier_version = ?
                ORDER BY score DESC, accuracy DESC, played_at ASC, session_id ASC LIMIT ?""",
            arrayOf(songId.toString(), difficulty, fingerprint, keys.toString(), mods,
                GameMods.MULTIPLIER_VERSION.toString(), minOf(limit, MAX_SCORES_PER_DIFFICULTY).toString()),
        ).use { it.toRecords() }
    }

    fun bestScoreV2(songId: Long, difficulty: String, playerName: String, fingerprint: String, keys: Int, mods: String): ScoreRecord? {
        GameMods.fromStorageKey(mods)
        return db.rawQuery(
            """SELECT player_name, song_id, difficulty, score, accuracy, "rank", true_combo,
                max_combo, played_at, 'mania_mobile_v2', mods FROM score_v2
                WHERE song_id = ? AND difficulty = ? AND player_name = ? AND chart_fingerprint = ?
                AND keys = ? AND mods = ? AND multiplier_version = ?
                ORDER BY score DESC, accuracy DESC, played_at ASC, session_id ASC LIMIT 1""",
            arrayOf(songId.toString(), difficulty, playerName, fingerprint, keys.toString(), mods,
                GameMods.MULTIPLIER_VERSION.toString()),
        ).use { it.toRecords().firstOrNull() }
    }

    fun latestPlayedAtV2(songId: Long, playerName: String): Map<String, Long> =
        db.rawQuery(
            "SELECT difficulty, played_at FROM score_v2_latest WHERE song_id = ? AND player_name = ?",
            arrayOf(songId.toString(), playerName),
        ).use { cursor -> buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getLong(1)) } }

    private fun pruneV2(value: LocalScoreV2) {
        val s = value.score
        val partition = arrayOf<Any>(
            s.songId, s.difficulty, value.chartFingerprint, value.keys, s.mods, value.multiplierVersion,
            s.songId, s.difficulty, value.chartFingerprint, value.keys, s.mods, value.multiplierVersion,
        )
        db.execSQL(
            """DELETE FROM score_v2
               WHERE preserve_existing = 0 AND song_id = ? AND difficulty = ? AND chart_fingerprint = ?
                 AND keys = ? AND mods = ? AND multiplier_version = ?
                 AND session_id NOT IN (
                     SELECT session_id FROM score_v2 WHERE song_id = ? AND difficulty = ? AND chart_fingerprint = ?
                       AND keys = ? AND mods = ? AND multiplier_version = ?
                     ORDER BY score DESC, accuracy DESC, played_at ASC, session_id ASC LIMIT $MAX_SCORES_PER_DIFFICULTY
                 )
                 AND EXISTS (
                     SELECT 1 FROM score_v2 better
                     WHERE better.song_id = score_v2.song_id AND better.difficulty = score_v2.difficulty
                       AND better.chart_fingerprint = score_v2.chart_fingerprint AND better.keys = score_v2.keys
                       AND better.mods = score_v2.mods AND better.multiplier_version = score_v2.multiplier_version
                       AND better.player_name = score_v2.player_name AND
                       (better.score > score_v2.score OR
                        (better.score = score_v2.score AND better.accuracy > score_v2.accuracy) OR
                        (better.score = score_v2.score AND better.accuracy = score_v2.accuracy AND better.played_at < score_v2.played_at) OR
                        (better.score = score_v2.score AND better.accuracy = score_v2.accuracy AND better.played_at = score_v2.played_at AND better.session_id < score_v2.session_id))
                 )""",
            partition,
        )
    }

    fun insert(s: ScoreRecord): Boolean {
        require(s.scoringRule != ScoringRule.MANIA_MOBILE_V2) { "Use insertV2 for v2 scores" }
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
        private const val SCHEMA_VERSION = 12

        private fun v2PayloadDigest(value: LocalScoreV2): ByteArray {
            val score = value.score
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { output ->
                fun writeString(value: String) {
                    val encoded = value.toByteArray(Charsets.UTF_8)
                    output.writeInt(encoded.size)
                    output.write(encoded)
                }
                writeString(value.chartFingerprint)
                writeString(score.playerName)
                output.writeLong(score.songId)
                writeString(score.difficulty)
                writeString(score.mods)
                output.writeLong(value.rawScore)
                output.writeLong(score.score)
                output.writeInt(value.keys)
                output.writeInt(value.multiplierVersion)
                writeString(value.playType)
                output.writeDouble(if (score.accuracy == 0.0) 0.0 else score.accuracy)
                writeString(score.rank)
                output.writeInt(requireNotNull(score.trueCombo))
                output.writeInt(requireNotNull(score.maxCombo))
                for (count in listOf(value.perfect, value.great, value.good, value.ok, value.meh, value.miss)) {
                    output.writeInt(count)
                }
            }
            return MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())
        }

        private fun multiplierVersion(mods: String): Int =
            if (mods.split('+').any { it == "DT" || it == "HD" || it == "FL" }) 2 else 1

        private fun quotedIdentifier(value: String): String = "\"${value.replace("\"", "\"\"")}\""

        private fun backupBeforeMigration(source: SQLiteDatabase, file: File) {
            val objects = source.rawQuery(
                """SELECT type, name, sql FROM sqlite_master
                   WHERE sql IS NOT NULL AND name NOT GLOB 'sqlite_*'
                   ORDER BY CASE type WHEN 'table' THEN 0 WHEN 'index' THEN 1 WHEN 'view' THEN 2 ELSE 3 END, name""",
                null,
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(Triple(cursor.getString(0), cursor.getString(1), cursor.getString(2)))
                    }
                }
            }
            if (source.version == 0 && objects.isEmpty()) return
            check(objects.none { (type, _, sql) ->
                type == "table" && sql.trimStart().startsWith("CREATE VIRTUAL TABLE", ignoreCase = true)
            }) { "Cannot safely back up a score database containing virtual tables" }
            val backupFile = File(file.parentFile, "${file.name}.pre-v${source.version}-${UUID.randomUUID()}.db")
            val incomplete = File(backupFile.parentFile, "${backupFile.name}.incomplete")
            check(!backupFile.exists() && !incomplete.exists()) { "Backup path already exists: $backupFile" }
            try {
                SQLiteDatabase.openDatabase(
                    incomplete.absolutePath, null,
                    SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ).use { backup ->
                    backup.transaction {
                        for ((type, name, sql) in objects) {
                            if (type != "table") continue
                            backup.execSQL(sql)
                            copyBackupTable(source, backup, name)
                        }
                        val hasSequence = source.rawQuery(
                            "SELECT 1 FROM sqlite_master WHERE type='table' AND name='sqlite_sequence'",
                            null,
                        ).use { it.moveToFirst() }
                        if (hasSequence) {
                            backup.execSQL("DELETE FROM sqlite_sequence")
                            copyBackupTable(source, backup, "sqlite_sequence")
                        }
                        for ((type, _, sql) in objects) {
                            if (type != "table") backup.execSQL(sql)
                        }
                        val applicationId = source.rawQuery("PRAGMA application_id", null).use {
                            check(it.moveToFirst())
                            it.getInt(0)
                        }
                        backup.execSQL("PRAGMA application_id = $applicationId")
                        backup.version = source.version
                    }
                    backup.rawQuery("PRAGMA integrity_check", null).use {
                        check(it.moveToFirst() && it.getString(0) == "ok" && !it.moveToNext()) {
                            "Pre-migration score backup integrity check failed"
                        }
                    }
                }
                if (!incomplete.renameTo(backupFile)) {
                    throw IOException("Could not publish pre-migration score backup: $backupFile")
                }
            } catch (failure: Throwable) {
                if (incomplete.exists() && !incomplete.delete()) {
                    failure.addSuppressed(IOException("Could not remove incomplete score backup: $incomplete"))
                }
                throw failure
            }
        }

        private fun copyBackupTable(source: SQLiteDatabase, backup: SQLiteDatabase, name: String) {
            val quoted = quotedIdentifier(name)
            source.rawQuery("SELECT * FROM $quoted", null).use { rows ->
                val columns = rows.columnNames.joinToString(",") { quotedIdentifier(it) }
                val placeholders = List(rows.columnCount) { "?" }.joinToString(",")
                backup.compileStatement("INSERT INTO $quoted ($columns) VALUES ($placeholders)").use { insert ->
                    while (rows.moveToNext()) {
                        insert.clearBindings()
                        for (column in 0 until rows.columnCount) {
                            val index = column + 1
                            when (rows.getType(column)) {
                                Cursor.FIELD_TYPE_NULL -> insert.bindNull(index)
                                Cursor.FIELD_TYPE_INTEGER -> insert.bindLong(index, rows.getLong(column))
                                Cursor.FIELD_TYPE_FLOAT -> insert.bindDouble(index, rows.getDouble(column))
                                Cursor.FIELD_TYPE_STRING -> insert.bindString(index, rows.getString(column))
                                Cursor.FIELD_TYPE_BLOB -> insert.bindBlob(index, rows.getBlob(column))
                                else -> error("Unsupported SQLite value in backup table $name")
                            }
                        }
                        insert.executeInsert()
                    }
                }
            }
        }

        fun open(file: File): ScoreDatabase {
            val db = SQLiteDatabase.openOrCreateDatabase(file, null)
            try {
                check(db.version <= SCHEMA_VERSION) {
                    "Score database version ${db.version} is newer than supported version $SCHEMA_VERSION"
                }
                if (db.version < SCHEMA_VERSION) {
                    db.transaction {
                        backupBeforeMigration(db, file)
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
                        if (db.version < 11) {
                            db.execSQL(
                                """CREATE TABLE score_v2 (
                                    session_id TEXT PRIMARY KEY NOT NULL,
                                    chart_fingerprint TEXT NOT NULL, keys INTEGER NOT NULL,
                                    multiplier_version INTEGER NOT NULL, play_type TEXT NOT NULL,
                                    player_name TEXT NOT NULL, song_id INTEGER NOT NULL, difficulty TEXT NOT NULL,
                                    mods TEXT NOT NULL, raw_score INTEGER NOT NULL, score INTEGER NOT NULL,
                                    accuracy REAL NOT NULL, "rank" TEXT NOT NULL, true_combo INTEGER NOT NULL,
                                    max_combo INTEGER NOT NULL, perfect INTEGER NOT NULL, great INTEGER NOT NULL,
                                    good INTEGER NOT NULL, ok INTEGER NOT NULL, meh INTEGER NOT NULL,
                                    miss INTEGER NOT NULL, played_at INTEGER NOT NULL
                                )""",
                            )
                            db.execSQL(
                                """CREATE INDEX idx_score_v2_lookup ON score_v2
                                   (song_id, difficulty, chart_fingerprint, keys, mods, multiplier_version, score DESC, accuracy DESC)""",
                            )
                            db.execSQL(
                                "CREATE INDEX idx_score_v2_player ON score_v2(song_id, player_name, difficulty)",
                            )
                        }
                        if (db.version < 12) {
                            db.execSQL("ALTER TABLE score_v2 ADD COLUMN preserve_existing INTEGER NOT NULL DEFAULT 1")
                            db.execSQL(
                                """CREATE TABLE score_v2_sessions (
                                    session_id TEXT PRIMARY KEY NOT NULL, payload BLOB NOT NULL, played_at INTEGER NOT NULL
                                )""",
                            )
                            db.execSQL(
                                """CREATE TABLE score_v2_latest (
                                    player_name TEXT NOT NULL, song_id INTEGER NOT NULL, difficulty TEXT NOT NULL,
                                    played_at INTEGER NOT NULL, PRIMARY KEY(player_name, song_id, difficulty)
                                )""",
                            )
                            db.execSQL(
                                """INSERT INTO score_v2_latest (player_name, song_id, difficulty, played_at)
                                   SELECT player_name, song_id, difficulty, MAX(played_at)
                                   FROM score_v2 GROUP BY player_name, song_id, difficulty""",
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
