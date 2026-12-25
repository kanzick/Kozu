@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
)

package vn.kozu.ui.settings

import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.ui.components.headerTitleStyle
import androidx.compose.material3.LocalTextStyle
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.glassSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import vn.kozu.ui.components.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import vn.kozu.R
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.domain.model.OsuProfile
import vn.kozu.ui.components.AutoRefreshBox
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassContentColor
import vn.kozu.ui.theme.MorphShape
import vn.kozu.ui.theme.Motion

internal object HubDimens {
    val ScreenPadding = 16.dp
    val ContentMaxWidth = 840.dp
    val TileMinHeight = 164.dp
    val TileGap = 10.dp
    val TileWideBreakpoint = 600.dp
    val GlyphSize = 52.dp
    val GlyphIconSize = 26.dp
    val ItemIconSize = 48.dp
    val ItemIconInnerSize = 22.dp
    val ItemMinHeight = 84.dp
    val ChevronSize = 20.dp
    val RevealOffset = 28.dp
    const val RevealStaggerMillis = 45L
    const val RevealMaxSteps = 12
    const val RevealStartScale = 0.94f
}

internal enum class HubTone {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    NEUTRAL,
}

@Immutable
internal data class HubTileData(
    val key: String,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val glyph: RoundedPolygon,
    val tone: HubTone,
    val onClick: () -> Unit,
)

@Stable
internal class HubRevealState(private val animate: Boolean) {
    private val claimed = HashSet<Any>()

    var initialPass: Boolean = true
        private set

    fun claim(key: Any): Boolean = animate && claimed.add(key)

    fun finishInitialPass() {
        initialPass = false
    }
}

@Composable
internal fun rememberHubRevealState(): HubRevealState {
    val performance = LocalPerformanceMode.current
    var played by rememberSaveable { mutableStateOf(false) }
    val state = remember { HubRevealState(animate = !played && !performance) }
    LaunchedEffect(state) {
        withFrameNanos {}
        state.finishInitialPass()
        played = true
    }
    return state
}

