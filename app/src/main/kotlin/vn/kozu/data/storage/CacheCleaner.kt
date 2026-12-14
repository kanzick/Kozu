package vn.kozu.data.storage

import android.content.Context
import java.io.File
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

    suspend fun purgeTemporary() =
        withContext(Dispatchers.IO) {
            val root = appContext.cacheDir
            File(root, "updates").deleteRecursively()
            root
                .listFiles { file -> file.name.startsWith("kozu-restore-") }
                ?.forEach { it.delete() }
            val partCutoff = System.currentTimeMillis() - PART_MAX_AGE_MS
            File(root, "downloads")
                .listFiles { file -> file.isFile && file.lastModified() < partCutoff }
                ?.forEach { it.delete() }
            File(root, "lazer-realm")
                .listFiles { file -> file.lastModified() < partCutoff }
                ?.forEach { it.deleteRecursively() }
            trimDirectory(File(root, "local-art"), LOCAL_ART_LIMIT_BYTES)
        }

    private fun trimDirectory(directory: File, limitBytes: Long) {
        val files = directory.listFiles { file -> file.isFile }?.sortedBy { it.lastModified() }
        if (files.isNullOrEmpty()) return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= limitBytes) break
            total -= file.length()
            file.delete()
        }
    }

    private companion object {
        const val STALE_MS = 14L * 24L * 60L * 60L * 1000L
        const val PART_MAX_AGE_MS = 6L * 60L * 60L * 1000L
        const val LOCAL_ART_LIMIT_BYTES = 48L * 1024L * 1024L
    }
}
