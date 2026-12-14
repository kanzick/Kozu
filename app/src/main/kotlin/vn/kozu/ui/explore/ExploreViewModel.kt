package vn.kozu.ui.explore

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import vn.kozu.R
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.containerFactory

data class LibraryCollection(
    val id: String,
    val title: String,
    @param:StringRes val titleRes: Int? = null,
    @param:StringRes val labelRes: Int,
    val tracks: List<Beatmap>,
)

enum class ExploreSectionStyle {
    WIDE,
    SQUARE,
    CIRCLE,
}

data class ExploreSection(
    val key: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    val items: List<Beatmap>,
    val style: ExploreSectionStyle,
)

data class ExploreArtist(
    val name: String,
    val tracks: List<Beatmap>,
)

data class ExploreUiState(
    val collections: List<LibraryCollection> = emptyList(),
    val newReleases: List<Beatmap> = emptyList(),
    val listenAgain: List<Beatmap> = emptyList(),
    val trending: List<Beatmap> = emptyList(),
    val loved: List<Beatmap> = emptyList(),
    val mix: List<Beatmap> = emptyList(),
    val sections: List<ExploreSection> = emptyList(),
    val artists: List<ExploreArtist> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
)

class ExploreViewModel(
    private val container: AppContainer,
) : ViewModel() {
    val ui: StateFlow<ExploreUiState> =
        combine(
                container.discover.state,
                container.favorites.favorites,
                container.history.history,
                container.playlists.playlists,
                container.settings.settings,
            ) { discover, favorites, history, playlists, settings ->
                val collections = buildList {
                    if (favorites.isNotEmpty()) {
                        add(
                            LibraryCollection(
                                id = "liked",
                                title = "",
                                titleRes = R.string.liked_songs,
                                labelRes = R.string.liked,
                                tracks = favorites,
                            ),
                        )
                    }
                    val most = history.mostPlayed.take(settings.topSize.count)
                    if (most.isNotEmpty()) {
                        add(
                            LibraryCollection(
                                id = "most-played",
                                title = "",
                                titleRes = R.string.most_played,
                                labelRes = R.string.auto,
                                tracks = most,
                            ),
                        )
                    }
                    playlists.forEach {
                        add(
                            LibraryCollection(
                                id = it.id,
                                title = it.name,
                                labelRes = R.string.playlist_label_short,
                                tracks = it.tracks,
                            ),
                        )
                    }
                }

                val pool =
                    (discover.mix + discover.trending + discover.newReleases + discover.loved)
                        .filter { it.isRankedOrLoved() }
                        .distinctBy { it.id }

                ExploreUiState(
                    collections = collections,
                    newReleases = discover.newReleases.filter { it.isRankedOrLoved() },
                    listenAgain = history.recent.take(12),
                    trending = discover.trending.filter { it.status.equals("ranked", true) },
                    loved = discover.loved.filter { it.status.equals("loved", true) },
                    mix = discover.mix.filter { it.isRankedOrLoved() },
                    sections = buildSections(pool),
                    artists = buildArtists(pool),
                    isLoading = discover.isLoading,
                    isRefreshing = discover.isRefreshing,
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                ExploreUiState(),
            )

    companion object {
        val Factory = containerFactory { ExploreViewModel(it) }
    }
}

private fun Beatmap.isRankedOrLoved(): Boolean =
    status.equals("ranked", ignoreCase = true) || status.equals("loved", ignoreCase = true)

private const val MIN_SECTION_SIZE = 4
private const val MIN_ARTIST_TRACKS = 2
private const val MIN_ARTISTS = 3

private fun buildSections(pool: List<Beatmap>): List<ExploreSection> {
    fun section(
        key: String,
        @StringRes title: Int,
        @StringRes subtitle: Int,
        style: ExploreSectionStyle,
        items: List<Beatmap>,
    ) = ExploreSection(key, title, subtitle, items, style).takeIf { items.size >= MIN_SECTION_SIZE }

    return listOfNotNull(
        section(
            "fast",
            R.string.explore_fast,
            R.string.explore_fast_desc,
            ExploreSectionStyle.WIDE,
            pool.filter { it.bpm >= 170.0 }.sortedByDescending { it.bpm }.take(9),
        ),
        section(
            "chill",
            R.string.explore_chill,
            R.string.explore_chill_desc,
            ExploreSectionStyle.SQUARE,
            pool.filter { it.bpm in 60.0..130.0 }.sortedByDescending { it.favouriteCount }.take(7),
        ),
        section(
            "easy",
            R.string.explore_easy,
            R.string.explore_easy_desc,
            ExploreSectionStyle.CIRCLE,
            pool
                .filter { it.maxStars > 0.0 && it.maxStars <= 3.5 }
                .sortedByDescending { it.playCount }
                .take(11),
        ),
        section(
            "hard",
            R.string.explore_hard,
            R.string.explore_hard_desc,
            ExploreSectionStyle.WIDE,
            pool.filter { it.maxStars >= 6.5 }.sortedByDescending { it.favouriteCount }.take(8),
        ),
        section(
            "favourites",
            R.string.explore_favourites,
            R.string.explore_favourites_desc,
            ExploreSectionStyle.SQUARE,
            pool.sortedByDescending { it.favouriteCount }.take(12),
        ),
    )
}

private fun buildArtists(pool: List<Beatmap>): List<ExploreArtist> =
    pool
        .filter { it.artist.isNotBlank() }
        .groupBy { it.artist }
        .filterValues { it.size >= MIN_ARTIST_TRACKS }
        .entries
        .sortedByDescending { entry -> entry.value.sumOf { it.playCount } }
        .take(10)
        .map { ExploreArtist(it.key, it.value) }
        .takeIf { it.size >= MIN_ARTISTS }
        .orEmpty()
