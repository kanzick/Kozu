package vn.kozu.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.data.local.DownloadedSet
import vn.kozu.data.local.History
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.util.AppStrings

private const val FORGOTTEN_DAYS = 60L
private const val DAY_MS = 24L * 60L * 60L * 1000L

private enum class StorageConfirm {
    HISTORY,
    FORGOTTEN,
    CLEAN_ALL,
}

@Composable
fun StoragePage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = viewModel.appContainer
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val streamBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val history by
        container.history.history.collectAsStateWithLifecycle(
            initialValue = vn.kozu.data.local.History(),
        )
    val searches by
        container.settings.recentSearches.collectAsStateWithLifecycle(initialValue = emptyList())

    var artworkTick by remember { mutableIntStateOf(0) }
    val artworkBytes by
        produceState(0L, artworkTick) {
            value =
                withContext(Dispatchers.IO) {
                    SingletonImageLoader.get(context).diskCache?.size ?: 0L
                }
        }

    LaunchedEffect(Unit) { viewModel.refreshCacheSize() }

    val lastPlayed =
        remember(history) {
            history.events
                .groupBy { it.beatmapId }
                .mapValues { entry -> entry.value.maxOf { it.at } }
        }
    val forgotten =
        remember(downloads, lastPlayed) {
            val cutoff = System.currentTimeMillis() - FORGOTTEN_DAYS * DAY_MS
            downloads
                .map { it to (lastPlayed[it.beatmap.id] ?: it.downloadedAt) }
                .filter { it.second < cutoff }
                .sortedBy { it.second }
        }
    val forgottenBytes = forgotten.sumOf { it.first.sizeBytes }
    val slimmableBytes by
        produceState(0L, downloads) {
            value = withContext(Dispatchers.IO) { container.downloads.slimmableBytes() }
        }
    val downloadBytes = downloads.sumOf { it.sizeBytes }
    val reclaimable = streamBytes + artworkBytes + forgottenBytes

    var confirm by remember { mutableStateOf<StorageConfirm?>(null) }
    var showForgotten by remember { mutableStateOf(false) }

    fun refreshSoon() {
        scope.launch {
            artworkTick++
            delay(900)
            viewModel.refreshCacheSize()
            artworkTick++
        }
    }

    fun clearArtwork() {
        scope.launch {
            withContext(Dispatchers.IO) {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            artworkTick++
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.storage_sense),
        onBack = onBack,
        onRefresh = {
            viewModel.refreshCacheSize()
            delay(300)
        },
    ) {
        SettingsSection(null) {
            custom { shape ->
                ReclaimCard(shape, reclaimable, streamBytes, artworkBytes, forgottenBytes)
            }
        }
        SettingsSection(stringResource(R.string.settings_app_cache_storage)) {
            dropdown(
                Setting.STREAM_CACHE,
                settings.streamCacheMb,
                listOf(64, 128, 256, 512, 1024, 2048),
                { sizeLabel(it) },
                description =
                    AppStrings.get(
                        R.string.s_using_for_cached_audio_streams,
                        formatBytes(streamBytes),
                    ),
            ) { value ->
                viewModel.save { setStreamCacheMb(value) }
            }
            action(
                Setting.CLEAR_STREAM_CACHE,
                AppStrings.get(R.string.clear),
                description =
                    AppStrings.get(
                        R.string.s_delete_cached_audio_streams_in_use,
                        formatBytes(streamBytes),
                    ),
                enabled = streamBytes > 0L,
            ) {
                viewModel.clearStreamCache()
                refreshSoon()
            }
            action(
                Setting.CLEAR_IMAGE_CACHE,
                AppStrings.get(R.string.clear),
                description =
                    AppStrings.get(
                        R.string.s_delete_cached_cover_images_in_use_limi,
                        formatBytes(artworkBytes),
                        settings.imageCacheMb,
                    ),
                enabled = artworkBytes > 0L,
            ) {
                clearArtwork()
            }
            action(
                Setting.CLEAR_SEARCHES,
                AppStrings.get(R.string.clear),
                description =
                    AppStrings.plural(
                        R.plurals.saved_searches_stored,
                        searches.size,
                        searches.size,
                    ),
                enabled = searches.isNotEmpty(),
                destructive = true,
            ) {
                viewModel.clearSearches()
            }
            action(
                Setting.CLEAR_HISTORY,
                AppStrings.get(R.string.clear),
                description =
                    AppStrings.plural(
                        R.plurals.recorded_plays_stored,
                        history.events.size,
                        history.events.size,
                    ),
                enabled = history.events.isNotEmpty() || history.dailyMs.isNotEmpty(),
                destructive = true,
            ) {
                confirm = StorageConfirm.HISTORY
            }
        }
        SettingsSection(stringResource(R.string.downloads)) {
            info(
                Setting.DOWNLOAD_LIMIT.icon,
                AppStrings.get(R.string.s_used_space),
                "${formatBytes(downloadBytes)}",
                AppStrings.plural(R.plurals.offline_songs_stored, downloads.size, downloads.size),
            )
            dropdown(
                Setting.DOWNLOAD_LIMIT,
                settings.downloadLimitMb,
                listOf(0, 256, 512, 1024, 2048, 5120),
                { if (it == 0) AppStrings.get(R.string.s_unlimited) else sizeLabel(it) },
                description =
                    AppStrings.get(R.string.when_a_new_download_would_exceed_the_limit_the_least),
            ) { value ->
                viewModel.save { setDownloadLimitMb(value) }
            }
            action(
                Setting.SLIM_DOWNLOADS,
                AppStrings.get(R.string.s_slim_down),
                description =
                    if (slimmableBytes > 0L) {
                        AppStrings.get(
                            R.string.s_remove_hitsounds_images_and_storyboard,
                            formatBytes(slimmableBytes),
                        )
                    } else {
                        AppStrings.get(R.string.s_offline_songs_already_contain_only_aud)
                    },
                enabled = slimmableBytes > 0L,
            ) {
                scope.launch { container.downloads.slimDownloads() }
            }
            navigation(
                Setting.FORGOTTEN_TRACKS,
                value =
                    if (forgotten.isEmpty()) AppStrings.get(R.string.s_none)
                    else "${forgotten.size} · ${formatBytes(forgottenBytes)}",
                description =
                    AppStrings.get(
                        R.string.s_offline_songs_you_have_not_played_in_d,
                        FORGOTTEN_DAYS,
                    ),
            ) {
                showForgotten = true
            }
        }
        SettingsSection(stringResource(R.string.automatic_cleanup)) {
            switch(Setting.AUTO_CLEAN, settings.autoCleanCache) { value ->
                viewModel.save { setAutoCleanCache(value) }
            }
            action(
                Setting.CLEAN_ALL,
                AppStrings.get(R.string.clean_all),
                description =
                    AppStrings.get(R.string.clear_the_stream_and_artwork_caches_in_one_step_down),
                enabled = streamBytes + artworkBytes > 0L,
            ) {
                confirm = StorageConfirm.CLEAN_ALL
            }
        }
    }

    if (showForgotten) {
        ForgottenSheet(
            items = forgotten,
            onDelete = { id -> scope.launch { container.downloads.delete(id) } },
            onDeleteAll = { confirm = StorageConfirm.FORGOTTEN },
            onDismiss = { showForgotten = false },
        )
    }

    when (confirm) {
        StorageConfirm.HISTORY -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.clear_listening_history_text),
                text =
                    AppStrings.get(R.string.every_recorded_play_and_your_listening_statistics_wi),
                action = AppStrings.get(R.string.clear),
                onConfirm = {
                    viewModel.clearHistory()
                    confirm = null
                },
                onDismiss = { confirm = null },
            )
        }

        StorageConfirm.FORGOTTEN -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.delete_forgotten_tracks),
                text =
                    AppStrings.get(
                        R.string.s_offline_songs_will_be_removed_you_can,
                        forgotten.size,
                        formatBytes(forgottenBytes),
                    ),
                action = AppStrings.get(R.string.s_delete_all),
                onConfirm = {
                    val ids = forgotten.map { it.first.beatmap.id }
                    scope.launch { ids.forEach { container.downloads.delete(it) } }
                    confirm = null
                    showForgotten = false
                },
                onDismiss = { confirm = null },
            )
        }

        StorageConfirm.CLEAN_ALL -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.clean_caches),
                text =
                    AppStrings.get(
                        R.string.s_of_cached_streams_and_artwork_will_be,
                        formatBytes(streamBytes + artworkBytes),
                    ),
                action = AppStrings.get(R.string.s_clean),
                onConfirm = {
                    viewModel.clearStreamCache()
                    clearArtwork()
                    refreshSoon()
                    confirm = null
                },
                onDismiss = { confirm = null },
            )
        }

        null -> {}
    }
}

