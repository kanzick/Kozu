package vn.kozu.data.storage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import vn.kozu.data.local.SettingsStore
import vn.kozu.data.mirror.StreamResolver
import vn.kozu.player.PlaybackService

class CacheCleaner(
    context: Context,
    private val streams: StreamResolver,
    private val settings: SettingsStore,
) {
    private val appContext = context.applicationContext

    fun streamBytes(): Long = streams.cacheBytes() + PlaybackService.mediaCacheBytes(appContext)

    fun clearStreams() {
        streams.clearCache()
        PlaybackService.clearMediaCache(appContext)
    }

    suspend fun cleanIfNeeded(): Boolean =
        withContext(Dispatchers.IO) {
            val current = settings.settings.first()

            streams.trimTo(current.streamCacheMb)
            if (!current.autoCleanCache) return@withContext false
            streams.trimStale(STALE_MS)
            PlaybackService.trimStaleMedia()
            true
        }

    private companion object {
        const val STALE_MS = 14L * 24L * 60L * 60L * 1000L
    }
}
