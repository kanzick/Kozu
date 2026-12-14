package vn.kozu.domain.model

import androidx.annotation.StringRes
import vn.kozu.R
import vn.kozu.util.AppStrings

enum class BrowseStatus(
    @param:StringRes private val labelRes: Int,
    val apiValue: String?,
    val requiresLogin: Boolean = false,
) {
    HAS_LEADERBOARD(R.string.browse_status_has_leaderboard, null),
    RANKED(R.string.browse_status_ranked, "ranked"),
    QUALIFIED(R.string.browse_status_qualified, "qualified"),
    LOVED(R.string.browse_status_loved, "loved"),
    PENDING(R.string.browse_status_pending, "pending"),
    WIP(R.string.browse_status_wip, "wip"),
    GRAVEYARD(R.string.browse_status_graveyard, "graveyard"),
    ANY(R.string.browse_status_any, "any"),
    FAVOURITES(R.string.browse_status_favourites, "favourites", requiresLogin = true),
    MINE(R.string.browse_status_mine, "mine", requiresLogin = true),
    APPROVED(R.string.browse_status_approved, "approved");

    val label: String
        get() = AppStrings.get(labelRes)

    fun toStatusFilter(): StatusFilter? = StatusFilter.fromBrowseStatus(this)
}

enum class BrowseGenre(
    val id: Int?,
    @param:StringRes private val labelRes: Int,
) {
    ANY(null, R.string.browse_genre_any),
    UNSPECIFIED(1, R.string.browse_genre_unspecified),
    VIDEO_GAME(2, R.string.browse_genre_video_game),
    ANIME(3, R.string.browse_genre_anime),
    ROCK(4, R.string.browse_genre_rock),
    POP(5, R.string.browse_genre_pop),
    OTHER(6, R.string.browse_genre_other),
    NOVELTY(7, R.string.browse_genre_novelty),
    HIP_HOP(9, R.string.browse_genre_hip_hop),
    ELECTRONIC(10, R.string.browse_genre_electronic),
    METAL(11, R.string.browse_genre_metal),
    CLASSICAL(12, R.string.browse_genre_classical),
    FOLK(13, R.string.browse_genre_folk),
    JAZZ(14, R.string.browse_genre_jazz);

    val label: String
        get() = AppStrings.get(labelRes)

    val englishLabel: String
        get() = AppStrings.english(labelRes)

    companion object {
        fun labelFor(id: Int): String? = entries.firstOrNull { it.id == id }?.label
    }
}

enum class BrowseLanguage(
    val id: Int?,
    @param:StringRes private val labelRes: Int,
) {
    ANY(null, R.string.browse_language_any),
    UNSPECIFIED(1, R.string.browse_language_unspecified),
    ENGLISH(2, R.string.browse_language_english),
    JAPANESE(3, R.string.browse_language_japanese),
    CHINESE(4, R.string.browse_language_chinese),
    INSTRUMENTAL(5, R.string.browse_language_instrumental),
    KOREAN(6, R.string.browse_language_korean),
    FRENCH(7, R.string.browse_language_french),
    GERMAN(8, R.string.browse_language_german),
    SWEDISH(9, R.string.browse_language_swedish),
    SPANISH(10, R.string.browse_language_spanish),
    ITALIAN(11, R.string.browse_language_italian),
    RUSSIAN(12, R.string.browse_language_russian),
    POLISH(13, R.string.browse_language_polish),
    OTHER(14, R.string.browse_language_other);

    val label: String
        get() = AppStrings.get(labelRes)

    val englishLabel: String
        get() = AppStrings.english(labelRes)

    companion object {
        fun labelFor(id: Int): String? = entries.firstOrNull { it.id == id }?.label
    }
}

enum class BrowseExtra(
    val apiValue: String,
    @param:StringRes private val labelRes: Int,
) {
    VIDEO("video", R.string.browse_extra_video),
    STORYBOARD("storyboard", R.string.browse_extra_storyboard);

    val label: String
        get() = AppStrings.get(labelRes)
}

enum class BrowseGeneral(
    val apiValue: String,
    @param:StringRes private val labelRes: Int,
    val requiresLogin: Boolean = false,
) {
    RECOMMENDED("recommended", R.string.browse_general_recommended, requiresLogin = true),
    CONVERTS("converts", R.string.browse_general_converts),
    FOLLOWS("follows", R.string.browse_general_follows, requiresLogin = true),
    SPOTLIGHTS("spotlights", R.string.browse_general_spotlights),
    FEATURED_ARTISTS("featured_artists", R.string.browse_general_featured_artists);

    val label: String
        get() = AppStrings.get(labelRes)
}

