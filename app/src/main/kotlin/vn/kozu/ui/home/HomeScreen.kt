package vn.kozu.ui.home

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import java.text.NumberFormat
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.ListeningStats
import vn.kozu.domain.model.OsuProfile
import vn.kozu.domain.model.QuickPicksLayout
import vn.kozu.domain.model.YourMixStyle
import vn.kozu.domain.model.displayArtist
import vn.kozu.domain.model.displayTitle
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.FullBeatmapArt
import vn.kozu.ui.components.KozuContainedLoading
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalNowPlaying
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.NewsAction
import vn.kozu.ui.components.RefreshIndicator
import vn.kozu.ui.components.ScreenHeader
import vn.kozu.ui.components.SectionHeader
import vn.kozu.ui.components.SettingsAction
import vn.kozu.ui.components.TrackPill
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassFill
import vn.kozu.ui.components.glassSurface
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.rememberKozuHaptics
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.components.softTopEdge
import vn.kozu.ui.theme.KozuCookies
import vn.kozu.ui.theme.KozuMotion
import vn.kozu.ui.theme.MorphShape
import vn.kozu.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    listState: LazyListState,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onOpenNews: () -> Unit = {},
    onOpenExplore: () -> Unit,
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
    val pullState = rememberPullToRefreshState()
    val haptics = rememberKozuHaptics()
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
                ui.mix.isEmpty() &&
                ui.recent.isEmpty() &&
                ui.madeForYou.isEmpty())
    val refreshing = (ui.isRefreshing || isAppRefreshing) && !isInitialLoading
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
        ScreenHeader(
            leading = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Row(
                        modifier =
                            Modifier.padding(start = 10.dp, end = 22.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier =
                                Modifier.size(40.dp).graphicsLayer { rotationZ = refreshRotation },
                            shape = KozuCookies.Soft9,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.kozu),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }
            },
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
            if (isInitialLoading) {
                KozuContainedLoading()
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().softTopEdge(listState).scrollMotionBlur(),
                    contentPadding = PaddingValues(top = 24.dp, bottom = bottomPadding),
                ) {
                    item(key = "greeting") { Greeting() }

                    ui.profile?.let { profile ->
                        item(key = "osu-profile") {
                            Column(Modifier.padding(top = 20.dp)) {
                                OsuPulseCard(profile = profile)
                            }
                        }
                    }

                    if (appSettings.showQuickPicks && ui.quickPicks.isNotEmpty()) {
                        item(key = "quick-picks") {
                            Column {
                                Spacer(Modifier.height(28.dp))
                                SectionHeader(title = stringResource(R.string.quick_picks))
                                Spacer(Modifier.height(14.dp))
                                QuickPicks(
                                    picks = ui.quickPicks,
                                    layout = appSettings.quickPicksLayout,
                                    onPlay = { index -> actions.play(ui.quickPicks, index) },
                                    onTogglePlayPause = actions::togglePlayPause,
                                    onMore = actions::openMenu,
                                )
                            }
                        }
                    }

                    if (appSettings.showMixCard) {
                        item(key = "mix") {
                            var playedOrder by
                                remember(ui.mix) { mutableStateOf<List<Beatmap>?>(null) }
                            Column {
                                Spacer(Modifier.height(28.dp))
                                YourMix(
                                    style = appSettings.yourMixStyle,
                                    mix = playedOrder ?: ui.mix,
                                    totalCount = ui.mix.size,
                                    onShuffle = {
                                        playedOrder = actions.playShuffledWithOrder(ui.mix)
                                    },
                                )
                            }
                        }
                    }

                    if (ui.recent.isNotEmpty()) {
                        item(key = "recent") {
                            Column {
                                Spacer(Modifier.height(32.dp))
                                SectionHeader(title = stringResource(R.string.recently_played))
                                Spacer(Modifier.height(14.dp))
                                RecentlyPlayedGrid(recent = ui.recent) { index ->
                                    actions.play(ui.recent, index)
                                }
                            }
                        }
                    }

                    item(key = "stats") {
                        Column {
                            Spacer(Modifier.height(32.dp))
                            ListeningStatsCard(
                                stats = ui.stats,
                                onOpenHistory = onOpenStats,
                                onPlayTop = { top -> actions.play(listOf(top), 0) },
                            )
                        }
                    }

                    if (ui.madeForYou.isNotEmpty()) {
                        item(key = "made-header") {
                            Column {
                                Spacer(Modifier.height(32.dp))
                                SectionHeader(
                                    title = stringResource(R.string.osu_updates),
                                    subtitle = stringResource(R.string.recently_updated_beatmaps),
                                    onAction = onOpenExplore,
                                )
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                        itemsIndexed(ui.madeForYou, key = { _, b -> "made-${b.id}" }) {
                            index,
                            beatmap ->
                            TrackRow(
                                beatmap = beatmap,
                                shape = segmentedShape(index, ui.madeForYou.size),
                                modifier =
                                    Modifier.padding(horizontal = 20.dp).padding(vertical = 1.5.dp),
                                onClick = { actions.play(ui.madeForYou, index) },
                            )
                        }
                    }
                }
            }
        }
    }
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
            stringResource(R.string.rank_history_is_not_available_yet),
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
private fun Greeting() {
    var currentTime by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            val millisUntilNextMinute =
                60_000L - now.get(Calendar.SECOND) * 1_000L - now.get(Calendar.MILLISECOND)
            delay(millisUntilNextMinute)
            currentTime = Calendar.getInstance()
        }
    }
    val greetingResource =
        homeGreetingStringResource(
            currentTime.get(Calendar.HOUR_OF_DAY),
            currentTime.get(Calendar.MINUTE),
        )
    val line = stringResource(greetingResource)
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(
            text = line,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun homeGreetingStringResource(hourOfDay: Int, minute: Int): Int =
    when {
        (hourOfDay == 7 || hourOfDay == 19) && minute == 27 -> R.string.greeting_when_you_see_it
        hourOfDay in 5..11 -> R.string.greeting_morning
        hourOfDay in 12..17 -> R.string.greeting_afternoon
        hourOfDay in 18..22 -> R.string.greeting_evening
        else -> R.string.greeting_late_night
    }

@Composable
private fun YourMix(
    style: YourMixStyle,
    mix: List<Beatmap>,
    totalCount: Int,
    onShuffle: () -> Unit,
) {
    when (style) {
        YourMixStyle.CARD -> YourMixCard(mix, totalCount, onShuffle)
        YourMixStyle.BAND -> YourMixBand(mix, totalCount, onShuffle)
        YourMixStyle.BACKDROP -> YourMixBackdrop(mix, totalCount, onShuffle)
    }
}

@Composable
private fun MixThumbs(
    mix: List<Beatmap>,
    size: Dp,
    overlap: Dp,
) {
    if (mix.isEmpty()) return
    val shown = mix.take(3)
    Box(Modifier.size(width = size + (size - overlap) * (shown.size - 1), height = size)) {
        shown.forEachIndexed { index, beatmap ->
            BeatmapArt(
                beatmap = beatmap,
                modifier = Modifier.offset(x = (size - overlap) * index).size(size),
                shape =
                    when (index) {
                        0 -> KozuCookies.Flower8
                        1 -> CircleShape
                        else -> KozuCookies.Bold6
                    },
            )
        }
    }
}

@Composable
private fun MixShuffleButton(onShuffle: () -> Unit) {
    Surface(
        modifier = Modifier.size(64.dp).bounceClick(pressedScale = 0.88f, onClick = onShuffle),
        shape = KozuCookies.Soft9,
        color = glassFill(MaterialTheme.colorScheme.primary),
        contentColor = if (isGlassActive()) Color.White else MaterialTheme.colorScheme.onPrimary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.play_your_mix_shuffled),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun YourMixBand(
    mix: List<Beatmap>,
    totalCount: Int,
    onShuffle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(colors.primaryContainer, colors.tertiaryContainer),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.your_mix_card_title),
                    style = MaterialTheme.typography.displaySmall,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.mix_refreshed_daily, totalCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalContentColor.current.copy(alpha = 0.78f),
                )
                if (mix.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    MixThumbs(mix, size = 52.dp, overlap = 14.dp)
                }
            }
            MixShuffleButton(onShuffle)
        }
    }
}