private fun sizeLabel(mb: Int): String =
    if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        containerColor = popupContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ReclaimCard(
    shape: Shape,
    total: Long,
    stream: Long,
    artwork: Long,
    forgotten: Long,
) {
    val colors = MaterialTheme.colorScheme
    SettingCard(setting = null, shape = shape, onClick = null) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                stringResource(R.string.reclaimable_space),
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
            )
            Text(formatBytes(total), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(14.dp))
            val sum = (stream + artwork + forgotten).coerceAtLeast(1L).toFloat()
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf(
                        stream to colors.primary,
                        artwork to colors.secondary,
                        forgotten to colors.tertiary,
                    )
                    .forEach { (size, color) ->
                        if (size > 0L)
                            Box(Modifier.weight(size / sum).height(12.dp).background(color))
                    }
            }
            Spacer(Modifier.height(12.dp))
            Legend(colors.primary, AppStrings.get(R.string.s_stream_cache), stream)
            Legend(colors.secondary, AppStrings.get(R.string.s_artwork_cache), artwork)
            Legend(colors.tertiary, AppStrings.get(R.string.forgotten_tracks), forgotten)
        }
    }
}

@Composable
private fun Legend(
    color: Color,
    label: String,
    bytes: Long,
) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(color),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            formatBytes(bytes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForgottenSheet(
    items: List<Pair<DownloadedSet, Long>>,
    onDelete: (Long) -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .sheetContentMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
        ) {
            Text(
                stringResource(R.string.forgotten_tracks),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Text(
                stringResource(R.string.offline_not_played, FORGOTTEN_DAYS),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.nothing_to_review_every_offline_song_has_been_played),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                items.forEachIndexed { index, (set, played) ->
                    ForgottenRow(
                        shape = groupShape(index, items.size),
                        set = set,
                        daysAgo = ((System.currentTimeMillis() - played) / DAY_MS).toInt(),
                        onDelete = { onDelete(set.beatmap.id) },
                    )
                    if (index < items.lastIndex) Spacer(Modifier.height(2.dp))
                }
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(onClick = onDeleteAll, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.delete_all_forgotten))
                }
            }
        }
    }
}

@Composable
private fun ForgottenRow(
    shape: Shape,
    set: DownloadedSet,
    daysAgo: Int,
    onDelete: () -> Unit,
) {
    SettingCard(setting = null, shape = shape, onClick = null) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    set.beatmap.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.storage_item_summary,
                        set.beatmap.artist,
                        formatBytes(set.sizeBytes),
                        daysAgo,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.delete_item, set.beatmap.title),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
