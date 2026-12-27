package vn.kozu.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import vn.kozu.R
import vn.kozu.data.local.DownloadedSet
import vn.kozu.data.local.DownloadsStore
import vn.kozu.data.local.HistoryStore
import vn.kozu.data.local.SettingsStore
import vn.kozu.data.remote.osu.OsuAuth
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.Mirrors
import vn.kozu.util.AppStrings
import vn.kozu.util.NetworkInfo

sealed interface DownloadStatus {
    data object Queued : DownloadStatus

    data class Running(
        val progress: Float,
        val source: String,
    ) : DownloadStatus

    data class Failed(
        val message: String,
    ) : DownloadStatus
}

private data class Source(
    val name: String,
    val url: String,
    val referer: String = "",
    val authorization: String = "",
)

class DownloadManager(
    private val context: Context,
    private val client: OkHttpClient,
    private val settings: SettingsStore,
    private val store: DownloadsStore,
    private val auth: OsuAuth,
    private val history: HistoryStore? = null,
) {
    private companion object {
        const val BYTES_PER_MB = 1024L * 1024L
        const val MAX_ARCHIVE_DOWNLOAD_BYTES = 2L * 1024L * 1024L * 1024L
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(2)
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val titles = ConcurrentHashMap<Long, String>()

    private val _status = MutableStateFlow<Map<Long, DownloadStatus>>(emptyMap())
    val status: StateFlow<Map<Long, DownloadStatus>> = _status.asStateFlow()

    fun titleOf(id: Long): String = titles[id].orEmpty()

    fun enqueue(
        beatmap: Beatmap,
        force: Boolean = false,
    ) {
        if (jobs[beatmap.id]?.isActive == true) return
        titles[beatmap.id] = beatmap.title
        setStatus(beatmap.id, DownloadStatus.Queued)
        startService()
        jobs[beatmap.id] = scope.launch {
            semaphore.withPermit { execute(beatmap, force) }
        }
    }

    fun enqueueAll(beatmaps: List<Beatmap>) {
        beatmaps.forEach { enqueue(it) }
    }

    suspend fun downloadArchive(
        beatmap: Beatmap,
        destination: File,
        onProgress: (Float) -> Unit = {},
    ): File =
        withContext(Dispatchers.IO) {
            val current = settings.settings.first()
            if (current.wifiOnlyDownloads && NetworkInfo.isMetered(appContext)) {
                throw IOException(AppStrings.get(R.string.downloads_limited_wi))
            }

            val sources =
                buildSources(
                    current.activeMirrors.map { mirror ->
                        Source(
                            name = mirror.name,
                            url = mirror.downloadFor(beatmap.id),
                            referer = mirror.referer,
                        )
                    },
                    beatmap.id,
                )
            if (sources.isEmpty()) throw IOException(AppStrings.get(R.string.no_download_source))

            val parent =
                destination.parentFile
                    ?: throw IOException(
                        AppStrings.get(R.string.download_folder_unavailable),
                    )
            if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
                throw IOException(AppStrings.get(R.string.not_create_download))
            }
            val temp = File(parent, ".${destination.name}.part")
            var lastError: Exception? = null

            try {
                for (source in sources) {
                    currentCoroutineContext().ensureActive()
                    try {
                        fetch(source, temp, onProgress)
                        if (!OszExtractor.isZip(temp)) {
                            throw IOException(
                                AppStrings.get(R.string.invalid_osz_response),
                            )
                        }
                        if (destination.exists() && !destination.delete()) {
                            throw IOException(
                                AppStrings.get(R.string.not_replace_existing_beatmap),
                            )
                        }
                        if (!temp.renameTo(destination)) {
                            throw IOException(
                                AppStrings.get(R.string.not_save_beatmap),
                            )
                        }
                        onProgress(1f)
                        return@withContext destination
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e
                        temp.delete()
                    }
                }
                throw IOException(
                    AppStrings.get(
                        R.string.err_could_not_download,
                        beatmap.title,
                        lastError?.message ?: AppStrings.get(R.string.all_sources_failed_lc),
                    ),
                    lastError,
                )
            } finally {
                temp.delete()
            }
        }

    private fun isEssential(
        set: DownloadedSet,
        relative: String,
    ): Boolean {
        val name = relative.replace('\\', '/').lowercase()
        return name == set.audioFile.replace('\\', '/').lowercase() ||
            name == set.backgroundFile.replace('\\', '/').lowercase() ||
            name.endsWith(".osu")
    }

    private fun extraFiles(set: DownloadedSet): List<File> {
        val root = store.folder(set.beatmap.id)
        if (!root.isDirectory) return emptyList()
        return root
            .walkTopDown()
            .filter { it.isFile && !isEssential(set, it.relativeTo(root).path) }
            .toList()
    }

    private fun backgroundOf(set: DownloadedSet): File? =
        set.backgroundFile
            .takeIf { it.isNotBlank() }
            ?.let { File(store.folder(set.beatmap.id), it) }
            ?.takeIf { it.isFile }

    suspend fun slimmableBytes(): Long =
        withContext(Dispatchers.IO) {
            store.sets.first().sumOf { set ->
                val background = backgroundOf(set)?.length() ?: 0L
                extraFiles(set).sumOf { it.length() } +
                    (background - BackgroundCompressor.THRESHOLD_BYTES).coerceAtLeast(0L)
            }
        }

    suspend fun slimDownloads(): Long =
        withContext(Dispatchers.IO) {
            var freed = 0L
            val sizes = HashMap<Long, Long>()
            for (set in store.sets.first()) {
                val extras = extraFiles(set)
                val saved = backgroundOf(set)?.let(BackgroundCompressor::compress) ?: 0L
                if (extras.isEmpty() && saved == 0L) continue
                freed += saved
                extras.forEach { file ->
                    freed += file.length()
                    file.delete()
                }
                val root = store.folder(set.beatmap.id)
                root
                    .walkBottomUp()
                    .filter { it.isDirectory && it != root && it.list().isNullOrEmpty() }
                    .toList()
                    .forEach { it.delete() }
                sizes[set.beatmap.id] =
                    root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            if (sizes.isNotEmpty()) store.updateSizes(sizes)
            freed
        }

    fun cancel(id: Long) {
        jobs.remove(id)?.cancel()
        clearStatus(id)
    }

    fun dismiss(id: Long) = clearStatus(id)

    suspend fun delete(id: Long) {
        cancel(id)
        store.remove(id)
        store.folder(id).deleteRecursively()
    }

    suspend fun deleteAll() {
        jobs.keys.toList().forEach { cancel(it) }
        val ids = store.sets.first().map { it.beatmap.id }
        store.clear()
        ids.forEach { store.folder(it).deleteRecursively() }
    }

    private suspend fun execute(
        beatmap: Beatmap,
        force: Boolean,
    ) {
        val id = beatmap.id
        try {
            val existing = store.find(id)
            if (!force && existing != null && !existing.outdated) {
                clearStatus(id)
                return
            }

            val current = settings.settings.first()
            if (current.wifiOnlyDownloads && NetworkInfo.isMetered(appContext)) {
                fail(id, AppStrings.get(R.string.waiting_wi_fi))
                return
            }

            val sources =
                buildSources(
                    current.activeMirrors.map { mirror ->
                        Source(
                            name = mirror.name,
                            url = mirror.downloadFor(id),
                            referer = mirror.referer,
                        )
                    },
                    id,
                )

            if (sources.isEmpty()) {
                fail(id, AppStrings.get(R.string.no_download_source))
                return
            }

            val temp = File(appContext.cacheDir, "downloads/$id.osz.part")
            temp.parentFile?.mkdirs()
            var usedSource = ""
            var lastError = AppStrings.get(R.string.all_download_sources_failed)

            for (source in sources) {
                currentCoroutineContext().ensureActive()
                setStatus(id, DownloadStatus.Running(0f, source.name))
                try {
                    fetch(source, temp) { progress ->
                        setStatus(id, DownloadStatus.Running(progress, source.name))
                    }

                    if (!OszExtractor.isZip(temp)) {
                        throw IOException(
                            AppStrings.get(R.string.invalid_osz_response),
                        )
                    }

                    usedSource = source.name
                    break
                } catch (e: CancellationException) {
                    temp.delete()
                    throw e
                } catch (e: Exception) {
                    lastError =
                        "${source.name}: ${e.message ?: AppStrings.get(R.string.download_failed_lc)}"
                    temp.delete()
                }
            }

            if (usedSource.isEmpty()) {
                fail(id, lastError)
                return
            }

            setStatus(id, DownloadStatus.Running(1f, AppStrings.get(R.string.extracting)))
            try {
                installArchive(beatmap, temp, usedSource)
            } finally {
                temp.delete()
            }

            clearStatus(id)
        } catch (e: CancellationException) {
            clearStatus(id)
            throw e
        } catch (e: Exception) {
            fail(id, e.message ?: AppStrings.get(R.string.download_failed))
        } finally {
            jobs.remove(id)
        }
    }

    suspend fun installArchive(
        beatmap: Beatmap,
        archive: File,
        source: String,
    ): DownloadedSet =
        withContext(Dispatchers.IO) {
            val id = beatmap.id
            val current = settings.settings.first()
            val destination = store.folder(id)
            val staging = File(destination.parentFile, "$id.tmp")
            staging.deleteRecursively()

            val maxExtractBytes =
                if (current.downloadLimitMb > 0) {
                    current.downloadLimitMb.toLong() * BYTES_PER_MB
                } else {
                    2L * 1024L * 1024L * 1024L
                }
            val result =
                try {
                    val extracted =
                        OszExtractor.extract(
                            archive,
                            staging,
                            current.keepFullBeatmap,
                            maxExtractBytes,
                        )
                    val saved =
                        if (current.keepFullBeatmap || extracted.backgroundFile.isEmpty()) 0L
                        else
                            BackgroundCompressor.compress(
                                File(staging, extracted.backgroundFile),
                            )
                    extracted.copy(sizeBytes = extracted.sizeBytes - saved)
                } catch (e: Exception) {
                    staging.deleteRecursively()
                    throw e
                }
            if (!reserveSpace(id, result.sizeBytes, current.downloadLimitMb)) {
                staging.deleteRecursively()
                throw IOException(
                    AppStrings.get(
                        R.string.not_enough_room,
                        formatLimit(current.downloadLimitMb),
                    ),
                )
            }
            destination.deleteRecursively()
            if (!staging.renameTo(destination)) {
                staging.deleteRecursively()
                throw IOException(AppStrings.get(R.string.not_store_beatmap))
            }
            val set =
                DownloadedSet(
                    beatmap = beatmap,
                    audioFile = result.audioFile,
                    backgroundFile = result.backgroundFile,
                    sizeBytes = result.sizeBytes,
                    downloadedAt = System.currentTimeMillis(),
                    source = source,
                )
            store.upsert(set)
            set
        }

    private suspend fun reserveSpace(
        id: Long,
        needed: Long,
        limitMb: Int,
    ): Boolean {
        if (limitMb <= 0) return true
        val limit = limitMb * BYTES_PER_MB
        if (needed > limit) return false
        val others = store.sets.first().filter { it.beatmap.id != id }
        var used = others.sumOf { it.sizeBytes }
        if (used + needed <= limit) return true

        val lastPlayed =
            history
                ?.snapshot()
                ?.events
                .orEmpty()
                .groupBy { it.beatmapId }
                .mapValues { entry -> entry.value.maxOf { it.at } }
        for (candidate in others.sortedBy { lastPlayed[it.beatmap.id] ?: it.downloadedAt }) {
            if (used + needed <= limit) break
            store.remove(candidate.beatmap.id)
            store.folder(candidate.beatmap.id).deleteRecursively()
            used -= candidate.sizeBytes
        }
        return used + needed <= limit
    }

    private fun formatLimit(limitMb: Int): String =
        if (limitMb >= 1024 && limitMb % 1024 == 0) "${limitMb / 1024} GB" else "$limitMb MB"

    private suspend fun buildSources(
        mirrors: List<Source>,
        setId: Long,
    ): List<Source> {
        val sources = ArrayList<Source>(mirrors.size + 1)

        val userToken =
            try {
                auth.userBearer()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

        if (!userToken.isNullOrBlank()) {
            sources +=
                Source(
                    name = AppStrings.get(R.string.osu_official),
                    url = Mirrors.OFFICIAL_DOWNLOAD.replace("{id}", setId.toString()),
                    authorization = "Bearer $userToken",
                )
        }

        sources.addAll(mirrors)
        return sources
    }

    private suspend fun fetch(
        source: Source,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        val builder =
            Request.Builder()
                .url(source.url)
                .header("Accept", "application/octet-stream, application/zip, */*")
                .header("User-Agent", "Kozu-Android")

        if (source.referer.isNotBlank()) {
            builder.header("Referer", source.referer)
        }
        if (source.authorization.isNotBlank()) {
            builder.header("Authorization", source.authorization)
        }

        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(AppStrings.get(R.string.http, response.code))
            }

            val type = response.header("Content-Type").orEmpty().lowercase()
            if (type.contains("text/html") || type.contains("json")) {
                throw IOException("Unexpected response type: $type")
            }

            val body = response.body
            val total = body.contentLength()
            if (total > MAX_ARCHIVE_DOWNLOAD_BYTES) {
                throw IOException(AppStrings.get(R.string.beatmap_archive_exceeds))
            }
            var read = 0L
            var lastReport = 0L

            body.byteStream().use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break

                        if (count.toLong() > MAX_ARCHIVE_DOWNLOAD_BYTES - read) {
                            throw IOException(
                                AppStrings.get(R.string.beatmap_archive_exceeds),
                            )
                        }
                        output.write(buffer, 0, count)
                        read += count

                        val now = System.currentTimeMillis()
                        if (now - lastReport > 150L) {
                            lastReport = now
                            val progress =
                                if (total > 0L) {
                                    (read.toFloat() / total).coerceIn(0f, 0.97f)
                                } else {
                                    -1f
                                }
                            onProgress(progress)
                        }
                    }
                }
            }

            if (read == 0L) {
                throw IOException(AppStrings.get(R.string.server_returned_empty))
            }
        }
    }

    private fun fail(
        id: Long,
        message: String,
    ) {
        setStatus(id, DownloadStatus.Failed(message))
    }

    private fun setStatus(
        id: Long,
        status: DownloadStatus,
    ) {
        _status.update { it + (id to status) }
    }

    private fun clearStatus(id: Long) {
        _status.update { it - id }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, DownloadService::class.java),
            )
        } catch (_: Exception) {}
    }
}