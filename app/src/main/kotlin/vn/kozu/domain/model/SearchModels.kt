package vn.kozu.domain.model

import androidx.annotation.StringRes
import vn.kozu.R
import vn.kozu.util.AppStrings

enum class SearchSort(
    @param:StringRes private val labelRes: Int,
    val apiValue: String?,
) {
    RELEVANCE(R.string.search_sort_relevance, null),
    MOST_PLAYED(R.string.search_sort_most_played, "plays_desc"),
    NEWEST(R.string.search_sort_newest, "ranked_desc");

    val label: String
        get() = AppStrings.get(labelRes)
}

enum class SearchCategory(
    @param:StringRes private val titleRes: Int,
    val genreId: Int,
    val emoji: String,
) {
    ANIME(R.string.search_category_anime, 3, "🌸"),
    VIDEO_GAME(R.string.search_category_video_game, 2, "🎮"),
    ROCK(R.string.search_category_rock, 4, "🎸"),
    POP(R.string.search_category_pop, 5, "🎤"),
    ELECTRONIC(R.string.search_category_electronic, 10, "⚡"),
    METAL(R.string.search_category_metal, 11, "🤘"),
    HIP_HOP(R.string.search_category_hip_hop, 9, "🎧"),
    JAZZ(R.string.search_category_jazz, 14, "🎷"),
    CLASSICAL(R.string.search_category_classical, 12, "🎻"),
    FOLK(R.string.search_category_folk, 13, "🪕");

    val title: String
        get() = AppStrings.get(titleRes)
}
