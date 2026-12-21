package vn.kozu.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A user supplied font file, stored privately and validated before it is used. */
object CustomFont {
    private const val DIRECTORY = "fonts"
    private const val FILE_NAME = "custom"
    private const val MAX_BYTES = 64L * 1024L * 1024L

    class Imported(val name: String, val stamp: Long)

    fun file(context: Context): File = File(File(context.filesDir, DIRECTORY), FILE_NAME)

    fun existing(context: Context): File? = file(context).takeIf { it.isFile && it.length() > 0 }

    /** Copies [uri] into app storage. Returns null when Android cannot load the file as a font. */
    suspend fun import(context: Context, uri: Uri): Imported? =
        withContext(Dispatchers.IO) {
            val target = file(context)
            val staging = File(target.parentFile, "$FILE_NAME.tmp")
            try {
                staging.parentFile?.mkdirs()
                val copied =
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        staging.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext null
                if (copied <= 0L || copied > MAX_BYTES) return@withContext null
                if (!loadable(staging)) return@withContext null
                if (target.exists() && !target.delete()) return@withContext null
                if (!staging.renameTo(target)) return@withContext null
                Imported(displayName(context, uri), System.currentTimeMillis())
            } catch (_: Exception) {
                null
            } finally {
                if (staging.exists()) staging.delete()
            }
        }

    private fun loadable(file: File): Boolean =
        runCatching { Typeface.Builder(file).build() != null }.getOrDefault(false)

    private fun displayName(context: Context, uri: Uri): String {
        val raw =
            runCatching {
                    context.contentResolver
                        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }
                .getOrNull()
                ?: uri.lastPathSegment
                ?: "font"
        return raw.substringBeforeLast('.').ifBlank { raw }
    }

    /** True when the font has an `fvar` table, i.e. it exposes a weight axis. */
    fun isVariable(file: File): Boolean =
        runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    var base = 0L
                    if (raf.readInt() == 0x74746366) {
                        raf.skipBytes(4)
                        raf.readInt()
                        base = raf.readInt().toLong() and 0xFFFFFFFFL
                    }
                    raf.seek(base + 4)
                    val tables = raf.readUnsignedShort()
                    raf.seek(base + 12)
                    repeat(tables) {
                        if (raf.readInt() == 0x66766172) return@use true
                        raf.skipBytes(12)
                    }
                    false
                }
            }
            .getOrDefault(false)
}
