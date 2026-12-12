package vn.kozu.game.mania.previewstage.osu

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipInputStream
import vn.kozu.R
import vn.kozu.util.AppStrings

object OszExtractor {
    private val DRIVE_PATH = Regex("""^[A-Za-z]:($|/)""")

    fun extract(
        osz: File,
        dest: File,
        maxBytes: Long = 1L shl 30,
    ): Int =
        try {
            extractWith(osz, dest, maxBytes, Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            extractWith(osz, dest, maxBytes, Charset.forName("ISO-8859-1"))
        }

    private fun extractWith(
        osz: File,
        dest: File,
        maxBytes: Long,
        charset: Charset,
    ): Int {
        if (dest.exists()) dest.deleteRecursively()
        if (!dest.mkdirs())
            throw IOException(
                AppStrings.get(R.string.s_could_not_create_extraction_folder, dest.path),
            )
        val destRoot = dest.canonicalFile
        val rootPrefix = destRoot.path + File.separator

        var files = 0
        var total = 0L
        val buffer = ByteArray(64 * 1024)

        ZipInputStream(FileInputStream(osz).buffered(), charset).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.isEmpty()) continue
                if (name.startsWith('/') || DRIVE_PATH.matches(name)) {
                    throw IOException(
                        AppStrings.get(R.string.s_archive_entry_is_not_a_relative_path, entry.name),
                    )
                }

                val out = File(destRoot, name).canonicalFile
                if (!out.path.startsWith(rootPrefix)) {
                    if (entry.isDirectory && out == destRoot) continue
                    throw IOException(
                        AppStrings.get(R.string.s_unsafe_archive_entry_was_rejected, entry.name),
                    )
                }
                if (entry.isDirectory) {
                    if (!out.isDirectory && !out.mkdirs() && !out.isDirectory) {
                        throw IOException(
                            AppStrings.get(
                                R.string.s_could_not_create_extraction_folder_2,
                                out.path,
                            ),
                        )
                    }
                    continue
                }
                out.parentFile?.mkdirs()
                out.outputStream().buffered().use { os ->
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes)
                            throw IOException(
                                AppStrings.get(
                                    R.string.s_the_extracted_archive_exceeds_the_byte,
                                    maxBytes,
                                ),
                            )
                        os.write(buffer, 0, n)
                    }
                }
                files++
            }
        }
        return files
    }
}
