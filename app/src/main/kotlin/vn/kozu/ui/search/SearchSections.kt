package vn.kozu.ui.search

import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import vn.kozu.ui.theme.Cookies
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.bounceClick

internal class SearchPerson(val name: String, val cover: Beatmap, val count: Int)

internal fun searchPeople(results: List<Beatmap>, selector: (Beatmap) -> String): List<SearchPerson> {
    val groups = LinkedHashMap<String, MutableList<Beatmap>>()
    results.forEach { beatmap ->
        val name = selector(beatmap).trim()
        if (name.isNotEmpty()) groups.getOrPut(name.lowercase()) { mutableListOf() }.add(beatmap)
    }
    return groups.values
        .map { SearchPerson(selector(it.first()).trim(), it.first(), it.size) }
        .take(12)
}

@Composable
internal fun SearchTopResult(beatmap: Beatmap, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 20.dp)) {
        SearchSectionHeader(
            title = stringResource(R.string.search_top_result),
            icon = Icons.Rounded.AutoAwesome,
            modifier = Modifier.padding(horizontal = 0.dp).offset(x = (-20).dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onPlay),
            shape = RoundedCornerShape(32.dp),
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BeatmapArt(
                    beatmap = beatmap,
                    modifier = Modifier.size(96.dp),
                    shape = RoundedCornerShape(24.dp),
                    followGlobalShape = false,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        beatmap.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        beatmap.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (beatmap.mapper.isNotBlank()) {
                        Text(
                            beatmap.mapper,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSecondaryContainer.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.play),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchPeopleRow(
    title: String,
    icon: ImageVector,
    people: List<SearchPerson>,
    onPick: (String) -> Unit,
    onSeeAll: () -> Unit,
) {
    Column {
        SearchSectionHeader(title = title, icon = icon, onSeeAll = onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(people, key = { it.name.lowercase() }) { person ->
                Column(
                    modifier =
                        Modifier.width(88.dp)
                            .bounceClick(pressedScale = 0.95f) { onPick(person.name) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BeatmapArt(
                        beatmap = person.cover,
                        modifier = Modifier.size(80.dp),
                        shape = CircleShape,
                        followGlobalShape = false,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        person.name,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal val SearchScopeLabels =
    listOf(R.string.search_scope_all, R.string.search_songs, R.string.artists, R.string.mappers)

@Composable
internal fun SearchScopeChips(selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(SearchScopeLabels) { index, label ->
            FilterChip(
                selected = selected == index,
                onClick = { onSelect(index) },
                label = { Text(stringResource(label)) },
                leadingIcon = {
                    Icon(
                        SearchScopeIcons[index],
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                shape = CircleShape,
            )
        }
    }
}

@Composable
internal fun SearchPersonRow(person: SearchPerson, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeatmapArt(
                beatmap = person.cover,
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                followGlobalShape = false,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    person.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.library_group_songs, person.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun SearchSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = Cookies.Soft9,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) { Text(stringResource(R.string.search_see_all)) }
        }
    }
}

internal val SearchScopeIcons =
    listOf(Icons.Rounded.AutoAwesome, Icons.Rounded.MusicNote, Icons.Rounded.Person, Icons.Rounded.Draw)
