package vn.kozu.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.absoluteValue
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.FullBeatmapArt
import vn.kozu.ui.components.LocalNowPlaying
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.rememberHaptics

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickPicksPixel(
    picks: List<Beatmap>,
    onPlay: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onMore: (Beatmap) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val palette =
        listOf(
            colors.primaryContainer to colors.onPrimaryContainer,
            colors.secondaryContainer to colors.onSecondaryContainer,
            colors.tertiaryContainer to colors.onTertiaryContainer,
        )
    val listState = rememberLazyListState()
    val nowPlaying = LocalNowPlaying.current
    LazyRow(
        state = listState,
        flingBehavior = rememberSnapFlingBehavior(listState),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(picks, key = { index, beatmap -> "$index-${beatmap.id}" }) { index, beatmap ->
            val (container, content) = palette[index % palette.size]
            val active = nowPlaying.beatmapId == beatmap.id
            val playing = active && nowPlaying.isPlaying
            Surface(
                modifier =
                    Modifier.width(172.dp)
                        .graphicsLayer {
                            val info =
                                listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    it.index == index
                                }
                            val viewport = listState.layoutInfo.viewportEndOffset.toFloat()
                            if (info != null && viewport > 0f) {
                                val center = info.offset + info.size / 2f
                                val distance = ((center - viewport / 2f) / viewport).absoluteValue
                                val scale = 1f - 0.06f * distance.coerceIn(0f, 1f)
                                scaleX = scale
                                scaleY = scale
                            }
                        }
                        .clip(RoundedCornerShape(30.dp))
                        .combinedClickable(
                            onClick = { if (active) onTogglePlayPause() else onPlay(index) },
                            onLongClick = { onMore(beatmap) },
                        ),
                shape = RoundedCornerShape(30.dp),
                color = container,
                contentColor = content,
            ) {
                Column(Modifier.padding(10.dp)) {
                    BeatmapArt(
                        beatmap = beatmap,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        shape = RoundedCornerShape(22.dp),
                        large = true,
                        followGlobalShape = false,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().padding(start = 4.dp)) {
                        Column(Modifier.fillMaxWidth().padding(end = 44.dp)) {
                            Text(
                                beatmap.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                beatmap.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = content.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.CenterEnd).size(38.dp),
                            shape = CircleShape,
                            color = content.copy(alpha = 0.14f),
                            contentColor = content,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription =
                                        stringResource(
                                            if (playing) R.string.pause else R.string.play,
                                        ),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickPicksSekai(
    picks: List<Beatmap>,
    onPlay: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onMore: (Beatmap) -> Unit,
) {
    val pagerState = rememberPagerState { picks.size }
    val nowPlaying = LocalNowPlaying.current
    val haptics = rememberHaptics()
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().height(400.dp),
        contentPadding = PaddingValues(horizontal = 28.dp),
        pageSpacing = 12.dp,
        key = { "$it-${picks[it].id}" },
    ) { page ->
        val beatmap = picks[page]
        val active = nowPlaying.beatmapId == beatmap.id
        val shape = RoundedCornerShape(36.dp)
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val offset =
                            (pagerState.currentPage - page + pagerState.currentPageOffsetFraction)
                                .absoluteValue
                        val scale = 1f - 0.07f * offset.coerceIn(0f, 1f)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.35f * offset.coerceIn(0f, 1f)
                    }
                    .clip(shape)
                    .combinedClickable(
                        onClick = { if (active) onTogglePlayPause() else onPlay(page) },
                        onLongClick = {
                            haptics.press()
                            onMore(beatmap)
                        },
                    ),
        ) {
            FullBeatmapArt(
                beatmap = beatmap,
                modifier = Modifier.fillMaxSize(),
                shape = shape,
                followGlobalShape = false,
                wrapToImage = false,
            )
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.1f),
                            1f to Color.Black.copy(alpha = 0.85f),
                        ),
                    ),
            )
            Column(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
            ) {
                Text(
                    beatmap.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    beatmap.artist,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(42.dp)
                        .bounceClick(onClick = { onMore(beatmap) }),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.38f),
                contentColor = Color.White,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.more_options),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
