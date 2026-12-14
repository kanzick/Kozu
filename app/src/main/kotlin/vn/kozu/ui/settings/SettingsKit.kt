@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
)

package vn.kozu.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.ui.components.AutoRefreshBox
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.Slider
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.rememberKozuHaptics
import vn.kozu.ui.components.rememberKozuSheetState
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.ui.theme.KozuMotion
import vn.kozu.ui.theme.MorphShape

val LocalSettingsHighlight = compositionLocalOf<String?> { null }

enum class PrefPosition {
    Single,
    First,
    Middle,
    Last,
}

val LocalPrefPosition = compositionLocalOf<PrefPosition?> { null }

private val GroupLargeCorner = 28.dp
private val GroupSmallCorner = 6.dp
private val PressedCorner = 20.dp
private val GroupInset = 14.dp
private val ItemPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp)
private val BadgeSize = 48.dp
private const val BadgeRotation = 40f
private const val SheetOptionMaxHeight = 520

fun groupShape(index: Int, count: Int): Shape = positionShape(positionOf(index, count))

private fun positionOf(index: Int, count: Int): PrefPosition =
    when {
        count <= 1 -> PrefPosition.Single
        index == 0 -> PrefPosition.First
        index == count - 1 -> PrefPosition.Last
        else -> PrefPosition.Middle
    }

private fun positionShape(position: PrefPosition?): Shape =
    when (position) {
        null,
        PrefPosition.Single -> RoundedCornerShape(GroupLargeCorner)

        PrefPosition.First ->
            RoundedCornerShape(
                topStart = GroupLargeCorner,
                topEnd = GroupLargeCorner,
                bottomEnd = GroupSmallCorner,
                bottomStart = GroupSmallCorner,
            )

        PrefPosition.Middle -> RoundedCornerShape(GroupSmallCorner)

        PrefPosition.Last ->
            RoundedCornerShape(
                topStart = GroupSmallCorner,
                topEnd = GroupSmallCorner,
                bottomEnd = GroupLargeCorner,
                bottomStart = GroupLargeCorner,
            )
    }

@Composable
fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (suspend () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bottomInset =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
            LocalOverlayBottomInset.current
    val backLabel = stringResource(R.string.back)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .tonalBackdrop()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    HeaderAction(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = backLabel,
                        onClick = onBack,
                        container = MaterialTheme.colorScheme.surfaceContainerHigh,
                        content = MaterialTheme.colorScheme.onSurface,
                        startPadding = 4.dp,
                    )
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val scroll = rememberScrollState()
        val page: @Composable () -> Unit = {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .imePadding()
                        .verticalScroll(scroll)
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = bottomInset + 32.dp),
                content = content,
            )
        }
        Box(
            modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(modifier = Modifier.widthIn(max = HubDimens.ContentMaxWidth).fillMaxSize()) {
                if (onRefresh != null) {
                    AutoRefreshBox(onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                        page()
                    }
                } else {
                    page()
                }
            }
        }
    }
}

@Composable
private fun <T> prefSpec(): androidx.compose.animation.core.FiniteAnimationSpec<T> =
    if (LocalPerformanceMode.current) {
        androidx.compose.animation.core.snap()
    } else {
        KozuMotion.press()
    }

@Composable
private fun prefItemColors(container: Color): ListItemColors {
    val scheme = MaterialTheme.colorScheme
    return ListItemDefaults.segmentedColors(
        containerColor = container,
        contentColor = scheme.onSurface,
        supportingContentColor = scheme.onSurfaceVariant,
        trailingContentColor = scheme.onSurfaceVariant,
        disabledContainerColor = container,
        selectedContainerColor = container,
        selectedContentColor = scheme.onSurface,
        selectedSupportingContentColor = scheme.onSurfaceVariant,
        selectedTrailingContentColor = scheme.onSurfaceVariant,
    )
}

@Composable
private fun prefSheetColors(): ListItemColors =
    ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )

