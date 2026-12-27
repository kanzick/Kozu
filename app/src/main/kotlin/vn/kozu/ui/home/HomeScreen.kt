package vn.kozu.ui.home

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import java.text.NumberFormat
import kotlin.math.pow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.OsuProfile
import vn.kozu.domain.model.QuickPicksLayout
import vn.kozu.domain.model.displayArtist
import vn.kozu.domain.model.displayTitle
import vn.kozu.ui.components.ContainedLoading
import vn.kozu.ui.components.CoverCard
import vn.kozu.ui.components.FullBeatmapArt
import vn.kozu.ui.components.HeaderControlSize
import vn.kozu.ui.components.HeaderMenu
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalNowPlaying
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.RefreshIndicator
import vn.kozu.ui.components.ScreenHeader
import vn.kozu.ui.components.SectionHeader
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.TrackPill
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassFill
import vn.kozu.ui.components.glassSurface
import vn.kozu.ui.components.headerTitleStyle
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.rememberHaptics
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.theme.Cookies
import vn.kozu.ui.theme.MorphShape
import vn.kozu.ui.theme.Motion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    listState: LazyListState,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onOpenNews: () -> Unit = {},
    onOpenAllBeatmaps: () -> Unit,
    onOpenRankPicks: (List<Beatmap>, Double) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenStats: () -> Unit,
    onRefresh: () -> Unit,
    isAppRefreshing: Boolean,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val appSettings = LocalAppSettings.current
    val actions = LocalTrackActions.current
    val rankPicks =
        ui.profile?.let { profile ->
            val local =
                rememberRankPicks(
                    profile = profile,
                    pools =
                        listOf(
                            ui.madeForYou,
                            ui.quickPicks,
                            ui.newReleases,
                            ui.trending,
                        ),
                )
            if (ui.recommended.isEmpty()) local
            else
                RankPicks(
                    all = ui.recommended,
                    target = local.target,
                    picks = ui.recommendedPicks.take(HOME_RANK_PICKS),
                )
        }
    val pullState = rememberPullToRefreshState()
    val haptics = rememberHaptics()
    val refreshNow = {
        if (!ui.isRefreshing && !isAppRefreshing) {
            haptics.press()
            onRefresh()
        }
    }
    val isInitialLoading =
        ui.isSplashing ||
            (ui.isLoading &&
                ui.quickPicks.isEmpty() &&
                ui.recent.isEmpty() &&
                ui.madeForYou.isEmpty())
    val refreshing = (ui.isRefreshing || isAppRefreshing) && !isInitialLoading
    var homeHeaderVisible by remember(listState) { mutableStateOf(true) }
    var popularMode by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(listState) {
        var previousPosition =
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .collect { position ->
                val scrollingDown =
                    position.first > previousPosition.first ||
                        (position.first == previousPosition.first &&
                            position.second > previousPosition.second)
                homeHeaderVisible = position == (0 to 0) || !scrollingDown
                previousPosition = position
            }
    }

    val refreshRotation =
        if (refreshing) {
            val transition = rememberInfiniteTransition(label = "home-refresh")
            val rotation by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 900, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                    label = "home-refresh-rotation",
                )
            rotation
        } else {
            pullState.distanceFraction.coerceIn(0f, 1f) * 180f
        }

    Column(modifier.fillMaxSize()) {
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
            if (isInitialLoading) {
                ContainedLoading()
            } else {
                val quickPicks = ui.quickPicks
                val recentTracks = ui.recent
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().scrollMotionBlur(),
                        contentPadding =
                            PaddingValues(top = HomeHeaderContentTop, bottom = bottomPadding),
                    ) {
                        ui.profile?.let { profile ->
                            item(key = "osu-profile") {
                                Column(Modifier.padding(top = 20.dp)) {
                                    OsuPulseCard(profile = profile)
                                }
                            }
                        }

                        if (appSettings.showQuickPicks && quickPicks.isNotEmpty()) {
                            item(key = "quick-picks") {
                                Column {
                                    Spacer(Modifier.height(28.dp))
                                    SectionHeader(title = stringResource(R.string.quick_picks))
                                    Spacer(Modifier.height(14.dp))
                                    QuickPicks(
                                        picks = quickPicks,
                                        layout = appSettings.quickPicksLayout,
                                        onPlay = { index -> actions.play(quickPicks, index) },
                                        onTogglePlayPause = actions::togglePlayPause,
                                        onMore = actions::openMenu,
                                    )
                                }
                            }
                        }

                        if (ui.allBeatmaps.isNotEmpty()) {
                            item(key = "all-beatmaps") {
                                Column(Modifier.padding(top = 28.dp)) {
                                    SectionHeader(
                                        title = stringResource(R.string.all_beatmaps),
                                        onAction = onOpenAllBeatmaps,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(
                                            ui.allBeatmaps,
                                            key = { _, beatmap -> "all-preview-${beatmap.id}" },
                                        ) { index, beatmap ->
                                            CoverCard(
                                                beatmap = beatmap,
                                                size = 142.dp,
                                                shape = Cookies.forIndex(index),
                                                badge =
                                                    beatmap.status.ifBlank {
                                                        stringResource(R.string.beatmap_label)
                                                    },
                                                onClick = { actions.play(ui.allBeatmaps, index) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (ui.similar.isNotEmpty()) {
                            item(key = "similar") {
                                Column(Modifier.padding(top = 28.dp)) {
                                    SectionHeader(
                                        title =
                                            stringResource(
                                                R.string.home_similar_to,
                                                ui.similarArtist,
                                            ),
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(
                                            ui.similar,
                                            key = { _, beatmap -> "similar-${beatmap.id}" },
                                        ) { index, beatmap ->
                                            CoverCard(
                                                beatmap = beatmap,
                                                size = 142.dp,
                                                shape = Cookies.forIndex(index + 3),
                                                badge =
                                                    beatmap.status.ifBlank {
                                                        stringResource(R.string.beatmap_label)
                                                    },
                                                onClick = { actions.play(ui.similar, index) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (recentTracks.isNotEmpty()) {
                            item(key = "recent") {
                                Column {
                                    Spacer(Modifier.height(32.dp))
                                    SectionHeader(title = stringResource(R.string.recently_played))
                                    Spacer(Modifier.height(14.dp))
                                    RecentlyPlayedGrid(recent = recentTracks) { index ->
                                        actions.play(recentTracks, index)
                                    }
                                }
                            }
                        }

                        ui.daily?.let { daily ->
                            item(key = "daily-challenge") {
                                Column {
                                    Spacer(Modifier.height(24.dp))
                                    OsuDashboardSection(
                                        title = stringResource(R.string.osu_daily),
                                    ) {
                                        OsuBeatmapRow(
                                            beatmap = daily.beatmap,
                                            index = 0,
                                            count = 1,
                                            meta = dailyMeta(daily, System.currentTimeMillis()),
                                            onClick = { actions.play(listOf(daily.beatmap), 0) },
                                        )
                                    }
                                }
                            }
                        }
                        val newRanked = ui.latestRanked
                        if (newRanked.isNotEmpty()) {
                            item(key = "new-ranked") {
                                Column {
                                    Spacer(Modifier.height(24.dp))
                                    OsuDashboardSection(
                                        title = stringResource(R.string.osu_new_ranked),
                                    ) {
                                        val now = System.currentTimeMillis()
                                        newRanked.forEachIndexed { index, beatmap ->
                                            OsuBeatmapRow(
                                                beatmap = beatmap,
                                                index = index,
                                                count = newRanked.size,
                                                meta = rankedMeta(beatmap, now),
                                                onClick = { actions.play(newRanked, index) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (ui.popular.any { it.isNotEmpty() }) {
                            item(key = "popular") {
                                val popular = ui.popular.getOrNull(popularMode).orEmpty()
                                Column {
                                    Spacer(Modifier.height(24.dp))
                                    OsuDashboardSection(
                                        title = stringResource(R.string.osu_popular),
                                        trailing = {
                                            OsuModeToggle(popularMode) { popularMode = it }
                                        },
                                    ) {
                                        popular.forEachIndexed { index, beatmap ->
                                            OsuBeatmapRow(
                                                beatmap = beatmap,
                                                index = index,
                                                count = popular.size,
                                                meta = popularMeta(beatmap),
                                                onClick = { actions.play(popular, index) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        rankPicks?.let { picks ->
                            if (picks.picks.isNotEmpty()) {
                                item(key = "rank-header") {
                                    Column {
                                        Spacer(Modifier.height(32.dp))
                                        SectionHeader(
                                            title = stringResource(R.string.picked_for_your_rank),
                                            subtitle =
                                                stringResource(
                                                    R.string.picked_rank_subtitle,
                                                    picks.target,
                                                ),
                                            onAction = { onOpenRankPicks(picks.all, picks.target) },
                                        )
                                        Spacer(Modifier.height(14.dp))
                                    }
                                }
                                itemsIndexed(
                                    picks.picks.take(HOME_RANK_PICKS),
                                    key = { _, b -> "rank-${b.id}" },
                                ) { index, beatmap ->
                                    TrackRow(
                                        beatmap = beatmap,
                                        shape =
                                            segmentedShape(
                                                index,
                                                picks.picks.take(HOME_RANK_PICKS).size,
                                            ),
                                        modifier =
                                            Modifier.padding(horizontal = 20.dp)
                                                .padding(vertical = 1.5.dp),
                                        onClick = {
                                            actions.play(picks.picks.take(HOME_RANK_PICKS), index)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = homeHeaderVisible,
                        modifier = Modifier.align(Alignment.TopCenter).zIndex(1f),
                        enter = slideInVertically { -it / 3 } + fadeIn(tween(160)),
                        exit = slideOutVertically { -it / 3 } + fadeOut(tween(120)),
                    ) {
                        ScreenHeader(
                            leading = {
                                Surface(
                                    modifier =
                                        Modifier.size(HeaderControlSize).graphicsLayer {
                                            rotationZ = refreshRotation
                                        },
                                    shape = Cookies.Soft9,
                                    color = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.kozu),
                                    style = headerTitleStyle(),
                                )
                            },
                            actions = {
                                HeaderMenu(
                                    onOpenNews = onOpenNews,
                                    onOpenSettings = onOpenSettings,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

private const val HOME_RANK_PICKS = 8
private const val RANK_PAGE_PICKS = 40
private val HomeHeaderContentTop = 96.dp

private class RankPicks(
    val all: List<Beatmap>,
    val target: Double,
    val picks: List<Beatmap> = all.take(HOME_RANK_PICKS),
)

private fun recommendedStars(pp: Double, taiko: Boolean): Double =
    if (taiko) pp.pow(0.35) * 0.27 else pp.pow(0.4) * 0.195

private fun recommendationScore(stars: Double, recommended: Double): Double {
    val difference = stars - recommended
    return if (difference >= 0) difference * 2 else -difference
}

@Composable
private fun rememberRankPicks(profile: OsuProfile, pools: List<List<Beatmap>>): RankPicks =
    remember(profile.pp, pools) {
        val pp = profile.pp.coerceAtLeast(0.0)
        val standard = recommendedStars(pp, taiko = false)
        val scored =
            pools
                .flatten()
                .distinctBy { it.id }
                .mapNotNull { beatmap ->
                    val recommended = recommendedStars(pp, taiko = beatmap.modes == setOf(1))
                    val stars =
                        beatmap.difficultyStars
                            .filter { it > 0.0 }
                            .ifEmpty {
                                listOf(beatmap.maxStars).filter { it > 0.0 }
                            }
                    stars
                        .minOfOrNull { recommendationScore(it, recommended) }
                        ?.let { beatmap to it }
                }
                .sortedBy { it.second }
                .take(RANK_PAGE_PICKS)
                .map { it.first }
        RankPicks(scored, standard)
    }

@Composable
private fun OsuPulseCard(profile: OsuProfile) {
    val context = LocalContext.current
    val ranks = profile.rankHistory.takeLast(90).filter { it > 0 }
    val numberFormat = NumberFormat.getIntegerInstance()
    Surface(
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(42.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = profile.username,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            "${profile.flag} ${profile.countryName} · ${profile.mode.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RankMetric(
                    title = stringResource(R.string.global_rank),
                    value =
                        if (profile.globalRank > 0) "#${numberFormat.format(profile.globalRank)}"
                        else stringResource(R.string.unranked),
                    modifier = Modifier.weight(1f),
                )
                RankMetric(
                    title = stringResource(R.string.country_rank),
                    value =
                        if (profile.countryRank > 0) "#${numberFormat.format(profile.countryRank)}"
                        else "—",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            OsuRankHistoryChart(profile.rankHistory)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.text_90_days),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.today),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OsuStat("pp", numberFormat.format(profile.pp.toLong()), Modifier.weight(1f))
                OsuStat(
                    stringResource(R.string.plays),
                    compactOsuCount(profile.playCount),
                    Modifier.weight(1f),
                )
                OsuStat(
                    stringResource(R.string.play_time),
                    formatOsuPlayTime(context, profile.playTimeSeconds),
                    Modifier.weight(1.2f),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RankMetric(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OsuStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun compactOsuCount(value: Int): String =
    when {
        value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
        value >= 10_000 -> "%.1fK".format(value / 1_000.0)
        else -> NumberFormat.getIntegerInstance().format(value)
    }

private fun formatOsuPlayTime(
    context: Context,
    seconds: Long,
): String {
    val hours = seconds.coerceAtLeast(0) / 3_600
    val days = hours / 24
    return if (days > 0) {
        context.getString(R.string.duration_days_hours, days, hours % 24)
    } else {
        context.getString(R.string.duration_hours, hours)
    }
}

@Composable
private fun OsuRankHistoryChart(values: List<Int>) {
    val color = MaterialTheme.colorScheme.primary
    val ranks = values.takeLast(90).filter { it > 0 }
    if (ranks.isEmpty()) {
        Text(
            stringResource(R.string.no_rank_history),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 10.dp),
        )
        return
    }
    val minRank = ranks.minOrNull()?.toFloat() ?: return
    val maxRank = ranks.maxOrNull()?.toFloat() ?: return
    val padding = ((maxRank - minRank) * 0.08f).coerceAtLeast(1f)
    val chartMin = (minRank - padding).coerceAtLeast(1f)
    val chartMax = maxRank + padding
    val chartRange = (chartMax - chartMin).coerceAtLeast(1f)
    Canvas(
        modifier = Modifier.fillMaxWidth().height(58.dp),
    ) {
        val points = ranks.mapIndexed { index, rank ->
            val x =
                if (ranks.size == 1) size.width else index.toFloat() / ranks.lastIndex * size.width
            val y = ((rank - chartMin) / chartRange * size.height).coerceIn(0f, size.height)
            androidx.compose.ui.geometry.Offset(x, y)
        }
        val linePath =
            Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
        val areaPath =
            Path().apply {
                moveTo(points.first().x, size.height)
                lineTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, size.height)
                close()
            }
        drawPath(
            areaPath,
            brush =
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0.01f)),
                ),
        )
        drawPath(
            linePath,
            color,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
        val lastPoint = points.last()
        drawCircle(color.copy(alpha = 0.22f), radius = 8.dp.toPx(), center = lastPoint)
        drawCircle(color, radius = 4.dp.toPx(), center = lastPoint)
    }
}

@Composable
private fun QuickPicks(
    picks: List<Beatmap>,
    layout: QuickPicksLayout,
    onPlay: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onMore: (Beatmap) -> Unit,
) {
    when (layout) {
        QuickPicksLayout.CAROUSEL -> {
            QuickPicksCarousel(
                picks = picks,
                onPlay = onPlay,
                onTogglePlayPause = onTogglePlayPause,
                onMore = onMore,
            )
        }

        QuickPicksLayout.PIXEL -> {
            QuickPicksPixel(
                picks = picks,
                onPlay = onPlay,
                onTogglePlayPause = onTogglePlayPause,
                onMore = onMore,
            )
        }

        QuickPicksLayout.SEKAI -> {
            QuickPicksSekai(
                picks = picks,
                onPlay = onPlay,
                onTogglePlayPause = onTogglePlayPause,
                onMore = onMore,
            )
        }

        QuickPicksLayout.COMPACT -> {
            val colors = MaterialTheme.colorScheme
            val palette =
                listOf(
                    colors.primaryContainer to colors.onPrimaryContainer,
                    colors.secondaryContainer to colors.onSecondaryContainer,
                    colors.tertiaryContainer to colors.onTertiaryContainer,
                    colors.surfaceContainerHighest to colors.onSurface,
                )
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().height(56.dp * 2 + 10.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(picks.size) { index ->
                    val (container, content) = palette[index % palette.size]
                    TrackPill(
                        beatmap = picks[index],
                        containerColor = container,
                        contentColor = content,
                        onClick = { onPlay(index) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickPicksCarousel(
    picks: List<Beatmap>,
    onPlay: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onMore: (Beatmap) -> Unit,
) {
    val nowPlaying = LocalNowPlaying.current
    var focusedIndex by remember { mutableIntStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val heroHeight =
            when {
                maxWidth >= 840.dp -> 380.dp
                maxWidth >= 600.dp -> 356.dp
                else -> 332.dp
            }
        val heroWidth = (maxWidth - 48.dp).coerceAtLeast(232.dp).coerceAtMost(440.dp)

        HorizontalCenteredHeroCarousel(
            state = rememberCarouselState { picks.size },
            preferredItemWidth = heroWidth,
            itemSpacing = 10.dp,
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(bottom = QuickPickMoreButtonSize - QuickPickMoreButtonOverlap)
                    .height(heroHeight),
        ) { index ->
            val beatmap = picks[index]
            val isActive = nowPlaying.beatmapId == beatmap.id
            QuickPickHeroCard(
                beatmap = beatmap,
                isActive = isActive,
                isPlaying = nowPlaying.isPlaying,
                onClick = { if (isActive) onTogglePlayPause() else onPlay(index) },
                onLongClick = { onMore(beatmap) },
                onFocused = { focusedIndex = index },
            )
        }

        Surface(
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(end = 28.dp)
                    .size(QuickPickMoreButtonSize)
                    .bounceClick(
                        onClick = { onMore(picks[focusedIndex.coerceIn(0, picks.lastIndex)]) },
                    )
                    .glassSurface(RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = glassContainerColor(MaterialTheme.colorScheme.primaryContainer),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = stringResource(R.string.more_options),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

private val QuickPickMoreButtonSize = 56.dp
private val QuickPickMoreButtonOverlap = 9.dp
private val QuickPickCardShape = RoundedCornerShape(28.dp)

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
private fun CarouselItemScope.QuickPickHeroCard(
    beatmap: Beatmap,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit,
) {
    val settings = LocalAppSettings.current
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val drawInfo = carouselItemDrawInfo
    val latestOnFocused by rememberUpdatedState(onFocused)
    LaunchedEffect(drawInfo) {
        snapshotFlow { drawInfo.maxSize > 0f && drawInfo.size >= drawInfo.maxSize * 0.5f }
            .distinctUntilChanged()
            .filter { it }
            .collect { latestOnFocused() }
    }

    val isActivelyPlaying = isActive && isPlaying
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val morphProgress by
        animateFloatAsState(
            targetValue = if (isActivelyPlaying) 1f else 0f,
            animationSpec = Motion.spatial(),
            label = "quick-pick-play-morph",
        )
    val playButtonColor by
        animateColorAsState(
            targetValue = glassFill(if (isActive) colors.tertiaryContainer else colors.primary),
            animationSpec = Motion.effects(),
            label = "quick-pick-play-color",
        )
    val playLabel = stringResource(if (isActivelyPlaying) R.string.pause else R.string.play)

    Box(
        modifier =
            Modifier.fillMaxSize()
                .clip(QuickPickCardShape)
                .maskClip(QuickPickCardShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptics.press()
                        onLongClick()
                    },
                ),
    ) {
        FullBeatmapArt(
            beatmap = beatmap,
            modifier = Modifier.fillMaxSize(),
            shape = QuickPickCardShape,
            followGlobalShape = false,
            wrapToImage = false,
        )
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.52f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, bottom = 16.dp)
                    .graphicsLayer {
                        val visibleFraction =
                            if (drawInfo.maxSize > 0f) drawInfo.size / drawInfo.maxSize else 1f
                        alpha = ((visibleFraction - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    },
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = beatmap.displayTitle(settings.preferUnicode),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = beatmap.displayArtist(settings.preferUnicode),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(64.dp)
                        .clip(MorphShape(morph, morphProgress.coerceIn(0f, 1f)))
                        .background(playButtonColor)
                        .clickable(
                            onClickLabel = playLabel,
                            role = Role.Button,
                            onClick = onClick,
                        ),
            ) {
                Icon(
                    imageVector =
                        if (isActivelyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = playLabel,
                    tint =
                        if (isGlassActive()) Color.White
                        else if (isActive) colors.onTertiaryContainer else colors.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun RecentlyPlayedGrid(
    recent: List<Beatmap>,
    onPlay: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val palette =
        listOf(
            colors.primaryContainer to colors.onPrimaryContainer,
            colors.secondaryContainer to colors.onSecondaryContainer,
            colors.tertiaryContainer to colors.onTertiaryContainer,
            colors.surfaceContainerHighest to colors.onSurface,
        )
    LazyHorizontalGrid(
        rows = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(56.dp * 3 + 10.dp * 2),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(recent.size) { index ->
            val (container, content) = palette[index % palette.size]
            TrackPill(
                beatmap = recent[index],
                containerColor = container,
                contentColor = content,
                onClick = { onPlay(index) },
            )
        }
    }
}