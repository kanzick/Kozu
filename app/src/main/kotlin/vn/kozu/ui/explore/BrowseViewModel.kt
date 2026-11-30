package vn.kozu.ui.explore

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.repository.BeatmapRepository
import vn.kozu.data.repository.CatalogResult
import vn.kozu.data.repository.CatalogSource
import vn.kozu.data.repository.OsuSearchSyntax
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.BeatmapSetInfo
import vn.kozu.domain.model.BrowseFilters
import vn.kozu.domain.model.BrowseSortField
import vn.kozu.domain.model.BrowseStatus
import vn.kozu.domain.model.ModeFilter
import vn.kozu.domain.model.StatusFilter
import vn.kozu.ui.containerFactory
import vn.kozu.util.AppStrings

data class BrowseUiState(
    val filters: BrowseFilters = BrowseFilters(),
    val items: List<Beatmap> = emptyList(),
    val total: Int? = null,
    val baseOffset: Int = 0,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val hasMore: Boolean = false,
    val source: CatalogSource = CatalogSource.NONE,
    val ignoredFilters: List<String> = emptyList(),
    val isLoggedIn: Boolean = false,
)

class BrowseViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val _ui = MutableStateFlow(BrowseUiState())
    val ui: StateFlow<BrowseUiState> = _ui.asStateFlow()

    private var pageJob: Job? = null
    private var queryJob: Job? = null
    private var settingsSyncJob: Job? = null
    private var cursor: String? = null
    private var started = false
    private var generation = 0
    private var lastLoadedAt = 0L
    private var applied: BrowseFilters? = null
    private var formgamepage = false
    private var modeBeforeGame: ModeFilter? = null

    init {
        viewModelScope.launch {
            container.accounts.loggedIn.collect { signedIn ->
                val wasSignedIn = _ui.value.isLoggedIn
                _ui.update { it.copy(isLoggedIn = signedIn) }
                if (wasSignedIn && !signedIn) {
                    val current = _ui.value.filters
                    val clean = current.withoutUserScoped()
                    if (clean != current) applyFilters(clean)
                }
            }
        }
    }

    fun onEnter(formgamepage: Boolean = false) {
        val wasGamePage = this.formgamepage
        if (formgamepage && !wasGamePage && started) {
            modeBeforeGame = _ui.value.filters.mode
        }
        this.formgamepage = formgamepage

        if (!started) {
            started = true
            viewModelScope.launch {
                val settings = container.settings.settings.first()
                val isGamePage = this@BrowseViewModel.formgamepage
                if (isGamePage) modeBeforeGame = settings.modeFilter
                val initial =
                    BrowseFilters(
                        mode = if (isGamePage) ModeFilter.MANIA else settings.modeFilter,
                        status = BrowseStatus.ANY,
                        statusFilters =
                            StatusFilter
                                .normalizeSelection(settings.statusFilters)
                                .mapNotNull { it.toBrowseStatus() }
                                .toSet(),
                        explicit = settings.showExplicit,
                    )
                _ui.update { it.copy(filters = initial) }
                reload()

                container.settings.settings
                    .map { Triple(it.modeFilter, it.statusFilters, it.showExplicit) }
                    .distinctUntilChanged()
                    .collect { (mode, statuses, explicit) ->
                        val current = _ui.value.filters
                        val next =
                            current.copy(
                                mode = if (formgamepage) current.mode else mode,
                                status = BrowseStatus.ANY,
                                statusFilters =
                                    StatusFilter
                                        .normalizeSelection(statuses)
                                        .mapNotNull { it.toBrowseStatus() }
                                        .toSet(),
                                explicit = explicit,
                            )
                        if (next != current) applyFilters(next)
                    }
            }
            return
        }

        if (formgamepage && _ui.value.filters.mode != ModeFilter.MANIA) {
            applyFilters(_ui.value.filters.copy(mode = ModeFilter.MANIA))
            return
        }
        if (wasGamePage && !formgamepage) {
            val restoreMode = modeBeforeGame
            modeBeforeGame = null
            if (restoreMode != null && _ui.value.filters.mode != restoreMode) {
                applyFilters(_ui.value.filters.copy(mode = restoreMode))
                return
            }
        }

        val state = _ui.value
        if (state.isLoading || state.isRefreshing) return
        val stale = System.currentTimeMillis() - lastLoadedAt > STALE_AFTER_MS
        if (stale || (state.error != null && state.items.isEmpty())) reload(keepItems = true)
    }

    fun onQueryChange(value: String) {
        _ui.update { it.copy(filters = it.filters.copy(query = value)) }
        queryJob?.cancel()
        queryJob =
            viewModelScope.launch {
                delay(QUERY_DEBOUNCE_MS)
                if (_ui.value.filters.normalized() != applied) reload()
            }
    }

    fun submitQuery() {
        queryJob?.cancel()
        val state = _ui.value
        if (state.filters.normalized() != applied || state.error != null) reload()
    }

    fun applyFilters(filters: BrowseFilters) {
        queryJob?.cancel()
        val previous = _ui.value.filters
        val next =
            filters
                .copy(
                    query = previous.query,
                    mode = if (formgamepage) ModeFilter.MANIA else filters.mode,
                ).withNormalizedSort()
        val unchanged = next.normalized() == applied && _ui.value.error == null
        _ui.update { it.copy(filters = next) }
        syncSettings(previous, next, syncMode = !formgamepage)
        if (!unchanged) reload()
    }

    fun updateFilters(transform: (BrowseFilters) -> BrowseFilters) = applyFilters(transform(_ui.value.filters))

    fun resetFilters() = applyFilters(_ui.value.filters.resetFilters())

    fun retry() = reload()

    fun refresh() {
        viewModelScope.launch {
            settingsSyncJob?.join()
            val settings = container.settings.settings.first()
            val current = _ui.value.filters
            val storedStatuses =
                StatusFilter
                    .normalizeSelection(settings.statusFilters)
                    .mapNotNull { it.toBrowseStatus() }
                    .toSet()
            val transientStatuses = current.statusFilters.filter { it.requiresLogin }.toSet()
            val refreshedStatuses =
                when {
                    transientStatuses.isEmpty() -> storedStatuses
                    storedStatuses == setOf(BrowseStatus.ANY) -> transientStatuses
                    else -> storedStatuses + transientStatuses
                }
            val refreshed =
                current.copy(
                    mode = if (formgamepage) ModeFilter.MANIA else settings.modeFilter,
                    status = BrowseStatus.ANY,
                    statusFilters = refreshedStatuses,
                    explicit = settings.showExplicit,
                )
            if (refreshed != current) _ui.update { it.copy(filters = refreshed) }
            reload(keepItems = true)
        }
    }

    suspend fun loadBeatmapInfo(id: Long): BeatmapSetInfo? = container.catalog.setInfo(id)

    fun loadMore() {
        val state = _ui.value
        val next = cursor ?: return
        val active = applied ?: return
        if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        val token = generation
        _ui.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        pageJob =
            viewModelScope.launch {
                val result = browseSafely(active, next)
                if (token != generation) return@launch
                if (result.error != null) {
                    _ui.update { it.copy(isLoadingMore = false, loadMoreError = result.error) }
                    return@launch
                }
                val exhausted =
                    result.nextCursor == null ||
                        (result.items.isEmpty() && result.nextCursor == next)
                cursor = if (exhausted) null else result.nextCursor
                _ui.update {
                    it.copy(
                        items = (it.items + rankForQuery(active, result.items)).distinctBy { beatmap -> beatmap.id },
                        total = maxOf(it.total ?: 0, result.total ?: 0).takeIf { total -> total > 0 },
                        isLoadingMore = false,
                        hasMore = !exhausted,
                    )
                }
            }
    }

    fun jumpToIndex(startIndex: Int) {
        val state = _ui.value
        val active = applied ?: return
        if (state.source != CatalogSource.PUBLIC_MIRROR || state.isLoading || state.isRefreshing) return
        if (startIndex >= state.baseOffset && startIndex < state.baseOffset + state.items.size) return
        val serverPage = (startIndex / BeatmapRepository.CATALOG_PAGE_SIZE).coerceAtLeast(0)
        pageJob?.cancel()
        generation++
        cursor = BeatmapRepository.hinaiPageCursor(serverPage)
        _ui.update {
            it.copy(
                items = emptyList(),
                baseOffset = serverPage * BeatmapRepository.CATALOG_PAGE_SIZE,
                isLoadingMore = false,
                loadMoreError = null,
                hasMore = true,
            )
        }

        if (active == applied) loadMore()
    }

    private fun reload(keepItems: Boolean = false) {
        pageJob?.cancel()
        val filters = _ui.value.filters
        val token = ++generation
        val previousCursor = cursor
        cursor = null
        applied = filters.normalized()
        val hasItems = keepItems && _ui.value.items.isNotEmpty()
        _ui.update {
            it.copy(
                items = if (hasItems) it.items else emptyList(),
                total = if (hasItems) it.total else null,
                baseOffset = if (hasItems) it.baseOffset else 0,
                hasMore = hasItems && it.hasMore,
                isLoading = !hasItems,
                isRefreshing = hasItems,
                isLoadingMore = false,
                error = null,
                loadMoreError = null,
            )
        }
        pageJob =
            viewModelScope.launch {
                val result = browseSafely(filters, null)
                if (token != generation) return@launch
                if (result.error != null) {
                    cursor = if (hasItems) previousCursor else null
                    _ui.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = result.error,
                            source = result.source,
                        )
                    }
                    return@launch
                }
                lastLoadedAt = System.currentTimeMillis()
                cursor = result.nextCursor
                _ui.update {
                    it.copy(
                        items = rankForQuery(filters, result.items).distinctBy { beatmap -> beatmap.id },
                        baseOffset = 0,
                        total = result.total,
                        isLoading = false,
                        isRefreshing = false,
                        hasMore = result.nextCursor != null,
                        error = null,
                        source = result.source,
                        ignoredFilters = result.ignoredFilters,
                    )
                }
            }
    }

    private fun syncSettings(
        previous: BrowseFilters,
        next: BrowseFilters,
        syncMode: Boolean,
    ) {
        val saveExplicit = previous.explicit != next.explicit
        val saveMode = syncMode && previous.mode != next.mode
        val saveStatuses = previous.effectiveStatuses != next.effectiveStatuses
        if (!saveExplicit && !saveMode && !saveStatuses) return

        val selectedStatuses =
            if (saveStatuses) {
                next.effectiveStatuses.mapNotNull(StatusFilter::fromBrowseStatus).toSet()
            } else {
                emptySet()
            }
        val previousSync = settingsSyncJob
        settingsSyncJob =
            viewModelScope.launch {
                previousSync?.join()
                if (saveExplicit) container.settings.setShowExplicit(next.explicit)
                if (saveMode) container.settings.setModeFilter(next.mode)
                if (saveStatuses && selectedStatuses.isNotEmpty()) {
                    container.settings.setStatusFilters(selectedStatuses)
                }
            }
    }

    private fun BrowseFilters.normalized(): BrowseFilters = copy(query = query.trim())

    private suspend fun browseSafely(
        filters: BrowseFilters,
        requestedCursor: String?,
    ): CatalogResult =
        try {
            container.catalog.browse(filters, requestedCursor)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Browse request failed", error)
            CatalogResult(
                items = emptyList(),
                error = AppStrings.get(R.string.catalog_unavailable),
                nextCursor = null,
                source = CatalogSource.NONE,
            )
        }

    private fun rankForQuery(
        filters: BrowseFilters,
        items: List<Beatmap>,
    ): List<Beatmap> =
        if (filters.sort.option == BrowseSortField.RELEVANCE && filters.trimmedQuery.isNotEmpty()) {
            runCatching {
                vn.kozu.ui.search.SearchRanker
                    .rank(OsuSearchSyntax.parse(filters.trimmedQuery).text, items)
            }.onFailure { Log.w(TAG, "Could not rank browse results; preserving API order", it) }
                .getOrDefault(items)
        } else {
            items
        }

    companion object {
        private const val TAG = "KozuBrowse"
        private const val QUERY_DEBOUNCE_MS = 400L
        private const val STALE_AFTER_MS = 5L * 60L * 1000L

        val Factory = containerFactory { BrowseViewModel(it) }
    }
}