@Composable
internal fun PrefItem(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    setting: Setting? = null,
    enabled: Boolean = true,
    checked: Boolean? = null,
    selected: Boolean = false,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
    shape: Shape? = null,
) {
    val position = LocalPrefPosition.current
    val inGroup = position != null
    val resting = shape ?: positionShape(position)
    val shapes =
        ListItemDefaults.shapes(
            shape = resting,
            selectedShape = resting,
            pressedShape = if (shape != null) resting else RoundedCornerShape(PressedCorner),
        )
    val bring = remember { BringIntoViewRequester() }
    val flash = rememberHubFlash(setting, bring)
    val scheme = MaterialTheme.colorScheme
    val colors = prefItemColors(lerp(scheme.surfaceContainerLow, scheme.primaryContainer, flash))
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val isChecked = checked == true || selected

    val itemModifier =
        modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bring)
            .padding(
                horizontal = if (inGroup) 0.dp else 16.dp,
                vertical = if (inGroup) 0.dp else 3.dp,
            )

    val cappedTrailing: (@Composable () -> Unit)? = trailing?.let { inner ->
        { Box(modifier = Modifier.widthIn(max = 168.dp)) { inner() } }
    }
    val leading: (@Composable () -> Unit)? = icon?.let { vector ->
        {
            PrefIconBadge(
                icon = vector,
                active = pressed || isChecked,
                highlighted = isChecked,
                enabled = enabled,
            )
        }
    }
    val supporting: (@Composable () -> Unit)? =
        if (!description.isNullOrBlank() || content != null) {
            {
                Column {
                    if (!description.isNullOrBlank()) {
                        Text(text = description, style = MaterialTheme.typography.bodyLarge)
                    }
                    content?.invoke()
                }
            }
        } else {
            null
        }
    val headline: @Composable () -> Unit = {
        ProvideTextStyle(
            MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
        ) {
            Text(text = title, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }

    when {
        checked != null && onCheckedChange != null ->
            SegmentedListItem(
                checked = checked,
                onCheckedChange = onCheckedChange,
                shapes = shapes,
                modifier = itemModifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = cappedTrailing,
                supportingContent = supporting,
                colors = colors,
                contentPadding = ItemPadding,
                interactionSource = interaction,
                content = headline,
            )

        onClick != null ->
            SegmentedListItem(
                onClick = onClick,
                shapes = shapes,
                modifier = itemModifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = cappedTrailing,
                supportingContent = supporting,
                colors = colors,
                contentPadding = ItemPadding,
                interactionSource = interaction,
                content = headline,
            )

        else ->
            SegmentedListItem(
                shapes = shapes,
                modifier = itemModifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = cappedTrailing,
                supportingContent = supporting,
                colors = colors,
                contentPadding = ItemPadding,
                content = headline,
            )
    }
}

@Composable
internal fun PrefIconBadge(
    icon: ImageVector,
    active: Boolean = false,
    highlighted: Boolean = false,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val progress by
        animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = prefSpec(),
            label = "prefBadgeMorph",
        )
    val container by
        animateColorAsState(
            targetValue = if (highlighted) scheme.primaryContainer else scheme.secondaryContainer,
            animationSpec = prefSpec(),
            label = "prefBadgeContainer",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (highlighted) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
            animationSpec = prefSpec(),
            label = "prefBadgeContent",
        )

    Box(
        modifier = Modifier.size(BadgeSize).graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.matchParentSize()
                    .graphicsLayer {
                        val value = progress.coerceIn(0f, 1f)
                        rotationZ = progress * BadgeRotation
                        shape = MorphShape(morph, value)
                        clip = true
                    }
                    .background(container),
        )
        CompositionLocalProvider(LocalContentColor provides content) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
internal fun IconBadge(icon: ImageVector, enabled: Boolean = true) {
    PrefIconBadge(icon = icon, enabled = enabled)
}

@Composable
fun ValueChip(text: String, leading: (@Composable () -> Unit)? = null, enabled: Boolean = true) {
    val performance = LocalPerformanceMode.current
    Box(
        modifier =
            Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leading?.invoke()
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    if (performance) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (slideInVertically(KozuMotion.press<IntOffset>()) { it / 2 } +
                            fadeIn(KozuMotion.effects<Float>())) togetherWith
                            (slideOutVertically(KozuMotion.press<IntOffset>()) { -it / 2 } +
                                fadeOut(KozuMotion.effects<Float>())) using
                            SizeTransform(clip = false) { _, _ -> KozuMotion.spatial<IntSize>() }
                    }
                },
                label = "prefValueChip",
            ) { value ->
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun PrefChevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
internal fun PrefPill(label: String, destructive: Boolean = false, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .background(
                    if (destructive) scheme.errorContainer else scheme.secondaryContainer,
                    CircleShape,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (destructive) scheme.onErrorContainer else scheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PrefSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    setting: Setting? = null,
    enabled: Boolean = true,
) {
    val haptics = rememberKozuHaptics()
    PrefItem(
        title = title,
        modifier = modifier,
        description = description,
        icon = icon,
        setting = setting,
        enabled = enabled,
        checked = checked,
        onCheckedChange = {
            haptics.tick()
            onChange(it)
        },
        trailing = { PrefSwitchControl(checked = checked, enabled = enabled) },
    )
}

@Composable
internal fun PrefSwitchControl(checked: Boolean, enabled: Boolean) {
    val performance = LocalPerformanceMode.current
    Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        thumbContent = {
            AnimatedContent(
                targetState = checked,
                transitionSpec = {
                    if (performance) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(KozuMotion.effects<Float>()) +
                            scaleIn(KozuMotion.press<Float>(), initialScale = 0.4f)) togetherWith
                            (fadeOut(KozuMotion.effects<Float>()) +
                                scaleOut(KozuMotion.press<Float>(), targetScale = 0.4f))
                    }
                },
                label = "prefSwitchThumb",
            ) { value ->
                Icon(
                    imageVector = if (value) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        },
    )
}

@Composable
private fun SheetScaffold(
    title: String,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { SheetHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .sheetContentMaxHeight()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 20.dp)
                        .semantics { heading() },
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(modifier = Modifier.weight(1f, fill = false)) { content() }
            if (actions != null) {
                Spacer(Modifier.height(16.dp))
                actions()
            }
        }
    }
}

