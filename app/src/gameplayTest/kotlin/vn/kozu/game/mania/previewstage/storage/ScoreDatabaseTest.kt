package vn.kozu.game.mania.previewstage.storage

import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.kozu.game.mania.previewstage.model.ScoreRecord
import vn.kozu.game.mania.previewstage.model.ScoringRule

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ScoreDatabaseTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun modScoresStaySeparateAndPersist() {
        val file = temporary.newFile("mods.db")
        ScoreDatabase.open(file).use { db ->
            db.insert(ScoreRecord("player", 7, "hard", 900, 98.0, "S", scoringRule = ScoringRule.REBUILD))
            db.insert(ScoreRecord("player", 7, "hard", 450, 98.0, "S", scoringRule = ScoringRule.REBUILD, mods = "NF"))
            db.insert(ScoreRecord("player", 7, "hard", 650, 98.0, "S", scoringRule = ScoringRule.REBUILD, mods = "DT"))
        }
        ScoreDatabase.open(file).use { db ->
            assertEquals(900L, db.bestScore(7, "hard", "player", ScoringRule.REBUILD)?.score)
            assertEquals(450L, db.bestScore(7, "hard", "player", ScoringRule.REBUILD, "NF")?.score)
            assertEquals("DT", db.topScores(7, "hard", scoringRule = ScoringRule.REBUILD, mods = "DT").single().mods)
            assertNull(db.bestScore(7, "hard", "player", ScoringRule.REBUILD, "HD"))
        }
    }

    @Test
    fun oldHardModScoresRemainStoredButAreNotMixedWithNewMultiplier() {
        val file = temporary.newFile("version9.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("""CREATE TABLE score (
                id INTEGER PRIMARY KEY, song_id INTEGER, difficulty TEXT, scoring_rule TEXT, score INTEGER)""")
            db.execSQL("""CREATE TABLE mod_score (
                id INTEGER PRIMARY KEY AUTOINCREMENT, player_name TEXT NOT NULL, song_id INTEGER NOT NULL,
                difficulty TEXT NOT NULL, mods TEXT NOT NULL, score INTEGER NOT NULL, accuracy REAL NOT NULL,
                "rank" TEXT NOT NULL, true_combo INTEGER, max_combo INTEGER, played_at INTEGER NOT NULL)""")
            db.execSQL("INSERT INTO mod_score VALUES (1, 'p', 1, 'map', 'DT', 999, 100, 'SS', 1, 1, 1)")
            db.execSQL("INSERT INTO mod_score VALUES (2, 'p', 1, 'map', 'NF', 100, 100, 'SS', 1, 1, 2)")
            db.version = 9
        }
        ScoreDatabase.open(file).use { db ->
            assertNull(db.bestScore(1, "map", "p", ScoringRule.REBUILD, "DT"))
            assertEquals(100L, db.bestScore(1, "map", "p", ScoringRule.REBUILD, "NF")?.score)
            db.insert(ScoreRecord("p", 1, "map", 500, 100.0, "SS", scoringRule = ScoringRule.REBUILD, mods = "DT"))
            assertEquals(500L, db.bestScore(1, "map", "p", ScoringRule.REBUILD, "DT")?.score)
        }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM mod_score", null).use {
                it.moveToFirst()
                assertEquals(3, it.getInt(0))
            }
        }
    }

    @Test
    fun upgradesVersionSevenAndKeepsRulesIsolatedAcrossReopen() {
        val file = temporary.newFile("score.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("""CREATE TABLE score (
                id INTEGER PRIMARY KEY AUTOINCREMENT, player_name TEXT NOT NULL, song_id INTEGER NOT NULL,
                difficulty TEXT NOT NULL, score INTEGER NOT NULL, accuracy REAL NOT NULL, "rank" TEXT NOT NULL,
                true_combo INTEGER, max_combo INTEGER, played_at INTEGER NOT NULL)""")
            db.execSQL("""CREATE TABLE score_personal_best (
                player_name TEXT NOT NULL, song_id INTEGER NOT NULL, difficulty TEXT NOT NULL,
                score INTEGER NOT NULL, accuracy REAL NOT NULL, "rank" TEXT NOT NULL,
                true_combo INTEGER, max_combo INTEGER, played_at INTEGER NOT NULL,
                PRIMARY KEY (player_name, song_id, difficulty))""")
            db.execSQL("""CREATE TABLE score_play_history (
                player_name TEXT NOT NULL, song_id INTEGER NOT NULL, difficulty TEXT NOT NULL,
                played_at INTEGER NOT NULL, PRIMARY KEY (player_name, song_id, difficulty))""")
            db.execSQL("INSERT INTO score VALUES (1, 'player', 7, 'hard', 999, 98.0, 'S', 4, 5, 100)")
            db.execSQL("INSERT INTO score_personal_best VALUES ('player', 7, 'hard', 999, 98.0, 'S', 4, 5, 100)")
            db.execSQL("INSERT INTO score_play_history VALUES ('player', 7, 'hard', 100)")
            db.version = 7
        }

        ScoreDatabase.open(file).use { db ->
            assertEquals(999L, db.bestScore(7, "hard", "player", ScoringRule.LEGACY)?.score)
            assertNull(db.bestScore(7, "hard", "player", ScoringRule.LAZER))
            db.insert(ScoreRecord("player", 7, "hard", 10, 90.0, "A", playedAt = 200, scoringRule = ScoringRule.LAZER))
            db.insert(ScoreRecord("player", 7, "hard", 50, 95.0, "S", playedAt = 300, scoringRule = ScoringRule.REBUILD))
            assertEquals(999L, db.topScores(7, "hard", scoringRule = ScoringRule.LEGACY).single().score)
            assertEquals(10L, db.topScores(7, "hard", scoringRule = ScoringRule.LAZER).single().score)
            assertEquals(50L, db.topScores(7, "hard", scoringRule = ScoringRule.REBUILD).single().score)
            assertEquals(100L, db.latestPlayedAt(7, "player", ScoringRule.LEGACY)["hard"])
            assertEquals(200L, db.latestPlayedAt(7, "player", ScoringRule.LAZER)["hard"])
            assertEquals(300L, db.latestPlayedAt(7, "player", ScoringRule.REBUILD)["hard"])
        }

        val backup = temporary.newFile("backup.db")
        file.copyTo(backup, overwrite = true)
        ScoreDatabase.open(backup).use { restored ->
            assertEquals(999L, restored.bestScores(7, "player", ScoringRule.LEGACY).single().score)
            assertEquals(10L, restored.bestScores(7, "player", ScoringRule.LAZER).single().score)
            assertEquals(50L, restored.bestScores(7, "player", ScoringRule.REBUILD).single().score)
        }
    }

    @Test
    fun newDatabaseKeepsLeaderboardLimitsSeparate() {
        val file = temporary.newFile("new.db")
        ScoreDatabase.open(file).use { db ->
            repeat(51) { index ->
                db.insert(ScoreRecord("p$index", 1, "map", index.toLong(), 100.0, "SS"))
            }
            db.insert(ScoreRecord("new", 1, "map", 1, 100.0, "SS", scoringRule = ScoringRule.LAZER))
            assertEquals(50, db.topScores(1, "map", scoringRule = ScoringRule.LEGACY).size)
            assertEquals(1, db.topScores(1, "map", scoringRule = ScoringRule.LAZER).size)
            assertEquals(1L, db.bestScore(1, "map", "new", ScoringRule.LAZER)?.score)
        }
    }

    @Test
    fun refusesToOpenFutureSchemaWithoutChangingIt() {
        val file = temporary.newFile("future.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { it.version = 11 }
        try {
            ScoreDatabase.open(file).close()
            fail("Expected unsupported database version")
        } catch (_: IllegalStateException) {
        }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { assertEquals(11, it.version) }
    }
}
