package vn.kozu.data.mirror

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.zip.ZipInputStream

class LiveAudioSession(
    private val directory: File,
    private val id: Long,
    private val isAudio: (String) -> Boolean,
) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private var file: File? = null
    private var written = 0L
    private var complete = false
    private var failure: IOException? = null

    @Volatile var cancelled = false
        private set

    var sourceId = ""
        private set

    var totalBytes = -1L
        private set

    val isUsable: Boolean
        get() = lock.withLock { !cancelled && failure == null }

    val isPublished: Boolean
        get() = lock.withLock { file != null }

    fun cancel() {
        cancelled = true
        fail(IOException("Cancelled"))
    }

    fun fail(error: IOException) {
        lock.withLock {
            if (!complete) failure = error
            changed.signalAll()
        }
    }

    fun consume(input: InputStream, source: String): File {
        directory.mkdirs()
        var declared: String? = null
        var fallback: Pair<String, File>? = null
        var current: File? = null
        val zip = ZipInputStream(input)
        try {
            while (true) {
                if (cancelled) throw InterruptedIOException("Cancelled")
                val entry = zip.nextEntry ?: break
                val name = entry.name.lowercase()
                if (declared == null && name.endsWith(".osu")) {
                    declared = declaredAudio(zip)
                    continue
                }
                if (!isAudio(name)) continue
                val wanted = declared == null || name == declared
                val threshold = if (declared == null) MIN_SONG_BYTES else MIN_START_BYTES
                val target = File.createTempFile("set-$id-", ".live.part", directory)
                current = target
                var size = 0L
                var published = false
                target.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        if (cancelled) throw InterruptedIOException("Cancelled")
                        val read = zip.read(buffer)
                        if (read < 0) break
                        size += read
                        if (size > MAX_AUDIO_BYTES) throw IOException("Audio is too large")
                        output.write(buffer, 0, read)
                        output.flush()
                        if (published) {
                            progress(size)
                        } else if (wanted && size >= threshold) {
                            published = true
                            publish(target, source, size, entry.size)
                        }
                    }
                }
                if (published || declared != null && name == declared && size > 0L) {
                    if (!published) publish(target, source, size, size)
                    return finish(target, name, size)
                }
                val best = fallback
                if (size > (best?.second?.length() ?: 0L)) {
                    best?.second?.delete()
                    fallback = name to target
                } else {
                    target.delete()
                }
                current = null
            }
            val (name, best) = fallback ?: throw IOException("No audio in archive")
            publish(best, source, best.length(), best.length())
            fallback = null
            return finish(best, name, best.length())
        } catch (error: IOException) {
            current?.delete()
            throw error
        } finally {
            fallback?.second?.takeIf { it != file }?.delete()
            zip.close()
        }
    }

    fun await(position: Long, timeoutMs: Long): Long {
        val deadline = System.currentTimeMillis() + timeoutMs
        lock.withLock {
            while (failure == null && !complete && (file == null || written <= position)) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) throw IOException("Timed out waiting for audio")
                try {
                    val _ = changed.await(remaining, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
            }
            failure?.let { throw IOException(it.message, it) }
            return written
        }
    }

    fun openForRead(): RandomAccessFile =
        lock.withLock {
            RandomAccessFile(file ?: throw IOException("Audio is not ready"), "r")
        }

    private fun publish(target: File, source: String, size: Long, total: Long) {
        lock.withLock {
            file = target
            sourceId = source
            written = size
            totalBytes = total
            changed.signalAll()
        }
    }

    private fun progress(size: Long) {
        lock.withLock {
            written = size
            changed.signalAll()
        }
    }

    private fun finish(target: File, name: String, size: Long): File {
        val extension = name.substringAfterLast('.', "mp3")
        lock.withLock {
            val final = File(directory, "$id-$sourceId.$extension")
            if (target.renameTo(final)) file = final
            written = size
            totalBytes = size
            complete = true
            changed.signalAll()
            return file ?: target
        }
    }

    private fun declaredAudio(chart: InputStream): String? {
        val text = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        while (text.size() < MAX_CHART_BYTES) {
            val read = chart.read(buffer)
            if (read < 0) break
            text.write(buffer, 0, read)
        }
        return text
            .toString(Charsets.UTF_8.name())
            .lineSequence()
            .firstOrNull { it.startsWith("AudioFilename:") }
            ?.substringAfter(':')
            ?.trim()
            ?.lowercase()
    }

    private companion object {
        const val BUFFER_BYTES = 16 * 1024
        const val MIN_START_BYTES = 64L * 1024L
        const val MIN_SONG_BYTES = 256L * 1024L
        const val MAX_AUDIO_BYTES = 64L * 1024L * 1024L
        const val MAX_CHART_BYTES = 4 * 1024 * 1024
    }
}
