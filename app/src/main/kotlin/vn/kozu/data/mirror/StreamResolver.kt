package vn.kozu.data.mirror

import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Response
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.Collections
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONObject
import vn.kozu.R
import vn.kozu.data.local.DownloadsStore
import vn.kozu.data.local.SettingsStore
import vn.kozu.data.localmusic.LOCAL_AUDIO_ID_BASE
import vn.kozu.domain.model.AppSettings
import vn.kozu.domain.model.Mirror
import vn.kozu.domain.model.Mirrors
import vn.kozu.domain.model.StreamMode
import vn.kozu.util.AppStrings
import vn.kozu.util.NetworkInfo

class FullSongUnavailableException(
    message: String,
) : IOException(message)

data class ResolvedAudio(
    val uri: Uri,
    val label: String,
    val sourceId: String = "unknown",
    val requestHeaders: Map<String, String> = emptyMap(),
)

private data class ZipCandidate(
    val mirror: Mirror,
    val url: String,
    val audio: ZipEntryInfo,
)

data class ArchiveAudioSession(
    val input: java.io.InputStream,
    val expectedLength: Long,
    val temporaryFile: File,
    val cacheFile: File,
)

class StreamResolver(
    private val context: Context,
    client: OkHttpClient,
    private val downloads: DownloadsStore,
    settings: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile var localAudio: (Long) -> Uri? = { null }

    @Volatile var localArtwork: suspend (Long) -> File? = { null }

    private val probeClient =
        client
            .newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

    private val lookupClient =
        client
            .newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

    private val dataClient =
        client
            .newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()

    private val zipProbeExecutor = Executors.newCachedThreadPool { task ->
        Thread(task, "Kozu-AudioProvider").apply { isDaemon = true }
    }

    @Volatile private var current = AppSettings()

    @Volatile private var offline: Map<Long, String> = emptyMap()

    @Volatile private var preferredZipMirrorId: String? = null

    private val labels = ConcurrentHashMap<Long, String>()
    private val lastResolved = ConcurrentHashMap<Long, ResolvedAudio>()
    private val fullUrlCache = ConcurrentHashMap<Long, ResolvedAudio>()
    private val previewCache = ConcurrentHashMap<Long, ResolvedAudio>()
    private val fullMissUntil = ConcurrentHashMap<Long, Long>()
    private val failedSources = ConcurrentHashMap<Long, MutableSet<String>>()
    private val archiveCandidates = ConcurrentHashMap<String, ZipCandidate>()
    private val liveSessions = ConcurrentHashMap<Long, LiveAudioSession>()
    @Volatile private var newestLiveId = 0L

    private val streamDir = File(context.cacheDir, "stream").apply { mkdirs() }
    private val backgroundDir = File(context.cacheDir, "background")
    private val backgroundMissUntil = ConcurrentHashMap<Long, Long>()
    private val backgroundExecutor =
        Executors.newFixedThreadPool(BACKGROUND_PARALLEL) { task ->
            Thread(task, "Kozu-BackgroundProvider").apply { isDaemon = true }
        }

    init {
        scope.launch {
            settings.settings.collect { next ->
                val previous = current
                if (
                    previous.streamMode != next.streamMode ||
                        previous.disabledMirrors != next.disabledMirrors ||
                        previous.customMirrors != next.customMirrors
                ) {
                    fullUrlCache.clear()
                    previewCache.clear()
                    fullMissUntil.clear()
                    failedSources.clear()
                    lastResolved.clear()
                    liveSessions.values.forEach { it.cancel() }
                    liveSessions.clear()
                    archiveCandidates.clear()
                }
                current = next
            }
        }

        scope.launch {
            downloads.sets.collect { sets ->
                offline = sets.associate {
                    it.beatmap.id to downloads.audioPath(it).absolutePath
                }
            }
        }
    }

    fun labelFor(id: Long): String? = labels[id]

    fun cacheBytes(): Long =
        (streamDir.listFiles()?.sumOf { it.length() } ?: 0L) +
            (backgroundDir.listFiles()?.sumOf { it.length() } ?: 0L)

    fun trimTo(limitMb: Int) = prune(limitMb * STREAM_FILES_SHARE_PERCENT / 100)

    fun trimStale(maxAgeMs: Long) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        streamDir
            .listFiles { file -> file.isFile && file.lastModified() < cutoff }
            ?.forEach { it.delete() }
        backgroundDir
            .listFiles { file -> file.isFile && file.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    fun clearCache() {
        streamDir.listFiles()?.forEach { it.deleteRecursively() }
        backgroundDir.listFiles()?.forEach { it.deleteRecursively() }
        backgroundMissUntil.clear()
        fullUrlCache.clear()
        previewCache.clear()
        fullMissUntil.clear()
        failedSources.clear()
        lastResolved.clear()
        liveSessions.values.forEach { it.cancel() }
        liveSessions.clear()
        archiveCandidates.clear()
        labels.clear()
    }

    fun markCurrentSourceFailed(id: Long): Boolean {
        val resolved = lastResolved.remove(id) ?: return false
        val failed =
            failedSources.computeIfAbsent(id) {
                Collections.synchronizedSet(mutableSetOf())
            }
        failed.add(resolved.sourceId)
        fullUrlCache.remove(id)
        archiveCandidates.remove(archiveKey(id, resolved.sourceId))
        fullMissUntil.remove(id)

        if (resolved.uri.scheme == "file") {
            val path = resolved.uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.parentFile?.canonicalFile == streamDir.canonicalFile) {
                    file.delete()
                }
            }
        } else if (
            resolved.uri.scheme == ZIP_AUDIO_SCHEME || resolved.uri.scheme == LIVE_AUDIO_SCHEME
        ) {
            liveSessions.remove(id)?.cancel()
            streamDir
                .listFiles { file ->
                    file.name.startsWith("$id-${resolved.sourceId}.")
                }
                ?.forEach { it.delete() }
        }

        Log.w(TAG, "Marking ${resolved.sourceId} as failed for beatmap $id")
        return true
    }

    private val resolveLocks = ConcurrentHashMap<Long, Any>()
    private val failureReasons = ConcurrentHashMap<Long, String>()

    fun failureReason(id: Long): String? = failureReasons[id]

    fun resolve(id: Long): ResolvedAudio =
        synchronized(resolveLocks.computeIfAbsent(id) { Any() }) { resolveLocked(id) }

    private fun resolveLocked(id: Long): ResolvedAudio {
        if (id >= LOCAL_AUDIO_ID_BASE) {
            val uri =
                localAudio(id)
                    ?: throw IOException(
                        AppStrings.get(R.string.file_no_longer),
                    )
            return ResolvedAudio(uri, AppStrings.get(R.string.local_file), "local")
        }
        val settings = current
        if (settings.wifiOnlyStreaming && NetworkInfo.isMetered(context)) {
            throw IOException(AppStrings.get(R.string.streaming_set_wi))
        }

        if (settings.streamMode == StreamMode.PREVIEW) {
            previewCache[id]?.let {
                return remember(id, it)
            }
            val preview =
                preview(id, settings)
                    ?: throw IOException(
                        AppStrings.get(R.string.no_preview_source),
                    )
            previewCache[id] = preview
            return remember(id, preview)
        }

        val excluded = failedSources[id] ?: emptySet()

        if ("offline" !in excluded) {
            offline[id]?.let { path ->
                val file = File(path)
                if (file.isFile && file.length() > 0L) {
                    return remember(
                        id,
                        ResolvedAudio(
                            Uri.fromFile(file),
                            AppStrings.get(R.string.offline_full_song),
                            "offline",
                        ),
                    )
                }
            }
        }

        fullUrlCache[id]?.let { cached ->
            if (cached.sourceId !in excluded) return remember(id, cached)
        }

        cachedFile(id)?.let { file ->
            val sourceId = sourceIdFromCachedFile(id, file)
            if (sourceId !in excluded) {
                file.setLastModified(System.currentTimeMillis())
                return remember(
                    id,
                    ResolvedAudio(Uri.fromFile(file), "Cached · full song", sourceId),
                )
            }
        }

        liveSession(id)
            ?.takeIf { it.isPublished && it.sourceId !in excluded }
            ?.let { return remember(id, liveResult(id, it)) }

        val now = System.currentTimeMillis()
        val retryAt = fullMissUntil[id] ?: 0L
        if (now < retryAt) {
            val remaining = ((retryAt - now) / 1000L).coerceAtLeast(1L)
            throw FullSongUnavailableException(
                failureReasons[id] ?: AppStrings.get(R.string.full_song_sources, remaining),
            )
        }
        if (retryAt != 0L) {
            fullMissUntil.remove(id)
            failedSources.remove(id)
        }

        val full =
            fullAudio(id, settings, failedSources[id].orEmpty())
                ?: liveAudio(id, settings, failedSources[id].orEmpty())
        if (full != null) {
            fullMissUntil.remove(id)
            failureReasons.remove(id)
            previewCache.remove(id)
            if (full.uri.scheme != "file" && full.uri.scheme != LIVE_AUDIO_SCHEME) {
                fullUrlCache[id] = full
            }
            return remember(id, full)
        }

        if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
        failedSources.remove(id)
        fullMissUntil[id] = System.currentTimeMillis() + FULL_RETRY_COOLDOWN_MS
        throw FullSongUnavailableException(
            failureReasons[id] ?: AppStrings.get(R.string.full_song_unavailable),
        )
    }

    fun resolvePreview(id: Long): ResolvedAudio {
        if (id >= LOCAL_AUDIO_ID_BASE) return resolve(id)
        val settings = current
        if (settings.wifiOnlyStreaming && NetworkInfo.isMetered(context)) {
            throw IOException(AppStrings.get(R.string.streaming_set_wi))
        }
        previewCache[id]?.let {
            return remember(id, it)
        }
        val resolved =
            preview(id, settings)
                ?: throw IOException(
                    AppStrings.get(R.string.no_preview_source_available),
                )
        previewCache[id] = resolved
        return remember(id, resolved)
    }

    private fun remember(
        id: Long,
        resolved: ResolvedAudio,
    ): ResolvedAudio {
        labels[id] = resolved.label
        lastResolved[id] = resolved
        return resolved
    }

    private fun fullAudio(
        id: Long,
        settings: AppSettings,
        excluded: Set<String>,
    ): ResolvedAudio? {
        val mirrors = settings.activeMirrors.filter { it.id !in excluded }
        if (mirrors.isEmpty() && excluded.isNotEmpty()) return null

        val resolutionStartedAt = System.nanoTime()
        val tasks = ArrayList<Callable<ResolvedAudio?>>()
        val activeIds = mirrors.mapTo(mutableSetOf()) { it.id }

        if ("hinai-audio" !in excluded && "hinai" in activeIds) {
            tasks += Callable { hinaiCachedFullAudio(id) }
        }
        if ("sayobot-direct" !in excluded && "sayobot" in activeIds) {
            tasks += Callable { sayobotFull(id) }
        }

        if ("hinai-cascade" !in excluded && "hinai" in activeIds) {
            tasks += Callable { hinaiCascadeFull(id, mirrors) }
        }

        val orderedMirrors = mirrors.sortedBy {
            if (it.id == preferredZipMirrorId) 0 else 1
        }
        orderedMirrors.forEach { mirror ->
            if (mirror.id !in excluded) {
                tasks += Callable {
                    val candidate = probeZipCandidate(id, mirror) ?: return@Callable null
                    archiveCandidates[archiveKey(id, mirror.id)] = candidate
                    ResolvedAudio(
                        uri =
                            Uri.Builder()
                                .scheme(ZIP_AUDIO_SCHEME)
                                .authority(id.toString())
                                .appendQueryParameter("source", mirror.id)
                                .build(),
                        label = AppStrings.get(R.string.streaming_full_song, mirror.name),
                        sourceId = mirror.id,
                    )
                }
            }
        }

        if (tasks.isEmpty()) return null

        val completion = ExecutorCompletionService<ResolvedAudio?>(zipProbeExecutor)
        val futures = tasks.map { completion.submit(it) }
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(PLAYBACK_RESOLVE_BUDGET_MS)
        var completed = 0

        while (completed < futures.size) {
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0L) break

            val finished =
                try {
                    completion.poll(remaining, TimeUnit.NANOSECONDS) ?: break
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            completed++

            val result =
                try {
                    finished.get()
                } catch (e: Exception) {
                    Log.d(TAG, "Audio provider failed for $id: ${e.message}")
                    null
                }

            if (result != null) {
                futures.forEach { if (!it.isDone) it.cancel(true) }
                val elapsedMs =
                    TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - resolutionStartedAt,
                    )
                Log.i(
                    TAG,
                    "Resolved full song $id from ${result.sourceId} in ${elapsedMs}ms",
                )
                return result
            }
        }

        futures.forEach { if (!it.isDone) it.cancel(true) }
        val elapsedMs =
            TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - resolutionStartedAt,
            )
        Log.w(TAG, "No full-song source resolved for $id within ${elapsedMs}ms")
        return null
    }

    fun liveSession(id: Long): LiveAudioSession? = liveSessions[id]?.takeIf { it.isUsable }

    private fun liveResult(id: Long, session: LiveAudioSession): ResolvedAudio {
        val name =
            current.activeMirrors.firstOrNull { it.id == session.sourceId }?.name
                ?: session.sourceId
        return ResolvedAudio(
            Uri.Builder().scheme(LIVE_AUDIO_SCHEME).authority(id.toString()).build(),
            AppStrings.get(R.string.streaming_full_song, name),
            session.sourceId,
        )
    }

    private fun liveAudio(
        id: Long,
        settings: AppSettings,
        excluded: Set<String>,
    ): ResolvedAudio? {
        val mirrors =
            settings.activeMirrors
                .filter { it.id !in excluded }
                .sortedBy { if (it.id == preferredZipMirrorId) 0 else 1 }
        if (mirrors.isEmpty()) return null

        val previous = newestLiveId
        newestLiveId = id
        liveSessions.keys
            .filter { it != id && it != previous }
            .forEach { liveSessions.remove(it)?.cancel() }
        val session = LiveAudioSession(streamDir, id, RemoteZip::isAudio)
        liveSessions.put(id, session)?.cancel()
        zipProbeExecutor.execute { downloadInto(session, id, mirrors) }
        return try {
            val _ = session.await(0L, LIVE_START_TIMEOUT_MS)
            liveResult(id, session)
        } catch (e: IOException) {
            Log.w(TAG, "Live audio did not start for $id", e)
            session.cancel()
            liveSessions.remove(id, session)
            null
        }
    }

    private fun downloadInto(
        session: LiveAudioSession,
        id: Long,
        mirrors: List<Mirror>,
    ) {
        val failures = ArrayList<String>()
        var pending = mirrors
        while (pending.isNotEmpty() && !session.cancelled) {
            val batch = pending.take(LIVE_RACE_SIZE)
            val opened = openFirst(id, batch, failures)
            if (opened == null) {
                pending = pending.drop(batch.size)
                continue
            }
            val (mirror, response) = opened
            try {
                response.use {
                    val _ = session.consume(it.body.byteStream(), mirror.id)
                }
                preferredZipMirrorId = mirror.id
                prune(current.streamCacheMb * STREAM_FILES_SHARE_PERCENT / 100)
                return
            } catch (e: Exception) {
                Log.w(TAG, "${mirror.name} live download failed for $id", e)
                failures += "${mirror.name}: ${e.message ?: e.javaClass.simpleName}"
                if (session.isPublished) break
                pending = pending - mirror
            }
        }
        val reason =
            (listOf(AppStrings.get(R.string.full_song_unavailable)) + failures)
                .joinToString("\n")
        if (!session.cancelled) failureReasons[id] = reason
        session.fail(IOException(reason))
    }

    private fun openFirst(
        id: Long,
        mirrors: List<Mirror>,
        failures: MutableList<String>,
    ): Pair<Mirror, Response>? {
        val won = AtomicBoolean(false)
        val calls =
            mirrors.map { mirror ->
                val request =
                    Request.Builder()
                        .url(mirror.downloadFor(id))
                        .header("User-Agent", USER_AGENT)
                        .apply {
                            if (mirror.referer.isNotBlank()) header("Referer", mirror.referer)
                        }
                        .build()
                mirror to dataClient.newCall(request)
            }
        val completion = ExecutorCompletionService<Pair<Mirror, Response>?>(zipProbeExecutor)
        calls.forEach { (mirror, call) ->
            val _ =
                completion.submit {
                    var response: Response? = null
                    try {
                        val opened = call.execute()
                        response = opened
                        if (!opened.isSuccessful) throw IOException("HTTP ${opened.code}")
                        val magic = opened.body.source().peek()
                        if (!magic.request(2L) || magic.readByte() != 'P'.code.toByte()) {
                            throw IOException("Not a beatmap archive")
                        }
                        if (won.compareAndSet(false, true)) {
                            response = null
                            mirror to opened
                        } else {
                            null
                        }
                    } catch (e: Exception) {
                        if (!won.get()) {
                            synchronized(failures) {
                                failures += "${mirror.name}: ${e.message ?: e.javaClass.simpleName}"
                            }
                        }
                        null
                    } finally {
                        response?.close()
                    }
                }
        }
        repeat(calls.size) {
            val result = completion.take().get()
            if (result != null) {
                calls.filter { it.first != result.first }.forEach { it.second.cancel() }
                return result
            }
        }
        return null
    }

    private fun declaredAudio(chart: InputStream): String? =
        chart.bufferedReader().useLines { lines ->
            lines.firstOrNull { it.startsWith("AudioFilename:") }?.substringAfter(':')?.trim()
        }

    private fun archiveKey(
        id: Long,
        sourceId: String,
    ): String = "$id:$sourceId"

    fun openArchiveAudio(
        id: Long,
        sourceId: String,
    ): ArchiveAudioSession {
        val candidate =
            archiveCandidates[archiveKey(id, sourceId)]
                ?: throw IOException(
                    AppStrings.get(R.string.archive_source_expired),
                )

        val source =
            HttpRangeSource(
                dataClient,
                candidate.url,
                candidate.mirror.referer,
            )
        val input = RemoteZip.openEntryStream(source, candidate.audio)
        val extension =
            candidate.audio.name.substringAfterLast('.', "mp3").lowercase().ifBlank { "mp3" }
        val temporary = File(streamDir, "$id-$sourceId.stream.part")
        val target = File(streamDir, "$id-$sourceId.$extension")
        temporary.parentFile?.mkdirs()
        temporary.delete()

        return ArchiveAudioSession(
            input = input,
            expectedLength = candidate.audio.uncompressedSize,
            temporaryFile = temporary,
            cacheFile = target,
        )
    }

    fun completeArchiveAudio(
        id: Long,
        sourceId: String,
        temporary: File,
        target: File,
        bytesWritten: Long,
        expectedLength: Long,
    ): Boolean {
        if (
            expectedLength <= 0L ||
                bytesWritten != expectedLength ||
                temporary.length() != expectedLength ||
                !isAudioFile(temporary)
        ) {
            temporary.delete()
            return false
        }

        if (target.exists()) target.delete()
        if (!temporary.renameTo(target)) {
            temporary.delete()
            return false
        }

        target.setLastModified(System.currentTimeMillis())
        preferredZipMirrorId = sourceId
        if (fullUrlCache[id]?.uri?.scheme == ZIP_AUDIO_SCHEME) fullUrlCache.remove(id)
        prune(current.streamCacheMb * STREAM_FILES_SHARE_PERCENT / 100)
        Log.i(TAG, "Full song $id cached after streaming from $sourceId")
        return true
    }

    private fun hinaiCachedFullAudio(id: Long): ResolvedAudio? {
        return try {
            val request =
                Request.Builder()
                    .url("https://mirror.hinamizawa.ai/v3/osu/music/song/$id")
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()

            val metadata =
                lookupClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return null
                    response.peekBody(MAX_METADATA_BYTES).string()
                }
            if (metadata.isBlank()) return null

            val root = JSONObject(metadata)
            val song = root.optJSONObject("song") ?: root.optJSONObject("data") ?: root
            if (!song.optBoolean("audio_cached", false)) return null

            val url = "https://mirror.hinamizawa.ai/v3/osu/music/audio/$id"

            ResolvedAudio(
                url.toUri(),
                AppStrings.get(R.string.hinai_cached_full),
                "hinai-audio",
            )
        } catch (e: Exception) {
            Log.d(TAG, "Hinai has no verified cached full audio for $id: ${e.message}")
            null
        }
    }

    private fun sayobotFull(id: Long): ResolvedAudio? {
        return try {
            val request =
                Request.Builder()
                    .url("https://api.sayobot.cn/v2/beatmapinfo?K=$id&T=0")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()

            val body =
                lookupClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return null
                    response.peekBody(MAX_METADATA_BYTES).string()
                }

            val list =
                JSONObject(body).optJSONObject("data")?.optJSONArray("bid_data") ?: return null

            val audio =
                (0 until list.length())
                    .asSequence()
                    .mapNotNull { list.optJSONObject(it)?.optString("audio") }
                    .firstOrNull { it.isNotBlank() && it != "null" } ?: return null

            val url = "https://dl.sayobot.cn/beatmaps/files/$id/${Uri.encode(audio)}"

            if (!probeAudio(url, "")) return null
            ResolvedAudio(
                url.toUri(),
                AppStrings.get(R.string.sayobot_full_song),
                "sayobot-direct",
            )
        } catch (e: Exception) {
            Log.d(TAG, "Sayobot direct audio unavailable for $id: ${e.message}")
            null
        }
    }

    private fun hinaiCascadeFull(
        id: Long,
        activeMirrors: List<Mirror>,
    ): ResolvedAudio? {
        return try {
            val request =
                Request.Builder()
                    .url("https://mirror.hinamizawa.ai/d/$id?no_video=true")
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()

            val json =
                lookupClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return null
                    response.peekBody(MAX_METADATA_BYTES).string()
                }
            if (json.isBlank()) return null

            val root = JSONObject(json)
            if (!root.optBoolean("success", false)) return null
            val url =
                root.optString("download_url").takeIf { it.startsWith("https://") } ?: return null
            val reportedSource = root.optString("source").lowercase()
            val sourceId =
                when (reportedSource) {
                    "osu.direct",
                    "osu!direct",
                    "osudirect" -> "osudirect"
                    "nekoha" -> "nekoha"
                    "lisek",
                    "mirria" -> "mirria"
                    "osudl",
                    "osu!dl" -> "osudl"
                    "catboy",
                    "mino" -> "catboy"
                    "sayobot" -> "sayobot"
                    "beatconnect" -> "beatconnect"
                    "hinai",
                    "local" -> "hinai"
                    else -> return null
                }
            if (sourceId in failedSources[id].orEmpty()) return null
            val mirror = activeMirrors.firstOrNull { it.id == sourceId } ?: return null
            val candidate = probeZipCandidate(id, mirror, url) ?: return null
            archiveCandidates[archiveKey(id, sourceId)] = candidate

            ResolvedAudio(
                uri =
                    Uri.Builder()
                        .scheme(ZIP_AUDIO_SCHEME)
                        .authority(id.toString())
                        .appendQueryParameter("source", sourceId)
                        .build(),
                label = AppStrings.get(R.string.full_song, mirror.name),
                sourceId = sourceId,
            )
        } catch (e: Exception) {
            Log.d(TAG, "Hinai cascade could not select a stream for $id: ${e.message}")
            null
        }
    }

    private fun probeZipCandidate(
        id: Long,
        mirror: Mirror,
    ): ZipCandidate? = probeZipCandidate(id, mirror, mirror.downloadFor(id))

    private fun probeZipCandidate(
        id: Long,
        mirror: Mirror,
        url: String,
    ): ZipCandidate? {
        return try {
            val source = HttpRangeSource(probeClient, url, mirror.referer)
            val entries = RemoteZip.readEntries(source)
            val declared =
                entries
                    .takeIf { list -> list.count { RemoteZip.isAudio(it.name) } > 1 }
                    ?.firstOrNull { it.name.endsWith(".osu", ignoreCase = true) }
                    ?.let { chart ->
                        runCatching {
                            declaredAudio(RemoteZip.openEntryStream(source, chart))
                        }
                            .getOrNull()
                    }
            val audio = RemoteZip.pickAudio(entries, declared) ?: return null
            if (audio.compressedSize <= 0L || audio.uncompressedSize <= 0L) return null
            ZipCandidate(mirror, url, audio)
        } catch (e: Exception) {
            Log.d(TAG, "${mirror.name} range probe failed for $id: ${e.message}")
            null
        }
    }

    private fun isAudioFile(file: File): Boolean {
        if (!file.isFile || file.length() < 4L) return false
        val bytes = ByteArray(16)
        val count =
            try {
                file.inputStream().use { it.read(bytes) }
            } catch (_: IOException) {
                return false
            }
        return hasAudioSignature(bytes, count)
    }

    private fun preview(
        id: Long,
        settings: AppSettings,
    ): ResolvedAudio? {
        val official = Mirrors.OFFICIAL_PREVIEW.replace("{id}", id.toString())
        if (probeAudio(official, "")) {
            return ResolvedAudio(
                official.toUri(),
                AppStrings.get(R.string.preview_osu),
                "osu-preview",
            )
        }

        for (mirror in settings.activeMirrors) {
            val url = mirror.previewFor(id) ?: continue
            if (probeAudio(url, mirror.referer)) {
                val headers =
                    mirror.referer
                        .takeIf { it.isNotBlank() }
                        ?.let { mapOf("Referer" to it) }
                        .orEmpty()
                return ResolvedAudio(
                    url.toUri(),
                    AppStrings.get(R.string.preview, mirror.name),
                    "preview:${mirror.id}",
                    headers,
                )
            }
        }
        return null
    }

    private fun cachedFile(id: Long): File? =
        streamDir
            .listFiles { file ->
                (file.name.startsWith("$id-") || file.name.startsWith("$id.")) &&
                    !file.name.endsWith(".part") &&
                    !file.name.endsWith(".osz")
            }
            ?.firstOrNull { it.isFile && it.length() > 0L }

    private fun sourceIdFromCachedFile(
        id: Long,
        file: File,
    ): String {
        val prefix = "$id-"
        return if (file.name.startsWith(prefix)) {
            file.name.removePrefix(prefix).substringBeforeLast('.')
        } else {
            "zip-cache"
        }
    }

    suspend fun resolveBackground(
        id: Long,
        allowRemote: Boolean,
    ): File? =
        withContext(Dispatchers.IO) {
            if (id >= LOCAL_AUDIO_ID_BASE) return@withContext localArtwork(id)
            try {
                downloads.find(id)?.let { set ->
                    if (set.backgroundFile.isNotBlank()) {
                        val local = File(downloads.folder(id), set.backgroundFile)
                        if (local.isFile && local.length() > 0L) return@withContext local
                    }
                }
                val cached = File(backgroundDir, "$id-v2.img")
                if (cached.isFile && isImageFile(cached)) {
                    cached.setLastModified(System.currentTimeMillis())
                    return@withContext cached
                }
                File(backgroundDir, "$id.img").delete()
                if (!allowRemote) return@withContext null
                val now = System.currentTimeMillis()
                if ((backgroundMissUntil[id] ?: 0L) > now) return@withContext null
                val fetched = fetchBackground(id, cached)
                if (fetched == null) backgroundMissUntil[id] = now + BACKGROUND_MISS_COOLDOWN_MS
                fetched
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.d(TAG, "Background lookup failed for $id: ${e.message}")
                null
            }
        }

    private fun fetchBackground(
        id: Long,
        target: File,
    ): File? {
        if (current.activeMirrors.any { it.id == "hinai" }) {
            fetchHinaiBackground(id, target)?.let {
                return it
            }
        }
        val known =
            archiveCandidates.entries
                .filter { it.key.startsWith("$id:") }
                .map { it.value.mirror to it.value.url }
        val others = current.activeMirrors.map { it to it.downloadFor(id) }
        val jobs = LinkedHashMap<String, Mirror>()
        (known + others).forEach { (mirror, url) -> if (url !in jobs) jobs[url] = mirror }
        if (jobs.isEmpty()) return null

        val lock = Any()
        val winner = AtomicReference<File?>(null)
        val completion = ExecutorCompletionService<File?>(backgroundExecutor)
        val futures = jobs.map { (url, mirror) ->
            completion.submit(
                Callable {
                    try {
                        val probe = HttpRangeSource(probeClient, url, mirror.referer)
                        val entries = RemoteZip.readEntries(probe)
                        val image = pickBackgroundEntry(entries, probe) ?: return@Callable null
                        if (
                            image.compressedSize <= 0L ||
                                image.uncompressedSize > BACKGROUND_MAX_BYTES
                        ) {
                            return@Callable null
                        }

                        synchronized(lock) {
                            winner.get()?.let {
                                return@Callable it
                            }
                            val file = downloadBackgroundEntry(id, mirror, url, image, target)
                            if (file != null) {
                                winner.set(file)
                                Log.i(TAG, "Background for $id came from ${mirror.name}")
                            }
                            file
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "${mirror.name} background failed for $id: ${e.message}")
                        null
                    }
                },
            )
        }

        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(BACKGROUND_BUDGET_MS)
        var completed = 0
        while (completed < futures.size) {
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0L) break
            val finished =
                try {
                    completion.poll(remaining, TimeUnit.NANOSECONDS) ?: break
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            completed++
            val file =
                try {
                    finished.get()
                } catch (e: Exception) {
                    null
                }
            if (file != null) {
                futures.forEach { if (!it.isDone) it.cancel(true) }
                return file
            }
        }
        futures.forEach { if (!it.isDone) it.cancel(true) }
        Log.w(TAG, "No mirror could provide the background of $id")
        return null
    }

    private fun fetchHinaiBackground(
        id: Long,
        target: File,
    ): File? {
        backgroundDir.mkdirs()
        val endpoints =
            listOf(
                "https://mirror.hinamizawa.ai/v3/osu/beatmaps/bg/$id",
                "https://mirror.hinamizawa.ai/api/v2/josu/bg/$id",
            )
        for (endpoint in endpoints) {
            val temporary = File.createTempFile("$id-hinai-", ".part", backgroundDir)
            try {
                val request =
                    Request.Builder()
                        .url(endpoint)
                        .header("Accept", "image/*")
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()
                val downloaded =
                    dataClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use false
                        writeBackgroundImage(response.body, temporary)
                    }
                if (!downloaded) continue
                if (target.isFile && isImageFile(target)) return target
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
                if (isImageFile(target)) {
                    shrinkBackground(target)
                    target.setLastModified(System.currentTimeMillis())
                    Log.i(TAG, "Background for $id came from Hinai")
                    pruneBackgrounds()
                    return target
                }
                target.delete()
            } catch (e: Exception) {
                Log.d(TAG, "Hinai background failed for $id: ${e.message}")
            } finally {
                temporary.delete()
            }
        }
        return null
    }

    private fun writeBackgroundImage(
        body: ResponseBody,
        target: File,
    ): Boolean {
        if (body.contentType()?.type != "image") return false
        val length = body.contentLength()
        if (length == 0L || length > BACKGROUND_MAX_BYTES) return false
        body.byteStream().use { input ->
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                var valid = true
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    total += count
                    if (total > BACKGROUND_MAX_BYTES) {
                        valid = false
                        break
                    }
                    output.write(buffer, 0, count)
                }
                if (!valid) target.delete()
            }
        }
        return target.isFile && target.length() <= BACKGROUND_MAX_BYTES && isImageFile(target)
    }

    private fun isImageFile(file: File): Boolean {
        if (!file.isFile || file.length() < 128L) return false
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth > 0 && options.outHeight > 0
    }

    private fun downloadBackgroundEntry(
        id: Long,
        mirror: Mirror,
        url: String,
        image: ZipEntryInfo,
        target: File,
    ): File? {
        backgroundDir.mkdirs()
        val temporary = File.createTempFile("$id-archive-", ".part", backgroundDir)
        try {
            RemoteZip.extract(HttpRangeSource(dataClient, url, mirror.referer), image, temporary)
            if (!isImageFile(temporary)) return null
            if (target.isFile && isImageFile(target)) return target
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
            }
            shrinkBackground(target)
            pruneBackgrounds()
            return target.takeIf(::isImageFile)
        } finally {
            temporary.delete()
        }
    }

    private fun shrinkBackground(file: File) {
        try {
            if (!file.isFile) return
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return
            if (file.length() <= BACKGROUND_KEEP_BYTES && longest <= BACKGROUND_MAX_EDGE) return

            var sample = 1
            while (longest / (sample * 2) >= BACKGROUND_MAX_EDGE) sample *= 2
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, decode) ?: return
            val edge = maxOf(bitmap.width, bitmap.height)
            val scaled =
                if (edge > BACKGROUND_MAX_EDGE) {
                    val ratio = BACKGROUND_MAX_EDGE.toFloat() / edge
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * ratio).toInt().coerceAtLeast(1),
                        (bitmap.height * ratio).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    bitmap
                }
            val temporary = File(file.parentFile, file.name + ".shrink")
            val written =
                temporary.outputStream().buffered().use { output ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, BACKGROUND_JPEG_QUALITY, output)
                }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            if (written && temporary.length() > 0L && temporary.length() < file.length()) {
                if (!temporary.renameTo(file)) temporary.copyTo(file, overwrite = true)
            }
            temporary.delete()
        } catch (_: Exception) {} catch (_: OutOfMemoryError) {}
    }

    private fun pickBackgroundEntry(
        entries: List<ZipEntryInfo>,
        source: RangeSource,
    ): ZipEntryInfo? {
        val images = entries.filter {
            it.uncompressedSize > 0L &&
                it.name.substringAfterLast('.', "").lowercase() in BACKGROUND_EXTENSIONS
        }
        if (images.isEmpty()) return null

        val declared = declaredBackground(entries, source)?.replace('\\', '/')?.lowercase()
        if (!declared.isNullOrBlank()) {
            val fileName = declared.substringAfterLast('/')
            images
                .firstOrNull { it.name.replace('\\', '/').lowercase() == declared }
                ?.let {
                    return it
                }
            images
                .firstOrNull {
                    it.name.replace('\\', '/').lowercase().substringAfterLast('/') == fileName
                }
                ?.let {
                    return it
                }
        }
        return images.maxByOrNull { it.uncompressedSize }
    }

    private fun declaredBackground(
        entries: List<ZipEntryInfo>,
        source: RangeSource,
    ): String? {
        val osu =
            entries.firstOrNull {
                it.name.endsWith(".osu", ignoreCase = true) &&
                    it.uncompressedSize in 1L..BACKGROUND_OSU_MAX_BYTES
            } ?: return null
        return try {
            val text =
                RemoteZip.openEntryStream(source, osu).use { input ->
                    val output =
                        ByteArrayOutputStream(minOf(BACKGROUND_OSU_MAX_BYTES.toInt(), 64 * 1024))
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > BACKGROUND_OSU_MAX_BYTES)
                            throw IOException(
                                AppStrings.get(R.string.beatmap_metadata_entry),
                            )
                        output.write(buffer, 0, count)
                    }
                    String(output.toByteArray(), Charsets.UTF_8)
                }
            BACKGROUND_EVENT.find(text)?.groupValues?.get(1)
        } catch (e: Exception) {
            null
        }
    }

    private fun pruneBackgrounds() {
        val files =
            backgroundDir
                .listFiles { file -> !file.name.endsWith(".part") }
                ?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= BACKGROUND_CACHE_LIMIT_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    private fun prune(limitMb: Int) {
        val limit = (if (limitMb <= 0) 40 else limitMb) * 1024L * 1024L
        val staleCutoff = System.currentTimeMillis() - STALE_PART_MS
        streamDir
            .listFiles { file -> file.name.endsWith(".part") && file.lastModified() < staleCutoff }
            ?.forEach { it.delete() }
        val files =
            streamDir
                .listFiles { file ->
                    !file.name.endsWith(".part") && !file.name.endsWith(".osz")
                }
                ?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        files.forEachIndexed { index, file ->
            total += file.length()
            if (index >= MAX_KEPT_SONGS || total > limit) file.delete()
        }
        pruneBackgrounds()
    }

    companion object {
        private const val TAG = "StreamResolver"
        private const val USER_AGENT = "Kozu/2.5 (Android; https://github.com/kanzick/Kozu)"
        const val ZIP_AUDIO_SCHEME = "kozu-zipaudio"
        private const val PLAYBACK_RESOLVE_BUDGET_MS = 5_000L
        const val LIVE_AUDIO_SCHEME = "kozu-live"
        private const val LIVE_START_TIMEOUT_MS = 45_000L
        private const val LIVE_RACE_SIZE = 4
        private const val FULL_RETRY_COOLDOWN_MS = 12_000L
        private const val BACKGROUND_PARALLEL = 3
        private const val BACKGROUND_BUDGET_MS = 20_000L
        private const val BACKGROUND_MISS_COOLDOWN_MS = 120_000L
        private const val BACKGROUND_MAX_BYTES = 6L * 1024L * 1024L
        private const val STREAM_FILES_SHARE_PERCENT = 70
        private const val MAX_METADATA_BYTES = 512L * 1024L
        private const val BACKGROUND_OSU_MAX_BYTES = 2L * 1024L * 1024L
        private const val BACKGROUND_CACHE_LIMIT_BYTES = 4L * 1024L * 1024L
        private const val BACKGROUND_KEEP_BYTES = 260L * 1024L
        private const val BACKGROUND_MAX_EDGE = 1280
        private const val BACKGROUND_JPEG_QUALITY = 80
        private const val STALE_PART_MS = 30L * 60L * 1000L
        private const val MAX_KEPT_SONGS = 2
        private val BACKGROUND_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private val BACKGROUND_EVENT =
            Regex("(?m)^\\s*(?:0|Background)\\s*,\\s*0\\s*,\\s*\"([^\"]+)\"")

        fun probeAudio(
            client: OkHttpClient,
            url: String,
            referer: String,
        ): Boolean {
            return try {
                val builder =
                    Request.Builder()
                        .url(url)
                        .header("Range", "bytes=0-15")
                        .header("Accept", "audio/*, application/octet-stream, */*")
                if (referer.isNotBlank()) builder.header("Referer", referer)

                client.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) return false
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (
                        contentType.contains("text/html") ||
                            contentType.contains("application/json") ||
                            contentType.startsWith("text/")
                    ) {
                        return false
                    }

                    val body = response.body
                    val prefix = ByteArray(16)
                    val count =
                        body.byteStream().use { input ->
                            var total = 0
                            while (total < prefix.size) {
                                val read = input.read(prefix, total, prefix.size - total)
                                if (read < 0) break
                                total += read
                            }
                            total
                        }
                    if (count < 4) return false

                    hasAudioSignature(prefix, count)
                }
            } catch (_: IOException) {
                false
            }
        }

        private fun hasAudioSignature(
            bytes: ByteArray,
            count: Int,
        ): Boolean {
            if (count < 4) return false

            fun ascii(
                value: String,
                offset: Int = 0,
            ): Boolean {
                if (count < offset + value.length) return false
                return value.indices.all { bytes[offset + it].toInt().toChar() == value[it] }
            }

            if (ascii("ID3") || ascii("OggS") || ascii("fLaC") || ascii("RIFF")) return true
            if (ascii("ftyp", 4)) return true
            val first = bytes[0].toInt() and 0xFF
            val second = bytes[1].toInt() and 0xFF
            return first == 0xFF && (second and 0xE0) == 0xE0
        }
    }

    private fun probeAudio(
        url: String,
        referer: String,
    ): Boolean = probeAudio(probeClient, url, referer)
}