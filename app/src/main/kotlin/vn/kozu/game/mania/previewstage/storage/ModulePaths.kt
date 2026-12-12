package vn.kozu.game.mania.previewstage.storage

import java.io.File
import java.io.IOException
import vn.kozu.R
import vn.kozu.util.AppStrings

class ModulePaths(
    val root: File,
) {
    val downloads = File(root, "downloads")
    val songs = File(root, "songs")
    val importState = File(root, "import-state")
    val kozuDb = File(root, "kozu.db")
    val scoreDb = File(root, "score.db")

    fun songDir(songId: Long) = File(songs, songId.toString())

    fun ensureLayout() {
        for (dir in listOf(root, downloads, songs, importState)) {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
                throw IOException(
                    AppStrings.get(R.string.s_could_not_create_directory, dir.absolutePath),
                )
            }
        }

        songs
            .listFiles { f -> f.isDirectory && f.name.startsWith(TMP_PREFIX) }
            ?.forEach { it.deleteRecursively() }
    }

    companion object {
        const val TMP_PREFIX = ".tmp_"
    }
}