enum class BrowsePlayed(
    val apiValue: String?,
    @param:StringRes private val labelRes: Int,
) {
    ANY(null, R.string.browse_played_any),
    PLAYED("played", R.string.browse_played_played),
    UNPLAYED("unplayed", R.string.browse_played_unplayed);

    val label: String
        get() = AppStrings.get(labelRes)
}

enum class BrowseRank(
    val apiValue: String,
    @param:StringRes private val labelRes: Int,
) {
    XH("XH", R.string.browse_rank_xh),
    X("X", R.string.browse_rank_x),
    SH("SH", R.string.browse_rank_sh),
    S("S", R.string.browse_rank_s),
    A("A", R.string.browse_rank_a),
    B("B", R.string.browse_rank_b),
    C("C", R.string.browse_rank_c),
    D("D", R.string.browse_rank_d);

    val label: String
        get() = AppStrings.get(labelRes)
}

enum class BrowseSortField(
    val key: String,
    @param:StringRes private val labelRes: Int,
) {
    TITLE("title", R.string.browse_sort_field_title),
    ARTIST("artist", R.string.browse_sort_field_artist),
    DIFFICULTY("difficulty", R.string.browse_sort_field_difficulty),
    RANKED("ranked", R.string.browse_sort_field_ranked),
    RATING("rating", R.string.browse_sort_field_rating),
    PLAYS("plays", R.string.browse_sort_field_plays),
    FAVOURITES("favourites", R.string.browse_sort_field_favourites),
    RELEVANCE("relevance", R.string.browse_sort_field_relevance),
    UPDATED("updated", R.string.browse_sort_field_updated);

    val label: String
        get() = AppStrings.get(labelRes)
}

data class BrowseSort(
    val option: BrowseSortField,
    val ascending: Boolean,
) {
    val apiValue: String
        get() = option.key + if (ascending) "_asc" else "_desc"

    val label: String
        get() =
            AppStrings.get(
                if (ascending) R.string.sort_label_ascending else R.string.sort_label_descending,
                option.label,
            )
}

data class ActiveBrowseFilter(
    val label: String,
    val clear: (BrowseFilters) -> BrowseFilters,
)

