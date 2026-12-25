package vn.kozu.ui.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.displayArtist
import vn.kozu.domain.model.displayTitle
import vn.kozu.player.AutoplayMix
import vn.kozu.player.RepeatState
import vn.kozu.ui.components.ActionSheet
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.EqualizerBars
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.SheetCardSurface
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.SheetItem
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.rememberHaptics
import vn.kozu.ui.components.sheetBaseColor
import vn.kozu.ui.components.sheetRowContainer
import vn.kozu.ui.components.sheetRowContent
import vn.kozu.ui.components.sheetRowGlass
import vn.kozu.util.AppStrings

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
fun QueueSheet(
    queue: List<Beatmap>,
    currentIndex: Int,
    isPlaying: Boolean,
    onDismiss: () -> Unit,
    onSkipTo: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    shuffle: Boolean = false,
    repeat: RepeatState = RepeatState.OFF,
    autoplay: Boolean = false,
    isFavorite: Boolean = false,
    onShuffle: () -> Unit = {},
    onRepeat: () -> Unit = {},
    onToggleAutoplay: () -> Unit = {},
    autoplayMix: AutoplayMix = AutoplayMix.ALL,
    autoplayLoading: Boolean = false,
    onAutoplayMix: (AutoplayMix) -> Unit = {},
    onFavorite: () -> Unit = {},
    onClear: () -> Unit = {},
    onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    onSaveAsPlaylist: (List<Beatmap>) -> Unit = {},
) {
    val settings = LocalAppSettings.current
    val showHistory = settings.showQueueHistory
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    var locked by rememberSaveable { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    val uidCounter = remember { LongArray(1) { queue.size.toLong() } }
    var entries by remember {
        mutableStateOf(queue.mapIndexed { i, b -> QueueEntry(i.toLong(), b) })
    }
    var currentUid by remember { mutableLongStateOf(entries.getOrNull(currentIndex)?.uid ?: -1L) }
    var dragging by remember { mutableStateOf(false) }
    var droppedAt by remember { mutableLongStateOf(0L) }
    var hiddenUids by remember {
        mutableStateOf(
            if (shuffle || showHistory || currentIndex <= 0) {
                emptySet()
            } else {
                entries.take(currentIndex).map { it.uid }.toSet()
            },
        )
    }
    var shuffleSeen by remember { mutableStateOf(shuffle) }
    LaunchedEffect(shuffle) {
        if (shuffle != shuffleSeen) {
            shuffleSeen = shuffle
            hiddenUids = emptySet()
        }
    }

    LaunchedEffect(queue, currentIndex, dragging) {
        if (dragging) return@LaunchedEffect

        val wait = 350L - (SystemClock.uptimeMillis() - droppedAt)
        if (wait > 0) delay(wait)
        val same =
            entries.size == queue.size &&
                entries.indices.all { entries[it].beatmap.id == queue[it].id }
        if (!same) {
            val pool = entries.toMutableList()
            entries = queue.map { beatmap ->
                val found = pool.indexOfFirst { it.beatmap.id == beatmap.id }
                if (found >= 0) pool.removeAt(found) else QueueEntry(uidCounter[0]++, beatmap)
            }
        }
        currentUid = entries.getOrNull(currentIndex)?.uid ?: -1L
    }

    val visibleEntries =
        remember(entries, hiddenUids) { entries.withIndex().filter { it.value.uid !in hiddenUids } }
    val current = queue.getOrNull(currentIndex)

    fun removeEntryAt(index: Int) {
        if (index !in entries.indices) return
        entries = entries.toMutableList().also { it.removeAt(index) }
        onRemove(index)
    }

    if (menuOpen) {
        ActionSheet(
            title = null,
            actions =
                listOf(
                    SheetItem(
                        label = stringResource(R.string.queue_select_all),
                        icon = at(R.drawable.at_queue_music),
                        enabled = entries.isNotEmpty(),
                        onClick = { selected = visibleEntries.map { it.value.uid }.toSet() },
                    ),
                    SheetItem(
                        label = stringResource(R.string.save_as_playlist),
                        icon = at(R.drawable.at_playlist_play),
                        enabled = queue.isNotEmpty(),
                        onClick = { onSaveAsPlaylist(queue) },
                    ),
                    SheetItem(
                        label = stringResource(R.string.clear_queue),
                        icon = at(R.drawable.at_delete),
                        enabled = queue.isNotEmpty(),
                        onClick = {
                            onClear()
                            onDismiss()
                        },
                    ),
                ),
            onDismiss = { menuOpen = false },
        )
    }

    val queueSheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    LaunchedEffect(queueSheetState) { queueSheetState.show() }

    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetGesturesEnabled = !dragging,
        fullScreen = true,
        sheetState = queueSheetState,
        containerColor = sheetBaseColor(),
    ) {
        Box(Modifier.fillMaxSize()) {
            val listState =
                rememberLazyListState(
                    initialFirstVisibleItemIndex =
                        (currentIndex - hiddenUids.size).let { if (it <= 3) 0 else 3 + it - 1 },
                )
            val reorderableState =
                rememberReorderableLazyListState(
                    lazyListState = listState,
                    onMove = { from, to ->
                        val fromIndex = entries.indexOfFirst { it.uid == from.key }
                        val toIndex = entries.indexOfFirst { it.uid == to.key }
                        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                            entries =
                                entries.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
                            haptics.tick()
                            onMove(fromIndex, toIndex)
                        }
                    },
                )
            val currentVisible = visibleEntries.indexOfFirst { it.value.uid == currentUid }
            Column(Modifier.fillMaxSize()) {
                QueueHeader(
                    count = queue.size,
                    locked = locked,
                    onToggleLock = {
                        haptics.tick()
                        locked = !locked
                    },
                    onMore = { menuOpen = true },
                )
                QueueControls(
                    shuffle = shuffle,
                    repeat = repeat,
                    autoplay = autoplay,
                    onShuffle = onShuffle,
                    onRepeat = onRepeat,
                    onAutoplay = onToggleAutoplay,
                )
                AnimatedVisibility(visible = autoplay) {
                    AutoplayHeader(
                        mix = autoplayMix,
                        loading = autoplayLoading,
                        onMix = onAutoplayMix,
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).navigationBarsPadding(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (selecting) 104.dp else 32.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(items = visibleEntries, key = { _, row -> row.value.uid }) {
                        visibleIndex,
                        indexed ->
                        val index = indexed.index
                        val entry = indexed.value
                        val isCurrent = entry.uid == currentUid
                        val groupIndex =
                            when {
                                isCurrent -> 0
                                currentVisible < 0 || visibleIndex < currentVisible -> visibleIndex
                                else -> visibleIndex - currentVisible - 1
                            }
                        val groupCount =
                            when {
                                isCurrent -> 1
                                currentVisible < 0 -> visibleEntries.size
                                visibleIndex < currentVisible -> currentVisible
                                else -> visibleEntries.size - currentVisible - 1
                            }
                        ReorderableItem(
                            reorderableState,
                            key = entry.uid,
                            modifier = Modifier.padding(vertical = if (isCurrent) 4.dp else 0.dp),
                        ) { isDragging ->
                            val swipe =
                                rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.8f })
                            LaunchedEffect(swipe.currentValue) {
                                if (swipe.currentValue != SwipeToDismissBoxValue.Settled) {
                                    removeEntryAt(index)
                                }
                            }
                            SwipeToDismissBox(
                                state = swipe,
                                gesturesEnabled = !locked && !selecting && !isCurrent && !dragging,
                                backgroundContent = {
                                    if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) {
                                        Box(
                                            Modifier.fillMaxSize()
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(colors.errorContainer)
                                                .padding(16.dp),
                                            contentAlignment =
                                                if (
                                                    swipe.dismissDirection ==
                                                        SwipeToDismissBoxValue.StartToEnd
                                                ) {
                                                    Alignment.CenterStart
                                                } else {
                                                    Alignment.CenterEnd
                                                },
                                        ) {
                                            Icon(
                                                at(R.drawable.at_delete),
                                                contentDescription = null,
                                                tint = colors.onErrorContainer,
                                            )
                                        }
                                    }
                                },
                            ) {
                                QueueRow(
                                    beatmap = entry.beatmap,
                                    isCurrent = isCurrent,
                                    isPlaying = isPlaying,
                                    isFavorite = isFavorite,
                                    isPast = !shuffle && index < currentIndex,
                                    isDragging = isDragging,
                                    isSelected = entry.uid in selected,
                                    selecting = selecting,
                                    locked = locked,
                                    groupIndex = groupIndex,
                                    groupCount = groupCount,
                                    onClick = {
                                        if (selecting) {
                                            selected =
                                                if (entry.uid in selected) selected - entry.uid
                                                else selected + entry.uid
                                        } else {
                                            onSkipTo(index)
                                        }
                                    },
                                    onLongClick = {
                                        haptics.press()
                                        selected =
                                            if (entry.uid in selected) selected - entry.uid
                                            else selected + entry.uid
                                    },
                                    onFavorite = onFavorite,
                                    onRemove = { removeEntryAt(index) },
                                    handle =
                                        Modifier.draggableHandle(
                                            onDragStarted = {
                                                dragging = true
                                                haptics.press()
                                            },
                                            onDragStopped = {
                                                droppedAt = SystemClock.uptimeMillis()
                                                dragging = false
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
            }
            if (selecting) {
                QueueSelectionBar(
                    count = selected.size,
                    onClose = { selected = emptySet() },
                    onSelectAll = { selected = visibleEntries.map { it.value.uid }.toSet() },
                    onSave = {
                        onSaveAsPlaylist(entries.filter { it.uid in selected }.map { it.beatmap })
                        selected = emptySet()
                    },
                    onRemove = {
                        entries
                            .withIndex()
                            .filter { it.value.uid in selected && it.value.uid != currentUid }
                            .map { it.index }
                            .sortedDescending()
                            .forEach { removeEntryAt(it) }
                        selected = emptySet()
                    },
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(8.dp),
                )
            }
        }
    }
}

@Composable
private fun QueueHeader(
    count: Int,
    locked: Boolean,
    onToggleLock: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.queue),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleLock) {
                Icon(
                    at(if (locked) R.drawable.at_lock else R.drawable.at_lock_open),
                    contentDescription =
                        if (locked) AppStrings.get(R.string.unlock_queue)
                        else AppStrings.get(R.string.lock_queue),
                    tint = if (locked) colors.onSurface else colors.primary,
                )
            }
            IconButton(onClick = onMore) {
                Icon(
                    at(R.drawable.at_more_vert),
                    contentDescription = stringResource(R.string.more_options),
                )
            }
        }
        Text(
            text = pluralStringResource(R.plurals.song_count, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueControls(
    shuffle: Boolean,
    repeat: RepeatState,
    autoplay: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onAutoplay: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        QueueToggle(
            icon = at(R.drawable.at_shuffle),
            description = AppStrings.get(R.string.shuffle),
            checked = shuffle,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            onClick = onShuffle,
            modifier = Modifier.weight(1f),
        )
        QueueToggle(
            icon =
                at(
                    if (repeat == RepeatState.ONE) R.drawable.at_repeat_one
                    else R.drawable.at_repeat,
                ),
            description = AppStrings.get(R.string.repeat),
            checked = repeat != RepeatState.OFF,
            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
            onClick = onRepeat,
            modifier = Modifier.weight(1f),
        )
        QueueToggle(
            icon = at(R.drawable.at_all_inclusive),
            description = AppStrings.get(R.string.autoplay),
            checked = autoplay,
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            onClick = onAutoplay,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueToggle(
    icon: ImageVector,
    description: String,
    checked: Boolean,
    shapes: ToggleButtonShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val glass = isGlassActive()
    ToggleButton(
        checked = checked,
        onCheckedChange = {
            haptics.tick()
            onClick()
        },
        shapes = shapes,
        colors =
            ToggleButtonDefaults.colors(
                containerColor = if (glass) Color.Transparent else colors.surfaceContainerHigh,
                contentColor = if (glass) colors.onSurface else colors.onSurfaceVariant,
                checkedContainerColor =
                    if (glass) Color.White.copy(alpha = 0.22f) else colors.primary,
                checkedContentColor = if (glass) colors.onSurface else colors.onPrimary,
            ),
        modifier =
            modifier
                .height(56.dp)
                .sheetRowGlass(if (checked) shapes.checkedShape else shapes.shape, checked),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutoplayHeader(
    mix: AutoplayMix,
    loading: Boolean,
    onMix: (AutoplayMix) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.continue_playing),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.autoplaying_similar_music),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (loading) LoadingIndicator(modifier = Modifier.size(32.dp))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(AutoplayMix.entries) { option ->
                FilterChip(
                    selected = option == mix,
                    onClick = { onMix(option) },
                    label = {
                        Text(
                            stringResource(
                                when (option) {
                                    AutoplayMix.ALL -> R.string.mix_all
                                    AutoplayMix.FAMILIAR -> R.string.mix_familiar
                                    AutoplayMix.POPULAR -> R.string.mix_popular
                                    AutoplayMix.DISCOVER -> R.string.mix_discover
                                },
                            ),
                        )
                    },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.inverseSurface,
                            selectedLabelColor = colors.inverseOnSurface,
                        ),
                )
            }
        }
    }
}

@Composable
private fun QueueRow(
    beatmap: Beatmap,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isPast: Boolean,
    isDragging: Boolean,
    isSelected: Boolean,
    selecting: Boolean,
    locked: Boolean,
    groupIndex: Int,
    groupCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavorite: () -> Unit,
    onRemove: () -> Unit,
    handle: Modifier,
) {
    val settings = LocalAppSettings.current
    val colors = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(index = groupIndex, count = groupCount)
    val highlighted = isCurrent && !isDragging
    val container =
        when {
            isDragging -> colors.surfaceContainerHighest
            highlighted -> sheetRowContainer(true, colors.primaryContainer)
            else -> sheetRowContainer(false, colors.surfaceContainerHigh)
        }
    val content =
        if (highlighted) sheetRowContent(true, colors.onPrimaryContainer) else colors.onSurface
    val secondary =
        if (highlighted) sheetRowContent(true, colors.onPrimaryContainer)
        else colors.onSurfaceVariant
    SegmentedListItem(
        selected = isSelected,
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = shapes,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .alpha(if (isPast && !isDragging) 0.6f else 1f)
                .sheetRowGlass(shapes.shape, isSelected),
        colors =
            ListItemDefaults.segmentedColors(
                containerColor = container,
                contentColor = content,
                leadingContentColor = secondary,
                trailingContentColor = secondary,
                overlineContentColor = secondary,
                supportingContentColor = secondary,
                selectedContainerColor = sheetRowContainer(true, colors.secondaryContainer),
                selectedContentColor = sheetRowContent(true, colors.onSecondaryContainer),
            ),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!locked) {
                    Box(handle.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            at(R.drawable.at_drag_handle),
                            contentDescription = stringResource(R.string.reorder_song),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    BeatmapArt(beatmap, Modifier.size(56.dp), shape = RoundedCornerShape(14.dp))
                    if (isCurrent) {
                        EqualizerBars(
                            isPlaying = isPlaying,
                            color = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        },
        overlineContent =
            if (isCurrent) {
                {
                    Text(
                        text =
                            if (isPlaying) stringResource(R.string.queue_playing)
                            else stringResource(R.string.queue_paused),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                null
            },
        supportingContent = {
            Text(
                text = beatmap.displayArtist(settings.preferUnicode),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    Checkbox(checked = isSelected, onCheckedChange = { onLongClick() })
                } else {
                    if (isCurrent) {
                        IconButton(onClick = onFavorite) {
                            Icon(
                                at(
                                    if (isFavorite) R.drawable.at_favorite
                                    else R.drawable.at_favorite_border,
                                ),
                                contentDescription = AppStrings.get(R.string.favorite),
                                tint = if (isFavorite) colors.error else secondary,
                            )
                        }
                    }
                    QueueRowMenu(canRemove = !isCurrent, onRemove = onRemove)
                }
            }
        },
    ) {
        Text(
            text = beatmap.displayTitle(settings.preferUnicode),
            style =
                if (isCurrent) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.bodyLarge,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QueueSelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SheetCardSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(at(R.drawable.at_close), contentDescription = stringResource(R.string.cancel))
            }
            Text(
                text = stringResource(R.string.queue_selected_count, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSelectAll) {
                Icon(
                    at(R.drawable.at_queue_music),
                    contentDescription = stringResource(R.string.queue_select_all),
                )
            }
            IconButton(onClick = onSave) {
                Icon(
                    at(R.drawable.at_playlist_play),
                    contentDescription = stringResource(R.string.save_as_playlist),
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    at(R.drawable.at_delete),
                    contentDescription = stringResource(R.string.remove_from_queue),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun QueueRowMenu(canRemove: Boolean, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(
            at(R.drawable.at_more_vert),
            contentDescription = stringResource(R.string.more_options),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (open) {
        ActionSheet(
            title = null,
            actions =
                listOf(
                    SheetItem(
                        label = stringResource(R.string.remove_from_queue),
                        icon = at(R.drawable.at_delete),
                        enabled = canRemove,
                        destructive = true,
                        onClick = onRemove,
                    ),
                ),
            onDismiss = { open = false },
        )
    }
}

@Composable private fun at(id: Int): ImageVector = ImageVector.vectorResource(id)

private class QueueEntry(val uid: Long, val beatmap: Beatmap)
