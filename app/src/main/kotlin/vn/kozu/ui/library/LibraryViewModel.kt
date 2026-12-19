package vn.kozu.ui.library

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.download.DownloadStatus
import vn.kozu.data.local.DownloadedSet
import vn.kozu.data.localmusic.LocalScanProgress
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.Playlist
import vn.kozu.ui.containerFactory

enum class LibraryTab(
    val key: String,
    @param:StringRes val labelRes: Int,
) {
    SONGS("songs", R.string.songs),
    LIKED("liked", R.string.liked),
    PLAYLISTS("playlists", R.string.playlists),
    DOWNLOADS("downloads", R.string.downloads),
    LOCAL("local", R.string.local_music),
    ARTISTS("artists", R.string.artists),
    MAPPERS("mappers", R.string.mappers),
    ALBUMS("albums", R.string.albums),
}

data class LibraryGroup(
    val key: String,
    val name: String,
    val tracks: List<Beatmap>,
)

enum class LibrarySort(
    val key: String,
    @param:StringRes val labelRes: Int,
) {
    RECENT("recent", R.string.date_added),
    TITLE("title", R.string.title),
    ARTIST("artist", R.string.artist),
    MAPPER("mapper", R.string.mapper),
    CUSTOM("custom", R.string.custom);

    companion object {
        fun fromKey(key: String): LibrarySort = entries.firstOrNull { it.key == key } ?: RECENT
    }
}

data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.SONGS,
    val tabOrder: List<LibraryTab> = LibraryTab.entries.toList(),
    val sort: LibrarySort = LibrarySort.RECENT,
    val ascending: Boolean = false,
    val grid: Boolean = false,
    val liked: List<Beatmap> = emptyList(),
    val songs: List<Beatmap> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val openedPlaylist: Playlist? = null,
    val downloads: List<DownloadedSet> = emptyList(),
    val queue: Map<Long, DownloadStatus> = emptyMap(),
    val queueTitles: Map<Long, String> = emptyMap(),
    val downloadedBytes: Long = 0L,
    val customOrders: Map<String, List<Long>> = emptyMap(),
    val local: List<Beatmap> = emptyList(),
    val localFolders: List<String> = emptyList(),
    val localProgress: LocalScanProgress = LocalScanProgress(),
    val allTracks: List<Beatmap> = emptyList(),
    val artists: List<LibraryGroup> = emptyList(),
    val mappers: List<LibraryGroup> = emptyList(),
    val albums: List<LibraryGroup> = emptyList(),
    val openedGroup: LibraryGroup? = null,
)

private fun <T> applyCustomOrder(
    items: List<T>,
    ids: List<Long>?,
    idOf: (T) -> Long,
): List<T> {
    if (items.size < 2 || ids.isNullOrEmpty()) return items
    val byId = items.associateBy(idOf)
    val orderedIds = ids.toHashSet()
    return buildList(items.size) {
        ids.forEach { id -> byId[id]?.let(::add) }
        items.filterNot { idOf(it) in orderedIds }.forEach(::add)
    }
}

class LibraryViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val tab = MutableStateFlow(LibraryTab.SONGS)
    private val sort = MutableStateFlow(LibrarySort.RECENT)
    private val grid =
        container.settings.settings
            .map { it.libraryGrid }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val ascending = MutableStateFlow(false)
    private val openedId = MutableStateFlow<String?>(null)
    private val openedGroupKey = MutableStateFlow<Pair<LibraryTab, String>?>(null)
    private val localCustomOrders = MutableStateFlow<Map<String, List<Long>>>(emptyMap())
    private val customOrders =
        combine(container.settings.libraryCustomOrders, localCustomOrders) { saved, pending ->
            saved + pending
        }
    private val libraryOrderSaveJobs = mutableMapOf<String, Job>()
    private val playlistOrderSaveJobs = mutableMapOf<String, Job>()
    private val tabOrder = MutableStateFlow<List<LibraryTab>>(LibraryTab.entries.toList())
    val syncing: StateFlow<Boolean> = container.sync.running
    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    init {
        viewModelScope.launch {
            container.settings.libraryTabOrder.collect { keys ->
                val ordered = keys.mapNotNull { key ->
                    LibraryTab.entries.firstOrNull { it.key == key }
                }
                tabOrder.value = (ordered + LibraryTab.entries.toList()).distinct()
            }
        }
        viewModelScope.launch {
            container.settings.librarySortPreferences.collect { (mode, isAscending) ->
                sort.value = LibrarySort.fromKey(mode)
                ascending.value = isAscending
            }
        }
    }

    private val prefs =
        combine(tab, sort, grid, openedId, ascending) { t, s, g, o, a ->
            arrayOf<Any?>(t, s, g, o, a)
        }

    private val downloadState =
        combine(container.downloadsStore.sets, container.downloads.status) { sets, status ->
            sets to status
        }

    private val stableRecentTracks =
        container.history.history
            .map { it.recent }
            .scan(emptyList<Beatmap>()) { previous, latest ->
                if (previous.isEmpty()) {
                    latest
                } else {
                    val latestById = latest.associateBy { it.id }
                    val retainedIds = previous.mapNotNull { old ->
                        old.id.takeIf(latestById::containsKey)
                    }
                    val retainedSet = retainedIds.toHashSet()
                    val newlySeenIds = latest.map { it.id }.filterNot(retainedSet::contains)
                    (retainedIds + newlySeenIds).mapNotNull(latestById::get)
                }
            }

    private val localState =
        combine(
            container.localMusic.tracks,
            container.localMusic.folders,
            container.localMusic.progress,
        ) { tracks, folders, progress ->
            Triple(tracks, folders, progress)
        }

    private val baseUi =
        combine(
            prefs,
            container.favorites.favorites,
            stableRecentTracks,
            container.playlists.playlists,
            combine(downloadState, localState) { downloads, local -> downloads to local },
        ) { p, favorites, recentTracks, playlists, combined ->
            val downloaded = combined.first
            val local = combined.second
            val currentSort = p[1] as LibrarySort
            val asc = p[4] as Boolean
            LibraryUiState(
                tab = p[0] as LibraryTab,
                sort = currentSort,
                ascending = asc,
                grid = p[2] as Boolean,
                liked = sortBeatmaps(favorites, currentSort, asc),
                songs = sortBeatmaps(recentTracks, currentSort, asc),
                playlists = playlists,
                openedPlaylist = playlists.firstOrNull { it.id == p[3] },
                downloads = sortDownloadedSets(downloaded.first, currentSort, asc),
                queue = downloaded.second,
                queueTitles =
                    downloaded.second.keys.associateWith { container.downloads.titleOf(it) },
                downloadedBytes = downloaded.first.sumOf { it.sizeBytes },
                local = sortBeatmaps(local.first.map { it.toBeatmap() }, currentSort, asc),
                localFolders = local.second,
                localProgress = local.third,
            )
        }

    val ui: StateFlow<LibraryUiState> =
        combine(baseUi, tabOrder, customOrders, openedGroupKey) {
                state,
                orderedTabs,
                customOrders,
                groupKey ->
                val customSongs =
                    if (state.sort == LibrarySort.CUSTOM)
                        applyCustomOrder(state.songs, customOrders["songs"]) { it.id }
                    else state.songs
                val customLiked =
                    if (state.sort == LibrarySort.CUSTOM)
                        applyCustomOrder(state.liked, customOrders["liked"]) { it.id }
                    else state.liked
                val customLocal =
                    if (state.sort == LibrarySort.CUSTOM)
                        applyCustomOrder(state.local, customOrders["local"]) { it.id }
                    else state.local
                val customDownloads =
                    if (state.sort == LibrarySort.CUSTOM) {
                        applyCustomOrder(state.downloads, customOrders["downloads"]) {
                            it.beatmap.id
                        }
                    } else {
                        state.downloads
                    }
                val everything =
                    (customSongs + customLiked + customDownloads.map { it.beatmap } + customLocal)
                        .distinctBy { it.id }
                val artists =
                    groupTracks(everything, state.sort, state.ascending) { it.artist }
                val mappers =
                    groupTracks(everything, state.sort, state.ascending) { it.mapper }
                val albums =
                    groupTracks(everything, state.sort, state.ascending) { it.source }
                val opened =
                    groupKey?.let { (tab, key) ->
                        when (tab) {
                            LibraryTab.ARTISTS -> artists
                            LibraryTab.MAPPERS -> mappers
                            LibraryTab.ALBUMS -> albums
                            else -> emptyList()
                        }.firstOrNull { it.key == key }
                    }
                state.copy(
                    tabOrder = orderedTabs,
                    songs = customSongs,
                    liked = customLiked,
                    local = customLocal,
                    downloads = customDownloads,
                    customOrders = customOrders,
                    allTracks = everything,
                    artists = artists,
                    mappers = mappers,
                    albums = albums,
                    openedGroup = opened,
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun selectTab(value: LibraryTab) {
        openedGroupKey.value = null
        tab.update { value }
    }

    fun openGroup(tab: LibraryTab, key: String) {
        openedGroupKey.value = tab to key
    }

    fun closeGroup() {
        openedGroupKey.value = null
    }

    fun saveTabOrder(order: List<LibraryTab>) {
        val normalized = (order.distinct() + LibraryTab.entries.toList()).distinct()
        tabOrder.value = normalized
        viewModelScope.launch {
            container.settings.setLibraryTabOrder(normalized.map { it.key })
        }
    }

    fun syncLibrary() = viewModelScope.launch {
        if (container.sync.running.value) return@launch
        _syncError.value = null
        try {
            container.sync.run()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _syncError.value = container.appContext.getString(R.string.library_refresh_failed)
        }
    }

    fun rescanLocal() = viewModelScope.launch {
        if (container.localMusic.progress.value.running) return@launch
        container.localMusic.rescan(announce = true)
    }

    fun addLocalFolder(tree: android.net.Uri) = viewModelScope.launch {
        container.localMusic.addFolder(tree)
    }

    fun addLocalFiles(uris: List<android.net.Uri>) = viewModelScope.launch {
        container.localMusic.addFiles(uris)
    }

    fun removeLocalFolder(folder: String) = viewModelScope.launch {
        container.localMusic.removeFolder(folder)
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun selectSort(value: LibrarySort) {
        sort.value = value
        viewModelScope.launch {
            container.settings.setLibrarySortPreferences(value.key, ascending.value)
        }
    }

    fun reorderTracks(
        tab: LibraryTab,
        orderedIds: List<Long>,
        playlistId: String? = null,
    ) {
        val normalized = orderedIds.filter { it > 0L }.distinct()
        if (normalized.isEmpty()) return
        if (sort.value != LibrarySort.CUSTOM) {
            sort.value = LibrarySort.CUSTOM
            val keepAscending = ascending.value
            viewModelScope.launch {
                container.settings.setLibrarySortPreferences(LibrarySort.CUSTOM.key, keepAscending)
            }
        }
        when (tab) {
            LibraryTab.SONGS,
            LibraryTab.LIKED,
            LibraryTab.DOWNLOADS,
            LibraryTab.LOCAL -> {
                localCustomOrders.update { it + (tab.key to normalized) }
                libraryOrderSaveJobs[tab.key]?.cancel()
                libraryOrderSaveJobs[tab.key] = viewModelScope.launch {
                    delay(160L)
                    container.settings.setLibraryCustomOrder(tab.key, normalized)
                }
            }

            LibraryTab.ARTISTS,
            LibraryTab.MAPPERS,
            LibraryTab.ALBUMS -> Unit

            LibraryTab.PLAYLISTS -> {
                val id = playlistId ?: return
                playlistOrderSaveJobs[id]?.cancel()
                playlistOrderSaveJobs[id] = viewModelScope.launch {
                    delay(160L)
                    container.playlists.reorderTracks(id, normalized)
                }
            }
        }
    }

    fun toggleGrid() = viewModelScope.launch { container.settings.setLibraryGrid(!grid.value) }

    fun toggleDirection() {
        val next = !ascending.value
        ascending.value = next
        viewModelScope.launch {
            container.settings.setLibrarySortPreferences(sort.value.key, next)
        }
    }

    fun openPlaylist(id: String) = openedId.update { id }

    fun closePlaylist() = openedId.update { null }

    fun createPlaylist(name: String) = viewModelScope.launch { container.playlists.create(name) }

    fun renamePlaylist(
        id: String,
        name: String,
    ) = viewModelScope.launch { container.playlists.rename(id, name) }

    fun deletePlaylist(id: String) = viewModelScope.launch {
        container.playlists.delete(id)
        if (openedId.value == id) openedId.update { null }
    }

    fun deleteDownload(id: Long) = viewModelScope.launch { container.downloads.delete(id) }

    fun dismissDownload(id: Long) = container.downloads.dismiss(id)

    fun cancelDownload(id: Long) = container.downloads.cancel(id)

    fun removeFromPlaylist(
        playlistId: String,
        beatmapId: Long,
    ) = viewModelScope.launch { container.playlists.removeTrack(playlistId, beatmapId) }

    private fun groupTracks(
        items: List<Beatmap>,
        sort: LibrarySort,
        ascending: Boolean,
        selector: (Beatmap) -> String,
    ): List<LibraryGroup> {
        val groups = LinkedHashMap<String, MutableList<Beatmap>>()
        val names = HashMap<String, String>()
        items.forEach { beatmap ->
            val name = selector(beatmap).trim()
            if (name.isEmpty()) return@forEach
            val key = name.lowercase()
            names.putIfAbsent(key, name)
            groups.getOrPut(key) { mutableListOf() }.add(beatmap)
        }
        val list = groups.map { (key, tracks) -> LibraryGroup(key, names.getValue(key), tracks) }
        val sorted =
            when (sort) {
                LibrarySort.RECENT,
                LibrarySort.CUSTOM -> list
                else -> list.sortedBy { it.name.lowercase() }
            }
        val reverse =
            when (sort) {
                LibrarySort.RECENT -> ascending
                LibrarySort.CUSTOM -> false
                else -> !ascending
            }
        return if (reverse) sorted.reversed() else sorted
    }

    private fun sortBeatmaps(
        items: List<Beatmap>,
        sort: LibrarySort,
        ascending: Boolean,
    ): List<Beatmap> {
        val sorted =
            when (sort) {
                LibrarySort.RECENT -> items
                LibrarySort.TITLE -> items.sortedBy { it.title.lowercase() }
                LibrarySort.ARTIST -> items.sortedBy { it.artist.lowercase() }
                LibrarySort.MAPPER -> items.sortedBy { it.mapper.lowercase() }
                LibrarySort.CUSTOM -> items
            }
        val reverse =
            when (sort) {
                LibrarySort.RECENT -> ascending
                LibrarySort.CUSTOM -> false
                else -> !ascending
            }
        return if (reverse) sorted.reversed() else sorted
    }

    private fun sortDownloadedSets(
        items: List<DownloadedSet>,
        sort: LibrarySort,
        ascending: Boolean,
    ): List<DownloadedSet> {
        val sorted =
            when (sort) {
                LibrarySort.RECENT -> items
                LibrarySort.TITLE -> items.sortedBy { it.beatmap.title.lowercase() }
                LibrarySort.ARTIST -> items.sortedBy { it.beatmap.artist.lowercase() }
                LibrarySort.MAPPER -> items.sortedBy { it.beatmap.mapper.lowercase() }
                LibrarySort.CUSTOM -> items
            }
        val reverse =
            when (sort) {
                LibrarySort.RECENT -> ascending
                LibrarySort.CUSTOM -> false
                else -> !ascending
            }
        return if (reverse) sorted.reversed() else sorted
    }

    companion object {
        val Factory = containerFactory { LibraryViewModel(it) }
    }
}