@Composable
internal fun Modifier.hubReveal(state: HubRevealState, key: Any, order: Int): Modifier {
    val shouldAnimate = remember(state, key) { state.claim(key) }
    val progress = remember(state, key) { Animatable(if (shouldAnimate) 0f else 1f) }
    val offsetPx = with(LocalDensity.current) { HubDimens.RevealOffset.toPx() }

    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            if (state.initialPass) {
                delay(order.coerceIn(0, HubDimens.RevealMaxSteps) * HubDimens.RevealStaggerMillis)
            }
            progress.animateTo(1f, Motion.spatial<Float>())
        }
    }

    return graphicsLayer {
        val value = progress.value
        val scale = HubDimens.RevealStartScale + (1f - HubDimens.RevealStartScale) * value
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * offsetPx
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun rememberHubFlash(setting: Setting?, bring: BringIntoViewRequester): Float {
    val highlight = LocalSettingsHighlight.current
    val isTarget = setting != null && highlight == setting.name
    val performance = LocalPerformanceMode.current
    val flash = remember { Animatable(0f) }
    LaunchedEffect(isTarget) {
        if (!isTarget) return@LaunchedEffect
        delay(380)
        bring.bringIntoView()
        if (performance) {
            flash.snapTo(1f)
            delay(900)
            flash.snapTo(0f)
        } else {
            repeat(2) {
                flash.animateTo(1f, tween(260))
                flash.animateTo(0f, tween(480))
            }
        }
    }
    return flash.value
}

@Composable
private fun <T> hubSpec(): FiniteAnimationSpec<T> =
    if (LocalPerformanceMode.current) snap() else Motion.press()

@Composable
internal fun HubScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    compact: Boolean = false,
    subtitle: String? = null,
    titleVisible: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    onRefresh: (suspend () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val scrollBehavior =
        if (compact) TopAppBarDefaults.pinnedScrollBehavior()
        else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = MaterialTheme.colorScheme
    val bottomInset =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
            LocalOverlayBottomInset.current
    val backLabel = stringResource(R.string.back)

    val glass = isGlassActive()

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .tonalBackdrop()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val barColors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor =
                        if (glass) Color.Transparent else colors.surfaceContainer,
                )
            val titleContent: @Composable () -> Unit = {
                AnimatedVisibility(
                    visible = titleVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Text(
                        text = title,
                        style = if (compact) headerTitleStyle() else LocalTextStyle.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val subtitleContent: (@Composable () -> Unit)? = subtitle?.let { text ->
                {
                    Text(
                        text = text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val backContent: @Composable () -> Unit = {
                HeaderAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = backLabel,
                    onClick = onBack,
                    container = MaterialTheme.colorScheme.surfaceContainerHigh,
                    content = MaterialTheme.colorScheme.onSurface,
                    startPadding = 4.dp,
                )
            }
            if (compact) {
                TopAppBar(
                    title = titleContent,
                    navigationIcon = backContent,
                    actions = actions,
                    colors = barColors,
                    scrollBehavior = scrollBehavior,
                )
            } else if (large) {
                LargeFlexibleTopAppBar(
                    title = titleContent,
                    subtitle = subtitleContent,
                    navigationIcon = backContent,
                    actions = actions,
                    colors = barColors,
                    scrollBehavior = scrollBehavior,
                )
            } else {
                MediumFlexibleTopAppBar(
                    title = titleContent,
                    subtitle = subtitleContent,
                    navigationIcon = backContent,
                    actions = actions,
                    colors = barColors,
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        val topInset = innerPadding.calculateTopPadding()
        val underBar = onRefresh == null && !glass
        val listTopPadding = if (underBar) topInset else 0.dp
        val list: @Composable () -> Unit = {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(top = if (glass && onRefresh == null) topInset else 0.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    state = listState,
                    modifier =
                        Modifier.widthIn(max = HubDimens.ContentMaxWidth)
                            .fillMaxSize()
                            .scrollMotionBlur(),
                    contentPadding =
                        PaddingValues(
                            start = HubDimens.ScreenPadding,
                            end = HubDimens.ScreenPadding,
                            top = listTopPadding + 8.dp,
                            bottom = bottomInset + 32.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content,
                )
            }
        }
        if (onRefresh != null) {
            AutoRefreshBox(
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize().padding(top = topInset),
            ) {
                list()
            }
        } else {
            list()
        }
    }
}

@Composable
internal fun HubSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    first: Boolean = false,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = HubDimens.ScreenPadding,
                    end = HubDimens.ScreenPadding,
                    top = if (first) 4.dp else 26.dp,
                    bottom = 10.dp,
                )
                .semantics { heading() },
    )
}

@Composable
private fun glyphShape(glyph: RoundedPolygon) =
    remember(glyph) { MorphShape(Morph(glyph, glyph), 0f) }

@Composable
internal fun HubTile(data: HubTileData, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val containerColor: Color
    val contentColor: Color
    val glyphColor: Color
    val glyphContentColor: Color
    when (data.tone) {
        HubTone.PRIMARY -> {
            containerColor = colors.primaryContainer
            contentColor = colors.onPrimaryContainer
            glyphColor = colors.primary
            glyphContentColor = colors.onPrimary
        }

        HubTone.SECONDARY -> {
            containerColor = colors.secondaryContainer
            contentColor = colors.onSecondaryContainer
            glyphColor = colors.secondary
            glyphContentColor = colors.onSecondary
        }

        HubTone.TERTIARY -> {
            containerColor = colors.tertiaryContainer
            contentColor = colors.onTertiaryContainer
            glyphColor = colors.tertiary
            glyphContentColor = colors.onTertiary
        }

        HubTone.NEUTRAL -> {
            containerColor = colors.surfaceContainerHighest
            contentColor = colors.onSurface
            glyphColor = colors.inverseSurface
            glyphContentColor = colors.inverseOnSurface
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by
        animateDpAsState(
            targetValue = if (pressed) 40.dp else 28.dp,
            animationSpec = hubSpec(),
            label = "hubTileCorner",
        )
    val glyphRotation by
        animateFloatAsState(
            targetValue = if (pressed) 45f else 0f,
            animationSpec = hubSpec(),
            label = "hubGlyphRotation",
        )
    val glyphScale by
        animateFloatAsState(
            targetValue = if (pressed) 1.1f else 1f,
            animationSpec = hubSpec(),
            label = "hubGlyphScale",
        )
    val shape = glyphShape(data.glyph)

    Surface(
        onClick = data.onClick,
        modifier = modifier.heightIn(min = HubDimens.TileMinHeight),
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interaction,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(HubDimens.ScreenPadding),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier.size(HubDimens.GlyphSize),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                rotationZ = glyphRotation
                                scaleX = glyphScale
                                scaleY = glyphScale
                            }
                            .background(glyphColor, shape),
                )
                Icon(
                    imageVector = data.icon,
                    contentDescription = null,
                    tint = glyphContentColor,
                    modifier = Modifier.size(HubDimens.GlyphIconSize),
                )
            }
            Column(
                modifier = Modifier.padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!data.subtitle.isNullOrBlank()) {
                    Text(
                        text = data.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HubTileGrid(
    tiles: List<HubTileData>,
    reveal: HubRevealState,
    orderStart: Int,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= HubDimens.TileWideBreakpoint) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(HubDimens.TileGap)) {
            tiles.chunked(columns).forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(HubDimens.TileGap),
                ) {
                    row.forEachIndexed { columnIndex, tile ->
                        HubTile(
                            data = tile,
                            modifier =
                                Modifier.weight(1f)
                                    .fillMaxHeight()
                                    .hubReveal(
                                        state = reveal,
                                        key = tile.key,
                                        order = orderStart + rowIndex * columns + columnIndex,
                                    ),
                        )
                    }
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun HubListItem(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    badge: String? = null,
    showDot: Boolean = false,
    highlightSubtitle: Boolean = false,
    enabled: Boolean = true,
    setting: Setting? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val bring = remember { BringIntoViewRequester() }
    val flash = rememberHubFlash(setting, bring)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val iconCorner by
        animateDpAsState(
            targetValue = if (pressed) HubDimens.ItemIconSize / 2 else 14.dp,
            animationSpec = hubSpec(),
            label = "hubItemIconCorner",
        )
    val chevronShift by
        animateDpAsState(
            targetValue = if (pressed) 4.dp else 0.dp,
            animationSpec = hubSpec(),
            label = "hubItemChevron",
        )

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = HubDimens.ItemMinHeight)
                .then(
                    if (isGlassActive()) Modifier.glassSurface(groupShape(index, count))
                    else Modifier,
                )
                .bringIntoViewRequester(bring),
        shape = groupShape(index, count),
        color =
            if (isGlassActive()) Color.Transparent
            else lerp(colors.surfaceContainerLow, colors.primaryContainer, flash),
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HubDimens.ScreenPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.size(HubDimens.ItemIconSize)
                        .background(accent.copy(alpha = 0.16f), RoundedCornerShape(iconCorner)),
                contentAlignment = Alignment.Center,
            ) {
                if (showDot) {
                    BadgedBox(badge = { Badge(containerColor = colors.error) }) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(HubDimens.ItemIconInnerSize),
                        )
                    }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(HubDimens.ItemIconInnerSize),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (highlightSubtitle) accent else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (badge != null) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHighest,
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            } else {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(HubDimens.ChevronSize).offset(x = chevronShift),
                )
            }
        }
    }
}

