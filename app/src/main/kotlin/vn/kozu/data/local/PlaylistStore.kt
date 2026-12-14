package vn.kozu.data.local

import android.content.Context
import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import vn.kozu.R
import vn.kozu.data.local.db.PlaylistDatabase
import vn.kozu.data.local.db.PlaylistEntity
import vn.kozu.data.local.db.SongEntity
import vn.kozu.data.local.db.SongInPlaylistEntity
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.Playlist
import vn.kozu.util.AppStrings

class PlaylistStore(
    context: Context,
) {
    private val db = PlaylistDatabase.get(context)
    private val dao = db.playlistDao()

    val playlists: Flow<List<Playlist>> =
        dao.observeRows()
            .map { rows ->
                rows
                    .groupBy { it.playlist.id }
                    .values
                    .map { group ->
                        val head = group.first().playlist
                        Playlist(
                            id = head.id,
                            name = head.name,
                            tracks = group.mapNotNull { it.song?.toBeatmap() },
                            createdAt = head.createdAt,
                        )
                    }
            }
            .distinctUntilChanged()

    suspend fun create(
        name: String,
        firstTrack: Beatmap? = null,
    ): String {
        val id = UUID.randomUUID().toString()
        db.withTransaction {
            dao.insertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = name.trim().ifBlank { AppStrings.get(R.string.new_playlist) },
                    createdAt = System.currentTimeMillis(),
                ),
            )
            if (firstTrack != null) link(id, firstTrack)
        }
        return id
    }

    suspend fun rename(
        id: String,
        name: String,
    ) {
        val clean = name.trim()
        if (clean.isNotBlank()) dao.rename(id, clean)
    }

    suspend fun delete(id: String) = db.withTransaction {
        dao.deletePlaylist(id)
        dao.deleteOrphanSongs()
    }

    suspend fun addTrack(
        id: String,
        beatmap: Beatmap,
    ) = db.withTransaction { link(id, beatmap) }

    suspend fun removeTrack(
        id: String,
        beatmapId: Long,
    ) = db.withTransaction {
        dao.removeLink(id, beatmapId)
        dao.deleteOrphanSongs()
    }

    suspend fun reorderTracks(
        playlistId: String,
        orderedBeatmapIds: List<Long>,
    ) = db.withTransaction {
        orderedBeatmapIds.distinct().forEachIndexed { position, songId ->
            dao.updateSongPosition(playlistId, songId, position)
        }
    }

    suspend fun updateMetadata(fresh: Map<Long, Beatmap>) = db.withTransaction {
        val changed =
            dao.getAllSongs().mapNotNull { old ->
                val newer = fresh[old.id] ?: return@mapNotNull null
                val merged = BeatmapJson.merge(old.toBeatmap(), newer).toEntity()
                if (merged != old) merged else null
            }
        if (changed.isNotEmpty()) dao.upsertSongs(changed)
    }

    suspend fun clear() = db.withTransaction {
        dao.deleteAllPlaylists()
        dao.deleteOrphanSongs()
    }

    suspend fun snapshot(): List<Playlist> = playlists.first()

    suspend fun importAll(incoming: List<Playlist>): Int {
        val existing = playlists.first().associateBy { it.id }
        return db.withTransaction {
            val knownSongs = dao.getAllSongs().map { it.id }.toMutableSet()
            var changes = 0
            incoming.forEach { playlist ->
                val current = existing[playlist.id]
                if (current == null) {
                    dao.insertPlaylist(
                        PlaylistEntity(
                            id = playlist.id,
                            name =
                                playlist.name.trim().ifBlank {
                                    AppStrings.get(R.string.s_imported_playlist)
                                },
                            createdAt = playlist.createdAt,
                        ),
                    )
                    changes++
                }
                val present = current?.tracks?.map { it.id }?.toMutableSet() ?: mutableSetOf()
                playlist.tracks.forEach { track ->
                    if (!present.add(track.id)) return@forEach
                    if (knownSongs.add(track.id)) dao.upsertSong(track.toEntity())
                    val inserted =
                        dao.insertLink(
                            SongInPlaylistEntity(
                                playlistId = playlist.id,
                                songId = track.id,
                                position = dao.nextPosition(playlist.id),
                                addedAt = System.currentTimeMillis(),
                            ),
                        )
                    if (inserted != -1L) changes++
                }
            }
            changes
        }
    }

    private suspend fun link(
        playlistId: String,
        beatmap: Beatmap,
    ) {
        dao.upsertSong(beatmap.toEntity())
        dao.insertLink(
            SongInPlaylistEntity(
                playlistId = playlistId,
                songId = beatmap.id,
                position = dao.nextPosition(playlistId),
                addedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun Beatmap.toEntity() = SongEntity(id, title, artist, mapper, status, updatedAt)

    private fun SongEntity.toBeatmap() = Beatmap(id, title, artist, mapper, status, updatedAt)
}
