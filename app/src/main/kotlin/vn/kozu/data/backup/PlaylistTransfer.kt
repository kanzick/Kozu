package vn.kozu.data.backup

import java.util.Locale
import kotlinx.coroutines.flow.first
import vn.kozu.data.local.DownloadsStore
import vn.kozu.data.local.PlaylistStore
import vn.kozu.data.localmusic.LocalMusicLibrary
import vn.kozu.data.repository.BeatmapRepository
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.ImportSource
import vn.kozu.domain.model.Playlist

data class TransferEntry(
    val playlist: String,
    val title: String,
    val artist: String,
    val beatmapId: Long = 0L,
)

data class TransferResult(val playlists: Int, val matched: Int, val unmatched: Int)

object PlaylistTransfer {
    private val csvHeader = listOf("Playlist", "Beatmap ID", "Title", "Artist", "Mapper")

    fun exportCsv(playlists: List<Playlist>): String = buildString {
        appendLine(csvHeader.joinToString(","))
        playlists.forEach { playlist ->
            playlist.tracks.forEach { track ->
                appendLine(
                    listOf(
                            playlist.name,
                            track.id.toString(),
                            track.title,
                            track.artist,
                            track.mapper,
                        )
                        .joinToString(",") { csvEscape(it) },
                )
            }
        }
    }

    fun parseM3u(text: String, playlistName: String): List<TransferEntry> {
        val entries = mutableListOf<TransferEntry>()
        var pendingTitle: String? = null
        var pendingArtist = ""
        text
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                when {
                    line.startsWith("#EXTINF", ignoreCase = true) -> {
                        val label = line.substringAfter(',', "").trim()
                        val split = label.split(" - ", limit = 2)
                        if (split.size == 2) {
                            pendingArtist = split[0].trim()
                            pendingTitle = split[1].trim()
                        } else {
                            pendingArtist = ""
                            pendingTitle = label
                        }
                    }

                    line.startsWith("#") -> Unit

                    else -> {
                        val title =
                            pendingTitle?.takeIf { it.isNotBlank() }
                                ?: line
                                    .substringAfterLast('/')
                                    .substringAfterLast('\\')
                                    .substringBeforeLast('.')
                        entries += TransferEntry(playlistName, title, pendingArtist)
                        pendingTitle = null
                        pendingArtist = ""
                    }
                }
            }
        return entries
    }

    fun parseCsv(text: String, fallbackName: String): List<TransferEntry> {
        val rows = parseRows(text).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        fun column(vararg names: String): Int = header.indexOfFirst { it in names }
        val title = column("title", "track name", "track", "name", "song")
        val artist = column("artist", "artist name(s)", "artist name", "artists")
        val playlist = column("playlist", "playlist name")
        val id = column("beatmap id", "beatmapset id", "id", "set id")
        if (title < 0) return emptyList()
        return rows.drop(1).mapNotNull { row ->
            val name = row.getOrNull(title)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            TransferEntry(
                playlist = row.getOrNull(playlist)?.trim().orEmpty().ifBlank { fallbackName },
                title = name,
                artist = row.getOrNull(artist)?.trim().orEmpty().substringBefore(';').trim(),
                beatmapId = row.getOrNull(id)?.trim()?.toLongOrNull() ?: 0L,
            )
        }
    }

    suspend fun import(
        entries: List<TransferEntry>,
        source: ImportSource,
        catalog: BeatmapRepository,
        downloads: DownloadsStore,
        localMusic: LocalMusicLibrary,
        playlists: PlaylistStore,
        onProgress: (Float) -> Unit,
    ): TransferResult {
        val library =
            if (source == ImportSource.CATALOG_ONLY) {
                emptyList()
            } else {
                downloads.sets.first().map { it.beatmap } +
                    localMusic.tracks.value.map { it.toBeatmap() }
            }
        val cache = HashMap<String, Beatmap?>()
        var matched = 0
        var unmatched = 0
        val grouped = entries.groupBy { it.playlist }
        var done = 0
        for ((name, items) in grouped) {
            val resolved = mutableListOf<Beatmap>()
            for (entry in items) {
                val key = normalize(entry.title) + "|" + normalize(entry.artist)
                val beatmap =
                    if (entry.beatmapId > 0L) {
                        Beatmap(entry.beatmapId, entry.title, entry.artist)
                    } else {
                        cache.getOrPut(key) { resolve(entry, source, library, catalog) }
                    }
                if (beatmap != null) {
                    matched++
                    if (resolved.none { it.id == beatmap.id }) resolved += beatmap
                } else {
                    unmatched++
                }
                done++
                onProgress(done.toFloat() / entries.size)
            }
            if (resolved.isNotEmpty()) {
                val id = playlists.create(name, resolved.first())
                resolved.drop(1).forEach { playlists.addTrack(id, it) }
            }
        }
        return TransferResult(grouped.size, matched, unmatched)
    }

    private suspend fun resolve(
        entry: TransferEntry,
        source: ImportSource,
        library: List<Beatmap>,
        catalog: BeatmapRepository,
    ): Beatmap? {
        val title = normalize(entry.title)
        val artist = normalize(entry.artist)
        fun fits(candidate: Beatmap): Boolean {
            val candidateTitle = normalize(candidate.title)
            val titleMatch =
                candidateTitle == title ||
                    candidateTitle.contains(title) ||
                    title.contains(candidateTitle)
            val candidateArtist = normalize(candidate.artist)
            val artistMatch =
                artist.isBlank() ||
                    candidateArtist.contains(artist) ||
                    artist.contains(candidateArtist)
            return titleMatch && artistMatch
        }
        if (source != ImportSource.CATALOG_ONLY) {
            library
                .firstOrNull { fits(it) }
                ?.let {
                    return it
                }
            if (source == ImportSource.LIBRARY_ONLY) return null
        }
        val query = listOf(entry.artist, entry.title).filter { it.isNotBlank() }.joinToString(" ")
        return runCatching { catalog.search(query).items.firstOrNull { fits(it) } }.getOrNull()
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun csvEscape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    private fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var index = 0
        val source = text.removePrefix("\uFEFF")
        while (index < source.length) {
            val char = source[index]
            when {
                quoted && char == '"' && source.getOrNull(index + 1) == '"' -> {
                    cell.append('"')
                    index++
                }

                char == '"' -> quoted = !quoted

                !quoted && char == ',' -> {
                    row += cell.toString()
                    cell.clear()
                }

                !quoted && (char == '\n' || char == '\r') -> {
                    if (char == '\r' && source.getOrNull(index + 1) == '\n') index++
                    row += cell.toString()
                    cell.clear()
                    rows += row
                    row = mutableListOf()
                }

                else -> cell.append(char)
            }
            index++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row += cell.toString()
            rows += row
        }
        return rows
    }
}
