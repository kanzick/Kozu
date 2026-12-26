package vn.kozu.ui.search

import android.content.Context
import vn.kozu.data.local.BeatmapJson
import kotlinx.coroutines.flow.onEach
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.repository.CatalogResult
import vn.kozu.data.repository.CatalogSource
import vn.kozu.data.repository.OsuSearchSyntax
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.BrowseFilters
import vn.kozu.domain.model.BrowseSortField
import vn.kozu.ui.containerFactory
import vn.kozu.util.AppStrings

enum class SearchPhase {
    IDLE,
    LOADING,
    DONE,
}

data class SearchUiState(
    val filters: BrowseFilters = BrowseFilters(),
    val phase: SearchPhase = SearchPhase.IDLE,
    val results: List<Beatmap> = emptyList(),
    val total: Int? = null,
    val source: CatalogSource = CatalogSource.NONE,
    val error: String? = null,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val isLoggedIn: Boolean = false,
) {
    val query: String
        get() = filters.query

    val isIdle: Boolean
        get() = filters.trimmedQuery.isEmpty() && !filters.hasActiveFilters
}

class SearchViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(SearchUiState())
    val ui: StateFlow<SearchUiState> = _ui.asStateFlow()

    val recentSearches: StateFlow<List<String>> =
        container.settings.recentSearches.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    private val suggestionCache =
        container.appContext.getSharedPreferences("search_suggestions", Context.MODE_PRIVATE)
    private val cachedSuggestions =
        BeatmapJson.decodeList(suggestionCache.getString(KEY_POOL, null))

    val suggestionPool: StateFlow<List<Beatmap>> =
        container.discover.state
            .map { feed ->
                (feed.popular.flatten() +
                        feed.latestRanked +
                        feed.recommended +
                        feed.mix +
                        feed.trending)
                    .distinctBy { it.id }
            }
            .onEach { pool ->
                if (pool.isNotEmpty()) {
                    val saved = BeatmapJson.encodeList(pool.shuffled().take(CACHED_SUGGESTIONS))
                    suggestionCache.edit().putString(KEY_POOL, saved.toString()).apply()
                }
            }
            .map { it.ifEmpty { cachedSuggestions } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), cachedSuggestions)

    private var job: Job? = null
    private var cursor: String? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            val settings = container.settings.settings.first()
            _ui.update { it.copy(filters = it.filters.copy(explicit = settings.showExplicit)) }
            container.settings.settings
                .map { it.showExplicit }
                .distinctUntilChanged()
                .drop(1)
                .collect { explicit ->
                    val current = _ui.value.filters
                    if (current.explicit != explicit) {
                        _ui.update { it.copy(filters = current.copy(explicit = explicit)) }
                        schedule(0)
                    }
                }
        }
        viewModelScope.launch {
            container.accounts.loggedIn.collect { signedIn ->
                _ui.update { it.copy(isLoggedIn = signedIn) }
                if (!signedIn) {
                    val current = _ui.value.filters
                    val clean = current.withoutUserScoped()
                    if (clean != current) applyFilters(clean)
                }
            }
        }
    }

    fun onQueryChange(value: String) {
        _ui.update { it.copy(filters = it.filters.copy(query = value)) }
        schedule(350)
    }

    fun applyFilters(filters: BrowseFilters) {
        val previous = _ui.value.filters
        val next = filters.copy(query = previous.query).withNormalizedSort()
        _ui.update { it.copy(filters = next) }
        if (previous.explicit != next.explicit) {
            viewModelScope.launch { container.settings.setShowExplicit(next.explicit) }
        }
        schedule(0)
    }

    fun updateFilters(transform: (BrowseFilters) -> BrowseFilters) =
        applyFilters(transform(_ui.value.filters))

    fun resetFilters() {
        val explicit = _ui.value.filters.explicit
        applyFilters(_ui.value.filters.resetFilters().copy(explicit = explicit))
    }

    fun retry() = schedule(0)

    fun useRecent(query: String) = onQueryChange(query)

    fun remember() {
        val query = _ui.value.query.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            if (!container.settings.settings.first().pauseSearchHistory) {
                container.settings.addRecentSearch(query)
            }
        }
    }

    fun removeRecent(query: String) = viewModelScope.launch {
        container.settings.removeRecentSearch(query)
    }

    fun clearRecents() = viewModelScope.launch { container.settings.clearRecentSearches() }

    fun loadMore() {
        val state = _ui.value
        val next = cursor ?: return
        if (state.phase != SearchPhase.DONE || state.isLoadingMore) return
        val token = generation
        val filters = state.filters
        _ui.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        viewModelScope.launch {
            val result = browseSafely(filters, next)
            if (token != generation) return@launch
            if (result.error != null) {
                _ui.update { it.copy(isLoadingMore = false, loadMoreError = result.error) }
                return@launch
            }
            val exhausted =
                result.nextCursor == null || (result.items.isEmpty() && result.nextCursor == next)
            cursor = if (exhausted) null else result.nextCursor
            _ui.update {
                it.copy(
                    results =
                        (it.results + rankPage(filters, result.items)).distinctBy { beatmap ->
                            beatmap.id
                        },
                    isLoadingMore = false,
                    hasMore = !exhausted,
                )
            }
        }
    }

    private fun schedule(delayMs: Long) {
        job?.cancel()
        val token = ++generation
        cursor = null
        if (_ui.value.isIdle) {
            _ui.update {
                it.copy(
                    phase = SearchPhase.IDLE,
                    results = emptyList(),
                    error = null,
                    hasMore = false,
                    total = null,
                )
            }
            return
        }
        job = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            _ui.update {
                it.copy(
                    phase = SearchPhase.LOADING,
                    error = null,
                    hasMore = false,
                    isLoadingMore = false,
                )
            }
            val requested = _ui.value.filters
            val result = browseSafely(requested, null)
            if (token != generation) return@launch
            cursor = result.nextCursor
            _ui.update {
                it.copy(
                    phase = SearchPhase.DONE,
                    results =
                        rankPage(requested, result.items).distinctBy { beatmap -> beatmap.id },
                    total = result.total,
                    source = result.source,
                    error = result.error,
                    hasMore = result.nextCursor != null,
                )
            }
        }
    }

    private suspend fun browseSafely(filters: BrowseFilters, cursor: String?): CatalogResult =
        try {
            container.catalog.browse(filters, cursor)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Search request failed", error)
            CatalogResult(
                items = emptyList(),
                error = AppStrings.get(R.string.catalog_unavailable),
                nextCursor = null,
                source = CatalogSource.NONE,
            )
        }

    private fun rankPage(filters: BrowseFilters, items: List<Beatmap>): List<Beatmap> =
        if (filters.sort.option == BrowseSortField.RELEVANCE && filters.trimmedQuery.isNotEmpty()) {
            runCatching {
                    SearchRanker.rank(OsuSearchSyntax.parse(filters.trimmedQuery).text, items)
                }
                .onFailure { Log.w(TAG, "Could not rank search results; preserving API order", it) }
                .getOrDefault(items)
        } else {
            items
        }

    companion object {
        private const val KEY_POOL = "pool"
        private const val CACHED_SUGGESTIONS = 40

        private const val TAG = "Search"
        val Factory = containerFactory { SearchViewModel(it) }
    }
}
