package vn.kozu.data.repository

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.local.SettingsStore
import vn.kozu.data.remote.osu.OsuAuth
import vn.kozu.domain.model.Beatmap
import vn.kozu.util.AppStrings

data class DiscoverState(
    val trending: List<Beatmap> = emptyList(),
    val newReleases: List<Beatmap> = emptyList(),
    val mix: List<Beatmap> = emptyList(),
    val daily: DailyChallenge? = null,
    val latestRanked: List<Beatmap> = emptyList(),
    val popular: List<List<Beatmap>> = emptyList(),
    val recommended: List<Beatmap> = emptyList(),
    val mixSource: CatalogSource = CatalogSource.NONE,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val loadedAt: Long = 0L,
)

class DiscoverFeed(
    private val catalog: BeatmapRepository,
    settings: SettingsStore,
    auth: OsuAuth,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val manualRefreshPending = AtomicBoolean(false)
    private val _state = MutableStateFlow(DiscoverState())
    val state: StateFlow<DiscoverState> = _state.asStateFlow()

    init {

        val inputsChanged =
            combine(settings.settings, auth.loggedIn) { s, loggedIn ->
                    listOf(
                        s.osuClientId,
                        s.osuClientSecret,
                        loggedIn,
                    )
                }
                .distinctUntilChanged()
                .map {}

        scope.launch {
            merge(inputsChanged, refreshTrigger).collectLatest {
                load()
            }
        }
    }

    fun refresh() {
        manualRefreshPending.set(true)
        _state.update { it.copy(isRefreshing = true) }
        refreshTrigger.tryEmit(Unit)
    }

    fun refreshIfStale() {
        val current = _state.value
        if (
            !current.isLoading &&
                !current.isRefreshing &&
                System.currentTimeMillis() - current.loadedAt > STALE_AFTER_MS
        ) {
            refresh()
        }
    }

    private suspend fun <T> optional(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun load() = coroutineScope {
        val manualRefresh = manualRefreshPending.getAndSet(false)
        catalog.clearMixCache()
        _state.update {
            it.copy(
                isLoading = true,
                isRefreshing = manualRefresh || it.isRefreshing,
                error = null,
            )
        }

        try {
            val trending = async { catalog.trending() }
            val newestMix = async { catalog.mixPage(null, "updated_desc") }
            val oldestMix = async { catalog.mixPage(null, "updated_asc") }
            val daily = async { optional { catalog.dailyChallenge() } }
            val latestRanked = async { optional { catalog.latestRanked() }.orEmpty() }
            val popular = List(4) { mode -> async { optional { catalog.popular(mode) }.orEmpty() } }

            val recommended = async { optional { catalog.recommended() }.orEmpty() }

            val t = trending.await()
            val latest = newestMix.await()
            val archive = oldestMix.await()

            val mixItems =
                (latest.items + archive.items).filter { it.isRankedOrLoved() }.distinctBy { it.id }

            _state.update {
                it.copy(
                    trending = t.items.filter { item -> item.status.equals("ranked", true) },
                    newReleases = latest.items.filter { item -> item.isRankedOrLoved() }.take(12),
                    mix = mixItems,
                    mixSource =
                        when {
                            latest.source == archive.source -> latest.source
                            latest.source == CatalogSource.NONE -> archive.source
                            archive.source == CatalogSource.NONE -> latest.source
                            else -> CatalogSource.MIXED
                        },
                    isLoading = false,
                    isRefreshing = false,
                    error = t.error ?: latest.error ?: archive.error,
                    loadedAt = System.currentTimeMillis(),
                )
            }

            val dailyResult = daily.await()
            val rankedResult = latestRanked.await()
            val popularResult = popular.map { it.await() }
            val recommendedResult = recommended.await()
            _state.update {
                it.copy(
                    daily = dailyResult,
                    latestRanked = rankedResult,
                    popular = popularResult,
                    recommended = recommendedResult,
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: AppStrings.get(R.string.not_refresh_osu),
                )
            }
        }
    }
}

private fun Beatmap.isRankedOrLoved(): Boolean =
    status.equals("ranked", ignoreCase = true) || status.equals("loved", ignoreCase = true)

private const val STALE_AFTER_MS = 5 * 60 * 1000L