@Composable
private fun YourMixBackdrop(
    mix: List<Beatmap>,
    totalCount: Int,
    onShuffle: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().height(250.dp)) {
        mix.firstOrNull()?.let { cover ->
            FullBeatmapArt(
                beatmap = cover,
                modifier = Modifier.fillMaxSize().blur(36.dp),
                shape = RectangleShape,
                followGlobalShape = false,
                wrapToImage = false,
            )
        }
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to surface,
                        0.3f to surface.copy(alpha = 0.25f),
                        0.7f to surface.copy(alpha = 0.25f),
                        1f to surface,
                    ),
                ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 28.dp)) {
            MixThumbs(mix, size = 60.dp, overlap = 16.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.your_mix_card_title),
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = stringResource(R.string.mix_refreshed_daily, totalCount),
                style = MaterialTheme.typography.labelLarge,
                color = LocalContentColor.current.copy(alpha = 0.78f),
            )
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 28.dp)) {
            MixShuffleButton(onShuffle)
        }
    }
}

@Composable
private fun YourMixCard(
    mix: List<Beatmap>,
    totalCount: Int,
    onShuffle: () -> Unit,
) {
    Surface(
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        shape = RoundedCornerShape(44.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(Modifier.padding(start = 26.dp, end = 22.dp, top = 24.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val big = MaterialTheme.typography.displayLarge.copy(lineHeight = 56.sp)
                    Text(stringResource(R.string.your_mix_card_title), style = big)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.todays_mix_for_you),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                    )
                }
                Surface(
                    modifier =
                        Modifier.size(96.dp).bounceClick(pressedScale = 0.88f, onClick = onShuffle),
                    shape = KozuCookies.Soft9,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.play_your_mix_shuffled),
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
            }
            if (mix.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 164.dp, height = 84.dp)) {
                        mix.take(3).forEachIndexed { index, beatmap ->
                            BeatmapArt(
                                beatmap = beatmap,
                                modifier = Modifier.offset(x = 40.dp * index).size(84.dp),
                                shape =
                                    when (index) {
                                        0 -> KozuCookies.Flower8
                                        1 -> CircleShape
                                        else -> KozuCookies.Bold6
                                    },
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.mix_refreshed_daily, totalCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
        }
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
    val haptics = rememberKozuHaptics()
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
            animationSpec = KozuMotion.spatial(),
            label = "quick-pick-play-morph",
        )
    val playButtonColor by
        animateColorAsState(
            targetValue = glassFill(if (isActive) colors.tertiaryContainer else colors.primary),
            animationSpec = KozuMotion.effects(),
            label = "quick-pick-play-color",
        )
    val playLabel = stringResource(if (isActivelyPlaying) R.string.s_pause else R.string.play)

    Box(
        modifier =
            Modifier.fillMaxSize()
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

@Composable
private fun ListeningStatsCard(
    stats: ListeningStats,
    onOpenHistory: () -> Unit,
    onPlayTop: (Beatmap) -> Unit,
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        shape = RoundedCornerShape(40.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.listening_stats),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        stringResource(R.string.week_to_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    modifier = Modifier.size(48.dp).bounceClick(onClick = onOpenHistory),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.open_history),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = formatDuration(context, stats.totalMs),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )

            Spacer(Modifier.height(16.dp))
            Row {
                StatBlock(
                    stringResource(R.string.total_plays),
                    stats.plays.toString(),
                    Modifier.weight(1f),
                )
                StatBlock(
                    stringResource(R.string.avg_per_day),
                    formatDuration(context, stats.avgPerDayMs),
                    Modifier.weight(1f),
                )
            }

            val top = stats.topTrack
            if (top != null) {
                Spacer(Modifier.height(16.dp))
                Column(Modifier.bounceClick(pressedScale = 0.98f) { onPlayTop(top) }) {
                    Text(
                        stringResource(R.string.top_track),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        top.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.top_track_plays, top.artist, stats.topTrackPlays),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.play_a_few_songs_and_your_week_will_show_up_here),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))
            WeekBars(stats)
        }
    }
}

@Composable
private fun StatBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun WeekBars(stats: ListeningStats) {
    val max = (stats.dayMs.maxOrNull() ?: 0L).coerceAtLeast(1L)

    val letters =
        listOf(
            stringResource(R.string.weekday_letter_mon),
            stringResource(R.string.weekday_letter_tue),
            stringResource(R.string.weekday_letter_wed),
            stringResource(R.string.weekday_letter_thu),
            stringResource(R.string.weekday_letter_fri),
            stringResource(R.string.weekday_letter_sat),
            stringResource(R.string.weekday_letter_sun),
        )
    Row(
        modifier = Modifier.fillMaxWidth().height(112.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stats.dayMs.forEachIndexed { index, ms ->
            val fraction by
                animateFloatAsState(
                    targetValue = if (ms <= 0L) 0.1f else (ms.toFloat() / max).coerceIn(0.14f, 1f),
                    animationSpec = KozuMotion.spatial(),
                    label = "bar$index",
                )
            val color =
                when {
                    index == stats.todayIndex -> MaterialTheme.colorScheme.primary
                    index < stats.todayIndex -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .fillMaxHeight(fraction.coerceIn(0f, 1f))
                            .background(color, CircleShape),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = letters[index],
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
