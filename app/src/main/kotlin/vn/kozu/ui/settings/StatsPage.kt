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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import vn.kozu.R
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.theme.KozuMotion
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
    val emptyLabel = stringResource(R.string.nothing_to_show_yet_listen_to_a_few_songs_and_your_t)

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

        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatTile(
                AppStrings.get(R.string.s_listening_time),
                formatDuration(stats.totalMs),
                Modifier.weight(1.4f),
                highlight = true,
            )
            StatTile(AppStrings.get(R.string.plays), formatInt(stats.plays), Modifier.weight(1f))
            StatTile(
                AppStrings.get(R.string.s_active_days),
                stats.activeDays.toString(),
                Modifier.weight(1f),
            )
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
        RankedList(AppStrings.get(R.string.s_top_artists), stats.topArtists)
        Spacer(Modifier.height(22.dp))
        RankedList(AppStrings.get(R.string.s_top_mappers), stats.topMappers)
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
                    animationSpec = KozuMotion.spatial(),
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
