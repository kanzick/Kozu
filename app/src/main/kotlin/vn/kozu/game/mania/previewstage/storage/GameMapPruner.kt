package vn.kozu.game.mania.previewstage.storage

import java.io.File
import vn.kozu.game.mania.previewstage.osu.FileResolver
import vn.kozu.game.mania.previewstage.osu.OsuParser

object GameMapPruner {
    private val unusedExtensions =
        setOf("mp4", "avi", "flv", "mov", "wmv", "mkv", "webm", "m4v", "mpg", "mpeg", "osb")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "bmp", "webp", "gif")
    private const val MAX_CHART_BYTES = 8L * 1024L * 1024L

    fun prune(songDir: File): Long {
        val files = songDir.walkTopDown().filter { it.isFile }.toList()
        val charts = files.filter { it.extension.equals("osu", ignoreCase = true) }
        val backgrounds = HashSet<String>()
        var readable = charts.isNotEmpty()
        for (chart in charts) {
            val name =
                runCatching {
                        require(chart.length() <= MAX_CHART_BYTES)
                        OsuParser.parse(chart.readText(Charsets.UTF_8)).backgroundFilename
                    }
                    .onFailure { readable = false }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: continue
            val image = FileResolver.resolve(chart.parentFile ?: songDir, name)
            if (image == null) readable = false else backgrounds.add(image.canonicalPath)
        }
        var freed = 0L
        for (file in files) {
            val extension = file.extension.lowercase()
            val unused =
                extension in unusedExtensions ||
                    readable && extension in imageExtensions && file.canonicalPath !in backgrounds
            val size = file.length()
            if (unused && file.delete()) freed += size
        }
        return freed
    }
}
