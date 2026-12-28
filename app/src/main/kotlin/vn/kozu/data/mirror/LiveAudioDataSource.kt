package vn.kozu.data.mirror

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.RandomAccessFile

@OptIn(UnstableApi::class)
class LiveAudioDataSource(private val streams: StreamResolver) : BaseDataSource(true) {
    private var uri: Uri? = null
    private var session: LiveAudioSession? = null
    private var file: RandomAccessFile? = null
    private var position = 0L
    private var remaining = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val id = dataSpec.uri.authority?.toLongOrNull() ?: throw IOException("Invalid audio URI")
        val active = streams.liveSession(id) ?: throw IOException("Audio download stopped")
        uri = dataSpec.uri
        session = active
        position = dataSpec.position
        val _ = active.await(position, READ_TIMEOUT_MS)
        file = active.openForRead()
        val total = active.totalBytes
        remaining =
            when {
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                total > 0L -> (total - position).coerceAtLeast(0L)
                else -> C.LENGTH_UNSET.toLong()
            }
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val active = session ?: return C.RESULT_END_OF_INPUT
        val input = file ?: return C.RESULT_END_OF_INPUT
        val available = active.await(position, READ_TIMEOUT_MS)
        if (position >= available) return C.RESULT_END_OF_INPUT
        var wanted = minOf(length.toLong(), available - position)
        if (remaining != C.LENGTH_UNSET.toLong()) wanted = minOf(wanted, remaining)
        input.seek(position)
        val read = input.read(buffer, offset, wanted.toInt())
        if (read < 0) return C.RESULT_END_OF_INPUT
        position += read
        if (remaining != C.LENGTH_UNSET.toLong()) remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val opened = file
        file = null
        session = null
        uri = null
        if (opened != null) {
            opened.close()
            transferEnded()
        }
    }

    private companion object {
        const val READ_TIMEOUT_MS = 30_000L
    }
}