package vn.kozu.data.lazer

enum class LazerStatusFilter {
    HAS_LEADERBOARD,
    RANKED,
    QUALIFIED,
    LOVED,
    PENDING,
    WIP,
    GRAVEYARD,
    LOCAL,
    ;

    fun matches(status: Int): Boolean =
        when (this) {
            // osu! defines Has Leaderboard as Ranked, Approved, Qualified, and Loved.
            HAS_LEADERBOARD -> status in HAS_LEADERBOARD_STATUSES

            RANKED -> status == STATUS_RANKED || status == STATUS_APPROVED

            QUALIFIED -> status == STATUS_QUALIFIED

            LOVED -> status == STATUS_LOVED

            PENDING -> status == STATUS_PENDING

            WIP -> status == STATUS_WIP

            GRAVEYARD -> status == STATUS_GRAVEYARD

            LOCAL -> status <= STATUS_UNKNOWN
        }

    companion object {
        private const val STATUS_GRAVEYARD = -2
        private const val STATUS_WIP = -1
        private const val STATUS_PENDING = 0
        private const val STATUS_RANKED = 1
        private const val STATUS_APPROVED = 2
        private const val STATUS_QUALIFIED = 3
        private const val STATUS_LOVED = 4
        private const val STATUS_UNKNOWN = -3
        private val HAS_LEADERBOARD_STATUSES = setOf(STATUS_RANKED, STATUS_APPROVED, STATUS_QUALIFIED, STATUS_LOVED)
    }
}

enum class LazerOrigin { ALL, ONLINE, LOCAL }

enum class LazerLibraryScope { ALL, NEW, OWNED }

enum class LazerSort { ARTIST, TITLE, ADDED, STARS }

data class LazerLibraryFilter(
    val query: String = "",
    val modes: Set<Int> = emptySet(),
    val statuses: Set<LazerStatusFilter> = emptySet(),
    val origin: LazerOrigin = LazerOrigin.ALL,
    val scope: LazerLibraryScope = LazerLibraryScope.ALL,
    val collection: Int = -1,
    val minStars: Int = 0,
    val sort: LazerSort = LazerSort.ARTIST,
    val descending: Boolean = false,
) {
    val activeCount: Int
        get() =
            listOf(
                modes.isNotEmpty(),
                statuses.isNotEmpty(),
                origin != LazerOrigin.ALL,
                scope != LazerLibraryScope.ALL,
                collection >= 0,
                minStars > 0,
            ).count { it }

    fun apply(
        sets: List<LazerLibrarySet>,
        collections: List<LazerCollection>,
        existing: Set<Long>,
    ): List<LazerLibrarySet> {
        val needle = query.trim().lowercase()
        val members = collections.getOrNull(collection)?.sets?.mapTo(HashSet()) { it.key }
        val filtered =
            sets.filter { set ->
                (members == null || set.key in members) &&
                    (
                        needle.isEmpty() ||
                            set.title.lowercase().contains(needle) ||
                            set.titleUnicode.lowercase().contains(needle) ||
                            set.artist.lowercase().contains(needle) ||
                            set.artistUnicode.lowercase().contains(needle) ||
                            set.author.lowercase().contains(needle) ||
                            set.source.lowercase().contains(needle) ||
                            set.tags.lowercase().contains(needle)
                    ) &&
                    (modes.isEmpty() || set.rulesets.any { it in modes }) &&
                    // Multiple selected statuses are combined with OR, matching osu!'s category filter.
                    (statuses.isEmpty() || statuses.any { it.matches(set.status) }) &&
                    when (origin) {
                        LazerOrigin.ALL -> true
                        LazerOrigin.ONLINE -> set.onlineId > 0L
                        LazerOrigin.LOCAL -> set.onlineId <= 0L
                    } &&
                    set.stars >= minStars &&
                    when (scope) {
                        LazerLibraryScope.ALL -> true
                        LazerLibraryScope.NEW -> set.expectedId !in existing
                        LazerLibraryScope.OWNED -> set.expectedId in existing
                    }
            }
        val comparator: Comparator<LazerLibrarySet> =
            when (sort) {
                LazerSort.ARTIST -> compareBy({ it.artist.lowercase() }, { it.title.lowercase() })
                LazerSort.TITLE -> compareBy({ it.title.lowercase() }, { it.artist.lowercase() })
                LazerSort.ADDED -> compareBy { it.addedAt }
                LazerSort.STARS -> compareBy { it.stars }
            }
        return filtered.sortedWith(if (descending) comparator.reversed() else comparator)
    }
}
