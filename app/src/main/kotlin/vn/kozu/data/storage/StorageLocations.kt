package vn.kozu.data.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.kozu.R

data class StorageOption(
    val path: String,
    val label: String,
    val removable: Boolean,
    val freeBytes: Long,
    val totalBytes: Long,
) {
    val usedBytes: Long
        get() = (totalBytes - freeBytes).coerceAtLeast(0L)

    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

class StorageLocations(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun root(): File {
        val saved = prefs.getString(KEY_ROOT, null)
        if (saved != null) {
            val directory = File(saved)
            val usable =
                directory.isDirectory ||
                    (directory.parentFile?.isDirectory == true && directory.mkdirs())
            if (usable) return directory
        }
        return appContext.filesDir
    }

    fun beatmapsDirectory(): File = File(root(), BEATMAPS)

    fun options(): List<StorageOption> {
        val manager = appContext.getSystemService(StorageManager::class.java)
        val saved = prefs.getString(KEY_ROOT, null)
        val external = appContext.getExternalFilesDirs(null).filterNotNull()
        val internal =
            external.firstOrNull { it.path == saved && isPrimary(manager, it) }
                ?: appContext.filesDir
        val result =
            mutableListOf(
                option(internal, appContext.getString(R.string.storage_internal), false),
            )
        external.filterNot { isPrimary(manager, it) }.forEach { directory ->
            if (Environment.getExternalStorageState(directory) != Environment.MEDIA_MOUNTED)
                return@forEach
            val removable = runCatching {
                Environment.isExternalStorageRemovable(directory)
            }
                .getOrDefault(false)
            val label =
                runCatching { manager?.getStorageVolume(directory)?.getDescription(appContext) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(
                        if (removable) R.string.storage_removable else R.string.storage_device,
                    )
            result += option(directory, label, removable)
        }
        return result.distinctBy { it.path }
    }

    private fun isPrimary(manager: StorageManager?, directory: File): Boolean =
        runCatching { manager?.getStorageVolume(directory)?.isPrimary == true }
            .getOrDefault(false)

    fun current(): StorageOption {
        val root = root()
        return options().firstOrNull { it.path == root.path }
            ?: option(root, appContext.getString(R.string.storage_internal), false)
    }

    suspend fun move(target: StorageOption, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val source = beatmapsDirectory()
            val newRoot = File(target.path)
            val destination = File(newRoot, BEATMAPS)
            if (source.canonicalPath == destination.canonicalPath) return@withContext true
            val created = mutableListOf<File>()
            try {
                destination.mkdirs()
                val files = source.walkTopDown().filter { it.isFile }.toList()
                val total = files.sumOf { it.length() }.coerceAtLeast(1L)
                var copied = 0L
                for (file in files) {
                    val copy = File(destination, file.relativeTo(source).path)
                    copy.parentFile?.mkdirs()
                    file.copyTo(copy, overwrite = true)
                    created += copy
                    copied += file.length()
                    onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                }
            } catch (_: Exception) {
                created.forEach { it.delete() }
                return@withContext false
            }
            prefs.edit().putString(KEY_ROOT, newRoot.path).commit()
            source.deleteRecursively()
            true
        }

    private fun option(directory: File, label: String, removable: Boolean): StorageOption {
        val stat = runCatching { StatFs(directory.path) }.getOrNull()
        return StorageOption(
            path = directory.path,
            label = label,
            removable = removable,
            freeBytes = stat?.availableBytes ?: 0L,
            totalBytes = stat?.totalBytes ?: 0L,
        )
    }

    private companion object {
        const val PREFS = "kozu_storage"
        const val KEY_ROOT = "root"
        const val BEATMAPS = "beatmaps"
    }
}