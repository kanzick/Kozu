package vn.kozu.data.storage

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import vn.kozu.data.local.DownloadsStore
import vn.kozu.data.local.SettingsStore
import vn.kozu.data.mirror.StreamResolver
import vn.kozu.game.mania.previewstage.PreviewStageModule
import vn.kozu.game.mania.previewstage.storage.GameMapPruner
import vn.kozu.game.mania.previewstage.storage.ModulePaths

class CacheCleaner(
    context: Context,
    private val streams: StreamResolver,
    private val settings: SettingsStore,
    private val downloads: DownloadsStore,
) {
    private val appContext = context.applicationContext

    fun streamBytes(): Long = streams.cacheBytes()

    fun clearStreams() {
        streams.clearCache()
    }

    suspend fun cleanIfNeeded(): Boolean =
        withContext(Dispatchers.IO) {
            val current = settings.settings.first()

            streams.trimTo(current.streamCacheMb)
            if (!current.autoCleanCache) return@withContext false
            streams.trimStale(STALE_MS)
            true
        }

    suspend fun purgeTemporary() =
        withContext(Dispatchers.IO) {
            val root = appContext.cacheDir
            File(root, LEGACY_MEDIA_CACHE).deleteRecursively()
            val _ = appContext.deleteDatabase(LEGACY_MEDIA_DATABASE)
            deleteRecursivelyIfPresent(File(root, "updates"))
            val partCutoff = System.currentTimeMillis() - PART_MAX_AGE_MS
            children(root) { it.isFile && it.name.startsWith("kozu-") }.forEach(::deleteIfPresent)
            children(File(root, "background")) {
                    it.name.endsWith(".part") && it.lastModified() < partCutoff
                }
                .forEach(::deleteIfPresent)
            children(File(root, "downloads")) {
                    it.isFile && it.lastModified() < partCutoff
                }
                .forEach(::deleteIfPresent)
            children(File(root, "lazer-realm")) {
                    it.lastModified() < partCutoff
                }
                .forEach(::deleteRecursivelyIfPresent)
            purgeAbandonedDownloadStaging(System.currentTimeMillis() - STAGING_MAX_AGE_MS)
            trimDirectory(File(root, "local-art"), LOCAL_ART_LIMIT_BYTES)
            pruneGameMaps(partCutoff)
        }

    private fun pruneGameMaps(cutoff: Long) {
        val paths = ModulePaths(PreviewStageModule.defaultRootDir(appContext))
        children(paths.downloads) { it.isFile && it.lastModified() < cutoff }
            .forEach(::deleteIfPresent)
        children(paths.songs) { it.isDirectory && !it.name.startsWith(ModulePaths.TMP_PREFIX) }
            .forEach { song ->
                val _ = runCatching { GameMapPruner.prune(song) }
            }
    }

    private fun purgeAbandonedDownloadStaging(cutoff: Long) {
        val directory = downloads.locations.beatmapsDirectory()
        if (!directory.exists()) return
        val entries = directory.listFiles()
        if (entries == null) {
            Log.w(TAG, "Could not list beatmap storage to clean interrupted imports")
            return
        }
        entries
            .filter {
                it.isDirectory && STAGING_DIRECTORY.matches(it.name) && it.lastModified() < cutoff
            }
            .forEach(::deleteRecursivelyIfPresent)
    }

    private fun trimDirectory(directory: File, limitBytes: Long) {
        if (!directory.exists()) return
        val files = directory.listFiles { file -> file.isFile }?.sortedBy { it.lastModified() }
        if (files == null) {
            Log.w(TAG, "Could not list local artwork cache")
            return
        }
        if (files.isEmpty()) return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= limitBytes) break
            val size = file.length()
            if (file.delete()) total -= size
            else Log.w(TAG, "Could not remove an old local artwork cache file")
        }
    }

    private fun children(directory: File, predicate: (File) -> Boolean): List<File> {
        if (!directory.exists()) return emptyList()
        val entries = directory.listFiles { file -> predicate(file) }
        if (entries == null) {
            Log.w(TAG, "Could not list a temporary storage directory")
            return emptyList()
        }
        return entries.toList()
    }

    private fun deleteIfPresent(file: File) {
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Could not remove a stale temporary file: ${file.name}")
        }
    }

    private fun deleteRecursivelyIfPresent(file: File) {
        if (file.exists() && !file.deleteRecursively()) {
            Log.w(TAG, "Could not remove stale temporary data: ${file.name}")
        }
    }

    private companion object {
        const val TAG = "CacheCleaner"
        const val STALE_MS = 3L * 24L * 60L * 60L * 1000L
        const val PART_MAX_AGE_MS = 6L * 60L * 60L * 1000L
        const val STAGING_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        const val LOCAL_ART_LIMIT_BYTES = 16L * 1024L * 1024L
        private const val LEGACY_MEDIA_CACHE = "kozu-media3-cache"
        private const val LEGACY_MEDIA_DATABASE = "exoplayer_internal.db"
        val STAGING_DIRECTORY = Regex("[0-9]+\\.tmp")
    }
}