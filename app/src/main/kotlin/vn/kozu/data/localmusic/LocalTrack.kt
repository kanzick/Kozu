package vn.kozu.data.localmusic

import android.net.Uri
import java.util.zip.CRC32
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import vn.kozu.domain.model.Beatmap

const val LOCAL_AUDIO_ID_BASE = 2_000_000_000_000L

val Beatmap.isLocalAudio: Boolean
    get() = id >= LOCAL_AUDIO_ID_BASE

enum class LocalTrackOrigin(
    val key: String,
) {
    DEVICE("device"),
    FOLDER("folder"),
    FILE("file");

    companion object {
        fun fromKey(key: String?): LocalTrackOrigin =
            entries.firstOrNull { it.key == key } ?: DEVICE
    }
}

data class LocalTrack(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val addedAt: Long,
    val sizeBytes: Long,
    val origin: LocalTrackOrigin,
    val mediaStoreId: Long = -1L,
) {
    val contentUri: Uri
        get() = Uri.parse(uri)

    fun toBeatmap(): Beatmap =
        Beatmap(
            id = id,
            title = title,
            artist = artist,
            source = album,
            tags = if (origin == LocalTrackOrigin.DEVICE && mediaStoreId > 0L) uri else "",
        )

    fun toJson(): JSONObject =
        JSONObject()
            .put("id", id)
            .put("uri", uri)
            .put("title", title)
            .put("artist", artist)
            .put("album", album)
            .put("duration", durationMs)
            .put("added", addedAt)
            .put("size", sizeBytes)
            .put("origin", origin.key)
            .put("ms", mediaStoreId)

    companion object {
        fun idFor(uri: String): Long {
            val crc = CRC32()
            crc.update(uri.toByteArray(Charsets.UTF_8))
            return LOCAL_AUDIO_ID_BASE + (crc.value and 0xFFFFFFFFL)
        }

        fun fromJson(json: JSONObject): LocalTrack? {
            val uri = json.optString("uri")
            if (uri.isBlank()) return null
            return LocalTrack(
                id = json.optLong("id", idFor(uri)),
                uri = uri,
                title = json.optString("title"),
                artist = json.optString("artist"),
                album = json.optString("album"),
                durationMs = json.optLong("duration"),
                addedAt = json.optLong("added"),
                sizeBytes = json.optLong("size"),
                origin = LocalTrackOrigin.fromKey(json.optString("origin")),
                mediaStoreId = json.optLong("ms", -1L),
            )
        }

        fun parseList(array: JSONArray?): List<LocalTrack> {
            if (array == null) return emptyList()
            return buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let(::fromJson)?.let(::add)
                }
            }
        }
    }
}
