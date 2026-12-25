package vn.kozu.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.theme.Motion
import vn.kozu.util.AppStrings
import vn.kozu.util.formatDuration

@Composable
fun StatsPage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val range by viewModel.range.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val actions = LocalTrackActions.current

    val periodTitle = stringResource(R.string.period)
    val topSongsTitle = stringResource(R.string.top_songs)
    val emptyLabel = stringResource(R.string.nothing_show_yet)

    SettingsScaffold(title = stringResource(R.string.listening_stats_text), onBack = onBack) {
        SettingsSection(title = null) {
            choice(
                icon = Icons.Rounded.DateRange,
                title = periodTitle,
                value = range,
                options = StatsRange.entries.toList(),
                label = { it.label },
                onSelect = viewModel::setRange,
            )
        }
        Spacer(Modifier.height(6.dp))

        StatsHero(range.label, formatDuration(stats.totalMs))
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsMiniTile(
                    AppStrings.get(R.string.plays),
                    formatInt(stats.plays),
                    Modifier.weight(1f),
                )
                StatsMiniTile(
                    AppStrings.get(R.string.active_days),
                    stats.activeDays.toString(),
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsMiniTile(
                    stringResource(R.string.artists),
                    formatInt(stats.topArtists.size),
                    Modifier.weight(1f),
                )
                StatsMiniTile(
                    stringResource(R.string.mappers),
                    formatInt(stats.topMappers.size),
                    Modifier.weight(1f),
                )
            }
            stats.topArtists.firstOrNull()?.let { (name, count) ->
                FavouriteArtistCard(
                    name,
                    count,
                    stats.topTracks.firstOrNull { it.first.artist == name }?.first,
                )
            }
            stats.topTracks.firstOrNull()?.let { (beatmap, count) ->
                FavouriteSongCard(beatmap, count) { actions.play(listOf(beatmap), 0) }
            }
        }
        if (stats.topArtists.size > 1) {
            Spacer(Modifier.height(8.dp))
            ArtistBreakdownCard(stats.topArtists)
        }
        Spacer(Modifier.height(16.dp))

        if (stats.dayMs.isNotEmpty()) {
            SettingsCard(modifier = Modifier.padding(horizontal = 14.dp)) {
                Text(
                    stringResource(R.string.daily_listening),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(14.dp))
                DayBars(stats.dayMs)
            }
            Spacer(Modifier.height(20.dp))
        }

        if (stats.topTracks.isEmpty()) {
            SettingsSection(title = null) {
                entry(
                    icon = Icons.Rounded.BarChart,
                    title = topSongsTitle,
                    description = emptyLabel,
                )
            }
            return@SettingsScaffold
        }

        SettingsSectionTitle(topSongsTitle)
        val queue = stats.topTracks.map { it.first }
        Column(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            stats.topTracks.forEachIndexed { index, (beatmap, count) ->
                TrackRow(
                    beatmap = beatmap,
                    shape = groupShape(index, stats.topTracks.size),
                    onClick = { actions.play(queue, index) },
                    trailing = {
                        Text(
                            "$count×",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        RankedList(AppStrings.get(R.string.top_artists), stats.topArtists)
        Spacer(Modifier.height(22.dp))
        RankedList(AppStrings.get(R.string.top_mappers), stats.topMappers)
    }
}

@Composable
private fun DayBars(values: List<Long>) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Row(
        modifier = Modifier.fillMaxWidth().height(110.dp),
        horizontalArrangement = Arrangement.spacedBy(if (values.size > 14) 3.dp else 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { index, ms ->
            val fraction by
                animateFloatAsState(
                    targetValue = if (ms <= 0L) 0.06f else (ms.toFloat() / max).coerceIn(0.1f, 1f),
                    animationSpec = Motion.spatial(),
                    label = "dayBar$index",
                )
            Box(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight(fraction.coerceIn(0f, 1f))
                        .background(
                            if (ms > 0L) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            CircleShape,
                        ),
            )
        }
    }
}

@Composable
private fun RankedList(
    title: String,
    items: List<Pair<String, Int>>,
) {
    if (items.isEmpty()) return
    val max = items.first().second.coerceAtLeast(1)
    SettingsSection(title = title) {
        items.forEach { (name, count) ->
            custom {
                PrefItem(
                    title = name,
                    description = pluralStringResource(R.plurals.play_count, count, count),
                    content = {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { count.toFloat() / max },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun StatsHero(rangeLabel: String, duration: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        shape = RoundedCornerShape(36.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Surface(
                shape = CircleShape,
                color = colors.onPrimaryContainer.copy(alpha = 0.12f),
                contentColor = colors.onPrimaryContainer,
            ) {
                Text(
                    rangeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.stats_total_time),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                duration,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun StatsMiniTile(label: String, value: String, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FavouriteArtistCard(name: String, count: Int, cover: Beatmap?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cover != null) {
                BeatmapArt(
                    beatmap = cover,
                    modifier = Modifier.size(84.dp),
                    shape = CircleShape,
                    followGlobalShape = false,
                )
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.stats_favourite_artist),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.play_count, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun FavouriteSongCard(beatmap: Beatmap, count: Int, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onPlay),
        shape = RoundedCornerShape(32.dp),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeatmapArt(
                beatmap = beatmap,
                modifier = Modifier.size(84.dp),
                shape = RoundedCornerShape(24.dp),
                followGlobalShape = false,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.stats_favourite_song),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    beatmap.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    beatmap.artist +
                        " · " +
                        pluralStringResource(R.plurals.play_count, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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

@Composable
private fun ArtistBreakdownCard(artists: List<Pair<String, Int>>) {
    val colors = MaterialTheme.colorScheme
    val palette =
        listOf(
            colors.primary,
            colors.secondary,
            colors.tertiary,
            colors.primaryContainer,
            colors.secondaryContainer,
        )
    val top = artists.take(5)
    val total = artists.sumOf { it.second }.coerceAtLeast(1)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        shape = RoundedCornerShape(32.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(R.string.stats_artist_breakdown),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(14.dp).clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                top.forEachIndexed { index, (_, count) ->
                    Box(
                        Modifier.weight(count.toFloat().coerceAtLeast(1f))
                            .fillMaxHeight()
                            .background(palette[index % palette.size]),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            top.forEachIndexed { index, (name, count) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(12.dp)
                            .clip(CircleShape)
                            .background(palette[index % palette.size]),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${(count * 100f / total).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
