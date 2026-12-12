package vn.kozu.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaylistEntity::class, SongEntity::class, SongInPlaylistEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class PlaylistDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile private var instance: PlaylistDatabase? = null

        fun get(context: Context): PlaylistDatabase =
            instance
                ?: synchronized(this) {
                    instance
                        ?: Room.databaseBuilder(
                                context.applicationContext,
                                PlaylistDatabase::class.java,
                                "kozu.db",
                            )
                            .build()
                            .also { instance = it }
                }
    }
}
