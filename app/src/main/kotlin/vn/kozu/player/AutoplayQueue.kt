package vn.kozu.player

import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import vn.kozu.data.local.DownloadsStore
import vn.kozu.data.local.FavoritesStore
import vn.kozu.data.local.History
import vn.kozu.data.local.HistoryStore
import vn.kozu.data.repository.BeatmapRepository
import vn.kozu.domain.model.Beatmap

enum class AutoplayMix {
    ALL,
    FAMILIAR,
    POPULAR,
    DISCOVER,
}

class AutoplayQueue(
    private val catalog: BeatmapRepository,
    private val history: HistoryStore,
    private val favorites: FavoritesStore? = null,
    private val downloads: DownloadsStore? = null,
) {
    suspend fun fetch(
        current: Beatmap,
        queue: List<Beatmap>,
        avoidRepeats: Boolean,
        mix: AutoplayMix = AutoplayMix.ALL,
        limit: Int = DEFAULT_LIMIT,
    ): List<Beatmap> =
        withContext(Dispatchers.IO) {
            val queueIds = HashSet<Long>()
            val blockedIds = HashSet<Long>()
            val blockedKeys = HashSet<String>()
            val queueKeys = HashSet<String>()
            (queue + current).forEach { beatmap ->
                queueIds.add(beatmap.id)
                queueKeys.add(keyOf(beatmap))
                blockedIds.add(beatmap.id)
                blockedKeys.add(keyOf(beatmap))
            }

            val snapshot = safely { history.snapshot() }
            val recentIds =
                snapshot
                    ?.events
                    ?.asReversed()
                    ?.map { it.beatmapId }
                    ?.distinct()
                    ?.take(RECENT_LIMIT)
                    ?.toSet()
                    .orEmpty()
            if (avoidRepeats && snapshot != null && mix != AutoplayMix.FAMILIAR) {
                recentIds.forEach { id ->
                    blockedIds.add(id)
                    snapshot.tracks[id]?.let { blockedKeys.add(keyOf(it)) }
                }
            }

            val picked = ArrayList<Beatmap>(limit)

            fun consume(
                items: List<Beatmap>,
                cap: Int,
                requirePlayable: Boolean,
            ) {
                var taken = 0
                for (beatmap in items) {
                    if (picked.size >= limit || taken >= cap) return
                    if (beatmap.id <= 0L || beatmap.id in blockedIds) continue
                    if (requirePlayable && !isPlayable(beatmap)) continue
                    if (!blockedKeys.add(keyOf(beatmap))) continue
                    blockedIds.add(beatmap.id)
                    picked.add(beatmap)
                    taken++
                }
            }

            if (mix != AutoplayMix.ALL) {
                val source =
                    when (mix) {
                        AutoplayMix.FAMILIAR -> libraryCandidates(snapshot).shuffled()
                        AutoplayMix.POPULAR ->
                            safely {
                                    catalog
                                        .popular(current.modes.minOrNull() ?: 0, CATALOG_PAGE)
                                        .shuffled()
                                }
                                .orEmpty()
                                .ifEmpty {
                                    safely { catalog.trending().items.shuffled() }.orEmpty()
                                }
                        else -> {
                            val heard = snapshot?.events?.mapTo(HashSet()) { it.beatmapId }
                            safely { catalog.newReleases().items.shuffled() }
                                .orEmpty()
                                .filter { heard == null || it.id !in heard }
                        }
                    }
                consume(source, limit, requirePlayable = mix != AutoplayMix.FAMILIAR)
                return@withContext SmartShuffle.spread(picked)
            }

            val online: List<Pair<Int, List<Beatmap>>> = coroutineScope {
                val requests = ArrayList<Pair<Int, Deferred<List<Beatmap>>>>(4)
                current.artist
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { artist ->
                        requests.add(
                            ARTIST_CAP to
                                async { safely { catalog.search(query = artist).items }.orEmpty() },
                        )
                    }
                current.mapper
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { mapper ->
                        requests.add(
                            MAPPER_CAP to
                                async { safely { catalog.search(query = mapper).items }.orEmpty() },
                        )
                    }
                requests.add(
                    DISCOVER_CAP to
                        async { safely { catalog.trending().items.shuffled() }.orEmpty() },
                )
                requests.add(
                    DISCOVER_CAP to
                        async { safely { catalog.newReleases().items.shuffled() }.orEmpty() },
                )
                requests.map { (cap, deferred) -> cap to deferred.await() }
            }

            online.forEach { (cap, items) -> consume(items, cap, requirePlayable = true) }

            online.forEach { (_, items) -> consume(items, Int.MAX_VALUE, requirePlayable = true) }

            if (picked.size < MIN_ONLINE_RESULTS) {
                val pickedIds = picked.mapTo(HashSet()) { it.id }
                val libraryKeys =
                    HashSet<String>(queueKeys).also { keys ->
                        picked.forEach { keys.add(keyOf(it)) }
                    }

                val library =
                    libraryCandidates(snapshot).sortedBy { if (it.id in recentIds) 1 else 0 }
                for (beatmap in library) {
                    if (picked.size >= limit) break

                    if (beatmap.id <= 0L || beatmap.id in queueIds || beatmap.id in pickedIds)
                        continue
                    if (!libraryKeys.add(keyOf(beatmap))) continue
                    pickedIds.add(beatmap.id)
                    picked.add(beatmap)
                }
            }

            SmartShuffle.spread(picked)
        }

    fun replay(
        current: Beatmap,
        queue: List<Beatmap>,
        limit: Int = DEFAULT_LIMIT,
    ): List<Beatmap> {
        val earlier = queue.filter { it.id > 0L && it.id != current.id }.distinctBy { it.id }
        return SmartShuffle.order(earlier).take(limit)
    }

    private suspend fun libraryCandidates(snapshot: History?): List<Beatmap> {
        val favourites = safely { favorites?.snapshot() }.orEmpty().shuffled()
        val offline = safely { downloads?.sets?.first() }.orEmpty().map { it.beatmap }.shuffled()
        val frequent = snapshot?.mostPlayed.orEmpty().take(MOST_PLAYED_LIMIT).shuffled()
        return (favourites + offline + frequent).distinctBy { it.id }
    }

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            null
        }

    private fun isPlayable(beatmap: Beatmap): Boolean =
        beatmap.status.isBlank() || beatmap.status.lowercase(Locale.ROOT) in PLAYABLE_STATUSES

    private fun keyOf(beatmap: Beatmap): String =
        "${beatmap.title.trim().lowercase(Locale.ROOT)}|${beatmap.artist.trim().lowercase(Locale.ROOT)}"

    private companion object {
        private const val CATALOG_PAGE = 50
        const val DEFAULT_LIMIT = 10
        const val RECENT_LIMIT = 60
        const val MOST_PLAYED_LIMIT = 40
        const val MIN_ONLINE_RESULTS = 4
        const val ARTIST_CAP = 4
        const val MAPPER_CAP = 2
        const val DISCOVER_CAP = 3
        val PLAYABLE_STATUSES = setOf("ranked", "loved", "approved")
    }
}