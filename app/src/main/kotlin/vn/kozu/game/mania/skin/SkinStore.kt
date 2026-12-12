package vn.kozu.game.mania.skin

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.Properties
import java.util.UUID
import java.util.zip.ZipInputStream

data class SkinRecord(val id: String, val name: String)

internal class SkinSizeLimit(private val description: String) {
    private var bytes = 0L

    fun add(count: Long) {
        if (count < 0 || count > MAX_BYTES - bytes) throw IOException("$description exceeds 5 GiB")
        bytes += count
    }

    private companion object {
        const val MAX_BYTES = 5L * 1024L * 1024L * 1024L
    }
}

class SkinStore(private val root: File) {
    private val skins = File(root, "skins")
    private val selection = File(root, "selected-skin")

    fun list(): List<SkinRecord> {
        ensureDirectory(skins)
        val directories = skins.listFiles() ?: throw IOException("Cannot list skins")
        return directories
            .filter { it.isDirectory && isId(it.name) }
            .map { directory ->
                val metadata = Properties()
                File(directory, "metadata.properties").inputStream().use { metadata.load(it) }
                val name =
                    metadata.getProperty("name")?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Skin metadata is invalid: ${directory.name}")
                SkinRecord(directory.name, name)
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun selectedId(): String? {
        if (!selection.exists()) return null
        val id = selection.readText(Charsets.UTF_8).trim()
        if (!isId(id) || !File(skins, id).isDirectory) {
            throw IOException("Selected skin is unavailable: $id")
        }
        return id
    }

    fun select(id: String?) {
        ensureDirectory(root)
        if (id == null) {
            if (selection.exists() && !selection.delete())
                throw IOException("Cannot clear skin selection")
            return
        }
        if (!isId(id) || !File(skins, id).isDirectory) throw IOException("Skin is unavailable: $id")
        val temporary = File(root, ".selection-${UUID.randomUUID()}")
        try {
            temporary.writeText(id, Charsets.UTF_8)
            Files.move(temporary.toPath(), selection.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (error: Throwable) {
            if (temporary.exists() && !temporary.delete()) {
                error.addSuppressed(IOException("Cannot clean up skin selection"))
            }
            throw error
        }
    }

    fun directory(id: String): File {
        if (!isId(id)) throw IOException("Invalid skin identifier")
        val directory = File(File(skins, id), "assets")
        if (!directory.isDirectory) throw IOException("Skin is unavailable: $id")
        return directory
    }

    fun import(input: InputStream, sourceName: String): SkinRecord {
        ensureDirectory(skins)
        val id = UUID.randomUUID().toString()
        val staging = File(skins, ".import-$id")
        val installed = File(skins, id)
        if (!staging.mkdir()) throw IOException("Cannot create skin import directory")
        try {
            val assets = File(staging, "assets")
            ensureDirectory(assets)
            extract(input, assets)
            val name =
                readSkinName(assets)
                    ?: sourceName.substringBeforeLast('.').trim().ifEmpty { "Skin" }
            val metadata = Properties().apply { setProperty("name", name.take(200)) }
            File(staging, "metadata.properties").outputStream().use { metadata.store(it, null) }
            if (!staging.renameTo(installed)) throw IOException("Cannot install skin")
            return SkinRecord(id, metadata.getProperty("name"))
        } catch (error: Throwable) {
            if (staging.exists() && !staging.deleteRecursively()) {
                error.addSuppressed(IOException("Cannot clean up incomplete skin import"))
            }
            throw error
        }
    }

    private fun extract(input: InputStream, destination: File) {
        val rootPath = destination.canonicalPath + File.separator
        val names = HashSet<String>()
        var count = 0
        val expandedSize = SkinSizeLimit("Extracted skin")
        val buffer = ByteArray(32 * 1024)
        val limited = ArchiveSizeInputStream(input)
        val buffered = limited.buffered()
        ZipInputStream(buffered).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > MAX_ENTRIES)
                    throw IOException("Skin archive contains too many entries")
                val name = entry.name.replace('\\', '/')
                val parts = name.split('/')
                if (
                    name.startsWith('/') ||
                        DRIVE_PATH.containsMatchIn(name) ||
                        parts.any { it == ".." || it == "." } ||
                        name.contains('\u0000')
                )
                    throw IOException("Unsafe skin archive entry: ${entry.name}")
                val output = File(destination, name).canonicalFile
                if (!output.path.startsWith(rootPath))
                    throw IOException("Unsafe skin archive entry: ${entry.name}")
                if (entry.isDirectory) {
                    ensureDirectory(output)
                    if (zip.read(buffer) != -1)
                        throw IOException("Skin archive directory contains data: $name")
                    continue
                }
                if (!names.add(name.lowercase(Locale.ROOT)))
                    throw IOException("Duplicate skin archive entry: $name")
                ensureDirectory(
                    output.parentFile ?: throw IOException("Invalid skin archive entry: $name"),
                )
                output.outputStream().buffered().use { target ->
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        expandedSize.add(read.toLong())
                        target.write(buffer, 0, read)
                    }
                }
            }
            while (buffered.read(buffer) != -1) {}
        }
        if (count == 0) throw IOException("Skin archive contains no entries")
    }

    private class ArchiveSizeInputStream(input: InputStream) : FilterInputStream(input) {
        private val size = SkinSizeLimit("Skin archive")

        override fun read(): Int {
            val value = `in`.read()
            if (value != -1) size.add(1)
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val read = `in`.read(buffer, offset, length)
            if (read > 0) size.add(read.toLong())
            return read
        }
    }

    private fun readSkinName(assets: File): String? {
        val ini =
            assets.listFiles()?.firstOrNull {
                it.isFile && it.name.equals("skin.ini", ignoreCase = true)
            } ?: return null
        if (ini.length() > MAX_INI_BYTES) throw IOException("skin.ini is too large")
        var general = false
        ini.useLines(Charsets.UTF_8) { lines ->
            for (raw in lines) {
                val line = raw.trim().removePrefix("\uFEFF")
                if (line.startsWith("[") && line.endsWith("]")) {
                    general = line.equals("[General]", ignoreCase = true)
                } else if (
                    general &&
                        line.substringBefore(':').trim().equals("Name", ignoreCase = true) &&
                        ':' in line
                ) {
                    return line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                }
            }
        }
        return null
    }

    private fun ensureDirectory(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Cannot create directory: ${directory.path}")
        }
    }

    private fun isId(value: String): Boolean =
        try {
            UUID.fromString(value).toString() == value
        } catch (_: IllegalArgumentException) {
            false
        }

    private companion object {
        val DRIVE_PATH = Regex("^[A-Za-z]:")
        const val MAX_ENTRIES = 100_000
        const val MAX_INI_BYTES = 1024L * 1024L
    }
}
