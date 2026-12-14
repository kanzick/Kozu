package vn.kozu.data.localmusic

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.Size
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import vn.kozu.R
import vn.kozu.data.local.SettingsStore
import vn.kozu.util.AppStrings

data class LocalScanProgress(
    val running: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
)

class LocalMusicLibrary(
    context: Context,
    private val settings: SettingsStore,
) {
    private val appContext = context.applicationContext
    private val resolver
        get() = appContext.contentResolver

    private val file = File(appContext.filesDir, STORE_FILE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Mutex()
    private val writeGate = Mutex()

    private val _tracks = MutableStateFlow<List<LocalTrack>>(emptyList())
    val tracks: StateFlow<List<LocalTrack>> = _tracks.asStateFlow()

    private val _folders = MutableStateFlow<List<String>>(emptyList())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    private val _progress = MutableStateFlow(LocalScanProgress())
    val progress: StateFlow<LocalScanProgress> = _progress.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    @Volatile private var byId: Map<Long, LocalTrack> = emptyMap()

    @Volatile private var lastAutoScan = 0L

    private val missingArtwork = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    init {
        load()
    }

    fun uriFor(id: Long): Uri? = byId[id]?.contentUri

    fun trackFor(id: Long): LocalTrack? = byId[id]

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, audioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun autoScanIfNeeded() {
        val config = settings.settings.first()
        if (!config.localAutoScan || !hasPermission()) return
        val now = System.currentTimeMillis()
        if (now - lastAutoScan < AUTO_SCAN_INTERVAL_MS) return
        lastAutoScan = now
        rescan(announce = false)
    }

    suspend fun rescan(announce: Boolean = true) {
        gate.withLock {
            val startedAt = SystemClock.elapsedRealtime()
            _progress.value = LocalScanProgress(running = true)
            try {
                val config = settings.settings.first()
                val minDuration = config.localMinDurationSec * 1000L
                val previous = _tracks.value

                val device =
                    if (hasPermission() && (config.localAutoScan || announce)) {
                        withContext(Dispatchers.IO) { queryMediaStore(minDuration) }
                    } else {
                        previous.filter { it.origin == LocalTrackOrigin.DEVICE }
                    }
                val folderTracks = ArrayList<LocalTrack>()
                for (folder in _folders.value) {
                    val found = scanTree(Uri.parse(folder), minDuration)
                    folderTracks +=
                        found
                            ?: previous.filter {
                                it.origin == LocalTrackOrigin.FOLDER && it.uri.startsWith(folder)
                            }
                }
                val kept =
                    withContext(Dispatchers.IO) {
                        previous.filter {
                            it.origin == LocalTrackOrigin.FILE && isReadable(it.contentUri)
                        }
                    }
                val merged = LinkedHashMap<Long, LocalTrack>()
                (device + folderTracks + kept).forEach { merged.putIfAbsent(it.id, it) }
                publish(merged.values.toList(), _folders.value)
                if (announce) _events.tryEmit(AppStrings.get(R.string.local_scan_done, merged.size))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local music scan failed", e)
                if (announce) _events.tryEmit(AppStrings.get(R.string.local_scan_failed))
            } finally {
                try {
                    val remaining =
                        MIN_SCAN_INDICATOR_MS - (SystemClock.elapsedRealtime() - startedAt)
                    if (remaining > 0L && currentCoroutineContext().isActive) delay(remaining)
                } finally {
                    _progress.value = LocalScanProgress()
                }
            }
        }
    }

    suspend fun addFolder(tree: Uri) {
        try {
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
        val key = tree.toString()
        if (key !in _folders.value) {
            _folders.update { it + key }
            persist()
        }
        rescan(announce = true)
    }

    suspend fun removeFolder(tree: String) {
        _folders.update { it - tree }
        publish(
            _tracks.value.filterNot {
                it.origin == LocalTrackOrigin.FOLDER && it.uri.startsWith(tree)
            },
            _folders.value,
        )
    }

    suspend fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        gate.withLock {
            val startedAt = SystemClock.elapsedRealtime()
            _progress.value = LocalScanProgress(running = true, total = uris.size)
            try {
                val added =
                    withContext(Dispatchers.IO) {
                        uris.mapIndexedNotNull { index, uri ->
                            try {
                                resolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            } catch (_: Exception) {}
                            val processed = index + 1
                            if (
                                processed == 1 ||
                                    processed == uris.size ||
                                    processed % progressStep(uris.size) == 0
                            ) {
                                _progress.value =
                                    LocalScanProgress(
                                        running = true,
                                        processed = processed,
                                        total = uris.size,
                                    )
                            }
                            readTrack(uri, LocalTrackOrigin.FILE, minDurationMs = 0L)
                        }
                    }
                val merged = LinkedHashMap<Long, LocalTrack>()
                (added + _tracks.value).forEach { merged.putIfAbsent(it.id, it) }
                publish(merged.values.toList(), _folders.value)
                _events.tryEmit(AppStrings.get(R.string.local_files_added, added.size))
            } finally {
                try {
                    val remaining =
                        MIN_SCAN_INDICATOR_MS - (SystemClock.elapsedRealtime() - startedAt)
                    if (remaining > 0L && currentCoroutineContext().isActive) delay(remaining)
                } finally {
                    _progress.value = LocalScanProgress()
                }
            }
        }
    }

    suspend fun remove(ids: Set<Long>) {
        if (ids.isEmpty()) return
        publish(_tracks.value.filterNot { it.id in ids }, _folders.value)
    }

    suspend fun clear() {
        publish(emptyList(), emptyList())
    }

    private fun queryMediaStore(minDurationMs: Long): List<LocalTrack> {
        val collection =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
        val projection =
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DISPLAY_NAME,
            )
        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val result = ArrayList<LocalTrack>()
        resolver
            .query(
                collection,
                projection,
                selection,
                arrayOf(minDurationMs.toString()),
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )
            ?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idColumn)
                    val uri =
                        ContentUris.withAppendedId(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                mediaId,
                            )
                            .toString()
                    val fallback = cursor.getString(nameColumn).orEmpty().substringBeforeLast('.')
                    result +=
                        LocalTrack(
                            id = LocalTrack.idFor(uri),
                            uri = uri,
                            title = cursor.getString(titleColumn).cleanTag().ifBlank { fallback },
                            artist = cursor.getString(artistColumn).cleanTag(),
                            album = cursor.getString(albumColumn).cleanTag(),
                            durationMs = cursor.getLong(durationColumn),
                            addedAt = cursor.getLong(addedColumn) * 1000L,
                            sizeBytes = cursor.getLong(sizeColumn),
                            origin = LocalTrackOrigin.DEVICE,
                            mediaStoreId = mediaId,
                        )
                }
            }
        return result
    }

    private suspend fun scanTree(
        tree: Uri,
        minDurationMs: Long,
    ): List<LocalTrack>? =
        withContext(Dispatchers.IO) {
            val documents =
                try {
                    listAudioDocuments(tree)
                } catch (_: Exception) {
                    return@withContext null
                }
            val known = _tracks.value.associateBy { it.uri }
            _progress.value = LocalScanProgress(running = true, total = documents.size)
            val semaphore = Semaphore(METADATA_PARALLELISM)
            val counter = AtomicInteger()
            val lastProgressAt = AtomicLong(0L)
            val output = ArrayList<LocalTrack>(documents.size)

            for (start in documents.indices step SCAN_BATCH_SIZE) {
                val end = (start + SCAN_BATCH_SIZE).coerceAtMost(documents.size)
                val batch = documents.subList(start, end)
                val parsed = coroutineScope {
                    batch
                        .map { document ->
                            async {
                                semaphore.withPermit {
                                    val existing = known[document.toString()]
                                    val track =
                                        existing
                                            ?: readTrack(
                                                document,
                                                LocalTrackOrigin.FOLDER,
                                                minDurationMs,
                                            )
                                    val processed = counter.incrementAndGet()
                                    val now = SystemClock.elapsedRealtime()
                                    if (
                                        processed == 1 ||
                                            processed == documents.size ||
                                            now - lastProgressAt.get() >=
                                                PROGRESS_UPDATE_INTERVAL_MS
                                    ) {
                                        lastProgressAt.set(now)
                                        _progress.update { current ->
                                            if (
                                                current.total != documents.size ||
                                                    processed >= current.processed
                                            ) {
                                                LocalScanProgress(
                                                    running = true,
                                                    processed = processed,
                                                    total = documents.size,
                                                )
                                            } else {
                                                current
                                            }
                                        }
                                    }
                                    track
                                }
                            }
                        }
                        .awaitAll()
                }
                output +=
                    parsed.filterNotNull().filter {
                        it.durationMs <= 0L || it.durationMs >= minDurationMs
                    }
            }
            output
        }

    private fun listAudioDocuments(tree: Uri): List<Uri> {
        val found = ArrayList<Uri>()

        fun walk(
            documentId: String,
            depth: Int,
        ) {
            if (depth > MAX_DEPTH || found.size >= MAX_FILES) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
            val folders = ArrayList<String>()
            resolver
                .query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    ),
                    null,
                    null,
                    null,
                )
                ?.use { cursor ->
                    while (cursor.moveToNext() && found.size < MAX_FILES) {
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1).orEmpty()
                        val mime = cursor.getString(2).orEmpty()
                        when {
                            mime == DocumentsContract.Document.MIME_TYPE_DIR -> {
                                folders += id
                            }

                            mime.startsWith("audio/") ||
                                name.substringAfterLast('.', "").lowercase() in
                                    AUDIO_EXTENSIONS -> {
                                found += DocumentsContract.buildDocumentUriUsingTree(tree, id)
                            }
                        }
                    }
                }
            folders.forEach { walk(it, depth + 1) }
        }

        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return found
    }

    private fun readTrack(
        uri: Uri,
        origin: LocalTrackOrigin,
        minDurationMs: Long,
    ): LocalTrack? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            val duration =
                retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            if (duration in 1 until minDurationMs) return null
            val name = displayName(uri)
            val key = uri.toString()
            LocalTrack(
                id = LocalTrack.idFor(key),
                uri = key,
                title =
                    retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        .cleanTag()
                        .ifBlank { name.substringBeforeLast('.') },
                artist =
                    (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            ?: retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST,
                            ))
                        .cleanTag(),
                album =
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).cleanTag(),
                durationMs = duration,
                addedAt = System.currentTimeMillis(),
                sizeBytes = size(uri),
                origin = origin,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(TAG, "Could not read $uri", e)
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor
            ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }
        .getOrNull()
        .orEmpty()
        .ifBlank { uri.lastPathSegment.orEmpty().substringAfterLast('/') }

    private fun size(uri: Uri): Long =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
            }
        }
            .getOrNull() ?: 0L

    private fun isReadable(uri: Uri): Boolean =
        try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }

    private suspend fun publish(
        tracks: List<LocalTrack>,
        folders: List<String>,
    ) {
        byId = tracks.associateBy { it.id }
        _tracks.value = tracks
        _folders.value = folders
        persist()
    }

    private suspend fun persist() {
        withContext(Dispatchers.IO) {
            writeGate.withLock {
                val json =
                    JSONObject()
                        .put("folders", JSONArray(_folders.value))
                        .put(
                            "tracks",
                            JSONArray().also { array ->
                                _tracks.value.forEach { array.put(it.toJson()) }
                            },
                        )
                val temp = File(file.parentFile, "$STORE_FILE.tmp")
                temp.writeText(json.toString())
                if (!temp.renameTo(file)) {
                    file.writeText(json.toString())
                    temp.delete()
                }
            }
        }
    }

    private fun load() {
        try {
            if (!file.isFile) return
            val json = JSONObject(file.readText())
            val tracks = LocalTrack.parseList(json.optJSONArray("tracks"))
            val folders =
                json
                    .optJSONArray("folders")
                    ?.let { array -> List(array.length()) { array.optString(it) } }
                    .orEmpty()
            byId = tracks.associateBy { it.id }
            _tracks.value = tracks
            _folders.value = folders.filter { it.isNotBlank() }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the local music library", e)
        }
    }

    private fun String?.cleanTag(): String {
        val value = this?.trim().orEmpty()
        return if (
            value.equals("<unknown>", ignoreCase = true) ||
                value.equals("unknown", ignoreCase = true)
        )
            ""
        else value
    }

    suspend fun artworkFor(id: Long): File? =
        withContext(Dispatchers.IO) {
            val track = byId[id] ?: return@withContext null
            val directory = File(appContext.cacheDir, ART_DIRECTORY).also { it.mkdirs() }
            val target = File(directory, "$id-v3.png")
            if (target.isFile && target.length() > 0L) return@withContext target
            if (id in missingArtwork) return@withContext null
            val bitmap = loadArtwork(track)
            if (bitmap == null) {
                missingArtwork += id
                return@withContext null
            }
            try {
                val temporary = File.createTempFile("$id-v3-", ".part", directory)
                try {
                    val written =
                        temporary.outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    if (!written || temporary.length() == 0L) return@withContext null
                    if (!target.exists() && !temporary.renameTo(target)) {
                        runCatching { temporary.copyTo(target, overwrite = false) }
                            .fold(onSuccess = {}, onFailure = {})
                    }
                    target.takeIf { it.isFile && it.length() > 0L }
                } finally {
                    temporary.delete()
                }
            } catch (_: Exception) {
                target.takeIf { it.isFile && it.length() > 0L }
            } finally {
                bitmap.recycle()
            }
        }

    private fun loadArtwork(track: LocalTrack): Bitmap? {
        val retriever = MediaMetadataRetriever()
        val embedded =
            try {
                retriever.setDataSource(appContext, track.contentUri)
                retriever.embeddedPicture
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {}
            }
        embedded?.let(::decodeEmbeddedArtwork)?.let {
            return it
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && track.mediaStoreId > 0L) {
            return try {
                resolver.loadThumbnail(track.contentUri, Size(ART_SIZE, ART_SIZE), null)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun decodeEmbeddedArtwork(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > ART_MAX_DIMENSION) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            },
        )
    }

    fun launchRescan() {
        scope.launch { rescan(announce = false) }
    }

    fun launchAutoScan() {
        scope.launch { autoScanIfNeeded() }
    }

    companion object {
        private const val TAG = "LocalMusicLibrary"
        private const val STORE_FILE = "local_music.json"
        private const val ART_DIRECTORY = "local-art"
        private const val ART_SIZE = 640
        private const val ART_MAX_DIMENSION = 1600
        private const val AUTO_SCAN_INTERVAL_MS = 10L * 60L * 1000L
        private const val METADATA_PARALLELISM = 4
        private const val SCAN_BATCH_SIZE = 128
        private const val MIN_SCAN_INDICATOR_MS = 850L
        private const val PROGRESS_UPDATE_INTERVAL_MS = 120L
        private const val MAX_PROGRESS_UPDATES = 100
        private const val MAX_DEPTH = 12
        private const val MAX_FILES = 50_000
        private val AUDIO_EXTENSIONS =
            setOf(
                "mp3",
                "m4a",
                "aac",
                "flac",
                "ogg",
                "oga",
                "opus",
                "wav",
                "wma",
                "amr",
                "mka",
                "3gp",
            )

        private fun progressStep(total: Int): Int = (total / MAX_PROGRESS_UPDATES).coerceAtLeast(1)

        fun hasAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, audioPermission()) ==
                PackageManager.PERMISSION_GRANTED

        fun audioPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
    }
}