data class BrowseFilters(
    val query: String = "",
    val mode: ModeFilter = ModeFilter.ANY,
    val status: BrowseStatus = BrowseStatus.HAS_LEADERBOARD,
    val statusFilters: Set<BrowseStatus> = emptySet(),
    val genre: BrowseGenre = BrowseGenre.ANY,
    val language: BrowseLanguage = BrowseLanguage.ANY,
    val extras: Set<BrowseExtra> = emptySet(),
    val general: Set<BrowseGeneral> = emptySet(),
    val played: BrowsePlayed = BrowsePlayed.ANY,
    val ranks: Set<BrowseRank> = emptySet(),
    val sortField: BrowseSortField? = null,
    val ascending: Boolean = false,
    val explicit: Boolean = false,
) {
    val trimmedQuery: String
        get() = query.trim()

    val sort: BrowseSort
        get() = BrowseSort(sortField ?: defaultSortField(), ascending)

    val modeParam: Int?
        get() = mode.apiValue

    val statusParam: String?
        get() = if (statusFilters.isEmpty()) status.apiValue else null

    val effectiveStatuses: Set<BrowseStatus>
        get() = statusFilters.ifEmpty { setOf(status) }

    val genreParam: Int?
        get() = genre.id

    val languageParam: Int?
        get() = language.id

    val extraParam: String?
        get() = extras.joinParam { it.apiValue }

    val generalParam: String?
        get() = general.joinParam { it.apiValue }

    val rankParam: String?
        get() = ranks.joinParam { it.apiValue }

    val playedParam: String?
        get() = played.apiValue

    val sortParam: String
        get() = sort.apiValue

    val usesUserScopedOptions: Boolean
        get() =
            status.requiresLogin ||
                statusFilters.any { it.requiresLogin } ||
                general.any { it.requiresLogin } ||
                played != BrowsePlayed.ANY ||
                ranks.isNotEmpty()

    val activeFilters: List<ActiveBrowseFilter>
        get() = activeFilters(BrowseStatus.HAS_LEADERBOARD)

    fun activeFilters(defaultStatus: BrowseStatus): List<ActiveBrowseFilter> = buildList {
        if (mode != ModeFilter.ANY)
            add(ActiveBrowseFilter("Mode: ${mode.label}") { it.copy(mode = ModeFilter.ANY) })
        if (statusFilters.isNotEmpty()) {
            statusFilters
                .sortedBy { it.ordinal }
                .filterNot { it == BrowseStatus.ANY }
                .forEach { selected ->
                    add(
                        ActiveBrowseFilter("Status: ${selected.label}") { current ->
                            val remaining = current.statusFilters - selected
                            current.copy(
                                status = BrowseStatus.ANY,
                                statusFilters = remaining.ifEmpty { setOf(BrowseStatus.ANY) },
                            )
                        },
                    )
                }
        } else if (status != defaultStatus) {
            add(ActiveBrowseFilter("Status: ${status.label}") { it.copy(status = defaultStatus) })
        }
        if (genre != BrowseGenre.ANY)
            add(ActiveBrowseFilter("Genre: ${genre.label}") { it.copy(genre = BrowseGenre.ANY) })
        if (language != BrowseLanguage.ANY) {
            add(
                ActiveBrowseFilter("Language: ${language.label}") {
                    it.copy(language = BrowseLanguage.ANY)
                },
            )
        }
        extras
            .sortedBy { it.ordinal }
            .forEach { extra ->
                add(ActiveBrowseFilter(extra.label) { it.copy(extras = it.extras - extra) })
            }
        general
            .sortedBy { it.ordinal }
            .forEach { option ->
                add(ActiveBrowseFilter(option.label) { it.copy(general = it.general - option) })
            }
        if (played != BrowsePlayed.ANY)
            add(ActiveBrowseFilter(played.label) { it.copy(played = BrowsePlayed.ANY) })
        ranks
            .sortedBy { it.ordinal }
            .forEach { rank ->
                add(ActiveBrowseFilter("Rank: ${rank.label}") { it.copy(ranks = it.ranks - rank) })
            }
        if (explicit)
            add(
                ActiveBrowseFilter(AppStrings.get(R.string.explicit_content)) {
                    it.copy(explicit = false)
                },
            )
        if (sortField != null || ascending) {
            add(
                ActiveBrowseFilter("Sort: ${sort.label}") {
                    it.copy(sortField = null, ascending = false)
                },
            )
        }
    }

    val hasActiveFilters: Boolean
        get() = activeFilters.isNotEmpty()

    fun hasActiveFilters(defaultStatus: BrowseStatus): Boolean =
        activeFilters(defaultStatus).isNotEmpty()

    fun resetFilters(): BrowseFilters =
        BrowseFilters(
            query = query,
            status = status,
            statusFilters = statusFilters,
        )

    fun withNormalizedSort(): BrowseFilters =
        if (sortField != null && sortField == defaultSortField() && !ascending)
            copy(sortField = null)
        else this

    fun withoutUserScoped(): BrowseFilters =
        copy(
            status = if (status.requiresLogin) BrowseStatus.HAS_LEADERBOARD else status,
            statusFilters =
                statusFilters
                    .filterNot { it.requiresLogin }
                    .toSet()
                    .ifEmpty {
                        if (statusFilters.isNotEmpty()) setOf(BrowseStatus.ANY) else emptySet()
                    },
            general = general.filterNot { it.requiresLogin }.toSet(),
            played = BrowsePlayed.ANY,
            ranks = emptySet(),
        )

    private fun defaultSortField(): BrowseSortField =
        when {
            trimmedQuery.isNotEmpty() -> BrowseSortField.RELEVANCE
            effectiveStatuses.any {
                it in
                    setOf(
                        BrowseStatus.PENDING,
                        BrowseStatus.WIP,
                        BrowseStatus.GRAVEYARD,
                        BrowseStatus.MINE,
                    )
            } -> BrowseSortField.UPDATED
            else -> BrowseSortField.RANKED
        }

    private inline fun <T : Enum<T>> Set<T>.joinParam(crossinline value: (T) -> String): String? =
        if (isEmpty()) null else sortedBy { it.ordinal }.joinToString(".") { value(it) }
}