@Composable
private fun <T> SelectionSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    leading: (@Composable (T) -> Unit)?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberKozuSheetState()
    val scope = rememberCoroutineScope()
    val colors = prefSheetColors()
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = options.indexOf(selected).coerceAtLeast(0),
        )
    val dismiss: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    SheetScaffold(title = title, sheetState = sheetState, onDismiss = onDismiss) {
        LazyColumn(
            state = listState,
            modifier =
                Modifier.fillMaxWidth().heightIn(max = SheetOptionMaxHeight.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            itemsIndexed(options) { index, option ->
                val isSelected = option == selected
                SegmentedListItem(
                    selected = isSelected,
                    onClick = {
                        onSelect(option)
                        dismiss()
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = index, count = options.size),
                    leadingContent = { RadioButton(selected = isSelected, onClick = null) },
                    colors = colors,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        leading?.invoke(option)
                        Text(
                            text = label(option),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun <T> OptionSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    leading: (@Composable (T) -> Unit)? = null,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    SelectionSheet(
        title = title,
        options = options,
        selected = selected,
        label = label,
        leading = leading,
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@Composable
private fun <T> MultiSelectionSheet(
    title: String,
    options: List<T>,
    selected: Set<T>,
    label: @Composable (T) -> String,
    toggle: (Set<T>, T, Boolean) -> Set<T>,
    onApply: (Set<T>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberKozuSheetState()
    val scope = rememberCoroutineScope()
    val colors = prefSheetColors()
    var draft by remember(selected) { mutableStateOf(selected) }
    val dismiss: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    SheetScaffold(
        title = title,
        sheetState = sheetState,
        onDismiss = onDismiss,
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = dismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                FilledTonalButton(
                    onClick = {
                        onApply(draft)
                        dismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.done))
                }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = SheetOptionMaxHeight.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            itemsIndexed(options) { index, option ->
                val checked = option in draft
                SegmentedListItem(
                    checked = checked,
                    onCheckedChange = { draft = toggle(draft, option, it) },
                    shapes = ListItemDefaults.segmentedShapes(index = index, count = options.size),
                    trailingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                    colors = colors,
                ) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderDialog(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: (Float) -> String,
    description: String?,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    val performance = LocalPerformanceMode.current
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = popupContainerColor(),
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    targetState = valueLabel(draft),
                    transitionSpec = {
                        if (performance) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (slideInVertically(KozuMotion.press<IntOffset>()) { it / 2 } +
                                fadeIn(KozuMotion.effects<Float>())) togetherWith
                                (slideOutVertically(KozuMotion.press<IntOffset>()) { -it / 2 } +
                                    fadeOut(KozuMotion.effects<Float>())) using
                                SizeTransform(clip = false) { _, _ ->
                                    KozuMotion.spatial<IntSize>()
                                }
                        }
                    },
                    contentAlignment = Alignment.Center,
                    label = "prefSliderValue",
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Slider(
                    value = draft,
                    onValueChange = { draft = it },
                    valueRange = range,
                    steps = steps,
                    modifier = Modifier.fillMaxWidth(),
                    contentDescription = title,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text(stringResource(R.string.done)) }
        },
    )
}

class SettingsGroupScope {
    internal val entries = mutableListOf<@Composable (Shape) -> Unit>()

    fun custom(content: @Composable (Shape) -> Unit) {
        entries += content
    }

    fun switch(
        setting: Setting,
        checked: Boolean,
        enabled: Boolean = true,
        description: String? = null,
        onChange: (Boolean) -> Unit,
    ) = custom {
        PrefSwitch(
            title = setting.titleText(),
            checked = checked,
            onChange = onChange,
            description = description ?: setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            enabled = enabled,
        )
    }

    fun toggle(
        icon: ImageVector,
        title: String,
        checked: Boolean,
        description: String? = null,
        enabled: Boolean = true,
        onChange: (Boolean) -> Unit,
    ) = custom {
        PrefSwitch(
            title = title,
            checked = checked,
            onChange = onChange,
            description = description,
            icon = icon,
            enabled = enabled,
        )
    }

    fun <T> dropdown(
        setting: Setting,
        value: T,
        options: List<T>,
        label: @Composable (T) -> String,
        description: String? = null,
        leading: (@Composable (T) -> Unit)? = null,
        enabled: Boolean = true,
        onSelect: (T) -> Unit,
    ) = custom {
        PrefChoice(
            title = setting.titleText(),
            description = description ?: setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            value = value,
            options = options,
            label = label,
            leading = leading,
            enabled = enabled,
            onSelect = onSelect,
        )
    }

    fun <T> choice(
        icon: ImageVector,
        title: String,
        value: T,
        options: List<T>,
        label: @Composable (T) -> String,
        description: String? = null,
        leading: (@Composable (T) -> Unit)? = null,
        enabled: Boolean = true,
        onSelect: (T) -> Unit,
    ) = custom {
        PrefChoice(
            title = title,
            description = description,
            icon = icon,
            setting = null,
            value = value,
            options = options,
            label = label,
            leading = leading,
            enabled = enabled,
            onSelect = onSelect,
        )
    }

    fun <T> multiChoice(
        setting: Setting,
        selected: Set<T>,
        options: List<T>,
        label: @Composable (T) -> String,
        summary: String,
        enabled: Boolean = true,
        toggle: (Set<T>, T, Boolean) -> Set<T>,
        onSelect: (Set<T>) -> Unit,
    ) = custom {
        var open by rememberSaveable { mutableStateOf(false) }
        PrefItem(
            title = setting.titleText(),
            description = setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            enabled = enabled,
            onClick = { open = true },
            trailing = { PrefChevron() },
            content = {
                Spacer(Modifier.height(8.dp))
                ValueChip(summary, enabled = enabled)
            },
        )
        if (open) {
            MultiSelectionSheet(
                title = setting.titleText(),
                options = options,
                selected = selected,
                label = label,
                toggle = toggle,
                onApply = onSelect,
                onDismiss = { open = false },
            )
        }
    }

    fun slider(
        setting: Setting,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        valueLabel: (Float) -> String,
        steps: Int = 0,
        enabled: Boolean = true,
        description: String? = null,
        unit: Float = 0f,
        onChange: (Float) -> Unit,
    ) = custom {
        PrefSlider(
            title = setting.titleText(),
            description = description ?: setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            value = value,
            range = range,
            steps = resolveSteps(range, steps, unit),
            valueLabel = valueLabel,
            enabled = enabled,
            onChange = onChange,
        )
    }

    fun slide(
        icon: ImageVector,
        title: String,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        valueLabel: (Float) -> String,
        steps: Int = 0,
        enabled: Boolean = true,
        description: String? = null,
        unit: Float = 0f,
        onChange: (Float) -> Unit,
    ) = custom {
        PrefSlider(
            title = title,
            description = description,
            icon = icon,
            setting = null,
            value = value,
            range = range,
            steps = resolveSteps(range, steps, unit),
            valueLabel = valueLabel,
            enabled = enabled,
            onChange = onChange,
        )
    }

    fun navigation(
        setting: Setting,
        value: String? = null,
        description: String? = null,
        onClick: () -> Unit,
    ) = custom {
        PrefItem(
            title = setting.titleText(),
            description = description ?: setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            onClick = onClick,
            trailing = { PrefChevron() },
            content =
                if (value != null) {
                    {
                        Spacer(Modifier.height(8.dp))
                        ValueChip(value)
                    }
                } else {
                    null
                },
        )
    }

    fun action(
        setting: Setting,
        label: String,
        description: String? = null,
        enabled: Boolean = true,
        destructive: Boolean = false,
        onClick: () -> Unit,
    ) = custom {
        PrefItem(
            title = setting.titleText(),
            description = description ?: setting.descriptionText(),
            icon = setting.icon,
            setting = setting,
            enabled = enabled,
            onClick = onClick,
            content = {
                Spacer(Modifier.height(12.dp))
                PrefPill(label, destructive, enabled)
            },
        )
    }

    fun entry(
        icon: ImageVector?,
        title: String,
        description: String? = null,
        value: String? = null,
        enabled: Boolean = true,
        onClick: (() -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        content: (@Composable () -> Unit)? = null,
        pill: String? = null,
        pillDestructive: Boolean = false,
        pillEnabled: Boolean = true,
    ) = custom {
        val chevron: (@Composable () -> Unit)? =
            if (onClick != null && pill == null) {
                { PrefChevron() }
            } else {
                null
            }
        val extra: (@Composable () -> Unit)? =
            if (content != null || value != null || pill != null) {
                {
                    content?.invoke()
                    if (value != null) {
                        Spacer(Modifier.height(10.dp))
                        ValueChip(value, enabled = enabled)
                    }
                    if (pill != null) {
                        Spacer(Modifier.height(12.dp))
                        PrefPill(pill, pillDestructive, pillEnabled)
                    }
                }
            } else {
                null
            }
        PrefItem(
            title = title,
            description = description,
            icon = icon,
            enabled = enabled,
            onClick = onClick,
            trailing = trailing ?: chevron,
            content = extra,
        )
    }

    fun info(icon: ImageVector, title: String, value: String, description: String? = null) =
        custom {
            PrefItem(
                title = title,
                description = description,
                icon = icon,
                trailing = {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                },
            )
        }
}

private fun resolveSteps(range: ClosedFloatingPointRange<Float>, steps: Int, unit: Float): Int =
    if (unit > 0f) {
        (((range.endInclusive - range.start) / unit).roundToInt() - 1).coerceAtLeast(0)
    } else {
        steps
    }

@Composable
private fun PrefSlider(
    title: String,
    description: String?,
    icon: ImageVector,
    setting: Setting?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: (Float) -> String,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    PrefItem(
        title = title,
        description = description,
        icon = icon,
        setting = setting,
        enabled = enabled,
        onClick = { open = true },
        trailing = { PrefChevron() },
        content = {
            Spacer(Modifier.height(8.dp))
            ValueChip(valueLabel(value), enabled = enabled)
        },
    )
    if (open) {
        SliderDialog(
            title = title,
            value = value,
            range = range,
            steps = steps,
            valueLabel = valueLabel,
            description = description,
            onConfirm = {
                onChange(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun <T> PrefChoice(
    title: String,
    description: String?,
    icon: ImageVector,
    setting: Setting?,
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    leading: (@Composable (T) -> Unit)?,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    PrefItem(
        title = title,
        description = description,
        icon = icon,
        setting = setting,
        enabled = enabled,
        onClick = { open = true },
        trailing = { PrefChevron() },
        content = {
            Spacer(Modifier.height(8.dp))
            ValueChip(label(value), leading?.let { { it(value) } }, enabled)
        },
    )
    if (open) {
        SelectionSheet(
            title = title,
            options = options,
            selected = value,
            label = label,
            leading = leading,
            onSelect = onSelect,
            onDismiss = { open = false },
        )
    }
}

@Composable
fun SettingsSection(
    title: String?,
    modifier: Modifier = Modifier,
    content: SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope().apply(content)
    val count = scope.entries.size
    if (count == 0) return
    val performance = LocalPerformanceMode.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) SettingsSectionTitle(title)
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .then(
                        if (performance) Modifier
                        else Modifier.animateContentSize(KozuMotion.spatial<IntSize>()),
                    )
                    .padding(horizontal = GroupInset),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            scope.entries.forEachIndexed { index, entry ->
                val position = positionOf(index, count)
                CompositionLocalProvider(LocalPrefPosition provides position) {
                    entry(positionShape(position))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier.padding(horizontal = GroupInset + 22.dp, vertical = 12.dp).semantics {
                heading()
            },
    )
}

@Composable
internal fun SettingCard(
    setting: Setting?,
    shape: Shape,
    onClick: (() -> Unit)?,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bring = remember { BringIntoViewRequester() }
    val flash = rememberHubFlash(setting, bring)
    val container = lerp(scheme.surfaceContainerLow, scheme.primaryContainer, flash)
    val modifier = Modifier.fillMaxWidth().bringIntoViewRequester(bring)

    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val morph by
            animateFloatAsState(
                targetValue = if (pressed) 1f else 0f,
                animationSpec = prefSpec(),
                label = "settingCardMorph",
            )
        val cardShape =
            if (shape is CornerBasedShape && morph > 0f) PressedCornerShape(shape, morph) else shape
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = cardShape,
            color = container,
            contentColor = scheme.onSurface,
            interactionSource = interaction,
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = container,
            contentColor = scheme.onSurface,
        ) {
            content()
        }
    }
}

private class PressedCornerShape(private val base: CornerBasedShape, private val progress: Float) :
    Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val target = with(density) { PressedCorner.toPx() }
        fun mix(corner: CornerSize): CornerRadius {
            val radius = corner.toPx(size, density)
            val value = radius + (target - radius) * progress
            return CornerRadius(value, value)
        }
        val ltr = layoutDirection == LayoutDirection.Ltr
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = mix(if (ltr) base.topStart else base.topEnd),
                topRightCornerRadius = mix(if (ltr) base.topEnd else base.topStart),
                bottomRightCornerRadius = mix(if (ltr) base.bottomEnd else base.bottomStart),
                bottomLeftCornerRadius = mix(if (ltr) base.bottomStart else base.bottomEnd),
            ),
        )
    }
}

@Composable
internal fun ItemText(
    title: String,
    description: String?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = 1,
    descriptionMaxLines: Int = Int.MAX_VALUE,
    extra: (@Composable () -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.5f
    Column(modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                maxLines = descriptionMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        extra?.invoke()
    }
}

@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GroupLargeCorner),
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = color) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), content = content)
    }
}
