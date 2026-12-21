package vn.kozu.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.IconStyle
import vn.kozu.domain.model.displayArtist
import vn.kozu.domain.model.displayTitle
import vn.kozu.ui.components.AppIcons
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassEdge
import vn.kozu.ui.components.liquidGlass
import vn.kozu.ui.components.loopingMarquee
import vn.kozu.ui.components.playbackIconVector
import vn.kozu.ui.components.rememberHaptics
import vn.kozu.util.AppStrings

private val MiniShape = RoundedCornerShape(32.dp)
private val MiniHeight = 70.dp

/** Mini player laid out like ArchiveTune's: ring around a round cover, marquee text, three keys. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MiniPlayer(
    beatmap: Beatmap,
    isPlaying: Boolean,
    isBuffering: Boolean,
    position: StateFlow<Long>,
    duration: StateFlow<Long>,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = LocalAppSettings.current
    val prefs = settings.appearance
    val haptics = rememberHaptics()
    val performanceMode = LocalPerformanceMode.current
    val scope = rememberCoroutineScope()

    val pos by position.collectAsStateWithLifecycle()
    val dur by duration.collectAsStateWithLifecycle()
    val target = if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val progress by
        animateFloatAsState(target, tween(220, easing = LinearEasing), label = "miniProgress")

    val canSpin = prefs.miniSpinArtwork && !performanceMode
    val spin = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, canSpin) {
        if (isPlaying && canSpin) {
            while (true) {
                spin.animateTo(spin.value + 360f, tween(10_000, easing = LinearEasing))
            }
        }
    }

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    var gestureAnimation by remember { mutableStateOf<Job?>(null) }
    val latestGestureAnimation = rememberUpdatedState(gestureAnimation)
    LaunchedEffect(beatmap.id) {
        latestGestureAnimation.value?.cancel()
        offsetX = 0f
        offsetY = 0f
    }

    val title = beatmap.displayTitle(settings.preferUnicode)
    val artist = beatmap.displayArtist(settings.preferUnicode)
    val colors = MaterialTheme.colorScheme
    val settle =
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

    Surface(
        onClick = onOpen,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(MiniHeight)
                .graphicsLayer {
                    translationX = offsetX
                    translationY = offsetY
                    alpha = 1f - (abs(offsetX) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.42f)
                }
                .liquidGlass(MiniShape)
                .pointerInput(prefs.miniSwipeToSkip) {
                    var axis = 0
                    var dx = 0f
                    var dy = 0f
                    val skipThreshold = 96.dp.toPx()
                    val dismissThreshold = 36.dp.toPx()
                    val flingThreshold = 650.dp.toPx()
                    val tracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            gestureAnimation?.cancel()
                            axis = 0
                            dx = 0f
                            dy = 0f
                            tracker.resetTracking()
                        },
                        onDrag = { change, drag ->
                            dx += drag.x
                            dy += drag.y
                            tracker.addPosition(change.uptimeMillis, Offset(dx, dy))
                            if (axis == 0 && (abs(dx) > 14f || abs(dy) > 14f)) {
                                axis = if (abs(dx) > abs(dy) && prefs.miniSwipeToSkip) 1 else 2
                            }
                            when (axis) {
                                1 -> {
                                    change.consume()
                                    offsetX = dx
                                }
                                2 ->
                                    if (dy > 0f) {
                                        change.consume()
                                        offsetY = dy
                                    }
                            }
                        },
                        onDragEnd = {
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val height = size.height.toFloat().coerceAtLeast(1f)
                            val flingY = tracker.calculateVelocity().y
                            gestureAnimation =
                                scope.launch {
                                    when {
                                        axis == 1 && abs(dx) > skipThreshold -> {
                                            val forward = dx < 0f
                                            haptics.tick()
                                            animate(
                                                initialValue = offsetX,
                                                targetValue = if (forward) -width * 0.42f else width * 0.42f,
                                                animationSpec = tween(120),
                                            ) { value, _ ->
                                                offsetX = value
                                            }
                                            if (forward) currentOnNext() else currentOnPrevious()
                                            offsetX = if (forward) width * 0.36f else -width * 0.36f
                                            animate(offsetX, 0f, animationSpec = settle) { value, _ ->
                                                offsetX = value
                                            }
                                        }
                                        axis == 2 &&
                                            (dy > dismissThreshold ||
                                                (dy > 12.dp.toPx() && flingY > flingThreshold)) -> {
                                            animate(offsetY, height, animationSpec = tween(190)) { value, _ ->
                                                offsetY = value
                                            }
                                            currentOnDismiss()
                                        }
                                        else -> {
                                            launch {
                                                animate(offsetX, 0f, animationSpec = settle) { value, _ ->
                                                    offsetX = value
                                                }
                                            }
                                            animate(offsetY, 0f, animationSpec = settle) { value, _ ->
                                                offsetY = value
                                            }
                                        }
                                    }
                                }
                        },
                        onDragCancel = {
                            gestureAnimation =
                                scope.launch {
                                    launch {
                                        animate(offsetX, 0f, animationSpec = settle) { value, _ ->
                                            offsetX = value
                                        }
                                    }
                                    animate(offsetY, 0f, animationSpec = settle) { value, _ ->
                                        offsetY = value
                                    }
                                }
                        },
                    )
                },
        shape = MiniShape,
        color = glassContainerColor(colors.surfaceContainerHigh),
        contentColor = colors.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniArtwork(beatmap, progress, spin.value, canSpin, isBuffering)
            MiniInfo(title, artist, prefs.miniShowArtist)
            MiniTransport(
                isPlaying = isPlaying,
                showSkip = prefs.miniShowControls,
                iconStyle = prefs.iconStyle,
                isLoading = isBuffering,
                onPlayPause = onPlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniArtwork(
    beatmap: Beatmap,
    progress: Float,
    spinDegrees: Float,
    spinning: Boolean,
    isLoading: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        if (isLoading) {
            CircularWavyProgressIndicator(
                modifier = Modifier.fillMaxSize(),
                color = colors.primary,
                trackColor = colors.outline.copy(alpha = 0.18f),
            )
        } else {
            CircularWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                color = colors.primary,
                trackColor = colors.outline.copy(alpha = 0.18f),
            )
        }
        Box(
            Modifier.size(42.dp)
                .graphicsLayer { rotationZ = if (spinning) spinDegrees else 0f }
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest)
                .border(1.dp, colors.outline.copy(alpha = 0.2f), CircleShape),
        ) {
            AsyncImage(
                model = beatmap.thumbUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun RowScope.MiniInfo(title: String, artist: String, showArtist: Boolean) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.loopingMarquee(),
        )
        if (showArtist) {
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.loopingMarquee(),
            )
        }
    }
}

@Composable
private fun MiniTransport(
    isPlaying: Boolean,
    showSkip: Boolean,
    iconStyle: IconStyle,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val playIcon = playbackIconVector(LocalAppSettings.current.playbackIcon, isPlaying)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showSkip) {
            MiniKey(
                AppIcons.skipPrevious(iconStyle),
                AppStrings.get(R.string.s_previous_track),
                container = colors.surfaceContainerHighest,
                content = colors.onSurface,
            ) {
                haptics.tick()
                onPrevious()
            }
        }
        MiniKey(
            playIcon,
            if (isPlaying) AppStrings.get(R.string.s_pause) else AppStrings.get(R.string.play),
            container = colors.primary,
            content = colors.onPrimary,
            iconSize = 24,
            loading = isLoading,
        ) {
            haptics.press()
            onPlayPause()
        }
        if (showSkip) {
            MiniKey(
                AppIcons.skipNext(iconStyle),
                AppStrings.get(R.string.s_next_track),
                container = colors.surfaceContainerHighest,
                content = colors.onSurface,
            ) {
                haptics.tick()
                onNext()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniKey(
    icon: ImageVector,
    description: String,
    container: Color,
    content: Color,
    iconSize: Int = 20,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.size(48.dp).bounceClick(onClick = onClick).glassEdge(CircleShape),
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) {
                LoadingIndicator(modifier = Modifier.size(28.dp), color = content)
            } else {
                Icon(icon, contentDescription = description, modifier = Modifier.size(iconSize.dp))
            }
        }
    }
}
