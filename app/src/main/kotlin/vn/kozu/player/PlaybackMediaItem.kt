package vn.kozu.player

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import vn.kozu.data.localmusic.isLocalAudio
import vn.kozu.domain.model.Beatmap

private const val KEY_TITLE_UNICODE = "title_unicode"
private const val KEY_ARTIST_UNICODE = "artist_unicode"
private const val KEY_RECOMMENDED = "recommended"

internal val MediaItem.isRecommended: Boolean
    get() = mediaMetadata.extras?.getBoolean(KEY_RECOMMENDED) == true

internal fun Beatmap.toMediaItem(recommended: Boolean = false): MediaItem {
    val extras =
        Bundle().apply {
            putLong(PlaybackController.KEY_ID, id)
            putString(PlaybackController.KEY_MAPPER, mapper)
            putString(PlaybackController.KEY_STATUS, status)
            putLong(PlaybackController.KEY_UPDATED, updatedAt)
            putIntArray(PlaybackController.KEY_MODES, modes.toIntArray())
            putString(KEY_TITLE_UNICODE, titleUnicode)
            putString(KEY_ARTIST_UNICODE, artistUnicode)
            putBoolean(KEY_RECOMMENDED, recommended)
        }
    val metadata =
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUri())
            .setExtras(extras)
            .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri("${PlaybackController.SET_SCHEME}://$id")
        .setMediaMetadata(metadata)
        .build()
}

private fun Beatmap.artworkUri(): android.net.Uri? =
    if (isLocalAudio) {
        tags.takeIf { it.startsWith("content://media/") }?.let { "$it/albumart".toUri() }
    } else {
        thumbUrl.toUri()
    }

internal fun MediaItem.toBeatmap(): Beatmap? {
    val extras = mediaMetadata.extras ?: return null
    return Beatmap(
        id = extras.getLong(PlaybackController.KEY_ID),
        title = mediaMetadata.title?.toString().orEmpty(),
        artist = mediaMetadata.artist?.toString().orEmpty(),
        mapper = extras.getString(PlaybackController.KEY_MAPPER).orEmpty(),
        status = extras.getString(PlaybackController.KEY_STATUS).orEmpty(),
        updatedAt = extras.getLong(PlaybackController.KEY_UPDATED),
        modes = extras.getIntArray(PlaybackController.KEY_MODES)?.toSet().orEmpty(),
        titleUnicode = extras.getString(KEY_TITLE_UNICODE).orEmpty(),
        artistUnicode = extras.getString(KEY_ARTIST_UNICODE).orEmpty(),
    )
}
