package vn.kozu.ui.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import java.util.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import vn.kozu.data.repository.DailyChallenge
import vn.kozu.data.repository.DiscoverState
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.ListeningStats
import vn.kozu.domain.model.OsuProfile
import vn.kozu.domain.model.QuickPicksSource
import vn.kozu.domain.model.isLocal
import vn.kozu.ui.containerFactory

data class HomeUiState(
    val quickPicks: List<Beatmap> = emptyList(),
    val recent: List<Beatmap> = emptyList(),
    val madeForYou: List<Beatmap> = emptyList(),
    val newReleases: List<Beatmap> = emptyList(),
    val trending: List<Beatmap> = emptyList(),
    val stats: ListeningStats = ListeningStats(),
    val profile: OsuProfile? = null,
    val allBeatmaps: List<Beatmap> = emptyList(),
    val daily: DailyChallenge? = null,
    val latestRanked: List<Beatmap> = emptyList(),
    val popular: List<List<Beatmap>> = emptyList(),
    val recommended: List<Beatmap> = emptyList(),
    val recommendedPicks: List<Beatmap> = emptyList(),
    val similarArtist: String = "",
    val similar: List<Beatmap> = emptyList(),
    val isLoading: Boolean = true,
    val isSplashing: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

class HomeViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val quickPickSeed = MutableStateFlow(kotlin.random.Random.nextLong())
    private val splashing = MutableStateFlow(true)
    private val allBeatmaps =
        container.discover.state.map { state ->
            state.mix.sortedByDescending { it.updatedAt }.take(ALL_PREVIEW_COUNT)
        }

    private val discoverAndHistory =
        combine(
            container.discover.state,
            container.history.history,
        ) { discover, history ->
            discover to history
        }

    private val settingsAndProfile =
        combine(
            container.settings.settings,
            container.accounts.profile,
        ) { settings, profile ->
            settings to profile
        }

    init {
        viewModelScope.launch { reshuffleWhenRefreshed() }
        viewModelScope.launch { warmUp() }
    }

    val ui: StateFlow<HomeUiState> =
        combine(
                discoverAndHistory,
                settingsAndProfile,
                container.accounts.loggedIn,
                splashing,
                quickPickSeed,
            ) { discoverHistory, settingsProfile, loggedIn, isSplashing, seed ->
                val discover = discoverHistory.first
                val history = discoverHistory.second
                val settings = settingsProfile.first
                val profile = settingsProfile.second

                val topTrack = history.mostPlayed.firstOrNull()
                val similar =
                    topTrack
                        ?.let { top ->
                            (discover.mix + discover.trending + discover.newReleases)
                                .filter { it.artist == top.artist && it.id != top.id }
                                .distinctBy { it.id }
                                .take(HOME_ROW_SIZE)
                        }
                        .orEmpty()

                HomeUiState(
                    daily = discover.daily,
                    latestRanked = discover.latestRanked,
                    popular = discover.popular,
                    recommended = discover.recommended,
                    recommendedPicks = discover.recommended.shuffled(kotlin.random.Random(seed)),
                    similarArtist = if (similar.isNotEmpty()) topTrack?.artist.orEmpty() else "",
                    similar = similar,
                    quickPicks =
                        pickQuickPicks(
                            settings.quickPicksSource,
                            discover,
                            history.mostPlayed,
                            seed,
                        ),
                    recent = history.recent.take(12),
                    madeForYou = discover.newReleases.take(10),
                    newReleases = discover.newReleases,
                    trending = discover.trending,
                    stats = ListeningStats.from(history),
                    profile = profile.takeIf { loggedIn },
                    isLoading = discover.isLoading,
                    isSplashing = isSplashing,
                    isRefreshing = discover.isRefreshing,
                    error = discover.error,
                )
            }
            .combine(allBeatmaps) { state, list -> state.copy(allBeatmaps = list) }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                HomeUiState(),
            )

    fun refresh() = container.discover.refresh()

    private suspend fun reshuffleWhenRefreshed() {
        var wasRefreshing = false
        container.discover.state
            .map { it.isRefreshing }
            .distinctUntilChanged()
            .collect { refreshing ->
                if (wasRefreshing && !refreshing)
                    quickPickSeed.value = kotlin.random.Random.nextLong()
                wasRefreshing = refreshing
            }
    }

    private suspend fun warmUp() {
        val startedAt = SystemClock.elapsedRealtime()
        val discover = container.discover
        val seedBefore = quickPickSeed.value
        val stale =
            discover.state.value.let {
                !it.isLoading && System.currentTimeMillis() - it.loadedAt > STALE_AFTER_MS
            }
        if (stale) discover.refresh()
        val _ =
            withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                discover.state.first { !it.isLoading && !it.isRefreshing }
            }
        if (stale) {
            val _ =
                withTimeoutOrNull(RESHUFFLE_WAIT_MS) { quickPickSeed.first { it != seedBefore } }
        }

        val source = container.settings.settings.first().quickPicksSource
        val mostPlayed = container.history.history.first().mostPlayed
        val picks = pickQuickPicks(source, discover.state.value, mostPlayed, quickPickSeed.value)
        val _ = withTimeoutOrNull(PRELOAD_TIMEOUT_MS) { preloadArtwork(picks.take(PRELOAD_COUNT)) }

        delay((MIN_SPLASH_MS - (SystemClock.elapsedRealtime() - startedAt)).coerceAtLeast(0L))
        splashing.value = false
    }

    private suspend fun preloadArtwork(beatmaps: List<Beatmap>) {
        val context = container.appContext
        val loader = SingletonImageLoader.get(context)
        coroutineScope {
            beatmaps
                .filterNot { it.isLocal }
                .map { beatmap ->
                    async {
                        loader.execute(ImageRequest.Builder(context).data(beatmap.artUrl).build())
                    }
                }
                .awaitAll()
        }
    }

    companion object {
        private const val MIN_SPLASH_MS = 900L
        private const val ALL_PREVIEW_COUNT = 10
        private const val HOME_ROW_SIZE = 10
        private const val STALE_AFTER_MS = 5 * 60 * 1000L
        private const val LOAD_TIMEOUT_MS = 6_000L
        private const val RESHUFFLE_WAIT_MS = 500L
        private const val PRELOAD_TIMEOUT_MS = 2_500L
        private const val PRELOAD_COUNT = 3
        private const val QUICK_PICKS_SIZE = 10
        private const val MIX_POOL = 40
        private const val MOST_PLAYED_POOL = 10

        val Factory = containerFactory { HomeViewModel(it) }

        private fun pickQuickPicks(
            source: QuickPicksSource,
            discover: DiscoverState,
            mostPlayed: List<Beatmap>,
            seed: Long,
        ): List<Beatmap> {
            val fallback = discover.mix.take(MIX_POOL) + mostPlayed.take(MOST_PLAYED_POOL)
            val pool =
                when (source) {
                    QuickPicksSource.MIX -> fallback
                    QuickPicksSource.TRENDING ->
                        discover.trending + mostPlayed.take(MOST_PLAYED_POOL)
                    QuickPicksSource.NEW_RELEASES -> discover.newReleases
                }.ifEmpty { fallback }
            return pool.distinctBy { it.id }.shuffled(Random(seed)).take(QUICK_PICKS_SIZE)
        }
    }
}