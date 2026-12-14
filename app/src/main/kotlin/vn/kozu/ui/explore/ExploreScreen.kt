package vn.kozu.ui.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.kozu.R
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.CoverCard
import vn.kozu.ui.components.EmptyState
import vn.kozu.ui.components.HeaderTitle
import vn.kozu.ui.components.KozuLoading
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.MosaicCover
import vn.kozu.ui.components.NewsAction
import vn.kozu.ui.components.RefreshIndicator
import vn.kozu.ui.components.ScreenHeader
import vn.kozu.ui.components.SectionHeader
import vn.kozu.ui.components.SettingsAction
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.playbackIconVector
import vn.kozu.ui.components.rememberKozuHaptics
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.components.softTopEdge
import vn.kozu.ui.theme.KozuCookies

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    listState: LazyListState,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAllBeatmaps: () -> Unit,
    onRefresh: () -> Unit,
    isAppRefreshing: Boolean,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = viewModel(factory = ExploreViewModel.Factory),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val actions = LocalTrackActions.current
    val pullState = rememberPullToRefreshState()
    val haptics = rememberKozuHaptics()
    val refreshNow = {
        if (!ui.isRefreshing && !isAppRefreshing) {
            haptics.press()
            onRefresh()
        }
    }
    val refreshing = ui.isRefreshing || isAppRefreshing

    Column(modifier.fillMaxSize()) {
        ScreenHeader(
            leading = { HeaderTitle(stringResource(R.string.explore)) },
            actions = {
                NewsAction(onOpenNews)
                SettingsAction(onOpenSettings)
            },
        )

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = refreshNow,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                RefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().softTopEdge(listState).scrollMotionBlur(),
                contentPadding = PaddingValues(top = 24.dp, bottom = bottomPadding),
            ) {
                item(key = "library") {
                    Column {
                        SectionHeader(
                            title = stringResource(R.string.your_library),
                            onAction = onOpenLibrary,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (ui.collections.isEmpty()) {
                            Surface(
                                modifier =
                                    Modifier.padding(horizontal = 20.dp)
                                        .fillMaxWidth()
                                        .bounceClick(pressedScale = 0.98f, onClick = onOpenSearch),
                                shape = RoundedCornerShape(36.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                EmptyState(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    title = stringResource(R.string.start_your_collection),
                                    message =
                                        stringResource(
                                            R.string
                                                .like_songs_or_build_a_playlist_and_it_will_live_here,
                                        ),
                                    shape = KozuCookies.Soft9,
                                )
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                itemsIndexed(ui.collections, key = { _, c -> c.id }) { _, collection
                                    ->
                                    CollectionCard(collection) {
                                        if (collection.tracks.isNotEmpty())
                                            actions.play(collection.tracks, 0)
                                    }
                                }
                            }
                        }
                    }
                }

                if (ui.newReleases.isNotEmpty()) {
                    item(key = "new") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(title = stringResource(R.string.new_releases_text))
                            Spacer(Modifier.height(14.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(ui.newReleases, key = { _, b -> "new-${b.id}" }) {
                                    index,
                                    beatmap ->
                                    CoverCard(
                                        beatmap = beatmap,
                                        size = 164.dp,
                                        shape = RoundedCornerShape(34.dp),
                                        badge =
                                            beatmap.status.ifBlank {
                                                stringResource(R.string.new_label)
                                            },
                                        showPlay = true,
                                        onClick = { actions.play(ui.newReleases, index) },
                                    )
                                }
                            }
                        }
                    }
                } else if (ui.isLoading) {
                    item(key = "loading") { KozuLoading() }
                }

                item(key = "all-beatmaps") {
                    Column {
                        Spacer(Modifier.height(32.dp))
                        SectionHeader(
                            title = stringResource(R.string.all_beatmaps),
                            onAction = onOpenAllBeatmaps,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (ui.mix.isEmpty()) {
                            if (ui.isLoading) {
                                KozuLoading()
                            } else {
                                Text(
                                    stringResource(R.string.the_catalog_is_unavailable_right_now),
                                    modifier =
                                        Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            val preview = ui.mix.sortedByDescending { it.updatedAt }.take(10)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(
                                    preview,
                                    key = { _, beatmap -> "all-preview-${beatmap.id}" },
                                ) { index, beatmap ->
                                    CoverCard(
                                        beatmap = beatmap,
                                        size = 142.dp,
                                        shape = KozuCookies.forIndex(index),
                                        badge =
                                            beatmap.status.ifBlank {
                                                stringResource(R.string.beatmap_label)
                                            },
                                        onClick = { actions.play(preview, index) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (ui.listenAgain.isNotEmpty()) {
                    item(key = "again") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(title = stringResource(R.string.listen_again))
                            Spacer(Modifier.height(14.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(ui.listenAgain, key = { _, b -> "again-${b.id}" }) {
                                    index,
                                    beatmap ->
                                    CoverCard(
                                        beatmap = beatmap,
                                        size = 140.dp,
                                        shape = KozuCookies.forIndex(index),
                                        onClick = { actions.play(ui.listenAgain, index) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (ui.trending.isNotEmpty()) {
                    item(key = "trending-header") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(
                                title = stringResource(R.string.trending_now),
                                subtitle = stringResource(R.string.most_played_ranked_maps),
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                    val chart = ui.trending.take(6)
                    itemsIndexed(chart, key = { _, b -> "chart-${b.id}" }) { index, beatmap ->
                        Row(
                            modifier =
                                Modifier.padding(horizontal = 20.dp).padding(vertical = 1.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = (index + 1).toString(),
                                modifier = Modifier.width(40.dp),
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            )
                            TrackRow(
                                beatmap = beatmap,
                                shape = segmentedShape(index, chart.size, large = 24.dp),
                                modifier = Modifier.weight(1f),
                                onClick = { actions.play(chart, index) },
                            )
                        }
                    }
                }

                if (ui.artists.isNotEmpty()) {
                    item(key = "artists") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(
                                title = stringResource(R.string.explore_artists),
                                subtitle = stringResource(R.string.explore_artists_desc),
                            )
                            Spacer(Modifier.height(14.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                itemsIndexed(
                                    ui.artists,
                                    key = { _, artist -> "artist-${artist.name}" },
                                ) { _, artist ->
                                    ArtistCard(artist) { actions.play(artist.tracks, 0) }
                                }
                            }
                        }
                    }
                }

                ui.sections.forEach { section ->
                    item(key = "section-${section.key}") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(
                                title = stringResource(section.titleRes),
                                subtitle = stringResource(section.subtitleRes),
                            )
                            Spacer(Modifier.height(14.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement =
                                    Arrangement.spacedBy(
                                        if (section.style == ExploreSectionStyle.CIRCLE) 12.dp
                                        else 16.dp,
                                    ),
                            ) {
                                itemsIndexed(
                                    section.items,
                                    key = { _, b -> "${section.key}-${b.id}" },
                                ) { index, beatmap ->
                                    CoverCard(
                                        beatmap = beatmap,
                                        size =
                                            when (section.style) {
                                                ExploreSectionStyle.WIDE -> 196.dp
                                                ExploreSectionStyle.SQUARE -> 148.dp
                                                ExploreSectionStyle.CIRCLE -> 118.dp
                                            },
                                        shape =
                                            when (section.style) {
                                                ExploreSectionStyle.WIDE ->
                                                    RoundedCornerShape(40.dp)
                                                ExploreSectionStyle.SQUARE ->
                                                    KozuCookies.forIndex(index + 1)
                                                ExploreSectionStyle.CIRCLE -> CircleShape
                                            },
                                        large = section.style == ExploreSectionStyle.WIDE,
                                        onClick = { actions.play(section.items, index) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (ui.loved.isNotEmpty()) {
                    item(key = "loved") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            SectionHeader(title = stringResource(R.string.loved_by_the_community))
                            Spacer(Modifier.height(14.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(ui.loved, key = { _, b -> "loved-${b.id}" }) {
                                    index,
                                    beatmap ->
                                    CoverCard(
                                        beatmap = beatmap,
                                        size = 150.dp,
                                        shape = KozuCookies.forIndex(index + 2),
                                        onClick = { actions.play(ui.loved, index) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionCard(
    collection: LibraryCollection,
    onClick: () -> Unit,
) {
    val title = collection.titleRes?.let { stringResource(it) } ?: collection.title
    Surface(
        modifier = Modifier.width(310.dp).bounceClick(pressedScale = 0.97f, onClick = onClick),
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MosaicCover(collection.tracks)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        pluralStringResource(
                            R.plurals.song_count,
                            collection.tracks.size,
                            collection.tracks.size,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(collection.labelRes),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                playbackIconVector(LocalAppSettings.current.playbackIcon, false),
                                contentDescription = stringResource(R.string.play_item, title),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistCard(
    artist: ExploreArtist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.width(112.dp).bounceClick(pressedScale = 0.95f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BeatmapArt(
            beatmap = artist.tracks.first(),
            modifier = Modifier.size(112.dp),
            shape = CircleShape,
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