@Composable
internal fun HubBanner(
    title: String,
    subtitle: String,
    icon: ImageVector,
    glyph: RoundedPolygon,
    tone: HubTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val containerColor =
        when (tone) {
            HubTone.PRIMARY -> colors.primaryContainer
            HubTone.SECONDARY -> colors.secondaryContainer
            HubTone.TERTIARY -> colors.tertiaryContainer
            HubTone.NEUTRAL -> colors.surfaceContainerHighest
        }
    val contentColor =
        when (tone) {
            HubTone.PRIMARY -> colors.onPrimaryContainer
            HubTone.SECONDARY -> colors.onSecondaryContainer
            HubTone.TERTIARY -> colors.onTertiaryContainer
            HubTone.NEUTRAL -> colors.onSurface
        }
    val glyphColor =
        when (tone) {
            HubTone.PRIMARY -> colors.primary
            HubTone.SECONDARY -> colors.secondary
            HubTone.TERTIARY -> colors.tertiary
            HubTone.NEUTRAL -> colors.inverseSurface
        }
    val glyphContent =
        when (tone) {
            HubTone.PRIMARY -> colors.onPrimary
            HubTone.SECONDARY -> colors.onSecondary
            HubTone.TERTIARY -> colors.onTertiary
            HubTone.NEUTRAL -> colors.inverseOnSurface
        }
    val shape = glyphShape(glyph)

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().glassCard(RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = glassContainerColor(containerColor),
        contentColor = glassContentColor(contentColor),
    ) {
        Row(
            modifier = Modifier.padding(HubDimens.ScreenPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.matchParentSize().background(glyphColor, shape))
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = glyphContent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(HubDimens.ChevronSize),
            )
        }
    }
}

@Composable
internal fun HubMiniProfileItem(
    profile: OsuProfile,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = HubDimens.ItemMinHeight)
                .then(
                    if (isGlassActive()) Modifier.glassSurface(groupShape(0, 1)) else Modifier,
                ),
        shape = groupShape(0, 1),
        color = if (isGlassActive()) Color.Transparent else colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HubDimens.ScreenPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (profile.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(HubDimens.ItemIconSize).clip(CircleShape),
                )
            } else {
                Surface(
                    modifier = Modifier.size(HubDimens.ItemIconSize),
                    shape = CircleShape,
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = profile.username,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(HubDimens.ChevronSize),
            )
        }
    }
}

@Composable
internal fun HubProgressDialog(title: String, message: String) {
    GlassAlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        confirmButton = {},
        title = { Text(title) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        },
    )
}

internal object HubGlyphs {
    val Appearance: RoundedPolygon
        get() = MaterialShapes.Cookie9Sided

    val Playback: RoundedPolygon
        get() = MaterialShapes.Clover4Leaf

    val Library: RoundedPolygon
        get() = MaterialShapes.Sunny

    val Stats: RoundedPolygon
        get() = MaterialShapes.Puffy

    val Burst: RoundedPolygon
        get() = MaterialShapes.SoftBurst

    val Flower: RoundedPolygon
        get() = MaterialShapes.Flower
}
