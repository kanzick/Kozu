@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package vn.kozu.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.data.local.DownloadedSet
import vn.kozu.data.local.History
import vn.kozu.data.storage.StorageOption
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.GlassModalBottomSheet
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
    DOWNLOADS,
    MOVE,
}

private enum class StorageLimit {
    DOWNLOADS,
    STREAM,
    IMAGE,
}

private val StreamLimits = listOf(64, 128, 256, 512, 1024, 2048)
private val DownloadLimits = listOf(0, 256, 512, 1024, 2048, 5120)
private val ImageLimits = listOf(16, 32, 64, 128, 256)

@Composable
fun StoragePage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = viewModel.appContainer
    val locations = container.downloadsStore.locations
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val streamBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val history by
        container.history.history.collectAsStateWithLifecycle(
            initialValue = vn.kozu.data.local.History(),
        )
    val searches by
        container.settings.recentSearches.collectAsStateWithLifecycle(initialValue = emptyList())
    val reveal = rememberHubRevealState()

    var tick by remember { mutableIntStateOf(0) }
    val artworkBytes by
        produceState(0L, tick) {
            value =
                withContext(Dispatchers.IO) {
                    SingletonImageLoader.get(context).diskCache?.size ?: 0L
                }
        }
    val volume by
        produceState(locations.current(), tick) {
            value = withContext(Dispatchers.IO) { locations.current() }
        }
    val footprint by
        produceState(0L, tick) {
            value =
                withContext(Dispatchers.IO) {
                    directorySize(context.filesDir) +
                        directorySize(context.cacheDir) +
                        directorySize(context.getDatabasePath("x").parentFile)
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
    val internalDownloads = if (volume.path == context.filesDir.path) downloadBytes else 0L
    val otherBytes = (footprint - internalDownloads - streamBytes - artworkBytes).coerceAtLeast(0L)
    val totalBytes = downloadBytes + streamBytes + artworkBytes + otherBytes

    var confirm by remember { mutableStateOf<StorageConfirm?>(null) }
    var limit by remember { mutableStateOf<StorageLimit?>(null) }
    var showForgotten by remember { mutableStateOf(false) }
    var pickLocation by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<StorageOption?>(null) }
    var moveProgress by remember { mutableStateOf<Float?>(null) }
    val moveFailed = stringResource(R.string.storage_move_failed)
    val snackbar = remember { SnackbarHostState() }

    fun refreshSoon() {
        scope.launch {
            tick++
            delay(900)
            viewModel.refreshCacheSize()
            tick++
        }
    }

    fun clearArtwork() {
        scope.launch {
            withContext(Dispatchers.IO) {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            tick++
        }
    }

    HubScaffold(
        title = stringResource(R.string.storage_sense),
        subtitle = volume.label,
        large = true,
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        onRefresh = {
            viewModel.refreshCacheSize()
            tick++
            delay(300)
        },
    ) {
        item(key = "hero") {
            StorageHero(
                total = totalBytes,
                deviceTotal = volume.totalBytes,
                volumeLabel = volume.label,
                segments =
                    listOf(
                        StorageSegment(R.string.storage_downloaded_songs, downloadBytes),
                        StorageSegment(R.string.storage_stream_cache, streamBytes),
                        StorageSegment(R.string.storage_image_cache, artworkBytes),
                        StorageSegment(R.string.storage_other_data, otherBytes),
                    ),
                modifier = Modifier.hubReveal(reveal, "hero", 0),
            )
        }
        item(key = "location") {
            StorageLocationCard(
                volume = volume,
                onChange = { pickLocation = true },
                modifier = Modifier.padding(top = 10.dp).hubReveal(reveal, "location", 1),
            )
        }
        item(key = "usage_header") {
            HubSectionHeader(
                title = stringResource(R.string.storage_whats_using_space),
                modifier = Modifier.hubReveal(reveal, "usage_header", 2),
            )
        }
        item(key = "downloads") {
            CategoryCard(
                icon = Icons.Rounded.Download,
                glyph = HubGlyphs.Burst,
                title = stringResource(R.string.storage_downloaded_songs),
                description =
                    AppStrings.plural(
                        R.plurals.offline_songs_stored,
                        downloads.size,
                        downloads.size,
                    ),
                bytes = downloadBytes,
                limitBytes = settings.downloadLimitMb.takeIf { it > 0 }?.let { it * MB },
                onLimit = { limit = StorageLimit.DOWNLOADS },
                onClear = { confirm = StorageConfirm.DOWNLOADS },
                clearEnabled = downloads.isNotEmpty(),
                modifier = Modifier.padding(bottom = 10.dp).hubReveal(reveal, "downloads", 3),
                extra = {
                    if (slimmableBytes > 0L) {
                        FilledTonalButton(
                            onClick = { scope.launch { container.downloads.slimDownloads() } },
                        ) {
                            Icon(
                                Icons.Rounded.Compress,
                                null,
                                Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.s_slim_down))
                        }
                    }
                },
            )
        }
        item(key = "forgotten") {
            CategoryCard(
                icon = Icons.Rounded.History,
                glyph = HubGlyphs.Flower,
                title = stringResource(R.string.forgotten_tracks),
                description =
                    stringResource(
                        R.string.s_offline_songs_you_have_not_played_in_d,
                        FORGOTTEN_DAYS,
                    ),
                bytes = forgottenBytes,
                limitBytes = null,
                onLimit = null,
                onClear = { showForgotten = true },
                clearLabel = stringResource(R.string.storage_review),
                clearIcon = Icons.Rounded.Search,
                clearEnabled = forgotten.isNotEmpty(),
                modifier = Modifier.padding(bottom = 10.dp).hubReveal(reveal, "forgotten", 4),
            )
        }
        item(key = "stream") {
            CategoryCard(
                icon = Icons.Rounded.MusicNote,
                glyph = HubGlyphs.Appearance,
                title = stringResource(R.string.storage_stream_cache),
                description = stringResource(R.string.storage_stream_cache_desc),
                bytes = streamBytes,
                limitBytes = settings.streamCacheMb * MB,
                onLimit = { limit = StorageLimit.STREAM },
                onClear = {
                    viewModel.clearStreamCache()
                    refreshSoon()
                },
                clearEnabled = streamBytes > 0L,
                modifier = Modifier.padding(bottom = 10.dp).hubReveal(reveal, "stream", 5),
            )
        }
        item(key = "image") {
            CategoryCard(
                icon = Icons.Rounded.Image,
                glyph = HubGlyphs.Playback,
                title = stringResource(R.string.storage_image_cache),
                description = stringResource(R.string.storage_image_cache_desc),
                bytes = artworkBytes,
                limitBytes = settings.imageCacheMb * MB,
                onLimit = { limit = StorageLimit.IMAGE },
                onClear = { clearArtwork() },
                clearEnabled = artworkBytes > 0L,
                modifier = Modifier.padding(bottom = 10.dp).hubReveal(reveal, "image", 6),
            )
        }
        item(key = "history") {
            CategoryCard(
                icon = Icons.Rounded.Timer,
                glyph = HubGlyphs.Stats,
                title = stringResource(R.string.listening_history),
                description =
                    AppStrings.plural(
                        R.plurals.recorded_plays_stored,
                        history.events.size,
                        history.events.size,
                    ),
                bytes = null,
                limitBytes = null,
                onLimit = null,
                onClear = { confirm = StorageConfirm.HISTORY },
                clearEnabled = history.events.isNotEmpty() || history.dailyMs.isNotEmpty(),
                modifier = Modifier.padding(bottom = 10.dp).hubReveal(reveal, "history", 7),
            )
        }
        item(key = "searches") {
            CategoryCard(
                icon = Icons.Rounded.Search,
                glyph = HubGlyphs.Library,
                title = stringResource(R.string.clear_searches),
                description =
                    AppStrings.plural(
                        R.plurals.saved_searches_stored,
                        searches.size,
                        searches.size,
                    ),
                bytes = null,
                limitBytes = null,
                onLimit = null,
                onClear = { viewModel.clearSearches() },
                clearEnabled = searches.isNotEmpty(),
                modifier = Modifier.hubReveal(reveal, "searches", 8),
            )
        }
        item(key = "cleanup_header") {
            HubSectionHeader(
                title = stringResource(R.string.automatic_cleanup),
                modifier = Modifier.hubReveal(reveal, "cleanup_header", 9),
            )
        }
        item(key = "trimmer") {
            SmartTrimmerCard(
                checked = settings.autoCleanCache,
                onChange = { value -> viewModel.save { setAutoCleanCache(value) } },
                onCleanAll = { confirm = StorageConfirm.CLEAN_ALL },
                cleanEnabled = streamBytes + artworkBytes > 0L,
                modifier = Modifier.hubReveal(reveal, "trimmer", 10),
            )
        }
    }

    if (pickLocation) {
        val choices = remember { locations.options() }
        OptionSheet(
            title = stringResource(R.string.storage_choose_folder),
            options = choices,
            selected = choices.firstOrNull { it.path == volume.path } ?: volume,
            label = { "${it.label} · ${formatBytes(it.freeBytes)}" },
            onSelect = { option ->
                if (option.path != volume.path) {
                    target = option
                    confirm = StorageConfirm.MOVE
                }
            },
            onDismiss = { pickLocation = false },
        )
    }

    limit?.let { current ->
        when (current) {
            StorageLimit.DOWNLOADS ->
                LimitSheet(
                    title =
                        stringResource(
                            R.string.storage_limit_title,
                            stringResource(R.string.storage_downloaded_songs),
                        ),
                    description =
                        stringResource(
                            R.string.when_a_new_download_would_exceed_the_limit_the_least,
                        ),
                    options = DownloadLimits,
                    selected = settings.downloadLimitMb,
                    label = {
                        if (it == 0) context.getString(R.string.s_unlimited) else sizeLabel(it)
                    },
                    onApply = { value -> viewModel.save { setDownloadLimitMb(value) } },
                    onDismiss = { limit = null },
                )

            StorageLimit.STREAM ->
                LimitSheet(
                    title =
                        stringResource(
                            R.string.storage_limit_title,
                            stringResource(R.string.storage_stream_cache),
                        ),
                    description = stringResource(R.string.storage_stream_cache_desc),
                    options = StreamLimits,
                    selected = settings.streamCacheMb,
                    label = { sizeLabel(it) },
                    onApply = { value -> viewModel.save { setStreamCacheMb(value) } },
                    onDismiss = { limit = null },
                )

            StorageLimit.IMAGE ->
                LimitSheet(
                    title =
                        stringResource(
                            R.string.storage_limit_title,
                            stringResource(R.string.storage_image_cache),
                        ),
                    description = stringResource(R.string.storage_image_cache_desc),
                    options = ImageLimits,
                    selected = settings.imageCacheMb,
                    label = { sizeLabel(it) },
                    onApply = { value -> viewModel.save { setImageCacheMb(value) } },
                    onDismiss = { limit = null },
                )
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

    moveProgress?.let { progress ->
        HubProgressDialog(
            title = stringResource(R.string.storage_move_title),
            message = "${(progress * 100).toInt()}%",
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

        StorageConfirm.DOWNLOADS -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.storage_delete_downloads),
                text =
                    AppStrings.get(
                        R.string.s_offline_songs_will_be_removed_you_can,
                        downloads.size,
                        formatBytes(downloadBytes),
                    ),
                action = AppStrings.get(R.string.s_delete_all),
                onConfirm = {
                    val ids = downloads.map { it.beatmap.id }
                    scope.launch { ids.forEach { container.downloads.delete(it) } }
                    confirm = null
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

        StorageConfirm.MOVE -> {
            val destination = target
            if (destination != null) {
                ConfirmDialog(
                    title = AppStrings.get(R.string.storage_move_title),
                    text = AppStrings.get(R.string.storage_move_message, destination.label),
                    action = AppStrings.get(R.string.storage_move_action),
                    onConfirm = {
                        confirm = null
                        scope.launch {
                            moveProgress = 0f
                            val moved = locations.move(destination) { moveProgress = it }
                            moveProgress = null
                            tick++
                            if (!moved) snackbar.showSnackbar(moveFailed)
                        }
                    },
                    onDismiss = { confirm = null },
                )
            }
        }

        null -> {}
    }
}

private const val MB = 1024L * 1024L

private fun directorySize(directory: File?): Long =
    directory?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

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
    GlassAlertDialog(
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

@Immutable private data class StorageSegment(@StringRes val label: Int, val bytes: Long)

@Composable
private fun StorageHero(
    total: Long,
    deviceTotal: Long,
    volumeLabel: String,
    segments: List<StorageSegment>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val palette =
        listOf(colors.onPrimaryContainer, colors.tertiary, colors.secondary, colors.outline)
    val shown = animatedBytes(total)
    val percent = if (deviceTotal > 0L) (total * 100.0 / deviceTotal) else 0.0
    SurfaceCard(
        modifier = modifier,
        container = colors.primaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        padding = 24.dp,
    ) {
        Text(
            text = stringResource(R.string.storage_app_using),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Text(
            text = formatBytes(shown),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onPrimaryContainer,
        )
        Text(
            text =
                stringResource(
                    R.string.storage_percent_of,
                    if (percent < 1.0 && total > 0L) "<1%" else "${percent.toInt()}%",
                    volumeLabel,
                ),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(18.dp))
        SegmentedBar(
            segments =
                segments.mapIndexed { index, segment ->
                    (if (total > 0L) segment.bytes.toFloat() / total else 0f) to palette[index]
                },
            track = colors.onPrimaryContainer.copy(alpha = 0.18f),
        )
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEachIndexed { column, segment ->
                        LegendItem(
                            color = palette[row * 2 + column],
                            label = stringResource(segment.label),
                            bytes = segment.bytes,
                            total = total,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String, bytes: Long, total: Long, modifier: Modifier) {
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatBytes(bytes)} · ${if (total > 0L) bytes * 100 / total else 0}%",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun StorageLocationCard(
    volume: StorageOption,
    onChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val fraction by
        animateFloatAsState(
            targetValue = volume.usedFraction,
            animationSpec = tween(900),
            label = "volumeUsed",
        )
    SurfaceCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(
                icon = Icons.Rounded.Storage,
                glyph = HubGlyphs.Burst,
                container = colors.secondaryContainer,
                content = colors.onSecondaryContainer,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.storage_folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = volume.label,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(onClick = onChange) { Text(stringResource(R.string.storage_change)) }
        }
        Spacer(Modifier.height(16.dp))
        LinearWavyProgressIndicator(
            progress = { fraction },
            color = colors.secondary,
            trackColor = colors.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text =
                    stringResource(
                        R.string.storage_free_of,
                        formatBytes(volume.freeBytes),
                        formatBytes(volume.totalBytes),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text =
                    stringResource(
                        R.string.storage_used_percent,
                        "${(fraction * 1000).toInt() / 10.0}%",
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CategoryCard(
    icon: ImageVector,
    glyph: RoundedPolygon,
    title: String,
    description: String,
    bytes: Long?,
    limitBytes: Long?,
    onLimit: (() -> Unit)?,
    onClear: () -> Unit,
    clearEnabled: Boolean,
    modifier: Modifier = Modifier,
    clearLabel: String = stringResource(R.string.clear),
    clearIcon: ImageVector = Icons.Rounded.Delete,
    extra: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    SurfaceCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(
                icon = icon,
                glyph = glyph,
                container = colors.secondaryContainer,
                content = colors.onSecondaryContainer,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (bytes != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatBytes(animatedBytes(bytes)),
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (limitBytes != null) {
                    Text(
                        text = " / ${formatBytes(limitBytes)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            if (limitBytes != null && limitBytes > 0L) {
                val fraction by
                    animateFloatAsState(
                        targetValue = (bytes.toFloat() / limitBytes).coerceIn(0f, 1f),
                        animationSpec = tween(900),
                        label = "categoryFill",
                    )
                Spacer(Modifier.height(10.dp))
                LinearWavyProgressIndicator(
                    progress = { fraction },
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            extra()
            if (onLimit != null) {
                OutlinedButton(onClick = onLimit) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.storage_limit))
                }
            }
            FilledTonalButton(onClick = onClear, enabled = clearEnabled) {
                Icon(clearIcon, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(clearLabel)
            }
        }
    }
}

@Composable
private fun SmartTrimmerCard(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    onCleanAll: () -> Unit,
    cleanEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    SurfaceCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(
                icon = Icons.Rounded.AutoAwesome,
                glyph = HubGlyphs.Appearance,
                container = colors.secondaryContainer,
                content = colors.onSecondaryContainer,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.storage_smart_trimmer),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.storage_smart_trimmer_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
        Spacer(Modifier.height(14.dp))
        FilledTonalButton(
            onClick = onCleanAll,
            enabled = cleanEnabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.CleaningServices, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.clean_all))
        }
    }
}

@Composable
private fun ForgottenSheet(
    items: List<Pair<DownloadedSet, Long>>,
    onDelete: (Long) -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassModalBottomSheet(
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
private fun ForgottenRow(shape: Shape, set: DownloadedSet, daysAgo: Int, onDelete: () -> Unit) {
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
