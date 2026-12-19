package vn.kozu.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.GameModes
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.bounceClick

internal val HomeModeFilters = listOf(-1, 0, 1, 2, 3)

internal fun List<Beatmap>.forMode(mode: Int): List<Beatmap> =
    if (mode < 0) this else filter { mode in it.modes }

@Composable
internal fun HomeModeChips(selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(HomeModeFilters) { _, mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                label = {
                    Text(
                        if (mode < 0) stringResource(R.string.search_scope_all)
                        else GameModes.label(mode),
                    )
                },
                shape = CircleShape,
            )
        }
    }
}

internal class HomeArtist(val name: String, val tracks: List<Beatmap>)

internal fun homeArtists(pools: List<List<Beatmap>>): List<HomeArtist> {
    val groups = LinkedHashMap<String, MutableList<Beatmap>>()
    val names = HashMap<String, String>()
    pools.flatten().distinctBy { it.id }.forEach { beatmap ->
        val name = beatmap.artist.trim()
        if (name.isEmpty()) return@forEach
        val key = name.lowercase()
        names.putIfAbsent(key, name)
        groups.getOrPut(key) { mutableListOf() }.add(beatmap)
    }
    return groups.map { (key, tracks) -> HomeArtist(names.getValue(key), tracks) }
        .sortedByDescending { it.tracks.size }
        .take(12)
}

@Composable
internal fun HomeArtistShelf(artists: List<HomeArtist>, onPlay: (HomeArtist) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(artists, key = { it.name.lowercase() }) { artist ->
            Column(
                modifier =
                    Modifier.width(96.dp).bounceClick(pressedScale = 0.95f) { onPlay(artist) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BeatmapArt(
                    beatmap = artist.tracks.first(),
                    modifier = Modifier.size(88.dp),
                    shape = CircleShape,
                    followGlobalShape = false,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    artist.name,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.library_group_songs, artist.tracks.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
